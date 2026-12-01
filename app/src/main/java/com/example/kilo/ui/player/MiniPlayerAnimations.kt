package com.example.kilo.ui.player

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlin.math.max

/**
 * Animation specifications for the floating mini-player.
 * Provides spring-based animations for expand/collapse, drag, and bounce effects.
 */
object MiniPlayerAnimations {

    // Spring configurations
    val ExpandSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.75f, // Spring.DampingRatioMediumBouncy
        stiffness = 1500f // Spring.StiffnessMedium
    )

    val CollapseSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.75f, // Spring.DampingRatioMediumBouncy
        stiffness = 1500f // Spring.StiffnessMedium
    )

    val BubbleSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.9f, // Spring.DampingRatioHighBouncy
        stiffness = 500f // Spring.StiffnessLow
    )

    val SnapSpring: AnimationSpec<Float> = spring(
        dampingRatio = 1.0f, // Spring.DampingRatioNoBouncy
        stiffness = 2000f // Spring.StiffnessHigh
    )

    val ArtworkScaleSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.75f, // Spring.DampingRatioMediumBouncy
        stiffness = 1000f // Spring.StiffnessMediumLow
    )

    val ContentFadeSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.9f, // Spring.DampingRatioHighBouncy
        stiffness = 1500f // Spring.StiffnessMedium
    )

    // Duration-based animations (fallback for reduced motion)
    val ExpandTween: androidx.compose.animation.core.TweenSpec<Float> = tween<Float>(
        durationMillis = 400,
        easing = { input -> 1 - (1 - input) * (1 - input) * (1 - input) } // cubic out
    )

    val CollapseTween: androidx.compose.animation.core.TweenSpec<Float> = tween<Float>(
        durationMillis = 350,
        easing = { input -> input * input * input } // cubic in
    )

    val BubbleTween: androidx.compose.animation.core.TweenSpec<Float> = tween<Float>(
        durationMillis = 300,
        easing = { input -> 1 - (1 - input) * (1 - input) } // quadratic out
    )

    // Animation specs for different states
    fun expandSpec(reduceMotion: Boolean): AnimationSpec<Float> =
        if (reduceMotion) ExpandTween else ExpandSpring

    fun collapseSpec(reduceMotion: Boolean): AnimationSpec<Float> =
        if (reduceMotion) CollapseTween else CollapseSpring

    fun bubbleSpec(reduceMotion: Boolean): AnimationSpec<Float> =
        if (reduceMotion) BubbleTween else BubbleSpring

    fun snapSpec(reduceMotion: Boolean): AnimationSpec<Float> =
        if (reduceMotion) tween(200) else SnapSpring

    // Key animation progress thresholds
    const val ARTWORK_SCALE_START = 0.0f      // When artwork starts scaling
    const val ARTWORK_SCALE_END = 0.3f        // When artwork finishes scaling
    const val CONTENT_FADE_START = 0.2f       // When content starts fading in
    const val CONTENT_FADE_END = 0.6f         // When content fully visible
    const val BACKGROUND_BLUR_START = 0.1f    // When background blur starts
    const val BACKGROUND_BLUR_END = 0.5f      // When background blur complete
    const val PROGRESS_BAR_APPEAR = 0.4f      // When progress bar appears
    const val CONTROLS_APPEAR = 0.5f          // When playback controls appear
    const val LYRICS_APPEAR = 0.7f            // When lyrics area appears

    // Bubble size constants
    const val BUBBLE_SIZE_DP = 72f
    const val BUBBLE_SIZE_COLLAPSED_DP = 64f
    const val EXPANDED_ARTWORK_SIZE_RATIO = 0.45f // 45% of screen height
    const val EXPANDED_ARTWORK_MIN_DP = 280f
    const val EXPANDED_ARTWORK_MAX_DP = 420f

    // Shadow elevation
    const val BUBBLE_ELEVATION_DP = 8f
    const val BUBBLE_ELEVATION_DRAGGING_DP = 16f
    const val EXPANDED_ELEVATION_DP = 24f

    // Corner radius progression
    const val BUBBLE_CORNER_RADIUS_DP = 36f // Full circle
    const val EXPANDED_CORNER_RADIUS_START_DP = 36f
    const val EXPANDED_CORNER_RADIUS_END_DP = 0f // Sharp corners when fully expanded

    /**
     * Calculates artwork scale based on expand progress.
     * @param progress 0 = collapsed, 1 = expanded
     * @return Scale factor for artwork (1.0 = bubble size, up to full screen)
     */
    fun calculateArtworkScale(progress: Float): Float {
        return when {
            progress < ARTWORK_SCALE_START -> 1f
            progress < ARTWORK_SCALE_END -> {
                val localProgress = (progress - ARTWORK_SCALE_START) / (ARTWORK_SCALE_END - ARTWORK_SCALE_START)
                1f + localProgress * 3f // Scale up to 4x
            }
            else -> 4f
        }
    }

    /**
     * Calculates content alpha based on expand progress.
     */
    fun calculateContentAlpha(progress: Float): Float {
        return when {
            progress < CONTENT_FADE_START -> 0f
            progress < CONTENT_FADE_END -> {
                (progress - CONTENT_FADE_START) / (CONTENT_FADE_END - CONTENT_FADE_START)
            }
            else -> 1f
        }
    }

    /**
     * Calculates background blur intensity based on expand progress.
     */
    fun calculateBlurIntensity(progress: Float): Float {
        return when {
            progress < BACKGROUND_BLUR_START -> 0f
            progress < BACKGROUND_BLUR_END -> {
                (progress - BACKGROUND_BLUR_START) / (BACKGROUND_BLUR_END - BACKGROUND_BLUR_START)
            }
            else -> 1f
        }
    }

    /**
     * Calculates corner radius based on expand progress.
     */
    fun calculateCornerRadius(progress: Float): Float {
        return EXPANDED_CORNER_RADIUS_START_DP + (EXPANDED_CORNER_RADIUS_END_DP - EXPANDED_CORNER_RADIUS_START_DP) * progress
    }

    /**
     * Calculates shadow elevation based on expand progress and drag state.
     */
    fun calculateElevation(progress: Float, isDragging: Boolean): Float {
        val baseElevation = BUBBLE_ELEVATION_DP + (EXPANDED_ELEVATION_DP - BUBBLE_ELEVATION_DP) * progress
        return if (isDragging) max(baseElevation, BUBBLE_ELEVATION_DRAGGING_DP) else baseElevation
    }
}