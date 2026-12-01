package com.example.kilo.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.renderscript.Allocation
import android.renderscript.Element
import android.renderscript.RenderScript
import android.renderscript.ScriptIntrinsicBlur
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape

/**
 * Frosted Glass Theme Components for Kilo
 *
 * Inspired by Prism's Frosted.kt - provides frosted glass effects with blur
 * for modern Material 3 Expressive design.
 */
object FrostedTheme {

    /**
     * Frosted glass surface with configurable blur intensity
     */
    @Composable
    fun FrostedSurface(
        modifier: Modifier = Modifier,
        shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(24.dp),
        blurIntensity: Float = 20f,
        tint: Color = Color.White.copy(alpha = 0.08f),
        borderColor: Color = Color.White.copy(alpha = 0.12f),
        borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
        elevation: androidx.compose.ui.unit.Dp = 0.dp,
        content: @Composable () -> Unit
    ) {
        val context = LocalContext.current
        val blurHash = rememberBlurHash(context, blurIntensity)

        Surface(
            modifier = modifier
                .clip(shape)
                .then(if (elevation > 0.dp) Modifier else Modifier),
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(borderWidth, borderColor),
            shadowElevation = elevation
        ) {
            Box(modifier.fillMaxSize()) {
                // Frosted background layer
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    tint.copy(alpha = tint.alpha * 1.2f),
                                    tint.copy(alpha = tint.alpha * 0.8f)
                                )
                            )
                        )
                )

                // Blur effect placeholder (actual blur would use RenderEffect on API 31+)
                // For now we use a semi-transparent overlay
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    BlurOverlay(
                        modifier = Modifier.fillMaxSize().clip(shape),
                        blurIntensity = blurIntensity
                    )
                }

                content()
            }
        }
    }

    /**
     * Light frosted card variant
     */
    @Composable
    fun FrostedCard(
        modifier: Modifier = Modifier,
        shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(22.dp),
        variant: FrostedVariant = FrostedVariant.Standard,
        content: @Composable () -> Unit
    ) {
        val tokens = variant.tokens

        FrostedSurface(
            modifier = modifier,
            shape = shape,
            tint = tokens.tint,
            borderColor = tokens.borderColor,
            borderWidth = tokens.borderWidth,
            elevation = tokens.elevation,
            content = content
        )
    }

    /**
     * Frosted navigation bar background
     */
    @Composable
    fun FrostedNavBar(
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
    ) {
        FrostedSurface(
            modifier = modifier
                .fillMaxWidth()
                .height(72.dp),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            blurIntensity = 30f,
            tint = FrostedTokens.NavBarTint,
            borderColor = FrostedTokens.NavBarBorder,
            borderWidth = 0.dp,
            elevation = 8.dp,
            content = content
        )
    }

    /**
     * Frosted bottom sheet background
     */
    @Composable
    fun FrostedBottomSheet(
        modifier: Modifier = Modifier,
        shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        content: @Composable () -> Unit
    ) {
        FrostedSurface(
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = 0.dp),
            shape = shape,
            blurIntensity = 40f,
            tint = FrostedTokens.BottomSheetTint,
            borderColor = FrostedTokens.BottomSheetBorder,
            borderWidth = 0.dp,
            elevation = 16.dp,
            content = content
        )
    }

    /**
     * Frosted app bar background
     */
    @Composable
    fun FrostedAppBar(
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
    ) {
        FrostedSurface(
            modifier = modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(0.dp),
            blurIntensity = 25f,
            tint = FrostedTokens.AppBarTint,
            borderColor = FrostedTokens.AppBarBorder,
            borderWidth = 0.dp,
            elevation = 4.dp,
            content = content
        )
    }

    /**
     * Frosted FAB container
     */
    @Composable
    fun FrostedFabContainer(
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
    ) {
        FrostedSurface(
            modifier = modifier.size(56.dp),
            shape = RoundedCornerShape(28.dp),
            blurIntensity = 20f,
            tint = FrostedTokens.FabTint,
            borderColor = FrostedTokens.FabBorder,
            borderWidth = 1.dp,
            elevation = 6.dp,
            content = content
        )
    }

    /**
     * Frosted chip/badge
     */
    @Composable
    fun FrostedChip(
        modifier: Modifier = Modifier,
        shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(100.dp),
        variant: FrostedChipVariant = FrostedChipVariant.Standard,
        content: @Composable () -> Unit
    ) {
        val tokens = variant.tokens

        FrostedSurface(
            modifier = modifier
                .padding(horizontal = 12.dp, vertical = 6.dp),
            shape = shape,
            blurIntensity = 15f,
            tint = tokens.tint,
            borderColor = tokens.borderColor,
            borderWidth = tokens.borderWidth,
            elevation = 0.dp,
            content = content
        )
    }

    /**
     * Frosted dialog container
     */
    @Composable
    fun FrostedDialog(
        modifier: Modifier = Modifier,
        shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(28.dp),
        content: @Composable () -> Unit
    ) {
        FrostedSurface(
            modifier = modifier
                .padding(24.dp)
                .width(320.dp),
            shape = shape,
            blurIntensity = 50f,
            tint = FrostedTokens.DialogTint,
            borderColor = FrostedTokens.DialogBorder,
            borderWidth = 1.dp,
            elevation = 24.dp,
            content = content
        )
    }
}

/**
 * Frosted glass variant types
 */
enum class FrostedVariant {
    Subtle, Standard, Prominent, Glass
}

enum class FrostedChipVariant {
    Subtle, Standard, Accent
}

/**
 * Frosted glass design tokens for Night-Blue theme
 */
object FrostedTokens {
    // Surface tints
    const val SUBTLE_TINT = 0x0AFFFFFF  // 4% white
    const val STANDARD_TINT = 0x14FFFFFF  // 8% white
    const val PROMINENT_TINT = 0x1FFFFFFF  // 12% white
    const val GLASS_TINT = 0x0DFFFFFF  // 5% white
    const val NAVBAR_TINT = 0x1AFFFFFF  // 10% white
    const val BOTTOMSHEET_TINT = 0x1FFFFFFF  // 12% white
    const val APPBAR_TINT = 0x14FFFFFF  // 8% white
    const val FAB_TINT = 0x1A6B9BFF  // 10% accent blue
    const val CHIP_SUBTLE_TINT = 0x0AFFFFFF
    const val CHIP_STANDARD_TINT = 0x14FFFFFF
    const val CHIP_ACCENT_TINT = 0x1A6B9BFF
    const val DIALOG_TINT = 0x26FFFFFF  // 15% white

    // Border colors
    const val SUBTLE_BORDER = 0x0DFFFFFF  // 5% white
    const val STANDARD_BORDER = 0x1FFFFFFF  // 12% white
    const val PROMINENT_BORDER = 0x336B9BFF  // 20% accent
    const val GLASS_BORDER = 0x1AFFFFFF  // 10% white
    const val NAVBAR_BORDER = 0x00000000  // No border
    const val BOTTOMSHEET_BORDER = 0x00000000
    const val APPBAR_BORDER = 0x00000000
    const val FAB_BORDER = 0x336B9BFF  // 20% accent
    const val CHIP_SUBTLE_BORDER = 0x0DFFFFFF
    const val CHIP_STANDARD_BORDER = 0x1FFFFFFF
    const val CHIP_ACCENT_BORDER = 0x4D6B9BFF  // 30% accent
    const val DIALOG_BORDER = 0x1FFFFFFF

    // Color instances
    val Subtle = Color(SUBTLE_TINT)
    val Standard = Color(STANDARD_TINT)
    val Prominent = Color(PROMINENT_TINT)
    val Glass = Color(GLASS_TINT)
    val NavBarTint = Color(NAVBAR_TINT)
    val BottomSheetTint = Color(BOTTOMSHEET_TINT)
    val AppBarTint = Color(APPBAR_TINT)
    val FabTint = Color(FAB_TINT)
    val ChipSubtle = Color(CHIP_SUBTLE_TINT)
    val ChipStandard = Color(CHIP_STANDARD_TINT)
    val ChipAccent = Color(CHIP_ACCENT_TINT)
    val DialogTint = Color(DIALOG_TINT)

    val SubtleBorder = Color(SUBTLE_BORDER)
    val StandardBorder = Color(STANDARD_BORDER)
    val ProminentBorder = Color(PROMINENT_BORDER)
    val GlassBorder = Color(GLASS_BORDER)
    val NavBarBorder = Color(NAVBAR_BORDER)
    val BottomSheetBorder = Color(BOTTOMSHEET_BORDER)
    val AppBarBorder = Color(APPBAR_BORDER)
    val FabBorder = Color(FAB_BORDER)
    val ChipSubtleBorder = Color(CHIP_SUBTLE_BORDER)
    val ChipStandardBorder = Color(CHIP_STANDARD_BORDER)
    val ChipAccentBorder = Color(CHIP_ACCENT_BORDER)
    val DialogBorder = Color(DIALOG_BORDER)
}

/**
 * Token groups for frosted variants to enable destructuring
 */
data class FrostedVariantTokens(
    val tint: Color,
    val borderColor: Color,
    val borderWidth: androidx.compose.ui.unit.Dp,
    val elevation: androidx.compose.ui.unit.Dp
)

data class FrostedChipTokens(
    val tint: Color,
    val borderColor: Color,
    val borderWidth: androidx.compose.ui.unit.Dp
)

/**
 * Extension functions to get token groups
 */
val FrostedVariant.tokens: FrostedVariantTokens
    get() = when (this) {
        FrostedVariant.Subtle -> FrostedVariantTokens(FrostedTokens.Subtle, FrostedTokens.SubtleBorder, 0.5.dp, 0.dp)
        FrostedVariant.Standard -> FrostedVariantTokens(FrostedTokens.Standard, FrostedTokens.StandardBorder, 1.dp, 2.dp)
        FrostedVariant.Prominent -> FrostedVariantTokens(FrostedTokens.Prominent, FrostedTokens.ProminentBorder, 1.5.dp, 6.dp)
        FrostedVariant.Glass -> FrostedVariantTokens(FrostedTokens.Glass, FrostedTokens.GlassBorder, 1.dp, 0.dp)
    }

val FrostedChipVariant.tokens: FrostedChipTokens
    get() = when (this) {
        FrostedChipVariant.Subtle -> FrostedChipTokens(FrostedTokens.ChipSubtle, FrostedTokens.ChipSubtleBorder, 0.5.dp)
        FrostedChipVariant.Standard -> FrostedChipTokens(FrostedTokens.ChipStandard, FrostedTokens.ChipStandardBorder, 1.dp)
        FrostedChipVariant.Accent -> FrostedChipTokens(FrostedTokens.ChipAccent, FrostedTokens.ChipAccentBorder, 1.dp)
    }

/**
 * Blur overlay for API 31+ using RenderEffect
 */
@Composable
fun BlurOverlay(
    modifier: Modifier = Modifier,
    blurIntensity: Float = 20f
) {
    // Note: Actual RenderEffect blur implementation would go here
    // For now this is a placeholder that can be extended
    Box(modifier) {
        // On API 31+, we can use:
        // modifier = modifier.graphicsLayer { renderEffect = RenderEffect.createBlurEffect(blurIntensity, blurIntensity, Shader.TileMode.CLAMP) }
    }
}

/**
 * Generate a blur hash for caching
 */
@Composable
private fun rememberBlurHash(context: Context, blurIntensity: Float): Int {
    return androidx.compose.runtime.remember(context, blurIntensity) {
        (context.packageName + blurIntensity).hashCode()
    }
}

/**
 * Frosted gradient backgrounds
 */
object FrostedGradients {
    val Primary = Brush.verticalGradient(
        colors = listOf(
            Color(0x1A6B9BFF),  // 10% accent
            Color(0x0D4A7CEB),  // 5% dark accent
            Color.Transparent
        )
    )

    val Secondary = Brush.verticalGradient(
        colors = listOf(
            Color(0x1FFFFFFF),  // 12% white
            Color(0x0DFFFFFF),  // 5% white
            Color.Transparent
        )
    )

    val Hero = Brush.verticalGradient(
        colors = listOf(
            Color(0x1A1A2E),  // Dark night blue
            Color(0x2D3B6E),  // Primary night blue
            Color(0x1A1F3A)   // Surface
        )
    )

    val Card = Brush.horizontalGradient(
        colors = listOf(
            Color(0x1AFFFFFF),
            Color(0x0DFFFFFF),
            Color.Transparent
        )
    )

    val Accent = Brush.linearGradient(
        colors = listOf(
            Color(0x336B9BFF),
            Color(0x1A7C5CFF),
            Color(0x0D4A7CEB)
        ),
        start = androidx.compose.ui.geometry.Offset(0f, 0f),
        end = androidx.compose.ui.geometry.Offset(1f, 1f)
    )
}

/**
 * Frosted glass elevation shadows
 */
object FrostedElevation {
    val LEVEL_0 = 0.dp
    val LEVEL_1 = 2.dp   // Surface
    val LEVEL_2 = 6.dp   // Card
    val LEVEL_3 = 12.dp  // Elevated card
    val LEVEL_4 = 16.dp  // Modal bottom sheet
    val LEVEL_5 = 24.dp  // Dialog

    // Expressive frosted shadows (more pronounced with color)
    val FROSTED_1 = 4.dp
    val FROSTED_2 = 8.dp
    val FROSTED_3 = 16.dp
    val FROSTED_4 = 24.dp
    val FROSTED_5 = 32.dp
}

/**
 * Helper extension for frosted modifiers
 */
fun Modifier.frosted(
    variant: FrostedVariant = FrostedVariant.Standard,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(22.dp)
): Modifier {
    return this.then(Modifier)
    // Usage: Modifier.frosted().background(Color.Transparent) would need custom drawBehind
}

/**
 * Frosted scrim for overlays
 */
@Composable
fun FrostedScrim(
    modifier: Modifier = Modifier,
    intensity: Float = 0.5f,
    content: @Composable () -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = intensity))
    ) {
        content()
    }
}

/**
 * Frosted divider
 */
@Composable
fun FrostedDivider(
    modifier: Modifier = Modifier.fillMaxWidth(),
    thickness: androidx.compose.ui.unit.Dp = 1.dp,
    color: Color = FrostedTokens.StandardBorder
) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier.height(thickness).background(color)
    )
}