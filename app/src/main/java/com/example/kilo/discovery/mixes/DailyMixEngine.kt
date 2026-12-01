package com.example.kilo.discovery.mixes

import com.example.kilo.YtRepo
import com.example.kilo.companion.SongItemClean
import com.example.kilo.companion.CompanionContext
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.companion.CompanionProfile
import com.example.kilo.discovery.DiscoveryMix
import com.example.kilo.discovery.SpotifyBanditRanker
import com.example.kilo.discovery.TasteProfileStore

class DailyMixEngine(
    private val builder: TimeAwareMixBuilder = TimeAwareMixBuilder(),
    private val store: TasteProfileStore,
    private val ranker: SpotifyBanditRanker = SpotifyBanditRanker(store)
) {
    suspend fun generate(
        catalog: List<SongItemClean>, 
        events: List<ListeningEvent>, 
        context: CompanionContext, 
        profile: CompanionProfile = CompanionProfile()
    ): List<DiscoveryMix> {
        val mixes = builder.profiles.map { mixProfile -> 
            val baseTracks = builder.build(mixProfile, catalog, events, context, profile, limit = 15).songs
            
            // Bring in RDAMVM tracks for discovery (25%)
            val topSeed = baseTracks.firstOrNull()?.videoId
            val rdamvmTracks = topSeed?.let { vid ->
                runCatching { YtRepo.fetchRadioContinuation(vid) }.getOrNull()
            }.orEmpty()
            
            val combined = (baseTracks + rdamvmTracks).distinctBy { it.videoId }
            val ranked = ranker.rankCandidates(combined, setOfNotNull(topSeed))
            
            DiscoveryMix(
                id = mixProfile.id,
                title = mixProfile.title,
                subtitle = mixProfile.subtitle,
                songs = ranked.take(20),
                generatedAtMs = context.nowMs
            )
        }
        return mixes
    }
}
