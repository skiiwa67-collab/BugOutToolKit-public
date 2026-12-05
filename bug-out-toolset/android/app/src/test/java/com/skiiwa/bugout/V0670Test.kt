package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.70: heading source ladder, v1.5.2 peel-off, Helios json, drill banner. */
class V0670Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun md5(f: File) = java.security.MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    @After fun reset() { HeadingLadder.force = false }

    @Test fun movingCogWins() { val l = HeadingLadder.Ladder(); l.gps(91.0, true, 5.0, 2.0, 0); assertEquals(HeadingLadder.Pick(91.0, HeadingLadder.Src.COG), l.pick(0, 200.0, false)) }
    @Test fun cogThresholds() {
        assertFalse(HeadingLadder.cogOk(90.0, true, 5.0, 1.30))   // < 3 mph
        assertTrue(HeadingLadder.cogOk(90.0, true, 20.0, 1.35))   // ≥ 3 mph, 20° ok
        assertFalse(HeadingLadder.cogOk(90.0, true, 20.1, 10.0)); assertFalse(HeadingLadder.cogOk(90.0, false, 1.0, 10.0))
        assertFalse(HeadingLadder.cogOk(0.0, true, 179.9, 0.0))   // what the Moto G reports at the desk
        assertTrue(HeadingLadder.cogOk(90.0, true, null, 10.0)) }
    @Test fun stoppedHoldsLastCog() { val l = HeadingLadder.Ladder(); l.gps(45.0, true, 3.0, 10.0, 0); l.gps(0.0, true, 179.9, 0.0, 1000)
        // 0.6.90 #1 supersedes r2 "sensor beats held COG": stopped holds the last valid COG (sensor and expiry no longer swing it)
        assertEquals(HeadingLadder.Pick(45.0, HeadingLadder.Src.HELD_COG), l.pick(1500, 300.0, false))
        assertEquals(HeadingLadder.Pick(45.0, HeadingLadder.Src.HELD_COG), l.pick(2001, null, false))
        assertEquals(HeadingLadder.Pick(null, HeadingLadder.Src.NONE), HeadingLadder.Ladder().pick(0, null, false)) }
    @Test fun backToCogOnceMoving() { val l = HeadingLadder.Ladder(); assertEquals(HeadingLadder.Src.SENSOR, l.pick(0, 10.0, false).src)
        l.gps(180.0, true, 2.0, 5.0, 10); assertEquals(HeadingLadder.Pick(180.0, HeadingLadder.Src.COG), l.pick(10, 10.0, false)) }
    @Test fun forcedOverridesLadder() { val l = HeadingLadder.Ladder(); l.gps(91.0, true, 5.0, 9.0, 0)
        assertEquals(HeadingLadder.Pick(273.0, HeadingLadder.Src.FORCED), l.pick(0, 10.0, true)); assertEquals("W 273°", Dial.readout(273.0, false))
        HeadingLadder.force = true; assertEquals(BuildConfig.DEBUG, HeadingLadder.force) }   // release builds can never force
    @Test fun trueNorthAndLowPass() { assertEquals(3.0, HeadingLadder.toTrue(358.0, 5.0), 1e-9)
        assertEquals(10.0, HeadingLadder.lowPass(null, 10.0, 0.0), 0.0)
        val v = HeadingLadder.lowPass(350.0, 10.0, 300.0); assertTrue(v > 350.0 || v < 10.0)   // shortest arc through north
        assertEquals(20 * (1 - Math.exp(-1.0)) - 10.0, HeadingLadder.lowPass(350.0, 10.0, 300.0), 1e-9) }
    @Test fun sensorWiring() { val h = src("HeadingSource.kt")
        listOf("TYPE_ROTATION_VECTOR", "TYPE_MAGNETIC_FIELD", "TYPE_ACCELEROMETER", "GeomagneticField(", "SENSOR_STATUS_UNRELIABLE").forEach { assertTrue(it, h.contains(it)) }
        val m = src("MainActivity.kt"); assertTrue(m.contains("headLadder.pick(System.currentTimeMillis(), headSensor.deg)")); assertTrue(m.contains("loc.bearingAccuracyDegrees"))
        assertTrue(m.contains("if (BuildConfig.DEBUG) { SubHead(\"Developer\")")); assertTrue(m.contains("Force sample heading"))
        assertTrue(m.contains("speedLimit, navOnFoot, dialCourse, false,"))   // held COG is not dimmed
        assertTrue(src("SpeedDial.kt").contains("val hShot = shot && !HeadingLadder.force")) }
    @Test fun peelOff() { assertEquals(0f, Dial.peelEase(0f), 0f); assertEquals(1f, Dial.peelEase(1f), 0f); assertEquals(0.875f, Dial.peelEase(0.5f), 1e-6f)
        assertEquals(450, Dial.PEEL_MS); assertEquals(43f / 16f, Dial.peelScale(0f, 43, 16), 1e-6f); assertEquals(1f, Dial.peelScale(1f, 43, 16), 1e-6f)
        assertEquals(-91f, Dial.peelFrom(false).first, 0f); assertEquals(-74f, Dial.peelFrom(true).first, 0f)   // speed axis (59dp) → tab centre, 2D / 3D x=122dp
        val d = src("SpeedDial.kt"); assertTrue(d.contains("|| shot")); assertTrue(d.contains("LaunchedEffect(tabShown, still)")) }
    @Test fun heliosJson() { val f = File("src/main/assets/themes/helios.json"); assertEquals("3026861e7fd9e60bbfd701c5a92c04c8", md5(f))
        val j = org.json.JSONObject(f.readText()); assertFalse(j.toString().contains("\"over_limit_fg\""))
        assertTrue(src("AppTheme.kt").contains("t.optJSONObject(\"over_limit_cue\")?.optString(\"fg\")")) }
    @Test fun drillBannerTwoLines() { assertEquals("DRILL ACTIVE · nothing is real", DrillBanner.TEXT)
        val m = src("MainActivity.kt"); assertTrue(m.contains("Text(DrillBanner.LINE1,")); assertTrue(m.contains("Text(D95.drillLine2(phase == Phase.ALERT),"))   /* 0.6.95: LINE2 (+ " · 911…" in ALERT) */; assertFalse(m.contains("Text(DrillBanner.TEXT,")) }
}
