package com.example.kilo.streaming

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.io.IOException
import kotlin.runCatching

/**
 * Audio cache using Media3's SimpleCache for persistent storage.
 */
object AudioCache {
    private var cache: SimpleCache? = null

    @Synchronized
    fun get(ctx: Context): SimpleCache =
        cache ?: SimpleCache(
            File(ctx.applicationContext.cacheDir, "vybe_audio"),
            LeastRecentlyUsedCacheEvictor(268_435_456L),
            StandaloneDatabaseProvider(ctx.applicationContext)
        ).also { cache = it }

    fun keyFor(videoId: String, url: String): String {
        val itag = Regex("[?&]itag=(\\d+)").find(url)?.groupValues?.get(1) ?: "x"
        return "yt:$videoId:$itag"
    }

    fun dataSourceFactory(
        ctx: Context,
        userAgent: String,
        requestHeaders: Map<String, String> = emptyMap()
    ): CacheDataSource.Factory {
        val http = StreamRequestPolicy.httpFactory()
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(requestHeaders)
        return CacheDataSource.Factory()
            .setCache(get(ctx))
            .setUpstreamDataSourceFactory(StreamRecoveryDataSourceFactory.wrap(http, "audio_cache_warmup_or_prefetch"))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun prefetch(ctx: Context, videoId: String, info: StreamInfo, bytes: Long = 1_048_576L): Throwable? =
        runCatching {
            val headers = StreamRequestPolicy.headers(info)
            val spec = DataSpec.Builder()
                .setUri(Uri.parse(info.url))
                .setKey(keyFor(videoId, info.url))
                .setHttpRequestHeaders(headers)
                .setPosition(0)
                .setLength(bytes)
                .build()
            CacheWriter(
                dataSourceFactory(ctx, info.userAgent, headers).createDataSource(),
                spec,
                null,
                null
            ).cache()
        }.exceptionOrNull()
}