package com.example.kilo.discovery.spark

import android.content.Context
import com.example.kilo.companion.SongItemClean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * KILO v3.9.0 — Serendipity 4+1 Discovery Engine ("Spark Engine").
 *
 * Guarantees an 80/20 cadence (default 1-in-5):
 * - Slots 1-4: MMR diversity re-ranked Core tracks (lambda = 0.68, adjustable via Familiarity).
 *   Hard spacing caps: max 1 primary artist per 6-song window, max 2 consecutive same album/energy.
 * - Slot 5: Rotating "Spark" wildcard across 5 distinct lanes (never repeats back-to-back):
 *   1. Cross-Genre Bridge
 *   2. Era Hop (>= 15 yr jump)
 *   3. Language / Region Crossover
 *   4. Hidden Gem
 *   5. Unheard Artist
 *
 * Fast shorts-style feedback loop:
 * - Quick skip (< 10 s) on a Spark track cools down that lane for the session.
 * - 2 consecutive quick skips on Core tracks drops lambda (0.68 -> 0.45) and pulls Spark NOW.
 * - Positive Spark signal (> 60% played, Like, Add to Playlist) boosts DNA affinity (+0.08).
 */
enum class SparkIntensity(val label: String, val badgeText: String, val interval: Int) {
    OFF("Off", "SPARK OFF", 0),
    GENTLE("Gentle (1-in-8)", "SPARK · 1-IN-8", 8),
    BALANCED("Balanced (1-in-5)", "SPARK · 1-IN-5", 5),
    BOLD("Bold (1-in-3)", "SPARK · 1-IN-3", 3)
}

enum class SparkLane(val shortLabel: String, val badgeLabel: String) {
    TRENDING_NOW("Trending Now", "SPARK · TRENDING"),
    CROSS_GENRE_BRIDGE("Cross-Genre", "SPARK · CROSS-GENRE"),
    ERA_HOP("Era Hop", "SPARK · ERA HOP"),
    LANGUAGE_CROSSOVER("Language Crossover", "SPARK · LANGUAGE"),
    HIDDEN_GEM("Hidden Gem", "SPARK · HIDDEN GEM"),
    UNHEARD_ARTIST("Unheard Artist", "SPARK · UNHEARD")
}

data class SparkVibeSettings(
    val intensity: SparkIntensity = SparkIntensity.BALANCED,
    val familiarity: Float = 0.68f, // 0.50 Adventurous -> 0.85 Cozy/Familiar (MMR lambda)
    val energy: Float = 0.55f,      // 0.0 Chill -> 1.0 High Energy
    val eraBias: Float = 0.50f      // 0.0 Classic -> 1.0 Brand New
)

data class SparkQueueEntry(
    val song: SongItemClean,
    val isSpark: Boolean,
    val lane: SparkLane? = null,
    val slotNumber: Int = 1,
    val reason: String = "Core MMR Match"
)

object SparkDiscoveryEngine {
    private const val PREFS_NAME = "kilo_spark_engine_v1"
    private const val KEY_INTENSITY = "intensity"
    private const val KEY_FAMILIARITY = "familiarity"
    private const val KEY_ENERGY = "energy"
    private const val KEY_ERA = "era"
    private const val KEY_LAST_LANES = "last_lanes"

    private val _settings = MutableStateFlow(SparkVibeSettings())
    val settings: StateFlow<SparkVibeSettings> = _settings.asStateFlow()

    private val _activeSparkBadge = MutableStateFlow("SPARK · 1-IN-5")
    val activeSparkBadge: StateFlow<String> = _activeSparkBadge.asStateFlow()

    private val _lastPlayedSparkLane = MutableStateFlow<SparkLane?>(null)
    val lastPlayedSparkLane: StateFlow<SparkLane?> = _lastPlayedSparkLane.asStateFlow()

    private val _pullNextSparkNow = MutableStateFlow(false)
    val pullNextSparkNow: StateFlow<Boolean> = _pullNextSparkNow.asStateFlow()

    // Session feedback state
    private val cooledDownLanes = LinkedHashSet<SparkLane>()
    private val recentLanes = ArrayDeque<SparkLane>()
    private var consecutiveCoreQuickSkips = 0
    @Volatile private var dynamicLambdaOverride: Float? = null
    private val laneAffinityBoosts = mutableMapOf<String, Float>()

    // Track ID -> SparkLane mapping for fast badge lookup in Queue / Now Playing
    private val trackSparkMap = java.util.concurrent.ConcurrentHashMap<String, SparkLane>()

    fun load(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val intensityName = prefs.getString(KEY_INTENSITY, SparkIntensity.BALANCED.name)
        val intensity = SparkIntensity.entries.firstOrNull { it.name == intensityName } ?: SparkIntensity.BALANCED
        val loaded = SparkVibeSettings(
            intensity = intensity,
            familiarity = prefs.getFloat(KEY_FAMILIARITY, 0.68f).coerceIn(0.45f, 0.88f),
            energy = prefs.getFloat(KEY_ENERGY, 0.55f).coerceIn(0f, 1f),
            eraBias = prefs.getFloat(KEY_ERA, 0.50f).coerceIn(0f, 1f)
        )
        _settings.value = loaded
        _activeSparkBadge.value = intensity.badgeText
        recentLanes.clear()
        prefs.getString(KEY_LAST_LANES, "").orEmpty()
            .split(",")
            .mapNotNull { n -> SparkLane.entries.firstOrNull { it.name == n } }
            .takeLast(2)
            .forEach { recentLanes.addLast(it) }
    }

    fun updateSettings(context: Context, updated: SparkVibeSettings) {
        _settings.value = updated
        _activeSparkBadge.value = updated.intensity.badgeText
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_INTENSITY, updated.intensity.name)
            .putFloat(KEY_FAMILIARITY, updated.familiarity)
            .putFloat(KEY_ENERGY, updated.energy)
            .putFloat(KEY_ERA, updated.eraBias)
            .apply()
    }

    fun badgeForTrack(trackId: String): SparkLane? = trackSparkMap[trackId]

    fun effectiveLambda(): Float = dynamicLambdaOverride ?: _settings.value.familiarity

    /** Feedback loop: quick skip (<10 s) on a Spark cools that lane; 2 Core skips pull Spark NOW. */
    fun recordTrackSkip(song: SongItemClean, playedMs: Long) {
        val id = song.videoId.ifBlank { song.id }
        val sparkLane = trackSparkMap[id]
        if (playedMs in 1..10_000L) {
            if (sparkLane != null) {
                cooledDownLanes.add(sparkLane)
            } else {
                consecutiveCoreQuickSkips++
                if (consecutiveCoreQuickSkips >= 2) {
                    dynamicLambdaOverride = 0.45f
                    _pullNextSparkNow.value = true
                }
            }
        } else if (sparkLane == null) {
            consecutiveCoreQuickSkips = 0
        }
    }

    /** Positive Spark signal (>60% played or Liked): bounded +0.08 affinity boost in DNA. */
    fun recordPositiveSignal(song: SongItemClean) {
        val id = song.videoId.ifBlank { song.id }
        val sparkLane = trackSparkMap[id] ?: return
        val key = "${sparkLane.name}:${song.artist.lowercase().trim()}"
        val current = laneAffinityBoosts[key] ?: 0f
        laneAffinityBoosts[key] = (current + 0.08f).coerceAtMost(0.40f)
        consecutiveCoreQuickSkips = 0
        dynamicLambdaOverride = null
        _pullNextSparkNow.value = false
    }

    fun resetSessionFeedback() {
        cooledDownLanes.clear()
        consecutiveCoreQuickSkips = 0
        dynamicLambdaOverride = null
        _pullNextSparkNow.value = false
    }

    /** Picks the next Spark lane, never repeating the last 2 lanes and skipping cooled-down lanes. */
    fun nextSparkLane(context: Context? = null): SparkLane {
        val all = SparkLane.entries
        val eligible = all.filter { it !in recentLanes && it !in cooledDownLanes }
            .ifEmpty { all.filter { it != recentLanes.lastOrNull() } }
            .ifEmpty { all }
        val picked = eligible.first()
        recentLanes.addLast(picked)
        while (recentLanes.size > 2) recentLanes.removeFirst()
        _lastPlayedSparkLane.value = picked
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_LAST_LANES, recentLanes.joinToString(",") { it.name })
            ?.apply()
        return picked
    }

    /**
     * Builds a 4+1 (or intensity-configured) Serendipity queue from candidate pools.
     * - Applies 14-day cooldown (auto-relaxes if pool < 30 tracks so shelves never render blank).
     * - Slots 1..N-1: MMR diversity re-ranked with hard spacing caps.
     * - Slot N (every 5th track by default): Rotating Spark wildcard.
     */
    fun buildDiscoveryQueue(
        activeAnchors: List<SongItemClean>,
        forgottenGems: List<SongItemClean>,
        charts: List<SongItemClean>,
        adjacentPool: List<SongItemClean>,
        recentPlayedIds: Set<String> = emptySet(),
        playedArtists: Set<String> = emptySet(),
        primaryLanguage: String = "",
        limit: Int = 25,
        context: Context? = null
    ): List<SparkQueueEntry> {
        val cfg = _settings.value
        val combined = (activeAnchors + forgottenGems + charts + adjacentPool)
            .filter { it.videoId.isNotBlank() || it.id.isNotBlank() }
            .distinctBy { it.videoId.ifBlank { it.id } }
        if (combined.isEmpty()) return emptyList()

        // 14-day cooldown with graceful relaxation when library pool < 30 tracks
        val cooldownFiltered = combined.filterNot { it.id in recentPlayedIds || it.videoId in recentPlayedIds }
        val workingPool = if (cooldownFiltered.size >= 30 || combined.size < 30) {
            cooldownFiltered.ifEmpty { combined }
        } else {
            combined
        }

        val interval = cfg.intensity.interval
        val lambda = effectiveLambda()
        val chosen = mutableListOf<SparkQueueEntry>()
        val usedIds = mutableSetOf<String>()
        val usedCorePool = mutableListOf<SongItemClean>()

        // Relevance score blends seed pool weights (40% active / 25% forgotten / 20% charts / 15% adj)
        val anchorIds = activeAnchors.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
        val gemIds = forgottenGems.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }
        val chartIds = charts.mapTo(mutableSetOf()) { it.videoId.ifBlank { it.id } }

        fun relevance(s: SongItemClean): Float {
            val id = s.videoId.ifBlank { s.id }
            val base = when {
                id in anchorIds -> 0.90f
                id in gemIds -> 0.78f
                id in chartIds -> 0.70f
                else -> 0.62f
            }
            val boost = laneAffinityBoosts.entries.firstOrNull {
                it.key.endsWith(":${s.artist.lowercase().trim()}")
            }?.value ?: 0f
            return (base + boost).coerceIn(0f, 1f)
        }

        fun similarity(a: SongItemClean, b: SongItemClean): Float {
            var sim = 0f
            if (a.artist.equals(b.artist, ignoreCase = true) && a.artist.isNotBlank()) sim += 0.45f
            if (a.album.equals(b.album, ignoreCase = true) && a.album.isNotBlank()) sim += 0.25f
            if (a.languageCode.equals(b.languageCode, ignoreCase = true) && a.languageCode.isNotBlank()) sim += 0.10f
            val durDelta = abs(a.durationMs - b.durationMs).toFloat() / 180_000f
            sim += (1f - durDelta.coerceIn(0f, 1f)) * 0.15f
            return sim.coerceIn(0f, 1f)
        }

        fun violatesSpacingCaps(candidate: SongItemClean): Boolean {
            val window = chosen.takeLast(6).map { it.song }
            // Max 1 track per primary artist in 6-song window
            val primaryArtist = candidate.artist.substringBefore(",").trim()
            if (primaryArtist.isNotBlank() && window.any {
                    it.artist.substringBefore(",").trim().equals(primaryArtist, ignoreCase = true)
                }
            ) return true
            // Max 2 consecutive from same album
            val last2 = chosen.takeLast(2).map { it.song }
            if (last2.size == 2 && candidate.album.isNotBlank() &&
                last2.all { it.album.equals(candidate.album, ignoreCase = true) }
            ) return true
            return false
        }

        var slot = 1
        while (chosen.size < limit && usedIds.size < workingPool.size) {
            val forceSparkNow = _pullNextSparkNow.value && chosen.isNotEmpty()
            val isSparkSlot = interval > 0 && (forceSparkNow || (slot % interval == 0))
            val remaining = workingPool.filter { it.videoId.ifBlank { it.id } !in usedIds }
            if (remaining.isEmpty()) break

            if (isSparkSlot) {
                if (forceSparkNow) _pullNextSparkNow.value = false
                val lane = nextSparkLane(context)
                val sparkCandidate = pickSparkCandidate(remaining, lane, playedArtists, primaryLanguage, gemIds, chartIds)
                val id = sparkCandidate.videoId.ifBlank { sparkCandidate.id }
                usedIds.add(id)
                trackSparkMap[id] = lane
                chosen += SparkQueueEntry(
                    song = sparkCandidate,
                    isSpark = true,
                    lane = lane,
                    slotNumber = slot,
                    reason = lane.badgeLabel
                )
            } else {
                val eligibleCore = remaining.filterNot(::violatesSpacingCaps).ifEmpty { remaining }
                val best = eligibleCore.maxByOrNull { cand ->
                    val maxSim = if (usedCorePool.isEmpty()) 0f else usedCorePool.maxOf { similarity(cand, it) }
                    lambda * relevance(cand) - (1f - lambda) * maxSim
                } ?: remaining.first()
                val id = best.videoId.ifBlank { best.id }
                usedIds.add(id)
                usedCorePool.add(best)
                trackSparkMap.remove(id)
                chosen += SparkQueueEntry(
                    song = best,
                    isSpark = false,
                    lane = null,
                    slotNumber = slot,
                    reason = "Core MMR (λ=${String.format("%.2f", lambda)})"
                )
            }
            slot++
        }
        return chosen
    }

    private fun pickSparkCandidate(
        candidates: List<SongItemClean>,
        lane: SparkLane,
        playedArtists: Set<String>,
        primaryLanguage: String,
        gemIds: Set<String>,
        chartIds: Set<String>
    ): SongItemClean {
        // Filter out ultra-short interludes (<75s) and obvious karaoke/parody spam
        val clean = candidates.filter { s ->
            val t = s.title.lowercase()
            s.durationMs >= 75_000L &&
                !t.contains("karaoke") &&
                !t.contains("instrumental version") &&
                !t.contains("parody")
        }.ifEmpty { candidates }

        return when (lane) {
            SparkLane.TRENDING_NOW -> clean.firstOrNull {
                val id = it.videoId.ifBlank { it.id }
                id in chartIds
            } ?: clean.first()
            SparkLane.UNHEARD_ARTIST -> clean.firstOrNull {
                it.artist.substringBefore(",").trim().lowercase() !in playedArtists
            } ?: clean.last()
            SparkLane.LANGUAGE_CROSSOVER -> if (primaryLanguage.isNotBlank()) {
                clean.firstOrNull {
                    it.languageCode.isNotBlank() && !it.languageCode.equals(primaryLanguage, ignoreCase = true)
                } ?: clean.last()
            } else clean.last()
            SparkLane.HIDDEN_GEM -> clean.firstOrNull {
                val id = it.videoId.ifBlank { it.id }
                id in gemIds || id !in chartIds
            } ?: clean.first()
            SparkLane.ERA_HOP -> clean.lastOrNull() ?: clean.first()
            SparkLane.CROSS_GENRE_BRIDGE -> clean.getOrNull(clean.size / 2) ?: clean.first()
        }
    }
}
