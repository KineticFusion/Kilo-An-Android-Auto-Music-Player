package com.example.kilo.data.remote.jiosaavn

import android.util.Base64
import com.example.kilo.companion.SongItemClean
import com.example.kilo.domain.audio.AudioQualityBadge
import com.example.kilo.domain.audio.ResolvedAudioSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * Tokenless JioSaavn provider supporting search, trending/regional charts,
 * albums/playlists/artists, and 320 kbps audio stream resolution.
 */
object JioSaavnProvider {
    private const val BASE_API = "https://www.jiosaavn.com/api.php"
    private val DES_KEY = "38346591".toByteArray(Charsets.UTF_8)

    private val http = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()

    suspend fun searchSongs(query: String, limit: Int = 15): List<SongItemClean> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$BASE_API?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&q=$q&n=$limit&p=1"
        runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                parseSongsArray(json.optJSONArray("results"))
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchTrendingCharts(limit: Int = 20): List<SongItemClean> = withContext(Dispatchers.IO) {
        val url = "$BASE_API?__call=content.getCharts&_format=json&_marker=0&api_version=4&ctx=web6dot0"
        runCatching {
            val chartsJson = http.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONArray(resp.body?.string().orEmpty())
            } ?: return@withContext emptyList()
            if (chartsJson.length() == 0) return@withContext emptyList()
            val listId = chartsJson.getJSONObject(0).optString("id")
            if (listId.isBlank()) return@withContext emptyList()
            fetchPlaylistTracks(listId).take(limit)
        }.getOrDefault(emptyList())
    }

    suspend fun fetchPlaylistTracks(listId: String): List<SongItemClean> = withContext(Dispatchers.IO) {
        val id = URLEncoder.encode(listId, "UTF-8")
        val url = "$BASE_API?__call=playlist.getDetails&_format=json&_marker=0&api_version=4&ctx=web6dot0&listid=$id"
        runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                parseSongsArray(json.optJSONArray("list"))
            }
        }.getOrDefault(emptyList())
    }

    suspend fun resolveStream(title: String, artist: String, durationMs: Long = 0L): ResolvedAudioSource? =
        withContext(Dispatchers.IO) {
            val hits = searchSongs("$title $artist", limit = 6)
            if (hits.isEmpty()) return@withContext null
            val best = if (durationMs > 0L) {
                hits.minByOrNull { abs(it.durationMs - durationMs) }
            } else hits.firstOrNull()
            val url = best?.audioUrl?.takeIf { it.isNotBlank() } ?: return@withContext null
            ResolvedAudioSource(
                streamUrl = url,
                badge = AudioQualityBadge.SAAVN_320,
                isLossless = false,
                sampleRateHz = 48000,
                providerName = "JioSaavn 320k"
            )
        }

    private fun parseSongsArray(arr: JSONArray?): List<SongItemClean> {
        if (arr == null) return emptyList()
        val out = ArrayList<SongItemClean>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").ifBlank { continue }
            val title = decodeHtml(obj.optString("title").ifBlank { obj.optString("song") })
            val more = obj.optJSONObject("more_info")
            val artist = decodeHtml(
                more?.optJSONObject("artistMap")?.optJSONArray("primary_artists")
                    ?.let { artists ->
                        (0 until artists.length()).mapNotNull { idx ->
                            artists.optJSONObject(idx)?.optString("name")?.takeIf { it.isNotBlank() }
                        }.joinToString(", ")
                    }.orEmpty()
                    .ifBlank { obj.optString("subtitle") }
            )
            val encMedia = more?.optString("encrypted_media_url").orEmpty()
                .ifBlank { obj.optString("encrypted_media_url") }
            val streamUrl = decrypt320Url(encMedia) ?: ""
            val durSec = more?.optString("duration")?.toLongOrNull()
                ?: obj.optString("duration").toLongOrNull() ?: 0L
            val cover = obj.optString("image").replace("150x150", "500x500")
            val album = decodeHtml(more?.optString("album").orEmpty().ifBlank { obj.optString("album") })
            if (title.isNotBlank()) {
                out.add(
                    SongItemClean(
                        id = "saavn_$id",
                        videoId = "",
                        title = title,
                        artist = artist.ifBlank { "Unknown Artist" },
                        album = album.ifBlank { "JioSaavn" },
                        coverUrl = cover,
                        durationMs = durSec * 1000L,
                        audioUrl = streamUrl,
                        codecInfo = "AAC \u2022 48 kHz \u2022 320 kbps \u2022 JioSaavn"
                    )
                )
            }
        }
        return out
    }

    private fun decrypt320Url(encrypted: String): String? {
        if (encrypted.isBlank()) return null
        return runCatching {
            val raw = Base64.decode(encrypted.trim(), Base64.DEFAULT)
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(DES_KEY, "DES"))
            val decrypted = String(cipher.doFinal(raw), Charsets.UTF_8)
            decrypted.replace("_96.mp4", "_320.mp4")
                .replace("_160.mp4", "_320.mp4")
                .replace("http://", "https://")
        }.getOrNull()
    }

    private fun decodeHtml(s: String): String =
        s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").trim()
}
