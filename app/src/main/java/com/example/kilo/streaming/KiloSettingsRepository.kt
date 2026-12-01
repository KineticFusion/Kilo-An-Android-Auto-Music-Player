package com.example.kilo.streaming

import android.content.Context
import android.content.SharedPreferences
import com.example.kilo.YtRepo
import com.example.kilo.streaming.SettingsRepository
import com.example.kilo.streaming.AudioQuality
import com.example.kilo.streaming.AppSettings
import com.example.kilo.streaming.InnerTube

/**
 * SettingsRepository implementation for Kilo.
 * Reads from SharedPreferences to provide settings to StreamResolver.
 */
class KiloSettingsRepository(private val context: Context) : SettingsRepository {
    private val prefs: SharedPreferences = context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)

    override val current: SettingsRepository.Settings
        get() = object : SettingsRepository.Settings {
            override val isLoggedIn: Boolean
                get() = YtRepo.userAuthCookie.contains("SAPISID") || YtRepo.userAuthCookie.contains("__Secure-3PAPISID")

            override val cookie: String
                get() = YtRepo.userAuthCookie

            override val authUser: Int
                get() = 0 // Default to first account

            override val visitorData: String
                get() = prefs.getString("visitor_data", "") ?: ""

            override val dataSyncId: String
                get() = prefs.getString("data_sync_id", "") ?: ""

            override val contentCountry: String
                get() = prefs.getString("content_country", "US")?.ifBlank { "US" } ?: "US"

            override val audioQuality: AudioQuality
                get() = AudioQuality.valueOf(prefs.getString("audio_quality", "HIGH") ?: "HIGH")

            override val cellularQuality: AudioQuality
                get() = AudioQuality.valueOf(prefs.getString("cellular_quality", "NORMAL") ?: "NORMAL")

            override val lossless: Boolean
                get() = prefs.getBoolean("lossless_enabled", false)

            override val dataSaver: Boolean
                get() = prefs.getBoolean("data_saver", false)

            override val premiumStream: Boolean
                get() = prefs.getBoolean("premium_stream", false)

            override val videoMaxHeight: Int
                get() = prefs.getInt("video_max_height", 1080)
        }

    /** Convert SettingsRepository.Settings to InnerTube.AppSettings */
    fun toAppSettings(): AppSettings {
        val s = current
        return AppSettings(
            isLoggedIn = s.isLoggedIn,
            cookie = s.cookie,
            authUser = s.authUser,
            visitorData = s.visitorData,
            dataSyncId = s.dataSyncId,
            contentCountry = s.contentCountry
        )
    }

    /** Save visitor data from InnerTube. */
    fun saveVisitorData(visitorData: String) {
        prefs.edit().putString("visitor_data", visitorData).apply()
    }

    /** Save data sync id from InnerTube. */
    fun saveDataSyncId(dataSyncId: String) {
        prefs.edit().putString("data_sync_id", dataSyncId).apply()
    }
}

/** Extension to access StreamResolver from anywhere in the app. */
object StreamResolverProvider {
    @Volatile
    private var INSTANCE: com.example.kilo.streaming.StreamResolver? = null

    fun initialize(context: Context, http: okhttp3.OkHttpClient) {
        if (INSTANCE == null) {
            synchronized(this) {
                if (INSTANCE == null) {
                    val settings = KiloSettingsRepository(context)
                    val innerTube = InnerTube(http, { settings.toAppSettings() }, settings::saveVisitorData)
                    INSTANCE = com.example.kilo.streaming.StreamResolver(context, http, settings, innerTube)
                }
            }
        }
    }

    fun get(): com.example.kilo.streaming.StreamResolver? = INSTANCE

    fun getOrCreate(context: Context): com.example.kilo.streaming.StreamResolver {
        return INSTANCE ?: synchronized(this) {
            val http = okhttp3.OkHttpClient.Builder().build()
            initialize(context, http)
            INSTANCE!!
        }
    }
}