package com.example.kilo.playlistcopy

import com.example.kilo.companion.SongItemClean
import com.example.kilo.spotify.api.SpotifyPlaylistQueryApi
import com.example.kilo.spotify.models.SpotifyPlaylist
import com.example.kilo.spotify.models.SpotifyTrack
import com.example.kilo.spotify.models.toSongItemClean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads track information from a Spotify playlist source.
 */
class PlaylistCopySourceReader(
    private val queryApi: SpotifyPlaylistQueryApi
) {

    /**
     * Reads a playlist from Spotify and returns its tracks.
     */
    suspend fun readPlaylist(
        playlistId: String,
        limit: Int = 100,
        offset: Int = 0
    ): Result<PlaylistCopySource> = withContext(Dispatchers.IO) {
        try {
            val result = queryApi.playlist(playlistId)

            if (result.isSuccess) {
                val playlist = result.getOrNull()!!
                val tracksResult = queryApi.playlistTracks(playlistId, limit, offset)

                if (tracksResult.isSuccess) {
                    val tracks = tracksResult.getOrNull()!!

                    // Convert to CopyTrack using SpotifyMapper
                    val copyTrackList = tracks.items
                        .mapNotNull { it.track }
                        .map { track ->
                            CopyTrack(
                                songId = track.id,
                                metadata = track.toSongItemClean(),
                                isLocalFile = false
                            )
                        }

                    Result.success(SpotifyPlaylistSource(
                        playlistId = playlist.id,
                        name = playlist.name,
                        playlistUri = playlist.uri,
                        accessToken = "", // Would be injected in real implementation
                        tracks = copyTrackList,
                        playlist = playlist
                    ))
                } else {
                    Result.failure(Exception("Failed to read playlist tracks: ${tracksResult.exceptionOrNull()?.message}"))
                }
            } else {
                Result.failure(Exception("Failed to read playlist: ${result.exceptionOrNull()?.message}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Reads multiple playlists from a user's library.
     */
    suspend fun readUserPlaylists(
        userUri: String,
        limit: Int = 50,
        offset: Int = 0
    ): Result<List<SpotifyPlaylistSource>> = withContext(Dispatchers.IO) {
        try {
            val result = queryApi.getUserPlaylists(userUri, limit, offset)

            if (result.isSuccess) {
                val paging = result.getOrNull()!!
                val sources = paging.items.map { playlist ->
                    SpotifyPlaylistSource(
                        playlistId = playlist.id,
                        name = playlist.name,
                        playlistUri = playlist.uri,
                        accessToken = "",
                        tracks = emptyList(),
                        playlist = playlist
                    )
                }
                Result.success(sources)
            } else {
                Result.failure(Exception("Failed to read user playlists: ${result.exceptionOrNull()?.message}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Reads the tracks from a specific playlist.
     */
    suspend fun readPlaylistTracks(
        playlistId: String,
        limit: Int = 100,
        offset: Int = 0
    ): Result<List<CopyTrack>> = withContext(Dispatchers.IO) {
        try {
            val tracksResult = queryApi.playlistTracks(playlistId, limit, offset)

            if (tracksResult.isSuccess) {
                val tracks = tracksResult.getOrNull()!!
                val copyTrackList = tracks.items
                    .mapNotNull { it.track }
                    .map { track ->
                        CopyTrack(
                            songId = track.id,
                            metadata = track.toSongItemClean(),
                            isLocalFile = false
                        )
                    }
                Result.success(copyTrackList)
            } else {
                Result.failure(Exception("Failed to read playlist tracks: ${tracksResult.exceptionOrNull()?.message}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Reads all tracks from a playlist, handling pagination.
     */
    suspend fun readAllPlaylistTracks(
        playlistId: String,
        pageSize: Int = 100
    ): Result<List<CopyTrack>> = withContext(Dispatchers.IO) {
        try {
            val allTracks = mutableListOf<CopyTrack>()
            var offset = 0
            var hasMore = true

            while (hasMore) {
                val result = queryApi.playlistTracks(playlistId, pageSize, offset)
                if (!result.isSuccess) {
                    return@withContext Result.failure(
                        Exception("Failed to read tracks at offset $offset: ${result.exceptionOrNull()?.message}")
                    )
                }

                val paging = result.getOrNull()!!
                val tracks = paging.items.mapNotNull { it.track }.map { track ->
                    CopyTrack(
                        songId = track.id,
                        metadata = track.toSongItemClean(),
                        isLocalFile = false
                    )
                }

                allTracks.addAll(tracks)

                if (paging.items.size < pageSize) {
                    hasMore = false
                } else {
                    offset += pageSize
                }
            }

            Result.success(allTracks.toList())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Reads all tracks from a playlist along with playlist metadata.
     */
    suspend fun readPlaylistWithMetadata(
        playlistId: String,
        pageSize: Int = 100
    ): Result<Pair<SpotifyPlaylist, List<CopyTrack>>> = withContext(Dispatchers.IO) {
        try {
            // First get playlist metadata
            val playlistResult = queryApi.playlist(playlistId)
            if (!playlistResult.isSuccess) {
                return@withContext Result.failure(
                    Exception("Failed to read playlist: ${playlistResult.exceptionOrNull()?.message}")
                )
            }

            val playlist = playlistResult.getOrNull()!!

            // Then get all tracks
            val allTracks = mutableListOf<CopyTrack>()
            var offset = 0
            var hasMore = true

            while (hasMore) {
                val result = queryApi.playlistTracks(playlistId, pageSize, offset)
                if (!result.isSuccess) {
                    return@withContext Result.failure(
                        Exception("Failed to read tracks at offset $offset: ${result.exceptionOrNull()?.message}")
                    )
                }

                val paging = result.getOrNull()!!
                val tracks = paging.items.mapNotNull { it.track }.map { track ->
                    CopyTrack(
                        songId = track.id,
                        metadata = track.toSongItemClean(),
                        isLocalFile = false
                    )
                }

                allTracks.addAll(tracks)

                if (paging.items.size < pageSize) {
                    hasMore = false
                } else {
                    offset += pageSize
                }
            }

            Result.success(playlist to allTracks.toList())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}