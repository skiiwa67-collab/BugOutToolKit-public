package com.skiiwa.bugout

/**
 * vc125 (Chris 2:43 CT, vc124 on the Razr while driving).
 *
 * #1 Follow never came back. Root cause: the camera-idle keeper took the previous "panned" mark from the session ViewModel /
 * prefs copy, which the rose recenter never clears (it clears only Places.mapCam). The recenter's own FOCUS move settles,
 * the keeper reads the stale panned=true, and writes it back into Places.mapCam, so the 3D follow stays held for the rest
 * of the trip. Fix: the live camera state (what the recenter clears) wins; the saved copies are only the cold-start fallback.
 */
object Follow125 {
    fun prevPanned(live: CamState?, session: CamState?, saved: CamState?): Boolean = (live ?: session ?: saved)?.panned ?: false
}

/** #2 The current-road pill sat over the YOU puck while following: it is now a brief label (shown on a road change, then fades). */
object Road125 {
    const val SHOW_MS = 4000L; const val FADE_MS = 600
}

/**
 * #3 No reroute on a frontage / service road. Root causes: the 60 m off-route line never trips on a frontage road that runs
 * within ~60 m of the routed highway, the reroute fired once per off-route episode only (a reroute that came back still off
 * never retried), and a trip started from Home / a picked start kept routing from that start. Stock pattern: N consecutive
 * fixes over [THRESH_M] and at least [HOLD_MS] -> reroute from the current fix with the same settings; retried every
 * [COOLDOWN_MS] while still off. Non-blocking: the old route stays until the new one lands.
 */
class OffRoute125 {
    companion object { const val THRESH_M = 35.0; const val FIXES = 3; const val HOLD_MS = Nav.OFF_HOLD_MS; const val COOLDOWN_MS = 15000L }
    private var n = 0; private var since = 0L; private var lastFire = Long.MIN_VALUE / 2
    /** One GPS fix. [offM] = distance from the route polyline (null = no route / no progress). True = reroute now. */
    fun onFix(offM: Double?, gapM: Double, nowMs: Long, hold: Boolean = false): Boolean {
        if (hold || offM == null || offM <= THRESH_M + gapM) { n = 0; return false }
        if (n == 0) since = nowMs; n++
        if (n >= FIXES && nowMs - since >= HOLD_MS && nowMs - lastFire >= COOLDOWN_MS) { lastFire = nowMs; n = 0; return true }
        return false }
}
