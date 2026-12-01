package com.example.kilo.ui.player

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * State management for the floating mini-player, inspired by YumaPlayer's MiniPlayerDropState.
 * Handles drag physics, expand/collapse animations, and position persistence.
 */
class MiniPlayerState(
    private val coroutineScope: CoroutineScope
) {
    // Bubble position on screen (normalized 0-1 for persistence across screen sizes)
    var normalizedX by mutableStateOf(0.5f)
    var normalizedY by mutableStateOf(0.85f)

    // Raw pixel position for drag calculations
    var rawX by mutableStateOf(0f)
    var rawY by mutableStateOf(0f)

    // Drag state
    var isDragging by mutableStateOf(false)
    var dragStartX by mutableStateOf(0f)
    var dragStartY by mutableStateOf(0f)
    var dragVelocityX by mutableStateOf(0f)
    var dragVelocityY by mutableStateOf(0f)

    // Expand/collapse state
    var isExpanded by mutableStateOf(false)
    var expandProgress by mutableStateOf(0f) // 0 = collapsed, 1 = expanded
    var targetExpandProgress by mutableStateOf(0f)

    // Screen dimensions for boundary calculations
    var screenWidth by mutableStateOf(1f)
    var screenHeight by mutableStateOf(1f)

    // Bubble size
    val bubbleSize = 72f // dp
    val expandedPlayerHeight = 1f // Full screen

    // Physics constants
    private val SPRING_STIFFNESS = 400f
    private val SPRING_DAMPING = 35f
    private val BOUNDARY_DAMPING = 0.85f
    private val MIN_VELOCITY_THRESHOLD = 50f

    // Edge snapping
    var snapToEdges = true
    private val edgeMargin = 24f // dp

    // Channel for expand/collapse events (using SharedFlow instead of deprecated ConflatedBroadcastChannel)
    private val _expandEvents = MutableSharedFlow<Boolean>(replay = 1)
    val expandEvents: SharedFlow<Boolean> = _expandEvents.asSharedFlow()

    /**
     * Updates screen dimensions and recalculates raw position from normalized.
     */
    fun updateScreenDimensions(width: Float, height: Float) {
        screenWidth = width
        screenHeight = height
        rawX = normalizedX * width
        rawY = normalizedY * height
        clampToBounds()
    }

    /**
     * Starts a drag gesture.
     */
    fun onDragStart(x: Float, y: Float) {
        isDragging = true
        dragStartX = x
        dragStartY = y
        dragVelocityX = 0f
        dragVelocityY = 0f
    }

    /**
     * Updates position during drag.
     */
    fun onDragUpdate(currentX: Float, currentY: Float, deltaX: Float, deltaY: Float) {
        rawX = currentX
        rawY = currentY
        dragVelocityX = deltaX
        dragVelocityY = deltaY
    }

    /**
     * Ends drag with physics-based fling to nearest edge.
     */
    fun onDragEnd(velocityX: Float, velocityY: Float) {
        isDragging = false
        dragVelocityX = velocityX
        dragVelocityY = velocityY

        if (snapToEdges && (abs(velocityX) > MIN_VELOCITY_THRESHOLD || abs(velocityY) > MIN_VELOCITY_THRESHOLD)) {
            flingToEdge(velocityX, velocityY)
        } else if (snapToEdges) {
            snapToNearestEdge()
        }
        persistPosition()
    }

    /**
     * Flings the bubble to the nearest edge based on velocity.
     */
    private fun flingToEdge(velocityX: Float, velocityY: Float) {
        coroutineScope.launch(Dispatchers.Main) {
            var currentX = rawX
            var currentY = rawY
            var currentVX = velocityX
            var currentVY = velocityY
            val timeStep = 0.016f // ~60fps

            while (abs(currentVX) > MIN_VELOCITY_THRESHOLD || abs(currentVY) > MIN_VELOCITY_THRESHOLD) {
                currentX += currentVX * timeStep
                currentY += currentVY * timeStep
                currentVX *= BOUNDARY_DAMPING
                currentVY *= BOUNDARY_DAMPING

                // Check boundaries
                val bubbleRadius = bubbleSize / 2
                if (currentX - bubbleRadius <= edgeMargin) {
                    currentX = bubbleRadius + edgeMargin
                    currentVX = -currentVX * BOUNDARY_DAMPING
                } else if (currentX + bubbleRadius >= screenWidth - edgeMargin) {
                    currentX = screenWidth - bubbleRadius - edgeMargin
                    currentVX = -currentVX * BOUNDARY_DAMPING
                }

                if (currentY - bubbleRadius <= edgeMargin) {
                    currentY = bubbleRadius + edgeMargin
                    currentVY = -currentVY * BOUNDARY_DAMPING
                } else if (currentY + bubbleRadius >= screenHeight - edgeMargin) {
                    currentY = screenHeight - bubbleRadius - edgeMargin
                    currentVY = -currentVY * BOUNDARY_DAMPING
                }

                rawX = currentX
                rawY = currentY
                kotlinx.coroutines.delay(16)
            }

            snapToNearestEdge()
            persistPosition()
        }
    }

    /**
     * Snaps to the nearest screen edge.
     */
    fun snapToNearestEdge() {
        val bubbleRadius = bubbleSize / 2
        val leftDist = rawX - bubbleRadius
        val rightDist = screenWidth - rawX - bubbleRadius
        val topDist = rawY - bubbleRadius
        val bottomDist = screenHeight - rawY - bubbleRadius

        val minHorizontal = min(leftDist, rightDist)
        val minVertical = min(topDist, bottomDist)

        if (minHorizontal < minVertical) {
            // Snap to left or right
            rawX = if (leftDist < rightDist) bubbleRadius + edgeMargin else screenWidth - bubbleRadius - edgeMargin
        } else {
            // Snap to top or bottom
            rawY = if (topDist < bottomDist) bubbleRadius + edgeMargin else screenHeight - bubbleRadius - edgeMargin
        }

        // Clamp the other axis
        rawX = rawX.coerceIn(bubbleRadius + edgeMargin, screenWidth - bubbleRadius - edgeMargin)
        rawY = rawY.coerceIn(bubbleRadius + edgeMargin, screenHeight - bubbleRadius - edgeMargin)

        persistPosition()
    }

    /**
     * Clamps position to screen bounds.
     */
    private fun clampToBounds() {
        val bubbleRadius = bubbleSize / 2
        rawX = rawX.coerceIn(bubbleRadius, screenWidth - bubbleRadius)
        rawY = rawY.coerceIn(bubbleRadius, screenHeight - bubbleRadius)
        normalizedX = rawX / screenWidth
        normalizedY = rawY / screenHeight
    }

    /**
     * Persists the current normalized position.
     */
    private fun persistPosition() {
        normalizedX = rawX / screenWidth
        normalizedY = rawY / screenHeight
    }

    /**
     * Toggles expanded state with animation.
     */
    fun toggleExpanded() {
        targetExpandProgress = if (isExpanded) 0f else 1f
        isExpanded = !isExpanded
        _expandEvents.tryEmit(isExpanded)
    }

    /**
     * Sets expanded state directly.
     */
    @JvmName("setExpandedState")
    fun setExpanded(expanded: Boolean) {
        if (isExpanded != expanded) {
            isExpanded = expanded
            targetExpandProgress = if (expanded) 1f else 0f
            _expandEvents.tryEmit(expanded)
        }
    }

    /**
     * Updates expand progress during animation.
     */
    fun updateExpandProgress(progress: Float) {
        expandProgress = progress.coerceIn(0f, 1f)
    }

    /**
     * Resets to default position (bottom center).
     */
    fun resetToDefault() {
        normalizedX = 0.5f
        normalizedY = 0.85f
        if (screenWidth > 0 && screenHeight > 0) {
            rawX = normalizedX * screenWidth
            rawY = normalizedY * screenHeight
        }
    }
}

/**
 * Factory for creating MiniPlayerState with default coroutine scope.
 */
object MiniPlayerStateFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(coroutineScope: CoroutineScope = kotlinx.coroutines.CoroutineScope(Dispatchers.Main)): MiniPlayerState {
        return MiniPlayerState(coroutineScope)
    }
}