package com.example.kilo.models

import androidx.compose.ui.graphics.Color

/**
 * 15 Built-in App Themes for Kilo (PRD Phase 3 & 4)
 */
enum class AppTheme(
    val id: String,
    val title: String,
    val canvasBg: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color
) {
    MIDNIGHT_VIOLET("midnight_violet", "Midnight Violet", Color(0xFF090A0F), Color(0xFF171821), Color(0x33B783FF), Color(0xFFB783FF), Color(0xFF7A52C7)),
    ELECTRIC_CYAN("electric_cyan", "Electric Cyan", Color(0xFF080D14), Color(0xFF101926), Color(0x3300E5FF), Color(0xFF00E5FF), Color(0xFF00838F)),
    AMOLED_PURE_BLACK("amoled_pure_black", "AMOLED Pure Black", Color(0xFF000000), Color(0xFF121212), Color(0x33333333), Color(0xFFE0E0E0), Color(0xFF757575)),
    EMERALD_STUDIO("emerald_studio", "Emerald Studio", Color(0xFF060F0C), Color(0xFF0E1F1A), Color(0x3300E676), Color(0xFF00E676), Color(0xFF00897B)),
    CRIMSON_PULSE("crimson_pulse", "Crimson Pulse", Color(0xFF0F0607), Color(0xFF210C0E), Color(0x33FF1744), Color(0xFFFF1744), Color(0xFFD50000)),
    SUNSET_AMBER("sunset_amber", "Sunset Amber", Color(0xFF0F0A06), Color(0xFF21150B), Color(0x33FF9100), Color(0xFFFF9100), Color(0xFFFF6D00)),
    ROYAL_INDIGO("royal_indigo", "Royal Indigo", Color(0xFF080712), Color(0xFF131026), Color(0x33651FFF), Color(0xFF651FFF), Color(0xFF3D5AFE)),
    ADAPTIVE_ALBUM_ART("adaptive_album_art", "Adaptive Album Art", Color(0xFF080A0F), Color(0xFF171821), Color(0x33FFFFFF), Color(0xFFB783FF), Color(0xFF7A52C7)),
    OBSIDIAN_SLATE("obsidian_slate", "Obsidian Slate", Color(0xFF0A0C10), Color(0xFF141824), Color(0x3394A3B8), Color(0xFF94A3B8), Color(0xFF64748B)),
    NEON_CYBER("neon_cyber", "Neon Cyber", Color(0xFF05050A), Color(0xFF0F0F1A), Color(0x33F50057), Color(0xFFF50057), Color(0xFF76FF03)),
    ROSE_GOLD("rose_gold", "Rose Gold", Color(0xFF0E0A0C), Color(0xFF211419), Color(0x33FF80AB), Color(0xFFFF80AB), Color(0xFFFF4081)),
    SOLAR_FLARE("solar_flare", "Solar Flare", Color(0xFF0E0D06), Color(0xFF211E0C), Color(0x33FFEA00), Color(0xFFFFEA00), Color(0xFFFFAB00)),
    DEEP_FOREST("deep_forest", "Deep Forest", Color(0xFF050A07), Color(0xFF0C1911), Color(0x3300C853), Color(0xFF00C853), Color(0xFF1B5E20)),
    TITANIUM_GREY("titanium_grey", "Titanium Grey", Color(0xFF0C0D0E), Color(0xFF181A1C), Color(0x33B0BEC5), Color(0xFFCFD8DC), Color(0xFF90A4AE)),
    LAVENDER_DREAM("lavender_dream", "Lavender Dream", Color(0xFF0B0910), Color(0xFF181324), Color(0x33E040FB), Color(0xFFE040FB), Color(0xFFAA00FF));

    companion object {
        fun fromId(id: String): AppTheme = values().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MIDNIGHT_VIOLET
    }
}

/**
 * Selectable Player Styles for Now Playing Sheet
 */
enum class PlayerStyle(
    val id: String,
    val title: String,
    val description: String
) {
    CLASSIC_ARTWORK("classic_artwork", "Classic Artwork", "Rounded square art with centered transport controls"),
    PRISM_FULL_BLEED("prism_full_bleed", "Prism Full-Bleed", "Immersive edge-to-edge blurred backdrop with floating controls"),
    MELD_FROSTED_CARD("meld_frosted_card", "Meld Frosted Card", "Floating frosted glass media card over ambient glow"),
    YUMA_EDITORIAL("yuma_editorial", "Yuma Editorial", "Bold display typography with compact header artwork"),
    MINIMALIST_LYRICS("minimalist_lyrics", "Minimalist Lyrics-Focus", "Live lyrics primary view with compact audio controls"),
    STUDIO_WAVEFORM("studio_waveform", "Studio Waveform", "Real-time audio spectrum & audiophile stats badge");

    companion object {
        fun fromId(id: String): PlayerStyle = values().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MELD_FROSTED_CARD
    }
}

/**
 * Selectable Home Feed Layouts
 */
enum class HomeLayout(
    val id: String,
    val title: String,
    val description: String
) {
    CLASSIC_SHELVES("classic_shelves", "Classic Shelves", "Horizontal scrolling song shelves & mood rows"),
    BENTO_GRID("bento_grid", "Bento Grid", "Dynamic asymmetrical grid tiles for mixes & quick picks"),
    YUMA_EDITORIAL_FEED("yuma_editorial_feed", "Yuma Editorial Feed", "Large hero cards with bold typography & daily mixes"),
    COMPACT_DENSE_LIST("compact_dense_list", "Compact Dense List", "High-density multi-row list for power listeners"),
    QUICK_PICKS_FOCUS("quick_picks_focus", "Quick-Picks Focus", "Personalized 1-tap quick pick cards at the top");

    companion object {
        fun fromId(id: String): HomeLayout = values().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CLASSIC_SHELVES
    }
}

/**
 * Reactive state for Appearance Settings
 */
data class AppearanceUiState(
    val appTheme: AppTheme = AppTheme.MIDNIGHT_VIOLET,
    val playerStyle: PlayerStyle = PlayerStyle.MELD_FROSTED_CARD,
    val homeLayout: HomeLayout = HomeLayout.CLASSIC_SHELVES,
    val isAdaptiveTintEnabled: Boolean = true
)
