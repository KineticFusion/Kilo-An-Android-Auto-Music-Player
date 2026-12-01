package com.example.kilo.qol

import android.content.Context
import android.content.SharedPreferences

/**
 * Lyrics timing nudge (PRD Phase 4 QoL #4): per-track persistent `±100ms` steps,
 * clamped to `±2000ms`. (Sync Offset in karaoke uses `±2000ms` separately.)
 */
class LyricsOffset(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Current offset in ms for [trackId] (default 0). */
    fun offsetMs(trackId: String): Int = prefs.getInt(key(trackId), 0)

    /** Nudge by [deltaMs] (e.g. +100 / -100); clamped; persists. */
    fun nudge(trackId: String, deltaMs: Int): Int {
        val next = (offsetMs(trackId) + deltaMs).coerceIn(MIN_MS, MAX_MS)
        prefs.edit().putInt(key(trackId), next).apply()
        return next
    }

    fun set(trackId: String, offsetMs: Int): Int {
        val clamped = offsetMs.coerceIn(MIN_MS, MAX_MS)
        prefs.edit().putInt(key(trackId), clamped).apply()
        return clamped
    }

    fun reset(trackId: String) { prefs.edit().remove(key(trackId)).apply() }

    companion object {
        const val STEP_MS = 100
        const val MIN_MS = -2000
        const val MAX_MS = 2000
        private const val PREFS = "kilo_lyrics_offset"
        private fun key(trackId: String) = "offset_ms_$trackId"
    }
}
