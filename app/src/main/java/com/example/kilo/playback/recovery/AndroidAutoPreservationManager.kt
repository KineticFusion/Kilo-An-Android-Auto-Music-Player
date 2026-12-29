package com.example.kilo.playback.recovery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.kilo.AndroidAutoRepository
import com.example.kilo.playback.core.PlayerHolder
import com.example.kilo.playback.v5.MainThreadPlayerGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Android Auto Preservation Manager.
 *
 * Handles seamless playback preservation across Android Auto connect/disconnect cycles:
 * 1. Detects car connection/disconnection via NetworkCallback and Bluetooth broadcasts
 * 2. Preserves queue, position, and playback state on disconnect
 * 3. Auto-resumes on reconnect with exponential backoff
 * 4. Integrates with Auto-Heal Stream Guard for mid-song recovery
 * 5. Settings integration for user control
 */
object AndroidAutoPreservationManager {
    private const val TAG = "KiloAutoPreservation"

    // Settings keys
    private const val PREFS = "vybe_app_settings"
    private const val KEY_PRESERVATION_ENABLED = "android_auto_preservation_enabled"
    private const val KEY_AUTO_RESUME_ON_CONNECT = "auto_resume_on_car_connect"
    private const val KEY_PRESERVE_QUEUE_ON_DISCONNECT = "preserve_queue_on_car_disconnect"
    private const val KEY_LAST_QUEUE_SNAPSHOT = "android_auto_last_queue_snapshot"
    private const val KEY_LAST_PLAYING_STATE = "android_auto_last_playing_state"
    private const val KEY_LAST_POSITION_MS = "android_auto_last_position_ms"
    private const val KEY_LAST_TRACK_INDEX = "android_auto_last_track_index"
    private const val KEY_LAST_MEDIA_ID = "android_auto_last_media_id"
    private const val KEY_DISCONNECT_TIMESTAMP = "android_auto_disconnect_timestamp"

    // State
    private val _isCarConnected = MutableStateFlow(false)
    val isCarConnected: StateFlow<Boolean> = _isCarConnected

    private val _isPreserving = MutableStateFlow(false)
    val isPreserving: StateFlow<Boolean> = _isPreserving

    private val _lastDisconnectReason = MutableStateFlow<String?>(null)
    val lastDisconnectReason: StateFlow<String?> = _lastDisconnectReason

    private val _preservationAttempts = MutableStateFlow(0)
    val preservationAttempts: StateFlow<Int> = _preservationAttempts

    private var appContext: Context? = null
    private var player: ExoPlayer? = null
    private var scope: CoroutineScope? = null
    private var connectivityManager: ConnectivityManager? = null
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null
    private var bluetoothReceiver: android.content.BroadcastReceiver? = null
    private var receiverRegistered = AtomicBoolean(false)
    private var preservationJob: Job? = null

    // Queue snapshot for restoration
    private data class PreservedState(
        val queueItems: List<MediaItem> = emptyList(),
        val currentIndex: Int = 0,
        val positionMs: Long = 0L,
        val playWhenReady: Boolean = false,
        val isPlaying: Boolean = false,
        val mediaId: String = "",
        val timestampMs: Long = SystemClock.elapsedRealtime()
    )

    private var preservedState: PreservedState = PreservedState()

    /** Initialize the preservation manager. */
    fun init(context: Context, exoPlayer: ExoPlayer, coroutineScope: CoroutineScope) {
        appContext = context.applicationContext
        player = exoPlayer
        scope = coroutineScope
        connectivityManager = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?

        loadPreservedState()
        registerConnectivityCallback()
        registerBluetoothReceiver()

        Log.i(TAG, "AndroidAutoPreservationManager initialized, preserved=${preservedState.queueItems.isNotEmpty()}")
    }

    /** Check if preservation is enabled in settings. */
    fun isPreservationEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PRESERVATION_ENABLED, true)

    /** Check if auto-resume on connect is enabled. */
    fun isAutoResumeEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_RESUME_ON_CONNECT, false)

    /** Check if queue should be preserved on disconnect. */
    fun isQueuePreservationEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PRESERVE_QUEUE_ON_DISCONNECT, true)

    /** Set preservation enabled state. */
    fun setPreservationEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PRESERVATION_ENABLED, enabled).apply()
    }

    /** Set auto-resume enabled state. */
    fun setAutoResumeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_RESUME_ON_CONNECT, enabled).apply()
    }

    /** Set queue preservation enabled state. */
    fun setQueuePreservationEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PRESERVE_QUEUE_ON_DISCONNECT, enabled).apply()
    }

    /** Called when Android Auto controller connects. */
    fun onCarConnected(packageName: String) {
        val ctx = appContext ?: return
        if (!isPreservationEnabled(ctx)) return

        Log.i(TAG, "onCarConnected: package=$packageName, hasPreservedState=${preservedState.queueItems.isNotEmpty()}")

        _isCarConnected.value = true
        _lastDisconnectReason.value = null

        // If we have preserved state and auto-resume is enabled, restore and resume
        if (isAutoResumeEnabled(ctx) && preservedState.queueItems.isNotEmpty()) {
            scope?.launch(Dispatchers.IO) {
                restoreAndResume(packageName)
            }
        } else if (preservedState.queueItems.isNotEmpty()) {
            // Just restore queue without auto-play
            scope?.launch(Dispatchers.IO) {
                restoreQueueOnly()
            }
        }
    }

    /** Called when Android Auto controller disconnects. */
    fun onCarDisconnected(packageName: String, reason: String = "unknown") {
        val ctx = appContext ?: return
        if (!isPreservationEnabled(ctx)) return

        Log.i(TAG, "onCarDisconnected: package=$packageName, reason=$reason, preserveQueue=${isQueuePreservationEnabled(ctx)}")

        _isCarConnected.value = false
        _lastDisconnectReason.value = reason

        // Capture current playback state for preservation
        captureCurrentState(reason)

        // If queue preservation is disabled, clear the preserved state
        if (!isQueuePreservationEnabled(ctx)) {
            clearPreservedState()
        }
    }

    /** Capture current playback state for later restoration. */
    private fun captureCurrentState(reason: String) {
        val exoPlayer = player ?: return

        MainThreadPlayerGateway.dispatch("android_auto_preservation", "capture_state") { player ->
            runCatching {
                val count = player.mediaItemCount
                val items = if (count > 0) (0 until count).map(player::getMediaItemAt) else emptyList()
                val index = player.currentMediaItemIndex.coerceAtLeast(0)
                val position = player.currentPosition.coerceAtLeast(0L)
                val playWhenReady = player.playWhenReady
                val isPlaying = player.isPlaying
                val mediaId = player.currentMediaItem?.mediaId.orEmpty()

                preservedState = PreservedState(
                    queueItems = items,
                    currentIndex = index.coerceIn(0, items.lastIndex),
                    positionMs = position,
                    playWhenReady = playWhenReady,
                    isPlaying = isPlaying,
                    mediaId = mediaId,
                    timestampMs = SystemClock.elapsedRealtime()
                )

                savePreservedState()
                Log.i(TAG, "captureCurrentState: preserved ${items.size} items, index=$index, pos=$position, playing=$isPlaying, reason=$reason")
            }.onFailure { e ->
                Log.e(TAG, "captureCurrentState: failed", e)
            }
        }
    }

    /** Restore queue and optionally resume playback. */
    private suspend fun restoreAndResume(packageName: String) {
        val exoPlayer = player ?: return
        val ctx = appContext ?: return

        _isPreserving.value = true
        _preservationAttempts.value = 0

        try {
            // Use AndroidAutoRepository to restore queue and resume
            AndroidAutoRepository.resumeOnCarConnect(
                fallbackItems = {
                    val index = preservedState.currentIndex
                    val position = preservedState.positionMs
                    preservedState.queueItems to Pair(index, position)
                },
                beforeSet = { p ->
                    p.playWhenReady = false
                    p.repeatMode = Player.REPEAT_MODE_OFF
                    // shuffleMode not available in this Media3 version
                },
                beforePrepare = { },
                onSaved = { p ->
                    // Respect PlaybackIntentGuard: only resume if previously playing AND user opted in
                    if (preservedState.isPlaying && !p.playWhenReady &&
                        appContext?.let { com.example.kilo.playback.engine.PlaybackIntentGuard.isResumeOnBluetoothConnectEnabled(it) } == true
                    ) {
                        p.play()
                    }
                }
            )

            Log.i(TAG, "restoreAndResume: completed for $packageName")
        } catch (e: Exception) {
            Log.e(TAG, "restoreAndResume: failed", e)
            // Try fallback with exponential backoff
            awaitFallbackRestore()
        } finally {
            _isPreserving.value = false
            _preservationAttempts.value = 0
        }
    }

    /** Restore queue without auto-play. */
    private suspend fun restoreQueueOnly() {
        val exoPlayer = player ?: return

        if (preservedState.queueItems.isEmpty()) return

        MainThreadPlayerGateway.dispatch("android_auto_preservation", "restore_queue_only", queueMutation = true) { p ->
            p.setMediaItems(
                preservedState.queueItems,
                preservedState.currentIndex,
                preservedState.positionMs
            )
            // Don't auto-play
            p.playWhenReady = false
            p.prepare()
        }

        Log.i(TAG, "restoreQueueOnly: restored ${preservedState.queueItems.size} items")
    }

    /** Fallback restore with exponential backoff if primary restore fails. */
    private suspend fun awaitFallbackRestore() {
        val delaysMs = longArrayOf(500, 1500, 3000)

        while (_preservationAttempts.value < delaysMs.size) {
            _preservationAttempts.value++
            val delayMs = delaysMs[_preservationAttempts.value - 1]

            Log.w(TAG, "awaitFallbackRestore: attempt ${_preservationAttempts.value}, waiting ${delayMs}ms")
            delay(delayMs)

            try {
                restoreQueueOnly()
                Log.i(TAG, "awaitFallbackRestore: succeeded on attempt ${_preservationAttempts.value}")
                return
            } catch (e: Exception) {
                Log.w(TAG, "awaitFallbackRestore: attempt ${_preservationAttempts.value} failed", e)
            }
        }

        Log.e(TAG, "awaitFallbackRestore: all attempts exhausted")
    }

    /** Register connectivity callback for car network detection. */
    private fun registerConnectivityCallback() {
        val cm = connectivityManager ?: return
        val ctx = appContext ?: return

        connectivityCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                super.onAvailable(network)
                if (!isNetworkValidated(network)) return
                Log.d(TAG, "onAvailable: car network available")
            }

            override fun onLost(network: Network) {
                super.onLost(network)
                Log.d(TAG, "onLost: car network lost")
                // Don't auto-trigger disconnect here - rely on MediaSession callback
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                super.onCapabilitiesChanged(network, capabilities)
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    Log.d(TAG, "onCapabilitiesChanged: car network validated")
                }
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()

        try {
            cm.registerNetworkCallback(request, connectivityCallback!!)
        } catch (e: Exception) {
            Log.e(TAG, "registerConnectivityCallback: failed", e)
        }
    }

    /** Register Bluetooth receiver for car connect/disconnect detection. */
    private fun registerBluetoothReceiver() {
        val ctx = appContext ?: return
        if (!receiverRegistered.compareAndSet(false, true)) return

        bluetoothReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        val device = intent.getParcelableExtra<android.bluetooth.BluetoothDevice>(android.bluetooth.BluetoothDevice.EXTRA_DEVICE)
                        if (device != null && isCarBluetoothDevice(device)) {
                            Log.i(TAG, "bluetooth_car_connected name=${device.name} address=${device.address}")
                            onCarConnected("bluetooth:${device.address}")
                        }
                    }
                    android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        val device = intent.getParcelableExtra<android.bluetooth.BluetoothDevice>(android.bluetooth.BluetoothDevice.EXTRA_DEVICE)
                        if (device != null && isCarBluetoothDevice(device)) {
                            Log.i(TAG, "bluetooth_car_disconnected name=${device.name} address=${device.address}")
                            onCarDisconnected("bluetooth:${device.address}", "bluetooth_disconnect")
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }

        try {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                ctx.registerReceiver(bluetoothReceiver, filter)
            }
        } catch (e: Exception) {
            receiverRegistered.set(false)
            Log.w(TAG, "bluetooth_receiver_unavailable", e)
        }
    }

    /** Check if a Bluetooth device is likely a car head unit. */
    private fun isCarBluetoothDevice(device: android.bluetooth.BluetoothDevice): Boolean {
        // Check device class for automotive (major class 0x000C = Audio/Video, minor varies)
        val deviceClass = device.bluetoothClass
        if (deviceClass != null) {
            val majorClass = deviceClass.majorDeviceClass
            // Automotive major class = 12 (0x0C)
            if (majorClass == android.bluetooth.BluetoothClass.Device.Major.AUDIO_VIDEO) {
                // Check for car-specific minor classes or name patterns
                val name = device.name?.lowercase() ?: ""
                return name.contains("car") || name.contains("auto") || name.contains("headunit") ||
                       name.contains("sync") || name.contains("carplay") || name.contains("android auto")
            }
        }
        // Fallback: check name patterns
        val name = device.name?.lowercase() ?: ""
        return name.contains("car") || name.contains("auto") || name.contains("headunit") ||
               name.contains("sync") || name.contains("carplay") || name.contains("android auto")
    }

    /** Check if network is validated for internet access. */
    private fun isNetworkValidated(network: Network): Boolean {
        val cm = connectivityManager ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Load preserved state from SharedPreferences. */
    private fun loadPreservedState() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // Note: Full MediaItem serialization is complex, so we store key info
        // The actual queue is captured at disconnect time
        val timestamp = prefs.getLong(KEY_DISCONNECT_TIMESTAMP, 0L)
        val mediaId = prefs.getString(KEY_LAST_MEDIA_ID, "")

        if (timestamp > 0 && mediaId?.isNotBlank() == true) {
            // Check if preserved state is recent (within 24 hours)
            val age = SystemClock.elapsedRealtime() - timestamp
            if (age < 24 * 60 * 60 * 1000L) {
                Log.i(TAG, "loadPreservedState: found recent preserved state for $mediaId (age=${age}ms)")
            } else {
                Log.i(TAG, "loadPreservedState: preserved state expired, clearing")
                clearPreservedState()
            }
        }
    }

    /** Save preserved state to SharedPreferences. */
    private fun savePreservedState() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        prefs.edit()
            .putLong(KEY_DISCONNECT_TIMESTAMP, preservedState.timestampMs)
            .putInt(KEY_LAST_TRACK_INDEX, preservedState.currentIndex)
            .putLong(KEY_LAST_POSITION_MS, preservedState.positionMs)
            .putString(KEY_LAST_MEDIA_ID, preservedState.mediaId)
            .putBoolean(KEY_LAST_PLAYING_STATE, preservedState.isPlaying)
            .apply()

        Log.d(TAG, "savePreservedState: saved mediaId=${preservedState.mediaId}")
    }

    /** Clear preserved state. */
    private fun clearPreservedState() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        prefs.edit()
            .remove(KEY_DISCONNECT_TIMESTAMP)
            .remove(KEY_LAST_TRACK_INDEX)
            .remove(KEY_LAST_POSITION_MS)
            .remove(KEY_LAST_MEDIA_ID)
            .remove(KEY_LAST_PLAYING_STATE)
            .apply()

        preservedState = PreservedState()
        Log.i(TAG, "clearPreservedState: cleared")
    }

    /** Cleanup on service destroy. */
    fun shutdown() {
        connectivityCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        connectivityCallback = null

        if (receiverRegistered.compareAndSet(true, false)) {
            bluetoothReceiver?.let { appContext?.unregisterReceiver(it) }
        }
        bluetoothReceiver = null

        preservationJob?.cancel()
        _isPreserving.value = false
        _isCarConnected.value = false

        Log.i(TAG, "AndroidAutoPreservationManager shutdown")
    }
}