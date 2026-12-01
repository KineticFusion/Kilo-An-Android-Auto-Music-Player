package com.example.kilo.djmode

import kotlin.math.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Random

val SongTraits.primaryArtist: String
    get() = trackId.substringBefore("_").ifBlank { "unknown" }

/**
 * Smart mix generation using SongTraits and TransitionStore.
 * Balances familiar and new tracks with harmonic/energy flow.
 */
class MixMaker(
    private val sources: Sources,
    private val transitionStore: TransitionStore,
    private val songTraits: (String) -> SongTraits?,
    private val songWaves: (String) -> SongWaves?
) {
    interface Sources {
        suspend fun radio(seed: SongTraits): List<SongTraits>
        suspend fun related(seed: SongTraits): List<SongTraits>
        suspend fun artistTop(artist: String): List<SongTraits>
    }

    data class Recipe(
        val id: String,
        val size: Int = 30,
        val freshShare: Double = 0.3,      // 30% new tracks
        val seeds: Int = 3,
        val perArtist: Int = 4,
        val similarArtists: Int = 2,
        val harmonicFlow: Boolean = true,
        val energyProgression: Boolean = true
    )

    data class Made(
        val tracks: List<MixTrack>,
        val familiar: List<MixTrack>,
        val fresh: List<MixTrack>,
        val seeds: List<MixTrack>
    )

    data class MixTrack(
        val traits: SongTraits,
        val waves: SongWaves?,
        val transition: Transition? = null,
        val isFresh: Boolean = false,
        val seedIndex: Int = -1
    )

    /** Known track with play history for rest calculation */
    data class Known(
        val traits: SongTraits,
        val score: Double,              // Play likelihood 0-1
        val playsLately: Int = 0,
        val hoursSinceLast: Double? = null,
        val servedDaysAgo: Int? = null
    )

    /** User taste profile */
    data class Taste(
        val known: List<Known>,
        val played: Set<String>,        // Played in last 90 days
        val refused: (SongTraits, Boolean) -> Boolean, // (track, known) -> bool
        val artistDoubt: (String) -> Double = { 0.0 },
        val servedDaysAgo: (String) -> Int? = { null }
    )

    /**
     * Generate a mix from the user's known tracks.
     * Deterministic for a given day/recipe.
     */
    suspend fun make(recipe: Recipe, taste: Taste, day: String): Made {
        val seed = Variety.daySeed(day, recipe.id)
        val candidates = taste.known.filter { k ->
            k.traits.durationMs > 0 &&
            k.traits.durationMs in 60_000..540_000L && // 1-9 min
            !taste.refused(k.traits, true)
        }.distinctBy { LocalRadio.sameSong(it.traits) }

        val wantFamiliar = (recipe.size * (1 - recipe.freshShare)).toInt() + recipe.size / 10
        val familiar = Variety.sample(candidates, wantFamiliar, seed, sharpness = 1.5) { k ->
            k.score * Variety.rest(k.playsLately, k.hoursSinceLast, k.servedDaysAgo)
        }.map { k -> MixTrack(k.traits, songWaves(k.traits.trackId)) }

        // Seeds for discovery
        val seedTracks = Variety.roundRobin(familiar.map { it.traits }) { it.primaryArtist }.take(recipe.seeds)
        val mixArtists = candidates.map { it.traits.primaryArtist.lowercase() }.toSet()

        val fresh = discover(seedTracks, recipe, taste, mixArtists, seed + 1,
            exclude = familiar.map { LocalRadio.sameSong(it.traits) }.toSet())

        val arranged = Variety.arrange(
            familiar = familiar.map { it.traits },
            fresh = fresh.map { it.traits },
            size = recipe.size,
            freshShare = recipe.freshShare,
            perArtist = recipe.perArtist,
            keySelector = { it.primaryArtist.lowercase() }
        )

        // Build final track list with transitions
        val finalTracks = mutableListOf<MixTrack>()
        var previousTraits: SongTraits? = null

        for (i in arranged.indices) {
            val trackId = arranged[i]
            val isFresh = fresh.any { it.traits.trackId == trackId }
            val traits = songTraits(trackId) ?: continue
            val waves = songWaves(trackId)

            var transition: Transition? = null
            if (previousTraits != null && recipe.harmonicFlow) {
                transition = transitionStore.cached("mix_${recipe.id}", previousTraits.trackId, traits.trackId)
                    ?: computeAutoTransition(previousTraits, traits, recipe)
            }

            finalTracks += MixTrack(traits, waves, transition, isFresh, seedTracks.indexOfFirst { it.trackId == trackId })
            previousTraits = traits
        }

        return Made(finalTracks, familiar, fresh, seedTracks.map { MixTrack(it, songWaves(it.trackId)) })
    }

    private suspend fun discover(
        seeds: List<SongTraits>,
        recipe: Recipe,
        taste: Taste,
        mixArtists: Set<String>,
        seed: Long,
        want: Int = (recipe.size * recipe.freshShare).toInt() + recipe.size / 10,
        exclude: Set<String> = emptySet()
    ): List<MixTrack> {
        val weight = mutableMapOf<String, Double>()
        val byId = mutableMapOf<String, SongTraits>()

        fun add(list: List<SongTraits>, base: Double) = list.forEachIndexed { rank, t ->
            val w = weight[t.trackId] ?: 0.0
            weight[t.trackId] = w + base / (1.0 + rank / 8.0)
            byId.putIfAbsent(t.trackId, t)
        }

        val gate = Semaphore(3)
        val found = coroutineScope {
            seeds.map { s ->
                async {
                    val radio = gate.withPermit { runCatching { sources.radio(s) }.getOrDefault(emptyList()) }
                    val related = gate.withPermit { runCatching { sources.related(s) }.getOrNull() ?: emptyList() }
                    val similar = related
                        .filter { it.primaryArtist.lowercase() !in mixArtists }
                        .take(recipe.similarArtists)
                        .flatMap { a -> gate.withPermit { runCatching { sources.artistTop(a.primaryArtist) }.getOrDefault(emptyList()) } }
                    Triple(radio, related, similar)
                }
            }.awaitAll()
        }

        for ((radio, related, similar) in found) {
            add(radio, 1.0)
            add(related, 1.2)
            similar.chunked(6).forEach { add(it, 0.9) }
        }

        val pool = byId.values.filter { t ->
            t.durationMs in 60_000..540_000L &&
            t.trackId !in taste.played &&
            LocalRadio.sameSong(t) !in taste.played &&
            LocalRadio.sameSong(t) !in exclude &&
            !taste.refused(t, false)
        }.distinctBy { LocalRadio.sameSong(it) }

        val selected = Variety.sample(pool, want, seed, sharpness = 1.3) { t ->
            val w = weight[t.trackId] ?: 0.0
            val artist = t.primaryArtist.lowercase()
            val near = if (artist in mixArtists) 1.15 else 1.0
            val served = taste.servedDaysAgo(t.trackId)?.let { d ->
                if (d <= 1) 0.25 else if (d <= 3) 0.6 else 1.0
            } ?: 1.0
            w * near * served * (1.0 - taste.artistDoubt(t.primaryArtist))
        }

        return selected.map { t -> MixTrack(t, songWaves(t.trackId), isFresh = true) }
    }

    private fun computeAutoTransition(from: SongTraits, to: SongTraits, recipe: Recipe): Transition {
        val style = when {
            from.isHarmonicMatch(to) && recipe.harmonicFlow -> TransitionStyle.HARMONIC
            to.energy > from.energy + 0.1f && recipe.energyProgression -> TransitionStyle.ENERGY_RISE
            to.energy < from.energy - 0.1f && recipe.energyProgression -> TransitionStyle.ENERGY_DROP
            from.bpm > 0 && to.bpm > 0 && abs(from.bpm - to.bpm) < 5 -> TransitionStyle.BEAT_MATCH
            else -> TransitionStyle.CROSSFADE
        }

        // Calculate optimal crossfade points
        val outMs = maxOf(0L, from.durationMs - 30_000) // Start fade 30s before end
        val inMs = minOf(30_000L, to.durationMs / 4)      // Fade in within first 30s or quarter
        val lengthMs = when (style) {
            TransitionStyle.QUICK_CUT -> 1_000L
            TransitionStyle.BEAT_MATCH -> 8_000L
            TransitionStyle.HARMONIC -> 12_000L
            else -> 6_000L
        }

        return Transition(outMs, inMs, lengthMs, style, snap = style == TransitionStyle.BEAT_MATCH)
    }

    /** Generate a DJ mix from a specific playlist */
    suspend fun makeFromPlaylist(playlistId: String, recipe: Recipe, taste: Taste, day: String): Made {
        transitionStore.follow(playlistId)
        return make(recipe, taste, day)
    }
}

/** Variety algorithms for track selection and arrangement */
object Variety {
    /** Deterministic seed for a day/recipe combo */
    fun daySeed(day: String, recipeId: String): Long = (day + recipeId).hashCode().toLong()

    /** Sample items with weighted probability, with rest factor */
    fun <T> sample(items: List<T>, count: Int, seed: Long, sharpness: Double = 1.0, weight: (T) -> Double): List<T> {
        if (items.isEmpty() || count <= 0) return emptyList()
        val rand = Random(seed)
        val weighted = items.map { it to (weight(it).coerceAtLeast(0.0).pow(sharpness)) }
            .filter { it.second > 0 }
            .toList()
        if (weighted.isEmpty()) return items.shuffled().take(count)

        var totalWeight = weighted.sumOf { it.second }
        val result = mutableListOf<T>()
        val remaining = weighted.toMutableList()

        repeat(minOf(count, items.size)) {
            val target = rand.nextDouble() * totalWeight
            var accum = 0.0
            var selectedIdx = -1
            for (i in remaining.indices) {
                accum += remaining[i].second
                if (accum >= target) { selectedIdx = i; break }
            }
            if (selectedIdx >= 0) {
                val (item, w) = remaining.removeAt(selectedIdx)
                totalWeight -= w
                result += item
            } else if (remaining.isNotEmpty()) {
                val (item, w) = remaining.removeAt(0)
                totalWeight -= w
                result += item
            }
        }
        return result
    }

    /** Round-robin by artist to spread variety */
    fun <T> roundRobin(items: List<T>, keySelector: (T) -> String): List<T> {
        val byArtist = items.groupBy(keySelector)
        val artists = byArtist.keys.toMutableList()
        val indices = artists.map { 0 }.toMutableList()
        val result = mutableListOf<T>()
        var artistIdx = 0

        while (result.size < items.size) {
            val artist = artists[artistIdx]
            val idx = indices[artistIdx]
            val list = byArtist[artist]!!
            if (idx < list.size) {
                result += list[idx]
                indices[artistIdx] = idx + 1
            }
            artistIdx = (artistIdx + 1) % artists.size
            if (indices.all { it >= byArtist[artists[it]]!!.size }) break
        }
        return result
    }

    /** Arrange familiar and fresh tracks with artist spacing */
    fun arrange(
        familiar: List<SongTraits>,
        fresh: List<SongTraits>,
        size: Int,
        freshShare: Double,
        perArtist: Int,
        keySelector: (SongTraits) -> String
    ): List<String> {
        val wantFresh = (size * freshShare).toInt()
        val famIter = familiar.iterator()
        val freshIter = fresh.iterator()
        val result = mutableListOf<String>()
        val artistCounts = mutableMapOf<String, Int>()

        var freshCount = 0
        var famCount = 0

        while (result.size < size && (famIter.hasNext() || freshIter.hasNext())) {
            val useFresh = (freshCount < wantFresh) && (freshIter.hasNext()) &&
                (result.isEmpty() || freshCount * 1.0 / maxOf(1, famCount) < freshShare / (1 - freshShare))

            val next = if (useFresh) freshIter.next() else if (famIter.hasNext()) famIter.next() else freshIter.next()
            val artist = keySelector(next).lowercase()
            val count = artistCounts.getOrDefault(artist, 0)

            if (count < perArtist) {
                result += next.trackId
                artistCounts[artist] = count + 1
                if (useFresh) freshCount++ else famCount++
            } else {
                if (useFresh) {
                    val backup = fresh.dropWhile { keySelector(it).lowercase() == artist }.firstOrNull()
                        ?: fresh.firstOrNull()
                    if (backup != null) {
                        result += backup.trackId
                        artistCounts[keySelector(backup).lowercase()] = artistCounts.getOrDefault(keySelector(backup).lowercase(), 0) + 1
                        freshCount++
                    }
                }
            }
        }
        return result
    }

    /** Rest factor: recently played tracks get lower weight */
    fun rest(playsLately: Int, hoursSinceLast: Double?, servedDaysAgo: Int?): Double {
        var r = 1.0
        if (playsLately > 3) r *= 0.5
        else if (playsLately > 1) r *= 0.8
        hoursSinceLast?.let { h ->
            if (h < 2) r *= 0.3
            else if (h < 6) r *= 0.6
            else if (h < 24) r *= 0.85
        }
        servedDaysAgo?.let { d ->
            if (d == 0) r *= 0.2
            else if (d <= 1) r *= 0.5
            else if (d <= 3) r *= 0.8
        }
        return r.coerceIn(0.1, 1.0)
    }
}

/** Same-song detection for deduplication */
object LocalRadio {
    fun sameSong(traits: SongTraits): String = traits.trackId
    fun sameSong(t: MixMaker.MixTrack): String = t.traits.trackId
}
