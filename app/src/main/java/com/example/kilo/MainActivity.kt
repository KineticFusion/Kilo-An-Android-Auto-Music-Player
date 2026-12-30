@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.kilo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.ActivityManager
import android.content.ContentValues
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Bundle
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.Settings
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.example.kilo.playback.prepared.ClickToPlayCoordinator
import com.example.kilo.playback.prepared.PreparedPlaybackLayer
import com.example.kilo.playback.stability.MediaSourceAudit
import com.example.kilo.search.preparation.SearchPlaybackCoordinator
import com.example.kilo.search.preparation.SearchWarmupEngine
import com.example.kilo.search.preparation.SearchResultCache
import com.example.kilo.lyrics.LyricsManager
import com.example.kilo.lyrics.LyricsSettings
import com.example.kilo.lyrics.LyricsMetrics
import com.example.kilo.lyrics.LyricsCache
import com.example.kilo.playback.crossfade.CrossfadeSettings
import com.example.kilo.playback.crossfade.TransitionPreloader
import com.example.kilo.playback.crossfade.CrossfadeMetrics
import com.example.kilo.mood.preparation.MoodWarmupEngine
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.compose.rememberImagePainter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import com.example.kilo.models.ScreenNav
import com.example.kilo.streaming.*
import com.example.kilo.streaming.ConfiguredSource
import com.example.kilo.streaming.HybridSourceRegistry
import com.example.kilo.streaming.HybridTrack
import com.example.kilo.streaming.SourceType
import com.example.kilo.spotify.SpotifyAuthManager
import com.example.kilo.spotify.SpotifyLoginDialog
import com.example.kilo.spotify.SpotifyPlaylistSummary
import com.example.kilo.spotify.SpotifyCategorySummary
import com.example.kilo.spotify.SpotifyAlbumSummary
import com.example.kilo.spotify.SpotifySourceProvider
import com.example.kilo.spotify.SpotifyColors
import com.example.kilo.spotify.SpotifyPlaybackController
import com.example.kilo.spotify.SpotifyBridgeController
import com.example.kilo.spotify.SpotifyWebViewBridge
import com.example.kilo.spotify.rememberSpotifyBridgeController
import com.example.kilo.spotify.SyncedPlaybackState
import com.example.kilo.spotify.SpotifyLibrary
import com.example.kilo.spotify.SpotifySavedTrack
import com.example.kilo.spotify.SpotifySavedAlbum
import com.example.kilo.spotify.SpotifySyncProgress
import com.example.kilo.spotify.SpotifyNeedsLookItem
import com.example.kilo.spotify.SpotifyFollowedArtist
import com.example.kilo.spotify.HybridSourceBadge
import com.example.kilo.playbackoptimization.PlaybackCriticalPathAnalyzer
import com.example.kilo.karaoke.KaraokeScreen
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.kilo.karaoke.KaraokeModelCatalog
import com.example.kilo.karaoke.KaraokeEngineState
import com.example.kilo.karaoke.KaraokeModelEngine
import com.example.kilo.karaoke.KaraokeModelState
import com.example.kilo.karaoke.KaraokeSeparationProgress
import com.example.kilo.karaoke.SeparationOverlap
import com.example.kilo.karaoke.SingScreen
import com.example.kilo.ui.karaoke.KiloSingModeScreen
import com.example.kilo.models.MainTab
import com.example.kilo.models.TabNavigation
import com.example.kilo.ui.KiloSpotlightTourOverlay
import com.example.kilo.ui.LocalTourAnchorRegistry
import com.example.kilo.ui.TourAnchorRegistry
import com.example.kilo.ui.TourTargetKey
import com.example.kilo.ui.registerTourTarget
import com.example.kilo.profile.*
import com.example.kilo.companion.CompanionContext
import com.example.kilo.companion.CompanionProfile
import com.example.kilo.companion.CompanionTrack
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.companion.SongItemClean
import com.example.kilo.models.ArtistItem
import com.example.kilo.models.DownloadTaskState
import com.example.kilo.models.HomeShelf
import com.example.kilo.models.HomeShelfOption
import com.example.kilo.models.SavedPlaylist
import com.example.kilo.models.SearchedPlaylistBulkAction
import com.example.kilo.models.SpotifyPlaylistDetail
import com.example.kilo.models.UserProfileAccount
import com.example.kilo.models.VideoStreamInfo
import com.example.kilo.journeys.JourneyEngine
import com.example.kilo.journeys.JourneyPreview
import com.example.kilo.recommendation.GenomeXRecommendationEngine
import com.example.kilo.recommendation.genome.GenomeBuilder
import com.example.kilo.recommendation.intelligence.ContextAnalyzer
import com.example.kilo.recommendation.intelligence.RecommendationContext
import com.example.kilo.mood.MoodCandidateSeed
import com.example.kilo.mood.MoodRecommendationEngine
import com.example.kilo.mood.MoodSessionContext
import com.example.kilo.mood.SongFeatureExtractionPipeline
import com.example.kilo.mood.TrackFeatureDatabase
import com.example.kilo.mood.TrackFeatureInput
import com.example.kilo.mood.PlaylistDNAEngine
import com.example.kilo.mood.isCollectionLikeResult
import com.example.kilo.discoveryradar.DiscoveryRadar
import com.example.kilo.discoveryradar.MoodRecommendationRanker
import com.example.kilo.discoveryradar.RadarSection
import com.example.kilo.sounddna.SoundDNAEngine
import com.example.kilo.sounddna.SoundDNASnapshot
import com.example.kilo.timemachine.TimeCapsule
import com.example.kilo.timemachine.TimeMachine
import com.example.kilo.discovery.DiscoveryMix
import com.example.kilo.discovery.HomeFeedSections
import com.example.kilo.discovery.RediscoverPick
import com.example.kilo.discovery.discoveryKey
import com.example.kilo.discovery.smartshuffle.PlaylistAnalyzer
import com.example.kilo.discovery.smartshuffle.DiscoveryInjectionEngine
import com.example.kilo.discovery.smartshuffle.DiscoveryFeedbackManager
import com.example.kilo.discovery.smartshuffle.SmartShuffleEngine
import com.example.kilo.discovery.smartshuffle.SmartShuffleRepository
import com.example.kilo.discovery.mixes.ContextProfiler
import com.example.kilo.discovery.mixes.DailyMixEngine
import com.example.kilo.discovery.mixes.DynamicMixRepository
import com.example.kilo.discovery.rediscover.RediscoverEngine
import com.example.kilo.discovery.rediscover.RediscoverRepository
import com.example.kilo.discovery.radio.PlaylistRadioEngine
import com.example.kilo.discovery.radio.RadioRepository
import com.example.kilo.discovery.radio.InfiniteRadioManager
import com.example.kilo.discovery.continuation.ContinuationQueueBuilder
import com.example.kilo.discovery.continuation.ContinuationEngine
import com.example.kilo.discovery.continuation.InfiniteSessionManager
import com.example.kilo.discovery.continuation.ContinuationRepository
import com.example.kilo.discovery.social.blend.CompatibilityCalculator
import com.example.kilo.discovery.social.blend.SharedPlaylistBuilder
import com.example.kilo.discovery.social.blend.BlendRepository
import com.example.kilo.discovery.social.circles.CircleDNAEngine
import com.example.kilo.discovery.social.circles.CircleMixGenerator
import com.example.kilo.discovery.social.circles.CircleRepository
import com.example.kilo.discovery.MusicCircleSnapshot
import com.example.kilo.discovery.social.jam.JamManager
import com.example.kilo.discovery.social.jam.SessionExporter
import com.example.kilo.discovery.JamSession
import com.example.kilo.updates.UpdateDownloadPhase
import com.example.kilo.updates.UpdateDownloader
import com.example.kilo.updates.UpdateCenter
import com.example.kilo.updates.UpdateInstaller
import com.example.kilo.search.SearchEnhancer
import com.example.kilo.search.SearchAnalytics
import com.example.kilo.audioanalysis.AudioAnalysisDatabaseProvider
import com.example.kilo.audioanalysis.RecognitionHistoryEntity
import com.example.kilo.audio.engine.AudioEngine
import com.example.kilo.audio.profiles.SoundProfileRepository
import com.example.kilo.djmode.DjModeController
import com.example.kilo.djmode.DjModeSettings
import com.example.kilo.djmode.DjTrack
import com.example.kilo.songrecognition.AuddRecognitionProvider
import com.example.kilo.songrecognition.AuddTokenStore
import com.example.kilo.songrecognition.RecognizedSong
import com.example.kilo.songrecognition.SongRecognitionManager
import com.example.kilo.ui.components.KiloCard
import com.example.kilo.ui.components.KiloAlbumCard
import com.example.kilo.ui.components.KiloButton
import com.example.kilo.ui.components.KiloHeroCard
import com.example.kilo.ui.components.AudioLabBottomSheet
import com.example.kilo.ui.components.TuneVibeBottomSheet
import com.example.kilo.ui.components.KiloHeader
import com.example.kilo.ui.components.KiloListItem
import com.example.kilo.ui.components.KiloMoodCard
import com.example.kilo.ui.components.KiloPlaylistCard
import com.example.kilo.ui.components.KiloSection
import com.example.kilo.ui.design.KiloTheme
import com.example.kilo.ui.design.KiloThemeSpec
import com.example.kilo.ui.sunpop.LocalSunpopPalette
import com.example.kilo.ui.sunpop.sunpopBounceClick
import com.example.kilo.ui.theme.KiloNextGenTheme
import com.example.kilo.ui.theme.kiloPressScale
import com.example.kilo.lyrics.ui.OfflineTranslationSheet
import com.example.kilo.ui.theme.frostedGlass
import androidx.compose.ui.unit.Density
import com.example.kilo.ui.layout.AdaptiveLayoutManager
import com.example.kilo.ui.layout.AdaptiveLayoutEngine
import com.example.kilo.ui.layout.DeviceDisplayAnalyzer
import com.example.kilo.ui.layout.FoldState
import com.example.kilo.ui.layout.LocalAdaptiveLayoutProfile
import com.example.kilo.ui.layout.WindowOrientation
import com.example.kilo.ui.layout.WindowSizeResolver
import com.example.kilo.ui.layout.ResponsiveGridEngine
import com.example.kilo.ui.design.KiloRadius
import com.example.kilo.ui.design.KiloSpacing
import com.example.kilo.ui.mood.KiloMoodUiEngine
import com.example.kilo.playback.v5.MainThreadPlayerGateway
import com.example.kilo.voice.assistant.GoogleAssistantBridge
import com.example.kilo.voice.assistant.AssistantIntentBridge
import com.example.kilo.voice.assistant.AssistantVoiceRouter
import com.example.kilo.androidauto.AndroidAutoHomeLayouts
import com.example.kilo.ui.navigation.KiloNavigationSystem
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NPRequest
import org.schabi.newpipe.extractor.downloader.Response as NPResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo as NPStreamInfo
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executor
import kotlin.system.exitProcess

private class PlayedSongHistoryDb(context: Context) : SQLiteOpenHelper(context, "kilo_played_history.db", null, 6) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE played_songs (song_id TEXT PRIMARY KEY NOT NULL, played_at INTEGER NOT NULL)")
        createInteractionsTable(db)
        createDiscoveryTable(db)
        createCatalogStateTable(db)
        createExposureTable(db)
        createEnhancedTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createInteractionsTable(db)
        if (oldVersion < 3) createDiscoveryTable(db)
        if (oldVersion < 4) createCatalogStateTable(db)
        if (oldVersion < 5) createExposureTable(db)
        if (oldVersion < 6) createEnhancedTables(db)
    }

    private fun createEnhancedTables(db: SQLiteDatabase) {
        // Add genre, mood, and interaction summary columns to discovery_catalog
        try {
            db.execSQL("ALTER TABLE discovery_catalog ADD COLUMN genre_tags TEXT DEFAULT ''")
        } catch (e: Exception) { /* column exists */ }
        try {
            db.execSQL("ALTER TABLE discovery_catalog ADD COLUMN mood_tags TEXT DEFAULT ''")
        } catch (e: Exception) { }
        try {
            db.execSQL("ALTER TABLE discovery_catalog ADD COLUMN popularity_score REAL DEFAULT 0")
        } catch (e: Exception) { }
        try {
            db.execSQL("ALTER TABLE discovery_catalog ADD COLUMN interaction_summary TEXT DEFAULT '{}'")
        } catch (e: Exception) { }
    }

    private fun createInteractionsTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS discovery_interactions (event_id INTEGER PRIMARY KEY AUTOINCREMENT, song_id TEXT NOT NULL, artist TEXT NOT NULL, title TEXT NOT NULL, `action` TEXT NOT NULL, value REAL NOT NULL, event_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS discovery_interactions_artist_idx ON discovery_interactions(artist, `action`)")
    }

    private fun createDiscoveryTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS discovery_catalog (song_id TEXT PRIMARY KEY NOT NULL, video_id TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, cover_url TEXT NOT NULL, duration_ms INTEGER NOT NULL, is_explicit INTEGER NOT NULL, first_seen_at INTEGER NOT NULL, last_seen_at INTEGER NOT NULL, source TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS discovery_catalog_seen_idx ON discovery_catalog(last_seen_at)")
    }

    private fun createCatalogStateTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS catalog_state (state_key TEXT PRIMARY KEY NOT NULL, state_value TEXT NOT NULL)")
    }

    private fun createExposureTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS feed_exposures (song_id TEXT NOT NULL, surface TEXT NOT NULL, shown_at INTEGER NOT NULL, impressions INTEGER NOT NULL DEFAULT 1, PRIMARY KEY(song_id, surface))")
        db.execSQL("CREATE INDEX IF NOT EXISTS feed_exposures_time_idx ON feed_exposures(surface, shown_at)")
    }
}

data class DiscoveryProfile(val artistWeights: Map<String, Float>, val recentSearches: List<String>)

internal object PlayedSongHistory {
    @Volatile private var database: PlayedSongHistoryDb? = null
    @Volatile private var cache: MutableSet<String>? = null

    fun init(context: Context) {
        if (database == null) synchronized(this) {
            if (database == null) database = PlayedSongHistoryDb(context.applicationContext)
        }
    }

    @Synchronized
    fun ids(): Set<String> {
        cache?.let { return it.toSet() }
        val loaded = linkedSetOf<String>()
        database?.readableDatabase?.rawQuery("SELECT song_id FROM played_songs", null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow("song_id")
            while (cursor.moveToNext()) loaded.add(cursor.getString(idColumn))
        }
        cache = loaded
        return loaded.toSet()
    }

    /** Short cooldown for recommendation freshness; full history remains available to profile learning. */
    @Synchronized
    fun recentIds(days:Int=7,now:Long=System.currentTimeMillis()):Set<String>{
        val recent=linkedSetOf<String>()
        val cutoff=now-days.coerceIn(1,90)*86_400_000L
        runCatching {
            database?.readableDatabase?.rawQuery(
                "SELECT song_id FROM played_songs WHERE played_at >= ?", arrayOf(cutoff.toString())
            )?.use{cursor->while(cursor.moveToNext())recent.add(cursor.getString(0))}
        }
        return recent
    }

    @Synchronized
    fun record(songId: String) {
        if (songId.isBlank()) return
        val all = cache ?: ids().toMutableSet()
        all.add(songId)
        val values = ContentValues().apply {
            put("song_id", songId)
            put("played_at", System.currentTimeMillis())
        }
        database?.writableDatabase?.insertWithOnConflict("played_songs", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        cache = all
    }

    fun record(song: SongItemClean) {
        record(song.id)
        song.videoId.takeIf(String::isNotBlank)?.let(::record)
    }

    /** Persists an impression when an item is placed in a rendered recommendation surface. */
    @Synchronized
    fun markShown(songs: List<SongItemClean>, surface: String, nowMs: Long = System.currentTimeMillis()) {
        val db = database?.writableDatabase ?: return
        val cleanSurface = surface.trim().take(48).ifBlank { "home" }
        db.beginTransaction()
        try {
            songs.asSequence()
                .flatMap { sequenceOf(it.id, it.videoId) }
                .filter(String::isNotBlank)
                .distinct()
                .forEach { id ->
                    val existing = db.compileStatement(
                        "SELECT COUNT(*) FROM feed_exposures WHERE song_id = ? AND surface = ?"
                    ).apply { bindString(1, id); bindString(2, cleanSurface) }.simpleQueryForLong() > 0L
                    if (existing) {
                        db.execSQL(
                            "UPDATE feed_exposures SET shown_at = ?, impressions = impressions + 1 WHERE song_id = ? AND surface = ?",
                            arrayOf(nowMs, id, cleanSurface)
                        )
                    } else {
                        val values = ContentValues().apply {
                            put("song_id", id); put("surface", cleanSurface); put("shown_at", nowMs); put("impressions", 1)
                        }
                        db.insert("feed_exposures", null, values)
                    }
                }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun recentExposureIds(surface: String, days: Int = 14, nowMs: Long = System.currentTimeMillis()): Set<String> {
        val ids = linkedSetOf<String>()
        val cutoff = nowMs - days.coerceIn(1, 90) * 86_400_000L
        database?.readableDatabase?.rawQuery(
            "SELECT song_id FROM feed_exposures WHERE surface = ? AND shown_at >= ?",
            arrayOf(surface.trim().take(48), cutoff.toString())
        )?.use { cursor -> while (cursor.moveToNext()) ids.add(cursor.getString(0)) }
        return ids
    }

    @Synchronized
    fun exposureTimes(ids: Collection<String>, surface: String): Map<String, Long> {
        if (ids.isEmpty()) return emptyMap()
        val result = linkedMapOf<String, Long>()
        val chunks = ids.filter(String::isNotBlank).distinct().chunked(300)
        chunks.forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val args = arrayOf(surface.trim().take(48)) + chunk.toTypedArray()
            database?.readableDatabase?.rawQuery(
                "SELECT song_id, shown_at FROM feed_exposures WHERE surface = ? AND song_id IN ($placeholders)",
                args
            )?.use { cursor -> while (cursor.moveToNext()) result[cursor.getString(0)] = cursor.getLong(1) }
        }
        return result
    }

    @Synchronized
    fun discoveredIds(): Set<String> {
        val ids = linkedSetOf<String>()
        database?.readableDatabase?.rawQuery("SELECT song_id FROM discovery_catalog", null)?.use { cursor ->
            while (cursor.moveToNext()) ids.add(cursor.getString(0))
        }
        return ids
    }

    @Synchronized
    fun isHomeCatalogComplete(): Boolean = database?.readableDatabase?.rawQuery(
        "SELECT state_value FROM catalog_state WHERE state_key = 'home_complete'", null
    )?.use { it.moveToFirst() && it.getString(0) == "true" } ?: false

    @Synchronized
    fun markHomeCatalogComplete() {
        database?.writableDatabase?.execSQL(
            "INSERT OR REPLACE INTO catalog_state(state_key, state_value) VALUES('home_complete', 'true')"
        )
    }

    /** Songs already found in the user's catalog and not meaningfully played yet. */
    @Synchronized
    fun discoveredButUnplayed(): List<SongItemClean> {
        val songs = mutableListOf<SongItemClean>()
        database?.readableDatabase?.rawQuery(
            "SELECT d.song_id, d.video_id, d.title, d.artist, d.album, d.cover_url, d.duration_ms, d.is_explicit " +
                "FROM discovery_catalog d LEFT JOIN played_songs p ON p.song_id = d.song_id " +
                "WHERE p.song_id IS NULL ORDER BY d.last_seen_at DESC LIMIT 1000",
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                songs += SongItemClean(
                    id = cursor.getString(0), videoId = cursor.getString(1), title = cursor.getString(2),
                    artist = cursor.getString(3), album = cursor.getString(4), coverUrl = cursor.getString(5),
                    durationMs = cursor.getLong(6), isExplicit = cursor.getInt(7) != 0
                )
            }
        }
        return songs
    }

    @Synchronized
    fun markDiscovered(songs: List<SongItemClean>, source: String) {
        val db = database?.writableDatabase ?: return
        val now = System.currentTimeMillis()
        songs.filter { it.videoId.isNotBlank() }.distinctBy { it.id }.forEach { song ->
            val values = ContentValues().apply {
                put("song_id", song.id)
                put("video_id", song.videoId)
                put("title", song.title)
                put("artist", song.artist)
                put("album", song.album)
                put("cover_url", song.coverUrl)
                put("duration_ms", song.durationMs)
                put("is_explicit", if (song.isExplicit) 1 else 0)
                put("first_seen_at", now)
                put("last_seen_at", now)
                put("source", source)
            }
            db.insertWithOnConflict("discovery_catalog", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            val updated = ContentValues().apply {
                put("video_id", song.videoId)
                put("title", song.title)
                put("artist", song.artist)
                put("album", song.album)
                put("cover_url", song.coverUrl)
                put("duration_ms", song.durationMs)
                put("is_explicit", if (song.isExplicit) 1 else 0)
                put("last_seen_at", now)
                put("source", source)
            }
            db.update("discovery_catalog", updated, "song_id = ?", arrayOf(song.id))
        }
    }

    /** Dynamic recommendation engine - YouTube Shorts style algorithm */
    @Synchronized
    fun getPersonalizedRecommendations(
        limit: Int = 20,
        excludeIds: Set<String> = emptySet(),
        moodProfile: Map<String, Float> = emptyMap(),
        genrePreferences: Set<String> = emptySet(),
        artistPreferences: Set<String> = emptySet(),
        discoveryMode: String = "balanced" // "conservative", "balanced", "explorer"
    ): List<SongItemClean> {
        val db = database?.readableDatabase ?: return emptyList()

        // Build exclusion set - already played + recently exposed + user blocked
        val playedIds = ids()
        val recentExposureIds = recentExposureIds("home", 14)
        val allExclusions = playedIds + recentExposureIds + excludeIds

        // Mood-based query modifiers
        val moodGenres = moodProfile.keys.flatMap { SmartMoodEngine.profile(it)?.genres ?: emptyList() }.toSet()
        val allGenres = (genrePreferences + moodGenres).take(10)

        // Discovery mode weights
        data class DiscoveryWeights(val novelty: Float, val familiarity: Float, val artist: Float, val genre: Float)
        val weights = when (discoveryMode) {
            "conservative" -> DiscoveryWeights(0.2f, 0.6f, 0.15f, 0.05f)
            "explorer" -> DiscoveryWeights(0.6f, 0.1f, 0.15f, 0.15f)
            else -> DiscoveryWeights(0.4f, 0.3f, 0.15f, 0.15f) // balanced
        }
        val noveltyWeight = weights.novelty
        val familiarityWeight = weights.familiarity
        val artistWeight = weights.artist
        val genreWeight = weights.genre

        val candidates = mutableListOf<ScoredCandidate>()
        val now = System.currentTimeMillis()

        // 1. Get undiscovered tracks from catalog (high novelty)
        val undiscoveredTracks = db.rawQuery(
            """SELECT d.song_id, d.video_id, d.title, d.artist, d.album, d.cover_url, d.duration_ms, d.is_explicit,
                   d.first_seen_at, d.last_seen_at, d.source,
                   COALESCE(i.like_count, 0) as likes,
                   COALESCE(i.skip_count, 0) as skips,
                   COALESCE(i.complete_count, 0) as completes
            FROM discovery_catalog d
            LEFT JOIN (
                SELECT song_id,
                    SUM(CASE WHEN action = 'like' THEN 1 ELSE 0 END) as like_count,
                    SUM(CASE WHEN action = 'skip' THEN 1 ELSE 0 END) as skip_count,
                    SUM(CASE WHEN action = 'complete' THEN 1 ELSE 0 END) as complete_count
                FROM discovery_interactions
                GROUP BY song_id
            ) i ON i.song_id = d.song_id
            WHERE d.song_id NOT IN (${allExclusions.map { "'$it'" }.joinToString(",")})
            AND d.video_id IS NOT NULL AND d.video_id != ''
            ORDER BY d.last_seen_at DESC
            LIMIT 500""".trimIndent(),
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("song_id")
            val videoCol = cursor.getColumnIndexOrThrow("video_id")
            val titleCol = cursor.getColumnIndexOrThrow("title")
            val artistCol = cursor.getColumnIndexOrThrow("artist")
            val albumCol = cursor.getColumnIndexOrThrow("album")
            val coverCol = cursor.getColumnIndexOrThrow("cover_url")
            val durCol = cursor.getColumnIndexOrThrow("duration_ms")
            val expCol = cursor.getColumnIndexOrThrow("is_explicit")
            val firstSeenCol = cursor.getColumnIndexOrThrow("first_seen_at")
            val lastSeenCol = cursor.getColumnIndexOrThrow("last_seen_at")
            val sourceCol = cursor.getColumnIndexOrThrow("source")
            val likeCol = cursor.getColumnIndexOrThrow("likes")
            val skipCol = cursor.getColumnIndexOrThrow("skips")
            val completeCol = cursor.getColumnIndexOrThrow("completes")

            while (cursor.moveToNext()) {
                val id = cursor.getString(idCol)
                val artist = cursor.getString(artistCol)
                val genreMatch = allGenres.any { artist.contains(it, true) } // simplified
                val artistMatch = artistPreferences.contains(artist.trim().lowercase())

                // Recency score (newer = higher novelty)
                val daysSinceFirstSeen = (now - cursor.getLong(firstSeenCol)) / 86_400_000L
                val noveltyScore = (1f / (1f + daysSinceFirstSeen)).coerceIn(0.1f, 1f)

                // Engagement score
                val likes = cursor.getInt(likeCol)
                val skips = cursor.getInt(skipCol)
                val completes = cursor.getInt(completeCol)
                val engagementScore = when {
                    (likes + skips + completes) > 0 -> (likes * 2f + completes * 1.5f - skips * 3f) / (likes + skips + completes).toFloat()
                    else -> 0f
                }.coerceIn(-1f, 1f)

                // Familiarity score (inverse of novelty for conservative mode)
                val familiarityScore = 1f - noveltyScore

                // Combined score
                val finalScore = (noveltyWeight * noveltyScore) +
                                 (familiarityWeight * familiarityScore) +
                                 (artistWeight * (if (artistMatch) 1f else 0f)) +
                                 (genreWeight * (if (genreMatch) 1f else 0f)) +
                                 (engagementScore * 0.1f)

                candidates += ScoredCandidate(
                    song = SongItemClean(
                        id = id,
                        videoId = cursor.getString(videoCol),
                        title = cursor.getString(titleCol),
                        artist = artist,
                        album = cursor.getString(albumCol),
                        coverUrl = cursor.getString(coverCol),
                        durationMs = cursor.getLong(durCol),
                        isExplicit = cursor.getInt(expCol) != 0
                    ),
                    score = finalScore,
                    source = cursor.getString(sourceCol),
                    novelty = noveltyScore
                )
            }
        }

        // 2. Add artist-based recommendations (followed artists + top artists)
        val topArtists = artistPreferences.take(20)
        if (topArtists.isNotEmpty()) {
            val placeholders = topArtists.map { "'$it'" }.joinToString(",")
            db.rawQuery(
                """SELECT d.song_id, d.video_id, d.title, d.artist, d.album, d.cover_url, d.duration_ms, d.is_explicit, d.source
                FROM discovery_catalog d
                WHERE d.song_id NOT IN (${allExclusions.map { "'$it'" }.joinToString(",")})
                AND d.video_id IS NOT NULL AND d.video_id != ''
                AND LOWER(d.artist) IN ($placeholders)
                ORDER BY d.last_seen_at DESC
                LIMIT 100""".trimIndent(),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow("song_id")
                val videoCol = cursor.getColumnIndexOrThrow("video_id")
                val titleCol = cursor.getColumnIndexOrThrow("title")
                val artistCol = cursor.getColumnIndexOrThrow("artist")
                val albumCol = cursor.getColumnIndexOrThrow("album")
                val coverCol = cursor.getColumnIndexOrThrow("cover_url")
                val durCol = cursor.getColumnIndexOrThrow("duration_ms")
                val expCol = cursor.getColumnIndexOrThrow("is_explicit")
                val sourceCol = cursor.getColumnIndexOrThrow("source")

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idCol)
                    if (candidates.none { it.song.id == id }) {
                        candidates += ScoredCandidate(
                            song = SongItemClean(
                                id = id,
                                videoId = cursor.getString(videoCol),
                                title = cursor.getString(titleCol),
                                artist = cursor.getString(artistCol),
                                album = cursor.getString(albumCol),
                                coverUrl = cursor.getString(coverCol),
                                durationMs = cursor.getLong(durCol),
                                isExplicit = cursor.getInt(expCol) != 0
                            ),
                            score = 0.8f, // High score for artist matches
                            source = cursor.getString(sourceCol),
                            novelty = 0.5f
                        )
                    }
                }
            }
        }

        // 3. Add genre-based recommendations
        if (allGenres.isNotEmpty()) {
            val placeholders = allGenres.map { "'%$it%'" }.joinToString(",")
            db.rawQuery(
                """SELECT d.song_id, d.video_id, d.title, d.artist, d.album, d.cover_url, d.duration_ms, d.is_explicit, d.source
                FROM discovery_catalog d
                WHERE d.song_id NOT IN (${allExclusions.map { "'$it'" }.joinToString(",")})
                AND d.video_id IS NOT NULL AND d.video_id != ''
                AND (${allGenres.map { "LOWER(d.artist) LIKE '%$it%'" }.joinToString(" OR ")})
                ORDER BY d.last_seen_at DESC
                LIMIT 100""".trimIndent(),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow("song_id")
                val videoCol = cursor.getColumnIndexOrThrow("video_id")
                val titleCol = cursor.getColumnIndexOrThrow("title")
                val artistCol = cursor.getColumnIndexOrThrow("artist")
                val albumCol = cursor.getColumnIndexOrThrow("album")
                val coverCol = cursor.getColumnIndexOrThrow("cover_url")
                val durCol = cursor.getColumnIndexOrThrow("duration_ms")
                val expCol = cursor.getColumnIndexOrThrow("is_explicit")
                val sourceCol = cursor.getColumnIndexOrThrow("source")

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idCol)
                    if (candidates.none { it.song.id == id }) {
                        candidates += ScoredCandidate(
                            song = SongItemClean(
                                id = id,
                                videoId = cursor.getString(videoCol),
                                title = cursor.getString(titleCol),
                                artist = cursor.getString(artistCol),
                                album = cursor.getString(albumCol),
                                coverUrl = cursor.getString(coverCol),
                                durationMs = cursor.getLong(durCol),
                                isExplicit = cursor.getInt(expCol) != 0
                            ),
                            score = 0.6f,
                            source = cursor.getString(sourceCol),
                            novelty = 0.7f
                        )
                    }
                }
            }
        }

        // Sort by score descending, apply diversity (don't cluster same artist)
        val sorted = candidates
            .sortedByDescending { it.score }
            .distinctBy { it.song.id }

        // Diversity filter - max 2 songs per artist in top results
        val finalResults = mutableListOf<SongItemClean>()
        val artistCounts = mutableMapOf<String, Int>()

        for (candidate in sorted) {
            val artistKey = candidate.song.artist.trim().lowercase()
            val count = artistCounts.getOrDefault(artistKey, 0)
            if (count < 2 || finalResults.size >= limit / 2) {
                finalResults.add(candidate.song)
                artistCounts[artistKey] = count + 1
                if (finalResults.size >= limit) break
            }
        }

        // If not enough, fill from remaining without diversity constraint
        if (finalResults.size < limit) {
            for (candidate in sorted) {
                if (candidate.song !in finalResults) {
                    finalResults.add(candidate.song)
                    if (finalResults.size >= limit) break
                }
            }
        }

        return finalResults
    }

    data class ScoredCandidate(
        val song: SongItemClean,
        val score: Float,
        val source: String,
        val novelty: Float
    )

    fun recordSignal(song: SongItemClean, action: String, value: Float = 0f) {
        val values = ContentValues().apply {
            put("song_id", song.id)
            put("artist", song.artist)
            put("title", song.title)
            put("action", action)
            put("value", value)
            put("event_at", System.currentTimeMillis())
        }
        database?.writableDatabase?.insert("discovery_interactions", null, values)
    }

    @Synchronized
    fun listeningEvents(limit: Int = 500): List<ListeningEvent> = runCatching {
        val events = mutableListOf<ListeningEvent>()
        database?.readableDatabase?.rawQuery(
            "SELECT song_id, title, artist, `action`, value, event_at FROM discovery_interactions ORDER BY event_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 1000).toString())
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow("song_id")
            val titleColumn = cursor.getColumnIndexOrThrow("title")
            val artistColumn = cursor.getColumnIndexOrThrow("artist")
            val actionColumn = cursor.getColumnIndexOrThrow("action")
            val valueColumn = cursor.getColumnIndexOrThrow("value")
            val timeColumn = cursor.getColumnIndexOrThrow("event_at")
            while (cursor.moveToNext()) {
                val trackId = cursor.getString(idColumn).orEmpty()
                if (trackId.isBlank() || trackId.startsWith("search:")) continue
                val action = cursor.getString(actionColumn).orEmpty()
                events += ListeningEvent(
                    trackId = trackId,
                    title = cursor.getString(titleColumn).orEmpty(),
                    artist = cursor.getString(artistColumn).orEmpty(),
                    atMs = cursor.getLong(timeColumn),
                    listenedMs = cursor.getFloat(valueColumn).toLong().coerceAtLeast(0L),
                    action = action
                )
            }
        }
        events.asReversed()
    }.getOrDefault(emptyList())

    fun recordSearch(query: String) {
        val clean = query.trim().take(180)
        if (clean.isBlank()) return
        recordSignal(SongItemClean(id = "search:${System.currentTimeMillis()}", title = clean, artist = "", album = "", coverUrl = ""), "search")
    }

    private fun profile(): DiscoveryProfile {
        val weights = linkedMapOf<String, Float>()
        database?.readableDatabase?.rawQuery(
            "SELECT artist, SUM(CASE `action` WHEN 'like' THEN 5.0 WHEN 'unlike' THEN -5.0 WHEN 'complete' THEN 3.0 WHEN 'replay' THEN 2.5 WHEN 'listen' THEN MIN(value / 30000.0, 2.0) WHEN 'skip' THEN -4.0 ELSE 0.0 END) AS score FROM discovery_interactions WHERE artist != '' GROUP BY artist ORDER BY score DESC LIMIT 40",
            null
        )?.use { cursor ->
            val artistCol = cursor.getColumnIndexOrThrow("artist")
            val scoreCol = cursor.getColumnIndexOrThrow("score")
            while (cursor.moveToNext()) weights[cursor.getString(artistCol)] = cursor.getFloat(scoreCol)
        }
        val searches = mutableListOf<String>()
        database?.readableDatabase?.rawQuery(
            "SELECT title FROM discovery_interactions WHERE `action` = 'search' ORDER BY event_id DESC LIMIT 20", null
        )?.use { cursor -> while (cursor.moveToNext()) searches.add(cursor.getString(0)) }
        return DiscoveryProfile(weights, searches.distinct())
    }

    fun recommendationArtists(): List<String> = profile().artistWeights.entries
        .filter { it.value > 0f }.sortedByDescending { it.value }.map { it.key }

    @Synchronized
    fun clear() {
        database?.writableDatabase?.delete("played_songs", null, null)
        database?.writableDatabase?.delete("discovery_interactions", null, null)
        database?.writableDatabase?.delete("discovery_catalog", null, null)
        database?.writableDatabase?.delete("catalog_state", null, null)
        database?.writableDatabase?.delete("feed_exposures", null, null)
        cache = mutableSetOf()
    }

    @Synchronized
    fun resetRecommendationSignals() {
        database?.writableDatabase?.delete("discovery_interactions", null, null)
        database?.writableDatabase?.delete("discovery_catalog", null, null)
        database?.writableDatabase?.delete("catalog_state", null, null)
        database?.writableDatabase?.delete("feed_exposures", null, null)
    }
}

// Local extension function for HybridTrack.toSongItemClean to avoid import issues
fun HybridTrack.toSongItemClean(): SongItemClean {
    return SongItemClean(
        id = canonicalId,
        title = title,
        artist = artist,
        album = album,
        coverUrl = coverUrl,
        durationMs = durationMs,
        videoId = rawId,
        source = sourceId,
        uri = canonicalId,
        isDownloaded = false,
        isExplicit = isExplicit
    )
}

fun SpotifySavedTrack.toSongItemClean(): SongItemClean {
    val t = track
    return SongItemClean(
        id = "spotify_saved_${t.uri}",
        title = t.name,
        artist = t.artists.map { it.name }.joinToString(", "),
        album = t.album?.name ?: "",
        coverUrl = t.image ?: "",
        durationMs = t.durationMs,
        videoId = "",
        source = "spotify",
        uri = t.uri,
        isDownloaded = false,
        isExplicit = t.explicit,
        spotifyUri = t.uri,
        spotifyId = t.uid
    )
}

fun SpotifySavedAlbum.toSongItemClean(): SongItemClean {
    return SongItemClean(
        id = "spotify_album_${album.uri}",
        title = album.name,
        artist = artists.map { it.name }.joinToString(", "),
        album = album.name,
        coverUrl = album.uri.let { "https://i.scdn.co/image/${it.removePrefix("spotify:album:")}" },
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = album.uri,
        isDownloaded = false,
        isAlbum = true
    )
}

fun SpotifyFollowedArtist.toSongItemClean(): SongItemClean {
    return SongItemClean(
        id = "spotify_artist_${artist.uri}",
        title = artist.name,
        artist = "Artist",
        album = "",
        coverUrl = artist.uri.let { "https://i.scdn.co/image/${it.removePrefix("spotify:artist:")}" },
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = artist.uri,
        isDownloaded = false,
        isArtist = true
    )
}

fun SpotifyPlaylistSummary.toSongItemClean(): SongItemClean {
    return SongItemClean(
        id = "spotify_playlist_${id}",
        title = name,
        artist = "${trackCount} songs",
        album = owner,
        coverUrl = coverUrl,
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = id,
        isDownloaded = false,
        isPlaylist = true
    )
}

fun SpotifyAlbumSummary.toSongItemClean(): SongItemClean {
    return SongItemClean(
        id = "spotify_album_${id}",
        title = name,
        artist = artist,
        album = name,
        coverUrl = coverUrl,
        durationMs = 0,
        videoId = "",
        source = "spotify",
        uri = id,
        isDownloaded = false,
        isAlbum = true
    )
}

data class CompanionFeatureSnapshot(
    val songs: List<SongItemClean>,
    val journeys: List<JourneyPreview>,
    val soundDna: SoundDNASnapshot,
    val radar: List<RadarSection>,
    val capsules: List<TimeCapsule>,
    val dailyMixes: List<DiscoveryMix>,
    val rediscoverPicks: List<RediscoverPick>
)

data class SearchWorkResult(
    val songs: List<SongItemClean>,
    val playlists: List<SongItemClean>,
    val artists: List<ArtistItem>
)

internal const val PENDING_UPDATE_DOWNLOAD_ID = "pending_update_download_id"
internal const val PENDING_UPDATE_VERSION = "pending_update_version"
internal const val PENDING_UPDATE_SHA256 = "pending_update_sha256"
internal const val PENDING_UPDATE_AWAITING_PERMISSION = "pending_update_awaiting_permission"
internal const val PENDING_UPDATE_INSTALLER_STARTED = "pending_update_installer_started"
internal const val LAST_UPDATE_CHECK_AT = "last_update_check_at"
internal const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

private data class RegionalArtistPicks(val label: String, val artists: List<String>)

private val GLOBAL_ARTIST_PICKS = listOf(
    "Taylor Swift", "The Weeknd", "BeyoncÃ©", "Drake", "Ed Sheeran", "Billie Eilish",
    "Bad Bunny", "BTS", "Shakira", "Adele", "Bruno Mars", "Coldplay", "Rihanna", "Eminem",
    "Dua Lipa", "Justin Bieber", "The Beatles", "Queen", "Metallica", "Lana Del Rey",
    "Kendrick Lamar", "Sabrina Carpenter", "SZA", "Linkin Park", "Hans Zimmer", "ABBA"
)

private fun regionalArtistPicks(countryCode: String): RegionalArtistPicks = when (countryCode.uppercase(Locale.ROOT)) {
    "IN", "BD", "NP", "LK", "PK" -> RegionalArtistPicks("South Asia", listOf(
        "Arijit Singh", "A. R. Rahman", "Shreya Ghoshal", "Diljit Dosanjh", "Anirudh Ravichander",
        "Sid Sriram", "Atif Aslam", "Ritviz", "Jasleen Royal", "Sanam Puri", "Pritam", "Karan Aujla",
        "Shankar-Ehsaan-Loy", "Sunidhi Chauhan", "Sonu Nigam", "Badshah", "AP Dhillon", "Neha Kakkar",
        "S. P. Balasubrahmanyam", "Ilaiyaraaja", "Sukhwinder Singh", "Vishal-Shekhar", "Rashid Khan", "Rahat Fateh Ali Khan"
    ))
    "US", "CA" -> RegionalArtistPicks("North America", listOf(
        "SZA", "Kendrick Lamar", "Post Malone", "Ariana Grande", "Justin Bieber", "Tyler, The Creator",
        "Olivia Rodrigo", "Travis Scott", "Morgan Wallen", "The MarÃ­as", "Peso Pluma", "Tate McRae"
    ))
    "GB", "IE" -> RegionalArtistPicks("United Kingdom & Ireland", listOf(
        "Harry Styles", "Dua Lipa", "RAYE", "Sam Fender", "Central Cee", "Little Simz",
        "Lewis Capaldi", "Stormzy", "The 1975", "Fontaines D.C.", "Hozier", "Fred again.."
    ))
    "BR", "PT" -> RegionalArtistPicks("Brazil & Portugal", listOf(
        "Anitta", "Ludmilla", "Jorge & Mateus", "LuÃ­sa Sonza", "MarÃ­lia MendonÃ§a", "IZA",
        "Pedro Sampaio", "Caetano Veloso", "Baco Exu do Blues", "Pabllo Vittar", "Dilsinho", "Veigh"
    ))
    "MX", "AR", "CL", "CO", "PE", "ES" -> RegionalArtistPicks("Latin America & Spain", listOf(
        "Karol G", "Feid", "Rauw Alejandro", "J Balvin", "Peso Pluma", "Natalia Lafourcade",
        "RosalÃ­a", "Bizarrap", "Shakira", "Manuel Turizo", "Morat", "Mon Laferte"
    ))
    "NG", "GH", "ZA", "KE", "TZ", "UG" -> RegionalArtistPicks("Africa", listOf(
        "Burna Boy", "Wizkid", "Tems", "Davido", "Ayra Starr", "Rema",
        "Asake", "Black Coffee", "Tyla", "Sauti Sol", "Diamond Platnumz", "Sarkodie"
    ))
    "KR" -> RegionalArtistPicks("South Korea", listOf(
        "BLACKPINK", "NewJeans", "Stray Kids", "SEVENTEEN", "aespa", "IU",
        "LE SSERAFIM", "TWICE", "BTS", "Jung Kook", "IVE", "ENHYPEN"
    ))
    "JP" -> RegionalArtistPicks("Japan", listOf(
        "YOASOBI", "Ado", "Fujii Kaze", "Kenshi Yonezu", "Official HIGE DANdism", "King Gnu",
        "Mrs. GREEN APPLE", "Hikaru Utada", "Vaundy", "LiSA", "Creepy Nuts", "Aimer"
    ))
    "AU", "NZ" -> RegionalArtistPicks("Australia & New Zealand", listOf(
        "Tame Impala", "Sia", "The Kid LAROI", "Troye Sivan", "Kylie Minogue", "Lorde",
        "Dean Lewis", "Kita Alexander", "G Flip", "Dom Dolla", "RÃœFÃœS DU SOL", "BENEE"
    ))
    else -> RegionalArtistPicks("Popular across Asia", listOf(
        "Arijit Singh", "A. R. Rahman", "BTS", "BLACKPINK", "YOASOBI", "Anirudh Ravichander",
        "Atif Aslam", "Ritviz", "NewJeans", "Jasleen Royal", "Ado", "Diljit Dosanjh"
    ))
}

private fun discoveryLabelKey(value: String): String = value.lowercase(Locale.ROOT)
    .replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\s+"), " ")

fun moodDiscoveryQuery(mood: String, genre: String? = null): String {
    val moodTerms = when (mood.trim().lowercase(Locale.ROOT)) {
        "focus" -> "instrumental focus music background mix"
        "study" -> "study piano instrumental playlist music"
        "coding" -> "coding electronic instrumental music mix"
        "workout" -> "workout high energy music mix"
        "night drive" -> "night driving synthwave electronic soundtrack mix"
        "road trip" -> "road trip driving pop rock playlist mix"
        "commute" -> "upbeat commute pop music mix"
        "gaming" -> "gaming electronic phonk instrumental mix"
        "relax" -> "relaxing ambient acoustic chill music mix"
        "rain drive" -> "rainy night drive alternative indie ambient electronic mix"
        "coffee vibes" -> "coffee shop lofi jazz acoustic indie mix"
        "sleep" -> "sleep ambient piano calming instrumental mix"
        "party" -> "party dance pop playlist mix"
        "high energy" -> "high energy dance edm workout mix"
        "happy" -> "happy upbeat feel good pop songs mix"
        "sad" -> "melancholic acoustic emotional songs mix"
        "romantic" -> "romantic r&b soul love songs mix"
        "nostalgic" -> "nostalgic classic 80s 90s pop hits mix"
        else -> "${mood.trim()} music playlist mix"
    }
    val cleanGenre = genre?.trim().orEmpty()
    val profileTerms = SmartMoodEngine.queryModifiers(mood).joinToString(" ")
    return listOf(moodTerms, profileTerms, cleanGenre.takeIf(String::isNotBlank))
        .filterNotNull().distinct().joinToString(" ")
}

fun genreDiscoveryQuery(genre: String): String = "${genre.trim()} songs"

fun languageDiscoveryQuery(language: String): String = "${language.trim()} language songs music mix"

/** Builds a small set of distinct mood searches so results come from the mood's sound, not its label alone. */
fun moodDiscoveryQueries(
    mood: String,
    favoriteGenres: Collection<String> = emptyList(),
    preferredArtists: Collection<String> = emptyList()
): List<String> {
    val profile = SmartMoodEngine.profile(mood)
    val profileGenres = profile?.genres.orEmpty()
    val favoriteGenreMatches = profileGenres.filter { profileGenre ->
        favoriteGenres.any { it.equals(profileGenre, ignoreCase = true) }
    }
    val moodGenres = (favoriteGenreMatches + profileGenres + favoriteGenres)
        .map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }.take(3)
    val base = buildList {
        if (moodGenres.isNotEmpty()) add("${moodGenres.joinToString(" ")} songs music mix")
        add("${mood.trim()} ${moodGenres.take(2).joinToString(" ")} songs mix")
        if (profile == null) add(moodDiscoveryQuery(mood))
        preferredArtists.asSequence().map(String::trim).filter(String::isNotBlank)
            .distinctBy { it.lowercase(Locale.ROOT) }.take(2).forEach { artist ->
                val genre = moodGenres.firstOrNull().orEmpty()
                add(listOf(artist, genre, "songs").filter(String::isNotBlank).joinToString(" "))
            }
    }
    return base.map(String::trim).filter(String::isNotBlank).distinct().take(5)
}

fun filterMoodTitleMatches(songs: List<SongItemClean>, mood: String): List<SongItemClean> {
    val moodKey = discoveryLabelKey(mood)
    if (moodKey.isBlank()) return songs
    return songs.filterNot { discoveryLabelKey(it.title) == moodKey }
}

fun filterGenreTitleMatches(songs: List<SongItemClean>, genre: String): List<SongItemClean> {
    val genreKey = discoveryLabelKey(genre)
    if (genreKey.isBlank()) return songs
    return songs.filterNot { discoveryLabelKey(it.title) == genreKey }
}

data class PlayerStylePreset(
    val id: String,
    val name: String,
    val accent: Color,
    val background: Color,
    val cornerRadius: Int,
    val glow: Float,
    val surfaceOpacity: Float,
    val controlShape: Int,
    val backgroundStyle: Int,
    val detailStyle: Int,
    val layoutStyle: Int
)

private val PLAYER_STYLE_FAMILIES = listOf(
    "Sunset" to Color(0xFFFF7A59), "Aurora" to Color(0xFF38EF7D), "Amethyst" to Color(0xFFB46CFF),
    "Ocean" to Color(0xFF40C8FF), "Rose" to Color(0xFFFF5F9E), "Gold" to Color(0xFFFFC857),
    "Indigo" to Color(0xFF7185FF), "Teal" to Color(0xFF40E0D0), "Coral" to Color(0xFFFF6B6B),
    "Cherry" to Color(0xFFFF3D71), "Flame" to Color(0xFFFF4D00), "Tangerine" to Color(0xFFFF9F1C),
    "Lemon" to Color(0xFFFFE66D), "Lime" to Color(0xFFB7F34D), "Mint" to Color(0xFF71E6B3),
    "Jade" to Color(0xFF00B894), "Aqua" to Color(0xFF00E5FF), "Glacier" to Color(0xFFA5F3FC),
    "Sky" to Color(0xFF7CCBFF), "Cobalt" to Color(0xFF2864FF), "Sapphire" to Color(0xFF005BFF),
    "Violet" to Color(0xFF8C52FF), "Orchid" to Color(0xFFDA70D6), "Magenta" to Color(0xFFFF2EA6),
    "Fuchsia" to Color(0xFFE600FF), "Blush" to Color(0xFFF7A8B8), "Sand" to Color(0xFFD8B48A),
    "Copper" to Color(0xFFC87941), "Bronze" to Color(0xFFCD7F32), "Silver" to Color(0xFFC7D0E0),
    "Arctic" to Color(0xFFE3F6FF), "Neon" to Color(0xFFC7FF00), "Midnight" to Color(0xFF6677CC)
)

private data class PlayerStyleMood(val name: String, val background: Color, val cornerRadius: Int, val glow: Float, val surfaceOpacity: Float)

private val PLAYER_STYLE_MOODS = listOf(
    PlayerStyleMood("Velvet", Color(0xFF1B1326), 30, 0.24f, 0.92f),
    PlayerStyleMood("Obsidian", Color(0xFF0A0C12), 24, 0.14f, 0.98f),
    PlayerStyleMood("Prism", Color(0xFF1E1936), 36, 0.30f, 0.86f),
    PlayerStyleMood("Minimal", Color(0xFF14151A), 16, 0.08f, 0.96f)
)

val PLAYER_STYLE_PRESETS = PLAYER_STYLE_FAMILIES.flatMapIndexed { familyIndex, (family, accent) ->
    PLAYER_STYLE_MOODS.mapIndexed { moodIndex, mood ->
        val combination = familyIndex * PLAYER_STYLE_MOODS.size + moodIndex
        PlayerStylePreset(
            "style_${familyIndex}_$moodIndex", "$family ${mood.name}", accent, mood.background,
            mood.cornerRadius, mood.glow, mood.surfaceOpacity,
            controlShape = (combination / 2) % 4,
            backgroundStyle = (combination / 3) % 4,
            detailStyle = (combination / 5) % 6,
            layoutStyle = combination % 6
        )
    }
} + PlayerStylePreset(
    "style_custom", "Custom Studio", Color(0xFFFF795F), Color(0xFF14131D),
    28, 0.22f, 0.9f, controlShape = 2, backgroundStyle = 1, detailStyle = 2, layoutStyle = 0
)

internal fun parsePlayerColor(hex: String): Color? = runCatching {
    val normalized = hex.trim().removePrefix("#")
    require(normalized.matches(Regex("[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")))
    val argb = if (normalized.length == 6) "FF$normalized" else normalized
    Color(android.graphics.Color.parseColor("#$argb"))
}.getOrNull()

internal fun playerColorHex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

internal fun loadCustomPlayerAccent(preferences: android.content.SharedPreferences): Color {
    val savedAccent = preferences.all["custom_player_accent"]
    val fallback = Color(0xFFFF795F)
    val color = when (savedAccent) {
        is String -> parsePlayerColor(savedAccent) ?: fallback
        is Int -> Color(savedAccent)
        is Long -> Color(savedAccent.toInt())
        else -> fallback
    }

    // Older builds stored this preference as an ARGB integer. Normalize it once
    // so future launches can safely read the current string representation.
    if (savedAccent != null && savedAccent !is String) {
        preferences.edit().putString("custom_player_accent", playerColorHex(color)).apply()
    }
    return color
}

private fun playerArtworkShape(style: PlayerStylePreset): androidx.compose.ui.graphics.Shape = RoundedCornerShape(style.cornerRadius.dp)

private fun playerControlShape(style: PlayerStylePreset): androidx.compose.ui.graphics.Shape = when (style.controlShape) {
    1 -> CircleShape
    2 -> RoundedCornerShape(14.dp)
    3 -> RoundedCornerShape(50)
    else -> RoundedCornerShape((style.cornerRadius - 4).coerceAtLeast(10).dp)
}

enum class SkinTheme(
    val title: String,
    val highlight: Color,
    val description: String,
    val layoutFamily: Int,
    val canvasTop: Color,
    val canvasMiddle: Color,
    val canvasBottom: Color,
    val panel: Color,
    val foreground: Color,
    val mutedForeground: Color,
    val isLight: Boolean = false,
    val glassStyle: Boolean = false,
    val glassLocked: Boolean = false,
    val cardRadius: Int = 22
) {
    SUNSET_GLASS("Liquid Glass", Color(0xFFC69AFF), "Translucent layers, refracted highlights and floating controls", 0,
        Color(0xFF261942), Color(0xFF171629), Color(0xFF090A10), Color(0xFF272238), Color(0xFFF8F5FF), Color(0xFFC7C2D1), glassStyle = true, glassLocked = true, cardRadius = 30),
    SPOTIFY("Spotify Flow", Color(0xFF1ED760), "A dark, compact listening feed with quick rotation grids", 1,
        Color(0xFF16231A), Color(0xFF0D1510), Color(0xFF080A09), Color(0xFF202923), Color(0xFFF7F8F7), Color(0xFFAEB8B0), cardRadius = 12),
    YT_MUSIC("YouTube Music", Color(0xFFFF4B58), "Mood chips, quick picks and a smooth, artwork-led feed", 2,
        Color(0xFF29151A), Color(0xFF170D11), Color(0xFF09090D), Color(0xFF23171B), Color(0xFFFFF8F8), Color(0xFFB9AEB0), cardRadius = 24),
    JIOSAAVN("Apple Music", Color(0xFFB51F38), "Editorial album art, generous spacing and layered glass controls", 3,
        Color(0xFFFFFBF8), Color(0xFFF8F2EF), Color(0xFFF2EAE6), Color(0xFFFFFFFF), Color(0xFF211A1A), Color(0xFF746A69), isLight = true, glassStyle = true, glassLocked = true, cardRadius = 24),
    PRISM_GLASS("Prism Glass", Color(0xFF6F5CE8), "Soft cream surfaces with vivid, artwork-colored accents", 3,
        Color(0xFFFFFCF5), Color(0xFFF7F1E8), Color(0xFFF1E9DD), Color(0xFFFFFFFF), Color(0xFF201C20), Color(0xFF777078), isLight = true, glassStyle = true, cardRadius = 28),
    FROSTED_NIGHT("Frosted Night", Color(0xFFFF42D0), "Deep navy panels with cyan and magenta instrument lights", 0,
        Color(0xFF101521), Color(0xFF0B101A), Color(0xFF080B12), Color(0xFF1A2230), Color(0xFFE9F3FF), Color(0xFF9BA8BC), glassStyle = true, cardRadius = 16),
    DEEZER_FLOW("Deezer Flow", Color(0xFFA24BFF), "Discovery stories, colorful charts and flowing mixes", 1,
        Color(0xFF191627), Color(0xFF11111D), Color(0xFF0B0B12), Color(0xFF242235), Color(0xFFF5F2FF), Color(0xFFB5AEC8), cardRadius = 16),
    GAANA_BEATS("Gaana Beats", Color(0xFFFF4D5A), "A playlist-first feed with warm Indian music accents", 1,
        Color(0xFF1C1420), Color(0xFF120F1A), Color(0xFF0B0B12), Color(0xFF251B2C), Color(0xFFFFF7F7), Color(0xFFBDAEB8), cardRadius = 16),
    POCKET_MIX("Pocket Mix", Color(0xFFD6E9A5), "An iPod-inspired music menu and classic click-wheel player", 1,
        Color(0xFF273027), Color(0xFF182019), Color(0xFF0C110D), Color(0xFF303B31), Color(0xFFF3F7E8), Color(0xFFB7C2AF), cardRadius = 8),
    JIOSAAVN_WAVE("JioSaavn", Color(0xFF35C8B0), "Portrait artwork, language shelves and relaxed spacing", 2,
        Color(0xFF252831), Color(0xFF1B1E26), Color(0xFF12141A), Color(0xFF2C303A), Color(0xFFF4F6FA), Color(0xFFAAB0BD), cardRadius = 14),
    YANDEX_WAVE("Yandex Wave", Color(0xFFFF7861), "Vivid gradient mixes with a vertical, personal music stream", 2,
        Color(0xFF281A31), Color(0xFF171627), Color(0xFF0C0D17), Color(0xFF29233A), Color(0xFFFFF8FF), Color(0xFFC5BBD1), cardRadius = 22),
    NIGHT_DRIVE("Night Drive", Color(0xFF50CFFF), "Midnight blue surfaces, neon gradients and a wide player", 2,
        Color(0xFF101B34), Color(0xFF0A1124), Color(0xFF070B18), Color(0xFF1B2940), Color(0xFFF0F6FF), Color(0xFFA4B3CB), cardRadius = 20),
    QOBUZ_EDITORIAL("Qobuz Hi-Fi", Color(0xFF146E7A), "A bright, restrained album journal with clear Hi-Res details", 3,
        Color(0xFFF9F8F5), Color(0xFFF1F0EC), Color(0xFFE7E6E0), Color(0xFFFFFFFF), Color(0xFF181A1B), Color(0xFF696E70), isLight = true, cardRadius = 12),
    AMAZON_EDITORIAL("Amazon Music", Color(0xFF18CBD4), "Personal recaps, profile filters and an organized collection", 3,
        Color(0xFF111314), Color(0xFF0A0C0D), Color(0xFF060708), Color(0xFF1C2021), Color(0xFFF7FAFA), Color(0xFFAFB7B8), cardRadius = 14),
    SOUNDCLOUD_WAVE("SoundCloud", Color(0xFFE85A16), "A creator-style stream with waveforms and a clean light canvas", 4,
        Color(0xFFFFFEFC), Color(0xFFF8F5F1), Color(0xFFF0ECE7), Color(0xFFFFFFFF), Color(0xFF191716), Color(0xFF77716D), isLight = true, cardRadius = 10),
    KILO_ORIGINAL("KILO Original", Color(0xFF55E7FF), "Neon accents, fluid glass and KILO's own quick discovery flow", 0,
        Color(0xFF102A39), Color(0xFF11192B), Color(0xFF070B14), Color(0xFF182B3A), Color(0xFFF0FAFF), Color(0xFF9FB7C7), glassStyle = true, cardRadius = 26),
    TIDAL_MASTER("Tidal Master", Color(0xFF00FFFF), "Pure black studio reference with crisp MQA master badges", 3,
        Color(0xFF0B0D10), Color(0xFF060708), Color(0xFF020203), Color(0xFF15181E), Color(0xFFFFFFFF), Color(0xFF8E97A4), cardRadius = 6),
    BANDCAMP_ZINE("Bandcamp Zine", Color(0xFF1DA0C3), "Indie zine paper canvas with square crate-digging grids", 4,
        Color(0xFFFAF9F6), Color(0xFFF2EFE9), Color(0xFFE8E4DC), Color(0xFFFFFFFF), Color(0xFF1A1918), Color(0xFF6B6862), isLight = true, cardRadius = 4),
    CYBER_SYNTH("Cyberpunk 2099", Color(0xFFFCEE09), "Sharp brutalist HUD blocks with electric yellow and magenta", 5,
        Color(0xFF180A1F), Color(0xFF0E0614), Color(0xFF050208), Color(0xFF23112E), Color(0xFFFDF8E1), Color(0xFFBFA8C9), cardRadius = 4),
    VINYL_LOUNGE("Vinyl Lounge", Color(0xFFE6A15C), "Warm espresso analog deck with circular platter artwork", 6,
        Color(0xFF261810), Color(0xFF19100B), Color(0xFF0E0906), Color(0xFF332117), Color(0xFFFFF5EB), Color(0xFFCBB19D), cardRadius = 24),
    NORDIC_MIST("Nordic Mist", Color(0xFF2B6CB0), "Scandinavian minimal light slate with airy zen spacing", 7,
        Color(0xFFF4F7FA), Color(0xFFEAF0F6), Color(0xFFDFE7F0), Color(0xFFFFFFFF), Color(0xFF17202A), Color(0xFF627284), isLight = true, cardRadius = 16),
    TOKYO_CITYPOP("Tokyo City Pop", Color(0xFFFF6B9D), "80s neon sunset skyline with wide carousel shelves", 2,
        Color(0xFF2D1436), Color(0xFF1B102E), Color(0xFF0B0A1A), Color(0xFF371C42), Color(0xFFFFF4FA), Color(0xFFCBB3C8), cardRadius = 18),
    AURORA_BOREALIS("Aurora Glass", Color(0xFF38F9A5), "Emerald and violet northern lights over frosted glass", 0,
        Color(0xFF0E292B), Color(0xFF101C2C), Color(0xFF070C16), Color(0xFF173338), Color(0xFFF0FFF9), Color(0xFFA0C4BE), glassStyle = true, glassLocked = true, cardRadius = 28),
    MONO_INK("Monochrome Ink", Color(0xFFFFFFFF), "Stark high-contrast black and white editorial typography", 5,
        Color(0xFF121212), Color(0xFF0A0A0A), Color(0xFF000000), Color(0xFF1D1D1D), Color(0xFFFFFFFF), Color(0xFFA0A0A0), cardRadius = 2),
    SOLAR_FLARE("Solar Flare", Color(0xFFFF8C24), "Volcanic amber and crimson compact rotation tiles", 1,
        Color(0xFF2E120C), Color(0xFF1D0B08), Color(0xFF0E0504), Color(0xFF3B1811), Color(0xFFFFF5EE), Color(0xFFCFA89A), cardRadius = 14),
    MINT_BOTANICAL("Mint Botanical", Color(0xFF1B8A5A), "Fresh sage and ivory organic light layout with soft pills", 7,
        Color(0xFFF5FAF6), Color(0xFFECF4EE), Color(0xFFE0ECE3), Color(0xFFFFFFFF), Color(0xFF16241B), Color(0xFF5E7566), isLight = true, cardRadius = 26),
    LOFI_CASSETTE("Lo-Fi Cassette", Color(0xFFD97254), "Retro tape-deck cards with warm cream and terracotta", 6,
        Color(0xFF2B221E), Color(0xFF1F1815), Color(0xFF130E0C), Color(0xFF382C27), Color(0xFFFDF3EA), Color(0xFFC9B4A6), cardRadius = 10),
    SPACE_ODYSSEY("Deep Space", Color(0xFF7B8CFF), "Cosmic indigo starlight with floating glass capsules", 0,
        Color(0xFF0E112B), Color(0xFF080A1C), Color(0xFF04050E), Color(0xFF171C40), Color(0xFFF2F4FF), Color(0xFF9EA6CC), glassStyle = true, cardRadius = 32),
    VELVET_JAZZ("Velvet Jazz", Color(0xFFD4AF37), "Supper-club burgundy and brushed brass editorial layout", 3,
        Color(0xFF2B0F18), Color(0xFF1C0910), Color(0xFF0E0408), Color(0xFF3A1522), Color(0xFFFFF8EC), Color(0xFFC9B1AC), cardRadius = 20),
    ARCADE_8BIT("Retro Arcade", Color(0xFF39FF14), "Pixel-sharp neon lime and cobalt arcade cabinet grid", 5,
        Color(0xFF0D1033), Color(0xFF080A21), Color(0xFF040512), Color(0xFF171C4D), Color(0xFFF4FFF0), Color(0xFF9BB0C9), cardRadius = 2),
    OCEAN_ABYSS("Ocean Abyss", Color(0xFF2CE6D8), "Bioluminescent teal currents with flowing waveform rows", 4,
        Color(0xFF07212B), Color(0xFF05151C), Color(0xFF020A0E), Color(0xFF0D2E3B), Color(0xFFEBFBFF), Color(0xFF8FB8C4), cardRadius = 22),
    ROSE_QUARTZ("Rose Quartz", Color(0xFFE06C9F), "Blush rose-gold translucent glass with soft light surfaces", 0,
        Color(0xFFFFF7FA), Color(0xFFF9ECF2), Color(0xFFF2E0E8), Color(0xFFFFFFFF), Color(0xFF291820), Color(0xFF7D616E), isLight = true, glassStyle = true, glassLocked = true, cardRadius = 28)
}

data class ThemeVisualConfig(
    val glowIntensity: Float = 0.70f,
    val frostMode: Int = 1,
    val oledBlack: Boolean = false,
    val cornerPreset: Int = -1,
    val compactDensity: Boolean = false
)

val LocalThemeVisualConfig = compositionLocalOf { ThemeVisualConfig() }

@Composable
private fun primaryCardShape(skin: SkinTheme): androidx.compose.ui.graphics.Shape {
    val preset = LocalThemeVisualConfig.current.cornerPreset
    val radius = when (preset) {
        0 -> 24
        1 -> 16
        2 -> 8
        else -> skin.cardRadius
    }
    return RoundedCornerShape(radius.dp)
}

@Composable
private fun primaryBackdrop(skin: SkinTheme): Brush {
    // Sunpop v3.9.0 Global Takeover: EVERY tab & screen inherits the active SunpopPalette
    // (directional top-left sunlight gaze on cream, sunset glow on Twilight Sky, dual-core neon, etc.)
    val p = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val cfg = LocalThemeVisualConfig.current
    val bottomTarget = if (cfg.oledBlack && p.isDark) Color.Black else p.canvas
    val baseBottom by animateColorAsState(
        targetValue = bottomTarget,
        animationSpec = tween(320),
        label = "sunpopBackdropBottom"
    )
    val glowAlpha = p.sunlightGlow.alpha * cfg.glowIntensity.coerceIn(0.15f, 1f)
    val glowColor by animateColorAsState(
        targetValue = p.sunlightGlow.copy(alpha = glowAlpha),
        animationSpec = tween(320),
        label = "sunpopBackdropGlow"
    )
    return Brush.radialGradient(
        colors = listOf(glowColor, p.accentTertiary.copy(alpha = if (p.isDark) 0.12f else 0.08f), baseBottom),
        radius = 1600f
    )
}

@Composable
private fun primaryPanelColor(skin: SkinTheme): Color {
    // Sunpop v3.9.0 Global Takeover: EVERY card, panel, header button & chip uses Sunpop elevated surface
    val p = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val animated by animateColorAsState(
        targetValue = p.elevated,
        animationSpec = tween(320),
        label = "sunpopPanelColor"
    )
    return animated
}


enum class BrowseCategoryKind { MOOD, GENRE, LANGUAGE }

enum class OverlayTab {
    NONE, QUEUE, LYRICS, CODEC_INFO
}

enum class ShuffleModeState {
    OFF, SHUFFLE, SMART_SHUFFLE
}

val AUTO_LAYOUT_MODES = AndroidAutoHomeLayouts.presets.map { it.id }
private val LEGACY_AUTO_LAYOUT_MODES = listOf(
    "01 Classic Browse", "02 Album Focus", "03 Minimal Home", "04 Split Sections", "05 Queue First",
    "06 Search Focus", "07 Browse Home", "08 Category Groups", "09 Horizontal Shelves", "10 Artist Focus",
    "11 Playlist Focus", "12 Album List", "13 Discovery Carousel", "14 Recent First", "15 Large Artwork",
    "16 Quick Picks + Library", "17 Compact Browse", "18 Clean List", "19 Trending First", "20 Mood Shelves",
    "21 Quick Actions", "22 Library First", "23 Artwork First", "24 Audio Controls", "25 Recommendations First"
)
internal fun normalizeAutoLayoutMode(value: String?): String {
    if (value?.let { it in AUTO_LAYOUT_MODES } == true) return value
    val oldIndex = LEGACY_AUTO_LAYOUT_MODES.indexOf(value)
    val legacyMatch = when {
        oldIndex in setOf(2, 17) -> "minimal"
        oldIndex in setOf(10, 15) -> "playlist_first"
        oldIndex in setOf(21) -> "library_first"
        oldIndex in setOf(18, 24) -> "discovery"
        oldIndex in setOf(19) -> "mood_first"
        else -> null
    }
    return legacyMatch ?: AUTO_LAYOUT_MODES.first()
}

val AUTO_MENU_TABS = listOf(
    "Quick picks",
    "Curated for you",
    "Something new to listen",
    "Trending community playlists",
    "Offline downloads"
)

data class UiCustomizationOption(
    val key: String,
    val title: String,
    val description: String,
    val group: String,
    val enabledByDefault: Boolean = true
)

val UI_CUSTOMIZATION_OPTIONS = listOf(
    UiCustomizationOption("glassPanels", "Translucent cards", "Soft frosted card surfaces", "LOOK & FEEL"),
    UiCustomizationOption("gradientBackdrop", "Dynamic canvas", "Blend atmospheric gradients in the background", "LOOK & FEEL"),
    UiCustomizationOption("albumColorTint", "Artwork color sync", "Adapt player accents to the active cover art", "LOOK & FEEL", true),
    UiCustomizationOption("compactRows", "Compact track rows", "Fit more music per screen", "LOOK & FEEL", false),
    UiCustomizationOption("largerArtwork", "Large thumbnails", "Boost cover art visibility in lists", "LOOK & FEEL", false),
    UiCustomizationOption("showCoverArt", "Show cover art", "Display album covers in track lists", "LOOK & FEEL"),
    UiCustomizationOption("roundedCards", "Soft corners", "Use smooth rounded corners on covers", "LOOK & FEEL"),
    UiCustomizationOption("showArtistNames", "Show artist names", "Display artist subtitles", "LOOK & FEEL"),
    UiCustomizationOption("showDurations", "Show durations", "Show song length next to artist", "LOOK & FEEL"),
    UiCustomizationOption("showAlbumNames", "Show album names", "Include album metadata in rows", "LOOK & FEEL", false),
    UiCustomizationOption("showExplicitBadge", "Explicit badges", "Show E tag on explicit tracks", "LOOK & FEEL"),
    UiCustomizationOption("showCodecLabels", "Audio stream badge", "Display live bitrate and codec info", "LOOK & FEEL"),
    UiCustomizationOption("ambientArtwork", "Ambient player glow", "Softly illuminate full-screen player", "LOOK & FEEL"),
    UiCustomizationOption("smoothMotion", "Fluid transitions", "Smoothly animate screen changes", "LOOK & FEEL"),
    UiCustomizationOption("reduceMotion", "Reduce motion", "Use instant snaps instead of slides", "LOOK & FEEL", false),
    UiCustomizationOption("showMiniPlayer", "Floating dock player", "Keep quick playback dock above navigation", "PLAYER"),
    UiCustomizationOption("compactPlayer", "Slim dock player", "Reduce mini player height", "PLAYER", false),
    UiCustomizationOption("largeTransportControls", "Oversized controls", "Easy-tap car-friendly play and skip buttons", "PLAYER"),
    UiCustomizationOption("showWaveform", "Tall seek bar", "Easier scrubbing on the timeline", "PLAYER", false),
    UiCustomizationOption("showQueueIndicator", "Queue shortcut", "Quickly open upcoming tracks", "PLAYER"),
    UiCustomizationOption("autoPlayNext", "Continuous playback", "Automatically advance through queue", "PLAYER"),
    UiCustomizationOption("showGreeting", "Personal header", "Show your name and status on Home", "HOME & LIBRARY"),
    UiCustomizationOption("showQuickPicks", "Quick picks carousel", "Show instant-play hero cards", "HOME & LIBRARY"),
    UiCustomizationOption("showCuratedShelves", "Curated shelves", "Show personalized discovery rows", "HOME & LIBRARY"),
    UiCustomizationOption("compactLibrary", "Compact library", "Tighter spacing in saved songs", "HOME & LIBRARY", false),
    UiCustomizationOption("highContrast", "High contrast text", "Boost subtitle legibility", "ACCESSIBILITY", false),
    UiCustomizationOption("largeText", "Larger typography", "Increase title and label sizes", "ACCESSIBILITY", false)
)

data class HomeSectionOption(val id: String, val title: String, val description: String)

val HOME_SECTION_OPTIONS = listOf(
    HomeSectionOption("continue", "Continue Listening", "Resume recent albums, artists, and mixes"),
    HomeSectionOption("spotlight", "New Releases", "Feature new music from artists you follow"),
    HomeSectionOption("quick", "Quick Picks", "Fast, personal song recommendations"),
    HomeSectionOption("categories", "Music Feed", "Show the category shelves from your feed"),
    HomeSectionOption("made", "Made For You", "Personal mixes and recommendation shelves"),
    HomeSectionOption("recent", "Recently Played", "Return to music you heard recently"),
    HomeSectionOption("discover", "Discover For You", "Find artists and songs beyond your rotation"),
    HomeSectionOption("trending", "Trending Around You", "Popular picks for your selected region"),
    HomeSectionOption("library", "Library Shortcuts", "Open playlists, liked songs, and downloads")
)
val DEFAULT_HOME_SECTION_ORDER = HOME_SECTION_OPTIONS.map { it.id }

data class HomeLayoutPreset(
    val id: String,
    val title: String,
    val description: String,
    val sectionOrder: List<String>,
    val compactRows: Boolean = false
)

val HOME_LAYOUT_PRESETS = listOf(
    HomeLayoutPreset("balanced", "Balanced", "A clear mix of familiar music and discovery", DEFAULT_HOME_SECTION_ORDER),
    HomeLayoutPreset("editorial", "Editorial", "Large release feature, then curated shelves", listOf("spotlight", "continue", "categories", "made", "quick", "recent", "discover", "trending", "library")),
    HomeLayoutPreset("quick", "Quick Play", "Put songs you can start right away first", listOf("quick", "continue", "recent", "categories", "made", "discover", "trending", "library", "spotlight")),
    HomeLayoutPreset("discovery", "Discovery", "Lead with fresh finds and regional trends", listOf("discover", "trending", "spotlight", "categories", "quick", "made", "continue", "recent", "library")),
    HomeLayoutPreset("library", "Library First", "Put recent listening and saved music up front", listOf("continue", "recent", "library", "quick", "categories", "made", "discover", "trending", "spotlight")),
    HomeLayoutPreset("compact", "Compact", "A denser feed with more music on screen", listOf("quick", "categories", "continue", "recent", "made", "discover", "trending", "library", "spotlight"), compactRows = true),
    HomeLayoutPreset("custom", "Custom Layout", "Choose which sections appear and arrange their order", DEFAULT_HOME_SECTION_ORDER)
)

internal fun normalizeHomeLayoutId(value: String?): String =
    value?.takeIf { id -> HOME_LAYOUT_PRESETS.any { it.id == id } } ?: "balanced"

val LocalUiCustomizations = compositionLocalOf<Map<String, Boolean>> { emptyMap() }
val LocalPrimarySkin = compositionLocalOf { SkinTheme.SUNSET_GLASS }

val INITIAL_TRACKS = listOf(
    SongItemClean(
        id = "RLzC55ai0eo",
        videoId = "RLzC55ai0eo",
        title = "Heeriye (feat. Arijit Singh)",
        artist = "Jasleen Royal, Arijit Singh",
        album = "Heeriye",
        coverUrl = "https://i.ytimg.com/vi/RLzC55ai0eo/maxresdefault.jpg",
        themeColor = 0xFFE91E63.toLong(),
        durationMs = 199000L
    ),
    SongItemClean(
        id = "W6_Uv49w3w0",
        videoId = "W6_Uv49w3w0",
        title = "Assumptions",
        artist = "Sam Gellaitry",
        album = "Assumptions",
        coverUrl = "https://i.ytimg.com/vi/W6_Uv49w3w0/maxresdefault.jpg",
        themeColor = 0xFFDA70D6.toLong(),
        durationMs = 198000L
    )
)

val EMPTY_SONG = SongItemClean(
    id = "",
    videoId = "",
    title = "",
    artist = "",
    album = "",
    coverUrl = "",
    themeColor = 0xFF1F2937L,
    durationMs = 0L
)

data class AppStateModel(
    val isSetupComplete: Boolean = false,
    val setupStep: Int = 0,
    val displayName: String = "",
    val isLoggedIn: Boolean = false,
    val userAuthCookie: String = "",
    val showWebLoginDialog: Boolean = false,
    val showAccountManagerDialog: Boolean = false,
    val showCreateProfileDialog: Boolean = false,
    val showResetAllDataDialog: Boolean = false,
    val showCustomPlayerColorDialog: Boolean = false,
    val customPlayerAccent: Color = Color(0xFFFF795F),
    val accountsList: List<UserProfileAccount> = listOf(
        UserProfileAccount("1", "Main Profile", "https://picsum.photos/seed/user1/200", "", "Hi-Fi & Pop")
    ),
    val activeAccountId: String = "1",
    val selectedMood: String = "Discover",
    val moodSuggestion: MoodSuggestion? = null,
    val isChoosingMood: Boolean = false,
    val listenerProfile: ListenerProfile = ListenerProfile(),
    val showPersonalizationWizard: Boolean = false,
    val profileArtistSuggestions: List<ArtistItem> = emptyList(),
    val isFullScreenPlayerOpen: Boolean = false,
    val playerOverlayTab: OverlayTab = OverlayTab.NONE,
    val downloadDirectoryUri: String? = null,
    val uiCustomizations: Map<String, Boolean> = UI_CUSTOMIZATION_OPTIONS.associate { it.key to it.enabledByDefault },
    val homeLayoutId: String = "balanced",
    val customHomeSectionOrder: List<String> = DEFAULT_HOME_SECTION_ORDER,
    val hiddenHomeSections: Set<String> = emptySet(),
    val selectedPlayerStyleId: String = PLAYER_STYLE_PRESETS.first().id,
    val savedPlaylists: List<SavedPlaylist> = emptyList(),
    val pendingDriveRecap: DriveRecapPending? = null,
    val youtubeMusicPlaylists: List<SongItemClean> = emptyList(),
    val isLoadingYoutubeMusicPlaylists: Boolean = false,
    val spotifyPlaylists: List<SpotifyPlaylistSummary> = emptyList(),
    val isLoadingSpotifyPlaylists: Boolean = false,
    val expandedSpotifyPlaylist: SpotifyPlaylistDetail? = null,
    val isLoadingSpotifyPlaylistTracks: Boolean = false,
    val spotifyNewReleases: List<SongItemClean> = emptyList(),
    val isLoadingSpotifyNewReleases: Boolean = false,
    val spotifyFeaturedPlaylists: List<SpotifyPlaylistSummary> = emptyList(),
    val isLoadingSpotifyFeaturedPlaylists: Boolean = false,
    val spotifyCategories: List<SpotifyCategorySummary> = emptyList(),
    val isLoadingSpotifyCategories: Boolean = false,
    val selectedSpotifyCategory: SpotifyCategorySummary? = null,
    val spotifyCategoryPlaylists: List<SpotifyPlaylistSummary> = emptyList(),
    val isLoadingSpotifyCategoryPlaylists: Boolean = false,
    val notRecommendedIds: Set<String> = emptySet(),
    val notForCurrentMoodIds: Set<String> = emptySet(),
    val selectedAutoMenus: List<String> = listOf(
        "Quick picks",
        "Curated for you",
        "Something new to listen",
        "Trending community playlists"
    ),
    val activeHomeTab: String = "All",
    val wifiQuality: String = "Lossless",
    val mobileQuality: String = "Lossless",
    val streamingQuality: String = "Auto",
    val downloadQuality: String = "Auto",
    val losslessSourceUrl: String = "",
    val losslessSourceProvider: String = "Custom source",
    val losslessSourceEnabled: Boolean = false,
    val losslessSourceHasToken: Boolean = false,
    val losslessSourceStatus: String = "Optional: connect a compatible FLAC source",
    val spotifyEnabled: Boolean = false,
    val spotifyLoggedIn: Boolean = false,
    val spotifyStatus: String = "Connect Spotify for catalog & hybrid playback",
    val showSpotifyLoginDialog: Boolean = false,
    val spotifyWebViewPlaybackState: SyncedPlaybackState? = null,
    val selectedSpotifyAlbum: SpotifyAlbumSummary? = null,
    val selectedSpotifyPlaylist: SpotifyPlaylistSummary? = null,
    val sourceMode: String = "both", // "both", "spotify_only", "youtube_only"
    // Spotify library URL for link import
    val spotifyUserUri: String? = null,
    // Spotify library (synced from WebView bridge)
    val screenNav: ScreenNav = ScreenNav.HOME,
    val spotifyLibrary: SpotifyLibrary? = null,
    // Spotify library tracks matched to YouTube Music (Spotify track URI -> SongItemClean)
    val spotifyLibraryMatched: Map<String, SongItemClean> = emptyMap(),
    // Spotify search
    val spotifySearchResults: List<SongItemClean> = emptyList(),
    val spotifyArtistSearchResults: List<ArtistItem> = emptyList(),
    val spotifyPlaylistSearchResults: List<SpotifyPlaylistSummary> = emptyList(),
    val spotifyAlbumSearchResults: List<SpotifyAlbumSummary> = emptyList(),
    val isSearchingSpotify: Boolean = false,
    val downloadWifiOnly: Boolean = true,
    val dolbyAtmosEnabled: Boolean = false,
    val activeSkin: SkinTheme = SkinTheme.SUNSET_GLASS,
    val themeGlowIntensity: Float = 0.70f,
    val themeFrostMode: Int = 1,
    val themeOledBlack: Boolean = false,
    val themeCornerPreset: Int = -1,
    val themeCompactDensity: Boolean = false,
    val quickPicks: List<SongItemClean> = emptyList(),
    val curatedForYou: List<SongItemClean> = emptyList(),
    val somethingNew: List<SongItemClean> = emptyList(),
    val trendingPlaylists: List<SongItemClean> = emptyList(),
    val playlist: List<SongItemClean> = emptyList(),
    val downloadedSongs: List<SongItemClean> = emptyList(),
    val offlineFailoverActive: Boolean = false,
    val offlineFailoverPopupMessage: String? = null,
    val downloadsInProgress: Map<String, DownloadTaskState> = emptyMap(),
    val isScanningDownloads: Boolean = false,
    val homeShelves: List<HomeShelf> = emptyList(),
    val ytMixShelves: List<HomeShelf> = emptyList(),
    val homeMixSource: String = "kilo",
    val isSyncingYtMixes: Boolean = false,
    val officialPlaylistShelves: List<HomeShelf> = emptyList(),
    val isLoadingOfficialPlaylists: Boolean = false,
    val browseCategoryTitle: String = "",
    val browseCategoryKind: BrowseCategoryKind = BrowseCategoryKind.MOOD,
    val browseCategorySongs: List<SongItemClean> = emptyList(),
    val isLoadingBrowseCategory: Boolean = false,
    val searchQuery: String = "",
    val searchSuggestions: List<String> = emptyList(),
    val searchResults: List<SongItemClean> = emptyList(),
    val isSearchingYouTubePlaylists: Boolean = false,
    val isSearchingSpotifyPlaylists: Boolean = false,
    val artistSearchResults: List<ArtistItem> = emptyList(),
    val artistBrowseResults: List<ArtistItem> = emptyList(),
    val isLoadingArtistBrowse: Boolean = false,
    val isRecognizingSong: Boolean = false,
    val recognitionResult: RecognizedSong? = null,
    val recognitionMessage: String? = null,
    val recognitionHistory: List<RecognitionHistoryEntity> = emptyList(),
    val activeArtist: ArtistItem? = null,
    val artistAlbums: List<SongItemClean> = emptyList(),
    val artistSongs: List<SongItemClean> = emptyList(),
    val selectedArtistAlbumTitle: String? = null,
    val selectedPlaylistDetail: SavedPlaylist? = null,
    val isLoadingPlaylistDetail: Boolean = false,
    val musicRegionCode: String = "AUTO",
    val communityPlaylistResults: List<SongItemClean> = emptyList(),
    val youtubeSearchPlaylistResults: List<SongItemClean> = emptyList(),
    val libraryTab: Int = 1,
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isLoadingStream: Boolean = false,
    val videoMode: Boolean = false,
    val autoMixEnabled: Boolean = false,
    val crossfadeDurationMs: Long = 5000L,
    val autoHealStreamGuardEnabled: Boolean = true,
    val autoSkipUnplayableEnabled: Boolean = true,
    val androidAutoPreservationEnabled: Boolean = true,
    val autoConnectCar: Boolean = true,
    val autoPlayOnCarConnect: Boolean = false,
    val autoResumeOnCarConnect: Boolean = true,
    val preserveQueueOnCarDisconnect: Boolean = true,
    val pauseForCalls: Boolean = true,
    val autoLayoutMode: String = AUTO_LAYOUT_MODES.first(),
    val filterMatureContent: Boolean = true,
    val progress: Float = 0f,
    val currentPosMs: Long = 0L,
    val currentDurationMs: Long = 215000L,
    val playbackSpeed: Float = 1f,
    val outputVolume: Float = 1f,
    val skipSilenceEnabled: Boolean = false,
    val repeatCurrentTrack: Boolean = false,
    val djModeEnabled: Boolean = false,
    val sleepTimerMinutes: Int? = null,
    val sleepTimerEndsAtMs: Long? = null,
    val sleepTimerTrackId: String? = null,
    val favoriteIds: Set<String> = emptySet(),
    val radioFavorites: List<RadioStation> = emptyList(),
    val radioRecentStations: List<RadioStation> = emptyList(),
    val customRadioStations: List<RadioStation> = emptyList(),
    val lastRadioStation: RadioStation? = null,
    val radioSleepTimerMinutes: Int? = null,
    val isRadioRecording: Boolean = false,
    val isSearching: Boolean = false,
    val equalizerSnapshot: EqualizerSnapshot = EqualizerSnapshot(),
    val isCheckingForUpdates: Boolean = false,
    val updateCheckMessage: String = "Not checked yet",
    val latestReleaseUrl: String = "",
    val latestApkUrl: String = "",
    val latestReleaseTitle: String = "",
    val latestReleaseNotes: String = "",
    val latestApkSha256: String? = null,
    val latestApkSizeBytes: Long = 0L,
    val updateAvailable: Boolean = false,
    val updateVersionName: String = "",
    val updateDownloadId: Long? = null,
    val updateDownloadProgress: Int? = null,
    val isDownloadingUpdate: Boolean = false,
    val downloadedUpdateUri: String? = null,
    val updateInstallerStarted: Boolean = false,
    val companionSongs: List<SongItemClean> = emptyList(),
    val journeyPreviews: List<JourneyPreview> = emptyList(),
    val soundDna: SoundDNASnapshot? = null,
    val discoveryRadarSections: List<RadarSection> = emptyList(),
    val timeCapsules: List<TimeCapsule> = emptyList(),
    val dailyMixes: List<DiscoveryMix> = emptyList(),
    val rediscoverPicks: List<RediscoverPick> = emptyList(),
    val smartShuffleDiscoveries: List<SongItemClean> = emptyList(),
    val socialMixSongs: List<SongItemClean> = emptyList(),
    val activeJamSession: JamSession? = null,
    val infiniteDiscoveryStatus: String = "",
    val tripBuilderBusy: Boolean = false,
    val tripBuilderStatus: String = "",
    val showUpdateTour: Boolean = false,
    val playbackPitchSemitones: Int = 0,
    val shakeToShuffleEnabled: Boolean = false,
    val dataSaverMobileEnabled: Boolean = false,
    val activeCodecBadge: String = "",
    val activeCodecDetail: String = "",
    val weeklyMinutesListened: Int = 0,
    val weeklyTopTrackTitle: String = "",
    val weeklyTopArtist: String = "",
    val weeklyTopMixSongs: List<SongItemClean> = emptyList(),
    val defaultStartupTab: String = "HOME",
    val bottomDockStyle: String = "CAPSULE",
    val showTabLabels: Boolean = true,
    val singLyricSizeSp: Int = 24,
    val singWaveformRingEnabled: Boolean = true,
    val homeFeedSections: HomeFeedSections = HomeFeedSections(),
    val isRefreshingHome: Boolean = false,
    val shuffleMode: ShuffleModeState = ShuffleModeState.OFF,
    val smartShuffleInjectedIds: Set<String> = emptySet(),
    val autoQueueEnabled: Boolean = true,
    val spotifySyncProgress: SpotifySyncProgress = SpotifySyncProgress(),
    val spotifyNeedsLookItems: List<SpotifyNeedsLookItem> = emptyList(),
    val customSpotifyClientId: String = "",
    val customSpotifyOAuthConnected: Boolean = false,
    val currentScreen: ScreenNav = ScreenNav.HOME
) {
    val activeSong: SongItemClean
        get() = playlist.getOrNull(currentIndex)
            ?: playlist.firstOrNull()
            ?: EMPTY_SONG
}

// ───────────────────────── NEWPIPE DOWNLOADER ─────────────────────────

class NewPipeDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: NPRequest): NPResponse {
        val url = request.url()
        val dataToSend = request.dataToSend()
        val body = dataToSend?.toRequestBody(null, 0, dataToSend.size)

        val builder = okhttp3.Request.Builder()
            .method(request.httpMethod(), body)
            .url(url)
            .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0")

        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }

        val response = client.newCall(builder.build()).execute()
        if (response.code == 429) {
            response.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }
        val text = response.body?.string()
        return NPResponse(response.code, response.message, response.headers.toMultimap(), text, response.request.url.toString())
    }
}

// ─────────────────────────SHARED YT REPO (USED BY APP + ANDROID AUTO) ─────────────────────────

object dYtRepo {
    private const val TAG = "YtRepo"
    private const val ORIGIN = "https://music.youtube.com"
    private const val WEB_REMIX_VERSION = "1.20250310.01.00"
    private const val SONGS_FILTER = "EgWKAQIIAWoMEA4QChADEAQQCRAF"
    private const val WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    val paletteColors = listOf(
        Color(0xFFFF7043), Color(0xFFAB47BC), Color(0xFF26A69A), Color(0xFF42A5F5), Color(0xFFFFCA28)
    )

    @Volatile
    var userAuthCookie: String = ""

    fun refreshCookieFromWebView() {
        runCatching {
            val c = CookieManager.getInstance().getCookie(ORIGIN).orEmpty()
            if (c.isNotBlank()) userAuthCookie = c
        }
    }

    private fun buildSapisidAuthorizationHeader(cookies: String): String? {
        val sapisid = Regex("(?:^|;\\s*)SAPISID=([^;]+)").find(cookies)?.groupValues?.get(1)
            ?: Regex("__Secure-3PAPISID=([^;]+)").find(cookies)?.groupValues?.get(1)
            ?: return null
        val ts = System.currentTimeMillis() / 1000
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest("$ts $sapisid $ORIGIN".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$sha1"
    }

    fun ytMusicPost(endpoint: String, body: JSONObject, extraQuery: String = ""): JSONObject? {
        return try {
            val conn = (URL("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false$extraQuery")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Origin", ORIGIN)
                setRequestProperty("Referer", "$ORIGIN/")
                setRequestProperty("X-Origin", ORIGIN)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("User-Agent", WEB_UA)
                val cookie = userAuthCookie
                if (cookie.isNotEmpty()) {
                    setRequestProperty("Cookie", cookie)
                    setRequestProperty("X-Goog-AuthUser", "0")
                    buildSapisidAuthorizationHeader(cookie)?.let { setRequestProperty("Authorization", it) }
                } else {
                    setRequestProperty("Cookie", "SOCS=CAI")
                }
            }
            body.put("context", JSONObject().put("client", JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_VERSION)
                put("hl", "en")
                put("gl", "IN")
            }))
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) null else JSONObject(text)
        } catch (e: Exception) {
            Log.e(TAG, "$endpoint failed", e)
            null
        }
    }

    fun searchSongs(query: String): List<SongItemClean> {
        var json = ytMusicPost("search", JSONObject().put("query", query).put("params", SONGS_FILTER))
        var songs = json?.let { parseSongs(it) }.orEmpty()
        if (songs.isEmpty()) {
            json = ytMusicPost("search", JSONObject().put("query", query))
            songs = json?.let { parseSongs(it) }.orEmpty()
        }
        return songs
    }

    fun fetchHome(): List<HomeShelf> {
        val shelves = mutableListOf<HomeShelf>()
        var json = ytMusicPost("browse", JSONObject().put("browseId", "FEmusic_home"))
        var pages = 0
        while (json != null && pages < 2) {
            shelves += parseShelves(json)
            val tokens = mutableListOf<JSONObject>()
            collect(json, "nextContinuationData", tokens)
            val token = tokens.firstOrNull()?.optString("continuation").orEmpty()
            if (token.isEmpty()) break
            val enc = URLEncoder.encode(token, "UTF-8")
            json = ytMusicPost("browse", JSONObject(), "&ctoken=$enc&continuation=$enc&type=next")
            pages++
        }
        return shelves
    }

    fun fetchPlaylistTracks(playlistId: String): List<SongItemClean> {
        val json = ytMusicPost(
            "next",
            JSONObject().put("playlistId", playlistId)
                .put("enablePersistentPlaylistPanel", true)
                .put("isAudioOnly", true)
        ) ?: return emptyList()
        val nodes = mutableListOf<JSONObject>()
        collect(json, "playlistPanelVideoRenderer", nodes)
        return nodes.mapIndexedNotNull { idx, r ->
            val vid = r.optString("videoId")
            if (vid.isEmpty()) return@mapIndexedNotNull null
            val title = runsText(r.optJSONObject("title")).firstOrNull() ?: return@mapIndexedNotNull null
            val artist = runsText(r.optJSONObject("longBylineText")).firstOrNull() ?: "Unknown"
            val dur = parseDuration(runsText(r.optJSONObject("lengthText")).firstOrNull().orEmpty())
            SongItemClean(
                id = vid, videoId = vid, title = title, artist = artist, album = "YouTube Music",
                coverUrl = bestThumb(r.optJSONObject("thumbnail")),
                themeColor = paletteColors[idx % paletteColors.size].toArgb().toLong(),
                durationMs = dur
            )
        }
    }

    fun fetchStream(videoId: String): StreamInfo? {
        return FastStream.get(videoId, fallback = { id: String -> fetchStreamNewPipe(id) })
    }

    private fun userAgentFor(url: String): String {
        val client = Regex("[?&]c=([A-Z_0-9]+)").find(url)?.groupValues?.get(1).orEmpty()
        return when (client) {
            "IOS" -> "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            "ANDROID" -> "com.google.android.youtube/19.28.35 (Linux; U; Android 14; GB) gzip"
            else -> "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
        }
    }

    fun fetchStreamNewPipe(videoId: String): StreamInfo? {
        return try {
            val info = NPStreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            val compatibleStreams = info.audioStreams.orEmpty()
                .filter { (it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP || it.deliveryMethod == DeliveryMethod.DASH) && it.content.isNotEmpty() }
            val best = compatibleStreams
                .filter { it.format?.name?.contains("m4a", ignoreCase = true) == true || it.format?.name?.contains("opus", ignoreCase = true) == true }
                .maxByOrNull { it.averageBitrate }
                ?: compatibleStreams.maxByOrNull { it.averageBitrate }
                ?: return null
            val kbps = if (best.averageBitrate > 0) best.averageBitrate / 1000 else 128
            val fmt = best.format?.getName().orEmpty().ifEmpty { "AAC" }
            StreamInfo(
                best.content, "$fmt • $kbps kbps • Stereo", userAgentFor(best.content),
                bitrateKbps = kbps
            )
        } catch (e: Exception) {
            Log.e(TAG, "NewPipe extraction failed for $videoId", e)
            null
        }
    }

    private fun collect(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (k == key && v is JSONObject) out.add(v) else collect(v, key, out)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), key, out)
        }
    }

    private fun runsText(obj: JSONObject?): List<String> {
        val runs = obj?.optJSONArray("runs") ?: return emptyList()
        return (0 until runs.length()).map { runs.getJSONObject(it).optString("text") }
    }

    private fun bestThumb(container: JSONObject?): String {
        val arr = container?.optJSONArray("thumbnails") ?: return ""
        if (arr.length() == 0) return ""
        // Android Auto only renders small artwork tiles. Request a thumbnail
        // sized for those tiles instead of downloading the larger phone image.
        return arr.getJSONObject(arr.length() - 1).optString("url")
            .replace(Regex("=w\\d+-h\\d+.*$"), "=w256-h256")
    }

    private fun parseDuration(s: String): Long {
        if (!Regex("\\d+(:\\d+)+").matches(s)) return 210000L
        return s.split(":").fold(0L) { acc, p -> acc * 60 + p.toLong() } * 1000L
    }

    private fun parseResponsiveItem(r: JSONObject, idx: Int): SongItemClean? {
        val flex = r.optJSONArray("flexColumns") ?: return null
        fun col(i: Int) = flex.optJSONObject(i)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")

        val title = runsText(col(0)).firstOrNull() ?: return null
        val videoId = sequenceOf(
            r.optJSONObject("playlistItemData")?.optString("videoId"),
            r.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")
                ?.optString("videoId"),
            r.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")
        ).filterNotNull().firstOrNull { it.isNotBlank() && it != "null" } ?: return null

        val meta = runsText(col(1)).joinToString("").split("•").map { it.trim() }
            .filter { it.isNotEmpty() && it != "Song" && it != "Video" }
        val durStr = meta.lastOrNull { Regex("\\d+(:\\d+)+").matches(it) }.orEmpty()
        val nonDur = meta.filter { it != durStr }
        val artist = nonDur.firstOrNull() ?: "Unknown"
        val album = nonDur.getOrNull(1) ?: "YouTube Music"
        val thumb = bestThumb(
            r.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )

        return SongItemClean(
            id = videoId, videoId = videoId, title = title, artist = artist, album = album,
            coverUrl = thumb.ifEmpty { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            themeColor = paletteColors[idx % paletteColors.size].toArgb().toLong(),
            durationMs = if (durStr.isNotEmpty()) parseDuration(durStr) else 210000L
        )
    }

    private fun parseTwoRowItem(r: JSONObject, idx: Int): SongItemClean? {
        val title = runsText(r.optJSONObject("title")).firstOrNull() ?: return null
        val nav = r.optJSONObject("navigationEndpoint")
        val play = r.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")

        val watch = nav?.optJSONObject("watchEndpoint") ?: play?.optJSONObject("watchEndpoint")
        val videoId = watch?.optString("videoId").orEmpty()
        val playlistId = watch?.optString("playlistId").orEmpty()
            .ifEmpty { play?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId").orEmpty() }
            .ifEmpty { nav?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId").orEmpty() }
        if (videoId.isEmpty() && playlistId.isEmpty()) return null

        val subtitle = runsText(r.optJSONObject("subtitle")).joinToString("").trim()
        val thumb = bestThumb(
            r.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )

        return SongItemClean(
            id = videoId.ifEmpty { "pl_$playlistId" },
            videoId = videoId, playlistId = playlistId,
            title = title, artist = subtitle.ifEmpty { "YouTube Music" }, album = "YouTube Music",
            coverUrl = thumb.ifEmpty { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            themeColor = paletteColors[idx % paletteColors.size].toArgb().toLong()
        )
    }

    private fun parseSongs(json: JSONObject): List<SongItemClean> {
        val nodes = mutableListOf<JSONObject>()
        collect(json, "musicResponsiveListItemRenderer", nodes)
        return nodes.mapIndexedNotNull { i, r -> parseResponsiveItem(r, i) }.distinctBy { it.id }
    }

    private fun parseShelves(json: JSONObject): List<HomeShelf> {
        val nodes = mutableListOf<JSONObject>()
        collect(json, "musicCarouselShelfRenderer", nodes)
        return nodes.mapNotNull { shelf ->
            val title = runsText(
                shelf.optJSONObject("header")?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    ?.optJSONObject("title")
            ).firstOrNull() ?: return@mapNotNull null
            val contents = shelf.optJSONArray("contents") ?: return@mapNotNull null
            val songs = mutableListOf<SongItemClean>()
            var isList = false
            for (i in 0 until contents.length()) {
                val c = contents.optJSONObject(i) ?: continue
                c.optJSONObject("musicResponsiveListItemRenderer")?.let { r ->
                    parseResponsiveItem(r, songs.size)?.let { songs += it; isList = true }
                }
                c.optJSONObject("musicTwoRowItemRenderer")?.let { r ->
                    parseTwoRowItem(r, songs.size)?.let { songs += it }
                }
            }
            if (songs.isEmpty()) null else HomeShelf(title, songs.distinctBy { it.id }, isList)
        }
    }

}

// ───────────────────────── ACTIVITY & DISTINCTIVE "VYBE" UI ─────────────────────────

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val assistantVoiceRouter by lazy { AssistantVoiceRouter(applicationContext, viewModel) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KiloAppTheme(viewModel) {
                VybeRootApp(viewModel)
            }
        }
        handleAssistantVoiceIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { uri ->
            if (uri.scheme == "kilo" && uri.host == "spotify-callback") {
                viewModel.handleSpotifyOAuthCallback(uri)
            }
        }
        handleAssistantVoiceIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun handleAssistantVoiceIntent(intent: Intent?) {
        val request = AssistantIntentBridge.fromIntent(intent) ?: return
        lifecycleScope.launch {
            val result = GoogleAssistantBridge.fulfill(request, assistantVoiceRouter)
            if (result.message.isNotBlank()) {
                Toast.makeText(this@MainActivity, result.message, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun KiloAppTheme(vm: MainViewModel, content: @Composable () -> Unit) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val baseDensity = LocalDensity.current
    val displaySpec = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        configuration.smallestScreenWidthDp,
        configuration.orientation,
        state.themeCompactDensity
    ) {
        DeviceDisplayAnalyzer.analyze(
            displayMetrics = context.resources.displayMetrics,
            configuration = configuration,
            userCompactDensity = state.themeCompactDensity
        )
    }
    val calibratedDensity = remember(baseDensity.density, baseDensity.fontScale, displaySpec.uiScale, displaySpec.fontScaleMultiplier, state.themeCompactDensity) {
        if (state.themeCompactDensity) {
            Density(
                density = (baseDensity.density * displaySpec.uiScale).coerceAtLeast(0.85f),
                fontScale = (baseDensity.fontScale * displaySpec.fontScaleMultiplier).coerceAtLeast(0.85f)
            )
        } else {
            // Do not distort system density/fontScale on portrait bar phones by default.
            baseDensity
        }
    }
    val sunpopConfig by com.example.kilo.ui.sunpop.SunpopThemeManager.config.collectAsState()
    val sunpopIsNight = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val sunpopPalette = remember(sunpopConfig, sunpopIsNight) {
        com.example.kilo.ui.sunpop.buildSunpopPalette(sunpopConfig, isSystemNight = sunpopIsNight)
    }
    // Automatically synchronize the legacy SkinTheme polarity across ALL 32+ screens/tabs
    // so every Search, Explore, Library, Playlist, Artist, Album, Downloads, and Settings
    // screen switches seamlessly between light Sunpop cream ink and dark Twilight ink!
    LaunchedEffect(sunpopPalette.id) {
        val mappedSkin = when (sunpopPalette.id) {
            com.example.kilo.ui.sunpop.SunpopThemeId.TWILIGHT_POP -> SkinTheme.NIGHT_DRIVE
            com.example.kilo.ui.sunpop.SunpopThemeId.HONEY_OAT,
            com.example.kilo.ui.sunpop.SunpopThemeId.MATCHA_BREEZE,
            com.example.kilo.ui.sunpop.SunpopThemeId.BANANA_SPLIT -> SkinTheme.QOBUZ_EDITORIAL
            com.example.kilo.ui.sunpop.SunpopThemeId.MINT_GLACIER,
            com.example.kilo.ui.sunpop.SunpopThemeId.SKY_ARCADE,
            com.example.kilo.ui.sunpop.SunpopThemeId.NEON_CLOUD -> SkinTheme.NORDIC_MIST
            else -> SkinTheme.PRISM_GLASS
        }
        if (state.activeSkin != mappedSkin) {
            vm.setSkin(mappedSkin)
        }
    }
    // Kilo Next-Gen UI + Sunpop v3.9.0 Design System
    CompositionLocalProvider(
        LocalDensity provides calibratedDensity,
        com.example.kilo.ui.sunpop.LocalSunpopPalette provides sunpopPalette
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val rootWindow = WindowSizeResolver.resolve(
                widthDp = maxWidth.value.toInt(),
                heightDp = maxHeight.value.toInt(),
                density = calibratedDensity.density,
                foldState = displaySpec.foldState,
                orientation = if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    WindowOrientation.LANDSCAPE
                } else WindowOrientation.PORTRAIT
            )
            val rootAdaptiveProfile = AdaptiveLayoutEngine.profile(rootWindow)
            CompositionLocalProvider(LocalAdaptiveLayoutProfile provides rootAdaptiveProfile) {
                KiloNextGenTheme(
                    accent = sunpopPalette.ctaFill,
                    background = sunpopPalette.canvas,
                    surface = sunpopPalette.elevated,
                    foreground = sunpopPalette.ink,
                    muted = sunpopPalette.mutedInk,
                    reduceDynamicBlur = sunpopPalette.config.materialFinish == com.example.kilo.ui.sunpop.MaterialFinish.FLAT_ZERO_BLUR,
                    content = content
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VybeRootApp(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val releaseNotesPreferences = remember(context) {
        context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
    }
    val releaseNotesSeenKey = "whats_new_seen_${BuildConfig.VERSION_NAME}"
    var showReleaseNotes by remember(releaseNotesPreferences, releaseNotesSeenKey) {
        mutableStateOf(
            BuildConfig.VERSION_NAME == "2.8.0" &&
                !releaseNotesPreferences.getBoolean(releaseNotesSeenKey, false)
        )
    }

    fun dismissReleaseNotes() {
        releaseNotesPreferences.edit().putBoolean(releaseNotesSeenKey, true).apply()
        showReleaseNotes = false
    }

    
    if (state.showWebLoginDialog) {
        BitChordWebViewLoginDialog(
            onLoginSuccess = { cookies -> vm.onWebLoginSuccess(cookies) },
            onDismiss = { vm.closeWebLogin() }
        )
    }

    if (state.showSpotifyLoginDialog) {
        SpotifyLoginDialog(
            onLoginSuccess = { vm.onSpotifyLoginSuccess() },
            onDismiss = { vm.closeSpotifyLogin() },
            onOpenPublicImport = {
                vm.closeSpotifyLogin()
                vm.setScreen(ScreenNav.LIBRARY)
            }
        )
    }


    if (state.showAccountManagerDialog) {
        AccountManagerDialog(
            accounts = state.accountsList,
            activeId = state.activeAccountId,
            onCreateProfile = vm::openCreateProfileDialog,
            onAddAccount = { vm.openWebLogin() },
            onSelectAccount = { vm.switchAccount(it) },
            onDismiss = { vm.toggleAccountManager(false) }
        )
    }

    if (state.showCreateProfileDialog) {
        CreateListenerProfileDialog(
            onCreate = vm::createListenerProfile,
            onDismiss = vm::closeCreateProfileDialog
        )
    }

    if (state.showResetAllDataDialog) {
        AlertDialog(
            onDismissRequest = vm::cancelResetAllAppData,
            title = { Text("Reset all Kilo data?") },
            text = {
                Text("This permanently deletes all Kilo app data on this device, including profiles, preferences, saved playlists, history, downloads stored in app data and account sign-in. The app will return to the first setup step.")
            },
            confirmButton = {
                TextButton(onClick = vm::resetAllAppData) {
                    Text("Erase everything", color = Color(0xFFFF6B6B))
                }
            },
            dismissButton = {
                TextButton(onClick = vm::cancelResetAllAppData) { Text("Cancel") }
            }
        )
    }

    if (showReleaseNotes && state.isSetupComplete && !state.showPersonalizationWizard) {
        AlertDialog(
            onDismissRequest = { dismissReleaseNotes() },
            title = { Text("What's new in KILO 2.8.0", fontWeight = FontWeight.Bold) },
            text = {
                Text("Browse now has dedicated mood, genre, language, and artist destinations. DJ mode uses cached track analysis with KILO's existing AutoMix transitions. Song recognition is available from Search and asks before using the microphone; it sends a short sample to AudD only when you start recognition.")
            },
            confirmButton = {
                TextButton(onClick = { dismissReleaseNotes() }) {
                    Text("Got it", color = state.activeSkin.highlight, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = LocalSunpopPalette.current.elevated,
            titleContentColor = LocalSunpopPalette.current.ink,
            textContentColor = LocalSunpopPalette.current.mutedInk
        )
    }

    if (state.isSetupComplete && state.showPersonalizationWizard) {
        PersonalizationWizardDialog(vm)
    }

    if (!state.isSetupComplete) {
        BitChordSetupWizard(vm)
    } else {
        BackHandler(
            enabled = state.isFullScreenPlayerOpen ||
                state.playerOverlayTab != OverlayTab.NONE ||
                state.currentScreen != ScreenNav.HOME
        ) {
            vm.handleSystemBack()
        }
        val playerExpansion = remember { Animatable(if (state.isFullScreenPlayerOpen) 1f else 0f) }
        var playerDragOffsetPx by remember { mutableFloatStateOf(0f) }
        val coroutineScope = rememberCoroutineScope()
        val reduceMotion = state.uiCustomizations["reduceMotion"] == true || state.uiCustomizations["smoothMotion"] == false

        LaunchedEffect(state.isFullScreenPlayerOpen) {
            playerDragOffsetPx = 0f
            val target = if (state.isFullScreenPlayerOpen) 1f else 0f
            if (reduceMotion) {
                playerExpansion.snapTo(target)
            } else {
                playerExpansion.animateTo(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 340f)
                )
            }
        }

        BackHandler(enabled = playerExpansion.value > 0.05f) {
            coroutineScope.launch {
                playerDragOffsetPx = 0f
                playerExpansion.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 360f)
                )
                vm.setFullScreenPlayer(false)
            }
        }

        val showFeatureTour by vm.showFeatureTour.collectAsState()
        val tourRegistry = remember { TourAnchorRegistry() }
        val appContext = LocalContext.current
        val motionConfig by com.example.kilo.ui.motion.MotionStore.observe(appContext)
            .collectAsState(initial = com.example.kilo.ui.motion.KiloMotionConfig())
        Box(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalUiCustomizations provides state.uiCustomizations,
                LocalPrimarySkin provides state.activeSkin,
                LocalThemeVisualConfig provides ThemeVisualConfig(
                    glowIntensity = state.themeGlowIntensity,
                    frostMode = state.themeFrostMode,
                    oledBlack = state.themeOledBlack,
                    cornerPreset = state.themeCornerPreset,
                    compactDensity = state.themeCompactDensity
                ),
                com.example.kilo.ui.motion.LocalKiloMotion provides motionConfig,
                LocalTourAnchorRegistry provides tourRegistry
            ) {
                VybeMainScaffold(vm)

                if (playerExpansion.value > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = playerExpansion.value.coerceIn(0f, 1f)
                                val h = size.height.coerceAtLeast(1f)
                                val dragRatio = (playerDragOffsetPx.coerceAtLeast(0f) / h).coerceIn(0f, 1f)
                                val dragScale = 1f - (dragRatio * 0.06f)
                                translationY = ((1f - p) * h) + playerDragOffsetPx.coerceAtLeast(0f)
                                scaleX = dragScale
                                scaleY = dragScale
                                if (dragRatio > 0.005f) {
                                    shape = RoundedCornerShape((dragRatio * 28f).dp)
                                    clip = true
                                }
                            }
                    ) {
                        val playerRecipe by com.example.kilo.ui.sunpop.PlayerStyleManager.recipe.collectAsState()
                        val posSnap by vm.playbackPosition.collectAsState()
                        val playerOverlayCtx = LocalContext.current
                        var showStylePickerOverlay by remember { mutableStateOf(false) }
                        var showSunpopAudioLab by remember { mutableStateOf(false) }
                        var showDeckBuilderOverlay by remember { mutableStateOf(false) }
                        var showSunpopLyricsSheet by remember { mutableStateOf(false) }
                        if (playerRecipe.useSunpopOverlay) {
                            com.example.kilo.ui.sunpop.SunpopStyledFullPlayer(
                                song = state.activeSong,
                                isPlaying = state.isPlaying,
                                progress = posSnap.progress,
                                positionMs = posSnap.positionMs,
                                durationMs = posSnap.durationMs.coerceAtLeast(state.currentDurationMs),
                                playbackSpeed = state.playbackSpeed,
                                onCollapse = {
                                    coroutineScope.launch {
                                        playerExpansion.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 520f))
                                        vm.setFullScreenPlayer(false)
                                    }
                                },
                                onTogglePlay = { vm.togglePlay() },
                                onNext = { vm.nextTrack() },
                                onPrevious = { vm.prevTrack() },
                                onSeek = { frac -> vm.seekTo(frac) },
                                onSpeedChange = { vm.setPlaybackSpeed(it) },
                                onOpenAudioLab = { showSunpopAudioLab = true },
                                onOpenLyrics = { showSunpopLyricsSheet = true },
                                onOpenSing = {
                                    coroutineScope.launch {
                                        playerExpansion.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 520f))
                                        vm.setFullScreenPlayer(false)
                                        vm.setScreen(ScreenNav.SING)
                                    }
                                },
                                onOpenStylePicker = { showStylePickerOverlay = true },
                                onOpenDeckBuilder = { showDeckBuilderOverlay = true },
                                songMenu = {
                                    if (state.activeSong.id.isNotBlank()) {
                                        SongOverflowMenuButton(song = state.activeSong, vm = vm)
                                    }
                                }
                            )
                            if (showSunpopLyricsSheet) {
                                val lp = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
                                ModalBottomSheet(
                                    onDismissRequest = { showSunpopLyricsSheet = false },
                                    containerColor = lp.canvas,
                                    contentColor = lp.ink,
                                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(0.84f)
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    "LYRICS · ${lp.spec.title.uppercase()}",
                                                    color = lp.ctaFill,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    letterSpacing = 0.9.sp
                                                )
                                                Text(
                                                    state.activeSong.title.ifBlank { "Now Playing" },
                                                    color = lp.ink,
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Black,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(lp.sparkLime)
                                                        .clickable {
                                                            showSunpopLyricsSheet = false
                                                            coroutineScope.launch {
                                                                playerExpansion.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 520f))
                                                                vm.setFullScreenPlayer(false)
                                                                vm.setScreen(ScreenNav.SING)
                                                            }
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Mic, contentDescription = "Sing Mode", tint = lp.sparkInk, modifier = Modifier.size(14.dp))
                                                        Text("Sing", color = lp.sparkInk, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                                    }
                                                }
                                                IconButton(onClick = { showSunpopLyricsSheet = false }) {
                                                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = lp.ink)
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(24.dp))
                                                .background(lp.glassFill)
                                                .border(1.dp, lp.rimBottom, RoundedCornerShape(24.dp))
                                                .padding(8.dp)
                                        ) {
                                            SyncedLyricsOverlay(
                                                song = state.activeSong,
                                                positionMs = posSnap.positionMs,
                                                onSeek = { timeMs ->
                                                    val dur = posSnap.durationMs.coerceAtLeast(state.currentDurationMs)
                                                    if (dur > 0L) vm.seekTo((timeMs.toFloat() / dur).coerceIn(0f, 1f))
                                                },
                                                accent = lp.ctaFill,
                                                vm = vm
                                            )
                                        }
                                    }
                                }
                            }
                            if (showDeckBuilderOverlay) {
                                com.example.kilo.ui.sunpop.PlayerRecipeDeckEditorSheet(
                                    onDismiss = { showDeckBuilderOverlay = false }
                                )
                            }
                            if (showStylePickerOverlay) {
                                com.example.kilo.ui.sunpop.SunpopPlayerStylePickerSheet(
                                    onDismiss = { showStylePickerOverlay = false }
                                )
                            }
                            if (showSunpopAudioLab) {
                                com.example.kilo.ui.components.AudioLabBottomSheet(
                                    vm = vm,
                                    accent = com.example.kilo.ui.sunpop.LocalSunpopPalette.current.ctaFill,
                                    onDismiss = { showSunpopAudioLab = false }
                                )
                            }
                        } else {
                        BitchordFullScreenPlayer(
                            state = state,
                            vm = vm,
                            onDragDelta = { delta ->
                                val next = (playerDragOffsetPx + delta).coerceAtLeast(0f)
                                playerDragOffsetPx = next
                            },
                            onDragStopped = { velocity, containerHeightPx ->
                                val h = containerHeightPx.coerceAtLeast(1f)
                                val effectiveProgress = (1f - (playerDragOffsetPx / h)).coerceIn(0f, 1f)
                                if (velocity > 600f || effectiveProgress < 0.72f) {
                                    coroutineScope.launch {
                                        playerExpansion.snapTo(effectiveProgress)
                                        playerDragOffsetPx = 0f
                                        playerExpansion.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f)
                                        )
                                        vm.setFullScreenPlayer(false)
                                    }
                                } else {
                                    coroutineScope.launch {
                                        playerDragOffsetPx = 0f
                                        playerExpansion.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f)
                                        )
                                    }
                                }
                            }
                        )
                        }
                    }
                }

                KiloSpotlightTourOverlay(
                    isVisible = showFeatureTour && !state.showPersonalizationWizard,
                    registry = tourRegistry,
                    accent = state.activeSkin.highlight,
                    onSelectTab = { tabIndex ->
                        MainTab.entries.getOrNull(tabIndex)?.let { vm.setScreen(it.screenNav) }
                    },
                    onComplete = vm::completeFeatureTour
                )
            }
        }

    }
}

@Composable
private fun PersonalizationWizardDialog(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val profile = state.listenerProfile
    var step by remember { mutableIntStateOf(0) }
    var artistQuery by remember { mutableStateOf("") }
    val regionalPicks = remember { regionalArtistPicks(Locale.getDefault().country) }
    LaunchedEffect(artistQuery) {
        delay(350)
        vm.searchProfileArtists(artistQuery)
    }

    Dialog(onDismissRequest = vm::skipPersonalizationWizard) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 700.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF15131D)
        ) {
            Column(Modifier.fillMaxWidth().padding(22.dp)) {
                Text("Let's personalize KILO", color = LocalSunpopPalette.current.ink, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                Text("Optional \u00B7 Step ${step + 1} of 4", color = state.activeSkin.highlight, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    when (step) {
                        0 -> {
                            Text("Choose at least 3 genres you enjoy", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                            ProfileChoiceGrid(PERSONALIZATION_GENRES, profile.favoriteGenres, state.activeSkin.highlight, vm::toggleProfileGenre)
                        }
                        1 -> {
                            ProfileArtistPicker(vm, state, artistQuery) { artistQuery = it }
                        }
                        2 -> {
                            Text("Pick at least 3 moods for different moments", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                            ProfileChoiceGrid(PERSONALIZATION_MOODS, profile.favoriteMoods, state.activeSkin.highlight, vm::toggleProfileMood)
                        }
                        else -> {
                            Text("Tune your recommendations", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                            ProfileSingleChoice("Discovery", listOf("Conservative", "Balanced", "Explorer", "Adventurer"), profile.discoveryLevel) { vm.setProfileChoices(discovery = it) }
                            ProfileSingleChoice("Audio preference", listOf("Balanced", "Bass Lover", "Audiophile", "Vocal Focus", "Podcast", "Custom"), profile.audioPreference) { vm.setProfileChoices(audio = it) }
                            ProfileSingleChoice("Android Auto", listOf("Often", "Sometimes", "Never"), profile.androidAutoUsage) { vm.setProfileChoices(androidAuto = it) }
                            Text("Favorite languages", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                            ProfileChoiceGrid(PERSONALIZATION_LANGUAGES, profile.favoriteLanguages, state.activeSkin.highlight,
                                vm::toggleProfileLanguage, minimumRequired = 0)
                            Text("KILO keeps this profile on your device. It shapes Home, recommendations, radio and Android Auto.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = vm::skipPersonalizationWizard) { Text("Skip", color = LocalSunpopPalette.current.mutedInk) }
                    Spacer(Modifier.weight(1f))
                    if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Back") }
                    Button(
                        onClick = {
                            when {
                                step == 0 && profile.favoriteGenres.size < 3 ->
                                    Toast.makeText(context, "Choose at least 3 genres to continue.", Toast.LENGTH_SHORT).show()
                                step == 2 && profile.favoriteMoods.size < 3 ->
                                    Toast.makeText(context, "Choose at least 3 moods to continue.", Toast.LENGTH_SHORT).show()
                                step < 3 -> step++
                                else -> vm.saveListenerProfile(profile)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = state.activeSkin.highlight)
                    ) { Text(if (step < 3) "Continue" else "Finish", color = Color.Black, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun ProfileArtistPicker(vm: MainViewModel, state: AppStateModel, artistQuery: String, onQueryChange: (String) -> Unit) {
    val profile = state.listenerProfile
    val region = remember(state.musicRegionCode) {
        regionalArtistPicks(if (state.musicRegionCode == "AUTO") Locale.getDefault().country else state.musicRegionCode)
    }
    LaunchedEffect(artistQuery) {
        delay(350)
        vm.searchProfileArtists(artistQuery)
    }
    Column {
        Text("Follow artists", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
        Text("Pick artists from popular lists or search YouTube Music. Your picks shape recommendations.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        OutlinedTextField(
            value = artistQuery,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            singleLine = true,
            label = { Text("Search artists") }
        )
        if (artistQuery.isBlank()) {
            Text("Popular worldwide", color = state.activeSkin.highlight, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
            GLOBAL_ARTIST_PICKS.forEach { name -> ProfileArtistPick(name, name in profile.followedArtists, state.activeSkin.highlight, vm::toggleFollowedArtist) }
            Text("Popular in ${region.label}", color = state.activeSkin.highlight, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            region.artists.forEach { name -> ProfileArtistPick(name, name in profile.followedArtists, state.activeSkin.highlight, vm::toggleFollowedArtist) }
        } else {
            val curatedMatches = (GLOBAL_ARTIST_PICKS + region.artists)
                .filter { it.contains(artistQuery.trim(), ignoreCase = true) }
            val searchMatches = state.profileArtistSuggestions.map { it.name }
            (curatedMatches + searchMatches).distinctBy { it.lowercase(Locale.ROOT) }.take(24).forEach { name ->
                ProfileArtistPick(name, name in profile.followedArtists, state.activeSkin.highlight, vm::toggleFollowedArtist)
            }
        }
        if (profile.followedArtists.isNotEmpty()) {
            Text("Following: ${profile.followedArtists.joinToString()}", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ProfileArtistPick(name: String, selected: Boolean, accent: Color, onToggle: (String) -> Unit) {
    TextButton(onClick = { onToggle(name) }, modifier = Modifier.fillMaxWidth()) {
        Text(if (selected) "\u2713 $name" else "+ $name", color = if (selected) accent else Color.White)
    }
}

@Composable
private fun ProfileChoiceGrid(
    options: List<String>,
    selected: Set<String>,
    accent: Color,
    onToggle: (String) -> Unit,
    minimumRequired: Int = 3
) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (minimumRequired > 0) "${selected.size} selected \u00B7 choose at least $minimumRequired" else "${selected.size} selected",
            color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
            contentPadding = PaddingValues(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(options.size, key = { "layout_option_${options[it]}" }, contentType = { "layout_option" }) { index ->
                val value = options[index]
                val isSelected = value in selected
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.045f))
                        .border(1.dp, if (isSelected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(15.dp))
                        .clickable { onToggle(value) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(value, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun DiscoveryChoiceChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) Brush.linearGradient(listOf(accent.copy(alpha = 0.42f), accent.copy(alpha = 0.18f))) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.055f), Color.White.copy(alpha = 0.035f))))
            .border(1.dp, if (selected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 15.dp, vertical = 9.dp)
    ) {
        Text(label, color = Color.White.copy(alpha = if (selected) 1f else 0.82f), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, fontSize = 12.sp)
    }
}

@Composable
private fun ProfileSingleChoice(title: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Text(title, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { value ->
                    FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(value, fontSize = 10.sp) }, modifier = Modifier.weight(1f))
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// Unique VYBE Pulse Emblem (Replacing generic wave clone)
@Composable
fun BitchordWaveLogo(modifier: Modifier = Modifier.size(36.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barHeights = listOf(0.38f, 0.72f, 0.96f, 0.64f, 0.42f)
        val barWidth = w / 9f
        barHeights.forEachIndexed { idx, frac ->
            val x = w * (0.14f + idx * 0.18f)
            val barH = h * frac
            val top = (h - barH) / 2f
            val path = Path().apply {
                moveTo(x, top)
                lineTo(x, top + barH)
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(listOf(Color(0xFFFF8A65), Color(0xFFFF5252), Color(0xFFAB47BC))),
                style = Stroke(width = barWidth, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun VybeMainScaffold(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    DisposableEffect(state.shakeToShuffleEnabled) {
        if (!state.shakeToShuffleEnabled) return@DisposableEffect onDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) return@DisposableEffect onDispose {}
        var lastShakeMs = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val netAccel = kotlin.math.abs(kotlin.math.sqrt((x * x + y * y + z * z).toDouble()) - SensorManager.GRAVITY_EARTH)
                val now = SystemClock.elapsedRealtime()
                if (netAccel > 15.0 && now - lastShakeMs >= 2_500L) {
                    lastShakeMs = now
                    vm.nextTrack()
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    val sunpopRoot = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val backdropBrush = primaryBackdrop(state.activeSkin)

    Surface(modifier = Modifier.fillMaxSize(), color = sunpopRoot.canvas) {
        com.example.kilo.ui.sunpop.SunpopSunlightBackdrop(
            palette = sunpopRoot,
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val context = LocalContext.current
                val configuration = LocalConfiguration.current
                val density = LocalDensity.current.density
                val displaySpec = remember(
                    configuration.screenWidthDp,
                    configuration.screenHeightDp,
                    configuration.smallestScreenWidthDp,
                    configuration.orientation,
                    state.themeCompactDensity
                ) {
                    DeviceDisplayAnalyzer.analyze(
                        displayMetrics = context.resources.displayMetrics,
                        configuration = configuration,
                        userCompactDensity = state.themeCompactDensity
                    )
                }
                val window = WindowSizeResolver.resolve(
                    widthDp = maxWidth.value.toInt(),
                    heightDp = maxHeight.value.toInt(),
                    density = density,
                    foldState = displaySpec.foldState,
                    orientation = if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                        WindowOrientation.LANDSCAPE
                    } else WindowOrientation.PORTRAIT
                )
                val adaptiveProfile = AdaptiveLayoutEngine.profile(window)
                val orbitPreset by com.example.kilo.ui.sunpop.InvertedOrbitManager.preset.collectAsState()
                val orbitRailLeft by com.example.kilo.ui.sunpop.InvertedOrbitManager.railOnLeft.collectAsState()
                val orbitRailExpanded by com.example.kilo.ui.sunpop.InvertedOrbitManager.railExpanded.collectAsState()
                // Keep the navigation dock position 100% consistent across Home, Explore, Library, You, and sub-pages!
                // Inverted Orbit uses its compact vertical SpineRail everywhere (never jumping to the bottom dock when switching tabs).
                // Classic Sunpop / Original KILO use the bottom dock on phones and the side rail on >= 600 dp tablets.
                val isMediumOrLargerWidth = maxWidth >= 600.dp
                val isInvertedOrbitActive = state.currentScreen == ScreenNav.HOME &&
                    orbitPreset == com.example.kilo.ui.sunpop.HomeOrbitPreset.INVERTED_ORBIT
                val showGlobalOrbitRail = orbitPreset == com.example.kilo.ui.sunpop.HomeOrbitPreset.INVERTED_ORBIT &&
                    state.currentScreen !in setOf(
                        ScreenNav.HOME,
                        ScreenNav.SING,
                        ScreenNav.KARAOKE,
                        ScreenNav.SPOTIFY_WEBVIEW
                    )
                val isFullScreenModal = state.currentScreen in setOf(
                    ScreenNav.SING,
                    ScreenNav.KARAOKE,
                    ScreenNav.SPOTIFY_WEBVIEW
                )
                val hasMiniPlayer = !isInvertedOrbitActive && !isFullScreenModal &&
                    state.uiCustomizations["showMiniPlayer"] != false &&
                    state.playlist.isNotEmpty() &&
                    state.activeSong.id.isNotBlank()
                val useNavRail = isMediumOrLargerWidth && adaptiveProfile.isExpanded
                val isCompactPhone = maxWidth < 400.dp
                val bottomContentPadding = 0.dp

                CompositionLocalProvider(LocalAdaptiveLayoutProfile provides adaptiveProfile) {
                    Box(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        ) {
                            val globalRailCtx = LocalContext.current
                            val globalRailNode: @Composable () -> Unit = {
                                val currentOrbitTab = when (state.currentScreen) {
                                    ScreenNav.EXPLORE -> com.example.kilo.ui.sunpop.OrbitSpineTab.EXPLORE
                                    ScreenNav.LIBRARY, ScreenNav.OFFLINE, ScreenNav.ARTISTS, ScreenNav.ARTIST_DETAIL, ScreenNav.PLAYLIST_DETAIL, ScreenNav.OFFICIAL_PLAYLISTS -> com.example.kilo.ui.sunpop.OrbitSpineTab.LIBRARY
                                    ScreenNav.YOU, ScreenNav.SETTINGS, ScreenNav.APPEARANCE, ScreenNav.APP_APPEARANCE, ScreenNav.HOME_LAYOUT, ScreenNav.PLAYER_STYLES, ScreenNav.MOTION_STUDIO, ScreenNav.PLAYBACK_SETTINGS, ScreenNav.ANDROID_AUTO_SETTINGS, ScreenNav.ABOUT_UPDATES, ScreenNav.EQUALIZER, ScreenNav.SOURCES -> com.example.kilo.ui.sunpop.OrbitSpineTab.YOU
                                    else -> com.example.kilo.ui.sunpop.OrbitSpineTab.HOME
                                }
                                com.example.kilo.ui.sunpop.InvertedOrbitSpineRail(
                                    activeTab = currentOrbitTab,
                                    expanded = orbitRailExpanded,
                                    railOnLeft = orbitRailLeft,
                                    palette = sunpopRoot,
                                    onToggleExpanded = {
                                        com.example.kilo.ui.sunpop.InvertedOrbitManager.setRailExpanded(globalRailCtx, !orbitRailExpanded)
                                    },
                                    onTabSelected = { tab ->
                                        when (tab) {
                                            com.example.kilo.ui.sunpop.OrbitSpineTab.HOME -> vm.setScreen(ScreenNav.HOME)
                                            com.example.kilo.ui.sunpop.OrbitSpineTab.EXPLORE -> vm.setScreen(ScreenNav.EXPLORE)
                                            com.example.kilo.ui.sunpop.OrbitSpineTab.LIBRARY -> vm.setScreen(ScreenNav.LIBRARY)
                                            com.example.kilo.ui.sunpop.OrbitSpineTab.YOU -> vm.setScreen(ScreenNav.YOU)
                                        }
                                    }
                                )
                            }
                            if (showGlobalOrbitRail && orbitRailLeft) {
                                globalRailNode()
                            } else if (useNavRail && !showGlobalOrbitRail) {
                                BitChordNavigationRail(
                                    state = state,
                                    vm = vm,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(start = 10.dp, top = 8.dp, bottom = 10.dp)
                                )
                            }
                            // Content pane Column: MiniPlayer & bottom dock stay strictly INSIDE the content pane
                            // so they can NEVER overlap a side rail on tablets or phones.
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    Box(
                                        Modifier
                                            .widthIn(max = adaptiveProfile.screen.maxContentWidthDp.dp)
                                            .fillMaxSize()
                                            .align(Alignment.TopCenter)
                                    ) {
                                    AnimatedContent(
                                        targetState = state.currentScreen,
                                        transitionSpec = {
                                            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                                slideInVertically(
                                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                                    initialOffsetY = { (it * 0.045f).toInt() }
                                                ) +
                                                scaleIn(
                                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                                                    initialScale = 0.975f
                                                )) togetherWith
                                                fadeOut(tween(110))
                                        },
                                        label = "kiloScreenTab"
                                    ) { screen ->
                                        when (screen) {
                                            ScreenNav.HOME -> {
                                                when (orbitPreset) {
                                                    com.example.kilo.ui.sunpop.HomeOrbitPreset.INVERTED_ORBIT -> {
                                                        val posSnap by vm.playbackPosition.collectAsState()
                                                        val sparkBadge by com.example.kilo.discovery.spark.SparkDiscoveryEngine.activeSparkBadge.collectAsState()
                                                        val orbitCtx = LocalContext.current
                                                        val orbitRecent = remember(state.quickPicks, state.homeShelves) {
                                                            val fromStore = runCatching { SessionStore.recentSongs() }.getOrDefault(emptyList())
                                                            (fromStore + state.quickPicks).distinctBy { it.id }.take(12)
                                                        }
                                                        val orbitMixes = remember(state.homeShelves, state.quickPicks) {
                                                            val shelfSongs = state.homeShelves.flatMap { it.songs }
                                                            (shelfSongs + state.quickPicks).distinctBy { it.id }.take(16)
                                                        }
                                                        val orbitSpark = remember(orbitMixes, orbitRecent, state.downloadedSongs) {
                                                            com.example.kilo.discovery.spark.SparkDiscoveryEngine.buildDiscoveryQueue(
                                                                activeAnchors = state.quickPicks,
                                                                forgottenGems = state.downloadedSongs,
                                                                charts = orbitMixes,
                                                                adjacentPool = orbitRecent,
                                                                limit = 16,
                                                                context = orbitCtx
                                                            ).map { it.song }.ifEmpty { orbitMixes }
                                                        }
                                                        com.example.kilo.ui.sunpop.InvertedOrbitHomeScreen(
                                                            activeSong = state.activeSong,
                                                            isPlaying = state.isPlaying,
                                                            positionMs = posSnap.positionMs,
                                                            durationMs = posSnap.durationMs.coerceAtLeast(state.currentDurationMs),
                                                            greetingLabel = "${timeOfDayGreeting(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))}, ${state.displayName.trim().ifBlank { "Listener" }}",
                                                            sparkBadge = sparkBadge,
                                                            recentSongs = orbitRecent,
                                                            mixSongs = orbitMixes,
                                                            sparkSongs = orbitSpark,
                                                            queueSongs = state.playlist.take(12),
                                                            railOnLeft = orbitRailLeft,
                                                            railExpanded = orbitRailExpanded,
                                                            palette = sunpopRoot,
                                                            onPlaySong = { s, list -> vm.playSongFromShelf(s, list.ifEmpty { listOf(s) }, "inverted_orbit") },
                                                            onTogglePlay = { vm.togglePlay() },
                                                            onNext = { vm.nextTrack() },
                                                            onPrevious = { vm.prevTrack() },
                                                            onExpandPlayer = { vm.setFullScreenPlayer(true) },
                                                            onSearchClick = { vm.setScreen(ScreenNav.SEARCH) },
                                                            onSparkClick = {
                                                                if (orbitSpark.isNotEmpty()) {
                                                                    vm.playSongFromShelf(orbitSpark.first(), orbitSpark, "inverted_orbit_spark")
                                                                }
                                                            },
                                                            onOpenExplore = { vm.setScreen(ScreenNav.EXPLORE) },
                                                            onOpenLibrary = { vm.setScreen(ScreenNav.LIBRARY) },
                                                            onOpenYou = { vm.setScreen(ScreenNav.YOU) },
                                                            onOpenThemes = { vm.setScreen(ScreenNav.APP_APPEARANCE) },
                                                            onOpenSettings = { vm.setScreen(ScreenNav.SETTINGS) },
                                                            onRefresh = { vm.refreshHomeFeed(forceRotate = true) },
                                                            onMoodClick = { mood -> vm.setDiscoveryMood(mood) },
                                                            onToggleRailSide = { left -> com.example.kilo.ui.sunpop.InvertedOrbitManager.setRailOnLeft(orbitCtx, left) },
                                                            onToggleRailExpanded = { exp -> com.example.kilo.ui.sunpop.InvertedOrbitManager.setRailExpanded(orbitCtx, exp) },
                                                            onSelectPreset = { p -> com.example.kilo.ui.sunpop.InvertedOrbitManager.setPreset(orbitCtx, p) },
                                                            onSwitchToClassic = {
                                                                com.example.kilo.ui.sunpop.InvertedOrbitManager.setPreset(
                                                                    orbitCtx,
                                                                    com.example.kilo.ui.sunpop.HomeOrbitPreset.CLASSIC_SUNPOP
                                                                )
                                                            },
                                                            songMenu = { s -> SongOverflowMenuButton(song = s, vm = vm) }
                                                        )
                                                    }
                                                    com.example.kilo.ui.sunpop.HomeOrbitPreset.CLASSIC_SUNPOP -> PersonalizedHomeScreen(vm)
                                                    com.example.kilo.ui.sunpop.HomeOrbitPreset.ORIGINAL_KILO -> FreshFriendlyHomeScreen(vm)
                                                }
                                            }
                                            ScreenNav.EXPLORE -> KiloBrowseScreen(vm)
                                            ScreenNav.LIBRARY -> LibraryScreen(vm)
                                            ScreenNav.SEARCH -> SearchScreen(vm)
                                            ScreenNav.YOU -> YouScreen(vm)
                                            ScreenNav.OFFLINE -> OfflineMusicScreen(vm)
                                            ScreenNav.RADIO -> RadioScreen(vm)
                                            ScreenNav.SETTINGS -> BitChordSettingsScreen(vm)
                                            ScreenNav.APPEARANCE -> AppearanceScreen(vm)
                                            ScreenNav.APP_APPEARANCE -> AppAppearanceScreen(vm)
                                            ScreenNav.HOME_LAYOUT -> HomeLayoutScreen(vm)
                                            ScreenNav.PLAYBACK_SETTINGS -> PlaybackSettingsScreen(vm)
                                            ScreenNav.ABOUT_UPDATES -> AboutUpdatesScreen(vm)
                                            ScreenNav.ANDROID_AUTO_SETTINGS -> AndroidAutoSettingsScreen(vm)
                                            ScreenNav.PLAYER_STYLES -> PlayerStylesScreen(vm)
                                            ScreenNav.MOTION_STUDIO -> com.example.kilo.ui.motion.MotionStudioScreen(
                                                accent = state.activeSkin.highlight,
                                                onBack = { vm.setScreen(ScreenNav.APPEARANCE) }
                                            )
                                            ScreenNav.EQUALIZER -> EqualizerScreen(vm)
                                            ScreenNav.SOURCES -> SourcesScreen(vm)
                                            ScreenNav.V2_ROADMAP -> V2RoadmapScreen(vm)
                                            ScreenNav.BROWSE_CATEGORY -> BrowseCategoryResultsScreen(vm)
                                            ScreenNav.ARTISTS -> ArtistsBrowseScreen(vm)
                                            ScreenNav.ARTIST_DETAIL -> ArtistDetailScreen(vm)
                                            ScreenNav.PLAYLIST_DETAIL -> PlaylistDetailScreen(vm)
                                            ScreenNav.OFFICIAL_PLAYLISTS -> OfficialPlaylistsScreen(vm)
                                            ScreenNav.SPOTIFY_WEBVIEW -> SpotifyWebViewScreen(vm)
                                            ScreenNav.SPOTIFY_ALBUM_DETAIL -> SpotifyAlbumDetailScreen(vm)
                                            ScreenNav.SPOTIFY_PLAYLIST_DETAIL -> SpotifyPlaylistDetailScreen(vm)
                                            ScreenNav.SEARCH_RESULTS -> SearchScreen(vm)
                                            ScreenNav.KARAOKE -> KiloSingModeScreen(vm)
                                            ScreenNav.SING -> KiloSingModeScreen(vm)
                                            else -> PersonalizedHomeScreen(vm)
                                        }
                                    }
                                    }
                                }

                                if (hasMiniPlayer || (!useNavRail && !isInvertedOrbitActive && !showGlobalOrbitRail && !isFullScreenModal)) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = if (isCompactPhone) 8.dp else 12.dp,
                                                end = if (isCompactPhone) 8.dp else 12.dp,
                                                top = 4.dp,
                                                bottom = 6.dp
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AnimatedVisibility(
                                            visible = hasMiniPlayer,
                                            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                                            exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 }
                                        ) {
                                            Box(Modifier.widthIn(max = if (useNavRail) 580.dp else 620.dp)) {
                                                BitchordFloatingMiniPlayer(
                                                    state = state,
                                                    vm = vm,
                                                    onExpand = { vm.setFullScreenPlayer(true) }
                                                )
                                            }
                                        }

                                        if (!useNavRail && !isInvertedOrbitActive && !showGlobalOrbitRail && !isFullScreenModal) {
                                            Box(Modifier.widthIn(max = 560.dp)) {
                                                BitChordBottomNavPill(state = state, vm = vm)
                                            }
                                        }
                                    }
                                }
                            }
                            if (showGlobalOrbitRail && !orbitRailLeft) {
                                globalRailNode()
                            }
                        }
                    }
                }
            }
        }
        state.offlineFailoverPopupMessage?.let { msg ->
            AlertDialog(
                onDismissRequest = { vm.dismissOfflineFailoverPopup() },
                containerColor = LocalSunpopPalette.current.elevated,
                title = {
                    Text(
                        "Switched to Downloads",
                        color = LocalSunpopPalette.current.ink,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        msg,
                        color = LocalSunpopPalette.current.ink,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = { vm.dismissOfflineFailoverPopup() }) {
                        Text("OK", color = state.activeSkin.highlight, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            vm.dismissOfflineFailoverPopup()
                            vm.setScreen(ScreenNav.LIBRARY)
                            vm.setLibraryTab(4)
                        }
                    ) {
                        Text("Open Downloads", color = LocalSunpopPalette.current.ink)
                    }
                }
            )
        }
    }
}

@Composable
private fun SignInRequiredContent(vm: MainViewModel, skin: SkinTheme) {
    val accent = skin.highlight
    Box(
        Modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().clip(primaryCardShape(skin)).background(primaryPanelColor(skin))
                .border(1.dp, accent.copy(alpha = 0.32f), primaryCardShape(skin)).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(Icons.Default.Public, contentDescription = null, tint = accent, modifier = Modifier.size(48.dp))
            Text("Sign in to discover music", color = LocalSunpopPalette.current.ink, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(
                "Connect YouTube Music to load regional recommendations, artists, albums and playlists. Your Offline Vault stays available for downloaded songs.",
                color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center
            )
            KiloButton("Sign in to YouTube Music", modifier = Modifier.fillMaxWidth(), onClick = vm::openWebLogin)
            TextButton(onClick = { vm.setScreen(ScreenNav.OFFLINE) }) {
                Text("Open Offline Vault", color = accent, fontWeight = FontWeight.Bold)
            }
        }
    }
}
private fun timeOfDayGreeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..20 -> "Good evening"
    else -> "Good night"
}

@Composable
private fun DriveRecapHomeCard(
    recap: DriveRecapPending,
    skin: SkinTheme,
    onSave: (String) -> Unit
) {
    var showNamingDialog by remember(recap.id) { mutableStateOf(false) }
    var playlistName by remember(recap.id) {
        val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
            .format(java.util.Date(recap.completedAtMs))
        mutableStateOf("Drive Recap \u00B7 $date")
    }
    val accent = skin.highlight
    KiloCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
        shape = primaryCardShape(skin),
        backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.24f), primaryPanelColor(skin), primaryPanelColor(skin))),
        borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.58f), accent.copy(alpha = 0.12f))),
        contentPadding = 16.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = accent, modifier = Modifier.size(25.dp))
            Column(Modifier.weight(1f)) {
                Text("Your drive recap is ready", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${recap.songs.size} songs \u00B7 skipped tracks left out", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
            }
            TextButton(onClick = { showNamingDialog = true }) { Text("Save", color = accent, fontWeight = FontWeight.Bold) }
        }
    }
    if (showNamingDialog) {
        AlertDialog(
            onDismissRequest = { showNamingDialog = false },
            title = { Text("Save your drive recap", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Name this playlist to add it to your Library. Tracks you skipped are not included.", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it.take(80) },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = accent,
                            unfocusedBorderColor = LocalSunpopPalette.current.rimBottom
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = playlistName.isNotBlank(), onClick = {
                    onSave(playlistName)
                    showNamingDialog = false
                }) { Text("Save to Library", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showNamingDialog = false }) { Text("Later", color = LocalSunpopPalette.current.mutedInk) }
            },
            containerColor = LocalSunpopPalette.current.elevated
        )
    }
}

@Composable
fun FreshFriendlyHomeScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    var showTripBuilderDialog by remember { mutableStateOf(false) }
    var tripBuilderMood by remember { mutableStateOf("Road Trip") }
    var tripBuilderDurationHours by remember { mutableIntStateOf(1) }
    var tripBuilderPlaylistName by remember { mutableStateOf("Road Mix #1") }
    var localHour by remember { mutableStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            localHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        }
    }
    val welcomeName = state.displayName.trim().ifBlank { "Listener" }
    val welcomeMessage = "${timeOfDayGreeting(localHour)}, $welcomeName"
    val playlistShelf = state.youtubeMusicPlaylists.takeIf { it.isNotEmpty() }
        ?.let { HomeShelf("Your YouTube Music playlists", it, true) }
    val shelfSource = state.homeShelves + listOfNotNull(playlistShelf)
    val shelves = shelfSource.filterIndexed { index, _ ->
        if (index == 0) state.uiCustomizations["showQuickPicks"] != false
        else state.uiCustomizations["showCuratedShelves"] != false
    }.map { shelf ->
        shelf.copy(songs = shelf.songs.filterNot { it.id in state.notRecommendedIds })
    }.filter { it.songs.isNotEmpty() }
    val songs = shelves.flatMap { it.songs }.distinctBy { it.id }
    val companionSongsById = remember(state.companionSongs) { state.companionSongs.associateBy { it.id } }
    val followedArtistNames = state.listenerProfile.followedArtists.map(String::trim).filter(String::isNotBlank)
    val suggestedArtistsByName = state.profileArtistSuggestions.associateBy { it.name.trim().lowercase(Locale.ROOT) }
    val homeArtistNames = (followedArtistNames + state.profileArtistSuggestions.map { it.name } + songs.map { it.artist })
        .map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }.take(50)
    val homeArtists = homeArtistNames.map { name ->
        val suggested = suggestedArtistsByName[name.lowercase(Locale.ROOT)]
        val representativeSong = songs.firstOrNull { it.artist.equals(name, ignoreCase = true) }
        ArtistItem(
            id = suggested?.id ?: "home:${name.lowercase(Locale.ROOT)}",
            name = name,
            subtitle = if (followedArtistNames.any { it.equals(name, ignoreCase = true) }) "Followed artist" else suggested?.subtitle ?: "From your music",
            coverUrl = suggested?.coverUrl?.takeIf(String::isNotBlank) ?: representativeSong?.coverUrl.orEmpty()
        )
    }
    val homeTabs = (listOf("All", "Artists") + shelves.map { it.title }).distinct()
    val activeHomeTab = state.activeHomeTab.takeIf { it in homeTabs } ?: "All"
    val selectedCategoryShelf = shelves.firstOrNull { it.title == activeHomeTab }
    val family = skin.layoutFamily
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            KiloHeader(
                eyebrow = when (family) {
                    0 -> "KILO \u00B7 GLASS EDITION"
                    1 -> "YOUR MUSIC, YOUR MOMENT"
                    2 -> "VIBES FOR YOU"
                    3 -> "LISTEN NOW"
                    else -> "KILO WAVE"
                },
                title = welcomeMessage,
                titleSize = if (family == 3) 30.sp else 25.sp,
                trailingContent = {
                    IconButton(
                        onClick = { vm.setScreen(ScreenNav.SEARCH) },
                        modifier = Modifier.size(46.dp).clip(CircleShape)
                            .background(if (family == 0) Color.White.copy(alpha = 0.10f) else primaryPanelColor(skin))
                            .then(if (family == 0) Modifier.border(1.dp, LocalSunpopPalette.current.rimBottom, CircleShape) else Modifier)
                    ) { Icon(Icons.Default.Search, contentDescription = "Search", tint = LocalSunpopPalette.current.ink) }
                }
            )
        }

        if (state.updateAvailable || state.isDownloadingUpdate || state.downloadedUpdateUri != null) {
            item(key = "update_available_banner") {
                KiloCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                    shape = primaryCardShape(skin),
                    backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), primaryPanelColor(skin), primaryPanelColor(skin))),
                    borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.7f), accent.copy(alpha = 0.18f))),
                    contentPadding = 16.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = accent, modifier = Modifier.size(25.dp))
                        Column(Modifier.weight(1f)) {
                            Text("KILO ${state.updateVersionName}", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Text(state.updateCheckMessage, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                        }
                        when {
                            state.downloadedUpdateUri != null && !state.updateInstallerStarted -> Button(onClick = vm::installDownloadedUpdate) { Text("Continue install") }
                            state.isDownloadingUpdate -> CircularProgressIndicator(color = accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            state.updateAvailable && state.downloadedUpdateUri == null -> Button(onClick = vm::downloadUpdate) { Text("Download") }
                        }
                    }
                    if (state.isDownloadingUpdate) {
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(LocalSunpopPalette.current.glassFill)) {
                            Box(Modifier.fillMaxWidth((state.updateDownloadProgress ?: 0).coerceIn(0, 100) / 100f).fillMaxHeight().background(accent))
                        }
                    }
                }
            }
        }

        state.pendingDriveRecap?.let { recap ->
            item(key = "pending_drive_recap_${recap.id}") {
                DriveRecapHomeCard(recap, skin, vm::savePendingDriveRecapAsPlaylist)
            }
        }

        item(key = "home_category_tabs") {
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                items(homeTabs, key = { "home_tab_$it" }, contentType = { "tab" }) { label ->
                    val selected = activeHomeTab == label
                    val chipShape = if (family == 2) RoundedCornerShape(50) else primaryCardShape(skin)
                    val animatedBgColor = animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.24f) else primaryPanelColor(skin),
                        animationSpec = tween(250, 0, LinearEasing)
                    )
                    val animatedBorderColor = animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.07f),
                        animationSpec = tween(250, 0, LinearEasing)
                    )
                    Box(
                        Modifier
                            .clip(chipShape)
                            .background(animatedBgColor.value)
                            .border(1.dp, animatedBorderColor.value, chipShape)
                            .clickable { vm.selectHomeCategory(label) }
                            .padding(horizontal = 15.dp, vertical = 9.dp)
                            .animateContentSize(animationSpec = tween(200, 0, LinearEasing))
                    ) {
                        Text(
                            label,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (activeHomeTab == "Artists") {
            item(key = "home_artists_heading") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Text("ARTISTS", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                    Text("Your followed artists first", color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (homeArtists.isEmpty()) {
                item(key = "home_artists_empty") {
                    Text("Follow artists in Personalization to see them here.", color = LocalSunpopPalette.current.mutedInk, modifier = Modifier.padding(20.dp))
                }
            } else {
                items(homeArtists, key = { "home_artist_${it.name.lowercase()}" }, contentType = { "artist" }) { artist ->
                    ArtistSearchRow(
                        artist = artist,
                        following = followedArtistNames.any { it.equals(artist.name, ignoreCase = true) },
                        onFollow = { vm.toggleFollowedArtist(artist.name) },
                        onClick = { vm.openArtistByName(artist.name) }
                    )
                }
            }
        } else {
        if (shelves.isEmpty()) item {
            Box(Modifier.fillMaxWidth().height(210.dp), contentAlignment = Alignment.Center) {
                Text(if (state.isSearching) "Finding music for you..." else "Your music feed will appear here", color = LocalSunpopPalette.current.mutedInk)
            }
        }

        shelves.forEachIndexed { index, shelf ->
            if (activeHomeTab == "All" || activeHomeTab == shelf.title) {
            val visibleSongs = shelf.songs.take(if (family == 1) 6 else 10)
            item(key = "primary_shelf_title_$index") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        if (family == 3) Text("CURATED FOR YOU", color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Text(
                            shelf.title,
                            color = Color.White,
                            fontSize = if (family == 3) 21.sp else 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        "Play",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable { visibleSongs.firstOrNull()?.let { vm.playSongFromShelf(it, visibleSongs) } }.padding(6.dp)
                    )
                }
            }
            if (family == 4 || shelf.isList || skin.ordinal == 7 || skin.ordinal == 10 || skin.ordinal == 12) {
                itemsIndexed(visibleSongs, key = { row, song -> "wave_${index}_${song.videoId.ifBlank { song.id }}_$row" }, contentType = { _, _ -> "song_row" }) { _, song ->
                    BitchordSongRowItem(song, state.activeSong.id == song.id, { vm.playSongFromShelf(song, visibleSongs) }, vm)
                }
            } else if (family == 1 || skin.ordinal == 13) {
                val columns = AdaptiveLayoutManager.gridColumns(screenWidthDp, if (skin.ordinal == 8) 3 else 2)
                visibleSongs.chunked(columns).forEachIndexed { rowIndex, rowSongs ->
                    item(key = "tile_shelf_${index}_$rowIndex") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            rowSongs.forEach { song -> PrimaryQuickTile(song, skin, Modifier.weight(1f)) { vm.playSongFromShelf(song, visibleSongs) } }
                            if (rowSongs.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                item(key = "shelf_row_$index") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(if (family == 0) 13.dp else 11.dp)) {
                        itemsIndexed(visibleSongs, key = { cardIdx, song -> "art_${index}_${song.videoId.ifBlank { song.id }}_$cardIdx" }, contentType = { _, _ -> "song_card" }) { _, song ->
                            PrimaryArtworkTile(song, skin, if (skin.ordinal == 9) 3 else family) { vm.playSongFromShelf(song, visibleSongs) }
                        }
                    }
                }
            }
            }
        }

        if (activeHomeTab == "All") {
            val quickColumns = AdaptiveLayoutManager.gridColumns(screenWidthDp, if (skin.ordinal == 8) 3 else 2)
            val quickSource = shelves.firstOrNull { it.title.contains("quick pick", ignoreCase = true) }?.songs
                ?: shelves.firstOrNull()?.songs.orEmpty()
            val allQuickPicks = (quickSource + songs).distinctBy { it.id }
                .filter { it.videoId.isNotBlank() || it.isDownloaded }
                .take(quickColumns * 3)
            if (allQuickPicks.isNotEmpty()) {
                item(key = "all_quick_picks_title") {
                    Text("Quick Picks", color = LocalSunpopPalette.current.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp))
                }
                if (family == 1 || skin.ordinal == 13) {
                    allQuickPicks.chunked(quickColumns).forEachIndexed { rowIndex, rowSongs ->
                        item(key = "all_quick_grid_$rowIndex") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                rowSongs.forEach { song ->
                                    PrimaryQuickTile(song, skin, Modifier.weight(1f)) { vm.playSongFromShelf(song, allQuickPicks) }
                                }
                                if (rowSongs.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else if (family == 4 || skin.ordinal == 7 || skin.ordinal == 10 || skin.ordinal == 12) {
                    itemsIndexed(allQuickPicks, key = { row, song -> "all_quick_list_${song.videoId.ifBlank { song.id }}_$row" }, contentType = { _, _ -> "song_row" }) { _, song ->
                        BitchordSongRowItem(song, state.activeSong.id == song.id,
                            { vm.playSongFromShelf(song, allQuickPicks) }, vm)
                    }
                } else {
                    item(key = "all_quick_picks_row") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            itemsIndexed(allQuickPicks, key = { cardIdx, song -> "all_quick_art_${song.videoId.ifBlank { song.id }}_$cardIdx" }, contentType = { _, _ -> "song_card" }) { _, song ->
                                PrimaryArtworkTile(song, skin, family) { vm.playSongFromShelf(song, allQuickPicks) }
                            }
                        }
                    }
                }
            }
        }

        if (activeHomeTab == "All") item(key = "choose_mood_for_me") {
            MoodRerollHomeCard(state, skin, accent, vm::chooseMoodForMe)
        }

        if (activeHomeTab == "All") item(key = "trip_builder") {
            TripBuilderHomeCard(skin, accent) {
                vm.resetTripBuilderStatus()
                tripBuilderPlaylistName = vm.suggestedRoadMixName()
                showTripBuilderDialog = true
            }
        }

        if (activeHomeTab != "All" && activeHomeTab != "Artists") {
            val selectedSongIds = selectedCategoryShelf?.songs.orEmpty().mapTo(hashSetOf()) { it.id }
            val quickPickSource = shelves.firstOrNull { it.title.contains("quick pick", ignoreCase = true) }?.songs
                ?: shelves.firstOrNull()?.songs.orEmpty()
            val categoryQuickPicks = (quickPickSource + songs)
                .distinctBy { it.id }
                .filterNot { it.id in selectedSongIds }
                .take(if (family == 1) AdaptiveLayoutManager.gridColumns(screenWidthDp, if (skin.ordinal == 8) 3 else 2) * 3 else 8)

            if (categoryQuickPicks.isNotEmpty()) {
                if (family == 1 || skin.ordinal == 13) {
                    val quickColumns = AdaptiveLayoutManager.gridColumns(screenWidthDp, if (skin.ordinal == 8) 3 else 2)
                    item(key = "category_quick_picks_title") {
                        Text("Your quick picks", color = LocalSunpopPalette.current.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp))
                    }
                    categoryQuickPicks.chunked(quickColumns).forEachIndexed { rowIndex, rowSongs ->
                        item(key = "category_quick_grid_$rowIndex") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                rowSongs.forEach { song ->
                                    PrimaryQuickTile(song, skin, Modifier.weight(1f)) { vm.playSongFromShelf(song, categoryQuickPicks) }
                                }
                                if (rowSongs.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    item(key = "category_quick_picks_title") {
                        KiloSection("QUICK PICKS", accent = accent)
                    }
                    if (family == 4 || selectedCategoryShelf?.isList == true || skin.ordinal == 7 || skin.ordinal == 10 || skin.ordinal == 12) {
                        itemsIndexed(categoryQuickPicks, key = { row, song -> "category_quick_${song.videoId.ifBlank { song.id }}_$row" }, contentType = { _, _ -> "song_row" }) { _, song ->
                            BitchordSongRowItem(song, state.activeSong.id == song.id,
                                { vm.playSongFromShelf(song, categoryQuickPicks) }, vm)
                        }
                    } else {
                        item(key = "category_quick_picks_row") {
                            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                itemsIndexed(categoryQuickPicks, key = { cardIdx, song -> "category_quick_art_${song.videoId.ifBlank { song.id }}_$cardIdx" }, contentType = { _, _ -> "song_card" }) { _, song ->
                                    PrimaryArtworkTile(song, skin, family) { vm.playSongFromShelf(song, categoryQuickPicks) }
                                }
                            }
                        }
                    }
                }
            }
        }

        state.soundDna?.let { dna ->
            item(key = "v250_sound_dna") {
                KiloSection("MY SOUND DNA", accent = accent)
                KiloCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                    shape = primaryCardShape(skin),
                    backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.24f), primaryPanelColor(skin))),
                    borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), Color.White.copy(alpha = 0.06f))),
                    contentPadding = 16.dp
                ) {
                    Text(dna.personality, color = LocalSunpopPalette.current.ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        listOfNotNull(dna.topGenres.take(3).takeIf { it.isNotEmpty() }?.joinToString(), dna.topArtists.take(3).takeIf { it.isNotEmpty() }?.joinToString())
                            .joinToString(" \u00B7 ").ifBlank { "Your listening profile is taking shape" },
                        color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                    Text(
                        "Discovery ${dna.discoveryScore}%  \u00B7  Replays ${dna.replayScore}%  \u00B7  ${dna.tracksAnalyzed} listening signals",
                        color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 9.dp)
                    )
                }
            }
        }

        if (state.journeyPreviews.isNotEmpty()) item(key = "v250_music_journeys") {
            KiloSection("MUSIC JOURNEYS", accent = accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.journeyPreviews, key = { "journey_${it.id}" }, contentType = { "journey" }) { journey ->
                    val journeyAccent = Color(journey.accentArgb.toInt())
                    KiloCard(
                        modifier = Modifier.width(236.dp).clickable { vm.playJourney(journey.id) },
                        shape = RoundedCornerShape(22.dp),
                        backgroundBrush = Brush.linearGradient(listOf(journeyAccent.copy(alpha = 0.44f), primaryPanelColor(skin))),
                        borderBrush = Brush.linearGradient(listOf(journeyAccent.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f))),
                        contentPadding = 15.dp
                    ) {
                        Icon(Icons.Filled.Explore, contentDescription = null, tint = journeyAccent, modifier = Modifier.size(23.dp))
                        Text(journey.title, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 10.dp))
                        Text(journey.subtitle, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp))
                        Text("${journey.trackIds.size} tracks \u00B7 ${journey.relevance}% match", color = journeyAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
        }

        state.discoveryRadarSections.forEach { section ->
            val radarSongs = section.tracks.mapNotNull { companionSongsById[it.id] }.take(8)
            if (radarSongs.isNotEmpty()) item(key = "v250_radar_${section.id}") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("DISCOVERY RADAR", color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Text(section.title, color = LocalSunpopPalette.current.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        Text(section.description, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    itemsIndexed(radarSongs, key = { cardIdx, song -> "radar_${section.id}_${song.videoId.ifBlank { song.id }}_$cardIdx" }, contentType = { _, _ -> "song_card" }) { _, song ->
                        PrimaryArtworkTile(song, skin, family) { vm.playDiscoveryTrack(song.id, section.title) }
                    }
                }
            }
        }

        if (state.timeCapsules.isNotEmpty()) item(key = "v250_time_machine") {
            KiloSection("TIME MACHINE", accent = accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.timeCapsules, key = { "time_capsule_${it.id}" }, contentType = { "time_capsule" }) { capsule ->
                    KiloCard(
                        modifier = Modifier.width(205.dp).clickable { vm.playTimeCapsule(capsule.id) },
                        shape = primaryCardShape(skin),
                        backgroundBrush = Brush.linearGradient(listOf(Color(0xFF536EA8).copy(alpha = 0.42f), primaryPanelColor(skin))),
                        borderBrush = Brush.linearGradient(listOf(Color(0xFF96B9FF).copy(alpha = 0.36f), Color.White.copy(alpha = 0.05f))),
                        contentPadding = 14.dp
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = Color(0xFF9ABEFF), modifier = Modifier.size(22.dp))
                        Text(capsule.title, color = LocalSunpopPalette.current.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                            modifier = Modifier.padding(top = 8.dp))
                        Text("${capsule.listenCount} listening moments \u00B7 ${capsule.trackIds.size} tracks", color = LocalSunpopPalette.current.mutedInk, fontSize = 10.sp,
                            modifier = Modifier.padding(top = 4.dp))
                        Text(capsule.topArtists.take(2).joinToString().ifBlank { capsule.topMoods.take(2).joinToString() }, color = Color(0xFF9ABEFF),
                            fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }

        item(key = "surprise_me_primary") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp)
                    .clip(primaryCardShape(skin)).background(primaryPanelColor(skin))
                    .border(1.dp, accent.copy(alpha = 0.34f), primaryCardShape(skin))
                    .clickable { vm.surpriseMe() }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                Column(Modifier.weight(1f)) {
                    Text("Surprise me", color = LocalSunpopPalette.current.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Text("One new song, picked for you", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                }
                Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = accent)
            }
        }
        }
    }

    if (showTripBuilderDialog) {
        TripBuilderDialog(
            mood = tripBuilderMood,
            durationHours = tripBuilderDurationHours,
            playlistName = tripBuilderPlaylistName,
            busy = state.tripBuilderBusy,
            status = state.tripBuilderStatus,
            accent = accent,
            onMoodSelected = { tripBuilderMood = it },
            onDurationHoursChanged = { tripBuilderDurationHours = it },
            onPlaylistNameChanged = { tripBuilderPlaylistName = it },
            onPlayOnline = { vm.playTripOnline(tripBuilderMood, tripBuilderDurationHours, tripBuilderPlaylistName) },
            onPrepareOffline = { vm.prepareTripOffline(tripBuilderMood, tripBuilderDurationHours, tripBuilderPlaylistName) },
            onDismiss = { showTripBuilderDialog = false }
        )
    }
}

@Composable
private fun TripBuilderHomeCard(skin: SkinTheme, accent: Color, onClick: () -> Unit) {
    KiloCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp).clickable(onClick = onClick),
        shape = primaryCardShape(skin),
        backgroundBrush = Brush.linearGradient(listOf(LocalSunpopPalette.current.accentSecondary.copy(alpha = if (LocalSunpopPalette.current.isDark) 0.34f else 0.16f), primaryPanelColor(skin))),
        borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.48f), Color.White.copy(alpha = 0.06f))),
        contentPadding = 16.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Icon(Icons.Filled.Explore, contentDescription = null, tint = accent, modifier = Modifier.size(29.dp))
            Column(Modifier.weight(1f)) {
                Text("Trip Builder", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("Build a trip mix to stream now or save for offline", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
            }
            Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = accent)
        }
    }
}

@Composable
private fun TripBuilderDialog(
    mood: String,
    durationHours: Int,
    playlistName: String,
    busy: Boolean,
    status: String,
    accent: Color,
    onMoodSelected: (String) -> Unit,
    onDurationHoursChanged: (Int) -> Unit,
    onPlaylistNameChanged: (String) -> Unit,
    onPlayOnline: () -> Unit,
    onPrepareOffline: () -> Unit,
    onDismiss: () -> Unit
) {
    val moods = listOf("Road Trip", "Night Drive", "Commute", "Workout", "Focus")
    val durations = listOf(1, 2, 4, 8)
    var durationText by remember(durationHours) { mutableStateOf(durationHours.toString()) }
    val validHours = durationText.toIntOrNull()?.takeIf { it in 1..999 }
    val canBuild = !busy && validHours != null && playlistName.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Build your trip mix", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choose a mood, trip length, and a name for your Library playlist.", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = onPlaylistNameChanged,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text("Playlist name") },
                    placeholder = { Text("Road Mix #1") }
                )
                Text("MOOD", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                LazyRow(
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(moods, key = { "trip_mood_$it" }, contentType = { "mood" }) { option ->
                        FilterChip(
                            selected = mood == option,
                            onClick = { onMoodSelected(option) },
                            label = { Text(option) },
                            enabled = !busy,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent,
                                selectedLabelColor = Color.Black,
                                labelColor = Color.White
                            )
                        )
                    }
                }
                Text("TRIP LENGTH \u00B7 HOURS (MAX 999)", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    durations.forEach { hours ->
                        FilterChip(
                            selected = durationHours == hours,
                            onClick = { durationText = hours.toString(); onDurationHoursChanged(hours) },
                            label = { Text("${hours}h") },
                            enabled = !busy,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent,
                                selectedLabelColor = Color.Black,
                                labelColor = Color.White
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(3)
                        durationText = digits
                        digits.toIntOrNull()?.takeIf { it in 1..999 }?.let(onDurationHoursChanged)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text("Custom duration in hours") },
                    supportingText = { Text("Enter 1-999 hours") }
                )
                Text(
                    "The mix will use tracks available for this mood. Offline size varies with stream quality.",
                    color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
                if (status.isNotBlank()) Text(status, color = if (busy) accent else Color.White.copy(alpha = 0.82f), fontSize = 12.sp)
            }
        },
        confirmButton = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPrepareOffline, enabled = canBuild, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Offline")
                }
                Button(onClick = onPlayOnline, enabled = canBuild, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Play online")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = LocalSunpopPalette.current.mutedInk) }
        },
        containerColor = LocalSunpopPalette.current.elevated,
        titleContentColor = Color.White,
        textContentColor = LocalSunpopPalette.current.mutedInk
    )
}

@Composable
private fun MoodRerollHomeCard(
    state: AppStateModel,
    skin: SkinTheme,
    accent: Color,
    onClick: () -> Unit
) {
    val moodName = state.selectedMood.takeIf { it != "Discover" } ?: state.moodSuggestion?.mood ?: "Discover"
    val moodProfile = SmartMoodEngine.profile(moodName)
    val moodAccent = moodProfile?.themeColorArgb?.let { Color(it) } ?: accent
    KiloCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        shape = primaryCardShape(skin),
        backgroundBrush = Brush.linearGradient(listOf(moodAccent.copy(alpha = 0.25f), primaryPanelColor(skin), primaryPanelColor(skin))),
        borderBrush = Brush.linearGradient(listOf(moodAccent.copy(alpha = 0.42f), accent.copy(alpha = 0.12f))),
        contentPadding = 0.dp
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = moodAccent, modifier = Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.moodSuggestion == null) "Choose a mood for me" else "Try another mood",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(
                    if (state.moodSuggestion != null) "${state.moodSuggestion.mood} \u00B7 tap again for a different mood"
                    else "A listening mix shaped by your taste and the moment",
                    color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            if (state.isChoosingMood) CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = moodAccent)
        }
    }
}

@Composable
private fun PrimaryStyleHeroCard(song: SongItemClean, skin: SkinTheme, eyebrow: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    KiloHeroCard(
        title = song.title,
        subtitle = song.artist,
        eyebrow = eyebrow,
        accent = skin.highlight,
        modifier = modifier,
        shape = primaryCardShape(skin),
        glassFrame = skin.layoutFamily == 0,
        onClick = onClick
    ) {
        AsyncImage(song.coverUrl, contentDescription = song.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun PrimaryQuickTile(song: SongItemClean, skin: SkinTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(66.dp).kiloPressScale().clip(primaryCardShape(skin)).background(primaryPanelColor(skin)).clickable { onClick() }
            .then(if (skin.layoutFamily == 0) Modifier.border(1.dp, skin.foreground.copy(alpha = 0.09f), primaryCardShape(skin)) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(song.coverUrl, contentDescription = song.title, modifier = Modifier.width(62.dp).fillMaxHeight().clip(primaryCardShape(skin)), contentScale = ContentScale.Crop)
        Text(song.title, color = skin.foreground, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 9.dp).weight(1f))
    }
}

@Composable
private fun PrimaryArtworkTile(song: SongItemClean, skin: SkinTheme, family: Int, onClick: () -> Unit) {
    val widths = listOf(168, 148, 164, 204, 142, 182, 164, 136, 158, 152, 198, 180, 206, 188, 156, 176)
    val width = widths[skin.ordinal % widths.size].dp
    val artShape = if (family == 6) CircleShape else primaryCardShape(skin)
    Column(Modifier.width(width).kiloPressScale().clickable { onClick() }) {
        AsyncImage(song.coverUrl, contentDescription = song.title, modifier = Modifier.fillMaxWidth().height(if (family == 3) 204.dp else if (family == 6) width else 154.dp).clip(artShape), contentScale = ContentScale.Crop)
        Spacer(Modifier.height(8.dp))
        Text(song.title, color = skin.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artist, color = skin.foreground.copy(alpha = 0.62f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PrimaryWaveCard(song: SongItemClean, skin: SkinTheme, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().kiloPressScale().clip(primaryCardShape(skin)).background(primaryPanelColor(skin)).clickable { onClick() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(song.coverUrl, contentDescription = song.title, modifier = Modifier.size(76.dp).clip(primaryCardShape(skin)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text("NOW IN THE MIX", color = skin.highlight, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(song.title, color = skin.foreground, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = skin.foreground.copy(alpha = 0.66f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Canvas(Modifier.fillMaxWidth().height(22.dp).padding(top = 7.dp)) {
                val gap = size.width / 30f
                repeat(28) { index ->
                    val height = size.height * (0.28f + ((index * 37 % 63) / 100f))
                    drawLine(skin.highlight.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(index * gap, (size.height - height) / 2), androidx.compose.ui.geometry.Offset(index * gap, (size.height + height) / 2), gap * 0.42f, cap = StrokeCap.Round)
                }
            }
        }
        Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = skin.highlight, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun LegacyFreshFriendlyHomeScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(LocalSunpopPalette.current.sunlightGlow, LocalSunpopPalette.current.canvas, LocalSunpopPalette.current.canvas))),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BitchordWaveLogo(modifier = Modifier.size(34.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "VYBE STUDIO",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 2.2.sp,
                                maxLines = 1
                            )
                            if (state.uiCustomizations["showGreeting"] != false) {
                                Text(
                                    text = "Hey, ${state.displayName.ifBlank { "Listener" }}",
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        var showTuneVibeSheet by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable { showTuneVibeSheet = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Tune Vibe",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (showTuneVibeSheet) {
                            TuneVibeBottomSheet(
                                accent = accent,
                                onPlayForgottenGems = { vm.playForgottenGemsVault() },
                                onDismiss = { showTuneVibeSheet = false }
                            )
                        }
                        IconButton(
                            onClick = { vm.setScreen(ScreenNav.SEARCH) },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(LocalSunpopPalette.current.glassFill)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = LocalSunpopPalette.current.ink)
                        }
                        IconButton(
                            onClick = { vm.toggleAccountManager(true) },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.18f))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        ) {
                            Icon(Icons.Filled.AccountCircle, contentDescription = "Accounts", tint = accent, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }

        item {
            val featuredShelf = state.homeShelves.firstOrNull { shelf -> shelf.songs.any { it.id !in state.notRecommendedIds } }
            val featuredSong = featuredShelf?.songs?.firstOrNull { it.id !in state.notRecommendedIds }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = if (LocalSunpopPalette.current.isDark) 0.34f else 0.16f), LocalSunpopPalette.current.glassFill)))
                    .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(26.dp))
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(LocalSunpopPalette.current.glassFill),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isPlaying) {
                        AsyncImage(
                            model = state.activeSong.coverUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (state.isPlaying) "IN YOUR FLOW" else "A LITTLE SOUND ESCAPE",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        if (state.isPlaying) state.activeSong.title else "Find your next feeling",
                        color = skin.foreground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (state.isPlaying) state.activeSong.artist else "Fresh picks, made for you",
                        color = skin.foreground.copy(alpha = 0.68f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        if (state.isPlaying) {
                            vm.setFullScreenPlayer(true)
                        } else if (featuredSong != null) {
                            vm.playSongFromShelf(featuredSong, featuredShelf?.songs.orEmpty())
                        } else {
                            vm.setScreen(ScreenNav.SEARCH)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accent)
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.OpenInFull else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Open player" else "Play a featured song",
                        tint = Color.Black
                    )
                }
            }
        }
        if (!state.isLoggedIn) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.horizontalGradient(listOf(accent.copy(alpha = if (LocalSunpopPalette.current.isDark) 0.25f else 0.14f), LocalSunpopPalette.current.glassFill)))
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sync YouTube Music", color = LocalSunpopPalette.current.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Load your personal library & mixes in <1s", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { vm.openWebLogin() },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Text("Sign In", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }

        item {
            val visibleShelves = state.homeShelves.filterIndexed { index, _ ->
                if (index == 0) state.uiCustomizations["showQuickPicks"] != false else state.uiCustomizations["showCuratedShelves"] != false
            }.map { shelf -> shelf.copy(songs = shelf.songs.filterNot { it.id in state.notRecommendedIds }) }.filter { it.songs.isNotEmpty() }
            val tabs = listOf("All") + visibleShelves.map { it.title }.distinct()
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(tabs, key = { _, tab -> "home_category_tab_$tab" }, contentType = { _, _ -> "tab" }) { _, tab ->
                    val active = state.activeHomeTab == tab
                    val animatedBgColor = animateColorAsState(
                        targetValue = if (active) accent else Color.White.copy(alpha = 0.06f),
                        animationSpec = tween(250, 0, LinearEasing)
                    )
                    val animatedTextColor = animateColorAsState(
                        targetValue = if (active) Color.Black else Color.White.copy(0.88f),
                        animationSpec = tween(250, 0, LinearEasing)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(animatedBgColor.value)
                            .clickable { vm.selectHomeCategory(tab) }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                            .animateContentSize(animationSpec = tween(200, 0, LinearEasing))
                    ) {
                        Text(
                            text = tab,
                            color = animatedTextColor.value,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (state.isSearching && state.homeShelves.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            }
        }

        if (!state.isSearching && state.homeShelves.isEmpty()) {
            item {
                Text(
                    "Tap to reload your music feed",
                    color = Color.Gray,
                    modifier = Modifier.fillMaxWidth().clickable { vm.reloadHome() }.padding(32.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        state.homeShelves.forEachIndexed { idx, shelf ->
            val showShelf = if (idx == 0) state.uiCustomizations["showQuickPicks"] != false else state.uiCustomizations["showCuratedShelves"] != false
            val visibleSongs = shelf.songs.filterNot { it.id in state.notRecommendedIds }
            val isTabVisible = state.activeHomeTab == "All" || state.activeHomeTab == shelf.title
            if (showShelf && visibleSongs.isNotEmpty() && isTabVisible) {
                item(key = "shelf_$idx") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = tween(300, 100, LinearEasing))
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(shelf.title, color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "Play all",
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        visibleSongs.firstOrNull()?.let { vm.playSongFromShelf(it, visibleSongs) }
                                    }
                                )
                            }
                            if (shelf.isList) {
                                visibleSongs.take(6).forEach { song ->
                                    BitchordSongRowItem(
                                        song = song,
                                        isCurrent = state.activeSong.id == song.id,
                                        onClick = { vm.playSongFromShelf(song, visibleSongs) },
                                        vm = vm
                                    )
                                }
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(
                                        visibleSongs,
                                        key = { songIndex, song -> "home_shelf_${song.videoId.ifBlank { song.id }}_$songIndex" },
                                        contentType = { _, _ -> "song_card" }
                                    ) { _, song ->
                                        if (idx == 0) {
                                            BitchordLargeQuickPickCard(
                                                song = song,
                                                onClick = { vm.playSongFromShelf(song, visibleSongs) }
                                            )
                                        } else {
                                            BitchordSquareAlbumCard(
                                            song = song,
                                            onClick = { vm.playSongFromShelf(song, visibleSongs) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "surprise_me_bottom") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = if (LocalSunpopPalette.current.isDark) 0.25f else 0.14f), LocalSunpopPalette.current.glassFill)))
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                    .clickable { vm.surpriseMe() }
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Text("Surprise me", color = LocalSunpopPalette.current.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Find one song you haven't heard yet", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun AccountManagerDialog(
    accounts: List<UserProfileAccount>,
    activeId: String,
    onCreateProfile: () -> Unit,
    onAddAccount: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
            color = Color(0xFF16121E)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Listener Profiles", color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.Gray)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                for (acc in accounts) {
                    val isActive = acc.id == activeId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isActive) Color(0xFFFF7043).copy(alpha = 0.2f) else Color(0xFF1E1726))
                            .border(1.dp, if (isActive) Color(0xFFFF7043) else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable { onSelectAccount(acc.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = acc.profileImage,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(acc.name, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Mode: ${acc.favoriteGenre}", color = Color.Gray, fontSize = 12.sp)
                        }
                        if (isActive) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFFFF7043))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onCreateProfile,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF352747))
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = LocalSunpopPalette.current.ink)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create listener profile", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { onDismiss(); onAddAccount() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7043))
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connect another YouTube account", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CreateListenerProfileDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create listener profile") },
        text = {
            Column {
                Text("This profile shares the current YouTube Music account, with its own genres, moods, artists and discovery preferences.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    singleLine = true,
                    label = { Text("Profile name") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BitchordLargeQuickPickCard(song: SongItemClean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(235.dp)
            .height(275.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(LocalSunpopPalette.current.elevated)
            .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(26.dp))
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = song.coverUrl,
            contentDescription = song.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = LocalSunpopPalette.current.ink)
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        ) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = song.artist,
                color = LocalSunpopPalette.current.mutedInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BitchordSquareAlbumCard(song: SongItemClean, onClick: () -> Unit) {
    KiloAlbumCard(
        title = song.title,
        subtitle = song.artist,
        width = 150.dp,
        artworkSize = 150.dp,
        onClick = onClick
    ) {
        AsyncImage(model = song.coverUrl, contentDescription = song.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun BitchordSongRowItem(
    song: SongItemClean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    vm: MainViewModel,
    playlistContextId: String? = null,
    playlistIndex: Int = -1,
    playlistSize: Int = 0
) {
    val state by vm.state.collectAsState()
    val custom = LocalUiCustomizations.current
    val skin = LocalPrimarySkin.current
    val compact = custom["compactRows"] == true || custom["compactLibrary"] == true
    val artSize = if (custom["largerArtwork"] == true) 60.dp else when (skin.layoutFamily) {
        0 -> 52.dp
        1 -> 44.dp
        2 -> 56.dp
        3 -> 62.dp
        else -> 48.dp
    }
    val rowShape = primaryCardShape(skin)
    val subtitleParts = buildList {
        if (custom["showArtistNames"] != false) add(song.artist)
        if (custom["showAlbumNames"] == true && song.album.isNotBlank()) add(song.album)
        if (custom["showDurations"] != false) add(formatMillis(song.durationMs))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = if (compact) 3.dp else 5.dp)
            .clip(rowShape)
            .background(if (isCurrent) skin.highlight.copy(alpha = 0.16f) else primaryPanelColor(skin).copy(alpha = if (skin.glassStyle) 0.72f else 1f))
            .then(if (skin.glassStyle) Modifier.border(1.dp, skin.foreground.copy(alpha = if (skin.isLight) 0.22f else 0.12f), rowShape) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (custom["showCoverArt"] != false) {
            AsyncImage(
                model = song.coverUrl,
                contentDescription = song.title,
                modifier = Modifier
                    .size(artSize)
                    .clip(if (custom["roundedCards"] == false) RoundedCornerShape(4.dp) else primaryCardShape(skin)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.isExplicit && custom["showExplicitBadge"] != false) {
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(skin.foreground.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text("E", color = skin.foreground, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    text = song.title,
                    color = if (isCurrent) skin.highlight else skin.foreground,
                    fontSize = if (custom["largeText"] == true) 17.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val qBadge = when {
                    song.codecInfo.contains("FLAC", ignoreCase = true) || song.audioUrl.endsWith(".flac", ignoreCase = true) -> "FLAC"
                    song.id.startsWith("saavn_") || song.codecInfo.contains("320", ignoreCase = true) -> "320k"
                    else -> null
                }
                if (qBadge != null) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(skin.highlight.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(qBadge, color = skin.highlight, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (subtitleParts.isNotEmpty()) {
                Text(
                    text = subtitleParts.joinToString(" • "),
                    color = if (custom["highContrast"] == true) skin.foreground.copy(alpha = 0.88f) else skin.mutedForeground,
                    fontSize = if (custom["largeText"] == true) 14.sp else 12.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val isLiked = song.id in state.favoriteIds
        IconButton(onClick = { vm.toggleFavorite(song.id) }, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isLiked) "Remove from liked songs" else "Add to liked songs",
                tint = if (isLiked) skin.highlight else Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(19.dp)
            )
        }
        SongOverflowMenuButton(
            song = song,
            vm = vm,
            playlistContextId = playlistContextId,
            playlistIndex = playlistIndex,
            playlistSize = playlistSize
        )
    }
}

@Composable
fun SongOverflowMenuButton(
    song: SongItemClean,
    vm: MainViewModel,
    playlistContextId: String? = null,
    playlistIndex: Int = -1,
    playlistSize: Int = 0
) {
    val state by vm.state.collectAsState()
    val currentMoodContext = state.browseCategoryTitle.takeIf {
        state.currentScreen == ScreenNav.BROWSE_CATEGORY && state.browseCategoryKind == BrowseCategoryKind.MOOD
    }
    var expanded by remember(song.id) { mutableStateOf(false) }
    var showSaveDialog by remember(song.id) { mutableStateOf(false) }
    var showUpscaleInstallDialog by remember(song.id) { mutableStateOf(false) }
    var upscaleQueuePending by remember(song.id) { mutableStateOf(false) }
    val upscaleState by vm.songUpscaleState.collectAsState()
    var playlistName by remember(song.id) { mutableStateOf("") }
    var playlistFilter by remember(song.id) { mutableStateOf("") }
    val downloadTask = state.downloadsInProgress[song.id]
    val downloadPreset = AudioQualityPreset.fromPreference(state.downloadQuality)
    val estimatedDownloadSize = downloadPreset.estimatedBytes(song.durationMs)
        ?.let { AudioQualityPreset.sizeLabel(it) }
    val matchingPlaylists = state.savedPlaylists.filter {
        playlistFilter.isBlank() || it.name.contains(playlistFilter.trim(), ignoreCase = true)
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            if (downloadTask == null) {
                Icon(Icons.Default.MoreVert, contentDescription = "Song options", tint = LocalSunpopPalette.current.mutedInk)
            } else if (downloadTask.progress == null) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                CircularProgressIndicator(
                    progress = { downloadTask.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val isLiked = song.id in state.favoriteIds
            DropdownMenuItem(
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Speed \u00B7 ${String.format(Locale.ROOT, "%.2fx", state.playbackSpeed)}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("-0.05x", color = state.activeSkin.highlight, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalSunpopPalette.current.glassFill)
                                    .clickable { vm.setPlaybackSpeedAndPitch((state.playbackSpeed - 0.05f).coerceIn(0.5f, 2.0f), state.playbackPitchSemitones) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp))
                            Text("1.0x", color = LocalSunpopPalette.current.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalSunpopPalette.current.glassFill)
                                    .clickable { vm.setPlaybackSpeedAndPitch(1.0f, 0) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp))
                            Text("+0.05x", color = state.activeSkin.highlight, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalSunpopPalette.current.glassFill)
                                    .clickable { vm.setPlaybackSpeedAndPitch((state.playbackSpeed + 0.05f).coerceIn(0.5f, 2.0f), state.playbackPitchSemitones) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Normal", fontSize = 10.sp, color = LocalSunpopPalette.current.mutedInk,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalSunpopPalette.current.glassFill)
                                    .clickable { vm.setPlaybackSpeedAndPitch(1.0f, 0); expanded = false }
                                    .padding(horizontal = 7.dp, vertical = 4.dp))
                            Text("Slowed", fontSize = 10.sp, color = LocalSunpopPalette.current.mutedInk,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalSunpopPalette.current.glassFill)
                                    .clickable { vm.setPlaybackSpeedAndPitch(0.85f, -2); expanded = false }
                                    .padding(horizontal = 7.dp, vertical = 4.dp))
                            Text("Sped Up", fontSize = 10.sp, color = LocalSunpopPalette.current.mutedInk,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalSunpopPalette.current.glassFill)
                                    .clickable { vm.setPlaybackSpeedAndPitch(1.20f, 2); expanded = false }
                                    .padding(horizontal = 7.dp, vertical = 4.dp))
                        }
                    }
                },
                onClick = {}
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(if (isLiked) "Remove from liked songs" else "Add to liked songs") },
                leadingIcon = { Icon(if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, contentDescription = null) },
                onClick = { expanded = false; vm.toggleFavorite(song.id) }
            )
            DropdownMenuItem(
                text = { Text("Open Sing Mode / Karaoke") },
                leadingIcon = { Icon(Icons.Rounded.Mic, contentDescription = null, tint = LocalSunpopPalette.current.ctaFill) },
                onClick = {
                    expanded = false
                    if (state.activeSong.id != song.id) {
                        vm.playSongFromShelf(song, listOf(song), "sing_menu")
                    }
                    vm.setFullScreenPlayer(false)
                    vm.setScreen(ScreenNav.SING)
                }
            )
            DropdownMenuItem(
                text = { Text("Upscale to 24-bit FLAC") },
                leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = state.activeSkin.highlight) },
                onClick = {
                    expanded = false
                    upscaleQueuePending = false
                    if (vm.isUpscalerModuleInitialized()) {
                        vm.installAndUpscaleSong(song)
                    } else {
                        showUpscaleInstallDialog = true
                    }
                }
            )
            if (state.playlist.size > 1) {
                DropdownMenuItem(
                    text = { Text("Upscale entire queue (${state.playlist.size})") },
                    leadingIcon = { Icon(Icons.Default.QueueMusic, contentDescription = null, tint = state.activeSkin.highlight) },
                    onClick = {
                        expanded = false
                        upscaleQueuePending = true
                        if (vm.isUpscalerModuleInitialized()) {
                            vm.upscaleCurrentQueueForAndroidAuto()
                        } else {
                            showUpscaleInstallDialog = true
                        }
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Save to playlist") },
                leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, contentDescription = null) },
                onClick = { expanded = false; showSaveDialog = true }
            )
            if (playlistContextId != null) {
                DropdownMenuItem(
                    text = { Text("Remove from this playlist") },
                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                    onClick = { expanded = false; vm.removeSongFromPlaylist(playlistContextId, song.videoId.ifBlank { song.id }) }
                )
                if (playlistIndex > 0) {
                    DropdownMenuItem(
                        text = { Text("Move earlier") },
                        leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                        onClick = { expanded = false; vm.reorderPlaylistSong(playlistContextId, playlistIndex, playlistIndex - 1) }
                    )
                }
                if (playlistIndex in 0 until (playlistSize - 1)) {
                    DropdownMenuItem(
                        text = { Text("Move later") },
                        leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                        onClick = { expanded = false; vm.reorderPlaylistSong(playlistContextId, playlistIndex, playlistIndex + 1) }
                    )
                }
            }
            DropdownMenuItem(
                text = { Text("Live Art") },
                leadingIcon = { Icon(Icons.Outlined.VideoLibrary, contentDescription = null) },
                onClick = { expanded = false; vm.playVideo(song) }
            )
            val currentlyHidden = song.id in state.notRecommendedIds
            DropdownMenuItem(
                text = { Text(if (currentlyHidden) "Recommend" else "Don't recommend") },
                leadingIcon = { Icon(if (currentlyHidden) Icons.Outlined.ThumbUp else Icons.Outlined.ThumbDown, contentDescription = null) },
                onClick = { expanded = false; vm.setSongRecommendation(song.id, currentlyHidden) }
            )
            if (currentMoodContext != null) {
                DropdownMenuItem(
                    text = { Text("Not for this mood") },
                    leadingIcon = { Icon(Icons.Outlined.ThumbDown, contentDescription = null) },
                    onClick = { expanded = false; vm.setSongNotForMood(song, currentMoodContext) }
                )
            }
            DropdownMenuItem(
                text = {
                    val progress = downloadTask?.progress
                    Text(
                        when {
                            progress != null -> "Downloading ${(progress * 100).toInt()}%"
                            downloadTask != null -> "Preparing download..."
                            song.isDownloaded && (song.id.startsWith("local:") || song.id.startsWith("import:")) -> "Remove from library"
                            song.isDownloaded -> "Remove download"
                            else -> "Download${estimatedDownloadSize?.let { " \u00B7 $it" }.orEmpty()}"
                        }
                    )
                },
                leadingIcon = {
                    if (downloadTask != null) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(if (song.isDownloaded) Icons.Filled.CloudDone else Icons.Default.Download, contentDescription = null)
                    }
                },
                enabled = downloadTask == null,
                onClick = { expanded = false; vm.toggleDownloadSong(song) }
            )
        }
    }
    if (showUpscaleInstallDialog) {
        AlertDialog(
            onDismissRequest = { showUpscaleInstallDialog = false },
            containerColor = LocalSunpopPalette.current.elevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(state.activeSkin.highlight.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = state.activeSkin.highlight)
                    }
                    Text(
                        "Enable 24-bit/96kHz Upscaler?",
                        color = Color(0xFFF1F5FA),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            },
            text = {
                Text(
                    if (upscaleQueuePending) {
                        "This will initialize KILO's local C++20 FatLlama 24-bit/96kHz audio upscaler and preload all ${state.playlist.size} tracks in your queue as offline 24-bit FLAC."
                    } else {
                        "This will initialize KILO's local C++20 FatLlama 24-bit/96kHz audio upscaler and native libFLAC encoder on your device, then upscale \"${song.title}\" to Hi-Res FLAC."
                    },
                    color = Color(0xFF8E9FB5),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!upscaleQueuePending && state.playlist.size > 1) {
                        TextButton(
                            onClick = {
                                showUpscaleInstallDialog = false
                                vm.upscaleCurrentQueueForAndroidAuto()
                            }
                        ) {
                            Text("Entire Queue", color = state.activeSkin.highlight, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = {
                            showUpscaleInstallDialog = false
                            if (upscaleQueuePending) {
                                vm.upscaleCurrentQueueForAndroidAuto()
                            } else {
                                vm.installAndUpscaleSong(song)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = state.activeSkin.highlight,
                            contentColor = Color(0xFF080E18)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (upscaleQueuePending) "Preload Queue" else "Install & Upscale", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showUpscaleInstallDialog = false }) {
                    Text("Cancel", color = Color(0xFF8E9FB5))
                }
            }
        )
    }
    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            shape = RoundedCornerShape(26.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(state.activeSkin.highlight.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.PlaylistAdd, contentDescription = null, tint = state.activeSkin.highlight)
                    }
                    Column {
                        Text("Save to a playlist", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                        Text(song.title, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.savedPlaylists.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(LocalSunpopPalette.current.glassFill).padding(14.dp)
                        ) {
                            Text("Create a playlist below, then this song will be added to it.", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
                        }
                    } else {
                        val quickPlaylists = remember(state.savedPlaylists) {
                            state.savedPlaylists.sortedByDescending { it.updatedAtMs }.take(4)
                        }
                        if (quickPlaylists.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Quick add", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(quickPlaylists, key = { "quick_pl_${it.id}" }) { playlist ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(state.activeSkin.highlight.copy(alpha = 0.16f))
                                                .border(1.dp, state.activeSkin.highlight.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                                                .clickable {
                                                    vm.addSongToPlaylist(playlist.id, song)
                                                    showSaveDialog = false
                                                    playlistFilter = ""
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(playlist.name, color = LocalSunpopPalette.current.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = playlistFilter,
                            onValueChange = { playlistFilter = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("Find a playlist", color = LocalSunpopPalette.current.mutedInk) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LocalSunpopPalette.current.mutedInk) },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = state.activeSkin.highlight,
                                unfocusedBorderColor = LocalSunpopPalette.current.rimBottom,
                                cursorColor = state.activeSkin.highlight
                            )
                        )
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (matchingPlaylists.isEmpty()) {
                                Text("No matching playlists. Create one below.", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                            }
                            matchingPlaylists.forEach { playlist ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                        .background(LocalSunpopPalette.current.glassFill)
                                        .clickable {
                                            vm.addSongToPlaylist(playlist.id, song)
                                            showSaveDialog = false
                                            playlistFilter = ""
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                                ) {
                                    Box(
                                        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                                            .background(state.activeSkin.highlight.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val cover = playlist.coverUrl.ifBlank { playlist.songs.firstOrNull()?.coverUrl.orEmpty() }
                                        if (cover.isNotBlank()) {
                                            AsyncImage(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        } else {
                                            Icon(Icons.Outlined.QueueMusic, contentDescription = null, tint = state.activeSkin.highlight)
                                        }
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(playlist.name, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${playlist.songs.size} songs", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                                    }
                                    Icon(Icons.Outlined.PlaylistAdd, contentDescription = "Add song", tint = state.activeSkin.highlight)
                                }
                            }
                        }
                    }
                    Text("NEW PLAYLIST", color = state.activeSkin.highlight, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it.take(80) },
                        placeholder = { Text("Give it a name", color = LocalSunpopPalette.current.mutedInk) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = state.activeSkin.highlight,
                            unfocusedBorderColor = LocalSunpopPalette.current.rimBottom,
                            cursorColor = state.activeSkin.highlight
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = playlistName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = state.activeSkin.highlight, contentColor = Color.Black),
                    onClick = {
                    if (playlistName.isNotBlank()) {
                        vm.createPlaylist(playlistName, song)
                        playlistName = ""
                        playlistFilter = ""
                        showSaveDialog = false
                    }
                }) { Text("Create & save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false; playlistFilter = "" }) { Text("Cancel", color = LocalSunpopPalette.current.mutedInk) } },
            containerColor = LocalSunpopPalette.current.elevated,
            titleContentColor = Color.White,
            textContentColor = Color.White
        )
    }
}

@Composable
private fun MiniPlayerProgressLine(vm: MainViewModel, color: Color) {
    val p = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val posState by vm.playbackPosition.collectAsState()
    LinearProgressIndicator(
        progress = { posState.progress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(3.dp),
        color = p.ctaFill,
        trackColor = p.ink.copy(alpha = 0.12f)
    )
}

fun Modifier.prismPressScale(pressedScale: Float = 0.96f): Modifier =
    this.kiloPressScale(pressedScale = pressedScale)

@Composable
fun BitchordFloatingMiniPlayer(
    state: AppStateModel,
    vm: MainViewModel,
    onExpand: () -> Unit
) {
    val song = state.activeSong
    val showLoading = state.isLoadingStream && !PreparedPlaybackLayer.isPlaybackReady(song.videoId.ifBlank { song.id })
    val custom = LocalUiCustomizations.current
    val p = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val compact = custom["compactPlayer"] == true
    val playerAccent = p.ctaFill
    val playerShape = RoundedCornerShape(26.dp)
    val haptics = LocalHapticFeedback.current
    var dragAccum by remember(song.id) { mutableFloatStateOf(0f) }
    val swipeOffsetX by animateFloatAsState(
        targetValue = dragAccum * 0.45f,
        animationSpec = spring(stiffness = 600f),
        label = "miniSwipeX"
    )
    val useShadow = p.config.shadowStyle != com.example.kilo.ui.sunpop.ShadowStyle.FLAT

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = swipeOffsetX }
            .then(
                if (useShadow) Modifier.shadow(12.dp, playerShape, ambientColor = p.floorShadow, spotColor = p.floorShadow)
                else Modifier
            )
            .clip(playerShape)
            .background(p.glassFill)
            .border(
                width = 1.4.dp,
                brush = Brush.verticalGradient(listOf(p.rimTop, p.rimBottom)),
                shape = playerShape
            )
            .pointerInput(song.id) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                    onDragCancel = { dragAccum = 0f },
                    onDragEnd = {
                        if (dragAccum < -80f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.nextTrack()
                        } else if (dragAccum > 80f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.prevTrack()
                        }
                        dragAccum = 0f
                    }
                )
            }
            .clickable { onExpand() }
    ) {
        MiniPlayerProgressLine(vm = vm, color = playerAccent)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (custom["showCoverArt"] != false) {
                    Crossfade(
                        targetState = song.coverUrl,
                        animationSpec = tween(240),
                        label = "miniArtFade"
                    ) { cover ->
                        Box(
                            modifier = Modifier.size(width = if (compact) 52.dp else 58.dp, height = if (compact) 40.dp else 46.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            // Signature peeking iridescent mini-disc on the MiniPlayer cartridge
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(if (compact) 34.dp else 38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.sweepGradient(
                                            listOf(p.accentTertiary, Color.White.copy(alpha = 0.85f), p.accentPrimary, p.ctaFill, p.accentTertiary)
                                        )
                                    )
                                    .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                            )
                            AsyncImage(
                                model = cover,
                                contentDescription = song.title,
                                modifier = Modifier
                                    .size(if (compact) 40.dp else 46.dp)
                                    .shadow(6.dp, RoundedCornerShape(14.dp), ambientColor = p.floorShadow)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(2.dp, if (p.isDark) p.cardBorder else Color.White, RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = song.title,
                        color = p.ink,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (showLoading) "Loading song..." else song.artist,
                        color = p.mutedInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val isWideMini = LocalConfiguration.current.screenWidthDp >= 520
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (isWideMini && song.videoId.isNotBlank()) {
                    IconButton(onClick = { vm.playVideo(song) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.VideoLibrary, contentDescription = "Watch video", tint = playerAccent)
                    }
                }
                val tourRegistry = LocalTourAnchorRegistry.current
                IconButton(
                    onClick = { vm.setScreen(ScreenNav.SING) },
                    modifier = Modifier.size(36.dp).registerTourTarget(tourRegistry, TourTargetKey.MINI_PLAYER_KARAOKE)
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "Sing Karaoke", tint = playerAccent)
                }
                if (isWideMini) {
                    IconButton(onClick = { vm.prevTrack() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = p.ink.copy(alpha = 0.85f))
                    }
                }
                val miniOnAccent = if (playerAccent.luminance() > 0.55f) Color(0xFF151826) else Color.White
                com.example.kilo.ui.sunpop.SunpopToyButton(
                    onClick = { vm.togglePlay() },
                    fillColor = playerAccent,
                    lipColor = p.ctaLip,
                    shape = CircleShape,
                    lipHeight = 3.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    if (showLoading) {
                        CircularProgressIndicator(color = miniOnAccent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = miniOnAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                IconButton(onClick = { vm.nextTrack() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = p.ink)
                }
            }
        }
    }
}

/**
 * Prism-style split Sing pill: tapping the left side opens the Sing screen and shows
 * live extraction/isolation ETA; tapping the right side toggles Sing Mode on/off.
 */
@Composable
private fun SingSplitPillButton(
    singOn: Boolean,
    engineState: KaraokeEngineState,
    separationProgress: KaraokeSeparationProgress,
    accent: Color,
    foreground: Color,
    onOpenSingMenu: () -> Unit,
    onToggleSingMode: () -> Unit
) {
    val labelText = when {
        !singOn -> "Sing"
        engineState is KaraokeEngineState.DownloadingModel ->
            "${(engineState.progress * 100).toInt().coerceIn(0, 100)}%"
        separationProgress.isSeparating -> {
            val pct = (separationProgress.progressFraction * 100).toInt().coerceIn(0, 99)
            val eta = separationProgress.estimatedRemainingSeconds
            when {
                !separationProgress.isInitialHandoffReady -> "~${eta.coerceAtLeast(1)}s"
                eta > 0 -> "$pct% \u00B7 ~${eta}s"
                else -> "$pct%"
            }
        }
        else -> "Sing"
    }
    val thumbOffset by animateDpAsState(
        targetValue = if (singOn) 12.dp else 0.dp,
        animationSpec = tween(180),
        label = "singSplitThumb"
    )
    val pillBg by animateColorAsState(
        targetValue = if (singOn) accent.copy(alpha = 0.22f) else foreground.copy(alpha = 0.10f),
        animationSpec = tween(200),
        label = "singSplitBg"
    )
    val pillBorder by animateColorAsState(
        targetValue = if (singOn) accent.copy(alpha = 0.65f) else foreground.copy(alpha = 0.16f),
        animationSpec = tween(200),
        label = "singSplitBorder"
    )
    val contentTint by animateColorAsState(
        targetValue = if (singOn) accent else foreground,
        animationSpec = tween(200),
        label = "singSplitTint"
    )
    Row(
        modifier = Modifier
            .height(44.dp)
            .prismPressScale()
            .clip(RoundedCornerShape(999.dp))
            .background(pillBg)
            .border(
                width = 1.dp,
                color = pillBorder,
                shape = RoundedCornerShape(999.dp)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .clickable(onClick = onOpenSingMenu)
                .padding(start = 12.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = "Open Sing Menu",
                tint = contentTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = labelText,
                color = contentTint,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(18.dp)
                .background(foreground.copy(alpha = 0.18f))
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .clickable(onClick = onToggleSingMode)
                .padding(start = 8.dp, end = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (singOn) accent else foreground.copy(alpha = 0.24f))
                    .padding(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = thumbOffset)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (singOn) Color.Black else Color.White)
                )
            }
        }
    }
}

@Composable
private fun PlayerArtworkContent(
    song: SongItemClean,
    vm: MainViewModel,
    videoMode: Boolean,
    style: PlayerStylePreset,
    modifier: Modifier
) {
    val shape = if (style.layoutStyle == 2) CircleShape else playerArtworkShape(style)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.19f),
                        style.accent.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.035f)
                    )
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.verticalGradient(listOf(style.accent.copy(alpha = 0.72f), Color.White.copy(alpha = 0.10f))),
                shape = shape
            )
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (videoMode) {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        useArtwork = false
                        player = vm.activePlayerForVideoView()
                    }
                },
                update = { it.player = vm.activePlayerForVideoView() },
                modifier = Modifier.fillMaxSize().clip(shape)
            )
        } else {
            AsyncImage(
                model = song.coverUrl,
                contentDescription = song.title,
                modifier = Modifier.fillMaxSize().clip(shape),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun PlayerSignalBars(accent: Color, seed: Int, height: Dp = 34.dp) {
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val count = 36
        val gap = size.width / count
        repeat(count - 1) { index ->
            val wave = ((index * 17 + seed * 11) % 31) / 31f
            val envelope = 0.25f + 0.75f * kotlin.math.abs(kotlin.math.sin(index / 4.2 + seed.toDouble())).toFloat()
            val barHeight = size.height * (0.16f + wave * envelope * 0.78f)
            drawLine(
                color = accent.copy(alpha = 0.45f + wave * 0.5f),
                start = androidx.compose.ui.geometry.Offset(index * gap, (size.height - barHeight) / 2f),
                end = androidx.compose.ui.geometry.Offset(index * gap, (size.height + barHeight) / 2f),
                strokeWidth = (gap * 0.48f).coerceAtLeast(1f),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun BitchordFullScreenPlayer(
    state: AppStateModel,
    vm: MainViewModel,
    onDragDelta: (Float) -> Unit = {},
    onDragStopped: (Float, Float) -> Unit = { _, _ -> }
) {
    val custom = LocalUiCustomizations.current
    val adaptiveProfile = LocalAdaptiveLayoutProfile.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val compactPhone = adaptiveProfile?.deviceClass?.name == "COMPACT_PHONE" || configuration.screenWidthDp <= 360
    val expandedWindow = adaptiveProfile?.isExpanded == true
    val song = state.activeSong
    val skin = state.activeSkin
    var showPlaybackTools by remember { mutableStateOf(false) }
    var showAudioLabSheet by remember { mutableStateOf(false) }
    var showTrackCreditsSheet by remember(song.id) { mutableStateOf(false) }
    var showVideoHud by remember(song.id, state.videoMode) { mutableStateOf(true) }
    val singOn by vm.singOn.collectAsState()
    val isKaraokeEnabled by vm.isKaraokeEnabled.collectAsState()
    val singEngineState by vm.singEngineState.collectAsState()
    val singSeparationProgress by vm.singSeparationProgress.collectAsState()
    val creditedArtists = remember(song.artist) { splitCreditedArtists(song.artist) }
    val playerStyle = (PLAYER_STYLE_PRESETS.firstOrNull { it.id == state.selectedPlayerStyleId } ?: PLAYER_STYLE_PRESETS.first())
        .let { if (it.id == "style_custom") it.copy(accent = state.customPlayerAccent) else it }
    val playerAccent by animateColorAsState(
        targetValue = playerStyle.accent,
        animationSpec = tween(350),
        label = "fullPlayerAccent"
    )
    val posState by vm.playbackPosition.collectAsState()
    var isSeeking by remember(song.id) { mutableStateOf(false) }
    var seekProgress by remember(song.id) { mutableFloatStateOf(posState.progress) }
    LaunchedEffect(posState.progress, isSeeking) {
        if (!isSeeking) seekProgress = posState.progress
    }
    val remainingMs = (posState.durationMs.coerceAtLeast(state.currentDurationMs) - posState.positionMs).coerceAtLeast(0L)
    val familyArtworkSize = when (skin.layoutFamily) { 0 -> 274; 1 -> 232; 2 -> 278; 3 -> 314; else -> 254 }
    val baseArtworkSize = familyArtworkSize + (skin.ordinal % 3 - 1) * 18
    val artworkWidthLimit = (configuration.screenWidthDp - if (expandedWindow) 96 else 40).coerceAtLeast(180)
    val artworkHeightLimit = (configuration.screenHeightDp - if (compactPhone) 430 else 390).coerceAtLeast(176)
    val artworkSizeDp = (baseArtworkSize + (playerStyle.detailStyle - 2) * 4)
        .coerceIn(216, 326)
        .coerceAtMost(artworkWidthLimit)
        .coerceAtMost(artworkHeightLimit)

    val bgColors = listOf(
        playerAccent.copy(alpha = (playerStyle.glow + 0.35f) * playerStyle.surfaceOpacity),
        playerStyle.background.copy(alpha = 0.95f * playerStyle.surfaceOpacity),
        Color(0xFF090A0F).copy(alpha = playerStyle.surfaceOpacity)
    )
    val bgBrush = when (skin.layoutFamily) {
        0 -> Brush.radialGradient(listOf(playerAccent.copy(alpha = 0.37f), Color(0xFF171324), Color(0xFF07080D)))
        1 -> Brush.verticalGradient(listOf(Color(0xFF172019), Color(0xFF0B0E0C), Color.Black))
        2 -> Brush.verticalGradient(listOf(Color(0xFF35131A), Color(0xFF160D12), Color.Black))
        3 -> Brush.verticalGradient(listOf(Color(0xFF512433), Color(0xFF25131D), Color(0xFF100B11)))
        else -> when (playerStyle.backgroundStyle) {
            1 -> Brush.horizontalGradient(bgColors)
            2 -> Brush.radialGradient(bgColors)
            3 -> Brush.linearGradient(bgColors)
            else -> Brush.verticalGradient(bgColors)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (state.videoMode && state.playerOverlayTab == OverlayTab.NONE) {
                        Modifier.pointerInput(song.id, state.videoMode) {
                            detectTapGestures(onTap = { showVideoHud = !showVideoHud })
                        }
                    } else Modifier
                )
        ) {
            if (state.videoMode && state.playerOverlayTab == OverlayTab.NONE) {
                val liveCanvasCtx = LocalContext.current
                val powerManager = remember(liveCanvasCtx) {
                    liveCanvasCtx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                }
                val isPowerSave = powerManager?.isPowerSaveMode == true
                val isScreenOn = powerManager?.isInteractive != false
                val isResumed = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentState
                    .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                val animateLiveCanvas = state.isPlaying && isResumed && isScreenOn && !isPowerSave
                val liveTransition = if (animateLiveCanvas) rememberInfiniteTransition(label = "liveArtCanvas") else null
                val breathScale = if (liveTransition != null) {
                    val v by liveTransition.animateFloat(
                        initialValue = 1.05f,
                        targetValue = 1.16f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 7500, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "liveArtScale"
                    )
                    v
                } else 1.04f
                val driftX = if (liveTransition != null) {
                    val v by liveTransition.animateFloat(
                        initialValue = -14f,
                        targetValue = 14f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 11000, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "liveArtDriftX"
                    )
                    v
                } else 0f
                val driftY = if (liveTransition != null) {
                    val v by liveTransition.animateFloat(
                        initialValue = -10f,
                        targetValue = 10f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "liveArtDriftY"
                    )
                    v
                } else 0f
                val glowAlpha = if (liveTransition != null) {
                    val v by liveTransition.animateFloat(
                        initialValue = 0.24f,
                        targetValue = 0.52f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "liveArtGlow"
                    )
                    v
                } else 0.18f
                AsyncImage(
                    model = song.coverUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = breathScale
                            scaleY = breathScale
                            translationX = driftX
                            translationY = driftY
                        }
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    playerAccent.copy(alpha = glowAlpha),
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Black.copy(alpha = 0.90f)
                                )
                            )
                        )
                )
            } else {
                if (custom["ambientArtwork"] != false) {
                    AsyncImage(
                        model = song.coverUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alpha = if (skin.layoutFamily == 0) 0.48f else 0.22f
                    )
                }

                Box(modifier = Modifier.fillMaxSize().background(bgBrush))
            }

            if (state.videoMode && state.playerOverlayTab == OverlayTab.NONE && !showVideoHud) {
                // Clean immersive full-bleed canvas mode
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!song.id.startsWith("radio:")) {
                        CurrentSyncedLyricLine(
                            song = song,
                            positionMs = posState.positionMs,
                            accent = Color.White,
                            onOpenLyrics = { vm.togglePlayerOverlayTab(OverlayTab.LYRICS) }
                        )
                    }
                    Column(modifier = Modifier.clickable { showTrackCreditsSheet = true }) {
                        Text(
                            text = song.title,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artist,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val canvasProgress by remember(posState.progress) {
                        derivedStateOf { posState.progress.coerceIn(0f, 1f) }
                    }
                    LinearProgressIndicator(
                        progress = { canvasProgress },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp)),
                        color = playerAccent,
                        trackColor = Color.White.copy(alpha = 0.22f)
                    )
                }
            } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(
                        horizontal = when {
                            expandedWindow -> 48.dp
                            compactPhone -> 14.dp
                            else -> 20.dp
                        },
                        vertical = if (compactPhone) 6.dp else 12.dp
                    ),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta -> onDragDelta(delta) },
                            onDragStopped = { velocity -> onDragStopped(velocity, screenHeightPx) }
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { vm.setFullScreenPlayer(false) }, modifier = Modifier.prismPressScale()) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minimize", tint = skin.foreground, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        skin.foreground.copy(alpha = 0.26f),
                                        playerAccent.copy(alpha = 0.18f),
                                        skin.foreground.copy(alpha = 0.07f)
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(skin.foreground.copy(alpha = 0.72f), playerAccent.copy(alpha = 0.32f), skin.foreground.copy(alpha = 0.10f))
                                ),
                                RoundedCornerShape(50)
                            )
                            .clickable {
                                val skins = SkinTheme.values()
                                val next = skins[(skins.indexOf(skin) + 1) % skins.size]
                                vm.setSkin(next)
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(skin.title, color = skin.foreground, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { vm.closeAppCompletely() }) {
                        Icon(Icons.Default.PowerSettingsNew, contentDescription = "Close App", tint = Color(0xFFFF8A80))
                    }
                }

                val showTopSingProgress = singOn || isKaraokeEnabled ||
                    singSeparationProgress.isSeparating ||
                    singEngineState is KaraokeEngineState.DownloadingModel
                if (showTopSingProgress) {
                    val topFrac = when (val eng = singEngineState) {
                        is KaraokeEngineState.DownloadingModel -> eng.progress.coerceIn(0f, 1f)
                        else -> singSeparationProgress.progressFraction.coerceIn(0f, 1f)
                    }
                    val topPct = (topFrac * 100).toInt().coerceIn(0, 100)
                    val topLabel = when (singEngineState) {
                        is KaraokeEngineState.DownloadingModel -> "Downloading AI Model \u00B7 $topPct%"
                        else -> when {
                            topFrac >= 0.99f -> "Vocals stripped \u00B7 100%"
                            singSeparationProgress.isInitialHandoffReady -> "Vocals stripped \u00B7 $topPct%"
                            else -> "Activating AI Vocal Removal \u00B7 $topPct%"
                        }
                    }
                    val topEta = singSeparationProgress.estimatedRemainingSeconds
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = topLabel,
                                color = skin.foreground.copy(alpha = 0.86f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = when {
                                        topFrac >= 0.99f -> if (isKaraokeEnabled) "Karaoke ON" else "Karaoke OFF"
                                        topEta > 0 -> "~${topEta}s"
                                        else -> if (isKaraokeEnabled) "Karaoke ON" else "Karaoke OFF"
                                    },
                                    color = if (isKaraokeEnabled) playerAccent else skin.foreground.copy(alpha = 0.65f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                                if (topFrac < 0.99f || singSeparationProgress.isSeparating ||
                                    singEngineState is KaraokeEngineState.DownloadingModel
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFFFF5252).copy(alpha = 0.22f))
                                            .border(1.dp, Color(0xFFFF8A80).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                            .clickable { vm.cancelVocalStripping() }
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            color = Color(0xFFFF8A80),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { topFrac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = playerAccent,
                            trackColor = skin.foreground.copy(alpha = 0.14f)
                        )
                    }
                }
                val activeUpscale by vm.songUpscaleState.collectAsState()
                (activeUpscale as? MainViewModel.SongUpscaleState.Upscaling)?.let { up ->
                    val upFrac = (up.percent.coerceIn(0, 100)) / 100f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Upscaling 24-bit FLAC \u00B7 ${up.percent}%",
                                color = skin.foreground.copy(alpha = 0.86f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (up.estimatedRemainingSeconds > 0) "~${up.estimatedRemainingSeconds}s remaining" else "Processing...",
                                    color = playerAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFFFF5252).copy(alpha = 0.22f))
                                        .border(1.dp, Color(0xFFFF8A80).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                        .clickable { vm.cancelSongUpscale() }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Cancel",
                                        color = Color(0xFFFF8A80),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { upFrac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = playerAccent,
                            trackColor = skin.foreground.copy(alpha = 0.14f)
                        )
                    }
                }
                val activePlUpscale by vm.playlistUpscaleState.collectAsState()
                (activePlUpscale as? MainViewModel.PlaylistUpscaleState.Upscaling)?.let { plUp ->
                    val plFrac = (plUp.percent.coerceIn(0, 100)) / 100f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FLAC (${plUp.currentIndex}/${plUp.totalCount}) \u00B7 ${plUp.currentTitle} \u00B7 ${plUp.percent}%",
                                color = skin.foreground.copy(alpha = 0.86f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (plUp.estimatedRemainingSeconds > 0) "~${plUp.estimatedRemainingSeconds}s" else "Processing...",
                                    color = playerAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFFFF5252).copy(alpha = 0.22f))
                                        .border(1.dp, Color(0xFFFF8A80).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                        .clickable { vm.cancelPlaylistUpscale() }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Cancel", color = Color(0xFFFF8A80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { plFrac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = playerAccent,
                            trackColor = skin.foreground.copy(alpha = 0.14f)
                        )
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = if (compactPhone) 4.dp else 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (state.playerOverlayTab) {
                        OverlayTab.LYRICS -> SyncedLyricsOverlay(
                            song = song,
                            positionMs = posState.positionMs,
                            onSeek = { timeMs ->
                                if (state.currentDurationMs > 0L) vm.seekTo((timeMs.toFloat() / state.currentDurationMs).coerceIn(0f, 1f))
                            },
                            accent = playerAccent,
                            vm = vm
                        )
                        OverlayTab.QUEUE -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Up Next Queue", color = skin.foreground, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                        Text(
                                            when (state.shuffleMode) {
                                                ShuffleModeState.OFF -> "Order: Original"
                                                ShuffleModeState.SHUFFLE -> "Order: Shuffled"
                                                ShuffleModeState.SMART_SHUFFLE -> "Smart Shuffle \u00B7 Mix-ins active"
                                            },
                                            color = if (state.shuffleMode == ShuffleModeState.SMART_SHUFFLE) playerAccent else skin.mutedForeground,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (state.shuffleMode != ShuffleModeState.OFF) playerAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                                                .border(
                                                    1.dp,
                                                    if (state.shuffleMode == ShuffleModeState.SMART_SHUFFLE) playerAccent else Color.White.copy(alpha = 0.14f),
                                                    RoundedCornerShape(999.dp)
                                                )
                                                .clickable { vm.cycleShuffleMode() }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Icon(
                                                    imageVector = if (state.shuffleMode == ShuffleModeState.SMART_SHUFFLE) Icons.Rounded.AutoAwesome else Icons.Default.Shuffle,
                                                    contentDescription = "Cycle Shuffle Mode",
                                                    tint = if (state.shuffleMode != ShuffleModeState.OFF) playerAccent else skin.foreground,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = when (state.shuffleMode) {
                                                        ShuffleModeState.OFF -> "Shuffle"
                                                        ShuffleModeState.SHUFFLE -> "On"
                                                        ShuffleModeState.SMART_SHUFFLE -> "Smart"
                                                    },
                                                    color = if (state.shuffleMode != ShuffleModeState.OFF) playerAccent else skin.foreground,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 6.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Autoplay (Endless Queue)", color = skin.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Automatically append 10 matching tracks near queue end", color = skin.mutedForeground, fontSize = 11.sp)
                                    }
                                    Switch(
                                        checked = state.autoQueueEnabled,
                                        onCheckedChange = vm::setAutoQueueEnabled
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    itemsIndexed(
                                        state.playlist,
                                        key = { index, item -> "queue_${item.videoId.ifBlank { item.id }}_$index" },
                                        contentType = { _, _ -> "queue_song" }
                                    ) { idx, item ->
                                        val isSuggested = discoveryKey(item) in state.smartShuffleInjectedIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (idx == state.currentIndex) skin.foreground.copy(0.14f) else Color.Transparent)
                                                .clickable { vm.loadTrack(idx, autoPlay = true) }
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = item.coverUrl,
                                                contentDescription = null,
                                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(item.title, color = skin.foreground, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(item.artist, color = skin.mutedForeground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            if (isSuggested) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(playerAccent.copy(alpha = 0.2f))
                                                        .border(1.dp, playerAccent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text("Suggested", color = playerAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> if (state.videoMode) {
                            Spacer(modifier = Modifier.fillMaxSize())
                        } else {
                            var doubleTapIndicator by remember(song.id) { mutableStateOf<String?>(null) }
                            var codecExpanded by remember(song.id) { mutableStateOf(false) }
                            LaunchedEffect(doubleTapIndicator) {
                                if (doubleTapIndicator != null) {
                                    delay(650L)
                                    doubleTapIndicator = null
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier.pointerInput(song.id) {
                                        detectTapGestures(
                                            onTap = {
                                                if (!song.id.startsWith("radio:")) {
                                                    vm.toggleVideoMode()
                                                }
                                            },
                                            onDoubleTap = { offset ->
                                                if (offset.x < size.width / 2f) {
                                                    vm.seekByMs(-10_000L)
                                                    doubleTapIndicator = "-10s"
                                                } else {
                                                    vm.seekByMs(10_000L)
                                                    doubleTapIndicator = "+10s"
                                                }
                                            }
                                        )
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (playerStyle.layoutStyle) {
                                        1 -> {
                                            Box(Modifier.fillMaxWidth().height(artworkSizeDp.dp * 0.82f).clip(RoundedCornerShape(24.dp))) {
                                                PlayerArtworkContent(song, vm, state.videoMode, playerStyle, Modifier.fillMaxSize())
                                                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))).padding(14.dp)) {
                                                    Text("IMMERSIVE MIX", color = playerAccent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                                                    Text(song.title, color = skin.foreground, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                        2 -> {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                PlayerSignalBars(playerAccent, song.id.hashCode(), 26.dp)
                                                Spacer(Modifier.height(10.dp))
                                                PlayerArtworkContent(song, vm, state.videoMode, playerStyle, Modifier.size((artworkSizeDp * 0.72f).dp))
                                                Spacer(Modifier.height(10.dp))
                                                PlayerSignalBars(playerAccent, song.artist.hashCode(), 18.dp)
                                            }
                                        }
                                        3 -> {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                                PlayerArtworkContent(song, vm, state.videoMode, playerStyle, Modifier.size(146.dp))
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("SIDE A \u00B7 NOW PLAYING", color = playerAccent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                                    Text(song.title, color = skin.foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                    Text(song.artist, color = skin.foreground.copy(alpha = 0.64f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    PlayerSignalBars(playerAccent, song.id.hashCode(), 28.dp)
                                                }
                                            }
                                        }
                                        4 -> {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                PlayerSignalBars(playerAccent, song.artist.hashCode(), 42.dp)
                                                Spacer(Modifier.height(8.dp))
                                                PlayerArtworkContent(song, vm, state.videoMode, playerStyle, Modifier.fillMaxWidth(0.88f).height((artworkSizeDp * 0.72f).dp))
                                            }
                                        }
                                        5 -> {
                                            Box(contentAlignment = Alignment.Center) {
                                                PlayerSignalBars(playerAccent.copy(alpha = 0.65f), song.title.hashCode(), artworkSizeDp.dp)
                                                PlayerArtworkContent(song, vm, state.videoMode, playerStyle, Modifier.size((artworkSizeDp * 0.68f).dp))
                                            }
                                        }
                                        else -> Crossfade(
                                            targetState = song.id,
                                            animationSpec = tween(220),
                                            label = "artworkCrossfade"
                                        ) { _ ->
                                            PlayerArtworkContent(song, vm, state.videoMode, playerStyle, Modifier.size(artworkSizeDp.dp))
                                        }
                                    }

                                    doubleTapIndicator?.let { badge ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .border(1.dp, playerAccent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                                                .padding(horizontal = 18.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = badge,
                                                color = Color.White,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                if (custom["showCodecLabels"] != false) {
                                    val codecLabel = state.activeCodecBadge.ifBlank { song.codecInfo }
                                    if (codecLabel.isNotBlank()) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                                                    .clickable { codecExpanded = !codecExpanded }
                                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = codecLabel,
                                                    color = skin.foreground.copy(alpha = 0.85f),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                                )
                                            }
                                            if (codecExpanded && state.activeCodecDetail.isNotBlank()) {
                                                Text(
                                                    text = state.activeCodecDetail,
                                                    color = skin.foreground.copy(alpha = 0.64f),
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.padding(top = 4.dp),
                                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (skin.layoutFamily == 0) {
                                val glassShape = RoundedCornerShape(30.dp)
                                Modifier
                                    .clip(glassShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                skin.foreground.copy(alpha = 0.22f),
                                                playerAccent.copy(alpha = 0.12f),
                                                skin.foreground.copy(alpha = 0.055f)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Brush.verticalGradient(
                                            listOf(
                                                skin.foreground.copy(alpha = 0.76f),
                                                playerAccent.copy(alpha = 0.36f),
                                                skin.foreground.copy(alpha = 0.11f)
                                            )
                                        ),
                                        glassShape
                                    )
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            } else Modifier
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = song.title,
                                color = skin.foreground,
                                fontSize = if (compactPhone) 20.sp else 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { showTrackCreditsSheet = true }
                            )
                            if (custom["showArtistNames"] != false) {
                                Text(
                                    text = song.artist,
                                    color = skin.foreground.copy(alpha = 0.72f),
                                    fontSize = if (compactPhone) 13.sp else 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable {
                                        if (creditedArtists.size == 1) {
                                            vm.setFullScreenPlayer(false)
                                            vm.openArtistByName(creditedArtists.first())
                                        } else {
                                            showTrackCreditsSheet = true
                                        }
                                    }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SingSplitPillButton(
                                singOn = isKaraokeEnabled,
                                engineState = singEngineState,
                                separationProgress = singSeparationProgress,
                                accent = playerAccent,
                                foreground = skin.foreground,
                                onOpenSingMenu = {
                                    vm.setFullScreenPlayer(false)
                                    vm.setScreen(ScreenNav.SING)
                                },
                                onToggleSingMode = { vm.toggleKaraoke() }
                            )
                            val isFav = state.favoriteIds.contains(song.id)
                            IconButton(
                                onClick = { vm.toggleFavorite(song.id) },
                                modifier = Modifier.size(48.dp).prismPressScale().clip(CircleShape).background(skin.foreground.copy(alpha = 0.12f))
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFav) Color(0xFFFF4081) else skin.foreground,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            SongOverflowMenuButton(song = song, vm = vm)
                        }
                    }

                    if (state.playerOverlayTab == OverlayTab.NONE && !song.id.startsWith("radio:")) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CurrentSyncedLyricLine(
                            song = song,
                            positionMs = posState.positionMs,
                            accent = playerAccent,
                            onOpenLyrics = { vm.togglePlayerOverlayTab(OverlayTab.LYRICS) }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FullScreenPlayerTransportSection(
                        state = state,
                        song = song,
                        skin = skin,
                        playerAccent = playerAccent,
                        playerStyle = playerStyle,
                        custom = custom,
                        compactPhone = compactPhone,
                        isSeeking = isSeeking,
                        seekProgress = seekProgress,
                        remainingMs = remainingMs,
                        onSeekProgressChange = {
                            seekProgress = it
                            isSeeking = true
                        },
                        onSeekFinished = {
                            vm.seekTo(seekProgress)
                            isSeeking = false
                        },
                        onOpenPlaybackTools = { showPlaybackTools = true },
                        onOpenAudioLab = { showAudioLabSheet = true },
                        vm = vm
                    )
                }
            }
            }
        }
    }
    if (showPlaybackTools) {
        PlaybackToolsSheet(state = state, vm = vm, onDismiss = { showPlaybackTools = false })
    }
    if (showAudioLabSheet) {
        AudioLabBottomSheet(vm = vm, accent = playerAccent, onDismiss = { showAudioLabSheet = false })
    }
    if (showTrackCreditsSheet) {
        TrackCreditsBottomSheet(
            song = song,
            artists = creditedArtists,
            accent = playerAccent,
            skin = skin,
            onOpenArtist = { artistName ->
                showTrackCreditsSheet = false
                vm.setFullScreenPlayer(false)
                vm.openArtistByName(artistName)
            },
            onDismiss = { showTrackCreditsSheet = false }
        )
    }
}

private fun splitCreditedArtists(raw: String): List<String> =
    raw.split(Regex("""\s*(?:,|&|\bfeat\.?|\bft\.?|\bwith\b|\bx\b)\s*""", RegexOption.IGNORE_CASE))
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackCreditsBottomSheet(
    song: SongItemClean,
    artists: List<String>,
    accent: Color,
    skin: SkinTheme,
    onOpenArtist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showCreditsDetail by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = skin.panel,
        contentColor = skin.foreground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AsyncImage(
                    model = song.coverUrl,
                    contentDescription = song.title,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = skin.foreground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            song.album.takeIf { it.isNotBlank() } ?: "Single",
                            formatMillis(song.durationMs).takeIf { song.durationMs > 0L }
                        ).joinToString(" \u00B7 "),
                        color = skin.mutedForeground,
                        fontSize = 12.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = skin.foreground.copy(alpha = 0.1f))

            Text(
                text = "Credited Artists",
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )

            artists.forEachIndexed { index, artistName ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(skin.foreground.copy(alpha = 0.06f))
                        .clickable { onOpenArtist(artistName) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = artistName.firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                            color = accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artistName,
                            color = skin.foreground,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (index == 0) "Primary Artist \u00B7 Open Artist" else "Featured \u00B7 Open Artist",
                            color = skin.mutedForeground,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Open Artist",
                        tint = skin.mutedForeground
                    )
                }
            }

            if (showCreditsDetail) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(skin.foreground.copy(alpha = 0.05f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Song Credits \u00B7 Audio Info",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = song.codecInfo.ifBlank { "Adaptive Stream \u00B7 YouTube Music" },
                        color = skin.foreground,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Artists: ${artists.joinToString(", ")}",
                        color = skin.mutedForeground,
                        fontSize = 12.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showCreditsDetail = !showCreditsDetail },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (showCreditsDetail) "Hide Credits" else "View Song Credits", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        val shareText = "${song.title} \u00B7 ${song.artist}" +
                            (song.videoId.takeIf { it.isNotBlank() }?.let { "\nhttps://music.youtube.com/watch?v=$it" } ?: "")
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Track"))
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Share Track", fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpotifyLinkImportSheet(
    syncProgress: SpotifySyncProgress,
    lastImportedPlaylistId: String?,
    accent: Color,
    skin: SkinTheme,
    onImportLink: (String) -> Unit,
    onImportZip: () -> Unit,
    onSyncAccount: () -> Unit,
    onCancel: () -> Unit,
    onPlayImported: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var linkInput by remember {
        val clip = clipboard.getText()?.text?.trim().orEmpty()
        mutableStateOf(if (com.example.kilo.spotify.SpotifyLinkImporter.isSpotifyLink(clip)) clip else "")
    }

    val context = LocalContext.current
    var showCreditsDetail by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = skin.panel,
        contentColor = skin.foreground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, tint = SpotifyColors.GREEN)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Import from Spotify",
                        color = skin.foreground,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Paste a playlist, album, or track link \u00B7 No login needed",
                        color = skin.mutedForeground,
                        fontSize = 12.sp
                    )
                }
            }

            OutlinedTextField(
                value = linkInput,
                onValueChange = { linkInput = it },
                singleLine = true,
                placeholder = { Text("https://open.spotify.com/playlist/...") },
                trailingIcon = {
                    TextButton(onClick = {
                        clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let { linkInput = it }
                    }) {
                        Text("Paste", color = SpotifyColors.GREEN, fontWeight = FontWeight.Bold)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onImportLink(linkInput) },
                enabled = linkInput.isNotBlank() && !syncProgress.isSyncing,
                colors = ButtonDefaults.buttonColors(containerColor = SpotifyColors.GREEN, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Import Link", fontWeight = FontWeight.ExtraBold)
            }

            if (syncProgress.isSyncing) {
                val frac = if (syncProgress.totalCount > 0) {
                    (syncProgress.matchedCount.toFloat() / syncProgress.totalCount.toFloat()).coerceIn(0f, 1f)
                } else 0.1f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(skin.foreground.copy(alpha = 0.06f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = syncProgress.currentLabel.ifBlank { "Matching tracks\u2026" },
                            color = skin.foreground,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (syncProgress.totalCount > 0) {
                            Text(
                                text = "${syncProgress.matchedCount} / ${syncProgress.totalCount} tracks",
                                color = SpotifyColors.GREEN,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                        color = SpotifyColors.GREEN,
                        trackColor = skin.foreground.copy(alpha = 0.12f)
                    )
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Cancel", color = Color(0xFFFF8A80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (lastImportedPlaylistId != null) {
                Button(
                    onClick = { onPlayImported(lastImportedPlaylistId) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play Imported Playlist", fontWeight = FontWeight.ExtraBold)
                }
            }

            HorizontalDivider(color = skin.foreground.copy(alpha = 0.08f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onImportZip,
                    enabled = !syncProgress.isSyncing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Data ZIP", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onSyncAccount,
                    enabled = !syncProgress.isSyncing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Sync Account", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ColumnScope.FullScreenPlayerTransportSection(
    state: AppStateModel,
    song: SongItemClean,
    skin: SkinTheme,
    playerAccent: Color,
    playerStyle: PlayerStylePreset,
    custom: Map<String, Boolean>,
    compactPhone: Boolean,
    isSeeking: Boolean,
    seekProgress: Float,
    remainingMs: Long,
    onSeekProgressChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onOpenPlaybackTools: () -> Unit,
    onOpenAudioLab: () -> Unit = {},
    vm: MainViewModel
) {
    val posState by vm.playbackPosition.collectAsState()
    val sliderProgress by remember(posState.progress, isSeeking, seekProgress) {
        derivedStateOf { if (isSeeking) seekProgress else posState.progress.coerceIn(0f, 1f) }
    }
    Slider(
        value = sliderProgress,
        onValueChange = onSeekProgressChange,
        onValueChangeFinished = onSeekFinished,
        colors = SliderDefaults.colors(
            thumbColor = playerAccent,
            activeTrackColor = playerAccent,
            inactiveTrackColor = playerAccent.copy(alpha = 0.26f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(if (custom["showWaveform"] == true || compactPhone) 38.dp else 28.dp)
            .clip(primaryCardShape(skin))
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            formatMillis(posState.positionMs),
            color = skin.foreground.copy(alpha = 0.72f),
            fontSize = 12.sp,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
        val speedText = if (state.playbackSpeed % 1f == 0f) state.playbackSpeed.toInt().toString() else state.playbackSpeed.toString().trimEnd('0').trimEnd('.')
        Text(
            text = "${state.activeSong.codecInfo.substringBefore(" \u00B7 ")} \u00B7 ${speedText}x",
            color = playerAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "-${formatMillis(remainingMs)}",
            color = skin.foreground.copy(alpha = 0.72f),
            fontSize = 12.sp,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }

    Spacer(modifier = Modifier.height(if (compactPhone) 8.dp else 14.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { vm.prevTrack() }, modifier = Modifier.size(52.dp).prismPressScale()) {
            Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous track", tint = skin.foreground, modifier = Modifier.size(if (compactPhone) 34.dp else 40.dp))
        }

        IconButton(
            onClick = { vm.togglePlay() },
            modifier = Modifier
                .size(if (custom["largeTransportControls"] == true) 78.dp else 68.dp)
                .prismPressScale()
                .clip(playerControlShape(playerStyle))
                .background(
                    Brush.linearGradient(
                        if (skin.layoutFamily == 0) {
                            listOf(skin.foreground.copy(alpha = 0.96f), playerAccent, playerAccent.copy(alpha = 0.80f))
                        } else {
                            listOf(playerAccent, playerAccent.copy(alpha = 0.86f))
                        }
                    )
                )
                .border(
                    1.dp,
                    skin.foreground.copy(alpha = if (skin.layoutFamily == 0) 0.72f else 0.22f),
                    playerControlShape(playerStyle)
                )
        ) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = "Play/Pause",
                tint = Color.Black,
                modifier = Modifier.size(if (custom["largeTransportControls"] == true) 44.dp else 38.dp)
            )
        }

        IconButton(onClick = { vm.nextTrack() }, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Filled.SkipNext, contentDescription = "Next track", tint = skin.foreground, modifier = Modifier.size(if (compactPhone) 34.dp else 40.dp))
        }
    }

    Spacer(modifier = Modifier.height(if (compactPhone) 4.dp else 10.dp))

    // Row 1: Clean quick-access feature pills (Audio Lab & Best Part)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(playerAccent.copy(alpha = 0.16f))
                .border(1.dp, playerAccent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                .clickable(onClick = onOpenAudioLab)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = playerAccent, modifier = Modifier.size(14.dp))
            Text(
                text = "Audio Lab",
                color = playerAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(skin.foreground.copy(alpha = 0.08f))
                .border(1.dp, skin.foreground.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                .clickable(onClick = vm::jumpToBestPart)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Rounded.Bolt, contentDescription = "Skip to Best Part", tint = playerAccent, modifier = Modifier.size(14.dp))
            Text(
                text = "Best Part",
                color = skin.foreground,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    Spacer(modifier = Modifier.height(4.dp))

    // Row 2: Evenly spaced core player actions
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onOpenPlaybackTools) {
            Icon(Icons.Filled.Tune, contentDescription = "Playback settings", tint = skin.foreground.copy(alpha = 0.85f))
        }
        IconButton(onClick = vm::openAndroidAuto) {
            Icon(Icons.Default.DirectionsCar, contentDescription = "Android Auto", tint = skin.foreground.copy(alpha = 0.85f))
        }
        IconButton(onClick = vm::toggleVideoMode) {
            Icon(
                imageVector = Icons.Outlined.VideoLibrary,
                contentDescription = "Live Art",
                tint = if (state.videoMode) playerAccent else skin.foreground.copy(0.6f)
            )
        }
        IconButton(
            onClick = { vm.togglePlayerOverlayTab(OverlayTab.LYRICS) },
            enabled = !song.id.startsWith("radio:"),
            modifier = Modifier.size(42.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Subtitles,
                contentDescription = "Lyrics",
                tint = if (state.playerOverlayTab == OverlayTab.LYRICS) playerAccent else skin.foreground.copy(0.6f)
            )
        }
        IconButton(onClick = vm::cycleShuffleMode) {
            Icon(
                imageVector = if (state.shuffleMode == ShuffleModeState.SMART_SHUFFLE) Icons.Rounded.AutoAwesome else Icons.Default.Shuffle,
                contentDescription = "Cycle Shuffle Mode",
                tint = if (state.shuffleMode != ShuffleModeState.OFF) playerAccent else skin.foreground.copy(0.6f)
            )
        }
        if (custom["showQueueIndicator"] != false) {
            IconButton(onClick = { vm.togglePlayerOverlayTab(OverlayTab.QUEUE) }) {
                Icon(
                    imageVector = Icons.Filled.FormatListBulleted,
                    contentDescription = "Queue",
                    tint = if (state.playerOverlayTab == OverlayTab.QUEUE) playerAccent else skin.foreground.copy(0.6f)
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(if (compactPhone) 0.dp else 4.dp))
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (state.outputVolume <= 0.01f) Icons.Default.VolumeOff else Icons.Default.VolumeDown,
            contentDescription = "Volume",
            tint = skin.foreground.copy(alpha = 0.78f),
            modifier = Modifier.size(22.dp)
        )
        Slider(
            value = state.outputVolume,
            onValueChange = vm::setOutputVolume,
            onValueChangeFinished = vm::persistOutputVolume,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = playerAccent,
                activeTrackColor = playerAccent,
                inactiveTrackColor = skin.foreground.copy(alpha = 0.26f)
            ),
            modifier = Modifier.weight(1f).height(38.dp)
        )
        Icon(
            imageVector = Icons.Default.VolumeUp,
            contentDescription = "Maximum volume",
            tint = skin.foreground.copy(alpha = 0.78f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun PlaybackToolsSheet(state: AppStateModel, vm: MainViewModel, onDismiss: () -> Unit) {
    val accent = state.activeSkin.highlight
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedSpeed by remember(state.playbackSpeed) { mutableFloatStateOf(state.playbackSpeed) }
    var timerNowMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.sleepTimerEndsAtMs) {
        while (state.sleepTimerEndsAtMs != null) {
            timerNowMs = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }
    val timerRemainingMs = state.sleepTimerEndsAtMs?.let { (it - timerNowMs).coerceAtLeast(0L) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LocalSunpopPalette.current.elevated,
        contentColor = Color.White
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Playback tools", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text("These controls apply to the current shared player.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Playback speed", modifier = Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${selectedSpeed}×", color = accent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
            Slider(
                value = selectedSpeed,
                onValueChange = { selectedSpeed = it },
                onValueChangeFinished = { vm.setPlaybackSpeed(selectedSpeed) },
                valueRange = 0.5f..2f,
                steps = 5,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0.5×", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                Text("1× is normal", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                Text("2×", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
            }

            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Skip silence", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Skip quiet gaps in supported audio.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                }
                Switch(checked = state.skipSilenceEnabled, onCheckedChange = vm::setSkipSilenceEnabled)
            }

            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Repeat this track", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Keep the current song on repeat. Turn off to continue through the queue.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                }
                Switch(checked = state.repeatCurrentTrack, onCheckedChange = vm::setRepeatCurrentTrack)
            }

            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("DJ mode", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Uses cached track analysis with KILO's existing AutoMix transitions. Live analysis is temporarily unavailable.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                }
                Switch(checked = state.djModeEnabled, onCheckedChange = vm::setDjModeEnabled)
            }

            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
            Text("Sleep timer", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                when {
                    state.sleepTimerTrackId != null -> "Playback will pause after this track finishes."
                    timerRemainingMs != null -> "Playback will pause in ${formatMillis(timerRemainingMs)}."
                    else -> "Choose when playback should pause."
                },
                color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(15, 30, 45, 60).forEach { minutes ->
                    TextButton(onClick = { vm.setSleepTimer(minutes) }) { Text("${minutes}m", color = accent) }
                }
            }
            OutlinedButton(
                onClick = { vm.setSleepTimerAfterCurrentTrack() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.activeSong.id.isBlank()
            ) { Text("After this track", color = LocalSunpopPalette.current.ink) }
            if (state.sleepTimerMinutes != null || state.sleepTimerTrackId != null) {
                TextButton(onClick = vm::cancelSleepTimer, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancel timer", color = accent)
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
fun BitChordBottomNavPill(state: AppStateModel, vm: MainViewModel) {
    val p = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val isEdge = state.bottomDockStyle == "EDGE"
    val navShape = if (isEdge) RoundedCornerShape(0.dp) else RoundedCornerShape(28.dp)
    val selectedTab = TabNavigation.getParentTab(state.currentScreen)
    val tourRegistry = LocalTourAnchorRegistry.current
    val adaptive = LocalAdaptiveLayoutProfile.current
    val narrowBarPhone = (adaptive?.window?.widthDp ?: LocalConfiguration.current.screenWidthDp) < 380
    val useShadow = !isEdge && p.config.shadowStyle != com.example.kilo.ui.sunpop.ShadowStyle.FLAT

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(
                when {
                    state.showTabLabels -> if (narrowBarPhone) 58.dp else 66.dp
                    else -> if (narrowBarPhone) 50.dp else 56.dp
                }
            )
            .registerTourTarget(tourRegistry, TourTargetKey.BOTTOM_DOCK)
            .then(
                if (useShadow) Modifier.shadow(14.dp, navShape, ambientColor = p.floorShadow, spotColor = p.floorShadow)
                else Modifier
            )
            .clip(navShape)
            .background(p.spec.cardColor.copy(alpha = p.spec.dockAlpha))
            .border(
                width = if (isEdge) 0.dp else 1.5.dp,
                brush = Brush.verticalGradient(listOf(p.rimTop, p.rimBottom)),
                shape = navShape
            )
            .padding(if (narrowBarPhone) 4.dp else 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MainTab.entries.forEachIndexed { tabIndex, tab ->
            val selected = selectedTab == tab
            val icon = if (selected) tab.icon else tab.outlinedIcon
            val tabTargetKey = when (tabIndex) {
                0 -> TourTargetKey.TAB_HOME
                1 -> TourTargetKey.TAB_EXPLORE
                2 -> TourTargetKey.TAB_LIBRARY
                else -> TourTargetKey.TAB_YOU
            }
            val tabShape = RoundedCornerShape(22.dp)
            val activeTint = p.dockBar

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .kiloPressScale(pressedScale = 0.92f)
                    .registerTourTarget(tourRegistry, tabTargetKey)
                    .then(
                        if (selected) Modifier
                            .shadow(5.dp, tabShape, ambientColor = p.dockActive.copy(alpha = 0.6f))
                            .clip(tabShape)
                            .background(p.dockActive)
                            .border(1.dp, p.dockBar.copy(alpha = 0.25f), tabShape)
                        else Modifier.clip(tabShape)
                    )
                    .clickable { vm.setScreen(tab.screenNav) },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        icon,
                        contentDescription = tab.label,
                        tint = if (selected) activeTint else p.mutedInk,
                        modifier = Modifier.size(if (narrowBarPhone) 20.dp else 22.dp)
                    )
                    if (state.showTabLabels) {
                        Spacer(modifier = Modifier.height(if (narrowBarPhone) 1.dp else 2.dp))
                        Text(
                            text = tab.label,
                            color = if (selected) p.dockBar else p.mutedInk,
                            fontSize = if (narrowBarPhone) 10.sp else 11.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BitChordNavigationRail(
    state: AppStateModel,
    vm: MainViewModel,
    modifier: Modifier = Modifier
) {
    val p = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val navShape = RoundedCornerShape(26.dp)
    val selectedTab = TabNavigation.getParentTab(state.currentScreen)

    Column(
        modifier = modifier
            .width(76.dp)
            .shadow(12.dp, navShape, ambientColor = p.floorShadow, spotColor = p.floorShadow)
            .clip(navShape)
            .background(p.glassFill)
            .border(1.5.dp, Brush.verticalGradient(listOf(p.rimTop, p.rimBottom)), navShape)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MainTab.entries.forEachIndexed { idx, tab ->
            val selected = selectedTab == tab
            val icon = if (selected) tab.icon else tab.outlinedIcon
            val activeTint = when (idx) {
                0 -> p.ctaFill
                1 -> p.accentSecondary
                2 -> p.accentPrimary
                else -> p.accentTertiary
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) activeTint.copy(alpha = if (p.isDark) 0.28f else 0.16f) else Color.Transparent)
                    .clickable { vm.setScreen(tab.screenNav) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = if (selected) activeTint else p.mutedInk,
                    modifier = Modifier.size(22.dp)
                )
                if (state.showTabLabels) {
                    Text(
                        text = tab.label,
                        color = if (selected) p.ink else p.mutedInk,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonalizedHomeScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    var showTripBuilder by remember { mutableStateOf(false) }
    var tripMood by remember { mutableStateOf("Road Trip") }
    var tripHours by remember { mutableIntStateOf(1) }
    var tripPlaylistName by remember { mutableStateOf("Road Mix #1") }
    val recentSongs = remember(state.activeSong.id, state.playlist.size) {
        val queue = state.playlist
        val currentQueue = if (queue.isNotEmpty()) queue.drop(state.currentIndex.coerceIn(0, queue.lastIndex)) + queue.take(state.currentIndex.coerceAtLeast(0)) else emptyList()
        (currentQueue + SessionStore.recentSongs())
            .filterNot { it.id.startsWith("karaoke_rec_") || it.album.equals("Karaoke Recording", ignoreCase = true) }
            .distinctBy { it.id }.take(12)
    }
    val quickSongs = remember(state.quickPicks, state.homeShelves) {
        (state.quickPicks + state.homeShelves.filter { it.title.contains("quick", true) }.flatMap { it.songs })
            .distinctBy { it.id }.filter { it.videoId.isNotBlank() || it.isDownloaded }.take(12)
    }
    val madeForYouSongs = remember(state.homeShelves, state.quickPicks) {
        state.homeShelves.filterNot {
            it.title.contains("quick", true) || it.title.contains("mood", true) ||
                it.title.endsWith(" mix", true) || it.title.startsWith("For your ", true)
        }
            .flatMap { it.songs }.distinctBy { it.id }
            .filter { it.videoId.isNotBlank() || it.isDownloaded }.take(12)
    }
    val discoverySongs = remember(state.companionSongs, state.homeShelves) {
        (state.homeShelves.filter { shelf ->
            listOf("discover", "hidden", "new", "rising", "artist").any { shelf.title.contains(it, true) }
        }.flatMap { it.songs } + state.companionSongs)
            .distinctBy { it.id }.filter { it.videoId.isNotBlank() || it.isDownloaded }.take(12)
    }
    val trendingSongs = remember(state.homeShelves) {
        state.homeShelves.filter { shelf ->
            listOf("trend", "popular", "viral", "chart").any { shelf.title.contains(it, true) }
        }.flatMap { it.songs }.distinctBy { it.id }.take(12)
    }
    val followedArtists = state.listenerProfile.followedArtists.toList().take(12)
    val newReleaseSongs = remember(state.homeShelves, state.notRecommendedIds) {
        state.homeShelves.asSequence()
            .filter { shelf -> listOf("new", "release", "fresh").any { shelf.title.contains(it, true) } }
            .flatMap { it.songs.asSequence() }
            .filter { it.videoId.isNotBlank() || it.isDownloaded }
            .filterNot { it.id in state.notRecommendedIds }
            .distinctBy { it.id }
            .take(12)
            .toList()
    }
    val featuredRelease = newReleaseSongs.firstOrNull { song ->
        followedArtists.any { it.equals(song.artist, ignoreCase = true) }
    } ?: newReleaseSongs.firstOrNull()

    val sections = state.homeFeedSections
    var showSunpopLayoutEditor by remember { mutableStateOf(false) }
    var showSunpopHomeAudioLab by remember { mutableStateOf(false) }
    val sunpopPalette = com.example.kilo.ui.sunpop.LocalSunpopPalette.current

    if (showSunpopLayoutEditor) {
        com.example.kilo.ui.sunpop.HomeLayoutEditorSheet(
            palette = sunpopPalette,
            onDismiss = { showSunpopLayoutEditor = false }
        )
    }
    if (showSunpopHomeAudioLab) {
        com.example.kilo.ui.components.AudioLabBottomSheet(
            vm = vm,
            accent = sunpopPalette.ctaFill,
            onDismiss = { showSunpopHomeAudioLab = false }
        )
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshingHome,
        onRefresh = { vm.refreshHomeFeed(forceRotate = true) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
        item(key = "sunpop_home_showcase") {
            val sparkSettings by com.example.kilo.discovery.spark.SparkDiscoveryEngine.settings.collectAsState()
            val sparkFeedCtx = LocalContext.current
            val sparkQueue = remember(quickSongs, madeForYouSongs, recentSongs, state.downloadedSongs, sparkSettings) {
                com.example.kilo.discovery.spark.SparkDiscoveryEngine.buildDiscoveryQueue(
                    activeAnchors = quickSongs,
                    forgottenGems = state.downloadedSongs,
                    charts = madeForYouSongs,
                    adjacentPool = recentSongs,
                    recentPlayedIds = emptySet(),
                    playedArtists = recentSongs.mapTo(mutableSetOf()) { it.artist.substringBefore(",").trim() },
                    limit = 20,
                    context = sparkFeedCtx
                )
            }
            val sparkFeedSongs = remember(sparkQueue, quickSongs, madeForYouSongs) {
                sparkQueue.map { it.song }.ifEmpty { (quickSongs + madeForYouSongs).distinctBy { it.id } }
            }
            com.example.kilo.ui.sunpop.SunpopHomeShowcase(
                activeSong = state.activeSong,
                recentSongs = recentSongs,
                mixSongs = sparkFeedSongs,
                greetingLabel = "${timeOfDayGreeting(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))}, ${state.displayName.trim().ifBlank { "Listener" }}",
                palette = sunpopPalette,
                onPlaySong = { s ->
                    val list = (sparkFeedSongs + recentSongs).distinctBy { it.id }
                    vm.playSongFromShelf(s, list.ifEmpty { listOf(s) }, "sunpop_spark_feed")
                },
                onPlayHero = { vm.togglePlay() },
                onOpenLayoutEditor = { showSunpopLayoutEditor = true },
                onOpenAudioLab = { showSunpopHomeAudioLab = true },
                onSearchClick = { vm.setScreen(ScreenNav.SEARCH) },
                onRefreshClick = { vm.refreshHomeFeed(forceRotate = true) },
                onMoodClick = { mood -> vm.setDiscoveryMood(mood) }
            )
        }
        item(key = "home_upscale_progress_banner") {
            val homeUpscale by vm.songUpscaleState.collectAsState()
            (homeUpscale as? MainViewModel.SongUpscaleState.Upscaling)?.let { up ->
                val upFrac = (up.percent.coerceIn(0, 100)) / 100f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(primaryPanelColor(skin).copy(alpha = 0.85f))
                        .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Upscaling ${up.title} \u00B7 ${up.percent}%",
                            color = skin.foreground,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (up.estimatedRemainingSeconds > 0) "~${up.estimatedRemainingSeconds}s remaining" else "Processing...",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xFFFF5252).copy(alpha = 0.22f))
                                    .border(1.dp, Color(0xFFFF8A80).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable { vm.cancelSongUpscale() }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Cancel", color = Color(0xFFFF8A80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { upFrac },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = skin.foreground.copy(alpha = 0.14f)
                    )
                }
            }
            val homePlaylistUpscale by vm.playlistUpscaleState.collectAsState()
            (homePlaylistUpscale as? MainViewModel.PlaylistUpscaleState.Upscaling)?.let { plUp ->
                val plFrac = (plUp.percent.coerceIn(0, 100)) / 100f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(primaryPanelColor(skin).copy(alpha = 0.85f))
                        .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto Preload (${plUp.currentIndex}/${plUp.totalCount}) \u00B7 ${plUp.currentTitle} \u00B7 ${plUp.percent}%",
                            color = skin.foreground,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (plUp.estimatedRemainingSeconds > 0) "~${plUp.estimatedRemainingSeconds}s remaining" else "Processing...",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xFFFF5252).copy(alpha = 0.22f))
                                    .border(1.dp, Color(0xFFFF8A80).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable { vm.cancelPlaylistUpscale() }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Cancel", color = Color(0xFFFF8A80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { plFrac },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = skin.foreground.copy(alpha = 0.14f)
                    )
                }
            }
        }
        item(key = "home_discovery_options_top") {
            HomeSectionHeading("Quick actions", "Your discovery tools, one tap away", accent)
            DiscoveryOptionsStrip(
                skin = skin,
                accent = accent,
                onPlaylistRadio = vm::startPlaylistRadio,
                onRediscover = { state.rediscoverPicks.firstOrNull()?.let { vm.playRediscoverPick(it.id) } },
                onTasteMerge = vm::startTasteMerge,
                onMusicCircle = vm::startMusicCircle,
                onJam = vm::startLocalJam
            )
        }
        // 1. Quick Picks (2x4 Compact Frosted Grid)
        if (state.isSearching && state.homeShelves.isEmpty() && sections.quickPicks8.isEmpty()) {
            item(key = "home_loading_banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(primaryPanelColor(skin).copy(alpha = 0.72f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Loading your personalized home…", color = skin.mutedForeground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (sections.quickPicks8.isNotEmpty()) {
            item(key = "home_section_quick_picks_grid") {
                Box(modifier = Modifier.animateItem(fadeInSpec = tween(180), placementSpec = spring(stiffness = Spring.StiffnessMediumLow))) {
                    Column {
                HomeSectionHeading("Quick Picks", "Your top rotation, one tap away", accent)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sections.quickPicks8.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { song ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(primaryPanelColor(skin).copy(alpha = 0.76f))
                                        .border(1.dp, skin.foreground.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                        .clickable { vm.playSongFromShelf(song, sections.quickPicks8, "home_quick_grid") }
                                        .padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AsyncImage(
                                        model = song.coverUrl,
                                        contentDescription = song.title,
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(song.title, color = skin.foreground, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(song.artist, color = skin.mutedForeground, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                    }
                }
            }
        }
        // 2. Jump Back In
        if (sections.jumpBackIn.isNotEmpty()) {
            item(key = "home_section_jump_back_in") {
                Box(modifier = Modifier.animateItem(fadeInSpec = tween(180), placementSpec = spring(stiffness = Spring.StiffnessMediumLow))) {
                    HomeSongCarousel("Jump Back In", sections.jumpBackIn, skin, vm, "Recently played tracks & playlists")
                }
            }
        }
        // 3. Daylist (Time-Aware Mix)
        if (sections.daylistSongs.isNotEmpty()) {
            item(key = "home_section_daylist") {
                Box(modifier = Modifier.animateItem(fadeInSpec = tween(180), placementSpec = spring(stiffness = Spring.StiffnessMediumLow))) {
                    HomeSongCarousel(sections.daylistTitle, sections.daylistSongs, skin, vm, "Adapted to this time of day")
                }
            }
        }
        // 4. Daily Mixes / YouTube Music Mixes (Controlled by Settings -> Home Mixes Source)
        if ((state.homeMixSource == "kilo" || state.homeMixSource == "both") && sections.dailyMixes.isNotEmpty()) {
            item(key = "home_section_daily_mixes_6") {
                HomeSectionHeading("Made For You", "Daily Mixes 1\u20136 \u00B7 75% familiar + 25% fresh", accent)
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    items(sections.dailyMixes, key = { "home_dm6_${it.id}" }) { mix ->
                        DiscoveryMixCard(mix, skin) { vm.playDailyMix(mix.id) }
                    }
                }
            }
        }
        if (state.homeMixSource == "youtube" || state.homeMixSource == "both") {
            if (state.ytMixShelves.isNotEmpty()) {
                state.ytMixShelves.forEach { shelf ->
                    item(key = "home_yt_mix_${shelf.title}") {
                        HomeSongCarousel(shelf.title, shelf.songs, skin, vm, "Synced from YouTube Music")
                    }
                }
            } else {
                item(key = "home_yt_mix_sync_prompt") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(primaryPanelColor(skin).copy(alpha = 0.8f))
                            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("YouTube Music Mixes", color = skin.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (state.isSyncingYtMixes) "Syncing your YouTube mixes..." else "Tap Sync to load your YT mixes",
                                color = skin.mutedForeground,
                                fontSize = 11.sp
                            )
                        }
                        FilledTonalButton(
                            onClick = { vm.syncYoutubeMixes(showToast = true) },
                            enabled = !state.isSyncingYtMixes
                        ) {
                            Text(if (state.isSyncingYtMixes) "Syncing..." else "Sync", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        // 5. Discover Weekly
        if (sections.discoverWeekly.isNotEmpty()) {
            item(key = "home_section_discover_weekly") {
                HomeSongCarousel("Discover Weekly", sections.discoverWeekly, skin, vm, "Unseen tracks tailored to your taste")
            }
        }
        // 6. On Repeat
        if (sections.onRepeat.isNotEmpty()) {
            item(key = "home_section_on_repeat") {
                HomeSongCarousel("On Repeat", sections.onRepeat, skin, vm, "Your top completed tracks from the past 30 days")
            }
        }
        // 7. Repeat Rewind
        if (sections.repeatRewind.isNotEmpty()) {
            item(key = "home_section_repeat_rewind") {
                HomeSongCarousel("Repeat Rewind", sections.repeatRewind, skin, vm, "Past favorites ready for a comeback")
            }
        }
        // 8. More Like [Top Artist]
        if (sections.moreLikeArtistSongs.isNotEmpty() && sections.moreLikeArtistTitle.isNotBlank()) {
            item(key = "home_section_more_like_artist") {
                HomeSongCarousel(sections.moreLikeArtistTitle, sections.moreLikeArtistSongs, skin, vm, "Artist-adjacent recommendations")
            }
        }
        // 9. Fresh & New For You
        if (sections.freshAndNew.isNotEmpty()) {
            item(key = "home_section_fresh_and_new") {
                HomeSongCarousel("Fresh & New For You", sections.freshAndNew, skin, vm, "Aligned with your top artists and languages")
            }
        }
        // 10. Mood & Energy Mixes
        sections.moodMixes.forEach { (moodTitle, moodSongs) ->
            if (moodSongs.isNotEmpty()) {
                item(key = "home_section_mood_$moodTitle") {
                    HomeSongCarousel(moodTitle, moodSongs, skin, vm, "Generated by SmartMoodEngine")
                }
            }
        }
        // 11. Because You Played [Last Track]
        if (sections.becauseYouPlayedSongs.isNotEmpty() && sections.becauseYouPlayedTitle.isNotBlank()) {
            item(key = "home_section_because_played") {
                HomeSongCarousel(sections.becauseYouPlayedTitle, sections.becauseYouPlayedSongs, skin, vm, "Live song-graph continuation")
            }
        }
        // 12. Trending For Your Taste
        if (sections.trendingForTaste.isNotEmpty()) {
            item(key = "home_section_trending_taste") {
                HomeSongCarousel("Trending For Your Taste", sections.trendingForTaste, skin, vm, "Popular tracks re-scored by SpotifyBanditRanker")
            }
        }
        item(key = "reference_style_identity") { ReferenceStyleIdentityPanel(state, skin, vm) }
        if (state.updateAvailable || state.isDownloadingUpdate || state.downloadedUpdateUri != null) {
            item(key = "home_update_card") {
                KiloCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(22.dp),
                    backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), primaryPanelColor(skin))),
                    borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.68f), skin.foreground.copy(alpha = 0.06f))),
                    contentPadding = 15.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text("KILO ${state.updateVersionName}", color = skin.foreground, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text(state.updateCheckMessage, color = skin.foreground.copy(alpha = 0.72f), fontSize = 12.sp)
                        }
                        when {
                            state.downloadedUpdateUri != null && !state.updateInstallerStarted -> Button(onClick = vm::installDownloadedUpdate) { Text("Install") }
                            state.isDownloadingUpdate -> CircularProgressIndicator(color = accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            state.updateAvailable -> Button(onClick = vm::downloadUpdate) { Text("Download") }
                        }
                    }
                    if (state.isDownloadingUpdate) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (state.updateDownloadProgress ?: 0).coerceIn(0, 100) / 100f },
                            modifier = Modifier.fillMaxWidth(), color = accent
                        )
                    }
                }
            }
        }

        state.pendingDriveRecap?.let { recap ->
            item(key = "home_pending_drive_recap_${recap.id}") {
                DriveRecapHomeCard(recap, skin, vm::savePendingDriveRecapAsPlaylist)
            }
        }
        item(key = "home_mood_trip_compact") {
            val moodLabel = state.moodSuggestion?.mood
                ?: state.selectedMood.takeIf { it != "Discover" }
                ?: "Personalized"
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                CompactHomeActionCard(
                    title = "Choose My Mood",
                    subtitle = if (state.isChoosingMood) "Finding a match..." else "$moodLabel \u00B7 tap to refresh",
                    icon = Icons.Default.AutoAwesome,
                    accent = accent,
                    skin = skin,
                    modifier = Modifier.weight(1f),
                    busy = state.isChoosingMood,
                    onClick = vm::chooseMoodForMe
                )
                CompactHomeActionCard(
                    title = "Trip Builder",
                    subtitle = "Build a mix for the ride",
                    icon = Icons.Filled.Explore,
                    accent = accent,
                    skin = skin,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        vm.resetTripBuilderStatus()
                        tripPlaylistName = vm.suggestedRoadMixName()
                        showTripBuilder = true
                    }
                )
            }
        }
        item(key = "home_playlists_top") {
            HomeSectionHeading("Your playlists", "Open a playlist to see its songs and listening options", accent)
            if (state.savedPlaylists.isEmpty() && state.youtubeMusicPlaylists.isEmpty()) {
                Text(
                    if (state.isLoadingYoutubeMusicPlaylists) "Loading your playlists..." else "Your saved playlists will appear here.",
                    color = skin.foreground.copy(alpha = 0.58f), fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(state.savedPlaylists.take(12), key = { "home_saved_playlist_${it.id}" }) { playlist ->
                        PlaylistQuickCard(
                            title = playlist.name,
                            subtitle = "${playlist.songs.size} songs \u00B7 KILO",
                            artwork = playlist.coverUrl.ifBlank { playlist.songs.firstOrNull()?.coverUrl.orEmpty() },
                            skin = skin,
                            accent = accent,
                            onSmartShuffle = { vm.startSmartShuffle(playlist.songs, playlist.name) },
                            onAutoplay = { vm.addPlaylistToAutoplay(playlist.id) },
                            onClick = { vm.openSavedPlaylistDetail(playlist) }
                        )
                    }
                    items(state.youtubeMusicPlaylists.take(12), key = { "home_yt_playlist_${it.playlistId}" }) { playlist ->
                        PlaylistQuickCard(
                            title = playlist.title,
                            subtitle = "YouTube Music playlist",
                            artwork = playlist.coverUrl,
                            skin = skin,
                            accent = accent,
                            onClick = { vm.openYoutubeMusicPlaylistDetail(playlist) }
                        )
                    }
                }
            }
        }
        // Spotify New Releases
        if (state.spotifyLoggedIn && state.spotifyNewReleases.isNotEmpty()) item(key = "home_spotify_new_releases") {
            HomeSectionHeading("New Releases on Spotify", "Fresh music from artists you follow", SpotifyColors.GREEN)
            HomeSongCarousel("New Releases", state.spotifyNewReleases, skin, vm, "Latest from Spotify")
        }
        if (state.spotifyLoggedIn && state.isLoadingSpotifyNewReleases) item(key = "home_spotify_new_releases_loading") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = SpotifyColors.GREEN, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Loading new releases...", color = skin.foreground.copy(alpha = 0.7f), fontSize = 13.sp)
            }
        }
        // Spotify Featured Playlists
        if (state.spotifyLoggedIn && state.spotifyFeaturedPlaylists.isNotEmpty()) item(key = "home_spotify_featured_playlists") {
            HomeSectionHeading("Featured Playlists", "Curated playlists from Spotify", SpotifyColors.GREEN)
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                itemsIndexed(state.spotifyFeaturedPlaylists, key = { idx, playlist -> "spotify_featured_${playlist.id}_$idx" }) { _, playlist ->
                    PlaylistQuickCard(
                        title = playlist.name,
                        subtitle = "${playlist.trackCount} songs \u00B7 Spotify",
                        artwork = playlist.coverUrl,
                        skin = skin,
                        accent = SpotifyColors.GREEN,
                        onClick = { vm.expandSpotifyPlaylist(playlist) }
                    )
                }
            }
        }
        // Spotify Categories
        if (state.spotifyLoggedIn && state.spotifyCategories.isNotEmpty() && state.selectedSpotifyCategory == null) {
            item(key = "home_spotify_categories_heading") {
                HomeSectionHeading("Browse Spotify", "Explore genres and moods", SpotifyColors.GREEN)
            }
            item(key = "home_spotify_categories_grid") {
                SpotifyCategoriesGrid(
                    categories = state.spotifyCategories,
                    skin = skin,
                    onCategoryClick = { vm.loadSpotifyCategoryPlaylists(it) }
                )
            }
        }
        // Spotify Category Playlists
        if (state.spotifyLoggedIn && state.selectedSpotifyCategory != null && state.spotifyCategoryPlaylists.isNotEmpty()) item(key = "home_spotify_category_playlists") {
            HomeSectionHeading("Playlists in ${state.selectedSpotifyCategory?.name}", "Browse ${state.selectedSpotifyCategory?.name} playlists", SpotifyColors.GREEN)
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                itemsIndexed(state.spotifyCategoryPlaylists, key = { idx, playlist -> "spotify_cat_playlist_${playlist.id}_$idx" }) { _, playlist ->
                    PlaylistQuickCard(
                        title = playlist.name,
                        subtitle = "${playlist.trackCount} songs \u00B7 Spotify",
                        artwork = playlist.coverUrl,
                        skin = skin,
                        accent = SpotifyColors.GREEN,
                        onClick = { vm.expandSpotifyPlaylist(playlist) }
                    )
                }
            }
            if (state.isLoadingSpotifyCategoryPlaylists) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = SpotifyColors.GREEN, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Loading playlists...", color = skin.foreground.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
            TextButton(onClick = { vm.clearSpotifyCategory() }, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                Text("Back to categories", color = SpotifyColors.GREEN, fontSize = 13.sp)
            }
        }
        state.rediscoverPicks.forEach { pick ->
            if (pick.songs.isNotEmpty()) item(key = "home_rediscover_${pick.id}") {
                HomeSongCarousel(pick.title, pick.songs, skin, vm, pick.subtitle)
            }
        }
        if (state.smartShuffleDiscoveries.isNotEmpty()) item(key = "home_smart_shuffle_feedback") {
            HomeSectionHeading("Fresh from Smart Shuffle", "Keep, remove, or hide these suggestions", accent)
            state.smartShuffleDiscoveries.take(3).forEach { discovery ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(discovery.title, color = skin.foreground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(discovery.artist, color = skin.foreground.copy(alpha = 0.58f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = { vm.recordDiscoveryFeedback(discovery, "keep") }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                        Text("Keep", color = accent, fontSize = 10.sp)
                    }
                    TextButton(onClick = { vm.recordDiscoveryFeedback(discovery, "remove") }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                        Text("Remove", color = skin.foreground.copy(alpha = 0.76f), fontSize = 10.sp)
                    }
                    TextButton(onClick = { vm.recordDiscoveryFeedback(discovery, "never") }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                        Text("Never", color = skin.foreground.copy(alpha = 0.76f), fontSize = 10.sp)
                    }
                }
            }
        }
        if (state.infiniteDiscoveryStatus.isNotBlank() || state.activeJamSession != null) item(key = "home_discovery_status") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(state.infiniteDiscoveryStatus, color = skin.foreground.copy(alpha = 0.66f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                if (state.activeJamSession != null) TextButton(onClick = vm::shareJamSetlist) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share setlist", color = accent, fontSize = 11.sp)
                }
            }
        }
        if (state.socialMixSongs.isNotEmpty()) item(key = "home_social_mix") {
            HomeSongCarousel("Shared Taste Mix", state.socialMixSongs, skin, vm, "A local blend from your listener profiles")
        }
        val categoryShelves = state.homeShelves
            .filterNot { shelf ->
                val title = shelf.title.trim()
                title.contains("mood", ignoreCase = true) || title.endsWith(" mix", ignoreCase = true) ||
                    title.startsWith("For your ", ignoreCase = true) || SmartMoodEngine.profile(title) != null
            }
            .map { shelf -> shelf.copy(songs = shelf.songs.filterNot { it.id in state.notRecommendedIds }) }
            .filter { it.songs.isNotEmpty() }
            .distinctBy { it.title.trim().lowercase(Locale.ROOT) }
        val homeCategoryTabs = listOf("All") + categoryShelves.map { it.title }
        val activeHomeCategory = state.activeHomeTab.takeIf { it in homeCategoryTabs } ?: "All"
        item(key = "home_category_tabs") {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(homeCategoryTabs, key = { "home_category_$it" }, contentType = { "category_tab" }) { category ->
                    val selected = category == activeHomeCategory
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp))
                            .background(if (selected) accent else primaryPanelColor(skin))
                            .border(1.dp, if (selected) accent.copy(alpha = 0.8f) else skin.foreground.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                            .clickable { vm.selectHomeCategory(category) }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(category, color = if (selected) Color.Black else skin.foreground.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        val activeLayout = HOME_LAYOUT_PRESETS.firstOrNull { it.id == state.homeLayoutId } ?: HOME_LAYOUT_PRESETS.first()
        val homeSectionOrder = if (state.homeLayoutId == "custom") state.customHomeSectionOrder else activeLayout.sectionOrder
        val visibleHomeSections = homeSectionOrder.filterNot { it in state.hiddenHomeSections }
        val compactRows = activeLayout.compactRows || state.uiCustomizations["compactRows"] == true

        if (activeHomeCategory != "All") {
            categoryShelves.firstOrNull { it.title == activeHomeCategory }?.let { selectedShelf ->
                item(key = "home_selected_category_${selectedShelf.title}") {
                    HomeSongCarousel(selectedShelf.title, selectedShelf.songs, skin, vm, "Picked from your personal music feed")
                }
            }
            if (quickSongs.isNotEmpty()) item(key = "home_quick_picks_after_category") {
                HomeSongCarousel("Quick Picks", quickSongs, skin, vm, "More music picked for you")
            }
            val played = SessionStore.recentSongs().take(12)
            if (played.isNotEmpty()) item(key = "home_recently_played_after_category") {
                HomeSongCarousel("Recently Played", played, skin, vm, "Return to something familiar")
            }
        } else {
            visibleHomeSections.forEach { sectionId ->
                when (sectionId) {
                    "continue" -> if (recentSongs.isNotEmpty()) item(key = "home_continue_listening") {
                        HomeSongCarousel("Continue Listening", recentSongs, skin, vm, "Pick up where you left off")
                    }
                    "spotlight" -> if (featuredRelease != null) item(key = "home_new_release_spotlight_${featuredRelease.id}") {
                        HomeReleaseSpotlight(featuredRelease, newReleaseSongs, skin, vm)
                    }
                    "quick" -> if (quickSongs.isNotEmpty()) item(key = "home_quick_picks") {
                        if (compactRows) HomeCompactSongSection("Quick Picks", "Picked for your listening", quickSongs, "home_quick_picks", skin, vm)
                        else HomeSongCarousel("Quick Picks", quickSongs, skin, vm, "Picked for your listening")
                    }
                    "categories" -> if (categoryShelves.isNotEmpty()) item(key = "home_feed_categories") {
                        categoryShelves.forEachIndexed { index, shelf ->
                            if (compactRows) HomeCompactSongSection(shelf.title, "Selected from your personal music feed", shelf.songs, "home_feed_category_$index", skin, vm)
                            else HomeSongCarousel(shelf.title, shelf.songs, skin, vm, "Selected from your personal music feed")
                        }
                    }
                    "made" -> if (madeForYouSongs.isNotEmpty() || state.dailyMixes.isNotEmpty()) item(key = "home_made_for_you") {
                        if (state.dailyMixes.isNotEmpty()) {
                            HomeSectionHeading("Daily Mixes", "Refreshed from your listening and the time of day", accent)
                            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                items(state.dailyMixes, key = { "daily_mix_${it.id}" }) { mix ->
                                    DiscoveryMixCard(mix, skin) { vm.playDailyMix(mix.id) }
                                }
                            }
                        }
                        if (madeForYouSongs.isNotEmpty()) {
                            if (compactRows) HomeCompactSongSection("Made For You", "Built from your listening and favorites", madeForYouSongs, "home_made_for_you", skin, vm)
                            else HomeSongCarousel("Made For You", madeForYouSongs, skin, vm, "Built from your listening and favorites")
                        }
                    }
                    "recent" -> SessionStore.recentSongs().take(12).takeIf { it.isNotEmpty() }?.let { played ->
                        item(key = "home_recently_played") {
                            HomeSongCarousel("Recently Played", played, skin, vm, "Return to something familiar")
                        }
                    }
                    "discover" -> if (discoverySongs.isNotEmpty() || followedArtists.isNotEmpty()) item(key = "home_discover_for_you") {
                        if (discoverySongs.isNotEmpty()) {
                            if (compactRows) HomeCompactSongSection("Discover For You", "Fresh finds shaped by your taste", discoverySongs, "home_discover_for_you", skin, vm)
                            else HomeSongCarousel("Discover For You", discoverySongs, skin, vm, "Fresh finds shaped by your taste")
                        }
                        if (followedArtists.isNotEmpty()) {
                            HomeSectionHeading("Your Favourite Artists", "Followed artists come first", accent)
                            Column {
                                followedArtists.take(5).forEach { name ->
                                    val artist = ArtistItem("home:${name.lowercase(Locale.ROOT)}", name, "Followed artist", "")
                                    ArtistSearchRow(artist, true, { vm.toggleFollowedArtist(name) }, { vm.openArtistByName(name) })
                                }
                            }
                        }
                    }
                    "trending" -> if (trendingSongs.isNotEmpty()) item(key = "home_trending_for_you") {
                        HomeCompactSongSection("Trending Around You", "Popular picks from your music region", trendingSongs, "home_trending", skin, vm)
                    }
                    "library" -> item(key = "home_library_shortcuts") {
                        HomeSectionHeading("Your Library", "Your saved music, one tap away", accent)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            HomeShortcutCard("Playlists", Icons.Default.QueueMusic, accent, skin, Modifier.weight(1f)) {
                                vm.setLibraryTab(3); vm.setScreen(ScreenNav.LIBRARY)
                            }
                            HomeShortcutCard("Liked Songs", Icons.Default.Favorite, accent, skin, Modifier.weight(1f)) {
                                vm.setLibraryTab(1); vm.setScreen(ScreenNav.LIBRARY)
                            }
                            HomeShortcutCard("Downloads", Icons.Default.Download, accent, skin, Modifier.weight(1f)) {
                                vm.setScreen(ScreenNav.OFFLINE)
                            }
                        }
                    }
                }
            }
        }
        if (state.homeShelves.isEmpty() && state.companionSongs.isEmpty()) item {
            Text(
                if (state.isSearching) "Building your personal music feed..." else "Your personal music feed will grow as you listen and save favorites.",
                color = skin.foreground.copy(alpha = 0.65f), fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center
            )
        }
    }
    }

    if (showTripBuilder) {
        TripBuilderDialog(
            mood = tripMood,
            durationHours = tripHours,
            playlistName = tripPlaylistName,
            busy = state.tripBuilderBusy,
            status = state.tripBuilderStatus,
            accent = accent,
            onMoodSelected = { tripMood = it },
            onDurationHoursChanged = { tripHours = it },
            onPlaylistNameChanged = { tripPlaylistName = it },
            onPlayOnline = { vm.playTripOnline(tripMood, tripHours, tripPlaylistName) },
            onPrepareOffline = { vm.prepareTripOffline(tripMood, tripHours, tripPlaylistName) },
            onDismiss = { showTripBuilder = false }
        )
    }
}

@Composable
private fun ReferenceStyleIdentityPanel(state: AppStateModel, skin: SkinTheme, vm: MainViewModel) {
    val accent = skin.highlight
    val tracks = (state.quickPicks + state.homeShelves.flatMap { it.songs }).distinctBy { it.id }.take(6).ifEmpty { INITIAL_TRACKS.take(6) }
    val active = state.activeSong
    when (skin) {
        SkinTheme.SPOTIFY -> Column {
            HomeSectionHeading("Your recent rotation", "Pick up an album, mix or song", accent)
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxWidth().height(142.dp), userScrollEnabled = false, contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(tracks.take(4).size) { index -> val song = tracks[index]; Row(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(7.dp)).background(skin.panel).clickable { vm.playSongFromShelf(song, tracks) }, verticalAlignment = Alignment.CenterVertically) { AsyncImage(song.coverUrl, null, Modifier.size(66.dp), contentScale = ContentScale.Crop); Text(song.title, color = skin.foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(7.dp)) } }
            }
        }
        SkinTheme.YT_MUSIC -> Column {
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { items(listOf("Focus", "Workout", "Relax", "Energy", "Night Drive")) { mood -> Box(Modifier.clip(CircleShape).background(skin.panel).clickable { vm.openBrowseCategory(mood, BrowseCategoryKind.MOOD) }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text(mood, color = skin.foreground, fontSize = 12.sp) } } }
            HomeSectionHeading("Quick picks", "Start radio from a song", accent)
            StyleIdentityTrackRows(tracks.take(3), tracks, skin, vm)
        }
        SkinTheme.JIOSAAVN -> ReferenceStyleHero(skin, tracks.first(), "Listen now", "A new release for your day", "ALBUM PREMIERE", 0) { vm.playSongFromShelf(tracks.first(), tracks) }
        SkinTheme.PRISM_GLASS -> Column(Modifier.padding(horizontal = 18.dp)) {
            KiloCard(modifier = Modifier.fillMaxWidth().height(130.dp), shape = primaryCardShape(skin), backgroundBrush = Brush.linearGradient(listOf(Color(0xFF895BCE), Color(0xFFC98B65), Color(0xFF4AAB84))), borderBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)), contentPadding = 15.dp) {
                Text("REPLAY \u00B7 YOUR WEEK", color = LocalSunpopPalette.current.ink, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                Spacer(Modifier.weight(1f)); Text("${tracks.size * 3} tracks in your orbit", color = LocalSunpopPalette.current.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold); Text(tracks.first().artist + " \u00B7 " + tracks.first().title, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp)); StyleIdentityShortcutGrid(skin, vm)
        }
        SkinTheme.DEEZER_FLOW -> Column {
            HomeSectionHeading("Stories", "Artists in your orbit", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                items(state.listenerProfile.followedArtists.toList().ifEmpty { listOf("Flow", "Discover", "KILO") }.take(8)) { name -> Column(Modifier.width(58.dp).clickable { vm.openArtistByName(name) }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(accent, skin.canvasBottom))).border(2.dp, accent, CircleShape), contentAlignment = Alignment.Center) { Text(name.take(1), color = skin.foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold) }; Text(name, color = skin.foreground, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            }
        }
        SkinTheme.GAANA_BEATS -> Column {
            HomeSectionHeading("Playlists for you", "Your personal collection, ready to play", accent)
            if (state.savedPlaylists.isNotEmpty() || state.youtubeMusicPlaylists.isNotEmpty()) StylePlaylistCards(state, skin, vm)
            else StyleIdentityTrackRows(tracks.take(3), tracks, skin, vm)
        }
        SkinTheme.POCKET_MIX -> Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFFD6E9A5)).border(4.dp, Color(0xFF151B15), RoundedCornerShape(7.dp)).clickable { vm.setFullScreenPlayer(true) }) {
                Column(Modifier.fillMaxSize().padding(11.dp), verticalArrangement = Arrangement.SpaceBetween) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("KILO POCKET", color = Color(0xFF172218), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp); Text("▰", color = Color(0xFF172218)) }; Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { AsyncImage(active.coverUrl, null, Modifier.size(62.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop); Column { Text("Now Playing", color = Color(0xFF4E5A42), fontSize = 10.sp); Text(active.title, color = Color(0xFF172218), fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(active.artist, color = Color(0xFF4E5A42), fontSize = 10.sp) } }; LinearProgressIndicator(progress = { state.progress.coerceIn(0f, 1f) }, color = Color(0xFF283522), trackColor = Color(0x55283522), modifier = Modifier.fillMaxWidth().height(4.dp)) }
            }
            Spacer(Modifier.height(9.dp)); Box(Modifier.size(142.dp).clip(CircleShape).background(Color(0xFFE2E4DF)).border(2.dp, Color(0xFFB6BAB3), CircleShape)) { IconButton(onClick = { vm.setScreen(ScreenNav.LIBRARY) }, modifier = Modifier.align(Alignment.TopCenter)) { Icon(Icons.Default.KeyboardArrowUp, "Library", tint = Color.DarkGray) }; IconButton(onClick = { vm.setScreen(ScreenNav.EXPLORE) }, modifier = Modifier.align(Alignment.CenterStart)) { Icon(Icons.Default.KeyboardArrowLeft, "Browse", tint = Color.DarkGray) }; IconButton(onClick = { vm.setScreen(ScreenNav.RADIO) }, modifier = Modifier.align(Alignment.CenterEnd)) { Icon(Icons.Default.KeyboardArrowRight, "Radio", tint = Color.DarkGray) }; IconButton(onClick = { vm.togglePlay() }, modifier = Modifier.align(Alignment.Center).size(58.dp).clip(CircleShape).background(Color.White)) { Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", tint = Color.DarkGray) }; Text("MENU", color = Color.Gray, fontSize = 7.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp)) }
        }
        SkinTheme.JIOSAAVN_WAVE -> Column {
            HomeSectionHeading("From your library", "Your music, one tap away", accent)
            StyleIdentityShortcutGrid(skin, vm)
            Spacer(Modifier.height(8.dp)); HomeSongCarousel("Recently played", SessionStore.recentSongs().take(8).ifEmpty { tracks }, skin, vm, "Return to something familiar")
        }
        SkinTheme.YANDEX_WAVE -> ReferenceStyleHero(skin, tracks.first(), "Your wave", "A personal stream that keeps moving", "NEW WAVE", 2) { vm.playSongFromShelf(tracks.first(), tracks) }
        SkinTheme.NIGHT_DRIVE -> ReferenceStyleHero(skin, tracks.first(), "After dark", "The long way home sounds better", "KILO AFTER DARK", 3) { vm.playSongFromShelf(tracks.first(), tracks) }
        SkinTheme.QOBUZ_EDITORIAL -> ReferenceStyleHero(skin, tracks.first(), "New releases", "Listen closely \u00B7 selected for your taste", "EDITORIAL SELECTION", 0) { vm.playSongFromShelf(tracks.first(), tracks) }
        SkinTheme.AMAZON_EDITORIAL -> Column(Modifier.padding(horizontal = 18.dp)) {
            HomeSectionHeading("Insights", "Your listening, in focus", accent)
            KiloCard(modifier = Modifier.fillMaxWidth().height(116.dp), shape = primaryCardShape(skin), backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.25f), skin.panel)), borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.58f), skin.foreground.copy(alpha = 0.04f))), contentPadding = 14.dp) {
                Text("THIS WEEK", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp); Spacer(Modifier.weight(1f)); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("${tracks.size * 4} tracks", color = skin.foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold); Text("${state.listenerProfile.followedArtists.size} artists", color = skin.foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
        SkinTheme.SOUNDCLOUD_WAVE -> Column {
            HomeSectionHeading("Your stream", "New sounds from the artists you follow", accent)
            StyleIdentityTrackRows(tracks.take(3), tracks, skin, vm, waveform = true)
        }
        SkinTheme.KILO_ORIGINAL -> Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp).height(178.dp).clip(RoundedCornerShape(28.dp)).clickable { vm.playSongFromShelf(tracks.first(), tracks) }) {
            AsyncImage(tracks.first().coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.5f)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xDD07111B), Color(0xAA15132F), Color(0xEE070B14)))))
            Text("K", color = accent.copy(alpha = 0.22f), fontSize = 148.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 13.dp))
            Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(0.78f).padding(17.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { Text("KILO ORIGINAL", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.8.sp); Text("Made around you.", color = LocalSunpopPalette.current.ink, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold); Text("${tracks.first().title} \u00B7 ${tracks.first().artist}", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(4) { Box(Modifier.width((20 + it * 10).dp).height(3.dp).clip(CircleShape).background(accent.copy(alpha = 1f - it * 0.15f))) } } }
        }
        SkinTheme.FROSTED_NIGHT -> KiloCard(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).height(148.dp).clickable { vm.setFullScreenPlayer(true) }, shape = primaryCardShape(skin), backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.16f), skin.panel, skin.canvasBottom)), borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), Color(0xFFE23AC7).copy(alpha = 0.28f))), contentPadding = 14.dp) {
            Text("PLAYING FROM SESSION", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp); Spacer(Modifier.weight(1f)); Text(active.title, color = skin.foreground, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text(active.artist, color = skin.mutedForeground, fontSize = 11.sp); Icon(Icons.Default.GraphicEq, null, tint = Color(0xFFE23AC7), modifier = Modifier.align(Alignment.End))
        }
        SkinTheme.SUNSET_GLASS -> Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).height(168.dp).clip(RoundedCornerShape(30.dp)).clickable { vm.playSongFromShelf(tracks.first(), tracks) }) {
            AsyncImage(tracks.first().coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.72f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))))
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Text("LIQUID GLASS", color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                Text(tracks.first().title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tracks.first().artist, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 1)
            }
        }
        else -> when (skin.layoutFamily) {
            5 -> Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeSectionHeading("STUDIO GRID", skin.title, accent)
                tracks.take(4).chunked(2).forEach { rowTracks ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowTracks.forEach { s ->
                            Column(
                                Modifier.weight(1f)
                                    .clip(RoundedCornerShape(skin.cardRadius.dp))
                                    .background(skin.panel)
                                    .border(1.5.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(skin.cardRadius.dp))
                                    .clickable { vm.playSongFromShelf(s, tracks) }
                                    .padding(10.dp)
                            ) {
                                Text(s.title, color = skin.foreground, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.artist, color = skin.mutedForeground, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (rowTracks.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            6 -> Column(Modifier.padding(horizontal = 18.dp)) {
                val lead = tracks.firstOrNull() ?: INITIAL_TRACKS.first()
                HomeSectionHeading("ANALOG DECK", "Spinning now", accent)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(skin.cardRadius.dp)).background(skin.panel).clickable { vm.playSongFromShelf(lead, tracks) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(lead.coverUrl, null, Modifier.size(68.dp).clip(CircleShape).border(2.dp, accent, CircleShape), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f)) {
                        Text(lead.title, color = skin.foreground, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(lead.artist, color = skin.mutedForeground, fontSize = 12.sp, maxLines = 1)
                    }
                    Icon(Icons.Default.PlayArrow, null, tint = accent)
                }
            }
            7 -> Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HomeSectionHeading("QUIET FOCUS", skin.title, accent)
                StyleIdentityTrackRows(tracks.take(3), tracks, skin, vm)
            }
            else -> {
                val lead = tracks.firstOrNull() ?: INITIAL_TRACKS.first()
                ReferenceStyleHero(skin, lead, skin.title, skin.description, "FEATURED", skin.ordinal % 4) { vm.playSongFromShelf(lead, tracks) }
            }
        }
    }
}

@Composable
private fun ReferenceStyleHero(skin: SkinTheme, song: SongItemClean, heading: String, subtitle: String, eyebrow: String, mode: Int, onPlay: () -> Unit) {
    val shape = primaryCardShape(skin)
    if (mode == 3) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).height(174.dp).clip(shape).clickable(onClick = onPlay)) {
            AsyncImage(song.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.84f), Color.Transparent))))
            Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(0.7f).padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(eyebrow, color = skin.highlight, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp); Text(heading, color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold); Text(subtitle, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp); Icon(Icons.Default.PlayArrow, "Play", tint = Color.Black, modifier = Modifier.size(32.dp).clip(CircleShape).background(skin.highlight).padding(6.dp)) }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).height(168.dp).clip(shape).background(skin.panel).border(1.dp, skin.highlight.copy(alpha = 0.25f), shape).clickable(onClick = onPlay), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) { Column { Text(eyebrow, color = skin.highlight, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp); Text(heading, color = skin.foreground, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 9.dp)); Text(subtitle, color = skin.mutedForeground, fontSize = 11.sp) }; Text("${song.title} \u00B7 ${song.artist}", color = skin.foreground, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            AsyncImage(song.coverUrl, null, Modifier.fillMaxHeight().width(135.dp), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun StyleIdentityTrackRows(songs: List<SongItemClean>, queue: List<SongItemClean>, skin: SkinTheme, vm: MainViewModel, waveform: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(primaryCardShape(skin)).background(skin.panel)) {
        songs.forEach { song ->
            Row(Modifier.fillMaxWidth().height(if (waveform) 70.dp else 62.dp).clickable { vm.playSongFromShelf(song, queue) }.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                AsyncImage(song.coverUrl, null, Modifier.size(46.dp).clip(RoundedCornerShape(if (waveform) 9.dp else 5.dp)), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f)) { Text(song.title, color = skin.foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(song.artist, color = skin.mutedForeground, fontSize = 10.sp, maxLines = 1) }
                if (waveform) Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) { repeat(14) { i -> Box(Modifier.width(2.dp).height((6 + ((i * 9 + song.title.length) % 14)).dp).clip(CircleShape).background(skin.highlight)) } }
                else Icon(Icons.Default.MoreVert, "More options", tint = skin.mutedForeground)
            }
        }
    }
}

@Composable
private fun StylePlaylistCards(state: AppStateModel, skin: SkinTheme, vm: MainViewModel) {
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        items(state.savedPlaylists.take(6), key = { "theme_playlist_${it.id}" }) { playlist -> PlaylistQuickCard(playlist.name, "${playlist.songs.size} songs", playlist.coverUrl.ifBlank { playlist.songs.firstOrNull()?.coverUrl.orEmpty() }, skin, skin.highlight, onSmartShuffle = { vm.startSmartShuffle(playlist.songs, playlist.name) }, onAutoplay = { vm.addPlaylistToAutoplay(playlist.id) }, onClick = { vm.openSavedPlaylistDetail(playlist) }) }
        items(state.youtubeMusicPlaylists.take(6), key = { "theme_yt_playlist_${it.playlistId}" }) { playlist -> PlaylistQuickCard(playlist.title, "YouTube Music playlist", playlist.coverUrl, skin, skin.highlight, onClick = { vm.openYoutubeMusicPlaylistDetail(playlist) }) }
    }
}

@Composable
private fun StyleIdentityShortcutGrid(skin: SkinTheme, vm: MainViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HomeShortcutCard("Library", Icons.Default.LibraryMusic, skin.highlight, skin, Modifier.weight(1f)) {
            vm.setScreen(ScreenNav.LIBRARY)
        }
        HomeShortcutCard("Browse", Icons.Default.Explore, skin.highlight, skin, Modifier.weight(1f)) {
            vm.setScreen(ScreenNav.EXPLORE)
        }
        HomeShortcutCard("Radio", Icons.Default.Radio, skin.highlight, skin, Modifier.weight(1f)) {
            vm.setScreen(ScreenNav.RADIO)
        }
    }
}
@Composable
private fun HomeSectionHeading(title: String, subtitle: String, accent: Color) {
    val skin = LocalPrimarySkin.current
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 9.dp)) {
        Text(title, color = skin.foreground, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = skin.mutedForeground, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun DiscoveryMixCard(mix: DiscoveryMix, skin: SkinTheme, onClick: () -> Unit) {
    val cover = mix.songs.firstOrNull()?.coverUrl
    Column(
        Modifier.width(205.dp).clip(primaryCardShape(skin)).background(primaryPanelColor(skin)).clickable(onClick = onClick)
    ) {
        Box(Modifier.fillMaxWidth().height(116.dp)) {
            if (!cover.isNullOrBlank()) {
                AsyncImage(model = cover, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
            Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${mix.title}", tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(34.dp).clip(CircleShape)
                    .background(skin.highlight).padding(6.dp))
        }
        Text(mix.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 11.dp, end = 11.dp, top = 9.dp))
        Text(mix.subtitle, color = Color.White.copy(alpha = 0.64f), fontSize = 11.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 11.dp, end = 11.dp, top = 3.dp, bottom = 10.dp))
    }
}

@Composable
private fun HomeSongCarousel(title: String, songs: List<SongItemClean>, skin: SkinTheme, vm: MainViewModel, subtitle: String) {
    if (songs.isEmpty()) return
    HomeSectionHeading(title, subtitle, skin.highlight)
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(songs.take(12), key = { idx, song -> "${title}_${song.videoId.ifBlank { song.id }}_$idx" }, contentType = { _, _ -> "song_card" }) { _, song ->
            PrimaryArtworkTile(song, skin, skin.layoutFamily) { vm.playSongFromShelf(song, songs) }
        }
    }
}

@Composable
private fun HomeReleaseSpotlight(song: SongItemClean, releaseSongs: List<SongItemClean>, skin: SkinTheme, vm: MainViewModel) {
    val artist = song.artist.trim().ifBlank { "Your followed artists" }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AsyncImage(
                model = song.coverUrl,
                contentDescription = null,
                modifier = Modifier.size(34.dp).clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            Column {
                Text("New from $artist", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Fresh music picked for you", color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(
            Modifier.fillMaxWidth().height(142.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(primaryPanelColor(skin), LocalSunpopPalette.current.sunlightGlow.copy(alpha = 0.4f))))
                .border(1.dp, skin.highlight.copy(alpha = 0.22f), RoundedCornerShape(20.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, top = 14.dp, bottom = 12.dp, end = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("NEW RELEASE", color = skin.highlight, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(7.dp))
                    Text(song.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val detail = song.album.takeIf { it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true) }
                        ?.let { "Album \u00B7 $it" } ?: artist
                    Text(detail, color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))
                        .clickable { vm.playSongFromShelf(song, releaseSongs, selectionSource = "home_new_release") },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.PlayArrow, contentDescription = "Play ${song.title}", tint = Color.White, modifier = Modifier.size(24.dp)) }
            }
            AsyncImage(
                model = song.coverUrl,
                contentDescription = "${song.title} artwork",
                modifier = Modifier.fillMaxHeight().width(142.dp),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun HomeCompactSongSection(
    title: String,
    subtitle: String,
    songs: List<SongItemClean>,
    selectionSource: String,
    skin: SkinTheme,
    vm: MainViewModel
) {
    if (songs.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = LocalSunpopPalette.current.ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(50))
                    .clickable { songs.firstOrNull()?.let { vm.playSongFromShelf(it, songs, selectionSource = selectionSource) } }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            ) { Text("Play all", color = LocalSunpopPalette.current.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
        }
        Spacer(Modifier.height(8.dp))
        songs.take(4).forEach { song ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                    .clickable { vm.playSongFromShelf(song, songs, selectionSource = selectionSource) }
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AsyncImage(
                    model = song.coverUrl,
                    contentDescription = null,
                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(9.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(Modifier.weight(1f)) {
                    Text(song.title, color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val album = song.album.takeIf { it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true) }
                    Text(
                        buildString {
                            append(song.artist.ifBlank { "Unknown artist" })
                            album?.let { append(" \u00B7 "); append(it) }
                            if (song.isExplicit) append(" \u00B7 E")
                        },
                        color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.PlayArrow, contentDescription = "Play ${song.title}", tint = skin.highlight, modifier = Modifier.padding(end = 6.dp).size(20.dp))
            }
        }
    }
}

@Composable
private fun HomeMoodCard(mood: String, selected: Boolean, accent: Color, skin: SkinTheme, onClick: () -> Unit) {
    val moodIndex = remember(mood) { kotlin.math.abs(mood.hashCode()) }
    val blockTint = SmartMoodEngine.profile(mood)?.themeColorArgb?.let(::Color)
        ?: com.example.kilo.ui.sunpop.SunpopDeckColors.pick(moodIndex)
    com.example.kilo.ui.sunpop.SunpopCartridgeTile(
        tint = blockTint,
        shape = RoundedCornerShape(22.dp),
        lipHeight = if (selected) 2.dp else 4.dp,
        modifier = Modifier
            .width(142.dp)
            .height(142.dp)
            .then(
                if (selected) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(22.dp))
                else Modifier
            ),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text("ON", color = blockTint, fontSize = 8.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Column {
                Text(mood, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (selected) "Active vibe" else "Tap to play", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HomeShortcutCard(title: String, icon: ImageVector, accent: Color, skin: SkinTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(primaryPanelColor(skin))
            .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Text(title, color = LocalSunpopPalette.current.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DiscoveryOptionsStrip(
    skin: SkinTheme,
    accent: Color,
    horizontalPadding: Dp = 18.dp,
    onPlaylistRadio: () -> Unit,
    onRediscover: () -> Unit,
    onTasteMerge: () -> Unit,
    onMusicCircle: () -> Unit,
    onJam: () -> Unit
) {
    val options: List<Triple<String, ImageVector, () -> Unit>> = listOf(
        Triple("Playlist Radio", Icons.Default.Radio, onPlaylistRadio),
        Triple("Rediscover", Icons.Filled.History, onRediscover),
        Triple("Taste Merge", Icons.Default.PersonAdd, onTasteMerge),
        Triple("Music Circle", Icons.Default.Share, onMusicCircle),
        Triple("Jam Session", Icons.Default.QueueMusic, onJam)
    )
    LazyRow(contentPadding = PaddingValues(horizontal = horizontalPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options, key = { "discovery_option_${it.first}" }) { (title, icon, action) ->
            Row(
                Modifier.width(136.dp).height(48.dp).clip(RoundedCornerShape(15.dp))
                    .background(primaryPanelColor(skin))
                    .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(15.dp))
                    .clickable(onClick = action).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(title, color = LocalSunpopPalette.current.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CompactHomeActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    skin: SkinTheme,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.16f), primaryPanelColor(skin))))
            .border(1.dp, accent.copy(alpha = 0.17f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (busy) CircularProgressIndicator(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        else Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = skin.foreground, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = LocalSunpopPalette.current.mutedInk, fontSize = 9.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = LocalSunpopPalette.current.mutedInk, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun CategoryCard(
    title: String,
    artwork: String,
    skin: SkinTheme,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    KiloCard(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.15f), primaryPanelColor(skin))),
        borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.2f), Color.White.copy(alpha = 0.05f))),
        contentPadding = 12.dp
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.size(80.dp).clip(RoundedCornerShape(12.dp)).background(skin.foreground.copy(alpha = 0.06f))) {
                if (artwork.isNotBlank()) AsyncImage(
                    model = artwork, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                ) else Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = accent, modifier = Modifier.align(Alignment.Center).size(32.dp))
            }
            Text(title, color = skin.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SpotifyCategoriesGrid(
    categories: List<SpotifyCategorySummary>,
    skin: SkinTheme,
    onCategoryClick: (SpotifyCategorySummary) -> Unit
) {
    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.padding(horizontal = 18.dp, vertical = 4.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        items(categories.size, key = { index -> "spotify_category_${categories[index].id}_$index" }) { index ->
            val category = categories[index]
            CategoryCard(
                title = category.name,
                artwork = category.coverUrl,
                skin = skin,
                accent = SpotifyColors.GREEN,
                onClick = { onCategoryClick(category) }
            )
        }
    }
}

@Composable
private fun PlaylistQuickCard(
    title: String,
    subtitle: String,
    artwork: String,
    skin: SkinTheme,
    accent: Color,
    modifier: Modifier = Modifier,
    onSmartShuffle: (() -> Unit)? = null,
    onAutoplay: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var actionsExpanded by remember(title) { mutableStateOf(false) }
    KiloCard(
        modifier = modifier.width(230.dp).height(86.dp).clickable(onClick = onClick),
        shape = primaryCardShape(skin),
        backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.11f), primaryPanelColor(skin))),
        borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.18f), Color.White.copy(alpha = 0.05f))),
        contentPadding = 8.dp
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(skin.foreground.copy(alpha = 0.06f))) {
                if (artwork.isNotBlank()) AsyncImage(
                    model = artwork, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                ) else Icon(Icons.Default.QueueMusic, contentDescription = null, tint = accent, modifier = Modifier.align(Alignment.Center))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = skin.foreground, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = skin.mutedForeground, fontSize = 9.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onSmartShuffle != null || onAutoplay != null) {
                Box {
                    IconButton(onClick = { actionsExpanded = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "$title options", tint = skin.foreground.copy(alpha = 0.78f))
                    }
                    DropdownMenu(expanded = actionsExpanded, onDismissRequest = { actionsExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Open playlist") },
                            leadingIcon = { Icon(Icons.Default.QueueMusic, contentDescription = null) },
                            onClick = { actionsExpanded = false; onClick() }
                        )
                        onSmartShuffle?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Smart Shuffle") },
                                leadingIcon = { Icon(Icons.Default.Shuffle, contentDescription = null) },
                                onClick = { actionsExpanded = false; action() }
                            )
                        }
                        onAutoplay?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Add to Autoplay") },
                                leadingIcon = { Icon(Icons.Default.PlaylistAdd, contentDescription = null) },
                                onClick = { actionsExpanded = false; action() }
                            )
                        }
                    }
                }
            } else {
                Icon(Icons.Default.ArrowForward, contentDescription = "Open $title", tint = skin.mutedForeground, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun YouScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val dna = state.soundDna
    val likedCount = Favorites.songs().size
    val recentCount = remember(state.activeSong.id) { SessionStore.recentSongs().size }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                com.example.kilo.ui.sunpop.SunpopSpinningGlyph(size = 28.dp)
                Column {
                    Text("You", color = LocalSunpopPalette.current.ink, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("Your Audio Passport, listening history & studios", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            LaunchedEffect(Unit) { vm.refreshWeeklyRecap() }
            val p = LocalSunpopPalette.current
            com.example.kilo.ui.sunpop.SunpopGlassSurface(
                palette = p,
                shape = RoundedCornerShape(26.dp),
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            com.example.kilo.ui.sunpop.SunpopSparkBadge(label = "AUDIO PASSPORT", palette = p)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Weekly Listening Snapshot",
                                color = p.ink,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        com.example.kilo.ui.sunpop.SunpopToyButton(
                            onClick = { if (state.weeklyTopMixSongs.isNotEmpty()) vm.playWeeklyTopMix() },
                            fillColor = p.ctaFill,
                            lipColor = p.ctaLip,
                            lipHeight = 3.dp,
                            shadowElevation = 6.dp,
                            modifier = Modifier.height(38.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("Top Mix", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.kilo.ui.sunpop.SunpopCartridgeTile(
                            tint = Color(0xFFFF4D36),
                            shape = RoundedCornerShape(16.dp),
                            lipHeight = 3.dp,
                            modifier = Modifier.weight(1f).height(68.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "${state.weeklyMinutesListened}m",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text("THIS WEEK", color = Color.White.copy(alpha = 0.88f), fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }
                        com.example.kilo.ui.sunpop.SunpopCartridgeTile(
                            tint = Color(0xFF7B4DFF),
                            shape = RoundedCornerShape(16.dp),
                            lipHeight = 3.dp,
                            modifier = Modifier.weight(1f).height(68.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = state.weeklyTopTrackTitle.ifBlank { "—" },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("#1 TRACK", color = Color.White.copy(alpha = 0.88f), fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }
                        com.example.kilo.ui.sunpop.SunpopCartridgeTile(
                            tint = Color(0xFF00B4D8),
                            shape = RoundedCornerShape(16.dp),
                            lipHeight = 3.dp,
                            modifier = Modifier.weight(1f).height(68.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = state.weeklyTopArtist.ifBlank { "—" },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("#1 ARTIST", color = Color.White.copy(alpha = 0.88f), fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        item {
            KiloCard(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                backgroundBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.3f), primaryPanelColor(skin))),
                borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), skin.foreground.copy(alpha = 0.06f))),
                contentPadding = 18.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = accent, modifier = Modifier.size(27.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(state.displayName.trim().ifBlank { "Listener" }, color = skin.foreground, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (state.isLoggedIn) "YouTube Music connected"
                            else "On-device profile \u00B7 sign in for online playlists",
                            color = skin.foreground.copy(alpha = 0.66f), fontSize = 12.sp
                        )
                    }
                    if (state.isLoggedIn) {
                        IconButton(onClick = { vm.toggleAccountManager(true) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Manage accounts", tint = accent)
                        }
                    } else {
                        TextButton(onClick = vm::openWebLogin) {
                            Text("Sign in", color = accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item {
            HomeSectionHeading("Listening Stats", "A quick snapshot of your listening", accent)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YouStatCard("Played", (dna?.tracksAnalyzed ?: recentCount).toString(), accent, skin, Modifier.weight(1f))
                YouStatCard("Liked", likedCount.toString(), accent, skin, Modifier.weight(1f))
                YouStatCard("Discovery", "${dna?.discoveryScore ?: 0}%", accent, skin, Modifier.weight(1f))
            }
        }
        item {
            HomeSectionHeading("Music DNA", dna?.personality ?: "Your sound is taking shape", accent)
            KiloCard(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                backgroundBrush = Brush.linearGradient(listOf(LocalSunpopPalette.current.accentTertiary.copy(alpha = if (LocalSunpopPalette.current.isDark) 0.22f else 0.14f), primaryPanelColor(skin))),
                borderBrush = Brush.linearGradient(listOf(accent.copy(alpha = 0.25f), skin.foreground.copy(alpha = 0.05f))), contentPadding = 16.dp
            ) {
                Text("Genres", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text((dna?.topGenres.orEmpty().ifEmpty { state.listenerProfile.favoriteGenres.toList() }.take(4).joinToString(" \u00B7 ")).ifBlank { "Choose genres in Personalisation" }, color = skin.foreground, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                Text("Artists", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                Text((dna?.topArtists.orEmpty().ifEmpty { state.listenerProfile.followedArtists.toList() }.take(4).joinToString(" \u00B7 ")).ifBlank { "Follow artists to shape your recommendations" }, color = skin.foreground, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item {
            HomeSectionHeading("Personalisation & Settings", "Adjust how KILO fits you", accent)
            SettingsGroupCard {
                SettingsRowItem(Icons.Default.Tune, "Personalisation Settings", "Moods, genres, artists, languages and discovery", onClick = vm::openPersonalizationWizard)
                HorizontalDivider(color = skin.foreground.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRowItem(Icons.Default.PlayArrow, "Playback Settings", "Speed, repeat, DJ mode and sleep timer", onClick = { vm.setScreen(ScreenNav.PLAYBACK_SETTINGS) })
                HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRowItem(Icons.Default.Equalizer, "Audio Settings", "Equalizer and sound controls", onClick = { vm.setScreen(ScreenNav.EQUALIZER) })
                HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRowItem(Icons.Default.DirectionsCar, "Android Auto Settings", "Layouts and driving options", onClick = { vm.setScreen(ScreenNav.ANDROID_AUTO_SETTINGS) })
                HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRowItem(Icons.Default.Download, "Downloads & Storage", "Manage offline music", onClick = { vm.setScreen(ScreenNav.OFFLINE) })
                HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRowItem(Icons.Default.Palette, "Appearance", "Themes and player styles", onClick = { vm.setScreen(ScreenNav.APPEARANCE) })
                HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRowItem(Icons.Default.Link, "Sources", "Optional lossless source bridge", onClick = { vm.setScreen(ScreenNav.SOURCES) })
                HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRowItem(Icons.Default.Info, "About & Updates", "Version details and in-app updates", onClick = { vm.setScreen(ScreenNav.ABOUT_UPDATES) })
            }
        }
    }
}

@Composable
private fun SourcesScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    var provider by remember(state.losslessSourceProvider) { mutableStateOf(state.losslessSourceProvider) }
    var sourceUrl by remember(state.losslessSourceUrl) { mutableStateOf(state.losslessSourceUrl) }
    var sourceToken by remember { mutableStateOf("") }

    // Check Spotify status on screen enter
    val scope = rememberCoroutineScope()
    val zipImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importSpotifyDataZip)
    }
    var customClientIdInput by remember(state.customSpotifyClientId) { mutableStateOf(state.customSpotifyClientId) }
    LaunchedEffect(Unit) {
        vm.checkSpotifyStatus()
    }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops))) {
        val sp = LocalSunpopPalette.current
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = sp.ink)
            }
            Column {
                Text("CONNECTIONS", color = sp.ctaFill, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text("Sources", color = sp.ink, fontSize = 25.sp, fontWeight = FontWeight.Black)
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Spotify Section
            item {
                Text("SPOTIFY", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp))
                SettingsGroupCard {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Spotify", color = LocalSunpopPalette.current.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("Access your Spotify library, playlists, and liked songs. Audio plays via hybrid YouTube Music streams.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            Switch(
                                checked = state.spotifyEnabled,
                                onCheckedChange = { vm.setSpotifyEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF1DB954),
                                    checkedTrackColor = Color(0xFF1DB954).copy(alpha = 0.5f)
                                )
                            )
                        }
                        if (state.spotifyEnabled) {
                            HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 4.dp))
                            if (state.spotifyLoggedIn) {
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text("Connected", color = Color(0xFF1DB954), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Text(state.spotifyStatus, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { vm.signOutSpotify() }) {
                                            Text("Sign out", color = Color(0xFF1DB954), fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(onClick = { vm.setSpotifyEnabled(false) }) {
                                            Text("Disable source", color = LocalSunpopPalette.current.mutedInk)
                                        }
                                    }
                                    // Open Spotify WebView button
                                    OutlinedButton(
                                        onClick = { vm.setScreen(ScreenNav.SPOTIFY_WEBVIEW) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, SpotifyColors.GREEN.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = SpotifyColors.GREEN.copy(alpha = 0.1f),
                                            contentColor = SpotifyColors.GREEN
                                        ),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                            Icon(Icons.Default.Web, contentDescription = null, tint = SpotifyColors.GREEN, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Open Spotify WebView", color = SpotifyColors.GREEN, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.width(4.dp))
                                            Text("(Native browsing: Daily Mix, Discover Weekly, Albums, Playlists)", color = SpotifyColors.GREEN.copy(alpha = 0.7f), fontSize = 11.sp)
                                        }
                                    }
                                    Button(
                                        onClick = { vm.syncSpotifyLibraryInBackground() },
                                        enabled = !state.spotifySyncProgress.isSyncing,
                                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyColors.GREEN, contentColor = Color.Black),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sync Liked & Playlists in Background", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            } else {
                                Text(state.spotifyStatus, color = accent, fontSize = 12.sp)
                                Button(
                                    onClick = { vm.openSpotifyLogin() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954))
                                ) {
                                    Text("Sign in to Spotify", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                                Text("Opens Spotify Web login. After signing in, your catalog will be available for hybrid playback.", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                        } else {
                            Text("Enable Spotify to access your library and use hybrid playback (Spotify metadata + YouTube Music audio).", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, lineHeight = 15.sp)
                        }

                        if (state.spotifySyncProgress.isSyncing) {
                            val sp = state.spotifySyncProgress
                            Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(LocalSunpopPalette.current.glassFill)
                                        .border(1.dp, SpotifyColors.GREEN.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(color = SpotifyColors.GREEN, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = "Syncing Spotify \u00B7 ${sp.matchedCount} / ${sp.totalCount.coerceAtLeast(1)} songs",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                // Linear progress bar showing actual progress
                                LinearProgressIndicator(
                                    progress = sp.progress.coerceIn(0f, 1f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .height(4.dp),
                                    color = SpotifyColors.GREEN,
                                    trackColor = SpotifyColors.GREEN.copy(alpha = 0.2f)
                                )
                            }
                        }

                        HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))
                        Text("OFFLINE IMPORT (NO LOGIN REQUIRED)", color = LocalSunpopPalette.current.mutedInk, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        OutlinedButton(
                            onClick = { zipImportPicker.launch(arrayOf("application/zip", "application/x-zip-compressed")) },
                            enabled = !state.spotifySyncProgress.isSyncing,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, SpotifyColors.GREEN.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, tint = SpotifyColors.GREEN, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import Spotify Data ZIP", color = SpotifyColors.GREEN, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text(
                            "Parses YourLibrary.json, Playlist*.json, Follow.json, and StreamingHistory*.json offline to import your library and personalize Daily Mixes.",
                            color = LocalSunpopPalette.current.mutedInk,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }

            // Mode 3: Custom Spotify Developer App (OAuth)
            item {
                Text("CUSTOM SPOTIFY DEVELOPER APP (OAUTH)", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp))
                SettingsGroupCard {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Bring Your Own Key (PKCE OAuth)", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Connect with your own Spotify Developer Client ID (redirect URI: kilo://spotify-callback) to import Top Tracks, Top Artists, Recently Played, and Playlists.", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, lineHeight = 16.sp)
                        OutlinedTextField(
                            value = customClientIdInput,
                            onValueChange = { customClientIdInput = it.trim() },
                            label = { Text("Spotify Client ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.startCustomSpotifyOAuth(customClientIdInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = SpotifyColors.GREEN, contentColor = Color.Black),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(if (state.customSpotifyOAuthConnected) "Reconnect OAuth" else "Connect OAuth", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            if (state.customSpotifyOAuthConnected) {
                                OutlinedButton(
                                    onClick = { vm.syncCustomSpotifyOAuth() },
                                    enabled = !state.spotifySyncProgress.isSyncing,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Sync", color = SpotifyColors.GREEN, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = { vm.disconnectCustomSpotifyOAuth() }) {
                                    Text("Disconnect", color = Color(0xFFFF8A80), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Source Mode Selector
            item {
                Text("SOURCE MODE", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp))
                SettingsGroupCard {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Music Source Mode", color = LocalSunpopPalette.current.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Choose which music sources KILO should use for browsing and playback.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp)

                        // Spotify Only
                        SourceModeCard(
                            title = "Spotify Only",
                            subtitle = "Browse Spotify catalog (Daily Mix, Discover Weekly, Albums, Playlists). Playback via YouTube Music/FLAC hybrid.",
                            icon = Icons.Default.MusicNote,
                            accent = SpotifyColors.GREEN,
                            isSelected = state.sourceMode == "spotify_only",
                            skin = skin,
                            onClick = { vm.setSourceMode("spotify_only") }
                        )
                        // YouTube Music Only
                        SourceModeCard(
                            title = "YouTube Music Only",
                            subtitle = "Full YouTube Music catalog, your library, mixes, and official playlists.",
                            icon = Icons.Default.PlayCircle,
                            accent = Color(0xFFFF0000),
                            isSelected = state.sourceMode == "youtube_only",
                            skin = skin,
                            onClick = { vm.setSourceMode("youtube_only") }
                        )
                        // Hybrid (Both)
                        SourceModeCard(
                            title = "Hybrid (Both)",
                            subtitle = "Best of both — Spotify catalog browsing + YouTube Music/FLAC playback.",
                            icon = Icons.Default.AutoAwesome,
                            accent = accent,
                            isSelected = state.sourceMode == "both",
                            skin = skin,
                            onClick = { vm.setSourceMode("both") }
                        )
                    }
                }
            }

            // Lossless Source Section
            item {
                Text("LOSSLESS SOURCE", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp))
                SettingsGroupCard {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Connect a source bridge", color = LocalSunpopPalette.current.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Choose the provider label, then enter a KILO-compatible HTTPS manifest URL and credentials supplied by a source you’re authorized to use. This does not connect directly to Qobuz, Tidal, or Deezer by itself.",
                            color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(listOf("Qobuz", "Tidal", "Deezer", "Custom")) { name ->
                                FilterChip(
                                    selected = provider.equals(if (name == "Custom") "Custom source" else "$name bridge", ignoreCase = true),
                                    onClick = { provider = if (name == "Custom") "Custom source" else "$name bridge" },
                                    label = { Text(name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.25f),
                                        selectedLabelColor = LocalSunpopPalette.current.ink,
                                        labelColor = LocalSunpopPalette.current.mutedInk
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = sourceUrl,
                            onValueChange = { sourceUrl = it },
                            label = { Text("${provider} manifest URL") },
                            placeholder = { Text("https://your-authorized-bridge.example") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocalSunpopPalette.current.ink, unfocusedTextColor = LocalSunpopPalette.current.ink,
                                focusedBorderColor = accent, unfocusedBorderColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.35f),
                                focusedLabelColor = accent, unfocusedLabelColor = LocalSunpopPalette.current.mutedInk
                            )
                        )
                        OutlinedTextField(
                            value = sourceToken,
                            onValueChange = { sourceToken = it },
                            label = { Text(if (state.losslessSourceHasToken) "Access token (saved securely; blank keeps current)" else "Optional access token") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocalSunpopPalette.current.ink, unfocusedTextColor = LocalSunpopPalette.current.ink,
                                focusedBorderColor = accent, unfocusedBorderColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.35f),
                                focusedLabelColor = accent, unfocusedLabelColor = LocalSunpopPalette.current.mutedInk
                            )
                        )
                        Text(state.losslessSourceStatus, color = accent, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { vm.configureLosslessSource(sourceUrl, sourceToken, provider); sourceToken = "" },
                                enabled = sourceUrl.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent)
                            ) { Text("Test & save", color = if (skin.isLight) Color.White else Color.Black) }
                            if (state.losslessSourceEnabled) TextButton(onClick = vm::disableLosslessSource) { Text("Disconnect", color = accent) }
                        }
                        Text("KILO checks that the bridge offers search and stream endpoints, validates matching track metadata, and falls back to YouTube Music when no lossless match is available.", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }
        }
    }

}

@Composable
private fun SpotifyWebViewScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val context = LocalContext.current
    val bridgeController = rememberSpotifyBridgeController()
    val playbackController = remember { SpotifyPlaybackController(context, bridgeController) }
    var showLoginDialog by remember { mutableStateOf(false) }

    // Collect syncedState as Compose state to avoid StateFlow.value in composition
    val syncedState by playbackController.syncedState.collectAsState()

    // Connect MediaController for notifications and Android Auto
    LaunchedEffect(Unit) {
        vm.connectMediaController()
        val controller = vm.getMediaController()
        if (controller != null) {
            playbackController.setMediaController(controller)
        }
    }

    // Track Spotify active state for MediaController metadata
    val spotifyActive = remember { mutableStateOf(false) }
    // Collect StateFlow in LaunchedEffect using coroutine scope
    LaunchedEffect(playbackController.syncedState) {
        playbackController.syncedState.collect { synced ->
            if (synced != null) {
                vm.updateSpotifyWebViewPlaybackState(synced)
                val isPlaying = synced.isPlaying && !synced.isBuffering
                if (isPlaying != spotifyActive.value) {
                    spotifyActive.value = isPlaying
                    playbackController.setSpotifyActive(isPlaying)
                }
            } else if (spotifyActive.value) {
                spotifyActive.value = false
                playbackController.setSpotifyActive(false)
            }
        }
    }

    // Sync Spotify library from WebView bridge
    LaunchedEffect(bridgeController) {
        bridgeController.setLibraryListener { library ->
            if (library != null) {
                vm.updateSpotifyLibrary(library)
            }
        }
    }

    LaunchedEffect(state.spotifyLoggedIn) {
        if (!state.spotifyLoggedIn) {
            showLoginDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            
            .navigationBarsPadding()
            .statusBarsPadding()
    ) {
        // Top bar with back button and title
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(primaryPanelColor(skin))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.setScreen(ScreenNav.HOME) }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink, modifier = Modifier.size(24.dp))
                }
                Text("Spotify", color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Box(modifier = Modifier.weight(1f))
                // Playback controls when playing
                if (syncedState?.isPlaying == true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = { playbackController.previous() }) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = SpotifyColors.GREEN, modifier = Modifier.size(24.dp))
                        }
                        IconButton(onClick = { playbackController.pause() }) {
                            Icon(Icons.Default.Pause, contentDescription = "Pause", tint = SpotifyColors.GREEN, modifier = Modifier.size(24.dp))
                        }
                        IconButton(onClick = { playbackController.next() }) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = SpotifyColors.GREEN, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }

        // Main WebView area
        Box(modifier = Modifier.fillMaxSize()) {
            SpotifyWebViewBridge(
                modifier = Modifier.fillMaxSize(),
                onReady = { controller ->
                    // WebView reference is handled internally
                },
                onStateChange = { state ->
                    playbackController._webViewState.value = state
                },
                onQueueChange = { queue ->
                    // Queue updated
                },
                onLibraryChange = { library ->
                    if (library != null) {
                        vm.updateSpotifyLibrary(library)
                    }
                },
                onError = { error ->
                    Log.w("KiloSpotifyWebView", "Bridge error: " + error)
                }
            )
        }
    }

    if (showLoginDialog) {
        SpotifyLoginDialog(
            onLoginSuccess = {
                showLoginDialog = false
                vm.onSpotifyLoginSuccess()
            },
            onDismiss = {
                showLoginDialog = false
                vm.setScreen(ScreenNav.HOME)
            }
        )
    }
}

@Composable
private fun SpotifyAlbumDetailScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val album = state.selectedSpotifyAlbum
    var albumTracks by remember { mutableStateOf<List<HybridTrack>>(emptyList()) }
    var loadingTracks by remember { mutableStateOf(true) }

    if (album == null) {
        // Fallback if no album selected
        Box(modifier = Modifier.fillMaxSize().navigationBarsPadding().statusBarsPadding(),
            contentAlignment = Alignment.Center) {
            Text("No album selected", color = LocalSunpopPalette.current.ink.copy(alpha = 0.62f), fontSize = 16.sp)
        }
        return
    }

    // Fetch album tracks when screen opens
    LaunchedEffect(album.id) {
        loadingTracks = true
        val provider = com.example.kilo.streaming.HybridSourceRegistry.getProvider(com.example.kilo.streaming.HybridSourceRegistry.SOURCE_ID_SPOTIFY) as? com.example.kilo.spotify.SpotifySourceProvider
        provider?.let {
            val tracks = it.fetchAlbumTracks(album.id.removePrefix("spotify:album:"), 100)
            albumTracks = tracks
        }
        loadingTracks = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            
            .navigationBarsPadding()
            .statusBarsPadding()
    ) {
        // Top bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(primaryPanelColor(skin))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.handleSystemBack() }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink, modifier = Modifier.size(24.dp))
                }
                Text(album.name, color = LocalSunpopPalette.current.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(modifier = Modifier.weight(1f))
            }
        }

        // Album content
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Album header with artwork
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Album artwork
                Box(modifier = Modifier.size(120.dp).clip(RoundedCornerShape(8.dp))) {
                    val imageUrl = album.coverUrl.ifBlank { "https://i.scdn.co/image/${album.id.removePrefix("spotify:album:")}" }
                    androidx.compose.foundation.Image(
                        painter = coil.compose.rememberImagePainter(imageUrl),
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Album info
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(album.name, color = LocalSunpopPalette.current.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(album.artist, color = LocalSunpopPalette.current.ink.copy(alpha = 0.8f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${album.totalTracks} songs \u00B7 ${album.releaseDate.take(4)}", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            // Play album from first track
                            albumTracks.firstOrNull()?.let { track ->
                                val trackItem = track.toSongItemClean().copy(album = album.name)
                                vm.playSongFromShelf(trackItem, albumTracks.map { it.toSongItemClean().copy(album = album.name) }, "spotify_album")
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = SpotifyColors.GREEN), enabled = albumTracks.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
                                Text("Play", color = Color.Black, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Button(onClick = {
                            // Add to queue
                            vm.addToQueue(albumTracks.map { it.toSongItemClean().copy(album = album.name) })
                        }, colors = ButtonDefaults.buttonColors(containerColor = primaryPanelColor(skin)), enabled = albumTracks.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.QueueMusic, contentDescription = null, tint = LocalSunpopPalette.current.ink)
                                Text("Add to queue", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Tracks list
            if (loadingTracks) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Loading tracks...", color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp)
                }
            } else if (albumTracks.isNotEmpty()) {
                KiloSection("TRACKS", accent = accent)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        albumTracks,
                        key = { index, track -> "spotify-album-track-${track.rawId}-$index" },
                        contentType = { _, _ -> "song" }
                    ) { index, track ->
                        val trackItem = track.toSongItemClean().copy(album = album.name)
                        BitchordSongRowItem(
                            song = trackItem,
                            isCurrent = state.activeSong.id == trackItem.id,
                            onClick = { vm.playSongFromShelf(trackItem, albumTracks.map { it.toSongItemClean().copy(album = album.name) }, "spotify_album") },
                            vm = vm
                        )
                    }
                }
            } else {
                Text("No tracks found", color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp))
            }
        }
    }
}

@Composable
private fun SpotifyPlaylistDetailScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val playlist = state.selectedSpotifyPlaylist
    var playlistTracks by remember { mutableStateOf<List<HybridTrack>>(emptyList()) }
    var loadingTracks by remember { mutableStateOf(true) }
    var playlistOwner by remember { mutableStateOf("Unknown") }

    if (playlist == null) {
        // Fallback if no playlist selected
        Box(modifier = Modifier.fillMaxSize().navigationBarsPadding().statusBarsPadding(),
            contentAlignment = Alignment.Center) {
            Text("No playlist selected", color = LocalSunpopPalette.current.ink.copy(alpha = 0.62f), fontSize = 16.sp)
        }
        return
    }

    val context = LocalContext.current
    // Fetch playlist details and tracks when screen opens
    LaunchedEffect(playlist.id) {
        loadingTracks = true
        val cleanId = playlist.id.removePrefix("spotify:playlist:")
        val provider = (com.example.kilo.streaming.HybridSourceRegistry.getProvider(com.example.kilo.streaming.HybridSourceRegistry.SOURCE_ID_SPOTIFY) as? com.example.kilo.spotify.SpotifySourceProvider)
            ?: com.example.kilo.spotify.SpotifySourceProvider(
                context,
                com.example.kilo.streaming.ConfiguredSource(
                    id = com.example.kilo.streaming.HybridSourceRegistry.SOURCE_ID_SPOTIFY,
                    name = "Spotify",
                    type = com.example.kilo.streaming.SourceType.SPOTIFY,
                    enabled = true,
                    priority = 0
                )
            )
        val result = provider.fetchPlaylistDetails(cleanId, Int.MAX_VALUE)
        if (result != null && result.second.isNotEmpty()) {
            playlistTracks = result.second
            playlistOwner = result.first.owner
        } else {
            val importedMatch = state.savedPlaylists.firstOrNull { imp ->
                imp.id.endsWith("_$cleanId") || imp.id == cleanId || imp.name.equals(playlist.name, ignoreCase = true)
            }
            if (importedMatch != null && importedMatch.songs.isNotEmpty()) {
                playlistTracks = importedMatch.songs.map { s ->
                    HybridTrack(
                        canonicalId = s.id,
                        rawId = s.id,
                        sourceId = com.example.kilo.streaming.HybridSourceRegistry.SOURCE_ID_SPOTIFY,
                        title = s.title,
                        artist = s.artist,
                        album = s.album,
                        coverUrl = s.coverUrl,
                        durationMs = s.durationMs,
                        codecBadge = "Spotify • Imported",
                        isLossless = false,
                        isExplicit = false
                    )
                }
                playlistOwner = "Spotify"
            }
        }
        loadingTracks = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            
            .navigationBarsPadding()
            .statusBarsPadding()
    ) {
        // Top bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(primaryPanelColor(skin))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.handleSystemBack() }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink, modifier = Modifier.size(24.dp))
                }
                Text(playlist.name, color = LocalSunpopPalette.current.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(modifier = Modifier.weight(1f))
            }
        }

        // Playlist content
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Playlist header with artwork
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Playlist artwork
                Box(modifier = Modifier.size(120.dp).clip(RoundedCornerShape(8.dp))) {
                    if (playlist.coverUrl.isNotBlank()) {
                        androidx.compose.foundation.Image(
                            painter = coil.compose.rememberImagePainter(playlist.coverUrl),
                            contentDescription = playlist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(accent.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.PlaylistPlay, contentDescription = null, tint = accent, modifier = Modifier.size(48.dp))
                        }
                    }
                }

                // Playlist info
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(playlist.name, color = LocalSunpopPalette.current.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("By $playlistOwner", color = LocalSunpopPalette.current.ink.copy(alpha = 0.8f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${if (playlistTracks.isNotEmpty()) playlistTracks.size else playlist.trackCount} songs", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)

                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = {
                            // Play playlist from first track
                            playlistTracks.firstOrNull()?.let { track ->
                                val trackItem = track.toSongItemClean()
                                vm.playSongFromShelf(trackItem, playlistTracks.map { it.toSongItemClean() }, "spotify_playlist")
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = SpotifyColors.GREEN), enabled = playlistTracks.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
                                Text("Play", color = Color.Black, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                        Button(onClick = {
                            // Add to queue
                            vm.addToQueue(playlistTracks.map { it.toSongItemClean() })
                        }, colors = ButtonDefaults.buttonColors(containerColor = primaryPanelColor(skin)), enabled = playlistTracks.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.QueueMusic, contentDescription = null, tint = LocalSunpopPalette.current.ink)
                                Text("Queue", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                vm.upscalePlaylistForAndroidAuto(
                                    playlist.name,
                                    playlistTracks.map { it.toSongItemClean() }
                                )
                            },
                            enabled = playlistTracks.isNotEmpty()
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = accent)
                            Spacer(Modifier.width(6.dp))
                            Text("Preload FLAC", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }

            // Tracks list
            if (loadingTracks) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Loading tracks...", color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp)
                }
            } else if (playlistTracks.isNotEmpty()) {
                KiloSection("TRACKS", accent = accent)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        playlistTracks,
                        key = { index, track -> "spotify-playlist-track-${track.rawId}-$index" },
                        contentType = { _, _ -> "song" }
                    ) { index, track ->
                        val trackItem = track.toSongItemClean()
                        BitchordSongRowItem(
                            song = trackItem,
                            isCurrent = state.activeSong.id == trackItem.id,
                            onClick = { vm.playSongFromShelf(trackItem, playlistTracks.map { it.toSongItemClean() }, "spotify_playlist") },
                            vm = vm
                        )
                    }
                }
            } else {
                Text("No tracks found", color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp))
            }
        }
    }
}

@Composable
private fun PlaybackSettingsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val accent = LocalSunpopPalette.current.ctaFill
    var showDjGuide by remember { mutableStateOf(false) }
    var selectedSpeed by remember(state.playbackSpeed) { mutableFloatStateOf(state.playbackSpeed) }
    var smartCrossfade by remember { mutableStateOf(CrossfadeSettings.smartEnabled(context)) }
    var gapless by remember { mutableStateOf(CrossfadeSettings.gaplessEnabled(context)) }
    var genreAware by remember { mutableStateOf(CrossfadeSettings.genreAwareEnabled(context)) }
    var transitionIntelligence by remember { mutableStateOf(CrossfadeSettings.intelligenceEnabled(context)) }
    var lyricsEnabled by remember { mutableStateOf(LyricsSettings.enabled(context)) }
    var karaoke by remember { mutableStateOf(LyricsSettings.karaoke(context)) }
    var lyricAutoScroll by remember { mutableStateOf(LyricsSettings.autoScroll(context)) }
    var offlineLyrics by remember { mutableStateOf(LyricsSettings.offlineCache(context)) }
    var lyricTranslation by remember { mutableStateOf(LyricsSettings.translationEnabled(context)) }
    var animatedLyrics by remember { mutableStateOf(LyricsSettings.animatedHighlight(context)) }
    val appPrefs = remember { context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE) }
    var playUpscaledFromStart by remember { mutableStateOf(appPrefs.getBoolean("play_upscaled_from_start", true)) }
    var playStrippedFromStart by remember { mutableStateOf(appPrefs.getBoolean("play_stripped_from_start", true)) }
    var autoOfflineSwitch by remember { mutableStateOf(appPrefs.getBoolean("auto_offline_downloads_switch", true)) }
    val lyricMetrics = remember { LyricsMetrics.snapshot() }
    val transitionMetrics = remember { CrossfadeMetrics.snapshot() }
    val lyricsCacheCount = remember { LyricsCache.memorySize() }
    var timerNowMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.sleepTimerEndsAtMs) {
        while (state.sleepTimerEndsAtMs != null) {
            timerNowMs = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }
    val timerRemainingMs = state.sleepTimerEndsAtMs?.let { (it - timerNowMs).coerceAtLeast(0L) }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops)).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("LISTENING", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                Text("Playback Settings", color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text("Control how music plays on this device.", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        SettingsSectionHeader("PLAYBACK")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Playback speed", modifier = Modifier.weight(1f), color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("${String.format(Locale.ROOT, "%.2f", selectedSpeed).trimEnd('0').trimEnd('.')}×", color = accent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
                Slider(
                    value = selectedSpeed,
                    onValueChange = { selectedSpeed = it },
                    onValueChangeFinished = { vm.setPlaybackSpeed(selectedSpeed) },
                    valueRange = 0.5f..2f,
                    steps = 5,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0.5×", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                    Text("1× is normal", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                    Text("2×", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Skip silence", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Skip quiet gaps in supported audio.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                    }
                    Switch(checked = state.skipSilenceEnabled, onCheckedChange = vm::setSkipSilenceEnabled)
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Repeat this track", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Keep the current song on repeat.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                    }
                    Switch(checked = state.repeatCurrentTrack, onCheckedChange = vm::setRepeatCurrentTrack)
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Play upscaled song from start", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Restart from 0:00 when 24-bit FLAC upscaling finishes.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                    }
                    Switch(
                        checked = playUpscaledFromStart,
                        onCheckedChange = { enabled ->
                            playUpscaledFromStart = enabled
                            appPrefs.edit().putBoolean("play_upscaled_from_start", enabled).apply()
                        }
                    )
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Play vocally stripped song from start", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Restart from 0:00 when vocal separation finishes.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                    }
                    Switch(
                        checked = playStrippedFromStart,
                        onCheckedChange = { enabled ->
                            playStrippedFromStart = enabled
                            appPrefs.edit().putBoolean("play_stripped_from_start", enabled).apply()
                        }
                    )
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-switch to Downloads offline", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Play downloaded tracks when internet drops and resume when back.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                    }
                    Switch(
                        checked = autoOfflineSwitch,
                        onCheckedChange = { enabled ->
                            autoOfflineSwitch = enabled
                            appPrefs.edit().putBoolean("auto_offline_downloads_switch", enabled).apply()
                        }
                    )
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                var showThemeStudioSheet by remember { mutableStateOf(false) }
                var showPlayerStyleSheet by remember { mutableStateOf(false) }
                var showDeckRecipeSheet by remember { mutableStateOf(false) }
                var showHomeLayoutEditorSheet by remember { mutableStateOf(false) }
                var showSparkStudioSheet by remember { mutableStateOf(false) }
                if (showThemeStudioSheet) {
                    com.example.kilo.ui.sunpop.SunpopThemeStudioSheet(onDismiss = { showThemeStudioSheet = false })
                }
                if (showPlayerStyleSheet) {
                    com.example.kilo.ui.sunpop.SunpopPlayerStylePickerSheet(onDismiss = { showPlayerStyleSheet = false })
                }
                if (showDeckRecipeSheet) {
                    com.example.kilo.ui.sunpop.PlayerRecipeDeckEditorSheet(onDismiss = { showDeckRecipeSheet = false })
                }
                if (showHomeLayoutEditorSheet) {
                    com.example.kilo.ui.sunpop.HomeLayoutEditorSheet(onDismiss = { showHomeLayoutEditorSheet = false })
                }
                if (showSparkStudioSheet) {
                    com.example.kilo.ui.sunpop.SparkDiscoveryStudioSheet(onDismiss = { showSparkStudioSheet = false })
                }
                val settingsP = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
                val settingsInk = settingsP.ink
                val settingsMuted = settingsP.mutedInk
                val settingsDiv = settingsP.ink.copy(alpha = 0.10f)
                val settingsAccent = settingsP.ctaFill
                Row(
                    Modifier.fillMaxWidth().clickable { showThemeStudioSheet = true }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Sunpop Theme Gallery (15 Themes)", color = settingsInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("01 Classic through 15 Paper Sticker · each with its own layout, feel & matching player deck", color = settingsMuted, fontSize = 12.sp)
                    }
                    Text("Open", color = settingsAccent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                HorizontalDivider(color = settingsDiv, modifier = Modifier.padding(vertical = 5.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { showPlayerStyleSheet = true }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Player Style Studio (5 Styles)", color = settingsInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Sunpop Toyetic, Acrylic Glass, Vinyl Deck (33/45 RPM), Editorial Poster, Drive Focus", color = settingsMuted, fontSize = 12.sp)
                    }
                    Text("Open", color = settingsAccent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                HorizontalDivider(color = settingsDiv, modifier = Modifier.padding(vertical = 5.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { showDeckRecipeSheet = true }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("8-Layer Deck Recipe Studio", color = settingsInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("HSV Color Picker, Case/Disc, Companions (+PNG), 4 Charms, Backdrop, Scrubber, Keycaps & Typography", color = settingsMuted, fontSize = 12.sp)
                    }
                    Text("Build", color = settingsAccent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                HorizontalDivider(color = settingsDiv, modifier = Modifier.padding(vertical = 5.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { showHomeLayoutEditorSheet = true }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Home Tile Layout Customizer", color = settingsInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Reorder sections, hide shelves, pick 7 tile blueprints & starter presets", color = settingsMuted, fontSize = 12.sp)
                    }
                    Text("Edit", color = settingsAccent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                HorizontalDivider(color = settingsDiv, modifier = Modifier.padding(vertical = 5.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { showSparkStudioSheet = true }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Spark 4+1 Discovery Engine", color = settingsInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Configure Spark intensity (1-in-5), MMR familiarity λ, energy & era bias", color = settingsMuted, fontSize = 12.sp)
                    }
                    Text("Tune", color = settingsAccent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                HorizontalDivider(color = settingsDiv, modifier = Modifier.padding(vertical = 5.dp))
                Row(
                    Modifier.fillMaxWidth().clickable {
                        val n = com.example.kilo.playback.engine.KiloDiagnosticBuffer.copyToClipboard(context)
                        Toast.makeText(context, "Copied redacted diagnostic log ($n entries)", Toast.LENGTH_SHORT).show()
                    }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Copy Diagnostic Log (Redacted)", color = settingsInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Safe clipboard export of AetherPlay, Oboe, AA & Resolver events (tokens stripped)", color = settingsMuted, fontSize = 12.sp)
                    }
                    Text("Copy", color = settingsAccent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                HorizontalDivider(color = settingsDiv, modifier = Modifier.padding(vertical = 5.dp))
                var resumeOnBtConnect by remember {
                    mutableStateOf(
                        com.example.kilo.playback.engine.PlaybackIntentGuard.isResumeOnBluetoothConnectEnabled(context)
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Resume on Bluetooth Connect", color = settingsInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Prevent cold Bluetooth / headphone connects from auto-playing (default OFF).", color = settingsMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = resumeOnBtConnect,
                        onCheckedChange = { enabled ->
                            resumeOnBtConnect = enabled
                            com.example.kilo.playback.engine.PlaybackIntentGuard.setResumeOnBluetoothConnectEnabled(context, enabled)
                        }
                    )
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                CustomizationToggleRow(
                    title = "Shake to Skip / Shuffle",
                    description = "Shake firmly (> 15 m/s\u00B2, 2.5s cooldown) to skip to the next track",
                    checked = state.shakeToShuffleEnabled,
                    accent = accent,
                    onCheckedChange = vm::setShakeToShuffleEnabled
                )
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                CustomizationToggleRow(
                    title = "Data Saver on Mobile Data",
                    description = "Prefer lighter 64\u201396 kbps streams and pause prefetching on metered cellular data",
                    checked = state.dataSaverMobileEnabled,
                    accent = accent,
                    onCheckedChange = vm::setDataSaverMobileEnabled
                )
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(vertical = 5.dp))
                // Crossfade / Automix settings
                CustomizationToggleRow(
                    title = "Automix crossfade",
                    description = "Smoothly blend transitions between tracks (0-12s)",
                    checked = state.autoMixEnabled,
                    accent = accent,
                    onCheckedChange = vm::setAutoMixEnabled
                )
                if (state.autoMixEnabled) {
                    val crossfadeMs = state.crossfadeDurationMs
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Crossfade duration", color = LocalSunpopPalette.current.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.width(8.dp))
                            Text(if (crossfadeMs == 0L) "Off" else "${crossfadeMs / 1000}s", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            CrossfadeSettings.choicesMs.forEach { duration ->
                                val label = if (duration == 0L) "Off" else "${duration / 1000}s"
                                FilterChip(
                                    selected = crossfadeMs == duration,
                                    onClick = {
                                        vm.setCrossfadeDuration(duration)
                                    },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.26f),
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("HARMONY PERFORMANCE")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Lyrics cache: $lyricsCacheCount / 100 tracks", color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Lyrics fetched: ${lyricMetrics.providerLoads} \u00B7 cache hits: ${lyricMetrics.cacheHits} \u00B7 shares: ${lyricMetrics.sharedCards}", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                Text("Last lyrics load: ${lyricMetrics.lastLoadDurationMs} ms (${lyricMetrics.lastSource})", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                Text("Transition plans: ${transitionMetrics.plans} \u00B7 completed: ${transitionMetrics.completed} \u00B7 failed: ${transitionMetrics.failed}", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                Text("Last transition: ${transitionMetrics.lastMode ?: "none"} \u00B7 ${transitionMetrics.lastDurationMs} ms \u00B7 ${transitionMetrics.lastReason}", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("LYRICS & KARAOKE")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("Enable lyrics", "Show synced lyrics in the full player.", lyricsEnabled),
                    Triple("Karaoke highlighting", "Highlight timed words when a provider supplies word timing.", karaoke),
                    Triple("Follow current line", "Keep the active lyric centered while the song plays.", lyricAutoScroll),
                    Triple("Save lyrics offline", "Keep fetched lyrics on this device for later.", offlineLyrics),
                    Triple("Lyrics translation", "Uses a translation provider when one is configured.", lyricTranslation),
                    Triple("Animated highlighting", "Use a subtle scale animation on the current line.", animatedLyrics)
                ).forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.first, color = LocalSunpopPalette.current.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(item.second, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                        }
                        Switch(checked = item.third, onCheckedChange = { enabled ->
                            when (index) {
                                0 -> { lyricsEnabled = enabled; LyricsSettings.setEnabled(context, enabled) }
                                1 -> { karaoke = enabled; LyricsSettings.setKaraoke(context, enabled) }
                                2 -> { lyricAutoScroll = enabled; LyricsSettings.setAutoScroll(context, enabled) }
                                3 -> { offlineLyrics = enabled; LyricsSettings.setOfflineCache(context, enabled) }
                                4 -> { lyricTranslation = enabled; LyricsSettings.setTranslationEnabled(context, enabled) }
                                5 -> { animatedLyrics = enabled; LyricsSettings.setAnimatedHighlight(context, enabled) }
                            }
                        })
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("AUTOPLAY PLAYLISTS")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    "Add a saved playlist to the end of your current queue. KILO will continue into it when the queued songs finish.",
                    color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
                if (state.savedPlaylists.isEmpty()) {
                    Text(
                        "Save a playlist first, then it will appear here.",
                        color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                } else {
                    state.savedPlaylists.forEachIndexed { index, playlist ->
                        if (index > 0) HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(playlist.name, color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${playlist.songs.size} songs", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                            }
                            TextButton(onClick = { vm.addPlaylistToAutoplay(playlist.id) }) {
                                Text("Add to autoplay", color = accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("DJ MODE")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("DJ mode", color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Use KILO's AutoMix for transitions. Saved BPM and key details can also guide the upcoming queue.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    Switch(checked = state.djModeEnabled, onCheckedChange = vm::setDjModeEnabled)
                }
                TextButton(onClick = { showDjGuide = true }, modifier = Modifier.align(Alignment.End)) {
                    Text("How DJ mode works", color = accent)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("SLEEP TIMER")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    when {
                        state.sleepTimerTrackId != null -> "Playback will pause after this track finishes."
                        timerRemainingMs != null -> "Playback will pause in ${formatMillis(timerRemainingMs)}."
                        else -> "Choose when playback should pause."
                    },
                    color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(15, 30, 45, 60).forEach { minutes ->
                        TextButton(onClick = { vm.setSleepTimer(minutes) }) { Text("${minutes}m", color = accent) }
                    }
                }
                OutlinedButton(
                    onClick = { vm.setSleepTimerAfterCurrentTrack() },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = state.activeSong.id.isNotBlank()
                ) { Text("After this track", color = LocalSunpopPalette.current.ink) }
                if (state.sleepTimerMinutes != null || state.sleepTimerTrackId != null) {
                    TextButton(onClick = vm::cancelSleepTimer, modifier = Modifier.align(Alignment.End)) {
                        Text("Cancel timer", color = accent)
                    }
                }
            }
        }
    }
    if (showDjGuide) {
        KiloStepGuideDialog(
            title = "How DJ mode works",
            steps = listOf(
                KiloGuideStep("Turn it on", "Enable DJ mode here. It also turns on KILO's existing AutoMix if AutoMix was off."),
                KiloGuideStep("The current song stays put", "DJ mode only arranges tracks after the song already playing. It does not replace the player or restart the current track."),
                KiloGuideStep("Queue matching", "If a track already has saved BPM, key, or energy details, KILO can use them to place more compatible tracks closer together."),
                KiloGuideStep("What happens today", "KILO does not currently analyze tracks automatically. Until analysis is available, DJ mode uses the existing AutoMix transition and leaves unscored songs in their normal order."),
            ),
            accent = accent,
            onDismiss = { showDjGuide = false }
        )
    }
}

private data class KiloGuideStep(val heading: String, val detail: String)

@Composable
private fun KiloStepGuideDialog(
    title: String,
    steps: List<KiloGuideStep>,
    accent: Color,
    onDismiss: () -> Unit
) {
    var stepIndex by remember(title) { mutableIntStateOf(0) }
    if (steps.isEmpty()) return
    val current = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalSunpopPalette.current.elevated,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                Text("Step ${stepIndex + 1} of ${steps.size}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(
                    progress = { (stepIndex + 1f) / steps.size },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent,
                    trackColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.22f)
                )
                Text(current.heading, color = LocalSunpopPalette.current.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(current.detail, color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp, lineHeight = 21.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (stepIndex == steps.lastIndex) onDismiss() else stepIndex++ }) {
                Text(if (stepIndex == steps.lastIndex) "Done" else "Next", color = accent)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Skip tour", color = LocalSunpopPalette.current.mutedInk) }
                if (stepIndex > 0) TextButton(onClick = { stepIndex-- }) { Text("Back", color = accent) }
            }
        }
    )
}

@Composable
private fun AboutUpdatesScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val accent = LocalSunpopPalette.current.ctaFill
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops)).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("KILO", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                Text("About & Updates", color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        SettingsSectionHeader("INSTALLED VERSION")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("KILO ${BuildConfig.VERSION_NAME}", color = LocalSunpopPalette.current.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("This is the version installed on this device.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
            }
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.replayFeatureTour() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Replay 3.9.0 Sunpop Tour", color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Fast interactive spotlight walkthrough of the new layout", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LocalSunpopPalette.current.ctaFill)
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("APP UPDATES")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    state.updateCheckMessage,
                    color = if (state.updateAvailable) accent else Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                if (state.updateAvailable) {
                    Text(
                        "KILO ${state.updateVersionName} \u00B7 ${if (state.latestApkSizeBytes > 0L) String.format(Locale.ROOT, "%.1f MB", state.latestApkSizeBytes / (1024f * 1024f)) else "APK size unavailable"}",
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    if (state.latestReleaseNotes.isNotBlank()) {
                        Text(
                            state.latestReleaseNotes.trim(), color = LocalSunpopPalette.current.mutedInk,
                            fontSize = 11.sp, maxLines = 5, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
                if (state.isDownloadingUpdate) {
                    LinearProgressIndicator(
                        progress = { (state.updateDownloadProgress ?: 0).coerceIn(0, 100) / 100f },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        color = accent,
                        trackColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.22f)
                    )
                    Text("${state.updateDownloadProgress ?: 0}% downloaded", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, modifier = Modifier.padding(start = 16.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = vm::checkForUpdates, enabled = !state.isCheckingForUpdates && !state.isDownloadingUpdate) {
                        if (state.isCheckingForUpdates) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (state.isCheckingForUpdates) "Checking..." else "Check for updates")
                    }
                    when {
                        state.isDownloadingUpdate -> Text("Downloading...", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        state.downloadedUpdateUri != null && !state.updateInstallerStarted -> Button(onClick = vm::installDownloadedUpdate) { Text("Continue install") }
                        state.updateAvailable && state.downloadedUpdateUri == null -> Button(onClick = vm::downloadUpdate) { Text("Download update") }
                        state.updateInstallerStarted -> Text("Follow Android's installer to finish.", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun YouStatCard(title: String, value: String, accent: Color, skin: SkinTheme, modifier: Modifier = Modifier) {
    val tint = remember(title, accent) {
        when {
            title.contains("song", true) || title.contains("like", true) -> Color(0xFFFF4D36)
            title.contains("play", true) -> Color(0xFF7B4DFF)
            title.contains("down", true) || title.contains("off", true) -> Color(0xFF00B4D8)
            title.contains("art", true) -> Color(0xFFFF9F1C)
            title.contains("min", true) || title.contains("time", true) -> Color(0xFF00C48C)
            else -> com.example.kilo.ui.sunpop.SunpopDeckColors.pick(kotlin.math.abs(title.hashCode()))
        }
    }
    com.example.kilo.ui.sunpop.SunpopCartridgeTile(
        tint = tint,
        shape = RoundedCornerShape(18.dp),
        lipHeight = 3.dp,
        modifier = modifier.height(72.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                value,
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                title.uppercase(),
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun KiloBrowseScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val adaptiveProfile = LocalAdaptiveLayoutProfile.current
    val browseGutter = (adaptiveProfile?.screen?.horizontalPaddingDp ?: 18).dp
    val browseWidth = adaptiveProfile?.window?.widthDp ?: LocalConfiguration.current.screenWidthDp
    val browseColumns = adaptiveProfile?.screen?.columns ?: 2
    val browseCardWidth = ResponsiveGridEngine.cardWidthDp(
        widthDp = browseWidth,
        columns = browseColumns,
        horizontalPaddingDp = adaptiveProfile?.screen?.horizontalPaddingDp ?: 18,
        gapDp = 10
    ).coerceIn(156, 244).dp
    LaunchedEffect(vm) { vm.loadOfficialPlaylists() }
    val moodNames = (state.listenerProfile.favoriteMoods.sorted() + SmartMoodEngine.allMoodNames())
        .distinctBy { it.lowercase(Locale.ROOT) }
    val genreNames = (state.listenerProfile.favoriteGenres.sorted() + PERSONALIZATION_GENRES)
        .distinctBy { it.lowercase(Locale.ROOT) }
    val languages = (state.listenerProfile.favoriteLanguages.sorted() + PERSONALIZATION_LANGUAGES)
        .distinctBy { it.lowercase(Locale.ROOT) }
    val coverArts = remember(state.homeShelves) { state.homeShelves.flatMap { it.songs }.map { it.coverUrl }.filter(String::isNotBlank) }
    val browseReplaySongs = remember(state.homeShelves) {
        state.homeShelves.firstOrNull {
            it.title.contains("replay lane", ignoreCase = true) ||
                it.title.contains("back in rotation", ignoreCase = true) ||
                it.title.contains("listen again", ignoreCase = true)
        }?.songs.orEmpty()
            .filter { it.videoId.isNotBlank() || it.isDownloaded }
            .distinctBy { it.videoId.ifBlank { it.id } }
            .take(8)
    }
    val browseSongPicks = remember(state.quickPicks, state.homeShelves, state.downloadedSongs, state.playlist, browseReplaySongs) {
        val replayIds = browseReplaySongs.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
        (state.quickPicks + state.homeShelves.filterNot {
            it.title.contains("replay lane", ignoreCase = true) ||
                it.title.contains("back in rotation", ignoreCase = true) ||
                it.title.contains("listen again", ignoreCase = true)
        }.flatMap { it.songs } + state.downloadedSongs + state.playlist)
            .asSequence()
            .filter { it.videoId.isNotBlank() || it.isDownloaded }
            .filter { it.id !in state.notRecommendedIds && it.videoId !in state.notRecommendedIds }
            .filter { !state.filterMatureContent || !it.isExplicit }
            .filterNot { it.videoId.ifBlank { it.id } in replayIds }
            .distinctBy { it.videoId.ifBlank { it.id } }
            .take(12)
            .toList()
    }
    val browseHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val dailyCollections = remember(state.listenerProfile.favoriteGenres, state.listenerProfile.favoriteMoods, state.listenerProfile.followedArtists, browseHour) {
        BrowseDailyCollectionEngine.today(
            hour = browseHour,
            favoriteGenres = state.listenerProfile.favoriteGenres.toList(),
            favoriteMoods = state.listenerProfile.favoriteMoods.toList(),
            followedArtists = state.listenerProfile.followedArtists.toList()
        )
    }
    val collections = listOf("Hidden Gems", "Underground Artists", "Throwback Hits", "Trending Now", "Top Charts")
    val seasonal = listOf("Weekend Vibes", "Monsoon Sessions", "Festival Music", "Late Night Sessions")
    val officialPlaylistEntries = remember(state.officialPlaylistShelves) {
        state.officialPlaylistShelves.flatMap { it.songs }
            .filter { it.playlistId.isNotBlank() }
            .map { it.copy(videoId = "") }
            .distinctBy { it.playlistId }
            .take(40)
    }

    fun browseSearch(query: String) {
        vm.onSearchQueryChanged(query)
        vm.setScreen(ScreenNav.SEARCH)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Explore", color = LocalSunpopPalette.current.ink, fontSize = 29.sp, fontWeight = FontWeight.ExtraBold)
                Text("Search, live radio stations, moods & genres", color = LocalSunpopPalette.current.ink.copy(alpha = 0.63f), fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
            }
        }
        item(key = "explore_search_bar") {
            val p = LocalSunpopPalette.current
            com.example.kilo.ui.sunpop.SunpopGlassSurface(
                palette = p,
                shape = RoundedCornerShape(999.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = browseGutter, vertical = 6.dp)
                    .clickable { vm.setScreen(ScreenNav.SEARCH) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = "Search", tint = p.ctaFill, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Search songs, artists, albums, lyrics...",
                        color = p.mutedInk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    com.example.kilo.ui.sunpop.SunpopSparkBadge(label = "ARCADE", palette = p)
                }
            }
        }
        item(key = "explore_12_hub_grid") {
            val hubs = listOf(
                Triple("Night Drive", Icons.Default.DirectionsCar) { vm.openBrowseCategory("Night Drive", BrowseCategoryKind.MOOD) },
                Triple("Workout", Icons.Default.FitnessCenter) { vm.openBrowseCategory("Workout", BrowseCategoryKind.MOOD) },
                Triple("Focus Flow", Icons.Default.SelfImprovement) { vm.openBrowseCategory("Focus", BrowseCategoryKind.MOOD) },
                Triple("Lo-Fi Chill", Icons.Default.Spa) { vm.openBrowseCategory("Chill", BrowseCategoryKind.MOOD) },
                Triple("Road Trip", Icons.Default.Explore) { vm.openBrowseCategory("Road Trip", BrowseCategoryKind.MOOD) },
                Triple("Throwbacks", Icons.Default.History) { vm.openBrowseCategory("Throwback", BrowseCategoryKind.MOOD) },
                Triple("Indie Gems", Icons.Default.AutoAwesome) { vm.openBrowseCategory("Indie", BrowseCategoryKind.GENRE) },
                Triple("Bollywood", Icons.Default.MusicNote) { vm.openBrowseCategory("Bollywood", BrowseCategoryKind.GENRE) },
                Triple("Hip-Hop", Icons.Default.GraphicEq) { vm.openBrowseCategory("Hip-Hop", BrowseCategoryKind.GENRE) },
                Triple("Electronic", Icons.Default.Bolt) { vm.openBrowseCategory("Electronic", BrowseCategoryKind.GENRE) },
                Triple("Acoustic", Icons.Default.LibraryMusic) { vm.openBrowseCategory("Acoustic", BrowseCategoryKind.GENRE) },
                Triple("Late Night", Icons.Default.Nightlight) { vm.openBrowseCategory("Late Night", BrowseCategoryKind.MOOD) }
            )
            HomeSectionHeading("12 Discovery Categories", "Jump into any vibe or genre in one tap", accent)
            LazyRow(
                contentPadding = PaddingValues(horizontal = browseGutter, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(hubs.chunked(2).withIndex().toList(), key = { (_, pair) -> "hub_col_${pair.first().first}" }) { (colIdx, pair) ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEachIndexed { rowIdx, (label, icon, onTap) ->
                            val hubTint = com.example.kilo.ui.sunpop.SunpopDeckColors.pick(colIdx * 2 + rowIdx)
                            com.example.kilo.ui.sunpop.SunpopCartridgeTile(
                                tint = hubTint,
                                shape = RoundedCornerShape(18.dp),
                                lipHeight = 3.dp,
                                modifier = Modifier.width(136.dp).height(46.dp),
                                onClick = { onTap() }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.24f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "explore_radio_hero_strip") {
            val heroStations = remember(state.customRadioStations, state.radioFavorites, state.radioRecentStations) {
                (state.customRadioStations + state.radioFavorites + state.radioRecentStations)
                    .distinctBy { it.id }
                    .take(10)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = browseGutter, end = browseGutter, top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Radio Stations", color = LocalSunpopPalette.current.ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Live & AI stations, plus your custom streams", color = LocalSunpopPalette.current.ink.copy(alpha = 0.62f), fontSize = 12.sp)
                }
                TextButton(onClick = { vm.setScreen(ScreenNav.RADIO) }) {
                    Text("See All", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = browseGutter),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "explore_radio_live_hub") {
                    val cardShape = RoundedCornerShape(18.dp)
                    Column(
                        modifier = Modifier
                            .width(154.dp)
                            .height(116.dp)
                            .clip(cardShape)
                            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), primaryPanelColor(skin))))
                            .border(1.dp, accent.copy(alpha = 0.35f), cardShape)
                            .clickable { vm.setScreen(ScreenNav.RADIO) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Radio, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Text("LIVE \u00B7 AI", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        }
                        Column {
                            Text("All Radio Stations", color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Browse global & custom stations", color = LocalSunpopPalette.current.ink.copy(alpha = 0.68f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                item(key = "explore_radio_ai_mix") {
                    val cardShape = RoundedCornerShape(18.dp)
                    Column(
                        modifier = Modifier
                            .width(154.dp)
                            .height(116.dp)
                            .clip(cardShape)
                            .background(primaryPanelColor(skin).copy(alpha = 0.85f))
                            .border(1.dp, LocalSunpopPalette.current.ink.copy(alpha = 0.12f), cardShape)
                            .clickable { vm.startPlaylistRadio() }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Text("AI RADIO", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        }
                        Column {
                            Text("Personal AI Radio", color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Infinite mix from your taste", color = LocalSunpopPalette.current.ink.copy(alpha = 0.68f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                items(heroStations, key = { station -> "explore_station_${station.id}" }) { station ->
                    val cardShape = RoundedCornerShape(18.dp)
                    val subtitle = listOf(station.country, station.language).filter(String::isNotBlank).joinToString(" \u00B7 ").ifBlank { "Custom Station" }
                    Column(
                        modifier = Modifier
                            .width(146.dp)
                            .height(116.dp)
                            .clip(cardShape)
                            .background(primaryPanelColor(skin).copy(alpha = 0.85f))
                            .border(1.dp, LocalSunpopPalette.current.ink.copy(alpha = 0.12f), cardShape)
                            .clickable { vm.playRadioStation(station) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (station.favicon.isNotBlank()) {
                                AsyncImage(
                                    model = station.favicon,
                                    contentDescription = station.name,
                                    modifier = Modifier.size(28.dp).clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier.size(28.dp).clip(CircleShape).background(accent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Radio, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                                }
                            }
                            Text(
                                text = station.codec.ifBlank { "LIVE" }.uppercase(Locale.ROOT),
                                color = accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column {
                            Text(station.name, color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(subtitle, color = LocalSunpopPalette.current.ink.copy(alpha = 0.64f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item(key = "browse_quick_access") {
            HomeSectionHeading("Quick access", "Downloads and your collection, one tap away", accent)
            LazyRow(
                contentPadding = PaddingValues(horizontal = browseGutter),
                horizontalArrangement = Arrangement.spacedBy(KiloSpacing.xs)
            ) {
                item(key = "browse_access_liked") {
                    HomeShortcutCard("Liked", Icons.Default.Favorite, accent, skin, Modifier.width(88.dp)) {
                        vm.setLibraryTab(1); vm.setScreen(ScreenNav.LIBRARY)
                    }
                }
                item(key = "browse_access_downloads") {
                    HomeShortcutCard("Downloads", Icons.Default.Download, accent, skin, Modifier.width(88.dp)) { vm.setScreen(ScreenNav.OFFLINE) }
                }
                item(key = "browse_access_playlists") {
                    HomeShortcutCard("Playlists", Icons.Default.QueueMusic, accent, skin, Modifier.width(88.dp)) {
                        vm.setLibraryTab(3); vm.setScreen(ScreenNav.LIBRARY)
                    }
                }
                item(key = "browse_access_radio") {
                    HomeShortcutCard("Radio", Icons.Default.Radio, accent, skin, Modifier.width(88.dp)) { vm.setScreen(ScreenNav.RADIO) }
                }
                item(key = "browse_access_search") {
                    HomeShortcutCard("Search", Icons.Default.Search, accent, skin, Modifier.width(88.dp)) { vm.setScreen(ScreenNav.SEARCH) }
                }
            }
        }
        item(key = "browse_mood_worlds_top") {
            HomeSectionHeading("Moods", "Pick a feeling and start listening", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(moodNames, key = { _, mood -> "browse_mood_$mood" }, contentType = { _, _ -> "mood_card" }) { index, mood ->
                    BrowseVisualCard(
                        title = mood, subtitle = "Mood mix", artwork = coverArts.getOrNull(index),
                        tint = listOf(Color(0xFF4B2B85), Color(0xFF087C89), Color(0xFF9B4C34), Color(0xFF344D8A))[index % 4],
                        modifier = Modifier.width(browseCardWidth).height(156.dp)
                    ) { vm.openBrowseCategory(mood, BrowseCategoryKind.MOOD) }
                }
            }
        }
        item(key = "browse_genre_worlds_top") {
            HomeSectionHeading("Genres", "Explore the sounds you love", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(genreNames, key = { _, genre -> "browse_genre_$genre" }, contentType = { _, _ -> "genre_card" }) { index, genre ->
                    BrowseVisualCard(
                        title = genre, subtitle = "Genre", artwork = coverArts.getOrNull((index + 3) % coverArts.size.coerceAtLeast(1)),
                        tint = listOf(Color(0xFF7B263D), Color(0xFF155C73), Color(0xFF5C3B83), Color(0xFF73602B))[index % 4],
                        modifier = Modifier.width(browseCardWidth).height(144.dp)
                    ) { vm.openBrowseCategory(genre, BrowseCategoryKind.GENRE) }
                }
            }
        }
        item(key = "browse_discovery_options_top") {
            HomeSectionHeading("Quick actions", "Discovery without digging through menus", accent)
            DiscoveryOptionsStrip(
                skin = skin,
                accent = accent,
                horizontalPadding = browseGutter,
                onPlaylistRadio = vm::startPlaylistRadio,
                onRediscover = { state.rediscoverPicks.firstOrNull()?.let { vm.playRediscoverPick(it.id) } },
                onTasteMerge = vm::startTasteMerge,
                onMusicCircle = vm::startMusicCircle,
                onJam = vm::startLocalJam
            )
        }
        item(key = "browse_playlists_top") {
            HomeSectionHeading("Your playlists", "Open a playlist to see its songs and listening options", accent)
            if (state.savedPlaylists.isEmpty() && state.youtubeMusicPlaylists.isEmpty()) {
                Text(
                    if (state.isLoadingYoutubeMusicPlaylists) "Loading your playlists..." else "Your saved playlists will appear here.",
                    color = LocalSunpopPalette.current.ink.copy(alpha = 0.58f), fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = browseGutter, vertical = 8.dp)
                )
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(state.savedPlaylists.take(12), key = { "browse_saved_playlist_${it.id}" }) { playlist ->
                        PlaylistQuickCard(
                            title = playlist.name,
                            subtitle = "${playlist.songs.size} songs \u00B7 KILO",
                            artwork = playlist.coverUrl.ifBlank { playlist.songs.firstOrNull()?.coverUrl.orEmpty() },
                            skin = skin,
                            accent = accent,
                            onSmartShuffle = { vm.startSmartShuffle(playlist.songs, playlist.name) },
                            onAutoplay = { vm.addPlaylistToAutoplay(playlist.id) },
                            onClick = { vm.openSavedPlaylistDetail(playlist) }
                        )
                    }
                    items(state.youtubeMusicPlaylists.take(12), key = { "browse_yt_playlist_${it.playlistId}" }) { playlist ->
                        PlaylistQuickCard(
                            title = playlist.title,
                            subtitle = "YouTube Music playlist",
                            artwork = playlist.coverUrl,
                            skin = skin,
                            accent = accent,
                            onClick = { vm.openYoutubeMusicPlaylistDetail(playlist) }
                        )
                    }
                }
            }
        }
        if (browseReplaySongs.isNotEmpty()) {
            item(key = "browse_continue_listening_heading") {
                HomeSectionHeading("Continue listening", "Pick up where your recent listening left off", accent)
            }
            itemsIndexed(
                browseReplaySongs,
                key = { index, song -> "browse_replay_${song.videoId.ifBlank { song.id }}_$index" },
                contentType = { _, _ -> "song_row" }
            ) { _, song ->
                BitchordSongRowItem(
                    song = song,
                    isCurrent = state.activeSong.id == song.id,
                    onClick = { vm.playSongFromShelf(song, browseReplaySongs, selectionSource = "phone_browse_recent") },
                    vm = vm
                )
            }
        }
        if (state.dailyMixes.isNotEmpty()) item(key = "browse_dynamic_mixes") {
            HomeSectionHeading("Dynamic mixes", "Rebalanced from your listening and time of day", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.dailyMixes, key = { "browse_daily_mix_${it.id}" }) { mix ->
                    DiscoveryMixCard(mix, skin) { vm.playDailyMix(mix.id) }
                }
            }
        }
        state.rediscoverPicks.forEach { pick ->
            if (pick.songs.isNotEmpty()) item(key = "browse_rediscover_${pick.id}") {
                HomeSongCarousel(pick.title, pick.songs, skin, vm, pick.subtitle)
            }
        }
        item {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = browseGutter, vertical = KiloSpacing.xs)
                    .height(if (adaptiveProfile?.isExpanded == true) 224.dp else 190.dp)
                    .clip(RoundedCornerShape(KiloRadius.xl)).clickable { browseSearch("new music for you") }
            ) {
                val cover = coverArts.firstOrNull()
                if (cover != null) AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0A8297), Color(0xFF322463), Color(0xFF131722)))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.03f), Color.Black.copy(alpha = 0.84f)))))
                Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                    Text("KILO DISCOVERY", color = LocalSunpopPalette.current.ink.copy(alpha = 0.78f), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                    Text("Find your next favourite", color = LocalSunpopPalette.current.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
                    Text("New sounds shaped around your taste", color = LocalSunpopPalette.current.ink.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
                Icon(Icons.Default.ArrowForward, contentDescription = "Explore discovery", tint = LocalSunpopPalette.current.ink, modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp))
            }
        }
        if (browseSongPicks.isNotEmpty()) {
            item(key = "browse_songs_for_you_heading") {
                HomeSectionHeading("Quick picks", "Chosen around what you listen to", accent)
            }
            itemsIndexed(
                browseSongPicks,
                key = { index, song -> "browse_pick_${song.videoId.ifBlank { song.id }}_$index" },
                contentType = { _, _ -> "song_row" }
            ) { _, song ->
                BitchordSongRowItem(
                    song = song,
                    isCurrent = state.activeSong.id == song.id,
                    onClick = { vm.playSongFromShelf(song, browseSongPicks, selectionSource = "phone_browse_picks") },
                    vm = vm
                )
            }
        } else if (state.isSearching) {
            item(key = "browse_songs_for_you_loading") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Loading picks for you...", color = LocalSunpopPalette.current.ink.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
        }
        item {
            HomeSectionHeading("Discover today", "Fresh routes shaped by your time and listening profile", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(dailyCollections, key = { _, collection -> "browse_daily_${collection.title}" }, contentType = { _, _ -> "daily_collection" }) { index, collection ->
                    BrowseVisualCard(
                        title = collection.title,
                        subtitle = collection.subtitle,
                        artwork = coverArts.getOrNull((index + 11) % coverArts.size.coerceAtLeast(1)),
                        tint = listOf(Color(0xFF24566B), Color(0xFF71436B), Color(0xFF67512D), Color(0xFF394D79))[index % 4],
                        modifier = Modifier.width(browseCardWidth.coerceAtLeast(180.dp)).height(144.dp)
                    ) { browseSearch(collection.query) }
                }
            }
        }
        item {
            HomeSectionHeading("Language worlds", "Browse a separate song page for each language", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(languages, key = { _, language -> "browse_language_$language" }, contentType = { _, _ -> "language_card" }) { index, language ->
                    BrowseVisualCard(
                        title = language,
                        subtitle = "Language",
                        artwork = coverArts.getOrNull((index + 7) % coverArts.size.coerceAtLeast(1)),
                        tint = listOf(Color(0xFF24566B), Color(0xFF71436B), Color(0xFF67512D), Color(0xFF394D79))[index % 4],
                        modifier = Modifier.width(browseCardWidth.coerceIn(132.dp, 192.dp)).height(126.dp)
                    ) { vm.openBrowseCategory(language, BrowseCategoryKind.LANGUAGE) }
                }
            }
        }
        item {
            HomeSectionHeading("YouTube Music Playlists", "Browse curated mixes and collections", accent)
            TextButton(
                onClick = vm::openOfficialPlaylists,
                modifier = Modifier.padding(start = 10.dp, top = 0.dp, bottom = 2.dp)
            ) {
                Text("Open playlist library", color = accent, fontWeight = FontWeight.Bold)
            }
            when {
                officialPlaylistEntries.isNotEmpty() -> LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        officialPlaylistEntries,
                        key = { _, playlist -> "official_ytm_${playlist.playlistId}" },
                        contentType = { _, _ -> "official_playlist" }
                    ) { index, playlist ->
                        Column(Modifier.width(174.dp)) {
                            BrowseVisualCard(
                                title = playlist.title,
                                subtitle = playlist.artist.ifBlank { "YouTube Music" },
                                artwork = playlist.coverUrl,
                                tint = listOf(Color(0xFF24566B), Color(0xFF71436B), Color(0xFF67512D))[index % 3],
                                modifier = Modifier.fillMaxWidth().height(142.dp)
                            ) {
                                vm.openYoutubeMusicPlaylistDetail(playlist)
                            }
                            TextButton(onClick = { vm.saveOfficialPlaylist(playlist) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text("Save to library", color = accent, fontSize = 11.sp)
                            }
                        }
                    }
                }
                state.isLoadingOfficialPlaylists -> LinearProgressIndicator(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp), color = accent
                )
                else -> Text(
                    "YouTube Music curated playlists are unavailable right now.",
                    color = LocalSunpopPalette.current.ink.copy(alpha = 0.58f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }
        item {
            HomeSectionHeading("Artists", "Your followed artists first, with more to explore", accent)
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BrowseVisualCard(
                    title = "Your Artists",
                    subtitle = "Followed & discover",
                    artwork = coverArts.getOrNull(0),
                    tint = Color(0xFF31596B),
                    modifier = Modifier.fillMaxWidth().height(112.dp)
                ) { vm.setScreen(ScreenNav.ARTISTS) }
            }
        }
        item {
            HomeSectionHeading("Hidden gems & collections", "Handpicked routes into your next listen", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(collections, key = { _, title -> "browse_collection_$title" }, contentType = { _, _ -> "collection_card" }) { index, title ->
                    BrowseVisualCard(title, "Curated for you", coverArts.getOrNull(index + 5), listOf(Color(0xFF254C6E), Color(0xFF6A356D), Color(0xFF6C4825))[index % 3], Modifier.width(browseCardWidth).height(148.dp)) {
                        browseSearch(when (title) {
                            "Hidden Gems" -> "hidden gem songs"
                            "Underground Artists" -> "underground artists new music"
                            "Throwback Hits" -> "throwback hits"
                            "Trending Now" -> "trending popular music"
                            else -> "top music charts"
                        })
                    }
                }
            }
        }
        item {
            HomeSectionHeading("Seasonal & Moments", "Collections for what's happening now", accent)
            LazyRow(contentPadding = PaddingValues(horizontal = browseGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(seasonal, key = { _, title -> "browse_seasonal_$title" }, contentType = { _, _ -> "collection_card" }) { index, title ->
                    BrowseVisualCard(title, "A KILO collection", coverArts.getOrNull(index + 8), listOf(Color(0xFF174F4E), Color(0xFF6A3B40), Color(0xFF5E4A2D), Color(0xFF283D67))[index], Modifier.width(browseCardWidth).height(148.dp)) {
                        browseSearch("$title music")
                    }
                }
            }
        }
        item {
            HomeSectionHeading("Quick discovery", "Go straight to a radio or your favourites", accent)
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                HomeShortcutCard("Radio", Icons.Default.Radio, accent, skin, Modifier.weight(1f)) { vm.setScreen(ScreenNav.RADIO) }
                HomeShortcutCard("Artists", Icons.Default.Person, accent, skin, Modifier.weight(1f)) { vm.setScreen(ScreenNav.ARTISTS) }
                HomeShortcutCard("Liked", Icons.Default.Favorite, accent, skin, Modifier.weight(1f)) { vm.setScreen(ScreenNav.LIBRARY); vm.setLibraryTab(1) }
            }
        }
    }
}

@Composable
private fun OfficialPlaylistsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    LaunchedEffect(vm) { vm.loadOfficialPlaylists() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = vm::handleSystemBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to Browse", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("YOUTUBE MUSIC", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Text("Playlists", color = LocalSunpopPalette.current.ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text("Curated mixes and collections", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
            }
        }
        when {
            state.isLoadingOfficialPlaylists && state.officialPlaylistShelves.isEmpty() -> Box(
                Modifier.fillMaxSize(), contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = accent) }
            state.officialPlaylistShelves.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Playlists aren't available right now.", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { vm.loadOfficialPlaylists(force = true) }) {
                        Text("Try again", color = accent)
                    }
                }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.officialPlaylistShelves.forEachIndexed { shelfIndex, shelf ->
                    item(key = "official_playlist_header_$shelfIndex") {
                        HomeSectionHeading(shelf.title, "From YouTube Music Explore", accent)
                    }
                    item(key = "official_playlist_row_$shelfIndex") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                shelf.songs,
                                key = { _, playlist -> "official_playlist_${playlist.playlistId}" },
                                contentType = { _, _ -> "playlist" }
                            ) { index, playlist ->
                                Column(Modifier.width(174.dp)) {
                                    BrowseVisualCard(
                                        title = playlist.title,
                                        subtitle = playlist.artist.ifBlank { "YouTube Music" },
                                        artwork = playlist.coverUrl,
                                        tint = listOf(Color(0xFF24566B), Color(0xFF71436B), Color(0xFF67512D))[index % 3],
                                        modifier = Modifier.fillMaxWidth().height(142.dp)
                                    ) {
                                        vm.openYoutubeMusicPlaylistDetail(playlist)
                                    }
                                    TextButton(onClick = { vm.saveOfficialPlaylist(playlist) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                        Text("Save to library", color = accent, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistsBrowseScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    var query by remember { mutableStateOf("") }
    val followedArtists = state.listenerProfile.followedArtists
        .map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }
    val artworkByArtist = (state.homeShelves.flatMap { it.songs } + state.savedPlaylists.flatMap { it.songs })
        .distinctBy { it.id }

    LaunchedEffect(Unit) {
        if (state.artistBrowseResults.isEmpty() && !state.isLoadingArtistBrowse) vm.searchArtistsForBrowse("")
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = vm::handleSystemBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to Browse", tint = LocalSunpopPalette.current.ink)
            }
            Column {
                Text("ARTISTS", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text("Artists", color = LocalSunpopPalette.current.ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (followedArtists.isNotEmpty()) {
                item { HomeSectionHeading("Following", "Your artists, always at the top", accent) }
                items(followedArtists, key = { "browse_followed_${it.lowercase(Locale.ROOT)}" }, contentType = { "artist" }) { name ->
                    val representative = artworkByArtist.firstOrNull { it.artist.equals(name, true) }
                    ArtistSearchRow(
                        ArtistItem("followed:${name.lowercase(Locale.ROOT)}", name, "Followed artist", representative?.coverUrl.orEmpty()),
                        following = true,
                        onFollow = { vm.toggleFollowedArtist(name) },
                        onClick = { vm.openArtistByName(name) }
                    )
                }
            } else {
                item {
                    Text(
                        "Follow artists from search and they'll appear here first.",
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
            item {
                HomeSectionHeading("Find artists", "Search the catalogue and follow the ones you like", accent)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Search artists", color = LocalSunpopPalette.current.mutedInk) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = accent,
                            unfocusedBorderColor = LocalSunpopPalette.current.rimBottom,
                            cursorColor = accent
                        )
                    )
                    Button(onClick = { vm.searchArtistsForBrowse(query) }) {
                        Text("Search")
                    }
                }
            }
            if (state.isLoadingArtistBrowse) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Finding artists...", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
                    }
                }
            } else if (state.artistBrowseResults.isNotEmpty()) {
                item { HomeSectionHeading(if (query.isBlank()) "Picked for your sound" else "Results", "Open an artist or follow them", accent) }
                itemsIndexed(state.artistBrowseResults, key = { idx, artist -> "browse_artist_${artist.id}_$idx" }, contentType = { _, _ -> "artist" }) { _, artist ->
                    ArtistSearchRow(
                        artist = artist,
                        following = followedArtists.any { it.equals(artist.name, true) },
                        onFollow = { vm.toggleFollowedArtist(artist.name) },
                        onClick = { vm.openArtist(artist) }
                    )
                }
            } else {
                item {
                    Text(
                        "No artist results yet. Try a different name or check your connection.",
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseCategoryResultsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val title = state.browseCategoryTitle
    val kind = state.browseCategoryKind
    val songs = state.browseCategorySongs

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = vm::handleSystemBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to Browse", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    when (kind) {
                        BrowseCategoryKind.MOOD -> "MOOD MIX"
                        BrowseCategoryKind.GENRE -> "GENRE MIX"
                        BrowseCategoryKind.LANGUAGE -> "LANGUAGE MIX"
                    },
                    color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp
                )
                Text(title, color = LocalSunpopPalette.current.ink, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when (kind) {
                        BrowseCategoryKind.MOOD -> "A personal mix shaped by your taste and the sound of $title"
                        BrowseCategoryKind.GENRE -> "Songs in $title, ranked around your listening taste"
                        BrowseCategoryKind.LANGUAGE -> "Only tracks identified as $title are shown; your favourites rank first"
                    },
                    color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp
                )
            }
        }

        when {
            state.isLoadingBrowseCategory && songs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = accent)
                    Text("Finding songs for $title…", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
                }
            }
            songs.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (kind == BrowseCategoryKind.LANGUAGE) "No clearly identified $title tracks are available right now."
                        else "No songs found for $title right now.",
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { vm.refreshBrowseCategory() }) {
                        Text("Try again", color = accent)
                    }
                }
            }
            else -> {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = vm::refreshBrowseCategory,
                        enabled = !state.isLoadingBrowseCategory
                    ) {
                        if (state.isLoadingBrowseCategory) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh $title songs", tint = accent)
                        }
                    }
                    Button(
                        onClick = { songs.firstOrNull()?.let { vm.playSongFromShelf(it, songs, "phone_browse_${kind.name.lowercase(Locale.ROOT)}") } },
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
                        Spacer(Modifier.width(6.dp))
                        Text("Play all", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(
                        songs,
                        key = { index, song -> "browse-category-${song.videoId.ifBlank { song.id }}-$index" },
                        contentType = { _, _ -> "song" }
                    ) { _, song ->
                        BitchordSongRowItem(
                            song = song,
                            isCurrent = state.activeSong.id == song.id,
                            onClick = { vm.playSongFromShelf(song, songs, "phone_browse_${kind.name.lowercase(Locale.ROOT)}") },
                            vm = vm
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseVisualCard(
    title: String,
    subtitle: String,
    artwork: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val blockTint = if (tint.luminance() < 0.08f) {
        com.example.kilo.ui.sunpop.SunpopDeckColors.pick(kotlin.math.abs(title.hashCode()))
    } else tint
    com.example.kilo.ui.sunpop.SunpopCartridgeTile(
        tint = blockTint,
        shape = RoundedCornerShape(22.dp),
        lipHeight = 4.dp,
        modifier = modifier,
        onClick = onClick
    ) {
        if (!artwork.isNullOrBlank()) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
            )
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle.uppercase(), color = Color.White.copy(alpha = 0.86f), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
fun BitChordSettingsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    var lyricProviderOrder by remember { mutableStateOf(LyricsRepository.loadProviderOrder(context)) }
    var spotifyLyricsApiUrl by remember { mutableStateOf(LyricsRepository.spotifyApiBaseUrl(context)) }
    var losslessSourceUrl by remember(state.losslessSourceUrl) { mutableStateOf(state.losslessSourceUrl) }
    var losslessSourceToken by remember { mutableStateOf("") }
    var regionMenuExpanded by remember { mutableStateOf(false) }
    var sourceModeMenuExpanded by remember { mutableStateOf(false) }
    var homeMixMenuExpanded by remember { mutableStateOf(false) }
    var showVoiceControlGuide by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        vm.setDownloadDirectory(uri)
    }
    val profileExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
        uri?.let(vm::exportProfileXml)
    }
    val profileImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importProfileXml)
    }
    val accent = LocalSunpopPalette.current.ctaFill
    val folderName = state.downloadDirectoryUri?.let { value ->
        runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(value)).substringAfterLast(':') }.getOrNull()
    }?.takeIf { it.isNotBlank() } ?: "Choose a folder for saved music"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("KILO STUDIO", color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Text("Settings & Tuning", color = LocalSunpopPalette.current.ink, fontSize = 30.sp, fontWeight = FontWeight.Black)
            }
            Button(
                onClick = { vm.closeAppCompletely() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalSunpopPalette.current.ctaFill,
                    contentColor = com.example.kilo.ui.sunpop.contrastOnColor(LocalSunpopPalette.current.ctaFill)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Quit App", color = Color(0xFFFF8A80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        SettingsGroupCard {
            SettingsRowItem(
                icon = Icons.Default.Tune,
                title = "Personalization",
                subtitle = "Edit genres, followed artists, moods and discovery settings",
                trailingValue = "Edit",
                onClick = vm::openPersonalizationWizard
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.Refresh,
                title = "Reset Personalization",
                subtitle = "Clear this profile's preferences and choose new ones",
                onClick = vm::resetPersonalization
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.DeleteForever,
                title = "Reset all app data",
                subtitle = "Erase all Kilo data and restart the setup wizard",
                onClick = vm::requestResetAllAppData
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.AutoAwesome,
                title = "Rebuild Profile",
                subtitle = "Use followed artists and liked songs to refresh your profile",
                onClick = vm::rebuildProfile
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.Share,
                title = "Export Profile",
                subtitle = "Save a reusable XML preset in a folder you choose",
                onClick = { profileExportPicker.launch("KILO-Profile.xml") }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.FolderOpen,
                title = "Load Profile XML",
                subtitle = "Choose a KILO preset XML file from your files",
                onClick = { profileImportPicker.launch(arrayOf("application/xml", "text/xml")) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.Palette,
                title = "Appearance",
                subtitle = "Choose themes and player styles",
                trailingValue = "Customize",
                onClick = { vm.setScreen(ScreenNav.APPEARANCE) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.Person,
                title = "YouTube Music Account",
                subtitle = if (state.isLoggedIn) "Connected & synced" else "Not signed in",
                onClick = { vm.openWebLogin() }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.Link,
                title = "Sources",
                subtitle = "Optional lossless source bridge",
                trailingValue = "Manage",
                onClick = { vm.setScreen(ScreenNav.SOURCES) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.SwitchAccount,
                title = "Switch Profiles",
                subtitle = "Manage multiple listeners",
                onClick = { vm.toggleAccountManager(true) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.DirectionsCar,
                title = "Android Auto",
                subtitle = "25 browse layouts and driving options",
                trailingValue = "Customize",
                onClick = { vm.setScreen(ScreenNav.ANDROID_AUTO_SETTINGS) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.Map,
                title = "Kilo V2 Roadmap",
                subtitle = "See the performance, audio and Auto milestones",
                trailingValue = "View",
                onClick = { vm.setScreen(ScreenNav.V2_ROADMAP) }
            )
        }

        SettingsSectionHeader("VOICE CONTROL")
        SettingsGroupCard {
            SettingsRowItem(
                icon = Icons.Default.Mic,
                title = "Voice commands",
                subtitle = "Playback, search, playlists, library, and queue by voice",
                trailingValue = "Guide",
                onClick = { showVoiceControlGuide = true }
            )
            Text(
                "Use Google Assistant or the Android Auto voice button for hands-free playback and search. Core commands run through KILO's existing player.",
                color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            )
        }
        if (showVoiceControlGuide) {
            AlertDialog(
                onDismissRequest = { showVoiceControlGuide = false },
                title = { Text("Set up voice playback", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Try 'Hey Google, play [song name] on KILO', 'play my liked songs on KILO', 'pause KILO', or 'open KILO Radio'. You can also use the voice button in Android Auto. KILO sends these requests through its existing command router and playback service; it does not keep the microphone open.\n\nAssistant App Actions require Google's App Actions review and Play deployment before they become available to all users. Android Auto voice search and media-session controls continue to use the existing car integration."
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showVoiceControlGuide = false }) {
                        Text("Got it", color = accent)
                    }
                },
                containerColor = LocalSunpopPalette.current.elevated,
                titleContentColor = LocalSunpopPalette.current.ink,
                textContentColor = LocalSunpopPalette.current.mutedInk
            )
        }
        SettingsSectionHeader("MUSIC DISCOVERY")
        SettingsGroupCard {
            Box {
                SettingsRowItem(
                    icon = Icons.Default.Public,
                    title = "Music country / region",
                    subtitle = if (state.musicRegionCode == "AUTO") "Use device country (${java.util.Locale.getDefault().country.ifBlank { "US" }})" else "Use YouTube Music catalog for ${java.util.Locale("", state.musicRegionCode).getDisplayCountry(java.util.Locale.getDefault())}",
                    trailingValue = if (state.musicRegionCode == "AUTO") "Auto" else java.util.Locale("", state.musicRegionCode).getDisplayCountry(java.util.Locale.getDefault()),
                    onClick = { regionMenuExpanded = true }
                )
                DropdownMenu(expanded = regionMenuExpanded, onDismissRequest = { regionMenuExpanded = false }) {
                    musicRegionOptions().forEach { (code, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = { regionMenuExpanded = false; vm.setMusicRegion(code) },
                            trailingIcon = if (state.musicRegionCode == code) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null
                        )
                    }
                }
            }
            Text("Country changes YouTube Music recommendations and search results. Auto uses your device's locale; it does not access GPS.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            // Source Mode Selection
            Box {
                SettingsRowItem(
                    icon = Icons.Default.LibraryMusic,
                    title = "Source Mode",
                    subtitle = when (state.sourceMode) {
                        "spotify_only" -> "Spotify catalog only (hybrid audio via YouTube/FLAC)"
                        "youtube_only" -> "YouTube Music only"
                        else -> "Both Spotify & YouTube Music (hybrid)"
                    },
                    trailingValue = when (state.sourceMode) {
                        "spotify_only" -> "Spotify Only"
                        "youtube_only" -> "YouTube Only"
                        else -> "Both"
                    },
                    onClick = { sourceModeMenuExpanded = true }
                )
                DropdownMenu(expanded = sourceModeMenuExpanded, onDismissRequest = { sourceModeMenuExpanded = false }) {
                    listOf(
                        "both" to "Both (Hybrid)",
                        "spotify_only" to "Spotify Only",
                        "youtube_only" to "YouTube Only"
                    ).forEach { (mode, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = { sourceModeMenuExpanded = false; vm.setSourceMode(mode) },
                            trailingIcon = if (state.sourceMode == mode) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null
                        )
                    }
                }
            }
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            Box {
                SettingsRowItem(
                    icon = Icons.Default.AutoAwesome,
                    title = "Home Mixes Source",
                    subtitle = when (state.homeMixSource) {
                        "youtube" -> "YouTube Music Mixes (Supermix, Discover, Replay)"
                        "both" -> "Both KILO Daily Mixes & YouTube Music Mixes"
                        else -> "KILO's own Daily Mixes 1\u20136"
                    },
                    trailingValue = when (state.homeMixSource) {
                        "youtube" -> "YT Mixes"
                        "both" -> "Both"
                        else -> "KILO"
                    },
                    onClick = { homeMixMenuExpanded = true }
                )
                DropdownMenu(expanded = homeMixMenuExpanded, onDismissRequest = { homeMixMenuExpanded = false }) {
                    listOf(
                        "kilo" to "KILO's Own Mixes",
                        "youtube" to "YouTube Music Mixes",
                        "both" to "Both (KILO + YouTube)"
                    ).forEach { (mode, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = { homeMixMenuExpanded = false; vm.setHomeMixSource(mode) },
                            trailingIcon = if (state.homeMixSource == mode) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null
                        )
                    }
                }
            }
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.Refresh,
                title = "Sync YouTube Mixes",
                subtitle = if (state.isSyncingYtMixes) "Syncing mixes from YouTube Music..." else if (state.ytMixShelves.isNotEmpty()) "${state.ytMixShelves.size} YouTube Mix shelf(s) synced" else "Fetch your YouTube Music Supermix & Mixes into Home",
                trailingValue = if (state.isSyncingYtMixes) "Syncing..." else "Sync",
                onClick = { vm.syncYoutubeMixes(showToast = true) }
            )
        }

        SettingsSectionHeader("LYRICS PROVIDERS")
        SettingsGroupCard {
            Text(
                "Lyrics are checked from top to bottom. Better Lyrics stays first by default; move providers to change lookup priority.",
                color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
            lyricProviderOrder.forEachIndexed { index, providerId ->
                val provider = LyricsRepository.providers.firstOrNull { it.id == providerId } ?: return@forEachIndexed
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}.", color = accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                    Text(provider.title, color = LocalSunpopPalette.current.ink, modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            if (index > 0) {
                                val changed = lyricProviderOrder.toMutableList().also {
                                    val item = it.removeAt(index)
                                    it.add(index - 1, item)
                                }
                                LyricsRepository.updateProviderOrder(context, changed)
                                lyricProviderOrder = LyricsRepository.loadProviderOrder(context)
                            }
                        },
                        enabled = index > 0
                    ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${provider.title} up", tint = if (index > 0) accent else Color.Gray) }
                    IconButton(
                        onClick = {
                            if (index < lyricProviderOrder.lastIndex) {
                                val changed = lyricProviderOrder.toMutableList().also {
                                    val item = it.removeAt(index)
                                    it.add(index + 1, item)
                                }
                                LyricsRepository.updateProviderOrder(context, changed)
                                lyricProviderOrder = LyricsRepository.loadProviderOrder(context)
                            }
                        },
                        enabled = index < lyricProviderOrder.lastIndex
                    ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${provider.title} down", tint = if (index < lyricProviderOrder.lastIndex) accent else Color.Gray) }
                }
                if (index < lyricProviderOrder.lastIndex) HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            }
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Text(
                "Optional, self-hosted provider. KILO looks up a matching Spotify track ID, then requests synced lyrics from this server. Keep the Spotify session credential on your own server; KILO never asks for or stores it.",
                color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            OutlinedTextField(
                value = spotifyLyricsApiUrl,
                onValueChange = { spotifyLyricsApiUrl = it },
                label = { Text("Spotify Lyrics API URL") },
                placeholder = { Text("https://your-server.example") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            Button(
                onClick = {
                    val saved = LyricsRepository.saveSpotifyApiBaseUrl(context, spotifyLyricsApiUrl)
                    Toast.makeText(
                        context,
                        if (saved) "Lyrics API address saved" else "Use an HTTPS address (or localhost for testing)",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp, vertical = 8.dp)
            ) { Text("Save API address") }

            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            // Lyrics Translation Toggle
            CustomizationToggleRow(
                title = "Translate Lyrics to English",
                description = "Auto-translate non-English lyrics to English using MyMemory API (free, no API key needed)",
                checked = LyricsRepository.isTranslateEnabled(context),
                accent = accent,
                onCheckedChange = { enabled ->
                    LyricsRepository.setTranslateEnabled(context, enabled)
                    Toast.makeText(
                        context,
                        if (enabled) "Lyrics translation enabled" else "Lyrics translation disabled",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            var showOfflineTranslationSheet by remember { mutableStateOf(false) }
            val downloadedTranslationLangs by vm.downloadedLanguageModels.collectAsState()
            val downloadingTranslationLangs by vm.downloadingLanguageModels.collectAsState()
            val activeTranslationLang by vm.lyricsTranslationLanguage.collectAsState()
            SettingsRowItem(
                icon = Icons.Default.Translate,
                title = "Offline Translation Languages",
                subtitle = "${downloadedTranslationLangs.size} languages downloaded",
                trailingValue = activeTranslationLang.uppercase(Locale.ROOT),
                onClick = { showOfflineTranslationSheet = true }
            )
            if (showOfflineTranslationSheet) {
                OfflineTranslationSheet(
                    selectedLanguage = activeTranslationLang,
                    downloadedLanguages = downloadedTranslationLangs,
                    downloadingLanguages = downloadingTranslationLangs,
                    accent = accent,
                    onSelectLanguage = { vm.setLyricsTranslationLanguage(it) },
                    onDownloadLanguage = { vm.downloadOfflineLanguage(it) },
                    onDeleteLanguage = { vm.deleteOfflineLanguage(it) },
                    onRefresh = { vm.refreshDownloadedLanguageModels() },
                    onDismiss = { showOfflineTranslationSheet = false }
                )
            }
        }

        SettingsSectionHeader("AUDIO QUALITY")
        SettingsGroupCard {
            ProfileSingleChoice(
                title = "Streaming quality",
                options = AudioQualityPreset.values().map { it.label },
                selected = state.streamingQuality,
                onSelect = vm::setStreamingQuality
            )
            ProfileSingleChoice(
                title = "Download quality",
                options = listOf("Auto", "Standard", "High", "Lossless", "Hi-Res Lossless"),
                selected = state.downloadQuality,
                onSelect = vm::setDownloadQuality
            )
            Text(
                "Lossless options need a connected source that grants the selected format and your account must be entitled to it. Size estimates are approximate.",
                color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }

        SettingsSectionHeader("LOSSLESS STREAMING")
        SettingsGroupCard {
            Text(
                "Connect a compatible source you're authorized to use. KILO verifies a title and artist match and only labels playback FLAC/ALAC when the source reports that format. YouTube Music remains the fallback.",
                color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
            OutlinedTextField(
                value = losslessSourceUrl,
                onValueChange = { losslessSourceUrl = it },
                label = { Text("Source URL") },
                placeholder = { Text("https://your-source.example") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = accent, unfocusedBorderColor = LocalSunpopPalette.current.rimBottom,
                    focusedLabelColor = accent, unfocusedLabelColor = Color.LightGray
                )
            )
            OutlinedTextField(
                value = losslessSourceToken,
                onValueChange = { losslessSourceToken = it },
                label = { Text(if (state.losslessSourceHasToken) "Access token (saved securely; blank keeps current)" else "Optional access token") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = accent, unfocusedBorderColor = LocalSunpopPalette.current.rimBottom,
                    focusedLabelColor = accent, unfocusedLabelColor = Color.LightGray
                )
            )
            Text(state.losslessSourceStatus, color = accent, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { vm.configureLosslessSource(losslessSourceUrl, losslessSourceToken); losslessSourceToken = "" }) {
                    Text("Test & save")
                }
                if (state.losslessSourceEnabled) {
                    TextButton(onClick = vm::disableLosslessSource) { Text("Use YouTube only") }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        Spacer(modifier = Modifier.height(22.dp))
        SettingsSectionHeader("CONTENT FILTERS")
        SettingsGroupCard {
            CustomizationToggleRow(
                title = "18+ / Explicit content filter",
                description = "Hide tracks identified as explicit in YouTube Music metadata",
                checked = state.filterMatureContent,
                accent = accent,
                onCheckedChange = vm::setMatureContentFilter
            )
        }
        SettingsSectionHeader("DOWNLOADS & STORAGE")
        SettingsGroupCard {
            SettingsRowItem(
                icon = Icons.Default.Folder,
                title = "Download Folder",
                subtitle = folderName,
                trailingValue = "Change",
                onClick = { picker.launch(null) }
            )
            CustomizationToggleRow(
                title = "Wi-Fi only downloads",
                description = "Save mobile data when downloading tracks",
                checked = state.downloadWifiOnly,
                accent = accent,
                onCheckedChange = vm::toggleDownloadWifiOnly
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        AiKaraokeModelCard(vm = vm, accent = accent)

        Spacer(modifier = Modifier.height(22.dp))
        SettingsSectionHeader("SOUND & PLAYBACK")
        SettingsGroupCard {
            SettingsRowItem(
                icon = Icons.Outlined.Equalizer,
                title = "Kilo Equalizer",
                subtitle = "Adjust the active player's device-supported frequency bands",
                trailingValue = "Open",
                onClick = vm::openEqualizer
            )
            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Outlined.Equalizer,
                title = "System Equalizer",
                subtitle = "Launch device DSP audio effects",
                onClick = vm::openSystemEqualizer
            )
        }

        SettingsSectionHeader("APP UPDATES")
        SettingsGroupCard {
            Text("Current version \u00B7 ${BuildConfig.VERSION_NAME}", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp))
            Text(
                state.updateCheckMessage,
                color = if (state.updateAvailable) accent else Color.White.copy(alpha = 0.68f),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
            if (state.updateAvailable) {
                Text("KILO ${state.updateVersionName} \u00B7 ${if (state.latestApkSizeBytes > 0L) String.format(Locale.ROOT, "%.1f MB", state.latestApkSizeBytes / (1024f * 1024f)) else "APK size unavailable"}",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
                if (state.latestReleaseNotes.isNotBlank()) {
                    Text(state.latestReleaseNotes.trim(), color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 5,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
            if (state.isDownloadingUpdate) {
                LinearProgressIndicator(
                    progress = { (state.updateDownloadProgress ?: 0).coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    color = accent,
                    trackColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.22f)
                )
                Text("${state.updateDownloadProgress ?: 0}% downloaded", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = vm::checkForUpdates, enabled = !state.isCheckingForUpdates && !state.isDownloadingUpdate) {
                    if (state.isCheckingForUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (state.isCheckingForUpdates) "Checking..." else "Check for updates")
                }
                if (state.isDownloadingUpdate) {
                    Text("Downloading...", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (state.downloadedUpdateUri != null && !state.updateInstallerStarted) {
                    Button(onClick = vm::installDownloadedUpdate) { Text("Continue install") }
                } else if (state.updateAvailable && !state.isDownloadingUpdate && state.downloadedUpdateUri == null) {
                    Button(onClick = vm::downloadUpdate) { Text("Download update") }
                } else if (state.updateInstallerStarted) {
                    Text("Follow Android's installer to complete the update.", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        UI_CUSTOMIZATION_OPTIONS.map { it.group }.distinct().forEach { group ->
            SettingsSectionHeader(group)
            SettingsGroupCard {
                val groupOptions = UI_CUSTOMIZATION_OPTIONS.filter { it.group == group }
                groupOptions.forEachIndexed { index, option ->
                    CustomizationToggleRow(
                        title = option.title,
                        description = option.description,
                        checked = state.uiCustomizations[option.key] ?: option.enabledByDefault,
                        accent = accent,
                        enabled = !(option.key == "glassPanels" && state.activeSkin.glassLocked),
                        onCheckedChange = { vm.toggleCustomization(option.key, it) }
                    )
                    if (index < groupOptions.size - 1) {
                        HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
        Spacer(modifier = Modifier.height(40.dp))
    }

}

@Composable
fun EqualizerScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val soundEngine by AudioEngine.state.collectAsState()
    val eq = state.equalizerSnapshot
    val accent = LocalSunpopPalette.current.ctaFill
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops)).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("SOUND", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                Text("Kilo Equalizer", color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        SettingsSectionHeader("SOUND PROFILE")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            items(SoundProfileRepository.profiles, key = { it.id }) { profile ->
                FilterChip(
                    selected = soundEngine.selectedProfileId == profile.id,
                    onClick = { vm.setSoundProfile(profile.id) },
                    label = { Text(profile.title) }
                )
            }
        }
        SettingsSectionHeader("AUDIO MODE")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            items(com.example.kilo.audio.dsp.AudioPresentationMode.values().toList(), key = { it.name }) { mode ->
                FilterChip(
                    selected = soundEngine.audioMode.equals(mode.name, ignoreCase = true),
                    onClick = { vm.setAudioMode(mode) },
                    label = { Text(mode.title) }
                )
            }
        }
        Text(
            "${soundEngine.loudnessMode.lowercase().replaceFirstChar { it.uppercase() }} normalization \u00B7 ${soundEngine.output.kind.label} \u00B7 ${"%.1f".format(soundEngine.currentGainDb)} dB adjustment. KILO never changes device volume.",
            color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        )
        Text(
            "${soundEngine.output.kind.label} \u00B7 ${soundEngine.message}",
            color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        )
        SettingsGroupCard {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                    Text(eq.message, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                }
                Switch(checked = eq.enabled, onCheckedChange = vm::setEqualizerEnabled, enabled = eq.available)
            }
        }
        if (eq.presets.isNotEmpty()) {
            SettingsSectionHeader("PRESETS")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                itemsIndexed(eq.presets, key = { index, preset -> "eq_preset_${index}_$preset" }, contentType = { _, _ -> "preset" }) { index, preset ->
                    FilterChip(
                        selected = eq.selectedPreset == index,
                        onClick = { vm.applyEqualizerPreset(index) },
                        label = { Text(preset) },
                        enabled = eq.available
                    )
                }
            }
        }
        if (eq.bands.isNotEmpty()) {
            SettingsSectionHeader("FREQUENCY BANDS")
            SettingsGroupCard {
                eq.bands.forEachIndexed { rowIndex, band ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (band.centerFrequencyHz >= 1000) "${band.centerFrequencyHz / 1000.0} kHz" else "${band.centerFrequencyHz} Hz", color = LocalSunpopPalette.current.ink, modifier = Modifier.weight(1f))
                            Text("${"%.1f".format(band.levelMilliBels / 100f)} dB", color = accent, fontSize = 12.sp)
                        }
                        Slider(
                            value = band.levelMilliBels.toFloat(),
                            onValueChange = { vm.setEqualizerBand(band.index, it.toInt()) },
                            valueRange = eq.minimumLevelMilliBels.toFloat()..eq.maximumLevelMilliBels.toFloat(),
                            enabled = eq.available && eq.enabled,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                    }
                    if (rowIndex < eq.bands.lastIndex) HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            Text("Band count and frequency range depend on the audio effects available on this phone.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp))
        } else {
            Text("Start a song, then return here to connect the equalizer to the active playback session.", color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(8.dp))
        }
        Spacer(Modifier.height(16.dp))
        AiKaraokeModelCard(vm = vm, accent = accent)
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun AiKaraokeModelCard(vm: MainViewModel, accent: Color) {
    val selectedEngine by vm.selectedKaraokeEngine.collectAsState()
    val modelStates by vm.karaokeModelStates.collectAsState()
    val overlap by vm.separationOverlap.collectAsState()

    SettingsSectionHeader("KARAOKE VOCAL MODEL")
    SettingsGroupCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Karaoke Vocal Model",
                    color = LocalSunpopPalette.current.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Instant DSP Vocal Cut runs immediately while your chosen MDX-Net model separates stems",
                    color = LocalSunpopPalette.current.mutedInk,
                    fontSize = 12.sp
                )
            }

            KaraokeModelCatalog.engines.forEachIndexed { idx, engine ->
                if (idx > 0) HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
                val isSelected = selectedEngine == engine
                val engState = modelStates[engine] ?: if (engine == KaraokeModelEngine.DSP_ONLY) KaraokeModelState.Ready(0f) else KaraokeModelState.NotDownloaded

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable { vm.selectKaraokeEngine(engine) }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = { vm.selectKaraokeEngine(engine) },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = accent,
                            unselectedColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.65f)
                        )
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = engine.title,
                                color = LocalSunpopPalette.current.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (engine == KaraokeModelEngine.DSP_ONLY) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFF159A73).copy(alpha = 0.18f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Built-in",
                                        color = Color(0xFF0E7A5B),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Text(
                            text = engine.subtitle,
                            color = LocalSunpopPalette.current.mutedInk,
                            fontSize = 12.sp,
                            softWrap = true
                        )
                        if (engine != KaraokeModelEngine.DSP_ONLY) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when (engState) {
                                    is KaraokeModelState.NotDownloaded -> {
                                        TextButton(
                                            onClick = { vm.downloadKaraokeModel(engine) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Download", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    is KaraokeModelState.Error -> {
                                        TextButton(
                                            onClick = { vm.downloadKaraokeModel(engine) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Retry", color = Color(0xFFD32F2F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    is KaraokeModelState.Downloading -> {
                                        TextButton(
                                            onClick = { vm.cancelKaraokeModelDownload(engine) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Cancel", color = Color(0xFFD32F2F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    is KaraokeModelState.Ready -> {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = String.format(Locale.ROOT, "Ready \u00B7 %.0f MB", engState.sizeMb),
                                                color = Color(0xFF0E7A5B),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                            )
                                            TextButton(
                                                onClick = { vm.deleteKaraokeModel(engine) },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text("Delete", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                    if (engState is KaraokeModelState.Downloading) {
                        LinearProgressIndicator(
                            progress = { (engState.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(5.dp).clip(RoundedCornerShape(999.dp)),
                            color = accent,
                            trackColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.22f)
                        )
                        Text(
                            text = String.format(Locale.ROOT, "Downloading\u2026 %d%% \u00B7 %.1f / %.1f MB", engState.progressPercent, engState.downloadedMb, engState.totalMb),
                            color = LocalSunpopPalette.current.mutedInk,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp),
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                        )
                    } else if (engState is KaraokeModelState.Error) {
                        Text(
                            text = "Error: ${engState.message}",
                            color = Color(0xFFFF8A80),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
            Text("Separation Quality / Overlap", color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KaraokeModelCatalog.overlaps.forEach { opt ->
                    val active = overlap == opt
                    FilterChip(
                        selected = active,
                        onClick = { vm.setSeparationOverlap(opt) },
                        label = { Text(opt.label, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.24f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun V2RoadmapScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val accent = state.activeSkin.highlight
    val items = listOf(
        Triple("Playback foundation", "Playback reliability, seeking, offline cache and queue recovery", "IN PLACE"),
        Triple("Lyrics and community playlists", "Provider fallback, lyric source order and family playlist discovery", "IN PLACE"),
        Triple("Radio reliability", "Format-aware streams, resilient buffering and station recovery", "IN PROGRESS"),
        Triple("Equalizer", "Device-supported bands, presets and saved sound settings", "IN PROGRESS"),
        Triple("Library scale", "Background indexing, paging and artwork/metadata preloading", "PLANNED"),
        Triple("Downloads", "Queue controls, pause/resume and album or playlist downloads", "PLANNED"),
        Triple("Android Auto", "Faster browse/search, quick play and cached driving shelves", "PLANNED"),
        Triple("Themes and listening stats", "Composable visual styles, listening history and recaps", "PLANNED"),
        Triple("DJ and smart mixes", "Crossfade controls, smart queueing and themed mixes", "PLANNED")
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.setScreen(ScreenNav.SETTINGS) }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to settings", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("WHAT'S NEXT", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                Text("Kilo V2 Roadmap", color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text("A practical upgrade path focused on reliability and speed first. Planned items are targets, not promises of features already shipped.", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        Spacer(Modifier.height(12.dp))
        items.forEach { (title, description, status) ->
            SettingsGroupCard {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(description, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    Text(status, color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp, top = 3.dp))
                }
            }
            Spacer(Modifier.height(9.dp))
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun HomeLayoutScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val accent = LocalSunpopPalette.current.ctaFill
    val selected = state.homeLayoutId
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to Appearance", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("YOUR HOME, YOUR WAY", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text("Home layouts", color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text(
            "Choose what appears first. Each layout changes the order and density of your Home feed.",
            color = LocalSunpopPalette.current.mutedInk, fontSize = 14.sp, lineHeight = 20.sp,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp)
        )
        SettingsSectionHeader("START WITH A LAYOUT")
        HOME_LAYOUT_PRESETS.filterNot { it.id == "custom" }.chunked(2).forEach { rowPresets ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowPresets.forEach { preset ->
                    val isSelected = selected == preset.id
                    Column(
                        Modifier.weight(1f).heightIn(min = 112.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isSelected) Brush.linearGradient(listOf(accent.copy(alpha = 0.3f), primaryPanelColor(state.activeSkin))) else Brush.linearGradient(listOf(primaryPanelColor(state.activeSkin), primaryPanelColor(state.activeSkin))))
                            .border(1.dp, if (isSelected) accent else Color.White.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
                            .clickable { vm.setHomeLayout(preset.id) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            if (isSelected) Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = accent, modifier = Modifier.size(18.dp))
                            Text(preset.title, color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(preset.description, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(if (preset.compactRows) "DENSE FEED" else "PERSONAL FEED", color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                    }
                }
                if (rowPresets.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        SettingsSectionHeader("CUSTOMIZE YOUR FEED")
        SettingsGroupCard {
            Row(
                Modifier.fillMaxWidth().clickable { vm.setHomeLayout("custom") }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Custom layout", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold)
                    Text("Choose sections and move them up or down", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                }
                RadioButton(selected = selected == "custom", onClick = { vm.setHomeLayout("custom") })
            }
            if (selected == "custom") {
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
                state.customHomeSectionOrder.forEachIndexed { index, sectionId ->
                    val section = HOME_SECTION_OPTIONS.firstOrNull { it.id == sectionId } ?: return@forEachIndexed
                    Row(
                        Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = sectionId !in state.hiddenHomeSections,
                            onCheckedChange = { visible -> vm.setCustomHomeSectionVisible(sectionId, visible) },
                            colors = CheckboxDefaults.colors(checkedColor = accent)
                        )
                        Column(Modifier.weight(1f).padding(start = 4.dp, end = 4.dp)) {
                            Text(section.title, color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(section.description, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { vm.moveCustomHomeSection(sectionId, -1) }, enabled = index > 0, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move ${section.title} up", tint = if (index > 0) Color.White else Color.Gray)
                        }
                        IconButton(onClick = { vm.moveCustomHomeSection(sectionId, 1) }, enabled = index < state.customHomeSectionOrder.lastIndex, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move ${section.title} down", tint = if (index < state.customHomeSectionOrder.lastIndex) Color.White else Color.Gray)
                        }
                    }
                    if (index < state.customHomeSectionOrder.lastIndex) HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 12.dp))
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ViewCompact, contentDescription = null, tint = accent)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text("Compact song rows", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Medium)
                        Text("Show more tracks with less scrolling", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                    }
                    Switch(
                        checked = state.uiCustomizations["compactRows"] == true,
                        onCheckedChange = { vm.toggleCustomization("compactRows", it) }
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun AppearanceScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val activePlayerStyle = PLAYER_STYLE_PRESETS.firstOrNull { it.id == state.selectedPlayerStyleId }?.name ?: "Default player style"
    val p = LocalSunpopPalette.current
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(p.spec.canvasStops)).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = p.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("PERSONALIZE KILO", color = p.ctaFill, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                Text("Appearance", color = p.ink, fontSize = 27.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(
            "Choose a look for the whole app or customize the player separately.",
            color = p.mutedInk, fontSize = 13.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        )
        SettingsSectionHeader("APP LAYOUT (3 PRESETS)")
        SettingsGroupCard {
            val appearanceCtx = LocalContext.current
            val activeOrbitPreset by com.example.kilo.ui.sunpop.InvertedOrbitManager.preset.collectAsState()
            val p = LocalSunpopPalette.current
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.kilo.ui.sunpop.HomeOrbitPreset.entries.forEach { preset ->
                    val selected = activeOrbitPreset == preset
                    val ctaInk = com.example.kilo.ui.sunpop.contrastOnColor(p.ctaFill)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) p.ctaFill else p.glassFill)
                            .border(1.dp, if (selected) p.ctaFill else p.rimBottom, RoundedCornerShape(16.dp))
                            .clickable { com.example.kilo.ui.sunpop.InvertedOrbitManager.setPreset(appearanceCtx, preset) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(preset.label, color = if (selected) ctaInk else p.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Text(preset.subtitle, color = if (selected) ctaInk.copy(alpha = 0.85f) else p.mutedInk, fontSize = 11.sp)
                        }
                        if (selected) {
                            Text("ACTIVE", color = ctaInk, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("LOOK & FEEL")
        SettingsGroupCard {
            SettingsRowItem(
                icon = Icons.Default.Home,
                title = "Home Layout",
                subtitle = HOME_LAYOUT_PRESETS.size.toString() + " layouts \u00B7 build a custom Home feed",
                trailingValue = HOME_LAYOUT_PRESETS.firstOrNull { it.id == state.homeLayoutId }?.title ?: "Balanced",
                onClick = { vm.setScreen(ScreenNav.HOME_LAYOUT) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.08f), modifier = Modifier.padding(horizontal = 16.dp))
            val activeSunpop = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
            SettingsRowItem(
                icon = Icons.Default.Palette,
                title = "Themes (15 Sunpop)",
                subtitle = "${activeSunpop.spec.number} · ${activeSunpop.spec.title} · ${activeSunpop.spec.playerDeckName}",
                trailingValue = "Gallery",
                onClick = { vm.setScreen(ScreenNav.APP_APPEARANCE) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.08f), modifier = Modifier.padding(horizontal = 16.dp))
            val playerStyleCfg by com.example.kilo.ui.sunpop.PlayerStyleManager.recipe.collectAsState()
            SettingsRowItem(
                icon = Icons.Default.Equalizer,
                title = "Player Styles",
                subtitle = if (playerStyleCfg.useThemeMatchedPlayer) {
                    "${activeSunpop.spec.playerDeckName} · 5 styles + 15 decks"
                } else {
                    "${playerStyleCfg.styleId.label} · 5 styles + 15 decks"
                },
                trailingValue = "Customize",
                onClick = { vm.setScreen(ScreenNav.PLAYER_STYLES) }
            )
            HorizontalDivider(color = LocalSunpopPalette.current.ink.copy(alpha = 0.08f), modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRowItem(
                icon = Icons.Default.AutoAwesome,
                title = "Motion & Animations",
                subtitle = "${com.example.kilo.ui.motion.LocalKiloMotion.current.preset.displayName} \u00B7 ${com.example.kilo.ui.motion.MotionPreset.entries.size} animations & presets",
                trailingValue = "Studio",
                onClick = { vm.setScreen(ScreenNav.MOTION_STUDIO) }
            )
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("NAVIGATION & SING MODE")
        SettingsGroupCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Default Startup Tab", color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("HOME" to "Home", "EXPLORE" to "Explore", "LIBRARY" to "Library").forEach { (id, label) ->
                        FilterChip(
                            selected = state.defaultStartupTab == id,
                            onClick = { vm.setDefaultStartupTab(id) },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
                Text("Bottom Dock Style", color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("CAPSULE" to "Frosted Capsule", "EDGE" to "Edge-to-Edge Bar").forEach { (id, label) ->
                        FilterChip(
                            selected = state.bottomDockStyle == id,
                            onClick = { vm.setBottomDockStyle(id) },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                CustomizationToggleRow(
                    title = "Show Tab Labels",
                    description = "Display single-word labels under the 4 bottom dock icons",
                    checked = state.showTabLabels,
                    accent = accent,
                    onCheckedChange = vm::setShowTabLabels
                )
                HorizontalDivider(color = LocalSunpopPalette.current.rimBottom)
                Text("Sing Mode Lyric Size", color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20 to "Compact (20sp)", 24 to "Standard (24sp)", 30 to "Stage (30sp)").forEach { (sz, label) ->
                        FilterChip(
                            selected = state.singLyricSizeSp == sz,
                            onClick = { vm.setSingLyricSizeSp(sz) },
                            label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                CustomizationToggleRow(
                    title = "Sing Mode Waveform Ring",
                    description = "Show live audio-reactive visualizer behind lyrics when no synced lines exist",
                    checked = state.singWaveformRingEnabled,
                    accent = accent,
                    onCheckedChange = vm::setSingWaveformRingEnabled
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
fun AppAppearanceScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val palette = com.example.kilo.ui.sunpop.LocalSunpopPalette.current
    val cfg by com.example.kilo.ui.sunpop.SunpopThemeManager.config.collectAsState()
    val lightPresets = remember { com.example.kilo.ui.sunpop.SunpopThemeId.entries.filter { !it.isDark } }
    val darkPresets = remember { com.example.kilo.ui.sunpop.SunpopThemeId.entries.filter { it.isDark } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to appearance", tint = palette.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("KILO v3.9.0 DESIGN STUDIO", color = palette.ctaFill, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Text("15 Sunpop Themes", color = palette.ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(
            "Every theme transforms colors, Home layout, dock style, and its matching expanded Player deck.",
            color = palette.mutedInk,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        // Auto-pair toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.glassFill)
                .border(1.dp, palette.rimBottom, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Match Player Deck to Theme", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                Text("Active: ${palette.spec.number} · ${palette.spec.playerDeckName}", fontSize = 11.sp, color = palette.mutedInk)
            }
            Switch(
                checked = cfg.autoPairLayoutAndPlayer,
                onCheckedChange = { on ->
                    com.example.kilo.ui.sunpop.SunpopThemeManager.update(context, cfg.copy(autoPairLayoutAndPlayer = on))
                    com.example.kilo.ui.sunpop.PlayerStyleManager.update(
                        context,
                        com.example.kilo.ui.sunpop.PlayerStyleManager.recipe.value.copy(useThemeMatchedPlayer = on, useSunpopOverlay = true)
                    )
                }
            )
        }

        Text("LIGHT · 14 SIGNATURE SUNPOP THEMES", color = palette.ctaFill, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp)
        lightPresets.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { preset ->
                    val selected = cfg.themeId == preset
                    val sp = preset.spec
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(sp.canvasStops))
                            .border(
                                if (selected) 2.5.dp else 1.dp,
                                if (selected) sp.ctaFill else sp.ink.copy(alpha = 0.14f),
                                RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                com.example.kilo.ui.sunpop.SunpopThemeManager.selectPreset(context, preset)
                                if (cfg.autoPairLayoutAndPlayer) {
                                    com.example.kilo.ui.sunpop.PlayerStyleManager.update(
                                        context,
                                        com.example.kilo.ui.sunpop.PlayerStyleManager.recipe.value.copy(useThemeMatchedPlayer = true, useSunpopOverlay = true)
                                    )
                                }
                            }
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(sp.ctaFill).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(sp.number, color = com.example.kilo.ui.sunpop.contrastOnColor(sp.ctaFill), fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                            if (selected) {
                                Text("ACTIVE", color = sp.ctaFill, fontSize = 8.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Text(sp.title, color = sp.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(sp.playerDeckName, color = sp.mutedInk, fontSize = 10.sp, maxLines = 1)
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            sp.mixFrames.forEach { mf ->
                                Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(999.dp)).background(Brush.horizontalGradient(listOf(mf.start, mf.end))))
                            }
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Text("NIGHT & ANDROID AUTO · OPTIONAL DARK", color = palette.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp)
        darkPresets.forEach { preset ->
            val selected = cfg.themeId == preset
            val sp = preset.spec
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(sp.canvasStops))
                    .border(
                        if (selected) 2.5.dp else 1.dp,
                        if (selected) sp.ctaFill else Color.White.copy(alpha = 0.18f),
                        RoundedCornerShape(20.dp)
                    )
                    .clickable {
                        com.example.kilo.ui.sunpop.SunpopThemeManager.selectPreset(context, preset)
                        if (cfg.autoPairLayoutAndPlayer) {
                            com.example.kilo.ui.sunpop.PlayerStyleManager.update(
                                context,
                                com.example.kilo.ui.sunpop.PlayerStyleManager.recipe.value.copy(useThemeMatchedPlayer = true, useSunpopOverlay = true)
                            )
                        }
                    }
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(sp.ctaFill).padding(horizontal = 7.dp, vertical = 2.dp)) {
                            Text(sp.number, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                        Column {
                            Text(sp.title, color = sp.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Text("${sp.tagline} · ${sp.playerDeckName}", color = sp.mutedInk, fontSize = 11.sp)
                        }
                    }
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(sp.sparkFill).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(if (selected) "ACTIVE" else "AA NIGHT", color = sp.sparkInk, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    sp.mixFrames.forEach { mf ->
                        Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(999.dp)).background(Brush.horizontalGradient(listOf(mf.start, mf.end))))
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("APPEARANCE MODE", color = palette.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.example.kilo.ui.sunpop.DynamicModeSchedule.entries.forEach { mode ->
                val sel = cfg.dynamicSchedule == mode
                val onCta = com.example.kilo.ui.sunpop.contrastOnColor(palette.ctaFill)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (sel) palette.ctaFill else palette.glassFill)
                        .border(1.dp, if (sel) palette.ctaFill else palette.rimBottom, RoundedCornerShape(999.dp))
                        .clickable { com.example.kilo.ui.sunpop.SunpopThemeManager.update(context, cfg.copy(dynamicSchedule = mode)) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(mode.label, color = if (sel) onCta else palette.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun LegacyUnusedAppAppearancePreviewStub(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to appearance", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("KILO DESIGN STUDIO", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                Text("Themes", color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text(
            "Choose a complete look for Home, Browse, Library, navigation and the player.",
            color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        )
        SettingsSectionHeader("LIVE APPEARANCE PREVIEW")
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(primaryCardShape(skin))
                
                .border(1.dp, LocalSunpopPalette.current.ink.copy(alpha = 0.12f), primaryCardShape(skin))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("PRISM \u00D7 BITCHORD", color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Text(skin.title, color = LocalSunpopPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = if (skin.isLight) Color.White else Color.Black, modifier = Modifier.size(18.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(primaryCardShape(skin))
                        .background(primaryPanelColor(skin))
                        .border(1.dp, LocalSunpopPalette.current.ink.copy(alpha = 0.08f), primaryCardShape(skin))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.linearGradient(listOf(accent, LocalSunpopPalette.current.canvas)))
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Midnight City \u00B7 FLAC 24-bit", color = LocalSunpopPalette.current.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("4-level elevation \u00B7 Specular glass", color = LocalSunpopPalette.current.mutedInk, fontSize = 10.sp, maxLines = 1)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("LIVE", color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("FINE-TUNING STUDIO")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(primaryCardShape(skin))
                .background(primaryPanelColor(skin))
                .border(1.dp, LocalSunpopPalette.current.ink.copy(alpha = 0.09f), primaryCardShape(skin))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Ambient Glow Intensity", color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${(state.themeGlowIntensity * 100).toInt()}%",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Slider(
                value = state.themeGlowIntensity,
                onValueChange = { vm.setThemeGlowIntensity(it) },
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = LocalSunpopPalette.current.ink.copy(alpha = 0.16f))
            )
            Text("Surface Frost", color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Solid", 1 to "Tinted Glass", 2 to "Ultra Frosted").forEach { (mode, label) ->
                    val active = state.themeFrostMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .kiloPressScale()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) accent.copy(alpha = 0.22f) else LocalSunpopPalette.current.ink.copy(alpha = 0.06f))
                            .border(1.dp, if (active) accent else LocalSunpopPalette.current.ink.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .clickable { vm.setThemeFrostMode(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (active) accent else LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            Text("Corner Geometry", color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-1 to "Theme", 0 to "Soft 24", 1 to "Bal 16", 2 to "Sharp 8").forEach { (preset, label) ->
                    val active = state.themeCornerPreset == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .kiloPressScale()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) accent.copy(alpha = 0.22f) else LocalSunpopPalette.current.ink.copy(alpha = 0.06f))
                            .border(1.dp, if (active) accent else LocalSunpopPalette.current.ink.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .clickable { vm.setThemeCornerPreset(preset) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (active) accent else LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Pure OLED Black", color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Deep #000000 canvas on dark themes", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                }
                Switch(checked = state.themeOledBlack, onCheckedChange = { vm.setThemeOledBlack(it) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Compact Density", color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Tighter list spacing across shelves", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                }
                Switch(checked = state.themeCompactDensity, onCheckedChange = { vm.setThemeCompactDensity(it) })
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("CHOOSE A COMPLETE LOOK (${SkinTheme.values().size} THEMES)")
        SkinTheme.values().toList().chunked(2).forEach { rowSkins ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                rowSkins.forEach { skin ->
                    val selected = state.activeSkin == skin
                    val shape = RoundedCornerShape(skin.cardRadius.coerceAtLeast(4).dp)
                    val cardBg = Brush.verticalGradient(listOf(LocalSunpopPalette.current.canvas, LocalSunpopPalette.current.canvas, LocalSunpopPalette.current.canvas))
                    Column(
                        modifier = Modifier.weight(1f).heightIn(min = 188.dp).clip(shape)
                            .background(cardBg)
                            .border(if (selected) 1.5.dp else 1.dp, if (selected) skin.highlight else LocalSunpopPalette.current.ink.copy(alpha = 0.15f), shape)
                            .clickable { vm.setSkin(skin) }.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(skin.highlight))
                            Text(skin.title, color = LocalSunpopPalette.current.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (selected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Active", tint = skin.highlight, modifier = Modifier.size(14.dp))
                            }
                        }
                        AppLayoutPreview(skin)
                        Text(skin.description, color = LocalSunpopPalette.current.mutedInk, fontSize = 9.sp, lineHeight = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(if (selected) "ACTIVE" else "TAP TO APPLY", color = skin.highlight, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
                    }
                }
                repeat(2 - rowSkins.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(9.dp))
        }
    }
}

@Composable
private fun AppLayoutPreview(skin: SkinTheme) {
    val accent = skin.highlight
    val surface = LocalSunpopPalette.current.elevated
    val ink = LocalSunpopPalette.current.ink
    val muted = LocalSunpopPalette.current.mutedInk
    val artShape = RoundedCornerShape((skin.cardRadius / 2).coerceAtLeast(5).dp)
    val label = when (skin) {
        SkinTheme.SUNSET_GLASS -> "LISTENING SPACE"
        SkinTheme.SPOTIFY -> "YOUR ROTATION"
        SkinTheme.YT_MUSIC -> "START RADIO FROM"
        SkinTheme.JIOSAAVN -> "ALBUM PREMIERE"
        SkinTheme.PRISM_GLASS -> "REPLAY \u00B7 YOUR WEEK"
        SkinTheme.FROSTED_NIGHT -> "NOW PLAYING"
        SkinTheme.DEEZER_FLOW -> "ARTIST STORIES"
        SkinTheme.GAANA_BEATS -> "PLAYLISTS FOR YOU"
        SkinTheme.POCKET_MIX -> "KILO POCKET"
        SkinTheme.JIOSAAVN_WAVE -> "RECENTLY PLAYED"
        SkinTheme.YANDEX_WAVE -> "YOUR WAVE"
        SkinTheme.NIGHT_DRIVE -> "AFTER DARK"
        SkinTheme.QOBUZ_EDITORIAL -> "NEW RELEASES"
        SkinTheme.AMAZON_EDITORIAL -> "MONTHLY INSIGHTS"
        SkinTheme.SOUNDCLOUD_WAVE -> "YOUR STREAM"
        SkinTheme.KILO_ORIGINAL -> "KILO ORIGINAL"
        else -> skin.title.uppercase()
    }
    Column(
        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(14.dp))
            .background(LocalSunpopPalette.current.canvas).border(1.dp, ink.copy(alpha = 0.12f), RoundedCornerShape(14.dp)).padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = accent, fontSize = 6.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
        }
        when (skin) {
            SkinTheme.SPOTIFY -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { row -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { col -> Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(surface), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.fillMaxHeight().aspectRatio(1f).background(Brush.linearGradient(listOf(accent.copy(alpha = .72f), surface)))); Box(Modifier.padding(4.dp).fillMaxWidth(.68f).height(3.dp).clip(CircleShape).background(ink.copy(alpha = .72f))) } } } }
            }
            SkinTheme.YT_MUSIC -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(4) { Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(surface).border(1.dp, ink.copy(alpha = .14f), CircleShape)) } }
                repeat(2) { Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(5.dp)).background(surface).padding(5.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)).background(Brush.linearGradient(listOf(accent, LocalSunpopPalette.current.canvas)))); Box(Modifier.padding(start = 5.dp).fillMaxWidth(.6f).height(4.dp).clip(CircleShape).background(ink.copy(alpha = .6f))) } } }
            }
            SkinTheme.JIOSAAVN -> Row(Modifier.weight(1f).fillMaxWidth().clip(artShape).background(surface)) {
                Column(Modifier.weight(1f).fillMaxHeight().padding(7.dp), verticalArrangement = Arrangement.SpaceBetween) { Text("FEATURED", color = accent, fontSize = 5.sp, fontWeight = FontWeight.Bold); Column { Text("New release", color = ink, fontSize = 9.sp, fontWeight = FontWeight.Bold); Text("Listen now  ›", color = muted, fontSize = 6.sp) } }
                Box(Modifier.fillMaxHeight().width(66.dp).background(Brush.linearGradient(listOf(accent.copy(alpha = .65f), LocalSunpopPalette.current.canvas, surface))))
            }
            SkinTheme.PRISM_GLASS -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().weight(1.1f).clip(RoundedCornerShape(7.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .9f), Color(0xFFC69C67), Color(0xFF55A58A)))).padding(6.dp), contentAlignment = Alignment.BottomStart) { Text("REPLAY 2026 \u00B7 18h 24m", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold) }
                Row(Modifier.weight(.8f), horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(surface).border(1.dp, ink.copy(alpha = .1f), RoundedCornerShape(6.dp))) } }
            }
            SkinTheme.DEEZER_FLOW -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { repeat(5) { i -> Box(Modifier.size(19.dp).clip(CircleShape).background(Brush.linearGradient(listOf(accent.copy(alpha = 1f - i * .1f), Color(0xFF3D93EE)))).border(1.dp, ink.copy(alpha = .6f), CircleShape)) } }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { i -> Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .62f + i * .08f), surface)))) } }
            }
            SkinTheme.GAANA_BEATS -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { i -> Column(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(5.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .72f - i * .12f), surface)))); Box(Modifier.padding(top = 3.dp).fillMaxWidth(.72f).height(3.dp).clip(CircleShape).background(ink.copy(alpha = .62f))) } } }
                Box(Modifier.fillMaxWidth(.5f).height(4.dp).clip(CircleShape).background(accent))
            }
            SkinTheme.POCKET_MIX -> Row(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFFD6E9A5)).border(3.dp, Color(0xFF172018), RoundedCornerShape(6.dp)).padding(5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("NOW PLAYING", color = Color(0xFF263123), fontSize = 6.sp, fontWeight = FontWeight.Black); Box(Modifier.fillMaxWidth(.8f).height(4.dp).clip(CircleShape).background(Color(0xFF48553C))); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Text("◀", color = Color.DarkGray, fontSize = 8.sp); Text("Ⅱ", color = Color.DarkGray, fontSize = 8.sp); Text("▶", color = Color.DarkGray, fontSize = 8.sp) } }
                Box(Modifier.size(54.dp).clip(CircleShape).background(Color(0xFFE9EBE4)).border(1.dp, Color(0xFFABB0A5), CircleShape), contentAlignment = Alignment.Center) { Box(Modifier.size(19.dp).clip(CircleShape).background(Color.White).border(1.dp, Color.LightGray, CircleShape)) }
            }
            SkinTheme.JIOSAAVN_WAVE -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(4) { i -> Column(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(5.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .55f + i * .08f), surface)))); Text("Mix ${i + 1}", color = ink, fontSize = 5.sp, maxLines = 1) } } }
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(5.dp)).background(surface))
            }
            SkinTheme.YANDEX_WAVE -> Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFFFFC444), Color(0xFFFF3E9D), Color(0xFF7955F8))))) {
                Column(Modifier.align(Alignment.CenterStart).padding(7.dp)) { Text("YOUR WAVE", color = Color.White.copy(alpha = .75f), fontSize = 5.sp, fontWeight = FontWeight.Bold); Text("Made for this moment", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                Box(Modifier.align(Alignment.CenterEnd).padding(7.dp).size(20.dp).clip(CircleShape).background(Color.White.copy(alpha = .9f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.PlayArrow, null, tint = accent, modifier = Modifier.size(13.dp)) }
            }
            SkinTheme.NIGHT_DRIVE -> Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF071526), Color(0xFF17365A), Color(0xFF090C1A))))) {
                repeat(4) { i -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.22f + i * .12f).height((10 + i * 6).dp).background(accent.copy(alpha = .1f + i * .04f))) }
                Column(Modifier.align(Alignment.CenterStart).padding(7.dp)) { Text("AFTER DARK", color = accent, fontSize = 6.sp, fontWeight = FontWeight.Bold); Text("Night Drive", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
            SkinTheme.QOBUZ_EDITORIAL -> Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxHeight().weight(.8f).clip(RoundedCornerShape(3.dp)).background(Brush.verticalGradient(listOf(accent.copy(alpha = .5f), LocalSunpopPalette.current.canvas, surface))))
                Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 5.dp), verticalArrangement = Arrangement.SpaceBetween) { Text("EDITOR'S PICK", color = accent, fontSize = 5.sp, fontWeight = FontWeight.Bold); Column { Text("Listen closely", color = ink, fontSize = 9.sp, fontWeight = FontWeight.SemiBold); Text("24-bit \u00B7 Hi-Res", color = muted, fontSize = 6.sp) }; Box(Modifier.fillMaxWidth(.55f).height(2.dp).background(accent)) }
            }
            SkinTheme.AMAZON_EDITORIAL -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf("MINUTES", "ARTISTS").forEachIndexed { i, item -> Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(surface).padding(6.dp), verticalArrangement = Arrangement.SpaceBetween) { Text(item, color = accent, fontSize = 5.sp, fontWeight = FontWeight.Bold); Text(if (i == 0) "1,248" else "36", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold) } } }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(accent, surface))))
            }
            SkinTheme.SOUNDCLOUD_WAVE -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) { repeat(32) { i -> Box(Modifier.weight(1f).height((5 + ((i * 11) % 25)).dp).clip(CircleShape).background(accent.copy(alpha = .65f + (i % 3) * .1f))) } }
                repeat(2) { Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(4.dp)).background(surface)) }
            }
            SkinTheme.KILO_ORIGINAL -> Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFF10283A), Color(0xFF11162A), Color(0xFF261441))))) {
                Text("K", color = accent.copy(alpha = .22f), fontSize = 84.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.CenterEnd))
                Column(Modifier.align(Alignment.CenterStart).padding(8.dp)) { Text("KILO ORIGINAL", color = accent, fontSize = 6.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp); Text("Made around you.", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold); Text("Personal sound \u00B7 live", color = Color.White.copy(alpha = .75f), fontSize = 6.sp) }
            }
            SkinTheme.SUNSET_GLASS -> Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .4f), surface, LocalSunpopPalette.current.canvas))).border(1.dp, ink.copy(alpha = .3f), RoundedCornerShape(14.dp))) {
                Column(Modifier.align(Alignment.BottomStart).padding(7.dp)) { Text("FLOATING GLASS PLAYER", color = ink.copy(alpha = .72f), fontSize = 5.sp, fontWeight = FontWeight.Bold); Text("A softer listening space", color = ink, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(width = 26.dp, height = 12.dp).clip(CircleShape).background(ink.copy(alpha = .14f)).border(1.dp, ink.copy(alpha = .23f), CircleShape))
            }
            SkinTheme.FROSTED_NIGHT -> Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(surface).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(5.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .55f), Color(0xFF18212C))))); Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("NOW PLAYING", color = accent, fontSize = 5.sp, fontWeight = FontWeight.Bold); Box(Modifier.fillMaxWidth(.75f).height(4.dp).clip(CircleShape).background(ink.copy(alpha = .78f))); Box(Modifier.fillMaxWidth(.48f).height(3.dp).clip(CircleShape).background(muted.copy(alpha = .55f))) } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Text("◀      Ⅱ      ▶", color = ink, fontSize = 7.sp) }
            }
            else -> when (skin.layoutFamily) {
                5 -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(2) { Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(skin.cardRadius.coerceAtLeast(2).dp)).background(surface).border(1.dp, accent.copy(alpha = .6f), RoundedCornerShape(skin.cardRadius.coerceAtLeast(2).dp))) } } }
                }
                6 -> Row(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(skin.cardRadius.dp)).background(surface).padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(CircleShape).background(Brush.radialGradient(listOf(accent, surface))).border(1.5.dp, accent, CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Box(Modifier.fillMaxWidth(.8f).height(4.dp).clip(CircleShape).background(ink.copy(alpha = .8f))); Box(Modifier.fillMaxWidth(.5f).height(3.dp).clip(CircleShape).background(muted.copy(alpha = .6f))) }
                }
                7 -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(3) { Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(skin.cardRadius.dp)).background(surface)) }
                }
                else -> Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(skin.cardRadius.coerceAtLeast(6).dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .38f), surface, LocalSunpopPalette.current.canvas)))) {
                    Column(Modifier.align(Alignment.BottomStart).padding(6.dp)) { Text(skin.title, color = ink, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(5.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            repeat(4) { i -> Box(Modifier.width(if (i == skin.ordinal % 4) 17.dp else 8.dp).height(2.dp).clip(CircleShape).background(if (i == skin.ordinal % 4) accent else muted.copy(alpha = .38f))) }
        }
    }
}

@Composable
private fun AutoLayoutPreview(index: Int, accent: Color, modifier: Modifier = Modifier) {
    val shell = RoundedCornerShape(9.dp)
    val tile = RoundedCornerShape(if (index % 3 == 0) 8.dp else 3.dp)
    Column(
        modifier.fillMaxWidth().height(96.dp).clip(shell).background(Color(0xFF070B11))
            .border(1.dp, accent.copy(alpha = 0.3f), shell).padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(15.dp).height(2.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)))
            Spacer(Modifier.width(4.dp))
            Box(Modifier.width(8.dp).height(2.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f)))
            Spacer(Modifier.weight(1f))
            repeat(3) { Box(Modifier.padding(start = 2.dp).size(3.dp).clip(CircleShape).background(accent.copy(alpha = 0.9f))) }
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Column(Modifier.width(12.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                repeat(4) { Box(Modifier.size(if (it == index % 4) 6.dp else 5.dp).clip(CircleShape).background(if (it == index % 4) accent else Color.White.copy(0.55f))) }
            }
            when (index) {
                0, 1, 2, 3 -> {
                    Row(Modifier.fillMaxSize().clip(tile).background(Color(0xFF111A25)).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.fillMaxHeight().weight(if (index == 1) 1f else 0.72f).clip(tile).background(Brush.linearGradient(listOf(accent, Color(0xFF151D34), accent.copy(alpha = 0.38f)))))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.Start) {
                            Box(Modifier.fillMaxWidth(0.78f).height(4.dp).clip(CircleShape).background(Color.White.copy(0.88f)))
                            Box(Modifier.fillMaxWidth(0.42f).height(3.dp).clip(CircleShape).background(Color.White.copy(0.4f)))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Box(Modifier.size(if (it == 1) 9.dp else 5.dp).clip(CircleShape).background(if (it == 1) accent else Color.White)) } }
                        }
                        if (index == 3) Box(Modifier.width(28.dp).fillMaxHeight().clip(tile).background(Color(0xFF192334)))
                    }
                }
                4, 5 -> {
                    Column(Modifier.fillMaxSize().clip(tile).background(Color(0xFF101722)).padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (index == 5) repeat(3) { Box(Modifier.fillMaxWidth(if (it == 1) 0.55f else 0.85f).height(3.dp).clip(CircleShape).background(Color.White.copy(0.66f))) }
                        else repeat(3) { i -> Row(Modifier.fillMaxWidth().weight(1f).clip(tile).background(Color(0xFF172130)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Box(Modifier.size(10.dp).clip(tile).background(accent.copy(alpha = 0.8f - i * 0.12f))); Box(Modifier.fillMaxWidth(0.62f).height(3.dp).clip(CircleShape).background(Color.White.copy(0.72f))) } }
                    }
                }
                7, 8 -> {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { r -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { c -> Box(Modifier.weight(1f).fillMaxHeight().clip(tile).background(Brush.linearGradient(listOf(accent.copy(alpha = 0.75f - (r + c) * 0.1f), Color(0xFF111B28))))) } } }
                    }
                }
                else -> {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(3) { i -> Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(3.dp)) { Box(Modifier.fillMaxWidth().weight(1f).clip(tile).background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.85f - i * 0.15f), Color(0xFF121A2A))))); Box(Modifier.fillMaxWidth(0.75f).height(3.dp).clip(CircleShape).background(Color.White.copy(0.5f))) } }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(17.dp).clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF111925)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(Brush.linearGradient(listOf(accent, Color(0xFF17243A)))))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.fillMaxWidth(0.6f).height(3.dp).clip(CircleShape).background(Color.White.copy(0.78f)))
                Box(Modifier.fillMaxWidth(0.35f).height(2.dp).clip(CircleShape).background(Color.White.copy(0.38f)))
            }
            repeat(3) { i -> Box(Modifier.size(if (i == 1) 7.dp else 4.dp).clip(CircleShape).background(if (i == 1) Color.White else accent)) }
        }
        Row(Modifier.fillMaxWidth().height(3.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            repeat(4) { i -> Box(Modifier.width(if (i == index % 4) 12.dp else 6.dp).height(2.dp).clip(CircleShape).background(if (i == index % 4) accent else Color.White.copy(0.25f))) }
        }
    }
}

@Composable
fun AndroidAutoSettingsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val accent = LocalSunpopPalette.current.ctaFill
    var showGuide by remember { mutableStateOf(false) }
    var showCarCockpit by remember { mutableStateOf(false) }
    var autoNightTwilight by remember {
        mutableStateOf(com.example.kilo.ui.sunpop.aa.SunpopAaArtworkBaker.isAutoNightEnabled(context))
    }
    if (showCarCockpit) {
        val posSnap by vm.playbackPosition.collectAsState()
        val sparkBadge by com.example.kilo.discovery.spark.SparkDiscoveryEngine.activeSparkBadge.collectAsState()
        val signalPath by com.example.kilo.domain.audio.AudioUpscalerManager.signalPath.collectAsState()
        val sunpopPal = LocalSunpopPalette.current
        Dialog(
            onDismissRequest = { showCarCockpit = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            com.example.kilo.ui.sunpop.aa.CarModeCockpitScreen(
                song = state.activeSong,
                isPlaying = state.isPlaying,
                progress = posSnap.progress,
                positionMs = posSnap.positionMs,
                durationMs = posSnap.durationMs.coerceAtLeast(state.currentDurationMs),
                sparkBadge = sparkBadge,
                signalSummary = signalPath.summary(),
                isOfflineFailover = false,
                isNightMode = sunpopPal.isDark,
                palette = sunpopPal,
                onTogglePlay = { vm.togglePlay() },
                onNext = { vm.nextTrack() },
                onPrevious = { vm.prevTrack() },
                onSeek = { frac -> vm.seekTo(frac) },
                onLikeCache = { vm.toggleFavorite(state.activeSong.id) },
                onBestPart = { vm.nextTrack() },
                onEndlessRadio = { vm.setScreen(ScreenNav.RADIO); showCarCockpit = false },
                onToggleThemeNight = {
                    val target = if (sunpopPal.isDark) {
                        com.example.kilo.ui.sunpop.SunpopThemeId.SUNPOP_CLASSIC
                    } else {
                        com.example.kilo.ui.sunpop.SunpopThemeId.TWILIGHT_POP
                    }
                    com.example.kilo.ui.sunpop.SunpopThemeManager.selectPreset(context, target)
                },
                onExit = { showCarCockpit = false }
            )
        }
    }
    var homePriority by remember {
        mutableStateOf(AndroidAutoHomeLayouts.normalizePriority(
            context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE)
                .getString(AndroidAutoHomeLayouts.ORDER_PREFERENCE, null)
        ))
    }
    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops)).statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink)
            }
            Column {
                Text("KILO IN THE CAR", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Android Auto", color = LocalSunpopPalette.current.ink, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Choose how KILO appears in your car. Android Auto keeps its driver-safe controls and applies the final card size and spacing.",
                    color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp, lineHeight = 19.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
            item {
                SettingsGroupCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val p = LocalSunpopPalette.current
                        val ctaInk = com.example.kilo.ui.sunpop.contrastOnColor(p.ctaFill)
                        Text("Widescreen Car Mode Cockpit", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text("0° locked upright layout with 56–72 dp thumb targets, KeepScreenOn & active Sunpop AA theme.", color = p.mutedInk, fontSize = 12.sp, lineHeight = 16.sp)
                        com.example.kilo.ui.sunpop.SunpopToyButton(
                            onClick = { showCarCockpit = true },
                            fillColor = p.ctaFill,
                            lipColor = p.ctaLip,
                            lipHeight = 3.dp,
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Text("Launch Car Mode Cockpit", color = ctaInk, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        HorizontalDivider(color = p.rimBottom)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-switch AA to Twilight Pop at Night", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("Prevents cabin glare when headlights / Night Mode engage.", color = p.mutedInk, fontSize = 11.sp)
                            }
                            Switch(
                                checked = autoNightTwilight,
                                onCheckedChange = { enabled ->
                                    autoNightTwilight = enabled
                                    com.example.kilo.ui.sunpop.aa.SunpopAaArtworkBaker.setAutoNightEnabled(context, enabled)
                                }
                            )
                        }
                    }
                }
            }
            item {
                SettingsGroupCard {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Quick guide to KILO in the car", color = LocalSunpopPalette.current.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("A short, skippable tour of Home, Browse, Radio, and Search.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        TextButton(onClick = { showGuide = true }) { Text("Take tour", color = accent) }
                    }
                }
            }
            item {
                SettingsGroupCard {
                    CustomizationToggleRow(
                        title = "Play when Android Auto connects",
                        description = "Resume the current queue when the car opens Kilo. Off by default.",
                        checked = state.autoPlayOnCarConnect,
                        accent = accent,
                        onCheckedChange = vm::setAutoPlayOnCarConnect
                    )
                    HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
                    CustomizationToggleRow(
                        title = "Pause or lower music for calls",
                        description = "Use Android audio focus so calls and navigation can be heard.",
                        checked = state.pauseForCalls,
                        accent = accent,
                        onCheckedChange = vm::setPauseForCalls
                    )
                }
            }
            item { SettingsSectionHeader("HOME LAYOUT") }
            item {
                Text("Ten presets for different listening habits. The selected layout changes the Home browse tree only; playback and search stay on their existing paths.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            AndroidAutoHomeLayouts.presets.chunked(2).forEachIndexed { rowIndex, rowChoices ->
                item(key = "auto_layout_row_$rowIndex") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowChoices.forEach { preset ->
                            val previewIndex = AndroidAutoHomeLayouts.presets.indexOf(preset)
                            val selected = state.autoLayoutMode == preset.id
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) accent.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.035f))
                                    .border(1.dp, if (selected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                                    .clickable { vm.setAutoLayoutMode(preset.id) }.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                AutoLayoutPreview(previewIndex, accent)
                                Text(preset.name, color = if (selected) Color.White else Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(preset.description, color = LocalSunpopPalette.current.mutedInk, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(if (selected) "Selected" else "Tap to use", color = if (selected) accent else Color.White.copy(alpha = 0.48f), fontSize = 10.sp)
                            }
                        }
                        if (rowChoices.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item { SettingsSectionHeader("HOME PRIORITY") }
            item {
                Text("Move the sections you use most toward the top. This order is applied within each layout.", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            item {
                SettingsGroupCard {
                    homePriority.forEachIndexed { index, key ->
                        val title = AndroidAutoHomeLayouts.priorityChoices.firstOrNull { it.first == key }?.second ?: key
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}.", color = accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
                            Text(title, color = LocalSunpopPalette.current.ink, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    val updated = homePriority.toMutableList().also {
                                        val moved = it.removeAt(index)
                                        it.add(index - 1, moved)
                                    }
                                    homePriority = updated
                                    context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE).edit()
                                        .putString(AndroidAutoHomeLayouts.ORDER_PREFERENCE, updated.joinToString(","))
                                        .apply()
                                },
                                enabled = index > 0
                            ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move $title up", tint = if (index > 0) accent else Color.Gray) }
                            IconButton(
                                onClick = {
                                    val updated = homePriority.toMutableList().also {
                                        val moved = it.removeAt(index)
                                        it.add(index + 1, moved)
                                    }
                                    homePriority = updated
                                    context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE).edit()
                                        .putString(AndroidAutoHomeLayouts.ORDER_PREFERENCE, updated.joinToString(","))
                                        .apply()
                                },
                                enabled = index < homePriority.lastIndex
                            ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move $title down", tint = if (index < homePriority.lastIndex) accent else Color.Gray) }
                        }
                        if (index < homePriority.lastIndex) HorizontalDivider(color = LocalSunpopPalette.current.rimBottom, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }
    if (showGuide) {
        KiloStepGuideDialog(
            title = "KILO in Android Auto",
            steps = listOf(
                KiloGuideStep("Four places to start", "The car screen has Home, Browse, Radio, and Search. Android Auto displays them with its standard driver-safe controls."),
                KiloGuideStep("Home", "Continue Listening and Quick Picks are at the top, followed by recent and personalized music."),
                KiloGuideStep("Browse", "Open moods, genres, languages, and your library categories. Pick a category to see matching music."),
                KiloGuideStep("Radio", "Start a station for continuous listening, or return to a station you played recently."),
                KiloGuideStep("Search", "Use voice search while driving when possible. Choose or organize a queue before you start moving."),
            ),
            accent = accent,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
private fun PlayerStylePreview(style: PlayerStylePreset) {
    val shape = RoundedCornerShape(style.cornerRadius.coerceAtMost(22).dp)
    val artShape = if (style.layoutStyle == 2) CircleShape else playerArtworkShape(style)
    Box(
        Modifier.fillMaxWidth().height(108.dp).clip(shape)
            .background(Brush.linearGradient(listOf(style.accent.copy(alpha = style.glow + 0.22f), style.background, Color(0xFF080A10))))
            .padding(8.dp)
    ) {
        when (style.layoutStyle) {
            0 -> Row(Modifier.fillMaxSize().clip(shape).background(style.background.copy(alpha = 0.68f)).padding(7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(53.dp).clip(artShape).background(Brush.linearGradient(listOf(style.accent, Color(0xFF20263D), style.background))))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("NOW PLAYING", color = style.accent, fontSize = 6.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                    Text("Midnight Drive", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("KILO \u00B7 3:45", color = Color.White.copy(0.55f), fontSize = 6.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(3) { Box(Modifier.size(if (it == 1) 12.dp else 7.dp).clip(playerControlShape(style)).background(if (it == 1) style.accent else Color.White.copy(0.5f))) } }
                }
            }
            1 -> Box(Modifier.fillMaxSize().clip(shape).background(Brush.linearGradient(listOf(style.accent, style.background, Color(0xFF08111D))))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(0.48f).align(Alignment.CenterStart).padding(5.dp).clip(artShape).background(Brush.verticalGradient(listOf(Color(0xFF6DB7D9), style.accent, Color(0xFF131326)))))
                Column(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.52f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("FULL BLEED", color = style.accent, fontSize = 6.sp, fontWeight = FontWeight.Bold)
                    Text("Midnight\nDrive", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 10.sp)
                    PlayerSignalBars(style.accent, style.id.hashCode(), 16.dp)
                }
            }
            2 -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(62.dp).border(2.dp, style.accent, CircleShape).padding(4.dp).clip(CircleShape).background(Brush.radialGradient(listOf(style.accent, Color(0xFF0A0A12), style.background))))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("VINYL / HALO", color = style.accent, fontSize = 6.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Midnight Drive", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    PlayerSignalBars(style.accent, style.id.length, 19.dp)
                }
            }
            3 -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.fillMaxHeight().weight(0.85f).clip(artShape).background(Brush.linearGradient(listOf(style.accent, Color(0xFF14223A), style.background))))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("SIDE PANEL", color = style.accent, fontSize = 6.sp, fontWeight = FontWeight.Bold)
                    Text("Midnight Drive", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text("KILO", color = Color.White.copy(0.55f), fontSize = 6.sp)
                    PlayerSignalBars(style.accent, style.cornerRadius, 22.dp)
                }
            }
            4 -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                Text("SPECTRUM DECK", color = style.accent, fontSize = 6.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                PlayerSignalBars(style.accent, style.cornerRadius + style.layoutStyle, 34.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(5) { Box(Modifier.size(if (it == 2) 11.dp else 7.dp).clip(playerControlShape(style)).background(if (it == 2) style.accent else Color.White.copy(0.65f))) } }
            }
            else -> Box(Modifier.fillMaxSize().clip(shape).background(style.background.copy(alpha = 0.65f))) {
                PlayerSignalBars(style.accent.copy(alpha = 0.72f), style.id.hashCode(), 72.dp)
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(50)).background(style.accent.copy(alpha = 0.28f)).border(1.dp, style.accent.copy(alpha = 0.65f), RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(25.dp).clip(artShape).background(Brush.linearGradient(listOf(style.accent, Color(0xFF182039)))))
                    Column(Modifier.weight(1f)) { Text("Midnight Drive", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold); Text("KILO \u00B7 LIVE", color = style.accent, fontSize = 5.sp) }
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = style.accent, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
fun PlayerStylesScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val p = LocalSunpopPalette.current
    val recipe by com.example.kilo.ui.sunpop.PlayerStyleManager.recipe.collectAsState()
    val themeCfg by com.example.kilo.ui.sunpop.SunpopThemeManager.config.collectAsState()
    var colorHex by remember(state.customPlayerAccent) { mutableStateOf(playerColorHex(state.customPlayerAccent)) }
    val customColorOptions = listOf(
        Color(0xFFFF5038), Color(0xFF7C3AED), Color(0xFF00B4C9), Color(0xFFFF7A00),
        Color(0xFFFF3E7F), Color(0xFF2563EB), Color(0xFF159A73), Color(0xFFC8FF1A)
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(p.spec.canvasStops))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.handleSystemBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to appearance", tint = p.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("SUNPOP DECK STUDIO", color = p.ctaFill, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Text("Player Styles", color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                com.example.kilo.ui.sunpop.SunpopGlassSurface(
                    palette = p,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Match Deck to Active Theme", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Now: ${p.spec.number} · ${p.spec.playerDeckName}", color = p.mutedInk, fontSize = 11.sp)
                        }
                        Switch(
                            checked = recipe.useThemeMatchedPlayer,
                            onCheckedChange = { on ->
                                com.example.kilo.ui.sunpop.PlayerStyleManager.update(
                                    context,
                                    recipe.copy(useThemeMatchedPlayer = on, useSunpopOverlay = true)
                                )
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.ctaFill)
                        )
                    }
                }
            }
            item {
                Text("5 SIGNATURE SUNPOP PLAYER STYLES", color = p.ctaFill, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp)
            }
            com.example.kilo.ui.sunpop.SunpopPlayerStyleId.entries.chunked(2).forEach { pair ->
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { styleId ->
                            val selected = !recipe.useThemeMatchedPlayer && recipe.styleId == styleId
                            val cardTint = when (styleId) {
                                com.example.kilo.ui.sunpop.SunpopPlayerStyleId.SUNPOP_TOYETIC -> Color(0xFFFF5038)
                                com.example.kilo.ui.sunpop.SunpopPlayerStyleId.ACRYLIC_GLASS -> Color(0xFF00B4C9)
                                com.example.kilo.ui.sunpop.SunpopPlayerStyleId.VINYL_DECK -> Color(0xFFD97706)
                                com.example.kilo.ui.sunpop.SunpopPlayerStyleId.EDITORIAL_POSTER -> Color(0xFF7C3AED)
                                com.example.kilo.ui.sunpop.SunpopPlayerStyleId.DRIVE_FOCUS -> Color(0xFF222B4D)
                                com.example.kilo.ui.sunpop.SunpopPlayerStyleId.CLASSIC_STUDIO -> Color(0xFF64748B)
                            }
                            val chipInk = com.example.kilo.ui.sunpop.contrastOnColor(cardTint)
                            com.example.kilo.ui.sunpop.SunpopGlassSurface(
                                palette = p,
                                shape = RoundedCornerShape(20.dp),
                                shadowElevation = if (selected) 8.dp else 3.dp,
                                fillOverride = p.elevated,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(if (selected) 2.5.dp else 1.dp, if (selected) cardTint else p.rimBottom, RoundedCornerShape(20.dp))
                                    .clickable {
                                        com.example.kilo.ui.sunpop.PlayerStyleManager.selectStyle(context, styleId)
                                    }
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(64.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Brush.linearGradient(listOf(cardTint, cardTint.copy(alpha = 0.72f)))),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.9f)))
                                            Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)), contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = chipInk, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(styleId.label, color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f))
                                        if (selected) {
                                            Text("ON", color = cardTint, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                        }
                                    }
                                    Text(styleId.subtitle, color = p.mutedInk, fontSize = 10.sp, maxLines = 2, lineHeight = 13.sp)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                Text("15 THEME-MATCHED SUNPOP DECKS", color = p.ctaFill, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp)
            }
            com.example.kilo.ui.sunpop.SunpopThemeId.entries.chunked(2).forEach { pair ->
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { preset ->
                            val sp = preset.spec
                            val selected = recipe.useThemeMatchedPlayer && themeCfg.themeId == preset
                            val tagInk = com.example.kilo.ui.sunpop.contrastOnColor(sp.ctaFill)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Brush.linearGradient(sp.canvasStops))
                                    .border(if (selected) 2.5.dp else 1.dp, if (selected) sp.ctaFill else sp.ink.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                    .clickable {
                                        com.example.kilo.ui.sunpop.SunpopThemeManager.selectPreset(context, preset)
                                        com.example.kilo.ui.sunpop.PlayerStyleManager.update(
                                            context,
                                            recipe.copy(useThemeMatchedPlayer = true, useSunpopOverlay = true)
                                        )
                                    }
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(sp.ctaFill).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                        Text(sp.number, color = tagInk, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    }
                                    if (selected) Text("ACTIVE", color = sp.ctaFill, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                                Text(sp.playerDeckName, color = sp.ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                Text(sp.title, color = sp.mutedInk, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item {
                com.example.kilo.ui.sunpop.SunpopGlassSurface(
                    palette = p,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("CUSTOM ACCENT SWATCH", color = p.ctaFill, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            customColorOptions.forEach { swatch ->
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape).background(swatch)
                                        .then(if (swatch == state.customPlayerAccent) Modifier.border(2.5.dp, p.ink, CircleShape) else Modifier)
                                        .clickable { vm.setCustomPlayerAccent(playerColorHex(swatch)) }
                                )
                            }
                        }
                        OutlinedButton(onClick = vm::openCustomPlayerColorDialog, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Text("Enter HEX color  ${playerColorHex(state.customPlayerAccent)}", color = p.ctaFill, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (state.showCustomPlayerColorDialog) {
        val parsedColor = parsePlayerColor(colorHex)
        AlertDialog(
            onDismissRequest = vm::closeCustomPlayerColorDialog,
            title = { Text("Custom player color", color = p.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Enter a six-digit HEX color.", color = p.mutedInk, fontSize = 13.sp)
                    OutlinedTextField(
                        value = colorHex,
                        onValueChange = { colorHex = it.take(9) },
                        label = { Text("HEX color") },
                        singleLine = true,
                        isError = parsedColor == null,
                        leadingIcon = { if (parsedColor != null) Box(Modifier.size(18.dp).clip(CircleShape).background(parsedColor)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = p.ink,
                            unfocusedTextColor = p.ink,
                            focusedBorderColor = p.ctaFill,
                            unfocusedBorderColor = p.rimBottom
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.setCustomPlayerAccent(colorHex) }, enabled = parsedColor != null) {
                    Text("Apply", color = p.ctaFill, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = vm::closeCustomPlayerColorDialog) { Text("Cancel", color = p.mutedInk) } },
            containerColor = p.elevated,
            titleContentColor = p.ink,
            textContentColor = p.ink
        )
    }
}

@Composable
fun CustomizationToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val p = LocalSunpopPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(if (enabled) description else "$description \u00B7 Required by this theme", color = p.mutedInk, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange.takeIf { enabled },
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.ctaFill)
        )
    }
}

@Composable
fun SettingsSectionHeader(title: String) {
    val p = LocalSunpopPalette.current
    Text(
        text = title,
        color = p.ctaFill,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    val p = LocalSunpopPalette.current
    com.example.kilo.ui.sunpop.SunpopGlassSurface(
        palette = p,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 5.dp,
        fillOverride = p.elevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    trailingValue: String? = null,
    onClick: () -> Unit
) {
    val p = LocalSunpopPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sunpopBounceClick(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(p.ctaFill.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = p.ctaFill, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (badgeText != null) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(p.sparkLime).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(badgeText, color = p.sparkInk, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = p.mutedInk, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailingValue != null) {
            Text(trailingValue, color = p.mutedInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = p.mutedInk, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun ExploreScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val moodTags = state.listenerProfile.favoriteMoods.toList().ifEmpty {
        listOf("Night Drive", "Workout", "Focus", "Relax", "Happy", "Road Trip", "Gaming", "Coffee Vibes")
    }
    val genreTags = state.listenerProfile.favoriteGenres.toList().ifEmpty {
        listOf("Pop", "Hip-Hop", "R&B", "Electronic", "Rock", "Lofi", "Indie Rock", "Bollywood")
    }

    fun searchCollection(query: String) {
        vm.onSearchQueryChanged(query)
        vm.setScreen(ScreenNav.SEARCH)
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            com.example.kilo.ui.sunpop.SunpopSpinningGlyph(size = 24.dp)
            Text(when (skin.layoutFamily) { 0 -> "Explore"; 1 -> "Browse"; 2 -> "Vibe Arcade"; 3 -> "Discover"; else -> "Explore" }, color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.Black)
            com.example.kilo.ui.sunpop.SunpopSparkBadge(label = "ARCADE")
        }
        Spacer(modifier = Modifier.height(8.dp))
        BrowseCategoryTags("MOODS", moodTags, state.selectedMood, skin, accent) { category ->
            vm.openBrowseCategory(category, BrowseCategoryKind.MOOD)
        }
        BrowseCategoryTags("GENRES", genreTags, state.selectedMood, skin, accent) { category ->
            vm.openBrowseCategory(category, BrowseCategoryKind.GENRE)
        }
        KiloSection("QUICK BROWSE", accent = accent)
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val genres = listOf("Discover", "Global Top 50", "80s & 90s Classics", "Synthwave", "Indie Chill", "Alternative", "Electronic", "R&B")
            itemsIndexed(genres, key = { index, mood -> "radio_category_${index}_$mood" }, contentType = { _, _ -> "genre_chip" }) { _, mood ->
                Box(
                    modifier = Modifier
                        .clip(primaryCardShape(skin))
                        .background(if (state.selectedMood == mood) accent else primaryPanelColor(skin))
                        .then(if (skin.layoutFamily == 0) Modifier.border(1.dp, LocalSunpopPalette.current.rimBottom, primaryCardShape(skin)) else Modifier)
                        .clickable {
                            if (mood != "Discover") {
                                if (mood in setOf("Synthwave", "Alternative", "Electronic", "R&B")) {
                                    vm.openBrowseCategory(mood, BrowseCategoryKind.GENRE)
                                } else {
                                    searchCollection(mood)
                                }
                            } else {
                                vm.setDiscoveryMood(mood)
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(mood, color = if (state.selectedMood == mood) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = if (skin.layoutFamily == 3) 14.sp else 13.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(
                state.playlist,
                key = { index, song -> "radio_song_${song.videoId.ifBlank { song.id }}_$index" },
                contentType = { _, _ -> "song" }
            ) { idx, song ->
                BitchordSongRowItem(
                    song = song,
                    isCurrent = idx == state.currentIndex,
                    onClick = { vm.playSongFromShelf(song, state.playlist) },
                    vm = vm
                )
            }
        }
    }
}

@Composable
private fun BrowseCategoryTags(
    title: String,
    tags: List<String>,
    selectedCategory: String,
    skin: SkinTheme,
    accent: Color,
    onCategorySelected: (String) -> Unit
) {
    Column {
        KiloSection(title, accent = accent)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(tags.distinct(), key = { "$title:$it" }, contentType = { "tag" }) { tag ->
                val selected = selectedCategory.equals(tag, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) accent else primaryPanelColor(skin))
                        .then(
                            if (skin.layoutFamily == 0) Modifier.border(
                                1.dp,
                                Color.White.copy(alpha = if (selected) 0.22f else 0.12f),
                                RoundedCornerShape(50)
                            ) else Modifier
                        )
                        .clickable { onCategorySelected(tag) }
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                ) {
                    Text(
                        tag,
                        color = if (selected) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (skin.layoutFamily == 3) 14.sp else 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SearchScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    var selectedSearchTab by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    val disclosurePreferences = remember(context) { context.getSharedPreferences("vybe_app_settings", Context.MODE_PRIVATE) }
    var showRecognitionDisclosure by remember { mutableStateOf(false) }
    var showRecognitionTokenDialog by remember { mutableStateOf(false) }
    var recognitionToken by remember { mutableStateOf(AuddTokenStore(context).read().orEmpty()) }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.recognizeSong()
        else Toast.makeText(context, "Microphone access is needed to identify a song.", Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(Unit) { vm.loadRecognitionHistory() }
    // Clear previous query automatically whenever leaving Search so re-entering starts fresh.
    DisposableEffect(Unit) {
        onDispose {
            if (vm.state.value.searchQuery.isNotBlank()) {
                vm.onSearchQueryChanged("")
            }
        }
    }
    val displayList = if (state.searchQuery.isBlank()) emptyList() else state.searchResults
    val playlistQuery = state.searchQuery.trim()
    val savedPlaylistResults = state.savedPlaylists.filter { playlistQuery.isBlank() || it.name.contains(playlistQuery, ignoreCase = true) }
    val youtubePlaylistResults = state.youtubeMusicPlaylists.filter {
        playlistQuery.isBlank() || it.title.contains(playlistQuery, ignoreCase = true) || it.artist.contains(playlistQuery, ignoreCase = true)
    }
    val communityPlaylistResults = state.communityPlaylistResults
    val youtubeSearchPlaylistResults = state.youtubeSearchPlaylistResults
    val hasPlaylistResults = savedPlaylistResults.isNotEmpty() || youtubePlaylistResults.isNotEmpty() ||
        youtubeSearchPlaylistResults.isNotEmpty() || communityPlaylistResults.isNotEmpty() ||
        state.spotifyPlaylistSearchResults.isNotEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                when (skin.layoutFamily) { 0 -> "Find your frequency"; 1 -> "Search"; 2 -> "Search YouTube Music"; 3 -> "What do you want to hear?"; else -> "Search the sound" },
                color = LocalSunpopPalette.current.ink,
                fontSize = if (skin.layoutFamily == 3) 26.sp else 24.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    if (disclosurePreferences.getBoolean("song_recognition_disclosure_seen", false)) showRecognitionTokenDialog = true
                    else showRecognitionDisclosure = true
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text("Recognize", fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (state.isRecognizingSong || state.recognitionMessage != null || state.recognitionResult != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
                if (state.isRecognizingSong) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
                    Text("Listening and checking with AudD…", color = skin.foreground.copy(alpha = 0.72f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                } else if (state.recognitionResult != null) {
                    val match = requireNotNull(state.recognitionResult)
                    Row(
                        Modifier.fillMaxWidth().clip(primaryCardShape(skin)).background(primaryPanelColor(skin)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${match.title} \u00B7 ${match.artist}", color = skin.foreground, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Identified by AudD", color = accent, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(onClick = vm::playRecognizedSongNow, contentPadding = PaddingValues(horizontal = 5.dp)) {
                                    Text("Play", color = accent, fontSize = 11.sp)
                                }
                                TextButton(onClick = vm::queueRecognizedSongNext, contentPadding = PaddingValues(horizontal = 5.dp)) {
                                    Text("Play next", color = accent, fontSize = 11.sp)
                                }
                                TextButton(onClick = vm::searchRecognizedSong, contentPadding = PaddingValues(horizontal = 5.dp)) {
                                    Text("Find", color = accent, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else {
                    Text(state.recognitionMessage.orEmpty(), color = skin.foreground.copy(alpha = 0.72f), fontSize = 12.sp)
                }
            }
        }
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { vm.onSearchQueryChanged(it) },
            placeholder = { Text("Search songs, artists, playlists...", color = LocalSunpopPalette.current.mutedInk) },
            trailingIcon = {
                if (state.isSearching) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else if (state.searchQuery.isNotBlank()) {
                    IconButton(onClick = { vm.onSearchQueryChanged("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = LocalSunpopPalette.current.ink)
                    }
                } else {
                    Icon(Icons.Default.Search, contentDescription = null, tint = LocalSunpopPalette.current.ink)
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            singleLine = true,
            shape = primaryCardShape(skin),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LocalSunpopPalette.current.ink,
                unfocusedTextColor = LocalSunpopPalette.current.ink,
                focusedBorderColor = accent,
                unfocusedBorderColor = LocalSunpopPalette.current.rimBottom
            )
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                listOf("Songs", "Artists", "Playlists", "Albums", "Spotify"),
                key = { _, title -> "search_result_tab_$title" },
                contentType = { _, _ -> "tab" }
            ) { index, title ->
                val selected = selectedSearchTab == index
                val titleWithCount = when (index) {
                    1 -> if (state.artistSearchResults.isNotEmpty()) "$title (${state.artistSearchResults.size})" else title
                    2 -> if (hasPlaylistResults) "$title (${savedPlaylistResults.size + youtubePlaylistResults.size + youtubeSearchPlaylistResults.size + communityPlaylistResults.size})" else title
                    3 -> if (state.spotifyAlbumSearchResults.isNotEmpty()) "$title (${state.spotifyAlbumSearchResults.size})" else title
                    4 -> if (state.spotifyPlaylistSearchResults.isNotEmpty()) "$title (${state.spotifyPlaylistSearchResults.size})" else title
                    else -> title
                }
                val animatedBgColor = animateColorAsState(
                    targetValue = if (selected) accent else primaryPanelColor(skin),
                    animationSpec = tween(250, 0, LinearEasing)
                )
                val animatedTextColor = animateColorAsState(
                    targetValue = if (selected) Color.Black else skin.foreground,
                    animationSpec = tween(250, 0, LinearEasing)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(animatedBgColor.value)
                        .clickable { selectedSearchTab = index }
                        .padding(horizontal = 15.dp, vertical = 9.dp)
                        .animateContentSize(animationSpec = tween(200, 0, LinearEasing))
                ) {
                    Text(
                        titleWithCount,
                        color = animatedTextColor.value,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (state.searchQuery.isBlank() && state.searchSuggestions.isNotEmpty()) {
            KiloSection("RECENT SEARCHES", accent = accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(state.searchSuggestions.take(8), key = { idx, recent -> "recent_search_${recent}_$idx" }, contentType = { _, _ -> "search_suggestion" }) { _, recent ->
                    FilterChip(selected = false, onClick = { vm.onSearchQueryChanged(recent) }, label = { Text(recent, maxLines = 1) })
                }
            }
        }
        if (state.searchQuery.isBlank() && state.recognitionHistory.isNotEmpty()) {
            KiloSection("RECENTLY RECOGNIZED", accent = accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.recognitionHistory.take(8), key = { "recognition_${it.id}" }, contentType = { "recognition" }) { item ->
                    FilterChip(
                        selected = false,
                        onClick = { vm.onSearchQueryChanged("${item.title} ${item.artist}") },
                        label = { Text("${item.title} \u00B7 ${item.artist}", maxLines = 1) }
                    )
                }
            }
        }
        if (state.searchQuery.isBlank()) {
            KiloSection("TRENDING SEARCHES", accent = accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf("New music", "Night Drive", "Tamil Hits", "Hip-Hop", "Throwback Hits", "Workout Mix"),
                    key = { "trending_search_$it" },
                    contentType = { "search_suggestion" }
                ) { query ->
                    FilterChip(selected = false, onClick = { vm.onSearchQueryChanged(query) }, label = { Text(query) })
                }
            }
        }
        if (state.searchQuery.isBlank()) {
            KiloSection("SEARCH TYPES", accent = accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf("Songs", "Artists", "Albums", "Playlists", "Podcasts", "Languages", "Moods", "Genres"),
                    key = { "search_type_$it" },
                    contentType = { "search_type" }
                ) { type ->
                    FilterChip(
                        selected = false,
                        onClick = { vm.onSearchQueryChanged(listOf(state.searchQuery, type).filter(String::isNotBlank).joinToString(" ")) },
                        label = { Text(type) }
                    )
                }
            }
            KiloSection("ADVANCED FILTERS", accent = accent)
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(
                    SearchEnhancer.quickFilters(),
                    key = { index, filter -> "search_filter_${index}_${filter.label}" },
                    contentType = { _, _ -> "search_filter" }
                ) { _, filter ->
                    val shape = RoundedCornerShape(50)
                    Box(
                        Modifier.clip(shape).background(primaryPanelColor(skin))
                            .border(1.dp, accent.copy(alpha = 0.35f), shape)
                            .clickable {
                                val applied = if (filter.queryTerm.startsWith("(")) {
                                    "${filter.label} songs"
                                } else filter.queryTerm
                                vm.onSearchQueryChanged(applied)
                            }
                            .padding(horizontal = 13.dp, vertical = 8.dp)
                    ) { Text(filter.label, color = skin.foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }

            }
        }

        if (selectedSearchTab == 0) {
            when {
                state.searchQuery.isBlank() -> item {
                    Text(
                        "Search for a song, artist, album, or playlist to see results here.",
                        color = skin.foreground.copy(alpha = 0.62f),
                        fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp)
                    )
                }
                state.isSearching -> item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Searching music…", color = skin.foreground.copy(alpha = 0.72f), fontSize = 13.sp)
                    }
                }
                displayList.isEmpty() -> item {
                    Text(
                        "No results found. Try another search.",
                        color = skin.foreground.copy(alpha = 0.62f),
                        fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp)
                    )
                }
            }
            if (displayList.isNotEmpty()) item { SettingsSectionHeader("SONGS") }
            itemsIndexed(
                displayList,
                key = { index, song -> "search-song-${song.videoId.ifBlank { song.id }}-$index" },
                contentType = { _, _ -> "song" }
            ) { _, song ->
                BitchordSongRowItem(
                    song = song,
                    isCurrent = state.activeSong.id == song.id,
                    onClick = { vm.playSongFromShelf(song, displayList) },
                    vm = vm
                )
            }
        } else if (selectedSearchTab == 1) {
            if (state.searchQuery.isNotBlank() && !state.isSearching && state.artistSearchResults.isEmpty()) {
                item { Text("No artists found for this search.", color = skin.foreground.copy(alpha = 0.62f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) }
            }
            itemsIndexed(state.artistSearchResults, key = { idx, artist -> "artist-tab-${artist.id}_$idx" }, contentType = { _, _ -> "artist" }) { _, artist ->
                ArtistSearchRow(artist, artist.name in state.listenerProfile.followedArtists, { vm.toggleFollowedArtist(artist.name) }) { vm.openArtist(artist) }
            }
        } else if (selectedSearchTab == 2) {
            if (!state.isSearching && !state.isSearchingYouTubePlaylists && !hasPlaylistResults) {
                item {
                    val emptyMessage = if (playlistQuery.isBlank()) {
                        "Your saved and YouTube Music playlists will appear here."
                    } else {
                        "No playlists found. Try another search."
                    }
                    Text(emptyMessage, color = skin.foreground.copy(alpha = 0.62f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp))
                }
            }
            if (state.isSearchingYouTubePlaylists && !hasPlaylistResults) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Searching YouTube playlists…", color = skin.foreground.copy(alpha = 0.72f), fontSize = 13.sp)
                    }
                }
            }
            if (savedPlaylistResults.isNotEmpty()) {
                item { SettingsSectionHeader("KILO PLAYLISTS") }
                items(savedPlaylistResults, key = { "kilo-search-playlist-${it.id}" }, contentType = { "playlist" }) { playlist ->
                    SavedPlaylistSearchRow(
                        playlist = playlist,
                        onClick = { vm.openSavedPlaylistDetail(playlist) },
                        onPlay = {
                            playlist.songs.firstOrNull()?.let { vm.playSongFromShelf(it, playlist.songs, "phone_playlist") }
                        }
                    )
                }
            }
            if (youtubePlaylistResults.isNotEmpty()) {
                item { SettingsSectionHeader("YOUR YOUTUBE MUSIC PLAYLISTS") }
                items(youtubePlaylistResults, key = { "youtube-search-playlist-${it.playlistId}" }, contentType = { "playlist" }) { playlist ->
                    CommunityPlaylistSearchRow(
                        playlist = playlist,
                        vm = vm,
                        subtitleLabel = "Your YouTube Music playlist",
                        onPlay = { vm.playSongFromShelf(playlist, state.youtubeMusicPlaylists, "phone_playlist") },
                        onClick = { vm.openYoutubeMusicPlaylistDetail(playlist) }
                    )
                }
            }
            if (youtubeSearchPlaylistResults.isNotEmpty()) {
                item { SettingsSectionHeader("YOUTUBE PLAYLISTS") }
                items(youtubeSearchPlaylistResults, key = { "youtube-public-playlist-${it.playlistId}" }, contentType = { "playlist" }) { playlist ->
                    val isSaved = state.savedPlaylists.any { it.id == "official-${playlist.playlistId}" }
                    CommunityPlaylistSearchRow(
                        playlist = playlist,
                        vm = vm,
                        subtitleLabel = "${playlist.artist} \u00B7 YouTube playlist",
                        isSavedToLibrary = isSaved,
                        onSaveToLibrary = { vm.saveOfficialPlaylist(playlist) },
                        onPlay = { vm.playSongFromShelf(playlist, listOf(playlist), "phone_youtube_playlist_search") },
                        onClick = { vm.openYoutubeMusicPlaylistDetail(playlist) }
                    )
                }
            }
            if (communityPlaylistResults.isNotEmpty()) {
                item { SettingsSectionHeader("COMMUNITY PLAYLISTS") }
                itemsIndexed(communityPlaylistResults, key = { _, playlist -> "community-playlist-${playlist.id}" }, contentType = { _, _ -> "playlist" }) { _, playlist ->
                    val isSaved = state.savedPlaylists.any { it.id == "official-${playlist.playlistId}" }
                    CommunityPlaylistSearchRow(
                        playlist = playlist,
                        vm = vm,
                        isSavedToLibrary = isSaved,
                        onSaveToLibrary = { vm.saveOfficialPlaylist(playlist) },
                        onPlay = { vm.playSongFromShelf(playlist, listOf(playlist), "phone_playlist_search") },
                        onClick = { vm.openYoutubeMusicPlaylistDetail(playlist) }
                    )
                }
            }
            // Spotify Playlists in All tab
            if (state.spotifyPlaylistSearchResults.isNotEmpty()) {
                item { SettingsSectionHeader("SPOTIFY PLAYLISTS") }
                itemsIndexed(
                    state.spotifyPlaylistSearchResults,
                    key = { _, playlist -> "spotify-search-playlist-${playlist.id}" },
                    contentType = { _, _ -> "playlist" }
                ) { _, playlist ->
                    SpotifyPlaylistRow(playlist, vm, skin)
                }
            }
        } else if (selectedSearchTab == 3) {
            // Spotify Albums tab
            if (state.searchQuery.isNotBlank() && !state.isSearching && state.spotifyAlbumSearchResults.isEmpty()) {
                item { Text("No Spotify albums found for this search.", color = skin.foreground.copy(alpha = 0.62f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) }
            }
            if (state.isSearching && state.spotifyAlbumSearchResults.isEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Searching Spotify albums…", color = skin.foreground.copy(alpha = 0.72f), fontSize = 13.sp)
                    }
                }
            }
            if (state.spotifyAlbumSearchResults.isNotEmpty()) {
                item { SettingsSectionHeader("SPOTIFY ALBUMS") }
                itemsIndexed(
                    state.spotifyAlbumSearchResults,
                    key = { _, album -> "spotify-album-${album.id}" },
                    contentType = { _, _ -> "album" }
                ) { _, album ->
                    val albumItem = album.toSongItemClean()
                    BitchordSongRowItem(
                        song = albumItem,
                        isCurrent = false,
                        onClick = { vm.openSpotifyAlbum(album) },
                        vm = vm
                    )
                }
            }
        } else if (selectedSearchTab == 4) {
            // Spotify Playlists tab
            if (state.searchQuery.isNotBlank() && !state.isSearching && !state.isSearchingSpotifyPlaylists && state.spotifyPlaylistSearchResults.isEmpty()) {
                item {
                    val msg = if (!state.spotifyLoggedIn) {
                        "Connect Spotify in You → Sources to search Spotify playlists."
                    } else {
                        "No Spotify playlists found for this search."
                    }
                    Text(msg, color = LocalSunpopPalette.current.mutedInk, modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp))
                }
            }
            if ((state.isSearching || state.isSearchingSpotifyPlaylists) && state.spotifyPlaylistSearchResults.isEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Searching Spotify playlists…", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
                    }
                }
            }
            if (state.spotifyPlaylistSearchResults.isNotEmpty()) {
                item { SettingsSectionHeader("SPOTIFY PLAYLISTS") }
                itemsIndexed(
                    state.spotifyPlaylistSearchResults,
                    key = { _, playlist -> "spotify-playlist-${playlist.id}" },
                    contentType = { _, _ -> "playlist" }
                ) { _, playlist ->
                    val playlistItem = playlist.toSongItemClean()
                    BitchordSongRowItem(
                        song = playlistItem,
                        isCurrent = false,
                        onClick = { vm.openSpotifyPlaylist(playlist) },
                        vm = vm
                    )
                }
            }
        }

    }

    if (showRecognitionDisclosure) {
        AlertDialog(
            onDismissRequest = { showRecognitionDisclosure = false },
            title = { Text("Song recognition", fontWeight = FontWeight.Bold) },
            text = {
                Text("When you choose Recognize, KILO records about five seconds from your microphone and sends that sample to AudD to identify the music. KILO asks for microphone access only when you start recognition.")
            },
            confirmButton = {
                TextButton(onClick = {
                    disclosurePreferences.edit().putBoolean("song_recognition_disclosure_seen", true).apply()
                    showRecognitionDisclosure = false
                    showRecognitionTokenDialog = true
                }) { Text("Continue", color = accent) }
            },
            dismissButton = { TextButton(onClick = { showRecognitionDisclosure = false }) { Text("Not now") } },
            containerColor = LocalSunpopPalette.current.elevated,
            titleContentColor = skin.foreground,
            textContentColor = skin.foreground.copy(alpha = 0.82f)
        )
    }

    if (showRecognitionTokenDialog) {
        AlertDialog(
            onDismissRequest = { showRecognitionTokenDialog = false },
            title = { Text("Recognize a song", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter your AudD API token. KILO saves it encrypted on this device.", color = skin.foreground.copy(alpha = 0.74f), fontSize = 13.sp)
                    OutlinedTextField(
                        value = recognitionToken,
                        onValueChange = { recognitionToken = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("AudD API token") },
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (state.recognitionMessage != null && !state.isRecognizingSong) {
                        Text(state.recognitionMessage.orEmpty(), color = skin.foreground.copy(alpha = 0.68f), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = recognitionToken.isNotBlank() && !state.isRecognizingSong,
                    onClick = {
                        if (!vm.saveRecognitionToken(recognitionToken)) {
                            Toast.makeText(context, "Could not securely save that token.", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        showRecognitionTokenDialog = false
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            vm.recognizeSong()
                        } else {
                            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                ) { Text(if (state.isRecognizingSong) "Listening…" else "Recognize", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showRecognitionTokenDialog = false }) { Text("Cancel") }
            },
            containerColor = LocalSunpopPalette.current.elevated,
            titleContentColor = skin.foreground,
            textContentColor = skin.foreground.copy(alpha = 0.82f)
        )
    }
}

@Composable
private fun ArtistSearchRow(artist: ArtistItem, following: Boolean, onFollow: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(LocalSunpopPalette.current.glassFill).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = artist.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(54.dp).clip(CircleShape)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(artist.name, color = LocalSunpopPalette.current.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist.subtitle.ifBlank { "Artist" }, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "Open artist", tint = LocalSunpopPalette.current.mutedInk)
        }
        Box(
            Modifier.clip(RoundedCornerShape(12.dp)).background(if (following) Color.White.copy(alpha = 0.08f) else Color(0xFFB783FF).copy(alpha = 0.2f))
                .border(1.dp, if (following) Color.White.copy(alpha = 0.12f) else Color(0xFFB783FF).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .clickable(onClick = onFollow).padding(horizontal = 13.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(if (following) "Following" else "Follow", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }
    }
}

@Composable
fun ArtistDetailScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val artist = state.activeArtist
    val accent = state.activeSkin.highlight
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::handleSystemBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink) }
            Column(Modifier.weight(1f)) {
                Text("ARTIST", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text(artist?.name ?: "Artist", color = LocalSunpopPalette.current.ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (state.isSearching) CircularProgressIndicator(color = accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        }
        if (artist == null) return@Column
        LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(model = artist.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(82.dp).clip(CircleShape))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(artist.name, color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(artist.subtitle.ifBlank { "Albums and songs" }, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (state.artistAlbums.isNotEmpty()) {
                item { SettingsSectionHeader("ALBUMS & SINGLES") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(state.artistAlbums, key = { idx, album -> "${album.albumBrowseId}_$idx" }, contentType = { _, _ -> "album" }) { _, album ->
                            Column(Modifier.width(132.dp).clickable { vm.openArtistAlbum(album) }) {
                                AsyncImage(model = album.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(132.dp).clip(RoundedCornerShape(14.dp)))
                                Spacer(Modifier.height(6.dp))
                                Text(album.title, color = LocalSunpopPalette.current.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(album.artist, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.selectedArtistAlbumTitle ?: "Songs", color = LocalSunpopPalette.current.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (state.selectedArtistAlbumTitle != null) TextButton(onClick = vm::showAllArtistSongs) { Text("All songs", color = accent) }
                }
            }
            itemsIndexed(state.artistSongs, key = { index, song -> "artist_song_${song.videoId.ifBlank { song.id }}_$index" }, contentType = { _, _ -> "song" }) { _, song ->
                BitchordSongRowItem(song, state.activeSong.id == song.id, onClick = { vm.playSongFromShelf(song, state.artistSongs) }, vm = vm)
            }
            if (!state.isSearching && state.artistAlbums.isEmpty() && state.artistSongs.isEmpty()) {
                item { Text("No artist catalog was returned. Try again or check your connection.", color = LocalSunpopPalette.current.mutedInk, modifier = Modifier.padding(20.dp)) }
            }
        }
    }
}

@Composable
private fun PlaylistDetailScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val playlist = state.selectedPlaylistDetail
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    var playlistFilterQuery by remember(playlist?.id) { mutableStateOf("") }
    var showEditPlaylistDialog by remember(playlist?.id) { mutableStateOf(false) }
    var editName by remember(playlist?.id, playlist?.name) { mutableStateOf(playlist?.name.orEmpty()) }
    var editDesc by remember(playlist?.id, playlist?.description) { mutableStateOf(playlist?.description.orEmpty()) }
    var editMode by remember(playlist?.id) { mutableStateOf(false) }
    val allSongs = playlist?.songs.orEmpty()
    val displayedSongs = remember(allSongs, playlistFilterQuery) {
        val q = playlistFilterQuery.trim()
        if (q.isBlank()) allSongs
        else allSongs.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
    }
    val playableTracks = allSongs.filter { it.videoId.isNotBlank() || it.isDownloaded }
    val actionsEnabled = playlist != null && playableTracks.isNotEmpty() && !state.isLoadingPlaylistDetail
    val isEditableLocal = playlist != null && playlist.source != "youtube_music"

    if (showEditPlaylistDialog && playlist != null) {
        AlertDialog(
            onDismissRequest = { showEditPlaylistDialog = false },
            containerColor = LocalSunpopPalette.current.elevated,
            title = { Text("Edit Playlist", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editDesc,
                        onValueChange = { editDesc = it },
                        label = { Text("Description (optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.updatePlaylistDetails(playlist.id, editName, editDesc, playlist.coverUrl)
                        showEditPlaylistDialog = false
                    },
                    enabled = editName.isNotBlank()
                ) {
                    Text("Save", color = accent, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditPlaylistDialog = false }) {
                    Text("Cancel", color = LocalSunpopPalette.current.mutedInk)
                }
            }
        )
    }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(LocalSunpopPalette.current.spec.canvasStops))) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = vm::handleSystemBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink)
            }
            Column(Modifier.weight(1f)) {
                Text("PLAYLIST", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text(
                    playlist?.name ?: "Playlist",
                    color = LocalSunpopPalette.current.ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isEditableLocal) {
                IconButton(onClick = { editName = playlist!!.name; editDesc = playlist.description; showEditPlaylistDialog = true }) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit playlist", tint = LocalSunpopPalette.current.ink)
                }
                IconButton(onClick = { editMode = !editMode }) {
                    Icon(
                        if (editMode) Icons.Default.Check else Icons.Default.Delete,
                        contentDescription = if (editMode) "Done editing" else "Remove songs",
                        tint = if (editMode) accent else LocalSunpopPalette.current.mutedInk
                    )
                }
            }
            if (state.isLoadingPlaylistDetail) {
                CircularProgressIndicator(color = accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }

        if (playlist == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Choose a playlist to view its songs.", color = LocalSunpopPalette.current.mutedInk)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = "playlist_detail_header_${playlist.id}") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(112.dp).clip(RoundedCornerShape(18.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (playlist.coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = playlist.coverUrl,
                                contentDescription = "${playlist.name} artwork",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.QueueMusic, contentDescription = null, tint = accent, modifier = Modifier.size(38.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(playlist.name, color = LocalSunpopPalette.current.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                state.isLoadingPlaylistDetail -> "Loading songs..."
                                playlist.source == "youtube_music" -> "${playlist.songs.size} songs \u00B7 YouTube Music"
                                else -> "${playlist.songs.size} songs \u00B7 KILO playlist"
                            },
                            color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp
                        )
                        if (playlist.description.isNotBlank() && playlist.source != "youtube_music") {
                            Text(playlist.description, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item(key = "playlist_detail_primary_actions_${playlist.id}") {
                Button(
                    onClick = vm::playSelectedPlaylistDetail,
                    enabled = actionsEnabled,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(7.dp))
                    Text("Play all", fontWeight = FontWeight.Bold)
                }
            }
            item(key = "playlist_detail_secondary_actions_${playlist.id}") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = vm::likeSelectedPlaylistDetail,
                        enabled = actionsEnabled,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Outlined.FavoriteBorder, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Like tracks", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = vm::smartShuffleSelectedPlaylistDetail,
                        enabled = actionsEnabled,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Smart Shuffle", maxLines = 1)
                    }
                }
            }
            item(key = "playlist_detail_upscale_auto_${playlist.id}") {
                val plUpscaleState by vm.playlistUpscaleState.collectAsState()
                val activePlUp = plUpscaleState as? MainViewModel.PlaylistUpscaleState.Upscaling
                var showBatchInstallDialog by remember { mutableStateOf(false) }
                val remainingCount = remember(playableTracks, activePlUp) {
                    playableTracks.count { !vm.isSongAlreadyUpscaledFlac(it) }
                }
                if (activePlUp != null && activePlUp.playlistName == playlist.name) {
                    val plFrac = (activePlUp.percent.coerceIn(0, 100)) / 100f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(LocalSunpopPalette.current.elevated)
                            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Preloading FLAC (${activePlUp.currentIndex}/${activePlUp.totalCount}) \u00B7 ${activePlUp.currentTitle}",
                                color = Color(0xFFF1F5FA),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (activePlUp.estimatedRemainingSeconds > 0) "~${activePlUp.estimatedRemainingSeconds}s" else "${activePlUp.percent}%",
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFFFF5252).copy(alpha = 0.22f))
                                        .border(1.dp, Color(0xFFFF8A80).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                        .clickable { vm.cancelPlaylistUpscale() }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Cancel", color = Color(0xFFFF8A80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { plFrac },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                            color = accent,
                            trackColor = LocalSunpopPalette.current.mutedInk.copy(alpha = 0.22f)
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            if (vm.isUpscalerModuleInitialized()) {
                                vm.upscalePlaylistForAndroidAuto(playlist.name, playableTracks)
                            } else {
                                showBatchInstallDialog = true
                            }
                        },
                        enabled = actionsEnabled && activePlUp == null,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = accent)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            if (remainingCount == 0 && playableTracks.isNotEmpty()) {
                                "Android Auto Ready \u00B7 All 24-bit FLAC"
                            } else {
                                "Upscale Playlist for Android Auto ($remainingCount left)"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val unmatchedCount = remember(playableTracks) {
                    playableTracks.count { it.videoId.startsWith("spotify_saved_") || it.id.startsWith("spotify_saved_") }
                }
                if (unmatchedCount > 0) {
                    TextButton(
                        onClick = { vm.retryUnmatchedInPlaylist(playlist.id) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                    ) {
                        Text(
                            "Retry Unmatched ($unmatchedCount)",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                if (showBatchInstallDialog) {
                    AlertDialog(
                        onDismissRequest = { showBatchInstallDialog = false },
                        containerColor = LocalSunpopPalette.current.elevated,
                        shape = RoundedCornerShape(24.dp),
                        title = {
                            Text(
                                "Enable 24-bit/96kHz Upscaler?",
                                color = Color(0xFFF1F5FA),
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                        },
                        text = {
                            Text(
                                "This will initialize KILO's local C++20 FatLlama 24-bit/96kHz upscaler and preload ${remainingCount} track(s) as offline 24-bit FLAC for instant playback on Android Auto.",
                                color = Color(0xFF8E9FB5),
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showBatchInstallDialog = false
                                    vm.upscalePlaylistForAndroidAuto(playlist.name, playableTracks)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = Color(0xFF080E18)
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Install & Preload", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showBatchInstallDialog = false }) {
                                Text("Cancel", color = Color(0xFF8E9FB5))
                            }
                        }
                    )
                }
            }
            if (playlist.source == "youtube_music") {
                item(key = "playlist_detail_save_${playlist.id}") {
                    FilledTonalButton(
                        onClick = vm::saveSelectedPlaylistDetailToLibrary,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.PlaylistAdd, contentDescription = null)
                        Spacer(Modifier.width(7.dp))
                        Text("Save to Library", maxLines = 1)
                    }
                }
            } else {
                item(key = "playlist_detail_autoplay_${playlist.id}") {
                    FilledTonalButton(
                        onClick = { vm.addPlaylistToAutoplay(playlist.id) },
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.PlaylistAdd, contentDescription = null)
                        Spacer(Modifier.width(7.dp))
                        Text("Add to Autoplay", maxLines = 1)
                    }
                }
            }
            if (state.isLoadingPlaylistDetail) {
                item(key = "playlist_detail_loading_${playlist.id}") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 26.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                    }
                }
            } else if (playlist.songs.isEmpty()) {
                item(key = "playlist_detail_empty_${playlist.id}") {
                    Text(
                        if (playlist.source == "youtube_music") "Couldn't load songs for this playlist. Try opening it again." else "This playlist is empty. Add songs from Search or Browse.",
                        color = LocalSunpopPalette.current.mutedInk,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp)
                    )
                }
            } else {
                item(key = "playlist_detail_songs_heading_${playlist.id}") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(
                            "Songs (${displayedSongs.size})",
                            color = LocalSunpopPalette.current.ink,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                        if (allSongs.size > 15) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = playlistFilterQuery,
                                onValueChange = { playlistFilterQuery = it },
                                placeholder = { Text("Filter songs in playlist\u2026", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    }
                }
                itemsIndexed(
                    displayedSongs,
                    key = { index, song -> "playlist_detail_${playlist.id}_${song.videoId.ifBlank { song.id }}_$index" },
                    contentType = { _, _ -> "song" }
                ) { _, song ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.weight(1f)) {
                            BitchordSongRowItem(
                                song,
                                state.activeSong.id == song.id,
                                onClick = { vm.playSongFromShelf(song, displayedSongs, "phone_playlist_detail") },
                                vm = vm
                            )
                        }
                        if (editMode && isEditableLocal) {
                            IconButton(
                                onClick = { vm.removeSongFromPlaylist(playlist.id, song.id.ifBlank { song.videoId }) }
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Remove from playlist",
                                    tint = Color(0xFFD32F2F)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistCoverArtwork(
    playlist: SavedPlaylist,
    accent: Color,
    modifier: Modifier = Modifier
) {
    if (playlist.coverUrl.isNotBlank()) {
        AsyncImage(model = playlist.coverUrl, contentDescription = playlist.name, contentScale = ContentScale.Crop, modifier = modifier)
        return
    }
    val covers = remember(playlist.songs) {
        playlist.songs.map { it.coverUrl }.filter { it.isNotBlank() }.distinct().take(4)
    }
    if (covers.size >= 4) {
        Column(modifier = modifier) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                AsyncImage(model = covers[0], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                AsyncImage(model = covers[1], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                AsyncImage(model = covers[2], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                AsyncImage(model = covers[3], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
    } else if (covers.isNotEmpty()) {
        AsyncImage(model = covers.first(), contentDescription = playlist.name, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Icon(Icons.Default.QueueMusic, contentDescription = null, tint = accent.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun SavedPlaylistSearchRow(
    playlist: SavedPlaylist,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    KiloPlaylistCard(
        title = playlist.name,
        subtitle = "${playlist.songs.size} songs \u00B7 KILO playlist",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        artworkSize = 64.dp,
        onClick = onClick,
        trailingContent = {
            IconButton(onClick = onPlay) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play playlist", tint = LocalSunpopPalette.current.ink)
            }
        }
    ) {
        PlaylistCoverArtwork(playlist = playlist, accent = Color.White, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun SpotifyPlaylistRow(
    playlist: SpotifyPlaylistSummary,
    vm: MainViewModel,
    skin: SkinTheme
) {
    val accent = SpotifyColors.GREEN
    val state by vm.state.collectAsState()
    val isThisExpanded = state.expandedSpotifyPlaylist?.id == playlist.id
    val isLoading = state.isLoadingSpotifyPlaylistTracks
    val tracks = state.expandedSpotifyPlaylist?.tracks ?: emptyList()

    Column(Modifier.fillMaxWidth()) {
        KiloPlaylistCard(
            title = playlist.name,
            subtitle = "${playlist.trackCount} songs \u00B7 Spotify",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            artworkSize = 64.dp,
            onClick = { vm.expandSpotifyPlaylist(playlist) },
            trailingContent = {
                IconButton(onClick = { vm.expandSpotifyPlaylist(playlist) }) {
                    Icon(if (isThisExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isThisExpanded) "Collapse" else "Expand",
                        tint = accent)
                }
                IconButton(onClick = { tracks.firstOrNull()?.let { vm.playSongFromShelf(it, tracks, "phone_playlist") } }) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play playlist", tint = LocalSunpopPalette.current.ink)
                }
            }
        ) {
            if (!playlist.coverUrl.isNullOrBlank()) {
                AsyncImage(model = playlist.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Default.QueueMusic, contentDescription = null, tint = accent.copy(alpha = 0.78f), modifier = Modifier.align(Alignment.Center))
            }
        }

        // Expanded tracks
        if (isThisExpanded) {
            AnimatedVisibility(visible = true, enter = expandVertically(), exit = shrinkVertically()) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    if (isLoading) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Loading tracks...", color = skin.mutedForeground, fontSize = 13.sp)
                        }
                    } else if (tracks.isNotEmpty()) {
                        Text("${tracks.size} tracks", color = skin.mutedForeground, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(0.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(tracks, key = { index, song -> "spotify_playlist_track_${playlist.id}_${song.videoId.ifBlank { song.id }}_$index" }) { index, song ->
                                BitchordSongRowItem(
                                    song = song,
                                    isCurrent = state.activeSong.id == song.id,
                                    onClick = { vm.playSongFromShelf(song, tracks, "phone_playlist") },
                                    vm = vm,
                                    playlistContextId = playlist.id,
                                    playlistIndex = index,
                                    playlistSize = tracks.size
                                )
                            }
                        }
                    } else {
                        Text("No tracks found", color = skin.mutedForeground, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyArtistRow(
    artist: SpotifyFollowedArtist,
    vm: MainViewModel,
    skin: SkinTheme
) {
    val accent = SpotifyColors.GREEN
    val spotifyArtist = artist.artist

    KiloPlaylistCard(
        title = spotifyArtist.name,
        subtitle = "Spotify Artist",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        artworkSize = 64.dp,
        onClick = {
            // Open artist detail - search for artist on Spotify
            vm.onSearchQueryChanged("artist:${spotifyArtist.name}")
            vm.setScreen(ScreenNav.SEARCH)
        },
        trailingContent = {
            HybridSourceBadge(badgeSize = 16)
        }
    ) {
        if (spotifyArtist.uri.isNotBlank()) {
            val imageUrl = "https://i.scdn.co/image/${spotifyArtist.uri.removePrefix("spotify:artist:")}"
            AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Default.Person, contentDescription = null, tint = accent.copy(alpha = 0.78f), modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun SpotifyAlbumRow(
    album: SpotifySavedAlbum,
    vm: MainViewModel,
    skin: SkinTheme
) {
    val accent = SpotifyColors.GREEN
    val spotifyAlbum = album.album

    KiloPlaylistCard(
        title = spotifyAlbum.name,
        subtitle = album.artists.map { it.name }.joinToString(", ") + " \u00B7 Spotify Album",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        artworkSize = 64.dp,
        onClick = {
            // Open album detail
            vm.onSearchQueryChanged("album:${spotifyAlbum.name}")
            vm.setScreen(ScreenNav.SEARCH)
        },
        trailingContent = {
            HybridSourceBadge(badgeSize = 16)
        }
    ) {
        if (spotifyAlbum.uri.isNotBlank()) {
            val imageUrl = "https://i.scdn.co/image/${spotifyAlbum.uri.removePrefix("spotify:album:")}"
            AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Default.Album, contentDescription = null, tint = accent.copy(alpha = 0.78f), modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun CommunityPlaylistSearchRow(
    playlist: SongItemClean,
    vm: MainViewModel,
    subtitleLabel: String? = null,
    isSavedToLibrary: Boolean = false,
    onSaveToLibrary: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var menuExpanded by remember(playlist.id) { mutableStateOf(false) }
    KiloPlaylistCard(
        title = playlist.title,
        subtitle = playlist.artist.ifBlank { subtitleLabel ?: "Community playlist" },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        artworkSize = 64.dp,
        onClick = onClick,
        trailingContent = {
            IconButton(onClick = { (onPlay ?: onClick)() }) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play playlist", tint = LocalSunpopPalette.current.ink)
            }
            if (onSaveToLibrary != null) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Playlist options", tint = LocalSunpopPalette.current.mutedInk)
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Play playlist") },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                            onClick = { menuExpanded = false; (onPlay ?: onClick)() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isSavedToLibrary) "Saved to KILO Library" else "Save to KILO Library") },
                            leadingIcon = {
                                Icon(
                                    if (isSavedToLibrary) Icons.Default.Check else Icons.Outlined.PlaylistAdd,
                                    contentDescription = null
                                )
                            },
                            enabled = !isSavedToLibrary && playlist.playlistId.isNotBlank(),
                            onClick = { menuExpanded = false; onSaveToLibrary() }
                        )
                        DropdownMenuItem(
                            text = { Text("Download all tracks") },
                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                            enabled = playlist.playlistId.isNotBlank(),
                            onClick = {
                                menuExpanded = false
                                vm.applySearchedPlaylistBulkAction(playlist, SearchedPlaylistBulkAction.DOWNLOAD_ALL)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Like all tracks") },
                            leadingIcon = { Icon(Icons.Outlined.FavoriteBorder, contentDescription = null) },
                            enabled = playlist.playlistId.isNotBlank(),
                            onClick = {
                                menuExpanded = false
                                vm.applySearchedPlaylistBulkAction(playlist, SearchedPlaylistBulkAction.LIKE_ALL)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Don't recommend all tracks") },
                            leadingIcon = { Icon(Icons.Outlined.ThumbDown, contentDescription = null) },
                            enabled = playlist.playlistId.isNotBlank(),
                            onClick = {
                                menuExpanded = false
                                vm.applySearchedPlaylistBulkAction(playlist, SearchedPlaylistBulkAction.DONT_RECOMMEND_ALL)
                            }
                        )
                    }
                }
            }
        }
    ) {
        AsyncImage(model = playlist.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun LibraryScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val skin = state.activeSkin
    val accent = LocalSunpopPalette.current.ctaFill
    val favorites = Favorites.songs()
    val followedArtists = state.listenerProfile.followedArtists
        .map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }
    val artistArtworkSongs = (favorites + state.savedPlaylists.flatMap { it.songs })
        .distinctBy { it.id }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var newPlaylistDescription by remember { mutableStateOf("") }
    var newPlaylistCover by remember { mutableStateOf("") }
    var editingPlaylist by remember { mutableStateOf<SavedPlaylist?>(null) }
    var editPlaylistName by remember { mutableStateOf("") }
    var editPlaylistDescription by remember { mutableStateOf("") }
    var editPlaylistCover by remember { mutableStateOf("") }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedSongKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var multiSelectPlaylistId by remember { mutableStateOf<String?>(null) }
    var showBatchPlaylistPicker by remember { mutableStateOf(false) }
    var showNeedsLookDialog by remember { mutableStateOf(false) }
    var showSpotifyImportSheet by remember { mutableStateOf(false) }
    var libraryFilter by remember { mutableStateOf("") }
    val recordedSongs by vm.karaokeRecordings.collectAsState()
    LaunchedEffect(state.downloadDirectoryUri) {
        vm.refreshKaraokeRecordings()
    }
    val lastImportedPlaylistId by vm.lastImportedSpotifyPlaylistId.collectAsState()
    val libraryZipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importSpotifyDataZip)
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                com.example.kilo.ui.sunpop.SunpopSpinningGlyph(size = 24.dp)
                Text(when (skin.layoutFamily) { 0 -> "Crate & Shelf"; 1 -> "Your Library"; 2 -> "Library"; 3 -> "Collection"; else -> "Library" }, color = LocalSunpopPalette.current.ink, fontSize = 27.sp, fontWeight = FontWeight.Black)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showSpotifyImportSheet = true }) {
                    Icon(Icons.Default.UploadFile, contentDescription = "Import from Spotify", tint = SpotifyColors.GREEN)
                }
                if (state.libraryTab == 1 || state.libraryTab == 3) {
                    TextButton(onClick = {
                        multiSelectMode = !multiSelectMode
                        if (!multiSelectMode) {
                            selectedSongKeys = emptySet()
                            multiSelectPlaylistId = null
                        }
                    }) {
                        Text(if (multiSelectMode) "Done" else "Select", color = accent, fontWeight = FontWeight.Bold)
                    }
                }
                if (state.libraryTab == 3) {
                    IconButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Create playlist", tint = accent)
                    }
                }
            }
        }
        if (state.spotifySyncProgress.isSyncing) {
            val sp = state.spotifySyncProgress
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(LocalSunpopPalette.current.glassFill)
                        .border(1.dp, SpotifyColors.GREEN.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = SpotifyColors.GREEN, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Syncing Spotify \u00B7 ${sp.matchedCount} / ${sp.totalCount.coerceAtLeast(1)} songs",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                // Linear progress bar showing actual progress
                LinearProgressIndicator(
                    progress = sp.progress.coerceIn(0f, 1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(4.dp),
                    color = SpotifyColors.GREEN,
                    trackColor = SpotifyColors.GREEN.copy(alpha = 0.2f)
                )
            }
        }
        if (state.spotifyNeedsLookItems.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .clickable { showNeedsLookDialog = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Needs a Look (${state.spotifyNeedsLookItems.size} tracks)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text("Tap to pick the best YouTube Music match", color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = accent)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        val hasSpotifyLibrary = state.spotifyLoggedIn && (state.spotifyLibrary?.likedSongs?.isNotEmpty() == true
            || state.spotifyLibrary?.playlists?.isNotEmpty() == true
            || state.spotifyLibrary?.albums?.isNotEmpty() == true
            || state.spotifyLibrary?.artists?.isNotEmpty() == true)

        val spotifyLikedCount = state.spotifyLibrary?.likedSongs?.size ?: 0
        val spotifyPlaylistCount = state.spotifyLibrary?.playlists?.size ?: 0
        val spotifyAlbumCount = state.spotifyLibrary?.albums?.size ?: 0
        val spotifyArtistCount = state.spotifyLibrary?.artists?.size ?: 0

        val libTabs = buildList {
            add(0 to "All")
            add(1 to "Liked (${favorites.size + spotifyLikedCount})")
            add(3 to "Playlists (${state.savedPlaylists.size + state.youtubeMusicPlaylists.size + spotifyPlaylistCount})")
            add(9 to "Spotify")
            add(4 to "Downloads (${state.downloadedSongs.size})")
            add(5 to "Artists (${followedArtists.size + spotifyArtistCount})")
            if (spotifyAlbumCount > 0) {
                add(7 to "Albums ($spotifyAlbumCount)")
            }
            add(8 to "Local")
            add(10 to "My Recorded Songs (${recordedSongs.size})")
        }
        val activeLibraryTab = state.libraryTab.takeIf { it in libTabs.map { it.first } } ?: 0
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(libTabs, key = { "library_tab_${it.second}" }, contentType = { "tab" }) { (tabIndex, tabName) ->
                val active = activeLibraryTab == tabIndex
                val p = LocalSunpopPalette.current
                val tabTint = when (tabIndex) {
                    0 -> p.ctaFill
                    1 -> Color(0xFFFF4D94) // Berry Liked
                    3 -> Color(0xFF7B4DFF) // Electric Violet Playlists
                    7, 9 -> SpotifyColors.GREEN
                    4 -> Color(0xFF00B4D8) // Sky Downloads
                    5 -> Color(0xFFFF9F1C) // Mango Artists
                    8 -> Color(0xFF3A86FF) // Cobalt Local
                    else -> Color(0xFF00C48C)
                }
                val chipShape = RoundedCornerShape(999.dp)
                val onTint = if (tabTint.luminance() > 0.55f) Color(0xFF151B33) else Color.White
                Box(
                    modifier = Modifier
                        .then(
                            if (active) Modifier
                                .shadow(6.dp, chipShape, ambientColor = tabTint.copy(alpha = 0.5f), spotColor = tabTint.copy(alpha = 0.5f))
                                .clip(chipShape)
                                .background(tabTint)
                                .border(1.2.dp, Color.White.copy(alpha = 0.55f), chipShape)
                            else Modifier
                                .clip(chipShape)
                                .background(p.glassFill)
                                .border(1.dp, p.rimBottom, chipShape)
                        )
                        .clickable { vm.setLibraryTab(tabIndex) }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .animateContentSize(animationSpec = tween(200, 0, LinearEasing))
                ) {
                    Text(
                        tabName,
                        color = if (active) onTint else p.ink,
                        fontWeight = if (active) FontWeight.Black else FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = libraryFilter,
            onValueChange = { libraryFilter = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            singleLine = true,
            placeholder = { Text("Filter your library…", color = skin.mutedForeground, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = skin.mutedForeground, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (libraryFilter.isNotBlank()) {
                    IconButton(onClick = { libraryFilter = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear filter", tint = skin.mutedForeground, modifier = Modifier.size(18.dp))
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = skin.foreground,
                unfocusedTextColor = skin.foreground,
                focusedBorderColor = accent.copy(alpha = 0.7f),
                unfocusedBorderColor = LocalSunpopPalette.current.rimBottom,
                cursorColor = accent
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        val filterQuery = libraryFilter.trim().lowercase(Locale.ROOT)

        val displayedSongs = if (activeLibraryTab == 1) {
            val spotifyLiked = state.spotifyLibrary?.likedSongs?.map { it.toSongItemClean() } ?: emptyList()
            (favorites + spotifyLiked).filter {
                filterQuery.isEmpty() || it.title.lowercase(Locale.ROOT).contains(filterQuery) || it.artist.lowercase(Locale.ROOT).contains(filterQuery)
            }
        } else emptyList()

        val displayedArtists = if (activeLibraryTab == 5) {
            val spotifyArtists = state.spotifyLibrary?.artists?.map { it.toSongItemClean() } ?: emptyList()
            (followedArtists + spotifyArtists).filter { artist ->
                val name = when (artist) {
                    is String -> artist
                    is SongItemClean -> artist.title
                    else -> artist.toString()
                }
                filterQuery.isEmpty() || name.lowercase(Locale.ROOT).contains(filterQuery)
            }
        } else emptyList()

        val displayedAlbums = if (activeLibraryTab == 7) {
            (state.spotifyLibrary?.albums?.map { it.toSongItemClean() } ?: emptyList()).filter {
                filterQuery.isEmpty() || it.title.lowercase(Locale.ROOT).contains(filterQuery) || it.artist.lowercase(Locale.ROOT).contains(filterQuery)
            }
        } else emptyList()

        when (activeLibraryTab) {
            0, 4, 8 -> { // All / Downloads / Local
                val rawList = when (activeLibraryTab) {
                    4 -> state.downloadedSongs
                    8 -> state.downloadedSongs.filter { it.isDownloaded }
                    else -> (favorites + state.downloadedSongs).distinctBy { it.id }
                }
                val list = if (filterQuery.isEmpty()) rawList else rawList.filter {
                    it.title.lowercase(Locale.ROOT).contains(filterQuery) || it.artist.lowercase(Locale.ROOT).contains(filterQuery)
                }
                if (list.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Text("No items here yet. Download or heart songs to build your library.", color = skin.mutedForeground, textAlign = TextAlign.Center)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        itemsIndexed(list, key = { index, song -> "library_tab_${activeLibraryTab}_${song.id}_$index" }) { _, song ->
                            BitchordSongRowItem(song = song, isCurrent = state.activeSong.id == song.id, onClick = { vm.playSongFromShelf(song, list) }, vm = vm)
                        }
                    }
                }
            }
            1 -> { // Liked Songs (KILO + Spotify)
                if (displayedSongs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (state.spotifyLoggedIn) "No liked songs yet. Heart songs on KILO or Spotify to see them here." else "No tracks here yet. Heart songs to build your liked songs, or connect Spotify.",
                            color = skin.mutedForeground,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = if (multiSelectMode) 92.dp else 24.dp)) {
                        itemsIndexed(
                            displayedSongs,
                            key = { index, song -> "library_liked_${song.id}_$index" },
                            contentType = { _, _ -> "song" }
                        ) { _, song ->
                            val key = song.videoId.ifBlank { song.id }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (multiSelectMode) {
                                    Checkbox(
                                        checked = key in selectedSongKeys,
                                        onCheckedChange = { checked ->
                                            multiSelectPlaylistId = null
                                            selectedSongKeys = if (checked) selectedSongKeys + key else selectedSongKeys - key
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = accent)
                                    )
                                }
                                Box(Modifier.weight(1f)) {
                                    BitchordSongRowItem(
                                        song = song,
                                        isCurrent = state.activeSong.id == song.id,
                                        onClick = {
                                            if (multiSelectMode) {
                                                multiSelectPlaylistId = null
                                                selectedSongKeys = if (key in selectedSongKeys) selectedSongKeys - key else selectedSongKeys + key
                                            } else {
                                                vm.playSongFromShelf(song, displayedSongs)
                                            }
                                        },
                                        vm = vm
                                    )
                                }
                            }
                        }
                    }
                }
            }
            5 -> { // Artists (KILO + Spotify)
                if (displayedArtists.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Text("Follow artists in Personalisation or on Spotify to build your artist library.", color = skin.mutedForeground, textAlign = TextAlign.Center)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        // KILO followed artists
                        if (followedArtists.isNotEmpty()) {
                            item(key = "kilo_artists_heading") {
                                KiloSection("FOLLOWED ARTISTS", accent = accent)
                            }
                            itemsIndexed(followedArtists, key = { idx, name -> "library_artist_${name.lowercase(Locale.ROOT)}_$idx" }, contentType = { _, _ -> "artist" }) { _, name ->
                                val representative = artistArtworkSongs.firstOrNull { it.artist.equals(name, true) }
                                ArtistSearchRow(
                                    ArtistItem("library:${name.lowercase(Locale.ROOT)}", name, "Followed artist",
                                        representative?.coverUrl.orEmpty()),
                                    following = true,
                                    onFollow = { vm.toggleFollowedArtist(name) },
                                    onClick = { vm.openArtistByName(name) }
                                )
                            }
                        }
                        // Spotify followed artists
                        state.spotifyLibrary?.artists?.forEach { spotifyArtist ->
                            item(key = "spotify_artist_${spotifyArtist.artist.uri}") {
                                SpotifyArtistRow(spotifyArtist, vm, skin)
                            }
                        }
                        if (state.spotifyLibrary?.artists?.isNotEmpty() == true && state.spotifyLibrary?.artists?.size ?: 0 < spotifyArtistCount) {
                            item(key = "spotify_artists_load_more") {
                                TextButton(onClick = { vm.loadMoreSpotifyArtists() }, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                                    Text("Load more Spotify artists", color = SpotifyColors.GREEN, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
            7 -> { // Spotify Albums
                if (displayedAlbums.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Text("Save albums on Spotify to see them here.", color = skin.mutedForeground, textAlign = TextAlign.Center)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        item(key = "spotify_albums_heading") {
                            KiloSection("YOUR SPOTIFY ALBUMS", accent = SpotifyColors.GREEN)
                        }
                        itemsIndexed(state.spotifyLibrary?.albums ?: emptyList(), key = { idx, spotifyAlbum -> "spotify_album_${spotifyAlbum.album.uri}_$idx" }, contentType = { _, _ -> "album" }) { _, spotifyAlbum ->
                            SpotifyAlbumRow(spotifyAlbum, vm, skin)
                        }
                    }
                }
            }
            3 -> { // Playlists (KILO + YT Music + Spotify)
                if ((state.savedPlaylists.isEmpty() && state.youtubeMusicPlaylists.isEmpty() && state.spotifyPlaylists.isEmpty() && state.spotifyLibrary?.playlists?.isEmpty() != false) && !state.isLoadingYoutubeMusicPlaylists) {
                    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (state.isLoggedIn || state.spotifyLoggedIn) "No playlists found yet. Your playlists from KILO, YouTube Music, and Spotify will appear here." else "Connect YouTube Music or Spotify to see your playlists here. You can also create KILO playlists from any song's menu.",
                            color = skin.mutedForeground,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        if (state.isLoadingYoutubeMusicPlaylists) {
                            item(key = "youtube_playlists_loading") {
                                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("Loading your YouTube Music playlists...", color = skin.foreground.copy(alpha = 0.7f), fontSize = 13.sp)
                                }
                            }
                        }
                        if (state.savedPlaylists.isNotEmpty()) {
                            item(key = "kilo_playlists_heading") {
                                KiloSection("KILO PLAYLISTS", accent = accent)
                            }
                        }
                        state.savedPlaylists.forEach { savedPlaylist ->
                            item(key = "saved_playlist_${savedPlaylist.id}") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PlaylistCoverArtwork(
                                        playlist = savedPlaylist,
                                        accent = accent,
                                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(LocalSunpopPalette.current.glassFill)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(savedPlaylist.name, color = skin.foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(savedPlaylist.description.ifBlank { "${savedPlaylist.songs.size} songs" }, color = skin.mutedForeground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { savedPlaylist.songs.firstOrNull()?.let { vm.playSongFromShelf(it, savedPlaylist.songs) } }) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = accent)
                                        }
                                        IconButton(onClick = {
                                            editingPlaylist = savedPlaylist
                                            editPlaylistName = savedPlaylist.name
                                            editPlaylistDescription = savedPlaylist.description
                                            editPlaylistCover = savedPlaylist.coverUrl
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit playlist details", tint = accent.copy(alpha = 0.8f))
                                        }
                                        IconButton(onClick = { vm.findSimilarSongsForPlaylist(savedPlaylist.id) }) {
                                            Icon(Icons.Filled.AutoAwesome, contentDescription = "Find similar songs", tint = accent.copy(alpha = 0.9f))
                                        }
                                        IconButton(onClick = { vm.deletePlaylist(savedPlaylist.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete playlist", tint = skin.foreground.copy(alpha = 0.62f))
                                        }
                                    }
                                }
                            }
                            itemsIndexed(savedPlaylist.songs, key = { index, song -> "${savedPlaylist.id}_${song.videoId.ifBlank { song.id }}_$index" }, contentType = { _, _ -> "song" }) { _, song ->
                                val key = song.videoId.ifBlank { song.id }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (multiSelectMode) {
                                        Checkbox(
                                            checked = key in selectedSongKeys,
                                            onCheckedChange = { checked ->
                                                multiSelectPlaylistId = savedPlaylist.id
                                                selectedSongKeys = if (checked) selectedSongKeys + key else selectedSongKeys - key
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = accent)
                                        )
                                    }
                                    Box(Modifier.weight(1f)) {
                                        BitchordSongRowItem(
                                            song = song,
                                            isCurrent = state.activeSong.id == song.id,
                                            onClick = {
                                                if (multiSelectMode) {
                                                    multiSelectPlaylistId = savedPlaylist.id
                                                    selectedSongKeys = if (key in selectedSongKeys) selectedSongKeys - key else selectedSongKeys + key
                                                } else {
                                                    vm.playSongFromShelf(song, savedPlaylist.songs)
                                                }
                                            },
                                            vm = vm,
                                            playlistContextId = savedPlaylist.id,
                                            playlistIndex = savedPlaylist.songs.indexOf(song),
                                            playlistSize = savedPlaylist.songs.size
                                        )
                                    }
                                }
                            }
                        }
                        if (state.youtubeMusicPlaylists.isNotEmpty()) {
                            item(key = "youtube_playlists_heading") {
                                KiloSection("YOUR YOUTUBE MUSIC PLAYLISTS", accent = accent)
                            }
                            items(state.youtubeMusicPlaylists, key = { "youtube_playlist_${it.playlistId}" }, contentType = { "playlist" }) { remotePlaylist ->
                                CommunityPlaylistSearchRow(remotePlaylist, vm) {
                                    vm.playSongFromShelf(remotePlaylist, state.youtubeMusicPlaylists, "phone_playlist")
                                }
                            }
                        }
                        // Spotify Playlists Section (from API)
                        if (state.spotifyPlaylists.isNotEmpty()) {
                            item(key = "spotify_playlists_heading") {
                                KiloSection("YOUR SPOTIFY PLAYLISTS", accent = SpotifyColors.GREEN)
                            }
                            items(state.spotifyPlaylists, key = { "spotify_playlist_${it.id}" }, contentType = { "playlist" }) { spotifyPlaylist ->
                                SpotifyPlaylistRow(spotifyPlaylist, vm, skin)
                            }
                        }
                        // Spotify Library Playlists (from WebView bridge)
                        state.spotifyLibrary?.playlists?.forEach { spotifyPlaylist ->
                            item(key = "spotify_lib_playlist_${spotifyPlaylist.id}") {
                                SpotifyPlaylistRow(spotifyPlaylist, vm, skin)
                            }
                        }
                        if (state.isLoadingSpotifyPlaylists) {
                            item(key = "spotify_playlists_loading") {
                                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(color = SpotifyColors.GREEN, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("Loading your Spotify playlists\u2026", color = skin.foreground.copy(alpha = 0.7f), fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
            10 -> { // My Recorded Songs
                val filteredRecordings = if (filterQuery.isEmpty()) {
                    recordedSongs
                } else {
                    recordedSongs.filter {
                        it.title.lowercase(Locale.ROOT).contains(filterQuery) ||
                            it.artist.lowercase(Locale.ROOT).contains(filterQuery)
                    }
                }
                if (filteredRecordings.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (recordedSongs.isEmpty()) {
                                "No recorded songs yet. Open Sing Mode and tap Rec to record your voice with the vocal-stripped track."
                            } else {
                                "No recorded songs match \"$libraryFilter\"."
                            },
                            color = skin.mutedForeground,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(filteredRecordings, key = { idx, rec -> "rec_${rec.id}_$idx" }) { _, rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(primaryPanelColor(skin))
                                    .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(16.dp))
                                    .clickable { vm.playKaraokeRecording(rec) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = rec.title,
                                        color = skin.foreground,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rec.artist} \u00B7 ${rec.getDurationFormatted()} \u00B7 ${rec.getDateFormatted()}",
                                        color = skin.mutedForeground,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { vm.playKaraokeRecording(rec) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play recording", tint = accent)
                                }
                                IconButton(onClick = { vm.deleteKaraokeRecording(rec) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete recording", tint = skin.mutedForeground)
                                }
                            }
                        }
                    }
                }
            }
            9 -> { // Dedicated Spotify Page (Playlists, Songs & Import)
                val importedSpotifyPlaylists = remember(state.savedPlaylists) {
                    state.savedPlaylists.filter { it.source == "spotify" || it.id.startsWith("sp_") }
                }
                val liveSpotifyPlaylists = state.spotifyLibrary?.playlists.orEmpty()
                val spotifyLikedSongs = remember(state.spotifyLibrary) {
                    state.spotifyLibrary?.likedSongs.orEmpty().map { it.toSongItemClean() }
                }
                var spotifyLinkInput by remember { mutableStateOf("") }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "sp_account_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(primaryPanelColor(skin))
                                .border(1.dp, SpotifyColors.GREEN.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = if (state.spotifyLoggedIn) "Spotify Connected" else "Connect Spotify",
                                        color = skin.foreground,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (state.spotifyLoggedIn) {
                                            "${liveSpotifyPlaylists.size + importedSpotifyPlaylists.size} playlists \u00B7 ${spotifyLikedSongs.size} liked songs"
                                        } else {
                                            "Sign in to sync your library, or import via link / ZIP below"
                                        },
                                        color = skin.foreground.copy(alpha = 0.7f),
                                        fontSize = 12.sp,
                                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (state.spotifyLoggedIn) vm.syncSpotifyLibraryInBackground()
                                        else vm.openSpotifyLogin()
                                    },
                                    enabled = !state.spotifySyncProgress.isSyncing,
                                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyColors.GREEN, contentColor = Color.Black),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    if (state.spotifySyncProgress.isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            color = Color.Black,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Syncing", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    } else {
                                        Text(
                                            text = if (state.spotifyLoggedIn) "Sync" else "Sign In",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            if (state.spotifySyncProgress.isSyncing && state.spotifySyncProgress.currentLabel.isNotBlank()) {
                                Text(
                                    text = state.spotifySyncProgress.currentLabel,
                                    color = SpotifyColors.GREEN,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (state.spotifyLoggedIn) {
                                TextButton(
                                    onClick = { vm.openSpotifyLogin() },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Re-login to refresh Spotify session", color = SpotifyColors.GREEN, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    item(key = "sp_import_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(primaryPanelColor(skin))
                                .border(1.dp, skin.foreground.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Import Playlists & Songs", color = skin.foreground, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = spotifyLinkInput,
                                onValueChange = { spotifyLinkInput = it },
                                placeholder = { Text("Paste Spotify playlist, album, or track link\u2026", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (spotifyLinkInput.isNotBlank()) {
                                            vm.importSpotifyLink(spotifyLinkInput)
                                            spotifyLinkInput = ""
                                        }
                                    },
                                    enabled = spotifyLinkInput.isNotBlank() && !state.spotifySyncProgress.isSyncing,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyColors.GREEN, contentColor = Color.Black),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Import Link", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        libraryZipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed"))
                                    },
                                    enabled = !state.spotifySyncProgress.isSyncing,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Data ZIP", color = skin.foreground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (importedSpotifyPlaylists.isNotEmpty() || liveSpotifyPlaylists.isNotEmpty()) {
                        item(key = "sp_playlists_header") {
                            Text(
                                text = "Spotify Playlists (${importedSpotifyPlaylists.size + liveSpotifyPlaylists.size})",
                                color = skin.foreground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        itemsIndexed(importedSpotifyPlaylists, key = { idx, pl -> "sp_imp_pl_${pl.id}_$idx" }) { _, pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(primaryPanelColor(skin))
                                    .clickable { vm.openSavedPlaylistDetail(pl) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = pl.coverUrl.ifBlank { pl.songs.firstOrNull()?.coverUrl.orEmpty() },
                                    contentDescription = pl.name,
                                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(LocalSunpopPalette.current.glassFill),
                                    contentScale = ContentScale.Crop
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(pl.name, color = skin.foreground, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${pl.songs.size} songs \u00B7 Imported",
                                        color = SpotifyColors.GREEN,
                                        fontSize = 12.sp,
                                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                IconButton(onClick = { vm.playImportedSpotifyPlaylist(pl.id) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play playlist", tint = SpotifyColors.GREEN)
                                }
                            }
                        }
                        itemsIndexed(liveSpotifyPlaylists, key = { idx, pl -> "sp_live_pl_${pl.id}_$idx" }) { _, pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(primaryPanelColor(skin))
                                    .clickable { vm.openSpotifyPlaylist(pl) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = pl.coverUrl,
                                    contentDescription = pl.name,
                                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(LocalSunpopPalette.current.glassFill),
                                    contentScale = ContentScale.Crop
                                )
                                Column(Modifier.weight(1f)) {
                                    val matchingImported = importedSpotifyPlaylists.firstOrNull { imp ->
                                        imp.id.endsWith("_${pl.id}") || imp.id == pl.id || imp.name.equals(pl.name, ignoreCase = true)
                                    }
                                    val displayCount = if (pl.trackCount > 0) pl.trackCount else (matchingImported?.songs?.size ?: 0)
                                    Text(pl.name, color = skin.foreground, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (displayCount > 0) "$displayCount tracks \u00B7 Spotify" else "Tap to open \u00B7 Spotify",
                                        color = skin.foreground.copy(alpha = 0.7f),
                                        fontSize = 12.sp,
                                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = skin.foreground.copy(alpha = 0.6f))
                            }
                        }
                    }

                    if (spotifyLikedSongs.isNotEmpty()) {
                        item(key = "sp_songs_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Spotify Liked Songs (${spotifyLikedSongs.size})",
                                    color = skin.foreground,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                )
                                TextButton(onClick = {
                                    vm.playSongFromShelf(spotifyLikedSongs.first(), spotifyLikedSongs, "spotify_library")
                                }) {
                                    Text("Play All", color = SpotifyColors.GREEN, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        itemsIndexed(spotifyLikedSongs, key = { idx, s -> "sp_liked_${s.id}_$idx" }) { _, song ->
                            BitchordSongRowItem(
                                song = song,
                                isCurrent = state.activeSong.id == song.id,
                                onClick = { vm.playSongFromShelf(song, spotifyLikedSongs, "spotify_library") },
                                vm = vm
                            )
                        }
                    }
                }
            }
        }
        if (multiSelectMode && selectedSongKeys.isNotEmpty()) {
            val allCandidateSongs = (displayedSongs + state.savedPlaylists.flatMap { it.songs }).distinctBy { it.videoId.ifBlank { it.id } }
            val selectedSongs = allCandidateSongs.filter { (it.videoId.ifBlank { it.id }) in selectedSongKeys }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(LocalSunpopPalette.current.glassFill)
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${selectedSongs.size} selected",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        vm.addToQueue(selectedSongs)
                        multiSelectMode = false
                        selectedSongKeys = emptySet()
                    }) {
                        Icon(Icons.Default.QueueMusic, contentDescription = "Add to Queue", tint = accent)
                    }
                    IconButton(onClick = { showBatchPlaylistPicker = true }) {
                        Icon(Icons.Outlined.PlaylistAdd, contentDescription = "Add to Playlist", tint = LocalSunpopPalette.current.ink)
                    }
                    IconButton(onClick = {
                        vm.downloadSelectedSongs(selectedSongs)
                        multiSelectMode = false
                        selectedSongKeys = emptySet()
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "Download Selected", tint = LocalSunpopPalette.current.ink)
                    }
                    IconButton(onClick = {
                        vm.removeSelectedSongs(multiSelectPlaylistId, selectedSongs)
                        multiSelectMode = false
                        selectedSongKeys = emptySet()
                        multiSelectPlaylistId = null
                    }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Selected", tint = Color(0xFFFF8A80))
                    }
                }
            }
        }
    }

    if (showSpotifyImportSheet) {
        SpotifyLinkImportSheet(
            syncProgress = state.spotifySyncProgress,
            lastImportedPlaylistId = lastImportedPlaylistId,
            accent = accent,
            skin = skin,
            onImportLink = vm::importSpotifyLink,
            onImportZip = {
                libraryZipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed"))
            },
            onSyncAccount = vm::syncSpotifyLibraryInBackground,
            onCancel = vm::cancelSpotifySync,
            onPlayImported = { playlistId ->
                showSpotifyImportSheet = false
                vm.playImportedSpotifyPlaylist(playlistId)
            },
            onDismiss = { showSpotifyImportSheet = false }
        )
    }

    if (showNeedsLookDialog) {
        AlertDialog(
            onDismissRequest = { showNeedsLookDialog = false },
            containerColor = LocalSunpopPalette.current.elevated,
            title = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Needs a Look (${state.spotifyNeedsLookItems.size})",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    TextButton(onClick = {
                        vm.autoAcceptAllSpotifyNeedsLook()
                        showNeedsLookDialog = false
                    }) {
                        Text("Auto-Accept All", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.spotifyNeedsLookItems.take(25).forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(LocalSunpopPalette.current.glassFill)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${item.spotifyTrack.title} \u00B7 ${item.spotifyTrack.artist}",
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("For: ${item.playlistName}", color = LocalSunpopPalette.current.mutedInk, fontSize = 10.sp)
                            item.candidates.forEach { (cand, score) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(LocalSunpopPalette.current.glassFill)
                                        .clickable { vm.resolveSpotifyNeedsLook(item.id, cand) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(cand.title, color = LocalSunpopPalette.current.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(cand.artist, color = LocalSunpopPalette.current.mutedInk, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(
                                        text = "${(score * 100).toInt()}%",
                                        color = Color(0xFF38EF7D),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNeedsLookDialog = false }) { Text("Done", color = accent) }
            }
        )
    }

    if (showBatchPlaylistPicker) {
        val likedCandidateSongs = favorites + (state.spotifyLibrary?.likedSongs?.map { it.toSongItemClean() } ?: emptyList())
        val allCandidateSongs = (likedCandidateSongs + state.savedPlaylists.flatMap { it.songs }).distinctBy { it.videoId.ifBlank { it.id } }
        val selectedSongs = allCandidateSongs.filter { (it.videoId.ifBlank { it.id }) in selectedSongKeys }
        AlertDialog(
            onDismissRequest = { showBatchPlaylistPicker = false },
            containerColor = LocalSunpopPalette.current.elevated,
            title = { Text("Add ${selectedSongs.size} tracks to playlist", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.savedPlaylists.isEmpty()) {
                        Text("Create a KILO playlist first.", color = LocalSunpopPalette.current.mutedInk)
                    } else {
                        state.savedPlaylists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LocalSunpopPalette.current.glassFill)
                                    .clickable {
                                        vm.addSelectedToPlaylist(pl.id, selectedSongs)
                                        showBatchPlaylistPicker = false
                                        multiSelectMode = false
                                        selectedSongKeys = emptySet()
                                    }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pl.name, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold)
                                Text("${pl.songs.size}", color = accent, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showBatchPlaylistPicker = false }) { Text("Cancel") } }
        )
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("Create playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newPlaylistName, onValueChange = { newPlaylistName = it.take(80) }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = newPlaylistDescription, onValueChange = { newPlaylistDescription = it.take(240) }, label = { Text("Description") }, minLines = 2)
                    OutlinedTextField(value = newPlaylistCover, onValueChange = { newPlaylistCover = it.take(1000) }, label = { Text("Cover image URL (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = newPlaylistName.isNotBlank(), onClick = {
                    vm.createEmptyPlaylist(newPlaylistName, newPlaylistDescription, newPlaylistCover)
                    newPlaylistName = ""; newPlaylistDescription = ""; newPlaylistCover = ""
                    showCreatePlaylist = false
                }) { Text("Create", color = accent) }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") } },
            containerColor = LocalSunpopPalette.current.elevated,
            titleContentColor = skin.foreground,
            textContentColor = skin.foreground.copy(alpha = 0.82f)
        )
    }
    editingPlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { editingPlaylist = null },
            title = { Text("Edit playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = editPlaylistName, onValueChange = { editPlaylistName = it.take(80) }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = editPlaylistDescription, onValueChange = { editPlaylistDescription = it.take(240) }, label = { Text("Description") }, minLines = 2)
                    OutlinedTextField(value = editPlaylistCover, onValueChange = { editPlaylistCover = it.take(1000) }, label = { Text("Cover image URL") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = editPlaylistName.isNotBlank(), onClick = {
                    vm.updatePlaylistDetails(playlist.id, editPlaylistName, editPlaylistDescription, editPlaylistCover)
                    editingPlaylist = null
                }) { Text("Save", color = accent) }
            },
            dismissButton = { TextButton(onClick = { editingPlaylist = null }) { Text("Cancel") } },
            containerColor = LocalSunpopPalette.current.elevated,
            titleContentColor = skin.foreground,
            textContentColor = skin.foreground.copy(alpha = 0.82f)
        )
    }
}

@Composable
fun OfflineMusicScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val downloadedTracks = state.downloadedSongs
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        vm.setDownloadDirectory(uri)
    }
    val downloadFolderName = state.downloadDirectoryUri?.let { value ->
        runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(value)).substringAfterLast(':') }.getOrNull()
    }?.takeIf { it.isNotBlank() } ?: "Choose where KILO saves downloads"
    val importFlacPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importFlac)
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Offline Vault", color = LocalSunpopPalette.current.ink, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(
                onClick = { importFlacPicker.launch(arrayOf("audio/flac", "audio/x-flac", "audio/x-oggflac", "application/octet-stream")) },
                enabled = !state.isScanningDownloads
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Import FLAC")
            }
            IconButton(onClick = { vm.scanDownloadedFolder() }, enabled = !state.isScanningDownloads) {
                if (state.isScanningDownloads) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, contentDescription = "Scan music folder", tint = state.activeSkin.highlight)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(LocalSunpopPalette.current.glassFill)
                .clickable { folderPicker.launch(null) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Folder, contentDescription = null, tint = state.activeSkin.highlight)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Download folder", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(downloadFolderName, color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { folderPicker.launch(null) }) { Text("Choose") }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Import a FLAC file you're authorized to use. KILO keeps it in its current location and adds it to your offline library.",
            color = LocalSunpopPalette.current.mutedInk,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (state.downloadsInProgress.isNotEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text("Active Downloads", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        state.downloadsInProgress.values.forEach { task ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LocalSunpopPalette.current.glassFill)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(task.song.title, color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                val p = (task.progress ?: 0f).coerceIn(0f, 1f)
                                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = state.activeSkin.highlight)
                                Text("${(p * 100).toInt()}%", color = LocalSunpopPalette.current.mutedInk, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            if (downloadedTracks.isEmpty() && state.downloadsInProgress.isEmpty()) {
                item {
                    Box(Modifier.fillParentMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "No offline songs saved yet. Import a FLAC file, scan a music folder, or download a track from KILO.",
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            itemsIndexed(
                downloadedTracks,
                key = { index, song -> "downloaded_song_${song.videoId.ifBlank { song.id }}_$index" },
                contentType = { _, _ -> "song" }
            ) { _, song ->
                BitchordSongRowItem(
                    song = song,
                    isCurrent = state.activeSong.id == song.id,
                    onClick = { vm.playSongFromShelf(song, downloadedTracks) },
                    vm = vm
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BitChordWebViewLoginDialog(
    onLoginSuccess: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07070B)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LocalSunpopPalette.current.elevated)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Sign in to YouTube Music", color = LocalSunpopPalette.current.ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("KILO Direct Session Sync", color = Color(0xFFFF7043), fontSize = 11.sp)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = LocalSunpopPalette.current.ink)
                    }
                }

                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val cookies = cookieManager.getCookie("https://music.youtube.com") ?: ""
                                    if (cookies.contains("SAPISID")) {
                                        cookieManager.flush()
                                        onLoginSuccess(cookies)
                                    }
                                }
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
                            }
                            loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F")
                        }
                    }
                )
            }
        }
    }
}

private fun musicRegionOptions(): List<Pair<String, String>> =
    (listOf("AUTO" to "Auto (device region)") + java.util.Locale.getISOCountries().mapNotNull { code ->
        java.util.Locale.Builder().setRegion(code).build()
            .getDisplayCountry(java.util.Locale.getDefault())
            .takeIf(String::isNotBlank)?.let { code to it }
    }).sortedWith(compareBy<Pair<String, String>> { it.first != "AUTO" }.thenBy { it.second.lowercase() })
@Composable
fun BitChordSetupWizard(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val accent = Color(0xFF8FB9E0)
    val accentBright = Color(0xFFCBE2F8)
    val upscalerOn by com.example.kilo.domain.audio.AudioUpscalerManager.upscalerEnabled.collectAsState()
    val stepTitles = listOf("Welcome", "Sources", "Sound & Taste", "Ready")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF080E18), Color(0xFF0D1626), Color(0xFF080E18))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar + segmented step progress
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BitchordWaveLogo(modifier = Modifier.size(28.dp))
                        Column {
                            Text(
                                text = "KILO",
                                color = Color(0xFFF1F5FA),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.4.sp
                            )
                            Text(
                                text = stepTitles.getOrElse(state.setupStep.coerceIn(0, 3)) { "Setup" },
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (state.setupStep < 3) {
                        TextButton(onClick = { vm.completeSetupStep(4) }) {
                            Text("Skip", color = Color(0xFF8E9FB5), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Text(
                            text = "4 / 4",
                            color = accentBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Segmented 4-step progress bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (step in 0..3) {
                        val active = step <= state.setupStep
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) accentBright else Color(0x26B9D7F4))
                        )
                    }
                }
            }

            // Animated Step Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = state.setupStep,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally { it / 6 }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally { -it / 6 })
                    },
                    label = "kiloSetupStep"
                ) { step ->
                    when (step) {
                        0 -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color(0x148FB9E0))
                                    .border(1.dp, Color(0x38CBE2F8), RoundedCornerShape(24.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                BitchordWaveLogo(modifier = Modifier.size(52.dp))
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Music, mastered in real time.",
                                    color = Color(0xFFF1F5FA),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Spotify & YouTube Music hybrid playback, 24-bit/96kHz C++ upscaling, and Android Auto in one clean app.",
                                    color = Color(0xFF8E9FB5),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp
                                )
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SetupHighlightCard("01 · HYBRID LIBRARY", "Import Spotify playlists & Liked Songs, or stream YouTube Music, JioSaavn 320k & Local FLAC.", accent)
                                SetupHighlightCard("02 · FATLLAMA 24-BIT ENGINE", "Real-time C++20 spectral precision upscaling with automatic Bit-Perfect FLAC passthrough.", accent)
                                SetupHighlightCard("03 · SING & ANDROID AUTO", "On-device AI vocal removal, synced lyrics translation, and full car head-unit support.", accent)
                            }
                        }

                        1 -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Choose your sources", color = Color(0xFFF1F5FA), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Pick how KILO discovers and plays tracks. You can switch anytime in Settings.", color = Color(0xFF8E9FB5), fontSize = 13.sp)

                            SourceModeCard(
                                title = "Hybrid (Recommended)",
                                subtitle = "Spotify catalog + YouTube Music, JioSaavn 320k & FLAC sources",
                                icon = Icons.Default.AutoAwesome,
                                accent = accentBright,
                                isSelected = state.sourceMode == "both",
                                skin = state.activeSkin,
                                onClick = { vm.setSourceMode("both") }
                            )
                            SourceModeCard(
                                title = "Spotify Catalog",
                                subtitle = "Browse Spotify playlists & mixes with automatic hybrid playback",
                                icon = Icons.Default.MusicNote,
                                accent = SpotifyColors.GREEN,
                                isSelected = state.sourceMode == "spotify_only",
                                skin = state.activeSkin,
                                onClick = { vm.setSourceMode("spotify_only") }
                            )
                            SourceModeCard(
                                title = "YouTube Music",
                                subtitle = "Full YTM catalog, personal mixes, and video mode",
                                icon = Icons.Default.PlayCircle,
                                accent = Color(0xFFFF6B6B),
                                isSelected = state.sourceMode == "youtube_only",
                                skin = state.activeSkin,
                                onClick = { vm.setSourceMode("youtube_only") }
                            )

                            if (state.sourceMode == "spotify_only" || state.sourceMode == "both") {
                                SetupAccountConnectCard(
                                    label = if (state.spotifyLoggedIn) "Spotify Connected" else "Connect Spotify Account",
                                    connected = state.spotifyLoggedIn,
                                    accent = SpotifyColors.GREEN,
                                    onClick = { if (!state.spotifyLoggedIn) vm.openSpotifyLogin() }
                                )
                            }
                            if (state.sourceMode == "youtube_only" || state.sourceMode == "both") {
                                SetupAccountConnectCard(
                                    label = if (state.isLoggedIn) "YouTube Music Connected" else "Connect YouTube Music",
                                    connected = state.isLoggedIn,
                                    accent = Color(0xFFFF6B6B),
                                    onClick = { if (!state.isLoggedIn) vm.openWebLogin() }
                                )
                            }
                        }

                        2 -> {
                            val profile = state.listenerProfile
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text("Sound & Taste", color = Color(0xFFF1F5FA), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Tune your audio engine and pick favorite genres or moods.", color = Color(0xFF8E9FB5), fontSize = 13.sp)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0x128FB9E0))
                                        .border(1.dp, Color(0x24B9D7F4), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text("FatLlama 24-bit/96kHz Upscaler", color = Color(0xFFF1F5FA), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text("Real-time C++ precision enhancement for all lossy streams", color = Color(0xFF8E9FB5), fontSize = 11.sp)
                                    }
                                    Switch(
                                        checked = upscalerOn,
                                        onCheckedChange = { com.example.kilo.domain.audio.AudioUpscalerManager.setUpscalerEnabled(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF080E18), checkedTrackColor = accentBright)
                                    )
                                }

                                Text("Genres", color = Color(0xFFF1F5FA), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                ProfileChoiceGrid(
                                    PERSONALIZATION_GENRES,
                                    profile.favoriteGenres,
                                    accentBright,
                                    vm::toggleProfileGenre,
                                    minimumRequired = 0
                                )
                                Text("Moods", color = Color(0xFFF1F5FA), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                ProfileChoiceGrid(
                                    PERSONALIZATION_MOODS,
                                    profile.favoriteMoods,
                                    accentBright,
                                    vm::toggleProfileMood,
                                    minimumRequired = 0
                                )
                            }
                        }

                        else -> Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text("All set.", color = Color(0xFFF1F5FA), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Your KILO studio is configured and ready to play.", color = Color(0xFF8E9FB5), fontSize = 14.sp)

                            SetupHighlightCard(
                                kicker = "ACTIVE SOURCE MODE",
                                body = when (state.sourceMode) {
                                    "spotify_only" -> "Spotify Catalog + Hybrid Playback"
                                    "youtube_only" -> "YouTube Music + Local FLAC"
                                    else -> "Hybrid (Spotify + YouTube Music + JioSaavn 320k + FLAC)"
                                },
                                accent = accentBright
                            )
                            SetupHighlightCard(
                                kicker = "AUDIO PIPELINE",
                                body = if (upscalerOn) "FatLlama 24-bit/96kHz C++ Upscaler + Bit-Perfect FLAC Passthrough" else "Direct PCM + Bit-Perfect FLAC Passthrough",
                                accent = accentBright
                            )
                            SetupHighlightCard(
                                kicker = "PERSONALIZATION",
                                body = "${state.listenerProfile.favoriteGenres.size} genres · ${state.listenerProfile.favoriteMoods.size} moods selected (editable anytime in You)",
                                accent = accentBright
                            )
                        }
                    }
                }
            }

            // Bottom Navigation Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.setupStep == 0) {
                    Button(
                        onClick = { vm.completeSetupStep(1) },
                        modifier = Modifier.weight(1.25f).height(50.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentBright, contentColor = Color(0xFF080E18))
                    ) {
                        Text("Get Started", fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { vm.completeSetupStep(4) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, Color(0x38B9D7F4)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF1F5FA))
                    ) {
                        Text("Quick Start", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                } else {
                    OutlinedButton(
                        onClick = { vm.completeSetupStep(state.setupStep - 1) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, Color(0x38B9D7F4)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF1F5FA))
                    ) {
                        Text("Back", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { vm.completeSetupStep(state.setupStep + 1) },
                        modifier = Modifier.weight(1.3f).height(50.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentBright, contentColor = Color(0xFF080E18))
                    ) {
                        Text(
                            text = if (state.setupStep >= 3) "Enter KILO" else "Continue",
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupHighlightCard(kicker: String, body: String, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x108FB9E0))
            .border(1.dp, Color(0x22B9D7F4), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(kicker, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
        Text(body, color = Color(0xFFE2E8F0), fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun SetupAccountConnectCard(
    label: String,
    connected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (connected) accent.copy(alpha = 0.16f) else Color(0x108FB9E0))
            .border(1.dp, if (connected) accent.copy(alpha = 0.6f) else Color(0x28B9D7F4), RoundedCornerShape(14.dp))
            .clickable(enabled = !connected, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                imageVector = if (connected) Icons.Default.CheckCircle else Icons.Default.Login,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(label, color = if (connected) accent else Color(0xFFF1F5FA), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        if (!connected) {
            Text("Connect", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
@Composable
fun SourceModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    isSelected: Boolean,
    skin: SkinTheme,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) accent else Color.White.copy(alpha = 0.15f)
    val bgColor = if (isSelected) accent.copy(alpha = 0.18f) else primaryPanelColor(skin).copy(alpha = 0.6f)
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = bgColor,
            contentColor = Color.White
        ),
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = LocalSunpopPalette.current.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = accent, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun WizardStepContent(title: String, desc: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, color = LocalSunpopPalette.current.ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text(desc, color = Color.White.copy(0.7f), fontSize = 14.sp)
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

fun formatMillis(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

private data class TourPageSpec(
    val title: String,
    val subtitle: String,
    val body: String,
    val icon: ImageVector
)

@Composable
fun KiloUpdateTourOverlay(accent: Color, onDismiss: () -> Unit) {
    val pages = remember {
        listOf(
            TourPageSpec(
                title = "Welcome to Kilo 3.6.0",
                subtitle = "REFINED \u00B7 FASTER \u00B7 CLEANER",
                body = "Upgraded playback engine, Spotify-grade mixes, and a streamlined 4-tab dock designed for effortless listening.",
                icon = Icons.Rounded.AutoAwesome
            ),
            TourPageSpec(
                title = "Home & Explore",
                subtitle = "DISCOVERY IN ONE PLACE",
                body = "Search sits right at the top of Home and Explore, alongside Live & AI Radio Stations, Custom Stations, and Moods.",
                icon = Icons.Filled.Explore
            ),
            TourPageSpec(
                title = "Sing Mode Anywhere",
                subtitle = "LYRICS-FIRST KARAOKE",
                body = "Tap the Mic button on the mini-player or Now Playing sheet for instant DSP vocal cut, synced lyrics, and pitch control.",
                icon = Icons.Filled.Mic
            ),
            TourPageSpec(
                title = "Library & 16 Themes",
                subtitle = "YOUR SOUND, YOUR STYLE",
                body = "Access your YouTube Music + Spotify library in Library, and customize themes, player styles, and Audio/EQ inside You.",
                icon = Icons.Filled.LibraryMusic
            )
        )
    }
    var pageIndex by remember { mutableIntStateOf(0) }
    val current = pages[pageIndex]
    val cardShape = RoundedCornerShape(24.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalSunpopPalette.current.glassFill)
            .clickable(enabled = true, onClick = {})
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clip(cardShape)
                .background(LocalSunpopPalette.current.glassFill)
                .border(1.dp, LocalSunpopPalette.current.rimBottom, cardShape)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = current.subtitle,
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.4.sp
                )
                TextButton(onClick = onDismiss) {
                    Text("Skip", color = LocalSunpopPalette.current.mutedInk, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f))
                    .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(current.icon, contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = current.title,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = current.body,
                color = LocalSunpopPalette.current.mutedInk,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pages.indices.forEach { idx ->
                    val active = idx == pageIndex
                    Box(
                        modifier = Modifier
                            .height(7.dp)
                            .width(if (active) 22.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (active) accent else Color.White.copy(alpha = 0.24f))
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    if (pageIndex < pages.lastIndex) pageIndex += 1 else onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
            ) {
                Text(
                    text = if (pageIndex < pages.lastIndex) "Next" else "Start Listening",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
