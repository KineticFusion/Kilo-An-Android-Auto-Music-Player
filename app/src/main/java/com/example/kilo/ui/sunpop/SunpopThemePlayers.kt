package com.example.kilo.ui.sunpop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.companion.SongItemClean

/**
 * KILO v3.9.0 — All 15 Official Theme-Matched Player Decks.
 * Automatically pairs with the active Sunpop theme (`01 Classic Sunpop Deck` .. `15 Sticker Studio`).
 */
@Composable
fun SunpopThemeMatchedPlayer(
    song: SongItemClean,
    isPlaying: Boolean,
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    sparkBadge: String,
    signalSummary: String,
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
    onOpenDeckBuilder: () -> Unit,
    songMenu: (@Composable () -> Unit)? = null
) {
    val spec = palette.spec
    val deck = spec.playerDeckArchetype
    val title = song.title.ifBlank { "Now Playing" }
    val artist = song.artist.ifBlank { "Unknown Artist" }

    val fmt: (Long) -> String = { ms ->
        val s = (ms / 1000L).coerceAtLeast(0L)
        "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    SunpopSunlightBackdrop(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Chrome Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse", tint = palette.ink, modifier = Modifier.size(28.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${spec.number} · ${spec.playerDeckName.uppercase()}",
                        color = palette.ctaFill,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(spec.title, color = palette.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenStylePicker) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Theme & Player Style", tint = palette.ink)
                    }
                    songMenu?.invoke()
                }
            }

            // Artwork Stage (Customized per all 15 player decks!)
            val artSize = when (deck) {
                SunpopPlayerDeckArchetype.MATCHA_CALM, SunpopPlayerDeckArchetype.HONEY_SATIN -> 228.dp
                SunpopPlayerDeckArchetype.BERRY_FLOAT -> 252.dp
                else -> 244.dp
            }
            val artTilt = when (deck) {
                SunpopPlayerDeckArchetype.CLASSIC_SUNPOP_DECK -> -3f
                SunpopPlayerDeckArchetype.SHERBET_STAGE -> 2f
                SunpopPlayerDeckArchetype.STICKER_STUDIO -> -2f
                SunpopPlayerDeckArchetype.SODA_FLOAT -> 3f
                else -> 0f
            }

            val artworkNode: @Composable () -> Unit = {
                Box(contentAlignment = Alignment.Center) {
                    // Neon Halo Deck double translucent halo
                    if (deck == SunpopPlayerDeckArchetype.NEON_HALO_DECK) {
                        Box(
                            Modifier
                                .size(artSize + 24.dp)
                                .clip(RoundedCornerShape(30.dp))
                                .border(2.5.dp, Brush.sweepGradient(listOf(Color(0xFF00F0FF), Color(0xFFEC4899), Color(0xFF00F0FF))), RoundedCornerShape(30.dp))
                        )
                    }
                    // Golden Horizon / Twilight Halo warm radial wash behind art
                    if (deck == SunpopPlayerDeckArchetype.GOLDEN_HORIZON || deck == SunpopPlayerDeckArchetype.TWILIGHT_HALO) {
                        Box(
                            Modifier
                                .size(artSize + 40.dp)
                                .background(
                                    Brush.radialGradient(
                                        listOf(palette.ctaFill.copy(alpha = if (palette.isDark) 0.38f else 0.28f), Color.Transparent)
                                    )
                                )
                        )
                    }
                    // Arcade Cartridge outer translucent bevel frame
                    val frameMod = if (deck == SunpopPlayerDeckArchetype.ARCADE_CARTRIDGE) {
                        Modifier
                            .border(5.dp, palette.ctaFill.copy(alpha = 0.35f), RoundedCornerShape(30.dp))
                            .padding(8.dp)
                    } else Modifier

                    Box(modifier = frameMod) {
                        SunpopStickerCover(
                            imageUrl = song.coverUrl,
                            contentDescription = title,
                            size = artSize,
                            palette = palette,
                            tiltDegrees = artTilt,
                            showPeekingDisc = true,
                            archTop = deck == SunpopPlayerDeckArchetype.SODA_FLOAT,
                            discLeftPeek = deck == SunpopPlayerDeckArchetype.SODA_FLOAT,
                            discTopPeek = deck == SunpopPlayerDeckArchetype.FIZZ_POP_BAR,
                            discPeekFraction = if (deck == SunpopPlayerDeckArchetype.GOLDEN_HORIZON) (0.20f + progress * 0.20f) else spec.discPeekFraction,
                            hardShadow = deck == SunpopPlayerDeckArchetype.STICKER_STUDIO
                        )
                    }

                    // Sticker Studio default companion cat + Polaroid charm slots
                    if (deck == SunpopPlayerDeckArchetype.STICKER_STUDIO) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-16).dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                                .border(1.5.dp, palette.ink.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .clickable(onClick = onOpenDeckBuilder)
                        ) {
                            Text("😺 DECK+", fontSize = 11.sp, fontWeight = FontWeight.Black, color = palette.ink)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = (-10).dp, y = 12.dp)
                                .graphicsLayer { rotationZ = -8f }
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White)
                                .border(1.dp, palette.ink.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)
                                .clickable(onClick = onOpenDeckBuilder)
                        ) {
                            Text("MEMO", fontSize = 7.sp, fontWeight = FontWeight.Black, color = palette.mutedInk)
                        }
                    }

                    // Lagoon Postcard tilted metadata stamp
                    if (deck == SunpopPlayerDeckArchetype.LAGOON_POSTCARD) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = 6.dp, y = 10.dp)
                                .graphicsLayer { rotationZ = -3f }
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.sparkLime)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(signalSummary.take(18).uppercase(), color = palette.sparkInk, fontSize = 8.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            // Glacier Lens & Berry Float wrap artwork/metadata inside a single frosted glass chamber
            if (deck == SunpopPlayerDeckArchetype.GLACIER_LENS) {
                SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(30.dp), shadowElevation = 10.dp) {
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        artworkNode()
                        Text(title, color = palette.ink, fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = palette.mutedInk, fontSize = 13.sp, maxLines = 1)
                        SunpopSparkBadge(label = signalSummary.take(22), palette = palette)
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    artworkNode()
                    when (deck) {
                        SunpopPlayerDeckArchetype.BERRY_FLOAT, SunpopPlayerDeckArchetype.NEON_HALO_DECK -> {
                            SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(24.dp), shadowElevation = 5.dp) {
                                Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(title, color = palette.ink, fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(artist, color = palette.mutedInk, fontSize = 13.sp, maxLines = 1)
                                    SunpopSparkBadge(label = sparkBadge, palette = palette)
                                }
                            }
                        }
                        SunpopPlayerDeckArchetype.SHERBET_STAGE -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(title, color = palette.ink, fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(artist, color = palette.mutedInk, fontSize = 13.sp, maxLines = 1)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IconButton(onClick = onOpenAudioLab) { Icon(Icons.Rounded.Tune, contentDescription = "Audio Lab", tint = palette.ctaFill) }
                                    IconButton(onClick = onOpenLyrics) { Icon(Icons.Rounded.FavoriteBorder, contentDescription = "Like", tint = palette.ink) }
                                }
                            }
                        }
                        else -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (deck == SunpopPlayerDeckArchetype.CLASSIC_SUNPOP_DECK) {
                                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(palette.glassFill).border(1.dp, palette.rimTop, RoundedCornerShape(999.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                                        Text("NOW SPINNING", color = palette.ctaFill, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                                    }
                                }
                                Text(title, color = palette.ink, fontSize = 21.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                Text(artist, color = palette.mutedInk, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Scrubber & Timestamps
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SunpopWavySeekbar(
                    progress = progress,
                    isPlaying = isPlaying && deck != SunpopPlayerDeckArchetype.MATCHA_CALM && deck != SunpopPlayerDeckArchetype.HONEY_SATIN,
                    onSeek = onSeek,
                    activeColor = palette.ctaFill,
                    secondaryColor = palette.discStops.firstOrNull() ?: palette.accentTertiary
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmt(positionMs), color = palette.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                    if (deck == SunpopPlayerDeckArchetype.DINER_JUKEBOX) {
                        Box(
                            Modifier.clip(RoundedCornerShape(999.dp)).background(palette.sparkLime).clickable {
                                onSpeedChange(if (playbackSpeed < 1.1f) 1.25f else 1.0f)
                            }.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(if (playbackSpeed < 1.1f) "33 RPM" else "45 RPM", color = palette.sparkInk, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    } else {
                        Text(signalSummary.take(24), color = palette.mutedInk, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(fmt(durationMs), color = palette.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }

            // Transport Deck (Chunky pill Play for Fizz Pop Bar / Honey Satin; 5-button symmetrical for Diner Jukebox; Orb for others)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (deck == SunpopPlayerDeckArchetype.DINER_JUKEBOX) {
                    IconButton(onClick = onOpenStylePicker) { Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = palette.mutedInk) }
                }
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(5.dp, CircleShape, ambientColor = palette.floorShadow)
                        .clip(CircleShape)
                        .background(palette.glassFill)
                        .border(1.2.dp, palette.rimTop, CircleShape)
                        .clickable(onClick = onPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = palette.ink, modifier = Modifier.size(28.dp))
                }
                val isWidePill = deck == SunpopPlayerDeckArchetype.FIZZ_POP_BAR || deck == SunpopPlayerDeckArchetype.HONEY_SATIN
                val playerCtaInk = contrastOnColor(palette.ctaFill)
                SunpopToyButton(
                    onClick = onTogglePlay,
                    fillColor = palette.ctaFill,
                    lipColor = palette.ctaLip,
                    shape = if (isWidePill) RoundedCornerShape(999.dp) else CircleShape,
                    lipHeight = 4.dp,
                    shadowElevation = 10.dp,
                    modifier = if (isWidePill) Modifier.width(124.dp).height(62.dp) else Modifier.size(72.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = playerCtaInk,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(5.dp, CircleShape, ambientColor = palette.floorShadow)
                        .clip(CircleShape)
                        .background(palette.glassFill)
                        .border(1.2.dp, palette.rimTop, CircleShape)
                        .clickable(onClick = onNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = palette.ink, modifier = Modifier.size(28.dp))
                }
                if (deck == SunpopPlayerDeckArchetype.DINER_JUKEBOX) {
                    IconButton(onClick = onOpenAudioLab) { Icon(Icons.Rounded.Repeat, contentDescription = "Repeat", tint = palette.mutedInk) }
                }
            }

            // Bottom Quick Action Bar (Audio Lab · Sing Karaoke · Lyrics) — all Mario-bouncy!
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .shadow(4.dp, RoundedCornerShape(999.dp), ambientColor = palette.floorShadow)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.glassFill)
                        .border(1.dp, palette.rimBottom, RoundedCornerShape(999.dp))
                        .sunpopBounceClick(onOpenAudioLab)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = "Audio Lab", tint = palette.ctaFill, modifier = Modifier.size(16.dp))
                        Text("Audio", color = palette.ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
                Box(
                    Modifier
                        .weight(1.1f)
                        .shadow(6.dp, RoundedCornerShape(999.dp), ambientColor = palette.ctaFill.copy(alpha = 0.45f))
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.sparkLime)
                        .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                        .sunpopBounceClick(onOpenSing)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Sing Mode", tint = palette.sparkInk, modifier = Modifier.size(16.dp))
                        Text("Sing", color = palette.sparkInk, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .shadow(4.dp, RoundedCornerShape(999.dp), ambientColor = palette.floorShadow)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.glassFill)
                        .border(1.dp, palette.rimBottom, RoundedCornerShape(999.dp))
                        .sunpopBounceClick(onOpenLyrics)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = "Lyrics", tint = palette.ctaFill, modifier = Modifier.size(16.dp))
                        Text("Lyrics", color = palette.ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
            }
        }
    }
}
