package com.example.kilo.recommendation.personalization

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.ListenableWorker.Result
import com.example.kilo.companion.CompanionProfile
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.companion.PlayedSongHistoryProvider
import com.example.kilo.companion.SongItemClean
import com.example.kilo.models.HomeShelf
import com.example.kilo.mood.TrackFeatureInput
import com.example.kilo.mood.TrackFeatureProfile
import com.example.kilo.mood.TrackFeatureDatabase
import com.example.kilo.mood.SongFeatureExtractionPipeline
import com.example.kilo.recommendation.GenomeXRecommendationEngine
import com.example.kilo.recommendation.genome.GenomeDatabase
import com.example.kilo.Favorites
import com.example.kilo.YtRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WorkManager worker for generating Discovery Weekly at 4 AM every Monday.
 * Fetches necessary data and triggers DiscoveryWeeklyEngine.generate().
 */
class DiscoveryWeeklyWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val context = applicationContext
            val prefs = context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
            val enabled = prefs.getBoolean("daily_mixes_enabled", true)

            if (!enabled) {
                return@withContext Result.success()
            }

            // Initialize PlayedSongHistory via provider
            PlayedSongHistoryProvider.get().init(context)

            // Get recent listening events
            val recentEvents = PlayedSongHistoryProvider.withHistory { it.listeningEvents(500) }

            // Get catalog tracks for feature extraction
            val catalogFetch = YtRepo.fetchHomeCatalog(maxPages = 2)
            val shelves: List<com.example.kilo.models.HomeShelf> = catalogFetch.shelves
            val catalog: List<SongItemClean> = shelves.flatMap { shelf -> shelf.songs }

            if (catalog.isEmpty()) {
                return@withContext Result.success()
            }

            val likedIds = Favorites.ids() + getFavoriteIdsFromState(context)
            val downloadedIds = getDownloadedIdsFromState(context)
            val favoriteTrackIds = Favorites.ids()
            val now = System.currentTimeMillis()

            // Build feature inputs
            val cached = TrackFeatureDatabase.read(context, catalog.map { it.id })
            val inputs = catalog.map { song: SongItemClean ->
                val aliases = setOf(song.id, song.videoId).filter(String::isNotBlank).toSet()
                val trackEvents = recentEvents.filter { it.trackId in aliases }
                TrackFeatureInput(
                    id = song.id,
                    aliases = aliases,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationMs = song.durationMs,
                    retrievalGenres = trackEvents.flatMap { it.genres }.toSet(),
                    languageHint = song.languageCode.ifBlank {
                        trackEvents.firstOrNull { it.language.isNotBlank() }?.language ?: ""
                    },
                    liked = aliases.any { it in likedIds },
                    downloaded = aliases.any { it in downloadedIds }
                )
            }

            // Extract profiles
            val profiles = inputs.map { input: TrackFeatureInput ->
                cached[input.id]?.takeIf { now - it.updatedAtMs < 7L * 24L * 60L * 60L * 1000L }
                    ?: SongFeatureExtractionPipeline.extract(input, recentEvents, now)
            }

            val albumsMap: Map<String, String> = catalog.associate { it.id to it.album }
            val user = CompanionProfile() // Use current profile

            // Generate discovery weekly
            DiscoveryWeeklyEngine.initialize(context)
            if (DiscoveryWeeklyEngine.needsRefresh(context)) {
                DiscoveryWeeklyEngine.generate(context, profiles, user, recentEvents, favoriteTrackIds, albumsMap)
            }

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    private fun getFavoriteIdsFromState(context: Context): Set<String> {
        val prefs = context.getSharedPreferences("vybe_app_state", Context.MODE_PRIVATE)
        val json = prefs.getString("favorite_ids", "[]")
        return try {
            org.json.JSONArray(json).let { arr ->
                (0 until arr.length()).map { arr.getString(it) }.toSet()
            }
        } catch (e: Exception) {
            emptySet()
        }
    }

    private fun getDownloadedIdsFromState(context: Context): Set<String> {
        val prefs = context.getSharedPreferences("vybe_app_state", Context.MODE_PRIVATE)
        val json = prefs.getString("downloaded_ids", "[]")
        return try {
            org.json.JSONArray(json).let { arr ->
                (0 until arr.length()).map { arr.getString(it) }.toSet()
            }
        } catch (e: Exception) {
            emptySet()
        }
    }

    companion object {
        const val WORK_NAME = "discovery_weekly_generation"
    }
}