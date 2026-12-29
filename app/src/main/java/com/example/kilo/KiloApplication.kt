package com.example.kilo

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.size.Precision
import com.example.kilo.karaoke.Sing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class KiloApplication : Application(), ImageLoaderFactory {
    companion object {
        @Volatile
        lateinit var appContext: Context
            private set

        val appContextOrNull: Context?
            get() = if (::appContext.isInitialized) appContext else null
    }

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        runCatching { PlaybackMainThreadMonitor.start() }
        runCatching { PlaybackWarmupManager.initialize(this) }
        runCatching { com.example.kilo.ui.sunpop.SunpopThemeManager.load(this) }
        runCatching { com.example.kilo.ui.sunpop.HomeLayoutManager.load(this) }
        runCatching { com.example.kilo.ui.sunpop.PlayerStyleManager.load(this) }
        runCatching { com.example.kilo.ui.sunpop.PlayerRecipeManager.load(this) }
        runCatching { com.example.kilo.ui.sunpop.InvertedOrbitManager.load(this) }
        runCatching { com.example.kilo.ui.sunpop.SunpopIconManager.load(this) }
        runCatching { com.example.kilo.discovery.spark.SparkDiscoveryEngine.load(this) }

        // Initialize Sing singleton early so it's ready for both UI and playback service
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { Sing.getInstance(this@KiloApplication) }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .allowHardware(true)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("kilo_image_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
