package com.example.kilo.streaming

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Qobuz AudioSourceProvider implementing FLAC/Hi-Res lossless streaming.
 * Uses QobuzApi for authentication, search, and stream URL resolution.
 */
class QobuzSourceProvider(
    context: Context,
    override val config: ConfiguredSource
) : AudioSourceProvider {

    private val appContext = context.applicationContext
    private val streamCache = ConcurrentHashMap<String, ResolvedStream>()
    private val negativeCache = ConcurrentHashMap<String, Long>()
    private val apiInitialized = AtomicBoolean(false)
    private var qobuzApi: QobuzApi? = null

    companion object {
        private const val TAG = "KiloQobuzProvider"
        private const val SOURCE_ID_QOBUZ = "qobuz"
        private const val KEY_QOBUZ_APP_ID = "qobuz_app_id"
        private const val KEY_QOBUZ_APP_SECRET = "qobuz_app_secret"
        private const val KEY_QOBUZ_USER_EMAIL = "qobuz_user_email"
        private const val KEY_QOBUZ_USER_PASSWORD = "qobuz_user_password"

        /**
         * Save Qobuz credentials (encrypted via Tink).
         */
        fun saveCredentials(
            context: Context,
            appId: String,
            appSecret: String,
            userEmail: String,
            userPassword: String
        ) {
            val appCtx = context.applicationContext
            val registry = HybridSourceRegistry
            registry.ensureInitialized(appCtx)

            val encryptedAppId = registry.encrypt(appId.trim())
            val encryptedAppSecret = registry.encrypt(appSecret.trim())
            val encryptedEmail = registry.encrypt(userEmail.trim())
            val encryptedPassword = registry.encrypt(userPassword.trim())

            val prefs = appCtx.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE).edit()
            prefs.putString(KEY_QOBUZ_APP_ID, encryptedAppId)
            prefs.putString(KEY_QOBUZ_APP_SECRET, encryptedAppSecret)
            prefs.putString(KEY_QOBUZ_USER_EMAIL, encryptedEmail)
            prefs.putString(KEY_QOBUZ_USER_PASSWORD, encryptedPassword)
            prefs.apply()

            // Clear any cached API instance to force re-initialization
            QobuzApi.clearInstance(appId.trim(), appSecret.trim())
            QobuzCredentialStore.clearCredentialTier(appCtx)

            Log.d(TAG, "Qobuz credentials saved (encrypted)")
        }

        fun clearCredentials(context: Context) {
            val appCtx = context.applicationContext
            val prefs = appCtx.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE).edit()
            prefs.remove(KEY_QOBUZ_APP_ID)
            prefs.remove(KEY_QOBUZ_APP_SECRET)
            prefs.remove(KEY_QOBUZ_USER_EMAIL)
            prefs.remove(KEY_QOBUZ_USER_PASSWORD)
            prefs.apply()

            QobuzCredentialStore.clearCredentialTier(appCtx)
            Log.d(TAG, "Qobuz credentials cleared")
        }

        fun hasCredentials(context: Context): Boolean {
            val prefs = context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
            return prefs.getString(KEY_QOBUZ_APP_ID, "")!!.isNotBlank() &&
                   prefs.getString(KEY_QOBUZ_APP_SECRET, "")!!.isNotBlank() &&
                   prefs.getString(KEY_QOBUZ_USER_EMAIL, "")!!.isNotBlank() &&
                   prefs.getString(KEY_QOBUZ_USER_PASSWORD, "")!!.isNotBlank()
        }

        fun getStoredCredentials(context: Context): QobuzCredentials? {
            val registry = HybridSourceRegistry
            registry.ensureInitialized(context)

            val prefs = context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
            val appId = registry.decrypt(prefs.getString(KEY_QOBUZ_APP_ID, "") ?: "")
            val appSecret = registry.decrypt(prefs.getString(KEY_QOBUZ_APP_SECRET, "") ?: "")
            val userEmail = registry.decrypt(prefs.getString(KEY_QOBUZ_USER_EMAIL, "") ?: "")
            val userPassword = registry.decrypt(prefs.getString(KEY_QOBUZ_USER_PASSWORD, "") ?: "")

            if (appId.isNullOrBlank() || appSecret.isNullOrBlank() || userEmail.isNullOrBlank() || userPassword.isNullOrBlank()) {
                return null
            }
            return QobuzCredentials(appId!!, appSecret!!, userEmail!!, userPassword!!)
        }
    }

    override suspend fun search(query: String, limit: Int): List<HybridTrack> = withContext(Dispatchers.IO) {
        if (!config.enabled || query.isBlank()) return@withContext emptyList()
        ensureApiInitialized() ?: return@withContext emptyList()

        val api = qobuzApi!!
        val result = api.searchTracks(query, limit)
        if (result.isFailure) {
            Log.w(TAG, "Qobuz search failed: ${result.exceptionOrNull()?.message}")
            return@withContext emptyList()
        }

        result.getOrNull()?.map { track ->
            val durationMs = track.duration * 1000L
            val artistName = track.artist.name
            val albumTitle = track.album?.title ?: "Qobuz"
            val coverUrl = track.coverUrl.ifBlank { track.album?.coverUrl ?: "" }
            val formatInfo = when (track.maximumFormatId) {
                in 5..7 -> "FLAC ${track.maximumBitDepth}-bit/${(track.maximumSamplingRate / 1000).toInt()}kHz"
                in 11..13 -> "ALAC ${track.maximumBitDepth}-bit/${(track.maximumSamplingRate / 1000).toInt()}kHz"
                else -> "FLAC 16-bit/44kHz"
            }
            HybridTrack(
                canonicalId = "${SOURCE_ID_QOBUZ}:${track.id}",
                rawId = track.id,
                sourceId = config.id,
                title = track.title,
                artist = artistName,
                album = albumTitle,
                coverUrl = coverUrl,
                durationMs = durationMs,
                codecBadge = "$formatInfo • ${config.name}",
                isLossless = true,
                isExplicit = track.isExplicit
            )
        } ?: emptyList()
    }

    override suspend fun resolveStream(
        trackId: String,
        title: String,
        artist: String,
        durationMs: Long,
        preferLossless: Boolean
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext null
        ensureApiInitialized() ?: return@withContext null

        val (prefix, strippedId) = HybridTrack.parsePrefix(trackId)
        val isNativeId = prefix == SOURCE_ID_QOBUZ || prefix == config.id
        val cacheKey = if (isNativeId) "${SOURCE_ID_QOBUZ}:$strippedId" else "${SOURCE_ID_QOBUZ}:$title|$artist"

        // Check positive cache
        streamCache[cacheKey]?.takeIf { it.expiresAtEpochMs > System.currentTimeMillis() + 30_000L }?.let {
            return@withContext it
        }
        // Check negative cache
        if ((negativeCache[cacheKey] ?: 0L) > System.currentTimeMillis()) return@withContext null

        val api = qobuzApi!!
        var resolvedTrackId = if (isNativeId) strippedId else ""

        // If not native ID, search by metadata
        if (resolvedTrackId.isBlank()) {
            if (title.isBlank()) return@withContext null
            val searchQuery = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
            val searchResult = api.searchTracks(searchQuery, limit = 5)
            if (searchResult.isFailure) {
                negativeCache[cacheKey] = System.currentTimeMillis() + 60_000L
                return@withContext null
            }
            val targetSec = durationMs / 1000.0
            resolvedTrackId = searchResult.getOrNull()?.filterNotNull()
                ?.filter { track ->
                    val titleOk = normalize(track.title) == normalize(title)
                    val artistOk = artist.isBlank() || normalize(track.artist.name) == normalize(artist)
                    val sec = track.duration.toDouble()
                    val durationOk = targetSec <= 0.0 || (sec > 0.0 && abs(sec - targetSec) <= 8.0)
                    titleOk && artistOk && durationOk
                }
                ?.minByOrNull { abs(it.duration.toDouble() - targetSec) }
                ?.id
                ?: run {
                    negativeCache[cacheKey] = System.currentTimeMillis() + 60_000L
                    return@withContext null
                }
        }

        // Get stream URL
        val streamResult = api.getTrackStreamUrl(resolvedTrackId, preferLossless)
        if (streamResult.isFailure) {
            negativeCache[cacheKey] = System.currentTimeMillis() + 60_000L
            Log.w(TAG, "Qobuz stream URL resolution failed for $resolvedTrackId: ${streamResult.exceptionOrNull()?.message}")
            return@withContext null
        }

        val streamUrl = streamResult.getOrNull() ?: run {
            negativeCache[cacheKey] = System.currentTimeMillis() + 60_000L
            return@withContext null
        }

        // Validate URL
        val parsedUrl = try { URL(streamUrl.url) } catch (e: Exception) {
            negativeCache[cacheKey] = System.currentTimeMillis() + 60_000L
            return@withContext null
        }
        if (parsedUrl.protocol != "https") {
            negativeCache[cacheKey] = System.currentTimeMillis() + 60_000L
            return@withContext null
        }

        // Build ResolvedStream
        val lease = ResolvedStream(
            url = streamUrl.url,
            codec = streamUrl.codecBadge,
            userAgent = "KILO/3.6 (Android; Qobuz FLAC Client)",
            requestHeaders = emptyMap(), // Qobuz stream URLs are signed and don't need extra headers
            bitrateKbps = if (streamUrl.bitrate > 0) streamUrl.bitrate / 1000 else 0,
            durationMs = durationMs,
            expiresAtEpochMs = streamUrl.expiresAt,
            videoId = trackId,
            clientId = config.id,
            mime = streamUrl.mimeType,
            origin = StreamOrigin.LOSSLESS
        )

        streamCache[cacheKey] = lease
        negativeCache.remove(cacheKey)
        lease
    }

    override fun invalidateTrack(trackId: String) {
        val (_, stripped) = HybridTrack.parsePrefix(trackId)
        streamCache.keys.filter { it.endsWith(":$stripped") }.forEach { streamCache.remove(it) }
    }

    /**
     * Initialize Qobuz API with stored credentials.
     */
    private fun ensureApiInitialized(): Boolean {
        if (apiInitialized.get()) return qobuzApi != null
        return try {
            val prefs = appContext.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
            val encryptedAppId = prefs.getString(KEY_QOBUZ_APP_ID, "") ?: ""
            val encryptedAppSecret = prefs.getString(KEY_QOBUZ_APP_SECRET, "") ?: ""
            val encryptedUserEmail = prefs.getString(KEY_QOBUZ_USER_EMAIL, "") ?: ""
            val encryptedUserPassword = prefs.getString(KEY_QOBUZ_USER_PASSWORD, "") ?: ""

            if (encryptedAppId.isBlank() || encryptedAppSecret.isBlank() || encryptedUserEmail.isBlank() || encryptedUserPassword.isBlank()) {
                Log.w(TAG, "Qobuz credentials not configured")
                apiInitialized.set(true)
                qobuzApi = null
                return false
            }

            val registry = HybridSourceRegistry
            registry.ensureInitialized(appContext)
            val appId = registry.decrypt(encryptedAppId) ?: ""
            val appSecret = registry.decrypt(encryptedAppSecret) ?: ""
            val userEmail = registry.decrypt(encryptedUserEmail) ?: ""
            val userPassword = registry.decrypt(encryptedUserPassword) ?: ""

            if (appId.isBlank() || appSecret.isBlank() || userEmail.isBlank() || userPassword.isBlank()) {
                Log.w(TAG, "Qobuz credentials decryption failed")
                apiInitialized.set(true)
                qobuzApi = null
                return false
            }

            qobuzApi = QobuzApi.getInstance(appContext, appId, appSecret)
            qobuzApi?.setUserCredentials(userEmail, userPassword)
            apiInitialized.set(true)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Qobuz API: ${e.message}", e)
            apiInitialized.set(true)
            qobuzApi = null
            false
        }
    }

    private fun normalize(value: String): String = value.lowercase()
        .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
}

data class QobuzCredentials(
    val appId: String,
    val appSecret: String,
    val userEmail: String,
    val userPassword: String
)