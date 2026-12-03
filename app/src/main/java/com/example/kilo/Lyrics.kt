package com.example.kilo

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import com.example.kilo.lyrics.LyricsManager
import com.example.kilo.lyrics.models.LyricsLine
import com.example.kilo.companion.SongItemClean
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import kotlin.math.abs
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val endTimeMs: Long = -1L,
    val words: List<com.example.kilo.lyrics.models.WordTimestamp> = emptyList()
)

data class NormalizedQuery(
    val cleanTitle: String,
    val primaryArtist: String,
    val fullArtist: String
)

fun normalizeLyricsQuery(rawTitle: String, rawArtist: String): NormalizedQuery {
    var title = rawTitle.trim()

    // 1. Clean Track Title
    val bracketRegex = Regex("""(?i)\s*[\(\[](?:from\s+["'].*?["']|official\s+video|official\s+audio|official|audio|lyrical|lyric\s+video|remastered.*?|feat\..*?|ft\..*?|full\s+song|video\s+song)[\)\]]""")
    title = bracketRegex.replace(title, "")

    val featRegex = Regex("""(?i)\s*[\(\[]?\b(?:feat|ft)\.?\s+.*?[\)\]]?""")
    title = featRegex.replace(title, "")

    val trailingTagRegex = Regex("""(?i)\s*[-|]\s*(?:from\s+["'].*?["']|official.*?|full\s+song|lyric.*|lrc.*|audio.*).*$""")
    title = trailingTagRegex.replace(title, "")

    title = title.replace(Regex("""\s*[-|]\s*$"""), "").trim()
    if (title.isBlank()) title = rawTitle.trim()

    // 2. Clean Primary Artist
    val fullArtist = rawArtist.trim()
    val artistDelimiters = Regex("""(?i)\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|\bx\b)\s*""")
    val primaryArtist = fullArtist.split(artistDelimiters).firstOrNull { it.isNotBlank() }?.trim() ?: fullArtist

    return NormalizedQuery(title, primaryArtist, fullArtist)
}

/** Tries multiple lyric providers in order. Network work always runs off the caller's main thread. */
object LyricsRepository {
    private const val TAG = "KiloLyrics"
    private const val ORDER_KEY = "lyrics_provider_order"
    private const val SPOTIFY_API_BASE_URL_KEY = "spotify_lyrics_api_base_url"
    private const val TRANSLATE_LYRICS_KEY = "lyrics_translate_enabled"
    data class Provider(val id: String, val title: String)
    val providers = listOf(
        Provider("lrclib", "LRCLIB"),
        Provider("youtube_music", "YouTube Music"),
        Provider("paxsenix", "Paxsenix"),
        Provider("kugou", "KuGou"),
        Provider("lyrics_ovh", "Lyrics.ovh"),
        Provider("spotify_lyrics_api", "Spotify Lyrics API (self-hosted)")
    )
    private val cache = java.util.Collections.synchronizedMap(
        object : java.util.LinkedHashMap<String, List<LyricLine>>(100, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LyricLine>>?): Boolean = size > 100
        }
    )
    @Volatile private var appContext: Context? = null

    fun providerOrder(context: Context): List<String> {
        appContext = context.applicationContext
        val saved = context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
            .getString(ORDER_KEY, null)?.split(',').orEmpty()
        return (saved.filter { id -> providers.any { it.id == id } } + providers.map { it.id })
            .distinct()
    }

    fun saveProviderOrder(context: Context, order: List<String>) {
        appContext = context.applicationContext
        val normalized = (order.filter { id -> providers.any { it.id == id } } + providers.map { it.id }).distinct()
        context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE).edit()
            .putString(ORDER_KEY, normalized.joinToString(",")).apply()
        cache.clear()
    }

    fun spotifyApiBaseUrl(context: Context): String {
        appContext = context.applicationContext
        return context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
            .getString(SPOTIFY_API_BASE_URL_KEY, "").orEmpty()
    }

    /** The API's SP_DC credential remains on the user's own server and is never stored in KILO. */
    fun saveSpotifyApiBaseUrl(context: Context, value: String): Boolean {
        val input = value.trim().trimEnd('/')
        if (input.isNotEmpty()) {
            val url = runCatching { URL(input) }.getOrNull() ?: return false
            val secure = url.protocol.equals("https", ignoreCase = true)
            val localHttp = url.protocol.equals("http", ignoreCase = true) &&
                url.host.lowercase() in setOf("localhost", "127.0.0.1", "10.0.2.2", "::1")
            if ((!secure && !localHttp) || url.userInfo != null || url.query != null || url.ref != null) return false
        }
        appContext = context.applicationContext
        context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE).edit()
            .putString(SPOTIFY_API_BASE_URL_KEY, input)
            .apply()
        cache.clear()
        return true
    }

    private val lookupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, Deferred<List<LyricLine>>>()

    suspend fun find(song: SongItemClean): List<LyricLine> {
        val key = cacheKey(song)
        cache[key]?.filter { it.timeMs >= 0L }?.takeIf { it.isNotEmpty() }?.let { return it }
        return lookup(song, key).await()
    }

    fun cached(song: SongItemClean): List<LyricLine> = cache[cacheKey(song)].orEmpty()

    /** Starts a background lookup as soon as playback begins, so opening Lyrics is not the fetch trigger. */
    fun prefetch(song: SongItemClean) {
        val key = cacheKey(song)
        if (cache[key]?.isNotEmpty() == true) return
        lookup(song, key)
    }

    private fun cacheKey(song: SongItemClean) =
        song.title.trim().lowercase() + "|" + song.artist.trim().lowercase() + "|" + song.spotifyTrackId.trim()

    private fun lookup(song: SongItemClean, key: String): Deferred<List<LyricLine>> {
        inFlight[key]?.let { return it }
        val created = lookupScope.async(start = CoroutineStart.LAZY) {
            loadFromProviders(song, key)
        }
        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null) {
            created.cancel()
            return existing
        }
        created.invokeOnCompletion { inFlight.remove(key, created) }
        created.start()
        return created
    }

    fun saveManualLyrics(context: Context, videoId: String, lrcText: String) {
        val id = videoId.ifBlank { return }
        if (lrcText.isBlank()) return
        context.getSharedPreferences("kilo_manual_lyrics", Context.MODE_PRIVATE).edit()
            .putString(id, lrcText)
            .apply()
        val parsed = parse(lrcText)
        if (parsed.isNotEmpty()) {
            cache[id] = parsed
        }
    }

    fun getManualLyrics(context: Context, videoId: String): List<LyricLine>? {
        val id = videoId.ifBlank { return null }
        val saved = context.getSharedPreferences("kilo_manual_lyrics", Context.MODE_PRIVATE)
            .getString(id, null) ?: return null
        return parse(saved).takeIf { it.isNotEmpty() }
    }

    data class LrclibSearchResult(
        val id: Long,
        val trackName: String,
        val artistName: String,
        val albumName: String,
        val durationSec: Int,
        val isSynced: Boolean,
        val syncedLyrics: String,
        val plainLyrics: String
    )

    suspend fun searchLrclib(titleQuery: String, artistQuery: String): List<LrclibSearchResult> = withContext(Dispatchers.IO) {
        val q = "$titleQuery $artistQuery".trim()
        if (q.isBlank()) return@withContext emptyList()
        val searchUrl = "https://lrclib.net/api/search?q=${enc(q)}"
        val rows = runCatching { request(searchUrl) as? org.json.JSONArray }.getOrNull()
            ?: return@withContext emptyList()

        (0 until minOf(rows.length(), 20)).mapNotNull { i ->
            val obj = rows.optJSONObject(i) ?: return@mapNotNull null
            val synced = obj.optString("syncedLyrics").trim()
            val plain = obj.optString("plainLyrics").trim()
            if (synced.isBlank() && plain.isBlank()) return@mapNotNull null
            LrclibSearchResult(
                id = obj.optLong("id", 0L),
                trackName = obj.optString("trackName", "Unknown"),
                artistName = obj.optString("artistName", "Unknown"),
                albumName = obj.optString("albumName", ""),
                durationSec = obj.optInt("duration", 0),
                isSynced = synced.isNotBlank(),
                syncedLyrics = synced,
                plainLyrics = plain
            )
        }
    }

    private suspend fun loadFromProviders(song: SongItemClean, key: String): List<LyricLine> =
        withContext(Dispatchers.IO) {
            val vId = song.videoId.ifBlank { song.id }
            appContext?.let { ctx ->
                val manual = getManualLyrics(ctx, vId)
                if (!manual.isNullOrEmpty()) {
                    cache[key] = manual
                    return@withContext manual
                }
            }

            cache[key]?.filter { it.timeMs >= 0L || it.text.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
            val startedAt = SystemClock.elapsedRealtime()

            val norm = normalizeLyricsQuery(song.title, song.artist)

            // Tier 1: LRCLIB Exact Match
            val tier1 = findLrclibExact(song, norm)
            if (tier1.isNotEmpty()) {
                cache[key] = tier1
                Log.i(TAG, "lyricsReady tier=1 provider=lrclib_exact lines=${tier1.size}")
                return@withContext tier1
            }

            // Tier 2: LRCLIB Fuzzy Search
            val tier2 = findLrclibFuzzy(song, norm)
            if (tier2.isNotEmpty()) {
                cache[key] = tier2
                Log.i(TAG, "lyricsReady tier=2 provider=lrclib_fuzzy lines=${tier2.size}")
                return@withContext tier2
            }

            // Tier 3: YouTube Music Innertube Lyrics
            val tier3 = YtRepo.fetchLyrics(song)
            if (tier3.isNotEmpty()) {
                cache[key] = tier3
                Log.i(TAG, "lyricsReady tier=3 provider=youtube_music lines=${tier3.size}")
                return@withContext tier3
            }

            // Tier 4: Lyrics.ovh Plain-Text Fallback
            val tier4 = findLyricsOvhNormalized(song, norm)
            if (tier4.isNotEmpty()) {
                cache[key] = tier4
                Log.i(TAG, "lyricsReady tier=4 provider=lyrics_ovh lines=${tier4.size}")
                return@withContext tier4
            }

            // Fallback: Paxsenix / KuGou / Spotify API
            val pax = runCatching { findPaxsenix(song) }.getOrDefault(emptyList())
            if (pax.isNotEmpty()) {
                cache[key] = pax
                return@withContext pax
            }

            val kg = runCatching { findKugou(song) }.getOrDefault(emptyList())
            if (kg.isNotEmpty()) {
                cache[key] = kg
                return@withContext kg
            }

            val sp = runCatching { findSpotifyLyricsApi(song) }.getOrDefault(emptyList())
            if (sp.isNotEmpty()) {
                cache[key] = sp
                return@withContext sp
            }

            Log.i(TAG, "lyricsNotFound key=${key.hashCode()} totalDurationMs=${SystemClock.elapsedRealtime() - startedAt}")
            emptyList()
        }

    private fun candidateScore(song: SongItemClean, lines: List<LyricLine>): Long {
        val timed = lines.asSequence()
            .filter { it.timeMs >= 0L && it.text.isNotBlank() }
            .sortedBy { it.timeMs }
            .toList()
        if (timed.isEmpty()) return Long.MIN_VALUE
        val duration = song.durationMs
        val withinTrack = timed.filter { duration <= 0L || it.timeMs <= duration + 10_000L }
        if (withinTrack.isEmpty()) return Long.MIN_VALUE
        val firstMs = withinTrack.first().timeMs
        val coveragePermille = if (duration > 0L) {
            (withinTrack.last().timeMs * 1_000L / duration).coerceIn(0L, 1_000L)
        } else 0L
        return withinTrack.size * 100L + coveragePermille - firstMs / 10L
    }

    private fun hasCompleteOpening(song: SongItemClean, lines: List<LyricLine>): Boolean {
        val timed = lines.asSequence()
            .filter { it.timeMs >= 0L && it.text.isNotBlank() }
            .sortedBy { it.timeMs }
            .toList()
        if (timed.isEmpty() || timed.first().timeMs > 15_000L) return false
        val minimumLines = if (song.durationMs in 1L..180_000L) 4 else 8
        val duration = song.durationMs
        val lastLine = timed.last().timeMs
        val minimumCoverage = if (duration > 0L) duration / 3L else 0L
        return timed.size >= minimumLines && (duration <= 0L || lastLine >= minimumCoverage)
    }

    @Volatile private var activeOrder: List<String>? = null

    private fun providerOrderForLookup(): List<String> = activeOrder ?: providers.map { it.id }

    /** Call from the settings screen and at app startup so the saved order controls lookup priority. */
    fun loadProviderOrder(context: Context): List<String> = providerOrder(context).also { activeOrder = it }

    fun updateProviderOrder(context: Context, order: List<String>) {
        saveProviderOrder(context, order)
        activeOrder = providerOrder(context)
    }

    fun isTranslateEnabled(context: Context): Boolean {
        return context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
            .getBoolean(TRANSLATE_LYRICS_KEY, false)
    }

    fun setTranslateEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE).edit()
            .putBoolean(TRANSLATE_LYRICS_KEY, enabled).apply()
        cache.clear()
    }

    suspend fun translateLyrics(lines: List<LyricsLine>, targetLang: String = "en"): List<LyricsLine> =
        withContext(Dispatchers.IO) {
            if (lines.isEmpty()) return@withContext lines
            val texts = lines.map { it.content.trim() }.filter(String::isNotBlank).distinct()
            if (texts.isEmpty()) return@withContext lines
            val translatedMap = translateBatch(texts, targetLang)
            lines.map { line ->
                val translated = translatedMap[line.content.trim()]
                if (translated != null && translated != line.content.trim()) {
                    line.copy(content = translated)
                } else line
            }
        }

    private suspend fun translateBatch(texts: List<String>, targetLang: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            val result = mutableMapOf<String, String>()
            // Use MyMemory translation API (free, no key needed for small amounts)
            val chunkSize = 10
            for (chunk in texts.chunked(chunkSize)) {
                val query = chunk.map { URLEncoder.encode(it, "UTF-8") }.joinToString("|")
                val url = "https://api.mymemory.translated.net/get?q=$query&langpair=auto|$targetLang&de=a@b.c"
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000; readTimeout = 10000
                    setRequestProperty("User-Agent", "Kilo Android Music Player (lyrics translate)")
                }
                try {
                    if (connection.responseCode in 200..299) {
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(body)
                        val matches = json.optJSONArray("matches")
                        if (matches != null) {
                            for (i in 0 until matches.length()) {
                                val match = matches.optJSONObject(i)
                                val translation = match?.optString("translation") ?: ""
                                val original = match?.optString("segment") ?: ""
                                if (translation.isNotBlank() && original.isNotBlank()) {
                                    result[original.trim()] = translation.trim()
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Translation batch failed: ${e.message}")
                } finally {
                    connection.disconnect()
                }
            }
            result
        }

    private fun findBetterLyrics(song: SongItemClean): List<LyricLine> {
        if (song.title.isBlank() || song.artist.isBlank()) return emptyList()
        val query = "s=${enc(song.title)}&a=${enc(song.artist)}&al=${enc(song.album)}&d=${song.durationMs.coerceAtLeast(0L) / 1000}"
        val response = request("https://api.betterlyrics.org/getLyrics?$query") as? JSONObject ?: return emptyList()
        return parseTtml(response.optString("ttml").takeIf(String::isNotBlank) ?: response.optString("lyrics"))
    }

    private fun findPaxsenix(song: SongItemClean): List<LyricLine> {
        if (song.title.isBlank()) return emptyList()
        val query = enc(listOf(song.artist, song.title).filter(String::isNotBlank).joinToString(" - "))
        // The public Lyrically API exposes Spotify search and lyrics routes; tolerate its
        // evolving response wrappers and move on cleanly when the hosted service is unavailable.
        val search = runCatching { request("https://lyrics.paxsenix.org/spotify/search?q=$query") }.getOrNull()
            ?: runCatching { request("https://lyrics.paxsenix.org/spotify/search?query=$query") }.getOrNull()
        val spotifyUrl = search?.let(::findSpotifyUrl)
        val candidates = buildList {
            add("https://lyrics.paxsenix.org/spotify/lyrics?query=$query")
            add("https://lyrics.paxsenix.org/spotify/lyrics?q=$query")
            if (spotifyUrl != null) add("https://lyrics.paxsenix.org/spotify/lyrics?url=${enc(spotifyUrl)}")
        }
        for (url in candidates) {
            val payload = runCatching { request(url) as? JSONObject }.getOrNull() ?: continue
            parsePaxLyrics(payload).takeIf { it.isNotEmpty() }?.let { return it }
        }
        return emptyList()
    }

    private fun findSpotifyUrl(root: Any): String? {
        val nodes = mutableListOf<JSONObject>()
        collectObjects(root, nodes)
        for (node in nodes) {
            val url = node.optJSONObject("external_urls")?.optString("spotify")
                ?: node.optString("url").takeIf { it.contains("open.spotify.com/track/") }
            if (!url.isNullOrBlank() && url.contains("open.spotify.com/track/")) return url
            val id = node.optString("id")
            if (id.matches(Regex("[A-Za-z0-9]{22}"))) return "https://open.spotify.com/track/$id"
        }
        return null
    }

    private fun collectObjects(value: Any?, out: MutableList<JSONObject>) {
        when (value) {
            is JSONObject -> {
                out += value
                val keys = value.keys()
                while (keys.hasNext()) collectObjects(value.opt(keys.next()), out)
            }
            is org.json.JSONArray -> for (i in 0 until value.length()) collectObjects(value.opt(i), out)
        }
    }

    private fun parsePaxLyrics(root: JSONObject): List<LyricLine> {
        val lines = root.optJSONArray("lines")
            ?: root.optJSONObject("data")?.optJSONArray("lines")
            ?: root.optJSONObject("lyrics")?.optJSONArray("lines")
        if (lines != null) {
            return (0 until lines.length()).mapNotNull { i ->
                val line = lines.optJSONObject(i) ?: return@mapNotNull null
                val text = line.optString("words", line.optString("text")).trim()
                val tag = line.optString("timeTag", line.optString("time")).trim()
                val time = parseTimeTag(tag)
                if (text.isBlank() || time == null) null else LyricLine(time, text)
            }
        }
        val text = root.optString("lyrics").ifBlank { root.optJSONObject("data")?.optString("lyrics").orEmpty() }
        return parse(text)
    }

    private fun parseTimeTag(value: String): Long? {
        val parts = value.trim().split(':')
        if (parts.size < 2) return value.toLongOrNull()
        val seconds = parts.last().replace(',', '.').toDoubleOrNull() ?: return null
        val minutes = parts[parts.lastIndex - 1].toLongOrNull() ?: return null
        val hours = parts.getOrNull(parts.lastIndex - 2)?.toLongOrNull() ?: 0L
        return ((hours * 3600 + minutes * 60) * 1000 + (seconds * 1000).toLong())
    }

    private fun parseTtml(ttml: String): List<LyricLine> {
        if (ttml.isBlank()) return emptyList()
        return runCatching {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(ttml.reader())
            val output = mutableListOf<LyricLine>()
            var inParagraph = false
            var startMs = -1L
            var endMs = -1L
            var text = StringBuilder()
            var activeSpanStart = -1L
            var activeSpanEnd = -1L
            var activeSpanText = StringBuilder()
            val words = mutableListOf<com.example.kilo.lyrics.models.WordTimestamp>()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> if (parser.name.equals("p", true)) {
                        inParagraph = true
                        startMs = parseTtmlTime(parser.getAttributeValue(null, "begin").orEmpty())
                        endMs = parseTtmlTime(parser.getAttributeValue(null, "end").orEmpty())
                        text = StringBuilder()
                        words.clear()
                    } else if (inParagraph && parser.name.equals("span", true)) {
                        activeSpanStart = parseTtmlTime(parser.getAttributeValue(null, "begin").orEmpty())
                        activeSpanEnd = parseTtmlTime(parser.getAttributeValue(null, "end").orEmpty())
                        activeSpanText = StringBuilder()
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inParagraph) {
                        text.append(parser.text)
                        if (activeSpanStart >= 0L) activeSpanText.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> when {
                        inParagraph && parser.name.equals("span", true) -> {
                            val tokens = activeSpanText.toString().replace(Regex("\\s+"), " ").trim()
                                .split(' ').filter(String::isNotBlank)
                            if (tokens.isNotEmpty() && activeSpanStart >= 0L && activeSpanEnd > activeSpanStart) {
                                val weights = tokens.map { it.length.coerceAtLeast(1).toDouble() }
                                val total = weights.sum().coerceAtLeast(1.0)
                                var wordCursor = activeSpanStart
                                tokens.forEachIndexed { index, token ->
                                    val wordEnd = if (index == tokens.lastIndex) activeSpanEnd else
                                        (wordCursor + ((activeSpanEnd - activeSpanStart) * weights[index] / total).toLong())
                                            .coerceAtMost(activeSpanEnd)
                                    words += com.example.kilo.lyrics.models.WordTimestamp(token, wordCursor, wordEnd)
                                    wordCursor = wordEnd
                                }
                            }
                            activeSpanStart = -1L
                            activeSpanEnd = -1L
                            activeSpanText = StringBuilder()
                        }
                        inParagraph && parser.name.equals("p", true) -> {
                            val line = text.toString().replace(Regex("\\s+"), " ").trim()
                            if (line.isNotBlank()) output += LyricLine(startMs, line, endMs, words.toList())
                            inParagraph = false
                        }
                    }
                }
                event = parser.next()
            }
            output.sortedBy { it.timeMs }
        }.onFailure { Log.w(TAG, "Could not parse Better Lyrics TTML", it) }.getOrDefault(emptyList())
    }

    private fun parseTtmlTime(value: String): Long {
        val raw = value.trim()
        if (raw.endsWith("ms")) return raw.removeSuffix("ms").toDoubleOrNull()?.toLong() ?: -1L
        if (raw.endsWith("s") && !raw.contains(':')) return raw.removeSuffix("s").toDoubleOrNull()?.times(1000)?.toLong() ?: -1L
        return parseTimeTag(raw) ?: -1L
    }

    private fun findLrclibExact(song: SongItemClean, norm: NormalizedQuery): List<LyricLine> {
        if (norm.cleanTitle.isBlank() || norm.primaryArtist.isBlank()) return emptyList()
        val durationSec = (song.durationMs / 1000).toInt()
        val url = "https://lrclib.net/api/get?track_name=${enc(norm.cleanTitle)}&artist_name=${enc(norm.primaryArtist)}&duration=$durationSec"
        val response = runCatching { request(url) as? JSONObject }.getOrNull() ?: return emptyList()

        val synced = response.optString("syncedLyrics").trim()
        if (synced.isNotBlank()) {
            val parsed = parse(synced)
            if (parsed.isNotEmpty()) return parsed
        }

        val plain = response.optString("plainLyrics").trim()
        if (plain.isNotBlank()) {
            return plain.lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { LyricLine(-1L, it) }
                .toList()
        }

        return emptyList()
    }

    private fun findLrclibFuzzy(song: SongItemClean, norm: NormalizedQuery): List<LyricLine> {
        if (norm.cleanTitle.isBlank()) return emptyList()
        val durationSec = (song.durationMs / 1000).toInt()

        var searchUrl = "https://lrclib.net/api/search?track_name=${enc(norm.cleanTitle)}&artist_name=${enc(norm.primaryArtist)}"
        var rows = runCatching { request(searchUrl) as? org.json.JSONArray }.getOrNull()

        if (rows == null || rows.length() == 0) {
            val q = "${norm.cleanTitle} ${norm.primaryArtist}".trim()
            searchUrl = "https://lrclib.net/api/search?q=${enc(q)}"
            rows = runCatching { request(searchUrl) as? org.json.JSONArray }.getOrNull()
        }

        if (rows == null || rows.length() == 0) return emptyList()

        val candidates = (0 until minOf(rows.length(), 20)).mapNotNull { rows.optJSONObject(it) }

        var bestCandidate: JSONObject? = null
        var maxScore = -1

        for (cand in candidates) {
            val synced = cand.optString("syncedLyrics").trim()
            val plain = cand.optString("plainLyrics").trim()
            if (synced.isBlank() && plain.isBlank()) continue

            var score = 0
            if (synced.isNotBlank()) score += 30 else if (plain.isNotBlank()) score += 10

            val candDuration = cand.optInt("duration", 0)
            if (durationSec > 0 && candDuration > 0) {
                val diff = abs(candDuration - durationSec)
                if (diff <= 5) score += 40
                else if (diff <= 12) score += 20
            }

            val candTitle = cand.optString("trackName").lowercase().trim()
            val candArtist = cand.optString("artistName").lowercase().trim()

            if (candTitle.contains(norm.cleanTitle.lowercase()) || norm.cleanTitle.lowercase().contains(candTitle)) {
                score += 20
            }
            if (candArtist.contains(norm.primaryArtist.lowercase()) || norm.fullArtist.lowercase().contains(candArtist)) {
                score += 20
            }

            if (score >= 45 && score > maxScore) {
                maxScore = score
                bestCandidate = cand
            }
        }

        val selected = bestCandidate ?: return emptyList()
        val synced = selected.optString("syncedLyrics").trim()
        if (synced.isNotBlank()) {
            val parsed = parse(synced)
            if (parsed.isNotEmpty()) return parsed
        }

        val plain = selected.optString("plainLyrics").trim()
        if (plain.isNotBlank()) {
            return plain.lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { LyricLine(-1L, it) }
                .toList()
        }

        return emptyList()
    }

    /**
     * KuGou's public web endpoints are undocumented and may change or reject requests.
     * This adapter is best-effort and only consumes lyric text; it never resolves audio URLs.
     */
    private fun findKugou(song: SongItemClean): List<LyricLine> {
        if (song.title.isBlank()) return emptyList()
        val keyword = listOf(song.artist, song.title).filter(String::isNotBlank).joinToString(" - ")
        val searchUrl = "https://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=${enc(keyword)}&page=1&pagesize=5"
        val search = request(searchUrl) as? JSONObject ?: return emptyList()
        val candidates = search.optJSONObject("data")?.optJSONArray("info") ?: return emptyList()
        val expectedDuration = song.durationMs / 1000
        val candidate = (0 until candidates.length()).mapNotNull { candidates.optJSONObject(it) }
            .filter { it.optString("hash").isNotBlank() }
            .maxByOrNull { row ->
                val title = row.optString("songname").trim()
                val artist = row.optString("singername").trim()
                val duration = row.optLong("duration", 0L)
                (if (title.equals(song.title, ignoreCase = true)) 4 else 0) +
                    (if (song.artist.isNotBlank() && artist.contains(song.artist, ignoreCase = true)) 3 else 0) -
                    (if (expectedDuration > 0 && duration > 0) (kotlin.math.abs(duration - expectedDuration) / 15).toInt() else 0)
            } ?: return emptyList()
        val detailUrl = "https://www.kugou.com/yy/index.php?r=play/getdata&hash=${enc(candidate.optString("hash"))}"
        val detail = request(detailUrl) as? JSONObject ?: return emptyList()
        val data = detail.optJSONObject("data") ?: return emptyList()
        val returnedTitle = data.optString("song_name")
        val returnedArtist = data.optString("author_name")
        if (returnedTitle.isNotBlank() && !returnedTitle.equals(song.title, ignoreCase = true)) return emptyList()
        if (song.artist.isNotBlank() && returnedArtist.isNotBlank() &&
            !returnedArtist.contains(song.artist, ignoreCase = true) && !song.artist.contains(returnedArtist, ignoreCase = true)) return emptyList()
        return parse(data.optString("lyrics"))
    }

    /** Lyrics.ovh provides plain text only; use -1 timestamps so the UI won't fake sync or seek. */
    private fun findLyricsOvhNormalized(song: SongItemClean, norm: NormalizedQuery): List<LyricLine> {
        val artist = norm.primaryArtist.ifBlank { song.artist }
        val title = norm.cleanTitle.ifBlank { song.title }
        if (artist.isBlank() || title.isBlank()) return emptyList()
        val response = runCatching {
            request("https://api.lyrics.ovh/v1/${encPath(artist)}/${encPath(title)}") as? JSONObject
        }.getOrNull() ?: return emptyList()
        return response.optString("lyrics").lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map { LyricLine(-1L, it) }
            .toList()
    }

    /**
     * Optional adapter for the upstream Spotify Lyrics API template. It requires a user's
     * self-hosted endpoint and an explicit Spotify track ID; it never guesses IDs from YT IDs.
     */
    private fun findSpotifyLyricsApi(song: SongItemClean): List<LyricLine> {
        val endpoint = appContext?.let(::spotifyApiBaseUrl)?.trimEnd('/')?.takeIf(String::isNotBlank)
            ?: return emptyList()
        val trackId = spotifyTrackId(song) ?: resolveSpotifyTrackId(song) ?: return emptyList()
        val root = request("$endpoint/?trackid=${enc(trackId)}&format=lrc") as? JSONObject ?: return emptyList()
        if (root.optBoolean("error", false)) return emptyList()
        val syncType = root.optString("syncType").uppercase()
        if (syncType.isNotBlank() && syncType != "LINE_SYNCED") return emptyList()
        val lines = root.optJSONArray("lines")
            ?: root.optJSONObject("data")?.optJSONArray("lines")
            ?: root.optJSONObject("lyrics")?.optJSONArray("lines")
            ?: return emptyList()
        return (0 until lines.length()).mapNotNull { index ->
            val line = lines.optJSONObject(index) ?: return@mapNotNull null
            val text = line.optString("words", line.optString("text")).trim()
            val startMs = line.optString("startTimeMs").toLongOrNull()
                ?: parseTimeTag(line.optString("timeTag"))
                ?: line.optString("time").toLongOrNull()
            if (text.isBlank() || startMs == null || startMs < 0L) null else LyricLine(startMs, text)
        }.sortedBy { it.timeMs }
    }

    private fun spotifyTrackId(song: SongItemClean): String? {
        val candidates = listOf(song.spotifyTrackId, song.id, song.videoId)
        val idPattern = Regex("^[A-Za-z0-9]{22}$")
        for (candidate in candidates) {
            val value = candidate.trim()
            val explicitId = when {
                idPattern.matches(value) -> value
                else -> Regex("^spotify:track:([A-Za-z0-9]{22})$").find(value)?.groupValues?.getOrNull(1)
            }
            val urlId = Regex("open\\.spotify\\.com/track/([A-Za-z0-9]{22})")
                .find(value)?.groupValues?.getOrNull(1)
            val id = explicitId ?: urlId
            if (id != null && idPattern.matches(id)) return id
        }
        return null
    }

    private fun resolveSpotifyTrackId(song: SongItemClean): String? {
        if (song.title.isBlank()) return null
        val query = enc(listOf(song.artist, song.title).filter(String::isNotBlank).joinToString(" - "))
        val search = runCatching {
            request("https://lyrics.paxsenix.org/spotify/search?q=$query") as? JSONObject
        }.getOrNull() ?: runCatching {
            request("https://lyrics.paxsenix.org/spotify/search?query=$query") as? JSONObject
        }.getOrNull() ?: return null
        val url = findSpotifyUrl(search) ?: return null
        return Regex("open\\.spotify\\.com/track/([A-Za-z0-9]{22})")
            .find(url)?.groupValues?.getOrNull(1)
    }

    private fun request(url: String): Any {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000; readTimeout = 4000
            setRequestProperty("User-Agent", "Kilo/3.6.0 (Android Music Player)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (connection.responseCode !in 200..299) error("Lyrics provider HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return if (body.trimStart().startsWith("[")) org.json.JSONArray(body) else JSONObject(body)
        } finally { connection.disconnect() }
    }

    private fun parse(lrc: String): List<LyricLine> {
        val timestamp = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
        return lrc.lineSequence().flatMap { line ->
            val matches = timestamp.findAll(line).toList()
            val text = timestamp.replace(line, "").trim()
            matches.asSequence().map { match ->
                val fraction = match.groupValues[3].let { raw -> when (raw.length) { 1 -> raw.toLongOrNull()?.times(100) ?: 0; 2 -> raw.toLongOrNull()?.times(10) ?: 0; else -> raw.toLongOrNull() ?: 0 } }
                LyricLine((match.groupValues[1].toLong() * 60 + match.groupValues[2].toLong()) * 1000 + fraction, text)
            }
        }.filter { it.text.isNotBlank() }.sortedBy { it.timeMs }.toList()
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun encPath(value: String) = enc(value).replace("+", "%20")
}

@Composable
fun SyncedLyricsOverlay(song: SongItemClean, positionMs: Long, onSeek: (Long) -> Unit, accent: Color, vm: MainViewModel? = null) {
    com.example.kilo.lyrics.ui.LyricsScreen(song, positionMs, accent, onSeek, vm = vm)
}

@Composable
fun CurrentSyncedLyricLine(
    song: SongItemClean,
    positionMs: Long,
    accent: Color,
    onOpenLyrics: () -> Unit
) {
    var lines by remember(song.id) {
        mutableStateOf(LyricsManager.cached(song)?.lines?.map { LyricLine(it.startMs, it.content) }.orEmpty())
    }
    LaunchedEffect(song.id) {
        lines = LyricsManager.find(song)?.lines?.map { LyricLine(it.startMs, it.content) }.orEmpty()
    }
    val currentLine = lines.asSequence()
        .filter { it.timeMs >= 0L && it.timeMs <= positionMs && it.text.isNotBlank() }
        .maxByOrNull { it.timeMs }
        ?: return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onOpenLyrics)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("♫", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            currentLine.text,
            modifier = Modifier.weight(1f),
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text("›", color = Color.White.copy(alpha = 0.76f), fontSize = 22.sp)
    }
}
