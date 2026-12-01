package com.example.kilo.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.kilo.ui.design.KiloTheme
import com.example.kilo.ui.design.KiloThemeSpec

/**
 * Kilo Next-Gen UI theme (PRD Phase 3 / Pillar D, Prism × Meld × Yuma × BitChord).
 *
 * - **Frosted-glass**: [reduceDynamicBlur] switches glass for solid containers and
 *   skips backdrop recording (BitChord); [FrostedGlass]/`LocalReduceDynamicBlur`.
 * - **Artwork-reactive**: optional [artworkColor] (e.g. `DynamicThemeColor` palette
 *   extracted off-main from current artwork) blends into accent.
 * - **WCAG AA**: foreground enforced via [WcagContrast.readable].
 * - Wraps existing [KiloTheme]; **`MainViewModel` stays connected** (no re-bind).
 */
@Composable
fun KiloNextGenTheme(
    accent: Color,
    background: Color,
    surface: Color,
    foreground: Color = Color(0xFFF7F7FB),
    muted: Color = Color(0xFFB5B7C2),
    artworkColor: Color? = null,
    reduceDynamicBlur: Boolean = false,
    content: @Composable () -> Unit
) {
    val resolvedAccent = remember(accent, artworkColor) {
        artworkColor?.let { blendAccent(accent, it) } ?: accent
    }
    val resolvedForeground = remember(foreground, background) {
        WcagContrast.readable(foreground, background)
    }

    CompositionLocalProvider(LocalReduceDynamicBlur provides reduceDynamicBlur) {
        KiloTheme(
            spec = KiloThemeSpec(
                accent = resolvedAccent,
                background = background,
                surface = surface,
                foreground = resolvedForeground,
                muted = muted
            ),
            content = content
        )
    }
}

/** Lightly blend artwork-derived color into the brand accent for artwork-reactive theming. */
private fun blendAccent(brand: Color, artwork: Color): Color {
    val w = 0.5f
    return Color(
        red = brand.red * (1f - w) + artwork.red * w,
        green = brand.green * (1f - w) + artwork.green * w,
        blue = brand.blue * (1f - w) + artwork.blue * w,
        alpha = brand.alpha
    )
}
