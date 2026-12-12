package com.example.kilo.streaming

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.JsonElement
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.InetAddress
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.runCatching

/**
 * Resolves playable googlevideo URLs for a video id.
 * Direct-URL clients (VISIONOS, IOS, ANDROID_VR) are tried first, then fallbacks (TV_SAMSUNG, WEB_EMBEDDED, TV_OLD, TV, WEB_REMIX).
 * Handles signature/n deciphering via PlayerJsSolver.
 */
class StreamResolver(
    private val context: Context,
    private val http: OkHttpClient,
    private val settings: SettingsRepository,
    private val innerTube: InnerTube,
    /** The IPv4-only step's address lookup for network diagnostics. */
    private val ipv4Dns: Dns = Ipv4OnlyDns(),
) {
    /** The API clients: main and IPv4-only for network diagnostics. */
    private val apiHttp: OkHttpClient = http.newBuilder().build()
    private val apiHttp4: OkHttpClient = apiHttp.newBuilder().dns(ipv4Dns).build()
    private fun api(ipv4: Boolean) = if (ipv4) apiHttp4 else apiHttp

    private val solver = PlayerJsSolver(context, http)

    /** Current player JS's signature timestamp. Blocking. */
    fun signatureTimestamp(): Int? = runCatching { solver.currentPlayer().second }
        .onFailure { Log.w(TAG, "Couldn't get YouTube's player JS: $it") }.getOrNull()

    private val cache = ConcurrentHashMap<String, Formats>()
    private val streamCache = ResolvedStreamCache()
    private val inflight = ConcurrentHashMap<String, CompletableFuture<Formats>>()
    private val needsAccount = ConcurrentHashMap.newKeySet<String>()
    private val directRefused = ConcurrentHashMap.newKeySet<String>()
    private val accountRefused = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var iosBlacklistedUntilMs: Long = 0L

    fun blacklistClient(clientName: String) {
        if (clientName.equals("IOS", ignoreCase = true)) {
            iosBlacklistedUntilMs = System.currentTimeMillis() + 24L * 3600_000L
        }
    }

    fun resolveFresh(songId: String, excludeClient: String? = null): StreamInfo {
        val videoId = versionOf(songId) ?: songId
        if (!excludeClient.isNullOrBlank()) blacklistClient(excludeClient)
        invalidate(videoId, refused = true)
        return resolve(videoId)
    }

    init {
        val country = settings.current.contentCountry.uppercase().takeIf { it.matches("""[A-Z]{2}""".toRegex()) }
            ?: Locale.getDefault().country.ifBlank { "US" }
    }

    private fun isMetered(): Boolean {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }

    fun currentQuality(): AudioQuality = qualityNow(premiumInHand = false).quality

    private fun qualityNow(premiumInHand: Boolean): AudioPick.Quality = settings.current.let {
        AudioPick.quality(it.audioQuality, it.cellularQuality, it.lossless, it.dataSaver, isMetered(), premiumInHand)
    }

    fun invalidate(songId: String, refused: Boolean = false) {
        val videoId = versionOf(songId) ?: songId
        streamCache.invalidate(videoId)
        val was = cache.remove(videoId)
        if (refused && was?.via?.startsWith("account") == true) {
            if (accountRefused.add(videoId)) {
                needsAccount -= videoId
                Log.i(TAG, "$videoId: the account's link was refused (${was.via}); trying the other ways first")
            }
            return
        }
        if (refused && !directRefused.add(videoId) && settings.current.isLoggedIn && videoId !in accountRefused) {
            needsAccount += videoId
            Log.i(TAG, "$videoId refused twice: asking as the signed-in account from now on")
        }
    }

    /** Prefetch a song's stream ahead of time. */
    fun prefetch(videoId: String) {
        runCatching { formats(versionOf(videoId) ?: videoId) }
    }

    private fun account() = settings.current.let { "${it.cookie.hashCode()}/${it.authUser}" }

    private fun formats(videoId: String, forVideo: Boolean = false): Formats {
        if (videoId.startsWith("rss:")) throw StreamException("Not a YouTube video")
        cache[videoId]?.let { if (System.currentTimeMillis() < it.expiresAtMs) return it }

        val mine = CompletableFuture<Formats>()
        val running = inflight.putIfAbsent(videoId, mine)
        if (running != null) {
            return try {
                running.get()
            } catch (e: java.util.concurrent.ExecutionException) {
                throw (e.cause as? StreamException) ?: StreamException(e.cause?.message ?: "Couldn't load this track", e.cause)
            }
        }
        try {
            val started = System.nanoTime()
            val f = load(videoId, forVideo)
            val took = (System.nanoTime() - started) / 1_000_000
            Log.i(TAG, "$videoId resolved via ${f.via} in $took ms")
            cache[videoId] = f
            mine.complete(f)
            return f
        } catch (e: Throwable) {
            mine.completeExceptionally(e)
            throw e
        } finally {
            inflight.remove(videoId, mine)
        }
    }

    private fun load(videoId: String, forVideo: Boolean = false): Formats {
        val signedIn = settings.current.isLoggedIn

        // 1. Direct-URL ANDROID_VR first (~0.2s, unthrottled adaptiveFormats, no cipher needed)
        if (videoId !in directRefused) {
            mobileFormats(videoId)?.let { return it }
        }

        // 2. Signed-in account clients immediately when logged in (TV_SAMSUNG -> TV -> WEB_EMBEDDED -> TV_OLD -> WEB_REMIX)
        if (signedIn && videoId !in accountRefused) {
            signedInFormats(videoId, forVideo)?.let { return it }
        }

        // 3. Direct-URL visionOS fallback
        if (videoId !in directRefused) {
            directFormats(videoId, signedIn)?.let { return it }
        }

        // 4. Signed-out TV_SAMSUNG fallback (Prism #531: handles "made for kids" & restricted tracks without cookies)
        if (!signedIn) {
            signedOutFormats(videoId)?.let { return it }
        }

        // 5. Anonymous WEB_REMIX fallback
        anonymousFormats(videoId)?.let { return it }

        throw StreamException("No playable audio stream was found")
    }

    /**
     * One player request as YouTube's visionOS app.
     * Returns direct (un-ciphered) URLs without signature/n solving needed.
     */
    private fun directFormats(videoId: String, signedIn: Boolean): Formats? {
        val res = try {
            innerTube.visionOsPlayer(videoId, apiHttp)
        } catch (e: Exception) {
            Log.w(TAG, "Direct lookup of $videoId failed: $e")
            return null
        }
        val status = res.str("playabilityStatus", "status")
        if (status != "OK") {
            val reason = res.str("playabilityStatus", "reason")
            Log.i(TAG, "Direct lookup of $videoId: $status ($reason)")
            if (signedIn && status == "LOGIN_REQUIRED") {
                return signedInFormats(videoId, forVideo = false)?.also { needsAccount += videoId }
            }
            return null
        }
        val adaptive = res.obj("streamingData")?.arr("adaptiveFormats").orEmpty().mapNotNull { it as? JsonObject }
        if (adaptive.any { o -> o.str("url").let { it == null || Regex("[?&]n=").containsMatchIn(it) } }) {
            Log.i(TAG, "directFormats (visionOS) for $videoId has ciphered/n-throttled URLs; falling back")
            return null
        }
        Log.i(TAG, "directFormats (visionOS) for $videoId returned ${adaptive.size} adaptiveFormats")
        val f = parsePlayer(res, null, via = "visionOS")
        if (f.live) return f.takeIf { it.hlsUrl != null }
        return f.takeIf { it.audio.isNotEmpty() }?.also { Log.i(TAG, "$videoId resolved directly (visionOS) with ${it.audio.size} audio formats") }
    }

    /**
     * Unauthenticated mobile clients (ANDROID_VR, IOS) without cookies or SAPISIDHASH.
     */
    private fun mobileFormats(videoId: String): Formats? {
        val clients = buildList {
            add(InnerTube.PlayerClient.ANDROID_VR)
            if (System.currentTimeMillis() > iosBlacklistedUntilMs) {
                // IOS is only kept as a secondary mobile fallback when not blacklisted for 403
            }
        }
        for (client in clients) {
            val res = try {
                innerTube.signedInPlayer(client, videoId, null, apiHttp, signedOut = true)
            } catch (e: Exception) {
                Log.w(TAG, "$videoId as ${client.name} (mobile) failed: $e")
                continue
            }
            if (res.str("playabilityStatus", "status") != "OK") continue
            val f = parsePlayer(res, null, via = client.name, client = client)
            if (f.live && f.hlsUrl == null) continue
            if (f.audio.isNotEmpty()) return f
        }
        return null
    }

    private fun signedOutFormats(videoId: String): Formats? {
        val player = runCatching { solver.currentPlayer() }.getOrNull()
        val client = InnerTube.PlayerClient.TV_SAMSUNG
        val res = try {
            innerTube.signedInPlayer(client, videoId, player?.second, apiHttp, signedOut = true)
        } catch (e: Exception) {
            Log.w(TAG, "$videoId as signed-out ${client.name} failed: $e")
            return null
        }
        if (res.str("playabilityStatus", "status") != "OK") return null
        val f = parsePlayer(res, player?.first, via = "signed_out (${client.name})", client = client)
        if (f.live && f.hlsUrl == null) return null
        return f.takeIf { it.audio.isNotEmpty() }
    }

    /**
     * Signed-in account clients in Prism's fallback order:
     * TV_SAMSUNG -> WEB_EMBEDDED -> TV_OLD -> TV -> WEB_REMIX
     */
    private fun signedInFormats(videoId: String, forVideo: Boolean): Formats? {
        val player = try {
            solver.currentPlayer()
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't get YouTube's player JS: $e")
            null
        }

        val clients = listOf(
            InnerTube.PlayerClient.TV_SAMSUNG,
            InnerTube.PlayerClient.TV,
            InnerTube.PlayerClient.WEB_EMBEDDED,
            InnerTube.PlayerClient.TV_OLD,
            InnerTube.PlayerClient.WEB_REMIX
        )

        var firstWithLinks: Formats? = null

        for (client in clients) {
            var res = try {
                innerTube.signedInPlayer(client, videoId, player?.second, apiHttp)
            } catch (e: Exception) {
                Log.w(TAG, "$videoId as ${client.name} failed: $e")
                continue
            }

            var status = res.str("playabilityStatus", "status")
            var reason = res.str("playabilityStatus", "reason") ?: ""
            Log.i(TAG, "Client ${client.name} for $videoId status=$status reason=$reason")

            if (status == "UNPLAYABLE" && (client == InnerTube.PlayerClient.TV_SAMSUNG || client == InnerTube.PlayerClient.TV_OLD)) {
                Thread.sleep(300)
                res = try {
                    innerTube.signedInPlayer(client, videoId, player?.second, apiHttp)
                } catch (_: Exception) { continue }
                status = res.str("playabilityStatus", "status")
            }

            if (status != "OK") continue

            val f = parsePlayer(res, player?.first, via = "account (${client.name})", client = client)
            Log.i(TAG, "Client ${client.name} parsed audio=${f.audio.size}, video=${f.videoOnly.size}, muxed=${f.muxed.size}")
            if (f.live && f.hlsUrl == null) continue
            if (f.audio.isNotEmpty()) {
                if (!forVideo || f.videoOnly.isNotEmpty() || f.muxed.isNotEmpty()) return f
                firstWithLinks = firstWithLinks ?: f
            }
        }

        return firstWithLinks
    }

    /**
     * Anonymous web client.
     */
    private fun anonymousFormats(videoId: String): Formats? {
        try {
            val payload = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20260928.13.00")
                        put("hl", "en")
                        put("gl", "US")
                    }
                }
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }
            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/player?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .header("User-Agent", InnerTube.USER_AGENT)
                .header("Origin", InnerTube.ORIGIN)
                .header("Referer", "${InnerTube.ORIGIN}/")
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", "1.20260928.13.00")
                .build()

            val res = apiHttp.newCall(req).execute().use { resp ->
                val text = resp.body?.string() ?: ""
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                InnerTube.json.decodeFromString<JsonObject>(text)
            }

            val status = res.str("playabilityStatus", "status")
            Log.i(TAG, "Anonymous web client for $videoId: status=$status")
            if (status != "OK") return null

            return parsePlayer(res, null, via = "anonymous")
        } catch (e: Exception) {
            Log.w(TAG, "Anonymous formats failed for $videoId: $e")
            return null
        }
    }

    /**
     * Parses player response into Formats.
     */
    private fun parsePlayer(
        res: JsonObject, playerId: String?, via: String, client: InnerTube.PlayerClient? = null
    ): Formats {
        val data = res.obj("streamingData") ?: run {
            Log.w(TAG, "[$via] missing streamingData object in player response")
            return Formats(emptyList(), emptyList(), emptyList(), 0, System.currentTimeMillis() + 3600 * 1000 - 10 * 60_000, via = via, client = client)
        }

        val rawAdaptive = data.arr("adaptiveFormats")
        val rawMuxed = data.arr("formats")
        Log.i(TAG, "[$via] Raw adaptiveFormats=${rawAdaptive.size}, formats=${rawMuxed.size}")

        fun fmt(o: JsonObject): Fmt? {
            val itag = o.str("itag")?.toIntOrNull() ?: 0
            if (isProtected(o)) {
                Log.d(TAG, "[$via] format skipped itag=$itag: drm_protected")
                return null
            }
            val mimeFull = o.str("mimeType") ?: run {
                Log.d(TAG, "[$via] format skipped itag=$itag: missing_mime_type")
                return null
            }
            val mime = mimeFull.substringBefore(";").trim()
            val codec = "codecs=\"([^\"]+)\"".toRegex().find(mimeFull)?.groupValues?.get(1)?.substringBefore(",")?.trim()
            val direct = o.str("url")
            val cipher = o.str("signatureCipher") ?: o.str("cipher")
            if (direct == null && cipher == null) {
                Log.d(TAG, "[$via] format skipped itag=$itag: missing_url_and_cipher")
                return null
            }
            val len = o.str("contentLength")?.toLongOrNull() ?: -1
            val nominal = ((o.str("averageBitrate") ?: o.str("bitrate"))?.toIntOrNull() ?: 0) / 1000

            return Fmt(
                itag = itag, mime = mime, codec = codec,
                kbps = nominal,
                actualKbps = if (mime.startsWith("audio/")) realKbps(len, o.str("approxDurationMs")?.toLongOrNull() ?: 0, nominal) else nominal,
                sampleRate = o.str("audioSampleRate")?.toIntOrNull() ?: 0,
                channels = o.str("audioChannels")?.toIntOrNull() ?: 2,
                contentLength = len,
                height = o.str("height")?.toIntOrNull() ?: 0, fps = o.str("fps")?.toIntOrNull() ?: 0,
                original = o.obj("audioTrack")?.let { t -> t.str("audioIsDefault") != "false" } ?: true,
            ) {
                decipher(playerId, direct, cipher)
            }
        }

        val adaptive = rawAdaptive.mapNotNull(::fmt)
        val muxed = rawMuxed.mapNotNull(::fmt)
        val expiresIn = data.str("expiresInSeconds")?.toLongOrNull() ?: 3600

        val videoDetails = res.obj("videoDetails")
        val isLive = videoDetails?.str("isLive") == "true"
        val isLiveContent = videoDetails?.str("isLiveContent") == "true"
        val hasHls = data.str("hlsManifestUrl") != null
        val lengthSec = videoDetails?.str("lengthSeconds")?.toLongOrNull() ?: 0
        val live = isLive || (isLiveContent && hasHls && lengthSec <= 0)

        val notASong = videoDetails?.str("musicVideoType").let { it != null && it != "MUSIC_VIDEO_TYPE_ATV" }

        val audioFormats = adaptive.filter { it.mime.startsWith("audio/") }
        Log.i(TAG, "[$via] Parsed ${audioFormats.size} audio formats out of ${adaptive.size} total adaptive formats")

        return Formats(
            audio = audioFormats,
            videoOnly = adaptive.filter { it.mime.startsWith("video/") },
            muxed = muxed,
            durationSec = lengthSec,
            expiresAtMs = System.currentTimeMillis() + expiresIn * 1000 - 10 * 60_000,
            live = live,
            hlsUrl = data.str("hlsManifestUrl"),
            via = via,
            client = client,
            notASong = notASong,
        )
    }

    /** A format YouTube has copy-protected: its link can't be played. */
    private fun isProtected(format: JsonObject): Boolean = format.arr("drmFamilies")?.isNotEmpty() == true

    /** Real average bitrate from size and length. */
    private fun realKbps(bytes: Long, durationMs: Long, nominal: Int): Int =
        if (bytes > 0 && durationMs > 1000) (bytes * 8 / durationMs).toInt().takeIf { it in 8..5000 } ?: nominal else nominal

    /**
     * Deciphers a stream URL: parses direct URL or query-encoded signatureCipher/cipher,
     * solves signature and "n" parameter via PlayerJsSolver.
     */
    private fun decipher(playerId: String?, direct: String?, cipher: String?): String {
        var sig: String? = null
        var param = "sig"
        val base = direct ?: run {
            val q = parseCipher(cipher!!)
            sig = q["s"]
            param = q["sp"] ?: "sig"
            val url = q["url"]
            if (url == null || sig == null) {
                Log.w(TAG, "cipher_decipher_failed: missing url or s in cipher string: $cipher")
                throw StreamException("Couldn't read this track (cipher decipher failed)")
            }
            url
        }
        val httpUrl = base.toHttpUrlOrNull() ?: run {
            Log.w(TAG, "cipher_decipher_failed: invalid HTTP base URL ($base)")
            throw StreamException("Couldn't read this track")
        }
        val n = httpUrl.queryParameter("n")
        if (sig == null && n == null) return base
        val effectivePlayerId = playerId ?: runCatching { solver.currentPlayer().first }.getOrNull()
        val solved = try {
            solver.solve(effectivePlayerId ?: throw IOException("No player JS to solve with"), sig, n)
        } catch (e: Exception) {
            Log.w(TAG, "cipher_decipher_failed for sig=$sig n=$n: $e")
            if (sig == null) return base
            throw e as? StreamException ?: StreamException("Couldn't unlock this track", e)
        }
        val builder = httpUrl.newBuilder()
        if (sig != null) {
            val decipheredSig = solved.first ?: throw StreamException("Couldn't unlock this track (deciphered sig is null)")
            builder.setQueryParameter(param, decipheredSig)
        }
        if (n != null && solved.second != null) {
            builder.setQueryParameter("n", solved.second)
        }
        val result = builder.build().toString()
        Log.d(TAG, "decipher_success: direct=${direct != null} hasSig=${sig != null} hasN=${n != null}")
        return result
    }

    /** Pick audio stream based on quality settings. */
    private fun pickAudio(streams: List<Fmt>, quality: AudioQuality): Fmt? =
        AudioPick.pick(streams.map { AudioPick.Choice(it.mime, it.codec, it.kbps, it.original) }, quality)?.let { streams[it] }

    /** Pick video stream up to max height. */
    private fun pickVideo(streams: List<Fmt>, maxHeight: Int): Fmt? {
        val usable = streams.filter { it.height in 1..maxHeight }
        val avc = usable.filter { it.codec?.startsWith("avc") == true || it.mime == "video/mp4" }
        return (avc.ifEmpty { usable }).maxWithOrNull(compareBy<Fmt> { it.height }.thenBy { it.fps })
    }

    /**
     * Resolves a playable stream for playback.
     * @param songId The song/video ID
     * @param withVideo Whether to include video stream
     * @return ResolvedStream with playable URL (typealias for StreamInfo)
     */
    fun resolve(songId: String, withVideo: Boolean = false): StreamInfo {
        val videoId = if (withVideo) songId else versionOf(songId) ?: songId
        if (!withVideo) {
            streamCache.get(videoId)?.let { return it }
        }
        val f = formats(videoId, forVideo = withVideo)
        if (f.live) throw LiveStreamException(videoId)

        val quality = qualityNow(premiumInHand = settings.current.premiumStream && f.audio.any { it.itag in PREMIUM_ITAGS })
        val audio = pickAudio(f.audio, quality.quality)
            ?: run {
                Log.e(TAG, "pickAudio failed for $videoId among ${f.audio.size} audio formats with quality ${quality.quality}")
                throw StreamException("No playable audio stream was found")
            }

        // Handle unlock failure for account streams
        try {
            audio.url
        } catch (e: StreamException) {
            if (!f.via.startsWith("account")) throw e
            cache.remove(videoId)
            accountRefused.add(videoId)
            Log.i(TAG, "$videoId: the account's link couldn't be unlocked; playing the usual stream")
            return resolve(videoId, withVideo)
        }

        val uri = Uri.parse(audio.url)
        val clientParam = uri.getQueryParameter("c").orEmpty()
        val (ua, reqHeaders) = requestTupleFor(f.client, f.via, clientParam)
        val info = StreamInfo(
            url = audio.url,
            codec = audio.codec ?: audio.mime,
            userAgent = ua,
            requestHeaders = reqHeaders,
            bitrateKbps = audio.actualKbps,
            durationMs = f.durationSec * 1000,
            expiresAtEpochMs = f.expiresAtMs,
            videoId = videoId,
            clientId = f.client?.name ?: f.via,
            itag = audio.itag,
            mime = audio.mime,
            contentLength = audio.contentLength.takeIf { it > 0 } ?: uri.getQueryParameter("clen")?.toLongOrNull(),
            resolvedAtMs = System.currentTimeMillis(),
            origin = StreamOrigin.YOUTUBE_MUSIC,
            generation = 0
        )
        if (!withVideo) {
            streamCache.put(videoId, info, f.expiresAtMs)
        }
        return info
    }

    data class VideoPlaybackInfo(
        val videoUrl: String,
        val audioUrl: String?,
        val userAgent: String,
        val requestHeaders: Map<String, String>,
        val hlsUrl: String? = null
    )

    private fun probeVideoUrl(url: String, ua: String, headers: Map<String, String>): Boolean {
        return runCatching {
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Range", "bytes=0-0")
                .header("Accept-Encoding", "identity")
                .apply {
                    headers.forEach { (k, v) ->
                        if (!k.equals("User-Agent", ignoreCase = true) &&
                            !k.equals("Range", ignoreCase = true) &&
                            !k.equals("Accept-Encoding", ignoreCase = true)
                        ) {
                            header(k, v)
                        }
                    }
                }
                .build()
            apiHttp.newCall(req).execute().use { resp ->
                resp.code in 200..299 || resp.code == 206
            }
        }.getOrDefault(false)
    }

    /**
     * Prism video resolution: resolves deciphered H.264/MP4 video + best audio (or muxed/HLS fallback)
     * with exact client User-Agent and request headers, probing URLs to avoid 403s.
     */
    fun resolveVideo(songId: String, maxHeight: Int = 720): VideoPlaybackInfo? {
        val videoId = versionOf(songId) ?: songId
        val signedIn = settings.current.isLoggedIn
        val candidates = buildList {
            add(formats(videoId, forVideo = true))
            directFormats(videoId, signedIn)?.let { add(it) }
            if (!signedIn) signedOutFormats(videoId)?.let { add(it) }
        }
        val quality = qualityNow(premiumInHand = settings.current.premiumStream)
        for (f in candidates) {
            val clientParam = f.hlsUrl?.let { Uri.parse(it).getQueryParameter("c").orEmpty() }.orEmpty()
            val (baseUa, baseHeaders) = requestTupleFor(f.client, f.via, clientParam)
            if (f.live && !f.hlsUrl.isNullOrBlank()) {
                return VideoPlaybackInfo(f.hlsUrl, null, baseUa, baseHeaders, hlsUrl = f.hlsUrl)
            }
            val muxed = pickVideo(f.muxed, maxHeight) ?: f.muxed.firstOrNull()
            if (muxed != null) {
                val mUrl = runCatching { muxed.url }.getOrNull()
                if (!mUrl.isNullOrBlank()) {
                    val cParam = Uri.parse(mUrl).getQueryParameter("c").orEmpty()
                    val (ua, headers) = requestTupleFor(f.client, f.via, cParam)
                    if (probeVideoUrl(mUrl, ua, headers)) {
                        return VideoPlaybackInfo(mUrl, null, ua, headers)
                    }
                }
            }
            val videoOnly = pickVideo(f.videoOnly, maxHeight)
            val audioOnly = pickAudio(f.audio, quality.quality)
            if (videoOnly != null && audioOnly != null) {
                val vUrl = runCatching { videoOnly.url }.getOrNull()
                val aUrl = runCatching { audioOnly.url }.getOrNull()
                if (!vUrl.isNullOrBlank() && !aUrl.isNullOrBlank()) {
                    val cParam = Uri.parse(vUrl).getQueryParameter("c").orEmpty()
                    val (ua, headers) = requestTupleFor(f.client, f.via, cParam)
                    if (probeVideoUrl(vUrl, ua, headers)) {
                        return VideoPlaybackInfo(vUrl, aUrl, ua, headers)
                    }
                }
            }
            val hls = f.hlsUrl
            if (!hls.isNullOrBlank()) {
                return VideoPlaybackInfo(hls, null, baseUa, baseHeaders, hlsUrl = hls)
            }
        }
        return null
    }

    private fun requestTupleFor(
        client: InnerTube.PlayerClient?,
        via: String,
        clientParam: String
    ): Pair<String, Map<String, String>> {
        val isWeb = client == InnerTube.PlayerClient.WEB_REMIX ||
            client == InnerTube.PlayerClient.WEB_EMBEDDED ||
            clientParam.startsWith("WEB", ignoreCase = true) ||
            via == "anonymous"
        val ua = when {
            via == "visionOS" || clientParam.equals("VISIONOS", ignoreCase = true) -> innerTube.visionOsUserAgent()
            client != null -> client.userAgent
            clientParam.equals("IOS", ignoreCase = true) -> InnerTube.PlayerClient.IOS.userAgent
            clientParam.equals("ANDROID_VR", ignoreCase = true) -> InnerTube.PlayerClient.ANDROID_VR.userAgent
            else -> DESKTOP_UA
        }
        val headers = if (isWeb) {
            mapOf(
                "User-Agent" to ua,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/",
                "Sec-Fetch-Dest" to "empty",
                "Sec-Fetch-Mode" to "cors",
                "Sec-Fetch-Site" to "cross-site",
                "Accept-Encoding" to "identity"
            )
        } else {
            mapOf(
                "User-Agent" to ua,
                "Accept-Encoding" to "identity"
            )
        }
        return ua to headers
    }

    /** The version the listener picked to hear for a song, or null for its own. */
    @Volatile var versionOf: (String) -> String? = { null }

    companion object {
        private const val TAG = "KiloStreamResolver"
        private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        private val PREMIUM_ITAGS = setOf(141, 774)
    }
}

/** One stream format with lazy URL resolution. */
private class Fmt(
    val itag: Int,
    val mime: String,
    val codec: String?,
    val kbps: Int,
    val sampleRate: Int,
    val channels: Int,
    val contentLength: Long,
    val height: Int = 0,
    val fps: Int = 0,
    val original: Boolean = true,
    val actualKbps: Int = 0,
    private val resolveUrl: () -> String,
) {
    val url: String by lazy(resolveUrl)
}

private data class Formats(
    val audio: List<Fmt>,
    val videoOnly: List<Fmt>,
    val muxed: List<Fmt>,
    val durationSec: Long,
    val expiresAtMs: Long,
    val live: Boolean = false,
    val hlsUrl: String? = null,
    val via: String = "",
    val client: InnerTube.PlayerClient? = null,
    val notASong: Boolean = false,
)

class StreamException(message: String, cause: Throwable? = null) : Exception(message, cause)

class LiveStreamException(val videoId: String) : IOException("$videoId is a live stream")

/** IPv4-only DNS for network diagnostics. */
class Ipv4OnlyDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        return Dns.SYSTEM.lookup(hostname).filter { it is java.net.Inet4Address }
    }
}

/** Audio quality picking logic. */
object AudioPick {
    data class Choice(
        val mime: String,
        val codec: String?,
        val kbps: Int,
        val original: Boolean,
    )
    data class Quality(val quality: AudioQuality, val heldBack: AudioQuality? = null)

    fun quality(
        audioQuality: AudioQuality,
        cellularQuality: AudioQuality,
        lossless: Boolean,
        dataSaver: Boolean,
        metered: Boolean,
        premiumInHand: Boolean
    ): Quality {
        val effective = if (metered && dataSaver) cellularQuality else audioQuality
        val picked = if (lossless && premiumInHand) AudioQuality.LOSSLESS else effective
        return Quality(picked)
    }

    fun pick(choices: List<Choice>, quality: AudioQuality): Int? {
        val filtered = choices.filter { it.original }.ifEmpty { choices }
        val targetKbps = when (quality) {
            AudioQuality.LOW -> 96
            AudioQuality.NORMAL -> 160
            AudioQuality.HIGH -> 256
            AudioQuality.LOSSLESS -> Int.MAX_VALUE
        }
        val withinCap = filtered.filter { it.kbps <= targetKbps }.ifEmpty { filtered }
        // Prefer highest-bitrate audio-only Opus (webm/opus) or AAC (mp4/mp4a)
        val best = withinCap.maxWithOrNull(
            compareBy<Choice> { it.kbps }
                .thenBy { it.mime.contains("opus", ignoreCase = true) || it.mime.contains("webm", ignoreCase = true) }
                .thenBy { it.mime.contains("mp4", ignoreCase = true) }
        ) ?: choices.maxByOrNull { it.kbps }
        return best?.let { choices.indexOf(it) }
    }
}
