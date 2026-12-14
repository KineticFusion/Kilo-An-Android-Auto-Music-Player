package com.example.kilo.spotify

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.kilo.YtRepo
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.TasteProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlin.math.abs

data class SpotifySyncProgress(
    val isSyncing: Boolean = false,
    val mode: String = "",
    val progress: Float = 0f,
    val matchedCount: Int = 0,
    val totalCount: Int = 0,
    val currentLabel: String = "",
    val needsLookCount: Int = 0
)

data class SpotifyImportTrack(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val coverUrl: String = "",
    val spotifyId: String = ""
)

data class SpotifyImportPlaylist(
    val id: String,
    val name: String,
    val tracks: List<SpotifyImportTrack>
)

data class SpotifyNeedsLookItem(
    val id: String,
    val playlistId: String?,
    val playlistName: String,
    val spotifyTrack: SpotifyImportTrack,
    val candidates: List<Pair<SongItemClean, Float>>
)

data class SpotifyZipImportData(
    val likedTracks: List<SpotifyImportTrack>,
    val playlists: List<SpotifyImportPlaylist>,
    val followedArtists: List<String>,
    val historyEvents: List<ListeningEvent>,
    val foundSpotifyJson: Boolean = false
)

sealed class SpotifyMatchOutcome {
    data class Matched(val song: SongItemClean, val score: Float) : SpotifyMatchOutcome()
    data class NeedsLook(val candidates: List<Pair<SongItemClean, Float>>) : SpotifyMatchOutcome()
    object NoMatch : SpotifyMatchOutcome()
}

object SpotifyTrackMatcher {
    private val NOISE_REGEX = Regex(
        "\\((?:remaster(?:ed)?|feat\\.?|ft\\.?|live|deluxe|bonus|explicit|mono|stereo|version|edit|radio)[^)]*\\)|" +
            "\\[(?:remaster(?:ed)?|feat\\.?|ft\\.?|live|deluxe|bonus|explicit)[^\\]]*\\]|" +
            "\\s+-\\s+(?:remaster(?:ed)?|live|radio edit|single version|acoustic).*$",
        RegexOption.IGNORE_CASE
    )
    private val PUNCT_REGEX = Regex("[^\\p{L}\\p{N}\\s]")

    fun normalize(input: String): String {
        return NOISE_REGEX.replace(input, " ")
            .lowercase(Locale.ROOT)
            .replace(PUNCT_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun tokenSimilarity(a: String, b: String): Float {
        if (a.isBlank() || b.isBlank()) return 0f
        if (a == b) return 1f
        if (a.contains(b) || b.contains(a)) return 0.9f
        val tokensA = a.split(' ').filter { it.isNotBlank() }.toSet()
        val tokensB = b.split(' ').filter { it.isNotBlank() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0f
        val intersection = tokensA.intersect(tokensB).size.toFloat()
        val union = tokensA.union(tokensB).size.toFloat()
        return (intersection / union).coerceIn(0f, 1f)
    }

    fun scoreMatch(spotify: SpotifyImportTrack, yt: SongItemClean): Float {
        val spTitle = normalize(spotify.title)
        val ytTitle = normalize(yt.title)
        val titleScore = tokenSimilarity(spTitle, ytTitle)

        val spPrimaryArtist = normalize(spotify.artist.substringBefore(',').substringBefore('&'))
        val ytArtist = normalize(yt.artist)
        val artistScore = tokenSimilarity(spPrimaryArtist, ytArtist)

        val durationScore = if (spotify.durationMs > 0L && yt.durationMs > 0L) {
            val diff = abs(yt.durationMs - spotify.durationMs)
            when {
                diff <= 7_000L -> 1.0f
                diff <= 15_000L -> 0.5f
                else -> 0.0f
            }
        } else {
            0.6f
        }

        return (0.50f * titleScore + 0.30f * artistScore + 0.20f * durationScore).coerceIn(0f, 1f)
    }

    fun cleanQueryTitle(input: String): String {
        return NOISE_REGEX.replace(input, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun matchTrack(spotify: SpotifyImportTrack): SpotifyMatchOutcome {
        val cleanTitle = cleanQueryTitle(spotify.title).ifBlank { spotify.title.trim() }
        val primaryArtist = spotify.artist.substringBefore(',').substringBefore('&').trim()
        val query = listOf(cleanTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return SpotifyMatchOutcome.NoMatch

        var ytResults = runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList())
            .filter { it.videoId.isNotBlank() }
        if (ytResults.isEmpty() && cleanTitle.isNotBlank() && cleanTitle != query) {
            ytResults = runCatching { YtRepo.searchSongs(cleanTitle) }.getOrDefault(emptyList())
                .filter { it.videoId.isNotBlank() }
        }
        if (ytResults.isEmpty()) {
            val saavnHit = bestScoredSaavnMatch(spotify, cleanTitle, primaryArtist)
            return if (saavnHit != null) SpotifyMatchOutcome.Matched(saavnHit, 0.78f) else SpotifyMatchOutcome.NoMatch
        }

        val scored = ytResults
            .filter { yt ->
                val ytLower = yt.title.lowercase(Locale.ROOT)
                val spLower = spotify.title.lowercase(Locale.ROOT)
                val knockoffWords = listOf("karaoke", "tribute", "cover", "8d audio", "slowed", "reverb", "nightcore")
                knockoffWords.none { w -> ytLower.contains(w) && !spLower.contains(w) }
            }
            .ifEmpty { ytResults }
            .map { yt -> yt to scoreMatch(spotify, yt) }
            .sortedByDescending { it.second }
            .take(3)

        val best = scored.firstOrNull() ?: return SpotifyMatchOutcome.NoMatch
        val bestYt = best.first
        val spTitle = normalize(spotify.title)
        val ytTitle = normalize(bestYt.title)
        val titleNear = ytTitle == spTitle ||
            (spTitle.isNotBlank() && (ytTitle.contains(spTitle) || spTitle.contains(ytTitle))) ||
            tokenSimilarity(spTitle, ytTitle) >= 0.60f

        val spPrimaryArtist = normalize(spotify.artist.substringBefore(',').substringBefore('&'))
        val ytArtist = normalize(bestYt.artist)
        val artistOk = spPrimaryArtist.isBlank() ||
            ytArtist.contains(spPrimaryArtist) ||
            spPrimaryArtist.contains(ytArtist) ||
            ytTitle.contains(spPrimaryArtist) ||
            tokenSimilarity(spPrimaryArtist, ytArtist) >= 0.45f

        val missingDuration = spotify.durationMs <= 0L || bestYt.durationMs <= 0L
        val durationClose = !missingDuration && abs(bestYt.durationMs - spotify.durationMs) <= 15_000L

        return when {
            // Tier 1: Artist + title + close duration (or missing duration)
            artistOk && titleNear && (durationClose || missingDuration) ->
                SpotifyMatchOutcome.Matched(bestYt, maxOf(best.second, 0.85f))
            // Tier 2: Relaxed title + primary artist ignoring duration mismatch (radio edits / extended intros)
            artistOk && titleNear ->
                SpotifyMatchOutcome.Matched(bestYt, maxOf(best.second, 0.74f))
            else -> {
                val saavnHit = bestScoredSaavnMatch(spotify, cleanTitle, primaryArtist)
                if (saavnHit != null) SpotifyMatchOutcome.Matched(saavnHit, 0.74f)
                else SpotifyMatchOutcome.NeedsLook(scored)
            }
        }
    }

    private fun bestScoredSaavnMatch(
        spotify: SpotifyImportTrack,
        cleanTitle: String,
        primaryArtist: String
    ): SongItemClean? {
        val candidates = runCatching {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                kotlinx.coroutines.withTimeoutOrNull(3_500L) {
                    com.example.kilo.data.remote.jiosaavn.JioSaavnProvider
                        .searchSongs("$cleanTitle $primaryArtist".trim(), limit = 6)
                        .filter { it.audioUrl.isNotBlank() }
                }
            }
        }.getOrNull().orEmpty()
        if (candidates.isEmpty()) return null
        val spTitle = normalize(spotify.title)
        val spPrimaryArtist = normalize(primaryArtist)
        return candidates
            .map { cand -> cand to scoreMatch(spotify, cand) }
            .sortedByDescending { it.second }
            .firstOrNull { (cand, score) ->
                val candTitle = normalize(cand.title)
                val candArtist = normalize(cand.artist)
                val titleOk = candTitle == spTitle ||
                    (spTitle.isNotBlank() && (candTitle.contains(spTitle) || spTitle.contains(candTitle))) ||
                    tokenSimilarity(spTitle, candTitle) >= 0.65f
                val artistOk = spPrimaryArtist.isBlank() ||
                    candArtist.contains(spPrimaryArtist) ||
                    spPrimaryArtist.contains(candArtist) ||
                    tokenSimilarity(spPrimaryArtist, candArtist) >= 0.45f
                titleOk && artistOk && score >= 0.60f
            }?.first
    }
}

object SpotifyPrivacyZipParser {

    fun parse(context: Context, uri: Uri): SpotifyZipImportData {
        val liked = mutableListOf<SpotifyImportTrack>()
        val playlists = mutableListOf<SpotifyImportPlaylist>()
        val artists = mutableSetOf<String>()
        val historyEvents = mutableListOf<ListeningEvent>()
        var foundSpotifyJson = false

        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }
                    val name = entry.name.substringAfterLast('/').lowercase(Locale.ROOT)
                    if (!name.endsWith(".json")) {
                        zis.closeEntry()
                        continue
                    }

                    val baos = ByteArrayOutputStream()
                    while (true) {
                        val read = zis.read(buf)
                        if (read == -1) break
                        baos.write(buf, 0, read)
                    }
                    val text = baos.toString("UTF-8")

                    when {
                        name == "yourlibrary.json" -> {
                            foundSpotifyJson = true
                            parseYourLibrary(text, liked, artists)
                        }
                        name.startsWith("playlist") -> {
                            foundSpotifyJson = true
                            parsePlaylists(text, playlists)
                        }
                        name == "follow.json" -> {
                            foundSpotifyJson = true
                            parseFollow(text, artists)
                        }
                        name.startsWith("streaminghistory") || name.startsWith("streaming_history_audio") -> {
                            foundSpotifyJson = true
                            parseStreamingHistory(text, historyEvents)
                        }
                    }
                    zis.closeEntry()
                }
            }
        }

        return SpotifyZipImportData(
            likedTracks = liked.distinctBy { "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}" },
            playlists = playlists,
            followedArtists = artists.toList(),
            historyEvents = historyEvents,
            foundSpotifyJson = foundSpotifyJson
        )
    }

    private fun parseYourLibrary(jsonText: String, outTracks: MutableList<SpotifyImportTrack>, outArtists: MutableSet<String>) {
        runCatching {
            val root = JSONObject(jsonText)
            val tracks = root.optJSONArray("tracks") ?: JSONArray()
            for (i in 0 until tracks.length()) {
                val t = tracks.optJSONObject(i) ?: continue
                val title = t.optString("track").trim()
                val artist = t.optString("artist").trim()
                if (title.isNotBlank() && artist.isNotBlank()) {
                    outTracks += SpotifyImportTrack(
                        title = title,
                        artist = artist,
                        album = t.optString("album").trim(),
                        spotifyId = t.optString("uri").substringAfterLast(':')
                    )
                }
            }
            val artistArr = root.optJSONArray("artists") ?: JSONArray()
            for (i in 0 until artistArr.length()) {
                val a = artistArr.optJSONObject(i) ?: continue
                val name = a.optString("name").trim()
                if (name.isNotBlank()) outArtists += name
            }
        }
    }

    private fun parsePlaylists(jsonText: String, outPlaylists: MutableList<SpotifyImportPlaylist>) {
        runCatching {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val pl = arr.optJSONObject(i) ?: continue
                val name = pl.optString("name").trim().ifBlank { "Spotify Playlist ${i + 1}" }
                val items = pl.optJSONArray("items") ?: JSONArray()
                val tracks = mutableListOf<SpotifyImportTrack>()
                for (j in 0 until items.length()) {
                    val item = items.optJSONObject(j) ?: continue
                    val track = item.optJSONObject("track") ?: continue
                    val title = track.optString("trackName").trim()
                    val artist = track.optString("artistName").trim()
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        tracks += SpotifyImportTrack(
                            title = title,
                            artist = artist,
                            album = track.optString("albumName").trim(),
                            spotifyId = track.optString("trackUri").substringAfterLast(':')
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    outPlaylists += SpotifyImportPlaylist(
                        id = "zip_${name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")}",
                        name = name,
                        tracks = tracks
                    )
                }
            }
        }
    }

    private fun parseFollow(jsonText: String, outArtists: MutableSet<String>) {
        runCatching {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("following") ?: root.optJSONArray("artists") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                val name = when (item) {
                    is String -> item.trim()
                    is JSONObject -> item.optString("name").trim()
                    else -> ""
                }
                if (name.isNotBlank()) outArtists += name
            }
        }
    }

    private fun parseStreamingHistory(jsonText: String, outEvents: MutableList<ListeningEvent>) {
        runCatching {
            val arr = JSONArray(jsonText)
            val now = System.currentTimeMillis()
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val msPlayed = row.optLong("msPlayed", row.optLong("ms_played", 0L))
                if (msPlayed < 30_000L) continue
                val artist = row.optString("artistName").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    ?: row.optString("master_metadata_album_artist_name").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    ?: continue
                val title = row.optString("trackName").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    ?: row.optString("master_metadata_track_name").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    ?: continue
                val key = "sp_hist_${title.lowercase(Locale.ROOT)}_${artist.lowercase(Locale.ROOT)}".hashCode().toString()
                outEvents += ListeningEvent(
                    trackId = key,
                    artist = artist,
                    title = title,
                    action = "complete",
                    listenedMs = msPlayed,
                    durationMs = msPlayed,
                    atMs = now - ((arr.length() - i) * 60_000L)
                )
            }
        }
    }
}

object SpotifyCustomOAuth {
    private const val PREFS = "kilo_spotify_custom_oauth"
    private const val REDIRECT_URI = "kilo://spotify-callback"
    private const val SCOPES = "user-library-read user-top-read user-read-recently-played playlist-read-private playlist-read-collaborative"

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun getSavedClientId(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("client_id", "").orEmpty()

    fun getAccessToken(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = prefs.getString("access_token", null)
        val exp = prefs.getLong("expires_at_ms", 0L)
        return if (!token.isNullOrBlank() && System.currentTimeMillis() < exp) token else null
    }

    fun isConnected(context: Context): Boolean = getAccessToken(context) != null

    fun disconnect(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("access_token")
            .remove("refresh_token")
            .remove("expires_at_ms")
            .apply()
    }

    fun launchPkceLogin(context: Context, clientId: String) {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) return
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        val verifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("client_id", cleanId)
            .putString("code_verifier", verifier)
            .apply()

        val authUri = Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", cleanId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("scope", SCOPES)
            .build()

        val intent = Intent(Intent.ACTION_VIEW, authUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    suspend fun handleCallbackUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (uri.scheme != "kilo" || uri.host != "spotify-callback") return@withContext false
        val code = uri.getQueryParameter("code") ?: return@withContext false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val clientId = prefs.getString("client_id", null) ?: return@withContext false
        val verifier = prefs.getString("code_verifier", null) ?: return@withContext false

        return@withContext runCatching {
            val body = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", REDIRECT_URI)
                .add("client_id", clientId)
                .add("code_verifier", verifier)
                .build()
            val req = Request.Builder().url("https://accounts.spotify.com/api/token").post(body).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching false
                val json = JSONObject(resp.body?.string().orEmpty())
                val accessToken = json.optString("access_token")
                if (accessToken.isBlank()) return@runCatching false
                val expiresIn = json.optLong("expires_in", 3600L)
                prefs.edit()
                    .putString("access_token", accessToken)
                    .putString("refresh_token", json.optString("refresh_token"))
                    .putLong("expires_at_ms", System.currentTimeMillis() + (expiresIn - 60L) * 1000L)
                    .apply()
                true
            }
        }.getOrDefault(false)
    }

    suspend fun fetchOAuthLibrary(context: Context): SpotifyZipImportData? = withContext(Dispatchers.IO) {
        val token = getAccessToken(context) ?: return@withContext null
        val tracks = mutableListOf<SpotifyImportTrack>()
        val playlists = mutableListOf<SpotifyImportPlaylist>()
        val artists = mutableSetOf<String>()

        fun getJson(url: String): JSONObject? = runCatching {
            val req = Request.Builder().url(url).addHeader("Authorization", "Bearer $token").get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()

        // Top tracks
        getJson("https://api.spotify.com/v1/me/top/tracks?limit=50")?.optJSONArray("items")?.let { arr ->
            for (i in 0 until arr.length()) {
                parseTrackObj(arr.optJSONObject(i))?.let { tracks += it }
            }
        }
        // Recently played
        getJson("https://api.spotify.com/v1/me/player/recently-played?limit=50")?.optJSONArray("items")?.let { arr ->
            for (i in 0 until arr.length()) {
                parseTrackObj(arr.optJSONObject(i)?.optJSONObject("track"))?.let { tracks += it }
            }
        }
        // Top artists
        getJson("https://api.spotify.com/v1/me/top/artists?limit=30")?.optJSONArray("items")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists += it }
            }
        }
        // User & followed playlists (paginated)
        var nextUrl: String? = "https://api.spotify.com/v1/me/playlists?limit=50"
        var page = 0
        while (nextUrl != null && page < 5) {
            val plJson = getJson(nextUrl) ?: break
            val items = plJson.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val pl = items.optJSONObject(i) ?: continue
                val plId = pl.optString("id").takeIf { it.isNotBlank() } ?: continue
                val plName = pl.optString("name").ifBlank { "Spotify Playlist" }
                val plTracks = mutableListOf<SpotifyImportTrack>()
                var trUrl: String? = "https://api.spotify.com/v1/playlists/$plId/tracks?limit=100"
                var trPage = 0
                while (trUrl != null && trPage < 5) {
                    val trJson = getJson(trUrl) ?: break
                    val trItems = trJson.optJSONArray("items") ?: JSONArray()
                    for (j in 0 until trItems.length()) {
                        parseTrackObj(trItems.optJSONObject(j)?.optJSONObject("track"))?.let { plTracks += it }
                    }
                    trUrl = trJson.optString("next").takeIf { it.isNotBlank() && it != "null" }
                    trPage++
                }
                if (plTracks.isNotEmpty()) {
                    playlists += SpotifyImportPlaylist("oauth_$plId", plName, plTracks)
                }
            }
            nextUrl = plJson.optString("next").takeIf { it.isNotBlank() && it != "null" }
            page++
        }

        SpotifyZipImportData(
            likedTracks = tracks.distinctBy { "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}" },
            playlists = playlists,
            followedArtists = artists.toList(),
            historyEvents = emptyList()
        )
    }

    private fun parseTrackObj(obj: JSONObject?): SpotifyImportTrack? {
        if (obj == null) return null
        val title = obj.optString("name").trim()
        if (title.isBlank()) return null
        val artistsArr = obj.optJSONArray("artists") ?: JSONArray()
        val artist = (0 until artistsArr.length())
            .mapNotNull { artistsArr.optJSONObject(it)?.optString("name")?.trim() }
            .filter { it.isNotBlank() }
            .joinToString(", ")
        if (artist.isBlank()) return null
        val albumObj = obj.optJSONObject("album")
        val albumName = albumObj?.optString("name").orEmpty()
        val coverUrl = albumObj?.optJSONArray("images")?.optJSONObject(0)?.optString("url").orEmpty()
        return SpotifyImportTrack(
            title = title,
            artist = artist,
            album = albumName,
            durationMs = obj.optLong("duration_ms", 0L),
            coverUrl = coverUrl,
            spotifyId = obj.optString("id")
        )
    }
}

object SpotifyWebLibraryFetcher {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWithToken(accessToken: String): SpotifyZipImportData = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) {
            return@withContext SpotifyZipImportData(emptyList(), emptyList(), emptyList(), emptyList())
        }

        fun getJson(url: String): JSONObject? {
            var backoffMs = 800L
            for (attempt in 0..3) {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Accept", "application/json")
                    .header("Accept-Language", Locale.getDefault().toLanguageTag())
                    .header("App-Platform", "WebPlayer")
                    .header("Origin", "https://open.spotify.com")
                    .header("Referer", "https://open.spotify.com/")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                    )
                    .build()
                val res = runCatching {
                    http.newCall(req).execute().use { resp ->
                        if (resp.code == 429 || resp.code in 500..599) {
                            val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()
                            val waitMs = (retryAfterSec?.times(1000L) ?: backoffMs).coerceIn(500L, 15_000L)
                            Thread.sleep(waitMs)
                            return@use null to true
                        }
                        if (!resp.isSuccessful) return@use null to false
                        val body = resp.body?.string().orEmpty()
                        (if (body.isBlank()) null else JSONObject(body)) to false
                    }
                }.getOrElse { null to (attempt < 3) }
                if (res.first != null) return res.first
                if (!res.second) return null
                backoffMs = (backoffMs * 2).coerceAtMost(8000L)
            }
            return null
        }

        val liked = mutableListOf<SpotifyImportTrack>()
        var nextLiked: String? = "https://api.spotify.com/v1/me/tracks?limit=50"
        var likedPages = 0
        while (nextLiked != null && likedPages < 200) {
            val json = getJson(nextLiked) ?: break
            val items = json.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                parseTrack(items.optJSONObject(i)?.optJSONObject("track"))?.let { liked += it }
            }
            nextLiked = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
            likedPages++
        }

        val playlists = mutableListOf<SpotifyImportPlaylist>()
        var nextPl: String? = "https://api.spotify.com/v1/me/playlists?limit=50"
        var plPages = 0
        while (nextPl != null && plPages < 50) {
            val json = getJson(nextPl) ?: break
            val items = json.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val pl = items.optJSONObject(i) ?: continue
                val plId = pl.optString("id").takeIf { it.isNotBlank() } ?: continue
                val plName = pl.optString("name").ifBlank { "Spotify Playlist" }
                val plTracks = mutableListOf<SpotifyImportTrack>()
                var trUrl: String? = "https://api.spotify.com/v1/playlists/$plId/tracks?limit=100"
                var trPages = 0
                while (trUrl != null && trPages < 100) {
                    val trJson = getJson(trUrl) ?: break
                    val trItems = trJson.optJSONArray("items") ?: JSONArray()
                    for (j in 0 until trItems.length()) {
                        parseTrack(trItems.optJSONObject(j)?.optJSONObject("track"))?.let { plTracks += it }
                    }
                    trUrl = trJson.optString("next").takeIf { it.isNotBlank() && it != "null" }
                    trPages++
                }
                if (plTracks.isEmpty()) {
                    val embedPl = SpotifyLinkImporter.fetch("https://open.spotify.com/playlist/$plId")
                        ?.playlists?.firstOrNull()?.tracks.orEmpty()
                    plTracks += embedPl
                }
                if (plTracks.isNotEmpty()) {
                    playlists += SpotifyImportPlaylist("sp_web_$plId", plName, plTracks)
                }
            }
            nextPl = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
            plPages++
        }

        SpotifyZipImportData(
            likedTracks = liked.distinctBy { "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}" },
            playlists = playlists,
            followedArtists = emptyList(),
            historyEvents = emptyList()
        )
    }

    private fun parseTrack(obj: JSONObject?): SpotifyImportTrack? {
        if (obj == null) return null
        val title = obj.optString("name").trim()
        if (title.isBlank()) return null
        val artistsArr = obj.optJSONArray("artists") ?: JSONArray()
        val artist = (0 until artistsArr.length())
            .mapNotNull { artistsArr.optJSONObject(it)?.optString("name")?.trim() }
            .filter { it.isNotBlank() }
            .joinToString(", ")
        if (artist.isBlank()) return null
        val albumObj = obj.optJSONObject("album")
        val albumName = albumObj?.optString("name").orEmpty()
        val coverUrl = albumObj?.optJSONArray("images")?.optJSONObject(0)?.optString("url").orEmpty()
        return SpotifyImportTrack(
            title = title,
            artist = artist,
            album = albumName,
            durationMs = obj.optLong("duration_ms", 0L),
            coverUrl = coverUrl,
            spotifyId = obj.optString("id")
        )
    }
}
