package com.example.kilo.djmode

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

enum class Deck { A, B }
enum class State { IDLE, PLAYING, CROSSFADING }

/** Crossfade operation mode */
enum class CrossfadeMode { AUTO, ASSISTED, MANUAL }

data class DjTransitionPlan(
    val compatible: Boolean,
    val crossfadeMs: Long,
    val playbackSpeed: Float,
    val score: Double,
    val style: TransitionStyle = TransitionStyle.CROSSFADE,
    val move: MixMove = MixMove.NONE,
    val moveParams: MixMoveParams = MixMoveParams(),
    val fit: TransitionFit? = null
)

/**
 * Enhanced DJ Mode Controller with full automix engine integration.
 * Wraps DjMixEngine for high-level control and UI state management.
 */
class DjModeController(
    private val mixEngine: DjMixEngine? = null,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Main)
) {

    // State - UI friendly flows
    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    private val _activeDeck = MutableStateFlow(Deck.A)
    val activeDeck: StateFlow<Deck> = _activeDeck

    private val _crossfadeProgress = MutableStateFlow(0f)
    val crossfadeProgress: StateFlow<Float> = _crossfadeProgress

    private val _currentTrackA = MutableStateFlow<String?>(null)
    val currentTrackA: StateFlow<String?> = _currentTrackA

    private val _currentTrackB = MutableStateFlow<String?>(null)
    val currentTrackB: StateFlow<String?> = _currentTrackB

    private val _nextTrackId = MutableStateFlow<String?>(null)
    val nextTrackId: StateFlow<String?> = _nextTrackId

    private val _autoMixEnabled = MutableStateFlow(false)
    val autoMixEnabled: StateFlow<Boolean> = _autoMixEnabled

    private val _queue = MutableStateFlow(emptyList<DjTrack>())
    val queue: StateFlow<List<DjTrack>> = _queue

    private val _crossfadeMode = MutableStateFlow(CrossfadeMode.AUTO)
    val crossfadeMode: StateFlow<CrossfadeMode> = _crossfadeMode

    // New: Expose engine state
    val engineQueue: StateFlow<List<DjTrack>> = mixEngine?.queue ?: _queue.asStateFlow()
    val engineCurrentIndex: StateFlow<Int> = mixEngine?.currentIndex ?: MutableStateFlow(0).asStateFlow()
    val engineIsPlaying: StateFlow<Boolean> = mixEngine?.isPlaying ?: MutableStateFlow(false).asStateFlow()
    val engineTransitionProgress: StateFlow<Float> = mixEngine?.transitionProgress ?: _crossfadeProgress.asStateFlow()
    val engineCurrentTransition: StateFlow<TransitionFit?> = mixEngine?.currentTransition ?: MutableStateFlow<TransitionFit?>(null).asStateFlow()
    val engineCurrentMixMove: StateFlow<MixMoveState> = mixEngine?.currentMixMove ?: MutableStateFlow(MixMoveState()).asStateFlow()
    val engineCurrentFxState: StateFlow<TransitionFxState?> = mixEngine?.currentFxState ?: MutableStateFlow<TransitionFxState?>(null).asStateFlow()
    val engineAutoMixEnabled: StateFlow<Boolean> = mixEngine?.autoMixEnabled ?: _autoMixEnabled.asStateFlow()
    val engineCrossfadeMode: StateFlow<CrossfadeMode> = mixEngine?.crossfadeMode ?: _crossfadeMode.asStateFlow()

    /** Legacy queue planning - kept for backward compatibility */
    fun planQueue(queue: List<DjTrack>, settings: DjModeSettings): List<DjTrack> {
        if (!settings.enabled || !settings.smartQueue || queue.size < 3) return queue
        val head = queue.first()
        val remaining = queue.drop(1).toMutableList()
        val ordered = mutableListOf(head)
        var previous = head
        while (remaining.isNotEmpty()) {
            val next = remaining.maxByOrNull { score(previous.songTraits, it.songTraits, settings.energyTransitionEnabled) }
                ?: remaining.first()
            ordered += next
            remaining.remove(next)
            previous = next
        }
        return ordered
    }

    /** Legacy transition planning - kept for backward compatibility */
    fun transition(from: SongTraits?, to: SongTraits?, settings: DjModeSettings): DjTransitionPlan {
        val safe = settings.copy(crossfadeMs = settings.crossfadeMs.coerceIn(2_000L, 8_000L))
        if (!safe.enabled) return DjTransitionPlan(false, 0L, 1f, 0.0)
        val compatibility = score(from, to, safe.energyTransitionEnabled)
        val fromBpm = from?.bpm
        val toBpm = to?.bpm
        val speed = if (safe.beatMatchEnabled && fromBpm != null && toBpm != null) {
            (fromBpm / toBpm).toFloat().coerceIn(0.97f, 1.03f)
        } else 1f

        val style = when {
            safe.harmonicMixingEnabled && from != null && to != null && from.isHarmonicMatch(to) -> TransitionStyle.HARMONIC
            safe.energyTransitionEnabled && (to?.energy ?: 0f) > (from?.energy ?: 0f) + 0.1f -> TransitionStyle.ENERGY_RISE
            safe.energyTransitionEnabled && (to?.energy ?: 0f) < (from?.energy ?: 0f) - 0.1f -> TransitionStyle.ENERGY_DROP
            safe.beatMatchEnabled && fromBpm != null && toBpm != null && abs(fromBpm - toBpm) < 3 -> TransitionStyle.BEAT_MATCH
            else -> TransitionStyle.CROSSFADE
        }

        return DjTransitionPlan(compatibility >= 0.35, safe.crossfadeMs, speed, compatibility, style)
    }

    /** Score compatibility between two tracks (legacy) */
    fun score(from: SongTraits?, to: SongTraits?, energyProgression: Boolean): Double {
        if (from == null || to == null) return 0.0
        val fromBpm = from.bpm
        val toBpm = to.bpm
        val bpmScore = when {
            fromBpm == 0f || toBpm == 0f -> 0.35
            else -> {
                val ratio = (fromBpm / toBpm).toDouble()
                val normalizedRatio = when {
                    ratio in 0.45..0.55 -> ratio * 2.0
                    ratio in 1.8..2.2 -> ratio / 2.0
                    else -> ratio
                }
                (1.0 - kotlin.math.abs(1.0 - normalizedRatio).coerceAtMost(1.0)).coerceIn(0.0, 1.0)
            }
        }
        val fromKey = from.key
        val toKey = to.key
        val keyScore = when {
            fromKey.isNullOrBlank() || toKey.isNullOrBlank() -> 0.35
            else -> harmonicKeyScore(fromKey, toKey)
        }
        val energyDelta = kotlin.math.abs(from.energy - to.energy) / 100.0
        val energyScore = if (energyProgression) {
            if (to.energy + 0.08 >= from.energy) 1.0 - energyDelta * 0.5 else 0.2
        } else 1.0 - energyDelta
        return bpmScore * 0.42 + keyScore * 0.38 + energyScore * 0.20
    }

    /** Queue management - delegates to engine if available */
    fun setQueue(newQueue: List<DjTrack>) {
        _queue.value = newQueue
        mixEngine?.let { engine ->
            coroutineScope.launch { engine.setQueue(newQueue) }
        }
    }

    fun addToQueue(track: DjTrack) {
        val newQueue = _queue.value + track
        _queue.value = newQueue
        mixEngine?.let { engine ->
            coroutineScope.launch { engine.addTrack(track) }
        }
    }

    fun removeFromQueue(trackId: String) {
        _queue.value = _queue.value.filter { it.id != trackId }
        mixEngine?.let { engine ->
            coroutineScope.launch { engine.removeTrack(trackId) }
        }
    }

    fun clearQueue() {
        _queue.value = emptyList()
        mixEngine?.let { engine ->
            coroutineScope.launch { engine.clearQueue() }
        }
    }

    fun moveTrack(fromIndex: Int, toIndex: Int) {
        mixEngine?.let { engine ->
            coroutineScope.launch { engine.moveTrack(fromIndex, toIndex) }
        }
    }

    /** Auto-mix control */
    fun setAutoMixEnabled(enabled: Boolean) {
        _autoMixEnabled.value = enabled
        mixEngine?.setAutoMixEnabled(enabled)
        if (!enabled) {
            _state.value = State.IDLE
        }
    }

    /** Crossfade mode control */
    fun setCrossfadeMode(mode: CrossfadeMode) {
        _crossfadeMode.value = mode
        mixEngine?.setCrossfadeMode(mode)
    }

    /** Playback control */
    fun togglePlay() {
        _state.value = when (_state.value) {
            State.IDLE -> State.PLAYING
            State.PLAYING -> State.IDLE
            State.CROSSFADING -> State.CROSSFADING
            else -> State.IDLE
        }
        mixEngine?.let { engine ->
            if (_state.value == State.PLAYING) engine.play() else engine.pause()
        }
    }

    fun play() {
        _state.value = State.PLAYING
        mixEngine?.play()
    }

    fun pause() {
        _state.value = State.IDLE
        mixEngine?.pause()
    }

    fun stop() {
        _state.value = State.IDLE
        mixEngine?.stop()
    }

    /** Navigation */
    fun crossfadeToNext() {
        _state.value = State.CROSSFADING
        mixEngine?.next()
    }

    fun crossfadeToPrevious() {
        mixEngine?.previous()
    }

    fun jumpTo(index: Int) {
        mixEngine?.jumpTo(index)
    }

    /** Deck loading */
    fun loadTrack(deck: Deck, track: DjTrack) {
        when (deck) {
            Deck.A -> _currentTrackA.value = track.id
            Deck.B -> _currentTrackB.value = track.id
        }
    }

    fun setNextTrack(trackId: String) {
        _nextTrackId.value = trackId
    }

    /** Scoring for queue optimization */
    fun scoreCompatibility(
        from: SongTraits?,
        to: SongTraits?,
        energyProgression: Boolean
    ): Double {
        if (from == null || to == null) return 0.0
        val fromBpm = from.bpm
        val toBpm = to.bpm
        val bpmScore = when {
            fromBpm == 0f || toBpm == 0f -> 0.35
            else -> {
                val ratio = (fromBpm / toBpm).toDouble()
                val normalizedRatio = when {
                    ratio in 0.45..0.55 -> ratio * 2.0
                    ratio in 1.8..2.2 -> ratio / 2.0
                    else -> ratio
                }
                (1.0 - kotlin.math.abs(1.0 - normalizedRatio).coerceAtMost(1.0)).coerceIn(0.0, 1.0)
            }
        }
        val fromKey = from.key
        val toKey = to.key
        val keyScore = when {
            fromKey.isNullOrBlank() || toKey.isNullOrBlank() -> 0.35
            else -> harmonicKeyScore(fromKey, toKey)
        }
        val energyDelta = abs(from.energy - to.energy) / 100.0
        val energyScore = if (energyProgression) {
            if (to.energy + 0.08 >= from.energy) 1.0 - energyDelta * 0.5 else 0.2
        } else 1.0 - energyDelta
        return bpmScore * 0.42 + keyScore * 0.38 + energyScore * 0.20
    }

    /** Harmonic key compatibility scoring */
    fun harmonicKeyScore(first: String, second: String): Double {
        val names = listOf("C", "G", "D", "A", "E", "B", "F#", "C#", "G#", "D#", "A#", "F")
        fun parse(value: String): Pair<Int, Boolean>? {
            val root = value.trim().substringBefore(' ').replace("♭", "b").replace("♯", "#")
            val index = names.indexOf(root)
            if (index < 0) return null
            return index to value.contains("minor", true)
        }
        val a = parse(first) ?: return 0.35
        val b = parse(second) ?: return 0.35
        val distance = min((a.first - b.first + 12) % 12, (b.first - a.first + 12) % 12)
        return when {
            distance == 0 && a.second == b.second -> 1.0
            distance == 0 -> 0.72
            distance == 1 && a.second == b.second -> 0.78
            distance == 5 && a.second == b.second -> 0.74
            else -> 0.0
        }
    }

    /** Get compatible keys for a given key */
    fun getCompatibleKeys(key: String): List<String> = CamelotKey.compatible(key)

    /** Shutdown */
    fun shutdown() {
        mixEngine?.shutdown()
    }
}