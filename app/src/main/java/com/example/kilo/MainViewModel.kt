package com.example.kilo
import android.webkit.CookieManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import com.example.kilo.playback.crossfade.TransitionPreloader
import com.example.kilo.streaming.HybridTrack
import com.example.kilo.streaming.StreamInfo
import com.example.kilo.streaming.StreamResolverProvider
import androidx.media3.common.PlaybackException
import androidx.media3.common.Timeline
import com.example.kilo.lyrics.LyricsManager
import com.example.kilo.lyrics.OfflineLyricsTranslator
import com.example.kilo.lyrics.ScriptRomanizer
import com.example.kilo.lyrics.TranslationOutcome
import com.example.kilo.lyrics.models.LyricsLine
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.kilo.companion.SongItemClean
import com.example.kilo.djmode.DjModeSettings
import com.example.kilo.djmode.DjTrack
import com.example.kilo.djmode.SongTraits
import com.example.kilo.playback.stability.MediaSourceAudit
import com.example.kilo.updates.UpdateCenter
import com.example.kilo.updates.UpdateDownloadPhase
import com.example.kilo.updates.UpdateDownloader
import com.example.kilo.updates.UpdateInstaller
import com.example.kilo.audioanalysis.TrackAnalysisEntity
import com.example.kilo.audioanalysis.AudioAnalysisDatabaseProvider
import com.example.kilo.audioanalysis.RecognitionHistoryDao
import com.example.kilo.songrecognition.SongRecognitionManager
import com.example.kilo.songrecognition.AuddRecognitionProvider
import com.example.kilo.songrecognition.AuddTokenStore
import com.example.kilo.streaming.ConfiguredSource
import com.example.kilo.streaming.HybridSourceRegistry
import com.example.kilo.spotify.SpotifySourceProvider
import com.example.kilo.streaming.SourceType
import com.example.kilo.spotify.SpotifyLibrary
import com.example.kilo.spotify.SyncedPlaybackState
import com.example.kilo.audio.profiles.SoundProfileRepository
import com.example.kilo.playback.NativeAudioEngine
import com.example.kilo.audio.engine.AudioEngine
import com.example.kilo.mood.MoodRecommendationEngine
import com.example.kilo.mood.MoodCandidateSeed
import com.example.kilo.models.VideoStreamInfo
import com.example.kilo.recommendation.GenomeXRecommendationEngine
import com.example.kilo.companion.ListeningEvent
import com.example.kilo.recommendation.intelligence.ContextAnalyzer
import com.example.kilo.recommendation.intelligence.RecommendationContext
import com.example.kilo.playbackoptimization.PlaybackCriticalPathAnalyzer
import com.example.kilo.discoveryradar.MoodRecommendationRanker
import com.example.kilo.search.SearchAnalytics
import com.example.kilo.search.SearchEnhancer
import com.example.kilo.search.SearchIntent
import com.example.kilo.search.preparation.SearchWarmupEngine
import com.example.kilo.mood.preparation.MoodWarmupEngine
import com.example.kilo.journeys.JourneyEngine
import com.example.kilo.journeys.JourneyPreview
import com.example.kilo.sounddna.SoundDNAEngine
import com.example.kilo.sounddna.SoundDNASnapshot
import com.example.kilo.discoveryradar.DiscoveryRadar
import com.example.kilo.discoveryradar.RadarSection
import com.example.kilo.timemachine.TimeMachine
import com.example.kilo.timemachine.TimeCapsule
import com.example.kilo.companion.CompanionProfile
import com.example.kilo.discovery.discoveryKey
import com.example.kilo.discovery.MusicCircleSnapshot
import com.example.kilo.discovery.DiscoveryMix
import com.example.kilo.discovery.HomeFeedBuilder
import com.example.kilo.discovery.HomeFeedSections
import com.example.kilo.discovery.RediscoverPick
import java.util.concurrent.atomic.AtomicBoolean
import com.example.kilo.profile.ListenerProfile
import com.example.kilo.profile.PERSONALIZATION_GENRES
import com.example.kilo.profile.PERSONALIZATION_MOODS
import com.example.kilo.profile.PERSONALIZATION_LANGUAGES
import com.example.kilo.profile.ProfileEngine
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo as NPStreamInfo
import android.os.SystemClock
import java.util.Calendar
import com.example.kilo.spotify.SpotifyZipImportData
import java.io.File
import kotlin.system.exitProcess
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.example.kilo.discovery.mixes.ContextProfiler
import com.example.kilo.discovery.smartshuffle.DiscoveryInjectionEngine
import com.example.kilo.discovery.smartshuffle.DiscoveryFeedbackManager
import com.example.kilo.discovery.smartshuffle.SmartShuffleEngine
import com.example.kilo.discovery.smartshuffle.SmartShuffleRepository
import com.example.kilo.djmode.DjModeController
import com.example.kilo.EqualizerController
import com.example.kilo.Favorites
import com.example.kilo.HomeCache
import com.example.kilo.AppStateModel
import com.example.kilo.models.ArtistItem
import com.example.kilo.models.DownloadTaskState
import com.example.kilo.models.HomeShelf
import com.example.kilo.models.SavedPlaylist
import com.example.kilo.models.ScreenNav
import com.example.kilo.models.SearchedPlaylistBulkAction
import com.example.kilo.spotify.SpotifyAlbumSummary
import com.example.kilo.spotify.SpotifyCategorySummary
import com.example.kilo.models.SpotifyPlaylistDetail
import com.example.kilo.spotify.SpotifyPlaylistSummary
import com.example.kilo.models.UserProfileAccount
import com.example.kilo.playback.crossfade.CrossfadeSettings
import com.example.kilo.playback.media.toMediaItem
import com.example.kilo.playback.prepared.ClickToPlayCoordinator
import com.example.kilo.playback.prepared.PreparedPlaybackLayer
import com.example.kilo.playback.v5.MainThreadPlayerGateway
import com.example.kilo.PlayerHolder
import com.example.kilo.PlayedSongHistory
import com.example.kilo.RadioStationStore
import com.example.kilo.discovery.social.blend.BlendRepository
import com.example.kilo.discovery.social.circles.CircleDNAEngine
import com.example.kilo.discovery.social.circles.CircleMixGenerator
import com.example.kilo.discovery.social.circles.CircleRepository
import com.example.kilo.discovery.social.blend.CompatibilityCalculator
import com.example.kilo.discovery.continuation.ContinuationEngine
import com.example.kilo.discovery.continuation.ContinuationQueueBuilder
import com.example.kilo.discovery.continuation.ContinuationRepository
import com.example.kilo.discovery.mixes.DailyMixEngine
import com.example.kilo.discovery.mixes.DynamicMixRepository
import com.example.kilo.discovery.radio.InfiniteRadioManager
import com.example.kilo.discovery.continuation.InfiniteSessionManager
import com.example.kilo.discovery.social.jam.JamManager
import com.example.kilo.discovery.smartshuffle.PlaylistAnalyzer
import com.example.kilo.discovery.radio.PlaylistRadioEngine
import com.example.kilo.discovery.radio.RadioRepository
import com.example.kilo.discovery.rediscover.RediscoverEngine
import com.example.kilo.discovery.rediscover.RediscoverRepository
import com.example.kilo.discovery.social.jam.SessionExporter
import com.example.kilo.discovery.social.blend.SharedPlaylistBuilder
import com.example.kilo.karaoke.KaraokeEngineState
import com.example.kilo.karaoke.KaraokeModelEngine
import com.example.kilo.karaoke.KaraokeModelState
import com.example.kilo.karaoke.KaraokeRecording
import com.example.kilo.karaoke.KaraokeSeparationProgress
import com.example.kilo.karaoke.SeparationOverlap
import com.example.kilo.karaoke.Sing
import com.example.kilo.discovery.TasteProfileStore
import com.example.kilo.discovery.SpotifyBanditRanker
import com.example.kilo.discovery.DiscoverWeeklyEngine
import com.example.kilo.mood.PlaylistDNAEngine
import com.example.kilo.mood.SongFeatureExtractionPipeline
import com.example.kilo.mood.TrackFeatureDatabase
import com.example.kilo.mood.TrackFeatureInput
import com.example.kilo.mood.isCollectionLikeResult
import com.example.kilo.search.preparation.SearchPlaybackCoordinator
import com.example.kilo.spotify.SpotifyApiClient
import com.example.kilo.spotify.SpotifyAuthManager
import com.example.kilo.spotify.SpotifyCustomOAuth
import com.example.kilo.spotify.SpotifyImportPlaylist
import com.example.kilo.spotify.SpotifyImportTrack
import com.example.kilo.spotify.SpotifyMatchOutcome
import com.example.kilo.spotify.SpotifyNeedsLookItem
import com.example.kilo.spotify.SpotifyPrivacyZipParser
import com.example.kilo.spotify.SpotifySyncProgress
import com.example.kilo.spotify.SpotifyTrackMatcher
import com.example.kilo.spotify.SpotifyWebViewBridge
import com.example.kilo.streaming.FastStream
import com.example.kilo.streaming.ChunkedDownloader
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Locale

/**
* Main ViewModel for the KILO app.
* Manages all UI state, user preferences, and business logic.
*/
@OptIn(UnstableApi::class)
data class PlaybackPositionState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progress: Float = 0f
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
private val _state = MutableStateFlow(AppStateModel())
val state: StateFlow<AppStateModel> = _state.asStateFlow()

private val _playbackPosition = MutableStateFlow(PlaybackPositionState())
val playbackPosition: StateFlow<PlaybackPositionState> = _playbackPosition.asStateFlow()

private val _spotifySyncStatus = MutableStateFlow<String?>(null)
val spotifySyncStatus: StateFlow<String?> = _spotifySyncStatus.asStateFlow()

private val preferences = application.getSharedPreferences("vybe_app_settings", Application.MODE_PRIVATE)

    // ───────────────────────── OFFLINE ML KIT LYRICS TRANSLATION STATE ─────────────────────────
    // Declared before init {} so background coroutines launched during init never race with initialization.
    private val lyricsTranslatorDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OfflineLyricsTranslator(application)
    }
    private val lyricsTranslator: OfflineLyricsTranslator
        get() = lyricsTranslatorDelegate.value

    private val _isLyricsTranslationEnabled = MutableStateFlow(
        preferences.getBoolean("lyrics_translation_enabled", false)
    )
    val isLyricsTranslationEnabled: StateFlow<Boolean> = _isLyricsTranslationEnabled.asStateFlow()

    private val _isRomanizationEnabled = MutableStateFlow(
        preferences.getBoolean("lyrics_romanize_enabled", true)
    )
    val isRomanizationEnabled: StateFlow<Boolean> = _isRomanizationEnabled.asStateFlow()

    private val _romanizedLyrics = MutableStateFlow<Map<Int, String>>(emptyMap())
    val romanizedLyrics: StateFlow<Map<Int, String>> = _romanizedLyrics.asStateFlow()

    private val _lyricsTranslationLanguage = MutableStateFlow(
        preferences.getString("lyrics_translation_lang", "en") ?: "en"
    )
    val lyricsTranslationLanguage: StateFlow<String> = _lyricsTranslationLanguage.asStateFlow()

    private val _translatedLyrics = MutableStateFlow<Map<Int, String>>(emptyMap())
    val translatedLyrics: StateFlow<Map<Int, String>> = _translatedLyrics.asStateFlow()

    private val _isTranslatingLyrics = MutableStateFlow(false)
    val isTranslatingLyrics: StateFlow<Boolean> = _isTranslatingLyrics.asStateFlow()

    private val _translationStatus = MutableStateFlow<String?>(null)
    val translationStatus: StateFlow<String?> = _translationStatus.asStateFlow()

    private val _translationError = MutableStateFlow<String?>(null)
    val translationError: StateFlow<String?> = _translationError.asStateFlow()

    private val _downloadedLanguageModels = MutableStateFlow<Set<String>>(emptySet())
    val downloadedLanguageModels: StateFlow<Set<String>> = _downloadedLanguageModels.asStateFlow()

    private val _downloadingLanguageModels = MutableStateFlow<Set<String>>(emptySet())
    val downloadingLanguageModels: StateFlow<Set<String>> = _downloadingLanguageModels.asStateFlow()

    private var lyricsTranslationJob: Job? = null
    private var romanizeJob: Job? = null
    private var lastTranslatedSourceLang: String? = null

init {
SpotifyExperimentalDataCleanup.clearOnce(application, preferences)
}

    // MediaController for connecting to VybeMediaService (for Spotify WebView notifications/Android Auto)
    private var mediaController: androidx.media3.session.MediaController? = null
    private var pendingControllerQueue: Triple<List<MediaItem>, Int, Long>? = null

    fun getMediaController(): androidx.media3.session.MediaController? = mediaController

    fun setMediaController(controller: androidx.media3.session.MediaController) {
        mediaController = controller
    }

    // Connect to VybeMediaService for Spotify WebView notifications and Android Auto
    private var mediaControllerJob: kotlinx.coroutines.Job? = null

    fun connectMediaController() {
        if (mediaController != null) return
        mediaControllerJob?.cancel()
        mediaControllerJob = viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val sessionToken = SessionToken(
                    app,
                    ComponentName(app, com.example.kilo.VybeMediaService::class.java)
                )
                val controllerFuture = MediaController.Builder(app, sessionToken).buildAsync()
                controllerFuture.addListener(
                    {
                        runCatching {
                            val controller = controllerFuture.get()
                            mediaController = controller
                            pendingControllerQueue?.let { (items, startIdx, startPosMs) ->
                                pendingControllerQueue = null
                                controller.setMediaItems(items, startIdx, startPosMs)
                                controller.volume = _state.value.outputVolume.takeIf { it > 0f } ?: 1.0f
                                controller.prepare()
                                controller.play()
                            }
                            Log.d("KiloViewModel", "MediaController connected to VybeMediaService")
                        }.onFailure { e ->
                            Log.e("KiloViewModel", "Failed to connect MediaController", e)
                        }
                    },
                    ContextCompat.getMainExecutor(app)
                )
            } catch (e: Exception) {
                Log.e("KiloViewModel", "Failed to connect MediaController", e)
            }
        }
    }

fun disconnectMediaController() {
mediaControllerJob?.cancel()
mediaController?.release()
mediaController = null
}

private val equalizerController = EqualizerController(preferences)
private val screenBackStack = ArrayDeque<ScreenNav>()
private val playlistAnalyzer = PlaylistAnalyzer()

private val tasteProfileStore = TasteProfileStore(application)
private val spotifyBanditRanker = SpotifyBanditRanker(tasteProfileStore)

private val smartShuffleEngine = SmartShuffleEngine(playlistAnalyzer, DiscoveryInjectionEngine())
private val discoveryFeedback = DiscoveryFeedbackManager(preferences)
private val smartShuffleRepository = SmartShuffleRepository(discoveryFeedback)
private val dailyMixEngine = DailyMixEngine(store = tasteProfileStore, ranker = spotifyBanditRanker)
private val contextProfiler = ContextProfiler()
private val dynamicMixRepository = DynamicMixRepository(preferences)
private val rediscoverEngine = RediscoverEngine(tasteProfileStore)
private val discoverWeeklyEngine = DiscoverWeeklyEngine(tasteProfileStore, spotifyBanditRanker)
private val rediscoverRepository = RediscoverRepository()
private val playlistRadioEngine = PlaylistRadioEngine()
private val radioRepository = RadioRepository()
private val continuationEngine = ContinuationEngine(store = tasteProfileStore, ranker = spotifyBanditRanker)
private val infiniteRadioManager = InfiniteRadioManager()
private val continuationQueueBuilder = ContinuationQueueBuilder(continuationEngine)
private val infiniteSessionManager = InfiniteSessionManager()
private val continuationRepository = ContinuationRepository()
private val jamManager = JamManager()
private val jamExporter = SessionExporter()
private val tasteCompatibility = CompatibilityCalculator()
private val sharedPlaylistBuilder = SharedPlaylistBuilder()
private val blendRepository = BlendRepository()
private val circleDNAEngine = CircleDNAEngine()
private val circleMixGenerator = CircleMixGenerator(circleDNAEngine)
private val circleRepository = CircleRepository()

private val favoriteListener: () -> Unit = {
_state.value = _state.value.copy(favoriteIds = Favorites.ids())
refreshCompanionFeatures()
}
private val driveRecapPreferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
if (key == "drive_recap_pending_v1" && prefs != null) {
_state.value = _state.value.copy(pendingDriveRecap = DriveRecapStore.pending(prefs))
}
}
private val crossfadePreferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
if (key == "harmony_crossfade_duration_ms" && prefs != null) {
_state.value = _state.value.copy(crossfadeDurationMs = prefs.getLong(key, CrossfadeSettings.DEFAULT_DURATION_MS))
}
}

private var searchJob: Job? = null
private var youtubePlaylistSearchJob: Job? = null
private var spotifyPlaylistSearchJob: Job? = null
private var playJob: Job? = null
/** Current track load request; avoids repeated taps restarting the same resolver work. */
private var pendingPlaybackTrackId: String? = null
private var pendingPlaybackStartedAtMs: Long = 0L
private var radioRecordingJob: Job? = null
private var videoJob: Job? = null
private var transitionPreloadedSongId: String? = null
private var pendingSeekStartedAtMs: Long? = null
private var pendingSeekTargetMs: Long = 0L
private var pendingSeekWasPlaying = false
private var pendingSeekDiscontinuity = false
private var voiceVolumeBeforeMute = 1f
private var homeLoadGeneration = 0
private var playlistLoadJob: Job? = null
private var officialPlaylistLoadJob: Job? = null
private var officialPlaylistsAttempted = false
private var playlistLoadAccountId: String? = null
private var companionFeatureGeneration = 0
private var companionFeatureJob: Job? = null
private var tripBuilderJob: Job? = null
private var browseCategoryJob: Job? = null
private var artistBrowseJob: Job? = null
private var djReorderJob: Job? = null
private var continuationJob: Job? = null
private var recognitionJob: Job? = null
private val djModeController = DjModeController()
private var browseCategoryGeneration = 0
private var browseRefreshCounter = 0
private val playlistSimilarityJobs = mutableSetOf<String>()
private var updateDownloadJob: Job? = null
private val updateDownloader by lazy { UpdateDownloader(getApplication<Application>()) }
private val earlyEndRetries = mutableSetOf<String>()
private var advertisedAudioEffectSessionId = C.AUDIO_SESSION_ID_UNSET
private val signaledListenIds = mutableSetOf<String>()
private var resumedLongTrackId: String? = null
private var lastLongTrackSavedAtMs: Long = 0L
private var homeRefreshSeedOffset: Int = 0
private var lastHomeRefreshMs: Long = 0L
private var preShuffleQueue: List<SongItemClean>? = null
private val smartShuffleInjectedSet = mutableSetOf<String>()
private val autoQueueInFlight = AtomicBoolean(false)
private val _autoQueueEnabled = MutableStateFlow(preferences.getBoolean("auto_queue_enabled", true))
val autoQueueEnabled: StateFlow<Boolean> = _autoQueueEnabled.asStateFlow()

private val player: ExoPlayer = PlayerHolder.get(application)

private val playbackListener = object : Player.Listener {
override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
val speed = playbackParameters.speed.coerceIn(0.5f, 2f)
if (_state.value.playbackSpeed != speed) {
_state.value = _state.value.copy(playbackSpeed = speed)
}
}

override fun onPlaybackStateChanged(playbackState: Int) {
val currentMediaId = player.currentMediaItem?.mediaId.orEmpty()
val radio = currentMediaId.startsWith("radio:")
Log.d(
if (radio) "KiloRadio" else "SeekBenchmark",
"state=${playbackStateName(playbackState)} mediaId=$currentMediaId position=${player.currentPosition}ms " +
"buffered=${(player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)}ms " +
"bandwidth=${PlayerHolder.estimatedBandwidthKbps()}kbps " +
"playWhenReady=${player.playWhenReady} isPlaying=${player.isPlaying}"
)
_state.value = _state.value.copy(
// IDLE with playWhenReady (and no terminal error) means an automatic recovery is preparing,
// not that the listener asked to pause.
isLoadingStream = player.playWhenReady && player.playerError == null &&
(playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE),
isPlaying = player.isPlaying
)
if (playbackState == Player.STATE_IDLE && (!player.playWhenReady || player.playerError != null)) {
pendingPlaybackTrackId = null
}
if (pendingPlaybackTrackId == currentMediaId &&
(playbackState == Player.STATE_READY ||
(playbackState == Player.STATE_IDLE && !player.playWhenReady))
) {
pendingPlaybackTrackId = null
}
if (playbackState == Player.STATE_READY) {
updateActiveCodecInfo()
val active = _state.value.activeSong
val nextSong = _state.value.playlist.getOrNull(_state.value.currentIndex + 1)
com.example.kilo.data.canvas.CanvasAhead.prefetch(
    getApplication(),
    active.videoId,
    nextSong?.videoId
) { vid ->
    fetchVideoStream(vid)?.let { stream ->
        com.example.kilo.data.canvas.CanvasAsset(
            videoUri = stream.videoUrl,
            streamHeaders = mapOf("User-Agent" to stream.userAgent),
            durationMs = active.durationMs
        )
    }
}
val trackKey = active.videoId.ifBlank { active.id }
val dur = if (player.duration > 0L) player.duration else active.durationMs
if (trackKey.isNotBlank() && dur > 900_000L && resumedLongTrackId != trackKey) {
resumedLongTrackId = trackKey
val savedPos = getSavedLongTrackPosition(trackKey)
if (savedPos in 5_000L until (dur * 0.95f).toLong() && player.currentPosition < 5_000L) {
MainThreadPlayerGateway.seekTo(savedPos)
}
}
}
if (playbackState == Player.STATE_ENDED) {
if (_state.value.sleepTimerTrackId != null) PlaybackSleepTimer.cancel()
val ended = _state.value.activeSong
clearSavedLongTrackPosition(ended.videoId.ifBlank { ended.id })
if (!ended.id.startsWith("karaoke_rec_") && !ended.album.equals("Karaoke Recording", ignoreCase = true)) {
    PlayedSongHistory.recordSignal(ended, "complete")
    PlayedSongHistory.record(ended)
    com.example.kilo.discovery.spark.SparkDiscoveryEngine.recordPositiveSignal(ended)
}
refreshCompanionFeatures()
refreshWeeklyRecap()
}
            updateAudioEffectSession(player.playWhenReady && playbackState in listOf(Player.STATE_BUFFERING, Player.STATE_READY))
            finishSeekMeasurementIfReady()
        }

override fun onPositionDiscontinuity(
oldPosition: Player.PositionInfo,
newPosition: Player.PositionInfo,
reason: Int
) {
if (reason == Player.DISCONTINUITY_REASON_SEEK) {
pendingSeekDiscontinuity = true
if (singManager.getKaraokeAudioProcessor().useAiStems) {
singManager.getKaraokeAudioProcessor().seekAiStemMs(newPosition.positionMs)
}
Log.d(
"SeekBenchmark",
"position discontinuity reason=SEEK from=${oldPosition.positionMs}ms " +
"to=${newPosition.positionMs}ms requested=${pendingSeekTargetMs}ms"
)
finishSeekMeasurementIfReady()
}
}

override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
val id = mediaItem?.mediaId?.takeIf(String::isNotBlank) ?: return
if (pendingPlaybackTrackId != null && pendingPlaybackTrackId != id) {
pendingPlaybackTrackId = null
}
val outgoingSong = _state.value.activeSong
if (transitionPreloadedSongId == id) transitionPreloadedSongId = null
PlayerHolder.setAnalysisMediaId(id)
if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
val previousSong = outgoingSong
val expectedMs = previousSong.durationMs
// currentPosMs is presentation state and may lag behind Media3 during
// a natural transition. The service samples the live playhead while
// audio is advancing; use it here so a full-length track is not
// mistaken for an early stream end and reloaded from the beginning.
val currentPositionMs = PlayerHolder.lastPlaybackPosition(
previousSong.videoId.ifBlank { previousSong.id }
)
// Do not treat catalog metadata as evidence that a stream ended early:
// _state.currentDurationMs is populated from the same catalog value,
// so comparing both values made this check effectively duplicate and
// caused short/mislabelled tracks to be replayed and then paused.
// Use only Media3's duration for the previous timeline window. If it is
// unknown, let the normal transition and player-error recovery proceed.
val previousIndex = _state.value.currentIndex
val timeline = player.currentTimeline
val observedDurationMs = if (
!timeline.isEmpty && previousIndex in 0 until timeline.windowCount
) {
timeline.getWindow(previousIndex, Timeline.Window()).durationMs
.takeIf { it != C.TIME_UNSET && it > 90_000L }
} else null
val endedMateriallyEarly = observedDurationMs != null &&
currentPositionMs < observedDurationMs * 0.75f
if (expectedMs > 90_000L && endedMateriallyEarly) {
Log.w(
"VybeVM",
"Early automatic track transition: ${previousSong.videoId} at ${currentPositionMs}ms; " +
"catalog duration=${expectedMs}ms Media3 duration=${observedDurationMs}ms"
)
PlaybackSleepTimer.retargetAfterTrackRetry(previousSong.videoId.ifBlank { previousSong.id }, id)
val previousIndex = _state.value.currentIndex
val resumePositionMs = currentPositionMs.coerceAtLeast(0L)
if (earlyEndRetries.add(previousSong.id)) {
// Rebuild the affected MediaSource on retry. Reusing the
// prepared queue here would keep its already-resolved URL,
// defeating the stream invalidation above.
PlaybackRepository.invalidateResolvedStream(previousSong.videoId.ifBlank { previousSong.id })
LosslessSource.invalidate(previousSong.videoId.ifBlank { previousSong.id })
FastStream.invalidate(previousSong.videoId)
loadTrack(
previousIndex,
autoPlay = true,
startPositionMs = resumePositionMs,
retryingEarlyEnd = true
)
return
} else {
// A second premature end should not strand playback on a paused
// retry item. Keep the already selected next queue item and let
// the normal transition handler continue autoplay.
earlyEndRetries.remove(previousSong.id)
Log.w(
"VybeVM",
"Track ended early again after retry; continuing queue at id=$id"
)
}
}
}
val stopAfterCurrentTrack = PlaybackSleepTimer.finishAfterTrackIfNeeded(id, acknowledgeStop = true)
val baseCurrent = _state.value
val appendedSessionSong = if (baseCurrent.playlist.none { it.videoId == id || it.id == id }) {
PlaybackRepository.song(id)?.takeUnless { id.startsWith("radio:") }
} else null
val current = if (appendedSessionSong != null) {
baseCurrent.copy(playlist = baseCurrent.playlist + appendedSessionSong)
} else baseCurrent
val metadata = mediaItem?.mediaMetadata
val mediaTitle = metadata?.title?.toString()?.trim().orEmpty()
val mediaArtist = metadata?.artist?.toString()?.trim().orEmpty()
val idx = current.playlist.indexOfFirst { it.videoId == id || it.id == id }
.takeIf { it >= 0 }
?: current.playlist.indexOfFirst {
mediaTitle.isNotBlank() && it.title.equals(mediaTitle, ignoreCase = true) &&
(mediaArtist.isBlank() || it.artist.equals(mediaArtist, ignoreCase = true))
}
if (idx >= 0 && current.playlist.size - idx <= 2) {
checkAndTriggerEndlessAutoQueue()
}
if (idx >= 0) {
prefetchNextStream(idx)
}
if (idx >= 0) {
val existing = current.playlist[idx]
val exact = if (mediaTitle.isNotBlank() && mediaArtist.isNotBlank()) {
existing.copy(
title = mediaTitle,
artist = mediaArtist,
album = metadata?.albumTitle?.toString()?.takeIf(String::isNotBlank) ?: existing.album,
coverUrl = metadata?.artworkUri?.toString()?.takeIf(String::isNotBlank) ?: existing.coverUrl,
durationMs = metadata?.durationMs?.takeIf { it > 0L } ?: existing.durationMs
)
} else existing
val updatedPlaylist = current.playlist.toMutableList().also { it[idx] = exact }
val updatedDownloads = current.downloadedSongs.map { if (it.id == exact.id) exact else it }
_state.value = current.copy(
playlist = updatedPlaylist,
downloadedSongs = updatedDownloads,
currentIndex = idx
)
}
val isRecItem = mediaItem.mediaId.startsWith("karaoke_rec_") ||
    mediaItem.mediaMetadata.albumTitle?.toString().equals("Karaoke Recording", ignoreCase = true)
if (!isRecItem) {
    SessionStore.record(mediaItem)
}
val curSong = _state.value.activeSong
val isLossless = curSong.codecInfo.contains("FLAC", ignoreCase = true) ||
    curSong.audioUrl.endsWith(".flac", ignoreCase = true) ||
    curSong.audioUrl.endsWith(".wav", ignoreCase = true)
val badge = when {
    isLossless -> "FLAC"
    curSong.id.startsWith("saavn_") -> "JioSaavn 320k"
    else -> "YTM Stream"
}
com.example.kilo.domain.audio.AudioUpscalerManager.configureForTrack(
    context = getApplication(),
    sourceBadge = badge,
    isLosslessNative = isLossless,
    sampleRateHz = if (isLossless) 96000 else 48000
)
        if (singManager.on.value || singSeparationJob?.isActive == true) {
            val activeSong = _state.value.activeSong
            val activeVid = activeSong.videoId.ifBlank { activeSong.id }
            val posMs = player.currentPosition.coerceAtLeast(0L)
            val durMs = (player.duration.takeIf { it > 0L } ?: activeSong.durationMs).coerceAtLeast(30_000L)
            singManager.getKaraokeAudioProcessor().totalTrackDurationMs = durMs
            singManager.getKaraokeAudioProcessor().setTrackContext(activeVid, posMs, player.currentTimeline)
            startSingStemSeparationIfAvailable(activeSong)
        }
        clearLyricsTranslationState()
        clearRomanizationState()
// An automatic transition preserves playback ONLY if the player already had active playWhenReady intent.
if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !stopAfterCurrentTrack && player.playWhenReady) {
    MainThreadPlayerGateway.play()
}
if (stopAfterCurrentTrack) {
MainThreadPlayerGateway.pause()
PlaybackSleepTimer.cancel()
}
if (!stopAfterCurrentTrack) maybeAppendInfiniteContinuation()
}

private fun maybeAppendInfiniteContinuation() {
val snapshot = _state.value
val currentId = player.currentMediaItem?.mediaId.orEmpty()
val currentIndex = player.currentMediaItemIndex
val itemCount = player.mediaItemCount
if (currentId.isBlank() || currentId.startsWith("radio:") || snapshot.repeatCurrentTrack ||
snapshot.sleepTimerTrackId != null || snapshot.djModeEnabled || itemCount < 3 ||
currentIndex < 0 || itemCount - currentIndex - 1 > 3 || snapshot.playlist.size < itemCount
) return
if (continuationJob?.isActive == true) return
if (!infiniteSessionManager.tryBeginAppend(snapshot.playlist)) return
continuationJob = viewModelScope.launch {
try {
val recent = withContext(Dispatchers.IO) { PlayedSongHistory.recentIds(days = 30) }
val blocked = snapshot.notRecommendedIds + infiniteSessionManager.appendedIds()
val additions = withContext(Dispatchers.Default) {
continuationQueueBuilder.build(
playlist = snapshot.playlist,
candidates = discoveryCatalog(snapshot),
seenIds = recent,
excludeIds = blocked
).filterNot { candidate ->
val id = discoveryKey(candidate)
snapshot.playlist.any { discoveryKey(it) == id }
}.take(10)
}
if (additions.isEmpty() || player.currentMediaItem?.mediaId != currentId || player.mediaItemCount != itemCount) {
infiniteSessionManager.failAppend()
return@launch
}
additions.forEach { LosslessSource.register(it) }
continuationRepository.put(currentId, additions)
MainThreadPlayerGateway.addMediaItems(additions.map { it.toMediaItem() })
val latest = _state.value
_state.value = latest.copy(playlist = latest.playlist + additions)
infiniteSessionManager.finishAppend(additions)
Log.i("KiloInfiniteDiscovery", "continuationAppended count=${additions.size} current=$currentId")
} catch (cancelled: CancellationException) {
infiniteSessionManager.failAppend()
throw cancelled
} catch (error: Throwable) {
infiniteSessionManager.failAppend()
Log.w("KiloInfiniteDiscovery", "Could not extend the active queue", error)
}
}
}

override fun onIsPlayingChanged(isPlaying: Boolean) {
Log.d("SeekBenchmark", "isPlaying=$isPlaying position=${player.currentPosition}ms")
finishSeekMeasurementIfReady()
_state.value = _state.value.copy(isPlaying = isPlaying)
if (isPlaying) {
val activeSong = _state.value.activeSong
if (!activeSong.id.startsWith("radio:")) LyricsManager.prefetch(activeSong)
prefetchNextStream(_state.value.currentIndex)
}
}

override fun onPlayerError(error: PlaybackException) {
val radio = player.currentMediaItem?.mediaId.orEmpty().startsWith("radio:")
Log.e(if (radio) "KiloRadio" else "SeekBenchmark", "player error ${error.errorCodeName} at ${player.currentPosition}ms", error)
val song = _state.value.activeSong
if (song.audioUrl.contains("upscaled_flac")) {
    val cur = _state.value
    val fallbackList = cur.playlist.map { item ->
        if (item.id == song.id) item.copy(audioUrl = "", isDownloaded = false, codecInfo = "") else item
    }
    _state.value = cur.copy(playlist = fallbackList, activeCodecBadge = "OPUS", activeCodecDetail = "Fallback stream")
    loadTrack(cur.currentIndex.coerceIn(0, (fallbackList.size - 1).coerceAtLeast(0)), autoPlay = true, startPositionMs = 0L)
    Toast.makeText(getApplication(), "FLAC decode unsupported on device — switched to stream", Toast.LENGTH_SHORT).show()
    return
}
if (_state.value.videoMode) {
    val pos = player.currentPosition.coerceAtLeast(0L)
    _state.value = _state.value.copy(videoMode = false, isLoadingStream = false)
    loadTrack(_state.value.currentIndex, autoPlay = true, startPositionMs = pos)
    Toast.makeText(getApplication(), "Video stream failed — switched to audio", Toast.LENGTH_SHORT).show()
    return
}
val trackId = song.videoId.ifBlank { song.id }
val retrying = player.playWhenReady && PlayerHolder.isRetrying(trackId)
pendingPlaybackTrackId = null
_state.value = _state.value.copy(isPlaying = false, isLoadingStream = retrying)
if (!retrying) {
viewModelScope.launch {
kotlinx.coroutines.delay(180L)
val activeId = _state.value.activeSong.let { it.videoId.ifBlank { it.id } }
val stillFailed = activeId == trackId &&
!player.isPlaying &&
player.playbackState == androidx.media3.common.Player.STATE_IDLE &&
!PlayerHolder.isRetrying(trackId)
if (stillFailed) {
Toast.makeText(getApplication(), "Couldn't play ${song.title}. Tap play to retry.", Toast.LENGTH_LONG).show()
}
}
}
}
}

private fun finishSeekMeasurementIfReady() {
val startedAt = pendingSeekStartedAtMs ?: return
if (!pendingSeekDiscontinuity || player.playbackState != Player.STATE_READY) return
if (pendingSeekWasPlaying && !player.isPlaying) return
Log.d(
"SeekBenchmark",
"seek complete target=${pendingSeekTargetMs}ms actual=${player.currentPosition}ms " +
"latency=${System.currentTimeMillis() - startedAt}ms " +
"buffered=${(player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)}ms"
)
pendingSeekStartedAtMs = null
pendingSeekDiscontinuity = false
}

private fun playbackStateName(state: Int): String = when (state) {
Player.STATE_IDLE -> "IDLE"
Player.STATE_BUFFERING -> "BUFFERING"
Player.STATE_READY -> "READY"
Player.STATE_ENDED -> "ENDED"
else -> "UNKNOWN($state)"
}

init {
LyricsRepository.loadProviderOrder(application)
LyricsManager.initialize(application)
PlayedSongHistory.init(application)
Favorites.init(application)
Favorites.addListener(favoriteListener)
SessionStore.init(application)
DriveRecapStore.init(application)
preferences.registerOnSharedPreferenceChangeListener(driveRecapPreferenceListener)
preferences.registerOnSharedPreferenceChangeListener(crossfadePreferenceListener)
        FastStream.warmUp()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                YtRepo.prewarmPlaybackConnections()
                val warmupId = SessionStore.load()?.let { restored ->
                    restored.items.getOrNull(restored.index)?.mediaId
                }?.takeIf { it.isNotBlank() && !it.startsWith("radio:") }
                    ?: HomeCache.get().firstOrNull()?.songs?.firstOrNull { it.videoId.isNotBlank() }?.videoId
                if (!warmupId.isNullOrBlank()) {
                    YtRepo.prefetchStreamUrl(warmupId)
                }
            }
        }
player.addListener(playbackListener)
PlaybackSleepTimer.attach(player)

val savedSkin = SkinTheme.values().getOrElse(preferences.getInt("active_skin", 0)) { SkinTheme.SUNSET_GLASS }
val savedCustomizations = UI_CUSTOMIZATION_OPTIONS.associate { option ->
option.key to preferences.getBoolean("ui_${option.key}", option.enabledByDefault)
}.toMutableMap().apply { if (savedSkin.glassLocked) put("glassPanels", true) }
if (savedSkin.glassLocked && !preferences.getBoolean("ui_glassPanels", true)) {
preferences.edit().putBoolean("ui_glassPanels", true).apply()
}
val cachedHomeShelves = HomeCache.initialize(application)
_state.value = _state.value.copy(
isSetupComplete = preferences.getBoolean(
"setup_complete",
preferences.getInt("setup_step", -1) >= 7
),
setupStep = preferences.getInt("setup_step", 0).coerceIn(0, 3),
downloadDirectoryUri = preferences.getString("download_directory_uri", null),
downloadedSongs = loadDownloadedSongs(),
uiCustomizations = savedCustomizations,
homeLayoutId = normalizeHomeLayoutId(preferences.getString("home_layout_id", "balanced")),
customHomeSectionOrder = run {
val saved = preferences.getString("custom_home_section_order", null).orEmpty()
.split(',').filter { it in HOME_SECTION_OPTIONS.map(HomeSectionOption::id) }.distinct()
saved + DEFAULT_HOME_SECTION_ORDER.filterNot { it in saved }
},
hiddenHomeSections = (preferences.getStringSet("hidden_home_sections", emptySet()) ?: emptySet())
.intersect(HOME_SECTION_OPTIONS.mapTo(mutableSetOf(), HomeSectionOption::id)),
homeShelves = cachedHomeShelves,
homeMixSource = preferences.getString("home_mix_source", "kilo") ?: "kilo",
quickPicks = cachedHomeShelves.firstOrNull()?.songs?.takeIf { it.isNotEmpty() } ?: emptyList(),
selectedPlayerStyleId = preferences.getString("player_style_id", PLAYER_STYLE_PRESETS.first().id) ?: PLAYER_STYLE_PRESETS.first().id,
customPlayerAccent = loadCustomPlayerAccent(preferences),
selectedMood = preferences.getString("discovery_mood", "Discover") ?: "Discover",
moodSuggestion = preferences.getString("auto_mood_last", null)?.let { mood ->
MoodSuggestion(mood, preferences.getString("auto_mood_reason", "") ?: "")
},
listenerProfile = ProfileEngine.load(preferences),
showPersonalizationWizard = preferences.getBoolean(
"personalization_pending_${preferences.getString("active_account_id", "1") ?: "1"}",
preferences.getBoolean("personalization_pending", false)
),
accountsList = loadAccounts(),
activeAccountId = preferences.getString("active_account_id", "1") ?: "1",
savedPlaylists = loadSavedPlaylists(),
pendingDriveRecap = DriveRecapStore.pending(preferences),
favoriteIds = Favorites.ids(),
radioFavorites = RadioStationStore.load(application, "radio_favorites"),
radioRecentStations = RadioStationStore.load(application, "radio_recent_stations"),
customRadioStations = RadioStationStore.load(application, "radio_custom_stations"),
lastRadioStation = RadioStationStore.loadLast(application),
notRecommendedIds = preferences.getStringSet("not_recommended_ids", emptySet())?.toSet() ?: emptySet(),
notForCurrentMoodIds = MoodTrackFeedbackStore.hiddenIds(
preferences, preferences.getString("discovery_mood", "Discover") ?: "Discover"
),
activeSkin = savedSkin,
themeGlowIntensity = preferences.getFloat("theme_glow_intensity", 0.70f).coerceIn(0f, 1f),
themeFrostMode = preferences.getInt("theme_frost_mode", 1).coerceIn(0, 2),
themeOledBlack = preferences.getBoolean("theme_oled_black", false),
themeCornerPreset = preferences.getInt("theme_corner_preset", -1).coerceIn(-1, 2),
themeCompactDensity = preferences.getBoolean("theme_compact_density", false),
displayName = preferences.getString("display_name", "") ?: "",
autoMixEnabled = preferences.getBoolean("auto_mix_enabled", false),
crossfadeDurationMs = preferences.getLong("harmony_crossfade_duration_ms", CrossfadeSettings.DEFAULT_DURATION_MS),
autoConnectCar = preferences.getBoolean("auto_connect_car_enabled", true),
autoLayoutMode = normalizeAutoLayoutMode(preferences.getString("auto_layout_mode", AUTO_LAYOUT_MODES.first())),
autoPlayOnCarConnect = preferences.getBoolean("auto_play_car_connect", false),
pauseForCalls = preferences.getBoolean("pause_for_calls", true),
playbackSpeed = preferences.getFloat("playback_speed", 1f).coerceIn(0.5f, 2f),
outputVolume = preferences.getFloat("player_output_volume", 1f).coerceIn(0f, 1f),
skipSilenceEnabled = preferences.getBoolean("skip_silence_enabled", false),
repeatCurrentTrack = preferences.getBoolean("repeat_current_track", false),
djModeEnabled = preferences.getBoolean("dj_mode_enabled", false),
autoHealStreamGuardEnabled = preferences.getBoolean("auto_heal_stream_guard_enabled", true),
autoSkipUnplayableEnabled = preferences.getBoolean("auto_skip_unplayable_enabled", true),
androidAutoPreservationEnabled = preferences.getBoolean("android_auto_preservation_enabled", true),
autoResumeOnCarConnect = preferences.getBoolean("auto_resume_on_car_connect", false),
preserveQueueOnCarDisconnect = preferences.getBoolean("preserve_queue_on_car_disconnect", true),
sleepTimerMinutes = PlaybackSleepTimer.state.value.minutes,
sleepTimerEndsAtMs = PlaybackSleepTimer.state.value.endsAtElapsedRealtimeMs,
sleepTimerTrackId = PlaybackSleepTimer.state.value.afterTrackMediaId,
radioSleepTimerMinutes = PlaybackSleepTimer.state.value.minutes.takeIf { PlaybackSleepTimer.state.value.setFromRadio },
filterMatureContent = preferences.getBoolean("filter_mature_content", true),
streamingQuality = AudioQualityPreset.fromPreference(preferences.getString("streaming_quality", "Auto")).label,
downloadQuality = AudioQualityPreset.fromPreference(preferences.getString("download_quality", "Auto")).label,
losslessSourceUrl = LosslessSource.root(application),
losslessSourceProvider = LosslessSource.provider(application),
losslessSourceEnabled = LosslessSource.isEnabled(application),
losslessSourceHasToken = LosslessSource.hasToken(application),
losslessSourceStatus = preferences.getString("lossless_source_status", "Optional: connect a compatible FLAC source") ?: "Optional: connect a compatible FLAC source",
showUpdateTour = preferences.getString("last_seen_tour_version", null) != "3.6.0",
)
runCatching { MainThreadPlayerGateway.setPlaybackSpeed(_state.value.playbackSpeed) }
.onFailure { Log.w("VybeVM", "Could not restore playback speed", it) }
runCatching { MainThreadPlayerGateway.setVolume(_state.value.outputVolume) }
.onFailure { Log.w("VybeVM", "Could not restore player volume", it) }
runCatching { MainThreadPlayerGateway.setSkipSilenceEnabled(_state.value.skipSilenceEnabled) }
.onFailure { Log.w("VybeVM", "Could not restore silence skipping", it) }
PlayerHolder.setDjAnalysisEnabled(_state.value.djModeEnabled)
PlayerHolder.setAnalysisMediaId(player.currentMediaItem?.mediaId.orEmpty())
PlayerHolder.setAnalysisResultListener {
if (_state.value.djModeEnabled) reorderDjQueueFromAnalysis()
}
viewModelScope.launch {
PlaybackSleepTimer.state.collect { timer ->
_state.value = _state.value.copy(
sleepTimerMinutes = timer.minutes,
sleepTimerEndsAtMs = timer.endsAtElapsedRealtimeMs,
sleepTimerTrackId = timer.afterTrackMediaId,
radioSleepTimerMinutes = timer.minutes.takeIf { timer.setFromRadio }
)
}
}
preferences.edit().putString("auto_layout_mode", _state.value.autoLayoutMode).apply()
val savedRegion = preferences.getString("music_region_code", "AUTO") ?: "AUTO"
YtRepo.setRegionCode(savedRegion)
val startupTab = preferences.getString("default_startup_tab", "HOME") ?: "HOME"
val startupScreen = when (startupTab) {
"EXPLORE" -> ScreenNav.EXPLORE
"LIBRARY" -> ScreenNav.LIBRARY
else -> ScreenNav.HOME
}
_state.value = _state.value.copy(
musicRegionCode = savedRegion,
shakeToShuffleEnabled = preferences.getBoolean("shake_to_shuffle_enabled", false),
dataSaverMobileEnabled = preferences.getBoolean("data_saver_mobile_enabled", false),
defaultStartupTab = startupTab,
bottomDockStyle = preferences.getString("bottom_dock_style", "CAPSULE") ?: "CAPSULE",
showTabLabels = preferences.getBoolean("show_tab_labels", true),
singLyricSizeSp = preferences.getInt("sing_lyric_size_sp", 24),
singWaveformRingEnabled = preferences.getBoolean("sing_waveform_ring_enabled", true),
autoQueueEnabled = _autoQueueEnabled.value,
customSpotifyClientId = SpotifyCustomOAuth.getSavedClientId(application),
customSpotifyOAuthConnected = SpotifyCustomOAuth.isConnected(application),
currentScreen = startupScreen
)
lastHomeRefreshMs = System.currentTimeMillis()
refreshWeeklyRecap()

restorePendingUpdateDownload()

try {
NewPipe.init(
NewPipeDownloader(
OkHttpClient.Builder()
.connectTimeout(10, TimeUnit.SECONDS)
.readTimeout(20, TimeUnit.SECONDS)
.build()
)
)
} catch (e: Exception) {
Log.e("VybeVM", "NewPipe init failed", e)
}

val existingCookies = try {
CookieManager.getInstance().getCookie("https://music.youtube.com") ?: ""
} catch (_: Exception) {
""
}
if (existingCookies.contains("SAPISID") || existingCookies.contains("__Secure-3PAPISID")) {
YtRepo.userAuthCookie = existingCookies
val activeAccount = _state.value.accountsList.firstOrNull { it.id == _state.value.activeAccountId }
if (activeAccount != null && activeAccount.cookie != existingCookies) {
val updatedAccounts = _state.value.accountsList.map {
if (it.id == activeAccount.id) it.copy(cookie = existingCookies) else it
}
persistAccounts(updatedAccounts, activeAccount.id)
_state.value = _state.value.copy(accountsList = updatedAccounts)
}
_state.value = _state.value.copy(isLoggedIn = true, userAuthCookie = existingCookies)
}

if (!YtRepo.userAuthCookie.contains("SAPISID") &&
!YtRepo.userAuthCookie.contains("__Secure-3PAPISID")
) {
val savedCookie = _state.value.accountsList.firstOrNull { it.id == _state.value.activeAccountId }?.cookie.orEmpty()
if (savedCookie.contains("SAPISID") || savedCookie.contains("__Secure-3PAPISID")) {
YtRepo.userAuthCookie = savedCookie
_state.value = _state.value.copy(isLoggedIn = true, userAuthCookie = savedCookie)
}
}

loadHome()
loadYoutubeMusicPlaylists()
loadSpotifyPlaylists()
loadSpotifyNewReleases()
loadSpotifyFeaturedPlaylists()
loadSpotifyCategories()
loadSpotifyLibrary()
refreshDownloadedLanguageModels()
if (_state.value.downloadDirectoryUri != null) scanDownloadedFolder(showMessage = false)
OfflineFailoverCoordinator.mainUiActive = true
com.example.kilo.networkmonitor.NetworkHealthMonitor.start(getApplication())

viewModelScope.launch {
delay(1_200L)
checkForUpdatesIfDue()
// Split-Plane v3.9.0: ONNX (MDX-Net / Spleeter) is lazy-loaded ONLY when Live Mashup Deck
// or Sing Mode opens to keep cold startup and idle RAM lean.
}

viewModelScope.launch {
while (true) {
if (player.isPlaying) {
val realDur = if (player.duration > 0) player.duration else _state.value.currentDurationMs
val safeDur = realDur.coerceAtLeast(1L)
val pos = player.currentPosition.coerceAtLeast(0L)
_playbackPosition.value = PlaybackPositionState(
    positionMs = pos,
    durationMs = realDur,
    progress = (pos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
)
if (!_state.value.isPlaying || _state.value.currentDurationMs != realDur) {
    _state.value = _state.value.copy(
        isPlaying = true,
        currentDurationMs = realDur
    )
}
val songId = _state.value.activeSong.id
val trackKey = _state.value.activeSong.videoId.ifBlank { songId }
if (_state.value.activeCodecBadge.isBlank()) {
updateActiveCodecInfo()
}
if (realDur > 900_000L && trackKey.isNotBlank()) {
val nowMs = System.currentTimeMillis()
if (pos >= (realDur * 0.95f).toLong()) {
clearSavedLongTrackPosition(trackKey)
} else if (pos > 5_000L && nowMs - lastLongTrackSavedAtMs >= 5_000L) {
lastLongTrackSavedAtMs = nowMs
saveLongTrackPosition(trackKey, pos)
}
}
if (pos >= 30_000L && signaledListenIds.add(songId)) {
val song = _state.value.activeSong
if (!song.id.startsWith("karaoke_rec_") && !song.album.equals("Karaoke Recording", ignoreCase = true)) {
PlayedSongHistory.record(song)
PlayedSongHistory.recordSignal(song, "listen", pos.toFloat())
refreshCompanionFeatures()
}
}
val playlist = _state.value.playlist
val nextSong = playlist.getOrNull((_state.value.currentIndex + 1).mod(playlist.size.coerceAtLeast(1)))
if (nextSong != null && nextSong.id != songId && pos >= (realDur * 0.8f).toLong() && transitionPreloadedSongId != nextSong.id) {
transitionPreloadedSongId = nextSong.id
TransitionPreloader.prepare(application, _state.value.activeSong, nextSong)
prefetchNextStream(_state.value.currentIndex)
}
}
delay(220) // ~4.5 Hz seekbar update throttle during active playback
}
}
}

private fun startPlaybackService() {
runCatching {
val app = getApplication<Application>()
ContextCompat.startForegroundService(app, Intent(app, VybeMediaService::class.java))
}
}

private fun prefetchStream(videoId: String) {
if (videoId.isBlank()) return
if (isMeteredMobileDataSaverActive()) return
// Route every caller through the same bounded scheduler as service-level
// look-ahead so a queue transition cannot launch duplicate cache writers.
QueuePreloader.enqueue(getApplication(), listOf(videoId))
}

    private fun prefetchNextStream(index: Int) {
        val songs = _state.value.playlist
        if (songs.size < 2 || isMeteredMobileDataSaverActive()) return

        val activeBufferedMs = player.bufferedPosition - player.currentPosition
        if (player.playbackState != Player.STATE_READY || activeBufferedMs < 10_000L) {
            Log.d("KiloPlayback", "prefetchNextStream suspended (active track buffering or buffer < 10s: ${activeBufferedMs}ms)")
            return
        }

        val nextIndex = (index + 1) % songs.size
        val nextSong = songs.getOrNull(nextIndex) ?: return
        LosslessSource.register(nextSong)
        val vid = nextSong.videoId.ifBlank { nextSong.id }.trim()
        if (vid.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            YtRepo.prefetchStreamUrl(vid)
        }
        QueuePreloader.enqueue(getApplication(), listOf(vid))
    }

fun reloadHome() = loadHome()
fun playFromAssistantQuery(query: String) {
val cleanQuery = query.trim()
if (cleanQuery.isBlank()) return
viewModelScope.launch {
val state = _state.value
val matches = withContext(Dispatchers.IO) { YtRepo.searchSongs(cleanQuery) }.ifEmpty {
state.downloadedSongs.filter { song ->
song.title.contains(cleanQuery, ignoreCase = true) ||
song.artist.contains(cleanQuery, ignoreCase = true) ||
"${song.artist} ${song.title}".contains(cleanQuery, ignoreCase = true)
}
}
val playable = matches.filter { it.videoId.isNotBlank() || it.isDownloaded }
val selected = playable.firstOrNull()
if (selected != null) {
playSongFromShelf(selected, playable, selectionSource = "phone_search")
} else {
Toast.makeText(getApplication(), "No matching song found", Toast.LENGTH_SHORT).show()
}
}
}

fun loadOfficialPlaylists(force: Boolean = false) {
if (!force && officialPlaylistsAttempted) return
if (_state.value.isLoadingOfficialPlaylists) return
officialPlaylistsAttempted = true
officialPlaylistLoadJob?.cancel()
_state.value = _state.value.copy(isLoadingOfficialPlaylists = true)
officialPlaylistLoadJob = viewModelScope.launch {
val shelves = withContext(Dispatchers.IO) {
runCatching { YtRepo.fetchOfficialPlaylistShelves() }
.onFailure { Log.w("VybeVM", "Could not load YouTube Music Explore playlists", it) }
.getOrDefault(emptyList())
}
_state.value = _state.value.copy(
officialPlaylistShelves = shelves,
isLoadingOfficialPlaylists = false
)
Log.i("VybeVM", "YouTube Music Explore playlists loaded shelves=${shelves.size}")
}
}

fun openOfficialPlaylists() {
loadOfficialPlaylists()
setScreen(ScreenNav.OFFICIAL_PLAYLISTS)
}

private fun loadYoutubeMusicPlaylists(force: Boolean = false) {
val snapshot = _state.value
val accountId = snapshot.activeAccountId
val cookie = YtRepo.userAuthCookie
val hasAuthCookie = cookie.contains("SAPISID") || cookie.contains("__Secure-3PAPISID")
if (!snapshot.isLoggedIn || !hasAuthCookie) {
_state.value = _state.value.copy(isLoadingYoutubeMusicPlaylists = false)
return
}
if (!force && playlistLoadAccountId == accountId &&
(snapshot.youtubeMusicPlaylists.isNotEmpty() || snapshot.isLoadingYoutubeMusicPlaylists)
) return

playlistLoadJob?.cancel()
playlistLoadAccountId = accountId
_state.value = _state.value.copy(isLoadingYoutubeMusicPlaylists = true)
playlistLoadJob = viewModelScope.launch {
val playlists = withContext(Dispatchers.IO) {
runCatching { YtRepo.fetchUserPlaylists() }
.onFailure { Log.w("VybeVM", "Could not load YouTube Music library playlists", it) }
.getOrDefault(emptyList())
}
if (_state.value.activeAccountId != accountId || YtRepo.userAuthCookie != cookie) return@launch
playlistLoadAccountId = accountId
_state.value = _state.value.copy(
youtubeMusicPlaylists = playlists,
isLoadingYoutubeMusicPlaylists = false
)
Log.i("VybeVM", "YouTube Music library playlists loaded account=$accountId count=${playlists.size}")
}
}

/**
* Loads Spotify user playlists
*/
fun loadSpotifyPlaylists(force: Boolean = false) {
val snapshot = _state.value
if (!snapshot.spotifyLoggedIn) return
if (!force && (snapshot.spotifyPlaylists.isNotEmpty() || snapshot.isLoadingSpotifyPlaylists)) return

_state.value = _state.value.copy(isLoadingSpotifyPlaylists = true)
viewModelScope.launch {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val playlists = withContext(Dispatchers.IO) {
runCatching { provider.fetchUserPlaylists(50) }
.onFailure { Log.w("VybeVM", "Could not load Spotify playlists", it) }
.getOrDefault(emptyList())
}
_state.value = _state.value.copy(
spotifyPlaylists = playlists,
isLoadingSpotifyPlaylists = false
)
Log.i("VybeVM", "Spotify playlists loaded count=${playlists.size}")
}
}

/**
* Expands a Spotify playlist to show all tracks
*/
fun expandSpotifyPlaylist(playlist: SpotifyPlaylistSummary) {
_state.value = _state.value.copy(
expandedSpotifyPlaylist = SpotifyPlaylistDetail(
id = playlist.id,
name = playlist.name,
coverUrl = playlist.coverUrl,
tracks = emptyList()
),
isLoadingSpotifyPlaylistTracks = true
)
viewModelScope.launch {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val hybridTracks = withContext(Dispatchers.IO) {
runCatching { provider.fetchPlaylistTracks(playlist.id, 200) }
.onFailure { Log.w("VybeVM", "Could not load Spotify playlist tracks", it) }
.getOrDefault(emptyList())
}
val tracks = hybridTracks.map { hybridToSongItemClean(it) }
_state.value = _state.value.copy(
expandedSpotifyPlaylist = SpotifyPlaylistDetail(
id = playlist.id,
name = playlist.name,
coverUrl = playlist.coverUrl,
tracks = tracks
),
isLoadingSpotifyPlaylistTracks = false
)
Log.i("VybeVM", "Spotify playlist expanded: ${playlist.name} with ${tracks.size} tracks")
}
}

/**
* Converts HybridTrack to SongItemClean for UI display
*/
private fun hybridToSongItemClean(track: HybridTrack): SongItemClean {
return SongItemClean(
id = track.rawId,
videoId = "", // Spotify tracks don't have video IDs
playlistId = "",
albumBrowseId = "",
title = track.title,
artist = track.artist,
album = track.album,
coverUrl = track.coverUrl,
themeColor = 0xFF1DB954L, // Spotify green
durationMs = track.durationMs,
isExplicit = track.isExplicit,
spotifyTrackId = track.rawId
)
}

/**
* Collapses the expanded Spotify playlist
*/
fun collapseSpotifyPlaylist() {
_state.value = _state.value.copy(
expandedSpotifyPlaylist = null,
isLoadingSpotifyPlaylistTracks = false
)
}

/**
* Loads Spotify new releases for home feed
*/
fun loadSpotifyNewReleases(force: Boolean = false) {
val snapshot = _state.value
if (!snapshot.spotifyLoggedIn) return
if (!force && (snapshot.spotifyNewReleases.isNotEmpty() || snapshot.isLoadingSpotifyNewReleases)) return

_state.value = _state.value.copy(isLoadingSpotifyNewReleases = true)
viewModelScope.launch {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val hybridTracks = withContext(Dispatchers.IO) {
runCatching { provider.fetchNewReleases(20) }
.onFailure { Log.w("VybeVM", "Could not load Spotify new releases", it) }
.getOrDefault(emptyList())
}
val tracks = hybridTracks.map { hybridToSongItemClean(it) }
_state.value = _state.value.copy(
spotifyNewReleases = tracks,
isLoadingSpotifyNewReleases = false
)
Log.i("VybeVM", "Spotify new releases loaded count=${tracks.size}")
}
}

/**
* Loads Spotify featured playlists for home feed
*/
fun loadSpotifyFeaturedPlaylists(force: Boolean = false) {
val snapshot = _state.value
if (!snapshot.spotifyLoggedIn) return
if (!force && (snapshot.spotifyFeaturedPlaylists.isNotEmpty() || snapshot.isLoadingSpotifyFeaturedPlaylists)) return

_state.value = _state.value.copy(isLoadingSpotifyFeaturedPlaylists = true)
viewModelScope.launch {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val playlists = withContext(Dispatchers.IO) {
runCatching { provider.fetchFeaturedPlaylists(10) }
.onFailure { Log.w("VybeVM", "Could not load Spotify featured playlists", it) }
.getOrDefault(emptyList())
}
_state.value = _state.value.copy(
spotifyFeaturedPlaylists = playlists,
isLoadingSpotifyFeaturedPlaylists = false
)
Log.i("VybeVM", "Spotify featured playlists loaded count=${playlists.size}")
}
}

/**
* Loads Spotify categories for home feed
*/
fun loadSpotifyCategories(force: Boolean = false) {
val snapshot = _state.value
if (!snapshot.spotifyLoggedIn) return
if (!force && (snapshot.spotifyCategories.isNotEmpty() || snapshot.isLoadingSpotifyCategories)) return

_state.value = _state.value.copy(isLoadingSpotifyCategories = true)
viewModelScope.launch {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val categories = withContext(Dispatchers.IO) {
runCatching { provider.fetchCategories(20) }
.onFailure { Log.w("VybeVM", "Could not load Spotify categories", it) }
.getOrDefault(emptyList())
}
_state.value = _state.value.copy(
spotifyCategories = categories,
isLoadingSpotifyCategories = false
)
Log.i("VybeVM", "Spotify categories loaded count=${categories.size}")
}
}

/**
* Loads playlists for a specific Spotify category
*/
fun loadSpotifyCategoryPlaylists(category: SpotifyCategorySummary) {
val snapshot = _state.value
if (!snapshot.spotifyLoggedIn) return

_state.value = _state.value.copy(
selectedSpotifyCategory = category,
spotifyCategoryPlaylists = emptyList(),
isLoadingSpotifyCategoryPlaylists = true
)
viewModelScope.launch {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val playlists = withContext(Dispatchers.IO) {
runCatching { provider.fetchCategoryPlaylists(category.id, 20) }
.onFailure { Log.w("VybeVM", "Could not load Spotify category playlists", it) }
.getOrDefault(emptyList())
}
_state.value = _state.value.copy(
spotifyCategoryPlaylists = playlists,
isLoadingSpotifyCategoryPlaylists = false
)
Log.i("VybeVM", "Spotify category playlists loaded for ${category.name} count=${playlists.size}")
}
}

/**
* Clears the selected Spotify category and returns to category browsing
*/
fun clearSpotifyCategory() {
_state.value = _state.value.copy(
selectedSpotifyCategory = null,
spotifyCategoryPlaylists = emptyList(),
isLoadingSpotifyCategoryPlaylists = false
)
}

/**
* Opens a Spotify album detail view
*/
fun openSpotifyAlbum(album: SpotifyAlbumSummary) {
val current = _state.value.currentScreen
if (current != ScreenNav.SPOTIFY_ALBUM_DETAIL) screenBackStack.addLast(current)
_state.value = _state.value.copy(
selectedSpotifyAlbum = album,
currentScreen = ScreenNav.SPOTIFY_ALBUM_DETAIL
)
}

/**
* Opens a Spotify playlist detail view
*/
fun openSpotifyPlaylist(playlist: SpotifyPlaylistSummary) {
val current = _state.value.currentScreen
if (current != ScreenNav.SPOTIFY_PLAYLIST_DETAIL) screenBackStack.addLast(current)
_state.value = _state.value.copy(
selectedSpotifyPlaylist = playlist,
currentScreen = ScreenNav.SPOTIFY_PLAYLIST_DETAIL
)
}

private fun loadHome() {
viewModelScope.launch {
try {
val generation = ++homeLoadGeneration
_state.value = _state.value.copy(isSearching = _state.value.homeShelves.isEmpty())
val launchNumber = preferences.getInt("home_launch_number", 0) + 1
preferences.edit().putInt("home_launch_number", launchNumber).apply()
val profile = _state.value.listenerProfile
val signalArtists = withContext(Dispatchers.IO) { PlayedSongHistory.recommendationArtists() }
val baseInterests = (Favorites.songs() + signalArtists.map { artist ->
SongItemClean(id = "artist:$artist", title = "", artist = artist, album = "", coverUrl = "", themeColor = 0xFFFF7043L)
} + profile.followedArtists.map { artist ->
SongItemClean(id = "followed:$artist", title = "", artist = artist, album = "", coverUrl = "", themeColor = 0xFFFF7043L)
})
.filter { it.artist.isNotBlank() }
.groupingBy { it.artist.trim() }
.eachCount()
.entries.sortedByDescending { it.value }.map { it.key }.distinct()
val discoveryThemes = listOf("new indie artists", "fresh alternative songs", "new electronic music", "rising pop songs", "underground R&B discoveries")
val selectedValue = _state.value.selectedMood
val selectedDiscovery = selectedValue.takeUnless { it.equals("Discover", ignoreCase = true) }
val activeMood = if (selectedDiscovery != null) selectedDiscovery.takeIf { it in PERSONALIZATION_MOODS }
else if (selectedValue.equals("Discover", ignoreCase = true)) null else profile.favoriteMoods.firstOrNull()
val moodSpecificExclusions = activeMood?.let { MoodTrackFeedbackStore.hiddenIds(preferences, it) }.orEmpty()
val activeGenre = if (selectedDiscovery != null) selectedDiscovery.takeIf { it in PERSONALIZATION_GENRES }
else if (selectedValue.equals("Discover", ignoreCase = true)) null else profile.favoriteGenres.firstOrNull()
val moodSeeds = activeMood?.let { mood ->
MoodRecommendationEngine.candidateSeeds(
mood = mood,
favoriteGenres = profile.favoriteGenres,
preferredArtists = baseInterests,
preferredLanguages = profile.favoriteLanguages,
limit = 6
)
}.orEmpty()
val genreSeeds = activeGenre?.let { genre ->
MoodRecommendationEngine.genreCandidateSeeds(
genre = genre,
preferredArtists = baseInterests,
preferredLanguages = profile.favoriteLanguages,
limit = 5
)
}.orEmpty()
val moodQueries = moodSeeds.map { it.query }
val genreQueries = genreSeeds.map { it.query }
val recommendationQueries = when {
activeMood != null -> moodQueries.take(3)
activeGenre != null -> genreQueries.take(3)
baseInterests.isNotEmpty() -> listOf("songs like ${baseInterests[(launchNumber - 1) % baseInterests.size]}")
else -> listOf(discoveryThemes[(launchNumber - 1) % discoveryThemes.size])
}
val freshThemes = listOf("new music releases", "new indie artists", "fresh alternative songs", "new electronic music", "rising pop songs", "underground R&B discoveries", "new regional music", "emerging artists")
val freshQueries = when {
activeMood != null -> moodQueries.drop(3).take(3).ifEmpty { moodQueries.takeLast(2) }
activeGenre != null -> genreQueries.drop(3).take(2).ifEmpty { genreQueries.takeLast(1) }
else -> listOf(freshThemes[(launchNumber - 1) % freshThemes.size])
}
val hasPersonalizedInterest = baseInterests.isNotEmpty() || selectedDiscovery != null ||
profile.favoriteMoods.isNotEmpty() || profile.favoriteGenres.isNotEmpty()

// Check source mode to determine which providers to use
val sourceMode = HybridSourceRegistry.getSourceMode(getApplication())
val includeYouTube = sourceMode != HybridSourceRegistry.SOURCE_MODE_SPOTIFY_ONLY
val includeSpotify = sourceMode != HybridSourceRegistry.SOURCE_MODE_YOUTUBE_ONLY

val loadResult = coroutineScope {
// Launch YouTube Home, Spotify, Similar, Fresh, and History ALL in parallel for fast Home loads
val homeTask = async(Dispatchers.IO) {
if (includeYouTube) YtRepo.fetchHomeCatalog(maxPages = 2) else HomeCatalogFetch(emptyList(), false)
}
val spotifyTask = async(Dispatchers.IO) {
if (includeSpotify && _state.value.spotifyLoggedIn) {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
provider.fetchHomeRecommendations(25)
} else emptyList<HybridTrack>()
}
val similarTask = async<List<Pair<String, List<SongItemClean>>>>(Dispatchers.IO) {
if (!hasPersonalizedInterest) emptyList() else {
val queryResults = coroutineScope {
recommendationQueries.map { query ->
async(Dispatchers.IO) {
query to runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList())
}
}.awaitAll()
}
activeGenre?.let { genre ->
queryResults.map { (query, results) -> query to filterGenreTitleMatches(results, genre) }
} ?: queryResults
}
}
val freshTask = async<List<Pair<String, List<SongItemClean>>>>(Dispatchers.IO) {
val queryResults = coroutineScope {
freshQueries.map { query ->
async(Dispatchers.IO) {
query to runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList())
}
}.awaitAll()
}
activeGenre?.let { genre ->
queryResults.map { (query, results) -> query to filterGenreTitleMatches(results, genre) }
} ?: queryResults
}
val historyTask = async(Dispatchers.IO) {
val history = Triple(PlayedSongHistory.ids(), PlayedSongHistory.discoveredIds(), PlayedSongHistory.discoveredButUnplayed())
history to PlayedSongHistory.listeningEvents()
}
val completeTask = async(Dispatchers.IO) { PlayedSongHistory.isHomeCatalogComplete() }
val fetched = homeTask.await()
val spotifyTracks = spotifyTask.await()
if (generation == homeLoadGeneration && fetched.shelves.isNotEmpty()) {
val firstCatalogShelves = fetched.shelves.asSequence()
.map { shelf -> shelf.copy(songs = shelf.songs.take(10)) }
.filter { it.songs.isNotEmpty() }
.take(12)
.toList()
if (firstCatalogShelves.isNotEmpty()) {
withContext(Dispatchers.IO) { HomeCache.set(firstCatalogShelves) }
val firstPicks = firstCatalogShelves.firstOrNull()?.songs.orEmpty()
_state.value = _state.value.copy(
homeShelves = firstCatalogShelves,
quickPicks = firstPicks,
isSearching = false
)
// At most ten distinct tracks are warmed ahead of a tap.
prepareVisibleTracks(firstCatalogShelves.flatMap { it.songs }.take(10), "home_initial")
}
}
Triple(
fetched,
historyTask.await() to completeTask.await(),
similarTask.await() to freshTask.await() to spotifyTracks
)
}
val fetched = loadResult.first
if (generation != homeLoadGeneration) return@launch
val (historyState, recentEvents) = loadResult.second.first
val spotifyTracks = loadResult.third.second
val playedBefore = historyState.first
val discoveredBefore = historyState.second
val dormantDiscovered = historyState.third
val alreadyComplete = loadResult.second.second
val similarSearchResults = loadResult.third.first.first
val freshSearchResults = loadResult.third.first.second
val rawSimilarResults = similarSearchResults.flatMap { it.second }
val rawFreshResults = freshSearchResults.flatMap { it.second }
val retrievalGenres = when {
activeMood != null -> moodCandidateGenreHints(similarSearchResults + freshSearchResults, moodSeeds)
activeGenre != null -> moodCandidateGenreHints(similarSearchResults + freshSearchResults, genreSeeds)
else -> emptyMap()
}
val homeSongs = fetched.shelves.flatMap { it.songs }
val recommendationMood = activeMood ?: activeGenre ?: profile.favoriteMoods.firstOrNull() ?: "Discover"
val recommendationState = _state.value
var personalizedHomeOrder: Map<String, Int> = emptyMap()
val (similarResults, freshResults) = if (activeMood != null || activeGenre != null) {
val likedSongs = withContext(Dispatchers.IO) { Favorites.songs() }
val moodOrdered = rankMoodSongs(
(rawSimilarResults + rawFreshResults).distinctBy { it.videoId.ifBlank { it.id } },
activeMood ?: activeGenre.orEmpty(), recommendationState, recentEvents, likedSongs,
retrievalGenres, targetGenre = activeGenre
)
val positions = moodOrdered.mapIndexed { index, song -> song.id to index }.toMap()
personalizedHomeOrder = positions
fun orderByMood(candidates: List<SongItemClean>) = candidates.withIndex()
.sortedWith(compareBy<IndexedValue<SongItemClean>> { positions[it.value.id] ?: Int.MAX_VALUE }.thenBy { it.index })
.map { it.value }
orderByMood(rawSimilarResults) to orderByMood(rawFreshResults)
} else {
val likedSongs = withContext(Dispatchers.IO) { Favorites.songs() }
val homeRanked = rankHomeFeedSongs(
candidates = rawSimilarResults + rawFreshResults + homeSongs,
snapshot = recommendationState,
events = recentEvents,
likedSongs = likedSongs
)
personalizedHomeOrder = homeRanked.mapIndexed { index, song -> song.id to index }.toMap()
fun orderByHome(candidates: List<SongItemClean>) = candidates.withIndex()
.sortedWith(
compareBy<IndexedValue<SongItemClean>> { personalizedHomeOrder[it.value.id] ?: Int.MAX_VALUE }
.thenBy { it.index }
)
.map { it.value }
orderByHome(rawSimilarResults) to orderByHome(rawFreshResults)
}
val recentSkippedIds = recentEvents.asSequence()
.filter { it.action == "skip" && System.currentTimeMillis() - it.atMs < 30L * 24L * 60L * 60L * 1000L }
.map { it.trackId }
.filter(String::isNotBlank)
.toSet()
val blockedIds = playedBefore + _state.value.notRecommendedIds + recentSkippedIds + moodSpecificExclusions
fun acceptable(song: SongItemClean) = song.videoId.isNotBlank() &&
setOf(song.id, song.videoId).filter(String::isNotBlank).none { it in blockedIds } &&
(!_state.value.filterMatureContent || !song.isExplicit)

val shelfLimit = when (profile.discoveryLevel) {
"Conservative" -> 10
"Explorer" -> 24
"Adventurer" -> 30
else -> 20
}
val similarSongs = similarResults.asSequence()
.filter(::acceptable)
.distinctBy { it.id }
.take(shelfLimit).toList()
val similarIds = similarSongs.mapTo(mutableSetOf()) { it.id }
val discoveryScopeIds = if (activeMood != null || activeGenre != null) {
freshResults.mapTo(mutableSetOf()) { it.id }
} else null
val discoveredSongs = dormantDiscovered.asSequence()
.filter(::acceptable)
.filter { discoveryScopeIds == null || it.id in discoveryScopeIds }
.filter { it.id !in similarIds }
.distinctBy { it.id }
.sortedWith(compareBy<SongItemClean> { personalizedHomeOrder[it.id] ?: Int.MAX_VALUE }
.thenBy { it.title.lowercase(Locale.ROOT) })
.take(shelfLimit).toList()
val discoveredIds = (discoveredBefore + discoveredSongs.map { it.id }).toSet()
val freshSongs = (freshResults + homeSongs).asSequence()
.filter(::acceptable)
.filter { it.id !in discoveredIds && it.id !in similarIds }
.distinctBy { it.id }
.sortedWith(compareBy<SongItemClean> { personalizedHomeOrder[it.id] ?: Int.MAX_VALUE }
.thenBy { it.title.lowercase(Locale.ROOT) })
.take(shelfLimit + 4).toList()

val shelves = buildList {
if (similarSongs.isNotEmpty()) add(HomeShelf(
if (activeMood != null) "For your $activeMood mood" else if (activeGenre != null) "For your $activeGenre" else "Similar to your favorites",
similarSongs,
false
))
if (discoveredSongs.isNotEmpty()) add(HomeShelf("Spotted, Not Started", discoveredSongs, false))
if (freshSongs.isNotEmpty()) add(HomeShelf("First Encounters", freshSongs, false))

// Dynamic personalized recommendations (YouTube Shorts style) - NEW
val dynamicRecommendations = withContext(Dispatchers.IO) {
val moodPrefs = if (activeMood != null) {
SmartMoodEngine.profile(activeMood)?.let { p -> p.genres.associate { it to 1f } } ?: emptyMap()
} else if (activeGenre != null) {
mapOf(activeGenre to 1f)
} else {
profile.favoriteGenres.associate { it to 0.8f } + profile.favoriteMoods.associate { it to 0.6f }
}
val artistPrefs = profile.followedArtists.map { it.trim().lowercase(Locale.ROOT) }.toSet() +
baseInterests.map { it.trim().lowercase(Locale.ROOT) }.toSet()

val discoveryMode = when (profile.discoveryLevel) {
"Conservative" -> "conservative"
"Adventurer", "Explorer" -> "explorer"
else -> "balanced"
}

PlayedSongHistory.getPersonalizedRecommendations(
limit = shelfLimit,
excludeIds = blockedIds,
moodProfile = moodPrefs,
genrePreferences = moodPrefs.keys.toSet(),
artistPreferences = artistPrefs,
discoveryMode = discoveryMode
)
}

if (dynamicRecommendations.isNotEmpty()) {
add(HomeShelf("Your Daily Mix", dynamicRecommendations, false))
}

// Add Spotify recommendations shelf if Spotify is enabled and source mode allows
if (includeSpotify && spotifyTracks.isNotEmpty()) {
val spotifySongs = spotifyTracks.map { hybridToSongItemClean(it) }
.filter { it.id !in blockedIds }
.filter { !_state.value.filterMatureContent || !it.isExplicit }
.take(shelfLimit)
.toList()
if (spotifySongs.isNotEmpty()) {
add(HomeShelf("Spotify • For You", spotifySongs, false))
}
}

if (isEmpty() && alreadyComplete) {
// Familiar tracks are a failsafe only after a complete Home catalog scan.
val familiar = (SessionStore.recentSongs() + Favorites.songs())
.asSequence()
.filter { song -> song.videoId.isNotBlank() && song.id !in _state.value.notRecommendedIds &&
(!_state.value.filterMatureContent || !song.isExplicit) }
.distinctBy { it.id }
.sortedBy { it.title.lowercase(Locale.ROOT) }
.take(20).toList()
if (familiar.isNotEmpty()) add(HomeShelf("Familiar favorites", familiar, false))
}
}
val followedArtistKeys = profile.followedArtists
.map(String::trim)
.filter(String::isNotBlank)
.mapTo(mutableSetOf()) { it.lowercase(Locale.ROOT) }
val followedArtistSongs = if (followedArtistKeys.isEmpty()) emptyList() else {
(similarResults + freshResults + homeSongs).asSequence()
.filter(::acceptable)
.filter { it.artist.trim().lowercase(Locale.ROOT) in followedArtistKeys }
.distinctBy { it.id }
.take(shelfLimit)
.toList()
}
val recentlyPlayedSongs = SessionStore.recentSongs().asSequence()
.filter { it.videoId.isNotBlank() || it.isDownloaded }
.filter { it.id !in _state.value.notRecommendedIds }
.distinctBy { it.id }
.take(shelfLimit)
.toList()
val likedSongs = Favorites.songs().asSequence()
.filter { it.videoId.isNotBlank() || it.isDownloaded }
.filter { it.id !in _state.value.notRecommendedIds }
.filter { !_state.value.filterMatureContent || !it.isExplicit }
.distinctBy { it.id }
.take(shelfLimit)
.toList()
val reservedShelfTitles = (shelves.map { it.title.lowercase(Locale.ROOT) } +
listOf("artist orbit", "replay lane", "heartline")).toMutableSet()
fun memorableShelfTitle(sourceTitle: String): String {
val normalized = sourceTitle.trim().lowercase(Locale.ROOT)
val base = when {
normalized.contains("quick pick") -> "Quick Sparks"
normalized.contains("listen again") || normalized.contains("recent") -> "Back in Rotation"
normalized.contains("new release") || normalized.contains("new music") -> "New-Wave Radar"
normalized.contains("trend") || normalized.contains("popular") || normalized.contains("top hit") -> "What's Moving"
normalized.contains("album") -> "Album Orbit"
normalized.contains("mood") -> "Mood Routes"
normalized.contains("radio") -> "KILO On Air"
normalized.contains("similar") || normalized.contains("because you") || normalized.contains("for you") || normalized.contains("mix") -> "KILO Frequency"
else -> "KILO \u2022 ${sourceTitle.trim().take(34)}"
}
var title = base
var edition = 2
while (!reservedShelfTitles.add(title.lowercase(Locale.ROOT))) {
title = "$base \u00B7 Vol. $edition"
edition++
}
return title
}
val additionalHomeShelves = buildList {
fetched.shelves.forEach { sourceShelf ->
val sourceTitle = sourceShelf.title.trim()
val sourceKey = sourceTitle.lowercase(Locale.ROOT)
val isRotationShelf = sourceKey.contains("listen again") || sourceKey.contains("recent")
if (sourceTitle.isBlank() || sourceKey in shelves.map { it.title.lowercase(Locale.ROOT) } ||
sourceKey.contains("discovered, not played") || sourceKey.contains("on the radar")
) return@forEach
val songs = sourceShelf.songs.asSequence()
// A rotation row is a song shelf: don't present album or
// playlist cards there as if they were directly playable tracks.
.filter { song ->
if (isRotationShelf) song.videoId.isNotBlank()
else song.videoId.isNotBlank() || song.playlistId.isNotBlank() ||
song.albumBrowseId.isNotBlank() || song.isDownloaded
}
.filter { song -> song.id !in _state.value.notRecommendedIds }
.filter { song -> !_state.value.filterMatureContent || !song.isExplicit }
.distinctBy { it.id }
.take(shelfLimit + 6)
.toList()
if (songs.isNotEmpty() && (songs.size >= 2 || sourceShelf.isList || songs.any { it.playlistId.isNotBlank() })) {
add(HomeShelf(memorableShelfTitle(sourceTitle), songs, sourceShelf.isList || songs.any { it.playlistId.isNotBlank() }))
}
if (size >= 12) return@buildList
}
}
val displayShelves = buildList {
addAll(shelves)
if (followedArtistSongs.size >= 2) add(HomeShelf("Artist Orbit", followedArtistSongs, false))
if (recentlyPlayedSongs.size >= 2) add(HomeShelf("Replay Lane", recentlyPlayedSongs, false))
if (likedSongs.size >= 2) add(HomeShelf("Heartline", likedSongs, false))
addAll(additionalHomeShelves)
}.distinctBy { it.title.trim().lowercase(Locale.ROOT) }
val similarShelfSongs = shelves.firstOrNull { it.title.startsWith("For your ") || it.title == "Similar to your favorites" }?.songs.orEmpty()
val discoveredShelfSongs = shelves.firstOrNull { it.title == "Spotted, Not Started" }?.songs.orEmpty()
val freshShelfSongs = shelves.firstOrNull { it.title == "First Encounters" }?.songs.orEmpty()
withContext(Dispatchers.IO) {
if (fetched.complete) PlayedSongHistory.markHomeCatalogComplete()
PlayedSongHistory.markDiscovered(homeSongs, "home_catalog")
PlayedSongHistory.markDiscovered(similarShelfSongs, "similar")
PlayedSongHistory.markDiscovered(discoveredShelfSongs, "discovered")
PlayedSongHistory.markDiscovered(freshShelfSongs, "fresh")
runCatching {
PlayedSongHistory.markShown(shelves.flatMap { it.songs }.distinctBy { it.videoId.ifBlank { it.id } }.take(100), "home")
}.onFailure { Log.w("KiloHomeFeed", "Could not persist Home impressions", it) }
}
withContext(Dispatchers.IO) { HomeCache.set(displayShelves) }
val all = shelves.flatMap { it.songs }.filter { it.videoId.isNotEmpty() }.distinctBy { it.id }
val picks = shelves.firstOrNull()?.songs.orEmpty()
val canAdoptHomeQueue = player.currentMediaItem == null && !player.isPlaying
_state.value = _state.value.copy(
homeShelves = displayShelves,
quickPicks = picks,
playlist = if (canAdoptHomeQueue) all else _state.value.playlist,
currentIndex = if (canAdoptHomeQueue) 0 else _state.value.currentIndex,
isSearching = false
)
prepareVisibleTracks(displayShelves.flatMap { it.songs }.take(10), "home")
refreshCompanionFeatures(
candidateSongs = all + homeSongs + dormantDiscovered + _state.value.downloadedSongs,
events = recentEvents
)
all.take(4).forEach { song ->
LosslessSource.register(song)
song.videoId.takeIf(String::isNotBlank)?.let(::prefetchStream)
}
} catch (c: CancellationException) {
throw c
} catch (t: Throwable) {
Log.e("VybeVM", "loadHome failed", t)
_state.value = _state.value.copy(isSearching = false, isRefreshingHome = false)
}
}
}
private fun refreshCompanionFeatures(
candidateSongs: List<SongItemClean>? = null,
events: List<ListeningEvent>? = null
) {
companionFeatureJob?.cancel()
val generation = ++companionFeatureGeneration
val current = _state.value
val catalog = (candidateSongs ?: (
current.homeShelves.flatMap { it.songs } + current.playlist + current.downloadedSongs +
current.quickPicks + current.searchResults
))
.asSequence()
.filter { it.id.isNotBlank() && it.videoId.isNotBlank() }
.distinctBy { it.id }
.take(300)
.toList()
smartShuffleRepository.updateCatalog(catalog)
if (catalog.isEmpty()) {
rediscoverRepository.save(emptyList())
_state.value = current.copy(
companionSongs = emptyList(),
journeyPreviews = emptyList(),
soundDna = null,
discoveryRadarSections = emptyList(),
timeCapsules = emptyList(),
dailyMixes = emptyList(),
rediscoverPicks = emptyList()
)
return
}

        companionFeatureJob = viewModelScope.launch {
            val rawListeningEvents = events ?: withContext(Dispatchers.IO) {
                PlayedSongHistory.listeningEvents()
            }
            val recentlyPlayedIds = withContext(Dispatchers.IO) { PlayedSongHistory.recentIds(days = 14) }
            val stateForFeatures = _state.value
            val likedIds = stateForFeatures.favoriteIds
            val downloadedIds = stateForFeatures.downloadedSongs.mapTo(mutableSetOf()) { it.id }
            val listeningEvents = withContext(Dispatchers.Default) {
                val mapped = rawListeningEvents.map { event ->
                    if (event.language.isBlank()) event.copy(language = CompanionFeatureAdapter.languageOf(event.title)) else event
                }
                // Update taste profile store off the main thread
                mapped.forEach { event ->
                    val isLiked = likedIds.contains(event.trackId)
                    tasteProfileStore.recordInteraction(event, isLiked = isLiked)
                }
                mapped
            }
            val profile = CompanionFeatureAdapter.profile(
                stateForFeatures.listenerProfile,
                likedIds,
                downloadedIds
            )
val snapshot = withContext(Dispatchers.Default) {
runCatching {
val tracks = CompanionFeatureAdapter.tracks(catalog, listeningEvents, likedIds, downloadedIds)
val context = contextProfiler.profile(listeningEvents).copy(activeMood = stateForFeatures.selectedMood)
val discoveryProfile = profile.copy(
excludedTrackIds = profile.excludedTrackIds + discoveryFeedback.neverRecommendIds() + discoveryFeedback.removedIds()
)
val generatedMixes = dailyMixEngine.generate(catalog, listeningEvents, context, discoveryProfile).map { generated ->
val cached = dynamicMixRepository.cached(generated.id, catalog, context.nowMs)
?.filterNot { discoveryKey(it) in discoveryProfile.excludedTrackIds || it.id in discoveryProfile.excludedTrackIds }
if (!cached.isNullOrEmpty()) generated.copy(songs = cached)
else generated.also(dynamicMixRepository::save)
}.toMutableList()

val dwTracks = discoverWeeklyEngine.generate(catalog, recentlyPlayedIds)
if (dwTracks.isNotEmpty()) {
generatedMixes.add(
0, DiscoveryMix(
id = "discover_weekly",
title = "Discover Weekly",
subtitle = "Your weekly mixtape of fresh finds",
songs = dwTracks,
generatedAtMs = context.nowMs
)
)
}
CompanionFeatureSnapshot(
songs = catalog,
journeys = JourneyEngine.previews(tracks, profile, context, limit = 6),
soundDna = SoundDNAEngine.analyze(listeningEvents, profile),
radar = DiscoveryRadar.build(tracks, listeningEvents, profile, perSection = 8),
capsules = TimeMachine.capsules(listeningEvents),
dailyMixes = generatedMixes,
rediscoverPicks = rediscoverEngine.build(catalog, listeningEvents, recentlyPlayedIds, context.nowMs)
)
}.onFailure { Log.w("KiloCompanion", "Could not refresh local music insights", it) }.getOrNull()
}
if (generation != companionFeatureGeneration || snapshot == null) return@launch
val lastPlayed = SessionStore.recentSongs().firstOrNull() ?: _state.value.activeSong.takeIf { it.videoId.isNotBlank() }
val becauseSongs = withContext(Dispatchers.IO) {
val vid = lastPlayed?.videoId?.takeIf { it.isNotBlank() }
if (vid != null) runCatching { YtRepo.fetchRadioContinuation(vid) }.getOrDefault(emptyList()) else emptyList()
}
val nowMs = System.currentTimeMillis()
val isStale = lastHomeRefreshMs > 0L && (nowMs - lastHomeRefreshMs > 2L * 60L * 60L * 1000L)
val explore = if (isStale || homeRefreshSeedOffset > 0) 0.40 else 0.20
val sections = withContext(Dispatchers.Default) {
HomeFeedBuilder.build(
catalog = snapshot.songs,
homeShelves = _state.value.homeShelves,
recentSongs = SessionStore.recentSongs(),
likedSongs = Favorites.songs(),
savedPlaylists = _state.value.savedPlaylists,
listeningEvents = listeningEvents,
dailyMixes = snapshot.dailyMixes,
rediscoverPicks = snapshot.rediscoverPicks,
lastPlayedSong = lastPlayed,
becauseYouPlayedSongs = becauseSongs,
topArtists = (_state.value.listenerProfile.followedArtists.toList() + snapshot.soundDna?.topArtists.orEmpty()),
ranker = spotifyBanditRanker,
store = tasteProfileStore,
seedOffset = homeRefreshSeedOffset,
exploreRatio = explore,
nowMs = nowMs
)
}
            withContext(Dispatchers.IO) { rediscoverRepository.save(snapshot.rediscoverPicks) }
_state.value = _state.value.copy(
companionSongs = snapshot.songs,
journeyPreviews = snapshot.journeys,
soundDna = snapshot.soundDna,
discoveryRadarSections = snapshot.radar,
timeCapsules = snapshot.capsules,
dailyMixes = snapshot.dailyMixes,
rediscoverPicks = snapshot.rediscoverPicks,
homeFeedSections = sections,
isRefreshingHome = false
)
}
}

fun refreshHomeFeed(forceRotate: Boolean = true) {
val startMs = System.currentTimeMillis()
if (forceRotate) homeRefreshSeedOffset++
lastHomeRefreshMs = startMs
_state.value = _state.value.copy(isRefreshingHome = true)
Log.i("KiloFeedTiming", "shelf=home_refresh action=start forceRotate=$forceRotate seed=$homeRefreshSeedOffset")
loadHome()
refreshCompanionFeatures()
}

fun setAutoQueueEnabled(enabled: Boolean) {
preferences.edit().putBoolean("auto_queue_enabled", enabled).apply()
_autoQueueEnabled.value = enabled
_state.value = _state.value.copy(autoQueueEnabled = enabled)
if (enabled) checkAndTriggerEndlessAutoQueue()
}

fun cycleShuffleMode() {
val current = _state.value
val queue = current.playlist
if (queue.size <= 1) return
val curIdx = current.currentIndex.coerceIn(0, queue.lastIndex)
val currentSong = queue[curIdx]

when (current.shuffleMode) {
ShuffleModeState.OFF -> {
preShuffleQueue = queue
val upcoming = queue.drop(curIdx + 1).shuffled()
val newQueue = queue.take(curIdx + 1) + upcoming
applyReorderedUpcomingQueue(curIdx, newQueue)
_state.value = _state.value.copy(playlist = newQueue, shuffleMode = ShuffleModeState.SHUFFLE)
}
ShuffleModeState.SHUFFLE -> {
val base = preShuffleQueue ?: queue
val upcomingUser = queue.drop(curIdx + 1)
val seedIds = (listOf(currentSong) + upcomingUser.take(3)).map(::discoveryKey).toSet()
val existingKeys = (queue.map(::discoveryKey) + smartShuffleInjectedSet).toSet()
val candidates = discoveryCatalog(current).filterNot { discoveryKey(it) in existingKeys }
val rankedRecs = spotifyBanditRanker.rankCandidates(candidates, seedIds, exploreRatio = 0.35)
val interleaved = mutableListOf<SongItemClean>()
var recIdx = 0
upcomingUser.forEachIndexed { i, song ->
interleaved.add(song)
if ((i + 1) % 3 == 0 && recIdx < rankedRecs.size) {
val rec = rankedRecs[recIdx++]
smartShuffleInjectedSet.add(discoveryKey(rec))
interleaved.add(rec)
}
}
val newQueue = queue.take(curIdx + 1) + interleaved
if (preShuffleQueue == null) preShuffleQueue = base
applyReorderedUpcomingQueue(curIdx, newQueue)
_state.value = _state.value.copy(
playlist = newQueue,
shuffleMode = ShuffleModeState.SMART_SHUFFLE,
smartShuffleInjectedIds = smartShuffleInjectedSet.toSet()
)
}
ShuffleModeState.SMART_SHUFFLE -> {
val restored = (preShuffleQueue ?: queue.filterNot { discoveryKey(it) in smartShuffleInjectedSet })
.filterNot { discoveryKey(it) == discoveryKey(currentSong) }
val newQueue = listOf(currentSong) + restored
smartShuffleInjectedSet.clear()
preShuffleQueue = null
applyReorderedUpcomingQueue(0, newQueue)
_state.value = _state.value.copy(
playlist = newQueue,
currentIndex = 0,
shuffleMode = ShuffleModeState.OFF,
smartShuffleInjectedIds = emptySet()
)
}
}
}

private fun applyReorderedUpcomingQueue(currentIdx: Int, newQueue: List<SongItemClean>) {
MainThreadPlayerGateway.dispatch("phone", "shuffle_reorder", queueMutation = true) { activePlayer ->
val count = activePlayer.mediaItemCount
if (count > currentIdx + 1) {
activePlayer.removeMediaItems(currentIdx + 1, count)
}
val upcomingItems = newQueue.drop(currentIdx + 1).map { it.toMediaItem() }
if (upcomingItems.isNotEmpty()) {
activePlayer.addMediaItems(upcomingItems)
}
}
}

fun checkAndTriggerEndlessAutoQueue() {
if (!_autoQueueEnabled.value) return
if (player.repeatMode == Player.REPEAT_MODE_ONE || _state.value.repeatCurrentTrack) return
val current = _state.value
if (current.playlist.isEmpty()) return
if (current.playlist.size - current.currentIndex > 2) return
if (!autoQueueInFlight.compareAndSet(false, true)) return

viewModelScope.launch(Dispatchers.IO) {
try {
val recentPlayed = PlayedSongHistory.recentIds(days = 1)
val skippedIds = PlayedSongHistory.listeningEvents(200)
.filter { it.action == "skip" && it.listenedMs < 30_000L }
.map { it.trackId }
.toSet()
val excluded = current.notRecommendedIds + skippedIds + discoveryFeedback.neverRecommendIds()
val nextTracks = continuationEngine.generate(
playlist = current.playlist.takeLast(3),
catalog = discoveryCatalog(current),
playedRecently = recentPlayed,
excluded = excluded,
count = 10
)
if (nextTracks.isNotEmpty()) {
withContext(Dispatchers.Main) {
val latest = _state.value
val existingKeys = latest.playlist.mapTo(mutableSetOf(), ::discoveryKey)
val fresh = nextTracks.filterNot { discoveryKey(it) in existingKeys }
if (fresh.isNotEmpty()) {
MainThreadPlayerGateway.addMediaItems(fresh.map { it.toMediaItem() })
_state.value = latest.copy(playlist = latest.playlist + fresh)
}
}
}
} finally {
autoQueueInFlight.set(false)
}
}
}

private fun discoveryCatalog(snapshot: AppStateModel = _state.value): List<SongItemClean> =
(snapshot.homeShelves.flatMap { it.songs } + snapshot.quickPicks + snapshot.curatedForYou +
snapshot.somethingNew + snapshot.companionSongs + snapshot.searchResults + snapshot.savedPlaylists.flatMap { it.songs } +
snapshot.downloadedSongs + snapshot.playlist)
.asSequence().filter { it.id.isNotBlank() && (it.videoId.isNotBlank() || it.isDownloaded) }
.distinctBy(::discoveryKey).take(500).toList()

fun playDailyMix(mixId: String) {
val mix = _state.value.dailyMixes.firstOrNull { it.id == mixId } ?: return
val first = mix.songs.firstOrNull() ?: run {
Toast.makeText(getApplication(), "This mix is still learning your library.", Toast.LENGTH_SHORT).show()
return
}
playSongFromShelf(first, mix.songs, "phone_daily_mix:${mix.id}")
}

fun playRediscoverPick(pickId: String) {
val pick = _state.value.rediscoverPicks.firstOrNull { it.id == pickId } ?: return
val first = pick.songs.firstOrNull() ?: return
playSongFromShelf(first, pick.songs, "phone_rediscover:${pick.id}")
}

fun startSmartShuffle(playlistTracks: List<SongItemClean>? = null, playlistName: String? = null) {
val snapshot = _state.value
val activeQueue = snapshot.playlist.filter { it.videoId.isNotBlank() || it.isDownloaded }
.takeIf { player.currentMediaItem != null && it.size > 1 }
val source = playlistTracks?.filter { it.videoId.isNotBlank() || it.isDownloaded }
?: activeQueue
?: snapshot.savedPlaylists.firstOrNull { it.songs.isNotEmpty() }?.songs
?: snapshot.homeShelves.firstOrNull { it.songs.isNotEmpty() }?.songs.orEmpty()
if (source.isEmpty()) {
Toast.makeText(getApplication(), "Open a playlist or play some music first.", Toast.LENGTH_SHORT).show()
return
}
viewModelScope.launch {
val recentlyPlayed = withContext(Dispatchers.IO) { PlayedSongHistory.recentIds(days = 30) }
val blocked = snapshot.notRecommendedIds + discoveryFeedback.neverRecommendIds() +
discoveryFeedback.removedIds() + recentlyPlayed
smartShuffleRepository.updateCatalog(discoveryCatalog(snapshot))
val expanded = withContext(Dispatchers.Default) {
smartShuffleEngine.build(source, smartShuffleRepository.allowedCandidates(), blocked, playlistName ?: "smart-shuffle", discoveryFeedback.keptIds())
}
if (expanded.isEmpty()) return@launch
val sourceIds = source.mapTo(mutableSetOf(), ::discoveryKey)
val injected = expanded.filterNot { discoveryKey(it) in sourceIds }
playSongFromShelf(expanded.first(), expanded, "phone_smart_shuffle")
_state.value = _state.value.copy(
smartShuffleDiscoveries = injected,
infiniteDiscoveryStatus = playlistName?.let { "Smart Shuffle is on for $it." }
?: "Smart Shuffle added fresh tracks between your playlist songs."
)
}
}

fun startSmartShuffleFromPlaylist(playlist: SongItemClean) {
val playlistId = playlist.playlistId
if (playlistId.isBlank()) {
Toast.makeText(getApplication(), "This playlist does not have a playable source.", Toast.LENGTH_SHORT).show()
return
}
viewModelScope.launch {
val tracks = withContext(Dispatchers.IO) {
runCatching { YtRepo.fetchPlaylistTracks(playlistId) }
.onFailure { Log.w("KiloSmartShuffle", "Could not load playlist before shuffle", it) }
.getOrDefault(emptyList())
}
if (tracks.isEmpty()) {
Toast.makeText(getApplication(), "Could not load tracks for ${playlist.title}.", Toast.LENGTH_SHORT).show()
return@launch
}
startSmartShuffle(tracks, playlist.title)
}
}

fun startPlaylistRadio() {
val snapshot = _state.value
val activeQueue = snapshot.playlist.filter { it.videoId.isNotBlank() || it.isDownloaded }
val hasActivePlaybackQueue = player.currentMediaItem != null && activeQueue.size >= 2
val seed = activeQueue.takeIf { hasActivePlaybackQueue }
?: snapshot.savedPlaylists.firstOrNull { it.songs.size >= 2 }?.songs
?: activeQueue
if (seed.isEmpty()) {
Toast.makeText(getApplication(), "Save or start a playlist to build its radio.", Toast.LENGTH_SHORT).show()
return
}
viewModelScope.launch {
val candidates = discoveryCatalog(snapshot).filterNot {
it.id in snapshot.notRecommendedIds || it.videoId in snapshot.notRecommendedIds ||
it.id in discoveryFeedback.neverRecommendIds() || it.videoId in discoveryFeedback.neverRecommendIds()
}
val radio = withContext(Dispatchers.Default) { playlistRadioEngine.start(seed, candidates) }
val radioSessionId = seed.take(3).joinToString("|") { discoveryKey(it) }.ifBlank { "playlist-radio" }
radioRepository.save(radioSessionId, radio)
infiniteRadioManager.remember(radioSessionId, radio)
val first = radio.firstOrNull() ?: return@launch
playSongFromShelf(first, radio, "phone_playlist_radio")
_state.value = _state.value.copy(infiniteDiscoveryStatus = "Playlist Radio is playing from your playlist’s sound.")
}
}

private fun companionProfileFor(accountId: String, snapshot: AppStateModel): CompanionProfile {
val listener = if (accountId == snapshot.activeAccountId) snapshot.listenerProfile else ProfileEngine.load(preferences, accountId)
val liked = if (accountId == snapshot.activeAccountId) snapshot.favoriteIds else emptySet()
return CompanionFeatureAdapter.profile(listener, liked, emptySet())
}

fun startTasteMerge() {
val snapshot = _state.value
val other = snapshot.accountsList.firstOrNull { it.id != snapshot.activeAccountId }
if (other == null) {
_state.value = snapshot.copy(infiniteDiscoveryStatus = "Add another listener profile to build a Taste Merge.")
Toast.makeText(getApplication(), "Add another KILO profile to build a Taste Merge.", Toast.LENGTH_LONG).show()
return
}
val firstProfile = companionProfileFor(snapshot.activeAccountId, snapshot)
val secondProfile = companionProfileFor(other.id, snapshot)
val result = tasteCompatibility.calculate(firstProfile, secondProfile)
val songs = sharedPlaylistBuilder.build(firstProfile, secondProfile, discoveryCatalog(snapshot), 30)
blendRepository.save("${snapshot.activeAccountId}:${other.id}", songs)
_state.value = snapshot.copy(socialMixSongs = songs, infiniteDiscoveryStatus = "Taste Merge: ${result.compatibility}% compatibility with ${other.name}.")
if (songs.isNotEmpty()) playSongFromShelf(songs.first(), songs, "phone_taste_merge")
else Toast.makeText(getApplication(), "There is not enough shared music yet. Add favorite artists or genres to both profiles.", Toast.LENGTH_LONG).show()
}

fun startMusicCircle() {
val snapshot = _state.value
val profiles = snapshot.accountsList.map { account -> companionProfileFor(account.id, snapshot) }
if (profiles.size < 2) {
_state.value = snapshot.copy(infiniteDiscoveryStatus = "Music Circles need at least two listener profiles on this device.")
Toast.makeText(getApplication(), "Add another listener profile to start a Music Circle.", Toast.LENGTH_LONG).show()
return
}
val songs = circleMixGenerator.generate(profiles, discoveryCatalog(snapshot), 30)
val snapshotMix = MusicCircleSnapshot(
circleId = "local-${profiles.size}",
memberCount = profiles.size,
sharedArtists = circleDNAEngine.sharedArtists(profiles).take(12),
mix = songs
)
circleRepository.save(snapshotMix)
_state.value = snapshot.copy(socialMixSongs = songs, infiniteDiscoveryStatus = "Local Music Circle built from ${profiles.size} profiles.")
if (songs.isNotEmpty()) playSongFromShelf(songs.first(), songs, "phone_music_circle")
}

fun startLocalJam() {
val snapshot = _state.value
val queue = snapshot.playlist.filter { it.videoId.isNotBlank() || it.isDownloaded }.take(100)
if (queue.isEmpty()) {
Toast.makeText(getApplication(), "Start a playlist before opening a Jam session.", Toast.LENGTH_SHORT).show()
return
}
val session = jamManager.create("KILO Jam", snapshot.activeAccountId, queue)
_state.value = snapshot.copy(activeJamSession = session, infiniteDiscoveryStatus = "Local Jam session ready. Live invitations need a sync service.")
playSongFromShelf(queue.first(), queue, "phone_jam_session")
Toast.makeText(getApplication(), "Jam queue started. Live invites are not configured yet.", Toast.LENGTH_LONG).show()
}

fun shareJamSetlist() {
val session = _state.value.activeJamSession ?: return
val share = Intent(Intent.ACTION_SEND).apply {
type = "text/plain"
putExtra(Intent.EXTRA_SUBJECT, "${session.name} setlist")
putExtra(Intent.EXTRA_TEXT, jamExporter.text(session))
addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
runCatching { getApplication<Application>().startActivity(Intent.createChooser(share, "Share Jam setlist").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
.onFailure { Toast.makeText(getApplication(), "Could not open the share sheet.", Toast.LENGTH_SHORT).show() }
}

fun recordDiscoveryFeedback(song: SongItemClean, action: String) {
val id = song.videoId.ifBlank { song.id }
when (action) {
"keep" -> { discoveryFeedback.keep(id); PlayedSongHistory.recordSignal(song, "discovery_keep") }
"remove" -> { discoveryFeedback.remove(id); PlayedSongHistory.recordSignal(song, "discovery_remove") }
"never" -> { discoveryFeedback.neverRecommend(id); PlayedSongHistory.recordSignal(song, "discovery_never") }
else -> return
}
if (action != "keep") {
val snapshot = _state.value
val activeIndex = player.currentMediaItemIndex.coerceAtLeast(0)
val queuedIndex = snapshot.playlist.indexOfFirst { discoveryKey(it) == id }
val removeFromActiveQueue = action == "remove" && queuedIndex > activeIndex && queuedIndex < player.mediaItemCount
if (removeFromActiveQueue) {
MainThreadPlayerGateway.dispatch("phone", "discovery_queue_remove", queueMutation = true) { activePlayer ->
if (queuedIndex > activePlayer.currentMediaItemIndex && queuedIndex < activePlayer.mediaItemCount) {
activePlayer.removeMediaItem(queuedIndex)
}
}
}
_state.value = snapshot.copy(
playlist = if (removeFromActiveQueue) snapshot.playlist.filterNot { discoveryKey(it) == id } else snapshot.playlist,
smartShuffleDiscoveries = snapshot.smartShuffleDiscoveries.filterNot { discoveryKey(it) == id }
)
}
refreshCompanionFeatures()
}

fun onSearchQueryChanged(query: String) {
val cleanQuery = query.trim()
val suggestions = if (cleanQuery.isBlank()) SearchAnalytics.recentSearches() else SearchEnhancer.suggestions(cleanQuery)

// Check source mode to determine which providers to search
val sourceMode = HybridSourceRegistry.getSourceMode(getApplication())
val includeYouTube = sourceMode != HybridSourceRegistry.SOURCE_MODE_SPOTIFY_ONLY
val includeSpotify = sourceMode != HybridSourceRegistry.SOURCE_MODE_YOUTUBE_ONLY

_state.value = _state.value.copy(
searchQuery = query,
searchSuggestions = suggestions.take(6),
searchResults = emptyList(),
communityPlaylistResults = emptyList(),
youtubeSearchPlaylistResults = emptyList(),
spotifyPlaylistSearchResults = emptyList(),
artistSearchResults = emptyList(),
isSearchingYouTubePlaylists = cleanQuery.isNotBlank() && includeYouTube,
isSearchingSpotifyPlaylists = cleanQuery.isNotBlank() && includeSpotify && _state.value.spotifyLoggedIn,
isSearching = cleanQuery.isNotBlank()
)
searchJob?.cancel()
youtubePlaylistSearchJob?.cancel()
spotifyPlaylistSearchJob?.cancel()
if (cleanQuery.isBlank()) {
_state.value = _state.value.copy(isSearching = false)
return
}
searchJob = viewModelScope.launch {
delay(250)
youtubePlaylistSearchJob = if (includeYouTube) viewModelScope.launch(Dispatchers.IO) {
val youtubePlaylists = runCatching { YtRepo.searchYouTubePlaylists(cleanQuery) }.getOrDefault(emptyList())
withContext(Dispatchers.Main.immediate) {
if (_state.value.searchQuery.trim() == cleanQuery) {
_state.value = _state.value.copy(
youtubeSearchPlaylistResults = youtubePlaylists,
isSearchingYouTubePlaylists = false
)
}
}
} else null

// Search Spotify playlists if enabled and logged in
spotifyPlaylistSearchJob = if (includeSpotify && _state.value.spotifyLoggedIn) viewModelScope.launch(Dispatchers.IO) {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val spotifyPlaylists = runCatching { provider.searchPlaylists(cleanQuery, 20) }
    .onFailure { err -> Log.w("VybeVM", "Spotify playlist search failed for '$cleanQuery'", err) }
    .getOrDefault(emptyList())
withContext(Dispatchers.Main.immediate) {
if (_state.value.searchQuery.trim() == cleanQuery) {
_state.value = _state.value.copy(
spotifyPlaylistSearchResults = spotifyPlaylists,
isSearchingSpotifyPlaylists = false
)
}
}
} else null

// Search Spotify tracks if enabled and logged in
val spotifySearchJob = if (includeSpotify && _state.value.spotifyLoggedIn) viewModelScope.launch(Dispatchers.IO) {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val spotifyTracks = runCatching { provider.search(cleanQuery, 25) }.getOrDefault(emptyList())
val spotifySongs = spotifyTracks.map { hybridToSongItemClean(it) }
.filter { !_state.value.filterMatureContent || !it.isExplicit }
withContext(Dispatchers.Main.immediate) {
if (_state.value.searchQuery.trim() == cleanQuery) {
val currentResults = _state.value.searchResults
val currentKeys = currentResults.mapTo(mutableSetOf()) { com.example.kilo.discovery.MoodTrackResolver.trackIdentityKey(it.title, it.artist) }
val rankedCandidates = (currentResults.mapIndexed { idx, it ->
    com.example.kilo.search.RankedSearchCandidate(
        song = it,
        source = "ytm",
        playCount = YtRepo.viewCountsByVideoId[it.videoId] ?: 0L,
        isOfficialAudio = it.album.isNotBlank() && it.album != "YouTube Music" &&
            !it.title.contains("cover", ignoreCase = true) && !it.title.contains("status", ignoreCase = true),
        corroboratedCrossSource = spotifySongs.any { sp ->
            com.example.kilo.discovery.MoodTrackResolver.trackIdentityKey(sp.title, sp.artist) ==
                com.example.kilo.discovery.MoodTrackResolver.trackIdentityKey(it.title, it.artist)
        },
        apiRankIndex = idx
    )
} + spotifySongs.mapIndexed { idx, it ->
    com.example.kilo.search.RankedSearchCandidate(
        song = it,
        source = "spotify",
        playCount = YtRepo.viewCountsByVideoId[it.videoId] ?: 0L,
        isOfficialAudio = true,
        corroboratedCrossSource = com.example.kilo.discovery.MoodTrackResolver.trackIdentityKey(it.title, it.artist) in currentKeys,
        apiRankIndex = idx
    )
})
val merged = com.example.kilo.search.SearchRanker.rankAndDeduplicate(cleanQuery, rankedCandidates)
_state.value = _state.value.copy(
searchResults = merged,
isSearching = false
)
prepareVisibleTracks(spotifySongs, "search_spotify")
spotifySongs.take(3).forEach { song ->
LosslessSource.register(song)
song.videoId.takeIf(String::isNotBlank)?.let(::prefetchStream)
}
}
}
} else null

val results = coroutineScope {
val cachedSongs = SearchResultCache.get(cleanQuery)
val songsRequest = async(Dispatchers.IO) {
if (includeYouTube) {
cachedSongs ?: runCatching { YtRepo.searchSongs(cleanQuery) }.getOrDefault(emptyList<SongItemClean>())
} else emptyList<SongItemClean>()
}
val playlistsRequest = async(Dispatchers.IO) {
if (includeYouTube) runCatching { YtRepo.searchCommunityPlaylists(cleanQuery) }.getOrDefault(emptyList<SongItemClean>())
else emptyList<SongItemClean>()
}
val artistsRequest = async(Dispatchers.IO) {
if (includeYouTube) runCatching { YtRepo.searchArtists(cleanQuery) }.getOrDefault(emptyList<ArtistItem>())
else emptyList<ArtistItem>()
}
SearchWorkResult(songsRequest.await() as List<SongItemClean>, playlistsRequest.await() as List<SongItemClean>, artistsRequest.await() as List<ArtistItem>)
}
if (_state.value.searchQuery.trim() != cleanQuery) return@launch
val rawVisibleResults = results.songs.filter { !_state.value.filterMatureContent || !it.isExplicit }
val visibleResults = com.example.kilo.search.SearchRanker.rankAndDeduplicate(
    cleanQuery,
    rawVisibleResults.mapIndexed { idx, it ->
        com.example.kilo.search.RankedSearchCandidate(
            song = it,
            source = "ytm",
            playCount = YtRepo.viewCountsByVideoId[it.videoId] ?: 0L,
            isOfficialAudio = it.album.isNotBlank() && it.album != "YouTube Music" &&
                !it.title.contains("cover", ignoreCase = true) && !it.title.contains("status", ignoreCase = true),
            apiRankIndex = idx
        )
    }
)
_state.value = _state.value.copy(
searchResults = visibleResults,
communityPlaylistResults = results.playlists,
artistSearchResults = results.artists,
isSearching = false
)
prepareVisibleTracks(visibleResults, "search")
SearchAnalytics.record(cleanQuery)
visibleResults.take(3).forEach { song ->
LosslessSource.register(song)
song.videoId.takeIf(String::isNotBlank)?.let(::prefetchStream)
}

// Wait for Spotify search to complete if running
spotifySearchJob?.join()

// Keep the production results visible while supplemental searches finish.
val queryVariants = SearchEnhancer.supplementalQueries(cleanQuery, visibleResults.map { it.title }).take(2)
if (queryVariants.isNotEmpty()) {
val supplemental = coroutineScope {
queryVariants.map { variant ->
async(Dispatchers.IO) { runCatching { YtRepo.searchSongs(variant) }.getOrDefault(emptyList()) }
}.awaitAll().flatten()
}.filter { !_state.value.filterMatureContent || !it.isExplicit }
if (_state.value.searchQuery.trim() == cleanQuery && supplemental.isNotEmpty()) {
val rawMerged = SearchEnhancer.merge(
_state.value.searchResults,
supplemental,
key = { it.videoId.ifBlank { it.id } }
)
val merged = com.example.kilo.search.SearchRanker.rankAndDeduplicate(
    cleanQuery,
    rawMerged.mapIndexed { idx, it ->
        com.example.kilo.search.RankedSearchCandidate(
            song = it,
            source = "ytm",
            playCount = YtRepo.viewCountsByVideoId[it.videoId] ?: 0L,
            isOfficialAudio = it.album.isNotBlank() && it.album != "YouTube Music" &&
                !it.title.contains("cover", ignoreCase = true) && !it.title.contains("status", ignoreCase = true),
            apiRankIndex = idx
        )
    }
)
_state.value = _state.value.copy(searchResults = merged)
prepareVisibleTracks(merged, "search_supplemental")
supplemental.take(3).forEach { song ->
LosslessSource.register(song)
song.videoId.takeIf(String::isNotBlank)?.let(::prefetchStream)
}
}
}
}
}

/** Bounded pre-resolution for songs the user can already see; never runs on the UI thread. */
private fun prepareVisibleTracks(songs: List<SongItemClean>, section: String) {
if (songs.isEmpty()) return
val candidates = songs.asSequence()
.filter { it.videoId.isNotBlank() && !it.videoId.startsWith("radio:") }
.distinctBy { it.videoId.ifBlank { it.id } }
.take(10)
.toList()
val visible = candidates.take(10)
if (visible.isEmpty()) return
val searchQuery = _state.value.searchQuery
val moodName = _state.value.browseCategoryTitle
viewModelScope.launch(Dispatchers.Default) {
runCatching {
PlaybackRepository.rememberAll(visible)
when {
section.startsWith("search") -> SearchWarmupEngine.prepare(
getApplication(), searchQuery, candidates.take(10)
)
section.startsWith("mood") -> MoodWarmupEngine.prepare(
getApplication(), moodName, visible
)
else -> PlaybackPerformanceLayer.prepareVisible(getApplication(), visible, section)
}
}.onFailure { error ->
Log.d("KiloWarmup", "visible preparation skipped section=$section", error)
}
}
}

fun openArtist(artist: ArtistItem) {
screenBackStack.addLast(_state.value.currentScreen)
_state.value = _state.value.copy(
activeArtist = artist, artistAlbums = emptyList(), artistSongs = emptyList(),
selectedArtistAlbumTitle = null, currentScreen = ScreenNav.ARTIST_DETAIL, isSearching = true
)
viewModelScope.launch {
val catalog = withContext(Dispatchers.IO) { YtRepo.fetchArtistCatalog(artist) }
if (_state.value.activeArtist?.id != artist.id) return@launch
_state.value = _state.value.copy(
activeArtist = catalog.first, artistAlbums = catalog.second, artistSongs = catalog.third,
isSearching = false
)
prepareVisibleTracks(catalog.third, "artist")
}
}

fun openSavedPlaylistDetail(playlist: SavedPlaylist) {
val current = _state.value.currentScreen
if (current != ScreenNav.PLAYLIST_DETAIL) screenBackStack.addLast(current)
_state.value = _state.value.copy(
selectedPlaylistDetail = playlist,
isLoadingPlaylistDetail = false,
currentScreen = ScreenNav.PLAYLIST_DETAIL
)
prepareVisibleTracks(playlist.songs.take(10), "playlist_detail")
}

fun openYoutubeMusicPlaylistDetail(playlist: SongItemClean) {
val playlistId = playlist.playlistId.trim()
if (playlistId.isBlank()) {
Toast.makeText(getApplication(), "This playlist doesn't have a track list to open.", Toast.LENGTH_SHORT).show()
return
}
val detailId = "youtube-$playlistId"
val detail = SavedPlaylist(
id = detailId,
name = playlist.title,
songs = emptyList(),
description = playlist.artist,
coverUrl = playlist.coverUrl,
source = "youtube_music"
)
val current = _state.value.currentScreen
if (current != ScreenNav.PLAYLIST_DETAIL) screenBackStack.addLast(current)
_state.value = _state.value.copy(
selectedPlaylistDetail = detail,
isLoadingPlaylistDetail = true,
currentScreen = ScreenNav.PLAYLIST_DETAIL
)
viewModelScope.launch {
val tracks = withContext(Dispatchers.IO) {
runCatching { YtRepo.fetchPlaylistTracks(playlistId) }.getOrDefault(emptyList())
}.distinctBy { it.videoId.ifBlank { it.id } }
val latest = _state.value
if (latest.currentScreen != ScreenNav.PLAYLIST_DETAIL || latest.selectedPlaylistDetail?.id != detailId) return@launch
_state.value = latest.copy(
selectedPlaylistDetail = detail.copy(songs = tracks),
isLoadingPlaylistDetail = false
)
if (tracks.isNotEmpty()) prepareVisibleTracks(tracks.take(10), "playlist_detail")
}
}

fun playSelectedPlaylistDetail() {
val detail = _state.value.selectedPlaylistDetail ?: return
if (_state.value.isLoadingPlaylistDetail) return
val tracks = detail.songs.filter { it.videoId.isNotBlank() || it.isDownloaded }
if (tracks.isEmpty()) {
Toast.makeText(getApplication(), "This playlist has no playable tracks yet.", Toast.LENGTH_SHORT).show()
return
}
playSongFromShelf(tracks.first(), tracks, "phone_playlist_detail")
}

fun saveSelectedPlaylistDetailToLibrary() {
val detail = _state.value.selectedPlaylistDetail ?: return
if (detail.songs.isEmpty()) return
val cleanId = detail.id.removePrefix("youtube-").ifBlank { detail.id }
saveOfficialPlaylistToLibrary(cleanId, detail.name, detail.songs, detail.coverUrl)
}

fun smartShuffleSelectedPlaylistDetail() {
val snapshot = _state.value
val detail = snapshot.selectedPlaylistDetail ?: return
if (snapshot.isLoadingPlaylistDetail) return
val tracks = detail.songs.filter { it.videoId.isNotBlank() || it.isDownloaded }
if (tracks.isEmpty()) {
Toast.makeText(getApplication(), "This playlist has no playable tracks yet.", Toast.LENGTH_SHORT).show()
return
}
startSmartShuffle(tracks, detail.name)
}

fun likeSelectedPlaylistDetail() {
val snapshot = _state.value
val detail = snapshot.selectedPlaylistDetail ?: return
if (snapshot.isLoadingPlaylistDetail) return
val tracks = detail.songs.filter { it.videoId.isNotBlank() || it.isDownloaded }
if (tracks.isEmpty()) {
Toast.makeText(getApplication(), "This playlist has no tracks to like yet.", Toast.LENGTH_SHORT).show()
return
}
val alreadyLiked = Favorites.ids()
val toLike = tracks.filter { it.videoId.ifBlank { it.id } !in alreadyLiked }
viewModelScope.launch {
withContext(Dispatchers.IO) {
toLike.forEach { PlayedSongHistory.recordSignal(it, "like") }
}
val added = Favorites.addAll(toLike)
_state.value = _state.value.copy(favoriteIds = Favorites.ids())
Toast.makeText(
getApplication(),
if (added == 0) "All tracks in ${detail.name} are already liked." else "Liked $added tracks from ${detail.name}.",
Toast.LENGTH_SHORT
).show()
}
}

fun openArtistByName(name: String) {
val cleanName = name.trim()
if (cleanName.isBlank()) return
val sourceScreen = _state.value.currentScreen
viewModelScope.launch {
val artist = withContext(Dispatchers.IO) {
runCatching { YtRepo.searchArtists(cleanName).firstOrNull() }.getOrNull()
}
if (artist == null) {
Toast.makeText(getApplication(), "Could not load $cleanName.", Toast.LENGTH_SHORT).show()
} else if (_state.value.currentScreen == sourceScreen) {
openArtist(artist)
}
}
}

fun openArtistAlbum(album: SongItemClean) {
val artist = _state.value.activeArtist ?: return
if (album.albumBrowseId.isBlank()) return
viewModelScope.launch {
_state.value = _state.value.copy(isSearching = true, selectedArtistAlbumTitle = album.title)
val tracks = withContext(Dispatchers.IO) { YtRepo.fetchAlbumTracks(album.albumBrowseId, artist.name) }
if (_state.value.activeArtist?.id == artist.id) {
_state.value = _state.value.copy(artistSongs = tracks, isSearching = false)
prepareVisibleTracks(tracks, "artist_album")
}
}
}

fun showAllArtistSongs() {
val artist = _state.value.activeArtist ?: return
viewModelScope.launch {
_state.value = _state.value.copy(isSearching = true, selectedArtistAlbumTitle = null)
val catalog = withContext(Dispatchers.IO) { YtRepo.fetchArtistCatalog(artist) }
if (_state.value.activeArtist?.id == artist.id) {
_state.value = _state.value.copy(artistSongs = catalog.third, isSearching = false)
prepareVisibleTracks(catalog.third, "artist_songs")
}
}
}

fun setMusicRegion(code: String) {
val normalized = code.uppercase().takeIf { it == "AUTO" || it.matches(Regex("[A-Z]{2}")) } ?: "AUTO"
preferences.edit().putString("music_region_code", normalized).apply()
YtRepo.setRegionCode(normalized)
_state.value = _state.value.copy(musicRegionCode = normalized)
reloadHome()
}

fun playSongFromShelf(
song: SongItemClean,
shelfList: List<SongItemClean>,
selectionSource: String? = null
) {
if (song.videoId.isEmpty() && song.albumBrowseId.isNotEmpty()) {
viewModelScope.launch {
_state.value = _state.value.copy(isLoadingStream = true)
val tracks = withContext(Dispatchers.IO) { YtRepo.fetchAlbumTracks(song.albumBrowseId, song.artist) }
if (tracks.isNotEmpty()) {
_state.value = _state.value.copy(playlist = tracks, currentIndex = 0)
loadTrack(0, autoPlay = true, selectionSource = selectionSource ?: "phone_album")
} else {
_state.value = _state.value.copy(isLoadingStream = false)
Toast.makeText(getApplication(), "Could not load ${song.title}", Toast.LENGTH_SHORT).show()
}
}
return
}
if (song.videoId.isEmpty() && song.playlistId.isNotEmpty()) {
viewModelScope.launch {
_state.value = _state.value.copy(isLoadingStream = true)
val tracks = withContext(Dispatchers.IO) { YtRepo.fetchPlaylistTracks(song.playlistId) }
if (tracks.isNotEmpty()) {
_state.value = _state.value.copy(playlist = tracks, currentIndex = 0)
loadTrack(0, autoPlay = true, selectionSource = selectionSource ?: "phone_playlist")
} else {
_state.value = _state.value.copy(isLoadingStream = false)
}
}
return
}
val isGenomeSessionSelection = selectionSource?.startsWith("phone_browse_mood") == true ||
selectionSource?.startsWith("phone_browse_genre") == true
if (!isGenomeSessionSelection) {
GenomeXRecommendationEngine.endSession(getApplication<Application>())
}
val directTrackId = song.videoId.ifBlank { song.id }
val loadedSong = PlaybackRepository.remember(song)
PlaybackCriticalPathAnalyzer.userSelected(directTrackId, selectionSource ?: "phone_selection")
val queueBuildStartedAt = SystemClock.elapsedRealtime()
val queue = shelfList.filter { it.videoId.isNotEmpty() || it.id.isNotEmpty() }
.map { PlaybackRepository.remember(it) }
.ifEmpty { listOf(loadedSong) }
PlaybackCriticalPathAnalyzer.phaseDuration(
directTrackId,
"queue_creation",
SystemClock.elapsedRealtime() - queueBuildStartedAt,
"items=${queue.size}"
)
queue.forEach { LosslessSource.register(it) }
val trackLookupStartedAt = SystemClock.elapsedRealtime()
val index = queue.indexOfFirst { PlaybackRepository.trackKey(it) == directTrackId }.coerceAtLeast(0)
PlaybackCriticalPathAnalyzer.phaseDuration(
directTrackId,
"track_lookup",
SystemClock.elapsedRealtime() - trackLookupStartedAt,
"index=$index"
)
_state.value = _state.value.copy(playlist = queue, currentIndex = index)
loadTrack(index, autoPlay = true, selectionSource = selectionSource)
}

fun addToQueue(songs: List<SongItemClean>) {
val currentPlaylist = _state.value.playlist
val newSongs = songs.filter { it.videoId.isNotEmpty() }
.map { PlaybackRepository.remember(it) }
if (newSongs.isNotEmpty()) {
_state.value = _state.value.copy(playlist = currentPlaylist + newSongs)
newSongs.forEach { LosslessSource.register(it) }
Toast.makeText(getApplication(), "Added ${newSongs.size} song(s) to queue", Toast.LENGTH_SHORT).show()
}
}

fun loadTrack(
index: Int,
autoPlay: Boolean = true,
startPositionMs: Long = 0L,
retryingEarlyEnd: Boolean = false,
selectionSource: String? = null
) {
PlayerHolder.cancelCrossfade("track_selection")
val list = _state.value.playlist
if (list.isEmpty()) return
val idx = (index + list.size) % list.size
val song = list[idx]
val metricTrackId = song.videoId.ifBlank { song.id }
if (!retryingEarlyEnd && startPositionMs == 0L && pendingPlaybackTrackId == metricTrackId) {
val pendingAgeMs = (SystemClock.elapsedRealtime() - pendingPlaybackStartedAtMs).coerceAtLeast(0L)
val playerStillPreparingThisTrack = player.currentMediaItem?.mediaId == metricTrackId &&
player.playWhenReady && player.playbackState == Player.STATE_BUFFERING && pendingAgeMs < 10_000L
if (pendingAgeMs < 2_500L || playerStillPreparingThisTrack) {
Log.i("KiloPlayback", "duplicateTrackSelectionCoalesced id=$metricTrackId " +
"playWhenReady=${player.playWhenReady} ageMs=$pendingAgeMs")
if (autoPlay) MainThreadPlayerGateway.play()
return
}
// A failed resolver can leave the selection marker behind while the player is
// IDLE. Let a fresh tap start a new attempt instead of swallowing it forever.
Log.w("KiloPlayback", "stalePendingSelectionCleared id=$metricTrackId ageMs=$pendingAgeMs " +
"state=${playbackStateName(player.playbackState)} playWhenReady=${player.playWhenReady}")
pendingPlaybackTrackId = null
}
PlayerHolder.setAnalysisMediaId(metricTrackId)
val profilerSource = selectionSource ?: when {
_state.value.currentScreen == ScreenNav.HOME -> "phone_home"
_state.value.currentScreen == ScreenNav.ARTIST_DETAIL && _state.value.selectedArtistAlbumTitle != null -> "phone_album"
_state.value.currentScreen == ScreenNav.LIBRARY -> "phone_playlist_or_library"
else -> "phone_" + _state.value.currentScreen.name.lowercase()
}
PlaybackPerformanceLayer.selected(metricTrackId, profilerSource)
PlaybackMetrics.onInitialLoading(metricTrackId)
if (!retryingEarlyEnd) earlyEndRetries.remove(song.id)
_state.value = _state.value.copy(
currentIndex = idx,
progress = (startPositionMs.toFloat() / song.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f),
currentPosMs = startPositionMs,
currentDurationMs = song.durationMs,
isLoadingStream = true,
videoMode = false
)

// Keep Media3's existing timeline for skips within the same queue. Replacing
// all media items forces another source resolution and creates an avoidable
// buffering gap on every manual next/previous tap.
val queueIsPrepared = !retryingEarlyEnd && player.playbackState == Player.STATE_READY
val queueAlreadyLoaded = queueIsPrepared && player.mediaItemCount == list.size &&
(0 until player.mediaItemCount).all { mediaIndex ->
val expectedId = list[mediaIndex].videoId.ifBlank { list[mediaIndex].id }
player.getMediaItemAt(mediaIndex).mediaId == expectedId
}
if (queueAlreadyLoaded) {
val seekStartedAt = SystemClock.elapsedRealtime()
MainThreadPlayerGateway.seekTo(idx, startPositionMs)
PlaybackStartupMetrics.mediaItemsSet(
metricTrackId,
SystemClock.elapsedRealtime() - seekStartedAt,
operation = "queue_seek"
)
PlaybackStartupMetrics.mediaItemsBuilt(metricTrackId, 0L, list.size)
MainThreadPlayerGateway.setVolume(_state.value.outputVolume)
if (autoPlay) MainThreadPlayerGateway.play()
_state.value = _state.value.copy(
isLoadingStream = player.playbackState == Player.STATE_BUFFERING,
isPlaying = player.playWhenReady
)
pendingPlaybackTrackId = null
prefetchNextStream(idx)
return
}

// Set the request ID before cancelling older work, so duplicate taps join this
// load instead of cancelling it and resolving the same track again.
pendingPlaybackTrackId = metricTrackId
pendingPlaybackStartedAtMs = SystemClock.elapsedRealtime()
playJob?.cancel()
videoJob?.cancel()
playJob = viewModelScope.launch {
try {
val serviceStartedAt = SystemClock.elapsedRealtime()
startPlaybackService()
PlaybackStartupMetrics.serviceStartCall(
metricTrackId,
SystemClock.elapsedRealtime() - serviceStartedAt
)
val mediaItemStartedAt = SystemClock.elapsedRealtime()
val useSearchPreparation = profilerSource.equals("phone_home", ignoreCase = true) ||
_state.value.currentScreen == ScreenNav.HOME
val mediaItems = list.map { queuedSong ->
val queuedId = queuedSong.videoId.ifBlank { queuedSong.id }
val searchPrepared = if (useSearchPreparation) SearchPlaybackCoordinator.preparedItem(queuedId) else null
searchPrepared ?: ClickToPlayCoordinator.mediaItemOrNull(queuedId) ?: queuedSong.toMediaItem()
}
PlaybackStartupMetrics.mediaItemsBuilt(
metricTrackId,
SystemClock.elapsedRealtime() - mediaItemStartedAt,
mediaItems.size
)
val setItemsStartedAt = SystemClock.elapsedRealtime()
MediaSourceAudit.beforeMutation("set_media_items:phone_selection", player, metricTrackId)
                MainThreadPlayerGateway.setMediaItems(mediaItems, idx, startPositionMs)
                PlaybackStartupMetrics.mediaItemsSet(
                    metricTrackId,
                    SystemClock.elapsedRealtime() - setItemsStartedAt
                )
                MainThreadPlayerGateway.setVolume(_state.value.outputVolume.takeIf { it > 0f } ?: 1.0f)
                if (autoPlay) MainThreadPlayerGateway.play()
                PlaybackMetrics.onPlayerPrepare(metricTrackId, "phone_track_load")
                val prepareStartedAt = SystemClock.elapsedRealtime()
                MediaSourceAudit.beforeMutation("prepare:phone_track_load", player, metricTrackId)
                MainThreadPlayerGateway.prepare()
PlaybackStartupMetrics.prepareCall(
metricTrackId,
SystemClock.elapsedRealtime() - prepareStartedAt
)
(LosslessSource.peek(song.videoId) ?: FastStream.peek(song.videoId))?.let { info ->
val updated = _state.value.playlist.map { if (it.id == song.id) it.copy(codecInfo = info.codec) else it }
_state.value = _state.value.copy(playlist = updated)
}
prefetchNextStream(idx)
} catch (cancelled: CancellationException) {
throw cancelled
} catch (error: Exception) {
Log.e("VybeVM", "Could not prepare stream for ${song.videoId}", error)
if (pendingPlaybackTrackId == metricTrackId) pendingPlaybackTrackId = null
_state.value = _state.value.copy(isLoadingStream = false, isPlaying = false)
}
}
}

fun togglePlay() {
if (player.isPlaying) {
MainThreadPlayerGateway.pause()
_state.value = _state.value.copy(isPlaying = false)
} else {
startPlaybackService()
val selectedId = _state.value.activeSong.videoId.ifBlank { _state.value.activeSong.id }
val sameSelectionIsLoading = _state.value.isLoadingStream &&
(playJob?.isActive == true || pendingPlaybackTrackId == selectedId ||
(player.currentMediaItem?.mediaId == selectedId && player.playWhenReady))
if (sameSelectionIsLoading) {
// Keep the original play/recovery request alive. Reloading while IDLE
// cancels its resolver and can make the user press Play repeatedly.
MainThreadPlayerGateway.play()
_state.value = _state.value.copy(isPlaying = player.playWhenReady)
Log.d("KiloPlayback", "playIntentReassertedDuringLoad id=$selectedId state=${player.playbackState}")
return
}
if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED || player.mediaItemCount == 0) {
val radio = _state.value.lastRadioStation?.takeIf { _state.value.activeSong.id == "radio:" + it.id }
if (radio != null) playRadioStation(radio)
else loadTrack(
_state.value.currentIndex,
autoPlay = true,
startPositionMs = _state.value.currentPosMs.coerceAtLeast(0L)
)
} else {
MainThreadPlayerGateway.play()
_state.value = _state.value.copy(isPlaying = true)
}
}
}

fun pauseFromVoiceCommand() {
runCatching {
MainThreadPlayerGateway.pause()
_state.value = _state.value.copy(isPlaying = false)
}.onFailure { Log.w("KiloVoice", "Could not pause playback", it) }
}

/** Voice "play/resume" is idempotent: it must never toggle an already playing song off. */
fun resumeFromVoiceCommand() {
if (player.isPlaying || player.playWhenReady) return
togglePlay()
}

private fun mixTransitionTo(index: Int) {
PlayerHolder.cancelCrossfade("manual_track_skip")
loadTrack(index, autoPlay = true)
}

fun nextTrack() {
// Spark 4+1 fast feedback loop: record skip timing before advancing
runCatching {
    com.example.kilo.discovery.spark.SparkDiscoveryEngine.recordTrackSkip(
        _state.value.activeSong,
        player.currentPosition.coerceAtLeast(0L)
    )
}
if (_state.value.activeSong.id.startsWith("radio:")) return
val skippedSong = _state.value.activeSong
val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.currentDurationMs
val position = player.currentPosition.coerceAtLeast(0L)
viewModelScope.launch(Dispatchers.IO) {
    if (skippedSong.videoId.isNotBlank() && (position <= 30_000L ||
        (duration > 0L && position.toFloat() / duration.toFloat() <= 0.15f))) {
        PlayedSongHistory.recordSignal(skippedSong, "skip", position.toFloat())
    }
    com.example.kilo.domain.discovery.DiscoveryEngine.recordSkipAndCheckVibeShift(
        getApplication(), skippedSong, position
    )
}
mixTransitionTo(_state.value.currentIndex + 1)
}

fun jumpToBestPart() {
    val active = _state.value.activeSong
    if (active.id.isBlank()) return
    viewModelScope.launch {
        val peakMs = com.example.kilo.domain.audio.BestPartEstimator.estimatePeakMs(getApplication(), active)
        val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: active.durationMs
        if (dur > 0L) {
            seekTo((peakMs.toFloat() / dur.toFloat()).coerceIn(0f, 0.95f))
            Toast.makeText(getApplication(), "Jumped to Best Part", Toast.LENGTH_SHORT).show()
        }
    }
}

fun playForgottenGemsVault() {
    viewModelScope.launch {
        val pool = (_state.value.homeShelves.flatMap { it.songs } + _state.value.playlist).distinctBy { it.id }
        val gems = com.example.kilo.domain.discovery.DiscoveryEngine.forgottenGems(getApplication(), pool)
        val picked = gems.ifEmpty { pool.shuffled().take(12) }
        if (picked.isNotEmpty()) {
            playSongFromShelf(picked.first(), picked)
            Toast.makeText(getApplication(), "Playing Forgotten Gems Vault", Toast.LENGTH_SHORT).show()
        }
    }
}

fun prevTrack() {
if (_state.value.activeSong.id.startsWith("radio:")) return
mixTransitionTo(_state.value.currentIndex - 1)
}

fun seekTo(frac: Float) {
val dur = if (player.duration > 0) player.duration else _state.value.currentDurationMs
if (dur <= 0L || player.currentMediaItem == null) return
val target = (dur * frac.coerceIn(0f, 1f)).toLong().coerceIn(0L, dur)
val shouldResume = player.playWhenReady
pendingSeekStartedAtMs = System.currentTimeMillis()
pendingSeekTargetMs = target
pendingSeekWasPlaying = shouldResume
pendingSeekDiscontinuity = false
Log.d(
"SeekBenchmark",
"seek requested from=${player.currentPosition}ms to=${target}ms " +
"buffered=${(player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)}ms " +
"playWhenReady=$shouldResume"
)
// A manual seek overrides any in-progress Auto Mix fade or pending skip.
PlayerHolder.cancelCrossfade("manual_seek")
MainThreadPlayerGateway.setVolume(_state.value.outputVolume)
MainThreadPlayerGateway.seekTo(target)
if (shouldResume) MainThreadPlayerGateway.play()
_state.value = _state.value.copy(progress = target.toFloat() / dur.toFloat(), currentPosMs = target)
}

fun closeAppCompletely() {
runCatching {
val app = getApplication<Application>()
app.sendBroadcast(Intent(ACTION_CLOSE_APP).setPackage(app.packageName))
PlayerHolder.cancelCrossfade("app_closed")
MediaSourceAudit.beforeMutation("stop:close_app", player)
MainThreadPlayerGateway.stop()
}
exitProcess(0)
}

fun openWebLogin() { _state.value = _state.value.copy(showWebLoginDialog = true) }
fun closeWebLogin() { _state.value = _state.value.copy(showWebLoginDialog = false) }
fun closeSpotifyLogin() { _state.value = _state.value.copy(showSpotifyLoginDialog = false) }
fun toggleAccountManager(show: Boolean) { _state.value = _state.value.copy(showAccountManagerDialog = show) }

fun openCreateProfileDialog() {
_state.value = _state.value.copy(showCreateProfileDialog = true, showAccountManagerDialog = false)
}

fun closeCreateProfileDialog() {
_state.value = _state.value.copy(showCreateProfileDialog = false)
}

fun createListenerProfile(name: String) {
val cleanedName = name.trim().take(32)
if (cleanedName.isBlank()) {
Toast.makeText(getApplication(), "Enter a profile name", Toast.LENGTH_SHORT).show()
return
}
val current = _state.value
val source = current.accountsList.firstOrNull { it.id == current.activeAccountId }
val newId = java.util.UUID.randomUUID().toString()
val newProfile = UserProfileAccount(
id = newId,
name = cleanedName,
profileImage = source?.profileImage.orEmpty(),
cookie = source?.cookie.orEmpty(),
favoriteGenre = "Discover"
)
val accounts = current.accountsList + newProfile
persistAccounts(accounts, newId)
ProfileEngine.save(preferences, ListenerProfile(), newId)
preferences.edit().putString("discovery_mood", "Discover")
.putBoolean("personalization_pending_$newId", true).apply()
val audioSnapshot = equalizerController.setPreferredProfile("Balanced")
_state.value = current.copy(
accountsList = accounts,
activeAccountId = newId,
selectedMood = "Discover",
listenerProfile = ListenerProfile(),
equalizerSnapshot = audioSnapshot,
showCreateProfileDialog = false,
showPersonalizationWizard = true,
profileArtistSuggestions = emptyList()
)
HomeCache.set(emptyList())
loadHome()
}

fun addNewAccount(accountName: String, cookie: String) {
_state.value.accountsList.firstOrNull { it.cookie == cookie && cookie.isNotBlank() }?.let { existing ->
switchAccount(existing.id)
return
}
val newAcc = UserProfileAccount(
id = java.util.UUID.randomUUID().toString(),
name = accountName,
profileImage = "https://picsum.photos/seed/$accountName/200",
cookie = cookie,
favoriteGenre = _state.value.selectedMood
)
YtRepo.userAuthCookie = cookie
val accounts = _state.value.accountsList + newAcc
persistAccounts(accounts, newAcc.id)
ProfileEngine.save(preferences, ListenerProfile(), newAcc.id)
preferences.edit().putString("discovery_mood", newAcc.favoriteGenre)
.putBoolean("personalization_pending_${newAcc.id}", _state.value.isSetupComplete).apply()
_state.value = _state.value.copy(
accountsList = accounts,
activeAccountId = newAcc.id,
userAuthCookie = cookie,
isLoggedIn = cookie.contains("SAPISID") || cookie.contains("__Secure-3PAPISID"),
showAccountManagerDialog = false,
showWebLoginDialog = false,
selectedMood = newAcc.favoriteGenre,
listenerProfile = ListenerProfile(),
showPersonalizationWizard = _state.value.isSetupComplete
)
playlistLoadAccountId = null
_state.value = _state.value.copy(youtubeMusicPlaylists = emptyList())
loadHome()
loadYoutubeMusicPlaylists(force = true)
}

fun switchAccount(accountId: String) {
val acc = _state.value.accountsList.find { it.id == accountId } ?: return
YtRepo.userAuthCookie = acc.cookie
persistAccounts(_state.value.accountsList, acc.id)
val profile = ProfileEngine.load(preferences, acc.id)
val audioSnapshot = equalizerController.setPreferredProfile(profile.audioPreference)
_state.value = _state.value.copy(
activeAccountId = acc.id,
userAuthCookie = acc.cookie,
isLoggedIn = acc.cookie.contains("SAPISID") || acc.cookie.contains("__Secure-3PAPISID"),
selectedMood = acc.favoriteGenre,
listenerProfile = profile,
equalizerSnapshot = audioSnapshot,
showAccountManagerDialog = false,
showPersonalizationWizard = preferences.getBoolean("personalization_pending_${acc.id}", false),
profileArtistSuggestions = emptyList()
)
playlistLoadAccountId = null
_state.value = _state.value.copy(youtubeMusicPlaylists = emptyList())
preferences.edit().putString("discovery_mood", acc.favoriteGenre).apply()
HomeCache.set(emptyList())
loadHome()
loadYoutubeMusicPlaylists(force = true)
}

fun onWebLoginSuccess(cookies: String) {
if (_state.value.isLoggedIn && _state.value.userAuthCookie == cookies) return
addNewAccount("Account ${_state.value.accountsList.size + 1}", cookies)
}

fun setLibraryTab(tabIndex: Int) {
_state.value = _state.value.copy(libraryTab = tabIndex)
if (tabIndex == 3) loadYoutubeMusicPlaylists()
}

fun setFullScreenPlayer(open: Boolean) {
_state.value = _state.value.copy(isFullScreenPlayerOpen = open, playerOverlayTab = OverlayTab.NONE)
}

fun activePlayerForVideoView(): ExoPlayer = player

fun setDisplayName(value: String) {
val name = value.take(32)
preferences.edit().putString("display_name", name).apply()
_state.value = _state.value.copy(displayName = name)
}

fun setDiscoveryMood(value: String, refreshHome: Boolean = true) {
val mood = value.trim().take(48).ifBlank { "Discover" }
preferences.edit().putString("discovery_mood", mood).apply()
SmartMoodEngine.profile(mood)?.let { profile ->
preferences.edit()
.putString("active_mood_theme", profile.themePreset)
.putString("active_mood_android_auto_profile", profile.androidAutoProfile)
.putInt("active_mood_crossfade_ms", profile.crossfadeDurationMs.toInt())
.apply()
equalizerController.setPreferredProfile(profile.equalizerProfile)
}
val accounts = _state.value.accountsList.map { account ->
if (account.id == _state.value.activeAccountId) account.copy(favoriteGenre = mood) else account
}
persistAccounts(accounts, _state.value.activeAccountId)
_state.value = _state.value.copy(
selectedMood = mood,
accountsList = accounts,
notForCurrentMoodIds = MoodTrackFeedbackStore.hiddenIds(preferences, mood)
)
if (refreshHome) loadHome()
}

fun openBrowseCategory(title: String, kind: BrowseCategoryKind, forceRefresh: Boolean = false) {
val category = title.trim().take(64)
if (category.isBlank()) return
val currentState = _state.value
val keepCurrentResults = forceRefresh && currentState.browseCategoryTitle == category &&
currentState.browseCategoryKind == kind
browseCategoryJob?.cancel()
val generation = ++browseCategoryGeneration
if (kind == BrowseCategoryKind.MOOD) setDiscoveryMood(category, refreshHome = false)
setScreen(ScreenNav.BROWSE_CATEGORY)
_state.value = _state.value.copy(
browseCategoryTitle = category,
browseCategoryKind = kind,
browseCategorySongs = if (keepCurrentResults) currentState.browseCategorySongs else emptyList(),
isLoadingBrowseCategory = true
)
browseCategoryJob = viewModelScope.launch {
val snapshot = _state.value
val results = try {
val signals = withContext(Dispatchers.IO) {
Triple(
Favorites.songs(),
(snapshot.listenerProfile.followedArtists + PlayedSongHistory.recommendationArtists())
.filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) },
PlayedSongHistory.listeningEvents(500) to
PlayedSongHistory.recentExposureIds(browseExposureSurface(category, kind), 14)
)
}
val likedSongs = signals.first
val preferredArtists = (signals.second + likedSongs.map { it.artist })
.filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }
val moodSeeds = if (kind == BrowseCategoryKind.MOOD) {
MoodRecommendationEngine.candidateSeeds(
mood = category,
favoriteGenres = snapshot.listenerProfile.favoriteGenres,
preferredArtists = preferredArtists,
preferredLanguages = snapshot.listenerProfile.favoriteLanguages,
limit = 6
)
} else emptyList()
val genreSeeds = if (kind == BrowseCategoryKind.GENRE) {
MoodRecommendationEngine.genreCandidateSeeds(
genre = category,
preferredArtists = preferredArtists,
preferredLanguages = snapshot.listenerProfile.favoriteLanguages,
limit = 6
)
} else emptyList()
val learnedGenre = snapshot.listenerProfile.favoriteGenres.firstOrNull().orEmpty()
val queries = when (kind) {
BrowseCategoryKind.MOOD -> moodSeeds.map { it.query } + listOf(
"$category songs", "$category music mix", "$category $learnedGenre songs"
).filterNot { learnedGenre.isBlank() && it == "$category $learnedGenre songs" }
BrowseCategoryKind.GENRE -> genreSeeds.map { it.query } + listOf(
"$category music mix", "new $category songs"
)
BrowseCategoryKind.LANGUAGE -> BrowseLanguageFilter.discoveryQueries(category) + listOf(
"$category new songs", "$category latest music"
)
}.map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }
val queryRotation = if (forceRefresh && queries.isNotEmpty()) {
val offset = browseRefreshCounter++ % queries.size
queries.drop(offset) + queries.take(offset)
} else queries
val limitedQueries = queryRotation.take(6)
// SOS 3/4: For Mood & Genre categories, resolve via playlist-first MoodTrackResolver
// to kill SEO spam ("Night Drive Feel", "Night Drive Changes").
val resolverSongs: List<SongItemClean> = if (kind == BrowseCategoryKind.MOOD || kind == BrowseCategoryKind.GENRE) {
    withContext(Dispatchers.IO) {
        val res = com.example.kilo.discovery.MoodTrackResolver.resolveMoodTracks(
            moodQuery = category,
            limit = 40,
            searchPlaylistIds = { q ->
                runCatching { YtRepo.searchYouTubePlaylists("$q playlist") }
                    .getOrDefault(emptyList())
                    .map { it.id.ifBlank { it.videoId } }
                    .filter { it.isNotBlank() }
                    .take(6)
            },
            unpackPlaylist = { pid ->
                runCatching { YtRepo.fetchPlaylistTracks(pid) }.getOrDefault(emptyList())
            },
            onProgressiveBatch = { batch ->
                if (generation == browseCategoryGeneration && batch.isNotEmpty()) {
                    _state.value = _state.value.copy(browseCategorySongs = batch, isLoadingBrowseCategory = true)
                }
            }
        )
        res.songs
    }
} else emptyList()

var queryResults = if (resolverSongs.size >= 8) {
    listOf(category to resolverSongs)
} else {
    withContext(Dispatchers.IO) {
        coroutineScope {
            limitedQueries.take(3).map { query ->
                async(Dispatchers.IO) {
                    query to (kotlinx.coroutines.withTimeoutOrNull(2_500L) {
                        runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList())
                    }.orEmpty())
                }
            }.awaitAll()
        }
    }
}
fun matchingCategoryResults(rows: List<Pair<String, List<SongItemClean>>>): List<SongItemClean> {
val found = if (kind == BrowseCategoryKind.LANGUAGE) {
rows.flatMap { (query, songs) -> BrowseLanguageFilter.filterFromSearch(songs, category, query) }
} else rows.flatMap { it.second }
.let { songs -> if (kind == BrowseCategoryKind.MOOD) filterMoodTitleMatches(songs, category) else songs }
.let { songs -> if (kind == BrowseCategoryKind.GENRE) filterGenreTitleMatches(songs, category) else songs }
return found.distinctBy { it.videoId.ifBlank { it.id } }
}
var candidates = matchingCategoryResults(queryResults)
// Expand sparse pages with category-specific searches. Language matches retain
// explicit metadata checks, with native-query context covering untagged results.
if (candidates.size < 24) {
val fallbackQueries = when (kind) {
BrowseCategoryKind.MOOD -> moodDiscoveryQueries(
category,
snapshot.listenerProfile.favoriteGenres,
preferredArtists
) + listOf("$category mood songs", "$category music mix")
BrowseCategoryKind.GENRE -> listOf(
"$category popular songs", "best $category hits", "$category songs mix", "$category music"
)
BrowseCategoryKind.LANGUAGE -> listOf(
"$category popular songs", "best $category songs", "$category hits", "$category music mix",
"top $category songs", "latest $category movie songs", "$category romantic songs", "$category dance songs"
)
}.map(String::trim).filter(String::isNotBlank)
.distinctBy { it.lowercase(Locale.ROOT) }
.filterNot { query -> queryResults.any { it.first.equals(query, ignoreCase = true) } }
.take(8)
val extraResults = withContext(Dispatchers.IO) {
coroutineScope {
fallbackQueries.map { query ->
async(Dispatchers.IO) {
query to runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList())
}
}.awaitAll()
}
}
if (extraResults.isNotEmpty()) {
queryResults = queryResults + extraResults
candidates = matchingCategoryResults(queryResults)
Log.i("KiloBrowse", "sparseCategoryExpanded kind=$kind category=$category " +
"addedQueries=${extraResults.size} results=${candidates.size}")
}
}
if (kind == BrowseCategoryKind.LANGUAGE) {
val retrieved = queryResults.sumOf { it.second.size }
Log.d(
"BrowseLanguage",
"category=$category retrieved=$retrieved kept=${candidates.size} excluded=${retrieved - candidates.size}"
)
}
val retrievalGenres = when (kind) {
BrowseCategoryKind.MOOD -> moodCandidateGenreHints(queryResults, moodSeeds)
BrowseCategoryKind.GENRE -> moodCandidateGenreHints(queryResults, genreSeeds)
BrowseCategoryKind.LANGUAGE -> emptyMap()
}
val moodScopedExcludedIds = if (kind == BrowseCategoryKind.MOOD) {
snapshot.notForCurrentMoodIds + MoodTrackFeedbackStore.hiddenIds(preferences, category)
} else emptySet()
val visible = candidates
.filter { !snapshot.filterMatureContent || !it.isExplicit }
.filter { song -> setOf(song.id, song.videoId).filter(String::isNotBlank).none { it in snapshot.notRecommendedIds } }
.filter { song -> setOf(song.id, song.videoId).filter(String::isNotBlank).none { it in moodScopedExcludedIds } }
if (visible.isEmpty()) emptyList() else {
val likedIds = snapshot.favoriteIds + likedSongs.flatMap { listOf(it.id, it.videoId) }
val downloadedIds = snapshot.downloadedSongs.mapTo(mutableSetOf()) { it.id }
val recommendationProfile = CompanionFeatureAdapter.profile(
snapshot.listenerProfile, likedIds, downloadedIds
).copy(excludedTrackIds = snapshot.notRecommendedIds + moodScopedExcludedIds)
val events = signals.third.first
val learnedOrder = if (kind != BrowseCategoryKind.LANGUAGE) emptyMap() else withContext(Dispatchers.Default) {
val tracks = CompanionFeatureAdapter.tracks(visible, events, likedIds, downloadedIds)
MoodRecommendationRanker.rank(tracks, category, recommendationProfile, events, tracks.size)
.mapIndexed { index, track -> track.id to index }.toMap()
}
val ranked = when (kind) {
BrowseCategoryKind.MOOD -> rankMoodSongs(
visible, category, snapshot, events, likedSongs, retrievalGenres
)
BrowseCategoryKind.GENRE -> rankMoodSongs(
visible, category, snapshot, events, likedSongs, retrievalGenres, targetGenre = category
)
BrowseCategoryKind.LANGUAGE -> {
// Language is a hard browse constraint. The page is filtered before
// ranking, so personalization can reorder matching songs but cannot
// reintroduce a track from another language.
PlaybackRepository.rememberAll(visible)
visible.sortedBy { learnedOrder[it.id] ?: Int.MAX_VALUE / 2 }
}
}
val rankedIds = ranked.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
val completeRankedPool = ranked + visible.filter { it.videoId.ifBlank { it.id } !in rankedIds }
val exposureSurface = browseExposureSurface(category, kind)
val recentlyShown = signals.third.second
val fresh = completeRankedPool.filter { song ->
setOf(song.id, song.videoId).filter(String::isNotBlank).none { it in recentlyShown }
}
val freshnessMinimum = minOf(10, completeRankedPool.size)
if (fresh.size >= freshnessMinimum) fresh + completeRankedPool.filterNot { it in fresh }
else completeRankedPool
}
} catch (cancelled: kotlinx.coroutines.CancellationException) {
throw cancelled
} catch (error: Exception) {
Log.w("VybeVM", "Browse category search failed for $category", error)
emptyList()
}
if (generation != browseCategoryGeneration) return@launch
if (generation == browseCategoryGeneration) {
val exposureSurface = browseExposureSurface(category, kind)
withContext(Dispatchers.IO) {
runCatching { PlayedSongHistory.markShown(results.take(100), exposureSurface) }
.onFailure { Log.w("KiloBrowse", "Could not persist category impressions", it) }
}
val pageSongs = if (keepCurrentResults) {
(results + currentState.browseCategorySongs)
.distinctBy { it.videoId.ifBlank { it.id } }
.take(100)
} else results
_state.value = _state.value.copy(
browseCategorySongs = pageSongs,
isLoadingBrowseCategory = false
)
val preparationSection = when (kind) {
BrowseCategoryKind.MOOD -> "mood_category"
BrowseCategoryKind.GENRE -> "genre_category"
BrowseCategoryKind.LANGUAGE -> "language_category"
}
prepareVisibleTracks(pageSongs, preparationSection)
}
}
}

fun refreshBrowseCategory() {
val current = _state.value
if (current.browseCategoryTitle.isNotBlank()) {
openBrowseCategory(current.browseCategoryTitle, current.browseCategoryKind, forceRefresh = true)
}
}

private fun browseExposureSurface(title: String, kind: BrowseCategoryKind): String =
"browse:${kind.name.lowercase(Locale.ROOT)}:${title.trim().lowercase(Locale.ROOT)}".take(48)

fun searchArtistsForBrowse(query: String) {
val cleanQuery = query.trim().take(96)
artistBrowseJob?.cancel()
_state.value = _state.value.copy(isLoadingArtistBrowse = true)
artistBrowseJob = viewModelScope.launch {
val effectiveQuery = cleanQuery.ifBlank {
val profile = _state.value.listenerProfile
val preferred = profile.favoriteGenres.firstOrNull() ?: profile.favoriteLanguages.firstOrNull()
if (preferred.isNullOrBlank()) "popular music artists" else "$preferred music artists"
}
val results = withContext(Dispatchers.IO) {
runCatching { YtRepo.searchArtists(effectiveQuery) }
.onFailure { Log.w("VybeVM", "Artist browse search failed", it) }
.getOrDefault(emptyList())
}
_state.value = _state.value.copy(artistBrowseResults = results, isLoadingArtistBrowse = false)
}
}

fun saveRecognitionToken(token: String): Boolean = runCatching {
AuddTokenStore(getApplication<Application>()).save(token)
}.isSuccess

fun loadRecognitionHistory() {
viewModelScope.launch {
val recent = withContext(Dispatchers.IO) {
runCatching { AudioAnalysisDatabaseProvider.get(getApplication()).recognitionHistoryDao().recent(10) }
.getOrDefault(emptyList())
}
_state.value = _state.value.copy(recognitionHistory = recent)
}
}

fun recognizeSong() {
val app = getApplication<Application>()
val token = AuddTokenStore(app).read()
if (token.isNullOrBlank()) {
_state.value = _state.value.copy(recognitionMessage = "Enter an AudD API token to use song recognition.")
return
}
recognitionJob?.cancel()
_state.value = _state.value.copy(isRecognizingSong = true, recognitionMessage = "Listening for a few seconds…", recognitionResult = null)
recognitionJob = viewModelScope.launch {
try {
val pair = withContext(Dispatchers.IO) {
val database = AudioAnalysisDatabaseProvider.get(app)
val historyDao = database.recognitionHistoryDao()
val match = SongRecognitionManager(app, historyDao, AuddRecognitionProvider(token))
.recognize(Executor { command -> command.run() }, sampleSeconds = 5).get()
Pair(match, historyDao.recent(10))
}
val result = pair.first
val recentHistory = pair.second
_state.value = _state.value.copy(
isRecognizingSong = false,
recognitionResult = result,
recognitionHistory = recentHistory,
recognitionMessage = if (result == null) "No match found. Try again with the music closer to your phone." else "Identified"
)
} catch (cancelled: CancellationException) {
throw cancelled
} catch (error: Exception) {
val message = error.cause?.message ?: error.message ?: "Song recognition failed."
_state.value = _state.value.copy(isRecognizingSong = false, recognitionMessage = message)
Log.w("SongRecognition", "Recognition request failed", error)
}
}
}

fun clearRecognitionMessage() { _state.value = _state.value.copy(recognitionMessage = null) }

fun searchRecognizedSong() {
val result = _state.value.recognitionResult ?: return
val query = "${result.title} ${result.artist}".trim()
setScreen(ScreenNav.HOME)
onSearchQueryChanged(query)
}

fun playRecognizedSongNow() {
val result = _state.value.recognitionResult ?: return
viewModelScope.launch {
val matches = withContext(Dispatchers.IO) {
runCatching { YtRepo.searchSongs("${result.title} ${result.artist}") }.getOrDefault(emptyList())
}
val playable = matches.filter { it.videoId.isNotBlank() }
if (playable.isEmpty()) {
Toast.makeText(getApplication(), "KILO could not find a playable match.", Toast.LENGTH_SHORT).show()
return@launch
}
_state.value = _state.value.copy(playlist = playable, currentIndex = 0, currentScreen = ScreenNav.HOME)
loadTrack(0, autoPlay = true, selectionSource = "song_recognition")
}
}

fun queueRecognizedSongNext() {
val result = _state.value.recognitionResult ?: return
viewModelScope.launch {
val song = withContext(Dispatchers.IO) {
runCatching { YtRepo.searchSongs("${result.title} ${result.artist}").firstOrNull { it.videoId.isNotBlank() } }.getOrNull()
} ?: run {
Toast.makeText(getApplication(), "KILO could not find a playable match.", Toast.LENGTH_SHORT).show()
return@launch
}
val current = _state.value
val insertAt = (current.currentIndex + 1).coerceIn(0, current.playlist.size)
val updated = current.playlist.toMutableList().apply { add(insertAt, song) }
if (player.mediaItemCount == current.playlist.size && player.mediaItemCount > 0) {
MainThreadPlayerGateway.addMediaItem(insertAt, song.toMediaItem())
}
_state.value = _state.value.copy(playlist = updated)
Toast.makeText(getApplication(), "Added to play next.", Toast.LENGTH_SHORT).show()
}
}

/**
* Builds the local Genome X snapshot for Home from already-retrieved candidates.
* Feature extraction and persistence stay off the UI thread; this path never resolves
* streams or touches the active player.
*/
private suspend fun rankHomeFeedSongs(
candidates: List<SongItemClean>,
snapshot: AppStateModel,
events: List<ListeningEvent>,
likedSongs: List<SongItemClean>
): List<SongItemClean> = withContext(Dispatchers.IO) {
val songs = candidates.asSequence()
.filter { it.id.isNotBlank() && it.videoId.isNotBlank() }
.distinctBy { it.videoId.ifBlank { it.id } }
.take(240)
.toList()
if (songs.isEmpty()) return@withContext emptyList()

PlaybackRepository.rememberAll(songs)
val app = getApplication<Application>()
val now = System.currentTimeMillis()
val cached = TrackFeatureDatabase.read(app, songs.map { it.id })
val likedIds = snapshot.favoriteIds + likedSongs.flatMap { listOf(it.id, it.videoId) }
.filter(String::isNotBlank).toSet()
val downloadedIds = snapshot.downloadedSongs.mapTo(mutableSetOf()) { it.id }
val inputs = songs.map { song ->
val aliases = setOf(song.id, song.videoId).filter(String::isNotBlank).toSet()
val trackEvents = events.filter { it.trackId in aliases }
TrackFeatureInput(
id = song.id,
aliases = aliases,
title = song.title,
artist = song.artist,
album = song.album,
durationMs = song.durationMs,
providerGenres = trackEvents.flatMap { it.genres }.toSet(),
languageHint = song.languageCode.ifBlank {
trackEvents.firstOrNull { it.language.isNotBlank() }?.language
?: CompanionFeatureAdapter.languageOf(song.title)
},
liked = aliases.any { it in likedIds },
downloaded = aliases.any { it in downloadedIds }
)
}
val profiles = inputs.map { input ->
cached[input.id]?.takeIf { now - it.updatedAtMs < 7L * 24L * 60L * 60L * 1000L }
?: SongFeatureExtractionPipeline.extract(input, events, now)
}
runCatching { TrackFeatureDatabase.write(app, profiles) }
.onFailure { Log.w("KiloHomeFeed", "Could not persist Home feature profiles", it) }

val user = CompanionFeatureAdapter.profile(
snapshot.listenerProfile,
likedIds,
downloadedIds
).copy(excludedTrackIds = snapshot.notRecommendedIds)
val factorTargets = snapshot.listenerProfile.favoriteMoods.take(3)
.flatMap { mood -> MoodRecommendationEngine.profile(mood, user.favoriteGenres).attributes.entries }
.groupBy({ it.key }, { it.value })
.mapValues { (_, values) -> values.average().toFloat() }
val contextFactors = ContextAnalyzer.factors(
RecommendationContext(hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
)
val rankedIds = withContext(Dispatchers.Default) {
GenomeXRecommendationEngine.rankHome(
context = app,
profiles = profiles,
albums = songs.associate { it.id to it.album },
user = user,
events = events,
factorTargets = factorTargets,
contextFactors = contextFactors,
limit = songs.size
)
}
val byId = songs.associateBy { it.id }
val rankedSongs = rankedIds.mapNotNull(byId::get)
val exposureIds = songs.flatMap { listOf(it.id, it.videoId) }.filter(String::isNotBlank).distinct()
val shownAt = PlayedSongHistory.exposureTimes(exposureIds, "home")
val positiveEvents = events.filter { it.action in setOf("like", "complete", "replay") }
val knownArtists = (snapshot.listenerProfile.followedArtists + likedSongs.map { it.artist })
.mapTo(mutableSetOf()) { it.trim().lowercase(Locale.ROOT) }
val engagedArtists = positiveEvents.map { it.artist.trim().lowercase(Locale.ROOT) }
.filter(String::isNotBlank).toSet()
val familiarGenres = snapshot.listenerProfile.favoriteGenres
.mapTo(mutableSetOf()) { it.trim().lowercase(Locale.ROOT) }
FeedFreshnessEngine.compose(
ranked = rankedSongs,
likedTrackIds = likedIds,
playedRecentlyIds = PlayedSongHistory.recentIds(14),
shownAtMs = shownAt,
engagedArtistKeys = engagedArtists,
familiarArtistKeys = knownArtists,
familiarGenreKeys = familiarGenres,
nowMs = now,
limit = rankedSongs.size
)
}

private suspend fun rankMoodSongs(
candidates: List<SongItemClean>,
mood: String,
snapshot: AppStateModel,
events: List<ListeningEvent>,
likedSongs: List<SongItemClean> = emptyList(),
retrievalGenresByTrack: Map<String, Set<String>> = emptyMap(),
targetGenre: String? = null
): List<SongItemClean> = withContext(Dispatchers.IO) {
PlaybackRepository.rememberAll(candidates)
val songs = candidates.filter { it.id.isNotBlank() }
.filterNot { isCollectionLikeResult(it.title, it.album, it.durationMs, mood) }
.distinctBy { it.videoId.ifBlank { it.id } }.take(240)
if (songs.isEmpty()) return@withContext emptyList()
val app = getApplication<Application>()
val cached = TrackFeatureDatabase.read(app, songs.map { it.id })
// Reuse recent feature profiles and only read analysis for tracks without a fresh profile.
val now = System.currentTimeMillis()
val cachedAudio = songs.take(80).filter { song ->
cached[song.id]?.let { now - it.updatedAtMs >= 7L * 24L * 60L * 60L * 1000L } ?: true
}.mapNotNull { song ->
val mediaId = song.videoId.ifBlank { song.id }
val audio = runCatching { PlayerHolder.loadAnalysis(mediaId, Executor { command -> command.run() }).get() }
.getOrNull()
audio?.let { song.id to it }
}.toMap()
val likedIds = snapshot.favoriteIds + likedSongs.flatMap { listOf(it.id, it.videoId) }
.filter(String::isNotBlank).toSet()
val downloadedIds = snapshot.downloadedSongs.mapTo(mutableSetOf()) { it.id }
val inputs = songs.map { song ->
val aliases = setOf(song.id, song.videoId).filter(String::isNotBlank).toSet()
val history = events.filter { it.trackId in aliases }
TrackFeatureInput(
id = song.id,
aliases = aliases,
title = song.title,
artist = song.artist,
album = song.album,
durationMs = song.durationMs,
// Retrieval-query genres are ephemeral confidence hints. Keep them out of the
// durable feature cache so a song found for one genre cannot stay mislabeled later.
retrievalGenres = emptySet(),
providerGenres = history.flatMap { it.genres }.toSet(),
languageHint = history.firstOrNull { it.language.isNotBlank() }?.language
?: CompanionFeatureAdapter.languageOf(song.title),
audio = cachedAudio[song.id],
liked = aliases.any { it in likedIds },
downloaded = aliases.any { it in downloadedIds }
)
}
val profiles = inputs.map { input ->
cached[input.id]?.takeIf { now - it.updatedAtMs < 7L * 24L * 60L * 60L * 1000L }
?: SongFeatureExtractionPipeline.extract(input, events, now)
}
TrackFeatureDatabase.write(app, profiles)
val user = CompanionFeatureAdapter.profile(
snapshot.listenerProfile, likedIds, downloadedIds
).copy(excludedTrackIds = snapshot.notRecommendedIds + snapshot.notForCurrentMoodIds)
val playedTrackIds = PlayedSongHistory.recentIds()
val moodVectorProfile = if (targetGenre.isNullOrBlank()) {
MoodRecommendationEngine.profile(mood, user.favoriteGenres)
} else null
val rankedIds = withContext(Dispatchers.Default) {
GenomeXRecommendationEngine.rank(
context = app,
profiles = profiles,
albums = songs.associate { it.id to it.album },
mood = moodVectorProfile,
genre = targetGenre,
user = user,
events = events,
playedIds = playedTrackIds,
sessionId = if (targetGenre.isNullOrBlank()) "phone_mood:" + mood else "phone_genre:" + targetGenre,
limit = songs.size,
genresByTrack = retrievalGenresByTrack
)
}
val byId = songs.associateBy { it.id }
rankedIds.mapNotNull(byId::get)
}

/** Retain which retrieval seed surfaced each result for multi-query ranking. */
private fun moodCandidateGenreHints(
results: List<Pair<String, List<SongItemClean>>>,
seeds: List<MoodCandidateSeed>
): Map<String, Set<String>> {
val genresByQuery = seeds.associate { it.query.lowercase(Locale.ROOT) to it.genres }
val hints = mutableMapOf<String, MutableSet<String>>()
results.forEach { (query, songs) ->
val seed = seeds.firstOrNull { it.query.equals(query, ignoreCase = true) }
val genres = genresByQuery[query.lowercase(Locale.ROOT)].orEmpty()
if (genres.isEmpty()) return@forEach
songs.forEach songLoop@{ song ->
// An artist-seeded search only contributes a genre hint when the returned
// recording is actually by that artist; query wording alone is not metadata.
if (seed?.artists?.isNotEmpty() == true && seed.artists.none { expected ->
val artist = song.artist.lowercase(Locale.ROOT)
val name = expected.lowercase(Locale.ROOT)
artist == name || artist.contains(name) || name.contains(artist)
}) return@songLoop
(listOf(song.id, song.videoId).filter(String::isNotBlank)).forEach { id ->
hints.getOrPut(id) { linkedSetOf() }.addAll(genres)
}
}
}
return hints.mapValues { it.value.toSet() }
}
fun chooseMoodForMe() {
if (_state.value.isChoosingMood) return
_state.value = _state.value.copy(isChoosingMood = true)
viewModelScope.launch {
try {
val before = _state.value
val suggestion = withContext(Dispatchers.IO) {
val temperature = MoodContext.currentTemperatureC(getApplication<Application>())
val recent = runCatching {
val stored = JSONArray(preferences.getString("auto_mood_recent", "[]"))
(0 until stored.length()).mapNotNull { stored.optString(it).takeIf(String::isNotBlank) }.take(5).toSet()
}.getOrDefault(emptySet())
val avoid = recent + before.selectedMood.takeIf { it != "Discover" }.orEmpty()
suggestMoodForConditions(
Calendar.getInstance().get(Calendar.HOUR_OF_DAY), temperature,
avoidMoods = avoid,
preferredMoods = before.listenerProfile.favoriteMoods,
preferredGenres = before.listenerProfile.favoriteGenres
)
}
setDiscoveryMood(suggestion.mood, refreshHome = false)
val profile = before.listenerProfile
val likedSongs = withContext(Dispatchers.IO) { Favorites.songs() }
val preferredArtists = (profile.followedArtists + likedSongs.map { it.artist } +
withContext(Dispatchers.IO) { PlayedSongHistory.recommendationArtists() })
.map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }.take(4)

val moodSeeds = MoodRecommendationEngine.candidateSeeds(
mood = suggestion.mood,
favoriteGenres = profile.favoriteGenres,
preferredArtists = preferredArtists,
preferredLanguages = profile.favoriteLanguages,
limit = 5
)
val queries = (moodSeeds.map { it.query } + moodDiscoveryQueries(
suggestion.mood, profile.favoriteGenres, preferredArtists
)).distinctBy { it.lowercase(Locale.ROOT) }.take(8)
val songs = withContext(Dispatchers.IO) {
var queryResults = coroutineScope {
queries.map { query ->
async(Dispatchers.IO) {
query to runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList())
}
}.awaitAll()
}
val current = _state.value
val events = PlayedSongHistory.listeningEvents(500)
val recentlySkippedIds = events.asSequence()
.filter { it.action == "skip" && System.currentTimeMillis() - it.atMs < 30L * 24L * 60L * 60L * 1000L }
.map { it.trackId }
.filter(String::isNotBlank)
.toSet()
val excludedIds = current.notRecommendedIds + recentlySkippedIds + current.notForCurrentMoodIds
fun eligibleMoodResults(rows: List<Pair<String, List<SongItemClean>>>): List<SongItemClean> = rows.flatMap { it.second }
.filter { it.videoId.isNotBlank() && it.id !in excludedIds && it.videoId !in excludedIds &&
(!current.filterMatureContent || !it.isExplicit) &&
!isCollectionLikeResult(it.title, it.album, it.durationMs, suggestion.mood) }
.distinctBy { it.videoId }
var candidates = eligibleMoodResults(queryResults)
if (candidates.size < 12) {
val fallbackQueries = (moodSeeds.map { it.query } + listOf(
"${suggestion.mood} mood songs", "${SmartMoodEngine.queryModifiers(suggestion.mood).take(3).joinToString(" ")} songs"
)).map(String::trim).filter(String::isNotBlank)
.distinctBy { it.lowercase(Locale.ROOT) }
.filterNot { query -> queryResults.any { it.first.equals(query, ignoreCase = true) } }
.take(4)
val extraResults = coroutineScope {
fallbackQueries.map { query ->
async(Dispatchers.IO) {
query to runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList())
}
}.awaitAll()
}
queryResults = queryResults + extraResults
candidates = eligibleMoodResults(queryResults)
}
if (candidates.isEmpty()) return@withContext emptyList()

val ranked = rankMoodSongs(
candidates, suggestion.mood, current, events, likedSongs,
moodCandidateGenreHints(queryResults, moodSeeds)
)
val rankedIds = ranked.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
// Ranking may deliberately return a very small strict-match set. Keep its
// order, then fill the mix from the same mood-seeded search pool so a
// usable queue is still created instead of silently doing nothing.
(ranked + candidates.filterNot { it.videoId.ifBlank { it.id } in rankedIds })
.distinctBy { it.videoId.ifBlank { it.id } }
.take(80)
}

val recentMoodHistory = runCatching {
val stored = JSONArray(preferences.getString("auto_mood_recent", "[]"))
(0 until stored.length()).mapNotNull { stored.optString(it).takeIf(String::isNotBlank) }
}.getOrDefault(emptyList())
val updatedMoodHistory = JSONArray().apply {
put(suggestion.mood)
(recentMoodHistory + before.selectedMood)
.filter { it.isNotBlank() && !it.equals(suggestion.mood, ignoreCase = true) }
.distinctBy { it.lowercase(Locale.ROOT) }
.take(5).forEach { put(it) }
}
preferences.edit().putString("auto_mood_recent", updatedMoodHistory.toString())
.putString("auto_mood_last", suggestion.mood)
.putString("auto_mood_reason", suggestion.reason)
.apply()

val current = _state.value
val currentMediaId = player.currentMediaItem?.mediaId.orEmpty()
val currentQueueIndex = player.currentMediaItemIndex
val stateQueueIndex = current.playlist.indexOfFirst {
it.videoId.ifBlank { it.id } == currentMediaId
}
val keepPlayingTrack = songs.isNotEmpty() &&
(player.isPlaying || player.playWhenReady) &&
player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED &&
currentMediaId.isNotBlank() && stateQueueIndex >= 0 && stateQueueIndex == currentQueueIndex
val moodQueue = if (keepPlayingTrack) {
val prefix = current.playlist.take(stateQueueIndex + 1)
val prefixIds = prefix.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
val upcoming = songs.filterNot { it.videoId.ifBlank { it.id } in prefixIds }
runCatching {
val newItems = upcoming.map { song ->
LosslessSource.register(song)
song.toMediaItem()
}
MainThreadPlayerGateway.dispatch("phone", "mood_queue_replace_upcoming") { activePlayer ->
var changed = false
if (currentQueueIndex + 1 < activePlayer.mediaItemCount) {
activePlayer.removeMediaItems(currentQueueIndex + 1, activePlayer.mediaItemCount)
changed = true
}
if (newItems.isNotEmpty()) {
activePlayer.addMediaItems(currentQueueIndex + 1, newItems)
changed = true
}
if (changed) {
com.example.kilo.playback.stability.PlaybackCommandLedger.recordQueueMutation(
activePlayer, "phone", "mood_queue_replace_upcoming"
)
}
}
}.onFailure { Log.w("VybeVM", "Could not replace upcoming mood queue; keeping current playback", it) }
prefix + upcoming
} else songs

_state.value = _state.value.copy(
moodSuggestion = suggestion,
isChoosingMood = false,
homeShelves = if (songs.isNotEmpty()) {
listOf(HomeShelf("${suggestion.mood} mix", songs, false)) +
current.homeShelves.filterNot { it.title.equals("${suggestion.mood} mix", ignoreCase = true) }
} else current.homeShelves,
playlist = if (songs.isNotEmpty()) moodQueue else current.playlist,
currentIndex = if (keepPlayingTrack) stateQueueIndex else 0
)
if (songs.isNotEmpty()) {
songs.take(5).forEach { song ->
LosslessSource.register(song)
song.videoId.takeIf(String::isNotBlank)?.let(::prefetchStream)
}
if (keepPlayingTrack) {
prefetchNextStream(stateQueueIndex)
Toast.makeText(getApplication(), "${suggestion.mood} added to what plays next", Toast.LENGTH_SHORT).show()
} else {
loadTrack(0, autoPlay = true)
}
} else {
Toast.makeText(getApplication(), "Your ${suggestion.mood} mix is not available right now", Toast.LENGTH_SHORT).show()
}
} catch (error: Exception) {
Log.w("VybeVM", "Could not choose a contextual mood", error)
_state.value = _state.value.copy(isChoosingMood = false)
Toast.makeText(getApplication(), "Could not find a mood mix right now", Toast.LENGTH_SHORT).show()
}
}
}

fun openPersonalizationWizard() {
_state.value = _state.value.copy(showPersonalizationWizard = true)
}

fun skipPersonalizationWizard() {
preferences.edit().putBoolean("personalization_pending", false)
.putBoolean("personalization_pending_${_state.value.activeAccountId}", false).apply()
_state.value = _state.value.copy(showPersonalizationWizard = false)
loadHome()
}

fun saveListenerProfile(profile: ListenerProfile, finishSetup: Boolean = false) {
val cleaned = profile.copy(
favoriteGenres = profile.favoriteGenres.intersect(PERSONALIZATION_GENRES.toSet()).take(128).toSet(),
followedArtists = profile.followedArtists.map(String::trim).filter(String::isNotBlank).distinct().take(50),
favoriteMoods = profile.favoriteMoods.intersect(PERSONALIZATION_MOODS.toSet()).take(128).toSet(),
favoriteLanguages = profile.favoriteLanguages.intersect(PERSONALIZATION_LANGUAGES.toSet()).take(40).toSet()
)
if (finishSetup && (cleaned.favoriteGenres.size < 3 || cleaned.favoriteMoods.size < 3)) {
Toast.makeText(getApplication(), "Choose at least 3 genres and 3 moods to finish setup.", Toast.LENGTH_LONG).show()
return
}
ProfileEngine.save(preferences, cleaned, _state.value.activeAccountId)
val audioSnapshot = equalizerController.setPreferredProfile(cleaned.audioPreference)
val setupEditor = preferences.edit()
.putBoolean("personalization_pending", false)
.putBoolean("personalization_pending_${_state.value.activeAccountId}", false)
if (finishSetup) {
setupEditor.putBoolean("setup_complete", true).putInt("setup_step", 11).commit()
} else {
setupEditor.apply()
}
val activeMood = cleaned.favoriteMoods.firstOrNull() ?: cleaned.favoriteGenres.firstOrNull() ?: "Discover"
preferences.edit().putString("discovery_mood", activeMood).apply()
val accounts = _state.value.accountsList.map { account ->
if (account.id == _state.value.activeAccountId) account.copy(favoriteGenre = activeMood) else account
}
persistAccounts(accounts, _state.value.activeAccountId)
_state.value = _state.value.copy(
isSetupComplete = finishSetup || _state.value.isSetupComplete,
setupStep = if (finishSetup) 11 else _state.value.setupStep,
currentScreen = if (finishSetup) ScreenNav.HOME else _state.value.currentScreen,
listenerProfile = cleaned,
equalizerSnapshot = audioSnapshot,
selectedMood = activeMood,
accountsList = accounts,
showPersonalizationWizard = false,
profileArtistSuggestions = emptyList()
)
loadHome()
}

fun toggleProfileGenre(genre: String) {
if (genre !in PERSONALIZATION_GENRES) return
val current = _state.value.listenerProfile
val genres = if (genre in current.favoriteGenres) current.favoriteGenres - genre else current.favoriteGenres + genre
val profile = current.copy(favoriteGenres = genres)
ProfileEngine.save(preferences, profile, _state.value.activeAccountId)
_state.value = _state.value.copy(listenerProfile = profile)
if (_state.value.isSetupComplete && !_state.value.showPersonalizationWizard) loadHome()
}

fun toggleProfileMood(mood: String) {
if (mood !in PERSONALIZATION_MOODS) return
val current = _state.value.listenerProfile
val moods = if (mood in current.favoriteMoods) current.favoriteMoods - mood else current.favoriteMoods + mood
val profile = current.copy(favoriteMoods = moods)
ProfileEngine.save(preferences, profile, _state.value.activeAccountId)
_state.value = _state.value.copy(listenerProfile = profile)
if (_state.value.isSetupComplete && !_state.value.showPersonalizationWizard) loadHome()
}

fun toggleProfileLanguage(language: String) {
if (language !in PERSONALIZATION_LANGUAGES) return
val current = _state.value.listenerProfile
val languages = if (language in current.favoriteLanguages) current.favoriteLanguages - language else current.favoriteLanguages + language
val profile = current.copy(favoriteLanguages = languages)
ProfileEngine.save(preferences, profile, _state.value.activeAccountId)
_state.value = _state.value.copy(listenerProfile = profile)
if (_state.value.isSetupComplete && !_state.value.showPersonalizationWizard) loadHome()
}

fun searchProfileArtists(query: String) {
if (query.isBlank()) {
_state.value = _state.value.copy(profileArtistSuggestions = emptyList())
return
}
viewModelScope.launch {
val artists = withContext(Dispatchers.IO) { YtRepo.searchArtists(query) }
_state.value = _state.value.copy(profileArtistSuggestions = artists)
}
}

fun toggleFollowedArtist(name: String) {
val current = _state.value.listenerProfile
val artists = current.followedArtists.toMutableList()
if (!artists.remove(name)) artists.add(name)
val profile = current.copy(followedArtists = artists.take(50))
ProfileEngine.save(preferences, profile, _state.value.activeAccountId)
_state.value = _state.value.copy(listenerProfile = profile)
}

fun setProfileChoices(discovery: String? = null, audio: String? = null, androidAuto: String? = null) {
val current = _state.value.listenerProfile
val profile = current.copy(
discoveryLevel = discovery ?: current.discoveryLevel,
audioPreference = audio ?: current.audioPreference,
androidAutoUsage = androidAuto ?: current.androidAutoUsage
)
ProfileEngine.save(preferences, profile, _state.value.activeAccountId)
_state.value = _state.value.copy(listenerProfile = profile)
}

fun resetPersonalization() {
val activeId = _state.value.activeAccountId
ProfileEngine.clear(preferences, activeId)
PlayedSongHistory.resetRecommendationSignals()
preferences.edit().remove("not_recommended_ids").apply()
val accounts = _state.value.accountsList.map { account ->
if (account.id == activeId) account.copy(favoriteGenre = "Discover") else account
}
persistAccounts(accounts, activeId)
preferences.edit().putString("discovery_mood", "Discover")
.putBoolean("personalization_pending_$activeId", true).apply()
_state.value = _state.value.copy(
listenerProfile = ListenerProfile(),
selectedMood = "Discover",
accountsList = accounts,
notRecommendedIds = emptySet(),
showPersonalizationWizard = true
)
HomeCache.set(emptyList())
loadHome()
}

fun requestResetAllAppData() {
_state.value = _state.value.copy(showResetAllDataDialog = true)
}

fun cancelResetAllAppData() {
_state.value = _state.value.copy(showResetAllDataDialog = false)
}

fun resetAllAppData() {
val app = getApplication<Application>()
val manager = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
val accepted = runCatching { manager?.clearApplicationUserData() == true }.getOrDefault(false)
if (!accepted) {
_state.value = _state.value.copy(showResetAllDataDialog = false)
Toast.makeText(app, "Kilo could not reset its app data. Try clearing it in Android Settings.", Toast.LENGTH_LONG).show()
}
}

fun rebuildProfile() {
val profile = _state.value.listenerProfile
val artists = (profile.followedArtists + Favorites.songs().map { it.artist } + PlayedSongHistory.recommendationArtists())
.filter(String::isNotBlank).distinct().take(50)
saveListenerProfile(profile.copy(followedArtists = artists))
}

fun exportProfileXml(uri: Uri) {
val result = runCatching {
val output = getApplication<Application>().contentResolver.openOutputStream(uri)
?: error("Could not open the selected file")
output.use { it.write(ProfileEngine.exportXml(_state.value.listenerProfile).toByteArray(Charsets.UTF_8)) }
}
Toast.makeText(getApplication(), if (result.isSuccess) "Profile exported as XML" else "Could not export profile XML", Toast.LENGTH_LONG).show()
}

fun importProfileXml(uri: Uri) {
val result = runCatching {
val input = getApplication<Application>().contentResolver.openInputStream(uri)
?: error("Could not open the selected file")
input.bufferedReader(Charsets.UTF_8).use { reader ->
ProfileEngine.parseXml(reader.readText()) ?: error("Invalid KILO profile XML")
}
}
result.onSuccess { saveListenerProfile(it) }
Toast.makeText(getApplication(), if (result.isSuccess) "Profile loaded from XML" else "Could not load that XML profile", Toast.LENGTH_LONG).show()
}

fun setAutoMixEnabled(enabled: Boolean) {
preferences.edit().putBoolean("auto_mix_enabled", enabled).apply()
_state.value = _state.value.copy(autoMixEnabled = enabled)
PlayerHolder.setCrossfadeAnalysisEnabled(enabled)
if (!enabled) {
PlayerHolder.cancelCrossfade("automix_disabled")
MainThreadPlayerGateway.setVolume(_state.value.outputVolume)
}
}

fun setAutoHealStreamGuardEnabled(enabled: Boolean) {
preferences.edit().putBoolean("auto_heal_stream_guard_enabled", enabled).apply()
_state.value = _state.value.copy(autoHealStreamGuardEnabled = enabled)
}

fun setAutoSkipUnplayableEnabled(enabled: Boolean) {
preferences.edit().putBoolean("auto_skip_unplayable_enabled", enabled).apply()
_state.value = _state.value.copy(autoSkipUnplayableEnabled = enabled)
}

fun setAndroidAutoPreservationEnabled(enabled: Boolean) {
preferences.edit().putBoolean("android_auto_preservation_enabled", enabled).apply()
_state.value = _state.value.copy(androidAutoPreservationEnabled = enabled)
}

fun setAutoResumeOnCarConnect(enabled: Boolean) {
preferences.edit().putBoolean("auto_resume_on_car_connect", enabled).apply()
_state.value = _state.value.copy(autoResumeOnCarConnect = enabled)
}

fun setPreserveQueueOnCarDisconnect(enabled: Boolean) {
preferences.edit().putBoolean("preserve_queue_on_car_disconnect", enabled).apply()
_state.value = _state.value.copy(preserveQueueOnCarDisconnect = enabled)
}

fun setCrossfadeDuration(durationMs: Long) {
val clampedDuration = durationMs.coerceIn(CrossfadeSettings.choicesMs.first(), CrossfadeSettings.choicesMs.last())
preferences.edit().putLong("harmony_crossfade_duration_ms", clampedDuration).apply()
_state.value = _state.value.copy(crossfadeDurationMs = clampedDuration)
if (PlayerHolder.isCrossfadeActive()) {
PlayerHolder.updateCrossfadeConfig(enabled = clampedDuration > 0, durationMs = clampedDuration)
}
}

fun toggleAutoConnectCar() {
val enabled = !_state.value.autoConnectCar
preferences.edit().putBoolean("auto_connect_car_enabled", enabled).apply()
_state.value = _state.value.copy(autoConnectCar = enabled)
}

fun openAndroidAuto() {
val app = getApplication<Application>()
val autoPackage = "com.google.android.projection.gearhead"
val launchIntent = app.packageManager.getLaunchIntentForPackage(autoPackage)
if (launchIntent != null) {
launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
runCatching { app.startActivity(launchIntent) }
return
}
Toast.makeText(app, "Connect to your car to launch VYBE on Android Auto.", Toast.LENGTH_LONG).show()
}

private suspend fun fetchVideoStream(videoId: String): VideoStreamInfo? = withContext(Dispatchers.IO) {
    val app = getApplication<Application>()
    val effectiveId = if (com.example.kilo.spotify.SpotifyPlaceholderResolver.isSpotifyPlaceholderId(videoId)) {
        com.example.kilo.spotify.SpotifyPlaceholderResolver.resolveToYouTubeVideoId(app, videoId)
            ?: return@withContext null
    } else {
        videoId
    }
    runCatching {
        StreamResolverProvider.getOrCreate(app).resolveVideo(effectiveId, maxHeight = 720)
    }.getOrNull()?.let { prism ->
        return@withContext VideoStreamInfo(
            videoUrl = prism.videoUrl,
            audioUrl = prism.audioUrl,
            userAgent = prism.userAgent,
            dashManifestUrl = null,
            requestHeaders = prism.requestHeaders
        )
    }
    YtRepo.fetchVideoStreamInfo(effectiveId)
}

private suspend fun fetchVideoStream(song: SongItemClean): VideoStreamInfo? = withContext(Dispatchers.IO) {
    val app = getApplication<Application>()
    val rawId = song.videoId.ifBlank { song.id }
    val effectiveId = when {
        com.example.kilo.spotify.SpotifyPlaceholderResolver.isSpotifyPlaceholderId(rawId) -> {
            com.example.kilo.spotify.SpotifyPlaceholderResolver.resolveToYouTubeVideoId(app, rawId)
        }
        rawId.isBlank() || rawId.startsWith("saavn_") || rawId.startsWith("local:") -> {
            YtRepo.searchSongs("${song.title} ${song.artist}").firstOrNull()?.videoId?.takeIf { it.isNotBlank() }
        }
        else -> rawId
    } ?: return@withContext null
    runCatching {
        StreamResolverProvider.getOrCreate(app).resolveVideo(effectiveId, maxHeight = 720)
    }.getOrNull()?.let { prism ->
        return@withContext VideoStreamInfo(
            videoUrl = prism.videoUrl,
            audioUrl = prism.audioUrl,
            userAgent = prism.userAgent,
            dashManifestUrl = null,
            requestHeaders = prism.requestHeaders
        )
    }
    YtRepo.fetchVideoStreamInfo(effectiveId)
}

fun toggleVideoMode() {
    videoJob?.cancel()
    _state.value = _state.value.copy(
        videoMode = !_state.value.videoMode,
        isLoadingStream = false
    )
}

fun playVideo(song: SongItemClean) {
    playSongFromShelf(song, listOf(song), "live_art")
    setFullScreenPlayer(true)
    _state.value = _state.value.copy(videoMode = true)
}

private fun startVideo(song: SongItemClean, positionMs: Long, shouldPlay: Boolean) {
if (song.videoId.isBlank() && song.title.isBlank()) return
playJob?.cancel()
videoJob?.cancel()
_state.value = _state.value.copy(videoMode = true, isLoadingStream = true)
videoJob = viewModelScope.launch {
try {
val stream = fetchVideoStream(song)
if (stream == null) {
_state.value = _state.value.copy(videoMode = false, isLoadingStream = false)
Toast.makeText(getApplication(), "Video stream unavailable for this track", Toast.LENGTH_SHORT).show()
return@launch
}
val isWebStream = stream.videoUrl.contains("c=WEB", ignoreCase = true) ||
    stream.userAgent.contains("Firefox", ignoreCase = true) ||
    stream.userAgent.contains("Chrome", ignoreCase = true)
val headers = buildMap {
    put("Accept-Encoding", "identity")
    putAll(stream.requestHeaders)
    if (isWebStream) {
        put("Referer", "https://www.youtube.com/")
        put("Origin", "https://www.youtube.com")
    }
}
val dataSourceFactory = DefaultHttpDataSource.Factory()
.setUserAgent(stream.userAgent)
.setConnectTimeoutMs(5_000)
.setReadTimeoutMs(8_000)
.setAllowCrossProtocolRedirects(true)
.setDefaultRequestProperties(headers)
val mediaFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)
val songItem = song.toMediaItem()
val mediaId = song.videoId.ifBlank { song.id }
val source = stream.dashManifestUrl?.let { manifestUrl ->
DashMediaSource.Factory(dataSourceFactory).createMediaSource(
    MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(manifestUrl)
        .setMediaMetadata(songItem.mediaMetadata)
        .build()
)
} ?: run {
val videoSource = mediaFactory.createMediaSource(
    MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(stream.videoUrl)
        .setMediaMetadata(songItem.mediaMetadata)
        .build()
)
stream.audioUrl?.let { audioUrl ->
MergingMediaSource(videoSource, mediaFactory.createMediaSource(MediaItem.fromUri(audioUrl)))
} ?: videoSource
}
MediaSourceAudit.beforeMutation("set_media_source:video_mode", player)
MainThreadPlayerGateway.setMediaSource(source)
if (positionMs > 0L) MainThreadPlayerGateway.seekTo(positionMs)
MainThreadPlayerGateway.prepare()
if (shouldPlay) MainThreadPlayerGateway.play() else MainThreadPlayerGateway.pause()
// Video mode reuses the same ExoPlayer session; attach the saved
// equalizer profile to its audio output as soon as the source changes.
updateAudioEffectSession(true)
_state.value = _state.value.copy(isLoadingStream = false)
} catch (_: Exception) {
_state.value = _state.value.copy(videoMode = false, isLoadingStream = false)
}
}
}

fun togglePlayerOverlayTab(tab: OverlayTab) {
val next = if (_state.value.playerOverlayTab == tab) OverlayTab.NONE else tab
_state.value = _state.value.copy(playerOverlayTab = next)
}

fun completeSetupStep(nextStep: Int) {
if (nextStep >= 4) {
finishQuickStart()
return
}
if (nextStep < 0) return
val step = nextStep.coerceIn(0, 3)
preferences.edit().putInt("setup_step", step).apply()
_state.value = _state.value.copy(setupStep = step)
}

private fun finishQuickStart() {
val current = _state.value
val activeMood = current.selectedMood.takeIf { it.isNotBlank() } ?: "Discover"
ProfileEngine.save(preferences, current.listenerProfile, current.activeAccountId)
preferences.edit()
.putBoolean("setup_complete", true)
.putInt("setup_step", 11)
.putBoolean("personalization_pending", false)
.putBoolean("personalization_pending_${current.activeAccountId}", false)
.putString("discovery_mood", activeMood)
.apply()
_state.value = current.copy(
isSetupComplete = true,
setupStep = 11,
currentScreen = ScreenNav.HOME,
selectedMood = activeMood,
showPersonalizationWizard = false
)
loadHome()
}

fun playJourney(journeyId: String) {
val preview = _state.value.journeyPreviews.firstOrNull { it.id == journeyId } ?: return
playCachedTrackIds(preview.trackIds, preview.title, "phone_journey")
}

fun resetTripBuilderStatus() {
if (!_state.value.tripBuilderBusy) {
_state.value = _state.value.copy(tripBuilderStatus = "")
}
}

fun suggestedRoadMixName(): String {
val existingNames = _state.value.savedPlaylists.mapTo(mutableSetOf()) { it.name.trim().lowercase() }
var index = 1
while ("road mix #$index" in existingNames) index++
return "Road Mix #$index"
}

fun playTripOnline(mood: String, durationHours: Int, playlistName: String) {
buildTrip(mood, durationHours, playlistName, prepareOffline = false)
}

fun prepareTripOffline(mood: String, durationHours: Int, playlistName: String) {
buildTrip(mood, durationHours, playlistName, prepareOffline = true)
}

private fun buildTrip(mood: String, durationHours: Int, playlistName: String, prepareOffline: Boolean) {
if (_state.value.tripBuilderBusy) return
val hours = durationHours.coerceIn(1, 999)
val durationMinutes = hours * 60
val cleanMood = mood.trim().ifBlank { "Road Trip" }
val cleanPlaylistName = playlistName.trim().take(80).ifBlank { suggestedRoadMixName() }
preferences.edit()
.putString("trip_builder_mood", cleanMood)
.putInt("trip_builder_duration_minutes", durationMinutes)
.remove("trip_builder_destination")
.apply()
if (prepareOffline && _state.value.downloadDirectoryUri.isNullOrBlank()) {
val message = "Choose a download folder in Settings before preparing an offline trip."
_state.value = _state.value.copy(tripBuilderStatus = message)
Toast.makeText(getApplication(), message, Toast.LENGTH_LONG).show()
return
}

_state.value = _state.value.copy(
tripBuilderBusy = true,
tripBuilderStatus = if (prepareOffline) "Building your $hours-hour $cleanMood trip pack..."
else "Finding music for your $hours-hour $cleanMood trip..."
)
tripBuilderJob?.cancel()
tripBuilderJob = viewModelScope.launch {
try {
val queue = buildTripQueue(cleanMood, durationMinutes, includeDownloaded = prepareOffline)
if (queue.isEmpty()) {
_state.value = _state.value.copy(
tripBuilderBusy = false,
tripBuilderStatus = "No playable music was found. Try another mood or check your connection."
)
return@launch
}

val actualMinutes = (queue.sumOf { it.durationMs.coerceAtLeast(0L) } / 60_000L).coerceAtLeast(1L)
val savedName = saveTripMixPlaylist(cleanPlaylistName, queue)
if (!prepareOffline) {
_state.value = _state.value.copy(
tripBuilderBusy = false,
tripBuilderStatus = "Online mix ready \u00B7 about $actualMinutes minutes \u00B7 ${queue.size} tracks \u00B7 saved as $savedName"
)
// Hand the selected queue to the current playback flow unchanged.
playSongFromShelf(queue.first(), queue, selectionSource = "trip_builder_online")
return@launch
}

var completed = 0
var failedTitle: String? = null
for ((index, song) in queue.withIndex()) {
val current = _state.value
val alreadyDownloaded = song.isDownloaded || current.downloadedSongs.any { it.id == song.id }
if (alreadyDownloaded) {
completed++
continue
}
if (song.videoId.isBlank()) {
continue
}
_state.value = current.copy(
tripBuilderBusy = true,
tripBuilderStatus = "Saving ${index + 1} of ${queue.size} \u00B7 ${song.title}"
)
toggleDownloadSong(song)
while (song.id in _state.value.downloadsInProgress) delay(250L)
if (_state.value.downloadedSongs.any { it.id == song.id }) {
completed++
} else {
failedTitle = song.title
break
}
}
val resultMessage = if (failedTitle == null) {
"Offline mix ready \u00B7 about $actualMinutes minutes across $completed saved tracks \u00B7 playlist $savedName added to Library."
} else {
"Saved $completed tracks, then stopped at $failedTitle. Playlist $savedName is in Library; check the download message and try again."
}
_state.value = _state.value.copy(tripBuilderBusy = false, tripBuilderStatus = resultMessage)
} catch (cancelled: CancellationException) {
throw cancelled
} catch (error: Exception) {
Log.e("TripBuilder", "Could not build trip mood=$cleanMood durationHours=$hours offline=$prepareOffline", error)
_state.value = _state.value.copy(
tripBuilderBusy = false,
tripBuilderStatus = "Could not build this trip. Please try again."
)
} finally {
if (_state.value.tripBuilderBusy) {
_state.value = _state.value.copy(tripBuilderBusy = false)
}
}
}
}

private suspend fun buildTripQueue(
mood: String,
durationMinutes: Int,
includeDownloaded: Boolean
): List<SongItemClean> {
val current = _state.value
val localCandidates = buildList {
addAll(current.homeShelves.flatMap { it.songs })
addAll(current.playlist)
addAll(current.quickPicks)
addAll(current.companionSongs)
addAll(current.favoriteIds.mapNotNull { id ->
current.homeShelves.asSequence().flatMap { it.songs.asSequence() }.firstOrNull { it.id == id }
?: current.playlist.firstOrNull { it.id == id }
})
if (includeDownloaded) addAll(current.downloadedSongs)
}.asSequence()
.filter { it.id.isNotBlank() }
.filter { it.id !in current.notRecommendedIds && it.videoId !in current.notRecommendedIds }
.filter { !current.filterMatureContent || !it.isExplicit }
.filter { includeDownloaded && it.isDownloaded || it.videoId.isNotBlank() }
.distinctBy { it.videoId.ifBlank { it.id } }
.toList()

val targetDurationMs = durationMinutes.toLong() * 60_000L
val localDurationMs = localCandidates.sumOf { it.durationMs.coerceAtLeast(0L) }
val moodSeeds: List<com.example.kilo.mood.MoodCandidateSeed> = if (localDurationMs < targetDurationMs || localCandidates.size < 8) {
MoodRecommendationEngine.candidateSeeds(
mood = mood,
favoriteGenres = current.listenerProfile.favoriteGenres,
preferredArtists = current.listenerProfile.followedArtists,
preferredLanguages = current.listenerProfile.favoriteLanguages,
limit = 2
)
} else emptyList()
val queryResults: List<Pair<String, List<SongItemClean>>> = if (moodSeeds.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
coroutineScope {
moodSeeds.map { seed ->
async(Dispatchers.IO) {
seed.query to runCatching { YtRepo.searchSongs(seed.query) }.getOrDefault(emptyList())
}
}.awaitAll()
}
}
val networkCandidates = queryResults.flatMap { it.second }
val candidates = (localCandidates + networkCandidates)
.asSequence()
.filter { it.id !in current.notRecommendedIds && it.videoId !in current.notRecommendedIds }
.filter { !current.filterMatureContent || !it.isExplicit }
.filter { includeDownloaded && it.isDownloaded || it.videoId.isNotBlank() }
.distinctBy { it.videoId.ifBlank { it.id } }
.toList()
if (candidates.isEmpty()) return emptyList()

val events = withContext(Dispatchers.IO) { PlayedSongHistory.listeningEvents(500) }
val ranked = rankMoodSongs(
candidates, mood, current, events, Favorites.songs(),
moodCandidateGenreHints(queryResults, moodSeeds)
).map { it.id }
val byId = candidates.associateBy { it.id }
val ordered = ranked.mapNotNull(byId::get)
val selected = mutableListOf<SongItemClean>()
var coveredMs = 0L
for (song in ordered) {
selected += song
coveredMs += song.durationMs.coerceAtLeast(0L)
if (coveredMs >= targetDurationMs) break
}
return selected
}

private fun saveTripMixPlaylist(name: String, songs: List<SongItemClean>): String {
val cleanName = name.trim().take(80).ifBlank { suggestedRoadMixName() }
val playlist = SavedPlaylist("road-mix-${java.util.UUID.randomUUID()}", cleanName, songs.toList())
persistSavedPlaylists(_state.value.savedPlaylists + playlist)
return cleanName
}

fun playTimeCapsule(capsuleId: String) {
val capsule = _state.value.timeCapsules.firstOrNull { it.id == capsuleId } ?: return
playCachedTrackIds(capsule.trackIds, capsule.title, "phone_time_machine")
}

fun playDiscoveryTrack(trackId: String, sectionTitle: String) {
val current = _state.value
val queue = current.discoveryRadarSections.firstOrNull { sectionTitle == it.title }
?.tracks?.map { it.id } ?: listOf(trackId)
playCachedTrackIds(listOf(trackId) + queue, sectionTitle, "phone_discovery_radar")
}

private fun playCachedTrackIds(trackIds: List<String>, label: String, source: String) {
val current = _state.value
val songsById = current.companionSongs.associateBy { it.id }
val queue = trackIds.distinct().mapNotNull(songsById::get)
.filter { it.videoId.isNotBlank() }
val first = queue.firstOrNull()
if (first == null) {
Toast.makeText(getApplication(), "No playable tracks are cached for " + label, Toast.LENGTH_SHORT).show()
return
}
playSongFromShelf(first, queue, selectionSource = source)
}

fun selectHomeCategory(category: String) {
_state.value = _state.value.copy(activeHomeTab = category)
}

fun toggleCustomization(key: String, enabled: Boolean) {
if (UI_CUSTOMIZATION_OPTIONS.none { it.key == key }) return
if (key == "glassPanels" && _state.value.activeSkin.glassLocked && !enabled) return
preferences.edit().putBoolean("ui_$key", enabled).apply()
_state.value = _state.value.copy(uiCustomizations = _state.value.uiCustomizations + (key to enabled))
}

fun setHomeLayout(id: String) {
val preset = HOME_LAYOUT_PRESETS.firstOrNull { it.id == id } ?: return
val nextOrder = if (id == "custom") _state.value.customHomeSectionOrder else preset.sectionOrder
preferences.edit().putString("home_layout_id", id).apply()
_state.value = _state.value.copy(homeLayoutId = id, customHomeSectionOrder = nextOrder)
}

fun moveCustomHomeSection(sectionId: String, offset: Int) {
val order = _state.value.customHomeSectionOrder.toMutableList()
val index = order.indexOf(sectionId)
val target = index + offset
if (index < 0 || target !in order.indices) return
val moved = order.removeAt(index)
order.add(target, moved)
val safe = order + DEFAULT_HOME_SECTION_ORDER.filterNot { it in order }
preferences.edit().putString("custom_home_section_order", safe.joinToString(",")).apply()
_state.value = _state.value.copy(customHomeSectionOrder = safe)
}

fun setCustomHomeSectionVisible(sectionId: String, visible: Boolean) {
if (HOME_SECTION_OPTIONS.none { it.id == sectionId }) return
val hidden = if (visible) _state.value.hiddenHomeSections - sectionId else _state.value.hiddenHomeSections + sectionId
preferences.edit().putStringSet("hidden_home_sections", hidden).apply()
_state.value = _state.value.copy(hiddenHomeSections = hidden)
}

fun setDownloadDirectory(uri: Uri?) {
if (uri == null) return
val persisted = runCatching {
getApplication<Application>().contentResolver.takePersistableUriPermission(
uri,
Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
)
}
if (persisted.isFailure) return
preferences.edit().putString("download_directory_uri", uri.toString()).apply()
_state.value = _state.value.copy(downloadDirectoryUri = uri.toString())
Toast.makeText(getApplication(), "Download folder saved. Scanning for audio files…", Toast.LENGTH_SHORT).show()
scanDownloadedFolder(showMessage = true)
refreshKaraokeRecordings()
}

fun scanDownloadedFolder(showMessage: Boolean = true) {
val app = getApplication<Application>()
val treeUri = _state.value.downloadDirectoryUri?.let(Uri::parse)
if (treeUri == null) {
if (showMessage) Toast.makeText(app, "Choose a music folder in Settings first.", Toast.LENGTH_LONG).show()
return
}
_state.value = _state.value.copy(isScanningDownloads = true)
viewModelScope.launch {
val result = withContext(Dispatchers.IO) {
runCatching {
val resolver = app.contentResolver
val treeId = DocumentsContract.getTreeDocumentId(treeUri)
val scanned = mutableListOf<SongItemClean>()
val visited = mutableSetOf<String>()
val projection = arrayOf(
DocumentsContract.Document.COLUMN_DOCUMENT_ID,
DocumentsContract.Document.COLUMN_DISPLAY_NAME,
DocumentsContract.Document.COLUMN_MIME_TYPE
)
suspend fun scanDirectory(parentId: String) {
if (!visited.add(parentId)) return
val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
while (cursor.moveToNext()) {
val documentId = cursor.getString(idCol) ?: continue
val name = cursor.getString(nameCol).orEmpty()
val mime = cursor.getString(mimeCol).orEmpty()
if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
if (!name.equals(com.example.kilo.karaoke.KaraokeRecorder.RECORDING_FOLDER, ignoreCase = true)) {
scanDirectory(documentId)
}
continue
}
if (name.contains(" Karaoke No ", ignoreCase = true)) continue
val extension = name.substringAfterLast('.', "").lowercase()
if (!mime.startsWith("audio/") && extension !in setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "aiff")) continue
val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
val stableHash = MessageDigest.getInstance("SHA-256")
.digest(documentId.toByteArray())
.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
val id = "local:" + stableHash
val retriever = android.media.MediaMetadataRetriever()
val metadata = runCatching {
retriever.setDataSource(app, fileUri)
val duration = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
val title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.', name)
val artist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
?.takeIf { it.isNotBlank() } ?: "Unknown artist"
val album = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
listOf(title, artist, album, duration.toString())
}.getOrNull()
runCatching { retriever.release() }
if (metadata != null) {
scanned += SongItemClean(
id = id,
videoId = "",
title = metadata[0],
artist = metadata[1],
album = metadata[2],
coverUrl = "",
audioUrl = fileUri.toString(),
durationMs = metadata[3].toLongOrNull() ?: 0L,
codecInfo = (extension.ifBlank { mime.substringAfter('/', "audio").uppercase() }).uppercase() + " • Offline file",
isDownloaded = true,
themeColor = 0xFFFF7043L
)
}
}
}
}
scanDirectory(treeId)
scanned.distinctBy { it.id }
}
}
if (result.isFailure) {
Log.w("KiloDownloads", "Could not scan selected audio folder", result.exceptionOrNull())
_state.value = _state.value.copy(isScanningDownloads = false)
if (showMessage) withContext(Dispatchers.Main) {
Toast.makeText(app, "Could not scan this folder. Check folder access in Settings.", Toast.LENGTH_LONG).show()
}
return@launch
}
val songs = result.getOrThrow()
val downloads = runCatching { JSONObject(preferences.getString("downloaded_song_uris", "{}") ?: "{}") }.getOrDefault(JSONObject())
val currentIds = songs.mapTo(mutableSetOf()) { it.id }
val staleLocalIds = downloads.keys().asSequence().filter { it.startsWith("local:") && it !in currentIds }.toList()
staleLocalIds.forEach(downloads::remove)
songs.forEach { downloads.put(it.id, it.audioUrl) }
preferences.edit().putString("downloaded_song_uris", downloads.toString()).apply()
val existingDownloads = _state.value.downloadedSongs.filterNot { it.id.startsWith("local:") }
persistDownloadedSongs((existingDownloads + songs).distinctBy { it.id })
_state.value = _state.value.copy(isScanningDownloads = false)
if (showMessage) {
val message = if (result.isSuccess) "Found " + songs.size + " audio files in your music folder."
else "Couldn’t scan this folder. Check folder access in Settings."
Toast.makeText(app, message, Toast.LENGTH_LONG).show()
}
}
}

/** Adds a user-selected FLAC to the vault without copying or changing playback sources. */
fun importFlac(uri: Uri) {
val app = getApplication<Application>()
if (_state.value.isScanningDownloads) return
_state.value = _state.value.copy(isScanningDownloads = true)
viewModelScope.launch {
val result = withContext(Dispatchers.IO) {
runCatching {
val mime = app.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
val displayName = app.contentResolver.query(
uri,
arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
null,
null,
null
)?.use { cursor ->
if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
}.orEmpty().ifBlank { uri.lastPathSegment.orEmpty() }
require(displayName.endsWith(".flac", ignoreCase = true) || mime in setOf("audio/flac", "audio/x-flac", "audio/x-oggflac")) {
"Select a FLAC audio file."
}
app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)

val retriever = android.media.MediaMetadataRetriever()
val metadata = try {
retriever.setDataSource(app, uri)
val title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
?.takeIf(String::isNotBlank) ?: displayName.substringBeforeLast('.', displayName)
val artist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
?.takeIf(String::isNotBlank) ?: "Unknown artist"
val album = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
val duration = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
listOf(title, artist, album, duration.toString())
} finally {
runCatching { retriever.release() }
}
val stableHash = MessageDigest.getInstance("SHA-256")
.digest(uri.toString().toByteArray())
.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
SongItemClean(
id = "import:flac:$stableHash",
videoId = "",
title = metadata[0],
artist = metadata[1],
album = metadata[2],
coverUrl = "",
audioUrl = uri.toString(),
durationMs = metadata[3].toLongOrNull() ?: 0L,
codecInfo = "FLAC • Offline import",
isDownloaded = true,
themeColor = 0xFFFF7043L
)
}
}

_state.value = _state.value.copy(isScanningDownloads = false)
val imported = result.getOrNull()
if (imported == null) {
val detail = result.exceptionOrNull()?.localizedMessage?.takeIf(String::isNotBlank) ?: "Could not read this file."
Toast.makeText(app, "FLAC import failed: $detail", Toast.LENGTH_LONG).show()
return@launch
}

val downloads = runCatching {
JSONObject(preferences.getString("downloaded_song_uris", "{}") ?: "{}")
}.getOrDefault(JSONObject())
if (downloads.optString(imported.id) == imported.audioUrl) {
Toast.makeText(app, "This FLAC is already in your Offline Vault.", Toast.LENGTH_SHORT).show()
return@launch
}
downloads.put(imported.id, imported.audioUrl)
preferences.edit().putString("downloaded_song_uris", downloads.toString()).apply()
persistDownloadedSongs((_state.value.downloadedSongs + imported).distinctBy { it.id })
Toast.makeText(app, "Imported ${imported.title} to your Offline Vault.", Toast.LENGTH_SHORT).show()
}
}

fun toggleAutoMenu(menu: String) {
val current = _state.value.selectedAutoMenus.toMutableList()
if (current.contains(menu)) {
if (current.size > 1) current.remove(menu)
} else current.add(menu)
_state.value = _state.value.copy(selectedAutoMenus = current)
}

fun cycleQuality(type: String) {
val levels = listOf("Lossless", "High (320kbps)", "Normal (160kbps)")
when (type) {
"wifi" -> _state.value = _state.value.copy(
wifiQuality = levels[(levels.indexOf(_state.value.wifiQuality) + 1) % levels.size]
)
"mobile" -> _state.value = _state.value.copy(
mobileQuality = levels[(levels.indexOf(_state.value.mobileQuality) + 1) % levels.size]
)
}
}

fun setStreamingQuality(value: String) {
val preset = AudioQualityPreset.fromPreference(value)
preferences.edit().putString("streaming_quality", preset.label).apply()
_state.value = _state.value.copy(streamingQuality = preset.label)
}

fun setDownloadQuality(value: String) {
val preset = AudioQualityPreset.fromPreference(value)
preferences.edit().putString("download_quality", preset.label).apply()
_state.value = _state.value.copy(downloadQuality = preset.label)
}

fun setSourceMode(mode: String) {
val validMode = when (mode) {
"spotify_only", "youtube_only", "both" -> mode
else -> "both"
}
preferences.edit().putString("source_mode", validMode).apply()
_state.value = _state.value.copy(sourceMode = validMode)
// Notify registry to refresh providers
HybridSourceRegistry.setSourceMode(getApplication<Application>(), validMode)
reloadHome()
}

fun configureLosslessSource(url: String, token: String, provider: String = "Custom source") {
val app = getApplication<Application>()
val cleanedUrl = url.trim().trimEnd('/')
_state.value = _state.value.copy(losslessSourceStatus = "Checking source…")
viewModelScope.launch {
val outcome = withContext(Dispatchers.IO) {
runCatching { LosslessSource.testAndSave(app, cleanedUrl, token.trim(), provider) }
}
val status = outcome.getOrElse { "Could not connect: ${it.localizedMessage ?: "check the URL"}" }
_state.value = _state.value.copy(
losslessSourceUrl = if (outcome.isSuccess) cleanedUrl else _state.value.losslessSourceUrl,
losslessSourceProvider = if (outcome.isSuccess) provider else _state.value.losslessSourceProvider,
losslessSourceEnabled = outcome.isSuccess,
losslessSourceHasToken = LosslessSource.hasToken(app),
losslessSourceStatus = status
)
}
}

fun disableLosslessSource() {
val app = getApplication<Application>()
LosslessSource.disable(app)
_state.value = _state.value.copy(
losslessSourceEnabled = false,
losslessSourceStatus = "YouTube Music fallback enabled"
)
}

fun setSpotifyEnabled(enabled: Boolean) {
val app = getApplication<Application>()
HybridSourceRegistry.setSourceEnabled(app, HybridSourceRegistry.SOURCE_ID_SPOTIFY, enabled)
_state.value = _state.value.copy(
spotifyEnabled = enabled,
spotifyStatus = if (enabled) "Spotify active • hybrid playback ready" else "Spotify disabled"
)
}

fun checkSpotifyStatus() {
val app = getApplication<Application>()
HybridSourceRegistry.ensureInitialized(app)
val isEnabled = HybridSourceRegistry.isSpotifyEnabled(app)
val isLoggedIn = SpotifyAuthManager.isLoggedIn(app)
val status = if (!isEnabled) "Spotify disabled"
else if (isLoggedIn) "Connected • Spotify Web Session active"
else "Not signed in"
_state.value = _state.value.copy(
spotifyEnabled = isEnabled,
spotifyLoggedIn = isLoggedIn,
spotifyStatus = status
)
// Load Spotify library if logged in
if (isLoggedIn) {
loadSpotifyLibrary()
}
}

fun openSpotifyLogin() {
_state.value = _state.value.copy(showSpotifyLoginDialog = true)
}

fun onSpotifyLoginSuccess() {
    onSpotifyAuthenticated(null)
}

fun onSpotifyAuthenticated(accessToken: String? = null) {
    val app = getApplication<Application>()
    Log.d("KiloSpotify", "onSpotifyAuthenticated triggered with token: ${accessToken?.take(10)}...")
    checkSpotifyStatus()
    HybridSourceRegistry.setSourceEnabled(app, HybridSourceRegistry.SOURCE_ID_SPOTIFY, true)
    _state.value = _state.value.copy(
        showSpotifyLoginDialog = false,
        spotifyEnabled = true,
        spotifyLoggedIn = true,
        spotifyStatus = "Connected • Spotify Web Session active"
    )
    _spotifySyncStatus.value = "Spotify connected — fetching your playlists & Liked Songs..."

    // Launch the entire import on viewModelScope (IO dispatcher) so closing dialog never cancels it
    viewModelScope.launch(Dispatchers.IO) {
        try {
            Log.d("KiloSpotify", "Starting Spotify library and playlist sync on viewModelScope...")
            val spotifyAuth = com.example.kilo.spotify.SpotifyAuth(app)
            val token = accessToken ?: spotifyAuth.getAccessToken()

            // Use waterfall extraction - if token is blank, still try embedded data, OAuth, cache, etc.
            if (token.isNullOrBlank()) {
                Log.d("KiloSpotify", "No access token available, falling through to waterfall extraction")
            }

            _spotifySyncStatus.value = "Spotify connected — fetching your playlists & Liked Songs..."

            val config = ConfiguredSource(
                id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
                name = "Spotify",
                type = SourceType.SPOTIFY,
                enabled = true,
                priority = 0
            )
            val provider = SpotifySourceProvider(app, config)
            val playlists = runCatching { provider.fetchUserPlaylists(30) }.getOrDefault(emptyList())
            val likedSongs = runCatching { provider.fetchLikedTracks(50) }.getOrDefault(emptyList())

            val playlistCount = playlists.size
            val trackCount = likedSongs.size
            val totalItems = playlistCount + trackCount
            Log.d("KiloSpotify", "Fetched $playlistCount playlists and $trackCount Liked Songs")

            if (totalItems == 0) {
                _spotifySyncStatus.value = "Connected to Spotify, but no playlists or Liked Songs were returned."
                Log.d("KiloSpotify", "No playlists or Liked Songs returned from Spotify")
            } else {
                _spotifySyncStatus.value = "Imported $playlistCount playlists and $trackCount tracks from Spotify."
                Log.d("KiloSpotify", "Imported $playlistCount playlists and $trackCount tracks from Spotify.")
            }

            // Also refresh Spotify UI feeds and trigger background import pipeline
            loadSpotifyPlaylists(force = true)
            loadSpotifyNewReleases(force = true)
            loadSpotifyFeaturedPlaylists(force = true)
            loadSpotifyCategories(force = true)
            loadSpotifyLibrary()
            syncSpotifyLibraryInBackground()
        } catch (e: Exception) {
            Log.e("KiloSpotify", "Spotify import failed", e)
            _spotifySyncStatus.value = "Spotify import failed: ${e.message ?: "Unknown error"}"
        }
    }
}

fun loadSpotifyLibrary() {
if (!_state.value.spotifyLoggedIn) return
viewModelScope.launch {
try {
val config = ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true,
priority = 0
)
val provider = SpotifySourceProvider(getApplication<Application>(), config)
val library = withContext(Dispatchers.IO) {
provider.fetchLibrary(50)
}
_state.value = _state.value.copy(
spotifyLibrary = library
)
Log.d("KiloSpotify", "Library loaded via API: ${library.likedSongs.size} liked, ${library.playlists.size} playlists, ${library.albums.size} albums, ${library.artists.size} artists")
} catch (c: CancellationException) {
throw c
} catch (t: Throwable) {
Log.w("KiloSpotify", "loadSpotifyLibrary failed", t)
}
}
}

/**
* Updates the playback state from Spotify WebView for system integration
* (notifications, Android Auto, media session)
*/
fun updateSpotifyWebViewPlaybackState(synced: SyncedPlaybackState) {
// This would update the MediaController/ExoPlayer with Spotify playback state
// For now, we just update the state model
_state.value = _state.value.copy(
spotifyWebViewPlaybackState = synced
)

// If Spotify WebView is playing, we might want to update the player
// The actual audio still plays in WebView, but we sync metadata for notifications
if (synced.isPlaying) {
// Update media session metadata for notifications/Android Auto
// This would integrate with PlayerHolder or a separate MediaController
}
}

fun updateSpotifyLibrary(library: SpotifyLibrary) {
_state.value = _state.value.copy(
spotifyLibrary = library
)
Log.d("KiloSpotify", "Library synced: ${library.likedSongs.size} tracks, ${library.albums.size} albums, ${library.artists.size} artists, ${library.playlists.size} playlists")

// Match Spotify library tracks to YouTube Music using YtRepo with bounded concurrency
viewModelScope.launch(Dispatchers.IO) {
val semaphore = Semaphore(4)
val matchedTracks = mutableMapOf<String, SongItemClean>()
val likedSongs = library.likedSongs
val totalTracks = likedSongs.size
var processedCount = 0

likedSongs.map { savedTrack ->
async(Dispatchers.IO) {
semaphore.withPermit {
val track = savedTrack.track
val query = "${track.name} ${track.artists.map { it.name }.joinToString(", ")}"
try {
val results = dYtRepo.searchSongs(query)
val bestMatch = results.firstOrNull { result ->
// Basic matching: check if artist name appears in result
val resultArtist = result.artist.lowercase(Locale.ROOT)
val trackArtists = track.artists.map { it.name.lowercase(Locale.ROOT) }
trackArtists.any { resultArtist.contains(it) } &&
result.title.lowercase(Locale.ROOT).contains(track.name.lowercase(Locale.ROOT).take(20))
}
if (bestMatch != null) {
// Create SongItemClean with Spotify metadata preserved
val matched = bestMatch.copy(
id = "spotify_matched_${track.uri}",
spotifyUri = track.uri,
spotifyId = track.uid,
source = "spotify_matched"
)
matchedTracks[track.uri] = matched
}
} catch (e: Exception) {
Log.w("KiloSpotify", "Failed to match track ${track.name}: ${e.message}")
} finally {
processedCount++
if (processedCount % 20 == 0 || processedCount == totalTracks) {
Log.d("KiloSpotify", "Matched $processedCount/$totalTracks Spotify tracks to YouTube Music")
}
}
}
}
}.awaitAll()

// Update state with matched tracks
_state.value = _state.value.copy(
spotifyLibraryMatched = matchedTracks.toMap()
)
Log.d("KiloSpotify", "Library matching complete: ${matchedTracks.size}/${totalTracks} tracks matched")
}
}

fun loadMoreSpotifyArtists() {
// Fetch more followed artists from Spotify
viewModelScope.launch {
val provider = SpotifySourceProvider(getApplication<Application>(), ConfiguredSource(
id = HybridSourceRegistry.SOURCE_ID_SPOTIFY,
name = "Spotify",
type = SourceType.SPOTIFY,
enabled = true
))
val moreArtists = provider.fetchFollowedArtists(limit = 50)
// This would need to be merged with existing library
// For now, just log
Log.d("KiloSpotify", "Loaded ${moreArtists.size} more followed artists")
}
}

fun signOutSpotify() {
val app = getApplication<Application>()
SpotifyAuthManager.clearSession(app)
HybridSourceRegistry.setSourceEnabled(app, HybridSourceRegistry.SOURCE_ID_SPOTIFY, true)
_state.value = _state.value.copy(
spotifyLoggedIn = false,
spotifyStatus = "Signed out • Tap to sign in again"
)
}

fun toggleDownloadWifiOnly(enabled: Boolean) { _state.value = _state.value.copy(downloadWifiOnly = enabled) }

fun setSkin(skin: SkinTheme) {
    preferences.edit().putInt("active_skin", skin.ordinal).apply()
    val layoutPreset = when (skin.layoutFamily) {
        0 -> "balanced"
        1 -> "compact"
        2 -> "discovery"
        3 -> "editorial"
        4 -> "quick"
        5 -> "compact"
        6 -> "library"
        else -> "editorial"
    }
    val frostMode = if (skin.glassStyle) 2 else if (skin.layoutFamily in listOf(3, 7)) 1 else 0
    val cornerPreset = when {
        skin.cardRadius <= 6 -> 2 // Sharp
        skin.cardRadius >= 24 -> 0 // Soft
        else -> 1 // Balanced
    }
    val compact = skin.layoutFamily in listOf(1, 5, 7)
    preferences.edit()
        .putString("home_layout_id", layoutPreset)
        .putInt("theme_frost_mode", frostMode)
        .putInt("theme_corner_preset", cornerPreset)
        .putBoolean("theme_compact_density", compact)
        .apply()
    val customizations = if (skin.glassLocked) {
        preferences.edit().putBoolean("ui_glassPanels", true).apply()
        _state.value.uiCustomizations + ("glassPanels" to true)
    } else _state.value.uiCustomizations
    _state.value = _state.value.copy(
        activeSkin = skin,
        uiCustomizations = customizations,
        homeLayoutId = layoutPreset,
        themeFrostMode = frostMode,
        themeCornerPreset = cornerPreset,
        themeCompactDensity = compact
    )
}

fun setAppTheme(themeId: String) {
preferences.edit().putString("app_theme_id", themeId).apply()
val matchingSkin = SkinTheme.values().firstOrNull { it.name.equals(themeId, ignoreCase = true) } ?: SkinTheme .SUNSET_GLASS
setSkin(matchingSkin)
}

fun setThemeGlowIntensity(intensity: Float) {
val clamped = intensity.coerceIn(0f, 1f)
preferences.edit().putFloat("theme_glow_intensity", clamped).apply()
_state.value = _state.value.copy(themeGlowIntensity = clamped)
}

fun setThemeFrostMode(mode: Int) {
val clamped = mode.coerceIn(0, 2)
preferences.edit().putInt("theme_frost_mode", clamped).apply()
_state.value = _state.value.copy(themeFrostMode = clamped)
}

fun setThemeOledBlack(enabled: Boolean) {
preferences.edit().putBoolean("theme_oled_black", enabled).apply()
_state.value = _state.value.copy(themeOledBlack = enabled)
}

fun setThemeCornerPreset(preset: Int) {
val clamped = preset.coerceIn(-1, 2)
preferences.edit().putInt("theme_corner_preset", clamped).apply()
_state.value = _state.value.copy(themeCornerPreset = clamped)
}

fun setThemeCompactDensity(compact: Boolean) {
preferences.edit().putBoolean("theme_compact_density", compact).apply()
_state.value = _state.value.copy(themeCompactDensity = compact)
}

    private fun updateAudioEffectSession(open: Boolean) {
        val nextId = if (open) player.audioSessionId else C.AUDIO_SESSION_ID_UNSET
        if (nextId == advertisedAudioEffectSessionId) return
        advertisedAudioEffectSessionId = if (nextId > 0) nextId else C.AUDIO_SESSION_ID_UNSET
        if (nextId > 0) {
            viewModelScope.launch(Dispatchers.IO) {
                val snapshot = equalizerController.attach(nextId)
                _state.value = _state.value.copy(equalizerSnapshot = snapshot)
            }
        }
    }

fun openEqualizer() {
val sessionId = player.audioSessionId
val snapshot = if (sessionId > 0) equalizerController.attach(sessionId) else EqualizerSnapshot()
_state.value = _state.value.copy(equalizerSnapshot = snapshot)
setScreen(ScreenNav.EQUALIZER)
}

fun setSoundProfile(profileId: String) {
if (profileId == SoundProfileRepository.ORIGINAL) {
_state.value = _state.value.copy(equalizerSnapshot = equalizerController.setEnabled(false))
}
AudioEngine.selectProfile(getApplication<Application>(), profileId)
}

fun setAudioMode(mode: com.example.kilo.audio.dsp.AudioPresentationMode) {
AudioEngine.selectAudioMode(getApplication<Application>(), mode)
}

fun setEqualizerEnabled(enabled: Boolean) {
_state.value = _state.value.copy(equalizerSnapshot = equalizerController.setEnabled(enabled))
}

fun setEqualizerBand(index: Int, levelMilliBels: Int) {
_state.value = _state.value.copy(equalizerSnapshot = equalizerController.setBandLevel(index, levelMilliBels))
}

fun applyEqualizerPreset(index: Int) {
_state.value = _state.value.copy(equalizerSnapshot = equalizerController.applyPreset(index))
}

@Suppress("DEPRECATION")
private fun installedVersionName(): String {
val app = getApplication<Application>()
return runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }
.getOrNull()
?.takeIf(String::isNotBlank)
?: BuildConfig.VERSION_NAME
}

fun checkForUpdates() {
if (_state.value.isCheckingForUpdates) return
_state.value = _state.value.copy(isCheckingForUpdates = true, updateCheckMessage = "Checking for updates…")
viewModelScope.launch {
val result = withContext(Dispatchers.IO) {
val installedVersion = installedVersionName()
runCatching { GitHubUpdateChecker.check(installedVersion) to installedVersion }
}
result.onSuccess { (release, installedVersion) ->
preferences.edit().putLong(LAST_UPDATE_CHECK_AT, System.currentTimeMillis()).apply()
if (!release.isUpdateAvailable) {
val completedDownloadId = preferences.getLong(PENDING_UPDATE_DOWNLOAD_ID, -1L)
clearPendingUpdatePreferences()
updateDownloadJob?.cancel()
_state.value = _state.value.copy(
isCheckingForUpdates = false,
updateAvailable = false,
updateVersionName = release.tagName,
latestReleaseUrl = release.releaseUrl,
latestApkUrl = release.apkUrl.orEmpty(),
latestReleaseTitle = release.tagName,
latestReleaseNotes = release.notes,
latestApkSha256 = release.sha256Digest,
latestApkSizeBytes = release.apkSizeBytes,
updateDownloadId = null,
updateDownloadProgress = null,
isDownloadingUpdate = false,
downloadedUpdateUri = null,
updateInstallerStarted = false,
updateCheckMessage = "You're up to date \u00B7 KILO ${installedVersion}"
)
if (completedDownloadId > 0L) {
viewModelScope.launch(Dispatchers.IO) { updateDownloader.remove(completedDownloadId) }
}
} else {
val hasApk = !release.apkUrl.isNullOrBlank()
_state.value = _state.value.copy(
isCheckingForUpdates = false,
updateAvailable = hasApk,
updateVersionName = release.tagName,
latestReleaseUrl = release.releaseUrl,
latestApkUrl = release.apkUrl.orEmpty(),
latestReleaseTitle = release.tagName,
latestReleaseNotes = release.notes,
latestApkSha256 = release.sha256Digest,
latestApkSizeBytes = release.apkSizeBytes,
updateCheckMessage = if (hasApk) {
"KILO ${release.tagName} is available."
} else {
"KILO ${release.tagName} is available, but its APK is missing."
}
)
}
}.onFailure { error ->
_state.value = _state.value.copy(
isCheckingForUpdates = false,
updateCheckMessage = "Couldn't check for updates: ${error.localizedMessage ?: "connection failed"}"
)
}
}
}

private fun checkForUpdatesIfDue() {
val lastCheck = preferences.getLong(LAST_UPDATE_CHECK_AT, 0L)
val now = System.currentTimeMillis()
if (lastCheck == 0L || now >= lastCheck + UPDATE_CHECK_INTERVAL_MS) checkForUpdates()
}

fun downloadUpdate() {
val current = _state.value
if (!current.updateAvailable || current.latestApkUrl.isBlank() || current.isDownloadingUpdate) return
viewModelScope.launch {
runCatching {
withContext(Dispatchers.IO) {
updateDownloader.enqueue(current.latestApkUrl, current.updateVersionName)
}
}.onSuccess { id ->
preferences.edit()
.putLong(PENDING_UPDATE_DOWNLOAD_ID, id)
.putString(PENDING_UPDATE_VERSION, current.updateVersionName)
.putString(PENDING_UPDATE_SHA256, current.latestApkSha256)
.apply()
observeUpdateDownload(id, current.latestApkSha256, launchInstallerWhenComplete = true)
}.onFailure { error ->
_state.value = _state.value.copy(
isDownloadingUpdate = false,
updateCheckMessage = "Couldn't download KILO ${current.updateVersionName}: ${error.localizedMessage ?: "download failed"}"
)
}
}
}

private fun restorePendingUpdateDownload() {
val id = preferences.getLong(PENDING_UPDATE_DOWNLOAD_ID, -1L)
if (id <= 0L) return
val version = preferences.getString(PENDING_UPDATE_VERSION, "").orEmpty()
// Use the package manager's installed version. BuildConfig can be stale when
// an APK was installed outside the current source/build configuration.
val installedVersion = installedVersionName()
if (version.isNotBlank() && UpdateCenter.compareVersions(installedVersion, version) >= 0) {
clearPendingUpdatePreferences()
_state.value = _state.value.copy(
updateAvailable = false,
isDownloadingUpdate = false,
updateDownloadId = null,
updateDownloadProgress = null,
downloadedUpdateUri = null,
updateInstallerStarted = false,
updateCheckMessage = "You're up to date \u00B7 KILO ${installedVersion}"
)
viewModelScope.launch(Dispatchers.IO) { updateDownloader.remove(id) }
return
}
// If Android closed KILO while its installer was open, leave the completed
// download available for an explicit retry instead of reopening the installer.
val installerWasStarted = preferences.getBoolean(PENDING_UPDATE_INSTALLER_STARTED, false)
preferences.edit().remove(PENDING_UPDATE_INSTALLER_STARTED).apply()
viewModelScope.launch {
val progress = withContext(Dispatchers.IO) { updateDownloader.query(id) }
if (progress == null || progress.phase == UpdateDownloadPhase.FAILED) {
clearPendingUpdatePreferences()
return@launch
}
val sha256 = preferences.getString(PENDING_UPDATE_SHA256, null)
_state.value = _state.value.copy(updateVersionName = version, latestApkSha256 = sha256)
observeUpdateDownload(id, sha256, launchInstallerWhenComplete = !installerWasStarted)
}
}

private fun observeUpdateDownload(
downloadId: Long,
expectedSha256: String?,
launchInstallerWhenComplete: Boolean
) {
updateDownloadJob?.cancel()
_state.value = _state.value.copy(
updateDownloadId = downloadId,
isDownloadingUpdate = true,
updateDownloadProgress = 0,
downloadedUpdateUri = null,
updateCheckMessage = "Downloading KILO ${_state.value.updateVersionName}..."
)
updateDownloadJob = viewModelScope.launch {
while (true) {
ensureActive()
val progress = withContext(Dispatchers.IO) { updateDownloader.query(downloadId) }
if (progress == null) {
clearPendingUpdatePreferences()
_state.value = _state.value.copy(isDownloadingUpdate = false, updateCheckMessage = "Couldn't read the update download.")
return@launch
}
_state.value = _state.value.copy(
updateDownloadProgress = progress.percent,
isDownloadingUpdate = progress.phase != UpdateDownloadPhase.COMPLETE && progress.phase != UpdateDownloadPhase.FAILED
)
when (progress.phase) {
UpdateDownloadPhase.COMPLETE -> {
val verified = withContext(Dispatchers.IO) {
val actual = updateDownloader.sha256(downloadId)
val matches = expectedSha256.isNullOrBlank() || actual.equals(expectedSha256, ignoreCase = true)
val uri = if (matches) updateDownloader.downloadedUri(downloadId) else null
Triple(actual, matches, uri)
}
if (!verified.second || verified.third == null) {
withContext(Dispatchers.IO) { updateDownloader.remove(downloadId) }
clearPendingUpdatePreferences()
_state.value = _state.value.copy(
isDownloadingUpdate = false,
updateDownloadId = null,
updateDownloadProgress = null,
downloadedUpdateUri = null,
updateCheckMessage = "The downloaded update failed verification. Check for updates and try again."
)
} else {
_state.value = _state.value.copy(
isDownloadingUpdate = false,
downloadedUpdateUri = verified.third.toString(),
updateCheckMessage = if (launchInstallerWhenComplete) {
"KILO ${_state.value.updateVersionName} downloaded \u00B7 opening Android installer..."
} else {
"KILO ${_state.value.updateVersionName} is downloaded. Tap Continue install to reopen Android's installer."
}
)
if (launchInstallerWhenComplete) installDownloadedUpdate()
}
return@launch
}
UpdateDownloadPhase.FAILED -> {
clearPendingUpdatePreferences()
_state.value = _state.value.copy(
isDownloadingUpdate = false,
updateCheckMessage = "The update download failed. Check your connection and try again."
)
return@launch
}
else -> delay(700L)
}
}
}
}

fun installDownloadedUpdate() {
val app = getApplication<Application>()
val uri = _state.value.downloadedUpdateUri?.let(Uri::parse) ?: return
if (!UpdateInstaller.canInstall(app)) {
preferences.edit().putBoolean(PENDING_UPDATE_AWAITING_PERMISSION, true).apply()
_state.value = _state.value.copy(updateCheckMessage = "Allow KILO to install apps, then return here. The installer will open automatically.")
if (!UpdateInstaller.requestInstallPermission(app)) {
preferences.edit().remove(PENDING_UPDATE_AWAITING_PERMISSION).apply()
_state.value = _state.value.copy(updateCheckMessage = "Couldn't open Android's install permission settings. Try Continue install again.")
}
return
}
preferences.edit()
.remove(PENDING_UPDATE_AWAITING_PERMISSION)
.putBoolean(PENDING_UPDATE_INSTALLER_STARTED, true)
.apply()
if (UpdateInstaller.open(app, uri)) {
_state.value = _state.value.copy(
updateInstallerStarted = true,
updateCheckMessage = "Android's installer is open. Confirm the update there to finish."
)
} else {
preferences.edit().remove(PENDING_UPDATE_INSTALLER_STARTED).apply()
_state.value = _state.value.copy(
updateInstallerStarted = false,
updateCheckMessage = "Couldn't open Android's installer. Tap Continue install to try again."
)
}
}

fun onAppResumed() {
viewModelScope.launch {
// PackageManager reflects the installed APK even if this process still has
// BuildConfig values from before the package installer replaced it.
val installedVersion = withContext(Dispatchers.IO) { installedVersionName() }
val pendingVersion = preferences.getString(PENDING_UPDATE_VERSION, "").orEmpty()
val pendingId = preferences.getLong(PENDING_UPDATE_DOWNLOAD_ID, -1L)
val installerWasStarted = _state.value.updateInstallerStarted ||
preferences.getBoolean(PENDING_UPDATE_INSTALLER_STARTED, false)
val expectedVersion = pendingVersion.ifBlank { _state.value.updateVersionName }
val hasPendingInstall = pendingVersion.isNotBlank() ||
_state.value.downloadedUpdateUri != null ||
installerWasStarted
val displayedUpdateAlreadyInstalled = _state.value.updateAvailable &&
expectedVersion.isNotBlank() &&
UpdateCenter.compareVersions(installedVersion, expectedVersion) >= 0

if ((hasPendingInstall || displayedUpdateAlreadyInstalled) && expectedVersion.isNotBlank() &&
UpdateCenter.compareVersions(installedVersion, expectedVersion) >= 0
) {
clearPendingUpdatePreferences()
updateDownloadJob?.cancel()
_state.value = _state.value.copy(
updateAvailable = false,
isDownloadingUpdate = false,
updateDownloadId = null,
updateDownloadProgress = null,
downloadedUpdateUri = null,
updateInstallerStarted = false,
updateCheckMessage = "You're up to date \u00B7 KILO ${installedVersion}"
)
if (pendingId > 0L) viewModelScope.launch(Dispatchers.IO) { updateDownloader.remove(pendingId) }
checkForUpdates()
return@launch
}

if (preferences.getBoolean(PENDING_UPDATE_AWAITING_PERMISSION, false)) {
preferences.edit().remove(PENDING_UPDATE_AWAITING_PERMISSION).apply()
if (UpdateInstaller.canInstall(getApplication<Application>())) {
installDownloadedUpdate()
} else {
_state.value = _state.value.copy(updateCheckMessage = "Allow KILO to install apps, then tap Continue install.")
}
return@launch
}

if (installerWasStarted) {
preferences.edit().remove(PENDING_UPDATE_INSTALLER_STARTED).apply()
_state.value = _state.value.copy(
updateInstallerStarted = false,
updateCheckMessage = "The installer was closed before KILO updated. Tap Continue install to try again."
)
}
}
}

private fun clearPendingUpdatePreferences() {
preferences.edit()
.remove(PENDING_UPDATE_DOWNLOAD_ID)
.remove(PENDING_UPDATE_VERSION)
.remove(PENDING_UPDATE_SHA256)
.remove(PENDING_UPDATE_INSTALLER_STARTED)
.remove(PENDING_UPDATE_AWAITING_PERMISSION)
.apply()
}

fun openSystemEqualizer() {
val app = getApplication<Application>()
val sessionId = player.audioSessionId
if (sessionId <= 0) {
openEqualizer()
Toast.makeText(app, "Start playback to attach the equalizer. KILO's equalizer is open.", Toast.LENGTH_LONG).show()
return
}
val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
putExtra(AudioEffect.EXTRA_PACKAGE_NAME, app.packageName)
putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
runCatching { app.startActivity(intent) }
.onFailure {
openEqualizer()
Toast.makeText(app, "No system equalizer panel is available. KILO's equalizer is open instead.", Toast.LENGTH_LONG).show()
}
}

fun playRadioStation(station: RadioStation) {
playJob?.cancel()
videoJob?.cancel()
val song = station.asSong()
_state.value = _state.value.copy(
playlist = listOf(song), currentIndex = 0, progress = 0f,
currentPosMs = 0L, currentDurationMs = 0L,
isLoadingStream = true, isPlaying = false, videoMode = false,
lastRadioStation = station
)
val app = getApplication<Application>()
val recent = RadioStationStore.recordPlay(app, station)
_state.value = _state.value.copy(radioRecentStations = recent)
viewModelScope.launch {
try {
startPlaybackService()
val dataSourceFactory = DefaultHttpDataSource.Factory()
.setUserAgent("Kilo/1.5.5 (Android Internet Radio)")
.setAllowCrossProtocolRedirects(true)
.setConnectTimeoutMs(15_000)
.setReadTimeoutMs(30_000)
val item = MediaItem.Builder()
.setMediaId(song.id)
.setUri(station.streamUrl)
.setMimeType(if (station.streamUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) "application/x-mpegURL" else null)
.setMediaMetadata(
androidx.media3.common.MediaMetadata.Builder()
.setTitle(station.name)
.setArtist(song.artist)
.setAlbumTitle("Internet Radio")
.setArtworkUri(Uri.parse(station.favicon).takeIf { station.favicon.isNotBlank() })
.build()
)
.build()
// Let Media3 choose HLS or progressive playback from the stream URL/MIME type.
// Forcing ProgressiveMediaSource breaks stations that serve HLS playlists.
val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
.createMediaSource(item)
MediaSourceAudit.beforeMutation("set_media_source:radio", player, station.id)
MainThreadPlayerGateway.setMediaSource(mediaSource)
MainThreadPlayerGateway.play()
MediaSourceAudit.beforeMutation("prepare:radio", player, station.id)
MainThreadPlayerGateway.prepare()
_state.value = _state.value.copy(isLoadingStream = true, isPlaying = true)
} catch (cancelled: CancellationException) {
throw cancelled
} catch (error: Exception) {
Log.e("KiloRadio", "Could not play radio station " + station.id, error)
_state.value = _state.value.copy(isLoadingStream = false, isPlaying = false)
Toast.makeText(app, "Couldn’t play " + station.name + ". Try another station.", Toast.LENGTH_LONG).show()
}
}
}

fun playLastRadioStation() {
(_state.value.lastRadioStation ?: RadioStationStore.loadLast(getApplication()))?.let(::playRadioStation)
}

fun playRandomRadioStation(stations: List<RadioStation>) {
stations.randomOrNull()?.let(::playRadioStation)
}

fun toggleRadioFavorite(station: RadioStation) {
val current = _state.value.radioFavorites
val updated = if (current.any { it.id == station.id }) current.filterNot { it.id == station.id } else listOf(station) + current
RadioStationStore.save(getApplication(), "radio_favorites", updated)
_state.value = _state.value.copy(radioFavorites = updated)
}

fun addCustomRadioStation(name: String, url: String) {
val station = RadioStationStore.customStation(name, url)
if (station == null) {
Toast.makeText(getApplication(), "Enter a valid HTTPS stream URL.", Toast.LENGTH_SHORT).show()
return
}
val updated = listOf(station) + _state.value.customRadioStations
RadioStationStore.save(getApplication(), "radio_custom_stations", updated)
_state.value = _state.value.copy(customRadioStations = updated)
}

fun removeCustomRadioStation(station: RadioStation) {
val updated = _state.value.customRadioStations.filterNot { it.id == station.id }
RadioStationStore.save(getApplication(), "radio_custom_stations", updated)
_state.value = _state.value.copy(customRadioStations = updated)
}

fun setPlaybackSpeed(speed: Float) {
val safeSpeed = speed.coerceIn(0.5f, 2f)
runCatching {
MainThreadPlayerGateway.setPlaybackSpeed(safeSpeed)
preferences.edit().putFloat("playback_speed", safeSpeed).apply()
_state.value = _state.value.copy(playbackSpeed = safeSpeed)
}.onFailure { error ->
Log.w("VybeVM", "Could not change playback speed", error)
Toast.makeText(getApplication(), "Playback speed could not be changed.", Toast.LENGTH_SHORT).show()
}
}

fun setOutputVolume(volume: Float) {
val safeVolume = volume.coerceIn(0f, 1f)
runCatching {
MainThreadPlayerGateway.setVolume(safeVolume)
if (safeVolume > 0f) voiceVolumeBeforeMute = safeVolume
_state.value = _state.value.copy(outputVolume = safeVolume)
}.onFailure { error -> Log.w("VybeVM", "Could not change player volume", error) }
}

fun persistOutputVolume() {
preferences.edit().putFloat("player_output_volume", _state.value.outputVolume).apply()
}

fun setSkipSilenceEnabled(enabled: Boolean) {
runCatching {
MainThreadPlayerGateway.setSkipSilenceEnabled(enabled)
preferences.edit().putBoolean("skip_silence_enabled", enabled).apply()
_state.value = _state.value.copy(skipSilenceEnabled = enabled)
}.onFailure { error ->
Log.w("VybeVM", "Could not change silence skipping", error)
Toast.makeText(getApplication(), "Silence skipping could not be changed.", Toast.LENGTH_SHORT).show()
}
}

fun setRepeatCurrentTrack(enabled: Boolean) {
runCatching {
MainThreadPlayerGateway.setRepeatMode(if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL)
preferences.edit().putBoolean("repeat_current_track", enabled).apply()
_state.value = _state.value.copy(repeatCurrentTrack = enabled)
}.onFailure { error ->
Log.w("VybeVM", "Could not change repeat mode", error)
Toast.makeText(getApplication(), "Repeat mode could not be changed.", Toast.LENGTH_SHORT).show()
}
}

fun setVoiceRepeatModeOff() {
runCatching {
MainThreadPlayerGateway.setRepeatMode(Player.REPEAT_MODE_OFF)
preferences.edit().putBoolean("repeat_current_track", false).apply()
_state.value = _state.value.copy(repeatCurrentTrack = false)
}.onFailure { Log.w("KiloVoice", "Could not disable repeat", it) }
}

fun setVoiceShuffle(enabled: Boolean) {
MainThreadPlayerGateway.dispatch("phone", "voice_shuffle", queueMutation = true) { activePlayer ->
activePlayer.shuffleModeEnabled = enabled
}
Toast.makeText(getApplication(), if (enabled) "Shuffle is on." else "Shuffle is off.", Toast.LENGTH_SHORT).show()
}

fun setVoiceMuted(muted: Boolean) {
MainThreadPlayerGateway.dispatch("phone", "voice_set_muted") { activePlayer ->
if (muted) {
if (activePlayer.volume > 0f) voiceVolumeBeforeMute = activePlayer.volume
activePlayer.volume = 0f
} else {
activePlayer.volume = voiceVolumeBeforeMute.coerceIn(0.05f, 1f)
}
}
}

/** Remove only upcoming items, leaving the active track and its playback untouched. */
fun clearUpcomingQueueFromVoice(): Boolean {
val snapshot = _state.value
val activeIndex = player.currentMediaItemIndex.takeIf { it >= 0 } ?: snapshot.currentIndex
if (player.mediaItemCount <= activeIndex + 1) return false
MainThreadPlayerGateway.dispatch("phone", "voice_clear_upcoming") { activePlayer ->
val from = activePlayer.currentMediaItemIndex + 1
if (from in 1 until activePlayer.mediaItemCount) {
activePlayer.removeMediaItems(from, activePlayer.mediaItemCount)
com.example.kilo.playback.stability.PlaybackCommandLedger.recordQueueMutation(
activePlayer, "phone", "voice_clear_upcoming"
)
}
}
_state.value = snapshot.copy(
playlist = snapshot.playlist.take((activeIndex + 1).coerceAtMost(snapshot.playlist.size)),
currentIndex = activeIndex.coerceAtMost((snapshot.playlist.size - 1).coerceAtLeast(0))
)
return true
}

suspend fun addVoiceTrackToQueue(query: String, playNext: Boolean): Boolean {
val track = withContext(Dispatchers.IO) {
runCatching { YtRepo.searchSongs(query).firstOrNull { it.videoId.isNotBlank() } }.getOrNull()
} ?: _state.value.downloadedSongs.firstOrNull {
it.title.contains(query, true) || it.artist.contains(query, true)
} ?: return false
return withContext(Dispatchers.Main.immediate) {
val snapshot = _state.value
if (player.mediaItemCount == 0 || snapshot.playlist.isEmpty()) {
playSongFromShelf(track, listOf(track), "phone_voice_queue")
true
} else {
val activeIndex = player.currentMediaItemIndex.coerceAtLeast(0)
val insertIndex = if (playNext) activeIndex + 1 else player.mediaItemCount
MainThreadPlayerGateway.addMediaItem(insertIndex, track.toMediaItem())
val stateInsert = if (playNext) (snapshot.currentIndex + 1).coerceIn(0, snapshot.playlist.size) else snapshot.playlist.size
_state.value = snapshot.copy(playlist = snapshot.playlist.toMutableList().apply { add(stateInsert, track) })
true
}
}
}

fun moveVoiceQueueTrack(query: String, toTop: Boolean): Boolean {
val snapshot = _state.value
val currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
val from = snapshot.playlist.indices.firstOrNull { index ->
index > currentIndex && (snapshot.playlist[index].title.contains(query, true) || snapshot.playlist[index].artist.contains(query, true))
} ?: return false
val destination = if (toTop) currentIndex + 1 else snapshot.playlist.lastIndex
if (from == destination || from !in 0 until player.mediaItemCount || destination !in 0 until player.mediaItemCount) return false
MainThreadPlayerGateway.dispatch("phone", "voice_move_queue_item", queueMutation = true) { activePlayer ->
activePlayer.moveMediaItem(from, destination)
}
val reordered = snapshot.playlist.toMutableList().apply { add(destination, removeAt(from)) }
_state.value = snapshot.copy(playlist = reordered)
return true
}

fun removeVoiceQueueTrack(query: String): Boolean {
val snapshot = _state.value
val currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
val index = snapshot.playlist.indices.firstOrNull { position ->
position > currentIndex && (snapshot.playlist[position].title.contains(query, true) || snapshot.playlist[position].artist.contains(query, true))
} ?: return false
if (index !in 0 until player.mediaItemCount) return false
MainThreadPlayerGateway.dispatch("phone", "voice_remove_queue_item", queueMutation = true) { activePlayer ->
activePlayer.removeMediaItem(index)
}
_state.value = snapshot.copy(playlist = snapshot.playlist.toMutableList().apply { removeAt(index) })
return true
}

fun setDjModeEnabled(enabled: Boolean) {
preferences.edit().putBoolean("dj_mode_enabled", enabled).apply()
PlayerHolder.setDjAnalysisEnabled(enabled)
_state.value = _state.value.copy(djModeEnabled = enabled)
if (enabled) {
// KILO's existing AutoMix is the transition layer. DJ mode only opts into it.
if (!_state.value.autoMixEnabled) preferences.edit().putBoolean("dj_mode_owned_automix", true).apply()
setAutoMixEnabled(true)
reorderDjQueueFromAnalysis()
} else if (preferences.getBoolean("dj_mode_owned_automix", false)) {
preferences.edit().remove("dj_mode_owned_automix").apply()
setAutoMixEnabled(false)
}
}

private fun reorderDjQueueFromAnalysis() {
djReorderJob?.cancel()
djReorderJob = viewModelScope.launch {
val snapshot = _state.value
if (!snapshot.djModeEnabled || snapshot.playlist.size - snapshot.currentIndex < 3) return@launch
val start = snapshot.currentIndex.coerceIn(0, snapshot.playlist.lastIndex)
val currentQueue = snapshot.playlist.drop(start)
val analyzed = withContext(Dispatchers.IO) {
currentQueue.map { song ->
val id = song.videoId.ifBlank { song.id }
song to PlayerHolder.loadAnalysis(id, Executor { command -> command.run() }).get()
}
}
if (!_state.value.djModeEnabled || analyzed.size < 3) return@launch
if (_state.value.currentIndex != start ||
_state.value.playlist.map { song -> song.videoId.ifBlank { song.id } } !=
snapshot.playlist.map { song -> song.videoId.ifBlank { song.id } }) return@launch
val planned = withContext(Dispatchers.Default) {
djModeController.planQueue(
analyzed.map { (song, analysis) ->
val traits = analysis?.let {
com.example.kilo.djmode.SongTraits(trackId = song.id, durationMs = song.durationMs,
bpm = it.bpm?.toFloat() ?: 0f,
key = it.musicalKey ?: "",
energy = (it.energy * 100).toFloat()
)
}
if (traits != null) DjTrack.fromSongTraits(song.videoId.ifBlank { song.id }, traits)
else DjTrack(
id = song.videoId.ifBlank { song.id },
title = song.title,
artist = song.artist,
durationMs = song.durationMs,
videoId = song.videoId.ifBlank { song.id }
)
},
DjModeSettings(enabled = true, crossfadeMs = 4_000L, beatMatch = true, smartQueue = true)
).map { it.id }
}
val lookup = analyzed.associate { (song, _) -> (song.videoId.ifBlank { song.id }) to song }
val orderedTail = planned.mapNotNull(lookup::get)
if (orderedTail.map { it.videoId.ifBlank { it.id } } == currentQueue.map { it.videoId.ifBlank { it.id } }) return@launch
val updated = snapshot.playlist.take(start) + orderedTail
val mediaIdsMatch = player.mediaItemCount == snapshot.playlist.size &&
(0 until player.mediaItemCount).all { i ->
player.getMediaItemAt(i).mediaId == snapshot.playlist[i].videoId.ifBlank { snapshot.playlist[i].id }
}
if (player.mediaItemCount > 0 && !mediaIdsMatch) return@launch
if (mediaIdsMatch) {
MainThreadPlayerGateway.dispatch("phone", "dj_queue_reorder") { activePlayer ->
val queueStillMatches = activePlayer.mediaItemCount == snapshot.playlist.size &&
(0 until activePlayer.mediaItemCount).all { index ->
activePlayer.getMediaItemAt(index).mediaId ==
snapshot.playlist[index].videoId.ifBlank { snapshot.playlist[index].id }
}
if (queueStillMatches) {
val moving = snapshot.playlist.toMutableList()
var changed = false
for (target in start until updated.size) {
val wantedId = updated[target].videoId.ifBlank { updated[target].id }
val from = moving.indexOfFirst { it.videoId.ifBlank { it.id } == wantedId }
if (from >= 0 && from != target) {
activePlayer.moveMediaItem(from, target)
changed = true
val moved = moving.removeAt(from)
moving.add(target, moved)
}
}
if (changed) {
com.example.kilo.playback.stability.PlaybackCommandLedger.recordQueueMutation(
activePlayer, "phone", "dj_queue_reorder"
)
}
}
}
}
_state.value = _state.value.copy(playlist = updated, currentIndex = start)
}
}

fun setSleepTimer(minutes: Int?) = PlaybackSleepTimer.setDuration(player, minutes)

fun setSleepTimerAfterCurrentTrack() {
if (player.currentMediaItem?.mediaId?.startsWith("radio:") == true) {
Toast.makeText(getApplication(), "After this track is unavailable for live radio.", Toast.LENGTH_SHORT).show()
return
}
if (!PlaybackSleepTimer.setAfterCurrentTrack(player)) {
Toast.makeText(getApplication(), "Start a song before setting this timer.", Toast.LENGTH_SHORT).show()
}
}

fun cancelSleepTimer() = PlaybackSleepTimer.cancel()

fun setRadioSleepTimer(minutes: Int?) = PlaybackSleepTimer.setDuration(player, minutes, fromRadio = true)

fun toggleRadioRecording(station: RadioStation) {
if (radioRecordingJob?.isActive == true) {
radioRecordingJob?.cancel()
radioRecordingJob = null
_state.value = _state.value.copy(isRadioRecording = false)
return
}
val app = getApplication<Application>()
val directory = File(app.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Radio")
radioRecordingJob = viewModelScope.launch(Dispatchers.IO) {
var connection: HttpURLConnection? = null
try {
if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create radio recordings folder")
val streamConnection = (URL(station.streamUrl).openConnection() as HttpURLConnection).apply {
connectTimeout = 15_000
readTimeout = 30_000
setRequestProperty("User-Agent", "Kilo/1.5.5 (Android Internet Radio)")
connect()
}
connection = streamConnection
val responseCode = streamConnection.responseCode
if (responseCode !in 200..299) throw IOException("Radio server returned HTTP $responseCode")
val suffix = station.streamUrl.substringBefore('?').substringAfterLast('.', "mp3")
.lowercase().takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "mp3"
val output = File(directory, "radio-" + System.currentTimeMillis() + "." + suffix)
_state.value = _state.value.copy(isRadioRecording = true)
streamConnection.inputStream.use { input ->
FileOutputStream(output).use { stream ->
val buffer = ByteArray(32 * 1024)
while (true) {
ensureActive()
val count = input.read(buffer)
if (count < 0) break
stream.write(buffer, 0, count)
}
}
}
} catch (cancelled: CancellationException) {
throw cancelled
} catch (error: Exception) {
withContext(Dispatchers.Main) {
Toast.makeText(app, "Radio recording stopped: " + (error.localizedMessage ?: "stream error"), Toast.LENGTH_LONG).show()
}
} finally {
connection?.disconnect()
_state.value = _state.value.copy(isRadioRecording = false)
}
}
}
fun setScreen(screen: ScreenNav) {
val current = _state.value.currentScreen
if (screen == current) return

if (current == ScreenNav.SING && screen != ScreenNav.SING) {
setSingMode(false)
}
if (screen == ScreenNav.SING) {
setSingMode(true)
}

// Main tabs (4-tab bottom navigation) - clear back stack and navigate
val mainTabs = setOf(ScreenNav.HOME, ScreenNav.EXPLORE, ScreenNav.LIBRARY, ScreenNav.YOU)
if (screen in mainTabs) {
screenBackStack.clear()
if (screen != ScreenNav.HOME) screenBackStack.addLast(ScreenNav.HOME)
} else {
// Sub-screens - add to back stack
screenBackStack.addLast(current)
}
_state.value = _state.value.copy(currentScreen = screen)
}

fun handleSystemBack() {
val current = _state.value
when {
current.playerOverlayTab != OverlayTab.NONE -> {
_state.value = current.copy(playerOverlayTab = OverlayTab.NONE)
}
current.isFullScreenPlayerOpen -> setFullScreenPlayer(false)
current.currentScreen != ScreenNav.HOME -> {
if (current.currentScreen == ScreenNav.SING) {
setSingMode(false)
}
val previous = if (screenBackStack.isNotEmpty()) screenBackStack.removeLast() else ScreenNav.HOME
_state.value = current.copy(currentScreen = previous)
}
}
}

    private val _showFeatureTour = MutableStateFlow(
        (preferences.getString("last_seen_tour_version", "") ?: "") != "3.9.0"
    )
    val showFeatureTour: StateFlow<Boolean> = _showFeatureTour.asStateFlow()

    fun completeFeatureTour() {
        preferences.edit().putString("last_seen_tour_version", "3.9.0").commit()
        _showFeatureTour.value = false
        _state.value = _state.value.copy(showUpdateTour = false)
    }

    fun replayFeatureTour() {
        _showFeatureTour.value = true
    }

    fun dismissUpdateTour() = completeFeatureTour()

    fun replayUpdateTour() = replayFeatureTour()

private val singManager: Sing by lazy { Sing.getInstance(getApplication()) }
private var singSeparationJob: Job? = null
private var singAiSwitchedVideoId: String? = null
private var karaokeModelDownloadJob: Job? = null
@Volatile private var activeKaraokeModelCall: okhttp3.Call? = null
private val _preferAiKaraokeStems = MutableStateFlow(preferences.getBoolean("prefer_ai_karaoke_stems", true))
val preferAiKaraokeStems: StateFlow<Boolean> = _preferAiKaraokeStems.asStateFlow()
val karaokeModelState: StateFlow<KaraokeModelState> get() = singManager.modelState
val karaokeModelStates: StateFlow<Map<KaraokeModelEngine, KaraokeModelState>> get() = singManager.modelStates
val selectedKaraokeEngine: StateFlow<KaraokeModelEngine> get() = singManager.selectedEngine
val separationOverlap: StateFlow<SeparationOverlap> get() = singManager.separationOverlap
val singEngineState: StateFlow<KaraokeEngineState> get() = singManager.engineState
val singSeparationProgress: StateFlow<KaraokeSeparationProgress> get() = singManager.separationProgress
val singOn: StateFlow<Boolean> get() = singManager.on
val singVocalLevel: StateFlow<Float> get() = singManager.level
val singBackingLevel: StateFlow<Float> get() = singManager.accompanimentLevel
val singPitchSemitones: StateFlow<Int> get() = singManager.semitones
private val _isKaraokeRecording = MutableStateFlow(false)
val isKaraokeRecording: StateFlow<Boolean> = _isKaraokeRecording.asStateFlow()
private val _karaokeRecordingDurationMs = MutableStateFlow(0L)
val karaokeRecordingDurationMs: StateFlow<Long> = _karaokeRecordingDurationMs.asStateFlow()
private val _karaokeRecordings = MutableStateFlow<List<KaraokeRecording>>(emptyList())
val karaokeRecordings: StateFlow<List<KaraokeRecording>> = _karaokeRecordings.asStateFlow()
private var karaokeRecordingTimerJob: Job? = null

fun refreshKaraokeRecordings() {
    val treeUri = _state.value.downloadDirectoryUri?.let(Uri::parse)
    viewModelScope.launch(Dispatchers.IO) {
        _karaokeRecordings.value = runCatching { singManager.getAllRecordings(treeUri) }.getOrDefault(emptyList())
    }
}

fun startKaraokeRecording() {
    if (_isKaraokeRecording.value) return
    if (_state.value.downloadDirectoryUri.isNullOrBlank()) {
        Toast.makeText(getApplication(), "Choose a download folder first to save recordings.", Toast.LENGTH_LONG).show()
        return
    }
    val song = _state.value.activeSong
    viewModelScope.launch {
        var errorMsg: String? = null
        val started = singManager.startRecording(
            songTitle = song.title.ifBlank { "Karaoke" },
            artist = song.artist.ifBlank { "Kilo" },
            onError = { errorMsg = it }
        )
        if (started) {
            _isKaraokeRecording.value = true
            _karaokeRecordingDurationMs.value = 0L
            karaokeRecordingTimerJob?.cancel()
            karaokeRecordingTimerJob = viewModelScope.launch {
                while (_isKaraokeRecording.value) {
                    delay(1000L)
                    if (_isKaraokeRecording.value) {
                        _karaokeRecordingDurationMs.value += 1000L
                    }
                }
            }
        } else {
            Toast.makeText(getApplication(), errorMsg ?: "Could not start recording", Toast.LENGTH_SHORT).show()
        }
    }
}

sealed class SongUpscaleState {
    data object Idle : SongUpscaleState()
    data class Upscaling(
        val title: String,
        val percent: Int,
        val estimatedRemainingSeconds: Int = 0
    ) : SongUpscaleState()
}

sealed class PlaylistUpscaleState {
    data object Idle : PlaylistUpscaleState()
    data class Upscaling(
        val playlistName: String,
        val currentIndex: Int,
        val totalCount: Int,
        val currentTitle: String,
        val percent: Int,
        val estimatedRemainingSeconds: Int = 0
    ) : PlaylistUpscaleState()
}

private val _songUpscaleState = MutableStateFlow<SongUpscaleState>(SongUpscaleState.Idle)
val songUpscaleState: StateFlow<SongUpscaleState> = _songUpscaleState.asStateFlow()
private var upscaleJob: kotlinx.coroutines.Job? = null

private val _playlistUpscaleState = MutableStateFlow<PlaylistUpscaleState>(PlaylistUpscaleState.Idle)
val playlistUpscaleState: StateFlow<PlaylistUpscaleState> = _playlistUpscaleState.asStateFlow()
private var playlistUpscaleJob: kotlinx.coroutines.Job? = null

fun isUpscalerModuleInitialized(): Boolean =
    preferences.getBoolean("upscaler_module_installed", false) &&
        com.example.kilo.playback.FatLlamaAudioProcessor.ensureNativeLoaded()

fun isSongAlreadyUpscaledFlac(song: SongItemClean): Boolean {
    val app = getApplication<Application>()
    val outDir = java.io.File(app.filesDir, "upscaled_flac")
    val safeId = song.videoId.ifBlank { song.id }.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
    val outFile = java.io.File(outDir, "${safeId}_24bit96k.flac")
    return outFile.exists() && outFile.length() > 16_384L
}

fun cancelSongUpscale() {
    upscaleJob?.cancel()
    upscaleJob = null
    _songUpscaleState.value = SongUpscaleState.Idle
    Toast.makeText(getApplication(), "Upscaling cancelled", Toast.LENGTH_SHORT).show()
}

fun cancelPlaylistUpscale() {
    playlistUpscaleJob?.cancel()
    playlistUpscaleJob = null
    _playlistUpscaleState.value = PlaylistUpscaleState.Idle
    Toast.makeText(getApplication(), "Playlist upscaling cancelled", Toast.LENGTH_SHORT).show()
}

fun upscaleCurrentQueueForAndroidAuto() {
    val cur = _state.value
    if (cur.playlist.isEmpty()) return
    val idx = cur.currentIndex.coerceIn(0, (cur.playlist.size - 1).coerceAtLeast(0))
    val ordered = cur.playlist.drop(idx) + cur.playlist.take(idx)
    upscalePlaylistForAndroidAuto("Active Queue", ordered)
}

fun retryUnmatchedInPlaylist(playlistId: String) {
    val target = _state.value.savedPlaylists.firstOrNull { it.id == playlistId } ?: return
    val unresolved = target.songs.filter { it.videoId.startsWith("spotify_saved_") || it.id.startsWith("spotify_saved_") }
    if (unresolved.isEmpty()) {
        Toast.makeText(getApplication(), "All tracks in ${target.name} are already matched", Toast.LENGTH_SHORT).show()
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        var fixed = 0
        val replacements = mutableMapOf<String, SongItemClean>()
        for (song in unresolved) {
            val sp = com.example.kilo.spotify.SpotifyImportTrack(
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.durationMs,
                coverUrl = song.coverUrl
            )
            when (val outcome = com.example.kilo.spotify.SpotifyTrackMatcher.matchTrack(sp)) {
                is com.example.kilo.spotify.SpotifyMatchOutcome.Matched -> {
                    replacements[song.id] = outcome.song
                    PlaybackRepository.remember(outcome.song)
                    fixed++
                }
                else -> Unit
            }
        }
        withContext(Dispatchers.Main) {
            if (fixed > 0) {
                val updated = _state.value.savedPlaylists.map { pl ->
                    if (pl.id != playlistId) pl
                    else pl.copy(songs = pl.songs.map { s -> replacements[s.id] ?: s }, updatedAtMs = System.currentTimeMillis())
                }
                persistSavedPlaylists(updated)
                val newSel = updated.firstOrNull { it.id == playlistId }
                _state.value = _state.value.copy(selectedPlaylistDetail = newSel ?: _state.value.selectedPlaylistDetail)
            }
            Toast.makeText(
                getApplication(),
                if (fixed > 0) "Matched $fixed/${unresolved.size} tracks" else "No additional matches found yet",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

fun upscalePlaylistForAndroidAuto(playlistName: String, songs: List<SongItemClean>) {
    if (_playlistUpscaleState.value !is PlaylistUpscaleState.Idle) return
    val pending = songs.distinctBy { it.videoId.ifBlank { it.id } }
        .filterNot { isSongAlreadyUpscaledFlac(it) }
    val app = getApplication<Application>()
    if (pending.isEmpty()) {
        Toast.makeText(app, "All songs in $playlistName are already 24-bit FLAC for Android Auto", Toast.LENGTH_SHORT).show()
        return
    }
    preferences.edit().putBoolean("upscaler_module_installed", true).apply()
    com.example.kilo.domain.audio.AudioUpscalerManager.setUpscalerEnabled(true)
    com.example.kilo.domain.audio.AudioUpscalerManager.setCacheFormat(
        com.example.kilo.domain.audio.OfflineCacheFormat.UPSCALED_FLAC_24_96
    )
    playlistUpscaleJob = viewModelScope.launch(Dispatchers.IO) {
        val batchStartedAtMs = SystemClock.elapsedRealtime()
        var smoothedEtaSec = -1f
        val etaLock = Any()
        val completedCount = java.util.concurrent.atomic.AtomicInteger(0)
        val finishedCount = java.util.concurrent.atomic.AtomicInteger(0)
        val perSongPct = java.util.concurrent.ConcurrentHashMap<Int, Int>()
        val total = pending.size
        val permits = kotlinx.coroutines.sync.Semaphore(if (player.isPlaying) 2 else 3)
        try {
            kotlinx.coroutines.coroutineScope {
                pending.mapIndexed { idx, song ->
                    async {
                        permits.acquire()
                        try {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val ok = upscaleSingleSongInternal(song) { songPct, _ ->
                                perSongPct[idx] = songPct.coerceIn(0, 100)
                                val sumPct = perSongPct.values.sum()
                                val overallFrac = (sumPct.toFloat() / (total * 100f)).coerceIn(0.01f, 0.99f)
                                val overallPct = (overallFrac * 100f).toInt().coerceIn(1, 99)
                                val elapsedMs = (SystemClock.elapsedRealtime() - batchStartedAtMs).coerceAtLeast(1L)
                                val etaSec = if (overallFrac >= 0.03f) {
                                    val raw = ((elapsedMs * (1f - overallFrac)) / overallFrac / 1000f).coerceAtLeast(1f)
                                    synchronized(etaLock) {
                                        smoothedEtaSec = if (smoothedEtaSec < 0f) raw else (smoothedEtaSec * 0.72f + raw * 0.28f)
                                        smoothedEtaSec.toInt().coerceAtLeast(1)
                                    }
                                } else 0
                                _playlistUpscaleState.value = PlaylistUpscaleState.Upscaling(
                                    playlistName = playlistName,
                                    currentIndex = (finishedCount.get() + 1).coerceAtMost(total),
                                    totalCount = total,
                                    currentTitle = song.title,
                                    percent = overallPct,
                                    estimatedRemainingSeconds = etaSec
                                )
                            }
                            perSongPct[idx] = 100
                            finishedCount.incrementAndGet()
                            if (ok) completedCount.incrementAndGet()
                        } finally {
                            permits.release()
                        }
                    }
                }.awaitAll()
            }
            _playlistUpscaleState.value = PlaylistUpscaleState.Idle
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    "Android Auto ready: ${completedCount.get()}/$total tracks upscaled to 24-bit FLAC",
                    Toast.LENGTH_LONG
                ).show()
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            _playlistUpscaleState.value = PlaylistUpscaleState.Idle
        } catch (t: Throwable) {
            _playlistUpscaleState.value = PlaylistUpscaleState.Idle
            withContext(Dispatchers.Main) {
                Toast.makeText(app, "Playlist upscale paused: ${t.message ?: "error"}", Toast.LENGTH_SHORT).show()
            }
        } finally {
            playlistUpscaleJob = null
        }
    }
}

fun installAndUpscaleSong(song: SongItemClean) {
    if (_songUpscaleState.value !is SongUpscaleState.Idle) return
    val app = getApplication<Application>()
    preferences.edit().putBoolean("upscaler_module_installed", true).apply()
    com.example.kilo.domain.audio.AudioUpscalerManager.setUpscalerEnabled(true)
    com.example.kilo.domain.audio.AudioUpscalerManager.setCacheFormat(
        com.example.kilo.domain.audio.OfflineCacheFormat.UPSCALED_FLAC_24_96
    )

    upscaleJob = viewModelScope.launch(Dispatchers.IO) {
        var phaseStartedAtMs = SystemClock.elapsedRealtime()
        var smoothedEta = -1f
        var lastPhase = 0
        fun emitPhaseProgress(pct: Int, phaseFrac: Float, phase: Int) {
            if (phase != lastPhase) {
                lastPhase = phase
                phaseStartedAtMs = SystemClock.elapsedRealtime()
                smoothedEta = -1f
            }
            val clamped = pct.coerceIn(1, 99)
            val etaSec = if (phaseFrac >= 0.05f) {
                val elapsedMs = (SystemClock.elapsedRealtime() - phaseStartedAtMs).coerceAtLeast(1L)
                val raw = ((elapsedMs * (1f - phaseFrac)) / phaseFrac / 1000f).coerceAtLeast(1f)
                smoothedEta = if (smoothedEta < 0f) raw else (smoothedEta * 0.72f + raw * 0.28f)
                smoothedEta.toInt().coerceAtLeast(1)
            } else 0
            _songUpscaleState.value = SongUpscaleState.Upscaling(song.title, clamped, etaSec)
        }
        emitPhaseProgress(4, 0f, 1)
        try {
            val ok = upscaleSingleSongInternal(song) { pct, phaseFrac ->
                val phase = if (pct < 36) 1 else 2
                emitPhaseProgress(pct, phaseFrac, phase)
            }
            _songUpscaleState.value = SongUpscaleState.Idle
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    if (ok) "Upscaled to 24-bit Hi-Res FLAC" else "Stream unavailable or failed to upscale",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            _songUpscaleState.value = SongUpscaleState.Idle
        } catch (t: Throwable) {
            _songUpscaleState.value = SongUpscaleState.Idle
            withContext(Dispatchers.Main) {
                Toast.makeText(app, "Upscale failed: ${t.message ?: "error"}", Toast.LENGTH_SHORT).show()
            }
        } finally {
            upscaleJob = null
        }
    }
}

private suspend fun upscaleSingleSongInternal(
    song: SongItemClean,
    onProgress: (pct: Int, phaseFrac: Float) -> Unit
): Boolean {
    val app = getApplication<Application>()
    com.example.kilo.playback.FatLlamaAudioProcessor.ensureNativeLoaded()
    val outDir = java.io.File(app.filesDir, "upscaled_flac").apply { mkdirs() }
    if (!preferences.getBoolean("flac_4096_v3_fixed", false)) {
        outDir.listFiles()?.forEach { it.delete() }
        val dlJson = runCatching {
            JSONObject(preferences.getString("downloaded_song_uris", "{}") ?: "{}")
        }.getOrNull()
        if (dlJson != null) {
            val keysToRemove = mutableListOf<String>()
            val keys = dlJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (dlJson.optString(k).contains("upscaled_flac")) keysToRemove += k
            }
            keysToRemove.forEach { dlJson.remove(it) }
            preferences.edit().putString("downloaded_song_uris", dlJson.toString()).apply()
        }
        preferences.edit().putBoolean("flac_4096_v3_fixed", true).apply()
    }
    val safeId = song.videoId.ifBlank { song.id }.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
    val outFile = java.io.File(outDir, "${safeId}_24bit96k.flac")
    if (outFile.exists() && outFile.length() > 16_384L) {
        onProgress(99, 0.99f)
        return true
    }

    val dlStartedAtMs = SystemClock.elapsedRealtime()
    val srcUri: Uri? = when {
        song.audioUrl.startsWith("content://") || song.audioUrl.startsWith("file://") -> Uri.parse(song.audioUrl)
        else -> {
            val tempDir = java.io.File(app.cacheDir, "karaoke_stems").apply { mkdirs() }
            val resolved = resolveAudioFileForSing(app, song, tempDir, safeId) { dlFrac ->
                onProgress((5 + (dlFrac * 30f)).toInt(), dlFrac.coerceIn(0f, 0.99f))
            }
            resolved?.let { Uri.fromFile(it) }
        }
    }
    kotlinx.coroutines.currentCoroutineContext().ensureActive()
    if (srcUri == null) return false
    val dlMs = SystemClock.elapsedRealtime() - dlStartedAtMs

    onProgress(36, 0f)
    val encStartedAtMs = SystemClock.elapsedRealtime()
    val partFlacFile = java.io.File(outDir, "${safeId}_24bit96k.flac.part")
    partFlacFile.delete()
    var flacHandle = 0L
    var totalFramesRead = 0L
    var outSampleRate = 96000
    var lastEmitPct = 36
    var lastEmitTimeMs = SystemClock.elapsedRealtime()
    try {
        val sliceCount = if (Runtime.getRuntime().maxMemory() >= 256L * 1024L * 1024L) 4 else 2
        val probe = com.example.kilo.karaoke.FastPcm16SliceDecoder.probeSlices(app, srcUri, sliceCount)
        val inRate = probe.sampleRate.takeIf { it > 0 } ?: 48000
        outSampleRate = if (inRate == 44100) 88200 else 96000
        flacHandle = com.example.kilo.playback.NativeAudioEngine.nativeBeginUpscaledFlac(
            outPath = partFlacFile.absolutePath,
            sourceSampleRate = inRate,
            title = song.title,
            artist = song.artist,
            album = song.album,
            isrc = "",
            coverArt = null
        )
        if (flacHandle == 0L) {
            throw IllegalStateException("Could not initialize native FLAC encoder")
        }
        val estFrames = (probe.durationUs.takeIf { it > 0L }?.let { it * inRate / 1_000_000L })
            ?: (song.durationMs.takeIf { it > 0L }?.let { it * inRate / 1000L })
            ?: (inRate.toLong() * 200L)
        val numWorkers = probe.cutTimestampsUs.size - 1
        val decodeStartedAtMs = SystemClock.elapsedRealtime()
        if (numWorkers >= 2) {
            val workerDecodedFrames = java.util.concurrent.atomic.AtomicLong(0L)
            fun emitCombinedProgress(extraFrames: Long = 0L) {
                val frac = ((workerDecodedFrames.get() + extraFrames).toFloat() / estFrames.coerceAtLeast(1L).toFloat()).coerceIn(0f, 0.99f)
                val pct = (36 + (61f * frac)).toInt()
                val nowEmitMs = SystemClock.elapsedRealtime()
                if (pct >= lastEmitPct + 1 || nowEmitMs - lastEmitTimeMs >= 300L) {
                    lastEmitPct = pct
                    lastEmitTimeMs = nowEmitMs
                    onProgress(pct, frac)
                }
            }
            kotlinx.coroutines.coroutineScope {
                val tailJobs = (1 until numWorkers).map { w ->
                    async(Dispatchers.Default) {
                        val chunks = ArrayList<Pair<ShortArray, Int>>()
                        com.example.kilo.karaoke.FastPcm16SliceDecoder.decodeSlice(
                            context = app,
                            uri = srcUri,
                            startUs = probe.cutTimestampsUs[w],
                            endUs = probe.cutTimestampsUs[w + 1]
                        ) { pcm, frames ->
                            if (frames > 0) {
                                val exact = if (pcm.size == frames * 2) pcm else pcm.copyOf(frames * 2)
                                chunks.add(exact to frames)
                                workerDecodedFrames.addAndGet(frames.toLong())
                                emitCombinedProgress()
                            }
                        }
                        chunks
                    }
                }
                val worker0Queue = java.util.concurrent.LinkedBlockingQueue<Pair<ShortArray, Int>>()
                val worker0Done = Pair(ShortArray(0), -1)
                val worker0Err = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
                val worker0Job = async(Dispatchers.Default) {
                    try {
                        com.example.kilo.karaoke.FastPcm16SliceDecoder.decodeSlice(
                            context = app,
                            uri = srcUri,
                            startUs = probe.cutTimestampsUs[0],
                            endUs = probe.cutTimestampsUs[1]
                        ) { pcm, frames ->
                            if (frames > 0) {
                                worker0Queue.put(pcm to frames)
                                workerDecodedFrames.addAndGet(frames.toLong())
                                emitCombinedProgress()
                            }
                        }
                    } catch (t: Throwable) {
                        worker0Err.compareAndSet(null, t)
                    } finally {
                        worker0Queue.put(worker0Done)
                    }
                }
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val item = worker0Queue.take()
                    if (item.second < 0) break
                    val okChunk = com.example.kilo.playback.NativeAudioEngine.nativeWriteUpscaledFlacChunkPcm16(
                        flacHandle, item.first, item.second
                    )
                    if (!okChunk) throw IllegalStateException("Native FLAC chunk write failed")
                    totalFramesRead += item.second
                }
                worker0Job.await()
                worker0Err.get()?.let { throw it }
                for (job in tailJobs) {
                    val sliceChunks = job.await()
                    for (idxChunk in sliceChunks.indices) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val (pcm, frames) = sliceChunks[idxChunk]
                        val okChunk = com.example.kilo.playback.NativeAudioEngine.nativeWriteUpscaledFlacChunkPcm16(
                            flacHandle, pcm, frames
                        )
                        if (!okChunk) throw IllegalStateException("Native FLAC chunk write failed")
                        totalFramesRead += frames
                        sliceChunks[idxChunk] = ShortArray(0) to 0
                    }
                }
            }
        } else {
            val workerQueue = java.util.concurrent.LinkedBlockingQueue<Pair<ShortArray, Int>>()
            val workerDone = Pair(ShortArray(0), -1)
            val workerErr = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
            kotlinx.coroutines.coroutineScope {
                val decJob = async(Dispatchers.Default) {
                    try {
                        com.example.kilo.karaoke.FastPcm16SliceDecoder.decodeSlice(
                            context = app,
                            uri = srcUri,
                            startUs = 0L,
                            endUs = Long.MAX_VALUE
                        ) { pcm, frames ->
                            if (frames > 0) workerQueue.put(pcm to frames)
                        }
                    } catch (t: Throwable) {
                        workerErr.compareAndSet(null, t)
                    } finally {
                        workerQueue.put(workerDone)
                    }
                }
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val item = workerQueue.take()
                    if (item.second < 0) break
                    val okChunk = com.example.kilo.playback.NativeAudioEngine.nativeWriteUpscaledFlacChunkPcm16(
                        flacHandle, item.first, item.second
                    )
                    if (!okChunk) throw IllegalStateException("Native FLAC chunk write failed")
                    totalFramesRead += item.second
                    val frac = (totalFramesRead.toFloat() / estFrames.coerceAtLeast(1L).toFloat()).coerceIn(0f, 0.99f)
                    val pct = (36 + (61f * frac)).toInt()
                    val nowEmitMs = SystemClock.elapsedRealtime()
                    if (pct >= lastEmitPct + 1 || nowEmitMs - lastEmitTimeMs >= 300L) {
                        lastEmitPct = pct
                        lastEmitTimeMs = nowEmitMs
                        onProgress(pct, frac)
                    }
                }
                decJob.await()
                workerErr.get()?.let { throw it }
            }
        }
        Log.i("KiloUpscalePerf", "workers=$numWorkers parallelMs=${SystemClock.elapsedRealtime() - decodeStartedAtMs}")
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if (totalFramesRead < 2048L) {
            com.example.kilo.playback.NativeAudioEngine.nativeAbortUpscaledFlac(flacHandle)
            flacHandle = 0L
            partFlacFile.delete()
            return false
        }
        val finished = com.example.kilo.playback.NativeAudioEngine.nativeFinishUpscaledFlac(flacHandle)
        flacHandle = 0L
        val totalUpscaleMs = SystemClock.elapsedRealtime() - dlStartedAtMs
        val encMs = SystemClock.elapsedRealtime() - encStartedAtMs
        Log.i("KiloUpscalePerf", "song=${song.title} dlMs=$dlMs encMs=$encMs totalMs=$totalUpscaleMs frames=$totalFramesRead")
        val ok = finished && partFlacFile.exists() && partFlacFile.length() > 128L
        if (ok) {
            outFile.delete()
            partFlacFile.renameTo(outFile)
            val flacUriStr = Uri.fromFile(outFile).toString()
            val flacCodecLabel = "FLAC \u2022 24-bit \u2022 ${outSampleRate / 1000} kHz \u2022 Lossless"
            runCatching {
                val dlJson = runCatching {
                    JSONObject(preferences.getString("downloaded_song_uris", "{}") ?: "{}")
                }.getOrDefault(JSONObject())
                if (song.id.isNotBlank()) dlJson.put(song.id, flacUriStr)
                if (song.videoId.isNotBlank()) dlJson.put(song.videoId, flacUriStr)
                dlJson.put(safeId, flacUriStr)
                preferences.edit().putString("downloaded_song_uris", dlJson.toString()).apply()
            }
            val updatedSong = song.copy(
                audioUrl = flacUriStr,
                isDownloaded = true,
                codecInfo = flacCodecLabel
            )
            PlaybackRepository.remember(updatedSong)
            LosslessSource.register(updatedSong)
            runCatching {
                com.example.kilo.data.local.SmartOfflineCacheManager.recordCachedFile(
                    context = app,
                    trackKey = safeId,
                    file = outFile,
                    pinned = true
                )
            }
            runCatching {
                com.example.kilo.domain.audio.AudioUpscalerManager.configureForTrack(
                    context = app,
                    sourceBadge = "Upscaled FLAC",
                    isLosslessNative = true,
                    sampleRateHz = outSampleRate
                )
            }
            withContext(Dispatchers.Main) {
                val curState = _state.value
                val newPlaylist = curState.playlist.map { item ->
                    if (item.id == song.id || (song.videoId.isNotBlank() && item.videoId == song.videoId)) {
                        item.copy(audioUrl = flacUriStr, isDownloaded = true, codecInfo = flacCodecLabel)
                    } else item
                }
                val curActive = curState.activeSong
                val isCurrentSong = curActive.id == song.id ||
                    (song.videoId.isNotBlank() && curActive.videoId == song.videoId)
                val newDownloads = curState.downloadedSongs.filterNot {
                    it.id == song.id || (song.videoId.isNotBlank() && it.videoId == song.videoId)
                } + updatedSong
                updateSongDownloadFlag(song.id, true)
                persistDownloadedSongs(newDownloads)
                _state.value = _state.value.copy(
                    playlist = newPlaylist,
                    downloadedSongs = newDownloads,
                    activeCodecBadge = if (isCurrentSong) "FLAC 24-BIT" else curState.activeCodecBadge,
                    activeCodecDetail = if (isCurrentSong) flacCodecLabel else curState.activeCodecDetail
                )
                if (isCurrentSong) {
                    val fromStart = preferences.getBoolean("play_upscaled_from_start", true)
                    val targetPos = if (fromStart) 0L else player.currentPosition.coerceAtLeast(0L)
                    val wasPlaying = com.example.kilo.playback.engine.PlaybackIntentGuard.canBackgroundResume(
                        "upscaled_flac_swap",
                        player.isPlaying,
                        player.playWhenReady,
                        song.id
                    )
                    val idx = curState.currentIndex.coerceIn(0, (newPlaylist.size - 1).coerceAtLeast(0))
                    val items = newPlaylist.map { it.toMediaItem() }
                    if (items.isNotEmpty()) {
                        MainThreadPlayerGateway.setMediaItems(items, idx, targetPos)
                        MainThreadPlayerGateway.setVolume(curState.outputVolume.takeIf { it > 0f } ?: 1.0f)
                        MainThreadPlayerGateway.prepare()
                        if (wasPlaying) MainThreadPlayerGateway.play()
                        val dur = curState.currentDurationMs.coerceAtLeast(updatedSong.durationMs).coerceAtLeast(1L)
                        _playbackPosition.value = PlaybackPositionState(
                            positionMs = targetPos,
                            durationMs = dur,
                            progress = (targetPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        )
                    } else {
                        loadTrack(idx, autoPlay = wasPlaying, startPositionMs = targetPos)
                    }
                }
            }
        } else {
            partFlacFile.delete()
        }
        return ok
    } finally {
        if (flacHandle != 0L) {
            runCatching { com.example.kilo.playback.NativeAudioEngine.nativeAbortUpscaledFlac(flacHandle) }
        }
        if (partFlacFile.exists()) {
            runCatching { partFlacFile.delete() }
        }
    }
}

sealed class RecordingEnhanceState {
    data object Idle : RecordingEnhanceState()
    data class DownloadingModel(val percent: Int) : RecordingEnhanceState()
    data class Upscaling(val percent: Int) : RecordingEnhanceState()
}

private val _pendingEnhanceRecordingUri = MutableStateFlow<Uri?>(null)
val pendingEnhanceRecordingUri: StateFlow<Uri?> = _pendingEnhanceRecordingUri.asStateFlow()

private val _recordingEnhanceState = MutableStateFlow<RecordingEnhanceState>(RecordingEnhanceState.Idle)
val recordingEnhanceState: StateFlow<RecordingEnhanceState> = _recordingEnhanceState.asStateFlow()

fun isAiEnhanceModelReady(): Boolean =
    com.example.kilo.karaoke.SpleeterModelManager(getApplication()).isReady()

fun dismissEnhanceRecordingPrompt() {
    _pendingEnhanceRecordingUri.value = null
}

fun enhanceSavedRecording(uri: Uri) {
    _pendingEnhanceRecordingUri.value = null
    if (_recordingEnhanceState.value !is RecordingEnhanceState.Idle) return
    val app = getApplication<Application>()
    val treeUri = _state.value.downloadDirectoryUri?.let(Uri::parse)
    viewModelScope.launch(Dispatchers.IO) {
        val modelManager = com.example.kilo.karaoke.SpleeterModelManager(app)
        if (!modelManager.isReady()) {
            _recordingEnhanceState.value = RecordingEnhanceState.DownloadingModel(0)
            val dl = modelManager.downloadAndInstall(
                onProgress = { pct, _, _ ->
                    _recordingEnhanceState.value = RecordingEnhanceState.DownloadingModel(pct.coerceIn(0, 100))
                }
            )
            if (dl.isFailure) {
                _recordingEnhanceState.value = RecordingEnhanceState.Idle
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, "Could not install AI model: ${dl.exceptionOrNull()?.message ?: "error"}", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            singManager.refreshModelState()
        }

        _recordingEnhanceState.value = RecordingEnhanceState.Upscaling(0)
        val res = com.example.kilo.karaoke.AiRecordingEnhancer.enhance(app, uri, modelManager) { frac ->
            _recordingEnhanceState.value = RecordingEnhanceState.Upscaling((frac * 100f).toInt().coerceIn(0, 100))
        }
        _recordingEnhanceState.value = RecordingEnhanceState.Idle
        if (res.isSuccess) {
            _karaokeRecordings.value = runCatching { singManager.getAllRecordings(treeUri) }.getOrDefault(emptyList())
            scanDownloadedFolder(showMessage = false)
            withContext(Dispatchers.Main) {
                Toast.makeText(app, "Recording upscaled with Spleeter 2-Stems FP16 ONNX", Toast.LENGTH_SHORT).show()
            }
        } else {
            withContext(Dispatchers.Main) {
                Toast.makeText(app, "Could not upscale recording: ${res.exceptionOrNull()?.message ?: "error"}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

fun stopKaraokeRecording() {
    if (!_isKaraokeRecording.value) return
    karaokeRecordingTimerJob?.cancel()
    karaokeRecordingTimerJob = null
    _isKaraokeRecording.value = false
    _karaokeRecordingDurationMs.value = 0L
    val treeUri = _state.value.downloadDirectoryUri?.let(Uri::parse)
    viewModelScope.launch {
        val savedUri = singManager.stopRecording(treeUri)
        _karaokeRecordings.value = runCatching { singManager.getAllRecordings(treeUri) }.getOrDefault(emptyList())
        if (savedUri != null) {
            scanDownloadedFolder(showMessage = false)
            _pendingEnhanceRecordingUri.value = savedUri
        }
        val msg = when {
            savedUri != null -> "Recording saved to your library"
            treeUri == null -> "Set a download folder in Settings to save recordings."
            else -> "Could not save recording"
        }
        Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
    }
}

fun deleteKaraokeRecording(recording: KaraokeRecording) {
    viewModelScope.launch {
        if (singManager.deleteRecording(recording.uri)) {
            _karaokeRecordings.value = _karaokeRecordings.value.filterNot { it.id == recording.id }
        }
    }
}

fun playKaraokeRecording(recording: KaraokeRecording) {
    setSingMode(false)
    val item = SongItemClean(
        id = "karaoke_rec_${recording.id}",
        title = recording.title,
        artist = recording.artist,
        album = "Karaoke Recording",
        coverUrl = _state.value.activeSong.coverUrl,
        durationMs = recording.durationMs,
        audioUrl = recording.uri.toString(),
        isDownloaded = true
    )
    playSongFromShelf(item, listOf(item))
}

    fun selectKaraokeEngine(engine: KaraokeModelEngine) {
        singSeparationJob?.cancel()
        singSeparationJob = null
        singAiSwitchedVideoId = null
        singManager.selectEngine(engine)
        if (engine == KaraokeModelEngine.DSP_ONLY) {
            setPreferAiKaraokeStems(false)
        } else {
            preferences.edit().putBoolean("prefer_ai_karaoke_stems", true).apply()
            _preferAiKaraokeStems.value = true
            val isReady = singManager.modelStates.value[engine] is KaraokeModelState.Ready
            if (isReady) {
                if (singManager.on.value) {
                    startSingStemSeparationIfAvailable()
                }
            } else {
                downloadKaraokeModel(engine)
            }
        }
    }

fun setSeparationOverlap(overlap: SeparationOverlap) {
singManager.setSeparationOverlap(overlap)
}

fun setPreferAiKaraokeStems(enabled: Boolean) {
preferences.edit().putBoolean("prefer_ai_karaoke_stems", enabled).apply()
_preferAiKaraokeStems.value = enabled
if (!enabled && singManager.on.value) {
singSeparationJob?.cancel()
singManager.getKaraokeAudioProcessor().clearAiStems()
singAiSwitchedVideoId = null
} else if (enabled && singManager.on.value) {
startSingStemSeparationIfAvailable()
}
}

    fun downloadKaraokeModel(engine: KaraokeModelEngine = singManager.selectedEngine.value) {
        if (engine == KaraokeModelEngine.DSP_ONLY) return
        if (karaokeModelDownloadJob?.isActive == true) return
        val shortName = engine.title.substringBefore(" (")
        runCatching {
            Toast.makeText(
                getApplication(),
                "Installing $shortName (~${engine.approxMb} MB) model\u2026",
                Toast.LENGTH_SHORT
            ).show()
        }
        singManager.updateModelState(engine, KaraokeModelState.Downloading(0, 0f, engine.approxMb.toFloat()))
        karaokeModelDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = singManager.downloadModelBlocking(
                    engine = engine,
                    onProgress = { pct, dlMb, totalMb ->
                        singManager.updateModelState(engine, KaraokeModelState.Downloading(pct, dlMb, totalMb))
                    },
                    onCallCreated = { call ->
                        activeKaraokeModelCall = call
                    }
                )
                withContext(Dispatchers.Main) {
                    if (res.isSuccess) {
                        runCatching {
                            Toast.makeText(getApplication(), "$shortName model ready", Toast.LENGTH_SHORT).show()
                        }
                        if (singManager.on.value && singManager.selectedEngine.value == engine) {
                            startSingStemSeparationIfAvailable()
                        }
                    } else {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Check connection and retry"
                        runCatching {
                            Toast.makeText(getApplication(), "Model install needed: $err", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            } catch (e: CancellationException) {
                singManager.cancelModelDownloadCleanup(engine)
                throw e
            } finally {
                activeKaraokeModelCall = null
            }
        }
    }

fun cancelKaraokeModelDownload(engine: KaraokeModelEngine = singManager.selectedEngine.value) {
runCatching { activeKaraokeModelCall?.cancel() }
activeKaraokeModelCall = null
karaokeModelDownloadJob?.cancel()
karaokeModelDownloadJob = null
singManager.cancelModelDownloadCleanup(engine)
}

fun deleteKaraokeModel(engine: KaraokeModelEngine = singManager.selectedEngine.value) {
cancelKaraokeModelDownload(engine)
val stemsDir = java.io.File(getApplication<Application>().cacheDir, "karaoke_stems")
singManager.deleteModelAndStems(engine, stemsDir)
}

fun seekToMs(positionMs: Long) {
val dur = if (player.duration > 0L) player.duration else _state.value.currentDurationMs
if (dur <= 0L || player.currentMediaItem == null) return
val target = positionMs.coerceIn(0L, dur)
MainThreadPlayerGateway.seekTo(target)
_state.value = _state.value.copy(
progress = (target.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
currentPosMs = target
)
}

fun setPlaybackSpeedAndPitch(speed: Float, pitchSemitones: Int) {
val safeSpeed = speed.coerceIn(0.5f, 2.0f)
val safePitch = pitchSemitones.coerceIn(-6, 6)
val pitchFactor = Math.pow(2.0, safePitch / 12.0).toFloat()
runCatching {
player.playbackParameters = PlaybackParameters(safeSpeed, pitchFactor)
preferences.edit().putFloat("playback_speed", safeSpeed).apply()
_state.value = _state.value.copy(
playbackSpeed = safeSpeed,
playbackPitchSemitones = safePitch
)
}
}

fun setShakeToShuffleEnabled(enabled: Boolean) {
preferences.edit().putBoolean("shake_to_shuffle_enabled", enabled).apply()
_state.value = _state.value.copy(shakeToShuffleEnabled = enabled)
}

fun setDataSaverMobileEnabled(enabled: Boolean) {
preferences.edit().putBoolean("data_saver_mobile_enabled", enabled).apply()
_state.value = _state.value.copy(dataSaverMobileEnabled = enabled)
}

fun setHomeMixSource(source: String) {
val normalized = when (source) {
    "youtube", "both", "kilo" -> source
    else -> "kilo"
}
preferences.edit().putString("home_mix_source", normalized).apply()
_state.value = _state.value.copy(homeMixSource = normalized)
if ((normalized == "youtube" || normalized == "both") && _state.value.ytMixShelves.isEmpty()) {
    syncYoutubeMixes(showToast = false)
}
}

fun syncYoutubeMixes(showToast: Boolean = true) {
if (_state.value.isSyncingYtMixes) return
_state.value = _state.value.copy(isSyncingYtMixes = true)
viewModelScope.launch(Dispatchers.IO) {
    val mixes = runCatching { YtRepo.fetchYoutubeMixes() }.getOrDefault(emptyList())
    withContext(Dispatchers.Main) {
        _state.value = _state.value.copy(
            ytMixShelves = mixes,
            isSyncingYtMixes = false
        )
        if (showToast) {
            Toast.makeText(
                getApplication(),
                if (mixes.isNotEmpty()) "Synced ${mixes.size} YouTube Mix shelf(s)" else "No YouTube Mixes found — sign in to YouTube Music for personal mixes",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
}

    fun dismissOfflineFailoverPopup() {
        _state.value = _state.value.copy(offlineFailoverPopupMessage = null)
    }

    private var preOfflinePlaylist: List<SongItemClean> = emptyList()
    private var preOfflineIndex: Int = 0
    private var preOfflinePositionMs: Long = 0L
    private var offlineFailoverJob: kotlinx.coroutines.Job? = null
    private val offlineFailoverListener: (com.example.kilo.networkmonitor.NetworkHealthSnapshot) -> Unit = { snap ->
        val isOffline = snap.transport == com.example.kilo.networkmonitor.NetworkTransport.OFFLINE || !snap.validated
        offlineFailoverJob?.cancel()
        offlineFailoverJob = viewModelScope.launch(Dispatchers.Main) {
            kotlinx.coroutines.delay(if (isOffline) 2_000L else 1_500L)
            if (!preferences.getBoolean("auto_offline_downloads_switch", true)) return@launch
            val cur = _state.value
            if (isOffline && !cur.offlineFailoverActive) {
                val active = cur.activeSong
                val alreadyLocal = active.isDownloaded ||
                    active.audioUrl.startsWith("file://") ||
                    active.audioUrl.startsWith("content://")
                if (!alreadyLocal) {
                    val downloads = cur.downloadedSongs
                    if (downloads.isNotEmpty()) {
                        preOfflinePlaylist = cur.playlist
                        preOfflineIndex = cur.currentIndex
                        preOfflinePositionMs = player.currentPosition.coerceAtLeast(0L)
                        playSongFromShelf(downloads.first(), downloads, "offline_failover")
                        _state.value = _state.value.copy(
                            offlineFailoverActive = true,
                            offlineFailoverPopupMessage = "No internet connection. Automatically switched to your Downloaded songs (${downloads.size} tracks). Your previous song will resume when internet returns."
                        )
                    } else if (cur.playlist.isNotEmpty() && (player.isPlaying || player.playWhenReady)) {
                        _state.value = _state.value.copy(
                            offlineFailoverActive = true,
                            offlineFailoverPopupMessage = "No internet connection and no downloaded songs are saved yet."
                        )
                    }
                }
            } else if (!isOffline && cur.offlineFailoverActive) {
                val resumeList = preOfflinePlaylist
                val resumeIdx = preOfflineIndex
                val resumePos = preOfflinePositionMs
                preOfflinePlaylist = emptyList()
                if (resumeList.isNotEmpty()) {
                    val safeIdx = resumeIdx.coerceIn(0, resumeList.lastIndex)
                    val resumeSong = resumeList[safeIdx]
                    _state.value = _state.value.copy(
                        playlist = resumeList,
                        offlineFailoverActive = false,
                        offlineFailoverPopupMessage = null
                    )
                    loadTrack(safeIdx, autoPlay = true, startPositionMs = resumePos)
                    Toast.makeText(
                        getApplication(),
                        "Internet restored — resuming ${resumeSong.title}",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    _state.value = _state.value.copy(
                        offlineFailoverActive = false,
                        offlineFailoverPopupMessage = null
                    )
                }
            }
        }
    }
    init {
        com.example.kilo.networkmonitor.NetworkHealthMonitor.addListener(offlineFailoverListener)
    }

    fun isMeteredMobileDataSaverActive(): Boolean {
if (!_state.value.dataSaverMobileEnabled) return false
val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
return cm?.isActiveNetworkMetered == true
}

private fun updateActiveCodecInfo() {
val activeSong = _state.value.activeSong
if (activeSong.isDownloaded) {
val badge = if (activeSong.codecInfo.contains("FLAC", ignoreCase = true)) "FLAC 24-BIT" else "OFFLINE CACHE"
if (_state.value.activeCodecBadge != badge) {
_state.value = _state.value.copy(
activeCodecBadge = badge,
activeCodecDetail = activeSong.codecInfo.ifBlank { "Local offline file" }
)
}
return
}
val fmt = player.audioFormat
if (fmt != null) {
val codec = when {
fmt.sampleMimeType?.contains("opus", true) == true -> "OPUS"
fmt.sampleMimeType?.contains("mp4a", true) == true || fmt.sampleMimeType?.contains("aac", true) == true -> "AAC"
fmt.sampleMimeType?.contains("flac", true) == true -> "FLAC"
fmt.sampleMimeType?.contains("mpeg", true) == true -> "MP3"
else -> fmt.sampleMimeType?.substringAfter('/')?.uppercase(Locale.ROOT) ?: "AUDIO"
}
val kbps = if (fmt.bitrate > 0) "${fmt.bitrate / 1000} kbps" else null
val khz = if (fmt.sampleRate > 0) "${fmt.sampleRate / 1000} kHz" else null
val badge = listOfNotNull(codec, kbps, khz).joinToString(" \u00B7 ")
val detail = buildString {
append("Format: ${fmt.sampleMimeType ?: codec}")
if (fmt.bitrate > 0) append(" \u00B7 Bitrate: ${fmt.bitrate / 1000} kbps")
if (fmt.sampleRate > 0) append(" \u00B7 Sample Rate: ${fmt.sampleRate} Hz")
if (fmt.channelCount > 0) append(" \u00B7 Channels: ${fmt.channelCount}")
}
if (_state.value.activeCodecBadge != badge) {
_state.value = _state.value.copy(activeCodecBadge = badge, activeCodecDetail = detail)
}
} else if (activeSong.codecInfo.isNotBlank() && _state.value.activeCodecBadge != activeSong.codecInfo) {
_state.value = _state.value.copy(
activeCodecBadge = activeSong.codecInfo,
activeCodecDetail = activeSong.codecInfo
)
}
}

private fun saveLongTrackPosition(trackKey: String, posMs: Long) {
runCatching {
val obj = JSONObject(preferences.getString("long_track_resume_positions", "{}") ?: "{}")
obj.put(trackKey, posMs)
preferences.edit().putString("long_track_resume_positions", obj.toString()).apply()
}
}

private fun getSavedLongTrackPosition(trackKey: String): Long = runCatching {
val obj = JSONObject(preferences.getString("long_track_resume_positions", "{}") ?: "{}")
obj.optLong(trackKey, 0L)
}.getOrDefault(0L)

private fun clearSavedLongTrackPosition(trackKey: String) {
runCatching {
val obj = JSONObject(preferences.getString("long_track_resume_positions", "{}") ?: "{}")
if (obj.has(trackKey)) {
obj.remove(trackKey)
preferences.edit().putString("long_track_resume_positions", obj.toString()).apply()
}
}
}

fun downloadSelectedSongs(songs: List<SongItemClean>) {
if (songs.isEmpty()) return
if (_state.value.downloadDirectoryUri.isNullOrBlank()) {
Toast.makeText(getApplication(), "Choose a download folder in Settings first.", Toast.LENGTH_LONG).show()
return
}
val pending = songs.filter { it.videoId.isNotBlank() && downloadedUriForSong(it.id) == null && it.id !in _state.value.downloadsInProgress }
if (pending.isEmpty()) {
Toast.makeText(getApplication(), "Selected tracks are already downloaded.", Toast.LENGTH_SHORT).show()
return
}
Toast.makeText(getApplication(), "Downloading ${pending.size} selected tracks\u2026", Toast.LENGTH_SHORT).show()
viewModelScope.launch {
pending.forEach { song ->
if (downloadedUriForSong(song.id) == null && song.id !in _state.value.downloadsInProgress) {
toggleDownloadSong(song, showToast = false)
while (song.id in _state.value.downloadsInProgress) delay(250L)
}
}
}
}

fun addSelectedToPlaylist(playlistId: String, songs: List<SongItemClean>) {
if (songs.isEmpty()) return
val updated = _state.value.savedPlaylists.map { pl ->
if (pl.id != playlistId) pl else {
val existing = pl.songs.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
val additions = songs.filter { it.videoId.ifBlank { it.id } !in existing }
pl.copy(songs = pl.songs + additions, updatedAtMs = System.currentTimeMillis())
}
}
persistSavedPlaylists(updated)
Toast.makeText(getApplication(), "Added ${songs.size} tracks to playlist.", Toast.LENGTH_SHORT).show()
}

fun removeSelectedSongs(playlistId: String?, songs: List<SongItemClean>) {
if (songs.isEmpty()) return
val keys = songs.flatMap { listOf(it.id, it.videoId) }.filter { it.isNotBlank() }.toSet()
if (playlistId != null) {
val updated = _state.value.savedPlaylists.map { pl ->
if (pl.id != playlistId) pl else pl.copy(
songs = pl.songs.filterNot { it.id in keys || it.videoId in keys },
updatedAtMs = System.currentTimeMillis()
)
}
persistSavedPlaylists(updated)
} else {
songs.forEach { s ->
if (Favorites.isLiked(s.id)) Favorites.toggle(s)
}
}
}

fun refreshWeeklyRecap() {
viewModelScope.launch(Dispatchers.IO) {
val cutoff = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
val events = PlayedSongHistory.listeningEvents(500).filter { it.atMs >= cutoff }
val totalMs = events.sumOf { e ->
if (e.listenedMs > 0L) e.listenedMs else if (e.action == "complete" || e.action == "listen") 180_000L else 0L
}
val mins = (totalMs / 60_000L).toInt()
val trackCounts = events.groupBy { it.trackId }.mapValues { it.value.size }
val topTrackEvent = events.maxByOrNull { trackCounts[it.trackId] ?: 0 }
val artistCounts = events.filter { it.artist.isNotBlank() }.groupBy { it.artist }.mapValues { it.value.size }
val topArtist = artistCounts.maxByOrNull { it.value }?.key.orEmpty()
val catalog = (_state.value.homeShelves.flatMap { it.songs } + _state.value.playlist + Favorites.songs() + _state.value.downloadedSongs)
.distinctBy { it.videoId.ifBlank { it.id } }
val topIds = trackCounts.entries.sortedByDescending { it.value }.map { it.key }.take(20)
val topMix = topIds.mapNotNull { tid -> catalog.firstOrNull { it.id == tid || it.videoId == tid } }
.ifEmpty { catalog.take(15) }
_state.value = _state.value.copy(
weeklyMinutesListened = mins,
weeklyTopTrackTitle = topTrackEvent?.title.orEmpty(),
weeklyTopArtist = topArtist,
weeklyTopMixSongs = topMix
)
}
}

fun playWeeklyTopMix() {
val mix = _state.value.weeklyTopMixSongs
val first = mix.firstOrNull() ?: return
playSongFromShelf(first, mix, "weekly_top_mix")
}

fun setDefaultStartupTab(tab: String) {
preferences.edit().putString("default_startup_tab", tab).apply()
_state.value = _state.value.copy(defaultStartupTab = tab)
}

fun setBottomDockStyle(style: String) {
preferences.edit().putString("bottom_dock_style", style).apply()
_state.value = _state.value.copy(bottomDockStyle = style)
}

fun setShowTabLabels(show: Boolean) {
preferences.edit().putBoolean("show_tab_labels", show).apply()
_state.value = _state.value.copy(showTabLabels = show)
}

fun setSingLyricSizeSp(sizeSp: Int) {
preferences.edit().putInt("sing_lyric_size_sp", sizeSp).apply()
_state.value = _state.value.copy(singLyricSizeSp = sizeSp)
}

fun setSingWaveformRingEnabled(enabled: Boolean) {
preferences.edit().putBoolean("sing_waveform_ring_enabled", enabled).apply()
_state.value = _state.value.copy(singWaveformRingEnabled = enabled)
}

private var spotifySyncJob: Job? = null
private val _spotifySyncProgress = MutableStateFlow(SpotifySyncProgress())
val spotifySyncProgress: StateFlow<SpotifySyncProgress> = _spotifySyncProgress.asStateFlow()
private val _lastImportedSpotifyPlaylistId = MutableStateFlow<String?>(null)
val lastImportedSpotifyPlaylistId: StateFlow<String?> = _lastImportedSpotifyPlaylistId.asStateFlow()

private fun loadSpotifyLibrarySnapshot(): SpotifyZipImportData? {
    return try {
        val file = File(getApplication<Application>().filesDir, "spotify_library_snapshot.json")
        if (file.exists()) {
            val json = org.json.JSONObject(file.readText())
            SpotifyZipImportData(
                likedTracks = json.optJSONArray("likedTracks")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optJSONObject(i)?.let { obj ->
                            com.example.kilo.spotify.SpotifyImportTrack(
                                title = obj.optString("title"),
                                artist = obj.optString("artist"),
                                album = obj.optString("album"),
                                durationMs = obj.optLong("durationMs"),
                                coverUrl = obj.optString("coverUrl"),
                                spotifyId = obj.optString("spotifyId")
                            )
                        }
                    }
                } ?: emptyList(),
                playlists = json.optJSONArray("playlists")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optJSONObject(i)?.let { plObj ->
                            com.example.kilo.spotify.SpotifyImportPlaylist(
                                id = plObj.optString("id"),
                                name = plObj.optString("name"),
                                tracks = plObj.optJSONArray("tracks")?.let { trArr ->
                                    (0 until trArr.length()).mapNotNull { j ->
                                        trArr.optJSONObject(j)?.let { tr ->
                                            com.example.kilo.spotify.SpotifyImportTrack(
                                                title = tr.optString("title"),
                                                artist = tr.optString("artist"),
                                                album = tr.optString("album"),
                                                durationMs = tr.optLong("durationMs"),
                                                coverUrl = tr.optString("coverUrl"),
                                                spotifyId = tr.optString("spotifyId")
                                            )
                                        }
                                    }
                                } ?: emptyList()
                            )
                        }
                    }
                } ?: emptyList(),
                followedArtists = json.optJSONArray("followedArtists")?.let { arr ->
                    (0 until arr.length()).mapNotNull { I -> arr.optString(I) }
                } ?: emptyList(),
                historyEvents = emptyList(),
                foundSpotifyJson = json.optBoolean("foundSpotifyJson", false)
            )
        } else {
            null
        }
    } catch (e: Exception) {
        Log.e("KiloSpotifyImport", "Failed to load snapshot", e)
        null
    }
}

private fun saveSpotifyLibrarySnapshot(data: SpotifyZipImportData) {
    try {
        val file = File(getApplication<Application>().filesDir, "spotify_library_snapshot.json")
        val json = org.json.JSONObject()
            .put("likedTracks", org.json.JSONArray(data.likedTracks.map { track ->
                org.json.JSONObject()
                    .put("title", track.title)
                    .put("artist", track.artist)
                    .put("album", track.album)
                    .put("durationMs", track.durationMs)
                    .put("coverUrl", track.coverUrl)
                    .put("spotifyId", track.spotifyId)
            }))
            .put("playlists", org.json.JSONArray(data.playlists.map { pl ->
                org.json.JSONObject()
                    .put("id", pl.id)
                    .put("name", pl.name)
                    .put("tracks", org.json.JSONArray(pl.tracks.map { track ->
                        org.json.JSONObject()
                            .put("title", track.title)
                            .put("artist", track.artist)
                            .put("album", track.album)
                            .put("durationMs", track.durationMs)
                            .put("coverUrl", track.coverUrl)
                            .put("spotifyId", track.spotifyId)
                    }))
            }))
            .put("followedArtists", org.json.JSONArray(data.followedArtists))
            .put("foundSpotifyJson", data.foundSpotifyJson)
        file.writeText(json.toString(2))
    } catch (e: Exception) {
        Log.e("KiloSpotifyImport", "Failed to save snapshot", e)
    }
}

    fun syncSpotifyLibraryInBackground() {
        if (spotifySyncJob?.isActive == true) return
        val app = getApplication<Application>()
        fun emitSync(p: SpotifySyncProgress) {
            _spotifySyncProgress.value = p
            _state.value = _state.value.copy(spotifySyncProgress = p)
        }
        spotifySyncJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                emitSync(
                    SpotifySyncProgress(
                        isSyncing = true,
                        mode = "Web/API",
                        progress = 0.05f,
                        currentLabel = "Fetching Spotify library\u2026"
                    )
                )

                // 3.6.0 Pathfinder v2 + 3-Tier Auth (HTML Bootstrap -> TOTP -> Hidden WebView)
                val freshToken = com.example.kilo.spotify.SpotifyAuth(app).getAccessToken()
                    ?.takeIf { it.isNotBlank() }
                    ?: HybridSourceRegistry.ensureValidSpotifyWebToken(app).orEmpty()

                var finalData: SpotifyZipImportData? = null
                var modeUsed = "Pathfinder"

                if (freshToken.isNotBlank() || SpotifyAuthManager.isLoggedIn(app)) {
                    emitSync(
                        _spotifySyncProgress.value.copy(
                            currentLabel = "Fetching liked songs & playlists\u2026",
                            progress = 0.15f
                        )
                    )
                    val liked = SpotifyApiClient.getLikedTracks(app, limit = 500, offset = 0, token = freshToken.takeIf { it.isNotBlank() }).orEmpty().map { tr ->
                        SpotifyImportTrack(
                            title = tr.name,
                            artist = tr.artists.joinToString(", ") { it.name },
                            album = tr.album?.name.orEmpty(),
                            durationMs = tr.durationMs,
                            coverUrl = tr.album?.images?.firstOrNull()?.url.orEmpty(),
                            spotifyId = tr.id
                        )
                    }
                    val playlists = SpotifyApiClient.getUserPlaylists(app, limit = 200, offset = 0, token = freshToken.takeIf { it.isNotBlank() }).orEmpty().mapNotNull { pl ->
                        val plTracks = SpotifyApiClient.fetchPlaylistAllPages(app, pl.id).orEmpty().map { tr ->
                            SpotifyImportTrack(
                                title = tr.name,
                                artist = tr.artists.joinToString(", ") { it.name },
                                album = tr.album?.name.orEmpty(),
                                durationMs = tr.durationMs,
                                coverUrl = tr.album?.images?.firstOrNull()?.url.orEmpty(),
                                spotifyId = tr.id
                            )
                        }
                        if (plTracks.isNotEmpty()) SpotifyImportPlaylist("sp_web_${pl.id}", pl.name, plTracks) else null
                    }
                    finalData = if (liked.isNotEmpty() || playlists.isNotEmpty()) {
                        SpotifyZipImportData(liked, playlists, emptyList(), emptyList())
                    } else if (freshToken.isNotBlank()) {
                        modeUsed = "API"
                        com.example.kilo.spotify.SpotifyWebLibraryFetcher.fetchWithToken(freshToken)
                    } else {
                        null
                    }
                }

                // Tier 1: Always try tokenless public embed scraping for user's library
                // This catches public playlists, albums, and the user's own public library
                if (finalData == null || (finalData.likedTracks.isEmpty() && finalData.playlists.isEmpty())) {
                    _spotifySyncProgress.value = _spotifySyncProgress.value.copy(
                        currentLabel = "Checking public embeds\u2026",
                        progress = if (freshToken.isNotBlank()) 0.25f else 0.15f
                    )

                    // Fetch public user library via embed-based extraction
                    // This uses the user's Spotify URI if available or tries common public endpoints
                    val userUri = _state.value.spotifyUserUri ?: ""
                    if (userUri.isNotBlank()) {
                        val embedData = com.example.kilo.spotify.SpotifyLinkImporter.fetch(userUri)
                        if (embedData != null && (embedData.likedTracks.isNotEmpty() || embedData.playlists.isNotEmpty())) {
                            modeUsed = "Embed"
                            finalData = finalData?.let { existing ->
                                // Merge: keep existing as primary source, add embed data
                                SpotifyZipImportData(
                                    likedTracks = existing.likedTracks + embedData.likedTracks,
                                    playlists = existing.playlists + embedData.playlists,
                                    followedArtists = existing.followedArtists + embedData.followedArtists,
                                    historyEvents = existing.historyEvents + embedData.historyEvents,
                                    foundSpotifyJson = true
                                )
                            } ?: embedData
                        }
                    }
                }

                // Tier 2: Try OAuth custom flow if we have client ID configured
                if (finalData == null || (finalData?.likedTracks?.isEmpty() == true && finalData?.playlists?.isEmpty() == true)) {
                    _spotifySyncProgress.value = _spotifySyncProgress.value.copy(
                        currentLabel = "Checking OAuth library\u2026",
                        progress = 0.35f
                    )
                    val oauthData = com.example.kilo.spotify.SpotifyCustomOAuth.fetchOAuthLibrary(app)
                    if (oauthData != null && (oauthData.likedTracks.isNotEmpty() || oauthData.playlists.isNotEmpty())) {
                        modeUsed = "OAuth"
                        finalData = oauthData
                    }
                }

                // Tier 4: Load from cached snapshot/backup (Privacy Export JSON stored locally)
                if (finalData == null || (finalData.likedTracks.isEmpty() && finalData.playlists.isEmpty())) {
                    _spotifySyncProgress.value = _spotifySyncProgress.value.copy(
                        currentLabel = "Checking local cache\u2026",
                        progress = 0.45f
                    )
                    val snapData = loadSpotifyLibrarySnapshot()
                    if (snapData != null && (snapData.likedTracks.isNotEmpty() || snapData.playlists.isNotEmpty())) {
                        modeUsed = "Cache"
                        finalData = snapData
                    }
                }

                // Final check: if we still have no data, show helpful status
                if (finalData == null || (finalData.likedTracks.isEmpty() && finalData.playlists.isEmpty())) {
                    val noTokenMode = if (freshToken.isBlank()) "Token" else "API"
                    val fallbackStatus = SpotifySyncProgress(
                        isSyncing = false,
                        mode = modeUsed,
                        progress = 0f,
                        currentLabel = "No library found \u2014 use Spotify Data ZIP, link import, or check login"
                    )
                    _spotifySyncProgress.value = fallbackStatus
                    _state.value = _state.value.copy(spotifySyncProgress = fallbackStatus)
                    return@launch
                }

                val foundStatus = SpotifySyncProgress(
                    isSyncing = true,
                    mode = modeUsed,
                    progress = 0.5f,
                    totalCount = finalData!!.likedTracks.size + finalData.playlists.sumOf { it.tracks.size },
                    matchedCount = 0,
                    currentLabel = "Found ${finalData.likedTracks.size} Liked Songs \u00B7 ${finalData.playlists.size} Playlists \u2026"
                )
                _spotifySyncProgress.value = foundStatus
                _state.value = _state.value.copy(spotifySyncProgress = foundStatus)

                runSpotifyMatchPipeline(mode = modeUsed, data = finalData)

                // Save successful fetch as snapshot for future fallback
                if (modeUsed != "Cache") {
                    saveSpotifyLibrarySnapshot(finalData)
                }
                withContext(Dispatchers.Main) {
                    loadSpotifyLibrary()
                    Toast.makeText(
                        app,
                        "Synced ${finalData.likedTracks.size} liked songs & ${finalData.playlists.size} playlists",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("KiloSpotifyImport", "Background Spotify sync failed", e)
                val errorStatus = SpotifySyncProgress(
                    isSyncing = false,
                    mode = "Error",
                    progress = 0f,
                    currentLabel = "Sync failed: ${e.message?.takeIf { it.isNotBlank() } ?: "Unknown error"}"
                )
                _spotifySyncProgress.value = errorStatus
                _state.value = _state.value.copy(spotifySyncProgress = errorStatus)
            } finally {
                val finished = _spotifySyncProgress.value.copy(isSyncing = false)
                _spotifySyncProgress.value = finished
                _state.value = _state.value.copy(spotifySyncProgress = finished)
            }
        }
    }

    fun importSpotifyLink(urlOrUri: String) {
    val clean = urlOrUri.trim()
    if (clean.isBlank() || spotifySyncJob?.isActive == true) return
    val app = getApplication<Application>()
    _lastImportedSpotifyPlaylistId.value = null
    spotifySyncJob = viewModelScope.launch(Dispatchers.IO) {
        try {
            val initial = SpotifySyncProgress(
                isSyncing = true,
                mode = "Link",
                currentLabel = "Fetching Spotify link\u2026"
            )
            _spotifySyncProgress.value = initial
            _state.value = _state.value.copy(spotifySyncProgress = initial)

            val data = com.example.kilo.spotify.SpotifyLinkImporter.fetch(clean)
            if (data == null || data.playlists.isEmpty()) {
                val errStatus = SpotifySyncProgress(
                    isSyncing = false,
                    mode = "Link",
                    currentLabel = "Could not load Spotify link \u2014 check URL or use Data ZIP"
                )
                _spotifySyncProgress.value = errStatus
                _state.value = _state.value.copy(spotifySyncProgress = errStatus)
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, "Could not read Spotify link.", Toast.LENGTH_LONG).show()
                }
                return@launch
            }

            val totalTracks = data.playlists.sumOf { it.tracks.size }
            val plName = data.playlists.first().name
            val foundStatus = SpotifySyncProgress(
                isSyncing = true,
                mode = "Link",
                totalCount = totalTracks,
                currentLabel = "$plName \u00B7 $totalTracks tracks \u00B7 Matching\u2026"
            )
            _spotifySyncProgress.value = foundStatus
            _state.value = _state.value.copy(spotifySyncProgress = foundStatus)

            runSpotifyMatchPipeline(mode = "Link", data = data)
            val importedId = data.playlists.firstOrNull()?.id
            _lastImportedSpotifyPlaylistId.value = importedId
            withContext(Dispatchers.Main) {
                refreshCompanionFeatures()
                Toast.makeText(app, "Imported $plName.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("KiloSpotifyImport", "Spotify link import failed", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(app, "Could not import Spotify link.", Toast.LENGTH_SHORT).show()
            }
        } finally {
            val finished = _spotifySyncProgress.value.copy(isSyncing = false)
            _spotifySyncProgress.value = finished
            _state.value = _state.value.copy(spotifySyncProgress = finished)
        }
    }
}

fun cancelSpotifySync() {
    spotifySyncJob?.cancel()
    spotifySyncJob = null
    val stopped = _spotifySyncProgress.value.copy(isSyncing = false, currentLabel = "Cancelled")
    _spotifySyncProgress.value = stopped
    _state.value = _state.value.copy(spotifySyncProgress = stopped)
}

fun playImportedSpotifyPlaylist(playlistId: String) {
    val pl = _state.value.savedPlaylists.firstOrNull { it.id == playlistId } ?: return
    val first = pl.songs.firstOrNull() ?: return
    playSongFromShelf(first, pl.songs, "spotify_import")
}

fun importSpotifyDataZip(uri: Uri) {
        if (spotifySyncJob?.isActive == true) return
        val app = getApplication<Application>()
        spotifySyncJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val initial = SpotifySyncProgress(isSyncing = true, mode = "Data ZIP", currentLabel = "Reading ZIP\u2026")
                _spotifySyncProgress.value = initial
                _state.value = _state.value.copy(spotifySyncProgress = initial)

                val data = SpotifyPrivacyZipParser.parse(app, uri)
                if (!data.foundSpotifyJson && data.likedTracks.isEmpty() && data.playlists.isEmpty() && data.historyEvents.isEmpty()) {
                    val errStatus = SpotifySyncProgress(
                        isSyncing = false,
                        mode = "Data ZIP",
                        currentLabel = "No Spotify JSON files found in ZIP"
                    )
                    _spotifySyncProgress.value = errStatus
                    _state.value = _state.value.copy(spotifySyncProgress = errStatus)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(app, "No Spotify JSON files found in ZIP.", Toast.LENGTH_LONG).show()
                    }
                    return@launch
                }

                val foundStatus = SpotifySyncProgress(
                    isSyncing = true,
                    mode = "Data ZIP",
                    totalCount = data.likedTracks.size + data.playlists.sumOf { it.tracks.size },
                    currentLabel = "Found ${data.likedTracks.size} Liked Songs \u00B7 ${data.playlists.size} Playlists \u00B7 Matching\u2026"
                )
                _spotifySyncProgress.value = foundStatus
                _state.value = _state.value.copy(spotifySyncProgress = foundStatus)

                data.historyEvents.forEach { ev ->
                    tasteProfileStore.recordInteraction(ev)
                }
                runSpotifyMatchPipeline(mode = "Data ZIP", data = data)
                withContext(Dispatchers.Main) {
                    refreshCompanionFeatures()
                    Toast.makeText(app, "Spotify Data ZIP imported.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("KiloSpotifyImport", "Data ZIP import failed", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, "Could not import Spotify ZIP.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                val finished = _spotifySyncProgress.value.copy(isSyncing = false)
                _spotifySyncProgress.value = finished
                _state.value = _state.value.copy(spotifySyncProgress = finished)
            }
        }
    }

fun startCustomSpotifyOAuth(clientId: String) {
val clean = clientId.trim()
if (clean.isBlank()) {
Toast.makeText(getApplication(), "Enter your Spotify Client ID first.", Toast.LENGTH_SHORT).show()
return
}
_state.value = _state.value.copy(customSpotifyClientId = clean)
SpotifyCustomOAuth.launchPkceLogin(getApplication(), clean)
}

fun handleSpotifyOAuthCallback(uri: Uri) {
viewModelScope.launch {
val ok = SpotifyCustomOAuth.handleCallbackUri(getApplication(), uri)
_state.value = _state.value.copy(customSpotifyOAuthConnected = ok)
if (ok) {
Toast.makeText(getApplication(), "Custom Spotify OAuth connected.", Toast.LENGTH_SHORT).show()
syncCustomSpotifyOAuth()
} else {
Toast.makeText(getApplication(), "Spotify OAuth sign-in failed.", Toast.LENGTH_SHORT).show()
}
}
}

fun disconnectCustomSpotifyOAuth() {
SpotifyCustomOAuth.disconnect(getApplication())
_state.value = _state.value.copy(customSpotifyOAuthConnected = false)
}

fun syncCustomSpotifyOAuth() {
if (spotifySyncJob?.isActive == true) return
val app = getApplication<Application>()
spotifySyncJob = viewModelScope.launch(Dispatchers.IO) {
try {
val data = SpotifyCustomOAuth.fetchOAuthLibrary(app) ?: return@launch
runSpotifyMatchPipeline(mode = "OAuth", data = data)
withContext(Dispatchers.Main) { refreshCompanionFeatures() }
} finally {
val finished = _spotifySyncProgress.value.copy(isSyncing = false)
_spotifySyncProgress.value = finished
_state.value = _state.value.copy(spotifySyncProgress = finished)
}
}
}

    private suspend fun runSpotifyMatchPipeline(mode: String, data: SpotifyZipImportData) {
        data.followedArtists.forEach { artist ->
            if (artist.isNotBlank() && artist !in _state.value.listenerProfile.followedArtists) {
                toggleFollowedArtist(artist)
            }
        }

        val total = data.likedTracks.size + data.playlists.sumOf { it.tracks.size }
        if (total == 0) return

        var matchedCount = 0
        val needsLook = mutableListOf<SpotifyNeedsLookItem>()
        val semaphore = kotlinx.coroutines.sync.Semaphore(4)
        val stateMutex = kotlinx.coroutines.sync.Mutex()
        val updatedPlaylists = _state.value.savedPlaylists.toMutableList()

        fun publishProgressLocked(label: String) {
            val progressFloat = if (total > 0) matchedCount.toFloat() / total else 0f
            val progress = SpotifySyncProgress(
                isSyncing = true,
                mode = mode,
                progress = progressFloat,
                matchedCount = matchedCount,
                totalCount = total,
                currentLabel = label,
                needsLookCount = needsLook.size
            )
            _spotifySyncProgress.value = progress
            _state.value = _state.value.copy(spotifySyncProgress = progress)
        }

        fun upsertPlaylistLocked(spPlaylist: SpotifyImportPlaylist, resolvedSongs: List<SongItemClean>) {
            if (resolvedSongs.isEmpty()) return
            val existingIdx = updatedPlaylists.indexOfFirst {
                it.id == spPlaylist.id || it.name.equals(spPlaylist.name, ignoreCase = true)
            }
            if (existingIdx >= 0) {
                val existing = updatedPlaylists[existingIdx]
                val merged = (existing.songs + resolvedSongs).distinctBy { it.videoId.ifBlank { it.id } }
                updatedPlaylists[existingIdx] = existing.copy(songs = merged, updatedAtMs = System.currentTimeMillis())
            } else {
                updatedPlaylists += SavedPlaylist(
                    id = spPlaylist.id,
                    name = spPlaylist.name,
                    songs = resolvedSongs.distinctBy { it.videoId.ifBlank { it.id } },
                    source = "spotify"
                )
            }
        }

        fun spPlaceholderSong(sp: SpotifyImportTrack): SongItemClean {
            val rawKey = "${sp.title.trim().lowercase()}_${sp.artist.trim().lowercase()}".hashCode().toUInt().toString(16)
            val placeholderId = "spotify_saved_$rawKey"
            val song = SongItemClean(
                id = placeholderId,
                videoId = placeholderId,
                title = sp.title,
                artist = sp.artist,
                album = sp.album.ifBlank { "Spotify" },
                coverUrl = sp.coverUrl,
                durationMs = sp.durationMs
            )
            PlaybackRepository.remember(song)
            return song
        }

        coroutineScope {
            data.likedTracks.map { sp ->
                async(Dispatchers.IO) {
                    val outcome = semaphore.withPermit {
                        SpotifyTrackMatcher.matchTrack(sp)
                    }
                    stateMutex.withLock {
                        when (outcome) {
                            is SpotifyMatchOutcome.Matched -> {
                                if (!Favorites.isLiked(outcome.song.id)) Favorites.toggle(outcome.song)
                            }
                            is SpotifyMatchOutcome.NeedsLook -> {
                                val fallbackSong = spPlaceholderSong(sp)
                                if (!Favorites.isLiked(fallbackSong.id)) Favorites.toggle(fallbackSong)
                                needsLook += SpotifyNeedsLookItem(
                                    id = "nl_liked_${sp.title}_${sp.artist}".hashCode().toString(),
                                    playlistId = null,
                                    playlistName = "Liked Songs",
                                    spotifyTrack = sp,
                                    candidates = outcome.candidates
                                )
                            }
                            is SpotifyMatchOutcome.NoMatch -> {
                                val fallbackSong = spPlaceholderSong(sp)
                                if (!Favorites.isLiked(fallbackSong.id)) Favorites.toggle(fallbackSong)
                            }
                        }
                        matchedCount++
                        publishProgressLocked("${sp.title} \u00B7 ${sp.artist}")
                    }
                }
            }.awaitAll()
        }

        for (spPlaylist in data.playlists) {
            val resolvedSongs = mutableListOf<SongItemClean>()
            coroutineScope {
                spPlaylist.tracks.map { sp ->
                    async(Dispatchers.IO) {
                        val outcome = semaphore.withPermit {
                            SpotifyTrackMatcher.matchTrack(sp)
                        }
                        var snapshotToPersist: List<SavedPlaylist>? = null
                        stateMutex.withLock {
                            when (outcome) {
                                is SpotifyMatchOutcome.Matched -> resolvedSongs += outcome.song
                                is SpotifyMatchOutcome.NeedsLook -> {
                                    resolvedSongs += spPlaceholderSong(sp)
                                    needsLook += SpotifyNeedsLookItem(
                                        id = "nl_${spPlaylist.id}_${sp.title}_${sp.artist}".hashCode().toString(),
                                        playlistId = spPlaylist.id,
                                        playlistName = spPlaylist.name,
                                        spotifyTrack = sp,
                                        candidates = outcome.candidates
                                    )
                                }
                                is SpotifyMatchOutcome.NoMatch -> {
                                    resolvedSongs += spPlaceholderSong(sp)
                                }
                            }
                            matchedCount++
                            publishProgressLocked("${spPlaylist.name}: ${sp.title}")
                            if (matchedCount % 10 == 0 && resolvedSongs.isNotEmpty()) {
                                upsertPlaylistLocked(spPlaylist, resolvedSongs)
                                snapshotToPersist = updatedPlaylists.toList()
                            }
                        }
                        snapshotToPersist?.let { snap ->
                            withContext(Dispatchers.Main) { persistSavedPlaylists(snap) }
                        }
                    }
                }.awaitAll()
            }
            val finalPlaylistSnapshot = stateMutex.withLock {
                if (resolvedSongs.isNotEmpty()) {
                    upsertPlaylistLocked(spPlaylist, resolvedSongs)
                    updatedPlaylists.toList()
                } else null
            }
            if (finalPlaylistSnapshot != null) {
                withContext(Dispatchers.Main) { persistSavedPlaylists(finalPlaylistSnapshot) }
            }
        }

        withContext(Dispatchers.Main) {
            persistSavedPlaylists(updatedPlaylists.toList())
            val combinedNeedsLook = (_state.value.spotifyNeedsLookItems + needsLook).distinctBy { it.id }
            _state.value = _state.value.copy(
                spotifyNeedsLookItems = combinedNeedsLook,
                spotifySyncProgress = SpotifySyncProgress(
                    isSyncing = false,
                    mode = mode,
                    matchedCount = matchedCount,
                    totalCount = total,
                    currentLabel = "Sync complete",
                    needsLookCount = combinedNeedsLook.size
                )
            )
        }
    }

fun resolveSpotifyNeedsLook(itemId: String, chosenSong: SongItemClean) {
val current = _state.value
val item = current.spotifyNeedsLookItems.firstOrNull { it.id == itemId } ?: return
if (item.playlistId == null) {
if (!Favorites.isLiked(chosenSong.id)) Favorites.toggle(chosenSong)
} else {
val updated = current.savedPlaylists.toMutableList()
val idx = updated.indexOfFirst { it.id == item.playlistId || it.name.equals(item.playlistName, ignoreCase = true) }
if (idx >= 0) {
val pl = updated[idx]
val merged = (pl.songs + chosenSong).distinctBy { it.videoId.ifBlank { it.id } }
updated[idx] = pl.copy(songs = merged, updatedAtMs = System.currentTimeMillis())
} else {
updated += SavedPlaylist(id = item.playlistId, name = item.playlistName, songs = listOf(chosenSong), source = "spotify")
}
persistSavedPlaylists(updated)
}
val remaining = current.spotifyNeedsLookItems.filterNot { it.id == itemId }
_state.value = _state.value.copy(
spotifyNeedsLookItems = remaining,
spotifySyncProgress = _state.value.spotifySyncProgress.copy(needsLookCount = remaining.size)
)
}

fun autoAcceptAllSpotifyNeedsLook() {
val items = _state.value.spotifyNeedsLookItems
items.forEach { item ->
item.candidates.firstOrNull()?.first?.let { best ->
resolveSpotifyNeedsLook(item.id, best)
}
}
}

    private val _isKaraokeEnabled = MutableStateFlow(false)
    val isKaraokeEnabled: StateFlow<Boolean> = _isKaraokeEnabled.asStateFlow()

    @Volatile private var activeSingSeparationVideoId: String? = null
    @Volatile private var activeSingSeparationSongTitle: String? = null
    @Volatile private var pendingSingSeparationSong: SongItemClean? = null
    private val _singWaitingForOtherSong = MutableStateFlow<String?>(null)
    val singWaitingForOtherSong: StateFlow<String?> = _singWaitingForOtherSong.asStateFlow()

    fun setKaraokeEnabled(enabled: Boolean) {
        _isKaraokeEnabled.value = enabled
        singManager.getKaraokeAudioProcessor().isKaraokeEnabled = enabled
        if (enabled && !singManager.on.value) {
            setSingMode(true)
        }
    }

    fun toggleKaraoke() {
        setKaraokeEnabled(!_isKaraokeEnabled.value)
    }

    fun setSingMode(active: Boolean) {
        _isKaraokeEnabled.value = active
        singManager.getKaraokeAudioProcessor().isKaraokeEnabled = active
        singManager.setSingMode(active)
        if (!active) {
            val speed = _state.value.playbackSpeed.coerceIn(0.5f, 2f)
            runCatching { player.playbackParameters = PlaybackParameters(speed, 1.0f) }
            // Split-Plane v3.9.0: release ONNX native memory & tear down Mashup Deck B when closed
            singManager.releaseAiSessions()
            VybeMediaService.crossfadeOrchestrator?.onMashupDeckClosed()
        } else {
            VybeMediaService.crossfadeOrchestrator?.onMashupDeckOpened()
            // Default to Karaoke (0% vocals, 100% backing) immediately on Sing Mode open
            val activeSong = _state.value.activeSong
            val activeVid = activeSong.videoId.ifBlank { activeSong.id }
            val posMs = player.currentPosition.coerceAtLeast(0L)
            val durMs = (player.duration.takeIf { it > 0L } ?: activeSong.durationMs).coerceAtLeast(30_000L)
            singManager.onTrackChange(activeVid, posMs * 1000L)
            singManager.getKaraokeAudioProcessor().totalTrackDurationMs = durMs
            singManager.getKaraokeAudioProcessor().setTrackContext(activeVid, posMs, player.currentTimeline)
            singManager.setLevel(0.0f)
            singManager.setAccompanimentLevel(1.0f)
            val savedPitch = if (activeVid.isNotBlank()) preferences.getInt("sing_pitch_$activeVid", 0).coerceIn(-6, 6) else 0
            singManager.setSemitones(savedPitch)
            val pitch = Math.pow(2.0, savedPitch / 12.0).toFloat()
            val speed = _state.value.playbackSpeed.coerceIn(0.5f, 2f)
            runCatching { player.playbackParameters = PlaybackParameters(speed, pitch) }
            startSingStemSeparationIfAvailable()
        }
    }

fun setSingVocalLevel(level: Float) {
singManager.setLevel(level)
}

fun setSingBackingLevel(level: Float) {
singManager.setAccompanimentLevel(level)
}

fun setSingPitchSemitones(semitones: Int) {
val clamped = semitones.coerceIn(-6, 6)
singManager.setSemitones(clamped)
val activeSong = _state.value.activeSong
val key = activeSong.videoId.ifBlank { activeSong.id }
if (key.isNotBlank()) {
    preferences.edit().putInt("sing_pitch_$key", clamped).apply()
}
val pitch = Math.pow(2.0, clamped / 12.0).toFloat()
val speed = _state.value.playbackSpeed.coerceIn(0.5f, 2f)
runCatching { player.playbackParameters = PlaybackParameters(speed, pitch) }
}

fun seekByMs(deltaMs: Long) {
val dur = if (player.duration > 0) player.duration else _state.value.currentDurationMs
if (dur <= 0L || player.currentMediaItem == null) return
val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
MainThreadPlayerGateway.seekTo(target)
_state.value = _state.value.copy(
progress = (target.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
currentPosMs = target
)
}

    fun reseparateCurrentSongVocals() {
        val song = _state.value.activeSong
        val vid = song.videoId.ifBlank { song.id }
        if (vid.isBlank()) return
        singSeparationJob?.cancel()
        singSeparationJob = null
        activeSingSeparationVideoId = null
        activeSingSeparationSongTitle = null
        pendingSingSeparationSong = null
        _singWaitingForOtherSong.value = null
        com.example.kilo.karaoke.BackgroundVocalStripper.resetTrack(vid)
        singManager.stemStore.delete(vid)
        setSingMode(true)
    }

    fun cancelVocalStripping() {
        val activeSong = _state.value.activeSong
        val vid = activeSingSeparationVideoId ?: activeSong.videoId.ifBlank { activeSong.id }
        singSeparationJob?.cancel()
        singSeparationJob = null
        activeSingSeparationVideoId = null
        activeSingSeparationSongTitle = null
        pendingSingSeparationSong = null
        _singWaitingForOtherSong.value = null
        com.example.kilo.karaoke.BackgroundVocalStripper.cancelAll()
        singManager.cancelSeparation(vid.takeIf { it.isNotBlank() })
        Toast.makeText(getApplication(), "Vocal stripping cancelled", Toast.LENGTH_SHORT).show()
    }

    fun startSingStemSeparationIfAvailable(targetSong: SongItemClean = _state.value.activeSong) {
        if (!_preferAiKaraokeStems.value) return
        val vid = targetSong.videoId.ifBlank { targetSong.id }
        if (vid.isBlank()) return

        val currentSampleIdx = (player.currentPosition.coerceAtLeast(0L) * 44100L) / 1000L
        com.example.kilo.karaoke.BackgroundVocalStripper.updatePrioritySampleIndex(currentSampleIdx)

        if (singSeparationJob?.isActive == true) {
            if (activeSingSeparationVideoId == vid) {
                _singWaitingForOtherSong.value = null
                return
            }
            if (!singManager.stemStore.hasDualComplete(vid)) {
                pendingSingSeparationSong = targetSong
                val otherTitle = activeSingSeparationSongTitle?.takeIf { it.isNotBlank() } ?: "other song"
                _singWaitingForOtherSong.value = otherTitle
                if (singManager.on.value) {
                    Toast.makeText(
                        getApplication(),
                        "Waiting for \"$otherTitle\"'s vocals to be stripped…",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            return
        }

        _singWaitingForOtherSong.value = null
        activeSingSeparationVideoId = vid
        activeSingSeparationSongTitle = targetSong.title
        singSeparationJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                val stemsDir = java.io.File(app.cacheDir, "karaoke_stems").apply { mkdirs() }
                val safeId = vid.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val cachedSrc = java.io.File(stemsDir, "${safeId}_src.audio").takeIf { it.exists() && it.length() > 16_384L }
                val onDone: () -> Unit = {
                    viewModelScope.launch(Dispatchers.Main) {
                        val currentActiveVid = _state.value.activeSong.let { it.videoId.ifBlank { it.id } }
                        if (currentActiveVid == vid && (_isKaraokeEnabled.value || singManager.on.value)) {
                            val fromStart = preferences.getBoolean("play_stripped_from_start", true)
                            if (fromStart) {
                                MainThreadPlayerGateway.seekTo(0L)
                                singManager.getKaraokeAudioProcessor().seekAiStemMs(0L)
                                _playbackPosition.value = PlaybackPositionState(0L, _state.value.currentDurationMs, 0f)
                            } else {
                                val curPos = player.currentPosition.coerceAtLeast(0L)
                                singManager.getKaraokeAudioProcessor().seekAiStemMs(curPos)
                            }
                        }
                    }
                }
                singManager.startStemSeparationIfAvailable(vid, cachedSrc, stemsDir, onDone)
                if (!singManager.stemStore.hasDualComplete(vid) && cachedSrc == null && activeSingSeparationVideoId == vid) {
                    val resolved = resolveAudioFileForSing(app, targetSong, stemsDir, safeId)
                    if (resolved != null && activeSingSeparationVideoId == vid) {
                        singManager.startStemSeparationIfAvailable(vid, resolved, stemsDir, onDone)
                    }
                }
                com.example.kilo.karaoke.BackgroundVocalStripper.awaitActiveSeparations()
            } finally {
                val nextSong = pendingSingSeparationSong
                pendingSingSeparationSong = null
                activeSingSeparationVideoId = null
                activeSingSeparationSongTitle = null
                withContext(Dispatchers.Main.immediate) {
                    _singWaitingForOtherSong.value = null
                    if (nextSong != null) {
                        startSingStemSeparationIfAvailable(nextSong)
                    }
                }
            }
        }
    }

private fun resolveAudioFileForSing(
app: Application,
song: SongItemClean,
stemsDir: java.io.File,
safeId: String,
onProgress: ((Float) -> Unit)? = null
): java.io.File? {
val outFile = java.io.File(stemsDir, "${safeId}_src.audio")
if (outFile.exists() && outFile.length() > 16_384L) {
    onProgress?.invoke(1f)
    return outFile
}
return runCatching {
val localUriStr = song.audioUrl.takeIf { song.isDownloaded && it.isNotBlank() }
if (localUriStr != null) {
if (localUriStr.startsWith("/")) {
val f = java.io.File(localUriStr)
if (f.exists() && f.length() > 16_384L) return@runCatching f
} else {
val parsed = Uri.parse(localUriStr)
val filePath = parsed.path
if (parsed.scheme == "file" && !filePath.isNullOrBlank()) {
val f = java.io.File(filePath)
if (f.exists() && f.length() > 16_384L) return@runCatching f
} else {
val partFile = java.io.File(stemsDir, "${safeId}_src.audio.part")
app.contentResolver.openInputStream(parsed)?.use { input ->
partFile.outputStream().use { output -> input.copyTo(output) }
}
if (partFile.exists() && partFile.length() > 16_384L) {
    partFile.renameTo(outFile)
    onProgress?.invoke(1f)
    return@runCatching outFile
}
partFile.delete()
}
}
}
        com.example.kilo.spotify.SpotifyPlaceholderResolver.init(app)
        val rawVid = song.videoId.ifBlank { song.id }
        val streamVid = if (com.example.kilo.spotify.SpotifyPlaceholderResolver.isSpotifyPlaceholderId(rawVid)) {
            com.example.kilo.spotify.SpotifyPlaceholderResolver.resolveToYouTubeVideoId(app, rawVid)
        } else {
            rawVid.takeIf { it.isNotBlank() && !it.startsWith("local:") && !it.startsWith("karaoke_rec_") }
        }
        fun downloadStream(info: StreamInfo): java.io.File? {
            val partFile = java.io.File(stemsDir, "${safeId}_src.audio.part")
            val parsedUrl = java.net.URL(info.url)
            val host = parsedUrl.host.orEmpty()
            val isYouTubeCdn = host.endsWith("youtube.com") || host.endsWith("googlevideo.com")
            fun openConn(rangeHeader: String? = null): java.net.HttpURLConnection =
                (parsedUrl.openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", info.userAgent)
                    if (isYouTubeCdn) {
                        setRequestProperty("Referer", "https://www.youtube.com/")
                        setRequestProperty("Origin", "https://www.youtube.com")
                        setRequestProperty("Accept-Encoding", "identity")
                    }
                    if (rangeHeader != null) setRequestProperty("Range", rangeHeader)
                    (info.requestHeaders as Map<String, String>).forEach { (k, v) -> setRequestProperty(k, v) }
                }

            var knownLen = info.contentLength?.takeIf { it > 0L }
                ?: Uri.parse(info.url).getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
                ?: -1L
            if (isYouTubeCdn && knownLen <= 0L) {
                knownLen = runCatching {
                    val probe = openConn("bytes=0-0")
                    try {
                        val cr = probe.getHeaderField("Content-Range")
                        cr?.substringAfterLast("/")?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                            ?: probe.contentLengthLong.takeIf { it > 1024L }
                            ?: -1L
                    } finally {
                        probe.disconnect()
                    }
                }.getOrDefault(-1L)
            }
            if (isYouTubeCdn && knownLen > 524_288L) {
                val parallelResult = runCatching {
                    val numWorkers = if (player.isPlaying) 2 else 4 // Cap at 2 workers during active playback
                    val partSize = (knownLen + numWorkers - 1L) / numWorkers
                    val downloadedBytes = java.util.concurrent.atomic.AtomicLong(0L)
                    val lastPct = java.util.concurrent.atomic.AtomicInteger(-1)
                    java.io.RandomAccessFile(partFile, "rw").use { raf ->
                        raf.setLength(knownLen)
                    }
                    val pool = java.util.concurrent.Executors.newFixedThreadPool(numWorkers)
                    try {
                        val futures = (0 until numWorkers).map { w ->
                            pool.submit<Unit> {
                                val start = w * partSize
                                val endLimit = minOf(knownLen - 1L, (w + 1) * partSize - 1L)
                                if (start > endLimit) return@submit
                                val buf = ByteArray(131_072)
                                var offset = start
                                java.io.RandomAccessFile(partFile, "rw").use { raf ->
                                    raf.seek(start)
                                    while (offset <= endLimit) {
                                        val reqEnd = minOf(endLimit, offset + 524_287L)
                                        val c = openConn("bytes=$offset-$reqEnd")
                                        try {
                                            val code = c.responseCode
                                            if (code != 206) throw java.io.IOException("HTTP $code")
                                            c.inputStream.use { input ->
                                                while (offset <= endLimit) {
                                                    val read = input.read(buf)
                                                    if (read <= 0) break
                                                    val toWrite = minOf(read.toLong(), endLimit - offset + 1L).toInt()
                                                    raf.write(buf, 0, toWrite)
                                                    offset += toWrite
                                                    val totalNow = downloadedBytes.addAndGet(toWrite.toLong())
                                                    val pct = ((totalNow * 100L) / knownLen).toInt().coerceIn(0, 100)
                                                    val prev = lastPct.get()
                                                    if (pct >= prev + 3 && lastPct.compareAndSet(prev, pct)) {
                                                        onProgress?.invoke(pct / 100f)
                                                    }
                                                }
                                            }
                                        } finally {
                                            c.disconnect()
                                        }
                                    }
                                }
                            }
                        }
                        futures.forEach { it.get() }
                    } finally {
                        pool.shutdownNow()
                    }
                    if (partFile.exists() && partFile.length() == knownLen) {
                        outFile.delete()
                        partFile.renameTo(outFile)
                        onProgress?.invoke(1f)
                        outFile
                    } else {
                        partFile.delete()
                        null
                    }
                }.getOrNull()
                if (parallelResult != null) return parallelResult
                partFile.delete()
            }

            val conn = openConn()
            return try {
                if (conn.responseCode !in 200..299) return null
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: knownLen
                val buf = ByteArray(131_072)
                var copied = 0L
                var lastPct = -1
                conn.inputStream.use { input ->
                    java.io.BufferedOutputStream(partFile.outputStream(), 262_144).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            copied += read
                            if (totalBytes > 0L) {
                                val pct = ((copied * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct >= lastPct + 3) {
                                    lastPct = pct
                                    onProgress?.invoke(pct / 100f)
                                }
                            }
                        }
                    }
                }
                if (partFile.exists() && partFile.length() > 16_384L) {
                    outFile.delete()
                    partFile.renameTo(outFile)
                    onProgress?.invoke(1f)
                    outFile
                } else {
                    partFile.delete()
                    null
                }
            } catch (t: Throwable) {
                partFile.delete()
                null
            } finally {
                conn.disconnect()
            }
        }
        val initialInfo = if (!streamVid.isNullOrBlank()) {
            FastStream.peek(streamVid)
                ?: LosslessSource.peek(streamVid)
                ?: PlaybackRepository.resolvedStream(streamVid)
                ?: YtRepo.fetchStream(streamVid)
                ?: runCatching { StreamResolverProvider.get()?.resolve(streamVid) }.getOrNull()
        } else null
        if (initialInfo != null) {
            if (!streamVid.isNullOrBlank()) {
                val cachedLen = initialInfo.contentLength?.takeIf { it > 0L }
                    ?: Uri.parse(initialInfo.url).getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
                if (cachedLen != null && cachedLen > 16_384L) {
                    val cacheKey = com.example.kilo.streaming.AudioCache.keyFor(streamVid, initialInfo.url)
                    val simpleCache = com.example.kilo.streaming.AudioCache.get(app)
                    if (simpleCache.getCachedBytes(cacheKey, 0L, cachedLen) >= cachedLen) {
                        val partFile = java.io.File(stemsDir, "${safeId}_src.audio.part")
                        val cachedOk = runCatching {
                            val ds = com.example.kilo.streaming.AudioCache.dataSourceFactory(
                                app, initialInfo.userAgent, com.example.kilo.streaming.StreamRequestPolicy.headers(initialInfo)
                            ).createDataSource()
                            val spec = androidx.media3.datasource.DataSpec.Builder()
                                .setUri(Uri.parse(initialInfo.url))
                                .setKey(cacheKey)
                                .setPosition(0L)
                                .setLength(cachedLen)
                                .build()
                            ds.open(spec)
                            try {
                                val buf = ByteArray(131_072)
                                java.io.BufferedOutputStream(partFile.outputStream(), 262_144).use { out ->
                                    while (true) {
                                        val r = ds.read(buf, 0, buf.size)
                                        if (r <= 0) break
                                        out.write(buf, 0, r)
                                    }
                                }
                            } finally {
                                runCatching { ds.close() }
                            }
                            partFile.exists() && partFile.length() >= cachedLen
                        }.getOrDefault(false)
                        if (cachedOk) {
                            outFile.delete()
                            partFile.renameTo(outFile)
                            onProgress?.invoke(1f)
                            return@runCatching outFile
                        }
                        partFile.delete()
                    }
                }
            }
            downloadStream(initialInfo)?.let { return@runCatching it }
            if (!streamVid.isNullOrBlank()) {
                FastStream.invalidate(streamVid)
                PlaybackRepository.invalidateResolvedStream(streamVid)
                StreamResolverProvider.get()?.invalidate(streamVid, refused = true)
                val refreshedInfo = YtRepo.fetchStream(streamVid)
                    ?: runCatching { StreamResolverProvider.get()?.resolveFresh(streamVid) }.getOrNull()
                if (refreshedInfo != null) {
                    downloadStream(refreshedInfo)?.let { return@runCatching it }
                }
            }
        }
        // Fallback to JioSaavn 320k if YouTube download failed or song has no YouTube videoId
        val saavnFallback = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                com.example.kilo.data.remote.jiosaavn.JioSaavnProvider
                    .resolveStream(song.title, song.artist, song.durationMs)
            }
        }
        if (saavnFallback != null) {
            val saavnInfo = StreamInfo(
                url = saavnFallback.streamUrl,
                codec = "AAC • 48.0 kHz • 320 kbps",
                userAgent = "Mozilla/5.0",
                requestHeaders = mapOf("User-Agent" to "Mozilla/5.0", "Accept-Encoding" to "identity"),
                bitrateKbps = 320,
                videoId = streamVid ?: safeId,
                clientId = saavnFallback.providerName
            )
            return@runCatching downloadStream(saavnInfo)
        }
        null
}.getOrNull()
}

fun toggleFavorite(songId: String) {
val current = _state.value
val song = sequenceOf(current.playlist, current.quickPicks, current.searchResults)
.flatten().firstOrNull { it.id == songId }
?: current.homeShelves.asSequence().flatMap { it.songs.asSequence() }.firstOrNull { it.id == songId }
?: return
PlayedSongHistory.recordSignal(song, if (Favorites.isLiked(songId)) "unlike" else "like")
Favorites.toggle(song)
}

// Ultra-fast parallel multi-connection downloader (< 3-5 seconds per track)
fun toggleDownloadSong(song: SongItemClean, showToast: Boolean = true) {
if (song.id in _state.value.downloadsInProgress) return
val downloads = runCatching { JSONObject(preferences.getString("downloaded_song_uris", "{}") ?: "{}") }.getOrDefault(JSONObject())
val existingUri = downloads.optString(song.id).takeIf { it.isNotBlank() && it != "null" }
if (existingUri != null) {
val externallyManagedFile = song.id.startsWith("local:") || song.id.startsWith("import:")
if (!externallyManagedFile) runCatching { DocumentsContract.deleteDocument(getApplication<Application>().contentResolver, Uri.parse(existingUri)) }
downloads.remove(song.id)
preferences.edit().putString("downloaded_song_uris", downloads.toString()).apply()
updateSongDownloadFlag(song.id, false)
persistDownloadedSongs(_state.value.downloadedSongs.filterNot { it.id == song.id })
if (showToast) Toast.makeText(getApplication(), if (externallyManagedFile) "Removed from library; file kept." else "Download removed.", Toast.LENGTH_SHORT).show()
return
}
val folder = _state.value.downloadDirectoryUri?.let(Uri::parse)
val appCtx = getApplication<Application>()
val safeUpscaleId = song.videoId.ifBlank { song.id }.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
val existingFlac = java.io.File(java.io.File(appCtx.filesDir, "upscaled_flac"), "${safeUpscaleId}_24bit96k.flac")
if (existingFlac.exists() && existingFlac.length() > 16_384L) {
    val flacUriStr = Uri.fromFile(existingFlac).toString()
    val flacCodecLabel = "FLAC \u2022 24-bit \u2022 96 kHz \u2022 Lossless"
    downloads.put(song.id, flacUriStr)
    if (song.videoId.isNotBlank()) downloads.put(song.videoId, flacUriStr)
    preferences.edit().putString("downloaded_song_uris", downloads.toString()).apply()
    val savedFlacSong = song.copy(audioUrl = flacUriStr, isDownloaded = true, codecInfo = flacCodecLabel)
    updateSongDownloadFlag(song.id, true)
    persistDownloadedSongs(_state.value.downloadedSongs.filterNot { it.id == song.id || (song.videoId.isNotBlank() && it.videoId == song.videoId) } + savedFlacSong)
    if (showToast) Toast.makeText(appCtx, "Saved ${song.title} as 24-bit FLAC!", Toast.LENGTH_SHORT).show()
    return
}
if (folder == null) {
if (showToast) Toast.makeText(getApplication(), "Choose a download folder in Settings first.", Toast.LENGTH_LONG).show()
return
}
if (song.videoId.isBlank()) return

_state.value = _state.value.copy(downloadsInProgress = _state.value.downloadsInProgress + (song.id to DownloadTaskState(song, 0.02f)))
viewModelScope.launch {
val result = withContext(Dispatchers.IO) {
runCatching {
val app = getApplication<Application>()
val downloadPreset = AudioQualityPreset.fromPreference(
preferences.getString("download_quality", "Auto")
)
val canTryLossless = downloadPreset == AudioQualityPreset.AUTO || downloadPreset.requiresLosslessSource
if (canTryLossless && LosslessSource.isEnabled(app)) {
LosslessSource.register(song, song.videoId)
}
var info = if (canTryLossless && LosslessSource.isEnabled(app)) {
LosslessSource.resolve(app, song.videoId, downloadPreset.sourceValue)
} else null
var usingLossless = info != null && (
info.codec.contains("flac", ignoreCase = true) || info.codec.contains("alac", ignoreCase = true)
)
if (downloadPreset.requiresLosslessSource && !usingLossless) {
error("Lossless download unavailable. Connect an authorized lossless source and verify your account supports this quality.")
}
if (info == null) {
info = FastStream.get(song.videoId, { id -> YtRepo.fetchStream(id) }, app)
?: error("Could not resolve audio stream")
}
var streamInfo: StreamInfo = requireNotNull(info) { "Could not resolve audio stream" }

fun fileFormat(source: StreamInfo): Pair<String, String> = when {
source.codec.contains("flac", ignoreCase = true) -> "audio/flac" to "flac"
source.codec.contains("alac", ignoreCase = true) -> "audio/mp4" to "m4a"
source.codec.contains("m4a", ignoreCase = true) || source.codec.contains("aac", ignoreCase = true) -> "audio/mp4" to "m4a"
else -> "audio/webm" to "webm"
}

val resolver = getApplication<Application>().contentResolver
val treeId = DocumentsContract.getTreeDocumentId(folder)
val parent = DocumentsContract.buildDocumentUriUsingTree(folder, treeId)
val safeTitle = song.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80)
val safeArtist = song.artist.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(50)
val (mime, ext) = fileFormat(streamInfo)
val target = DocumentsContract.createDocument(resolver, parent, mime, "$safeTitle - $safeArtist.$ext")
?: error("Could not create file")

fun copyAudio(source: StreamInfo) {
if (!usingLossless && source.requestHeaders.isEmpty()) {
val totalBytes = ChunkedDownloader.contentLength(source.url, source.userAgent)
if (totalBytes in 1..60_000_000L) {
val bytes = ChunkedDownloader.download(source.url, source.userAgent, totalBytes) { p ->
updateDownloadProgress(song.id, p)
}
resolver.openOutputStream(target, "w")?.use { it.write(bytes) }
?: error("Could not write file")
return
}
}
val connection = (URL(source.url).openConnection() as HttpURLConnection).apply {
connectTimeout = 8000
readTimeout = 30000
instanceFollowRedirects = true
setRequestProperty("User-Agent", source.userAgent)
setRequestProperty("Accept-Encoding", "identity")
(source.requestHeaders as Map<String, String>).forEach { (name: String, value: String) -> setRequestProperty(name, value) }
if (!usingLossless) setRequestProperty("Referer", "https://www.youtube.com/")
}
try {
val status = connection.responseCode
if (status !in 200..299) throw IOException("Audio request HTTP $status")
val length = connection.contentLengthLong
var copied = 0L
connection.inputStream.use { input ->
resolver.openOutputStream(target, "w")?.buffered(65536)?.use { output ->
val buffer = ByteArray(128 * 1024)
while (true) {
val count = input.read(buffer)
if (count < 0) break
output.write(buffer, 0, count)
copied += count
if (length > 0) updateDownloadProgress(song.id, (copied.toFloat() / length).coerceIn(0f, 1f))
}
} ?: error("Could not write file")
}
} finally {
connection.disconnect()
}
}

try {
var attempt = 0
while (true) {
try {
copyAudio(streamInfo)
break
} catch (error: Exception) {
val rejectedUrl = generateSequence(error as Throwable?) { it.cause }
.any { throwable ->
throwable.message?.let { message ->
message.contains("403") || message.contains("410")
} == true
}
if (attempt++ > 0 || !rejectedUrl) throw error
if (usingLossless) {
LosslessSource.invalidateForRefresh(song.videoId)
streamInfo = LosslessSource.resolve(app, song.videoId, downloadPreset.sourceValue)
?: throw error
if (fileFormat(streamInfo).second != ext) throw error
} else {
FastStream.invalidateForRefresh(song.videoId)
streamInfo = FastStream.get(song.videoId, { id -> YtRepo.fetchStream(id) }, app)
?: throw error
}
}
}
} catch (error: Exception) {
runCatching { DocumentsContract.deleteDocument(resolver, target) }
throw error
}
Pair(target, streamInfo.codec)
}
}
val saved = result.getOrNull()
if (saved != null) {
downloads.put(song.id, saved.first.toString())
preferences.edit().putString("downloaded_song_uris", downloads.toString()).apply()
val savedSong = song.copy(isDownloaded = true, codecInfo = saved.second)
updateSongDownloadFlag(song.id, true)
persistDownloadedSongs(_state.value.downloadedSongs.filterNot { it.id == song.id } + savedSong)
_state.value = _state.value.copy(downloadsInProgress = _state.value.downloadsInProgress - song.id)
if (showToast) Toast.makeText(getApplication(), "Saved ${song.title} for offline play!", Toast.LENGTH_SHORT).show()
} else {
_state.value = _state.value.copy(downloadsInProgress = _state.value.downloadsInProgress - song.id)
val errorMsg = result.fold({ _ -> "Network error" }, { e -> e.localizedMessage ?: "Network error" })
if (showToast) Toast.makeText(getApplication(), "Download failed: $errorMsg", Toast.LENGTH_LONG).show()
}
}
}

private fun updateDownloadProgress(songId: String, progress: Float) {
val tasks = _state.value.downloadsInProgress
val task = tasks[songId] ?: return
_state.value = _state.value.copy(downloadsInProgress = tasks + (songId to task.copy(progress = progress)))
}

private fun downloadedUriForSong(songId: String): Uri? {
val encoded = runCatching { JSONObject(preferences.getString("downloaded_song_uris", "{}") ?: "{}") }.getOrNull()
?.optString(songId)?.takeIf { it.isNotBlank() && it != "null" } ?: return null
return Uri.parse(encoded)
}

private fun loadDownloadedSongs(): List<SongItemClean> = runCatching {
val array = JSONArray(preferences.getString("downloaded_songs", "[]"))
(0 until array.length()).mapNotNull { index ->
val item = array.optJSONObject(index) ?: return@mapNotNull null
val songId = item.optString("id")
if (songId.isBlank() || downloadedUriForSong(songId) == null) return@mapNotNull null
SongItemClean(
id = songId,
videoId = item.optString("videoId", songId),
title = item.optString("title", "Downloaded track"),
artist = item.optString("artist", "Unknown artist"),
album = item.optString("album"),
coverUrl = item.optString("coverUrl"),
durationMs = item.optLong("durationMs", 215000L),
codecInfo = item.optString("codecInfo", "AAC • 256 kbps • Offline"),
isDownloaded = true,
themeColor = 0xFFFF7043L
)
}
}.getOrDefault(emptyList())

private fun persistDownloadedSongs(songs: List<SongItemClean>) {
val array = JSONArray()
songs.forEach { song ->
array.put(JSONObject().apply {
put("id", song.id)
put("videoId", song.videoId)
put("title", song.title)
put("artist", song.artist)
put("album", song.album)
put("coverUrl", song.coverUrl)
put("durationMs", song.durationMs)
put("codecInfo", song.codecInfo)
})
}
preferences.edit().putString("downloaded_songs", array.toString()).apply()
_state.value = _state.value.copy(downloadedSongs = songs)
}

private fun updateSongDownloadFlag(songId: String, downloaded: Boolean) {
fun List<SongItemClean>.updated() = map { if (it.id == songId) it.copy(isDownloaded = downloaded) else it }
_state.value = _state.value.copy(
playlist = _state.value.playlist.updated(),
quickPicks = _state.value.quickPicks.updated(),
searchResults = _state.value.searchResults.updated(),
homeShelves = _state.value.homeShelves.map { it.copy(songs = it.songs.updated()) },
savedPlaylists = _state.value.savedPlaylists.map { it.copy(songs = it.songs.updated()) }
)
}

fun setAutoLayoutMode(mode: String) {
if (mode !in AUTO_LAYOUT_MODES) return
preferences.edit().putString("auto_layout_mode", mode).apply()
_state.value = _state.value.copy(autoLayoutMode = mode)
}

fun setAutoPlayOnCarConnect(enabled: Boolean) {
preferences.edit().putBoolean("auto_play_car_connect", enabled).apply()
_state.value = _state.value.copy(autoPlayOnCarConnect = enabled)
}

fun setPauseForCalls(enabled: Boolean) {
preferences.edit().putBoolean("pause_for_calls", enabled).apply()
_state.value = _state.value.copy(pauseForCalls = enabled)
PlayerHolder.setCallAudioFocus(enabled)
}

fun setMatureContentFilter(enabled: Boolean) {
preferences.edit().putBoolean("filter_mature_content", enabled).apply()
_state.value = _state.value.copy(filterMatureContent = enabled)
loadHome()
}

fun surpriseMe() {
viewModelScope.launch {
val snapshot = _state.value
val (history, likedSongs) = withContext(Dispatchers.IO) {
Pair(
Triple(
PlayedSongHistory.ids().toList(),
SessionStore.recentSongs().flatMap { listOf(it.id, it.videoId) },
PlayedSongHistory.listeningEvents(500)
),
Favorites.songs()
)
}
val seenIds = (history.first + history.second).filter(String::isNotBlank).toSet()
val likedIds = snapshot.favoriteIds + likedSongs.flatMap { listOf(it.id, it.videoId) }
fun eligible(source: List<SongItemClean>) = source.asSequence()
.filter { it.videoId.isNotBlank() }
.filter { song ->
val ids = listOf(song.id, song.videoId)
ids.none { it in seenIds || it in likedIds || it in snapshot.notRecommendedIds }
}
.filter { !snapshot.filterMatureContent || !it.isExplicit }
.distinctBy { it.videoId }
.toList()

var unseen = eligible(snapshot.homeShelves.flatMap { it.songs })
if (unseen.isEmpty()) {
val query = snapshot.listenerProfile.favoriteGenres.firstOrNull()
?.let { "new $it songs" }
?: snapshot.listenerProfile.followedArtists.firstOrNull()
?.let { "new music like $it" }
?: "new music discoveries"
unseen = withContext(Dispatchers.IO) {
eligible(YtRepo.searchSongs(query))
}
}
if (unseen.isEmpty()) {
Toast.makeText(getApplication(), "No fresh picks right now. Try again shortly.", Toast.LENGTH_SHORT).show()
return@launch
}
unseen = rankHomeFeedSongs(unseen, snapshot, history.third, likedSongs)
_state.value = _state.value.copy(playlist = unseen, currentIndex = 0)
loadTrack(0, autoPlay = true)
}
}

fun setPlayerStyle(styleId: String) {
if (PLAYER_STYLE_PRESETS.none { it.id == styleId }) return
preferences.edit().putString("player_style_id", styleId).apply()
_state.value = _state.value.copy(selectedPlayerStyleId = styleId)
}

fun openCustomPlayerColorDialog() {
_state.value = _state.value.copy(showCustomPlayerColorDialog = true)
}

fun closeCustomPlayerColorDialog() {
_state.value = _state.value.copy(showCustomPlayerColorDialog = false)
}

fun setCustomPlayerAccent(hex: String) {
val color = parsePlayerColor(hex) ?: return
preferences.edit().putString("custom_player_accent", playerColorHex(color))
.putString("player_style_id", "style_custom").apply()
_state.value = _state.value.copy(
customPlayerAccent = color,
selectedPlayerStyleId = "style_custom",
showCustomPlayerColorDialog = false
)
}

private fun loadAccounts(): List<UserProfileAccount> = runCatching {
val json = JSONArray(preferences.getString("profile_accounts", "[]"))
(0 until json.length()).mapNotNull { index ->
val item = json.optJSONObject(index) ?: return@mapNotNull null
val id = item.optString("id")
if (id.isBlank()) return@mapNotNull null
UserProfileAccount(
id = id,
name = item.optString("name", "Music Profile"),
profileImage = item.optString("profileImage"),
cookie = item.optString("cookie"),
favoriteGenre = item.optString("favoriteGenre", "Discover")
)
}.ifEmpty { listOf(UserProfileAccount("1", "Main Profile", "", "", "Discover")) }
}.getOrDefault(listOf(UserProfileAccount("1", "Main Profile", "", "", "Discover")))

private fun persistAccounts(accounts: List<UserProfileAccount>, activeId: String) {
val json = JSONArray()
accounts.forEach { account ->
json.put(JSONObject()
.put("id", account.id)
.put("name", account.name)
.put("profileImage", account.profileImage)
.put("cookie", account.cookie)
.put("favoriteGenre", account.favoriteGenre))
}
preferences.edit()
.putString("profile_accounts", json.toString())
.putString("active_account_id", activeId)
.apply()
}

private fun loadSavedPlaylists(): List<SavedPlaylist> = runCatching {
val array = JSONArray(preferences.getString("saved_playlists", "[]"))
(0 until array.length()).mapNotNull playlistLoop@ { index ->
val item = array.optJSONObject(index) ?: return@playlistLoop null
val songsJson = item.optJSONArray("songs") ?: JSONArray()
val songs = (0 until songsJson.length()).mapNotNull songLoop@ { songIndex ->
val json = songsJson.optJSONObject(songIndex) ?: return@songLoop null
SongItemClean(
id = json.optString("id"), videoId = json.optString("videoId"),
title = json.optString("title"), artist = json.optString("artist"),
album = json.optString("album"), coverUrl = json.optString("coverUrl"),
durationMs = json.optLong("durationMs", 215000L),
isDownloaded = json.optBoolean("isDownloaded", false),
themeColor = 0xFFFF7043L
)
}
SavedPlaylist(
id = item.optString("id"),
name = item.optString("name"),
songs = songs,
description = item.optString("description"),
coverUrl = item.optString("coverUrl"),
source = item.optString("source", "custom"),
updatedAtMs = item.optLong("updatedAtMs", 0L)
)
}
}.getOrDefault(emptyList())

private fun persistSavedPlaylists(playlists: List<SavedPlaylist>) {
val array = JSONArray()
playlists.forEach { playlist ->
val songs = JSONArray()
playlist.songs.forEach { song ->
songs.put(JSONObject().apply {
put("id", song.id); put("videoId", song.videoId); put("title", song.title)
put("artist", song.artist); put("album", song.album); put("coverUrl", song.coverUrl)
put("durationMs", song.durationMs); put("isDownloaded", song.isDownloaded)
})
}
array.put(JSONObject().put("id", playlist.id)
.put("name", playlist.name)
.put("description", playlist.description)
.put("coverUrl", playlist.coverUrl)
.put("source", playlist.source)
.put("updatedAtMs", playlist.updatedAtMs)
.put("songs", songs))
}
preferences.edit().putString("saved_playlists", array.toString()).apply()
_state.value = _state.value.copy(savedPlaylists = playlists)
}

fun addSongToPlaylist(playlistId: String, song: SongItemClean) {
val songKey = song.videoId.ifBlank { song.id }
var targetName: String? = null
var alreadyExists = false
val updated = _state.value.savedPlaylists.map { playlist ->
    if (playlist.id == playlistId) {
        targetName = playlist.name
        if (playlist.songs.none { it.videoId.ifBlank { it.id } == songKey }) {
            playlist.copy(songs = playlist.songs + song, updatedAtMs = System.currentTimeMillis())
        } else {
            alreadyExists = true
            playlist
        }
    } else playlist
}
persistSavedPlaylists(updated)
val label = targetName
if (!label.isNullOrBlank()) {
    val msg = if (alreadyExists) "Already in $label" else "Added to $label"
    Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
}
}

fun duplicateVoicePlaylist(playlistId: String) {
val original = _state.value.savedPlaylists.firstOrNull { it.id == playlistId } ?: return
val baseName = "${original.name} (Copy)".take(80)
var name = baseName
var suffix = 2
while (_state.value.savedPlaylists.any { it.name.equals(name, ignoreCase = true) }) {
val ending = " ($suffix)"
name = original.name.take((80 - ending.length).coerceAtLeast(1)) + ending
suffix++
}
persistSavedPlaylists(_state.value.savedPlaylists + original.copy(
id = "playlist-${java.util.UUID.randomUUID()}",
name = name,
updatedAtMs = System.currentTimeMillis()
))
}

fun downloadVoicePlaylist(playlistId: String) {
val saved = _state.value.savedPlaylists.firstOrNull { it.id == playlistId } ?: return
downloadAllPlaylistTracks(saved.name, saved.songs)
}

/** Extends a saved playlist with locally-ranked recommendations matching its feature DNA. */
fun findSimilarSongsForPlaylist(playlistId: String) {
val playlist = _state.value.savedPlaylists.firstOrNull { it.id == playlistId } ?: return
if (!playlistSimilarityJobs.add(playlistId)) return
Toast.makeText(getApplication(), "Finding songs that fit ${playlist.name}…", Toast.LENGTH_SHORT).show()
viewModelScope.launch {
try {
val additions = withContext(Dispatchers.IO) {
runCatching {
val app = getApplication<Application>()
val seeds = playlist.songs
.filter { it.id.isNotBlank() || it.videoId.isNotBlank() }
.distinctBy { it.videoId.ifBlank { it.id } }
if (seeds.isEmpty()) return@runCatching emptyList()

val events = PlayedSongHistory.listeningEvents(500)
val now = System.currentTimeMillis()
val cached = TrackFeatureDatabase.read(app, seeds.map { it.id })
val seedProfiles = seeds.map { song ->
cached[song.id]?.takeIf { now - it.updatedAtMs < 7L * 24L * 60L * 60L * 1000L }
?: SongFeatureExtractionPipeline.extract(
TrackFeatureInput(
id = song.id,
aliases = setOf(song.id, song.videoId).filter(String::isNotBlank).toSet(),
title = song.title,
artist = song.artist,
album = song.album,
durationMs = song.durationMs,
providerGenres = events.filter { it.trackId == song.id || it.trackId == song.videoId }
.flatMap { it.genres }.toSet(),
languageHint = song.languageCode.ifBlank {
events.firstOrNull {
(it.trackId == song.id || it.trackId == song.videoId) && it.language.isNotBlank()
}?.language ?: CompanionFeatureAdapter.languageOf(song.title)
},
liked = song.id in _state.value.favoriteIds || song.videoId in _state.value.favoriteIds,
downloaded = song.isDownloaded
),
events,
now
)
}
TrackFeatureDatabase.write(app, seedProfiles)
val dna = PlaylistDNAEngine.analyze(seedProfiles)
val queries = dna.searchQueries(limit = 8)
if (queries.isEmpty()) return@runCatching emptyList()

val existingIds = seeds.flatMap { listOf(it.id, it.videoId) }
.filter(String::isNotBlank).toSet()
val candidates: List<SongItemClean> = coroutineScope {
queries.map { query ->
async(Dispatchers.IO) { runCatching { YtRepo.searchSongs(query) }.getOrDefault(emptyList()) }
}.awaitAll().flatten()
}.asSequence()
.filter { it.id.isNotBlank() && it.videoId.isNotBlank() }
.filterNot { it.isExplicit && _state.value.filterMatureContent }
.filterNot { it.videoId in existingIds || it.id in existingIds }
.filterNot { isCollectionLikeResult( it.title, it.album, it.durationMs) }
.distinctBy { it.videoId.ifBlank { it.id } }
.take(240)
.toList()
if (candidates.isEmpty()) return@runCatching emptyList()

val candidateCache = TrackFeatureDatabase.read(app, candidates.map { it.id })
val candidateProfiles = candidates.map { song ->
candidateCache[song.id]?.takeIf { now - it.updatedAtMs < 7L * 24L * 60L * 60L * 1000L }
?: SongFeatureExtractionPipeline.extract(
TrackFeatureInput(
id = song.id,
aliases = setOf(song.id, song.videoId).filter(String::isNotBlank).toSet(),
title = song.title,
artist = song.artist,
album = song.album,
durationMs = song.durationMs,
providerGenres = events.filter { it.trackId == song.id || it.trackId == song.videoId }
.flatMap { it.genres }.toSet(),
languageHint = song.languageCode.ifBlank {
events.firstOrNull {
(it.trackId == song.id || it.trackId == song.videoId) && it.language.isNotBlank()
}?.language ?: CompanionFeatureAdapter.languageOf(song.title)
}
),
events,
now
)
}
TrackFeatureDatabase.write(app, candidateProfiles)
val profileById = candidateProfiles.associateBy { it.trackId }
candidates.mapNotNull { song ->
val profile = profileById[song.id] ?: return@mapNotNull null
Pair(song, PlaylistDNAEngine.score(dna, profile))
}.filter { it.second >= 0.08f }
.sortedByDescending { it.second }
.take(20)
.map { it.first }
}.onFailure {
if (it is CancellationException) throw it
Log.w("KiloPlaylistDNA", "Playlist similarity search failed", it)
}
.getOrDefault(emptyList())
}
if (additions.isEmpty()) {
Toast.makeText(getApplication(), "No close matches found yet. Try again after adding more songs.", Toast.LENGTH_LONG).show()
return@launch
}
val current = _state.value.savedPlaylists
val existingPlaylist = current.firstOrNull { it.id == playlistId } ?: return@launch
val existingIds = existingPlaylist.songs.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
val newSongs = additions.filter { it.videoId.ifBlank { it.id } !in existingIds }
if (newSongs.isEmpty()) {
Toast.makeText(getApplication(), "No new matches found for ${existingPlaylist.name}.", Toast.LENGTH_LONG).show()
return@launch
}
val merged = existingPlaylist.copy(
songs = existingPlaylist.songs + newSongs,
updatedAtMs = System.currentTimeMillis()
)
persistSavedPlaylists(current.map { if (it.id == playlistId) merged else it })
Toast.makeText(getApplication(), "Added ${newSongs.size} similar songs to ${existingPlaylist.name}.", Toast.LENGTH_LONG).show()
} finally {
playlistSimilarityJobs.remove(playlistId)
}
}
}

fun removeSongFromPlaylist(playlistId: String, songId: String) {
val updated = _state.value.savedPlaylists.map { playlist ->
if (playlist.id != playlistId) playlist else playlist.copy(
songs = playlist.songs.filterNot { it.id == songId || it.videoId == songId },
updatedAtMs = System.currentTimeMillis()
)
}
persistSavedPlaylists(updated)
}

fun reorderPlaylistSong(playlistId: String, fromIndex: Int, toIndex: Int) {
val updated = _state.value.savedPlaylists.map { playlist ->
if (playlist.id != playlistId || fromIndex !in playlist.songs.indices || toIndex !in playlist.songs.indices) return@map playlist
val tracks = playlist.songs.toMutableList()
val moved = tracks.removeAt(fromIndex)
tracks.add(toIndex.coerceIn(0, tracks.size), moved)
playlist.copy(songs = tracks, updatedAtMs = System.currentTimeMillis())
}
persistSavedPlaylists(updated)
}

fun updatePlaylistDetails(playlistId: String, name: String, description: String, coverUrl: String) {
val cleanName = name.trim().take(80)
if (cleanName.isBlank()) return
val updated = _state.value.savedPlaylists.map { playlist ->
if (playlist.id == playlistId) playlist.copy(
name = cleanName,
description = description.trim().take(240),
coverUrl = coverUrl.trim().take(1000),
updatedAtMs = System.currentTimeMillis()
) else playlist
}
persistSavedPlaylists(updated)
}

fun deletePlaylist(playlistId: String) {
persistSavedPlaylists(_state.value.savedPlaylists.filterNot { it.id == playlistId })
}

fun createEmptyPlaylist(name: String, description: String = "", coverUrl: String = "") {
val cleanName = name.trim().take(80)
if (cleanName.isBlank()) return
val duplicate = _state.value.savedPlaylists.any { it.name.equals(cleanName, ignoreCase = true) }
if (duplicate) {
Toast.makeText(getApplication(), "A playlist with that name already exists.", Toast.LENGTH_SHORT).show()
return
}
val playlist = SavedPlaylist(
id = "playlist-${java.util.UUID.randomUUID()}",
name = cleanName,
songs = emptyList(),
description = description.trim().take(240),
coverUrl = coverUrl.trim().take(1000)
)
persistSavedPlaylists(_state.value.savedPlaylists + playlist)
}

fun saveOfficialPlaylistToLibrary(playlistId: String, title: String, songs: List<SongItemClean>, coverUrl: String = "") {
if (playlistId.isBlank() || title.isBlank() || songs.isEmpty()) return
val id = "official-$playlistId"
if (_state.value.savedPlaylists.any { it.id == id }) return
persistSavedPlaylists(_state.value.savedPlaylists + SavedPlaylist(
id = id,
name = title.trim().take(80),
songs = songs.distinctBy { it.videoId.ifBlank { it.id } },
coverUrl = coverUrl,
source = "official"
))
}

fun saveOfficialPlaylist(playlist: SongItemClean) {
val playlistId = playlist.playlistId.trim()
if (playlistId.isBlank()) return
val savedId = "official-$playlistId"
if (_state.value.savedPlaylists.any { it.id == savedId }) {
Toast.makeText(getApplication(), "Already saved to KILO playlists.", Toast.LENGTH_SHORT).show()
return
}
viewModelScope.launch {
val tracks = withContext(Dispatchers.IO) {
runCatching { YtRepo.fetchPlaylistTracks(playlistId) }.getOrDefault(emptyList())
}
if (tracks.isEmpty()) {
Toast.makeText(getApplication(), "This playlist could not be saved right now.", Toast.LENGTH_SHORT).show()
return@launch
}
saveOfficialPlaylistToLibrary(playlistId, playlist.title, tracks, playlist.coverUrl)
Toast.makeText(getApplication(), "Saved ${playlist.title} to your library.", Toast.LENGTH_SHORT).show()
}
}

fun applySearchedPlaylistBulkAction(playlist: SongItemClean, action: SearchedPlaylistBulkAction) {
val playlistId = playlist.playlistId.trim()
if (playlistId.isBlank()) {
Toast.makeText(getApplication(), "This playlist doesn’t provide a downloadable track list.", Toast.LENGTH_SHORT).show()
return
}
viewModelScope.launch {
Toast.makeText(getApplication(), "Loading tracks from ${playlist.title}…", Toast.LENGTH_SHORT).show()
val tracks = withContext(Dispatchers.IO) {
runCatching { YtRepo.fetchPlaylistTracks(playlistId) }.getOrDefault(emptyList())
}.distinctBy { it.videoId.ifBlank { it.id } }
if (tracks.isEmpty()) {
Toast.makeText(getApplication(), "Couldn’t load this playlist’s tracks.", Toast.LENGTH_SHORT).show()
return@launch
}

when (action) {
SearchedPlaylistBulkAction.DOWNLOAD_ALL -> downloadAllPlaylistTracks(playlist.title, tracks)
SearchedPlaylistBulkAction.LIKE_ALL -> {
val alreadyLiked = Favorites.ids()
val toLike = tracks.filter { it.videoId.ifBlank { it.id } !in alreadyLiked }
withContext(Dispatchers.IO) {
toLike.forEach { PlayedSongHistory.recordSignal(it, "like") }
}
val added = Favorites.addAll(toLike)
Toast.makeText(getApplication(), "Liked $added tracks from ${playlist.title}.", Toast.LENGTH_SHORT).show()
}
SearchedPlaylistBulkAction.DONT_RECOMMEND_ALL -> {
val hiddenIds = _state.value.notRecommendedIds + tracks.flatMap { song ->
listOf(song.id, song.videoId).filter(String::isNotBlank)
}
preferences.edit().putStringSet("not_recommended_ids", hiddenIds).apply()
_state.value = _state.value.copy(notRecommendedIds = hiddenIds)
Toast.makeText(getApplication(), "${tracks.size} tracks from ${playlist.title} won’t be recommended.", Toast.LENGTH_SHORT).show()
}
}
}
}

private fun downloadAllPlaylistTracks(title: String, tracks: List<SongItemClean>) {
if (_state.value.downloadDirectoryUri.isNullOrBlank()) {
Toast.makeText(getApplication(), "Choose a download folder in Settings first.", Toast.LENGTH_LONG).show()
return
}
val pending = tracks.filter { song ->
song.videoId.isNotBlank() && downloadedUriForSong(song.id) == null && song.id !in _state.value.downloadsInProgress
}
if (pending.isEmpty()) {
Toast.makeText(getApplication(), "These tracks are already downloaded.", Toast.LENGTH_SHORT).show()
return
}
Toast.makeText(getApplication(), "Downloading ${pending.size} tracks from $title…", Toast.LENGTH_LONG).show()
viewModelScope.launch {
pending.forEach { song ->
if (downloadedUriForSong(song.id) != null || song.id in _state.value.downloadsInProgress) return@forEach
toggleDownloadSong(song, showToast = false)
while (song.id in _state.value.downloadsInProgress) delay(250L)
}
val completed = pending.count { downloadedUriForSong(it.id) != null }
Toast.makeText(getApplication(), "Downloaded $completed of ${pending.size} tracks from $title…", Toast.LENGTH_LONG).show()
}
}

fun addPlaylistToAutoplay(playlistId: String) {
val saved = _state.value.savedPlaylists.firstOrNull { it.id == playlistId } ?: return
val tracks = saved.songs.filter { it.videoId.isNotBlank() || it.id.isNotBlank() }
if (tracks.isEmpty()) {
Toast.makeText(getApplication(), "This playlist has no playable songs yet.", Toast.LENGTH_SHORT).show()
return
}

val current = _state.value
val trackIds = tracks.map { it.videoId.ifBlank { it.id } }
val queueTailIds = current.playlist.takeLast(tracks.size).map { it.videoId.ifBlank { it.id } }
if (queueTailIds == trackIds) {
Toast.makeText(getApplication(), "${saved.name} is already at the end of your queue.", Toast.LENGTH_SHORT).show()
return
}

val startNow = player.mediaItemCount == 0 || current.playlist.isEmpty() || current.activeSong.id.startsWith("radio:")
if (startNow) {
_state.value = current.copy(playlist = tracks, currentIndex = 0)
loadTrack(0, autoPlay = true, selectionSource = "settings_autoplay_playlist")
} else {
// This only appends a user-selected saved playlist to Media3's existing
// queue. The current item and its playback state are left untouched.
MainThreadPlayerGateway.addMediaItems(tracks.map { it.toMediaItem() })
_state.value = current.copy(playlist = current.playlist + tracks)
}
Toast.makeText(getApplication(), "${saved.name} added to autoplay.", Toast.LENGTH_SHORT).show()
}

fun createPlaylist(name: String, song: SongItemClean) {
val cleanName = name.trim()
if (cleanName.isEmpty()) return
val playlist = SavedPlaylist("playlist-${java.util.UUID.randomUUID()}", cleanName, listOf(song))
persistSavedPlaylists(_state.value.savedPlaylists + playlist)
}

fun savePendingDriveRecapAsPlaylist(name: String) {
val recap = _state.value.pendingDriveRecap ?: return
val cleanName = name.trim().take(80)
if (cleanName.isBlank() || recap.songs.isEmpty()) return
val playlist = SavedPlaylist("drive-recap-${recap.id}", cleanName, recap.songs.distinctBy { it.videoId })
persistSavedPlaylists(_state.value.savedPlaylists + playlist)
DriveRecapStore.removePending(preferences, recap.id)
_state.value = _state.value.copy(pendingDriveRecap = DriveRecapStore.pending(preferences))
Toast.makeText(getApplication(), "Drive recap saved to your library.", Toast.LENGTH_SHORT).show()
}

fun setSongNotForMood(song: SongItemClean, mood: String) {
val cleanMood = mood.trim().take(64)
if (cleanMood.isBlank()) return
MoodTrackFeedbackStore.setNotForMood(preferences, cleanMood, song)
PlayedSongHistory.recordSignal(song, "not_for_mood:${cleanMood.lowercase(Locale.ROOT)}")
val hidden = MoodTrackFeedbackStore.hiddenIds(preferences, cleanMood)
val isCurrentMoodPage = _state.value.currentScreen == ScreenNav.BROWSE_CATEGORY &&
_state.value.browseCategoryKind == BrowseCategoryKind.MOOD &&
_state.value.browseCategoryTitle.equals(cleanMood, ignoreCase = true)
if (_state.value.selectedMood.equals(cleanMood, ignoreCase = true)) {
_state.value = _state.value.copy(notForCurrentMoodIds = hidden)
}
Toast.makeText(getApplication(), "We’ll keep ${song.title} out of $cleanMood mixes.", Toast.LENGTH_SHORT).show()
if (isCurrentMoodPage) openBrowseCategory(cleanMood, BrowseCategoryKind.MOOD)
else if (_state.value.selectedMood.equals(cleanMood, ignoreCase = true)) loadHome()
}

fun setSongRecommendation(songId: String, recommend: Boolean) {
val ids = _state.value.notRecommendedIds.toMutableSet()
if (recommend) ids.remove(songId) else ids.add(songId)
preferences.edit().putStringSet("not_recommended_ids", ids.toSet()).apply()
_state.value = _state.value.copy(notRecommendedIds = ids)
}

    // ───────────────────────── OFFLINE ML KIT LYRICS TRANSLATION ACTIONS ─────────────────────────

    fun refreshDownloadedLanguageModels() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val codes = lyricsTranslator.getDownloadedLanguageCodes()
                _downloadedLanguageModels.value = codes
            }
        }
    }

    fun downloadOfflineLanguage(langCode: String) {
        if (langCode in _downloadingLanguageModels.value) return
        viewModelScope.launch {
            _downloadingLanguageModels.value = _downloadingLanguageModels.value + langCode
            val result = try {
                withContext(Dispatchers.IO) {
                    lyricsTranslator.downloadLanguageModel(langCode)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                _downloadingLanguageModels.value = _downloadingLanguageModels.value - langCode
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            _downloadingLanguageModels.value = _downloadingLanguageModels.value - langCode
            if (result.isSuccess) {
                refreshDownloadedLanguageModels()
                runCatching {
                    Toast.makeText(
                        getApplication(),
                        "${OfflineLyricsTranslator.displayName(langCode)} offline pack ready",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                val msg = result.exceptionOrNull()?.localizedMessage ?: "Download failed"
                runCatching {
                    Toast.makeText(
                        getApplication(),
                        "Could not download ${OfflineLyricsTranslator.displayName(langCode)}: $msg",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun deleteOfflineLanguage(langCode: String) {
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    lyricsTranslator.deleteLanguageModel(langCode)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (result.isSuccess) {
                refreshDownloadedLanguageModels()
                if (_lyricsTranslationLanguage.value == langCode || lastTranslatedSourceLang == langCode) {
                    clearLyricsTranslationState()
        clearRomanizationState()
                }
                runCatching {
                    Toast.makeText(
                        getApplication(),
                        "Removed ${OfflineLyricsTranslator.displayName(langCode)} pack",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun setLyricsTranslationLanguage(langCode: String) {
        if (_lyricsTranslationLanguage.value == langCode) return
        preferences.edit().putString("lyrics_translation_lang", langCode).apply()
        _lyricsTranslationLanguage.value = langCode
        clearLyricsTranslationState()
        clearRomanizationState()
        if (!_isLyricsTranslationEnabled.value) {
            preferences.edit().putBoolean("lyrics_translation_enabled", true).apply()
            _isLyricsTranslationEnabled.value = true
        }
        val mlCode = OfflineLyricsTranslator.normalizeForMlKit(langCode)
        if (OfflineLyricsTranslator.supportsOfflinePack(langCode) && mlCode !in _downloadedLanguageModels.value) {
            runCatching {
                Toast.makeText(
                    getApplication(),
                    "${OfflineLyricsTranslator.displayName(langCode)} requires an external offline pack (~30 MB) on first translation",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun toggleRomanization() {
        val next = !_isRomanizationEnabled.value
        preferences.edit().putBoolean("lyrics_romanize_enabled", next).apply()
        _isRomanizationEnabled.value = next
        if (!next) {
            romanizeJob?.cancel()
            _romanizedLyrics.value = emptyMap()
        }
    }

    fun romanizeTrackLyrics(lines: List<LyricsLine>) {
        if (!_isRomanizationEnabled.value || lines.isEmpty()) {
            _romanizedLyrics.value = emptyMap()
            return
        }
        romanizeJob?.cancel()
        romanizeJob = viewModelScope.launch(Dispatchers.Default) {
            val map = LinkedHashMap<Int, String>(lines.size)
            for (i in lines.indices) {
                val rom = ScriptRomanizer.romanize(lines[i].content)
                if (!rom.isNullOrBlank()) {
                    map[i] = rom
                }
            }
            _romanizedLyrics.value = map
        }
    }

    fun toggleLyricsTranslation() {
        val next = !_isLyricsTranslationEnabled.value
        preferences.edit().putBoolean("lyrics_translation_enabled", next).apply()
        _isLyricsTranslationEnabled.value = next
        if (!next) {
            clearLyricsTranslationState()
        clearRomanizationState()
        }
    }

    fun clearRomanizationState() {
        romanizeJob?.cancel()
        romanizeJob = null
        _romanizedLyrics.value = emptyMap()
    }

    fun clearLyricsTranslationState() {
        lyricsTranslationJob?.cancel()
        lyricsTranslationJob = null
        lastTranslatedSourceLang = null
        _translatedLyrics.value = emptyMap()
        _isTranslatingLyrics.value = false
        _translationStatus.value = null
        _translationError.value = null
    }

    fun translateTrackLyrics(trackId: String, lines: List<LyricsLine>) {
        if (!_isLyricsTranslationEnabled.value || trackId.isBlank() || lines.isEmpty()) {
            clearLyricsTranslationState()
        clearRomanizationState()
            return
        }
        val targetLang = _lyricsTranslationLanguage.value
        lyricsTranslationJob?.cancel()
        _isTranslatingLyrics.value = true
        _translationError.value = null
        _translationStatus.value = "Detecting language\u2026"
        lyricsTranslationJob = viewModelScope.launch {
            val outcome = try {
                lyricsTranslator.translateLyrics(
                    trackId = trackId,
                    lines = lines,
                    targetLang = targetLang,
                    onStatus = { status -> _translationStatus.value = status }
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                TranslationOutcome.Error(t.localizedMessage ?: "Offline translation unavailable")
            }
            when (outcome) {
                is TranslationOutcome.Success -> {
                    lastTranslatedSourceLang = outcome.sourceLanguage.takeIf { it.isNotBlank() }
                    _translatedLyrics.value = outcome.lines
                    _translationStatus.value = null
                    _translationError.value = null
                    _isTranslatingLyrics.value = false
                    refreshDownloadedLanguageModels()
                }
                is TranslationOutcome.Status -> {
                    _translatedLyrics.value = emptyMap()
                    _translationStatus.value = outcome.message
                    _translationError.value = null
                    _isTranslatingLyrics.value = false
                }
                is TranslationOutcome.Error -> {
                    _translatedLyrics.value = emptyMap()
                    _translationStatus.value = null
                    _translationError.value = outcome.message
                    _isTranslatingLyrics.value = false
                }
            }
        }
    }

override fun onCleared() {
OfflineFailoverCoordinator.mainUiActive = false
com.example.kilo.networkmonitor.NetworkHealthMonitor.removeListener(offlineFailoverListener)
offlineFailoverJob?.cancel()
Favorites.removeListener(favoriteListener)
preferences.unregisterOnSharedPreferenceChangeListener(driveRecapPreferenceListener)
radioRecordingJob?.cancel()
lyricsTranslationJob?.cancel()
if (lyricsTranslatorDelegate.isInitialized()) {
    runCatching { lyricsTranslatorDelegate.value.close() }
}
player.removeListener(playbackListener)
updateAudioEffectSession(false)
equalizerController.release()
disconnectMediaController()
}
}
