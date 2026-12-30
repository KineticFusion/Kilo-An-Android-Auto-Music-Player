package com.example.kilo.discovery

import android.util.Log
import com.example.kilo.companion.SongItemClean
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * KILO v3.9.2 — Shared 3-Hop Mood/Theme Track Resolver (`KiloMood`).
 * Eliminates raw `searchSongs(moodPhrase)` SEO filler ("Night Drive Feel", "Night Drive Changes").
 *
 *  Hop 1: Curated browse/playlist search (never raw song titles).
 *  Hop 2: Parallel playlist unpacking (3s timeout/playlist) + cross-playlist consensus boost.
 *  Hop 3: Anti-SEO spam rejection, duration floor, 2-word title-stem cap & Jaccard diversity filter.
 */
object MoodTrackResolver {
    private const val TAG = "KiloMood"
    private const val CACHE_TTL_MS = 15 * 60 * 1000L

    private data class CachedMood(val result: ResolveResult, val storedAtMs: Long)
    private val moodCache = ConcurrentHashMap<String, CachedMood>()

    private val JUNK_TAGS = listOf(
        "type beat", "1 hour", "2 hour", "10 hour", "non-stop", "non stop",
        "jukebox", "karaoke", "no copyright", "copyright free", "background music",
        "sleep loop", "study loop", "compilation", "full album", "megamix", "mashup mix"
    )

    private val MOOD_FILLER_TOKENS = setOf(
        "feel", "feels", "vibe", "vibes", "changes", "echo", "echoes", "ambient",
        "mood", "songs", "music", "playlist", "mix", "radio", "relaxing", "chill",
        "background", "loop", "instrumental", "session", "tape"
    )

    data class ResolveStats(
        val queryOrBrowseId: String,
        val playlistsSelected: Int,
        val consensusHits: Int,
        val seoSpamDropped: Int,
        val stemDupesDropped: Int,
        val finalCount: Int,
        val elapsedMs: Long
    )

    data class ResolveResult(
        val songs: List<SongItemClean>,
        val stats: ResolveStats
    )

    /**
     * Pure filtering/ranking helper exposed directly for unit testing without Android network deps.
     */
    fun filterAndRankFromPlaylists(
        moodQuery: String,
        playlistTrackLists: List<List<SongItemClean>>,
        excludedKeys: Set<String> = emptySet(),
        limit: Int = 40
    ): ResolveResult {
        val startNs = System.nanoTime()
        val normMoodPhrase = normalizeUnicode(moodQuery)
            .split(" ")
            .filter { it.isNotBlank() && it !in setOf("songs", "song", "music", "playlist", "playlists", "mix", "vibe", "vibes") }
            .joinToString(" ")

        // Count cross-playlist consensus per normalized track identity
        val playlistPresence = mutableMapOf<String, MutableSet<Int>>()
        val bestTrackByKey = LinkedHashMap<String, SongItemClean>()
        val allowJunk = JUNK_TAGS.any { normMoodPhrase.contains(it) }

        playlistTrackLists.forEachIndexed { pIdx, tracks ->
            tracks.forEach { song ->
                val key = trackIdentityKey(song.title, song.artist)
                if (key.isBlank()) return@forEach
                playlistPresence.getOrPut(key) { mutableSetOf() }.add(pIdx)
                val existing = bestTrackByKey[key]
                if (existing == null || (existing.coverUrl.isBlank() && song.coverUrl.isNotBlank())) {
                    bestTrackByKey[key] = song
                }
            }
        }

        var seoSpamDropped = 0
        var consensusHits = 0

        data class Scored(val song: SongItemClean, val key: String, val score: Double, val stem: String, val tokens: Set<String>)

        val scored = mutableListOf<Scored>()
        bestTrackByKey.forEach { (key, song) ->
            if (key in excludedKeys || song.id in excludedKeys) return@forEach
            val normTitle = normalizeUnicode(song.title)
            val normArtist = normalizeUnicode(song.artist)
            if (normTitle.isBlank()) return@forEach

            // Duration floor / ceiling unless user explicitly asked for mixes/loops
            val dur = song.durationMs
            if (!allowJunk && dur > 0L && (dur < 75_000L || dur > 540_000L)) {
                seoSpamDropped++
                return@forEach
            }

            // Junk tag rejection
            if (!allowJunk && JUNK_TAGS.any { normTitle.contains(it) || normArtist.contains(it) }) {
                seoSpamDropped++
                return@forEach
            }

            val consensusCount = playlistPresence[key]?.size ?: 1
            if (consensusCount >= 2) consensusHits++

            // Literal mood-title stuffing rejection / heavy penalty
            val literalMoodHit = normMoodPhrase.length >= 4 && normTitle.contains(normMoodPhrase)
            val titleTokens = normTitle.split(" ").filter { it.isNotBlank() }.toSet()
            val fillerCount = titleTokens.count { it in MOOD_FILLER_TOKENS }
            val hasAuthority = consensusCount >= 2 || song.artist.isNotBlank() && !normArtist.contains("unknown") && !normArtist.contains("lofi") && !normArtist.contains("mood")

            if (literalMoodHit && consensusCount < 2 && (fillerCount >= 1 || !hasAuthority)) {
                seoSpamDropped++
                return@forEach
            }

            var score = consensusCount * 10.0
            if (literalMoodHit) score -= 9.5
            score -= fillerCount * 1.2
            if (song.coverUrl.isNotBlank()) score += 0.8
            if (dur in 120_000L..320_000L) score += 1.5

            val stemWords = normTitle.split(" ").filter { it.isNotBlank() }.take(2)
            val stem = stemWords.joinToString(" ")
            scored.add(Scored(song, key, score, stem, titleTokens))
        }

        val sorted = scored.sortedByDescending { it.score }

        // Hop 3 diversity caps: max 1 track per 2-word title stem per 10-track window,
        // Jaccard similarity < 0.50 within same window, max 1 track per primary artist per 6 slots.
        val accepted = mutableListOf<Scored>()
        var stemDupesDropped = 0

        for (cand in sorted) {
            if (accepted.size >= limit) break
            val window10 = accepted.takeLast(10)
            val window6 = accepted.takeLast(6)

            if (cand.stem.isNotBlank() && window10.any { it.stem == cand.stem }) {
                stemDupesDropped++
                continue
            }
            if (cand.tokens.size >= 2 && window10.any { jaccard(cand.tokens, it.tokens) >= 0.50 }) {
                stemDupesDropped++
                continue
            }
            val primaryArtist = normalizeUnicode(cand.song.artist).substringBefore(",").trim()
            if (primaryArtist.isNotBlank() && window6.any {
                    normalizeUnicode(it.song.artist).substringBefore(",").trim() == primaryArtist
                }
            ) {
                continue
            }
            accepted.add(cand)
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        val stats = ResolveStats(
            queryOrBrowseId = moodQuery,
            playlistsSelected = playlistTrackLists.size,
            consensusHits = consensusHits,
            seoSpamDropped = seoSpamDropped,
            stemDupesDropped = stemDupesDropped,
            finalCount = accepted.size,
            elapsedMs = elapsedMs
        )
        runCatching {
            Log.i(
                TAG,
                "mood='${stats.queryOrBrowseId}' playlists=${stats.playlistsSelected} " +
                    "consensus=${stats.consensusHits} seoDropped=${stats.seoSpamDropped} " +
                    "stemDropped=${stats.stemDupesDropped} final=${stats.finalCount} elapsed=${stats.elapsedMs}ms"
            )
        }
        return ResolveResult(accepted.map { it.song }, stats)
    }

    /**
     * Full async 3-hop resolver using caller-supplied playlist search & unpacker lambdas
     * (keeps resolver testable and decoupled from singleton repositories).
     */
    suspend fun resolveMoodTracks(
        moodQuery: String,
        browseId: String? = null,
        browseParams: String? = null,
        excludedKeys: Set<String> = emptySet(),
        limit: Int = 40,
        fetchBrowsePlaylists: (suspend (String, String?) -> List<String>)? = null,
        searchPlaylistIds: suspend (String) -> List<String>,
        unpackPlaylist: suspend (String) -> List<SongItemClean>,
        onProgressiveBatch: ((List<SongItemClean>) -> Unit)? = null
    ): ResolveResult = coroutineScope {
        val label = browseId?.takeIf { it.isNotBlank() } ?: moodQuery
        val cacheKey = label.lowercase(Locale.ROOT).trim()
        val nowMs = System.currentTimeMillis()
        moodCache[cacheKey]?.takeIf { nowMs - it.storedAtMs < CACHE_TTL_MS && it.result.songs.isNotEmpty() }?.let { hit ->
            val filtered = hit.result.songs.filterNot {
                val k = trackIdentityKey(it.title, it.artist)
                it.id in excludedKeys || k in excludedKeys
            }
            if (filtered.isNotEmpty()) {
                onProgressiveBatch?.invoke(filtered.take(limit))
                return@coroutineScope hit.result.copy(songs = filtered.take(limit))
            }
        }

        val playlistIds = mutableListOf<String>()
        if (!browseId.isNullOrBlank() && fetchBrowsePlaylists != null) {
            playlistIds += withTimeoutOrNull(2_000L) {
                runCatching { fetchBrowsePlaylists(browseId, browseParams) }.getOrDefault(emptyList())
            }.orEmpty()
        }
        if (playlistIds.size < 3) {
            val searched = withTimeoutOrNull(2_200L) {
                runCatching { searchPlaylistIds(moodQuery) }.getOrDefault(emptyList())
            }.orEmpty()
            playlistIds += searched
        }
        // Cap to 4 playlists for fast response & zero socket starvation
        val selected = playlistIds.distinct().take(4)
        if (selected.isEmpty()) {
            return@coroutineScope filterAndRankFromPlaylists(label, emptyList(), excludedKeys, limit = limit)
        }

        // Fastest-first channel streaming: emit the FIRST non-empty playlist immediately
        // instead of blocking on playlist 0 if playlist 0 is slow.
        val channel = Channel<List<SongItemClean>>(Channel.UNLIMITED)
        val jobs = selected.map { pid ->
            launch {
                val tracks = withTimeoutOrNull(2_000L) {
                    runCatching { unpackPlaylist(pid) }.getOrDefault(emptyList())
                }.orEmpty()
                channel.send(tracks)
            }
        }

        val collected = mutableListOf<List<SongItemClean>>()
        var emittedInitial = false
        repeat(selected.size) {
            val tracks = channel.receive()
            if (tracks.isNotEmpty()) {
                collected.add(tracks)
                if (!emittedInitial && onProgressiveBatch != null) {
                    emittedInitial = true
                    val partial = filterAndRankFromPlaylists(label, collected, excludedKeys, limit = 20)
                    if (partial.songs.isNotEmpty()) onProgressiveBatch(partial.songs)
                }
            }
        }
        jobs.forEach { it.join() }

        val finalResult = filterAndRankFromPlaylists(label, collected, excludedKeys, limit = limit)
        if (finalResult.songs.isNotEmpty()) {
            moodCache[cacheKey] = CachedMood(finalResult, System.currentTimeMillis())
        }
        finalResult
    }

    /** Unicode-safe normalization keeping Hindi/Kannada/Tamil/Japanese/accented Latin intact. */
    fun normalizeUnicode(raw: String): String {
        if (raw.isBlank()) return ""
        val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val sb = StringBuilder(nfkc.length)
        var lastSpace = true
        for (ch in nfkc) {
            if (Character.isLetterOrDigit(ch) || Character.getType(ch) == Character.NON_SPACING_MARK.toInt() || Character.getType(ch) == Character.COMBINING_SPACING_MARK.toInt()) {
                sb.append(ch)
                lastSpace = false
            } else if (!lastSpace) {
                sb.append(' ')
                lastSpace = true
            }
        }
        return sb.toString().trim()
    }

    fun trackIdentityKey(title: String, artist: String, versionTag: String = extractVersionTag(title)): String {
        val nt = normalizeUnicode(title)
        val na = normalizeUnicode(artist).substringBefore(",").trim()
        if (nt.isBlank()) return ""
        return "$nt|$na|$versionTag"
    }

    fun extractVersionTag(title: String): String {
        val l = title.lowercase(Locale.ROOT)
        return when {
            l.contains("slowed") -> "SLOWED"
            l.contains("sped up") || l.contains("nightcore") -> "SPED_UP"
            l.contains("remix") -> "REMIX"
            l.contains("acoustic") || l.contains("unplugged") -> "ACOUSTIC"
            l.contains("instrumental") || l.contains("karaoke") -> "INSTRUMENTAL"
            l.contains("live") -> "LIVE"
            else -> "STUDIO"
        }
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        if (inter == 0) return 0.0
        val union = a.size + b.size - inter
        return inter.toDouble() / union.toDouble()
    }
}
