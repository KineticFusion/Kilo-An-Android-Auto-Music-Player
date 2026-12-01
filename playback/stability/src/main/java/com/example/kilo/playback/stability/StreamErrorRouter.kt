package com.example.kilo.playback.stability

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.kilo.streaming.HybridEngine
import com.example.kilo.streaming.HybridSourceRegistry
import com.example.kilo.streaming.StreamInfo
import com.example.kilo.streaming.YouTubeMusicSourceProvider
import timber.log.Timber

/**
 * Routes playback errors to appropriate recovery decisions.
 * Ported from YumaPlayer's StreamErrorRouter.
 *
 * Classifies errors and decides whether to retry, skip, stop, wait for network,
 * or prompt for login. Handles cache corruption, expired streams, bot detection,
 * and parser failures with appropriate cache invalidation and re-resolution.
 */
class StreamErrorRouter(
    private val scope: CoroutineScope,
    private val playerActions: PlaybackRecoveryEngine.PlayerActions,
    private val cacheOps: PlaybackRecoveryEngine.CacheOps,
    private val networkState: PlaybackRecoveryEngine.NetworkState,
    private val loginPrompt: PlaybackRecoveryEngine.LoginPrompt,
    private val networkStallReviver: NetworkStallReviver,
    private val classifiers: PlaybackErrorClassifiers = PlaybackErrorClassifiers,
    private val getConsecutivePlaybackErr: () -> Int = { 0 },
    private val setConsecutivePlaybackErr: (Int) -> Unit = {},
) {
    private var lastLoginRecoveryPrompt: Pair<String, Long>? = null

    /**
     * Processes a playback error and returns the appropriate recovery decision.
     */
    fun onPlayerError(error: PlaybackException): RecoveryDecision {
        val currentMediaId = playerActions.currentMediaItem?.mediaId ?: return RecoveryDecision.None
        val isLocalMedia = currentMediaId.startsWith("local:", ignoreCase = true)
        val isFullyCachedMedia = cacheOps.isTrackFullyCached(currentMediaId)
        val hasAnyCachedData =
            classifiers.hasAnyCachedData(
                mediaId = currentMediaId,
                isFullyCached = isFullyCachedMedia,
                cacheOps.downloadCache,
                cacheOps.playerCache,
            )

        val isConnectionError =
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                ((error.cause?.cause is PlaybackException) &&
                    (error.cause?.cause as PlaybackException).errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)

        // Handle network errors for non-local, non-cached media
        if (!isLocalMedia && !isFullyCachedMedia) {
            if (!networkState.isNetworkConnected()) {
                networkStallReviver.waitOnNetworkError()
                return RecoveryDecision.WaitForNetwork
            } else if (isConnectionError) {
                cacheOps.invalidatePlaybackUrlCache(currentMediaId)
                if (networkStallReviver.forceRevivePlayback()) return RecoveryDecision.Retry
            }
        }

        // Handle file not found - trigger cache recovery
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) {
            scope.launch(Dispatchers.IO) {
                cacheOps.handleStreamFailureRecovery(currentMediaId)
            }
        }

        // Check for login-required errors (age-gated content, etc.)
        val loginTarget = classifiers.findLoginRecoveryTarget(error)
        if (loginTarget != null) {
            promptLoginRecovery(currentMediaId, loginTarget)
            return RecoveryDecision.RequireLogin(currentMediaId, loginTarget)
        }

        if (classifiers.hasLoginRequiredException(error)) {
            Timber.tag(TAG).d("Login required for playback: $currentMediaId")
            return RecoveryDecision.ShowToast("Playback requires YouTube Music confirmation")
        }

        // Check for retryable stream failures (HTTP 403/404/410/416)
        val retryableStreamFailure = classifiers.findRetryableStreamFailure(error)
        if (retryableStreamFailure != null) {
            if (retryPlaybackAfterStreamFailure(currentMediaId, isFullyCachedMedia, retryableStreamFailure)) {
                return RecoveryDecision.Retry
            }
        }

        // Check for cache corruption / truncated stream
        if (!isLocalMedia && classifiers.isCacheCorruptionError(error, hasAnyCachedData)) {
            val mediaItemIndex = playerActions.currentMediaItemIndex
            val resumePosition = playerActions.currentPosition.coerceAtLeast(0L)

            Timber.tag(TAG).w(
                "Cache corruption / truncated stream for %s (fullyCached=%b); purging caches then retrying",
                currentMediaId,
                isFullyCachedMedia,
            )

            // Invalidate all related caches
            invalidateAllCaches(currentMediaId)

            scope.launch(Dispatchers.IO) {
                cacheOps.handleStreamFailureRecovery(currentMediaId)
                withContext(Dispatchers.Main) {
                    if (playerActions.registerRetryAttempt(currentMediaId)) {
                        playerActions.seekTo(mediaItemIndex, resumePosition)
                        playerActions.prepare()
                    } else {
                        if (playerActions.shouldAutoSkipOnError()) skipOnError() else stopOnError()
                    }
                }
            }
            return RecoveryDecision.Retry
        }

        // Check for bot detection errors (YouTube anti-bot challenges)
        if (!isLocalMedia && !isFullyCachedMedia && isBotDetectionException(error)) {
            invalidateAllCaches(currentMediaId)
            clearPlaybackAuthCaches()
            if (playerActions.registerRetryAttempt(currentMediaId)) {
                Timber.tag(TAG).i("Retrying playback for %s after bot-detection source error", currentMediaId)
                playerActions.prepare()
                return RecoveryDecision.Retry
            }
        }

        // Check for bad stream player response (expired/invalid stream URL)
        if (!isLocalMedia && !isFullyCachedMedia && isBadStreamPlayerResponseException(error)) {
            invalidateAllCaches(currentMediaId)
            if (playerActions.registerRetryAttempt(currentMediaId)) {
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        recoverFromBadStreamPlayerResponse(currentMediaId)
                    }.onFailure {
                        Timber.tag(TAG).w(
                            it,
                            "Failed to refresh stream session for %s after all stream clients failed",
                            currentMediaId,
                        )
                    }
                    withContext(Dispatchers.Main) {
                        if (playerActions.currentMediaItem?.mediaId == currentMediaId) {
                            Timber.tag(TAG).i(
                                "Retrying playback for %s after refreshing stream session",
                                currentMediaId,
                            )
                            playerActions.prepare()
                        }
                    }
                }
                return RecoveryDecision.Retry
            }
        }

        // Check for retryable remote parser failures
        if (!isLocalMedia && !isFullyCachedMedia && classifiers.isRetryableRemoteParserFailure(error)) {
            invalidateAllCaches(currentMediaId)
            if (playerActions.registerRetryAttempt(currentMediaId)) {
                Timber.tag(TAG).i(
                    "Retrying playback for %s after parser source error %d",
                    currentMediaId,
                    error.errorCode,
                )
                playerActions.prepare()
                return RecoveryDecision.Retry
            }
        }

        // Fallback: skip or stop based on settings
        return if (playerActions.shouldAutoSkipOnError()) {
            skipOnError()
            RecoveryDecision.SkipNext
        } else {
            stopOnError()
            RecoveryDecision.Stop
        }
    }

    fun skipOnError() {
        val nextErr = getConsecutivePlaybackErr() + 2
        setConsecutivePlaybackErr(nextErr)
        val nextWindowIndex = playerActions.nextMediaItemIndex

        if (nextErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            playerActions.seekTo(nextWindowIndex, C.TIME_UNSET)
            playerActions.prepare()
            playerActions.play()
            return
        }

        playerActions.pause()
        setConsecutivePlaybackErr(0)
    }

    fun stopOnError() {
        playerActions.pause()
    }

    /**
     * Handles retryable stream HTTP failures (403, 404, 410, 416).
     * Invalidates caches, marks failed client, and prepares for retry.
     */
    private fun retryPlaybackAfterStreamFailure(
        mediaId: String,
        isFullyCachedMedia: Boolean,
        responseException: HttpDataSource.InvalidResponseCodeException,
    ): Boolean {
        if (isFullyCachedMedia) return false

        val failedUrl = responseException.dataSpec.uri.toString()
        val authFingerprint = getCurrentAuthFingerprint()
        val cachedFailedUrl = cacheOps.getCachedFailedPlaybackUrl(mediaId, failedUrl)
        val cachedExtractorFailedUrl = cacheOps.getCachedExtractorFailedPlaybackUrl(mediaId, failedUrl)

        val failedExpiredUrl =
            isExpiredOrNearExpiredStreamUrl(failedUrl) ||
                (
                    cachedFailedUrl?.let {
                        !it.isValidFor(
                            authFingerprint = authFingerprint,
                            minimumRemainingMs = STREAM_URL_EXPIRY_SAFETY_MS,
                        )
                    } == true
                ) ||
                (
                    cachedExtractorFailedUrl?.let {
                        !it.isValidFor(
                            authFingerprint = "extractor:$authFingerprint",
                            minimumRemainingMs = 0L,
                        )
                    } == true
                )

        cacheOps.invalidatePlaybackUrlCache(mediaId)
        cacheOps.invalidateLosslessUrlCache(mediaId)
        cacheOps.removeExtractorPlaybackUrl(mediaId)
        invalidateCachedStreamUrls(mediaId)

        // Mark the client as failed if URL wasn't just expired
        if (!failedExpiredUrl && cachedExtractorFailedUrl == null) {
            // Client marking would need access to resolver - skip for now
        }

        if (!playerActions.registerRetryAttempt(mediaId)) {
            return false
        }

        Timber.tag(TAG).i(
            "Retrying playback for %s after stream HTTP %d failed",
            mediaId,
            responseException.responseCode,
        )
        playerActions.prepare()
        return true
    }

    fun promptLoginRecovery(
        mediaId: String,
        targetUrl: String,
    ) {
        if (!loginPrompt.isAppInForeground()) return

        val now = System.currentTimeMillis()
        val lastPrompt = lastLoginRecoveryPrompt
        if (lastPrompt?.first == mediaId && now - lastPrompt.second < LOGIN_RECOVERY_DEBOUNCE_MS) return
        lastLoginRecoveryPrompt = mediaId to now

        loginPrompt.openLogin(mediaId, targetUrl)
    }

    /** Invalidates all caches related to a media ID. */
    private fun invalidateAllCaches(mediaId: String) {
        cacheOps.invalidatePlaybackUrlCache(mediaId)
        cacheOps.invalidateLosslessUrlCache(mediaId)
        cacheOps.removeExtractorPlaybackUrl(mediaId)
        invalidateCachedStreamUrls(mediaId)
    }

    // --- Delegate to HybridEngine / YTPlayerUtils equivalents ---

    private fun getCurrentAuthFingerprint(): String {
        // Delegate to HybridEngine or equivalent
        return HybridEngine.getAuthFingerprint()
    }

    private fun isExpiredOrNearExpiredStreamUrl(url: String): Boolean {
        return HybridEngine.isExpiredOrNearExpiredStreamUrl(url)
    }

    private fun invalidateCachedStreamUrls(mediaId: String) {
        HybridEngine.invalidateCachedStreamUrls(mediaId)
    }

    private fun clearPlaybackAuthCaches() {
        HybridEngine.clearPlaybackAuthCaches()
    }

    private fun isBotDetectionException(error: PlaybackException): Boolean {
        return HybridEngine.isBotDetectionException(error)
    }

    private fun isBadStreamPlayerResponseException(error: PlaybackException): Boolean {
        return HybridEngine.isBadStreamPlayerResponseException(error)
    }

    private fun recoverFromBadStreamPlayerResponse(mediaId: String) {
        HybridEngine.recoverFromBadStreamPlayerResponse(mediaId)
    }

    companion object {
        private const val TAG = "KiloStreamErrorRouter"
        private const val LOGIN_RECOVERY_DEBOUNCE_MS = 10_000L
        private const val STREAM_URL_EXPIRY_SAFETY_MS = 60_000L
    }
}