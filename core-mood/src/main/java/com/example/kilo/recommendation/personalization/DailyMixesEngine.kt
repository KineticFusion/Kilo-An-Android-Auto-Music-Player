package com.example.kilo.recommendation.personalization

import android.content.Context
import android.content.SharedPreferences
import com.example.kilo.companion.PlayedSongHistory
import com.example.kilo.companion.PlayedSongHistoryProvider
import com.example.kilo.companion.SongItemClean
import com.example.kilo.companion.CompanionProfile
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.mood.TrackFeatureProfile
import com.example.kilo.recommendation.GenomeXRecommendationEngine
import com.example.kilo.recommendation.genome.GenomeBuilder
import com.example.kilo.recommendation.genome.GenomeDatabase
import com.example.kilo.recommendation.genome.SimilarityGraph
import com.example.kilo.recommendation.genome.TrackGenome
import com.example.kilo.recommendation.home.HomeFeedEngine
import com.example.kilo.recommendation.user.UserDNA
import com.example.kilo.streaming.HybridTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * Generates 4-6 Daily Mixes refreshed daily at 4 AM local time.
 * Groups recent listening history by genre/mood/artist affinity using GenomeX.
 * Each mix contains 30-50 tracks with coherent genre/theme.
 */
object DailyMixesEngine {
    private const val TAG = "DailyMixesEngine"
    private const val PREFS_NAME = "vybe_daily_mixes_v1"
    private const val KEY_SHELVES_JSON = "daily_mixes_shelves"
    private const val KEY_GENERATED_DATE = "daily_mixes_date"
    private const val KEY_GENERATION_VERSION = "daily_mixes_version"
    private const val CURRENT_VERSION = 2

    private const val MIX_COUNT = 6
    private const val TRACKS_PER_MIX_MIN = 30
    private const val TRACKS_PER_MIX_MAX = 50
    private const val HISTORY_DAYS = 30
    private const val REFRESH_HOUR = 4 // 4 AM

    @Volatile
    private var cachedShelves: List<DailyMixShelf> = emptyList()

    @Volatile
    private var initialized = false

    data class DailyMixShelf(
        val title: String,
        val songs: List<HybridTrack>,
        val seedGenre: String,
        val seedArtist: String? = null,
        val coverUrl: String = "",
        val generatedAtMs: Long = System.currentTimeMillis()
    ) {
        val trackCount: Int = songs.size
        val id: String = title.lowercase(Locale.ROOT).replace(" ", "_").replace("&", "").replace(".", "")
        val subtitle: String = seedArtist?.let { "By $it" } ?: seedGenre
    }

    /** Initialize and load cached daily mixes if fresh. */
    @Synchronized
    fun initialize(context: Context): List<DailyMixShelf> {
        if (initialized && cachedShelves.isNotEmpty() && isCacheFresh(context)) {
            return cachedShelves
        }
        initialized = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SHELVES_JSON, null)
        val savedDate = prefs.getLong(KEY_GENERATED_DATE, 0L)
        val savedVersion = prefs.getInt(KEY_GENERATION_VERSION, 0)

        val today = getTodayKey()
        if (raw != null && savedDate == today && savedVersion == CURRENT_VERSION) {
            cachedShelves = parseShelves(raw)
            return cachedShelves
        }

        // Cache stale or version mismatch - generate fresh
        cachedShelves = emptyList()
        return emptyList()
    }

    /** Get cached daily mixes (may be empty if not generated yet). */
    fun get(): List<DailyMixShelf> = cachedShelves

    /** Check if daily mixes need regeneration. */
    fun needsRefresh(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDate = prefs.getLong(KEY_GENERATED_DATE, 0L)
        val savedVersion = prefs.getInt(KEY_GENERATION_VERSION, 0)
        val today = getTodayKey()
        return savedDate != today || savedVersion != CURRENT_VERSION
    }

    /** Generate daily mixes asynchronously. */
    suspend fun generate(
        context: Context,
        profiles: List<TrackFeatureProfile>,
        user: CompanionProfile,
        events: List<ListeningEvent>,
        albums: Map<String, String> = emptyMap()
    ): List<DailyMixShelf> = withContext(Dispatchers.IO) {
        if (profiles.isEmpty() || events.isEmpty()) {
            return@withContext generateFallbackMixes(context, profiles)
        }

        val nowMs = System.currentTimeMillis()
        val recentEvents = events.filter { nowMs - it.atMs <= HISTORY_DAYS * 86_400_000L }
        if (recentEvents.isEmpty()) {
            return@withContext generateFallbackMixes(context, profiles)
        }

        // Build genomes using GenomeXRecommendationEngine utilities
        val genomes = GenomeXRecommendationEngine.buildGenomes(context, profiles, albums, events)
        GenomeDatabase.put(context, genomes)

        val genomesByAlias = GenomeXRecommendationEngine.buildGenomesByAlias(profiles, genomes)
        val userDNA = GenomeXRecommendationEngine.buildUserDNA(user, events, genomesByAlias)

        // Group recent events by genre/artist affinity
        val genreGroups = groupEventsByGenre(recentEvents, genomesByAlias)
        val artistGroups = groupEventsByArtist(recentEvents)

        // Build mix definitions from top genre/artist clusters
        val mixDefinitions = buildMixDefinitions(genreGroups, artistGroups, genomes, userDNA)

        // Generate tracks for each mix
        val shelves = mutableListOf<DailyMixShelf>()
        val similarityGraph = SimilarityGraph()

        for (mixDef in mixDefinitions.take(MIX_COUNT)) {
            val mixTracks = generateMixTracks(
                context,
                mixDef,
                genomes,
                userDNA,
                recentEvents,
                similarityGraph
            )
            if (mixTracks.size >= TRACKS_PER_MIX_MIN) {
                val coverUrl = mixTracks.firstOrNull()?.coverUrl ?: ""
                shelves.add(DailyMixShelf(
                    title = mixDef.title,
                    songs = mixTracks,
                    seedGenre = mixDef.seedGenre,
                    seedArtist = mixDef.seedArtist,
                    coverUrl = coverUrl,
                    generatedAtMs = nowMs
                ))
            }
        }

        // Persist to SharedPreferences
        persistShelves(context, shelves)

        cachedShelves = shelves
        shelves
    }

    /** Force regenerate (e.g., after settings change). */
    suspend fun forceRegenerate(
        context: Context,
        profiles: List<com.example.kilo.mood.TrackFeatureProfile>,
        user: CompanionProfile,
        events: List<ListeningEvent>,
        albums: Map<String, String> = emptyMap()
    ): List<DailyMixShelf> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_SHELVES_JSON)
            .remove(KEY_GENERATED_DATE)
            .apply()
        return generate(context, profiles, user, events, albums)
    }

    private fun getTodayKey(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, REFRESH_HOUR)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (Calendar.getInstance().timeInMillis < cal.timeInMillis) {
            cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return cal.timeInMillis / 86_400_000L // Days since epoch
    }

    private fun isCacheFresh(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDate = prefs.getLong(KEY_GENERATED_DATE, 0L)
        val savedVersion = prefs.getInt(KEY_GENERATION_VERSION, 0)
        return savedDate == getTodayKey() && savedVersion == CURRENT_VERSION
    }

    private data class MixDefinition(
        val title: String,
        val seedGenre: String,
        val seedArtist: String?,
        val seedTrackIds: List<String>,
        val targetGenres: Set<String>,
        val targetArtists: Set<String>
    )

    private fun groupEventsByGenre(
        events: List<ListeningEvent>,
        genomesByAlias: Map<String, TrackGenome>
    ): Map<String, List<ListeningEvent>> {
        val groups = mutableMapOf<String, MutableList<ListeningEvent>>()
        events.forEach { event ->
            val genome = genomesByAlias[event.trackId] ?: genomesByAlias.values.firstOrNull { it.trackId == event.trackId }
            val topGenre = genome?.genres?.maxByOrNull { it.value }?.key
                ?: event.genres.firstOrNull()
                ?: "Unknown"
            groups.getOrPut(topGenre) { mutableListOf() }.add(event)
        }
        return groups.mapValues { (_, v) -> v.toList() }
            .entries
            .sortedByDescending { it.value.size }
            .associate { it.key to it.value }
    }

    private fun groupEventsByArtist(events: List<ListeningEvent>): Map<String, List<ListeningEvent>> {
        return events.filter { it.artist.isNotBlank() }
            .groupBy { GenomeBuilder.identity(it.artist) }
            .mapValues { (_, v) -> v.toList() }
            .entries
            .sortedByDescending { it.value.size }
            .associate { it.key to it.value }
    }

    private fun buildMixDefinitions(
        genreGroups: Map<String, List<ListeningEvent>>,
        artistGroups: Map<String, List<ListeningEvent>>,
        genomes: List<TrackGenome>,
        userDNA: UserDNA
    ): List<MixDefinition> {
        val definitions = mutableListOf<MixDefinition>()
        val usedGenres = mutableSetOf<String>()
        val usedArtists = mutableSetOf<String>()

        // Primary genre-based mixes (top 3-4 genres)
        genreGroups.entries.take(4).forEach { (genre, events) ->
            if (usedGenres.contains(genre) || definitions.size >= MIX_COUNT) return@forEach
            val seedTrackIds = events.take(5).map { it.trackId }.distinct()
            val targetGenres = setOf(genre) + events.flatMap { it.genres }.take(3).toSet()
            val targetArtists = events.map { it.artist }.filter(String::isNotBlank).distinct().take(5).toSet()

            definitions.add(MixDefinition(
                title = "Daily Mix ${definitions.size + 1} - ${formatGenreTitle(genre)}",
                seedGenre = genre,
                seedArtist = events.firstOrNull()?.artist?.takeIf { it.isNotBlank() },
                seedTrackIds = seedTrackIds,
                targetGenres = targetGenres,
                targetArtists = targetArtists
            ))
            usedGenres.add(genre)
        }

        // Artist-focused mixes (top artists not covered by genre mixes)
        artistGroups.entries.take(6).forEach { (artistKey, events) ->
            if (definitions.size >= MIX_COUNT) return@forEach
            val artistName = events.first().artist
            if (usedArtists.contains(artistKey)) return@forEach

            // Check if this artist is already well-represented in genre mixes
            val artistGenres = events.flatMap { it.genres }.toSet()
            val genreOverlap = definitions.any { it.targetGenres.intersect(artistGenres).isNotEmpty() }
            if (genreOverlap && definitions.size >= 3) return@forEach

            val seedTrackIds = events.take(5).map { it.trackId }.distinct()
            val targetGenres = artistGenres.toList().take(3).toSet()
            val targetArtists = setOf(artistName)

            definitions.add(MixDefinition(
                title = "Daily Mix ${definitions.size + 1} - $artistName Essentials",
                seedGenre = artistGenres.firstOrNull() ?: "Mixed",
                seedArtist = artistName,
                seedTrackIds = seedTrackIds,
                targetGenres = targetGenres,
                targetArtists = targetArtists
            ))
            usedArtists.add(artistKey)
        }

        // Discovery mix - blend of top genres with exploration bias
        if (definitions.size < MIX_COUNT && genreGroups.isNotEmpty()) {
            val topGenres = genreGroups.keys.take(3).toSet()
            val allEvents = genreGroups.values.flatten().toList()
            val seedTrackIds = allEvents.take(5).map { it.trackId }.distinct()

            definitions.add(MixDefinition(
                title = "Daily Mix ${definitions.size + 1} - Discovery",
                seedGenre = "Discovery",
                seedArtist = null,
                seedTrackIds = seedTrackIds,
                targetGenres = topGenres,
                targetArtists = emptySet()
            ))
        }

        return definitions
    }

    private fun generateMixTracks(
        context: Context,
        mixDef: MixDefinition,
        genomes: List<TrackGenome>,
        userDNA: UserDNA,
        events: List<ListeningEvent>,
        similarityGraph: SimilarityGraph
    ): List<HybridTrack> {
        val candidates = genomes.filter { genome ->
            // Filter by genre affinity
            val genreMatch = mixDef.targetGenres.any { target ->
                genome.genres.keys.any { it.equals(target, ignoreCase = true) }
            }
            // Filter by artist affinity
            val artistMatch = mixDef.targetArtists.any { target ->
                genome.artistKey == GenomeBuilder.identity(target)
            }
            // Include if matches genre OR artist, or is a seed track
            genreMatch || artistMatch || genome.trackId in mixDef.seedTrackIds
        }.distinctBy { it.trackId }

        if (candidates.isEmpty()) return emptyList()

        // Index candidates in similarity graph
        similarityGraph.index(candidates.first(), candidates)

        // Rank using GenomeXRecommendationEngine with genre/mood bias toward mix theme
        val factorTargets = buildFactorTargetsForMix(mixDef)
        val popularityByTrack = buildPopularityMap(events)

        val ranked = GenomeXRecommendationEngine.rankForPersonalization(
            context = context,
            candidates = candidates,
            userDNA = userDNA,
            events = events,
            factorTargets = factorTargets,
            contextFactors = emptyMap(),
            popularityByTrack = popularityByTrack,
            limit = TRACKS_PER_MIX_MAX
        )

        // Convert to HybridTrack
        // Fetch metadata for candidate tracks from discovery_catalog
        val candidateTrackIds = ranked.map { it.genome.trackId }.toSet()
        val metadataMap = PlayedSongHistoryProvider.get().getTrackMetadataMap(candidateTrackIds)

        val genomeMap = candidates.associateBy { it.trackId }
        return ranked.mapNotNull { rankedTrack ->
            genomeMap[rankedTrack.genome.trackId]?.let { genome ->
                HybridTrack(
                    canonicalId = "yt:${genome.trackId}",
                    rawId = genome.trackId,
                    sourceId = "yt",
                    title = metadataMap[genome.trackId]?.title ?: "Unknown Title",
                    artist = metadataMap[genome.trackId]?.artist ?: "Unknown Artist",
                    album = metadataMap[genome.trackId]?.album ?: "Daily Mix",
                    coverUrl = metadataMap[genome.trackId]?.coverUrl ?: "",
                    durationMs = metadataMap[genome.trackId]?.durationMs ?: 210_000L
                )
            }
        }.take(TRACKS_PER_MIX_MAX)
    }

    private fun buildFactorTargetsForMix(mixDef: MixDefinition): Map<String, Float> {
        val targets = mutableMapOf<String, Float>()
        when (mixDef.seedGenre.lowercase(Locale.ROOT)) {
            "rock", "metal", "punk" -> {
                targets["energy"] = 75f
                targets["aggression"] = 65f
                targets["driving"] = 70f
            }
            "electronic", "dance", "edm", "house", "techno" -> {
                targets["energy"] = 70f
                targets["danceability"] = 80f
                targets["electronic"] = 85f
                targets["bassIntensity"] = 75f
            }
            "hip-hop", "rap", "trap" -> {
                targets["energy"] = 65f
                targets["danceability"] = 70f
                targets["urban"] = 85f
                targets["bassIntensity"] = 80f
            }
            "ambient", "lofi", "chill", "downtempo" -> {
                targets["energy"] = 30f
                targets["focus"] = 75f
                targets["atmosphere"] = 80f
                targets["instrumental"] = 70f
            }
            "acoustic", "folk", "singer-songwriter" -> {
                targets["energy"] = 40f
                targets["acoustic"] = 85f
                targets["warmth"] = 75f
                targets["vocalDensity"] = 70f
            }
            "pop", "indie pop", "synthpop" -> {
                targets["energy"] = 60f
                targets["danceability"] = 65f
                targets["uplift"] = 70f
            }
            "classical", "soundtrack", "cinematic" -> {
                targets["energy"] = 45f
                targets["cinematic"] = 85f
                targets["atmosphere"] = 80f
                targets["instrumental"] = 75f
            }
            "jazz", "blues", "soul", "r&b" -> {
                targets["energy"] = 50f
                targets["warmth"] = 70f
                targets["vocalDensity"] = 65f
            }
            else -> {
                // Balanced defaults for discovery mix
                targets["energy"] = 55f
                targets["danceability"] = 55f
                targets["uplift"] = 55f
            }
        }
        return targets
    }

    private fun buildPopularityMap(events: List<ListeningEvent>): Map<String, Float> {
        return events.filter { it.trackId.isNotBlank() }
            .groupBy { it.trackId }
            .mapValues { (_, evs) -> evs.size.toFloat().coerceIn(0f, 100f) }
    }

    private fun formatGenreTitle(genre: String): String {
        return genre.split(' ', '-', '_').map { it.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() } }.joinToString(" ")
    }

    private fun generateFallbackMixes(
        context: Context,
        profiles: List<com.example.kilo.mood.TrackFeatureProfile>
    ): List<DailyMixShelf> {
        // Create basic mixes from available profiles when no history exists
        val genomes = profiles.map { GenomeBuilder.from(it, "") }.distinctBy { it.trackId }
        if (genomes.isEmpty()) return emptyList()

        val defaultMixes = listOf(
            "Daily Mix 1 - Your Favorites" to listOf("energy", "uplift"),
            "Daily Mix 2 - Chill Vibes" to listOf("focus", "atmosphere"),
            "Daily Mix 3 - Energy Boost" to listOf("energy", "danceability"),
            "Daily Mix 4 - Late Night" to listOf("darkness", "night"),
            "Daily Mix 5 - Discovery" to listOf("discoveryScore"),
            "Daily Mix 6 - Throwback" to listOf("nostalgia")
        )

        val shelves = mutableListOf<DailyMixShelf>()
        val similarityGraph = SimilarityGraph()
        similarityGraph.index(genomes.first(), genomes)

        defaultMixes.forEachIndexed { idx, (title, factors) ->
            val factorTargets = factors.associateWith { 75f }
            val ranked = HomeFeedEngine.rank(
                candidates = genomes,
                user = UserDNA(),
                events = emptyList(),
                factorTargets = factorTargets,
                limit = TRACKS_PER_MIX_MAX
            )

            // Fetch metadata for fallback tracks
            val candidateTrackIds = ranked.map { it.genome.trackId }.toSet()
            val metadataMap = PlayedSongHistoryProvider.get().getTrackMetadataMap(candidateTrackIds)

            val tracks = ranked.mapNotNull { rankedTrack ->
                HybridTrack(
                    canonicalId = "yt:${rankedTrack.genome.trackId}",
                    rawId = rankedTrack.genome.trackId,
                    sourceId = "yt",
                    title = metadataMap[rankedTrack.genome.trackId]?.title ?: "Unknown Title",
                    artist = metadataMap[rankedTrack.genome.trackId]?.artist ?: "Unknown Artist",
                    album = metadataMap[rankedTrack.genome.trackId]?.album ?: "Daily Mix",
                    coverUrl = metadataMap[rankedTrack.genome.trackId]?.coverUrl ?: "",
                    durationMs = metadataMap[rankedTrack.genome.trackId]?.durationMs ?: 210_000L
                )
            }.take(TRACKS_PER_MIX_MAX)

            if (tracks.size >= TRACKS_PER_MIX_MIN) {
                shelves.add(DailyMixShelf(
                    title = title,
                    songs = tracks,
                    seedGenre = factors.firstOrNull() ?: "Mixed",
                    coverUrl = tracks.firstOrNull()?.coverUrl ?: "",
                    generatedAtMs = System.currentTimeMillis()
                ))
            }
        }

        persistShelves(context, shelves)
        cachedShelves = shelves
        return shelves
    }

    private fun persistShelves(context: Context, shelves: List<DailyMixShelf>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = org.json.JSONArray().apply {
            shelves.forEach { shelf ->
                put(org.json.JSONObject().apply {
                    put("title", shelf.title)
                    put("seedGenre", shelf.seedGenre)
                    put("seedArtist", shelf.seedArtist ?: "")
                    put("coverUrl", shelf.coverUrl)
                    put("generatedAtMs", shelf.generatedAtMs)
                    put("songs", org.json.JSONArray().apply {
                        shelf.songs.forEach { song ->
                            put(org.json.JSONObject().apply {
                                put("canonicalId", song.canonicalId)
                                put("rawId", song.rawId)
                                put("sourceId", song.sourceId)
                                put("title", song.title)
                                put("artist", song.artist)
                                put("album", song.album)
                                put("coverUrl", song.coverUrl)
                                put("durationMs", song.durationMs)
                                put("codecBadge", song.codecBadge)
                                put("isLossless", song.isLossless)
                                put("isExplicit", song.isExplicit)
                            })
                        }
                    })
                })
            }
        }
        prefs.edit()
            .putString(KEY_SHELVES_JSON, json.toString())
            .putLong(KEY_GENERATED_DATE, getTodayKey())
            .putInt(KEY_GENERATION_VERSION, CURRENT_VERSION)
            .apply()
    }

    private fun parseShelves(json: String): List<DailyMixShelf> {
        return try {
            val array = org.json.JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val songsArray = obj.optJSONArray("songs") ?: return@mapNotNull null
                val songs = (0 until songsArray.length()).mapNotNull { j ->
                    val songObj = songsArray.optJSONObject(j) ?: return@mapNotNull null
                    HybridTrack(
                        canonicalId = songObj.optString("canonicalId"),
                        rawId = songObj.optString("rawId"),
                        sourceId = songObj.optString("sourceId"),
                        title = songObj.optString("title"),
                        artist = songObj.optString("artist"),
                        album = songObj.optString("album"),
                        coverUrl = songObj.optString("coverUrl"),
                        durationMs = songObj.optLong("durationMs"),
                        codecBadge = songObj.optString("codecBadge"),
                        isLossless = songObj.optBoolean("isLossless"),
                        isExplicit = songObj.optBoolean("isExplicit")
                    )
                }.toList()
                if (songs.isEmpty()) return@mapNotNull null
                DailyMixShelf(
                    title = obj.optString("title"),
                    songs = songs,
                    seedGenre = obj.optString("seedGenre"),
                    seedArtist = obj.optString("seedArtist").takeIf(String::isNotBlank),
                    coverUrl = obj.optString("coverUrl"),
                    generatedAtMs = obj.optLong("generatedAtMs")
                )
            }.toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Expose as HomeShelf-compatible list for Home UI integration. */
    fun toHomeShelves(): List<DailyMixHomeShelf> {
        return cachedShelves.map { mix ->
            DailyMixHomeShelf(
                title = mix.title,
                songs = mix.songs.map { it.toDailyMixSongItem() },
                isList = false
            )
        }
    }
}

/**
 * Local HomeShelf data class for Daily Mixes Home UI integration.
 */
data class DailyMixHomeShelf(
    val title: String,
    val songs: List<DailyMixSongItem>,
    val isList: Boolean
)

/**
 * Local SongItem data class for Daily Mixes Home UI integration.
 */
data class DailyMixSongItem(
    val id: String,
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String,
    val durationMs: Long,
    val isExplicit: Boolean,
    val source: String,
    val uri: String
)

/**
 * Extension to convert HybridTrack to DailyMixSongItem for Home UI.
 */
internal fun HybridTrack.toDailyMixSongItem(): DailyMixSongItem {
    return DailyMixSongItem(
        id = canonicalId,
        videoId = rawId,
        title = title,
        artist = artist,
        album = album,
        coverUrl = coverUrl,
        durationMs = durationMs,
        isExplicit = isExplicit,
        source = sourceId,
        uri = canonicalId
    )
}