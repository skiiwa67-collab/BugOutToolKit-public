package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc124 Saxon PF-1: no GPS fix -> the Within-25 filter label reads "needs location". */
class V124PlacesFixTest {
    @Test fun pf1NeedsLocationWithoutFix() { val m = Us.metric; try { Us.metric = false
        val w = "Within " + Places123.whole(Places123.WITHIN_M)
        assertEquals(w, Pf124.withinLabel(true)); assertEquals("$w · needs location", Pf124.withinLabel(false))
        val s = File("src/main/java/com/skiiwa/bugout/PlacesList123.kt").readText()
        assertTrue(s.contains("Text(Pf124.withinLabel(hasFix)")); assertTrue(s.contains("FilterChip123(prefs.filter, items, f, me != null)")) } finally { Us.metric = m } }
}
