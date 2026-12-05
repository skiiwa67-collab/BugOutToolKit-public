package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686AltRoutesTest {
    private val main = AltRoutes.Option("m", 30.0, 40.0, tolls = true)
    @Test fun version() { val g = java.io.File("build.gradle.kts").readText(); assertTrue(g.contains("versionCode = 143") && g.contains("versionName = \"0.6.97\"")) }
    @Test fun etaText() { assertEquals("Similar ETA", AltRoutes.eta(31.5, 30.0)); assertEquals("4 min slower", AltRoutes.eta(34.0, 30.0)); assertEquals("3 min faster", AltRoutes.eta(27.0, 30.0)) }
    @Test fun maxTwoAndDiff() { val p = AltRoutes.plan(main, listOf(AltRoutes.Option("a", 34.0, 42.0), AltRoutes.Option("b", 31.0, 38.0), AltRoutes.Option("c", 40.0, 50.0)), false)
        assertEquals(3, p.size); assertEquals("b", p[0].opt.id); assertEquals("No tolls", p[0].line2) }   // 0.6.87 v1.2: 3 alternates, ETA order
    @Test fun hazmatHiddenOrFlagged() {
        val tun = AltRoutes.Option("t", 25.0, 35.0, hazmat = AltRoutes.Why.TUNNEL)
        val p = AltRoutes.plan(main, listOf(tun, AltRoutes.Option("s", 36.0, 45.0)), true)
        assertEquals(AltRoutes.Show.FLAGGED, p[0].show); assertEquals("◆ Hazmat restricted", p[0].line1); assertEquals("Tunnel", p[0].line2)
        val p2 = AltRoutes.plan(main, listOf(tun, AltRoutes.Option("f", 27.0, 36.0)), true); assertTrue(p2.none { it.opt.id == "t" })
        assertEquals(AltRoutes.Show.CHOOSABLE, AltRoutes.plan(main, listOf(tun), false)[0].show) }
    @Test fun truckFlag() { val p = AltRoutes.plan(main, listOf(AltRoutes.Option("h", 20.0, 30.0, truckBreak = AltRoutes.Why.HEIGHT)), false)
        assertEquals("◆ Truck restricted", p[0].line1) }
    @Test fun pickSwapsAndFlaggedNoPick() { val a = AltRoutes.Option("a", 34.0, 42.0)
        val alt = AltRoutes.plan(main, listOf(a), false)[0]; val (m, rest) = AltRoutes.pick(main, listOf(a), alt)
        assertEquals("a", m.id); assertEquals(listOf("m"), rest.map { it.id })
        val f = AltRoutes.Alt(a, AltRoutes.Show.FLAGGED, "", ""); assertEquals("m", AltRoutes.pick(main, listOf(a), f).first.id) }
    @Test fun neverSafeNeverRed() { val s = java.io.File("src/main/java/com/skiiwa/bugout/AltRoutes.kt").readText()
        assertFalse(s.contains("\"Safe", true) || s.contains("safe route", true)); assertFalse(s.contains("Color.Red")); assertTrue(AltRoutes.TEXT_SP >= 16) }
    @Test fun drawRules() { assertFalse(AltRoutes.drawAlts(false, false, false, false)); assertTrue(AltRoutes.drawAlts(false, true, false, false)); assertFalse(AltRoutes.drawAlts(true, true, true, true))
        assertEquals("Fastest", AltRoutes.mainTag(main, listOf(AltRoutes.Option("a", 34.0, 1.0)), true)); assertNull(AltRoutes.mainTag(main, emptyList(), false)) }
}
