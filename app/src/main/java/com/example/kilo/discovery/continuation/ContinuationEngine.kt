package com.example.kilo.discovery.continuation

import com.example.kilo.YtRepo
import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.discoveryKey
import com.example.kilo.discovery.radio.RadioQueueBuilder
import com.example.kilo.discovery.smartshuffle.PlaylistAnalyzer
import com.example.kilo.discovery.SpotifyBanditRanker
import com.example.kilo.discovery.TasteProfileStore

class ContinuationEngine(
    private val analyzer: PlaylistAnalyzer = PlaylistAnalyzer(),
    private val builder: RadioQueueBuilder = RadioQueueBuilder(),
    private val store: TasteProfileStore,
    private val ranker: SpotifyBanditRanker = SpotifyBanditRanker(store)
) {
    fun generate(
        playlist: List<SongItemClean>,
        catalog: List<SongItemClean>,
        playedRecently: Set<String>,
        excluded: Set<String> = emptySet(),
        count: Int = 10
    ): List<SongItemClean> {
        if (playlist.isEmpty()) return emptyList()
        val seedTrack = playlist.lastOrNull { it.videoId.isNotBlank() } ?: playlist.lastOrNull()
        val blocked = playlist.mapTo(mutableSetOf(), ::discoveryKey).apply { addAll(playedRecently); addAll(excluded) }

        // Fetch v3.5.0 RDAMVM song-graph continuation from YouTube Music
        val ytContinuation = seedTrack?.videoId?.takeIf { it.isNotBlank() }?.let { vid ->
            runCatching { YtRepo.fetchRadioContinuation(vid) }.getOrNull()
        }.orEmpty().filterNot { discoveryKey(it) in blocked || it.id in blocked || it.videoId in blocked }

        val dna = analyzer.analyze(playlist, "continuation")
        val fallbackCatalog = (ytContinuation + catalog).distinctBy { discoveryKey(it) }
        
        // Re-rank the fallback catalog (and ytContinuation) via the bandit ranker 
        // to introduce context bounds and skip-penalties on autoplay
        val filtered = fallbackCatalog.filterNot { it.id in blocked || it.videoId in blocked }
        val seedTrackIds = playlist.map { discoveryKey(it) }.toSet()
        val ranked = ranker.rankCandidates(filtered, seedTrackIds, exploreRatio = 0.2)
        
        return ranked.take(count)
    }
}
