package com.example.kilo.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens for Kilo's Material 3 theme system.
 *
 * Following PRD Phase 1 pattern with expressive theme variants,
 * WCAG AA contrast enforcement, and frosted glass design language.
 */
object Tokens {

    // ===== COLOR TOKENS =====
    object Colors {
        // Primary palette
        val Primary = Color(0xFF4A6FA5)
        val PrimaryContainer = Color(0xFF2D3B6E)
        val OnPrimary = Color(0xFFFFFFFF)
        val OnPrimaryContainer = Color(0xFFE8EBF3)

        // Secondary palette
        val Secondary = Color(0xFF7A95C5)
        val SecondaryContainer = Color(0xFF1E2A4A)
        val OnSecondary = Color(0xFFE8EBF3)
        val OnSecondaryContainer = Color(0xFF1A1F3A)

        // Tertiary palette
        val Tertiary = Color(0xFFA892FF)
        val TertiaryContainer = Color(0xFF5E3ADE)
        val OnTertiary = Color(0xFF1A1F3A)
        val OnTertiaryContainer = Color(0xFFE8EBF3)

        // Background & Surface
        val Background = Color(0xFF0D1122)
        val OnBackground = Color(0xFFE8EBF3)
        val Surface = Color(0xFF1A1F3A)
        val OnSurface = Color(0xFFE8EBF3)
        val SurfaceVariant = Color(0xFF1E2A4A)
        val OnSurfaceVariant = Color(0xFFB8BDD0)

        // Error
        val Error = Color(0xFFFF6B6B)
        val OnError = Color(0xFFFFFFFF)
        val ErrorContainer = Color(0xFF3A1A1A)
        val OnErrorContainer = Color(0xFFFFDADA)

        // Outline
        val Outline = Color(0xFF6E7C9E)
        val OutlineVariant = Color(0xFF4A5878)

        // Surface containers (elevation)
        val SurfaceContainerLowest = Background
        val SurfaceContainerLow = Color(0xFF1A1F3A)
        val SurfaceContainer = Color(0xFF253058)
        val SurfaceContainerHigh = Color(0xFF2E3C6B)
        val SurfaceContainerHighest = Color(0xFF3A4B7E)

        // Frosted glass tints
        val FrostedTint = Color(0x19FFFFFF) // 10% white
        val FrostedTintStrong = Color(0x33FFFFFF) // 20% white
        val FrostedBorder = Color(0x19FFFFFF) // 10% white
    }

    // ===== DIMENSIONS & SPACING =====
    object Dimensions {
        // Spacing scale
        val xxs = 4.dp
        val xs = 8.dp
        val sm = 12.dp
        val md = 16.dp
        val lg = 24.dp
        val xl = 32.dp
        val xxl = 48.dp
        val xxxl = 64.dp

        // Border radius scale
        val radiusXxs = 4.dp
        val radiusSm = 8.dp
        val radiusMd = 12.dp
        val radiusLg = 16.dp
        val radiusXl = 24.dp
        val radiusXxl = 32.dp
        val round = 999.dp // Fully round

        // Elevation
        val level0 = 0.dp
        val level1 = 1.dp
        val level2 = 2.dp
        val level3 = 4.dp
        val level4 = 8.dp
        val level6 = 16.dp

        // Insets
        val screenEdge = 4.dp
        val item = 8.dp
        val section = 16.dp
        val container = 24.dp

        // Frosted glass
        val frostedBlurRadius = 20.dp
        val frostedBorderWidth = 0.5.dp
        val frostedTintAlpha = 0.1f
    }

    // ===== TYPOGRAPHY SCALE =====
    object Typography {
        // Display styles
        val displayLarge = 57.sp  // headlineMedium
        val displayMedium = 45.sp
        val displaySmall = 36.sp

        // Headline styles
        val headlineLarge = 28.sp
        val headlineMedium = 24.sp
        val headlineSmall = 20.sp

        // Title styles
        val titleLarge = 22.sp
        val titleMedium = 18.sp
        val titleSmall = 16.sp

        // Label styles
        val labelLarge = 14.sp
        val labelMedium = 12.sp
        val labelSmall = 10.sp

        // Body styles
        val bodyLarge = 18.sp
        val bodyMedium = 14.sp
        val bodySmall = 12.sp

        // Font scales for expressive variants
        val condensedScale = 0.9f
        val expandedScale = 1.1f
    }

    // ===== ANIMATION DURATION =====
    object Animation {
        val durationShort = 100L
        val durationMedium = 300L
        val durationLong = 500L
        val durationExtraLong = 800L

        // Easing curves (Material 3 standards)
        val easingStandard = "CubicBezier(0.4, 0, 0.2, 1)"
        val easingDecelerate = "CubicBezier(0, 0, 0.2, 1)"
        val easingAccelerate = "CubicBezier(0.4, 0, 1, 1)"
    }

    // ===== TRANSITION TYPES =====
    object Transitions {
        val fade = "fade"
        val slideLeft = "slide_left"
        val slideRight = "slide_right"
        val scale = "scale"
        val fadeScale = "fade_scale"
    }

    // ===== ICON SIZES =====
    object IconSizes {
        val small = 16.dp
        val medium = 24.dp
        val large = 32.dp
        val xlarge = 48.dp
    }

    // ===== CARD SIZES =====
    object CardSizes {
        val min = 56.dp
        val compact = 88.dp
        val standard = 120.dp
        val expanded = 160.dp
        val hero = 240.dp
    }
}