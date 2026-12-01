package com.example.kilo.playback.core

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists and restores the last playback queue and position.
 * Separated from VybeMediaService to avoid circular dependencies.
 */
object SessionStore {
    private const val PREFS_NAME = "vybe_session"
    private const val KEY_QUEUE = "queue_json"
    private const val KEY_INDEX = "queue_index"
    private const val KEY_POS_MS = "queue_pos_ms"
    private const val KEY_REPEAT = "repeat_mode"
    private const val KEY_SHUFFLE = "shuffle_enabled"
    private const val KEY_PLAY_WHEN_READY = "play_when_ready"
    private const val KEY_TIMESTAMP = "saved_at_ms"

    @Serializable
    private data class SerializableItem(
        val mediaId: String,
        val title: String?,
        val artist: String?,
        val albumTitle: String?,
        val artworkUri: String?,
        val durationMs: Long?,
        val localConfig: SerializableConfig?
    )

    @Serializable
    private data class SerializableConfig(
        val uri: String?,
        val mimeType: String?,
        val headers: Map<String, String>?
    )

    data class SavedQueue(
        val items: List<MediaItem>,
        val index: Int,
        val posMs: Long,
        val repeatMode: Int = Player.REPEAT_MODE_OFF,
        val shuffleEnabled: Boolean = false,
        val playWhenReady: Boolean = false
    )

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true }

    /** Persists the current queue and playback state. */
    fun save(context: Context, player: Player) {
        val items = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it) }
        val jsonString = json.encodeToString(items.map { toSerializable(it) })
        prefs(context).edit().apply {
            putString(KEY_QUEUE, jsonString)
            putInt(KEY_INDEX, player.currentWindowIndex)
            putLong(KEY_POS_MS, player.currentPosition.coerceAtLeast(0L))
            putInt(KEY_REPEAT, player.repeatMode)
            putBoolean(KEY_SHUFFLE, player.shuffleModeEnabled)
            putBoolean(KEY_PLAY_WHEN_READY, player.playWhenReady)
            putLong(KEY_TIMESTAMP, System.currentTimeMillis())
        }
    }

    /** Loads the saved queue, returns null if none or stale (>48h). */
    fun load(context: Context): SavedQueue? {
        val p = prefs(context)
        val jsonString = p.getString(KEY_QUEUE, "") ?: return null
        if (jsonString.isBlank()) return null
        if (System.currentTimeMillis() - p.getLong(KEY_TIMESTAMP, 0L) > 48 * 3600_000L) return null
        val items = runCatching {
            json.decodeFromString<List<SerializableItem>>(jsonString)
                .mapNotNull { fromSerializable(it) }
                .filterNotNull()
        }.getOrNull() ?: return null
        if (items.isEmpty()) return null
        return SavedQueue(
            items = items,
            index = p.getInt(KEY_INDEX, 0).coerceAtMost(items.size - 1),
            posMs = p.getLong(KEY_POS_MS, 0L),
            repeatMode = p.getInt(KEY_REPEAT, Player.REPEAT_MODE_OFF),
            shuffleEnabled = p.getBoolean(KEY_SHUFFLE, false),
            playWhenReady = p.getBoolean(KEY_PLAY_WHEN_READY, false)
        )
    }

    private fun toSerializable(item: MediaItem): SerializableItem {
        val config = item.localConfiguration?.let { lc ->
            SerializableConfig(
                uri = lc.uri?.toString(),
                mimeType = lc.mimeType,
                headers = null // httpHeaders not reliably accessible, skip for session restore
            )
        }
        return SerializableItem(
            mediaId = item.mediaId,
            title = item.mediaMetadata.title?.toString(),
            artist = item.mediaMetadata.artist?.toString(),
            albumTitle = item.mediaMetadata.albumTitle?.toString(),
            artworkUri = item.mediaMetadata.artworkUri?.toString(),
            durationMs = item.mediaMetadata.durationMs,
            localConfig = config
        )
    }

    private fun fromSerializable(s: SerializableItem): MediaItem? {
        return try {
            val builder = MediaItem.Builder()
                .setMediaId(s.mediaId)
            val metadataBuilder = MediaMetadata.Builder()
            s.title?.let { metadataBuilder.setTitle(it) }
            s.artist?.let { metadataBuilder.setArtist(it) }
            s.albumTitle?.let { metadataBuilder.setAlbumTitle(it) }
            s.artworkUri?.let { metadataBuilder.setArtworkUri(Uri.parse(it)) }
            s.durationMs?.let { metadataBuilder.setDurationMs(it) }
            builder.setMediaMetadata(metadataBuilder.build())
            s.localConfig?.let { config ->
                config.uri?.let { uri ->
                    builder.setUri(uri)
                    config.mimeType?.let { builder.setMimeType(it) }
                    // Headers not supported in simple URI-based MediaItem
                }
            }
            builder.build()
        } catch (e: Exception) {
            null
        }
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}