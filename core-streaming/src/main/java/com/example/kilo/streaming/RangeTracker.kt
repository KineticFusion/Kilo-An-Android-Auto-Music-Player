package com.example.kilo.streaming

import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks fetched byte ranges per [videoId] so the continuity warmer never re-fetches
 * identical byte ranges (e.g. repeated `bytes=0-...` churn every 4 seconds).
 *
 * Thread-safe; ranges are stored as inclusive `[start, end]` pairs in absolute byte offsets.
 */
object RangeTracker {

    private data class Span(val start: Long, val endInclusive: Long)

    private val spans = ConcurrentHashMap<String, MutableList<Span>>()

    /** Record that bytes `[start, endInclusive]` for [videoId] are now cached locally. */
    fun markFetched(videoId: String, start: Long, endInclusive: Long) {
        if (videoId.isBlank() || endInclusive < start) return
        val list = spans.getOrPut(videoId) { mutableListOf() }
        synchronized(list) {
            list.add(Span(start, endInclusive))
            // Coalesce overlapping/adjacent spans to keep `isCovered` cheap.
            list.sortBy { it.start }
            val merged = mutableListOf<Span>()
            for (span in list) {
                val last = merged.lastOrNull()
                if (last != null && span.start <= last.endInclusive + 1L) {
                    merged[merged.lastIndex] = last.copy(endInclusive = maxOf(last.endInclusive, span.endInclusive))
                } else {
                    merged.add(span)
                }
            }
            list.clear()
            list.addAll(merged)
        }
    }

    /** True if every byte in `[start, endInclusive]` for [videoId] is already cached. */
    fun isCovered(videoId: String, start: Long, endInclusive: Long): Boolean {
        if (endInclusive < start) return true
        val list = spans[videoId] ?: return false
        synchronized(list) {
            var cursor = start
            // spans are sorted & merged
            for (span in list) {
                if (span.endInclusive < cursor) continue
                if (span.start > cursor) return false
                cursor = span.endInclusive + 1L
                if (cursor > endInclusive) return true
            }
            return cursor > endInclusive
        }
    }

    /** First uncovered sub-range within `[start, endInclusive]`, or null if fully covered. */
    fun missingRange(videoId: String, start: Long, endInclusive: Long): LongRange? {
        if (endInclusive < start) return null
        val list = spans[videoId] ?: return start..endInclusive
        synchronized(list) {
            var cursor = start
            for (span in list) {
                if (span.endInclusive < cursor) continue
                if (span.start > cursor) return cursor..minOf(endInclusive, span.start - 1L)
                cursor = span.endInclusive + 1L
                if (cursor > endInclusive) return null
            }
            return if (cursor > endInclusive) null else cursor..endInclusive
        }
    }

    /** Forget all ranges for [videoId] (e.g. after a stream lease swap changes `clen`). */
    fun clear(videoId: String) { spans.remove(videoId) }

    fun clearAll() { spans.clear() }
}
