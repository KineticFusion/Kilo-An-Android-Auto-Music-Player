package com.example.kilo.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import com.example.kilo.ui.design.ExpressiveThemeVariant
import com.example.kilo.ui.design.expressiveColorScheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Dynamic Theme Color Extraction for Kilo v3.6.0
 *
 * Inspired by YumaPlayer's DynamicThemeColor.kt - extracts color palettes from album artwork
 * and generates Material 3 Expressive theme variants dynamically.
 *
 * Features:
 * - Palette extraction from Bitmap/Uri
 * - Material 3 Expressive theme variant generation
 * - Caching for performance
 * - Lifecycle-aware cleanup
 * - Multiple extraction algorithms (dominant, vibrant, muted)
 */
object DynamicThemeColor {

    // Cache for extracted palettes
    private val paletteCache = ConcurrentHashMap<String, DynamicPalette>()

    // Extraction configuration
    data class ExtractionConfig(
        val maxColors: Int = 16,
        val resizeMaxDimension: Int = 128,
        val useLumaWeighting: Boolean = true,
        val filterTransparent: Boolean = true,
        val minSaturation: Float = 0.05f,
        val minLuminance: Float = 0.05f,
        val maxLuminance: Float = 0.95f
    )

    /**
     * Dynamic color palette extracted from artwork
     */
    data class DynamicPalette(
        val dominant: Color,
        val vibrant: Color?,
        val muted: Color?,
        val darkVibrant: Color?,
        val lightVibrant: Color?,
        val darkMuted: Color?,
        val lightMuted: Color?,
        val accent: Color,
        val background: Color,
        val surface: Color,
        val onBackground: Color,
        val onSurface: Color,
        val expressiveVariant: ExpressiveThemeVariant,
        val sourceHash: String,
        val extractionTimeMs: Long
    ) {
        /**
         * Get the best primary color for UI theming
         */
        val primary: Color
            get() = vibrant ?: dominant

        /**
         * Get secondary color
         */
        val secondary: Color
            get() = lightVibrant ?: muted ?: dominant.copy(alpha = 0.7f)

        /**
         * Get tertiary color
         */
        val tertiary: Color
            get() = darkVibrant ?: darkMuted ?: dominant.copy(alpha = 0.5f)
    }

    /**
     * Extract dynamic palette from a bitmap
     */
    suspend fun fromBitmap(
        bitmap: Bitmap,
        config: ExtractionConfig = ExtractionConfig()
    ): DynamicPalette {
        return withContext(Dispatchers.Default) {
            val hash = generateBitmapHash(bitmap)
            paletteCache[hash]?.let { return@withContext it }

            val startTime = System.currentTimeMillis()
            val palette = extractPalette(bitmap, config)
            val extractionTime = System.currentTimeMillis() - startTime

            val dynamicPalette = DynamicPalette(
                dominant = palette.dominant,
                vibrant = palette.vibrant,
                muted = palette.muted,
                darkVibrant = palette.darkVibrant,
                lightVibrant = palette.lightVibrant,
                darkMuted = palette.darkMuted,
                lightMuted = palette.lightMuted,
                accent = palette.accent,
                background = palette.background,
                surface = palette.surface,
                onBackground = palette.onBackground,
                onSurface = palette.onSurface,
                expressiveVariant = palette.expressiveVariant,
                sourceHash = hash,
                extractionTimeMs = extractionTime
            )

            paletteCache[hash] = dynamicPalette
            dynamicPalette
        }
    }

    /**
     * Extract dynamic palette from a URI (album artwork)
     */
    suspend fun fromUri(
        context: Context,
        uri: Uri,
        config: ExtractionConfig = ExtractionConfig()
    ): DynamicPalette {
        return withContext(Dispatchers.IO) {
            val bitmap = loadBitmapFromUri(context, uri, config.resizeMaxDimension)
            fromBitmap(bitmap, config)
        }
    }

    /**
     * Extract dynamic palette from a file path
     */
    suspend fun fromFilePath(
        filePath: String,
        config: ExtractionConfig = ExtractionConfig()
    ): DynamicPalette {
        return withContext(Dispatchers.IO) {
            val bitmap = BitmapFactory.decodeFile(filePath)
            if (bitmap == null) throw IllegalArgumentException("Failed to decode bitmap from $filePath")
            fromBitmap(bitmap, config)
        }
    }

    /**
     * Extract dynamic palette from media metadata retriever (for audio files)
     */
    suspend fun fromMediaMetadata(
        context: Context,
        uri: Uri,
        config: ExtractionConfig = ExtractionConfig()
    ): DynamicPalette {
        return withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val artwork = retriever.getEmbeddedPicture()
                if (artwork != null) {
                    val bitmap = BitmapFactory.decodeByteArray(artwork, 0, artwork.size)
                    fromBitmap(bitmap, config)
                } else {
                    throw IllegalArgumentException("No embedded artwork found")
                }
            } finally {
                retriever.release()
            }
        }
    }

    /**
     * Internal palette extraction with multiple color candidates
     */
    private data class InternalPalette(
        val dominant: Color,
        val vibrant: Color?,
        val muted: Color?,
        val darkVibrant: Color?,
        val lightVibrant: Color?,
        val darkMuted: Color?,
        val lightMuted: Color?,
        val accent: Color,
        val background: Color,
        val surface: Color,
        val onBackground: Color,
        val onSurface: Color,
        val expressiveVariant: ExpressiveThemeVariant
    )

    private fun extractPalette(bitmap: Bitmap, config: ExtractionConfig): InternalPalette {
        // Resize bitmap for faster processing
        val processedBitmap = resizeBitmap(bitmap, config.resizeMaxDimension)

        // Extract color histogram
        val colors = extractColors(processedBitmap, config)

        // Find color candidates
        val dominant = findDominantColor(colors)
        val vibrant = findVibrantColor(colors, config)
        val muted = findMutedColor(colors, config)
        val darkVibrant = findDarkVibrantColor(colors, config)
        val lightVibrant = findLightVibrantColor(colors, config)
        val darkMuted = findDarkMutedColor(colors, config)
        val lightMuted = findLightMutedColor(colors, config)

        // Determine accent (most saturated vibrant color)
        val accent = vibrant ?: dominant

        // Generate background/surface from dominant color
        val background = generateBackground(dominant)
        val surface = generateSurface(dominant)
        val onBackground = generateOnColor(background)
        val onSurface = generateOnColor(surface)

        // Create expressive theme variant
        val expressiveVariant = createExpressiveVariant(
            primary = accent,
            secondary = lightVibrant ?: muted ?: dominant,
            tertiary = darkVibrant ?: darkMuted ?: dominant,
            background = background,
            surface = surface
        )

        return InternalPalette(
            dominant = dominant,
            vibrant = vibrant,
            muted = muted,
            darkVibrant = darkVibrant,
            lightVibrant = lightVibrant,
            darkMuted = darkMuted,
            lightMuted = lightMuted,
            accent = accent,
            background = background,
            surface = surface,
            onBackground = onBackground,
            onSurface = onSurface,
            expressiveVariant = expressiveVariant
        )
    }

    /**
     * Extract colors from bitmap into a list with frequency
     */
    private fun extractColors(bitmap: Bitmap, config: ExtractionConfig): List<ColorData> {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val colorMap = mutableMapOf<Int, Int>()

        for (pixel in pixels) {
            val alpha = AndroidColor.alpha(pixel)
            if (config.filterTransparent && alpha < 128) continue

            val red = AndroidColor.red(pixel)
            val green = AndroidColor.green(pixel)
            val blue = AndroidColor.blue(pixel)

            // Convert to HSL for saturation/luminance filtering
            val hsl = rgbToHsl(red, green, blue)
            if (config.useLumaWeighting) {
                if (hsl.saturation < config.minSaturation) continue
                if (hsl.luminance < config.minLuminance || hsl.luminance > config.maxLuminance) continue
            }

            val colorKey = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
            colorMap[colorKey] = colorMap.getOrDefault(colorKey, 0) + 1
        }

        // Sort by frequency and take top colors
        return colorMap.entries
            .sortedByDescending { it.value }
            .take(config.maxColors)
            .map { entry ->
                val color = entry.key
                val count = entry.value
                val alpha = (color shr 24) and 0xFF
                val red = (color shr 16) and 0xFF
                val green = (color shr 8) and 0xFF
                val blue = color and 0xFF
                val hsl = rgbToHsl(red, green, blue)
                ColorData(Color(color.toLong() and 0xFFFFFFFFL), count.toFloat() / pixels.size, hsl)
            }
    }

    /**
     * Find dominant color (most frequent)
     */
    private fun findDominantColor(colors: List<ColorData>): Color {
        val fallback = androidx.compose.ui.graphics.Color(0xFF4A6FA5.toLong())
        return colors.firstOrNull()?.color ?: fallback
    }

    /**
     * Find vibrant color (high saturation, medium luminance)
     */
    private fun findVibrantColor(colors: List<ColorData>, config: ExtractionConfig): Color? {
        return colors
            .filter { it.hsl.saturation > 0.3f && it.hsl.luminance in 0.3f..0.7f }
            .maxByOrNull { it.frequency * it.hsl.saturation }
            ?.color
    }

    /**
     * Find muted color (low saturation)
     */
    private fun findMutedColor(colors: List<ColorData>, config: ExtractionConfig): Color? {
        return colors
            .filter { it.hsl.saturation < 0.3f && it.hsl.luminance in 0.3f..0.7f }
            .maxByOrNull { it.frequency }
            ?.color
    }

    /**
     * Find dark vibrant color
     */
    private fun findDarkVibrantColor(colors: List<ColorData>, config: ExtractionConfig): Color? {
        return colors
            .filter { it.hsl.saturation > 0.3f && it.hsl.luminance < 0.4f }
            .maxByOrNull { it.frequency * it.hsl.saturation }
            ?.color
    }

    /**
     * Find light vibrant color
     */
    private fun findLightVibrantColor(colors: List<ColorData>, config: ExtractionConfig): Color? {
        return colors
            .filter { it.hsl.saturation > 0.3f && it.hsl.luminance > 0.6f }
            .maxByOrNull { it.frequency * it.hsl.saturation }
            ?.color
    }

    /**
     * Find dark muted color
     */
    private fun findDarkMutedColor(colors: List<ColorData>, config: ExtractionConfig): Color? {
        return colors
            .filter { it.hsl.saturation < 0.3f && it.hsl.luminance < 0.4f }
            .maxByOrNull { it.frequency }
            ?.color
    }

    /**
     * Find light muted color
     */
    private fun findLightMutedColor(colors: List<ColorData>, config: ExtractionConfig): Color? {
        return colors
            .filter { it.hsl.saturation < 0.3f && it.hsl.luminance > 0.6f }
            .maxByOrNull { it.frequency }
            ?.color
    }

    /**
     * Generate background color from dominant
     */
    private fun generateBackground(dominant: Color): Color {
        val hsl = rgbToHsl(colorRed(dominant), colorGreen(dominant), colorBlue(dominant))
        // Dark background for night theme
        return hslToColor(
            hue = hsl.hue,
            saturation = (hsl.saturation * 0.3f).coerceAtMost(0.15f),
            luminance = 0.07f
        )
    }

    /**
     * Generate surface color from dominant
     */
    private fun generateSurface(dominant: Color): Color {
        val hsl = rgbToHsl(colorRed(dominant), colorGreen(dominant), colorBlue(dominant))
        return hslToColor(
            hue = hsl.hue,
            saturation = (hsl.saturation * 0.4f).coerceAtMost(0.2f),
            luminance = 0.12f
        )
    }

    /**
     * Generate on-color (text/icon color) for background/surface
     */
    private fun generateOnColor(background: Color): Color {
        val luminance = colorLuminance(background)
        return if (luminance > 0.5f) Color.Black else Color.White
    }

    /**
     * Create ExpressiveThemeVariant from extracted colors
     */
    private fun createExpressiveVariant(
        primary: Color,
        secondary: Color,
        tertiary: Color,
        background: Color,
        surface: Color
    ): ExpressiveThemeVariant {
        val primaryLuma = colorLuminance(primary)

        // Choose variant based on primary color characteristics
        val saturation = rgbToHsl(colorRed(primary), colorGreen(primary), colorBlue(primary)).saturation

        return when {
            saturation > 0.5f && primaryLuma > 0.4f -> ExpressiveThemeVariant.Vibrant(
                primary = primary,
                secondary = secondary,
                tertiary = tertiary,
                surface = surface,
                background = background
            )
            saturation > 0.5f && primaryLuma <= 0.4f -> ExpressiveThemeVariant.Bold(
                primary = primary,
                secondary = secondary,
                tertiary = tertiary,
                surface = surface,
                background = background
            )
            saturation <= 0.5f && primaryLuma > 0.4f -> ExpressiveThemeVariant.Spotlight(
                primary = primary,
                secondary = secondary,
                tertiary = tertiary,
                surface = surface,
                background = background
            )
            else -> ExpressiveThemeVariant.Calm(
                primary = primary,
                secondary = secondary,
                tertiary = tertiary,
                surface = surface,
                background = background
            )
        }
    }

    /**
     * Resize bitmap for faster processing
     */
    private fun resizeBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height

        if (width <= maxDimension && height <= maxDimension) {
            return bitmap
        }

        val scale = maxDimension.toFloat() / max(width, height).toFloat()
        val newWidth = (width * scale).toInt()
        val newHeight = (height * scale).toInt()

        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    /**
     * Load bitmap from URI
     */
    private fun loadBitmapFromUri(context: Context, uri: Uri, maxDimension: Int): Bitmap {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open input stream for $uri")

        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeStream(inputStream, null, options)
        inputStream.close()

        val width = options.outWidth
        val height = options.outHeight
        var sampleSize = 1

        while (width / sampleSize > maxDimension || height / sampleSize > maxDimension) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val inputStream2 = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open input stream for $uri")
        val bitmap = BitmapFactory.decodeStream(inputStream2, null, decodeOptions)
        inputStream2.close()

        return bitmap ?: throw IllegalArgumentException("Failed to decode bitmap from $uri")
    }

    /**
     * Generate hash for bitmap caching
     */
    private fun generateBitmapHash(bitmap: Bitmap): String {
        return "${bitmap.width}x${bitmap.height}_${bitmap.getPixel(bitmap.width / 2, bitmap.height / 2).toString(16)}"
    }

    /**
     * Clear palette cache
     */
    fun clearCache() {
        paletteCache.clear()
    }

    /**
     * Get cache size
     */
    fun getCacheSize(): Int {
        return paletteCache.size
    }

    /**
     * RGB to HSL conversion
     */
    private data class Hsl(
        val hue: Float,
        val saturation: Float,
        val luminance: Float
    )

    private fun rgbToHsl(red: Int, green: Int, blue: Int): Hsl {
        val r = red / 255f
        val g = green / 255f
        val b = blue / 255f

        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min

        var hue = 0f
        when {
            delta == 0f -> hue = 0f
            max == r -> hue = (60f * ((g - b) / delta % 6)).let { if (it < 0) it + 360f else it }
            max == g -> hue = (60f * ((b - r) / delta + 2f))
            max == b -> hue = (60f * ((r - g) / delta + 4f))
        }

        val luminance = (max + min) / 2f
        val saturation = if (delta == 0f) 0f else delta / (1f - abs(2f * luminance - 1f))

        return Hsl(hue, saturation, luminance)
    }

    /**
     * Convert HSL to Compose Color
     */
    private fun hslToColor(hue: Float, saturation: Float, luminance: Float): Color {
        val c = (1f - abs(2f * luminance - 1f)) * saturation
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = luminance - c / 2f

        var r = 0f
        var g = 0f
        var b = 0f

        when {
            hue < 60f -> { r = c; g = x; b = 0f }
            hue < 120f -> { r = x; g = c; b = 0f }
            hue < 180f -> { r = 0f; g = c; b = x }
            hue < 240f -> { r = 0f; g = x; b = c }
            hue < 300f -> { r = x; g = 0f; b = c }
            else -> { r = c; g = 0f; b = x }
        }

        val red = ((r + m) * 255).toInt().coerceIn(0, 255)
        val green = ((g + m) * 255).toInt().coerceIn(0, 255)
        val blue = ((b + m) * 255).toInt().coerceIn(0, 255)

        val colorLong = (0xFF000000.toLong() or (red.toLong() shl 16) or (green.toLong() shl 8) or blue.toLong())
        return androidx.compose.ui.graphics.Color(colorLong)
    }

    /**
     * Calculate relative luminance of a Compose Color
     */
    private fun colorLuminance(color: Color): Float {
        val r = color.red.toDouble()
        val g = color.green.toDouble()
        val b = color.blue.toDouble()

        val rs = if (r <= 0.03928) r / 12.92 else java.lang.Math.pow((r + 0.055) / 1.055, 2.4)
        val gs = if (g <= 0.03928) g / 12.92 else java.lang.Math.pow((g + 0.055) / 1.055, 2.4)
        val bs = if (b <= 0.03928) b / 12.92 else java.lang.Math.pow((b + 0.055) / 1.055, 2.4)

        return (0.2126 * rs + 0.7152 * gs + 0.0722 * bs).toFloat()
    }

    /**
     * Extract color components from Compose Color (0-255 range)
     */
    private fun colorRed(color: Color): Int = (color.red * 255).roundToInt()
    private fun colorGreen(color: Color): Int = (color.green * 255).roundToInt()
    private fun colorBlue(color: Color): Int = (color.blue * 255).roundToInt()
    private fun colorAlpha(color: Color): Int = (color.alpha * 255).roundToInt()

    /**
     * Color data with frequency and HSL
     */
    private data class ColorData(
        val color: Color,
        val frequency: Float,
        val hsl: Hsl
    )
}

/**
 * Composable for dynamic theme from artwork
 */
@Composable
fun DynamicThemeFromArtwork(
    artworkUri: String?,
    fallbackVariant: com.example.kilo.ui.design.ExpressiveThemeVariant = com.example.kilo.ui.design.ExpressiveThemePresets.INDIGO_EXPRESSIVE,
    content: @Composable (com.example.kilo.ui.design.ExpressiveThemeVariant) -> Unit
) {
    val context = LocalContext.current
    var currentVariant by remember { mutableStateOf<com.example.kilo.ui.design.ExpressiveThemeVariant?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(artworkUri) {
        if (artworkUri == null || artworkUri.isBlank()) {
            currentVariant = null
            return@LaunchedEffect
        }

        isLoading = true
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            try {
                val uri = android.net.Uri.parse(artworkUri)
                val palette = DynamicThemeColor.fromUri(context, uri)
                currentVariant = palette.expressiveVariant
            } catch (e: Exception) {
                currentVariant = null
            } finally {
                isLoading = false
            }
        }
    }

    // Use extracted variant or fallback
    val variant = currentVariant ?: fallbackVariant

    com.example.kilo.ui.design.ExpressiveTheme(
        variant = variant,
        isDark = true,
        content = { content(variant) }
    )
}

/**
 * Lifecycle-aware dynamic theme manager
 */
class DynamicThemeManager(private val context: Context) : LifecycleObserver {

    private val activeExtractions = mutableMapOf<String, kotlinx.coroutines.Job>()

    @OnLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    fun onDestroy() {
        activeExtractions.values.forEach { it.cancel() }
        activeExtractions.clear()
        DynamicThemeColor.clearCache()
    }

    suspend fun extractFromUri(uri: Uri): DynamicThemeColor.DynamicPalette {
        return DynamicThemeColor.fromUri(context, uri)
    }

    suspend fun extractFromBitmap(bitmap: Bitmap): DynamicThemeColor.DynamicPalette {
        return DynamicThemeColor.fromBitmap(bitmap)
    }

    fun extractFromUriAsync(uri: Uri, onResult: (DynamicThemeColor.DynamicPalette) -> Unit, onError: (Throwable) -> Unit) {
        val job = CoroutineScope(Dispatchers.IO).launch {
            try {
                val palette = DynamicThemeColor.fromUri(context, uri)
                withContext(Dispatchers.Main) {
                    onResult(palette)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError(e)
                }
            }
        }
        activeExtractions[uri.toString()] = job
    }

    fun cancelExtraction(uri: Uri) {
        activeExtractions.remove(uri.toString())?.cancel()
    }
}

/**
 * Compose extension for easy dynamic theme access
 */
@Composable
fun rememberDynamicThemeManager(): DynamicThemeManager {
    val context = LocalContext.current
    return remember(context) { DynamicThemeManager(context) }
}

/**
 * Quick color extraction for simple use cases
 */
suspend fun extractPrimaryColor(bitmap: Bitmap): Color {
    val palette = DynamicThemeColor.fromBitmap(bitmap)
    return palette.primary
}

suspend fun extractPrimaryColor(context: Context, uri: Uri): Color {
    val palette = DynamicThemeColor.fromUri(context, uri)
    return palette.primary
}

/**
 * Predefined night-blue fallback palettes for when extraction fails
 */
object NightBlueFallbackPalettes {
    val DEFAULT = DynamicThemeColor.DynamicPalette(
        dominant = androidx.compose.ui.graphics.Color(0xFF4A6FA5.toLong()),
        vibrant = androidx.compose.ui.graphics.Color(0xFF6B9BFF.toLong()),
        muted = androidx.compose.ui.graphics.Color(0xFF5A6FA8.toLong()),
        darkVibrant = androidx.compose.ui.graphics.Color(0xFF2D3B6E.toLong()),
        lightVibrant = androidx.compose.ui.graphics.Color(0xFF9BC1FF.toLong()),
        darkMuted = androidx.compose.ui.graphics.Color(0xFF1E2A4A.toLong()),
        lightMuted = androidx.compose.ui.graphics.Color(0xFF7A95C5.toLong()),
        accent = androidx.compose.ui.graphics.Color(0xFF6B9BFF.toLong()),
        background = androidx.compose.ui.graphics.Color(0xFF0D1122.toLong()),
        surface = androidx.compose.ui.graphics.Color(0xFF1A1F3A.toLong()),
        onBackground = androidx.compose.ui.graphics.Color.White,
        onSurface = androidx.compose.ui.graphics.Color.White,
        expressiveVariant = com.example.kilo.ui.design.ExpressiveThemePresets.INDIGO_EXPRESSIVE,
        sourceHash = "fallback_default",
        extractionTimeMs = 0
    )

    val SUNSET = DynamicThemeColor.DynamicPalette(
        dominant = androidx.compose.ui.graphics.Color(0xFFB783FF.toLong()),
        vibrant = androidx.compose.ui.graphics.Color(0xFFDA70D6.toLong()),
        muted = androidx.compose.ui.graphics.Color(0xFF9A7BB8.toLong()),
        darkVibrant = androidx.compose.ui.graphics.Color(0xFF8A2BE2.toLong()),
        lightVibrant = androidx.compose.ui.graphics.Color(0xFFE0B0FF.toLong()),
        darkMuted = androidx.compose.ui.graphics.Color(0xFF4A3A5A.toLong()),
        lightMuted = androidx.compose.ui.graphics.Color(0xFFC8A8E8.toLong()),
        accent = androidx.compose.ui.graphics.Color(0xFFDA70D6.toLong()),
        background = androidx.compose.ui.graphics.Color(0xFF1B1326.toLong()),
        surface = androidx.compose.ui.graphics.Color(0xFF2A1F3D.toLong()),
        onBackground = androidx.compose.ui.graphics.Color.White,
        onSurface = androidx.compose.ui.graphics.Color.White,
        expressiveVariant = com.example.kilo.ui.design.ExpressiveThemePresets.SUNSET_GLASS_EXPRESSIVE,
        sourceHash = "fallback_sunset",
        extractionTimeMs = 0
    )

    val OCEAN = DynamicThemeColor.DynamicPalette(
        dominant = androidx.compose.ui.graphics.Color(0xFF00B894.toLong()),
        vibrant = androidx.compose.ui.graphics.Color(0xFF00E5FF.toLong()),
        muted = androidx.compose.ui.graphics.Color(0xFF5DB8A8.toLong()),
        darkVibrant = androidx.compose.ui.graphics.Color(0xFF009688.toLong()),
        lightVibrant = androidx.compose.ui.graphics.Color(0xFF80FFE0.toLong()),
        darkMuted = androidx.compose.ui.graphics.Color(0xFF0A3D33.toLong()),
        lightMuted = androidx.compose.ui.graphics.Color(0xFF80D8C8.toLong()),
        accent = androidx.compose.ui.graphics.Color(0xFF00E5FF.toLong()),
        background = androidx.compose.ui.graphics.Color(0xFF051010.toLong()),
        surface = androidx.compose.ui.graphics.Color(0xFF0A1A1A.toLong()),
        onBackground = androidx.compose.ui.graphics.Color.White,
        onSurface = androidx.compose.ui.graphics.Color.White,
        expressiveVariant = com.example.kilo.ui.design.ExpressiveThemePresets.OCEAN_EXPRESSIVE,
        sourceHash = "fallback_ocean",
        extractionTimeMs = 0
    )
}