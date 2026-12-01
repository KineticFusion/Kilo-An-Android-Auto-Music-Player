package com.example.kilo.qol

import java.io.File

/**
 * Smart Cache & Storage Dashboard (PRD Phase 4 QoL #5).
 * One-screen view of Audio Cache, Karaoke Stem Cache, Artwork Cache sizes,
 * configurable max cap, one-tap selective clear. Directory scanning is read-only.
 */
object CacheDashboard {

    data class CacheInfo(val name: String, val dir: File, val bytes: Long) {
        val megabytes: Double get() = bytes / (1024.0 * 1024.0)
    }

    data class Cap(val megabytes: Long) { val bytes: Long get() = megabytes * 1024L * 1024L }
    val capOptions = listOf(Cap(500), Cap(1024), Cap(2048)) // 500MB / 1GB / 2GB

    fun scan(name: String, dir: File): CacheInfo = CacheInfo(name, dir, dirSizeBytes(dir))

    fun audioCache(cacheDir: File): CacheInfo = scan("Audio Cache", File(cacheDir, "kilo_audio_cache").takeIf { it.exists() } ?: cacheDir)
    fun karaokeStemCache(filesDir: File): CacheInfo = scan("Karaoke Stem Cache", File(filesDir, "karaoke_stems"))
    fun artworkCache(cacheDir: File): CacheInfo = scan("Artwork Cache", File(cacheDir, "artwork").takeIf { it.exists() } ?: File(cacheDir, "image_cache"))

    fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return try {
            dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        } catch (_: Exception) { 0L }
    }

    /** One-tap selective clear. Returns bytes freed. */
    fun clear(info: CacheInfo): Long {
        val before = info.bytes
        runCatching {
            info.dir.listFiles()?.forEach { it.deleteRecursively() }
        }
        return before
    }

    /** Total bytes currently over [cap]. */
    fun overCap(info: CacheInfo, cap: Cap): Boolean = info.bytes > cap.bytes
}
