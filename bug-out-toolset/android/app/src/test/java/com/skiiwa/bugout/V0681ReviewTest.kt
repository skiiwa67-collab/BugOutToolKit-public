package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Helios + Skippy 0.6.81 review folds. */
class V0681ReviewTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    private val ok = FreightPack.RouteCheck(true, emptyList(), 0)
    @Test fun sampleRigNotChecked() { assertEquals(Clearance.Kind.NOT_CHECKED, Clearance.caveat(ok, confirmed = false).kind); assertEquals(Clearance.Kind.NONE, Clearance.caveat(ok, confirmed = true).kind) }
    @Test fun coverage() { assertTrue(FreightPack.covers(listOf(LatLon(32.78, -96.8), LatLon(29.76, -95.37)))); assertFalse(FreightPack.covers(listOf(LatLon(32.78, -96.8), LatLon(35.47, -97.52 + 0.0).copy(lat = 37.0))))
        assertTrue(src("FreightPack.kt").contains("|| !covers(path)) return RouteCheck(false")) }
    @Test fun nbiFailIsNotChecked() { assertTrue(src("MainActivity.kt").contains(".getOrElse { FreightPack.RouteCheck(false, emptyList(), 0) }")); assertEquals(Clearance.Kind.NOT_CHECKED, Clearance.caveat(FreightPack.RouteCheck(false, emptyList(), 0)).kind) }
    @Test fun radiusSurvivesUpdate() { assertEquals(25.0, OfflineArea.pickMiles(null, 25f), 0.0); assertEquals(40.0, OfflineArea.pickMiles(40f, 25f), 0.0); assertEquals(75.0, OfflineArea.pickMiles(null, null), 0.0) }
    @Test fun growOnlyOnWifi() { assertEquals(10.0, OfflineArea.effectiveMiles(75.0, 10.0, false), 0.0); assertEquals(75.0, OfflineArea.effectiveMiles(75.0, 10.0, true), 0.0); assertEquals(10.0, OfflineArea.effectiveMiles(75.0, null, false), 0.0); assertEquals(75.0, OfflineArea.effectiveMiles(75.0, null, true), 0.0)
        assertFalse(src("Offline.kt").contains("deleteOfflineRegion")) }
    @Test fun endWindow() { assertEquals(EndTap.Act.ARM, EndTap.tap(false, 0)); assertEquals(EndTap.Act.IGNORE, EndTap.tap(true, 120)); assertEquals(EndTap.Act.END, EndTap.tap(true, 300)); assertEquals(EndTap.Act.END, EndTap.tap(true, 3000)); assertEquals(EndTap.Act.END, EndTap.tap(true, 3500)); assertEquals(EndTap.Act.END, EndTap.tap(true, 5000)); assertEquals(EndTap.Act.ARM, EndTap.tap(true, 5001)) }
    @Test fun bridgeCardOff() { assertFalse(LowBridge.CARD_UI); assertTrue(LowBridge.keepWhenOff(true, ui = false)); assertFalse(LowBridge.keepWhenOff(true))
        assertEquals("⚠ Low bridge ahead · kept route", Clearance.caveat(ok, kept = true).short)
        assertFalse(src("MainActivity.kt").contains("LowBridgeCard(")) }
}

class V0682BannerTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    @Test fun bannerOnAndWording() { assertTrue(LowBridge.BANNER_UI); assertFalse(LowBridge.CARD_UI); assertFalse(LowBridge.keepWhenOff(true))
        val t = Truck(); assertTrue(LowBridge.bannerLine2(t, 4).endsWith("· detour +4 min")); assertTrue(LowBridge.bannerLine2(t, 4, full = false).endsWith("· detour"))
        assertTrue(LowBridge.bannerLine2(t, null, full = false).endsWith("No way around found")); assertEquals(0.25f, LowBridge.MAX_FRAC)
        val m = src("MainActivity.kt"); assertTrue(m.contains("if (bw != null) ClearancePopup126("));   // vc126 assertFalse(m.contains("LowBridgeCard(bw.first"))
        val k = src("Truck80.kt"); assertTrue(k.contains("heightIn(min = 56.dp).testTag(\"nav:bridgeKeep\")")); assertFalse(k.substringAfter("fun LowBridgeBanner").substringBefore("object PlacesSheetSpec").contains("delay(")) }
}
