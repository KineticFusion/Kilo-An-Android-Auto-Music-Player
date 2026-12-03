package com.example.kilo.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * GPU-only container for all 10 ArtworkSkipTransition styles plus all 16 active MotionPreset
 * live player artwork animations.
 */
@Composable
fun <T> ArtworkTransitionContainer(
    targetState: T,
    isPlaying: Boolean,
    audioEnergy: Float = 0f,
    direction: Int = 1,
    modifier: Modifier = Modifier,
    contentKey: (T) -> Any = { it as Any },
    content: @Composable (T) -> Unit
) {
    val motion = LocalKiloMotion.current
    val density = LocalDensity.current.density
    val dur = motion.durationMs(320)

    val infinite = rememberInfiniteTransition(label = "kiloArtworkIdle")
    val idlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "idlePhase"
    )
    val fastPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "fastPhase"
    )

    // VINYL_TURNTABLE (Spin) rotational inertia
    var vinylAngle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motion.preset, isPlaying) {
        if (motion.preset != MotionPreset.VINYL_TURNTABLE) {
            vinylAngle = 0f
            return@LaunchedEffect
        }
        var lastNs = System.nanoTime()
        var vel = if (isPlaying) 48f else 0f
        while (true) {
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNs = now
            val targetVel = if (isPlaying) 48f else 0f
            vel += (targetVel - vel) * (dt * 3.5f).coerceIn(0f, 1f)
            vinylAngle = (vinylAngle + vel * dt) % 360f
            if (!isPlaying && vel < 0.2f) break
            kotlinx.coroutines.delay(16L)
        }
    }

    // Track skip 3D animation progress
    val skipAnim = remember(contentKey(targetState)) { Animatable(0f) }
    LaunchedEffect(contentKey(targetState)) {
        skipAnim.snapTo(0f)
        skipAnim.animateTo(1f, animationSpec = motion.springSpec())
    }

    val activeWeight = if (isPlaying) 1f else 0f
    val energy = audioEnergy.coerceIn(0f, 1f)

    Box(
        modifier = modifier.graphicsLayer {
            cameraDistance = 16f * density
            if (activeWeight > 0f) {
                when (motion.preset) {
                    MotionPreset.PRISM_FLUID -> {
                        val s = 1f + sin(idlePhase) * 0.014f
                        scaleX = s
                        scaleY = s
                        translationY = sin(idlePhase) * 2.5f * density
                    }
                    MotionPreset.MELD_MAGNETIC -> {
                        rotationY = sin(idlePhase) * 3.5f
                    }
                    MotionPreset.VINYL_TURNTABLE -> {
                        rotationZ = vinylAngle
                    }
                    MotionPreset.BITCHORD_HYPERSNAP -> {
                        val s = 1f + abs(sin(fastPhase)) * 0.018f
                        scaleX = s
                        scaleY = s
                    }
                    MotionPreset.ZERO_GRAVITY -> {
                        translationY = sin(idlePhase) * 7f * density
                    }
                    MotionPreset.SPECTRUM_PULSE -> {
                        val beat = 1f + (0.015f + energy * 0.03f) * (0.5f + 0.5f * sin(fastPhase * 2f))
                        scaleX = beat
                        scaleY = beat
                    }
                    MotionPreset.YUMA_EDITORIAL -> {
                        translationX = sin(idlePhase) * 4.5f * density
                    }
                    MotionPreset.ORIGAMI_FOLD -> {
                        rotationX = sin(idlePhase) * 5.5f
                        rotationY = cos(idlePhase) * 5.5f
                    }
                    MotionPreset.LIQUID_MERCURY -> {
                        val bounce = abs(sin(fastPhase))
                        translationY = -bounce * 8f * density
                        scaleX = 1f + (1f - bounce) * 0.025f
                        scaleY = 1f - (1f - bounce) * 0.02f
                    }
                    MotionPreset.CYBER_SCANLINE -> {
                        rotationZ = sin(idlePhase) * 3.5f
                    }
                    MotionPreset.ZEN_SILK_DISSOLVE -> {
                        val s = 1f + sin(idlePhase) * 0.01f
                        scaleX = s
                        scaleY = s
                    }
                    MotionPreset.CASCADE_RIPPLE -> {
                        rotationX = sin(idlePhase) * 4f
                        rotationY = sin(idlePhase + 1.2f) * 6f
                    }
                    MotionPreset.BREATHE -> {
                        val s = 1f + sin(idlePhase) * 0.032f
                        scaleX = s
                        scaleY = s
                    }
                    MotionPreset.WOBBLE -> {
                        rotationZ = sin(fastPhase) * 5.5f
                        val s = 1f + abs(cos(fastPhase)) * 0.02f
                        scaleX = s
                        scaleY = s
                    }
                    MotionPreset.ORBIT -> {
                        translationX = cos(idlePhase) * 6f * density
                        translationY = sin(idlePhase) * 6f * density
                    }
                    MotionPreset.STILL -> Unit
                }
            }
        }
    ) {
        AnimatedContent(
            targetState = targetState,
            contentKey = contentKey,
            transitionSpec = { buildArtworkTransform(motion.artworkSkip, dur, direction) },
            label = "kiloArtworkSkip"
        ) { state ->
            val p = skipAnim.value
            Box(
                modifier = Modifier.graphicsLayer {
                    cameraDistance = 16f * density
                    when (motion.artworkSkip) {
                        ArtworkSkipTransition.COVER_FLOW_3D -> {
                            rotationY = (1f - p) * 45f * direction
                            val s = 0.82f + 0.18f * p
                            scaleX = s
                            scaleY = s
                        }
                        ArtworkSkipTransition.VINYL_SLEEVE -> {
                            rotationZ = (1f - p) * 5f * direction
                        }
                        ArtworkSkipTransition.CUBE_ROTATE_3D -> {
                            transformOrigin = TransformOrigin(if (direction >= 0) 0f else 1f, 0.5f)
                            rotationY = (1f - p) * 90f * direction
                        }
                        ArtworkSkipTransition.STACK_SHUFFLE -> {
                            translationY = (1f - p) * 20f * density
                            rotationZ = (1f - p) * -4f
                        }
                        ArtworkSkipTransition.FLIP_CARD -> {
                            rotationY = (1f - p) * 180f * direction
                        }
                        ArtworkSkipTransition.DROP_IN -> {
                            translationY = -(1f - p) * 32f * density
                            val s = 0.9f + 0.1f * p
                            scaleX = s
                            scaleY = s
                        }
                        ArtworkSkipTransition.SPIN_SWAP -> {
                            rotationZ = (1f - p) * 45f * direction
                            val s = 0.86f + 0.14f * p
                            scaleX = s
                            scaleY = s
                        }
                        ArtworkSkipTransition.ZOOM_BURST,
                        ArtworkSkipTransition.ELASTIC_POP,
                        ArtworkSkipTransition.LIQUID_CROSSFADE -> Unit
                    }
                }
            ) {
                content(state)
            }
        }
    }
}

private fun buildArtworkTransform(
    style: ArtworkSkipTransition,
    dur: Int,
    dir: Int
): ContentTransform {
    return when (style) {
        ArtworkSkipTransition.LIQUID_CROSSFADE ->
            (fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 1.06f)) togetherWith
                fadeOut(tween(dur))
        ArtworkSkipTransition.ELASTIC_POP ->
            (fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.88f)) togetherWith
                (fadeOut(tween(dur)) + scaleOut(tween(dur), targetScale = 0.85f))
        ArtworkSkipTransition.ZOOM_BURST ->
            (fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.65f)) togetherWith
                (fadeOut(tween(dur)) + scaleOut(tween(dur), targetScale = 1.18f))
        ArtworkSkipTransition.FLIP_CARD ->
            fadeIn(tween(dur)) togetherWith fadeOut(tween(dur / 2))
        ArtworkSkipTransition.DROP_IN,
        ArtworkSkipTransition.SPIN_SWAP,
        ArtworkSkipTransition.VINYL_SLEEVE,
        ArtworkSkipTransition.COVER_FLOW_3D,
        ArtworkSkipTransition.CUBE_ROTATE_3D,
        ArtworkSkipTransition.STACK_SHUFFLE ->
            (slideInHorizontally(tween(dur)) { (it * 0.45f * dir).toInt() } + fadeIn(tween(dur))) togetherWith
                (slideOutHorizontally(tween(dur)) { (-it * 0.45f * dir).toInt() } + fadeOut(tween(dur)))
    }
}
