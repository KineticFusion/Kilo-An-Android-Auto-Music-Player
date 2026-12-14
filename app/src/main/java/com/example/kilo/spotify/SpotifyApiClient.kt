package com.example.kilo.spotify

import android.content.Context
import android.util.Log
import com.example.kilo.streaming.HybridSourceRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Spotify API Client for GraphQL and REST operations
 * Uses the web access token from HybridSourceRegistry
 */
object SpotifyApiClient {
    private const val TAG = "KiloSpotifyApi"
    private const val API_BASE = "https://api.spotify.com/v1"
    private const val GRAPHQL_URL = "https://api-partner.spotify.com/pathfinder/v2/query"

    @Volatile
    var lastApiError: String? = null
        private set

    private val dynamicHashes = java.util.concurrent.ConcurrentHashMap(
        mapOf(
            "libraryV3" to "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3",
            "fetchLibraryTracks" to "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240",
            "fetchPlaylist" to "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763",
            "getAlbum" to "b9bfabef66ed756e5e13f68a942deb60bd4125ec1f1be8cc42769dc0259b4b10",
            "home" to "23e37f2e58d82d567f27080101d36609009d8c3676457b1086cb0acc55b72a5d",
            "searchDesktop" to "4801118d4a100f756e833d33984436a3899cff359c532f8fd3aaf174b60b3b49",
            "addToLibrary" to "7c5a69420e2bfae3da5cc4e14cbc8bb3f690f80afc00ffc179177f19be3f33d",
            "removeFromLibrary" to "7c5a69420e2bfae3da5cc4e14cbc8bb3f690f80afc00ffc179177f19be3f33d",
            "queryArtistOverview" to "35648a112beb1794e39ab931365f6ae4a8d45e65396d641eeda94e4003d41497"
        )
    )

    private fun isWebPlayerSession(context: Context): Boolean =
        SpotifyAuth(context).isLoggedIn() || SpotifyAuthManager.isLoggedIn(context) ||
            HybridSourceRegistry.getSpotifyWebSession(context).first.isNotBlank()

    suspend fun search(
        context: Context,
        query: String,
        types: List<String> = listOf("track", "artist", "album", "playlist"),
        limit: Int = 20,
        offset: Int = 0
    ): SpotifySearchResult? = withContext(Dispatchers.IO) {
        if (isWebPlayerSession(context)) {
            val vars = JSONObject().apply {
                put("searchTerm", query)
                put("offset", offset)
                put("limit", limit)
                put("numberOfTopResults", 5)
                put("includeAudiobooks", false)
                put("includeArtistHasConcertsField", false)
                put("includePreReleases", false)
                put("includeLocalConcertsField", false)
            }
            val searchV2 = graphqlQuery(context, "searchDesktop", vars)
                ?.optJSONObject("data")
                ?.optJSONObject("searchV2")
            if (searchV2 != null) {
                return@withContext parsePathfinderSearch(searchV2, limit, offset)
            }
        }

        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val typeParam = types.joinToString(",")
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = "$API_BASE/search?q=$encodedQuery&type=$typeParam&limit=$limit&offset=$offset"

        val response = makeGetRequest(url, token)
        return@withContext response?.let { parseSearchResult(it) }
    }

    suspend fun getLikedTracks(context: Context, limit: Int = 50, offset: Int = 0, token: String? = null): List<SpotifyTrack>? = withContext(Dispatchers.IO) {
        lastApiError = null
        if (isWebPlayerSession(context)) {
            val collected = mutableListOf<SpotifyTrack>()
            val pageSize = 50
            val maxTracks = if (limit <= 50) 2000 else limit
            var currentOffset = offset
            while (collected.size < maxTracks) {
                val vars = JSONObject().apply {
                    put("limit", pageSize)
                    put("offset", currentOffset)
                }
                val root = graphqlQuery(context, "fetchLibraryTracks", vars)
                    ?: break
                val dataRoot = root.optJSONObject("data")
                val meObj = dataRoot?.optJSONObject("me")
                val tracksObj = meObj?.optJSONObject("library")?.optJSONObject("tracks")
                    ?: meObj?.optJSONObject("libraryV3")?.optJSONObject("tracks")
                    ?: dataRoot?.optJSONObject("library")?.optJSONObject("tracks")
                    ?: break
                val totalCount = tracksObj.optInt("totalCount", Int.MAX_VALUE)
                val items = tracksObj.optJSONArray("items") ?: break
                if (items.length() == 0) break
                collected += parsePathfinderLibraryTracks(items)
                currentOffset += items.length()
                if (items.length() < pageSize || currentOffset >= totalCount) break
            }
            if (collected.isNotEmpty()) return@withContext collected
        }
        val useToken = token ?: HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val collected = mutableListOf<SpotifyTrack>()
        val pageSize = 50
        val maxTracks = if (limit <= 50) 2000 else limit
        var nextUrl: String? = "$API_BASE/me/tracks?limit=$pageSize&offset=$offset"
        while (nextUrl != null && collected.size < maxTracks) {
            val json = makeGetRequest(nextUrl, useToken) ?: break
            val items = json.optJSONArray("items") ?: break
            if (items.length() == 0) break
            collected.addAll(parseSavedTrackArray(items) ?: emptyList())
            val total = json.optInt("total", Int.MAX_VALUE)
            nextUrl = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
            if (collected.size >= total) break
        }
        return@withContext if (collected.isNotEmpty()) collected.take(maxTracks) else null
    }

    suspend fun getUserPlaylists(context: Context, limit: Int = 50, offset: Int = 0, token: String? = null): List<SpotifyPlaylist>? = withContext(Dispatchers.IO) {
        lastApiError = null
        if (isWebPlayerSession(context)) {
            val collected = mutableListOf<SpotifyPlaylist>()
            var currentOffset = offset
            val pageSize = 50
            while (true) {
                val vars = JSONObject().apply {
                    put("filters", JSONArray().put("Playlists"))
                    put("order", JSONObject.NULL)
                    put("textFilter", "")
                    put("features", JSONArray().put("LIKED_SONGS").put("YOUR_EPISODES_V2"))
                    put("limit", pageSize)
                    put("offset", currentOffset)
                    put("flatten", true)
                    put("expandedFolders", JSONArray())
                    put("folderUri", JSONObject.NULL)
                    put("includeFoldersWhenFlattening", true)
                }
                val root = graphqlQuery(context, "libraryV3", vars)
                    ?: return@withContext if (collected.isEmpty()) null else collected
                val dataRoot = root.optJSONObject("data")
                val meObj = dataRoot?.optJSONObject("me")
                val lib = meObj?.optJSONObject("libraryV3")
                    ?: meObj?.optJSONObject("library")
                    ?: dataRoot?.optJSONObject("libraryV3")
                    ?: break
                val totalCount = lib.optInt("totalCount", Int.MAX_VALUE)
                val items = lib.optJSONArray("items") ?: break
                if (items.length() == 0) break
                collected += parsePathfinderLibraryPlaylists(items)
                currentOffset += items.length()
                if (items.length() < pageSize || currentOffset >= totalCount || collected.size >= maxOf(limit, 500)) break
            }
            if (collected.isNotEmpty()) {
                if (collected.any { it.trackCount <= 0 }) {
                    val enrichToken = token ?: HybridSourceRegistry.ensureValidSpotifyWebToken(context)
                    if (!enrichToken.isNullOrBlank()) {
                        runCatching {
                            val restUrl = "$API_BASE/me/playlists?limit=50&offset=0"
                            val restList = makeGetRequest(restUrl, enrichToken)?.optJSONArray("items")?.let { parsePlaylistArray(it) }.orEmpty()
                            if (restList.isNotEmpty()) {
                                val countById = restList.associate { it.id to it.trackCount }
                                return@withContext collected.map { pl ->
                                    val c = countById[pl.id] ?: pl.trackCount
                                    if (c > 0 && pl.trackCount <= 0) pl.copy(trackCount = c) else pl
                                }
                            }
                        }
                    }
                }
                return@withContext collected
            }
        }
        val useToken = token ?: HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/me/playlists?limit=$limit&offset=$offset"
        makeGetRequest(url, useToken)?.let { json ->
            val items = json.optJSONArray("items")
            return@withContext parsePlaylistArray(items)
        }
    }

    suspend fun getUserAlbums(context: Context, limit: Int = 50, offset: Int = 0): List<SpotifyAlbum>? = withContext(Dispatchers.IO) {
        if (isWebPlayerSession(context)) {
            val vars = JSONObject().apply {
                put("filters", JSONArray().put("Albums"))
                put("order", JSONObject.NULL)
                put("textFilter", "")
                put("features", JSONArray().put("LIKED_SONGS").put("YOUR_EPISODES_V2"))
                put("limit", limit)
                put("offset", offset)
                put("flatten", true)
                put("expandedFolders", JSONArray())
                put("folderUri", JSONObject.NULL)
                put("includeFoldersWhenFlattening", true)
            }
            val items = graphqlQuery(context, "libraryV3", vars)
                ?.optJSONObject("data")
                ?.optJSONObject("me")
                ?.optJSONObject("libraryV3")
                ?.optJSONArray("items")
                ?: return@withContext emptyList()
            return@withContext parsePathfinderLibraryAlbums(items)
        }
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/me/albums?limit=$limit&offset=$offset"
        makeGetRequest(url, token)?.let { json ->
            val items = json.optJSONArray("items")
            return@withContext parseSavedAlbumArray(items)
        }
    }

    suspend fun getFollowedArtists(context: Context, limit: Int = 50, after: String? = null): SpotifyPage<SpotifyArtist>? = withContext(Dispatchers.IO) {
        if (isWebPlayerSession(context)) {
            val vars = JSONObject().apply {
                put("filters", JSONArray().put("Artists"))
                put("order", JSONObject.NULL)
                put("textFilter", "")
                put("features", JSONArray().put("LIKED_SONGS").put("YOUR_EPISODES_V2"))
                put("limit", limit)
                put("offset", 0)
                put("flatten", true)
                put("expandedFolders", JSONArray())
                put("folderUri", JSONObject.NULL)
                put("includeFoldersWhenFlattening", true)
            }
            val items = graphqlQuery(context, "libraryV3", vars)
                ?.optJSONObject("data")
                ?.optJSONObject("me")
                ?.optJSONObject("libraryV3")
                ?.optJSONArray("items")
                ?: return@withContext SpotifyPage(emptyList(), 0, limit, 0, null, null)
            val artists = parsePathfinderLibraryArtists(items)
            return@withContext SpotifyPage(artists, artists.size, limit, 0, null, null)
        }
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val afterParam = if (after != null && after.isNotBlank()) "&after=$after" else ""
        val url = "$API_BASE/me/following?type=artist&limit=$limit$afterParam"
        makeGetRequest(url, token)?.let { json ->
            val artists = json.optJSONObject("artists")
            return@withContext parseArtistPage(artists!!)
        }
    }

    suspend fun fetchPlaylistAllPages(context: Context, playlistId: String): List<SpotifyTrack>? =
        getPlaylistTracks(context, playlistId, limit = Int.MAX_VALUE, offset = 0)

    suspend fun getPlaylistTracks(context: Context, playlistId: String, limit: Int = 100, offset: Int = 0, token: String? = null): List<SpotifyTrack>? = withContext(Dispatchers.IO) {
        if (isWebPlayerSession(context)) {
            val collected = mutableListOf<SpotifyTrack>()
            val pageSize = 50
            var currentOffset = offset
            val maxItems = if (limit <= 0) Int.MAX_VALUE else limit
            while (collected.size < maxItems) {
                val vars = JSONObject().apply {
                    put("uri", if (playlistId.startsWith("spotify:playlist:")) playlistId else "spotify:playlist:$playlistId")
                    put("offset", currentOffset)
                    put("limit", pageSize)
                    put("enableWatchFeedEntrypoint", false)
                }
                val content = graphqlQuery(context, "fetchPlaylist", vars)
                    ?.optJSONObject("data")
                    ?.optJSONObject("playlistV2")
                    ?.optJSONObject("content")
                    ?: break
                val totalCount = content.optInt("totalCount", Int.MAX_VALUE)
                val items = content.optJSONArray("items") ?: break
                if (items.length() == 0) break
                collected += parsePathfinderPlaylistTracks(items)
                currentOffset += items.length()
                if (items.length() < pageSize || currentOffset >= totalCount) break
            }
            if (collected.isNotEmpty()) return@withContext collected
        }
        val useToken = token ?: HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val cleanId = playlistId.removePrefix("spotify:playlist:")
        val collected = mutableListOf<SpotifyTrack>()
        val pageSize = 100
        val maxItems = if (limit <= 0) Int.MAX_VALUE else limit
        var nextUrl: String? = "$API_BASE/playlists/$cleanId/tracks?limit=${minOf(pageSize, maxItems)}&offset=$offset"
        while (nextUrl != null && collected.size < maxItems) {
            val json = makeGetRequest(nextUrl, useToken) ?: break
            val items = json.optJSONArray("items") ?: break
            if (items.length() == 0) break
            collected.addAll(parsePlaylistTrackArray(items) ?: emptyList())
            val total = json.optInt("total", Int.MAX_VALUE)
            nextUrl = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
            if (collected.size >= total) break
        }
        return@withContext collected.take(maxItems)
    }

    suspend fun getPlaylist(context: Context, playlistId: String): SpotifyPlaylist? = withContext(Dispatchers.IO) {
        if (isWebPlayerSession(context)) {
            val vars = JSONObject().apply {
                put("uri", if (playlistId.startsWith("spotify:playlist:")) playlistId else "spotify:playlist:$playlistId")
                put("offset", 0)
                put("limit", 50)
                put("enableWatchFeedEntrypoint", false)
            }
            val pl = graphqlQuery(context, "fetchPlaylist", vars)
                ?.optJSONObject("data")
                ?.optJSONObject("playlistV2")
            if (pl != null) {
                val images = parsePathfinderImages(pl.optJSONObject("images")?.optJSONArray("items")?.optJSONObject(0))
                val ownerName = pl.optJSONObject("ownerV2")?.optJSONObject("data")?.optString("name").orEmpty()
                return@withContext SpotifyPlaylist(
                    id = playlistId.substringAfterLast(":"),
                    uri = pl.optString("uri", "spotify:playlist:$playlistId"),
                    name = pl.optString("name"),
                    description = pl.optString("description"),
                    images = images,
                    externalUrls = emptyMap(),
                    trackCount = pl.optJSONObject("content")?.optInt("totalCount", 0) ?: 0,
                    owner = if (ownerName.isNotBlank()) SpotifyUser("", "", ownerName) else null,
                    isPublic = true,
                    isCollaborative = false
                )
            }
        }
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/playlists/$playlistId"
        makeGetRequest(url, token)?.let { parsePlaylist(it) }
    }

    /**
     * Get track details
     */
    suspend fun getTrack(context: Context, trackId: String): SpotifyTrack? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/tracks/$trackId"
        makeGetRequest(url, token)?.let { parseTrack(it) }
    }

    /**
     * Get album details
     */
    suspend fun getAlbum(context: Context, albumId: String): SpotifyAlbum? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/albums/$albumId"
        makeGetRequest(url, token)?.let { parseAlbum(it) }
    }

    /**
     * Get album tracks
     */
    suspend fun getAlbumTracks(context: Context, albumId: String, limit: Int = 50, offset: Int = 0): SpotifyPage<SpotifyTrack>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/albums/$albumId/tracks?limit=$limit&offset=$offset"
        makeGetRequest(url, token)?.let { json ->
            val items = json.optJSONArray("items")
            return@withContext SpotifyPage(
                items = parseTrackArray(items) ?: emptyList(),
                total = json.optInt("total"),
                limit = json.optInt("limit"),
                offset = json.optInt("offset"),
                next = json.optString("next").takeIf { it.isNotBlank() },
                previous = json.optString("previous").takeIf { it.isNotBlank() }
            )
        }
    }

    /**
     * Get artist details
     */
    suspend fun getArtist(context: Context, artistId: String): SpotifyArtist? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/artists/$artistId"
        makeGetRequest(url, token)?.let { parseArtist(it) }
    }

    /**
     * Get artist's top tracks
     */
    suspend fun getArtistTopTracks(context: Context, artistId: String, country: String = "US"): List<SpotifyTrack>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/artists/$artistId/top-tracks?country=$country"
        makeGetRequest(url, token)?.let { json ->
            val tracks = json.optJSONArray("tracks")
            return@withContext parseTrackArray(tracks)
        }
    }

    /**
     * Get user profile
     */
    suspend fun getCurrentUser(context: Context): SpotifyUser? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/me"
        makeGetRequest(url, token)?.let { parseUser(it) }
    }

    /**
     * Get new releases
     */
    suspend fun getNewReleases(context: Context, limit: Int = 20, offset: Int = 0, country: String = "US"): SpotifyPage<SpotifyAlbum>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/browse/new-releases?limit=$limit&offset=$offset&country=$country"
        makeGetRequest(url, token)?.let { json ->
            val albums = json.optJSONObject("albums")
            return@withContext parseAlbumPage(albums!!)
        }
    }

    /**
     * Get featured playlists
     */
    suspend fun getFeaturedPlaylists(context: Context, limit: Int = 20, offset: Int = 0, country: String = "US", locale: String = "en_US"): SpotifyPage<SpotifyPlaylist>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/browse/featured-playlists?limit=$limit&offset=$offset&country=$country&locale=$locale"
        makeGetRequest(url, token)?.let { json ->
            val playlists = json.optJSONObject("playlists")
            return@withContext parsePlaylistPage(playlists!!)
        }
    }

    /**
     * Get browse categories
     */
    suspend fun getCategories(context: Context, limit: Int = 20, offset: Int = 0, country: String = "US", locale: String = "en_US"): SpotifyPage<SpotifyCategory>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/browse/categories?limit=$limit&offset=$offset&country=$country&locale=$locale"
        makeGetRequest(url, token)?.let { json ->
            val categories = json.optJSONObject("categories")
            return@withContext parseCategoryPage(categories!!)
        }
    }

    /**
     * Get category playlists
     */
    suspend fun getCategoryPlaylists(context: Context, categoryId: String, limit: Int = 20, offset: Int = 0, country: String = "US"): SpotifyPage<SpotifyPlaylist>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/browse/categories/$categoryId/playlists?limit=$limit&offset=$offset&country=$country"
        makeGetRequest(url, token)?.let { json ->
            val playlists = json.optJSONObject("playlists")
            return@withContext parsePlaylistPage(playlists!!)
        }
    }

    /**
     * Get artist's albums
     */
    suspend fun getArtistAlbums(context: Context, artistId: String, limit: Int = 20, offset: Int = 0, includeGroups: String = "album,single,appears_on,compilation"): SpotifyPage<SpotifyAlbum>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val url = "$API_BASE/artists/$artistId/albums?limit=$limit&offset=$offset&include_groups=$includeGroups"
        makeGetRequest(url, token)?.let { json ->
            val albums = json.optJSONObject("albums")
            return@withContext parseAlbumPage(albums!!)
        }
    }

    /**
     * Get recommendations based on seed tracks/artists/genres
     */
    suspend fun getRecommendations(
        context: Context,
        seedTracks: List<String> = emptyList(),
        seedArtists: List<String> = emptyList(),
        seedGenres: List<String> = emptyList(),
        limit: Int = 20
    ): List<SpotifyTrack>? = withContext(Dispatchers.IO) {
        val token = HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: return@withContext null

        val params = mutableMapOf<String, String>()
        if (seedTracks.isNotEmpty()) params["seed_tracks"] = seedTracks.joinToString(",")
        if (seedArtists.isNotEmpty()) params["seed_artists"] = seedArtists.joinToString(",")
        if (seedGenres.isNotEmpty()) params["seed_genres"] = seedGenres.joinToString(",")
        params["limit"] = limit.toString()

        val url = "$API_BASE/recommendations?${params.map { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }.joinToString("&")}"
        makeGetRequest(url, token)?.let { json ->
            val tracks = json.optJSONArray("tracks")
            return@withContext parseTrackArray(tracks)
        }
    }

    /**
     * GraphQL query for complex operations
     */
    private suspend fun graphqlQuery(
        context: Context,
        operationName: String,
        variables: JSONObject
    ): JSONObject? = withContext(Dispatchers.IO) {
        val auth = SpotifyAuth(context)
        var token = auth.getAccessToken()
            ?: HybridSourceRegistry.ensureValidSpotifyWebToken(context)
            ?: run {
                lastApiError = "Spotify session missing \u2014 tap Re-login"
                return@withContext null
            }
        var clientToken = auth.getClientToken().orEmpty()
        var hash = dynamicHashes[operationName] ?: run {
            lastApiError = "Missing Pathfinder hash ($operationName)"
            return@withContext null
        }

        fun executeOnce(bearer: String, cToken: String, sha: String): Pair<Int, String> {
            val body = JSONObject().apply {
                put("variables", variables)
                put("operationName", operationName)
                put(
                    "extensions",
                    JSONObject().put(
                        "persistedQuery",
                        JSONObject().put("version", 1).put("sha256Hash", sha)
                    )
                )
            }
            val conn = URL(GRAPHQL_URL).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            SpotifyWebHeaders.applyGraphQLHeaders(conn, bearer, cToken)
            return try {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val text = if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
                code to text
            } finally {
                conn.disconnect()
            }
        }

        var (code, bodyText) = executeOnce(token, clientToken, hash)
        if (code == 401) {
            Log.w(TAG, "Pathfinder v2 $operationName returned 401; refreshing 3.6.0 session")
            val refreshed = auth.refreshSession()
            if (refreshed != null && refreshed.accessToken.isNotBlank()) {
                token = refreshed.accessToken
                clientToken = auth.getClientToken().orEmpty()
                val retry = executeOnce(token, clientToken, hash)
                code = retry.first
                bodyText = retry.second
            }
        }
        if (code == 400 || bodyText.contains("PersistedQueryNotFound", ignoreCase = true)) {
            Log.w(TAG, "PersistedQueryNotFound for $operationName; scraping open.spotify.com bundles")
            refreshHashesFromWebPlayer()
            val updated = dynamicHashes[operationName]
            if (!updated.isNullOrBlank() && updated != hash) {
                hash = updated
                val retry = executeOnce(token, clientToken, hash)
                code = retry.first
                bodyText = retry.second
            }
        }
        if (code !in 200..299 || bodyText.isBlank()) {
            Log.w(TAG, "GraphQL $operationName failed: $code - ${bodyText.take(300)}")
            lastApiError = if (code == 401) "Spotify session expired \u2014 tap Re-login" else "HTTP $code ($operationName)"
            return@withContext null
        }
        runCatching { JSONObject(bodyText) }.getOrNull()
    }

    private fun refreshHashesFromWebPlayer() {
        runCatching {
            val conn = URL("https://open.spotify.com/").openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 12_000
            SpotifyWebHeaders.applyHtmlHeaders(conn, null)
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val scriptUrls = Regex("""src=["'](https://open\.spotifycdn\.com/cdn/build/(?:web-player|xpui)[^"']+\.js)["']""")
                .findAll(html).map { it.groupValues[1] }.distinct().take(6).toList()
            val hashRegex = Regex(""""([a-zA-Z0-9_]+)","(?:query|mutation)","([0-9a-f]{64})"""")
            for (jsUrl in scriptUrls) {
                runCatching {
                    val jc = URL(jsUrl).openConnection() as HttpURLConnection
                    jc.connectTimeout = 10_000
                    jc.readTimeout = 15_000
                    SpotifyWebHeaders.applyBundleHeaders(jc)
                    if (jc.responseCode in 200..299) {
                        val js = jc.inputStream.bufferedReader().use { it.readText() }
                        hashRegex.findAll(js).forEach { m ->
                            val op = m.groupValues[1]
                            val sha = m.groupValues[2]
                            if (dynamicHashes.containsKey(op)) dynamicHashes[op] = sha
                        }
                    }
                    jc.disconnect()
                }
            }
        }
    }

    private fun parsePathfinderImages(obj: JSONObject?): List<SpotifyImage> {
        val sources = obj?.optJSONArray("sources") ?: return emptyList()
        return (0 until sources.length()).mapNotNull { i ->
            val s = sources.optJSONObject(i) ?: return@mapNotNull null
            val u = s.optString("url").trim()
            if (u.isBlank()) null else SpotifyImage(u, s.optInt("width"), s.optInt("height"))
        }.sortedByDescending { it.width }
    }

    private fun parsePathfinderTrack(data: JSONObject?, fallbackUri: String = ""): SpotifyTrack? {
        if (data == null) return null
        val name = data.optString("name").ifBlank { data.optString("title") }.trim()
        if (name.isBlank()) return null
        val uri = data.optString("uri").ifBlank { data.optString("_uri") }.ifBlank { fallbackUri }.trim()
        val id = data.optString("id").ifBlank { uri.substringAfterLast(":") }.trim()
        if (id.isBlank()) return null
        val artistItems = data.optJSONObject("artists")?.optJSONArray("items")
            ?: data.optJSONObject("firstArtist")?.optJSONArray("items")
        val artists = if (artistItems != null) {
            (0 until artistItems.length()).mapNotNull { i ->
                val a = artistItems.optJSONObject(i) ?: return@mapNotNull null
                val aUri = a.optString("uri").ifBlank { a.optString("_uri") }
                val aName = a.optJSONObject("profile")?.optString("name").orEmpty().ifBlank { a.optString("name") }.trim()
                if (aName.isBlank()) null else SpotifyArtist(id = aUri.substringAfterLast(":"), uri = aUri, name = aName)
            }
        } else emptyList()
        val albumObj = data.optJSONObject("albumOfTrack")
        val albumImages = parsePathfinderImages(albumObj?.optJSONObject("coverArt"))
        val albumUri = albumObj?.optString("uri").orEmpty()
        val album = albumObj?.let {
            SpotifyAlbum(id = albumUri.substringAfterLast(":"), uri = albumUri, name = it.optString("name"), artists = artists, images = albumImages)
        }
        val durMs = data.optJSONObject("duration")?.optLong("totalMilliseconds", 0L)?.takeIf { it > 0L }
            ?: data.optJSONObject("trackDuration")?.optLong("totalMilliseconds", 0L)?.takeIf { it > 0L }
            ?: data.optLong("duration_ms", 0L)
        val explicit = data.optJSONObject("contentRating")?.optString("label") == "EXPLICIT"
        return SpotifyTrack(id = id, uri = uri.ifBlank { "spotify:track:$id" }, name = name, artists = artists, album = album, durationMs = durMs, explicit = explicit)
    }

    private fun parsePathfinderLibraryTracks(items: JSONArray?): List<SpotifyTrack> {
        if (items == null) return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val wrapper = items.optJSONObject(i) ?: return@mapNotNull null
            val tw = wrapper.optJSONObject("track") ?: wrapper.optJSONObject("itemV2") ?: wrapper.optJSONObject("item")
            val fallbackUri = tw?.optString("_uri").orEmpty().ifBlank { tw?.optString("uri").orEmpty() }.ifBlank { wrapper.optString("uri") }
            val data = tw?.optJSONObject("data") ?: tw ?: wrapper.optJSONObject("data") ?: wrapper
            parsePathfinderTrack(data, fallbackUri)
        }
    }

    private fun parsePathfinderPlaylistTracks(items: JSONArray?): List<SpotifyTrack> {
        if (items == null) return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val wrapper = items.optJSONObject(i) ?: return@mapNotNull null
            val iw = wrapper.optJSONObject("itemV2") ?: wrapper.optJSONObject("item") ?: wrapper.optJSONObject("track")
            val fallbackUri = iw?.optString("_uri").orEmpty().ifBlank { iw?.optString("uri").orEmpty() }
            val data = iw?.optJSONObject("data") ?: iw ?: return@mapNotNull null
            parsePathfinderTrack(data, fallbackUri)
        }
    }

    private fun parsePathfinderLibraryPlaylists(items: JSONArray?): List<SpotifyPlaylist> {
        if (items == null) return emptyList()
        val out = mutableListOf<SpotifyPlaylist>()
        for (i in 0 until items.length()) {
            val itemObj = items.optJSONObject(i) ?: continue
            val iw = itemObj.optJSONObject("item")
            val data = iw?.optJSONObject("data") ?: itemObj.optJSONObject("data") ?: itemObj
            val uri = data.optString("uri").ifBlank { data.optString("_uri") }.ifBlank { iw?.optString("_uri").orEmpty() }.ifBlank { itemObj.optString("_uri") }
            if (!uri.contains("playlist") && data.optString("__typename") != "Playlist") continue
            val id = uri.substringAfterLast(":")
            val name = data.optString("name").ifBlank { data.optString("title") }
            if (id.isBlank() || name.isBlank()) continue
            val images = parsePathfinderImages(data.optJSONObject("images")?.optJSONArray("items")?.optJSONObject(0))
            val ownerName = data.optJSONObject("ownerV2")?.optJSONObject("data")?.optString("name").orEmpty()
            val resolvedCount = listOf(
                data.optJSONObject("content")?.optInt("totalCount", 0) ?: 0,
                data.optJSONObject("tracks")?.optInt("totalCount", 0) ?: 0,
                data.optJSONObject("tracks")?.optInt("total", 0) ?: 0,
                data.optInt("totalCount", 0),
                data.optInt("numberOfItems", 0)
            ).firstOrNull { it > 0 } ?: 0
            out += SpotifyPlaylist(id = id, uri = uri, name = name, description = data.optString("description"), images = images, trackCount = resolvedCount, owner = if (ownerName.isNotBlank()) SpotifyUser("", "", ownerName) else null, isPublic = true)
        }
        return out
    }

    private fun parsePathfinderLibraryAlbums(items: JSONArray?): List<SpotifyAlbum> {
        if (items == null) return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val iw = items.optJSONObject(i)?.optJSONObject("item")
            val data = iw?.optJSONObject("data") ?: return@mapNotNull null
            val uri = data.optString("uri").ifBlank { iw.optString("_uri") }
            val id = uri.substringAfterLast(":")
            val name = data.optString("name")
            if (id.isBlank() || name.isBlank()) null else SpotifyAlbum(id = id, uri = uri, name = name, images = parsePathfinderImages(data.optJSONObject("coverArt")))
        }
    }

    private fun parsePathfinderLibraryArtists(items: JSONArray?): List<SpotifyArtist> {
        if (items == null) return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val iw = items.optJSONObject(i)?.optJSONObject("item")
            val data = iw?.optJSONObject("data") ?: return@mapNotNull null
            val uri = data.optString("uri").ifBlank { iw.optString("_uri") }
            val id = uri.substringAfterLast(":")
            val name = data.optJSONObject("profile")?.optString("name").orEmpty().ifBlank { data.optString("name") }
            if (id.isBlank() || name.isBlank()) null else SpotifyArtist(id = id, uri = uri, name = name)
        }
    }

    private fun parsePathfinderSearch(searchV2: JSONObject, limit: Int, offset: Int): SpotifySearchResult {
        val trackItems = searchV2.optJSONObject("tracksV2")?.optJSONArray("items")
        val tracks = if (trackItems != null) {
            (0 until trackItems.length()).mapNotNull { i -> parsePathfinderTrack(trackItems.optJSONObject(i)?.optJSONObject("item")?.optJSONObject("data")) }
        } else emptyList()
        val playlistItems = searchV2.optJSONObject("playlists")?.optJSONArray("items")
        val playlists = if (playlistItems != null) {
            (0 until playlistItems.length()).mapNotNull { i ->
                val data = playlistItems.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
                val uri = data.optString("uri")
                val id = uri.substringAfterLast(":")
                val name = data.optString("name")
                if (id.isBlank() || name.isBlank()) null else SpotifyPlaylist(id = id, uri = uri, name = name, description = data.optString("description"), images = parsePathfinderImages(data.optJSONObject("images")?.optJSONArray("items")?.optJSONObject(0)), isPublic = true)
            }
        } else emptyList()
        return SpotifySearchResult(
            tracks = SpotifyPage(tracks, tracks.size, limit, offset, null, null),
            playlists = SpotifyPage(playlists, playlists.size, limit, offset, null, null)
        )
    }

    private fun makeGetRequest(url: String, token: String): JSONObject? {
        var backoffMs = 800L
        for (attempt in 0..3) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 12000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Accept-Language", java.util.Locale.getDefault().toLanguageTag())
                    setRequestProperty("App-Platform", "WebPlayer")
                    setRequestProperty("Origin", "https://open.spotify.com")
                    setRequestProperty("Referer", "https://open.spotify.com/")
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                    )
                }
                val responseCode = conn.responseCode
                if (responseCode == 429 || responseCode in 500..599) {
                    val retryAfterSec = conn.getHeaderField("Retry-After")?.toLongOrNull()
                    val waitMs = (retryAfterSec?.times(1000L) ?: backoffMs).coerceIn(500L, 15_000L)
                    Log.w(TAG, "Spotify API $responseCode on $url; backing off ${waitMs}ms (attempt=${attempt + 1})")
                    conn.disconnect()
                    Thread.sleep(waitMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(8000L)
                    continue
                }
                val responseText = if (responseCode in 200..299) {
                    conn.inputStream.bufferedReader().readText()
                } else {
                    conn.errorStream?.bufferedReader()?.readText() ?: ""
                }
                Log.d(TAG, "Spotify API GET $url -> $responseCode")
                if (responseCode !in 200..299) {
                    Log.w(TAG, "GET $url failed: $responseCode - ${responseText.take(500)}")
                    return null
                }
                return JSONObject(responseText)
            } catch (e: Exception) {
                Log.w(TAG, "GET $url attempt=${attempt + 1} error: ${e.message}")
                if (attempt < 3) {
                    runCatching { Thread.sleep(backoffMs) }
                    backoffMs = (backoffMs * 2).coerceAtMost(8000L)
                }
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        return null
    }

    // Parsing functions
    private fun parseSearchResult(json: JSONObject): SpotifySearchResult {
        return SpotifySearchResult(
            tracks = json.optJSONObject("tracks")?.let { parseTrackPage(it) },
            artists = json.optJSONObject("artists")?.let { parseArtistPage(it) },
            albums = json.optJSONObject("albums")?.let { parseAlbumPage(it) },
            playlists = json.optJSONObject("playlists")?.let { parsePlaylistPage(it) }
        )
    }

    private fun parseTrackPage(json: JSONObject): SpotifyPage<SpotifyTrack> {
        return SpotifyPage(
            items = parseTrackArray(json.optJSONArray("items")) ?: emptyList(),
            total = json.optInt("total"),
            limit = json.optInt("limit"),
            offset = json.optInt("offset"),
            next = json.optString("next").takeIf { it.isNotBlank() },
            previous = json.optString("previous").takeIf { it.isNotBlank() }
        )
    }

    private fun parseArtistPage(json: JSONObject): SpotifyPage<SpotifyArtist> {
        return SpotifyPage(
            items = parseArtistArray(json.optJSONArray("items")) ?: emptyList(),
            total = json.optInt("total"),
            limit = json.optInt("limit"),
            offset = json.optInt("offset"),
            next = json.optString("next").takeIf { it.isNotBlank() },
            previous = json.optString("previous").takeIf { it.isNotBlank() }
        )
    }

    private fun parseAlbumPage(json: JSONObject): SpotifyPage<SpotifyAlbum> {
        return SpotifyPage(
            items = parseAlbumArray(json.optJSONArray("items")) ?: emptyList(),
            total = json.optInt("total"),
            limit = json.optInt("limit"),
            offset = json.optInt("offset"),
            next = json.optString("next").takeIf { it.isNotBlank() },
            previous = json.optString("previous").takeIf { it.isNotBlank() }
        )
    }

    private fun parsePlaylistPage(json: JSONObject): SpotifyPage<SpotifyPlaylist> {
        return SpotifyPage(
            items = parsePlaylistArray(json.optJSONArray("items")) ?: emptyList(),
            total = json.optInt("total"),
            limit = json.optInt("limit"),
            offset = json.optInt("offset"),
            next = json.optString("next").takeIf { it.isNotBlank() },
            previous = json.optString("previous").takeIf { it.isNotBlank() }
        )
    }

    private fun parseTrackArray(json: JSONArray?): List<SpotifyTrack>? {
        return json?.let { (0 until it.length()).mapNotNull { index -> parseTrack(it.optJSONObject(index)) } }
    }

    private fun parseTrack(json: JSONObject?): SpotifyTrack? {
        return json?.let {
            SpotifyTrack(
                id = it.optString("id"),
                uri = it.optString("uri"),
                name = it.optString("name"),
                artists = parseArtistArray(it.optJSONArray("artists")) ?: emptyList(),
                album = parseAlbum(it.optJSONObject("album")),
                durationMs = it.optLong("duration_ms"),
                explicit = it.optBoolean("explicit"),
                popularity = it.optInt("popularity"),
                previewUrl = it.optString("preview_url").takeIf { it.isNotBlank() },
                externalUrls = parseExternalUrls(it.optJSONObject("external_urls")),
                images = parseImages(it.optJSONArray("images")),
                isPlayable = it.optBoolean("is_playable", true),
                trackNumber = it.optInt("track_number"),
                discNumber = it.optInt("disc_number")
            )
        }
    }

    private fun parseSavedTrackArray(json: JSONArray?): List<SpotifyTrack>? {
        return json?.let { (0 until it.length()).mapNotNull { index ->
            it.optJSONObject(index)?.optJSONObject("track")?.let { parseTrack(it) }
        } }
    }

    private fun parseSavedAlbumArray(json: JSONArray?): List<SpotifyAlbum>? {
        return json?.let { (0 until it.length()).mapNotNull { index ->
            it.optJSONObject(index)?.optJSONObject("album")?.let { parseAlbum(it) }
        } }
    }

    private fun parsePlaylistTrackArray(json: JSONArray?): List<SpotifyTrack>? {
        return json?.let { (0 until it.length()).mapNotNull { index ->
            it.optJSONObject(index)?.optJSONObject("track")?.let { parseTrack(it) }
        } }
    }

    private fun parseArtistArray(json: JSONArray?): List<SpotifyArtist>? {
        return json?.let { (0 until it.length()).mapNotNull { index -> parseArtist(it.optJSONObject(index)) } }
    }

    private fun parseArtist(json: JSONObject?): SpotifyArtist? {
        return json?.let {
            val genresArray = it.optJSONArray("genres")
            val genres = if (genresArray != null) {
                (0 until genresArray.length()).mapNotNull { index -> genresArray.optString(index).takeIf { it.isNotBlank() } }
            } else {
                emptyList<String>()
            }
            SpotifyArtist(
                id = it.optString("id"),
                uri = it.optString("uri"),
                name = it.optString("name"),
                images = parseImages(it.optJSONArray("images")),
                externalUrls = parseExternalUrls(it.optJSONObject("external_urls")),
                followers = it.optJSONObject("followers")?.optLong("total", 0) ?: 0,
                genres = genres,
                popularity = it.optInt("popularity")
            )
        }
    }

    private fun parseAlbumArray(json: JSONArray?): List<SpotifyAlbum>? {
        return json?.let { (0 until it.length()).mapNotNull { index -> parseAlbum(it.optJSONObject(index)) } }
    }

    private fun parseAlbum(json: JSONObject?): SpotifyAlbum? {
        return json?.let {
            SpotifyAlbum(
                id = it.optString("id"),
                uri = it.optString("uri"),
                name = it.optString("name"),
                artists = parseArtistArray(it.optJSONArray("artists")) ?: emptyList(),
                images = parseImages(it.optJSONArray("images")),
                externalUrls = parseExternalUrls(it.optJSONObject("external_urls")),
                releaseDate = it.optString("release_date"),
                releaseDatePrecision = it.optString("release_date_precision"),
                totalTracks = it.optInt("total_tracks"),
                albumType = it.optString("album_type")
            )
        }
    }

    private fun parsePlaylistArray(json: JSONArray?): List<SpotifyPlaylist>? {
        return json?.let { (0 until it.length()).mapNotNull { index -> parsePlaylist(it.optJSONObject(index)) } }
    }

    private fun parsePlaylist(json: JSONObject?): SpotifyPlaylist? {
        return json?.let {
            SpotifyPlaylist(
                id = it.optString("id"),
                uri = it.optString("uri"),
                name = it.optString("name"),
                description = it.optString("description"),
                images = parseImages(it.optJSONArray("images")),
                externalUrls = parseExternalUrls(it.optJSONObject("external_urls")),
                trackCount = it.optJSONObject("tracks")?.optInt("total", 0) ?: 0,
                owner = parseUser(it.optJSONObject("owner")),
                isPublic = it.optBoolean("public"),
                isCollaborative = it.optBoolean("collaborative")
            )
        }
    }

    private fun parseUser(json: JSONObject?): SpotifyUser? {
        return json?.let {
            SpotifyUser(
                id = it.optString("id"),
                uri = it.optString("uri"),
                displayName = it.optString("display_name"),
                images = parseImages(it.optJSONArray("images")),
                externalUrls = parseExternalUrls(it.optJSONObject("external_urls")),
                followers = it.optJSONObject("followers")?.optLong("total", 0) ?: 0
            )
        }
    }

    private fun parseExternalUrls(json: JSONObject?): Map<String, String> {
        return json?.keys()?.asSequence()
            ?.mapNotNull { key -> json.optString(key).takeIf { it.isNotBlank() }?.let { key to it } }
            ?.toMap() ?: emptyMap()
    }

    private fun parseImages(json: JSONArray?): List<SpotifyImage> {
        return json?.let { (0 until it.length()).mapNotNull { index -> parseImage(it.optJSONObject(index)) } } ?: emptyList()
    }

    private fun parseImage(json: JSONObject?): SpotifyImage? {
        return json?.let {
            SpotifyImage(
                url = it.optString("url"),
                width = it.optInt("width"),
                height = it.optInt("height")
            )
        }
    }

    private fun parseCategoryPage(json: JSONObject): SpotifyPage<SpotifyCategory> {
        return SpotifyPage(
            items = parseCategoryArray(json.optJSONArray("items")) ?: emptyList(),
            total = json.optInt("total"),
            limit = json.optInt("limit"),
            offset = json.optInt("offset"),
            next = json.optString("next").takeIf { it.isNotBlank() },
            previous = json.optString("previous").takeIf { it.isNotBlank() }
        )
    }

    private fun parseCategoryArray(json: JSONArray?): List<SpotifyCategory>? {
        return json?.let { (0 until it.length()).mapNotNull { index -> parseCategory(it.optJSONObject(index)) } }
    }

    private fun parseCategory(json: JSONObject?): SpotifyCategory? {
        return json?.let {
            SpotifyCategory(
                id = it.optString("id"),
                name = it.optString("name"),
                icons = parseImages(it.optJSONArray("icons")),
                href = it.optString("href")
            )
        }
    }
}

// REST API response models
data class SpotifySearchResult(
    val tracks: SpotifyPage<SpotifyTrack>? = null,
    val artists: SpotifyPage<SpotifyArtist>? = null,
    val albums: SpotifyPage<SpotifyAlbum>? = null,
    val playlists: SpotifyPage<SpotifyPlaylist>? = null
)