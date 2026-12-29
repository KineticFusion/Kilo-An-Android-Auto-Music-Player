package com.example.kilo.playback.engine

import android.util.Log

/**
 * Unified diagnostics logger for KILO v3.9.0 Split-Plane Engine.
 * Tag: `KiloEngine`
 */
object KiloEngineLog {
    const val TAG = "KiloEngine"

    fun deckBState(state: String, reason: String = "", trackId: String = "") {
        val msg = "deckBState=$state reason=$reason id=$trackId"
        Log.i(TAG, msg)
        KiloDiagnosticBuffer.record("DeckB", msg)
    }

    fun oboeStreamState(state: String, negotiatedRate: Int = -1, detail: String = "") {
        val msg = "oboeStreamState=$state negotiatedRate=$negotiatedRate $detail".trim()
        Log.i(TAG, msg)
        KiloDiagnosticBuffer.record("Oboe", msg)
    }

    fun playbackResumption(latencyMs: Long, itemCount: Int, startIndex: Int, positionMs: Long, source: String) {
        val msg = "onPlaybackResumption latencyMs=$latencyMs items=$itemCount startIndex=$startIndex posMs=$positionMs source=$source"
        Log.i(TAG, msg)
        KiloDiagnosticBuffer.record("AAResume", msg)
    }

    fun resolvingDataSource(
        trackId: String,
        tier: String,
        hit: Boolean,
        elapsedMs: Long,
        detail: String = ""
    ) {
        val msg = "ResolvingDataSource id=$trackId tier=$tier cache=${if (hit) "HIT" else "MISS"} ms=$elapsedMs $detail".trim()
        Log.i(TAG, msg)
        KiloDiagnosticBuffer.record("Resolver", msg)
    }

    fun playWhenReadyChanged(trackId: String, playWhenReady: Boolean, reason: Int, suppression: Int) {
        val msg = "playWhenReady=$playWhenReady reason=$reason suppression=$suppression id=$trackId"
        Log.i(TAG, msg)
        KiloDiagnosticBuffer.record("Intent", msg)
    }

    fun playerErrorRecovery(trackId: String, errorCode: String, action: String, attempt: Int, detail: String = "") {
        val msg = "onPlayerError id=$trackId code=$errorCode action=$action attempt=$attempt $detail".trim()
        Log.w(TAG, msg)
        KiloDiagnosticBuffer.record("Error", msg)
    }

    fun intentGuardBlocked(source: String, reason: String, trackId: String = "") {
        val msg = "PlaybackIntentGuard BLOCKED source=$source reason=$reason id=$trackId"
        Log.w(TAG, msg)
        KiloDiagnosticBuffer.record("Guard", msg)
    }

    fun info(message: String) {
        Log.i(TAG, message)
        KiloDiagnosticBuffer.record("Engine", message)
    }
}
