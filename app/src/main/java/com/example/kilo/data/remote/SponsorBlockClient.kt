package com.example.kilo.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SkipSegment(val startMs: Long, val endMs: Long, val category: String)

/**
 * Fetches SponsorBlock non-music segments (intros, outros, spoken skits) for YouTube Music videos.
 */
object SponsorBlockClient {
    private val cache = ConcurrentHashMap<String, List<SkipSegment>>()
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun getSegments(videoId: String): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || videoId.length > 20) return@withContext emptyList()
        cache[videoId]?.let { return@withContext it }

        val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=[%22music_offtopic%22,%22intro%22,%22outro%22]"
        val result = runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                val list = ArrayList<SkipSegment>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val seg = obj.optJSONArray("segment") ?: continue
                    if (seg.length() >= 2) {
                        val sMs = (seg.optDouble(0, 0.0) * 1000.0).toLong()
                        val eMs = (seg.optDouble(1, 0.0) * 1000.0).toLong()
                        if (eMs > sMs) {
                            list.add(SkipSegment(sMs, eMs, obj.optString("category", "music_offtopic")))
                        }
                    }
                }
                list
            }
        }.getOrDefault(emptyList())
        cache[videoId] = result
        result
    }
}
