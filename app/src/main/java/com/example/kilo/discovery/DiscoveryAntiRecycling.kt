package com.example.kilo.discovery

import android.content.Context
import com.example.kilo.companion.SongItemClean

/**
 * KILO v3.9.2 — Cross-source anti-recycling cooldown, rotating `seedCursor`,
 * and rolling `shownTrackIds` impression buffer (all timestamps strictly in ms).
 */
object DiscoveryAntiRecycling {
    private const val PREFS = "kilo_anti_recycling_v1"
    private const val KEY_SEED_CURSOR = "seed_cursor"
    private const val KEY_SHOWN_IDS = "shown_track_ids"
    private const val MAX_SHOWN_RING = 150
    private const val DAY_MS = 86_400_000L

    data class PlayEventMs(
        val canonicalId: String,
        val title: String,
        val artist: String,
        val listenedMs: Long,
        val durationMs: Long,
        val playedAtMs: Long
    ) {
        val qualifiesAsPlay: Boolean
            get() = listenedMs >= 30_000L || (durationMs > 0L && listenedMs.toDouble() / durationMs.toDouble() >= 0.50)

        val normalizedKey: String
            get() = MoodTrackResolver.trackIdentityKey(title, artist)
    }

    /** Rotate seed cursor persisted across app launches & refreshes. */
    fun nextSeedCursor(context: Context): Int {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val next = p.getInt(KEY_SEED_CURSOR, 0) + 1
        p.edit().putInt(KEY_SEED_CURSOR, next).apply()
        return next
    }

    /** Record displayed track impressions into a bounded ~150-entry rolling ring buffer. */
    fun recordShownImpressions(context: Context, songs: List<SongItemClean>) {
        if (songs.isEmpty()) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = p.getString(KEY_SHOWN_IDS, "")
            .orEmpty()
            .split("|")
            .filter { it.isNotBlank() }
            .toMutableList()
        songs.forEach { s ->
            val key = MoodTrackResolver.trackIdentityKey(s.title, s.artist)
            if (key.isNotBlank()) current.add(key)
        }
        val trimmed = current.distinct().takeLast(MAX_SHOWN_RING)
        p.edit().putString(KEY_SHOWN_IDS, trimmed.joinToString("|")).apply()
    }

    fun shownKeys(context: Context): Set<String> {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getString(KEY_SHOWN_IDS, "")
            .orEmpty()
            .split("|")
            .filter { it.isNotBlank() }
            .toSet()
    }

    /**
     * Pure cooldown filter with cross-source twin matching (YTM <-> JioSaavn <-> Local)
     * and safe graceful relaxation: 14d -> 7d -> 3d (never dumps Recently Played silently).
     */
    fun filterWithCooldown(
        candidates: List<SongItemClean>,
        playHistory: List<PlayEventMs>,
        nowMs: Long = System.currentTimeMillis(),
        shownImpressions: Set<String> = emptySet(),
        minTargetCount: Int = 12
    ): List<SongItemClean> {
        val qualified = playHistory.filter { it.qualifiesAsPlay }
        // Hard-exclude last 50 played tracks (both canonicalId and normalized cross-source key)
        val last50 = qualified.sortedByDescending { it.playedAtMs }.take(50)
        val hardExcludedIds = last50.map { it.canonicalId }.toSet()
        val hardExcludedKeys = last50.map { it.normalizedKey }.filter { it.isNotBlank() }.toSet()

        val windowsDays = listOf(14L, 7L, 3L)
        for (days in windowsDays) {
            val cutoffMs = nowMs - (days * DAY_MS)
            val recent = qualified.filter { it.playedAtMs >= cutoffMs }
            val recentIds = recent.map { it.canonicalId }.toSet() + hardExcludedIds
            val recentKeys = recent.map { it.normalizedKey }.filter { it.isNotBlank() }.toSet() + hardExcludedKeys

            val filtered = candidates.filterNot { song ->
                val normKey = MoodTrackResolver.trackIdentityKey(song.title, song.artist)
                song.id in recentIds || (normKey.isNotBlank() && normKey in recentKeys)
            }
            if (filtered.size >= minTargetCount || days == windowsDays.last()) {
                // Push unplayed shown impressions behind truly unseen tracks
                val unseen = filtered.filterNot { MoodTrackResolver.trackIdentityKey(it.title, it.artist) in shownImpressions }
                val seen = filtered.filter { MoodTrackResolver.trackIdentityKey(it.title, it.artist) in shownImpressions }
                return unseen + seen
            }
        }
        return emptyList()
    }
}
