package com.example.kilo.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.kilo.ui.design.LocalKiloDesign
import com.example.kilo.ui.sunpop.LocalSunpopPalette
import kotlin.math.roundToInt

/**
 * BitChord Floating Capsule Mini-Player (PRD Phase 3 & 4).
 *
 * Features:
 * - Detached capsule (12.dp margin, 22.dp radius, 64.dp height)
 * - Bottom progress hairline indicator
 * - Rounded 44.dp artwork
 * - Marquee title & artist
 * - Direct Video, Sing (Mic), Play/Pause, Next action buttons
 * - Horizontal swipe gesture for track skipping
 */
@Composable
fun BitChordMiniPlayer(
    trackTitle: String,
    trackArtist: String,
    artworkUrl: String,
    isPlaying: Boolean,
    progress: Float,
    isVideoMode: Boolean = false,
    onVideoClick: () -> Unit = {},
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onSingClick: () -> Unit,
    onExpandClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalSunpopPalette.current
    val accent = p.ctaFill
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(targetValue = dragOffsetX, label = "swipe_offset")

    val capsuleShape = RoundedCornerShape(24.dp)
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(66.dp)
            .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
            .shadow(12.dp, capsuleShape, ambientColor = p.floorShadow, spotColor = p.floorShadow)
            .clip(capsuleShape)
            .background(p.glassFill)
            .border(1.25.dp, Brush.verticalGradient(listOf(p.rimTop, p.rimBottom)), capsuleShape)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragOffsetX > 120f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPrevClick()
                        } else if (dragOffsetX < -120f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onNextClick()
                        }
                        dragOffsetX = 0f
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-200f, 200f)
                    }
                )
            }
            .clickable(onClick = onExpandClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Artwork
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.elevated)
                    .border(1.5.dp, if (p.isDark) p.cardBorder else Color.White, RoundedCornerShape(14.dp))
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Track info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = trackTitle.ifBlank { "Nothing Playing" },
                    color = p.ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = trackArtist.ifBlank { "Select a song" },
                    color = p.mutedInk,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Quick actions: Video, Sing (Mic), Play/Pause, Next
            IconButton(
                onClick = onVideoClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.VideoLibrary,
                    contentDescription = "Video Mode",
                    tint = if (isVideoMode) accent else p.mutedInk,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onSingClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = "Karaoke Sing",
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onPlayPauseClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = p.ink,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onNextClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next",
                    tint = p.mutedInk,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Bottom progress hairline indicator
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(2.dp)
                .align(Alignment.BottomStart)
                .background(accent)
        )
    }
}
