package com.example.kilo.playback.stability

import android.content.Context
import android.net.Network
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.cache.Cache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.kilo.streaming.HybridEngine
import com.example.kilo.streaming.StreamInfo

/**
 * Main playback recovery engine coordinating error routing and network stall revival.
 * Ported from YumaPlayer's PlaybackRecoveryEngine.
 *
 * Provides a unified interface for:
 * - Stream error classification and recovery decisions (StreamErrorRouter)
 * - Network stall detection and automatic revival (NetworkStallReviver)
 * - Cache maintenance operations (RecoveryMaintenanceOps)
 */
class PlaybackRecoveryEngine(
    private val scope: CoroutineScope,
    private val playerActions: PlayerActions,
    private val cacheOps: CacheOps,
    private val networkState: NetworkState,
    private val loginPrompt: LoginPrompt,
) {
    interface PlayerActions : NetworkStallReviver.PlayerActions {
        val nextMediaItemIndex: Int
        fun findNextMediaItemById(mediaId: String): MediaItem?
        fun pause()
        fun registerRetryAttempt(mediaId: String): Boolean
        fun shouldAutoSkipOnError(): Boolean
    }

    interface CacheOps {
        val playerCache: Cache
        val downloadCache: Cache
        fun isTrackFullyCached(mediaId: String): Boolean
        fun invalidatePlaybackUrlCache(mediaId: String)
        fun invalidateLosslessUrlCache(mediaId: String)
        fun handleStreamFailureRecovery(mediaId: String)
        fun handleCacheCorruptionRecovery(mediaId: String) = handleStreamFailureRecovery(mediaId)
        fun removeExtractorPlaybackUrl(mediaId: String)
        fun getCachedFailedPlaybackUrl(mediaId: String, failedUrl: String): AuthScopedCacheValue?
        fun getCachedExtractorFailedPlaybackUrl(mediaId: String, failedUrl: String): AuthScopedCacheValue?
        fun getPlayerCacheDirectorySizeBytes(): Long
    }

    fun interface NetworkState : NetworkStallReviver.NetworkState {
        override fun isNetworkConnected(): Boolean
    }

    interface LoginPrompt {
        fun isAppInForeground(): Boolean
        fun openLogin(mediaId: String, targetUrl: String)
    }

    interface Delegate : PlayerActions, CacheOps, NetworkState, LoginPrompt

    constructor(scope: CoroutineScope, delegate: Delegate) :
        this(scope, delegate, delegate, delegate, delegate)

    private val networkStallReviver = NetworkStallReviver(scope, playerActions, networkState)
    private val streamErrorRouter = StreamErrorRouter(
        scope,
        playerActions,
        cacheOps,
        networkState,
        loginPrompt,
        networkStallReviver,
        getConsecutivePlaybackErr = { consecutivePlaybackErr },
        setConsecutivePlaybackErr = { consecutivePlaybackErr = it },
    )

    /** Emits true when waiting for network connectivity to return. */
    val waitingForNetworkConnection: MutableStateFlow<Boolean> get() = networkStallReviver.waitingForNetworkConnection

    /** Count of consecutive playback errors (used for skip-vs-stop logic). */
    internal var consecutivePlaybackErr = 0

    /** Current network stall recovery job for external access. */
    internal var networkStallRecoveryJob: Job?
        get() = networkStallReviver.networkStallRecoveryJob
        set(value) { networkStallReviver.networkStallRecoveryJob = value }

    /** Current consecutive error count. */
    val consecutivePlaybackErrorCount: Int get() = consecutivePlaybackErr

    /** Cancels any pending network stall recovery. */
    fun cancelNetworkStallRecovery() = networkStallReviver.cancelNetworkStallRecovery()

    /** Resets the consecutive error counter. */
    fun resetConsecutivePlaybackErr() { consecutivePlaybackErr = 0 }

    /** Notifies the engine of network connectivity changes. */
    fun onNetworkStatusChanged(isConnected: Boolean, currentNetwork: Network?) =
        networkStallReviver.onNetworkStatusChanged(isConnected, currentNetwork)

    /** Forces an immediate revival attempt from a suspected network stall. */
    fun forceRevivePlayback(): Boolean = networkStallReviver.forceRevivePlayback()

    /** Revives playback from a stall with the current generation. */
    fun revivePlaybackFromStall() = networkStallReviver.revivePlaybackFromStall()

    /** Revives playback from a stall with a specific generation. */
    fun revivePlaybackFromStall(gen: Long) = networkStallReviver.revivePlaybackFromStall(gen)

    /** Processes a playback error and returns the recovery decision. */
    fun onPlayerError(error: PlaybackException): RecoveryDecision = streamErrorRouter.onPlayerError(error)

    /** Handles skip-on-error logic. */
    fun skipOnError() = streamErrorRouter.skipOnError()

    /** Handles stop-on-error logic. */
    fun stopOnError() = streamErrorRouter.stopOnError()

    /** Prompts user for login recovery (e.g., age-gated content). */
    fun promptLoginRecovery(mediaId: String, targetUrl: String) =
        streamErrorRouter.promptLoginRecovery(mediaId, targetUrl)

    /** Recovers song metadata from YouTube. */
    suspend fun recoverSong(
        mediaId: String,
        playbackData: HybridEngine.PlaybackData? = null,
        context: Context
    ) =
        RecoveryMaintenanceOps.recoverSong(mediaId, playerActions::findNextMediaItemById, playbackData, context)

    /** Trims the player cache to the specified byte limit. */
    suspend fun trimPlayerCacheToBytes(limitBytes: Long) =
        RecoveryMaintenanceOps.trimPlayerCacheToBytes(limitBytes, cacheOps)

    /** Set of registered cache keys for automix tracking. */
    val registeredCacheKeys: MutableSet<String>
        get() = RecoveryMaintenanceOps.registeredCacheKeys

    /** Creates a cache listener for automix content tracking. */
    fun createAutomixCacheListener(
        tag: String = "MediaService",
        flacCacheKeyPrefix: String = "flac_",
        onSpanAdded: (cache: Cache, key: String, mediaId: String) -> Unit,
    ): Cache.Listener = RecoveryMaintenanceOps.createAutomixCacheListener(
        playerCache = cacheOps.playerCache,
        tag = tag,
        flacCacheKeyPrefix = flacCacheKeyPrefix,
        onSpanAdded = onSpanAdded,
    )

    /**
     * Auth-scoped cache value for tracking cached failed URLs with auth context.
     * Matches YumaPlayer's AuthScopedCacheValue.
     */
    data class AuthScopedCacheValue(
        val url: String,
        val authFingerprint: String,
        val cachedAtMs: Long,
        val expiresAtMs: Long,
    ) {
        fun isValidFor(authFingerprint: String, minimumRemainingMs: Long): Boolean {
            val now = System.currentTimeMillis()
            return this.authFingerprint == authFingerprint &&
                (expiresAtMs - now) >= minimumRemainingMs
        }
    }
}