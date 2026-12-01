package com.example.kilo.karaoke

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos

/**
 * Streaming MDX-Net vocal/instrumental separator ported from OwnVocalRemover's
 * SimpleAudioSeparationService (auto-detecting dimF/dimT from ONNX metadata).
 *
 * Accepts 44.1 kHz stereo interleaved floats, processes in genSize chunks,
 * and returns sample-aligned separated vocals (mix - instrumental).
 */
class OwnVocalRemoverEngine(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    defaultDimF: Int = 2048,
    defaultDimT: Int = 256,
    private val nFft: Int = 6144,
    private val hop: Int = 1024
) {
    private val detectedDims: Pair<Int, Int> = runCatching {
        val info = session.inputInfo.values.firstOrNull()?.info as? TensorInfo
        val shape = info?.shape
        if (shape != null && shape.size >= 4 && shape[2] > 0 && shape[3] > 0) {
            shape[2].toInt() to shape[3].toInt()
        } else {
            defaultDimF to defaultDimT
        }
    }.getOrDefault(defaultDimF to defaultDimT)

    private val dimF: Int = detectedDims.first
    private val dimT: Int = detectedDims.second
    private val compensate: Float = if (dimF >= 3072) 1.015f else 1.035f
    private val nBins = nFft / 2 + 1
    private val highBins = (nBins - dimF).coerceAtLeast(0)
    private val chunkSize = hop * (dimT - 1)
    private val trim = nFft / 2
    private val genSize = (chunkSize - 2 * trim).coerceAtLeast(hop)
    private val padSize = nFft / 2

    private val hannWindow = FloatArray(nFft) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / nFft))).toFloat()
    }
    private val fft = MixedRadixFft6144()

    // Reusable buffers to avoid GC pressure on mobile
    private val mixWaves = FloatArray(2 * chunkSize)
    private val paddedSignal = FloatArray(chunkSize + 2 * padSize)
    private val fftRe = DoubleArray(nFft)
    private val fftIm = DoubleArray(nFft)
    private val stftData = FloatArray(4 * dimF * dimT)
    private val origHighRe = FloatArray(2 * highBins * dimT)
    private val origHighIm = FloatArray(2 * highBins * dimT)
    private val reconstructed = DoubleArray(chunkSize + 2 * padSize)
    private val windowSum = DoubleArray(chunkSize + 2 * padSize)

    private var pending = FloatArray(genSize * 2)
    private var pendingFrames = 0

    fun feed(stereo44: FloatArray): FloatArray {
        appendPending(stereo44)
        if (pendingFrames < genSize) return FloatArray(0)
        val outChunks = ArrayList<FloatArray>()
        while (pendingFrames >= genSize) {
            outChunks += processChunk(genSize)
            val remaining = pendingFrames - genSize
            if (remaining > 0) {
                System.arraycopy(pending, genSize * 2, pending, 0, remaining * 2)
            }
            pendingFrames = remaining
        }
        return flatten(outChunks)
    }

    fun finish(): FloatArray {
        if (pendingFrames <= 0) return FloatArray(0)
        val out = processChunk(pendingFrames)
        pendingFrames = 0
        return out
    }

    /**
     * Stateless single-chunk separation for in-stream ring buffer chunks.
     * Accepts interleaved 44.1 kHz stereo floats and returns separated vocals of the same length.
     */
    fun processSingleChunk(stereo44: FloatArray): FloatArray {
        val totalFrames = stereo44.size / 2
        if (totalFrames <= 0) return FloatArray(0)
        val out = FloatArray(totalFrames * 2)
        var offsetFrames = 0
        while (offsetFrames < totalFrames) {
            val nSample = minOf(genSize, totalFrames - offsetFrames)
            java.util.Arrays.fill(mixWaves, 0f)
            for (i in 0 until nSample) {
                val dstIdx = trim + i
                if (dstIdx < chunkSize) {
                    val srcBase = (offsetFrames + i) * 2
                    mixWaves[dstIdx] = stereo44[srcBase]
                    mixWaves[chunkSize + dstIdx] = stereo44[srcBase + 1]
                }
            }
            computeStft()
            val outSpec = runInference()
            computeIstft(outSpec)
            for (i in 0 until nSample) {
                val src = trim + i
                val instL = if (src < chunkSize) mixWaves[src] else 0f
                val instR = if (src < chunkSize) mixWaves[chunkSize + src] else 0f
                val dstBase = (offsetFrames + i) * 2
                out[dstBase] = stereo44[dstBase] - instL
                out[dstBase + 1] = stereo44[dstBase + 1] - instR
            }
            offsetFrames += nSample
        }
        return out
    }

    private fun appendPending(samples: FloatArray) {
        val frames = samples.size / 2
        if ((pendingFrames + frames) * 2 > pending.size) {
            pending = pending.copyOf(maxOf(pending.size * 2, (pendingFrames + frames) * 2))
        }
        System.arraycopy(samples, 0, pending, pendingFrames * 2, samples.size)
        pendingFrames += frames
    }

    private fun processChunk(nSample: Int): FloatArray {
        java.util.Arrays.fill(mixWaves, 0f)
        for (i in 0 until nSample) {
            val dstIdx = trim + i
            if (dstIdx < chunkSize) {
                mixWaves[dstIdx] = pending[i * 2]
                mixWaves[chunkSize + dstIdx] = pending[i * 2 + 1]
            }
        }

        computeStft()
        val outSpec = runInference()
        computeIstft(outSpec)

        // vocals = mix - instrumental (extracted from [trim .. trim + nSample))
        val vocalsOut = FloatArray(nSample * 2)
        for (i in 0 until nSample) {
            val src = trim + i
            val instL = if (src < chunkSize) mixWaves[src] else 0f
            val instR = if (src < chunkSize) mixWaves[chunkSize + src] else 0f
            vocalsOut[i * 2] = pending[i * 2] - instL
            vocalsOut[i * 2 + 1] = pending[i * 2 + 1] - instR
        }
        return vocalsOut
    }

    private fun computeStft() {
        java.util.Arrays.fill(stftData, 0f)
        val planeStride = dimF * dimT
        for (ch in 0 until 2) {
            val chOffset = ch * chunkSize
            // Reflection padding
            for (i in 0 until padSize) {
                val src = minOf(padSize - 1 - i, chunkSize - 1)
                paddedSignal[i] = mixWaves[chOffset + src]
            }
            System.arraycopy(mixWaves, chOffset, paddedSignal, padSize, chunkSize)
            for (i in 0 until padSize) {
                val src = maxOf(0, chunkSize - 1 - i)
                paddedSignal[padSize + chunkSize + i] = mixWaves[chOffset + src]
            }

            val rePlane = (ch * 2) * planeStride
            val imPlane = (ch * 2 + 1) * planeStride
            for (t in 0 until dimT) {
                val frameStart = t * hop
                for (i in 0 until nFft) {
                    val idx = frameStart + i
                    fftRe[i] = if (idx < paddedSignal.size) {
                        (paddedSignal[idx] * hannWindow[i]).toDouble()
                    } else 0.0
                    fftIm[i] = 0.0
                }
                fft.transform(fftRe, fftIm, inverse = false)
                val maxF = minOf(dimF, nBins)
                for (f in 0 until maxF) {
                    val outIdx = f * dimT + t
                    stftData[rePlane + outIdx] = fftRe[f].toFloat()
                    stftData[imPlane + outIdx] = fftIm[f].toFloat()
                }
                if (highBins > 0) {
                    val highBase = ch * highBins * dimT
                    for (f in dimF until nBins) {
                        val hIdx = highBase + (f - dimF) * dimT + t
                        origHighRe[hIdx] = fftRe[f].toFloat()
                        origHighIm[hIdx] = fftIm[f].toFloat()
                    }
                }
            }
        }
    }

    private fun runInference(): FloatArray {
        val shape = longArrayOf(1L, 4L, dimF.toLong(), dimT.toLong())
        val inputName = session.inputNames.first()
        OnnxTensor.createTensor(env, FloatBuffer.wrap(stftData), shape).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { results ->
                val outTensor = results[0] as OnnxTensor
                val buf = outTensor.floatBuffer
                return FloatArray(buf.remaining()).also { buf.get(it) }
            }
        }
    }

    private fun computeIstft(spec: FloatArray) {
        val planeStride = dimF * dimT
        for (ch in 0 until 2) {
            java.util.Arrays.fill(reconstructed, 0.0)
            java.util.Arrays.fill(windowSum, 0.0)
            val rePlane = (ch * 2) * planeStride
            val imPlane = (ch * 2 + 1) * planeStride

            val highBase = ch * highBins * dimT
            for (t in 0 until dimT) {
                for (f in 0 until nBins) {
                    if (f < dimF) {
                        val idx = f * dimT + t
                        fftRe[f] = spec[rePlane + idx].toDouble() * compensate
                        fftIm[f] = spec[imPlane + idx].toDouble() * compensate
                    } else if (highBins > 0) {
                        val hIdx = highBase + (f - dimF) * dimT + t
                        fftRe[f] = origHighRe[hIdx].toDouble() * compensate
                        fftIm[f] = origHighIm[hIdx].toDouble() * compensate
                    } else {
                        fftRe[f] = 0.0
                        fftIm[f] = 0.0
                    }
                }
                for (f in 1 until nFft / 2) {
                    fftRe[nFft - f] = fftRe[f]
                    fftIm[nFft - f] = -fftIm[f]
                }
                fft.transform(fftRe, fftIm, inverse = true)
                val frameStart = t * hop
                for (i in 0 until nFft) {
                    val target = frameStart + i
                    if (target < reconstructed.size) {
                        val w = hannWindow[i]
                        reconstructed[target] += fftRe[i] * w
                        windowSum[target] += (w * w).toDouble()
                    }
                }
            }
            val chOffset = ch * chunkSize
            for (i in 0 until chunkSize) {
                val src = i + padSize
                val ws = windowSum[src]
                mixWaves[chOffset + i] = if (ws > 1e-10) {
                    (reconstructed[src] / ws).toFloat()
                } else {
                    reconstructed[src].toFloat()
                }
            }
        }
    }

    private fun flatten(chunks: List<FloatArray>): FloatArray {
        val total = chunks.sumOf { it.size }
        val out = FloatArray(total)
        var pos = 0
        for (c in chunks) {
            System.arraycopy(c, 0, out, pos, c.size)
            pos += c.size
        }
        return out
    }
}
