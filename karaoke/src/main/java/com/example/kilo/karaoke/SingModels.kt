package com.example.kilo.karaoke

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Data models for karaoke/sing mode including stem separation and storage.
 */
sealed class Separation {
    data class Result(
        val vocalFile: File,
        val accompanimentFile: File,
        val originalFile: File,
        val videoId: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val createdAt: Long = System.currentTimeMillis(),
        val separationQuality: Quality = Quality.STANDARD
    ) : Separation()

    data class Progress(
        val stage: Stage,
        val progress: Float, // 0.0 to 1.0
        val message: String = ""
    ) : Separation()

    sealed class Stage {
        object EXTRACTING : Stage()
        object COMPUTING_SPECTROGRAM : Stage()
        object RUNNING_INFERENCE : Stage()
        object RECONSTRUCTING : Stage()
        object SAVING : Stage()
        object COMPLETED : Stage()
        data class FAILED(val error: String) : Stage()
    }

    enum class Quality {
        FAST,      // Quick separation, lower quality
        STANDARD,  // Balanced quality/speed
        HIGH       // Best quality, slower
    }
}

/**
 * Stem storage using Room database for persistence.
 */
@Entity(tableName = "stems")
data class StemEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artist: String,
    val vocalPath: String,
    val accompanimentPath: String,
    val originalPath: String,
    val durationMs: Long,
    val separationQuality: String = "STANDARD",
    val createdAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis()
)

@Dao
interface StemDao {
    @Query("SELECT * FROM stems WHERE videoId = :videoId LIMIT 1")
    suspend fun get(videoId: String): StemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stem: StemEntity)

    @Query("SELECT * FROM stems ORDER BY lastAccessedAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<StemEntity>

    @Query("SELECT * FROM stems WHERE videoId IN (:videoIds)")
    suspend fun getByVideoIds(videoIds: List<String>): List<StemEntity>

    @Query("DELETE FROM stems WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    @Query("UPDATE stems SET lastAccessedAt = :now WHERE videoId = :videoId")
    suspend fun touch(videoId: String, now: Long)

    @Query("DELETE FROM stems WHERE lastAccessedAt < :cutoff")
    suspend fun pruneOld(cutoff: Long)
}

@Database(entities = [StemEntity::class], version = 1, exportSchema = false)
abstract class StemStore : RoomDatabase() {
    abstract fun stemDao(): StemDao

    companion object {
        @Volatile
        private var INSTANCE: StemStore? = null

        fun get(context: Context): StemStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StemStore::class.java,
                    "kilo_stems.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}

/**
 * Repository for managing separated stems.
 */
class StemRepository(private val dao: StemDao) {
    private val memoryCache = mutableMapOf<String, StemEntity>()

    /**
     * Get stems for a video ID, checking cache first.
     */
    suspend fun get(videoId: String): StemEntity? {
        val cached = memoryCache[videoId]
        if (cached != null) {
            // Update access time async
            dao.touch(videoId, System.currentTimeMillis())
            return cached
        }
        return withContext(Dispatchers.IO) {
            val entity = dao.get(videoId)
            entity?.also { memoryCache[videoId] = it }
        }
    }

    /**
     * Save stems after separation.
     */
    suspend fun save(result: Separation.Result): StemEntity {
        val entity = StemEntity(
            videoId = result.videoId,
            title = result.title,
            artist = result.artist,
            vocalPath = result.vocalFile.absolutePath,
            accompanimentPath = result.accompanimentFile.absolutePath,
            originalPath = result.originalFile.absolutePath,
            durationMs = result.durationMs,
            separationQuality = result.separationQuality.name
        )
        withContext(Dispatchers.IO) {
            dao.insert(entity)
        }
        memoryCache[result.videoId] = entity
        return entity
    }

    /**
     * Get recently separated stems.
     */
    suspend fun getRecent(limit: Int = 20): List<StemEntity> {
        return withContext(Dispatchers.IO) {
            dao.getRecent(limit)
        }
    }

    /**
     * Delete stems for a video ID.
     */
    suspend fun delete(videoId: String) {
        withContext(Dispatchers.IO) {
            dao.delete(videoId)
        }
        memoryCache.remove(videoId)
    }

    /**
     * Prune old stems not accessed in 30 days.
     */
    suspend fun pruneOld() {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        withContext(Dispatchers.IO) {
            dao.pruneOld(cutoff)
        }
    }

    /**
     * Get stems for multiple video IDs.
     */
    suspend fun getByVideoIds(videoIds: List<String>): List<StemEntity> {
        return withContext(Dispatchers.IO) {
            dao.getByVideoIds(videoIds)
        }
    }
}