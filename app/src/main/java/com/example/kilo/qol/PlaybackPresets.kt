package com.example.kilo.qol

import androidx.media3.common.PlaybackParameters

/**
 * Pitch / Speed / Vibe presets (PRD Phase 4, niche #2).
 * Real-time `PlaybackParameters`, `pitchLock`, and native-reverb-ready presets
 * ("Slowed + Reverb" / "Nightcore" / "Podcast 1.25x"). Reverb applied downstream
 * by an audio processor; [PlaybackPreset.reverb] flags it.
 */
data class PlaybackPreset(
    val id: String,
    val label: String,
    val speed: Float,
    val pitch: Float,
    val pitchLock: Boolean = true,
    val reverb: Boolean = false
) {
    fun toPlaybackParameters(): PlaybackParameters =
        PlaybackParameters(speed.coerceIn(0.5f, 4f), if (pitchLock) 1f else pitch.coerceIn(0.5f, 2f))
}

object PlaybackPresets {
    val Podcast125x = PlaybackPreset("podcast_1_25x", "Podcast 1.25x", speed = 1.25f, pitch = 1f, pitchLock = true)
    val Nightcore = PlaybackPreset("nightcore", "Nightcore", speed = 1.25f, pitch = 1.25f, pitchLock = false)
    val SlowedReverb = PlaybackPreset("slowed_reverb", "Slowed + Reverb", speed = 0.85f, pitch = 0.85f, pitchLock = false, reverb = true)
    val Normal = PlaybackPreset("normal", "Normal", speed = 1f, pitch = 1f, pitchLock = true)

    val all = listOf(Normal, Podcast125x, Nightcore, SlowedReverb)

    /** Apply preset to a Media3 player. */
    fun applyTo(player: androidx.media3.common.Player, preset: PlaybackPreset) {
        player.setPlaybackParameters(preset.toPlaybackParameters())
    }

    /** Real-time pitch in semitones -> ratio for native DSP. */
    fun pitchRatio(semitones: Float): Float = Math.pow(2.0, (semitones / 12.0)).toFloat()
}
