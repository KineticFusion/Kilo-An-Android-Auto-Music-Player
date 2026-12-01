package com.example.kilo.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import com.example.kilo.models.ScreenNav
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import com.example.kilo.ui.design.KiloCorners
import com.example.kilo.ui.design.KiloSpacing
import com.example.kilo.ui.design.LocalKiloDesign
import com.example.kilo.playback.core.PlayerHolder
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Host for the expanded fullscreen player overlay.
 * Similar to YumaPlayer's PlayerOverlayHost - manages the fullscreen player UI
 * with drag-to-dismiss gesture and background blur.
 *
 * @param isVisible Whether the overlay is visible
 * @param onDismiss Callback when user dismisses the overlay
 * @param mediaController Media3 MediaController for playback control
 * @param artworkBitmap Current track artwork
 * @param isPlaying Current playback state
 * @param progress Playback progress (0-1)
 * @param trackTitle Current track title
 * @param trackArtist Current track artist
 * @param trackAlbum Current track album
 * @param duration Total track duration in ms
 * @param position Current playback position in ms
 */
@Composable
fun PlayerOverlayHost(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    mediaController: MediaController,
    artworkBitmap: PixelMap?,
    isPlaying: Boolean,
    progress: Float,
    trackTitle: String,
    trackArtist: String,
    trackAlbum: String = "",
    duration: Long = 0L,
    position: Long = 0L,
    onSingClick: (() -> Unit)? = null
) {
    if (!isVisible) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val design = LocalKiloDesign.current

    // Animated entrance/exit
    val animatedProgress by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.75f, // Spring.DampingRatioMediumBouncy
            stiffness = 1500f // Spring.StiffnessMedium
        ),
        label = "overlayProgress"
    )

    // Drag-to-dismiss state
    var dragOffsetY by remember { mutableStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val dismissThreshold = with(density) { 120.dp.toPx() }

    // Background blur intensity based on progress
    val blurIntensity = animatedProgress

    // Drag gesture for dismiss
    val dragModifier = Modifier
        .pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { isDragging = true },
                onDrag = { change, dragAmount ->
                    change.consume()
                    if (dragAmount.y > 0) { // Only allow downward drag
                        dragOffsetY += dragAmount.y
                    }
                },
                onDragEnd = {
                    isDragging = false
                    if (dragOffsetY > dismissThreshold) {
                        onDismiss()
                    } else {
                        // Spring back
                        dragOffsetY = 0f
                    }
                },
                onDragCancel = {
                    isDragging = false
                    dragOffsetY = 0f
                }
            )
        }
        .fillMaxSize()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Background with frosted glass/blur effect
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f * blurIntensity))
                .then(dragModifier)
        ) {
            // Blur overlay would go here using RenderEffect or AGSL
            // For now using semi-transparent background
        }

        // Main player container
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    this.translationY = dragOffsetY * animatedProgress
                    this.alpha = animatedProgress
                }
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                design.background.copy(alpha = 0.95f),
                                design.surface.copy(alpha = 0.98f)
                            )
                        )
                    )
                    .clip(RoundedCornerShape(KiloCorners.hero))
                    .shadow(24.dp, RoundedCornerShape(KiloCorners.hero))
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(4.dp)
                    ) {
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            drawCircle(
                                color = design.muted.copy(alpha = 0.4f),
                                radius = size.minDimension / 2f,
                                center = Offset(size.width / 2f, size.height / 2f)
                            )
                        }
                    }
                }

                // Artwork
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .padding(horizontal = 32.dp, vertical = 16.dp)
                ) {
                    artworkBitmap?.let { pixelMap ->
                        // TODO: Convert PixelMap to ImageBitmap properly
                        // For now, use a placeholder
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .shadow(16.dp, RoundedCornerShape(16.dp))
                                .background(Color.DarkGray)
                        )
                    }
                }

                // Track info
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = trackTitle,
                        color = design.foreground,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (trackArtist.isNotBlank()) {
                        Text(
                            text = trackArtist,
                            color = design.muted,
                            fontSize = 16.sp,
                            maxLines = 1,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    if (trackAlbum.isNotBlank()) {
                        Text(
                            text = trackAlbum,
                            color = design.muted.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                // Progress bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTime(position),
                            color = design.muted,
                            fontSize = 12.sp
                        )
                        Text(
                            text = formatTime(duration),
                            color = design.muted,
                            fontSize = 12.sp
                        )
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
                    Slider(
                        value = progress,
                        onValueChange = { mediaController.seekTo((duration * it).toLong()) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = design.accent,
                            activeTrackColor = design.accent,
                            inactiveTrackColor = design.muted.copy(alpha = 0.3f)
                        )
                    )
                }

                // Playback controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly
                ) {
                    // Shuffle
                    IconButton(onClick = { mediaController.setShuffleModeEnabled(!mediaController.shuffleModeEnabled) }) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Shuffle",
                            tint = design.muted.copy(alpha = if (mediaController.shuffleModeEnabled) 1f else 0.4f),
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    // Previous
                    IconButton(onClick = { mediaController.seekToPrevious() }) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous",
                            tint = design.foreground,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    // Play/Pause - Large
                    IconButton(
                        onClick = { if (isPlaying) mediaController.pause() else mediaController.play() },
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = design.accent,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    // Next
                    IconButton(onClick = { mediaController.seekToNext() }) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next",
                            tint = design.foreground,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    // Repeat
                    IconButton(onClick = { mediaController.setRepeatMode((mediaController.repeatMode + 1) % 3) }) {
                        val repeatIcon = when (mediaController.repeatMode) {
                            Player.REPEAT_MODE_ALL -> Icons.Filled.Repeat
                            Player.REPEAT_MODE_ONE -> Icons.Filled.RepeatOne
                            else -> Icons.Filled.Repeat
                        }
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = "Repeat",
                            tint = design.muted.copy(alpha = if (mediaController.repeatMode != Player.REPEAT_MODE_OFF) 1f else 0.4f),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Additional controls row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = { /* Queue */ }) {
                        Icon(
                            imageVector = Icons.Filled.QueueMusic,
                            contentDescription = "Queue",
                            tint = design.muted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { /* Lyrics */ }) {
                        Icon(
                            imageVector = Icons.Filled.Lyrics,
                            contentDescription = "Lyrics",
                            tint = design.muted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { /* Cast */ }) {
                        Icon(
                            imageVector = Icons.Filled.CastConnected,
                            contentDescription = "Cast",
                            tint = design.muted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    // Sing / Karaoke button - launches SingScreen with vocal reduction
                    IconButton(
                        onClick = { onSingClick?.invoke() },
                        modifier = Modifier.size(28.dp),
                        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                            containerColor = design.accent.copy(alpha = 0.15f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Sing / Karaoke",
                            tint = design.accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { /* Equalizer */ }) {
                        Icon(
                            imageVector = Icons.Filled.Equalizer,
                            contentDescription = "Equalizer",
                            tint = design.muted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { /* Sleep timer */ }) {
                        Icon(
                            imageVector = Icons.Filled.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = design.muted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Dismiss hint
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        text = "Drag down to close",
                        color = design.muted.copy(alpha = 0.5f),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/**
 * Formats milliseconds to MM:SS or HH:MM:SS
 */
fun formatTime(millis: Long): String {
    if (millis <= 0) return "0:00"
    val hours = millis / 3_600_000
    val minutes = (millis % 3_600_000) / 60_000
    val seconds = (millis % 60_000) / 1000
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}