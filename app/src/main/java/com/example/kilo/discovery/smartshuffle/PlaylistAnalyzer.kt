package com.example.kilo.discovery.smartshuffle

import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.PlaylistDNA
import com.example.kilo.discovery.discoveryEnergy
import com.example.kilo.discovery.discoveryKey
import com.example.kilo.discovery.normalizeDiscoveryText

class PlaylistAnalyzer {
    fun analyze(songs: List<SongItemClean>, playlistId: String = "active"): PlaylistDNA {
        val valid = songs.distinctBy { discoveryKey(it) }
        val artistCounts = valid.flatMap { s: SongItemClean -> s.artist.split(',', '&', '/').map { name: String -> name.trim() } }
            .filter(String::isNotBlank).groupingBy { it: String -> it.lowercase() }.eachCount()
        val totalArtists = artistCounts.values.sum().coerceAtLeast(1)
        val artists = artistCounts.mapValues { (_: String, count: Int) -> count.toFloat() / totalArtists }
        val tokens = valid.flatMap { s: SongItemClean -> normalizeDiscoveryText("${s.title} ${s.album}") }.toSet()
        val genreHints = mapOf(
            "electronic" to setOf("synthwave", "electronic", "edm", "dance", "techno", "house"),
            "hip-hop" to setOf("hip-hop", "rap", "trap", "phonk"),
            "rock" to setOf("rock", "metal", "punk", "alternative"),
            "pop" to setOf("pop", "dance", "chart"),
            "ambient" to setOf("ambient", "lofi", "piano", "acoustic", "focus")
        )
        val text = valid.joinToString(" ") { s: SongItemClean -> "${s.title} ${s.album} ${s.artist}" }.lowercase()
        val genres = genreHints.mapNotNull { (genre: String, hints: Set<String>) ->
            val hits = hints.count { hint: String -> text.contains(hint) }
            genre.takeIf { hits > 0 }?.let { it to hits.toFloat() }
        }.toMap()
        val totalGenreHits = genres.values.sum().coerceAtLeast(1f)
        return PlaylistDNA(
            playlistId = playlistId,
            artistWeights = artists,
            genreWeights = genres.mapValues { (_, value: Float) -> value / totalGenreHits },
            titleTokens = tokens,
            energy = valid.map { discoveryEnergy(it) }.average().toFloat().takeIf { it.isFinite() } ?: 0.5f,
            discoveryAffinity = (0.25f + (1f - artists.values.maxOrNull().orZero()) * 0.75f).coerceIn(0f, 1f),
            sourceTrackCount = valid.size
        )
    }

    private fun Float?.orZero(): Float = this ?: 0f
}
