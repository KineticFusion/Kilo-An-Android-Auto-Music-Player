package com.example.kilo.ui.sunpop

import android.os.PowerManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.zIndex
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.sin

/**
 * KILO v3.9.0 — Sunpop Signature UI Primitives.
 * Warm sunlit cream canvas, 3D press-down acrylic toy buttons, single-layer acrylic glass,
 * sticker-framed tilted covers with peeking cyan neon discs, wavy glossy seekbar, and Spark pill.
 */

@Composable
fun SunpopSunlightBackdrop(
    palette: SunpopPalette = LocalSunpopPalette.current,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val ctx = LocalContext.current
    val powerSave = remember(ctx) {
        (ctx.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    }
    val animateMotes = !powerSave && palette.config.motionPreset.allowBounce && palette.config.sunlightGlowIntensity > 0.1f

    val motesPhase = if (animateMotes) {
        val inf = rememberInfiniteTransition(label = "sunpopMotes")
        val p by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(14_000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "moteDrift"
        )
        p
    } else 0f

    Box(modifier = modifier.fillMaxSize()) {
        // Exact multi-stop Sunpop theme canvas gradient (3 or 4 stops from SunpopThemeCatalog)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stops = if (palette.canvasStops.size >= 2) palette.canvasStops else listOf(palette.canvas, palette.canvas)
            drawRect(
                brush = Brush.linearGradient(
                    colors = stops,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            )
            // Directional sunlight gaze (top-left default, top-right on Mango Sunset & Twilight Pop)
            val glowCenter = if (palette.spec.warmRightGlow) {
                Offset(size.width * 0.90f, size.height * 0.08f)
            } else {
                Offset(size.width * 0.12f, size.height * 0.06f)
            }
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.sunlightGlow,
                        palette.canvas.copy(alpha = 0f)
                    ),
                    center = glowCenter,
                    radius = size.maxDimension * 0.85f
                )
            )
            // Subtle accent wash
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentTertiary.copy(alpha = if (palette.isDark) 0.12f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.88f),
                    radius = size.maxDimension * 0.56f
                )
            )
            // Full subtle dot-grid watermark for Paper Sticker (2% alpha); subtle corner dots otherwise
            if (palette.spec.showDotGrid) {
                val gridColor = palette.ink.copy(alpha = 0.045f)
                val gap = 20.dp.toPx()
                var y = gap * 0.5f
                while (y < size.height) {
                    var x = gap * 0.5f
                    while (x < size.width) {
                        drawCircle(gridColor, radius = 1.4.dp.toPx(), center = Offset(x, y))
                        x += gap
                    }
                    y += gap
                }
            } else {
                val dotColor = if (palette.isDark) Color.White.copy(alpha = 0.045f) else palette.ink.copy(alpha = 0.04f)
                val stepPx = 22.dp.toPx()
                for (r in 0 until 6) {
                    for (c in 0 until 8) {
                        val fade = (1f - (c / 8f) * 0.35f) * (1f - (r / 6f))
                        if (fade > 0.08f) {
                            drawCircle(
                                color = dotColor.copy(alpha = dotColor.alpha * fade),
                                radius = 1.5.dp.toPx(),
                                center = Offset(size.width - (c + 0.5f) * stepPx, (r + 0.6f) * stepPx)
                            )
                        }
                    }
                }
            }
            if (palette.config.sunlightGlowIntensity > 0.15f && palette.spec.specularAlpha >= 0.16f) {
                val drift = (motesPhase - 0.5f) * 28f
                val moteColor = if (palette.isDark) palette.accentTertiary.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.40f)
                drawCircle(moteColor, radius = 46f, center = Offset(size.width * 0.18f + drift, size.height * 0.22f - drift * 0.6f))
                drawCircle(moteColor, radius = 26f, center = Offset(size.width * 0.80f - drift, size.height * 0.14f + drift * 0.4f))
                drawCircle(moteColor, radius = 32f, center = Offset(size.width * 0.72f + drift * 0.7f, size.height * 0.42f - drift * 0.5f))
            }
        }
        content()
    }
}

/**
 * Chunky 3D Press-Down Toy Button (`sunpopToyButton`).
 * Features colored bottom lip, curved top-left white gloss highlight bean,
 * colored floor shadow, haptic detent, and spring rebound.
 */
@Composable
fun SunpopToyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillColor: Color = LocalSunpopPalette.current.ctaFill,
    lipColor: Color = LocalSunpopPalette.current.ctaLip,
    shape: Shape = RoundedCornerShape(999.dp),
    lipHeight: Dp = 4.dp,
    shadowElevation: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalSunpopPalette.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bounceEnabled = palette.config.motionPreset.allowBounce

    val pressOffset by animateDpAsState(
        targetValue = if (pressed) lipHeight else 0.dp,
        animationSpec = if (bounceEnabled) spring(dampingRatio = 0.38f, stiffness = 520f) else tween(80),
        label = "toyBtnOffset"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = if (bounceEnabled) spring(dampingRatio = 0.36f, stiffness = 480f) else tween(80),
        label = "toyBtnScale"
    )
    val popLift by animateDpAsState(
        targetValue = if (pressed) 2.dp else 0.dp,
        animationSpec = if (bounceEnabled) spring(dampingRatio = 0.36f, stiffness = 480f) else tween(80),
        label = "toyBtnPopLift"
    )

    val useShadow = palette.config.shadowStyle != ShadowStyle.FLAT

    Box(
        modifier = modifier
            .offset(y = popLift)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (useShadow) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = lipColor.copy(alpha = 0.45f),
                        spotColor = lipColor.copy(alpha = 0.55f)
                    )
                } else Modifier
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        // Colored underside lip
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = lipHeight)
                .clip(shape)
                .background(lipColor)
        )
        // Glossy face
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = pressOffset)
                .clip(shape)
                .background(fillColor)
                .border(1.dp, Color.White.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center
        ) {
            // Curved top-left white gloss highlight bean
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)
                    ),
                    topLeft = Offset(size.width * 0.10f, size.height * 0.08f),
                    size = Size(size.width * 0.80f, size.height * 0.36f),
                    cornerRadius = CornerRadius(size.height * 0.3f, size.height * 0.3f)
                )
            }
            content()
        }
    }
}

/**
 * Shared single-layer Sunlit Acrylic Glass surface with top/bottom specular rims.
 */
@Composable
fun SunpopGlassSurface(
    modifier: Modifier = Modifier,
    palette: SunpopPalette = LocalSunpopPalette.current,
    shape: Shape = RoundedCornerShape(24.dp),
    shadowElevation: Dp = 8.dp,
    fillOverride: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val showShadow = palette.config.shadowStyle != ShadowStyle.FLAT
    Box(
        modifier = modifier
            .then(
                if (showShadow) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = palette.floorShadow,
                        spotColor = palette.floorShadow
                    )
                } else Modifier
            )
            .clip(shape)
            .background(fillOverride ?: palette.glassFill)
            .border(
                width = 1.25.dp,
                brush = Brush.verticalGradient(listOf(palette.rimTop, palette.rimBottom)),
                shape = shape
            ),
        content = content
    )
}

/**
 * Sticker-Framed Cover with thick glossy white border, diagonal sunlit sheen sweep,
 * colored pastel floor shadow, optional peeking translucent neon disc, and ±1.5° tilt.
 */
@Composable
fun SunpopStickerCover(
    imageUrl: String?,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    palette: SunpopPalette = LocalSunpopPalette.current,
    tiltDegrees: Float = palette.spec.heroTiltDeg,
    showPeekingDisc: Boolean = false,
    cornerRadius: Dp = palette.spec.heroRadiusDp.dp,
    borderWidth: Dp = palette.spec.heroBorderDp.dp,
    archTop: Boolean = false,
    discLeftPeek: Boolean = palette.spec.discLeftPeek,
    discTopPeek: Boolean = palette.spec.discTopPeek,
    discPeekFraction: Float = palette.spec.discPeekFraction,
    hardShadow: Boolean = palette.spec.hardStickerShadow,
    onClick: (() -> Unit)? = null
) {
    val effectiveTilt = if (palette.config.motionPreset.allowTilt) tiltDegrees else 0f
    val shape: Shape = if (archTop) {
        RoundedCornerShape(topStart = size * 0.48f, topEnd = size * 0.48f, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else RoundedCornerShape(cornerRadius)
    val innerShape: Shape = if (archTop) {
        RoundedCornerShape(topStart = size * 0.44f, topEnd = size * 0.44f, bottomStart = 14.dp, bottomEnd = 14.dp)
    } else RoundedCornerShape((cornerRadius - 4.dp).coerceAtLeast(8.dp))
    val borderColor = if (palette.isDark) palette.cardBorder else Color.White
    val discGradient = if (palette.discStops.size >= 2) palette.discStops else listOf(palette.accentTertiary, Color.White, palette.accentTertiary)

    val boxW = if (showPeekingDisc && !discTopPeek) size + (size * discPeekFraction) else size
    val boxH = if (showPeekingDisc && discTopPeek) size + (size * 0.22f) else size

    Box(
        modifier = modifier
            .size(width = boxW, height = boxH)
            .graphicsLayer { rotationZ = effectiveTilt }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = when {
            !showPeekingDisc -> Alignment.Center
            discTopPeek -> Alignment.BottomCenter
            discLeftPeek -> Alignment.CenterEnd
            else -> Alignment.CenterStart
        }
    ) {
        if (showPeekingDisc) {
            Box(
                modifier = Modifier
                    .align(
                        when {
                            discTopPeek -> Alignment.TopCenter
                            discLeftPeek -> Alignment.CenterStart
                            else -> Alignment.CenterEnd
                        }
                    )
                    .size(size * 0.84f)
                    .shadow(10.dp, CircleShape, ambientColor = discGradient.first(), spotColor = discGradient.first())
                    .clip(CircleShape)
                    .background(Brush.sweepGradient(discGradient + discGradient.first()))
                    .border(2.dp, Color.White.copy(alpha = 0.88f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(size * 0.24f)
                        .clip(CircleShape)
                        .background(palette.canvas)
                        .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                )
            }
        }

        // Paper Sticker hard offset shadow (2.dp, 3.dp)
        if (hardShadow) {
            Box(
                modifier = Modifier
                    .size(size)
                    .offset(x = 3.dp, y = 4.dp)
                    .clip(shape)
                    .background(palette.ink.copy(alpha = 0.22f))
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .then(
                    if (!hardShadow) Modifier.shadow(
                        elevation = 14.dp,
                        shape = shape,
                        ambientColor = palette.floorShadow,
                        spotColor = palette.floorShadow
                    ) else Modifier
                )
                .clip(shape)
                .background(borderColor)
                .border(if (hardShadow) 1.dp else 0.dp, if (hardShadow) palette.ink.copy(alpha = 0.16f) else Color.Transparent, shape)
                .padding(borderWidth)
                .clip(innerShape)
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Diagonal top-left sunlit glass sheen scaled by theme specularAlpha
            if (palette.spec.specularAlpha > 0.05f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.White.copy(alpha = palette.spec.specularAlpha), Color.Transparent),
                            start = Offset(0f, 0f),
                            end = Offset(this.size.width * 0.72f, this.size.height * 0.72f)
                        )
                    )
                }
            }
        }
    }
}

/**
 * Glossy Wavy Progress Bar (M3 Expressive inspired).
 * Waves smoothly while playing, flattens cleanly when paused.
 * Phase-isolated inside Canvas so it never triggers Scaffold recompositions.
 */
@Composable
fun SunpopWavySeekbar(
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = LocalSunpopPalette.current.ctaFill,
    secondaryColor: Color = LocalSunpopPalette.current.accentTertiary,
    trackColor: Color = LocalSunpopPalette.current.ink.copy(alpha = 0.14f)
) {
    val palette = LocalSunpopPalette.current
    val waveEnabled = isPlaying && palette.config.motionPreset.allowBounce
    val amplitude by animateFloatAsState(
        targetValue = if (waveEnabled) 4.5f else 0f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "seekWaveAmp"
    )
    val phase = if (waveEnabled) {
        val inf = rememberInfiniteTransition(label = "wavySeekPhase")
        val p by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1_600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveShift"
        )
        p
    } else 0f

    val safeProgress = progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSeek((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSeek((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
            val midY = size.height / 2f
            val endX = size.width * safeProgress
            val strokePx = 6.dp.toPx()

            // Inactive flat track
            drawLine(
                color = trackColor,
                start = Offset(endX, midY),
                end = Offset(size.width, midY),
                strokeWidth = strokePx * 0.85f,
                cap = StrokeCap.Round
            )

            // Active glossy wavy line
            if (endX > 2f) {
                val path = Path()
                val step = 6f
                var x = 0f
                path.moveTo(0f, midY + sin(phase) * amplitude.dp.toPx())
                while (x <= endX) {
                    val y = midY + sin((x / 22.dp.toPx()) * (2f * PI.toFloat()) - phase) * amplitude.dp.toPx()
                    path.lineTo(x, y)
                    x += step
                }
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(listOf(activeColor, secondaryColor)),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Glossy tactile thumb bead
            val thumbY = midY
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = Offset(endX.coerceIn(9.dp.toPx(), size.width - 9.dp.toPx()), thumbY)
            )
            drawCircle(
                color = activeColor,
                radius = 5.5.dp.toPx(),
                center = Offset(endX.coerceIn(9.dp.toPx(), size.width - 9.dp.toPx()), thumbY)
            )
        }
    }
}

/**
 * Iconic Acid-Lime SPARK pill badge (`SPARK · 1-IN-5` or active rotating lane).
 */
@Composable
fun SunpopSparkBadge(
    label: String,
    modifier: Modifier = Modifier,
    palette: SunpopPalette = LocalSunpopPalette.current,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .shadow(4.dp, shape, ambientColor = palette.sparkLime.copy(alpha = 0.5f))
            .clip(shape)
            .background(palette.sparkLime)
            .border(1.dp, Color.White.copy(alpha = 0.65f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "⚡ $label",
            color = palette.sparkInk,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/**
 * Signature spinning holographic MiniDisc brand glyph placed next to the KILO wordmark.
 */
@Composable
fun SunpopSpinningGlyph(
    palette: SunpopPalette = LocalSunpopPalette.current,
    size: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val spinEnabled = palette.config.motionPreset.allowBounce
    val rotation = if (spinEnabled) {
        val inf = rememberInfiniteTransition(label = "kiloDiscSpin")
        val deg by inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(9_000, easing = LinearEasing)),
            label = "discDeg"
        )
        deg
    } else 0f

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation }
            .shadow(6.dp, CircleShape, ambientColor = palette.ctaFill.copy(alpha = 0.45f), spotColor = palette.accentTertiary.copy(alpha = 0.5f))
            .clip(CircleShape)
            .background(
                Brush.sweepGradient(
                    listOf(
                        palette.ctaFill,
                        palette.sparkLime,
                        palette.accentTertiary,
                        palette.accentPrimary,
                        palette.ctaFill
                    )
                )
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.88f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.34f)
                .clip(CircleShape)
                .background(palette.canvas)
                .border(1.5.dp, Color.White, CircleShape)
        )
    }
}

/**
 * Color-blocked 3D Tactile Cartridge Tile — gives Explore, Library, Mixes, and You
 * an unmistakable Teenage Engineering × Prism × Sunpop identity (never generic flat grey cards).
 */
@Composable
fun SunpopCartridgeTile(
    tint: Color,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    lipHeight: Dp = 4.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalSunpopPalette.current
    val lip = Color(
        red = (tint.red * 0.72f).coerceIn(0f, 1f),
        green = (tint.green * 0.72f).coerceIn(0f, 1f),
        blue = (tint.blue * 0.72f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressY by animateDpAsState(
        targetValue = if (pressed && onClick != null) lipHeight else 0.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 750f),
        label = "cartridgePress"
    )
    val showShadow = palette.config.shadowStyle != ShadowStyle.FLAT

    Box(
        modifier = modifier
            .then(
                if (showShadow) Modifier.shadow(10.dp, shape, ambientColor = tint.copy(alpha = 0.45f), spotColor = lip.copy(alpha = 0.5f))
                else Modifier
            )
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                else Modifier
            )
    ) {
        // Colored 3D bevel lip
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = lipHeight)
                .clip(shape)
                .background(lip)
        )
        // Glossy face with diagonal sunlit sheen
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = pressY)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            tint.copy(alpha = 1f),
                            Color(
                                red = (tint.red * 0.90f + 0.08f).coerceIn(0f, 1f),
                                green = (tint.green * 0.86f + 0.05f).coerceIn(0f, 1f),
                                blue = (tint.blue * 0.92f + 0.08f).coerceIn(0f, 1f),
                                alpha = 1f
                            )
                        )
                    )
                )
                .border(1.5.dp, Color.White.copy(alpha = 0.52f), shape)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.Transparent)),
                    topLeft = Offset(size.width * 0.06f, size.height * 0.05f),
                    size = Size(size.width * 0.88f, size.height * 0.34f),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                )
            }
            content()
        }
    }
}

/**
 * Real interactive Mario-pop click modifier: squishes down on press (`0.90x`, `+3dp Y`),
 * then bounces back with spring overshoot (`dampingRatio = 0.36f`) and haptic feedback.
 */
@Composable
fun Modifier.sunpopBounceClick(
    onClick: () -> Unit
): Modifier {
    val palette = LocalSunpopPalette.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val allowMotion = palette.config.motionPreset.allowBounce
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = if (allowMotion) spring(dampingRatio = 0.36f, stiffness = 480f) else tween(70),
        label = "sunpopBounceScale"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (pressed) 3.5f else 0f,
        animationSpec = if (allowMotion) spring(dampingRatio = 0.36f, stiffness = 480f) else tween(70),
        label = "sunpopBounceY"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = offsetY.dp.toPx()
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/**
 * Mario-style bouncy pop-up / pop-down spring modifier for cards, tiles, and badges.
 * When pressed/tapped, squishes slightly down then springs back with playful overshoot.
 */
@Composable
fun Modifier.marioPop(
    pressed: Boolean = false,
    idleBob: Boolean = false,
    bobAmplitudeDp: Float = 3f,
    bobDurationMs: Int = 2200
): Modifier {
    val palette = LocalSunpopPalette.current
    val allowMotion = palette.config.motionPreset.allowBounce
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = if (allowMotion) spring(dampingRatio = 0.38f, stiffness = 460f) else tween(80),
        label = "marioPopScale"
    )
    val pressY by animateFloatAsState(
        targetValue = if (pressed) 4f else 0f,
        animationSpec = if (allowMotion) spring(dampingRatio = 0.38f, stiffness = 460f) else tween(80),
        label = "marioPopY"
    )
    val bobOffset = if (idleBob && allowMotion) {
        val inf = rememberInfiniteTransition(label = "marioIdleBob")
        val v by inf.animateFloat(
            initialValue = -bobAmplitudeDp,
            targetValue = bobAmplitudeDp,
            animationSpec = infiniteRepeatable(
                animation = tween(bobDurationMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "marioBobVal"
        )
        v
    } else 0f

    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        translationY = (pressY + bobOffset).dp.toPx()
    }
}

/**
 * Movable + Mario-pop drag modifier: users can grab, drag any element around,
 * watch it pop up while lifted (`1.07x`), and bounce cleanly when released.
 */
@Composable
fun Modifier.movablePopTile(
    snapBack: Boolean = false
): Modifier {
    val palette = LocalSunpopPalette.current
    val allowMotion = palette.config.motionPreset.allowBounce
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableFloatStateOf(0f) } // 0f idle, 1f lifted

    val animX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = if (isDragging > 0.5f || !allowMotion) tween(0) else spring(dampingRatio = 0.42f, stiffness = 360f),
        label = "dragPopX"
    )
    val animY by animateFloatAsState(
        targetValue = offsetY,
        animationSpec = if (isDragging > 0.5f || !allowMotion) tween(0) else spring(dampingRatio = 0.42f, stiffness = 360f),
        label = "dragPopY"
    )
    val liftScale by animateFloatAsState(
        targetValue = if (isDragging > 0.5f) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.40f, stiffness = 460f),
        label = "dragLiftScale"
    )

    return this
        .zIndex(if (isDragging > 0.5f) 10f else 0f)
        .graphicsLayer {
            translationX = animX
            translationY = animY
            scaleX = liftScale
            scaleY = liftScale
        }
        .pointerInput(snapBack) {
            detectDragGestures(
                onDragStart = { isDragging = 1f },
                onDragEnd = {
                    isDragging = 0f
                    if (snapBack) {
                        offsetX = 0f
                        offsetY = 0f
                    }
                },
                onDragCancel = {
                    isDragging = 0f
                    if (snapBack) {
                        offsetX = 0f
                        offsetY = 0f
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            )
        }
}

/**
 * Curated joyful Sunpop color-block deck palette so Moods, Genres, Mixes, and Tabs
 * pop like real physical collector cartridges instead of cloned muted boxes.
 */
object SunpopDeckColors {
    val arcade = listOf(
        Color(0xFFFF4D36), // Coral Pop
        Color(0xFF7B4DFF), // Electric Violet
        Color(0xFF00B4D8), // Sky Prism
        Color(0xFFFF9F1C), // Mango Sun
        Color(0xFF00C48C), // Mint Arcade
        Color(0xFFFF4D94), // Berry Candy
        Color(0xFF3A86FF), // Cobalt Pop
        Color(0xFFAACC00)  // Acid Citrus
    )
    fun pick(index: Int): Color = arcade[index.mod(arcade.size).let { if (it < 0) it + arcade.size else it }]
}
