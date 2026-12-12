package com.example.kilo.data.remote

import android.content.Context
import com.example.kilo.data.local.KiloV38Database
import com.example.kilo.data.local.ScrobbleQueueEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ScrobbleCredentials(
    val listenBrainzToken: String = "",
    val lastFmApiKey: String = "",
    val lastFmSecret: String = "",
    val lastFmSessionKey: String = ""
)

/**
 * Dual ListenBrainz + Last.fm Scrobbler with offline Room SQLite retry queue.
 */
object ScrobbleManager {
    @Volatile
    var credentials: ScrobbleCredentials = ScrobbleCredentials()

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun scrobbleTrack(
        context: Context,
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        val creds = credentials
        if (creds.listenBrainzToken.isBlank() && creds.lastFmSessionKey.isBlank()) return@withContext

        val entry = ScrobbleQueueEntity(
            title = title,
            artist = artist,
            album = album,
            timestampSec = System.currentTimeMillis() / 1000L,
            durationSec = (durationMs / 1000L).coerceAtLeast(30L)
        )
        val dao = KiloV38Database.get(context).dao()
        dao.enqueueScrobble(entry)
        flushQueue(context)
    }

    suspend fun flushQueue(context: Context) = withContext(Dispatchers.IO) {
        val creds = credentials
        if (creds.listenBrainzToken.isBlank() && creds.lastFmSessionKey.isBlank()) return@withContext

        val dao = KiloV38Database.get(context).dao()
        val pending = dao.pendingScrobbles()
        for (item in pending) {
            var ok = true
            if (creds.listenBrainzToken.isNotBlank()) {
                ok = ok && submitListenBrainz(creds.listenBrainzToken, item)
            }
            if (creds.lastFmSessionKey.isNotBlank() && creds.lastFmApiKey.isNotBlank() && creds.lastFmSecret.isNotBlank()) {
                ok = ok && submitLastFm(creds, item)
            }
            if (ok) {
                dao.deleteScrobble(item.id)
            }
        }
    }

    private fun submitListenBrainz(token: String, item: ScrobbleQueueEntity): Boolean = runCatching {
        val body = JSONObject().apply {
            put("listen_type", "single")
            put("payload", JSONArray().put(JSONObject().apply {
                put("listened_at", item.timestampSec)
                put("track_metadata", JSONObject().apply {
                    put("artist_name", item.artist)
                    put("track_name", item.title)
                    if (item.album.isNotBlank()) put("release_name", item.album)
                })
            }))
        }.toString().toRequestBody("application/json".toMediaType())

        val req = Request.Builder()
            .url("https://api.listenbrainz.org/1/submit-listens")
            .header("Authorization", "Token $token")
            .post(body)
            .build()
        http.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    private fun submitLastFm(creds: ScrobbleCredentials, item: ScrobbleQueueEntity): Boolean = runCatching {
        val params = sortedMapOf(
            "api_key" to creds.lastFmApiKey,
            "artist" to item.artist,
            "method" to "track.scrobble",
            "sk" to creds.lastFmSessionKey,
            "timestamp" to item.timestampSec.toString(),
            "track" to item.title
        )
        val sigBase = params.entries.joinToString("") { "${it.key}${it.value}" } + creds.lastFmSecret
        val apiSig = MessageDigest.getInstance("MD5").digest(sigBase.toByteArray())
            .joinToString("") { "%02x".format(it) }

        val form = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
            add("api_sig", apiSig)
            add("format", "json")
        }.build()

        val req = Request.Builder().url("https://ws.audioscrobbler.com/2.0/").post(form).build()
        http.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)
}
