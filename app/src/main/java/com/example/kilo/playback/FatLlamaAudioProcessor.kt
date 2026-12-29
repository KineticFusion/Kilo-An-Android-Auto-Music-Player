package com.example.kilo.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Media3 AudioProcessor attached to ExoPlayer's DefaultAudioSink so EVERY song
 * (YTM, Spotify-resolved, JioSaavn, Downloads, Local FLAC, Radio, Android Auto)
 * passes through the C++ FatLlama 24-bit/96kHz Upscaler & Audio Lab DSP Suite.
 */
@UnstableApi
class FatLlamaAudioProcessor : BaseAudioProcessor() {

    companion object {
        @Volatile
        private var nativeLoaded = false

        fun ensureNativeLoaded(): Boolean {
            if (nativeLoaded) return true
            return synchronized(this) {
                if (nativeLoaded) true
                else runCatching {
                    System.loadLibrary("kilomixer")
                    NativeAudioEngine.nativeConfigureUpscaler(48000, bitPerfectPassthrough = false, enabled = false)
                    nativeLoaded = true
                    true
                }.getOrDefault(false)
            }
        }
    }

    private var floatScratch = FloatArray(8192 * 2)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        ensureNativeLoaded()
        val enc = inputAudioFormat.encoding
        if (inputAudioFormat.channelCount != 2 ||
            (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT)
        ) {
            return AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val ready = ensureNativeLoaded()
        val enc = inputAudioFormat.encoding
        val bytesPerSample = if (enc == C.ENCODING_PCM_FLOAT) 4 else 2
        val totalSamples = remaining / bytesPerSample
        val numFrames = totalSamples / 2
        if (numFrames <= 0) return

        val outBuf = replaceOutputBuffer(remaining)
        // Bit-accurate passthrough when Upscaler + EQ + Reverb + Vibe are all OFF (exact Spotify/BitChord clarity!)
        if (!ready || com.example.kilo.domain.audio.AudioUpscalerManager.isTransparentBypassActive()) {
            outBuf.put(inputBuffer)
            outBuf.flip()
            return
        }

        if (floatScratch.size < totalSamples) {
            floatScratch = FloatArray(totalSamples)
        }

        val dup = inputBuffer.asReadOnlyBuffer().order(inputBuffer.order())
        if (enc == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until totalSamples) {
                floatScratch[i] = dup.getFloat()
            }
        } else {
            for (i in 0 until totalSamples) {
                floatScratch[i] = dup.getShort() / 32768f
            }
        }
        inputBuffer.position(inputBuffer.limit())

        NativeAudioEngine.nativeProcessDspBlock(floatScratch, numFrames)

        if (enc == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until totalSamples) {
                outBuf.putFloat(floatScratch[i].coerceIn(-1f, 1f))
            }
        } else {
            for (i in 0 until totalSamples) {
                val s = (floatScratch[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                outBuf.putShort(s)
            }
        }
        outBuf.flip()
    }
}
