package com.example.kilo.ui.player

import android.graphics.Rect
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import com.example.kilo.models.ScreenNav
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import com.example.kilo.ui.design.KiloCorners
import com.example.kilo.ui.design.KiloSpacing
import com.example.kilo.ui.design.LocalKiloDesign
import com.example.kilo.playback.core.PlayerHolder
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Floating mini-player bubble that can be dragged around the screen.
 * Expands to fullscreen player on tap.
 *
 * @param miniPlayerState State management for position, drag, and expand/collapse
 * @param mediaController Media3 MediaController for playback control
 * @param onExpand Callback when user taps to expand to fullscreen
 * @param onDismiss Callback when user dismisses the mini-player
 * @param artworkBitmap Current track artwork as PixelMap
 * @param isPlaying Current playback state
 * @param progress Playback progress (0-1)
 * @param trackTitle Current track title
 * @param trackArtist Current track artist
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingMiniPlayer(
    miniPlayerState: MiniPlayerState,
    mediaController: MediaController? = null,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    artworkBitmap: PixelMap?,
    isPlaying: Boolean,
    progress: Float,
    trackTitle: String,
    trackArtist: String,
    modifier: Modifier = Modifier,
    onSingClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val design = LocalKiloDesign.current

    // Convert dp to px
    val bubbleSizePx = with(density) { MiniPlayerAnimations.BUBBLE_SIZE_DP.dp.toPx() }
    val bubbleRadius = bubbleSizePx / 2

    // Animated expand progress
    val expandProgress by animateFloatAsState(
        targetValue = if (miniPlayerState.isExpanded) 1f else 0f,
        animationSpec = if (miniPlayerState.isExpanded)
            MiniPlayerAnimations.expandSpec(false)
        else
            MiniPlayerAnimations.collapseSpec(false),
        label = "expandProgress"
    )

    // Sync expand progress to state
    LaunchedEffect(expandProgress) {
        miniPlayerState.updateExpandProgress(expandProgress)
    }

    // Animated position for smooth transitions
    val animatedX by animateFloatAsState(
        targetValue = miniPlayerState.rawX,
        animationSpec = MiniPlayerAnimations.bubbleSpec(false),
        label = "animatedX"
    )
    val animatedY by animateFloatAsState(
        targetValue = miniPlayerState.rawY,
        animationSpec = MiniPlayerAnimations.bubbleSpec(false),
        label = "animatedY"
    )

    // Drag handling
    val dragModifier = Modifier
        .pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { offset ->
                    miniPlayerState.onDragStart(
                        miniPlayerState.rawX + offset.x,
                        miniPlayerState.rawY + offset.y
                    )
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    val newX = (miniPlayerState.rawX + dragAmount.x).coerceIn(
                        bubbleRadius,
                        miniPlayerState.screenWidth - bubbleRadius
                    )
                    val newY = (miniPlayerState.rawY + dragAmount.y).coerceIn(
                        bubbleRadius,
                        miniPlayerState.screenHeight - bubbleRadius
                    )
                    miniPlayerState.onDragUpdate(newX, newY, dragAmount.x, dragAmount.y)
                },
                onDragEnd = {
                    miniPlayerState.onDragEnd(miniPlayerState.dragVelocityX, miniPlayerState.dragVelocityY)
                },
                onDragCancel = {
                    miniPlayerState.isDragging = false
                    miniPlayerState.snapToNearestEdge()
                }
            )
        }

    // Tap to expand
    val clickModifier = Modifier
        .fillMaxSize()
        .clickable(onClick = {
            if (!miniPlayerState.isDragging && !miniPlayerState.isExpanded) {
                onExpand()
            }
        })

    // Long press to dismiss
    val longPressModifier = Modifier
        .fillMaxSize()
        .combinedClickable(
            onLongClick = { onDismiss() },
            onClick = {}
        )

    // Calculate dynamic properties based on expand progress
    val currentSizePx = bubbleSizePx * (1f + expandProgress * 3f) // Up to 4x
    val currentSizeDp = with(density) { currentSizePx.toDp() }
    val currentCornerRadiusDp = MiniPlayerAnimations.calculateCornerRadius(expandProgress).dp
    val currentElevationDp = MiniPlayerAnimations.calculateElevation(expandProgress, miniPlayerState.isDragging).dp
    val currentCornerRadiusPx = with(density) { currentCornerRadiusDp.toPx() }
    val currentElevationPx = with(density) { currentElevationDp.toPx() }
    val contentAlpha = MiniPlayerAnimations.calculateContentAlpha(expandProgress)
    val artworkScale = MiniPlayerAnimations.calculateArtworkScale(expandProgress)

    // Layout positioning
    Box(
        modifier = modifier
            .size(with(density) { miniPlayerState.screenWidth.toDp() }, with(density) { miniPlayerState.screenHeight.toDp() })
    ) {
        // Floating bubble positioned at animated coordinates
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (animatedX - currentSizePx / 2).roundToInt(),
                        (animatedY - currentSizePx / 2).roundToInt()
                    )
                }
                .size(currentSizeDp, currentSizeDp)
                .then(dragModifier)
                .then(clickModifier)
                .then(longPressModifier)
        ) {
            // Background with blur/frosted glass effect
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(currentCornerRadiusDp))
                    .background(design.surface.copy(alpha = 0.9f))
                    .shadow(currentElevationDp, RoundedCornerShape(currentCornerRadiusDp))
            )

            // Artwork
            artworkBitmap?.let { bitmap ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(currentCornerRadiusDp))
                        .graphicsLayer {
                            scaleX = artworkScale
                            scaleY = artworkScale
                        }
                        .background(Color.DarkGray)
                ) {
                    // TODO: Convert PixelMap to ImageBitmap properly
                    // For now, use a placeholder
                }
            }

            // Play/Pause indicator in center when collapsed
            if (expandProgress < MiniPlayerAnimations.CONTENT_FADE_START) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - expandProgress / MiniPlayerAnimations.CONTENT_FADE_START }
                        .clip(RoundedCornerShape(currentCornerRadiusDp))
                ) {
                    IconButton(
                        onClick = {
                            if (isPlaying) mediaController?.pause() else mediaController?.play()
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(design.accent.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            imageVector = if (isPlaying)
                                androidx.compose.material.icons.Icons.Filled.Pause
                            else
                                androidx.compose.material.icons.Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = design.accent,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            // Progress ring around bubble
            if (expandProgress < 0.5f) {
                ProgressRing(
                    progress = progress,
                    strokeWidth = with(density) { (4f * (1f - expandProgress * 0.5f)).dp.toPx() },
                    color = design.accent,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding((2f * expandProgress).dp)
                        .graphicsLayer { alpha = 1f - expandProgress * 2 }
                )
            }

            // Expanded content (track info, controls)
            if (expandProgress > MiniPlayerAnimations.CONTENT_FADE_START) {
                ExpandedContent(
                    progress = progress,
                    trackTitle = trackTitle,
                    trackArtist = trackArtist,
                    isPlaying = isPlaying,
                    mediaController = mediaController,
                    expandProgress = expandProgress,
                    contentAlpha = contentAlpha,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(currentCornerRadiusDp))
                        .padding(16.dp),
                    onSingClick = onSingClick
                )
            }

            // Drag handle indicator when dragging
            if (miniPlayerState.isDragging) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(24.dp)
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Filled.DragIndicator,
                        contentDescription = "Drag to move",
                        tint = design.muted.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

/**
 * Progress ring drawn around the bubble.
 */
@Composable
fun ProgressRing(
    progress: Float,
    strokeWidth: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) / 2f - strokeWidth / 2f
        val sweepAngle = 360f * progress

        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = sweepAngle,
            useCenter = false,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = Offset(center.x - radius, center.y - radius),
            size = androidx.compose.ui.geometry.Size(2 * radius, 2 * radius)
        )
    }
}

/**
 * Expanded content shown when bubble expands.
 */
@Composable
fun ExpandedContent(
    progress: Float,
    trackTitle: String,
    trackArtist: String,
    isPlaying: Boolean,
    mediaController: MediaController? = null,
    expandProgress: Float,
    contentAlpha: Float,
    modifier: Modifier = Modifier,
    onSingClick: (() -> Unit)? = null
) {
    val design = LocalKiloDesign.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = contentAlpha },
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Artwork (larger in expanded state)
        Box(
            modifier = Modifier
                .size(200.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            // Artwork would be rendered here - using placeholder for now
            Box(Modifier.fillMaxSize().background(design.surface.copy(alpha = 0.3f)))
        }

        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))

        // Track info
        Text(
            text = trackTitle,
            color = design.foreground,
            fontSize = 18.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Text(
            text = trackArtist,
            color = design.muted,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )

        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))

        // Progress bar
        androidx.compose.material3.Slider(
            value = progress,
            onValueChange = { mediaController?.seekTo(((mediaController?.duration ?: 0L) * it).toLong()) },
            modifier = Modifier
                .fillMaxWidth()
                .width(280.dp),
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = design.accent,
                activeTrackColor = design.accent,
                inactiveTrackColor = design.muted.copy(alpha = 0.3f)
            )
        )

        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))

        // Playback controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly
        ) {
            IconButton(onClick = { mediaController?.seekToPrevious() }) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.SkipPrevious,
                    contentDescription = "Previous",
                    tint = design.foreground,
                    modifier = Modifier.size(28.dp)
                )
            }
            IconButton(onClick = { if (isPlaying) mediaController?.pause() else mediaController?.play() }) {
                Icon(
                    imageVector = if (isPlaying)
                        androidx.compose.material.icons.Icons.Filled.Pause
                    else
                        androidx.compose.material.icons.Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = design.accent,
                    modifier = Modifier.size(40.dp)
                )
            }
            IconButton(onClick = { mediaController?.seekToNext() }) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.SkipNext,
                    contentDescription = "Next",
                    tint = design.foreground,
                    modifier = Modifier.size(28.dp)
                )
            }
            // Sing / Karaoke button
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
        }

        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))

        // Close button
        Text(
            text = "Tap outside or drag down to close",
            color = design.muted.copy(alpha = 0.6f),
            fontSize = 12.sp
        )
    }
}

