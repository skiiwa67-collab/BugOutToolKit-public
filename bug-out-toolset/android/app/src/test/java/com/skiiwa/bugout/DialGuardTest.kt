package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.6.87 guard (Chris rule): behaviour of the 0.6.85 speedometer + compass must not break.
 * Position and size of the dial, rose and sign may change; these behaviours may not.
 */
class DialGuardTest {
    private val msg = "Chris rule: compass heading/speed behavior from 0.6.85 must not break."
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText(Charsets.UTF_8).replace("\r", "")
    private fun body(s: String, start: String): String { val i = s.indexOf(start); assertTrue(msg, i >= 0)
        val j = s.indexOf("\n@Composable", i + start.length).let { if (it < 0) s.length else it }; return s.substring(i, j) }
    private fun near(e: Double, a: Float) = assertEquals(msg, e, a.toDouble(), 1e-3)

    /** 3D: the rose lies flat on the terrain - an ellipse with b/a = cos(map pitch), drawn with the live pitch. */
    @Test fun rose3dLiesFlatTiltedWithPitch() {
        for (pitch in listOf(0.0, 30.0, 45.0, 60.0)) { val c = Math.cos(Math.toRadians(pitch))
            Dial.roseXY(0.0, 0.0, pitch, 1f).let { (x, y) -> near(0.0, x); near(-c, y) }      // N: foreshortened by cos(pitch)
            Dial.roseXY(90.0, 0.0, pitch, 1f).let { (x, y) -> near(1.0, x); near(0.0, y) }    // E: full width, never foreshortened
            Dial.roseXY(180.0, 0.0, pitch, 1f).let { (x, y) -> near(0.0, x); near(c, y) } }
        near(0.5, NavBaseline.roseRatio(60.0))
        val r = body(src("SpeedDial.kt"), "@Composable private fun Rose3d(")
        assertTrue(msg, r.contains("Math.cos(Math.toRadians(pp))") && r.contains("Dial.roseXY(d.toDouble(), mapBearing, pp") && r.contains("Dial.roseXY(h, mapBearing, pp"))
    }

    /** 3D: the speed-limit sign and the speed/heading billboard stay upright (no tilt or rotation transform). */
    @Test fun signStaysUprightIn3d() {
        val s = src("SpeedDial.kt"); val sign = body(s, "@Composable private fun SpeedLimitSign(")
        for (bad in listOf("rotationX", "rotationY", "rotationZ", "graphicsLayer", "rotate(", "cameraDistance")) assertTrue(msg, !sign.contains(bad))
        val rose = body(s, "@Composable private fun Rose3d(")
        assertTrue(msg, !rose.contains("SpeedLimitSign("))
        val cluster = s.indexOf("SpeedLimitSign(limit, onFoot)"); assertTrue(msg, cluster >= 0 && cluster < s.indexOf("Rose3d(mph, avgMph"))
        assertTrue(msg, !rose.substringAfter("Upright billboard").contains("rotation"))
    }

    /** Heading readout and rose/ring rotation track the bearing. */
    @Test fun headingTracksBearing() {
        assertTrue(msg, Dial.readout(90.0, false).startsWith("E 090")); assertTrue(msg, Dial.readout(359.6, false).startsWith("N 000"))
        assertTrue(msg, Dial.readout(225.0, false).startsWith("SW 225")); assertEquals(msg, Dial.PLACEHOLDER, Dial.readout(null, false))
        assertEquals(msg, -30.0, Dial.ringRot(30.0), 1e-9); assertEquals(msg, 60.0, Dial.pointerAngle(90.0, 30.0), 1e-9)
        Dial.roseXY(45.0, 45.0, 50.0, 1f).let { (x, y) -> near(0.0, x); assertTrue(msg, y < 0f) }   // course == map bearing points straight up
        Dial.roseXY(0.0, 90.0, 0.0, 1f).let { (x, y) -> near(-1.0, x); near(0.0, y) }             // map turned to E: north sits on the left
        val h = Dial.Heading(); assertEquals(msg, 120.0, h.update(120.0, true, 5.0)!!, 1e-9)
        assertEquals(msg, 120.0, h.update(300.0, true, 1.0)!!, 1e-9); assertTrue(msg, h.held)        // below 1.5 m/s the last heading is held
        assertEquals(msg, 10.0, h.update(370.0, true, 2.0)!!, 1e-9)
    }

    /** Speed = speed_mps x 2.23694 (0.6.85), shown rounded to a whole mph. */
    @Test fun speedTracksMpsToMph() {
        assertTrue(msg, src("MainActivity.kt").contains("fix?.speedMps?.let { it * 2.23694 }"))
        val mph = { mps: Double -> mps * 2.23694 }
        assertEquals(msg, "45", SpeedSign.speedText(mph(20.0))); assertEquals(msg, "0", SpeedSign.speedText(mph(0.0)))
        assertEquals(msg, "60", SpeedSign.speedText(mph(26.8224))); assertEquals(msg, "100", SpeedSign.speedText(mph(44.704)))
        assertEquals(msg, Dial.SPEED_3DIGIT_SP, Dial.speedSp(mph(44.704))); assertEquals(msg, Dial.SPEED_SP, Dial.speedSp(mph(20.0)))
    }
}