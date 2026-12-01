package com.example.kilo.streaming

import android.content.Context
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * The central Hybrid Orchestrator for KILO.
 * Searches all enabled sources (YouTube Music, Spotify Web Bridge, BitChord FLAC addons)
 * and resolves streams through the user's priority chain.
 */
object HybridEngine {
    private const val TAG = "KiloHybridEngine"

    interface LegacyYouTubeBridge {
        suspend fun searchSongs(query: String): List<HybridTrack>
        suspend fun resolveYouTubeStream(videoId: String): ResolvedStream?
    }

    /** Playback data for song recovery operations. */
    data class PlaybackData(
        val videoDetails: VideoDetails? = null
    )

    /** Video details from YouTube. */
    data class VideoDetails(
        val videoId: String = "",
        val title: String = "",
        val lengthSeconds: Int = 0,
        val author: String = "",
        val viewCount: Long = 0,
        val thumbnailUrl: String = ""
    )

    @Volatile
    private var ytBridge: LegacyYouTubeBridge? = null

    private val activeLeaseCache = ConcurrentHashMap<String, ResolvedStream>()
    private val streamUrlCache = ConcurrentHashMap<String, String>()
    private val authFingerprintCache = ConcurrentHashMap<String, String>()
    private val relatedSongsCache = ConcurrentHashMap<String, List<HybridTrack>>()
    private val trackDurationCache = ConcurrentHashMap<String, Long>()

    fun attachYouTubeBridge(bridge: LegacyYouTubeBridge) {
        ytBridge = bridge
    }

    suspend fun searchHybrid(
        context: Context,
        query: String,
        limitPerSource: Int = 15
    ): List<HybridTrack> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()

        val appCtx = context.applicationContext
        HybridSourceRegistry.ensureInitialized(appCtx)

        val activeConfigs = HybridSourceRegistry.sources.value
            .filter { it.enabled }
            .sortedBy { it.priority }

        if (activeConfigs.isEmpty()) return@withContext emptyList()

        val resultsByPriority: List<List<HybridTrack>> = coroutineScope {
            activeConfigs.map { cfg ->
                async {
                    runCatching {
                        when (cfg.type) {
                            SourceType.YOUTUBE -> {
                                ytBridge?.searchSongs(cleanQuery)?.take(limitPerSource).orEmpty()
                            }
                            SourceType.SPOTIFY, SourceType.ADDON_MANIFEST -> {
                                HybridSourceRegistry.getProvider(cfg.id)
                                    ?.search(cleanQuery, limitPerSource)
                                    .orEmpty()
                            }
                            SourceType.LOCAL -> emptyList()
                        }
                    }.getOrElse { err ->
                        Log.w(TAG, "Hybrid search skipped for ${cfg.name}: ${err.message}")
                        emptyList()
                    }
                }
            }.awaitAll()
        }

        val seenSignatures = LinkedHashSet<String>()
        val merged = mutableListOf<HybridTrack>()

        for (sourceList in resultsByPriority) {
            for (track in sourceList) {
                val signature = "${track.title.lowercase().trim()}|${track.artist.lowercase().trim()}"
                if (seenSignatures.add(signature)) {
                    merged.add(track)
                }
            }
        }
        merged
    }

    suspend fun resolvePlayableStream(
        context: Context,
        canonicalId: String,
        title: String,
        artist: String,
        durationMs: Long,
        preferLossless: Boolean = true,
        forceRefresh: Boolean = false
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        HybridSourceRegistry.ensureInitialized(appCtx)

        if (forceRefresh) {
            activeLeaseCache.remove(canonicalId)
        } else {
            activeLeaseCache[canonicalId]
                ?.takeIf { it.expiresAtEpochMs > System.currentTimeMillis() + 15_000L }
                ?.let { return@withContext it }
        }

        val (sourcePrefix, rawId) = HybridTrack.parsePrefix(canonicalId)
        val orderedSources = HybridSourceRegistry.sources.value
            .filter { it.enabled }
            .sortedBy { it.priority }

        if (preferLossless) {
            for (cfg in orderedSources.filter { it.type == SourceType.ADDON_MANIFEST && it.supportsLossless }) {
                val provider = HybridSourceRegistry.getProvider(cfg.id) ?: continue
                if (forceRefresh) provider.invalidateTrack(canonicalId)
                val lease = provider.resolveStream(
                    trackId = canonicalId,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    preferLossless = true
                )
                if (lease != null) {
                    activeLeaseCache[canonicalId] = lease
                    return@withContext lease
                }
            }
        }

        if (sourcePrefix != HybridSourceRegistry.SOURCE_ID_YOUTUBE &&
            sourcePrefix != HybridSourceRegistry.SOURCE_ID_SPOTIFY
        ) {
            HybridSourceRegistry.getProvider(sourcePrefix)?.let { nativeProvider ->
                if (forceRefresh) nativeProvider.invalidateTrack(canonicalId)
                val lease = nativeProvider.resolveStream(
                    trackId = canonicalId,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    preferLossless = preferLossless
                )
                if (lease != null) {
                    activeLeaseCache[canonicalId] = lease
                    return@withContext lease
                }
            }
        }

        val ytVideoId = if (sourcePrefix == HybridSourceRegistry.SOURCE_ID_YOUTUBE && rawId.isNotBlank()) {
            rawId
        } else {
            val lookupQuery = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
            ytBridge?.searchSongs(lookupQuery)?.firstOrNull()?.rawId.orEmpty()
        }

        if (ytVideoId.isNotBlank()) {
            val ytLease = ytBridge?.resolveYouTubeStream(ytVideoId)
            if (ytLease != null) {
                activeLeaseCache[canonicalId] = ytLease
                return@withContext ytLease
            }
        }

        null
    }

    suspend fun fetchSpotifyHomeTracks(context: Context): List<HybridTrack> {
        val appCtx = context.applicationContext
        HybridSourceRegistry.ensureInitialized(appCtx)
        if (!HybridSourceRegistry.isSpotifyEnabled(appCtx)) return emptyList()
        val provider = HybridSourceRegistry.getProvider(HybridSourceRegistry.SOURCE_ID_SPOTIFY)
                as? SpotifyCatalogBridgeProvider ?: return emptyList()
        return provider.fetchHomeRecommendations(25)
    }

    suspend fun fetchSpotifyLikedTracks(context: Context): List<HybridTrack> {
        val appCtx = context.applicationContext
        HybridSourceRegistry.ensureInitialized(appCtx)
        if (!HybridSourceRegistry.isSpotifyEnabled(appCtx)) return emptyList()
        val provider = HybridSourceRegistry.getProvider(HybridSourceRegistry.SOURCE_ID_SPOTIFY)
                as? SpotifyCatalogBridgeProvider ?: return emptyList()
        return provider.fetchLikedTracks(50)
    }

    suspend fun fetchSpotifyUserPlaylists(context: Context): List<SpotifyPlaylistSummary> {
        val appCtx = context.applicationContext
        HybridSourceRegistry.ensureInitialized(appCtx)
        if (!HybridSourceRegistry.isSpotifyEnabled(appCtx)) return emptyList()
        val provider = HybridSourceRegistry.getProvider(HybridSourceRegistry.SOURCE_ID_SPOTIFY)
                as? SpotifyCatalogBridgeProvider ?: return emptyList()
        return provider.fetchUserPlaylists(30)
    }

    suspend fun fetchSpotifyPlaylistTracks(context: Context, playlistId: String): List<HybridTrack> {
        val appCtx = context.applicationContext
        HybridSourceRegistry.ensureInitialized(appCtx)
        val provider = HybridSourceRegistry.getProvider(HybridSourceRegistry.SOURCE_ID_SPOTIFY)
                as? SpotifyCatalogBridgeProvider ?: return emptyList()
        return provider.fetchPlaylistTracks(playlistId, 100)
    }

    fun invalidateStream(canonicalId: String) {
        activeLeaseCache.remove(canonicalId)
        val (prefix, _) = HybridTrack.parsePrefix(canonicalId)
        HybridSourceRegistry.getProvider(prefix)?.invalidateTrack(canonicalId)
    }

    /** Fetch video duration from YouTube. */
    suspend fun fetchVideoDuration(videoId: String): Int? = withContext(Dispatchers.IO) {
        // TODO: Implement actual YouTube duration fetch
        null
    }

    /** Update local track duration in database. */
    fun updateLocalTrackDuration(canonicalId: String, durationMs: Long) {
        trackDurationCache[canonicalId] = durationMs
    }

    /** Check if related songs are cached for a track. */
    fun hasRelatedSongs(canonicalId: String): Boolean {
        return relatedSongsCache.containsKey(canonicalId)
    }

    /** Fetch related songs from YouTube. */
    suspend fun fetchRelatedSongs(context: Context, canonicalId: String): List<HybridTrack> = withContext(Dispatchers.IO) {
        // TODO: Implement actual related songs fetch
        emptyList()
    }

    /** Store related songs in cache. */
    fun storeRelatedSongs(canonicalId: String, relatedSongs: List<HybridTrack>) {
        relatedSongsCache[canonicalId] = relatedSongs
    }

    /** Get current auth fingerprint for stream URLs. */
    fun getAuthFingerprint(): String {
        return authFingerprintCache.values.firstOrNull() ?: ""
    }

    /** Check if stream URL is expired or near expiry. */
    fun isExpiredOrNearExpiredStreamUrl(url: String): Boolean {
        val cachedUrl = streamUrlCache.values.firstOrNull { it == url }
        return cachedUrl == null // Treat unknown URLs as potentially expired
    }

    /** Invalidate cached stream URLs for a media ID. */
    fun invalidateCachedStreamUrls(mediaId: String) {
        streamUrlCache.remove(mediaId)
    }

    /** Clear all playback auth caches. */
    fun clearPlaybackAuthCaches() {
        authFingerprintCache.clear()
        streamUrlCache.clear()
    }

    /** Check if error is a bot detection exception. */
    fun isBotDetectionException(error: PlaybackException): Boolean {
        // TODO: Implement actual bot detection check
        return false
    }

    /** Check if error is a bad stream player response exception. */
    fun isBadStreamPlayerResponseException(error: PlaybackException): Boolean {
        // TODO: Implement actual bad response check
        return false
    }

    /** Recover from bad stream player response. */
    fun recoverFromBadStreamPlayerResponse(mediaId: String) {
        // TODO: Implement recovery logic
        invalidateCachedStreamUrls(mediaId)
    }
}