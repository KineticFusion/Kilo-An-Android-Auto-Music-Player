package com.example.kilo.androidauto

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.kilo.LocalPlayedSongHistory
import com.example.kilo.companion.SongItemClean
import com.example.kilo.spotify.Spotify
import com.example.kilo.spotify.SpotifyResult
import com.example.kilo.spotify.SpotifyAlbum
import com.example.kilo.spotify.SpotifyArtist
import com.example.kilo.spotify.SpotifyPlaylist
import com.example.kilo.spotify.SpotifyTrack
import com.example.kilo.spotify.net.HomeFeed
import com.example.kilo.spotify.net.Shelf
import com.example.kilo.spotify.models.SpotifyPlaylist as SpotifyPlaylistModel
import com.example.kilo.spotify.models.SpotifyAlbum as SpotifyAlbumModel
import com.example.kilo.spotify.models.SpotifyArtist as SpotifyArtistModel
import com.example.kilo.spotify.models.SpotifyImage as SpotifyImageModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Implementation of Android Auto Tile Dashboard providers.
 * Connects the core-androidauto interfaces to the app's data sources.
 */
object AndroidAutoProvidersImpl {
    private const val TAG = "AndroidAutoProviders"

    private var context: Context? = null
    private var spotify: Spotify? = null

    fun init(ctx: Context) {
        val appContext = ctx.applicationContext
        context = appContext
        spotify = Spotify(appContext)
    }

    private fun getContext(): Context = context ?: throw IllegalStateException("AndroidAutoProvidersImpl not initialized")
    private fun getSpotify(): Spotify = spotify ?: throw IllegalStateException("Spotify not initialized")

    // ─────────────────────────────────────────────────────────────────────
    // Playlist Provider - Local library data
    // ─────────────────────────────────────────────────────────────────────
    class PlaylistProviderImpl : AndroidAutoTileProvider.PlaylistProvider {
        override suspend fun getContinueListening(): List<MediaItem> = withContext(Dispatchers.IO) {
            // Get recently played songs from local history
            val recentIds = LocalPlayedSongHistory.recentIds(7)
            val metadataMap = LocalPlayedSongHistory.getTrackMetadataMap(recentIds)
            metadataMap.values.take(20).map { song ->
                song.toMediaItem("continue_${song.id}")
            }
        }

        override suspend fun getLikedSongs(): List<MediaItem> = withContext(Dispatchers.IO) {
            // Get liked songs from Spotify
            val result = getSpotify().getLikedTracks(limit = 50)
            val likedSongs = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> emptyList()
                else -> emptyList()
            }
            likedSongs.map { track ->
                track.toMediaItem("liked_${track.id}")
            }
        }

        override suspend fun getPlaylists(): List<MediaItem> = withContext(Dispatchers.IO) {
            val result = getSpotify().getUserPlaylists(limit = 50)
            val playlists = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> emptyList()
                else -> emptyList()
            }
            playlists.map { playlist ->
                playlist.toMediaItem("playlist_${playlist.id}")
            }
        }

        override suspend fun getDownloads(): List<MediaItem> = withContext(Dispatchers.IO) {
            // TODO: Implement with new streaming module (StreamResolver)
            // val downloadedSongs = YtRepo.fetchHomeCatalog(maxPages = 2).shelves.flatMap { it.songs }
            //     .filter { it.isDownloaded }
            // downloadedSongs.take(50).map { song ->
            //     song.toMediaItem("download_${song.id}")
            // }
            emptyList()
        }

        override suspend fun getRecentActivity(): List<MediaItem> = withContext(Dispatchers.IO) {
            // Same as continue listening for now
            getContinueListening()
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Radio Provider - Generated stations
    // ─────────────────────────────────────────────────────────────────────
    class RadioProviderImpl : AndroidAutoTileProvider.RadioProvider {
        override suspend fun getArtistRadio(): List<MediaItem> = withContext(Dispatchers.IO) {
            // Get top artists from Spotify
            val result = getSpotify().getFollowedArtists(limit = 20)
            val topArtists = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> emptyList()
                else -> emptyList()
            }
            topArtists.map { artist: com.example.kilo.spotify.models.SpotifyArtist ->
                artist.toMediaItem("radio_artist_${artist.id}")
            }
        }

        override suspend fun getMoodRadio(): List<MediaItem> = withContext(Dispatchers.IO) {
            val moods = listOf(
                "Chill" to "mood_chill",
                "Workout" to "mood_workout",
                "Focus" to "mood_focus",
                "Party" to "mood_party",
                "Sleep" to "mood_sleep",
                "Commute" to "mood_commute"
            )
            moods.map { (name, id) ->
                MediaItem.Builder()
                    .setMediaId(id)
                    .setMediaMetadata(MediaMetadata.Builder()
                        .setTitle(name)
                        .setSubtitle("Mood Radio")
                        .setIsBrowsable(true)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        .setFolderType(2)
                        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))
                        .build())
                    .build()
            }
        }

        override suspend fun getDiscoveryRadio(): List<MediaItem> = withContext(Dispatchers.IO) {
            listOf(
                "Discover Weekly" to "radio_discover_weekly",
                "Release Radar" to "radio_release_radar",
                "Daily Mix 1" to "radio_daily_mix_1",
                "Daily Mix 2" to "radio_daily_mix_2"
            ).map { (name, id) ->
                MediaItem.Builder()
                    .setMediaId(id)
                    .setMediaMetadata(MediaMetadata.Builder()
                        .setTitle(name)
                        .setSubtitle("Discovery Radio")
                        .setIsBrowsable(true)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        .setFolderType(2)
                        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))
                        .build())
                    .build()
            }
        }

        override suspend fun getHiddenGemsRadio(): List<MediaItem> = withContext(Dispatchers.IO) {
            listOf(
                "Hidden Gems" to "radio_hidden_gems",
                "Deep Cuts" to "radio_deep_cuts",
                "Underground" to "radio_underground"
            ).map { (name, id) ->
                MediaItem.Builder()
                    .setMediaId(id)
                    .setMediaMetadata(MediaMetadata.Builder()
                        .setTitle(name)
                        .setSubtitle("Hidden Gems Radio")
                        .setIsBrowsable(true)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        .setFolderType(2)
                        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))
                        .build())
                    .build()
            }
        }

        override suspend fun getCommuteRadio(): List<MediaItem> = withContext(Dispatchers.IO) {
            listOf(
                "Morning Commute" to "radio_morning_commute",
                "Evening Commute" to "radio_evening_commute",
                "Road Trip" to "radio_road_trip"
            ).map { (name, id) ->
                MediaItem.Builder()
                    .setMediaId(id)
                    .setMediaMetadata(MediaMetadata.Builder()
                        .setTitle(name)
                        .setSubtitle("Commute Radio")
                        .setIsBrowsable(true)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        .setFolderType(2)
                        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))
                        .build())
                    .build()
            }
        }

        override suspend fun getRoadTripRadio(): List<MediaItem> = withContext(Dispatchers.IO) {
            listOf(
                "Road Trip Classics" to "radio_road_trip_classics",
                "Road Trip Vibes" to "radio_road_trip_vibes",
                "Sing Along" to "radio_sing_along"
            ).map { (name, id) ->
                MediaItem.Builder()
                    .setMediaId(id)
                    .setMediaMetadata(MediaMetadata.Builder()
                        .setTitle(name)
                        .setSubtitle("Road Trip Radio")
                        .setIsBrowsable(true)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        .setFolderType(2)
                        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))
                        .build())
                    .build()
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Search Provider - Spotify search
    // ─────────────────────────────────────────────────────────────────────
    class SearchProviderImpl : AndroidAutoTileProvider.SearchProvider {
        override suspend fun searchArtists(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val result = getSpotify().search(query, types = listOf("artist"), limit = 20)
            val searchResult = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> null
                else -> null
            }
            (searchResult?.artists ?: emptyList()).map { artist: com.example.kilo.spotify.models.SpotifyArtist ->
                artist.toMediaItem("search_artist_${artist.id}")
            }
        }

        override suspend fun searchAlbums(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val result = getSpotify().search(query, types = listOf("album"), limit = 20)
            val searchResult = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> null
                else -> null
            }
            (searchResult?.albums ?: emptyList()).map { album: com.example.kilo.spotify.models.SpotifyAlbum ->
                album.toMediaItem("search_album_${album.id}")
            }
        }

        override suspend fun searchSongs(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val result = getSpotify().search(query, types = listOf("track"), limit = 50)
            val searchResult = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> null
                else -> null
            }
            (searchResult?.tracks ?: emptyList()).map { track: com.example.kilo.spotify.models.SpotifyTrack ->
                track.toMediaItem("search_track_${track.id}")
            }
        }

        override suspend fun searchPlaylists(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val result = getSpotify().search(query, types = listOf("playlist"), limit = 20)
            val searchResult = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> null
                else -> null
            }
            (searchResult?.playlists ?: emptyList()).map { playlist: com.example.kilo.spotify.models.SpotifyPlaylist ->
                playlist.toMediaItem("search_playlist_${playlist.id}")
            }
        }

        override suspend fun searchPodcasts(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val result = getSpotify().search(query, types = listOf("show", "episode"), limit = 20)
            val searchResult = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> null
                else -> null
            }
            (searchResult?.playlists ?: emptyList()).map { playlist: com.example.kilo.spotify.models.SpotifyPlaylist ->
                playlist.toMediaItem("search_podcast_${playlist.id}")
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Library Provider - Local library
    // ─────────────────────────────────────────────────────────────────────
    class LibraryProviderImpl : AndroidAutoTileProvider.LibraryProvider {
        override suspend fun getArtists(): List<MediaItem> = withContext(Dispatchers.IO) {
            val result = getSpotify().getFollowedArtists(limit = 50)
            val followedArtists = when (result) {
                is SpotifyResult.Success -> result.value
                is SpotifyResult.Failure -> emptyList()
                else -> emptyList()
            }
            followedArtists.map { artist: com.example.kilo.spotify.models.SpotifyArtist ->
                artist.toMediaItem("library_artist_${artist.id}")
            }
        }

        override suspend fun getAlbums(): List<MediaItem> = withContext(Dispatchers.IO) {
            // TODO: Implement with new streaming module (StreamResolver)
            // val songs = YtRepo.fetchHomeCatalog(maxPages = 2).shelves.flatMap { it.songs }
            // val albums = songs.associateBy({ it.album }, { it })
            //     .values
            //     .take(20)
            // albums.map { song ->
            //     MediaItem.Builder()
            //         .setMediaId("library_album_${song.album.hashCode()}")
            //         .setMediaMetadata(MediaMetadata.Builder()
            //             .setTitle(song.album)
            //             .setArtist(song.artist)
            //             .setIsBrowsable(true)
            //             .setIsPlayable(true)
            //             .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
            //             .setFolderType(2)
            //             .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))
            //             .build())
            //         .build()
            // }
            emptyList()
        }

        override suspend fun getSongs(): List<MediaItem> = withContext(Dispatchers.IO) {
            // TODO: Implement with new streaming module (StreamResolver)
            // val songs = YtRepo.fetchHomeCatalog(maxPages = 2).shelves.flatMap { it.songs }
            // songs.take(100).map { song ->
            //     song.toMediaItem("library_song_${song.id}")
            // }
            emptyList()
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Spotify Mix Provider - Spotify's personalized mixes
    // ─────────────────────────────────────────────────────────────────────
    class SpotifyMixProviderImpl : AndroidAutoTileProvider.SpotifyMixProvider {
        private val cache = ConcurrentHashMap<String, List<MediaItem>>()
        private val cacheTimestamp = ConcurrentHashMap<String, Long>()
        private val CACHE_TTL_MS = 30 * 60 * 1000 // 30 minutes

        override suspend fun getDailyMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("daily_mixes") {
                fetchMixesByTitle("Daily Mix")
            }
        }

        override suspend fun getDaylist(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("daylist") {
                fetchMixesByTitle("Daylist").take(1)
            }
        }

        override suspend fun getDiscoverWeekly(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("discover_weekly") {
                fetchMixesByTitle("Discover Weekly").take(1)
            }
        }

        override suspend fun getReleaseRadar(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("release_radar") {
                fetchMixesByTitle("Release Radar").take(1)
            }
        }

        override suspend fun getOnRepeat(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("on_repeat") {
                fetchMixesByTitle("On Repeat").take(1)
            }
        }

        override suspend fun getRepeatRewind(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("repeat_rewind") {
                fetchMixesByTitle("Repeat Rewind").take(1)
            }
        }

        override suspend fun getTimeCapsule(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("time_capsule") {
                fetchMixesByTitle("Time Capsule").take(1)
            }
        }

        override suspend fun getMoodMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("mood_mixes") {
                fetchMixesByTitle("Mood")
            }
        }

        override suspend fun getActivityMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("activity_mixes") {
                fetchMixesByTitle("Activity")
            }
        }

        override suspend fun getArtistMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("artist_mixes") {
                fetchMixesByTitle("Artist Mix")
            }
        }

        override suspend fun getGenreMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("genre_mixes") {
                fetchMixesByTitle("Genre Mix")
            }
        }

        override suspend fun getDecadeMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("decade_mixes") {
                fetchMixesByTitle("Decade Mix")
            }
        }

        override suspend fun getBlend(): List<MediaItem> = withContext(Dispatchers.IO) {
            getCached("blend") {
                fetchMixesByTitle("Blend").take(1)
            }
        }

        private suspend fun fetchMixesByTitle(titleFilter: String): List<MediaItem> {
            // TODO: Implement with new Spotify API
            return emptyList()
            /*try {
                val result = getSpotify().home()
                val homeFeed = when (result) {
                    is SpotifyResult.Success -> result.value
                    is SpotifyResult.Failure -> null
                    else -> null
                }
                // HomeFeed has shelves with items
                val mixes = homeFeed?.shelves?.flatMap { shelf ->
                    shelf.items.mapNotNull { item ->
                        // Check if item is a Map (since items is List<Any>)
                        if (item is Map<*, *>) {
                            val typename = item["__typename"] as? String
                            when (typename) {
                                "Playlist" -> {
                                    val playlistMap = item["playlist"] as? Map<*, *>
                                    playlistMap?.let {
                                        val playlist = com.example.kilo.spotify.models.SpotifyPlaylist(
                                            id = it["id"] as? String ?: "",
                                            name = it["name"] as? String ?: "",
                                            description = it["description"] as? String ?: "",
                                            images = (it["images"] as? List<*>?)?.mapNotNull { img ->
                                                if (img is Map<*, *>) com.example.kilo.spotify.models.SpotifyImage(
                                                    url = img["url"] as? String ?: "",
                                                    width = img["width"] as? Int ?: 0,
                                                    height = img["height"] as? Int ?: 0
                                                ) else null
                                            } ?: emptyList(),
                                            trackCount = it["trackCount"] as? Int ?: 0,
                                            ownerId = it["ownerId"] as? String ?: "",
                                            ownerName = it["ownerName"] as? String ?: "",
                                            uri = it["uri"] as? String ?: "",
                                            externalUrls = emptyMap(),
                                            isPublic = it["isPublic"] as? Boolean ?: false,
                                            isCollaborative = it["isCollaborative"] as? Boolean ?: false,
                                            isFolder = it["isFolder"] as? Boolean ?: false
                                        )
                                        SpotifyMixProvider.SpotifyMix(
                                            id = playlist.id,
                                            name = playlist.name,
                                            description = playlist.description,
                                            artworkUrl = playlist.images.maxByOrNull { it.width * it.height }?.url,
                                            trackCount = playlist.trackCount,
                                            durationMs = 0,
                                            tracks = emptyList()
                                        ).toMediaItem("spotify_mix_${playlist.id}")
                                    }
                                }
                                "Album" -> {
                                    val albumMap = item["album"] as? Map<*, *>
                                    albumMap?.let {
                                        val album = com.example.kilo.spotify.models.SpotifyAlbum(
                                            id = it["id"] as? String ?: "",
                                            name = it["name"] as? String ?: "",
                                            artists = (it["artists"] as? List<*>?)?.mapNotNull { art ->
                                                if (art is Map<*, *>) com.example.kilo.spotify.models.SpotifyArtist(
                                                    id = art["id"] as? String ?: "",
                                                    name = art["name"] as? String ?: "",
                                                    images = emptyList(),
                                                    uri = art["uri"] as? String ?: "",
                                                    externalUrls = emptyMap(),
                                                    followers = art["followers"] as? Long ?: 0L,
                                                    genres = (art["genres"] as? List<*>?)?.mapNotNull { it as? String } ?: emptyList(),
                                                    popularity = art["popularity"] as? Int ?: 0,
                                                    monthlyListeners = art["monthlyListeners"] as? Int ?: 0,
                                                    isVerified = art["isVerified"] as? Boolean ?: false
                                                ) else null
                                            } ?: emptyList(),
                                            images = (it["images"] as? List<*>?)?.mapNotNull { img ->
                                                if (img is Map<*, *>) com.example.kilo.spotify.models.SpotifyImage(
                                                    url = img["url"] as? String ?: "",
                                                    width = img["width"] as? Int ?: 0,
                                                    height = img["height"] as? Int ?: 0
                                                ) else null
                                            } ?: emptyList(),
                                            totalTracks = it["totalTracks"] as? Int ?: 0,
                                            uri = it["uri"] as? String ?: "",
                                            externalUrls = emptyMap(),
                                            releaseDate = it["releaseDate"] as? String ?: "",
                                            releaseDatePrecision = it["releaseDatePrecision"] as? String ?: "day",
                                            albumType = it["albumType"] as? String ?: "album",
                                            tracks = emptyList()
                                        )
                                        SpotifyMixProvider.SpotifyMix(
                                            id = album.id,
                                            name = album.name,
                                            description = album.artists.joinToString(", ") { it.name },
                                            artworkUrl = album.images.maxByOrNull { it.width * it.height }?.url,
                                            trackCount = album.totalTracks,
                                            durationMs = 0,
                                            tracks = emptyList()
                                        ).toMediaItem("spotify_mix_${album.id}")
                                    }
                                }
                                else -> null
                            }
                        } else null
                    }
                } ?: emptyList()
                // Filter by title filter
                return mixes.filter { it.mediaMetadata.title?.contains(titleFilter, ignoreCase = true) ?: false }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch mixes: $titleFilter", e)
                return emptyList()
            }
        */}

        private suspend fun getCached(key: String, fetch: suspend () -> List<MediaItem>): List<MediaItem> {
            val now = System.currentTimeMillis()
            val cached = cache[key]
            val timestamp = cacheTimestamp[key] ?: 0

            if (cached != null && now - timestamp < CACHE_TTL_MS) {
                return cached
            }

            val fresh = fetch()
            cache[key] = fresh
            cacheTimestamp[key] = now
            return fresh
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Qobuz Provider - Lossless FLAC streaming via QBDX
    // ─────────────────────────────────────────────────────────────────────
    class QobuzProviderImpl : AndroidAutoTileProvider.QobuzProvider {
        override suspend fun getHiRes(): List<MediaItem> = withContext(Dispatchers.IO) {
            // TODO: Implement Qobuz API integration
            // For now return empty - requires Qobuz API credentials
            emptyList()
        }

        override suspend fun getMasters(): List<MediaItem> = withContext(Dispatchers.IO) {
            emptyList()
        }

        override suspend fun getAlbums(): List<MediaItem> = withContext(Dispatchers.IO) {
            emptyList()
        }

        override suspend fun getPlaylists(): List<MediaItem> = withContext(Dispatchers.IO) {
            emptyList()
        }
    }
}

// ─────────────────────────────────────────────────────────────────────
// Helper functions to convert models to MediaItems (top-level for visibility)
// ─────────────────────────────────────────────────────────────────────
internal fun SpotifyTrack.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setArtist(artists.joinToString(", ") { it.name })
        .setAlbumTitle(album?.name ?: "")
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setDurationMs(durationMs)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(AndroidAutoUiModule.styleExtras(false, AndroidAutoUiModule.STYLE_LIST))

    (album?.images?.maxByOrNull { it.width * it.height }?.url
            ?: images.maxByOrNull { it.width * it.height }?.url)?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

internal fun SpotifyArtist.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setSubtitle("Artist")
        .setIsBrowsable(true)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_ARTIST)
        .setFolderType(2)
        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

    images.maxByOrNull { it.width * it.height }?.url?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

internal fun SpotifyAlbum.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setArtist(artists.joinToString(", ") { it.name })
        .setIsBrowsable(true)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
        .setFolderType(2)
        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

    images.maxByOrNull { it.width * it.height }?.url?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

internal fun SpotifyPlaylist.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setSubtitle("${trackCount} tracks • ${owner?.displayName ?: "Unknown"}")
        .setIsBrowsable(true)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
        .setFolderType(2)
        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

    images.maxByOrNull { it.width * it.height }?.url?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

// Extension to convert SpotifyMixProvider.SpotifyMix to MediaItem
internal fun SpotifyMixProvider.SpotifyMix.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setSubtitle(description)
        .setIsBrowsable(true)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
        .setFolderType(2)
        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

    artworkUrl?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

// Extension to convert models.SpotifyArtist to MediaItem
internal fun com.example.kilo.spotify.models.SpotifyArtist.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setSubtitle("Artist")
        .setIsBrowsable(true)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_ARTIST)
        .setFolderType(2)
        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

    images.maxByOrNull { it.width * it.height }?.url?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

// Extension to convert models.SpotifyAlbum to MediaItem
internal fun com.example.kilo.spotify.models.SpotifyAlbum.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setArtist(artists.joinToString(", ") { it.name })
        .setIsBrowsable(true)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
        .setFolderType(2)
        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

    images.maxByOrNull { it.width * it.height }?.url?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

// Extension to convert models.SpotifyTrack to MediaItem
internal fun com.example.kilo.spotify.models.SpotifyTrack.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setArtist(artists.joinToString(", ") { it.name })
        .setAlbumTitle(album?.name ?: "")
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setDurationMs(durationMs)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(AndroidAutoUiModule.styleExtras(false, AndroidAutoUiModule.STYLE_LIST))

    (album?.images?.maxByOrNull { it.width * it.height }?.url
            ?: images.maxByOrNull { it.width * it.height }?.url)?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

// Extension to convert models.SpotifyPlaylist to MediaItem
internal fun com.example.kilo.spotify.models.SpotifyPlaylist.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(name)
        .setSubtitle("${trackCount} tracks • ${owner?.displayName ?: "Unknown"}")
        .setIsBrowsable(true)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
        .setFolderType(2)
        .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

    images.maxByOrNull { it.width * it.height }?.url?.let { url ->
        runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

// Extension to convert companion SongItemClean to MediaItem
internal fun com.example.kilo.companion.SongItemClean.toMediaItem(mediaId: String): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setDurationMs(durationMs)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(AndroidAutoUiModule.styleExtras(false, AndroidAutoUiModule.STYLE_LIST))

    if (coverUrl.isNotBlank()) {
        runCatching { Uri.parse(coverUrl) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}