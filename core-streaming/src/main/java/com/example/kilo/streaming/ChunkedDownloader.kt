package com.example.kilo.streaming

import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.Callable
import java.util.concurrent.Future

/**
 * Parallel chunked downloader for large audio files.
 */
object ChunkedDownloader {
    fun contentLength(url: String, userAgent: String): Long {
        Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()?.let { return it }
        return runCatching {
            val c = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Referer", "https://www.youtube.com/")
                setRequestProperty("Range", "bytes=0-0")
            }
            val total = c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L
            c.inputStream.close()
            total
        }.getOrDefault(-1L)
    }

    fun download(url: String, userAgent: String, total: Long, onProgress: (Float) -> Unit): ByteArray {
        val parts = if (total < 1_000_000L) 3 else 6
        val chunk = (total + parts - 1) / parts
        val out = ByteArray(total.toInt())
        val received = java.util.concurrent.atomic.AtomicLong(0)
        val lastReport = java.util.concurrent.atomic.AtomicLong(0)
        val pool = Executors.newFixedThreadPool(parts)
        try {
            val futures = (0 until parts).map { i ->
                pool.submit(Callable<Unit> {
                    val start = i * chunk
                    val end = minOf(total - 1, start + chunk - 1)
                    if (start <= end) {
                        val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 6000
                            readTimeout = 12000
                            setRequestProperty("User-Agent", userAgent)
                            setRequestProperty("Accept-Encoding", "identity")
                            setRequestProperty("Referer", "https://www.youtube.com/")
                            setRequestProperty("Range", "bytes=$start-$end")
                        }
                        if (conn.responseCode != 206) throw IOException("Range request HTTP ${conn.responseCode}")
                        var pos = start.toInt()
                        conn.inputStream.use { input ->
                            val buf = ByteArray(65536)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                System.arraycopy(buf, 0, out, pos, n)
                                pos += n
                                val done = received.addAndGet(n.toLong())
                                val now = System.currentTimeMillis()
                                if (now - lastReport.get() >= 120) {
                                    lastReport.set(now)
                                    onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                })
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }
        return out
    }
}