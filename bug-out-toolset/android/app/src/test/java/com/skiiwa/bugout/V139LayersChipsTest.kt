package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc139 item 10: Map details v1-b split chips (Da Vinci 1f8cf2e6, Saxon 23aeb9a0). */
class V139LayersChipsTest {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun unavailableSaysComingSoon() { assertEquals("Coming soon", LayersSheet.NOT_YET); assertEquals("Coming soon", LayersSheet.stateLine(LayersSheet.TILES.first { it.id == "ev" }, false)) }
    @Test fun moreOnlyWeatherTrafficMesh() { assertEquals(setOf("weather", "traffic", "mesh"), MapDetails139.MORE.keys); assertNull(MapDetails139.more("bld3d")); assertEquals(48, MapDetails139.MORE_DP)
        assertTrue(s("MapDetails131.kt").contains("layers:chip:\${t.id}:more")); assertTrue(s("MapDetails131.kt").contains("layers:chip:\${t.id}:body")) }
    @Test fun cb1TalkBackLayerOnly() { assertEquals("Traffic, on, layer on/off only", MapDetails139.bodySays("Traffic", true, false)); assertFalse(s("MapDetails131.kt").contains("Layer only")) }
    @Test fun cb2StaleNeutralClock() { assertEquals(0xFF999999, MapDetails139.staleColor(0xFF999999)); assertTrue(MapDetails139.bodySays("Weather", false, true).contains("old data"))
        assertFalse(Regex("stale[^\\n]*AMBER").containsMatchIn(s("MapDetails131.kt"))) }
    @Test fun bld3dOnlyWhenOnlinePitchedZ14() { assertTrue(MapDetails139.bld3dOn(true, 14.0, 30.0)); assertFalse(MapDetails139.bld3dOn(true, 13.9, 30.0))
        assertFalse(MapDetails139.bld3dOn(true, 15.0, 0.0)); assertFalse(MapDetails139.bld3dOn(false, 16.0, 45.0)) }
    @Test fun allOfTheseTruthful() { val on = LayersSheet.TILES.filter(LayersSheet::live).associate { it.id to true }; assertEquals(MapDetails131.Tri.ON, MapDetails131.master(on))
        assertEquals(MapDetails131.Tri.SOME, MapDetails131.master(mapOf("traffic" to true))) }
    @Test fun detailRoutes() { val m = s("MainActivity.kt"); assertTrue(m.contains("HourlySheet139(")); assertTrue(m.contains("TrafficRouteSheet139(")); MapDetails139.openPeers()
        assertEquals(Area.Mesh.route, SettingsNav.next); assertTrue(MapDetails139.focusPeers); SettingsNav.next = null; MapDetails139.focusPeers = false }
    @Test fun trafficOnRouteFilters() { val p = listOf(LatLon(32.0, -97.0), LatLon(32.1, -97.0)); val near = Hazard("Crash", LatLon(32.003, -97.0), 1.0); val far = Hazard("Far", LatLon(33.0, -97.0), 1.0)
        assertEquals(listOf(near), MapDetails139.onRoute(listOf(near, far), p)); assertTrue(MapDetails139.onRoute(listOf(near), null).isEmpty()) }
    @Test fun hourlyNextSkipsPast() { val w = WxNow(70, "Sunny", "☀"); val ps = listOf((0L until 10L) to w, (10L until 20L) to w, (20L until 30L) to w); assertEquals(2, Hourly139.next(ps, 15L).size) }
}
