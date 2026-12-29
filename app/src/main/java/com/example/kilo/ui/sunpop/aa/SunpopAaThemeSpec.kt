package com.example.kilo.ui.sunpop.aa

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.media3.session.MediaConstants
import com.example.kilo.ui.sunpop.SunpopThemeId

/**
 * KILO v3.9.0 — 15 Official Sunpop Android Auto Theme Specs.
 * Shares exact IDs & palettes 1:1 with phone SunpopThemeId (`01`..`15`),
 * enforcing zero tilt (0f), max 4 projected AA root tabs, and auto-night to 12 · Twilight Pop.
 */
enum class AaTab(val label: String, val routeId: String) {
    HOME("Home", "aa_home"),
    MIXES("Mixes", "aa_mixes"),
    SPARK("Spark", "aa_spark"),
    LIBRARY("Library", "aa_library"),
    DOWNLOADS("Downloads", "aa_downloads"),
    OFFLINE("Offline", "aa_offline"),
    RECENTS("Recents", "aa_recents"),
    QUICK_PICKS("Quick Picks", "aa_quick_picks"),
    CAR_FINDS("Car Finds", "aa_car_finds"),
    HI_RES_FLAC("Hi-Res", "aa_hires"),
    LIKED("Liked", "aa_liked")
}

enum class AaSection {
    MIXES,
    SPEED_DIAL,
    QUICK_PICKS,
    RECENTLY_PLAYED,
    SPARK,
    ALBUMS_FLAC,
    TRACKS_LIKED,
    PLAYLISTS,
    UP_NEXT,
    CAR_FINDS,
    OFFLINE
}

enum class AaActionType(val label: String) {
    LIKE_CACHE("Like & Cache"),
    QUICK_DISCOVER("Quick Discover"),
    BEST_PART("Best Part"),
    SWITCH_SOURCE("Switch Source"),
    ENDLESS_RADIO("Endless Radio"),
    VIBE_SHIFT("Vibe Shift"),
    SHUFFLE("Shuffle"),
    REPEAT("Repeat"),
    OFFLINE_TOGGLE("Offline Toggle"),
    AUDIO_SPEC("Audio Spec")
}

enum class AaArtFrameStyle {
    STICKER_WHITE,
    CARTRIDGE,
    ARCH_TOP,
    TICKET_HEADER,
    POSTCARD,
    FROST_GLOW,
    DOUBLE_NEON,
    OFFSET_STICKER
}

enum class AaDiscPeekSide {
    RIGHT,
    LEFT,
    TOP_RIGHT,
    NONE
}

enum class AaCockpitPlayerStyle(val label: String) {
    CLASSIC_DASH("Classic Sunpop Dash"),
    FIZZ_WIDE_BAR("Fizz Wide Bar"),
    BERRY_SPLIT_FROST("Berry Split Frost"),
    MATCHA_HORIZON("Matcha Horizon"),
    ARCADE_DASH_GAUGE("Arcade Dash Gauge"),
    HORIZON_WIDE("Horizon Wide"),
    GLACIER_CHAMBER("Glacier Chamber"),
    SODA_SPLIT("Soda Split"),
    SHERBET_DECK("Sherbet Deck"),
    JUKEBOX_CONSOLE("Jukebox Console"),
    LAGOON_POSTCARD("Lagoon Postcard"),
    TWILIGHT_HALO("Twilight Halo"),
    NEON_CLOUD_HALO("Neon Cloud Halo"),
    HONEY_SATIN_DASH("Honey Satin Dash"),
    STICKER_DASH("Sticker Dash")
}

@Immutable
data class AaArtBakeConfig(
    val frameStyle: AaArtFrameStyle,
    val borderPercent: Float,
    val cornerRadiusPercent: Float,
    val discPeekSide: AaDiscPeekSide,
    val discTintStart: Color,
    val discTintEnd: Color,
    val discPeekFraction: Float = 0.24f,
    val showIndexTag: Boolean = true,
    val showSparkBadge: Boolean = false,
    val showFlacSeal: Boolean = false,
    val circularCrop: Boolean = false,
    val tiltDeg: Float = 0f // Always locked upright (0f) for road safety
)

@Immutable
data class AaThemeConfig(
    val themeId: SunpopThemeId,
    val rootTabs: List<AaTab>, // Capped at 4 tabs for AA safety
    val browseStyleHints: Map<AaSection, Int>,
    val customActionSlots: List<AaActionType>,
    val artBakeConfig: AaArtBakeConfig,
    val cockpitPlayerStyle: AaCockpitPlayerStyle,
    val autoNightThemeId: SunpopThemeId = SunpopThemeId.TWILIGHT_POP
)

object SunpopAaThemeCatalog {
    private const val GRID = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
    private const val CAT_GRID = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_CATEGORY_GRID_ITEM
    private const val LIST = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM

    fun configFor(themeId: SunpopThemeId): AaThemeConfig = when (themeId) {
        SunpopThemeId.SUNPOP_CLASSIC -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.MIXES, AaTab.SPARK, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.MIXES to CAT_GRID, AaSection.SPEED_DIAL to LIST, AaSection.RECENTLY_PLAYED to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.BEST_PART, AaActionType.SWITCH_SOURCE, AaActionType.SHUFFLE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.STICKER_WHITE, 0.04f, 0.14f, AaDiscPeekSide.RIGHT, Color(0xFF22D3EE), Color(0xFF67E8F9)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.CLASSIC_DASH
        )
        SunpopThemeId.CITRUS_FIZZ -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.SPARK, AaTab.MIXES, AaTab.LIBRARY, AaTab.OFFLINE),
            browseStyleHints = mapOf(AaSection.MIXES to GRID, AaSection.SPARK to GRID, AaSection.SPEED_DIAL to GRID, AaSection.UP_NEXT to LIST),
            customActionSlots = listOf(AaActionType.QUICK_DISCOVER, AaActionType.LIKE_CACHE, AaActionType.BEST_PART, AaActionType.ENDLESS_RADIO),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.STICKER_WHITE, 0.06f, 0.14f, AaDiscPeekSide.TOP_RIGHT, Color(0xFF38BDF8), Color(0xFFFEF08A)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.FIZZ_WIDE_BAR
        )
        SunpopThemeId.BERRY_CREAM -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.LIBRARY, AaTab.MIXES, AaTab.DOWNLOADS),
            browseStyleHints = mapOf(AaSection.MIXES to CAT_GRID, AaSection.ALBUMS_FLAC to CAT_GRID, AaSection.TRACKS_LIKED to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.SWITCH_SOURCE, AaActionType.ENDLESS_RADIO, AaActionType.REPEAT),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.FROST_GLOW, 0.05f, 0.18f, AaDiscPeekSide.RIGHT, Color(0xFFC084FC), Color(0xFFFCE7F3)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.BERRY_SPLIT_FROST
        )
        SunpopThemeId.MATCHA_BREEZE -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.DOWNLOADS, AaTab.MIXES, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.MIXES to GRID, AaSection.SPEED_DIAL to LIST, AaSection.RECENTLY_PLAYED to LIST, AaSection.OFFLINE to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.BEST_PART, AaActionType.SHUFFLE, AaActionType.OFFLINE_TOGGLE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.STICKER_WHITE, 0.025f, 0.14f, AaDiscPeekSide.RIGHT, Color(0xFF5EEAD4), Color(0xFF2DD4BF), discPeekFraction = 0.35f),
            cockpitPlayerStyle = AaCockpitPlayerStyle.MATCHA_HORIZON
        )
        SunpopThemeId.SKY_ARCADE -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.MIXES, AaTab.QUICK_PICKS, AaTab.SPARK, AaTab.HI_RES_FLAC),
            browseStyleHints = mapOf(AaSection.MIXES to CAT_GRID, AaSection.QUICK_PICKS to CAT_GRID, AaSection.UP_NEXT to LIST),
            customActionSlots = listOf(AaActionType.BEST_PART, AaActionType.QUICK_DISCOVER, AaActionType.LIKE_CACHE, AaActionType.SWITCH_SOURCE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.CARTRIDGE, 0.055f, 0.12f, AaDiscPeekSide.TOP_RIGHT, Color(0xFF00E5FF), Color(0xFF2563EB)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.ARCADE_DASH_GAUGE
        )
        SunpopThemeId.MANGO_SUNSET -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.RECENTS, AaTab.MIXES, AaTab.SPARK, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.RECENTLY_PLAYED to GRID, AaSection.MIXES to GRID, AaSection.PLAYLISTS to LIST),
            customActionSlots = listOf(AaActionType.ENDLESS_RADIO, AaActionType.LIKE_CACHE, AaActionType.BEST_PART, AaActionType.SWITCH_SOURCE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.CARTRIDGE, 0.07f, 0.14f, AaDiscPeekSide.RIGHT, Color(0xFFFBBF24), Color(0xFFFF5A26)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.HORIZON_WIDE
        )
        SunpopThemeId.MINT_GLACIER -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.HI_RES_FLAC, AaTab.MIXES, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.ALBUMS_FLAC to GRID, AaSection.MIXES to GRID, AaSection.TRACKS_LIKED to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.SWITCH_SOURCE, AaActionType.AUDIO_SPEC, AaActionType.SHUFFLE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.FROST_GLOW, 0.035f, 0.16f, AaDiscPeekSide.RIGHT, Color(0xFF67E8F9), Color(0xFFA5F3FC), showFlacSeal = true),
            cockpitPlayerStyle = AaCockpitPlayerStyle.GLACIER_CHAMBER
        )
        SunpopThemeId.PEACH_SODA -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.SPARK, AaTab.MIXES, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.MIXES to GRID, AaSection.SPEED_DIAL to LIST, AaSection.RECENTLY_PLAYED to LIST),
            customActionSlots = listOf(AaActionType.QUICK_DISCOVER, AaActionType.LIKE_CACHE, AaActionType.BEST_PART, AaActionType.SHUFFLE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.ARCH_TOP, 0.045f, 0.16f, AaDiscPeekSide.LEFT, Color(0xFFFDA4AF), Color(0xFFFB7185)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.SODA_SPLIT
        )
        SunpopThemeId.GRAPE_SHERBET -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.SPARK, AaTab.MIXES, AaTab.LIBRARY, AaTab.DOWNLOADS),
            browseStyleHints = mapOf(AaSection.SPARK to LIST, AaSection.MIXES to GRID),
            customActionSlots = listOf(AaActionType.QUICK_DISCOVER, AaActionType.VIBE_SHIFT, AaActionType.LIKE_CACHE, AaActionType.SWITCH_SOURCE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.CARTRIDGE, 0.05f, 0.14f, AaDiscPeekSide.RIGHT, Color(0xFFA78BFA), Color(0xFFEC4899), showSparkBadge = true),
            cockpitPlayerStyle = AaCockpitPlayerStyle.SHERBET_DECK
        )
        SunpopThemeId.BANANA_SPLIT -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.MIXES, AaTab.LIKED, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.MIXES to GRID, AaSection.TRACKS_LIKED to GRID, AaSection.UP_NEXT to LIST, AaSection.PLAYLISTS to LIST),
            customActionSlots = listOf(AaActionType.BEST_PART, AaActionType.LIKE_CACHE, AaActionType.SHUFFLE, AaActionType.REPEAT),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.TICKET_HEADER, 0.045f, 0.12f, AaDiscPeekSide.RIGHT, Color(0xFFFDE047), Color(0xFFF43F5E)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.JUKEBOX_CONSOLE
        )
        SunpopThemeId.TROPICAL_SPLASH -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.MIXES, AaTab.CAR_FINDS, AaTab.OFFLINE),
            browseStyleHints = mapOf(AaSection.MIXES to GRID, AaSection.CAR_FINDS to GRID, AaSection.RECENTLY_PLAYED to LIST, AaSection.OFFLINE to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.ENDLESS_RADIO, AaActionType.SWITCH_SOURCE, AaActionType.BEST_PART),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.POSTCARD, 0.06f, 0.12f, AaDiscPeekSide.RIGHT, Color(0xFF2DD4BF), Color(0xFF0D9488)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.LAGOON_POSTCARD
        )
        SunpopThemeId.TWILIGHT_POP -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.MIXES, AaTab.SPARK, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.MIXES to CAT_GRID, AaSection.SPEED_DIAL to LIST, AaSection.UP_NEXT to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.BEST_PART, AaActionType.SWITCH_SOURCE, AaActionType.SHUFFLE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.FROST_GLOW, 0.04f, 0.14f, AaDiscPeekSide.RIGHT, Color(0xFF22D3EE), Color(0xFFFF6B4A)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.TWILIGHT_HALO,
            autoNightThemeId = SunpopThemeId.TWILIGHT_POP
        )
        SunpopThemeId.NEON_CLOUD -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.SPARK, AaTab.MIXES, AaTab.HOME, AaTab.LIBRARY),
            browseStyleHints = mapOf(AaSection.MIXES to GRID, AaSection.SPARK to GRID, AaSection.SPEED_DIAL to LIST),
            customActionSlots = listOf(AaActionType.QUICK_DISCOVER, AaActionType.LIKE_CACHE, AaActionType.SWITCH_SOURCE, AaActionType.BEST_PART),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.DOUBLE_NEON, 0.045f, 0.16f, AaDiscPeekSide.RIGHT, Color(0xFF00F0FF), Color(0xFFEC4899)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.NEON_CLOUD_HALO
        )
        SunpopThemeId.HONEY_OAT -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.RECENTS, AaTab.MIXES, AaTab.LIBRARY, AaTab.OFFLINE),
            browseStyleHints = mapOf(AaSection.RECENTLY_PLAYED to GRID, AaSection.MIXES to LIST, AaSection.OFFLINE to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.SHUFFLE, AaActionType.BEST_PART, AaActionType.SWITCH_SOURCE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.STICKER_WHITE, 0.045f, 0.14f, AaDiscPeekSide.RIGHT, Color(0xFFD97706), Color(0xFF92400E)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.HONEY_SATIN_DASH
        )
        SunpopThemeId.PAPER_STICKER -> AaThemeConfig(
            themeId = themeId,
            rootTabs = listOf(AaTab.HOME, AaTab.SPARK, AaTab.MIXES, AaTab.DOWNLOADS),
            browseStyleHints = mapOf(AaSection.MIXES to CAT_GRID, AaSection.SPEED_DIAL to LIST, AaSection.OFFLINE to LIST),
            customActionSlots = listOf(AaActionType.LIKE_CACHE, AaActionType.BEST_PART, AaActionType.QUICK_DISCOVER, AaActionType.SWITCH_SOURCE),
            artBakeConfig = AaArtBakeConfig(AaArtFrameStyle.OFFSET_STICKER, 0.06f, 0.12f, AaDiscPeekSide.RIGHT, Color(0xFF38BDF8), Color(0xFFF472B6)),
            cockpitPlayerStyle = AaCockpitPlayerStyle.STICKER_DASH
        )
    }

    /** Resolves safe Day/Night AA theme (defaults to 12 · Twilight Pop in Night Mode). */
    fun resolveForAuto(
        userTheme: SunpopThemeId,
        isNightMode: Boolean,
        autoNightEnabled: Boolean = true
    ): AaThemeConfig {
        val effective = if (isNightMode && autoNightEnabled && !userTheme.isDark) {
            SunpopThemeId.TWILIGHT_POP
        } else userTheme
        return configFor(effective)
    }

    /** Injects Media3 CONTENT_STYLE hints matching the active Sunpop AA theme. */
    fun buildBrowseStyleExtras(config: AaThemeConfig): android.os.Bundle = android.os.Bundle().apply {
        putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
        putInt(
            MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
            config.browseStyleHints[AaSection.MIXES] ?: CAT_GRID
        )
        putInt(
            MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
            config.browseStyleHints[AaSection.SPEED_DIAL] ?: LIST
        )
    }
}
