package com.example.kilo.djmode

import kotlinx.serialization.Serializable

/**
 * DJ Mode Settings - user preferences for DJ mode behavior.
 * Synced with CrossfadeSettings for consistent behavior.
 */
@Serializable
data class DjModeSettings(
    val enabled: Boolean = false,
    val crossfadeMs: Long = 6000,
    val smartQueue: Boolean = true,
    val crossfadeDurationMs: Long = 6000,
    val defaultTransitionStyle: String = "CROSSFADE",
    val beatMatchEnabled: Boolean = true,
    val harmonicMixingEnabled: Boolean = true,
    val energyTransitionEnabled: Boolean = true,
    val autoCuePoints: Boolean = true,
    val autoGain: Boolean = true,
    val previewDurationMs: Long = 30000,
    val waveformResolution: Int = 512,
    val showWaveforms: Boolean = true,
    val showBpm: Boolean = true,
    val showKey: Boolean = true,
    val showEnergy: Boolean = true,

    // New settings from CrossfadeSettings
    val crossfadeMode: CrossfadeMode = CrossfadeMode.AUTO,
    val defaultMixMove: String = MixMove.NONE.key,
    val transitionQuality: TransitionQuality = TransitionQuality.HIGH,
    val bassSwapFreqHz: Float = 150f,
    val filterResonance: Float = 1.5f,
    val echoFeedback: Float = 0.4f,
    val reverbMix: Float = 0.3f,

    // Legacy fields for backward compatibility
    val beatMatch: Boolean = true,
    val gaplessEnabled: Boolean = true,
    val genreAwareEnabled: Boolean = true,
    val intelligenceEnabled: Boolean = true
) {
    /** Crossfade mode enum */
    enum class CrossfadeMode { AUTO, ASSISTED, MANUAL }

    /** Transition quality preset */
    enum class TransitionQuality { LOW, MEDIUM, HIGH, ULTRA }

    /** Default settings */
    companion object {
        fun default(): DjModeSettings = DjModeSettings()
    }
}