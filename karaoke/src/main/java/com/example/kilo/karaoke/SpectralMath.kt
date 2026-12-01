package com.example.kilo.karaoke

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fixed-size in-place Radix-4 complex FFT with precomputed twiddle tables and bit-reversal indices.
 */
class Radix4Fft(val size: Int) {
    init {
        require(size >= 2 && (size and (size - 1)) == 0) { "FFT size must be a power of two" }
    }

    private val stages = Integer.numberOfTrailingZeros(size)
    private val half = size / 2
    private val cosTable = DoubleArray(half) { cos(2.0 * PI * it / size) }
    private val sinTable = DoubleArray(half) { sin(2.0 * PI * it / size) }
    private val bitReverse = IntArray(size) { Integer.reverse(it) ushr (32 - stages) }

    /** Runs an in-place forward or inverse FFT (inverse scales by 1/size). */
    fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean = false) {
        for (i in 0 until size) {
            val j = bitReverse[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        val sign = if (inverse) 1.0 else -1.0
        var quarter = 1
        if (stages % 2 == 1) {
            var i = 0
            while (i < size) {
                val r = re[i + 1]
                val m = im[i + 1]
                re[i + 1] = re[i] - r
                im[i + 1] = im[i] - m
                re[i] += r
                im[i] += m
                i += 2
            }
            quarter = 2
        }
        while (quarter * 4 <= size) {
            val blockSize = quarter * 4
            val step = size / blockSize
            var i = 0
            while (i < size) {
                for (k in 0 until quarter) {
                    val a = i + k
                    val b = a + quarter
                    val c = b + quarter
                    val d = c + quarter
                    val k1 = k * step
                    val c1 = cosTable[k1]
                    val s1 = sign * sinTable[k1]
                    val k2 = 2 * k1
                    val c2 = cosTable[k2]
                    val s2 = sign * sinTable[k2]
                    val k3 = 3 * k1
                    val c3: Double
                    val s3: Double
                    if (k3 < half) {
                        c3 = cosTable[k3]
                        s3 = sign * sinTable[k3]
                    } else {
                        c3 = -cosTable[k3 - half]
                        s3 = -sign * sinTable[k3 - half]
                    }
                    val t0r = re[a]; val t0i = im[a]
                    val t1r = re[c] * c1 - im[c] * s1; val t1i = re[c] * s1 + im[c] * c1
                    val t2r = re[b] * c2 - im[b] * s2; val t2i = re[b] * s2 + im[b] * c2
                    val t3r = re[d] * c3 - im[d] * s3; val t3i = re[d] * s3 + im[d] * c3
                    val ar = t0r + t2r; val ai = t0i + t2i
                    val br = t0r - t2r; val bi = t0i - t2i
                    val cr = t1r + t3r; val ci = t1i + t3i
                    val dr = -sign * (t1i - t3i); val di = sign * (t1r - t3r)
                    re[a] = ar + cr; im[a] = ai + ci
                    re[b] = br + dr; im[b] = bi + di
                    re[c] = ar - cr; im[c] = ai - ci
                    re[d] = br - dr; im[d] = bi - di
                }
                i += blockSize
            }
            quarter = blockSize
        }
        if (inverse) {
            val scale = 1.0 / size
            for (i in 0 until size) {
                re[i] *= scale
                im[i] *= scale
            }
        }
    }
}

/**
 * Streaming polyphase Kaiser-windowed sinc resampler that preserves exact sample alignment.
 */
class SincResampler(
    private val channels: Int,
    private val fromRate: Int,
    private val toRate: Int
) {
    private val ratio = fromRate.toDouble() / toRate
    private val cutoff = minOf(1.0, toRate.toDouble() / fromRate)
    private val reach = (ZERO_CROSSINGS / cutoff).toInt() + 1
    private var buf = FloatArray(0)
    private var bufFrames = 0
    private var bufStart = 0L
    private var outIndex = 0L
    private var ended = false

    private val gcdVal = gcd(fromRate, toRate)
    private val up = toRate / gcdVal
    private val down = fromRate / gcdVal
    private val taps = 2 * reach
    private val phases: Array<FloatArray>? = if (up in 1..MAX_PHASES) {
        Array(up) { p ->
            val frac = p.toDouble() / up
            val h = DoubleArray(taps) { i -> kernel((frac - (i - reach + 1)) * cutoff) }
            val sum = h.sum()
            FloatArray(taps) { (h[it] / sum).toFloat() }
        }
    } else null

    fun push(input: FloatArray): FloatArray {
        if (fromRate == toRate) return input
        append(input, input.size / channels)
        return produce()
    }

    fun finish(): FloatArray {
        if (fromRate == toRate) return FloatArray(0)
        ended = true
        return produce()
    }

    private fun append(input: FloatArray, frames: Int) {
        if (bufFrames + frames > buf.size / channels) {
            buf = buf.copyOf(maxOf(buf.size * 2, (bufFrames + frames) * channels))
        }
        System.arraycopy(input, 0, buf, bufFrames * channels, frames * channels)
        bufFrames += frames
    }

    private fun produce(): FloatArray {
        val totalIn = bufStart + bufFrames
        val chunks = ArrayList<FloatArray>()
        var count = 0
        val block = FloatArray(4096 * channels)
        var n = 0
        while (true) {
            val t = outIndex * ratio
            val last = t.toLong() + reach
            if (!ended && last >= totalIn) break
            if (ended && t >= totalIn) break
            val first = (if (phases != null) outIndex * down / up else t.toLong()) - reach + 1
            if (phases != null && first >= bufStart && first + taps <= totalIn) {
                val h = phases[((outIndex * down) % up).toInt()]
                val base = ((first - bufStart) * channels).toInt()
                for (ch in 0 until channels) {
                    var acc = 0f
                    var at = base + ch
                    for (i in 0 until taps) {
                        acc += buf[at] * h[i]
                        at += channels
                    }
                    block[n * channels + ch] = acc
                }
            } else {
                for (ch in 0 until channels) {
                    var acc = 0.0
                    var norm = 0.0
                    val center = t.toLong()
                    for (k in center - reach + 1..center + reach) {
                        if (k < 0 || k >= totalIn || k < bufStart) continue
                        val w = kernel((t - k) * cutoff)
                        if (w == 0.0) continue
                        acc += buf[((k - bufStart) * channels + ch).toInt()] * w
                        norm += w
                    }
                    block[n * channels + ch] = if (norm != 0.0) (acc / norm).toFloat() else 0f
                }
            }
            n++
            count++
            outIndex++
            if (n == 4096) {
                chunks += block.copyOf()
                n = 0
            }
        }
        if (n > 0) chunks += block.copyOf(n * channels)
        val keepFrom = ((outIndex * ratio).toLong() - reach - 1).coerceAtLeast(bufStart)
        val drop = (keepFrom - bufStart).toInt()
        if (drop > 0) {
            System.arraycopy(buf, drop * channels, buf, 0, (bufFrames - drop) * channels)
            bufFrames -= drop
            bufStart += drop
        }
        val result = FloatArray(count * channels)
        var at = 0
        for (b in chunks) {
            System.arraycopy(b, 0, result, at, b.size)
            at += b.size
        }
        return result
    }

    companion object {
        private const val MAX_PHASES = 4096
        private const val ZERO_CROSSINGS = 32
        private const val PER_UNIT = 512
        private const val BETA = 8.0

        private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

        private val table: DoubleArray by lazy {
            DoubleArray(ZERO_CROSSINGS * PER_UNIT + 2) { i ->
                val x = i.toDouble() / PER_UNIT
                if (x >= ZERO_CROSSINGS) 0.0 else {
                    val sinc = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)
                    val r = x / ZERO_CROSSINGS
                    sinc * bessel0(BETA * sqrt(1.0 - r * r)) / bessel0(BETA)
                }
            }
        }

        private fun kernel(x: Double): Double {
            val a = abs(x) * PER_UNIT
            val i = a.toInt()
            if (i >= ZERO_CROSSINGS * PER_UNIT) return 0.0
            val f = a - i
            return table[i] * (1.0 - f) + table[i + 1] * f
        }

        private fun bessel0(x: Double): Double {
            var sum = 1.0
            var term = 1.0
            var k = 1
            while (term > 1e-12 * sum) {
                term *= (x / (2.0 * k)) * (x / (2.0 * k))
                sum += term
                k++
            }
            return sum
        }
    }
}

/**
 * Exact O(N log N) mixed-radix complex FFT for N = 6144 (3 x 2048) using Radix4Fft(2048).
 */
class MixedRadixFft6144 {
    private val fft2048 = Radix4Fft(SUB_N)
    private val r0 = DoubleArray(SUB_N); private val i0 = DoubleArray(SUB_N)
    private val r1 = DoubleArray(SUB_N); private val i1 = DoubleArray(SUB_N)
    private val r2 = DoubleArray(SUB_N); private val i2 = DoubleArray(SUB_N)

    private val cos1 = DoubleArray(SUB_N) { cos(2.0 * PI * it / N) }
    private val sin1 = DoubleArray(SUB_N) { sin(2.0 * PI * it / N) }
    private val cos2 = DoubleArray(SUB_N) { cos(4.0 * PI * it / N) }
    private val sin2 = DoubleArray(SUB_N) { sin(4.0 * PI * it / N) }

    fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean = false) {
        for (m in 0 until SUB_N) {
            val idx = m * 3
            r0[m] = re[idx];     i0[m] = im[idx]
            r1[m] = re[idx + 1]; i1[m] = im[idx + 1]
            r2[m] = re[idx + 2]; i2[m] = im[idx + 2]
        }
        fft2048.transform(r0, i0, inverse)
        fft2048.transform(r1, i1, inverse)
        fft2048.transform(r2, i2, inverse)

        val sign = if (inverse) 1.0 else -1.0
        val w3Re = -0.5
        val w3Im = sign * SQRT3_HALF

        for (k in 0 until SUB_N) {
            val c1 = cos1[k]; val s1 = sign * sin1[k]
            val c2 = cos2[k]; val s2 = sign * sin2[k]

            val a0r = r0[k]; val a0i = i0[k]
            val a1r = r1[k] * c1 - i1[k] * s1; val a1i = r1[k] * s1 + i1[k] * c1
            val a2r = r2[k] * c2 - i2[k] * s2; val a2i = r2[k] * s2 + i2[k] * c2

            // k
            re[k] = a0r + a1r + a2r
            im[k] = a0i + a1i + a2i

            // k + 2048
            val t1r = a1r * w3Re - a1i * w3Im; val t1i = a1r * w3Im + a1i * w3Re
            val t2r = a2r * w3Re + a2i * w3Im; val t2i = -a2r * w3Im + a2i * w3Re
            re[k + SUB_N] = a0r + t1r + t2r
            im[k + SUB_N] = a0i + t1i + t2i

            // k + 4096
            val u1r = a1r * w3Re + a1i * w3Im; val u1i = -a1r * w3Im + a1i * w3Re
            val u2r = a2r * w3Re - a2i * w3Im; val u2i = a2r * w3Im + a2i * w3Re
            re[k + 2 * SUB_N] = a0r + u1r + u2r
            im[k + 2 * SUB_N] = a0i + u1i + u2i
        }
        if (inverse) {
            val scale = 1.0 / 3.0
            for (k in 0 until N) {
                re[k] *= scale
                im[k] *= scale
            }
        }
    }

    companion object {
        const val N = 6144
        private const val SUB_N = 2048
        private val SQRT3_HALF = sqrt(3.0) / 2.0
    }
}
