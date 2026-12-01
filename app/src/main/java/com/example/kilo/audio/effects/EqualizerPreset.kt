package com.example.kilo.audio.effects

import kotlinx.serialization.Serializable

@Serializable
data class EqualizerPreset(
    val id: String,
    val name: String,
    val description: String,
    val gainsDb: List<Float>, // 10 bands
    val frequenciesHz: List<Float> = EqualizerPreset.DEFAULT_FREQUENCIES,
    val qValues: List<Float> = EqualizerPreset.DEFAULT_Q_VALUES,
    val isCustom: Boolean = false
) {
    companion object {
        val DEFAULT_FREQUENCIES = listOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
        val DEFAULT_Q_VALUES = List(10) { 0.707f }

        val BUILT_IN_PRESETS = listOf(
            EqualizerPreset(
                id = "flat",
                name = "Flat",
                description = "No equalization applied",
                gainsDb = List(10) { 0f }
            ),
            EqualizerPreset(
                id = "bass_boost",
                name = "Bass Boost",
                description = "Enhanced low-end for hip-hop and EDM",
                gainsDb = listOf(4f, 3f, 2f, 1f, 0f, 0f, 0f, 0f, 0f, 0f)
            ),
            EqualizerPreset(
                id = "treble_boost",
                name = "Treble Boost",
                description = "Bright, detailed highs for vocals and acoustic",
                gainsDb = listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 3f, 4f, 4f)
            ),
            EqualizerPreset(
                id = "v_shaped",
                name = "V-Shaped",
                description = "Classic smiley curve for pop and rock",
                gainsDb = listOf(3f, 2f, 1f, 0f, -1f, -1f, 0f, 1f, 2f, 3f)
            ),
            EqualizerPreset(
                id = "vocal_presence",
                name = "Vocal Presence",
                description = "Mid-range focus for podcasts and vocal-heavy tracks",
                gainsDb = listOf(-2f, -1f, 0f, 1f, 2f, 3f, 2f, 1f, 0f, -1f)
            ),
            EqualizerPreset(
                id = "electronic",
                name = "Electronic",
                description = "Punchy bass and crisp highs for synth-heavy music",
                gainsDb = listOf(3f, 2f, 1f, -1f, -2f, -1f, 0f, 1f, 2f, 3f)
            ),
            EqualizerPreset(
                id = "classical",
                name = "Classical",
                description = "Natural, balanced response for orchestral music",
                gainsDb = listOf(0f, 0f, 0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f)
            ),
            EqualizerPreset(
                id = "jazz",
                name = "Jazz",
                description = "Warm mids with gentle bass and treble roll-off",
                gainsDb = listOf(1f, 2f, 1f, 1f, 0f, 0f, 0f, -1f, -1f, -1f)
            ),
            EqualizerPreset(
                id = "rock",
                name = "Rock",
                description = "Aggressive mids with tight bass and bright highs",
                gainsDb = listOf(2f, 1f, 0f, -1f, -1f, 1f, 2f, 2f, 1f, 0f)
            ),
            EqualizerPreset(
                id = "podcast",
                name = "Podcast / Speech",
                description = "Optimized for voice clarity and intelligibility",
                gainsDb = listOf(-4f, -3f, -2f, 0f, 2f, 3f, 3f, 2f, 1f, 0f)
            ),
            EqualizerPreset(
                id = "loudness",
                name = "Loudness",
                description = "Compensates for ear sensitivity at low volumes",
                gainsDb = listOf(4f, 3f, 2f, 1f, 0f, 0f, 0f, 1f, 2f, 3f)
            ),
            EqualizerPreset(
                id = "bass_reducer",
                name = "Bass Reducer",
                description = "Tames boomy rooms and bass-heavy headphones",
                gainsDb = listOf(-4f, -3f, -2f, -1f, 0f, 0f, 0f, 0f, 0f, 0f)
            ),
        )

        fun findById(id: String): EqualizerPreset? = BUILT_IN_PRESETS.firstOrNull { it.id == id }
    }
}