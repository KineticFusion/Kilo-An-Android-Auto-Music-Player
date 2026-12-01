package com.example.kilo.qol

/**
 * SponsorBlock / non-music segment skipping (PRD Phase 4, niche #6).
 * Optional toggle; auto-skip music-video intros/outros/talking-skits on YouTube tracks.
 * Pure parsing + decision logic; fetching the SponsorBlock API is left to the caller.
 */
object SponsorBlock {

    @Volatile var enabled: Boolean = false

    data class Segment(
        val startMs: Long,
        val endMs: Long,
        val category: String,
        val actionType: String = "skip"
    )

    /** Non-music categories skipped when [enabled]. */
    val defaultCategories = setOf(
        "sponsor", "selfpromo", "interaction", "intro", "outro",
        "preview", "music_offtopic", "poi_highlight"
    )

    private val segmentsByVideo = mutableMapOf<String, List<Segment>>()

    fun setSegments(videoId: String, segments: List<Segment>) {
        synchronized(segmentsByVideo) { segmentsByVideo[videoId] = segments }
    }

    /** Parse SponsorBlock API `segments` JSON shape `[{category,actionType,segment:[start,end],...}]`. */
    fun parseSegments(json: String): List<Segment> {
        val out = mutableListOf<Segment>()
        val segRegex = Regex("\"segment\"\\s*:\\s*\\[\\s*([0-9.]+)\\s*,\\s*([0-9.]+)\\s*]")
        val catRegex = Regex("\"category\"\\s*:\\s*\"([^\"]+)\"")
        val actRegex = Regex("\"actionType\"\\s*:\\s*\"([^\"]+)\"")
        val blocks = json.split(Regex("\\},\\s*\\{"))
        for (block in blocks) {
            val seg = segRegex.find(block) ?: continue
            val startMs = (seg.groupValues[1].toDoubleOrNull() ?: continue) * 1000.0
            val endMs = (seg.groupValues[2].toDoubleOrNull() ?: continue) * 1000.0
            val category = catRegex.find(block)?.groupValues?.get(1).orEmpty()
            val action = actRegex.find(block)?.groupValues?.get(1) ?: "skip"
            if (endMs > startMs) out.add(Segment(startMs.toLong(), endMs.toLong(), category, action))
        }
        return out
    }

    /** If [positionMs] is inside a skippable segment for [videoId], return the seek target (segment end); else null. */
    fun skipTargetMs(videoId: String, positionMs: Long, categories: Set<String> = defaultCategories): Long? {
        if (!enabled) return null
        val list = synchronized(segmentsByVideo) { segmentsByVideo[videoId].orEmpty() }
        val seg = list.firstOrNull {
            it.actionType.equals("skip", true) &&
                it.category in categories &&
                positionMs >= it.startMs && positionMs < it.endMs - 200 // small guard
        } ?: return null
        return seg.endMs
    }
}
