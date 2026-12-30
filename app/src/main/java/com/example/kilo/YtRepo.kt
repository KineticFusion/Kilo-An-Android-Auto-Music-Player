package com.example.kilo

import android.util.Log
import android.webkit.CookieManager
import com.example.kilo.companion.SongItemClean
import com.example.kilo.models.HomeShelf
import com.example.kilo.models.ArtistItem
import com.example.kilo.models.HomeShelfOption
import com.example.kilo.streaming.StreamInfo
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfo as NPStreamInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class HomeCatalogFetch(val shelves: List<HomeShelf>, val complete: Boolean)

object YtRepo {
    private const val TAG = "YtRepo"
    private const val ORIGIN = "https://music.youtube.com"
    private const val WEB_REMIX_VERSION = "1.20250310.01.00"
    private const val SONGS_FILTER = "EgWKAQIIAWoMEA4QChADEAQQCRAF"
    private const val ARTISTS_FILTER = "EgWKAQIgAWoMEA4QChADEAQQCRAF"
    private const val COMMUNITY_PLAYLISTS_FILTER = "Eg-KAQwIABA"
    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    @Volatile
    var userAuthCookie: String = ""

    /** Real parsed play/view counts keyed by videoId for popularity-ranked search. */
    val viewCountsByVideoId = ConcurrentHashMap<String, Long>()

    private fun parseCompactCount(raw: String): Long? {
        val m = Regex("([0-9]+(?:[.,][0-9]+)?)\\s*([KMBkmb])?\\s*(?:views?|plays?)", RegexOption.IGNORE_CASE).find(raw)
            ?: return null
        val numStr = m.groupValues[1].replace(",", "")
        val base = numStr.toDoubleOrNull() ?: return null
        val mult = when (m.groupValues[2].uppercase(Locale.ROOT)) {
            "B" -> 1_000_000_000.0
            "M" -> 1_000_000.0
            "K" -> 1_000.0
            else -> 1.0
        }
        return (base * mult).toLong().takeIf { it > 0L }
    }

    @Volatile
    private var regionOverride: String = "AUTO"

    fun setRegionCode(code: String) {
        regionOverride = code.uppercase().takeIf { it == "AUTO" || it.matches(Regex("[A-Z]{2}")) } ?: "AUTO"
    }

    private fun regionCode(): String = regionOverride.takeUnless { it == "AUTO" }
        ?: Locale.getDefault().country.uppercase().takeIf { it.matches(Regex("[A-Z]{2}")) }
        ?: "US"

    val paletteColors = listOf(
        0xFFFF7043.toLong(), 0xFFAB47BC.toLong(), 0xFF26A69A.toLong(), 0xFF42A5F5.toLong(), 0xFFFFCA28.toLong()
    )

    private class StreamClient(
        val name: String,
        val version: String,
        val userAgent: String,
        val clientId: String,
        val extra: Map<String, Any>
    )

    private val streamClients = listOf(
        StreamClient(
            "VISIONOS", "1.0.0",
            "com.google.visionos.youtube/1.0.0 (VisionPro; U; CPU visionOS 2_0 like Mac OS X;)",
            "101",
            mapOf(
                "deviceMake" to "Apple", "deviceModel" to "VisionPro", "osName" to "visionOS",
                "osVersion" to "2.0"
            )
        ),
        StreamClient(
            "ANDROID_VR", "1.65.10",
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            "28",
            mapOf(
                "deviceMake" to "Oculus", "deviceModel" to "Quest 3", "osName" to "Android",
                "osVersion" to "12L", "androidSdkVersion" to 32
            )
        ),
        StreamClient(
            "WEB_REMIX", WEB_REMIX_VERSION,
            WEB_UA,
            "67",
            emptyMap()
        )
    )

    /** A bounded race for the fast player clients; never serially waits on slow/dead clients. */
    private val legacyStreamPool = Executors.newFixedThreadPool(4) { task ->
        Thread(task, "kilo-legacy-stream").apply { isDaemon = true }
    }

    private val streamUrlCache = ConcurrentHashMap<String, StreamInfo>()
    private val inFlightStreams = ConcurrentHashMap<String, CompletableFuture<StreamInfo?>>()
    private val sharedWarmupClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 32; maxRequestsPerHost = 12 })
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
    }

    fun prewarmPlaybackConnections() {
        listOf(
            "https://music.youtube.com/generate_204",
            "https://www.youtube.com/generate_204"
        ).forEach { target ->
            runCatching {
                val req = Request.Builder().url(target).head().header("User-Agent", WEB_UA).build()
                sharedWarmupClient.newCall(req).execute().close()
            }
        }
    }

    fun prefetchStreamUrl(videoId: String): StreamInfo? {
        if (videoId.isBlank()) return null
        return fetchStream(videoId)
    }

    fun invalidateStream(videoId: String) {
        if (videoId.isBlank()) return
        streamUrlCache.remove(videoId)
    }

    init {
        try {
            NewPipe.init(
                NewPipeDownloader(
                    OkHttpClient.Builder()
                        .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 32; maxRequestsPerHost = 12 })
                        // Tight interactive timeouts + higher host concurrency prevent 60s Home stalls.
                        .connectTimeout(4, TimeUnit.SECONDS)
                        .readTimeout(6, TimeUnit.SECONDS)
                        .callTimeout(8, TimeUnit.SECONDS)
                        .build()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "NewPipe init failed", e)
        }
    }

    /** Touching the repository runs its existing NewPipe initialization before cold playback. */
    fun warmUp() {
        Log.i(TAG, "resolverInitialized")
    }

    fun refreshCookieFromWebView() {
        try {
            val cookies = CookieManager.getInstance().getCookie(ORIGIN) ?: ""
            if (cookies.isNotEmpty()) {
                userAuthCookie = cookies
            }
        } catch (e: Exception) {
            Log.e(TAG, "refreshCookieFromWebView failed", e)
        }
    }

    private fun buildSapisidAuthorizationHeader(cookies: String): String? {
        val sapisid = Regex("(?:^|;\\s*)SAPISID=([^;]+)").find(cookies)?.groupValues?.get(1)
            ?: Regex("__Secure-3PAPISID=([^;]+)").find(cookies)?.groupValues?.get(1)
            ?: return null
        val ts = System.currentTimeMillis() / 1000
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest("$ts $sapisid $ORIGIN".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$sha1"
    }

    private fun ytMusicPost(endpoint: String, body: JSONObject, extraQuery: String = ""): JSONObject? {
        return try {
            val conn = (URL("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false$extraQuery")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Origin", ORIGIN)
                setRequestProperty("Referer", "$ORIGIN/")
                setRequestProperty("X-Origin", ORIGIN)
                val language = Locale.getDefault().language.takeIf { it.matches(Regex("[a-zA-Z]{2,3}")) } ?: "en"
                setRequestProperty("Accept-Language", "$language-${regionCode()},$language;q=0.9")
                setRequestProperty("User-Agent", WEB_UA)
                if (userAuthCookie.isNotEmpty()) {
                    setRequestProperty("Cookie", userAuthCookie)
                    setRequestProperty("X-Goog-AuthUser", "0")
                    buildSapisidAuthorizationHeader(userAuthCookie)?.let { setRequestProperty("Authorization", it) }
                } else {
                    setRequestProperty("Cookie", "SOCS=CAI")
                }
            }
            val language = Locale.getDefault().language.takeIf { it.matches(Regex("[a-zA-Z]{2,3}")) } ?: "en"
            val region = regionCode()
            body.put("context", JSONObject().put("client", JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_VERSION)
                put("hl", language)
                put("gl", region)
            }))
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) {
                Log.e(TAG, "$endpoint HTTP $code: ${text.take(300)}")
                null
            } else JSONObject(text)
        } catch (e: Exception) {
            Log.e(TAG, "$endpoint failed", e)
            null
        }
    }

    fun searchSongs(query: String): List<SongItemClean> {
        var json = ytMusicPost("search", JSONObject().put("query", query).put("params", SONGS_FILTER))
        var songs = json?.let { parseSongs(it) }.orEmpty()
        if (songs.isEmpty()) {
            json = ytMusicPost("search", JSONObject().put("query", query))
            songs = json?.let { parseSongs(it) }.orEmpty()
        }
        return songs
    }

    fun searchArtists(query: String): List<ArtistItem> {
        if (query.isBlank()) return emptyList()
        val filtered = ytMusicPost("search", JSONObject().put("query", query).put("params", ARTISTS_FILTER))
        val candidates = filtered?.let(::parseArtists).orEmpty()
        if (candidates.isNotEmpty()) return candidates
        val fallback = ytMusicPost("search", JSONObject().put("query", query)) ?: return emptyList()
        return parseArtists(fallback).filter { it.subtitle.contains("artist", ignoreCase = true) }
    }

    private fun parseArtists(json: JSONObject): List<ArtistItem> {
        val rows = mutableListOf<JSONObject>()
        collect(json, "musicTwoRowItemRenderer", rows)
        collect(json, "musicResponsiveListItemRenderer", rows)
        return rows.mapNotNull { row ->
            val title = runsText(row.optJSONObject("title")).firstOrNull()
                ?: row.optJSONArray("flexColumns")?.optJSONObject(0)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
                    ?.let { runsText(it).firstOrNull() }
                ?: return@mapNotNull null
            val browseId = row.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
                ?.optString("browseId").orEmpty().ifBlank {
                    row.optJSONObject("navigationItemRenderer")?.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                }
            if (browseId.isBlank()) return@mapNotNull null
            val subtitle = runsText(row.optJSONObject("subtitle")).joinToString("").ifBlank {
                row.optJSONArray("flexColumns")?.optJSONObject(1)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
                    ?.let { runsText(it).joinToString("") }.orEmpty()
            }
            val thumbnail = row.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail") ?: row.optJSONObject("thumbnail")
            if (subtitle.isNotBlank() && !subtitle.contains("artist", ignoreCase = true)) return@mapNotNull null
            ArtistItem(browseId, title, subtitle, bestThumb(thumbnail))
        }.distinctBy { it.id }.take(20)
    }

    fun fetchArtistCatalog(artist: ArtistItem): Triple<ArtistItem, List<SongItemClean>, List<SongItemClean>> {
        val json = ytMusicPost("browse", JSONObject().put("browseId", artist.id)) ?: return Triple(artist, emptyList(), emptyList())
        val refreshedArtist = run {
            val headers = mutableListOf<JSONObject>()
            collect(json, "musicImmersiveHeaderRenderer", headers)
            collect(json, "musicVisualHeaderRenderer", headers)
            val header = headers.firstOrNull()
            val name = runsText(header?.optJSONObject("title")).firstOrNull().orEmpty().ifBlank { artist.name }
            val thumbnail = header?.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
            artist.copy(name = name, coverUrl = bestThumb(thumbnail).ifBlank { artist.coverUrl })
        }

        val albumShelves = mutableListOf<JSONObject>()
        collect(json, "musicCarouselShelfRenderer", albumShelves)
        val albums = albumShelves.flatMapIndexed { shelfIndex, shelf ->
            val header = runsText(shelf.optJSONObject("header")
                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")?.optJSONObject("title"))
                .firstOrNull().orEmpty()
            if (!header.contains(Regex("album|single|discography|release", RegexOption.IGNORE_CASE))) emptyList()
            else shelf.optJSONArray("contents")?.let { contents ->
                (0 until contents.length()).mapNotNull { index ->
                    contents.optJSONObject(index)?.optJSONObject("musicTwoRowItemRenderer")?.let { parseTwoRowItem(it, shelfIndex + index) }
                }
            }.orEmpty()
        }.filter { it.albumBrowseId.isNotBlank() }.distinctBy { it.albumBrowseId }

        val musicShelves = mutableListOf<JSONObject>()
        collect(json, "musicShelfRenderer", musicShelves)
        val songs = musicShelves.flatMapIndexed { shelfIndex, shelf ->
            val contents = shelf.optJSONArray("contents") ?: return@flatMapIndexed emptyList()
            (0 until contents.length()).mapNotNull { index ->
                val row = contents.optJSONObject(index)?.optJSONObject("musicResponsiveListItemRenderer")
                    ?: return@mapNotNull null
                parseResponsiveItem(row, shelfIndex + index)?.let { song ->
                    song.copy(artist = song.artist.takeUnless { it == "Unknown" }.orEmpty().ifBlank { refreshedArtist.name })
                }
            }
        }.distinctBy { it.videoId }
        return Triple(refreshedArtist, albums, songs)
    }

    fun fetchAlbumTracks(browseId: String, artistName: String): List<SongItemClean> {
        val json = ytMusicPost("browse", JSONObject().put("browseId", browseId)) ?: return emptyList()
        val rows = mutableListOf<JSONObject>()
        collect(json, "musicResponsiveListItemRenderer", rows)
        return rows.mapIndexedNotNull { index, row ->
            parseResponsiveItem(row, index)?.let { song ->
                song.copy(artist = song.artist.takeUnless { it == "Unknown" }.orEmpty().ifBlank { artistName })
            }
        }.distinctBy { it.videoId }
    }

    fun searchCommunityPlaylists(query: String): List<SongItemClean> {
        if (query.isBlank()) return emptyList()
        val filtered = ytMusicPost(
            "search",
            JSONObject().put("query", query).put("params", COMMUNITY_PLAYLISTS_FILTER)
        )
        val filteredResults = filtered?.let(::parseCommunityPlaylistResults).orEmpty()
        if (filteredResults.isNotEmpty()) return filteredResults
        val fallback = ytMusicPost("search", JSONObject().put("query", query)) ?: return emptyList()
        return parseCommunityPlaylistResults(fallback)
    }

    /** Searches regular public YouTube playlists, separately from YouTube Music community playlists. */
    fun searchYouTubePlaylists(query: String): List<SongItemClean> {
        if (query.isBlank()) return emptyList()
        return runCatching {
            val service = ServiceList.YouTube
            val handler = service.searchQHFactory.fromQuery(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS),
                null
            )
            SearchInfo.getInfo(service, handler).relatedItems
                .filterIsInstance<PlaylistInfoItem>()
                .mapIndexedNotNull { index, item ->
                    val playlistId = Regex("[?&]list=([^&]+)").find(item.url)
                        ?.groupValues?.getOrNull(1)
                        ?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{10,}")) }
                        ?: return@mapIndexedNotNull null
                    val artwork = item.thumbnails.maxByOrNull { it.width.toLong() * it.height }?.url.orEmpty()
                    SongItemClean(
                        id = "yt_playlist_$playlistId",
                        playlistId = playlistId,
                        title = item.name,
                        artist = item.uploaderName.orEmpty().ifBlank { "YouTube" },
                        album = "YouTube playlist",
                        coverUrl = artwork,
                        themeColor = paletteColors[index % paletteColors.size]
                    )
                }
                .distinctBy { it.playlistId }
                .take(20)
        }.onFailure { Log.w(TAG, "YouTube playlist search failed", it) }
            .getOrDefault(emptyList())
    }

    private fun parseCommunityPlaylistResults(json: JSONObject): List<SongItemClean> {
        val twoRowItems = mutableListOf<JSONObject>()
        collect(json, "musicTwoRowItemRenderer", twoRowItems)
        val results = twoRowItems.mapIndexedNotNull { index, row -> parseCommunityPlaylist(row, index) }
        if (results.isNotEmpty()) return results.distinctBy { it.playlistId }

        // Some search responses use compact list renderers for playlists.
        val listItems = mutableListOf<JSONObject>()
        collect(json, "musicResponsiveListItemRenderer", listItems)
        return listItems.mapIndexedNotNull { index, row -> parseCommunityPlaylist(row, index) }
            .distinctBy { it.playlistId }
    }

    private fun parseCommunityPlaylist(row: JSONObject, index: Int): SongItemClean? {
        val flex = row.optJSONArray("flexColumns")
        fun columnText(index: Int): String {
            val text = flex?.optJSONObject(index)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
            return text?.optString("simpleText")?.takeIf(String::isNotBlank)
                ?: runsText(text).joinToString("")
        }
        val titleNode = row.optJSONObject("title")
        val title = titleNode?.optString("simpleText")?.takeIf(String::isNotBlank)
            ?: runsText(titleNode).joinToString("").takeIf(String::isNotBlank)
            ?: columnText(0).takeIf(String::isNotBlank)
            ?: return null

        val navigation = row.optJSONObject("navigationEndpoint")
        val playNavigation = row.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
        val playlistId = sequenceOf(
            navigation?.optJSONObject("watchEndpoint")?.optString("playlistId"),
            navigation?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId"),
            navigation?.optJSONObject("browseEndpoint")?.optString("browseId"),
            playNavigation?.optJSONObject("watchEndpoint")?.optString("playlistId"),
            playNavigation?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId"),
            row.optJSONObject("playlistItemData")?.optString("playlistId")
        ).filterNotNull().firstOrNull { it.isNotBlank() && it != "null" }
            ?.removePrefix("VL")
            ?.takeIf { it.startsWith("PL") || it.startsWith("OLAK5uy_") || it.startsWith("RD") }
            ?: return null
        val subtitleNode = row.optJSONObject("subtitle")
        val subtitle = subtitleNode?.optString("simpleText")?.takeIf(String::isNotBlank)
            ?: runsText(subtitleNode).joinToString("").ifBlank { columnText(1) }
        val thumbnailContainer = row.optJSONObject("thumbnailRenderer")
            ?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")
            ?: row.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")
        val thumbnail = bestThumb(thumbnailContainer)
        return SongItemClean(
            id = "pl_$playlistId",
            playlistId = playlistId,
            title = title,
            artist = subtitle.ifBlank { "Community playlist" },
            album = "Community playlist",
            coverUrl = thumbnail,
            themeColor = paletteColors[index % paletteColors.size]
        )
    }

    fun fetchHome(): List<HomeShelf> {
        return fetchHomeCatalog().shelves
    }

    /** Curated YouTube Music Explore shelves, reduced to browseable playlist/mix entries. */
    fun fetchOfficialPlaylistShelves(maxPages: Int = 3): List<HomeShelf> {
        val shelves = mutableListOf<HomeShelf>()
        var json: JSONObject? = ytMusicPost("browse", JSONObject().put("browseId", "FEmusic_explore"))
        if (json == null) return emptyList()
        var page = 0
        while (json != null && page < maxPages.coerceIn(1, 8)) {
            parseShelves(json).forEach { shelf ->
                val playlists = shelf.songs.filter { it.playlistId.isNotBlank() }
                if (playlists.isNotEmpty()) {
                    shelves += HomeShelf(shelf.title, playlists.distinctBy { it.playlistId }, true)
                }
            }
            val continuations = mutableListOf<JSONObject>()
            collect(json, "nextContinuationData", continuations)
            val token = continuations.firstOrNull()?.optString("continuation").orEmpty()
            if (token.isBlank()) break
            val encoded = URLEncoder.encode(token, "UTF-8")
            json = ytMusicPost("browse", JSONObject(), "&ctoken=$encoded&continuation=$encoded&type=next")
            page++
        }
        return shelves.distinctBy { it.title to it.songs.map(SongItemClean::playlistId) }
    }

    /** Loads every continuation page exposed by the signed-in or public Music Home feed. */
    fun fetchHomeCatalog(maxPages: Int = 5): HomeCatalogFetch {
        val shelves = mutableListOf<HomeShelf>()
        var json = ytMusicPost("browse", JSONObject().put("browseId", "FEmusic_home"))
        if (json == null) return HomeCatalogFetch(emptyList(), false)
        var pages = 0
        var complete = false
        while (json != null && pages < maxPages.coerceIn(1, 30)) {
            shelves += parseShelves(json)
            val tokens = mutableListOf<JSONObject>()
            collect(json, "nextContinuationData", tokens)
            val token = tokens.firstOrNull()?.optString("continuation").orEmpty()
            if (token.isEmpty()) { complete = true; break }
            val enc = URLEncoder.encode(token, "UTF-8")
            json = ytMusicPost("browse", JSONObject(), "&ctoken=$enc&continuation=$enc&type=next")
            pages++
        }
        return HomeCatalogFetch(shelves.distinctBy { it.title to it.songs.map(SongItemClean::id) }, complete)
    }

    /**
     * Fetches YouTube Music's own personalized mixes (Mixed for you, Supermix, Discover Mix,
     * New Release Mix, Replay Mix, Mood Mixes) from FEmusic_home + FEmusic_explore fallback.
     */
    fun fetchYoutubeMixes(): List<HomeShelf> {
        val home = fetchHomeCatalog(maxPages = 4).shelves
        val mixShelves = home.filter { shelf ->
            val t = shelf.title.lowercase(Locale.ROOT)
            t.contains("mix") || t.contains("made for you") || t.contains("supermix") ||
                shelf.songs.any { it.playlistId.startsWith("RD") }
        }.map { shelf ->
            val mixItems = shelf.songs.filter { it.playlistId.isNotBlank() || it.videoId.isNotBlank() }
            HomeShelf(shelf.title, mixItems, true)
        }.filter { it.songs.isNotEmpty() }
        if (mixShelves.isNotEmpty()) return mixShelves
        return fetchOfficialPlaylistShelves(maxPages = 2).filter { shelf ->
            val t = shelf.title.lowercase(Locale.ROOT)
            t.contains("mix") || t.contains("mood") || t.contains("chart")
        }
    }

    /** Loads playlists saved in the signed-in listener's YouTube Music library. */
    fun fetchUserPlaylists(maxPages: Int = 8): List<SongItemClean> {
        if (!userAuthCookie.contains("SAPISID") && !userAuthCookie.contains("__Secure-3PAPISID")) return emptyList()
        val playlists = linkedMapOf<String, SongItemClean>()
        var response = ytMusicPost("browse", JSONObject().put("browseId", "FEmusic_liked_playlists"))
            ?: return emptyList()
        var page = 0
        while (page < maxPages.coerceIn(1, 20)) {
            val twoRowItems = mutableListOf<JSONObject>()
            collect(response, "musicTwoRowItemRenderer", twoRowItems)
            twoRowItems.mapIndexedNotNull { index, item -> parseCommunityPlaylist(item, index) }
                .forEach { item -> playlists.putIfAbsent(item.playlistId, item.copy(album = "YouTube Music playlist")) }

            val responsiveItems = mutableListOf<JSONObject>()
            collect(response, "musicResponsiveListItemRenderer", responsiveItems)
            responsiveItems.mapIndexedNotNull { index, item -> parseCommunityPlaylist(item, index) }
                .forEach { item -> playlists.putIfAbsent(item.playlistId, item.copy(album = "YouTube Music playlist")) }

            val continuationNodes = mutableListOf<JSONObject>()
            collect(response, "nextContinuationData", continuationNodes)
            collect(response, "continuationItemRenderer", continuationNodes)
            val token = continuationNodes.asSequence().mapNotNull { node ->
                sequenceOf(
                    node.optString("continuation"),
                    node.optJSONObject("continuationEndpoint")?.optJSONObject("continuationCommand")?.optString("token")
                ).firstOrNull { !it.isNullOrBlank() && it != "null" }
            }.firstOrNull().orEmpty()
            if (token.isBlank()) break
            val encoded = URLEncoder.encode(token, "UTF-8")
            response = ytMusicPost("browse", JSONObject(), "&ctoken=$encoded&continuation=$encoded&type=next") ?: break
            page++
        }
        return playlists.values.toList()
    }

    fun fetchPlaylistTracks(playlistId: String): List<SongItemClean> {
        val cleanId = playlistId.removePrefix("VL").trim()
        if (cleanId.isBlank()) return emptyList()

        // 1. Primary: YT Music `browse` (VL<id>) returns full playlist shelves + continuations for all songs
        val browseTracks = fetchBrowsePlaylistTracks("VL$cleanId")
        if (browseTracks.isNotEmpty()) return browseTracks

        // 2. Fallback: YT Music `next` panel pagination
        var json: JSONObject? = ytMusicPost(
            "next",
            JSONObject().put("playlistId", cleanId)
                .put("enablePersistentPlaylistPanel", true)
                .put("isAudioOnly", true)
        )
        if (json == null) return fetchPublicYouTubePlaylistTracks(cleanId)
        val tracks = mutableListOf<SongItemClean>()
        var pages = 0
        while (json != null && pages < 40) {
            val nodes = mutableListOf<JSONObject>()
            collect(json, "playlistPanelVideoRenderer", nodes)
            nodes.forEach { row ->
                val videoId = row.optString("videoId")
                val title = runsText(row.optJSONObject("title")).firstOrNull()
                if (videoId.isNotBlank() && title != null) {
                    val artist = runsText(row.optJSONObject("longBylineText")).firstOrNull() ?: "Unknown"
                    tracks += SongItemClean(
                        id = videoId, videoId = videoId, title = title, artist = artist, album = "YouTube Music",
                        coverUrl = bestThumb(row.optJSONObject("thumbnail")),
                        themeColor = paletteColors[tracks.size % paletteColors.size],
                        durationMs = parseDuration(runsText(row.optJSONObject("lengthText")).firstOrNull().orEmpty()),
                        isExplicit = row.toString().contains("explicit", ignoreCase = true)
                    )
                }
            }
            val nextTokens = mutableListOf<JSONObject>()
            collect(json, "nextContinuationData", nextTokens)
            val continuation = nextTokens.firstOrNull()?.optString("continuation").orEmpty()
            if (continuation.isBlank()) break
            val encoded = URLEncoder.encode(continuation, "UTF-8")
            json = ytMusicPost(
                "next",
                JSONObject().put("playlistId", cleanId).put("continuation", continuation)
                    .put("enablePersistentPlaylistPanel", true).put("isAudioOnly", true),
                "&ctoken=$encoded&continuation=$encoded&type=next"
            )
            pages++
        }
        return tracks.distinctBy { it.videoId }.ifEmpty { fetchPublicYouTubePlaylistTracks(cleanId) }
    }

    private fun fetchBrowsePlaylistTracks(browseId: String): List<SongItemClean> {
        var json: JSONObject? = ytMusicPost("browse", JSONObject().put("browseId", browseId)) ?: return emptyList()
        val tracks = mutableListOf<SongItemClean>()
        val seenTokens = mutableSetOf<String>()
        var pages = 0
        while (json != null && pages < 40) {
            val itemNodes = mutableListOf<JSONObject>()
            collect(json, "musicResponsiveListItemRenderer", itemNodes)
            itemNodes.forEach { row ->
                parseResponsiveItem(row, tracks.size)?.takeIf { it.videoId.isNotBlank() }?.let { tracks += it }
            }
            if (itemNodes.isEmpty()) {
                val panelNodes = mutableListOf<JSONObject>()
                collect(json, "playlistPanelVideoRenderer", panelNodes)
                panelNodes.forEach { row ->
                    val videoId = row.optString("videoId")
                    val title = runsText(row.optJSONObject("title")).firstOrNull()
                    if (videoId.isNotBlank() && title != null) {
                        val artist = runsText(row.optJSONObject("longBylineText")).firstOrNull() ?: "Unknown"
                        tracks += SongItemClean(
                            id = videoId, videoId = videoId, title = title, artist = artist, album = "YouTube Music",
                            coverUrl = bestThumb(row.optJSONObject("thumbnail")),
                            themeColor = paletteColors[tracks.size % paletteColors.size],
                            durationMs = parseDuration(runsText(row.optJSONObject("lengthText")).firstOrNull().orEmpty()),
                            isExplicit = row.toString().contains("explicit", ignoreCase = true)
                        )
                    }
                }
            }

            val nextTokens = mutableListOf<JSONObject>()
            collect(json, "nextContinuationData", nextTokens)
            var continuation = nextTokens.firstOrNull()?.optString("continuation").orEmpty()
            if (continuation.isBlank()) {
                val cmdNodes = mutableListOf<JSONObject>()
                collect(json, "continuationCommand", cmdNodes)
                continuation = cmdNodes.firstOrNull()?.optString("token").orEmpty()
            }
            if (continuation.isBlank() || !seenTokens.add(continuation)) break
            val encoded = URLEncoder.encode(continuation, "UTF-8")
            json = ytMusicPost(
                "browse",
                JSONObject().put("continuation", continuation),
                "&ctoken=$encoded&continuation=$encoded&type=next"
            )
            pages++
        }
        return tracks.distinctBy { it.videoId }
    }

    private fun fetchPublicYouTubePlaylistTracks(playlistId: String): List<SongItemClean> = runCatching {
        val url = "https://www.youtube.com/playlist?list=$playlistId"
        val info = PlaylistInfo.getInfo(ServiceList.YouTube, url)
        val collected = mutableListOf<StreamInfoItem>()
        collected += info.relatedItems.filterIsInstance<StreamInfoItem>()
        var nextPage = info.nextPage
        var pageCount = 0
        while (nextPage != null && pageCount < 20) {
            val more = PlaylistInfo.getMoreItems(ServiceList.YouTube, url, nextPage)
            val items = more.items.filterIsInstance<StreamInfoItem>()
            if (items.isEmpty()) break
            collected += items
            nextPage = more.nextPage
            pageCount++
        }
        collected.mapIndexedNotNull { index, item ->
            val videoId = Regex("(?:[?&]v=|youtu\\.be/)([A-Za-z0-9_-]{11})")
                .find(item.url)?.groupValues?.getOrNull(1) ?: return@mapIndexedNotNull null
            val artwork = item.thumbnails.maxByOrNull { it.width.toLong() * it.height }?.url.orEmpty()
            SongItemClean(
                id = videoId,
                videoId = videoId,
                title = item.name,
                artist = item.uploaderName.orEmpty().ifBlank { "Unknown artist" },
                album = "YouTube playlist",
                coverUrl = artwork,
                themeColor = paletteColors[index % paletteColors.size],
                durationMs = item.duration.coerceAtLeast(0L) * 1_000L
            )
        }.distinctBy { it.videoId }
    }.onFailure { Log.w(TAG, "YouTube playlist loading failed for $playlistId", it) }
        .getOrDefault(emptyList())

    /** Best-effort YouTube Music lyrics lookup via the song's Lyrics browse tab. */
    fun fetchLyrics(song: SongItemClean): List<LyricLine> {
        if (song.videoId.isBlank()) return emptyList()
        val next = ytMusicPost(
            "next",
            JSONObject().put("videoId", song.videoId).put("isAudioOnly", true)
        ) ?: return emptyList()
        val tabs = mutableListOf<JSONObject>()
        collect(next, "tabRenderer", tabs)
        var browseId = tabs.firstNotNullOfOrNull { tab ->
            val title = tab.optJSONObject("title")?.optString("simpleText")
                ?: runsText(tab.optJSONObject("title")).joinToString("")
            if (title.contains("lyrics", ignoreCase = true)) {
                tab.optJSONObject("endpoint")?.optJSONObject("browseEndpoint")?.optString("browseId")
            } else null
        }.orEmpty()
        if (browseId.isBlank()) {
            val endpoints = mutableListOf<JSONObject>()
            collect(next, "browseEndpoint", endpoints)
            browseId = endpoints.firstOrNull { it.optString("browseId").startsWith("MPLYt") }
                ?.optString("browseId").orEmpty()
        }
        if (browseId.isBlank()) return emptyList()
        val response = ytMusicPost("browse", JSONObject().put("browseId", browseId)) ?: return emptyList()
        val lyricRows = mutableListOf<JSONObject>()
        collect(response, "lyricLineRenderer", lyricRows)
        return lyricRows.mapNotNull { row ->
            val textNode = row.optJSONObject("text")
            val text = textNode?.optString("simpleText")
                ?: runsText(textNode).joinToString("")
            text.trim().takeIf(String::isNotBlank)?.let { LyricLine(-1L, it) }
        }
    }

    fun fetchStream(videoId: String): StreamInfo? {
        if (videoId.isBlank()) return null
        if (videoId.startsWith("local:") || videoId.startsWith("karaoke_rec_") ||
            videoId.startsWith("content://") || videoId.startsWith("file://")
        ) {
            return null
        }
        if (com.example.kilo.spotify.SpotifyPlaceholderResolver.isSpotifyPlaceholderId(videoId)) {
            val resolvedId = com.example.kilo.spotify.SpotifyPlaceholderResolver
                .resolveToYouTubeVideoId(null, videoId)
                ?: return null
            return fetchStream(resolvedId)
        }
        val now = System.currentTimeMillis()
        streamUrlCache[videoId]?.let { cached ->
            if (cached.expiresAtEpochMs > now + 60_000L) {
                return cached
            }
            streamUrlCache.remove(videoId, cached)
        }

        val createdFuture = CompletableFuture<StreamInfo?>()
        val existingFuture = inFlightStreams.putIfAbsent(videoId, createdFuture)
        if (existingFuture != null) {
            return runCatching { existingFuture.get(9, TimeUnit.SECONDS) }.getOrNull()
        }

        return try {
            // Fast direct InnerTube /player (~250ms) first, falling back to NewPipe HTML extraction
            val resolved = fetchStreamLegacy(videoId) ?: fetchStreamNewPipe(videoId)
            val cached = resolved?.let { info ->
                val ttl = if (info.expiresAtEpochMs > now + 60_000L) {
                    info.expiresAtEpochMs
                } else {
                    now + 4L * 3600_000L
                }
                info.copy(expiresAtEpochMs = ttl).also { streamUrlCache[videoId] = it }
            }
            createdFuture.complete(cached)
            cached
        } catch (e: Throwable) {
            createdFuture.complete(null)
            null
        } finally {
            inFlightStreams.remove(videoId, createdFuture)
        }
    }

    private fun userAgentFor(url: String): String {
        val client = Regex("[?&]c=([A-Z_0-9]+)").find(url)?.groupValues?.get(1).orEmpty()
        return when (client) {
            "IOS" -> "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            "ANDROID" -> "com.google.android.youtube/19.28.35 (Linux; U; Android 14; GB) gzip"
            "TVHTML5" -> "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/75.0.3770.142 Safari/537.36; YouTube; target/smart_tv"
            else -> "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
        }
    }

    private fun fetchStreamNewPipe(videoId: String): StreamInfo? {
        return try {
            val info = NPStreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            val audioStreams = info.audioStreams.orEmpty()
                .filter {
                    (it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP || it.deliveryMethod == DeliveryMethod.DASH) &&
                        it.content.isNotEmpty()
                }
            if (audioStreams.isEmpty()) return null
            // Prefer highest-bitrate audio-only Opus (itag 251) or AAC (itag 140/141)
            val best = audioStreams.maxWithOrNull(
                compareBy<org.schabi.newpipe.extractor.stream.AudioStream> { it.averageBitrate }
                    .thenBy { it.itag == 251 || it.itag == 141 || it.itag == 140 }
            ) ?: return null
            val fmt = if (best.format?.name?.lowercase()?.contains("opus") == true || best.itag == 251) "Opus" else "AAC"
            val kbps = (best.averageBitrate / 1000).coerceAtLeast(128)
            val ua = userAgentFor(best.content)
            val uri = android.net.Uri.parse(best.content)
            val expireMs = uri.getQueryParameter("expire")?.toLongOrNull()?.let { it * 1000L - 10 * 60_000L }
                ?: (System.currentTimeMillis() + 60 * 60_000L)
            val isWeb = uri.getQueryParameter("c").orEmpty().startsWith("WEB", ignoreCase = true)
            val headers = if (isWeb) {
                mapOf(
                    "User-Agent" to ua,
                    "Origin" to "https://www.youtube.com",
                    "Referer" to "https://www.youtube.com/",
                    "Accept-Encoding" to "identity"
                )
            } else {
                mapOf("User-Agent" to ua, "Accept-Encoding" to "identity")
            }
            StreamInfo(
                url = best.content,
                codec = "$fmt • 48.0 kHz • $kbps kbps • Stereo",
                userAgent = ua,
                requestHeaders = headers,
                bitrateKbps = kbps,
                expiresAtEpochMs = expireMs,
                videoId = videoId,
                clientId = uri.getQueryParameter("c").orEmpty().ifBlank { "NEWPIPE" },
                itag = best.itag,
                mime = best.format?.mimeType.orEmpty(),
                contentLength = uri.getQueryParameter("clen")?.toLongOrNull(),
                origin = com.example.kilo.streaming.StreamOrigin.REPOSITORY_FALLBACK
            )
        } catch (e: Exception) {
            Log.e(TAG, "NewPipe stream extract failed for $videoId", e)
            null
        }
    }

    private fun fetchStreamLegacy(videoId: String): StreamInfo? {
        // Race the fast unthrottled direct-URL clients (VISIONOS + ANDROID_VR) in parallel
        // via pooled HTTP/2 OkHttp so the first valid StreamInfo wins in ~150-300ms.
        val fastClients = streamClients.filter { it.name != "WEB_REMIX" }
        val completion = ExecutorCompletionService<StreamInfo?>(legacyStreamPool)
        val futures = fastClients.map { client ->
            completion.submit(Callable { fetchStreamLegacy(videoId, client) })
        }
        val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(3_500L)
        for (i in fastClients.indices) {
            val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime()).coerceAtLeast(1L)
            val completed = runCatching { completion.poll(remainingMs, TimeUnit.MILLISECONDS) }.getOrNull() ?: break
            val winner = runCatching { completed.get() }.getOrNull()
            if (winner != null) {
                futures.forEach { if (!it.isDone) it.cancel(true) }
                return winner
            }
        }
        futures.forEach { if (!it.isDone) it.cancel(true) }

        // Fallback to WEB_REMIX only if fast direct-URL clients failed
        val webClient = streamClients.firstOrNull { it.name == "WEB_REMIX" }
        if (webClient != null) {
            fetchStreamLegacy(videoId, webClient)?.let { return it }
        }
        Log.w(TAG, "legacy stream clients all failed id=$videoId")
        return null
    }

    fun fetchVideoStreamInfo(rawVideoId: String): com.example.kilo.models.VideoStreamInfo? {
        val videoId = if (com.example.kilo.spotify.SpotifyPlaceholderResolver.isSpotifyPlaceholderId(rawVideoId)) {
            com.example.kilo.spotify.SpotifyPlaceholderResolver.resolveToYouTubeVideoId(null, rawVideoId) ?: return null
        } else {
            rawVideoId.trim()
        }
        if (videoId.isBlank() || com.example.kilo.spotify.SpotifyPlaceholderResolver.isNonYouTubeId(videoId)) return null

        for (client in streamClients) {
            val resolved = fetchVideoStreamForClient(videoId, client)
            if (resolved != null) return resolved
        }

        // Fallback to NewPipe extraction with matched User-Agent
        return runCatching {
            val info = NPStreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            val muxed = info.videoStreams
                .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && !it.content.isNullOrBlank() }
                .maxByOrNull { it.height }
            val muxedUrl = muxed?.content?.takeIf { it.isNotBlank() }
            if (muxedUrl != null) {
                return@runCatching com.example.kilo.models.VideoStreamInfo(muxedUrl, null, userAgentFor(muxedUrl), null)
            }
            val allVideos = (info.videoStreams + info.videoOnlyStreams)
                .filter { it.isUrl && !it.content.isNullOrBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.height <= 1080 }
                .maxByOrNull { it.height }
            val bestAudio = info.audioStreams
                .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && !it.content.isNullOrBlank() }
                .maxByOrNull { it.averageBitrate }
            val vUrl = allVideos?.content?.takeIf { it.isNotBlank() }
            val aUrl = bestAudio?.content?.takeIf { it.isNotBlank() }
            if (vUrl != null && aUrl != null) {
                return@runCatching com.example.kilo.models.VideoStreamInfo(vUrl, aUrl, userAgentFor(vUrl), null)
            }
            val dashUrl = (info.videoStreams + info.videoOnlyStreams)
                .firstOrNull { it.deliveryMethod == DeliveryMethod.DASH && it.manifestUrl?.startsWith("http") == true }
                ?.manifestUrl
            if (!dashUrl.isNullOrBlank()) {
                return@runCatching com.example.kilo.models.VideoStreamInfo("", null, userAgentFor(dashUrl), dashUrl)
            }
            val hls = info.hlsUrl?.takeIf { it.startsWith("http") }
            if (hls != null) com.example.kilo.models.VideoStreamInfo(hls, null, userAgentFor(hls), null) else null
        }.getOrNull()
    }

    private fun fetchVideoStreamForClient(videoId: String, client: StreamClient): com.example.kilo.models.VideoStreamInfo? {
        return try {
            val baseOrigin = if (client.name == "WEB_REMIX") ORIGIN else "https://www.youtube.com"
            val clientJson = JSONObject().apply {
                put("clientName", client.name)
                put("clientVersion", client.version)
                put("hl", "en")
                put("gl", regionCode())
                client.extra.forEach { (k, v) -> put(k, v) }
            }
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", JSONObject().put("client", clientJson))
            }
            val req = Request.Builder()
                .url("$baseOrigin/youtubei/v1/player?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", client.userAgent)
                .header("Origin", baseOrigin)
                .header("Referer", "$baseOrigin/")
                .header("X-Goog-Api-Format-Version", "2")
                .header("X-YouTube-Client-Name", client.clientId)
                .header("X-YouTube-Client-Version", client.version)
                .build()
            val bodyStr = sharedWarmupClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            if (bodyStr.isBlank()) return null
            val res = JSONObject(bodyStr)
            if (res.optJSONObject("playabilityStatus")?.optString("status") != "OK") return null
            val streamingData = res.optJSONObject("streamingData") ?: return null

            val adaptive = streamingData.optJSONArray("adaptiveFormats")
            var bestVideoUrl = ""
            var bestVideoScore = -1
            var bestAudioUrl = ""
            var bestAudioBr = -1
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    val url = f.optString("url")
                    if (url.isBlank()) continue
                    if (client.name != "WEB_REMIX" && Regex("[?&]n=").containsMatchIn(url)) continue
                    if (mime.startsWith("video/mp4") || mime.startsWith("video/webm")) {
                        val h = f.optInt("height", 0)
                        if (h !in 1..1080) continue
                        // Prefer H.264/avc1 (universal hardware decode) and <=720p for instant start
                        val codecBonus = when {
                            mime.contains("avc1", ignoreCase = true) -> 2000
                            mime.contains("vp9", ignoreCase = true) -> 1000
                            else -> 0 // av01/other
                        }
                        val resScore = if (h <= 720) h else 720 - (h - 720) / 4
                        val score = codecBonus + resScore
                        if (score > bestVideoScore) {
                            bestVideoScore = score
                            bestVideoUrl = url
                        }
                    } else if (mime.startsWith("audio/")) {
                        val br = f.optInt("bitrate", 0)
                        if (br > bestAudioBr) {
                            bestAudioBr = br
                            bestAudioUrl = url
                        }
                    }
                }
            }
            if (bestVideoUrl.isNotBlank() && bestAudioUrl.isNotBlank()) {
                return com.example.kilo.models.VideoStreamInfo(bestVideoUrl, bestAudioUrl, client.userAgent, null)
            }

            val formats = streamingData.optJSONArray("formats")
            var muxedUrl = ""
            var muxedHeight = -1
            if (formats != null) {
                for (i in 0 until formats.length()) {
                    val f = formats.optJSONObject(i) ?: continue
                    val url = f.optString("url")
                    if (client.name != "WEB_REMIX" && Regex("[?&]n=").containsMatchIn(url)) continue
                    val h = f.optInt("height", 0)
                    if (url.isNotBlank() && h >= muxedHeight) {
                        muxedHeight = h
                        muxedUrl = url
                    }
                }
            }
            if (muxedUrl.isNotBlank()) {
                return com.example.kilo.models.VideoStreamInfo(muxedUrl, null, client.userAgent, null)
            }
            val hls = streamingData.optString("hlsManifestUrl").takeIf { it.startsWith("http") }
            if (hls != null) com.example.kilo.models.VideoStreamInfo(hls, null, client.userAgent, null) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchStreamLegacy(videoId: String, client: StreamClient): StreamInfo? {
        return try {
            val baseOrigin = if (client.name == "WEB_REMIX") ORIGIN else "https://www.youtube.com"
            val clientJson = JSONObject().apply {
                put("clientName", client.name)
                put("clientVersion", client.version)
                put("hl", "en")
                put("gl", regionCode())
                client.extra.forEach { (k, v) -> put(k, v) }
            }
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", JSONObject().put("client", clientJson))
            }
            val req = Request.Builder()
                .url("$baseOrigin/youtubei/v1/player?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", client.userAgent)
                .header("Origin", baseOrigin)
                .header("Referer", "$baseOrigin/")
                .header("X-Goog-Api-Format-Version", "2")
                .header("X-YouTube-Client-Name", client.clientId)
                .header("X-YouTube-Client-Version", client.version)
                .build()
            val text = sharedWarmupClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.e(TAG, "player(${client.name}) HTTP ${resp.code}")
                    return null
                }
                resp.body?.string().orEmpty()
            }
            if (text.isBlank()) return null
            val res = JSONObject(text)
            val status = res.optJSONObject("playabilityStatus")?.optString("status")
            if (status != "OK") {
                Log.e(TAG, "player(${client.name}) status=$status for $videoId")
                return null
            }
            val streamingData = res.optJSONObject("streamingData") ?: return null
            val formats = streamingData.optJSONArray("adaptiveFormats") ?: return null
            val now = System.currentTimeMillis()
            val expiresInSeconds = streamingData.optString("expiresInSeconds").toLongOrNull()
            var bestUrl = ""
            var bestBitrate = -1
            var bestScore = -1
            var bestItag = 0
            var bestMime = ""
            var bestContentLength: Long? = null
            var label = ""
            for (i in 0 until formats.length()) {
                val f = formats.getJSONObject(i)
                val mime = f.optString("mimeType")
                val url = f.optString("url")
                if (!mime.startsWith("audio/") || url.isBlank()) continue
                // Reject n-throttled URLs on direct clients so playback & seeking stay full-speed
                if (client.name != "WEB_REMIX" && Regex("[?&]n=").containsMatchIn(url)) continue
                val br = f.optInt("bitrate", 0)
                val itag = f.optInt("itag", 0)
                // Priority score: itag 251 (Opus high 160k) = 300k, itag 141 = 280k, itag 140 (AAC 128k) = 250k
                val score = when (itag) {
                    251 -> 300000 + br
                    141 -> 280000 + br
                    140 -> 250000 + br
                    else -> br
                }
                if (score > bestScore) {
                    bestScore = score
                    bestBitrate = br
                    bestUrl = url
                    bestItag = itag
                    bestMime = mime
                    bestContentLength = f.optString("contentLength").toLongOrNull()
                        ?: Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()
                    val kbps = (br / 1000).coerceAtLeast(128)
                    label = if (mime.contains("opus") || itag == 251) "Opus • 48.0 kHz • $kbps kbps • Stereo"
                    else "AAC • 44.1 kHz • $kbps kbps • Stereo"
                }
            }
            bestUrl.takeIf(String::isNotEmpty)?.let { url ->
                val urlExpire = Regex("[?&]expire=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()
                    ?.let { (if (it < 10_000_000_000L) it * 1_000L else it) - 120_000L }
                val fallbackExpire = expiresInSeconds?.let { now + (it * 1_000L - 120_000L).coerceAtLeast(60_000L) }
                    ?: (now + 4L * 3600_000L)
                val expireMs = urlExpire?.takeIf { it > now + 60_000L } ?: fallbackExpire
                val headers = if (client.name == "WEB_REMIX") {
                    mapOf(
                        "User-Agent" to client.userAgent,
                        "Referer" to "https://music.youtube.com/",
                        "Origin" to "https://music.youtube.com",
                        "Accept-Encoding" to "identity"
                    )
                } else {
                    mapOf(
                        "User-Agent" to client.userAgent,
                        "Accept-Encoding" to "identity"
                    )
                }
                StreamInfo(
                    url = url,
                    codec = label,
                    userAgent = client.userAgent,
                    requestHeaders = headers,
                    bitrateKbps = bestBitrate / 1_000,
                    expiresAtEpochMs = expireMs,
                    videoId = videoId,
                    clientId = client.name,
                    itag = bestItag,
                    mime = bestMime,
                    contentLength = bestContentLength
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "player(${client.name}) failed", e)
            null
        }
    }

    /**
     * Fetches YouTube Music's native song-graph continuation queue using RDAMVM playlistId via /youtubei/v1/next.
     */
    fun fetchRadioContinuation(videoId: String): List<SongItemClean> {
        val body = JSONObject().apply {
            put("playlistId", "RDAMVM$videoId")
            put("isNightmode", true)
        }
        val res = ytMusicPost("next", body) ?: return emptyList()
        val songs = mutableListOf<SongItemClean>()
        val playlistPanel = res.optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicQueueRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("playlistPanelRenderer")
            ?.optJSONArray("contents") ?: return emptyList()

        for (i in 0 until playlistPanel.length()) {
            val item = playlistPanel.optJSONObject(i)?.optJSONObject("playlistPanelVideoRenderer") ?: continue
            val vid = item.optString("videoId")
            val title = runsText(item.optJSONObject("title")).firstOrNull().orEmpty()
            val artist = runsText(item.optJSONObject("longBylineText")).firstOrNull().orEmpty()
            val cover = item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                ?.let { thumbs -> (0 until thumbs.length()).mapNotNull { thumbs.optJSONObject(it)?.optString("url") }.lastOrNull() }.orEmpty()
            if (vid.isNotBlank() && title.isNotBlank()) {
                songs.add(
                    SongItemClean(
                        id = vid,
                        videoId = vid,
                        title = title,
                        artist = artist,
                        coverUrl = cover,
                        album = "Radio"
                    )
                )
            }
        }
        return songs
    }

    private fun collect(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (k == key && v is JSONObject) out.add(v) else collect(v, key, out)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), key, out)
        }
    }

    private fun runsText(obj: JSONObject?): List<String> {
        val runs = obj?.optJSONArray("runs") ?: return emptyList()
        return (0 until runs.length()).map { runs.getJSONObject(it).optString("text") }
    }

    private fun bestThumb(container: JSONObject?): String {
        val arr = container?.optJSONArray("thumbnails") ?: return ""
        if (arr.length() == 0) return ""
        return arr.getJSONObject(arr.length() - 1).optString("url")
            .replace(Regex("=w\\d+-h\\d+.*$"), "=w544-h544")
    }

    private fun parseDuration(s: String): Long {
        if (!Regex("\\d+(:\\d+)+").matches(s)) return 210000L
        return s.split(":").fold(0L) { acc, p -> acc * 60 + p.toLong() } * 1000L
    }

    /** Read only track/audio language metadata when the provider actually supplies it. */
    private fun extractTrackLanguageCode(root: JSONObject): String {
        val relevantKeys = setOf("languagecode", "tracklanguage", "songlanguage", "audiotracklanguage", "contentlanguage")
        fun find(node: Any?): String? {
            return when (node) {
                is JSONObject -> {
                    val keys = node.keys()
                    var result: String? = null
                    while (keys.hasNext() && result == null) {
                        val key = keys.next()
                        val value = node.opt(key)
                        if (key.lowercase(Locale.ROOT).replace(Regex("[^a-z]"), "") in relevantKeys) {
                            val candidate = when (value) {
                                is String -> value
                                is JSONObject -> value.optString("languageCode").ifBlank { value.optString("code") }
                                else -> ""
                            }.trim()
                            result = candidate.takeIf(String::isNotBlank)
                        }
                        if (result == null) result = find(value)
                    }
                    result
                }
                is JSONArray -> {
                    var result: String? = null
                    var index = 0
                    while (index < node.length() && result == null) {
                        result = find(node.opt(index))
                        index++
                    }
                    result
                }
                else -> null
            }
        }
        return find(root).orEmpty()
    }

    private fun parseResponsiveItem(r: JSONObject, idx: Int): SongItemClean? {
        val flex = r.optJSONArray("flexColumns") ?: return null
        fun col(i: Int) = flex.optJSONObject(i)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")

        val title = runsText(col(0)).firstOrNull() ?: return null
        var videoId = r.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
        if (videoId.isEmpty()) {
            videoId = r.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")
                ?.optString("videoId").orEmpty()
        }
        if (videoId.isEmpty()) return null

        val meta = runsText(col(1)).joinToString("").split("•").map { it.trim() }
            .filter { it.isNotEmpty() && it != "Song" && it != "Video" }
        val viewCountToken = meta.firstOrNull { parseCompactCount(it) != null }
        val parsedViews = viewCountToken?.let(::parseCompactCount) ?: 0L
        if (parsedViews > 0L) {
            viewCountsByVideoId[videoId] = parsedViews
        }
        val durStr = meta.lastOrNull { Regex("\\d+(:\\d+)+").matches(it) }.orEmpty()
        val nonDur = meta.filter { it != durStr && it != viewCountToken }
        val artist = nonDur.firstOrNull() ?: "Unknown"
        val album = nonDur.getOrNull(1) ?: "YouTube Music"
        val thumb = bestThumb(
            r.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )

        return SongItemClean(
            id = videoId, videoId = videoId, title = title, artist = artist, album = album,
            coverUrl = thumb.ifEmpty { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            themeColor = paletteColors[idx % paletteColors.size],
            durationMs = if (durStr.isNotEmpty()) parseDuration(durStr) else 210000L,
            isExplicit = r.toString().contains("explicit", ignoreCase = true),
            languageCode = extractTrackLanguageCode(r),
        )
    }

    private fun parseTwoRowItem(r: JSONObject, idx: Int): SongItemClean? {
        val title = runsText(r.optJSONObject("title")).firstOrNull() ?: return null
        val nav = r.optJSONObject("navigationEndpoint")
        val play = r.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")

        // YouTube Music often exposes playlists through browseEndpoint.browseId
        // (for example, VLPL...). Treat those as playlists before the generic
        // browse-id branch below, which otherwise mistakes them for albums.
        parseCommunityPlaylist(r, idx)?.let { return it.copy(album = "YouTube Music playlist") }

        val watch = nav?.optJSONObject("watchEndpoint") ?: play?.optJSONObject("watchEndpoint")
        val videoId = watch?.optString("videoId").orEmpty()
        val playlistId = watch?.optString("playlistId").orEmpty()
            .ifEmpty { play?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId").orEmpty() }
            .ifEmpty { nav?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId").orEmpty() }
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
            .ifBlank { r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty() }
        val normalizedPlaylistId = playlistId.removePrefix("VL")
            .ifBlank { browseId.removePrefix("VL").takeIf { it.startsWith("PL") || it.startsWith("RD") || it.startsWith("OLAK5uy_") }.orEmpty() }
        val albumBrowseId = browseId.takeUnless {
            it.removePrefix("VL").startsWith("PL") || it.removePrefix("VL").startsWith("RD") || it.removePrefix("VL").startsWith("OLAK5uy_")
        }.orEmpty()
        if (videoId.isEmpty() && normalizedPlaylistId.isEmpty() && albumBrowseId.isEmpty()) return null

        val subtitle = runsText(r.optJSONObject("subtitle")).joinToString("").trim()
        val thumb = bestThumb(
            r.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )

        return SongItemClean(
            id = videoId.ifEmpty { normalizedPlaylistId.takeIf { it.isNotBlank() }?.let { "pl_$it" } ?: "album_$albumBrowseId" },
            videoId = videoId, playlistId = normalizedPlaylistId,
            albumBrowseId = albumBrowseId,
            title = title, artist = subtitle.ifEmpty { "YouTube Music" }, album = "YouTube Music",
            coverUrl = thumb.ifEmpty { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            themeColor = paletteColors[idx % paletteColors.size],
            isExplicit = r.toString().contains("explicit", ignoreCase = true),
            isPlaylist = normalizedPlaylistId.isNotBlank() && videoId.isBlank()
        )
    }

    private fun parseSongs(json: JSONObject): List<SongItemClean> {
        val nodes = mutableListOf<JSONObject>()
        collect(json, "musicResponsiveListItemRenderer", nodes)
        return nodes.mapIndexedNotNull { i, r -> parseResponsiveItem(r, i) }.distinctBy { it.id }
    }

    private fun parseShelves(json: JSONObject): List<HomeShelf> {
        val nodes = mutableListOf<JSONObject>()
        collect(json, "musicCarouselShelfRenderer", nodes)
        return nodes.mapNotNull { shelf ->
            val title = runsText(
                shelf.optJSONObject("header")?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    ?.optJSONObject("title")
            ).firstOrNull() ?: return@mapNotNull null
            val contents = shelf.optJSONArray("contents") ?: return@mapNotNull null
            val songs = mutableListOf<SongItemClean>()
            var isList = false
            for (i in 0 until contents.length()) {
                val c = contents.optJSONObject(i) ?: continue
                c.optJSONObject("musicResponsiveListItemRenderer")?.let { r ->
                    parseResponsiveItem(r, songs.size)?.let { songs += it; isList = true }
                }
                c.optJSONObject("musicTwoRowItemRenderer")?.let { r ->
                    parseTwoRowItem(r, songs.size)?.let { songs += it }
                }
            }
            if (songs.isEmpty()) null else HomeShelf(title, songs.distinctBy { it.id }, isList)
        }
    }
}
