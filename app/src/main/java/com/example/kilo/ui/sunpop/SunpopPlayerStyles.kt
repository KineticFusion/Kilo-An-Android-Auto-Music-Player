package com.example.kilo.ui.sunpop

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.spark.SparkDiscoveryEngine
import com.example.kilo.domain.audio.AudioUpscalerManager
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * KILO v3.9.0 — Renders all 5 signature Player Styles (Plate 2) AND the full
 * 8-Layer Modular `PlayerRecipe` Customizer ("Build Your Own Deck") live!
 */
@Composable
fun SunpopStyledFullPlayer(
    song: SongItemClean,
    isPlaying: Boolean,
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    palette: SunpopPalette = LocalSunpopPalette.current,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onOpenAudioLab: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenSing: () -> Unit = {},
    onOpenStylePicker: () -> Unit,
    onOpenDeckBuilder: () -> Unit = {},
    songMenu: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val styleRecipe by PlayerStyleManager.recipe.collectAsState()
    val customRecipe by PlayerRecipeManager.recipe.collectAsState()
    val sparkBadge by SparkDiscoveryEngine.activeSparkBadge.collectAsState()
    val signalPath by AudioUpscalerManager.signalPath.collectAsState()
    val trackSparkLane = SparkDiscoveryEngine.badgeForTrack(song.videoId.ifBlank { song.id })

    // If user enabled their custom 8-layer Deck Recipe, resolve every slot independently!
    if (customRecipe.active) {
        CustomRecipePlayerCanvas(
            recipe = customRecipe,
            song = song,
            isPlaying = isPlaying,
            progress = progress,
            positionMs = positionMs,
            durationMs = durationMs,
            playbackSpeed = playbackSpeed,
            palette = palette,
            sparkBadge = trackSparkLane?.badgeLabel ?: sparkBadge,
            isBitPerfect = signalPath.isBitPerfect,
            onCollapse = onCollapse,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onPrevious = onPrevious,
            onSeek = onSeek,
            onOpenAudioLab = onOpenAudioLab,
            onOpenLyrics = onOpenLyrics,
            onOpenStylePicker = onOpenStylePicker,
            onOpenDeckBuilder = onOpenDeckBuilder,
            onCharmMoved = { id, ox, oy -> PlayerRecipeManager.updateCharmPosition(context, id, ox, oy) }
        )
        return
    }

    // If user enabled Theme-Matched Player (default TRUE), render the active theme's exact matching deck!
    if (styleRecipe.useThemeMatchedPlayer) {
        SunpopThemeMatchedPlayer(
            song = song,
            isPlaying = isPlaying,
            progress = progress,
            positionMs = positionMs,
            durationMs = durationMs,
            playbackSpeed = playbackSpeed,
            sparkBadge = trackSparkLane?.badgeLabel ?: sparkBadge,
            signalSummary = signalPath.summary(),
            palette = palette,
            onCollapse = onCollapse,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onPrevious = onPrevious,
            onSeek = onSeek,
            onSpeedChange = onSpeedChange,
            onOpenAudioLab = onOpenAudioLab,
            onOpenLyrics = onOpenLyrics,
            onOpenSing = onOpenSing,
            onOpenStylePicker = onOpenStylePicker,
            onOpenDeckBuilder = onOpenDeckBuilder,
            songMenu = songMenu
        )
        return
    }

    val isDrive = styleRecipe.styleId == SunpopPlayerStyleId.DRIVE_FOCUS
    val isEditorial = styleRecipe.styleId == SunpopPlayerStyleId.EDITORIAL_POSTER
    val isAcrylic = styleRecipe.styleId == SunpopPlayerStyleId.ACRYLIC_GLASS
    val isVinyl = styleRecipe.styleId == SunpopPlayerStyleId.VINYL_DECK
    val effectiveTimeText = "${fmtMs(positionMs)} / ${fmtMs(durationMs)}"

    val containerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val iconTint = if (isDrive || isEditorial) Color.White else palette.ink
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.12f))
                ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse", tint = iconTint) }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isDrive || isEditorial) Color.White.copy(alpha = 0.14f) else palette.glassFill)
                            .border(1.dp, if (isDrive || isEditorial) Color.White.copy(alpha = 0.25f) else palette.rimTop, RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenStylePicker)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = if (isDrive || isEditorial) Color.White else palette.accentPrimary, modifier = Modifier.size(14.dp))
                            Text(styleRecipe.styleId.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = iconTint)
                        }
                    }
                    IconButton(
                        onClick = onOpenDeckBuilder,
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.12f))
                    ) { Icon(Icons.Rounded.Tune, contentDescription = "Build Deck", tint = iconTint, modifier = Modifier.size(18.dp)) }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onOpenAudioLab,
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.12f))
                    ) { Icon(Icons.Rounded.GraphicEq, contentDescription = "Audio Lab", tint = iconTint) }
                    songMenu?.invoke()
                }
            }

            when (styleRecipe.styleId) {
                SunpopPlayerStyleId.VINYL_DECK -> {
                    val spin = if (isPlaying && palette.config.motionPreset.allowBounce) {
                        val inf = rememberInfiniteTransition(label = "vinylSpin")
                        val deg by inf.animateFloat(
                            0f, 360f,
                            infiniteRepeatable(tween((10_000 / playbackSpeed.coerceIn(0.5f, 2f)).toInt(), easing = LinearEasing), RepeatMode.Restart),
                            label = "vinylDeg"
                        )
                        deg
                    } else 0f
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(modifier = Modifier.size(256.dp), contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(236.dp)
                                    .graphicsLayer { rotationZ = spin }
                                    .shadow(16.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(Color(0xFF16161B)),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    for (rr in listOf(0.46f, 0.40f, 0.34f, 0.28f)) {
                                        drawCircle(Color.White.copy(alpha = 0.08f), radius = size.minDimension * rr, style = Stroke(1.5f))
                                    }
                                }
                                AsyncImage(
                                    model = song.coverUrl,
                                    contentDescription = song.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(92.dp).clip(CircleShape).border(3.dp, Color(0xFFFFB300), CircleShape)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("33 RPM" to 0.85f, "1.0×" to 1.0f, "45 RPM" to 1.25f).forEach { (label, speed) ->
                                val active = abs(playbackSpeed - speed) < 0.04f
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (active) palette.ctaFill else palette.elevated)
                                        .border(1.dp, palette.mutedInk.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                                        .clickable { onSpeedChange(speed) }
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                ) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (active) Color.White else palette.ink, style = TextStyle(fontFeatureSettings = "tnum")) }
                            }
                        }
                    }
                }
                SunpopPlayerStyleId.ACRYLIC_GLASS -> {
                    SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(32.dp), shadowElevation = 20.dp) {
                        Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(
                                model = song.coverUrl,
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(230.dp).clip(RoundedCornerShape(22.dp)).border(1.5.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                            )
                            if (styleRecipe.showSpecStrip) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.accentTertiary.copy(alpha = 0.22f))
                                        .border(1.dp, palette.accentTertiary.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(if (signalPath.isBitPerfect) "BIT-PERFECT · FLAC" else "24-BIT · 96kHz", color = palette.ink, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, style = TextStyle(fontFeatureSettings = "tnum"))
                                }
                            }
                        }
                    }
                }
                SunpopPlayerStyleId.EDITORIAL_POSTER -> Spacer(Modifier.height(140.dp))
                SunpopPlayerStyleId.DRIVE_FOCUS -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(song.title.uppercase(), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 36.sp)
                        Text(song.artist, color = Color(0xFFB3C3EB), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0x33FFB300)).border(1.dp, Color(0xFFFFB300), RoundedCornerShape(999.dp)).padding(horizontal = 16.dp, vertical = 6.dp)
                        ) { Text(if (signalPath.isBitPerfect) "24-BIT · 96kHz · FLAC" else "24-BIT · HI-RES", color = Color(0xFFFFD166), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, style = TextStyle(fontFeatureSettings = "tnum")) }
                    }
                }
                else -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                        Canvas(modifier = Modifier.size(276.dp)) {
                            drawCircle(palette.accentTertiary.copy(alpha = 0.16f), radius = size.minDimension * 0.48f, style = Stroke(2.dp.toPx()))
                            drawCircle(palette.accentPrimary.copy(alpha = 0.12f), radius = size.minDimension * 0.40f, style = Stroke(1.5.dp.toPx()))
                        }
                        SunpopStickerCover(imageUrl = song.coverUrl, contentDescription = song.title, size = 200.dp, palette = palette, tiltDegrees = -2.0f, showPeekingDisc = true)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isDrive) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (isEditorial) song.title.uppercase() else song.title, color = if (isEditorial) Color.White else palette.ink, fontSize = if (isEditorial) 28.sp else 22.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = if (isEditorial) Color.White.copy(alpha = 0.85f) else palette.mutedInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                when {
                    isDrive -> LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)), color = Color(0xFFFFD166), trackColor = Color.White.copy(alpha = 0.18f))
                    isVinyl -> PeakWaveformScrubber(progress, palette.ctaFill, palette.ink.copy(alpha = 0.22f), 6.dp, onSeek)
                    else -> SunpopWavySeekbar(progress = progress, isPlaying = isPlaying, onSeek = onSeek, activeColor = if (isEditorial) Color.White else palette.ctaFill, secondaryColor = palette.accentTertiary, trackColor = if (isEditorial) Color.White.copy(alpha = 0.28f) else palette.ink.copy(alpha = 0.14f))
                }
                Text(effectiveTimeText, color = if (isDrive || isEditorial) Color.White.copy(alpha = 0.75f) else palette.mutedInk, fontSize = 11.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                val playSize = if (isDrive) 86.dp else 72.dp
                val sideSize = if (isDrive) 64.dp else 52.dp
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (!isDrive) IconButton(onClick = onOpenLyrics) { Icon(Icons.Rounded.Lyrics, contentDescription = "Lyrics", tint = if (isEditorial) Color.White else palette.mutedInk) }
                    SunpopToyButton(onClick = onPrevious, fillColor = if (isDrive) Color(0xFF283454) else Color(0xFFFFD166), lipColor = if (isDrive) Color(0xFF141B2D) else Color(0xFFE0A200), shape = CircleShape, modifier = Modifier.size(sideSize)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = if (isDrive) Color.White else Color(0xFF19213A), modifier = Modifier.size(if (isDrive) 34.dp else 26.dp))
                    }
                    SunpopToyButton(onClick = onTogglePlay, fillColor = if (isDrive) Color(0xFFFFD166) else palette.ctaFill, lipColor = if (isDrive) Color(0xFFC29000) else palette.ctaLip, shape = CircleShape, lipHeight = 5.dp, modifier = Modifier.size(playSize)) {
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = "Play/Pause", tint = if (isDrive) Color(0xFF141B2D) else Color.White, modifier = Modifier.size(if (isDrive) 42.dp else 36.dp))
                    }
                    SunpopToyButton(onClick = onNext, fillColor = if (isDrive) Color(0xFF283454) else Color(0xFFFFD166), lipColor = if (isDrive) Color(0xFF141B2D) else Color(0xFFE0A200), shape = CircleShape, modifier = Modifier.size(sideSize)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = if (isDrive) Color.White else Color(0xFF19213A), modifier = Modifier.size(if (isDrive) 34.dp else 26.dp))
                    }
                    if (!isDrive) IconButton(onClick = onOpenAudioLab) { Icon(Icons.Rounded.Repeat, contentDescription = "Audio Lab", tint = if (isEditorial) Color.White else palette.mutedInk) }
                }
                if (styleRecipe.showSparkBadge && !isDrive) SunpopSparkBadge(label = trackSparkLane?.badgeLabel ?: sparkBadge, palette = palette)
            }
        }
    }

    when {
        isDrive -> Box(modifier = Modifier.fillMaxSize().background(Color(0xFF141B2D))) { containerContent() }
        isEditorial -> Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(model = song.coverUrl, contentDescription = song.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.92f)))))
            containerContent()
        }
        isAcrylic -> Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(model = song.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(palette.accentSecondary.copy(alpha = 0.45f), palette.canvas.copy(alpha = 0.80f)))))
            containerContent()
        }
        else -> SunpopSunlightBackdrop(palette = palette) { containerContent() }
    }
}

/**
 * Full 8-Layer Custom `PlayerRecipe` Renderer — renders every single layer live!
 */
@Composable
private fun CustomRecipePlayerCanvas(
    recipe: PlayerRecipe,
    song: SongItemClean,
    isPlaying: Boolean,
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    palette: SunpopPalette,
    sparkBadge: String,
    isBitPerfect: Boolean,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onOpenAudioLab: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenDeckBuilder: () -> Unit,
    onCharmMoved: (String, Float, Float) -> Unit
) {
    val bgColor = if (recipe.colors.linkToGlobalTheme) {
        when (recipe.backdropStyle) {
            BackdropCanvasStyle.GALLERY_ALABASTER -> Color(0xFFFAFAFA)
            BackdropCanvasStyle.WARM_STONE -> Color(0xFFF6F3EC)
            BackdropCanvasStyle.TWILIGHT_INDIGO -> Color(0xFF1E2B5C)
            BackdropCanvasStyle.OLED_VOID -> Color(0xFF020306)
            BackdropCanvasStyle.BLURRED_COVER -> palette.canvas
        }
    } else recipe.colors.backgroundSurface()

    val rawInk = if (recipe.colors.linkToGlobalTheme) palette.ink else recipe.colors.inkText()
    val inkColor = if (recipe.autoContrastLock) ensureReadableInk(bgColor, rawInk) else rawInk
    val edgeGlow = if (recipe.colors.linkToGlobalTheme) palette.accentTertiary else recipe.colors.acrylicEdgeGlow()
    val edgeSec = if (recipe.colors.linkToGlobalTheme) palette.accentPrimary else recipe.colors.secondaryEdgeGradient()
    val keycapColor = if (recipe.colors.linkToGlobalTheme) palette.ctaFill else recipe.colors.primaryKeycap()
    val scrubActive = if (recipe.colors.linkToGlobalTheme) palette.ctaFill else recipe.colors.scrubberFill()
    val causticColor = if (recipe.colors.linkToGlobalTheme) palette.floorShadow else recipe.colors.causticFloorSpill()

    val fontFamily = when (recipe.fontStyle) {
        RecipeFontStyle.DISPLAY_SANS -> FontFamily.SansSerif
        RecipeFontStyle.FREDOKA -> FontFamily.SansSerif
        RecipeFontStyle.INSTRUMENT_SERIF -> FontFamily.Serif
        RecipeFontStyle.MONO_TELEMETRY -> FontFamily.Monospace
    }
    val textAlign = when (recipe.textAlign) {
        TextAlignMode.CENTER -> TextAlign.Center
        TextAlignMode.START -> TextAlign.Start
        TextAlignMode.END -> TextAlign.End
    }

    val spinDeg = if (isPlaying && recipe.discSpinSpeed > 0f && recipe.peekingMedia != PeekingMediaType.NONE) {
        val inf = rememberInfiniteTransition(label = "recipeDiscSpin")
        val d by inf.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween((10_000 / (recipe.discSpinSpeed * playbackSpeed).coerceIn(0.2f, 4f)).toInt(), easing = LinearEasing), RepeatMode.Restart),
            label = "recipeDeg"
        )
        d
    } else 0f

    val compPhase = if (recipe.companionIdleAnim != CompanionIdleAnim.STATIC) {
        val inf = rememberInfiniteTransition(label = "compAnim")
        val p by inf.animateFloat(-1f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "compP")
        p
    } else 0f

    // Layer 5: Background & Directional Lighting
    Box(modifier = Modifier.fillMaxSize().background(bgColor)) {
        if (recipe.backdropStyle == BackdropCanvasStyle.BLURRED_COVER) {
            AsyncImage(model = song.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(modifier = Modifier.fillMaxSize().background(bgColor.copy(alpha = 0.72f)))
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rad = Math.toRadians(recipe.lightAngleDeg.toDouble())
            val lx = size.width * (0.5f + 0.42f * cos(rad).toFloat())
            val ly = size.height * (0.5f + 0.42f * sin(rad).toFloat())
            val causticAlpha = (recipe.causticBleedPercent / 100f) * 0.45f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(causticColor.copy(alpha = causticAlpha), Color.Transparent),
                    center = Offset(lx, ly),
                    radius = size.maxDimension * 0.85f
                )
            )
            if (recipe.grainIntensity > 0.01f) {
                // Subtle non-allocating grain speckles
                val dots = 40
                val dotCol = Color.White.copy(alpha = recipe.grainIntensity * 0.35f)
                for (i in 0 until dots) {
                    val x = ((i * 97) % 100) / 100f * size.width
                    val y = ((i * 61) % 100) / 100f * size.height
                    drawCircle(dotCol, radius = 1.5f, center = Offset(x, y))
                }
            }
        }

        // Layer 4: Up to 4 Pinned Mini-Image Charms (draggable!)
        recipe.charms.take(4).forEach { charm ->
            var dragX by remember(charm.id, charm.offsetX) { mutableFloatStateOf(charm.offsetX) }
            var dragY by remember(charm.id, charm.offsetY) { mutableFloatStateOf(charm.offsetY) }
            val align = when (charm.anchorCorner) {
                0 -> Alignment.TopStart
                1 -> Alignment.TopEnd
                2 -> Alignment.BottomStart
                else -> Alignment.BottomEnd
            }
            val charmShape = when (charm.frameStyle) {
                CharmFrameStyle.CIRCLE_PIN -> CircleShape
                CharmFrameStyle.ACRYLIC_KEYCHAIN -> RoundedCornerShape(14.dp)
                CharmFrameStyle.DIE_CUT_STICKER -> RoundedCornerShape(18.dp)
                else -> RoundedCornerShape(6.dp)
            }
            Box(
                modifier = Modifier
                    .align(align)
                    .padding(horizontal = 24.dp, vertical = 110.dp)
                    .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) }
                    .graphicsLayer {
                        rotationZ = charm.rotationDeg
                        scaleX = charm.scale
                        scaleY = charm.scale
                    }
                    .pointerInput(charm.id) {
                        detectDragGestures(
                            onDrag = { change, amt ->
                                change.consume()
                                dragX += amt.x
                                dragY += amt.y
                            },
                            onDragEnd = { onCharmMoved(charm.id, dragX, dragY) }
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .shadow(8.dp, charmShape)
                        .clip(charmShape)
                        .background(Color.White)
                        .padding(
                            start = 4.dp,
                            end = 4.dp,
                            top = 4.dp,
                            bottom = if (charm.frameStyle == CharmFrameStyle.POLAROID) 12.dp else 4.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (charm.uri.isNotBlank()) {
                        AsyncImage(
                            model = charm.uri,
                            contentDescription = charm.microCaption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(54.dp).clip(charmShape)
                        )
                    }
                    if (charm.frameStyle == CharmFrameStyle.POLAROID && charm.microCaption.isNotBlank()) {
                        Text(charm.microCaption, color = Color(0xFF19213A), fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                if (charm.hasTapeOverlay) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-6).dp)
                            .size(width = 24.dp, height = 8.dp)
                            .background(Color(0x99FFE7B0))
                    )
                }
            }
        }

        // Main Vertical Stack
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCollapse, modifier = Modifier.size(42.dp).clip(CircleShape).background(inkColor.copy(alpha = 0.1f))) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse", tint = inkColor)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(inkColor.copy(alpha = 0.09f)).clickable(onClick = onOpenStylePicker).padding(horizontal = 10.dp, vertical = 5.dp)
                    ) { Text(recipe.customMicroLabel.ifBlank { recipe.recipeName }, color = inkColor, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace) }
                    IconButton(onClick = onOpenDeckBuilder, modifier = Modifier.size(36.dp).clip(CircleShape).background(keycapColor)) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Edit Deck Recipe", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onOpenAudioLab, modifier = Modifier.size(42.dp).clip(CircleShape).background(inkColor.copy(alpha = 0.1f))) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = "Audio Lab", tint = inkColor)
                }
            }

            // Layer 2 & 3: Case + Physical Peeking Media + Perched Companion
            Box(contentAlignment = Alignment.Center) {
                val artSize = if (recipe.caseFrameStyle == CaseFrameStyle.FULL_BLEED) 256.dp else 206.dp
                val artShape: Shape = when (recipe.caseFrameStyle) {
                    CaseFrameStyle.ARCH_CUTOUT -> RoundedCornerShape(topStart = 120.dp, topEnd = 120.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                    CaseFrameStyle.SLIM_RIMLESS -> RoundedCornerShape(10.dp)
                    else -> RoundedCornerShape(recipe.cornerRadiusDp.dp)
                }
                val peekDp = (artSize.value * (recipe.peekOffsetPercent / 100f)).dp

                Box(
                    modifier = Modifier
                        .graphicsLayer { rotationZ = recipe.caseTiltDeg }
                        .size(width = if (recipe.peekingMedia != PeekingMediaType.NONE) artSize + peekDp else artSize, height = artSize),
                    contentAlignment = Alignment.CenterStart
                ) {
                    // Peeking Media (MiniDisc / Vinyl / Cassette)
                    if (recipe.peekingMedia != PeekingMediaType.NONE) {
                        val discColor = Color.hsv(recipe.discTintHue.coerceIn(0f, 360f), 0.72f, 0.95f)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(artSize * 0.84f)
                                .graphicsLayer { rotationZ = spinDeg }
                                .clip(if (recipe.peekingMedia == PeekingMediaType.CASSETTE_REEL) RoundedCornerShape(16.dp) else CircleShape)
                                .background(if (recipe.peekingMedia == PeekingMediaType.VINYL_RECORD) Color(0xFF151519) else discColor.copy(alpha = 0.82f))
                                .border(2.dp, edgeGlow, if (recipe.peekingMedia == PeekingMediaType.CASSETTE_REEL) RoundedCornerShape(16.dp) else CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(modifier = Modifier.size(artSize * 0.24f).clip(CircleShape).background(bgColor).border(2.dp, Color.White, CircleShape))
                        }
                    }

                    // Case Frame + Cover
                    val borderMod = if (recipe.caseFrameStyle != CaseFrameStyle.SLIM_RIMLESS) {
                        Modifier.border(
                            width = recipe.bezelThicknessDp.coerceAtLeast(1f).dp,
                            brush = Brush.linearGradient(listOf(edgeGlow, edgeSec)),
                            shape = artShape
                        )
                    } else Modifier
                    Box(
                        modifier = Modifier
                            .size(artSize)
                            .shadow(16.dp, artShape, ambientColor = causticColor, spotColor = causticColor)
                            .clip(artShape)
                            .then(borderMod)
                    ) {
                        AsyncImage(model = song.coverUrl, contentDescription = song.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }

                // Layer 3: Perched Companion (if not scrubber rider)
                if (recipe.companionPreset != CompanionPreset.NONE && recipe.companionAnchor != CompanionAnchor.SCRUBBER_THUMB) {
                    val compAlign = when (recipe.companionAnchor) {
                        CompanionAnchor.TOP_LEFT -> Alignment.TopStart
                        CompanionAnchor.TOP_CENTER -> Alignment.TopCenter
                        CompanionAnchor.TOP_RIGHT -> Alignment.TopEnd
                        else -> Alignment.BottomEnd
                    }
                    val yBob = if (recipe.companionIdleAnim == CompanionIdleAnim.BREATHE) compPhase * 3f else 0f
                    val rotBob = if (recipe.companionIdleAnim == CompanionIdleAnim.TAIL_WAG) compPhase * 8f else 0f
                    Box(
                        modifier = Modifier
                            .align(compAlign)
                            .offset(x = recipe.companionOffsetX.dp, y = (-14).dp)
                            .graphicsLayer {
                                scaleX = (if (recipe.companionFlipH) -1f else 1f) * recipe.companionScale
                                scaleY = recipe.companionScale
                                translationY = yBob
                                rotationZ = rotBob
                            }
                    ) {
                        if (recipe.companionPreset == CompanionPreset.CUSTOM_PNG && recipe.customCompanionUri.isNotBlank()) {
                            AsyncImage(model = recipe.customCompanionUri, contentDescription = "Companion", modifier = Modifier.size(48.dp))
                        } else {
                            Text(recipe.companionPreset.glyph, fontSize = 36.sp)
                        }
                    }
                }
            }

            // Layer 8: Typography
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = when (recipe.textAlign) {
                    TextAlignMode.START -> Alignment.Start
                    TextAlignMode.END -> Alignment.End
                    else -> Alignment.CenterHorizontally
                }
            ) {
                Text(
                    text = song.title,
                    color = inkColor,
                    fontFamily = fontFamily,
                    fontSize = (22f * recipe.textScale).sp,
                    fontWeight = if (recipe.boldWeight) FontWeight.Black else FontWeight.SemiBold,
                    letterSpacing = recipe.letterSpacingSp.sp,
                    textAlign = textAlign,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    color = inkColor.copy(alpha = 0.72f),
                    fontFamily = fontFamily,
                    fontSize = (13f * recipe.textScale).sp,
                    textAlign = textAlign,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Layer 6: Scrubber & Progress Track
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (recipe.scrubberTrackStyle) {
                    ScrubberTrackStyle.WAVY_LINE -> SunpopWavySeekbar(progress = progress, isPlaying = isPlaying, onSeek = onSeek, activeColor = scrubActive, secondaryColor = edgeGlow, trackColor = inkColor.copy(alpha = 0.16f))
                    ScrubberTrackStyle.PEAK_WAVEFORM -> PeakWaveformScrubber(progress, scrubActive, inkColor.copy(alpha = 0.2f), recipe.trackHeightDp.dp, onSeek)
                    ScrubberTrackStyle.ACRYLIC_TUBE -> Box(
                        modifier = Modifier.fillMaxWidth().height((recipe.trackHeightDp + 6f).dp).clip(RoundedCornerShape(999.dp)).background(inkColor.copy(alpha = 0.12f)).border(1.dp, edgeGlow.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height((recipe.trackHeightDp + 6f).dp).clip(RoundedCornerShape(999.dp)).background(Brush.horizontalGradient(listOf(scrubActive, edgeGlow))))
                    }
                    else -> LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(recipe.trackHeightDp.dp).clip(RoundedCornerShape(999.dp)), color = scrubActive, trackColor = inkColor.copy(alpha = 0.16f))
                }
                if (recipe.timestampPlacement == TimestampPlacement.ENDS) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(fmtMs(positionMs), fontSize = 10.sp, color = inkColor.copy(alpha = 0.65f), style = TextStyle(fontFeatureSettings = "tnum"))
                        Text(fmtMs(durationMs), fontSize = 10.sp, color = inkColor.copy(alpha = 0.65f), style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                } else {
                    Text(
                        if (recipe.timestampPlacement == TimestampPlacement.ELAPSED_REMAINING) "${fmtMs(positionMs)} / -${fmtMs((durationMs - positionMs).coerceAtLeast(0L))}"
                        else "${fmtMs(positionMs)} · ${fmtMs(durationMs)}",
                        fontSize = 10.sp,
                        color = inkColor.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            // Layer 7: Transport Keycaps & Layout
            val arrangement = when (recipe.transportAlignment) {
                TransportAlignment.THUMB_RIGHT -> Arrangement.End
                TransportAlignment.SPREAD -> Arrangement.SpaceBetween
                else -> Arrangement.SpaceEvenly
            }
            val lipDp = if (recipe.buttonSkin == KeycapButtonSkin.MECHANICAL_KEYCAP) recipe.keycapDepthDp.dp else 0.dp
            val playDp = recipe.buttonSizeDp.dp
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = arrangement, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) { Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev", tint = inkColor, modifier = Modifier.size(30.dp)) }
                if (recipe.buttonSkin == KeycapButtonSkin.BARE_ICON) {
                    IconButton(onClick = onTogglePlay, modifier = Modifier.size(playDp)) {
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = "Play/Pause", tint = keycapColor, modifier = Modifier.size(42.dp))
                    }
                } else {
                    SunpopToyButton(
                        onClick = onTogglePlay,
                        fillColor = keycapColor,
                        lipColor = keycapColor.copy(red = keycapColor.red * 0.7f, green = keycapColor.green * 0.7f, blue = keycapColor.blue * 0.7f),
                        shape = if (recipe.buttonSkin == KeycapButtonSkin.FROSTED_PILL) RoundedCornerShape(22.dp) else CircleShape,
                        lipHeight = lipDp,
                        modifier = Modifier.size(playDp)
                    ) {
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = "Play/Pause", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                }
                IconButton(onClick = onNext) { Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = inkColor, modifier = Modifier.size(30.dp)) }
            }

            if (recipe.showSpecStrip || recipe.showSparkBadge) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (recipe.showSparkBadge) SunpopSparkBadge(label = sparkBadge, palette = palette)
                    if (recipe.showSpecStrip) {
                        Box(modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(inkColor.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(if (isBitPerfect) "BIT-PERFECT · FLAC" else "24-BIT · 96kHz", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = inkColor, style = TextStyle(fontFeatureSettings = "tnum"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeakWaveformScrubber(
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    heightDp: Dp,
    onSeek: (Float) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> onSeek((o.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { ch, _ -> ch.consume(); onSeek((ch.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(30.dp)) {
            val count = 42
            val gap = size.width / count
            repeat(count) { i ->
                val h = (0.25f + 0.7f * abs(sin(i * 0.45))).toFloat() * size.height
                val passed = i.toFloat() / count <= progress
                drawLine(
                    color = if (passed) activeColor else inactiveColor,
                    start = Offset(i * gap, (size.height - h) / 2f),
                    end = Offset(i * gap, (size.height + h) / 2f),
                    strokeWidth = (gap * 0.48f).coerceAtLeast(heightDp.toPx() * 0.4f),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun fmtMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L)) / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "$m:${s.toString().padStart(2, '0')}"
}
