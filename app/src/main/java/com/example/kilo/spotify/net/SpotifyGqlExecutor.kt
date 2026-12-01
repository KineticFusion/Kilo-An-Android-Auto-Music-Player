package com.example.kilo.spotify.net

import com.example.kilo.KiloApplication
import com.example.kilo.spotify.Spotify
import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object SpotifyGqlExecutor {
    const val GQL_URL = "https://api-partner.spotify.com/pathfinder/v2/query"

    val json =
        Json {
            isLenient = true
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    fun randomUserAgent(): String {
        val os = arrayOf("Windows NT 10.0; Win64; x64", "Macintosh; Intel Mac OS X 10_15_7", "X11; Linux x86_64").random()
        val chromeMajor = 140 - (0..4).random()
        val chromePatch = (0..499).random()
        return "Mozilla/5.0 ($os) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeMajor.0.$chromePatch.0 Safari/537.36"
    }

    private fun createRestConnection(endpoint: String): HttpURLConnection {
        val url = URL("https://api.spotify.com/v1/$endpoint")
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.setRequestProperty("User-Agent", randomUserAgent())
        connection.setRequestProperty("app-platform", "WebPlayer")
        connection.setRequestProperty("Origin", "https://open.spotify.com")
        connection.setRequestProperty("Referer", "https://open.spotify.com/")
        connection.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
        return connection
    }

    private fun createGqlConnection(): HttpURLConnection {
        val url = URL(GQL_URL)
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.setRequestProperty("User-Agent", randomUserAgent())
        connection.setRequestProperty("app-platform", "WebPlayer")
        connection.setRequestProperty("Origin", "https://open.spotify.com")
        connection.setRequestProperty("Referer", "https://open.spotify.com/")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
        connection.setRequestProperty("Content-Type", "application/json;charset=UTF-8")
        connection.doOutput = true
        return connection
    }

    suspend fun parseErrorResponseBody(response: HttpURLConnection): String =
        try { response.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }

    suspend fun checkResponse(connection: HttpURLConnection, method: String, endpoint: String): HttpURLConnection {
        if (connection.responseCode == 401) {
            throw SpotifyException(401, "Token expired or invalid")
        }
        if (connection.responseCode !in 200..299) {
            val bodyText = parseErrorResponseBody(connection)
            SpotifyGraphqlClient.log("E", "REST $method $endpoint FAILED: ${connection.responseCode} — ${bodyText.take(200)}")
            throw SpotifyException(connection.responseCode, "Spotify API error ${connection.responseCode}: $bodyText")
        }
        return connection
    }

    suspend fun requireToken(endpoint: String, method: String = "REST"): String =
        com.example.kilo.spotify.SpotifyAuth(KiloApplication.appContext).getAccessToken() ?: throw SpotifyException(401, "Not authenticated: no sp_dc or token exchange failed").also {
            SpotifyGraphqlClient.log("E", "$method $endpoint — no token")
        }

    class GqlResult(
        val json: JsonObject?,
        val isPersistedQueryNotFound: Boolean,
    )

    suspend fun executeGqlWithRetries(
        operationName: String,
        token: String,
        body: JsonObject,
    ): GqlResult = withContext(Dispatchers.IO) {
        val maxRetries = 3
        for (attempt in 0 until maxRetries) {
            val retrySuffix = if (attempt > 0) " [retry $attempt]" else ""
            SpotifyGraphqlClient.log("D", "GQL POST $operationName (token: ${token.take(8)}...)$retrySuffix")

            val connection = createGqlConnection()
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }

            SpotifyGraphqlClient.log("D", "GQL POST $operationName -> ${connection.responseCode}")

            if (connection.responseCode == 401) {
                throw SpotifyException(401, "Token expired or invalid")
            }
            if (connection.responseCode == 429) {
                val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull() ?: (2L * (attempt + 1))
                if (attempt < maxRetries - 1) {
                    SpotifyGraphqlClient.log("W", "GQL $operationName -> 429, waiting ${retryAfter}s (attempt ${attempt + 1}/$maxRetries)")
                    delay(retryAfter * 1000)
                    continue
                }
                throw SpotifyException(429, "Rate limited", retryAfterSec = retryAfter)
            }
            if (connection.responseCode == 412) return@withContext GqlResult(json = null, isPersistedQueryNotFound = true)
            if (connection.responseCode !in 200..299) {
                val bodyText = parseErrorResponseBody(connection)
                SpotifyGraphqlClient.log("E", "GQL $operationName FAILED: ${connection.responseCode} — ${bodyText.take(200)}")
                throw SpotifyException(connection.responseCode, "GraphQL error ${connection.responseCode}: $bodyText")
            }

            val responseJson = json.parseToJsonElement(connection.inputStream.bufferedReader().use { it.readText() }) as JsonObject
            val errors = responseJson.arr("errors")
            if (errors != null && errors.isNotEmpty()) {
                val errorMsg = (errors[0] as JsonObject).str("message") ?: "Unknown GraphQL error"
                if (errorMsg.contains("PersistedQueryNotFound", ignoreCase = true)) {
                    return@withContext GqlResult(json = null, isPersistedQueryNotFound = true)
                }
                SpotifyGraphqlClient.log("E", "GQL $operationName returned error: $errorMsg")
                throw SpotifyException(400, "GraphQL: $errorMsg")
            }

            return@withContext GqlResult(json = responseJson, isPersistedQueryNotFound = false)
        }

        throw SpotifyException(429, "Rate limited after $maxRetries retries")
    }

    @kotlinx.serialization.Serializable
    class EmptyResponse

    suspend fun <T> authenticatedGet(
        endpoint: String,
        serializer: KSerializer<T>,
        failFastOn429: Boolean = false,
    ): T = withContext(Dispatchers.IO) {
        val token = requireToken(endpoint, "REST")
        val maxRetries = if (failFastOn429) 1 else 3
        val maxRetryDelaySec = 3L
        for (attempt in 0 until maxRetries) {
            val retrySuffix = if (attempt > 0) " [retry $attempt]" else ""
            SpotifyGraphqlClient.log("D", "REST GET $endpoint (token: ${token.take(8)}...)$retrySuffix")
            val connection = createRestConnection(endpoint)
            connection.setRequestProperty("Authorization", "Bearer $token")

            SpotifyGraphqlClient.log("D", "REST GET $endpoint -> ${connection.responseCode}")

            if (connection.responseCode == 401) {
                throw SpotifyException(401, "Token expired or invalid")
            }
            if (connection.responseCode == 429) {
                val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull() ?: (2L * (attempt + 1))
                if (failFastOn429 || retryAfter > maxRetryDelaySec) {
                    SpotifyGraphqlClient.log("W", "REST $endpoint -> 429, failing fast (retryAfter=${retryAfter}s)")
                    throw SpotifyException(429, "Rate limited", retryAfterSec = retryAfter)
                }
                if (attempt < maxRetries - 1) {
                    SpotifyGraphqlClient.log("W", "REST $endpoint -> 429, waiting ${retryAfter}s (attempt ${attempt + 1}/$maxRetries)")
                    delay(retryAfter * 1000)
                    continue
                }
                throw SpotifyException(429, "Rate limited", retryAfterSec = retryAfter)
            }
            return@withContext checkResponse(connection, "GET", endpoint).inputStream.bufferedReader().use { it.readText() }.let {
                json.decodeFromString(serializer, it)
            }
        }

        throw SpotifyException(429, "Rate limited after $maxRetries retries")
    }

    suspend fun <T> restPost(
        endpoint: String,
        serializer: KSerializer<T>,
        body: JsonObject? = null,
    ): T = withContext(Dispatchers.IO) {
        val token = requireToken(endpoint, "REST POST")
        val connection = createRestConnection(endpoint)
        connection.requestMethod = "POST"
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.doOutput = true
        body?.let { bodyObj ->
            connection.outputStream.use { outputStream ->
                outputStream.write(bodyObj.toString().toByteArray())
            }
        }
        return@withContext checkResponse(connection, "POST", endpoint).inputStream.bufferedReader().use { reader ->
            json.decodeFromString(serializer, reader.readText())
        }
    }

    suspend fun <T> restPut(
        endpoint: String,
        serializer: KSerializer<T>,
        body: JsonObject? = null,
    ): T = withContext(Dispatchers.IO) {
        val token = requireToken(endpoint, "REST PUT")
        val connection = createRestConnection(endpoint)
        connection.requestMethod = "PUT"
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.doOutput = true
        body?.let { bodyObj ->
            connection.outputStream.use { outputStream ->
                outputStream.write(bodyObj.toString().toByteArray())
            }
        }
        return@withContext checkResponse(connection, "PUT", endpoint).inputStream.bufferedReader().use { reader ->
            json.decodeFromString(serializer, reader.readText())
        }
    }

    suspend fun <T> restDelete(
        endpoint: String,
        serializer: KSerializer<T>,
    ): T = withContext(Dispatchers.IO) {
        val token = requireToken(endpoint, "REST DELETE")
        val connection = createRestConnection(endpoint)
        connection.requestMethod = "DELETE"
        connection.setRequestProperty("Authorization", "Bearer $token")
        return@withContext checkResponse(connection, "DELETE", endpoint).inputStream.bufferedReader().use { it.readText() }.let {
            json.decodeFromString(serializer, it)
        }
    }
}