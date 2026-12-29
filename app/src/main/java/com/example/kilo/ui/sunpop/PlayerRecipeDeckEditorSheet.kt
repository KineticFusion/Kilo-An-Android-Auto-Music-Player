package com.example.kilo.ui.sunpop

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * KILO v3.9.0 — 8-Layer Modular "Build Your Own Deck" Studio (`PlayerRecipe`).
 * Supports:
 *  1. Color Picker & Palette Slots (HSV wheel, hex, RGB, swatches, link toggle)
 *  2. Case & Physical Media (frame, radius, bezel, peeking media, spin, peek %, tilt)
 *  3. Companions & Riders (built-in pack + custom PNG upload, anchor, scale, offset, flip, anim)
 *  4. Mini-Image Charms (up to 4 pinned charms, 5 frame styles, tape, tilt, scale, caption)
 *  5. Background & Lighting (5 canvases, light angle 0-360°, blur, caustic bleed, grain)
 *  6. Scrubber & Progress Track (5 tracks, 4 thumbs, height 2-10dp, timestamp placement)
 *  7. Transport Keycaps & Layout (4 skins, depth 0-6dp, size 48-76dp, alignment, quick actions)
 *  8. Typography & Stickers (4 fonts, align, scale, tracking, weight, micro-label, WCAG lock)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerRecipeDeckEditorSheet(
    palette: SunpopPalette = LocalSunpopPalette.current,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val r by PlayerRecipeManager.recipe.collectAsState()
    var activeTab by remember { mutableIntStateOf(0) }
    var activeColorSlot by remember { mutableIntStateOf(0) }

    // Custom transparent PNG Companion uploader
    val companionPngPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            PlayerRecipeManager.update(
                context,
                r.copy(
                    companionPreset = CompanionPreset.CUSTOM_PNG,
                    customCompanionUri = uri.toString(),
                    active = true
                )
            )
            Toast.makeText(context, "Custom companion loaded!", Toast.LENGTH_SHORT).show()
        }
    }

    // Mini-Image Charm uploader (up to 4)
    val charmImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val id = "charm_${System.currentTimeMillis()}"
            val corner = r.charms.size % 4
            PlayerRecipeManager.addOrReplaceCharm(
                context,
                MiniImageCharm(
                    id = id,
                    uri = uri.toString(),
                    frameStyle = CharmFrameStyle.POLAROID,
                    anchorCorner = corner,
                    rotationDeg = if (corner % 2 == 0) -9f else 9f,
                    scale = 1.0f,
                    hasTapeOverlay = true,
                    microCaption = "MEMORY #${r.charms.size + 1}"
                )
            )
            PlayerRecipeManager.update(context, PlayerRecipeManager.recipe.value.copy(active = true))
            Toast.makeText(context, "Pinned mini-image charm!", Toast.LENGTH_SHORT).show()
        }
    }

    val tabs = listOf(
        "1. Colors", "2. Case", "3. Companions", "4. Charms",
        "5. Backdrop", "6. Scrubber", "7. Keycaps", "8. Type"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.canvas,
        contentColor = palette.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Portable JSON Export/Import + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Deck Recipe Studio", fontSize = 20.sp, fontWeight = FontWeight.Black, color = palette.ink)
                    Text(r.customMicroLabel, fontSize = 10.sp, color = palette.mutedInk, style = TextStyle(fontFeatureSettings = "tnum"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("KILO PlayerRecipe", PlayerRecipeManager.exportJson(r)))
                        Toast.makeText(context, "Exported PlayerRecipe JSON!", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Export Recipe", tint = palette.ink) }
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        val parsed = PlayerRecipeManager.importJson(clip)
                        if (parsed != null) {
                            PlayerRecipeManager.update(context, parsed.copy(active = true))
                            Toast.makeText(context, "Imported recipe ${parsed.recipeName}!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Clipboard has no valid PlayerRecipe JSON", Toast.LENGTH_SHORT).show()
                        }
                    }) { Icon(Icons.Rounded.ContentPaste, contentDescription = "Import Recipe", tint = palette.ink) }
                    IconButton(onClick = {
                        PlayerRecipeManager.update(context, PlayerRecipe(active = true))
                        Toast.makeText(context, "Reset recipe to defaults", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Recipe", tint = palette.ctaFill) }
                }
            }

            // Enable/Activate Custom Recipe Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.elevated)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Use Custom 8-Layer Deck", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    Text("Applies every slot live to Now Playing", fontSize = 11.sp, color = palette.mutedInk)
                }
                Switch(
                    checked = r.active,
                    onCheckedChange = {
                        PlayerRecipeManager.update(context, r.copy(active = it))
                        if (it) PlayerStyleManager.update(context, PlayerStyleManager.recipe.value.copy(useSunpopOverlay = true))
                    }
                )
            }

            // 8-Layer Tab Strip
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val sel = activeTab == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) palette.ctaFill else palette.elevated)
                            .clickable { activeTab = idx }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (sel) Color.White else palette.ink)
                    }
                }
            }

            // Tab Body
            when (activeTab) {
                // ── LAYER 1: COLOR PICKER & PALETTE SLOTS ─────────────────────────────────
                0 -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Link to Global Theme", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Switch(
                            checked = r.colors.linkToGlobalTheme,
                            onCheckedChange = { PlayerRecipeManager.update(context, r.copy(colors = r.colors.copy(linkToGlobalTheme = it), active = true)) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Match Album Cover", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Switch(
                            checked = r.colors.matchAlbumArt,
                            onCheckedChange = { PlayerRecipeManager.update(context, r.copy(colors = r.colors.copy(matchAlbumArt = it), active = true)) }
                        )
                    }
                    val slotLabels = listOf("Edge Glow", "Edge Sec", "Keycap", "Scrubber", "Background", "Ink/Text", "Caustic")
                    val slotColors = listOf(
                        r.colors.acrylicEdgeGlow(),
                        r.colors.secondaryEdgeGradient(),
                        r.colors.primaryKeycap(),
                        r.colors.scrubberFill(),
                        r.colors.backgroundSurface(),
                        r.colors.inkText(),
                        r.colors.causticFloorSpill()
                    )
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        slotLabels.forEachIndexed { idx, name ->
                            val sel = activeColorSlot == idx
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) palette.ink else palette.elevated)
                                    .clickable { activeColorSlot = idx }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(slotColors[idx]).border(1.dp, Color.White, CircleShape))
                                Text(name, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) palette.canvas else palette.ink)
                            }
                        }
                    }
                    SunpopHsvColorPicker(
                        initialColor = slotColors[activeColorSlot],
                        recentSwatches = r.colors.recentSwatches,
                        palette = palette
                    ) { newColor ->
                        val hex = newColor.toArgb().toLong() and 0xFFFFFFFFL
                        val c = r.colors
                        val updatedColors = when (activeColorSlot) {
                            0 -> c.copy(linkToGlobalTheme = false, acrylicEdgeGlowHex = hex)
                            1 -> c.copy(linkToGlobalTheme = false, secondaryEdgeGradientHex = hex)
                            2 -> c.copy(linkToGlobalTheme = false, primaryKeycapHex = hex)
                            3 -> c.copy(linkToGlobalTheme = false, scrubberFillHex = hex)
                            4 -> c.copy(linkToGlobalTheme = false, backgroundSurfaceHex = hex)
                            5 -> c.copy(linkToGlobalTheme = false, inkTextHex = hex)
                            else -> c.copy(linkToGlobalTheme = false, causticFloorSpillHex = hex)
                        }
                        PlayerRecipeManager.update(context, r.copy(colors = updatedColors, active = true))
                    }
                }

                // ── LAYER 2: CASE & PHYSICAL MEDIA ────────────────────────────────────────
                1 -> {
                    Text("Case Frame Style", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CaseFrameStyle.entries.forEach { st ->
                            Chip(st.label, r.caseFrameStyle == st, palette) {
                                PlayerRecipeManager.update(context, r.copy(caseFrameStyle = st, active = true))
                            }
                        }
                    }
                    Text("Peeking Media", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PeekingMediaType.entries.forEach { pm ->
                            Chip(pm.label, r.peekingMedia == pm, palette) {
                                PlayerRecipeManager.update(context, r.copy(peekingMedia = pm, active = true))
                            }
                        }
                    }
                    LabeledSlider("Corner Radius", "${r.cornerRadiusDp.toInt()} dp", r.cornerRadiusDp, 0f..32f, palette) {
                        PlayerRecipeManager.update(context, r.copy(cornerRadiusDp = it, active = true))
                    }
                    LabeledSlider("Bezel Thickness", "${r.bezelThicknessDp.toInt()} dp", r.bezelThicknessDp, 0f..14f, palette) {
                        PlayerRecipeManager.update(context, r.copy(bezelThicknessDp = it, active = true))
                    }
                    LabeledSlider("Peek Offset", "${r.peekOffsetPercent.toInt()}%", r.peekOffsetPercent, 0f..45f, palette) {
                        PlayerRecipeManager.update(context, r.copy(peekOffsetPercent = it, active = true))
                    }
                    LabeledSlider("Disc Hue", "${r.discTintHue.toInt()}°", r.discTintHue, 0f..360f, palette) {
                        PlayerRecipeManager.update(context, r.copy(discTintHue = it, active = true))
                    }
                    LabeledSlider("Spin Speed", "${String.format("%.1f", r.discSpinSpeed)}×", r.discSpinSpeed, 0f..2f, palette) {
                        PlayerRecipeManager.update(context, r.copy(discSpinSpeed = it, active = true))
                    }
                    LabeledSlider("Case Tilt", "${String.format("%.1f", r.caseTiltDeg)}°", r.caseTiltDeg, -6f..6f, palette) {
                        PlayerRecipeManager.update(context, r.copy(caseTiltDeg = it, active = true))
                    }
                }

                // ── LAYER 3: COMPANIONS & RIDERS ──────────────────────────────────────────
                2 -> {
                    Text("Built-In Companions", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompanionPreset.entries.filter { it != CompanionPreset.CUSTOM_PNG }.forEach { cp ->
                            Chip("${cp.glyph} ${cp.label}".trim(), r.companionPreset == cp, palette) {
                                PlayerRecipeManager.update(context, r.copy(companionPreset = cp, active = true))
                            }
                        }
                    }
                    SunpopToyButton(
                        onClick = { companionPngPicker.launch(arrayOf("image/png", "image/webp", "image/*")) },
                        fillColor = palette.accentPrimary,
                        lipColor = palette.accentPrimary.copy(red = palette.accentPrimary.red * 0.7f, green = palette.accentPrimary.green * 0.7f, blue = palette.accentPrimary.blue * 0.7f),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("+ Upload Transparent PNG / WebP", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Text("Anchor Slot", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompanionAnchor.entries.forEach { a ->
                            Chip(a.label, r.companionAnchor == a, palette) {
                                PlayerRecipeManager.update(context, r.copy(companionAnchor = a, active = true))
                            }
                        }
                    }
                    Text("Idle Animation", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompanionIdleAnim.entries.forEach { anim ->
                            Chip(anim.label, r.companionIdleAnim == anim, palette) {
                                PlayerRecipeManager.update(context, r.copy(companionIdleAnim = anim, active = true))
                            }
                        }
                    }
                    LabeledSlider("Scale", "${String.format("%.1f", r.companionScale)}×", r.companionScale, 0.5f..1.8f, palette) {
                        PlayerRecipeManager.update(context, r.copy(companionScale = it, active = true))
                    }
                    LabeledSlider("Horizontal Offset", "${r.companionOffsetX.toInt()} dp", r.companionOffsetX, -80f..80f, palette) {
                        PlayerRecipeManager.update(context, r.copy(companionOffsetX = it, active = true))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Flip Horizontal", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Switch(checked = r.companionFlipH, onCheckedChange = { PlayerRecipeManager.update(context, r.copy(companionFlipH = it, active = true)) })
                    }
                }

                // ── LAYER 4: MINI-IMAGE CHARMS (UP TO 4) ──────────────────────────────────
                3 -> {
                    Text("Pinned Mini-Image Charms (${r.charms.size}/4)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    if (r.charms.size < 4) {
                        SunpopToyButton(
                            onClick = { charmImagePicker.launch(arrayOf("image/*")) },
                            fillColor = palette.accentSecondary,
                            lipColor = palette.accentSecondary.copy(red = palette.accentSecondary.red * 0.7f, green = palette.accentSecondary.green * 0.7f, blue = palette.accentSecondary.blue * 0.7f),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text("+ Pin Photo / Sticker Charm", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    r.charms.forEach { ch ->
                        SunpopGlassSurface(palette = palette, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${ch.frameStyle.label} · ${ch.microCaption.ifBlank { "Charm" }}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                                    IconButton(onClick = { PlayerRecipeManager.removeCharm(context, ch.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove Charm", tint = palette.ctaFill, modifier = Modifier.size(16.dp))
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CharmFrameStyle.entries.forEach { fs ->
                                        Chip(fs.label, ch.frameStyle == fs, palette) {
                                            PlayerRecipeManager.addOrReplaceCharm(context, ch.copy(frameStyle = fs))
                                        }
                                    }
                                }
                                LabeledSlider("Tilt", "${ch.rotationDeg.toInt()}°", ch.rotationDeg, -30f..30f, palette) {
                                    PlayerRecipeManager.addOrReplaceCharm(context, ch.copy(rotationDeg = it))
                                }
                                LabeledSlider("Scale", "${String.format("%.1f", ch.scale)}×", ch.scale, 0.6f..1.6f, palette) {
                                    PlayerRecipeManager.addOrReplaceCharm(context, ch.copy(scale = it))
                                }
                                OutlinedTextField(
                                    value = ch.microCaption,
                                    onValueChange = { PlayerRecipeManager.addOrReplaceCharm(context, ch.copy(microCaption = it.take(18))) },
                                    label = { Text("Micro-caption", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // ── LAYER 5: BACKGROUND & LIGHTING ────────────────────────────────────────
                4 -> {
                    Text("Base Canvas", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BackdropCanvasStyle.entries.forEach { bs ->
                            Chip(bs.label, r.backdropStyle == bs, palette) {
                                PlayerRecipeManager.update(context, r.copy(backdropStyle = bs, active = true))
                            }
                        }
                    }
                    LabeledSlider("Sunlight Angle", "${r.lightAngleDeg.toInt()}°", r.lightAngleDeg, 0f..360f, palette) {
                        PlayerRecipeManager.update(context, r.copy(lightAngleDeg = it, active = true))
                    }
                    LabeledSlider("Caustic Bleed", "${r.causticBleedPercent.toInt()}%", r.causticBleedPercent, 0f..100f, palette) {
                        PlayerRecipeManager.update(context, r.copy(causticBleedPercent = it, active = true))
                    }
                    LabeledSlider("Blur Radius", "${r.blurRadiusDp.toInt()} dp", r.blurRadiusDp, 0f..60f, palette) {
                        PlayerRecipeManager.update(context, r.copy(blurRadiusDp = it, active = true))
                    }
                    LabeledSlider("Film Grain / Dust", "${(r.grainIntensity * 100).toInt()}%", r.grainIntensity, 0f..0.25f, palette) {
                        PlayerRecipeManager.update(context, r.copy(grainIntensity = it, active = true))
                    }
                }

                // ── LAYER 6: SCRUBBER & PROGRESS TRACK ────────────────────────────────────
                5 -> {
                    Text("Track Style", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScrubberTrackStyle.entries.forEach { ts ->
                            Chip(ts.label, r.scrubberTrackStyle == ts, palette) {
                                PlayerRecipeManager.update(context, r.copy(scrubberTrackStyle = ts, active = true))
                            }
                        }
                    }
                    Text("Thumb Style", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScrubberThumbStyle.entries.forEach { th ->
                            Chip(th.label, r.scrubberThumbStyle == th, palette) {
                                PlayerRecipeManager.update(context, r.copy(scrubberThumbStyle = th, active = true))
                            }
                        }
                    }
                    LabeledSlider("Track Height", "${r.trackHeightDp.toInt()} dp", r.trackHeightDp, 2f..10f, palette) {
                        PlayerRecipeManager.update(context, r.copy(trackHeightDp = it, active = true))
                    }
                    Text("Timestamp Placement", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TimestampPlacement.entries.forEach { tp ->
                            Chip(tp.label, r.timestampPlacement == tp, palette) {
                                PlayerRecipeManager.update(context, r.copy(timestampPlacement = tp, active = true))
                            }
                        }
                    }
                }

                // ── LAYER 7: TRANSPORT KEYCAPS & LAYOUT ───────────────────────────────────
                6 -> {
                    Text("Button Skin", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeycapButtonSkin.entries.forEach { bs ->
                            Chip(bs.label, r.buttonSkin == bs, palette) {
                                PlayerRecipeManager.update(context, r.copy(buttonSkin = bs, active = true))
                            }
                        }
                    }
                    LabeledSlider("Keycap Lip Depth", "${r.keycapDepthDp.toInt()} dp", r.keycapDepthDp, 0f..6f, palette) {
                        PlayerRecipeManager.update(context, r.copy(keycapDepthDp = it, active = true))
                    }
                    LabeledSlider("Play Button Size", "${r.buttonSizeDp.toInt()} dp", r.buttonSizeDp, 48f..76f, palette) {
                        PlayerRecipeManager.update(context, r.copy(buttonSizeDp = it, active = true))
                    }
                    Text("Transport Alignment", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TransportAlignment.entries.forEach { ta ->
                            Chip(ta.label, r.transportAlignment == ta, palette) {
                                PlayerRecipeManager.update(context, r.copy(transportAlignment = ta, active = true))
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Acoustic Spec Strip", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Switch(checked = r.showSpecStrip, onCheckedChange = { PlayerRecipeManager.update(context, r.copy(showSpecStrip = it, active = true)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Spark Wildcard Pill", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Switch(checked = r.showSparkBadge, onCheckedChange = { PlayerRecipeManager.update(context, r.copy(showSparkBadge = it, active = true)) })
                    }
                }

                // ── LAYER 8: TYPOGRAPHY & STICKERS ────────────────────────────────────────
                7 -> {
                    Text("Title Font Style", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecipeFontStyle.entries.forEach { fs ->
                            Chip(fs.label, r.fontStyle == fs, palette) {
                                PlayerRecipeManager.update(context, r.copy(fontStyle = fs, active = true))
                            }
                        }
                    }
                    Text("Text Alignment", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextAlignMode.entries.forEach { ta ->
                            Chip(ta.label, r.textAlign == ta, palette) {
                                PlayerRecipeManager.update(context, r.copy(textAlign = ta, active = true))
                            }
                        }
                    }
                    LabeledSlider("Text Scale", "${String.format("%.2f", r.textScale)}×", r.textScale, 0.8f..1.35f, palette) {
                        PlayerRecipeManager.update(context, r.copy(textScale = it, active = true))
                    }
                    LabeledSlider("Letter Tracking", "${String.format("%.1f", r.letterSpacingSp)} sp", r.letterSpacingSp, -1f..4f, palette) {
                        PlayerRecipeManager.update(context, r.copy(letterSpacingSp = it, active = true))
                    }
                    OutlinedTextField(
                        value = r.customMicroLabel,
                        onValueChange = { PlayerRecipeManager.update(context, r.copy(customMicroLabel = it.take(28), active = true)) },
                        label = { Text("Custom Micro-Label (e.g. PRESET // CUSTOM_01)", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Bold Weight", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Switch(checked = r.boldWeight, onCheckedChange = { PlayerRecipeManager.update(context, r.copy(boldWeight = it, active = true)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("WCAG AA Contrast Lock", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Switch(checked = r.autoContrastLock, onCheckedChange = { PlayerRecipeManager.update(context, r.copy(autoContrastLock = it, active = true)) })
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, palette: SunpopPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) palette.accentPrimary else palette.elevated)
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.5f) else palette.mutedInk.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else palette.ink)
    }
}

@Composable
private fun LabeledSlider(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    palette: SunpopPalette,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
            Text(valueText, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.accentPrimary, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
