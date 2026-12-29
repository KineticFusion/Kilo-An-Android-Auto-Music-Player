package com.example.kilo.ui.sunpop.aa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.toArgb
import com.example.kilo.playback.ArtworkFileProvider
import com.example.kilo.ui.sunpop.SunpopThemeId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * KILO v3.9.0 — Off-Screen Sunpop Android Auto Artwork Baker.
 *
 * Bakes Sunpop sticker frames, 01–06 gradient Mix borders, peeking translucent optical discs,
 * arched tops, ticket headers, postcard frames, double-neon rings, and crisp corner index/SPARK/FLAC
 * pills directly onto cached 512x512 (or 256x256) bitmaps served via ArtworkFileProvider URIs.
 * Zero tilt (0f) locked for road safety.
 */
object SunpopAaArtworkBaker {
    private const val PREFS = "kilo_sunpop_aa_prefs"
    private const val KEY_AUTO_NIGHT = "auto_night_twilight_pop"
    private val memCache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun isAutoNightEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_NIGHT, true)

    fun setAutoNightEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_NIGHT, enabled).apply()
    }

    fun buildCacheKey(
        trackOrMixId: String,
        themeId: SunpopThemeId,
        isNight: Boolean,
        indexLabel: String? = null,
        isSpark: Boolean = false,
        isFlac: Boolean = false,
        sizePx: Int = 512
    ): String {
        val cleanId = trackOrMixId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)
        val flags = "${if (isNight) "N" else "D"}${if (isSpark) "S" else ""}${if (isFlac) "F" else ""}${indexLabel.orEmpty()}"
        return "aa_${cleanId}_${themeId.spec.number}_${flags}_$sizePx"
    }

    suspend fun bakeAndCacheUri(
        context: Context,
        source: Bitmap,
        trackOrMixId: String,
        themeId: SunpopThemeId,
        isNight: Boolean,
        indexLabel: String? = null,
        isSpark: Boolean = false,
        isFlac: Boolean = false,
        sizePx: Int = 512
    ): Uri = withContext(Dispatchers.Default) {
        val key = buildCacheKey(trackOrMixId, themeId, isNight, indexLabel, isSpark, isFlac, sizePx)
        val cacheDir = File(context.cacheDir, "artwork_cache").apply { mkdirs() }
        val file = File(cacheDir, "$key.jpg")
        if (!file.exists()) {
            val baked = bakeBitmap(source, themeId, isNight, indexLabel, isSpark, isFlac, sizePx)
            val tmp = File(cacheDir, "$key.part")
            runCatching {
                FileOutputStream(tmp).use { out ->
                    baked.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    out.flush()
                }
                tmp.renameTo(file)
            }.onFailure { runCatching { tmp.delete() } }
        }
        ArtworkFileProvider.getArtworkUri(context, key)
    }

    fun bakeBitmap(
        source: Bitmap,
        themeId: SunpopThemeId,
        isNight: Boolean,
        indexLabel: String? = null,
        isSpark: Boolean = false,
        isFlac: Boolean = false,
        sizePx: Int = 512
    ): Bitmap {
        val key = buildCacheKey("${source.generationId}", themeId, isNight, indexLabel, isSpark, isFlac, sizePx)
        memCache.get(key)?.let { return it }

        val aaCfg = SunpopAaThemeCatalog.resolveForAuto(themeId, isNightMode = isNight)
        val spec = aaCfg.themeId.spec
        val bake = aaCfg.artBakeConfig

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val s = sizePx.toFloat()

        // 1. Background canvas gradient
        val bgStops = spec.canvasStops.map { it.toArgb() }.toIntArray()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, s, s,
                if (bgStops.size >= 2) bgStops else intArrayOf(bgStops[0], bgStops[0]),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, s, s, bgPaint)

        // Safe margin + art square sizing
        val margin = s * 0.08f
        val artSize = s * 0.72f
        val discRadius = artSize * 0.42f
        val artTop = if (bake.discPeekSide == AaDiscPeekSide.TOP_RIGHT) s * 0.19f else (s - artSize) / 2f
        val artLeft = when (bake.discPeekSide) {
            AaDiscPeekSide.RIGHT -> margin
            AaDiscPeekSide.LEFT -> s - margin - artSize
            else -> (s - artSize) / 2f
        }
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)

        // 2. Peeking translucent optical disc (0f tilt)
        if (bake.discPeekSide != AaDiscPeekSide.NONE) {
            val discCx = when (bake.discPeekSide) {
                AaDiscPeekSide.RIGHT -> artRect.right + artSize * 0.03f
                AaDiscPeekSide.LEFT -> artRect.left - artSize * 0.03f
                AaDiscPeekSide.TOP_RIGHT -> artRect.centerX() + artSize * 0.06f
                else -> artRect.centerX()
            }
            val discCy = when (bake.discPeekSide) {
                AaDiscPeekSide.TOP_RIGHT -> artRect.top + artSize * 0.06f
                else -> artRect.centerY()
            }
            val dStart = bake.discTintStart.toArgb()
            val dEnd = bake.discTintEnd.toArgb()
            val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = SweepGradient(
                    discCx, discCy,
                    intArrayOf(dStart, android.graphics.Color.WHITE, dEnd, dStart),
                    null
                )
            }
            canvas.drawCircle(discCx, discCy, discRadius, discPaint)
            val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgStops[0] }
            canvas.drawCircle(discCx, discCy, discRadius * 0.27f, holePaint)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s * 0.008f
                color = android.graphics.Color.argb(220, 255, 255, 255)
            }
            canvas.drawCircle(discCx, discCy, discRadius, rimPaint)
            canvas.drawCircle(discCx, discCy, discRadius * 0.27f, rimPaint)
        }

        // 3. Soft offset shadow / bloom
        val cornerPx = artSize * bake.cornerRadiusPercent
        val outerRadii = if (bake.frameStyle == AaArtFrameStyle.ARCH_TOP) {
            floatArrayOf(artSize * 0.48f, artSize * 0.48f, artSize * 0.48f, artSize * 0.48f, cornerPx, cornerPx, cornerPx, cornerPx)
        } else {
            FloatArray(8) { cornerPx }
        }
        val shadowOffset = if (bake.frameStyle == AaArtFrameStyle.OFFSET_STICKER) s * 0.018f else s * 0.012f
        val shadowRect = RectF(artRect).apply { offset(shadowOffset, shadowOffset * 1.4f) }
        val shadowPath = Path().apply { addRoundRect(shadowRect, outerRadii, Path.Direction.CW) }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (bake.frameStyle == AaArtFrameStyle.OFFSET_STICKER) {
                android.graphics.Color.argb(60, 20, 24, 36)
            } else {
                android.graphics.Color.argb(46, 255, 110, 72)
            }
        }
        canvas.drawPath(shadowPath, shadowPaint)

        // 4. Outer frame (white sticker, cartridge gradient, double neon, ticket header, postcard)
        val borderPx = artSize * bake.borderPercent
        val framePath = Path().apply { addRoundRect(artRect, outerRadii, Path.Direction.CW) }
        val frameColor = when (bake.frameStyle) {
            AaArtFrameStyle.CARTRIDGE, AaArtFrameStyle.TICKET_HEADER -> spec.ctaFill.toArgb()
            AaArtFrameStyle.FROST_GLOW -> if (spec.isDark) android.graphics.Color.argb(210, 45, 54, 94) else android.graphics.Color.WHITE
            else -> android.graphics.Color.WHITE
        }
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = frameColor }
        canvas.drawPath(framePath, framePaint)

        if (bake.frameStyle == AaArtFrameStyle.DOUBLE_NEON) {
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s * 0.014f
                shader = LinearGradient(
                    artRect.left, artRect.top, artRect.right, artRect.bottom,
                    bake.discTintStart.toArgb(), bake.discTintEnd.toArgb(), Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(framePath, ringPaint)
        }

        // 5. Clipped album cover inside frame
        val topExtra = if (bake.frameStyle == AaArtFrameStyle.TICKET_HEADER) artSize * 0.11f else 0f
        val innerRect = RectF(
            artRect.left + borderPx,
            artRect.top + borderPx + topExtra,
            artRect.right - borderPx,
            artRect.bottom - borderPx
        )
        val innerCorner = (cornerPx - borderPx * 0.6f).coerceAtLeast(s * 0.02f)
        val innerRadii = if (bake.frameStyle == AaArtFrameStyle.ARCH_TOP) {
            floatArrayOf(innerRect.width() * 0.45f, innerRect.width() * 0.45f, innerRect.width() * 0.45f, innerRect.width() * 0.45f, innerCorner, innerCorner, innerCorner, innerCorner)
        } else {
            FloatArray(8) { innerCorner }
        }
        val innerPath = Path().apply { addRoundRect(innerRect, innerRadii, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(innerPath)
        val scaled = Bitmap.createScaledBitmap(source, innerRect.width().toInt().coerceAtLeast(1), innerRect.height().toInt().coerceAtLeast(1), true)
        canvas.drawBitmap(scaled, innerRect.left, innerRect.top, Paint(Paint.FILTER_BITMAP_FLAG))
        if (scaled !== source) scaled.recycle()
        canvas.restore()

        // 6. Optional minimal index tag / SPARK / FLAC pill (skipped for tiny thumbnails < 128px)
        if (sizePx >= 192) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = s * 0.048f
            }
            if (!indexLabel.isNullOrBlank() && bake.showIndexTag) {
                val pillW = s * 0.13f
                val pillH = s * 0.08f
                val pillRect = if (bake.frameStyle == AaArtFrameStyle.TICKET_HEADER) {
                    RectF(artRect.centerX() - pillW / 2f, artRect.top + borderPx * 0.5f, artRect.centerX() + pillW / 2f, artRect.top + borderPx * 0.5f + pillH)
                } else {
                    RectF(innerRect.left + s * 0.02f, innerRect.top + s * 0.02f, innerRect.left + s * 0.02f + pillW, innerRect.top + s * 0.02f + pillH)
                }
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(190, 20, 25, 38) }
                canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, badgeBg)
                textPaint.color = android.graphics.Color.WHITE
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(indexLabel.take(2), pillRect.centerX(), pillRect.centerY() + textPaint.textSize * 0.35f, textPaint)
            }
            if (isSpark || bake.showSparkBadge || isFlac || bake.showFlacSeal) {
                val label = if (isSpark || bake.showSparkBadge) "SPARK" else "FLAC"
                val pillW = s * 0.22f
                val pillH = s * 0.078f
                val pillRect = RectF(
                    innerRect.right - pillW - s * 0.02f,
                    innerRect.bottom - pillH - s * 0.02f,
                    innerRect.right - s * 0.02f,
                    innerRect.bottom - s * 0.02f
                )
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (label == "SPARK") spec.sparkFill.toArgb() else spec.ctaFill.toArgb()
                }
                canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, badgeBg)
                textPaint.color = if (label == "SPARK") spec.sparkInk.toArgb() else android.graphics.Color.WHITE
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.textSize = s * 0.036f
                canvas.drawText(label, pillRect.centerX(), pillRect.centerY() + textPaint.textSize * 0.35f, textPaint)
            }
        }

        memCache.put(key, out)
        return out
    }
}
