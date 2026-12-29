package com.example.kilo.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.ui.design.LocalKiloDesign
import com.example.kilo.ui.sunpop.LocalSunpopPalette

/**
 * Reusable Sunpop Acrylic Glass Card — adapts automatically to all 6 Stylized Themes.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    tintColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val p = LocalSunpopPalette.current
    val resolvedTint = if (tintColor == Color.Unspecified) p.glassFill else tintColor
    val resolvedBorder = if (borderColor == Color.Unspecified) p.rimBottom else borderColor
    val shape = RoundedCornerShape(cornerRadius)
    val cardModifier = modifier
        .shadow(
            elevation = if (p.isDark) 4.dp else 6.dp,
            shape = shape,
            ambientColor = p.floorShadow,
            spotColor = p.floorShadow
        )
        .clip(shape)
        .background(resolvedTint)
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(if (borderColor == Color.Unspecified) p.rimTop else resolvedBorder, resolvedBorder)),
            shape = shape
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Box(
        modifier = cardModifier,
        content = content
    )
}

/**
 * Capsule Filter Chip (Sunpop styling for Library, Browse, Search).
 */
@Composable
fun FrostedChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.Unspecified
) {
    val p = LocalSunpopPalette.current
    val resolvedActive = if (activeColor == Color.Unspecified) p.ctaFill else activeColor
    val animatedBg by animateColorAsState(
        targetValue = if (isSelected) resolvedActive else p.glassFill,
        animationSpec = tween(200, easing = LinearEasing),
        label = "chip_bg"
    )
    val selectedInk = if (resolvedActive.luminance() > 0.55f) Color(0xFF151826) else Color.White
    val animatedTextColor by animateColorAsState(
        targetValue = if (isSelected) selectedInk else p.ink,
        animationSpec = tween(200, easing = LinearEasing),
        label = "chip_text"
    )

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(animatedBg)
            .border(
                1.dp,
                if (isSelected) resolvedActive.copy(alpha = 0.65f) else p.rimBottom,
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = animatedTextColor,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/**
 * Ambient Halo Backdrop (Prism & Yuma styling).
 * Soft, low-opacity radial/vertical gradient halo sampling dominant album art / accent color.
 */
@Composable
fun AmbientHaloBackdrop(
    accentColor: Color,
    modifier: Modifier = Modifier,
    alpha: Float = 0.22f
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = alpha),
                        accentColor.copy(alpha = alpha * 0.4f),
                        Color.Transparent
                    )
                )
            )
    )
}
