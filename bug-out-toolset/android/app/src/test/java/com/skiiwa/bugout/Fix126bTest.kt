package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** vc126b A1 (Helios 11-03): the 200 m lot tier needs a drive in from beyond LOT_M. Fails on 227dc52 (parked start arrived). */
class Fix126bTest {
    @Test fun parkedStartAt150mNeverArrives() { var s = Arrive.State(); var t = 0L
        repeat(60) { s = Arrive.step(s, Arrive.Fix(t, 150.0, 0.0)); t += 1000 }
        assertTrue(s.armed); assertFalse(s.lotArmed); assertNull(s.done) }
    @Test fun inaccurateFixDoesNotArmLot() { assertFalse(Fix126.lotArmOk(230.0, 40.0)); assertTrue(Fix126.lotArmOk(260.0, 40.0)) }
    @Test fun drivenInStillArrives() { var s = Arrive.State(); s = Arrive.step(s, Arrive.Fix(0, 900.0, 30.0)); s = Arrive.step(s, Arrive.Fix(4000, 800.0, 30.0))
        assertTrue(s.lotArmed); var t = 10_000L; var d = 195.0; repeat(20) { s = Arrive.step(s, Arrive.Fix(t, d, 6.0)); d -= 1.2; t += 1000 }   // vc126c (4): lot crawl in
        val t0 = t; while (t <= t0 + Fix126.LOT_DWELL_MS) { s = Arrive.step(s, Arrive.Fix(t, 170.0, 0.0)); t += 1000 }
        assertEquals(Arrive.Outcome.ARRIVED, s.done) }
    @Test fun myPinStillKeptOnArrival() { assertTrue(PinKeep.keep(false, true, "MY PIN")); assertFalse(PinKeep.keep(false, false, "MY PIN")) }
}
