package com.example.kilo.playlistcopy

import com.example.kilo.companion.SongItemClean
import com.example.kilo.spotify.models.SpotifyPlaylist

/**
 * Represents a track that needs to be copied to a destination playlist.
 * Used in the differential sync process to determine what to transfer.
 */
data class CopyTrack(
    val songId: String,
    val metadata: SongItemClean? = null,
    val isLocalFile: Boolean = false,
) {
    constructor(songId: String) : this(songId, null)
}

/**
 * Represents the source track URI for resolution.
 */
data class SourceTrackUri(
    val uri: String,
    val songId: String = uri.substringAfterLast(":"),
    val displayName: String = ""
)

/**
 * A plan for copying tracks from Spotify to a destination playlist.
 * Contains the full set of tracks and their sync state.
 */
data class SpotifyCopyPlan(
    val spotifyId: String,
    val name: String,
    val thumbnailUrl: String?,
    val remoteCount: Int,
    val tracks: List<CopyTrack>,
    val existingCopyId: String?,
    val syncedSongIds: Set<String>? = null,
)

/**
 * Result of a write operation (adding/removing tracks).
 */
data class SpotifyCopyWriteResult(
    val snapshotId: String? = null,
    val addedCount: Int = 0,
    val removedCount: Int = 0,
    val addedSongIds: List<String> = emptyList(),
    val success: Boolean = true,
    val error: String? = null,
)

/**
 * Source information for a playlist copy operation.
 */
sealed interface PlaylistCopySource {
    val name: String
}

/**
 * A Spotify playlist source.
 */
data class SpotifyPlaylistSource(
    val playlistId: String,
    override val name: String,
    val playlistUri: String,
    val accessToken: String,
    val tracks: List<CopyTrack>,
    val playlist: SpotifyPlaylist? = null,
) : PlaylistCopySource

/**
 * Represents the sync state of a playlist copy operation.
 */
enum class SyncState {
    IDLE,      // No operation in progress
    READING,   // Reading source playlist tracks
    MATCHING,  // Matching available vs unavailable tracks
    WRITING,   // Writing differences to destination
    COMPLETE,  // Sync completed successfully
    ERROR      // Sync failed with an error
}

/**
 * Result of the differential sync process.
 */
data class DifferentialSyncResult(
    val sourceTrackCount: Int,
    val trackCountToAdd: Int,
    val trackCountToRemove: Int,
    val allTracksExist: Boolean,
    val canSync: Boolean,
) {
    val isAlreadyInSync: Boolean
        get() = trackCountToAdd == 0 && trackCountToRemove == 0
}