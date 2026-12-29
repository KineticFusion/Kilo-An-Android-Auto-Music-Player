package com.example.kilo.ui.sunpop

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * KILO v3.9.0 — All 15 Official Sunpop Themes (Exact Tokens + Feel + Home Layout + Player Style).
 */
enum class SunpopHomeArchetype {
    CLASSIC,
    ACTION_FIRST_SPLIT,
    PLUSH_EDITORIAL,
    ZEN_CRATE,
    CARTRIDGE_SHELF_FIRST,
    DUAL_FEATURE,
    GLASS_CHAMBER,
    LEFT_PEEK_ARCHES,
    DISCOVERY_FIRST,
    TICKET_COUNTER,
    LANDSCAPE_POSTCARD,
    TWILIGHT_MIRROR,
    FLOATING_CLOUD,
    COZY_CRATE,
    STICKERBOARD
}

enum class SunpopPlayerDeckArchetype {
    CLASSIC_SUNPOP_DECK,
    FIZZ_POP_BAR,
    BERRY_FLOAT,
    MATCHA_CALM,
    ARCADE_CARTRIDGE,
    GOLDEN_HORIZON,
    GLACIER_LENS,
    SODA_FLOAT,
    SHERBET_STAGE,
    DINER_JUKEBOX,
    LAGOON_POSTCARD,
    TWILIGHT_HALO,
    NEON_HALO_DECK,
    HONEY_SATIN,
    STICKER_STUDIO
}

@Immutable
data class SunpopMixFrame(val start: Color, val end: Color)

private fun mf(startHex: Long, endHex: Long = startHex) = SunpopMixFrame(Color(startHex), Color(endHex))

@Immutable
data class SunpopThemeSpec(
    val number: String,
    val title: String,
    val tagline: String,
    val isDark: Boolean,
    val canvasStops: List<Color>,
    val cardColor: Color,
    val cardAlpha: Float,
    val ink: Color,
    val mutedInk: Color,
    val ctaFill: Color,
    val ctaLip: Color,
    val sparkFill: Color,
    val sparkInk: Color,
    val discStops: List<Color>,
    val dockActive: Color,
    val dockBar: Color,
    val dockAlpha: Float,
    val mixFrames: List<SunpopMixFrame>,
    val heroTiltDeg: Float,
    val heroRadiusDp: Int,
    val heroBorderDp: Int,
    val mixFrameDp: Int,
    val cardRadiusDp: Int,
    val sectionGapDp: Int,
    val specularAlpha: Float,
    val shadowBloomAlpha: Float,
    val hardStickerShadow: Boolean = false,
    val showDotGrid: Boolean = false,
    val showDividers: Boolean = false,
    val warmRightGlow: Boolean = false,
    val discLeftPeek: Boolean = false,
    val discTopPeek: Boolean = false,
    val discPeekFraction: Float = 0.28f,
    val homeArchetype: SunpopHomeArchetype,
    val playerDeckArchetype: SunpopPlayerDeckArchetype,
    val playerDeckName: String
)

enum class SunpopThemeId(
    val spec: SunpopThemeSpec
) {
    // 01 · Sunpop Classic (Reference Default — Warm Morning Plaza)
    SUNPOP_CLASSIC(
        SunpopThemeSpec(
            number = "01",
            title = "Sunpop Classic",
            tagline = "Warm Morning Plaza",
            isDark = false,
            canvasStops = listOf(Color(0xFFFFF9F0), Color(0xFFFFF6EA), Color(0xFFE6F6F2)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.94f,
            ink = Color(0xFF141926),
            mutedInk = Color(0xFF646E82),
            ctaFill = Color(0xFFFF5038),
            ctaLip = Color(0xFFC9311D),
            sparkFill = Color(0xFFC8FF1A),
            sparkInk = Color(0xFF1C2900),
            discStops = listOf(Color(0xFF22D3EE), Color(0xFFFFFFFF), Color(0xFF67E8F9), Color(0xFFA5F3FC)),
            dockActive = Color(0xFFEFC9BF),
            dockBar = Color(0xFFD95843),
            dockAlpha = 0.78f,
            mixFrames = listOf(
                mf(0xFFF87171, 0xFFFB7185),
                mf(0xFFA855F7, 0xFF7C3AED),
                mf(0xFF3B82F6, 0xFF2563EB),
                mf(0xFFFB923C, 0xFFF97316),
                mf(0xFF14B8A6, 0xFF0D9488),
                mf(0xFFF472B6, 0xFFEC4899)
            ),
            heroTiltDeg = -4f,
            heroRadiusDp = 24,
            heroBorderDp = 4,
            mixFrameDp = 5,
            cardRadiusDp = 20,
            sectionGapDp = 16,
            specularAlpha = 0.20f,
            shadowBloomAlpha = 0.26f,
            homeArchetype = SunpopHomeArchetype.CLASSIC,
            playerDeckArchetype = SunpopPlayerDeckArchetype.CLASSIC_SUNPOP_DECK,
            playerDeckName = "Classic Sunpop Deck"
        )
    ),
    // 02 · Citrus Fizz (High-Energy Tangerine & Lemonade)
    CITRUS_FIZZ(
        SunpopThemeSpec(
            number = "02",
            title = "Citrus Fizz",
            tagline = "Tangerine & Lemonade",
            isDark = false,
            canvasStops = listOf(Color(0xFFFFFBE6), Color(0xFFFFE9CE), Color(0xFFF0FAD6)),
            cardColor = Color(0xFFFFFDF7),
            cardAlpha = 0.96f,
            ink = Color(0xFF1D1810),
            mutedInk = Color(0xFF726856),
            ctaFill = Color(0xFFFF7A00),
            ctaLip = Color(0xFFC75300),
            sparkFill = Color(0xFFEBFF00),
            sparkInk = Color(0xFF252A00),
            discStops = listOf(Color(0xFF38BDF8), Color(0xFFFEF08A), Color(0xFF38BDF8)),
            dockActive = Color(0xFFFFD9B3),
            dockBar = Color(0xFFE66E00),
            dockAlpha = 0.84f,
            mixFrames = listOf(
                mf(0xFFFF6B00, 0xFFFB923C),
                mf(0xFFFACC15, 0xFFF59E0B),
                mf(0xFF0EA5E9, 0xFF38BDF8),
                mf(0xFF84CC16, 0xFF65A30D),
                mf(0xFFFB7185, 0xFFF43F5E),
                mf(0xFFF97316, 0xFFEA580C)
            ),
            heroTiltDeg = -5f,
            heroRadiusDp = 24,
            heroBorderDp = 4,
            mixFrameDp = 6,
            cardRadiusDp = 18,
            sectionGapDp = 12,
            specularAlpha = 0.28f,
            shadowBloomAlpha = 0.30f,
            discTopPeek = true,
            homeArchetype = SunpopHomeArchetype.ACTION_FIRST_SPLIT,
            playerDeckArchetype = SunpopPlayerDeckArchetype.FIZZ_POP_BAR,
            playerDeckName = "Fizz Pop Bar"
        )
    ),
    // 03 · Berry Cream (Strawberry Milk & Soft Lavender)
    BERRY_CREAM(
        SunpopThemeSpec(
            number = "03",
            title = "Berry Cream",
            tagline = "Strawberry Milk & Lavender",
            isDark = false,
            canvasStops = listOf(Color(0xFFFFF3F6), Color(0xFFF4EAFF), Color(0xFFEAF4FF)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.92f,
            ink = Color(0xFF1F162B),
            mutedInk = Color(0xFF70627F),
            ctaFill = Color(0xFFFF3E7F),
            ctaLip = Color(0xFFC2185B),
            sparkFill = Color(0xFF7AFFC8),
            sparkInk = Color(0xFF0D3827),
            discStops = listOf(Color(0xFFC084FC), Color(0xFFFCE7F3), Color(0xFFA855F7)),
            dockActive = Color(0xFFF9C6D9),
            dockBar = Color(0xFFDB2777),
            dockAlpha = 0.84f,
            mixFrames = listOf(
                mf(0xFFFB7185, 0xFFF43F5E),
                mf(0xFFA78BFA, 0xFF8B5CF6),
                mf(0xFF60A5FA, 0xFF3B82F6),
                mf(0xFFF472B6, 0xFFEC4899),
                mf(0xFF34D399, 0xFF10B981),
                mf(0xFFE879F9, 0xFFC026D3)
            ),
            heroTiltDeg = 3.5f,
            heroRadiusDp = 28,
            heroBorderDp = 5,
            mixFrameDp = 5,
            cardRadiusDp = 24,
            sectionGapDp = 18,
            specularAlpha = 0.22f,
            shadowBloomAlpha = 0.22f,
            homeArchetype = SunpopHomeArchetype.PLUSH_EDITORIAL,
            playerDeckArchetype = SunpopPlayerDeckArchetype.BERRY_FLOAT,
            playerDeckName = "Berry Float"
        )
    ),
    // 04 · Matcha Breeze (Creamy Oat & Botanical Sage)
    MATCHA_BREEZE(
        SunpopThemeSpec(
            number = "04",
            title = "Matcha Breeze",
            tagline = "Oat & Botanical Sage",
            isDark = false,
            canvasStops = listOf(Color(0xFFF7F5EE), Color(0xFFE7F2E7), Color(0xFFE1EFF0)),
            cardColor = Color(0xFFFCFCF9),
            cardAlpha = 0.96f,
            ink = Color(0xFF16241E),
            mutedInk = Color(0xFF5C6F66),
            ctaFill = Color(0xFF159A73),
            ctaLip = Color(0xFF0B6B4F),
            sparkFill = Color(0xFFDDF765),
            sparkInk = Color(0xFF23300E),
            discStops = listOf(Color(0xFF5EEAD4), Color(0xFFF0FDF4), Color(0xFF2DD4BF)),
            dockActive = Color(0xFFCBE8DC),
            dockBar = Color(0xFF0F7E5D),
            dockAlpha = 0.88f,
            mixFrames = listOf(
                mf(0xFF22C55E, 0xFF16A34A),
                mf(0xFF14B8A6, 0xFF0D9488),
                mf(0xFF84CC16, 0xFF65A30D),
                mf(0xFF38BDF8, 0xFF0EA5E9),
                mf(0xFFF59E0B, 0xFFD97706),
                mf(0xFFA78BFA, 0xFF8B5CF6)
            ),
            heroTiltDeg = 0f,
            heroRadiusDp = 24,
            heroBorderDp = 3,
            mixFrameDp = 3,
            cardRadiusDp = 22,
            sectionGapDp = 22,
            specularAlpha = 0.10f,
            shadowBloomAlpha = 0.16f,
            discPeekFraction = 0.35f,
            homeArchetype = SunpopHomeArchetype.ZEN_CRATE,
            playerDeckArchetype = SunpopPlayerDeckArchetype.MATCHA_CALM,
            playerDeckName = "Matcha Calm"
        )
    ),
    // 05 · Sky Arcade (Clear Cerulean Sky & Sunny Cloud)
    SKY_ARCADE(
        SunpopThemeSpec(
            number = "05",
            title = "Sky Arcade",
            tagline = "Cerulean Cartridge UI",
            isDark = false,
            canvasStops = listOf(Color(0xFFE1F1FF), Color(0xFFF4FAFF), Color(0xFFFFF7E0)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.96f,
            ink = Color(0xFF10203A),
            mutedInk = Color(0xFF5A6B85),
            ctaFill = Color(0xFF2563EB),
            ctaLip = Color(0xFF1D4ED8),
            sparkFill = Color(0xFFB8FF00),
            sparkInk = Color(0xFF132600),
            discStops = listOf(Color(0xFF00E5FF), Color(0xFFFFFFFF), Color(0xFF38BDF8), Color(0xFFC084FC)),
            dockActive = Color(0xFFC7DEFF),
            dockBar = Color(0xFF1D4ED8),
            dockAlpha = 0.86f,
            mixFrames = listOf(
                mf(0xFF2563EB, 0xFF1D4ED8),
                mf(0xFF06B6D4, 0xFF0891B2),
                mf(0xFF8B5CF6, 0xFF6D28D9),
                mf(0xFFF43F5E, 0xFFE11D48),
                mf(0xFFF59E0B, 0xFFD97706),
                mf(0xFF10B981, 0xFF059669)
            ),
            heroTiltDeg = -2.5f,
            heroRadiusDp = 22,
            heroBorderDp = 5,
            mixFrameDp = 5,
            cardRadiusDp = 18,
            sectionGapDp = 14,
            specularAlpha = 0.24f,
            shadowBloomAlpha = 0.26f,
            homeArchetype = SunpopHomeArchetype.CARTRIDGE_SHELF_FIRST,
            playerDeckArchetype = SunpopPlayerDeckArchetype.ARCADE_CARTRIDGE,
            playerDeckName = "Arcade Cartridge"
        )
    ),
    // 06 · Mango Sunset (Golden Hour Apricot & Dusk Peach)
    MANGO_SUNSET(
        SunpopThemeSpec(
            number = "06",
            title = "Mango Sunset",
            tagline = "Golden Hour Apricot",
            isDark = false,
            canvasStops = listOf(Color(0xFFFFF4DF), Color(0xFFFFDFC2), Color(0xFFF8DDE8)),
            cardColor = Color(0xFFFFFBF6),
            cardAlpha = 0.94f,
            ink = Color(0xFF261812),
            mutedInk = Color(0xFF786159),
            ctaFill = Color(0xFFFF5A26),
            ctaLip = Color(0xFFC2360C),
            sparkFill = Color(0xFFFFD426),
            sparkInk = Color(0xFF332400),
            discStops = listOf(Color(0xFFFBBF24), Color(0xFFFFF7ED), Color(0xFFFB923C)),
            dockActive = Color(0xFFFFCDB8),
            dockBar = Color(0xFFD84315),
            dockAlpha = 0.82f,
            mixFrames = listOf(
                mf(0xFFFF5A26, 0xFFFB923C),
                mf(0xFFF59E0B, 0xFFFBBF24),
                mf(0xFFEC4899, 0xFFF472B6),
                mf(0xFF8B5CF6, 0xFFA855F7),
                mf(0xFF06B6D4, 0xFF38BDF8),
                mf(0xFFE11D48, 0xFFFB7185)
            ),
            heroTiltDeg = -3f,
            heroRadiusDp = 24,
            heroBorderDp = 5,
            mixFrameDp = 7,
            cardRadiusDp = 22,
            sectionGapDp = 16,
            specularAlpha = 0.22f,
            shadowBloomAlpha = 0.30f,
            warmRightGlow = true,
            homeArchetype = SunpopHomeArchetype.DUAL_FEATURE,
            playerDeckArchetype = SunpopPlayerDeckArchetype.GOLDEN_HORIZON,
            playerDeckName = "Golden Horizon"
        )
    ),
    // 07 · Mint Glacier (Glacial Aqua & Ultra-Clear Frost Glass)
    MINT_GLACIER(
        SunpopThemeSpec(
            number = "07",
            title = "Mint Glacier",
            tagline = "Optical Crystal Glass",
            isDark = false,
            canvasStops = listOf(Color(0xFFF1FBFA), Color(0xFFD9F7F3), Color(0xFFE6F0FF)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.80f,
            ink = Color(0xFF0D252B),
            mutedInk = Color(0xFF527279),
            ctaFill = Color(0xFF00B4C9),
            ctaLip = Color(0xFF007B8A),
            sparkFill = Color(0xFFE6FF33),
            sparkInk = Color(0xFF162600),
            discStops = listOf(Color(0xFF67E8F9), Color(0xFFFFFFFF), Color(0xFFA5F3FC)),
            dockActive = Color(0xFFBDEFF5),
            dockBar = Color(0xFF008B9C),
            dockAlpha = 0.72f,
            mixFrames = listOf(
                mf(0xFF06B6D4, 0xFF22D3EE),
                mf(0xFF3B82F6, 0xFF60A5FA),
                mf(0xFF14B8A6, 0xFF2DD4BF),
                mf(0xFF6366F1, 0xFF818CF8),
                mf(0xFF22D3EE, 0xFF67E8F9),
                mf(0xFF10B981, 0xFF34D399)
            ),
            heroTiltDeg = 0f,
            heroRadiusDp = 26,
            heroBorderDp = 4,
            mixFrameDp = 4,
            cardRadiusDp = 24,
            sectionGapDp = 16,
            specularAlpha = 0.30f,
            shadowBloomAlpha = 0.22f,
            homeArchetype = SunpopHomeArchetype.GLASS_CHAMBER,
            playerDeckArchetype = SunpopPlayerDeckArchetype.GLACIER_LENS,
            playerDeckName = "Glacier Lens"
        )
    ),
    // 08 · Peach Soda (Cream Foam, Apricot & Fizzy Coral)
    PEACH_SODA(
        SunpopThemeSpec(
            number = "08",
            title = "Peach Soda",
            tagline = "Fizzy Coral & Arches",
            isDark = false,
            canvasStops = listOf(Color(0xFFFFF9F2), Color(0xFFFFE8DB), Color(0xFFFFF6DF)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.94f,
            ink = Color(0xFF2A181B),
            mutedInk = Color(0xFF7D6367),
            ctaFill = Color(0xFFFF4D6D),
            ctaLip = Color(0xFFC22042),
            sparkFill = Color(0xFF59F2E8),
            sparkInk = Color(0xFF053330),
            discStops = listOf(Color(0xFFFDA4AF), Color(0xFFFFF1F2), Color(0xFFFB7185)),
            dockActive = Color(0xFFFFD1DA),
            dockBar = Color(0xFFE11D48),
            dockAlpha = 0.84f,
            mixFrames = listOf(
                mf(0xFFFF4D6D, 0xFFFB7185),
                mf(0xFFFB923C, 0xFFFDBA74),
                mf(0xFF2DD4BF, 0xFF5EEAD4),
                mf(0xFFA78BFA, 0xFFC4B5FD),
                mf(0xFFFACC15, 0xFFFDE047),
                mf(0xFFF472B6, 0xFFF9A8D4)
            ),
            heroTiltDeg = 4f,
            heroRadiusDp = 32,
            heroBorderDp = 5,
            mixFrameDp = 5,
            cardRadiusDp = 24,
            sectionGapDp = 16,
            specularAlpha = 0.24f,
            shadowBloomAlpha = 0.24f,
            discLeftPeek = true,
            homeArchetype = SunpopHomeArchetype.LEFT_PEEK_ARCHES,
            playerDeckArchetype = SunpopPlayerDeckArchetype.SODA_FLOAT,
            playerDeckName = "Soda Float"
        )
    ),
    // 09 · Grape Sherbet (Lilac Cream & Electric Violet)
    GRAPE_SHERBET(
        SunpopThemeSpec(
            number = "09",
            title = "Grape Sherbet",
            tagline = "Lilac Cream Studio",
            isDark = false,
            canvasStops = listOf(Color(0xFFF7F3FF), Color(0xFFEAE3FF), Color(0xFFFDECF7)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.94f,
            ink = Color(0xFF1B142E),
            mutedInk = Color(0xFF675B84),
            ctaFill = Color(0xFF7C3AED),
            ctaLip = Color(0xFF5B21B6),
            sparkFill = Color(0xFFC6FF00),
            sparkInk = Color(0xFF1A2600),
            discStops = listOf(Color(0xFFA78BFA), Color(0xFFF5F3FF), Color(0xFF7C3AED)),
            dockActive = Color(0xFFDDD0FF),
            dockBar = Color(0xFF6D28D9),
            dockAlpha = 0.84f,
            mixFrames = listOf(
                mf(0xFF8B5CF6, 0xFF7C3AED),
                mf(0xFFEC4899, 0xFFDB2777),
                mf(0xFF3B82F6, 0xFF2563EB),
                mf(0xFF06B6D4, 0xFF0891B2),
                mf(0xFFA855F7, 0xFF9333EA),
                mf(0xFFF97316, 0xFFEA580C)
            ),
            heroTiltDeg = -4f,
            heroRadiusDp = 24,
            heroBorderDp = 4,
            mixFrameDp = 5,
            cardRadiusDp = 20,
            sectionGapDp = 15,
            specularAlpha = 0.24f,
            shadowBloomAlpha = 0.28f,
            homeArchetype = SunpopHomeArchetype.DISCOVERY_FIRST,
            playerDeckArchetype = SunpopPlayerDeckArchetype.SHERBET_STAGE,
            playerDeckName = "Sherbet Stage"
        )
    ),
    // 10 · Banana Split (Vanilla Cream, Butter Yellow & Cherry Red)
    BANANA_SPLIT(
        SunpopThemeSpec(
            number = "10",
            title = "Banana Split",
            tagline = "Retro Soda Fountain",
            isDark = false,
            canvasStops = listOf(Color(0xFFFFFDF0), Color(0xFFFFF2C2), Color(0xFFFFEBF0)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.96f,
            ink = Color(0xFF261A10),
            mutedInk = Color(0xFF756555),
            ctaFill = Color(0xFFF43F5E),
            ctaLip = Color(0xFFBE123C),
            sparkFill = Color(0xFF38BDF8),
            sparkInk = Color(0xFF052B3F),
            discStops = listOf(Color(0xFFFDE047), Color(0xFFFFFFFF), Color(0xFFFACC15)),
            dockActive = Color(0xFFFFCCD6),
            dockBar = Color(0xFFE11D48),
            dockAlpha = 0.88f,
            mixFrames = listOf(
                mf(0xFFF43F5E, 0xFFE11D48),
                mf(0xFFF59E0B, 0xFFD97706),
                mf(0xFF0EA5E9, 0xFF0284C7),
                mf(0xFF22C55E, 0xFF16A34A),
                mf(0xFFA855F7, 0xFF9333EA),
                mf(0xFFFB7185, 0xFFF43F5E)
            ),
            heroTiltDeg = 3f,
            heroRadiusDp = 22,
            heroBorderDp = 4,
            mixFrameDp = 4,
            cardRadiusDp = 18,
            sectionGapDp = 15,
            specularAlpha = 0.22f,
            shadowBloomAlpha = 0.22f,
            showDividers = true,
            homeArchetype = SunpopHomeArchetype.TICKET_COUNTER,
            playerDeckArchetype = SunpopPlayerDeckArchetype.DINER_JUKEBOX,
            playerDeckName = "Diner Jukebox"
        )
    ),
    // 11 · Tropical Splash (Sunlit Sand, Lagoon Teal & Coral)
    TROPICAL_SPLASH(
        SunpopThemeSpec(
            number = "11",
            title = "Tropical Splash",
            tagline = "Coastal Postcard",
            isDark = false,
            canvasStops = listOf(Color(0xFFFFF9ED), Color(0xFFD9F7F4), Color(0xFFFFECE4)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.94f,
            ink = Color(0xFF0E2829),
            mutedInk = Color(0xFF516E6F),
            ctaFill = Color(0xFF0D9488),
            ctaLip = Color(0xFF0F5F59),
            sparkFill = Color(0xFFD4FF00),
            sparkInk = Color(0xFF1A2B00),
            discStops = listOf(Color(0xFF2DD4BF), Color(0xFFFFFBEB), Color(0xFF0D9488)),
            dockActive = Color(0xFFBFEBE6),
            dockBar = Color(0xFF0F766E),
            dockAlpha = 0.84f,
            mixFrames = listOf(
                mf(0xFF0D9488, 0xFF14B8A6),
                mf(0xFFFF6B4A, 0xFFFB7185),
                mf(0xFF0EA5E9, 0xFF38BDF8),
                mf(0xFFF59E0B, 0xFFFBBF24),
                mf(0xFF10B981, 0xFF34D399),
                mf(0xFFEC4899, 0xFFF472B6)
            ),
            heroTiltDeg = -2f,
            heroRadiusDp = 22,
            heroBorderDp = 5,
            mixFrameDp = 5,
            cardRadiusDp = 20,
            sectionGapDp = 18,
            specularAlpha = 0.22f,
            shadowBloomAlpha = 0.24f,
            homeArchetype = SunpopHomeArchetype.LANDSCAPE_POSTCARD,
            playerDeckArchetype = SunpopPlayerDeckArchetype.LAGOON_POSTCARD,
            playerDeckName = "Lagoon Postcard"
        )
    ),
    // 12 · Twilight Pop (Official Sunpop Night & Car-Headlights Mode — OPTIONAL)
    TWILIGHT_POP(
        SunpopThemeSpec(
            number = "12",
            title = "Twilight Pop",
            tagline = "Night & AA Headlights",
            isDark = true,
            canvasStops = listOf(Color(0xFF222B4D), Color(0xFF352F57), Color(0xFF4A354E)),
            cardColor = Color(0xFF2D365E),
            cardAlpha = 0.82f,
            ink = Color(0xFFF4F7FC),
            mutedInk = Color(0xFFAAB4CC),
            ctaFill = Color(0xFFFF6B4A),
            ctaLip = Color(0xFFC23D22),
            sparkFill = Color(0xFFC6FF00),
            sparkInk = Color(0xFF162400),
            discStops = listOf(Color(0xFF22D3EE), Color(0xFFFF6B4A), Color(0xFF22D3EE)),
            dockActive = Color(0xFF48406E),
            dockBar = Color(0xFFFF7F61),
            dockAlpha = 0.82f,
            mixFrames = listOf(
                mf(0xFFFF6B4A, 0xFFFB7185),
                mf(0xFFA855F7, 0xFF7C3AED),
                mf(0xFF38BDF8, 0xFF0EA5E9),
                mf(0xFFF59E0B, 0xFFEA580C),
                mf(0xFF2DD4BF, 0xFF0D9488),
                mf(0xFFF472B6, 0xFFEC4899)
            ),
            heroTiltDeg = -2f,
            heroRadiusDp = 24,
            heroBorderDp = 4,
            mixFrameDp = 5,
            cardRadiusDp = 20,
            sectionGapDp = 16,
            specularAlpha = 0.18f,
            shadowBloomAlpha = 0.34f,
            warmRightGlow = true,
            homeArchetype = SunpopHomeArchetype.TWILIGHT_MIRROR,
            playerDeckArchetype = SunpopPlayerDeckArchetype.TWILIGHT_HALO,
            playerDeckName = "Twilight Halo"
        )
    ),
    // 13 · Neon Cloud (Airy Daylight Pastel Cyber-Glow)
    NEON_CLOUD(
        SunpopThemeSpec(
            number = "13",
            title = "Neon Cloud",
            tagline = "Daylight Pastel Glow",
            isDark = false,
            canvasStops = listOf(Color(0xFFF7F9FF), Color(0xFFE2F5FF), Color(0xFFFFE8F5), Color(0xFFE4FFF5)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 0.85f,
            ink = Color(0xFF14192E),
            mutedInk = Color(0xFF626B8A),
            ctaFill = Color(0xFFEC4899),
            ctaLip = Color(0xFFBE185D),
            sparkFill = Color(0xFF00F0FF),
            sparkInk = Color(0xFF052A30),
            discStops = listOf(Color(0xFF00F0FF), Color(0xFFFFFFFF), Color(0xFFEC4899), Color(0xFF00F0FF)),
            dockActive = Color(0xFFFAD1E6),
            dockBar = Color(0xFFDB2777),
            dockAlpha = 0.78f,
            mixFrames = listOf(
                mf(0xFF00E5FF, 0xFF38BDF8),
                mf(0xFFEC4899, 0xFFF472B6),
                mf(0xFF8B5CF6, 0xFFA855F7),
                mf(0xFF3B82F6, 0xFF60A5FA),
                mf(0xFFB8FF00, 0xFF84CC16),
                mf(0xFFFF6B4A, 0xFFFB923C)
            ),
            heroTiltDeg = -5f,
            heroRadiusDp = 24,
            heroBorderDp = 4,
            mixFrameDp = 5,
            cardRadiusDp = 22,
            sectionGapDp = 16,
            specularAlpha = 0.28f,
            shadowBloomAlpha = 0.34f,
            homeArchetype = SunpopHomeArchetype.FLOATING_CLOUD,
            playerDeckArchetype = SunpopPlayerDeckArchetype.NEON_HALO_DECK,
            playerDeckName = "Neon Halo Deck"
        )
    ),
    // 14 · Honey Oat (Toasted Cream, Butterscotch & Satin Matte)
    HONEY_OAT(
        SunpopThemeSpec(
            number = "14",
            title = "Honey Oat",
            tagline = "Butterscotch & Satin",
            isDark = false,
            canvasStops = listOf(Color(0xFFFAF4E8), Color(0xFFF4E6C8), Color(0xFFFFFDF6)),
            cardColor = Color(0xFFFFFCF5),
            cardAlpha = 0.98f,
            ink = Color(0xFF261C15),
            mutedInk = Color(0xFF756456),
            ctaFill = Color(0xFFE07A1F),
            ctaLip = Color(0xFFA8540D),
            sparkFill = Color(0xFFBEE868),
            sparkInk = Color(0xFF222F0C),
            discStops = listOf(Color(0xFFD97706), Color(0xFF451A03), Color(0xFFB45309)),
            dockActive = Color(0xFFF2D8B8),
            dockBar = Color(0xFFC26514),
            dockAlpha = 0.92f,
            mixFrames = listOf(
                mf(0xFFD97706, 0xFFB45309),
                mf(0xFF5D8A66, 0xFF3F6A48),
                mf(0xFFC85A3A, 0xFF9F3E23),
                mf(0xFF4C7599, 0xFF365773),
                mf(0xFF8C5E8F, 0xFF6B436D),
                mf(0xFFC96A7B, 0xFFA24B5B)
            ),
            heroTiltDeg = 0f,
            heroRadiusDp = 20,
            heroBorderDp = 4,
            mixFrameDp = 4,
            cardRadiusDp = 20,
            sectionGapDp = 18,
            specularAlpha = 0.11f,
            shadowBloomAlpha = 0.18f,
            homeArchetype = SunpopHomeArchetype.COZY_CRATE,
            playerDeckArchetype = SunpopPlayerDeckArchetype.HONEY_SATIN,
            playerDeckName = "Honey Satin"
        )
    ),
    // 15 · Paper Sticker (Tactile Scrapbook Sheet & Die-Cut Sunpop)
    PAPER_STICKER(
        SunpopThemeSpec(
            number = "15",
            title = "Paper Sticker",
            tagline = "Die-Cut Scrapbook",
            isDark = false,
            canvasStops = listOf(Color(0xFFFBF9F4), Color(0xFFFBF9F4), Color(0xFFFFF1CC)),
            cardColor = Color(0xFFFFFFFF),
            cardAlpha = 1.0f,
            ink = Color(0xFF141824),
            mutedInk = Color(0xFF5C6478),
            ctaFill = Color(0xFF4F46E5),
            ctaLip = Color(0xFF3730A3),
            sparkFill = Color(0xFFCCFF00),
            sparkInk = Color(0xFF1A2400),
            discStops = listOf(Color(0xFF38BDF8), Color(0xFFFFFFFF), Color(0xFFF472B6), Color(0xFF38BDF8)),
            dockActive = Color(0xFFD9D6FC),
            dockBar = Color(0xFF4338CA),
            dockAlpha = 0.96f,
            mixFrames = listOf(
                mf(0xFFEF4444, 0xFFDC2626),
                mf(0xFF8B5CF6, 0xFF7C3AED),
                mf(0xFF2563EB, 0xFF1D4ED8),
                mf(0xFFF59E0B, 0xFFD97706),
                mf(0xFF10B981, 0xFF059669),
                mf(0xFFEC4899, 0xFFDB2777)
            ),
            heroTiltDeg = -4f,
            heroRadiusDp = 22,
            heroBorderDp = 5,
            mixFrameDp = 5,
            cardRadiusDp = 18,
            sectionGapDp = 16,
            specularAlpha = 0.14f,
            shadowBloomAlpha = 0.18f,
            hardStickerShadow = true,
            showDotGrid = true,
            homeArchetype = SunpopHomeArchetype.STICKERBOARD,
            playerDeckArchetype = SunpopPlayerDeckArchetype.STICKER_STUDIO,
            playerDeckName = "Sticker Studio"
        )
    );

    val title: String get() = spec.title
    val subtitle: String get() = spec.tagline
    val isDark: Boolean get() = spec.isDark
    val swatchHex: List<Color> get() = listOf(spec.canvasStops.first(), spec.ctaFill, spec.discStops.first(), spec.sparkFill)

    companion object {
        fun fromLegacyOrName(name: String): SunpopThemeId = when (name) {
            "SUNPOP_DAYLIGHT" -> SUNPOP_CLASSIC
            "SOLSTICE_CERAMIC" -> HONEY_OAT
            "FROST_PRISM" -> MINT_GLACIER
            "TWILIGHT_SKY", "MIDNIGHT_VINYL", "VOLTLINE_NEON" -> TWILIGHT_POP
            else -> entries.firstOrNull { it.name == name } ?: SUNPOP_CLASSIC
        }
    }
}
