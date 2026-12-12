package com.example.kilo.domain.discovery

import android.content.Context
import com.example.kilo.companion.SongItemClean
import com.example.kilo.data.local.KiloV38Database
import com.example.kilo.data.local.TrackPlayStatEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class TuneVibeConfig(
    val familiarity: Float = 0.5f, // 0 = Uncharted, 1 = Comfort
    val energy: Float = 0.55f,     // 0 = Chill, 1 = Hype
    val era: Float = 0.6f          // 0 = Classics, 1 = New Releases
)

/**
 * Anti-Echo-Chamber Discovery Engine:
 * - 14-day cooldown on recently played tracks
 * - Down-weights artists skipped within <30s
 * - Detects 2 consecutive skips within 20s to trigger a "Vibe Shift"
 * - Surfaces "Forgotten Gems" (high past affinity, 0 plays in last 60 days)
 */
object DiscoveryEngine {
    private const val COOLDOWN_14_DAYS_MS = 14L * 24L * 3600_000L
    private const val FORGOTTEN_60_DAYS_MS = 60L * 24L * 3600_000L

    private val _tuneVibe = MutableStateFlow(TuneVibeConfig())
    val tuneVibe: StateFlow<TuneVibeConfig> = _tuneVibe.asStateFlow()

    @Volatile
    private var lastEarlySkipMs: Long = 0L

    @Volatile
    private var consecutiveEarlySkips: Int = 0

    fun updateTuneVibe(config: TuneVibeConfig) {
        _tuneVibe.value = config
    }

    suspend fun recordPlay(context: Context, song: SongItemClean) = withContext(Dispatchers.IO) {
        val key = song.videoId.ifBlank { song.id }
        if (key.isBlank()) return@withContext
        val dao = KiloV38Database.get(context).dao()
        val existing = dao.getStat(key)
        dao.upsertStat(
            TrackPlayStatEntity(
                trackKey = key,
                title = song.title,
                artist = song.artist,
                playCount = (existing?.playCount ?: 0) + 1,
                earlySkipCount = existing?.earlySkipCount ?: 0,
                lastPlayedMs = System.currentTimeMillis(),
                affinityScore = ((existing?.affinityScore ?: 0.5f) + 0.08f).coerceAtMost(1f)
            )
        )
        consecutiveEarlySkips = 0
    }

    /**
     * Records a skip and returns true if a "Vibe Shift" should flush the upcoming auto-queue.
     */
    suspend fun recordSkipAndCheckVibeShift(context: Context, song: SongItemClean, positionMs: Long): Boolean =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val isEarlySkip = positionMs in 1_000L..30_000L
            if (isEarlySkip) {
                val key = song.videoId.ifBlank { song.id }
                if (key.isNotBlank()) {
                    val dao = KiloV38Database.get(context).dao()
                    val existing = dao.getStat(key)
                    dao.upsertStat(
                        TrackPlayStatEntity(
                            trackKey = key,
                            title = song.title,
                            artist = song.artist,
                            playCount = existing?.playCount ?: 0,
                            earlySkipCount = (existing?.earlySkipCount ?: 0) + 1,
                            lastPlayedMs = now,
                            affinityScore = ((existing?.affinityScore ?: 0.5f) - 0.15f).coerceAtLeast(0.05f)
                        )
                    )
                }
            }

            if (now - lastEarlySkipMs <= 20_000L) {
                consecutiveEarlySkips++
            } else {
                consecutiveEarlySkips = 1
            }
            lastEarlySkipMs = now

            if (consecutiveEarlySkips >= 2) {
                consecutiveEarlySkips = 0
                true
            } else {
                false
            }
        }

    suspend fun rankCandidates(context: Context, candidates: List<SongItemClean>): List<SongItemClean> =
        withContext(Dispatchers.IO) {
            if (candidates.isEmpty()) return@withContext emptyList()
            val stats = KiloV38Database.get(context).dao().getAllStats().associateBy { it.trackKey }
            val skippedArtists = stats.values
                .filter { it.earlySkipCount >= 2 }
                .map { it.artist.lowercase() }
                .toSet()
            val now = System.currentTimeMillis()
            val cfg = _tuneVibe.value

            candidates.sortedByDescending { song ->
                val key = song.videoId.ifBlank { song.id }
                val st = stats[key]
                var score = 1.0
                if (st != null && now - st.lastPlayedMs < COOLDOWN_14_DAYS_MS) {
                    score -= (1.0 - cfg.familiarity) * 0.75
                }
                if (song.artist.lowercase() in skippedArtists) {
                    score -= 0.45
                }
                if (st == null) {
                    // Unheard track bonus scaled by Familiarity slider (Uncharted <-> Comfort)
                    score += (1.0 - cfg.familiarity) * 0.6
                } else {
                    score += cfg.familiarity * st.affinityScore * 0.5
                }
                score
            }
        }

    suspend fun forgottenGems(context: Context, libraryPool: List<SongItemClean>): List<SongItemClean> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val stats = KiloV38Database.get(context).dao().getAllStats().associateBy { it.trackKey }
            libraryPool.filter { song ->
                val st = stats[song.videoId.ifBlank { song.id }] ?: return@filter false
                st.affinityScore >= 0.65f && (now - st.lastPlayedMs) >= FORGOTTEN_60_DAYS_MS
            }.take(20)
        }
}
