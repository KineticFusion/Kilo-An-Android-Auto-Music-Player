package com.example.kilo.discovery

import com.example.kilo.SmartMoodEngine
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.companion.SongItemClean
import com.example.kilo.models.HomeShelf
import com.example.kilo.models.SavedPlaylist
import java.util.Calendar
import java.util.Locale

data class HomeFeedSections(
    val quickPicks8: List<SongItemClean> = emptyList(),
    val jumpBackIn: List<SongItemClean> = emptyList(),
    val daylistTitle: String = "Daylist",
    val daylistSongs: List<SongItemClean> = emptyList(),
    val dailyMixes: List<DiscoveryMix> = emptyList(),
    val discoverWeekly: List<SongItemClean> = emptyList(),
    val onRepeat: List<SongItemClean> = emptyList(),
    val repeatRewind: List<SongItemClean> = emptyList(),
    val moreLikeArtistTitle: String = "",
    val moreLikeArtistSongs: List<SongItemClean> = emptyList(),
    val freshAndNew: List<SongItemClean> = emptyList(),
    val moodMixes: List<Pair<String, List<SongItemClean>>> = emptyList(),
    val becauseYouPlayedTitle: String = "",
    val becauseYouPlayedSongs: List<SongItemClean> = emptyList(),
    val trendingForTaste: List<SongItemClean> = emptyList(),
    val generatedAtMs: Long = 0L
)

object HomeFeedBuilder {

    fun build(
        catalog: List<SongItemClean>,
        homeShelves: List<HomeShelf>,
        recentSongs: List<SongItemClean>,
        likedSongs: List<SongItemClean>,
        savedPlaylists: List<SavedPlaylist>,
        listeningEvents: List<ListeningEvent>,
        dailyMixes: List<DiscoveryMix>,
        rediscoverPicks: List<RediscoverPick>,
        lastPlayedSong: SongItemClean?,
        becauseYouPlayedSongs: List<SongItemClean>,
        topArtists: List<String>,
        ranker: SpotifyBanditRanker,
        store: TasteProfileStore,
        seedOffset: Int = 0,
        exploreRatio: Double = 0.2,
        nowMs: Long = System.currentTimeMillis()
    ): HomeFeedSections {
        val cleanCatalog = catalog
            .filter { it.videoId.isNotBlank() || it.isDownloaded }
            .distinctBy(::discoveryKey)

        // 1. Quick Picks (2x4 Compact Frosted Grid): Top 8 frequent/pinned items
        val topPlayedIds = store.getTopTracks(limit = 20).map { it.trackId }.toSet()
        val quickPool = (likedSongs.take(4) + recentSongs.take(6) +
            cleanCatalog.filter { discoveryKey(it) in topPlayedIds } + cleanCatalog)
            .distinctBy(::discoveryKey)
        val quickPicks8 = rotateList(quickPool, seedOffset).take(8)

        // 2. Jump Back In: Recently played playlists, albums & tracks
        val playlistLeads = savedPlaylists.mapNotNull { pl ->
            pl.songs.firstOrNull()?.copy(title = pl.name, artist = "${pl.songs.size} songs \u00B7 Playlist")
        }
        val jumpBackIn = (recentSongs.take(8) + playlistLeads.take(4))
            .distinctBy(::discoveryKey)
            .take(12)

        // 3. Daylist (Time-Aware Mix)
        val hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        val bucketTitle = when (hour) {
            in 5..11 -> "Morning Daylist"
            in 12..16 -> "Afternoon Daylist"
            in 17..20 -> "Evening Daylist"
            else -> "Late Night Daylist"
        }
        val seedIds = (recentSongs.take(5) + likedSongs.take(5)).map(::discoveryKey).toSet()
        val daylistSongs = ranker.rankCandidates(
            candidates = cleanCatalog,
            seedTrackIds = seedIds,
            exploreRatio = exploreRatio
        ).take(15)

        // 4. Daily Mixes 1-6 (exclude discover_weekly if prepended)
        val mixes1to6 = dailyMixes.filterNot { it.id == "discover_weekly" }.take(6)

        // 5. Discover Weekly (strictly unseen tracks)
        val dwFromMix = dailyMixes.firstOrNull { it.id == "discover_weekly" }?.songs.orEmpty()
        val seenKeys = (listeningEvents.map { it.trackId } + likedSongs.map(::discoveryKey) + recentSongs.map(::discoveryKey)).toSet()
        val discoverWeekly = if (dwFromMix.isNotEmpty()) {
            dwFromMix
        } else {
            ranker.rankCandidates(
                candidates = cleanCatalog.filterNot { discoveryKey(it) in seenKeys || it.id in seenKeys },
                seedTrackIds = seedIds,
                exploreRatio = (exploreRatio + 0.15).coerceAtMost(0.5)
            ).take(20)
        }

        // 6. On Repeat: Top completed tracks from past 30 days
        val cutoff30d = nowMs - 30L * 24L * 60L * 60L * 1000L
        val repeatCounts = listeningEvents
            .filter { it.atMs >= cutoff30d && (it.action == "complete" || it.action == "listen" || it.listenedMs >= 30_000L) }
            .groupBy { it.trackId }
            .mapValues { it.value.size }
        val onRepeatFromEvents = cleanCatalog
            .filter { (repeatCounts[it.id] ?: repeatCounts[it.videoId] ?: 0) >= 1 }
            .sortedByDescending { repeatCounts[it.id] ?: repeatCounts[it.videoId] ?: 0 }
            .take(12)
        val onRepeat = onRepeatFromEvents.ifEmpty {
            rediscoverPicks.firstOrNull { it.id.contains("repeat", true) }?.songs.orEmpty().take(12)
        }

        // 7. Repeat Rewind: High-affinity tracks (>= 3 plays) unplayed for > 30 days
        val recent30Ids = listeningEvents.filter { it.atMs >= cutoff30d }.map { it.trackId }.toSet()
        val highAffinityIds = store.getTopTracks(limit = 100).filter { it.playCount >= 3 }.map { it.trackId }.toSet()
        val rewindDirect = cleanCatalog.filter {
            val k = discoveryKey(it)
            (k in highAffinityIds || it.id in highAffinityIds) && k !in recent30Ids && it.id !in recent30Ids
        }.take(12)
        val repeatRewind = rewindDirect.ifEmpty {
            rediscoverPicks.firstOrNull { it.id.contains("rewind", true) }?.songs.orEmpty().take(12)
        }

        // 8. More Like [Top Artist]
        val artistList = topArtists.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
        val chosenArtist = if (artistList.isNotEmpty()) artistList[seedOffset % artistList.size] else ""
        val moreLikeArtistSongs = if (chosenArtist.isNotBlank()) {
            val artistSeedIds = cleanCatalog
                .filter { it.artist.contains(chosenArtist, ignoreCase = true) }
                .map(::discoveryKey)
                .toSet()
            ranker.rankCandidates(
                candidates = cleanCatalog.filterNot { it.artist.equals(chosenArtist, ignoreCase = true) },
                seedTrackIds = artistSeedIds.ifEmpty { seedIds },
                exploreRatio = exploreRatio
            ).take(12)
        } else emptyList()

        // 9. Fresh & New For You
        val freshFromShelves = homeShelves
            .filter { shelf -> listOf("new", "fresh", "release").any { shelf.title.contains(it, true) } }
            .flatMap { it.songs }
            .distinctBy(::discoveryKey)
        val freshAndNew = ranker.rankCandidates(
            candidates = (freshFromShelves + cleanCatalog).distinctBy(::discoveryKey),
            seedTrackIds = seedIds,
            exploreRatio = (exploreRatio + 0.1).coerceAtMost(0.45)
        ).take(12)

        // 10. Mood & Energy Mixes (SmartMoodEngine)
        val moodNames = SmartMoodEngine.allMoodNames()
        val pickedMood = if (moodNames.isNotEmpty()) moodNames[seedOffset % moodNames.size] else "Focus"
        val moodModifiers = SmartMoodEngine.queryModifiers(pickedMood)
        val moodPool = cleanCatalog.filter { song ->
            moodModifiers.any { mod ->
                song.title.contains(mod, ignoreCase = true) || song.album.contains(mod, ignoreCase = true)
            }
        }.ifEmpty { rotateList(cleanCatalog, seedOffset + 3) }
        val moodMixes = listOf(
            "$pickedMood Mix" to ranker.rankCandidates(moodPool, seedIds, exploreRatio = exploreRatio).take(12)
        ).filter { it.second.isNotEmpty() }

        // 11. Because You Played [Last Track]
        val becauseTitle = lastPlayedSong?.title?.takeIf { it.isNotBlank() }?.let { "Because You Played $it" }.orEmpty()
        val becauseSongs = if (becauseYouPlayedSongs.isNotEmpty()) {
            ranker.rankCandidates(becauseYouPlayedSongs, seedIds, exploreRatio = exploreRatio).take(12)
        } else emptyList()

        // 12. Trending For Your Taste
        val trendingRaw = homeShelves
            .filter { shelf -> listOf("trend", "chart", "popular", "viral", "top").any { shelf.title.contains(it, true) } }
            .flatMap { it.songs }
            .distinctBy(::discoveryKey)
            .ifEmpty { cleanCatalog }
        val trendingForTaste = ranker.rankCandidates(trendingRaw, seedIds, exploreRatio = exploreRatio).take(12)

        return HomeFeedSections(
            quickPicks8 = quickPicks8,
            jumpBackIn = jumpBackIn,
            daylistTitle = bucketTitle,
            daylistSongs = daylistSongs,
            dailyMixes = mixes1to6,
            discoverWeekly = discoverWeekly,
            onRepeat = onRepeat,
            repeatRewind = repeatRewind,
            moreLikeArtistTitle = if (chosenArtist.isNotBlank()) "More Like $chosenArtist" else "",
            moreLikeArtistSongs = moreLikeArtistSongs,
            freshAndNew = freshAndNew,
            moodMixes = moodMixes,
            becauseYouPlayedTitle = becauseTitle,
            becauseYouPlayedSongs = becauseSongs,
            trendingForTaste = trendingForTaste,
            generatedAtMs = nowMs
        )
    }

    private fun <T> rotateList(items: List<T>, offset: Int): List<T> {
        if (items.size <= 1 || offset <= 0) return items
        val shift = offset % items.size
        return items.drop(shift) + items.take(shift)
    }
}
