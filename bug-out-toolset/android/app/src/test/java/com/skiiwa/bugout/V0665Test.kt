package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.65: compass speed dial (Da Vinci speed-overlimit-v1.3.2, HANDOFF b8c9d7f5) + 3D stop-hold (Chris 12:57). */
class V0665Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun md5s() { assertEquals("459ef4faccf091dbad1c40ccace06a2b", Dial.HANDOFF_MD5); assertEquals("144241ef44eb574ea9f891cbf2555d06", Dial.TOKENS_MD5) }   // 0.6.68: v1.5.1
    @Test fun geometry() { assertEquals(118, Dial.DIAM_DP); assertEquals(11, Dial.BAND_DP); assertEquals(34, Dial.SIGN_W); assertEquals(54, Dial.SIGN_H)   /* 0.6.86 half-size sign */
        assertEquals(52, Dial.TAB_W); assertEquals(48, Dial.TAB_H); assertEquals(184, Dial.CLUSTER_H)
        assertTrue(Dial.SPEED_SP > Dial.SIGN_NUM_SP && Dial.SPEED_SP > 18) }   // driver speed is the largest
    @Test fun cardinalHalfUp() { assertEquals("NE", Dial.card8(22.5)); assertEquals("N", Dial.card8(22.4)); assertEquals("N", Dial.card8(337.5)); assertEquals("NW", Dial.card8(337.4))
        assertEquals("E", Dial.card8(90.0)); assertEquals("W", Dial.card8(273.0)); assertEquals("N", Dial.card8(359.6)); assertEquals(0, Dial.whole(359.6)) }
    @Test fun readout() { assertEquals("E 090°", Dial.readout(90.0, false)); assertEquals("W 273°", Dial.readout(273.0, false)); assertEquals("N 005°", Dial.readout(5.0, false))
        assertEquals("NE 045°", Dial.readout(45.0, false)); assertEquals("--- ---°", Dial.readout(45.0, true)); assertEquals("--- ---°", Dial.readout(null, false)) }
    @Test fun ringAndPointer() { assertEquals(-90.0, Dial.ringRot(90.0), 0.0); assertEquals(0.0, Dial.pointerAngle(90.0, 90.0), 0.0); assertEquals(45.0, Dial.pointerAngle(45.0, 0.0), 0.0) }
    @Test fun headingOnlyFromGpsCourse() { val h = Dial.Heading(); assertNull(h.update(80.0, true, 1.4)); assertTrue(h.held)
        assertEquals(80.0, h.update(80.0, true, 1.5)!!, 0.0); assertFalse(h.held)
        assertEquals(80.0, h.update(200.0, false, 10.0)!!, 0.0); assertTrue(h.held); assertEquals(80.0, h.update(200.0, true, 0.3)!!, 0.0)
        // 0.6.70 (HEADING-SOURCE-SPEC): the sensor fallback now exists, but only in HeadingSource.kt; the dial and the activity never read sensors directly.
        val d = src("SpeedDial.kt") + src("MainActivity.kt"); assertFalse(d.contains("TYPE_MAGNETIC_FIELD") || d.contains("TYPE_ROTATION_VECTOR") || d.contains("GeomagneticField"))
        val hs = src("HeadingSource.kt"); assertTrue(hs.contains("TYPE_ROTATION_VECTOR") && hs.contains("TYPE_MAGNETIC_FIELD") && hs.contains("GeomagneticField")) }
    @Test fun tabShowHide() { val t = Dial.Tab(); assertTrue(t.update(true, 0)); assertTrue(t.update(false, 100)); assertTrue(t.update(false, 1099))
        assertTrue(t.update(true, 1050)); assertTrue(t.update(false, 1100)); assertTrue(t.update(false, 2099)); assertFalse(t.update(false, 2100)) }
    @Test fun tabDigits() { assertEquals(16, Dial.tabSp(7)); assertEquals(15, Dial.tabSp(17)); assertEquals(13, Dial.tabSp(103)); assertEquals("+7", Dial.tabText(42.0, 35)) }
    @Test fun motion() { val s = Dial.step(350.0, 10.0, 16.0); assertTrue(s > 350.0 || s < 10.0)   // shortest arc via N
        assertTrue(Nav3d.delta(0.0, Dial.step(0.0, 179.0, 100.0)) <= 18.0 + 1e-9) }   // ≤ 180°/s
    @Test fun pointerColours() { assertEquals(Dial.NIGHT_FILL, Dial.pointer("night-ops").first); assertNotEquals(Dial.YOU, Dial.pointer("night-ops").first)
        assertEquals(Dial.KEYLINE, Dial.pointer("da-vinci").second); assertNull(Dial.pointer("dark").second)
        assertTrue(ThemeCheck.cr("#366984", "#0D0904") >= 3.3) }
    @Test fun screenshotModeHidesHeading() { val d = src("SpeedDial.kt"); assertTrue(d.contains("if (!hShot && h != null) rotate(")); assertTrue(d.contains("val hShot = shot && !HeadingLadder.force")); assertTrue(d.contains("if (shot || avgMph == null) \" \""))
        assertTrue(d.contains("Dial.readout(shown, hShot)")) }   // 0.6.70: placeholder in screenshot mode unless Force sample heading
    @Test fun replacesOldCard() { assertFalse(src("NavGuide.kt").contains("fun SpeedCluster(")); assertTrue(src("MainActivity.kt").contains("SpeedDialCluster(")) }
    @Test fun signLockedToDialAxis() { val d = src("SpeedDial.kt"); assertTrue(d.contains("Column(Modifier.width(Dial.DIAM_DP.dp).keepOut(\"speed\"), horizontalAlignment = Alignment.CenterHorizontally)")) }
    @Test fun stopHold() { val a = Nav3d.Auto(); repeat(5) { a.tick(30.0, false) }; repeat(120) { assertTrue(a.tick(0.0, false)) }
        a.toggle(); assertFalse(a.tick(30.0, false))   // only the toggle leaves 3D
        val b = Nav3d.Bearing(); b.update(90.0, 30.0, 1.0); assertEquals(90.0, b.update(270.0, 0.0, 1.0)!!, 0.0)   // last valid course held
        val m = src("MainActivity.kt"); assertTrue(m.contains("val cam3d = if (view3d && navActive && !FxPower.kill) (fix?.at ?: last3d[0])")) }
}
