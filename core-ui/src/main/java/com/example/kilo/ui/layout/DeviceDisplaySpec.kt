package com.example.kilo.ui.layout

import android.content.res.Configuration
import android.util.DisplayMetrics
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class DeviceFormFactor {
    COMPACT_FOLDED_PHONE,
    STANDARD_PHONE,
    LARGE_PHONE,
    UNFOLDED_FOLDABLE,
    TABLET
}

/**
 * Silently inspects display metrics and window configuration (zero permissions required)
 * to calibrate UI density and fold state across 5.8" folded cover screens, 6.1"-6.9" phones,
 * unfolded foldables, and 10"+ tablets.
 */
data class DeviceDisplaySpec(
    val diagonalInches: Float,
    val rawWidthDp: Int,
    val rawHeightDp: Int,
    val smallestWidthDp: Int,
    val aspectRatio: Float,
    val formFactor: DeviceFormFactor,
    val foldState: FoldState,
    val uiScale: Float,
    val fontScaleMultiplier: Float
)

object DeviceDisplayAnalyzer {
    fun analyze(
        displayMetrics: DisplayMetrics,
        configuration: Configuration,
        userCompactDensity: Boolean = false
    ): DeviceDisplaySpec {
        val density = displayMetrics.density.coerceAtLeast(0.75f)
        val rawWidthDp = configuration.screenWidthDp.takeIf { it > 0 }
            ?: (displayMetrics.widthPixels / density).toInt()
        val rawHeightDp = configuration.screenHeightDp.takeIf { it > 0 }
            ?: (displayMetrics.heightPixels / density).toInt()
        val smallestWidthDp = configuration.smallestScreenWidthDp.takeIf { it > 0 }
            ?: min(rawWidthDp, rawHeightDp)

        val shortDp = min(rawWidthDp, rawHeightDp).coerceAtLeast(1)
        val longDp = max(rawWidthDp, rawHeightDp).coerceAtLeast(1)
        val shortOverLong = shortDp.toFloat() / longDp.toFloat()

        val widthInches = if (displayMetrics.xdpi > 50f) displayMetrics.widthPixels / displayMetrics.xdpi else 0f
        val heightInches = if (displayMetrics.ydpi > 50f) displayMetrics.heightPixels / displayMetrics.ydpi else 0f
        val rawDiagonal = if (widthInches > 0f && heightInches > 0f) {
            hypot(widthInches.toDouble(), heightInches.toDouble()).toFloat()
        } else 0f
        val diagonalInches = if (rawDiagonal in 3.5f..18.5f) {
            rawDiagonal
        } else {
            // Fallback estimate from dp when OEM xdpi/ydpi is unset (160 dpi = 1 inch)
            hypot(rawWidthDp / 160.0, rawHeightDp / 160.0).toFloat()
        }

        val isFoldedCover = (shortOverLong < 0.46f && shortDp <= 410) ||
            (diagonalInches in 3.5f..6.05f && shortDp < 375)

        val isUnfoldedFoldable = !isFoldedCover && (
            (shortDp in 540..780 && shortOverLong >= 0.70f && diagonalInches < 9.0f) ||
                (diagonalInches in 6.95f..8.75f && shortOverLong >= 0.70f && shortDp >= 500)
            )

        val isTablet = !isFoldedCover && !isUnfoldedFoldable && (
            shortDp >= 600 || diagonalInches >= 8.75f || longDp >= 980
            )

        val isLargePhone = !isFoldedCover && !isUnfoldedFoldable && !isTablet && (
            diagonalInches >= 6.45f || shortDp >= 400 || longDp >= 860
            )

        val formFactor = when {
            isFoldedCover -> DeviceFormFactor.COMPACT_FOLDED_PHONE
            isUnfoldedFoldable -> DeviceFormFactor.UNFOLDED_FOLDABLE
            isTablet -> DeviceFormFactor.TABLET
            isLargePhone -> DeviceFormFactor.LARGE_PHONE
            else -> DeviceFormFactor.STANDARD_PHONE
        }

        val foldState = when (formFactor) {
            DeviceFormFactor.COMPACT_FOLDED_PHONE -> FoldState.FOLDED
            DeviceFormFactor.UNFOLDED_FOLDABLE -> FoldState.FLAT
            else -> FoldState.UNKNOWN
        }

        // Calibrate density so normal/large phones don't feel enlarged, folded 5.8" screens fit cleanly,
        // unfolded foldables breathe with multi-column balance, and 10" tablets stay crisp.
        val baseScale = when (formFactor) {
            DeviceFormFactor.COMPACT_FOLDED_PHONE -> {
                // Target ~375-395dp effective width on narrow 5.8" cover screens
                (shortDp.toFloat() / 388f).coerceIn(0.80f, 0.90f)
            }
            DeviceFormFactor.STANDARD_PHONE -> {
                // Target ~428dp effective width so standard phones (~360-395dp raw) aren't zoomed-in
                (shortDp.toFloat() / 428f).coerceIn(0.82f, 0.91f)
            }
            DeviceFormFactor.LARGE_PHONE -> {
                // 6.5"-6.9" phones: target ~446dp effective width so cards & headers feel crisp and roomy
                (shortDp.toFloat() / 446f).coerceIn(0.83f, 0.92f)
            }
            DeviceFormFactor.UNFOLDED_FOLDABLE -> {
                // Inner foldable screen: slight refinement so 3-column layouts sit comfortably
                if (shortDp < 620) 0.92f else 0.95f
            }
            DeviceFormFactor.TABLET -> {
                // 10"+ tablets: preserve spacious native scale, slightly tighten smaller 8.5"-9.5" slates
                when {
                    diagonalInches >= 11.5f || shortDp >= 840 -> 1.02f
                    shortDp < 660 -> 0.94f
                    else -> 0.98f
                }
            }
        }

        val compactAdjustment = if (userCompactDensity) 0.94f else 1.0f
        val finalUiScale = (baseScale * compactAdjustment).coerceIn(0.76f, 1.05f)
        // Keep typography proportional without shrinking below comfortable readability
        val fontScaleMultiplier = when (formFactor) {
            DeviceFormFactor.COMPACT_FOLDED_PHONE -> 0.95f
            DeviceFormFactor.STANDARD_PHONE, DeviceFormFactor.LARGE_PHONE -> 0.96f
            DeviceFormFactor.UNFOLDED_FOLDABLE -> 0.98f
            DeviceFormFactor.TABLET -> 1.0f
        }

        return DeviceDisplaySpec(
            diagonalInches = diagonalInches,
            rawWidthDp = rawWidthDp,
            rawHeightDp = rawHeightDp,
            smallestWidthDp = smallestWidthDp,
            aspectRatio = shortOverLong,
            formFactor = formFactor,
            foldState = foldState,
            uiScale = finalUiScale,
            fontScaleMultiplier = fontScaleMultiplier
        )
    }
}
