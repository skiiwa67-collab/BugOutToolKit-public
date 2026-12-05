package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.86 Da Vinci batch-1 fixes: mesh/search chip rows, search rows, dev GPS panel, heading in the P0 speed pill. */
class V0686Batch1Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun headingText() {
        assertEquals("W 273°", Heading86.text(273.0)); assertEquals("N 000°", Heading86.text(360.0)); assertEquals("N 004°", Heading86.text(4.2))
        assertEquals("NE 045°", Heading86.text(45.0)); assertEquals("N 350°", Heading86.text(-10.0)); assertEquals(Heading86.NONE, Heading86.text(null)); assertEquals("--- ---°", Heading86.text(Double.NaN)) }
    @Test fun chipRowsAreSingleLineLazy() { val w = src("Wire86.kt")
        assertTrue(w.contains("LazyRow(")); assertTrue(w.contains("softWrap = false")); assertFalse(w.contains("chips(ds).take(4)")); assertTrue(w.contains("Brush.horizontalGradient")) }
    @Test fun searchRows() { val w = src("Wire86.kt")
        assertTrue(SearchScreen.sections("", parked = true, historyOn = true).first() == SearchScreen.Sec.PARKED)
        assertTrue(w.contains("testTag(\"search:parked\")")); assertTrue(w.contains("DemoData.LISTS"));   /* 0.6.89 #9: samples moved to debug DemoData */ assertTrue(src("SearchScreen.kt").contains("RouteButton(onClick = onRoute)")) }
    @Test fun devGpsPanel() { val w = src("Wire86.kt")
        assertFalse(w.contains("Mapping:")); assertTrue(w.contains("dev:interval")); assertTrue(w.contains("PowerBar(\"Saver (0)\", 0f,"))
        assertTrue(w.contains("Modifier.size(48.dp)")); assertTrue(w.contains("OutlinedButton(onClick = {")); assertTrue(src("DevGpsScale.kt").contains("if (frac > 0f)")) }
    @Test fun headingInsidePill() { assertTrue(src("NavBaseline.kt").contains("heading: String? = null")); assertTrue(src("MainActivity.kt").contains("SpeedDialCluster(navMph")); assertFalse(src("MainActivity.kt").contains("SpeedPill(navMph"))   /* 0.6.85 dial restored */ }
}
