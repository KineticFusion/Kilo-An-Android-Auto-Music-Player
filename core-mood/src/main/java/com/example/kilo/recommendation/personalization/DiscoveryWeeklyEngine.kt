package com.example.kilo.recommendation.personalization

import android.content.Context
import android.content.SharedPreferences
import com.example.kilo.companion.CompanionProfile
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.companion.PlayedSongHistoryProvider
import com.example.kilo.companion.SongItemClean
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

/**
 * Generates a weekly Discovery Weekly playlist refreshed every Monday at 4 AM.
 * Uses PlayedSongHistory + Favorites as seeds to find tracks NOT in history
 * but similar to taste profile. 30 fresh discoveries.
 */
object DiscoveryWeeklyEngine {
    private const val TAG = "DiscoveryWeeklyEngine"
    private const val PREFS_NAME = "vybe_discovery_weekly_v1"
    private const val KEY_PLAYLIST_JSON = "discovery_weekly_playlist"
    private const val KEY_GENERATED_WEEK = "discovery_weekly_week"
    private const val KEY_GENERATION_VERSION = "discovery_weekly_version"
    private const val CURRENT_VERSION = 2

    private const val TRACK_COUNT = 30
    private const val SEED_HISTORY_DAYS = 90
    private const val REFRESH_HOUR = 4 // 4 AM
    private const val MAX_CANDIDATES = 500

    @Volatile
    private var cachedPlaylist: DiscoveryWeeklyPlaylist? = null

    @Volatile
    private var initialized = false

    data class DiscoveryWeeklyPlaylist(
        val tracks: List<HybridTrack>,
        val seedTrackIds: List<String>,
        val seedArtistKeys: List<String>,
        val coverUrl: String = "",
        val generatedAtMs: Long = System.currentTimeMillis(),
        val weekKey: Long
    ) {
        val title: String = "Discovery Weekly"
        val trackCount: Int = tracks.size
    }

    /** Initialize and load cached playlist if fresh. */
    @Synchronized
    fun initialize(context: Context): DiscoveryWeeklyPlaylist? {
        if (initialized && cachedPlaylist != null && isCacheFresh(context)) {
            return cachedPlaylist
        }
        initialized = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PLAYLIST_JSON, null)
        val savedWeek = prefs.getLong(KEY_GENERATED_WEEK, 0L)
        val savedVersion = prefs.getInt(KEY_GENERATION_VERSION, 0)

        val currentWeek = getCurrentWeekKey()
        if (raw != null && savedWeek == currentWeek && savedVersion == CURRENT_VERSION) {
            cachedPlaylist = parsePlaylist(raw)
            return cachedPlaylist
        }

        cachedPlaylist = null
        return null
    }

    /** Get cached Discovery Weekly playlist. */
    fun get(): DiscoveryWeeklyPlaylist? = cachedPlaylist

    /** Check if playlist needs regeneration. */
    fun needsRefresh(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedWeek = prefs.getLong(KEY_GENERATED_WEEK, 0L)
        val savedVersion = prefs.getInt(KEY_GENERATION_VERSION, 0)
        val currentWeek = getCurrentWeekKey()
        return savedWeek != currentWeek || savedVersion != CURRENT_VERSION
    }

    /** Generate Discovery Weekly playlist asynchronously. */
    suspend fun generate(
        context: Context,
        profiles: List<TrackFeatureProfile>,
        user: CompanionProfile,
        events: List<ListeningEvent>,
        favoriteTrackIds: Set<String>,
        albums: Map<String, String> = emptyMap()
    ): DiscoveryWeeklyPlaylist = withContext(Dispatchers.IO) {
        if (profiles.isEmpty()) {
            return@withContext generateFallbackPlaylist(context, profiles)
        }

        val nowMs = System.currentTimeMillis()
        val currentWeek = getCurrentWeekKey()

        // Build genomes using GenomeXRecommendationEngine utilities
        val genomes = GenomeXRecommendationEngine.buildGenomes(context, profiles, albums, events)
        GenomeDatabase.put(context, genomes)

        val genomesByAlias = GenomeXRecommendationEngine.buildGenomesByAlias(profiles, genomes)
        val userDNA = GenomeXRecommendationEngine.buildUserDNA(user, events, genomesByAlias)

        // Get played track IDs (exclusion set)
        val playedTrackIds = getPlayedTrackIds(context, events, SEED_HISTORY_DAYS)

        // Build seed tracks from recent history + favorites using GenomeX utilities
        val seedTrackIds = GenomeXRecommendationEngine.getTopSeedTracks(
            events, genomesByAlias, maxSeeds = 10, historyDays = 30
        ).toMutableList().also { seeds ->
            // Add favorite tracks first (highest priority)
            favoriteTrackIds.forEach { trackId ->
                if (trackId !in seeds && (genomesByAlias.containsKey(trackId) || genomesByAlias.values.any { it.trackId == trackId })) {
                    seeds.add(0, trackId) // Prepend favorites
                }
            }
        }.take(10)

        val seedArtistKeys = GenomeXRecommendationEngine.getTopSeedArtists(
            events, maxArtists = 15, historyDays = 90
        ).toMutableList().also { artists ->
            // Boost favorite track artists
            favoriteTrackIds.forEach { trackId ->
                val genome = genomesByAlias[trackId] ?: genomesByAlias.values.firstOrNull { it.trackId == trackId }
                genome?.artistKey?.let { artistKey ->
                    if (artistKey !in artists) {
                        artists.add(0, artistKey) // Prepend favorite artists
                    }
                }
            }
        }.take(15)

        if (seedTrackIds.isEmpty() && seedArtistKeys.isEmpty()) {
            return@withContext generateFallbackPlaylist(context, profiles)
        }

        // Find candidate tracks: similar to seeds but NOT in history
        val candidates = findDiscoveryCandidates(
            genomes,
            seedTrackIds,
            seedArtistKeys,
            playedTrackIds,
            userDNA
        )

        if (candidates.isEmpty()) {
            return@withContext generateFallbackPlaylist(context, profiles)
        }

        // Rank candidates for discovery using GenomeXRecommendationEngine
        val ranked = GenomeXRecommendationEngine.rankForPersonalization(
            context = context,
            candidates = candidates,
            userDNA = userDNA,
            events = events,
            factorTargets = mapOf(
                "discoveryScore" to 85f,
                "familiarity" to 30f,
                "repeatPotential" to 60f,
                "sessionCompatibility" to 55f
            ),
            contextFactors = mapOf(
                "novelty" to 80f,
                "exploration" to 75f
            ),
            popularityByTrack = candidates.associate { genome ->
                genome.trackId to (100f - genome.mainstreamIndex).coerceIn(20f, 80f)
            }.toMap(),
            limit = candidates.size
        )

        // Take top tracks and convert to HybridTrack
        // Fetch metadata for candidate tracks from discovery_catalog
        val candidateTrackIds = ranked.take(TRACK_COUNT).map { it.genome.trackId }.toSet()
        val metadataMap = PlayedSongHistoryProvider.get().getTrackMetadataMap(candidateTrackIds)

        val topTracks = ranked.take(TRACK_COUNT).mapNotNull { rankedTrack ->
            genomeToHybridTrack(rankedTrack.genome, metadataMap)
        }

        val coverUrl = topTracks.firstOrNull()?.coverUrl ?: ""
        val playlist = DiscoveryWeeklyPlaylist(
            tracks = topTracks,
            seedTrackIds = seedTrackIds,
            seedArtistKeys = seedArtistKeys,
            coverUrl = coverUrl,
            generatedAtMs = nowMs,
            weekKey = currentWeek
        )

        persistPlaylist(context, playlist)
        cachedPlaylist = playlist
        playlist
    }

    /** Force regenerate (e.g., after settings change). */
    suspend fun forceRegenerate(
        context: Context,
        profiles: List<com.example.kilo.mood.TrackFeatureProfile>,
        user: CompanionProfile,
        events: List<ListeningEvent>,
        favoriteTrackIds: Set<String>,
        albums: Map<String, String> = emptyMap()
    ): DiscoveryWeeklyPlaylist {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_PLAYLIST_JSON)
            .remove(KEY_GENERATED_WEEK)
            .apply()
        return generate(context, profiles, user, events, favoriteTrackIds, albums)
    }

    private fun getCurrentWeekKey(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, REFRESH_HOUR)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        // Adjust to Monday
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val daysUntilMonday = when (dayOfWeek) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> -1
            Calendar.WEDNESDAY -> -2
            Calendar.THURSDAY -> -3
            Calendar.FRIDAY -> -4
            Calendar.SATURDAY -> -5
            Calendar.SUNDAY -> -6
            else -> 0
        }
        cal.add(Calendar.DAY_OF_MONTH, daysUntilMonday)
        if (Calendar.getInstance().timeInMillis < cal.timeInMillis) {
            cal.add(Calendar.WEEK_OF_YEAR, -1)
        }
        return cal.timeInMillis / 604_800_000L // Weeks since epoch
    }

    private fun isCacheFresh(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedWeek = prefs.getLong(KEY_GENERATED_WEEK, 0L)
        val savedVersion = prefs.getInt(KEY_GENERATION_VERSION, 0)
        return savedWeek == getCurrentWeekKey() && savedVersion == CURRENT_VERSION
    }

    private fun getPlayedTrackIds(
        context: Context,
        events: List<ListeningEvent>,
        historyDays: Int
    ): Set<String> {
        val cutoff = System.currentTimeMillis() - historyDays * 86_400_000L
        return events.filter { it.atMs >= cutoff && it.trackId.isNotBlank() }
            .map { it.trackId }
            .toSet()
    }

    private fun findDiscoveryCandidates(
        allGenomes: List<TrackGenome>,
        seedTrackIds: List<String>,
        seedArtistKeys: List<String>,
        playedTrackIds: Set<String>,
        userDNA: UserDNA
    ): List<TrackGenome> {
        val candidates = mutableListOf<TrackGenome>()
        val similarityGraph = SimilarityGraph()

        // Exclude played tracks and user-excluded tracks
        val excludedIds = playedTrackIds + userDNA.excludedTrackIds

        // 1. Similar to seed tracks (primary discovery vector)
        seedTrackIds.forEach { seedId ->
            val seedGenome = allGenomes.firstOrNull { it.trackId == seedId }
                ?: allGenomes.firstOrNull { it.trackId == seedId }
            if (seedGenome != null) {
                similarityGraph.index(seedGenome, allGenomes)
                val similar = similarityGraph.similar(seedGenome.trackId, 50)
                    .mapNotNull { id -> allGenomes.firstOrNull { it.trackId == id } }
                    .filter { it.trackId !in excludedIds }
                candidates.addAll(similar)
            }
        }

        // 2. Tracks by seed artists (artist radio style)
        val artistGenomes = allGenomes.filter { genome ->
            genome.artistKey in seedArtistKeys && genome.trackId !in excludedIds
        }
        candidates.addAll(artistGenomes)

        // 3. Genre-expansion: tracks matching user's top genres but not played
        val userTopGenres = userDNA.genreAffinity.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key }
            .toSet()

        if (userTopGenres.isNotEmpty()) {
            val genreCandidates = allGenomes.filter { genome ->
                genome.trackId !in excludedIds &&
                genome.genres.keys.any { userTopGenres.contains(it) } &&
                genome.trackId !in candidates.map { it.trackId }
            }
            candidates.addAll(genreCandidates.take(100))
        }

        // 4. Discovery-score based: high discoveryScore, low familiarity
        val discoveryCandidates = allGenomes.filter { genome ->
            genome.trackId !in excludedIds &&
            genome.trackId !in candidates.map { it.trackId } &&
            genome.discoveryScore > 60f &&
            genome.familiarity < 50f
        }.sortedByDescending { it.discoveryScore }
            .take(100)
        candidates.addAll(discoveryCandidates)

        // Deduplicate and limit
        return candidates.distinctBy { it.trackId }.take(MAX_CANDIDATES)
    }

    private fun genomeToHybridTrack(genome: TrackGenome, metadataMap: Map<String, SongItemClean>): HybridTrack {
        val metadata = metadataMap[genome.trackId]
        return HybridTrack(
            canonicalId = "yt:${genome.trackId}",
            rawId = genome.trackId,
            sourceId = "yt",
            title = metadata?.title ?: "Unknown Title",
            artist = metadata?.artist ?: "Unknown Artist",
            album = metadata?.album ?: "Discovery Weekly",
            coverUrl = metadata?.coverUrl ?: "",
            durationMs = metadata?.durationMs ?: 210_000L,
            codecBadge = "AAC • 256 kbps",
            isLossless = false,
            isExplicit = metadata?.isExplicit ?: false
        )
    }

    private fun generateFallbackPlaylist(
        context: Context,
        profiles: List<com.example.kilo.mood.TrackFeatureProfile>
    ): DiscoveryWeeklyPlaylist {
        val genomes = profiles.map { GenomeBuilder.from(it, "") }.distinctBy { it.trackId }
        if (genomes.isEmpty()) {
            return DiscoveryWeeklyPlaylist(
                tracks = emptyList(),
                seedTrackIds = emptyList(),
                seedArtistKeys = emptyList(),
                weekKey = getCurrentWeekKey()
            )
        }

        // Use high discoveryScore tracks as fallback
        val candidateTrackIds = genomes
            .filter { it.discoveryScore > 50f }
            .sortedByDescending { it.discoveryScore }
            .take(TRACK_COUNT)
            .map { it.trackId }
            .toSet()
        val metadataMap = PlayedSongHistoryProvider.get().getTrackMetadataMap(candidateTrackIds)

        val discoveryTracks = genomes
            .filter { it.discoveryScore > 50f }
            .sortedByDescending { it.discoveryScore }
            .take(TRACK_COUNT)
            .map { genomeToHybridTrack(it, metadataMap) }

        val playlist = DiscoveryWeeklyPlaylist(
            tracks = discoveryTracks,
            seedTrackIds = emptyList(),
            seedArtistKeys = emptyList(),
            coverUrl = discoveryTracks.firstOrNull()?.coverUrl ?: "",
            weekKey = getCurrentWeekKey()
        )

        persistPlaylist(context, playlist)
        cachedPlaylist = playlist
        return playlist
    }

    private fun persistPlaylist(context: Context, playlist: DiscoveryWeeklyPlaylist) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = org.json.JSONObject().apply {
            put("tracks", org.json.JSONArray().apply {
                playlist.tracks.forEach { song ->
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
            put("seedTrackIds", org.json.JSONArray(playlist.seedTrackIds))
            put("seedArtistKeys", org.json.JSONArray(playlist.seedArtistKeys))
            put("coverUrl", playlist.coverUrl)
            put("generatedAtMs", playlist.generatedAtMs)
            put("weekKey", playlist.weekKey)
        }
        prefs.edit()
            .putString(KEY_PLAYLIST_JSON, json.toString())
            .putLong(KEY_GENERATED_WEEK, playlist.weekKey)
            .putInt(KEY_GENERATION_VERSION, CURRENT_VERSION)
            .apply()
    }

    private fun parsePlaylist(json: String): DiscoveryWeeklyPlaylist? {
        return try {
            val obj = org.json.JSONObject(json)
            val tracksArray = obj.optJSONArray("tracks") ?: return null
            val tracks = (0 until tracksArray.length()).mapNotNull { i ->
                val songObj = tracksArray.optJSONObject(i) ?: return@mapNotNull null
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
            if (tracks.isEmpty()) return null
            DiscoveryWeeklyPlaylist(
                tracks = tracks,
                seedTrackIds = obj.optJSONArray("seedTrackIds")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }.toList()
                } ?: emptyList(),
                seedArtistKeys = obj.optJSONArray("seedArtistKeys")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }.toList()
                } ?: emptyList(),
                coverUrl = obj.optString("coverUrl"),
                generatedAtMs = obj.optLong("generatedAtMs"),
                weekKey = obj.optLong("weekKey")
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Expose as HomeShelf for Home UI integration. */
    fun toHomeShelf(): DiscoveryWeeklyHomeShelf? {
        return cachedPlaylist?.let { playlist ->
            DiscoveryWeeklyHomeShelf(
                title = "Discovery Weekly",
                songs = playlist.tracks.map { it.toDiscoveryWeeklySongItem() },
                isList = false
            )
        }
    }
}

/**
 * Local HomeShelf data class for Discovery Weekly Home UI integration.
 */
data class DiscoveryWeeklyHomeShelf(
    val title: String,
    val songs: List<DiscoveryWeeklySongItem>,
    val isList: Boolean
)

/**
 * Local SongItem data class for Discovery Weekly Home UI integration.
 */
data class DiscoveryWeeklySongItem(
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
 * Extension to convert HybridTrack to DiscoveryWeeklySongItem for Home UI.
 */
internal fun HybridTrack.toDiscoveryWeeklySongItem(): DiscoveryWeeklySongItem {
    return DiscoveryWeeklySongItem(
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