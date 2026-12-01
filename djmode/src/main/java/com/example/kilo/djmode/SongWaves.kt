package com.example.kilo.djmode

import kotlin.math.*

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Waveform outline for visual DJ mixing.
 * 100-point RMS outline with sqrt curve for perceptual accuracy.
 */
@Entity(tableName = "song_waves")
@Serializable
data class SongWaves(
    @PrimaryKey val trackId: String,
    val outline: List<Float> = emptyList(), // 100 points, 0.0-1.0 normalized
    val sampleRate: Int = 48000,
    val durationMs: Long = 0,
    val computedAt: Long = System.currentTimeMillis()
) {
    /** Get amplitude at normalized position (0.0-1.0) */
    fun amplitudeAt(position: Float): Float {
        if (outline.isEmpty()) return 0f
        val idx = (position * (outline.size - 1)).toInt().coerceIn(0, outline.size - 1)
        return outline[idx]
    }

    /** Get amplitude at time position in ms */
    fun amplitudeAtMs(timeMs: Long): Float {
        if (durationMs <= 0) return 0f
        return amplitudeAt(timeMs.toFloat() / durationMs)
    }

    /** Get waveform segment for display */
    fun segment(startMs: Long, endMs: Long, points: Int = 100): List<Float> {
        if (outline.isEmpty() || durationMs <= 0) return List(points) { 0f }
        val start = (startMs.toFloat() / durationMs).coerceIn(0f, 1f)
        val end = (endMs.toFloat() / durationMs).coerceIn(0f, 1f)
        return (0 until points).map { i ->
            val pos = start + (end - start) * i / (points - 1)
            amplitudeAt(pos)
        }
    }

    companion object {
        /** Generate 100-point outline from raw audio data */
        fun compute(audioData: FloatArray, sampleRate: Int, targetPoints: Int = 100): SongWaves {
            val frames = audioData.size / 2 // stereo
            val durationMs = (frames * 1000L / sampleRate)
            val framesPerPoint = maxOf(1, frames / targetPoints)
            val outline = FloatArray(targetPoints)

            for (i in 0 until targetPoints) {
                val start = i * framesPerPoint * 2
                val end = minOf(start + framesPerPoint * 2, audioData.size)
                var sumSq = 0.0
                var count = 0
                for (j in start until end step 2) {
                    val left = audioData[j]
                    val right = audioData[j + 1]
                    sumSq += (left * left + right * right) * 0.5
                    count++
                }
                val rms = if (count > 0) sqrt(sumSq / count) else 0.0
                // Sqrt curve for perceptual linearity
                outline[i] = sqrt(rms).toFloat()
            }

            // Normalize to 0-1
            val maxVal = outline.maxOrNull() ?: 1f
            if (maxVal > 0) {
                for (i in outline.indices) outline[i] /= maxVal
            }

            return SongWaves(
                trackId = "", // Set by caller
                outline = outline.toList(),
                sampleRate = sampleRate,
                durationMs = durationMs
            )
        }

        fun empty(trackId: String) = SongWaves(trackId = trackId)
    }
}