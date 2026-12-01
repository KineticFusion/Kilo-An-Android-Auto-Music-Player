package com.example.kilo.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import com.example.kilo.MainActivity
import com.example.kilo.R
import com.example.kilo.playback.core.PlayerHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * Foreground service for displaying the floating mini-player as a system overlay.
 * Requires SYSTEM_ALERT_WINDOW permission.
 *
 * This service runs independently of the main activity and persists the mini-player
 * bubble across navigation and even when the app is backgrounded.
 */
class FloatingPlayerService : Service() {

    companion object {
        const val CHANNEL_ID = "floating_player_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_TOGGLE_PLAY = "com.example.kilo.action.TOGGLE_PLAY"
        const val ACTION_NEXT = "com.example.kilo.action.NEXT"
        const val ACTION_PREVIOUS = "com.example.kilo.action.PREVIOUS"
        const val ACTION_DISMISS = "com.example.kilo.action.DISMISS"
        const val ACTION_EXPAND = "com.example.kilo.action.EXPAND"

        private const val MIN_API_FOR_FOREGROUND_SERVICE_TYPES = 34 // Android 14

        /**
         * Checks if the app has SYSTEM_ALERT_WINDOW permission.
         */
        fun hasOverlayPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.provider.Settings.canDrawOverlays(context)
            } else {
                true // Permission granted by default on older versions
            }
        }

        fun requestOverlayPermission(context: Context, requestCode: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }
                if (context is android.app.Activity) {
                    context.startActivityForResult(intent, requestCode)
                }
            }
        }

        fun startFloatingPlayer(context: Context) {
            if (hasOverlayPermission(context)) {
                val intent = Intent(context, FloatingPlayerService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stopFloatingPlayer(context: Context) {
            val intent = Intent(context, FloatingPlayerService::class.java)
            context.stopService(intent)
        }
    }

    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var mediaController: MediaController? = null
    private var playerCallback: Player.Listener? = null
    private val updateChannel = Channel<PlayerUpdate>(10)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    // Touch handling for drag
    private var initialX = 0f
    private var initialY = 0f
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false
    private var lastTouchTime = 0L
    private var touchCount = 0

    data class PlayerUpdate(
        val isPlaying: Boolean = false,
        val progress: Float = 0f,
        val title: String = "",
        val artist: String = "",
        val artworkUrl: String = "",
        val duration: Long = 0L,
        val position: Long = 0L
    )

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initFloatingView()
        initMediaController()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Floating Player",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows the floating mini-player overlay"
            enableVibration(false)
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun initFloatingView() {
        windowManager = getSystemService(WindowManager::class.java)

        val inflater = LayoutInflater.from(this)
        floatingView = inflater.inflate(R.layout.floating_mini_player, null)

        windowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        setupTouchListener()
        setupClickListeners()

        // Add to window manager
        try {
            windowManager?.addView(floatingView, windowParams)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Load saved position
        loadPosition()
    }

    private fun setupTouchListener() {
        floatingView?.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = windowParams?.x?.toFloat() ?: 0f
                    initialY = windowParams?.y?.toFloat() ?: 0f
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    lastTouchTime = System.currentTimeMillis()
                    touchCount = 1
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = event.rawX - initialTouchX
                    val deltaY = event.rawY - initialTouchY

                    // Detect drag vs tap
                    if (Math.hypot(deltaX.toDouble(), deltaY.toDouble()) > 10) {
                        isDragging = true
                        windowParams?.x = (initialX + deltaX).toInt()
                        windowParams?.y = (initialY + deltaY).toInt()
                        windowManager?.updateViewLayout(view, windowParams!!)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val now = System.currentTimeMillis()
                    val deltaX = event.rawX - initialTouchX
                    val deltaY = event.rawY - initialTouchY
                    val distance = Math.hypot(deltaX.toDouble(), deltaY.toDouble())

                    if (!isDragging && distance < 20) {
                        // Tap detected - check for double tap
                        if (now - lastTouchTime < 300) {
                            touchCount++
                            if (touchCount >= 2) {
                                // Double tap - expand to fullscreen
                                expandToFullscreen()
                                touchCount = 0
                            }
                        } else {
                            touchCount = 1
                        }
                        lastTouchTime = now
                    } else if (isDragging) {
                        // Fling to nearest edge
                        flingToEdge(view)
                    }
                    true
                }
            }
            false
        }
    }

    private fun setupClickListeners() {
        val playPauseBtn = floatingView?.findViewById<ImageView>(R.id.floating_play_pause)
        val nextBtn = floatingView?.findViewById<ImageView>(R.id.floating_next)
        val prevBtn = floatingView?.findViewById<ImageView>(R.id.floating_previous)
        val closeBtn = floatingView?.findViewById<ImageView>(R.id.floating_close)

        playPauseBtn?.setOnClickListener {
            mediaController?.let {
                if (it.isPlaying) it.pause() else it.play()
            }
        }

        nextBtn?.setOnClickListener { mediaController?.seekToNext() }
        prevBtn?.setOnClickListener { mediaController?.seekToPrevious() }
        closeBtn?.setOnClickListener { stopSelf() }
    }

    private fun flingToEdge(view: View) {
        val displayWidth = windowManager?.defaultDisplay?.width ?: 1080
        val displayHeight = windowManager?.defaultDisplay?.height ?: 1920
        val viewWidth = view.width
        val viewHeight = view.height
        val margin = 24

        val params = windowParams!!
        val centerX = params.x + viewWidth / 2
        val centerY = params.y + viewHeight / 2

        val leftDist = centerX
        val rightDist = displayWidth - centerX
        val topDist = centerY
        val bottomDist = displayHeight - centerY

        val minHorizontal = minOf(leftDist, rightDist)
        val minVertical = minOf(topDist, bottomDist)

        scope.launch {
            var currentX = params.x.toFloat()
            var currentY = params.y.toFloat()
            var velocityX = 0f
            var velocityY = 0f
            val timeStep = 0.016f

            // Initial velocity toward nearest edge
            if (minHorizontal < minVertical) {
                velocityX = if (leftDist < rightDist) -800f else 800f
            } else {
                velocityY = if (topDist < bottomDist) -800f else 800f
            }

            while (Math.hypot(velocityX.toDouble(), velocityY.toDouble()) > 50) {
                currentX += velocityX * timeStep
                currentY += velocityY * timeStep
                velocityX *= 0.9f
                velocityY *= 0.9f

                // Bounce off edges
                if (currentX < margin) {
                    currentX = margin.toFloat()
                    velocityX = -velocityX * 0.5f
                } else if (currentX > displayWidth - viewWidth - margin) {
                    currentX = (displayWidth - viewWidth - margin).toFloat()
                    velocityX = -velocityX * 0.5f
                }

                if (currentY < margin) {
                    currentY = margin.toFloat()
                    velocityY = -velocityY * 0.5f
                } else if (currentY > displayHeight - viewHeight - margin) {
                    currentY = (displayHeight - viewHeight - margin).toFloat()
                    velocityY = -velocityY * 0.5f
                }

                params.x = currentX.toInt()
                params.y = currentY.toInt()
                windowManager?.updateViewLayout(view, params)
                kotlinx.coroutines.delay(16)
            }

            // Final snap
            if (minHorizontal < minVertical) {
                params.x = if (leftDist < rightDist) margin else displayWidth - viewWidth - margin
            } else {
                params.y = if (topDist < bottomDist) margin else displayHeight - viewHeight - margin
            }
            windowManager?.updateViewLayout(view, params)
            savePosition()
        }
    }

    private fun initMediaController() {
        // TODO: Fix MediaController API compatibility - simplified for now
        // The MediaController API in Media3 has changed significantly
        // Will be re-implemented with proper API calls
    }

    private fun registerPlayerCallback(controller: MediaController) {
        // TODO: Implement when MediaController API is fixed
    }

    private fun observePlayerState(controller: MediaController) {
        // TODO: Implement when MediaController API is fixed
    }

    private fun sendUpdate() {
        mediaController?.let { controller ->
            val update = PlayerUpdate(
                isPlaying = controller.isPlaying,
                progress = if (controller.duration > 0) controller.currentPosition.toFloat() / controller.duration else 0f,
                title = controller.currentMediaItem?.mediaMetadata?.title?.toString() ?: "",
                artist = controller.currentMediaItem?.mediaMetadata?.artist?.toString() ?: "",
                artworkUrl = controller.currentMediaItem?.mediaMetadata?.artworkUri?.toString() ?: "",
                duration = controller.duration,
                position = controller.currentPosition
            )
            updateChannel.trySend(update)
        }
    }

    private fun updateUI(update: PlayerUpdate) {
        floatingView?.let { view ->
            val playPauseBtn = view.findViewById<ImageView>(R.id.floating_play_pause)
            val progressBar = view.findViewById<SeekBar>(R.id.floating_progress)
            val titleView = view.findViewById<TextView>(R.id.floating_title)
            val artistView = view.findViewById<TextView>(R.id.floating_artist)

            playPauseBtn?.setImageResource(
                if (update.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
            )

            progressBar?.progress = (update.progress * 100).toInt()
            titleView?.text = update.title
            artistView?.text = update.artist

            // Load artwork if available
            update.artworkUrl?.let { url ->
                // Load with Coil/Glide
                // ImageLoader.load(url).into(artworkView)
            }
        }
    }

    private fun expandToFullscreen() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_EXPAND
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    private fun savePosition() {
        val prefs = getSharedPreferences("floating_player", Context.MODE_PRIVATE)
        windowParams?.let { params ->
            val displayWidth = windowManager?.defaultDisplay?.width ?: 1080
            val displayHeight = windowManager?.defaultDisplay?.height ?: 1920
            prefs.edit()
                .putFloat("norm_x", params.x.toFloat() / displayWidth)
                .putFloat("norm_y", params.y.toFloat() / displayHeight)
                .apply()
        }
    }

    private fun loadPosition() {
        val prefs = getSharedPreferences("floating_player", Context.MODE_PRIVATE)
        val normX = prefs.getFloat("norm_x", 0.5f)
        val normY = prefs.getFloat("norm_y", 0.85f)

        val displayWidth = windowManager?.defaultDisplay?.width ?: 1080
        val displayHeight = windowManager?.defaultDisplay?.height ?: 1920
        val viewWidth = floatingView?.width ?: 144 // Default bubble size
        val viewHeight = floatingView?.height ?: 144

        windowParams?.apply {
            x = ((normX * displayWidth) - viewWidth / 2).toInt().coerceIn(0, displayWidth - viewWidth)
            y = ((normY * displayHeight) - viewHeight / 2).toInt().coerceIn(0, displayHeight - viewHeight)
            windowManager?.updateViewLayout(floatingView!!, this)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = createNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        // Process updates from channel
        scope.launch {
            for (update in updateChannel) {
                updateUI(update)
            }
        }

        return START_STICKY
    }

    private fun createNotification(): Notification {
        val expandIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_EXPAND
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val expandPendingIntent = PendingIntent.getActivity(
            this, 0, expandIntent, PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, FloatingPlayerService::class.java).apply {
            action = ACTION_DISMISS
        }
        val dismissPendingIntent = PendingIntent.getService(
            this, 1, dismissIntent, PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle("Kilo Floating Player")
            .setContentText("Tap to expand")
            .setContentIntent(expandPendingIntent)
            .addAction(R.drawable.ic_close, "Dismiss", dismissPendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        windowManager?.let { wm ->
            floatingView?.let { wm.removeView(it) }
        }
        mediaController?.let { controller ->
            playerCallback?.let { controller.removeListener(it) }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}