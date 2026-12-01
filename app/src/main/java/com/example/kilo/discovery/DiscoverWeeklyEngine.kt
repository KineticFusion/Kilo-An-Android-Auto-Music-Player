package com.example.kilo.discovery

import com.example.kilo.YtRepo
import com.example.kilo.companion.SongItemClean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

class DiscoverWeeklyEngine(
    private val store: TasteProfileStore,
    private val ranker: SpotifyBanditRanker = SpotifyBanditRanker(store)
) {
    suspend fun generate(
        catalog: List<SongItemClean>,
        playedHistory: Set<String>
    ): List<SongItemClean> = withContext(Dispatchers.IO) {
        val currentMs = System.currentTimeMillis()
        val fourteenDaysAgo = currentMs - 14 * 24 * 60 * 60 * 1000L
        
        // 1. Get top 10 most completed tracks from last 14 days
        val seedTracks = store.getTopTracks(limit = 10, sinceMs = fourteenDaysAgo)
        
        // 2. Fetch RDAMVM recommendations for each seed track concurrently
        val candidatePool = seedTracks.map { trackData ->
            async {
                runCatching { YtRepo.fetchRadioContinuation(trackData.trackId) }
                    .getOrNull() ?: emptyList()
            }
        }.awaitAll().flatten()
        
        // 3. Filter out tracks already in history or catalog
        val catalogIds = catalog.map { discoveryKey(it) }.toSet()
        val blockedIds = playedHistory + catalogIds
        val novelCandidates = candidatePool
            .filterNot { discoveryKey(it) in blockedIds }
            .distinctBy { discoveryKey(it) }
            
        // 4. Rank candidates using bandit ranker (explore ratio 1.0 for discovery)
        val seedTrackIds = seedTracks.map { it.trackId }.toSet()
        val ranked = ranker.rankCandidates(
            candidates = novelCandidates,
            seedTrackIds = seedTrackIds,
            exploreRatio = 1.0
        )
        
        return@withContext ranked.take(30)
    }
}