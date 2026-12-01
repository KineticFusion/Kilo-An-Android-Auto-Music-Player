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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.ui.design.LocalKiloDesign

/**
 * Reusable Frosted Glass Card (Meld & Prism styling).
 * Translucent surface with hairline border (1.dp Color.White.copy(alpha = 0.09f)).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    tintColor: Color = Color.White.copy(alpha = 0.06f),
    borderColor: Color = Color.White.copy(alpha = 0.09f),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val cardModifier = modifier
        .clip(shape)
        .background(tintColor)
        .border(1.dp, borderColor, shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Box(
        modifier = cardModifier,
        content = content
    )
}

/**
 * Capsule Filter Chip (Prism styling for Library, Browse, Search).
 */
@Composable
fun FrostedChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFFB783FF)
) {
    val design = LocalKiloDesign.current
    val animatedBg by animateColorAsState(
        targetValue = if (isSelected) activeColor else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(200, easing = LinearEasing),
        label = "chip_bg"
    )
    val animatedTextColor by animateColorAsState(
        targetValue = if (isSelected) Color.Black else design.foreground,
        animationSpec = tween(200, easing = LinearEasing),
        label = "chip_text"
    )

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(animatedBg)
            .border(1.dp, if (isSelected) activeColor.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.09f), CircleShape)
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
