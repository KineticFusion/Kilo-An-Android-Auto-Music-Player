package com.example.kilo.karaoke

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import java.io.IOException
import java.nio.ByteOrder

/**
 * Decodes an audio file chunk-by-chunk into stereo float PCM at its native sample rate.
 * Prefers software codecs so hardware audio decoders remain free for ExoPlayer.
 */
class AudioStreamDecoder(
    context: Context,
    uri: Uri,
    audioTrackIndex: Int = 0
) : AutoCloseable {

    class CancelledException : IOException("Audio decoding cancelled")

    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val bufferInfo = MediaCodec.BufferInfo()

    var codecName: String = ""
        private set
    var sampleRate: Int
        private set
    private var channels: Int
    private var isFloatPcm = false
    val totalFrames: Long

    var firstFrame: Long = -1L
        private set

    @Volatile
    private var cancelled = false
    private var inputDone = false
    private var outputDone = false
    private var pending = FloatArray(PIECE_FRAMES * 4)
    private var pendingFrames = 0
    private var shortScratch = ShortArray(8192)

    init {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).filter {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        }.getOrNull(audioTrackIndex) ?: throw IOException("No audio track found in source")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        totalFrames = if (format.containsKey(MediaFormat.KEY_DURATION)) {
            format.getLong(MediaFormat.KEY_DURATION) * sampleRate / 1_000_000L
        } else 0L
        codec = openDecoder(format)
    }

    private fun openDecoder(format: MediaFormat): MediaCodec {
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        for (name in orderedDecoderNames(mime)) {
            val candidate = runCatching { MediaCodec.createByCodecName(name) }.getOrNull() ?: continue
            val ok = runCatching {
                candidate.configure(format, null, null, 0)
                candidate.start()
            }.isSuccess
            if (ok) {
                codecName = name
                return candidate
            }
            runCatching { candidate.release() }
        }
        return MediaCodec.createDecoderByType(mime).also {
            it.configure(format, null, null, 0)
            it.start()
            codecName = it.name
        }
    }

    fun cancel() {
        cancelled = true
    }

    fun seekToUs(positionUs: Long) {
        extractor.seekTo(positionUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
    }

    fun readChunk(): FloatArray? {
        var lastProgressNs = System.nanoTime()
        while (!outputDone && pendingFrames < PIECE_FRAMES) {
            if (cancelled) throw CancelledException()
            if (System.nanoTime() - lastProgressNs > STALL_TIMEOUT_NS) {
                throw IOException("Audio decoder stalled")
            }
            var progressed = false
            while (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(0)
                if (inIdx < 0) break
                val buf = codec.getInputBuffer(inIdx)!!
                val size = extractor.readSampleData(buf, 0)
                if (size < 0) {
                    codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                    extractor.advance()
                }
                progressed = true
            }
            while (true) {
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 0)
                if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) break
                progressed = true
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    applyOutputFormat(codec.outputFormat)
                    continue
                }
                if (outIdx < 0) continue
                drainOutputBuffer(outIdx)
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    outputDone = true
                    break
                }
            }
            if (progressed) lastProgressNs = System.nanoTime()
            if (!progressed && !outputDone) {
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000)
                if (outIdx >= 0) {
                    lastProgressNs = System.nanoTime()
                    drainOutputBuffer(outIdx)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    applyOutputFormat(codec.outputFormat)
                }
            }
        }
        if (pendingFrames == 0) return null
        val out = pending.copyOf(pendingFrames * 2)
        pendingFrames = 0
        return out
    }

    private fun applyOutputFormat(format: MediaFormat) {
        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        isFloatPcm = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
    }

    private fun drainOutputBuffer(outIdx: Int) {
        val buf = codec.getOutputBuffer(outIdx)!!.order(ByteOrder.nativeOrder())
        buf.position(bufferInfo.offset)
        buf.limit(bufferInfo.offset + bufferInfo.size)
        val sampleCount = if (isFloatPcm) bufferInfo.size / 4 else bufferInfo.size / 2
        val frames = sampleCount / channels
        if (firstFrame < 0 && frames > 0) {
            firstFrame = maxOf(0L, Math.round(bufferInfo.presentationTimeUs * sampleRate / 1e6))
        }
        if ((pendingFrames + frames) * 2 > pending.size) {
            pending = pending.copyOf(maxOf(pending.size * 2, (pendingFrames + frames) * 2))
        }
        var at = pendingFrames * 2
        if (!isFloatPcm && channels == 2) {
            val count = frames * 2
            if (shortScratch.size < count) {
                shortScratch = ShortArray(count)
            }
            buf.asShortBuffer().get(shortScratch, 0, count)
            val invScale = 1f / 32768f
            for (i in 0 until count) {
                pending[at + i] = shortScratch[i] * invScale
            }
        } else {
            for (f in 0 until frames) {
                var left = 0f
                var right = 0f
                for (ch in 0 until channels) {
                    val sample = if (isFloatPcm) buf.float else buf.short / 32768f
                    if (ch == 0) left = sample else if (ch == 1) right = sample
                }
                pending[at] = left
                pending[at + 1] = if (channels == 1) left else right
                at += 2
            }
        }
        pendingFrames += frames
        codec.releaseOutputBuffer(outIdx, false)
    }

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }

    companion object {
        private const val PIECE_FRAMES = 24_000
        private const val STALL_TIMEOUT_NS = 10_000_000_000L

        fun orderedDecoderNames(mime: String): List<String> {
            val infos = runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            }.getOrDefault(emptyArray())
                .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, ignoreCase = true) } }
            val pairs = infos.map { info ->
                val sw = if (Build.VERSION.SDK_INT >= 29) info.isSoftwareOnly else isSoftwareName(info.name)
                info.name to sw
            }
            return pairs.filter { it.second || isSoftwareName(it.first) }.map { it.first } +
                pairs.filterNot { it.second || isSoftwareName(it.first) }.map { it.first }
        }

        private fun isSoftwareName(name: String): Boolean =
            name.startsWith("c2.android.") || name.startsWith("OMX.google.")
    }
}
