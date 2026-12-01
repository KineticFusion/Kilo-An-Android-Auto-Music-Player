package com.example.kilo.qol

import com.example.kilo.companion.SongItemClean

/** Instant Queue Management (PRD Phase 4 QoL #3). Pure, immutable list ops on the queue. */
object QueueOps {

    /** Swipe-to-remove. */
    fun removeAt(queue: List<SongItemClean>, index: Int): List<SongItemClean> =
        if (index in queue.indices) queue.toMutableList().apply { removeAt(index) } else queue

    /** Drag-to-reorder. */
    fun reorder(queue: List<SongItemClean>, from: Int, to: Int): List<SongItemClean> {
        if (from !in queue.indices) return queue
        val dest = to.coerceIn(0, queue.lastIndex)
        if (from == dest) return queue
        val list = queue.toMutableList()
        val item = list.removeAt(from)
        list.add(dest, item)
        return list
    }

    /** "Play Next": insert [song] right after [currentIndex]. */
    fun playNext(queue: List<SongItemClean>, currentIndex: Int, song: SongItemClean): List<SongItemClean> {
        val list = queue.toMutableList()
        val insertAt = (currentIndex + 1).coerceIn(0, list.size)
        list.add(insertAt, song)
        return list
    }

    /** "Add to End". */
    fun addToEnd(queue: List<SongItemClean>, song: SongItemClean): List<SongItemClean> = queue + song

    /** "Clear Upcoming": keep currently playing, drop everything after. */
    fun clearUpcoming(queue: List<SongItemClean>, currentIndex: Int): List<SongItemClean> =
        queue.take((currentIndex + 1).coerceIn(0, queue.size))

    /** "Save Current Queue as Playlist". */
    data class PlaylistSave(val name: String, val songs: List<SongItemClean>)
    fun saveCurrentQueueAsPlaylist(name: String, queue: List<SongItemClean>): PlaylistSave =
        PlaylistSave(name.ifBlank { "Queue" }, queue)
}
