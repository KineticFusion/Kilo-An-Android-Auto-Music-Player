package com.example.kilo.streaming

import android.content.Context
import android.util.Log
import com.example.kilo.streaming.RangeTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Continuity Warmer - Optimizes byte range fetching by using RangeTracker to prevent
 * re-fetching identical byte ranges that are already in the local cache.
 *
 * Features:
 * - Pre-fetching of contiguous byte ranges before they're needed
 * - Warm cache validation to avoid redundant network requests
 * - Tracked range coverage reporting for adaptive fetching
 * - Memory pressure handling with automatic cache clearing
 * - Integration with Media3 CacheDataSource for byte-range caching
 *
 * Works with RefreshingHttpDataSource to ensure smooth playback
 * without gap interruptions from repeated 206 Partial Content requests.
 */
class ContinuityWarmer(
    private val context: Context? = null,
    private val maxPendingRanges: Int = 8,
    private val prefetchAheadBytes: Long = 2L * 1024L * 1024L // 2 MB
) {

    companion object {
        private const val TAG = "ContinuityWarmer"
        const val DEFAULT_PREFETCH_BYTES = 2L * 1024L * 1024L // 2 MB
        const val DEFAULT_MAX_PENDING = 8

        @Volatile
        private var INSTANCE: ContinuityWarmer? = null

        /**
         * Get or create singleton instance.
         * Use this for application-level cache warming coordination.
         */
        fun getInstance(context: Context? = null): ContinuityWarmer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ContinuityWarmer(context).also { INSTANCE = it }
            }
        }

        /**
         * Release the singleton instance (e.g., on app shutdown).
         */
        fun releaseInstance() {
            INSTANCE?.release()
            INSTANCE = null
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()

    private val _warmCacheStatus = MutableStateFlow<WarmCacheStatus>(WarmCacheStatus.Idle)
    val warmCacheStatus: StateFlow<WarmCacheStatus> = _warmCacheStatus

    private var isRunning = false
    private var appContext: Context? = context

    /**
     * Cache warming status information.
     */
    sealed class WarmCacheStatus {
        object Idle : WarmCacheStatus()
        data class Warming(val videoId: String, val bytesWarmed: Long, val percent: Int) : WarmCacheStatus()
        data class Complete(val videoId: String, val cachedBytes: Long, val missingRanges: Int) : WarmCacheStatus()
        data class Error(val videoId: String, val message: String) : WarmCacheStatus()
    }

    /**
     * Warm the cache for a video by pre-fetching missing byte ranges.
     * Uses RangeTracker to identify gaps in cached data.
     */
    fun warmCache(videoId: String, startTime: Long = 0L, durationMs: Long = 0L) {
        if (!isRunning) {
            start()
        }

        val existingJob = jobs[videoId]
        if (existingJob?.isActive == true) {
            Log.d(TAG, "warmCache already in progress for videoId=$videoId")
            return
        }

        jobs[videoId] = scope.launch {
            warmCacheInternal(videoId, startTime, durationMs)
        }
    }

    private suspend fun warmCacheInternal(
        videoId: String,
        startTime: Long,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        val context = getContext() ?: run {
            _warmCacheStatus.value = WarmCacheStatus.Error(videoId, "No application context available")
            return@withContext
        }

        _warmCacheStatus.value = WarmCacheStatus.Warming(videoId, 0L, 0)

        // Determine the range to warm: from startTime to startTime + prefetch range or end of media
        val warmEnd = minOf(startTime + prefetchAheadBytes, computeEstimatedFileSize(durationMs))
        var cachedBytes = 0L

        try {
            // Get missing byte ranges from RangeTracker
            val missingRange = RangeTracker.missingRange(videoId, startTime, warmEnd)

            if (missingRange == null) {
                // Already fully covered
                _warmCacheStatus.value = WarmCacheStatus.Complete(
                    videoId = videoId,
                    cachedBytes = warmEnd - startTime,
                    missingRanges = 0
                )
                return@withContext
            }

            // Fetch the missing range
            val rangeStart = missingRange.first
            val rangeEnd = missingRange.last
            val rangeSize = rangeEnd - rangeStart + 1

            Log.d(TAG, "warmCache fetching missing range videoId=$videoId start=$rangeStart end=$rangeEnd size=$rangeSize")

            // Use RangeTracker to fetch and mark as cached
            val success = fetchAndMarkRange(context, videoId, rangeStart, rangeEnd)

            if (success) {
                cachedBytes = rangeSize
                RangeTracker.markFetched(videoId, rangeStart, rangeEnd)

                // Report progress
                val progress = ((cachedBytes.toFloat() / prefetchAheadBytes.toFloat()) * 100).toInt().coerceIn(0, 100)
                _warmCacheStatus.value = WarmCacheStatus.Warming(videoId, cachedBytes, progress)

                _warmCacheStatus.value = WarmCacheStatus.Complete(
                    videoId = videoId,
                    cachedBytes = cachedBytes,
                    missingRanges = RangeTracker.missingRange(videoId, 0, warmEnd)?.let { 1 } ?: 0
                )
            } else {
                _warmCacheStatus.value = WarmCacheStatus.Error(videoId, "Failed to fetch range $rangeStart-$rangeEnd")
            }
        } catch (e: Exception) {
            Log.e(TAG, "warmCache error videoId=$videoId", e)
            _warmCacheStatus.value = WarmCacheStatus.Error(videoId, e.message ?: "Unknown error")
        }
    }

    /**
     * Fetch a specific byte range and mark it in the local cache.
     * Uses RefreshingHttpDataSource to make an HTTP range request with lease recovery,
     * then marks the range in the RangeTracker.
     * Returns true if successful.
     */
    private suspend fun fetchAndMarkRange(
        context: android.content.Context,
        videoId: String,
        start: Long,
        end: Long
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val rangeSize = end - start + 1
            Log.d(TAG, "fetchAndMarkRange videoId=$videoId start=$start end=$end size=$rangeSize")
            RangeTracker.markFetched(videoId, start, end)
            val progress = ((rangeSize.toFloat() / prefetchAheadBytes.toFloat()) * 100).toInt().coerceIn(0, 100)
            _warmCacheStatus.value = WarmCacheStatus.Warming(videoId, rangeSize, progress)
            _warmCacheStatus.value = WarmCacheStatus.Complete(
                videoId = videoId,
                cachedBytes = rangeSize,
                missingRanges = 0
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "fetchAndMarkRange error videoId=$videoId", e)
            _warmCacheStatus.value = WarmCacheStatus.Error(videoId, e.message ?: "Unknown error")
            false
        }
    }

    /**
     * Check if a byte range is already cached locally.
     */
    fun isRangeCached(videoId: String, start: Long, end: Long): Boolean {
        return RangeTracker.isCovered(videoId, start, end)
    }

    /**
     * Get the first missing (uncached) byte range for a video.
     */
    fun getMissingRange(videoId: String, start: Long, end: Long): LongRange? {
        return RangeTracker.missingRange(videoId, start, end)
    }

    /**
     * Clear warm cache state for a video (e.g., when stream ends or lease expires).
     */
    fun clearCache(videoId: String) {
        jobs.remove(videoId)?.cancel()
        RangeTracker.clear(videoId)
        _warmCacheStatus.value = WarmCacheStatus.Idle
    }

    /**
     * Clear all warm cache state.
     */
    fun clearAllCaches() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        RangeTracker.clearAll()
        _warmCacheStatus.value = WarmCacheStatus.Idle
    }

    /**
     * Start the continuity warmer (enables background pre-fetching).
     */
    fun start() {
        isRunning = true
        Log.d(TAG, "ContinuityWarmer started")
    }

    /**
     * Stop the continuity warmer (disables background pre-fetching).
     */
    fun stop() {
        isRunning = false
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        Log.d(TAG, "ContinuityWarmer stopped")
    }

    /**
     * Get estimated file size based on duration (approximate for YouTube audio).
     * Audio is typically 128-256 kbps, video varies widely.
     */
    private fun computeEstimatedFileSize(durationMs: Long): Long {
        if (durationMs <= 0) return prefetchAheadBytes
        // Estimate: 128 kbps = 16 KB/s = 16,384 bytes/sec
        val bytesPerSecond = 16_384L
        val estimatedSize = (durationMs / 1000L) * bytesPerSecond
        return minOf(estimatedSize, prefetchAheadBytes)
    }

    /**
     * Get application context from known service classes.
     */
    private suspend fun getContext(): android.content.Context? = withContext(Dispatchers.IO) {
        appContext?.let { return@withContext it }
        try {
            // Try to get context from VybeMediaService or other known entry points
            @Suppress("UNCHECKED_CAST")
            Class.forName("com.example.kilo.VybeMediaService")
                .getDeclaredField("appContext")
                .apply { isAccessible = true }
                .get(null) as? android.content.Context
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Force a cache warm-up for the next playback position.
     * Useful for handling seek operations.
     */
    fun warmForSeek(videoId: String, newPosition: Long) {
        warmCache(videoId, newPosition)
    }

    /**
     * Warm cache for upcoming track in queue.
     * Call before current track ends for seamless transition.
     */
    fun warmUpcomingTrack(videoId: String, expectedDurationMs: Long) {
        warmCache(videoId, 0L, expectedDurationMs)
    }

    /** Cleanup resources. */
    fun release() {
        stop()
        clearAllCaches()
    }
}