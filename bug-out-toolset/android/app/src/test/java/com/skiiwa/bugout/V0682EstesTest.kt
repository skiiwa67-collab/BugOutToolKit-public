package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0682EstesTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun carrierOptional() { assertFalse(FreightPack.CARRIER in FreightPack.FILES)
        assertEquals(listOf("base-poi-odbl.sqlite", FreightPack.CARRIER), FreightPack.readFiles(true, false, true))
        assertEquals(listOf(FreightPack.CARRIER), FreightPack.readFiles(false, true, true))
        assertEquals(listOf("base-poi-odbl.sqlite"), FreightPack.readFiles(true, false, false))
        assertTrue(FreightPack.readFiles(false, false, false).isEmpty()) }
    @Test fun creditAndCard() { assertTrue(FreightPack.ATTRIBUTION.contains("Carrier terminals (Estes Express Lines): © OpenStreetMap contributors, ODbL 1.0."))
        val p = FreightPack.Poi(FreightPack.CARRIER, "OpenStreetMap", "ODbL-1.0", "freight_terminal", "Estes Express Lines – Longview", LatLon(32.5, -94.7), null)
        assertTrue(p.isTerminal); assertEquals("Estes Express Lines · freight terminal · © OpenStreetMap contributors", p.terminalSubtitle()) }
    @Test fun likeNearestFirst() { assertEquals("", FreightPack.likeOrder(null)); val o = FreightPack.likeOrder(LatLon(32.0, -97.0))
        assertTrue(o.startsWith(" ORDER BY ((lat-(32.0))")); assertTrue(src("FreightPack.kt").contains("search(ctx, q, truck, near = here)")) }
    @Test fun statusUntouched() { val c = src("FreightPack.kt"); assertTrue(c.contains("FILES.associateWith")); assertFalse(c.substringAfter("fun routeWarnings").substringBefore("return RouteCheck(true").contains("CARRIER")) }
}

class V0682SkippyTest {
    @Test fun endWindowMatchesBar() { assertEquals(EndTap.ARM_MS, EndTap.MAX_MS); assertEquals(5000L, EndTap.MAX_MS) }
    @Test fun freshInstallUnmeteredOnly() { assertEquals(10.0, OfflineArea.effectiveMiles(75.0, null, false), 0.0); assertEquals(5.0, OfflineArea.effectiveMiles(5.0, null, false), 0.0) }
    @Test fun gitSha() { assertTrue(BuildConfig.GIT_SHA.isNotEmpty()) }
}
