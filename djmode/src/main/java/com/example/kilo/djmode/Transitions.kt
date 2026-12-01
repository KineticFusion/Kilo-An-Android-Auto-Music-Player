package com.example.kilo.djmode

import kotlin.math.*
import kotlinx.serialization.Serializable

/**
 * Transition fitting and style definitions for DJ mode.
 * Based on Prism's Transitions.kt - provides automatic transition length
 * calculation and beat-snap functionality.
 */
@Serializable
data class TransitionFit(
    val outMs: Long,
    val inMs: Long,
    val lengthMs: Long,
    val style: TransitionStyle,
    val snap: Boolean,
    val confidence: Float = 1f,
    val reason: String = "auto"
)

/**
 * Transition style enum with automatic duration and behavior.
 */
enum class TransitionStyle(val key: String, val defaultLengthMs: Long) {
    CROSSFADE("crossfade", 6000),
    BEAT_MATCH("beat_match", 8000),
    HARMONIC("harmonic", 12000),
    ENERGY_RISE("energy_rise", 8000),
    ENERGY_DROP("energy_drop", 8000),
    QUICK_CUT("quick_cut", 1000),
    ECHO_OUT("echo_out", 4000),
    FILTER_SWEEP("filter_sweep", 6000),
    BASS_SWAP("bass_swap", 8000),
    DJ_CUT("dj_cut", 500);

    companion object {
        fun of(key: String): TransitionStyle = values().firstOrNull { it.key == key } ?: CROSSFADE
    }
}

/**
 * Transition engine for fitting transitions between two tracks.
 * Automatically calculates optimal crossfade points based on track analysis.
 */
object Transitions {

    /** Maximum lookahead for outro detection (30 seconds) */
    private const val OUTRO_LOOKAHEAD_MS = 30_000L

    /** Maximum lookbehind for intro detection (30 seconds) */
    private const val INTRO_LOOKBEHIND_MS = 30_000L

    /** Minimum crossfade length */
    private const val MIN_LENGTH_MS = 1_000L

    /** Maximum crossfade length */
    private const val MAX_LENGTH_MS = 30_000L

    /**
     * Compute optimal transition between two tracks using their SongTraits and SongWaves.
     * Returns a fitted Transition with automatic length and style selection.
     */
    fun fit(
        from: SongTraits,
        to: SongTraits,
        fromWaves: SongWaves?,
        toWaves: SongWaves?,
        fromBeatGrid: BeatGrid?,
        toBeatGrid: BeatGrid?,
        settings: DjModeSettings
    ): TransitionFit {

        // Determine transition style based on track properties
        val style = determineStyle(from, to, settings)

        // Calculate base crossfade points
        val (outMs, inMs, lengthMs) = calculatePoints(
            from, to, fromWaves, toWaves, fromBeatGrid, toBeatGrid, style, settings
        )

        // Apply beat-snapping if enabled
        val snapResult = if (settings.beatMatchEnabled && style.snapToBeat) {
            snapToBeats(outMs, inMs, lengthMs, fromBeatGrid, toBeatGrid)
        } else {
            SnapResult(outMs, inMs, lengthMs, false)
        }
        val snappedOut = snapResult.outMs
        val snappedIn = snapResult.inMs
        val snappedLength = snapResult.lengthMs
        val snapped = snapResult.snapped

        // Calculate confidence based on analysis quality
        val confidence = calculateConfidence(from, to, fromWaves, toWaves, fromBeatGrid, toBeatGrid, style)

        return TransitionFit(
            outMs = snappedOut,
            inMs = snappedIn,
            lengthMs = snappedLength,
            style = style,
            snap = snapped,
            confidence = confidence,
            reason = "${style.key}_${if (snapped) "snapped" else "free"}"
        )
    }

    /**
     * Determine the best transition style based on track compatibility.
     */
    private fun determineStyle(from: SongTraits, to: SongTraits, settings: DjModeSettings): TransitionStyle {
        val harmonicMatch = from.isHarmonicMatch(to)
        val bpmDiff = abs(from.bpm - to.bpm)
        val energyDelta = to.energy - from.energy

        // Explicit user preference takes priority
        if (settings.defaultTransitionStyle != "CROSSFADE") {
            return TransitionStyle.of(settings.defaultTransitionStyle)
        }

        // Automatic style selection
        return when {
            // Harmonic mixing - best for key-compatible tracks
            settings.harmonicMixingEnabled && harmonicMatch && bpmDiff < 8 -> TransitionStyle.HARMONIC

            // Energy transitions
            settings.energyTransitionEnabled && energyDelta > 0.15 -> TransitionStyle.ENERGY_RISE
            settings.energyTransitionEnabled && energyDelta < -0.15 -> TransitionStyle.ENERGY_DROP

            // Beat matching for similar tempos
            settings.beatMatchEnabled && bpmDiff < 3 -> TransitionStyle.BEAT_MATCH

            // Special styles for large BPM changes
            bpmDiff > 20 && from.bpm > 0 && to.bpm > 0 -> TransitionStyle.BASS_SWAP

            // Default crossfade
            else -> TransitionStyle.CROSSFADE
        }
    }

    /**
     * Calculate optimal crossfade points (out, in, length) based on waveforms and style.
     */
    private fun calculatePoints(
        from: SongTraits,
        to: SongTraits,
        fromWaves: SongWaves?,
        toWaves: SongWaves?,
        fromBeatGrid: BeatGrid?,
        toBeatGrid: BeatGrid?,
        style: TransitionStyle,
        settings: DjModeSettings
    ): Triple<Long, Long, Long> {

        val durationFrom = from.durationMs
        val durationTo = to.durationMs

        // Base crossfade length from style
        var lengthMs = style.defaultLengthMs.coerceIn(MIN_LENGTH_MS, MAX_LENGTH_MS)

        // Adjust length based on style specifics
        lengthMs = when (style) {
            TransitionStyle.QUICK_CUT, TransitionStyle.DJ_CUT -> MIN_LENGTH_MS
            TransitionStyle.HARMONIC -> (lengthMs * 1.5).toLong().coerceAtMost(MAX_LENGTH_MS)
            TransitionStyle.BASS_SWAP -> (lengthMs * 1.2).toLong().coerceAtMost(MAX_LENGTH_MS)
            else -> lengthMs
        }

        // Calculate out point (when to start fading out current track)
        var outMs = maxOf(0L, durationFrom - OUTRO_LOOKAHEAD_MS)

        // Use waveform analysis to find better outro point
        fromWaves?.let { waves ->
            val outroStart = findOutroStart(waves, durationFrom)
            if (outroStart > 0) {
                outMs = maxOf(outMs, outroStart)
            }
        }

        // Use beat grid for outro if available
        fromBeatGrid?.let { grid ->
            val beatOut = grid.nearestBeat(outMs)
            if (beatOut != null) outMs = beatOut
        }

        // Calculate in point (when to start fading in next track)
        var inMs = minOf(INTRO_LOOKBEHIND_MS, durationTo / 4)

        // Use waveform analysis to find better intro point
        toWaves?.let { waves ->
            val introEnd = findIntroEnd(waves, durationTo)
            if (introEnd > 0) {
                inMs = minOf(inMs, introEnd)
            }
        }

        // Use beat grid for intro if available
        toBeatGrid?.let { grid ->
            val beatIn = grid.nearestBeat(inMs)
            if (beatIn != null) inMs = beatIn
        }

        // Ensure we have enough room for the crossfade
        if (outMs + lengthMs > durationFrom) {
            outMs = maxOf(0L, durationFrom - lengthMs)
        }

        return Triple(outMs, inMs, lengthMs)
    }

    /**
     * Find outro start point using waveform energy analysis.
     * Looks for the last sustained energy section before fade-out.
     */
    private fun findOutroStart(waves: SongWaves, durationMs: Long): Long {
        if (waves.outline.isEmpty()) return 0L

        val points = waves.outline.size
        val windowSize = maxOf(1, points / 20) // ~5% window

        // Scan from end backwards looking for energy drop
        for (i in points - windowSize downTo windowSize) {
            val window = waves.outline.subList(i - windowSize, i)
            val avgEnergy = window.average()
            val nextWindow = if (i + windowSize < points) {
                waves.outline.subList(i, i + windowSize).average()
            } else 0.0

            // If energy drops significantly, this might be the outro start
            if (avgEnergy > 0.3 && nextWindow < avgEnergy * 0.5) {
                return (i.toFloat() / points * durationMs).toLong()
            }
        }
        return 0L
    }

    /**
     * Find intro end point using waveform energy analysis.
     * Looks for the first sustained energy section after fade-in.
     */
    private fun findIntroEnd(waves: SongWaves, durationMs: Long): Long {
        if (waves.outline.isEmpty()) return 0L

        val points = waves.outline.size
        val windowSize = maxOf(1, points / 20)

        // Scan from start forwards looking for energy rise
        for (i in windowSize until points - windowSize) {
            val prevWindow = waves.outline.subList(i - windowSize, i).average()
            val window = waves.outline.subList(i, i + windowSize).average()

            // If energy rises significantly and sustains, intro is over
            if (prevWindow < 0.2 && window > 0.3) {
                return (i.toFloat() / points * durationMs).toLong()
            }
        }
        return 0L
    }

    /**
     * Snap crossfade points to beats for tighter mixing.
     */
    private fun snapToBeats(
        outMs: Long,
        inMs: Long,
        lengthMs: Long,
        fromGrid: BeatGrid?,
        toGrid: BeatGrid?
    ): SnapResult {

        var snappedOut = outMs
        var snappedIn = inMs
        var snapped = false

        // Snap out point to nearest beat in outgoing track
        fromGrid?.let { grid ->
            val beatOut = grid.nearestBeat(outMs)
            if (beatOut != null && abs(beatOut - outMs) <= 200) {
                snappedOut = beatOut
                snapped = true
            }
        }

        // Snap in point to nearest beat in incoming track
        toGrid?.let { grid ->
            val beatIn = grid.nearestBeat(inMs)
            if (beatIn != null && abs(beatIn - inMs) <= 200) {
                snappedIn = beatIn
                snapped = true
            }
        }

        // Adjust length to maintain alignment if both snapped
        var snappedLength = lengthMs
        if (snapped) {
            // Try to align to musical phrase (4, 8, 16 beats)
            val phraseBeats = listOf(4, 8, 16)
            val fromBpm = fromGrid?.bpm ?: 120f
            val beatDurationMs = 60_000f / fromBpm

            for (beats in phraseBeats) {
                val phraseMs = (beats * beatDurationMs).toLong()
                if (abs(snappedLength - phraseMs) < phraseMs * 0.3) {
                    snappedLength = phraseMs
                    break
                }
            }
        }

        return SnapResult(snappedOut, snappedIn, snappedLength, snapped)
    }

    private data class SnapResult(
        val outMs: Long,
        val inMs: Long,
        val lengthMs: Long,
        val snapped: Boolean
    )

    /**
     * Calculate confidence score for the transition (0-1).
     */
    private fun calculateConfidence(
        from: SongTraits,
        to: SongTraits,
        fromWaves: SongWaves?,
        toWaves: SongWaves?,
        fromBeatGrid: BeatGrid?,
        toBeatGrid: BeatGrid?,
        style: TransitionStyle
    ): Float {
        var confidence = 0.5f

        // BPM confidence
        if (from.bpm > 0 && to.bpm > 0) {
            val bpmDiff = abs(from.bpm - to.bpm)
            confidence += when {
                bpmDiff < 1 -> 0.2f
                bpmDiff < 3 -> 0.15f
                bpmDiff < 5 -> 0.1f
                else -> -0.1f
            }
        }

        // Key confidence
        if (from.isHarmonicMatch(to)) {
            confidence += 0.15f
        }

        // Waveform data confidence
        if (fromWaves != null && fromWaves.outline.isNotEmpty()) confidence += 0.1f
        if (toWaves != null && toWaves.outline.isNotEmpty()) confidence += 0.1f

        // Beat grid confidence
        if (fromBeatGrid != null && fromBeatGrid.confidence > 0.7f) confidence += 0.1f
        if (toBeatGrid != null && toBeatGrid.confidence > 0.7f) confidence += 0.1f

        // Style-specific confidence
        confidence += when (style) {
            TransitionStyle.HARMONIC -> if (from.isHarmonicMatch(to)) 0.1f else -0.2f
            TransitionStyle.BEAT_MATCH -> if (abs(from.bpm - to.bpm) < 3) 0.1f else -0.15f
            TransitionStyle.BASS_SWAP -> 0.05f
            else -> 0f
        }

        return confidence.coerceIn(0f, 1f)
    }

    /**
     * Quick transition for live DJ cutting.
     */
    fun quickCut(from: SongTraits, to: SongTraits): TransitionFit {
        return TransitionFit(
            outMs = maxOf(0L, from.durationMs - 500),
            inMs = 0L,
            lengthMs = 500L,
            style = TransitionStyle.QUICK_CUT,
            snap = false,
            confidence = 0.7f,
            reason = "manual_quick_cut"
        )
    }

    /**
     * DJ Cut - instant cut on the beat.
     */
    fun djCut(from: SongTraits, to: SongTraits, fromBeatGrid: BeatGrid?, toBeatGrid: BeatGrid?): TransitionFit {
        val outMs = fromBeatGrid?.nearestBeat(from.durationMs - 2000) ?: (from.durationMs - 500)
        val inMs = toBeatGrid?.nearestBeat(500) ?: 0L

        return TransitionFit(
            outMs = outMs,
            inMs = inMs,
            lengthMs = 200L,
            style = TransitionStyle.DJ_CUT,
            snap = true,
            confidence = 0.8f,
            reason = "manual_dj_cut"
        )
    }
}

/**
 * Extension for TransitionStyle to add beat-snap behavior.
 */
private val TransitionStyle.snapToBeat: Boolean
    get() = this in setOf(TransitionStyle.BEAT_MATCH, TransitionStyle.HARMONIC, TransitionStyle.BASS_SWAP, TransitionStyle.DJ_CUT)