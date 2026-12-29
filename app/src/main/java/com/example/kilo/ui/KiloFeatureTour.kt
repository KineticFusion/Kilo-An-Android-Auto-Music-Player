package com.example.kilo.ui

import com.example.kilo.ui.sunpop.HomeOrbitPreset
import com.example.kilo.ui.sunpop.InvertedOrbitManager
import com.example.kilo.ui.sunpop.LocalSunpopPalette
import androidx.compose.runtime.collectAsState

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

enum class TourTargetKey {
    BOTTOM_DOCK,
    TAB_HOME,
    TAB_EXPLORE,
    TAB_LIBRARY,
    TAB_YOU,
    MINI_PLAYER_KARAOKE
}

class TourAnchorRegistry {
    val anchors: SnapshotStateMap<TourTargetKey, Rect> = mutableStateMapOf()
}

val LocalTourAnchorRegistry = staticCompositionLocalOf<TourAnchorRegistry?> { null }

fun Modifier.registerTourTarget(
    registry: TourAnchorRegistry?,
    key: TourTargetKey
): Modifier = if (registry == null) {
    this
} else {
    this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            registry.anchors[key] = coordinates.boundsInRoot()
        }
    }
}

data class TourStepSpec(
    val stepNumber: Int,
    val targetKey: TourTargetKey,
    val switchToTabIndex: Int?,
    val badge: String,
    val title: String,
    val summary: String,
    val featureBullets: List<Pair<String, String>>
)

object KiloFeatureTourCatalog {
    fun stepsForLayout(preset: HomeOrbitPreset): List<TourStepSpec> = when (preset) {
        HomeOrbitPreset.INVERTED_ORBIT -> invertedOrbitSteps
        HomeOrbitPreset.CLASSIC_SUNPOP -> classicSunpopSteps
        HomeOrbitPreset.ORIGINAL_KILO -> originalKiloSteps
    }

    val steps: List<TourStepSpec> get() = invertedOrbitSteps

    private val invertedOrbitSteps: List<TourStepSpec> = listOf(
        TourStepSpec(
            stepNumber = 1,
            targetKey = TourTargetKey.BOTTOM_DOCK,
            switchToTabIndex = 0,
            badge = "STEP 1 · INVERTED ORBIT",
            title = "Expandable Spine Rail & 3 Layouts",
            summary = "Jump between Home, Explore, Library & You from the expandable frosted Spine Rail — tap the chevron to collapse it into a slim edge handle anytime.",
            featureBullets = listOf(
                "Inverted Orbit (Default)" to "Thumb-first layout: fanned 01–06 Mixes, Spark Bento, merged Now Spinning deck & bottom Search.",
                "Left / Right Mirroring" to "Tap the rainbow KILO orb at the bottom to flip the rail to Left-Handed mode.",
                "3 App Layouts" to "Switch anytime in You → Appearance between Inverted Orbit, Classic Sunpop, and Original KILO."
            )
        ),
        TourStepSpec(
            stepNumber = 2,
            targetKey = TourTargetKey.TAB_HOME,
            switchToTabIndex = 0,
            badge = "STEP 2 · HOME CEILING & DECK",
            title = "Tools Tray, Spinning Disc & Mix Deck",
            summary = "Everything stays within effortless reach while the ceiling whisper displays your spinning current-track disc and collapsible 2×3 Tools tray.",
            featureBullets = listOf(
                "Collapsible Quick Tools" to "Tap Tools ▸ at the top for Trip Builder, Mix Creator, Share Profile, 15 Themes, Refresh & Settings.",
                "Fanned 01–06 Mix Deck" to "Drag horizontally or tap any gradient-framed Mix card to lift it upright.",
                "Spark (4+1) & Speed Dial" to "Center-eye-level discovery Bento paired with 2×2 thumb-reach tracks and full rotation feed."
            )
        ),
        TourStepSpec(
            stepNumber = 3,
            targetKey = TourTargetKey.MINI_PLAYER_KARAOKE,
            switchToTabIndex = 0,
            badge = "STEP 3 · PLAYER & ⋮ ACTIONS",
            title = "Merged Deck, Three-Dot Menu & Sing",
            summary = "No duplicate MiniPlayer! The pinned Now Spinning stage unfolds directly into your full Sunpop player with the classic ⋮ action menu.",
            featureBullets = listOf(
                "Classic ⋮ Song Menu" to "Tap the three dots on Now Spinning, Up Next rows, or the expanded player for Speed, Save, Download & Upscale.",
                "Bottom Floor Omnibox" to "Rainbow KILO Quick Hub, Search right above the keyboard, and 1-tap lime SPARK radio.",
                "Sing Mode & Sunpop Lyrics" to "Open the full player and tap Sing or Lyrics for real-time vocal isolation and synced lines."
            )
        ),
        TourStepSpec(
            stepNumber = 4,
            targetKey = TourTargetKey.TAB_EXPLORE,
            switchToTabIndex = 1,
            badge = "STEP 4 · EXPLORE",
            title = "12 New Discovery Categories",
            summary = "Browse Night Drive, Workout, Focus Flow, Lo-Fi Chill, Road Trip, Throwbacks, Indie Gems, Bollywood, Hip-Hop, Electronic, Acoustic & Late Night.",
            featureBullets = listOf(
                "Sunpop Category Tiles" to "Color-coded cartridge tiles replace the old top shortcuts for faster genre jumping.",
                "Instant Search Scoping" to "Filter results across All, Songs, Albums, Playlists & Artists."
            )
        ),
        TourStepSpec(
            stepNumber = 5,
            targetKey = TourTargetKey.TAB_LIBRARY,
            switchToTabIndex = 2,
            badge = "STEP 5 · LIBRARY",
            title = "Unified Library & Spotify Sync",
            summary = "Your YouTube Music playlists, offline downloads, and imported Spotify collections all styled in Sunpop.",
            featureBullets = listOf(
                "Sign In / Sync Spotify" to "Refresh your session or import any playlist link / ZIP with smart track matching.",
                "Offline Failover Ready" to "Downloaded FLAC & cached tracks stay playable even when mobile signal drops."
            )
        ),
        TourStepSpec(
            stepNumber = 6,
            targetKey = TourTargetKey.TAB_YOU,
            switchToTabIndex = 3,
            badge = "STEP 6 · YOU & STUDIOS",
            title = "15 Themes, Player Styles & Car Mode",
            summary = "Every page inside You — Appearance, Player Styles, Icon Studio, Equalizer, Playback & Android Auto — now uses full Sunpop styling.",
            featureBullets = listOf(
                "15 Themes + Icon Studio" to "Recolor the whole app and preview all 15 Sunpop steering-wheel EQ app icons.",
                "Sunpop Player Styles" to "Pick theme-matched decks, 5 signature Sunpop styles, or build an 8-layer custom deck.",
                "Bit-Accurate Car Audio" to "Spotify/BitChord clarity by default with optional 24-bit/96kHz upscaling and widescreen Car Mode."
            )
        )
    )

    private val classicSunpopSteps: List<TourStepSpec> = listOf(
        TourStepSpec(
            stepNumber = 1,
            targetKey = TourTargetKey.BOTTOM_DOCK,
            switchToTabIndex = 0,
            badge = "STEP 1 · CLASSIC SUNPOP",
            title = "Sunpop Capsule Dock & 3 Layouts",
            summary = "Navigate Home, Explore, Library & You from the translucent Sunpop bottom capsule dock.",
            featureBullets = listOf(
                "Classic Sunpop (Active)" to "Warm sunlit plaza layout with tilted Hero sticker, 01–06 Mix carousel & floating dock.",
                "Switch Layouts Anytime" to "Go to You → Appearance to jump between Inverted Orbit, Classic Sunpop, and Original KILO."
            )
        ),
        TourStepSpec(
            stepNumber = 2,
            targetKey = TourTargetKey.TAB_HOME,
            switchToTabIndex = 0,
            badge = "STEP 2 · HOME PLAZA",
            title = "Hero Sticker, Mixes & Spark Feed",
            summary = "Your sunlit Home plaza surfaces Mixes, Speed Dial 2×2, Spark (4+1) discovery, and Recently Played.",
            featureBullets = listOf(
                "Pull to Refresh" to "Rotate fresh Spark picks and time-of-day mixes anytime.",
                "15 Theme-Matched Homes" to "Each Sunpop theme shifts colors, card geometry, and layout rhythm."
            )
        ),
        TourStepSpec(
            stepNumber = 3,
            targetKey = TourTargetKey.MINI_PLAYER_KARAOKE,
            switchToTabIndex = 0,
            badge = "STEP 3 · MINI-PLAYER & SING",
            title = "Floating Mini-Player & Lyrics",
            summary = "Tap the floating mini-player to open the full Sunpop deck with ⋮ song actions, Sing Mode & Lyrics.",
            featureBullets = listOf(
                "Sing Mode" to "Real-time AI + DSP vocal isolation with synced Sunpop lyrics.",
                "Three-Dot ⋮ Menu" to "Speed, Save, Offline Download & optional 24-bit FLAC upscaling."
            )
        ),
        TourStepSpec(
            stepNumber = 4,
            targetKey = TourTargetKey.TAB_EXPLORE,
            switchToTabIndex = 1,
            badge = "STEP 4 · EXPLORE",
            title = "12 Discovery Categories",
            summary = "One-tap genre and vibe cartridge tiles plus scoped search across Songs, Albums, Playlists & Artists.",
            featureBullets = listOf(
                "Vibe Categories" to "Night Drive, Workout, Focus Flow, Lo-Fi Chill, Road Trip, Bollywood & more.",
                "Quick Search" to "Filter results cleanly right from the top bar."
            )
        ),
        TourStepSpec(
            stepNumber = 5,
            targetKey = TourTargetKey.TAB_LIBRARY,
            switchToTabIndex = 2,
            badge = "STEP 5 · LIBRARY",
            title = "Library, Downloads & Spotify Sync",
            summary = "Keep YouTube Music playlists, offline FLAC downloads, and Spotify imports unified.",
            featureBullets = listOf(
                "Offline Failover" to "Cached & downloaded songs play seamlessly when signal drops."
            )
        ),
        TourStepSpec(
            stepNumber = 6,
            targetKey = TourTargetKey.TAB_YOU,
            switchToTabIndex = 3,
            badge = "STEP 6 · YOU & STUDIOS",
            title = "15 Themes, Player Styles & Car Mode",
            summary = "Customize themes, 5 signature Sunpop player styles, 15 theme-matched decks, and Android Auto.",
            featureBullets = listOf(
                "Bit-Accurate Car Audio" to "Crystal-clear default output with optional 24-bit/96kHz upscaling."
            )
        )
    )

    private val originalKiloSteps: List<TourStepSpec> = listOf(
        TourStepSpec(
            stepNumber = 1,
            targetKey = TourTargetKey.BOTTOM_DOCK,
            switchToTabIndex = 0,
            badge = "STEP 1 · ORIGINAL KILO",
            title = "Classic KILO Bottom Dock",
            summary = "You're using the classic v3.8.1 KILO Home layout with the floating bottom navigation dock.",
            featureBullets = listOf(
                "Switch Layouts Anytime" to "Visit You → Appearance to try Inverted Orbit or Classic Sunpop."
            )
        ),
        TourStepSpec(
            stepNumber = 2,
            targetKey = TourTargetKey.TAB_HOME,
            switchToTabIndex = 0,
            badge = "STEP 2 · HOME",
            title = "Classic Shelves & Quick Picks",
            summary = "Jump back into recent tracks, personalized mixes, and daily recommendations.",
            featureBullets = listOf(
                "Instant Playback" to "Tap any card or shelf row to play immediately."
            )
        ),
        TourStepSpec(
            stepNumber = 3,
            targetKey = TourTargetKey.MINI_PLAYER_KARAOKE,
            switchToTabIndex = 0,
            badge = "STEP 3 · PLAYER & SING",
            title = "Mini-Player & Karaoke Studio",
            summary = "Open the expanded player for synced lyrics, vocal isolation, and the ⋮ song actions menu.",
            featureBullets = listOf(
                "Audio Lab & EQ" to "10-band Parametric EQ, AutoEQ, crossfade & optional 24-bit upscaling."
            )
        ),
        TourStepSpec(
            stepNumber = 4,
            targetKey = TourTargetKey.TAB_EXPLORE,
            switchToTabIndex = 1,
            badge = "STEP 4 · EXPLORE",
            title = "Search & Discovery Categories",
            summary = "Browse 12 mood/genre categories and search songs, albums, playlists, and artists.",
            featureBullets = listOf(
                "Scoped Results" to "Filter cleanly by media type."
            )
        ),
        TourStepSpec(
            stepNumber = 5,
            targetKey = TourTargetKey.TAB_LIBRARY,
            switchToTabIndex = 2,
            badge = "STEP 5 · LIBRARY",
            title = "Playlists, Offline & Spotify Sync",
            summary = "Manage saved collections, offline downloads, and Spotify imports in one place.",
            featureBullets = listOf(
                "Offline Ready" to "Auto-switch to Downloads if mobile signal drops."
            )
        ),
        TourStepSpec(
            stepNumber = 6,
            targetKey = TourTargetKey.TAB_YOU,
            switchToTabIndex = 3,
            badge = "STEP 6 · YOU & SETTINGS",
            title = "Themes, Layout & Car Audio",
            summary = "Switch between 15 Sunpop themes, layouts, player styles, and Android Auto settings.",
            featureBullets = listOf(
                "Replay Tour" to "The tour automatically adjusts whenever you change layouts."
            )
        )
    )
}

@Composable
fun KiloSpotlightTourOverlay(
    isVisible: Boolean,
    registry: TourAnchorRegistry,
    accent: Color,
    onSelectTab: (Int) -> Unit,
    onComplete: () -> Unit
) {
    if (!isVisible) return

    val activePreset by InvertedOrbitManager.preset.collectAsState()
    val steps = remember(activePreset) { KiloFeatureTourCatalog.stepsForLayout(activePreset) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    LaunchedEffect(isVisible) {
        if (isVisible) {
            stepIndex = 0
        }
    }

    val currentStep = steps[stepIndex.coerceIn(0, steps.lastIndex)]

    LaunchedEffect(isVisible, stepIndex) {
        if (isVisible) {
            currentStep.switchToTabIndex?.let(onSelectTab)
        }
    }

    val rawTargetRect = remember(currentStep.targetKey, registry.anchors.toMap()) {
        val primary = registry.anchors[currentStep.targetKey]
        val resolved = if (primary != null && primary != Rect.Zero && primary.width > 0f && primary.height > 0f) {
            primary
        } else if (currentStep.targetKey == TourTargetKey.MINI_PLAYER_KARAOKE) {
            registry.anchors[TourTargetKey.BOTTOM_DOCK] ?: Rect.Zero
        } else {
            Rect.Zero
        }
        resolved
    }

    val animatedRect by animateRectAsState(
        targetValue = rawTargetRect,
        animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing),
        label = "tourSpotlightRect"
    )

    val hasAnchor = animatedRect != Rect.Zero && animatedRect.width > 0f && animatedRect.height > 0f
    val padPx = with(density) { 12.dp.toPx() }
    val cornerPx = with(density) { 20.dp.toPx() }
    val strokePx = with(density) { 2.dp.toPx() }

    val p = LocalSunpopPalette.current
    val effectiveAccent = p.ctaFill
    val cutoutTopPx = (animatedRect.top - padPx).coerceAtLeast(0f)
    val cutoutBottomPx = (animatedRect.bottom + padPx).coerceAtLeast(cutoutTopPx)
    val isNarrowEdgeTarget = hasAnchor && rootSize.width > 0 && animatedRect.width < rootSize.width * 0.28f
    val isEdgeOnRight = isNarrowEdgeTarget && animatedRect.center.x > rootSize.width * 0.5f
    val isEdgeOnLeft = isNarrowEdgeTarget && animatedRect.center.x <= rootSize.width * 0.5f
    val isTargetInBottomHalf = hasAnchor && !isNarrowEdgeTarget && rootSize.height > 0 && animatedRect.center.y > rootSize.height * 0.5f

    val cardAlignment = when {
        !hasAnchor || isNarrowEdgeTarget -> Alignment.Center
        isTargetInBottomHalf -> Alignment.BottomCenter
        else -> Alignment.TopCenter
    }

    val topPadding = if (hasAnchor && !isNarrowEdgeTarget && !isTargetInBottomHalf) {
        with(density) { cutoutBottomPx.toDp() } + 14.dp
    } else {
        16.dp
    }

    val bottomPadding = if (hasAnchor && !isNarrowEdgeTarget && isTargetInBottomHalf && rootSize.height > 0) {
        val distanceFromBottom = (rootSize.height - cutoutTopPx).coerceAtLeast(0f)
        with(density) { distanceFromBottom.toDp() } + 14.dp
    } else {
        16.dp
    }

    val startPadding = if (isEdgeOnLeft) {
        with(density) { (animatedRect.right + padPx).coerceAtLeast(0f).toDp() } + 12.dp
    } else 18.dp
    val endPadding = if (isEdgeOnRight) {
        with(density) { (rootSize.width - (animatedRect.left - padPx)).coerceAtLeast(0f).toDp() } + 12.dp
    } else 18.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .onSizeChanged { rootSize = it }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.78f))
            if (hasAnchor) {
                val left = (animatedRect.left - padPx).coerceAtLeast(0f)
                val top = (animatedRect.top - padPx).coerceAtLeast(0f)
                val right = (animatedRect.right + padPx).coerceAtMost(size.width)
                val bottom = (animatedRect.bottom + padPx).coerceAtMost(size.height)
                val cutoutW = (right - left).coerceAtLeast(0f)
                val cutoutH = (bottom - top).coerceAtLeast(0f)
                if (cutoutW > 0f && cutoutH > 0f) {
                    drawRoundRect(
                        color = Color.Transparent,
                        topLeft = Offset(left, top),
                        size = Size(cutoutW, cutoutH),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        blendMode = BlendMode.Clear
                    )
                    drawRoundRect(
                        color = effectiveAccent,
                        topLeft = Offset(left, top),
                        size = Size(cutoutW, cutoutH),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }

        val cardShape = RoundedCornerShape(24.dp)
        val containerColor = LocalSunpopPalette.current.elevated

        Column(
            modifier = Modifier
                .align(cardAlignment)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = startPadding, end = endPadding, top = topPadding, bottom = bottomPadding)
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .clip(cardShape)
                .background(containerColor)
                .border(1.dp, LocalSunpopPalette.current.rimBottom, cardShape)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(effectiveAccent.copy(alpha = 0.16f))
                        .border(1.dp, effectiveAccent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = currentStep.badge,
                        color = effectiveAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${stepIndex + 1} / ${steps.size}",
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    TextButton(onClick = onComplete) {
                        Text(
                            text = "Skip",
                            color = LocalSunpopPalette.current.mutedInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = currentStep.title,
                    color = p.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = currentStep.summary,
                    color = LocalSunpopPalette.current.mutedInk,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                currentStep.featureBullets.forEach { (featureTitle, featureDesc) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(effectiveAccent)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = featureTitle,
                                color = LocalSunpopPalette.current.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = featureDesc,
                                color = LocalSunpopPalette.current.mutedInk,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Crisp animated step dots
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                steps.indices.forEach { idx ->
                    val active = idx == stepIndex
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = if (active) 20.dp else 7.dp, height = 7.dp)
                            .clip(CircleShape)
                            .background(if (active) LocalSunpopPalette.current.ctaFill else LocalSunpopPalette.current.mutedInk.copy(alpha = 0.28f))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val p = LocalSunpopPalette.current
                val ctaInk = com.example.kilo.ui.sunpop.contrastOnColor(p.ctaFill)
                OutlinedButton(
                    onClick = { if (stepIndex > 0) stepIndex -= 1 },
                    enabled = stepIndex > 0,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (stepIndex > 0) p.rimBottom else p.mutedInk.copy(alpha = 0.14f)
                    )
                ) {
                    Text(
                        text = "Back",
                        color = if (stepIndex > 0) p.ink else p.mutedInk.copy(alpha = 0.45f),
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        if (stepIndex < steps.lastIndex) {
                            stepIndex += 1
                        } else {
                            onComplete()
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.ctaFill,
                        contentColor = ctaInk
                    )
                ) {
                    Text(
                        text = if (stepIndex < steps.lastIndex) "Next →" else "Start Listening",
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
