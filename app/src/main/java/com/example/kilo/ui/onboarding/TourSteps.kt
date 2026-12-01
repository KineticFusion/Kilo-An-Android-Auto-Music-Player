package com.example.kilo.ui.onboarding

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Defines the steps for the 4-step Quick Navigation Tour.
 * Each step targets a specific UI element with a coach mark and description.
 */
sealed interface TourStep {
    /** Unique identifier for this step */
    val id: String

    /** Title shown in the coach mark */
    val title: String

    /** Description shown in the coach mark */
    val description: String

    /** The anchor key to find the target UI element */
    val anchorKey: TourAnchorKey

    /** Position of the coach mark relative to the anchor */
    val position: CoachMarkPosition

    /** Padding around the spotlight */
    val spotlightPadding: PaddingValues

    /** Whether this is the final step */
    val isFinal: Boolean
}

/**
 * Keys for identifying UI anchors in the layout.
 * These correspond to modifiers added to target composables.
 */
enum class TourAnchorKey {
    /** Home tab in bottom navigation */
    HOME_TAB,
    /** Explore/Browse tab in bottom navigation */
    EXPLORE_TAB,
    /** Search tab in bottom navigation */
    SEARCH_TAB,
    /** Radio tab in bottom navigation */
    RADIO_TAB,
    /** Library tab in bottom navigation */
    LIBRARY_TAB,
    /** You tab in bottom navigation */
    YOU_TAB,
    /** Karaoke tab in bottom navigation */
    KARAOKE_TAB,
    /** MiniPlayer floating bar */
    MINI_PLAYER,
}

/**
 * Position of the coach mark relative to the anchor.
 */
enum class CoachMarkPosition {
    /** Above the anchor */
    TOP,
    /** Below the anchor */
    BOTTOM,
    /** To the left of the anchor */
    LEFT,
    /** To the right of the anchor */
    RIGHT,
    /** Centered on the anchor (spotlight only) */
    CENTER,
}

/**
 * Step 1: Home tab - Discover personalized music feed
 */
data class HomeTabStep(
    override val id: String = "home_tab",
    override val title: String = "Home",
    override val description: String = "Your personalized music feed with smart recommendations, mood mixes, and quick actions.",
    override val anchorKey: TourAnchorKey = TourAnchorKey.HOME_TAB,
    override val position: CoachMarkPosition = CoachMarkPosition.TOP,
    override val spotlightPadding: PaddingValues = PaddingValues(12.dp),
    override val isFinal: Boolean = false
) : TourStep

/**
 * Step 2: Explore tab - Browse categories & discover new music
 */
data class ExploreTabStep(
    override val id: String = "explore_tab",
    override val title: String = "Explore",
    override val description: String = "Browse by mood, genre, language, and artists. Discover curated playlists and new releases.",
    override val anchorKey: TourAnchorKey = TourAnchorKey.EXPLORE_TAB,
    override val position: CoachMarkPosition = CoachMarkPosition.TOP,
    override val spotlightPadding: PaddingValues = PaddingValues(12.dp),
    override val isFinal: Boolean = false
) : TourStep

/**
 * Step 3: Search tab - Find anything
 */
data class SearchTabStep(
    override val id: String = "search_tab",
    override val title: String = "Search",
    override val description: String = "Find songs, artists, albums, playlists, and radio stations instantly.",
    override val anchorKey: TourAnchorKey = TourAnchorKey.SEARCH_TAB,
    override val position: CoachMarkPosition = CoachMarkPosition.TOP,
    override val spotlightPadding: PaddingValues = PaddingValues(12.dp),
    override val isFinal: Boolean = false
) : TourStep

/**
 * Step 4: Radio tab - Live radio stations
 */
data class RadioTabStep(
    override val id: String = "radio_tab",
    override val title: String = "Radio",
    override val description: String = "Discover and tune into live radio stations from around the world. Save favorites and record.",
    override val anchorKey: TourAnchorKey = TourAnchorKey.RADIO_TAB,
    override val position: CoachMarkPosition = CoachMarkPosition.TOP,
    override val spotlightPadding: PaddingValues = PaddingValues(12.dp),
    override val isFinal: Boolean = false
) : TourStep

/**
 * Step 5: Library tab - Your collection
 */
data class LibraryTabStep(
    override val id: String = "library_tab",
    override val title: String = "Library",
    override val description: String = "Access your liked songs, playlists, artists, and albums.",
    override val anchorKey: TourAnchorKey = TourAnchorKey.LIBRARY_TAB,
    override val position: CoachMarkPosition = CoachMarkPosition.TOP,
    override val spotlightPadding: PaddingValues = PaddingValues(12.dp),
    override val isFinal: Boolean = false
) : TourStep

/**
 * Step 6: You tab + MiniPlayer - Profile & playback control
 */
data class YouTabStep(
    override val id: String = "you_tab",
    override val title: String = "You & Player",
    override val description: String = "Your profile, settings, and the MiniPlayer at the bottom gives you quick playback control.",
    override val anchorKey: TourAnchorKey = TourAnchorKey.YOU_TAB,
    override val position: CoachMarkPosition = CoachMarkPosition.TOP,
    override val spotlightPadding: PaddingValues = PaddingValues(12.dp),
    override val isFinal: Boolean = false
) : TourStep

/**
 * Step 7: Karaoke tab - Sing along with vocal removal
 */
data class KaraokeTabStep(
    override val id: String = "karaoke_tab",
    override val title: String = "Karaoke",
    override val description: String = "Sing along with real-time vocal removal, pitch shifting, and sync controls. Perfect for karaoke sessions!",
    override val anchorKey: TourAnchorKey = TourAnchorKey.KARAOKE_TAB,
    override val position: CoachMarkPosition = CoachMarkPosition.TOP,
    override val spotlightPadding: PaddingValues = PaddingValues(12.dp),
    override val isFinal: Boolean = true
) : TourStep

/**
 * Companion object to get all tour steps in order.
 * Order matches bottom navigation: Home, Browse, Search, Radio, Library, You, Karaoke
 */
object TourSteps {
    val allSteps: List<TourStep> = listOf(
        HomeTabStep(),
        ExploreTabStep(),
        SearchTabStep(),
        RadioTabStep(),
        LibraryTabStep(),
        YouTabStep(),
        KaraokeTabStep()
    )

    fun getStep(index: Int): TourStep? = allSteps.getOrNull(index)

    fun getStepById(id: String): TourStep? = allSteps.find { it.id == id }

    val stepCount = allSteps.size
}

/**
 * Configuration for the tour appearance.
 */
data class TourConfig(
    /** Background color of the overlay (semi-transparent) */
    val overlayColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.75f),

    /** Color of the spotlight ring */
    val spotlightColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.White,

    /** Width of the spotlight ring */
    val spotlightStrokeWidth: androidx.compose.ui.unit.Dp = 3.dp,

    /** Corner radius of the spotlight */
    val spotlightCornerRadius: androidx.compose.ui.unit.Dp = 16.dp,

    /** Animation duration for transitions */
    val animationDurationMs: Int = 300,

    /** Text style for titles */
    val titleFontSize: TextUnit = 18.sp,

    /** Text style for descriptions */
    val descriptionFontSize: TextUnit = 14.sp,

    /** Button colors */
    val primaryButtonColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFF9B6CFF),
    val primaryButtonTextColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.White,
    val secondaryButtonColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.15f),
    val secondaryButtonTextColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),

    /** Padding around coach mark content */
    val coachMarkPadding: PaddingValues = PaddingValues(24.dp),

    /** Max width of coach mark */
    val coachMarkMaxWidth: androidx.compose.ui.unit.Dp = 280.dp,
)