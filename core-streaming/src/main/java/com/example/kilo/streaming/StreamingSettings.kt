package com.example.kilo.streaming

/** Settings holder - integrate with actual Kilo settings. */
public interface SettingsRepository {
    val current: Settings
    interface Settings {
        val isLoggedIn: Boolean
        val cookie: String
        val authUser: Int
        val visitorData: String
        val dataSyncId: String
        val contentCountry: String
        val audioQuality: AudioQuality
        val cellularQuality: AudioQuality
        val lossless: Boolean
        val dataSaver: Boolean
        val premiumStream: Boolean
        val videoMaxHeight: Int
    }
}

public enum class AudioQuality {
    LOW, NORMAL, HIGH, LOSSLESS
}