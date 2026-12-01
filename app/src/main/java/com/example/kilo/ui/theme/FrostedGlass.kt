package com.example.kilo.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Frosted-glass helpers (PRD Phase 3 / Pillar D, BitChord).
 *
 * Kilo's existing `SkinTheme.glassStyle` + `primaryPanelColor` already drive glass
 * surfaces; this adds a single `reduceDynamicBlur` switch (BitChord pattern) and a
 * lightweight glass overlay. When a Haze `HazeState`/`optimizedHazeEffect(0.33)`
 * source is wired, prefer it; [reduceDynamicBlur] then swaps glass for solid
 * containers and skips backdrop recording.
 */
val LocalReduceDynamicBlur = compositionLocalOf { false }

/** Draw a frosted tint + hairline border. Cheap; pair with `Modifier.blur` upstream when `!reduceDynamicBlur`. */
fun Modifier.frostedGlass(
    container: Color,
    borderColor: Color = Color.White.copy(alpha = 0.18f),
    cornerRadius: Dp = 24.dp,
    tintAlpha: Float = 0.55f
): Modifier = drawBehind {
    val radiusPx = cornerRadius.toPx()
    drawRoundRect(
        color = container.copy(alpha = tintAlpha),
        cornerRadius = CornerRadius(radiusPx, radiusPx)
    )
    drawRoundRect(
        color = borderColor,
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f)
    )
}

/** BitChord `optimizedHazeEffect` downscale factor. */
const val KILO_HAZE_INPUT_SCALE: Float = 0.33f
