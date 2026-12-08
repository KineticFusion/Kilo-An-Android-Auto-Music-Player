package com.example.kilo.spotify.models

import com.example.kilo.companion.SongItemClean
import kotlinx.serialization.Serializable

@Serializable
data class PlaylistItemRef(
    val uri: String,
    val uid: String,
)

@Serializable
data class SpotifyPaging<T>(
    val items: List<T> = emptyList(),
    val total: Int = 0,
    val limit: Int = 0,
    val offset: Int = 0,
    val next: String? = null,
    val previous: String? = null,
)

@Serializable
sealed class SpotifyLibraryItem {
    @Serializable
    data class Playlist(
        val id: String,
        val name: String,
        val images: List<SpotifyImage> = emptyList(),
        val uri: String,
        val ownerId: String = "",
        val ownerName: String = "",
        val isPublic: Boolean = false,
        val isCollaborative: Boolean = false,
        val description: String = "",
        val trackCount: Int = 0,
    ) : SpotifyLibraryItem()

    @Serializable
    data class Folder(
        val id: String,
        val name: String,
        val uri: String,
        val childrenCount: Int = 0,
    ) : SpotifyLibraryItem()

    @Serializable
    data class Artist(
        val id: String,
        val name: String,
        val images: List<SpotifyImage> = emptyList(),
        val uri: String,
    ) : SpotifyLibraryItem()

    @Serializable
    data class Album(
        val id: String,
        val name: String,
        val images: List<SpotifyImage> = emptyList(),
        val uri: String,
    ) : SpotifyLibraryItem()
}

@Serializable
data class SpotifySavedTrack(
    val addedAt: String = "",
    val track: SpotifyTrack,
)

@Serializable
data class SpotifyPlaylistTrack(
    val track: SpotifyTrack,
    val addedAt: String = "",
    val addedBy: String = "",
    val uid: String = "",
)

@Serializable
data class SpotifyUser(
    val id: String,
    val displayName: String? = null,
    val email: String? = null,
    val images: List<SpotifyImage> = emptyList(),
)

@Serializable
data class SpotifyTrack(
    val id: String,
    val uri: String,
    val name: String,
    val artists: List<SpotifyArtist> = emptyList(),
    val album: SpotifyAlbum? = null,
    val durationMs: Long = 0,
    val explicit: Boolean = false,
    val popularity: Int = 0,
    val previewUrl: String? = null,
    val externalIds: Map<String, String> = emptyMap(),
    val externalUrls: Map<String, String> = emptyMap(),
    val images: List<SpotifyImage> = emptyList(),
    val isPlayable: Boolean = true,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
)

@Serializable
data class SpotifyArtist(
    val id: String,
    val uri: String = "",
    val name: String,
    val images: List<SpotifyImage> = emptyList(),
    val externalUrls: Map<String, String> = emptyMap(),
    val followers: Long = 0,
    val genres: List<String> = emptyList(),
    val popularity: Int = 0,
    val monthlyListeners: Int = 0,
    val isVerified: Boolean = false,
)

@Serializable
data class SpotifyAlbum(
    val id: String,
    val uri: String = "",
    val name: String,
    val artists: List<SpotifyArtist> = emptyList(),
    val images: List<SpotifyImage> = emptyList(),
    val externalUrls: Map<String, String> = emptyMap(),
    val releaseDate: String = "",
    val releaseDatePrecision: String = "day",
    val totalTracks: Int = 0,
    val albumType: String = "album",
    val tracks: List<SpotifyTrack> = emptyList(),
)

@Serializable
data class SpotifyPlaylist(
    val id: String,
    val uri: String = "",
    val name: String,
    val description: String = "",
    val images: List<SpotifyImage> = emptyList(),
    val externalUrls: Map<String, String> = emptyMap(),
    val trackCount: Int = 0,
    val owner: SpotifyUser? = null,
    val isPublic: Boolean = false,
    val isCollaborative: Boolean = false,
    val isFolder: Boolean = false,
    val ownerId: String = "",
    val ownerName: String = "",
)

@Serializable
data class SpotifyImage(
    val url: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
data class SpotifyCategory(
    val id: String,
    val name: String,
    val icons: List<SpotifyImage> = emptyList(),
    val href: String = "",
) {
    val bestUrl: String
        get() = icons.firstOrNull()?.url ?: ""
}

@Serializable
data class SpotifyRecentlyPlayed(
    val items: List<SpotifyPlayHistoryItem> = emptyList(),
    val cursors: Map<String, String> = emptyMap(),
    val limit: Int = 0,
)

@Serializable
data class SpotifyPlayHistoryItem(
    val track: SpotifyTrack,
    val playedAt: String = "",
    val context: SpotifyPlaybackContext? = null,
)

@Serializable
data class SpotifyPlaybackContext(
    val type: String = "",
    val uri: String = "",
    val href: String = "",
    val externalUrls: Map<String, String> = emptyMap(),
)

@Serializable
data class SpotifyRecommendations(
    val tracks: List<SpotifyTrack> = emptyList(),
    val seeds: List<SpotifyRecommendationSeed> = emptyList(),
)

@Serializable
data class SpotifyRecommendationSeed(
    val afterFilteringSize: Int = 0,
    val afterRelinkingSize: Int = 0,
    val href: String = "",
    val id: String = "",
    val initialPoolSize: Int = 0,
    val type: String = "",
    val genre: String? = null,
)

@Serializable
data class SpotifySearchResult(
    val tracks: List<SpotifyTrack> = emptyList(),
    val artists: List<SpotifyArtist> = emptyList(),
    val albums: List<SpotifyAlbum> = emptyList(),
    val playlists: List<SpotifyPlaylist> = emptyList(),
)

@Serializable
data class SpotifyHomeFeed(
    val sections: List<SpotifyHomeFeed.Section> = emptyList(),
) {
    @Serializable
    data class Section(
        val type: String = "",
        val title: String = "",
        val items: List<Item> = emptyList(),
    )

    @Serializable
    sealed class Item {
        @Serializable
        data class Track(val track: SpotifyTrack) : Item()
        @Serializable
        data class Album(val album: SpotifyAlbum) : Item()
        @Serializable
        data class Artist(val artist: SpotifyArtist) : Item()
        @Serializable
        data class Playlist(val playlist: SpotifyPlaylist) : Item()
    }
}

// UI Summary types for backward compatibility
@Serializable
data class SpotifyPlaylistSummary(
    val id: String,
    val name: String,
    val coverUrl: String,
    val trackCount: Int,
    val owner: String = "Unknown"
)

@Serializable
data class SpotifyAlbumSummary(
    val id: String,
    val name: String,
    val coverUrl: String,
    val artist: String,
    val totalTracks: Int,
    val releaseDate: String
)

@Serializable
data class SpotifyCategorySummary(
    val id: String,
    val name: String,
    val coverUrl: String
)

@Serializable
data class SpotifySavedAlbum(
    val addedAt: String = "",
    val album: SpotifyAlbum,
    val artists: List<SpotifyArtist> = emptyList()
)

@Serializable
data class SpotifyFollowedArtist(
    val artist: SpotifyArtist
)

/**
 * Extension to convert Spotify library items to Kilo's SongItemClean for unified UI
 */
fun SpotifySavedTrack.toSongItemClean(): SongItemClean {
    val t = track
    val bestImage = t.album?.images?.maxByOrNull { it.width * it.height }?.url
        ?: t.images.maxByOrNull { it.width * it.height }?.url
        ?: ""
    return SongItemClean(
        id = "spotify_saved_${t.id}",
        title = t.name,
        artist = t.artists.map { it.name }.joinToString(", "),
        album = t.album?.name ?: "",
        coverUrl = bestImage,
        durationMs = t.durationMs,
        videoId = "",
        source = "spotify",
        uri = t.uri,
        isDownloaded = false,
        isExplicit = t.explicit,
        spotifyUri = t.uri,
        spotifyId = t.id
    )
}

fun SpotifySavedAlbum.toSongItemClean(): SongItemClean {
    val bestImage = album.images.maxByOrNull { it.width * it.height }?.url ?: ""
    return SongItemClean(
        id = "spotify_album_${album.id}",
        title = album.name,
        artist = artists.map { it.name }.joinToString(", "),
        album = album.name,
        coverUrl = bestImage,
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = album.uri,
        isDownloaded = false,
        isAlbum = true
    )
}

fun SpotifyFollowedArtist.toSongItemClean(): SongItemClean {
    val bestImage = artist.images.maxByOrNull { it.width * it.height }?.url ?: ""
    return SongItemClean(
        id = "spotify_artist_${artist.id}",
        title = artist.name,
        artist = "Artist",
        album = "",
        coverUrl = bestImage,
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = artist.uri,
        isDownloaded = false,
        isArtist = true
    )
}

fun SpotifyPlaylistSummary.toSongItemClean(): SongItemClean {
    return SongItemClean(
        id = "spotify_playlist_${id}",
        title = name,
        artist = "${trackCount} songs",
        album = owner,
        coverUrl = coverUrl,
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = id,
        isDownloaded = false,
        isPlaylist = true
    )
}

fun SpotifyAlbumSummary.toSongItemClean(): SongItemClean {
    return SongItemClean(
        id = "spotify_album_${id}",
        title = name,
        artist = artist,
        album = name,
        coverUrl = coverUrl,
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = id,
        isDownloaded = false,
        isAlbum = true
    )
}

fun SpotifyTrack.toSongItemClean(): SongItemClean {
    val bestImage = album?.images?.maxByOrNull { it.width * it.height }?.url
        ?: images.maxByOrNull { it.width * it.height }?.url
        ?: ""
    return SongItemClean(
        id = "spotify_track_${id}",
        title = name,
        artist = artists.map { it.name }.joinToString(", "),
        album = album?.name ?: "",
        coverUrl = bestImage,
        durationMs = durationMs,
        videoId = "",
        source = "spotify",
        uri = uri,
        isDownloaded = false,
        isExplicit = explicit,
        spotifyUri = uri,
        spotifyId = id
    )
}