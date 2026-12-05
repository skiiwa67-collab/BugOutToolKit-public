package com.skiiwa.bugout

/**
 * vc126 (Chris 2:44 CT, vc125 drive report).
 *
 * #1 Arrival never fired at Work. Root cause: [Arrive] only counts a stop within R_M (50 m) of the pin; a building pin with
 * the car parked in the adjacent lot is ~100-200 m out, so the route never ended. Fix: a destination-area tier - stopped
 * (nearly 0 mph) within [LOT_M] for [LOT_DWELL_MS] also arrives (longer dwell so a red light near the stop does not end it).
 * Double '193 ARL' pin: the map hid a kept pin under the active pin only within SNAP_M (2 m); a saved place and a kept pin for
 * the same address a few metres apart both drew. Now hidden within [DUP_M] (MyPins.SAME_PIN_M, the same "same pin" rule as reuse).
 *
 * #2 Back from Settings at the 50 mi scale. Root cause: Settings is a full page, so the MapView is rebuilt and the camera
 * starts from the session / prefs copy (kept only once a camera is "real"), else the neutral default; the 3D follow only
 * re-applied on a rose tap (tick3d). Fix (Follow125 pattern): the live Places.mapCam wins, and coming back from Settings
 * during guidance re-applies the follow camera once.
 *
 * #3 Car Bluetooth silent. The attributes were set once at TTS init; an engine rebind (setLanguage) can drop them, so prompts
 * fall back to a stream some head units do not play. Stock pattern: navigation-guidance attributes on every utterance, transient
 * may-duck focus, abandoned when done.
 */
object Fix126 {
    const val LOT_M = 200.0; const val LOT_DWELL_MS = 20_000L
    val DUP_M get() = MyPins.SAME_PIN_M
    /** vc126c (4) A1 leftover: a red light within LOT_M after driving in no longer arrives. Conservative rule: the lot tier stop
     *  must be within [LOT_NEAR_M], or (60..200 m) follow a real lot pattern - at least [CRAWL_MS] of slow rolling
     *  ([CRAWL_MIN_MPH]..[CRAWL_MAX_MPH]) inside LOT_M before the stop (pulling in, hunting for a space). A red light is a
     *  straight decel from road speed, a few seconds at most below 12 mph. */
    const val LOT_NEAR_M = 60.0; const val CRAWL_MS = 15_000L; const val CRAWL_MIN_MPH = 1.0; const val CRAWL_MAX_MPH = 12.0; const val CRAWL_GAP_MS = 5_000L
    /** Destination-area arrival: nearly stopped for [LOT_DWELL_MS] within [LOT_NEAR_M], or within [LOT_M] after a lot crawl. */
    fun lotArrived(distM: Double, slowSince: Long?, tMs: Long, crawlMs: Long) = slowSince != null && tMs - slowSince >= LOT_DWELL_MS &&
        (distM <= LOT_NEAR_M || (distM <= LOT_M && crawlMs >= CRAWL_MS))
    /** Slow-rolling time inside LOT_M; gaps longer than [CRAWL_GAP_MS] count as that cap. */
    fun crawl(acc: Long, distM: Double, mph: Double, dtMs: Long) = if (distM <= LOT_M && mph >= CRAWL_MIN_MPH && mph <= CRAWL_MAX_MPH && dtMs > 0) acc + minOf(dtMs, CRAWL_GAP_MS) else acc
    /** vc126b A1 (Helios): the lot tier arms only once a fix was clearly beyond LOT_M (accuracy circle included), so starting
     *  guidance while parked 100-200 m from the pin never "arrives" without driving. */
    fun lotArmOk(distM: Double, accM: Double?) = distM > LOT_M + (accM ?: 0.0)
    fun camStart(live: CamState?, session: CamState?, saved: CamState?): CamState = CamPolicy.start(live ?: session, saved)
    fun backFromSettings(prev: Screen, now: Screen) = prev == Screen.SETTINGS && now != Screen.SETTINGS
}
