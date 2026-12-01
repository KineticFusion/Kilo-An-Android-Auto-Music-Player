package com.example.kilo.discovery.rediscover

import com.example.kilo.companion.SongItemClean
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.discovery.RediscoverPick
import com.example.kilo.discovery.TasteProfileStore

class RediscoverEngine(
    private val store: TasteProfileStore
) {
    fun getOnRepeat(catalog: List<SongItemClean>): List<SongItemClean> {
        val currentMs = System.currentTimeMillis()
        val thirtyDaysAgo = currentMs - 30 * 24 * 60 * 60 * 1000L
        val topRecent = store.getTopTracks(limit = 30, sinceMs = thirtyDaysAgo)
        
        val catalogMap = catalog.associateBy { it.videoId }
        return topRecent.mapNotNull { catalogMap[it.trackId] }
    }
    
    fun getRepeatRewind(catalog: List<SongItemClean>): List<SongItemClean> {
        val currentMs = System.currentTimeMillis()
        val thirtyDaysAgo = currentMs - 30 * 24 * 60 * 60 * 1000L
        
        // High affinity tracks NOT played in last 30 days
        val topHistorical = store.getTopTracks(limit = 500)
            .filter { it.lastPlayedAtMs > 0 && it.lastPlayedAtMs < thirtyDaysAgo }
            .filter { it.playCount >= 3 }
            .take(30)
            
        val catalogMap = catalog.associateBy { it.videoId }
        return topHistorical.mapNotNull { catalogMap[it.trackId] }
    }

    fun build(catalog: List<SongItemClean>, events: List<ListeningEvent>, recentIds: Set<String>, nowMs: Long = System.currentTimeMillis()): List<RediscoverPick> {
        val onRepeat = getOnRepeat(catalog)
        val rewind = getRepeatRewind(catalog)
        
        return listOfNotNull(
            onRepeat.takeIf { it.isNotEmpty() }?.let { RediscoverPick("on_repeat", "On Repeat", "Songs you love right now", it) },
            rewind.takeIf { it.isNotEmpty() }?.let { RediscoverPick("repeat_rewind", "Repeat Rewind", "Past favorites you haven't heard lately", it) }
        )
    }
}
