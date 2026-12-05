package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc123 (4/4) Saxon S-1 (gate 5cdddc16): "Hazmat: on/off" 48dp toggle in the guidance route sheet; OFF asks once (v1-d); a flip re-routes once. */
class V123HazmatToggleTest {
    private fun src(n: String) = File(listOf("src/main/java/com/skiiwa/bugout", "app/src/main/java/com/skiiwa/bugout").first { File(it).exists() }, n).readText()

    @Test fun labelAndTarget() { assertEquals("Hazmat: on", Hz123.label(true)); assertEquals("Hazmat: off", Hz123.label(false)); assertTrue(Hz123.TAP_DP >= 48f); assertTrue(Hz123.SP >= 16) }
    @Test fun offAsksOnceOnNeverAsks() { assertTrue(Hz123.confirms(true)); assertFalse(Hz123.confirms(false))
        val h = src("Hazmat123.kt"); assertTrue(h.contains("F2Confirm121Dialog(F2.Tag.HAZMAT, { ask = false }) { ask = false; onFlip() }"))   // the v1-d confirm, Cancel = no change
        assertEquals("Hazmat limits may apply.", F2.Tag.HAZMAT.body); assertEquals("Cancel", F2.CANCEL) }
    @Test fun shownInGuidanceOnSemiTripsOnly() { assertTrue(Hz123.shown(true, TravelMode.SEMI, true)); assertFalse(Hz123.shown(false, TravelMode.SEMI, true))
        assertFalse(Hz123.shown(true, TravelMode.ENGINE, true)); assertFalse(Hz123.shown(true, TravelMode.SEMI, false)) }
    @Test fun wiredInTheRouteSheetAndReroutesOnce() { val m = src("MainActivity.kt"); val g = src("NavGuide.kt")
        assertTrue(m.contains("hazmat = if (Hz123.shown(navActive, navMode, hzLive != null)) ({ HazmatToggle123(hzOn) { toggleHazmat() } }) else null"))
        assertTrue(g.contains("hazmat?.invoke() }   // vc123 (4/4) S-1"))
        assertTrue(m.contains("LaunchedEffect(navKey, pinD, engine, navMode, usedEx, navRetry, bridgeEx, hzOn, pinHold, pinViaAt)"))   // hzOn keys the one reroute
        assertTrue(m.contains("delay(hzDeb.waitMs(System.currentTimeMillis()))"))   // H13: rapid flips -> one reroute
        assertFalse(src("Hazmat123.kt").contains("navGood"))   // never switches the route itself
        val d = Hazmat.Debounce(); d.mark(0L); assertTrue(d.waitMs(0L) > 0L) }
}
