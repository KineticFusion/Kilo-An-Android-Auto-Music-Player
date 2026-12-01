package com.example.kilo.qol

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Audiophile "Stats for Nerds" live sheet (PRD Phase 4, niche #1).
 * Expandable technical readout; fed by the audio renderer's active `Format`.
 */
object StatsForNerds {

    @Volatile var enabled: Boolean = false

    data class Snapshot(
        val codec: String? = null,        // AAC / Opus / FLAC / MP3 / ALAC / PCM / E-AC-3 JOC
        val mimeType: String? = null,
        val sampleRateHz: Int = 0,
        val bitrateKbps: Int = 0,
        val channels: Int = 0,
        val bitDepth: Int? = null,
        val bufferedMs: Long = 0,
        val httpHost: String? = null,
        val urlTtlCountdownMs: Long? = null,
        val activeDspChain: List<String> = emptyList(),
        val audioSessionId: Int = 0
    ) {
        val isLossless: Boolean
            get() = codec?.uppercase(Locale.ROOT) in setOf("FLAC", "ALAC", "PCM", "WAV", "APE", "DSD")
        val isHiRes: Boolean get() = (bitDepth ?: 16) > 16 || sampleRateHz > 48_000
        val isHiQuality: Boolean get() = bitrateKbps >= 256
    }

    private val _current = MutableStateFlow<Snapshot?>(null)
    val current: StateFlow<Snapshot?> = _current.asStateFlow()

    fun update(snapshot: Snapshot?) { _current.value = snapshot }
    fun clear() { _current.value = null }

    fun codecLabel(mimeType: String?): String? = when (mimeType?.lowercase(Locale.ROOT)) {
        "audio/mp4a-latm", "audio/aac" -> "AAC"
        "audio/opus" -> "Opus"
        "audio/flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        "audio/alac" -> "ALAC"
        "audio/raw", "audio/pcm" -> "PCM"
        "audio/eac3", "audio/eac3-joc" -> if (mimeType?.contains("joc", true) == true) "Dolby Atmos" else "E-AC-3"
        "audio/vnd.dts" -> "DTS"
        null -> null
        else -> mimeType?.substringAfterLast('/')?.uppercase(Locale.ROOT)
    }

    fun megahertzLabel(hz: Int): String? = if (hz <= 0) null else "%.1f kHz".format(Locale.ROOT, hz / 1000f)

    /** `" · "`-joined `codec · depth · kHz · kbps · channels`, e.g. `FLAC · 24-bit · 96.0 kHz · 2304 kbps · Stereo`. */
    fun describe(s: Snapshot): String? {
        val parts = buildList {
            (s.codec ?: codecLabel(s.mimeType))?.let(::add)
            s.bitDepth?.let { add("$it-bit") }
            megahertzLabel(s.sampleRateHz)?.let(::add)
            if (s.bitrateKbps > 0) add("${s.bitrateKbps} kbps")
            when (s.channels) { 0 -> {}; 1 -> add("Mono"); 2 -> add("Stereo"); else -> add("${s.channels}ch") }
        }
        return parts.joinToString(" · ").takeIf { it.isNotEmpty() }
    }

    fun qualityPill(s: Snapshot?): String? = when {
        s == null -> null
        s.isLossless && s.isHiRes -> "Hi-Res Lossless"
        s.isLossless -> "Lossless"
        s.codec?.equals("Dolby Atmos", true) == true || s.mimeType?.contains("joc", true) == true -> "Dolby Atmos"
        s.isHiQuality -> "High Quality"
        else -> null
    }
}
