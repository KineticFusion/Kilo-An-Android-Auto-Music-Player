package com.example.kilo.ui.player

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.example.kilo.ui.components.KiloCard
import com.example.kilo.ui.design.KiloSpacing
import com.example.kilo.ui.design.LocalKiloDesign

/**
 * Settings UI for floating mini-player preferences.
 */
@Composable
fun FloatingPlayerSettings(
    context: Context,
    onSettingsChanged: () -> Unit
) {
    val prefs = context.getSharedPreferences("kilo_prefs", Context.MODE_PRIVATE)

    var showMiniPlayer by remember { mutableStateOf(prefs.getBoolean("showMiniPlayer", true)) }
    var compactMode by remember { mutableStateOf(prefs.getBoolean("compactPlayer", false)) }
    var snapToEdges by remember { mutableStateOf(prefs.getBoolean("snapToEdges", true)) }
    var showArtwork by remember { mutableStateOf(prefs.getBoolean("showArtworkInBubble", true)) }
    var showProgress by remember { mutableStateOf(prefs.getBoolean("showProgressInBubble", true)) }

    KiloCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = KiloSpacing.standard, vertical = KiloSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Floating Mini Player",
                    color = LocalKiloDesign.current.foreground,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = "Show a draggable playback bubble over other apps",
                    color = LocalKiloDesign.current.muted,
                    fontSize = 13.sp
                )
            }
            Switch(
                checked = showMiniPlayer,
                onCheckedChange = { enabled ->
                    showMiniPlayer = enabled
                    prefs.edit().putBoolean("showMiniPlayer", enabled).apply()
                    onSettingsChanged()
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = LocalKiloDesign.current.accent,
                    checkedTrackColor = LocalKiloDesign.current.accent.copy(alpha = 0.3f),
                    uncheckedThumbColor = LocalKiloDesign.current.muted,
                    uncheckedTrackColor = LocalKiloDesign.current.muted.copy(alpha = 0.3f)
                )
            )
        }
    }

    if (showMiniPlayer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KiloSpacing.standard)
        ) {
            SettingRow(
                title = "Compact Mode",
                subtitle = "Reduce bubble size when collapsed",
                checked = compactMode,
                onCheckedChange = { enabled ->
                    compactMode = enabled
                    prefs.edit().putBoolean("compactPlayer", enabled).apply()
                    onSettingsChanged()
                }
            )

            SettingRow(
                title = "Snap to Edges",
                subtitle = "Automatically snap bubble to screen edges",
                checked = snapToEdges,
                onCheckedChange = { enabled ->
                    snapToEdges = enabled
                    prefs.edit().putBoolean("snapToEdges", enabled).apply()
                    onSettingsChanged()
                }
            )

            SettingRow(
                title = "Show Artwork",
                subtitle = "Display track artwork in the bubble",
                checked = showArtwork,
                onCheckedChange = { enabled ->
                    showArtwork = enabled
                    prefs.edit().putBoolean("showArtworkInBubble", enabled).apply()
                    onSettingsChanged()
                }
            )

            SettingRow(
                title = "Show Progress",
                subtitle = "Display playback progress ring around bubble",
                checked = showProgress,
                onCheckedChange = { enabled ->
                    showProgress = enabled
                    prefs.edit().putBoolean("showProgressInBubble", enabled).apply()
                    onSettingsChanged()
                }
            )
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    KiloCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = KiloSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = LocalKiloDesign.current.foreground,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    fontSize = 15.sp
                )
                Text(
                    text = subtitle,
                    color = LocalKiloDesign.current.muted,
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = LocalKiloDesign.current.accent,
                    checkedTrackColor = LocalKiloDesign.current.accent.copy(alpha = 0.3f),
                    uncheckedThumbColor = LocalKiloDesign.current.muted,
                    uncheckedTrackColor = LocalKiloDesign.current.muted.copy(alpha = 0.3f)
                )
            )
        }
    }
}