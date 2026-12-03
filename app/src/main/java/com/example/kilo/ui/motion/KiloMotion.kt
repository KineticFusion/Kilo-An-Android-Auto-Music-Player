package com.example.kilo.ui.motion

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

val Context.kiloMotionDataStore: DataStore<Preferences> by preferencesDataStore(name = "kilo_motion_prefs")

enum class MotionPreset(
    val id: String,
    val displayName: String,
    val category: String,
    val tagline: String
) {
    PRISM_FLUID("prism_fluid", "Smooth", "Feel", "Gentle springy motion everywhere"),
    MELD_MAGNETIC("meld_magnetic", "Snap", "Speed", "Fast, punchy button & card feel"),
    VINYL_TURNTABLE("vinyl_turntable", "Spin", "Movement", "Rotates album art like a vinyl"),
    BITCHORD_HYPERSNAP("bitchord_hypersnap", "Crisp", "Speed", "Instant, zero-bounce response"),
    ZERO_GRAVITY("zero_gravity", "Float", "Movement", "Slowly bobs artwork up and down"),
    SPECTRUM_PULSE("spectrum_pulse", "Pulse", "Movement", "Breathes in time with the beat"),
    YUMA_EDITORIAL("yuma_editorial", "Glide", "Feel", "Silky, weighted slide curves"),
    ORIGAMI_FOLD("origami_fold", "Tilt", "Movement", "Subtle 3D tilt while playing"),
    LIQUID_MERCURY("liquid_mercury", "Bounce", "Feel", "Playful, elastic spring bounce"),
    CYBER_SCANLINE("cyber_scanline", "Sway", "Movement", "Smooth left-right pendulum sway"),
    ZEN_SILK_DISSOLVE("zen_silk_dissolve", "Calm", "Speed", "Soft, slow cinematic fades"),
    CASCADE_RIPPLE("cascade_ripple", "Wave", "Movement", "Gentle rolling 3D wave motion"),
    BREATHE("breathe", "Breathe", "Movement", "Steady slow zoom in and out"),
    WOBBLE("wobble", "Wobble", "Movement", "Playful rhythmic side-to-side tilt"),
    ORBIT("orbit", "Orbit", "Movement", "Circular floating drift motion"),
    STILL("still", "Still", "Speed", "No idle movement on album art");

    companion object {
        fun fromId(id: String?): MotionPreset = entries.firstOrNull { it.id == id } ?: PRISM_FLUID
    }
}

enum class ArtworkSkipTransition(val id: String, val displayName: String) {
    COVER_FLOW_3D("cover_flow_3d", "Coverflow"),
    VINYL_SLEEVE("vinyl_sleeve", "Slide"),
    LIQUID_CROSSFADE("liquid_crossfade", "Fade"),
    ELASTIC_POP("elastic_pop", "Pop"),
    CUBE_ROTATE_3D("cube_rotate_3d", "Cube"),
    STACK_SHUFFLE("stack_shuffle", "Stack"),
    FLIP_CARD("flip_card", "Flip"),
    ZOOM_BURST("zoom_burst", "Zoom"),
    DROP_IN("drop_in", "Drop"),
    SPIN_SWAP("spin_swap", "Twirl");

    companion object {
        fun fromId(id: String?): ArtworkSkipTransition = entries.firstOrNull { it.id == id } ?: COVER_FLOW_3D
    }
}

enum class SeekBarMotionStyle(val id: String, val displayName: String) {
    CLASSIC_HAIRLINE("classic_hairline", "Line"),
    LIQUID_SQUIGGLY("liquid_squiggly", "Wave"),
    BEAT_PULSE_BAR("beat_pulse_bar", "Glow"),
    EQUALIZER_DASH("equalizer_dash", "Bars"),
    DOTS_TRAIL("dots_trail", "Dots"),
    RIBBON_FILL("ribbon_fill", "Ribbon");

    companion object {
        fun fromId(id: String?): SeekBarMotionStyle = entries.firstOrNull { it.id == id } ?: LIQUID_SQUIGGLY
    }
}

@Immutable
data class KiloMotionConfig(
    val preset: MotionPreset = MotionPreset.PRISM_FLUID,
    val artworkSkip: ArtworkSkipTransition = ArtworkSkipTransition.COVER_FLOW_3D,
    val seekBarStyle: SeekBarMotionStyle = SeekBarMotionStyle.LIQUID_SQUIGGLY,
    val speedScale: Float = 1.0f,
    val listCascadeEnabled: Boolean = true,
    val audioGlowEnabled: Boolean = true,
    val sharedMorphEnabled: Boolean = true,
    val activeBundleId: String = "prism_signature"
) {
    fun springSpec(): SpringSpec<Float> = when (preset) {
        MotionPreset.PRISM_FLUID -> spring(dampingRatio = 0.84f, stiffness = 360f / speedScale)
        MotionPreset.MELD_MAGNETIC -> spring(dampingRatio = 0.72f, stiffness = 520f / speedScale)
        MotionPreset.VINYL_TURNTABLE -> spring(dampingRatio = 0.88f, stiffness = 280f / speedScale)
        MotionPreset.BITCHORD_HYPERSNAP -> spring(dampingRatio = 1.0f, stiffness = 750f / speedScale)
        MotionPreset.ZERO_GRAVITY -> spring(dampingRatio = 0.78f, stiffness = 240f / speedScale)
        MotionPreset.SPECTRUM_PULSE -> spring(dampingRatio = 0.76f, stiffness = 420f / speedScale)
        MotionPreset.YUMA_EDITORIAL -> spring(dampingRatio = 0.90f, stiffness = 320f / speedScale)
        MotionPreset.ORIGAMI_FOLD -> spring(dampingRatio = 0.80f, stiffness = 340f / speedScale)
        MotionPreset.LIQUID_MERCURY -> spring(dampingRatio = 0.62f, stiffness = 310f / speedScale)
        MotionPreset.CYBER_SCANLINE -> spring(dampingRatio = 0.96f, stiffness = 620f / speedScale)
        MotionPreset.ZEN_SILK_DISSOLVE -> spring(dampingRatio = 0.94f, stiffness = 210f / speedScale)
        MotionPreset.CASCADE_RIPPLE -> spring(dampingRatio = 0.74f, stiffness = 400f / speedScale)
        MotionPreset.BREATHE -> spring(dampingRatio = 0.86f, stiffness = 260f / speedScale)
        MotionPreset.WOBBLE -> spring(dampingRatio = 0.58f, stiffness = 350f / speedScale)
        MotionPreset.ORBIT -> spring(dampingRatio = 0.82f, stiffness = 280f / speedScale)
        MotionPreset.STILL -> spring(dampingRatio = 1.0f, stiffness = 800f / speedScale)
    }

    fun durationMs(baseMs: Int = 220): Int = (baseMs * speedScale).roundToInt().coerceIn(80, 900)

    fun editorialEasing() = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f)

    fun screenTween() = when (preset) {
        MotionPreset.YUMA_EDITORIAL -> tween<Float>(durationMs(320), easing = editorialEasing())
        MotionPreset.ZEN_SILK_DISSOLVE -> tween<Float>(durationMs(420), easing = LinearOutSlowInEasing)
        MotionPreset.BITCHORD_HYPERSNAP -> tween<Float>(durationMs(150), easing = FastOutSlowInEasing)
        MotionPreset.CYBER_SCANLINE -> tween<Float>(durationMs(180), easing = FastOutSlowInEasing)
        else -> tween<Float>(durationMs(240), easing = FastOutSlowInEasing)
    }
}

val LocalKiloMotion = compositionLocalOf { KiloMotionConfig() }

object MotionStore {
    private val KEY_PRESET = stringPreferencesKey("motion_preset")
    private val KEY_SKIP = stringPreferencesKey("artwork_skip")
    private val KEY_SEEK = stringPreferencesKey("seek_bar_style")
    private val KEY_SPEED = floatPreferencesKey("speed_scale")
    private val KEY_CASCADE = booleanPreferencesKey("list_cascade")
    private val KEY_GLOW = booleanPreferencesKey("audio_glow")
    private val KEY_MORPH = booleanPreferencesKey("shared_morph")
    private val KEY_BUNDLE = stringPreferencesKey("active_bundle")

    fun observe(context: Context): Flow<KiloMotionConfig> =
        context.applicationContext.kiloMotionDataStore.data.map { prefs ->
            KiloMotionConfig(
                preset = MotionPreset.fromId(prefs[KEY_PRESET]),
                artworkSkip = ArtworkSkipTransition.fromId(prefs[KEY_SKIP]),
                seekBarStyle = SeekBarMotionStyle.fromId(prefs[KEY_SEEK]),
                speedScale = prefs[KEY_SPEED] ?: 1.0f,
                listCascadeEnabled = prefs[KEY_CASCADE] ?: true,
                audioGlowEnabled = prefs[KEY_GLOW] ?: true,
                sharedMorphEnabled = prefs[KEY_MORPH] ?: true,
                activeBundleId = prefs[KEY_BUNDLE] ?: "prism_signature"
            )
        }

    suspend fun save(context: Context, config: KiloMotionConfig) {
        context.applicationContext.kiloMotionDataStore.edit { prefs ->
            prefs[KEY_PRESET] = config.preset.id
            prefs[KEY_SKIP] = config.artworkSkip.id
            prefs[KEY_SEEK] = config.seekBarStyle.id
            prefs[KEY_SPEED] = config.speedScale
            prefs[KEY_CASCADE] = config.listCascadeEnabled
            prefs[KEY_GLOW] = config.audioGlowEnabled
            prefs[KEY_MORPH] = config.sharedMorphEnabled
            prefs[KEY_BUNDLE] = config.activeBundleId
        }
    }
}

/**
 * GPU-only staggered list / shelf cascade modifier.
 * Animates alpha and translationY via Modifier.graphicsLayer without invalidating layout.
 */
fun Modifier.kiloCascadeItem(
    index: Int,
    triggerKey: Any = Unit
): Modifier = composed {
    val motion = LocalKiloMotion.current
    if (!motion.listCascadeEnabled) return@composed this
    val progress = remember(triggerKey) { Animatable(0f) }
    LaunchedEffect(triggerKey) {
        val delayMs = (index.coerceIn(0, 12) * 32L * motion.speedScale).toLong()
        kotlinx.coroutines.delay(delayMs)
        progress.animateTo(1f, animationSpec = motion.springSpec())
    }
    this.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 28f
        if (motion.preset == MotionPreset.CASCADE_RIPPLE || motion.preset == MotionPreset.ELASTIC_POP_ITEM_UNUSED) {
            val s = 0.94f + 0.06f * p
            scaleX = s
            scaleY = s
        }
    }
}

private val MotionPreset.Companion.ELASTIC_POP_ITEM_UNUSED: MotionPreset
    get() = MotionPreset.LIQUID_MERCURY
