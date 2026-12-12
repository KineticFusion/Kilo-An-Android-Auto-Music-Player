package com.example.kilo.auto

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.kilo.companion.SongItemClean
import com.example.kilo.data.remote.jiosaavn.JioSaavnProvider
import com.example.kilo.domain.audio.FlacProviderRegistry
import com.example.kilo.domain.discovery.DiscoveryEngine
import com.example.kilo.playback.NativeAudioEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * KILO v3.8.0 Android Auto 5 Headline Features + 5 QoL Suite:
 * 1. One-Tap "Like & Cache" (Car Finds)
 * 2. Dashboard "Chorus-First" Quick Discover Radio (15s peak-energy previews)
 * 3. Unified Multi-Source Car Hub (Spotify Library, JioSaavn 320k Charts, Local/Navidrome FLAC)
 * 4. One-Tap "Endless Vibe Radio"
 * 5. Instant Offline Failover & Exact Session Resume
 * QoL: Switch Source, Interactive Queue, Gapless Album, Highway Mode (>70 km/h), Clean Swap & Road-Trip Shield.
 */
object KiloAutoEnhancements {
    const val CUSTOM_ACTION_LIKE_AND_CACHE = "com.example.kilo.aa.LIKE_AND_CACHE"
    const val CUSTOM_ACTION_ENDLESS_VIBE_RADIO = "com.example.kilo.aa.ENDLESS_VIBE_RADIO"
    const val CUSTOM_ACTION_SWITCH_SOURCE = "com.example.kilo.aa.SWITCH_SOURCE"

    const val NODE_QUICK_DISCOVER = "aa_v38_quick_discover"
    const val NODE_CAR_FINDS = "aa_v38_car_finds"
    const val NODE_JIOSAAVN_320K = "aa_v38_jiosaavn_320k"
    const val NODE_LOCAL_FLAC = "aa_v38_local_flac"
    const val NODE_UP_NEXT_QUEUE = "aa_v38_up_next_queue"

    private const val PREFS_SESSION = "kilo_aa_session_v38"

    @Volatile
    var highwayModeEnabled: Boolean = false

    @Volatile
    var familyCleanSwapEnabled: Boolean = false

    fun updateHighwaySpeedKmh(speedKmh: Float) {
        if (!highwayModeEnabled) {
            runCatching { NativeAudioEngine.nativeSetHighwayBoostDb(0f) }
            return
        }
        val boostDb = when {
            speedKmh >= 100f -> 4.5f
            speedKmh >= 70f -> 3.0f
            else -> 0f
        }
        runCatching { NativeAudioEngine.nativeSetHighwayBoostDb(boostDb) }
    }

    fun isNetworkOffline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(net) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun persistSessionState(context: Context, mediaId: String, title: String, positionMs: Long) {
        context.getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE).edit()
            .putString("last_media_id", mediaId)
            .putString("last_title", title)
            .putLong("last_position_ms", positionMs.coerceAtLeast(0L))
            .apply()
    }

    fun restoreLastPositionMs(context: Context): Long =
        context.getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE)
            .getLong("last_position_ms", 0L)

    fun saveToCarFinds(context: Context, mediaId: String, title: String, artist: String) {
        val prefs = context.getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet("car_finds_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        existing.add("$mediaId|$title|$artist")
        prefs.edit().putStringSet("car_finds_ids", existing).apply()
    }

    suspend fun loadJioSaavn320kHubItems(): List<MediaItem> = withContext(Dispatchers.IO) {
        JioSaavnProvider.fetchTrendingCharts(limit = 15).map { song ->
            MediaItem.Builder()
                .setMediaId(song.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist("${song.artist} \u00B7 320k")
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .build()
                )
                .build()
        }
    }

    suspend fun resolveAlternateStreamUrl(context: Context, title: String, artist: String): String? =
        FlacProviderRegistry.resolveBestSource(context, title, artist)?.streamUrl

    suspend fun buildEndlessVibeQueue(context: Context, pool: List<SongItemClean>): List<SongItemClean> =
        DiscoveryEngine.rankCandidates(context, pool)

    fun cleanTitleForFamily(song: SongItemClean): String =
        if (familyCleanSwapEnabled && song.isExplicit) "${song.title} (Clean)" else song.title
}
