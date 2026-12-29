package com.example.kilo.ui.sunpop

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * KILO v3.9.0 — Portable 8-Layer `PlayerRecipe` Schema.
 * Supports full JSON export/import (`.kilo` shareable presets) with safe versioned defaults.
 */

// ── Layer 2: Case & Physical Media ──────────────────────────────────────────────────────────
enum class CaseFrameStyle(val label: String) {
    THICK_ACRYLIC_JEWEL("Jewel Case"),
    SLIM_RIMLESS("Slim Rimless"),
    VINYL_SLEEVE("Vinyl Sleeve"),
    ROUNDED_CARD("Rounded Card"),
    ARCH_CUTOUT("Arch Cutout"),
    FULL_BLEED("Full-Bleed")
}

enum class PeekingMediaType(val label: String) {
    MINIDISC("MiniDisc"),
    VINYL_RECORD("Vinyl"),
    CASSETTE_REEL("Cassette"),
    NONE("None")
}

// ── Layer 3: Companions & Riders ────────────────────────────────────────────────────────────
enum class CompanionPreset(val label: String, val glyph: String) {
    NONE("None", ""),
    RESTING_CAT("Resting Cat", "🐱"),
    SLEEPING_DOG("Sleeping Dog", "🐶"),
    TINY_PLANT("Tiny Plant", "🪴"),
    VINYL_PIN("Vinyl Pin", "💿"),
    RETRO_MASCOT("Retro Bot", "🤖"),
    CUSTOM_PNG("Custom PNG", "🖼️")
}

enum class CompanionAnchor(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right"),
    SITTING_ON_TITLE("On Title"),
    SCRUBBER_THUMB("Scrubber Rider")
}

enum class CompanionIdleAnim(val label: String) {
    BREATHE("Breathe"),
    TAIL_WAG("Tail Wag"),
    WALK_ON_PLAY("Walk on Play"),
    STATIC("Static")
}

// ── Layer 4: Mini-Image Charms ──────────────────────────────────────────────────────────────
enum class CharmFrameStyle(val label: String) {
    POLAROID("Polaroid"),
    CIRCLE_PIN("Circle Pin"),
    TORN_STAMP("Torn Stamp"),
    ACRYLIC_KEYCHAIN("Keychain"),
    DIE_CUT_STICKER("Sticker")
}

@Immutable
data class MiniImageCharm(
    val id: String,
    val uri: String = "",
    val frameStyle: CharmFrameStyle = CharmFrameStyle.POLAROID,
    val anchorCorner: Int = 0, // 0=TL, 1=TR, 2=BL, 3=BR
    val offsetX: Float = 0f,   // dp relative offset
    val offsetY: Float = 0f,
    val rotationDeg: Float = -8f, // -30..+30
    val scale: Float = 1.0f,      // 0.6..1.6
    val hasTapeOverlay: Boolean = true,
    val microCaption: String = ""
)

// ── Layer 5: Background & Lighting ──────────────────────────────────────────────────────────
enum class BackdropCanvasStyle(val label: String) {
    GALLERY_ALABASTER("Alabaster"),
    WARM_STONE("Warm Stone"),
    TWILIGHT_INDIGO("Twilight"),
    OLED_VOID("OLED Void"),
    BLURRED_COVER("Blurred Cover")
}

// ── Layer 6: Scrubber & Progress Track ──────────────────────────────────────────────────────
enum class ScrubberTrackStyle(val label: String) {
    RECESSED_GROOVE("Recessed"),
    WAVY_LINE("Wavy"),
    PEAK_WAVEFORM("Waveform"),
    ACRYLIC_TUBE("Acrylic Tube"),
    MINIMAL_HAIRLINE("Hairline")
}

enum class ScrubberThumbStyle(val label: String) {
    MACHINED_BLOCK("Block"),
    CIRCLE_BEAD("Bead"),
    SCRUBBER_RIDER("Rider"),
    HIDDEN("Hidden")
}

enum class TimestampPlacement(val label: String) {
    ENDS("Ends"),
    UNDERNEATH("Underneath"),
    ELAPSED_REMAINING("Elapsed / Rem")
}

// ── Layer 7: Transport Keycaps & Layout ─────────────────────────────────────────────────────
enum class KeycapButtonSkin(val label: String) {
    MECHANICAL_KEYCAP("Keycap Lip"),
    FLAT_ACRYLIC_DISC("Acrylic Disc"),
    FROSTED_PILL("Frosted Pill"),
    BARE_ICON("Bare Icon")
}

enum class TransportAlignment(val label: String) {
    CENTERED("Centered"),
    THUMB_RIGHT("Thumb-Right"),
    SPREAD("Spread")
}

enum class QuickActionSlot(val label: String) {
    LIKE("Like"),
    LYRICS("Lyrics"),
    AUDIO_LAB("Audio Lab"),
    SPEED("Speed"),
    QUEUE("Queue")
}

// ── Layer 8: Typography & Stickers ──────────────────────────────────────────────────────────
enum class RecipeFontStyle(val label: String) {
    DISPLAY_SANS("Display Sans"),
    FREDOKA("Fredoka"),
    INSTRUMENT_SERIF("Instrument Serif"),
    MONO_TELEMETRY("Mono Telemetry")
}

enum class TextAlignMode(val label: String) {
    CENTER("Center"),
    START("Left"),
    END("Right")
}

// ── Layer 1: Independent Color Slots ────────────────────────────────────────────────────────
@Immutable
data class RecipePaletteSlots(
    val linkToGlobalTheme: Boolean = true,
    val matchAlbumArt: Boolean = false,
    val acrylicEdgeGlowHex: Long = 0xFF00E5FF,
    val secondaryEdgeGradientHex: Long = 0xFF8A3FFC,
    val primaryKeycapHex: Long = 0xFFFF4F38,
    val scrubberFillHex: Long = 0xFFFF4F38,
    val scrubberInactiveHex: Long = 0x3319213A,
    val backgroundSurfaceHex: Long = 0xFFFFF8EC,
    val inkTextHex: Long = 0xFF19213A,
    val causticFloorSpillHex: Long = 0xFFFFB27D,
    val recentSwatches: List<Long> = listOf(
        0xFFFF4F38, 0xFF00E5FF, 0xFF8A3FFC, 0xFFC6FF00, 0xFFFFB300, 0xFF1E2B5C, 0xFF19213A, 0xFFFFF8EC
    )
) {
    fun acrylicEdgeGlow() = Color(acrylicEdgeGlowHex)
    fun secondaryEdgeGradient() = Color(secondaryEdgeGradientHex)
    fun primaryKeycap() = Color(primaryKeycapHex)
    fun scrubberFill() = Color(scrubberFillHex)
    fun scrubberInactive() = Color(scrubberInactiveHex)
    fun backgroundSurface() = Color(backgroundSurfaceHex)
    fun inkText() = Color(inkTextHex)
    fun causticFloorSpill() = Color(causticFloorSpillHex)
}

@Immutable
data class PlayerRecipe(
    val schemaVersion: Int = 1,
    val recipeName: String = "CUSTOM_01",
    // Layer 1
    val colors: RecipePaletteSlots = RecipePaletteSlots(),
    // Layer 2
    val caseFrameStyle: CaseFrameStyle = CaseFrameStyle.THICK_ACRYLIC_JEWEL,
    val cornerRadiusDp: Float = 24f,
    val bezelThicknessDp: Float = 5f,
    val peekingMedia: PeekingMediaType = PeekingMediaType.MINIDISC,
    val discTintHue: Float = 190f,
    val discSpinSpeed: Float = 1.0f,
    val peekOffsetPercent: Float = 28f,
    val caseTiltDeg: Float = -2.0f,
    // Layer 3
    val companionPreset: CompanionPreset = CompanionPreset.RESTING_CAT,
    val customCompanionUri: String = "",
    val companionAnchor: CompanionAnchor = CompanionAnchor.TOP_RIGHT,
    val companionScale: Float = 1.0f,
    val companionOffsetX: Float = 0f,
    val companionFlipH: Boolean = false,
    val companionIdleAnim: CompanionIdleAnim = CompanionIdleAnim.BREATHE,
    // Layer 4 (up to 4 pinned charms)
    val charms: List<MiniImageCharm> = emptyList(),
    // Layer 5
    val backdropStyle: BackdropCanvasStyle = BackdropCanvasStyle.WARM_STONE,
    val lightAngleDeg: Float = 38f,
    val blurRadiusDp: Float = 24f,
    val causticBleedPercent: Float = 65f,
    val grainIntensity: Float = 0.08f,
    // Layer 6
    val scrubberTrackStyle: ScrubberTrackStyle = ScrubberTrackStyle.WAVY_LINE,
    val scrubberThumbStyle: ScrubberThumbStyle = ScrubberThumbStyle.CIRCLE_BEAD,
    val trackHeightDp: Float = 5f,
    val timestampPlacement: TimestampPlacement = TimestampPlacement.ENDS,
    // Layer 7
    val buttonSkin: KeycapButtonSkin = KeycapButtonSkin.MECHANICAL_KEYCAP,
    val keycapDepthDp: Float = 4f,
    val buttonSizeDp: Float = 68f,
    val transportAlignment: TransportAlignment = TransportAlignment.CENTERED,
    val quickActions: List<QuickActionSlot> = listOf(QuickActionSlot.LIKE, QuickActionSlot.LYRICS, QuickActionSlot.AUDIO_LAB),
    val showSpecStrip: Boolean = true,
    val showSparkBadge: Boolean = true,
    // Layer 8
    val fontStyle: RecipeFontStyle = RecipeFontStyle.FREDOKA,
    val textAlign: TextAlignMode = TextAlignMode.CENTER,
    val textScale: Float = 1.0f,
    val letterSpacingSp: Float = 0f,
    val boldWeight: Boolean = true,
    val customMicroLabel: String = "PRESET // CUSTOM_01",
    val autoContrastLock: Boolean = true,
    val active: Boolean = false
)

object PlayerRecipeManager {
    private const val PREFS = "kilo_player_recipe_v1"
    private const val KEY_JSON = "active_recipe_json"

    private val _recipe = MutableStateFlow(PlayerRecipe())
    val recipe: StateFlow<PlayerRecipe> = _recipe.asStateFlow()

    fun load(context: Context) {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return
        importJson(raw)?.let { _recipe.value = it }
    }

    fun update(context: Context, updated: PlayerRecipe) {
        _recipe.value = updated
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_JSON, exportJson(updated)).apply()
    }

    fun pushRecentSwatch(context: Context, color: Color) {
        val hex = color.toArgb().toLong() and 0xFFFFFFFFL
        val cur = _recipe.value
        val next = (listOf(hex) + cur.colors.recentSwatches.filter { it != hex }).take(8)
        update(context, cur.copy(colors = cur.colors.copy(recentSwatches = next)))
    }

    fun addOrReplaceCharm(context: Context, charm: MiniImageCharm) {
        val cur = _recipe.value
        val existingIdx = cur.charms.indexOfFirst { it.id == charm.id }
        val next = if (existingIdx >= 0) {
            cur.charms.toMutableList().apply { this[existingIdx] = charm }
        } else {
            (cur.charms + charm).take(4)
        }
        update(context, cur.copy(charms = next))
    }

    fun updateCharmPosition(context: Context, id: String, offsetX: Float, offsetY: Float) {
        val cur = _recipe.value
        val next = cur.charms.map { if (it.id == id) it.copy(offsetX = offsetX, offsetY = offsetY) else it }
        update(context, cur.copy(charms = next))
    }

    fun removeCharm(context: Context, id: String) {
        val cur = _recipe.value
        update(context, cur.copy(charms = cur.charms.filterNot { it.id == id }))
    }

    fun exportJson(r: PlayerRecipe = _recipe.value): String {
        val c = JSONObject()
            .put("linkGlobal", r.colors.linkToGlobalTheme)
            .put("matchAlbum", r.colors.matchAlbumArt)
            .put("edgeGlow", r.colors.acrylicEdgeGlowHex)
            .put("edgeSec", r.colors.secondaryEdgeGradientHex)
            .put("keycap", r.colors.primaryKeycapHex)
            .put("scrubFill", r.colors.scrubberFillHex)
            .put("scrubIdle", r.colors.scrubberInactiveHex)
            .put("bg", r.colors.backgroundSurfaceHex)
            .put("ink", r.colors.inkTextHex)
            .put("caustic", r.colors.causticFloorSpillHex)
            .put("swatches", JSONArray().apply { r.colors.recentSwatches.forEach { put(it) } })

        val charmsArr = JSONArray()
        r.charms.take(4).forEach { ch ->
            charmsArr.put(
                JSONObject()
                    .put("id", ch.id)
                    .put("uri", ch.uri)
                    .put("frame", ch.frameStyle.name)
                    .put("corner", ch.anchorCorner)
                    .put("ox", ch.offsetX.toDouble())
                    .put("oy", ch.offsetY.toDouble())
                    .put("rot", ch.rotationDeg.toDouble())
                    .put("scale", ch.scale.toDouble())
                    .put("tape", ch.hasTapeOverlay)
                    .put("cap", ch.microCaption)
            )
        }

        return JSONObject()
            .put("schema", 1)
            .put("name", r.recipeName)
            .put("active", r.active)
            .put("colors", c)
            .put("caseFrame", r.caseFrameStyle.name)
            .put("cornerDp", r.cornerRadiusDp.toDouble())
            .put("bezelDp", r.bezelThicknessDp.toDouble())
            .put("peekMedia", r.peekingMedia.name)
            .put("discHue", r.discTintHue.toDouble())
            .put("discSpin", r.discSpinSpeed.toDouble())
            .put("peekPct", r.peekOffsetPercent.toDouble())
            .put("tilt", r.caseTiltDeg.toDouble())
            .put("compPreset", r.companionPreset.name)
            .put("compUri", r.customCompanionUri)
            .put("compAnchor", r.companionAnchor.name)
            .put("compScale", r.companionScale.toDouble())
            .put("compOx", r.companionOffsetX.toDouble())
            .put("compFlip", r.companionFlipH)
            .put("compAnim", r.companionIdleAnim.name)
            .put("charms", charmsArr)
            .put("backdrop", r.backdropStyle.name)
            .put("lightDeg", r.lightAngleDeg.toDouble())
            .put("blurDp", r.blurRadiusDp.toDouble())
            .put("causticPct", r.causticBleedPercent.toDouble())
            .put("grain", r.grainIntensity.toDouble())
            .put("trackStyle", r.scrubberTrackStyle.name)
            .put("thumbStyle", r.scrubberThumbStyle.name)
            .put("trackH", r.trackHeightDp.toDouble())
            .put("tsPlace", r.timestampPlacement.name)
            .put("btnSkin", r.buttonSkin.name)
            .put("keyDepth", r.keycapDepthDp.toDouble())
            .put("btnSize", r.buttonSizeDp.toDouble())
            .put("align", r.transportAlignment.name)
            .put("actions", JSONArray().apply { r.quickActions.forEach { put(it.name) } })
            .put("showSpec", r.showSpecStrip)
            .put("showSpark", r.showSparkBadge)
            .put("font", r.fontStyle.name)
            .put("textAlign", r.textAlign.name)
            .put("textScale", r.textScale.toDouble())
            .put("tracking", r.letterSpacingSp.toDouble())
            .put("bold", r.boldWeight)
            .put("microLabel", r.customMicroLabel)
            .put("wcagLock", r.autoContrastLock)
            .toString()
    }

    fun importJson(raw: String): PlayerRecipe? = runCatching {
        val o = JSONObject(raw)
        val cObj = o.optJSONObject("colors")
        val swatches = buildList {
            val arr = cObj?.optJSONArray("swatches")
            if (arr != null) for (i in 0 until arr.length()) add(arr.optLong(i))
        }.ifEmpty { RecipePaletteSlots().recentSwatches }

        val colors = if (cObj != null) {
            RecipePaletteSlots(
                linkToGlobalTheme = cObj.optBoolean("linkGlobal", true),
                matchAlbumArt = cObj.optBoolean("matchAlbum", false),
                acrylicEdgeGlowHex = cObj.optLong("edgeGlow", 0xFF00E5FF),
                secondaryEdgeGradientHex = cObj.optLong("edgeSec", 0xFF8A3FFC),
                primaryKeycapHex = cObj.optLong("keycap", 0xFFFF4F38),
                scrubberFillHex = cObj.optLong("scrubFill", 0xFFFF4F38),
                scrubberInactiveHex = cObj.optLong("scrubIdle", 0x3319213A),
                backgroundSurfaceHex = cObj.optLong("bg", 0xFFFFF8EC),
                inkTextHex = cObj.optLong("ink", 0xFF19213A),
                causticFloorSpillHex = cObj.optLong("caustic", 0xFFFFB27D),
                recentSwatches = swatches
            )
        } else RecipePaletteSlots()

        val charmsList = buildList {
            val arr = o.optJSONArray("charms")
            if (arr != null) {
                for (i in 0 until minOf(4, arr.length())) {
                    val ch = arr.optJSONObject(i) ?: continue
                    add(
                        MiniImageCharm(
                            id = ch.optString("id", "charm_$i"),
                            uri = ch.optString("uri", ""),
                            frameStyle = CharmFrameStyle.entries.firstOrNull { it.name == ch.optString("frame") } ?: CharmFrameStyle.POLAROID,
                            anchorCorner = ch.optInt("corner", i % 4).coerceIn(0, 3),
                            offsetX = ch.optDouble("ox", 0.0).toFloat(),
                            offsetY = ch.optDouble("oy", 0.0).toFloat(),
                            rotationDeg = ch.optDouble("rot", -8.0).toFloat().coerceIn(-30f, 30f),
                            scale = ch.optDouble("scale", 1.0).toFloat().coerceIn(0.6f, 1.6f),
                            hasTapeOverlay = ch.optBoolean("tape", true),
                            microCaption = ch.optString("cap", "")
                        )
                    )
                }
            }
        }

        val actionsList = buildList {
            val arr = o.optJSONArray("actions")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    QuickActionSlot.entries.firstOrNull { it.name == arr.optString(i) }?.let { add(it) }
                }
            }
        }.ifEmpty { listOf(QuickActionSlot.LIKE, QuickActionSlot.LYRICS, QuickActionSlot.AUDIO_LAB) }

        PlayerRecipe(
            schemaVersion = o.optInt("schema", 1),
            recipeName = o.optString("name", "CUSTOM_01"),
            active = o.optBoolean("active", false),
            colors = colors,
            caseFrameStyle = CaseFrameStyle.entries.firstOrNull { it.name == o.optString("caseFrame") } ?: CaseFrameStyle.THICK_ACRYLIC_JEWEL,
            cornerRadiusDp = o.optDouble("cornerDp", 24.0).toFloat().coerceIn(0f, 32f),
            bezelThicknessDp = o.optDouble("bezelDp", 5.0).toFloat().coerceIn(0f, 14f),
            peekingMedia = PeekingMediaType.entries.firstOrNull { it.name == o.optString("peekMedia") } ?: PeekingMediaType.MINIDISC,
            discTintHue = o.optDouble("discHue", 190.0).toFloat().coerceIn(0f, 360f),
            discSpinSpeed = o.optDouble("discSpin", 1.0).toFloat().coerceIn(0f, 2f),
            peekOffsetPercent = o.optDouble("peekPct", 28.0).toFloat().coerceIn(0f, 45f),
            caseTiltDeg = o.optDouble("tilt", -2.0).toFloat().coerceIn(-6f, 6f),
            companionPreset = CompanionPreset.entries.firstOrNull { it.name == o.optString("compPreset") } ?: CompanionPreset.RESTING_CAT,
            customCompanionUri = o.optString("compUri", ""),
            companionAnchor = CompanionAnchor.entries.firstOrNull { it.name == o.optString("compAnchor") } ?: CompanionAnchor.TOP_RIGHT,
            companionScale = o.optDouble("compScale", 1.0).toFloat().coerceIn(0.5f, 1.8f),
            companionOffsetX = o.optDouble("compOx", 0.0).toFloat(),
            companionFlipH = o.optBoolean("compFlip", false),
            companionIdleAnim = CompanionIdleAnim.entries.firstOrNull { it.name == o.optString("compAnim") } ?: CompanionIdleAnim.BREATHE,
            charms = charmsList,
            backdropStyle = BackdropCanvasStyle.entries.firstOrNull { it.name == o.optString("backdrop") } ?: BackdropCanvasStyle.WARM_STONE,
            lightAngleDeg = o.optDouble("lightDeg", 38.0).toFloat().coerceIn(0f, 360f),
            blurRadiusDp = o.optDouble("blurDp", 24.0).toFloat().coerceIn(0f, 60f),
            causticBleedPercent = o.optDouble("causticPct", 65.0).toFloat().coerceIn(0f, 100f),
            grainIntensity = o.optDouble("grain", 0.08).toFloat().coerceIn(0f, 0.3f),
            scrubberTrackStyle = ScrubberTrackStyle.entries.firstOrNull { it.name == o.optString("trackStyle") } ?: ScrubberTrackStyle.WAVY_LINE,
            scrubberThumbStyle = ScrubberThumbStyle.entries.firstOrNull { it.name == o.optString("thumbStyle") } ?: ScrubberThumbStyle.CIRCLE_BEAD,
            trackHeightDp = o.optDouble("trackH", 5.0).toFloat().coerceIn(2f, 10f),
            timestampPlacement = TimestampPlacement.entries.firstOrNull { it.name == o.optString("tsPlace") } ?: TimestampPlacement.ENDS,
            buttonSkin = KeycapButtonSkin.entries.firstOrNull { it.name == o.optString("btnSkin") } ?: KeycapButtonSkin.MECHANICAL_KEYCAP,
            keycapDepthDp = o.optDouble("keyDepth", 4.0).toFloat().coerceIn(0f, 6f),
            buttonSizeDp = o.optDouble("btnSize", 68.0).toFloat().coerceIn(48f, 76f),
            transportAlignment = TransportAlignment.entries.firstOrNull { it.name == o.optString("align") } ?: TransportAlignment.CENTERED,
            quickActions = actionsList.take(5),
            showSpecStrip = o.optBoolean("showSpec", true),
            showSparkBadge = o.optBoolean("showSpark", true),
            fontStyle = RecipeFontStyle.entries.firstOrNull { it.name == o.optString("font") } ?: RecipeFontStyle.FREDOKA,
            textAlign = TextAlignMode.entries.firstOrNull { it.name == o.optString("textAlign") } ?: TextAlignMode.CENTER,
            textScale = o.optDouble("textScale", 1.0).toFloat().coerceIn(0.8f, 1.35f),
            letterSpacingSp = o.optDouble("tracking", 0.0).toFloat().coerceIn(-1f, 4f),
            boldWeight = o.optBoolean("bold", true),
            customMicroLabel = o.optString("microLabel", "PRESET // CUSTOM_01"),
            autoContrastLock = o.optBoolean("wcagLock", true)
        )
    }.getOrNull()
}
