package com.example.kilo.models

import androidx.compose.ui.graphics.Color
import com.example.kilo.companion.SongItemClean

// ───────────────────────── SHARED DATA MODELS ─────────────────────────

data class HomeShelf(val title: String, val songs: List<SongItemClean>, val isList: Boolean)

data class ArtistItem(
    val id: String,
    val name: String,
    val subtitle: String,
    val coverUrl: String
)

data class HomeShelfOption(
    val id: String,
    val title: String,
    val icon: String,
    val enabledByDefault: Boolean = true
)

data class SavedPlaylist(
    val id: String,
    val name: String,
    val songs: List<SongItemClean>,
    val description: String = "",
    val coverUrl: String = "",
    val source: String = "custom",
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class SearchedPlaylistBulkAction {
    DOWNLOAD_ALL,
    LIKE_ALL,
    DONT_RECOMMEND_ALL
}

data class VideoStreamInfo(
    val videoUrl: String,
    val audioUrl: String?,
    val userAgent: String,
    val dashManifestUrl: String? = null,
    val requestHeaders: Map<String, String> = emptyMap()
)

data class DownloadTaskState(
    val song: SongItemClean,
    val progress: Float? = null
)

data class UserProfileAccount(
    val id: String,
    val name: String,
    val profileImage: String,
    val cookie: String,
    val favoriteGenre: String
)

data class SpotifyPlaylistDetail(
    val id: String,
    val name: String,
    val coverUrl: String,
    val tracks: List<SongItemClean>
)