package com.example.kilo.playback.v5

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.datasource.DataSpec
import com.example.kilo.networkmonitor.NetworkHealthMonitor
import com.example.kilo.networkmonitor.NetworkGrade
import com.example.kilo.streaming.HybridSourceRegistry
import com.example.kilo.streaming.StreamInfo
import com.example.kilo.streaming.YouTubeMusicSourceProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Proactive Stream Lease Architecture
 *
 * Prevents playback interruptions by:
 * 1. Pre-fetching next lease at 65% of stream lifetime (not 30s before expiry)
 * 2. Dual-lease system: atomic swap keeps old lease valid during transition
 * 3. Seek-aware preloading: pre-fetches lease for seek targets
 * 4. Multi-CDN host fallback: rotates through googlevideo.com subdomains
 * 4. Network-grade adaptive timing: faster refresh on poor networks
 * 5. In-flight deduplication: single refresh per mediaId at a time
 * 6. Upcoming track preloading: pre-fetches leases for next 2 tracks in queue
 */
object ProactiveStreamLeaseManager {

    private const val TAG = "KiloProactiveLease"

    // Proactive refresh at 65% of lease lifetime (earlier refresh for more buffer)
    private const val PROACTIVE_REFRESH_RATIO = 0.65
    // Minimum advance time to guarantee buffer (increased to 90s)
    private const val MIN_PROACTIVE_ADVANCE_MS = 90_000L
    // Maximum advance time (cap at 5 minutes)
    private const val MAX_PROACTIVE_ADVANCE_MS = 5 * 60_000L
    // Network-grade multipliers (more aggressive on poor networks)
    private const val NETWORK_GOOD_MULTIPLIER = 1.0
    private const val NETWORK_FAIR_MULTIPLIER = 0.7
    private const val NETWORK_POOR_MULTIPLIER = 0.4
    private const val NETWORK_CRITICAL_MULTIPLIER = 0.2

    // Dual-lease storage: current + pending
    private data class DualLease(
        val current: StreamLeaseManager.Lease,
        val pending: StreamLeaseManager.Lease? = null,
        val pendingJob: Job? = null,
        val swapInProgress: Boolean = false
    )

    private val dualLeases = ConcurrentHashMap<String, DualLease>()
    private val inFlightRefresh = ConcurrentHashMap.newKeySet<String>()
    private val seekPreloadTargets = ConcurrentHashMap<String, Long>() // mediaId -> targetPositionMs
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // CDN host rotation for fault tolerance
    private val cdnHosts = listOf(
        "rr1---sn-",
        "rr2---sn-",
        "rr3---sn-",
        "rr4---sn-",
        "rr5---sn-",
        "manifest.googlevideo.com"
    )
    private val hostIndex = AtomicLong(0)

    // Network health callback
    private var networkHealthProvider: (() -> com.example.kilo.networkmonitor.NetworkGrade)? = null

    fun initialize(networkHealthProvider: () -> com.example.kilo.networkmonitor.NetworkGrade) {
        this.networkHealthProvider = networkHealthProvider
        // Listen to all lease changes
        StreamLeaseManager.addListener(::onLeaseUpdated)
        Log.i(TAG, "ProactiveStreamLeaseManager initialized")
    }

    private fun onLeaseUpdated(lease: StreamLeaseManager.Lease) {
        val mediaId = lease.mediaId
        val existing = dualLeases[mediaId]

        // Calculate proactive refresh time
        val now = System.currentTimeMillis()
        val leaseLifetime = lease.info.expiresAtEpochMs - lease.storedAtMs
        val proactiveAdvance = (leaseLifetime * PROACTIVE_REFRESH_RATIO)
            .coerceAtLeast(MIN_PROACTIVE_ADVANCE_MS.toDouble())
            .coerceAtMost(MAX_PROACTIVE_ADVANCE_MS.toDouble())
        val currentGrade = networkHealthProvider?.invoke() ?: com.example.kilo.networkmonitor.NetworkGrade.GOOD
        val networkMultiplier = when (currentGrade) {
            com.example.kilo.networkmonitor.NetworkGrade.EXCELLENT -> NETWORK_GOOD_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.GOOD -> NETWORK_GOOD_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.MODERATE -> NETWORK_FAIR_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.POOR -> NETWORK_POOR_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.CRITICAL -> NETWORK_CRITICAL_MULTIPLIER
        }
        val adjustedAdvance = (proactiveAdvance * networkMultiplier).toLong()
        val refreshAt = (lease.info.expiresAtEpochMs - adjustedAdvance).coerceAtLeast(now + 5_000L)

        val newDualLease = if (existing == null) {
            DualLease(current = lease)
        } else {
            existing.copy(current = lease)
        }
        dualLeases[mediaId] = newDualLease

        // Schedule proactive refresh if not already in flight
        if (!inFlightRefresh.contains(mediaId)) {
            val delay = (refreshAt - now).coerceAtLeast(1_000L)
            scheduleProactiveRefresh(mediaId, delay, lease.generation)
        }

        Log.d(TAG, "leaseUpdated id=$mediaId expiresInMs=${lease.info.expiresAtEpochMs - now} " +
            "proactiveAtMs=$refreshAt (advance=${adjustedAdvance}ms multiplier=$networkMultiplier)")
    }

    private fun scheduleProactiveRefresh(mediaId: String, delayMs: Long, expectedGeneration: Long) {
        scope.launch {
            delay(delayMs)
            // Verify still relevant (not superseded by newer lease)
            val currentLease = dualLeases[mediaId]?.current
            if (currentLease == null || currentLease.generation != expectedGeneration) {
                Log.d(TAG, "refreshSkipped id=$mediaId generationMismatch")
                return@launch
            }
            refreshProactively(mediaId, currentLease)
        }
    }

    private fun refreshProactively(mediaId: String, currentLease: StreamLeaseManager.Lease) {
        if (inFlightRefresh.add(mediaId).not()) {
            Log.d(TAG, "refreshAlreadyInFlight id=$mediaId")
            return
        }

        scope.launch {
            try {
                Log.i(TAG, "proactiveRefreshStart id=$mediaId")
                val context = getContext() ?: return@launch

                // Resolve new stream using the same videoId
                val videoId = extractVideoId(currentLease.mediaId)
                if (videoId.isBlank()) {
                    Log.w(TAG, "refreshFailed id=$mediaId noVideoId")
                    return@launch
                }

                // Get fresh stream from provider (bypassing cache)
                val newInfo = resolveFreshStream(context, videoId, currentLease.info)
                    ?: return@launch

                // Create new lease with incremented generation
                val newLease = StreamLeaseManager.replace(mediaId, newInfo)
                    ?: return@launch

                // Atomic swap: replace pending, then swap current
                dualLeases.compute(mediaId) { _, existing ->
                    if (existing == null) return@compute null
                    // Cancel any pending job
                    existing.pendingJob?.cancel()
                    existing.copy(
                        pending = newLease,
                        swapInProgress = true
                    )
                }

                // Schedule atomic swap after brief overlap (2s) to let in-flight reads complete
                scope.launch {
                    delay(2_000)
                    atomicSwap(mediaId)
                }

                Log.i(TAG, "proactiveRefreshReady id=$mediaId newGeneration=${newLease.generation}")

            } catch (e: Exception) {
                Log.w(TAG, "proactiveRefreshError id=$mediaId", e)
            } finally {
                inFlightRefresh.remove(mediaId)
                // Schedule retry with exponential backoff
                scheduleRetry(mediaId)
            }
        }
    }

    private fun atomicSwap(mediaId: String) {
        dualLeases.computeIfPresent(mediaId) { _, existing ->
            val pending = existing.pending ?: return@computeIfPresent existing
            Log.i(TAG, "atomicSwap id=$mediaId currentGen=${existing.current.generation} pendingGen=${pending.generation}")
            existing.copy(
                current = pending,
                pending = null,
                swapInProgress = false
            )
        }
    }

    private fun scheduleRetry(mediaId: String) {
        val currentLease = dualLeases[mediaId]?.current ?: return
        val retryDelay = 30_000L // 30s base retry
        scheduleProactiveRefresh(mediaId, retryDelay, currentLease.generation)
    }

    /**
     * Get the best available lease for a mediaId at a given position.
     * Returns pending lease if swap is in progress and position is beyond swap point.
     */
    fun getLeaseForPosition(mediaId: String, positionMs: Long): StreamLeaseManager.Lease? {
        val dual = dualLeases[mediaId] ?: return StreamLeaseManager.lease(mediaId)

        // If seek preload target exists for this mediaId, prioritize pending
        val seekTarget = seekPreloadTargets[mediaId]
        if (seekTarget != null && positionMs >= seekTarget - 5_000) {
            // Within 5s of seek target - use pending if available
            return dual.pending ?: dual.current
        }

        // Normal playback: use current unless swap in progress and we're past a threshold
        if (dual.swapInProgress && dual.pending != null) {
            // During swap, prefer pending for new reads
            return dual.pending
        }

        return dual.current
    }

    /**
     * Notify that a seek is about to happen. Pre-fetches lease for target position.
     */
    fun onSeek(mediaId: String, targetPositionMs: Long) {
        seekPreloadTargets[mediaId] = targetPositionMs

        // If we have a pending lease, it's already being prepared
        val dual = dualLeases[mediaId]
        if (dual?.pending == null && !inFlightRefresh.contains(mediaId)) {
            val current = dual?.current ?: StreamLeaseManager.lease(mediaId) ?: return
            val videoId = extractVideoId(mediaId)
            if (videoId.isBlank()) return

            // Trigger immediate refresh for seek target
            scope.launch {
                try {
                    val context = getContext() ?: return@launch
                    val newInfo = resolveFreshStream(context, videoId, current.info)
                        ?: return@launch
                    val newLease = StreamLeaseManager.replace(mediaId, newInfo)
                    if (newLease != null) {
                        dualLeases.computeIfPresent(mediaId) { _, existing ->
                            existing.pendingJob?.cancel()
                            existing.copy(pending = newLease)
                        }
                        Log.i(TAG, "seekPreloadReady id=$mediaId targetMs=$targetPositionMs")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "seekPreloadFailed id=$mediaId", e)
                }
            }
        }
    }

    /**
     * Called when seek completes. Clears preload target.
     */
    fun onSeekComplete(mediaId: String) {
        seekPreloadTargets.remove(mediaId)
    }

    /**
     * Get a CDN-rotated URL for the same stream (same itag/mime, different host).
     * Used by RefreshingHttpDataSource when current host fails.
     */
    fun getAlternativeCdnUrl(originalUrl: String): String? {
        val uri = Uri.parse(originalUrl)
        val host = uri.host ?: return null

        // Find next CDN host
        val nextIndex = (hostIndex.incrementAndGet() % cdnHosts.size).toInt()
        val newHost = cdnHosts[nextIndex]

        // Replace host prefix (rr1---sn- -> rr2---sn-)
        val newHostFull = if (host.contains("sn-")) {
            val parts = host.split("sn-")
            if (parts.size >= 2) "${cdnHosts[nextIndex]}sn-${parts[1]}" else host
        } else if (host == "manifest.googlevideo.com") {
            // Rotate to rr hosts
            cdnHosts[nextIndex % 5]
        } else {
            host
        }

        return uri.buildUpon().encodedAuthority(newHostFull).build().toString()
    }

    private fun extractVideoId(mediaId: String): String {
        // Handle spotify_saved_*, yt:*, etc.
        return if (mediaId.startsWith("yt:")) {
            mediaId.removePrefix("yt:").substringBefore(':')
        } else if (mediaId.startsWith("spotify_saved_")) {
            // Will be resolved via HybridEngine - return empty to trigger search
            ""
        } else {
            mediaId.substringBefore('-').substringBefore(':')
        }
    }

    private suspend fun resolveFreshStream(
        context: Context,
        videoId: String,
        currentInfo: StreamInfo
    ): StreamInfo? = withContext(Dispatchers.IO) {
        // Get YouTube Music provider and resolve fresh stream
        val provider = HybridSourceRegistry.getProvider(HybridSourceRegistry.SOURCE_ID_YOUTUBE) as? YouTubeMusicSourceProvider
        provider?.let {
            // Use resolveStream with yt: prefix for trackId
            val trackId = "yt:$videoId"
            val resolved = it.resolveStream(
                trackId = trackId,
                title = "",
                artist = "",
                durationMs = currentInfo.durationMs,
                preferLossless = false
            )
            if (resolved != null) {
                return@withContext resolved
            }
        }
        null
    }

    private fun getContext(): Context? {
        // Get app context from VybeMediaService or similar
        return try {
            Class.forName("com.example.kilo.VybeMediaService")
                .getDeclaredField("appContext")
                .apply { isAccessible = true }
                .get(null) as? Context
        } catch (e: Exception) {
            null
        }
    }

    private fun extractItag(url: String): Int {
        return Uri.parse(url).getQueryParameter("itag")?.toIntOrNull() ?: -1
    }

    /** Shutdown all background work */
    fun shutdown() {
        (scope.coroutineContext[Job] as? Job)?.cancel()
        dualLeases.clear()
        inFlightRefresh.clear()
        seekPreloadTargets.clear()
        StreamLeaseManager.removeListener(::onLeaseUpdated)
    }

    /** Check if a fresh replacement lease is available for the given mediaId. */
    fun hasFreshReplacement(mediaId: String): Boolean {
        val dual = dualLeases[mediaId]
        return dual?.pending != null && dual.swapInProgress
    }

    /** Observe playback for proactive lease management. */
    fun observePlayback(mediaId: String, playWhenReady: Boolean, upcomingMediaIds: List<String>) {
        val id = mediaId.trim()
        val targets = if (playWhenReady && id.isNotBlank() && !id.startsWith("radio:")) {
            buildSet {
                add(id)
                upcomingMediaIds.asSequence().map(String::trim)
                    .filter { it.isNotBlank() && !it.startsWith("radio:") }
                    .take(2).forEach(::add)
            }
        } else emptySet()

        // Update prioritized IDs (similar to StreamLeaseRefreshCoordinator)
        dualLeases.keys.filterNot(targets::contains).forEach { stale ->
            // Could cancel scheduled refreshes for non-prioritized items
        }

        targets.forEach { target ->
            StreamLeaseManager.lease(target)?.let(::scheduleProactiveRefreshFromLease)
        }
    }

    private fun scheduleProactiveRefreshFromLease(lease: StreamLeaseManager.Lease) {
        val mediaId = lease.mediaId
        if (inFlightRefresh.contains(mediaId)) return

        val now = System.currentTimeMillis()
        val leaseLifetime = lease.info.expiresAtEpochMs - lease.storedAtMs
        val proactiveAdvance = (leaseLifetime * PROACTIVE_REFRESH_RATIO)
            .coerceAtLeast(MIN_PROACTIVE_ADVANCE_MS.toDouble())
            .coerceAtMost(MAX_PROACTIVE_ADVANCE_MS.toDouble())
        val networkMultiplier = when (networkHealthProvider?.invoke() ?: com.example.kilo.networkmonitor.NetworkGrade.GOOD) {
            com.example.kilo.networkmonitor.NetworkGrade.EXCELLENT -> NETWORK_GOOD_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.GOOD -> NETWORK_GOOD_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.MODERATE -> NETWORK_FAIR_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.POOR -> NETWORK_POOR_MULTIPLIER
            com.example.kilo.networkmonitor.NetworkGrade.CRITICAL -> NETWORK_CRITICAL_MULTIPLIER
        }
        val adjustedAdvance = (proactiveAdvance * networkMultiplier).toLong()
        val refreshAt = (lease.info.expiresAtEpochMs - adjustedAdvance).coerceAtLeast(now + 5_000L)
        val delay = (refreshAt - now).coerceAtLeast(1_000L)
        scheduleProactiveRefresh(mediaId, delay, lease.generation)
    }
}