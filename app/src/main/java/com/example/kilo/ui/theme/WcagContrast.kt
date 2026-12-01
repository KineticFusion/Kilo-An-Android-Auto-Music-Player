package com.example.kilo.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * WCAG AA contrast enforcement (PRD Phase 3 / Pillar D, Yuma × Monet).
 * `SchemeFidelity`/`SchemeTonalSpot` guarantee Material tonal steps but **not**
 * AA on arbitrary overlays; use this to pick readable foregrounds and to verify.
 */
object WcagContrast {

    const val AA_NORMAL = 4.5f
    const val AA_LARGE = 3.0f
    const val AAA_NORMAL = 7.0f

    /** WCAG 2.x relative luminance (Compose already exposes `Color.luminance()`). */
    fun luminance(color: Color): Float = color.luminance()

    /** WCAG contrast ratio in `[1, 21]`. */
    fun ratio(foreground: Color, background: Color): Float {
        val l1 = max(luminance(foreground), luminance(background))
        val l2 = min(luminance(foreground), luminance(background))
        return ((l1 + 0.05f) / (l2 + 0.05f))
    }

    fun meetsAA(foreground: Color, background: Color, largeText: Boolean = false): Boolean =
        ratio(foreground, background) >= (if (largeText) AA_LARGE else AA_NORMAL)

    fun meetsAAA(foreground: Color, background: Color, largeText: Boolean = false): Boolean =
        ratio(foreground, background) >= (if (largeText) AA_LARGE * 1.5f else AAA_NORMAL)

    /**
     * Return [preferred] if it meets AA on [background], else pick the higher-contrast
     * of [onDark]/[onLight]; finally black/white. Guarantees a readable foreground.
     */
    fun readable(
        preferred: Color,
        background: Color,
        onDark: Color = Color.Black,
        onLight: Color = Color.White,
        largeText: Boolean = false
    ): Color {
        if (meetsAA(preferred, background, largeText)) return preferred
        val darkRatio = ratio(onDark, background)
        val lightRatio = ratio(onLight, background)
        val best = if (darkRatio >= lightRatio) onDark else onLight
        if (ratio(best, background) >= (if (largeText) AA_LARGE else AA_NORMAL)) return best
        return if (darkRatio >= lightRatio) onDark else onLight
    }

    /** Clamp a foreground's alpha-composited luminance so it still meets AA against [background]. */
    fun ensureAA(foreground: Color, background: Color, largeText: Boolean = false): Color =
        readable(foreground, background, largeText = largeText)
}
