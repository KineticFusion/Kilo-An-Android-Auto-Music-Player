package com.example.kilo.karaoke

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Arrays
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Audio DSP processors for karaoke mode.
 * Includes vocal stem mixing, pitch shifting, and real-time audio processing.
 */
@UnstableApi
object SingDsp {

    private const val TAG = "SingDsp"

    /**
     * Audio processor that mixes vocal and accompaniment stems with configurable levels.
     * Supports real-time vocal level control (0 = karaoke, 1 = original).
     */
    @UnstableApi
    class VocalStemProcessor(
        private var vocalLevel: Float = 1.0f,
        private var accompanimentLevel: Float = 1.0f,
        private val sampleRate: Int = 44100
    ) : AudioProcessor {

        // Internal state for stereo mixing
        private var pendingInput = FloatArray(0)
        private var outputBuffer = FloatArray(0)
        private var isActive = false

        override fun configure(
            inputAudioFormat: AudioFormat
        ): AudioFormat {
            isActive = inputAudioFormat.channelCount == 2 && inputAudioFormat.sampleRate == sampleRate
            if (!isActive) {
                Log.w(TAG, "VocalStemProcessor: Expected stereo 44.1kHz, got ${inputAudioFormat.channelCount}ch ${inputAudioFormat.sampleRate}Hz")
            }
            return inputAudioFormat
        }

        override fun isActive(): Boolean = isActive

        override fun queueInput(inputBuffer: ByteBuffer) {
            val floatsNeeded = inputBuffer.remaining() / 4
            if (pendingInput.size < floatsNeeded) {
                pendingInput = FloatArray(floatsNeeded)
            }
            val floatBuffer = inputBuffer.asFloatBuffer()
            floatBuffer.get(pendingInput, 0, floatsNeeded)
        }

        override fun getOutput(): ByteBuffer {
            if (!isActive || pendingInput.isEmpty()) return AudioProcessor.EMPTY_BUFFER

            val floatsAvailable = pendingInput.size
            val outputFloats = floatsAvailable
            if (this.outputBuffer.size < outputFloats) {
                this.outputBuffer = FloatArray(outputFloats)
            }

            // Apply vocal level mixing
            // Input is assumed to be interleaved stereo: [L, R, L, R, ...]
            // We treat left channel as vocals, right as accompaniment (or pre-separated stems)
            for (i in 0 until floatsAvailable step 2) {
                val vocalSample = pendingInput[i]
                val accSample = pendingInput[i + 1]

                // Mix: output = vocalLevel * vocals + accompanimentLevel * accompaniment
                this.outputBuffer[i] = vocalLevel * vocalSample + accompanimentLevel * accSample
                this.outputBuffer[i + 1] = vocalLevel * vocalSample + accompanimentLevel * accSample
            }

            // Convert float samples to 16-bit PCM in a ByteBuffer
            val byteBuffer = ByteBuffer.allocateDirect(outputFloats * 2).order(ByteOrder.nativeOrder())
            val shortBuffer = byteBuffer.asShortBuffer()
            for (i in 0 until outputFloats) {
                val sample = (this.outputBuffer[i] * 32767f).coerceIn(-32768f, 32767f).toInt()
                shortBuffer.put(sample.toShort())
            }
            byteBuffer.rewind()
            pendingInput = FloatArray(0)
            return byteBuffer
        }

        override fun queueEndOfStream() {
            // No-op
        }

        override fun isEnded(): Boolean = !isActive && pendingInput.isEmpty()

        override fun flush() {
            pendingInput = FloatArray(0)
        }

        override fun reset() {
            pendingInput = FloatArray(0)
            outputBuffer = FloatArray(0)
        }

        /** Update vocal level (0.0 = karaoke/no vocals, 1.0 = full vocals) */
        fun setVocalLevel(level: Float) {
            vocalLevel = level.coerceIn(0f, 1f)
        }

        /** Update accompaniment level (0.0 = mute backing, 1.0 = full backing) */
        fun setAccompanimentLevel(level: Float) {
            accompanimentLevel = level.coerceIn(0f, 1f)
        }

        fun getVocalLevel(): Float = vocalLevel
        fun getAccompanimentLevel(): Float = accompanimentLevel
    }

    /**
     * Pitch shift processor using PSOLA (Pitch Synchronous Overlap-Add) algorithm.
     * Supports pitch shifting from -6 to +6 semitones.
     */
    @UnstableApi
    class PitchShiftProcessor(
        private var semitones: Int = 0,
        private val sampleRate: Int = 44100,
        private val frameSize: Int = 2048,
        private val hopSize: Int = 512
    ) : AudioProcessor {

        private var pitchRatio = 1.0
        private var isActive = false
        private val window = FloatArray(frameSize)
        private var inputBuffer = FloatArray(0)
        private var outputBuffer = FloatArray(0)
        private var inputPos = 0
        private var outputPos = 0
        private var synthesisBuffer = FloatArray(0)

        init {
            // Precompute Hann window
            for (i in 0 until frameSize) {
                window[i] = (0.5 * (1.0 - cos(2.0 * PI * i / (frameSize - 1)))).toFloat()
            }
            updatePitchRatio()
        }

        private fun updatePitchRatio() {
            pitchRatio = 2.0.pow(semitones / 12.0)
        }

        override fun configure(
            inputAudioFormat: AudioFormat
        ): AudioFormat {
            isActive = inputAudioFormat.sampleRate == sampleRate &&
                    inputAudioFormat.channelCount in 1..2
            if (!isActive) {
                Log.w(TAG, "PitchShiftProcessor: Unsupported format ${inputAudioFormat.channelCount}ch ${inputAudioFormat.sampleRate}Hz")
            }
            // Ensure buffers are large enough
            val maxFrames = (frameSize * 2).coerceAtLeast(inputAudioFormat.sampleRate / 10)
            if (inputBuffer.size < maxFrames) inputBuffer = FloatArray(maxFrames)
            if (outputBuffer.size < maxFrames) outputBuffer = FloatArray(maxFrames)
            if (synthesisBuffer.size < maxFrames) synthesisBuffer = FloatArray(maxFrames)
            return inputAudioFormat
        }

        override fun isActive(): Boolean = isActive && semitones != 0

        override fun queueInput(inputBuffer: ByteBuffer) {
            if (!isActive || semitones == 0) {
                // Passthrough
                return
            }

            val floatsNeeded = inputBuffer.remaining() / 4
            val floatBuffer = inputBuffer.asFloatBuffer()

            // Simple ring buffer approach for PSOLA
            // In a full implementation, this would do proper pitch detection and PSOLA
            // For now, we do a basic time-stretch/resample approach
            val availableSpace = this.inputBuffer.size - inputPos
            val toCopy = minOf(floatsNeeded, availableSpace)

            floatBuffer.get(this.inputBuffer, inputPos, toCopy)
            inputPos += toCopy
        }

        override fun getOutput(): ByteBuffer {
            if (!isActive || semitones == 0) return AudioProcessor.EMPTY_BUFFER

            // Simple pitch shift via resampling (placeholder for proper PSOLA)
            // This is a basic implementation - real PSOLA needs pitch detection
            val framesToProcess = minOf(inputPos, frameSize)
            if (framesToProcess < hopSize) return AudioProcessor.EMPTY_BUFFER

            // Apply window and overlap-add with pitch ratio
            // This is a simplified version - proper implementation needs:
            // 1. Pitch detection (autocorrelation/yin)
            // 2. Pitch-synchronous windowing
            // 3. Overlap-add with pitch-scaled hops

            val processedFrames = (framesToProcess.toDouble() * pitchRatio).toInt().coerceAtMost(this.outputBuffer.size)
            var outIdx = 0

            for (i in 0 until processedFrames) {
                // Simple linear interpolation resampling
                val iDouble = i.toDouble()
                val srcIdx = (iDouble / pitchRatio).coerceAtMost((framesToProcess - 1).toDouble()).toInt()
                val frac = (iDouble / pitchRatio) - srcIdx.toDouble()
                val idx0 = srcIdx.coerceAtMost(framesToProcess - 1)
                val idx1 = (srcIdx + 1).coerceAtMost(framesToProcess - 1)

                val sample0 = inputBuffer[idx0] * window[idx0.coerceAtMost(frameSize - 1)]
                val sample1 = inputBuffer[idx1] * window[idx1.coerceAtMost(frameSize - 1)]
                val interpolated = sample0 + frac.toFloat() * (sample1 - sample0)

                if (outIdx < this.outputBuffer.size) {
                    this.outputBuffer[outIdx] = interpolated
                    outIdx++
                }
            }

            // Write to output ByteBuffer as 16-bit PCM
            val byteBuffer = ByteBuffer.allocateDirect(outIdx * 2).order(ByteOrder.nativeOrder())
            val shortBuffer = byteBuffer.asShortBuffer()
            for (i in 0 until outIdx) {
                val sample = (this.outputBuffer[i] * 32767f).coerceIn(-32768f, 32767f).toInt()
                shortBuffer.put(sample.toShort())
            }
            byteBuffer.rewind()

            // Shift remaining input
            val consumed = (hopSize.toDouble() * pitchRatio).toInt()
            if (consumed < inputPos) {
                System.arraycopy(inputBuffer, consumed, inputBuffer, 0, inputPos - consumed)
                inputPos -= consumed
            } else {
                inputPos = 0
            }

            return byteBuffer
        }

        override fun queueEndOfStream() {
            // No-op
        }

        override fun isEnded(): Boolean = !isActive && inputPos == 0

        override fun flush() {
            inputPos = 0
        }

        override fun reset() {
            inputPos = 0
            outputPos = 0
            Arrays.fill(inputBuffer, 0f)
            Arrays.fill(outputBuffer, 0f)
            Arrays.fill(synthesisBuffer, 0f)
        }

        /** Set pitch shift in semitones (-6 to +6) */
        fun setSemitones(semitones: Int) {
            this.semitones = semitones.coerceIn(-6, 6)
            updatePitchRatio()
        }

        fun getSemitones(): Int = semitones
    }

    /**
     * High-quality pitch shifter using Rubber Band library approach (placeholder).
     * This would integrate with a native library for production use.
     */
    @UnstableApi
    class RubberBandPitchShifter(
        private val sampleRate: Int = 44100,
        private var semitones: Int = 0
    ) {
        private var pitchRatio = 1.0
        private var nativeHandle: Long = 0
        private val TAG = "RubberBandPitchShifter"

        init {
            updateRatio()
        }

        private fun updateRatio() {
            pitchRatio = 2.0.pow(semitones / 12.0)
        }

        fun setSemitones(semitones: Int) {
            this.semitones = semitones.coerceIn(-12, 12)
            updateRatio()
            // In native implementation: rubberband_set_pitch_ratio(nativeHandle, pitchRatio)
        }

        fun getSemitones(): Int = semitones

        fun process(input: FloatArray, output: FloatArray): Int {
            // Placeholder - would call native Rubber Band library
            // For now, simple copy
            val len = minOf(input.size, output.size)
            System.arraycopy(input, 0, output, 0, len)
            return len
        }

        fun flush(): FloatArray {
            // Return remaining buffered output
            return FloatArray(0)
        }

        fun reset() {
            // Reset internal state
        }

        companion object {
            @Volatile private var loaded = false

            fun loadLibrary(): Boolean {
                if (loaded) return true
                return try {
                    System.loadLibrary("rubberband")
                    loaded = true
                    true
                } catch (e: UnsatisfiedLinkError) {
                    Log.w("RubberBandPitchShifter", "Native library not available", e)
                    false
                }
            }
        }
    }

    /**
     * Real-time karaoke mixer that combines:
     * - Vocal stem (from separation)
     * - Accompaniment stem (from separation)
     * - Live microphone input
     * With individual level controls and effects.
     */
    @UnstableApi
    class KaraokeMixer(
        private val sampleRate: Int = 44100,
        private val bufferSize: Int = 4096
    ) {
        private var vocalLevel: Float = 0.0f      // 0 = karaoke, 1 = original vocals
        private var accompanimentLevel: Float = 1.0f
        private var micLevel: Float = 1.0f
        private var reverbLevel: Float = 0.0f
        private var echoLevel: Float = 0.0f

        private val vocalBuffer = FloatArray(bufferSize)
        private val accBuffer = FloatArray(bufferSize)
        private val micBuffer = FloatArray(bufferSize)
        private val outputBuffer = FloatArray(bufferSize * 2) // Stereo
        private val reverbBuffer = FloatArray(bufferSize * 4) // Simple delay line
        private var reverbPos = 0

        fun setVocalLevel(level: Float) {
            vocalLevel = level.coerceIn(0f, 1f)
        }

        fun setAccompanimentLevel(level: Float) {
            accompanimentLevel = level.coerceIn(0f, 1f)
        }

        fun setMicLevel(level: Float) {
            micLevel = level.coerceIn(0f, 2f)
        }

        fun setReverbLevel(level: Float) {
            reverbLevel = level.coerceIn(0f, 1f)
        }

        fun setEchoLevel(level: Float) {
            echoLevel = level.coerceIn(0f, 1f)
        }

        /**
         * Mix one frame of audio.
         * @param vocalIn Vocal stem input (mono or stereo interleaved)
         * @param accIn Accompaniment stem input (mono or stereo interleaved)
         * @param micIn Microphone input (mono)
         * @param out Output buffer (stereo interleaved)
         * @param frameCount Number of frames to process
         */
        fun mix(
            vocalIn: FloatArray,
            accIn: FloatArray,
            micIn: FloatArray,
            out: FloatArray,
            frameCount: Int
        ) {
            for (i in 0 until frameCount) {
                // Get vocal sample (mono -> stereo)
                val vocalSample = if (vocalIn.size > i) vocalIn[i] * vocalLevel else 0f
                val accSample = if (accIn.size > i) accIn[i] * accompanimentLevel else 0f
                val micSample = if (micIn.size > i) micIn[i] * micLevel else 0f

                // Simple reverb using delay line
                val drySignal = vocalSample + accSample + micSample
                val delaySamples = (sampleRate * 0.05).toInt() // 50ms delay
                val delayedIndex = (reverbPos - delaySamples + reverbBuffer.size) % reverbBuffer.size
                val wetSignal = reverbBuffer[delayedIndex] * reverbLevel * 0.5f

                // Store for future reverb
                reverbBuffer[reverbPos] = drySignal
                reverbPos = (reverbPos + 1) % reverbBuffer.size

                // Echo
                val echoSamples = (sampleRate * 0.25).toInt() // 250ms echo
                val echoIndex = (reverbPos - echoSamples + reverbBuffer.size) % reverbBuffer.size
                val echoSignal = reverbBuffer[echoIndex] * echoLevel * 0.3f

                val finalSample = drySignal + wetSignal + echoSignal

                // Write stereo output
                out[i * 2] = finalSample.coerceIn(-1f, 1f)     // Left
                out[i * 2 + 1] = finalSample.coerceIn(-1f, 1f) // Right
            }
        }

        fun reset() {
            Arrays.fill(vocalBuffer, 0f)
            Arrays.fill(accBuffer, 0f)
            Arrays.fill(micBuffer, 0f)
            Arrays.fill(outputBuffer, 0f)
            Arrays.fill(reverbBuffer, 0f)
            reverbPos = 0
        }
    }

    /**
     * Real-time Mid-Side Vocal Removal Processor for ExoPlayer AudioProcessor chain.
     * Implements mid-side stereo processing for karaoke vocal separation fallback.
     *
     * Mid = (Left + Right) / 2  -> Contains center-panned content (typically vocals)
     * Side = (Left - Right) / 2 -> Contains stereo-panned content (typically instruments)
     *
     * By adjusting vocalLevel and accompanimentLevel:
     * - vocalLevel=0, accompanimentLevel=1: Full karaoke (vocals removed, backing only)
     * - vocalLevel=1, accompanimentLevel=1: Original stereo
     * - vocalLevel=1, accompanimentLevel=0: Isolated vocals (center channel)
     */
    @UnstableApi
    class MidSideVocalRemovalProcessor(
        private var vocalLevel: Float = 0.0f,         // 0 = karaoke (no vocals), 1 = full vocals
        private var accompanimentLevel: Float = 1.0f, // 0 = mute backing, 1 = full backing
        private val sampleRate: Int = 44100
    ) : AudioProcessor {

        private var pendingInput = FloatArray(0)
        private var outputBuffer = FloatArray(0)
        private var isActive = false

        override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
            isActive = inputAudioFormat.channelCount == 2 && inputAudioFormat.sampleRate == sampleRate
            if (!isActive) {
                Log.w(TAG, "MidSideVocalRemovalProcessor: Expected stereo ${sampleRate}Hz, got ${inputAudioFormat.channelCount}ch ${inputAudioFormat.sampleRate}Hz")
            }
            return inputAudioFormat
        }

        override fun isActive(): Boolean = isActive

        override fun queueInput(inputBuffer: ByteBuffer) {
            val floatsNeeded = inputBuffer.remaining() / 4
            if (pendingInput.size < floatsNeeded) {
                pendingInput = FloatArray(floatsNeeded)
            }
            val floatBuffer = inputBuffer.asFloatBuffer()
            floatBuffer.get(pendingInput, 0, floatsNeeded)
        }

        override fun getOutput(): ByteBuffer {
            if (!isActive || pendingInput.isEmpty()) return AudioProcessor.EMPTY_BUFFER

            val floatsAvailable = pendingInput.size
            val outputFloats = floatsAvailable
            if (outputBuffer.size < outputFloats) {
                outputBuffer = FloatArray(outputFloats)
            }

            // Apply mid-side vocal removal with low-mid bass/kick protection
            // Input is interleaved stereo: [L, R, L, R, ...]
            var lowMid = 0f
            val alpha = 0.028f // Preserves bass & kick drums below ~200 Hz
            for (i in 0 until floatsAvailable step 2) {
                val left = pendingInput[i]
                val right = pendingInput[i + 1]

                // Mid-Side decomposition
                val mid = (left + right) * 0.5f     // Center content (vocals + bass)
                val side = (left - right) * 0.5f    // Stereo content (instruments)

                lowMid += alpha * (mid - lowMid)
                val vocal = mid - lowMid

                // Output Left  = (lowMid + side) * accompanimentLevel + vocal * vocalLevel
                // Output Right = (lowMid - side) * accompanimentLevel + vocal * vocalLevel
                val outLeft = (lowMid + side) * accompanimentLevel + vocal * vocalLevel
                val outRight = (lowMid - side) * accompanimentLevel + vocal * vocalLevel

                outputBuffer[i] = outLeft.coerceIn(-1f, 1f)
                outputBuffer[i + 1] = outRight.coerceIn(-1f, 1f)
            }

            // Convert float samples to 16-bit PCM in a ByteBuffer
            val byteBuffer = ByteBuffer.allocateDirect(outputFloats * 2).order(ByteOrder.nativeOrder())
            val shortBuffer = byteBuffer.asShortBuffer()
            for (i in 0 until outputFloats) {
                val sample = (outputBuffer[i] * 32767f).coerceIn(-32768f, 32767f).toInt()
                shortBuffer.put(sample.toShort())
            }
            byteBuffer.rewind()
            pendingInput = FloatArray(0)
            return byteBuffer
        }

        override fun queueEndOfStream() {
            // No-op
        }

        override fun isEnded(): Boolean = !isActive && pendingInput.isEmpty()

        override fun flush() {
            pendingInput = FloatArray(0)
        }

        override fun reset() {
            pendingInput = FloatArray(0)
            outputBuffer = FloatArray(0)
        }

        /** Update vocal level (0.0 = karaoke/no vocals, 1.0 = full vocals) */
        fun setVocalLevel(level: Float) {
            vocalLevel = level.coerceIn(0f, 1f)
        }

        /** Update accompaniment level (0.0 = mute backing, 1.0 = full backing) */
        fun setAccompanimentLevel(level: Float) {
            accompanimentLevel = level.coerceIn(0f, 1f)
        }

        fun getVocalLevel(): Float = vocalLevel
        fun getAccompanimentLevel(): Float = accompanimentLevel
    }
}