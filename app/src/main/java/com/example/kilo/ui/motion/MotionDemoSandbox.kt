package com.example.kilo.ui.motion

import com.example.kilo.ui.sunpop.LocalSunpopPalette

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.sin

private data class DemoTrack(
    val title: String,
    val artist: String,
    val c1: Color,
    val c2: Color
)

private val DEMO_TRACKS = listOf(
    DemoTrack("Midnight Prism", "Kilo Synth", Color(0xFF7C3AED), Color(0xFF22D3EE)),
    DemoTrack("Neon Bitchord", "BitChord Audio", Color(0xFF06B6D4), Color(0xFF3B82F6)),
    DemoTrack("Analog Velvet", "Meld Sessions", Color(0xFFF43F5E), Color(0xFFF59E0B)),
    DemoTrack("Zero-G Horizon", "Spatial Lab", Color(0xFF10B981), Color(0xFF14B8A6))
)

/**
 * Interactive Live Motion Demo Sandbox pinned at the top of Motion Studio.
 * Supports Mode 1 (Player & Skip Demo), Mode 2 (List Cascade & Nav Pill Demo),
 * and a Full-Screen Live Preview with floating quick-switcher bar.
 */
@Composable
fun MotionDemoSandbox(
    accent: Color,
    onSelectPreset: (MotionPreset) -> Unit,
    onSelectBundle: (MotionConfigBundle) -> Unit,
    bundles: List<MotionConfigBundle>,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Player & Skip, 1 = Cascade & Nav
    var fullScreenOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LocalSunpopPalette.current.canvas)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Player & Skip", "Cascade & Nav").forEachIndexed { idx, label ->
                    val selected = mode == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) accent.copy(alpha = 0.22f) else LocalSunpopPalette.current.glassFill)
                            .border(1.dp, if (selected) accent else LocalSunpopPalette.current.glassFill, RoundedCornerShape(999.dp))
                            .clickable { mode = idx }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(label, color = if (selected) accent else Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(LocalSunpopPalette.current.glassFill)
                    .clickable { fullScreenOpen = true }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = "Full-Screen Preview", tint = accent, modifier = Modifier.size(14.dp))
                    Text("Full Preview", color = LocalSunpopPalette.current.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (mode == 0) {
            DemoPlayerStage(accent = accent)
        } else {
            DemoCascadeAndNavStage(accent = accent)
        }
    }

    if (fullScreenOpen) {
        FullScreenMotionPreviewDialog(
            accent = accent,
            bundles = bundles,
            onSelectPreset = onSelectPreset,
            onSelectBundle = onSelectBundle,
            onDismiss = { fullScreenOpen = false }
        )
    }
}

@Composable
private fun DemoPlayerStage(accent: Color) {
    val motion = LocalKiloMotion.current
    val haptics = LocalHapticFeedback.current
    var trackIdx by remember { mutableIntStateOf(0) }
    var skipDir by remember { mutableIntStateOf(1) }
    var isPlaying by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0.38f) }
    var expanded by remember { mutableStateOf(true) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val track = DEMO_TRACKS[trackIdx]

    val infinite = rememberInfiniteTransition(label = "demoBeat")
    val beatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "demoBeatPhase"
    )
    val simulatedEnergy = if (isPlaying) 0.35f + 0.65f * abs(sin(beatPhase)) else 0.05f

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            kotlinx.coroutines.delay(50L)
            progress = (progress + 0.004f) % 1f
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(track.c1.copy(alpha = 0.22f), LocalSunpopPalette.current.canvas)))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dy ->
                        if (dy > 18f) expanded = false
                        else if (dy < -18f) expanded = true
                    }
                )
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .pointerInput(trackIdx) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onHorizontalDrag = { _, dx -> dragAccum += dx },
                                onDragCancel = { dragAccum = 0f },
                                onDragEnd = {
                                    if (dragAccum < -60f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        skipDir = 1
                                        trackIdx = (trackIdx + 1) % DEMO_TRACKS.size
                                    } else if (dragAccum > 60f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        skipDir = -1
                                        trackIdx = (trackIdx - 1 + DEMO_TRACKS.size) % DEMO_TRACKS.size
                                    }
                                    dragAccum = 0f
                                }
                            )
                        }
                        .graphicsLayer { translationX = dragAccum * 0.25f }
                ) {
                    ArtworkTransitionContainer(
                        targetState = trackIdx,
                        isPlaying = isPlaying,
                        audioEnergy = simulatedEnergy,
                        direction = skipDir
                    ) { idx ->
                        val t = DEMO_TRACKS[idx]
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(if (motion.preset == MotionPreset.VINYL_TURNTABLE) CircleShape else RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(t.c1, t.c2)))
                                .border(2.dp, LocalSunpopPalette.current.rimBottom, if (motion.preset == MotionPreset.VINYL_TURNTABLE) CircleShape else RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
                        }
                    }
                }
                Text(track.title, color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${track.artist} \u00B7 ${motion.preset.displayName}", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
            }
        }

        KiloSeekBar(
            progress = progress,
            isPlaying = isPlaying,
            accent = accent,
            audioEnergy = simulatedEnergy,
            onSeek = { progress = it }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (expanded) "Swipe cover or tap controls" else "${track.title} (Mini)",
                color = LocalSunpopPalette.current.mutedInk,
                fontSize = 10.sp,
                modifier = Modifier.clickable { expanded = !expanded }
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = {
                        skipDir = -1
                        trackIdx = (trackIdx - 1 + DEMO_TRACKS.size) % DEMO_TRACKS.size
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev", tint = LocalSunpopPalette.current.ink)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable { isPlaying = !isPlaying },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        skipDir = 1
                        trackIdx = (trackIdx + 1) % DEMO_TRACKS.size
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = LocalSunpopPalette.current.ink)
                }
            }
        }
    }
}

@Composable
private fun DemoCascadeAndNavStage(accent: Color) {
    val motion = LocalKiloMotion.current
    var activeTab by remember { mutableIntStateOf(0) }
    var cascadeSeed by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LocalSunpopPalette.current.canvas)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Staggered Cascade Preview", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .clickable { cascadeSeed++ }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                Text("Replay Cascade", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        DEMO_TRACKS.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .kiloCascadeItem(index = index, triggerKey = cascadeSeed)
                    .clip(RoundedCornerShape(10.dp))
                    .background(LocalSunpopPalette.current.glassFill)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.linearGradient(listOf(item.c1, item.c2)))
                )
                Text(item.title, color = LocalSunpopPalette.current.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(item.artist, color = LocalSunpopPalette.current.mutedInk, fontSize = 10.sp)
            }
        }

        // 3-tab mini nav bar demonstrating velocity pill stretch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(LocalSunpopPalette.current.glassFill)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Home", "Explore", "Library").forEachIndexed { idx, label ->
                val selected = activeTab == idx
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 26.dp else 10.dp,
                    animationSpec = tween(motion.durationMs(200)),
                    label = "demoNavPill"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) accent.copy(alpha = 0.24f) else Color.Transparent)
                        .clickable { activeTab = idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, color = if (selected) accent else Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        if (selected) {
                            Spacer(Modifier.height(2.dp))
                            Box(Modifier.width(pillWidth).height(2.dp).clip(RoundedCornerShape(2.dp)).background(accent))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenMotionPreviewDialog(
    accent: Color,
    bundles: List<MotionConfigBundle>,
    onSelectPreset: (MotionPreset) -> Unit,
    onSelectBundle: (MotionConfigBundle) -> Unit,
    onDismiss: () -> Unit
) {
    val motion = LocalKiloMotion.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = LocalSunpopPalette.current.canvas) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("LIVE MOTION PREVIEW", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        Text(motion.preset.displayName, color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = LocalSunpopPalette.current.ink)
                    }
                }

                DemoPlayerStage(accent = accent)
                DemoCascadeAndNavStage(accent = accent)

                // Floating quick-switcher bar for 12 Animations & 8 Bundles
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(bundles, key = { it.id }) { bundle ->
                            val active = motion.activeBundleId == bundle.id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) accent else LocalSunpopPalette.current.glassFill)
                                    .clickable { onSelectBundle(bundle) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(bundle.name, color = if (active) Color.Black else LocalSunpopPalette.current.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(MotionPreset.entries, key = { it.id }) { preset ->
                            val active = motion.preset == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) accent.copy(alpha = 0.25f) else LocalSunpopPalette.current.glassFill)
                                    .border(1.dp, if (active) accent else LocalSunpopPalette.current.glassFill, RoundedCornerShape(999.dp))
                                    .clickable { onSelectPreset(preset) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    preset.displayName,
                                    color = if (active) accent else LocalSunpopPalette.current.ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
