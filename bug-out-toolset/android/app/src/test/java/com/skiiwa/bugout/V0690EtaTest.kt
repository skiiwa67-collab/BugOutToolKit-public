package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #6: an ETA is on screen for every nav state (PEEK slim bar, HALF/FULL sheet header, map sheet open → chip), both orientations, any font scale. */
class V0690EtaTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    @Test fun everyStateHasAnEtaSurface() {
        assertEquals(NavChrome.EtaSurface.SLIM_BAR, NavChrome.etaSurface(false, SheetStop.PEEK))
        assertEquals(NavChrome.EtaSurface.SHEET, NavChrome.etaSurface(false, SheetStop.HALF)); assertEquals(NavChrome.EtaSurface.SHEET, NavChrome.etaSurface(false, SheetStop.FULL))
        SheetStop.values().forEach { assertEquals(NavChrome.EtaSurface.CHIP, NavChrome.etaSurface(true, it)) } }
    @Test fun sheetEtaNotReplacedByBusyOrStatus() { val g = src("NavGuide.kt")
        assertFalse(g.contains("when { busy -> Text(")); assertTrue(g.contains("if (r != null && RoadOnly.isRoad(r)) Text(androidx.compose.ui.text.buildAnnotatedString"))   // 0.6.95: ETA in the route-panel header
        assertTrue(g.contains("maxLines = 2, modifier = Modifier.testTag(\"nav:eta\")")) }
    @Test fun chipWired() { val m = src("MainActivity.kt"); assertTrue(m.contains("NavEtaOverlay(navActive && sheet != MapSheet.NONE"))
        val c = src("NavChrome.kt"); assertTrue(c.contains("testTag(\"nav:eta-chip\")")); assertTrue(c.contains("EtaRow96(r, p, nowMs, 16f")); assertTrue(src("ModeUi96.kt").contains("maxLines = 2")) }
    @Test fun slimBarKeepsEtaInBothOrientations() { val m = src("MainActivity.kt")
        assertTrue(m.contains("sheet == MapSheet.NONE && navStop == SheetStop.PEEK) { val r86")); assertTrue(m.contains("Wire86.eta(min86)")) }
}
