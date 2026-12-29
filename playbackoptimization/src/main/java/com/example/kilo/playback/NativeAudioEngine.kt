package com.example.kilo.playback

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * JNI Bridge to Native C++ Crossfade & Automix Engine
 *
 * Manages the native mixer lifecycle and provides Kotlin-friendly APIs
 * for PCM feeding, crossfade control, and backpressure monitoring.
 */
object NativeAudioEngine {
    private const val TAG = "KiloNativeAudio"

    // Deck identifiers (must match JNI enum)
    const val DECK_A = 0
    const val DECK_B = 1

    // Standard audio format for internal processing
    const val INTERNAL_SAMPLE_RATE = 48000
    const val INTERNAL_CHANNEL_COUNT = 2 // Stereo
    const val BYTES_PER_FRAME = 4 * INTERNAL_CHANNEL_COUNT // float32 * stereo
    const val BACKPRESSURE_THRESHOLD = 0.8f // 80% full = pause feeding

    // EQ constants
    const val MAX_EQ_BANDS = 10
    const val EQ_BAND_COUNT = 10
    val EQ_BAND_FREQUENCIES = floatArrayOf(32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    const val EQ_GAIN_MIN_DB = -24f
    const val EQ_GAIN_MAX_DB = 24f
    const val EQ_Q_MIN = 0.1f
    const val EQ_Q_MAX = 10f
    const val COMPRESSOR_THRESHOLD_MIN_DB = -60f
    const val COMPRESSOR_THRESHOLD_MAX_DB = 0f
    const val COMPRESSOR_RATIO_MIN = 1f
    const val COMPRESSOR_RATIO_MAX = 20f
    const val COMPRESSOR_ATTACK_MIN_MS = 0.1f
    const val COMPRESSOR_ATTACK_MAX_MS = 500f
    const val COMPRESSOR_RELEASE_MIN_MS = 10f
    const val COMPRESSOR_RELEASE_MAX_MS = 2000f
    const val COMPRESSOR_KNEE_MIN_DB = 0f
    const val COMPRESSOR_KNEE_MAX_DB = 30f
    const val LIMITER_THRESHOLD_MIN_DB = -60f
    const val LIMITER_THRESHOLD_MAX_DB = 0f
    const val LIMITER_ATTACK_MIN_MS = 0.1f
    const val LIMITER_ATTACK_MAX_MS = 500f
    const val LIMITER_RELEASE_MIN_MS = 10f
    const val LIMITER_RELEASE_MAX_MS = 2000f
    const val LIMITER_LOOKAHEAD_MIN_MS = 0f
    const val LIMITER_LOOKAHEAD_MAX_MS = 10f

    @Volatile
    private var initialized = false

    // Native method declarations
    @Suppress("UNUSED_PARAMETER")
    external fun nativeInit(sampleRate: Int, channelCount: Int): Boolean

    external fun nativeEnsureStreamStarted(): Boolean

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSuspendIfIdle(idleGraceMs: Long): Boolean

    @Suppress("UNUSED_PARAMETER")
    external fun nativeNotifyPlaybackActive(active: Boolean)

    external fun nativeGetOboeState(): Int

    external fun nativeCancelCrossfade()

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetBitPerfectBypass(bypass: Boolean)

    @Suppress("UNUSED_PARAMETER")
    external fun nativePushPcm16(deckId: Int, buffer: ShortArray, numFrames: Int): Int

    @Suppress("UNUSED_PARAMETER")
    external fun nativeRelease()

    @Suppress("UNUSED_PARAMETER")
    external fun nativePushPcm(deckId: Int, buffer: FloatArray, numFrames: Int): Int

    @Suppress("UNUSED_PARAMETER")
    external fun nativeStartCrossfade(durationFrames: Long, enableAutomixEq: Boolean)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeStopDeck(deckId: Int)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeIsCrossfading(): Boolean

    @Suppress("UNUSED_PARAMETER")
    external fun nativeGetFillRatio(deckId: Int): Float

    @Suppress("UNUSED_PARAMETER")
    external fun nativeGetAvailableFrames(deckId: Int): Int

    @Suppress("UNUSED_PARAMETER")
    external fun nativeGetSampleRate(): Int

    // Vocal level for karaoke Mid-Side DSP
    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetVocalLevel(level: Float)

    // FatLlama 24-bit/96kHz AudioUpscaler + Audio Lab C++ DSP Suite + Native FLAC export
    @Suppress("UNUSED_PARAMETER")
    external fun nativeConfigureUpscaler(sourceRate: Int, bitPerfectPassthrough: Boolean, enabled: Boolean)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeProcessDspBlock(stereoInterleaved: FloatArray, numFrames: Int)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetAudioLabEqBand(band: Int, gainDb: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetAudioLabReverb(mix: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetAudioLabVibe(presetId: Int)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetHighwayBoostDb(boostDb: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeExportUpscaledFlac(
        outPath: String,
        stereo48k: FloatArray,
        numFrames: Int,
        title: String,
        artist: String,
        album: String,
        isrc: String,
        coverArt: ByteArray?
    ): Boolean

    @Suppress("UNUSED_PARAMETER")
    external fun nativeBeginUpscaledFlac(
        outPath: String,
        sourceSampleRate: Int,
        title: String,
        artist: String,
        album: String,
        isrc: String,
        coverArt: ByteArray?
    ): Long

    @Suppress("UNUSED_PARAMETER")
    external fun nativeWriteUpscaledFlacChunk(
        handle: Long,
        stereoPcm: FloatArray,
        numFrames: Int
    ): Boolean

    @Suppress("UNUSED_PARAMETER")
    external fun nativeWriteUpscaledFlacChunkPcm16(
        handle: Long,
        stereoPcm16: ShortArray,
        numFrames: Int
    ): Boolean

    @Suppress("UNUSED_PARAMETER")
    external fun nativeFinishUpscaledFlac(handle: Long): Boolean

    @Suppress("UNUSED_PARAMETER")
    external fun nativeAbortUpscaledFlac(handle: Long)

    // Accompaniment level for karaoke Mid-Side DSP
    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetAccompanimentLevel(level: Float)

    // EQ/Compressor/Limiter native methods (stubs for now)
    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetEqBandGain(bandIndex: Int, gainDb: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetEqBandFrequency(bandIndex: Int, frequencyHz: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetEqBandQ(bandIndex: Int, q: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetEqBandEnabled(bandIndex: Int, enabled: Boolean)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetEqEnabled(enabled: Boolean)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetLimiterEnabled(enabled: Boolean)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetLimiterThreshold(thresholdDb: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetLimiterAttack(attackMs: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetLimiterRelease(releaseMs: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetLimiterLookahead(lookaheadMs: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetCompressorEnabled(enabled: Boolean)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetCompressorThreshold(thresholdDb: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetCompressorRatio(ratio: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetCompressorAttack(attackMs: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetCompressorRelease(releaseMs: Float)

    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetCompressorKnee(kneeDb: Float)

    // Kotlin wrapper methods that call native (no-op if not initialized)
    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        if (initialized) nativeSetEqBandGain(bandIndex, gainDb)
    }

    /**
     * Set vocal level for karaoke Mid-Side DSP in native mixer.
     * 0.0 = full karaoke (vocals removed), 1.0 = original vocals.
     * This enables instant karaoke when AI stems are not available.
     */
    fun setVocalLevel(level: Float) {
        if (initialized) nativeSetVocalLevel(level.coerceIn(0f, 1f))
    }

    /**
     * Set accompaniment level for karaoke Mid-Side DSP in native mixer.
     * 0.0 = mute backing track, 1.0 = full backing track.
     * Works with setVocalLevel for real-time karaoke mixing.
     */
    fun setAccompanimentLevel(level: Float) {
        if (initialized) nativeSetAccompanimentLevel(level.coerceIn(0f, 1f))
    }

    fun setEqBandFrequency(bandIndex: Int, frequencyHz: Float) {
        if (initialized) nativeSetEqBandFrequency(bandIndex, frequencyHz)
    }

    fun setEqBandQ(bandIndex: Int, q: Float) {
        if (initialized) nativeSetEqBandQ(bandIndex, q)
    }

    fun setEqBandEnabled(bandIndex: Int, enabled: Boolean) {
        if (initialized) nativeSetEqBandEnabled(bandIndex, enabled)
    }

    fun setEqEnabled(enabled: Boolean) {
        if (initialized) nativeSetEqEnabled(enabled)
    }

    fun setLimiterEnabled(enabled: Boolean) {
        if (initialized) nativeSetLimiterEnabled(enabled)
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        if (initialized) nativeSetLimiterThreshold(thresholdDb)
    }

    fun setLimiterAttack(attackMs: Float) {
        if (initialized) nativeSetLimiterAttack(attackMs)
    }

    fun setLimiterRelease(releaseMs: Float) {
        if (initialized) nativeSetLimiterRelease(releaseMs)
    }

    fun setLimiterLookahead(lookaheadMs: Float) {
        if (initialized) nativeSetLimiterLookahead(lookaheadMs)
    }

    fun setCompressorEnabled(enabled: Boolean) {
        if (initialized) nativeSetCompressorEnabled(enabled)
    }

    fun setCompressorThreshold(thresholdDb: Float) {
        if (initialized) nativeSetCompressorThreshold(thresholdDb)
    }

    fun setCompressorRatio(ratio: Float) {
        if (initialized) nativeSetCompressorRatio(ratio)
    }

    fun setCompressorAttack(attackMs: Float) {
        if (initialized) nativeSetCompressorAttack(attackMs)
    }

    fun setCompressorRelease(releaseMs: Float) {
        if (initialized) nativeSetCompressorRelease(releaseMs)
    }

    fun setCompressorKnee(kneeDb: Float) {
        if (initialized) nativeSetCompressorKnee(kneeDb)
    }

    /**
     * Initialize the native audio engine.
     * Must be called before any other methods.
     */
    fun initialize(context: Context): Boolean {
        if (initialized) {
            Log.d(TAG, "NativeAudioEngine already initialized")
            return true
        }

        // Load native library
        try {
            System.loadLibrary("kilomixer")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load kilomixer library", e)
            return false
        }

        val success = nativeInit(INTERNAL_SAMPLE_RATE, INTERNAL_CHANNEL_COUNT)
        initialized = success

        if (success) {
            Log.i(TAG, "NativeAudioEngine initialized: ${INTERNAL_SAMPLE_RATE}Hz, ${INTERNAL_CHANNEL_COUNT}ch")
        } else {
            Log.e(TAG, "NativeAudioEngine initialization failed")
        }

        return success
    }

    /**
     * Release native resources.
     */
    fun release() {
        if (initialized) {
            nativeRelease()
            initialized = false
            Log.i(TAG, "NativeAudioEngine released")
        }
    }

    /**
     * Push PCM frames to the specified deck.
     * Called from DeckAudioProcessor's queueInput.
     * @return Number of frames actually written (may be less due to backpressure)
     */
    fun pushPcm(deckId: Int, buffer: FloatArray, numFrames: Int): Int {
        if (!initialized) return -1
        return nativePushPcm(deckId, buffer, numFrames)
    }

    fun ensureStreamStarted(): Boolean = if (initialized) runCatching { nativeEnsureStreamStarted() }.getOrDefault(false) else false

    fun suspendIfIdle(idleGraceMs: Long = 2_000L): Boolean =
        if (initialized) runCatching { nativeSuspendIfIdle(idleGraceMs) }.getOrDefault(false) else false

    fun notifyPlaybackActive(active: Boolean) {
        if (initialized) runCatching { nativeNotifyPlaybackActive(active) }
    }

    fun getOboeStateName(): String = if (!initialized) "CLOSED" else when (runCatching { nativeGetOboeState() }.getOrDefault(0)) {
        1 -> "OPEN"
        2 -> "PLAYING"
        3 -> "DISCONNECTED"
        else -> "CLOSED"
    }

    fun cancelCrossfade() {
        if (initialized) runCatching { nativeCancelCrossfade() }
    }

    fun setBitPerfectBypass(bypass: Boolean) {
        if (initialized) runCatching { nativeSetBitPerfectBypass(bypass) }
    }

    fun pushPcm16(deckId: Int, buffer: ShortArray, numFrames: Int): Int {
        if (!initialized) return -1
        return nativePushPcm16(deckId, buffer, numFrames)
    }

    /**
     * Start a crossfade transition from current deck to the other deck.
     * @param crossfadeDurationMs Crossfade duration in milliseconds
     * @param enableAutomixEq Whether to enable Automix EQ sweep (HPF/LPF)
     */
    fun startCrossfade(crossfadeDurationMs: Long, enableAutomixEq: Boolean = true) {
        if (!initialized) return

        val negotiatedRate = getSampleRate().coerceAtLeast(44100)
        val durationFrames = (crossfadeDurationMs * negotiatedRate / 1000L)
        nativeStartCrossfade(durationFrames, enableAutomixEq)
        Log.i("KiloEngine", "crossfadeStart durationMs=$crossfadeDurationMs frames=$durationFrames negotiatedRate=$negotiatedRate automixEQ=$enableAutomixEq")
    }

    /**
     * Stop a deck and clear its buffer.
     */
    fun stopDeck(deckId: Int) {
        if (!initialized) return
        nativeStopDeck(deckId)
    }

    /**
     * Check if a crossfade is currently in progress.
     */
    fun isCrossfading(): Boolean = initialized && nativeIsCrossfading()

    /**
     * Get fill ratio for backpressure monitoring [0.0, 1.0].
     */
    fun getFillRatio(deckId: Int): Float = if (initialized) nativeGetFillRatio(deckId) else 0f

    /**
     * Get available frames in deck buffer.
     */
    fun getAvailableFrames(deckId: Int): Int = if (initialized) nativeGetAvailableFrames(deckId) else 0

    /**
     * Get internal sample rate.
     */
    fun getSampleRate(): Int = if (initialized) nativeGetSampleRate() else INTERNAL_SAMPLE_RATE
}
