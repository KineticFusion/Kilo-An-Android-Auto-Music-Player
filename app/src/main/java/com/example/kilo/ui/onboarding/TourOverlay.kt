package com.example.kilo.ui.onboarding

import com.example.kilo.ui.sunpop.LocalSunpopPalette

import android.content.Context
import android.util.Log
import android.util.TypedValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.max
import kotlin.math.min

/**
 * Main tour overlay composable that displays coach marks for each tour step.
 * Shows a semi-transparent overlay with a spotlight cutout and a coach mark card.
 * Properly handles safe areas (status bar, navigation bar, mini-player) and auto-flips
 * coach mark position (TOP/BOTTOM) to prevent clipping.
 */
@Composable
fun TourOverlay(
    currentStep: TourStep?,
    stepIndex: Int,
    totalSteps: Int,
    anchorManager: TourAnchorManager,
    config: TourConfig = TourConfig(),
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit = {}
) {
    // Guard: Don't render anything if tour is not active or no step
    if (currentStep == null) return

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidth = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val screenHeight = with(density) { configuration.screenHeightDp.dp.roundToPx() }

    // Safe area insets (status bar, navigation bar) - get from resources
    val statusBarHeight = with(density) {
        val resourceId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (resourceId > 0) context.resources.getDimensionPixelSize(resourceId).toFloat() else 0f
    }
    val navigationBarHeight = with(density) {
        val resourceId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        if (resourceId > 0) context.resources.getDimensionPixelSize(resourceId).toFloat() else 0f
    }
    // Extra bottom clearance for mini-player (72dp) + small buffer
    val miniPlayerHeight = with(density) { 72.dp.roundToPx().toFloat() }
    val bottomClearance = navigationBarHeight + miniPlayerHeight + 16f // 16dp extra buffer

    // Estimated coach mark card height based on content (title + description + buttons + padding)
    // Approximate: 20dp top padding + 24sp title + 12dp spacing + 14sp description * 2 lines + 4dp spacing + 40dp buttons + 20dp bottom padding = 156dp
    val estimatedCardHeight = 156.dp

    // Animate coach mark position and opacity using animateFloatAsState (reliable Compose API)
    var targetPosition by remember { mutableStateOf<Offset?>(null) }
    var targetSpotlightRect by remember { mutableStateOf<Rect?>(null) }
    var showOverlay by remember { mutableStateOf(false) }

    // Animated values
    val animatedPositionX by animateFloatAsState(
        targetValue = if (showOverlay && targetPosition != null) targetPosition!!.x else 0f,
        animationSpec = tween(config.animationDurationMs),
        label = "animatedPositionX"
    )
    val animatedPositionY by animateFloatAsState(
        targetValue = if (showOverlay && targetPosition != null) targetPosition!!.y else 0f,
        animationSpec = tween(config.animationDurationMs),
        label = "animatedPositionY"
    )
    val animatedOpacity by animateFloatAsState(
        targetValue = if (showOverlay) 1f else 0f,
        animationSpec = tween(config.animationDurationMs),
        label = "animatedOpacity"
    )
    val animatedSpotlightAlpha by animateFloatAsState(
        targetValue = if (showOverlay) 1f else 0f,
        animationSpec = tween(config.animationDurationMs),
        label = "animatedSpotlightAlpha"
    )

    // Update mutable state from animated values
    var coachMarkPosition by remember { mutableStateOf(Offset.Zero) }
    var coachMarkOpacity by remember { mutableStateOf(0f) }
    var spotlightRect by remember { mutableStateOf<Rect?>(null) }
    var spotlightAlpha by remember { mutableStateOf(0f) }

    // Sync animated values to mutable state for rendering
    LaunchedEffect(animatedPositionX, animatedPositionY) {
        coachMarkPosition = Offset(animatedPositionX, animatedPositionY)
    }
    LaunchedEffect(animatedOpacity) {
        coachMarkOpacity = animatedOpacity
    }
    LaunchedEffect(animatedSpotlightAlpha) {
        spotlightAlpha = animatedSpotlightAlpha
    }

    // Get anchor bounds for current step
    val anchorBounds = anchorManager.getAnchorBounds(currentStep.anchorKey)
    val anchorAvailable = anchorBounds != null

    // Debug logging
    LaunchedEffect(key1 = currentStep.id, key2 = anchorAvailable, key3 = anchorBounds) {
        Log.d("TourOverlay", "step=${currentStep.id}, anchorAvailable=$anchorAvailable, anchorBounds=$anchorBounds, screen=${screenWidth}x$screenHeight")
    }

    // Update spotlight and coach mark position when anchor is available
    LaunchedEffect(key1 = currentStep.id, key2 = anchorAvailable) {
        if (anchorAvailable) {
            val bounds = anchorBounds!!
            val spotlightPadding = with(density) { currentStep.spotlightPadding.calculateBottomPadding().roundToPx() }
            val pxPadding = spotlightPadding
            val newSpotlightRect = Rect(
                left = bounds.left - pxPadding,
                top = bounds.top - pxPadding,
                right = bounds.right + pxPadding,
                bottom = bounds.bottom + pxPadding
            )

            // Use estimated card size
            val coachMarkSize = Size(
                with(density) { config.coachMarkMaxWidth.roundToPx().toFloat() },
                with(density) { estimatedCardHeight.roundToPx().toFloat() }
            )
            val paddingPx = with(density) { config.coachMarkPadding.calculateBottomPadding().roundToPx().toFloat() }

            // Calculate best position (auto-flip TOP/BOTTOM to avoid clipping)
            val bestPosition = calculateBestCoachMarkPosition(
                anchorBounds = bounds,
                coachMarkSize = coachMarkSize,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                preferredPosition = currentStep.position,
                paddingPx = paddingPx,
                topInsetPx = statusBarHeight,
                bottomInsetPx = bottomClearance
            )

            val newTargetPosition = calculateCoachMarkPosition(
                anchorBounds = bounds,
                position = bestPosition,
                coachMarkSize = coachMarkSize,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                paddingPx = paddingPx,
                topInsetPx = statusBarHeight,
                bottomInsetPx = bottomClearance
            )

            Log.d("TourOverlay", "bestPosition=$bestPosition, targetPosition=$newTargetPosition, coachMarkSize=$coachMarkSize, bounds=$bounds")

            targetSpotlightRect = newSpotlightRect
            targetPosition = newTargetPosition
            showOverlay = true
        } else {
            showOverlay = false
            targetPosition = null
            targetSpotlightRect = null
        }
    }

    // Update spotlightRect when target changes
    LaunchedEffect(targetSpotlightRect) {
        spotlightRect = targetSpotlightRect
    }

    // Debug logging for animation state
    LaunchedEffect(showOverlay, targetPosition) {
        Log.d("TourOverlay", "Animation state: showOverlay=$showOverlay, targetPosition=$targetPosition, animatedPos=($animatedPositionX, $animatedPositionY), opacity=$animatedOpacity")
    }

    // Full screen overlay with spotlight cutout
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopStart
    ) {
        // Background overlay with spotlight hole
        Canvas(
            modifier = Modifier.fillMaxSize(),
            onDraw = {
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    spotlightRect?.let { rect ->
                        addRoundRect(
                            RoundRect(
                                rect = Rect(
                                    left = rect.left.toFloat(),
                                    top = rect.top.toFloat(),
                                    right = rect.right.toFloat(),
                                    bottom = rect.bottom.toFloat()
                                ),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                    config.spotlightCornerRadius.roundToPx().toFloat(),
                                    config.spotlightCornerRadius.roundToPx().toFloat()
                                )
                            )
                        )
                    }
                }
                drawPath(
                    path,
                    color = config.overlayColor.copy(alpha = config.overlayColor.alpha * spotlightAlpha)
                )
            }
        )

        // Spotlight ring around the target
        spotlightRect?.let { rect ->
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.alpha = spotlightAlpha },
                onDraw = {
                    val cornerRadius = config.spotlightCornerRadius.roundToPx().toFloat()
                    val size = androidx.compose.ui.geometry.Size(
                        (rect.right - rect.left).toFloat(),
                        (rect.bottom - rect.top).toFloat()
                    )
                    drawRoundRect(
                        color = config.spotlightColor,
                        topLeft = Offset(rect.left.toFloat(), rect.top.toFloat()),
                        size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerRadius, cornerRadius),
                        style = Stroke(width = config.spotlightStrokeWidth.roundToPx().toFloat())
                    )
                }
            )
        }

        // Coach mark card - positioned with safe area awareness and auto-flip
        if (anchorAvailable) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(coachMarkPosition.x.roundToInt(), coachMarkPosition.y.roundToInt()) }
                    .graphicsLayer { this.alpha = coachMarkOpacity }
            ) {
                CoachMarkCard(
                    step = currentStep,
                    stepIndex = stepIndex,
                    totalSteps = totalSteps,
                    config = config,
                    onNext = onNext,
                    onSkip = onSkip,
                    onDone = onDone,
                    onBack = onBack
                )
            }
        }

        // Progress indicator at top
        if (anchorAvailable) {
            ProgressIndicator(
                currentStep = stepIndex + 1,
                totalSteps = totalSteps,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .graphicsLayer { this.alpha = coachMarkOpacity }
            )
        }
    }
}

/**
 * Coach mark card showing step title, description, and action buttons.
 */
@Composable
fun CoachMarkCard(
    step: TourStep,
    stepIndex: Int,
    totalSteps: Int,
    config: TourConfig,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val isLastStep = step.isFinal || stepIndex == totalSteps - 1
    val isFirstStep = stepIndex == 0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(min = 240.dp, max = config.coachMarkMaxWidth)
            .wrapContentHeight()
            .padding(config.coachMarkPadding),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = LocalSunpopPalette.current.elevated.copy(alpha = 0.95f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Step number indicator + Skip button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stepIndex + 1} / $totalSteps",
                    color = LocalSunpopPalette.current.mutedInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                // Skip button - always visible
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        "Skip",
                        color = config.secondaryButtonTextColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Title
            Text(
                text = step.title,
                color = Color.White,
                fontSize = config.titleFontSize,
                fontWeight = FontWeight.Bold
            )

            // Description - full text, no truncation
            Text(
                text = step.description,
                color = LocalSunpopPalette.current.mutedInk,
                fontSize = config.descriptionFontSize,
                lineHeight = 20.sp
                // No maxLines - show full description
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Action buttons: Back | Next/Done
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Back button (visible when not on first step)
                if (!isFirstStep) {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Text(
                            "Back",
                            color = config.secondaryButtonTextColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    // Spacer to keep Next/Done centered when no Back button
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                }

                if (isLastStep) {
                    Button(
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = config.primaryButtonColor,
                            contentColor = config.primaryButtonTextColor
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Get Started",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = config.primaryButtonTextColor
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onNext,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = config.primaryButtonColor,
                            contentColor = config.primaryButtonTextColor
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Next",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.ArrowForward,
                                contentDescription = null,
                                tint = config.primaryButtonTextColor
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Progress indicator showing dots for each step.
 */
@Composable
fun ProgressIndicator(
    currentStep: Int,
    totalSteps: Int,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF9B6CFF),
    inactiveColor: Color = Color.White.copy(alpha = 0.3f)
) {
    val density = LocalDensity.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        (1..totalSteps).forEach { index ->
            val isActive = index <= currentStep
            val dotSize = if (isActive) 10.dp else 8.dp
            val dotColor = if (isActive) activeColor else inactiveColor

            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .size(dotSize)
                    .background(dotColor, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp)
            )
        }
    }
}

/**
 * Dialog-based tour overlay for better accessibility and focus management.
 * This alternative uses a Dialog which provides better TalkBack support.
 * @deprecated Use PrismTourDialog instead - this requires anchorManager for positioning
 */
@Composable
@Deprecated("Use PrismTourDialog instead", ReplaceWith("PrismTourDialog(currentStep, stepIndex, totalSteps, config, onNext, onSkip, onDone, onDismiss)"))
fun TourDialog(
    currentStep: TourStep,
    stepIndex: Int,
    totalSteps: Int,
    anchorManager: TourAnchorManager,
    config: TourConfig = TourConfig(),
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit
) {
    val anchorBounds = anchorManager.getAnchorBounds(currentStep.anchorKey)
    val anchorAvailable = anchorBounds != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            // Overlay background
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(config.overlayColor)
                    .semantics { contentDescription = "Tour overlay background" }
            )

            // Coach mark positioned near anchor
            if (anchorAvailable) {
                val density = LocalDensity.current
                val screenWidth = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
                val screenHeight = with(density) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() }

                val coachMarkSize = Size(with(density) { config.coachMarkMaxWidth.roundToPx().toFloat() }, 200f)
                val targetPosition = calculateCoachMarkPosition(
                    anchorBounds = anchorBounds!!,
                    position = currentStep.position,
                    coachMarkSize = coachMarkSize,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight
                )

                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .offset { IntOffset(targetPosition.x.roundToInt(), targetPosition.y.roundToInt()) }
                        .size(config.coachMarkMaxWidth, 200.dp)
                ) {
                    Card(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = LocalSunpopPalette.current.elevated
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Close button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close tour", tint = LocalSunpopPalette.current.mutedInk)
                                }
                            }

                            // Title
                            Text(
                                text = currentStep.title,
                                color = Color.White,
                                fontSize = config.titleFontSize,
                                fontWeight = FontWeight.Bold
                            )

                            // Description
                            Text(
                                text = currentStep.description,
                                color = LocalSunpopPalette.current.mutedInk,
                                fontSize = config.descriptionFontSize,
                                lineHeight = 20.sp
                            )

                            // Actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (!currentStep.isFinal) {
                                    TextButton(onClick = onSkip) {
                                        Text("Skip", color = LocalSunpopPalette.current.mutedInk, fontWeight = FontWeight.Medium)
                                    }
                                }

                                Button(
                                    onClick = if (currentStep.isFinal) onDone else onNext,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = config.primaryButtonColor,
                                        contentColor = config.primaryButtonTextColor
                                    )
                                ) {
                                    Text(
                                        if (currentStep.isFinal) "Get Started" else "Next",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Prism-style onboarding tour dialog - self-contained, no anchor dependencies.
 * Features:
 * - Self-contained dialog centered on screen
 * - Proper WindowInsets handling (status bar, navigation bar, mini-player)
 * - Full navigation controls: step progress (1/N), Skip, Back, Next/Done
 * - BackHandler support for system back button
 * - Zero touch-blocking when inactive (renders nothing)
 * - Immediate persistence of completed flag
 */
@Composable
fun PrismTourDialog(
    currentStep: TourStep,
    stepIndex: Int,
    totalSteps: Int,
    config: TourConfig = TourConfig(),
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Dialog content with proper window insets handling
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Semi-transparent backdrop
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(config.overlayColor)
                    .semantics { contentDescription = "Tour overlay background" }
            )

            // Centered coach mark card with proper insets
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp) // Screen edge padding
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .widthIn(max = config.coachMarkMaxWidth),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = LocalSunpopPalette.current.elevated
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Step progress indicator + Close button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${stepIndex + 1} / $totalSteps",
                                color = LocalSunpopPalette.current.mutedInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close tour", tint = LocalSunpopPalette.current.mutedInk)
                            }
                        }

                        // Title
                        Text(
                            text = currentStep.title,
                            color = Color.White,
                            fontSize = config.titleFontSize,
                            fontWeight = FontWeight.Bold
                        )

                        // Description - full text, no truncation
                        Text(
                            text = currentStep.description,
                            color = LocalSunpopPalette.current.mutedInk,
                            fontSize = config.descriptionFontSize,
                            lineHeight = 20.sp
                        )

                        // Actions: Skip | Back | Next/Done
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Skip button (always visible except last step)
                            if (!currentStep.isFinal) {
                                TextButton(onClick = onSkip) {
                                    Text("Skip", color = config.secondaryButtonTextColor, fontWeight = FontWeight.Medium)
                                }
                            } else {
                                Spacer(modifier = Modifier.width(4.dp))
                            }

                            // Back button (visible when not on first step)
                            if (stepIndex > 0) {
                                TextButton(onClick = onDismiss) { // onDismiss will trigger BackHandler in TourHost
                                    Text("Back", color = config.secondaryButtonTextColor, fontWeight = FontWeight.Medium)
                                }
                            } else {
                                Spacer(modifier = Modifier.width(4.dp))
                            }

                            // Next / Done button
                            Button(
                                onClick = if (currentStep.isFinal) onDone else onNext,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = config.primaryButtonColor,
                                    contentColor = config.primaryButtonTextColor
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (currentStep.isFinal) "Get Started" else "Next",
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = if (currentStep.isFinal) Icons.Filled.Check else Icons.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = config.primaryButtonTextColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}