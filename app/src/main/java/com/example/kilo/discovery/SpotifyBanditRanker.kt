package com.example.kilo.discovery

import com.example.kilo.companion.SongItemClean
import kotlin.math.ln
import kotlin.math.sqrt

class SpotifyBanditRanker(private val store: TasteProfileStore) {

    fun rankCandidates(
        candidates: List<SongItemClean>,
        seedTrackIds: Set<String>,
        coOccurrenceGraph: Map<String, Set<String>> = emptyMap(),
        exploreRatio: Double = 0.2
    ): List<SongItemClean> {
        val currentMs = System.currentTimeMillis()
        val totalPlays = store.getTopTracks(limit = 1000).sumOf { it.playCount }

        val scored = candidates.map { track ->
            val id = discoveryKey(track)

            // 1. Taste Affinity
            val trackAffinity = store.getTrackAffinity(id)
            val artistAffinity = store.getArtistAffinity(track.artist)
            val tasteAffinity = (trackAffinity + artistAffinity).coerceIn(0.0, 10.0) / 10.0

            // 2. Session Co-Occurrence
            val isCoOccurrent = seedTrackIds.any { seedId ->
                coOccurrenceGraph[seedId]?.contains(id) == true
            }
            val coOccurrenceScore = if (isCoOccurrent) 1.0 else 0.0

            // 3. Time Context
            val timeContextScore = store.getTimeContextScore(id, currentMs)

            // 4. Skip & Recency Penalty
            val skipDecay = store.applySkipDecay(id, currentMs)
            val lastPlayedAt = store.getLastPlayedAt(id)
            val recencyPenalty = if (currentMs - lastPlayedAt < 4 * 60 * 60 * 1000L) 0.8 else 0.0
            val skipAndRecencyPenalty = (skipDecay + recencyPenalty).coerceAtMost(1.0)

            // 5. UCB Explore Bonus (for 20% of slots)
            val playCount = store.getTopTracks(1000).find { it.trackId == id }?.playCount ?: 0
            val ucbExploreBonus = if (totalPlays > 0) {
                0.1 * sqrt(ln(totalPlays.toDouble()) / (playCount + 1))
            } else {
                0.1
            }

            val score = 0.40 * tasteAffinity +
                        0.25 * coOccurrenceScore +
                        0.15 * timeContextScore -
                        0.20 * skipAndRecencyPenalty +
                        ucbExploreBonus

            track to score
        }

        // Sort by score
        val sorted = scored.sortedByDescending { it.second }.map { it.first }

        // Apply artist diversity: Never place two tracks by the same artist within 3 positions
        val diverseList = mutableListOf<SongItemClean>()
        val recentArtists = mutableListOf<String>()

        val pool = sorted.toMutableList()
        while (pool.isNotEmpty()) {
            val idx = pool.indexOfFirst { track ->
                val artist = track.artist
                recentArtists.takeLast(3).none { it == artist }
            }

            if (idx != -1) {
                val track = pool.removeAt(idx)
                diverseList.add(track)
                recentArtists.add(track.artist)
            } else {
                // No diverse option left, just take the top
                val track = pool.removeAt(0)
                diverseList.add(track)
                recentArtists.add(track.artist)
            }
        }

        return diverseList
    }
}