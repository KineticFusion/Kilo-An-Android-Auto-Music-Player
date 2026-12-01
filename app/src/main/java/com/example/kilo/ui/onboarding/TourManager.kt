package com.example.kilo.ui.onboarding

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Manages the state of the Quick Navigation Tour.
 * Handles showing/hiding the tour, tracking current step, and persistence via SharedPreferences.
 */
class TourManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("kilo_tour_prefs_v2", Context.MODE_PRIVATE)
    private val KEY_TOUR_COMPLETED = "tour_completed"
    private val KEY_CURRENT_STEP = "tour_current_step"
    private val KEY_TOUR_VERSION = "tour_version"

    companion object {
        const val TOUR_VERSION = 3
        const val MAX_STEPS = 7
    }

    /**
     * Checks if the tour has been completed (should not show again).
     */
    fun isTourCompleted(): Boolean = prefs.getBoolean(KEY_TOUR_COMPLETED, false)

    /**
     * Checks if the tour should be shown (first launch or version bump).
     */
    fun shouldShowTour(): Boolean = !isTourCompleted() && prefs.getInt(KEY_TOUR_VERSION, 0) < TOUR_VERSION

    /**
     * Gets the current step index (0-based).
     */
    fun getCurrentStep(): Int = prefs.getInt(KEY_CURRENT_STEP, 0)

    /**
     * Marks the tour as completed and saves to SharedPreferences.
     */
    fun completeTour() {
        prefs.edit()
            .putBoolean(KEY_TOUR_COMPLETED, true)
            .putInt(KEY_TOUR_VERSION, TOUR_VERSION)
            .putInt(KEY_CURRENT_STEP, 0)
            .apply()
    }

    /**
     * Advances to the next step.
     * Returns true if there are more steps, false if tour is complete.
     */
    fun nextStep(): Boolean {
        val current = getCurrentStep()
        val next = current + 1
        if (next >= MAX_STEPS) {
            completeTour()
            return false
        } else {
            prefs.edit().putInt(KEY_CURRENT_STEP, next).apply()
            return true
        }
    }

    /**
     * Skips the tour entirely.
     */
    fun skipTour() {
        completeTour()
    }

    /**
     * Goes back to the previous step.
     * Returns true if there is a previous step, false if already at first step.
     */
    fun previousStep(): Boolean {
        val current = getCurrentStep()
        if (current > 0) {
            prefs.edit().putInt(KEY_CURRENT_STEP, current - 1).apply()
            return true
        }
        return false
    }

    /**
     * Resets the tour to the beginning (for testing or re-showing).
     */
    fun resetTour() {
        prefs.edit()
            .putBoolean(KEY_TOUR_COMPLETED, false)
            .putInt(KEY_CURRENT_STEP, 0)
            .putInt(KEY_TOUR_VERSION, 0)
            .apply()
    }

    /**
     * Sets a specific step (for deep linking or testing).
     */
    fun setCurrentStep(step: Int) {
        prefs.edit().putInt(KEY_CURRENT_STEP, step.coerceIn(0, MAX_STEPS - 1)).apply()
    }
}

/**
 * Composable to provide TourManager to the composition tree.
 */
@Composable
fun ProvideTourManager(
    context: Context = LocalContext.current,
    manager: TourManager = remember { TourManager(context) },
    content: @Composable (TourManager) -> Unit
) {
    CompositionLocalProvider(LocalTourManager provides manager) {
        content(manager)
    }
}

/**
 * CompositionLocal to access TourManager anywhere in the composition.
 */
private val LocalTourManager = staticCompositionLocalOf<TourManager> {
    error("TourManager not provided. Wrap your content with ProvideTourManager.")
}

/**
 * Gets the current TourManager instance.
 */
@Composable
fun rememberTourManager(): TourManager = LocalTourManager.current