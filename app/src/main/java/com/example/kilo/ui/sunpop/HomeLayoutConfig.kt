package com.example.kilo.ui.sunpop

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * KILO v3.9.0 — Modular Section-Driven Home Layout & 7 Tile Archetypes (PRD Page 6 & Plate 1).
 */
enum class TileArchetype(val shortLabel: String, val displayLabel: String) {
    HERO_BANNER("Poster", "Hero Banner"),
    SPEED_DIAL_2X2("2×2 Dial", "2×2 Speed Dial"),
    TALL_STORY_CARD("Carousel", "Tall Story Card"),
    HORIZONTAL_STRIP("Strip", "Horizontal Strip"),
    BENTO_ASYMMETRIC("Bento", "Bento Asymmetric"),
    MOOD_TOY_TILES("Mood", "Mood Toy Tiles"),
    TELEMETRY_CARD("Telemetry", "Audio Telemetry")
}

enum class HomeLayoutPreset(val label: String) {
    SUNNY_PLAZA("Sunny Plaza"),
    AUDIOPHILE_SHELF("Audiophile Shelf"),
    COMMUTER_MINIMAL("Commuter Minimal"),
    CRATE_DIGGER("Crate Digger")
}

data class HomeSectionSpec(
    val id: String,
    val title: String,
    val archetype: TileArchetype,
    val visible: Boolean = true,
    val itemLimit: Int = 8,
    val sourceFilter: String = "All",
    val allowTilt: Boolean = true
)

data class DockConfig(
    val floatingPill: Boolean = true,
    val showLabels: Boolean = true,
    val pinnedTabIds: List<String> = listOf("home", "search", "library", "audio_lab", "settings")
)

data class HomeLayoutConfig(
    val schemaVersion: Int = 1,
    val sections: List<HomeSectionSpec> = defaultSectionsFor(HomeLayoutPreset.SUNNY_PLAZA),
    val dock: DockConfig = DockConfig()
)

fun defaultSectionsFor(preset: HomeLayoutPreset): List<HomeSectionSpec> = when (preset) {
    HomeLayoutPreset.SUNNY_PLAZA -> listOf(
        HomeSectionSpec("hero_now", "Now Spinning", TileArchetype.HERO_BANNER, visible = true, itemLimit = 1),
        HomeSectionSpec("mixes", "Mixes For You", TileArchetype.TALL_STORY_CARD, visible = true, itemLimit = 8),
        HomeSectionSpec("speed_dial", "Speed Dial", TileArchetype.SPEED_DIAL_2X2, visible = true, itemLimit = 4),
        HomeSectionSpec("spark_bento", "Spark Discovery (4+1)", TileArchetype.BENTO_ASYMMETRIC, visible = true, itemLimit = 5),
        HomeSectionSpec("recent", "Recently Played", TileArchetype.HORIZONTAL_STRIP, visible = true, itemLimit = 8),
        HomeSectionSpec("moods", "Quick Mood Pivots", TileArchetype.MOOD_TOY_TILES, visible = true, itemLimit = 6),
        HomeSectionSpec("telemetry", "AetherPlay Signal Path", TileArchetype.TELEMETRY_CARD, visible = true, itemLimit = 1)
    )
    HomeLayoutPreset.AUDIOPHILE_SHELF -> listOf(
        HomeSectionSpec("hero_now", "Master Deck", TileArchetype.HERO_BANNER, visible = true, itemLimit = 1, sourceFilter = "FLAC"),
        HomeSectionSpec("telemetry", "DAC & MixBus Telemetry", TileArchetype.TELEMETRY_CARD, visible = true, itemLimit = 1),
        HomeSectionSpec("speed_dial", "Hi-Res Favorites", TileArchetype.SPEED_DIAL_2X2, visible = true, itemLimit = 4, sourceFilter = "FLAC"),
        HomeSectionSpec("recent", "Recent Lossless & Streams", TileArchetype.HORIZONTAL_STRIP, visible = true, itemLimit = 12),
        HomeSectionSpec("mixes", "Curated Mixes", TileArchetype.TALL_STORY_CARD, visible = false, itemLimit = 8)
    )
    HomeLayoutPreset.COMMUTER_MINIMAL -> listOf(
        HomeSectionSpec("speed_dial", "Offline Downloads", TileArchetype.SPEED_DIAL_2X2, visible = true, itemLimit = 4, sourceFilter = "Downloads"),
        HomeSectionSpec("recent", "Continue Driving", TileArchetype.HORIZONTAL_STRIP, visible = true, itemLimit = 6),
        HomeSectionSpec("moods", "One-Tap Drive Moods", TileArchetype.MOOD_TOY_TILES, visible = true, itemLimit = 4),
        HomeSectionSpec("telemetry", "Signal & Cache", TileArchetype.TELEMETRY_CARD, visible = true, itemLimit = 1)
    )
    HomeLayoutPreset.CRATE_DIGGER -> listOf(
        HomeSectionSpec("spark_bento", "Spark Discovery Vault", TileArchetype.BENTO_ASYMMETRIC, visible = true, itemLimit = 5),
        HomeSectionSpec("mixes", "Forgotten Gems", TileArchetype.TALL_STORY_CARD, visible = true, itemLimit = 12),
        HomeSectionSpec("moods", "Era & Genre Hops", TileArchetype.MOOD_TOY_TILES, visible = true, itemLimit = 6),
        HomeSectionSpec("recent", "Recently Discovered", TileArchetype.HORIZONTAL_STRIP, visible = true, itemLimit = 10)
    )
}

object HomeLayoutManager {
    private const val PREFS = "kilo_home_layout_v1"
    private const val KEY_JSON = "layout_json"

    private val _config = MutableStateFlow(HomeLayoutConfig())
    val config: StateFlow<HomeLayoutConfig> = _config.asStateFlow()

    fun load(context: Context) {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return
        _config.value = importJson(raw) ?: HomeLayoutConfig()
    }

    fun update(context: Context, updated: HomeLayoutConfig) {
        _config.value = updated
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_JSON, exportJson(updated)).apply()
    }

    fun applyPreset(context: Context, preset: HomeLayoutPreset) {
        update(context, _config.value.copy(sections = defaultSectionsFor(preset)))
    }

    fun moveSection(fromIndex: Int, toIndex: Int) {
        val cur = _config.value.sections.toMutableList()
        if (fromIndex !in cur.indices || toIndex !in cur.indices || fromIndex == toIndex) return
        val item = cur.removeAt(fromIndex)
        cur.add(toIndex, item)
        _config.value = _config.value.copy(sections = cur)
    }

    fun toggleVisibility(id: String) {
        val cur = _config.value.sections.map { if (it.id == id) it.copy(visible = !it.visible) else it }
        _config.value = _config.value.copy(sections = cur)
    }

    fun setArchetype(id: String, archetype: TileArchetype) {
        val cur = _config.value.sections.map { if (it.id == id) it.copy(archetype = archetype) else it }
        _config.value = _config.value.copy(sections = cur)
    }

    fun addCustomSection(title: String, archetype: TileArchetype, sourceFilter: String = "All") {
        val id = "custom_${System.currentTimeMillis()}"
        val spec = HomeSectionSpec(id = id, title = title, archetype = archetype, sourceFilter = sourceFilter)
        _config.value = _config.value.copy(sections = _config.value.sections + spec)
    }

    fun saveCurrent(context: Context) = update(context, _config.value)

    fun exportJson(cfg: HomeLayoutConfig = _config.value): String {
        val arr = JSONArray()
        cfg.sections.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("archetype", s.archetype.name)
                    .put("visible", s.visible)
                    .put("limit", s.itemLimit)
                    .put("source", s.sourceFilter)
                    .put("tilt", s.allowTilt)
            )
        }
        return JSONObject()
            .put("schema", 1)
            .put("sections", arr)
            .put("floatingDock", cfg.dock.floatingPill)
            .put("showLabels", cfg.dock.showLabels)
            .toString()
    }

    /** Safe parser with schema check & fallback to Sunny Plaza on corruption (Bug B16 guard). */
    fun importJson(raw: String): HomeLayoutConfig? = runCatching {
        val root = JSONObject(raw)
        if (root.optInt("schema", 1) != 1) return@runCatching HomeLayoutConfig()
        val arr = root.optJSONArray("sections") ?: return@runCatching HomeLayoutConfig()
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                runCatching {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id").takeIf(String::isNotBlank) ?: return@runCatching
                    val title = o.optString("title").ifBlank { "Section" }
                    val arch = TileArchetype.entries.firstOrNull { it.name == o.optString("archetype") }
                        ?: TileArchetype.HORIZONTAL_STRIP
                    add(
                        HomeSectionSpec(
                            id = id,
                            title = title,
                            archetype = arch,
                            visible = o.optBoolean("visible", true),
                            itemLimit = o.optInt("limit", 8).coerceIn(1, 20),
                            sourceFilter = o.optString("source", "All"),
                            allowTilt = o.optBoolean("tilt", true)
                        )
                    )
                }
            }
        }
        if (parsed.isEmpty()) HomeLayoutConfig()
        else HomeLayoutConfig(
            sections = parsed,
            dock = DockConfig(
                floatingPill = root.optBoolean("floatingDock", true),
                showLabels = root.optBoolean("showLabels", true)
            )
        )
    }.getOrNull()
}
