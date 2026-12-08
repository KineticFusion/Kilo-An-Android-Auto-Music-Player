package com.example.kilo.playlistcopy

import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.api.SpotifyPlaylistQueryApi
import com.example.kilo.spotify.models.SpotifyTrack
import com.example.kilo.spotify.models.toSongItemClean
import com.example.kilo.spotify.net.SpotifyPlaylistMutationApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Orchestrates the 3-stage pipeline for playlist copying:
 * 1. READING - Fetch tracks from the source playlist
 * 2. MATCHING - Determine which tracks need to be copied
 * 3. WRITING - Copy the unmatched tracks to the destination
 */
class PlaylistCopier(
    private val sourceReader: PlaylistCopySourceReader,
    private val copyWriter: PlaylistCopyWriter,
    private val copyManager: PlaylistCopyManager,
    private val graphqlClient: SpotifyGraphqlClient,
    private val queryApi: SpotifyPlaylistQueryApi,
    private val mutationApi: SpotifyPlaylistMutationApi
) {

    /**
     * Executes the full 3-stage pipeline to copy a playlist.
     * @param sourcePlaylistId The Spotify playlist ID to copy from
     * @param destinationPlaylistId The Spotify playlist ID to copy to (creates new if null)
     * @param destinationName Name for new playlist if created
     * @param resolveTrack Function to resolve a CopyTrack to its Spotify URI
     * @param syncedSongIds Existing synced track IDs for differential sync (null for full sync)
     * @param forceFullSync If true, ignores syncedSongIds and copies all tracks
     */
    suspend fun copyPlaylist(
        sourcePlaylistId: String,
        destinationPlaylistId: String? = null,
        destinationName: String? = null,
        resolveTrack: (CopyTrack) -> String? = { null },
        syncedSongIds: Set<String>? = null,
        forceFullSync: Boolean = false
    ): SpotifyCopyWriteResult = withContext(Dispatchers.IO) {
        try {
            // Stage 1: READING - Fetch tracks from source
            copyManager.updateState(SyncState.READING)
            copyManager.updateProgress(10)

            // Get playlist with metadata
            val playlistWithTracksResult = sourceReader.readPlaylistWithMetadata(sourcePlaylistId)
            if (!playlistWithTracksResult.isSuccess) {
                return@withContext SpotifyCopyWriteResult(
                    success = false,
                    error = "Failed to read source: ${playlistWithTracksResult.exceptionOrNull()?.message}"
                )
            }

            val (playlist, tracks) = playlistWithTracksResult.getOrNull()!!
            copyManager.updateProgress(30)

            // Stage 2: MATCHING - Determine which tracks to copy
            copyManager.updateState(SyncState.MATCHING)
            copyManager.updateProgress(50)

            // Create the copy plan with all tracks
            // For differential sync, use syncedSongIds if provided and not forceFullSync
            val effectiveSyncedIds = if (forceFullSync) null else syncedSongIds
            val plan = SpotifyCopyPlan(
                spotifyId = sourcePlaylistId,
                name = playlist.name,
                thumbnailUrl = playlist.images.firstOrNull()?.url,
                remoteCount = tracks.size,
                tracks = tracks,
                existingCopyId = destinationPlaylistId,
                syncedSongIds = effectiveSyncedIds
            )

            // Stage 3: WRITING - Copy tracks to destination
            copyManager.updateState(SyncState.WRITING)
            copyManager.updateProgress(80)

            val destUri = if (destinationPlaylistId != null) {
                "spotify:playlist:$destinationPlaylistId"
            } else {
                // Create a new destination playlist
                val newPlaylist = copyWriter.createPlaylist(
                    name = destinationName ?: "Copy of $sourcePlaylistId",
                    isPublic = false
                )
                newPlaylist?.uri ?: return@withContext SpotifyCopyWriteResult(
                    success = false,
                    error = "Failed to create destination playlist"
                )
            }

            val writeResult = copyWriter.differentialSync(
                destinationUri = destUri,
                plan = plan,
                trackUriResolver = resolveTrack
            )

            copyManager.updateProgress(100)
            copyManager.updateState(SyncState.COMPLETE)

            writeResult
        } catch (e: Exception) {
            copyManager.updateState(SyncState.ERROR)
            copyManager.setError("Copy failed: ${e.message}")
            SpotifyCopyWriteResult(success = false, error = e.message)
        }
    }

    /**
     * Creates a copy plan for a source playlist.
     */
    suspend fun createCopyPlan(
        sourcePlaylistId: String
    ): Result<SpotifyCopyPlan> = withContext(Dispatchers.IO) {
        try {
            val result = queryApi.playlist(sourcePlaylistId)
            if (!result.isSuccess) {
                return@withContext Result.failure(
                    Exception("Failed to read source playlist: ${result.exceptionOrNull()?.message}")
                )
            }

            val playlist = result.getOrNull()!!
            val tracksResult = queryApi.playlistTracks(sourcePlaylistId)

            if (!tracksResult.isSuccess) {
                return@withContext Result.failure(
                    Exception("Failed to read tracks: ${tracksResult.exceptionOrNull()?.message}")
                )
            }

            val tracks = tracksResult.getOrNull()!!
            val copyTracks = tracks.items
                .filter { it.track != null }
                .map { item ->
                    val track = item.track!!
                    CopyTrack(
                        songId = track.id,
                        metadata = track.toSongItemClean(),
                        isLocalFile = false
                    )
                }

            Result.success(SpotifyCopyPlan(
                spotifyId = sourcePlaylistId,
                name = playlist.name,
                thumbnailUrl = playlist.images.firstOrNull()?.url,
                remoteCount = tracks.total,
                tracks = copyTracks,
                existingCopyId = null,
                syncedSongIds = null
            ))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Calculates the differential sync result for a playlist.
     */
    suspend fun calculateDiff(
        sourceId: String,
        syncedSongIds: Set<String>? = null
    ): DifferentialSyncResult = withContext(Dispatchers.IO) {
        val tracksResult = sourceReader.readAllPlaylistTracks(sourceId)
        if (!tracksResult.isSuccess) {
            return@withContext DifferentialSyncResult(
                sourceTrackCount = 0,
                trackCountToAdd = 0,
                trackCountToRemove = 0,
                allTracksExist = false,
                canSync = false
            )
        }

        val tracks = tracksResult.getOrNull()!!
        val newTracks = copyWriter.tracksNewOnSpotify(syncedSongIds, tracks)

        DifferentialSyncResult(
            sourceTrackCount = tracks.size,
            trackCountToAdd = newTracks.size,
            trackCountToRemove = 0,
            allTracksExist = newTracks.isEmpty(),
            canSync = true
        )
    }
}