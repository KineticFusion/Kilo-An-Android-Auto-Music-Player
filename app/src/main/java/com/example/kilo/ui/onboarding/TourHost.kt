package com.example.kilo.ui.onboarding

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.kilo.ui.onboarding.TourConfig
import com.example.kilo.ui.onboarding.TourManager
import com.example.kilo.ui.onboarding.PrismTourDialog
import com.example.kilo.ui.onboarding.TourStep
import com.example.kilo.ui.onboarding.TourSteps
import com.example.kilo.ui.onboarding.rememberTourManager

/**
 * Host composable that manages the Prism-style onboarding tour lifecycle.
 * Uses a Dialog-based approach (Prism-style) instead of anchor-based overlay.
 * Shows the tour for new users and calls onTourComplete when finished.
 */
@Composable
fun TourHost(
    content: @Composable () -> Unit,
    onTourComplete: () -> Unit = {},
    config: TourConfig = TourConfig()
) {
    val tourManager = rememberTourManager()

    // Tour state
    var showTour by remember { mutableStateOf(false) }
    var currentStepIndex by remember { mutableStateOf(0) }

    // Check if tour should be shown on first composition
    LaunchedEffect(Unit) {
        val shouldShow = tourManager.shouldShowTour()
        val isCompleted = tourManager.isTourCompleted()
        Log.d("TourHost", "Initial check: shouldShowTour=$shouldShow, isTourCompleted=$isCompleted")

        if (shouldShow && !isCompleted) {
            currentStepIndex = tourManager.getCurrentStep()
            showTour = true
            Log.d("TourHost", "Starting tour at step $currentStepIndex")
        } else {
            showTour = false
            Log.d("TourHost", "Tour not needed, showTour=false")
        }
    }

    // Debug logging
    LaunchedEffect(showTour, currentStepIndex) {
        Log.d("TourHost", "State changed: showTour=$showTour, currentStepIndex=$currentStepIndex, isTourCompleted=${tourManager.isTourCompleted()}")
    }

    // Tour step - read current step from tourManager if tour is active
    val currentStep: TourStep? = if (showTour) TourSteps.getStep(currentStepIndex) else null
    val totalSteps = TourSteps.stepCount

    // Render main content
    content()

    // Handle system back button during tour
    BackHandler(enabled = showTour) {
        if (currentStepIndex > 0) {
            if (tourManager.previousStep()) {
                currentStepIndex = tourManager.getCurrentStep()
                Log.d("TourHost", "BackHandler: Went back to step $currentStepIndex")
            }
        } else {
            // On first step, skip the tour
            tourManager.skipTour()
            showTour = false
            onTourComplete()
            Log.d("TourHost", "BackHandler: Skipped tour from first step")
        }
    }

    // Render Prism-style tour dialog on top (no anchor needed - self-contained)
    if (showTour && currentStep != null) {
        Log.d("TourHost", "Rendering PrismTourDialog for step ${currentStep.id}")
        PrismTourDialog(
            currentStep = currentStep,
            stepIndex = currentStepIndex,
            totalSteps = totalSteps,
            config = config,
            onNext = {
                Log.d("TourHost", "onNext clicked, currentStepIndex=$currentStepIndex")
                if (tourManager.nextStep()) {
                    currentStepIndex = tourManager.getCurrentStep()
                    Log.d("TourHost", "Advanced to step $currentStepIndex")
                } else {
                    showTour = false
                    onTourComplete()
                    Log.d("TourHost", "Tour completed")
                }
            },
            onSkip = {
                Log.d("TourHost", "onSkip clicked")
                tourManager.skipTour()
                showTour = false
                onTourComplete()
            },
            onDone = {
                Log.d("TourHost", "onDone clicked")
                tourManager.completeTour()
                showTour = false
                onTourComplete()
            },
            onDismiss = {
                Log.d("TourHost", "onDismiss clicked")
                tourManager.skipTour()
                showTour = false
                onTourComplete()
            }
        )
    } else if (showTour) {
        Log.w("TourHost", "showTour=true but currentStep is null for index $currentStepIndex")
        showTour = false
    }
}