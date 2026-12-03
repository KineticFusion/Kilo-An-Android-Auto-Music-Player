@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.example.kilo.lyrics.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import com.example.kilo.MainViewModel
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.blur
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import coil.compose.AsyncImage
import com.example.kilo.PlayerHolder
import com.example.kilo.playback.v5.MainThreadPlayerGateway
import com.example.kilo.companion.SongItemClean
import com.example.kilo.lyrics.LyricsManager
import com.example.kilo.lyrics.LyricsDownloader
import com.example.kilo.lyrics.LyricsSettings
import com.example.kilo.lyrics.LyricsSynchronizer
import com.example.kilo.lyrics.TranslationManager
import com.example.kilo.lyrics.SyncedLyricsEngine
import com.example.kilo.lyrics.models.Lyrics
import com.example.kilo.lyrics.models.LyricsLine
import com.example.kilo.lyrics.sharing.LyricsCardGenerator
import com.example.kilo.lyrics.sharing.LyricsImageRenderer
import com.example.kilo.lyrics.sharing.ShareManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.util.Locale

@Composable
fun LyricsScreen(
    song: SongItemClean,
    initialPositionMs: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    vm: MainViewModel? = null
) {
    val context = LocalContext.current
    val player = remember(context) { PlayerHolder.get(context.applicationContext) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(LyricsManager.cached(song)) }
    var loading by remember(song.id) { mutableStateOf(lyrics == null) }
    var position by remember(song.id) { mutableStateOf(initialPositionMs) }
    var currentIndex by remember(song.id) { mutableIntStateOf(-1) }
    var seekPreview by remember(song.id) { mutableStateOf<Float?>(null) }
    var translatedLines by remember(song.id) { mutableStateOf<List<LyricsLine>?>(null) }
    var shareCardLines by remember(song.id) { mutableStateOf<List<String>?>(null) }
    var showSearchLyricsDialog by remember(song.id) { mutableStateOf(false) }
    var showOfflineTranslationSheet by remember { mutableStateOf(false) }
    val lyricsEnabled = remember(song.id) { LyricsSettings.enabled(context) }
    val karaokeEnabled = remember(song.id) { LyricsSettings.karaoke(context) }
    val autoScrollEnabled = remember(song.id) { LyricsSettings.autoScroll(context) }
    val animatedHighlight = remember(song.id) { LyricsSettings.animatedHighlight(context) }
    val translationEnabled = remember(song.id) { LyricsSettings.translationEnabled(context) }
    val mlTranslationEnabled by (vm?.isLyricsTranslationEnabled?.collectAsState()
        ?: remember { mutableStateOf(false) })
    val romanizationEnabled by (vm?.isRomanizationEnabled?.collectAsState()
        ?: remember { mutableStateOf(true) })
    val romanizedMap by (vm?.romanizedLyrics?.collectAsState()
        ?: remember { mutableStateOf(emptyMap<Int, String>()) })
    val mlTranslationLang by (vm?.lyricsTranslationLanguage?.collectAsState()
        ?: remember { mutableStateOf("en") })
    val mlTranslatedMap by (vm?.translatedLyrics?.collectAsState()
        ?: remember { mutableStateOf(emptyMap<Int, String>()) })
    val mlIsTranslating by (vm?.isTranslatingLyrics?.collectAsState()
        ?: remember { mutableStateOf(false) })
    val mlTranslationStatus by (vm?.translationStatus?.collectAsState()
        ?: remember { mutableStateOf<String?>(null) })
    val mlTranslationError by (vm?.translationError?.collectAsState()
        ?: remember { mutableStateOf<String?>(null) })
    val downloadedLangs by (vm?.downloadedLanguageModels?.collectAsState()
        ?: remember { mutableStateOf(emptySet<String>()) })
    val downloadingLangs by (vm?.downloadingLanguageModels?.collectAsState()
        ?: remember { mutableStateOf(emptySet<String>()) })
    val synchronizer = remember { LyricsSynchronizer(50L) }

    LaunchedEffect(song.id, lyricsEnabled) {
        if (!lyricsEnabled) {
            loading = false
            lyrics = null
        } else {
            loading = true
            lyrics = runCatching { LyricsManager.find(song) }.getOrNull()
            loading = false
        }
    }
    LaunchedEffect(lyrics, translationEnabled) {
        val active = lyrics ?: return@LaunchedEffect
        translatedLines = if (translationEnabled && TranslationManager.isAvailable()) {
            runCatching { withContext(Dispatchers.IO) { TranslationManager.translatedLines(active, Locale.getDefault().language) } }.getOrNull()
        } else null
    }
    LaunchedEffect(lyrics, mlTranslationEnabled, mlTranslationLang, song.id) {
        val active = lyrics ?: return@LaunchedEffect
        if (vm != null && mlTranslationEnabled) {
            vm.translateTrackLyrics(song.videoId.ifBlank { song.id }, active.lines)
        }
    }
    LaunchedEffect(lyrics, romanizationEnabled, song.id) {
        val active = lyrics ?: return@LaunchedEffect
        if (vm != null && romanizationEnabled) {
            vm.romanizeTrackLyrics(active.lines)
        }
    }
    LaunchedEffect(song.id) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            delay(50L)
        }
    }
    LaunchedEffect(lyrics, song.id) {
        val active = lyrics ?: return@LaunchedEffect
        synchronizer.follow(
            listState = listState,
            indexProvider = { SyncedLyricsEngine.activeLine(active, position) },
            autoScroll = autoScrollEnabled,
            onLineChanged = { currentIndex = it }
        )
    }

    when {
        !lyricsEnabled -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Lyrics are turned off in Playback Settings.", color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center)
        }
        lyrics == null && loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = accent)
        }
        lyrics == null || lyrics!!.lines.isEmpty() -> Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Lyrics aren’t available for this track yet.", color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { showSearchLyricsDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                shape = RoundedCornerShape(999.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Search / Fix Lyrics", fontWeight = FontWeight.Bold)
            }
        }
        else -> {
            val data = lyrics!!
            val displayLines = translatedLines ?: data.lines
            val haptics = LocalHapticFeedback.current
            val duration = player.duration.takeIf { it > 0L && it != androidx.media3.common.C.TIME_UNSET } ?: song.durationMs
            val progress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            BoxWithConstraints(modifier.fillMaxSize()) {
                val wideLayout = maxWidth >= 700.dp
                val compactPhone = maxWidth < 480.dp
                AsyncImage(
                    model = song.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(24.dp).graphicsLayer(alpha = 0.24f)
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                    Color(0xE6090A10), accent.copy(alpha = 0.10f), Color(0xF5101117)
                ))))
                Column(
                    Modifier.widthIn(max = 1040.dp).fillMaxSize().align(Alignment.Center)
                        .padding(horizontal = if (wideLayout) 38.dp else 14.dp, vertical = 8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                        Spacer(Modifier.weight(1f))
                        if (vm != null && !compactPhone) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (romanizationEnabled) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        if (romanizationEnabled) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { vm.toggleRomanization() }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "ABC",
                                    color = if (romanizationEnabled) accent else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (mlTranslationEnabled) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        if (mlTranslationEnabled) accent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.16f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.clickable { vm.toggleLyricsTranslation() },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (mlIsTranslating) {
                                        CircularProgressIndicator(
                                            color = accent,
                                            strokeWidth = 1.8.dp,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = "Translate lyrics",
                                            tint = if (mlTranslationEnabled) accent else Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (mlTranslationEnabled) "Translate \u00B7 ${mlTranslationLang.uppercase(Locale.ROOT)}" else "Translate",
                                        color = if (mlTranslationEnabled) accent else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Choose translation language",
                                    tint = if (mlTranslationEnabled) accent else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { showOfflineTranslationSheet = true }
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        IconButton(onClick = { showSearchLyricsDialog = true }, modifier = Modifier.size(if (compactPhone) 36.dp else 44.dp)) { Icon(Icons.Default.Search, contentDescription = "Search / Fix Lyrics", tint = Color.White) }
                        IconButton(onClick = {
                            val fullLyricsText = displayLines.joinToString("\n") { it.content.trim() }.trim()
                            val trackLink = song.videoId.takeIf { it.isNotBlank() }
                                ?.let { "\n\nhttps://music.youtube.com/watch?v=$it" }
                                ?: ""
                            val shareBody = buildString {
                                append("${song.title} \u00B7 ${song.artist}\n\n")
                                append(if (fullLyricsText.isNotBlank()) fullLyricsText else "Listen on Kilo")
                                append(trackLink)
                            }
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "${song.title} \u00B7 Lyrics")
                                putExtra(android.content.Intent.EXTRA_TEXT, shareBody)
                            }
                            runCatching {
                                context.startActivity(android.content.Intent.createChooser(sendIntent, "Share Lyrics"))
                            }
                        }, modifier = Modifier.size(if (compactPhone) 36.dp else 44.dp)) { Icon(Icons.Default.Share, contentDescription = "Share lyrics", tint = Color.White) }
                        var lyricsSaved by remember(song.id) { mutableStateOf(false) }
                        IconButton(onClick = {
                            scope.launch {
                                val saved = runCatching { LyricsDownloader.saveForOffline(song) }.getOrNull()
                                if (saved != null) lyricsSaved = true
                                Toast.makeText(context, if (saved != null) "Lyrics saved for offline use" else "Lyrics couldn’t be saved", Toast.LENGTH_SHORT).show()
                            }
                        }, modifier = Modifier.size(if (compactPhone) 36.dp else 44.dp)) {
                            Icon(
                                imageVector = if (lyricsSaved) Icons.Default.CheckCircle else Icons.Default.Download,
                                contentDescription = if (lyricsSaved) "Lyrics saved offline" else "Save lyrics offline",
                                tint = if (lyricsSaved) accent else Color.White
                            )
                        }
                    }
                    if (vm != null && compactPhone) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (romanizationEnabled) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        if (romanizationEnabled) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { vm.toggleRomanization() }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "ABC \u00B7 English Script",
                                    color = if (romanizationEnabled) accent else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (mlTranslationEnabled) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        if (mlTranslationEnabled) accent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.16f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.clickable { vm.toggleLyricsTranslation() },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (mlIsTranslating) {
                                        CircularProgressIndicator(
                                            color = accent,
                                            strokeWidth = 1.8.dp,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = "Translate lyrics",
                                            tint = if (mlTranslationEnabled) accent else Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (mlTranslationEnabled) "Translate \u00B7 ${mlTranslationLang.uppercase(Locale.ROOT)}" else "Translate",
                                        color = if (mlTranslationEnabled) accent else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Choose translation language",
                                    tint = if (mlTranslationEnabled) accent else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { showOfflineTranslationSheet = true }
                                )
                            }
                        }
                    }
                    val activeBannerText = mlTranslationError ?: mlTranslationStatus
                    if (vm != null && mlTranslationEnabled && !activeBannerText.isNullOrBlank()) {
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
                                text = activeBannerText,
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
                                            vm.translateTrackLyrics(song.videoId.ifBlank { song.id }, data.lines)
                                        }
                                        .padding(start = 8.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    LazyColumn(
                        state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = if (wideLayout) 68.dp else 28.dp),
                        verticalArrangement = Arrangement.spacedBy(if (wideLayout) 18.dp else 12.dp)
                    ) {
                        itemsIndexed(displayLines, key = { index, line -> "${song.id}_${line.startMs}_$index" }) { index, line ->
                            val active = index == currentIndex
                            val distanceFromCurrent = if (currentIndex >= 0) abs(index - currentIndex) else 3
                            val lineOpacity = when {
                                active -> 1f
                                distanceFromCurrent == 1 -> 0.66f
                                distanceFromCurrent == 2 -> 0.42f
                                else -> 0.24f
                            }
                            val scale by animateFloatAsState(if (active && animatedHighlight && !karaokeEnabled) 1.02f else 1f, tween(150), label = "lyric-line-scale")
                            @OptIn(ExperimentalFoundationApi::class)
                            val lineModifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .graphicsLayer(scaleX = scale, scaleY = scale)
                                    .graphicsLayer(alpha = lineOpacity)
                                    .combinedClickable(
                                        enabled = line.startMs >= 0L || line.content.isNotBlank(),
                                        onClick = {
                                            if (line.startMs >= 0L) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSeek(line.startMs)
                                            }
                                        },
                                        onLongClick = {
                                            val picked = displayLines
                                                .subList(index, (index + 4).coerceAtMost(displayLines.size))
                                                .map { it.content.trim() }
                                                .filter { it.isNotBlank() }
                                                .take(4)
                                            if (picked.isNotEmpty()) shareCardLines = picked
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            val romanizedText = if (romanizationEnabled) romanizedMap[index] else null
                            val translatedText = if (mlTranslationEnabled) mlTranslatedMap[index] else null
                            Column(modifier = lineModifier) {
                                if (karaokeEnabled && active) {
                                    LyricsTheme(accent) { KaraokeLyricsView(line, position, Modifier.fillMaxWidth()) }
                                } else {
                                    LyricsTheme(accent) { LyricsView(line, active, onSeek, Modifier.fillMaxWidth()) }
                                }
                                AnimatedVisibility(visible = !romanizedText.isNullOrBlank()) {
                                    Text(
                                        text = romanizedText.orEmpty(),
                                        color = accent.copy(alpha = if (active) 0.88f else 0.55f),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.padding(top = 3.dp)
                                    )
                                }
                                AnimatedVisibility(visible = !translatedText.isNullOrBlank()) {
                                    Text(
                                        text = translatedText.orEmpty(),
                                        color = Color.White.copy(alpha = if (active) 0.72f else 0.45f),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOfflineTranslationSheet && vm != null) {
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

    shareCardLines?.let { initialLines ->
        var selectedCount by remember(initialLines) { mutableIntStateOf(initialLines.size.coerceIn(1, 4)) }
        val activeLines = initialLines.take(selectedCount)
        AlertDialog(
            onDismissRequest = { shareCardLines = null },
            containerColor = Color(0xFF10131C),
            title = {
                Text("Share Lyric Card", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.22f), Color(0xFF181C28))))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AsyncImage(
                                model = song.coverUrl,
                                contentDescription = null,
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Column(Modifier.weight(1f)) {
                                Text(song.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            activeLines.forEach { l ->
                                Text(l, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 22.sp)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text("KILO", color = accent.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                        }
                    }
                    if (initialLines.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lines: $selectedCount", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { if (selectedCount > 1) selectedCount-- }, enabled = selectedCount > 1) {
                                    Text("-1", color = accent)
                                }
                                TextButton(onClick = { if (selectedCount < initialLines.size) selectedCount++ }, enabled = selectedCount < initialLines.size) {
                                    Text("+1", color = accent)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val textToRender = activeLines.joinToString("\n")
                        shareCardLines = null
                        scope.launch {
                            val bitmap = withContext(Dispatchers.IO) {
                                val art = loadArtwork(song.coverUrl)
                                LyricsCardGenerator.render(song.title, song.artist, textToRender, accent.toArgb(), art).also { art?.recycle() }
                            }
                            val file = withContext(Dispatchers.IO) { LyricsImageRenderer.save(context, bitmap) }
                            ShareManager.share(context, file, song.id, song.title)
                            bitmap.recycle()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("Share PNG", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { shareCardLines = null }) {
                    Text("Close", color = Color.White.copy(alpha = 0.72f))
                }
            }
        )
    }

    if (showSearchLyricsDialog) {
        SearchLyricsDialog(
            song = song,
            accent = accent,
            onDismiss = { showSearchLyricsDialog = false },
            onLyricsSelected = {
                showSearchLyricsDialog = false
                loading = true
                scope.launch {
                    lyrics = runCatching { LyricsManager.find(song) }.getOrNull()
                    loading = false
                }
            }
        )
    }
}

@Composable
fun SearchLyricsDialog(
    song: SongItemClean,
    accent: Color,
    onDismiss: () -> Unit,
    onLyricsSelected: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val norm = remember(song.id) { com.example.kilo.normalizeLyricsQuery(song.title, song.artist) }
    var titleQuery by remember(song.id) { mutableStateOf(norm.cleanTitle) }
    var artistQuery by remember(song.id) { mutableStateOf(norm.primaryArtist) }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<com.example.kilo.LyricsRepository.LrclibSearchResult>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }

    fun doSearch() {
        scope.launch {
            isSearching = true
            searched = true
            results = com.example.kilo.LyricsRepository.searchLrclib(titleQuery, artistQuery)
            isSearching = false
        }
    }

    LaunchedEffect(Unit) {
        doSearch()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF10131C),
        title = {
            Text("Search / Fix Lyrics", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = titleQuery,
                    onValueChange = { titleQuery = it },
                    label = { Text("Song Title", color = Color.White.copy(alpha = 0.6f)) },
                    singleLine = true,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                androidx.compose.material3.OutlinedTextField(
                    value = artistQuery,
                    onValueChange = { artistQuery = it },
                    label = { Text("Artist Name", color = Color.White.copy(alpha = 0.6f)) },
                    singleLine = true,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { doSearch() },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Search", fontWeight = FontWeight.Bold)
                }

                if (isSearching) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                } else if (results.isEmpty() && searched) {
                    Text("No matching lyrics found.", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(results, key = { _, item -> item.id }) { _, item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable {
                                        val lrc = if (item.isSynced) item.syncedLyrics else item.plainLyrics
                                        val vId = song.videoId.ifBlank { song.id }
                                        com.example.kilo.LyricsRepository.saveManualLyrics(context, vId, lrc)
                                        onLyricsSelected(lrc)
                                    }
                                    .padding(10.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.trackName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(
                                        if (item.isSynced) "Synced" else "Plain",
                                        color = if (item.isSynced) accent else Color.White.copy(alpha = 0.5f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text("${item.artistName} \u00B7 ${item.albumName}", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White.copy(alpha = 0.72f))
            }
        }
    )
}

private fun loadArtwork(url: String): android.graphics.Bitmap? = runCatching {
    when {
        url.startsWith("file:") -> BitmapFactory.decodeFile(android.net.Uri.parse(url).path)
        url.startsWith("http://") || url.startsWith("https://") -> {
            val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            connection.connectTimeout = 3_000
            connection.readTimeout = 3_000
            try { connection.inputStream.use { BitmapFactory.decodeStream(it) } } finally { connection.disconnect() }
        }
        else -> null
    }
}.getOrNull()

private fun formatLyricsTime(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L) / 1_000L)
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

