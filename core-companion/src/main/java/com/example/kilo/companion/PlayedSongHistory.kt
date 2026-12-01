package com.example.kilo.companion

import android.content.Context

/**
 * Interface for accessing played song history and discovery catalog metadata.
 * Implementations are provided by the app module (e.g., using Room or SQLite).
 */
interface PlayedSongHistory {
    /**
     * Initializes the history store with the given context.
     */
    fun init(context: Context)

    /**
     * Returns all known song IDs from the played history.
     */
    fun ids(): Set<String>

    /**
     * Returns recently played song IDs within the given number of days.
     */
    fun recentIds(days: Int, now: Long): Set<String>

    /**
     * Records a song as played.
     */
    fun record(songId: String)

    /**
     * Records a song as played with full metadata.
     */
    fun record(song: SongItemClean)

    /**
     * Marks songs as shown on a specific surface for exposure tracking.
     */
    fun markShown(songs: List<SongItemClean>, surface: String, nowMs: Long)

    /**
     * Returns the last exposure timestamp for songs on a given surface.
     */
    fun recentExposureIds(surface: String, days: Int): Map<String, Long>

    /**
     * Returns all discovered song IDs.
     */
    fun discoveredIds(): Set<String>

    /**
     * Checks if the home catalog has been fully populated.
     */
    fun isHomeCatalogComplete(): Boolean

    /**
     * Marks the home catalog as complete.
     */
    fun markHomeCatalogComplete()

    /**
     * Returns songs that have been discovered but not yet played.
     */
    fun discoveredButUnplayed(): List<SongItemClean>

    /**
     * Marks songs as discovered in the catalog.
     */
    fun markDiscovered(songs: List<SongItemClean>, source: String)

    /**
     * Returns metadata for the given track IDs from the discovery catalog.
     */
    fun getTrackMetadataMap(trackIds: Set<String>): Map<String, SongItemClean>

    /**
     * Returns recent listening events for personalization.
     */
    fun listeningEvents(limit: Int): List<ListeningEvent>

    /**
     * Gets personalized recommendations based on user history and preferences.
     */
    fun getPersonalizedRecommendations(
        limit: Int,
        excludeIds: Set<String>,
        moodProfile: Map<String, Float>,
        genrePreferences: Set<String>,
        artistPreferences: Set<String>,
        discoveryMode: String
    ): List<SongItemClean>
}

/**
 * Default no-op implementation for testing or when history is not available.
 */
class EmptyPlayedSongHistory : PlayedSongHistory {
    override fun init(context: Context) {}
    override fun ids(): Set<String> = emptySet()
    override fun recentIds(days: Int, now: Long): Set<String> = emptySet()
    override fun record(songId: String) {}
    override fun record(song: SongItemClean) {}
    override fun markShown(songs: List<SongItemClean>, surface: String, nowMs: Long) {}
    override fun recentExposureIds(surface: String, days: Int): Map<String, Long> = emptyMap()
    override fun discoveredIds(): Set<String> = emptySet()
    override fun isHomeCatalogComplete(): Boolean = false
    override fun markHomeCatalogComplete() {}
    override fun discoveredButUnplayed(): List<SongItemClean> = emptyList()
    override fun markDiscovered(songs: List<SongItemClean>, source: String) {}
    override fun getTrackMetadataMap(trackIds: Set<String>): Map<String, SongItemClean> = emptyMap()
    override fun listeningEvents(limit: Int): List<ListeningEvent> = emptyList()
    override fun getPersonalizedRecommendations(
        limit: Int,
        excludeIds: Set<String>,
        moodProfile: Map<String, Float>,
        genrePreferences: Set<String>,
        artistPreferences: Set<String>,
        discoveryMode: String
    ): List<SongItemClean> = emptyList()
}

/**
 * Holder for the current PlayedSongHistory implementation.
 * Set by the app module during initialization.
 */
object PlayedSongHistoryProvider {
    @Volatile
    private var instance: PlayedSongHistory = EmptyPlayedSongHistory()

    fun setInstance(impl: PlayedSongHistory) {
        instance = impl
    }

    fun get(): PlayedSongHistory = instance

    /** Convenience function to call the current instance. */
    inline fun <R> withHistory(block: (PlayedSongHistory) -> R): R = block(get())
}