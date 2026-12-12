package com.example.kilo.domain.audio

import android.content.Context
import android.provider.MediaStore
import com.example.kilo.data.remote.jiosaavn.JioSaavnProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class AudioQualityBadge(val label: String) {
    FLAC("FLAC"),
    SAAVN_320("320k"),
    YTM("YTM")
}

data class ResolvedAudioSource(
    val streamUrl: String,
    val badge: AudioQualityBadge,
    val isLossless: Boolean,
    val sampleRateHz: Int = 48000,
    val providerName: String
)

interface AudioSourceResolver {
    val name: String
    suspend fun resolve(title: String, artist: String, isrc: String? = null, durationMs: Long = 0L): ResolvedAudioSource?
}

data class CustomFlacServerConfig(
    val navidromeUrl: String = "",
    val navidromeUser: String = "",
    val navidromePass: String = "",
    val customAddonEndpoint: String = ""
)

class LocalFlacFolderResolver(private val context: Context) : AudioSourceResolver {
    override val name = "Local FLAC"

    override suspend fun resolve(title: String, artist: String, isrc: String?, durationMs: Long): ResolvedAudioSource? =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.lowercase().trim()
            val cleanArtist = artist.lowercase().trim()
            if (cleanTitle.isBlank()) return@withContext null

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.DATA
            )
            val selection = "${MediaStore.Audio.Media.MIME_TYPE} IN (?, ?, ?) OR ${MediaStore.Audio.Media.DATA} LIKE '%.flac'"
            val args = arrayOf("audio/flac", "audio/x-flac", "audio/wav")

            runCatching {
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val dataIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    while (cursor.moveToNext()) {
                        val t = cursor.getString(titleIdx)?.lowercase()?.trim().orEmpty()
                        val a = cursor.getString(artistIdx)?.lowercase()?.trim().orEmpty()
                        if (t.contains(cleanTitle) && (cleanArtist.isBlank() || a.contains(cleanArtist.substringBefore(",")))) {
                            val path = cursor.getString(dataIdx)
                            val uri = if (!path.isNullOrBlank()) "file://$path"
                            else "${MediaStore.Audio.Media.EXTERNAL_CONTENT_URI}/${cursor.getLong(idIdx)}"
                            return@withContext ResolvedAudioSource(
                                streamUrl = uri,
                                badge = AudioQualityBadge.FLAC,
                                isLossless = true,
                                sampleRateHz = 96000,
                                providerName = "Local FLAC"
                            )
                        }
                    }
                }
            }
            null
        }
}

class CustomFlacAddonResolver(
    private val configProvider: () -> CustomFlacServerConfig
) : AudioSourceResolver {
    override val name = "Custom FLAC Add-On"
    private val http = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun resolve(title: String, artist: String, isrc: String?, durationMs: Long): ResolvedAudioSource? =
        withContext(Dispatchers.IO) {
            val cfg = configProvider()
            // 1. Custom HTTP/JSON Add-On endpoint
            if (cfg.customAddonEndpoint.isNotBlank()) {
                val base = cfg.customAddonEndpoint.trimEnd('/')
                val qTitle = URLEncoder.encode(title, "UTF-8")
                val qArtist = URLEncoder.encode(artist, "UTF-8")
                val qIsrc = URLEncoder.encode(isrc.orEmpty(), "UTF-8")
                val url = "$base?title=$qTitle&artist=$qArtist&isrc=$qIsrc"
                val hit = runCatching {
                    http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val streamUrl = json.optString("streamUrl").ifBlank { json.optString("url") }
                        if (streamUrl.isBlank()) null else ResolvedAudioSource(
                            streamUrl = streamUrl,
                            badge = AudioQualityBadge.FLAC,
                            isLossless = json.optBoolean("lossless", true),
                            sampleRateHz = json.optInt("sampleRate", 96000),
                            providerName = "Custom FLAC Add-On"
                        )
                    }
                }.getOrNull()
                if (hit != null) return@withContext hit
            }

            // 2. Self-hosted Navidrome / Subsonic
            if (cfg.navidromeUrl.isNotBlank() && cfg.navidromeUser.isNotBlank()) {
                val base = cfg.navidromeUrl.trimEnd('/')
                val q = URLEncoder.encode("$title $artist", "UTF-8")
                val u = URLEncoder.encode(cfg.navidromeUser, "UTF-8")
                val p = URLEncoder.encode(cfg.navidromePass, "UTF-8")
                val searchUrl = "$base/rest/search3.view?query=$q&songCount=3&u=$u&p=$p&v=1.16.1&c=KILO&f=json"
                val hit = runCatching {
                    http.newCall(Request.Builder().url(searchUrl).build()).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val sub = JSONObject(resp.body?.string().orEmpty()).optJSONObject("subsonic-response")
                        val songs = sub?.optJSONObject("searchResult3")?.optJSONArray("song") ?: return@use null
                        if (songs.length() == 0) return@use null
                        val first = songs.getJSONObject(0)
                        val id = first.optString("id")
                        if (id.isBlank()) return@use null
                        val streamUrl = "$base/rest/stream.view?id=$id&u=$u&p=$p&v=1.16.1&c=KILO"
                        ResolvedAudioSource(
                            streamUrl = streamUrl,
                            badge = AudioQualityBadge.FLAC,
                            isLossless = first.optString("suffix").equals("flac", ignoreCase = true),
                            sampleRateHz = 96000,
                            providerName = "Navidrome"
                        )
                    }
                }.getOrNull()
                if (hit != null) return@withContext hit
            }
            null
        }
}

object FlacProviderRegistry {
    @Volatile
    var serverConfig: CustomFlacServerConfig = CustomFlacServerConfig()

    suspend fun resolveBestSource(
        context: Context,
        title: String,
        artist: String,
        isrc: String? = null,
        durationMs: Long = 0L
    ): ResolvedAudioSource? {
        LocalFlacFolderResolver(context).resolve(title, artist, isrc, durationMs)?.let { return it }
        CustomFlacAddonResolver { serverConfig }.resolve(title, artist, isrc, durationMs)?.let { return it }
        JioSaavnProvider.resolveStream(title, artist, durationMs)?.let { return it }
        return null // Caller falls back to YouTube Music + 24-bit C++ Upscaler
    }
}
