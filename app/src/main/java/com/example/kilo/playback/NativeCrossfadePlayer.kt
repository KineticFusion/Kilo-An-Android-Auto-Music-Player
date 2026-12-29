@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.kilo.playback

import android.content.Context
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.kilo.playback.crossfade.CrossfadeConfig
import com.example.kilo.playback.engine.KiloEngineLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Split-Plane Lazy Deck B Integration.
 *
 * - Normal playback (90%+ of listening): `standbyPlayer` (Deck B) is strictly `null`
 *   (zero decoder CPU/RAM overhead).
 * - Transition / Mashup mode: spins up Deck B lazily with `audioFocus = false`,
 *   `handleAudioBecomingNoisy = false`, and `WAKE_MODE_NONE`.
 * - On completion or cancel: tears down & destroys Deck B immediately.
 */
@UnstableApi
class NativeCrossfadeIntegration(
    private val context: Context,
    private val mainPlayer: ExoPlayer,
    private val onCrossfadeComplete: (MediaItem) -> Unit
) {
    private val TAG = "KiloEngine"

    @Volatile private var standbyPlayer: ExoPlayer? = null
    private var standbyProcessor: DeckAudioProcessor? = null
    private var pendingNextMediaItem: MediaItem? = null
    @Volatile private var crossfadeActive = false
    private var crossfadeDurationMs = 8000L
    private var automixEqEnabled = true

    private val initialized = java.util.concurrent.atomic.AtomicBoolean(false)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var waitJob: Job? = null

    /** Attach lightweight reference without creating any extra ExoPlayer or opening Oboe. */
    fun attach(): Boolean {
        if (initialized.getAndSet(true)) return true
        // Lazy native init only (Zero-Idle: Oboe stream stays closed until playback starts)
        NativeAudioEngine.initialize(context)
        KiloEngineLog.deckBState("NULL", "lazy_attach_ready")
        return true
    }

    private fun ensureLazyDeckB(): ExoPlayer {
        standbyPlayer?.let { return it }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val proc = DeckAudioProcessor(DeckAudioProcessor.DECK_B) {}
                standbyProcessor = proc
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(proc))
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        val deckB = ExoPlayer.Builder(context)
            .setRenderersFactory(renderersFactory)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(5_000, 15_000, 500, 1_000)
                    .setTargetBufferBytes(-1)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .setMediaSourceFactory(DefaultMediaSourceFactory(context))
            // Lazy Deck B NEVER owns audio focus, becoming noisy, or wake lock.
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_NONE)
            .build()

        deckB.volume = 0f
        standbyPlayer = deckB
        KiloEngineLog.deckBState("CREATED", "lazy_spinup")
        return deckB
    }

    private fun destroyLazyDeckB(reason: String) {
        waitJob?.cancel()
        waitJob = null
        val deckB = standbyPlayer
        standbyPlayer = null
        standbyProcessor = null
        if (deckB != null) {
            runCatching {
                deckB.stop()
                deckB.clearMediaItems()
                deckB.release()
            }
            KiloEngineLog.deckBState("DESTROYED", reason)
        }
    }

    /** Prepare the next track lazily on Deck B. */
    fun prepareNext(mediaItem: MediaItem, durationMs: Long = 8000L) {
        pendingNextMediaItem = mediaItem
        crossfadeDurationMs = durationMs.coerceIn(0L, 12_000L)
        val deckB = ensureLazyDeckB()
        standbyProcessor?.setActiveInternal(true)
        deckB.seekTo(0L)
        deckB.playWhenReady = false
        deckB.setMediaItem(mediaItem)
        deckB.prepare()
        deckB.playbackParameters = mainPlayer.playbackParameters
        deckB.skipSilenceEnabled = mainPlayer.skipSilenceEnabled
        KiloEngineLog.deckBState("PREPARING", "durationMs=$crossfadeDurationMs", mediaItem.mediaId)
    }

    /** Start equal-power crossfade inside MixBus once Deck B has buffered frames. */
    fun startCrossfade() {
        val deckB = standbyPlayer ?: return
        val pending = pendingNextMediaItem ?: return
        if (crossfadeActive) return

        val mainReady = mainPlayer.playbackState == Player.STATE_READY
        if (!mainReady) {
            Log.w(TAG, "Crossfade skipped: primaryPlayer not ready")
            return
        }

        NativeAudioEngine.ensureStreamStarted()
        deckB.seekTo(0L)
        deckB.playWhenReady = true

        waitJob?.cancel()
        waitJob = scope.launch {
            var attempts = 0
            while (attempts < 15) {
                if (pendingNextMediaItem == null || standbyPlayer == null) return@launch
                if (NativeAudioEngine.getFillRatio(NativeAudioEngine.DECK_B) > 0.08f) break
                delay(15L)
                attempts++
            }
            if (pendingNextMediaItem == null || standbyPlayer == null) return@launch
            crossfadeActive = true
            NativeAudioEngine.startCrossfade(crossfadeDurationMs, automixEqEnabled)
            KiloEngineLog.deckBState("CROSSFADING", "${mainPlayer.currentMediaItem?.mediaId}->${pending.mediaId}", pending.mediaId)
        }
    }

    fun tick(): Boolean {
        if (!crossfadeActive) return false
        if (!NativeAudioEngine.isCrossfading()) {
            completeCrossfade()
            return true
        }
        return false
    }

    private fun completeCrossfade() {
        crossfadeActive = false
        val finishedItem = pendingNextMediaItem
        pendingNextMediaItem = null

        val wasPlaying = mainPlayer.playWhenReady
        destroyLazyDeckB("handoff_complete")
        finishedItem?.let { item ->
            onCrossfadeComplete(item)
            if (wasPlaying && mainPlayer.currentMediaItem?.mediaId != item.mediaId) {
                mainPlayer.seekToNextMediaItem()
                mainPlayer.play()
            }
        }
    }

    fun cancelCrossfade(reason: String) {
        if (!crossfadeActive && pendingNextMediaItem == null && standbyPlayer == null) return
        crossfadeActive = false
        pendingNextMediaItem = null
        NativeAudioEngine.cancelCrossfade()
        NativeAudioEngine.stopDeck(NativeAudioEngine.DECK_B)
        destroyLazyDeckB(reason)
    }

    fun setCrossfadeConfig(enabled: Boolean, durationMs: Long, automixEq: Boolean) {
        crossfadeDurationMs = durationMs.coerceIn(0L, 12_000L)
        automixEqEnabled = automixEq
    }

    fun release() {
        crossfadeActive = false
        pendingNextMediaItem = null
        destroyLazyDeckB("release")
        initialized.set(false)
    }

    companion object {
        fun shouldUseNativeCrossfade(context: Context): Boolean =
            CrossfadeConfig.read(context).enabled
    }
}
