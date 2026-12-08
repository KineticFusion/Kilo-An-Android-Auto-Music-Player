package com.example.kilo.spotify

import android.content.Context
import android.util.Log
import com.example.kilo.Favorites
import com.example.kilo.LosslessSource
import com.example.kilo.YtRepo
import com.example.kilo.companion.SongItemClean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resolves `spotify_saved_*` / `spotify_*` / `spotify:*` placeholder IDs to real YouTube
 * video IDs before any `YtRepo.fetchStream()` or InnerTube `/player` call runs.
 */
object SpotifyPlaceholderResolver {
    private const val TAG = "SpotifyPlaceholder"
    private const val PREFS_OVERRIDES = "spotify_yt_overrides"
    private const val PREFS_RESOLVED = "spotify_yt_resolved_cache"

    @Volatile
    private var appContext: Context? = null

    private val rememberedSongs = ConcurrentHashMap<String, SongItemClean>()
    private val resolvedMemoryCache = ConcurrentHashMap<String, String>()
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<String?>>()

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun isSpotifyPlaceholderId(rawId: String?): Boolean {
        val v = rawId?.trim().orEmpty()
        if (v.isBlank()) return false
        return v.startsWith("spotify_saved_") ||
            v.startsWith("spotify_") ||
            v.startsWith("spotify:")
    }

    fun isNonYouTubeId(rawId: String?): Boolean {
        val v = rawId?.trim().orEmpty()
        if (v.isBlank()) return true
        return isSpotifyPlaceholderId(v) ||
            v.startsWith("local:") ||
            v.startsWith("karaoke_rec_") ||
            v.startsWith("content://") ||
            v.startsWith("file://") ||
            v.startsWith("radio:")
    }

    fun extractSpotifyTrackId(rawId: String): String {
        val trimmed = rawId.trim()
        return trimmed.substringAfterLast(":")
            .removePrefix("spotify_saved_")
            .removePrefix("spotify_")
            .trim()
    }

    fun rememberSong(song: SongItemClean) {
        val vid = song.videoId.trim()
        val id = song.id.trim()
        if (vid.isNotBlank()) rememberedSongs[vid] = song
        if (id.isNotBlank()) rememberedSongs[id] = song
        if (isSpotifyPlaceholderId(vid) || isSpotifyPlaceholderId(id) || song.spotifyId.isNotBlank()) {
            val spId = song.spotifyId.ifBlank {
                extractSpotifyTrackId(vid.ifBlank { id })
            }
            if (spId.isNotBlank()) rememberedSongs[spId] = song
        }
    }

    fun getCachedYouTubeId(context: Context?, rawId: String): String? {
        if (!isSpotifyPlaceholderId(rawId)) return rawId.takeIf { it.isNotBlank() }
        val spId = extractSpotifyTrackId(rawId)
        if (spId.isBlank()) return null

        resolvedMemoryCache[spId]?.takeIf { !isNonYouTubeId(it) }?.let { return it }

        val ctx = (context ?: appContext)?.applicationContext ?: return null
        val overrideId = ctx.getSharedPreferences(PREFS_OVERRIDES, Context.MODE_PRIVATE)
            .getString(spId, null)
            ?.trim()
            ?.takeIf { it.isNotBlank() && !isNonYouTubeId(it) }
        if (overrideId != null) {
            resolvedMemoryCache[spId] = overrideId
            return overrideId
        }

        val cachedId = ctx.getSharedPreferences(PREFS_RESOLVED, Context.MODE_PRIVATE)
            .getString(spId, null)
            ?.trim()
            ?.takeIf { it.isNotBlank() && !isNonYouTubeId(it) }
        if (cachedId != null) {
            resolvedMemoryCache[spId] = cachedId
            return cachedId
        }
        return null
    }

    fun resolveToYouTubeVideoId(context: Context?, rawId: String): String? {
        if (rawId.isBlank()) return null
        if (!isSpotifyPlaceholderId(rawId)) return rawId
        val ctx = (context ?: appContext)?.applicationContext?.also { init(it) }
        getCachedYouTubeId(ctx, rawId)?.let { return it }

        val spId = extractSpotifyTrackId(rawId)
        if (spId.isBlank()) return null

        val createdFuture = CompletableFuture<String?>()
        val existingFuture = inFlight.putIfAbsent(spId, createdFuture)
        if (existingFuture != null) {
            return runCatching { existingFuture.get(10, TimeUnit.SECONDS) }.getOrNull()
        }

        return try {
            val song = findMetadata(ctx, rawId, spId)
            val title = song?.title?.trim().orEmpty()
            val artist = song?.artist?.trim().orEmpty()
            val durationMs = song?.durationMs ?: 0L

            val resolved = if (title.isNotBlank()) {
                val importTrack = SpotifyImportTrack(
                    title = title,
                    artist = artist,
                    album = song?.album.orEmpty(),
                    durationMs = durationMs,
                    coverUrl = song?.coverUrl.orEmpty(),
                    spotifyId = spId
                )
                val outcome = runCatching { SpotifyTrackMatcher.matchTrack(importTrack) }.getOrNull()
                val candidateId = when (outcome) {
                    is SpotifyMatchOutcome.Matched -> outcome.song.videoId
                    is SpotifyMatchOutcome.NeedsLook -> outcome.candidates.firstOrNull()?.first?.videoId
                    else -> null
                }?.takeIf { !isNonYouTubeId(it) }

                candidateId ?: runCatching {
                    val q = listOf(title, artist.substringBefore(",").substringBefore("&").trim())
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                    YtRepo.searchSongs(q).firstOrNull { !isNonYouTubeId(it.videoId) }?.videoId
                }.getOrNull()
            } else {
                null
            }

            if (!resolved.isNullOrBlank() && !isNonYouTubeId(resolved)) {
                resolvedMemoryCache[spId] = resolved
                ctx?.getSharedPreferences(PREFS_OVERRIDES, Context.MODE_PRIVATE)
                    ?.edit()
                    ?.putString(spId, resolved)
                    ?.apply()
                Log.i(TAG, "Resolved Spotify placeholder $rawId -> $resolved ($title)")
            } else {
                Log.w(TAG, "No playable YouTube match found for $rawId (title='$title')")
            }
            createdFuture.complete(resolved)
            resolved
        } catch (t: Throwable) {
            createdFuture.complete(null)
            null
        } finally {
            inFlight.remove(spId, createdFuture)
        }
    }

    private fun findMetadata(ctx: Context?, rawId: String, spId: String): SongItemClean? {
        rememberedSongs[rawId]?.takeIf { it.title.isNotBlank() }?.let { return it }
        rememberedSongs[spId]?.takeIf { it.title.isNotBlank() }?.let { return it }
        LosslessSource.song(rawId)?.takeIf { it.title.isNotBlank() }?.let { return it }

        Favorites.songs().firstOrNull {
            it.id == rawId || it.videoId == rawId || it.spotifyId == spId ||
                (isSpotifyPlaceholderId(it.id) && extractSpotifyTrackId(it.id) == spId) ||
                (isSpotifyPlaceholderId(it.videoId) && extractSpotifyTrackId(it.videoId) == spId)
        }?.let { return it }

        if (ctx != null && spId.length in 16..32) {
            val apiTrack = runCatching {
                runBlocking(Dispatchers.IO) { SpotifyApiClient.getTrack(ctx, spId) }
            }.getOrNull()
            if (apiTrack != null && apiTrack.name.isNotBlank()) {
                return SongItemClean(
                    id = rawId,
                    title = apiTrack.name,
                    artist = apiTrack.artists.joinToString(", ") { it.name },
                    album = apiTrack.album?.name.orEmpty(),
                    coverUrl = apiTrack.album?.images?.firstOrNull()?.url.orEmpty(),
                    videoId = rawId,
                    durationMs = apiTrack.durationMs,
                    source = "spotify",
                    spotifyUri = apiTrack.uri,
                    spotifyId = spId
                ).also { rememberSong(it) }
            }
        }
        return null
    }
}
