package com.example.kilo.karaoke

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import com.example.kilo.playback.NativeAudioEngine

class KaraokeViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        class Factory(private val application: Application) : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return KaraokeViewModel(application) as T
            }
        }
    }

    private val vocalSeparator = VocalSeparator(application)
    private val karaokeRecorder = KaraokeRecorder(application)

    // Vocal separation state
    private val _isSeparating = MutableStateFlow(false)
    val isSeparating: StateFlow<Boolean> = _isSeparating

    private val _separationProgress = MutableStateFlow(0f)
    val separationProgress: StateFlow<Float> = _separationProgress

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
    private val _vocalLevel = MutableStateFlow(1.0f)
    val vocalLevel: StateFlow<Float> = _vocalLevel

    // Accompaniment level (0.0 to 1.0)
    private val _accompanimentLevel = MutableStateFlow(1.0f)
    val accompanimentLevel: StateFlow<Float> = _accompanimentLevel

    init {
        initializeVocalSeparator()
        loadRecordings()
    }

    private fun initializeVocalSeparator() {
        viewModelScope.launch(Dispatchers.IO) {
            val success = vocalSeparator.initialize()
            if (!success) {
                // Fallback: use platform audio effects if ONNX fails
            }
        }
    }

    private fun loadRecordings() {
        viewModelScope.launch(Dispatchers.IO) {
            val recs = karaokeRecorder.getAllRecordings()
            _recordings.value = recs
        }
    }

    /**
     * Separate vocals from accompaniment for karaoke mode.
     * @param audioFile Input audio file
     * @param outputDir Output directory
     */
    fun separateVocals(audioFile: File, outputDir: File) {
        viewModelScope.launch(Dispatchers.IO) {
            _isSeparating.value = true
            _separationProgress.value = 0f

            val result = vocalSeparator.separateVocals(
                audioFile,
                outputDir
            ) { progress ->
                _separationProgress.value = progress
            }

            _isSeparating.value = false
            if (result != null) {
                _vocalsFile.value = result.first
                _accompanimentFile.value = result.second
            }
        }
    }

    /**
     * Set vocal level for karaoke mixing (0.0 = mute vocals, 1.0 = full vocals).
     */
    fun setVocalLevel(level: Float) {
        _vocalLevel.value = level.coerceIn(0f, 1f)
        // Apply to NativeAudioEngine for main playback path (Mid-Side DSP fallback)
        NativeAudioEngine.setVocalLevel(_vocalLevel.value)
    }

    /**
     * Set accompaniment level for karaoke mixing (0.0 = mute backing, 1.0 = full backing).
     */
    fun setAccompanimentLevel(level: Float) {
        _accompanimentLevel.value = level.coerceIn(0f, 1f)
    }

    /**
     * Start karaoke recording.
     */
    fun startRecording(songTitle: String, artist: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = karaokeRecorder.startRecording(songTitle, artist) { error ->
                // Handle error
            }
            _isRecording.value = success
            if (success) {
                // Start duration timer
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
            karaokeRecorder.stopRecording()
        }
    }

    /**
     * Delete a karaoke recording.
     */
    fun deleteRecording(recording: KaraokeRecording) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = karaokeRecorder.deleteRecording(recording.uri)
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

    override fun onCleared() {
        super.onCleared()
        vocalSeparator.release()
    }
}