package com.example.kilo.djmode

import kotlinx.serialization.Serializable

/**
 * DJ Track model for DJ mode queue and playlist management.
 * Contains minimal metadata needed for DJ mode operations.
 */
@Serializable
data class DjTrack(
    val id: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val coverUrl: String = "",
    val durationMs: Long = 0,
    val bpm: Float = 0f,
    val key: String = "",
    val energy: Float = 0f,
    val isExplicit: Boolean = false,
    val videoId: String = "",
    val uri: String = "",
    val songTraits: SongTraits? = null,
) {
    val duration: Long
        get() = durationMs

    companion object {
        fun fromSongTraits(id: String, traits: SongTraits): DjTrack {
            return DjTrack(
                id = id,
                title = "",
                artist = "",
                album = "",
                coverUrl = "",
                durationMs = traits.durationMs,
                bpm = traits.bpm,
                key = traits.key,
                energy = traits.energy,
                videoId = id,
                uri = "",
                songTraits = traits
            )
        }
    }
}
