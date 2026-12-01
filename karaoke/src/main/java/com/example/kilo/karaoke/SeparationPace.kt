package com.example.kilo.karaoke

import androidx.media3.common.Player

/**
 * Adaptive quality selector based on measured device throughput (song-seconds per wall-second).
 */
object SeparationPace {
    const val KEEPS_UP = 1.3
    const val FULL_FROM = 2.0
    const val LIGHT_GAIN = 1.5

    fun choose(engineAvailable: Boolean, fullSpeed: Double?, lightSpeed: Double?): StemQuality {
        if (!engineAvailable) return StemQuality.QUICK
        val f = fullSpeed ?: lightSpeed?.div(LIGHT_GAIN) ?: return StemQuality.FULL
        val l = lightSpeed ?: (f * LIGHT_GAIN)
        return when {
            f >= FULL_FROM -> StemQuality.FULL
            l >= KEEPS_UP -> StemQuality.LIGHT
            else -> StemQuality.QUICK
        }
    }

    fun blend(previous: Double?, sample: Double): Double =
        previous?.let { 0.6 * it + 0.4 * sample } ?: sample

    fun speed(songSeconds: Double, elapsedMs: Long): Double =
        songSeconds * 1000.0 / elapsedMs.coerceAtLeast(1L)
}

/**
 * Watchdog tracking whether playback is stalled while background stem separation is active.
 */
internal class PlaybackWatchdog(private val limitMs: Long) {
    private var stuckSinceMs = -1L

    fun check(isStuck: Boolean, nowMs: Long): Boolean {
        if (!isStuck) {
            stuckSinceMs = -1L
            return false
        }
        if (stuckSinceMs < 0L) stuckSinceMs = nowMs
        return nowMs - stuckSinceMs >= limitMs
    }

    fun stuckDurationMs(nowMs: Long): Long = if (stuckSinceMs < 0L) 0L else nowMs - stuckSinceMs

    fun reset() {
        stuckSinceMs = -1L
    }

    companion object {
        const val STUCK_MS = 12_000L
        const val OFF_STUCK_MS = 2_000L

        fun isPlayerStuck(playWhenReady: Boolean, state: Int, hasError: Boolean): Boolean =
            playWhenReady && (state == Player.STATE_BUFFERING || (state == Player.STATE_IDLE && hasError))

        fun counts(busy: Boolean, playWhenReady: Boolean, state: Int, hasError: Boolean): Boolean =
            busy && isPlayerStuck(playWhenReady, state, hasError)

        fun isEngineBroken(unfinishedCount: Int, brokenVersion: Int, currentVersion: Int): Boolean =
            brokenVersion == currentVersion || unfinishedCount >= 2
    }
}
