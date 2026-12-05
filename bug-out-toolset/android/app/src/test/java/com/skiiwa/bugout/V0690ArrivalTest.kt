package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #3: arrival ends nav at the stop and never reroutes to a reached / passed destination. Synthetic distances only. */
class V0690ArrivalTest {
    private fun run(fixes: List<Arrive.Fix>) = fixes.fold(Arrive.State()) { s, f -> Arrive.step(s, f) }
    /** Approach at 30 mph from [fromM] out, then park at [parkM] past the stop (negative = before) for 10 s, 1 Hz. */
    private fun drive(fromM: Double, parkM: Double, speedKnown: Boolean = true): List<Arrive.Fix> { val out = mutableListOf<Arrive.Fix>(); var t = 0L; var x = -fromM
        while (x < parkM) { out += Arrive.Fix(t, Math.abs(x), 30.0); x += 13.4; t += 1000 }
        repeat(10) { out += Arrive.Fix(t, Math.abs(parkM), if (speedKnown) 0.0 else null); t += 1000 }; return out }
    @Test fun zeroFeetEndsNav() { val s = run(drive(800.0, 0.0)); assertEquals(Arrive.Outcome.ARRIVED, s.done) }
    @Test fun zeroFeetWithoutGpsSpeedStillEnds() { assertEquals(Arrive.Outcome.ARRIVED, run(drive(800.0, 0.0, speedKnown = false)).done) }
    @Test fun threeHundredFeetPastEndsNavNoReroute() { val fixes = drive(800.0, 91.4); var s = Arrive.State()
        for (f in fixes) { s = Arrive.step(s, f); if (f.distM > Arrive.R_M && s.reached) assertTrue("no reroute once reached", Arrive.holdsRoute(s)) }
        assertEquals(Arrive.Outcome.ARRIVED, s.done); assertTrue(Arrive.holdsRoute(s)) }
    @Test fun driveByDoesNotArrive() { val f = (0..40).map { Arrive.Fix(it * 1000L, Math.abs(-400.0 + it * 26.8), 60.0) }   // 60 mph through the stop
        val s = run(f); assertNotEquals(Arrive.Outcome.ARRIVED, s.done); assertEquals(Arrive.Outcome.PASSED, s.done); assertTrue(Arrive.holdsRoute(s)) }
    @Test fun slowRollUpNeedsDwell() { val s = run(listOf(Arrive.Fix(0, 30.0, 3.0), Arrive.Fix(1000, 25.0, 3.0), Arrive.Fix(2000, 22.0, 3.0))); assertNull(s.done) }
    @Test fun stopShortOutsideRDoesNotArrive() { assertNull(run(drive(800.0, -120.0)).done) }
    @Test fun wired() { val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("&& !Arrive.holdsRoute(arr90)")); assertTrue(File("src/main/java/com/skiiwa/bugout/Arrive.kt").readText().contains("NavVoice.farewell(Arrive.TEXT)")); assertTrue(m.contains("arrBanner = o; endNav()")); assertTrue(m.contains("ArrivalWatch(navActive, pinD"))
        assertTrue(m.contains("ArrivalBanner(o")); assertEquals("You have arrived", Arrive.TEXT) }
}
