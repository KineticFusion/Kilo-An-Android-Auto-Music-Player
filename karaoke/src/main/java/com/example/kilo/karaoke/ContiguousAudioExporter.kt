package com.example.kilo.karaoke

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile

/**
 * Karaoke contiguous audio export (PRD Pillar B / Phase 2.5).
 *
 * Combines a cached initial prefix (e.g. `0..1MB`) with network tail bytes
 * (e.g. `1MB..EOF`) into a single valid local audio file before decoding.
 * Supports both HTTP `200` (full body) and `206 Partial Content` upstreams,
 * preserves container headers, writes atomically (temp + rename), and always
 * cleans up on error.
 */
object ContiguousAudioExporter {

    const val DEFAULT_INITIAL_CACHED_BYTES: Long = 1L * 1024L * 1024L // 1 MB

    /** How an upstream HTTP response delivered bytes (for callers wiring the network tail). */
    enum class UpstreamMode { FULL_200, PARTIAL_206, UNKNOWN }

    /** Result of a successful contiguous export. */
    data class ExportResult(
        val file: File,
        val totalBytes: Long,
        val cachedBytes: Long,
        val networkBytes: Long,
        val upstreamMode: UpstreamMode
    )

    /**
     * Given a raw HTTP status + (optional) `Content-Range` header, decide which bytes
     * of a network fetch are a contiguous continuation of [cachedPrefixLength].
     *
     * - HTTP 200: body is the whole file; caller should skip the first [cachedPrefixLength] bytes.
     * - HTTP 206: `Content-Range: bytes start-end/total`; continuation begins at `start`.
     */
    fun tailOffsetFor(status: Int, contentRange: String?, cachedPrefixLength: Long): Long? = when (status) {
        200 -> cachedPrefixLength.coerceAtLeast(0L)                 // full body: skip prefix
        206 -> parseContentRangeStart(contentRange) ?: cachedPrefixLength.coerceAtLeast(0L)
        else -> null
    }

    fun upstreamModeFor(status: Int): UpstreamMode = when (status) {
        200 -> UpstreamMode.FULL_200
        206 -> UpstreamMode.PARTIAL_206
        else -> UpstreamMode.UNKNOWN
    }

    /** Parse `bytes <start>-<end>/<total|*>` -> start. */
    fun parseContentRangeStart(contentRange: String?): Long? =
        contentRange
            ?.let { Regex("(?i)^bytes\\s+(\\d+)-").find(it.trim())?.groupValues?.getOrNull(1)?.toLongOrNull() }

    /** Parse total length from `Content-Range` `.../<total>` (null if `*` or absent). */
    fun parseContentRangeTotal(contentRange: String?): Long? =
        contentRange
            ?.substringAfterLast('/', "")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "*" }
            ?.toLongOrNull()

    /**
     * Export contiguous audio from two byte sources.
     *
     * @param cachedInitial file or bytes for `0..cachedInitialEnd` (typically `0..1MB`).
     * @param networkTail file providing bytes from [networkTailStart] to EOF.
     * @param output destination file.
     */
    @Throws(IOException::class)
    fun export(
        cachedInitial: ByteArray,
        networkTail: ByteArray,
        networkTailStart: Long = cachedInitial.size.toLong(),
        output: File,
        upstreamMode: UpstreamMode = UpstreamMode.UNKNOWN
    ): ExportResult {
        val cachedLen = cachedInitial.size.toLong()
        val effectiveTailStart = networkTailStart.coerceAtLeast(0L)

        // Build a contiguous buffer: cached prefix + tail (trim overlap if tail repeats prefix).
        val tailOffsetWithinArray = (effectiveTailStart - cachedLen).let { if (it <= 0L) 0 else it }
        val tail = if (tailOffsetWithinArray >= networkTail.size) ByteArray(0)
        else networkTail.copyOfRange(tailOffsetWithinArray.toInt(), networkTail.size)

        val mergedLen = cachedLen + tail.size.toLong()
        // total length = max(cached end, tail end); tail end = effectiveTailStart + networkTail.size - skipped
        val tailEndExclusive = effectiveTailStart + (networkTail.size - tailOffsetWithinArray.toInt()).coerceAtLeast(0)
        val totalLen = maxOf(mergedLen, tailEndExclusive, cachedLen)

        val tmp = File(output.parentFile, output.name + ".part-" + System.nanoTime())
        try {
            tmp.parentFile?.mkdirs()
            FileOutputStream(tmp).use { out ->
                writeContiguous(out, cachedInitial, cachedLen, tail, effectiveTailStart, totalLen)
                out.flush()
            }
            if (!tmp.renameTo(output)) {
                // cross-filesystem fallback: copy + delete
                tmp.copyTo(output, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw IOException("Contiguous audio export failed: ${t.message}", t)
        }
        return ExportResult(output, totalLen, cachedLen, tail.size.toLong(), upstreamMode)
    }

    /**
     * Merge a cached initial file (`0..cachedInitialEnd`) with a network tail file
     * (`networkTailStart..EOF`) into [output], streaming to avoid loading all in memory.
     */
    @Throws(IOException::class)
    fun exportStreaming(
        cachedInitial: File,
        networkTail: File,
        networkTailStart: Long,
        output: File,
        upstreamMode: UpstreamMode = UpstreamMode.UNKNOWN
    ): ExportResult {
        val cachedLen = cachedInitial.length()
        val tailLen = networkTail.length()
        val effectiveTailStart = networkTailStart.coerceAtLeast(0L)
        val skipInTail = (cachedLen - effectiveTailStart).coerceAtLeast(0L) // if tail repeats prefix
        val totalLen = maxOf(cachedLen, effectiveTailStart + (tailLen - skipInTail).coerceAtLeast(0L))

        val tmp = File(output.parentFile, output.name + ".part-" + System.nanoTime())
        try {
            tmp.parentFile?.mkdirs()
            FileOutputStream(tmp).use { out ->
                copyFile(cachedInitial, out, 0L, cachedLen)
                // network tail continuation: write any bytes beyond cachedLen
                RandomAccessFile(networkTail, "r").use { tail ->
                    val tailSize = tail.length()
                    var pos = maxOf(skipInTail, if (effectiveTailStart < cachedLen) cachedLen - effectiveTailStart else 0L)
                    if (pos < tailSize) {
                        tail.seek(pos)
                        val buf = ByteArray(64 * 1024)
                        while (pos < tailSize) {
                            val n = tail.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            pos += n
                        }
                    }
                }
                out.flush()
            }
            if (!tmp.renameTo(output)) { tmp.copyTo(output, overwrite = true); tmp.delete() }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw IOException("Contiguous audio export (streaming) failed: ${t.message}", t)
        }
        return ExportResult(output, totalLen, cachedLen, (tailLen - skipInTail).coerceAtLeast(0L), upstreamMode)
    }

    private fun writeContiguous(
        out: OutputStream,
        cached: ByteArray,
        cachedLen: Long,
        tail: ByteArray,
        networkTailStart: Long,
        totalLen: Long
    ) {
        out.write(cached)
        // If network tail starts before cached prefix ends, trim overlap (already handled); else write tail.
        if (networkTailStart + tail.size > cachedLen) {
            out.write(tail)
        }
    }

    private fun copyFile(src: File, out: OutputStream, offset: Long, length: Long) {
        FileInputStream(src).use { input ->
            var remaining = length
            if (offset > 0) { input.skipFully(offset) }
            val buf = ByteArray(64 * 1024)
            while (remaining > 0) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
            }
        }
    }

    private fun java.io.InputStream.skipFully(bytes: Long) {
        var remaining = bytes
        while (remaining > 0) {
            val skipped = skip(remaining)
            if (skipped <= 0) {
                if (read() == -1) return
                remaining -= 1
            } else remaining -= skipped
        }
    }
}
