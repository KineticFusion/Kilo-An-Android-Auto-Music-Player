package com.example.kilo.karaoke

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class VocalStripProgress(
    val trackId: String = "",
    val isRunning: Boolean = false,
    val isComplete: Boolean = false,
    val strippedFraction: Float = 0f, // 0.0f .. 1.0f across whole song
    val strippedPercent: Int = 0,     // 0 .. 100
    val etaSeconds: Int = 0
)

object BackgroundVocalStripper {
    private const val TAG = "KiloBackgroundStripper"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val progressMap = ConcurrentHashMap<String, MutableStateFlow<VocalStripProgress>>()

    @Volatile
    var prioritySampleIndex: Long = 0L

    fun getProgressFlow(trackId: String): StateFlow<VocalStripProgress> {
        return progressMap.computeIfAbsent(trackId) {
            MutableStateFlow(VocalStripProgress(trackId = trackId))
        }.asStateFlow()
    }

    fun updatePrioritySampleIndex(sampleIndex: Long) {
        prioritySampleIndex = sampleIndex
    }

    fun resetTrack(trackId: String) {
        progressMap[trackId]?.value = VocalStripProgress(trackId = trackId)
    }

    fun cancelTrack(trackId: String) {
        val prefix = "${trackId}_"
        activeJobs.entries.toList().forEach { (key, job) ->
            if (key.startsWith(prefix) || key == trackId) {
                job.cancel()
                activeJobs.remove(key)
            }
        }
        progressMap[trackId]?.value = VocalStripProgress(trackId = trackId)
    }

    fun cancelAll() {
        activeJobs.entries.toList().forEach { (key, job) ->
            job.cancel()
            activeJobs.remove(key)
        }
        progressMap.keys.toList().forEach { trackId ->
            progressMap[trackId]?.value = VocalStripProgress(trackId = trackId)
        }
    }

    suspend fun awaitActiveSeparations() {
        val jobs = activeJobs.values.toList()
        for (job in jobs) {
            if (job.isActive) job.join()
        }
    }

    fun startOrContinueSeparation(
        trackId: String,
        modelId: String,
        separationBlock: suspend (progressCallback: (Float, Int) -> Unit) -> Boolean
    ) {
        val jobKey = "${trackId}_${modelId}"
        val flow = progressMap.computeIfAbsent(trackId) {
            MutableStateFlow(VocalStripProgress(trackId = trackId))
        }

        if (flow.value.isComplete) {
            flow.value = flow.value.copy(
                isRunning = false,
                isComplete = true,
                strippedFraction = 1f,
                strippedPercent = 100,
                etaSeconds = 0
            )
            return
        }

        if (activeJobs[jobKey]?.isActive == true) {
            // Already running in detached background scope! Do not cancel, restart, or reset progress.
            return
        }

        val job = scope.launch {
            flow.value = flow.value.copy(
                trackId = trackId,
                isRunning = true,
                isComplete = false
            )
            try {
                val success = separationBlock { fraction, eta ->
                    val currentPct = (fraction * 100).toInt().coerceIn(0, 100)
                    val maxFrac = maxOf(flow.value.strippedFraction, fraction.coerceIn(0f, 1f))
                    val maxPct = maxOf(flow.value.strippedPercent, currentPct)
                    flow.value = flow.value.copy(
                        isRunning = true,
                        isComplete = false,
                        strippedFraction = maxFrac,
                        strippedPercent = maxPct,
                        etaSeconds = eta.coerceAtLeast(0)
                    )
                }
                if (success) {
                    flow.value = flow.value.copy(
                        isRunning = false,
                        isComplete = true,
                        strippedFraction = 1f,
                        strippedPercent = 100,
                        etaSeconds = 0
                    )
                } else {
                    flow.value = flow.value.copy(isRunning = false)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                flow.value = VocalStripProgress(trackId = trackId)
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Background vocal stripping failed for track $trackId", e)
                flow.value = flow.value.copy(isRunning = false)
            } finally {
                activeJobs.remove(jobKey)
            }
        }
        activeJobs[jobKey] = job
    }
}
