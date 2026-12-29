package com.example.kilo.ui.sunpop

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

enum class MaterialFinish(val label: String) {
    CLEAR_GLASS("Clear Glass"),
    MILKY_FROST("Milky Frost"),
    MATTE_ACRYLIC("Matte Toy"),
    FLAT_ZERO_BLUR("Zero-Blur")
}

enum class ShadowStyle(val label: String) {
    COLORED_SUNLIGHT("Colored"),
    SOFT_AMBIENT("Soft"),
    HARD_COMIC_LIP("Sticker"),
    FLAT("Flat")
}

enum class MotionPreset(val label: String, val allowTilt: Boolean, val allowBounce: Boolean) {
    FULL_TOY("Full Bounce", true, true),
    BALANCED("Balanced", true, true),
    CALM("Calm", false, false),
    REDUCED("Reduced", false, false)
}

enum class DynamicModeSchedule(val label: String) {
    ALWAYS_LIGHT("Always Light"),
    SUNPOP_DAY_TWILIGHT_NIGHT("Auto Day/Night"),
    ALWAYS_DARK("Always Dark"),
    AA_HEADLIGHTS_ONLY("AA Night Only")
}

@Immutable
data class ThemeStudioConfig(
    val themeId: SunpopThemeId = SunpopThemeId.SUNPOP_CLASSIC,
    val materialFinish: MaterialFinish = MaterialFinish.CLEAR_GLASS,
    val albumColorBleed: Float = 0.35f,
    val sunlightGlowIntensity: Float = 0.85f,
    val shadowStyle: ShadowStyle = ShadowStyle.COLORED_SUNLIGHT,
    val motionPreset: MotionPreset = MotionPreset.FULL_TOY,
    val dynamicSchedule: DynamicModeSchedule = DynamicModeSchedule.ALWAYS_LIGHT,
    val autoPairLayoutAndPlayer: Boolean = true
)

@Immutable
data class SunpopPalette(
    val id: SunpopThemeId,
    val spec: SunpopThemeSpec,
    val isDark: Boolean,
    val canvas: Color,
    val canvasStops: List<Color>,
    val elevated: Color,
    val glassFill: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val sunlightGlow: Color,
    val ink: Color,
    val mutedInk: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentTertiary: Color,
    val ctaFill: Color,
    val ctaLip: Color,
    val sparkLime: Color,
    val sparkInk: Color,
    val discStops: List<Color>,
    val dockActive: Color,
    val dockBar: Color,
    val mixFrames: List<SunpopMixFrame>,
    val floorShadow: Color,
    val cardBorder: Color,
    val config: ThemeStudioConfig
)

/** Guaranteed readable ink (dark navy or crisp white) on ANY user-picked background color. */
fun contrastOnColor(background: Color): Color {
    val dark = Color(0xFF141926)
    val light = Color(0xFFFFFFFF)
    val bgLum = background.luminance()
    val dRatio = (max(bgLum, dark.luminance()) + 0.05f) / (min(bgLum, dark.luminance()) + 0.05f)
    val lRatio = (max(bgLum, light.luminance()) + 0.05f) / (min(bgLum, light.luminance()) + 0.05f)
    return if (dRatio >= lRatio) dark else light
}

/** WCAG AA Luminance Contrast Guard (>= 4.5:1 for body text). */
fun ensureReadableInk(background: Color, preferredInk: Color, minRatio: Float = 4.5f): Color {
    fun contrastRatio(a: Color, b: Color): Float {
        val l1 = a.luminance()
        val l2 = b.luminance()
        return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
    }
    if (contrastRatio(background, preferredInk) >= minRatio) return preferredInk
    val darkInk = Color(0xFF141926)
    val lightInk = Color(0xFFF4F7FC)
    return if (contrastRatio(background, darkInk) >= contrastRatio(background, lightInk)) darkInk else lightInk
}

fun buildSunpopPalette(
    config: ThemeStudioConfig,
    isSystemNight: Boolean = false,
    isAndroidAutoNight: Boolean = false
): SunpopPalette {
    val effectiveId = when {
        isAndroidAutoNight -> SunpopThemeId.TWILIGHT_POP
        config.dynamicSchedule == DynamicModeSchedule.SUNPOP_DAY_TWILIGHT_NIGHT &&
            isSystemNight && !config.themeId.isDark -> SunpopThemeId.TWILIGHT_POP
        config.dynamicSchedule == DynamicModeSchedule.ALWAYS_DARK &&
            !config.themeId.isDark -> SunpopThemeId.TWILIGHT_POP
        config.dynamicSchedule == DynamicModeSchedule.ALWAYS_LIGHT &&
            config.themeId.isDark -> SunpopThemeId.SUNPOP_CLASSIC
        else -> config.themeId
    }

    val spec = effectiveId.spec
    val finishScale = when (config.materialFinish) {
        MaterialFinish.CLEAR_GLASS -> spec.cardAlpha
        MaterialFinish.MILKY_FROST -> (spec.cardAlpha + 0.08f).coerceAtMost(0.95f)
        MaterialFinish.MATTE_ACRYLIC -> 0.98f
        MaterialFinish.FLAT_ZERO_BLUR -> 1.0f
    }
    val glowScale = if (isAndroidAutoNight) {
        (config.sunlightGlowIntensity * 0.55f).coerceIn(0f, 0.55f)
    } else config.sunlightGlowIntensity.coerceIn(0f, 1f)

    val primaryCanvas = spec.canvasStops.first()
    val effectiveMixA = spec.mixFrames.getOrNull(1)?.start ?: spec.ctaFill
    val effectiveMixB = spec.mixFrames.getOrNull(2)?.start ?: spec.discStops.first()
    val effectiveMixC = spec.discStops.first()
    val glowTint = if (spec.isDark) {
        spec.ctaFill.copy(alpha = 0.28f * glowScale)
    } else {
        spec.canvasStops.last().copy(alpha = 0.85f * glowScale)
    }

    val effectiveShadow = when {
        config.shadowStyle == ShadowStyle.FLAT -> Color.Transparent
        spec.isDark -> spec.ctaFill.copy(alpha = spec.shadowBloomAlpha)
        else -> spec.ctaFill.copy(alpha = spec.shadowBloomAlpha * 0.72f)
    }

    return SunpopPalette(
        id = effectiveId,
        spec = spec,
        isDark = spec.isDark,
        canvas = primaryCanvas,
        canvasStops = spec.canvasStops,
        elevated = spec.cardColor.copy(alpha = finishScale),
        glassFill = spec.cardColor.copy(alpha = finishScale.coerceAtMost(if (spec.isDark) 0.86f else 0.94f)),
        rimTop = Color.White.copy(alpha = if (spec.isDark) 0.22f else 0.94f),
        rimBottom = if (spec.isDark) {
            Color(0xFF141933).copy(alpha = 0.60f)
        } else {
            spec.ink.copy(alpha = if (spec.hardStickerShadow) 0.22f else 0.11f)
        },
        sunlightGlow = glowTint,
        ink = ensureReadableInk(primaryCanvas, spec.ink, minRatio = 7.0f),
        mutedInk = ensureReadableInk(primaryCanvas, spec.mutedInk, minRatio = 4.6f),
        accentPrimary = effectiveMixA,
        accentSecondary = effectiveMixB,
        accentTertiary = effectiveMixC,
        ctaFill = spec.ctaFill,
        ctaLip = spec.ctaLip,
        sparkLime = spec.sparkFill,
        sparkInk = spec.sparkInk,
        discStops = spec.discStops,
        dockActive = spec.dockActive,
        dockBar = spec.dockBar,
        mixFrames = spec.mixFrames,
        floorShadow = effectiveShadow,
        cardBorder = if (spec.isDark) Color.White.copy(alpha = 0.20f) else Color.White,
        config = config
    )
}

val LocalSunpopPalette = compositionLocalOf { buildSunpopPalette(ThemeStudioConfig()) }

object SunpopThemeManager {
    private const val PREFS = "kilo_sunpop_theme_v3"
    private const val KEY_JSON = "theme_studio_config"

    private val _config = MutableStateFlow(ThemeStudioConfig())
    val config: StateFlow<ThemeStudioConfig> = _config.asStateFlow()

    fun load(context: Context) {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return
        importJson(raw)?.let { _config.value = it }
    }

    fun update(context: Context, updated: ThemeStudioConfig) {
        _config.value = updated
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_JSON, exportJson(updated)).apply()
    }

    fun selectPreset(context: Context, id: SunpopThemeId) {
        val cur = _config.value
        val nextSchedule = when {
            id.isDark && cur.dynamicSchedule == DynamicModeSchedule.ALWAYS_LIGHT -> DynamicModeSchedule.ALWAYS_DARK
            !id.isDark && cur.dynamicSchedule == DynamicModeSchedule.ALWAYS_DARK -> DynamicModeSchedule.ALWAYS_LIGHT
            else -> cur.dynamicSchedule
        }
        update(context, cur.copy(themeId = id, dynamicSchedule = nextSchedule))
    }

    fun exportJson(cfg: ThemeStudioConfig = _config.value): String = JSONObject()
        .put("schema", 3)
        .put("themeId", cfg.themeId.name)
        .put("materialFinish", cfg.materialFinish.name)
        .put("albumColorBleed", cfg.albumColorBleed.toDouble())
        .put("sunlightGlowIntensity", cfg.sunlightGlowIntensity.toDouble())
        .put("shadowStyle", cfg.shadowStyle.name)
        .put("motionPreset", cfg.motionPreset.name)
        .put("dynamicSchedule", cfg.dynamicSchedule.name)
        .put("autoPairLayoutAndPlayer", cfg.autoPairLayoutAndPlayer)
        .toString()

    fun importJson(raw: String): ThemeStudioConfig? = runCatching {
        val o = JSONObject(raw)
        ThemeStudioConfig(
            themeId = SunpopThemeId.fromLegacyOrName(o.optString("themeId")),
            materialFinish = MaterialFinish.entries.firstOrNull { it.name == o.optString("materialFinish") } ?: MaterialFinish.CLEAR_GLASS,
            albumColorBleed = o.optDouble("albumColorBleed", 0.35).toFloat().coerceIn(0f, 1f),
            sunlightGlowIntensity = o.optDouble("sunlightGlowIntensity", 0.85).toFloat().coerceIn(0f, 1f),
            shadowStyle = ShadowStyle.entries.firstOrNull { it.name == o.optString("shadowStyle") } ?: ShadowStyle.COLORED_SUNLIGHT,
            motionPreset = MotionPreset.entries.firstOrNull { it.name == o.optString("motionPreset") } ?: MotionPreset.FULL_TOY,
            dynamicSchedule = DynamicModeSchedule.entries.firstOrNull { it.name == o.optString("dynamicSchedule") } ?: DynamicModeSchedule.ALWAYS_LIGHT,
            autoPairLayoutAndPlayer = o.optBoolean("autoPairLayoutAndPlayer", true)
        )
    }.getOrNull()

    @Composable
    fun resolveCurrentPalette(configuration: Configuration): SunpopPalette {
        val isNight = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return buildSunpopPalette(_config.value, isSystemNight = isNight)
    }
}
