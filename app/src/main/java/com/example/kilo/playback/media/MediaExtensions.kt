package com.example.kilo.playback.media

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.kilo.LosslessSource
import com.example.kilo.MediaItemCache
import com.example.kilo.PlaybackMetrics
import com.example.kilo.PlaybackRepository
import com.example.kilo.companion.SongItemClean
import com.example.kilo.YtRepo

/**
 * Extension functions for MediaItem to convert to SongItemClean and vice versa.
 * Separated from VybeMediaService to avoid circular dependencies and allow use in crossfade module.
 */
@androidx.media3.common.util.UnstableApi
fun SongItemClean.toMediaItem(): MediaItem {
    val vid = videoId.ifEmpty { id }
    val localDirectUri = audioUrl.takeIf { it.startsWith("content://") || it.startsWith("file://") }
    LosslessSource.register(this, vid)
    PlaybackRepository.remember(this)
    val fingerprint = listOf(title, artist, album, durationMs.toString(), coverUrl, localDirectUri.orEmpty()).joinToString("\u001f")
    PlaybackRepository.mediaItem(vid, fingerprint)?.let { return it }
    val item = MediaItemCache.getOrCreate(vid, fingerprint) {
        PlaybackMetrics.onMediaItemCreated(vid)
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setDurationMs(durationMs)
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(autoBrowseStyleExtras(isBrowsable = false))
        if (coverUrl.isNotEmpty()) {
            runCatching { Uri.parse(coverUrl) }.getOrNull()?.let { meta.setArtworkUri(it) }
        }
        MediaItem.Builder()
            .setMediaId(vid)
            .setUri(localDirectUri?.let(Uri::parse) ?: com.example.kilo.playback.engine.CanonicalMediaUri.forTrack(vid))
            .setMediaMetadata(meta.build())
            .build()
    }
    PlaybackRepository.rememberMediaItem(vid, fingerprint, item)
    return item
}

private fun autoBrowseStyleExtras(isBrowsable: Boolean): Bundle = Bundle().apply {
    putInt("androidx.media3.common.description.extras.content.style.browsable", if (isBrowsable) 1 else 0)
    putInt("androidx.media3.common.description.extras.content.style.playable", 1)
}

fun MediaItem.toSong(idx: Int = 0): SongItemClean {
    val md = mediaMetadata
    val isRadio = mediaId.startsWith("radio:")
    val title = md.title?.toString() ?: "Unknown"
    val artist = md.artist?.toString() ?: "Unknown"
    return SongItemClean(
        id = mediaId,
        videoId = mediaId.takeUnless { isRadio }.orEmpty(),
        title = title,
        artist = artist,
        album = if (isRadio) "Internet Radio" else md.albumTitle?.toString() ?: "YouTube Music",
        coverUrl = md.artworkUri?.toString().orEmpty(),
        audioUrl = if (isRadio) localConfiguration?.uri?.toString().orEmpty() else "",
        themeColor = YtRepo.paletteColors[idx % YtRepo.paletteColors.size],
        durationMs = md.durationMs ?: 210000L
    )
}