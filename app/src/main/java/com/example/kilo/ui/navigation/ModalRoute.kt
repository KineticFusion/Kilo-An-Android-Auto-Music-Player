package com.example.kilo.ui.navigation

/**
 * Sealed interfaces for modal routes in Kilo navigation architecture.
 *
 * Following PRD Phase 1 pattern from Prism + Meld + YumaPlayer + BitChord.
 * Supports modal bottom sheets, dialogs, and detail pages with frosted glass effects.
 */

/**
 * Base interface for all modal routes that can appear in the modal stack.
 */
sealed interface ModalRoute {
    val routeId: String

    /**
     * Settings-related modal routes.
     */
    object Settings : ModalRoute {
        override val routeId: String = "settings"
    }

    object Appearance : ModalRoute {
        override val routeId: String = "appearance"
    }

    object Equalizer : ModalRoute {
        override val routeId: String = "equalizer"
    }

    object Sources : ModalRoute {
        override val routeId: String = "sources"
    }

    object PlaybackSettings : ModalRoute {
        override val routeId: String = "playback_settings"
    }

    object AboutUpdates : ModalRoute {
        override val routeId: String = "about_updates"
    }

    object AndroidAutoSettings : ModalRoute {
        override val routeId: String = "android_auto_settings"
    }

    object HomeLayout : ModalRoute {
        override val routeId: String = "home_layout"
    }

    object PlayerStyles : ModalRoute {
        override val routeId: String = "player_styles"
    }

    object V2Roadmap : ModalRoute {
        override val routeId: String = "v2_roadmap"
    }

    /**
     * Karaoke tab routes.
     */
    object Karaoke : ModalRoute {
        override val routeId: String = "karaoke"
    }

    object Sing : ModalRoute {
        override val routeId: String = "sing"
    }

    /**
     * Browse category routes.
     */
    object SearchResults : ModalRoute {
        override val routeId: String = "search_results"
    }

    /**
     * Main tab routes (bottom navigation).
     */
    object HomeTab : ModalRoute {
        override val routeId: String = "home"
    }

    object RadioTab : ModalRoute {
        override val routeId: String = "radio"
    }

    object SearchTab : ModalRoute {
        override val routeId: String = "search"
    }

    object YouTab : ModalRoute {
        override val routeId: String = "you"
    }

    object LibraryTab : ModalRoute {
        override val routeId: String = "library"
    }

    object ExploreTab : ModalRoute {
        override val routeId: String = "explore" // Explore is now a separate tab
    }

    // ===== ARGUMENT-BASED ROUTES =====

    /** Artist detail page */
    data class ArtistDetail(val artistId: String) : ModalRoute {
        override val routeId: String = "artist_detail/${artistId.escapeArg()}"

        init {
            check(artistId.isNotBlank()) { "artistId must not be blank" }
        }
    }

    /** Album detail page */
    data class AlbumDetail(val albumId: String) : ModalRoute {
        override val routeId: String = "album_detail/${albumId.escapeArg()}"

        init {
            check(albumId.isNotBlank()) { "albumId must not be blank" }
        }
    }

    /** Playlist detail page */
    data class PlaylistDetail(val playlistId: String) : ModalRoute {
        override val routeId: String = "playlist_detail/${playlistId.escapeArg()}"

        init {
            check(playlistId.isNotBlank()) { "playlistId must not be blank" }
        }
    }

    /** Browse category page */
    data class Category(val categoryId: String, val title: String? = null) : ModalRoute {
        override val routeId: String = "browse_category/${categoryId.escapeArg()}"

        init {
            check(categoryId.isNotBlank()) { "categoryId must not be blank" }
        }
    }

    /** Search query route */
    data class SearchQuery(val query: String) : ModalRoute {
        override val routeId: String = "search/${query.escapeArg()}"

        init {
            check(query.isNotBlank()) { "query must not be blank" }
        }
    }

    /** Library shelf show all */
    data class LibraryShowAll(val shelfId: String) : ModalRoute {
        override val routeId: String = "library_show_all/${shelfId.escapeArg()}"

        init {
            check(shelfId.isNotBlank()) { "shelfId must not be blank" }
        }
    }

    companion object {
        fun artistDetail(id: String): ArtistDetail = ArtistDetail(id)
        fun albumDetail(id: String): AlbumDetail = AlbumDetail(id)
        fun playlistDetail(id: String): PlaylistDetail = PlaylistDetail(id)
        fun category(id: String, title: String? = null): Category = Category(id, title)
        fun searchQuery(query: String): SearchQuery = SearchQuery(query)
    }
}

/**
 * Argument escaping utilities.
 */
private fun String.escapeArg(): String = this
    .replace("/", "%2F")
    .replace("%", "%25")
    .replace("#", "%23")
    .replace("?", "%3F")
    .replace("&", "%26")
    .replace("=", "%3D")

/**
 * Builder for constructing modal routes with arguments.
 */
object ModalRouteBuilder {
    fun artistDetail(id: String): ModalRoute.ArtistDetail = ModalRoute.artistDetail(id)
    fun albumDetail(id: String): ModalRoute.AlbumDetail = ModalRoute.albumDetail(id)
    fun playlistDetail(id: String): ModalRoute.PlaylistDetail = ModalRoute.playlistDetail(id)
    fun category(id: String): ModalRoute.Category = ModalRoute.category(id)
    fun searchQuery(query: String): ModalRoute.SearchQuery = ModalRoute.searchQuery(query)
}

/**
 * Extension to convert ModalRoute to route ID string.
 */
val ModalRoute.id: String get() = routeId