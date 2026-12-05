package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Arrive126Test {
    private val p0 = LatLon(32.9, -97.0); private val p1 = LatLon(32.91, -97.0)
    private val r = RoadRoute(listOf(p0, p1), 1.2, 2.0, listOf(Step("You have arrived at your destination", 0.0, 0.0), Step("Head north on Main St", 1.2, 2.0), Step("You have arrived at your destination", 0.0, 0.0)), "OSRM", emptyList())
    @Test fun prematureArrivalStepHidden() { val p = Nav.Progress(-1, 0.0, 1.2, 0.0); assertEquals(1, Arrive126.cardIndex(r, p))
        assertEquals(1.2, Arrive126.cardKm(r, p), 1e-9); assertFalse(NavSpec.peekTop(r, p).contains("arrived")) }
    @Test fun realArrivalStepKept() { val p = Nav.Progress(1, 0.02, 0.02, 0.0); assertEquals(2, Arrive126.cardIndex(r, p)); assertEquals(0.02, Arrive126.cardKm(r, p), 1e-9) }
    @Test fun normalStepUntouched() { val p = Nav.Progress(-1, 0.4, 1.2, 0.0)
        val r2 = r.copy(steps = r.steps.drop(1)); assertEquals(0, Arrive126.cardIndex(r2, p)); assertEquals(0.4, Arrive126.cardKm(r2, p), 1e-9) }
    @Test fun bannerSmallEdgeStaysUntilX() { val g = File("src/main/java/com/skiiwa/bugout/ArrivalGate.kt").readText().substringAfter("fun ArrivalBanner(")
        assertFalse(g.substringBefore("@Composable").contains("BANNER_MS")); assertTrue(g.contains("Alignment.TopCenter")); assertTrue(g.contains("arrival:close"))
        assertTrue(g.contains("Arrive126.BANNER_ALPHA")); assertTrue(File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText().contains("ArrivalBanner(o, { arrBanner = null })")) }
}
