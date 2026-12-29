package com.example.kilo.ui.sunpop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.spark.SparkDiscoveryEngine
import com.example.kilo.domain.audio.AudioUpscalerManager

/**
 * KILO v3.9.0 — Renders ALL 15 Official Sunpop Home Layouts driven by the active theme's spec.
 */
@Composable
fun SunpopHomeShowcase(
    activeSong: SongItemClean,
    recentSongs: List<SongItemClean>,
    mixSongs: List<SongItemClean>,
    greetingLabel: String = "",
    palette: SunpopPalette = LocalSunpopPalette.current,
    onPlaySong: (SongItemClean) -> Unit,
    onPlayHero: () -> Unit,
    onOpenLayoutEditor: () -> Unit,
    onOpenAudioLab: () -> Unit,
    onSearchClick: () -> Unit = {},
    onRefreshClick: () -> Unit = {},
    onMoodClick: (String) -> Unit
) {
    val spec = palette.spec
    val sparkBadge by SparkDiscoveryEngine.activeSparkBadge.collectAsState()
    val signalPath by AudioUpscalerManager.signalPath.collectAsState()
    val arch = spec.homeArchetype
    val gap = spec.sectionGapDp.dp
    var searchExpanded by remember { mutableStateOf(false) }

    val heroTitle = activeSong.title.ifBlank { "Sunrise Groove" }
    val allPlayPool = (recentSongs + mixSongs).distinctBy { it.id }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        // 1. HEADER (Variant per theme: Berry Cream collapses search into circle; Matcha Breeze minimal)
        HomeHeaderBar(
            palette = palette,
            greetingLabel = greetingLabel,
            sparkBadge = sparkBadge,
            collapseSearch = arch == SunpopHomeArchetype.PLUSH_EDITORIAL,
            hideRefresh = arch == SunpopHomeArchetype.ZEN_CRATE,
            onSearchIconTap = {
                if (arch == SunpopHomeArchetype.PLUSH_EDITORIAL) searchExpanded = !searchExpanded
                else onSearchClick()
            },
            onRefreshClick = onRefreshClick,
            onOpenLayoutEditor = onOpenLayoutEditor
        )

        // 2. SEARCH BAR (collapsible on Berry Cream)
        if (arch == SunpopHomeArchetype.PLUSH_EDITORIAL) {
            AnimatedVisibility(visible = searchExpanded) {
                HomeSearchPill(palette = palette, onClick = onSearchClick)
            }
        } else {
            HomeSearchPill(palette = palette, onClick = onSearchClick)
        }

        // Divider helper (Banana Split retro dividers)
        @Composable
        fun MaybeDivider() {
            if (spec.showDividers) {
                HorizontalDivider(color = palette.ink.copy(alpha = 0.08f), thickness = 1.dp)
            }
        }

        // 3. DISTINCT 15-THEME SECTION ORDER & GEOMETRY
        when (arch) {
            SunpopHomeArchetype.CLASSIC, SunpopHomeArchetype.TWILIGHT_MIRROR -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 1f, captionAbove = false, archTop = false, tapeCaption = false, onPlayHero = onPlayHero)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.SQUARE, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = false, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkBentoLeftBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.ACTION_FIRST_SPLIT -> {
                HeroSplitHorizontalCard(activeSong, heroTitle, palette, showWaveform = false, onPlayHero = onPlayHero)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.PORTRAIT_3_4, onPlaySong = onPlaySong)
                SpeedDialSingleRow(recentSongs, palette, onPlaySong = onPlaySong)
                SparkBentoRightBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.PLUSH_EDITORIAL -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 0.72f, captionAbove = false, archTop = false, tapeCaption = false, onPlayHero = onPlayHero)
                MixGrid2x2(mixSongs, palette, onPlaySong = onPlaySong)
                SpeedDialFullStack(recentSongs.take(3), palette, onPlaySong = onPlaySong)
                SparkBannerTopWithChips(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.ZEN_CRATE -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 0.86f, captionAbove = false, archTop = false, tapeCaption = false, onPlayHero = onPlayHero)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = true, onPlaySong = onPlaySong)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.SQUARE, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs.take(2), palette, circularThumbs = false, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkFilmstrip5(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.CARTRIDGE_SHELF_FIRST -> {
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.PORTRAIT_4_5, onPlaySong = onPlaySong)
                HeroSplitHorizontalCard(activeSong, heroTitle, palette, showWaveform = false, onPlayHero = onPlayHero)
                SpeedDialMini3x2(recentSongs, palette, onPlaySong = onPlaySong)
                SparkBentoRightBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.DUAL_FEATURE -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 0.90f, captionAbove = false, archTop = false, tapeCaption = false, onPlayHero = onPlayHero)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.OVERSIZED_DUAL, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = true, largeSquare = false, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = false, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkPanoramicTop(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.GLASS_CHAMBER -> {
                // Hero Glass Chamber: single frosted block wrapping art + disc + caption + Play bar
                SunpopGlassSurface(
                    palette = palette,
                    shape = RoundedCornerShape(28.dp),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 1f, captionAbove = false, archTop = false, tapeCaption = false, onPlayHero = onPlayHero)
                    }
                }
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.SQUARE, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = false, unifiedSheet = true, onPlaySong = onPlaySong)
                SparkBentoLeftBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.LEFT_PEEK_ARCHES -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 0.84f, captionAbove = true, archTop = true, tapeCaption = false, onPlayHero = onPlayHero)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.ARCH_TOP, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = true, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkBentoLeftBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = true, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.DISCOVERY_FIRST -> {
                HeroSplitHorizontalCard(activeSong, heroTitle, palette, showWaveform = true, onPlayHero = onPlayHero)
                SparkBentoLeftBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.PORTRAIT_4_5, onPlaySong = onPlaySong)
                SpeedDialFullStack(recentSongs.take(4), palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.TICKET_COUNTER -> {
                HeroTicketFlanked(activeSong, heroTitle, palette, onPlayHero = onPlayHero, onShuffle = { onMoodClick("Shuffle") }, onBestPart = onOpenAudioLab)
                MaybeDivider()
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.TICKET_HEADER, onPlaySong = onPlaySong)
                MaybeDivider()
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = false, unifiedSheet = false, onPlaySong = onPlaySong)
                MaybeDivider()
                SparkPanoramicTop(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                MaybeDivider()
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.LANDSCAPE_POSTCARD -> {
                HeroPostcardCard(activeSong, heroTitle, palette, onPlayHero = onPlayHero)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.POSTCARD_16_11, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = false, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkBentoRightBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.FLOATING_CLOUD -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 0.78f, captionAbove = false, archTop = false, tapeCaption = false, onPlayHero = onPlayHero)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.SQUARE, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = false, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkBentoLeftBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.COZY_CRATE -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 0.94f, captionAbove = false, archTop = false, tapeCaption = false, onPlayHero = onPlayHero)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = true, onPlaySong = onPlaySong)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.SQUARE, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = false, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkBentoLeftBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong)
            }
            SunpopHomeArchetype.STICKERBOARD -> {
                HeroCenteredBlock(activeSong, heroTitle, palette, playWidthFraction = 1f, captionAbove = false, archTop = false, tapeCaption = true, onPlayHero = onPlayHero)
                MixCarouselRow(mixSongs, palette, style = MixCardStyle.STICKER_TILTED, onPlaySong = onPlaySong)
                SpeedDialGrid2x2(recentSongs, palette, circularThumbs = true, unifiedSheet = false, onPlaySong = onPlaySong)
                SparkBentoLeftBig(mixSongs.ifEmpty { allPlayPool }, palette, onPlaySong = onPlaySong, overlappingTape = true)
                RecentRowStrip(recentSongs, palette, circularThumbs = false, largeSquare = false, onPlaySong = onPlaySong)
            }
        }

        // Compact Signal Path Telemetry Strip at foot of Showcase
        SunpopGlassSurface(
            palette = palette,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().sunpopBounceClick(onClick = onOpenAudioLab)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${spec.number} · ${spec.title.uppercase()}  //  ${spec.playerDeckName.uppercase()}",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = palette.ctaFill,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        signalPath.summary(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Icon(Icons.Rounded.GraphicEq, contentDescription = "Audio Lab", tint = palette.ctaFill, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private enum class MixCardStyle {
    SQUARE, PORTRAIT_3_4, PORTRAIT_4_5, ARCH_TOP, TICKET_HEADER, POSTCARD_16_11, OVERSIZED_DUAL, STICKER_TILTED
}

@Composable
private fun HomeHeaderBar(
    palette: SunpopPalette,
    greetingLabel: String,
    sparkBadge: String,
    collapseSearch: Boolean,
    hideRefresh: Boolean,
    onSearchIconTap: () -> Unit,
    onRefreshClick: () -> Unit,
    onOpenLayoutEditor: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            SunpopSpinningGlyph(palette = palette, size = 28.dp)
            Column {
                Text("KILO", fontSize = 22.sp, fontWeight = FontWeight.Black, color = palette.ink, letterSpacing = 1.4.sp)
                if (greetingLabel.isNotBlank()) {
                    Text(greetingLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.mutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SunpopSparkBadge(label = sparkBadge, palette = palette)
            if (collapseSearch) {
                SmallCircleIcon(Icons.Rounded.Search, "Search", palette, onSearchIconTap)
            }
            if (!hideRefresh) {
                SmallCircleIcon(Icons.Rounded.Refresh, "Refresh", palette, onRefreshClick)
            } else {
                SmallCircleIcon(Icons.Rounded.MoreVert, "More", palette, onRefreshClick)
            }
            SmallCircleIcon(Icons.Rounded.Edit, "Layout", palette, onOpenLayoutEditor)
        }
    }
}

@Composable
private fun SmallCircleIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, palette: SunpopPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .shadow(3.dp, CircleShape, ambientColor = palette.floorShadow)
            .clip(CircleShape)
            .background(palette.glassFill)
            .border(1.dp, palette.rimTop, CircleShape)
            .sunpopBounceClick(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = palette.ink, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun HomeSearchPill(palette: SunpopPalette, onClick: () -> Unit) {
    SunpopGlassSurface(
        palette = palette,
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().sunpopBounceClick(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = palette.ctaFill, modifier = Modifier.size(18.dp))
            Text("Search songs, artists, lyrics...", color = palette.mutedInk, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NowSpinningCaption(title: String, palette: SunpopPalette, tapeStyle: Boolean = false) {
    val rot = if (tapeStyle) -1.5f else 0f
    Box(
        modifier = Modifier
            .graphicsLayer { rotationZ = rot }
            .clip(RoundedCornerShape(if (tapeStyle) 6.dp else 999.dp))
            .background(if (tapeStyle) palette.sparkLime else palette.glassFill)
            .border(1.dp, if (tapeStyle) palette.ink.copy(alpha = 0.2f) else palette.rimTop, RoundedCornerShape(if (tapeStyle) 6.dp else 999.dp))
            .padding(horizontal = 14.dp, vertical = 5.dp)
    ) {
        Text(
            text = "NOW SPINNING · ${title.uppercase()}",
            color = if (tapeStyle) palette.sparkInk else palette.ink,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HeroCenteredBlock(
    song: SongItemClean,
    title: String,
    palette: SunpopPalette,
    playWidthFraction: Float,
    captionAbove: Boolean,
    archTop: Boolean,
    tapeCaption: Boolean,
    onPlayHero: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (captionAbove) NowSpinningCaption(title, palette, tapeStyle = tapeCaption)
        SunpopStickerCover(
            imageUrl = song.coverUrl,
            contentDescription = title,
            size = if (palette.id == SunpopThemeId.HONEY_OAT) 136.dp else 156.dp,
            palette = palette,
            showPeekingDisc = true,
            archTop = archTop,
            modifier = Modifier.marioPop(idleBob = true, bobAmplitudeDp = 3.5f, bobDurationMs = 2400).movablePopTile(snapBack = true),
            onClick = onPlayHero
        )
        if (!captionAbove) NowSpinningCaption(title, palette, tapeStyle = tapeCaption)
        val ctaInk = contrastOnColor(palette.ctaFill)
        SunpopToyButton(
            onClick = onPlayHero,
            fillColor = palette.ctaFill,
            lipColor = palette.ctaLip,
            lipHeight = if (palette.id == SunpopThemeId.MATCHA_BREEZE) 2.dp else 4.dp,
            modifier = Modifier.fillMaxWidth(playWidthFraction).height(46.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ctaInk, modifier = Modifier.size(22.dp))
                Text("Play", color = ctaInk, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun HeroSplitHorizontalCard(song: SongItemClean, title: String, palette: SunpopPalette, showWaveform: Boolean, onPlayHero: () -> Unit) {
    SunpopGlassSurface(
        palette = palette,
        shape = RoundedCornerShape(palette.spec.cardRadiusDp.dp),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SunpopStickerCover(
                imageUrl = song.coverUrl,
                contentDescription = title,
                size = 96.dp,
                palette = palette,
                showPeekingDisc = true,
                onClick = onPlayHero
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("NOW SPINNING", color = palette.ctaFill, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                Text(title, color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (showWaveform) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(8, 14, 10, 18, 12, 16, 9, 13).forEach { h ->
                            Box(Modifier.width(3.dp).height(h.dp).clip(CircleShape).background(palette.ctaFill.copy(alpha = 0.72f)))
                        }
                    }
                }
                SunpopToyButton(
                    onClick = onPlayHero,
                    fillColor = palette.ctaFill,
                    lipColor = palette.ctaLip,
                    lipHeight = 3.dp,
                    modifier = Modifier.fillMaxWidth(0.75f).height(38.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Play", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroTicketFlanked(song: SongItemClean, title: String, palette: SunpopPalette, onPlayHero: () -> Unit, onShuffle: () -> Unit, onBestPart: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            MiniPillChip(Icons.Rounded.Shuffle, "Shuffle", palette, onShuffle)
            SunpopStickerCover(imageUrl = song.coverUrl, contentDescription = title, size = 134.dp, palette = palette, showPeekingDisc = true, onClick = onPlayHero)
            MiniPillChip(Icons.Rounded.AutoAwesome, "Best", palette, onBestPart)
        }
        NowSpinningCaption(title, palette)
        SunpopToyButton(onClick = onPlayHero, fillColor = palette.ctaFill, lipColor = palette.ctaLip, modifier = Modifier.fillMaxWidth(0.92f).height(46.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                Text("Play Now", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun MiniPillChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, palette: SunpopPalette, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.glassFill)
            .border(1.dp, palette.rimBottom, RoundedCornerShape(16.dp))
            .sunpopBounceClick(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = palette.ctaFill, modifier = Modifier.size(18.dp))
        Text(label, color = palette.ink, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun HeroPostcardCard(song: SongItemClean, title: String, palette: SunpopPalette, onPlayHero: () -> Unit) {
    SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(24.dp), shadowElevation = 9.dp, modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SunpopStickerCover(imageUrl = song.coverUrl, contentDescription = title, size = 106.dp, palette = palette, showPeekingDisc = true, onClick = onPlayHero)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("POSTCARD // LIVE", color = palette.ctaFill, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                    Text(title, color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(song.artist.ifBlank { "Now Playing" }, color = palette.mutedInk, fontSize = 11.sp, maxLines = 1)
                }
            }
            SunpopToyButton(
                onClick = onPlayHero,
                fillColor = palette.ctaFill,
                lipColor = palette.ctaLip,
                lipHeight = 3.dp,
                modifier = Modifier.align(Alignment.BottomEnd).height(34.dp).width(78.dp)
            ) {
                Text("Play ▶", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, palette: SunpopPalette) {
    Text(text.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = palette.mutedInk, letterSpacing = 0.9.sp)
}

@Composable
private fun MixCarouselRow(songs: List<SongItemClean>, palette: SunpopPalette, style: MixCardStyle, onPlaySong: (SongItemClean) -> Unit) {
    val cards = songs.take(6)
    if (cards.isEmpty()) return
    val spec = palette.spec
    val (w, h) = when (style) {
        MixCardStyle.SQUARE -> 114.dp to 144.dp
        MixCardStyle.PORTRAIT_3_4 -> 112.dp to 156.dp
        MixCardStyle.PORTRAIT_4_5 -> 118.dp to 152.dp
        MixCardStyle.ARCH_TOP -> 116.dp to 150.dp
        MixCardStyle.TICKET_HEADER -> 118.dp to 152.dp
        MixCardStyle.POSTCARD_16_11 -> 170.dp to 122.dp
        MixCardStyle.OVERSIZED_DUAL -> 158.dp to 164.dp
        MixCardStyle.STICKER_TILTED -> 116.dp to 146.dp
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Mixes for you", palette)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            cards.forEachIndexed { idx, s ->
                val frame = palette.mixFrames.getOrElse(idx) { SunpopMixFrame(palette.ctaFill, palette.accentPrimary) }
                val tilt = if (style == MixCardStyle.STICKER_TILTED && palette.config.motionPreset.allowTilt) {
                    listOf(-1.5f, 1.0f, -1.0f, 1.5f, -1.2f, 1.2f)[idx % 6]
                } else 0f
                val cardShape: Shape = when (style) {
                    MixCardStyle.ARCH_TOP -> RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
                    else -> RoundedCornerShape(spec.cardRadiusDp.dp)
                }
                Box(
                    modifier = Modifier
                        .size(width = w, height = h)
                        .graphicsLayer { rotationZ = tilt }
                        .then(
                            if (spec.hardStickerShadow) Modifier
                            else Modifier.shadow(8.dp, cardShape, ambientColor = frame.start.copy(alpha = 0.42f))
                        )
                        .clip(cardShape)
                        .background(Brush.linearGradient(listOf(frame.start, frame.end)))
                        .border(spec.mixFrameDp.dp, Color.White.copy(alpha = if (palette.isDark) 0.25f else 0.78f), cardShape)
                        .sunpopBounceClick { onPlaySong(s) }
                        .padding(if (style == MixCardStyle.TICKET_HEADER) 0.dp else 8.dp)
                ) {
                    if (style == MixCardStyle.TICKET_HEADER) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.18f)).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                Text(String.format("0%d", idx + 1), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                            Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)))
                                Spacer(Modifier.height(4.dp))
                                Text(s.title, color = contrastOnColor(frame.start), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            Box(Modifier.fillMaxWidth().weight(1f)) {
                                AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(if (style == MixCardStyle.ARCH_TOP) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 10.dp, bottomEnd = 10.dp) else RoundedCornerShape(12.dp)))
                                Box(Modifier.align(Alignment.TopStart).padding(4.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                                    Text(String.format("%02d", idx + 1), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(s.title, color = contrastOnColor(frame.start), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MixGrid2x2(songs: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    val cards = songs.take(4)
    if (cards.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Mixes · 01–04", palette)
        cards.chunked(2).forEachIndexed { r, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { c, s ->
                    val idx = r * 2 + c
                    val frame = palette.mixFrames.getOrElse(idx) { SunpopMixFrame(palette.ctaFill, palette.accentPrimary) }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(104.dp)
                            .shadow(7.dp, RoundedCornerShape(palette.spec.cardRadiusDp.dp), ambientColor = frame.start.copy(alpha = 0.35f))
                            .clip(RoundedCornerShape(palette.spec.cardRadiusDp.dp))
                            .background(Brush.linearGradient(listOf(frame.start, frame.end)))
                            .sunpopBounceClick { onPlaySong(s) }
                            .padding(10.dp)
                    ) {
                        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.size(62.dp).clip(RoundedCornerShape(14.dp)).border(2.dp, Color.White, RoundedCornerShape(14.dp)))
                            Column(Modifier.weight(1f)) {
                                Text(String.format("0%d", idx + 1), color = Color.White.copy(alpha = 0.85f), fontSize = 9.sp, fontWeight = FontWeight.Black)
                                Text(s.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialGrid2x2(songs: List<SongItemClean>, palette: SunpopPalette, circularThumbs: Boolean, unifiedSheet: Boolean, onPlaySong: (SongItemClean) -> Unit) {
    val items = songs.take(4)
    if (items.isEmpty()) return
    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { s ->
                        val pillModifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(palette.spec.cardRadiusDp.dp))
                            .then(if (unifiedSheet) Modifier else Modifier.background(palette.glassFill).border(1.dp, if (palette.spec.hardStickerShadow) palette.ink.copy(alpha = 0.18f) else palette.rimBottom, RoundedCornerShape(palette.spec.cardRadiusDp.dp)))
                            .sunpopBounceClick { onPlaySong(s) }
                            .padding(6.dp)
                        Row(modifier = pillModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(if (circularThumbs) CircleShape else RoundedCornerShape(10.dp)))
                            Text(s.title, color = palette.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Speed Dial", palette)
        if (unifiedSheet) {
            SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(22.dp), shadowElevation = 6.dp) {
                Box(Modifier.padding(8.dp)) { content() }
            }
        } else content()
    }
}

@Composable
private fun SpeedDialSingleRow(songs: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    val items = songs.take(6)
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Speed Dial", palette)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { s ->
                SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(999.dp), shadowElevation = 4.dp, modifier = Modifier.sunpopBounceClick { onPlaySong(s) }) {
                    Row(Modifier.padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.size(34.dp).clip(CircleShape))
                        Text(s.title, color = palette.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialFullStack(songs: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    if (songs.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Speed Dial", palette)
        songs.forEach { s ->
            SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(16.dp), shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth().sunpopBounceClick { onPlaySong(s) }) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = palette.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, color = palette.mutedInk, fontSize = 10.sp, maxLines = 1)
                    }
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = palette.ctaFill, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SpeedDialMini3x2(songs: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    val items = songs.take(6)
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Quick Pads", palette)
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s ->
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(palette.glassFill).border(1.dp, palette.rimBottom, RoundedCornerShape(16.dp)).sunpopBounceClick { onPlaySong(s) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
                        Text(s.title, color = palette.ink, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SparkBentoLeftBig(items: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit, overlappingTape: Boolean = false) {
    val list = items.take(3)
    if (list.size < 3) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Spark Discovery", palette)
            SunpopSparkBadge(label = "4+1", palette = palette, modifier = if (overlappingTape) Modifier.graphicsLayer { rotationZ = -4f } else Modifier)
        }
        Row(Modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SparkLeadCard(list[0], palette, Modifier.weight(1.1f).fillMaxSize(), onPlaySong)
            Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                list.drop(1).forEach { s -> SparkMiniStrip(s, palette, Modifier.weight(1f).fillMaxWidth(), onPlaySong) }
            }
        }
    }
}

@Composable
private fun SparkBentoRightBig(items: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    val list = items.take(3)
    if (list.size < 3) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Spark Discovery", palette)
            SunpopSparkBadge(label = "4+1", palette = palette)
        }
        Row(Modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                list.drop(1).forEach { s -> SparkMiniStrip(s, palette, Modifier.weight(1f).fillMaxWidth(), onPlaySong) }
            }
            SparkLeadCard(list[0], palette, Modifier.weight(1.1f).fillMaxSize(), onPlaySong)
        }
    }
}

@Composable
private fun SparkBannerTopWithChips(items: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    val list = items.take(5)
    if (list.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Spark Discovery", palette)
            SunpopSparkBadge(label = "4+1", palette = palette)
        }
        SparkLeadCard(list[0], palette, Modifier.fillMaxWidth().height(92.dp), onPlaySong)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            list.drop(1).forEach { s ->
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(palette.glassFill).border(1.dp, palette.rimBottom, RoundedCornerShape(999.dp)).sunpopBounceClick { onPlaySong(s) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(s.title, color = palette.ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SparkPanoramicTop(items: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    val list = items.take(3)
    if (list.size < 3) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Spark Discovery", palette)
            SunpopSparkBadge(label = "4+1", palette = palette)
        }
        SparkLeadCard(list[0], palette, Modifier.fillMaxWidth().height(98.dp), onPlaySong)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.drop(1).forEach { s -> SparkMiniStrip(s, palette, Modifier.weight(1f).height(58.dp), onPlaySong) }
        }
    }
}

@Composable
private fun SparkFilmstrip5(items: List<SongItemClean>, palette: SunpopPalette, onPlaySong: (SongItemClean) -> Unit) {
    val list = items.take(5)
    if (list.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Spark Filmstrip", palette)
            SunpopSparkBadge(label = "4+1", palette = palette)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEachIndexed { idx, s ->
                val isSpark = idx == list.lastIndex
                Box(
                    Modifier
                        .size(width = 86.dp, height = 108.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.glassFill)
                        .border(if (isSpark) 2.5.dp else 1.dp, if (isSpark) palette.sparkLime else palette.rimBottom, RoundedCornerShape(16.dp))
                        .sunpopBounceClick { onPlaySong(s) }
                        .padding(5.dp)
                ) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
                        Text(if (isSpark) "⚡ ${s.title}" else s.title, color = palette.ink, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SparkLeadCard(s: SongItemClean, palette: SunpopPalette, modifier: Modifier, onPlaySong: (SongItemClean) -> Unit) {
    SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(palette.spec.cardRadiusDp.dp), modifier = modifier.sunpopBounceClick { onPlaySong(s) }) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))))
            Text(s.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
        }
    }
}

@Composable
private fun SparkMiniStrip(s: SongItemClean, palette: SunpopPalette, modifier: Modifier, onPlaySong: (SongItemClean) -> Unit) {
    SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(16.dp), modifier = modifier.sunpopBounceClick { onPlaySong(s) }) {
        Row(Modifier.fillMaxSize().padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)))
            Text(s.title, color = palette.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RecentRowStrip(songs: List<SongItemClean>, palette: SunpopPalette, circularThumbs: Boolean, largeSquare: Boolean, onPlaySong: (SongItemClean) -> Unit) {
    val strip = songs.take(8)
    if (strip.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Recently Played", palette)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            strip.forEach { s ->
                if (largeSquare || circularThumbs) {
                    Column(
                        Modifier.width(if (largeSquare) 96.dp else 74.dp).sunpopBounceClick { onPlaySong(s) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        AsyncImage(
                            model = s.coverUrl,
                            contentDescription = s.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(if (largeSquare) 92.dp else 66.dp)
                                .clip(if (circularThumbs) CircleShape else RoundedCornerShape(16.dp))
                                .border(2.dp, Color.White, if (circularThumbs) CircleShape else RoundedCornerShape(16.dp))
                        )
                        Text(s.title, color = palette.ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(16.dp), shadowElevation = 4.dp, modifier = Modifier.width(204.dp).sunpopBounceClick { onPlaySong(s) }) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            AsyncImage(model = s.coverUrl, contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, color = palette.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.artist, color = palette.mutedInk, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = palette.ctaFill, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
