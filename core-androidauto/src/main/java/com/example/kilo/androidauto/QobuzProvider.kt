package com.example.kilo.androidauto

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Qobuz/FLAC Provider for Android Auto via QBDX.
 * Supports lossless streaming (FLAC 16-bit/44.1kHz up to 24-bit/192kHz).
 * Categories: Hi-Res, Masters, Albums, Playlists.
 */
class QobuzProvider(
    private val qobuzApi: QobuzApiClient
) {

    interface QobuzApiClient {
        suspend fun authenticate(): Boolean
        suspend fun getHiResAlbums(): List<QobuzAlbum>
        suspend fun getMastersAlbums(): List<QobuzAlbum>
        suspend fun getAlbums(): List<QobuzAlbum>
        suspend fun getPlaylists(): List<QobuzPlaylist>
        suspend fun getAlbumTracks(albumId: String): List<QobuzTrack>
        suspend fun getPlaylistTracks(playlistId: String): List<QobuzTrack>
        suspend fun getStreamUrl(trackId: String, formatId: Int): String // formatId: 5=FLAC, 6=Hi-Res FLAC, 7=Hi-Res 24-bit
    }

    data class QobuzAlbum(
        val id: String,
        val title: String,
        val artist: String,
        val artworkUrl: String?,
        val releaseDate: String,
        val tracksCount: Int,
        val durationMs: Long,
        val format: String, // "FLAC", "Hi-Res", "Master"
        val sampleRate: Int,
        val bitDepth: Int
    )

    data class QobuzPlaylist(
        val id: String,
        val title: String,
        val description: String,
        val artworkUrl: String?,
        val tracksCount: Int,
        val durationMs: Long,
        val isPublic: Boolean
    )

    data class QobuzTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val artworkUrl: String?,
        val durationMs: Long,
        val trackNumber: Int,
        val format: String,
        val sampleRate: Int,
        val bitDepth: Int,
        val streamUrl: String?
    )

    // Format IDs for Qobuz streaming
    companion object {
        const val FORMAT_MP3_320 = 1
        const val FORMAT_FLAC_16_44 = 5      // FLAC 16-bit/44.1kHz
        const val FORMAT_HIRES_FLAC_24_96 = 6 // Hi-Res FLAC 24-bit/96kHz
        const val FORMAT_HIRES_FLAC_24_192 = 7 // Hi-Res FLAC 24-bit/192kHz
        const val FORMAT_MASTER = 27          // Master quality (MQA/FLAC)
    }

    private val cache = ConcurrentHashMap<String, List<MediaItem>>()
    private val cacheTimestamp = ConcurrentHashMap<String, Long>()
    private val CACHE_TTL_MS = 60 * 60 * 1000 // 1 hour

    /** Get Hi-Res albums */
    suspend fun getHiRes(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("qobuz_hires") {
            qobuzApi.getHiResAlbums().map { album ->
                toAlbumMediaItem(album, "qobuz_hires_${album.id}")
            }
        }
    }

    /** Get Masters albums */
    suspend fun getMasters(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("qobuz_masters") {
            qobuzApi.getMastersAlbums().map { album ->
                toAlbumMediaItem(album, "qobuz_masters_${album.id}")
            }
        }
    }

    /** Get all albums */
    suspend fun getAlbums(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("qobuz_albums") {
            qobuzApi.getAlbums().map { album ->
                toAlbumMediaItem(album, "qobuz_album_${album.id}")
            }
        }
    }

    /** Get playlists */
    suspend fun getPlaylists(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("qobuz_playlists") {
            qobuzApi.getPlaylists().map { playlist ->
                toPlaylistMediaItem(playlist, "qobuz_playlist_${playlist.id}")
            }
        }
    }

    /** Get tracks for an album */
    suspend fun getAlbumTracks(albumId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val cacheKey = "qobuz_album_tracks_$albumId"
        getCached(cacheKey) {
            qobuzApi.getAlbumTracks(albumId).map { track ->
                toTrackMediaItem(track, "qobuz_track_${track.id}")
            }
        }
    }

    /** Get tracks for a playlist */
    suspend fun getPlaylistTracks(playlistId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val cacheKey = "qobuz_playlist_tracks_$playlistId"
        getCached(cacheKey) {
            qobuzApi.getPlaylistTracks(playlistId).map { track ->
                toTrackMediaItem(track, "qobuz_track_${track.id}")
            }
        }
    }

    /** Get stream URL for a track (FLAC/Hi-Res) */
    suspend fun getStreamUrl(trackId: String, formatId: Int = FORMAT_FLAC_16_44): String? = withContext(Dispatchers.IO) {
        qobuzApi.getStreamUrl(trackId, formatId)
    }

    /** Get best available quality format for a track */
    suspend fun getBestQualityStreamUrl(trackId: String): String? = withContext(Dispatchers.IO) {
        // Try Master first, then Hi-Res 24/192, then Hi-Res 24/96, then FLAC 16/44
        val formats = listOf(FORMAT_MASTER, FORMAT_HIRES_FLAC_24_192, FORMAT_HIRES_FLAC_24_96, FORMAT_FLAC_16_44)
        for (format in formats) {
            val url = qobuzApi.getStreamUrl(trackId, format)
            if (url != null && url.isNotBlank()) return@withContext url
        }
        return@withContext null
    }

    private suspend fun getCached(key: String, fetch: suspend () -> List<MediaItem>): List<MediaItem> {
        val now = System.currentTimeMillis()
        val cached = cache[key]
        val timestamp = cacheTimestamp[key] ?: 0

        if (cached != null && now - timestamp < CACHE_TTL_MS) {
            return cached
        }

        val fresh = fetch()
        cache[key] = fresh
        cacheTimestamp[key] = now
        return fresh
    }

    private fun toAlbumMediaItem(album: QobuzAlbum, mediaId: String): MediaItem {
        val subtitle = "${album.artist} • ${album.tracksCount} tracks • ${formatQuality(album)}"
        val metadata = MediaMetadata.Builder()
            .setTitle(album.title)
            .setSubtitle(subtitle)
            .setArtist(album.artist)
            .setIsBrowsable(true)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
            .setFolderType(2)  // MediaMetadata.FOLDER_TYPE_GRID
            .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

        album.artworkUrl?.let { url ->
            runCatching { Uri.parse(url) }.getOrNull()?.let { metadata.setArtworkUri(it) }
        }

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata.build())
            .build()
    }

    private fun toPlaylistMediaItem(playlist: QobuzPlaylist, mediaId: String): MediaItem {
        val subtitle = "${playlist.tracksCount} tracks • ${formatDuration(playlist.durationMs)}"
        val metadata = MediaMetadata.Builder()
            .setTitle(playlist.title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
            .setFolderType(2)  // MediaMetadata.FOLDER_TYPE_GRID
            .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

        playlist.artworkUrl?.let { url ->
            runCatching { Uri.parse(url) }.getOrNull()?.let { metadata.setArtworkUri(it) }
        }

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata.build())
            .build()
    }

    private fun toTrackMediaItem(track: QobuzTrack, mediaId: String): MediaItem {
        val qualityLabel = when {
            track.sampleRate >= 192000 -> "24-bit/192kHz"
            track.sampleRate >= 96000 -> "24-bit/96kHz"
            track.sampleRate >= 48000 -> "24-bit/48kHz"
            else -> "16-bit/44.1kHz"
        }

        val subtitle = "${track.artist} • ${qualityLabel} ${track.format}"
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setSubtitle(subtitle)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setDurationMs(track.durationMs)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(AndroidAutoUiModule.styleExtras(false, AndroidAutoUiModule.STYLE_LIST))

        track.artworkUrl?.let { url ->
            runCatching { Uri.parse(url) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
        }

        // Store stream URL in custom metadata for playback
        track.streamUrl?.let { url ->
            val currentExtras = metadataBuilder.build().extras
            val extras = Bundle(currentExtras ?: Bundle())
            extras.putString("qobuz_stream_url", url)
            extras.putInt("qobuz_format", when {
                track.sampleRate >= 192000 -> FORMAT_HIRES_FLAC_24_192
                track.sampleRate >= 96000 -> FORMAT_HIRES_FLAC_24_96
                else -> FORMAT_FLAC_16_44
            })
            metadataBuilder.setExtras(extras)
        }

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun formatQuality(album: QobuzAlbum): String {
        return when {
            album.sampleRate >= 192000 -> "24-bit/192kHz ${album.format}"
            album.sampleRate >= 96000 -> "24-bit/96kHz ${album.format}"
            album.sampleRate >= 48000 -> "24-bit/48kHz ${album.format}"
            else -> "16-bit/44.1kHz ${album.format}"
        }
    }

    private fun formatDuration(ms: Long): String {
        val minutes = ms / 60000
        val hours = minutes / 60
        return if (hours > 0) "${hours}h ${minutes % 60}m" else "${minutes}m"
    }

    fun clearCache() {
        cache.clear()
        cacheTimestamp.clear()
    }
}