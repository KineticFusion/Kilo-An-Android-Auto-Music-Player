package com.example.kilo.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Manages anchor positions for tour steps.
 * Uses OnGloballyPositionedModifier to capture layout coordinates of target UI elements.
 */
class TourAnchorManager {
    private val anchors = mutableStateMapOf<TourAnchorKey, Rect>()

    /**
     * Modifier to attach to a composable to register it as a tour anchor.
     * Call this on the target UI element with the appropriate TourAnchorKey.
     */
    fun anchorModifier(key: TourAnchorKey) = androidx.compose.ui.Modifier.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        anchors[key] = Rect(
            left = bounds.left.roundToInt().toFloat(),
            top = bounds.top.roundToInt().toFloat(),
            right = bounds.right.roundToInt().toFloat(),
            bottom = bounds.bottom.roundToInt().toFloat()
        )
    }

    /**
     * Gets the bounds of an anchor in window coordinates.
     * Returns null if the anchor hasn't been laid out yet.
     */
    fun getAnchorBounds(key: TourAnchorKey): Rect? = anchors[key]

    /**
     * Gets the center point of an anchor.
     */
    fun getAnchorCenter(key: TourAnchorKey): Offset? = anchors[key]?.let { rect ->
        Offset(
            x = ((rect.left + rect.right) / 2f).toFloat(),
            y = ((rect.top + rect.bottom) / 2f).toFloat()
        )
    }

    /**
     * Checks if an anchor is available (has been laid out).
     */
    fun isAnchorAvailable(key: TourAnchorKey): Boolean = anchors.contains(key)

    /**
     * Clears all registered anchors.
     */
    fun clear() {
        anchors.clear()
    }

    /**
     * Gets all registered anchor bounds.
     */
    fun getAllAnchors(): Map<TourAnchorKey, Rect> = anchors.toMap()
}

/**
 * Composable to provide TourAnchorManager to the composition tree.
 * Use [LocalTourAnchorManager] to access it in composables.
 */
@Composable
fun ProvideTourAnchorManager(
    manager: TourAnchorManager = remember { TourAnchorManager() },
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalTourAnchorManager provides manager) {
        content()
    }
}

/**
 * CompositionLocal to access TourAnchorManager anywhere in the composition.
 */
private val LocalTourAnchorManager = staticCompositionLocalOf<TourAnchorManager> {
    error("TourAnchorManager not provided. Wrap your content with ProvideTourAnchorManager.")
}

/**
 * Gets the current TourAnchorManager instance.
 */
@Composable
fun rememberTourAnchorManager(): TourAnchorManager = LocalTourAnchorManager.current

/**
 * Modifier extension to easily add tour anchor to any composable.
 */
@Composable
fun androidx.compose.ui.Modifier.tourAnchor(key: TourAnchorKey): androidx.compose.ui.Modifier =
    rememberTourAnchorManager().anchorModifier(key)

/**
 * Extension to get anchor bounds with a default fallback.
 */
fun TourAnchorManager.getBoundsOrDefault(
    key: TourAnchorKey,
    defaultRect: Rect = Rect(0f, 0f, 100f, 100f)
): Rect = getAnchorBounds(key) ?: defaultRect

/**
 * Calculates the coach mark position based on anchor bounds and desired position.
 * Accounts for safe area insets (status bar, navigation bar, mini-player) to prevent clipping.
 */
fun calculateCoachMarkPosition(
    anchorBounds: Rect,
    position: CoachMarkPosition,
    coachMarkSize: Size,
    screenWidth: Int,
    screenHeight: Int,
    paddingPx: Float = 24f,
    topInsetPx: Float = 0f,
    bottomInsetPx: Float = 0f
): Offset {
    val pxPadding = paddingPx
    val anchorCenterX = (anchorBounds.left + anchorBounds.right) / 2f
    val anchorCenterY = (anchorBounds.top + anchorBounds.bottom) / 2f
    val screenWidthF = screenWidth.toFloat()
    val screenHeightF = screenHeight.toFloat()
    val coachMarkWidth = coachMarkSize.width
    val coachMarkHeight = coachMarkSize.height

    // Safe drawing area (excluding system bars and mini-player)
    val safeTop = topInsetPx + pxPadding
    val safeBottom = screenHeightF - bottomInsetPx - pxPadding
    val safeLeft = pxPadding
    val safeRight = screenWidthF - coachMarkWidth - pxPadding

    return when (position) {
        CoachMarkPosition.TOP -> {
            val y = anchorBounds.top - coachMarkHeight - pxPadding
            val x = anchorCenterX - coachMarkWidth / 2f
            Offset(
                x.coerceIn(safeLeft, safeRight),
                y.coerceAtLeast(safeTop)
            )
        }
        CoachMarkPosition.BOTTOM -> {
            val y = anchorBounds.bottom + pxPadding
            val x = anchorCenterX - coachMarkWidth / 2f
            Offset(
                x.coerceIn(safeLeft, safeRight),
                y.coerceAtMost(safeBottom - coachMarkHeight)
            )
        }
        CoachMarkPosition.LEFT -> {
            val x = anchorBounds.left - coachMarkWidth - pxPadding
            val y = anchorCenterY - coachMarkHeight / 2f
            Offset(
                x.coerceAtLeast(safeLeft),
                y.coerceIn(safeTop, safeBottom - coachMarkHeight)
            )
        }
        CoachMarkPosition.RIGHT -> {
            val x = anchorBounds.right + pxPadding
            val y = anchorCenterY - coachMarkHeight / 2f
            Offset(
                x.coerceAtMost(safeRight),
                y.coerceIn(safeTop, safeBottom - coachMarkHeight)
            )
        }
        CoachMarkPosition.CENTER -> {
            Offset(
                (anchorCenterX - coachMarkWidth / 2f).coerceIn(safeLeft, safeRight),
                (anchorCenterY - coachMarkHeight / 2f).coerceIn(safeTop, safeBottom - coachMarkHeight)
            )
        }
    }
}

/**
 * Automatically determines the best position (TOP or BOTTOM) to avoid clipping.
 * Returns the position that keeps the coach mark fully visible within safe area.
 */
fun calculateBestCoachMarkPosition(
    anchorBounds: Rect,
    coachMarkSize: Size,
    screenWidth: Int,
    screenHeight: Int,
    preferredPosition: CoachMarkPosition,
    paddingPx: Float = 24f,
    topInsetPx: Float = 0f,
    bottomInsetPx: Float = 0f
): CoachMarkPosition {
    // If preferred is CENTER, LEFT, RIGHT - use as-is (they center vertically)
    if (preferredPosition !in setOf(CoachMarkPosition.TOP, CoachMarkPosition.BOTTOM)) {
        return preferredPosition
    }

    val screenHeightF = screenHeight.toFloat()
    val coachMarkHeight = coachMarkSize.height
    val anchorCenterY = (anchorBounds.top + anchorBounds.bottom) / 2f
    val safeTop = topInsetPx + paddingPx
    val safeBottom = screenHeightF - bottomInsetPx - paddingPx

    // Calculate space available above and below anchor
    val spaceAbove = anchorBounds.top - safeTop
    val spaceBelow = safeBottom - anchorBounds.bottom

    // Check if preferred position fits
    val preferredFits = when (preferredPosition) {
        CoachMarkPosition.TOP -> spaceAbove >= coachMarkHeight + paddingPx
        CoachMarkPosition.BOTTOM -> spaceBelow >= coachMarkHeight + paddingPx
        else -> true
    }

    if (preferredFits) return preferredPosition

    // Flip to the other position if it fits better
    val otherFits = when (preferredPosition) {
        CoachMarkPosition.TOP -> spaceBelow >= coachMarkHeight + paddingPx
        CoachMarkPosition.BOTTOM -> spaceAbove >= coachMarkHeight + paddingPx
        else -> false
    }

    if (otherFits) {
        return when (preferredPosition) {
            CoachMarkPosition.TOP -> CoachMarkPosition.BOTTOM
            CoachMarkPosition.BOTTOM -> CoachMarkPosition.TOP
            else -> preferredPosition
        }
    }

    // Neither fits perfectly - use the one with more space
    return if (spaceAbove >= spaceBelow) CoachMarkPosition.TOP else CoachMarkPosition.BOTTOM
}

/**
 * Extension to get the spotlight rect for drawing the cutout.
 */
fun TourAnchorManager.getSpotlightRect(key: TourAnchorKey, paddingPx: Float = 12f): Rect? =
    getAnchorBounds(key)?.let { bounds ->
        val pxPadding = paddingPx
        Rect(
            left = bounds.left - pxPadding,
            top = bounds.top - pxPadding,
            right = bounds.right + pxPadding,
            bottom = bounds.bottom + pxPadding
        )
    }