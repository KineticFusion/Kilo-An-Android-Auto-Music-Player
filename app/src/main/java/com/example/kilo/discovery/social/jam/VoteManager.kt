package com.example.kilo.discovery.social.jam

import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.JamSession

class VoteManager {
    fun vote(session: JamSession, trackId: String, delta: Int = 1): JamSession {
        if (session.queue.none { song: SongItemClean -> song.id == trackId || song.videoId == trackId }) return session
        return session.copy(votesByTrack = session.votesByTrack + (trackId to ((session.votesByTrack[trackId] ?: 0) + delta)))
    }
    fun nextByVotes(session: JamSession): List<String> = session.queue
        .sortedByDescending { song: SongItemClean -> session.votesByTrack[song.videoId.ifBlank { song.id }] ?: 0 }
        .map { song: SongItemClean -> song.videoId.ifBlank { song.id } }
}
