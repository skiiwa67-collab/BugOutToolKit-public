package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.89 Da Vinci gate 0.6.88 #1-#4, #13: landscape v1.1 wired for real (start panel, side sheets, end-side button column). */
class V0689LandTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()

    @Test fun buttonColumnSplitsIntoMore() {
        assertEquals(listOf("Layers", "Search"), MapButtons.ITEMS)   // 0.6.97 (6f §3): Mesh withdrawn
        assertEquals(MapButtons.ITEMS to emptyList<String>(), MapButtons.split(500f))
        assertEquals(MapButtons.ITEMS to emptyList<String>(), MapButtons.split(2 * 56f))
        assertEquals(emptyList<String>() to listOf("Layers", "Search"), MapButtons.split(1 * 56f))
        assertEquals(emptyList<String>() to MapButtons.ITEMS, MapButtons.split(10f))   // More alone still shows
        assertEquals(0, MapButtons.fit(-5f)); assertEquals(3, MapButtons.fit(170f))
    }
    @Test fun columnFitsAllThreeOnMotoGLandscape() {
        val avail = MapButtons.availDp(412f, 80f); assertTrue("avail $avail", MapButtons.split(avail).second.isEmpty())
        assertTrue(MapButtons.split(MapButtons.availDp(914f, 80f)).second.isEmpty())
    }
    @Test fun columnWiredInBrowseAndNavBothOrientations() {
        val m = src("MainActivity.kt"); assertTrue(m.contains("MapButtonColumn(view3d,"))
        assertFalse(m.contains("Text(\"⌕ Search\""))   // moved from the chip row into the column
        assertFalse(m.contains("Text(\"⧉ Mesh\""))
        val i = m.indexOf("if (noBar95) BlockIn { RightStack95("); val pre = m.substring(i - 400, i)   // 0.6.95: nav/drill use the right stack; browse keeps MapButtonColumn (else branch)
        assertTrue(pre, pre.contains("if (screen == Screen.MAP && !showArt)"))   // no navActive / orientation gate
        val l = src("Land.kt"); assertTrue(l.contains("View3dToggle(is3d, bearingDeg, on3d")); assertTrue(l.contains("testTag(if (item == \"Layers\") \"layers:btn\""))
        assertTrue(l.contains("DropdownMenu(open"))
    }
    @Test fun startPanelSurfaceAndSheetBodyCompact() {
        val m = src("MainActivity.kt"); assertTrue(m.contains("StartPanelSurface(l88,")); assertTrue(m.contains("compactDp = if (l88.on) l88.panelDp else null"))
        assertTrue(NavSpec.sheetBody(SheetStop.PEEK, null)); assertFalse(NavSpec.sheetBody(SheetStop.PEEK, 320f))
        assertTrue(NavSpec.sheetBody(SheetStop.HALF, 320f)); assertTrue(NavSpec.sheetBody(SheetStop.FULL, 320f))
        assertTrue(src("Land.kt").contains("testTag(\"land:surface\")"))
    }
    @Test fun mapPaddingKeepsYouInTheMapArea() {
        assertEquals(0f, Land.mapPadStart(false, true, true, 914f), 0f)
        assertEquals(Land.panelDp(914f), Land.mapPadStart(true, true, false, 914f), 0f)
        assertEquals(SideSheet.widthDp(914f), Land.mapPadStart(true, false, true, 914f), 0f)
        assertTrue(Land.NAV_PAD_TOP_DP >= 56f + 24f)   // below the status bar + top bar
        val v = src("MapView.kt"); assertTrue(v.contains("paddingTo((padStartDp * d).toDouble()")); assertTrue(v.contains("CamPad119.horizontal(c.padStartDp, dn)")); assertEquals(914.0 * 2, CamPad119.horizontal(914f, 2.0)[0], 0.0)   // vc119
    }
    @Test fun sideSheetsForLayersSearchMeshHazmatAltRoutes() {
        assertEquals(400f, SideSheet.widthDp(914f), 0f); assertEquals(280f, SideSheet.widthDp(500f), 0f); assertTrue(SideSheet.twoColumns(400f))
        val w = src("Wire86.kt"); assertTrue(w.contains("if (compactHeight()) SideFull(onClose, bg"))
        assertTrue(w.contains("side = c,")); assertTrue(w.contains("HazmatSheet(t.on, st, Hazmat.caveats(st, t, false), {}, { Wire86.open = null }, sideOrBottom(c, 0.dp))"))
        assertTrue(w.contains("sideOrBottom(c, 0.dp).onGloballyPositioned"))   // alt-routes card
        val m = src("MainActivity.kt"); assertTrue(m.contains("sideOrBottom(l88.on, NavBar.HEIGHT)")); assertTrue(m.contains("side = compactHeight()"))
        assertTrue(src("LayersSheet.kt").contains("if (side) modifier.heightIn(max = fullDp.dp)"))
    }
    @Test fun previewAndHazmatScrollSoStartAndDoneAreReachable() {
        assertTrue(src("HazmatUi.kt").contains(".verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp).testTag(\"hazmat:sheet\")"))
        assertTrue(src("MainActivity.kt").contains("SnapRows(Modifier.weight(1f, fill = false).testTag(\"nav:previewRows\"))"))   // 0.6.89 #7: rows scroll, Start pinned
        assertTrue(src("AltRoutes.kt").contains("AltRoutes.Box(startDp * dens, top135, w, h - AltLbl135.bottomDp(bottomDp, AltCam134.sheetDp) * dens)"))
    }
    @Test fun protectedClusterUntouched() { assertFalse(src("Land.kt").contains("SpeedDialCluster(")) }
}
