package com.example.kilo.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.kilo.MainActivity
import com.example.kilo.playback.core.PlayerHolder
import com.example.kilo.service.FloatingPlayerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.media3.session.MediaController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

/**
 * Manager for the floating mini-player integration.
 * Handles lifecycle, permission checks, and coordination with MainActivity.
 */
class FloatingPlayerManager(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val mediaController: MediaController,
    private val coroutineScope: CoroutineScope
) {

    private var _isVisible = mutableStateOf(false)
    val isVisible: Boolean
        get() = _isVisible.value

    private var _isExpanded = mutableStateOf(false)
    val isExpanded: Boolean
        get() = _isExpanded.value

    private val miniPlayerState = MiniPlayerState(coroutineScope)

    init {
        observeLifecycle()
    }

    private fun observeLifecycle() {
        lifecycleOwner.lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    // Check if we should show floating player
                    if (shouldShowFloatingPlayer()) {
                        show()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    // Keep floating player visible if enabled
                }
                Lifecycle.Event.ON_DESTROY -> {
                    // Cleanup handled by service
                }
                else -> {
                    // Handle other lifecycle events (ON_CREATE, ON_RESUME, ON_PAUSE, ON_ANY)
                }
            }
        })
    }

    private fun shouldShowFloatingPlayer(): Boolean {
        val prefs = context.getSharedPreferences("kilo_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("showMiniPlayer", true) &&
               mediaController.isPlaying &&
               FloatingPlayerService.hasOverlayPermission(context)
    }

    fun show() {
        if (!_isVisible.value && FloatingPlayerService.hasOverlayPermission(context)) {
            _isVisible.value = true
            FloatingPlayerService.startFloatingPlayer(context)
        }
    }

    fun hide() {
        if (_isVisible.value) {
            _isVisible.value = false
            FloatingPlayerService.stopFloatingPlayer(context)
        }
    }

    fun toggle() {
        if (_isVisible.value) hide() else show()
    }

    fun expand() {
        _isExpanded.value = true
        miniPlayerState.setExpanded(true)
        // Launch fullscreen player activity
        val intent = Intent(context, MainActivity::class.java).apply {
            action = FloatingPlayerService.ACTION_EXPAND
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        context.startActivity(intent)
    }

    fun collapse() {
        _isExpanded.value = false
        miniPlayerState.setExpanded(false)
    }

    fun onDragStart(x: Float, y: Float) {
        miniPlayerState.onDragStart(x, y)
    }

    fun onDragUpdate(x: Float, y: Float, deltaX: Float, deltaY: Float) {
        miniPlayerState.onDragUpdate(x, y, deltaX, deltaY)
    }

    fun onDragEnd(velocityX: Float, velocityY: Float) {
        miniPlayerState.onDragEnd(velocityX, velocityY)
    }

    fun updateScreenDimensions(width: Float, height: Float) {
        miniPlayerState.updateScreenDimensions(width, height)
    }

    fun requestOverlayPermission(activity: Activity, requestCode: Int) {
        FloatingPlayerService.requestOverlayPermission(activity, requestCode)
    }

    val state: MiniPlayerState
        get() = miniPlayerState
}

/**
 * Composable for integrating floating player into the app UI.
 * Use this in MainActivity's scaffold or top-level composable.
 */
@Composable
fun FloatingPlayerIntegration(
    mediaController: MediaController,
    artworkBitmap: androidx.compose.ui.graphics.PixelMap?,
    isPlaying: Boolean,
    progress: Float,
    trackTitle: String,
    trackArtist: String,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSingClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = remember { CoroutineScope(Dispatchers.Main.immediate) }

    val manager = remember(context, lifecycleOwner, mediaController, coroutineScope) {
        FloatingPlayerManager(context, lifecycleOwner, mediaController, coroutineScope)
    }

    // Update screen dimensions
    androidx.compose.ui.platform.LocalConfiguration.current.let { config ->
        val density = androidx.compose.ui.platform.LocalDensity.current
        val width = with(density) { config.screenWidthDp.dp.toPx() }
        val height = with(density) { config.screenHeightDp.dp.toPx() }
        manager.updateScreenDimensions(width, height)
    }

    // Show floating player when playing and enabled
    androidx.compose.runtime.LaunchedEffect(isPlaying, mediaController.playbackState) {
        if (isPlaying && mediaController.playbackState == androidx.media3.common.Player.STATE_READY) {
            val prefs = context.getSharedPreferences("kilo_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("showMiniPlayer", true)) {
                manager.show()
            }
        }
    }

    // Render floating mini-player if visible
    if (manager.isVisible) {
        FloatingMiniPlayer(
            miniPlayerState = manager.state,
            mediaController = mediaController,
            onExpand = {
                manager.expand()
                onExpand()
            },
            onDismiss = {
                manager.hide()
                onDismiss()
            },
            artworkBitmap = artworkBitmap,
            isPlaying = isPlaying,
            progress = progress,
            trackTitle = trackTitle,
            trackArtist = trackArtist,
            onSingClick = onSingClick
        )
    }
}