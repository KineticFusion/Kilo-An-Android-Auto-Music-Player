package com.example.kilo.companion

/**
 * Clean, minimal song representation used across recommendation engines and UI.
 * This is the canonical data model for track metadata in KILO.
 *
 * Color is stored as ARGB Int to avoid Compose dependency in core-companion module.
 * Use Color(value) in Compose code to convert.
 */
data class SongItemClean(
    val id: String,
    val videoId: String = "",
    val playlistId: String = "",
    val albumBrowseId: String = "",
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String,
    val audioUrl: String = "",
    val themeColor: Long = 0xFFFF7043,
    val durationMs: Long = 215000L,
    val codecInfo: String = "AAC • 44.1 kHz • 256 kbps • Stereo",
    val isDownloaded: Boolean = false,
    val isExplicit: Boolean = false,
    /** Optional source identity used only when a lyrics provider supplies a Spotify track ID. */
    val spotifyTrackId: String = "",
    /** Track-language evidence when the catalog provider includes it. */
    val languageCode: String = "",
    // Spotify-specific fields
    val source: String = "",
    val uri: String = "",
    val spotifyUri: String = "",
    val spotifyId: String = "",
    val isAlbum: Boolean = false,
    val isArtist: Boolean = false,
    val isPlaylist: Boolean = false,
    // Discovery/companion fields
    val genre: String = "",
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val isNewDiscovered: Boolean = false
) {
    val duration: Long
        get() = durationMs
}