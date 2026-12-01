package com.example.kilo.spotify

import java.net.HttpURLConnection

/**
 * Shared HTTP headers for Spotify Web Player requests.
 * Ensures we get the real web-player bundles instead of error-page bundles.
 */
object SpotifyWebHeaders {

    private const val DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36"

    private const val SEC_CH_UA = "\"Google Chrome\";v=\"135\", \"Not-A.Brand\";v=\"8\", \"Chromium\";v=\"135\""
    private const val SEC_CH_UA_MOBILE = "?0"
    private const val SEC_CH_UA_PLATFORM = "\"Windows\""

    /**
     * Applies full desktop browser headers for HTML page fetches (open.spotify.com)
     */
    fun applyHtmlHeaders(connection: HttpURLConnection, cookie: String? = null) {
        connection.setRequestProperty("User-Agent", DESKTOP_CHROME_UA)
        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        connection.setRequestProperty("Sec-Ch-Ua", SEC_CH_UA)
        connection.setRequestProperty("Sec-Ch-Ua-Mobile", SEC_CH_UA_MOBILE)
        connection.setRequestProperty("Sec-Ch-Ua-Platform", SEC_CH_UA_PLATFORM)
        connection.setRequestProperty("Sec-Fetch-Dest", "document")
        connection.setRequestProperty("Sec-Fetch-Mode", "navigate")
        connection.setRequestProperty("Sec-Fetch-Site", "none")
        connection.setRequestProperty("Sec-Fetch-User", "?1")
        connection.setRequestProperty("Upgrade-Insecure-Requests", "1")
        connection.setRequestProperty("Cache-Control", "max-age=0")

        if (cookie != null && cookie.isNotBlank()) {
            connection.setRequestProperty("Cookie", cookie)
        }
    }

    /**
     * Applies headers for JS bundle fetches (CDN URLs)
     */
    fun applyBundleHeaders(connection: HttpURLConnection) {
        connection.setRequestProperty("User-Agent", DESKTOP_CHROME_UA)
        connection.setRequestProperty("Accept", "*/*")
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        connection.setRequestProperty("Sec-Ch-Ua", SEC_CH_UA)
        connection.setRequestProperty("Sec-Ch-Ua-Mobile", SEC_CH_UA_MOBILE)
        connection.setRequestProperty("Sec-Ch-Ua-Platform", SEC_CH_UA_PLATFORM)
        connection.setRequestProperty("Sec-Fetch-Dest", "script")
        connection.setRequestProperty("Sec-Fetch-Mode", "no-cors")
        connection.setRequestProperty("Sec-Fetch-Site", "cross-site")
        connection.setRequestProperty("Referer", "https://open.spotify.com/")
        connection.setRequestProperty("Origin", "https://open.spotify.com")
    }

    /**
     * Applies headers for API token endpoint
     */
    fun applyTokenHeaders(connection: HttpURLConnection, spDc: String) {
        connection.setRequestProperty("User-Agent", DESKTOP_CHROME_UA)
        connection.setRequestProperty("Accept", "application/json, text/plain, */*")
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        connection.setRequestProperty("Sec-Ch-Ua", SEC_CH_UA)
        connection.setRequestProperty("Sec-Ch-Ua-Mobile", SEC_CH_UA_MOBILE)
        connection.setRequestProperty("Sec-Ch-Ua-Platform", SEC_CH_UA_PLATFORM)
        connection.setRequestProperty("Sec-Fetch-Dest", "empty")
        connection.setRequestProperty("Sec-Fetch-Mode", "cors")
        connection.setRequestProperty("Sec-Fetch-Site", "same-origin")
        connection.setRequestProperty("Referer", "https://open.spotify.com/")
        connection.setRequestProperty("Origin", "https://open.spotify.com")
        connection.setRequestProperty("Cookie", "sp_dc=$spDc")
        connection.setRequestProperty("App-Platform", "WebPlayer")
    }

    /**
     * Applies headers for GraphQL Pathfinder requests
     */
    fun applyGraphQLHeaders(connection: HttpURLConnection, accessToken: String, clientToken: String) {
        connection.setRequestProperty("Authorization", "Bearer $accessToken")
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("X-Spotify-Client-Token", clientToken)
        connection.setRequestProperty("App-Platform", "WebPlayer")
        connection.setRequestProperty("User-Agent", DESKTOP_CHROME_UA)
        connection.setRequestProperty("Origin", "https://open.spotify.com")
        connection.setRequestProperty("Referer", "https://open.spotify.com/")
        connection.setRequestProperty("Sec-Ch-Ua", SEC_CH_UA)
        connection.setRequestProperty("Sec-Ch-Ua-Mobile", SEC_CH_UA_MOBILE)
        connection.setRequestProperty("Sec-Ch-Ua-Platform", SEC_CH_UA_PLATFORM)
        connection.setRequestProperty("Sec-Fetch-Dest", "empty")
        connection.setRequestProperty("Sec-Fetch-Mode", "cors")
        connection.setRequestProperty("Sec-Fetch-Site", "same-site")
    }

    /**
     * Applies headers for server-time endpoint
     */
    fun applyServerTimeHeaders(connection: HttpURLConnection) {
        connection.setRequestProperty("User-Agent", DESKTOP_CHROME_UA)
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        connection.setRequestProperty("Sec-Ch-Ua", SEC_CH_UA)
        connection.setRequestProperty("Sec-Ch-Ua-Mobile", SEC_CH_UA_MOBILE)
        connection.setRequestProperty("Sec-Ch-Ua-Platform", SEC_CH_UA_PLATFORM)
        connection.setRequestProperty("Sec-Fetch-Dest", "empty")
        connection.setRequestProperty("Sec-Fetch-Mode", "cors")
        connection.setRequestProperty("Sec-Fetch-Site", "same-origin")
        connection.setRequestProperty("Referer", "https://open.spotify.com/")
        connection.setRequestProperty("Origin", "https://open.spotify.com")
    }
}