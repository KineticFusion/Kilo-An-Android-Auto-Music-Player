package com.example.kilo.spotify

import android.content.Context
import android.content.SharedPreferences
import com.example.kilo.spotify.auth.SpotifyTotpGenerator
import com.example.kilo.spotify.SpotifyError
import com.example.kilo.spotify.SpotifyResult
import com.example.kilo.spotify.SpotifySession
import com.example.kilo.streaming.HybridSourceRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class SpotifyAuth(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "spotify_auth_session"
        private const val KEY_SESSION = "session_data"
        private const val KEY_SP_DC = "sp_dc_cookie"
        private const val KEY_CLIENT_TOKEN = "client_token"
        private const val KEY_CLIENT_TOKEN_EXPIRY = "client_token_expiry"
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedSession: SpotifySession? = null

    @Volatile
    private var cachedClientToken: String? = null

    @Volatile
    private var clientTokenExpiry: Long = 0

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

    private suspend fun refreshSession(): SpotifySession? {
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
        val direct = try {
            val url = URL("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("Cookie", "sp_dc=$spDc")
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Referer", "https://open.spotify.com/")
            connection.setRequestProperty("Origin", "https://open.spotify.com")
            connection.setRequestProperty("App-Platform", "WebPlayer")
            connection.connectTimeout = 10000
            connection.readTimeout = 15000

            if (connection.responseCode in 200..299) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                parseAccessTokenResponse(response)
            } else null
        } catch (_: Exception) {
            null
        }
        direct ?: fetchSessionViaHiddenWebView(spDc)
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
        try {
            val url = URL("https://clienttoken.spotify.com/v1/token")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 5000
            connection.readTimeout = 10000

            if (connection.responseCode !in 200..299) {
                return@withContext null
            }

            val response = connection.inputStream.bufferedReader().use { it.readText() }
            val token = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                .decodeFromString<com.example.kilo.spotify.ClientTokenResponse>(response)
                .clientToken

            cachedClientToken = token
            clientTokenExpiry = System.currentTimeMillis() + 3600000 // 1 hour
            return@withContext token
        } catch (e: Exception) {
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
