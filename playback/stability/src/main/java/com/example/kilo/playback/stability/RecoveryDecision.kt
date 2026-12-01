package com.example.kilo.playback.stability

import androidx.media3.common.C

/**
 * Recovery decisions returned by the error router, matching YumaPlayer's pattern.
 * Determines what action the player should take after a playback error.
 */
sealed interface RecoveryDecision {
    /** Retry the current track with a fresh stream resolution. */
    data object Retry : RecoveryDecision

    /** Skip to the next track in the queue. */
    data object SkipNext : RecoveryDecision

    /** Stop playback entirely. */
    data object Stop : RecoveryDecision

    /** Wait for network connectivity to return. */
    data object WaitForNetwork : RecoveryDecision

    /** Requires user login to YouTube Music (e.g., age-gated content). */
    data class RequireLogin(
        val mediaId: String,
        val targetUrl: String,
    ) : RecoveryDecision

    /** Show a user-facing toast with the given message. */
    data class ShowToast(
        val message: String,
    ) : RecoveryDecision

    /** No specific recovery action; let the default handler decide. */
    data object None : RecoveryDecision
}

/**
 * Maximum consecutive playback errors before stopping instead of skipping.
 * Matches YumaPlayer's MAX_CONSECUTIVE_ERR.
 */
const val MAX_CONSECUTIVE_ERR = 5