package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V0684Test {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun browseTapFlips() { assertTrue(Browse3d.tap(false)); assertFalse(Browse3d.tap(true)) }
    @Test fun browseStillNeverResets() { var s = Browse3d.tap(false); repeat(120) { s = Browse3d.tick(s, 0.0) }; assertTrue(s); repeat(60) { s = Browse3d.tick(s, 40.0) }; assertTrue(s)
        var f = false; repeat(60) { f = Browse3d.tick(f, 40.0) }; assertFalse(f) }
    @Test fun browseTilt() { assertEquals(Nav3d.pitch(15.0), Browse3d.pitch(true, 15.0), 1e-9); assertEquals(0.0, Browse3d.pitch(false, 15.0), 1e-9)
        assertEquals(42.0, Browse3d.bearing(true, 42.0, null), 1e-9); assertEquals(90.0, Browse3d.bearing(true, 42.0, 90.0), 1e-9); assertEquals(0.0, Browse3d.bearing(false, 42.0, 90.0), 1e-9) }
    @Test fun spoken() { assertEquals("Switch to 3D view", Browse3d.cd(false)); assertEquals("Switch to 2D view", Browse3d.cd(true)) }
    @Test fun placement() { val m = src("MainActivity.kt")
        assertTrue(m.contains("padding(top = tgTop + Browse3d.GAP_DP.dp)"))   // 0.6.89: same spot, now the MapButtonColumn top; assertTrue(m.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.End)).padding(end = Browse3d.END_DP.dp)"))
        assertFalse(m.contains("MapControls(")); assertFalse(src("MapRail119.kt").contains("onToggle3d"))   // vc119: the MapControls call (onToggle3d = null) became NavRail119, which has no 3D toggle either
        assertTrue(src("MapView.kt").contains("isCompassEnabled = false"))
        assertTrue(src("NavGuide.kt").contains("sizeIn(minWidth = Nav3d.TOGGLE_HIT_DP.dp, minHeight = Nav3d.TOGGLE_HIT_DP.dp)")); assertEquals(64, Nav3d.TOGGLE_HIT_DP) }
}

class V0684StickyTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun speedNeverFlips() { var s = false; for (mph in listOf(0.0, 15.0, 30.0, 70.0, 70.0, 70.0, 70.0, 70.0, 70.0, 70.0, 70.0)) { s = Browse3d.tick(s, mph) }; assertFalse(s)
        var t = true; repeat(30) { t = Browse3d.tick(t, 0.0) }; assertTrue(t); assertFalse(Browse3d.tick(false, null)) }
    @Test fun autoOnNotCalled() { val m = src("MainActivity.kt")
        assertFalse(m.contains("view3d = auto3d.tick(")); assertFalse(m.contains("auto3d.toggle()")); assertFalse(m.contains("navBearing = null; view3d = false"))
        assertTrue(m.contains("putBoolean(Browse3d.PREF, v)")); assertTrue(m.contains("getBoolean(Browse3d.PREF, false)")); assertEquals("view3d", Browse3d.PREF) }
}

class V0684SignTest {
    @Test fun width() { assertEquals(41.1f, Dial.signW(411f), 0.01f); assertEquals(34f, Dial.signW(300f), 0f); assertEquals(45f, Dial.signW(800f), 0f)   /* 0.6.86 half-size sign */
        assertEquals(49.32f, Dial.signH(Dial.signW(411f)), 0.01f); assertTrue(Dial.SIGN_H >= Dial.signH(45f).toInt()) }
    @Test fun numberSteps() { assertEquals(22, Dial.SIGN_NUM_SP); assertEquals(9, Dial.SIGN_CAP_SP)
        for (w in listOf(48f, 57.5f, 64f)) for (fs in listOf(1f, 1.3f, 1.5f, 2f)) { val n = Dial.signNumSp(w, fs, 2); assertTrue(n <= 22); assertTrue(n * fs * 0.62f * 2 <= w - 14f || n == 6)
            assertTrue(Dial.signCapSp(w, fs) <= 9) }
        assertEquals(22, Dial.signNumSp(64f, 1f, 2)); assertEquals(9, Dial.signCapSp(64f, 1f)) }
    @Test fun clearOfTab() { val signRight = (Dial.DIAM_DP + Dial.SIGN_W_MAX) / 2f; assertTrue(Dial.TAB2D_X_DP - signRight >= 12f); assertTrue(Dial.TAB3D_X_DP - signRight >= 12f)
        assertEquals(52, Dial.TAB_W); assertEquals(48, Dial.TAB_H); assertEquals(124, Dial.TAB2D_X_DP) }   // tab geometry unchanged
    @Test fun gapAtLeast12() { assertTrue(Dial.GAP_DP >= 12 && Dial.GAP_3D_DP >= 12) }
}
