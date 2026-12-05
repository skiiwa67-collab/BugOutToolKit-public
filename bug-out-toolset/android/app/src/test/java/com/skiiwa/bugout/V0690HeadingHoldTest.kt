package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #1 (Chris drive test): the map snapped north when he stopped. Moving east, then 60 s of null bearing keeps camera + rose at ~95°. */
class V0690HeadingHoldTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    /** The MainActivity chain at 15 Hz: ladder -> HeadingCam -> Hold -> camBearing (camera) and the 3D rose. */
    private fun run(sensor: (Long) -> Double?): List<Double> { val l = HeadingLadder.Ladder(); val cam = Nav3d.HeadingCam(); val hold = Nav3d.Hold(); val out = ArrayList<Double>()
        var t = 0L; var last = 0L
        fun step() { val p = l.pick(t, sensor(t), false); val b = cam.update(p.deg, (t - last) / 1000.0); last = t; hold.feed(b)
            out += Nav3d.camBearing(b, hold.deg, 12.0) }
        while (t < 10_000) { if (t % 1000 == 0L) l.gps(95.0, true, 4.0, 13.4, t); step(); t += 66 }   // ~30 mph east
        while (t < 70_000) { if (t % 1000 < 66) l.gps(0.0, false, null, 0.0, t); step(); t += 66 }    // stopped: no bearing for 60 s
        return out }
    @Test fun stoppedSixtySecondsKeepsNinetyFiveNoSensor() { val o = run { null }; assertEquals(95.0, o.last(), 0.5); assertTrue(o.drop(160).all { Math.abs(it - 95.0) < 0.5 }) }
    @Test fun stoppedSixtySecondsIgnoresTheSensorSwing() { val o = run { t -> if (t > 10_000) 0.0 else null }; assertTrue(o.drop(160).all { Math.abs(it - 95.0) < 0.5 }) }
    @Test fun resumesCogWhenMoving() { val l = HeadingLadder.Ladder(); l.gps(95.0, true, 4.0, 13.4, 0); l.gps(0.0, false, null, 0.0, 1000)
        assertEquals(HeadingLadder.Src.HELD_COG, l.pick(60_000, 10.0, false).src); l.gps(180.0, true, 4.0, 13.4, 61_000)
        assertEquals(HeadingLadder.Pick(180.0, HeadingLadder.Src.COG), l.pick(61_000, 10.0, false)) }
    @Test fun neverZeroFallback() { assertEquals(95.0, Nav3d.camBearing(null, 95.0, 12.0), 0.0); assertEquals(12.0, Nav3d.camBearing(null, null, 12.0), 0.0)
        assertFalse(m.contains("navBearing ?: 0.0")); assertTrue(m.contains("Cam3d(at, z, sc?.pitch ?: Tilt137.pitch(z), Nav3d.camBearing(navBearing, headHold.deg, Places.mapCam?.bearing)"))   // vc126c item 5
        assertTrue(m.contains("if (view3d) Nav3d.camBearing(navBearing, headHold.deg, Places.mapCam?.bearing) else 0.0")) }
}
