package com.example.kilo.domain.audio

import android.content.Context
import com.example.kilo.companion.SongItemClean
import com.example.kilo.data.local.ChorusPeakEntity
import com.example.kilo.data.local.KiloV38Database
import com.example.kilo.lyrics.LyricsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Estimates each track's peak-energy chorus timestamp ("Skip to the Best Part")
 * via cached ChorusPeakEntity, dense synced-lyric chorus repetition, or ~35% duration fallback.
 */
object BestPartEstimator {
    suspend fun estimatePeakMs(context: Context, song: SongItemClean): Long = withContext(Dispatchers.IO) {
        val key = song.videoId.ifBlank { song.id }
        val durationMs = song.durationMs.takeIf { it > 0L } ?: 30_000L
        val maxSafeMs = (durationMs - 3_000L).coerceAtLeast(0L)
        if (durationMs < 15_000L) {
            return@withContext (durationMs * 0.35).toLong().coerceIn(0L, maxSafeMs)
        }
        if (key.isNotBlank()) {
            KiloV38Database.get(context).dao().getChorusPeak(key)?.let {
                if (it.peakMs in 3_000L..maxSafeMs) return@withContext it.peakMs
            }
        }

        // Check synced lyrics for repeated chorus lines
        val lyrics = runCatching { LyricsManager.cached(song) ?: LyricsManager.find(song) }.getOrNull()
        val lines = lyrics?.lines.orEmpty().filter { it.startMs > 5_000L && it.content.isNotBlank() }
        if (lines.size >= 6) {
            val counts = lines.groupingBy { it.content.trim().lowercase() }.eachCount()
            val chorusLine = lines.firstOrNull { (counts[it.content.trim().lowercase()] ?: 0) >= 2 }
            if (chorusLine != null && chorusLine.startMs <= maxSafeMs) {
                if (key.isNotBlank()) {
                    KiloV38Database.get(context).dao().upsertChorusPeak(
                        ChorusPeakEntity(trackKey = key, peakMs = chorusLine.startMs, confidence = 0.85f)
                    )
                }
                return@withContext chorusLine.startMs
            }
        }

        // Fallback: ~35% of track duration clamped safely within track bounds
        (durationMs * 0.35).toLong().coerceIn(0L, maxSafeMs)
    }
}
