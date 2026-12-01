package com.example.kilo.karaoke

import kotlin.math.pow

/**
 * Real-time karaoke mixing (PRD Pillar B / Phase 2.6-2.7).
 * Combines instrumental + vocals with independent **vocal volume** (`0%-100%`)
 * and **key/pitch shift** (`-6..+6` semitones). `vocalLevel=0` => instrumental only.
 *
 * Lightweight sample mixer; pitch shifting for full quality is applied downstream
 * by [SingDsp.PitchShiftProcessor]; [pitchRatio] is exposed for `PlaybackParameters`
 * / DSP chaining. Pure Kotlin so it is unit-testable.
 */
class KaraokeAudioMixer(
    @Volatile var vocalLevel: Float = 0.0f,   // 0..1
    @Volatile var pitchSemitones: Int = 0,    // -6..+6
    @Volatile var syncOffsetMs: Int = 0       // -2000..+2000 lyrics alignment
) {

    fun applyVocalLevel(level: Float) { vocalLevel = level.coerceIn(0f, 1f) }
    fun applyPitchSemitones(semitones: Int) { pitchSemitones = semitones.coerceIn(-6, 6) }
    fun applySyncOffsetMs(ms: Int) { syncOffsetMs = ms.coerceIn(-2000, 2000) }

    /** `2^(semitones/12)`. */
    val pitchRatio: Double get() = 2.0.pow(pitchSemitones / 12.0)

    /**
     * Mix interleaved stereo instrumental + vocals (same length) with [vocalLevel].
     * Inputs `null` are treated as silence. Output length = max(len) of non-null.
     */
    fun mix(instrumental: FloatArray?, vocals: FloatArray?, out: FloatArray? = null): FloatArray {
        val n = maxOf(instrumental?.size ?: 0, vocals?.size ?: 0)
        val dst = out ?: FloatArray(n)
        val v = vocalLevel.coerceIn(0f, 1f)
        for (i in 0 until n) {
            val inst = instrumental?.getOrNull(i) ?: 0f
            val voc = vocals?.getOrNull(i) ?: 0f
            dst[i] = (inst * (1f - v) + voc * v).coerceIn(-1f, 1f)
        }
        return dst
    }

    /** Convenience: instrumental-only when [vocalLevel]==0. */
    fun instrumentalOnly(instrumental: FloatArray): FloatArray = mix(instrumental, null)
}
