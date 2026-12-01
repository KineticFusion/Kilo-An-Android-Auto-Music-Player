package com.example.kilo.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.spring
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
    val steps: List<TourStepSpec> = listOf(
        TourStepSpec(
            stepNumber = 1,
            targetKey = TourTargetKey.BOTTOM_DOCK,
            switchToTabIndex = 0,
            badge = "WHAT'S NEW IN 3.6.0",
            title = "Streamlined 4-Tab Dock",
            summary = "We replaced the crowded 7-tab bar with four balanced spaces so every core feature is one thumb-tap away.",
            featureBullets = listOf(
                "Home \u00B7 Explore \u00B7 Library \u00B7 You" to "Clean frosted navigation with fast tab switching and zero clutter.",
                "Instant Playback Engine" to "500 ms low-latency startup, URL caching, and 2-track queue pre-buffering.",
                "Smart Shuffle & Auto-Queue" to "Endless RDAMVM radio continuation that keeps matching tracks playing automatically."
            )
        ),
        TourStepSpec(
            stepNumber = 2,
            targetKey = TourTargetKey.TAB_HOME,
            switchToTabIndex = 0,
            badge = "CATEGORY 1 \u00B7 HOME",
            title = "12 Dynamic Personalized Sections",
            summary = "Your Home feed adapts throughout the day and rotates fresh discoveries every time you pull to refresh.",
            featureBullets = listOf(
                "Quick Picks & Jump Back In" to "2\u00D74 instant-play grid plus recently played playlists, albums, and stations.",
                "Daylist & Daily Mixes 1\u20136" to "Time-of-day mixes paired with 75% familiar favorites and 25% fresh discoveries.",
                "Discover Weekly & On Repeat" to "Unheard picks, 30-day top tracks, Repeat Rewind, and artist-radio shelves."
            )
        ),
        TourStepSpec(
            stepNumber = 3,
            targetKey = TourTargetKey.TAB_EXPLORE,
            switchToTabIndex = 1,
            badge = "CATEGORY 2 \u00B7 EXPLORE",
            title = "12 Discovery Hubs & Live Radio",
            summary = "Search faster and jump directly into any mood, genre, or algorithmic station from one unified hub.",
            featureBullets = listOf(
                "12-Hub Quick Jump Grid" to "One-tap access to Radio, Continue Listening, Liked, Playlists, Artists, Downloads, Moods & Genres.",
                "Instant Search & Filter Chips" to "Recent search pills with live All, Songs, Albums, Playlists & Artists scoping.",
                "Swipe Gestures on Every Row" to "Swipe right on any track to Play Next or swipe left to toggle Liked Songs."
            )
        ),
        TourStepSpec(
            stepNumber = 4,
            targetKey = TourTargetKey.TAB_LIBRARY,
            switchToTabIndex = 2,
            badge = "CATEGORY 3 \u00B7 LIBRARY",
            title = "Unified Library & 3-Way Spotify Sync",
            summary = "All your YouTube Music playlists, offline downloads, and imported Spotify collections organized cleanly. Re-login to Spotify in Library if your session expired so playlists and liked songs sync.",
            featureBullets = listOf(
                "Sign In / Re-Login to Spotify" to "Tap Connect Spotify in Library to refresh your session cookie, or paste any Spotify playlist link / Data ZIP.",
                "Prism-Style Track Matcher" to "Smart title, artist, and duration matching with top-3 YouTube Music candidate picker.",
                "Pinned 2\u00D72 Grid & Batch Edit" to "Pin up to 4 favorite playlists at the top, clean duplicates, or multi-select tracks."
            )
        ),
        TourStepSpec(
            stepNumber = 5,
            targetKey = TourTargetKey.MINI_PLAYER_KARAOKE,
            switchToTabIndex = null,
            badge = "SING MODE \u00B7 KARAOKE STUDIO",
            title = "Two-Stage AI + DSP Vocal Isolation",
            summary = "Tap the Mic icon on the mini-player or Now Playing screen to strip vocals from any song in real time.",
            featureBullets = listOf(
                "Zero-Delay DSP + Selectable AI Models" to "Instant Mid-Side vocal cut paired with downloadable MDX-Net Lite, Kara 2, or Studio HQ.",
                "Live Pitch Shift & Mix Presets" to "Adjust -6 to +6 semitones on the fly or switch between Karaoke (0%), Duet (35%), and Original.",
                "Tap-to-Seek & Lyric Cards" to "Tap any synced lyric line to jump there, or long-press lines to share a frosted Lyric Card."
            )
        ),
        TourStepSpec(
            stepNumber = 6,
            targetKey = TourTargetKey.TAB_YOU,
            switchToTabIndex = 3,
            badge = "CATEGORY 4 \u00B7 YOU",
            title = "Music DNA, Customizer & Audio EQ",
            summary = "Track your listening stats and tailor Kilo's look and sound down to the finest detail.",
            featureBullets = listOf(
                "Weekly Listening Recap" to "Live minutes listened, #1 track, and #1 artist with one-tap Top Mix playback.",
                "16 Themes \u00B7 7 Layouts \u00B7 133 Players" to "Customize dock style, startup tab, Sing Mode lyric size, and visual themes.",
                "Smart Audio & Data Saver" to "Per-device EQ profiles, volume normalization, Sleep Timer, and metered data saver."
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

    val steps = KiloFeatureTourCatalog.steps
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
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tourSpotlightRect"
    )

    val hasAnchor = animatedRect != Rect.Zero && animatedRect.width > 0f && animatedRect.height > 0f
    val padPx = with(density) { 12.dp.toPx() }
    val cornerPx = with(density) { 20.dp.toPx() }
    val strokePx = with(density) { 2.dp.toPx() }

    val cutoutTopPx = (animatedRect.top - padPx).coerceAtLeast(0f)
    val cutoutBottomPx = (animatedRect.bottom + padPx).coerceAtLeast(cutoutTopPx)
    val isTargetInBottomHalf = hasAnchor && rootSize.height > 0 && animatedRect.center.y > rootSize.height * 0.5f

    val cardAlignment = when {
        !hasAnchor -> Alignment.Center
        isTargetInBottomHalf -> Alignment.BottomCenter
        else -> Alignment.TopCenter
    }

    val topPadding = if (hasAnchor && !isTargetInBottomHalf) {
        with(density) { cutoutBottomPx.toDp() } + 14.dp
    } else {
        16.dp
    }

    val bottomPadding = if (hasAnchor && isTargetInBottomHalf && rootSize.height > 0) {
        val distanceFromBottom = (rootSize.height - cutoutTopPx).coerceAtLeast(0f)
        with(density) { distanceFromBottom.toDp() } + 14.dp
    } else {
        16.dp
    }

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
                        color = accent,
                        topLeft = Offset(left, top),
                        size = Size(cutoutW, cutoutH),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }

        val cardShape = RoundedCornerShape(24.dp)
        val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)

        Column(
            modifier = Modifier
                .align(cardAlignment)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = topPadding, bottom = bottomPadding)
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .clip(cardShape)
                .background(containerColor)
                .border(1.dp, Color.White.copy(alpha = 0.14f), cardShape)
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
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = currentStep.badge,
                        color = accent,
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
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    TextButton(onClick = onComplete) {
                        Text(
                            text = "Skip",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = currentStep.title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = currentStep.summary,
                    color = Color.White.copy(alpha = 0.78f),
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
                                .background(accent)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = featureTitle,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = featureDesc,
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { if (stepIndex > 0) stepIndex -= 1 },
                    enabled = stepIndex > 0,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (stepIndex > 0) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f)
                    )
                ) {
                    Text(
                        text = "Back",
                        color = if (stepIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
                        fontWeight = FontWeight.SemiBold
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
                        containerColor = accent,
                        contentColor = Color.Black
                    )
                ) {
                    Text(
                        text = if (stepIndex < steps.lastIndex) "Next" else "Start Listening",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
