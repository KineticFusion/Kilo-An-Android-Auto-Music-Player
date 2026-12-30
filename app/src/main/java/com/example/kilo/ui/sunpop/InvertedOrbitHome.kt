package com.example.kilo.ui.sunpop

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.kilo.companion.SongItemClean
import com.example.kilo.ui.LocalTourAnchorRegistry
import com.example.kilo.ui.TourTargetKey
import com.example.kilo.ui.registerTourTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * KILO v3.9.0 — 3 Selectable App Layout Presets:
 * 1. INVERTED_ORBIT (New #1 — Reverse Hierarchy + Expandable Right/Left Spine Rail)
 * 2. CLASSIC_SUNPOP (New #2 — Sunpop Reference Plaza + Floating Capsule Dock)
 * 3. ORIGINAL_KILO  (Classic v3.8.1 KILO Home layout)
 */
enum class HomeOrbitPreset(val label: String, val subtitle: String) {
    INVERTED_ORBIT("Inverted Orbit", "New · Thumb-First + Expandable Rail"),
    CLASSIC_SUNPOP("Classic Sunpop", "New · Reference Plaza + Bottom Dock"),
    ORIGINAL_KILO("Original KILO", "Classic · Previous v3.8.1 Layout")
}

object InvertedOrbitManager {
    private const val PREFS = "kilo_inverted_orbit_v2"
    private const val KEY_PRESET = "home_preset"
    private const val KEY_RAIL_LEFT = "spine_rail_left"
    private const val KEY_RAIL_EXPANDED = "spine_rail_expanded"

    private val _preset = MutableStateFlow(HomeOrbitPreset.INVERTED_ORBIT)
    val preset: StateFlow<HomeOrbitPreset> = _preset.asStateFlow()

    private val _railOnLeft = MutableStateFlow(false)
    val railOnLeft: StateFlow<Boolean> = _railOnLeft.asStateFlow()

    private val _railExpanded = MutableStateFlow(true)
    val railExpanded: StateFlow<Boolean> = _railExpanded.asStateFlow()

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = p.getString(KEY_PRESET, HomeOrbitPreset.INVERTED_ORBIT.name)
        _preset.value = HomeOrbitPreset.entries.firstOrNull { it.name == raw } ?: HomeOrbitPreset.INVERTED_ORBIT
        _railOnLeft.value = p.getBoolean(KEY_RAIL_LEFT, false)
        _railExpanded.value = p.getBoolean(KEY_RAIL_EXPANDED, true)
    }

    fun setPreset(context: Context, preset: HomeOrbitPreset) {
        _preset.value = preset
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_PRESET, preset.name).apply()
    }

    fun setRailOnLeft(context: Context, onLeft: Boolean) {
        _railOnLeft.value = onLeft
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_RAIL_LEFT, onLeft).apply()
    }

    fun setRailExpanded(context: Context, expanded: Boolean) {
        _railExpanded.value = expanded
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_RAIL_EXPANDED, expanded).apply()
    }
}

/** 4 core navigation tabs on the expandable Spine Rail (matches Home, Explore, Library, You). */
enum class OrbitSpineTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    EXPLORE("Explore", Icons.Rounded.Explore),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    YOU("You", Icons.Rounded.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvertedOrbitHomeScreen(
    activeSong: SongItemClean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    greetingLabel: String,
    sparkBadge: String,
    recentSongs: List<SongItemClean>,
    mixSongs: List<SongItemClean>,
    sparkSongs: List<SongItemClean>,
    queueSongs: List<SongItemClean> = emptyList(),
    railOnLeft: Boolean,
    railExpanded: Boolean = true,
    palette: SunpopPalette = LocalSunpopPalette.current,
    onPlaySong: (SongItemClean, List<SongItemClean>) -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpandPlayer: () -> Unit,
    onSearchClick: () -> Unit,
    onSparkClick: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenYou: () -> Unit = {},
    onOpenThemes: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onMoodClick: (String) -> Unit = {},
    onToggleRailSide: (Boolean) -> Unit,
    onToggleRailExpanded: (Boolean) -> Unit = {},
    onSelectPreset: (HomeOrbitPreset) -> Unit = {},
    onSwitchToClassic: () -> Unit,
    songMenu: @Composable (SongItemClean) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val metrics = rememberSunpopAdaptiveMetrics()
    var showQuickHub by remember { mutableStateOf(false) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var activeRailTab by remember { mutableStateOf(OrbitSpineTab.HOME) }
    val clockText = remember {
        SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
    }
    val fmt: (Long) -> String = { ms ->
        val s = (ms / 1000L).coerceAtLeast(0L)
        "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val ceilingAlpha by remember {
        derivedStateOf {
            if (showToolsMenu || listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40) 1f
            else if (listState.firstVisibleItemIndex > 0) 0.25f
            else (1f - (listState.firstVisibleItemScrollOffset / 240f)).coerceIn(0.25f, 1f)
        }
    }

    val spineRail: @Composable () -> Unit = {
        InvertedOrbitSpineRail(
            activeTab = activeRailTab,
            expanded = railExpanded,
            railOnLeft = railOnLeft,
            palette = palette,
            onToggleExpanded = { onToggleRailExpanded(!railExpanded) },
            onTabSelected = { tab ->
                activeRailTab = tab
                when (tab) {
                    OrbitSpineTab.HOME -> Unit
                    OrbitSpineTab.EXPLORE -> onOpenExplore()
                    OrbitSpineTab.LIBRARY -> onOpenLibrary()
                    OrbitSpineTab.YOU -> onOpenYou()
                }
            }
        )
    }

    val mainColumn: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp, start = metrics.horizontalPad, end = metrics.horizontalPad - 2.dp),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
            ) {
                // 1. CEILING WHISPER + COMPACT RECENTLY PLAYED STRIP
                item(key = "orbit_ceiling") {
                    Column(
                        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = ceilingAlpha },
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).sunpopBounceClick(onExpandPlayer)
                            ) {
                                SunpopSpinningGlyph(palette = palette, size = 24.dp)
                                Text(
                                    text = greetingLabel.ifBlank { "Good afternoon" },
                                    color = palette.mutedInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (showToolsMenu) palette.ctaFill else palette.glassFill)
                                        .border(1.dp, if (showToolsMenu) palette.ctaFill else palette.rimBottom, RoundedCornerShape(999.dp))
                                        .sunpopBounceClick { showToolsMenu = !showToolsMenu }
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        if (showToolsMenu) "Tools ▾" else "Tools ▸",
                                        color = if (showToolsMenu) contrastOnColor(palette.ctaFill) else palette.ink,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                Text(
                                    text = clockText,
                                    color = palette.mutedInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                        if (showToolsMenu) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(palette.elevated)
                                    .border(1.2.dp, palette.rimBottom, RoundedCornerShape(20.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "QUICK TOOLS",
                                    color = palette.mutedInk,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.9.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        Triple("Trip Builder", 0, { onMoodClick("Road Trip") }),
                                        Triple("Mix Creator", 1, onSparkClick),
                                        Triple("Share Profile", 2, onOpenYou)
                                    ).forEach { (label, idx, action) ->
                                        val tint = SunpopDeckColors.pick(idx)
                                        val onTint = contrastOnColor(tint)
                                        SunpopToyButton(
                                            onClick = { showToolsMenu = false; action() },
                                            fillColor = tint,
                                            lipColor = tint.copy(red = tint.red * 0.72f, green = tint.green * 0.72f, blue = tint.blue * 0.72f),
                                            lipHeight = 2.dp,
                                            shadowElevation = 4.dp,
                                            modifier = Modifier.weight(1f).height(38.dp)
                                        ) {
                                            Text(label, color = onTint, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        Triple("15 Themes", 3, onOpenThemes),
                                        Triple("Refresh", 4, onRefresh),
                                        Triple("Settings", 5, onOpenSettings)
                                    ).forEach { (label, idx, action) ->
                                        val tint = SunpopDeckColors.pick(idx)
                                        val onTint = contrastOnColor(tint)
                                        SunpopToyButton(
                                            onClick = { showToolsMenu = false; action() },
                                            fillColor = tint,
                                            lipColor = tint.copy(red = tint.red * 0.72f, green = tint.green * 0.72f, blue = tint.blue * 0.72f),
                                            lipHeight = 2.dp,
                                            shadowElevation = 4.dp,
                                            modifier = Modifier.weight(1f).height(38.dp)
                                        ) {
                                            Text(label, color = onTint, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                        if (recentSongs.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentSongs.take(10).forEach { s ->
                                    Row(
                                        modifier = Modifier
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(palette.glassFill)
                                            .border(1.dp, palette.rimBottom, RoundedCornerShape(999.dp))
                                            .sunpopBounceClick { onPlaySong(s, recentSongs) }
                                            .padding(start = 5.dp, end = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        AsyncImage(
                                            model = s.coverUrl,
                                            contentDescription = s.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Text(
                                            s.title,
                                            color = palette.ink,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. UPPER-MIDDLE SCAN ZONE: WIDE FANNED OVERLAPPING 01–06 MIX DECK
                item(key = "orbit_fanned_mixes") {
                    val deckSongs = mixSongs.take(6)
                    if (deckSongs.isNotEmpty()) {
                        OrbitFannedMixDeck(
                            songs = deckSongs,
                            palette = palette,
                            onPlaySong = { s -> onPlaySong(s, deckSongs) }
                        )
                    }
                }

                // 3. DEAD CENTER EYE-LEVEL: SPARK DISCOVERY (4+1) BENTO
                item(key = "orbit_spark_bento") {
                    val pool = sparkSongs.ifEmpty { mixSongs }.take(3)
                    if (pool.size >= 3) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "SPARK DISCOVERY",
                                    color = palette.mutedInk,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.9.sp
                                )
                                SunpopSparkBadge(
                                    label = "4+1",
                                    palette = palette,
                                    modifier = Modifier.marioPop(idleBob = true, bobAmplitudeDp = 1.8f, bobDurationMs = 2000),
                                    onClick = onSparkClick
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().height(136.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SunpopGlassSurface(
                                    palette = palette,
                                    shape = RoundedCornerShape(22.dp),
                                    shadowElevation = 7.dp,
                                    modifier = Modifier
                                        .weight(1.12f)
                                        .fillMaxSize()
                                        .sunpopBounceClick { onPlaySong(pool[0], sparkSongs.ifEmpty { mixSongs }) }
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        AsyncImage(
                                            model = pool[0].coverUrl,
                                            contentDescription = pool[0].title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            Modifier.fillMaxSize().background(
                                                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                                            )
                                        )
                                        Text(
                                            pool[0].title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pool.drop(1).forEach { s ->
                                        SunpopGlassSurface(
                                            palette = palette,
                                            shape = RoundedCornerShape(16.dp),
                                            shadowElevation = 4.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .sunpopBounceClick { onPlaySong(s, sparkSongs.ifEmpty { mixSongs }) }
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AsyncImage(
                                                    model = s.coverUrl,
                                                    contentDescription = s.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                                )
                                                Text(
                                                    s.title,
                                                    color = palette.ink,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. SPEED DIAL 2×2 PILLS
                item(key = "orbit_speed_dial") {
                    val dial = (recentSongs + mixSongs).distinctBy { it.id }.take(4)
                    if (dial.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                "SPEED DIAL",
                                color = palette.mutedInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp
                            )
                            dial.chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { s ->
                                        SunpopGlassSurface(
                                            palette = palette,
                                            shape = RoundedCornerShape(16.dp),
                                            shadowElevation = 4.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .sunpopBounceClick { onPlaySong(s, dial) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AsyncImage(
                                                    model = s.coverUrl,
                                                    contentDescription = s.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                                )
                                                Text(
                                                    s.title,
                                                    color = palette.ink,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 5. FILL THE FEED: QUICK MOOD ARCADE CHIPS (Mario-bouncy!)
                item(key = "orbit_quick_moods") {
                    val moods = listOf("Night Drive", "Workout", "Focus", "Chill", "Road Trip", "Party")
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            "QUICK VIBES",
                            color = palette.mutedInk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.9.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            moods.forEachIndexed { idx, mood ->
                                val tint = SunpopDeckColors.pick(idx)
                                val onTint = contrastOnColor(tint)
                                SunpopToyButton(
                                    onClick = { onMoodClick(mood) },
                                    fillColor = tint,
                                    lipColor = tint.copy(red = tint.red * 0.72f, green = tint.green * 0.72f, blue = tint.blue * 0.72f),
                                    lipHeight = 3.dp,
                                    shadowElevation = 5.dp,
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text(
                                        mood,
                                        color = onTint,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. FILL THE FEED: MADE FOR YOU · DISCOVERY CARDS (Color-Blocked 2-Column Grid)
                item(key = "orbit_discovery_grid") {
                    val cards = (sparkSongs + mixSongs + recentSongs).distinctBy { it.id }.drop(3).take(6)
                    if (cards.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "FRESH PICKS · SPARK FEED",
                                    color = palette.mutedInk,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.9.sp
                                )
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.ctaFill,
                                    modifier = Modifier.size(14.dp).marioPop(idleBob = true, bobAmplitudeDp = 2f, bobDurationMs = 1700)
                                )
                            }
                            cards.chunked(2).forEachIndexed { rIdx, pair ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    pair.forEachIndexed { cIdx, s ->
                                        val idx = rIdx * 2 + cIdx
                                        val frame = palette.mixFrames.getOrElse(idx % palette.mixFrames.size) {
                                            SunpopMixFrame(palette.ctaFill, palette.accentPrimary)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(106.dp)
                                                .shadow(7.dp, RoundedCornerShape(20.dp), ambientColor = frame.start.copy(alpha = 0.38f))
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(Brush.linearGradient(listOf(frame.start, frame.end)))
                                                .border(2.dp, Color.White.copy(alpha = 0.72f), RoundedCornerShape(20.dp))
                                                .sunpopBounceClick { onPlaySong(s, cards) }
                                                .padding(9.dp)
                                        ) {
                                            Row(
                                                Modifier.fillMaxSize(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AsyncImage(
                                                    model = s.coverUrl,
                                                    contentDescription = s.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(60.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                                                )
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    val cardInk = contrastOnColor(frame.start)
                                                    Box(
                                                        Modifier
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(cardInk.copy(alpha = 0.16f))
                                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                                    ) {
                                                        Text(
                                                            if (idx % 2 == 0) "SPARK" else "CORE",
                                                            color = cardInk,
                                                            fontSize = 7.sp,
                                                            fontWeight = FontWeight.Black
                                                        )
                                                    }
                                                    Text(
                                                        s.title,
                                                        color = cardInk,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        s.artist,
                                                        color = cardInk.copy(alpha = 0.85f),
                                                        fontSize = 9.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 6B. JUMP BACK IN — SPOTIFY-STYLE SQUARE ALBUM CAROUSEL
                item(key = "orbit_jump_back_in") {
                    val jumpSongs = (recentSongs + queueSongs + mixSongs).distinctBy { it.id }.take(10)
                    if (jumpSongs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "JUMP BACK IN",
                                color = palette.mutedInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                jumpSongs.forEach { s ->
                                    val cardSq = if (metrics.screenClass.contains("Phone")) 108.dp else 126.dp
                                    Column(
                                        modifier = Modifier
                                            .width(cardSq)
                                            .sunpopBounceClick { onPlaySong(s, jumpSongs) },
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(cardSq)
                                                .shadow(6.dp, RoundedCornerShape(20.dp), ambientColor = palette.ctaFill.copy(alpha = 0.2f))
                                                .clip(RoundedCornerShape(20.dp))
                                                .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
                                        ) {
                                            AsyncImage(
                                                model = s.coverUrl,
                                                contentDescription = s.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(7.dp)
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.ctaFill),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PlayArrow,
                                                    contentDescription = "Play",
                                                    tint = contrastOnColor(palette.ctaFill),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Text(s.title, color = palette.ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(s.artist, color = palette.mutedInk, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                // 6C. TOP PICKS POSTER ROW — NETFLIX TOP-10 STYLE 3:4 CARDS
                item(key = "orbit_trending_5_categories") {
                    val trendingCategories = listOf(
                        "Trending Songs" to "Currently hot right now",
                        "Trending Artists" to "Most played this week",
                        "Viral & Rising" to "Breakout tracks",
                        "Trending This Week" to "Fresh weekly charts",
                        "Top Global Charts" to "Global & local hits"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "TRENDING NOW · 5 CHARTS",
                            color = palette.mutedInk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.9.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            trendingCategories.forEachIndexed { idx, (label, sub) ->
                                val frame = palette.mixFrames.getOrElse(idx % palette.mixFrames.size) {
                                    SunpopMixFrame(palette.ctaFill, palette.accentPrimary)
                                }
                                val onChip = contrastOnColor(frame.start)
                                SunpopCartridgeTile(
                                    tint = frame.start,
                                    shape = RoundedCornerShape(18.dp),
                                    lipHeight = 3.dp,
                                    modifier = Modifier
                                        .width(138.dp)
                                        .height(66.dp)
                                        .sunpopBounceClick { onMoodClick(label) }
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "0${idx + 1} · TRENDING",
                                            color = onChip.copy(alpha = 0.82f),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        Column {
                                            Text(label, color = onChip, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(sub, color = onChip.copy(alpha = 0.85f), fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6C. TOP PICKS POSTER ROW — NETFLIX TOP-10 STYLE 3:4 CARDS
                item(key = "orbit_top_picks_posters") {
                    val posters = (mixSongs + sparkSongs + recentSongs).distinctBy { it.id }.take(8)
                    if (posters.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "TOP PICKS FOR YOU",
                                color = palette.mutedInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                posters.forEachIndexed { idx, s ->
                                    val frame = palette.mixFrames.getOrElse(idx % palette.mixFrames.size) {
                                        SunpopMixFrame(palette.ctaFill, palette.accentPrimary)
                                    }
                                    val badgeInk = contrastOnColor(frame.start)
                                    val posterW = if (metrics.screenClass.contains("Phone")) 106.dp else 124.dp
                                    val posterH = if (metrics.screenClass.contains("Phone")) 146.dp else 166.dp
                                    Box(
                                        modifier = Modifier
                                            .width(posterW)
                                            .height(posterH)
                                            .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = frame.start.copy(alpha = 0.35f))
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(Brush.verticalGradient(listOf(frame.start, frame.end)))
                                            .border(2.5.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
                                            .sunpopBounceClick { onPlaySong(s, posters) }
                                            .padding(6.dp)
                                    ) {
                                        AsyncImage(
                                            model = s.coverUrl,
                                            contentDescription = s.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(bottom = 36.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(4.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(frame.start)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                (idx + 1).toString().padStart(2, '0'),
                                                color = badgeInk,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(s.title, color = badgeInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(s.artist, color = badgeInk.copy(alpha = 0.85f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6D. ARTISTS IN ROTATION — CIRCULAR AVATAR STRIP
                item(key = "orbit_artists_rotation") {
                    val artistPool = (recentSongs + mixSongs + sparkSongs)
                        .filter { it.artist.isNotBlank() }
                        .distinctBy { it.artist.trim().lowercase() }
                        .take(10)
                    if (artistPool.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "ARTISTS IN ROTATION",
                                color = palette.mutedInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                artistPool.forEach { s ->
                                    val isPhone = metrics.screenClass.contains("Phone")
                                    Column(
                                        modifier = Modifier
                                            .width(if (isPhone) 64.dp else 74.dp)
                                            .sunpopBounceClick { onPlaySong(s, artistPool) },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        AsyncImage(
                                            model = s.coverUrl,
                                            contentDescription = s.artist,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(if (isPhone) 54.dp else 64.dp)
                                                .clip(CircleShape)
                                                .border(2.5.dp, Color.White, CircleShape)
                                        )
                                        Text(
                                            s.artist.substringBefore(",").trim(),
                                            color = palette.ink,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 7. FILL THE FEED: UP NEXT / LISTEN AGAIN LIST (Mario-bouncy rows!)
                item(key = "orbit_up_next_feed") {
                    val upNext = (queueSongs + mixSongs + recentSongs).distinctBy { it.id }.take(8)
                    if (upNext.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                "UP NEXT & ROTATION",
                                color = palette.mutedInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp
                            )
                            upNext.forEach { s ->
                                val isCurrent = s.id == activeSong.id && activeSong.id.isNotBlank()
                                SunpopGlassSurface(
                                    palette = palette,
                                    shape = RoundedCornerShape(16.dp),
                                    shadowElevation = if (isCurrent) 6.dp else 2.dp,
                                    fillOverride = if (isCurrent) palette.ctaFill.copy(alpha = 0.14f) else palette.glassFill,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .sunpopBounceClick { onPlaySong(s, upNext) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AsyncImage(
                                            model = s.coverUrl,
                                            contentDescription = s.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                s.title,
                                                color = if (isCurrent) palette.ctaFill else palette.ink,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                s.artist,
                                                color = palette.mutedInk,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            if (isCurrent && isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play",
                                            tint = palette.ctaFill,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .then(
                                                    if (isCurrent && isPlaying) Modifier.marioPop(idleBob = true, bobAmplitudeDp = 2f, bobDurationMs = 900)
                                                    else Modifier
                                                )
                                        )
                                        songMenu(s)
                                    }
                                }
                            }
                        }
                    }
                }
                // 8. KEEP EXPLORING — MEDIA-APP FOOTER CARTRIDGES
                item(key = "orbit_keep_exploring") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val c1 = palette.mixFrames.getOrElse(0) { SunpopMixFrame(palette.ctaFill, palette.accentPrimary) }
                        val c2 = palette.mixFrames.getOrElse(2) { SunpopMixFrame(palette.accentTertiary, palette.ctaFill) }
                        SunpopCartridgeTile(
                            tint = c1.start,
                            shape = RoundedCornerShape(20.dp),
                            lipHeight = 4.dp,
                            modifier = Modifier.weight(1f).height(76.dp).sunpopBounceClick(onSparkClick)
                        ) {
                            val on1 = contrastOnColor(c1.start)
                            Column(
                                Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = on1, modifier = Modifier.size(18.dp))
                                Text("Endless Spark", color = on1, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                        }
                        SunpopCartridgeTile(
                            tint = c2.start,
                            shape = RoundedCornerShape(20.dp),
                            lipHeight = 4.dp,
                            modifier = Modifier.weight(1f).height(76.dp).sunpopBounceClick(onOpenExplore)
                        ) {
                            val on2 = contrastOnColor(c2.start)
                            Column(
                                Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Icon(Icons.Rounded.Explore, contentDescription = null, tint = on2, modifier = Modifier.size(18.dp))
                                Text("Explore 12 Hubs", color = on2, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // PINNED LOWER THUMB ZONE: MERGED NOW SPINNING STAGE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OrbitMergedNowSpinningStage(
                    song = activeSong,
                    isPlaying = isPlaying,
                    progress = progress,
                    timeText = "${fmt(positionMs)} / ${fmt(durationMs)}",
                    palette = palette,
                    onExpand = onExpandPlayer,
                    onTogglePlay = onTogglePlay,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    songMenu = { if (activeSong.id.isNotBlank()) songMenu(activeSong) }
                )
                OrbitFloorOmnibox(
                    palette = palette,
                    onLogoClick = { showQuickHub = true },
                    onSearchClick = onSearchClick,
                    onSparkClick = onSparkClick
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (railOnLeft) {
            spineRail()
            mainColumn(Modifier.weight(1f))
        } else {
            mainColumn(Modifier.weight(1f))
            spineRail()
        }
    }

    if (showQuickHub) {
        ModalBottomSheet(
            onDismissRequest = { showQuickHub = false },
            containerColor = palette.canvas,
            contentColor = palette.ink,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SunpopSpinningGlyph(palette = palette, size = 28.dp)
                    Column {
                        Text("KILO Quick Hub", color = palette.ink, fontSize = 19.sp, fontWeight = FontWeight.Black)
                        Text("${palette.spec.number} · ${palette.spec.title}", color = palette.mutedInk, fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickHubTile(Icons.Rounded.Palette, "15 Themes", palette, Modifier.weight(1f)) {
                        showQuickHub = false; onOpenThemes()
                    }
                    QuickHubTile(Icons.Rounded.Refresh, "Refresh", palette, Modifier.weight(1f)) {
                        showQuickHub = false; onRefresh()
                    }
                    QuickHubTile(Icons.Rounded.Settings, "Settings", palette, Modifier.weight(1f)) {
                        showQuickHub = false; onOpenSettings()
                    }
                }
                Text("APP LAYOUT (3 PRESETS)", color = palette.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeOrbitPreset.entries.forEach { preset ->
                        val active = preset == HomeOrbitPreset.INVERTED_ORBIT
                        val ctaInk = contrastOnColor(palette.ctaFill)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) palette.ctaFill else palette.glassFill)
                                .border(1.dp, if (active) palette.ctaFill else palette.rimBottom, RoundedCornerShape(14.dp))
                                .sunpopBounceClick {
                                    showQuickHub = false
                                    onSelectPreset(preset)
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                preset.label,
                                color = if (active) ctaInk else palette.ink,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.glassFill)
                        .border(1.dp, palette.rimBottom, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = palette.ctaFill)
                        Text("Spine Rail on Left (Left-Handed)", color = palette.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Switch(checked = railOnLeft, onCheckedChange = onToggleRailSide)
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun QuickHubTile(
    icon: ImageVector,
    label: String,
    palette: SunpopPalette,
    modifier: Modifier,
    onClick: () -> Unit
) {
    SunpopGlassSurface(
        palette = palette,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 4.dp,
        modifier = modifier.sunpopBounceClick(onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = palette.ctaFill, modifier = Modifier.size(22.dp))
            Text(label, color = palette.ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/**
 * Full-width adaptive fanned overlapping 01–06 Mix Deck.
 */
@Composable
private fun OrbitFannedMixDeck(
    songs: List<SongItemClean>,
    palette: SunpopPalette,
    onPlaySong: (SongItemClean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val fanMetrics = rememberSunpopAdaptiveMetrics()
    var focusedIdx by remember { mutableIntStateOf(0) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("MIXES FOR YOU", color = palette.mutedInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp)
            Text(
                "0${(focusedIdx + 1).coerceIn(1, songs.size)} / 0${songs.size}",
                color = palette.ctaFill,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(fanMetrics.mixCardHeight + 16.dp)
                .pointerInput(songs.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = { dragAccum = 0f },
                        onHorizontalDrag = { _, delta ->
                            dragAccum += delta
                            if (abs(dragAccum) > 48f) {
                                val next = (focusedIdx + if (dragAccum < 0) 1 else -1).coerceIn(0, songs.lastIndex)
                                if (next != focusedIdx) {
                                    focusedIdx = next
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                dragAccum = 0f
                            }
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val cardW = fanMetrics.mixCardWidth
            val avail = (maxWidth - cardW - 6.dp).coerceAtLeast(36.dp)
            val stepDp = if (songs.size > 1) avail / (songs.size - 1) else 0.dp
            songs.forEachIndexed { idx, s ->
                val isFocused = idx == focusedIdx
                val frame = palette.mixFrames.getOrElse(idx) { SunpopMixFrame(palette.ctaFill, palette.accentPrimary) }
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1.06f else 0.92f,
                    animationSpec = spring(dampingRatio = 0.40f, stiffness = 460f),
                    label = "fanScale$idx"
                )
                val rot by animateFloatAsState(
                    targetValue = if (isFocused) 0f else ((idx - focusedIdx) * 2.5f).coerceIn(-6f, 6f),
                    animationSpec = spring(dampingRatio = 0.48f, stiffness = 440f),
                    label = "fanRot$idx"
                )
                val liftY by animateFloatAsState(
                    targetValue = if (isFocused) -6f else 6f,
                    animationSpec = spring(dampingRatio = 0.40f, stiffness = 460f),
                    label = "fanY$idx"
                )
                Box(
                    modifier = Modifier
                        .offset { IntOffset((stepDp * idx).roundToPx(), liftY.dp.roundToPx()) }
                        .zIndex(if (isFocused) 20f else (10f - abs(idx - focusedIdx)))
                        .size(width = cardW, height = fanMetrics.mixCardHeight)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rot
                        }
                        .shadow(if (isFocused) 12.dp else 5.dp, RoundedCornerShape(18.dp), ambientColor = frame.start.copy(alpha = 0.45f))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(frame.start, frame.end)))
                        .border(4.dp, Color.White.copy(alpha = if (isFocused) 0.96f else 0.68f), RoundedCornerShape(18.dp))
                        .sunpopBounceClick {
                            if (isFocused) onPlaySong(s) else focusedIdx = idx
                        }
                        .padding(6.dp)
                ) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            AsyncImage(
                                model = s.coverUrl,
                                contentDescription = s.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                            )
                            Box(
                                Modifier.align(Alignment.TopStart).padding(4.dp).clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.48f)).padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(String.format("%02d", idx + 1), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(s.title, color = contrastOnColor(frame.start), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun OrbitMergedNowSpinningStage(
    song: SongItemClean,
    isPlaying: Boolean,
    progress: Float,
    timeText: String,
    palette: SunpopPalette,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    songMenu: @Composable () -> Unit = {}
) {
    val ctaInk = contrastOnColor(palette.ctaFill)
    val tourRegistry = LocalTourAnchorRegistry.current
    SunpopGlassSurface(
        palette = palette,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .registerTourTarget(tourRegistry, TourTargetKey.MINI_PLAYER_KARAOKE)
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount < -18f) onExpand()
                }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().sunpopBounceClick(onExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val stageMetrics = rememberSunpopAdaptiveMetrics()
                SunpopStickerCover(
                    imageUrl = song.coverUrl,
                    contentDescription = song.title,
                    size = stageMetrics.nowSpinningCover,
                    palette = palette,
                    tiltDegrees = -3f,
                    showPeekingDisc = true,
                    borderWidth = 3.dp,
                    cornerRadius = 16.dp,
                    modifier = Modifier.marioPop(idleBob = isPlaying, bobAmplitudeDp = 2.2f, bobDurationMs = 1800)
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .background(palette.ctaFill.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            "NOW SPINNING",
                            color = palette.ctaFill,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.7.sp
                        )
                    }
                    Text(
                        song.title.ifBlank { "Tap a song to spin" },
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        song.artist.ifBlank { "Tap here for full deck, Sing & Lyrics" },
                        color = palette.mutedInk,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                songMenu()
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(palette.canvas)
                        .border(1.dp, palette.rimBottom, CircleShape).sunpopBounceClick(onPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = palette.ink, modifier = Modifier.size(20.dp))
                }
                SunpopToyButton(
                    onClick = onTogglePlay,
                    fillColor = palette.ctaFill,
                    lipColor = palette.ctaLip,
                    lipHeight = 3.dp,
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress)
                                .background(Color.White.copy(alpha = 0.18f))
                        )
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = ctaInk,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = timeText,
                                color = ctaInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(palette.canvas)
                        .border(1.dp, palette.rimBottom, CircleShape).sunpopBounceClick(onNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = palette.ink, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun OrbitFloorOmnibox(
    palette: SunpopPalette,
    onLogoClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSparkClick: () -> Unit
) {
    SunpopGlassSurface(
        palette = palette,
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 8.dp,
        fillOverride = palette.spec.cardColor.copy(alpha = palette.spec.dockAlpha),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.sunpopBounceClick(onLogoClick)) {
                SunpopSpinningGlyph(palette = palette, size = 34.dp)
            }
            Row(
                modifier = Modifier.weight(1f).sunpopBounceClick(onSearchClick).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = palette.mutedInk, modifier = Modifier.size(17.dp))
                Text(
                    "Search songs, artists...",
                    color = palette.mutedInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SunpopSparkBadge(
                label = "SPARK",
                palette = palette,
                modifier = Modifier.marioPop(idleBob = true, bobAmplitudeDp = 1.4f, bobDurationMs = 2100),
                onClick = onSparkClick
            )
        }
    }
}

/**
 * Expandable / Minimizable Frosted Vertical Spine Rail holding Home, Explore, Library, You.
 * Includes a crisp toggle chevron and gentle Mario-bounce moving icons.
 */
@Composable
fun InvertedOrbitSpineRail(
    activeTab: OrbitSpineTab,
    expanded: Boolean,
    railOnLeft: Boolean,
    palette: SunpopPalette,
    onToggleExpanded: () -> Unit,
    onTabSelected: (OrbitSpineTab) -> Unit
) {
    val railWidth by animateDpAsState(
        targetValue = if (expanded) rememberSunpopAdaptiveMetrics().railExpandedWidth else rememberSunpopAdaptiveMetrics().railCollapsedWidth,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 420f),
        label = "spineRailWidth"
    )
    val inf = rememberInfiniteTransition(label = "railIconBounce")
    val activeBob by inf.animateFloat(
        initialValue = -1.8f,
        targetValue = 1.8f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "activeTabBob"
    )
    val toggleIcon = when {
        railOnLeft && expanded -> Icons.Rounded.ChevronLeft
        railOnLeft && !expanded -> Icons.Rounded.ChevronRight
        !railOnLeft && expanded -> Icons.Rounded.ChevronRight
        else -> Icons.Rounded.ChevronLeft
    }

    val tourRegistry = LocalTourAnchorRegistry.current
    Column(
        modifier = Modifier
            .width(railWidth)
            .fillMaxHeight()
            .padding(vertical = 10.dp, horizontal = if (expanded) 4.dp else 2.dp)
            .registerTourTarget(tourRegistry, TourTargetKey.BOTTOM_DOCK)
            .clip(RoundedCornerShape(26.dp))
            .background(palette.spec.cardColor.copy(alpha = palette.spec.dockAlpha))
            .border(1.dp, palette.rimTop, RoundedCornerShape(26.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Expand / Minimize Pill Handle
        Box(
            modifier = Modifier
                .size(if (expanded) 30.dp else 24.dp)
                .clip(CircleShape)
                .background(palette.dockActive.copy(alpha = 0.65f))
                .sunpopBounceClick(onToggleExpanded),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = toggleIcon,
                contentDescription = if (expanded) "Minimize navigation rail" else "Expand navigation rail",
                tint = palette.dockBar,
                modifier = Modifier.size(if (expanded) 18.dp else 16.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .systemGestureExclusion(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OrbitSpineTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val tourKey = when (tab) {
                        OrbitSpineTab.HOME -> TourTargetKey.TAB_HOME
                        OrbitSpineTab.EXPLORE -> TourTargetKey.TAB_EXPLORE
                        OrbitSpineTab.LIBRARY -> TourTargetKey.TAB_LIBRARY
                        OrbitSpineTab.YOU -> TourTargetKey.TAB_YOU
                    }
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .registerTourTarget(tourRegistry, tourKey)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) palette.dockActive else Color.Transparent)
                            .border(
                                if (selected) 1.dp else 0.dp,
                                if (selected) palette.dockBar.copy(alpha = 0.30f) else Color.Transparent,
                                RoundedCornerShape(18.dp)
                            )
                            .sunpopBounceClick { onTabSelected(tab) }
                            .padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) palette.dockBar else palette.mutedInk,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    if (selected && palette.config.motionPreset.allowBounce) {
                                        translationY = activeBob.dp.toPx()
                                    }
                                }
                        )
                        Text(
                            tab.label,
                            color = if (selected) palette.dockBar else palette.mutedInk,
                            fontSize = 8.sp,
                            fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
