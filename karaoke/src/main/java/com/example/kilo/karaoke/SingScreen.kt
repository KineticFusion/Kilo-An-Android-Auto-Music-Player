package com.example.kilo.karaoke

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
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
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.math.absoluteValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import com.example.kilo.karaoke.Sing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingScreen(
    onBackPress: () -> Unit,
    currentSong: KaraokeSong? = null,
    viewModel: SingViewModel = viewModel()
) {
    val isSeparating by viewModel.isSeparating.collectAsStateWithLifecycle()
    val separationProgress by viewModel.separationProgress.collectAsStateWithLifecycle()
    val separationProgressFloat by viewModel.separationProgressFloat.collectAsStateWithLifecycle()
    val modelDownloadProgress by viewModel.modelDownloadProgress.collectAsStateWithLifecycle()
    val separationStage by viewModel.separationStage.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val recordingDuration by viewModel.recordingDuration.collectAsStateWithLifecycle()
    val vocalLevel by viewModel.vocalLevel.collectAsStateWithLifecycle()
    val accompanimentLevel by viewModel.accompanimentLevel.collectAsStateWithLifecycle()
    val pitchSemitones by viewModel.pitchSemitones.collectAsStateWithLifecycle()
    val stems by viewModel.availableStems.collectAsStateWithLifecycle()
    val watchdogStatus by viewModel.watchdogStatus.collectAsStateWithLifecycle()
    val isModelLoaded by viewModel.modelLoaded.collectAsStateWithLifecycle()
    val isModelLoading by viewModel.modelLoading.collectAsStateWithLifecycle()
    val separationMode by viewModel.separationMode.collectAsStateWithLifecycle()

    // Sync offset for lyrics alignment
    val syncOffset by viewModel.syncOffset.collectAsStateWithLifecycle()

    // Karaoke player and playback state
    val karaokePlayer by viewModel.karaokePlayer.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    var karaokePosition by remember { mutableStateOf(0L) }
    var karaokeDuration by remember { mutableStateOf(0L) }

    var showSettings by remember { mutableStateOf(false) }
    var showRecordings by remember { mutableStateOf(false) }
    var showVocalSeparation by remember { mutableStateOf(false) }
    var showPitchControl by remember { mutableStateOf(false) }
    var showWatchdog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val view = LocalView.current

    // Vocal Separation Dialog - trigger model preload when dialog opens
    var preloadTriggered by remember { mutableStateOf(false) }
    if (showVocalSeparation && currentSong != null) {
        MaterialTheme {
            // Trigger model preload on first open
            if (!preloadTriggered && !isModelLoaded && !isModelLoading) {
                preloadTriggered = true
                viewModel.preloadModel()
            }
            VocalSeparationDialog(
                onDismiss = {
                    showVocalSeparation = false
                    preloadTriggered = false
                },
                isSeparating = isSeparating,
                stage = separationStage,
                progress = separationProgress.progressFraction,
                separationProgress = separationProgress,
                isModelLoading = isModelLoading,
                onSeparate = {
                    if (currentSong.audioFile != null) {
                        val outputDir = context.cacheDir
                        viewModel.separateVocals(currentSong.audioFile!!, outputDir, currentSong.title, currentSong.artist)
                    }
                },
                onUseExisting = {
                    viewModel.loadExistingStems(currentSong.videoId)
                    showVocalSeparation = false
                },
                hasExistingStems = stems.any { it.videoId == currentSong.videoId }
            )
        }
    }

    // Settings Dialog
    if (showSettings) {
        MaterialTheme {
            SingSettingsDialog(
                onDismiss = { showSettings = false },
                vocalLevel = vocalLevel,
                accompanimentLevel = accompanimentLevel,
                pitchSemitones = pitchSemitones,
                syncOffset = syncOffset,
                onVocalLevelChange = { viewModel.setVocalLevel(it) },
                onAccompanimentLevelChange = { viewModel.setAccompanimentLevel(it) },
                onPitchChange = { viewModel.setPitchSemitones(it) },
                onSyncOffsetChange = { viewModel.setSyncOffset(it) },
                onReset = { viewModel.resetLevels() }
            )
        }
    }

    // Recordings Dialog
    if (showRecordings) {
        MaterialTheme {
            KaraokeRecordingsDialog(
                onDismiss = { showRecordings = false },
                recordings = recordings,
                onPlay = { recording -> viewModel.playRecording(recording.uri) },
                onDelete = { recording -> viewModel.deleteRecording(recording) },
                onShare = { recording -> viewModel.shareRecording(recording.uri) }
            )
        }
    }

    // Pitch Control Dialog
    if (showPitchControl) {
        MaterialTheme {
            PitchControlDialog(
                onDismiss = { showPitchControl = false },
                semitones = pitchSemitones,
                onChange = { viewModel.setPitchSemitones(it) }
            )
        }
    }

    // Watchdog Status Dialog
    if (showWatchdog) {
        MaterialTheme {
            WatchdogDialog(
                onDismiss = { showWatchdog = false },
                status = watchdogStatus,
                onForceRecovery = { viewModel.forceWatchdogRecovery() },
                onReset = { viewModel.resetWatchdog() }
            )
        }
    }

    // Prepare karaoke player when stems are ready
    val vocalsFile by viewModel.vocalsFile.collectAsStateWithLifecycle()
    val accompanimentFile by viewModel.accompanimentFile.collectAsStateWithLifecycle()
    var playerPrepared by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(vocalsFile, accompanimentFile) {
        val vFile = vocalsFile
        val aFile = accompanimentFile
        if (vFile != null && aFile != null && vFile.exists() && aFile.exists() && !playerPrepared) {
            playerPrepared = true
            viewModel.prepareKaraokePlayer()
        }
    }

    // Update position tracking when playing
    var lastPosition by remember { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(isPlaying, karaokePlayer) {
        if (isPlaying && karaokePlayer != null) {
            // Position tracking is handled in ViewModel, but we can also update local state
            // for immediate UI feedback if needed
        }
    }

    // Update local position state from ViewModel
    val currentPlaybackPosition = viewModel.currentPosition.value
    if (currentPlaybackPosition != lastPosition) {
        lastPosition = currentPlaybackPosition
        karaokePosition = currentPlaybackPosition
    }
    karaokePlayer?.let { player ->
        karaokeDuration = player.duration.coerceAtLeast(0L)
    }

    // Main content: Obsidian canvas (#080A0F) with radial album art glow
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF080A0F)) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Radial Album Art Ambient Glow
                currentSong?.artworkUri?.let { coverUrl ->
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                            .blur(48.dp)
                            .graphicsLayer(alpha = 0.20f)
                    )
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Compact Top Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackPress) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }

                        AsyncImage(
                            model = currentSong?.artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )

                        Spacer(Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentSong?.title ?: "Sing Mode",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentSong?.artist ?: "Kilo Karaoke",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        // Frosted Status Pill
                        val statusText = when {
                            stems.any { it.videoId == currentSong?.videoId } || separationMode == Sing.SeparationMode.FULL -> "AI Stems Ready"
                            isModelLoading -> "Loading Model..."
                            isSeparating -> "Separating Stems..."
                            else -> "DSP Vocal Cut"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = statusText,
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Color.White)
                        }
                    }

                    if (isModelLoading || isSeparating) {
                        val progress: Float = if (isSeparating) separationProgress.progressFraction else modelDownloadProgress
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSeparating) "Separating Stems..." else "Loading AI Model...",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (progress > 0f) {
                                    Text(
                                        text = "${(progress * 100).toInt()}%",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (progress > 0f) {
                                LinearProgressIndicator(
                                    progress = { progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = Color.White.copy(alpha = 0.12f)
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = Color.White.copy(alpha = 0.12f)
                                )
                            }
                        }
                    }

                    // Centerpiece Synced Lyrics Stage / Visualizer Fallback
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        val lyricsList = currentSong?.lyrics
                        if (lyricsList != null && lyricsList.isNotEmpty()) {
                            SingLyricsDisplay(
                                modifier = Modifier.fillMaxSize(),
                                lyrics = lyricsList,
                                currentPosition = viewModel.currentPosition.value,
                                syncOffset = syncOffset
                            )
                        } else {
                            // Visualizer Fallback
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(160.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = currentSong?.artworkUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(140.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                        )
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        text = currentSong?.title ?: "No Song Loaded",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = currentSong?.artist ?: "",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 14.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Controls & GlassCard Mixer
                    SingControls(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        isRecording = isRecording,
                        recordingDuration = recordingDuration,
                        vocalLevel = vocalLevel,
                        accompanimentLevel = accompanimentLevel,
                        pitchSemitones = pitchSemitones,
                        isModelLoaded = isModelLoaded,
                        isPlaying = isPlaying,
                        karaokePosition = karaokePosition,
                        karaokeDuration = karaokeDuration,
                        isModelLoading = isModelLoading,
                        separationMode = separationMode,
                        onVocalLevelChange = { viewModel.setVocalLevel(it) },
                        onAccompanimentLevelChange = { viewModel.setAccompanimentLevel(it) },
                        onPitchChange = { viewModel.setPitchSemitones(it) },
                        onRecordToggle = {
                            if (isRecording) {
                                viewModel.stopRecording()
                            } else if (currentSong != null) {
                                viewModel.startRecording(currentSong.title, currentSong.artist)
                            }
                        },
                        onSettingsClick = { showSettings = true },
                        onPitchClick = { showPitchControl = true },
                        onPlayPauseClick = { viewModel.toggleKaraokePlayback() },
                        onSeek = { viewModel.seekKaraoke(it) }
                    )
                }
            }
        }
    }
}

// ========================================================================
// Supporting Composables
// ========================================================================

@Composable
fun SingVisualizer(
    modifier: Modifier,
    vocalLevel: Float,
    pitchSemitones: Int,
    isRecording: Boolean,
    isSeparating: Boolean
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val red = Color.Red
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val dp14 = with(density) { 14.dp.toPx() }
    val dp50 = with(density) { 50.dp.toPx() }
    val dp100 = with(density) { 100.dp.toPx() }
    val dp20 = with(density) { 20.dp.toPx() }
    val dp60 = with(density) { 60.dp.toPx() }
    val dp30 = with(density) { 30.dp.toPx() }

    Canvas(
        modifier = modifier.background(Color.Black),
        onDraw = {
            val width = size.width
            val height = size.height
            val centerX = width / 2
            val centerY = height / 2

            val time = (System.currentTimeMillis() % 20000) / 20000.0
            val ringCount = 6

            for (i in 0 until ringCount) {
                val baseRadius = (min(width, height) * 0.1f) + (i * min(width, height) * 0.07f)
                val phase = (time + i * 0.15) * 2 * PI
                val vocalAmp = (0.15f + 0.35f * vocalLevel) * (1.0f - i * 0.12f)
                val pitchAmp = if (pitchSemitones != 0) 0.1f * (pitchSemitones / 6.0f).absoluteValue else 0f
                val amplitude = vocalAmp + pitchAmp
                val radius = baseRadius + amplitude * min(width, height) * 0.12f * sin(phase).toFloat()

                val hue = ((time * 360 + i * 60) % 360).toFloat()
                val color = Color.hsv(hue, 0.7f, 0.9f, 0.25f - i * 0.035f)

                drawCircle(
                    color = color,
                    center = Offset(centerX, centerY),
                    radius = radius,
                    style = Fill
                )
            }

            // Recording indicator
            if (isRecording) {
                val pulse = (sin(time * 20 * PI) * 0.5 + 0.5)
                val alpha = (0.5f + pulse * 0.5f).toFloat()
                drawCircle(
                    color = red.copy(alpha = alpha),
                    center = Offset(width - dp50, dp50),
                    radius = dp14,
                    style = Fill
                )
                // Recording text
                drawText(
                    textMeasurer = textMeasurer,
                    text = "REC",
                    topLeft = Offset(width - dp100, dp50),
                    style = TextStyle(color = red.copy(alpha = alpha), fontSize = 12.sp)
                )
            }

            // Separating indicator
            if (isSeparating) {
                val pulse = (sin(time * 10 * PI) * 0.5 + 0.5)
                val alpha = (0.4f + pulse * 0.3f).toFloat()
                val sepRadius = dp20
                drawCircle(
                    color = secondary.copy(alpha = alpha),
                    center = Offset(centerX, centerY),
                    radius = sepRadius,
                    style = Fill
                )
                drawText(
                    textMeasurer = textMeasurer,
                    text = "AI Separating...",
                    topLeft = Offset(centerX - dp60, centerY + dp30),
                    style = TextStyle(color = secondary.copy(alpha = 0.9f), fontSize = 14.sp)
                )
            }
        }
    )
}

// ========================================================================
// Spectrum Gradient Colors (Prism-inspired for vocal separation progress)
// ========================================================================

/**
 * Spectrum gradient colors for vocal separation progress ring.
 * Matches Prism's 7-color gradient: red → orange → yellow → green → blue → violet → red
 */
private val SpectrumColors = listOf(
    Color(0xFFFF4D5E),  // Red
    Color(0xFFFF9F43),  // Orange
    Color(0xFFFFD84D),  // Yellow
    Color(0xFF3DDC97),  // Green
    Color(0xFF36B8FF),  // Blue
    Color(0xFF7C5CFF),  // Violet
    Color(0xFFFF4D5E)   // Red (end to complete the circle)
)

/**
 * Spectrum sweep gradient brush for the progress ring.
 */
private fun rememberSpectrumBrush(center: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset.Unspecified): Brush {
    return Brush.sweepGradient(SpectrumColors, center)
}

/**
 * Progress ring animation for vocal separation, inspired by Prism's SingControls.kt.
 * Uses PathMeasure to draw a segment of the ring proportional to progress.
 *
 * @param progress Float between 0f and 1f representing completion
 * @param modifier Modifier for sizing and positioning
 * @param strokeWidth Width of the ring stroke
 * @param size Diameter of the ring
 */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: androidx.compose.ui.unit.Dp = 2.dp,
    size: androidx.compose.ui.unit.Dp = 48.dp
) {
    if (progress <= 0f) return

    val brush = rememberSpectrumBrush()
    val displayProgress = progress.coerceIn(0.02f, 1f)

    androidx.compose.foundation.Canvas(
        modifier = modifier.size(size)
    ) {
        val strokeWidthPx = strokeWidth.toPx()
        val diameter = size.toPx() - strokeWidthPx
        val radius = diameter / 2f
        val center = androidx.compose.ui.geometry.Offset(size.toPx() / 2f, size.toPx() / 2f)

        // Create a full circle path
        val fullPath = androidx.compose.ui.graphics.Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
        }

        // Measure the path
        val pathMeasure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(fullPath, true) }

        // Extract the progress segment
        val progressPath = androidx.compose.ui.graphics.Path()
        pathMeasure.getSegment(0f, pathMeasure.length * displayProgress, progressPath, true)

        // Draw the progress segment with gradient
        drawPath(
            path = progressPath,
            brush = brush,
            style = Stroke(strokeWidthPx, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        )
    }
}

/**
 * Animated progress ring that smoothly interpolates between values.
 */
@Composable
fun AnimatedProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: androidx.compose.ui.unit.Dp = 2.dp,
    size: androidx.compose.ui.unit.Dp = 48.dp
) {
    val animatedValue by androidx.compose.animation.core.animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = androidx.compose.animation.core.tween(500),
        label = "ProgressRingAnimation"
    )

    ProgressRing(progress = animatedValue, modifier = modifier, strokeWidth = strokeWidth, size = size)
}

@Composable
fun SingLyricsDisplay(
    modifier: Modifier,
    lyrics: List<LyricLine>,
    currentPosition: Long,
    syncOffset: Int = 0
) {
    val density = LocalDensity.current
    Box(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Find current and next lines (apply syncOffset to position)
            val adjustedPosition = currentPosition + syncOffset
            var currentIndex = -1
            for (i in lyrics.indices) {
                if (lyrics[i].timeMs <= adjustedPosition) {
                    currentIndex = i
                } else break
            }

            // Show previous, current, and next lines
            val startIndex = maxOf(0, currentIndex - 1)
            val endIndex = min(lyrics.size - 1, currentIndex + 2)

            for (i in startIndex..endIndex) {
                val line = lyrics[i]
                val isCurrent = i == currentIndex
                val isPast = i < currentIndex
                val isFuture = i > currentIndex

                // Apple Music-style glow effect for current line
                val glowAlpha = if (isCurrent) 0.6f else 0f
                val primaryColor = MaterialTheme.colorScheme.primary

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = line.text,
                        fontSize = if (isCurrent) 24.sp else 18.sp,
                        color = when {
                            isCurrent -> primaryColor
                            isPast -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        },
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        // Add shadow/glow for current word
                        style = if (isCurrent) {
                            MaterialTheme.typography.bodyLarge.copy(
                                color = primaryColor,
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = primaryColor.copy(alpha = glowAlpha),
                                    offset = androidx.compose.ui.geometry.Offset.Zero,
                                    blurRadius = 8f
                                )
                            )
                        } else {
                            MaterialTheme.typography.bodyLarge
                        }
                    )

                    // Glow overlay effect (Apple Music style)
                    if (isCurrent) {
                        val canvasHeight = with(density) { 36.dp }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(canvasHeight)
                                .align(Alignment.Center)
                        ) {
                            // Subtle glow background
                            drawRect(
                                color = primaryColor.copy(alpha = 0.1f),
                                topLeft = androidx.compose.ui.geometry.Offset.Zero,
                                size = androidx.compose.ui.geometry.Size(size.width, size.height)
                            )
                        }
                    }
                }

                // Show words if available
                if (isCurrent && line.hasWords) {
                    WordLevelDisplay(words = line.words, currentPosition = adjustedPosition)
                }
            }
        }
    }
}

@Composable
fun WordLevelDisplay(
    words: List<LyricWord>,
    currentPosition: Long
) {
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val glowRadius = with(density) { 8.dp.toPx() }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        words.forEach { word ->
            val isActive = word.startMs <= currentPosition && currentPosition < word.endMs
            val isPast = word.endMs <= currentPosition

            Box(
                modifier = Modifier.padding(horizontal = 2.dp)
            ) {
                Text(
                    text = "${word.text} ",
                    fontSize = 20.sp,
                    color = when {
                        isActive -> primaryColor
                        isPast -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                    },
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    // Apple Music-style glow effect
                    style = if (isActive) {
                        MaterialTheme.typography.bodyLarge.copy(
                            color = primaryColor,
                            shadow = androidx.compose.ui.graphics.Shadow(
                                color = primaryColor.copy(alpha = 0.7f),
                                offset = androidx.compose.ui.geometry.Offset.Zero,
                                blurRadius = glowRadius
                            )
                        )
                    } else {
                        MaterialTheme.typography.bodyLarge
                    }
                )

                // Apple Music-style glowing underline for active word
                if (isActive) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .align(Alignment.BottomCenter)
                    ) {
                        val progress = ((currentPosition - word.startMs).toFloat() / (word.endMs - word.startMs).toFloat()).coerceIn(0f, 1f)
                        drawLine(
                            color = primaryColor.copy(alpha = 0.6f),
                            start = androidx.compose.ui.geometry.Offset.Zero,
                            end = androidx.compose.ui.geometry.Offset(size.width * progress, size.height),
                            strokeWidth = 3f,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StemStatusIndicator(
    modifier: Modifier,
    stem: StemEntity
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Stems Ready", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("${stem.title} - ${stem.artist}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                Text("Quality: ${stem.separationQuality} • ${formatDuration(stem.durationMs)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
fun SingControls(
    modifier: Modifier,
    isRecording: Boolean,
    recordingDuration: Long,
    vocalLevel: Float,
    accompanimentLevel: Float,
    pitchSemitones: Int,
    isModelLoaded: Boolean,
    isPlaying: Boolean,
    karaokePosition: Long,
    karaokeDuration: Long,
    isModelLoading: Boolean,
    separationMode: Sing.SeparationMode,
    onVocalLevelChange: (Float) -> Unit,
    onAccompanimentLevelChange: (Float) -> Unit,
    onPitchChange: (Int) -> Unit,
    onRecordToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    onPitchClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onSeek: (Long) -> Unit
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
            valueFormat = { "${(it * 100).toInt()}%" },
            onValueChange = onVocalLevelChange,
            icon = Icons.Filled.KeyboardVoice,
            description = if (vocalLevel == 0f) "Karaoke (no vocals)" else if (vocalLevel == 1f) "Original vocals" else "Mixed"
        )

        // Accompaniment Level Slider
        VSliderRow(
            label = "Backing Track",
            value = accompanimentLevel,
            min = 0f,
            max = 1f,
            step = 0.05f,
            valueFormat = { "${(it * 100).toInt()}%" },
            onValueChange = onAccompanimentLevelChange,
            icon = Icons.Filled.MusicNote,
            description = if (accompanimentLevel == 0f) "Muted" else "Full backing"
        )

        // Pitch Shift Row
        PitchShiftRow(
            semitones = pitchSemitones,
            onValueChange = onPitchChange,
            onClick = onPitchClick
        )

        // Playback Progress
        if (karaokeDuration > 0) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatDuration(karaokePosition), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatDuration(karaokeDuration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    modifier = Modifier.fillMaxWidth(),
                    value = if (karaokeDuration > 0) (karaokePosition.toFloat() / karaokeDuration.toFloat()).coerceIn(0f, 1f) else 0f,
                    onValueChange = { progress ->
                        val targetPos = (progress * karaokeDuration.toFloat()).toLong()
                        onSeek(targetPos)
                    },
                    valueRange = 0f..1f
                )
            }
        }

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

            // Play/Pause - controls karaoke player
            Button(
                onClick = onPlayPauseClick,
                modifier = Modifier.size(88.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(44.dp)
            ) {
                Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (isPlaying) "Pause Karaoke" else "Play Karaoke")
            }

            // Settings
            Button(
                onClick = onSettingsClick,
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
                LinearProgressIndicator(progress = 0.5f, color = Color.Red)
            }
        }

        // Model status - show mode feedback
        when {
            isModelLoading -> Text("DSP Vocal Removal Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            separationMode == Sing.SeparationMode.FULL -> Text("AI Stems Ready (FULL mode)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            separationMode == Sing.SeparationMode.LIGHT -> Text("AI Stems Ready (LIGHT mode)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            separationMode == Sing.SeparationMode.QUICK -> Text("DSP Vocal Removal Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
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
    valueFormat: (Float) -> String,
    onValueChange: (Float) -> Unit,
    icon: ImageVector,
    description: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
            Text(valueFormat(value), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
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
fun PitchShiftRow(
    semitones: Int,
    onValueChange: (Int) -> Unit,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Pitch Shift", style = MaterialTheme.typography.labelLarge)
            }
            Text(
                if (semitones > 0) "+$semitones" else semitones.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Text(
            "Range: -6 to +6 semitones • Tap for precise control",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
        Slider(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            value = (semitones + 6).toFloat(),
            onValueChange = { onValueChange(it.toInt() - 6) },
            valueRange = 0f..12f,
            steps = 12
        )
    }
}

@Composable
fun SyncOffsetSlider(
    value: Int,
    onValueChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Sync Offset", style = MaterialTheme.typography.labelLarge)
            }
            Text(
                "${if (value >= 0) "+$value" else value}ms",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Text(
            "Range: -2000ms to +2000ms • Positive = delay lyrics, Negative = advance lyrics",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
        Slider(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            value = (value + 2000).toFloat(),
            onValueChange = { onValueChange(it.toInt() - 2000) },
            valueRange = 0f..4000f,
            steps = 3999
        )
    }
}

@Composable
fun VocalSeparationDialog(
    onDismiss: () -> Unit,
    isSeparating: Boolean,
    stage: Separation.Stage,
    progress: Float,
    separationProgress: KaraokeSeparationProgress,
    onSeparate: () -> Unit,
    onUseExisting: () -> Unit,
    hasExistingStems: Boolean,
    isModelLoading: Boolean = false
) {
    val dismissText = if (isSeparating) "Cancel" else "Close"
    val isLoading = isModelLoading && !isSeparating
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            if (!isSeparating && !isLoading) {
                Button(onClick = { onSeparate(); onDismiss() }) { Text("Separate") }
            }
        },
        dismissButton = { Button(onClick = onDismiss) { Text(dismissText) } },
        title = { Text("Vocal Separation (Spleeter 2-Stems)") },
        text = {
            Column(modifier = Modifier.padding(16.dp)) {
                if (isSeparating) {
                    Text("Separating vocals from accompaniment...", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))

                    // Show model label and ETA if available
                    if (separationProgress.modelLabel.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                separationProgress.modelLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (separationProgress.estimatedRemainingSeconds > 0) {
                                Text(
                                    "~${separationProgress.estimatedRemainingSeconds}s remaining",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    Text(
                        stage.toString().replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Progress Ring
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .align(Alignment.CenterHorizontally)
                    ) {
                        AnimatedProgressRing(
                            progress = separationProgress.progressFraction,
                            modifier = Modifier.align(Alignment.Center),
                            size = 80.dp,
                            strokeWidth = 4.dp
                        )
                        // Center text showing percentage
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "${(separationProgress.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (separationProgress.isInitialHandoffReady) {
                                Text(
                                    "Ready for playback",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        "${(separationProgress.progressFraction * 100).toInt()}% complete",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                } else if (isLoading) {
                    Text("Loading AI model...", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(16.dp))
                    LinearProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text("This may take a moment on first use", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                } else {
                    Text("Extract vocals using AI-powered Spleeter 2-stems model. This creates a karaoke version by removing vocals from the original track.", style = MaterialTheme.typography.bodyMedium)
                    if (hasExistingStems) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onUseExisting(); onDismiss() }) { Text("Use Existing") }
                            Button(onClick = onDismiss) { Text(dismissText) }
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun SingSettingsDialog(
    onDismiss: () -> Unit,
    vocalLevel: Float,
    accompanimentLevel: Float,
    pitchSemitones: Int,
    syncOffset: Int,
    onVocalLevelChange: (Float) -> Unit,
    onAccompanimentLevelChange: (Float) -> Unit,
    onPitchChange: (Int) -> Unit,
    onSyncOffsetChange: (Int) -> Unit,
    onReset: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sing Mode Settings") },
        text = {
            Column(modifier = Modifier.padding(16.dp)) {
                VSliderRow("Vocal Level", vocalLevel, 0f, 1f, 0.05f, { "${(it * 100).toInt()}%" }, onVocalLevelChange, Icons.Filled.KeyboardVoice, "")
                Spacer(modifier = Modifier.height(16.dp))
                VSliderRow("Backing Track", accompanimentLevel, 0f, 1f, 0.05f, { "${(it * 100).toInt()}%" }, onAccompanimentLevelChange, Icons.Filled.MusicNote, "")
                Spacer(modifier = Modifier.height(16.dp))
                PitchShiftRow(semitones = pitchSemitones, onValueChange = onPitchChange, onClick = {})
                Spacer(modifier = Modifier.height(16.dp))
                SyncOffsetSlider(
                    value = syncOffset,
                    onValueChange = onSyncOffsetChange
                )
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } },
        dismissButton = { Button(onClick = { onReset(); onDismiss() }) { Text("Reset to Defaults") } }
    )
}

@Composable
fun PitchControlDialog(
    onDismiss: () -> Unit,
    semitones: Int,
    onChange: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pitch Control") },
        text = {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Adjust the pitch of the backing track without changing tempo.", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { onChange(-6) }, modifier = Modifier.weight(1f)) { Text("-6") }
                    Button(onClick = { onChange(-3) }, modifier = Modifier.weight(1f)) { Text("-3") }
                    Button(onClick = { onChange(0) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) { Text("0") }
                    Button(onClick = { onChange(3) }, modifier = Modifier.weight(1f)) { Text("+3") }
                    Button(onClick = { onChange(6) }, modifier = Modifier.weight(1f)) { Text("+6") }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Slider(
                    modifier = Modifier.fillMaxWidth(),
                    value = (semitones + 6).toFloat(),
                    onValueChange = { onChange(it.toInt() - 6) },
                    valueRange = 0f..12f,
                    steps = 12
                )
                Text("Current: ${if (semitones > 0) "+$semitones" else semitones} semitones", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun WatchdogDialog(
    onDismiss: () -> Unit,
    status: String,
    onForceRecovery: () -> Unit,
    onReset: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = { onForceRecovery(); onDismiss() }) { Text("Force Recovery") } },
        dismissButton = { Button(onClick = onDismiss) { Text("Close") } },
        title = { Text("Playback Watchdog") },
        text = {
            Column(modifier = Modifier.padding(16.dp).width(300.dp)) {
                Text("Monitors playback health and auto-recovers from stalls.", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(16.dp))
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onReset(); onDismiss() }) { Text("Reset Counter") }
                }
            }
        }
    )
}

@Composable
fun KaraokeRecordingsDialog(
    onDismiss: () -> Unit,
    recordings: List<KaraokeRecording>,
    onPlay: (KaraokeRecording) -> Unit,
    onDelete: (KaraokeRecording) -> Unit,
    onShare: (KaraokeRecording) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("My Sung Songs (${recordings.size})") },
        text = {
            if (recordings.isEmpty()) {
                Text("No recordings yet. Sing a song and tap record!", modifier = Modifier.padding(16.dp).height(100.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(modifier = Modifier.padding(16.dp).height(300.dp)) {
                    LazyColumn(
                        contentPadding = PaddingValues(0.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recordings.size) { index: Int ->
                            val recording: KaraokeRecording = recordings[index]
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onPlay(recording) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(recording.title, style = MaterialTheme.typography.titleSmall)
                                        Text("${recording.artist} • ${recording.getDurationFormatted()} • ${recording.getDateFormatted()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        IconButton(onClick = { onPlay(recording) }) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play") }
                                        IconButton(onClick = { onShare(recording) }) { Icon(Icons.Filled.KeyboardVoice, contentDescription = "Share") }
                                        IconButton(onClick = { onDelete(recording) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } }
    )
}

fun formatDuration(durationMs: Long): String {
    val minutes = durationMs / 60000
    val seconds = (durationMs % 60000) / 1000
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}