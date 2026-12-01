package com.example.kilo.androidauto

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Spotify Mix Categories Provider for Android Auto.
 * Fetches and caches: Daily Mix 1-6, Daylist, Discover Weekly, Release Radar,
 * On Repeat, Repeat Rewind, Time Capsule, Mood Mixes, Activity Mixes,
 * Artist Mixes, Genre Mixes, Decade Mixes, Blend.
 */
class SpotifyMixProvider(
    private val spotifyApi: SpotifyApiClient
) {

    interface SpotifyApiClient {
        suspend fun getDailyMixes(): List<SpotifyMix>
        suspend fun getDaylist(): SpotifyMix?
        suspend fun getDiscoverWeekly(): SpotifyMix?
        suspend fun getReleaseRadar(): SpotifyMix?
        suspend fun getOnRepeat(): SpotifyMix?
        suspend fun getRepeatRewind(): SpotifyMix?
        suspend fun getTimeCapsule(): SpotifyMix?
        suspend fun getMoodMixes(): List<SpotifyMix>
        suspend fun getActivityMixes(): List<SpotifyMix>
        suspend fun getArtistMixes(): List<SpotifyMix>
        suspend fun getGenreMixes(): List<SpotifyMix>
        suspend fun getDecadeMixes(): List<SpotifyMix>
        suspend fun getBlend(): SpotifyMix?
    }

    data class SpotifyMix(
        val id: String,
        val name: String,
        val description: String,
        val artworkUrl: String?,
        val trackCount: Int,
        val durationMs: Long,
        val tracks: List<SpotifyTrack> = emptyList()
    )

    data class SpotifyTrack(
        val id: String,
        val name: String,
        val artist: String,
        val album: String,
        val artworkUrl: String?,
        val durationMs: Long,
        val uri: String
    )

    private val cache = ConcurrentHashMap<String, List<MediaItem>>()
    private val cacheTimestamp = ConcurrentHashMap<String, Long>()
    private val CACHE_TTL_MS = 30 * 60 * 1000 // 30 minutes

    /** Get Daily Mix 1-6 as MediaItems */
    suspend fun getDailyMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("daily_mixes") {
            spotifyApi.getDailyMixes().map { mix ->
                toMediaItem(mix, "daily_mix_${mix.id}")
            }
        }
    }

    /** Get Daylist */
    suspend fun getDaylist(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("daylist") {
            spotifyApi.getDaylist()?.let { mix ->
                listOf(toMediaItem(mix, "daylist"))
            } ?: emptyList()
        }
    }

    /** Get Discover Weekly */
    suspend fun getDiscoverWeekly(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("discover_weekly") {
            spotifyApi.getDiscoverWeekly()?.let { mix ->
                listOf(toMediaItem(mix, "discover_weekly"))
            } ?: emptyList()
        }
    }

    /** Get Release Radar */
    suspend fun getReleaseRadar(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("release_radar") {
            spotifyApi.getReleaseRadar()?.let { mix ->
                listOf(toMediaItem(mix, "release_radar"))
            } ?: emptyList()
        }
    }

    /** Get On Repeat */
    suspend fun getOnRepeat(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("on_repeat") {
            spotifyApi.getOnRepeat()?.let { mix ->
                listOf(toMediaItem(mix, "on_repeat"))
            } ?: emptyList()
        }
    }

    /** Get Repeat Rewind */
    suspend fun getRepeatRewind(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("repeat_rewind") {
            spotifyApi.getRepeatRewind()?.let { mix ->
                listOf(toMediaItem(mix, "repeat_rewind"))
            } ?: emptyList()
        }
    }

    /** Get Time Capsule */
    suspend fun getTimeCapsule(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("time_capsule") {
            spotifyApi.getTimeCapsule()?.let { mix ->
                listOf(toMediaItem(mix, "time_capsule"))
            } ?: emptyList()
        }
    }

    /** Get Mood Mixes */
    suspend fun getMoodMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("mood_mixes") {
            spotifyApi.getMoodMixes().map { mix ->
                toMediaItem(mix, "mood_mix_${mix.id}")
            }
        }
    }

    /** Get Activity Mixes */
    suspend fun getActivityMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("activity_mixes") {
            spotifyApi.getActivityMixes().map { mix ->
                toMediaItem(mix, "activity_mix_${mix.id}")
            }
        }
    }

    /** Get Artist Mixes */
    suspend fun getArtistMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("artist_mixes") {
            spotifyApi.getArtistMixes().map { mix ->
                toMediaItem(mix, "artist_mix_${mix.id}")
            }
        }
    }

    /** Get Genre Mixes */
    suspend fun getGenreMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("genre_mixes") {
            spotifyApi.getGenreMixes().map { mix ->
                toMediaItem(mix, "genre_mix_${mix.id}")
            }
        }
    }

    /** Get Decade Mixes */
    suspend fun getDecadeMixes(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("decade_mixes") {
            spotifyApi.getDecadeMixes().map { mix ->
                toMediaItem(mix, "decade_mix_${mix.id}")
            }
        }
    }

    /** Get Blend */
    suspend fun getBlend(): List<MediaItem> = withContext(Dispatchers.IO) {
        getCached("blend") {
            spotifyApi.getBlend()?.let { mix ->
                listOf(toMediaItem(mix, "blend"))
            } ?: emptyList()
        }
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

    private fun toMediaItem(mix: SpotifyMix, mediaId: String): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(mix.name)
            .setSubtitle(mix.description)
            .setIsBrowsable(true)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
            .setFolderType(2)  // MediaMetadata.FOLDER_TYPE_GRID
            .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

        mix.artworkUrl?.let { url ->
            runCatching { Uri.parse(url) }.getOrNull()?.let { metadata.setArtworkUri(it) }
        }

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata.build())
            .build()
    }

    /** Convert mix tracks to playable MediaItems */
    fun mixTracksToMediaItems(mix: SpotifyMix): List<MediaItem> = mix.tracks.map { track ->
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.name)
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

        MediaItem.Builder()
            .setMediaId(track.id)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    fun clearCache() {
        cache.clear()
        cacheTimestamp.clear()
    }
}