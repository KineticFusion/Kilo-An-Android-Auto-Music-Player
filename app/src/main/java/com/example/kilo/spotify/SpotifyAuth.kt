package com.example.kilo.spotify

import android.content.Context
import android.content.SharedPreferences
import com.example.kilo.spotify.auth.SpotifyTotpGenerator
import com.example.kilo.spotify.SpotifyError
import com.example.kilo.spotify.SpotifyResult
import com.example.kilo.spotify.SpotifySession
import com.example.kilo.spotify.SpotifyAuthManager
import com.example.kilo.streaming.HybridSourceRegistry
import com.example.kilo.streaming.SpotifyTokenInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Gets a valid Spotify access token using intercepted tokens from WebView authentication flow.
 * Returns null if no valid token is available.
 */
object SpotifyTokenHelper {
    private const val TAG = "KiloSpotifyTokenHelper"

    /**
     * Gets a valid access token using one of these strategies:
     * 1. First, try the intercepted token from WebView auth (captured during login)
     * 2. Fall back to fetching via WebView-based token request
     */
    suspend fun getAccessToken(context: Context): String? = withContext(Dispatchers.IO) {
        // First, try to get intercepted token from WebView authentication flow
        val interceptedToken = SpotifyAuthManager.getTokenInterceptor().getCapturedToken()
        if (interceptedToken != null) {
            android.util.Log.d(TAG, "Using intercepted token from WebView auth flow")
            return@withContext interceptedToken
        }

        // Try to get from saved session
        val auth = SpotifyAuth(context)
        val session = auth.getValidSession()
        if (session?.accessToken?.isNotBlank() == true) {
            return@withContext session.accessToken
        }

        // Try to refresh via WebView
        val spDc = auth.getSpDcCookie() ?: return@withContext null
        auth.refreshSession()?.accessToken
    }
}

class SpotifyAuth(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "spotify_auth_session"
        private const val KEY_SESSION = "session_data"
        private const val KEY_SP_DC = "sp_dc_cookie"
        private const val KEY_CLIENT_TOKEN = "client_token"
        private const val KEY_CLIENT_TOKEN_EXPIRY = "client_token_expiry"
        private const val KEY_CLIENT_ID = "client_id"
        private const val WEB_PLAYER_URL = "https://open.spotify.com/"
        private const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
        private const val TOKEN_URL = "https://open.spotify.com/api/token"
        private const val CLIENT_TOKEN_URL = "https://clienttoken.spotify.com/v1/clienttoken"
        private const val DEFAULT_WEB_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedSession: SpotifySession? = null

    @Volatile
    private var cachedClientToken: String? = null

    @Volatile
    private var clientTokenExpiry: Long = 0

    @Volatile
    private var cachedClientId: String = prefs.getString(KEY_CLIENT_ID, null).orEmpty().ifBlank { DEFAULT_WEB_CLIENT_ID }

    init {
        loadSession()
    }

    suspend fun getValidSession(): SpotifySession? {
        val session = cachedSession ?: loadSession()
        if (session != null && !session.isExpired) {
            return session
        }
        // Try to refresh
        return refreshSession()
    }

    suspend fun getAccessToken(): String? {
        return getValidSession()?.accessToken
    }

    suspend fun getClientToken(): String? {
        if (cachedClientToken != null && System.currentTimeMillis() < clientTokenExpiry) {
            return cachedClientToken
        }
        return fetchClientToken()
    }

    fun saveWebSession(spDcCookie: String) {
        prefs.edit().putString(KEY_SP_DC, spDcCookie).apply()
        cachedSession = null // Force re-auth
    }

    fun getSpDcCookie(): String? {
        val saved = prefs.getString(KEY_SP_DC, null)?.takeIf { it.isNotBlank() }
        if (saved != null) return saved
        return runCatching {
            val raw = android.webkit.CookieManager.getInstance().getCookie("https://open.spotify.com/").orEmpty()
            raw.split(';')
                .map { it.trim() }
                .firstOrNull { it.startsWith("sp_dc=") && it.length > 6 }
                ?.substringAfter("sp_dc=")
                ?.takeIf { it.isNotBlank() }
                ?.also { prefs.edit().putString(KEY_SP_DC, it).apply() }
        }.getOrNull()
    }

    fun isLoggedIn(): Boolean {
        return getSpDcCookie() != null
    }

    fun logout() {
        prefs.edit().clear().apply()
        cachedSession = null
        cachedClientToken = null
        clientTokenExpiry = 0
        HybridSourceRegistry.clearSpotifyWebSession(context)
    }

    private fun loadSession(): SpotifySession? {
        val json = prefs.getString(KEY_SESSION, null)
        if (json != null && json.isNotBlank()) {
            try {
                cachedSession = kotlinx.serialization.json.Json.decodeFromString<SpotifySession>(json)
                return cachedSession
            } catch (e: Exception) {
                // Ignore, will re-auth
            }
        }
        return null
    }

    private fun saveSession(session: SpotifySession) {
        cachedSession = session
        val json = kotlinx.serialization.json.Json.encodeToString(SpotifySession.serializer(), session)
        prefs.edit().putString(KEY_SESSION, json).apply()
        val spDc = getSpDcCookie().orEmpty()
        val cookieStr = if (spDc.isNotBlank()) "sp_dc=$spDc" else ""
        HybridSourceRegistry.saveSpotifyWebSession(
            context = context,
            cookie = cookieStr,
            accessToken = session.accessToken,
            expiresAtMs = session.expiresAt
        )
    }

    internal suspend fun refreshSession(): SpotifySession? {
        val spDc = getSpDcCookie() ?: return null
        return try {
            val session = exchangeSpDcForToken(spDc)
            session?.let { saveSession(it) }
            session
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun exchangeSpDcForToken(spDc: String): SpotifySession? = withContext(Dispatchers.IO) {
        // Tier 1 (3.6.0): HTML session bootstrap from open.spotify.com <script id="session">
        tryHtmlSessionBootstrap(spDc)?.let { (session, cid) ->
            if (!cid.isNullOrBlank()) {
                cachedClientId = cid
                prefs.edit().putString(KEY_CLIENT_ID, cid).apply()
            }
            SpotifyAuthManager.getTokenInterceptor().onTokenCaptured(session.accessToken)
            saveSession(session)
            return@withContext session
        }

        // Tier 2 (3.6.0): TOTP token exchange via /api/server-time + /api/token
        tryTier2TotpExchange(spDc)?.let { (session, cid) ->
            if (!cid.isNullOrBlank()) {
                cachedClientId = cid
                prefs.edit().putString(KEY_CLIENT_ID, cid).apply()
            }
            SpotifyAuthManager.getTokenInterceptor().onTokenCaptured(session.accessToken)
            saveSession(session)
            return@withContext session
        }

        // Fallback to intercepted or saved token if network bootstrap failed
        val interceptedToken = SpotifyAuthManager.getTokenInterceptor().getCapturedToken()
        if (interceptedToken != null) {
            android.util.Log.d("SpotifyAuth", "Using intercepted token from WebView auth flow")
            val now = System.currentTimeMillis()
            return@withContext SpotifySession(
                accessToken = interceptedToken,
                tokenType = "Bearer",
                expiresIn = 3300,
                refreshToken = null,
                scope = "",
                expiresAt = now + SpotifyTokenInterceptor.TOKEN_VALIDITY_BUFFER_MS
            )
        }

        // Tier 3 (3.6.0): Hidden WebView fallback only if Tier 1 & Tier 2 failed
        fetchSessionViaHiddenWebView(spDc)?.also { session ->
            SpotifyAuthManager.getTokenInterceptor().onTokenCaptured(session.accessToken)
            saveSession(session)
        }
    }

    private fun tryHtmlSessionBootstrap(spDc: String): Pair<SpotifySession, String?>? {
        return runCatching {
            val conn = URL(WEB_PLAYER_URL).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            SpotifyWebHeaders.applyHtmlHeaders(conn, "sp_dc=$spDc")
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                android.util.Log.w("KiloSpotifyAuth", "Tier 1 HTML fetch failed: $code")
                return null
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val match = Regex("""<script[^>]*id=["']session["'][^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                .find(html) ?: return null
            val json = org.json.JSONObject(match.groupValues[1].trim())
            val accessToken = json.optString("accessToken").trim()
            val clientId = json.optString("clientId").trim().takeIf { it.isNotBlank() }
            val isAnonymous = json.optBoolean("isAnonymous", true)
            val expiresAt = json.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 3_600_000L)
            if (accessToken.isBlank() || isAnonymous) {
                android.util.Log.w("KiloSpotifyAuth", "Tier 1 returned blank or anonymous session")
                return null
            }
            val expiresIn = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L).toInt()
            android.util.Log.i("KiloSpotifyAuth", "Tier 1 success: token=${accessToken.take(16)}..., clientId=$clientId")
            SpotifySession(
                accessToken = accessToken,
                tokenType = "Bearer",
                expiresIn = expiresIn,
                refreshToken = null,
                scope = "",
                expiresAt = expiresAt
            ) to clientId
        }.getOrNull()
    }

    private fun fetchServerTimeSeconds(): Long? {
        return runCatching {
            val conn = URL(SERVER_TIME_URL).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            SpotifyWebHeaders.applyServerTimeHeaders(conn)
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val serverTime = org.json.JSONObject(body).optLong("serverTime", 0L)
            if (serverTime > 0L) serverTime else null
        }.getOrNull()
    }

    private fun tryTier2TotpExchange(spDc: String): Pair<SpotifySession, String?>? {
        val serverTime = fetchServerTimeSeconds() ?: (System.currentTimeMillis() / 1000L)
        repeat(2) { attempt ->
            val payload = SpotifyTotpGenerator.generateDynamicTotpPayload(serverTime) ?: return null
            val url = "$TOKEN_URL?reason=transport&productType=web-player" +
                "&totp=${URLEncoder.encode(payload.totp, "UTF-8")}" +
                "&totpServer=${URLEncoder.encode(payload.totpServer, "UTF-8")}" +
                "&totpVer=${URLEncoder.encode(payload.totpVer, "UTF-8")}"
            val parsed = runCatching {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 12_000
                conn.readTimeout = 15_000
                SpotifyWebHeaders.applyTokenHeaders(conn, spDc)
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    android.util.Log.w("KiloSpotifyAuth", "Tier 2 /api/token failed: HTTP $code (attempt ${attempt + 1})")
                    return@runCatching null
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val json = org.json.JSONObject(body)
                val accessToken = json.optString("accessToken").trim()
                val isAnonymous = json.optBoolean("isAnonymous", true)
                val clientId = json.optString("clientId").trim().takeIf { it.isNotBlank() }
                val expiresAt = json.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 3_600_000L)
                if (accessToken.isBlank() || isAnonymous) return@runCatching null
                val expiresIn = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L).toInt()
                SpotifySession(
                    accessToken = accessToken,
                    tokenType = "Bearer",
                    expiresIn = expiresIn,
                    refreshToken = null,
                    scope = "",
                    expiresAt = expiresAt
                ) to clientId
            }.getOrNull()
            if (parsed != null) {
                android.util.Log.i("KiloSpotifyAuth", "Tier 2 TOTP exchange succeeded")
                return parsed
            }
            SpotifyTotpGenerator.refreshTotpConfig()
        }
        return null
    }

    /**
     * Prism SessionWeb architecture: loads open.spotify.com in a hidden WebView, intercepts
     * open.spotify.com/api/token, and carries that request with the WebView's cookies/headers.
     */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private suspend fun fetchSessionViaHiddenWebView(spDc: String): SpotifySession? {
        val result = kotlinx.coroutines.CompletableDeferred<SpotifySession?>()
        var web: android.webkit.WebView? = null
        try {
            withContext(Dispatchers.Main) {
                val cm = android.webkit.CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setCookie("https://open.spotify.com", "sp_dc=$spDc; Path=/; Domain=.spotify.com; Secure; HttpOnly")
                cm.flush()

                val wv = android.webkit.WebView(context.applicationContext)
                web = wv
                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.settings.mediaPlaybackRequiresUserGesture = true
                wv.settings.userAgentString = wv.settings.userAgentString
                    .replace(Regex(";\\s*wv\\)"), ")")
                    .replace(Regex("\\s*Version/\\d+(\\.\\d+)*"), "")
                wv.webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: android.webkit.WebView,
                        request: android.webkit.WebResourceRequest
                    ): android.webkit.WebResourceResponse? {
                        val reqUrl = request.url?.toString().orEmpty()
                        val host = request.url?.host.orEmpty().lowercase()
                        val isSpotifyHost = host == "spotify.com" || host.endsWith(".spotify.com") ||
                            host == "scdn.co" || host.endsWith(".scdn.co") ||
                            host == "spotifycdn.com" || host.endsWith(".spotifycdn.com")
                        if (!isSpotifyHost) {
                            return android.webkit.WebResourceResponse(
                                "text/plain", "utf-8", 204, "No Content",
                                emptyMap(), java.io.ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        if (request.url?.host == "open.spotify.com" && request.url?.encodedPath == "/api/token") {
                            if (!result.isCompleted) {
                                val carried = runCatching {
                                    val conn = URL(reqUrl).openConnection() as HttpURLConnection
                                    conn.requestMethod = "GET"
                                    request.requestHeaders?.forEach { (k, v) ->
                                        if (!k.equals("Accept-Encoding", true) && !k.equals("Cookie", true)) {
                                            conn.setRequestProperty(k, v)
                                        }
                                    }
                                    val cookie = cm.getCookie(reqUrl).orEmpty().ifBlank { "sp_dc=$spDc" }
                                    conn.setRequestProperty("Cookie", cookie)
                                    conn.connectTimeout = 10000
                                    conn.readTimeout = 15000
                                    if (conn.responseCode in 200..299) {
                                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                                        parseAccessTokenResponse(body)
                                    } else null
                                }.getOrNull()
                                // Capture the token via the interceptor for later use
                                carried?.accessToken?.takeIf { it.isNotBlank() }?.also { token ->
                                    SpotifyAuthManager.getTokenInterceptor().onTokenCaptured(token)
                                    // Also save to HybridSourceRegistry for persistence
                                    HybridSourceRegistry.saveSpotifyWebSession(
                                        context = context,
                                        cookie = "sp_dc=$spDc",
                                        accessToken = token,
                                        expiresAtMs = carried.expiresAt
                                    )
                                }
                                result.complete(carried)
                            }
                            return android.webkit.WebResourceResponse(
                                "text/plain", "utf-8", 204, "No Content",
                                emptyMap(), java.io.ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        return null
                    }
                }
                wv.loadUrl("https://open.spotify.com/")
            }
            return kotlinx.coroutines.withTimeoutOrNull(25_000L) { result.await() }
        } catch (_: Exception) {
            return null
        } finally {
            withContext(Dispatchers.Main) {
                web?.stopLoading()
                web?.destroy()
            }
        }
    }

    private fun parseAccessTokenResponse(jsonString: String): SpotifySession? {
        try {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val obj = json.decodeFromString<com.example.kilo.spotify.SpotifyAccessTokenResponse>(jsonString)
            if (obj.accessToken.isBlank()) return null
            return SpotifySession(
                accessToken = obj.accessToken,
                tokenType = "Bearer",
                expiresIn = (obj.accessTokenExpirationTimestampMs - System.currentTimeMillis()).toInt(),
                refreshToken = null,
                scope = "",
                expiresAt = obj.accessTokenExpirationTimestampMs
            )
        } catch (e: Exception) {
            return null
        }
    }

    private suspend fun fetchClientToken(): String? = withContext(Dispatchers.IO) {
        val accessToken = getValidSession()?.accessToken?.takeIf { it.isNotBlank() } ?: return@withContext null
        try {
            val url = URL(CLIENT_TOKEN_URL)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            SpotifyWebHeaders.applyTokenHeaders(connection, "")
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")

            val payload = org.json.JSONObject().put(
                "client_data",
                org.json.JSONObject().apply {
                    put("client_id", cachedClientId.ifBlank { DEFAULT_WEB_CLIENT_ID })
                    put("client_version", "1.2.3")
                    put("platform", "web-player")
                }
            ).toString()
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                android.util.Log.w("KiloSpotifyAuth", "ClientToken POST failed: HTTP $code")
                return@withContext null
            }

            val response = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            val root = org.json.JSONObject(response)
            val token = root.optJSONObject("granted_token")?.optString("token")
                ?.takeIf { it.isNotBlank() }
                ?: root.optString("client_token").takeIf { it.isNotBlank() }
                ?: root.optString("clientToken").takeIf { it.isNotBlank() }
                ?: return@withContext null

            cachedClientToken = token
            clientTokenExpiry = System.currentTimeMillis() + 3_600_000L
            return@withContext token
        } catch (e: Exception) {
            android.util.Log.w("KiloSpotifyAuth", "ClientToken POST error: ${e.message}")
            return@withContext null
        }
    }

    fun getTotpCode(): String {
        val spDc = getSpDcCookie() ?: return ""
        // Derive TOTP secret from sp_dc (simplified)
        val secret = SpotifyTotpGenerator.deriveSecretFromClientId(spDc.substring(0, minOf(32, spDc.length)))
        return SpotifyTotpGenerator.generateTotp(secret)
    }
}

// DTOs for auth responses
