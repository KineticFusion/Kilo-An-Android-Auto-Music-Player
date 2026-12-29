package com.example.kilo.playback.engine

import android.content.Context
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Eliminates ghost / unwanted autoplay across KILO v3.9.0.
 *
 * Guarantees:
 * - Background workers (downloads, upscaler completion, in-place FLAC replacement, Spotify sync,
 *   offline failover) can NEVER start playback if the player is paused.
 * - Duplicate/stray KEYCODE_MEDIA_PLAY events within 2000 ms of an explicit Pause/Stop are ignored.
 * - Cold Bluetooth connect broadcasts do not auto-resume unless the user enables
 *   "Resume on Bluetooth Connect" (defaults to OFF).
 * - Consecutive error skips are capped at 3 to prevent runaway skip loops.
 */
object PlaybackIntentGuard {
    const val PREFS_NAME = "vybe_app_settings"
    const val PREF_RESUME_ON_BLUETOOTH_CONNECT = "resume_on_bluetooth_connect"
    const val PAUSE_PLAY_KEY_GUARD_MS = 2_000L
    const val MAX_CONSECUTIVE_ERROR_SKIPS = 3

    private val lastExplicitPauseElapsedMs = AtomicLong(0L)
    private val lastExplicitPlayElapsedMs = AtomicLong(0L)
    private val consecutiveErrorSkips = AtomicInteger(0)

    @Volatile
    var lastExplicitPauseReason: String = ""
        private set

    fun markExplicitPauseOrStop(reason: String) {
        lastExplicitPauseElapsedMs.set(SystemClock.elapsedRealtime())
        lastExplicitPauseReason = reason
        KiloEngineLog.info("intentGuard explicitPause reason=$reason")
    }

    fun markExplicitPlay(source: String) {
        lastExplicitPlayElapsedMs.set(SystemClock.elapsedRealtime())
        consecutiveErrorSkips.set(0)
        KiloEngineLog.info("intentGuard explicitPlay source=$source")
    }

    fun recordPlaybackHealthy() {
        consecutiveErrorSkips.set(0)
    }

    /**
     * Checks whether a consecutive error skip is permitted (capped at 3).
     * Returns true if skip should proceed, false if the cap was reached.
     */
    fun tryAcquireErrorSkip(trackId: String): Boolean {
        val count = consecutiveErrorSkips.incrementAndGet()
        return if (count <= MAX_CONSECUTIVE_ERROR_SKIPS) {
            KiloEngineLog.playerErrorRecovery(trackId, "SKIP", "allowed", count, "cap=$MAX_CONSECUTIVE_ERROR_SKIPS")
            true
        } else {
            KiloEngineLog.playerErrorRecovery(trackId, "SKIP_CAP_REACHED", "stop_loop", count, "cap=$MAX_CONSECUTIVE_ERROR_SKIPS")
            false
        }
    }

    fun resetErrorSkips() {
        consecutiveErrorSkips.set(0)
    }

    /**
     * Gate for background tasks (offline failover, downloads, upscaler swap, Spotify sync).
     * Returns true ONLY if playback was already actively playing.
     */
    fun canBackgroundResume(
        source: String,
        isPlaying: Boolean,
        playWhenReady: Boolean,
        trackId: String = ""
    ): Boolean {
        val allowed = isPlaying && playWhenReady
        if (!allowed) {
            KiloEngineLog.intentGuardBlocked(
                source = source,
                reason = "player_paused(isPlaying=$isPlaying,playWhenReady=$playWhenReady)",
                trackId = trackId
            )
        }
        return allowed
    }

    /**
     * Returns whether a hardware/BT KEYCODE_MEDIA_PLAY event should be ignored.
     * Ignores stray/duplicate play keys within 2000 ms of explicit Pause/Stop,
     * and cold Bluetooth connect broadcasts when the toggle is OFF.
     */
    fun shouldIgnoreMediaPlayKey(context: Context, isColdBluetoothConnect: Boolean = false): Boolean {
        val now = SystemClock.elapsedRealtime()
        val pausedAt = lastExplicitPauseElapsedMs.get()
        if (pausedAt > 0L && now - pausedAt < PAUSE_PLAY_KEY_GUARD_MS) {
            KiloEngineLog.intentGuardBlocked(
                source = "media_button_play",
                reason = "stray_play_after_pause_${now - pausedAt}ms"
            )
            return true
        }
        if (isColdBluetoothConnect && !isResumeOnBluetoothConnectEnabled(context)) {
            KiloEngineLog.intentGuardBlocked(
                source = "bluetooth_connect",
                reason = "resume_on_bluetooth_connect_off"
            )
            return true
        }
        return false
    }

    fun isResumeOnBluetoothConnectEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(PREF_RESUME_ON_BLUETOOTH_CONNECT, false) // Defaults strictly to OFF
    }

    fun setResumeOnBluetoothConnectEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREF_RESUME_ON_BLUETOOTH_CONNECT, enabled)
            .apply()
        KiloEngineLog.info("resumeOnBluetoothConnect=$enabled")
    }
}
