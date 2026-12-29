package com.example.kilo.ui.sunpop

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.discovery.spark.SparkDiscoveryEngine
import com.example.kilo.discovery.spark.SparkIntensity

/**
 * KILO v3.9.0 — Theme Studio (6 Stylized Presets + 6 Granular Sliders — Plate 3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SunpopThemeStudioSheet(
    palette: SunpopPalette = LocalSunpopPalette.current,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cfg by SunpopThemeManager.config.collectAsState()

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
            Text("Sunpop Theme Gallery", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = palette.ink)
            Text("15 official themes · each with its own layout, feel & matching player deck", fontSize = 12.sp, color = palette.mutedInk)

            // Auto-pair Layout & Player Style switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.glassFill)
                    .border(1.dp, palette.rimBottom, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Match Player Deck to Theme", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                    Text("Active: ${palette.spec.playerDeckName}", fontSize = 11.sp, color = palette.mutedInk)
                }
                Switch(
                    checked = cfg.autoPairLayoutAndPlayer,
                    onCheckedChange = { on ->
                        SunpopThemeManager.update(context, cfg.copy(autoPairLayoutAndPlayer = on))
                        PlayerStyleManager.update(context, PlayerStyleManager.recipe.value.copy(useThemeMatchedPlayer = on))
                    }
                )
            }

            Text("LIGHT · 14 SIGNATURE SUNPOP THEMES", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = palette.ctaFill, letterSpacing = 0.9.sp)
            val lightPresets = SunpopThemeId.entries.filter { !it.isDark }
            val darkPresets = SunpopThemeId.entries.filter { it.isDark }
            lightPresets.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { preset ->
                        val selected = cfg.themeId == preset
                        val sp = preset.spec
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    androidx.compose.ui.graphics.Brush.linearGradient(sp.canvasStops)
                                )
                                .border(
                                    if (selected) 2.5.dp else 1.dp,
                                    if (selected) sp.ctaFill else sp.ink.copy(alpha = 0.14f),
                                    RoundedCornerShape(20.dp)
                                )
                                .clickable {
                                    SunpopThemeManager.selectPreset(context, preset)
                                    if (cfg.autoPairLayoutAndPlayer) {
                                        PlayerStyleManager.update(context, PlayerStyleManager.recipe.value.copy(useThemeMatchedPlayer = true, useSunpopOverlay = true))
                                    }
                                }
                                .padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(sp.ctaFill)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(sp.number, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black, style = TextStyle(fontFeatureSettings = "tnum"))
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(sp.sparkFill)
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Text("⚡", color = sp.sparkInk, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Text(sp.title, color = sp.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            Text(sp.playerDeckName, color = sp.mutedInk, fontSize = 10.sp, maxLines = 1)
                            // 6-color Mix-frame swatch bar
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                sp.mixFrames.forEach { mf ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(mf.start, mf.end)))
                                    )
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(2.dp))
            Text("NIGHT & ANDROID AUTO · OPTIONAL DARK", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = palette.mutedInk, letterSpacing = 0.9.sp)
            darkPresets.forEach { preset ->
                val selected = cfg.themeId == preset
                val sp = preset.spec
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(sp.canvasStops))
                        .border(
                            if (selected) 2.5.dp else 1.dp,
                            if (selected) sp.ctaFill else Color.White.copy(alpha = 0.18f),
                            RoundedCornerShape(20.dp)
                        )
                        .clickable {
                            SunpopThemeManager.selectPreset(context, preset)
                            if (cfg.autoPairLayoutAndPlayer) {
                                PlayerStyleManager.update(context, PlayerStyleManager.recipe.value.copy(useThemeMatchedPlayer = true, useSunpopOverlay = true))
                            }
                        }
                        .padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(sp.ctaFill)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(sp.number, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                            Column {
                                Text(sp.title, color = sp.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                Text("${sp.tagline} · ${sp.playerDeckName}", color = sp.mutedInk, fontSize = 11.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(sp.sparkFill)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("AA NIGHT", color = sp.sparkInk, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        sp.mixFrames.forEach { mf ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(mf.start, mf.end)))
                            )
                        }
                    }
                }
            }

            Text("Appearance Mode", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DynamicModeSchedule.entries.forEach { mode ->
                    val sel = cfg.dynamicSchedule == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) palette.ctaFill else palette.elevated)
                            .border(1.dp, if (sel) palette.ctaFill else palette.rimBottom, RoundedCornerShape(999.dp))
                            .clickable { SunpopThemeManager.update(context, cfg.copy(dynamicSchedule = mode)) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(mode.label, color = if (sel) Color.White else palette.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Granular Sliders
            Text("Material Finish", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MaterialFinish.entries.forEach { mf ->
                    val sel = cfg.materialFinish == mf
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) palette.accentPrimary else palette.elevated)
                            .clickable { SunpopThemeManager.update(context, cfg.copy(materialFinish = mf)) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(mf.label, color = if (sel) Color.White else palette.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text("Sunlight / Glow Intensity (${(cfg.sunlightGlowIntensity * 100).toInt()}%)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink, style = TextStyle(fontFeatureSettings = "tnum"))
            Slider(
                value = cfg.sunlightGlowIntensity,
                onValueChange = { SunpopThemeManager.update(context, cfg.copy(sunlightGlowIntensity = it)) },
                valueRange = 0f..1f
            )

            Text("Album Color Bleed (${(cfg.albumColorBleed * 100).toInt()}%)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink, style = TextStyle(fontFeatureSettings = "tnum"))
            Slider(
                value = cfg.albumColorBleed,
                onValueChange = { SunpopThemeManager.update(context, cfg.copy(albumColorBleed = it)) },
                valueRange = 0f..1f
            )

            Text("Motion & Tilt", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MotionPreset.entries.forEach { mp ->
                    val sel = cfg.motionPreset == mp
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) palette.accentSecondary else palette.elevated)
                            .clickable { SunpopThemeManager.update(context, cfg.copy(motionPreset = mp)) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(mp.label, color = if (sel) Color.White else palette.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * KILO v3.9.0 — Player Style Picker & Modular Deck Builder (Plate 2).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SunpopPlayerStylePickerSheet(
    palette: SunpopPalette = LocalSunpopPalette.current,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val recipe by PlayerStyleManager.recipe.collectAsState()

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Player Style Studio", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = palette.ink)
            Text("Choose one deck mode — every option stays in Sunpop", fontSize = 12.sp, color = palette.mutedInk)

            val customRecipe by PlayerRecipeManager.recipe.collectAsState()
            val themeMatchActive = recipe.useThemeMatchedPlayer && !customRecipe.active
            SunpopGlassSurface(
                palette = palette,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = if (themeMatchActive) 8.dp else 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        if (themeMatchActive) 2.dp else 1.dp,
                        if (themeMatchActive) palette.ctaFill else palette.rimBottom,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { PlayerStyleManager.enableThemeMatched(context) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Match Active Theme (Recommended)", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = palette.ink)
                        Text("${palette.spec.number} · ${palette.spec.playerDeckName}", fontSize = 11.sp, color = palette.mutedInk)
                    }
                    if (themeMatchActive) {
                        SunpopSparkBadge(label = "ACTIVE", palette = palette)
                    }
                }
            }

            SunpopPlayerStyleId.entries.forEach { style ->
                val selected = !recipe.useThemeMatchedPlayer && !customRecipe.active && recipe.styleId == style
                SunpopGlassSurface(
                    palette = palette,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = if (selected) 8.dp else 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            if (selected) 2.dp else 0.dp,
                            if (selected) palette.ctaFill else Color.Transparent,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { PlayerStyleManager.selectStyle(context, style) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(style.label, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = palette.ink)
                            Text(style.subtitle, fontSize = 11.sp, color = palette.mutedInk)
                        }
                        if (selected) {
                            SunpopSparkBadge(label = "ACTIVE", palette = palette)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Show Acoustic Spec Strip", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                Switch(
                    checked = recipe.showSpecStrip,
                    onCheckedChange = { PlayerStyleManager.update(context, recipe.copy(showSpecStrip = it)) }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Show Spark Wildcard Pill", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                Switch(
                    checked = recipe.showSparkBadge,
                    onCheckedChange = { PlayerStyleManager.update(context, recipe.copy(showSparkBadge = it)) }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * KILO v3.9.0 — Serendipity 4+1 ("Spark Engine") Discovery Settings Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SparkDiscoveryStudioSheet(
    palette: SunpopPalette = LocalSunpopPalette.current,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val settings by SparkDiscoveryEngine.settings.collectAsState()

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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Spark 4+1 Engine", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = palette.ink)
                SunpopSparkBadge(label = settings.intensity.badgeText, palette = palette)
            }
            Text(
                "4 MMR-diversified Core tracks paired with 1 rotating Wildcard lane (Cross-Genre, Era Hop, Language, Hidden Gem, Unheard Artist).",
                fontSize = 12.sp,
                color = palette.mutedInk
            )

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SparkIntensity.entries.forEach { inten ->
                    val sel = settings.intensity == inten
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) palette.sparkLime else palette.elevated)
                            .border(1.dp, palette.mutedInk.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                            .clickable { SparkDiscoveryEngine.updateSettings(context, settings.copy(intensity = inten)) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(inten.label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (sel) palette.sparkInk else palette.ink)
                    }
                }
            }

            Text("Familiarity (MMR λ = ${String.format("%.2f", settings.familiarity)})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink, style = TextStyle(fontFeatureSettings = "tnum"))
            Slider(
                value = settings.familiarity,
                onValueChange = { SparkDiscoveryEngine.updateSettings(context, settings.copy(familiarity = it)) },
                valueRange = 0.45f..0.85f
            )

            Text("Energy Bias (${(settings.energy * 100).toInt()}%)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink, style = TextStyle(fontFeatureSettings = "tnum"))
            Slider(
                value = settings.energy,
                onValueChange = { SparkDiscoveryEngine.updateSettings(context, settings.copy(energy = it)) },
                valueRange = 0f..1f
            )

            Text("Era Balance (${(settings.eraBias * 100).toInt()}% newer)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.ink, style = TextStyle(fontFeatureSettings = "tnum"))
            Slider(
                value = settings.eraBias,
                onValueChange = { SparkDiscoveryEngine.updateSettings(context, settings.copy(eraBias = it)) },
                valueRange = 0f..1f
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}
