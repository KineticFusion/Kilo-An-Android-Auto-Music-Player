package com.example.kilo.data.canvas

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Cached canvas / full-bleed video asset for a track.
 */
data class CanvasAsset(
    val videoUri: String,
    val streamHeaders: Map<String, String> = emptyMap(),
    val durationMs: Long = 0L,
    val isLoopingClip: Boolean = false,
    val aspectRatio: Float = 16f / 9f
)

/**
 * In-memory + 250 MB LRU disk directory store for canvas / video clips.
 */
object CanvasStore {
    private const val MAX_CACHE_BYTES = 250L * 1024L * 1024L
    private const val FOLDER_NAME = "canvas_clips"

    private val memory = ConcurrentHashMap<String, CanvasAsset>()

    fun get(trackId: String): CanvasAsset? = memory[trackId]

    fun put(trackId: String, asset: CanvasAsset) {
        if (trackId.isBlank() || asset.videoUri.isBlank()) return
        memory[trackId] = asset
        if (memory.size > 64) {
            memory.keys.take(16).forEach { memory.remove(it) }
        }
    }

    fun clipDir(context: Context): File =
        File(context.applicationContext.cacheDir, FOLDER_NAME).apply { mkdirs() }

    fun trimDiskCache(context: Context) {
        val dir = clipDir(context)
        val files = dir.listFiles()?.sortedBy { it.lastModified() }.orEmpty()
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= MAX_CACHE_BYTES) break
            total -= file.length()
            file.delete()
        }
    }
}

/**
 * Background prefetcher that warms CanvasStore for the active and next track on Dispatchers.IO.
 */
object CanvasAhead {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun prefetch(
        context: Context,
        currentVideoId: String?,
        nextVideoId: String?,
        resolver: suspend (String) -> CanvasAsset?
    ) {
        val targets = listOfNotNull(
            currentVideoId?.takeIf { it.isNotBlank() && !it.startsWith("radio:") },
            nextVideoId?.takeIf { it.isNotBlank() && !it.startsWith("radio:") }
        ).distinct()
        if (targets.isEmpty()) return

        scope.launch {
            CanvasStore.trimDiskCache(context)
            for (vid in targets) {
                if (CanvasStore.get(vid) != null || !inFlight.add(vid)) continue
                try {
                    resolver(vid)?.let { asset -> CanvasStore.put(vid, asset) }
                } finally {
                    inFlight.remove(vid)
                }
            }
        }
    }
}
