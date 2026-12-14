package com.example.kilo.spotify

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebChromeClient
import android.webkit.ConsoleMessage
import android.webkit.SslErrorHandler
import android.net.http.SslError
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.kilo.streaming.HybridSourceRegistry

/**
 * Spotify Authentication Manager using in-app WebView (mirrors YouTube BitChordWebViewLoginDialog pattern)
 * Loads accounts.spotify.com/login, captures sp_dc cookie on open.spotify.com redirect
 * Intercepts api.spotify.com requests to capture Bearer Authorization tokens
 */
object SpotifyAuthManager {
    private const val TAG = "KiloSpotifyAuth"
    private const val PREFS_NAME = "kilo_spotify_web_session"
    private const val KEY_SP_DC_COOKIE = "sp_dc_cookie"
    private const val KEY_COOKIE_EXPIRY = "cookie_expiry"

    /**
     * Gets the token interceptor from HybridSourceRegistry for accessing captured tokens.
     */
    fun getTokenInterceptor(): com.example.kilo.streaming.SpotifyTokenInterceptor = HybridSourceRegistry.getTokenInterceptor()

    /**
     * Saves the Spotify web session cookie (sp_dc) for API authentication
     */
    fun saveWebSession(context: Context, cookies: String) {
        try {
            // Extract sp_dc cookie
            val spDc = cookies.split("; ").find { it.startsWith("sp_dc=") }?.substringAfter("sp_dc=") ?: return

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            // Cookie expires in ~1 year typically, but we'll store for 30 days
            val expiry = System.currentTimeMillis() + (30L * 24 * 60 * 60 * 1000)
            prefs.edit()
                .putString(KEY_SP_DC_COOKIE, spDc)
                .putLong(KEY_COOKIE_EXPIRY, expiry)
                .apply()

            // Also save to HybridSourceRegistry for streaming
            HybridSourceRegistry.saveSpotifyWebSession(context, cookies)

            Log.d(TAG, "Spotify web session saved successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save web session", e)
        }
    }

    /**
     * Gets the stored sp_dc cookie for API requests
     */
    fun getSpDcCookie(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cookie = prefs.getString(KEY_SP_DC_COOKIE, null)
        val expiry = prefs.getLong(KEY_COOKIE_EXPIRY, 0)

        if (cookie != null && System.currentTimeMillis() < expiry) {
            return cookie
        }
        return null
    }

    /**
     * Clears all stored session data
     */
    fun clearSession(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().apply()

        // Also clear WebView cookies
        try {
            CookieManager.getInstance().apply {
                setCookie("https://open.spotify.com", "sp_dc=; Max-Age=0; Domain=.spotify.com; Path=/")
                setCookie("https://accounts.spotify.com", "sp_dc=; Max-Age=0; Domain=.spotify.com; Path=/")
                flush()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear cookies", e)
        }

        HybridSourceRegistry.clearSpotifyWebSession(context)
    }

    /**
     * Checks if user has a valid web session (sp_dc cookie)
     */
    fun isLoggedIn(context: Context): Boolean {
        return getSpDcCookie(context) != null
    }
}

/**
 * Spotify Login Dialog - MIRRORS BitChordWebViewLoginDialog exactly
 * Loads Spotify login page in WebView, captures sp_dc cookie on redirect to open.spotify.com
 * Responsive: fills remaining height, dynamic User-Agent, loading indicator
 * Includes manual sp_dc input field (YumaPlayer-style) for debug/backup
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpotifyLoginDialog(
    onLoginSuccess: () -> Unit,
    onDismiss: () -> Unit,
    onOpenPublicImport: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var manualInputLoading by remember { mutableStateOf(false) }
    var showManualInput by remember { mutableStateOf(false) }
    var showAdvancedHelp by remember { mutableStateOf(false) }
    var manualSpDc by remember { mutableStateOf("") }
    var manualError by remember { mutableStateOf<String?>(null) }
    var oauthBlockedBanner by remember { mutableStateOf(false) }
    var completingLogin by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07070B)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141419))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Sign in with Spotify",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Automatic session sync \u00B7 No setup needed",
                            color = Color(0xFF1DB954),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White)
                    }
                }

                if ((loading && !showManualInput) || manualInputLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF1DB954),
                        trackColor = Color(0xFF1DB954).copy(alpha = 0.25f)
                    )
                }

                if (oauthBlockedBanner && !showManualInput) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        color = Color(0xFF2B1C10),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Google/Apple sign-in is blocked inside in-app browsers. Use your email + one-time login code or password instead.",
                                color = Color(0xFFFFD8A8),
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { oauthBlockedBanner = false }) {
                                Text("OK", color = Color(0xFFFFB74D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (showManualInput) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { showManualInput = false },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1DB954),
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Sign in with Spotify", fontWeight = FontWeight.Bold)
                        }

                        if (onOpenPublicImport != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenPublicImport()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    "Import Public Playlist Link or YourLibrary.json",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF121622),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showAdvancedHelp = !showAdvancedHelp },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Advanced: Manual Session Token",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        if (showAdvancedHelp) "Hide" else "Show steps",
                                        color = Color(0xFF8FB9E0),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (showAdvancedHelp) {
                                    Text(
                                        "1. Open open.spotify.com in a desktop browser and sign in.\n" +
                                            "2. Open Developer Tools -> Application -> Cookies -> open.spotify.com.\n" +
                                            "3. Copy the session cookie value and paste it below.",
                                        color = Color.White.copy(alpha = 0.68f),
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                                OutlinedTextField(
                                    value = manualSpDc,
                                    onValueChange = { manualSpDc = it; manualError = null },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = {
                                        Text(
                                            "Paste session token",
                                            color = Color.White.copy(alpha = 0.42f),
                                            fontSize = 12.sp
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color(0xFF141419),
                                        unfocusedContainerColor = Color(0xFF141419),
                                        focusedIndicatorColor = Color(0xFF1DB954),
                                        unfocusedIndicatorColor = Color.White.copy(alpha = 0.3f),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        cursorColor = Color(0xFF1DB954)
                                    )
                                )
                                manualError?.let { error ->
                                    Text(error, color = Color(0xFFE22134), fontSize = 11.sp)
                                }
                                Button(
                                    onClick = {
                                        if (manualSpDc.isNotBlank()) {
                                            val tokenVal = manualSpDc.trim()
                                                .removePrefix("sp_dc=")
                                                .substringBefore(";")
                                                .trim()
                                            val cookies = "sp_dc=$tokenVal"
                                            SpotifyAuthManager.saveWebSession(context, cookies)
                                            val interceptor = SpotifyAuthManager.getTokenInterceptor()
                                            interceptor.prepareForNewCapture()
                                            manualInputLoading = true
                                            val auth = SpotifyAuth(context)
                                            auth.saveWebSession(tokenVal)
                                            HybridSourceRegistry.saveSpotifyWebSession(context, cookies)
                                            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                try {
                                                    val session = auth.getValidSession()
                                                    val token = session?.accessToken?.takeIf { it.isNotBlank() }
                                                    if (token != null) {
                                                        interceptor.onTokenCaptured(token)
                                                        HybridSourceRegistry.saveSpotifyWebSession(
                                                            context = context,
                                                            cookie = cookies,
                                                            accessToken = token,
                                                            expiresAtMs = session.expiresAt
                                                        )
                                                    }
                                                    token ?: interceptor.awaitTokenCapture(timeoutMs = 10_000L)
                                                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                        manualInputLoading = false
                                                        onLoginSuccess()
                                                    }
                                                } catch (e: Exception) {
                                                    Log.e("KiloSpotifyAuth", "Error during token fetch", e)
                                                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                        manualInputLoading = false
                                                        onLoginSuccess()
                                                    }
                                                }
                                            }
                                        } else {
                                            manualError = "Please paste a session token first"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF1DB954),
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Connect Session", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(AndroidColor.WHITE)
                                setLayerType(View.LAYER_TYPE_HARDWARE, null)

                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, true)
                                // Clear stale accounts.spotify.com session cookies before fresh login
                                runCatching {
                                    listOf(
                                        "sp_dc", "sp_t", "sp_key", "__Host-sp_csrf_sid",
                                        "sp_sso_csrf_token", "remember"
                                    ).forEach { name ->
                                        cookieManager.setCookie("https://accounts.spotify.com", "$name=; Max-Age=0; Path=/")
                                    }
                                    cookieManager.flush()
                                }

                                val realDeviceUa = android.webkit.WebSettings.getDefaultUserAgent(context)
                                    .replace(Regex(";\\s*wv\\)"), ")")
                                    .replace("; wv", "")
                                    .replace(Regex("\\s*Version/\\d+(?:\\.\\d+)*"), "")
                                val chromeMajor = Regex("Chrome/(\\d+)").find(realDeviceUa)?.groupValues?.getOrNull(1) ?: "131"
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    javaScriptCanOpenWindowsAutomatically = true
                                    setSupportMultipleWindows(false)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        isAlgorithmicDarkeningAllowed = false
                                    }
                                    userAgentString = realDeviceUa
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                                        runCatching {
                                            val meta = UserAgentMetadata.Builder()
                                                .setBrandVersionList(
                                                    listOf(
                                                        UserAgentMetadata.BrandVersion.Builder()
                                                            .setBrand("Chromium")
                                                            .setMajorVersion(chromeMajor)
                                                            .setFullVersion("$chromeMajor.0.0.0")
                                                            .build(),
                                                        UserAgentMetadata.BrandVersion.Builder()
                                                            .setBrand("Google Chrome")
                                                            .setMajorVersion(chromeMajor)
                                                            .setFullVersion("$chromeMajor.0.0.0")
                                                            .build(),
                                                        UserAgentMetadata.BrandVersion.Builder()
                                                            .setBrand("Not_A Brand")
                                                            .setMajorVersion("24")
                                                            .setFullVersion("24.0.0.0")
                                                            .build()
                                                    )
                                                )
                                                .setMobile(true)
                                                .setPlatform("Android")
                                                .setPlatformVersion(Build.VERSION.RELEASE ?: "14")
                                                .setModel(Build.MODEL ?: "")
                                                .build()
                                            WebSettingsCompat.setUserAgentMetadata(this, meta)
                                        }
                                    }
                                }

                                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                    runCatching {
                                        val uaDataSpoofJs = """
                                            (function() {
                                              try {
                                                var brands = [
                                                  { brand: "Chromium", version: "$chromeMajor" },
                                                  { brand: "Google Chrome", version: "$chromeMajor" },
                                                  { brand: "Not_A Brand", version: "24" }
                                                ];
                                                var fakeData = {
                                                  brands: brands,
                                                  mobile: true,
                                                  platform: "Android",
                                                  toJSON: function() { return { brands: brands, mobile: true, platform: "Android" }; },
                                                  getHighEntropyValues: function(hints) {
                                                    return Promise.resolve({
                                                      brands: brands,
                                                      fullVersionList: brands.map(function(b) { return { brand: b.brand, version: b.version + ".0.0.0" }; }),
                                                      mobile: true,
                                                      platform: "Android",
                                                      platformVersion: "${Build.VERSION.RELEASE ?: "14"}.0.0",
                                                      uaFullVersion: "$chromeMajor.0.0.0",
                                                      model: "${Build.MODEL?.replace("\"", "") ?: ""}"
                                                    });
                                                  }
                                                };
                                                Object.defineProperty(Navigator.prototype, 'userAgentData', {
                                                  get: function() { return fakeData; },
                                                  configurable: true
                                                });
                                              } catch (e) {}
                                            })();
                                        """.trimIndent()
                                        WebViewCompat.addDocumentStartJavaScript(this, uaDataSpoofJs, setOf("*"))
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                                        android.util.Log.d("KiloSpotifyAuth", "[JS Console] ${consoleMessage.message()} (line ${consoleMessage.lineNumber()})")
                                        return super.onConsoleMessage(consoleMessage)
                                    }
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        super.onProgressChanged(view, newProgress)
                                        android.util.Log.d("KiloSpotifyAuth", "Progress: $newProgress%")
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    @Volatile private var loginHandled = false

                                    private fun checkSpDcAndFinish(source: String) {
                                        if (showManualInput || loginHandled) return
                                        val openCookies = cookieManager.getCookie("https://open.spotify.com").orEmpty()
                                        val accountCookies = cookieManager.getCookie("https://accounts.spotify.com").orEmpty()
                                        val statusCookies = cookieManager.getCookie("https://accounts.spotify.com/en/status").orEmpty()
                                        val cookies = listOf(openCookies, accountCookies, statusCookies)
                                            .firstOrNull { it.contains("sp_dc=") }
                                            .orEmpty()
                                        val spDc = cookies.split(";")
                                            .map { it.trim() }
                                            .find { it.startsWith("sp_dc=") && it.length > 6 }
                                            ?.substringAfter("sp_dc=")
                                            .orEmpty()
                                        if (spDc.isBlank()) return
                                        loginHandled = true
                                        post {
                                            completingLogin = true
                                            stopLoading()
                                        }
                                        cookieManager.flush()
                                        SpotifyAuthManager.saveWebSession(context, "sp_dc=$spDc")
                                        HybridSourceRegistry.saveSpotifyWebSession(context, "sp_dc=$spDc")
                                        val auth = SpotifyAuth(context)
                                        auth.saveWebSession(spDc)
                                        Log.d("KiloSpotifyAuth", "Session captured ($source), bootstrapping")

                                        val interceptor = SpotifyAuthManager.getTokenInterceptor()
                                        interceptor.prepareForNewCapture()

                                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                            try {
                                                val session = auth.getValidSession()
                                                val token = session?.accessToken?.takeIf { it.isNotBlank() }
                                                if (token != null) {
                                                    interceptor.onTokenCaptured(token)
                                                    HybridSourceRegistry.saveSpotifyWebSession(
                                                        context = context,
                                                        cookie = "sp_dc=$spDc",
                                                        accessToken = token,
                                                        expiresAtMs = session.expiresAt
                                                    )
                                                }
                                                withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    onLoginSuccess()
                                                }
                                            } catch (e: Exception) {
                                                Log.e("KiloSpotifyAuth", "Error during token fetch", e)
                                                withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    onLoginSuccess()
                                                }
                                            }
                                        }
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        loading = true
                                        checkSpDcAndFinish("onPageStarted")
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        checkSpDcAndFinish("doUpdateVisitedHistory")
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        loading = false
                                        checkSpDcAndFinish("onPageFinished")
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val host = request?.url?.host.orEmpty().lowercase()
                                        if (host.contains("accounts.google.com") || host.contains("appleid.apple.com")) {
                                            oauthBlockedBanner = true
                                            return true
                                        }
                                        return false
                                    }

                                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                        val url = request?.url?.toString() ?: ""
                                        if (url.contains("/api/token")) {
                                            checkSpDcAndFinish("tokenIntercept")
                                        }
                                        if (url.startsWith("https://api.spotify.com/") || url.startsWith("https://api-partner.spotify.com/") || url.contains("/api/token")) {
                                            val authHeader = request?.requestHeaders?.get("Authorization")
                                            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                                                val token = authHeader.substringAfter("Bearer ").trim()
                                                if (token.isNotBlank()) {
                                                    SpotifyAuthManager.getTokenInterceptor().onTokenCaptured(token)
                                                }
                                            }
                                            checkSpDcAndFinish("apiIntercept")
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                                        super.onReceivedError(view, request, error)
                                        android.util.Log.e("KiloSpotifyAuth", "WebView error: ${error?.description} for URL: ${request?.url}")
                                        loading = false
                                    }

                                    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                        android.util.Log.e("KiloSpotifyAuth", "SSL error: ${error?.primaryError} for URL: ${error?.url}")
                                        handler?.proceed()
                                        loading = false
                                    }
                                }
                                loadUrl(
                                    "https://accounts.spotify.com/login?continue=https%3A%2F%2Faccounts.spotify.com%2Fen%2Fstatus",
                                    mapOf("Accept-Language" to java.util.Locale.getDefault().toLanguageTag())
                                )
                            }
                        }
                    )
                    if (completingLogin) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF07070B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = Color(0xFF1DB954))
                                Text(
                                    "Spotify connected — finishing setup...",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    }
                }

                if (!showManualInput) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0E121C))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onOpenPublicImport != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenPublicImport()
                                },
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "Skip Login / Import Public Playlist",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = { showManualInput = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "Advanced: Manual Token",
                                color = Color(0xFF8FB9E0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Checks if Spotify WebView login dialog should be shown
 */
@Composable
fun maybeShowSpotifyLoginDialog(
    isLoggedIn: Boolean,
    onLoginSuccess: () -> Unit
) {
    var showDialog by remember { mutableStateOf(!isLoggedIn) }

    androidx.compose.runtime.LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn) {
            showDialog = true
        }
    }

    if (showDialog) {
        SpotifyLoginDialog(
            onLoginSuccess = {
                showDialog = false
                onLoginSuccess()
            },
            onDismiss = {
                showDialog = false
            }
        )
    }
}