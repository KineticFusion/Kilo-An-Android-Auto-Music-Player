package com.example.kilo.karaoke

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Separation tier used for vocal extraction:
 * - FULL: Dual-network Spleeter 2-stems (vocals + accompaniment soft mask)
 * - LIGHT: Vocals-only ONNX network
 * - QUICK: Instant stereo center-correlation mask (120 Hz - 11 kHz), no ONNX required
 */
enum class StemQuality {
    FULL,
    LIGHT,
    QUICK
}

/**
 * Streaming Spleeter 2-stem spectral separator operating on 44.1 kHz stereo float PCM.
 * Processes 4096-point STFT frames (hop 1024, 512 frames per ~11.9 s chunk) and reconstructs
 * sample-aligned vocal audio via overlap-add.
 */
class SpleeterEngine(
    private val env: OrtEnvironment?,
    private val vocalsSession: OrtSession?,
    private val accompanimentSession: OrtSession?,
    private val applyMask: Boolean = true,
    private val instrumentalOutput: Boolean = false
) {
    @Volatile
    var quality: StemQuality = when {
        accompanimentSession != null -> StemQuality.FULL
        vocalsSession != null -> StemQuality.LIGHT
        else -> StemQuality.QUICK
    }

    @Volatile
    var lastRanQuality: StemQuality = quality
        private set

    var quickChunks: Int = 0
        private set
    var monoChunks: Int = 0
        private set

    var onChunkComplete: ((modelMs: Long, totalMs: Long) -> Unit)? = null

    private val fft = Radix4Fft(N_FFT)
    private val hannWindow = DoubleArray(N_FFT) { 0.5 - 0.5 * cos(2.0 * PI * it / N_FFT) }

    private var inputBuf = FloatArray(PAD * 2 + 2 * (FRAMES * HOP + N_FFT))
    private var inputFrames = PAD
    private var inputOrigin = 0L
    private var totalFedFrames = 0L

    private var overlapAcc = DoubleArray(2 * (FRAMES * HOP + N_FFT))
    private var outputOrigin = 0L
    private var totalEmittedFrames = 0L

    private var chunkIndex = 0L

    private class WorkerScratch {
        val re = DoubleArray(N_FFT)
        val im = DoubleArray(N_FFT)
        val maskedRe = Array(2) { FloatArray(SPEC_BINS) }
        val maskedIm = Array(2) { FloatArray(SPEC_BINS) }
    }

    private val workerCount = WORKER_THREADS
    private val scratch = Array(workerCount) { WorkerScratch() }
    private val specRe = Array(2) { Array(FRAMES) { FloatArray(SPEC_BINS) } }
    private val specIm = Array(2) { Array(FRAMES) { FloatArray(SPEC_BINS) } }
    private val mag = FloatArray(2 * FRAMES * BINS)
    private val magBuffer: FloatBuffer = FloatBuffer.wrap(mag)
    private val outMaskBuf = FloatArray(2 * FRAMES * BINS)
    private var quickMaskBuf: FloatArray? = null

    fun processInstrumentalChunk(stereo44: FloatArray): FloatArray {
        val targetSize = stereo44.size
        if (targetSize <= 0) return FloatArray(0)
        inputFrames = PAD
        inputOrigin = 0L
        totalFedFrames = 0L
        outputOrigin = 0L
        totalEmittedFrames = 0L
        chunkIndex = 0L
        java.util.Arrays.fill(overlapAcc, 0.0)
        val a = feed(stereo44)
        val b = finish()
        val out = FloatArray(targetSize)
        val copyA = minOf(a.size, targetSize)
        System.arraycopy(a, 0, out, 0, copyA)
        if (copyA < targetSize && b.isNotEmpty()) {
            System.arraycopy(b, 0, out, copyA, minOf(b.size, targetSize - copyA))
        }
        return out
    }

    private var lastInstEmit: FloatArray = FloatArray(0)

    fun feed(samples: FloatArray): FloatArray {
        appendInput(samples)
        totalFedFrames += samples.size / 2
        val chunks = ArrayList<FloatArray>()
        while (inputOrigin + inputFrames >= chunkEnd(chunkIndex)) {
            chunks += processNextChunk()
        }
        return flattenChunks(chunks)
    }

    fun feedPair(samples: FloatArray): Pair<FloatArray, FloatArray> {
        appendInput(samples)
        totalFedFrames += samples.size / 2
        val vocChunks = ArrayList<FloatArray>()
        val instChunks = ArrayList<FloatArray>()
        while (inputOrigin + inputFrames >= chunkEnd(chunkIndex)) {
            vocChunks += processNextChunk()
            instChunks += lastInstEmit
        }
        return flattenChunks(vocChunks) to flattenChunks(instChunks)
    }

    fun finish(): FloatArray {
        val targetTotal = totalFedFrames
        val chunks = ArrayList<FloatArray>()
        while (totalEmittedFrames < targetTotal) {
            val needed = (chunkEnd(chunkIndex) - (inputOrigin + inputFrames)).coerceAtLeast(0L)
            if (needed > 0L) appendInput(FloatArray((needed * 2).toInt()))
            chunks += processNextChunk()
        }
        return flattenChunks(chunks)
    }

    fun finishPair(): Pair<FloatArray, FloatArray> {
        val targetTotal = totalFedFrames
        val vocChunks = ArrayList<FloatArray>()
        val instChunks = ArrayList<FloatArray>()
        while (totalEmittedFrames < targetTotal) {
            val needed = (chunkEnd(chunkIndex) - (inputOrigin + inputFrames)).coerceAtLeast(0L)
            if (needed > 0L) appendInput(FloatArray((needed * 2).toInt()))
            vocChunks += processNextChunk()
            instChunks += lastInstEmit
        }
        return flattenChunks(vocChunks) to flattenChunks(instChunks)
    }

    private fun chunkEnd(c: Long): Long = ((c + 1L) * FRAMES - 1L) * HOP + N_FFT

    private fun appendInput(samples: FloatArray) {
        val frames = samples.size / 2
        if ((inputFrames + frames) * 2 > inputBuf.size) {
            inputBuf = inputBuf.copyOf(maxOf(inputBuf.size * 2, (inputFrames + frames) * 2))
        }
        System.arraycopy(samples, 0, inputBuf, inputFrames * 2, samples.size)
        inputFrames += frames
    }

    private fun processNextChunk(): FloatArray {
        val tStart = System.nanoTime()
        val firstFrame = chunkIndex * FRAMES
        runParallel { w ->
            val fromF = w * FRAMES / workerCount
            val toF = (w + 1) * FRAMES / workerCount
            for (f in fromF until toF) forwardFrame(scratch[w], firstFrame, f)
        }
        val tModelStart = System.nanoTime()
        val mask = if (applyMask) computeMask() else null
        val modelNs = System.nanoTime() - tModelStart

        ensureAccCapacity(chunkEnd(chunkIndex))
        val blocks = 2 * workerCount
        for (phase in 0..1) {
            runParallel { w ->
                val b = 2 * w + phase
                val fromF = b * FRAMES / blocks
                val toF = (b + 1) * FRAMES / blocks
                for (f in fromF until toF) inverseFrame(scratch[w], mask, firstFrame, f)
            }
        }
        chunkIndex++

        val finalUpTo = chunkIndex * FRAMES * HOP
        val readyCount = (finalUpTo - outputOrigin).toInt()
        val emit = FloatArray(maxOf(0, readyCount) * 2)
        val instEmit = FloatArray(maxOf(0, readyCount) * 2)
        var emittedNow = 0
        for (i in 0 until readyCount) {
            val paddedIdx = outputOrigin + i
            val songIdx = paddedIdx - PAD
            if (songIdx < 0 || songIdx >= totalFedFrames) continue
            val vocL = (overlapAcc[i * 2] / OLA_NORM).toFloat()
            val vocR = (overlapAcc[i * 2 + 1] / OLA_NORM).toFloat()
            val inIdx = ((paddedIdx - inputOrigin).toInt() * 2).coerceIn(0, (inputBuf.size - 2).coerceAtLeast(0))
            val origL = if (inputBuf.size >= 2) inputBuf[inIdx] else vocL
            val origR = if (inputBuf.size >= 2) inputBuf[inIdx + 1] else vocR
            emit[emittedNow * 2] = vocL
            emit[emittedNow * 2 + 1] = vocR
            instEmit[emittedNow * 2] = (origL - vocL).coerceIn(-1f, 1f)
            instEmit[emittedNow * 2 + 1] = (origR - vocR).coerceIn(-1f, 1f)
            emittedNow++
        }
        lastInstEmit = instEmit.copyOf(emittedNow * 2)

        System.arraycopy(overlapAcc, readyCount * 2, overlapAcc, 0, overlapAcc.size - readyCount * 2)
        java.util.Arrays.fill(overlapAcc, overlapAcc.size - readyCount * 2, overlapAcc.size, 0.0)
        outputOrigin = finalUpTo

        val keepFrom = (chunkIndex * FRAMES * HOP) - inputOrigin
        val drop = keepFrom.toInt().coerceIn(0, inputFrames)
        System.arraycopy(inputBuf, drop * 2, inputBuf, 0, (inputFrames - drop) * 2)
        inputFrames -= drop
        inputOrigin += drop
        totalEmittedFrames += emittedNow
        onChunkComplete?.invoke(modelNs / 1_000_000L, (System.nanoTime() - tStart) / 1_000_000L)
        return emit.copyOf(emittedNow * 2)
    }

    private fun forwardFrame(s: WorkerScratch, firstFrame: Long, f: Int) {
        val re = s.re
        val im = s.im
        val start = ((firstFrame + f) * HOP - inputOrigin).toInt()
        for (n in 0 until N_FFT) {
            val w = hannWindow[n]
            re[n] = inputBuf[(start + n) * 2] * w
            im[n] = inputBuf[(start + n) * 2 + 1] * w
        }
        fft.transform(re, im)
        val lr = specRe[0][f]
        val li = specIm[0][f]
        val rr = specRe[1][f]
        val ri = specIm[1][f]
        for (k in 0 until SPEC_BINS) {
            val j = (N_FFT - k) % N_FFT
            lr[k] = ((re[k] + re[j]) * 0.5).toFloat()
            li[k] = ((im[k] - im[j]) * 0.5).toFloat()
            rr[k] = ((im[k] + im[j]) * 0.5).toFloat()
            ri[k] = ((re[j] - re[k]) * 0.5).toFloat()
        }
        for (ch in 0 until 2) {
            val a = specRe[ch][f]
            val b = specIm[ch][f]
            val base = (ch * FRAMES + f) * BINS
            for (k in 0 until BINS) {
                mag[base + k] = sqrt(a[k] * a[k] + b[k] * b[k])
            }
        }
    }

    private fun inverseFrame(s: WorkerScratch, mask: FloatArray?, firstFrame: Long, f: Int) {
        for (ch in 0 until 2) {
            val base = (ch * FRAMES + f) * BINS
            var ext = 1f
            if (mask != null) {
                var sum = 0f
                for (k in EXT_FROM until BINS) sum += mask[base + k]
                ext = sum / (BINS - EXT_FROM)
            }
            val mr = s.maskedRe[ch]
            val mi = s.maskedIm[ch]
            val sr = specRe[ch][f]
            val si = specIm[ch][f]
            for (k in 0 until SPEC_BINS) {
                val m = when {
                    mask == null -> 1f
                    k < BINS -> mask[base + k]
                    instrumentalOutput -> 1f
                    else -> ext
                }
                mr[k] = sr[k] * m
                mi[k] = si[k] * m
            }
        }
        val re = s.re
        val im = s.im
        val lr = s.maskedRe[0]
        val li = s.maskedIm[0]
        val rr = s.maskedRe[1]
        val ri = s.maskedIm[1]
        for (k in 0 until SPEC_BINS) {
            re[k] = (lr[k] - ri[k]).toDouble()
            im[k] = (li[k] + rr[k]).toDouble()
        }
        for (k in 1 until N_FFT / 2) {
            re[N_FFT - k] = (lr[k] + ri[k]).toDouble()
            im[N_FFT - k] = (rr[k] - li[k]).toDouble()
        }
        fft.transform(re, im, inverse = true)
        val at = ((firstFrame + f) * HOP - outputOrigin).toInt()
        for (n in 0 until N_FFT) {
            val w = hannWindow[n]
            overlapAcc[(at + n) * 2] += re[n] * w
            overlapAcc[(at + n) * 2 + 1] += im[n] * w
        }
    }

    private fun runParallel(task: (Int) -> Unit) {
        if (workerCount == 1) {
            task(0)
            return
        }
        fftPool.invokeAll((0 until workerCount).map { w -> Callable { task(w) } }).forEach { it.get() }
    }

    private fun ensureAccCapacity(paddedEnd: Long) {
        val needed = ((paddedEnd - outputOrigin) * 2).toInt()
        if (needed > overlapAcc.size) {
            overlapAcc = overlapAcc.copyOf(needed)
        }
    }

    private fun computeMask(): FloatArray {
        val mode = quality
        if (mode == StemQuality.QUICK || vocalsSession == null) {
            lastRanQuality = StemQuality.QUICK
            return computeCenterMask()
        }
        val shape = longArrayOf(2L, 1L, FRAMES.toLong(), BINS.toLong())
        val vOut = runSession(vocalsSession, shape)
        val accSession = accompanimentSession.takeIf { mode == StemQuality.FULL }
        if (accSession == null) {
            lastRanQuality = StemQuality.LIGHT
            for (i in outMaskBuf.indices) {
                val vRatio = (vOut[i] / (mag[i] + EPS)).coerceIn(0f, 1f)
                outMaskBuf[i] = if (instrumentalOutput) (1f - vRatio) else vRatio
            }
            return outMaskBuf
        }
        lastRanQuality = StemQuality.FULL
        val aOut = runSession(accSession, shape)
        for (i in outMaskBuf.indices) {
            val v2 = vOut[i] * vOut[i] + EPS
            val a2 = aOut[i] * aOut[i] + EPS
            outMaskBuf[i] = if (instrumentalOutput) {
                a2 / (v2 + a2)
            } else {
                v2 / (v2 + a2)
            }
        }
        return outMaskBuf
    }

    private fun computeCenterMask(): FloatArray {
        val mask = quickMaskBuf ?: FloatArray(2 * FRAMES * BINS).also { quickMaskBuf = it }
        quickChunks++
        val powerOffset = FRAMES * BINS
        runParallel { w ->
            val fromF = w * FRAMES / workerCount
            val toF = (w + 1) * FRAMES / workerCount
            for (f in fromF until toF) {
                val lr = specRe[0][f]
                val li = specIm[0][f]
                val rr = specRe[1][f]
                val ri = specIm[1][f]
                for (k in 0 until BINS) {
                    mag[f * BINS + k] = lr[k] * rr[k] + li[k] * ri[k]
                    mag[powerOffset + f * BINS + k] =
                        (lr[k] * lr[k] + li[k] * li[k] + rr[k] * rr[k] + ri[k] * ri[k]) * 0.5f
                }
            }
        }
        var sideEnergy = 0.0
        var totalEnergy = 0.0
        for (i in 0 until powerOffset) {
            totalEnergy += mag[powerOffset + i]
            sideEnergy += mag[powerOffset + i] - mag[i]
        }
        if (sideEnergy <= MONO_THRESHOLD * totalEnergy) {
            monoChunks++
            java.util.Arrays.fill(mask, 0f)
            return mask
        }
        runParallel { w ->
            val fromF = w * FRAMES / workerCount
            val toF = (w + 1) * FRAMES / workerCount
            for (f in fromF until toF) {
                for (k in 0 until BINS) {
                    var c = 0f
                    var p = 0f
                    for (g in maxOf(0, f - 1)..minOf(FRAMES - 1, f + 1)) {
                        for (q in maxOf(0, k - 1)..minOf(BINS - 1, k + 1)) {
                            c += mag[g * BINS + q]
                            p += mag[powerOffset + g * BINS + q]
                        }
                    }
                    val v = ((c / (p + EPS) - CENTER_THRESHOLD) / (1f - CENTER_THRESHOLD)).coerceIn(0f, 1f) * VOICE_BAND[k]
                    mask[f * BINS + k] = v
                    mask[powerOffset + f * BINS + k] = v
                }
            }
        }
        return mask
    }

    private fun runSession(session: OrtSession, shape: LongArray): FloatArray {
        magBuffer.rewind()
        OnnxTensor.createTensor(env!!, magBuffer, shape).use { input ->
            session.run(mapOf(session.inputNames.first() to input)).use { results ->
                val tensor = results[0] as OnnxTensor
                val buf = tensor.floatBuffer
                return FloatArray(buf.remaining()).also { buf.get(it) }
            }
        }
    }

    private fun flattenChunks(chunks: List<FloatArray>): FloatArray {
        val out = FloatArray(chunks.sumOf { it.size })
        var offset = 0
        for (chunk in chunks) {
            System.arraycopy(chunk, 0, out, offset, chunk.size)
            offset += chunk.size
        }
        return out
    }

    companion object {
        const val SAMPLE_RATE = 44_100
        const val N_FFT = 4096
        const val HOP = 1024
        const val BINS = 1024
        const val FRAMES = 512
        const val CHUNK_SECONDS = FRAMES.toDouble() * HOP / SAMPLE_RATE
        const val SESSION_OPTS = """OrtSession.Options().setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT).setIntraOpNumThreads(2).setInterOpNumThreads(1).addXnnpack(mapOf("intra_op_num_threads" to "2"))"""

        private const val SPEC_BINS = N_FFT / 2 + 1
        private const val PAD = N_FFT - HOP
        private const val EPS = 1e-10f
        private const val OLA_NORM = 1.5
        private const val EXT_FROM = 896
        private const val CENTER_THRESHOLD = 0.6f
        private const val MONO_THRESHOLD = 1e-3

        private val VOICE_BAND = FloatArray(BINS) { k ->
            val hz = k.toFloat() * SAMPLE_RATE / N_FFT
            when {
                hz < 120f -> 0f
                hz < 250f -> (hz - 120f) / 130f
                hz <= 7_000f -> 1f
                hz < 11_000f -> 1f - (hz - 7_000f) / 4_000f
                else -> 0f
            }
        }

        private const val WORKER_THREADS = 2
        private val fftPool by lazy {
            Executors.newFixedThreadPool(WORKER_THREADS) { r ->
                Thread(r, "KiloSingFft").apply {
                    isDaemon = true
                    priority = 4
                }
            }
        }
    }
}
