package com.example.kilo.djmode

import androidx.compose.foundation.background
import com.example.kilo.djmode.Deck
import com.example.kilo.djmode.State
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DjScreen(
    controller: DjModeController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state: State by controller.state.collectAsState()
    val activeDeck: Deck by controller.activeDeck.collectAsState()
    val crossfadeProgress: Float by controller.crossfadeProgress.collectAsState()
    val currentTrackA: String? by controller.currentTrackA.collectAsState()
    val currentTrackB: String? by controller.currentTrackB.collectAsState()
    val nextTrackId: String? by controller.nextTrackId.collectAsState()
    val autoMixEnabled: Boolean by controller.autoMixEnabled.collectAsState()
    val queue: List<DjTrack> by controller.queue.collectAsState()

    // New engine state
    val engineTransition = controller.engineCurrentTransition.collectAsState()
    val engineMixMove = controller.engineCurrentMixMove.collectAsState()
    val engineFxState = controller.engineCurrentFxState.collectAsState()
    val engineCrossfadeMode = controller.engineCrossfadeMode.collectAsState()
    val engineIsPlaying = controller.engineIsPlaying.collectAsState()
    val engineQueue = controller.engineQueue.collectAsState()
    val engineCurrentIndex = controller.engineCurrentIndex.collectAsState()

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("DJ Mode", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    IconButton(onClick = { controller.setAutoMixEnabled(!autoMixEnabled) }) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Auto Mix",
                            tint = if (autoMixEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { cycleCrossfadeMode(controller) }) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "Crossfade Mode: ${engineCrossfadeMode.value.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            )

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Transition info bar
                    if (engineTransition.value != null) {
                        TransitionInfoBar(
                            fit = engineTransition.value!!,
                            mixMove = engineMixMove.value,
                            fxState = engineFxState.value
                        )
                    }

                    // Crossfade progress
                    if (state == State.CROSSFADING || engineTransition.value != null) {
                        LinearProgressIndicator(
                            progress = { crossfadeProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }

                    DeckView(
                        deckName = "Deck A",
                        trackId = currentTrackA,
                        isActive = activeDeck == Deck.A,
                        isPlaying = engineIsPlaying.value && activeDeck == Deck.A,
                        onPlayPause = { controller.togglePlay() },
                        onSkipNext = { controller.crossfadeToNext() }
                    )

                    DeckView(
                        deckName = "Deck B",
                        trackId = nextTrackId ?: currentTrackB,
                        isActive = activeDeck == Deck.B,
                        isPlaying = engineIsPlaying.value && activeDeck == Deck.B,
                        onPlayPause = { controller.togglePlay() },
                        onSkipNext = { controller.crossfadeToNext() }
                    )

                    // Queue with current position indicator
                    val displayQueue = if (engineQueue.value.isNotEmpty()) engineQueue.value else queue
                    val currentIdx = engineCurrentIndex.value
                    if (displayQueue.isNotEmpty()) {
                        QueueView(
                            queue = displayQueue,
                            currentIndex = currentIdx,
                            controller = controller
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TransitionInfoBar(
    fit: TransitionFit,
    mixMove: MixMoveState,
    fxState: TransitionFxState?
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Transition: ${fit.style.key.replace("_", " ").uppercase()}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Length: ${fit.lengthMs}ms • ${if (fit.snap) "Beat-synced" else "Free"} • Confidence: ${(fit.confidence * 100).toInt()}%",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (mixMove.isActive) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Move: ${mixMove.move.key.replace("_", " ").uppercase()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        LinearProgressIndicator(
                            progress = mixMove.progress,
                            modifier = Modifier.width(100.dp).height(4.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DeckView(
    deckName: String,
    trackId: String?,
    isActive: Boolean,
    isPlaying: Boolean = false,
    onPlayPause: () -> Unit = {},
    onSkipNext: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(deckName, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (isPlaying) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Playing", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                }
            }
            Text(trackId ?: "No track loaded", fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onPlayPause) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play/Pause")
                }
                IconButton(onClick = onSkipNext) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next")
                }
            }
        }
    }
}

@Composable
fun QueueView(
    queue: List<DjTrack>,
    currentIndex: Int,
    controller: DjModeController,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth().height(200.dp).padding(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Queue (${queue.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Current: ${currentIndex + 1}/${queue.size}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(queue) { item ->
                    val isCurrent = queue.indexOf(item) == currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            if (isCurrent) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Current", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp).size(16.dp))
                            }
                            Text(item.id, fontSize = 14.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal)
                        }
                        IconButton(onClick = { controller.removeFromQueue(item.id) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

private fun cycleCrossfadeMode(controller: DjModeController) {
    val current = controller.crossfadeMode.value
    val next = when (current) {
        CrossfadeMode.AUTO -> CrossfadeMode.ASSISTED
        CrossfadeMode.ASSISTED -> CrossfadeMode.MANUAL
        CrossfadeMode.MANUAL -> CrossfadeMode.AUTO
        else -> CrossfadeMode.AUTO
    }
    controller.setCrossfadeMode(next)
}