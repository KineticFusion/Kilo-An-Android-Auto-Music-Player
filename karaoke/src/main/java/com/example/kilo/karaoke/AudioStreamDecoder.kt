package com.example.kilo.karaoke

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import java.io.IOException
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Decodes an audio file chunk-by-chunk into stereo float PCM at its native sample rate.
 * Prefers software codecs so hardware audio decoders remain free for ExoPlayer.
 */
class AudioStreamDecoder(
    context: Context,
    uri: Uri,
    audioTrackIndex: Int = 0,
    private val preferHardware: Boolean = false,
    private val usePcm16: Boolean = false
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
    private var pendingPcm16 = ShortArray(if (usePcm16) PIECE_FRAMES * 4 else 0)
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
        if (preferHardware) {
            runCatching { format.setInteger(MediaFormat.KEY_PRIORITY, 0) }
            runCatching {
                return MediaCodec.createDecoderByType(mime).also {
                    it.configure(format, null, null, 0)
                    it.start()
                    codecName = it.name
                }
            }
        }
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

    fun readPcm16FramesInto(dst: ShortArray): Int {
        val maxFrames = (dst.size / 2).coerceAtLeast(1)
        val targetFrames = minOf(PIECE_FRAMES, maxFrames)
        var lastProgressNs = System.nanoTime()
        while (!outputDone && pendingFrames < targetFrames) {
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
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 250)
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
        if (pendingFrames == 0) return 0
        val count = minOf(pendingFrames, maxFrames)
        System.arraycopy(pendingPcm16, 0, dst, 0, count * 2)
        val rem = pendingFrames - count
        if (rem > 0) {
            System.arraycopy(pendingPcm16, count * 2, pendingPcm16, 0, rem * 2)
        }
        pendingFrames = rem
        return count
    }

    fun readFramesInto(dst: FloatArray): Int {
        val maxFrames = (dst.size / 2).coerceAtLeast(1)
        val targetFrames = minOf(PIECE_FRAMES, maxFrames)
        var lastProgressNs = System.nanoTime()
        while (!outputDone && pendingFrames < targetFrames) {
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
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 250)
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
        if (pendingFrames == 0) return 0
        val count = minOf(pendingFrames, maxFrames)
        System.arraycopy(pending, 0, dst, 0, count * 2)
        val rem = pendingFrames - count
        if (rem > 0) {
            System.arraycopy(pending, count * 2, pending, 0, rem * 2)
        }
        pendingFrames = rem
        return count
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
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 250)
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
        if (usePcm16) {
            if ((pendingFrames + frames) * 2 > pendingPcm16.size) {
                pendingPcm16 = pendingPcm16.copyOf(maxOf(pendingPcm16.size * 2, (pendingFrames + frames) * 2))
            }
            var at = pendingFrames * 2
            if (!isFloatPcm && channels == 2) {
                buf.asShortBuffer().get(pendingPcm16, at, frames * 2)
            } else {
                for (f in 0 until frames) {
                    var left = 0f
                    var right = 0f
                    for (ch in 0 until channels) {
                        val sample = if (isFloatPcm) buf.float else buf.short / 32768f
                        if (ch == 0) left = sample else if (ch == 1) right = sample
                    }
                    pendingPcm16[at] = (left.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    pendingPcm16[at + 1] = ((if (channels == 1) left else right).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    at += 2
                }
            }
            pendingFrames += frames
            codec.releaseOutputBuffer(outIdx, false)
            return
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
        private const val PIECE_FRAMES = 96_000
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

/**
 * Event-driven MediaCodec.Callback decoder for a time slice [startUs, endUs).
 * Eliminates dequeue polling IPC spins and enables parallel multi-slice decoding.
 */
object FastPcm16SliceDecoder {
    private const val CHUNK_FRAMES = 96_000

    data class SliceProbe(
        val durationUs: Long,
        val cutTimestampsUs: LongArray,
        val sampleRate: Int
    )

    fun probeSlices(context: Context, uri: Uri, slices: Int): SliceProbe {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track found in source")
            extractor.selectTrack(track)
            val fmt = extractor.getTrackFormat(track)
            val sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
            if (slices <= 1 || durUs < 20_000_000L) {
                return SliceProbe(durUs, longArrayOf(0L, Long.MAX_VALUE), sr)
            }
            val cuts = LongArray(slices + 1)
            cuts[0] = 0L
            cuts[slices] = Long.MAX_VALUE
            var valid = true
            for (i in 1 until slices) {
                val target = (durUs * i) / slices
                extractor.seekTo(target, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val pts = extractor.sampleTime
                if (pts <= cuts[i - 1] || pts >= durUs) {
                    valid = false
                    break
                }
                cuts[i] = pts
            }
            if (!valid) SliceProbe(durUs, longArrayOf(0L, Long.MAX_VALUE), sr)
            else SliceProbe(durUs, cuts, sr)
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun decodeSlice(
        context: Context,
        uri: Uri,
        startUs: Long,
        endUs: Long,
        onChunk: (ShortArray, Int) -> Unit
    ): Int {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val ht = HandlerThread("kilo-dec-slice").apply { start() }
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track found in source")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var isFloatPcm = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            runCatching { format.setInteger(MediaFormat.KEY_PRIORITY, 0) }
            if (startUs > 0L) {
                extractor.seekTo((startUs - 60_000L).coerceAtLeast(0L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mc = MediaCodec.createDecoderByType(mime)
            codec = mc
            val done = CountDownLatch(1)
            val errRef = AtomicReference<Throwable?>(null)
            var inputDone = false
            var outputDone = false
            var batch = ShortArray(CHUNK_FRAMES * 2)
            var batchFrames = 0

            fun flushBatch() {
                if (batchFrames > 0) {
                    val out = batch
                    val n = batchFrames
                    batch = ShortArray(CHUNK_FRAMES * 2)
                    batchFrames = 0
                    onChunk(out, n)
                }
            }

            mc.setCallback(object : MediaCodec.Callback() {
                override fun onInputBufferAvailable(c: MediaCodec, index: Int) {
                    if (inputDone || outputDone) return
                    try {
                        val pts = extractor.sampleTime
                        val buf = c.getInputBuffer(index) ?: return
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0 || pts < 0L || (endUs != Long.MAX_VALUE && pts >= endUs + 25_000L)) {
                            c.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(index, 0, size, pts, 0)
                            extractor.advance()
                        }
                    } catch (t: Throwable) {
                        errRef.compareAndSet(null, t)
                        outputDone = true
                        done.countDown()
                    }
                }

                override fun onOutputBufferAvailable(c: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
                    if (outputDone) {
                        runCatching { c.releaseOutputBuffer(index, false) }
                        return
                    }
                    try {
                        val isEos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (info.size > 0) {
                            val buf = c.getOutputBuffer(index)!!.order(ByteOrder.nativeOrder())
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            val sampleCount = if (isFloatPcm) info.size / 4 else info.size / 2
                            val frames = sampleCount / channels.coerceAtLeast(1)
                            if (frames > 0) {
                                val bufStartUs = info.presentationTimeUs
                                val bufDurUs = frames * 1_000_000L / sampleRate.coerceAtLeast(1)
                                val bufEndUs = bufStartUs + bufDurUs
                                if (bufEndUs > startUs) {
                                    if (endUs != Long.MAX_VALUE && bufStartUs >= endUs) {
                                        outputDone = true
                                        c.releaseOutputBuffer(index, false)
                                        done.countDown()
                                        return
                                    }
                                    val skipHead = if (bufStartUs < startUs) {
                                        (((startUs - bufStartUs) * sampleRate) / 1_000_000L).toInt().coerceIn(0, frames)
                                    } else 0
                                    val keepEnd = if (endUs != Long.MAX_VALUE && bufEndUs > endUs) {
                                        (((endUs - bufStartUs) * sampleRate) / 1_000_000L).toInt().coerceIn(skipHead, frames)
                                    } else frames
                                    val keepCount = keepEnd - skipHead
                                    if (keepCount > 0) {
                                        if ((batchFrames + keepCount) > CHUNK_FRAMES) {
                                            flushBatch()
                                        }
                                        if (keepCount > CHUNK_FRAMES) {
                                            batch = ShortArray(keepCount * 2)
                                        }
                                        var at = batchFrames * 2
                                        if (!isFloatPcm && channels == 2) {
                                            if (skipHead > 0) buf.position(info.offset + skipHead * 4)
                                            buf.asShortBuffer().get(batch, at, keepCount * 2)
                                        } else {
                                            val bytesPerFrame = channels * (if (isFloatPcm) 4 else 2)
                                            if (skipHead > 0) buf.position(info.offset + skipHead * bytesPerFrame)
                                            for (f in 0 until keepCount) {
                                                var l = 0f
                                                var r = 0f
                                                for (ch in 0 until channels) {
                                                    val s = if (isFloatPcm) buf.float else buf.short / 32768f
                                                    if (ch == 0) l = s else if (ch == 1) r = s
                                                }
                                                batch[at] = (l.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                                batch[at + 1] = ((if (channels == 1) l else r).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                                at += 2
                                            }
                                        }
                                        batchFrames += keepCount
                                    }
                                }
                            }
                        }
                        c.releaseOutputBuffer(index, false)
                        if (isEos) {
                            outputDone = true
                            done.countDown()
                        }
                    } catch (t: Throwable) {
                        errRef.compareAndSet(null, t)
                        outputDone = true
                        done.countDown()
                    }
                }

                override fun onError(c: MediaCodec, e: MediaCodec.CodecException) {
                    errRef.compareAndSet(null, e)
                    outputDone = true
                    done.countDown()
                }

                override fun onOutputFormatChanged(c: MediaCodec, outFmt: MediaFormat) {
                    sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    isFloatPcm = outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
            }, Handler(ht.looper))

            mc.configure(format, null, null, 0)
            mc.start()
            if (!done.await(90, TimeUnit.SECONDS)) {
                throw IOException("Audio slice decoder timed out")
            }
            errRef.get()?.let { throw it }
            flushBatch()
            return sampleRate
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { ht.quitSafely() }
        }
    }
}
