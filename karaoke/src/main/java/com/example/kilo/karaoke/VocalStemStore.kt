package com.example.kilo.karaoke

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Persistent 16-bit stereo PCM vocal stem store at the player's sample rate.
 * Supports progressive reading while separation is still writing, plus a fast-pass companion store.
 */
class VocalStemStore(root: File, folderName: String = "kilo_stems") {

    @Serializable
    data class StemMeta(
        val rate: Int,
        val totalFrames: Long,
        val complete: Boolean = false,
        val version: Int = FORMAT_VERSION,
        val quality: String? = null,
        val startFrame: Long = 0L
    )

    val dir = File(root, folderName).apply { mkdirs() }
    val quick: VocalStemStore? = if (folderName == "kilo_stems") VocalStemStore(root, "kilo_stems_quick") else null
    private val json = Json { ignoreUnknownKeys = true }

    private fun safeId(id: String): String = id.replace(Regex("[^A-Za-z0-9_-]"), "_")
    fun pcmFile(id: String): File = File(dir, "${safeId(id)}.pcm")
    fun pcmFromFile(id: String): File = File(dir, "${safeId(id)}$FROM_SUFFIX")
    fun instFile(id: String): File = File(dir, "${safeId(id)}$INST_SUFFIX")
    fun instFromFile(id: String): File = File(dir, "${safeId(id)}$INST_FROM_SUFFIX")
    private fun metaFile(id: String): File = File(dir, "${safeId(id)}.json")

    fun meta(id: String): StemMeta? =
        runCatching { json.decodeFromString<StemMeta>(metaFile(id).readText()) }
            .getOrNull()
            ?.takeIf { it.version == FORMAT_VERSION }

    fun writeMeta(id: String, meta: StemMeta) {
        metaFile(id).writeText(json.encodeToString(meta))
    }

    fun isComplete(id: String): Boolean = meta(id)?.complete == true && pcmFile(id).isFile

    fun hasDualComplete(id: String): Boolean = isComplete(id) && instFile(id).isFile

    fun progress(id: String): Float {
        val m = meta(id) ?: return 0f
        if (m.complete) return 1f
        val writtenBytes = pcmFile(id).length() + pcmFromFile(id).length()
        return (writtenBytes / BYTES_PER_FRAME).toFloat() / m.totalFrames.coerceAtLeast(1L)
    }

    fun delete(id: String) {
        pcmFile(id).delete()
        pcmFromFile(id).delete()
        instFile(id).delete()
        instFromFile(id).delete()
        metaFile(id).delete()
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        quick?.clear()
    }

    fun totalBytes(): Long = (dir.listFiles()?.sumOf { it.length() } ?: 0L) + (quick?.totalBytes() ?: 0L)

    fun trimToLimit(maxBytes: Long, keepIds: Set<String>) {
        fun listPcm(d: File?): List<File> =
            d?.listFiles { f -> f.name.endsWith(".pcm") && !f.name.endsWith(FROM_SUFFIX) }.orEmpty().toList()
        val files = (listPcm(dir) + listPcm(quick?.dir)).sortedBy { it.lastModified() }
        var total = totalBytes()
        for (file in files) {
            if (total <= maxBytes) break
            val stemKey = file.nameWithoutExtension
            if (keepIds.any { safeId(it) == stemKey }) continue
            val part = File(file.parentFile, "$stemKey$FROM_SUFFIX")
            total -= file.length() + part.length()
            file.delete()
            part.delete()
            File(file.parentFile, "$stemKey.json").delete()
        }
    }

    fun openReader(id: String): StemReader? {
        val m = meta(id) ?: return null
        val file = pcmFile(id)
        if (!file.isFile) return null
        file.setLastModified(System.currentTimeMillis())
        val part = pcmFromFile(id).takeIf { m.startFrame > 0 && it.isFile }
        val iFile = instFile(id).takeIf { it.isFile }
        val iPart = instFromFile(id).takeIf { m.startFrame > 0 && it.isFile }
        return runCatching {
            StemReader(
                RandomAccessFile(file, "r").channel,
                part?.let { RandomAccessFile(it, "r").channel },
                iFile?.let { RandomAccessFile(it, "r").channel },
                iPart?.let { RandomAccessFile(it, "r").channel },
                m
            )
        }.getOrNull()
    }

    class StemReader(
        private val headChannel: FileChannel,
        private val tailChannel: FileChannel?,
        private val instHeadChannel: FileChannel? = null,
        private val instTailChannel: FileChannel? = null,
        val meta: StemMeta
    ) : AutoCloseable {
        private var byteBuf = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)

        private fun channelFrames(channel: FileChannel): Long =
            runCatching { channel.size() / BYTES_PER_FRAME }.getOrDefault(0L)

        fun hasDualStems(): Boolean = instHeadChannel != null

        fun read(startFrame: Long, frames: Int, outStereo: FloatArray): Int {
            java.util.Arrays.fill(outStereo, 0, frames * 2, 0f)
            val split = if (tailChannel != null) meta.startFrame else Long.MAX_VALUE
            var readFrames = readSegment(headChannel, 0L, 0L, minOf(channelFrames(headChannel), split), startFrame, frames, outStereo)
            if (tailChannel != null) {
                readFrames += readSegment(tailChannel, split, split, split + channelFrames(tailChannel), startFrame, frames, outStereo)
            }
            return readFrames
        }

        fun readDual(startFrame: Long, frames: Int, outVocals: FloatArray, outInst: FloatArray): Int {
            val iHead = instHeadChannel ?: return 0
            val vocRead = read(startFrame, frames, outVocals)
            if (vocRead < frames) return 0
            java.util.Arrays.fill(outInst, 0, frames * 2, 0f)
            val split = if (instTailChannel != null) meta.startFrame else Long.MAX_VALUE
            var instRead = readSegment(iHead, 0L, 0L, minOf(channelFrames(iHead), split), startFrame, frames, outInst)
            if (instTailChannel != null) {
                instRead += readSegment(instTailChannel, split, split, split + channelFrames(instTailChannel), startFrame, frames, outInst)
            }
            return minOf(vocRead, instRead)
        }

        private fun readSegment(
            channel: FileChannel,
            fileOriginFrame: Long,
            segFrom: Long,
            segTo: Long,
            reqStart: Long,
            reqFrames: Int,
            outStereo: FloatArray
        ): Int {
            val a = maxOf(reqStart, segFrom, 0L)
            val b = minOf(reqStart + reqFrames, segTo)
            if (b <= a) return 0
            val count = (b - a).toInt()
            val neededBytes = count * BYTES_PER_FRAME.toInt()
            if (byteBuf.capacity() < neededBytes) {
                byteBuf = ByteBuffer.allocate(neededBytes).order(ByteOrder.LITTLE_ENDIAN)
            }
            byteBuf.clear()
            byteBuf.limit(neededBytes)
            var fileOffset = (a - fileOriginFrame) * BYTES_PER_FRAME
            while (byteBuf.hasRemaining()) {
                val r = channel.read(byteBuf, fileOffset)
                if (r <= 0) break
                fileOffset += r
            }
            byteBuf.flip()
            var outIdx = ((a - reqStart) * 2).toInt()
            while (byteBuf.remaining() >= 2) {
                outStereo[outIdx++] = byteBuf.short / 32768f
            }
            return count
        }

        override fun close() {
            runCatching { headChannel.close() }
            runCatching { tailChannel?.close() }
            runCatching { instHeadChannel?.close() }
            runCatching { instTailChannel?.close() }
        }
    }

    companion object {
        const val FORMAT_VERSION = 1
        const val BYTES_PER_FRAME = 4L
        private const val FROM_SUFFIX = ".from.pcm"
        private const val INST_SUFFIX = ".inst.pcm"
        private const val INST_FROM_SUFFIX = ".inst.from.pcm"
    }
}
