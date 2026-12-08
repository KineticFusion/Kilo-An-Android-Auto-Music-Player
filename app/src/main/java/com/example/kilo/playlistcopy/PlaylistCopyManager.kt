package com.example.kilo.playlistcopy

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages the state and lifecycle of playlist copy operations.
 * Uses StateFlow for reactive state management.
 */
class PlaylistCopyManager(
    private val context: Context
) {

    private val _syncState = MutableStateFlow(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = _syncState

    private val _progress = MutableStateFlow(0)
    val progress: StateFlow<Int> = _progress

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _currentPlaylist = MutableStateFlow<PlaylistCopySource?>(null)
    val currentPlaylist: StateFlow<PlaylistCopySource?> = _currentPlaylist

    /**
     * Starts a playlist copy operation.
     */
    fun startCopy(sourceId: String, destinationId: String? = null) {
        _syncState.value = SyncState.READING
        _progress.value = 10
        // Implementation would integrate with actual reader/writer
    }

    /**
     * Cancels the current copy operation.
     */
    fun cancelCopy() {
        _syncState.value = SyncState.IDLE
        _progress.value = 0
    }

    /**
     * Resets the manager to initial state.
     */
    fun reset() {
        _syncState.value = SyncState.IDLE
        _progress.value = 0
        _error.value = null
        _currentPlaylist.value = null
    }

    /**
     * Internal methods for state updates called by other components.
     */
    internal fun updateState(newState: SyncState) {
        _syncState.update { newState }
    }

    internal fun updateProgress(progress: Int) {
        _progress.value = progress
    }

    internal fun setError(message: String?) {
        _error.value = message
    }

    internal fun setCurrentPlaylist(source: PlaylistCopySource?) {
        _currentPlaylist.value = source
    }
}