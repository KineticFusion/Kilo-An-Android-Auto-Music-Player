package com.example.kilo.karaoke

import java.io.File

/**
 * Shared data models for karaoke functionality.
 */

data class KaraokeSong(
    val id: String,
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUri: String? = null,
    val audioFile: File? = null,
    val lyrics: List<LyricLine>? = null,
    val durationMs: Long = 0
)

data class LyricLine(
    val text: String,
    val timeMs: Long,
    val endMs: Long,
    val words: List<LyricWord> = emptyList()
) {
    val hasWords: Boolean get() = words.isNotEmpty()
}

data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

/**
 * Karaoke recording metadata.
 */
data class KaraokeRecording(
    val id: Long,
    val uri: android.net.Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateAdded: Long,
    val filePath: String,
    val displayName: String
) {
    fun getDurationFormatted(): String {
        val minutes = durationMs / 60000
        val seconds = (durationMs % 60000) / 1000
        return String.format(java.util.Locale.getDefault(), "%d:%02d", minutes, seconds)
    }

    fun getDateFormatted(): String {
        return java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault()).format(java.util.Date(dateAdded))
    }
}