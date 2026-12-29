package com.example.kilo.playback.recovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.kilo.playback.core.PlayerHolder
import com.example.kilo.playback.core.PlayerHolder.ErrorRecovery
import com.example.kilo.streaming.FastStream
import com.example.kilo.streaming.StreamInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Self-Healing Playback Recovery Engine (Auto-Heal Stream Guard).
 *
 * Handles mid-song playback failures on Android Auto and other contexts by:
 * 1. Capturing exact playback state before recovery
 * 2. Fresh URL re-resolution with exponential backoff (up to 3 attempts)
 * 3. Dead-zone connectivity watching for automatic resume
 * 4. Smart auto-skip fallback for permanently unavailable tracks
 * 5. Settings integration for user control
 */
object StreamAutoHealManager {
    private const val TAG = "KiloAutoHeal"
    private const val MAX_RECOVERY_ATTEMPTS = 3
    private val RECOVERY_DELAYS_MS = longArrayOf(600, 1500, 3000)

    // State for recovery tracking
    private val _isRecovering = MutableStateFlow(false)
    val isRecovering: StateFlow<Boolean> = _isRecovering

    private val _recoveringTrackId = MutableStateFlow<String?>(null)
    val recoveringTrackId: StateFlow<String?> = _recoveringTrackId

    private val _recoveryAttempt = MutableStateFlow(0)
    val recoveryAttempt: StateFlow<Int> = _recoveryAttempt

    private val _lastRecoveryReason = MutableStateFlow<String?>(null)
    val lastRecoveryReason: StateFlow<String?> = _lastRecoveryReason

    private val _dropsRecoveredCount = MutableStateFlow(0)
    val dropsRecoveredCount: StateFlow<Int> = _dropsRecoveredCount

    private val _waitingForNetwork = MutableStateFlow(false)
    val waitingForNetwork: StateFlow<Boolean> = _waitingForNetwork

    // Per-track recovery state
    private val recoveryState = ConcurrentHashMap<String, TrackRecoveryState>()
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null
    private var connectivityManager: ConnectivityManager? = null
    private var appContext: Context? = null
    private var player: ExoPlayer? = null
    private var scope: CoroutineScope? = null
    private var recoveryJob: Job? = null

    // Settings keys
    private const val PREFS = "vybe_app_settings"
    private const val KEY_AUTO_HEAL_ENABLED = "auto_heal_stream_guard_enabled"
    private const val KEY_AUTO_SKIP_ENABLED = "auto_skip_unplayable_enabled"
    private const val KEY_DROPS_RECOVERED_COUNT = "auto_heal_drops_recovered"

    data class TrackRecoveryState(
        val mediaId: String,
        val mediaItem: MediaItem,
        var queueIndex: Int,
        var resumePositionMs: Long,
        var error: PlaybackException,
        var attempt: Int = 0,
        var isRecovering: Boolean = false,
        var waitingForNetwork: Boolean = false,
        var lastErrorMs: Long = SystemClock.elapsedRealtime()
    )

    /** Initialize the auto-heal manager with app context and player reference. */
    fun init(context: Context, exoPlayer: ExoPlayer, coroutineScope: CoroutineScope) {
        appContext = context.applicationContext
        player = exoPlayer
        scope = coroutineScope
        connectivityManager = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?

        // Load persisted drops recovered count
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _dropsRecoveredCount.value = prefs?.getInt(KEY_DROPS_RECOVERED_COUNT, 0) ?: 0

        // Register connectivity callback for dead-zone detection
        registerConnectivityCallback()

        Log.i(TAG, "StreamAutoHealManager initialized")
    }

    /** Check if auto-heal is enabled in settings. */
    fun isAutoHealEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_HEAL_ENABLED, true)

    /** Check if auto-skip is enabled in settings. */
    fun isAutoSkipEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_SKIP_ENABLED, true)

    /** Set auto-heal enabled state. */
    fun setAutoHealEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_HEAL_ENABLED, enabled).apply()
    }

    /** Set auto-skip enabled state. */
    fun setAutoSkipEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_SKIP_ENABLED, enabled).apply()
    }

    /** Get the count of drops recovered. */
    fun getDropsRecoveredCount(): Int = _dropsRecoveredCount.value

    /** Trigger auto-heal recovery for a playback error. Called from VybeMediaService.onPlayerError. */
    fun triggerRecovery(
        error: PlaybackException,
        mediaItem: MediaItem,
        queueIndex: Int,
        resumePositionMs: Long,
        shouldResume: Boolean
    ): Boolean {
        val ctx = appContext ?: return false
        if (!isAutoHealEnabled(ctx)) return false

        val mediaId = mediaItem.mediaId ?: return false
        if (mediaId.isBlank()) return false

        // Only handle network/IO/source errors that can be healed
        val errorCategory = classifyErrorForAutoHeal(error)
        if (errorCategory == null) {
            Log.d(TAG, "triggerRecovery: error category not healable for $mediaId")
            return false
        }

        val state = recoveryState.computeIfAbsent(mediaId) {
            TrackRecoveryState(
                mediaId = mediaId,
                mediaItem = mediaItem,
                queueIndex = queueIndex,
                resumePositionMs = resumePositionMs.coerceAtLeast(0L),
                error = error
            )
        }

        // Update state with latest info
        state.resumePositionMs = resumePositionMs.coerceAtLeast(0L)
        state.error = error
        state.queueIndex = queueIndex
        state.waitingForNetwork = false

        if (state.isRecovering && state.attempt > 0) {
            Log.d(TAG, "triggerRecovery: recovery already in progress for $mediaId attempt=${state.attempt}")
            return true
        }

        state.isRecovering = true
        state.attempt = 0
        _isRecovering.value = true
        _recoveringTrackId.value = mediaId
        _recoveryAttempt.value = 0
        _lastRecoveryReason.value = errorCategory

        // Invalidate cached stream URL for this media ID to force fresh resolution
        FastStream.invalidate(mediaId)

        // Start recovery coroutine
        scope?.launch(Dispatchers.IO) {
            performRecovery(state, shouldResume, errorCategory)
        }

        Log.i(TAG, "triggerRecovery: started for $mediaId category=$errorCategory attempt=0")
        return true
    }

    /** Classify error to determine if auto-heal should attempt recovery. */
    private fun classifyErrorForAutoHeal(error: PlaybackException): String? {
        val httpStatus = httpStatusCode(error)
        return when {
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> "network"
            error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> {
                if (httpStatus != null && httpStatus in 400..599) "http_$httpStatus" else null
            }
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "parsing"
            error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT -> "timeout"
            error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> "live_window"
            error.cause is java.net.SocketTimeoutException ||
            error.cause is java.io.EOFException ||
            error.cause is java.io.IOException -> "io"
            else -> null
        }
    }

    private fun httpStatusCode(error: PlaybackException): Int? {
        var cause = error.cause
        while (cause != null) {
            if (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    /** Perform the recovery with exponential backoff and fresh URL resolution. */
    private suspend fun performRecovery(state: TrackRecoveryState, shouldResume: Boolean, initialCategory: String) {
        val ctx = appContext ?: return
        val exoPlayer = player ?: return

        try {
            while (state.attempt < MAX_RECOVERY_ATTEMPTS && state.isRecovering) {
                // Check if we should continue recovery (simplified - always allow)
                // PlaybackCommandLedger removed in new architecture

                // Check network connectivity - if no network, wait for it
                if (!isNetworkAvailable(ctx)) {
                    Log.w(TAG, "performRecovery: no network available for ${state.mediaId}, waiting...")
                    state.waitingForNetwork = true
                    _waitingForNetwork.value = true
                    _lastRecoveryReason.value = "waiting_for_network"

                    // Wait for network to become available
                    waitForNetwork(ctx, state)

                    if (!state.isRecovering) break
                    state.waitingForNetwork = false
                    _waitingForNetwork.value = false
                }

                state.attempt++
                _recoveryAttempt.value = state.attempt
                _lastRecoveryReason.value = "attempt_${state.attempt}_$initialCategory"

                val delayMs = RECOVERY_DELAYS_MS.getOrElse(state.attempt - 1) { 3000L }
                Log.i(TAG, "performRecovery: attempt ${state.attempt}/$MAX_RECOVERY_ATTEMPTS for ${state.mediaId} delay=${delayMs}ms")

                // Force fresh URL resolution by invalidating cache again
                FastStream.invalidate(state.mediaId)

                // Try to re-resolve stream URL
                val freshStreamInfo = reResolveStreamUrl(state.mediaId)

                if (freshStreamInfo != null) {
                    // Prepare new MediaItem with fresh URL
                    val newMediaItem = buildMediaItemWithStream(state.mediaItem, freshStreamInfo)

                    // Replace and resume
                    val success = replaceAndResume(exoPlayer, state, newMediaItem, shouldResume)

                    if (success) {
                        // Recovery successful!
                        onRecoverySuccess(state)
                        return
                    }
                } else {
                    Log.w(TAG, "performRecovery: failed to re-resolve stream for ${state.mediaId}")
                }

                // Wait before next attempt
                if (state.attempt < MAX_RECOVERY_ATTEMPTS) {
                    delay(delayMs)
                }
            }

            // All attempts exhausted
            onRecoveryExhausted(state, shouldResume, initialCategory)

        } catch (e: Exception) {
            Log.e(TAG, "performRecovery: exception for ${state.mediaId}", e)
            onRecoveryExhausted(state, shouldResume, initialCategory)
        }
    }

    /** Re-resolve stream URL using FastStream. */
    private suspend fun reResolveStreamUrl(videoId: String): StreamInfo? = withContext(Dispatchers.IO) {
        // Extract video ID from media ID if it's a vybe:// URI
        val actualVideoId = if (videoId.startsWith("vybe://stream/")) {
            videoId.substringAfter("vybe://stream/")
        } else {
            videoId
        }

        // Use FastStream.get with null fallback to force fresh resolution
        return@withContext FastStream.get(actualVideoId, { null })
    }

    /** Build a new MediaItem with the fresh stream URL. */
    private fun buildMediaItemWithStream(original: MediaItem, streamInfo: StreamInfo): MediaItem {
        return original.buildUpon()
            .setUri(streamInfo.url)
            .setMediaId(original.mediaId)
            .build()
    }

    /** Replace the media item in the player and resume playback. */
    private fun replaceAndResume(
        exoPlayer: ExoPlayer,
        state: TrackRecoveryState,
        newMediaItem: MediaItem,
        shouldResume: Boolean
    ): Boolean {
        try {
            // Store recovery info in PlayerHolder for resume coordination
            val recovery = ErrorRecovery(
                positionMs = state.resumePositionMs,
                shouldResume = shouldResume && com.example.kilo.playback.engine.PlaybackIntentGuard.canBackgroundResume(
                    "stream_auto_heal", exoPlayer.isPlaying, exoPlayer.playWhenReady, state.mediaId
                ),
                attempt = state.attempt,
                queueGeneration = 0  // PlaybackCommandLedger removed in new architecture
            )
            PlayerHolder.setPendingErrorRecovery(state.mediaId, recovery)

            // Replace the media item at the current queue index
            exoPlayer.replaceMediaItem(state.queueIndex, newMediaItem)
            exoPlayer.seekTo(state.queueIndex, state.resumePositionMs)

            // Resume playback if it was playing
            if (recovery.shouldResume && !exoPlayer.playWhenReady) {
                exoPlayer.play()
            }

            exoPlayer.prepare()

            Log.i(TAG, "replaceAndResume: prepared ${state.mediaId} at ${state.resumePositionMs}ms attempt=${state.attempt}")
            return true

        } catch (e: Exception) {
            Log.e(TAG, "replaceAndResume: failed for ${state.mediaId}", e)
            return false
        }
    }

    /** Called when recovery succeeds. */
    private fun onRecoverySuccess(state: TrackRecoveryState) {
        state.isRecovering = false
        recoveryState.remove(state.mediaId)
        PlayerHolder.clearPendingErrorRecovery(state.mediaId)

        _isRecovering.value = false
        _recoveringTrackId.value = null
        _recoveryAttempt.value = 0
        _lastRecoveryReason.value = "recovered"

        // Increment drops recovered counter
        val newCount = _dropsRecoveredCount.value + 1
        _dropsRecoveredCount.value = newCount
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putInt(KEY_DROPS_RECOVERED_COUNT, newCount)
            ?.apply()

        Log.i(TAG, "onRecoverySuccess: ${state.mediaId} recovered! Total drops recovered: $newCount")
    }

    /** Called when all recovery attempts are exhausted. */
    private fun onRecoveryExhausted(state: TrackRecoveryState, shouldResume: Boolean, category: String) {
        state.isRecovering = false
        _isRecovering.value = false
        _recoveringTrackId.value = null
        _recoveryAttempt.value = 0
        _waitingForNetwork.value = false
        _lastRecoveryReason.value = "exhausted_$category"

        val ctx = appContext ?: return
        val exoPlayer = player ?: return

        // Try auto-skip if enabled
        if (isAutoSkipEnabled(ctx) && exoPlayer.hasNextMediaItem()) {
            Log.w(TAG, "onRecoveryExhausted: auto-skipping ${state.mediaId} to next track")
            // RecoveryCoordinator removed in new architecture
            exoPlayer.seekToNextMediaItem()
            exoPlayer.prepare()
            if (shouldResume) exoPlayer.play()
        } else {
            Log.e(TAG, "onRecoveryExhausted: giving up on ${state.mediaId}, no auto-skip or no next track")
            // RecoveryCoordinator removed in new architecture
            exoPlayer.pause()
        }

        recoveryState.remove(state.mediaId)
        PlayerHolder.clearPendingErrorRecovery(state.mediaId)
    }

    /** Register connectivity callback for dead-zone detection. */
    private fun registerConnectivityCallback() {
        val cm = connectivityManager ?: return
        val ctx = appContext ?: return

        connectivityCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                super.onAvailable(network)
                if (!isNetworkValidated(network)) return
                Log.i(TAG, "onAvailable: network restored, checking pending recoveries")
                _waitingForNetwork.value = false
                // Trigger recovery for any tracks waiting for network
                recoveryState.values.filter { it.waitingForNetwork && it.isRecovering }.forEach { state ->
                    state.waitingForNetwork = false
                    scope?.launch(Dispatchers.IO) {
                        performRecovery(state, true, _lastRecoveryReason.value ?: "network_restored")
                    }
                }
            }

            override fun onLost(network: Network) {
                super.onLost(network)
                Log.w(TAG, "onLost: network lost, marking pending recoveries as waiting")
                recoveryState.values.filter { it.isRecovering }.forEach { state ->
                    state.waitingForNetwork = true
                }
                _waitingForNetwork.value = true
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                super.onCapabilitiesChanged(network, capabilities)
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    Log.d(TAG, "onCapabilitiesChanged: network validated with internet")
                }
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()

        try {
            cm.registerNetworkCallback(request, connectivityCallback!!)
        } catch (e: Exception) {
            Log.e(TAG, "registerConnectivityCallback: failed", e)
        }
    }

    /** Wait for network to become available. */
    private suspend fun waitForNetwork(ctx: Context, state: TrackRecoveryState) {
        // Simple polling approach - in production could use a Channel for callback
        while (state.isRecovering && !isNetworkAvailable(ctx)) {
            delay(1000)
        }
    }

    /** Check if network is available and validated. */
    private fun isNetworkAvailable(ctx: Context): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?
        val activeNetwork = cm?.activeNetwork ?: return false
        val capabilities = cm?.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Check if network is validated. */
    private fun isNetworkValidated(network: Network): Boolean {
        val cm = connectivityManager ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Cleanup on service destroy. */
    fun shutdown() {
        connectivityCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        connectivityCallback = null
        recoveryJob?.cancel()
        recoveryState.clear()
        _isRecovering.value = false
        _recoveringTrackId.value = null
        _waitingForNetwork.value = false
        Log.i(TAG, "StreamAutoHealManager shutdown")
    }

    /** Reset drops recovered counter (for testing/debug). */
    fun resetDropsRecoveredCount() {
        _dropsRecoveredCount.value = 0
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putInt(KEY_DROPS_RECOVERED_COUNT, 0)
            ?.apply()
    }
}