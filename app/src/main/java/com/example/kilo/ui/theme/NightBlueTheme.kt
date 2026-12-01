package com.example.kilo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.example.kilo.ui.theme.Typography

/**
 * Night-Blue Color Tokens for Material 3 ColorScheme
 */
object NightBlueTokens {
    // ===== DARK THEME TOKENS =====

    // Primary - Night Blue
    const val Primary = 0xFF4A6FA5
    const val OnPrimary = 0xFFFFFFFF
    const val PrimaryContainer = 0xFF2D3B6E
    const val OnPrimaryContainer = 0xFFE8EBF3

    // Secondary - Muted Blue
    const val Secondary = 0xFF7A95C5
    const val OnSecondary = 0xFF1A1F3A
    const val SecondaryContainer = 0xFF1E2A4A
    const val OnSecondaryContainer = 0xFFE8EBF3

    // Tertiary - Purple Accent
    const val Tertiary = 0xFFA892FF
    const val OnTertiary = 0xFF1A1F3A
    const val TertiaryContainer = 0xFF5E3ADE
    const val OnTertiaryContainer = 0xFFE8EBF3

    // Error
    const val Error = 0xFFFF6B6B
    const val OnError = 0xFFFFFFFF
    const val ErrorContainer = 0xFF3A1A1A
    const val OnErrorContainer = 0xFFFFDADA

    // Background & Surface
    const val Background = 0xFF0D1122
    const val OnBackground = 0xFFE8EBF3
    const val Surface = 0xFF1A1F3A
    const val OnSurface = 0xFFE8EBF3
    const val SurfaceVariant = 0xFF1E2A4A
    const val OnSurfaceVariant = 0xFFB8BDD0

    // Outline
    const val Outline = 0xFF6E7C9E
    const val OutlineVariant = 0xFF4A5878

    // Surface Containers (elevation)
    const val SurfaceContainerLowest = 0xFF0D1122
    const val SurfaceContainerLow = 0xFF1A1F3A
    const val SurfaceContainer = 0xFF253058
    const val SurfaceContainerHigh = 0xFF2E3C6B
    const val SurfaceContainerHighest = 0xFF3A4B7E

    // ===== LIGHT THEME TOKENS =====

    const val LightPrimary = 0xFF3A5A8A
    const val LightOnPrimary = 0xFFFFFFFF
    const val LightPrimaryContainer = 0xFFD0DAF5
    const val LightOnPrimaryContainer = 0xFF1A1F3A

    const val LightSecondary = 0xFF5A7AB5
    const val LightOnSecondary = 0xFFFFFFFF
    const val LightSecondaryContainer = 0xFFD0DAF5
    const val LightOnSecondaryContainer = 0xFF1A1F3A

    const val LightTertiary = 0xFF8A6EFF
    const val LightOnTertiary = 0xFFFFFFFF
    const val LightTertiaryContainer = 0xFFE8E0FF
    const val LightOnTertiaryContainer = 0xFF1A1F3A

    const val LightError = 0xFFB3261E
    const val LightOnError = 0xFFFFFFFF
    const val LightErrorContainer = 0xFFF9DEDC
    const val LightOnErrorContainer = 0xFF410E0B

    const val LightBackground = 0xFFF7F7FB
    const val LightOnBackground = 0xFF0D1122
    const val LightSurface = 0xFFF7F7FB
    const val LightOnSurface = 0xFF0D1122
    const val LightSurfaceVariant = 0xFFD8DAE8
    const val LightOnSurfaceVariant = 0xFF4A5878

    const val LightOutline = 0xFF8E9CB8
    const val LightOutlineVariant = 0xFFD0DAF5

    const val LightSurfaceContainerLowest = 0xFFFFFFFF
    const val LightSurfaceContainerLow = 0xFFF7F7FB
    const val LightSurfaceContainer = 0xFFE8EAF5
    const val LightSurfaceContainerHigh = 0xFFD8DAE8
    const val LightSurfaceContainerHighest = 0xFFC8CCDC

    const val LightInverseSurface = 0xFF2E3C6B
    const val LightInverseOnSurface = 0xFFF7F7FB
    const val LightInversePrimary = 0xFFA892FF
    const val LightScrim = 0xFF000000
}

/**
 * Unified Night-Blue Theme Entry Point for Kilo v3.6.0
 *
 * This is the main theme composable that applications should use.
 * It combines:
 * - Night-Blue Material3 ColorScheme
 * - Frosted glass components
 * - Dynamic theme extraction from artwork
 * - Expressive typography and shapes
 *
 * Usage:
 * ```kotlin
 * NightBlueTheme {
 *     // Your app content
 * }
 * ```
 */
@Composable
fun NightBlueTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> NightBlueColorScheme.dark()
        else -> NightBlueColorScheme.light()
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = NightBlueShapes,
        content = content
    )
}

/**
 * Night-Blue Color Scheme Factory
 */
object NightBlueColorScheme {
    fun dark() = darkColorScheme(
        // Primary - Night Blue
        primary = Color(NightBlueTokens.Primary),
        onPrimary = Color(NightBlueTokens.OnPrimary),
        primaryContainer = Color(NightBlueTokens.PrimaryContainer),
        onPrimaryContainer = Color(NightBlueTokens.OnPrimaryContainer),

        // Secondary - Muted Blue
        secondary = Color(NightBlueTokens.Secondary),
        onSecondary = Color(NightBlueTokens.OnSecondary),
        secondaryContainer = Color(NightBlueTokens.SecondaryContainer),
        onSecondaryContainer = Color(NightBlueTokens.OnSecondaryContainer),

        // Tertiary - Purple Accent
        tertiary = Color(NightBlueTokens.Tertiary),
        onTertiary = Color(NightBlueTokens.OnTertiary),
        tertiaryContainer = Color(NightBlueTokens.TertiaryContainer),
        onTertiaryContainer = Color(NightBlueTokens.OnTertiaryContainer),

        // Error
        error = Color(NightBlueTokens.Error),
        onError = Color(NightBlueTokens.OnError),
        errorContainer = Color(NightBlueTokens.ErrorContainer),
        onErrorContainer = Color(NightBlueTokens.OnErrorContainer),

        // Background & Surface
        background = Color(NightBlueTokens.Background),
        onBackground = Color(NightBlueTokens.OnBackground),
        surface = Color(NightBlueTokens.Surface),
        onSurface = Color(NightBlueTokens.OnSurface),
        surfaceVariant = Color(NightBlueTokens.SurfaceVariant),
        onSurfaceVariant = Color(NightBlueTokens.OnSurfaceVariant),

        // Outline
        outline = Color(NightBlueTokens.Outline),
        outlineVariant = Color(NightBlueTokens.OutlineVariant),

        // Surface Containers (elevation)
        surfaceContainerLowest = Color(NightBlueTokens.SurfaceContainerLowest),
        surfaceContainerLow = Color(NightBlueTokens.SurfaceContainerLow),
        surfaceContainer = Color(NightBlueTokens.SurfaceContainer),
        surfaceContainerHigh = Color(NightBlueTokens.SurfaceContainerHigh),
        surfaceContainerHighest = Color(NightBlueTokens.SurfaceContainerHighest)
    )

    fun light() = lightColorScheme(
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
}

/**
 * Night-Blue Shapes (Expressive shape system)
 */
val NightBlueShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
)

/**
 * Quick access to Night-Blue theme components
 */
object NightBlue {
    // Color scheme access
    @Composable
    fun colorScheme() = MaterialTheme.colorScheme

    @Composable
    fun typography() = MaterialTheme.typography

    @Composable
    fun shapes() = MaterialTheme.shapes

    // Frosted glass components
    @Composable
    fun frostedCard(
        modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
        variant: com.example.kilo.ui.theme.FrostedVariant = com.example.kilo.ui.theme.FrostedVariant.Standard,
        content: @Composable () -> Unit
    ) {
        com.example.kilo.ui.theme.FrostedTheme.FrostedCard(modifier = modifier, variant = variant, content = content)
    }

    @Composable
    fun frostedSurface(
        modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
        shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        tint: androidx.compose.ui.graphics.Color = com.example.kilo.ui.theme.FrostedTokens.Standard,
        borderColor: androidx.compose.ui.graphics.Color = com.example.kilo.ui.theme.FrostedTokens.StandardBorder,
        borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
        elevation: androidx.compose.ui.unit.Dp = 0.dp,
        content: @Composable () -> Unit
    ) {
        com.example.kilo.ui.theme.FrostedTheme.FrostedSurface(
            modifier = modifier,
            shape = shape,
            tint = tint,
            borderColor = borderColor,
            borderWidth = borderWidth,
            elevation = elevation,
            content = content
        )
    }

    @Composable
    fun frostedNavBar(
        modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
        content: @Composable () -> Unit
    ) {
        com.example.kilo.ui.theme.FrostedTheme.FrostedNavBar(modifier = modifier, content = content)
    }

    @Composable
    fun frostedBottomSheet(
        modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
        content: @Composable () -> Unit
    ) {
        com.example.kilo.ui.theme.FrostedTheme.FrostedBottomSheet(modifier = modifier, content = content)
    }

    @Composable
    fun frostedAppBar(
        modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
        content: @Composable () -> Unit
    ) {
        com.example.kilo.ui.theme.FrostedTheme.FrostedAppBar(modifier = modifier, content = content)
    }

    @Composable
    fun frostedChip(
        modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
        variant: com.example.kilo.ui.theme.FrostedChipVariant = com.example.kilo.ui.theme.FrostedChipVariant.Standard,
        content: @Composable () -> Unit
    ) {
        com.example.kilo.ui.theme.FrostedTheme.FrostedChip(modifier = modifier, variant = variant, content = content)
    }

    @Composable
    fun frostedDialog(
        modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
        content: @Composable () -> Unit
    ) {
        com.example.kilo.ui.theme.FrostedTheme.FrostedDialog(modifier = modifier, content = content)
    }

    // Gradients
    val primaryGradient = com.example.kilo.ui.theme.FrostedGradients.Primary
    val secondaryGradient = com.example.kilo.ui.theme.FrostedGradients.Secondary
    val heroGradient = com.example.kilo.ui.theme.FrostedGradients.Hero
    val cardGradient = com.example.kilo.ui.theme.FrostedGradients.Card
    val accentGradient = com.example.kilo.ui.theme.FrostedGradients.Accent

    // Elevation
    val elevation = com.example.kilo.ui.theme.FrostedElevation
}

/**
 * Theme variant enumeration for easy switching
 */
enum class NightBlueVariant {
    DARK,
    LIGHT,
    DYNAMIC,
    EXPRESSIVE_SPOTLIGHT,
    EXPRESSIVE_BOLD,
    EXPRESSIVE_CALM,
    EXPRESSIVE_VIBRANT
}

/**
 * Composable for dynamic theme from artwork with Night-Blue fallback
 */
@Composable
fun NightBlueDynamicTheme(
    artworkUri: String?,
    fallbackVariant: NightBlueVariant = NightBlueVariant.DARK,
    content: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var dynamicVariant by remember { mutableStateOf<com.example.kilo.ui.design.ExpressiveThemeVariant?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(artworkUri) {
        if (artworkUri == null || artworkUri.isBlank()) {
            dynamicVariant = null
            return@LaunchedEffect
        }

        isLoading = true
        launch(Dispatchers.IO) {
            try {
                val uri = android.net.Uri.parse(artworkUri)
                val palette = DynamicThemeColor.fromUri(context, uri)
                dynamicVariant = palette.expressiveVariant
            } catch (e: Exception) {
                dynamicVariant = null
            } finally {
                isLoading = false
            }
        }
    }

    // Determine which theme to use
    val dynamicVariantValue = dynamicVariant
    val themeVariant = when {
        dynamicVariantValue != null -> dynamicVariantValue
        fallbackVariant == NightBlueVariant.EXPRESSIVE_SPOTLIGHT -> com.example.kilo.ui.design.ExpressiveThemePresets.INDIGO_EXPRESSIVE
        fallbackVariant == NightBlueVariant.EXPRESSIVE_BOLD -> com.example.kilo.ui.design.ExpressiveThemePresets.SPOTIFY_EXPRESSIVE
        fallbackVariant == NightBlueVariant.EXPRESSIVE_CALM -> com.example.kilo.ui.design.ExpressiveThemePresets.OCEAN_EXPRESSIVE
        fallbackVariant == NightBlueVariant.EXPRESSIVE_VIBRANT -> com.example.kilo.ui.design.ExpressiveThemePresets.SUNSET_GLASS_EXPRESSIVE
        else -> com.example.kilo.ui.design.ExpressiveThemePresets.INDIGO_EXPRESSIVE
    } as com.example.kilo.ui.design.ExpressiveThemeVariant

    if (dynamicVariantValue != null || fallbackVariant != NightBlueVariant.DARK && fallbackVariant != NightBlueVariant.LIGHT) {
        com.example.kilo.ui.design.ExpressiveTheme(
            variant = themeVariant,
            isDark = true,
            content = content
        )
    } else {
        NightBlueTheme(
            darkTheme = fallbackVariant != NightBlueVariant.LIGHT,
            dynamicColor = fallbackVariant == NightBlueVariant.DYNAMIC,
            content = content
        )
    }
}