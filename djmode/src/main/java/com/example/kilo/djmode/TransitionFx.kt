package com.example.kilo.djmode

import kotlinx.serialization.Serializable

/**
 * Audio effects for transitions - DSP parameter definitions.
 * Based on Prism's transition effects, designed for native audio engine integration.
 */
@Serializable
data class TransitionFxParams(
    // Crossfade curve
    val crossfadeCurve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER,

    // EQ / Filter
    val eqEnabled: Boolean = false,
    val eqLowGainDb: Float = 0f,
    val eqMidGainDb: Float = 0f,
    val eqHighGainDb: Float = 0f,
    val filterEnabled: Boolean = false,
    val filterType: FilterType = FilterType.HIGH_PASS,
    val filterFreqHz: Float = 1000f,
    val filterResonance: Float = 1f,
    val filterFreqStart: Float = 20000f,
    val filterFreqEnd: Float = 200f,
    val filterSweepMs: Long = 0,

    // Delay / Echo
    val delayEnabled: Boolean = false,
    val delayTimeMs: Float = 250f,
    val delayFeedback: Float = 0.3f,
    val delayMix: Float = 0.3f,
    val delayPingPong: Boolean = false,
    val delayHighCutHz: Float = 8000f,
    val delayLowCutHz: Float = 200f,

    // Reverb
    val reverbEnabled: Boolean = false,
    val reverbRoomSize: Float = 0.5f,
    val reverbDamping: Float = 0.5f,
    val reverbWidth: Float = 1f,
    val reverbMix: Float = 0.3f,
    val reverbPreDelayMs: Float = 50f,
    val reverbDecayMs: Float = 2000f,

    // Bass swap
    val bassSwapEnabled: Boolean = false,
    val bassSwapFreqHz: Float = 150f,
    val bassSwapSlopeDb: Float = 24f,
    val bassSwapProgress: Float = 0f,

    // Brake / Stop effect
    val brakeEnabled: Boolean = false,
    val brakeTimeMs: Float = 2000f,
    val brakeCurve: BrakeCurve = BrakeCurve.EXPONENTIAL,

    // Vinyl scratch / DJ cut
    val scratchEnabled: Boolean = false,
    val scratchSpeed: Float = 1f,

    // Volume / Gain
    val gainDb: Float = 0f,
    val autoGainEnabled: Boolean = true,
    val targetLufs: Float = -14f
) {
    enum class CrossfadeCurve {
        LINEAR,
        EQUAL_POWER,       // cos/sin - constant power
        EQUAL_GAIN,        // Linear gain - constant amplitude
        S_CURVE,           // Smooth S-curve
        QUICK_CUT          // Very fast for DJ cuts
    }

    enum class FilterType {
        HIGH_PASS,
        LOW_PASS,
        BAND_PASS,
        NOTCH,
        PEAK
    }

    enum class BrakeCurve {
        LINEAR,
        EXPONENTIAL,
        S_CURVE,
        QUARTIC
    }
}

/**
 * Preset effect configurations for each transition style.
 */
object TransitionFxPresets {

    /** Standard crossfade - clean equal power */
    fun crossfade(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true
    )

    /** Beat-matched crossfade - slightly longer with tempo sync */
    fun beatMatch(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true,
        filterEnabled = true,
        filterType = TransitionFxParams.FilterType.LOW_PASS,
        filterFreqHz = 8000f,
        filterResonance = 0.5f
    )

    /** Harmonic mix - gentle filter to blend keys */
    fun harmonic(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true,
        filterEnabled = true,
        filterType = TransitionFxParams.FilterType.BAND_PASS,
        filterFreqHz = 1000f,
        filterResonance = 0.7f,
        eqEnabled = true,
        eqLowGainDb = 1f,
        eqHighGainDb = 1f
    )

    /** Energy rise - filter sweep up */
    fun energyRise(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.S_CURVE,
        autoGainEnabled = true,
        filterEnabled = true,
        filterType = TransitionFxParams.FilterType.HIGH_PASS,
        filterFreqStart = 200f,
        filterFreqEnd = 8000f,
        filterSweepMs = 8000,
        filterResonance = 1.5f
    )

    /** Energy drop - filter sweep down */
    fun energyDrop(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.S_CURVE,
        autoGainEnabled = true,
        filterEnabled = true,
        filterType = TransitionFxParams.FilterType.LOW_PASS,
        filterFreqStart = 20000f,
        filterFreqEnd = 200f,
        filterSweepMs = 8000,
        filterResonance = 1.5f
    )

    /** Quick cut - minimal crossfade */
    fun quickCut(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.QUICK_CUT,
        autoGainEnabled = true
    )

    /** Echo out - ping-pong delay fade */
    fun echoOut(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true,
        delayEnabled = true,
        delayTimeMs = 250f,
        delayFeedback = 0.4f,
        delayMix = 0.5f,
        delayPingPong = true,
        delayHighCutHz = 6000f,
        delayLowCutHz = 300f,
        reverbEnabled = true,
        reverbMix = 0.2f,
        reverbDecayMs = 3000f
    )

    /** Filter sweep - dual filter crossover */
    fun filterSweep(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true,
        filterEnabled = true,
        filterType = TransitionFxParams.FilterType.BAND_PASS,
        filterFreqStart = 200f,
        filterFreqEnd = 12000f,
        filterSweepMs = 6000,
        filterResonance = 2f
    )

    /** Bass swap - exchange low frequencies */
    fun bassSwap(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true,
        bassSwapEnabled = true,
        bassSwapFreqHz = 150f,
        bassSwapSlopeDb = 24f,
        bassSwapProgress = 0f
    )

    /** DJ cut - instant cut on beat */
    fun djCut(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.QUICK_CUT,
        autoGainEnabled = true,
        scratchEnabled = true,
        scratchSpeed = 1f
    )

    /** Filter out - high pass sweep on outgoing */
    fun filterOut(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true,
        filterEnabled = true,
        filterType = TransitionFxParams.FilterType.HIGH_PASS,
        filterFreqStart = 200f,
        filterFreqEnd = 6000f,
        filterSweepMs = 4000,
        filterResonance = 1.2f
    )

    /** Reverb out - wash out with reverb tail */
    fun reverbOut(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.S_CURVE,
        autoGainEnabled = true,
        reverbEnabled = true,
        reverbRoomSize = 0.8f,
        reverbDamping = 0.3f,
        reverbWidth = 1f,
        reverbMix = 0.4f,
        reverbPreDelayMs = 50f,
        reverbDecayMs = 4000f
    )

    /** Brake - slow down and stop */
    fun brake(): TransitionFxParams = TransitionFxParams(
        crossfadeCurve = TransitionFxParams.CrossfadeCurve.EQUAL_POWER,
        autoGainEnabled = true,
        brakeEnabled = true,
        brakeTimeMs = 2000f,
        brakeCurve = TransitionFxParams.BrakeCurve.EXPONENTIAL
    )

    /** Get preset by style */
    fun forStyle(style: TransitionStyle): TransitionFxParams = when (style) {
        TransitionStyle.CROSSFADE -> crossfade()
        TransitionStyle.BEAT_MATCH -> beatMatch()
        TransitionStyle.HARMONIC -> harmonic()
        TransitionStyle.ENERGY_RISE -> energyRise()
        TransitionStyle.ENERGY_DROP -> energyDrop()
        TransitionStyle.QUICK_CUT -> quickCut()
        TransitionStyle.ECHO_OUT -> echoOut()
        TransitionStyle.FILTER_SWEEP -> filterSweep()
        TransitionStyle.BASS_SWAP -> bassSwap()
        TransitionStyle.DJ_CUT -> djCut()
        TransitionStyle.FILTER_SWEEP -> filterOut()  // FILTER_SWEEP uses filterOut for outgoing
        else -> crossfade()
    }

    /** Blend two effect parameter sets by progress (0-1) */
    fun blend(from: TransitionFxParams, to: TransitionFxParams, progress: Float): TransitionFxParams {
        val p = progress.coerceIn(0f, 1f)

        return TransitionFxParams(
            crossfadeCurve = if (p < 0.5f) from.crossfadeCurve else to.crossfadeCurve,
            eqEnabled = from.eqEnabled || to.eqEnabled,
            eqLowGainDb = lerp(from.eqLowGainDb, to.eqLowGainDb, p),
            eqMidGainDb = lerp(from.eqMidGainDb, to.eqMidGainDb, p),
            eqHighGainDb = lerp(from.eqHighGainDb, to.eqHighGainDb, p),
            filterEnabled = from.filterEnabled || to.filterEnabled,
            filterType = if (p < 0.5f) from.filterType else to.filterType,
            filterFreqHz = lerp(from.filterFreqHz, to.filterFreqHz, p),
            filterResonance = lerp(from.filterResonance, to.filterResonance, p),
            filterFreqStart = lerp(from.filterFreqStart, to.filterFreqStart, p),
            filterFreqEnd = lerp(from.filterFreqEnd, to.filterFreqEnd, p),
            filterSweepMs = lerp(from.filterSweepMs.toFloat(), to.filterSweepMs.toFloat(), p).toLong(),
            delayEnabled = from.delayEnabled || to.delayEnabled,
            delayTimeMs = lerp(from.delayTimeMs, to.delayTimeMs, p),
            delayFeedback = lerp(from.delayFeedback, to.delayFeedback, p),
            delayMix = lerp(from.delayMix, to.delayMix, p),
            delayPingPong = if (p < 0.5f) from.delayPingPong else to.delayPingPong,
            delayHighCutHz = lerp(from.delayHighCutHz, to.delayHighCutHz, p),
            delayLowCutHz = lerp(from.delayLowCutHz, to.delayLowCutHz, p),
            reverbEnabled = from.reverbEnabled || to.reverbEnabled,
            reverbRoomSize = lerp(from.reverbRoomSize, to.reverbRoomSize, p),
            reverbDamping = lerp(from.reverbDamping, to.reverbDamping, p),
            reverbWidth = lerp(from.reverbWidth, to.reverbWidth, p),
            reverbMix = lerp(from.reverbMix, to.reverbMix, p),
            reverbPreDelayMs = lerp(from.reverbPreDelayMs, to.reverbPreDelayMs, p),
            reverbDecayMs = lerp(from.reverbDecayMs, to.reverbDecayMs, p),
            bassSwapEnabled = from.bassSwapEnabled || to.bassSwapEnabled,
            bassSwapFreqHz = lerp(from.bassSwapFreqHz, to.bassSwapFreqHz, p),
            bassSwapSlopeDb = lerp(from.bassSwapSlopeDb, to.bassSwapSlopeDb, p),
            bassSwapProgress = p,
            brakeEnabled = from.brakeEnabled || to.brakeEnabled,
            brakeTimeMs = lerp(from.brakeTimeMs, to.brakeTimeMs, p),
            brakeCurve = if (p < 0.5f) from.brakeCurve else to.brakeCurve,
            scratchEnabled = from.scratchEnabled || to.scratchEnabled,
            scratchSpeed = lerp(from.scratchSpeed, to.scratchSpeed, p),
            gainDb = lerp(from.gainDb, to.gainDb, p),
            autoGainEnabled = from.autoGainEnabled || to.autoGainEnabled,
            targetLufs = lerp(from.targetLufs, to.targetLufs, p)
        )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}

/**
 * Real-time effect state during transition.
 * Updated per-frame by the audio engine.
 */
@Serializable
data class TransitionFxState(
    val progress: Float = 0f,              // Overall transition progress 0-1
    val currentParams: TransitionFxParams = TransitionFxParams(),
    val outgoingParams: TransitionFxParams = TransitionFxParams(),
    val incomingParams: TransitionFxParams = TransitionFxParams(),
    val activeMove: MixMove = MixMove.NONE,
    val moveProgress: Float = 0f,
    val outgoingGain: Float = 1f,
    val incomingGain: Float = 0f,
    val outgoingFilterFreq: Float = 20000f,
    val incomingFilterFreq: Float = 20f,
    val delayFeedback: Float = 0f,
    val reverbMix: Float = 0f,
    val bassSwapPosition: Float = 0f,
    val brakeSpeed: Float = 1f
) {
    /** Create initial state for a transition */
    companion object {
        fun initial(
            fit: TransitionFit,
            fromTraits: SongTraits,
            toTraits: SongTraits,
            move: MixMove = MixMove.NONE,
            moveParams: MixMoveParams = MixMoveParams()
        ): TransitionFxState {
            val baseParams = TransitionFxPresets.forStyle(fit.style)
            val moveParams2 = if (move != MixMove.NONE) getMoveParams(move, moveParams) else TransitionFxParams()

            val combined = TransitionFxPresets.blend(baseParams, moveParams2, 0f)

            return TransitionFxState(
                progress = 0f,
                currentParams = combined,
                outgoingParams = baseParams,
                incomingParams = baseParams,
                activeMove = move,
                moveProgress = 0f,
                outgoingGain = 1f,
                incomingGain = 0f,
                outgoingFilterFreq = combined.filterFreqStart,
                incomingFilterFreq = combined.filterFreqEnd,
                delayFeedback = combined.delayFeedback,
                reverbMix = combined.reverbMix,
                bassSwapPosition = 0f,
                brakeSpeed = 1f
            )
        }

        internal fun getMoveParams(move: MixMove, params: MixMoveParams): TransitionFxParams {
            return when (move) {
                MixMove.BASS_SWAP -> TransitionFxParams(
                    bassSwapEnabled = true,
                    bassSwapFreqHz = params.bassFreqHz,
                    bassSwapSlopeDb = params.bassSlope
                )
                MixMove.FILTER_OUT -> TransitionFxParams(
                    filterEnabled = true,
                    filterType = TransitionFxParams.FilterType.HIGH_PASS,
                    filterFreqStart = params.filterFreqStart,
                    filterFreqEnd = params.filterFreqEnd,
                    filterResonance = params.filterResonance
                )
                MixMove.ECHO_OUT -> TransitionFxParams(
                    delayEnabled = true,
                    delayTimeMs = params.echoDelayMs,
                    delayFeedback = params.echoFeedback,
                    delayMix = params.echoMix,
                    delayPingPong = params.echoPingPong
                )
                MixMove.FILTER_SWEEP -> TransitionFxParams(
                    filterEnabled = true,
                    filterType = params.filterType.toFilterType(),
                    filterFreqStart = params.filterFreqStart,
                    filterFreqEnd = params.filterFreqEnd,
                    filterResonance = params.filterResonance
                )
                MixMove.REVERB_OUT -> TransitionFxParams(
                    reverbEnabled = true,
                    reverbDecayMs = params.reverbDecayMs,
                    reverbMix = params.reverbMix,
                    reverbPreDelayMs = params.reverbPreDelayMs
                )
                MixMove.BRAKE -> TransitionFxParams(
                    brakeEnabled = true,
                    brakeTimeMs = params.brakeTimeMs,
                    brakeCurve = params.brakeCurve.toBrakeCurve()
                )
                MixMove.DJ_CUT -> TransitionFxParams(
                    crossfadeCurve = TransitionFxParams.CrossfadeCurve.QUICK_CUT,
                    scratchEnabled = true
                )
                else -> TransitionFxParams()
            }
        }
    }
}

/** Extension conversions */
private fun MixMoveParams.FilterType.toFilterType(): TransitionFxParams.FilterType = when (this) {
    MixMoveParams.FilterType.HIGH_PASS -> TransitionFxParams.FilterType.HIGH_PASS
    MixMoveParams.FilterType.LOW_PASS -> TransitionFxParams.FilterType.LOW_PASS
    MixMoveParams.FilterType.BAND_PASS -> TransitionFxParams.FilterType.BAND_PASS
}

private fun MixMoveParams.BrakeCurve.toBrakeCurve(): TransitionFxParams.BrakeCurve = when (this) {
    MixMoveParams.BrakeCurve.LINEAR -> TransitionFxParams.BrakeCurve.LINEAR
    MixMoveParams.BrakeCurve.EXPONENTIAL -> TransitionFxParams.BrakeCurve.EXPONENTIAL
    MixMoveParams.BrakeCurve.S_CURVE -> TransitionFxParams.BrakeCurve.S_CURVE
}