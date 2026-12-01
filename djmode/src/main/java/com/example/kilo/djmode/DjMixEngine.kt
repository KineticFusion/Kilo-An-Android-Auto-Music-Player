package com.example.kilo.djmode

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.pow
import kotlin.math.abs

/**
 * Core DJ Mix Engine - Orchestrates automated DJ mixing.
 * Based on Prism's MixEngine - handles queue management, transition planning,
 * beat matching, harmonic mixing, and mix move execution.
 */
class DjMixEngine(
    private val transitionStore: TransitionStore,
    private val songTraitsProvider: (String) -> SongTraits?,
    private val songWavesProvider: (String) -> SongWaves?,
    private val beatGridProvider: (String) -> BeatGrid?,
    private val settings: DjModeSettings,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default)
) {

    // State
    private val _queue = MutableStateFlow<List<DjTrack>>(emptyList())
    val queue: StateFlow<List<DjTrack>> = _queue

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    private val _transitionProgress = MutableStateFlow(0f)
    val transitionProgress: StateFlow<Float> = _transitionProgress

    private val _currentTransition = MutableStateFlow<TransitionFit?>(null)
    val currentTransition: StateFlow<TransitionFit?> = _currentTransition

    private val _currentMixMove = MutableStateFlow<MixMoveState>(MixMoveState())
    val currentMixMove: StateFlow<MixMoveState> = _currentMixMove

    private val _currentFxState = MutableStateFlow<TransitionFxState?>(null)
    val currentFxState: StateFlow<TransitionFxState?> = _currentFxState

    private val _autoMixEnabled = MutableStateFlow(false)
    val autoMixEnabled: StateFlow<Boolean> = _autoMixEnabled

    private val _crossfadeMode = MutableStateFlow(CrossfadeMode.AUTO)
    val crossfadeMode: StateFlow<CrossfadeMode> = _crossfadeMode

    // Internal
    private val queueMutex = Mutex()
    private val transitionChannel = Channel<TransitionEvent>(10)
    private val currentPlanRef = AtomicReference<DjTransitionPlan?>(null)

    // Callbacks
    var onTransitionStart: ((DjTrack, DjTrack, TransitionFit) -> Unit)? = null
    var onTransitionProgress: ((Float) -> Unit)? = null
    var onTransitionComplete: ((DjTrack) -> Unit)? = null
    var onTrackEnd: ((DjTrack) -> Unit)? = null
    var onQueueChanged: ((List<DjTrack>) -> Unit)? = null

    init {
        // Process transition events
        coroutineScope.launch {
            transitionChannel.consumeEach { event ->
                handleTransitionEvent(event)
            }
        }
    }

    /** Queue management */
    suspend fun setQueue(tracks: List<DjTrack>) {
        queueMutex.withLock {
            val optimized = if (settings.smartQueue && tracks.size >= 3) {
                optimizeQueueOrder(tracks)
            } else tracks
            _queue.value = optimized
            onQueueChanged?.invoke(optimized)
        }
    }

    suspend fun addTrack(track: DjTrack, index: Int? = null) {
        queueMutex.withLock {
            val current = _queue.value.toMutableList()
            if (index != null && index <= current.size) {
                current.add(index, track)
            } else {
                current.add(track)
            }
            _queue.value = current
            onQueueChanged?.invoke(current)
        }
    }

    suspend fun removeTrack(trackId: String) {
        queueMutex.withLock {
            val current = _queue.value.filter { it.id != trackId }
            _queue.value = current
            onQueueChanged?.invoke(current)
        }
    }

    suspend fun moveTrack(fromIndex: Int, toIndex: Int) {
        queueMutex.withLock {
            val current = _queue.value.toMutableList()
            if (fromIndex in current.indices && toIndex in current.indices) {
                val item = current.removeAt(fromIndex)
                current.add(toIndex, item)
                _queue.value = current
                onQueueChanged?.invoke(current)
            }
        }
    }

    suspend fun clearQueue() {
        queueMutex.withLock {
            _queue.value = emptyList()
            _currentIndex.value = 0
            onQueueChanged?.invoke(emptyList())
        }
    }

    /** Optimize queue order using harmonic/energy/BPM compatibility */
    private fun optimizeQueueOrder(tracks: List<DjTrack>): List<DjTrack> {
        if (tracks.size < 3) return tracks

        val head = tracks.first()
        val remaining = tracks.drop(1).toMutableList()
        val ordered = mutableListOf(head)
        var previous = head

        while (remaining.isNotEmpty()) {
            val next = remaining.maxByOrNull { score(previous, it) } ?: remaining.first()
            ordered += next
            remaining.remove(next)
            previous = next
        }
        return ordered
    }

    /** Compatibility score between two tracks */
    private fun score(from: DjTrack, to: DjTrack): Double {
        val fromTraits = from.songTraits ?: songTraitsProvider(from.id) ?: return 0.0
        val toTraits = to.songTraits ?: songTraitsProvider(to.id) ?: return 0.0

        return DjModeController().score(fromTraits, toTraits, settings.energyTransitionEnabled)
    }

    /** Playback control */
    fun play() {
        _isPlaying.value = true
        if (_queue.value.isNotEmpty() && _currentIndex.value < _queue.value.size) {
            startNextTransition()
        }
    }

    fun pause() {
        _isPlaying.value = false
    }

    fun stop() {
        _isPlaying.value = false
        _currentIndex.value = 0
        _transitionProgress.value = 0f
        _currentTransition.value = null
        _currentFxState.value = null
    }

    fun next() {
        if (_currentIndex.value < _queue.value.size - 1) {
            triggerTransition(_currentIndex.value + 1)
        }
    }

    fun previous() {
        if (_currentIndex.value > 0) {
            triggerTransition(_currentIndex.value - 1)
        }
    }

    fun jumpTo(index: Int) {
        if (index in _queue.value.indices) {
            triggerTransition(index)
        }
    }

    /** Set auto-mix mode */
    fun setAutoMixEnabled(enabled: Boolean) {
        _autoMixEnabled.value = enabled
        if (enabled && _isPlaying.value) {
            startNextTransition()
        }
    }

    /** Set crossfade mode */
    fun setCrossfadeMode(mode: CrossfadeMode) {
        _crossfadeMode.value = mode
    }

    /** Trigger transition to specific queue index */
    private fun triggerTransition(targetIndex: Int) {
        val queue = _queue.value
        if (targetIndex !in queue.indices) return

        val fromIndex = _currentIndex.value
        val fromTrack = if (fromIndex in queue.indices) queue[fromIndex] else null
        val toTrack = queue[targetIndex]

        if (fromTrack == null) {
            // First track - just start playing
            _currentIndex.value = targetIndex
            _transitionProgress.value = 0f
            _currentTransition.value = null
            _currentFxState.value = null
            return
        }

        // Plan transition
        val plan = planTransition(fromTrack, toTrack)
        currentPlanRef.set(plan)

        if (!plan.compatible) {
            // No compatible transition - hard cut
            _currentIndex.value = targetIndex
            _transitionProgress.value = 1f
            _currentTransition.value = null
            onTransitionComplete?.invoke(toTrack)
            if (_autoMixEnabled.value) startNextTransition()
            return
        }

        // Create transition fit
        val fit = createTransitionFit(fromTrack, toTrack, plan)
        _currentTransition.value = fit

        // Select and configure mix move
        val move = if (_crossfadeMode.value == CrossfadeMode.MANUAL) MixMove.NONE
        else MixMoveScheduler.selectMove(
            fromTrack.songTraits ?: songTraitsProvider(fromTrack.id)!!,
            toTrack.songTraits ?: songTraitsProvider(toTrack.id)!!,
            songWavesProvider(fromTrack.id),
            songWavesProvider(toTrack.id),
            beatGridProvider(fromTrack.id),
            beatGridProvider(toTrack.id),
            settings
        )

        val moveParams = MixMoveScheduler.getParams(
            move,
            fromTrack.songTraits ?: songTraitsProvider(fromTrack.id)!!,
            toTrack.songTraits ?: songTraitsProvider(toTrack.id)!!,
            settings
        )

        // Initialize FX state
        val fxState = TransitionFxState.initial(
            fit,
            fromTrack.songTraits ?: songTraitsProvider(fromTrack.id)!!,
            toTrack.songTraits ?: songTraitsProvider(toTrack.id)!!,
            move,
            moveParams
        )
        _currentFxState.value = fxState

        // Notify transition start
        onTransitionStart?.invoke(fromTrack, toTrack, fit)

        // Start transition progress simulation
        coroutineScope.launch {
            simulateTransitionProgress(fit, toTrack, move, moveParams)
        }
    }

    /** Plan transition between two tracks */
    private fun planTransition(from: DjTrack, to: DjTrack): DjTransitionPlan {
        val fromTraits = from.songTraits ?: songTraitsProvider(from.id)
        val toTraits = to.songTraits ?: songTraitsProvider(to.id)

        return DjModeController().transition(fromTraits, toTraits, settings)
    }

    /** Create detailed transition fit */
    private fun createTransitionFit(
        from: DjTrack,
        to: DjTrack,
        plan: DjTransitionPlan
    ): TransitionFit {
        val fromTraits = from.songTraits ?: songTraitsProvider(from.id)!!
        val toTraits = to.songTraits ?: songTraitsProvider(to.id)!!

        val fit = Transitions.fit(
            fromTraits,
            toTraits,
            songWavesProvider(from.id),
            songWavesProvider(to.id),
            beatGridProvider(from.id),
            beatGridProvider(to.id),
            settings
        )

        // Override with plan values if needed
        return if (plan.crossfadeMs != settings.crossfadeMs) {
            fit.copy(lengthMs = plan.crossfadeMs, reason = "${fit.reason}_planned")
        } else fit
    }

    /** Simulate transition progress (in real implementation, this would be driven by audio engine) */
    private fun simulateTransitionProgress(
        fit: TransitionFit,
        toTrack: DjTrack,
        move: MixMove,
        moveParams: MixMoveParams
    ) {
        val durationMs = fit.lengthMs
        val startTime = System.currentTimeMillis()
        val endTime = startTime + durationMs

        coroutineScope.launch {
            while (System.currentTimeMillis() < endTime && _isPlaying.value) {
                val elapsed = System.currentTimeMillis() - startTime
                val progress = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)

                _transitionProgress.value = progress

                // Update FX state
                updateFxState(progress, fit, move, moveParams)

                // Update mix move state
                updateMixMoveState(progress, fit, move, moveParams)

                onTransitionProgress?.invoke(progress)
                kotlinx.coroutines.delay(16) // ~60fps
            }

            // Transition complete
            _transitionProgress.value = 1f
            _currentIndex.value = _queue.value.indexOfFirst { it.id == toTrack.id }
            _currentTransition.value = null
            _currentFxState.value = null
            _currentMixMove.value = MixMoveState()

            onTransitionComplete?.invoke(toTrack)

            // Auto-mix to next track
            if (_autoMixEnabled.value && _isPlaying.value) {
                startNextTransition()
            } else {
                onTrackEnd?.invoke(toTrack)
            }
        }
    }

    /** Update FX state during transition */
    private fun updateFxState(
        progress: Float,
        fit: TransitionFit,
        move: MixMove,
        moveParams: MixMoveParams
    ) {
        val currentFx = _currentFxState.value ?: return

        val baseParams = TransitionFxPresets.forStyle(fit.style)
        val moveParams2 = if (move != MixMove.NONE) TransitionFxState.Companion.getMoveParams(move, moveParams)
        else TransitionFxParams()

        val blended = TransitionFxPresets.blend(baseParams, moveParams2, progress)

        // Calculate gains based on crossfade curve
        val (outGain, inGain) = calculateGains(progress, blended.crossfadeCurve)

        _currentFxState.value = currentFx.copy(
            progress = progress,
            currentParams = blended,
            outgoingGain = outGain,
            incomingGain = inGain,
            outgoingFilterFreq = lerp(blended.filterFreqStart, blended.filterFreqEnd, progress),
            incomingFilterFreq = lerp(blended.filterFreqEnd, blended.filterFreqStart, progress),
            delayFeedback = blended.delayFeedback * (1f - progress),
            reverbMix = blended.reverbMix * (1f - progress),
            bassSwapPosition = if (blended.bassSwapEnabled) progress else 0f,
            brakeSpeed = if (blended.brakeEnabled) 1f - progress else 1f
        )
    }

    /** Update mix move state */
    private fun updateMixMoveState(
        progress: Float,
        fit: TransitionFit,
        move: MixMove,
        moveParams: MixMoveParams
    ) {
        if (move == MixMove.NONE) {
            _currentMixMove.value = MixMoveState()
            return
        }

        // Apply move-specific easing
        val easedProgress = when (move) {
            MixMove.BASS_SWAP -> easeInOutCubic(progress)
            MixMove.FILTER_OUT -> easeOutCubic(progress)
            MixMove.ECHO_OUT -> easeOutExpo(progress)
            MixMove.DJ_CUT -> 1f
            MixMove.FILTER_SWEEP -> easeInOutSine(progress)
            MixMove.REVERB_OUT -> easeOutCubic(progress)
            MixMove.BRAKE -> easeOutExpo(progress)
            else -> progress
        }

        _currentMixMove.value = MixMoveState(
            move = move,
            progress = easedProgress,
            intensity = moveParams.intensity,
            isActive = true,
            parameters = moveParams.toMap(move)
        )
    }

    /** Calculate crossfade gains based on curve type */
    private fun calculateGains(progress: Float, curve: TransitionFxParams.CrossfadeCurve): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        return when (curve) {
            TransitionFxParams.CrossfadeCurve.LINEAR -> (1f - p) to p
            TransitionFxParams.CrossfadeCurve.EQUAL_POWER -> {
                val angle = p * (Math.PI / 2).toFloat()
                cos(angle).toFloat() to sin(angle).toFloat()
            }
            TransitionFxParams.CrossfadeCurve.EQUAL_GAIN -> (1f - p) to p
            TransitionFxParams.CrossfadeCurve.S_CURVE -> {
                val smooth = p * p * (3f - 2f * p)
                (1f - smooth) to smooth
            }
            TransitionFxParams.CrossfadeCurve.QUICK_CUT -> if (p < 0.5f) 1f to 0f else 0f to 1f
        }
    }

    /** Start next transition in auto-mix mode */
    private fun startNextTransition() {
        val nextIndex = _currentIndex.value + 1
        if (nextIndex < _queue.value.size) {
            triggerTransition(nextIndex)
        }
    }

    /** Handle transition events from channel */
    private fun handleTransitionEvent(event: TransitionEvent) {
        when (event) {
            is TransitionEvent.CrossfadeComplete -> {
                // Handled by simulation
            }
            is TransitionEvent.MoveTriggered -> {
                // Handled by simulation
            }
        }
    }

    // Utility functions
    private fun pow(x: Float, y: Float): Float = x.toDouble().pow(y.toDouble()).toFloat()
    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

    private fun easeInOutCubic(t: Float): Float = if (t < 0.5f) 4f * t * t * t else (1f - pow(-2f * t + 2f, 3f) / 2f).toFloat()
    private fun easeOutCubic(t: Float): Float = (1f - pow(1f - t, 3f)).toFloat()
    private fun easeOutExpo(t: Float): Float = if (t == 1f) 1f else (1f - pow(2f, -10f * t)).toFloat()
    private fun easeInOutSine(t: Float): Float = (-(cos(PI * t) - 1f) / 2f).toFloat()
    private fun cos(x: Float): Float = kotlin.math.cos(x.toDouble()).toFloat()
    private fun sin(x: Float): Float = kotlin.math.sin(x.toDouble()).toFloat()

    /** Cleanup */
    fun shutdown() {
        transitionChannel.close()
        // Cancel all child coroutines
        val job = coroutineScope.coroutineContext[Job]
        job?.cancel()
    }
}


/** Transition events for channel communication */
sealed interface TransitionEvent {
    data class CrossfadeComplete(val toTrackId: String) : TransitionEvent
    data class MoveTriggered(val move: MixMove, val progress: Float) : TransitionEvent
}