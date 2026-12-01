package com.example.kilo.audio.effects

import android.app.Application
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kilo.R
import com.example.kilo.playback.NativeAudioEngine
import com.example.kilo.ui.theme.NightBlueTheme
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.launch
import androidx.compose.runtime.derivedStateOf
import kotlin.math.log10
import kotlin.math.pow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    onBackPress: () -> Unit,
    viewModel: EqualizerViewModel = viewModel()
) {
    val gainsDb by viewModel.gainsDb.collectAsStateWithLifecycle()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val selectedPresetId by viewModel.selectedPresetId.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()
    val frequenciesHz by viewModel.frequenciesHz.collectAsStateWithLifecycle()
    val qValues by viewModel.qValues.collectAsStateWithLifecycle()
    val masterGainDb by viewModel.masterGainDb.collectAsStateWithLifecycle()

    val limiterEnabled by viewModel.limiterEnabled.collectAsStateWithLifecycle()
    val limiterThresholdDb by viewModel.limiterThresholdDb.collectAsStateWithLifecycle()
    val limiterAttackMs by viewModel.limiterAttackMs.collectAsStateWithLifecycle()
    val limiterReleaseMs by viewModel.limiterReleaseMs.collectAsStateWithLifecycle()
    val limiterLookaheadMs by viewModel.limiterLookaheadMs.collectAsStateWithLifecycle()

    val compressorEnabled by viewModel.compressorEnabled.collectAsStateWithLifecycle()
    val compressorThresholdDb by viewModel.compressorThresholdDb.collectAsStateWithLifecycle()
    val compressorRatio by viewModel.compressorRatio.collectAsStateWithLifecycle()
    val compressorAttackMs by viewModel.compressorAttackMs.collectAsStateWithLifecycle()
    val compressorReleaseMs by viewModel.compressorReleaseMs.collectAsStateWithLifecycle()
    val compressorKneeDb by viewModel.compressorKneeDb.collectAsStateWithLifecycle()

    var showPresetDropdown by remember { mutableStateOf(false) }
    var showCustomPresetDialog by remember { mutableStateOf(false) }
    var customPresetName by remember { mutableStateOf("") }
    var customPresetDescription by remember { mutableStateOf("") }
    var showDynamicsExpanded by remember { mutableStateOf(true) }
    var showAdvancedBandControls by remember { mutableStateOf(false) }
    var selectedBandIndex by remember { mutableStateOf<Int?>(null) }

    val allPresets = remember { EqualizerPreset.BUILT_IN_PRESETS + customPresets }

    NightBlueTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Top
            ) {
                TopAppBar(
                    title = { Text("Equalizer & Dynamics") },
                    navigationIcon = { IconButton(onClick = onBackPress) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") } },
                    actions = {
                        IconButton(onClick = { viewModel.resetToFlat(); showPresetDropdown = false }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reset to Flat")
                        }
                        IconButton(onClick = { showPresetDropdown = !showPresetDropdown }) {
                            Icon(Icons.Filled.Tune, contentDescription = "Presets")
                        }
                        IconButton(onClick = { showCustomPresetDialog = true; customPresetName = ""; customPresetDescription = "" }) {
                            Icon(Icons.Filled.Add, contentDescription = "Save Preset")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                )

                DropdownMenu(
                    expanded = showPresetDropdown,
                    onDismissRequest = { showPresetDropdown = false }
                ) {
                    allPresets.forEach { preset ->
                        DropdownMenuItem(
                            onClick = {
                                viewModel.applyPreset(preset)
                                showPresetDropdown = false
                            },
                            text = {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(preset.name, fontWeight = if (preset.id == selectedPresetId) FontWeight.Bold else FontWeight.Normal)
                                        if (preset.description.isNotBlank()) {
                                            Text(preset.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (preset.id == selectedPresetId) {
                                        Icon(Icons.Filled.Check, contentDescription = "Selected")
                                    }
                                }
                            }
                        )
                        if (preset.isCustom) {
                            DropdownMenuItem(
                                onClick = {
                                    viewModel.deleteCustomPreset(preset.id)
                                    showPresetDropdown = false
                                },
                                text = { Text("Delete ${preset.name}", color = MaterialTheme.colorScheme.error) }
                            )
                        }
                    }
                    Divider()
                    DropdownMenuItem(
                        onClick = {
                            showCustomPresetDialog = true
                            showPresetDropdown = false
                        },
                        text = { Text("Save Current as Preset", fontWeight = FontWeight.Bold) }
                    )
                }

                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    // Master Enable Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("10-Band Parametric EQ", style = MaterialTheme.typography.titleMedium)
                            Text("${NativeAudioEngine.EQ_BAND_COUNT} bands • ${NativeAudioEngine.EQ_BAND_FREQUENCIES.joinToString(", ")} Hz", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.Switch(
                            checked = enabled,
                            onCheckedChange = { viewModel.setMasterEnabled(it) }
                        )
                    }

                    // Master Gain Slider
                    if (enabled) {
                        VSliderRow(
                            label = "Master Gain",
                            value = masterGainDb,
                            min = -12f,
                            max = 12f,
                            step = 0.5f,
                            unit = "dB",
                            onValueChange = { viewModel.setMasterGainDb(it) }
                        )
                    }

                    // EQ Bands Grid
                    if (enabled) {
                        EqualizerBandsGrid(
                            gainsDb = gainsDb,
                            frequenciesHz = frequenciesHz,
                            qValues = qValues,
                            onGainChange = { index, gain -> viewModel.setBandGain(index, gain) },
                            onFrequencyChange = { index, freq -> viewModel.setBandFrequency(index, freq) },
                            onQChange = { index, q -> viewModel.setBandQ(index, q) },
                            onBandClick = { index ->
                                selectedBandIndex = if (selectedBandIndex == index) null else index
                                showAdvancedBandControls = selectedBandIndex != null
                            },
                            selectedBandIndex = selectedBandIndex
                        )
                    }

                    // Advanced Band Controls (when band selected)
                    if (showAdvancedBandControls && selectedBandIndex != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Band ${selectedBandIndex!! + 1} (${"%.0f".format(frequenciesHz[selectedBandIndex!!])} Hz)", style = MaterialTheme.typography.titleSmall)
                                    IconButton(onClick = { selectedBandIndex = null; showAdvancedBandControls = false }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Close")
                                    }
                                }
                                VSliderRow(
                                    label = "Gain",
                                    value = gainsDb[selectedBandIndex!!],
                                    min = NativeAudioEngine.EQ_GAIN_MIN_DB,
                                    max = NativeAudioEngine.EQ_GAIN_MAX_DB,
                                    step = 0.5f,
                                    unit = "dB",
                                    onValueChange = { viewModel.setBandGain(selectedBandIndex!!, it) }
                                )
                                VSliderRow(
                                    label = "Frequency",
                                    value = frequenciesHz[selectedBandIndex!!],
                                    min = 20f,
                                    max = 20000f,
                                    step = 1f,
                                    unit = "Hz",
                                    valueFormat = { if (it >= 1000) "%.1f kHz".format(it / 1000) else "%.0f Hz".format(it) },
                                    onValueChange = { viewModel.setBandFrequency(selectedBandIndex!!, it) }
                                )
                                VSliderRow(
                                    label = "Q (Bandwidth)",
                                    value = qValues[selectedBandIndex!!],
                                    min = NativeAudioEngine.EQ_Q_MIN,
                                    max = NativeAudioEngine.EQ_Q_MAX,
                                    step = 0.05f,
                                    unit = "",
                                    valueFormat = { "%.2f".format(it) },
                                    onValueChange = { viewModel.setBandQ(selectedBandIndex!!, it) }
                                )
                            }
                        }
                    }

                    // Dynamics Section
                    DynamicsSection(
                        viewModel = viewModel,
                        expanded = showDynamicsExpanded,
                        onExpandedChange = { showDynamicsExpanded = it }
                    )
                }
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
    valueFormat: (Float) -> String = { if (unit.isNotBlank()) "%.1f $unit".format(it) else "%.2f".format(it) },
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
            steps = ((max - min) / step).toInt(),
            enabled = true
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBandsGrid(
    gainsDb: FloatArray,
    frequenciesHz: FloatArray,
    qValues: FloatArray,
    onGainChange: (Int, Float) -> Unit,
    onFrequencyChange: (Int, Float) -> Unit,
    onQChange: (Int, Float) -> Unit,
    onBandClick: (Int) -> Unit,
    selectedBandIndex: Int?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Visual EQ Curve
        EqCurveVisualizer(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(MaterialTheme.shapes.medium),
            gainsDb = gainsDb,
            frequenciesHz = frequenciesHz,
            qValues = qValues
        )

        // Band Sliders
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0..9) {
                val isSelected = selectedBandIndex == i
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 0.dp),
                    elevation = if (isSelected) CardDefaults.cardElevation(defaultElevation = 4.dp) else CardDefaults.cardElevation(defaultElevation = 1.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Band ${i + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("${"%.0f".format(frequenciesHz[i])} Hz • Q ${"%.2f".format(qValues[i])}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${"%.1f".format(gainsDb[i])} dB",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (gainsDb[i] > 0) MaterialTheme.colorScheme.tertiary else if (gainsDb[i] < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        }

                        Slider(
                            modifier = Modifier.fillMaxWidth(),
                            value = gainsDb[i],
                            onValueChange = { onGainChange(i, it) },
                            valueRange = NativeAudioEngine.EQ_GAIN_MIN_DB..NativeAudioEngine.EQ_GAIN_MAX_DB,
                            steps = ((NativeAudioEngine.EQ_GAIN_MAX_DB - NativeAudioEngine.EQ_GAIN_MIN_DB) / 0.5f).toInt(),
                            colors = SliderDefaults.colors(
                                activeTrackColor = if (gainsDb[i] > 0) MaterialTheme.colorScheme.tertiary else if (gainsDb[i] < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EqCurveVisualizer(
    modifier: Modifier,
    gainsDb: FloatArray,
    frequenciesHz: FloatArray,
    qValues: FloatArray
) {
    // Capture colors in Composable context
    val surfaceContainer = MaterialTheme.colorScheme.surfaceContainer
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val primaryTransparent = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
    val tertiary = MaterialTheme.colorScheme.tertiary
    val error = MaterialTheme.colorScheme.error

    Canvas(modifier = modifier.background(surfaceContainer)) {
        val width = size.width
        val height = size.height
        val centerY = height / 2
        val maxGainDb = 12f
        val minGainDb = -12f
        val gainRange = maxGainDb - minGainDb

        // Draw grid lines
        // Horizontal grid (gain lines)
        for (gain in -12..12 step 6) {
            val y = centerY - ((gain - minGainDb) / gainRange) * height
            drawLine(
                color = outlineVariant,
                start = Offset(0f, y),
                end = Offset(width, y),
                strokeWidth = 1f
            )
        }

        // Vertical grid (frequency lines)
        for (freq in NativeAudioEngine.EQ_BAND_FREQUENCIES.asIterable()) {
            val x = ((log10(freq / 20.0) / log10(20000.0 / 20.0)) * width).toFloat()
            drawLine(
                color = outlineVariant,
                start = Offset(x, 0f),
                end = Offset(x, height),
                strokeWidth = 1f
            )
        }

        // Draw frequency labels (simplified - skip text drawing for now to avoid API issues)
        // TODO: Re-enable when drawText/measureText APIs are available
        // for (freq in NativeAudioEngine.EQ_BAND_FREQUENCIES) {
        //     val x = ((log10(freq / 20.0) / log10(20000.0 / 20.0)) * width).toFloat()
        //     val label = if (freq >= 1000) "${(freq / 1000).toInt()}k" else freq.toInt().toString()
        //     val textWidth = measureText(label, fontSize = 10.sp).width
        //     drawText(
        //         text = label,
        //         x = x - textWidth / 2,
        //         y = height - 4,
        //         color = onSurfaceVariant,
        //         fontSize = 10.sp
        //     )
        // }

        // Draw EQ curve
        val path = Path()
        val points = mutableListOf<Offset>()

        // Generate curve points (interpolate between bands)
        val sampleCount = 200
        for (i in 0 until sampleCount) {
            val freqRatio = (i / (sampleCount - 1f)).toDouble()
            val freq = 20.0 * Math.pow(1000.0, freqRatio) // Log scale 20Hz-20kHz

            // Calculate gain at this frequency by summing all band responses
            var totalGain = 0.0
            for (band in 0..9) {
                val bandFreq = frequenciesHz[band].toDouble()
                val bandGain = gainsDb[band].toDouble()
                val bandQ = qValues[band].toDouble()

                if (bandGain != 0.0) {
                    val ratio = freq / bandFreq
                    val logRatio = Math.log10(ratio)
                    // Approximate peak filter response
                    val response = 1.0 / Math.sqrt(1.0 + 4.0 * bandQ * bandQ * logRatio * logRatio)
                    totalGain += bandGain * response
                }
            }

            val x = freqRatio * width
            val y = centerY - ((totalGain - minGainDb) / gainRange) * height
            points.add(Offset(x.toFloat(), y.toFloat()))
        }

        // Draw curve path
        if (points.isNotEmpty()) {
            path.moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) {
                path.lineTo(points[i].x, points[i].y)
            }

            drawPath(
                path = path,
                color = primary
            )

            // Fill area under curve
            val fillPath = Path().apply {
                addPath(path)
                lineTo(width, height)
                lineTo(0f, height)
                close()
            }
            drawPath(
                path = fillPath,
                color = primaryTransparent,
                style = Fill
            )
        }

        // Draw band markers
        for (i in 0..9) {
            val freq = frequenciesHz[i]
            val gain = gainsDb[i]
            val x = ((log10(freq / 20.0) / log10(20000.0 / 20.0)) * width).toFloat()
            val y = (centerY - ((gain - minGainDb) / gainRange) * height).toFloat()

            val markerColor = if (gain > 0) tertiary else if (gain < 0) error else primary
            drawCircle(
                center = Offset(x, y),
                radius = 8f,
                color = markerColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynamicsSection(
    viewModel: EqualizerViewModel,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit
) {
    val limiterEnabled by viewModel.limiterEnabled.collectAsStateWithLifecycle()
    val compressorEnabled by viewModel.compressorEnabled.collectAsStateWithLifecycle()

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Settings, contentDescription = "Dynamics", modifier = Modifier.padding(end = 8.dp))
                    Text("Dynamics Processing", style = MaterialTheme.typography.titleMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onExpandedChange(!expanded) }) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Toggle",
                            modifier = Modifier.graphicsLayer {
                                rotationZ = if (expanded) 0f else 180f
                            }
                        )
                    }
                }
            }

            if (expanded) {
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Limiter
                    DynamicsCard(
                        title = "Limiter (Brick-Wall)",
                        description = "Peak limiter with lookahead • Prevents clipping",
                        enabled = limiterEnabled,
                        onEnabledChange = viewModel::setLimiterEnabled,
                        icon = Icons.Filled.Equalizer,
                        presets = listOf(
                            "Brick Wall" to { viewModel.setLimiterBrickWall() },
                            "Gentle" to { viewModel.setLimiterThresholdDb(-3f); viewModel.setLimiterAttackMs(5f); viewModel.setLimiterReleaseMs(100f); viewModel.setLimiterLookaheadMs(1f) },
                            "Off" to { viewModel.setLimiterEnabled(false) }
                        ),
                        controls = {
                            if (limiterEnabled) {
                                VSliderRow("Threshold", viewModel.limiterThresholdDb.value, -20f, 0f, 0.5f, "dB") { viewModel.setLimiterThresholdDb(it) }
                                VSliderRow("Attack", viewModel.limiterAttackMs.value, 0.1f, 10f, 0.1f, "ms") { viewModel.setLimiterAttackMs(it) }
                                VSliderRow("Release", viewModel.limiterReleaseMs.value, 10f, 500f, 1f, "ms") { viewModel.setLimiterReleaseMs(it) }
                                VSliderRow("Lookahead", viewModel.limiterLookaheadMs.value, 0.5f, 5f, 0.1f, "ms") { viewModel.setLimiterLookaheadMs(it) }
                            }
                        }
                    )

                    // Compressor
                    DynamicsCard(
                        title = "Compressor (RMS, Soft-Knee)",
                        description = "Dynamic range control • Bus glue / loudness",
                        enabled = compressorEnabled,
                        onEnabledChange = viewModel::setCompressorEnabled,
                        icon = Icons.Filled.Tune,
                        presets = listOf(
                            "Bus Glue" to { viewModel.setCompressorBusGlue() },
                            "Loudness" to { viewModel.setCompressorLoudness() },
                            "Off" to { viewModel.setCompressorEnabled(false) }
                        ),
                        controls = {
                            if (compressorEnabled) {
                                VSliderRow("Threshold", viewModel.compressorThresholdDb.value, -40f, 0f, 1f, "dB") { viewModel.setCompressorThresholdDb(it) }
                                VSliderRow("Ratio", viewModel.compressorRatio.value, 1f, 20f, 0.1f, ":1", { "%.1f:1".format(it) }) { viewModel.setCompressorRatio(it) }
                                VSliderRow("Attack", viewModel.compressorAttackMs.value, 1f, 100f, 1f, "ms") { viewModel.setCompressorAttackMs(it) }
                                VSliderRow("Release", viewModel.compressorReleaseMs.value, 10f, 1000f, 10f, "ms") { viewModel.setCompressorReleaseMs(it) }
                                VSliderRow("Knee", viewModel.compressorKneeDb.value, 0f, 20f, 1f, "dB") { viewModel.setCompressorKneeDb(it) }
                            }
                        }
                    )

                    // Reset Button
                    Row(horizontalArrangement = Arrangement.End) {
                        Button(onClick = { viewModel.resetDynamics() }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Text("Reset All Dynamics")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DynamicsCard(
    title: String,
    description: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    icon: ImageVector,
    presets: List<Pair<String, () -> Unit>>,
    controls: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = title, modifier = Modifier.padding(end = 8.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange
                )
            }

            if (presets.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    presets.forEach { (label, action) ->
                        Button(onClick = action, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors()) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            controls()
        }
    }
}