package com.example.kilo.models

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Navigation destinations for the Kilo app.
 */
enum class ScreenNav {
    // Main tabs (bottom navigation)
    HOME,
    EXPLORE,
    LIBRARY,
    SEARCH,
    YOU,
    RADIO,
    KARAOKE,

    // Sub-screens
    SETTINGS,
    APPEARANCE,
    APP_APPEARANCE,
    HOME_LAYOUT,
    PLAYBACK_SETTINGS,
    ABOUT_UPDATES,
    ANDROID_AUTO_SETTINGS,
    PLAYER_STYLES,
    MOTION_STUDIO,
    EQUALIZER,
    SOURCES,
    V2_ROADMAP,
    OFFLINE,
    BROWSE_CATEGORY,
    ARTISTS,
    ARTIST_DETAIL,
    PLAYLIST_DETAIL,
    OFFICIAL_PLAYLISTS,
    SPOTIFY_WEBVIEW,
    SPOTIFY_ALBUM_DETAIL,
    SPOTIFY_PLAYLIST_DETAIL,
    SING,
    SEARCH_RESULTS,
    ALBUM_DETAIL
}

/**
 * Main tab destinations for bottom navigation bar.
 * Consolidated to 4 balanced tabs: Home, Explore, Library, You.
 */
enum class MainTab(val screenNav: ScreenNav, val label: String) {
    HOME(ScreenNav.HOME, "Home"),
    EXPLORE(ScreenNav.EXPLORE, "Explore"),
    LIBRARY(ScreenNav.LIBRARY, "Library"),
    YOU(ScreenNav.YOU, "You");

    val icon: ImageVector
        get() = when (this) {
            HOME -> Icons.Filled.Home
            EXPLORE -> Icons.Filled.Explore
            LIBRARY -> Icons.Filled.LibraryMusic
            YOU -> Icons.Filled.Person
        }

    val outlinedIcon: ImageVector
        get() = when (this) {
            HOME -> Icons.Outlined.Home
            EXPLORE -> Icons.Outlined.Explore
            LIBRARY -> Icons.Outlined.LibraryMusic
            YOU -> Icons.Outlined.Person
        }

    companion object {
        val all = values()
    }
}

/**
 * Sub-screens grouped by their parent tab for navigation state preservation.
 */
object TabNavigation {
    val homeSubScreens = setOf(
        ScreenNav.SETTINGS,
        ScreenNav.APPEARANCE,
        ScreenNav.APP_APPEARANCE,
        ScreenNav.HOME_LAYOUT,
        ScreenNav.PLAYBACK_SETTINGS,
        ScreenNav.ABOUT_UPDATES,
        ScreenNav.ANDROID_AUTO_SETTINGS,
        ScreenNav.PLAYER_STYLES,
        ScreenNav.MOTION_STUDIO,
        ScreenNav.EQUALIZER,
        ScreenNav.SOURCES,
        ScreenNav.V2_ROADMAP,
        ScreenNav.BROWSE_CATEGORY,
        ScreenNav.ARTISTS,
        ScreenNav.ARTIST_DETAIL,
        ScreenNav.PLAYLIST_DETAIL,
        ScreenNav.OFFICIAL_PLAYLISTS,
        ScreenNav.SPOTIFY_WEBVIEW,
        ScreenNav.SPOTIFY_ALBUM_DETAIL,
        ScreenNav.SPOTIFY_PLAYLIST_DETAIL
    )

    val exploreSubScreens = setOf(
        ScreenNav.SEARCH,
        ScreenNav.SEARCH_RESULTS,
        ScreenNav.RADIO,
        ScreenNav.BROWSE_CATEGORY,
        ScreenNav.ARTISTS,
        ScreenNav.ARTIST_DETAIL,
        ScreenNav.ALBUM_DETAIL,
        ScreenNav.PLAYLIST_DETAIL,
        ScreenNav.SPOTIFY_WEBVIEW,
        ScreenNav.SPOTIFY_ALBUM_DETAIL,
        ScreenNav.SPOTIFY_PLAYLIST_DETAIL,
        ScreenNav.OFFICIAL_PLAYLISTS
    )

    val librarySubScreens = setOf(
        ScreenNav.OFFLINE,
        ScreenNav.PLAYLIST_DETAIL,
        ScreenNav.OFFICIAL_PLAYLISTS,
        ScreenNav.SPOTIFY_ALBUM_DETAIL,
        ScreenNav.SPOTIFY_PLAYLIST_DETAIL,
        ScreenNav.SPOTIFY_WEBVIEW,
        ScreenNav.ARTISTS,
        ScreenNav.ARTIST_DETAIL
    )

    val youSubScreens = setOf(
        ScreenNav.SETTINGS,
        ScreenNav.APPEARANCE,
        ScreenNav.APP_APPEARANCE,
        ScreenNav.HOME_LAYOUT,
        ScreenNav.PLAYBACK_SETTINGS,
        ScreenNav.ABOUT_UPDATES,
        ScreenNav.ANDROID_AUTO_SETTINGS,
        ScreenNav.PLAYER_STYLES,
        ScreenNav.MOTION_STUDIO,
        ScreenNav.EQUALIZER,
        ScreenNav.SOURCES,
        ScreenNav.V2_ROADMAP
    )

    fun getParentTab(screen: ScreenNav): MainTab {
        return when {
            screen == ScreenNav.EXPLORE || screen in exploreSubScreens -> MainTab.EXPLORE
            screen == ScreenNav.LIBRARY || screen in librarySubScreens -> MainTab.LIBRARY
            screen == ScreenNav.YOU || screen in youSubScreens -> MainTab.YOU
            else -> MainTab.HOME
        }
    }
}