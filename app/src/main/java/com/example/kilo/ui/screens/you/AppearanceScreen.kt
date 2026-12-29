package com.example.kilo.ui.screens.you

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.MainViewModel
import com.example.kilo.models.AppTheme
import com.example.kilo.models.HomeLayout
import com.example.kilo.models.PlayerStyle
import com.example.kilo.ui.components.GlassCard
import com.example.kilo.ui.design.LocalKiloDesign
import com.example.kilo.ui.sunpop.LocalSunpopPalette
import androidx.compose.ui.graphics.luminance

/**
 * Live Interactive Appearance Hub (PRD Phase 4, Section 5).
 *
 * Features:
 * - Pinned Top Live Preview Stage showing theme, player style, and home layout
 * - 15 App Themes Grid with swatch previews
 * - Player Styles Selector Cards
 * - Home Layouts Selector Cards
 */
@Composable
fun AppearanceScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val p = LocalSunpopPalette.current
    val currentTheme = AppTheme.fromId(state.activeSkin.name)
    val currentStyle = PlayerStyle.fromId(state.selectedPlayerStyleId)
    val currentLayout = HomeLayout.fromId(state.homeLayoutId)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .padding(16.dp),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        // Top Live Preview Stage
        item {
            Text(
                text = "Live Preview",
                color = p.ctaFill,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            LivePreviewStage(
                theme = currentTheme,
                style = currentStyle,
                layout = currentLayout
            )
            Spacer(modifier = Modifier.height(24.dp))
        }

        // Section 1: 15 App Themes Selector
        item {
            Text(
                text = "App Themes (15 Presets)",
                color = currentTheme.primaryAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        items(AppTheme.values().toList().chunked(3)) { themeRow ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                themeRow.forEach { theme ->
                    val isSelected = theme == currentTheme
                    ThemeSwatchCard(
                        theme = theme,
                        isSelected = isSelected,
                        onClick = { vm.setAppTheme(theme.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Section 2: Player Styles Selector
        item {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Player Styles",
                color = currentTheme.primaryAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            PlayerStyle.values().forEach { style ->
                val isSelected = style == currentStyle
                PlayerStyleCard(
                    style = style,
                    isSelected = isSelected,
                    theme = currentTheme,
                    onClick = { vm.setPlayerStyle(style.id) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Section 3: Home Layouts Selector
        item {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Home Feed Layouts",
                color = currentTheme.primaryAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            HomeLayout.values().forEach { layout ->
                val isSelected = layout == currentLayout
                HomeLayoutCard(
                    layout = layout,
                    isSelected = isSelected,
                    theme = currentTheme,
                    onClick = { vm.setHomeLayout(layout.id) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LivePreviewStage(
    theme: AppTheme,
    style: PlayerStyle,
    layout: HomeLayout
) {
    val p = LocalSunpopPalette.current
    val onAccent = if (theme.primaryAccent.luminance() > 0.55f) Color(0xFF151826) else Color.White
    GlassCard(
        cornerRadius = 20.dp,
        tintColor = p.glassFill,
        borderColor = p.rimBottom,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kilo • ${theme.title}",
                    color = p.ctaFill,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(theme.primaryAccent)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(style.title, color = onAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(theme.secondaryAccent)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Sample Track", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Artist • ${layout.title}", color = p.mutedInk, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    theme: AppTheme,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalSunpopPalette.current
    GlassCard(
        cornerRadius = 14.dp,
        tintColor = if (isSelected) theme.primaryAccent.copy(alpha = 0.16f) else p.glassFill,
        borderColor = if (isSelected) theme.primaryAccent else p.rimBottom,
        onClick = onClick,
        modifier = modifier.height(84.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(theme.canvasBg))
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(theme.primaryAccent))
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(theme.secondaryAccent))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = theme.title,
                color = p.ink,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlayerStyleCard(
    style: PlayerStyle,
    isSelected: Boolean,
    theme: AppTheme,
    onClick: () -> Unit
) {
    val p = LocalSunpopPalette.current
    GlassCard(
        cornerRadius = 14.dp,
        tintColor = if (isSelected) p.ctaFill.copy(alpha = 0.14f) else p.glassFill,
        borderColor = if (isSelected) p.ctaFill else p.rimBottom,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(style.title, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(style.description, color = p.mutedInk, fontSize = 11.sp)
            }
            if (isSelected) {
                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = p.ctaFill, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun HomeLayoutCard(
    layout: HomeLayout,
    isSelected: Boolean,
    theme: AppTheme,
    onClick: () -> Unit
) {
    val p = LocalSunpopPalette.current
    GlassCard(
        cornerRadius = 14.dp,
        tintColor = if (isSelected) p.ctaFill.copy(alpha = 0.14f) else p.glassFill,
        borderColor = if (isSelected) p.ctaFill else p.rimBottom,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(layout.title, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(layout.description, color = p.mutedInk, fontSize = 11.sp)
            }
            if (isSelected) {
                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = p.ctaFill, modifier = Modifier.size(20.dp))
            }
        }
    }
}
