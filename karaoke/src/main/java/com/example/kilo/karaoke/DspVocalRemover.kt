package com.example.kilo.karaoke

/**
 * Zero-latency karaoke vocal-separation DSP fallback (PRD Pillar B / Phase 2.6).
 *
 * Mid-Side / center-channel cancellation: instrumental = (L + R)/2, vocal-ish
 * center = (L + R)/2 vs side = (L - R)/2. Real-time karaoke output reconstructs
 * stereo with reduced center vocals while keeping sides. Used when AI stem
 * separation ([VocalSeparator]) fails, times out, or is unsupported, so **Sing
 * always plays**.
 *
 * Pure Kotlin/JVM DSP (no Oboe dependency) so it can be unit-tested and chained
 * as a `androidx.media3.common.audio.AudioProcessor` in the karaoke player.
 */
class DspVocalRemover(
    /** 0 = full karaoke (center removed), 1 = original vocals. */
    @Volatile var vocalLevel: Float = 0.0f
) {

    /** Vocal volume 0..1. */
    fun applyVocalLevel(level: Float) { vocalLevel = level.coerceIn(0f, 1f) }

    /**
     * Mid-Side center cancellation on interleaved stereo float samples `[L,R,L,R,...]`.
     * Preserves low-pass mid (<200 Hz) for bass guitar and kick drums.
     * Returns instrumental-heavy stereo; [vocalLevel] blends center vocals back in.
     */
    fun processInterleavedStereo(input: FloatArray, out: FloatArray = FloatArray(input.size), backingLevel: Float = 1.0f): FloatArray {
        val v = vocalLevel.coerceIn(0f, 1f)
        val b = backingLevel.coerceIn(0f, 1f)
        var i = 0
        var lowMid = 0f
        val alpha = 0.028f // ~200 Hz low-pass coefficient at 44.1/48 kHz
        while (i + 1 < input.size) {
            val l = input[i]
            val r = input[i + 1]
            val mid = (l + r) * 0.5f         // center (vocals + bass)
            val side = (l - r) * 0.5f        // stereo difference (instruments)
            lowMid += alpha * (mid - lowMid)  // 1-pole low-pass filter <200 Hz
            val vocal = mid - lowMid         // vocal frequency range
            val outL = (lowMid + side) * b + vocal * v
            val outR = (lowMid - side) * b + vocal * v
            out[i] = outL.coerceIn(-1.0f, 1.0f)
            out[i + 1] = outR.coerceIn(-1.0f, 1.0f)
            i += 2
        }
        if (i < input.size) out[i] = input[i] // odd tail sample passthrough
        return out
    }

    /** 16-bit PCM interleaved stereo variant. */
    fun processPcm16Stereo(input: ShortArray, out: ShortArray = ShortArray(input.size)): ShortArray {
        val v = vocalLevel.coerceIn(0f, 1f)
        var i = 0
        var lowMid = 0f
        val alpha = 0.025f
        while (i + 1 < input.size) {
            val l = input[i].toFloat()
            val r = input[i + 1].toFloat()
            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f
            lowMid += alpha * (mid - lowMid)
            val highMid = mid - lowMid
            val centerKeep = lowMid + highMid * v
            out[i] = (side + centerKeep).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out[i + 1] = (-side + centerKeep).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            i += 2
        }
        if (i < input.size) out[i] = input[i]
        return out
    }

    companion object {
        /** Mid-side encode. */
        fun mid(l: Float, r: Float): Float = (l + r) * 0.5f
        fun side(l: Float, r: Float): Float = (l - r) * 0.5f
    }
}

/** Primary AI stem separation with automatic zero-latency DSP fallback. */
sealed interface SeparationOutcome {
    data class Stems(val vocals: ByteArray, val instrumental: ByteArray) : SeparationOutcome
    data class DspFallback(val reason: String) : SeparationOutcome
}

/**
 * Run [separator]; on null/exception/timeout, signal [SeparationOutcome.DspFallback]
 * so caller applies [DspVocalRemover]. Sing *always* plays.
 */
suspend fun withDspFallback(
    separator: suspend () -> Pair<java.io.File, java.io.File>?
): SeparationOutcome = try {
    val result = separator()
    if (result != null) {
        SeparationOutcome.Stems(
            vocals = runCatching { result.first.readBytes() }.getOrDefault(ByteArray(0)),
            instrumental = runCatching { result.second.readBytes() }.getOrDefault(ByteArray(0))
        )
    } else SeparationOutcome.DspFallback("model returned null")
} catch (t: Throwable) {
    SeparationOutcome.DspFallback(t.message ?: "model inference failed")
}
