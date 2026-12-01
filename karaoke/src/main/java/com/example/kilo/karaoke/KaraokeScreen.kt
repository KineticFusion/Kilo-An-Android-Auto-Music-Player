package com.example.kilo.karaoke

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardVoice
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import java.io.File
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sqrt
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KaraokeScreen(
    onBackPress: () -> Unit,
    currentSong: KaraokeSong? = null,
    viewModel: KaraokeViewModel = viewModel()
) {
    val isSeparating by viewModel.isSeparating.collectAsStateWithLifecycle()
    val separationProgress by viewModel.separationProgress.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val recordingDuration by viewModel.recordingDuration.collectAsStateWithLifecycle()
    val vocalLevel by viewModel.vocalLevel.collectAsStateWithLifecycle()
    val accompanimentLevel by viewModel.accompanimentLevel.collectAsStateWithLifecycle()

    var showSettings by remember { mutableStateOf(false) }
    var showRecordings by remember { mutableStateOf(false) }
    var showVocalSeparation by remember { mutableStateOf(false) }

    // Capture context for use in callbacks
    val context = LocalContext.current

    // Main content
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Karaoke", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = { IconButton(onClick = onBackPress) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") } },
                    actions = {
                        if (currentSong != null) {
                            IconButton(onClick = { showVocalSeparation = true }) {
                                Icon(Icons.Filled.KeyboardVoice, contentDescription = "Vocal Separation")
                            }
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings")
                        }
                        IconButton(onClick = { showRecordings = true }) {
                            Icon(Icons.Filled.MusicNote, contentDescription = "My Recordings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    // Dialogs - must be inside composition tree
                    if (showVocalSeparation && currentSong != null) {
                        VocalSeparationDialog(
                            onDismiss = { showVocalSeparation = false },
                            isSeparating = isSeparating,
                            progress = separationProgress,
                            onSeparate = {
                                if (currentSong.audioFile != null) {
                                    val outputDir = context.cacheDir
                                    viewModel.separateVocals(currentSong.audioFile!!, outputDir)
                                }
                            }
                        )
                    }

                    if (showSettings) {
                        KaraokeSettingsDialog(
                            onDismiss = { showSettings = false },
                            vocalLevel = vocalLevel,
                            accompanimentLevel = accompanimentLevel,
                            onVocalLevelChange = { viewModel.setVocalLevel(it) },
                            onAccompanimentLevelChange = { viewModel.setAccompanimentLevel(it) }
                        )
                    }

                    if (showRecordings) {
                        KaraokeRecordingsDialog(
                            onDismiss = { showRecordings = false },
                            recordings = recordings,
                            onPlay = { recording -> viewModel.playRecording(recording.uri) },
                            onDelete = { recording -> viewModel.deleteRecording(recording) },
                            onShare = { recording -> viewModel.shareRecording(recording.uri) }
                        )
                    }

                    // Background visualizer
                    // Background visualizer
                    KaraokeVisualizer(
                        modifier = Modifier.fillMaxSize(),
                        vocalLevel = vocalLevel,
                        isRecording = isRecording
                    )

                    // Current song info
                    currentSong?.let { song ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(song.title, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                            Text(song.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (song.lyrics != null && song.lyrics!!.isNotEmpty()) {
                                KaraokeLyricsDisplay(
                                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                                    lyrics = song.lyrics!!
                                )
                            }
                        }
                    }

                    // Controls at bottom
                    KaraokeControls(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp),
                        isRecording = isRecording,
                        recordingDuration = recordingDuration,
                        vocalLevel = vocalLevel,
                        accompanimentLevel = accompanimentLevel,
                        onVocalLevelChange = { viewModel.setVocalLevel(it) },
                        onAccompanimentLevelChange = { viewModel.setAccompanimentLevel(it) },
                        onRecordToggle = {
                            if (isRecording) {
                                viewModel.stopRecording()
                            } else if (currentSong != null) {
                                viewModel.startRecording(currentSong.title, currentSong.artist)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun KaraokeVisualizer(
    modifier: Modifier,
    vocalLevel: Float,
    isRecording: Boolean
) {
    // Capture colors in Composable context
    val primary = MaterialTheme.colorScheme.primary
    val red = Color.Red
    val density = LocalDensity.current
    val dp12 = with(density) { 12.dp.toPx() }
    val dp40 = with(density) { 40.dp.toPx() }

    Canvas(
        modifier = modifier.background(Color.Black),
        onDraw = {
            val width = size.width
            val height = size.height
            val centerX = width / 2
            val centerY = height / 2

            // Draw animated rings that respond to vocal level
            val time = (System.currentTimeMillis() % 10000) / 10000.0
            val ringCount = 5

            for (i in 0 until ringCount) {
                val baseRadius = (min(width, height) * 0.15f) + (i * min(width, height) * 0.08f)
                val phase = (time + i * 0.2) * 2 * PI
                val amplitude = (0.1f + 0.3f * vocalLevel) * (1.0f - i * 0.15f)
                val radius = baseRadius + amplitude * min(width, height) * 0.1f * sin(phase).toFloat()

                val color = primary.copy(alpha = 0.3f - i * 0.05f)

                // Draw circle using drawCircle (compatible with Compose 1.10.x)
                drawCircle(
                    color = color,
                    center = Offset(centerX, centerY),
                    radius = radius,
                    style = Fill
                )
            }

            // Recording indicator
            if (isRecording) {
                val pulse = (sin(time * 10 * PI) * 0.5 + 0.5)
                val alpha = (0.5f + pulse * 0.5f).toFloat()
                drawCircle(
                    color = red.copy(alpha = alpha),
                    center = Offset(width - dp40, dp40),
                    radius = dp12,
                    style = Fill
                )
            }
        }
    )
}

@Composable
fun KaraokeLyricsDisplay(
    modifier: Modifier,
    lyrics: List<LyricLine>
) {
    Box(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Show a few lines of lyrics
            val visibleLines = lyrics.take(5)
            visibleLines.forEach { line ->
                Text(
                    text = line.text,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 4.dp).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun KaraokeControls(
    modifier: Modifier,
    isRecording: Boolean,
    recordingDuration: Long,
    vocalLevel: Float,
    accompanimentLevel: Float,
    onVocalLevelChange: (Float) -> Unit,
    onAccompanimentLevelChange: (Float) -> Unit,
    onRecordToggle: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Vocal Level Slider
        VSliderRow(
            label = "Vocal Level",
            value = vocalLevel,
            min = 0f,
            max = 1f,
            step = 0.05f,
            unit = "",
            valueFormat = { "${(it * 100).toInt()}%" },
            onValueChange = onVocalLevelChange
        )

        // Accompaniment Level Slider
        VSliderRow(
            label = "Backing Track",
            value = accompanimentLevel,
            min = 0f,
            max = 1f,
            step = 0.05f,
            unit = "",
            valueFormat = { "${(it * 100).toInt()}%" },
            onValueChange = onAccompanimentLevelChange
        )

        // Main Controls
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Record Button
            Button(
                onClick = onRecordToggle,
                modifier = Modifier.size(72.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRecording) Color.Red else MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(36.dp)
            ) {
                Icon(if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = if (isRecording) "Stop Recording" else "Start Recording")
            }

            // Play/Pause placeholder
            Button(
                onClick = { },
                modifier = Modifier.size(88.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(44.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play Karaoke")
            }

            // Settings
            Button(
                onClick = { },
                modifier = Modifier.size(72.dp),
                colors = ButtonDefaults.outlinedButtonColors(),
                shape = RoundedCornerShape(36.dp)
            ) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
        }

        // Recording Timer
        if (isRecording) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                val minutes = recordingDuration / 60000
                val seconds = (recordingDuration % 60000) / 1000
                Text("Recording... ${String.format("%d:%02d", minutes, seconds)}", color = Color.Red, style = MaterialTheme.typography.labelMedium)
                LinearProgressIndicator(progress = 0.5f, color = Color.Red) // Indeterminate
            }
        }
    }
}

@Composable
fun VSliderRow(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    unit: String,
    valueFormat: (Float) -> String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(valueFormat(value), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            modifier = Modifier.fillMaxWidth(),
            value = value,
            onValueChange = onValueChange,
            valueRange = min..max,
            steps = ((max - min) / step).toInt()
        )
    }
}

@Composable
fun VocalSeparationDialog(
    onDismiss: () -> Unit,
    isSeparating: Boolean,
    progress: Float,
    onSeparate: () -> Unit
) {
    val dismissText = if (isSeparating) "Cancel" else "Close"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vocal Separation (Spleeter)") },
        text = {
            Column(modifier = Modifier.padding(16.dp)) {
                if (isSeparating) {
                    Text("Separating vocals from accompaniment...", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(16.dp))
                    LinearProgressIndicator(progress = progress, color = MaterialTheme.colorScheme.primary)
                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                } else {
                    Text("Extract vocals using AI-powered Spleeter 2-stems model. This creates a karaoke version by removing vocals from the original track.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            if (!isSeparating) {
                Button(onClick = { onSeparate(); onDismiss() }) { Text("Separate") }
            }
        },
        dismissButton = { Button(onClick = onDismiss) { Text(dismissText) } }
    )
}

@Composable
fun KaraokeSettingsDialog(
    onDismiss: () -> Unit,
    vocalLevel: Float,
    accompanimentLevel: Float,
    onVocalLevelChange: (Float) -> Unit,
    onAccompanimentLevelChange: (Float) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Karaoke Settings") },
        text = {
            Column(modifier = Modifier.padding(16.dp)) {
                VSliderRow("Vocal Level", vocalLevel, 0f, 1f, 0.05f, "", { "${(it * 100).toInt()}%" }, onVocalLevelChange)
                Spacer(modifier = Modifier.height(16.dp))
                VSliderRow("Backing Track", accompanimentLevel, 0f, 1f, 0.05f, "", { "${(it * 100).toInt()}%" }, onAccompanimentLevelChange)
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}