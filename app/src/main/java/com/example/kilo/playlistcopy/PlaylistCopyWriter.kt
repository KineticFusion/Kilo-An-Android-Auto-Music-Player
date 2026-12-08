package com.example.kilo.playlistcopy

import com.example.kilo.spotify.SpotifyPlaylist
import com.example.kilo.spotify.net.SpotifyPlaylistMutationApi
import com.example.kilo.spotify.net.getOrThrow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes track changes to a Spotify playlist using differential sync.
 * Only writes the tracks that are new on Spotify (not already synced).
 */
class PlaylistCopyWriter(
    private val mutationApi: SpotifyPlaylistMutationApi
) {

    /**
     * Filters tracks to only return those that are new on Spotify.
     * If syncedSongIds is null or empty, returns all tracks (initial sync).
     * Otherwise, returns tracks whose songId is not in the syncedSongIds set.
     */
    fun tracksNewOnSpotify(
        syncedSongIds: Set<String>?,
        tracks: List<CopyTrack>,
    ): List<CopyTrack> = if (syncedSongIds == null || syncedSongIds.isEmpty()) {
        tracks
    } else {
        tracks.filter { it.songId !in syncedSongIds }
    }

    /**
     * Creates a new playlist on Spotify.
     */
    suspend fun createPlaylist(
        name: String,
        isPublic: Boolean = false,
        description: String = ""
    ): SpotifyPlaylist? = withContext(Dispatchers.IO) {
        val result = mutationApi.createPlaylist(name, isPublic, false, description)
        result.getOrThrow()
    }

    /**
     * Writes a batch of tracks to a playlist.
     * Returns the snapshot ID and count of added tracks.
     */
    suspend fun writeTracks(
        destinationUri: String,
        trackUris: List<String>,
        existingSnapshotId: String? = null
    ): SpotifyCopyWriteResult = withContext(Dispatchers.IO) {
        if (trackUris.isEmpty()) {
            return@withContext SpotifyCopyWriteResult(addedCount = 0, success = true)
        }

        val result = mutationApi.addTracksToPlaylist(
            playlistUri = destinationUri,
            trackUris = trackUris,
            position = null
        )

        try {
            val addedResult = result.getOrThrow()
            SpotifyCopyWriteResult(
                snapshotId = addedResult.snapshotId,
                addedCount = trackUris.size,
                success = true
            )
        } catch (e: Exception) {
            SpotifyCopyWriteResult(success = false, error = e.message, addedCount = 0)
        }
    }

    /**
     * Removes tracks from a playlist.
     */
    suspend fun removeTracks(
        destinationUri: String,
        trackUris: List<String>
    ): SpotifyCopyWriteResult = withContext(Dispatchers.IO) {
        if (trackUris.isEmpty()) {
            return@withContext SpotifyCopyWriteResult(removedCount = 0, success = true)
        }

        val result = mutationApi.removeTracksFromPlaylist(
            playlistUri = destinationUri,
            trackUris = trackUris
        )

        try {
            val removedResult = result.getOrThrow()
            SpotifyCopyWriteResult(
                snapshotId = removedResult.snapshotId,
                removedCount = trackUris.size,
                success = true
            )
        } catch (e: Exception) {
            SpotifyCopyWriteResult(success = false, error = e.message, removedCount = 0)
        }
    }

    /**
     * Performs a differential sync of tracks to a playlist.
     * Only adds tracks that haven't been synced yet.
     * Returns the added track song IDs for snapshot updates.
     */
    suspend fun differentialSync(
        destinationUri: String,
        plan: SpotifyCopyPlan,
        trackUriResolver: (CopyTrack) -> String? = { null },
    ): SpotifyCopyWriteResult = withContext(Dispatchers.IO) {
        val newTracks = tracksNewOnSpotify(plan.syncedSongIds, plan.tracks)

        if (newTracks.isEmpty()) {
            return@withContext SpotifyCopyWriteResult(
                snapshotId = plan.existingCopyId,
                addedCount = 0,
                addedSongIds = emptyList(),
                success = true,
                error = "No new tracks to sync"
            )
        }

        // Create a mapping of track to URI
        val trackUriPairs = newTracks
            .mapNotNull { track ->
                val uri = trackUriResolver(track)
                if (uri != null && uri.isNotBlank()) {
                    track to uri
                } else {
                    null
                }
            }

        if (trackUriPairs.isEmpty()) {
            return@withContext SpotifyCopyWriteResult(
                addedCount = 0,
                addedSongIds = emptyList(),
                success = true,
                error = "No valid track URIs to add"
            )
        }

        val addedTracks = trackUriPairs.map { it.first }
        val trackUris = trackUriPairs.map { it.second }

        val result = writeTracks(destinationUri, trackUris, plan.existingCopyId)

        SpotifyCopyWriteResult(
            snapshotId = result.snapshotId,
            addedCount = result.addedCount,
            addedSongIds = addedTracks.map { it.songId },
            success = result.success,
            error = result.error
        )
    }

    /**
     * Updates the snapshot ID after a successful sync.
     */
    suspend fun updateSnapshotId(destinationUri: String): String? = withContext(Dispatchers.IO) {
        // In a real implementation, this would fetch the latest snapshot
        // For now, we just return null as the snapshot is returned from write operations
        null
    }
}