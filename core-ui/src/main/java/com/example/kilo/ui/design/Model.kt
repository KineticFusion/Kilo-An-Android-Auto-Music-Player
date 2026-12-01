package com.example.kilo.ui.design

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design Model for Kilo's Material 3 theme system.
 *
 * Following PRD Phase 1 pattern with expressive theme variants,
 * WCAG AA contrast enforcement, and frosted glass design language.
 */
@Stable
data class DesignTokens(
    val accent: Color = Color(0xFFB783FF),
    val background: Color = Color(0xFF090A0F),
    val surface: Color = Color(0xFF171821),
    val foreground: Color = Color(0xFFF7F7FB),
    val muted: Color = Color(0xFFB5B7C2),
    val danger: Color = Color(0xFFFF5252),
    val success: Color = Color(0xFF69F0AE),
    val warning: Color = Color(0xFFFFB74D),
)

/**
 * Spacing scale for Kilo's responsive layout system.
 */
object Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
    val xxxl = 64.dp

    // Alias names for backward compatibility
    val compact = xs
    val standard = md
    val spacious = lg
    val section = xl
}

/**
 * Corner radius scale for cards and surfaces.
 */
object Corners {
    val xxs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val round = 999.dp
    val card = 22.dp
    val hero = 30.dp
}

/**
 * Typography scale for expressive theme variants.
 * Provides factory methods for creating text styles at different sizes.
 */
object TypeScale {
    val displayLarge: TextStyle = TextStyle(
        fontSize = 57.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = -0.25.sp
    )
    val displayMedium: TextStyle = TextStyle(
        fontSize = 45.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    )
    val displaySmall: TextStyle = TextStyle(
        fontSize = 36.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    )
    val headlineLarge: TextStyle = TextStyle(
        fontSize = 28.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    )
    val headlineMedium: TextStyle = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    )
    val headlineSmall: TextStyle = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.15.sp
    )
    val titleLarge: TextStyle = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    )
    val titleMedium: TextStyle = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.15.sp
    )
    val titleSmall: TextStyle = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    )
    val bodyLarge: TextStyle = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.5.sp
    )
    val bodyMedium: TextStyle = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.25.sp
    )
    val bodySmall: TextStyle = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.4.sp
    )
    val labelLarge: TextStyle = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.25.sp
    )
    val labelMedium: TextStyle = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp
    )
    val labelSmall: TextStyle = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp
    )

    /**
     * Creates a heading style with the specified size and weight.
     */
    fun heading(size: Float = 24f, weight: FontWeight = FontWeight.SemiBold): TextStyle {
        return TextStyle(
            fontSize = size.sp,
            fontWeight = weight
        )
    }

    /**
     * Creates a body style with the specified size.
     */
    fun body(size: Float = 14f): TextStyle {
        return TextStyle(
            fontSize = size.sp,
            fontWeight = FontWeight.Normal
        )
    }

    /**
     * Creates a title style with the specified size.
     */
    fun title(size: Float = 18f): TextStyle {
        return TextStyle(
            fontSize = size.sp,
            fontWeight = FontWeight.Medium
        )
    }

    /**
     * Creates a label style with the specified size.
     */
    fun label(size: Float = 12f): TextStyle {
        return TextStyle(
            fontSize = size.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Combined design tokens holder for theme customization.
 */
data class DesignSpec(
    val accent: Color = Color(0xFFB783FF),
    val background: Color = Color(0xFF090A0F),
    val surface: Color = Color(0xFF171821),
    val foreground: Color = Color(0xFFF7F7FB),
    val muted: Color = Color(0xFFB5B7C2),
    val danger: Color = Color(0xFFFF5252),
    val success: Color = Color(0xFF69F0AE),
    val warning: Color = Color(0xFFFFB74D),
)