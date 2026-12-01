package com.example.kilo.androidauto

import android.net.Uri
import androidx.media3.common.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Provider implementations for AndroidAutoTileBrowseProvider that connect
 * to the app's media service data sources.
 * The app module should implement these interfaces.
 */
class AndroidAutoTileProvider {

    /**
     * Playlist provider - connects to app's playlist data
     * App module must implement this interface
     */
    interface PlaylistProvider : AndroidAutoTileBrowseProvider.PlaylistProvider

    /**
     * Radio provider - connects to app's radio stations
     * App module must implement this interface
     */
    interface RadioProvider : AndroidAutoTileBrowseProvider.RadioProvider

    /**
     * Search provider - connects to app's search
     * App module must implement this interface
     */
    interface SearchProvider : AndroidAutoTileBrowseProvider.SearchProvider

    /**
     * Library provider - connects to app's library data
     * App module must implement this interface
     */
    interface LibraryProvider : AndroidAutoTileBrowseProvider.LibraryProvider

    /**
     * Spotify Mix Provider - connects to Spotify API for mix categories
     * App module must implement this interface
     */
    interface SpotifyMixProvider : AndroidAutoTileBrowseProvider.SpotifyMixProvider

    /**
     * Qobuz Provider - connects to Qobuz API for lossless streaming
     * App module must implement this interface
     */
    interface QobuzProvider : AndroidAutoTileBrowseProvider.QobuzProvider

    /**
     * Creates the tile browse provider with all necessary delegates.
     * The app module must provide implementations for all providers.
     */
    fun createTileBrowseProvider(
        mediaLibrary: androidx.media3.session.MediaLibraryService,
        playlistProvider: PlaylistProvider,
        radioProvider: RadioProvider,
        searchProvider: SearchProvider,
        libraryProvider: LibraryProvider,
        mixProvider: SpotifyMixProvider,
        qobuzProvider: QobuzProvider
    ): AndroidAutoTileBrowseProvider {
        return AndroidAutoTileBrowseProvider(
            mediaLibrary = mediaLibrary,
            playlistProvider = playlistProvider,
            radioProvider = radioProvider,
            searchProvider = searchProvider,
            libraryProvider = libraryProvider,
            mixProvider = mixProvider,
            qobuzProvider = qobuzProvider
        )
    }
}