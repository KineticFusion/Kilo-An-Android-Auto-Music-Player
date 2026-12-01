package com.example.kilo.karaoke

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Real-time karaoke controls (PRD Pillar B / Phase 2.7):
 * independent **Vocal Volume** `0%-100%`, **Key/Pitch Shift** `-6..+6` semitones,
 * **Sync Offset** `-2000ms..+2000ms` for lyrics alignment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KaraokeControlsSheet(
    onDismiss: () -> Unit,
    vocalVolume: Float = 0.0f,
    pitchSemitones: Int = 0,
    syncOffsetMs: Int = 0,
    onVocalVolumeChange: (Float) -> Unit = {},
    onPitchChange: (Int) -> Unit = {},
    onSyncOffsetChange: (Int) -> Unit = {}
) {
    var vocal by remember(vocalVolume) { mutableFloatStateOf(vocalVolume.coerceIn(0f, 1f)) }
    var pitch by remember(pitchSemitones) { mutableIntStateOf(pitchSemitones.coerceIn(-6, 6)) }
    var sync by remember(syncOffsetMs) { mutableIntStateOf(syncOffsetMs.coerceIn(-2000, 2000)) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("Karaoke", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth()) {
                Text("Vocal Volume", modifier = Modifier.weight(1f))
                Text("${(vocal * 100).roundToInt()}%")
            }
            Slider(
                value = vocal, onValueChange = { vocal = it; onVocalVolumeChange(it) },
                valueRange = 0f..1f, steps = 0, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth()) {
                Text("Key / Pitch", modifier = Modifier.weight(1f))
                Text(if (pitch > 0) "+$pitch" else "$pitch")
            }
            Slider(
                value = pitch.toFloat(), onValueChange = { pitch = it.roundToInt(); onPitchChange(pitch) },
                valueRange = -6f..6f, steps = 11, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth()) {
                Text("Sync Offset", modifier = Modifier.weight(1f))
                Text("${if (sync > 0) "+" else ""}${sync} ms")
            }
            Slider(
                value = sync.toFloat(), onValueChange = { sync = it.roundToInt(); onSyncOffsetChange(sync) },
                valueRange = -2000f..2000f, steps = 0, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
