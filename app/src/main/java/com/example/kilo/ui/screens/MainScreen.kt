import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.models.MainTab
import com.example.kilo.models.ScreenNav
import com.example.kilo.models.TabNavigation
import com.example.kilo.ui.design.LocalKiloDesign
import com.example.kilo.ui.navigation.AppNavigator
import com.example.kilo.ui.navigation.KiloNavHost
import com.example.kilo.ui.navigation.TabNavigationState
import com.example.kilo.ui.navigation.isMainTab
import com.example.kilo.ui.navigation.toRoute
import com.example.kilo.ui.onboarding.TourAnchorKey
import com.example.kilo.ui.player.FloatingMiniPlayer
import com.example.kilo.ui.player.MiniPlayerState
import kotlin.math.roundToInt

import com.example.kilo.ui.components.BitChordMiniPlayer
import com.example.kilo.ui.components.KiloBottomDock

/**
 * Main screen scaffold with 6-tab bottom navigation dock & floating capsule mini player.
 */
@Composable
fun MainScreen(
    navController: androidx.navigation.NavHostController = androidx.navigation.compose.rememberNavController(),
    tabNavigator: TabNavigationState = remember { TabNavigationState() },
    currentTab: MainTab = MainTab.HOME,
    onTabSelected: (MainTab) -> Unit = {},
    currentScreen: ScreenNav = ScreenNav.HOME,
    onNavigate: (ScreenNav) -> Unit = {},
    isPlaying: Boolean = false,
    playbackProgress: Float = 0f,
    trackTitle: String = "",
    trackArtist: String = "",
    artworkBitmap: PixelMap? = null,
    onExpandPlayer: () -> Unit = {},
    onDismissPlayer: () -> Unit = {},
    onSingClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable (ScreenNav) -> Unit = { _ -> }
) {
    val design = LocalKiloDesign.current

    val showMiniPlayer = trackTitle.isNotBlank() || artworkBitmap != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(design.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Screen content
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                content(currentScreen)
            }

            // BitChord Floating Mini-Player (positioned cleanly above bottom dock with no overlaps)
            if (showMiniPlayer) {
                BitChordMiniPlayer(
                    trackTitle = trackTitle.ifBlank { "Now Playing" },
                    trackArtist = trackArtist,
                    artworkUrl = "",
                    isPlaying = isPlaying,
                    progress = playbackProgress,
                    onPlayPauseClick = onExpandPlayer,
                    onNextClick = {},
                    onPrevClick = {},
                    onSingClick = { onSingClick?.invoke() },
                    onExpandClick = onExpandPlayer,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            // Kilo 6-Tab Bottom Navigation Dock
            KiloBottomDock(
                currentTab = currentTab,
                onTabSelected = onTabSelected
            )
        }
    }
}

/**
 * Bottom navigation bar with 7 tabs: Home, Explore, Search, Radio, Library, You, Karaoke.
 */
@Composable
fun BottomNavBar(
    currentTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val design = LocalKiloDesign.current
    val accent = design.accent
    val muted = design.muted

    Surface(
        modifier = modifier
            .fillMaxWidth(),
        color = design.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp
    ) {
        NavigationBar(
            modifier = Modifier.fillMaxWidth(),
            containerColor = design.surface
        ) {
            MainTab.all.forEach { tab ->
                val isSelected = currentTab == tab
                val label = tab.label
                val icon = tab.icon
                val anchorKey = when (tab) {
                    MainTab.HOME -> TourAnchorKey.HOME_TAB
                    MainTab.EXPLORE -> TourAnchorKey.EXPLORE_TAB
                    MainTab.LIBRARY -> TourAnchorKey.LIBRARY_TAB
                    MainTab.YOU -> TourAnchorKey.YOU_TAB
                }

                val iconSize = 24.dp
                val labelStyle = if (isSelected) {
                    FontWeight.Bold
                } else {
                    FontWeight.Normal
                }

                NavigationBarItem(
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) accent else muted,
                            modifier = Modifier.size(iconSize)
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            color = if (isSelected) accent else muted,
                            fontSize = 11.sp,
                            fontWeight = labelStyle,
                            maxLines = 1
                        )
                    },
                    selected = isSelected,
                    onClick = { onTabSelected(tab) },
                    alwaysShowLabel = true,
                    modifier = Modifier.weight(1f),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = accent,
                        unselectedIconColor = muted,
                        selectedTextColor = accent,
                        unselectedTextColor = muted,
                        indicatorColor = Color.Transparent
                    )
                )
            }
        }
    }
}

/**
 * Main navigation host wrapper.
 * Integrates KiloNavHost with tab navigation state.
 */
@Composable
fun KiloNavHostWrapper(
    navController: androidx.navigation.NavHostController = androidx.navigation.compose.rememberNavController(),
    tabNavigator: TabNavigationState = remember { TabNavigationState() },
    onNavigate: (ScreenNav) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        KiloNavHost(
            navController = navController,
            tabNavigator = tabNavigator,
            onNavigate = onNavigate
        )
    }
}

/**
 * Navigation state holder with StateFlow.
 */
class NavigationStateHolder(
    initialTab: MainTab = MainTab.HOME
) {
    private val _currentTab = mutableStateOf(initialTab)
    var currentTab: MainTab by mutableStateOf(initialTab)
        private set

    private val _navigationState = TabNavigationState()
    val navigationState: TabNavigationState = _navigationState

    var currentScreen: ScreenNav by mutableStateOf(initialTab.screenNav)
        private set

    fun selectTab(tab: MainTab) {
        currentTab = tab
        _navigationState.selectTab(tab)
        currentScreen = _navigationState.getCurrentScreen()
    }

    fun navigateTo(screen: ScreenNav) {
        val parentTab = TabNavigation.getParentTab(screen)
        if (parentTab != currentTab) {
            currentTab = parentTab
            _navigationState.selectTab(parentTab)
        }
        _navigationState.push(screen)
        currentScreen = screen
    }

    fun navigateBack(): Boolean {
        val popped = _navigationState.pop()
        if (popped != null) {
            currentScreen = _navigationState.getCurrentScreen()
            return true
        }
        return false
    }
}