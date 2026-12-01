package com.example.kilo.spotify

import android.content.Context
import com.example.kilo.spotify.api.SpotifyAlbumApi
import com.example.kilo.spotify.api.SpotifyArtistApi
import com.example.kilo.spotify.api.SpotifyFeedApi
import com.example.kilo.spotify.api.SpotifyLibraryQueryApi
import com.example.kilo.spotify.api.SpotifyPlaylistMutationApi
import com.example.kilo.spotify.api.SpotifyPlaylistQueryApi
import com.example.kilo.spotify.api.SpotifySearchApi
import com.example.kilo.spotify.models.SpotifyAlbum
import com.example.kilo.spotify.models.SpotifyArtist
import com.example.kilo.spotify.models.SpotifyCategory
import com.example.kilo.spotify.models.SpotifyHomeFeed
import com.example.kilo.spotify.models.SpotifyPlaylist
import com.example.kilo.spotify.models.SpotifyPlaylistTrack
import com.example.kilo.spotify.models.SpotifyRecommendations
import com.example.kilo.spotify.models.SpotifySearchResult
import com.example.kilo.spotify.models.SpotifyTrack
import com.example.kilo.spotify.models.SpotifySavedTrack
import com.example.kilo.spotify.models.SpotifySavedAlbum
import com.example.kilo.spotify.models.SpotifyFollowedArtist
import com.example.kilo.spotify.models.SpotifyPaging
import com.example.kilo.spotify.models.PlaylistItemRef
import com.example.kilo.spotify.net.AddTracksResult
import com.example.kilo.spotify.net.RemoveTracksResult
import com.example.kilo.spotify.net.ReorderTracksResult
import com.example.kilo.spotify.parser.SpotifyJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Public Facade for Spotify API
 * Single entry point for all Spotify functionality
 * UI and playback layers never interact directly with raw DTOs, GraphQL clients, or auth tokens
 */
class Spotify(private val context: Context) {
    private val auth = SpotifyAuth(context)
    private val graphqlClient = SpotifyGraphqlClient(context, auth)
    private val albumApi = SpotifyAlbumApi(graphqlClient)
    private val artistApi = SpotifyArtistApi(graphqlClient)
    private val feedApi = SpotifyFeedApi(graphqlClient)
    private val libraryApi = SpotifyLibraryQueryApi(graphqlClient)
    private val playlistQueryApi = SpotifyPlaylistQueryApi(graphqlClient)
    private val playlistMutationApi = SpotifyPlaylistMutationApi(graphqlClient)
    private val searchApi = SpotifySearchApi(graphqlClient)

    // Session management
    fun isLoggedIn(): Boolean = auth.isLoggedIn()
    suspend fun getAccessToken(): String? = auth.getAccessToken()
    fun getSpDcCookie(): String? = auth.getSpDcCookie()
    fun saveWebSession(spDcCookie: String) = auth.saveWebSession(spDcCookie)
    fun logout() = auth.logout()

    // Search
    suspend fun search(
        query: String,
        types: List<String> = listOf("track", "artist", "album", "playlist"),
        limit: Int = 20,
        offset: Int = 0
    ): SpotifyResult<SpotifySearchResults> = withContext(Dispatchers.IO) {
        val result = searchApi.search(query, types, limit, offset)
        result.map { searchResult ->
            SpotifySearchResults(
                tracks = searchResult.tracks,
                artists = searchResult.artists,
                albums = searchResult.albums,
                playlists = searchResult.playlists
            )
        }.toSpotifyResult()
    }

    // Library (Read-only) - using likedSongs, myArtists, savedAlbums, myPlaylists
    suspend fun getLikedTracks(limit: Int = 50, offset: Int = 0): SpotifyResult<List<SpotifyTrack>> = withContext(Dispatchers.IO) {
        libraryApi.likedSongs(limit, offset)
            .map { it.items.map { it.track } }
            .toSpotifyResult()
    }

    suspend fun getSavedAlbums(limit: Int = 50, offset: Int = 0): SpotifyResult<List<SpotifyAlbum>> = withContext(Dispatchers.IO) {
        libraryApi.savedAlbums(limit, offset)
            .map { it.items.map { it.album } }
            .toSpotifyResult()
    }

    suspend fun getFollowedArtists(limit: Int = 50, offset: Int = 0): SpotifyResult<List<SpotifyArtist>> = withContext(Dispatchers.IO) {
        libraryApi.myArtists(limit, offset)
            .map { it.items }
            .toSpotifyResult()
    }

    suspend fun getUserPlaylists(limit: Int = 50, offset: Int = 0): SpotifyResult<List<SpotifyPlaylist>> = withContext(Dispatchers.IO) {
        playlistQueryApi.myPlaylists(limit, offset)
            .map { it.items }
            .toSpotifyResult()
    }

    suspend fun checkTracksSaved(uris: List<String>): SpotifyResult<List<Boolean>> = withContext(Dispatchers.IO) {
        // Not implemented in library API yet
        SpotifyResult.Failure(SpotifyError(message = "Not implemented", status = 501))
    }

    suspend fun checkAlbumsSaved(uris: List<String>): SpotifyResult<List<Boolean>> = withContext(Dispatchers.IO) {
        SpotifyResult.Failure(SpotifyError(message = "Not implemented", status = 501))
    }

    // Playlists (Read)
    suspend fun getPlaylist(uri: String, limit: Int = 100, offset: Int = 0): SpotifyResult<SpotifyPlaylist> = withContext(Dispatchers.IO) {
        val playlistId = uri.substringAfterLast(":")
        playlistQueryApi.playlist(playlistId).toSpotifyResult()
    }

    suspend fun getPlaylistTracks(uri: String, limit: Int = 100, offset: Int = 0): SpotifyResult<List<SpotifyPlaylistTrack>> = withContext(Dispatchers.IO) {
        val playlistId = uri.substringAfterLast(":")
        playlistQueryApi.playlistTracks(playlistId, limit, offset)
            .map { it.items }
            .toSpotifyResult()
    }

    suspend fun getUserPlaylists(userUri: String, limit: Int = 50, offset: Int = 0): SpotifyResult<List<SpotifyPlaylist>> = withContext(Dispatchers.IO) {
        playlistQueryApi.getUserPlaylists(userUri, limit, offset)
            .map { it.items }
            .toSpotifyResult()
    }

    suspend fun searchPlaylists(query: String, limit: Int = 20, offset: Int = 0): SpotifyResult<List<SpotifyPlaylist>> = withContext(Dispatchers.IO) {
        playlistQueryApi.searchPlaylists(query, limit, offset)
            .map { it.items }
            .toSpotifyResult()
    }

    // Playlists (Write/Mutation)
    suspend fun createPlaylist(
        name: String,
        isPublic: Boolean = false,
        isCollaborative: Boolean = false,
        description: String = ""
    ): SpotifyResult<SpotifyPlaylist> = withContext(Dispatchers.IO) {
        playlistMutationApi.createPlaylist(name, isPublic, isCollaborative, description).toSpotifyResult()
    }

    suspend fun addTracksToPlaylist(
        playlistUri: String,
        trackUris: List<String>,
        position: Int? = null
    ): SpotifyResult<AddTracksResult> = withContext(Dispatchers.IO) {
        val playlistId = playlistUri.substringAfterLast(":")
        playlistMutationApi.addTracksToPlaylist(playlistId, trackUris)
            .map { AddTracksResult(snapshotId = "") }
            .toSpotifyResult()
    }

    suspend fun removeTracksFromPlaylist(
        playlistUri: String,
        trackUris: List<String>
    ): SpotifyResult<RemoveTracksResult> = withContext(Dispatchers.IO) {
        val playlistId = playlistUri.substringAfterLast(":")
        val items = trackUris.map { PlaylistItemRef(uri = it, uid = "") }
        playlistMutationApi.removeTracksFromPlaylist(playlistId, items)
            .map { RemoveTracksResult(snapshotId = "") }
            .toSpotifyResult()
    }

    suspend fun reorderPlaylistTracks(
        playlistUri: String,
        rangeStart: Int,
        insertBefore: Int,
        rangeLength: Int = 1,
        snapshotId: String? = null
    ): SpotifyResult<ReorderTracksResult> = withContext(Dispatchers.IO) {
        val playlistId = playlistUri.substringAfterLast(":")
        val uids = listOf("") // Would need actual UIDs
        playlistMutationApi.moveItemsInPlaylist(playlistId, uids, null)
            .map { ReorderTracksResult(snapshotId = "") }
            .toSpotifyResult()
    }

    suspend fun updatePlaylistDetails(
        playlistUri: String,
        name: String? = null,
        isPublic: Boolean? = null,
        isCollaborative: Boolean? = null,
        description: String? = null
    ): SpotifyResult<SpotifyPlaylist> = withContext(Dispatchers.IO) {
        val playlistId = playlistUri.substringAfterLast(":")
        val editResult = playlistMutationApi.editPlaylistAttributes(playlistId, name, description)
        return@withContext if (editResult.isFailure) {
            SpotifyResult.Failure(SpotifyError(
                status = 0,
                message = editResult.exceptionOrNull()?.message ?: "Failed to update playlist",
                isRetryable = false
            ))
        } else {
            playlistQueryApi.playlist(playlistId).toSpotifyResult()
        }
    }

    suspend fun deletePlaylist(playlistUri: String): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        val playlistId = playlistUri.substringAfterLast(":")
        playlistMutationApi.deletePlaylist(playlistId).toSpotifyResult()
    }

    suspend fun followPlaylist(playlistUri: String, isPublic: Boolean = false): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        val playlistId = playlistUri.substringAfterLast(":")
        playlistMutationApi.followPlaylist(playlistId, isPublic).toSpotifyResult()
    }

    suspend fun unfollowPlaylist(playlistUri: String): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        val playlistId = playlistUri.substringAfterLast(":")
        playlistMutationApi.unfollowPlaylist(playlistId).toSpotifyResult()
    }

    // Albums
    suspend fun getAlbum(uri: String): SpotifyResult<SpotifyAlbum> = withContext(Dispatchers.IO) {
        val albumId = uri.substringAfterLast(":")
        albumApi.album(albumId).toSpotifyResult()
    }

    // Artists
    suspend fun getArtist(uri: String): SpotifyResult<SpotifyArtist> = withContext(Dispatchers.IO) {
        val artistId = uri.substringAfterLast(":")
        artistApi.artist(artistId).toSpotifyResult()
    }

    suspend fun getArtistDiscography(uri: String, limit: Int = 50, offset: Int = 0): SpotifyResult<List<SpotifyAlbum>> = withContext(Dispatchers.IO) {
        val artistId = uri.substringAfterLast(":")
        artistApi.artistDiscography(artistId, limit, offset).toSpotifyResult()
    }

    suspend fun getRelatedArtists(uri: String): SpotifyResult<List<SpotifyArtist>> = withContext(Dispatchers.IO) {
        val artistId = uri.substringAfterLast(":")
        artistApi.artistRelatedArtists(artistId).toSpotifyResult()
    }

    // Feed / Home
    suspend fun getHomeFeed(limit: Int = 20): SpotifyResult<SpotifyHomeFeed> = withContext(Dispatchers.IO) {
        // FeedApi doesn't have a limit parameter for home, but we can use it
        feedApi.home(sectionItemsLimit = 10).toSpotifyResult()
    }

    suspend fun getRecommendations(
        seedTracks: List<String> = emptyList(),
        seedArtists: List<String> = emptyList(),
        seedGenres: List<String> = emptyList(),
        limit: Int = 20
    ): SpotifyResult<SpotifyRecommendations> = withContext(Dispatchers.IO) {
        feedApi.recommendations(seedTracks, seedArtists, seedGenres, limit).toSpotifyResult()
    }

    suspend fun getCategories(limit: Int = 50, offset: Int = 0): SpotifyResult<List<SpotifyCategory>> = withContext(Dispatchers.IO) {
        val result = feedApi.categories(limit, offset)
        return@withContext if (result.isSuccess) {
            val response = result.getOrNull() as? com.example.kilo.spotify.net.CategoriesResponse
            val dtoItems = response?.data?.categories?.items?.mapNotNull { com.example.kilo.spotify.parser.SpotifyJsonParser.parseCategoryDto(it) } ?: emptyList()
            val modelItems = dtoItems.map { dto ->
                com.example.kilo.spotify.models.SpotifyCategory(
                    id = dto.id,
                    name = dto.name,
                    icons = dto.icons.map { com.example.kilo.spotify.models.SpotifyImage(url = it.url, width = it.width, height = it.height) },
                    href = dto.href
                )
            }
            SpotifyResult.Success(modelItems)
        } else {
            SpotifyResult.Failure(SpotifyError(status = 0, message = result.exceptionOrNull()?.message ?: "Unknown error", isRetryable = result.exceptionOrNull() is java.io.IOException))
        }
    }

    suspend fun getFeaturedPlaylists(limit: Int = 20, offset: Int = 0): SpotifyResult<List<SpotifyPlaylist>> = withContext(Dispatchers.IO) {
        val result = feedApi.featuredPlaylists(limit, offset)
        return@withContext if (result.isSuccess) {
            val response = result.getOrNull() as? com.example.kilo.spotify.net.FeaturedPlaylistsResponse
            val dtoItems = response?.data?.featuredPlaylists?.playlists?.items?.mapNotNull { com.example.kilo.spotify.parser.SpotifyJsonParser.parsePlaylistDto(it) } ?: emptyList()
            val modelItems = dtoItems.map { dto ->
                com.example.kilo.spotify.models.SpotifyPlaylist(
                    id = dto.id,
                    uri = dto.uri,
                    name = dto.name,
                    description = dto.description,
                    images = dto.images.map { com.example.kilo.spotify.models.SpotifyImage(url = it.url, width = it.width, height = it.height) },
                    externalUrls = dto.externalUrls,
                    trackCount = dto.trackCount,
                    owner = dto.owner?.let { com.example.kilo.spotify.models.SpotifyUser(id = it.id, displayName = it.displayName, email = null, images = it.images.map { com.example.kilo.spotify.models.SpotifyImage(url = it.url, width = it.width, height = it.height) }) },
                    isPublic = dto.isPublic,
                    isCollaborative = dto.isCollaborative,
                    isFolder = false,
                    ownerId = dto.owner?.id ?: "",
                    ownerName = dto.owner?.displayName ?: ""
                )
            }
            SpotifyResult.Success(modelItems)
        } else {
            SpotifyResult.Failure(SpotifyError(status = 0, message = result.exceptionOrNull()?.message ?: "Unknown error", isRetryable = result.exceptionOrNull() is java.io.IOException))
        }
    }

    suspend fun getNewReleases(limit: Int = 20, offset: Int = 0): SpotifyResult<List<SpotifyAlbum>> = withContext(Dispatchers.IO) {
        val result = feedApi.newReleases(limit, offset)
        return@withContext if (result.isSuccess) {
            val response = result.getOrNull() as? com.example.kilo.spotify.net.NewReleasesResponse
            val dtoItems = response?.data?.newReleases?.albums?.items?.mapNotNull { com.example.kilo.spotify.parser.SpotifyJsonParser.parseAlbumDto(it) } ?: emptyList()
            val modelItems = dtoItems.map { dto ->
                com.example.kilo.spotify.models.SpotifyAlbum(
                    id = dto.id,
                    uri = dto.uri,
                    name = dto.name,
                    artists = dto.artists.map { com.example.kilo.spotify.models.SpotifyArtist(id = it.id, uri = it.uri, name = it.name, images = it.images.map { com.example.kilo.spotify.models.SpotifyImage(url = it.url, width = it.width, height = it.height) }, externalUrls = it.externalUrls, followers = it.followers, genres = it.genres, popularity = it.popularity, monthlyListeners = 0, isVerified = false) },
                    images = dto.images.map { com.example.kilo.spotify.models.SpotifyImage(url = it.url, width = it.width, height = it.height) },
                    externalUrls = dto.externalUrls,
                    releaseDate = dto.releaseDate,
                    releaseDatePrecision = dto.releaseDatePrecision,
                    totalTracks = dto.totalTracks,
                    albumType = dto.albumType
                )
            }
            SpotifyResult.Success(modelItems)
        } else {
            SpotifyResult.Failure(SpotifyError(status = 0, message = result.exceptionOrNull()?.message ?: "Unknown error", isRetryable = result.exceptionOrNull() is java.io.IOException))
        }
    }

    // Library mutations (save/remove)
    suspend fun saveTracks(uris: List<String>): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        libraryApi.addToLibrary(uris)
            .map { true }
            .toSpotifyResult()
    }

    suspend fun removeSavedTracks(uris: List<String>): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        libraryApi.removeFromLibrary(uris)
            .map { true }
            .toSpotifyResult()
    }

    suspend fun saveAlbums(uris: List<String>): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        libraryApi.addToLibrary(uris)
            .map { true }
            .toSpotifyResult()
    }

    suspend fun removeSavedAlbums(uris: List<String>): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        libraryApi.removeFromLibrary(uris)
            .map { true }
            .toSpotifyResult()
    }

    suspend fun followArtist(uri: String): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        libraryApi.addToLibrary(listOf(uri))
            .map { true }
            .toSpotifyResult()
    }

    suspend fun unfollowArtist(uri: String): SpotifyResult<Boolean> = withContext(Dispatchers.IO) {
        libraryApi.removeFromLibrary(listOf(uri))
            .map { true }
            .toSpotifyResult()
    }

    // Hash management
    suspend fun refreshHashes() = graphqlClient.refreshAllHashes(context)
}

data class SpotifySearchResults(
    val tracks: List<SpotifyTrack> = emptyList(),
    val artists: List<SpotifyArtist> = emptyList(),
    val albums: List<SpotifyAlbum> = emptyList(),
    val playlists: List<SpotifyPlaylist> = emptyList()
)

// Extension to convert Kotlin Result to SpotifyResult
fun <T> Result<T>.toSpotifyResult(): SpotifyResult<T> {
    return fold(
        onSuccess = { SpotifyResult.Success(it) },
        onFailure = { e ->
            SpotifyResult.Failure(SpotifyError(
                status = 0,
                message = e.message ?: "Unknown error",
                isRetryable = e is java.io.IOException
            ))
        }
    )
}

// Extension functions for easier usage
suspend fun Context.getSpotify(): Spotify {
    return Spotify(this)
}