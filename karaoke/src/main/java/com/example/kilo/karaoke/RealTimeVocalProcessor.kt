package com.example.kilo.karaoke

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.roundToInt

/**
 * Real-time vocal subtraction processor for karaoke mode.
 *
 * This implements Prism's approach: reads pre-separated vocals from stem files
 * and subtracts them from the playing audio in real-time.
 *
 * Formula: output = music - (1 - vocalLevel) * vocals
 *
 * - vocalLevel = 1.0: original audio (no subtraction)
 * - vocalLevel = 0.0: pure karaoke (vocals completely removed)
 * - vocalLevel = 0.5: vocals at half volume
 *
 * Key features:
 * - Cross-correlation alignment to match vocals with playing audio (±150ms)
 * - Smooth fade in/out of subtraction when alignment is found/lost
 * - Works with pre-separated stem files stored by VocalSeparator
 */
@UnstableApi
class RealTimeVocalProcessor(
    private val context: android.content.Context,
    private val stemRepository: StemRepository,
    private val scope: CoroutineScope
) : BaseAudioProcessor() {

    companion object {
        private const val TAG = "RealTimeVocalProcessor"
        /** How many seconds of audio to keep for alignment (2s like Prism) */
        private const val RING_SECONDS = 2
        /** How much of what's playing is matched against the vocals */
        private const val ALIGN_SECONDS = 2
        /** Maximum lag to search for alignment (±150ms like Prism) */
        private const val MAX_LAG_MS = 150
        /** Minimum match strength to consider vocals aligned (0.2 like Prism) */
        private const val MIN_MATCH = 0.2f
        /** How often to recheck alignment when locked (20s like Prism) */
        private const val RECHECK_MS = 20_000L
        /** Park time when karaoke is off (30s) */
        private const val PARK_NS = 30_000_000_000L
    }

    // Source interface - provides karaoke state and stem access
    interface Source {
        val onNow: Boolean
        val vocalLevelNow: Float
        val currentVideoId: String?
        val currentPositionUs: Long
    }

    private var source: Source? = null

    fun setSource(source: Source) {
        this.source = source
    }

    // State for reading stems
    private inner class StemReader {
        var channel: FileChannel? = null
        var videoId: String? = null
        var sampleRate: Int = 44100
        var totalFrames: Long = 0
        var positionFrames: Long = 0
        var retryIn = 0

        fun open(videoId: String, sampleRate: Int): Boolean {
            close()
            // Find stem entity for this video
            scope.launch(Dispatchers.IO) {
                val stem = stemRepository.get(videoId)
                stem?.let { entity ->
                    val vocalsFile = File(entity.vocalPath)
                    if (vocalsFile.exists()) {
                        try {
                            this@StemReader.channel = RandomAccessFile(vocalsFile, "r").channel
                            this@StemReader.videoId = videoId
                            this@StemReader.sampleRate = sampleRate
                            this@StemReader.totalFrames = this@StemReader.channel!!.size() / 4 // 16-bit stereo = 4 bytes/frame
                            this@StemReader.positionFrames = 0
                            Log.i(TAG, "Opened stem for $videoId: ${totalFrames} frames at $sampleRate Hz")
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to open stem file for $videoId", e)
                            close()
                        }
                    }
                }
            }
            return channel != null
        }

        fun read(frames: Int, out: FloatArray): Int {
            if (channel == null) return 0
            if (positionFrames >= totalFrames) return 0

            val toRead = kotlin.math.min(frames.toLong(), totalFrames - positionFrames).toInt()
            val bytesNeeded = toRead * 4 // 16-bit stereo = 4 bytes/frame

            val buffer = ByteBuffer.allocate(bytesNeeded).order(ByteOrder.LITTLE_ENDIAN)
            try {
                val read = channel!!.read(buffer, positionFrames * 4)
                if (read <= 0) return 0

                buffer.flip()
                val shortBuffer = buffer.asShortBuffer()
                var i = 0
                while (shortBuffer.hasRemaining() && i < toRead * 2) {
                    out[i] = shortBuffer.get() / 32768f
                    i++
                }
                positionFrames += toRead
                return toRead
            } catch (e: Exception) {
                Log.w(TAG, "Error reading stem", e)
                close()
                return 0
            }
        }

        fun seekTo(frame: Long) {
            positionFrames = frame.coerceIn(0, totalFrames)
        }

        fun close() {
            channel?.let {
                try { it.close() } catch (e: Exception) { Log.w(TAG, "Error closing stem", e) }
            }
            channel = null
            videoId = null
        }

        fun isOpen(): Boolean = channel != null
    }

    // Audio format state
    private var sampleRate = 48000
    private var channels = 2
    private var isFloat = false

    // Karaoke state
    private var vocalLevel = 0f
    private var currentVideoId: String? = null
    private var currentPositionFrames: Long = 0

    // Stem reading
    private val stemReader = StemReader()
    private var stemBuffer = FloatArray(0)

    // Ring buffer for alignment (mono mix of what's playing)
    private val ringLock = Any()
    private var ringBuffer = FloatArray(0)
    private var ringEnd = 0L
    private var ringFilled = 0
    private var ringVideoId: String? = null

    // Alignment state
    @Volatile private var lagFrames = 0L
    @Volatile private var matchedVideoId: String? = null
    @Volatile private var recheck = false
    private var lastRecheckTime = 0L
    private var alignmentMisses = 0

    // Smooth gain control
    private var fade = 0f
    private var gain = 0f
    private var blend = 1f // How much of song's own vocals vs quick way (always 1 here since we use pre-separated)

    // Aligner thread
    private val aligner = Thread({ alignLoop() }, "KiloVocalAlign").apply {
        isDaemon = true
        start()
    }
    @Volatile private var alignerParked = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        isFloat = enc == C.ENCODING_PCM_FLOAT

        // Initialize ring buffer (mono, RING_SECONDS seconds)
        synchronized(ringLock) {
            ringBuffer = FloatArray(sampleRate * RING_SECONDS)
            ringFilled = 0
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        stemReader.close()
        currentVideoId = null
        currentPositionFrames = 0
        fade = 0f
        gain = 0f
        matchedVideoId = null
        recheck = true
        synchronized(ringLock) { ringFilled = 0 }
    }

    override fun onReset() {
        stemReader.close()
        currentVideoId = null
        synchronized(ringLock) { ringFilled = 0 }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val src = source
        val on = src?.onNow == true
        val targetVideoId = src?.currentVideoId
        val targetVocalLevel = src?.vocalLevelNow ?: 0f
        val positionUs = src?.currentPositionUs ?: 0L

        // Update vocal level
        vocalLevel = targetVocalLevel

        // Handle video ID change (new song)
        if (targetVideoId != currentVideoId) {
            if (targetVideoId != null) {
                Log.d(TAG, "New song for karaoke: $targetVideoId")
                // Try to open stem for new song
                stemReader.open(targetVideoId, sampleRate)
            } else {
                stemReader.close()
            }
            currentVideoId = targetVideoId
            currentPositionFrames = 0
            fade = 0f
            matchedVideoId = null
            recheck = true
            synchronized(ringLock) {
                ringFilled = 0
                ringVideoId = targetVideoId
            }
        }

        // Update position from player
        if (positionUs != C.TIME_UNSET) {
            currentPositionFrames = positionUs * sampleRate / 1_000_000
        }

        // If karaoke is off or no stem, pass through
        if (!on || stemReader.channel == null || vocalLevel >= 1f) {
            // Still update ring buffer for alignment when karaoke turns on
            if (on) rememberForAlignment(inputBuffer)
            passThrough(inputBuffer)
            return
        }

        // Wake aligner if parked
        if (alignerParked) {
            java.util.concurrent.locks.LockSupport.unpark(aligner)
        }

        processWithVocalSubtraction(inputBuffer)
    }

    private fun passThrough(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        val out = replaceOutputBuffer(bytes)
        out.put(inputBuffer)
        out.flip()
    }

    private fun rememberForAlignment(inputBuffer: ByteBuffer) {
        val frames = inputBuffer.remaining() / (if (isFloat) 4 else 2) / channels
        if (frames == 0) return

        // Convert to mono float array
        val mono = FloatArray(frames)
        val floatBuffer = inputBuffer.duplicate().asFloatBuffer()
        val shortBuffer = inputBuffer.duplicate().asShortBuffer()

        for (i in 0 until frames) {
            var sum = 0f
            for (ch in 0 until channels) {
                val sample = if (isFloat) floatBuffer.get() else shortBuffer.get() / 32768f
                sum += sample
            }
            mono[i] = sum / channels
        }

        synchronized(ringLock) {
            if (ringVideoId != currentVideoId) {
                ringFilled = 0
                ringVideoId = currentVideoId
            }
            for (i in 0 until frames) {
                ringBuffer[((ringEnd + i) % ringBuffer.size).toInt()] = mono[i]
            }
            ringEnd += frames
            ringFilled = kotlin.math.min(ringBuffer.size, ringFilled + frames)
        }
    }

    private fun processWithVocalSubtraction(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        val frameBytes = (if (isFloat) 4 else 2) * channels
        val frames = bytes / frameBytes
        val totalFrames = frames

        val out = replaceOutputBuffer(bytes)

        // Read vocal stem for this segment
        val stemFrames = readStemFrames(frames)
        val haveStem = stemFrames > 0

        // Check alignment
        val matched = matchedVideoId == currentVideoId
        val targetFade = if (matched && haveStem) 1f else 0f
        val glide = 1f - exp(-1f / (0.03f * sampleRate)) // ~30ms glide

        // Prepare mono buffer for alignment thread
        val monoForAlignment = if (haveStem) FloatArray(frames) else null

        if (isFloat) {
            val inFloat = inputBuffer.asFloatBuffer()
            for (f in 0 until frames) {
                fade += (targetFade - fade) * glide
                gain += ((1f - vocalLevel) * fade - gain) * glide

                var sum = 0f
                for (ch in 0 until channels) {
                    val x = inFloat.get()
                    sum += x
                    val vocalSample = if (haveStem) stemBuffer[f * 2] else 0f // Use left channel of stem (vocals are mono in left)
                    val y = x - gain * vocalSample
                    out.putFloat(y)
                }
                monoForAlignment?.let { it[f] = sum / channels }
            }
        } else {
            val inShort = inputBuffer.asShortBuffer()
            for (f in 0 until frames) {
                fade += (targetFade - fade) * glide
                gain += ((1f - vocalLevel) * fade - gain) * glide

                var sum = 0f
                for (ch in 0 until channels) {
                    val x = inShort.get() / 32768f
                    sum += x
                    val vocalSample = if (haveStem) stemBuffer[f * 2] else 0f
                    val y = x - gain * vocalSample
                    out.putShort((y * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
                monoForAlignment?.let { it[f] = sum / channels }
            }
        }

        out.flip()

        // Store mono for alignment
        if (haveStem && monoForAlignment != null) {
            rememberForAlignment(monoForAlignment, currentPositionFrames)
        }

        currentPositionFrames += totalFrames
    }

    private fun readStemFrames(frames: Int): Int {
        if (stemReader.channel == null) return 0

        if (stemBuffer.size < frames * 2) {
            stemBuffer = FloatArray(frames * 2)
        }

        // Seek to current position if needed
        val targetFrame = currentPositionFrames + lagFrames
        if (targetFrame != stemReader.positionFrames) {
            stemReader.seekTo(targetFrame)
        }

        return stemReader.read(frames, stemBuffer)
    }

    private fun rememberForAlignment(mono: FloatArray, startFrame: Long) {
        synchronized(ringLock) {
            if (ringVideoId != currentVideoId) {
                ringFilled = 0
                ringVideoId = currentVideoId
            }
            for (i in 0 until mono.size) {
                ringBuffer[((ringEnd + i) % ringBuffer.size).toInt()] = mono[i]
            }
            ringEnd += mono.size
            ringFilled = kotlin.math.min(ringBuffer.size, ringFilled + mono.size)
        }
    }

    // ========================================================================
    // Alignment Thread (Cross-correlation like Prism)
    // ========================================================================

    private fun alignLoop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        var lastCheck = 0L

        while (true) {
            try {
                Thread.sleep(if (matchedVideoId == null) 250 else 400)
            } catch (_: InterruptedException) {
                return
            }

            val src = source
            val on = src?.onNow == true

            if (!on) {
                alignerParked = true
                while (source?.onNow != true) {
                    java.util.concurrent.locks.LockSupport.parkNanos(PARK_NS)
                    if (Thread.currentThread().isInterrupted) return
                }
                alignerParked = false
                continue
            }

            val (id, music, endFrame) = synchronized(ringLock) {
                if (ringVideoId == null || ringFilled < sampleRate * ALIGN_SECONDS) {
                    Triple(null, null, 0L)
                } else {
                    val n = sampleRate * ALIGN_SECONDS
                    val copy = FloatArray(n)
                    for (i in 0 until n) {
                        copy[i] = ringBuffer[((ringEnd - n + i) % ringBuffer.size).toInt()]
                    }
                    Triple(ringVideoId, copy, ringEnd)
                }
            }

            if (id == null || music == null) continue

            val locked = matchedVideoId == id
            val now = System.currentTimeMillis()
            if (locked && !recheck && now - lastCheck < RECHECK_MS) continue
            lastCheck = now
            recheck = false

            val stemEntity = runBlocking { stemRepository.get(id) }
                ?: continue

            val result = runCatching { matchWithStem(stemEntity, music, endFrame - music.size) }.getOrNull() ?: continue

            if (result.second >= MIN_MATCH) {
                alignmentMisses = 0
                if (!locked || lagFrames != result.first) {
                    Log.i(TAG, "Aligned $id: offset ${result.first} frames, match ${String.format("%.2f", result.second)}")
                }
                lagFrames = result.first
                matchedVideoId = id
            } else if (result.second >= 0f && locked && ++alignmentMisses >= 2) {
                Log.i(TAG, "$id no longer aligned (match ${String.format("%.2f", result.second)}): vocals restored")
                matchedVideoId = null
            }
        }
    }

    /**
     * Cross-correlation alignment between playing audio and stem vocals.
     * Returns (lagFrames, matchStrength) where matchStrength is -1 if vocals too quiet.
     */
    private fun matchWithStem(stem: StemEntity, music: FloatArray, musicStartFrame: Long): Pair<Long, Float> {
        val vocalsFile = File(stem.vocalPath)
        if (!vocalsFile.exists()) return 0L to -1f

        val channel = RandomAccessFile(vocalsFile, "r").channel
        val maxLag = sampleRate * MAX_LAG_MS / 1000
        val span = music.size + 2 * maxLag

        try {
            // Read vocal segment around the expected position
            val vocalFrames = span
            val vocalBytes = vocalFrames * 4 // 16-bit stereo
            val buffer = ByteBuffer.allocate(vocalBytes).order(ByteOrder.LITTLE_ENDIAN)
            val readPos = (musicStartFrame - maxLag).coerceAtLeast(0L)
            val read = channel.read(buffer, readPos * 4)
            if (read < (span - maxLag) * 4) return 0L to -1f

            buffer.flip()
            val shortBuffer = buffer.asShortBuffer()
            val vocals = FloatArray(span)
            var i = 0
            while (shortBuffer.hasRemaining() && i < span) {
                // Use left channel (vocals are stored mono in left)
                vocals[i] = shortBuffer.get() / 32768f
                shortBuffer.get() // Skip right channel
                i++
            }

            // Normalized cross-correlation (FFT-based like Prism)
            val musicEnergy = music.sumOf { (it * it).toDouble() }
            var vocalEnergy = 0.0
            for (v in vocals) vocalEnergy += v * v

            val spanD = span.toDouble()
            if (vocalEnergy / spanD < 1e-6 || musicEnergy / music.size < 1e-6) {
                return 0L to -1f
            }

            // FFT-based cross-correlation
            var size = 1
            while (size < span) size = size shl 1

            val fft = FFT(size)
            val ar = DoubleArray(size)
            val ai = DoubleArray(size)
            val br = DoubleArray(size)
            val bi = DoubleArray(size)

            for (i in music.indices) ar[i] = music[i].toDouble()
            for (i in vocals.indices) br[i] = vocals[i].toDouble()

            fft.transform(ar, ai)
            fft.transform(br, bi)

            // Conjugate multiply: C = conj(A) * B
            for (k in 0 until size) {
                val re = ar[k] * br[k] + ai[k] * bi[k]
                val im = ar[k] * bi[k] - ai[k] * br[k]
                ar[k] = re
                ai[k] = im
            }

            fft.transform(ar, ai, inverse = true)

            var best = 0
            var bestV = Double.NEGATIVE_INFINITY
            for (l in 0..2 * maxLag) {
                if (ar[l] > bestV) {
                    bestV = ar[l]
                    best = l
                }
            }

            // Verify match strength
            var ve2 = 0.0
            for (i in best until best + music.size) {
                ve2 += vocals[i] * vocals[i]
            }
            val rho = (bestV / sqrt(musicEnergy * ve2.coerceAtLeast(1e-12))).toFloat()

            return (best - maxLag).toLong() to rho
        } catch (e: Exception) {
            Log.w(TAG, "Alignment failed", e)
            return 0L to -1f
        } finally {
            try { channel.close() } catch (_: Exception) {}
        }
    }

    override fun getOutput(): ByteBuffer = AudioProcessor.EMPTY_BUFFER

    // Simple FFT implementation (Cooley-Tukey)
    private class FFT(private val n: Int) {
        private val bitRev = IntArray(n)
        private val cosTable = DoubleArray(n)
        private val sinTable = DoubleArray(n)

        init {
            var j = 0
            for (i in 1 until n - 1) {
                var bit = n shr 1
                while ((j and bit) != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                bitRev[i] = j
            }
            for (i in 0 until n) {
                cosTable[i] = kotlin.math.cos(2 * kotlin.math.PI * i / n)
                sinTable[i] = kotlin.math.sin(2 * kotlin.math.PI * i / n)
            }
        }

        fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean = false) {
            // Bit-reverse permutation
            for (i in 0 until n) {
                val j = bitRev[i]
                if (i < j) {
                    val temp = re[i]; re[i] = re[j]; re[j] = temp
                    val temp2 = im[i]; im[i] = im[j]; im[j] = temp2
                }
            }

            var len = 2
            while (len <= n) {
                val step = n / len
                for (i in 0 until n step len) {
                    var k = 0
                    for (j in 0 until len / 2) {
                        val u = i + j
                        val v = i + j + len / 2
                        val cos = cosTable[k * step]
                        val sin = if (inverse) -sinTable[k * step] else sinTable[k * step]
                        val tRe = cos * re[v] - sin * im[v]
                        val tIm = sin * re[v] + cos * im[v]
                        re[v] = re[u] - tRe
                        im[v] = im[u] - tIm
                        re[u] = re[u] + tRe
                        im[u] = im[u] + tIm
                        k++
                    }
                }
                len = len shl 1
            }

            if (inverse) {
                for (i in 0 until n) {
                    re[i] /= n
                    im[i] /= n
                }
            }
        }
    }
}