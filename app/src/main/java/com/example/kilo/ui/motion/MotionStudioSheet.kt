package com.example.kilo.ui.motion

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.ui.sunpop.LocalSunpopPalette
import kotlinx.coroutines.launch

/**
 * Full Motion Studio v3.6.5 inside Appearance Studio:
 * - Pinned Interactive Live Demo Sandbox
 * - One-Tap Configuration Presets Carousel + Save Custom
 * - 12-Animation 2-Column Visual Grid with Category Filter Chips
 * - Fine-Tuning Controls (Artwork Skip, Seek Bar Style, Speed, Cascades/Glow/Morph switches)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MotionStudioScreen(
    accent: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val motion = LocalKiloMotion.current
    val customBundle by MotionConfigBundles.observeCustomBundle(context).collectAsState(initial = null)
    val allBundles = remember(customBundle) {
        listOfNotNull(customBundle) + MotionConfigBundles.builtIn
    }

    var selectedCategory by remember { mutableStateOf("All") }
    val categories = listOf(
        "All" to "All (${MotionPreset.entries.size})",
        "Movement" to "Movement",
        "Feel" to "Feel",
        "Speed" to "Speed"
    )

    val filteredPresets = remember(selectedCategory) {
        when (selectedCategory) {
            "All" -> MotionPreset.entries
            else -> MotionPreset.entries.filter { it.category == selectedCategory }
        }
    }

    fun updateConfig(updated: KiloMotionConfig) {
        scope.launch { MotionStore.save(context, updated) }
    }

    val p = LocalSunpopPalette.current
    val onAccent = if (accent.luminance() > 0.55f) Color(0xFF151826) else Color.White

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = p.ink)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("APPEARANCE STUDIO", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Text("Motion & Animations", color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // 1. Pinned Live Demo Sandbox
        MotionDemoSandbox(
            accent = accent,
            bundles = allBundles,
            onSelectPreset = { preset -> updateConfig(motion.copy(preset = preset, activeBundleId = "custom")) },
            onSelectBundle = { bundle -> updateConfig(bundle.config) }
        )

        // 2. Quick Presets Carousel
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("QUICK PRESETS", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .clickable {
                        scope.launch {
                            MotionConfigBundles.saveCustomBundle(context, motion)
                            Toast.makeText(context, "Saved Custom Motion Preset", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                Text("Save Custom", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(allBundles, key = { it.id }) { bundle ->
                val isSelected = motion.activeBundleId == bundle.id
                Column(
                    modifier = Modifier
                        .width(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.15f) else p.glassFill)
                        .border(1.dp, if (isSelected) accent else p.rimBottom, RoundedCornerShape(16.dp))
                        .clickable { updateConfig(bundle.config) }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(bundle.name, color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent.copy(alpha = 0.2f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(bundle.badge, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(bundle.summary, color = p.mutedInk, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // 3. Player Animation Visual Grid with Category Filter Chips
        Text("PLAYER ANIMATION", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories, key = { it.first }) { (key, label) ->
                val active = selectedCategory == key
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) accent else p.glassFill)
                        .border(1.dp, if (active) accent else p.rimBottom, RoundedCornerShape(999.dp))
                        .clickable { selectedCategory = key }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(label, color = if (active) onAccent else p.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        filteredPresets.chunked(2).forEach { rowPresets ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowPresets.forEach { preset ->
                    val selected = motion.preset == preset
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) accent.copy(alpha = 0.16f) else p.glassFill)
                            .border(1.dp, if (selected) accent else p.rimBottom, RoundedCornerShape(16.dp))
                            .clickable { updateConfig(motion.copy(preset = preset, activeBundleId = "custom")) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (preset.category) {
                                    "Movement" -> Icons.Rounded.GraphicEq
                                    "Speed" -> Icons.Rounded.Speed
                                    else -> Icons.Rounded.AutoAwesome
                                },
                                contentDescription = null,
                                tint = if (selected) accent else p.mutedInk,
                                modifier = Modifier.size(18.dp)
                            )
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = accent, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(preset.displayName, color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(preset.tagline, color = p.mutedInk, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (rowPresets.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // 4. Fine-Tuning Controls
        Text("SKIP TRANSITION", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ArtworkSkipTransition.entries.forEach { skip ->
                val active = motion.artworkSkip == skip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else p.glassFill)
                        .border(1.dp, if (active) accent else p.rimBottom, RoundedCornerShape(999.dp))
                        .clickable { updateConfig(motion.copy(artworkSkip = skip, activeBundleId = "custom")) }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(skip.displayName, color = if (active) accent else p.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Text("SEEK BAR", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SeekBarMotionStyle.entries.forEach { style ->
                val active = motion.seekBarStyle == style
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else p.glassFill)
                        .border(1.dp, if (active) accent else p.rimBottom, RoundedCornerShape(999.dp))
                        .clickable { updateConfig(motion.copy(seekBarStyle = style, activeBundleId = "custom")) }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(style.displayName, color = if (active) accent else p.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Text("SPEED", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.75f to "Fast", 1.0f to "Normal", 1.35f to "Slow").forEach { (spd, label) ->
                val active = kotlin.math.abs(motion.speedScale - spd) < 0.05f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else p.glassFill)
                        .border(1.dp, if (active) accent else p.rimBottom, RoundedCornerShape(12.dp))
                        .clickable { updateConfig(motion.copy(speedScale = spd, activeBundleId = "custom")) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (active) accent else p.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(p.glassFill)
                .border(1.dp, p.rimBottom, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MotionToggleRow("Staggered List & Shelf Cascades", motion.listCascadeEnabled, accent) {
                updateConfig(motion.copy(listCascadeEnabled = it, activeBundleId = "custom"))
            }
            MotionToggleRow("Audio-Reactive Ambient Glow", motion.audioGlowEnabled, accent) {
                updateConfig(motion.copy(audioGlowEnabled = it, activeBundleId = "custom"))
            }
            MotionToggleRow("Shared-Bounds Player Morphing", motion.sharedMorphEnabled, accent) {
                updateConfig(motion.copy(sharedMorphEnabled = it, activeBundleId = "custom"))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MotionToggleRow(
    title: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val p = LocalSunpopPalette.current
    val onAccent = if (accent.luminance() > 0.55f) Color(0xFF151826) else Color.White
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Text(title, color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = onAccent, checkedTrackColor = accent)
        )
    }
}
