package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #8: the route panel (nav sheet HALF/FULL) closes with X, swipe down or Back, sits above the other map overlays, and lists hazmat/alternates. */
class V0690RoutePanelTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    @Test fun closeXAndBackReachPeek() {
        assertEquals(SheetStop.PEEK, NavSpec.close(SheetStop.HALF)); assertEquals(SheetStop.PEEK, NavSpec.close(SheetStop.FULL))
        assertEquals(SheetStop.PEEK, NavSpec.back(SheetStop.HALF)); assertEquals(SheetStop.HALF, NavSpec.back(SheetStop.FULL)); assertNull(NavSpec.back(SheetStop.PEEK))
    }
    @Test fun panelInfoIsRealOnly() {
        assertEquals(emptyList<String>(), NavSpec.panelInfo(null, 0))
        assertEquals(listOf(Hazmat.LINE_VERIFIED), NavSpec.panelInfo(Hazmat.cardLine(Hazmat.State.VERIFIED), 0))
        assertTrue(NavSpec.panelInfo(null, 2).single().contains("2"))
    }
    @Test fun wiredCloseAndOnTop() {
        val g = src("NavGuide.kt"); val m = src("MainActivity.kt")
        assertTrue(g.contains("testTag(\"nav:route-close\")") && g.contains("onStop(NavSpec.close(stop))"))
        assertTrue(g.contains("BackHandler(enabled = NavSpec.back(stop) != null)"))   // Back
        assertTrue(g.contains("rememberDraggableState"))                              // swipe down
        assertTrue(m.contains("zIndex(if (navActive && navStop != SheetStop.PEEK) 5f else 0f)"))
        assertTrue(m.contains("info = NavSpec.panelInfo(Hazmat.cardLine(hzState), altRoutes.size)"))
    }
}
