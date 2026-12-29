package com.example.kilo.ui.sunpop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Full HSV Color Wheel + Saturation/Brightness Bar + `#RRGGBB` Hex Input +
 * RGB Sliders + Recent Swatch Tray.
 */
@Composable
fun SunpopHsvColorPicker(
    initialColor: Color,
    recentSwatches: List<Long>,
    palette: SunpopPalette = LocalSunpopPalette.current,
    onColorChanged: (Color) -> Unit
) {
    val initHsv = remember(initialColor) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(initialColor.toArgb(), arr)
        arr
    }
    var hue by remember(initialColor) { mutableFloatStateOf(initHsv[0]) }
    var sat by remember(initialColor) { mutableFloatStateOf(initHsv[1]) }
    var value by remember(initialColor) { mutableFloatStateOf(initHsv[2]) }
    val currentColor = Color.hsv(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    val argb = currentColor.toArgb()
    var hexInput by remember(argb) { mutableStateOf(String.format("#%06X", argb and 0xFFFFFF)) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // HSV Wheel
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = minOf(cx, cy)
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val dist = hypot(dx, dy).coerceAtMost(r)
                            val angle = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0).toFloat()
                            hue = angle
                            sat = (dist / r).coerceIn(0f, 1f)
                            onColorChanged(Color.hsv(hue, sat, value))
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = minOf(cx, cy)
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val dist = hypot(dx, dy).coerceAtMost(r)
                            val angle = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0).toFloat()
                            hue = angle
                            sat = (dist / r).coerceIn(0f, 1f)
                            onColorChanged(Color.hsv(hue, sat, value))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(136.dp)) {
                    val r = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val sweepColors = listOf(
                        Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                    )
                    drawCircle(brush = Brush.sweepGradient(sweepColors, center), radius = r, center = center)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color.White, Color.Transparent), center, r),
                        radius = r,
                        center = center
                    )
                    // Selection reticle
                    val rad = Math.toRadians(hue.toDouble())
                    val px = center.x + (cos(rad) * sat * r).toFloat()
                    val py = center.y + (sin(rad) * sat * r).toFloat()
                    drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(px, py), style = Stroke(2.5.dp.toPx()))
                    drawCircle(Color.Black.copy(alpha = 0.45f), radius = 10.5.dp.toPx(), center = Offset(px, py), style = Stroke(1.dp.toPx()))
                }
            }

            // Live Swatch + Hex Box
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(currentColor)
                        .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw.take(7)
                        if (raw.startsWith("#") && raw.length == 7) {
                            runCatching { android.graphics.Color.parseColor(raw) }.getOrNull()?.let { parsed ->
                                val c = Color(parsed)
                                val arr = FloatArray(3)
                                android.graphics.Color.colorToHSV(parsed, arr)
                                hue = arr[0]; sat = arr[1]; value = arr[2]
                                onColorChanged(c)
                            }
                        }
                    },
                    label = { Text("#RRGGBB", fontSize = 10.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontFeatureSettings = "tnum", fontSize = 13.sp, color = palette.ink)
                )
            }
        }

        // Brightness / Saturation sliders
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("Brightness (${(value * 100).toInt()}%)", fontSize = 11.sp, color = palette.mutedInk, style = TextStyle(fontFeatureSettings = "tnum"))
            Slider(
                value = value,
                onValueChange = {
                    value = it
                    onColorChanged(Color.hsv(hue, sat, value))
                },
                valueRange = 0.05f..1f
            )
            val rInt = android.graphics.Color.red(argb)
            val gInt = android.graphics.Color.green(argb)
            val bInt = android.graphics.Color.blue(argb)
            Text("RGB: $rInt, $gInt, $bInt", fontSize = 10.sp, color = palette.mutedInk, style = TextStyle(fontFeatureSettings = "tnum"))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Slider(
                    value = rInt / 255f,
                    onValueChange = {
                        val c = Color(it, gInt / 255f, bInt / 255f)
                        onColorChanged(c)
                    },
                    modifier = Modifier.weight(1f)
                )
                Slider(
                    value = gInt / 255f,
                    onValueChange = {
                        val c = Color(rInt / 255f, it, bInt / 255f)
                        onColorChanged(c)
                    },
                    modifier = Modifier.weight(1f)
                )
                Slider(
                    value = bInt / 255f,
                    onValueChange = {
                        val c = Color(rInt / 255f, gInt / 255f, it)
                        onColorChanged(c)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Recent Swatch Tray
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Swatches", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.mutedInk)
            recentSwatches.take(8).forEach { hex ->
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(1.5.dp, Color.White, CircleShape)
                        .clickable { onColorChanged(Color(hex)) }
                )
            }
        }
    }
}
