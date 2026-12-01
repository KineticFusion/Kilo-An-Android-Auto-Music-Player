package com.example.kilo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import com.example.kilo.ui.design.LocalKiloDesign
import com.example.kilo.ui.design.KiloDesignTokens

/**
 * Main Theme Entry Point for Kilo v3.6+
 *
 * Combines:
 * - Night-Blue Material3 ColorScheme
 * - Frosted glass components
 * - Dynamic theme extraction from artwork
 * - Expressive typography and shapes
 * - WCAG AA contrast enforcement
 *
 * Usage:
 * ```kotlin
 * KiloTheme {
 *     // Your app content
 * }
 * ```
 */
@Composable
fun KiloTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current

    // Use dynamic color on Android 12+ when available
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> createNightBlueDarkColorScheme()
        else -> createNightBlueLightColorScheme()
    }

    val tokens = remember { KiloDesignTokens() }

    CompositionLocalProvider(LocalKiloDesign provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = NightBlueShapes,
            content = content
        )
    }
}

/**
 * Creates a dark color scheme from Night-Blue tokens.
 */
private fun createNightBlueDarkColorScheme() = darkColorScheme(
    primary = Color(NightBlueTokens.Primary),
    onPrimary = Color(NightBlueTokens.OnPrimary),
    primaryContainer = Color(NightBlueTokens.PrimaryContainer),
    onPrimaryContainer = Color(NightBlueTokens.OnPrimaryContainer),

    secondary = Color(NightBlueTokens.Secondary),
    onSecondary = Color(NightBlueTokens.OnSecondary),
    secondaryContainer = Color(NightBlueTokens.SecondaryContainer),
    onSecondaryContainer = Color(NightBlueTokens.OnSecondaryContainer),

    tertiary = Color(NightBlueTokens.Tertiary),
    onTertiary = Color(NightBlueTokens.OnTertiary),
    tertiaryContainer = Color(NightBlueTokens.TertiaryContainer),
    onTertiaryContainer = Color(NightBlueTokens.OnTertiaryContainer),

    error = Color(NightBlueTokens.Error),
    onError = Color(NightBlueTokens.OnError),
    errorContainer = Color(NightBlueTokens.ErrorContainer),
    onErrorContainer = Color(NightBlueTokens.OnErrorContainer),

    background = Color(NightBlueTokens.Background),
    onBackground = Color(NightBlueTokens.OnBackground),
    surface = Color(NightBlueTokens.Surface),
    onSurface = Color(NightBlueTokens.OnSurface),
    surfaceVariant = Color(NightBlueTokens.SurfaceVariant),
    onSurfaceVariant = Color(NightBlueTokens.OnSurfaceVariant),

    outline = Color(NightBlueTokens.Outline),
    outlineVariant = Color(NightBlueTokens.OutlineVariant),

    surfaceContainerLowest = Color(NightBlueTokens.SurfaceContainerLowest),
    surfaceContainerLow = Color(NightBlueTokens.SurfaceContainerLow),
    surfaceContainer = Color(NightBlueTokens.SurfaceContainer),
    surfaceContainerHigh = Color(NightBlueTokens.SurfaceContainerHigh),
    surfaceContainerHighest = Color(NightBlueTokens.SurfaceContainerHighest)
)

/**
 * Creates a light color scheme from Night-Blue tokens.
 */
private fun createNightBlueLightColorScheme() = lightColorScheme(
    primary = Color(NightBlueTokens.LightPrimary),
    onPrimary = Color(NightBlueTokens.LightOnPrimary),
    primaryContainer = Color(NightBlueTokens.LightPrimaryContainer),
    onPrimaryContainer = Color(NightBlueTokens.LightOnPrimaryContainer),

    secondary = Color(NightBlueTokens.LightSecondary),
    onSecondary = Color(NightBlueTokens.LightOnSecondary),
    secondaryContainer = Color(NightBlueTokens.LightSecondaryContainer),
    onSecondaryContainer = Color(NightBlueTokens.LightOnSecondaryContainer),

    tertiary = Color(NightBlueTokens.LightTertiary),
    onTertiary = Color(NightBlueTokens.LightOnTertiary),
    tertiaryContainer = Color(NightBlueTokens.LightTertiaryContainer),
    onTertiaryContainer = Color(NightBlueTokens.LightOnTertiaryContainer),

    error = Color(NightBlueTokens.LightError),
    onError = Color(NightBlueTokens.LightOnError),
    errorContainer = Color(NightBlueTokens.LightErrorContainer),
    onErrorContainer = Color(NightBlueTokens.LightOnErrorContainer),

    background = Color(NightBlueTokens.LightBackground),
    onBackground = Color(NightBlueTokens.LightOnBackground),
    surface = Color(NightBlueTokens.LightSurface),
    onSurface = Color(NightBlueTokens.LightOnSurface),
    surfaceVariant = Color(NightBlueTokens.LightSurfaceVariant),
    onSurfaceVariant = Color(NightBlueTokens.LightOnSurfaceVariant),

    outline = Color(NightBlueTokens.LightOutline),
    outlineVariant = Color(NightBlueTokens.LightOutlineVariant),

    surfaceContainerLowest = Color(NightBlueTokens.LightSurfaceContainerLowest),
    surfaceContainerLow = Color(NightBlueTokens.LightSurfaceContainerLow),
    surfaceContainer = Color(NightBlueTokens.LightSurfaceContainer),
    surfaceContainerHigh = Color(NightBlueTokens.LightSurfaceContainerHigh),
    surfaceContainerHighest = Color(NightBlueTokens.LightSurfaceContainerHighest)
)

/**
 * Theme variant selector for Kilo's expressive variants.
 */
enum class ThemeVariant {
    /** Standard Night-Blue theme (default) */
    NIGHT_BLUE,

    /** Dynamic color from system/artwork */
    DYNAMIC,

    /** Spotify-inspired vibrant theme */
    SPOTIFY,

    /** YouTube Music style */
    YOUTUBE_MUSIC,

    /** Sunset Glass expressive theme */
    SUNSET_GLASS,

    /** Ocean/Teal theme */
    OCEAN,

    /** Calm, muted theme */
    CALM,

    /** Bold, high-contrast theme */
    BOLD
}

/**
 * Expressive theme selector based on user preference and artwork.
 */
@Composable
fun ApplyExpressiveTheme(
    variant: ThemeVariant = ThemeVariant.NIGHT_BLUE,
    artworkColor: Color? = null,
    content: @Composable () -> Unit
) {
    when (variant) {
        ThemeVariant.NIGHT_BLUE -> KiloTheme(content = content)
        ThemeVariant.DYNAMIC -> NightBlueTheme(dynamicColor = true, content = content)
        ThemeVariant.SPOTIFY -> com.example.kilo.ui.design.ExpressiveTheme(
            variant = com.example.kilo.ui.design.ExpressiveThemePresets.SPOTIFY_EXPRESSIVE,
            isDark = true,
            content = content
        )
        ThemeVariant.YOUTUBE_MUSIC -> com.example.kilo.ui.design.ExpressiveTheme(
            variant = com.example.kilo.ui.design.ExpressiveThemePresets.YT_MUSIC_EXPRESSIVE,
            isDark = true,
            content = content
        )
        ThemeVariant.SUNSET_GLASS -> com.example.kilo.ui.design.ExpressiveTheme(
            variant = com.example.kilo.ui.design.ExpressiveThemePresets.SUNSET_GLASS_EXPRESSIVE,
            isDark = true,
            content = content
        )
        ThemeVariant.OCEAN -> com.example.kilo.ui.design.ExpressiveTheme(
            variant = com.example.kilo.ui.design.ExpressiveThemePresets.OCEAN_EXPRESSIVE,
            isDark = true,
            content = content
        )
        ThemeVariant.CALM -> com.example.kilo.ui.design.ExpressiveTheme(
            variant = com.example.kilo.ui.design.ExpressiveThemePresets.INDIGO_EXPRESSIVE,
            isDark = true,
            content = content
        )
        ThemeVariant.BOLD -> com.example.kilo.ui.design.ExpressiveTheme(
            variant = com.example.kilo.ui.design.ExpressiveThemePresets.GOLD_EXPRESSIVE,
            isDark = true,
            content = content
        )
    }
}