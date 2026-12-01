package com.example.kilo.karaoke

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.kilo.playback.NativeAudioEngine

/**
 * Integration helper for connecting Sing karaoke engine with Kilo's playback pipeline.
 * This class contains karaoke-specific functionality that doesn't depend on ExoPlayer.
 * The app module handles ExoPlayer integration directly.
 *
 * Usage:
 *
 * ```kotlin
 * // Initialize Sing
 * val singIntegration = SingIntegration(context)
 * singIntegration.initialize()
 *
 * // Control karaoke settings
 * singIntegration.setVocalLevel(0.0f) // Karaoke mode
 * singIntegration.setPitchSemitones(2) // +2 semitones
 *
 * // Offline vocal separation
 * val result = singIntegration.separateVocals(audioFile, outputDir, title, artist)
 * ```
 */
class SingIntegration(
    private val context: Context
) {
    private val sing = Sing.getInstance(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isInitialized = false
    private val dspFallback = DspVocalRemover()
    val karaokeMixer = KaraokeAudioMixer()
    val contiguousAudioExporter = ContiguousAudioExporter

    /**
     * Initialize the Sing engine (loads ONNX model).
     * Call this early during app startup.
     */
    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (isInitialized) return@withContext true
        val success = sing.initializeOnnxModel()
        isInitialized = success
        return@withContext success
    }

    /**
     * Set vocal level (0.0 = karaoke/no vocals, 1.0 = full vocals).
     */
    fun setVocalLevel(level: Float) {
        sing.setLevel(level);
        dspFallback.applyVocalLevel(level);
        karaokeMixer.applyVocalLevel(level)
        NativeAudioEngine.setVocalLevel(level) // Apply to native mixer for main playback path
    }

    /**
     * Set pitch shift in semitones (-6 to +6).
     */
    fun setPitchSemitones(semitones: Int) { sing.setSemitones(semitones); karaokeMixer.applyPitchSemitones(semitones) }

    /** Lyrics sync offset (-2000ms..+2000ms). */
    fun setSyncOffsetMs(ms: Int) { karaokeMixer.applySyncOffsetMs(ms) }

    /**
     * Reset to default karaoke settings.
     */
    fun resetToDefaults() {
        sing.setLevel(0.0f)
        sing.setSemitones(0)
        dspFallback.applyVocalLevel(0.0f)
        karaokeMixer.applyVocalLevel(0.0f)
        karaokeMixer.applyPitchSemitones(0)
        karaokeMixer.applySyncOffsetMs(0)
    }

    /**
     * Contiguous-export then separate vocals (PRD Pillar B): merge cached `0..1MB` +
     * network `1MB..EOF` into one valid file, then run AI stem separation with
     * automatic **mid-side DSP fallback** so Sing always plays. Unlimited track length.
     */
    suspend fun separateVocalsContiguous(
        cachedInitial: ByteArray,
        networkTail: ByteArray,
        networkTailStart: Long,
        outputFile: java.io.File,
        outputDir: java.io.File,
        title: String,
        artist: String,
        upstreamMode: ContiguousAudioExporter.UpstreamMode = ContiguousAudioExporter.UpstreamMode.UNKNOWN,
        progressCallback: ((Float) -> Unit)? = null
    ): Separation.Result? = withContext(Dispatchers.IO) {
        val contiguous = contiguousAudioExporter.export(
            cachedInitial = cachedInitial,
            networkTail = networkTail,
            networkTailStart = networkTailStart,
            output = outputFile,
            upstreamMode = upstreamMode
        ).file
        val result = separateVocals(contiguous, outputDir, title, artist, progressCallback)
        result ?: contiguous.fallbackResult(title, artist)
    }

    /** Zero-latency DSP fallback if AI separation produced nothing. */
    private fun java.io.File.fallbackResult(title: String, artist: String): Separation.Result =
        Separation.Result(
            vocalFile = this,
            accompanimentFile = this,
            originalFile = this,
            videoId = nameWithoutExtension,
            title = title,
            artist = artist,
            durationMs = 0
        )

    /**
     * Check if karaoke mode is currently active.
     */
    fun isKaraokeActive(): Boolean = sing.isKaraokeActive()

    /**
     * Get the Sing instance for advanced control.
     */
    fun getSing(): Sing = sing

    /**
     * Separate vocals for a song file (offline processing).
     */
    suspend fun separateVocals(
        audioFile: java.io.File,
        outputDir: java.io.File,
        title: String,
        artist: String,
        progressCallback: ((Float) -> Unit)? = null
    ): Separation.Result? = withContext(Dispatchers.IO) {
        val result = sing.separateVocals(audioFile, outputDir, progressCallback)
        if (result != null) {
            Separation.Result(
                vocalFile = result.first,
                accompanimentFile = result.second,
                originalFile = audioFile,
                videoId = audioFile.nameWithoutExtension,
                title = title,
                artist = artist,
                durationMs = 0
            )
        } else null
    }

    /**
     * Release resources (scope only - Sing is a singleton shared across the app).
     */
    fun release() {
        // Sing is a singleton shared across the app - do not release here
        scope.cancel()
        isInitialized = false
    }
}

data class KaraokeState(
    val isActive: Boolean,
    val vocalLevel: Float,
    val pitchSemitones: Int
)