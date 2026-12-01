package com.example.kilo.playback.stability

import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.Cache
import com.example.kilo.streaming.StreamInfo
import timber.log.Timber

/**
 * Classifies playback errors to determine recovery strategy.
 * Ported from YumaPlayer's PlaybackErrorClassifiers.
 */
object PlaybackErrorClassifiers {

    /** HTTP response codes that indicate a stream failure worth retrying with a fresh resolution. */
    val RETRYABLE_STREAM_RESPONSE_CODES = setOf(403, 404, 410, 416)

    /**
     * Finds a retryable stream failure (HTTP 403/404/410/416) in the exception chain.
     */
    fun findRetryableStreamFailure(
        error: PlaybackException,
    ): HttpDataSource.InvalidResponseCodeException? {
        var throwable: Throwable? = error.cause
        while (throwable != null) {
            if (throwable is HttpDataSource.InvalidResponseCodeException &&
                throwable.responseCode in RETRYABLE_STREAM_RESPONSE_CODES
            ) {
                return throwable
            }
            throwable = throwable.cause
        }
        return null
    }

    /**
     * Checks if the error is a retryable remote parser failure.
     * Includes malformed container errors and specific extraction issues.
     */
    fun isRetryableRemoteParserFailure(error: PlaybackException): Boolean {
        if (
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        ) {
            return true
        }

        var throwable: Throwable? = error.cause
        while (throwable != null) {
            if (throwable.message?.contains("Skipping atom with length", ignoreCase = true) == true) {
                return true
            }
            throwable = throwable.cause
        }
        return false
    }

    /**
     * Detects cache corruption or truncated stream errors.
     * Matches YumaPlayer's isCacheCorruptionError logic.
     */
    fun isCacheCorruptionError(
        error: PlaybackException,
        isContentCached: Boolean,
    ): Boolean {
        val isIoError =
            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
        val isContainerParseError =
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED

        if (!isIoError && !isContainerParseError) {
            return false
        }

        var throwable: Throwable? = error.cause
        while (throwable != null) {
            when {
                throwable is IllegalStateException || throwable is IllegalArgumentException -> {
                    if (throwable.stackTrace.any { it.className.startsWith("androidx.media3.extractor") }) {
                        return true
                    }
                }

                isContainerParseError && isContentCached && throwable is ParserException -> {
                    return true
                }

                isContainerParseError && isContentCached &&
                    throwable.message?.let {
                        it.contains("Invalid integer size", ignoreCase = true) ||
                            it.contains("Skipping atom with length", ignoreCase = true) ||
                            it.contains("contentIsMalformed=true", ignoreCase = true)
                    } == true -> {
                    return true
                }
            }
            throwable = throwable.cause
        }
        return false
    }

    /**
     * Checks if any cache has data for the given media ID.
     */
    fun hasAnyCachedData(
        mediaId: String,
        isFullyCached: Boolean,
        vararg caches: Cache?,
    ): Boolean {
        return isFullyCached || runCatching {
            caches.any { it?.getCachedSpans(mediaId)?.isNotEmpty() == true }
        }.getOrDefault(false)
    }

    /**
     * Finds a login recovery target URL in the exception chain.
     * Returns the target URL if a login is required (e.g., age-gated content).
     */
    fun findLoginRecoveryTarget(error: PlaybackException): String? {
        var throwable: Throwable? = error.cause
        while (throwable != null) {
            if (throwable is InvalidPlaybackLoginContextException) {
                return throwable.targetUrl
            }
            throwable = throwable.cause
        }
        return null
    }

    /**
     * Checks if the exception chain contains a login required exception.
     */
    fun hasLoginRequiredException(error: PlaybackException): Boolean {
        var throwable: Throwable? = error.cause
        while (throwable != null) {
            if (throwable is LoginRequiredForPlaybackException) {
                return true
            }
            throwable = throwable.cause
        }
        return false
    }

    /**
     * Exception thrown when playback requires a valid YouTube Music login context.
     * Carries the target URL for OAuth recovery.
     */
    class InvalidPlaybackLoginContextException(
        val targetUrl: String,
        message: String? = null,
        cause: Throwable? = null
    ) : Exception(message, cause)

    /**
     * Exception thrown when playback is blocked because user must authenticate with YouTube Music.
     */
    class LoginRequiredForPlaybackException(
        message: String? = null,
        cause: Throwable? = null
    ) : Exception(message, cause)
}