package com.example.kilo

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.kilo.companion.SongItemClean
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.SmartMoodEngine
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.concurrent.atomic.AtomicLong

/**
 * Local played song history implementation using SQLite.
 * This is the app-module internal implementation, separate from the core-companion interface.
 */
internal object LocalPlayedSongHistory {
    @Volatile private var database: PlayedSongHistoryDb? = null
    @Volatile private var cache: MutableSet<String>? = null

    fun init(context: Context) {
        if (database == null) synchronized(this) {
            if (database == null) database = PlayedSongHistoryDb(context.applicationContext)
        }
    }

    @Synchronized
    fun ids(): Set<String> {
        cache?.let { return it.toSet() }
        val loaded = LinkedHashSet<String>()
        database?.readableDatabase?.rawQuery("SELECT song_id FROM played_songs", null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow("song_id")
            while (cursor.moveToNext()) loaded.add(cursor.getString(idColumn))
        }
        cache = loaded
        return loaded.toSet()
    }

    /** Short cooldown for recommendation freshness; full history remains available to profile learning. */
    @Synchronized
    fun recentIds(days: Int = 7, now: Long = System.currentTimeMillis()): Set<String> {
        val recent = LinkedHashSet<String>()
        val cutoff = now - days.coerceIn(1, 90) * 86_400_000L
        runCatching {
            database?.readableDatabase?.rawQuery(
                "SELECT song_id FROM played_songs WHERE played_at >= ?", arrayOf(cutoff.toString())
            )?.use { cursor -> while (cursor.moveToNext()) recent.add(cursor.getString(0)) }
        }
        return recent
    }

    @Synchronized
    fun record(songId: String) {
        if (songId.isBlank()) return
        val all = cache ?: ids().toMutableSet()
        all.add(songId)
        val values = ContentValues().apply {
            put("song_id", songId)
            put("played_at", System.currentTimeMillis())
        }
        database?.writableDatabase?.insertWithOnConflict("played_songs", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        cache = all
    }

    fun record(song: SongItemClean) {
        record(song.id)
        song.videoId.takeIf(String::isNotBlank)?.let(::record)
    }

    /** Persists an impression when an item is placed in a rendered recommendation surface. */
    @Synchronized
    fun markShown(songs: List<SongItemClean>, surface: String, nowMs: Long = System.currentTimeMillis()) {
        val db = database?.writableDatabase ?: return
        val cleanSurface = surface.trim().take(48).ifBlank { "home" }
        db.beginTransaction()
        try {
            songs.asSequence()
                .flatMap { sequenceOf(it.id, it.videoId) }
                .filter(String::isNotBlank)
                .distinct()
                .forEach { id ->
                    val existing = db.compileStatement(
                        "SELECT COUNT(*) FROM feed_exposures WHERE song_id = ? AND surface = ?"
                    ).apply { bindString(1, id); bindString(2, cleanSurface) }.simpleQueryForLong() > 0L
                    if (existing) {
                        db.execSQL(
                            "UPDATE feed_exposures SET shown_at = ?, impressions = impressions + 1 WHERE song_id = ? AND surface = ?",
                            arrayOf(nowMs, id, cleanSurface)
                        )
                    } else {
                        val values = ContentValues().apply {
                            put("song_id", id); put("surface", cleanSurface); put("shown_at", nowMs); put("impressions", 1)
                        }
                        db.insert("feed_exposures", null, values)
                    }
                }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun recentExposureIds(surface: String, days: Int = 14, nowMs: Long = System.currentTimeMillis()): Set<String> {
        val ids = LinkedHashSet<String>()
        val cutoff = nowMs - days.coerceIn(1, 90) * 86_400_000L
        database?.readableDatabase?.rawQuery(
            "SELECT song_id FROM feed_exposures WHERE surface = ? AND shown_at >= ?",
            arrayOf(surface.trim().take(48), cutoff.toString())
        )?.use { cursor -> while (cursor.moveToNext()) ids.add(cursor.getString(0)) }
        return ids
    }

    @Synchronized
    fun exposureTimes(ids: Collection<String>, surface: String): Map<String, Long> {
        if (ids.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, Long>()
        val chunks = ids.filter(String::isNotBlank).distinct().chunked(300)
        chunks.forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            runCatching {
                database?.readableDatabase?.rawQuery(
                    "SELECT song_id, shown_at FROM feed_exposures WHERE surface = ? AND song_id IN ($placeholders)",
                    arrayOf(surface.trim().take(48)) + chunk.toTypedArray()
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        result[cursor.getString(0)] = cursor.getLong(1)
                    }
                }
            }
        }
        return result
    }

    /** Songs already found in the user's catalog and not meaningfully played yet. */
    @Synchronized
    fun discoveredButUnplayed(): List<SongItemClean> {
        val songs = mutableListOf<SongItemClean>()
        database?.readableDatabase?.rawQuery(
            "SELECT d.song_id, d.video_id, d.title, d.artist, d.album, d.cover_url, d.duration_ms, d.is_explicit " +
                "FROM discovery_catalog d LEFT JOIN played_songs p ON p.song_id = d.song_id " +
                "WHERE p.song_id IS NULL ORDER BY d.last_seen_at DESC LIMIT 1000",
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                songs += SongItemClean(
                    id = cursor.getString(0), videoId = cursor.getString(1), title = cursor.getString(2),
                    artist = cursor.getString(3), album = cursor.getString(4), coverUrl = cursor.getString(5),
                    durationMs = cursor.getLong(6), isExplicit = cursor.getInt(7) != 0
                )
            }
        }
        return songs
    }

    @Synchronized
    fun markDiscovered(songs: List<SongItemClean>, source: String) {
        val db = database?.writableDatabase ?: return
        val now = System.currentTimeMillis()
        songs.filter { it.videoId.isNotBlank() }.distinctBy { it.id }.forEach { song ->
            val values = ContentValues().apply {
                put("song_id", song.id)
                put("video_id", song.videoId)
                put("title", song.title)
                put("artist", song.artist)
                put("album", song.album)
                put("cover_url", song.coverUrl)
                put("duration_ms", song.durationMs)
                put("is_explicit", if (song.isExplicit) 1 else 0)
                put("first_seen_at", now)
                put("last_seen_at", now)
                put("source", source)
            }
            db.insertWithOnConflict("discovery_catalog", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            val updated = ContentValues().apply {
                put("video_id", song.videoId)
                put("title", song.title)
                put("artist", song.artist)
                put("album", song.album)
                put("cover_url", song.coverUrl)
                put("duration_ms", song.durationMs)
                put("is_explicit", if (song.isExplicit) 1 else 0)
                put("last_seen_at", now)
                put("source", source)
            }
            db.update("discovery_catalog", updated, "song_id = ?", arrayOf(song.id))
        }
    }

    /** Dynamic recommendation engine - YouTube Shorts style algorithm */
    @Synchronized
    fun getPersonalizedRecommendations(
        limit: Int = 20,
        excludeIds: Set<String> = emptySet(),
        moodProfile: Map<String, Float> = emptyMap(),
        genrePreferences: Set<String> = emptySet(),
        artistPreferences: Set<String> = emptySet(),
        discoveryMode: String = "balanced" // "conservative", "balanced", "explorer"
    ): List<SongItemClean> {
        val db = database?.readableDatabase ?: return emptyList()

        // Build exclusion set - already played + recently exposed + user blocked
        val playedIds = ids()
        val recentExposureIds = recentExposureIds("home", 14)
        val allExclusions = playedIds + recentExposureIds + excludeIds

        // Mood-based query modifiers
        val moodGenres = moodProfile.keys.flatMap { SmartMoodEngine.profile(it)?.genres ?: emptyList() }.toSet()
        val allGenres = (genrePreferences + moodGenres).take(10)

        // Discovery mode weights
        val weights = when (discoveryMode) {
            "conservative" -> floatArrayOf(0.1f, 0.6f, 0.2f, 0.05f, 0.05f)
            "explorer" -> floatArrayOf(0.4f, 0.1f, 0.1f, 0.2f, 0.2f)
            else -> floatArrayOf(0.2f, 0.3f, 0.15f, 0.175f, 0.175f) // balanced
        }
        val exploreWeight = weights[0]
        val recencyWeight = weights[1]
        val popularityWeight = weights[2]
        val artistWeight = weights[3]
        val genreWeight = weights[4]

        // Fetch candidates from discovery_catalog
        val candidates = mutableListOf<SongItemClean>()
        val exclusionList = allExclusions.filter(String::isNotBlank).distinct()
        val exclusionClause = if (exclusionList.isEmpty()) "" else "AND d.song_id NOT IN (${exclusionList.joinToString(",") { "?" }})"
        val params = if (exclusionList.isEmpty()) emptyArray<String>() else exclusionList.toTypedArray()

        runCatching {
            db.rawQuery(
                "SELECT d.song_id, d.video_id, d.title, d.artist, d.album, d.cover_url, d.duration_ms, d.is_explicit, d.source " +
                    "FROM discovery_catalog d " +
                    "WHERE d.video_id != '' $exclusionClause " +
                    "ORDER BY d.last_seen_at DESC LIMIT ?",
                params + arrayOf(limit.toString())
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow("song_id")
                val videoIdCol = cursor.getColumnIndexOrThrow("video_id")
                val titleCol = cursor.getColumnIndexOrThrow("title")
                val artistCol = cursor.getColumnIndexOrThrow("artist")
                val albumCol = cursor.getColumnIndexOrThrow("album")
                val coverCol = cursor.getColumnIndexOrThrow("cover_url")
                val durCol = cursor.getColumnIndexOrThrow("duration_ms")
                val explicitCol = cursor.getColumnIndexOrThrow("is_explicit")
                val sourceCol = cursor.getColumnIndexOrThrow("source")
                while (cursor.moveToNext()) {
                    candidates += SongItemClean(
                        id = cursor.getString(idCol),
                        videoId = cursor.getString(videoIdCol),
                        title = cursor.getString(titleCol),
                        artist = cursor.getString(artistCol),
                        album = cursor.getString(albumCol),
                        coverUrl = cursor.getString(coverCol),
                        durationMs = cursor.getLong(durCol),
                        isExplicit = cursor.getInt(explicitCol) != 0,
                        source = cursor.getString(sourceCol)
                    )
                }
            }
        }

        // Score and rank candidates
        val scored = candidates.map { song ->
            val artistScore = if (artistPreferences.contains(song.artist)) 1f else 0f
            val genreScore = if (allGenres.contains(song.genre?.lowercase() ?: "")) 1f else 0f
            val popularityScore = (song.playCount ?: 0).coerceIn(0, 1000) / 1000f
            val recencyScore = 1f - ((System.currentTimeMillis() - (song.lastPlayedAt ?: 0L)).coerceIn(0L, 365 * 86_400_000L) / (365 * 86_400_000L).toFloat())
            val exploreScore = if (song.isNewDiscovered == true) 1f else 0f
            val total = exploreWeight * exploreScore +
                recencyWeight * recencyScore +
                popularityWeight * popularityScore +
                artistWeight * artistScore +
                genreWeight * genreScore
            Pair(song, total)
        }.sortedByDescending { it.second }

        return scored.take(limit).map { it.first }
    }

    fun recordSignal(song: SongItemClean, action: String, value: Float = 0f) {
        val values = ContentValues().apply {
            put("song_id", song.id)
            put("artist", song.artist)
            put("title", song.title)
            put("action", action)
            put("value", value)
            put("event_at", System.currentTimeMillis())
        }
        database?.writableDatabase?.insert("discovery_interactions", null, values)
    }

    @Synchronized
    fun listeningEvents(limit: Int = 500): List<ListeningEvent> = runCatching {
        val events = mutableListOf<ListeningEvent>()
        database?.readableDatabase?.rawQuery(
            "SELECT song_id, title, artist, `action`, value, event_at FROM discovery_interactions ORDER BY event_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 1000).toString())
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow("song_id")
            val titleColumn = cursor.getColumnIndexOrThrow("title")
            val artistColumn = cursor.getColumnIndexOrThrow("artist")
            val actionColumn = cursor.getColumnIndexOrThrow("action")
            val valueColumn = cursor.getColumnIndexOrThrow("value")
            val timeColumn = cursor.getColumnIndexOrThrow("event_at")
            while (cursor.moveToNext()) {
                val trackId = cursor.getString(idColumn).orEmpty()
                if (trackId.isBlank() || trackId.startsWith("search:")) continue
                val action = cursor.getString(actionColumn).orEmpty()
                events += ListeningEvent(
                    trackId = trackId,
                    title = cursor.getString(titleColumn).orEmpty(),
                    artist = cursor.getString(artistColumn).orEmpty(),
                    atMs = cursor.getLong(timeColumn),
                    listenedMs = cursor.getFloat(valueColumn).toLong().coerceAtLeast(0L),
                    action = action
                )
            }
        }
        events.asReversed()
    }.getOrDefault(emptyList())

    fun recordSearch(query: String) {
        val clean = query.trim().take(180)
        if (clean.isBlank()) return
        recordSignal(SongItemClean(id = "search:${System.currentTimeMillis()}", title = clean, artist = "", album = "", coverUrl = ""), "search")
    }

    private fun profile(): DiscoveryProfile {
        val weights = LinkedHashMap<String, Float>()
        database?.readableDatabase?.rawQuery(
            "SELECT artist, SUM(CASE `action` WHEN 'like' THEN 5.0 WHEN 'unlike' THEN -5.0 WHEN 'complete' THEN 3.0 WHEN 'replay' THEN 2.5 WHEN 'listen' THEN MIN(value / 30000.0, 2.0) WHEN 'skip' THEN -4.0 ELSE 0.0 END) AS score FROM discovery_interactions WHERE artist != '' GROUP BY artist ORDER BY score DESC LIMIT 40",
            null
        )?.use { cursor ->
            val artistCol = cursor.getColumnIndexOrThrow("artist")
            val scoreCol = cursor.getColumnIndexOrThrow("score")
            while (cursor.moveToNext()) {
                weights[cursor.getString(artistCol)] = cursor.getFloat(scoreCol)
            }
        }
        val recentSearches = mutableListOf<String>()
        database?.readableDatabase?.rawQuery(
            "SELECT query FROM search_history ORDER BY searched_at DESC LIMIT 20", null
        )?.use { cursor ->
            while (cursor.moveToNext()) recentSearches.add(cursor.getString(0))
        }
        return DiscoveryProfile(weights, recentSearches)
    }

    fun recommendationArtists(): List<String> = profile().artistWeights.keys.take(20).toList()

    /** Get track metadata from discovery_catalog by track ID. */
    @Synchronized
    fun getTrackMetadata(trackId: String): SongItemClean? {
        return runCatching {
            database?.readableDatabase?.rawQuery(
                "SELECT song_id, video_id, title, artist, album, cover_url, duration_ms, is_explicit FROM discovery_catalog WHERE song_id = ?",
                arrayOf(trackId)
            )?.use { cursor ->
                if (cursor.moveToNext()) {
                    SongItemClean(
                        id = cursor.getString(0),
                        videoId = cursor.getString(1),
                        title = cursor.getString(2),
                        artist = cursor.getString(3),
                        album = cursor.getString(4),
                        coverUrl = cursor.getString(5),
                        durationMs = cursor.getLong(6),
                        isExplicit = cursor.getInt(7) != 0
                    )
                } else {
                    null
                }
            }
        }.getOrDefault(null)
    }

    /** Get track metadata for multiple track IDs from discovery_catalog. */
    @Synchronized
    fun getTrackMetadataMap(trackIds: Collection<String>): Map<String, SongItemClean> {
        if (trackIds.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, SongItemClean>()
        val chunks = trackIds.filter(String::isNotBlank).distinct().chunked(300)
        chunks.forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            runCatching {
                database?.readableDatabase?.rawQuery(
                    "SELECT song_id, video_id, title, artist, album, cover_url, duration_ms, is_explicit FROM discovery_catalog WHERE song_id IN ($placeholders)",
                    chunk.toTypedArray()
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val song = SongItemClean(
                            id = cursor.getString(0),
                            videoId = cursor.getString(1),
                            title = cursor.getString(2),
                            artist = cursor.getString(3),
                            album = cursor.getString(4),
                            coverUrl = cursor.getString(5),
                            durationMs = cursor.getLong(6),
                            isExplicit = cursor.getInt(7) != 0
                        )
                        result[song.id] = song
                    }
                }
            }
        }
        return result
    }

    @Synchronized
    fun discoveredIds(): Set<String> {
        val ids = LinkedHashSet<String>()
        database?.readableDatabase?.rawQuery("SELECT song_id FROM discovery_catalog", null)?.use { cursor ->
            while (cursor.moveToNext()) ids.add(cursor.getString(0))
        }
        return ids
    }

    @Synchronized
    fun isHomeCatalogComplete(): Boolean {
        val prefs = database?.readableDatabase?.rawQuery("SELECT is_complete FROM catalog_state WHERE id = 'home'", null)?.use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 1
        }
        return prefs == true
    }

    @Synchronized
    fun markHomeCatalogComplete() {
        val db = database?.writableDatabase ?: return
        db.execSQL("INSERT OR REPLACE INTO catalog_state (id, is_complete) VALUES ('home', 1)")
    }

    @Synchronized
    fun resetRecommendationSignals() {
        val db = database?.writableDatabase ?: return
        db.delete("discovery_interactions", null, null)
        db.delete("feed_exposures", null, null)
        db.execSQL("UPDATE catalog_state SET is_complete = 0 WHERE id = 'home'")
        cache = null
    }

    private class PlayedSongHistoryDb(context: Context) : SQLiteOpenHelper(context, "kilo_played_history.db", null, 6) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE played_songs (
                    song_id TEXT PRIMARY KEY,
                    played_at INTEGER NOT NULL
                )
            """.trimIndent())
            db.execSQL("""
                CREATE TABLE discovery_catalog (
                    song_id TEXT PRIMARY KEY,
                    video_id TEXT NOT NULL DEFAULT '',
                    title TEXT NOT NULL,
                    artist TEXT NOT NULL,
                    album TEXT NOT NULL DEFAULT '',
                    cover_url TEXT NOT NULL DEFAULT '',
                    duration_ms INTEGER NOT NULL DEFAULT 0,
                    is_explicit INTEGER NOT NULL DEFAULT 0,
                    first_seen_at INTEGER NOT NULL,
                    last_seen_at INTEGER NOT NULL,
                    source TEXT NOT NULL DEFAULT ''
                )
            """.trimIndent())
            db.execSQL("""
                CREATE TABLE feed_exposures (
                    song_id TEXT NOT NULL,
                    surface TEXT NOT NULL,
                    shown_at INTEGER NOT NULL,
                    impressions INTEGER NOT NULL DEFAULT 1,
                    PRIMARY KEY (song_id, surface)
                )
            """.trimIndent())
            db.execSQL("""
                CREATE TABLE discovery_interactions (
                    song_id TEXT NOT NULL,
                    title TEXT NOT NULL,
                    artist TEXT NOT NULL,
                    action TEXT NOT NULL,
                    value REAL NOT NULL,
                    event_at INTEGER NOT NULL
                )
            """.trimIndent())
            db.execSQL("""
                CREATE TABLE catalog_state (
                    id TEXT PRIMARY KEY,
                    is_complete INTEGER NOT NULL DEFAULT 0
                )
            """.trimIndent())
            db.execSQL("""
                CREATE TABLE search_history (
                    query TEXT NOT NULL,
                    searched_at INTEGER NOT NULL
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX IF NOT EXISTS played_songs_time_idx ON played_songs(played_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS discovery_catalog_source_idx ON discovery_catalog(source)")
            db.execSQL("CREATE INDEX IF NOT EXISTS feed_exposures_surface_idx ON feed_exposures(surface)")
            db.execSQL("CREATE INDEX IF NOT EXISTS discovery_interactions_time_idx ON discovery_interactions(event_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS search_history_time_idx ON search_history(searched_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS feed_exposures_time_idx ON feed_exposures(surface, shown_at)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 6) {
                db.execSQL("ALTER TABLE discovery_catalog ADD COLUMN source TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}