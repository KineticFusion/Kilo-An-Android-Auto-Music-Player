package com.example.kilo.ui.sunpop

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * KILO v3.9.0 — 5 Customizable Full-Screen Player Styles & Modular Deck Builder (PRD Page 7 & Plate 2).
 */
enum class SunpopPlayerStyleId(val label: String, val subtitle: String) {
    SUNPOP_TOYETIC("Sunpop Toyetic", "Playful 3D Acrylic & Spring Motion"),
    ACRYLIC_GLASS("Acrylic Glass", "Refractive Clear Glass & Caustic Blur"),
    VINYL_DECK("Vinyl Deck", "Analog Turntable & 33/45 RPM"),
    EDITORIAL_POSTER("Editorial Poster", "Magazine Display & Living Lyrics"),
    DRIVE_FOCUS("Drive Focus", "Oversized 72dp One-Thumb Car Deck"),
    CLASSIC_STUDIO("Sunpop Clean", "Minimal Sunpop Controls & Fast Focus")
}

enum class ArtworkShapeOption(val label: String) {
    SQUIRCLE("Squircle"),
    CIRCLE_DISC("Disc"),
    SHARP_EDITORIAL("Editorial"),
    FULL_BLEED("Full-Bleed")
}

enum class SeekbarStyleOption(val label: String) {
    GLOSSY_WAVY("Glossy Wavy"),
    WAVEFORM("Waveform"),
    MINIMAL_FLAT("Minimal Hairline")
}

data class DeckRecipeConfig(
    val styleId: SunpopPlayerStyleId = SunpopPlayerStyleId.SUNPOP_TOYETIC,
    val artworkShape: ArtworkShapeOption = ArtworkShapeOption.SQUIRCLE,
    val seekbarStyle: SeekbarStyleOption = SeekbarStyleOption.GLOSSY_WAVY,
    val showSpecStrip: Boolean = true,
    val showSparkBadge: Boolean = true,
    val useSunpopOverlay: Boolean = true,
    val useThemeMatchedPlayer: Boolean = true
)

object PlayerStyleManager {
    private const val PREFS = "kilo_player_style_v3"
    private const val KEY_STYLE = "style_id"
    private const val KEY_ART = "art_shape"
    private const val KEY_SEEK = "seek_style"
    private const val KEY_SPEC = "show_spec"
    private const val KEY_SPARK = "show_spark"
    private const val KEY_OVERLAY = "use_sunpop_overlay"
    private const val KEY_MATCH_THEME = "use_theme_matched_player"

    private val _recipe = MutableStateFlow(DeckRecipeConfig())
    val recipe: StateFlow<DeckRecipeConfig> = _recipe.asStateFlow()

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val style = SunpopPlayerStyleId.entries.firstOrNull { it.name == p.getString(KEY_STYLE, "") }
            ?: SunpopPlayerStyleId.SUNPOP_TOYETIC
        val art = ArtworkShapeOption.entries.firstOrNull { it.name == p.getString(KEY_ART, "") }
            ?: ArtworkShapeOption.SQUIRCLE
        val seek = SeekbarStyleOption.entries.firstOrNull { it.name == p.getString(KEY_SEEK, "") }
            ?: SeekbarStyleOption.GLOSSY_WAVY
        _recipe.value = DeckRecipeConfig(
            styleId = style,
            artworkShape = art,
            seekbarStyle = seek,
            showSpecStrip = p.getBoolean(KEY_SPEC, true),
            showSparkBadge = p.getBoolean(KEY_SPARK, true),
            useSunpopOverlay = p.getBoolean(KEY_OVERLAY, true),
            useThemeMatchedPlayer = p.getBoolean(KEY_MATCH_THEME, true)
        )
    }

    fun update(context: Context, updated: DeckRecipeConfig) {
        _recipe.value = updated
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STYLE, updated.styleId.name)
            .putString(KEY_ART, updated.artworkShape.name)
            .putString(KEY_SEEK, updated.seekbarStyle.name)
            .putBoolean(KEY_SPEC, updated.showSpecStrip)
            .putBoolean(KEY_SPARK, updated.showSparkBadge)
            .putBoolean(KEY_OVERLAY, updated.useSunpopOverlay)
            .putBoolean(KEY_MATCH_THEME, updated.useThemeMatchedPlayer)
            .apply()
    }

    fun selectStyle(context: Context, styleId: SunpopPlayerStyleId) {
        // Keep user inside the Sunpop player deck so Player Studio never drops back to the old v3.8.1 UI.
        PlayerRecipeManager.update(context, PlayerRecipeManager.recipe.value.copy(active = false))
        update(
            context,
            _recipe.value.copy(
                styleId = styleId,
                useSunpopOverlay = true,
                useThemeMatchedPlayer = false
            )
        )
    }

    fun enableThemeMatched(context: Context) {
        PlayerRecipeManager.update(context, PlayerRecipeManager.recipe.value.copy(active = false))
        update(
            context,
            _recipe.value.copy(
                useSunpopOverlay = true,
                useThemeMatchedPlayer = true
            )
        )
    }
}
