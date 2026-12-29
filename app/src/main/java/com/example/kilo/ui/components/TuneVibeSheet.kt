package com.example.kilo.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.domain.discovery.DiscoveryEngine
import com.example.kilo.ui.sunpop.LocalSunpopPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TuneVibeBottomSheet(
    accent: Color,
    onPlayForgottenGems: () -> Unit,
    onDismiss: () -> Unit
) {
    val cfg by DiscoveryEngine.tuneVibe.collectAsState()
    val p = LocalSunpopPalette.current
    val sheetAccent = if (accent == Color.Unspecified) p.ctaFill else accent
    val onAccent = if (sheetAccent.luminance() > 0.55f) Color(0xFF151826) else Color.White

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.elevated,
        contentColor = p.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = sheetAccent)
                    Text("Tune Vibe · Discovery", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = p.mutedInk)
                }
            }

            VibeSliderRow(
                title = "Familiarity",
                leftLabel = "Uncharted",
                rightLabel = "Comfort",
                value = cfg.familiarity,
                accent = sheetAccent,
                onChange = { DiscoveryEngine.updateTuneVibe(cfg.copy(familiarity = it)) }
            )
            VibeSliderRow(
                title = "Energy",
                leftLabel = "Chill",
                rightLabel = "Hype",
                value = cfg.energy,
                accent = sheetAccent,
                onChange = { DiscoveryEngine.updateTuneVibe(cfg.copy(energy = it)) }
            )
            VibeSliderRow(
                title = "Era",
                leftLabel = "Classics",
                rightLabel = "New Releases",
                value = cfg.era,
                accent = sheetAccent,
                onChange = { DiscoveryEngine.updateTuneVibe(cfg.copy(era = it)) }
            )

            Button(
                onClick = {
                    onPlayForgottenGems()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = sheetAccent, contentColor = onAccent)
            ) {
                Text("Play Forgotten Gems Vault", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun VibeSliderRow(
    title: String,
    leftLabel: String,
    rightLabel: String,
    value: Float,
    accent: Color,
    onChange: (Float) -> Unit
) {
    val p = LocalSunpopPalette.current
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
            Text("${(value * 100).toInt()}%", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = p.mutedInk.copy(alpha = 0.25f))
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(leftLabel, fontSize = 11.sp, color = p.mutedInk)
            Text(rightLabel, fontSize = 11.sp, color = p.mutedInk)
        }
    }
}
