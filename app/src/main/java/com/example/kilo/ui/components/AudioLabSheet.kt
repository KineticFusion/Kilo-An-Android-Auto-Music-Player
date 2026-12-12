package com.example.kilo.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.MainViewModel
import com.example.kilo.data.local.KiloV38Database
import com.example.kilo.data.local.SkipZoneEntity
import com.example.kilo.domain.audio.AudioLabVibePreset
import com.example.kilo.domain.audio.AudioUpscalerManager
import com.example.kilo.domain.audio.OfflineCacheFormat
import com.example.kilo.playback.NativeAudioEngine
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioLabBottomSheet(
    vm: MainViewModel,
    accent: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsState()
    val signalPath by AudioUpscalerManager.signalPath.collectAsState()
    val upscalerOn by AudioUpscalerManager.upscalerEnabled.collectAsState()
    val eqBands by AudioUpscalerManager.eqBandsDb.collectAsState()
    val reverbMix by AudioUpscalerManager.reverbMix.collectAsState()
    val vibePreset by AudioUpscalerManager.vibePreset.collectAsState()
    val cacheFormat by AudioUpscalerManager.cacheFormat.collectAsState()

    val trackKey = state.activeSong.videoId.ifBlank { state.activeSong.id }
    var skipZones by remember(trackKey) { mutableStateOf<List<SkipZoneEntity>>(emptyList()) }
    var skipStartSec by remember(trackKey) { mutableStateOf("0") }
    var skipEndSec by remember(trackKey) { mutableStateOf("15") }

    LaunchedEffect(trackKey) {
        if (trackKey.isNotBlank()) {
            skipZones = runCatching { KiloV38Database.get(context).dao().getSkipZones(trackKey) }.getOrDefault(emptyList())
        }
    }

    val autoEqLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { txt ->
                val ok = AudioUpscalerManager.importAutoEqText(txt)
                Toast.makeText(
                    context,
                    if (ok) "AutoEQ profile applied to 10-band EQ" else "Unsupported AutoEQ .txt format",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D1626),
        contentColor = Color(0xFFF1F5FA)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = accent)
                    Text("Audio Lab", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF1F5FA))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF8E9FB5))
                }
            }

            // Signal Path Inspector Pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF080E18))
                    .border(1.dp, Color(0x1FB9D7F4), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("SIGNAL PATH INSPECTOR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent, letterSpacing = 1.1.sp)
                Text(
                    text = signalPath.summary(),
                    fontSize = 12.sp,
                    color = Color(0xFFCBE2F8),
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // FatLlama 24-bit/96kHz Upscaler + Offline Cache Format
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x108FB9E0))
                    .border(1.dp, Color(0x1FB9D7F4), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("FatLlama 24-bit / 96kHz Upscaler", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(
                        if (signalPath.isBitPerfect) "Bit-Perfect Passthrough active for lossless input"
                        else "FFT IST spectral precision + -14 LUFS soft limiter",
                        fontSize = 11.sp,
                        color = Color(0xFF8E9FB5)
                    )
                }
                Switch(
                    checked = upscalerOn,
                    onCheckedChange = { AudioUpscalerManager.setUpscalerEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF080E18), checkedTrackColor = accent)
                )
            }

            // Offline Cache Format
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OfflineCacheFormat.entries.forEach { fmt ->
                    val selected = cacheFormat == fmt
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) accent.copy(alpha = 0.20f) else Color(0xFF080E18))
                            .border(1.dp, if (selected) accent else Color(0x1FB9D7F4), RoundedCornerShape(12.dp))
                            .clickable { AudioUpscalerManager.setCacheFormat(fmt) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = fmt.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color(0xFFCBE2F8) else Color(0xFF8E9FB5),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 10-Band Parametric EQ + AutoEQ Importer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("10-Band Parametric EQ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { autoEqLauncher.launch(arrayOf("text/plain", "*/*")) }) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp), tint = accent)
                        Spacer(Modifier.width(4.dp))
                        Text("AutoEQ .txt", fontSize = 11.sp, color = accent)
                    }
                    TextButton(onClick = { AudioUpscalerManager.resetEq() }) {
                        Text("Flat", fontSize = 11.sp, color = Color(0xFF8E9FB5))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val labels = listOf("32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
                labels.forEachIndexed { idx, freq ->
                    val gain = eqBands.getOrElse(idx) { 0f }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("${gain.toInt()}", fontSize = 9.sp, color = accent, style = TextStyle(fontFeatureSettings = "tnum"))
                        Slider(
                            value = gain,
                            onValueChange = { AudioUpscalerManager.setEqBand(idx, it) },
                            valueRange = -12f..12f,
                            modifier = Modifier.height(72.dp),
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                        Text(freq, fontSize = 9.sp, color = Color(0xFF8E9FB5), maxLines = 1)
                    }
                }
            }

            // Slowed + Reverb & Speed
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Slowed + Reverb / Nightcore", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        "${String.format("%.2f", state.playbackSpeed)}x \u00B7 ${(reverbMix * 100).toInt()}% Rev",
                        fontSize = 11.sp,
                        color = accent,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Slider(
                    value = state.playbackSpeed,
                    onValueChange = { vm.setPlaybackSpeed(it) },
                    valueRange = 0.70f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                Slider(
                    value = reverbMix,
                    onValueChange = { AudioUpscalerManager.setReverbMix(it) },
                    valueRange = 0f..0.65f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }

            // DSP Vibe Presets
            Text("DSP Vibe Presets", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioLabVibePreset.entries.forEach { preset ->
                    val selected = vibePreset == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF080E18))
                            .border(1.dp, if (selected) accent else Color(0x1FB9D7F4), RoundedCornerShape(999.dp))
                            .clickable { AudioUpscalerManager.setVibePreset(preset) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = preset.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color(0xFFCBE2F8) else Color(0xFF8E9FB5)
                        )
                    }
                }
            }

            // Live Mashup Deck quick trigger
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF080E18))
                    .border(1.dp, Color(0x1FB9D7F4), RoundedCornerShape(14.dp))
                    .clickable {
                        vm.setSingMode(true)
                        Toast.makeText(context, "Mashup Deck: Sing Mode stem split active", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Mashup Deck", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Pair active Track A vocals with Track B instrumental", fontSize = 11.sp, color = Color(0xFF8E9FB5))
                }
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = accent)
            }

            // Skip the Bad Verse Trimmer
            Text("Skip the Bad Verse (Non-Destructive)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = skipStartSec,
                    onValueChange = { skipStartSec = it.filter(Char::isDigit) },
                    label = { Text("Start (s)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = skipEndSec,
                    onValueChange = { skipEndSec = it.filter(Char::isDigit) },
                    label = { Text("End (s)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val s = (skipStartSec.toLongOrNull() ?: 0L) * 1000L
                        val e = (skipEndSec.toLongOrNull() ?: 0L) * 1000L
                        if (trackKey.isNotBlank() && e > s) {
                            scope.launch {
                                val zone = SkipZoneEntity(trackKey = trackKey, startMs = s, endMs = e)
                                KiloV38Database.get(context).dao().insertSkipZone(zone)
                                skipZones = KiloV38Database.get(context).dao().getSkipZones(trackKey)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF080E18))
                ) {
                    Text("Add", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            skipZones.forEach { z ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Skip ${z.startMs / 1000}s \u2192 ${z.endMs / 1000}s",
                        fontSize = 12.sp,
                        color = Color(0xFFCBE2F8),
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    TextButton(onClick = {
                        scope.launch {
                            KiloV38Database.get(context).dao().deleteSkipZone(trackKey, z.startMs)
                            skipZones = KiloV38Database.get(context).dao().getSkipZones(trackKey)
                        }
                    }) {
                        Text("Remove", fontSize = 11.sp, color = Color(0xFFFF8A80))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
