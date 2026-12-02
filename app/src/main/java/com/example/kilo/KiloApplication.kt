package com.example.kilo

import android.app.Application
import android.content.Context
import com.example.kilo.karaoke.Sing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class KiloApplication : Application() {
    companion object {
        @Volatile
        lateinit var appContext: Context
            private set
    }

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        runCatching { PlaybackMainThreadMonitor.start() }
        runCatching { PlaybackWarmupManager.initialize(this) }

        // Initialize Sing singleton early so it's ready for both UI and playback service
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { Sing.getInstance(this@KiloApplication) }
        }
    }
}
