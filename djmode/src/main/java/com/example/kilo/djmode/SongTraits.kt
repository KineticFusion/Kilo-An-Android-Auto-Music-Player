package com.example.kilo.djmode

import kotlin.math.*

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Musical traits of a track for DJ mixing.
 * BPM, Key, Energy, LUFS - computed once and cached.
 */
@Entity(tableName = "song_traits")
@Serializable
data class SongTraits(
    @PrimaryKey val trackId: String,
    val bpm: Float = 0f,
    val key: String = "",           // Camelot notation: "8A", "3B", etc.
    val keyConfidence: Float = 0f,  // 0-1
    val energy: Float = 0.5f,       // 0-1
    val lufs: Float = -14f,         // Integrated LUFS
    val durationMs: Long = 0,
    val cuePoints: List<CuePoint> = emptyList(),
    val beatGrid: BeatGrid? = null,
    val primaryArtist: String = "",  // Primary artist name for mix variety
    val analyzedAt: Long = System.currentTimeMillis(),
    val analysisVersion: Int = 1
) {
    /** Camelot key to numeric index (0-23 for major/minor) */
    val camelotIndex: Int
        get() = CamelotKey.parse(key)?.index ?: -1

    /** Check if harmonically compatible with another key */
    fun isHarmonicMatch(other: SongTraits): Boolean {
        val a = camelotIndex
        val b = other.camelotIndex
        if (a < 0 || b < 0) return false
        val diff = abs(a - b)
        // Same key, relative major/minor, or perfect fifth
        return diff == 0 || diff == 1 || diff == 5 || diff == 7 || diff == 11 || diff == 12
    }

    /** Energy difference for progression planning */
    fun energyDelta(other: SongTraits): Float = other.energy - energy

    /** BPM ratio for beatmatching */
    fun bpmRatio(other: SongTraits): Float {
        if (bpm <= 0 || other.bpm <= 0) return 1f
        return bpm / other.bpm
    }

    companion object {
        fun empty(trackId: String) = SongTraits(trackId = trackId)
    }
}

@Serializable
data class CuePoint(
    val positionMs: Long,
    val type: CueType = CueType.HOT_CUE,
    val label: String = "",
    val color: Int = 0xFFFFFFFF.toInt()
) {
    enum class CueType { HOT_CUE, LOOP_IN, LOOP_OUT, GRID, LOAD, FADE_IN, FADE_OUT }
}

@Serializable
data class BeatGrid(
    val firstBeatMs: Long,
    val bpm: Float,
    val confidence: Float,
    val beats: List<Long> // Absolute positions of each beat in ms
) {
    /** Find nearest beat to a position */
    fun nearestBeat(positionMs: Long): Long? = beats.minByOrNull { abs(it - positionMs) }

    /** Get beat number at position (0-indexed) */
    fun beatNumber(positionMs: Long): Int = beats.indexOfFirst { it >= positionMs }.takeIf { it >= 0 } ?: beats.lastIndex

    /** Snap position to nearest beat */
    fun snapToBeat(positionMs: Long, maxDeviationMs: Long = 200): Long {
        return nearestBeat(positionMs)?.let { beat ->
            if (abs(beat - positionMs) <= maxDeviationMs) beat else positionMs
        } ?: positionMs
    }
}

object CamelotKey {
    // Camelot wheel: 1A-12A (minor), 1B-12B (major)
    private val keys = listOf(
        "1A" to 0, "2A" to 1, "3A" to 2, "4A" to 3, "5A" to 4, "6A" to 5,
        "7A" to 6, "8A" to 7, "9A" to 8, "10A" to 9, "11A" to 10, "12A" to 11,
        "1B" to 12, "2B" to 13, "3B" to 14, "4B" to 15, "5B" to 16, "6B" to 17,
        "7B" to 18, "8B" to 19, "9B" to 20, "10B" to 21, "11B" to 22, "12B" to 23
    ).toMap()

    private val indexToKey = keys.entries.associate { it.value to it.key }

    data class Parsed(val index: Int, val number: Int, val isMinor: Boolean)

    fun parse(key: String): Parsed? {
        val upper = key.uppercase().trim()
        val index = keys[upper] ?: return null
        val number = (index % 12) + 1
        val isMinor = index < 12
        return Parsed(index, number, isMinor)
    }

    fun fromIndex(index: Int): String = indexToKey[index % 24] ?: "1A"

    /** Get harmonically compatible keys */
    fun compatible(key: String): List<String> {
        parse(key)?.let { parsed ->
            val idx = parsed.index
            val compat = mutableSetOf<String>()
            // Same key
            compat += fromIndex(idx)
            // Relative major/minor
            compat += fromIndex((idx + 12) % 24)
            // Perfect fifth (dominant)
            compat += fromIndex((idx + 7) % 24)
            // Perfect fourth (subdominant)
            compat += fromIndex((idx + 5) % 24)
            // Adjacent
            compat += fromIndex((idx + 1) % 24)
            compat += fromIndex((idx + 23) % 24)
            return compat.toList()
        }
        return emptyList()
    }
}