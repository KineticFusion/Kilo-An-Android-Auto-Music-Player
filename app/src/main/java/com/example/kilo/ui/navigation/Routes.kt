package com.example.kilo.ui.navigation

import com.example.kilo.models.ScreenNav

/**
 * Route constants and patterns for Kilo navigation architecture.
 *
 * Following PRD Phase 1 pattern from Prism + Meld + YumaPlayer + BitChord.
 * Supports 7-tab navigation with nested graphs and modal stack.
 */
object Routes {

    // ===== NAVIGATION ARGUMENT KEYS =====
    const val ARG_ID = "id"
    const val ARG_QUERY = "query"
    const val ARG_POSITION = "position"

    // ===== MAIN TAB ROUTES (nested graphs) =====
    const val HOME_GRAPH = "home_graph"
    const val RADIO_GRAPH = "radio_graph"
    const val EXPLORE_GRAPH = "explore_graph"
    const val SEARCH_GRAPH = "search_graph"
    const val YOU_GRAPH = "you_graph"
    const val LIBRARY_GRAPH = "library_graph"
    const val KARAOKE_GRAPH = "karaoke_graph"

    // ===== TAB ROOT ROUTES =====
    const val HOME = "home"
    const val RADIO = "radio"
    const val EXPLORE = "explore"
    const val SEARCH = "search"
    const val YOU = "you"
    const val LIBRARY = "library"
    const val KARAOKE = "karaoke"

    // ===== SUB-ROUTE TEMPLATES =====
    // General pattern for routes with ID arguments
    fun detailRoute(base: String, id: String): String = "$base/${id.escapeArg()}"

    // Home tab routes
    fun homeRoute(id: String? = null): String = when (id) {
        null -> HOME
        else -> "$HOME/$id".escapeArg()
    }

    // Radio tab routes
    fun radioRoute(id: String? = null): String = when (id) {
        null -> RADIO
        else -> "$RADIO/$id".escapeArg()
    }

    // Search tab routes
    fun searchRoute(query: String? = null): String = when (query) {
        null -> SEARCH
        else -> "$SEARCH/${query.escapeArg()}"
    }

    // You tab routes
    fun youRoute(id: String? = null): String = when (id) {
        null -> YOU
        else -> "$YOU/$id".escapeArg()
    }

    // Library tab routes
    fun libraryRoute(id: String? = null): String = when (id) {
        null -> LIBRARY
        else -> "$LIBRARY/$id".escapeArg()
    }

    // Explore tab routes
    fun exploreRoute(id: String? = null): String = when (id) {
        null -> EXPLORE
        else -> "$EXPLORE/$id".escapeArg()
    }

    // Karaoke tab routes
    fun karaokeRoute(id: String? = null): String = when (id) {
        null -> KARAOKE
        else -> "$KARAOKE/$id".escapeArg()
    }

    // ===== DETAILED ROUTES (modal stack interleaved) =====
    const val ARTIST_DETAIL = "artist_detail"
    const val ALBUM_DETAIL = "album_detail"
    const val PLAYLIST_DETAIL = "playlist_detail"

    fun artistDetailRoute(id: String): String = "artist_detail/${id.escapeArg()}"
    fun albumDetailRoute(id: String): String = "album_detail/${id.escapeArg()}"
    fun playlistDetailRoute(id: String): String = "playlist_detail/${id.escapeArg()}"

    // ===== MODAL ROUTES =====
    const val SETTINGS = "settings"
    const val APPEARANCE = "appearance"
    const val EQUALIZER = "equalizer"
    const val KARAOKE_MODAL = "karaoke"
    const val SING = "sing"
    const val SEARCH_RESULTS = "search_results"

    // ===== BROWSE CATEGORY / MUSIC EXPLORATION ROUTES =====
    const val BROWSE_CATEGORY = "browse_category"
    const val ARTISTS = "artists"
    const val OFFICIAL_PLAYLISTS = "official_playlists"
    const val SPOTIFY_WEBVIEW = "spotify_webview"
    const val SPOTIFY_ALBUM_DETAIL = "spotify_album_detail"
    const val SPOTIFY_PLAYLIST_DETAIL = "spotify_playlist_detail"
    const val SOURCES = "sources"
    const val V2_ROADMAP = "v2_roadmap"
    const val OFFLINE = "offline"
    const val HOME_LAYOUT = "home_layout"
    const val APP_APPEARANCE = "app_appearance"
    const val PLAYBACK_SETTINGS = "playback_settings"
    const val ABOUT_UPDATES = "about_updates"
    const val ANDROID_AUTO_SETTINGS = "android_auto_settings"
    const val PLAYER_STYLES = "player_styles"
    const val MOTION_STUDIO = "motion_studio"

    // ===== BROWSE CATEGORY ROUTES =====
    fun categoryRoute(id: String, params: String? = null): String =
        "browse_category/${id.escapeArg()}${params?.let { "/${it.escapeArg()}" } ?: ""}"

    // ===== ARGUMENT SANITIZATION =====
    private fun String.escapeArg(): String = this
        .replace("/", "%2F")
        .replace("%", "%25")
        .replace("#", "%23")
        .replace("?", "%3F")
        .replace("&", "%26")
        .replace("=", "%3D")
}

/**
 * Extension function to convert ScreenNav enum to route string.
 * Note: Detail routes return their base route (without ID) for navigation graph matching.
 */
fun ScreenNav.toRoute(): String = when (this) {
    ScreenNav.HOME -> Routes.HOME
    ScreenNav.RADIO -> Routes.RADIO
    ScreenNav.SEARCH -> Routes.SEARCH
    ScreenNav.YOU -> Routes.YOU
    ScreenNav.LIBRARY -> Routes.LIBRARY
    ScreenNav.EXPLORE -> Routes.EXPLORE
    ScreenNav.KARAOKE -> Routes.KARAOKE
    ScreenNav.SETTINGS -> Routes.SETTINGS
    ScreenNav.APPEARANCE -> Routes.APPEARANCE
    ScreenNav.APP_APPEARANCE -> Routes.APP_APPEARANCE
    ScreenNav.HOME_LAYOUT -> Routes.HOME_LAYOUT
    ScreenNav.PLAYBACK_SETTINGS -> Routes.PLAYBACK_SETTINGS
    ScreenNav.ABOUT_UPDATES -> Routes.ABOUT_UPDATES
    ScreenNav.ANDROID_AUTO_SETTINGS -> Routes.ANDROID_AUTO_SETTINGS
    ScreenNav.PLAYER_STYLES -> Routes.PLAYER_STYLES
    ScreenNav.MOTION_STUDIO -> Routes.MOTION_STUDIO
    ScreenNav.EQUALIZER -> Routes.EQUALIZER
    ScreenNav.SOURCES -> Routes.SOURCES
    ScreenNav.V2_ROADMAP -> Routes.V2_ROADMAP
    ScreenNav.OFFLINE -> Routes.OFFLINE
    ScreenNav.BROWSE_CATEGORY -> Routes.BROWSE_CATEGORY
    ScreenNav.ARTISTS -> Routes.ARTISTS
    ScreenNav.ARTIST_DETAIL -> Routes.ARTIST_DETAIL
    ScreenNav.PLAYLIST_DETAIL -> Routes.PLAYLIST_DETAIL
    ScreenNav.OFFICIAL_PLAYLISTS -> Routes.SPOTIFY_WEBVIEW
    ScreenNav.SPOTIFY_WEBVIEW -> Routes.SPOTIFY_WEBVIEW
    ScreenNav.SPOTIFY_ALBUM_DETAIL -> Routes.SPOTIFY_ALBUM_DETAIL
    ScreenNav.SPOTIFY_PLAYLIST_DETAIL -> Routes.SPOTIFY_PLAYLIST_DETAIL
    ScreenNav.SING -> Routes.SING
    ScreenNav.SEARCH_RESULTS -> Routes.SEARCH_RESULTS
    ScreenNav.ALBUM_DETAIL -> Routes.ALBUM_DETAIL
}

/**
 * Extension function to check if a ScreenNav is a main tab (visible in bottom navigation).
 */
val ScreenNav.isMainTab: Boolean
    get() = this in setOf(ScreenNav.HOME, ScreenNav.RADIO, ScreenNav.SEARCH, ScreenNav.YOU, ScreenNav.LIBRARY, ScreenNav.EXPLORE, ScreenNav.KARAOKE)

/**
 * Extension function to convert route string back to ScreenNav enum.
 * Handles both exact matches and routes with arguments (e.g., "artist_detail/123").
 */
fun String.toScreenNav(): ScreenNav = when {
    this == Routes.HOME -> ScreenNav.HOME
    this == Routes.RADIO -> ScreenNav.RADIO
    this == Routes.SEARCH -> ScreenNav.SEARCH
    this == Routes.YOU -> ScreenNav.YOU
    this == Routes.LIBRARY -> ScreenNav.LIBRARY
    this == Routes.EXPLORE -> ScreenNav.EXPLORE
    this == Routes.KARAOKE -> ScreenNav.KARAOKE
    this == Routes.SETTINGS -> ScreenNav.SETTINGS
    this == Routes.APPEARANCE -> ScreenNav.APPEARANCE
    this == Routes.APP_APPEARANCE -> ScreenNav.APP_APPEARANCE
    this == Routes.HOME_LAYOUT -> ScreenNav.HOME_LAYOUT
    this == Routes.PLAYBACK_SETTINGS -> ScreenNav.PLAYBACK_SETTINGS
    this == Routes.ABOUT_UPDATES -> ScreenNav.ABOUT_UPDATES
    this == Routes.ANDROID_AUTO_SETTINGS -> ScreenNav.ANDROID_AUTO_SETTINGS
    this == Routes.PLAYER_STYLES -> ScreenNav.PLAYER_STYLES
    this == Routes.MOTION_STUDIO -> ScreenNav.MOTION_STUDIO
    this == Routes.EQUALIZER -> ScreenNav.EQUALIZER
    this == Routes.SOURCES -> ScreenNav.SOURCES
    this == Routes.V2_ROADMAP -> ScreenNav.V2_ROADMAP
    this == Routes.OFFLINE -> ScreenNav.OFFLINE
    this == Routes.BROWSE_CATEGORY -> ScreenNav.BROWSE_CATEGORY
    this == Routes.ARTISTS -> ScreenNav.ARTISTS
    this.startsWith(Routes.ARTIST_DETAIL) -> ScreenNav.ARTIST_DETAIL
    this.startsWith(Routes.PLAYLIST_DETAIL) -> ScreenNav.PLAYLIST_DETAIL
    this == Routes.SPOTIFY_WEBVIEW -> ScreenNav.SPOTIFY_WEBVIEW
    this.startsWith(Routes.SPOTIFY_ALBUM_DETAIL) -> ScreenNav.SPOTIFY_ALBUM_DETAIL
    this.startsWith(Routes.SPOTIFY_PLAYLIST_DETAIL) -> ScreenNav.SPOTIFY_PLAYLIST_DETAIL
    this == Routes.SING -> ScreenNav.SING
    this == Routes.SEARCH_RESULTS -> ScreenNav.SEARCH_RESULTS
    this.startsWith(Routes.ALBUM_DETAIL) -> ScreenNav.ALBUM_DETAIL
    this.startsWith(Routes.BROWSE_CATEGORY) -> ScreenNav.BROWSE_CATEGORY
    this.startsWith("artist_detail/") -> ScreenNav.ARTIST_DETAIL
    this.startsWith("playlist_detail/") -> ScreenNav.PLAYLIST_DETAIL
    this.startsWith("album_detail/") -> ScreenNav.ALBUM_DETAIL
    else -> ScreenNav.HOME
}

/**
 * Helper function to extract ID from a route.
 */
fun extractIdFromRoute(route: String, prefix: String): String? {
    if (!route.startsWith(prefix)) return null
    val parts = route.split("/")
    return if (parts.size > 1) parts[1] else null
}

/**
 * Route pattern builder for type-safe route construction.
 */
interface RoutePattern<T> {
    fun build(args: T): String
    fun parse(route: String): T?
}

/**
 * Simple route pattern for routes with a single String ID.
 */
class IdRoutePattern(
    private val baseRoute: String
) : RoutePattern<String> {
    override fun build(id: String): String = Routes.detailRoute(baseRoute, id)
    override fun parse(route: String): String? = extractIdFromRoute(route, baseRoute)
}

/**
 * Route pattern for routes with a query string.
 */
class QueryRoutePattern(
    private val baseRoute: String
) : RoutePattern<String> {
    override fun build(query: String): String = Routes.searchRoute(query)
    override fun parse(route: String): String? {
        if (!route.startsWith(baseRoute)) return null
        val parts = route.split("/")
        return if (parts.size > 1) parts[1] else null
    }
}