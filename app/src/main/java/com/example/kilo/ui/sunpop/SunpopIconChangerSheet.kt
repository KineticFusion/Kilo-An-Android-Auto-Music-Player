package com.example.kilo.ui.sunpop

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * KILO v3.9.0 — Bar-Phone-First Adaptive Metrics System.
 * Scales seamlessly from compact phones (<360dp), standard bar phones (360–440dp),
 * large phones (441–599dp), to foldables & tablets (>=600dp).
 */
@Immutable
data class SunpopAdaptiveMetrics(
    val screenClass: String,
    val horizontalPad: Dp,
    val sectionGap: Dp,
    val mixCardWidth: Dp,
    val mixCardHeight: Dp,
    val railExpandedWidth: Dp,
    val railCollapsedWidth: Dp,
    val bentoHeight: Dp,
    val nowSpinningCover: Dp,
    val freshPickColumns: Int
)

@Composable
fun rememberSunpopAdaptiveMetrics(): SunpopAdaptiveMetrics {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp < 360 -> SunpopAdaptiveMetrics(
            screenClass = "Compact Phone",
            horizontalPad = 10.dp,
            sectionGap = 10.dp,
            mixCardWidth = 92.dp,
            mixCardHeight = 114.dp,
            railExpandedWidth = 50.dp,
            railCollapsedWidth = 26.dp,
            bentoHeight = 118.dp,
            nowSpinningCover = 54.dp,
            freshPickColumns = 2
        )
        widthDp <= 440 -> SunpopAdaptiveMetrics(
            screenClass = "Bar Phone",
            horizontalPad = 12.dp,
            sectionGap = 13.dp,
            mixCardWidth = 102.dp,
            mixCardHeight = 126.dp,
            railExpandedWidth = 54.dp,
            railCollapsedWidth = 28.dp,
            bentoHeight = 130.dp,
            nowSpinningCover = 60.dp,
            freshPickColumns = 2
        )
        widthDp < 600 -> SunpopAdaptiveMetrics(
            screenClass = "Large Phone",
            horizontalPad = 14.dp,
            sectionGap = 15.dp,
            mixCardWidth = 110.dp,
            mixCardHeight = 136.dp,
            railExpandedWidth = 58.dp,
            railCollapsedWidth = 30.dp,
            bentoHeight = 138.dp,
            nowSpinningCover = 64.dp,
            freshPickColumns = 2
        )
        else -> SunpopAdaptiveMetrics(
            screenClass = "Foldable / Tablet",
            horizontalPad = 18.dp,
            sectionGap = 16.dp,
            mixCardWidth = 122.dp,
            mixCardHeight = 148.dp,
            railExpandedWidth = 64.dp,
            railCollapsedWidth = 32.dp,
            bentoHeight = 148.dp,
            nowSpinningCover = 70.dp,
            freshPickColumns = 3
        )
    }
}

/**
 * 15-Theme Sunpop App Icon Changer Manager & Preview Sheet.
 */
object SunpopIconManager {
    private const val PREFS = "kilo_sunpop_icon_v1"
    private const val KEY_ICON_THEME = "icon_theme_id"

    private val _iconThemeId = MutableStateFlow(SunpopThemeId.SUNPOP_CLASSIC)
    val iconThemeId: StateFlow<SunpopThemeId> = _iconThemeId.asStateFlow()

    fun load(context: Context) {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ICON_THEME, SunpopThemeId.SUNPOP_CLASSIC.name) ?: SunpopThemeId.SUNPOP_CLASSIC.name
        _iconThemeId.value = SunpopThemeId.fromLegacyOrName(raw)
    }

    fun selectIcon(context: Context, themeId: SunpopThemeId) {
        _iconThemeId.value = themeId
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ICON_THEME, themeId.name).apply()
    }
}

@Composable
fun SunpopThemedAppIcon(
    themeId: SunpopThemeId,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val sp = themeId.spec
    Box(
        modifier = modifier
            .size(size)
            .shadow(6.dp, RoundedCornerShape(size * 0.28f), ambientColor = sp.ctaFill.copy(alpha = 0.40f))
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(sp.canvasStops))
            .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center
    ) {
        // Exact Steering-Wheel × Radial EQ logo rendered in the active Sunpop theme!
        Canvas(modifier = Modifier.size(size * 0.82f)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val rInner = this.size.minDimension * 0.31f
            val rArc = this.size.minDimension * 0.36f
            val barStroke = this.size.minDimension * 0.068f
            val barCount = 13

            // Upper radial EQ bars (left 195° -> top 270° -> right 345°)
            for (i in 0 until barCount) {
                val frac = i.toFloat() / (barCount - 1)
                val deg = 165f + frac * 210f
                val rad = deg * (PI / 180.0)
                val centerDist = 1f - kotlin.math.abs(frac - 0.5f) * 2f
                val barLen = this.size.minDimension * (0.075f + centerDist * 0.09f)
                val x1 = cx + cos(rad).toFloat() * rInner
                val y1 = cy + sin(rad).toFloat() * rInner
                val x2 = cx + cos(rad).toFloat() * (rInner + barLen)
                val y2 = cy + sin(rad).toFloat() * (rInner + barLen)
                val color = if (i == barCount / 2) sp.sparkFill else sp.mixFrames[i % sp.mixFrames.size].start
                drawLine(
                    color = color,
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = barStroke,
                    cap = StrokeCap.Round
                )
            }

            // Bottom left & right steering rim arcs
            val arcStroke = Stroke(width = this.size.minDimension * 0.09f, cap = StrokeCap.Round)
            val arcTopLeft = Offset(cx - rArc, cy - rArc)
            val arcSize = Size(rArc * 2f, rArc * 2f)
            drawArc(
                color = sp.discStops.first(),
                startAngle = 104f,
                sweepAngle = 48f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = arcStroke
            )
            drawArc(
                color = sp.mixFrames.getOrElse(3) { SunpopMixFrame(sp.ctaFill, sp.ctaLip) }.start,
                startAngle = 28f,
                sweepAngle = 48f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = arcStroke
            )

            // 3 Steering-wheel spokes
            val spokeW = this.size.minDimension * 0.11f
            listOf(202f, 338f, 90f).forEach { deg ->
                val rad = deg * (PI / 180.0)
                drawLine(
                    color = sp.ctaFill,
                    start = Offset(cx + cos(rad).toFloat() * (rInner * 0.35f), cy + sin(rad).toFloat() * (rInner * 0.35f)),
                    end = Offset(cx + cos(rad).toFloat() * (rArc * 0.96f), cy + sin(rad).toFloat() * (rArc * 0.96f)),
                    strokeWidth = spokeW,
                    cap = StrokeCap.Round
                )
            }

            // Center hub with crisp white sticker rim
            drawCircle(color = Color.White, radius = this.size.minDimension * 0.155f, center = Offset(cx, cy))
            drawCircle(
                brush = Brush.linearGradient(listOf(sp.ctaFill, sp.ctaLip)),
                radius = this.size.minDimension * 0.12f,
                center = Offset(cx, cy)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SunpopIconChangerSheet(
    palette: SunpopPalette = LocalSunpopPalette.current,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val selectedIcon by SunpopIconManager.iconThemeId.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.canvas,
        contentColor = palette.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Sunpop App Icon Studio", fontSize = 21.sp, fontWeight = FontWeight.Black, color = palette.ink)
            Text(
                "Pick any of the 15 official Sunpop icon styles. The default launcher icon uses 01 · Sunpop Classic; your chosen style applies to the in-app KILO badge immediately.",
                fontSize = 12.sp,
                color = palette.mutedInk,
                lineHeight = 17.sp
            )
            SunpopThemeId.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { themeId ->
                        val active = themeId == selectedIcon
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (active) palette.ctaFill.copy(alpha = 0.14f) else palette.glassFill)
                                .border(
                                    if (active) 2.dp else 1.dp,
                                    if (active) palette.ctaFill else palette.rimBottom,
                                    RoundedCornerShape(18.dp)
                                )
                                .sunpopBounceClick { SunpopIconManager.selectIcon(context, themeId) }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SunpopThemedAppIcon(themeId = themeId, size = 54.dp)
                            Text(
                                "${themeId.spec.number} · ${themeId.spec.title.substringBefore(" ")}",
                                color = palette.ink,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Black else FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
