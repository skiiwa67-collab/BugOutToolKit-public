package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686NavBaselineTest {
    @Test fun pillSpec() { assertEquals(56, NavBaseline.PILL_DP); assertEquals(40, NavBaseline.SIGN_DP); assertEquals(20, NavBaseline.SPEED_SP); assertTrue(NavBaseline.TAB_SP >= 16) }
    @Test fun overTab() { assertEquals("+5 over", NavBaseline.tab(70.2, 65)); assertNull(NavBaseline.tab(65.0, 65)); assertNull(NavBaseline.tab(null, 65)); assertFalse(NavBaseline.over(80.0, null)) }
    @Test fun reachTwoTapsMax() { NavBaseline.REACH.forEach { (k, s) -> assertTrue(k, s.taps <= 2) } }
    @Test fun safetyNeverHidden() { NavBaseline.REACH.values.filter { it.safety }.forEach { assertEquals(NavBaseline.Where.ALWAYS, it.where) } }
    @Test fun muteRestoredAndLayoutPerV12() { val r = NavBaseline.REACH
        assertEquals(NavBaseline.Where.BAR_SHEET, r["mute"]!!.where); assertEquals(NavBaseline.Where.RIGHT_STACK, r["layers"]!!.where)   // 0.6.97 N3: ◫ in RightStack95
        assertEquals(setOf("3d", "search", "mesh", "layers", "themes", "history"), r.filterValues { it.where == NavBaseline.Where.RIGHT_STACK }.keys) }
    @Test fun navUsesPillAndKeepsTruckCaveat() { val m = java.io.File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("SpeedDialCluster(navMph")); assertTrue(m.contains("truckWarn = null, truckWarnTiny = null, postedCar = false /* vc124")); assertTrue(m.contains("headSrc = dialSrc, noFix = noFix && l88.on)") /* 0.6.95 E2-1: portrait nav uses the GPS badge */) }
}
