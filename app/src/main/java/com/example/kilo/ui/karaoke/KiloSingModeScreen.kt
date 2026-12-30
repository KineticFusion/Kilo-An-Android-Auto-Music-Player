package com.example.kilo.ui.karaoke

import com.example.kilo.ui.sunpop.LocalSunpopPalette

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import com.example.kilo.MainViewModel
import com.example.kilo.formatMillis
import com.example.kilo.karaoke.KaraokeEngineState
import com.example.kilo.karaoke.KaraokeModelCatalog
import com.example.kilo.karaoke.KaraokeModelEngine
import com.example.kilo.karaoke.KaraokeModelState
import com.example.kilo.lyrics.LyricsManager
import com.example.kilo.lyrics.models.Lyrics
import com.example.kilo.lyrics.ui.OfflineTranslationSheet
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KiloSingModeScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val engineState by vm.singEngineState.collectAsState()
    val separationProgress by vm.singSeparationProgress.collectAsState()
    val selectedEngine by vm.selectedKaraokeEngine.collectAsState()
    val modelStates by vm.karaokeModelStates.collectAsState()
    val singOn by vm.singOn.collectAsState()
    val isKaraokeEnabled by vm.isKaraokeEnabled.collectAsState()
    val isRecording by vm.isKaraokeRecording.collectAsState()
    val recordingDurationMs by vm.karaokeRecordingDurationMs.collectAsState()
    val recordings by vm.karaokeRecordings.collectAsState()
    val pendingEnhanceUri by vm.pendingEnhanceRecordingUri.collectAsState()
    val enhanceState by vm.recordingEnhanceState.collectAsState()
    val vocalLevel by vm.singVocalLevel.collectAsState()
    val backingLevel by vm.singBackingLevel.collectAsState()
    val pitchSemitones by vm.singPitchSemitones.collectAsState()

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val song = state.activeSong
    val accent = state.activeSkin.highlight
    var lyrics by remember(song.id, song.videoId) { mutableStateOf<Lyrics?>(null) }
    var mixerExpanded by remember { mutableStateOf(true) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showRecordingsSheet by remember { mutableStateOf(false) }
    var showDownloadFolderDialog by remember { mutableStateOf(false) }
    var showOfflineTranslationSheet by remember { mutableStateOf(false) }
    val mlTranslationEnabled by vm.isLyricsTranslationEnabled.collectAsState()
    val romanizationEnabled by vm.isRomanizationEnabled.collectAsState()
    val romanizedMap by vm.romanizedLyrics.collectAsState()
    val mlTranslationLang by vm.lyricsTranslationLanguage.collectAsState()
    val mlTranslatedMap by vm.translatedLyrics.collectAsState()
    val mlIsTranslating by vm.isTranslatingLyrics.collectAsState()
    val mlTranslationStatus by vm.translationStatus.collectAsState()
    val mlTranslationError by vm.translationError.collectAsState()
    val downloadedLangs by vm.downloadedLanguageModels.collectAsState()
    val downloadingLangs by vm.downloadingLanguageModels.collectAsState()
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startKaraokeRecording()
    }
    val downloadFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            vm.setDownloadDirectory(uri)
            showDownloadFolderDialog = false
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                vm.startKaraokeRecording()
            } else {
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
    val posState by vm.playbackPosition.collectAsState()
    var isSeeking by remember(song.id) { mutableStateOf(false) }
    var seekProgress by remember(song.id) { mutableFloatStateOf(posState.progress) }

    val stripProgress by com.example.kilo.karaoke.BackgroundVocalStripper.getProgressFlow(song.id.ifBlank { song.videoId }).collectAsState()
    val waitingForOtherSong by vm.singWaitingForOtherSong.collectAsState()

    LaunchedEffect(posState.progress, isSeeking) {
        if (!isSeeking) seekProgress = posState.progress
    }

    LaunchedEffect(song.id, song.videoId, selectedEngine) {
        if (!singOn) {
            vm.setSingMode(true)
            vm.setSingVocalLevel(0.0f)
            vm.setSingBackingLevel(1.0f)
        }
        lyrics = LyricsManager.cached(song) ?: LyricsManager.find(song)
        vm.startSingStemSeparationIfAvailable()
    }

    LaunchedEffect(lyrics, mlTranslationEnabled, mlTranslationLang, song.id) {
        val active = lyrics ?: return@LaunchedEffect
        if (mlTranslationEnabled) {
            vm.translateTrackLyrics(song.videoId.ifBlank { song.id }, active.lines)
        }
    }
    LaunchedEffect(lyrics, romanizationEnabled, song.id) {
        val active = lyrics ?: return@LaunchedEffect
        if (romanizationEnabled) {
            vm.romanizeTrackLyrics(active.lines)
        }
    }

    val statusLabel = when {
        !waitingForOtherSong.isNullOrBlank() ->
            "Waiting for \"${waitingForOtherSong}\"'s vocals to be stripped\u2026"
        engineState is KaraokeEngineState.DownloadingModel ->
            "Downloading AI Model (${((engineState as KaraokeEngineState.DownloadingModel).progress * 100).toInt()}%) \u00B7 Original Audio"
        engineState is KaraokeEngineState.AiSeparating -> {
            val pct = (separationProgress.progressFraction * 100).toInt().coerceIn(0, 99)
            val secsLeft = separationProgress.estimatedRemainingSeconds
            if (secsLeft > 0) "Vocals stripped \u00B7 $pct% \u00B7 ~${secsLeft}s left"
            else "Vocals stripped \u00B7 $pct%"
        }
        engineState is KaraokeEngineState.AiReady -> if (separationProgress.isSeparating) {
            val pct = (separationProgress.progressFraction * 100).toInt().coerceIn(0, 99)
            val secsLeft = separationProgress.estimatedRemainingSeconds
            if (secsLeft > 0) "Vocals stripped \u00B7 $pct% \u00B7 ~${secsLeft}s left"
            else "Vocals stripped \u00B7 $pct%"
        } else {
            "AI Vocal Removal Active \u00B7 ${selectedEngine.title.substringBefore(" (")}"
        }
        else -> "Original Audio \u00B7 Ready"
    }

    val sunpop = LocalSunpopPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(sunpop.spec.canvasStops))
    ) {
        // Subtle album-art ambient tint (14% alpha on Sunpop daylight canvas)
        if (song.coverUrl.isNotBlank()) {
            AsyncImage(
                model = song.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.14f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            sunpop.canvas.copy(alpha = 0.86f),
                            sunpop.accentPrimary.copy(alpha = 0.14f),
                            sunpop.canvas.copy(alpha = 0.94f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Compact Header + Frosted Status Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = { vm.handleSystemBack() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(LocalSunpopPalette.current.glassFill)
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = LocalSunpopPalette.current.ink)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val canCancelStripping = !waitingForOtherSong.isNullOrBlank() ||
                        engineState is KaraokeEngineState.DownloadingModel ||
                        engineState is KaraokeEngineState.AiSeparating ||
                        stripProgress.isRunning ||
                        separationProgress.isSeparating
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(LocalSunpopPalette.current.glassFill)
                            .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            color = if (engineState is KaraokeEngineState.AiReady) Color(0xFF38EF7D) else accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 135.dp)
                        )
                        if (canCancelStripping) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xFFFF5252).copy(alpha = 0.22f))
                                    .clickable { vm.cancelVocalStripping() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Cancel",
                                    color = Color(0xFFFF8A80),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            val selectedModelState = modelStates[selectedEngine]
                ?: if (selectedEngine == KaraokeModelEngine.DSP_ONLY) KaraokeModelState.Ready(0f) else KaraokeModelState.NotDownloaded
            if (selectedEngine != KaraokeModelEngine.DSP_ONLY &&
                (selectedModelState is KaraokeModelState.NotDownloaded || selectedModelState is KaraokeModelState.Error)
            ) {
                val isErr = selectedModelState is KaraokeModelState.Error
                val msg = if (isErr) {
                    "Model install failed: ${(selectedModelState as KaraokeModelState.Error).message}"
                } else {
                    "Install ${selectedEngine.title.substringBefore(" (")} (~${selectedEngine.approxMb} MB) model for AI vocal removal"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isErr) Color(0xFFFF4757).copy(alpha = 0.16f)
                            else accent.copy(alpha = 0.16f)
                        )
                        .border(
                            1.dp,
                            if (isErr) Color(0xFFFF4757).copy(alpha = 0.45f) else accent.copy(alpha = 0.4f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = msg,
                        color = if (isErr) Color(0xFFFFB8C0) else Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isErr) "Retry" else "Install",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { vm.downloadKaraokeModel(selectedEngine) }
                            .padding(start = 10.dp)
                    )
                }
            }

            val activeSingTransBanner = mlTranslationError ?: mlTranslationStatus
            if (mlTranslationEnabled && !activeSingTransBanner.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (mlTranslationError != null) Color(0xFFFF4757).copy(alpha = 0.16f)
                            else accent.copy(alpha = 0.14f)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = activeSingTransBanner,
                        color = if (mlTranslationError != null) Color(0xFFFFB8C0) else Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (mlTranslationError != null) {
                        Text(
                            text = "Retry",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    lyrics?.let { vm.translateTrackLyrics(song.videoId.ifBlank { song.id }, it.lines) }
                                }
                                .padding(start = 8.dp)
                        )
                    }
                }
            }

            val sepProgress: Float? = when {
                engineState is KaraokeEngineState.DownloadingModel -> (engineState as KaraokeEngineState.DownloadingModel).progress
                stripProgress.isRunning -> maxOf(stripProgress.strippedFraction, separationProgress.progressFraction)
                separationProgress.isSeparating -> separationProgress.progressFraction
                engineState is KaraokeEngineState.AiSeparating -> maxOf(stripProgress.strippedFraction, (engineState as KaraokeEngineState.AiSeparating).progress)
                else -> if (stripProgress.strippedFraction in 0.01f..0.999f) stripProgress.strippedFraction else null
            }
            if (sepProgress != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = sepProgress.coerceIn(0f, 1f),
                        animationSpec = tween(250),
                        label = "singSepProgress"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val pct = (animatedProgress * 100).toInt().coerceIn(0, 100)
                        val leftLabel = when {
                            engineState is KaraokeEngineState.DownloadingModel -> "Downloading AI Model \u00B7 $pct%"
                            stripProgress.isComplete || separationProgress.progressFraction >= 0.99f -> "Vocals stripped \u00B7 100% complete"
                            separationProgress.isInitialHandoffReady || stripProgress.strippedFraction > 0.02f -> "Vocals stripped \u00B7 $pct%"
                            else -> "Activating AI Vocal Removal"
                        }
                        val etaText = when {
                            stripProgress.isComplete || separationProgress.progressFraction >= 0.99f -> "AI Stems Live"
                            stripProgress.etaSeconds > 0 -> "~${stripProgress.etaSeconds}s remaining"
                            separationProgress.estimatedRemainingSeconds > 0 -> "~${separationProgress.estimatedRemainingSeconds}s remaining"
                            else -> "$pct%"
                        }
                        Text(
                            text = leftLabel,
                            color = LocalSunpopPalette.current.mutedInk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = etaText,
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                            if (stripProgress.isRunning || separationProgress.isSeparating ||
                                engineState is KaraokeEngineState.DownloadingModel ||
                                (animatedProgress < 0.99f && !stripProgress.isComplete)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFFFF5252).copy(alpha = 0.2f))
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
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                }
            }

            // 2. Centerpiece Synced Lyrics Stage (with Waveform Fallback)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                val loadedLyrics = lyrics
                if (loadedLyrics != null && loadedLyrics.lines.isNotEmpty()) {
                    val lines = loadedLyrics.lines
                    val listState = rememberLazyListState()
                    val activeIdx = remember(lines, posState.positionMs) {
                        var found = -1
                        for (i in lines.indices) {
                            if (lines[i].startMs in 0..posState.positionMs) found = i
                        }
                        found
                    }
                    LaunchedEffect(activeIdx) {
                        if (activeIdx >= 0) {
                            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 48.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(lines, key = { idx, line -> "sing_lyric_${idx}_${line.startMs}" }) { index, line ->
                            val isActive = index == activeIdx
                            val activeSize = state.singLyricSizeSp.sp
                            val inactiveSize = (state.singLyricSizeSp - 7).coerceAtLeast(14).sp
                            val romanizedText = if (romanizationEnabled) romanizedMap[index] else null
                            val translatedText = if (mlTranslationEnabled) mlTranslatedMap[index] else null
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = line.startMs >= 0L) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.seekToMs(line.startMs)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = line.content,
                                    color = if (isActive) Color.White else LocalSunpopPalette.current.mutedInk.copy(alpha = 0.78f),
                                    fontSize = if (isActive) activeSize else inactiveSize,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                    lineHeight = if (isActive) (state.singLyricSizeSp + 7).sp else (state.singLyricSizeSp).sp,
                                    textAlign = TextAlign.Center
                                )
                                AnimatedVisibility(visible = !romanizedText.isNullOrBlank()) {
                                    Text(
                                        text = romanizedText.orEmpty(),
                                        color = accent.copy(alpha = if (isActive) 0.88f else 0.55f),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 19.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 3.dp)
                                    )
                                }
                                AnimatedVisibility(visible = !translatedText.isNullOrBlank()) {
                                    Text(
                                        text = translatedText.orEmpty(),
                                        color = Color.White.copy(alpha = if (isActive) 0.72f else 0.45f),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 19.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (state.singWaveformRingEnabled) {
                    SingWaveformFallback(
                        coverUrl = song.coverUrl,
                        title = song.title,
                        accent = accent,
                        isPlaying = state.isPlaying,
                        vocalLevel = vocalLevel
                    )
                } else {
                    AsyncImage(
                        model = song.coverUrl,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(164.dp)
                            .clip(CircleShape)
                            .border(2.dp, accent.copy(alpha = 0.45f), CircleShape)
                    )
                }
            }

            // 3. Collapsible Frosted Mixer Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(LocalSunpopPalette.current.glassFill)
                    .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { mixerExpanded = !mixerExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Sing Mixer",
                                color = LocalSunpopPalette.current.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                            val singActive = vocalLevel < 0.96f
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (singActive) LocalSunpopPalette.current.ctaFill else LocalSunpopPalette.current.mutedInk.copy(alpha = 0.16f))
                                    .clickable {
                                        if (singActive) {
                                            vm.setSingVocalLevel(1.0f)
                                            vm.setSingBackingLevel(1.0f)
                                        } else {
                                            vm.setSingVocalLevel(0.0f)
                                            vm.setSingBackingLevel(1.0f)
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (singActive) "SING ON" else "SING OFF",
                                    color = if (singActive) com.example.kilo.ui.sunpop.contrastOnColor(LocalSunpopPalette.current.ctaFill) else LocalSunpopPalette.current.ink,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Vocals ${(vocalLevel * 100).toInt()}% \u00B7 Backing ${(backingLevel * 100).toInt()}%",
                                color = LocalSunpopPalette.current.mutedInk,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Icon(
                                imageVector = if (mixerExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                contentDescription = if (mixerExpanded) "Collapse mixer" else "Expand mixer",
                                tint = LocalSunpopPalette.current.mutedInk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable { showModelSheet = true }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Switch Karaoke model",
                                tint = accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = selectedEngine.title.substringBefore(" ("),
                                color = accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(LocalSunpopPalette.current.glassFill)
                                .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(999.dp))
                                .clickable { vm.reseparateCurrentSongVocals() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Re-strip Vocals",
                                tint = LocalSunpopPalette.current.ink,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Re-strip",
                                color = LocalSunpopPalette.current.ink,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(LocalSunpopPalette.current.glassFill)
                                .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(999.dp))
                                .clickable {
                                    vm.refreshKaraokeRecordings()
                                    showRecordingsSheet = true
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LibraryMusic,
                                contentDescription = "Saved Recordings",
                                tint = LocalSunpopPalette.current.ink,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Takes",
                                color = LocalSunpopPalette.current.ink,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        val karaokePillBg by androidx.compose.animation.animateColorAsState(
                            targetValue = if (isKaraokeEnabled) accent.copy(alpha = 0.24f) else LocalSunpopPalette.current.glassFill,
                            animationSpec = tween(200),
                            label = "karaokePillBg"
                        )
                        val karaokePillBorder by androidx.compose.animation.animateColorAsState(
                            targetValue = if (isKaraokeEnabled) accent.copy(alpha = 0.70f) else LocalSunpopPalette.current.glassFill,
                            animationSpec = tween(200),
                            label = "karaokePillBorder"
                        )
                        val karaokePillText by androidx.compose.animation.animateColorAsState(
                            targetValue = if (isKaraokeEnabled) accent else LocalSunpopPalette.current.mutedInk,
                            animationSpec = tween(200),
                            label = "karaokePillText"
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(karaokePillBg)
                                .border(1.dp, karaokePillBorder, RoundedCornerShape(999.dp))
                                .clickable { vm.toggleKaraoke() }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isKaraokeEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                                contentDescription = "Toggle Karaoke",
                                tint = karaokePillText,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (isKaraokeEnabled) "Karaoke \u00B7 ON" else "Karaoke \u00B7 OFF",
                                color = karaokePillText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = mixerExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // One-tap presets
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple("Karaoke (0%)", 0.0f, 1.0f),
                                Triple("Duet (35%)", 0.35f, 1.0f),
                                Triple("Original (100%)", 1.0f, 1.0f)
                            ).forEach { (label, vTarget, bTarget) ->
                                val selected = kotlin.math.abs(vocalLevel - vTarget) < 0.04f &&
                                    kotlin.math.abs(backingLevel - bTarget) < 0.04f
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) accent.copy(alpha = 0.24f) else LocalSunpopPalette.current.glassFill)
                                        .border(
                                            1.dp,
                                            if (selected) accent.copy(alpha = 0.7f) else LocalSunpopPalette.current.glassFill,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            vm.setSingVocalLevel(vTarget)
                                            vm.setSingBackingLevel(bTarget)
                                        }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) LocalSunpopPalette.current.ctaFill else LocalSunpopPalette.current.mutedInk,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        SingTabularSlider(
                            label = "Vocal Level / Removal",
                            valueText = "${(vocalLevel * 100).toInt()}% vocals (${(100 - vocalLevel * 100).toInt()}% cut)",
                            value = vocalLevel,
                            valueRange = 0f..1f,
                            accent = accent,
                            onValueChange = vm::setSingVocalLevel
                        )

                        SingTabularSlider(
                            label = "Backing Track",
                            valueText = "${(backingLevel * 100).toInt()}%",
                            value = backingLevel,
                            valueRange = 0f..1f,
                            accent = accent,
                            onValueChange = vm::setSingBackingLevel
                        )

                        SingTabularSlider(
                            label = "Pitch Shift",
                            valueText = if (pitchSemitones > 0) "+$pitchSemitones st" else "$pitchSemitones st",
                            value = pitchSemitones.toFloat(),
                            valueRange = -6f..6f,
                            accent = accent,
                            steps = 11,
                            onValueChange = { vm.setSingPitchSemitones(kotlin.math.round(it).toInt()) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4. Bottom Transport Bar
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = if (isSeeking) seekProgress else posState.progress,
                    onValueChange = {
                        seekProgress = it
                        isSeeking = true
                    },
                    onValueChangeFinished = {
                        vm.seekTo(seekProgress)
                        isSeeking = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMillis(posState.positionMs),
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 11.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "-${formatMillis((posState.durationMs.coerceAtLeast(state.currentDurationMs) - posState.positionMs).coerceAtLeast(0L))}",
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 11.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { vm.seekByMs(-10_000L) }) {
                        Icon(Icons.Default.Replay10, contentDescription = "Back 10s", tint = LocalSunpopPalette.current.ink, modifier = Modifier.size(28.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable { vm.togglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    IconButton(onClick = { vm.nextTrack() }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = LocalSunpopPalette.current.ink, modifier = Modifier.size(30.dp))
                    }

                    val micBtnBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (isKaraokeEnabled) accent.copy(alpha = 0.22f) else LocalSunpopPalette.current.glassFill,
                        animationSpec = tween(200),
                        label = "singMicBtnBg"
                    )
                    val micBtnTint by androidx.compose.animation.animateColorAsState(
                        targetValue = if (isKaraokeEnabled) accent else LocalSunpopPalette.current.mutedInk,
                        animationSpec = tween(200),
                        label = "singMicBtnTint"
                    )
                    IconButton(
                        onClick = { vm.toggleKaraoke() },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(micBtnBg)
                    ) {
                        Icon(
                            imageVector = if (isKaraokeEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Toggle Sing Mode",
                            tint = micBtnTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    val recBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (isRecording) Color(0xFFFF4757).copy(alpha = 0.26f) else LocalSunpopPalette.current.glassFill,
                        animationSpec = tween(200),
                        label = "recBtnBg"
                    )
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(recBg)
                            .border(
                                width = 1.dp,
                                color = if (isRecording) Color(0xFFFF4757) else LocalSunpopPalette.current.glassFill,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                if (isRecording) {
                                    vm.stopKaraokeRecording()
                                } else if (state.downloadDirectoryUri.isNullOrBlank()) {
                                    showDownloadFolderDialog = true
                                } else if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    vm.startKaraokeRecording()
                                } else {
                                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                            contentDescription = if (isRecording) "Stop Recording" else "Record Karaoke",
                            tint = if (isRecording) Color(0xFFFF4757) else Color(0xFFFF6B81),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isRecording) formatSingTime(recordingDurationMs) else "Rec",
                            color = if (isRecording) Color(0xFFFF4757) else LocalSunpopPalette.current.ink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }

        if (showOfflineTranslationSheet) {
            OfflineTranslationSheet(
                selectedLanguage = mlTranslationLang,
                downloadedLanguages = downloadedLangs,
                downloadingLanguages = downloadingLangs,
                accent = accent,
                onSelectLanguage = { vm.setLyricsTranslationLanguage(it) },
                onDownloadLanguage = { vm.downloadOfflineLanguage(it) },
                onDeleteLanguage = { vm.deleteOfflineLanguage(it) },
                onRefresh = { vm.refreshDownloadedLanguageModels() },
                onDismiss = { showOfflineTranslationSheet = false }
            )
        }

        pendingEnhanceUri?.let { savedUri ->
            val modelInstalled = remember(savedUri) { vm.isAiEnhanceModelReady() }
            AlertDialog(
                onDismissRequest = { vm.dismissEnhanceRecordingPrompt() },
                containerColor = LocalSunpopPalette.current.elevated,
                titleContentColor = LocalSunpopPalette.current.ink,
                textContentColor = LocalSunpopPalette.current.mutedInk,
                title = {
                    Text(
                        text = "Improve Sound Quality?",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Text(
                        text = if (modelInstalled) {
                            "Do you wish to improve the sound quality of the song? Kilo will upscale your recording locally using Spleeter 2-Stems FP16 ONNX."
                        } else {
                            "Do you wish to improve the sound quality of the song? Choosing Yes will install the local Spleeter 2-Stems FP16 ONNX AI model and directly upscale your audio."
                        },
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = { vm.enhanceSavedRecording(savedUri) }) {
                        Text("Yes", color = accent, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { vm.dismissEnhanceRecordingPrompt() }) {
                        Text("No", color = LocalSunpopPalette.current.mutedInk)
                    }
                }
            )
        }

        val activeEnhance = enhanceState
        if (activeEnhance !is com.example.kilo.MainViewModel.RecordingEnhanceState.Idle) {
            val (dialogTitle, dialogDesc, pct) = when (activeEnhance) {
                is com.example.kilo.MainViewModel.RecordingEnhanceState.DownloadingModel -> Triple(
                    "Installing Local AI Model",
                    "Downloading Spleeter 2-Stems FP16 ONNX (${activeEnhance.percent}%)...",
                    activeEnhance.percent / 100f
                )
                is com.example.kilo.MainViewModel.RecordingEnhanceState.Upscaling -> Triple(
                    "Upscaling Recording Quality",
                    "Isolating & mastering vocal + backing stems with Spleeter 2-Stems FP16 ONNX (${activeEnhance.percent}%)...",
                    activeEnhance.percent / 100f
                )
                else -> Triple("", "", 0f)
            }
            AlertDialog(
                onDismissRequest = {},
                containerColor = LocalSunpopPalette.current.elevated,
                titleContentColor = LocalSunpopPalette.current.ink,
                textContentColor = LocalSunpopPalette.current.mutedInk,
                title = {
                    Text(
                        text = dialogTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(text = dialogDesc, fontSize = 13.sp, lineHeight = 19.sp)
                        LinearProgressIndicator(
                            progress = { pct.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = accent,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                    }
                },
                confirmButton = {}
            )
        }

        if (showDownloadFolderDialog) {
            AlertDialog(
                onDismissRequest = { showDownloadFolderDialog = false },
                containerColor = LocalSunpopPalette.current.elevated,
                titleContentColor = LocalSunpopPalette.current.ink,
                textContentColor = LocalSunpopPalette.current.mutedInk,
                title = {
                    Text(
                        text = "Set Download Folder",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text("Please set your Downloads folder so your karaoke recordings are saved to your library.")
                },
                confirmButton = {
                    TextButton(
                        onClick = { downloadFolderLauncher.launch(null) }
                    ) {
                        Text("Choose Folder", color = accent, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDownloadFolderDialog = false }) {
                        Text("Cancel", color = LocalSunpopPalette.current.mutedInk)
                    }
                }
            )
        }

        if (showModelSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showModelSheet = false },
                sheetState = sheetState,
                containerColor = LocalSunpopPalette.current.elevated,
                contentColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Karaoke Vocal Model",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Switch models live without leaving the song.",
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 12.sp
                    )
                    KaraokeModelCatalog.engines.forEach { engine ->
                        val isSelected = selectedEngine == engine
                        val engState = modelStates[engine]
                            ?: if (engine == KaraokeModelEngine.DSP_ONLY) KaraokeModelState.Ready(0f) else KaraokeModelState.NotDownloaded
                        val statusText = when {
                            engine == KaraokeModelEngine.DSP_ONLY -> "Built-in"
                            engState is KaraokeModelState.Ready ->
                                String.format(Locale.ROOT, "Ready \u00B7 %.0f MB", engState.sizeMb)
                            engState is KaraokeModelState.Downloading ->
                                String.format(Locale.ROOT, "Downloading %d%%", engState.progressPercent)
                            engState is KaraokeModelState.Error -> "Retry download"
                            else -> "Tap to download"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) accent.copy(alpha = 0.14f) else LocalSunpopPalette.current.glassFill)
                                .border(
                                    1.dp,
                                    if (isSelected) accent.copy(alpha = 0.65f) else LocalSunpopPalette.current.glassFill,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    vm.selectKaraokeEngine(engine)
                                    showModelSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    vm.selectKaraokeEngine(engine)
                                    showModelSheet = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = accent,
                                    unselectedColor = Color.White.copy(alpha = 0.5f)
                                )
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(engine.title, color = LocalSunpopPalette.current.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(engine.subtitle, color = LocalSunpopPalette.current.mutedInk, fontSize = 11.sp)
                            }
                            Text(
                                text = statusText,
                                color = if (engState is KaraokeModelState.Ready) Color(0xFF38EF7D) else accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }

        if (showRecordingsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showRecordingsSheet = false },
                sheetState = sheetState,
                containerColor = LocalSunpopPalette.current.elevated,
                contentColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Karaoke Recordings",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Saved in Music/Karaoke",
                        color = LocalSunpopPalette.current.mutedInk,
                        fontSize = 12.sp
                    )
                    if (recordings.isEmpty()) {
                        Text(
                            text = "No recordings yet. Tap Rec while singing to save a take.",
                            color = LocalSunpopPalette.current.mutedInk,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 20.dp)
                        ) {
                            itemsIndexed(recordings, key = { _, item -> item.id }) { _, rec ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(LocalSunpopPalette.current.glassFill)
                                        .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(14.dp))
                                        .clickable {
                                            showRecordingsSheet = false
                                            vm.playKaraokeRecording(rec)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play Recording",
                                        tint = accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rec.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${rec.artist} \u00B7 ${formatSingTime(rec.durationMs)}",
                                            color = LocalSunpopPalette.current.mutedInk,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                    }
                                    IconButton(onClick = { vm.deleteKaraokeRecording(rec) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete Recording",
                                            tint = Color(0xFFFF8A80),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

private fun formatSingTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.ROOT, "%02d:%02d", mins, secs)
}

@Composable
private fun SingTabularSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = LocalSunpopPalette.current.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                text = valueText,
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        )
    }
}

@Composable
private fun SingWaveformFallback(
    coverUrl: String,
    title: String,
    accent: Color,
    isPlaying: Boolean,
    vocalLevel: Float
) {
    val transition = rememberInfiniteTransition(label = "sing_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Box(
        modifier = Modifier.size(260.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseR = size.minDimension * 0.36f
            for (ring in 0..2) {
                val pulse = if (isPlaying) sin(phase + ring * 1.1f) * 8f * (0.5f + vocalLevel * 0.5f) else 0f
                drawCircle(
                    color = accent.copy(alpha = 0.30f - ring * 0.08f),
                    radius = baseR + ring * 22f + pulse,
                    center = center,
                    style = Stroke(width = 3f)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(164.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(LocalSunpopPalette.current.glassFill)
                .border(1.dp, LocalSunpopPalette.current.rimBottom, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (coverUrl.isNotBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Default.Mic, contentDescription = null, tint = accent, modifier = Modifier.size(48.dp))
            }
        }
    }
}
