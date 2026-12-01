package com.example.kilo.discovery

import android.content.Context
import android.content.SharedPreferences
import com.example.kilo.companion.ListeningEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import kotlin.math.exp

@Serializable
data class TrackAffinity(
    val trackId: String,
    var affinity: Double = 0.0,
    var lastPlayedAtMs: Long = 0L,
    var playCount: Int = 0,
    var skipCount: Int = 0
)

@Serializable
data class ArtistAffinity(
    val artistName: String,
    var affinity: Double = 0.0,
    var playCount: Int = 0,
    var skipCount: Int = 0
)

@Serializable
data class TasteProfileData(
    val tracks: MutableMap<String, TrackAffinity> = mutableMapOf(),
    val artists: MutableMap<String, ArtistAffinity> = mutableMapOf(),
    val timeBuckets: MutableMap<String, MutableMap<String, Int>> = mutableMapOf() // bucket -> trackId -> count
)

class TasteProfileStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("taste_profile_store", Context.MODE_PRIVATE)
    private var data: TasteProfileData = loadData()

    private fun loadData(): TasteProfileData {
        val jsonStr = prefs.getString("data", null) ?: return TasteProfileData()
        return try {
            Json.decodeFromString(jsonStr)
        } catch (e: Exception) {
            TasteProfileData()
        }
    }

    private fun saveData() {
        prefs.edit().putString("data", Json.encodeToString(data)).apply()
    }

    fun recordInteraction(event: ListeningEvent, isLiked: Boolean = false, isImported: Boolean = false) {
        val trackId = event.trackId
        val artist = event.artist

        val trackData = data.tracks.getOrPut(trackId) { TrackAffinity(trackId) }
        val artistData = data.artists.getOrPut(artist) { ArtistAffinity(artist) }

        trackData.lastPlayedAtMs = System.currentTimeMillis()

        val completionRatio = if (event.durationMs > 0) event.listenedMs.toDouble() / event.durationMs else 0.0
        val completedPlay = event.listenedMs >= 30_000L || completionRatio >= 0.5
        val earlySkip = event.listenedMs < 30_000L && event.action == "skip"

        if (completedPlay) {
            trackData.affinity += 1.0
            trackData.playCount++
            artistData.affinity += 0.6
            artistData.playCount++

            // Time bucket
            val bucket = getTimeBucket(event.atMs)
            val bucketMap = data.timeBuckets.getOrPut(bucket) { mutableMapOf() }
            bucketMap[trackId] = (bucketMap[trackId] ?: 0) + 1
        } else if (earlySkip) {
            trackData.affinity -= 0.6
            trackData.skipCount++
            artistData.affinity -= 0.25
            artistData.skipCount++
        }

        if (isLiked || isImported) {
            trackData.affinity += 1.5
            artistData.affinity += 1.5
        }

        saveData()
    }

    fun getTrackAffinity(trackId: String): Double {
        return data.tracks[trackId]?.affinity ?: 0.0
    }

    fun getArtistAffinity(artistName: String): Double {
        return data.artists[artistName]?.affinity ?: 0.0
    }

    fun getLastPlayedAt(trackId: String): Long {
        return data.tracks[trackId]?.lastPlayedAtMs ?: 0L
    }

    fun getTimeContextScore(trackId: String, currentMs: Long): Double {
        val bucket = getTimeBucket(currentMs)
        val bucketMap = data.timeBuckets[bucket] ?: return 0.0
        val count = bucketMap[trackId] ?: 0
        return if (count > 0) 1.0 else 0.0
    }

    fun applySkipDecay(trackId: String, currentMs: Long): Double {
        val trackData = data.tracks[trackId] ?: return 0.0
        if (trackData.skipCount == 0) return 0.0
        val daysSinceLastPlay = (currentMs - trackData.lastPlayedAtMs) / (1000 * 60 * 60 * 24).toDouble()
        // Exponential decay over 7 days
        return (0.45 * trackData.skipCount) * exp(-daysSinceLastPlay / 7.0)
    }

    fun getTopTracks(limit: Int = 10, sinceMs: Long = 0L): List<TrackAffinity> {
        return data.tracks.values
            .filter { it.lastPlayedAtMs >= sinceMs && it.playCount > 0 }
            .sortedByDescending { it.affinity }
            .take(limit)
    }

    private fun getTimeBucket(timeMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timeMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 6..10 -> "MORNING"
            in 11..16 -> "DAY"
            in 17..21 -> "EVENING"
            else -> "NIGHT"
        }
    }
}