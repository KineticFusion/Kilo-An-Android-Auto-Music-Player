package com.example.kilo.ui.sunpop

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * KILO v3.9.0 — Layout Editor (Drag & Reorder Tiles — Plate 1 Right Frame).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLayoutEditorSheet(
    palette: SunpopPalette = LocalSunpopPalette.current,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val config by HomeLayoutManager.config.collectAsState()
    var showAddMenu by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.canvas,
        contentColor = palette.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Home Sections",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.ink
                    )
                    Text(
                        "Reorder, hide, or reshape every shelf",
                        fontSize = 12.sp,
                        color = palette.mutedInk
                    )
                }
                SunpopToyButton(
                    onClick = {
                        HomeLayoutManager.saveCurrent(context)
                        Toast.makeText(context, "Layout saved!", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    fillColor = palette.ctaFill,
                    lipColor = palette.ctaLip,
                    modifier = Modifier.height(40.dp).padding(horizontal = 2.dp)
                ) {
                    Text(
                        "Save Layout",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }

            // One-tap starter presets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HomeLayoutPreset.entries.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.elevated)
                            .border(1.dp, palette.accentSecondary.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                            .clickable {
                                HomeLayoutManager.applyPreset(context, preset)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            preset.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.ink
                        )
                    }
                }
            }

            // Section cards with 6-dot handle, move arrows, visibility toggle, and archetype pills
            config.sections.forEachIndexed { idx, spec ->
                SunpopGlassSurface(
                    palette = palette,
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = "Reorder handle",
                                tint = palette.mutedInk,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = spec.title,
                                color = if (spec.visible) palette.ink else palette.mutedInk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    HomeLayoutManager.moveSection(idx, (idx - 1).coerceAtLeast(0))
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                enabled = idx > 0,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", tint = palette.ink, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    HomeLayoutManager.moveSection(idx, (idx + 1).coerceAtMost(config.sections.lastIndex))
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                enabled = idx < config.sections.lastIndex,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down", tint = palette.ink, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { HomeLayoutManager.toggleVisibility(spec.id) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    if (spec.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    contentDescription = "Toggle Visibility",
                                    tint = if (spec.visible) palette.accentSecondary else palette.mutedInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        // Inline tile-mode selector pills
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                TileArchetype.HERO_BANNER,
                                TileArchetype.BENTO_ASYMMETRIC,
                                TileArchetype.SPEED_DIAL_2X2,
                                TileArchetype.TALL_STORY_CARD,
                                TileArchetype.HORIZONTAL_STRIP
                            ).forEach { arch ->
                                val selected = spec.archetype == arch
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (selected) palette.accentTertiary.copy(alpha = 0.25f)
                                            else palette.canvas.copy(alpha = 0.6f)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) palette.accentSecondary else palette.mutedInk.copy(alpha = 0.22f),
                                            RoundedCornerShape(999.dp)
                                        )
                                        .clickable { HomeLayoutManager.setArchetype(spec.id, arch) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        arch.shortLabel,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (selected) palette.ink else palette.mutedInk
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dashed / outlined "+ Add Custom Section" trigger
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, palette.mutedInk.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .clickable { showAddMenu = !showAddMenu }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.ink, modifier = Modifier.size(18.dp))
                    Text("Add Custom Section", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                }
            }

            if (showAddMenu) {
                val quickCustom = listOf(
                    Triple("Forgotten Gems", TileArchetype.TALL_STORY_CARD, "All"),
                    Triple("Unheard Spark Vault", TileArchetype.BENTO_ASYMMETRIC, "Spark"),
                    Triple("Local 24-bit FLAC", TileArchetype.HORIZONTAL_STRIP, "FLAC"),
                    Triple("JioSaavn 320k Charts", TileArchetype.TALL_STORY_CARD, "JioSaavn"),
                    Triple("Car Finds", TileArchetype.SPEED_DIAL_2X2, "Downloads")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickCustom.forEach { (title, arch, source) ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.elevated)
                                .clickable {
                                    HomeLayoutManager.addCustomSection(title, arch, source)
                                    showAddMenu = false
                                    Toast.makeText(context, "Added $title", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text("+ $title (${arch.shortLabel})", color = palette.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}
