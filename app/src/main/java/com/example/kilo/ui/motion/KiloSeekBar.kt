package com.example.kilo.ui.motion

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * GPU-drawn animated seek bar supporting all 6 SeekBarMotionStyle presets:
 * CLASSIC_HAIRLINE, LIQUID_SQUIGGLY, BEAT_PULSE_BAR, EQUALIZER_DASH, DOTS_TRAIL, and RIBBON_FILL.
 */
@Composable
fun KiloSeekBar(
    progress: Float,
    isPlaying: Boolean,
    accent: Color,
    audioEnergy: Float = 0.5f,
    onSeek: (Float) -> Unit,
    onSeekFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val motion = LocalKiloMotion.current
    var isScrubbing by remember { mutableStateOf(false) }

    val waveAmp by animateFloatAsState(
        targetValue = if (isPlaying && !isScrubbing) 1f else 0f,
        animationSpec = tween(240),
        label = "seekWaveAmp"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isScrubbing) 1.45f else 1.0f,
        animationSpec = motion.springSpec(),
        label = "seekThumbScale"
    )
    val infinite = rememberInfiniteTransition(label = "seekWavePhase")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "seekPhase"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(frac)
                    onSeekFinished?.invoke()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isScrubbing = true },
                    onDragEnd = {
                        isScrubbing = false
                        onSeekFinished?.invoke()
                    },
                    onDragCancel = {
                        isScrubbing = false
                        onSeekFinished?.invoke()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeek(frac)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val clamped = progress.coerceIn(0f, 1f)
            val activeX = size.width * clamped

            // Inactive background track
            drawLine(
                color = Color.White.copy(alpha = 0.18f),
                start = Offset(activeX, cy),
                end = Offset(size.width, cy),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )

            when (motion.seekBarStyle) {
                SeekBarMotionStyle.CLASSIC_HAIRLINE -> {
                    drawLine(
                        color = accent,
                        start = Offset(0f, cy),
                        end = Offset(activeX, cy),
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                SeekBarMotionStyle.LIQUID_SQUIGGLY -> {
                    val path = Path()
                    val step = 4f
                    val ampPx = 3.2.dp.toPx() * waveAmp
                    var x = 0f
                    path.moveTo(0f, cy)
                    while (x <= activeX) {
                        val y = cy + sin(x * 0.08f - phase) * ampPx
                        path.lineTo(x, y)
                        x += step
                    }
                    drawPath(
                        path = path,
                        color = accent,
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                SeekBarMotionStyle.BEAT_PULSE_BAR -> {
                    val pulsePx = (3.2f + audioEnergy.coerceIn(0f, 1f) * 3.5f * waveAmp).dp.toPx()
                    drawLine(
                        color = accent.copy(alpha = 0.35f),
                        start = Offset(0f, cy),
                        end = Offset(activeX, cy),
                        strokeWidth = pulsePx * 1.9f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = accent,
                        start = Offset(0f, cy),
                        end = Offset(activeX, cy),
                        strokeWidth = pulsePx,
                        cap = StrokeCap.Round
                    )
                }
                SeekBarMotionStyle.EQUALIZER_DASH -> {
                    val barSpacing = 7.dp.toPx()
                    var x = 2.dp.toPx()
                    var idx = 0
                    while (x < activeX) {
                        val dance = 0.35f + 0.65f * abs(sin(phase + idx * 0.65f))
                        val halfH = (2.dp.toPx() + 5.5.dp.toPx() * dance * waveAmp)
                        drawLine(
                            color = accent,
                            start = Offset(x, cy - halfH),
                            end = Offset(x, cy + halfH),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        x += barSpacing
                        idx++
                    }
                }
                SeekBarMotionStyle.DOTS_TRAIL -> {
                    val dotSpacing = 10.dp.toPx()
                    var x = 4.dp.toPx()
                    var idx = 0
                    while (x <= activeX) {
                        val pulse = 0.55f + 0.45f * abs(sin(phase - idx * 0.55f))
                        val r = (1.8f + 1.8f * pulse * waveAmp).dp.toPx()
                        drawCircle(
                            color = accent,
                            radius = r,
                            center = Offset(x, cy)
                        )
                        x += dotSpacing
                        idx++
                    }
                }
                SeekBarMotionStyle.RIBBON_FILL -> {
                    val glowWidth = (9.dp.toPx() + 3.dp.toPx() * waveAmp * abs(sin(phase)))
                    drawLine(
                        color = accent.copy(alpha = 0.25f),
                        start = Offset(0f, cy),
                        end = Offset(activeX, cy),
                        strokeWidth = glowWidth,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = accent,
                        start = Offset(0f, cy),
                        end = Offset(activeX, cy),
                        strokeWidth = 6.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Thumb
            drawCircle(
                color = accent,
                radius = 6.dp.toPx() * thumbScale,
                center = Offset(activeX, cy)
            )
        }
    }
}
