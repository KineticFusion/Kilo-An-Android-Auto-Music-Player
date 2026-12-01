package com.example.kilo.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.kilo.ui.design.ExpressiveTheme
import com.example.kilo.ui.design.ExpressiveThemePresets
import com.example.kilo.ui.design.ExpressiveThemeVariant

/**
 * Theme Preview - Prism-style gallery for testing design tokens and expressive variants.
 */
@Composable
fun ThemePreviewGallery() {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Design System Gallery", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text("Color Variants", style = MaterialTheme.typography.titleMedium)
            }

            items(ExpressiveThemePresets.ALL.size) { index ->
                val (name, variant) = ExpressiveThemePresets.ALL[index]
                ExpressiveTheme(variant = variant) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(name, color = MaterialTheme.colorScheme.onSurface)
                            Button(onClick = {}) { Text("Preview") }
                        }
                    }
                }
            }

            item {
                Text("Frosted Glass Effects", style = MaterialTheme.typography.titleMedium)
                FrostedTheme.FrostedCard {
                    Text("Frosted Glass Card", modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}
