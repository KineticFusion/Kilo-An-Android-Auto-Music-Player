package com.example.kilo.qol

/**
 * A-B Loop Repeater (PRD Phase 4, niche #5).
 * Set point A and point B on any seekbar to loop a section (guitar solo, chorus,
 * vocal practice); pairs with **Sing** mode.
 */
object ABLoop {

    @Volatile var pointAMs: Long? = null
        private set
    @Volatile var pointBMs: Long? = null
        private set

    val active: Boolean get() = pointAMs != null && pointBMs != null && pointBMs!! > pointAMs!!

    fun setA(positionMs: Long) { pointAMs = positionMs.coerceAtLeast(0L); normalize() }
    fun setB(positionMs: Long) { pointBMs = positionMs.coerceAtLeast(0L); normalize() }

    /** Set A at current position. */
    fun markA(positionMs: Long) = setA(positionMs)
    /** Set B at current position. */
    fun markB(positionMs: Long) = setB(positionMs)

    fun clear() { pointAMs = null; pointBMs = null }

    /** If A/B active and [positionMs] >= B, return seek target A; else null. */
    fun wrapTargetMs(positionMs: Long): Long? {
        val a = pointAMs ?: return null
        val b = pointBMs ?: return null
        if (b <= a) return null
        return if (positionMs >= b) a else null
    }

    /** Convenience: adjust playback position into [A,B) loop. */
    fun loopedPosition(positionMs: Long): Long {
        val a = pointAMs ?: return positionMs
        val b = pointBMs ?: return positionMs
        if (b <= a) return positionMs
        if (positionMs < a) return a
        if (positionMs >= b) return a + (positionMs - b)
        return positionMs
    }

    private fun normalize() {
        val a = pointAMs ?: return
        val b = pointBMs ?: return
        if (b <= a) pointBMs = null // invalid ordering; keep only A
    }
}
