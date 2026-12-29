package com.example.kilo.playback.crossfade

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.kilo.playback.NativeAudioEngine
import com.example.kilo.playback.NativeCrossfadeController
import com.example.kilo.playback.NativeCrossfadeIntegration
import com.example.kilo.playback.engine.KiloEngineLog

/**
 * Split-Plane v3.9.0 Crossfade Orchestrator:
 * - Single authoritative control plane (`primaryPlayer` inside VybeMediaService).
 * - Zero extra ExoPlayers allocated during normal playback (90%+ of listening).
 * - Lazy Deck B spins up ONLY when `remainingMs <= crossfadeMs + 5_000` OR when Live Mashup
 *   Deck opens, and is destroyed immediately on handoff completion, cancel, or Mashup close.
 */
class CrossfadeOrchestrator(orchestratorContext: Context) {
    private val appContext = orchestratorContext.applicationContext
    private val controller = NativeCrossfadeController(appContext) { fromId, toId ->
        KiloEngineLog.deckBState("HANDOFF_COMPLETE", "from=$fromId to=$toId", toId)
    }

    private var integration: NativeCrossfadeIntegration? = null
    @Volatile private var mashupDeckOpen: Boolean = false
    @Volatile private var preparedTrackId: String? = null

    /** Initialize lightweight integration with the single primaryPlayer (does NOT allocate Deck B!). */
    fun initializeWithMainPlayer(mainPlayer: ExoPlayer) {
        if (integration != null) return
        integration = NativeCrossfadeIntegration(
            context = appContext,
            mainPlayer = mainPlayer,
            onCrossfadeComplete = { nextItem ->
                preparedTrackId = null
                KiloEngineLog.deckBState("PROMOTED_AND_RELEASED", "handoff_complete", nextItem.mediaId)
            }
        ).also { it.attach() }
        KiloEngineLog.deckBState("NULL", "attached_lazy_mode")
    }

    /**
     * Evaluate whether Lazy Deck B should be spun up based on remaining track time.
     * Normal playback keeps Deck B == null (zero decoder CPU/RAM).
     */
    fun shouldSpinUpDeckB(remainingMs: Long, crossfadeMs: Long): Boolean {
        return mashupDeckOpen || (remainingMs in 1L..(crossfadeMs + 5_000L))
    }

    fun onMashupDeckOpened() {
        mashupDeckOpen = true
        KiloEngineLog.deckBState("REQUESTED", "mashup_deck_open")
    }

    fun onMashupDeckClosed() {
        mashupDeckOpen = false
        cancel("mashup_deck_closed")
    }

    fun tick(): Long {
        if (!isCrossfading() && preparedTrackId == null && !mashupDeckOpen) {
            return 250L // Low-overhead idle polling when Deck B is null
        }
        integration?.tick()
        return 16L
    }

    fun cancel(reason: String) {
        preparedTrackId = null
        NativeAudioEngine.cancelCrossfade()
        integration?.cancelCrossfade(reason)
        if (!mashupDeckOpen) {
            controller.cancelCrossfade(reason)
        }
        KiloEngineLog.deckBState("DESTROYED", reason)
    }

    fun onStop() {
        mashupDeckOpen = false
        preparedTrackId = null
        integration?.release()
        integration = null
        controller.release()
        NativeAudioEngine.suspendIfIdle(0L)
        KiloEngineLog.deckBState("STOPPED", "orchestrator_stop")
    }

    fun playCurrent(mediaItem: MediaItem) {
        // Control plane owns primary playback; cancel any pending Deck B transition.
        cancel("play_current")
    }

    fun prepareNext(mediaItem: MediaItem, crossfadeDurationMs: Long = 8000L) {
        preparedTrackId = mediaItem.mediaId
        NativeAudioEngine.initialize(appContext)
        NativeAudioEngine.ensureStreamStarted()
        integration?.prepareNext(mediaItem, crossfadeDurationMs)
        KiloEngineLog.deckBState("PREPARING", "crossfadeMs=$crossfadeDurationMs", mediaItem.mediaId)
    }

    fun startCrossfade() {
        NativeAudioEngine.ensureStreamStarted()
        integration?.startCrossfade()
    }

    fun isCrossfading(): Boolean =
        (integration != null && NativeAudioEngine.isCrossfading()) || controller.isCrossfading()

    fun getCrossfadeProgress(): Float = controller.getCrossfadeProgress()

    fun getController(): NativeCrossfadeController = controller

    fun getActivePlayer(): ExoPlayer? = controller.getActivePlayer()
}
