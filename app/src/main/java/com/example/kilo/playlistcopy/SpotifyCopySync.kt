package com.example.kilo.playlistcopy

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Performs background sync operations for playlist copies.
 * Runs sync operations in the background with periodic updates.
 */
class SpotifyCopySync(
    private val context: Context,
    private val copier: PlaylistCopier,
    private val snapshots: SpotifyCopySnapshots
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    private val _pendingSyncs = MutableStateFlow<List<PendingSync>>(emptyList())
    val pendingSyncs: StateFlow<List<PendingSync>> = _pendingSyncs

    /**
     * Schedules a sync operation to run in the background.
     */
    fun scheduleSync(
        sourcePlaylistId: String,
        destinationPlaylistId: String,
        forceFullSync: Boolean = false
    ) {
        val pending = PendingSync(
            sourcePlaylistId = sourcePlaylistId,
            destinationPlaylistId = destinationPlaylistId,
            scheduledAt = System.currentTimeMillis(),
            forceFullSync = forceFullSync
        )

        _pendingSyncs.update { it + pending }
    }

    /**
     * Starts processing pending sync operations.
     */
    fun startProcessing() {
        scope.launch {
            _isSyncing.value = true
            processPending()
            _isSyncing.value = false
        }
    }

    /**
     * Cancels all pending sync operations.
     */
    fun cancelPending() {
        _pendingSyncs.value = emptyList()
    }

    private suspend fun processPending() {
        val pending = _pendingSyncs.value.toList()
        for (item in pending) {
            processSync(item)
        }
        _pendingSyncs.value = emptyList()
    }

    private suspend fun processSync(sync: PendingSync) = withContext(Dispatchers.IO) {
        try {
            // Load existing synced song IDs for differential sync
            val syncedSongIds = when {
                sync.forceFullSync -> null // Force full sync, ignore existing snapshot
                else -> snapshots.loadSyncedSongIds(sync.destinationPlaylistId) ?: emptySet()
            }

            val result = copier.copyPlaylist(
                sourcePlaylistId = sync.sourcePlaylistId,
                destinationPlaylistId = sync.destinationPlaylistId,
                syncedSongIds = syncedSongIds,
                forceFullSync = sync.forceFullSync
            )

            if (result.success) {
                // Update snapshot with newly added song IDs from the copy
                val newSongIds = result.addedSongIds.toSet()
                if (newSongIds.isNotEmpty()) {
                    val updatedSnapshot = syncedSongIds?.plus(newSongIds) ?: newSongIds
                    snapshots.saveSyncedSongIds(sync.destinationPlaylistId, updatedSnapshot)
                } else if (sync.forceFullSync) {
                    // For full sync, reload the snapshot from the destination
                    val reloadedSnapshot = snapshots.loadSyncedSongIds(sync.destinationPlaylistId)
                        ?: syncedSongIds
                    if (reloadedSnapshot != null) {
                        snapshots.saveSyncedSongIds(sync.destinationPlaylistId, reloadedSnapshot)
                    }
                }
            }
        } catch (e: Exception) {
            // Log error but continue processing other syncs
            android.util.Log.e("SpotifyCopySync", "Sync failed for ${sync.sourcePlaylistId}", e)
        }
    }

    /**
     * Clears all sync state.
     */
    fun clear() {
        _isSyncing.value = false
        _pendingSyncs.value = emptyList()
    }

    /**
     * Represents a pending sync operation.
     */
    data class PendingSync(
        val sourcePlaylistId: String,
        val destinationPlaylistId: String,
        val scheduledAt: Long,
        val forceFullSync: Boolean = false
    )
}

/**
 * Extension property for mutable state updates.
 */
private val <T> StateFlow<T>.value: T
    get() = value

private fun <T> MutableStateFlow<T>.update(transform: (T) -> T) {
    value = transform(value)
}