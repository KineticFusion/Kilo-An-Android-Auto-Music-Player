package com.example.kilo.companion
import com.example.kilo.companion.SongItemClean as ModelsSongItemClean
import com.example.kilo.companion.SongItemClean as CompanionSongItemClean
import com.example.kilo.companion.ListeningEvent

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.kilo.LocalPlayedSongHistory as MainPlayedSongHistory

/**
 * Adapter that implements the core-companion PlayedSongHistory interface
 * using the MainActivity's internal PlayedSongHistory implementation.
 */
class PlayedSongHistoryImpl : PlayedSongHistory {
    override fun init(context: Context) {
        MainPlayedSongHistory.init(context)
    }

    override fun ids(): Set<String> = MainPlayedSongHistory.ids()

    override fun recentIds(days: Int, now: Long): Set<String> = MainPlayedSongHistory.recentIds(days, now)

    override fun record(songId: String) = MainPlayedSongHistory.record(songId)

    override fun record(song: CompanionSongItemClean) = MainPlayedSongHistory.record(toModelsSongItemClean(song))

    override fun markShown(songs: List<CompanionSongItemClean>, surface: String, nowMs: Long) =
        MainPlayedSongHistory.markShown(songs.map { toModelsSongItemClean(it) }, surface, nowMs)

    override fun recentExposureIds(surface: String, days: Int): Map<String, Long> {
        val ids = MainPlayedSongHistory.recentExposureIds(surface, days)
        val now = System.currentTimeMillis()
        return ids.associateWith { now.toLong() }
    }

    override fun discoveredIds(): Set<String> = MainPlayedSongHistory.discoveredIds()

    override fun isHomeCatalogComplete(): Boolean = MainPlayedSongHistory.isHomeCatalogComplete()

    override fun markHomeCatalogComplete() = MainPlayedSongHistory.markHomeCatalogComplete()

    override fun discoveredButUnplayed(): List<CompanionSongItemClean> =
        MainPlayedSongHistory.discoveredButUnplayed().map { toCompanionSongItemClean(it) }

    override fun markDiscovered(songs: List<CompanionSongItemClean>, source: String) =
        MainPlayedSongHistory.markDiscovered(songs.map { toModelsSongItemClean(it) }, source)

    override fun getTrackMetadataMap(trackIds: Set<String>): Map<String, CompanionSongItemClean> =
        MainPlayedSongHistory.getTrackMetadataMap(trackIds).mapValues { (_, v) -> toCompanionSongItemClean(v) }

    override fun getPersonalizedRecommendations(
        limit: Int,
        excludeIds: Set<String>,
        moodProfile: Map<String, Float>,
        genrePreferences: Set<String>,
        artistPreferences: Set<String>,
        discoveryMode: String
    ): List<CompanionSongItemClean> =
        MainPlayedSongHistory.getPersonalizedRecommendations(limit, excludeIds, moodProfile, genrePreferences, artistPreferences, discoveryMode)
            .map { toCompanionSongItemClean(it) }

    override fun listeningEvents(limit: Int): List<ListeningEvent> = MainPlayedSongHistory.listeningEvents(limit)

    private fun toModelsSongItemClean(song: CompanionSongItemClean): ModelsSongItemClean {
        return ModelsSongItemClean(
            id = song.id,
            videoId = song.videoId,
            playlistId = song.playlistId,
            albumBrowseId = song.albumBrowseId,
            title = song.title,
            artist = song.artist,
            album = song.album,
            coverUrl = song.coverUrl,
            audioUrl = song.audioUrl,
            themeColor = song.themeColor,
            durationMs = song.durationMs,
            codecInfo = song.codecInfo,
            isDownloaded = song.isDownloaded,
            isExplicit = song.isExplicit,
            spotifyTrackId = song.spotifyTrackId,
            languageCode = song.languageCode,
            source = song.source,
            uri = song.uri,
            spotifyUri = song.spotifyUri,
            spotifyId = song.spotifyId,
            isAlbum = song.isAlbum,
            isArtist = song.isArtist,
            isPlaylist = song.isPlaylist
        )
    }

    private fun toCompanionSongItemClean(song: ModelsSongItemClean): CompanionSongItemClean {
        return CompanionSongItemClean(
            id = song.id,
            videoId = song.videoId,
            playlistId = song.playlistId,
            albumBrowseId = song.albumBrowseId,
            title = song.title,
            artist = song.artist,
            album = song.album,
            coverUrl = song.coverUrl,
            audioUrl = song.audioUrl,
            themeColor = song.themeColor,
            durationMs = song.durationMs,
            codecInfo = song.codecInfo,
            isDownloaded = song.isDownloaded,
            isExplicit = song.isExplicit,
            spotifyTrackId = song.spotifyTrackId,
            languageCode = song.languageCode,
            source = song.source,
            uri = song.uri,
            spotifyUri = song.spotifyUri,
            spotifyId = song.spotifyId,
            isAlbum = song.isAlbum,
            isArtist = song.isArtist,
            isPlaylist = song.isPlaylist
        )
    }
}