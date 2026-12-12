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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.domain.discovery.DiscoveryEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TuneVibeBottomSheet(
    accent: Color,
    onPlayForgottenGems: () -> Unit,
    onDismiss: () -> Unit
) {
    val cfg by DiscoveryEngine.tuneVibe.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D1626),
        contentColor = Color(0xFFF1F5FA)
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
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = accent)
                    Text("Tune Vibe · Discovery", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF1F5FA))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF8E9FB5))
                }
            }

            VibeSliderRow(
                title = "Familiarity",
                leftLabel = "Uncharted",
                rightLabel = "Comfort",
                value = cfg.familiarity,
                accent = accent,
                onChange = { DiscoveryEngine.updateTuneVibe(cfg.copy(familiarity = it)) }
            )
            VibeSliderRow(
                title = "Energy",
                leftLabel = "Chill",
                rightLabel = "Hype",
                value = cfg.energy,
                accent = accent,
                onChange = { DiscoveryEngine.updateTuneVibe(cfg.copy(energy = it)) }
            )
            VibeSliderRow(
                title = "Era",
                leftLabel = "Classics",
                rightLabel = "New Releases",
                value = cfg.era,
                accent = accent,
                onChange = { DiscoveryEngine.updateTuneVibe(cfg.copy(era = it)) }
            )

            Button(
                onClick = {
                    onPlayForgottenGems()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF080E18))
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
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text("${(value * 100).toInt()}%", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(leftLabel, fontSize = 11.sp, color = Color(0xFF8E9FB5))
            Text(rightLabel, fontSize = 11.sp, color = Color(0xFF8E9FB5))
        }
    }
}
