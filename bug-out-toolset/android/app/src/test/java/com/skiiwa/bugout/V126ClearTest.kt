package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V126ClearTest {
    private fun w(ft: Double, label: String = "12′6″", km: Double = 9.0) = Clearance.Warn(label, ft, "Bridge", "osm", km, LatLon(39.0, -105.0))
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()

    @Test fun unpostedIsUnknownNotLow() {
        val (ft, lbl) = Clearance.osmHeight(null, "below_default")
        assertNull(ft); assertEquals("height not posted", lbl); assertFalse(lbl!!.contains("low"))
    }
    @Test fun onlyPostedBelowRigIsConflict() {
        assertTrue(Clear126.conflict(w(12.5), 13.5))
        assertFalse(Clear126.conflict(w(13.5), 13.5))        // equal is not below
        assertFalse(Clear126.conflict(w(13.6), 13.5))        // within old +3 in margin: no popup
        assertFalse(Clear126.conflict(w(0.0), 13.5))         // legacy 0 ft "not posted"
        assertFalse(Clear126.conflict(w(Double.NaN), 13.5))
        assertEquals(1, Clear126.conflicts(listOf(w(0.0), w(12.0), w(14.0)), 13.5).size)
    }
    @Test fun wordingNotDuplicated() {
        val t = Clear126.text(w(12.5), 9.6, Truck())
        assertTrue(t.startsWith("⚠ 12′6″ posted · rig "))   // vc126c L-2; assertFalse(t.lowercase().contains("low low")); assertFalse(t.contains("detour"))
        assertTrue(t.contains("rig " + TruckChip.height(Truck())))
    }
    @Test fun logLineHasTriggerFields() {
        val l = Clear126.logLine(w(12.5), 9.66, 13.5)
        for (k in listOf("id=", "src=osm", "clearanceFt=12.50", "truckFt=13.50", "aheadKm=9.66")) assertTrue(k, l.contains(k))
    }
    @Test fun briefPopupNoButtonsNoDetour() {
        assertTrue(Clear126.SHOW_MS in 2_000L..6_000L)
        val c = src("Clear126.kt"); assertFalse(c.contains("Button(")); assertFalse(c.contains("clickable")); assertFalse(c.contains("engine.route"))
        val m = src("MainActivity.kt")
        assertFalse(m.contains("LowBridgeBanner(")); assertFalse(m.contains("LowBridge.avoid(")); assertTrue(m.contains("Clear126.conflicts(clrWarn, truck.heightFt)"))
        assertTrue(m.contains("ClearancePopup126("))
    }
}
