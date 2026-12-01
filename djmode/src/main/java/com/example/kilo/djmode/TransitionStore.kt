package com.example.kilo.djmode

import android.content.Context
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Delete
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import androidx.room.TypeConverters
import com.example.kilo.djmode.SongTraits
import com.example.kilo.djmode.SongWaves
import com.example.kilo.djmode.CuePoint
import com.example.kilo.djmode.BeatGrid
import kotlinx.serialization.json.Json as SerializationJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

/**
 * Stores user-defined transitions between tracks in playlists.
 * Used by the DJ crossfade engine for smooth transitions.
 */
@Serializable
@Entity(tableName = "transitions")
data class TransitionEntity(
    @PrimaryKey
    val id: String = "",
    val playlistId: String = "",
    val fromId: String = "",
    val toId: String = "",
    val outMs: Long = 0,      // When to start fading out the current track
    val inMs: Long = 0,       // When to start fading in the next track
    val lengthMs: Long = 0,   // Crossfade duration
    val style: String = "crossfade",    // TransitionStyle key
    val snap: Boolean = false,    // Snap to beat
    val createdAt: Long = System.currentTimeMillis(),
    val usedAt: Long = 0
)

@Dao
interface TransitionDao {
    @Query("SELECT * FROM transitions WHERE playlistId = :playlistId")
    fun forPlaylistFlow(playlistId: String): Flow<List<TransitionEntity>>

    @Query("SELECT * FROM transitions WHERE playlistId = :playlistId AND fromId = :fromId AND toId = :toId")
    suspend fun get(playlistId: String, fromId: String, toId: String): TransitionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: TransitionEntity)

    @Delete
    suspend fun delete(entity: TransitionEntity)

    @Query("DELETE FROM transitions WHERE playlistId IN (:playlistIds)")
    suspend fun deletePlaylist(playlistIds: List<String>)

    @Query("SELECT * FROM transitions")
    suspend fun all(): List<TransitionEntity>

    @Query("DELETE FROM transitions WHERE usedAt < :before AND (usedAt = 0 OR usedAt < createdAt + 86400000)")
    suspend fun pruneBefore(before: Long): Int

    @Query("UPDATE transitions SET usedAt = :now WHERE playlistId = :playlistId AND fromId = :fromId AND toId = :toId")
    suspend fun used(playlistId: String, fromId: String, toId: String, now: Long)

    @Query("DELETE FROM transitions")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceAll(entities: List<TransitionEntity>)
}

@Dao
interface SongTraitsDao {
    @Query("SELECT * FROM song_traits WHERE trackId = :trackId")
    suspend fun get(trackId: String): SongTraits?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(traits: SongTraits)

    @Query("DELETE FROM song_traits")
    suspend fun deleteAll()
}

@Dao
interface SongWavesDao {
    @Query("SELECT * FROM song_waves WHERE trackId = :trackId")
    suspend fun get(trackId: String): SongWaves?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(waves: SongWaves)

    @Query("DELETE FROM song_waves")
    suspend fun deleteAll()
}

class DjModeConverters {
    private val json = SerializationJson { ignoreUnknownKeys = true }

    @androidx.room.TypeConverter
    fun fromCuePointList(value: List<CuePoint>?): String {
        val list = value ?: emptyList()
        if (list.isEmpty()) return "[]"
        return "[" + list.map { json.encodeToString(CuePoint.serializer(), it) }.joinToString(",") + "]"
    }

    @androidx.room.TypeConverter
    fun toCuePointList(value: String?): List<CuePoint> {
        if (value.isNullOrEmpty() || value == "[]") return emptyList()
        // Parse JSON array and decode each element
        val jsonArray = json.parseToJsonElement(value) as JsonArray
        return jsonArray.map { json.decodeFromString(CuePoint.serializer(), it.toString()) }
    }

    @androidx.room.TypeConverter
    fun fromBeatGrid(value: BeatGrid?): String? = value?.let { json.encodeToString(BeatGrid.serializer(), it) }

    @androidx.room.TypeConverter
    fun toBeatGrid(value: String?): BeatGrid? = value?.let { json.decodeFromString(BeatGrid.serializer(), it) }

    @androidx.room.TypeConverter
    fun fromFloatList(value: List<Float>?): String {
        val list = value ?: emptyList()
        if (list.isEmpty()) return "[]"
        return "[${list.joinToString(",") { it.toString() }}]"
    }

    @androidx.room.TypeConverter
    fun toFloatList(value: String?): List<Float> {
        if (value.isNullOrEmpty() || value == "[]") return emptyList()
        val trimmed = value.trim().removePrefix("[").removeSuffix("]")
        if (trimmed.isEmpty()) return emptyList()
        return trimmed.split(",").map { it.trim().toFloat() }
    }
}

@Database(entities = [TransitionEntity::class, SongTraits::class, SongWaves::class], version = 2, exportSchema = false)
@TypeConverters(DjModeConverters::class)
abstract class TransitionDatabase : RoomDatabase() {
    abstract fun transitionDao(): TransitionDao
    abstract fun songTraitsDao(): SongTraitsDao
    abstract fun songWavesDao(): SongWavesDao

    companion object {
        @Volatile private var INSTANCE: TransitionDatabase? = null

        fun getInstance(context: Context): TransitionDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                TransitionDatabase::class.java,
                "transitions.db"
            ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
        }
    }
}

/**
 * High-level API for managing transitions.
 * Caches playlist transitions in memory for fast access during playback.
 */
class TransitionStore(
    private val dao: TransitionDao,
    private val songTraitsDao: SongTraitsDao,
    private val songWavesDao: SongWavesDao,
    private val scope: CoroutineScope,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    private class Loaded(val playlistId: String, val rows: Map<Pair<String, String>, TransitionEntity>)

    @Volatile private var loaded: Loaded? = null
    @Volatile private var following: String? = null
    private var job: Job? = null

    companion object {
        const val UNUSED_FOR_MS = 365L * 24 * 60 * 60 * 1000 // 1 year
        const val PENDING = "transitions.json"

        @Volatile private var instance: TransitionStore? = null

        fun getInstance(context: Context): TransitionStore {
            return instance ?: synchronized(this) {
                instance ?: TransitionStore(
                    dao = TransitionDatabase.getInstance(context).transitionDao(),
                    songTraitsDao = TransitionDatabase.getInstance(context).songTraitsDao(),
                    songWavesDao = TransitionDatabase.getInstance(context).songWavesDao(),
                    scope = CoroutineScope(Dispatchers.Default)
                ).also { instance = it }
            }
        }

        fun TransitionEntity.toTransition() = Transition(outMs, inMs, lengthMs, TransitionStyle.of(style), snap)
    }

    /**
     * Get transition for [from] -> [to] in [playlistId] from memory.
     * Returns null if no transition exists or playlist not loaded yet.
     */
    fun cached(playlistId: String, from: String, to: String): Transition? {
        val l = loaded
        if (l == null || l.playlistId != playlistId) { follow(playlistId); return null }
        return l.rows[from to to]?.toTransition()
    }

    /** Start following a playlist's transitions (loads into memory). */
    @Synchronized
    fun follow(playlistId: String) {
        if (following == playlistId) return
        following = playlistId
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            dao.forPlaylistFlow(playlistId).collect { rows ->
                loaded = Loaded(playlistId, rows.associateBy { it.fromId to it.toId })
            }
        }
    }

    /** Flow of all transition pairs for a playlist. */
    fun pairs(playlistId: String): Flow<Set<Pair<String, String>>> =
        dao.forPlaylistFlow(playlistId).map { rows -> rows.mapTo(java.util.HashSet()) { it.fromId to it.toId } }

    suspend fun get(playlistId: String, from: String, to: String): Transition? = dao.get(playlistId, from, to)?.toTransition()

    private val writes = Mutex()

    suspend fun save(playlistId: String, from: String, to: String, t: Transition) = writes.withLock {
        val old = dao.get(playlistId, from, to)
        dao.put(TransitionEntity(
            id = "${playlistId}_${from}_${to}",
            playlistId = playlistId,
            fromId = from,
            toId = to,
            outMs = t.outMs,
            inMs = t.inMs,
            lengthMs = t.lengthMs,
            style = t.style.key,
            snap = t.snap,
            createdAt = now(),
            usedAt = old?.usedAt ?: 0
        ))
    }

    suspend fun reset(playlistId: String, from: String, to: String) = writes.withLock {
        val entity = dao.get(playlistId, from, to)
        if (entity != null) dao.delete(entity)
    }

    suspend fun forgetPlaylist(vararg ids: String) {
        val all = ids.flatMap { listOf(it, it.removePrefix("VL")) }.distinct()
        if (all.isNotEmpty()) writes.withLock { dao.deletePlaylist(all) }
    }

    suspend fun export(): TransitionsFile = TransitionsFile(dao.all())

    suspend fun readPending(file: File) {
        if (!file.isFile) return
        try {
            val json = Json { ignoreUnknownKeys = true }
            writes.withLock { dao.replaceAll(json.decodeFromString<TransitionsFile>(file.readText()).rows) }
        } catch (e: Exception) {
            android.util.Log.w("KiloTransitions", "Failed to read pending transitions", e)
        }
        file.delete()
    }

    fun used(playlistId: String, from: String, to: String) {
        scope.launch(Dispatchers.IO) { dao.used(playlistId, from, to, now()) }
    }

    suspend fun prune(): Int = dao.pruneBefore(now() - UNUSED_FOR_MS)

    // SongTraits and SongWaves access
    suspend fun getSongTraits(trackId: String): SongTraits? = songTraitsDao.get(trackId)

    suspend fun putSongTraits(traits: SongTraits) = songTraitsDao.put(traits)

    suspend fun getSongWaves(trackId: String): SongWaves? = songWavesDao.get(trackId)

    suspend fun putSongWaves(waves: SongWaves) = songWavesDao.put(waves)

    // Blocking versions for non-suspend contexts
    fun getSongTraitsBlocking(trackId: String): SongTraits? =
        kotlinx.coroutines.runBlocking { songTraitsDao.get(trackId) }

    fun getSongWavesBlocking(trackId: String): SongWaves? =
        kotlinx.coroutines.runBlocking { songWavesDao.get(trackId) }
}

@Serializable
data class TransitionsFile(val rows: List<TransitionEntity> = emptyList())

data class Transition(
    val outMs: Long = 0,
    val inMs: Long = 0,
    val lengthMs: Long = 0,
    val style: TransitionStyle = TransitionStyle.CROSSFADE,
    val snap: Boolean = false
)
