package com.example.kilo.karaoke

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Controller for managing karaoke mode settings.
 * This class contains karaoke-specific functionality that doesn't depend on ExoPlayer.
 * The app module handles ExoPlayer integration directly (attaching/detaching processors).
 *
 * Usage:
 * ```kotlin
 * val karaokeController = KaraokePlaybackController(context)
 * karaokeController.initialize()
 *
 * // Control karaoke settings
 * karaokeController.enableKaraokeMode()
 * karaokeController.setVocalLevel(0.0f)
 * karaokeController.setPitchSemitones(2)
 *
 * // App module handles ExoPlayer attachment:
 * if (karaokeController.isKaraokeModeEnabled()) {
 *     sing.attachToPlayer(player)  // Direct call to Sing
 * }
 * ```
 */
class KaraokePlaybackController(
    private val context: Context
) {
    private val singIntegration = SingIntegration(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isKaraokeEnabled = false

    /**
     * Initialize the karaoke system (loads AI model).
     * Call during service creation.
     */
    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        singIntegration.initialize()
    }

    /**
     * Enable karaoke mode (removes vocals, enables pitch control).
     */
    fun enableKaraokeMode() {
        isKaraokeEnabled = true
        singIntegration.setVocalLevel(0.0f) // Pure karaoke
    }

    /**
     * Disable karaoke mode (restore original vocals).
     */
    fun disableKaraokeMode() {
        isKaraokeEnabled = false
        singIntegration.resetToDefaults()
    }

    /**
     * Toggle karaoke mode.
     */
    fun toggleKaraokeMode(): Boolean {
        if (isKaraokeEnabled) {
            disableKaraokeMode()
        } else {
            enableKaraokeMode()
        }
        return isKaraokeEnabled
    }

    /**
     * Check if karaoke mode is currently active.
     */
    fun isKaraokeModeEnabled(): Boolean = isKaraokeEnabled

    /**
     * Set vocal level (0.0 = karaoke, 1.0 = original).
     */
    fun setVocalLevel(level: Float) {
        singIntegration.setVocalLevel(level)
    }

    /**
     * Set pitch shift (-6 to +6 semitones).
     */
    fun setPitchSemitones(semitones: Int) {
        singIntegration.setPitchSemitones(semitones)
    }

    /** Lyrics sync offset (-2000ms..+2000ms). */
    fun setSyncOffsetMs(ms: Int) {
        singIntegration.setSyncOffsetMs(ms)
    }

    /**
     * Reset all settings to defaults.
     */
    fun resetSettings() {
        singIntegration.resetToDefaults()
    }

    /**
     * Get the Sing instance for advanced operations (vocal separation, recording, etc.).
     */
    fun getSing(): Sing = singIntegration.getSing()

    /**
     * Get the SingIntegration for UI binding.
     */
    fun getSingIntegration(): SingIntegration = singIntegration

    /**
     * Release resources.
     */
    fun release() {
        singIntegration.release()
        scope.cancel()
    }
}