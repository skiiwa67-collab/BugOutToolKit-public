package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class Fix125Test {
    private val panned = CamState(32.0, -97.0, 16.0, panned = true)
    private val free = panned.copy(panned = false)

    @Test fun recenterClearsLiveStateSoTheNextIdleKeepsFollow() {
        // rose recenter cleared Places.mapCam; the session / prefs copies still say panned -> the live one wins
        assertFalse(Follow125.prevPanned(free, panned, panned))
        assertFalse(CamPolicy.followHeld(free.copy(panned = CamPolicy.panned(Follow125.prevPanned(free, panned, panned), false, false))))
    }
    @Test fun panStillHoldsFollow() { assertTrue(Follow125.prevPanned(panned, free, free)) }
    @Test fun coldStartFallsBackToSessionThenSaved() {
        assertTrue(Follow125.prevPanned(null, panned, free)); assertTrue(Follow125.prevPanned(null, null, panned)); assertFalse(Follow125.prevPanned(null, null, null)) }

    @Test fun offRouteNeedsConsecutiveFixesAndHold() { val t = OffRoute125()
        assertFalse(t.onFix(50.0, 0.0, 0)); assertFalse(t.onFix(50.0, 0.0, 1000)); assertFalse(t.onFix(50.0, 0.0, 2000))
        assertFalse(t.onFix(50.0, 0.0, 3000)); assertTrue(t.onFix(50.0, 0.0, 4000)) }
    @Test fun frontageRoadAt45mTripsUnderOld60mLine() { val t = OffRoute125(); var fired = false
        for (s in 0..5) fired = fired || t.onFix(45.0, 0.0, s * 1000L); assertTrue(fired); assertFalse(Nav.offRoute(Nav.Progress(0, 0.0, 0.0, 45.0))) }
    @Test fun backOnRouteResets() { val t = OffRoute125()
        t.onFix(50.0, 0.0, 0); t.onFix(50.0, 0.0, 1000); assertFalse(t.onFix(10.0, 0.0, 2000))
        assertFalse(t.onFix(50.0, 0.0, 3000)); assertFalse(t.onFix(50.0, 0.0, 5000)); assertTrue(t.onFix(50.0, 0.0, 7000)) }
    @Test fun retriesAfterCooldownWhileStillOff() { val t = OffRoute125(); var fires = 0
        for (s in 0..40) if (t.onFix(80.0, 0.0, s * 1000L)) fires++
        assertTrue(fires >= 2) ; assertTrue(fires <= 3) }
    @Test fun startGapAndArrivalHoldSuppress() { val t = OffRoute125()
        for (s in 0..10) assertFalse(t.onFix(50.0, 30.0, s * 1000L))
        for (s in 0..10) assertFalse(t.onFix(500.0, 0.0, s * 1000L, hold = true))
        for (s in 0..10) assertFalse(t.onFix(null, 0.0, s * 1000L)) }
    @Test fun roadLabelIsBrief() { assertTrue(Road125.SHOW_MS in 2000L..6000L) }
}
