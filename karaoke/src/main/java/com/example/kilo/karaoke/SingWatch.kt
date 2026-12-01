package com.example.kilo.karaoke

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * SingWatch: Watchdog for stuck player during karaoke mode.
 * Monitors playback health and automatically recovers from stalls, buffering loops, or deadlocks.
 */
open class SingWatch(
    private val context: Context,
    private val player: ExoPlayer,
    private val onStuck: (String) -> Unit = { Log.w("SingWatch", "Player stuck: $it") },
    private val onRecovered: () -> Unit = { Log.i("SingWatch", "Player recovered") }
) {

    companion object {
        private const val TAG = "SingWatch"
        // Thresholds
        private const val STUCK_THRESHOLD_MS = 5000L      // No progress for 5 seconds = stuck
        private const val BUFFER_STALL_THRESHOLD_MS = 10000L // Buffering for 10 seconds = stall
        private const val CHECK_INTERVAL_MS = 1000L        // Check every second
        private const val MAX_RECOVERY_ATTEMPTS = 3
        private const val RECOVERY_COOLDOWN_MS = 30000L    // 30 seconds between recoveries
    }

    // State
    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring

    private val _lastStuckReason = MutableStateFlow<String?>(null)
    val lastStuckReason: StateFlow<String?> = _lastStuckReason

    private val _recoveryAttempts = MutableStateFlow(0)
    val recoveryAttempts: StateFlow<Int> = _recoveryAttempts

    // Internal
    private val scope = CoroutineScope(Dispatchers.Default)
    private val monitorJob = AtomicReference<Job?>(null)
    private val lastPositionMs = AtomicLong(-1L)
    private val lastPositionTimeMs = AtomicLong(0L)
    private val lastBufferingStartMs = AtomicLong(0L)
    private val isBuffering = AtomicBoolean(false)
    private val recoveryAttemptCount = AtomicInteger(0)
    private val lastRecoveryTimeMs = AtomicLong(0L)
    private val stuckDetected = AtomicBoolean(false)

    /**
     * Start monitoring the player for stuck conditions.
     */
    fun start() {
        if (_isMonitoring.value) return
        _isMonitoring.value = true
        lastPositionMs.set(-1L)
        lastPositionTimeMs.set(System.currentTimeMillis())
        lastBufferingStartMs.set(0L)
        isBuffering.set(false)
        recoveryAttemptCount.set(0)
        lastRecoveryTimeMs.set(0L)
        stuckDetected.set(false)

        val job = scope.launch {
            monitorLoop()
        }
        monitorJob.set(job)
        Log.i(TAG, "SingWatch started monitoring")
    }

    /**
     * Stop monitoring.
     */
    fun stop() {
        _isMonitoring.value = false
        monitorJob.getAndSet(null)?.cancel()
        Log.i(TAG, "SingWatch stopped")
    }

    /**
     * Manually trigger a recovery attempt.
     */
    fun forceRecovery(reason: String = "manual") {
        if (canAttemptRecovery()) {
            attemptRecovery(reason)
        }
    }

    /**
     * Reset recovery attempt counter (call after successful playback).
     */
    fun resetRecoveryCount() {
        recoveryAttemptCount.set(0)
        _recoveryAttempts.value = 0
    }

    private suspend fun monitorLoop() {
        while (_isMonitoring.value) {
            checkPlayerHealth()
            try {
                kotlinx.coroutines.delay(CHECK_INTERVAL_MS)
            } catch (e: InterruptedException) {
                break
            }
        }
    }

    private fun checkPlayerHealth() {
        val currentPosition = player.currentPosition
        val playbackState = player.playbackState
        val playWhenReady = player.playWhenReady
        val now = System.currentTimeMillis()

        // Update buffering state
        if (playbackState == Player.STATE_BUFFERING) {
            if (!isBuffering.getAndSet(true)) {
                lastBufferingStartMs.set(now)
            }
        } else {
            isBuffering.set(false)
            lastBufferingStartMs.set(0L)
        }

        // Check for position progress
        val lastPos = lastPositionMs.get()
        if (currentPosition > lastPos) {
            // Position advanced - good
            lastPositionMs.set(currentPosition)
            lastPositionTimeMs.set(now)
            stuckDetected.set(false)
        } else if (playWhenReady && playbackState == Player.STATE_READY) {
            // Playing but position not advancing
            val timeSinceProgress = now - lastPositionTimeMs.get()
            if (timeSinceProgress >= STUCK_THRESHOLD_MS && !stuckDetected.getAndSet(true)) {
                reportStuck("no_progress_${timeSinceProgress}ms")
            }
        }

        // Check for buffer stall
        if (isBuffering.get()) {
            val bufferingDuration = now - lastBufferingStartMs.get()
            if (bufferingDuration >= BUFFER_STALL_THRESHOLD_MS) {
                reportStuck("buffer_stall_${bufferingDuration}ms")
            }
        }

        // Check for error state
        if (playbackState == Player.STATE_IDLE && player.playerError != null && playWhenReady) {
            reportStuck("player_error_${player.playerError?.errorCodeName}")
        }

        // Check for end of stream without next item (in karaoke, we might want to loop)
        if (playbackState == Player.STATE_ENDED && playWhenReady) {
            val currentIndex = player.currentMediaItemIndex
            val itemCount = player.mediaItemCount
            if (currentIndex >= itemCount - 1) {
                // At end of queue - this is normal, not stuck
            } else {
                reportStuck("ended_prematurely_index_$currentIndex")
            }
        }
    }

    private fun reportStuck(reason: String) {
        _lastStuckReason.value = reason
        onStuck(reason)
        Log.w(TAG, "Player stuck detected: $reason")

        if (canAttemptRecovery()) {
            attemptRecovery(reason)
        }
    }

    private fun canAttemptRecovery(): Boolean {
        val attempts = recoveryAttemptCount.get()
        val lastRecovery = lastRecoveryTimeMs.get()
        val now = System.currentTimeMillis()

        if (attempts >= MAX_RECOVERY_ATTEMPTS) {
            Log.w(TAG, "Max recovery attempts ($MAX_RECOVERY_ATTEMPTS) reached")
            return false
        }

        if (now - lastRecovery < RECOVERY_COOLDOWN_MS) {
            Log.w(TAG, "Recovery cooldown active, skipping")
            return false
        }

        return true
    }

    private fun attemptRecovery(reason: String) {
        val attempts = recoveryAttemptCount.incrementAndGet()
        _recoveryAttempts.value = attempts
        lastRecoveryTimeMs.set(System.currentTimeMillis())
        stuckDetected.set(false)

        Log.i(TAG, "Attempting recovery #$attempts for: $reason")

        scope.launch {
            try {
                // Strategy 1: Seek to current position (re-sync)
                val currentPos = player.currentPosition
                if (currentPos > 0 && currentPos < player.duration - 1000) {
                    player.seekTo(currentPos)
                    kotlinx.coroutines.delay(500)
                }

                // Strategy 2: Prepare again
                if (player.playbackState != Player.STATE_READY) {
                    player.prepare()
                    kotlinx.coroutines.delay(1000)
                }

                // Strategy 3: If still not playing, try play()
                if (player.playWhenReady && !player.isPlaying) {
                    player.play()
                    kotlinx.coroutines.delay(1000)
                }

                // Verify recovery
                if (player.isPlaying && player.playbackState == Player.STATE_READY) {
                    Log.i(TAG, "Recovery successful")
                    onRecovered()
                    _lastStuckReason.value = null
                } else {
                    Log.w(TAG, "Recovery attempt $attempts did not fully recover")
                    if (attempts < MAX_RECOVERY_ATTEMPTS) {
                        // Schedule another attempt
                        kotlinx.coroutines.delay(RECOVERY_COOLDOWN_MS)
                        if (_isMonitoring.value) {
                            attemptRecovery("retry_after_failed_$reason")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Recovery failed", e)
            }
        }
    }

    /**
     * Get current watchdog status for debugging.
     */
    fun getStatus(): String {
        return "SingWatch{monitoring=${_isMonitoring.value}, " +
                "stuckReason=${_lastStuckReason.value ?: "none"}, " +
                "recoveryAttempts=${recoveryAttemptCount.get()}, " +
                "lastPosition=${lastPositionMs.get()}, " +
                "buffering=${isBuffering.get()}}"
    }
}

/**
 * SingWatch extension for Karaoke-specific scenarios.
 */
class KaraokeSingWatch(
    context: Context,
    player: ExoPlayer,
    private val karaokeController: KaraokeController
) : SingWatch(context, player,
    onStuck = { reason ->
        Log.w("KaraokeSingWatch", "Karaoke playback stuck: $reason")
        karaokeController.onPlaybackStuck(reason)
    },
    onRecovered = {
        Log.i("KaraokeSingWatch", "Karaoke playback recovered")
        karaokeController.onPlaybackRecovered()
    }
) {
    /**
     * Monitor karaoke-specific conditions like:
     * - Vocal stem sync drift
     * - Microphone input issues
     * - Recording failures
     */
    fun checkKaraokeSync(vocalPositionMs: Long, accompanimentPositionMs: Long, thresholdMs: Long = 100): Boolean {
        val drift = kotlin.math.abs(vocalPositionMs - accompanimentPositionMs)
        if (drift > thresholdMs) {
            Log.w("KaraokeSingWatch", "Stem sync drift detected: ${drift}ms")
            return false
        }
        return true
    }
}

/**
 * Interface for karaoke controller to handle playback events.
 */
interface KaraokeController {
    fun onPlaybackStuck(reason: String)
    fun onPlaybackRecovered()
    fun onVocalSeparationComplete(result: Separation.Result?)
    fun onRecordingStart()
    fun onRecordingStop(uri: android.net.Uri?)
    fun onRecordingError(error: String)
}