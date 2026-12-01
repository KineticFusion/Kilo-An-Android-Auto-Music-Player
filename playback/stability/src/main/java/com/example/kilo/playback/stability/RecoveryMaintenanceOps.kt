package com.example.kilo.playback.stability

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.kilo.streaming.HybridEngine
import com.example.kilo.streaming.StreamInfo
import timber.log.Timber

/**
 * Maintenance operations for playback recovery: song recovery, cache trimming, automix cache listening.
 * Ported from YumaPlayer's RecoveryMaintenanceOps.
 */
object RecoveryMaintenanceOps {
    /**
     * Recovers song metadata from YouTube and stores it locally.
     * Fetches duration and related songs if missing.
     */
    suspend fun recoverSong(
        mediaId: String,
        findNextMediaItemById: (String) -> MediaItem?,
        playbackData: HybridEngine.PlaybackData? = null,
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    ) {
        withContext(ioDispatcher) {
            // Get metadata from queue or fetch from YouTube
            val mediaMetadata =
                withContext(mainDispatcher) {
                    findNextMediaItemById(mediaId)?.mediaMetadata
                } ?: return@withContext

            val metadataDuration = mediaMetadata.durationMs ?: C.TIME_UNSET
            val resolvedDuration = if (metadataDuration != C.TIME_UNSET && metadataDuration > 0) {
                metadataDuration.toInt()
            } else {
                playbackData?.videoDetails?.lengthSeconds
                    ?: HybridEngine.fetchVideoDuration(mediaId)
                    ?: -1
            }

            // Update local metadata with recovered duration
            if (resolvedDuration > 0 && resolvedDuration.toLong() != (mediaMetadata.durationMs ?: C.TIME_UNSET)) {
                HybridEngine.updateLocalTrackDuration(mediaId, resolvedDuration.toLong())
            }

            // Fetch related songs for radio/automix if not already cached
            if (!HybridEngine.hasRelatedSongs(mediaId)) {
                val relatedSongs = HybridEngine.fetchRelatedSongs(context, mediaId)
                if (relatedSongs.isNotEmpty()) {
                    HybridEngine.storeRelatedSongs(mediaId, relatedSongs)
                }
            }
        }
    }

    /**
     * Trims the player cache to the specified byte limit by evicting oldest entries.
     */
    suspend fun trimPlayerCacheToBytes(
        limitBytes: Long,
        cacheOps: PlaybackRecoveryEngine.CacheOps,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        if (limitBytes <= 0L) return

        withContext(ioDispatcher) {
            val currentSpace = runCatching { cacheOps.playerCache.cacheSpace }.getOrNull() ?: 0L
            var totalBytes = if (currentSpace > 0L) currentSpace else cacheOps.getPlayerCacheDirectorySizeBytes()
            if (totalBytes <= limitBytes) return@withContext

            data class Candidate(
                val key: String,
                val lastTouchTimestamp: Long,
                val sizeBytes: Long,
            )

            val candidates =
                runCatching {
                    cacheOps.playerCache.keys
                        .mapNotNull { key ->
                            runCatching {
                                val spans = cacheOps.playerCache.getCachedSpans(key)
                                if (spans.isEmpty()) return@runCatching null
                                val oldestTouch = spans.minOf { it.lastTouchTimestamp }
                                val sizeBytes = spans.sumOf { it.length }
                                Candidate(key = key, lastTouchTimestamp = oldestTouch, sizeBytes = sizeBytes)
                            }.getOrNull()
                        }.sortedBy { it.lastTouchTimestamp }
                }.getOrNull().orEmpty()

            for (candidate in candidates) {
                if (totalBytes <= limitBytes) break
                val removedSize = candidate.sizeBytes.coerceAtLeast(0L)
                runCatching { cacheOps.playerCache.removeResource(candidate.key) }
                totalBytes -= removedSize
            }
        }
    }

    /** Tracks registered cache keys for automix/offline content. */
    val registeredCacheKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Creates a cache listener that tracks automix/FLAC content spans.
     */
    fun createAutomixCacheListener(
        playerCache: Cache,
        tag: String = "MediaService",
        flacCacheKeyPrefix: String = "flac_",
        onSpanAdded: (cache: Cache, key: String, mediaId: String) -> Unit,
    ): Cache.Listener =
        object : Cache.Listener {
            override fun onSpanAdded(cache: Cache, span: CacheSpan) {
                val key = span.key
                Timber.tag(tag).d("Automix cache onSpanAdded key=$key length=${span.length} cached=${cache.isCached(key, span.position, span.length)}")
                val mediaId =
                    if (key.startsWith(flacCacheKeyPrefix)) {
                        key.removePrefix(flacCacheKeyPrefix)
                    } else {
                        key
                    }
                if (mediaId.isNotBlank()) {
                    onSpanAdded(cache, key, mediaId)
                }
            }

            override fun onSpanRemoved(cache: Cache, span: CacheSpan) {}

            override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {}
        }
}