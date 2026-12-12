package com.example.kilo.domain.search

import com.example.kilo.companion.SongItemClean
import com.example.kilo.data.remote.jiosaavn.JioSaavnProvider
import com.example.kilo.domain.audio.AudioQualityBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class SearchFilterChip(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
    LOCAL_FLAC("Local/FLAC")
}

data class UnifiedSearchResult(
    val song: SongItemClean,
    val badge: AudioQualityBadge,
    val score: Double,
    val alternateSources: List<SongItemClean> = emptyList()
)

object UnifiedSearchEngine {
    private val NOISE_REGEX = Regex(
        """(?i)\s*[\(\[]\s*(?:official\s*(?:music\s*)?video|lyric\s*video|lyrics?|4k|hd|hq|audio|full\s*song|visualizer|remastered(?:\s+\d{4})?)\s*[\)\]]|\s*\b(?:feat\.?|ft\.?)\s+[^,\-\(\[]+"""
    )

    fun normalizeForMatch(raw: String): String {
        val stripped = NOISE_REGEX.replace(raw, " ")
        val nfd = Normalizer.normalize(stripped, Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private val VERSION_TAG_REGEX = Regex(
        """\b(remix|live|acoustic|instrumental|unplugged|slowed|reverb|nightcore|sped\s*up|vip|edit|radio\s*edit)\b""",
        RegexOption.IGNORE_CASE
    )

    private fun extractVersionTag(title: String): String =
        VERSION_TAG_REGEX.findAll(title).map { it.value.lowercase().trim() }.sorted().joinToString("|")

    fun primaryArtist(raw: String): String =
        normalizeForMatch(raw.substringBefore(",").substringBefore("&").substringBefore(" feat"))

    fun similarityScore(query: String, title: String, artist: String): Double {
        val nq = normalizeForMatch(query)
        val nt = normalizeForMatch(title)
        val na = primaryArtist(artist)
        if (nq.isBlank() || nt.isBlank()) return 0.0

        val qTokens = nq.split(' ').filter { it.isNotBlank() }.toSet()
        val combinedTokens = "$nt $na".split(' ').filter { it.isNotBlank() }.toSet()
        val overlap = if (qTokens.isEmpty()) 0.0 else qTokens.count { it in combinedTokens }.toDouble() / qTokens.size

        val levDist = levenshtein(nq, nt)
        val maxLen = max(nq.length, nt.length).coerceAtLeast(1)
        val levSim = 1.0 - (levDist.toDouble() / maxLen)

        val exactBonus = if (nt == nq || "$nt $na".contains(nq)) 0.25 else 0.0
        return (overlap * 0.55) + (levSim * 0.45) + exactBonus
    }

    suspend fun searchAndDeduplicate(
        query: String,
        filter: SearchFilterChip = SearchFilterChip.ALL,
        ytmProvider: suspend (String) -> List<SongItemClean> = { emptyList() },
        localFlacProvider: suspend (String) -> List<SongItemClean> = { emptyList() },
        spotifyProvider: suspend (String) -> List<SongItemClean> = { emptyList() }
    ): List<UnifiedSearchResult> = withContext(Dispatchers.Default) {
        if (query.isBlank()) return@withContext emptyList()

        val allCandidates = coroutineScope {
            val flacDef = async(Dispatchers.IO) { runCatching { localFlacProvider(query) }.getOrDefault(emptyList()) }
            val saavnDef = async(Dispatchers.IO) {
                if (filter == SearchFilterChip.LOCAL_FLAC) emptyList()
                else runCatching { JioSaavnProvider.searchSongs(query, limit = 15) }.getOrDefault(emptyList())
            }
            val ytmDef = async(Dispatchers.IO) {
                if (filter == SearchFilterChip.LOCAL_FLAC) emptyList()
                else runCatching { ytmProvider(query) }.getOrDefault(emptyList())
            }
            val spDef = async(Dispatchers.IO) {
                if (filter == SearchFilterChip.LOCAL_FLAC) emptyList()
                else runCatching { spotifyProvider(query) }.getOrDefault(emptyList())
            }
            flacDef.await() + saavnDef.await() + ytmDef.await() + spDef.await()
        }

        val ranked = allCandidates.map { song ->
            val badge = badgeFor(song)
            val qualityBias = when (badge) {
                AudioQualityBadge.FLAC -> 0.12
                AudioQualityBadge.SAAVN_320 -> 0.06
                AudioQualityBadge.YTM -> 0.0
            }
            val score = similarityScore(query, song.title, song.artist) + qualityBias
            Triple(song, badge, score)
        }.sortedByDescending { it.third }

        // Deduplicate by ISRC or normalized (title + primaryArtist + duration +-4s)
        val merged = ArrayList<UnifiedSearchResult>()
        for ((song, badge, score) in ranked) {
            val nTitle = normalizeForMatch(song.title)
            val nArtist = primaryArtist(song.artist)
            val nVer = extractVersionTag(song.title)
            val matchIdx = merged.indexOfFirst { existing ->
                val eSong = existing.song
                val sameTitle = normalizeForMatch(eSong.title) == nTitle
                val sameArtist = primaryArtist(eSong.artist) == nArtist || nArtist.isBlank()
                val sameVersion = extractVersionTag(eSong.title) == nVer
                val closeDur = eSong.durationMs <= 0L || song.durationMs <= 0L || abs(eSong.durationMs - song.durationMs) <= 4_000L
                sameTitle && sameArtist && sameVersion && closeDur
            }
            if (matchIdx >= 0) {
                val prev = merged[matchIdx]
                merged[matchIdx] = prev.copy(alternateSources = prev.alternateSources + song)
            } else {
                merged.add(UnifiedSearchResult(song = song, badge = badge, score = score))
            }
        }
        merged
    }

    fun badgeFor(song: SongItemClean): AudioQualityBadge = when {
        song.codecInfo.contains("FLAC", ignoreCase = true) ||
            song.audioUrl.endsWith(".flac", ignoreCase = true) -> AudioQualityBadge.FLAC
        song.id.startsWith("saavn_") ||
            song.codecInfo.contains("320", ignoreCase = true) -> AudioQualityBadge.SAAVN_320
        else -> AudioQualityBadge.YTM
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = min(min(curr[j] + 1, prev[j + 1] + 1), prev[j] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
