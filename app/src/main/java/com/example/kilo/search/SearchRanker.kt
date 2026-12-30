package com.example.kilo.search

import android.util.Log
import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.MoodTrackResolver
import kotlin.math.ln

/**
 * KILO v3.9.2 — Query Intent Classification + Multi-Signal Unicode-Safe Search Ranker (`KiloSearch`).
 */
enum class SearchQueryIntent {
    MOOD_OR_ACTIVITY,
    ALBUM_PLAYLIST,
    SPECIFIC_TRACK_OR_ARTIST
}

object QueryIntentClassifier {
    private val MOOD_TOKENS = setOf(
        "night", "drive", "gym", "workout", "study", "sleep", "chill", "rain",
        "party", "sad", "morning", "road", "trip", "lofi", "focus", "relax",
        "late", "vibes", "vibe", "mood", "feel", "feels", "running", "jog",
        "commute", "romantic", "broken", "heartbreak"
    )
    private val GENERIC_INTENT_WORDS = setOf("songs", "song", "music", "tracks", "playlist", "mix", "radio")

    fun classify(rawQuery: String): SearchQueryIntent {
        val norm = MoodTrackResolver.normalizeUnicode(rawQuery)
        if (norm.isBlank()) return SearchQueryIntent.SPECIFIC_TRACK_OR_ARTIST
        val tokens = norm.split(" ").filter { it.isNotBlank() }
        if (tokens.any { it in setOf("album", "playlist", "ep", "soundtrack", "ost") } && tokens.size >= 2) {
            return SearchQueryIntent.ALBUM_PLAYLIST
        }
        val moodHits = tokens.count { it in MOOD_TOKENS }
        val genericHits = tokens.count { it in GENERIC_INTENT_WORDS }
        if ((moodHits >= 2) || (moodHits >= 1 && genericHits >= 1)) {
            return SearchQueryIntent.MOOD_OR_ACTIVITY
        }
        return SearchQueryIntent.SPECIFIC_TRACK_OR_ARTIST
    }
}

data class RankedSearchCandidate(
    val song: SongItemClean,
    val source: String = "ytm",
    val playCount: Long = 0L,
    val isOfficialAudio: Boolean = false,
    val corroboratedCrossSource: Boolean = false,
    val apiRankIndex: Int = -1
)

object SearchRanker {
    private const val TAG = "KiloSearch"

    private val JUNK_MODIFIERS = listOf(
        "1 hour", "non-stop", "non stop", "jukebox", "slowed", "sped up",
        "type beat", "feel", "vibes", "karaoke", "no copyright", "cover", "loop",
        "reupload", "re-upload", "whatsapp", "status", "8d audio", "bass boosted",
        "lyric video", "lyrics video", "nightcore"
    )

    fun rankAndDeduplicate(
        rawQuery: String,
        candidates: List<RankedSearchCandidate>
    ): List<SongItemClean> {
        val startNs = System.nanoTime()
        val intent = QueryIntentClassifier.classify(rawQuery)
        val normQuery = MoodTrackResolver.normalizeUnicode(rawQuery)
        val queryTokens = normQuery.split(" ").filter { it.isNotBlank() }
        val userWantsModifier = JUNK_MODIFIERS.filter { normQuery.contains(it) }.toSet()

        data class Scored(val cand: RankedSearchCandidate, val key: String, val score: Double)

        val scored = candidates.mapNotNull { cand ->
            val normTitle = MoodTrackResolver.normalizeUnicode(cand.song.title)
            val normArtist = MoodTrackResolver.normalizeUnicode(cand.song.artist)
            if (normTitle.isBlank() && normArtist.isBlank()) return@mapNotNull null

            val version = MoodTrackResolver.extractVersionTag(cand.song.title)
            val key = MoodTrackResolver.trackIdentityKey(cand.song.title, cand.song.artist, version)

            var score = 0.0
            // 1. Text relevance (Unicode-safe)
            when {
                normTitle == normQuery -> score += 32.0
                normTitle.startsWith(normQuery) && normQuery.isNotBlank() -> score += 20.0
                normTitle.contains(normQuery) && normQuery.isNotBlank() -> score += 12.0
            }
            if (queryTokens.isNotEmpty()) {
                val combined = "$normTitle $normArtist"
                val matched = queryTokens.count { qt -> combined.contains(qt) }
                score += (matched.toDouble() / queryTokens.size.toDouble()) * 16.0
            }

            // 2. Authority / officialness
            if (cand.isOfficialAudio) score += 14.0
            if (cand.source.equals("jiosaavn", ignoreCase = true) || cand.source.equals("flac", ignoreCase = true)) {
                score += 6.0
            }

            // 3. Strong log-scaled popularity (real views/plays dominate over reuploaders!)
            if (cand.playCount > 0L) {
                score += ln(1.0 + cand.playCount.toDouble()) * 3.8
            }
            // API-rank tie-breaker preserves YTM's official popularity order when view counts are missing
            if (cand.apiRankIndex >= 0) {
                score += (25 - cand.apiRankIndex).coerceAtLeast(0) * 0.65
            }

            // 4. Cross-source consensus boost
            if (cand.corroboratedCrossSource) score += 9.0

            // 5. Duration & junk-tag penalties
            val dur = cand.song.durationMs
            if (intent != SearchQueryIntent.ALBUM_PLAYLIST && dur > 0L) {
                if (dur in 90_000L..420_000L) score += 4.0
                else if (dur < 60_000L || dur > 600_000L) score -= 10.0
            }
            JUNK_MODIFIERS.forEach { mod ->
                if (mod !in userWantsModifier && normTitle.contains(mod)) {
                    score -= 11.0
                }
            }

            Scored(cand, key, score)
        }

        // Version-safe deduplication: keep highest-scoring entry per (title, artist, versionTag)
        val deduped = scored
            .sortedByDescending { it.score }
            .distinctBy { it.key }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        runCatching {
            val top5 = deduped.take(5).joinToString(" || ") {
                "${it.cand.song.title} | ${it.cand.song.artist} | ${it.cand.source} | ${"%.1f".format(it.score)}"
            }
            Log.i(
                TAG,
                "intent=$intent raw=${candidates.size} filtered=${deduped.size} ms=$elapsedMs top5=[$top5]"
            )
        }
        return deduped.map { it.cand.song }
    }
}
