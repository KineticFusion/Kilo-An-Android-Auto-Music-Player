package com.example.kilo.streaming

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

class InnerTubeException(message: String, val code: Int = 0) : IOException(message)

/**
 * Minimal client for YouTube Music's private "InnerTube" API.
 * Supports multiple clients with automatic fallback.
 */
class InnerTube(
    private val http: OkHttpClient,
    private val settingsProvider: () -> AppSettings,
    private val saveVisitorData: (String) -> Unit = {},
) {
    private val current: AppSettings get() = settingsProvider()

    /** Requests go out as the signed-in account. */
    val signedIn: Boolean get() = current.isLoggedIn

    companion object {
        const val BASE = "https://music.youtube.com/youtubei/v1/"
        const val ORIGIN = "https://music.youtube.com"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        private val JSON_TYPE = "application/json".toMediaType()
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
        const val TV_CLIENT_VERSION = "7.20260707.07.00"
        const val TV_OLD_CLIENT_VERSION = "5.20260707"
        const val WEB_EMBEDDED_CLIENT_VERSION = "2.20260708.00.00"
        const val ANDROID_MUSIC_VERSION = "7.27.52"
        const val WEB_CLIENT_VERSION = "2.20250925.01.00"
        const val VISIONOS_VERSION = "1.02"
    }

    @Volatile
    var clientVersion = "1.20260928.13.00"
    @Volatile
    private var versionChecked = false
    @Volatile
    private var fetchedVisitor = ""
    private val visitorData: String get() = current.visitorData.ifBlank { fetchedVisitor }

    @Volatile
    private var plainContext = false

    private val locale: Locale get() = Locale.getDefault()

    private val hl: String get() = if (plainContext) "en" else locale.language.lowercase().takeIf { it.matches("""[a-z]{2,3}""".toRegex()) } ?: "en"

    private val gl: String get() = if (plainContext) "US" else
        current.contentCountry.uppercase().takeIf { it.matches("""[A-Z]{2}""".toRegex()) }
            ?: locale.country.uppercase().takeIf { it.matches("""[A-Z]{2}""".toRegex()) } ?: "US"

    private fun onBehalfOfUser(): String? {
        if (plainContext) return null
        val parts = current.dataSyncId.split("||")
        return parts[0].takeIf { parts.size > 1 && parts[1].isNotBlank() && it.isNotBlank() }
    }

    val pageLanguage: String get() = "$hl-$gl"

    val brandChannel: Boolean get() = current.isLoggedIn && onBehalfOfUser() != null

    private fun cookieMap(): Map<String, String> = current.cookie.split(";")
        .mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1).trim()
        }.toMap()

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun authorization(origin: String = ORIGIN): String? {
        val cookies = cookieMap()
        val sapisid = cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"] ?: return null
        val ts = System.currentTimeMillis() / 1000
        return "SAPISIDHASH ${ts}_${sha1("$ts $sapisid $origin")}"
    }

    private fun context(anonymous: Boolean = false): JsonObject = buildJsonObject {
        val s = current
        putJsonObject("client") {
            put("clientName", "WEB_REMIX")
            put("clientVersion", clientVersion)
            put("hl", hl)
            put("gl", gl)
            put("platform", "DESKTOP")
            put("userAgent", USER_AGENT)
            if (visitorData.isNotBlank() && !plainContext) put("visitorData", visitorData)
        }
        putJsonObject("user") {
            if (s.isLoggedIn && !anonymous) onBehalfOfUser()?.let { put("onBehalfOfUser", it) }
        }
    }

    private fun Request.Builder.applyHeaders(anonymous: Boolean = false): Request.Builder {
        val s = current
        header("User-Agent", USER_AGENT)
        header("Origin", ORIGIN)
        header("Referer", "$ORIGIN/")
        header("X-Origin", ORIGIN)
        header("X-YouTube-Client-Name", "67")
        header("X-YouTube-Client-Version", clientVersion)
        if (visitorData.isNotBlank() && !plainContext) header("X-Goog-Visitor-Id", visitorData)
        if (s.isLoggedIn && !anonymous) {
            header("Cookie", s.cookie)
            authorization()?.let { header("Authorization", it) }
            header("X-Goog-AuthUser", s.authUser.toString())
        }
        return this
    }

    private val versionLock = kotlinx.coroutines.sync.Mutex()

    private suspend fun ensureClientVersion() {
        if (versionChecked) return
        versionLock.lock()
        try {
            if (!versionChecked) fetchClientVersion()
        } finally {
            versionChecked = true
            versionLock.unlock()
        }
    }

    private fun fetchClientVersion() {
        runCatching {
            val req = Request.Builder().url(ORIGIN).header("User-Agent", USER_AGENT).build()
            val html = http.newCall(req).execute().use { it.body?.string() ?: "" }
            "\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"".toRegex().find(html)?.groupValues?.get(1)?.let { clientVersion = it }
            if (current.visitorData.isBlank()) {
                "\"VISITOR_DATA\":\"([^\"]+)\"".toRegex().find(html)?.groupValues?.get(1)?.let { fetchedVisitor = it; saveVisitorData(it) }
            }
        }
    }

    suspend fun sessionInfo(cookie: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(ORIGIN).header("User-Agent", USER_AGENT).header("Cookie", cookie).build()
            val html = http.newCall(req).execute().use { it.body?.string() ?: "" }
            val visitor = "\"VISITOR_DATA\":\"([^\"]+)\"".toRegex().find(html)?.groupValues?.get(1)
            val dataSync = "\"DATASYNC_ID\":\"([^\"]+)\"".toRegex().find(html)?.groupValues?.get(1)
            visitor to dataSync
        }.getOrDefault(null to null)
    }

    suspend fun post(endpoint: String, body: JsonObject = JsonObject(emptyMap()), query: String = ""): JsonObject =
        withContext(Dispatchers.IO) {
            ensureClientVersion()
            try {
                postOnce(endpoint, body, query)
            } catch (e: InnerTubeException) {
                if (e.code != 400 || plainContext) throw e
                plainContext = true
                Log.w("InnerTube", "$endpoint refused (${e.message}); retrying with a plain context")
                try {
                    postOnce(endpoint, body, query)
                } catch (again: InnerTubeException) {
                    plainContext = false
                    throw e
                }
            }
        }

    suspend fun postAnonymous(endpoint: String, body: JsonObject = JsonObject(emptyMap()), query: String = ""): JsonObject =
        withContext(Dispatchers.IO) {
            ensureClientVersion()
            postOnce(endpoint, body, query, anonymous = true)
        }

    private fun postOnce(endpoint: String, body: JsonObject, query: String, anonymous: Boolean = false): JsonObject {
        val payload = buildJsonObject {
            put("context", context(anonymous))
            body.forEach { (k, v) -> put(k, v) }
        }
        val req = Request.Builder()
            .url("$BASE$endpoint?prettyPrint=false$query")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .applyHeaders(anonymous)
            .build()
        return http.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                val msg = runCatching { json.decodeFromString<JsonObject>(text).str("error", "message") }.getOrNull()
                throw InnerTubeException(msg ?: "YouTube Music returned HTTP ${resp.code}", resp.code)
            }
            json.decodeFromString<JsonObject>(text)
        }
    }

    val seen = kotlinx.coroutines.flow.MutableStateFlow<YouTubeSeen?>(null)

    private fun noteSeen(answer: JsonObject) {
        val now = YouTubeSeen.of(answer)
        if (now.signedIn == null || now == seen.value) return
        seen.value = now
    }

    suspend fun webPost(endpoint: String, body: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_CLIENT_VERSION)
                    put("hl", hl)
                    put("gl", gl)
                    put("platform", "DESKTOP")
                    put("userAgent", USER_AGENT)
                }
            }
            body.forEach { (k, v) -> put(k, v) }
        }
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", USER_AGENT)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw InnerTubeException("YouTube returned HTTP ${resp.code}", resp.code)
            return@use json.decodeFromString<JsonObject>(text)
        }
    }

    suspend fun androidMusicPost(endpoint: String, body: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "ANDROID_MUSIC")
                    put("clientVersion", ANDROID_MUSIC_VERSION)
                    put("androidSdkVersion", 30)
                    put("osName", "Android")
                    put("osVersion", "11")
                    put("hl", hl)
                    put("gl", gl)
                }
            }
            body.forEach { (k, v) -> put(k, v) }
        }
        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", "com.google.android.apps.youtube.music/$ANDROID_MUSIC_VERSION (Linux; U; Android 11) gzip")
            .header("X-YouTube-Client-Name", "21")
            .header("X-YouTube-Client-Version", ANDROID_MUSIC_VERSION)
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw InnerTubeException("YouTube returned HTTP ${resp.code}", resp.code)
            json.decodeFromString<JsonObject>(text)
        }
    }

    enum class PlayerClient(
        val clientName: String, val nameId: Int, val userAgent: String, val origin: String,
        val version: String? = null,
        val extra: Map<String, String> = emptyMap(),
    ) {
        VISIONOS(
            "VISIONOS", 101,
            "com.google.visionos.youtube/1.0.0 (VisionPro; U; CPU visionOS 2_0 like Mac OS X;)",
            "https://www.youtube.com", "1.0.0",
            mapOf("deviceMake" to "Apple", "deviceModel" to "VisionPro", "osName" to "visionOS", "osVersion" to "2.0"),
        ),
        IOS(
            "IOS", 5,
            "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)",
            "https://www.youtube.com", "19.45.4",
            mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.1.0.22B83"),
        ),
        ANDROID_VR(
            "ANDROID_VR", 28,
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            "https://www.youtube.com", "1.65.10",
            mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "osName" to "Android", "osVersion" to "12L", "androidSdkVersion" to "32"),
        ),
        TV_SAMSUNG(
            "TVHTML5", 7,
            "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/2.4.0 TV Safari/538.1",
            "https://www.youtube.com", TV_OLD_CLIENT_VERSION,
            mapOf("deviceMake" to "Samsung", "deviceModel" to "UKS9800", "osName" to "Tizen", "osVersion" to "2.4.0"),
        ),
        WEB_EMBEDDED(
            "WEB_EMBEDDED_PLAYER", 56,
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)",
            "https://www.youtube.com", WEB_EMBEDDED_CLIENT_VERSION,
        ),
        TV_OLD("TVHTML5", 7, "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version", "https://www.youtube.com", TV_OLD_CLIENT_VERSION),
        TV(
            "TVHTML5", 7,
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)",
            "https://www.youtube.com", TV_CLIENT_VERSION,
        ),
        WEB_REMIX("WEB_REMIX", 67, InnerTube.USER_AGENT, InnerTube.ORIGIN),
    }

    fun signedInPlayer(
        client: PlayerClient,
        videoId: String,
        signatureTimestamp: Int?,
        via: OkHttpClient? = null,
        signedOut: Boolean = false,
    ): JsonObject {
        val s = current
        val authenticated = !signedOut && s.isLoggedIn && s.cookie.isNotBlank()
        val version = client.version ?: clientVersion
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", client.clientName)
                    put("clientVersion", version)
                    client.extra.forEach { (k, v) -> put(k, v) }
                    put("hl", hl)
                    put("gl", gl)
                    put("userAgent", client.userAgent)
                    if (visitorData.isNotBlank() && !plainContext) put("visitorData", visitorData)
                }
                if (authenticated) {
                    putJsonObject("user") {
                        onBehalfOfUser()?.let { put("onBehalfOfUser", it) }
                    }
                }
            }
            put("videoId", videoId)
            put("racyCheckOk", true)
            put("contentCheckOk", true)
            putJsonObject("playbackContext") {
                putJsonObject("contentPlaybackContext") {
                    put("html5Preference", "HTML5_PREF_WANTS")
                    if (signatureTimestamp != null) put("signatureTimestamp", signatureTimestamp)
                }
            }
        }
        val req = Request.Builder()
            .url("${client.origin}/youtubei/v1/player?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", client.userAgent)
            .header("Origin", client.origin)
            .header("Referer", "${client.origin}/")
            .header("X-Origin", client.origin)
            .header("X-YouTube-Client-Name", client.nameId.toString())
            .header("X-YouTube-Client-Version", version)
            .apply {
                if (visitorData.isNotBlank() && !plainContext) header("X-Goog-Visitor-Id", visitorData)
                if (authenticated) {
                    header("Cookie", s.cookie)
                    authorization(client.origin)?.let { header("Authorization", it) }
                    header("X-Goog-AuthUser", s.authUser.toString())
                }
            }
            .build()
        val response = (via ?: http).newCall(req).execute()
        return response.use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                val msg = runCatching { json.decodeFromString<JsonObject>(text).str("error", "message") }.getOrNull()
                throw InnerTubeException(msg ?: "YouTube returned HTTP ${resp.code}", resp.code)
            }
            json.decodeFromString<JsonObject>(text)
        }
    }

    @Volatile
    private var visionVisitor: String? = null

    fun visionOsUserAgent() =
        "com.google.visionos.youtube/$VISIONOS_VERSION(RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X; $gl)"

    private fun visionOsPost(endpoint: String, body: JsonObject, visitor: String?, via: OkHttpClient? = null): JsonObject {
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "VISIONOS")
                    put("clientVersion", VISIONOS_VERSION)
                    put("clientScreen", "WATCH")
                    put("platform", "MOBILE")
                    put("deviceMake", "Apple")
                    put("deviceModel", "RealityDevice14,1")
                    put("osName", "visionOS")
                    put("osVersion", "25.6.0.23O471")
                    put("hl", hl)
                    put("gl", gl)
                    put("utcOffsetMinutes", 0)
                    if (visitor != null) put("visitorData", visitor)
                }
            }
            body.forEach { (k, v) -> put(k, v) }
        }
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", visionOsUserAgent())
            .header("X-Goog-Api-Format-Version", "2")
            .header("X-YouTube-Client-Name", "101")
            .header("X-YouTube-Client-Version", VISIONOS_VERSION)
            .apply { if (visitor != null) header("X-Goog-Visitor-Id", visitor) }
            .build()
        val response = (via ?: http).newCall(req).execute()
        return response.use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw InnerTubeException("YouTube returned HTTP ${resp.code}", resp.code)
            json.decodeFromString<JsonObject>(text)
        }
    }

    private fun visionVisitor(via: OkHttpClient? = null): String =
        visionVisitor ?: (visionOsPost("visitor_id", JsonObject(emptyMap()), null, via).str("responseContext", "visitorData")
            ?: throw InnerTubeException("No visitor id")).also { visionVisitor = it }

    fun visionOsPlayer(videoId: String, via: OkHttpClient? = null): JsonObject {
        val body = buildJsonObject {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val res = visionOsPost("player", body, visionVisitor(via), via)
        val botCheck = res.str("playabilityStatus", "status") == "LOGIN_REQUIRED" &&
            res.str("playabilityStatus", "reason")?.contains("bot", ignoreCase = true) == true
        if (!botCheck) return res
        visionVisitor = null
        return visionOsPost("player", body, visionVisitor(via), via)
    }

    suspend fun ping(url: String): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).get().applyHeaders()
                .apply { if (current.isLoggedIn) onBehalfOfUser()?.let { header("X-Goog-PageId", it) } }.build()
            http.newCall(req).execute().use { it.code }
        }.getOrNull()
    }
}

/** Simple settings holder - replace with actual Kilo settings */
data class AppSettings(
    val isLoggedIn: Boolean = false,
    val cookie: String = "",
    val authUser: Int = 0,
    val visitorData: String = "",
    val dataSyncId: String = "",
    val contentCountry: String = "US",
)

data class YouTubeSeen(
    val signedIn: Boolean?,
    val text: String,
) {
    companion object {
        fun of(answer: JsonObject): YouTubeSeen {
            val signedIn = answer.obj("responseContext")?.let { it.str("serviceTrackingParams")?.isNotEmpty() == true }
            val text = if (signedIn == true) "signed in" else "signed out"
            return YouTubeSeen(signedIn, text)
        }
    }
}