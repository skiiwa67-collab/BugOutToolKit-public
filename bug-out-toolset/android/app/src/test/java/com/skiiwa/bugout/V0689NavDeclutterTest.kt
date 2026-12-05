package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.89 #10: real-nav shots exposed collisions the mock hid: GPS age chip under the cluster, caveat shown twice, Routes legend under the button column. */
class V0689NavDeclutterTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun gpsChipLiftsAboveCluster() { val s = androidx.compose.ui.geometry.Rect(0f, 1000f, 400f, 1400f)
        assertEquals(0, GpsAgeChip.lift(androidx.compose.ui.geometry.Rect(0f, 900f, 300f, 980f), s, 8f))
        assertEquals(0, GpsAgeChip.lift(androidx.compose.ui.geometry.Rect(500f, 1100f, 700f, 1180f), s, 8f))
        assertEquals(188, GpsAgeChip.lift(androidx.compose.ui.geometry.Rect(10f, 1100f, 300f, 1180f), s, 8f))
        assertTrue(src("GpsUi.kt").contains("KeepOut.rects[n]") && src("GpsUi.kt").contains("k(\"speed\")")) }   // 0.6.91 #1b: same speed keep-out via k()
    @Test fun caveatOnceWhileNavigating() { val m = src("MainActivity.kt"); assertTrue(m.contains("TruckModeChips(truck, if (CaveatOnce.inChips(navActive)) navCaveat()?.takeIf { Toast124.conflict(it) } else null,"))
        assertTrue(m.contains("truckWarn = null, truckWarnTiny = null, postedCar = false /* vc124")) }
    @Test fun noNavOnlyRoutesLegend() { val m = src("MapView.kt"); assertFalse(m.contains("legOpen")); assertFalse(m.contains("Routes ▸")) }   // vc113 item 1: no map legend
}
