package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.91 ETA gaps from the 0.6.90 check (B1 minutes disagreed: sheet "1 min" vs HUD "2 min"; B2 clock vs minutes; B3 clock not glanceable). */
class V0691EtaTest {
    private val r = RoadRoute(listOf(LatLon(10.0, 20.0), LatLon(10.0, 20.01)), 1.2, 1.5, emptyList(), "Valhalla", emptyList())
    private val noon = java.util.Calendar.getInstance().apply { set(2026, 9, 24, 12, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
    @Test fun oneMinutesRuleEverywhere() {
        for (m in listOf(0.2, 0.5, 1.49, 1.5, 2.6, 59.6, 61.0, 125.0)) {
            val f = Eta.fmt(m)
            assertEquals("bar $m", f, NavChrome.bar(m, 1.0, "x")[1])
            assertTrue("hud $m", HudDistance.text(1.0, m, null, noon)!!.contains(" · $f\n"))
        }
        assertEquals("1 min", Eta.fmt(0.2)); assertEquals("2 min", Eta.fmt(1.5)); assertEquals("1 h", Eta.fmt(59.6)); assertEquals("2 h 5 min", Eta.fmt(125.0))
    }
    @Test fun sheetAndHudAgreeOnSameRoute() {
        val sub = NavSpec.peekSub(r, null, noon); val hud = HudDistance.text(r.km, NavSpec.remaining(r, null).second, null, noon)!!
        assertTrue(sub, sub.startsWith("2 min · ")); assertTrue(hud, hud.contains(" · 2 min\n"))
        assertTrue(sub.endsWith("ETA 12:02 PM")); assertTrue(hud.endsWith("ETA 12:02 PM"))   // clock = now + the shown minutes
    }
    @Test fun clockAddsShownMinutes() {
        assertEquals("12:02 PM", NavSpec.clock(noon, 1.5)); assertEquals("12:01 PM", NavSpec.clock(noon, 0.2)); assertEquals("1:00 PM", NavSpec.clock(noon, 59.6))
        assertNotNull(Wire86.eta(10.0)); assertNull(Wire86.eta(null))
    }
    @Test fun existingSurfacesKept() {
        assertNull(HudDistance.text(null, null, null)); assertTrue(HudDistance.text(null, null, 5.0)!!.endsWith("(straight line)"))
        assertEquals(HudDistance.len(1.0), HudDistance.text(1.0, null, null))
        assertEquals(NavChrome.EtaSurface.CHIP, NavChrome.etaSurface(true, SheetStop.PEEK)); assertEquals(NavChrome.EtaSurface.SLIM_BAR, NavChrome.etaSurface(false, SheetStop.PEEK))
        assertEquals(NavChrome.EtaSurface.SHEET, NavChrome.etaSurface(false, SheetStop.FULL))
        assertTrue(NavChrome.etaChip(r, null, noon).startsWith("ETA 12:02 PM · 2 min"))
    }
}
