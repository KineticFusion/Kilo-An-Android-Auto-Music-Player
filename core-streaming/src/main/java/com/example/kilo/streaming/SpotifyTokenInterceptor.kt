package com.example.kilo.streaming

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Spotify Bearer token interceptor - captures Authorization headers from api.spotify.com requests
 * and stores them for later use by other components.
 */
class SpotifyTokenInterceptor {
    private var capturedToken: String? = null
    @Volatile private var captureExpiry: Long = 0
    private var captureListener: ((String) -> Unit)? = null
    private var tokenCaptureJob: CompletableDeferred<String?>? = null

    companion object {
        const val TOKEN_VALIDITY_BUFFER_MS = 55 * 60 * 1000L // 55 minutes
    }

    fun setCaptureListener(listener: (String) -> Unit) {
        captureListener = listener
    }

    fun onTokenCaptured(token: String) {
        capturedToken = token
        captureExpiry = System.currentTimeMillis() + TOKEN_VALIDITY_BUFFER_MS
        captureListener?.invoke(token)
        tokenCaptureJob?.complete(token)
        Log.d("SpotifyTokenInterceptor", "Bearer token captured: ${token.take(20)}... (valid ~55min)")
    }

    /**
     * Returns the captured token if still valid (with expiration buffer).
     * Returns null if no token was captured or if it has expired.
     */
    fun getCapturedToken(): String? {
        return if (capturedToken != null && System.currentTimeMillis() < captureExpiry) capturedToken else null
    }

    /**
     * Waits for a token to be captured with a timeout.
     * Returns the token if captured within timeout, null otherwise.
     * Also returns immediately if a token is already available.
     */
    suspend fun awaitTokenCapture(timeoutMs: Long = 25_000L): String? {
        // Return immediately if we already have a valid token
        getCapturedToken()?.let { return it }

        // Ensure there's a job to wait on, creating one if needed
        // Must create job BEFORE any other thread could call onTokenCaptured
        if (tokenCaptureJob == null) {
            tokenCaptureJob = CompletableDeferred<String?>()
        }

        // Wait for the token with timeout
        return withTimeoutOrNull(timeoutMs) { tokenCaptureJob!!.await() }
    }

    /**
     * Sets up a new token capture await job (used when starting a new auth flow).
     * Clears any existing captured token first.
     * Completes any pending job to prevent coroutines from hanging.
     */
    fun prepareForNewCapture() {
        capturedToken = null
        captureExpiry = 0
        // Complete the existing job if it exists and is not already completed
        // This prevents any awaiting coroutines from hanging
        val oldJob = tokenCaptureJob
        if (oldJob != null && !oldJob.isCompleted) {
            oldJob.complete(null)
        }
        tokenCaptureJob = CompletableDeferred()
    }

    /**
     * Clears the captured token - useful when logging out or re-authenticating.
     */
    fun clear() {
        capturedToken = null
        captureExpiry = 0
        tokenCaptureJob?.completeExceptionally(RuntimeException("Auth cancelled"))
        tokenCaptureJob = null
    }
}