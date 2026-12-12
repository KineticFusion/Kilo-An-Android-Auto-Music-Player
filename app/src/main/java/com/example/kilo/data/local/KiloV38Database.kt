package com.example.kilo.data.local

import android.content.Context
import android.util.Base64
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Entity(tableName = "track_play_stats")
data class TrackPlayStatEntity(
    @PrimaryKey val trackKey: String,
    val title: String,
    val artist: String,
    val genre: String = "",
    val playCount: Int = 0,
    val earlySkipCount: Int = 0,
    val lastPlayedMs: Long = 0L,
    val affinityScore: Float = 0.5f
)

@Entity(tableName = "skip_zones", primaryKeys = ["trackKey", "startMs"])
data class SkipZoneEntity(
    val trackKey: String,
    val startMs: Long,
    val endMs: Long,
    val label: String = "Skipped Section"
)

@Entity(tableName = "scrobble_queue")
data class ScrobbleQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val album: String,
    val timestampSec: Long,
    val durationSec: Long,
    val retryCount: Int = 0
)

@Entity(tableName = "offline_cache_entries")
data class CacheEntryEntity(
    @PrimaryKey val trackKey: String,
    val filePath: String,
    val sizeBytes: Long,
    val lastAccessedMs: Long,
    val isPinned: Boolean = false
)

@Entity(tableName = "chorus_peaks")
data class ChorusPeakEntity(
    @PrimaryKey val trackKey: String,
    val peakMs: Long,
    val confidence: Float = 0.7f
)

@Dao
interface KiloV38Dao {
    @Query("SELECT * FROM track_play_stats WHERE trackKey = :key LIMIT 1")
    suspend fun getStat(key: String): TrackPlayStatEntity?

    @Query("SELECT * FROM track_play_stats")
    suspend fun getAllStats(): List<TrackPlayStatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStat(stat: TrackPlayStatEntity)

    @Query("SELECT * FROM skip_zones WHERE trackKey = :key ORDER BY startMs ASC")
    suspend fun getSkipZones(key: String): List<SkipZoneEntity>

    @Query("SELECT * FROM skip_zones")
    suspend fun getAllSkipZones(): List<SkipZoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkipZone(zone: SkipZoneEntity)

    @Query("DELETE FROM skip_zones WHERE trackKey = :key AND startMs = :startMs")
    suspend fun deleteSkipZone(key: String, startMs: Long)

    @Query("SELECT * FROM scrobble_queue ORDER BY timestampSec ASC LIMIT 50")
    suspend fun pendingScrobbles(): List<ScrobbleQueueEntity>

    @Insert
    suspend fun enqueueScrobble(item: ScrobbleQueueEntity)

    @Query("DELETE FROM scrobble_queue WHERE id = :id")
    suspend fun deleteScrobble(id: Long)

    @Query("SELECT * FROM offline_cache_entries ORDER BY lastAccessedMs ASC")
    suspend fun getCacheEntriesLru(): List<CacheEntryEntity>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM offline_cache_entries")
    suspend fun totalCacheBytes(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCacheEntry(entry: CacheEntryEntity)

    @Query("DELETE FROM offline_cache_entries WHERE trackKey = :key")
    suspend fun deleteCacheEntry(key: String)

    @Query("SELECT * FROM chorus_peaks WHERE trackKey = :key LIMIT 1")
    suspend fun getChorusPeak(key: String): ChorusPeakEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChorusPeak(peak: ChorusPeakEntity)
}

@Database(
    entities = [
        TrackPlayStatEntity::class,
        SkipZoneEntity::class,
        ScrobbleQueueEntity::class,
        CacheEntryEntity::class,
        ChorusPeakEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class KiloV38Database : RoomDatabase() {
    abstract fun dao(): KiloV38Dao

    companion object {
        @Volatile private var instance: KiloV38Database? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chorus_peaks` (`trackKey` TEXT NOT NULL, `peakMs` INTEGER NOT NULL, `confidence` REAL NOT NULL, PRIMARY KEY(`trackKey`))"
                )
            }
        }

        fun get(context: Context): KiloV38Database = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                KiloV38Database::class.java,
                "kilo_v38_core.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}

/**
 * Smart Offline Cache Manager (2 GB - 32 GB configurable LRU cap).
 */
object SmartOfflineCacheManager {
    @Volatile
    var maxCapGb: Int = 8

    suspend fun recordCachedFile(context: Context, trackKey: String, file: File, pinned: Boolean = false) =
        withContext(Dispatchers.IO) {
            val dao = KiloV38Database.get(context).dao()
            dao.upsertCacheEntry(
                CacheEntryEntity(
                    trackKey = trackKey,
                    filePath = file.absolutePath,
                    sizeBytes = file.length(),
                    lastAccessedMs = System.currentTimeMillis(),
                    isPinned = pinned
                )
            )
            enforceCap(context)
        }

    suspend fun enforceCap(context: Context) = withContext(Dispatchers.IO) {
        val dao = KiloV38Database.get(context).dao()
        val capBytes = maxCapGb.coerceIn(2, 32).toLong() * 1024L * 1024L * 1024L
        var total = dao.totalCacheBytes()
        if (total <= capBytes) return@withContext
        val entries = dao.getCacheEntriesLru()
        for (entry in entries) {
            if (total <= capBytes) break
            if (entry.isPinned) continue
            runCatching { File(entry.filePath).delete() }
            dao.deleteCacheEntry(entry.trackKey)
            total -= entry.sizeBytes
        }
    }
}

/**
 * Encrypted `.kilo` Backup Snapshot export/import (AES-GCM-256).
 */
object KiloBackupManager {
    private const val SALT = "KILO_V38_BACKUP_SALT"

    suspend fun exportEncryptedSnapshot(context: Context, passphrase: String, extraJson: JSONObject = JSONObject()): ByteArray =
        withContext(Dispatchers.IO) {
            val dao = KiloV38Database.get(context).dao()
            val root = JSONObject(extraJson.toString())
            val skipArr = JSONArray()
            dao.getAllSkipZones().forEach { z ->
                skipArr.put(JSONObject().apply {
                    put("trackKey", z.trackKey)
                    put("startMs", z.startMs)
                    put("endMs", z.endMs)
                    put("label", z.label)
                })
            }
            root.put("skipZones", skipArr)

            val statsArr = JSONArray()
            dao.getAllStats().forEach { s ->
                statsArr.put(JSONObject().apply {
                    put("trackKey", s.trackKey)
                    put("title", s.title)
                    put("artist", s.artist)
                    put("playCount", s.playCount)
                    put("affinityScore", s.affinityScore.toDouble())
                })
            }
            root.put("stats", statsArr)

            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase), GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(root.toString().toByteArray(Charsets.UTF_8))
            JSONObject().apply {
                put("format", "kilo-backup-v1")
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("payload", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }.toString().toByteArray(Charsets.UTF_8)
        }

    suspend fun importEncryptedSnapshot(context: Context, passphrase: String, rawBytes: ByteArray): Result<JSONObject> =
        withContext(Dispatchers.IO) {
            runCatching {
                val wrapper = JSONObject(String(rawBytes, Charsets.UTF_8))
                val iv = Base64.decode(wrapper.getString("iv"), Base64.NO_WRAP)
                val payload = Base64.decode(wrapper.getString("payload"), Base64.NO_WRAP)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, deriveKey(passphrase), GCMParameterSpec(128, iv))
                val plain = String(cipher.doFinal(payload), Charsets.UTF_8)
                val root = JSONObject(plain)
                val dao = KiloV38Database.get(context).dao()
                val skipArr = root.optJSONArray("skipZones")
                if (skipArr != null) {
                    for (i in 0 until skipArr.length()) {
                        val z = skipArr.getJSONObject(i)
                        dao.insertSkipZone(
                            SkipZoneEntity(
                                trackKey = z.getString("trackKey"),
                                startMs = z.getLong("startMs"),
                                endMs = z.getLong("endMs"),
                                label = z.optString("label", "Skipped Section")
                            )
                        )
                    }
                }
                root
            }
        }

    private fun deriveKey(passphrase: String): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.ifBlank { "kilo_default" }.toCharArray(), SALT.toByteArray(), 12_000, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
