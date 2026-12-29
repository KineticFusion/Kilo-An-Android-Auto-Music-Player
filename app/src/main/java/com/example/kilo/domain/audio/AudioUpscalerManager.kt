package com.example.kilo.domain.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.kilo.playback.NativeAudioEngine
import com.example.kilo.playback.engine.KiloEngineLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

enum class OfflineCacheFormat(val label: String) {
    ORIGINAL_STREAM("Original Stream (Small)"),
    UPSCALED_FLAC_24_96("Upscaled Hi-Res FLAC (24-bit/96kHz)")
}

enum class AudioLabVibePreset(val id: Int, val label: String) {
    OFF(0, "Off"),
    CASSETTE_TAPE(1, "Cassette Tape"),
    OUTSIDE_THE_CLUB(2, "Outside the Club"),
    SPATIAL_8D(3, "8D Spatial Orbit")
}

data class SignalPathInfo(
    val sourceLabel: String = "Stream 48kHz",
    val dspLabel: String = "FatLlama 24-bit/96kHz",
    val outputLabel: String = "48kHz / 24-bit",
    val isBitPerfect: Boolean = false,
    val isUsbDacConnected: Boolean = false
) {
    fun summary(): String = "$sourceLabel \u2192 $dspLabel \u2192 $outputLabel"
}

object AudioUpscalerManager {
    private val _signalPath = MutableStateFlow(SignalPathInfo())
    val signalPath: StateFlow<SignalPathInfo> = _signalPath.asStateFlow()

    private val _upscalerEnabled = MutableStateFlow(false) // OFF by default for crystal-clear Spotify/BitChord parity
    val upscalerEnabled: StateFlow<Boolean> = _upscalerEnabled.asStateFlow()

    private val _eqBandsDb = MutableStateFlow(FloatArray(NativeAudioEngine.EQ_BAND_COUNT))
    val eqBandsDb: StateFlow<FloatArray> = _eqBandsDb.asStateFlow()

    private val _reverbMix = MutableStateFlow(0f)
    val reverbMix: StateFlow<Float> = _reverbMix.asStateFlow()

    private val _vibePreset = MutableStateFlow(AudioLabVibePreset.OFF)
    val vibePreset: StateFlow<AudioLabVibePreset> = _vibePreset.asStateFlow()

    private val _cacheFormat = MutableStateFlow(OfflineCacheFormat.ORIGINAL_STREAM)
    val cacheFormat: StateFlow<OfflineCacheFormat> = _cacheFormat.asStateFlow()

    /** True when zero DSP is active so PCM passes bit-accurately untouched (Spotify/BitChord parity). */
    fun isTransparentBypassActive(): Boolean {
        if (_upscalerEnabled.value) return false
        if (_reverbMix.value > 0.001f) return false
        if (_vibePreset.value != AudioLabVibePreset.OFF) return false
        val bands = _eqBandsDb.value
        for (i in bands.indices) {
            if (abs(bands[i]) > 0.05f) return false
        }
        return true
    }

    fun setUpscalerEnabled(enabled: Boolean) {
        _upscalerEnabled.value = enabled
        val cur = _signalPath.value
        runCatching {
            NativeAudioEngine.nativeConfigureUpscaler(48000, cur.isBitPerfect, enabled)
        }
        _signalPath.value = cur.copy(
            dspLabel = when {
                cur.isBitPerfect -> "Bit-Perfect Passthrough"
                enabled -> "FatLlama 24-bit/96kHz"
                else -> "Direct PCM"
            },
            outputLabel = if (enabled || cur.isBitPerfect) "96kHz / 24-bit" else "48kHz / 16-bit"
        )
    }

    fun setCacheFormat(format: OfflineCacheFormat) {
        _cacheFormat.value = format
    }

    fun setEqBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until NativeAudioEngine.EQ_BAND_COUNT) return
        val next = _eqBandsDb.value.copyOf()
        next[bandIndex] = gainDb.coerceIn(-18f, 18f)
        _eqBandsDb.value = next
        runCatching { NativeAudioEngine.nativeSetAudioLabEqBand(bandIndex, next[bandIndex]) }
    }

    fun resetEq() {
        val zeros = FloatArray(NativeAudioEngine.EQ_BAND_COUNT)
        _eqBandsDb.value = zeros
        for (b in zeros.indices) {
            runCatching { NativeAudioEngine.nativeSetAudioLabEqBand(b, 0f) }
        }
    }

    fun setReverbMix(mix: Float) {
        val clamped = mix.coerceIn(0f, 0.75f)
        _reverbMix.value = clamped
        runCatching { NativeAudioEngine.nativeSetAudioLabReverb(clamped) }
    }

    fun setVibePreset(preset: AudioLabVibePreset) {
        _vibePreset.value = preset
        runCatching { NativeAudioEngine.nativeSetAudioLabVibe(preset.id) }
    }

    fun configureForTrack(
        context: Context,
        sourceBadge: String,
        isLosslessNative: Boolean,
        sampleRateHz: Int = 48000
    ) {
        val usbConnected = applyUsbDacBitPerfect(context, isLosslessNative, sampleRateHz)
        ensureDeviceCallbackRegistered(context)
        val upscaling = _upscalerEnabled.value && !isLosslessNative
        runCatching {
            com.example.kilo.playback.FatLlamaAudioProcessor.ensureNativeLoaded()
            NativeAudioEngine.setBitPerfectBypass(usbConnected && isLosslessNative)
            NativeAudioEngine.nativeConfigureUpscaler(sampleRateHz, isLosslessNative, upscaling)
        }
        val sourceLabel = when {
            isLosslessNative -> "$sourceBadge ${sampleRateHz / 1000}kHz"
            else -> "$sourceBadge ${sampleRateHz / 1000}kHz"
        }
        val dspLabel = when {
            isLosslessNative -> "Bit-Perfect Passthrough"
            upscaling -> "FatLlama 24-bit/96kHz"
            else -> "Direct PCM"
        }
        val outLabel = when {
            usbConnected && isLosslessNative -> "USB DAC Bit-Perfect"
            upscaling -> "96kHz / 24-bit"
            else -> "${sampleRateHz / 1000}kHz / 24-bit"
        }
        _signalPath.value = SignalPathInfo(
            sourceLabel = sourceLabel,
            dspLabel = dspLabel,
            outputLabel = outLabel,
            isBitPerfect = isLosslessNative,
            isUsbDacConnected = usbConnected
        )
    }

    @Volatile
    private var deviceCallbackRegistered = false

    private fun ensureDeviceCallbackRegistered(context: Context) {
        if (deviceCallbackRegistered) return
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        synchronized(this) {
            if (deviceCallbackRegistered) return
            deviceCallbackRegistered = true
            am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    val usbRemoved = removedDevices.any {
                        it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    }
                    if (usbRemoved) {
                        val cur = _signalPath.value
                        if (cur.isUsbDacConnected) {
                            KiloEngineLog.info("USB-C DAC hot-unplugged: falling back cleanly from Bit-Perfect to MixBus DSP")
                            NativeAudioEngine.setBitPerfectBypass(false)
                            val upscaling = _upscalerEnabled.value
                            runCatching { NativeAudioEngine.nativeConfigureUpscaler(48000, false, upscaling) }
                            _signalPath.value = cur.copy(
                                isUsbDacConnected = false,
                                isBitPerfect = false,
                                dspLabel = if (upscaling) "FatLlama 24-bit/96kHz" else "Direct PCM",
                                outputLabel = "48kHz / 24-bit"
                            )
                        }
                    }
                }
            }, Handler(Looper.getMainLooper()))
        }
    }

    fun applyUsbDacBitPerfect(context: Context, preferBitPerfect: Boolean, sampleRateHz: Int = 96000): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val usbDevice = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        } ?: return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && preferBitPerfect) {
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val supported = am.getSupportedMixerAttributes(usbDevice)
                val target = supported.firstOrNull {
                    it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                        it.format.sampleRate >= 44100
                } ?: AudioMixerAttributes.Builder(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRateHz.coerceAtLeast(44100))
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .build()
                ).setMixerBehavior(AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT).build()
                am.setPreferredMixerAttributes(attrs, usbDevice, target)
            }
        }
        return true
    }

    /**
     * Parses standard AutoEQ `.txt` (ParametricEQ or GraphicEQ) profiles into KILO's 10 EQ bands.
     */
    fun importAutoEqText(rawText: String): Boolean {
        val gains = FloatArray(NativeAudioEngine.EQ_BAND_COUNT)
        val bandFreqs = NativeAudioEngine.EQ_BAND_FREQUENCIES
        var matched = false

        val filterRegex = Regex("""Filter\s+\d+:\s+ON\s+\w+\s+Fc\s+([\d.]+)\s*Hz\s+Gain\s+([+-]?[\d.]+)\s*dB""", RegexOption.IGNORE_CASE)
        filterRegex.findAll(rawText).forEach { m ->
            val fc = m.groupValues[1].toFloatOrNull() ?: return@forEach
            val gain = m.groupValues[2].toFloatOrNull() ?: return@forEach
            val nearest = bandFreqs.indices.minByOrNull { abs(bandFreqs[it] - fc) } ?: 0
            gains[nearest] = (gains[nearest] + gain).coerceIn(-18f, 18f)
            matched = true
        }

        if (!matched && rawText.contains("GraphicEQ:", ignoreCase = true)) {
            val pairRegex = Regex("""([\d.]+)\s+([+-]?[\d.]+)""")
            pairRegex.findAll(rawText.substringAfter(":")).forEach { m ->
                val fc = m.groupValues[1].toFloatOrNull() ?: return@forEach
                val gain = m.groupValues[2].toFloatOrNull() ?: return@forEach
                val nearest = bandFreqs.indices.minByOrNull { abs(bandFreqs[it] - fc) } ?: 0
                gains[nearest] = gain.coerceIn(-18f, 18f)
                matched = true
            }
        }

        if (matched) {
            // Apply negative preamp headroom if bass/presence boosts exceed +6 dB to prevent digital clipping
            val maxPeak = gains.maxOrNull() ?: 0f
            if (maxPeak > 6f) {
                val shift = maxPeak - 6f
                for (i in gains.indices) {
                    gains[i] = (gains[i] - shift).coerceIn(-12f, 12f)
                }
            }
            _eqBandsDb.value = gains
            gains.forEachIndexed { idx, g ->
                runCatching { NativeAudioEngine.nativeSetAudioLabEqBand(idx, g) }
            }
        }
        return matched
    }
}
