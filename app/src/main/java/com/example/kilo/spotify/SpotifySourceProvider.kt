package com.example.kilo.spotify

import android.content.Context
import android.util.Log
import com.example.kilo.streaming.AudioSourceProvider
import com.example.kilo.streaming.ConfiguredSource
import com.example.kilo.streaming.HybridEngine
import com.example.kilo.streaming.HybridSourceRegistry
import com.example.kilo.streaming.HybridTrack
import com.example.kilo.streaming.ResolvedStream
import com.example.kilo.streaming.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

/**
 * Spotify Source Provider for Hybrid Engine
 * Provides catalog metadata from Spotify, delegates audio to HybridEngine
 */
class SpotifySourceProvider(
    context: Context,
    override val config: ConfiguredSource
) : AudioSourceProvider {

    private val appContext = context.applicationContext
    private val TAG = "KiloSpotifySource"

    override suspend fun search(query: String, limit: Int): List<HybridTrack> = withContext(Dispatchers.IO) {
        if (!config.enabled || query.isBlank()) return@withContext emptyList()

        Log.d(TAG, "Spotify search query: $query, limit: $limit")

        runCatching {
            val result = SpotifyApiClient.search(appContext, query, limit = limit)
            Log.d(TAG, "Spotify search result: tracks=${result?.tracks?.items?.size ?: 0}, artists=${result?.artists?.items?.size ?: 0}")
            result?.tracks?.items?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val albumName = track.album?.name ?: ""
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                val albumImages = track.album?.images ?: emptyList()
                val bestImage = albumImages.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = albumName,
                    coverUrl = bestImage,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Spotify search failed: ${err.message}", err)
            emptyList()
        }
    }

    override suspend fun resolveStream(
        trackId: String,
        title: String,
        artist: String,
        durationMs: Long,
        preferLossless: Boolean
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        // Spotify doesn't provide direct audio streams
        // Delegate to HybridEngine which will try YouTube Music or addons
        if (!config.enabled) return@withContext null

        return@withContext HybridEngine.resolvePlayableStream(
            context = appContext,
            canonicalId = trackId,
            title = title,
            artist = artist,
            durationMs = durationMs,
            preferLossless = preferLossless
        )
    }

    override fun invalidateTrack(trackId: String) {
        HybridEngine.invalidateStream(trackId)
    }

    /**
     * Get user's liked tracks
     */
    suspend fun fetchLikedTracks(limit: Int = 50): List<HybridTrack> = withContext(Dispatchers.IO) {
        runCatching {
            SpotifyApiClient.getLikedTracks(appContext, limit)?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val albumName = track.album?.name ?: ""
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                val albumImages = track.album?.images ?: emptyList()
                val bestImage = albumImages.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = albumName,
                    coverUrl = bestImage,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch liked tracks: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get user's playlists
     */
    suspend fun fetchUserPlaylists(limit: Int = 30): List<SpotifyPlaylistSummary> = withContext(Dispatchers.IO) {
        runCatching {
            SpotifyApiClient.getUserPlaylists(appContext, limit)?.map { playlist ->
                SpotifyPlaylistSummary(
                    id = playlist.id,
                    name = playlist.name,
                    coverUrl = playlist.images.firstOrNull()?.url ?: "",
                    trackCount = playlist.trackCount
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch user playlists: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get playlist tracks (with public embed fallback for unauthenticated access)
     */
    suspend fun fetchPlaylistTracks(playlistId: String, limit: Int = 100): List<HybridTrack> = withContext(Dispatchers.IO) {
        // Try authenticated API first
        val authenticatedResult = runCatching {
            SpotifyApiClient.getPlaylistTracks(appContext, playlistId, limit)?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val albumName = track.album?.name ?: ""
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                val albumImages = track.album?.images ?: emptyList()
                val bestImage = albumImages.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = albumName,
                    coverUrl = bestImage,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrNull()

        if (authenticatedResult != null && authenticatedResult.isNotEmpty()) {
            return@withContext authenticatedResult
        }

        val cleanId = playlistId.removePrefix("spotify:playlist:")
        // Fallback: Try public embed endpoint (no auth required)
        Log.d(TAG, "Authenticated fetch failed or empty, trying public embed fallback for playlist: $cleanId")
        val embedTracks = fetchPublicSpotifyPlaylistTracks(cleanId, limit)
        if (embedTracks.isNotEmpty()) {
            return@withContext embedTracks
        }

        // Secondary fallback: SpotifyLinkImporter (__NEXT_DATA__ / embed JSON / open.spotify.com HTML)
        Log.d(TAG, "Public embed fallback empty, trying SpotifyLinkImporter for playlist: $cleanId")
        return@withContext runCatching {
            val imported = SpotifyLinkImporter.fetch("https://open.spotify.com/playlist/$cleanId")
                ?.playlists
                ?.firstOrNull()
                ?.tracks
                .orEmpty()
            imported.take(if (limit <= 0) Int.MAX_VALUE else limit).mapIndexed { idx, t ->
                val rawId = t.spotifyId.takeIf { it.isNotBlank() } ?: "${cleanId}_$idx"
                HybridTrack(
                    canonicalId = "spotify:$rawId",
                    rawId = rawId,
                    sourceId = config.id,
                    title = t.title,
                    artist = t.artist,
                    album = t.album,
                    coverUrl = t.coverUrl,
                    durationMs = t.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = false
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Fetch public Spotify playlist tracks via embed endpoint (no auth required)
     * This mirrors YouTube's fetchPublicYouTubePlaylistTracks pattern
     */
    private suspend fun fetchPublicSpotifyPlaylistTracks(playlistId: String, limit: Int): List<HybridTrack> = withContext(Dispatchers.IO) {
        return@withContext runCatching {
            // Use Spotify's public embed endpoint: https://open.spotify.com/embed/playlist/{playlistId}
            val url = "https://open.spotify.com/embed/playlist/$playlistId"
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36")
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")

            val responseCode = conn.responseCode
            if (responseCode !in 200..299) {
                Log.w(TAG, "Public Spotify embed fetch failed: $responseCode")
                return@runCatching emptyList()
            }

            val html = conn.inputStream.bufferedReader().readText()
            conn.disconnect()

            // Parse the embed page for track data (Spotify embeds contain track data in JSON-LD or script tags)
            val tracks = parseSpotifyEmbedTracks(html, playlistId)
            Log.d(TAG, "Public embed fallback: found ${tracks.size} tracks for playlist $playlistId")
            tracks.take(limit)
        }.onFailure { e ->
            Log.w(TAG, "Public Spotify embed fallback failed for $playlistId", e)
        }.getOrDefault(emptyList())
    }

    /**
     * Parse track data from Spotify embed page HTML
     * Looks for JSON-LD structured data or window.__SPOTIFY_EMBED_DATA__ pattern
     */
    private fun parseSpotifyEmbedTracks(html: String, playlistId: String): List<HybridTrack> {
        val tracks = mutableListOf<HybridTrack>()

        // Strategy 1: Look for JSON-LD structured data (MusicPlaylist schema)
        val jsonLdPattern = """<script type="application/ld\+json">([\s\S]*?)</script>""".toRegex()
        jsonLdPattern.findAll(html).forEach { match ->
            val jsonStr = match.groupValues[1]
            try {
                val json = JSONObject(jsonStr)
                if (json.optString("@type") == "MusicPlaylist" || json.optString("@type") == "Playlist") {
                    val trackEntities = json.optJSONObject("tracks")?.optJSONArray("itemListElement")
                    trackEntities?.let { items ->
                        for (i in 0 until items.length()) {
                            val item = items.optJSONObject(i)?.optJSONObject("item")
                            item?.let { track ->
                                val trackId = track.optString("@id", "").substringAfterLast(":").takeIf { it.isNotBlank() }
                                val name = track.optString("name", "")
                                val artistArr = track.optJSONArray("byArtist")
                                val artists = artistArr?.let { arr ->
                                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }.joinToString(", ")
                                } ?: "Unknown Artist"
                                val duration = track.optString("duration", "PT0S").parseISODuration() ?: 0L
                                val image = track.optJSONObject("image")?.optString("contentUrl", "") ?: ""

                                if (trackId != null && name.isNotBlank()) {
                                    tracks += HybridTrack(
                                        canonicalId = "spotify:$trackId",
                                        rawId = trackId,
                                        sourceId = config.id,
                                        title = name,
                                        artist = artists,
                                        album = "Spotify Playlist",
                                        coverUrl = image,
                                        durationMs = duration,
                                        codecBadge = "Spotify • Public",
                                        isLossless = false,
                                        isExplicit = false
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Failed to parse JSON-LD from embed", e)
            }
        }

        // Strategy 2: Look for window.__SPOTIFY_EMBED_DATA__ pattern
        if (tracks.isEmpty()) {
            val embedDataPattern = """window\.__SPOTIFY_EMBED_DATA__\s*=\s*({[\s\S]*?});""".toRegex()
            embedDataPattern.find(html)?.groupValues?.getOrNull(1)?.let { jsonStr ->
                try {
                    val json = JSONObject(jsonStr)
                    val playlistData = json.optJSONObject("playlist")
                    playlistData?.let { pl ->
                        val items = pl.optJSONArray("tracks")
                        items?.let { trackArray ->
                            for (i in 0 until trackArray.length()) {
                                val track = trackArray.optJSONObject(i)?.optJSONObject("track")
                                track?.let { t ->
                                    val trackId = t.optString("uri", "").substringAfterLast(":").takeIf { it.isNotBlank() }
                                    val name = t.optString("name", "")
                                    val artistArr = t.optJSONArray("artists")
                                    val artists = artistArr?.let { arr ->
                                        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }.joinToString(", ")
                                    } ?: "Unknown Artist"
                                    val duration = t.optLong("duration_ms", 0L)
                                    val image = t.optJSONObject("album")?.optJSONArray("images")?.let { arr ->
                                        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("url") }.lastOrNull()
                                    }.orEmpty()

                                    if (trackId != null && name.isNotBlank()) {
                                        tracks += HybridTrack(
                                            canonicalId = "spotify:$trackId",
                                            rawId = trackId,
                                            sourceId = config.id,
                                            title = name,
                                            artist = artists,
                                            album = "Spotify Playlist",
                                            coverUrl = image,
                                            durationMs = duration,
                                            codecBadge = "Spotify • Public",
                                            isLossless = false,
                                            isExplicit = t.optBoolean("explicit", false)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "Failed to parse __SPOTIFY_EMBED_DATA__", e)
                }
            }
        }

        // Strategy 3: Regex fallback for simple data extraction
        if (tracks.isEmpty()) {
            // Look for track URIs in the HTML
            val trackUriPattern = """spotify:track:([A-Za-z0-9]{22})""".toRegex()
            val trackNamesPattern = """data-track-name=["']([^"']+)["']""".toRegex()
            val artistNamesPattern = """data-artist-name=["']([^"']+)["']""".toRegex()

            val uris = trackUriPattern.findAll(html).map { it.groupValues[1] }.distinct().toList()
            val names = trackNamesPattern.findAll(html).map { it.groupValues[1] }.toList()
            val artists = artistNamesPattern.findAll(html).map { it.groupValues[1] }.toList()

            for (i in uris.indices) {
                val trackId = uris[i]
                val name = names.getOrNull(i) ?: "Unknown Track"
                val artist = artists.getOrNull(i) ?: "Unknown Artist"
                tracks += HybridTrack(
                    canonicalId = "spotify:$trackId",
                    rawId = trackId,
                    sourceId = config.id,
                    title = name,
                    artist = artist,
                    album = "Spotify Playlist",
                    coverUrl = "",
                    durationMs = 0,
                    codecBadge = "Spotify • Public",
                    isLossless = false,
                    isExplicit = false
                )
            }
        }

        return tracks.distinctBy { it.rawId }
    }

    /**
     * Helper to parse ISO 8601 duration (e.g., PT3M45S) to milliseconds
     */
    private fun String.parseISODuration(): Long? {
        val pattern = """PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""".toRegex()
        return pattern.matchEntire(this)?.destructured?.let { (h, m, s) ->
            (h.toIntOrNull() ?: 0) * 3_600_000L + (m.toIntOrNull() ?: 0) * 60_000L + (s.toIntOrNull() ?: 0) * 1_000L
        }
    }

    /**
     * Get home feed recommendations
     */
    suspend fun fetchHomeRecommendations(limit: Int = 25): List<HybridTrack> = withContext(Dispatchers.IO) {
        runCatching {
            // Use recommendations based on user's top tracks
            val topTracks = SpotifyApiClient.getLikedTracks(appContext, 5) ?: emptyList()
            val seedTracks = topTracks.take(5).map { it.id }

            SpotifyApiClient.getRecommendations(appContext, seedTracks = seedTracks, limit = limit)?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val albumName = track.album?.name ?: ""
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                val albumImages = track.album?.images ?: emptyList()
                val bestImage = albumImages.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = albumName,
                    coverUrl = bestImage,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch home recommendations: ${err.message}")
            emptyList()
        }
    }

    /**
     * Search for playlists
     */
    suspend fun searchPlaylists(query: String, limit: Int = 20): List<SpotifyPlaylistSummary> = withContext(Dispatchers.IO) {
        runCatching {
            SpotifyApiClient.search(appContext, query, listOf("playlist"), limit)?.playlists?.items?.map { playlist ->
                SpotifyPlaylistSummary(
                    id = playlist.id,
                    name = playlist.name,
                    coverUrl = playlist.images.firstOrNull()?.url ?: "",
                    trackCount = playlist.trackCount
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Spotify playlist search failed: ${err.message}")
            emptyList()
        }
    }

    /**
     * Search and return as HybridTrack list for home shelves
     */
    suspend fun searchForHome(query: String, limit: Int = 20): List<HybridTrack> = withContext(Dispatchers.IO) {
        runCatching {
            SpotifyApiClient.search(appContext, query, listOf("track"), limit)?.tracks?.items?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val albumName = track.album?.name ?: ""
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                val albumImages = track.album?.images ?: emptyList()
                val bestImage = albumImages.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = albumName,
                    coverUrl = bestImage,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Spotify home search failed: ${err.message}")
            emptyList()
        }
    }

    // ============= Native Spotify Browsing (Yuma-style) =============

    /**
     * Get new releases for home feed
     */
    suspend fun fetchNewReleases(limit: Int = 20): List<HybridTrack> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            // Use recommendations with "new music" genre seed for new releases
            // The new releases endpoint doesn't include tracks directly
            SpotifyApiClient.getRecommendations(
                context = appContext,
                seedGenres = listOf("new-music", "pop", "rock", "electronic", "hip-hop"),
                limit = limit
            )?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = track.album?.name ?: "",
                    coverUrl = coverUrl,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch new releases: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get featured playlists for home feed
     */
    suspend fun fetchFeaturedPlaylists(limit: Int = 10): List<SpotifyPlaylistSummary> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            SpotifyApiClient.getFeaturedPlaylists(appContext, limit = limit)?.items?.map { playlist ->
                SpotifyPlaylistSummary(
                    id = playlist.id,
                    name = playlist.name,
                    coverUrl = playlist.images.firstOrNull()?.url ?: "",
                    trackCount = playlist.trackCount
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch featured playlists: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get browse categories
     */
    suspend fun fetchCategories(limit: Int = 20): List<SpotifyCategorySummary> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            SpotifyApiClient.getCategories(appContext, limit = limit)?.items?.map { category ->
                SpotifyCategorySummary(
                    id = category.id,
                    name = category.name,
                    coverUrl = category.icons.firstOrNull()?.url ?: ""
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch categories: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get playlists for a specific category
     */
    suspend fun fetchCategoryPlaylists(categoryId: String, limit: Int = 20): List<SpotifyPlaylistSummary> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            SpotifyApiClient.getCategoryPlaylists(appContext, categoryId, limit = limit)?.items?.map { playlist ->
                SpotifyPlaylistSummary(
                    id = playlist.id,
                    name = playlist.name,
                    coverUrl = playlist.images.firstOrNull()?.url ?: "",
                    trackCount = playlist.trackCount
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch category playlists: ${err.message}")
            emptyList()
        }
    }

    /**
     * Fetch full Spotify library via API (liked tracks, playlists, albums, artists)
     * Provides native Spotify browsing without requiring WebView
     */
    suspend fun fetchLibrary(limit: Int = 50): SpotifyLibrary = withContext(Dispatchers.IO) {
        // Fetch liked tracks as SpotifySavedTrack
        val likedTracks = runCatching {
            SpotifyApiClient.getLikedTracks(appContext, limit)?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val albumName = track.album?.name ?: ""
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                val albumImages = track.album?.images ?: emptyList()
                val bestImage = albumImages.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                val bridgeTrack = BridgeSpotifyTrack(
                    kind = "track",
                    uri = "spotify:track:${track.id}",
                    uid = track.uri,
                    name = track.name,
                    advertiser = null,
                    durationMs = track.durationMs,
                    artists = track.artists.map { BridgeSpotifyArtist(uri = it.uri, name = it.name) },
                    album = track.album?.let { BridgeSpotifyAlbum(uri = it.uri, name = it.name) },
                    image = bestImage,
                    explicit = track.explicit,
                    mediaType = "track",
                    provider = null
                )
                SpotifySavedTrack(addedAt = track.album?.releaseDate ?: "", track = bridgeTrack)
            } ?: emptyList()
        }.getOrDefault(emptyList())

        val playlists = runCatching { fetchUserPlaylists(limit) }.getOrDefault(emptyList())

        // Fetch saved albums
        val savedAlbums = runCatching {
            SpotifyApiClient.getUserAlbums(appContext, limit)?.mapNotNull { album ->
                val artists = album.artists.map { it.name }.joinToString(", ")
                val coverUrl = album.images.firstOrNull()?.url ?: ""
                val bestImage = album.images.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                SpotifySavedAlbum(
                    addedAt = "", // Not available in this endpoint
                    album = BridgeSpotifyAlbum(uri = "spotify:album:${album.id}", name = album.name),
                    artists = album.artists.map { BridgeSpotifyArtist(uri = "spotify:artist:${it.id}", name = it.name) }
                )
            } ?: emptyList()
        }.getOrDefault(emptyList())

        // Fetch followed artists
        val followedArtists = runCatching {
            (SpotifyApiClient.getFollowedArtists(appContext, limit) as? SpotifyPage<SpotifyArtist>)?.items?.mapNotNull { artist ->
                val bridgeArtist = BridgeSpotifyArtist(uri = "spotify:artist:${artist.id}", name = artist.name)
                SpotifyFollowedArtist(artist = bridgeArtist)
            } ?: emptyList()
        }.getOrDefault(emptyList())

        SpotifyLibrary(
            likedSongs = likedTracks,
            playlists = playlists,
            albums = savedAlbums,
            artists = followedArtists,
            lastSynced = System.currentTimeMillis(),
            isSyncing = false
        )
    }

    /**
     * Get artist's albums
     */
    suspend fun fetchArtistAlbums(artistId: String, limit: Int = 20): List<SpotifyAlbumSummary> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            SpotifyApiClient.getArtistAlbums(appContext, artistId, limit = limit)?.items?.map { album ->
                SpotifyAlbumSummary(
                    id = album.id,
                    name = album.name,
                    coverUrl = album.images.firstOrNull()?.url ?: "",
                    artist = album.artists.firstOrNull()?.name ?: "Unknown Artist",
                    totalTracks = album.totalTracks,
                    releaseDate = album.releaseDate
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch artist albums: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get album tracks
     */
    suspend fun fetchAlbumTracks(albumId: String, limit: Int = 100): List<HybridTrack> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            SpotifyApiClient.getAlbumTracks(appContext, albumId, limit)?.items?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val albumName = track.album?.name ?: ""
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                val albumImages = track.album?.images ?: emptyList()
                val bestImage = albumImages.maxByOrNull { it.width * it.height }?.url ?: coverUrl

                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = albumName,
                    coverUrl = bestImage,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch album tracks: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get playlist details including owner and tracks
     */
    suspend fun fetchPlaylistDetails(playlistId: String, limit: Int = 100): Pair<SpotifyPlaylistSummary, List<HybridTrack>>? = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext null
        val cleanId = playlistId.removePrefix("spotify:playlist:")
        val playlistResult: SpotifyPlaylist? = runCatching {
            SpotifyApiClient.getPlaylist(appContext, cleanId)
        }.getOrNull()

        val tracksResult: List<HybridTrack> = runCatching {
            fetchPlaylistTracks(cleanId, limit)
        }.getOrNull() ?: emptyList()

        val result = playlistResult?.let { playlist: SpotifyPlaylist ->
            val summary = SpotifyPlaylistSummary(
                id = playlist.id,
                name = playlist.name,
                coverUrl = playlist.images.firstOrNull()?.url ?: "",
                trackCount = if (playlist.trackCount > 0) playlist.trackCount else tracksResult.size,
                owner = playlist.owner?.displayName ?: "Unknown"
            )
            summary to tracksResult
        } ?: if (tracksResult.isNotEmpty()) {
            val summary = SpotifyPlaylistSummary(
                id = cleanId,
                name = "Spotify Playlist",
                coverUrl = tracksResult.firstOrNull()?.coverUrl.orEmpty(),
                trackCount = tracksResult.size,
                owner = "Spotify"
            )
            summary to tracksResult
        } else {
            null
        }
        result
    }

    /**
     * Get artist top tracks
     */
    suspend fun fetchArtistTopTracks(artistId: String, limit: Int = 10): List<HybridTrack> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            SpotifyApiClient.getArtistTopTracks(appContext, artistId)?.mapNotNull { track ->
                val artists = track.artists.map { it.name }.joinToString(", ")
                val coverUrl = track.album?.images?.firstOrNull()?.url ?: ""
                HybridTrack(
                    canonicalId = "spotify:${track.id}",
                    rawId = track.id,
                    sourceId = config.id,
                    title = track.name,
                    artist = artists,
                    album = track.album?.name ?: "",
                    coverUrl = coverUrl,
                    durationMs = track.durationMs,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = track.explicit
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch artist top tracks: ${err.message}")
            emptyList()
        }
    }

    /**
     * Get followed artists
     */
    suspend fun fetchFollowedArtists(limit: Int = 50): List<HybridTrack> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext emptyList()
        runCatching {
            SpotifyApiClient.getFollowedArtists(appContext, limit)?.items?.mapNotNull { artist ->
                HybridTrack(
                    canonicalId = "spotify:${artist.id}",
                    rawId = artist.id,
                    sourceId = config.id,
                    title = artist.name,
                    artist = "Artist",
                    album = "",
                    coverUrl = artist.images.firstOrNull()?.url ?: "",
                    durationMs = 0,
                    codecBadge = "Spotify • Hybrid",
                    isLossless = false,
                    isExplicit = false
                )
            } ?: emptyList()
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch followed artists: ${err.message}")
            emptyList()
        }
    }
}

/**
 * Spotify Category Summary for UI
 */
data class SpotifyCategorySummary(
    val id: String,
    val name: String,
    val coverUrl: String
)

/**
 * Spotify Album Summary for UI
 */
data class SpotifyAlbumSummary(
    val id: String,
    val name: String,
    val coverUrl: String,
    val artist: String,
    val totalTracks: Int,
    val releaseDate: String
)

/**
 * Spotify Playlist Summary for UI
 */
data class SpotifyPlaylistSummary(
    val id: String,
    val name: String,
    val coverUrl: String,
    val trackCount: Int,
    val owner: String = "Unknown"
)

/**
 * Registers Spotify provider with HybridSourceRegistry
 */
object SpotifyProviderRegistrar {
    private const val TAG = "KiloSpotifyRegistrar"

    fun register(context: Context) {
        HybridSourceRegistry.ensureInitialized(context)

        // The provider is already registered in HybridSourceRegistry.rebuildProviders()
        // when SOURCE_ID_SPOTIFY is in the configured sources
        // This just ensures it's initialized
        Log.d(TAG, "Spotify provider registered")
    }

    fun isSpotifyEnabled(context: Context): Boolean {
        return HybridSourceRegistry.isSpotifyEnabled(context)
    }

    fun setSpotifyEnabled(context: Context, enabled: Boolean) {
        HybridSourceRegistry.setSourceEnabled(context, HybridSourceRegistry.SOURCE_ID_SPOTIFY, enabled)
    }

    fun setSpotifyPriority(context: Context, priority: Int) {
        HybridSourceRegistry.moveSourcePriority(context, HybridSourceRegistry.SOURCE_ID_SPOTIFY, priority)
    }
}