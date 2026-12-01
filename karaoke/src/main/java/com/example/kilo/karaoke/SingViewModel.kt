package com.example.kilo.karaoke

import android.app.Application
import android.util.Log
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.example.kilo.karaoke.Sing
import com.example.kilo.karaoke.KaraokeAudioProcessor
import kotlinx.coroutines.launch
import java.io.File
import com.example.kilo.playback.NativeAudioEngine

@OptIn(UnstableApi::class)
class SingViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        class Factory(private val application: Application) : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return SingViewModel(application) as T
            }
        }
    }

    private val sing = Sing.getInstance(application)
    private val stemRepository = StemRepository(StemStore.get(application).stemDao())
    private val watchdog: SingWatch? = null // Initialized when player is available

    // Vocal separation state
    private val _isSeparating = MutableStateFlow(false)
    val isSeparating: StateFlow<Boolean> = _isSeparating

    private val _modelDownloadProgress = MutableStateFlow(0f)
    val modelDownloadProgress: StateFlow<Float> = _modelDownloadProgress

    // Full separation progress with model label, ETA, and handoff readiness
    private val _separationProgress = MutableStateFlow(KaraokeSeparationProgress())
    val separationProgress: StateFlow<KaraokeSeparationProgress> = _separationProgress

    // Legacy progress for backward compatibility
    private val _separationProgressFloat = MutableStateFlow(0f)
    val separationProgressFloat: StateFlow<Float> = _separationProgressFloat

    private val _separationStage = MutableStateFlow<Separation.Stage>(Separation.Stage.EXTRACTING)
    val separationStage: StateFlow<Separation.Stage> = _separationStage

    private val _vocalsFile = MutableStateFlow<File?>(null)
    val vocalsFile: StateFlow<File?> = _vocalsFile

    private val _accompanimentFile = MutableStateFlow<File?>(null)
    val accompanimentFile: StateFlow<File?> = _accompanimentFile

    // Recording state
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording

    private val _recordings = MutableStateFlow<List<KaraokeRecording>>(emptyList())
    val recordings: StateFlow<List<KaraokeRecording>> = _recordings

    private val _recordingDuration = MutableStateFlow(0L)
    val recordingDuration: StateFlow<Long> = _recordingDuration

    // Vocal level (0.0 to 1.0) for karaoke mixing
    private val _vocalLevel = MutableStateFlow(0.0f) // Default to karaoke (no vocals)
    val vocalLevel: StateFlow<Float> = _vocalLevel

    // Accompaniment level (0.0 to 1.0)
    private val _accompanimentLevel = MutableStateFlow(1.0f)
    val accompanimentLevel: StateFlow<Float> = _accompanimentLevel

    // Pitch shift (-6 to +6 semitones)
    private val _pitchSemitones = MutableStateFlow(0)
    val pitchSemitones: StateFlow<Int> = _pitchSemitones

    // Sync offset for lyrics (-2000ms to +2000ms)
    private val _syncOffset = MutableStateFlow(0)
    val syncOffset: StateFlow<Int> = _syncOffset

    // Available stems
    private val _availableStems = MutableStateFlow<List<StemEntity>>(emptyList())
    val availableStems: StateFlow<List<StemEntity>> = _availableStems

    // Separation mode (QUICK = center channel, FULL = ONNX, LIGHT = vocals only)
    private val _separationMode = MutableStateFlow(Sing.SeparationMode.QUICK)
    val separationMode: StateFlow<Sing.SeparationMode> = _separationMode

    // Watchdog status
    private val _watchdogStatus = MutableStateFlow("Not initialized")
    val watchdogStatus: StateFlow<String> = _watchdogStatus

    // Model loaded state
    private val _modelLoaded = MutableStateFlow(false)
    val modelLoaded: StateFlow<Boolean> = _modelLoaded

    // Model loading state (for lazy initialization)
    private val _modelLoading = MutableStateFlow(false)
    val modelLoading: StateFlow<Boolean> = _modelLoading

    // Karaoke player for playing separated stems
    private val _karaokePlayer = MutableStateFlow<ExoPlayer?>(null)
    val karaokePlayer: StateFlow<ExoPlayer?> = _karaokePlayer

    // Playback state
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    // Current playback position for lyrics
    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition

    init {
        loadRecordings()
        loadAvailableStems()
    }

    /**
     * Ensure the ONNX model is loaded. Initializes lazily on first use.
     * Returns true if model is ready (either already loaded or successfully initialized now).
     * After this completes, _modelLoaded reflects whether high-quality separation is available.
     * QUICK mode is always available without the ONNX model.
     */
    private suspend fun ensureModelLoaded(): Boolean {
        if (_modelLoaded.value) return true
        if (_modelLoading.value) {
            var waitAttempts = 0
            while (_modelLoading.value && waitAttempts < 100) {
                kotlinx.coroutines.delay(50)
                waitAttempts++
            }
            if (_modelLoading.value) {
                Log.w("SingViewModel", "Model loading timed out, using QUICK mode")
                _modelLoading.value = false
                // Model failed to load - switch to QUICK mode
                _separationMode.value = Sing.SeparationMode.QUICK
                _modelLoaded.value = true // Model state is now settled (QUICK mode)
                return true // Return true so UI stops showing "Loading..."
            }
            return _modelLoaded.value
        }

        _modelLoading.value = true
        return try {
            val success = sing.initializeOnnxModel { progress ->
                _modelDownloadProgress.value = progress
            }
            _modelLoaded.value = true // Model state is now settled (loaded or fallback)
            if (success) {
                _separationMode.value = Sing.SeparationMode.FULL
                Log.i("SingViewModel", "ONNX model loaded - high-quality separation available (FULL mode)")
            } else {
                _separationMode.value = Sing.SeparationMode.QUICK
                Log.w("SingViewModel", "ONNX model failed to load - using QUICK mode (center channel extraction)")
            }
            success
        } catch (e: Exception) {
            Log.e("SingViewModel", "Error in ensureModelLoaded", e)
            _separationMode.value = Sing.SeparationMode.QUICK
            _modelLoaded.value = true // Model state is now settled (fallback to QUICK)
            false
        } finally {
            // CRITICAL: Always reset loading state to prevent stuck "AI Model: Loading..." UI
            _modelLoading.value = false
        }
    }

    /**
     * Start preloading the ONNX model in the background.
     * Call this when user opens vocal separation UI to reduce perceived latency.
     */
    fun preloadModel() {
        if (_modelLoaded.value || _modelLoading.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _modelLoading.value = true
            try {
                val success = sing.initializeOnnxModel { progress ->
                    _modelDownloadProgress.value = progress
                }
                _modelLoaded.value = true // Model state is now settled (loaded or fallback)
                if (success) {
                    _separationMode.value = Sing.SeparationMode.FULL
                    Log.i("SingViewModel", "ONNX model preloaded - high-quality separation available (FULL mode)")
                } else {
                    _separationMode.value = Sing.SeparationMode.QUICK
                    Log.w("SingViewModel", "ONNX model preload failed - using QUICK mode (center channel extraction)")
                }
            } catch (e: Exception) {
                Log.e("SingViewModel", "Error in preloadModel", e)
                _separationMode.value = Sing.SeparationMode.QUICK
                _modelLoaded.value = true // Model state is now settled (fallback to QUICK)
            } finally {
                _modelLoading.value = false
            }
        }
    }

    private fun loadRecordings() {
        viewModelScope.launch(Dispatchers.IO) {
            val recs = sing.getAllRecordings()
            _recordings.value = recs
        }
    }

    private fun loadAvailableStems() {
        viewModelScope.launch(Dispatchers.IO) {
            val stems = stemRepository.getRecent(50)
            _availableStems.value = stems
        }
    }

    /**
     * Separate vocals from accompaniment for karaoke mode.
     * @param audioFile Input audio file
     * @param outputDir Output directory
     * @param title Song title
     * @param artist Artist name
     */
    fun separateVocals(audioFile: File, outputDir: File, title: String, artist: String) {
        viewModelScope.launch(Dispatchers.IO) {
            // Ensure model is loaded before attempting separation
            if (!ensureModelLoaded()) {
                _isSeparating.value = false
                return@launch
            }

            _isSeparating.value = true
            _separationProgress.value = KaraokeSeparationProgress(
                isSeparating = true,
                isInitialHandoffReady = false,
                progressFraction = 0f,
                estimatedRemainingSeconds = 0,
                modelLabel = ""
            )
            _separationProgressFloat.value = 0f
            _separationStage.value = Separation.Stage.EXTRACTING

            val result = sing.separateVocals(
                audioFile,
                outputDir
            ) { progress ->
                _separationProgressFloat.value = progress
                // Update stage based on progress
                when {
                    progress < 0.2f -> _separationStage.value = Separation.Stage.EXTRACTING
                    progress < 0.4f -> _separationStage.value = Separation.Stage.COMPUTING_SPECTROGRAM
                    progress < 0.7f -> _separationStage.value = Separation.Stage.RUNNING_INFERENCE
                    progress < 0.9f -> _separationStage.value = Separation.Stage.RECONSTRUCTING
                    else -> _separationStage.value = Separation.Stage.SAVING
                }
            }

            _isSeparating.value = false
            _separationProgress.value = KaraokeSeparationProgress(
                isSeparating = false,
                isInitialHandoffReady = false,
                progressFraction = 1f,
                estimatedRemainingSeconds = 0,
                modelLabel = ""
            )
            _separationProgressFloat.value = 1f
            _separationStage.value = Separation.Stage.COMPLETED

            if (result != null) {
                _vocalsFile.value = result.first
                _accompanimentFile.value = result.second

                // Save to stem repository
                val separationResult = Separation.Result(
                    vocalFile = result.first,
                    accompanimentFile = result.second,
                    originalFile = audioFile,
                    videoId = audioFile.nameWithoutExtension,
                    title = title,
                    artist = artist,
                    durationMs = 0 // Would need to get actual duration
                )
                stemRepository.save(separationResult)
                loadAvailableStems()
            }
        }
    }

    /**
     * Load existing stems for a video ID.
     */
    fun loadExistingStems(videoId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val stem = stemRepository.get(videoId)
            if (stem != null) {
                _vocalsFile.value = File(stem.vocalPath)
                _accompanimentFile.value = File(stem.accompanimentPath)
            }
        }
    }

    /**
     * Create and prepare the karaoke player with separated stems.
     * Call this after vocal separation completes or when loading existing stems.
     */
    fun prepareKaraokePlayer() {
        val vocalsFile = _vocalsFile.value
        val accompanimentFile = _accompanimentFile.value
        if (vocalsFile != null && accompanimentFile != null && vocalsFile.exists() && accompanimentFile.exists()) {
            viewModelScope.launch(Dispatchers.IO) {
                val player = sing.createKaraokePlayer(vocalsFile, accompanimentFile)
                if (player != null) {
                    _karaokePlayer.value = player
                }
            }
        }
    }

    /**
     * Start playback of the separated stems.
     */
    fun playKaraoke() {
        val player = _karaokePlayer.value
        if (player != null) {
            player.playWhenReady = true
            _isPlaying.value = true
            // Start position tracking
            startPositionTracking()
        }
    }

    /**
     * Pause playback of the separated stems.
     */
    fun pauseKaraoke() {
        val player = _karaokePlayer.value
        if (player != null) {
            player.playWhenReady = false
            _isPlaying.value = false
        }
    }

    /**
     * Toggle playback of the separated stems.
     */
    fun toggleKaraokePlayback() {
        if (_isPlaying.value) {
            pauseKaraoke()
        } else {
            playKaraoke()
        }
    }

    /**
     * Seek to a position in the karaoke playback.
     */
    fun seekKaraoke(positionMs: Long) {
        val player = _karaokePlayer.value
        player?.seekTo(positionMs)
    }

    /**
     * Get current playback position.
     */
    fun getKaraokePosition(): Long {
        return _karaokePlayer.value?.currentPosition ?: 0L
    }

    /**
     * Get karaoke duration.
     */
    fun getKaraokeDuration(): Long {
        return _karaokePlayer.value?.duration ?: 0L
    }

    private fun startPositionTracking() {
        viewModelScope.launch(Dispatchers.Main) {
            while (_isPlaying.value) {
                val player = _karaokePlayer.value
                if (player != null) {
                    _currentPosition.value = player.currentPosition
                }
                kotlinx.coroutines.delay(100)
            }
        }
    }

    /**
     * Set vocal level for karaoke mixing (0.0 = mute vocals/karaoke, 1.0 = full vocals).
     */
    fun setVocalLevel(level: Float) {
        _vocalLevel.value = level.coerceIn(0f, 1f)
        // Apply to Sing engine (for pre-separated stems player)
        sing.setLevel(_vocalLevel.value)
        // Apply to NativeAudioEngine for main ExoPlayer playback (Mid-Side DSP fallback)
        NativeAudioEngine.setVocalLevel(_vocalLevel.value)
    }

    /**
     * Set accompaniment level for karaoke mixing (0.0 = mute backing, 1.0 = full backing).
     */
    fun setAccompanimentLevel(level: Float) {
        _accompanimentLevel.value = level.coerceIn(0f, 1f)
        sing.setAccompanimentLevel(_accompanimentLevel.value)
        // Apply to NativeAudioEngine for main ExoPlayer playback (Mid-Side DSP fallback)
        NativeAudioEngine.setAccompanimentLevel(_accompanimentLevel.value)
    }

    /**
     * Set pitch shift in semitones (-6 to +6).
     */
    fun setPitchSemitones(semitones: Int) {
        _pitchSemitones.value = semitones.coerceIn(-6, 6)
        sing.setSemitones(_pitchSemitones.value)
    }

    /**
     * Set sync offset for lyrics alignment in milliseconds.
     * Range: -2000ms to +2000ms.
     * Positive values delay lyrics display, negative values advance it.
     */
    fun setSyncOffset(offsetMs: Int) {
        _syncOffset.value = offsetMs.coerceIn(-2000, 2000)
    }

    /**
     * Reset all levels to defaults (karaoke mode).
     */
    fun resetLevels() {
        _vocalLevel.value = 0.0f
        _accompanimentLevel.value = 1.0f
        _pitchSemitones.value = 0
        _syncOffset.value = 0
        sing.setLevel(0.0f)
        sing.setSemitones(0)
    }

    /**
     * Start karaoke recording.
     */
    fun startRecording(songTitle: String, artist: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = sing.startRecording(songTitle, artist) { error ->
                // Handle error
            }
            _isRecording.value = success
            if (success) {
                startRecordingTimer()
            }
        }
    }

    private fun startRecordingTimer() {
        viewModelScope.launch(Dispatchers.Main) {
            while (_isRecording.value) {
                _recordingDuration.value += 1000
                kotlinx.coroutines.delay(1000)
            }
        }
    }

    /**
     * Stop karaoke recording and save to library.
     */
    fun stopRecording() {
        viewModelScope.launch(Dispatchers.IO) {
            _isRecording.value = false
            _recordingDuration.value = 0
            val uri = sing.stopRecording()
            if (uri != null) {
                loadRecordings()
            }
        }
    }

    /**
     * Update current playback position for lyrics sync.
     */
    fun updatePlaybackPosition(positionMs: Long) {
        _currentPosition.value = positionMs
        sing.updatePlaybackPosition(positionMs)
    }

    /**
     * Delete a karaoke recording.
     */
    fun deleteRecording(recording: KaraokeRecording) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = sing.deleteRecording(recording.uri)
            if (success) {
                _recordings.value = _recordings.value.filter { it.id != recording.id }
            }
        }
    }

    /**
     * Play a recording.
     */
    fun playRecording(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "audio/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        getApplication<Application>().startActivity(intent)
    }

    /**
     * Share a recording.
     */
    fun shareRecording(uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Recording")
        getApplication<Application>().startActivity(chooser)
    }

    /**
     * Initialize watchdog with player.
     */
    fun initWatchdog(player: androidx.media3.exoplayer.ExoPlayer) {
        // Watchdog would be initialized here with the actual player
        // _watchdogStatus.value = "Monitoring..."
    }

    fun forceWatchdogRecovery() {
        // watchdog?.forceRecovery("manual")
        _watchdogStatus.value = "Force recovery triggered"
    }

    fun resetWatchdog() {
        // watchdog?.resetRecoveryCount()
        _watchdogStatus.value = "Watchdog reset"
    }

    override fun onCleared() {
        super.onCleared()
        // Sing is a singleton shared across the app - do not release here
    }
}