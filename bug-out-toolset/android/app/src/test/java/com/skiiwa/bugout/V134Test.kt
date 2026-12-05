package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V134Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    // item 1
    @Test fun defaultTiltIsSteep() { assertEquals(30.0, SpeedCam127.pitch(0.0), 1e-9); assertTrue(SpeedCam127.pitch(90.0) <= 60.0) }

    // item 2
    @Test fun altPadsClearBannerSheetAndControls() { val p = AltCam134.pads(100f, 300f, 400f, 900f)
        assertEquals(124f, p.t, 0f); assertEquals(324f, p.b, 0f); assertEquals(24f, p.l, 0f); assertEquals(88f, p.r, 0f) }
    @Test fun altPadsHalveWhenUnder120dpLeft() { val p = AltCam134.pads(300f, 400f, 400f, 800f); assertEquals(162f, p.t, 0f); assertEquals(212f, p.b, 0f) }
    @Test fun altZoomClamped() { assertEquals(17.0, AltCam134.zoom(19.0, null), 0.0); assertEquals(4.0, AltCam134.zoom(2.0, 16.0), 0.0); assertEquals(15.0, AltCam134.zoom(16.5, 15.0), 0.0); assertEquals(12.0, AltCam134.zoom(12.0, 16.0), 0.0) }
    @Test fun altFitsThatRouteOnlyFlatNorthUp() { val m = s("MapView.kt"); assertFalse(m.contains("MapPad.fit(p + a.path"))
        assertTrue(m.contains("AltFit134.fit(m, ctx, a.path")); assertEquals(0.0, AltCam134.FIT_PITCH, 0.0); assertEquals(0.0, AltCam134.FIT_BEARING, 0.0); assertEquals(450, AltCam134.EASE_MS)
        assertTrue(m.contains("AltCam134.sheetKey()")); assertTrue(s("AltRoutes120.kt").contains("AltCam134.sheetDp = it.height"))
        assertFalse("AR-3 read-only", s("Vc134.kt").contains("GpsHub.")) }

    // item 3
    @Test fun resumeOnlyForSameStoredTrip() { assertTrue(Resume134.isResume("ab", "ab")); assertFalse(Resume134.isResume(null, "ab")); assertFalse(Resume134.isResume("ab", "cd"))
        assertNotEquals("32.7,-97.1", Resume134.hash("32.7,-97.1")) }
    @Test fun resumeWiredAndSkipsTheFit() { val m = s("MainActivity.kt"); assertTrue(m.contains("if (!Resume134.begin(ctx, PinReach.key(plans.pin))) Start122.tripStarted()"))
        assertTrue(m.contains("Resume134.pending = false; roseRecenter()")); assertTrue(s("MapView.kt").contains("Resume134.skipFit = false")) }

    // item 4
    @Test fun noOpaqueSkyBandOverTheMap() { assertFalse(Sky134.DRAW_BAND); assertTrue(s("MainActivity.kt").contains("if (Sky134.DRAW_BAND && cam3d != null)")) }

    // item 5
    @Test fun debugTagNotOnTheMap() { val m = s("MainActivity.kt")
        assertFalse(m.contains("if (noBar95 && !drillMode) DemoData.Marker")); assertFalse(m.contains("DemoData.Marker(!drillMode"))
        assertTrue(m.contains("ImageryCredit133(Sat127.on, Sat127.src(fix?.at)); DemoData.Marker(Wire86.sample || Fakes.on()) }")) }

    // item 6
    @Test fun statusLineNeverPerWord() { assertEquals("On · looking for phones · 1 peer", Mesh134.stateLine(true, true, 1)); assertEquals("Off · 0 peers", Mesh134.stateLine(false, false, 0))
        assertEquals(2, Mesh134.STATE_MAX_LINES); assertTrue(Mesh134.TEXT_MIN_DP >= 160); assertNotEquals(Mesh134.stateIcon(true), Mesh134.stateIcon(false))
        assertTrue(s("RadioDiagUi.kt").contains("MeshStatus134(tick)")) }
    @Test fun offlineRows() { assertEquals("not heard yet", Mesh134.heard(0, 1000)); assertEquals("heard 3 min ago", Mesh134.heard(1_000, 1_000 + 180_000))
        assertEquals("Bluetooth device, Chris's Razr, not heard yet", Mesh134.talk("Chris's Razr", 0, 5)); assertEquals(64, Mesh134.ROW_MIN_DP)
        val p = s("Presence127.kt"); assertTrue(p.contains("OfflineRow134(n, name(n), now)")); assertFalse(p.contains("Presence127.kindTag(n), color")); assertTrue(p.contains("Mesh134.OFFLINE_HELP")) }
    @Test fun fabsHideWhileAnySheetOpenAndBackRestores() { assertFalse(Mesh134.fabsShown(true)); assertTrue(Mesh134.fabsShown(false)); assertEquals(150, Mesh134.FAB_FADE_MS)
        val m = s("MeshMapScreen.kt"); assertTrue(m.contains("Mesh134.fabsShown(sheetOpen || Mesh134.offlineOpen || selNode != null)")); assertTrue(m.contains("Mesh134.offlineOpen -> Mesh134.offlineOpen = false")) }
    @Test fun radioPickerCellularDisabledNeverBlocked() { val c = Mesh134.Mode.CELL; assertFalse(c.enabled); assertEquals("Not available yet", c.helper)
        assertEquals(listOf("Auto", "Bluetooth", "Wi-Fi", "Cellular relay"), Mesh134.Mode.entries.map { it.label }); assertEquals(Mesh134.Mode.AUTO, Mesh134.parse("CELL")); assertEquals(Mesh134.Mode.AUTO, Mesh134.parse(null))
        assertFalse(s("Mesh134.kt").contains("locked", ignoreCase = false) && s("Mesh134.kt").contains("\"blocked")); assertTrue(s("MeshSettings128.kt").contains("RadioPicker134()")) }
    @Test fun checklistSteps() { val st = Mesh134.steps(listOf("Open it", "  sub", "Tap send"), 1); assertEquals(2, st.size); assertTrue(st[0].done); assertTrue(st[1].current); assertEquals(2, st[1].n)
        assertTrue(s("MeshMapScreen.kt").contains("Checklist134(SendHelp.send(hk))")) }

    // item 7
    @Test fun satStreamingToggle() { assertEquals("Allow online satellite streaming", SatData134.LABEL); assertEquals("Off saves data. Satellite uses saved tiles when offline.", SatData134.HELPER)
        assertTrue(SatData134.stream)   // default On
        assertEquals(SatData134.Use.ONLINE, SatData134.use(true, false)); assertEquals(SatData134.Use.PACK, SatData134.use(false, true)); assertEquals(SatData134.Use.BASE, SatData134.use(false, false))
        assertTrue(SatData134.isPackName("ntx-sat-z16.pmtiles")); assertFalse(SatData134.isPackName("dfw.pmtiles"))
        assertTrue(s("AltRoutes120.kt").contains("MapData134()")); assertTrue(s("MapView.kt").contains("SatData134.use(SatData134.stream")) }
}
