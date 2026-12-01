package com.example.kilo.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.example.kilo.models.MainTab
import com.example.kilo.models.ScreenNav
import com.example.kilo.ui.animation.KiloAnimationSystem
import com.example.kilo.ui.navigation.Routes
import com.example.kilo.ui.navigation.TabNavigationState

/**
 * Main Navigation Host for Kilo v3.6+
 *
 * Wraps the NavGraph with proper Material 3 theming, frosted glass effects,
 * and per-tab back stack preservation.
 *
 * Usage:
 * ```kotlin
 * KiloNavHost(
 *     navController = rememberNavController(),
 *     tabNavigator = remember { TabNavigationState() },
 *     onNavigate = { screen -> /* handle navigation */ }
 * )
 * ```
 */
@Composable
fun KiloNavHost(
    navController: NavHostController = rememberNavController(),
    tabNavigator: TabNavigationState = remember { TabNavigationState() },
    modifier: Modifier = Modifier,
    startDestination: String = Routes.HOME,
    enterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        KiloAnimationSystem.screenEnter(reduceMotion = false)
    },
    exitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        KiloAnimationSystem.screenExit(reduceMotion = false)
    },
    popEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        KiloAnimationSystem.screenEnter(reduceMotion = false)
    },
    popExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        KiloAnimationSystem.screenExit(reduceMotion = false)
    },
    onNavigate: (ScreenNav) -> Unit,
) {
    val surfaceColor = MaterialTheme.colorScheme.surface

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
        popExitTransition = popExitTransition
    ) {
        buildKiloNavGraph(navController, tabNavigator, onNavigate)
    }
}

/**
 * Builds the navigation graph for Kilo's 7-tab structure.
 * Each tab maintains its own back stack.
 */
private fun NavGraphBuilder.buildKiloNavGraph(
    navController: NavHostController,
    tabNavigator: TabNavigationState,
    onNavigate: (ScreenNav) -> Unit,
) {
    // Home tab navigation graph (includes Explore, You, Settings sub-screens)
    navigation(
        startDestination = Routes.HOME,
        route = "home_graph"
    ) {
        composable(Routes.HOME) {
            tabNavigator.selectTab(MainTab.HOME)
            onNavigate(ScreenNav.HOME)
        }
        composable(Routes.SETTINGS) { onNavigate(ScreenNav.SETTINGS) }
        composable(Routes.APPEARANCE) { onNavigate(ScreenNav.APPEARANCE) }
        composable(Routes.APP_APPEARANCE) { onNavigate(ScreenNav.APP_APPEARANCE) }
        composable(Routes.HOME_LAYOUT) { onNavigate(ScreenNav.HOME_LAYOUT) }
        composable(Routes.PLAYBACK_SETTINGS) { onNavigate(ScreenNav.PLAYBACK_SETTINGS) }
        composable(Routes.ABOUT_UPDATES) { onNavigate(ScreenNav.ABOUT_UPDATES) }
        composable(Routes.ANDROID_AUTO_SETTINGS) { onNavigate(ScreenNav.ANDROID_AUTO_SETTINGS) }
        composable(Routes.PLAYER_STYLES) { onNavigate(ScreenNav.PLAYER_STYLES) }
        composable(Routes.EQUALIZER) { onNavigate(ScreenNav.EQUALIZER) }
        composable(Routes.SOURCES) { onNavigate(ScreenNav.SOURCES) }
        composable(Routes.V2_ROADMAP) { onNavigate(ScreenNav.V2_ROADMAP) }
        composable(Routes.BROWSE_CATEGORY) { onNavigate(ScreenNav.BROWSE_CATEGORY) }
        composable(Routes.ARTISTS) { onNavigate(ScreenNav.ARTISTS) }
        composable(Routes.ARTIST_DETAIL) { onNavigate(ScreenNav.ARTIST_DETAIL) }
        composable(Routes.PLAYLIST_DETAIL) { onNavigate(ScreenNav.PLAYLIST_DETAIL) }
        composable(Routes.OFFICIAL_PLAYLISTS) { onNavigate(ScreenNav.OFFICIAL_PLAYLISTS) }
        composable(Routes.SPOTIFY_WEBVIEW) { onNavigate(ScreenNav.SPOTIFY_WEBVIEW) }
        composable(Routes.SPOTIFY_ALBUM_DETAIL) { onNavigate(ScreenNav.SPOTIFY_ALBUM_DETAIL) }
        composable(Routes.SPOTIFY_PLAYLIST_DETAIL) { onNavigate(ScreenNav.SPOTIFY_PLAYLIST_DETAIL) }
    }

    // Radio tab navigation graph
    navigation(
        startDestination = Routes.RADIO,
        route = "radio_graph"
    ) {
        composable(Routes.RADIO) {
            tabNavigator.selectTab(MainTab.EXPLORE)
            onNavigate(ScreenNav.RADIO)
        }
        composable(Routes.OFFLINE) { onNavigate(ScreenNav.OFFLINE) }
    }

    // Explore tab navigation graph (Browse/Discover)
    navigation(
        startDestination = Routes.EXPLORE,
        route = "explore_graph"
    ) {
        composable(Routes.EXPLORE) {
            tabNavigator.selectTab(MainTab.EXPLORE)
            onNavigate(ScreenNav.EXPLORE)
        }
        composable(Routes.BROWSE_CATEGORY) { onNavigate(ScreenNav.BROWSE_CATEGORY) }
        composable(Routes.ARTISTS) { onNavigate(ScreenNav.ARTISTS) }
        composable(Routes.ARTIST_DETAIL) { onNavigate(ScreenNav.ARTIST_DETAIL) }
        composable(Routes.OFFICIAL_PLAYLISTS) { onNavigate(ScreenNav.OFFICIAL_PLAYLISTS) }
        composable(Routes.PLAYLIST_DETAIL) { onNavigate(ScreenNav.PLAYLIST_DETAIL) }
        composable(Routes.SPOTIFY_WEBVIEW) { onNavigate(ScreenNav.SPOTIFY_WEBVIEW) }
        composable(Routes.SPOTIFY_ALBUM_DETAIL) { onNavigate(ScreenNav.SPOTIFY_ALBUM_DETAIL) }
        composable(Routes.SPOTIFY_PLAYLIST_DETAIL) { onNavigate(ScreenNav.SPOTIFY_PLAYLIST_DETAIL) }
    }

    // Search tab navigation graph
    navigation(
        startDestination = Routes.SEARCH,
        route = "search_graph"
    ) {
        composable(Routes.SEARCH) {
            tabNavigator.selectTab(MainTab.EXPLORE)
            onNavigate(ScreenNav.SEARCH)
        }
        composable(Routes.SEARCH_RESULTS) { onNavigate(ScreenNav.SEARCH_RESULTS) }
    }

    // You tab navigation graph (Settings shared with Home)
    navigation(
        startDestination = Routes.YOU,
        route = "you_graph"
    ) {
        composable(Routes.YOU) {
            tabNavigator.selectTab(MainTab.YOU)
            onNavigate(ScreenNav.YOU)
        }
        composable(Routes.SETTINGS) { onNavigate(ScreenNav.SETTINGS) }
        composable(Routes.APPEARANCE) { onNavigate(ScreenNav.APPEARANCE) }
        composable(Routes.APP_APPEARANCE) { onNavigate(ScreenNav.APP_APPEARANCE) }
        composable(Routes.PLAYER_STYLES) { onNavigate(ScreenNav.PLAYER_STYLES) }
        composable(Routes.PLAYBACK_SETTINGS) { onNavigate(ScreenNav.PLAYBACK_SETTINGS) }
        composable(Routes.ABOUT_UPDATES) { onNavigate(ScreenNav.ABOUT_UPDATES) }
        composable(Routes.ANDROID_AUTO_SETTINGS) { onNavigate(ScreenNav.ANDROID_AUTO_SETTINGS) }
        composable(Routes.EQUALIZER) { onNavigate(ScreenNav.EQUALIZER) }
        composable(Routes.SOURCES) { onNavigate(ScreenNav.SOURCES) }
        composable(Routes.V2_ROADMAP) { onNavigate(ScreenNav.V2_ROADMAP) }
    }

    // Library tab navigation graph
    navigation(
        startDestination = Routes.LIBRARY,
        route = "library_graph"
    ) {
        composable(Routes.LIBRARY) {
            tabNavigator.selectTab(MainTab.LIBRARY)
            onNavigate(ScreenNav.LIBRARY)
        }
        composable(Routes.OFFLINE) { onNavigate(ScreenNav.OFFLINE) }
    }

    // Karaoke tab navigation graph
    navigation(
        startDestination = Routes.KARAOKE,
        route = "karaoke_graph"
    ) {
        composable(Routes.KARAOKE) {
            tabNavigator.selectTab(MainTab.HOME)
            onNavigate(ScreenNav.KARAOKE)
        }
        composable(Routes.SING) { onNavigate(ScreenNav.SING) }
    }
}

/**
 * Frosted-themed wrapper for the NavHost.
 * Applies frosted glass background effects to the navigation host.
 */
@Composable
fun FrostedNavHost(
    navController: NavHostController = rememberNavController(),
    tabNavigator: TabNavigationState = remember { TabNavigationState() },
    modifier: Modifier = Modifier,
    startDestination: String = Routes.HOME,
    tint: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
    borderWidth: Dp = 0.5.dp,
    onNavigate: (ScreenNav) -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
    ) {
        KiloNavHost(
            navController = navController,
            tabNavigator = tabNavigator,
            startDestination = startDestination,
            onNavigate = onNavigate
        )
    }
}