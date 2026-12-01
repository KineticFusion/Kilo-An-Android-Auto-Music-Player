package com.example.kilo.androidauto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaLibraryService
import kotlin.math.min
import java.util.concurrent.ConcurrentHashMap

/**
 * Android Auto Icon-Based Tile Dashboard (4-tab layout).
 * Tabs: Home, Search, Radio, Library
 * Each tab renders as an icon-based grid with crisp artwork and metadata.
 */
object AndroidAutoTileDashboard {

    /** Tab identifiers matching Android Auto navigation */
    enum class Tab(val id: String, val title: String, val iconRes: Int, val contentStyle: Int) {
        HOME("tab_home", "Home", android.R.drawable.ic_menu_agenda, AndroidAutoUiModule.STYLE_GRID),
        SEARCH("tab_search", "Search", android.R.drawable.ic_menu_search, AndroidAutoUiModule.STYLE_GRID),
        RADIO("tab_radio", "Radio", android.R.drawable.ic_media_play, AndroidAutoUiModule.STYLE_GRID),
        LIBRARY("tab_library", "Library", android.R.drawable.ic_menu_view, AndroidAutoUiModule.STYLE_GRID)
    }

    /** Section types for grid tiles */
    enum class SectionType(
        val id: String,
        val title: String,
        val iconName: String,
        val style: Int = AndroidAutoUiModule.STYLE_GRID
    ) {
        // Home sections
        CONTINUE_LISTENING("continue", "Continue Listening", "history"),
        LIKED_SONGS("liked", "Liked Songs", "favorite"),
        PLAYLISTS("playlists", "Playlists", "queue_music"),
        DOWNLOADS("downloads", "Downloads", "cloud_off"),
        MOOD_HUB("mood", "Mood Hub", "palette"),
        RECENT_ACTIVITY("recent", "Recent", "history"),

        // Radio sections
        ARTIST_RADIO("artist_radio", "Artist Radio", "radio"),
        MOOD_RADIO("mood_radio", "Mood Radio", "radio"),
        DISCOVERY_RADIO("discovery_radio", "Discovery Radio", "explore"),
        HIDDEN_GEMS_RADIO("hidden_gems_radio", "Hidden Gems", "auto_awesome"),
        COMMUTE_RADIO("commute_radio", "Commute Radio", "directions_car"),
        ROAD_TRIP_RADIO("road_trip_radio", "Road Trip Radio", "map"),

        // Library sections
        ARTISTS("artists", "Artists", "person"),
        ALBUMS("albums", "Albums", "album"),
        SONGS("songs", "Songs", "music_note"),
        LIKED_LIBRARY("liked", "Liked Songs", "favorite"),
        DOWNLOADS_LIBRARY("downloads", "Downloads", "cloud_off"),

        // Search sections
        SEARCH_ARTISTS("search_artists", "Artists", "person"),
        SEARCH_ALBUMS("search_albums", "Albums", "album"),
        SEARCH_SONGS("search_songs", "Songs", "music_note"),
        SEARCH_PLAYLISTS("search_playlists", "Playlists", "queue_music"),
        SEARCH_PODCASTS("search_podcasts", "Podcasts", "mic"),

        // Spotify mix categories
        DAILY_MIX("daily_mix", "Daily Mix", "shuffle"),
        DAYLIST("daylist", "Daylist", "wb_sunny"),
        DISCOVER_WEEKLY("discover_weekly", "Discover Weekly", "auto_awesome"),
        RELEASE_RADAR("release_radar", "Release Radar", "new_releases"),
        ON_REPEAT("on_repeat", "On Repeat", "repeat"),
        REPEAT_REWIND("repeat_rewind", "Repeat Rewind", "history"),
        TIME_CAPSULE("time_capsule", "Time Capsule", "hourglass_top"),
        MOOD_MIXES("mood_mixes", "Mood Mixes", "palette"),
        ACTIVITY_MIXES("activity_mixes", "Activity Mixes", "fitness_center"),
        ARTIST_MIXES("artist_mixes", "Artist Mixes", "person"),
        GENRE_MIXES("genre_mixes", "Genre Mixes", "music_note"),
        DECADE_MIXES("decade_mixes", "Decade Mixes", "calendar_month"),
        BLEND("blend", "Blend", "merge"),

        // Qobuz/FLAC
        QOBUZ_HIRES("qobuz_hires", "Hi-Res", "high_quality"),
        QOBUZ_MASTERS("qobuz_masters", "Masters", "diamond"),
        QOBUZ_ALBUMS("qobuz_albums", "Albums", "album"),
        QOBUZ_PLAYLISTS("qobuz_playlists", "Playlists", "queue_music")
    }

    private val sectionCache = ConcurrentHashMap<String, List<MediaItem>>()
    private val artworkCache = android.util.LruCache<String, Bitmap>(50)

    /** Get tab configuration for Android Auto navigation */
    fun getTabs(): List<Tab> = Tab.values().toList()

    /** Get sections for a tab */
    fun getSectionsForTab(tab: Tab): List<SectionType> = when (tab) {
        Tab.HOME -> listOf(
            SectionType.CONTINUE_LISTENING,
            SectionType.LIKED_SONGS,
            SectionType.PLAYLISTS,
            SectionType.DOWNLOADS,
            SectionType.MOOD_HUB,
            SectionType.RECENT_ACTIVITY
        )
        Tab.RADIO -> listOf(
            SectionType.ARTIST_RADIO,
            SectionType.MOOD_RADIO,
            SectionType.DISCOVERY_RADIO,
            SectionType.HIDDEN_GEMS_RADIO,
            SectionType.COMMUTE_RADIO,
            SectionType.ROAD_TRIP_RADIO
        )
        Tab.LIBRARY -> listOf(
            SectionType.ARTISTS,
            SectionType.ALBUMS,
            SectionType.SONGS,
            SectionType.LIKED_LIBRARY,
            SectionType.DOWNLOADS_LIBRARY
        )
        Tab.SEARCH -> listOf(
            SectionType.SEARCH_ARTISTS,
            SectionType.SEARCH_ALBUMS,
            SectionType.SEARCH_SONGS,
            SectionType.SEARCH_PLAYLISTS,
            SectionType.SEARCH_PODCASTS
        )
    }

    /** Get Spotify mix category sections for Home/Radio tabs */
    fun getSpotifyMixSections(): List<SectionType> = listOf(
        SectionType.DAILY_MIX,
        SectionType.DAYLIST,
        SectionType.DISCOVER_WEEKLY,
        SectionType.RELEASE_RADAR,
        SectionType.ON_REPEAT,
        SectionType.REPEAT_REWIND,
        SectionType.TIME_CAPSULE,
        SectionType.MOOD_MIXES,
        SectionType.ACTIVITY_MIXES,
        SectionType.ARTIST_MIXES,
        SectionType.GENRE_MIXES,
        SectionType.DECADE_MIXES,
        SectionType.BLEND
    )

    /** Get Qobuz sections for Library tab */
    fun getQobuzSections(): List<SectionType> = listOf(
        SectionType.QOBUZ_HIRES,
        SectionType.QOBUZ_MASTERS,
        SectionType.QOBUZ_ALBUMS,
        SectionType.QOBUZ_PLAYLISTS
    )

    /** Build a grid tile MediaItem for Android Auto */
    fun buildTile(
        section: SectionType,
        items: List<MediaItem>,
        maxItems: Int = 8
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(section.title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MIXED)
            .setExtras(AndroidAutoUiModule.styleExtras(true, section.style))
            .build()

        return MediaItem.Builder()
            .setMediaId(section.id)
            .setMediaMetadata(metadata)
            .build()
    }

    /** Build a playable track tile with crisp artwork */
    fun buildTrackTile(
        trackId: String,
        title: String,
        artist: String,
        artworkUri: Uri?,
        durationMs: Long,
        artworkData: ByteArray? = null
    ): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setDurationMs(durationMs)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(AndroidAutoUiModule.styleExtras(false, AndroidAutoUiModule.STYLE_LIST))

        artworkUri?.let { metadataBuilder.setArtworkUri(it) }
        artworkData?.let { metadataBuilder.setArtworkData(it, null) }

        return MediaItem.Builder()
            .setMediaId(trackId)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    /** Build an album/playlist tile */
    fun buildCollectionTile(
        collectionId: String,
        title: String,
        subtitle: String,
        artworkUri: Uri?,
        itemCount: Int,
        artworkData: ByteArray? = null
    ): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MIXED)
            .setExtras(AndroidAutoUiModule.styleExtras(true, AndroidAutoUiModule.STYLE_GRID))

        artworkUri?.let { metadataBuilder.setArtworkUri(it) }
        artworkData?.let { metadataBuilder.setArtworkData(it, null) }

        return MediaItem.Builder()
            .setMediaId(collectionId)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    /** Generate mood-based artwork for tiles (cached) */
    fun generateMoodArtwork(section: SectionType, width: Int = 320, height: Int = 240): Bitmap {
        val cacheKey = "${section.id}_${width}x$height"
        return artworkCache.get(cacheKey) ?: createMoodArtwork(section, width, height).also { bitmap ->
            artworkCache.put(cacheKey, bitmap)
        }
    }

    private fun createMoodArtwork(section: SectionType, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val (startColor, endColor) = getSectionColors(section)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                startColor, endColor, android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 16f, 16f, paint)

        val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x44000000.toInt() }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 16f, 16f, overlayPaint)

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = (min(width, height) * 0.3f).toFloat()
            textAlign = Paint.Align.CENTER
        }

        val text = section.title.take(1).uppercase()
        canvas.drawText(text, width / 2f, height / 2f + iconPaint.textSize / 3f, iconPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = (height * 0.08f).toFloat()
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(section.title, width / 2f, height - 16f, titlePaint)

        return bitmap
    }

    private fun getSectionColors(section: SectionType): Pair<Int, Int> = when (section) {
        SectionType.CONTINUE_LISTENING -> 0xFF1DB954.toInt() to 0xFF1ED760.toInt()
        SectionType.LIKED_SONGS -> 0xFFE13377.toInt() to 0xFFFF6B9D.toInt()
        SectionType.PLAYLISTS -> 0xFF6B5BFF.toInt() to 0xFF9B8DFF.toInt()
        SectionType.DOWNLOADS -> 0xFF00C896.toInt() to 0xFF00FFB3.toInt()
        SectionType.MOOD_HUB -> 0xFF8B5CF6.toInt() to 0xFFA855F7.toInt()
        SectionType.RECENT_ACTIVITY -> 0xFF3B82F6.toInt() to 0xFF60A5FA.toInt()

        SectionType.ARTIST_RADIO -> 0xFF1DB954.toInt() to 0xFF1ED760.toInt()
        SectionType.MOOD_RADIO -> 0xFF8B5CF6.toInt() to 0xFFA855F7.toInt()
        SectionType.DISCOVERY_RADIO -> 0xFFF59E0B.toInt() to 0xFFFBBF24.toInt()
        SectionType.HIDDEN_GEMS_RADIO -> 0xFFEC4899.toInt() to 0xFFF472B6.toInt()
        SectionType.COMMUTE_RADIO -> 0xFF06B6D4.toInt() to 0xFF22D3EE.toInt()
        SectionType.ROAD_TRIP_RADIO -> 0xFFF97316.toInt() to 0xFFFB923C.toInt()

        SectionType.ARTISTS -> 0xFF6366F1.toInt() to 0xFF818CF8.toInt()
        SectionType.ALBUMS -> 0xFF10B981.toInt() to 0xFF34D399.toInt()
        SectionType.SONGS -> 0xFFEF4444.toInt() to 0xFFF87171.toInt()
        SectionType.LIKED_LIBRARY -> 0xFFE13377.toInt() to 0xFFFF6B9D.toInt()
        SectionType.DOWNLOADS_LIBRARY -> 0xFF00C896.toInt() to 0xFF00FFB3.toInt()

        // Spotify mix categories - distinct colors
        SectionType.DAILY_MIX -> 0xFF1DB954.toInt() to 0xFF1ED760.toInt()
        SectionType.DAYLIST -> 0xFFF59E0B.toInt() to 0xFFFBBF24.toInt()
        SectionType.DISCOVER_WEEKLY -> 0xFF8B5CF6.toInt() to 0xFFA855F7.toInt()
        SectionType.RELEASE_RADAR -> 0xFFF97316.toInt() to 0xFFFB923C.toInt()
        SectionType.ON_REPEAT -> 0xFFEC4899.toInt() to 0xFFF472B6.toInt()
        SectionType.REPEAT_REWIND -> 0xFF6366F1.toInt() to 0xFF818CF8.toInt()
        SectionType.TIME_CAPSULE -> 0xFF14B8A6.toInt() to 0xFF2DD4BF.toInt()
        SectionType.MOOD_MIXES -> 0xFF8B5CF6.toInt() to 0xFFA855F7.toInt()
        SectionType.ACTIVITY_MIXES -> 0xFFF59E0B.toInt() to 0xFFFBBF24.toInt()
        SectionType.ARTIST_MIXES -> 0xFFEF4444.toInt() to 0xFFF87171.toInt()
        SectionType.GENRE_MIXES -> 0xFF10B981.toInt() to 0xFF34D399.toInt()
        SectionType.DECADE_MIXES -> 0xFF6366F1.toInt() to 0xFF818CF8.toInt()
        SectionType.BLEND -> 0xFFEC4899.toInt() to 0xFFF472B6.toInt()

        // Qobuz - premium gold/black theme
        SectionType.QOBUZ_HIRES -> 0xFF1A1A2E.toInt() to 0xFFFFD700.toInt()
        SectionType.QOBUZ_MASTERS -> 0xFF0F0F1A.toInt() to 0xFFFFD700.toInt()
        SectionType.QOBUZ_ALBUMS -> 0xFF1A1A2E.toInt() to 0xFFB8860B.toInt()
        SectionType.QOBUZ_PLAYLISTS -> 0xFF0F0F1A.toInt() to 0xFFD4A017.toInt()

        else -> 0xFF383174.toInt() to 0xFF367CC0.toInt()
    }

    /** Clear caches */
    fun clearCaches() {
        sectionCache.clear()
        artworkCache.evictAll()
    }
}

/** Enhanced Android Auto browse provider with tile dashboard support */
class AndroidAutoTileBrowseProvider(
    private val mediaLibrary: MediaLibraryService,
    private val playlistProvider: PlaylistProvider,
    private val radioProvider: RadioProvider,
    private val searchProvider: SearchProvider,
    private val libraryProvider: LibraryProvider,
    private val mixProvider: SpotifyMixProvider,
    private val qobuzProvider: QobuzProvider
) {

    interface PlaylistProvider {
        suspend fun getContinueListening(): List<MediaItem>
        suspend fun getLikedSongs(): List<MediaItem>
        suspend fun getPlaylists(): List<MediaItem>
        suspend fun getDownloads(): List<MediaItem>
        suspend fun getRecentActivity(): List<MediaItem>
    }

    interface RadioProvider {
        suspend fun getArtistRadio(): List<MediaItem>
        suspend fun getMoodRadio(): List<MediaItem>
        suspend fun getDiscoveryRadio(): List<MediaItem>
        suspend fun getHiddenGemsRadio(): List<MediaItem>
        suspend fun getCommuteRadio(): List<MediaItem>
        suspend fun getRoadTripRadio(): List<MediaItem>
    }

    interface SearchProvider {
        suspend fun searchArtists(query: String): List<MediaItem>
        suspend fun searchAlbums(query: String): List<MediaItem>
        suspend fun searchSongs(query: String): List<MediaItem>
        suspend fun searchPlaylists(query: String): List<MediaItem>
        suspend fun searchPodcasts(query: String): List<MediaItem>
    }

    interface LibraryProvider {
        suspend fun getArtists(): List<MediaItem>
        suspend fun getAlbums(): List<MediaItem>
        suspend fun getSongs(): List<MediaItem>
    }

    interface SpotifyMixProvider {
        suspend fun getDailyMixes(): List<MediaItem>
        suspend fun getDaylist(): List<MediaItem>
        suspend fun getDiscoverWeekly(): List<MediaItem>
        suspend fun getReleaseRadar(): List<MediaItem>
        suspend fun getOnRepeat(): List<MediaItem>
        suspend fun getRepeatRewind(): List<MediaItem>
        suspend fun getTimeCapsule(): List<MediaItem>
        suspend fun getMoodMixes(): List<MediaItem>
        suspend fun getActivityMixes(): List<MediaItem>
        suspend fun getArtistMixes(): List<MediaItem>
        suspend fun getGenreMixes(): List<MediaItem>
        suspend fun getDecadeMixes(): List<MediaItem>
        suspend fun getBlend(): List<MediaItem>
    }

    interface QobuzProvider {
        suspend fun getHiRes(): List<MediaItem>
        suspend fun getMasters(): List<MediaItem>
        suspend fun getAlbums(): List<MediaItem>
        suspend fun getPlaylists(): List<MediaItem>
    }

    /** Get browse tree for a tab */
    suspend fun getBrowseTree(tab: AndroidAutoTileDashboard.Tab, query: String? = null): List<MediaItem> = when (tab) {
        AndroidAutoTileDashboard.Tab.HOME -> getHomeTree()
        AndroidAutoTileDashboard.Tab.RADIO -> getRadioTree()
        AndroidAutoTileDashboard.Tab.LIBRARY -> getLibraryTree()
        AndroidAutoTileDashboard.Tab.SEARCH -> getSearchTree(query)
    }

    private suspend fun getHomeTree(): List<MediaItem> {
        val sections = AndroidAutoTileDashboard.getSectionsForTab(AndroidAutoTileDashboard.Tab.HOME)
        val result = mutableListOf<MediaItem>()

        // Add Spotify mix categories as tiles
        val mixSections = AndroidAutoTileDashboard.getSpotifyMixSections()
        for (section in mixSections) {
            val items = when (section) {
                AndroidAutoTileDashboard.SectionType.DAILY_MIX -> mixProvider.getDailyMixes()
                AndroidAutoTileDashboard.SectionType.DAYLIST -> mixProvider.getDaylist()
                AndroidAutoTileDashboard.SectionType.DISCOVER_WEEKLY -> mixProvider.getDiscoverWeekly()
                AndroidAutoTileDashboard.SectionType.RELEASE_RADAR -> mixProvider.getReleaseRadar()
                AndroidAutoTileDashboard.SectionType.ON_REPEAT -> mixProvider.getOnRepeat()
                AndroidAutoTileDashboard.SectionType.REPEAT_REWIND -> mixProvider.getRepeatRewind()
                AndroidAutoTileDashboard.SectionType.TIME_CAPSULE -> mixProvider.getTimeCapsule()
                AndroidAutoTileDashboard.SectionType.MOOD_MIXES -> mixProvider.getMoodMixes()
                AndroidAutoTileDashboard.SectionType.ACTIVITY_MIXES -> mixProvider.getActivityMixes()
                AndroidAutoTileDashboard.SectionType.ARTIST_MIXES -> mixProvider.getArtistMixes()
                AndroidAutoTileDashboard.SectionType.GENRE_MIXES -> mixProvider.getGenreMixes()
                AndroidAutoTileDashboard.SectionType.DECADE_MIXES -> mixProvider.getDecadeMixes()
                AndroidAutoTileDashboard.SectionType.BLEND -> mixProvider.getBlend()
                else -> emptyList()
            }
            result += AndroidAutoTileDashboard.buildTile(section, items)
        }

        // Add regular home sections
        for (section in sections) {
            val items = when (section) {
                AndroidAutoTileDashboard.SectionType.CONTINUE_LISTENING -> playlistProvider.getContinueListening()
                AndroidAutoTileDashboard.SectionType.LIKED_SONGS -> playlistProvider.getLikedSongs()
                AndroidAutoTileDashboard.SectionType.PLAYLISTS -> playlistProvider.getPlaylists()
                AndroidAutoTileDashboard.SectionType.DOWNLOADS -> playlistProvider.getDownloads()
                AndroidAutoTileDashboard.SectionType.MOOD_HUB -> playlistProvider.getRecentActivity()
                AndroidAutoTileDashboard.SectionType.RECENT_ACTIVITY -> playlistProvider.getRecentActivity()
                else -> emptyList()
            }
            result += AndroidAutoTileDashboard.buildTile(section, items)
        }

        return result
    }

    private suspend fun getRadioTree(): List<MediaItem> {
        val sections = AndroidAutoTileDashboard.getSectionsForTab(AndroidAutoTileDashboard.Tab.RADIO)
        val result = mutableListOf<MediaItem>()

        for (section in sections) {
            val items = when (section) {
                AndroidAutoTileDashboard.SectionType.ARTIST_RADIO -> radioProvider.getArtistRadio()
                AndroidAutoTileDashboard.SectionType.MOOD_RADIO -> radioProvider.getMoodRadio()
                AndroidAutoTileDashboard.SectionType.DISCOVERY_RADIO -> radioProvider.getDiscoveryRadio()
                AndroidAutoTileDashboard.SectionType.HIDDEN_GEMS_RADIO -> radioProvider.getHiddenGemsRadio()
                AndroidAutoTileDashboard.SectionType.COMMUTE_RADIO -> radioProvider.getCommuteRadio()
                AndroidAutoTileDashboard.SectionType.ROAD_TRIP_RADIO -> radioProvider.getRoadTripRadio()
                else -> emptyList()
            }
            result += AndroidAutoTileDashboard.buildTile(section, items)
        }
        return result
    }

    private suspend fun getLibraryTree(): List<MediaItem> {
        val sections = AndroidAutoTileDashboard.getSectionsForTab(AndroidAutoTileDashboard.Tab.LIBRARY)
        val result = mutableListOf<MediaItem>()

        // Add Qobuz sections if available
        val qobuzSections = AndroidAutoTileDashboard.getQobuzSections()
        for (section in qobuzSections) {
            val items = when (section) {
                AndroidAutoTileDashboard.SectionType.QOBUZ_HIRES -> qobuzProvider.getHiRes()
                AndroidAutoTileDashboard.SectionType.QOBUZ_MASTERS -> qobuzProvider.getMasters()
                AndroidAutoTileDashboard.SectionType.QOBUZ_ALBUMS -> qobuzProvider.getAlbums()
                AndroidAutoTileDashboard.SectionType.QOBUZ_PLAYLISTS -> qobuzProvider.getPlaylists()
                else -> emptyList()
            }
            result += AndroidAutoTileDashboard.buildTile(section, items)
        }

        // Add regular library sections
        for (section in sections) {
            val items = when (section) {
                AndroidAutoTileDashboard.SectionType.ARTISTS -> libraryProvider.getArtists()
                AndroidAutoTileDashboard.SectionType.ALBUMS -> libraryProvider.getAlbums()
                AndroidAutoTileDashboard.SectionType.SONGS -> libraryProvider.getSongs()
                AndroidAutoTileDashboard.SectionType.LIKED_LIBRARY -> playlistProvider.getLikedSongs()
                AndroidAutoTileDashboard.SectionType.DOWNLOADS_LIBRARY -> playlistProvider.getDownloads()
                else -> emptyList()
            }
            result += AndroidAutoTileDashboard.buildTile(section, items)
        }

        return result
    }

    private suspend fun getSearchTree(query: String?): List<MediaItem> {
        val q = query ?: ""
        val sections = AndroidAutoTileDashboard.getSectionsForTab(AndroidAutoTileDashboard.Tab.SEARCH)
        val result = mutableListOf<MediaItem>()

        for (section in sections) {
            val items = when (section) {
                AndroidAutoTileDashboard.SectionType.SEARCH_ARTISTS -> searchProvider.searchArtists(q)
                AndroidAutoTileDashboard.SectionType.SEARCH_ALBUMS -> searchProvider.searchAlbums(q)
                AndroidAutoTileDashboard.SectionType.SEARCH_SONGS -> searchProvider.searchSongs(q)
                AndroidAutoTileDashboard.SectionType.SEARCH_PLAYLISTS -> searchProvider.searchPlaylists(q)
                AndroidAutoTileDashboard.SectionType.SEARCH_PODCASTS -> searchProvider.searchPodcasts(q)
                else -> emptyList()
            }
            result += AndroidAutoTileDashboard.buildTile(section, items)
        }
        return result
    }
}