package com.example.kilo.playlistcopy

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Persists snapshot state for differential sync operations.
 * Tracks which songs have already been synced to a destination playlist.
 */
class SpotifyCopySnapshots(
    private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("playlist_copy_snapshots", Context.MODE_PRIVATE)

    /**
     * Loads the synced song IDs for a destination playlist.
     */
    fun loadSyncedSongIds(destinationPlaylistId: String): Set<String>? {
        val jsonString = prefs.getString("synced_${destinationPlaylistId}", null) ?: return null
        return try {
            val snapshot = json.decodeFromString(Snapshot.serializer(), jsonString)
            snapshot.songIds.toSet()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Saves the synced song IDs for a destination playlist.
     */
    fun saveSyncedSongIds(destinationPlaylistId: String, songIds: Set<String>) {
        val snapshot = Snapshot(songIds.toList())
        val json = json.encodeToString(Snapshot.serializer(), snapshot)
        prefs.edit()
            .putString("synced_${destinationPlaylistId}", json)
            .apply()
    }

    /**
     * Clears the synced song IDs for a playlist.
     */
    fun clearSyncedSongIds(destinationPlaylistId: String) {
        prefs.edit()
            .remove("synced_${destinationPlaylistId}")
            .apply()
    }

    /**
     * Gets or creates a sync record for a destination playlist.
     */
    fun getOrCreateSyncRecord(destinationPlaylistId: String): PlaylistCopySync {
        loadSyncedSongIds(destinationPlaylistId)?.let { ids ->
            return PlaylistCopySync(
                destinationPlaylistId = destinationPlaylistId,
                syncedSongIds = ids,
                lastSyncAt = System.currentTimeMillis()
            )
        }

        return PlaylistCopySync(
            destinationPlaylistId = destinationPlaylistId,
            syncedSongIds = emptySet(),
            lastSyncAt = 0
        )
    }

    /**
     * Updates the sync record after a successful sync operation.
     */
    fun updateSyncRecord(sync: PlaylistCopySync) {
        saveSyncedSongIds(sync.destinationPlaylistId, sync.syncedSongIds)
    }

    /**
     * Clears all snapshot data.
     */
    fun clearAll() {
        prefs.edit().clear().apply()
    }

    @Serializable
    private data class Snapshot(
        val songIds: List<String> = emptyList(),
        val syncedAt: Long = System.currentTimeMillis()
    )
}

/**
 * Represents the sync state for a playlist copy operation.
 */
data class PlaylistCopySync(
    val destinationPlaylistId: String,
    val syncedSongIds: Set<String>,
    val lastSyncAt: Long
) {
    /**
     * Adds song IDs to the synced set.
     */
    fun withAdded(ids: Set<String>): PlaylistCopySync = copy(
        syncedSongIds = syncedSongIds + ids,
        lastSyncAt = System.currentTimeMillis()
    )

    /**
     * Removes song IDs from the synced set.
     */
    fun withRemoved(ids: Set<String>): PlaylistCopySync = copy(
        syncedSongIds = syncedSongIds - ids,
        lastSyncAt = System.currentTimeMillis()
    )
}