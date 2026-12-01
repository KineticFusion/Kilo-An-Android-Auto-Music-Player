package com.example.kilo.playback.core

import androidx.annotation.OptIn
import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.example.kilo.audioanalysis.AudioAnalysisService
import com.example.kilo.audioanalysis.AudioAnalysisDatabaseProvider
import com.example.kilo.audioanalysis.TrackAnalysisEntity
import com.example.kilo.companion.SongItemClean
import com.example.kilo.playback.v5.StreamLeaseManager
import com.example.kilo.streaming.StreamInfo
import com.example.kilo.streaming.StreamResolverProvider
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.runCatching

/**
 * Central holder for ExoPlayer instances and cross-track playback state.
 * Shared across playback modules to avoid circular dependencies with VybeMediaService.
 */
@OptIn(UnstableApi::class)
object PlayerHolder {
    private const val MAX_PLAYBACK_RETRIES = 2
    private const val STARTUP_WARM_BYTES = 96L * 1024L
    internal data class ErrorRecovery(
        val positionMs: Long,
        val shouldResume: Boolean,
        val attempt: Int,
        val queueGeneration: Long
    )
    @Volatile private var player: ExoPlayer? = null
    @Volatile private var standbyPlayer: ExoPlayer? = null
    @Volatile private var standbyPlayerFactory: (() -> ExoPlayer)? = null
    @Volatile private var bandwidthMeter: DefaultBandwidthMeter? = null
    @Volatile private var analysisService: AudioAnalysisService? = null
    @Volatile private var analysisAppContext: Context? = null
    @Volatile private var analysisResultListener: ((TrackAnalysisEntity) -> Unit)? = null
    private val retryAttempts = ConcurrentHashMap<String, Int>()
    private val analysisLookupRequested = ConcurrentHashMap.newKeySet<String>()
    private val unavailableTrackIds = ConcurrentHashMap.newKeySet<String>()
    private val exhaustedSourceIds = ConcurrentHashMap.newKeySet<String>()
    private val sourceFormatChangePending = ConcurrentHashMap.newKeySet<String>()
    private val lastKnownPositionMs = ConcurrentHashMap<String, Long>()
    private val pendingErrorRecoveries = ConcurrentHashMap<String, ErrorRecovery>()
    private val qualifiedHistoryIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var lastAudibleTrackId: String? = null
    @Volatile private var lastAutoplayReadyTrackId: String? = null
    private val idleRecoveryAttempts = ConcurrentHashMap<String, Int>()
    private val idleRecoveryScheduled = ConcurrentHashMap.newKeySet<String>()
    private val bgPool = Executors.newCachedThreadPool()
    @Volatile private var handleCallAudioFocus = true
    @Volatile private var lastPlayIntent = false

    fun isRetrying(videoId: String): Boolean =
        (retryAttempts[videoId] ?: 0) in 1..MAX_PLAYBACK_RETRIES

    fun lastPlaybackPosition(videoId: String): Long {
        val activePlayer = player
        val livePosition = activePlayer
            ?.takeIf { it.currentMediaItem?.mediaId == videoId }
            ?.currentPosition
            ?.coerceAtLeast(0L)
            ?: 0L
        return maxOf(lastKnownPositionMs[videoId] ?: 0L, livePosition)
    }

    fun updateLastPosition(videoId: String, positionMs: Long) {
        lastKnownPositionMs[videoId] = positionMs.coerceAtLeast(0L)
    }

    fun getPlayer(): ExoPlayer? = player

    fun getStandbyPlayer(): ExoPlayer? = standbyPlayer

    fun setPlayer(exoPlayer: ExoPlayer) {
        player = exoPlayer
    }

    fun setStandbyPlayer(exoPlayer: ExoPlayer) {
        standbyPlayer = exoPlayer
    }

    fun setStandbyPlayerFactory(factory: () -> ExoPlayer) {
        standbyPlayerFactory = factory
    }

    fun getOrCreateStandbyPlayer(): ExoPlayer {
        return standbyPlayer ?: standbyPlayerFactory?.invoke() ?: ExoPlayer.Builder(analysisAppContext!!).build().also { standbyPlayer = it }
    }

    fun release() {
        player?.release()
        standbyPlayer?.release()
        player = null
        standbyPlayer = null
    }

    fun initAnalysisService(context: Context) {
        if (analysisService == null) {
            analysisAppContext = context.applicationContext
            analysisService = AudioAnalysisService(AudioAnalysisDatabaseProvider.get(context.applicationContext).trackAnalysisDao())
        }
    }

    fun getAnalysisService(): AudioAnalysisService? = analysisService

    fun setAnalysisResultListener(listener: (TrackAnalysisEntity) -> Unit) {
        analysisResultListener = listener
    }

    fun onAnalysisResult(entity: TrackAnalysisEntity) {
        analysisResultListener?.invoke(entity)
    }

    fun recordRetryAttempt(videoId: String) {
        retryAttempts[videoId] = (retryAttempts[videoId] ?: 0) + 1
    }

    fun clearRetryAttempts(videoId: String) {
        retryAttempts.remove(videoId)
    }

    fun markAnalysisLookupRequested(videoId: String) {
        analysisLookupRequested.add(videoId)
    }

    fun wasAnalysisLookupRequested(videoId: String): Boolean = analysisLookupRequested.contains(videoId)

    fun markTrackUnavailable(videoId: String) {
        unavailableTrackIds.add(videoId)
    }

    fun isTrackUnavailable(videoId: String): Boolean = unavailableTrackIds.contains(videoId)

    fun markSourceExhausted(videoId: String) {
        exhaustedSourceIds.add(videoId)
    }

    fun isSourceExhausted(videoId: String): Boolean = exhaustedSourceIds.contains(videoId)

    fun markSourceFormatChangePending(videoId: String) {
        sourceFormatChangePending.add(videoId)
    }

    fun isSourceFormatChangePending(videoId: String): Boolean = sourceFormatChangePending.contains(videoId)

    fun clearSourceFormatChangePending(videoId: String) {
        sourceFormatChangePending.remove(videoId)
    }

    internal fun getPendingErrorRecovery(videoId: String): ErrorRecovery? = pendingErrorRecoveries[videoId]

    internal fun setPendingErrorRecovery(videoId: String, recovery: ErrorRecovery) {
        pendingErrorRecoveries[videoId] = recovery
    }

    internal fun clearPendingErrorRecovery(videoId: String) {
        pendingErrorRecoveries.remove(videoId)
    }

    fun markHistoryQualified(videoId: String) {
        qualifiedHistoryIds.add(videoId)
    }

    fun isHistoryQualified(videoId: String): Boolean = qualifiedHistoryIds.contains(videoId)

    fun setLastAudibleTrackId(trackId: String) {
        lastAudibleTrackId = trackId
    }

    fun getLastAudibleTrackId(): String? = lastAudibleTrackId

    fun setLastAutoplayReadyTrackId(trackId: String) {
        lastAutoplayReadyTrackId = trackId
    }

    fun getLastAutoplayReadyTrackId(): String? = lastAutoplayReadyTrackId

    fun recordIdleRecoveryAttempt(trackId: String) {
        idleRecoveryAttempts[trackId] = (idleRecoveryAttempts[trackId] ?: 0) + 1
    }

    fun getIdleRecoveryAttempts(trackId: String): Int = idleRecoveryAttempts[trackId] ?: 0

    fun markIdleRecoveryScheduled(trackId: String) {
        idleRecoveryScheduled.add(trackId)
    }

    fun isIdleRecoveryScheduled(trackId: String): Boolean = idleRecoveryScheduled.contains(trackId)

    fun clearIdleRecoveryScheduled(trackId: String) {
        idleRecoveryScheduled.remove(trackId)
    }

    fun setHandleCallAudioFocus(enabled: Boolean) {
        handleCallAudioFocus = enabled
    }

    fun getHandleCallAudioFocus(): Boolean = handleCallAudioFocus

    fun setLastPlayIntent(wasPlay: Boolean) {
        lastPlayIntent = wasPlay
    }

    fun getLastPlayIntent(): Boolean = lastPlayIntent

    fun executeBackground(block: () -> Unit) {
        bgPool.execute(Runnable { block() })
    }

    // Cached track analysis for crossfade
    private val trackAnalysisCache = ConcurrentHashMap<String, TrackAnalysisEntity>()

    fun cacheTrackAnalysis(mediaId: String, entity: TrackAnalysisEntity) {
        trackAnalysisCache[mediaId] = entity
    }

    fun cachedTrackAnalysis(mediaId: String): TrackAnalysisEntity? = trackAnalysisCache[mediaId]

    fun setStandbyAnalysisMediaId(mediaId: String) {
        // Used by crossfade to pre-analyze next track
    }

    fun preloadTrackAnalysis(mediaId: String) {
        // Used by crossfade to pre-analyze next track
    }

    /**
     * Checks if all alternative sources for the given media ID have been exhausted.
     * This is used to determine if we should stop retrying and fail the playback.
     */
    fun sourceAlternativesExhausted(mediaId: String): Boolean = exhaustedSourceIds.contains(mediaId)

    /**
     * Proactively refreshes the stream lease for the currently playing track to prevent
     * URL expiration during playback. Uses StreamResolver to fetch a new stream URL
     * and stores it in StreamLeaseManager for seamless continuity.
     *
     * @param context Application context for resolver initialization
     * @param mediaId The media ID of the currently playing track
     * @return true if a fresh stream lease was successfully obtained and stored, false otherwise
     */
    fun refreshStreamForContinuity(context: Context, mediaId: String): Boolean {
        return runCatching {
            // Only refresh if this is the currently playing track
            val currentPlayer = player
            val currentItem = currentPlayer?.currentMediaItem
            if (currentItem == null || currentItem.mediaId != mediaId) {
                return@runCatching false
            }

            // Get a fresh stream from the resolver
            val resolver = StreamResolverProvider.getOrCreate(context)
            val streamInfo = resolver.resolve(mediaId)

            // Store the new lease in StreamLeaseManager
            val lease = StreamLeaseManager.replace(mediaId, streamInfo)

            if (lease != null) {
                // Invalidate any cached streams to force re-resolution
                resolver.invalidate(mediaId)
                Log.i("KiloPlayback", "Stream lease refreshed for continuity: $mediaId")
                true
            } else {
                Log.w("KiloPlayback", "Failed to refresh stream lease for: $mediaId")
                false
            }
        }.getOrDefault(false)
    }
}
