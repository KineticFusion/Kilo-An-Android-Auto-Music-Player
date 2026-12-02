package com.example.kilo.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Kilo Motion - Animation specifications, easing curves, and spring physics.
 *
 * Inspired by Prism's Motion tokens and Yuma's spring physics - provides
 * consistent motion language across the app.
 */
@Immutable
data class KiloMotion(
    val reduceMotion: Boolean = false,
    val isDark: Boolean = false
) {
    /** Duration tokens in milliseconds */
    val instant: Int = 0
    val fast: Int = if (reduceMotion) 0 else 150
    val medium: Int = if (reduceMotion) 0 else 300
    val slow: Int = if (reduceMotion) 0 else 500
    val xSlow: Int = if (reduceMotion) 0 else 700

    /** Standard Material 3 easing curves */
    val easingStandard: Easing = CubicBezierEasing(0.1f, 0.1f, 0.25f, 1f)
    val easingDecelerate: Easing = CubicBezierEasing(0.0f, 0.0f, 0.24f, 1f)
    val easingAccelerate: Easing = CubicBezierEasing(0.4f, 0.0f, 1f, 1f)
    val easingLinear: Easing = LinearEasing

    /** Spring specifications with BitChord-inspired physics */
    val springDefault: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessMedium,
        dampingRatio = Spring.DampingRatioMediumBouncy
    )
    val springGentle: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessLow,
        dampingRatio = Spring.DampingRatioMediumBouncy
    )
    val springStiff: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessHigh,
        dampingRatio = Spring.DampingRatioHighBouncy
    )
    val springVeryGentle: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessVeryLow,
        dampingRatio = Spring.DampingRatioMediumBouncy
    )

    /** Tween specifications for screen transitions */
    val tweenFast: TweenSpec<Float> = tween(fast, easing = easingDecelerate)
    val tweenMedium: TweenSpec<Float> = tween(medium, easing = easingStandard)
    val tweenSlow: TweenSpec<Float> = tween(slow, easing = easingDecelerate)
    val tweenXSlow: TweenSpec<Float> = tween(xSlow, easing = easingStandard)

    /** Keyframe specs for entrance/exit animations */
    val keyframesEnter = keyframes<Float> {
        durationMillis = medium
        0f at 0 with easingAccelerate
        1f at medium with easingDecelerate
    }
    val keyframesExit = keyframes<Float> {
        durationMillis = fast
        1f at 0 with easingStandard
        0f at fast with easingAccelerate
    }

    /** Shared element transition spec (Prism-style) */
    val sharedElement: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessMedium,
        dampingRatio = Spring.DampingRatioMediumBouncy
    )

    /** Page transition spec */
    val pageEnter: TweenSpec<Float> = tween(medium, easing = easingDecelerate)
    val pageExit: TweenSpec<Float> = tween(fast, easing = easingAccelerate)

    /** Modal bottom sheet transition */
    val bottomSheetEnter: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessLow,
        dampingRatio = Spring.DampingRatioMediumBouncy
    )
    val bottomSheetExit: TweenSpec<Float> = tween(fast, easing = easingAccelerate)

    /** Player expand/collapse animation */
    val playerExpand: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessMedium,
        dampingRatio = Spring.DampingRatioHighBouncy
    )
    val playerCollapse: TweenSpec<Float> = tween(medium, easing = easingStandard)

    /** Navigation bar hide/show */
    val navBarHide: TweenSpec<Float> = tween(fast, easing = easingAccelerate)
    val navBarShow: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessMedium,
        dampingRatio = Spring.DampingRatioMediumBouncy
    )

    /** Mini player expand/collapse */
    val miniPlayerExpand: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessMedium,
        dampingRatio = Spring.DampingRatioHighBouncy
    )
    val miniPlayerCollapse: TweenSpec<Float> = tween(medium, easing = easingStandard)

    /** Card press/tap feedback */
    val press: TweenSpec<Float> = tween(100, easing = easingLinear)
    val release: TweenSpec<Float> = tween(150, easing = easingDecelerate)

    /** Shimmer spec */
    val shimmerSpec: InfiniteRepeatableSpec<Float> = infiniteRepeatable(
        animation = tween(durationMillis = 1500, easing = easingLinear),
        repeatMode = RepeatMode.Restart
    )

    /** Pulse animation spec for recording/playing indicators */
    val pulseSpec: InfiniteRepeatableSpec<Float> = infiniteRepeatable(
        animation = tween(durationMillis = 1000, easing = easingStandard),
        repeatMode = RepeatMode.Reverse
    )

    /** Rotate animation spec for loading spinners */
    val rotateSpec: InfiniteRepeatableSpec<Float> = infiniteRepeatable(
        animation = tween(durationMillis = 1000, easing = easingLinear),
        repeatMode = RepeatMode.Restart
    )
}

/** Default motion instance for light theme */
val DefaultKiloMotion = KiloMotion(isDark = false)

/** Default motion instance for dark theme */
val DarkKiloMotion = KiloMotion(isDark = true)

/** Reduced motion variant for accessibility */
val ReducedKiloMotion = KiloMotion(reduceMotion = true)

/**
 * GPU-only snappy press-scale feedback (PRD v4.0: 0.96f on press, spring stiffness = 750f).
 * Uses non-consuming pointer observation so it works seamlessly alongside `.clickable`.
 */
fun Modifier.kiloPressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f
): Modifier = composed {
    if (!enabled) return@composed this
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 750f),
        label = "kiloPressScale"
    )
    this
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                try {
                    waitForUpOrCancellation()
                } finally {
                    pressed = false
                }
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}
