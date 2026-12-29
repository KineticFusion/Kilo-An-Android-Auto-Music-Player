package com.example.kilo.playback.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock

/**
 * Canonical URI helpers for KILO v3.9.0 Split-Plane Engine.
 * All queued MediaItems store `kilo://track/{canonicalId}` instead of expiring raw HTTPS URLs.
 * Legacy `vybe://stream/{id}` URIs remain supported during migration.
 */
object CanonicalMediaUri {
    const val SCHEME_KILO = "kilo"
    const val HOST_TRACK = "track"
    const val SCHEME_LEGACY_VYBE = "vybe"

    /** 5-minute expiry safety buffer for in-memory cached stream URLs. */
    const val EXPIRY_SAFETY_BUFFER_MS = 5L * 60_000L

    /** Resolver tier timeouts specified by Split-Plane architecture. */
    const val TIMEOUT_CUSTOM_FLAC_MS = 2_500L
    const val TIMEOUT_JIOSAAVN_MS = 3_000L
    const val TIMEOUT_YTM_MS = 4_000L
    const val TIMEOUT_CELLULAR_RECONNECT_WAIT_MS = 4_000L

    fun forTrack(canonicalId: String): Uri = Uri.parse("$SCHEME_KILO://$HOST_TRACK/$canonicalId")

    fun isCanonical(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase() ?: return false
        return scheme == SCHEME_KILO || scheme == SCHEME_LEGACY_VYBE
    }

    fun extractTrackId(uri: Uri?): String? {
        if (uri == null) return null
        val scheme = uri.scheme?.lowercase() ?: return null
        return if (scheme == SCHEME_KILO || scheme == SCHEME_LEGACY_VYBE) {
            uri.lastPathSegment?.takeIf(String::isNotBlank)
        } else null
    }

    fun hasValidatedInternet(context: Context): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Waits up to `maxWaitMs` (default 4 s) for cellular/Wi-Fi reconnect when Android Auto resumes
     * in a parking garage / tunnel transition.
     */
    fun awaitNetworkIfReconnecting(context: Context, maxWaitMs: Long = TIMEOUT_CELLULAR_RECONNECT_WAIT_MS): Boolean {
        if (hasValidatedInternet(context)) return true
        val deadline = SystemClock.elapsedRealtime() + maxWaitMs
        while (SystemClock.elapsedRealtime() < deadline) {
            try {
                Thread.sleep(200L)
            } catch (_: InterruptedException) {
                return hasValidatedInternet(context)
            }
            if (hasValidatedInternet(context)) {
                KiloEngineLog.info("networkReconnected during AA/resolver wait")
                return true
            }
        }
        return hasValidatedInternet(context)
    }
}
