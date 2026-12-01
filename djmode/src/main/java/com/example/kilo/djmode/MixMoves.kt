package com.example.kilo.djmode

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * DJ Mix Moves - Automix transitions inspired by Prism's MixMoves.kt
 * Implements professional DJ transition techniques:
 * - Bass Swap: Swap bass frequencies between tracks
 * - Filter Out: High-pass filter sweep on outgoing track
 * - Echo Out: Ping-pong delay fade on outgoing track
 * - DJ Cut: Instant cut on the beat
 * - Filter Sweep: Dual filter crossover
 */
@Serializable
data class MixMoveState(
    val move: MixMove = MixMove.NONE,
    val progress: Float = 0f,          // 0-1 progress through move
    val intensity: Float = 1f,         // 0-1 intensity of effect
    val isActive: Boolean = false,
    val parameters: Map<String, Float> = emptyMap()
)

/**
 * Mix move types with their default parameters.
 */
enum class MixMove(val key: String, val defaultDurationMs: Long, val defaultIntensity: Float) {
    NONE("none", 0L, 0f),
    BASS_SWAP("bass_swap", 8000L, 1f),
    FILTER_OUT("filter_out", 4000L, 1f),
    ECHO_OUT("echo_out", 6000L, 0.7f),
    DJ_CUT("dj_cut", 200L, 1f),
    FILTER_SWEEP("filter_sweep", 6000L, 1f),
    REVERB_OUT("reverb_out", 5000L, 0.6f),
    BRAKE("brake", 3000L, 1f);

    companion object {
        fun of(key: String): MixMove = values().firstOrNull { it.key == key } ?: NONE
    }
}

/**
 * Parameters for each mix move type.
 */
@Serializable
data class MixMoveParams(
    // Bass Swap
    val bassFreqHz: Float = 150f,      // Crossover frequency for bass swap
    val bassSlope: Float = 24f,        // Filter slope in dB/octave

    // Filter Out / Filter Sweep
    val filterFreqStart: Float = 20000f,  // Starting filter frequency
    val filterFreqEnd: Float = 200f,      // Ending filter frequency
    val filterType: FilterType = FilterType.HIGH_PASS,
    val filterResonance: Float = 1.0f,    // Q factor

    // Echo Out
    val echoDelayMs: Float = 250f,       // Delay time in ms
    val echoFeedback: Float = 0.4f,      // Feedback amount (0-1)
    val echoMix: Float = 0.5f,           // Wet/dry mix
    val echoPingPong: Boolean = true,    // Ping-pong stereo

    // Reverb Out
    val reverbDecayMs: Float = 3000f,    // Reverb tail length
    val reverbMix: Float = 0.4f,         // Wet/dry mix
    val reverbPreDelayMs: Float = 50f,   // Pre-delay

    // Brake
    val brakeTimeMs: Float = 2000f,      // Time to stop
    val brakeCurve: BrakeCurve = BrakeCurve.EXPONENTIAL,

    // Common
    val intensity: Float = 1f            // Effect intensity (0-1)
) {
    enum class FilterType { HIGH_PASS, LOW_PASS, BAND_PASS }
    enum class BrakeCurve { LINEAR, EXPONENTIAL, S_CURVE }
}

/**
 * Core engine for executing mix moves during transitions.
 * Integrates with the crossfade system to apply DSP effects.
 */
class MixMoveEngine(
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default)
) {
    private val _currentMove = MutableStateFlow(MixMoveState())
    val currentMove: StateFlow<MixMoveState> = _currentMove

    private var moveJob: kotlinx.coroutines.Job? = null

    /**
     * Trigger a mix move during a transition.
     * @param move The move to execute
     * @param durationMs Override default duration
     * @param intensity Override default intensity
     * @param params Custom parameters
     * @param onProgress Callback for progress updates (0-1)
     * @param onComplete Callback when move finishes
     */
    fun trigger(
        move: MixMove,
        durationMs: Long? = null,
        intensity: Float? = null,
        params: MixMoveParams = MixMoveParams(),
        onProgress: (Float) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        moveJob?.cancel()

        val dur = durationMs ?: move.defaultDurationMs
        val int = intensity ?: move.defaultIntensity

        if (move == MixMove.NONE || dur <= 0) {
            _currentMove.value = MixMoveState(move = MixMove.NONE)
            onComplete()
            return
        }

        val state = MixMoveState(
            move = move,
            progress = 0f,
            intensity = int.coerceIn(0f, 1f),
            isActive = true,
            parameters = params.toMap(move)
        )
        _currentMove.value = state

        moveJob = coroutineScope.launch {
            val startTime = System.currentTimeMillis()
            val endTime = startTime + dur

            try {
                while (System.currentTimeMillis() < endTime) {
                    val elapsed = System.currentTimeMillis() - startTime
                    val progress = (elapsed.toFloat() / dur).coerceIn(0f, 1f)

                    // Apply easing curve based on move type
                    val easedProgress = applyEasing(progress, move)

                    _currentMove.value = state.copy(
                        progress = easedProgress,
                        parameters = paramsToMap(params, move).plus("easedProgress" to easedProgress)
                    )

                    onProgress(easedProgress)
                    kotlinx.coroutines.delay(16) // ~60fps
                }

                // Move complete
                _currentMove.value = MixMoveState(move = MixMove.NONE)
                onComplete()
            } catch (e: kotlinx.coroutines.CancellationException) {
                _currentMove.value = MixMoveState(move = MixMove.NONE)
                throw e // Re-throw to properly cancel the coroutine
            }
        }
    }

    /** Cancel any active move */
    fun cancel() {
        moveJob?.cancel()
        moveJob = null
        _currentMove.value = MixMoveState(move = MixMove.NONE)
    }

    /** Apply easing curve based on move type */
    private fun applyEasing(progress: Float, move: MixMove): Float {
        return when (move) {
            MixMove.BASS_SWAP -> easeInOutCubic(progress)
            MixMove.FILTER_OUT -> easeOutCubic(progress)
            MixMove.ECHO_OUT -> easeOutExpo(progress)
            MixMove.DJ_CUT -> 1f // Instant
            MixMove.FILTER_SWEEP -> easeInOutSine(progress)
            MixMove.REVERB_OUT -> easeOutCubic(progress)
            MixMove.BRAKE -> easeOutExpo(progress)
            else -> progress
        }
    }

    /** Convert params to map for StateFlow */
    private fun paramsToMap(params: MixMoveParams, move: MixMove): Map<String, Float> {
        return when (move) {
            MixMove.BASS_SWAP -> mapOf(
                "bassFreqHz" to params.bassFreqHz,
                "bassSlope" to params.bassSlope,
                "intensity" to params.intensity.coerceIn(0f, 1f)
            )
            MixMove.FILTER_OUT, MixMove.FILTER_SWEEP -> mapOf(
                "filterFreqStart" to params.filterFreqStart,
                "filterFreqEnd" to params.filterFreqEnd,
                "filterType" to params.filterType.ordinal.toFloat(),
                "filterResonance" to params.filterResonance,
                "intensity" to params.intensity.coerceIn(0f, 1f)
            )
            MixMove.ECHO_OUT -> mapOf(
                "echoDelayMs" to params.echoDelayMs,
                "echoFeedback" to params.echoFeedback,
                "echoMix" to params.echoMix,
                "echoPingPong" to params.echoPingPong.toFloat(),
                "intensity" to params.intensity.coerceIn(0f, 1f)
            )
            MixMove.REVERB_OUT -> mapOf(
                "reverbDecayMs" to params.reverbDecayMs,
                "reverbMix" to params.reverbMix,
                "reverbPreDelayMs" to params.reverbPreDelayMs,
                "intensity" to params.intensity.coerceIn(0f, 1f)
            )
            MixMove.BRAKE -> mapOf(
                "brakeTimeMs" to params.brakeTimeMs,
                "brakeCurve" to params.brakeCurve.ordinal.toFloat(),
                "intensity" to params.intensity.coerceIn(0f, 1f)
            )
            else -> emptyMap()
        }
    }

    // Easing functions
    private fun easeInOutCubic(t: Float): Float = if (t < 0.5f) 4f * t * t * t else (1f - (-2f * t + 2f).pow(3f) / 2f).toFloat()
    private fun easeOutCubic(t: Float): Float = (1f - (1f - t).pow(3f)).toFloat()
    private fun easeOutExpo(t: Float): Float = if (t == 1f) 1f else (1f - 2f.pow(-10f * t)).toFloat()
    private fun easeInOutSine(t: Float): Float = (-(cos(PI * t) - 1f) / 2f).toFloat()

    companion object {
        private const val PI = 3.141592653589793
    }
}

/**
 * Automix move scheduler - decides which move to use based on track analysis.
 */
object MixMoveScheduler {

    /**
     * Select the best mix move for a transition based on track properties.
     */
    fun selectMove(
        from: SongTraits,
        to: SongTraits,
        fromWaves: SongWaves?,
        toWaves: SongWaves?,
        fromBeatGrid: BeatGrid?,
        toBeatGrid: BeatGrid?,
        settings: DjModeSettings
    ): MixMove {
        // User preference override
        if (settings.defaultTransitionStyle != "CROSSFADE") {
            return when (settings.defaultTransitionStyle) {
                "BASS_SWAP" -> MixMove.BASS_SWAP
                "FILTER_OUT" -> MixMove.FILTER_OUT
                "ECHO_OUT" -> MixMove.ECHO_OUT
                "DJ_CUT" -> MixMove.DJ_CUT
                "FILTER_SWEEP" -> MixMove.FILTER_SWEEP
                "REVERB_OUT" -> MixMove.REVERB_OUT
                "BRAKE" -> MixMove.BRAKE
                else -> MixMove.NONE
            }
        }

        val harmonicMatch = from.isHarmonicMatch(to)
        val bpmDiff = abs(from.bpm - to.bpm)
        val energyDelta = to.energy - from.energy

        // Large BPM difference - bass swap works well
        if (bpmDiff > 15 && from.bpm > 0 && to.bpm > 0) {
            return MixMove.BASS_SWAP
        }

        // Energy drop - filter out works well
        if (energyDelta < -0.2) {
            return MixMove.FILTER_OUT
        }

        // Energy rise - filter sweep builds tension
        if (energyDelta > 0.2) {
            return MixMove.FILTER_SWEEP
        }

        // Harmonic match with similar BPM - echo out for smooth blend
        if (harmonicMatch && bpmDiff < 5) {
            return MixMove.ECHO_OUT
        }

        // Beat grid available - DJ cut on the beat
        if (fromBeatGrid != null && toBeatGrid != null &&
            fromBeatGrid.confidence > 0.8f && toBeatGrid.confidence > 0.8f) {
            return MixMove.DJ_CUT
        }

        // Default - no special move, just crossfade
        return MixMove.NONE
    }

    /**
     * Get recommended parameters for a move based on track analysis.
     */
    fun getParams(
        move: MixMove,
        from: SongTraits,
        to: SongTraits,
        settings: DjModeSettings
    ): MixMoveParams {
        return when (move) {
            MixMove.BASS_SWAP -> MixMoveParams(
                bassFreqHz = calculateBassCrossover(from, to),
                bassSlope = 24f
            )
            MixMove.FILTER_OUT -> MixMoveParams(
                filterFreqStart = 20000f,
                filterFreqEnd = if (to.energy > from.energy) 500f else 200f,
                filterType = MixMoveParams.FilterType.HIGH_PASS,
                filterResonance = 1.5f
            )
            MixMove.ECHO_OUT -> MixMoveParams(
                echoDelayMs = calculateEchoDelay(from, to),
                echoFeedback = 0.35f,
                echoMix = 0.5f,
                echoPingPong = true
            )
            MixMove.FILTER_SWEEP -> MixMoveParams(
                filterFreqStart = 200f,
                filterFreqEnd = 20000f,
                filterType = MixMoveParams.FilterType.LOW_PASS,
                filterResonance = 2f
            )
            MixMove.REVERB_OUT -> MixMoveParams(
                reverbDecayMs = 4000f,
                reverbMix = 0.4f,
                reverbPreDelayMs = 50f
            )
            MixMove.BRAKE -> MixMoveParams(
                brakeTimeMs = 2000f,
                brakeCurve = MixMoveParams.BrakeCurve.EXPONENTIAL
            )
            else -> MixMoveParams()
        }
    }

    private fun calculateBassCrossover(from: SongTraits, to: SongTraits): Float {
        // Use BPM to estimate genre-typical bass frequency
        val avgBpm = (from.bpm + to.bpm) / 2
        return when {
            avgBpm > 130 -> 120f  // EDM/Techno - tighter bass
            avgBpm > 100 -> 150f  // House/Dance
            avgBpm > 80 -> 180f   // Hip-hop/Pop
            else -> 200f          // Downtempo/Ambient
        }
    }

    private fun calculateEchoDelay(from: SongTraits, to: SongTraits): Float {
        // Sync delay to tempo
        val avgBpm = (from.bpm + to.bpm) / 2
        if (avgBpm <= 0) return 250f

        val beatMs = 60000f / avgBpm
        // Use dotted 8th note (3/16) or quarter note
        return (beatMs * 0.75f).coerceIn(100f, 1000f)
    }
}

/**
 * Extension to convert Boolean to Float for StateFlow
 */
private fun Boolean.toFloat(): Float = if (this) 1f else 0f

/**
 * Extension to convert MixMoveParams to Map for StateFlow
 */
fun MixMoveParams.toMap(move: MixMove): Map<String, Float> = when (move) {
    MixMove.BASS_SWAP -> mapOf(
        "bassFreqHz" to bassFreqHz,
        "bassSlope" to bassSlope,
        "intensity" to 1f
    )
    MixMove.FILTER_OUT, MixMove.FILTER_SWEEP -> mapOf(
        "filterFreqStart" to filterFreqStart,
        "filterFreqEnd" to filterFreqEnd,
        "filterType" to filterType.ordinal.toFloat(),
        "filterResonance" to filterResonance,
        "intensity" to 1f
    )
    MixMove.ECHO_OUT -> mapOf(
        "echoDelayMs" to echoDelayMs,
        "echoFeedback" to echoFeedback,
        "echoMix" to echoMix,
        "echoPingPong" to echoPingPong.toFloat(),
        "intensity" to 1f
    )
    MixMove.REVERB_OUT -> mapOf(
        "reverbDecayMs" to reverbDecayMs,
        "reverbMix" to reverbMix,
        "reverbPreDelayMs" to reverbPreDelayMs,
        "intensity" to 1f
    )
    MixMove.BRAKE -> mapOf(
        "brakeTimeMs" to brakeTimeMs,
        "brakeCurve" to brakeCurve.ordinal.toFloat(),
        "intensity" to 1f
    )
    else -> emptyMap()
}