package com.example.kilo.streaming

import android.content.Context
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Qobuz API client for authentication, search, and stream URL resolution.
 * Based on QBDX implementation patterns.
 */
class QobuzApi private constructor(
    private val appId: String,
    private val appSecret: String,
    private val context: Context
) {
    private var userEmail: String? = null
    private var userPassword: String? = null

    fun setUserCredentials(email: String, password: String) {
        userEmail = email
        userPassword = password
    }

    private suspend fun ensureUserAuthenticated(): Result<String> = withContext(Dispatchers.IO) {
        if (userAuthToken != null && System.currentTimeMillis() < userAuthTokenExpiry) {
            return@withContext Result.success(userAuthToken!!)
        }
        // Try to authenticate with stored credentials
        val email = userEmail
        val password = userPassword
        if (email.isNullOrBlank() || password.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("User credentials not set"))
        }
        return@withContext authenticateUser(email, password)
    }
    companion object {
        private const val TAG = "KiloQobuzApi"
        private const val BASE_URL = "https://www.qobuz.com/api.json/0.2"
        private const val DEFAULT_USER_AGENT = "KILO/3.6 (Android; Qobuz Client)"
        private const val DEFAULT_TIMEOUT_MS = 5000

        // Qobuz format IDs from QBDX
        private const val FORMAT_ID_FLAC_16BIT_44KHZ = 5  // FLAC 16-bit/44.1kHz
        private const val FORMAT_ID_FLAC_24BIT_96KHZ = 6  // FLAC 24-bit/96kHz
        private const val FORMAT_ID_FLAC_24BIT_192KHZ = 7 // FLAC 24-bit/192kHz
        private const val FORMAT_ID_ALAC_16BIT_44KHZ = 11 // ALAC 16-bit/44.1kHz
        private const val FORMAT_ID_ALAC_24BIT_96KHZ = 12 // ALAC 24-bit/96kHz
        private const val FORMAT_ID_ALAC_24BIT_192KHZ = 13 // ALAC 24-bit/192kHz

        private val instances = ConcurrentHashMap<String, QobuzApi>()

        fun getInstance(context: Context, appId: String, appSecret: String): QobuzApi {
            val key = "$appId:$appSecret"
            return instances.getOrPut(key) { QobuzApi(appId, appSecret, context.applicationContext) }
        }

        fun clearInstance(appId: String, appSecret: String) {
            val key = "$appId:$appSecret"
            instances.remove(key)
        }
    }

    private var userAuthToken: String? = null
    private var userAuthTokenExpiry: Long = 0
    private var appAuthToken: String? = null
    private var appAuthTokenExpiry: Long = 0

    /**
     * Authenticate with Qobuz using app credentials to get app-level token.
     */
    suspend fun authenticateApp(): Result<String> = withContext(Dispatchers.IO) {
        if (appAuthToken != null && System.currentTimeMillis() < appAuthTokenExpiry) {
            return@withContext Result.success(appAuthToken!!)
        }
        runCatching {
            val payload = JSONObject().apply {
                put("app_id", appId)
            }
            val response = postJson("$BASE_URL/app/getToken", payload) ?: throw IllegalStateException("Empty app token response")
            val token = response.optString("token", "").takeIf { it.isNotBlank() } ?: throw IllegalStateException("No token in app auth response")
            // App tokens typically last 24 hours
            appAuthToken = token
            appAuthTokenExpiry = System.currentTimeMillis() + 23 * 60 * 60 * 1000L
            token
        }
    }

    /**
     * Authenticate with user credentials (email/password) to get user-level token.
     * Required for streaming FLAC content.
     */
    suspend fun authenticateUser(email: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        if (userAuthToken != null && System.currentTimeMillis() < userAuthTokenExpiry) {
            return@withContext Result.success(userAuthToken!!)
        }
        val appTokenResult = authenticateApp()
        if (appTokenResult.isFailure) return@withContext Result.failure(appTokenResult.exceptionOrNull()!!)

        val appToken = appTokenResult.getOrNull() ?: return@withContext Result.failure(IllegalStateException("No app token"))

        runCatching {
            val payload = JSONObject().apply {
                put("email", email)
                put("password", password)
                put("app_id", appId)
            }
            val headers = mapOf("X-App-Token" to appToken)
            val response = postJson("$BASE_URL/user/login", payload, headers) ?: throw IllegalStateException("Empty user login response")
            val token = response.optJSONObject("user")?.optString("auth_token", "")?.takeIf { it.isNotBlank() }
                ?: response.optString("auth_token", "").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("No auth_token in user login response")

            // Extract user info for quality tier checking
            val userJson = response.optJSONObject("user")
            val credentialParams = userJson?.optJSONObject("credential_parameters")
            val credentialTier = credentialParams?.optInt("format_id", 5) ?: 5

            userAuthToken = token
            userAuthTokenExpiry = System.currentTimeMillis() + 23 * 60 * 60 * 1000L // ~24 hours

            // Store credential tier for quality selection
            QobuzCredentialStore.saveCredentialTier(context, credentialTier)
            token
        }
    }

    /**
     * Search for tracks on Qobuz.
     */
    suspend fun searchTracks(query: String, limit: Int = 20): Result<List<QobuzTrack>> = withContext(Dispatchers.IO) {
        val authResult = getValidAuthToken()
        if (authResult.isFailure) return@withContext Result.failure(authResult.exceptionOrNull()!!)
        val authToken = authResult.getOrNull()!!

        runCatching {
            val payload = JSONObject().apply {
                put("query", query)
                put("type", "tracks")
                put("limit", limit)
                put("offset", 0)
            }
            val response = postJson("$BASE_URL/search/results", payload, mapOf("X-User-Auth-Token" to authToken)) ?: throw IllegalStateException("Empty search response")
            val tracksArray = response.optJSONObject("tracks")?.optJSONArray("items") ?: return@runCatching emptyList()
            val tracks = mutableListOf<QobuzTrack>()
            for (i in 0 until minOf(tracksArray.length(), limit)) {
                val trackObj = tracksArray.optJSONObject(i) ?: continue
                QobuzTrack.fromJson(trackObj)?.let { tracks.add(it) }
            }
            tracks
        }
    }

    /**
     * Search for albums on Qobuz.
     */
    suspend fun searchAlbums(query: String, limit: Int = 20): Result<List<QobuzAlbum>> = withContext(Dispatchers.IO) {
        val authResult = getValidAuthToken()
        if (authResult.isFailure) return@withContext Result.failure(authResult.exceptionOrNull()!!)
        val authToken = authResult.getOrNull()!!

        runCatching {
            val payload = JSONObject().apply {
                put("query", query)
                put("type", "albums")
                put("limit", limit)
                put("offset", 0)
            }
            val response = postJson("$BASE_URL/search/results", payload, mapOf("X-User-Auth-Token" to authToken)) ?: throw IllegalStateException("Empty search response")
            val albumsArray = response.optJSONObject("albums")?.optJSONArray("items") ?: return@runCatching emptyList()
            val albums = mutableListOf<QobuzAlbum>()
            for (i in 0 until minOf(albumsArray.length(), limit)) {
                val albumObj = albumsArray.optJSONObject(i) ?: continue
                QobuzAlbum.fromJson(albumObj)?.let { albums.add(it) }
            }
            albums
        }
    }

    /**
     * Search for artists on Qobuz.
     */
    suspend fun searchArtists(query: String, limit: Int = 20): Result<List<QobuzArtist>> = withContext(Dispatchers.IO) {
        val authResult = getValidAuthToken()
        if (authResult.isFailure) return@withContext Result.failure(authResult.exceptionOrNull()!!)
        val authToken = authResult.getOrNull()!!

        runCatching {
            val payload = JSONObject().apply {
                put("query", query)
                put("type", "artists")
                put("limit", limit)
                put("offset", 0)
            }
            val response = postJson("$BASE_URL/search/results", payload, mapOf("X-User-Auth-Token" to authToken)) ?: throw IllegalStateException("Empty search response")
            val artistsArray = response.optJSONObject("artists")?.optJSONArray("items") ?: return@runCatching emptyList()
            val artists = mutableListOf<QobuzArtist>()
            for (i in 0 until minOf(artistsArray.length(), limit)) {
                val artistObj = artistsArray.optJSONObject(i) ?: continue
                QobuzArtist.fromJson(artistObj)?.let { artists.add(it) }
            }
            artists
        }
    }

    /**
     * Get stream URL for a track with the best available quality.
     */
    suspend fun getTrackStreamUrl(trackId: String, preferLossless: Boolean = true): Result<QobuzStreamUrl> = withContext(Dispatchers.IO) {
        val authResult = getValidAuthToken()
        if (authResult.isFailure) return@withContext Result.failure(authResult.exceptionOrNull()!!)
        val authToken = authResult.getOrNull()!!

        // Get user's max quality tier
        val credentialTier = QobuzCredentialStore.getCredentialTier(context)

        runCatching {
            val formatId = when {
                preferLossless && credentialTier >= FORMAT_ID_FLAC_24BIT_192KHZ -> FORMAT_ID_FLAC_24BIT_192KHZ
                preferLossless && credentialTier >= FORMAT_ID_FLAC_24BIT_96KHZ -> FORMAT_ID_FLAC_24BIT_96KHZ
                preferLossless && credentialTier >= FORMAT_ID_FLAC_16BIT_44KHZ -> FORMAT_ID_FLAC_16BIT_44KHZ
                preferLossless && credentialTier >= FORMAT_ID_ALAC_24BIT_192KHZ -> FORMAT_ID_ALAC_24BIT_192KHZ
                preferLossless && credentialTier >= FORMAT_ID_ALAC_24BIT_96KHZ -> FORMAT_ID_ALAC_24BIT_96KHZ
                preferLossless && credentialTier >= FORMAT_ID_ALAC_16BIT_44KHZ -> FORMAT_ID_ALAC_16BIT_44KHZ
                else -> 5 // Default to FLAC 16/44.1
            }

            val payload = JSONObject().apply {
                put("track_id", trackId)
                put("format_id", formatId)
                put("intent", "stream")
            }
            val response = postJson("$BASE_URL/track/getFileUrl", payload, mapOf("X-User-Auth-Token" to authToken)) ?: throw IllegalStateException("Empty stream URL response")
            QobuzStreamUrl.fromJson(response)?.takeIf { it.url.isNotBlank() } ?: throw IllegalStateException("Invalid stream URL response")
        }
    }

    /**
     * Get track metadata by ID.
     */
    suspend fun getTrack(trackId: String): Result<QobuzTrack> = withContext(Dispatchers.IO) {
        val authResult = getValidAuthToken()
        if (authResult.isFailure) return@withContext Result.failure(authResult.exceptionOrNull()!!)
        val authToken = authResult.getOrNull()!!

        runCatching {
            val payload = JSONObject().apply {
                put("track_id", trackId)
            }
            val response = postJson("$BASE_URL/track/get", payload, mapOf("X-User-Auth-Token" to authToken)) ?: throw IllegalStateException("Empty track response")
            QobuzTrack.fromJson(response.optJSONObject("track")).takeIf { it != null } ?: throw IllegalStateException("Invalid track response")
        }
    }

    /**
     * Get album metadata by ID.
     */
    suspend fun getAlbum(albumId: String): Result<QobuzAlbum> = withContext(Dispatchers.IO) {
        val authResult = getValidAuthToken()
        if (authResult.isFailure) return@withContext Result.failure(authResult.exceptionOrNull()!!)
        val authToken = authResult.getOrNull()!!

        runCatching {
            val payload = JSONObject().apply {
                put("album_id", albumId)
            }
            val response = postJson("$BASE_URL/album/get", payload, mapOf("X-User-Auth-Token" to authToken)) ?: throw IllegalStateException("Empty album response")
            QobuzAlbum.fromJson(response.optJSONObject("album")).takeIf { it != null } ?: throw IllegalStateException("Invalid album response")
        }
    }

    /**
     * Get artist metadata by ID.
     */
    suspend fun getArtist(artistId: String): Result<QobuzArtist> = withContext(Dispatchers.IO) {
        val authResult = getValidAuthToken()
        if (authResult.isFailure) return@withContext Result.failure(authResult.exceptionOrNull()!!)
        val authToken = authResult.getOrNull()!!

        runCatching {
            val payload = JSONObject().apply {
                put("artist_id", artistId)
            }
            val response = postJson("$BASE_URL/artist/get", payload, mapOf("X-User-Auth-Token" to authToken)) ?: throw IllegalStateException("Empty artist response")
            QobuzArtist.fromJson(response.optJSONObject("artist")).takeIf { it != null } ?: throw IllegalStateException("Invalid artist response")
        }
    }

    private suspend fun getValidAuthToken(): Result<String> = withContext(Dispatchers.IO) {
        // Prefer user token, fall back to app token
        if (userAuthToken != null && System.currentTimeMillis() < userAuthTokenExpiry) {
            return@withContext Result.success(userAuthToken!!)
        }
        if (appAuthToken != null && System.currentTimeMillis() < appAuthTokenExpiry) {
            return@withContext Result.success(appAuthToken!!)
        }
        // Try to authenticate user with stored credentials
        val userAuthResult = ensureUserAuthenticated()
        if (userAuthResult.isSuccess) {
            return@withContext userAuthResult
        }
        // Fall back to app token
        return@withContext authenticateApp()
    }

    private fun postJson(
        urlString: String,
        payload: JSONObject,
        extraHeaders: Map<String, String> = emptyMap()
    ): JSONObject? {
        val url = URL(urlString)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = DEFAULT_TIMEOUT_MS
            readTimeout = DEFAULT_TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", DEFAULT_USER_AGENT)
            setRequestProperty("X-App-Id", appId)
            // Add Qobuz signature
            val timestamp = (System.currentTimeMillis() / 1000).toString()
            setRequestProperty("X-Timestamp", timestamp)
            val sig = generateSignature(payload.toString(), timestamp)
            setRequestProperty("X-Signature", sig)
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
            val responseCode = conn.responseCode
            if (responseCode !in 200..299) {
                val errorBody = conn.errorStream?.bufferedReader()?.readText() ?: ""
                Log.w(TAG, "Qobuz API HTTP $responseCode: $errorBody")
                return null
            }
            val responseText = conn.inputStream.bufferedReader().readText()
            return JSONObject(responseText)
        } catch (e: Exception) {
            Log.e(TAG, "Qobuz API request failed: ${e.message}", e)
            return null
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Generate Qobuz API signature (HMAC-SHA256 of payload + timestamp with app_secret).
     */
    private fun generateSignature(payload: String, timestamp: String): String {
        val message = payload + timestamp
        val key = SecretKeySpec(appSecret.toByteArray(), "HmacSHA256")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(key)
        val hash = mac.doFinal(message.toByteArray())
        return Base64.encodeToString(hash, Base64.NO_WRAP)
    }

    fun clearAuthTokens() {
        userAuthToken = null
        userAuthTokenExpiry = 0
        appAuthToken = null
        appAuthTokenExpiry = 0
    }
}

/**
 * Data class for Qobuz Track.
 */
data class QobuzTrack(
    val id: String,
    val title: String,
    val artist: QobuzArtist,
    val album: QobuzAlbum?,
    val duration: Long, // seconds
    val coverUrl: String,
    val isExplicit: Boolean,
    val maximumFormatId: Int,
    val maximumSamplingRate: Double,
    val maximumBitDepth: Int
) {
    companion object {
        fun fromJson(json: JSONObject?): QobuzTrack? = json?.let {
            val id = it.optString("id", "").takeIf { it.isNotBlank() } ?: return null
            val title = it.optString("title", "Unknown Title")
            val artist = QobuzArtist.fromJson(it.optJSONObject("performer")) ?: QobuzArtist(id = "", name = it.optString("performer", "Unknown Artist"))
            val album = QobuzAlbum.fromJson(it.optJSONObject("album"))
            val duration = it.optLong("duration", 0L)
            val coverUrl = it.optString("image", "").let { img ->
                if (img.isBlank()) album?.coverUrl ?: "" else img
            }
            val isExplicit = it.optBoolean("explicit", false)
            val maximumFormatId = it.optInt("maximum_format_id", 5)
            val maximumSamplingRate = it.optDouble("maximum_sampling_rate", 44100.0)
            val maximumBitDepth = it.optInt("maximum_bit_depth", 16)
            QobuzTrack(id, title, artist, album, duration, coverUrl, isExplicit, maximumFormatId, maximumSamplingRate, maximumBitDepth)
        }
    }
}

/**
 * Data class for Qobuz Album.
 */
data class QobuzAlbum(
    val id: String,
    val title: String,
    val artist: QobuzArtist,
    val coverUrl: String,
    val releaseDate: String,
    val tracksCount: Int,
    val duration: Long
) {
    companion object {
        fun fromJson(json: JSONObject?): QobuzAlbum? = json?.let {
            val id = it.optString("id", "").takeIf { it.isNotBlank() } ?: return null
            val title = it.optString("title", "Unknown Album")
            val artist = QobuzArtist.fromJson(it.optJSONObject("performer")) ?: QobuzArtist(id = "", name = it.optString("performer", "Unknown Artist"))
            val coverUrl = it.optString("image", "").let { img ->
                if (img.isBlank()) it.optString("image_large", "") else img
            }
            val releaseDate = it.optString("released_at", "")
            val tracksCount = it.optInt("tracks_count", 0)
            val duration = it.optLong("duration", 0L)
            QobuzAlbum(id, title, artist, coverUrl, releaseDate, tracksCount, duration)
        }
    }
}

/**
 * Data class for Qobuz Artist.
 */
data class QobuzArtist(
    val id: String,
    val name: String,
    val coverUrl: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject?): QobuzArtist? = json?.let {
            val id = it.optString("id", "").takeIf { it.isNotBlank() } ?: return null
            val name = it.optString("name", "Unknown Artist")
            val coverUrl = it.optString("image", "")
            QobuzArtist(id, name, coverUrl)
        }
    }
}

/**
 * Data class for Qobuz Stream URL response.
 */
data class QobuzStreamUrl(
    val url: String,
    val formatId: Int,
    val samplingRate: Double,
    val bitDepth: Int,
    val codec: String, // "FLAC" or "ALAC"
    val expiresAt: Long, // epoch milliseconds
    val bitrate: Int // in bps
) {
    companion object {
        fun fromJson(json: JSONObject): QobuzStreamUrl? {
            val url = json.optString("url", "").takeIf { it.isNotBlank() } ?: return null
            val formatId = json.optInt("format_id", 5)
            val samplingRate = json.optDouble("sampling_rate", 44100.0)
            val bitDepth = json.optInt("bit_depth", 16)
            val codec = when (formatId) {
                in 5..7 -> "FLAC"
                in 11..13 -> "ALAC"
                else -> "FLAC"
            }
            val expiresAt = json.optLong("expiration", 0L).let {
                if (it > 0) {
                    // Expiration is typically a Unix timestamp in seconds
                    if (it < 10_000_000_000L) it * 1000L else it
                } else {
                    System.currentTimeMillis() + 240_000L // 4 minutes fallback
                }
            }
            val bitrate = json.optInt("bitrate", 0)
            return QobuzStreamUrl(url, formatId, samplingRate, bitDepth, codec, expiresAt, bitrate)
        }
    }

    val mimeType: String
        get() = when (codec) {
            "FLAC" -> "audio/flac"
            "ALAC" -> "audio/alac"
            else -> "audio/flac"
        }

    val codecBadge: String
        get() = buildString {
            append(codec)
            if (bitDepth > 0) append(" • ${bitDepth}-bit")
            if (samplingRate > 0) append(" • ${samplingRate / 1000.0} kHz")
        }
}

/**
 * Simple in-memory store for user's credential tier (max quality available).
 */
object QobuzCredentialStore {
    private const val PREFS = "vybe_app_settings"
    private const val KEY_CREDENTIAL_TIER = "qobuz_credential_tier"

    fun saveCredentialTier(context: Context, tier: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CREDENTIAL_TIER, tier)
            .apply()
    }

    fun getCredentialTier(context: Context): Int {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_CREDENTIAL_TIER, 5) // Default to FLAC 16/44.1
    }

    fun clearCredentialTier(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CREDENTIAL_TIER)
            .apply()
    }
}