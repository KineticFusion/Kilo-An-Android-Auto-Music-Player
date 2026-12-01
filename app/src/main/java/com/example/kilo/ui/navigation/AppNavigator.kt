package com.example.kilo.ui.navigation

import androidx.compose.animation.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.example.kilo.models.ScreenNav
import com.example.kilo.models.TabNavigation
import com.example.kilo.ui.animation.KiloAnimationSystem
import com.example.kilo.ui.navigation.KiloNavHost
import com.example.kilo.ui.navigation.Routes

/**
 * AppNavigator - BitChord-style navigation stack for modals and detail screens.
 *
 * Interleaves tab-based content with modal overlay stacks.
 * Handles the logic for pushing/popping detail screens onto the main host.
 */
class AppNavigator(
    val navController: NavHostController,
    val tabNavigator: TabNavigationState
) {
    fun navigateTo(screen: ScreenNav) {
        // Implementation for tab switching vs modal pushing
        if (screen.isMainTab) {
            tabNavigator.selectTab(TabNavigation.getParentTab(screen))
            navController.navigate(screen.toRoute()) {
                popUpTo(navController.graph.startDestinationId) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            // Push to detail stack
            tabNavigator.push(screen)
            navController.navigate(screen.toRoute())
        }
    }

    fun goBack() {
        if (tabNavigator.canPop()) {
            tabNavigator.pop()
            navController.popBackStack()
        }
    }
}

/**
 * Main application navigation host with interleaved modal/detail stacks.
 */
@Composable
fun AppNavigatorHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    tabNavigator: TabNavigationState = remember { TabNavigationState() },
    startDestination: String = Routes.HOME,
    onNavigate: (ScreenNav) -> Unit = {}
) {
    Box(modifier = modifier.fillMaxSize()) {
        KiloNavHost(
            navController = navController,
            tabNavigator = tabNavigator,
            startDestination = startDestination,
            onNavigate = onNavigate
        )
    }
}
