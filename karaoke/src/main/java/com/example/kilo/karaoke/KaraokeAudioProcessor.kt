package com.example.kilo.karaoke

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Live progress and EMA-based ETA state for in-stream vocal separation.
 */
data class KaraokeSeparationProgress(
    val isSeparating: Boolean = false,
    val isInitialHandoffReady: Boolean = false,
    val progressFraction: Float = 0f,
    val estimatedRemainingSeconds: Int = 0,
    val modelLabel: String = ""
)

/**
 * Lock-free 30-second stereo ring buffer (48 kHz max) storing raw PCM alongside
 * in-stream ONNX-separated instrumental and vocal stems, tracked per 1024-frame block.
 */
class KaraokeRingBuffer(val capacity: Int = MAX_CAPACITY) {
    val blockCount: Int = (capacity / BLOCK_SIZE) + 1

    val rawL = FloatArray(capacity)
    val rawR = FloatArray(capacity)
    val instL = FloatArray(capacity)
    val instR = FloatArray(capacity)
    val vocL = FloatArray(capacity)
    val vocR = FloatArray(capacity)
    val isAiSeparated = BooleanArray(blockCount)

    val writeSampleCursor = AtomicLong(0L)
    val readSampleCursor = AtomicLong(0L)
    val processedSampleCursor = AtomicLong(0L)

    fun reset() {
        writeSampleCursor.set(0L)
        readSampleCursor.set(0L)
        processedSampleCursor.set(0L)
        java.util.Arrays.fill(isAiSeparated, false)
    }

    companion object {
        const val MAX_CAPACITY = 48_000 * 30 // 30 seconds at 48 kHz
        const val BLOCK_SIZE = 1024
    }
}

/**
 * Thread-safe ring buffer capturing the stereo backing PCM output of KaraokeAudioProcessor
 * while a karaoke recording is active, so KaraokeRecorder can mix it with microphone input.
 */
class BackingPcmTap(private val capacity: Int = 48_000 * 6) {
    private val left = FloatArray(capacity)
    private val right = FloatArray(capacity)
    private var writePos = 0L
    private var readPos = 0L
    @Volatile var sourceSampleRate: Int = 48_000
    private var resampPhase = 0.0

    @Synchronized
    fun clear() {
        writePos = 0L
        readPos = 0L
        resampPhase = 0.0
    }

    @Synchronized
    fun writeBatch(lArr: FloatArray, rArr: FloatArray, frames: Int, sampleRate: Int) {
        sourceSampleRate = sampleRate
        for (i in 0 until frames) {
            val idx = (writePos % capacity).toInt()
            left[idx] = lArr[i]
            right[idx] = rArr[i]
            writePos++
        }
        if (writePos - readPos > capacity) {
            readPos = writePos - capacity
            resampPhase = 0.0
        }
    }

    @Synchronized
    fun readResampled(outL: FloatArray, outR: FloatArray, frames: Int, targetSampleRate: Int) {
        val srcRate = sourceSampleRate.coerceAtLeast(8_000)
        // Emergency overrun guard only (> 1.2s) so normal ExoPlayer bursts never skip/stutter
        val maxLead = (srcRate * 1.2).toLong()
        val avail = writePos - readPos
        if (avail > maxLead) {
            readPos = writePos - (srcRate * 0.35).toLong()
            resampPhase = 0.0
        }

        if (srcRate == targetSampleRate) {
            for (i in 0 until frames) {
                if (readPos < writePos) {
                    val idx = (readPos % capacity).toInt()
                    outL[i] = left[idx]
                    outR[i] = right[idx]
                    readPos++
                } else {
                    outL[i] = 0f
                    outR[i] = 0f
                }
            }
            return
        }

        val step = srcRate.toDouble() / targetSampleRate.toDouble()
        for (i in 0 until frames) {
            val intStep = resampPhase.toLong()
            val curPos = readPos + intStep
            if (curPos + 1 < writePos) {
                val frac = (resampPhase - intStep).toFloat()
                val idx0 = (curPos % capacity).toInt()
                val idx1 = ((curPos + 1) % capacity).toInt()
                outL[i] = left[idx0] + (left[idx1] - left[idx0]) * frac
                outR[i] = right[idx0] + (right[idx1] - right[idx0]) * frac
                resampPhase += step
                val advance = resampPhase.toLong()
                if (advance > 0) {
                    readPos += advance
                    resampPhase -= advance.toDouble()
                }
            } else if (curPos < writePos) {
                val idx0 = (curPos % capacity).toInt()
                outL[i] = left[idx0]
                outR[i] = right[idx0]
                readPos = writePos
            } else {
                outL[i] = 0f
                outR[i] = 0f
            }
        }
    }
}

/**
 * Single-pipeline real-time karaoke AudioProcessor for ExoPlayer.
 * - ExoPlayer's queueInput(inputBuffer) is the sole source of decoded PCM.
 * - Incoming stereo frames are written into KaraokeRingBuffer.
 * - A single background coroutine runs ONNX separation on upcoming chunks in the ring buffer
 *   and writes (instL, instR, vocL, vocR) back into the same sample slots.
 * - Unseparated blocks fall back immediately to a 2-pole < 125 Hz bass-preserving Mid-Side canceller.
 */
@UnstableApi
class KaraokeAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var isSingModeActive: Boolean = false

    @Volatile
    var isKaraokeEnabled: Boolean = false

    @Volatile
    var useAiModel: Boolean = false

    @Volatile
    var useAiStems: Boolean = false

    @Volatile
    var vocalLevel: Float = 0.0f

    @Volatile
    var backingLevel: Float = 1.0f

    @Volatile
    private var sampleRate: Int = 48_000

    @Volatile
    private var channelCount: Int = 2

    @Volatile
    private var isFloatEncoding: Boolean = false

    val ringBuffer = KaraokeRingBuffer()

    // 64-sample (~1.5 ms) crossfade state when transitioning from clean original to AI stems
    private var aiFade: Float = 0f

    // Single-flight ONNX worker state
    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var workerJob: Job? = null

    @Volatile
    private var activeEnv: OrtEnvironment? = null

    @Volatile
    private var activeSession: OrtSession? = null

    @Volatile
    private var spleeterVocalsSession: OrtSession? = null

    @Volatile
    private var spleeterAccSession: OrtSession? = null

    @Volatile
    private var onChunkSeparated: ((Boolean) -> Unit)? = null

    @Volatile
    var totalTrackDurationMs: Long = 180_000L

    @Volatile
    private var activeModelLabel: String = ""

    @Volatile
    private var activeSongId: String? = null

    @Volatile
    private var backgroundSeparationSongId: String? = null

    @Volatile
    private var stemStore: VocalStemStore? = null

    @Volatile
    private var stemReader: VocalStemStore.StemReader? = null

    private val stemLock = Any()
    private val playbackFrameCursor = AtomicLong(0L)
    private var vocScratch = FloatArray(0)
    private var instScratch = FloatArray(0)
    private var vocResampledScratch = FloatArray(0)
    private var instResampledScratch = FloatArray(0)
    private var tapScratchL = FloatArray(0)
    private var tapScratchR = FloatArray(0)

    @Volatile
    private var recordingTap: BackingPcmTap? = null

    fun setRecordingTap(tap: BackingPcmTap?) {
        recordingTap = tap
    }

    fun getCurrentSampleRate(): Int = sampleRate

    @Volatile
    private var maxSongProgressFraction: Float = 0f

    @Volatile
    private var hasEverHandedOffForSong: Boolean = false

    @Volatile
    private var seekEpoch: Int = 0

    private val _separationProgress = MutableStateFlow(KaraokeSeparationProgress())
    val separationProgress: StateFlow<KaraokeSeparationProgress> = _separationProgress.asStateFlow()

    fun setStemStore(store: VocalStemStore?) {
        stemStore = store
    }

    fun updateBackgroundSeparationProgress(
        songId: String,
        progressFraction: Float,
        estimatedRemainingSeconds: Int,
        isComplete: Boolean,
        modelLabel: String
    ) {
        backgroundSeparationSongId = songId
        if (activeSongId != null && activeSongId != songId) return
        maxSongProgressFraction = maxOf(maxSongProgressFraction, progressFraction.coerceIn(0f, 1f))
        if (progressFraction > 0.02f || isComplete) hasEverHandedOffForSong = true
        _separationProgress.value = KaraokeSeparationProgress(
            isSeparating = !isComplete,
            isInitialHandoffReady = hasEverHandedOffForSong || isComplete,
            progressFraction = if (isComplete) 1f else maxSongProgressFraction,
            estimatedRemainingSeconds = if (isComplete) 0 else estimatedRemainingSeconds.coerceAtLeast(0),
            modelLabel = modelLabel
        )
        if (isComplete) {
            useAiStems = true
            synchronized(stemLock) {
                runCatching { stemReader?.close() }
                stemReader = stemStore?.openReader(songId)
            }
        } else {
            // Stop redundant live ring-buffer ONNX worker so background full-song separation gets 100% CPU
            stopOnnxWorker()
        }
    }

    private fun isBackgroundSeparationForActiveSong(): Boolean =
        !activeSongId.isNullOrBlank() && backgroundSeparationSongId == activeSongId

    fun setSingMode(active: Boolean) {
        isSingModeActive = active
        if (!active) {
            stopOnnxWorker()
            ringBuffer.reset()
            aiFade = 0f
            useAiStems = false
            _separationProgress.value = KaraokeSeparationProgress()
        } else {
            if (useAiModel) {
                _separationProgress.value = KaraokeSeparationProgress(
                    isSeparating = maxSongProgressFraction < 0.99f,
                    isInitialHandoffReady = hasEverHandedOffForSong,
                    progressFraction = maxSongProgressFraction.coerceAtLeast(0.05f),
                    estimatedRemainingSeconds = if (maxSongProgressFraction >= 0.99f) 0 else 2,
                    modelLabel = activeModelLabel
                )
            }
            ensureOnnxWorkerRunning()
        }
    }

    fun attachOnnxSession(
        env: OrtEnvironment,
        session: OrtSession,
        modelLabel: String = "",
        onSeparated: ((Boolean) -> Unit)? = null
    ) {
        activeEnv = env
        activeSession = session
        spleeterVocalsSession = null
        spleeterAccSession = null
        activeModelLabel = modelLabel
        onChunkSeparated = onSeparated
        useAiModel = true
        if (isSingModeActive) {
            if (!isBackgroundSeparationForActiveSong()) {
                _separationProgress.value = KaraokeSeparationProgress(
                    isSeparating = maxSongProgressFraction < 0.99f,
                    isInitialHandoffReady = hasEverHandedOffForSong,
                    progressFraction = maxSongProgressFraction.coerceAtLeast(0.05f),
                    estimatedRemainingSeconds = if (maxSongProgressFraction >= 0.99f) 0 else 2,
                    modelLabel = activeModelLabel
                )
            }
            ensureOnnxWorkerRunning()
        }
    }

    fun attachSpleeterSessions(
        env: OrtEnvironment,
        vocalsSession: OrtSession?,
        accompanimentSession: OrtSession?,
        modelLabel: String = "Spleeter 2-Stems FP16",
        onSeparated: ((Boolean) -> Unit)? = null
    ) {
        activeEnv = env
        activeSession = null
        spleeterVocalsSession = vocalsSession
        spleeterAccSession = accompanimentSession
        activeModelLabel = modelLabel
        onChunkSeparated = onSeparated
        useAiModel = vocalsSession != null
        if (isSingModeActive && useAiModel) {
            if (!isBackgroundSeparationForActiveSong()) {
                _separationProgress.value = KaraokeSeparationProgress(
                    isSeparating = maxSongProgressFraction < 0.99f,
                    isInitialHandoffReady = hasEverHandedOffForSong,
                    progressFraction = maxSongProgressFraction.coerceAtLeast(0.05f),
                    estimatedRemainingSeconds = if (maxSongProgressFraction >= 0.99f) 0 else 2,
                    modelLabel = activeModelLabel
                )
            }
            ensureOnnxWorkerRunning()
        }
    }

    fun detachOnnxSession() {
        useAiModel = false
        useAiStems = false
        activeSession = null
        spleeterVocalsSession = null
        spleeterAccSession = null
        activeEnv = null
        stopOnnxWorker()
        _separationProgress.value = KaraokeSeparationProgress()
    }

    fun resetRingBuffer() {
        seekEpoch++
        ringBuffer.reset()
        aiFade = 0f
        if (isBackgroundSeparationForActiveSong()) return
        if (useAiModel && isSingModeActive) {
            _separationProgress.value = KaraokeSeparationProgress(
                isSeparating = maxSongProgressFraction < 0.99f,
                isInitialHandoffReady = hasEverHandedOffForSong,
                progressFraction = maxSongProgressFraction.coerceAtLeast(0.05f),
                estimatedRemainingSeconds = if (hasEverHandedOffForSong) 1 else 2,
                modelLabel = activeModelLabel
            )
        } else {
            _separationProgress.value = KaraokeSeparationProgress()
        }
    }

    fun setTrackContext(songId: String?, positionMs: Long, newTimeline: Timeline? = null) {
        if (activeSongId != songId) {
            synchronized(stemLock) {
                runCatching { stemReader?.close() }
                stemReader = null
            }
            activeSongId = songId
            maxSongProgressFraction = 0f
            hasEverHandedOffForSong = false
            seekEpoch++
            ringBuffer.reset()
            aiFade = 0f
            if (!songId.isNullOrBlank() && stemStore?.hasDualComplete(songId) == true) {
                useAiStems = true
                backgroundSeparationSongId = songId
                maxSongProgressFraction = 1f
                hasEverHandedOffForSong = true
                _separationProgress.value = KaraokeSeparationProgress(
                    isSeparating = false,
                    isInitialHandoffReady = true,
                    progressFraction = 1f,
                    estimatedRemainingSeconds = 0,
                    modelLabel = activeModelLabel.ifBlank { "Spleeter FP16 Fast" }
                )
            } else if (backgroundSeparationSongId != songId) {
                useAiStems = false
            }
        }
        playbackFrameCursor.set((positionMs.coerceAtLeast(0L) * sampleRate.coerceAtLeast(8_000)) / 1000L)
    }

    fun timelineChanged(newTimeline: Timeline) {
        // No-op in single-pipeline ring-buffer mode
    }

    fun setAiStemFiles(instFile: File?, vocalsFile: File?, stemSampleRate: Int = 44100): Boolean = true

    fun seekAiStemMs(positionMs: Long) {
        playbackFrameCursor.set((positionMs.coerceAtLeast(0L) * sampleRate.coerceAtLeast(8_000)) / 1000L)
        resetRingBuffer()
        recordingTap?.clear()
    }

    fun clearAiStems() {
        useAiStems = false
        resetRingBuffer()
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount != 2) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount
        isFloatEncoding = enc == C.ENCODING_PCM_FLOAT
        ringBuffer.reset()
        aiFade = 0f
        return inputAudioFormat
    }

    override fun onFlush() {
        resetRingBuffer()
        recordingTap?.clear()
    }

    override fun onReset() {
        stopOnnxWorker()
        resetRingBuffer()
        recordingTap?.clear()
        aiFade = 0f
        useAiStems = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val tap = recordingTap
        if (!isSingModeActive || channelCount != 2) {
            if (tap != null && channelCount == 2) {
                val frameBytes = (if (isFloatEncoding) 4 else 2) * 2
                val frames = remaining / frameBytes
                if (frames > 0) {
                    if (tapScratchL.size < frames) {
                        tapScratchL = FloatArray(frames)
                        tapScratchR = FloatArray(frames)
                    }
                    val dup = inputBuffer.duplicate().order(inputBuffer.order())
                    for (f in 0 until frames) {
                        if (isFloatEncoding) {
                            tapScratchL[f] = dup.float.coerceIn(-1f, 1f)
                            tapScratchR[f] = dup.float.coerceIn(-1f, 1f)
                        } else {
                            tapScratchL[f] = dup.short / 32768f
                            tapScratchR[f] = dup.short / 32768f
                        }
                    }
                    tap.writeBatch(tapScratchL, tapScratchR, frames, sampleRate)
                }
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val frameBytes = (if (isFloatEncoding) 4 else 2) * 2
        val frames = remaining / frameBytes
        if (frames <= 0) return

        if (tap != null && tapScratchL.size < frames) {
            tapScratchL = FloatArray(frames)
            tapScratchR = FloatArray(frames)
        }

        val out = replaceOutputBuffer(frames * frameBytes)
        val cap = ringBuffer.capacity
        val blockSize = KaraokeRingBuffer.BLOCK_SIZE
        val vGain = if (vocalLevel <= 0.02f) 0f else vocalLevel.coerceIn(0f, 1f)
        val bGain = backingLevel.coerceIn(0f, 1f)
        val fadeStep = 1f / 64f

        val framePos = playbackFrameCursor.getAndAdd(frames.toLong())
        var dualDiskReady = false
        val songId = activeSongId
        if (isKaraokeEnabled && !songId.isNullOrBlank()) {
            val store = stemStore
            if (store != null && store.hasDualComplete(songId)) {
                synchronized(stemLock) {
                    if (stemReader == null) {
                        stemReader = store.openReader(songId)
                    }
                    val reader = stemReader
                    if (reader != null && reader.hasDualStems() && reader.meta.rate > 0) {
                        val srcRate = reader.meta.rate
                        if (srcRate == sampleRate) {
                            if (vocScratch.size < frames * 2) vocScratch = FloatArray(frames * 2)
                            if (instScratch.size < frames * 2) instScratch = FloatArray(frames * 2)
                            if (reader.readDual(framePos, frames, vocScratch, instScratch) == frames) {
                                dualDiskReady = true
                            }
                        } else {
                            val srcStart = (framePos * srcRate.toLong()) / sampleRate.toLong()
                            val srcFrames = (((frames.toLong() * srcRate.toLong()) + sampleRate - 1L) / sampleRate.toLong()).toInt().coerceAtLeast(1) + 1
                            if (vocScratch.size < srcFrames * 2) vocScratch = FloatArray(srcFrames * 2)
                            if (instScratch.size < srcFrames * 2) instScratch = FloatArray(srcFrames * 2)
                            val readCount = reader.readDual(srcStart, srcFrames, vocScratch, instScratch)
                            if (readCount >= 2) {
                                if (vocResampledScratch.size < frames * 2) vocResampledScratch = FloatArray(frames * 2)
                                if (instResampledScratch.size < frames * 2) instResampledScratch = FloatArray(frames * 2)
                                val ratio = srcRate.toDouble() / sampleRate.toDouble()
                                for (i in 0 until frames) {
                                    val pos = i * ratio
                                    val idx0 = pos.toInt().coerceIn(0, readCount - 1)
                                    val idx1 = (idx0 + 1).coerceIn(0, readCount - 1)
                                    val frac = (pos - idx0).toFloat()
                                    val inv = 1f - frac
                                    vocResampledScratch[i * 2] = vocScratch[idx0 * 2] * inv + vocScratch[idx1 * 2] * frac
                                    vocResampledScratch[i * 2 + 1] = vocScratch[idx0 * 2 + 1] * inv + vocScratch[idx1 * 2 + 1] * frac
                                    instResampledScratch[i * 2] = instScratch[idx0 * 2] * inv + instScratch[idx1 * 2] * frac
                                    instResampledScratch[i * 2 + 1] = instScratch[idx0 * 2 + 1] * inv + instScratch[idx1 * 2 + 1] * frac
                                }
                                dualDiskReady = true
                            }
                        }
                    }
                }
            }
        }

        var cursor = ringBuffer.writeSampleCursor.get()
        for (f in 0 until frames) {
            val l = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f
            val r = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f

            val slot = (cursor % cap).toInt()
            ringBuffer.rawL[slot] = l
            ringBuffer.rawR[slot] = r

            val origL = (l * bGain).coerceIn(-1f, 1f)
            val origR = (r * bGain).coerceIn(-1f, 1f)
            val blockIdx = (slot / blockSize).coerceIn(0, ringBuffer.blockCount - 1)
            val targetFade = if (isKaraokeEnabled && (dualDiskReady || (useAiModel && ringBuffer.isAiSeparated[blockIdx]))) 1f else 0f
            aiFade = when {
                aiFade < targetFade -> (aiFade + fadeStep).coerceAtMost(1f)
                aiFade > targetFade -> (aiFade - fadeStep).coerceAtLeast(0f)
                else -> aiFade
            }

            val outL: Float
            val outR: Float
            if (dualDiskReady && aiFade > 0.001f) {
                val activeInst = if (stemReader?.meta?.rate == sampleRate) instScratch else instResampledScratch
                val activeVoc = if (stemReader?.meta?.rate == sampleRate) vocScratch else vocResampledScratch
                val aiL = (activeInst[f * 2] * bGain + activeVoc[f * 2] * vGain).coerceIn(-1f, 1f)
                val aiR = (activeInst[f * 2 + 1] * bGain + activeVoc[f * 2 + 1] * vGain).coerceIn(-1f, 1f)
                outL = (origL * (1f - aiFade) + aiL * aiFade).coerceIn(-1f, 1f)
                outR = (origR * (1f - aiFade) + aiR * aiFade).coerceIn(-1f, 1f)
            } else if (aiFade > 0.001f && ringBuffer.isAiSeparated[blockIdx]) {
                val aiL = (ringBuffer.instL[slot] * bGain + ringBuffer.vocL[slot] * vGain).coerceIn(-1f, 1f)
                val aiR = (ringBuffer.instR[slot] * bGain + ringBuffer.vocR[slot] * vGain).coerceIn(-1f, 1f)
                outL = (origL * (1f - aiFade) + aiL * aiFade).coerceIn(-1f, 1f)
                outR = (origR * (1f - aiFade) + aiR * aiFade).coerceIn(-1f, 1f)
            } else {
                // Clean original stereo PCM when karaoke is toggled OFF or while Chunk #1 warms up
                outL = if (isKaraokeEnabled) origL else l
                outR = if (isKaraokeEnabled) origR else r
            }

            if (tap != null) {
                tapScratchL[f] = outL
                tapScratchR[f] = outR
            }

            if (isFloatEncoding) {
                out.putFloat(outL)
                out.putFloat(outR)
            } else {
                out.putShort((outL * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                out.putShort((outR * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
            }
            cursor++
        }
        tap?.writeBatch(tapScratchL, tapScratchR, frames, sampleRate)
        ringBuffer.writeSampleCursor.set(cursor)
        ringBuffer.readSampleCursor.set(cursor)
        out.flip()
    }

    private fun ensureOnnxWorkerRunning() {
        if (!isSingModeActive || !useAiModel || (activeSession == null && spleeterVocalsSession == null)) return
        if (workerJob?.isActive == true) return
        workerJob = workerScope.launch {
            try {
                runOnnxLookaheadLoop()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                _separationProgress.value = _separationProgress.value.copy(isSeparating = false)
            }
        }
    }

    private fun stopOnnxWorker() {
        workerJob?.cancel()
        workerJob = null
    }

    private suspend fun runOnnxLookaheadLoop() {
        val env = activeEnv ?: return
        val spleeterVoc = spleeterVocalsSession
        val spleeterAcc = spleeterAccSession
        val spleeter = if (spleeterVoc != null) {
            SpleeterEngine(env, spleeterVoc, spleeterAcc, applyMask = true, instrumentalOutput = true)
        } else null
        val quickSpleeter = if (spleeterVoc != null) {
            SpleeterEngine(null, null, null, applyMask = true, instrumentalOutput = true)
        } else null
        val ovr = activeSession?.let { OwnVocalRemoverEngine(env, it) }
        if (spleeter == null && ovr == null) return

        var emaChunkMs = 0.0
        var handoffReady = false
        var lastSeekEpoch = seekEpoch

        while (workerScope.isActive && isSingModeActive && useAiModel) {
            if (seekEpoch != lastSeekEpoch) {
                lastSeekEpoch = seekEpoch
                handoffReady = false
            }
            val sr = sampleRate.coerceAtLeast(8_000)
            val chunkFrames = if (!handoffReady) {
                (sr / 2).coerceAtLeast(4_000) // 0.5 second for ultra-fast initial/post-seek activation
            } else {
                if (sr == 44_100) 131_072 else (sr * 3)
            }
            val writeCur = ringBuffer.writeSampleCursor.get()
            var procCur = ringBuffer.processedSampleCursor.get()

            if (writeCur < procCur) {
                procCur = writeCur
                ringBuffer.processedSampleCursor.set(procCur)
            }
            if (writeCur - procCur < chunkFrames) {
                if (!handoffReady && !isBackgroundSeparationForActiveSong()) {
                    val fillFrac = ((writeCur - procCur).toFloat() / chunkFrames.toFloat()).coerceIn(0f, 0.9f)
                    _separationProgress.value = KaraokeSeparationProgress(
                        isSeparating = true,
                        isInitialHandoffReady = hasEverHandedOffForSong,
                        progressFraction = maxOf(maxSongProgressFraction, fillFrac * 0.15f),
                        estimatedRemainingSeconds = 2,
                        modelLabel = activeModelLabel
                    )
                }
                delay(40L)
                continue
            }

            val cap = ringBuffer.capacity
            if (writeCur - procCur > cap - chunkFrames) {
                procCur = writeCur - chunkFrames
            }

            val chunkStartedMs = android.os.SystemClock.elapsedRealtime()
            val stereoIn = FloatArray(chunkFrames * 2)
            for (i in 0 until chunkFrames) {
                val slot = ((procCur + i) % cap).toInt()
                stereoIn[i * 2] = ringBuffer.rawL[slot]
                stereoIn[i * 2 + 1] = ringBuffer.rawR[slot]
            }

            val stereo44 = if (sr == 44_100) {
                stereoIn
            } else {
                val to44 = SincResampler(2, sr, 44_100)
                val a = to44.push(stereoIn)
                val b = to44.finish()
                a + b
            }

            val blockSize = KaraokeRingBuffer.BLOCK_SIZE
            if (spleeter != null) {
                val activeEngine = if (!handoffReady && quickSpleeter != null) quickSpleeter else spleeter
                val inst44 = activeEngine.processInstrumentalChunk(stereo44)
                val instSr = if (sr == 44_100) {
                    inst44
                } else {
                    val back = SincResampler(2, 44_100, sr)
                    val a = back.push(inst44)
                    val b = back.finish()
                    a + b
                }
                val available = minOf(chunkFrames, instSr.size / 2)
                for (i in 0 until available) {
                    val slot = ((procCur + i) % cap).toInt()
                    val rawLVal = ringBuffer.rawL[slot]
                    val rawRVal = ringBuffer.rawR[slot]
                    val instLVal = instSr[i * 2]
                    val instRVal = instSr[i * 2 + 1]
                    ringBuffer.instL[slot] = instLVal
                    ringBuffer.instR[slot] = instRVal
                    ringBuffer.vocL[slot] = rawLVal - instLVal
                    ringBuffer.vocR[slot] = rawRVal - instRVal
                    if (i % blockSize == 0) {
                        val bIdx = (slot / blockSize).coerceIn(0, ringBuffer.blockCount - 1)
                        ringBuffer.isAiSeparated[bIdx] = true
                    }
                }
                val newProcessed = procCur + available
                ringBuffer.processedSampleCursor.set(newProcessed)
                useAiStems = true
                handoffReady = true

                val elapsedMs = (android.os.SystemClock.elapsedRealtime() - chunkStartedMs).coerceAtLeast(50L).toDouble()
                emaChunkMs = if (emaChunkMs == 0.0) elapsedMs else 0.65 * emaChunkMs + 0.35 * elapsedMs
                val totalFrames = ((totalTrackDurationMs.coerceAtLeast(10_000L) * sr) / 1000L).coerceAtLeast(newProcessed)
                val frac = maxOf(maxSongProgressFraction, (newProcessed.toFloat() / totalFrames.toFloat()).coerceIn(0.05f, 1f))
                maxSongProgressFraction = frac
                hasEverHandedOffForSong = true
                val remChunks = ((totalFrames - newProcessed).coerceAtLeast(0L).toDouble() / chunkFrames.toDouble())
                val etaSec = ((remChunks * emaChunkMs) / 1000.0).toInt().coerceAtLeast(0)
                if (!isBackgroundSeparationForActiveSong()) {
                    _separationProgress.value = KaraokeSeparationProgress(
                        isSeparating = frac < 0.99f,
                        isInitialHandoffReady = true,
                        progressFraction = frac,
                        estimatedRemainingSeconds = etaSec,
                        modelLabel = activeModelLabel
                    )
                }
                onChunkSeparated?.invoke(true)
            } else if (ovr != null) {
                val vocals44 = ovr.processSingleChunk(stereo44)
                val vocalsSr = if (sr == 44_100) {
                    vocals44
                } else {
                    val back = SincResampler(2, 44_100, sr)
                    val a = back.push(vocals44)
                    val b = back.finish()
                    a + b
                }
                val available = minOf(chunkFrames, vocalsSr.size / 2)
                for (i in 0 until available) {
                    val slot = ((procCur + i) % cap).toInt()
                    val rawLVal = ringBuffer.rawL[slot]
                    val rawRVal = ringBuffer.rawR[slot]
                    val vocLVal = vocalsSr[i * 2]
                    val vocRVal = vocalsSr[i * 2 + 1]
                    ringBuffer.vocL[slot] = vocLVal
                    ringBuffer.vocR[slot] = vocRVal
                    ringBuffer.instL[slot] = rawLVal - vocLVal
                    ringBuffer.instR[slot] = rawRVal - vocRVal
                    if (i % blockSize == 0) {
                        val bIdx = (slot / blockSize).coerceIn(0, ringBuffer.blockCount - 1)
                        ringBuffer.isAiSeparated[bIdx] = true
                    }
                }
                val newProcessed = procCur + available
                ringBuffer.processedSampleCursor.set(newProcessed)
                useAiStems = true
                handoffReady = true

                val elapsedMs = (android.os.SystemClock.elapsedRealtime() - chunkStartedMs).coerceAtLeast(50L).toDouble()
                emaChunkMs = if (emaChunkMs == 0.0) elapsedMs else 0.65 * emaChunkMs + 0.35 * elapsedMs
                val totalFrames = ((totalTrackDurationMs.coerceAtLeast(10_000L) * sr) / 1000L).coerceAtLeast(newProcessed)
                val frac = maxOf(maxSongProgressFraction, (newProcessed.toFloat() / totalFrames.toFloat()).coerceIn(0.05f, 1f))
                maxSongProgressFraction = frac
                hasEverHandedOffForSong = true
                val remChunks = ((totalFrames - newProcessed).coerceAtLeast(0L).toDouble() / chunkFrames.toDouble())
                val etaSec = ((remChunks * emaChunkMs) / 1000.0).toInt().coerceAtLeast(0)
                if (!isBackgroundSeparationForActiveSong()) {
                    _separationProgress.value = KaraokeSeparationProgress(
                        isSeparating = frac < 0.99f,
                        isInitialHandoffReady = true,
                        progressFraction = frac,
                        estimatedRemainingSeconds = etaSec,
                        modelLabel = activeModelLabel
                    )
                }
                onChunkSeparated?.invoke(true)
            }
        }
    }
}
