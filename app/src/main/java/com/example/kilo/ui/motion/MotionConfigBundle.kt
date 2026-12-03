package com.example.kilo.ui.motion

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

data class MotionConfigBundle(
    val id: String,
    val name: String,
    val badge: String,
    val config: KiloMotionConfig
) {
    val summary: String
        get() = "${config.preset.displayName} \u00B7 ${config.artworkSkip.displayName} \u00B7 ${config.seekBarStyle.displayName}"
}

object MotionConfigBundles {
    private val KEY_CUSTOM_BUNDLE = stringPreferencesKey("custom_motion_bundle_json")

    val builtIn: List<MotionConfigBundle> = listOf(
        MotionConfigBundle(
            id = "prism_signature",
            name = "Smooth Default",
            badge = "Default",
            config = KiloMotionConfig(
                preset = MotionPreset.PRISM_FLUID,
                artworkSkip = ArtworkSkipTransition.COVER_FLOW_3D,
                seekBarStyle = SeekBarMotionStyle.LIQUID_SQUIGGLY,
                speedScale = 1.0f,
                listCascadeEnabled = true,
                audioGlowEnabled = true,
                sharedMorphEnabled = true,
                activeBundleId = "prism_signature"
            )
        ),
        MotionConfigBundle(
            id = "meld_tactile",
            name = "Snappy Cube",
            badge = "Fast",
            config = KiloMotionConfig(
                preset = MotionPreset.MELD_MAGNETIC,
                artworkSkip = ArtworkSkipTransition.CUBE_ROTATE_3D,
                seekBarStyle = SeekBarMotionStyle.LIQUID_SQUIGGLY,
                speedScale = 0.9f,
                listCascadeEnabled = true,
                audioGlowEnabled = true,
                sharedMorphEnabled = true,
                activeBundleId = "meld_tactile"
            )
        ),
        MotionConfigBundle(
            id = "analog_vinyl",
            name = "Vinyl Spin",
            badge = "Spin",
            config = KiloMotionConfig(
                preset = MotionPreset.VINYL_TURNTABLE,
                artworkSkip = ArtworkSkipTransition.VINYL_SLEEVE,
                seekBarStyle = SeekBarMotionStyle.CLASSIC_HAIRLINE,
                speedScale = 1.15f,
                listCascadeEnabled = true,
                audioGlowEnabled = false,
                sharedMorphEnabled = true,
                activeBundleId = "analog_vinyl"
            )
        ),
        MotionConfigBundle(
            id = "bitchord_oled_car",
            name = "Car Crisp",
            badge = "Car",
            config = KiloMotionConfig(
                preset = MotionPreset.BITCHORD_HYPERSNAP,
                artworkSkip = ArtworkSkipTransition.ELASTIC_POP,
                seekBarStyle = SeekBarMotionStyle.BEAT_PULSE_BAR,
                speedScale = 0.75f,
                listCascadeEnabled = false,
                audioGlowEnabled = true,
                sharedMorphEnabled = true,
                activeBundleId = "bitchord_oled_car"
            )
        ),
        MotionConfigBundle(
            id = "club_bass",
            name = "Beat Pulse",
            badge = "Beat",
            config = KiloMotionConfig(
                preset = MotionPreset.SPECTRUM_PULSE,
                artworkSkip = ArtworkSkipTransition.STACK_SHUFFLE,
                seekBarStyle = SeekBarMotionStyle.EQUALIZER_DASH,
                speedScale = 0.85f,
                listCascadeEnabled = true,
                audioGlowEnabled = true,
                sharedMorphEnabled = true,
                activeBundleId = "club_bass"
            )
        ),
        MotionConfigBundle(
            id = "spatial_zero_g",
            name = "Zero-G Float",
            badge = "Float",
            config = KiloMotionConfig(
                preset = MotionPreset.ZERO_GRAVITY,
                artworkSkip = ArtworkSkipTransition.LIQUID_CROSSFADE,
                seekBarStyle = SeekBarMotionStyle.LIQUID_SQUIGGLY,
                speedScale = 1.15f,
                listCascadeEnabled = true,
                audioGlowEnabled = true,
                sharedMorphEnabled = true,
                activeBundleId = "spatial_zero_g"
            )
        ),
        MotionConfigBundle(
            id = "cinematic_zen",
            name = "Calm Cinema",
            badge = "Calm",
            config = KiloMotionConfig(
                preset = MotionPreset.ZEN_SILK_DISSOLVE,
                artworkSkip = ArtworkSkipTransition.LIQUID_CROSSFADE,
                seekBarStyle = SeekBarMotionStyle.CLASSIC_HAIRLINE,
                speedScale = 1.35f,
                listCascadeEnabled = true,
                audioGlowEnabled = false,
                sharedMorphEnabled = true,
                activeBundleId = "cinematic_zen"
            )
        ),
        MotionConfigBundle(
            id = "battery_saver",
            name = "Battery Saver",
            badge = "Eco",
            config = KiloMotionConfig(
                preset = MotionPreset.STILL,
                artworkSkip = ArtworkSkipTransition.LIQUID_CROSSFADE,
                seekBarStyle = SeekBarMotionStyle.CLASSIC_HAIRLINE,
                speedScale = 0.75f,
                listCascadeEnabled = false,
                audioGlowEnabled = false,
                sharedMorphEnabled = false,
                activeBundleId = "battery_saver"
            )
        )
    )

    fun observeCustomBundle(context: Context): Flow<MotionConfigBundle?> =
        context.applicationContext.kiloMotionDataStore.data.map { prefs ->
            val raw = prefs[KEY_CUSTOM_BUNDLE] ?: return@map null
            runCatching {
                val obj = JSONObject(raw)
                MotionConfigBundle(
                    id = "custom",
                    name = "Custom Preset",
                    badge = "Saved",
                    config = KiloMotionConfig(
                        preset = MotionPreset.fromId(obj.optString("preset")),
                        artworkSkip = ArtworkSkipTransition.fromId(obj.optString("artworkSkip")),
                        seekBarStyle = SeekBarMotionStyle.fromId(obj.optString("seekBarStyle")),
                        speedScale = obj.optDouble("speedScale", 1.0).toFloat(),
                        listCascadeEnabled = obj.optBoolean("listCascade", true),
                        audioGlowEnabled = obj.optBoolean("audioGlow", true),
                        sharedMorphEnabled = obj.optBoolean("sharedMorph", true),
                        activeBundleId = "custom"
                    )
                )
            }.getOrNull()
        }

    suspend fun saveCustomBundle(context: Context, config: KiloMotionConfig) {
        val obj = JSONObject().apply {
            put("preset", config.preset.id)
            put("artworkSkip", config.artworkSkip.id)
            put("seekBarStyle", config.seekBarStyle.id)
            put("speedScale", config.speedScale.toDouble())
            put("listCascade", config.listCascadeEnabled)
            put("audioGlow", config.audioGlowEnabled)
            put("sharedMorph", config.sharedMorphEnabled)
        }
        context.applicationContext.kiloMotionDataStore.edit { prefs ->
            prefs[KEY_CUSTOM_BUNDLE] = obj.toString()
        }
        MotionStore.save(context, config.copy(activeBundleId = "custom"))
    }
}
