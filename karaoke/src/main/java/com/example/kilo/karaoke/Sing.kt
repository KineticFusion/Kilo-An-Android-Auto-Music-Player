package com.example.kilo.karaoke

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSourceFactory
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Sing: Karaoke manager with on-device vocal separation (Spleeter 2-stems via ONNX).
 * Follows Prism's architecture:
 * - Three separation modes: FULL (both networks), LIGHT (vocals only), QUICK (center channel, no ONNX)
 * - Lazy ONNX model loading - only when user attempts separation
 * - QUICK mode works immediately without any model download
 * - Background separation with progress callbacks
 * - Real-time vocal level control during playback via RealTimeVocalProcessor
 */
sealed class KaraokeEngineState {
    object DspActive : KaraokeEngineState()
    data class DownloadingModel(val progress: Float) : KaraokeEngineState()
    data class AiSeparating(val progress: Float) : KaraokeEngineState()
    data class AiReady(val instrumentalPath: String, val vocalsPath: String) : KaraokeEngineState()
}

sealed class KaraokeModelState {
    object NotDownloaded : KaraokeModelState()
    data class Downloading(val progressPercent: Int, val downloadedMb: Float, val totalMb: Float) : KaraokeModelState()
    data class Ready(val sizeMb: Float) : KaraokeModelState()
    data class Error(val message: String) : KaraokeModelState()
}

object KaraokeModelCatalog {
    val engines: List<KaraokeModelEngine> = KaraokeModelEngine.entries
    val overlaps: List<SeparationOverlap> = SeparationOverlap.entries
}

@UnstableApi
class Sing(
    private val context: Context
) : RealTimeVocalProcessor.Source {

    companion object {
        @Volatile
        private var INSTANCE: Sing? = null

        /** Get or create the singleton Sing instance for the application context. */
        fun getInstance(context: Context): Sing {
            val existing = INSTANCE
            if (existing != null) return existing
            synchronized(this) {
                return INSTANCE ?: Sing(context.applicationContext).also { INSTANCE = it }
            }
        }

        /** Clear the singleton instance (for testing or reset). */
        fun clearInstance() {
            INSTANCE?.release()
            INSTANCE = null
        }

        private const val TAG = "KiloSing"
    }

    /** Separation quality modes, best first */
    enum class SeparationMode {
        /** Both vocals and accompaniment networks (highest quality, needs model) */
        FULL,
        /** Vocals network only (good quality, needs model) */
        LIGHT,
        /** Center channel extraction (works immediately, no model needed) */
        QUICK
    }

    // State
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on

    private val _level = MutableStateFlow(0f) // 0 = karaoke (no vocals), 1 = original
    val level: StateFlow<Float> = _level

    private val _semitones = MutableStateFlow(0)
    val semitones: StateFlow<Int> = _semitones

    private val _currentLyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val currentLyrics: StateFlow<List<LyricLine>> = _currentLyrics

    private val _currentLineIndex = MutableStateFlow(0)
    val currentLineIndex: StateFlow<Int> = _currentLineIndex

    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording

    private val _recordingProgress = MutableStateFlow(0f)
    val recordingProgress: StateFlow<Float> = _recordingProgress

    private val _lastRecording = MutableStateFlow<File?>(null)
    val lastRecording: StateFlow<File?> = _lastRecording

    // Model state - separate from separation availability
    private val _onnxModelLoaded = MutableStateFlow(false)
    val onnxModelLoaded: StateFlow<Boolean> = _onnxModelLoaded

    private val _onnxModelLoading = MutableStateFlow(false)
    val onnxModelLoading: StateFlow<Boolean> = _onnxModelLoading

    // Current separation mode (starts at QUICK, upgrades when ONNX loads)
    private val _separationMode = MutableStateFlow(SeparationMode.QUICK)
    val separationMode: StateFlow<SeparationMode> = _separationMode

    // Real-time vocal processor for karaoke during normal playback
    private var realTimeVocalProcessor: RealTimeVocalProcessor? = null

    // Audio processors for the separate karaoke player (pre-separated stems)
    private var vocalStemProcessor: SingDsp.VocalStemProcessor? = null
    private var pitchShiftProcessor: SingDsp.PitchShiftProcessor? = null

    private val _engineState = MutableStateFlow<KaraokeEngineState>(KaraokeEngineState.DspActive)
    val engineState: StateFlow<KaraokeEngineState> = _engineState

    val separationProgress: StateFlow<KaraokeSeparationProgress>
        get() = _karaokeAudioProcessor.separationProgress

    private val prefs by lazy { context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE) }

    private val _selectedEngine = MutableStateFlow(KaraokeModelEngine.fromId(null))
    val selectedEngine: StateFlow<KaraokeModelEngine> = _selectedEngine

    private val _separationOverlap = MutableStateFlow(SeparationOverlap.fromId(null))
    val separationOverlap: StateFlow<SeparationOverlap> = _separationOverlap

    private val _modelStates = MutableStateFlow<Map<KaraokeModelEngine, KaraokeModelState>>(emptyMap())
    val modelStates: StateFlow<Map<KaraokeModelEngine, KaraokeModelState>> = _modelStates

    private val _modelState = MutableStateFlow<KaraokeModelState>(KaraokeModelState.NotDownloaded)
    val modelState: StateFlow<KaraokeModelState> = _modelState

    // Mid-Side vocal removal processor for main ExoPlayer (stereo tracks without pre-separated stems)
    private var midSideVocalRemovalProcessor: SingDsp.MidSideVocalRemovalProcessor? = null
    val stemStore: VocalStemStore = VocalStemStore(context.applicationContext.filesDir)
    private val spleeterModelManager = SpleeterModelManager(context.applicationContext)
    private val ovrModelManager = OwnVocalRemoverModelManager(context.applicationContext)
    private val pacePrefs by lazy { context.getSharedPreferences("kilo_sing_pace", Context.MODE_PRIVATE) }
    private var ortEnv: OrtEnvironment? = null
    private var vocalsSession: OrtSession? = null
    private var accompanimentSession: OrtSession? = null
    private var ovrSession: OrtSession? = null
    private var ovrSessionEngine: KaraokeModelEngine? = null

    private val _karaokeAudioProcessor: KaraokeAudioProcessor by lazy {
        KaraokeAudioProcessor().apply {
            vocalLevel = _level.value
            backingLevel = _accompanimentLevel.value
            isSingModeActive = _on.value
        }
    }

    fun getKaraokeAudioProcessor(): KaraokeAudioProcessor = _karaokeAudioProcessor

    /** Get the MidSideVocalRemovalProcessor for attaching to main ExoPlayer audio chain */
    fun getMidSideVocalRemovalProcessor(): SingDsp.MidSideVocalRemovalProcessor {
        if (midSideVocalRemovalProcessor == null) {
            midSideVocalRemovalProcessor = SingDsp.MidSideVocalRemovalProcessor(
                vocalLevel = _level.value,
                accompanimentLevel = _accompanimentLevel.value
            )
        }
        return midSideVocalRemovalProcessor!!
    }

    // Vocal separator for offline processing
    private val vocalSeparator = VocalSeparator(context)

    // Karaoke recorder for saving performances
    private val karaokeRecorder = KaraokeRecorder(context) { _karaokeAudioProcessor }

    // Stem repository for accessing separated vocals
    private val stemRepository = StemRepository(StemStore.get(context).stemDao())

    // Current playback state (from main player) - thread-safe via @Volatile backing fields
    @Volatile private var _currentVideoId: String? = null
    @Volatile private var _currentPositionUs: Long = 0

    // Internal
    private val scope = CoroutineScope(Dispatchers.Default)

    init {
        // Initialize real-time vocal processor
        realTimeVocalProcessor = RealTimeVocalProcessor(context, stemRepository, scope).apply {
            setSource(this@Sing)
        }
        _selectedEngine.value = KaraokeModelEngine.fromId(prefs.getString("karaoke_selected_engine", KaraokeModelEngine.MDX_KARA_2.id))
        _separationOverlap.value = SeparationOverlap.fromId(prefs.getString("karaoke_separation_overlap", SeparationOverlap.FAST_25.id))
        refreshModelState()
    }

    fun selectEngine(engine: KaraokeModelEngine) {
        val previous = _selectedEngine.value
        prefs.edit().putString("karaoke_selected_engine", engine.id).apply()
        _selectedEngine.value = engine
        if (previous != engine) {
            vocalSeparator.closeSession()
            vocalSeparator.clearCachedStems(File(context.cacheDir, "karaoke_stems"))
        }
        _onnxModelLoaded.value = false
        _separationMode.value = SeparationMode.QUICK
        _karaokeAudioProcessor.clearAiStems()
        _engineState.value = KaraokeEngineState.DspActive
        _modelState.value = _modelStates.value[engine] ?: KaraokeModelState.NotDownloaded
    }

    fun setSeparationOverlap(overlap: SeparationOverlap) {
        prefs.edit().putString("karaoke_separation_overlap", overlap.id).apply()
        _separationOverlap.value = overlap
    }

    fun refreshModelState() {
        val map = mutableMapOf<KaraokeModelEngine, KaraokeModelState>()
        val spleeterMb = spleeterModelManager.sizeMb()
        KaraokeModelEngine.entries.forEach { engine ->
            if (engine == KaraokeModelEngine.DSP_ONLY) {
                map[engine] = KaraokeModelState.Ready(0f)
            } else if (spleeterMb != null) {
                map[engine] = KaraokeModelState.Ready(spleeterMb)
            } else {
                spleeterModelManager.cleanupTemp()
                ovrModelManager.cleanupTemp(engine)
                vocalSeparator.cleanupLeftoverTemp(engine)
                map[engine] = KaraokeModelState.NotDownloaded
            }
        }
        _modelStates.value = map
        _modelState.value = map[_selectedEngine.value] ?: KaraokeModelState.NotDownloaded
    }

    fun updateModelState(engine: KaraokeModelEngine, state: KaraokeModelState) {
        val updated = _modelStates.value.toMutableMap().apply { put(engine, state) }
        _modelStates.value = updated
        if (engine == _selectedEngine.value) {
            _modelState.value = state
        }
    }

    fun updateModelState(state: KaraokeModelState) {
        updateModelState(_selectedEngine.value, state)
    }

    fun downloadModelBlocking(
        engine: KaraokeModelEngine = _selectedEngine.value,
        onProgress: (Int, Float, Float) -> Unit,
        onCallCreated: (okhttp3.Call?) -> Unit
    ): Result<Float> {
        val res = spleeterModelManager.downloadAndInstall(onProgress, onCallCreated)
        res.onSuccess { sizeMb ->
            updateModelState(engine, KaraokeModelState.Ready(sizeMb))
        }.onFailure { err ->
            updateModelState(engine, KaraokeModelState.Error(err.message ?: "Download failed"))
        }
        return res
    }

    fun cancelModelDownloadCleanup(engine: KaraokeModelEngine = _selectedEngine.value) {
        ovrModelManager.cleanupTemp(engine)
        spleeterModelManager.cleanupTemp()
        vocalSeparator.cleanupLeftoverTemp(engine)
        updateModelState(engine, KaraokeModelState.NotDownloaded)
    }

    fun deleteModelAndStems(engine: KaraokeModelEngine = _selectedEngine.value, stemsCacheDir: File?) {
        closeSpleeterSessions()
        ovrModelManager.delete(engine)
        spleeterModelManager.delete()
        stemStore.clear()
        vocalSeparator.deleteModelAndStems(engine, stemsCacheDir)
        _onnxModelLoaded.value = false
        _separationMode.value = SeparationMode.QUICK
        _karaokeAudioProcessor.clearAiStems()
        _engineState.value = KaraokeEngineState.DspActive
        updateModelState(engine, KaraokeModelState.NotDownloaded)
    }

    /**
     * Get the real-time vocal processor for attaching to the main ExoPlayer.
     * This enables karaoke mode during normal playback without pre-separated stems.
     */
    fun getRealTimeVocalProcessor(): RealTimeVocalProcessor? = realTimeVocalProcessor

    /**
     * Get the current separation mode. QUICK works immediately; FULL/LIGHT require ONNX model.
     */
    fun getSeparationMode(): SeparationMode = _separationMode.value

    /**
     * Check if high-quality separation (FULL/LIGHT) is available.
     */
    fun isHighQualityAvailable(): Boolean = _onnxModelLoaded.value

    /**
     * Initialize the ONNX model for high-quality separation (FULL/LIGHT modes).
     * This is LAZY - only call when user actually wants AI-powered separation.
     * QUICK mode (center channel) works without this.
     * @return true if model loaded successfully, false if fallback to QUICK
     */
    suspend fun initializeOnnxModel(onDownloadProgress: ((Float) -> Unit)? = null): Boolean {
        if (_onnxModelLoaded.value) return true
        if (_onnxModelLoading.value) {
            // Wait for ongoing initialization with safety timeout
            var waitAttempts = 0
            while (_onnxModelLoading.value && waitAttempts < 100) {
                kotlinx.coroutines.delay(50)
                waitAttempts++
            }
            if (_onnxModelLoading.value) {
                Log.w(TAG, "ONNX model loading timed out - using QUICK mode")
                _onnxModelLoading.value = false
                _separationMode.value = SeparationMode.QUICK
                return false
            }
            return _onnxModelLoaded.value
        }

        _onnxModelLoading.value = true
        return try {
            val engine = _selectedEngine.value
            val success = vocalSeparator.initialize(engine, onDownloadProgress)
            _onnxModelLoaded.value = success
            if (success) {
                _separationMode.value = SeparationMode.FULL
                refreshModelState()
                Log.i(TAG, "ONNX model loaded - high-quality separation available (FULL mode)")
            } else {
                Log.w(TAG, "ONNX model failed to load - using QUICK mode (center channel extraction)")
                _separationMode.value = SeparationMode.QUICK
            }
            success
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing ONNX model", e)
            _onnxModelLoaded.value = false
            _separationMode.value = SeparationMode.QUICK
            false
        } finally {
            _onnxModelLoading.value = false
        }
    }

    /**
     * Set separation mode. If requesting FULL/LIGHT but ONNX not loaded, will attempt to load it.
     */
    suspend fun setSeparationMode(mode: SeparationMode): SeparationMode {
        if (mode == SeparationMode.QUICK) {
            _separationMode.value = SeparationMode.QUICK
            return SeparationMode.QUICK
        }

        // For FULL/LIGHT, ensure ONNX is loaded
        val success = initializeOnnxModel()
        if (success) {
            _separationMode.value = mode
            return mode
        } else {
            _separationMode.value = SeparationMode.QUICK
            return SeparationMode.QUICK
        }
    }

    fun setOn(on: Boolean) {
        _on.value = on
        _karaokeAudioProcessor.setSingMode(on)
        if (!on) {
            _engineState.value = KaraokeEngineState.DspActive
        }
    }

    fun setSingMode(active: Boolean) = setOn(active)

    fun setLevel(v: Float) {
        val clamped = v.coerceIn(0f, 1f)
        _level.value = clamped
        _karaokeAudioProcessor.vocalLevel = clamped
        vocalStemProcessor?.setVocalLevel(clamped)
        midSideVocalRemovalProcessor?.setVocalLevel(clamped)
    }

    private fun paceOf(quality: StemQuality): Double? =
        pacePrefs.getFloat(quality.name, 0f).takeIf { it > 0f }?.toDouble()

    private fun recordPace(quality: StemQuality, speed: Double) {
        pacePrefs.edit().putFloat(quality.name, SeparationPace.blend(paceOf(quality), speed).toFloat()).apply()
    }

    private fun closeSpleeterSessions() {
        vocalsSession?.let { runCatching { it.close() } }
        accompanimentSession?.let { runCatching { it.close() } }
        ovrSession?.let { runCatching { it.close() } }
        vocalsSession = null
        accompanimentSession = null
        ovrSession = null
        ovrSessionEngine = null
    }

    private fun ensureOvrSession(engine: KaraokeModelEngine): Pair<OrtEnvironment, OrtSession> {
        val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
        if (ovrSession != null && ovrSessionEngine == engine) {
            return env to ovrSession!!
        }
        ovrSession?.let { runCatching { it.close() } }
        val session = env.createSession(ovrModelManager.modelFile(engine).path, createOrtOptions())
        ovrSession = session
        ovrSessionEngine = engine
        return env to session
    }

    private fun runOvrPass(
        videoId: String,
        audioFile: File,
        engine: KaraokeModelEngine,
        targetStore: VocalStemStore,
        onProgress: (Float) -> Unit
    ): Boolean {
        val uri = Uri.fromFile(audioFile)
        val (env, session) = ensureOvrSession(engine)
        var rate = 0
        var totalFrames = 1L

        targetStore.delete(videoId)
        targetStore.pcmFile(videoId).createNewFile()

        val written = AudioStreamDecoder(context, uri).use { dec ->
            val first = dec.readChunk() ?: return false
            rate = dec.sampleRate
            totalFrames = dec.totalFrames.coerceAtLeast(1L)
            targetStore.writeMeta(videoId, VocalStemStore.StemMeta(rate, totalFrames))

            val backResampler = SincResampler(2, SpleeterEngine.SAMPLE_RATE, rate)
            val ovr = OwnVocalRemoverEngine(env, session)
            val queue = DecodedChunkQueue(dec, first, SincResampler(2, rate, SpleeterEngine.SAMPLE_RATE))
            var framesWritten = 0L

            BufferedOutputStream(FileOutputStream(targetStore.pcmFile(videoId)), 1 shl 16).use { out ->
                val pcmBytes = ByteArray(16 * 1024)
                fun writeStereo(samples: FloatArray) {
                    var i = 0
                    val frames = samples.size / 2
                    while (i < frames * 2) {
                        var n = 0
                        while (n < pcmBytes.size && i < frames * 2) {
                            val s = (samples[i] * 32767f).toInt().coerceIn(-32768, 32767)
                            pcmBytes[n] = s.toByte()
                            pcmBytes[n + 1] = (s shr 8).toByte()
                            n += 2
                            i++
                        }
                        out.write(pcmBytes, 0, n)
                    }
                    framesWritten += frames
                }
                try {
                    while (activeSeparationId == videoId) {
                        val in44 = queue.next() ?: break
                        val vocals44 = ovr.feed(in44)
                        if (vocals44.isNotEmpty()) {
                            val vocalsOut = backResampler.push(vocals44)
                            if (vocalsOut.isNotEmpty()) {
                                writeStereo(vocalsOut)
                                out.flush()
                                onProgress((framesWritten.toFloat() / totalFrames).coerceIn(0f, 0.99f))
                            }
                        }
                    }
                } finally {
                    queue.stop()
                }
                if (activeSeparationId == videoId) {
                    writeStereo(backResampler.push(ovr.finish()))
                    writeStereo(backResampler.finish())
                }
            }
            framesWritten
        }
        if (activeSeparationId != videoId) {
            targetStore.delete(videoId)
            return false
        }
        targetStore.writeMeta(
            videoId,
            VocalStemStore.StemMeta(rate, written, complete = true, quality = engine.id)
        )
        return true
    }

    private fun createOrtOptions(): OrtSession.SessionOptions = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(minOf(6, Runtime.getRuntime().availableProcessors()).coerceAtLeast(2))
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        addConfigEntry("session.intra_op.allow_spinning", "0")
        setCPUArenaAllocator(true)
        setMemoryPatternOptimization(true)
    }

    /** Explicitly release ONNX native memory when Live Mashup Deck / Sing Mode closes. */
    fun releaseAiSessions() {
        runCatching { vocalsSession?.close() }
        runCatching { accompanimentSession?.close() }
        runCatching { ovrSession?.close() }
        vocalsSession = null
        accompanimentSession = null
        ovrSession = null
    }

    /** Pre-warms the ONNX vocals session on a background thread so Sing Mode activates immediately. */
    fun prewarmAiSessionIfReady() {
        if (_selectedEngine.value == KaraokeModelEngine.DSP_ONLY) return
        if (!spleeterModelManager.isReady() || vocalsSession != null) return
        scope.launch {
            runCatching { ensureSpleeterSessions(StemQuality.LIGHT) }
        }
    }

    private fun ensureSpleeterSessions(quality: StemQuality): Pair<OrtSession?, OrtSession?> {
        if (quality == StemQuality.QUICK) return null to null
        val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
        val v = vocalsSession ?: env.createSession(
            spleeterModelManager.vocalsModelFile().path,
            createOrtOptions()
        ).also { vocalsSession = it }
        val a = if (quality == StemQuality.FULL) {
            accompanimentSession ?: env.createSession(
                spleeterModelManager.accompanimentModelFile().path,
                createOrtOptions()
            ).also { accompanimentSession = it }
        } else accompanimentSession
        return v to a
    }

    @Volatile
    private var activeSeparationId: String? = null

    private fun runSeparationPass(
        videoId: String,
        audioFile: File,
        quality: StemQuality,
        targetStore: VocalStemStore,
        onProgress: (Float) -> Unit
    ): Boolean {
        val uri = Uri.fromFile(audioFile)
        val (vocalsNet, accNet) = ensureSpleeterSessions(quality)
        val env = if (quality == StemQuality.QUICK) null else ortEnv
        var leastQuality = quality
        var activeQuality = quality
        var rate = 0
        var totalFrames = 1L

        fun decodeAndProcess(
            dec: AudioStreamDecoder,
            firstChunk: FloatArray,
            outFile: File,
            instOutFile: File,
            frameLimit: Long,
            earlierFrames: Long
        ): Long {
            val backResampler = SincResampler(2, SpleeterEngine.SAMPLE_RATE, rate)
            val instBackResampler = SincResampler(2, SpleeterEngine.SAMPLE_RATE, rate)
            val engine = SpleeterEngine(env, vocalsNet, accNet)
            engine.quality = activeQuality
            if (quality != StemQuality.QUICK) {
                engine.onChunkComplete = { _, totalMs ->
                    val ran = engine.lastRanQuality
                    if (ran != StemQuality.QUICK) {
                        recordPace(ran, SeparationPace.speed(SpleeterEngine.CHUNK_SECONDS, totalMs))
                    }
                    if (ran.ordinal > leastQuality.ordinal) leastQuality = ran
                    val next = SeparationPace.choose(true, paceOf(StemQuality.FULL), paceOf(StemQuality.LIGHT))
                    if (next != StemQuality.QUICK) {
                        engine.quality = next
                        activeQuality = next
                    }
                }
            }
            val queue = DecodedChunkQueue(dec, firstChunk, SincResampler(2, rate, SpleeterEngine.SAMPLE_RATE))
            var written = 0L
            BufferedOutputStream(FileOutputStream(outFile), 1 shl 16).use { out ->
                BufferedOutputStream(FileOutputStream(instOutFile), 1 shl 16).use { instOut ->
                    val pcmBytes = ByteArray(16 * 1024)
                    fun writeStereoTo(stream: BufferedOutputStream, samples: FloatArray, cap: Long, currentWritten: Long): Long {
                        var i = 0
                        val frames = minOf(samples.size / 2L, cap - currentWritten).toInt().coerceAtLeast(0)
                        while (i < frames * 2) {
                            var n = 0
                            while (n < pcmBytes.size && i < frames * 2) {
                                val s = (samples[i] * 32767f).toInt().coerceIn(-32768, 32767)
                                pcmBytes[n] = s.toByte()
                                pcmBytes[n + 1] = (s shr 8).toByte()
                                n += 2
                                i++
                            }
                            stream.write(pcmBytes, 0, n)
                        }
                        return frames.toLong()
                    }
                    var instWritten = 0L
                    try {
                        while (written < frameLimit && activeSeparationId == videoId) {
                            val in44 = queue.next() ?: break
                            val (vocals44, inst44) = engine.feedPair(in44)
                            val vocalsOut = backResampler.push(vocals44)
                            val instOutSamples = instBackResampler.push(inst44)
                            if (vocalsOut.isNotEmpty()) {
                                written += writeStereoTo(out, vocalsOut, frameLimit, written)
                                instWritten += writeStereoTo(instOut, instOutSamples, frameLimit, instWritten)
                                out.flush()
                                instOut.flush()
                                onProgress(((earlierFrames + written).toFloat() / totalFrames).coerceIn(0f, 0.99f))
                            }
                        }
                    } finally {
                        queue.stop()
                    }
                    if (written < frameLimit && activeSeparationId == videoId) {
                        val decodedCap = minOf(queue.decodedFrames, frameLimit)
                        val (finVoc44, finInst44) = engine.finishPair()
                        written += writeStereoTo(out, backResampler.push(finVoc44), decodedCap, written)
                        written += writeStereoTo(out, backResampler.finish(), decodedCap, written)
                        instWritten += writeStereoTo(instOut, instBackResampler.push(finInst44), decodedCap, instWritten)
                        instWritten += writeStereoTo(instOut, instBackResampler.finish(), decodedCap, instWritten)
                        if (written < decodedCap) {
                            written += writeStereoTo(out, FloatArray(((decodedCap - written) * 2).toInt()), decodedCap, written)
                        }
                        if (instWritten < decodedCap) {
                            instWritten += writeStereoTo(instOut, FloatArray(((decodedCap - instWritten) * 2).toInt()), decodedCap, instWritten)
                        }
                    }
                }
            }
            return written
        }

        targetStore.delete(videoId)
        targetStore.pcmFile(videoId).createNewFile()
        targetStore.instFile(videoId).createNewFile()

        var splitFrame = 0L
        var tailFrames = 0L
        val curUs = _currentPositionUs
        if (_currentVideoId == videoId && curUs > 15_000_000L) {
            AudioStreamDecoder(context, uri).use { dec ->
                dec.seekToUs(curUs + if (quality == StemQuality.QUICK) 1_000_000L else 6_000_000L)
                val first = dec.readChunk()
                if (first != null) {
                    rate = dec.sampleRate
                    totalFrames = dec.totalFrames.coerceAtLeast(1L)
                    splitFrame = dec.firstFrame
                    if (splitFrame > 0L) {
                        targetStore.writeMeta(videoId, VocalStemStore.StemMeta(rate, totalFrames, startFrame = splitFrame))
                        tailFrames = decodeAndProcess(
                            dec,
                            first,
                            targetStore.pcmFromFile(videoId),
                            targetStore.instFromFile(videoId),
                            Long.MAX_VALUE,
                            0L
                        )
                    }
                }
            }
        }
        val headFrames = AudioStreamDecoder(context, uri).use { dec ->
            val first = dec.readChunk() ?: return false
            rate = dec.sampleRate
            if (splitFrame <= 0L) {
                splitFrame = 0L
                totalFrames = dec.totalFrames.coerceAtLeast(1L)
                targetStore.writeMeta(videoId, VocalStemStore.StemMeta(rate, totalFrames))
            }
            decodeAndProcess(
                dec,
                first,
                targetStore.pcmFile(videoId),
                targetStore.instFile(videoId),
                if (splitFrame > 0L) splitFrame else Long.MAX_VALUE,
                tailFrames
            )
        }
        if (activeSeparationId != videoId) {
            targetStore.delete(videoId)
            return false
        }
        val totalWritten = headFrames + tailFrames
        targetStore.writeMeta(
            videoId,
            VocalStemStore.StemMeta(rate, totalWritten, complete = true, quality = leastQuality.name, startFrame = splitFrame)
        )
        return true
    }

    /**
     * Stage 2: Attaches the OwnVocalRemover ONNX session to KaraokeAudioProcessor's
     * single-pipeline in-stream ring buffer worker (no second network stream or file decoder).
     */
    suspend fun startStemSeparationIfAvailable(
        videoId: String,
        audioFile: File?,
        outputDir: File,
        onBackgroundComplete: (() -> Unit)? = null
    ) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        activeSeparationId = videoId
        _karaokeAudioProcessor.setStemStore(stemStore)
        try {
            val engine = _selectedEngine.value
            if (engine == KaraokeModelEngine.DSP_ONLY) {
                _karaokeAudioProcessor.detachOnnxSession()
                _engineState.value = KaraokeEngineState.DspActive
                return@withContext
            }

            if (!spleeterModelManager.isReady()) {
                _engineState.value = KaraokeEngineState.DownloadingModel(0f)
                val dl = spleeterModelManager.downloadAndInstall(
                    onProgress = { pct, dlMb, totalMb ->
                        _engineState.value = KaraokeEngineState.DownloadingModel((pct / 100f).coerceIn(0f, 1f))
                        updateModelState(engine, KaraokeModelState.Downloading(pct, dlMb, totalMb))
                    }
                )
                if (dl.isFailure) {
                    _karaokeAudioProcessor.detachOnnxSession()
                    _engineState.value = KaraokeEngineState.DspActive
                    return@withContext
                }
                refreshModelState()
            }

            val (vocalsNet, accNet) = ensureSpleeterSessions(StemQuality.LIGHT)
            val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
            _onnxModelLoaded.value = true
            _separationMode.value = SeparationMode.LIGHT
            if (stemStore.hasDualComplete(videoId)) {
                _karaokeAudioProcessor.updateBackgroundSeparationProgress(
                    songId = videoId,
                    progressFraction = 1f,
                    estimatedRemainingSeconds = 0,
                    isComplete = true,
                    modelLabel = "Spleeter FP16 Fast"
                )
                _engineState.value = KaraokeEngineState.AiReady("store", "store")
                return@withContext
            }

            _engineState.value = KaraokeEngineState.AiSeparating(0.15f)
            _karaokeAudioProcessor.attachSpleeterSessions(
                env = env,
                vocalsSession = vocalsNet,
                accompanimentSession = accNet,
                modelLabel = "Spleeter FP16 Fast"
            ) { separated ->
                if (separated && _on.value) {
                    _engineState.value = KaraokeEngineState.AiReady("ring", "ring")
                }
            }

            if (audioFile != null && audioFile.exists() && audioFile.length() > 16_384L) {
                val startedMs = android.os.SystemClock.elapsedRealtime()
                _karaokeAudioProcessor.updateBackgroundSeparationProgress(
                    songId = videoId,
                    progressFraction = 0.05f,
                    estimatedRemainingSeconds = 8,
                    isComplete = false,
                    modelLabel = "Spleeter FP16 Fast"
                )
                val ok = runCatching {
                    runSeparationPass(videoId, audioFile, StemQuality.LIGHT, stemStore) { frac ->
                        val elapsedMs = (android.os.SystemClock.elapsedRealtime() - startedMs).coerceAtLeast(100L)
                        val etaSec = if (frac > 0.02f) {
                            (((elapsedMs / frac) * (1f - frac)) / 1000f).toInt().coerceAtLeast(1)
                        } else 8
                        _karaokeAudioProcessor.updateBackgroundSeparationProgress(
                            songId = videoId,
                            progressFraction = frac.coerceIn(0.05f, 0.99f),
                            estimatedRemainingSeconds = etaSec,
                            isComplete = false,
                            modelLabel = "Spleeter FP16 Fast"
                        )
                    }
                }.getOrDefault(false)
                if (ok && activeSeparationId == videoId) {
                    _karaokeAudioProcessor.updateBackgroundSeparationProgress(
                        songId = videoId,
                        progressFraction = 1f,
                        estimatedRemainingSeconds = 0,
                        isComplete = true,
                        modelLabel = "Spleeter FP16 Fast"
                    )
                    _engineState.value = KaraokeEngineState.AiReady("store", "store")
                    onBackgroundComplete?.invoke()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "In-stream ONNX separation unavailable; keeping DSP vocal removal active", e)
            _karaokeAudioProcessor.detachOnnxSession()
            _engineState.value = KaraokeEngineState.DspActive
        }
    }

    fun cancelSeparation(videoId: String? = null) {
        val targetId = videoId?.takeIf { it.isNotBlank() } ?: activeSeparationId
        activeSeparationId = null
        if (!targetId.isNullOrBlank()) {
            BackgroundVocalStripper.cancelTrack(targetId)
            _karaokeAudioProcessor.updateBackgroundSeparationProgress(
                songId = targetId,
                progressFraction = 0f,
                estimatedRemainingSeconds = 0,
                isComplete = false,
                modelLabel = "Cancelled"
            )
        } else {
            BackgroundVocalStripper.cancelAll()
        }
        _karaokeAudioProcessor.detachOnnxSession()
        _engineState.value = KaraokeEngineState.DspActive
    }

    fun setSemitones(v: Int) {
        _semitones.value = v.coerceIn(-6, 6)
        pitchShiftProcessor?.setSemitones(_semitones.value)
    }

    fun setLyrics(lines: List<LyricLine>) {
        _currentLyrics.value = lines
    }

    fun updatePlaybackPosition(positionMs: Long) {
        val lines = _currentLyrics.value
        if (lines.isEmpty()) return
        var index = 0
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) {
                index = i
            } else break
        }
        _currentLineIndex.value = index
    }

    /**
     * Separate vocals from accompaniment for a song file (offline processing).
     * Uses current separation mode:
     * - QUICK: Center channel extraction (fast, no model, works immediately)
     * - LIGHT/FULL: AI-powered Spleeter 2-stems (needs ONNX model, higher quality)
     * @param audioFile Input audio file
     * @param outputDir Output directory for separated stems
     * @param progressCallback Progress callback (0.0 to 1.0)
     * @return Pair of (vocalsFile, accompanimentFile) or null on failure
     */
    suspend fun separateVocals(
        audioFile: File,
        outputDir: File,
        progressCallback: ((Float) -> Unit)? = null
    ): Pair<File, File>? {
        return vocalSeparator.separateVocals(audioFile, outputDir, _separationOverlap.value, progressCallback)
    }

    // ========================================================================
    // Recording
    // ========================================================================

    /**
     * Start recording the karaoke performance.
     * Captures microphone input and saves to MediaStore under "Music/Karaoke" with album="My Sung Songs"
     * @param songTitle Title of the song being sung
     * @param artist Artist name
     * @param onError Error callback
     * @return true if recording started successfully
     */
    suspend fun startRecording(
        songTitle: String,
        artist: String,
        onError: ((String) -> Unit)? = null
    ): Boolean = karaokeRecorder.startRecording(songTitle, artist, onError)

    /**
     * Stop recording and save to library.
     * @return Uri of the saved recording, or null on failure
     */
    suspend fun stopRecording(downloadTreeUri: Uri? = null): Uri? = karaokeRecorder.stopRecording(downloadTreeUri)

    /**
     * Get all karaoke recordings from the Downloads/Karaoke folder (or MediaStore fallback).
     */
    suspend fun getAllRecordings(downloadTreeUri: Uri? = null): List<KaraokeRecording> = karaokeRecorder.getAllRecordings(downloadTreeUri)

    /**
     * Delete a karaoke recording.
     */
    suspend fun deleteRecording(recordingUri: Uri): Boolean = karaokeRecorder.deleteRecording(recordingUri)

    /**
     * Get recordings directory.
     */
    fun getRecordingsDir(): File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).let { File(it, "Kilo/Karaoke") }

    /**
     * List recording files on disk.
     */
    fun listRecordings(): List<File> {
        val dir = getRecordingsDir()
        val files = dir.listFiles { it.extension == "m4a" || it.extension == "mp4" }
        return files?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    /**
     * Delete a recording file.
     */
    fun deleteRecording(file: File): Boolean {
        val deleted = file.delete()
        if (deleted) {
            scope.launch {
                try {
                    context.contentResolver.delete(
                        android.provider.MediaStore.Audio.Media.getContentUri("external"),
                        "${android.provider.MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                        arrayOf(file.name)
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to remove from MediaStore", e)
                }
            }
        }
        return deleted
    }

    /**
     * Release resources.
     */
    fun release() {
        closeSpleeterSessions()
        vocalSeparator.release()
        karaokePlayer?.release()
        karaokePlayer = null
        vocalStemProcessor = null
        pitchShiftProcessor = null
        midSideVocalRemovalProcessor = null
        realTimeVocalProcessor = null
    }

    /**
     * Create or get the karaoke ExoPlayer for playing separated stems.
     * This player has the VocalStemProcessor and PitchShiftProcessor attached
     * for real-time vocal level and pitch control.
     * @param vocalsFile The separated vocals WAV file
     * @param accompanimentFile The separated accompaniment WAV file
     * @return ExoPlayer configured for karaoke playback, or null on failure
     */
    fun createKaraokePlayer(vocalsFile: File, accompanimentFile: File): ExoPlayer? {
        // Release existing player if any
        karaokePlayer?.release()

        // Create the audio processors
        vocalStemProcessor = SingDsp.VocalStemProcessor(
            vocalLevel = _level.value,
            accompanimentLevel = _accompanimentLevel.value
        )
        pitchShiftProcessor = SingDsp.PitchShiftProcessor(
            semitones = _semitones.value
        )

        // Build ExoPlayer with custom audio processors via RenderersFactory
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder()
                    .setAudioProcessors(arrayOf(vocalStemProcessor!!, pitchShiftProcessor!!))
                    .setEnableFloatOutput(true)
                    .build()
            }
        }

        val player = ExoPlayer.Builder(context)
            .setRenderersFactory(renderersFactory)
            .build()

        // Create media sources for the two stem files
        // We use MergingMediaSource to combine them into stereo (left=vocals, right=accompaniment)
        val dataSourceFactory = DefaultDataSourceFactory(context)

        // Create MediaItems for the local WAV files using file:// URIs
        val vocalsMediaItem = MediaItem.fromUri(Uri.fromFile(vocalsFile).toString())
        val accMediaItem = MediaItem.fromUri(Uri.fromFile(accompanimentFile).toString())

        val vocalsSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(vocalsMediaItem)
        val accSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(accMediaItem)

        // Merge them: left channel from vocals, right channel from accompaniment
        val mergedSource = MergingMediaSource(vocalsSource, accSource)

        player.setMediaSource(mergedSource)
        player.prepare()

        karaokePlayer = player
        return player
    }

    private var karaokePlayer: ExoPlayer? = null
    private var _accompanimentLevel = MutableStateFlow(1.0f)
    val accompanimentLevel: StateFlow<Float> = _accompanimentLevel

    /**
     * Get the current karaoke player (if playing separated stems).
     */
    fun getKaraokePlayer(): ExoPlayer? = karaokePlayer

    /**
     * Set accompaniment level for karaoke mixing (0.0 = mute backing, 1.0 = full backing).
     */
    fun setAccompanimentLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _accompanimentLevel.value = clamped
        _karaokeAudioProcessor.backingLevel = clamped
        vocalStemProcessor?.setAccompanimentLevel(clamped)
        midSideVocalRemovalProcessor?.setAccompanimentLevel(clamped)
    }

    /**
     * Check if karaoke mode is active (vocal level < 1.0 or pitch shift != 0).
     */
    fun isKaraokeActive(): Boolean = _level.value < 1.0f || _semitones.value != 0

    // ========================================================================
    // RealTimeVocalProcessor.Source implementation
    // ========================================================================

    override val onNow: Boolean
        get() = _on.value

    override val vocalLevelNow: Float
        get() = _level.value

    override val currentVideoId: String?
        get() = _currentVideoId

    override val currentPositionUs: Long
        get() = _currentPositionUs

    /**
     * Called by the main playback pipeline when the current track changes.
     */
    fun onTrackChange(videoId: String?, positionUs: Long) {
        _currentVideoId = videoId
        _currentPositionUs = positionUs
    }

    /**
     * Called by the main playback pipeline on position updates.
     */
    fun onPositionUpdate(positionUs: Long) {
        _currentPositionUs = positionUs
    }
}

/**
 * Decodes and resamples audio chunks to 44.1 kHz on a background thread ahead of SpleeterEngine.
 */
private class DecodedChunkQueue(
    private val decoder: AudioStreamDecoder,
    firstChunk: FloatArray,
    private val toModelRate: SincResampler
) {
    private val queue = ArrayBlockingQueue<FloatArray>(AHEAD_CAPACITY)

    @Volatile
    private var stopped = false

    @Volatile
    private var decodeError: Throwable? = null

    @Volatile
    var decodedFrames: Long = 0L
        private set

    private val worker = Thread({
        Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT)
        try {
            var chunk: FloatArray? = firstChunk
            while (chunk != null && !stopped) {
                decodedFrames += chunk.size / 2
                enqueue(toModelRate.push(chunk))
                chunk = decoder.readChunk()
            }
            if (!stopped) enqueue(toModelRate.finish())
        } catch (_: InterruptedException) {
        } catch (t: Throwable) {
            decodeError = t
        } finally {
            if (!stopped) runCatching { enqueue(END_SENTINEL) }
        }
    }, "KiloSingDecode").apply { start() }

    private fun enqueue(samples: FloatArray) {
        while (!stopped) {
            if (queue.offer(samples, 100L, TimeUnit.MILLISECONDS)) return
        }
    }

    fun next(): FloatArray? {
        val item = queue.take()
        decodeError?.let { throw it }
        return if (item === END_SENTINEL) null else item
    }

    fun stop() {
        stopped = true
        worker.interrupt()
        worker.join()
    }

    private companion object {
        const val AHEAD_CAPACITY = 6
        val END_SENTINEL = FloatArray(0)
    }
}