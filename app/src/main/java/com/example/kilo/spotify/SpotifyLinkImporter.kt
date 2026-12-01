package com.example.kilo.spotify

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Resolves public Spotify playlist, album, and track links via Spotify's embed endpoint
 * (__NEXT_DATA__ JSON) and paginates api.spotify.com when an anonymous session token is present.
 */
object SpotifyLinkImporter {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val linkRegex = Regex(
        """(?:https?://(?:open|play)\.spotify\.com/(?:intl-[a-z]{2}/)?|spotify:)(playlist|album|track)[/:]([A-Za-z0-9]+)""",
        RegexOption.IGNORE_CASE
    )

    private val shortLinkRegex = Regex(
        """https?://(?:spotify\.link|spotify\.app\.link)/[A-Za-z0-9_-]+""",
        RegexOption.IGNORE_CASE
    )

    fun isSpotifyLink(input: String): Boolean {
        val trimmed = input.trim()
        return linkRegex.containsMatchIn(trimmed) || shortLinkRegex.containsMatchIn(trimmed)
    }

    private fun resolveShortLinkIfNeeded(urlOrUri: String): String {
        val trimmed = urlOrUri.trim()
        if (linkRegex.containsMatchIn(trimmed) || !shortLinkRegex.containsMatchIn(trimmed)) {
            return trimmed
        }
        return runCatching {
            val req = Request.Builder()
                .url(trimmed)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                )
                .build()
            http.newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(trimmed)
    }

    fun fetch(urlOrUri: String): SpotifyZipImportData? {
        val resolvedInput = resolveShortLinkIfNeeded(urlOrUri)
        val match = linkRegex.find(resolvedInput) ?: return null
        val type = match.groupValues[1].lowercase()
        val id = match.groupValues[2]

        val embedUrl = "https://open.spotify.com/embed/$type/$id"
        val html = httpGet(embedUrl) ?: return null
        val nextDataRaw = extractNextDataJson(html) ?: return null
        val root = JSONObject(nextDataRaw)

        val pageProps = root.optJSONObject("props")?.optJSONObject("pageProps") ?: return null
        val state = pageProps.optJSONObject("state") ?: return null
        val entity = state.optJSONObject("data")?.optJSONObject("entity") ?: return null

        val title = entity.optString("name")
            .ifBlank { entity.optString("title") }
            .ifBlank { "Spotify ${type.replaceFirstChar { it.uppercaseChar() }}" }

        val accessToken = state.optJSONObject("settings")
            ?.optJSONObject("session")
            ?.optString("accessToken")
            ?.takeIf { it.isNotBlank() }

        val coverUrl = entity.optJSONObject("coverArt")
            ?.optJSONArray("sources")
            ?.optJSONObject(0)
            ?.optString("url")
            .orEmpty()

        val tracks = mutableListOf<SpotifyImportTrack>()
        if (accessToken != null && (type == "playlist" || type == "album")) {
            fetchPaginatedApiTracks(type, id, title, coverUrl, accessToken, tracks)
        }

        if (tracks.isEmpty()) {
            parseEmbedTrackList(entity, title, coverUrl, tracks)
        }

        if (tracks.isEmpty() && type == "track") {
            val artistsArr = entity.optJSONArray("artists")
            val artistStr = if (artistsArr != null) {
                (0 until artistsArr.length()).mapNotNull { i ->
                    artistsArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
                }.joinToString(", ")
            } else {
                entity.optString("subtitle")
            }
            if (title.isNotBlank()) {
                tracks += SpotifyImportTrack(
                    title = title,
                    artist = artistStr,
                    album = "",
                    durationMs = entity.optLong("duration", 0L),
                    coverUrl = coverUrl,
                    spotifyId = id
                )
            }
        }

        if (tracks.isEmpty()) return null
        return SpotifyZipImportData(
            likedTracks = emptyList(),
            playlists = listOf(SpotifyImportPlaylist("sp_link_${type}_$id", title, tracks)),
            followedArtists = emptyList(),
            historyEvents = emptyList()
        )
    }

    private fun fetchPaginatedApiTracks(
        type: String,
        id: String,
        albumTitle: String,
        fallbackCover: String,
        token: String,
        out: MutableList<SpotifyImportTrack>
    ) {
        var offset = 0
        val limit = if (type == "playlist") 100 else 50
        while (offset < 1000) {
            val endpoint = if (type == "playlist") {
                "https://api.spotify.com/v1/playlists/$id/tracks?limit=$limit&offset=$offset"
            } else {
                "https://api.spotify.com/v1/albums/$id/tracks?limit=$limit&offset=$offset"
            }
            val body = httpGet(endpoint, token) ?: break
            val json = runCatching { JSONObject(body) }.getOrNull() ?: break
            val items = json.optJSONArray("items") ?: break
            if (items.length() == 0) break

            for (i in 0 until items.length()) {
                val entry = items.optJSONObject(i) ?: continue
                val trackObj = if (type == "playlist") entry.optJSONObject("track") ?: continue else entry
                val name = trackObj.optString("name").trim()
                if (name.isBlank()) continue
                val artistsArr = trackObj.optJSONArray("artists")
                val artistNames = if (artistsArr != null) {
                    (0 until artistsArr.length()).mapNotNull { a ->
                        artistsArr.optJSONObject(a)?.optString("name")?.takeIf { it.isNotBlank() }
                    }.joinToString(", ")
                } else ""
                val albumObj = trackObj.optJSONObject("album")
                val cover = albumObj?.optJSONArray("images")?.optJSONObject(0)?.optString("url")
                    ?.takeIf { it.isNotBlank() } ?: fallbackCover
                out += SpotifyImportTrack(
                    title = name,
                    artist = artistNames,
                    album = albumObj?.optString("name").orEmpty().ifBlank { if (type == "album") albumTitle else "" },
                    durationMs = trackObj.optLong("duration_ms", 0L),
                    coverUrl = cover,
                    spotifyId = trackObj.optString("id")
                )
            }
            if (items.length() < limit) break
            offset += limit
        }
    }

    private fun parseEmbedTrackList(
        entity: JSONObject,
        albumTitle: String,
        fallbackCover: String,
        out: MutableList<SpotifyImportTrack>
    ) {
        val list = entity.optJSONArray("trackList")
            ?: entity.optJSONObject("tracks")?.optJSONArray("items")
            ?: return
        for (i in 0 until list.length()) {
            val raw = list.optJSONObject(i) ?: continue
            val item = raw.optJSONObject("track") ?: raw
            val name = item.optString("title").ifBlank { item.optString("name") }.trim()
            if (name.isBlank()) continue
            val artistsArr = item.optJSONArray("artists")
            val artist = if (artistsArr != null) {
                (0 until artistsArr.length()).mapNotNull { a ->
                    artistsArr.optJSONObject(a)?.optString("name")?.takeIf { it.isNotBlank() }
                }.joinToString(", ")
            } else {
                item.optString("subtitle").replace('\u00A0', ' ').trim()
            }
            val uri = item.optString("uri")
            val trackId = item.optString("id").ifBlank { uri.substringAfterLast(':', "") }
            val cover = item.optJSONObject("album")?.optJSONArray("images")?.optJSONObject(0)?.optString("url")
                ?.takeIf { it.isNotBlank() } ?: fallbackCover
            out += SpotifyImportTrack(
                title = name,
                artist = artist,
                album = item.optJSONObject("album")?.optString("name").orEmpty().ifBlank { albumTitle },
                durationMs = item.optLong("duration", item.optLong("duration_ms", 0L)),
                coverUrl = cover,
                spotifyId = trackId
            )
        }
    }

    private fun extractNextDataJson(html: String): String? {
        val marker = """id="__NEXT_DATA__""""
        val idx = html.indexOf(marker)
        if (idx < 0) return null
        val start = html.indexOf('>', idx)
        if (start < 0) return null
        val end = html.indexOf("</script>", start + 1)
        if (end < 0) return null
        return html.substring(start + 1, end).trim()
    }

    private fun httpGet(url: String, bearerToken: String? = null): String? {
        val builder = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            )
        if (!bearerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $bearerToken")
        }
        return runCatching {
            http.newCall(builder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }
}
