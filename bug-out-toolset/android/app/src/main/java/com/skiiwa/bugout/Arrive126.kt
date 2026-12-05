package com.skiiwa.bugout

/**
 * vc126c (3) arrival banner (bugout-review/2026-10-31-arrived-banner-and-follow-lock #1, plans/2026-10-28-morning-status.md #1):
 *  - the "You have arrived" banner is a small see-through strip at the top edge that stays until the X (no 12 s timeout);
 *    arrival still clears the route and zooms out (endNav path unchanged);
 *  - the router's "You have arrived" step is never the turn card while the trip still has road left (the ~3 s "0 ft · You
 *    have arrived" right after Navigate): the card shows the first real step instead.
 */
object Arrive126 {
    const val BANNER_ALPHA = 0.72f
    /** Road left above this means the arrival step is not real yet (50 m, the Arrive radius). */
    const val REAL_LEFT_KM = Arrive.R_M / 1000.0
    fun isArriveStep(text: String): Boolean { val t = text.lowercase(); return "arrive" in t || "destination" in t }
    /** Index of the step the turn card shows. */
    fun cardIndex(r: RoadRoute, p: Nav.Progress?): Int {
        val i = ((p?.stepIndex ?: -1) + 1).coerceAtMost(r.steps.size - 1).coerceAtLeast(0)
        val s = r.steps.getOrNull(i) ?: return i
        val left = p?.remainingKm ?: r.km
        if (!isArriveStep(s.text) || left <= REAL_LEFT_KM) return i
        return r.steps.indexOfFirst { !isArriveStep(it.text) }.takeIf { it >= 0 } ?: i
    }
    /** Distance on the card: the live distance, except when the card was moved off a premature arrival step. */
    fun cardKm(r: RoadRoute, p: Nav.Progress?): Double { val raw = (p?.stepIndex ?: -1) + 1; val i = cardIndex(r, p)
        return if (i != raw.coerceIn(0, maxOf(0, r.steps.size - 1))) (p?.remainingKm ?: r.km).let { left -> r.steps.getOrNull(i)?.km?.coerceAtMost(left) ?: left }
        else p?.toNextKm ?: (r.steps.firstOrNull()?.km ?: 0.0) }
}
