package com.example.kilo.discovery.social.jam

import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.JamSession

class CollaborativeQueue {
    fun add(session: JamSession, song: SongItemClean): JamSession {
        val key = song.videoId.ifBlank { song.id }
        return if (session.queue.any { s: SongItemClean -> s.videoId.ifBlank { s.id } == key }) session
        else session.copy(queue = session.queue + song)
    }
    fun remove(session: JamSession, trackId: String): JamSession = session.copy(queue = session.queue.filterNot { s: SongItemClean -> s.id == trackId || s.videoId == trackId })
}
