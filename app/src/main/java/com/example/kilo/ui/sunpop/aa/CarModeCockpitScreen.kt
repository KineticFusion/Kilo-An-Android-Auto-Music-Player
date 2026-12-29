package com.example.kilo.ui.sunpop.aa

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.companion.SongItemClean
import com.example.kilo.ui.sunpop.LocalSunpopPalette
import com.example.kilo.ui.sunpop.SunpopGlassSurface
import com.example.kilo.ui.sunpop.SunpopPalette
import com.example.kilo.ui.sunpop.SunpopSparkBadge
import com.example.kilo.ui.sunpop.SunpopStickerCover
import com.example.kilo.ui.sunpop.SunpopSunlightBackdrop
import com.example.kilo.ui.sunpop.SunpopToyButton
import com.example.kilo.ui.sunpop.SunpopWavySeekbar
import com.example.kilo.ui.sunpop.contrastOnColor

/**
 * KILO v3.9.0 — Landscape-first Widescreen In-App Car Mode Cockpit.
 * Designed for dash-mounted phones, tablets, and Android stereo head units (16:9 / 20:9 / ultrawide).
 * Enforces zero tilt (0f), 56–72dp+ thumb targets, glare-safe Auto Night (12 · Twilight Pop),
 * Offline Failover amber pill, and KeepScreenOn while active.
 */
@Composable
fun CarModeCockpitScreen(
    song: SongItemClean,
    isPlaying: Boolean,
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    sparkBadge: String,
    signalSummary: String,
    isOfflineFailover: Boolean = false,
    isNightMode: Boolean = false,
    keepScreenOn: Boolean = true,
    palette: SunpopPalette = LocalSunpopPalette.current,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onLikeCache: () -> Unit,
    onBestPart: () -> Unit,
    onEndlessRadio: () -> Unit,
    onToggleThemeNight: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(keepScreenOn) {
        val window = (context as? Activity)?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (keepScreenOn) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val aaCfg = SunpopAaThemeCatalog.resolveForAuto(palette.id, isNightMode = isNightMode)
    val style = aaCfg.cockpitPlayerStyle
    val fmt: (Long) -> String = { ms ->
        val s = (ms / 1000L).coerceAtLeast(0L)
        "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
    val ctaInk = contrastOnColor(palette.ctaFill)
    val isWidePlay = style == AaCockpitPlayerStyle.FIZZ_WIDE_BAR ||
        style == AaCockpitPlayerStyle.MATCHA_HORIZON ||
        style == AaCockpitPlayerStyle.HORIZON_WIDE ||
        style == AaCockpitPlayerStyle.HONEY_SATIN_DASH

    SunpopSunlightBackdrop(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Status Bar: Theme Badge + Offline Failover Amber Pill + Day/Night + Exit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.ctaFill)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "${palette.spec.number} · ${style.label.uppercase()}",
                            color = ctaInk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.7.sp
                        )
                    }
                    if (isOfflineFailover) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFFFFB300))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = Color(0xFF1A1400), modifier = Modifier.size(14.dp))
                            Text("OFFLINE · DOWNLOADS", color = Color(0xFF1A1400), fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    } else {
                        SunpopSparkBadge(label = sparkBadge, palette = palette)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleThemeNight, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = "Toggle Night", tint = palette.ink)
                    }
                    IconButton(onClick = onExit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Exit Car Mode", tint = palette.ink)
                    }
                }
            }

            // Main Split Widescreen Cockpit (40% Upright Cover / 60% Controls — always 0f tilt!)
            val mainContent: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    // Left: Upright 0f Sticker Cover + Peeking Optical Disc
                    Box(
                        modifier = Modifier.weight(0.40f),
                        contentAlignment = Alignment.Center
                    ) {
                        val artFrameMod = if (style == AaCockpitPlayerStyle.ARCADE_DASH_GAUGE) {
                            Modifier
                                .border(5.dp, palette.ctaFill.copy(alpha = 0.45f), RoundedCornerShape(28.dp))
                                .padding(8.dp)
                        } else Modifier
                        Box(modifier = artFrameMod) {
                            SunpopStickerCover(
                                imageUrl = song.coverUrl,
                                contentDescription = song.title,
                                size = 212.dp,
                                palette = palette,
                                tiltDegrees = 0f, // Strictly locked 0f for road safety!
                                showPeekingDisc = true,
                                archTop = style == AaCockpitPlayerStyle.SODA_SPLIT,
                                discLeftPeek = style == AaCockpitPlayerStyle.SODA_SPLIT,
                                discTopPeek = style == AaCockpitPlayerStyle.FIZZ_WIDE_BAR,
                                hardShadow = style == AaCockpitPlayerStyle.STICKER_DASH
                            )
                        }
                    }

                    // Right: Bold Typography + Scrubber + 56–72dp Thumb Controls
                    Column(
                        modifier = Modifier.weight(0.60f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = song.title.ifBlank { "Now Playing" },
                                color = palette.ink,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${song.artist.ifBlank { "Unknown Artist" }}  ·  ${signalSummary.take(28)}",
                                color = palette.mutedInk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Progress scrubber + tabular timestamps
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SunpopWavySeekbar(
                                progress = progress,
                                isPlaying = false, // Static flat curve while driving for zero distraction
                                onSeek = onSeek,
                                activeColor = palette.ctaFill,
                                secondaryColor = palette.discStops.firstOrNull() ?: palette.accentTertiary
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(fmt(positionMs), color = palette.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                                Text(fmt(durationMs), color = palette.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                            }
                        }

                        // Oversized 56–72dp Transport Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .shadow(6.dp, CircleShape, ambientColor = palette.floorShadow)
                                    .clip(CircleShape)
                                    .background(palette.glassFill)
                                    .border(1.5.dp, palette.rimTop, CircleShape)
                                    .clickable(onClick = onPrevious),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = palette.ink, modifier = Modifier.size(32.dp))
                            }
                            SunpopToyButton(
                                onClick = onTogglePlay,
                                fillColor = palette.ctaFill,
                                lipColor = palette.ctaLip,
                                shape = if (isWidePlay) RoundedCornerShape(999.dp) else CircleShape,
                                lipHeight = 5.dp,
                                shadowElevation = 10.dp,
                                modifier = if (isWidePlay) Modifier.weight(1f).height(68.dp) else Modifier.size(72.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = ctaInk,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    if (isWidePlay) {
                                        Text(if (isPlaying) "PAUSE" else "PLAY", color = ctaInk, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .shadow(6.dp, CircleShape, ambientColor = palette.floorShadow)
                                    .clip(CircleShape)
                                    .background(palette.glassFill)
                                    .border(1.5.dp, palette.rimTop, CircleShape)
                                    .clickable(onClick = onNext),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = palette.ink, modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                }
            }

            if (style == AaCockpitPlayerStyle.GLACIER_CHAMBER) {
                SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(30.dp), shadowElevation = 10.dp) {
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { mainContent() }
                }
            } else {
                mainContent()
            }

            // Bottom Translucent Capsule Action Dock (56dp minimum targets)
            SunpopGlassSurface(
                palette = palette,
                shape = RoundedCornerShape(999.dp),
                shadowElevation = 8.dp,
                fillOverride = palette.spec.cardColor.copy(alpha = palette.spec.dockAlpha),
                modifier = Modifier.fillMaxWidth().height(58.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CockpitDockAction(Icons.Rounded.FavoriteBorder, "Like & Cache", palette, onLikeCache)
                    CockpitDockAction(Icons.Rounded.AutoAwesome, "Best Part", palette, onBestPart)
                    CockpitDockAction(Icons.Rounded.Radio, "Vibe Radio", palette, onEndlessRadio)
                    CockpitDockAction(Icons.Rounded.GraphicEq, "Hi-Res", palette, onToggleThemeNight)
                }
            }
        }
    }
}

@Composable
private fun CockpitDockAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    palette: SunpopPalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = label, tint = palette.dockBar, modifier = Modifier.size(20.dp))
        Text(label, color = palette.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}
