package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.57 routing review fixes (ROUTING-REVIEW-findings.md): screenshot privacy, nav race, panel sizing, no coords in final list. */
class V0657ReviewTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val a = LatLon(32.80, -97.20); private val b = LatLon(32.80, -97.19); private val c = LatLon(32.81, -97.19)
    private val r = RoadRoute(listOf(a, b, c), haversineKm(a, b) + haversineKm(b, c), 3.0,
        listOf(Step("Head east on A St", haversineKm(a, b), 1.5), Step("Turn left onto B Ave", haversineKm(b, c), 1.5)), "Valhalla", emptyList())

    @Test fun sev1LongPressSetHomeGoesThroughOverride() {
        val m = src("MainActivity.kt"); val line = m.lines().first { it.contains("val setHomeNow: (LatLon) -> Unit") }   // 0.6.77: setHome now asks first, then calls setHomeNow
        assertTrue(line.contains("ShotOverride.shift(h)")); assertFalse(line.contains("home = h;"))
        assertFalse(line.contains("Places.rounded(h)"))
    }
    @Test fun screenshotModeUsesFixedPublicSpotAndHidesStreetsAndFamily() {
        org.junit.Assume.assumeTrue("debug-only screenshot override", BuildConfig.DEBUG); ShotOverride.on = true
        try {
            assertEquals(ShotOverride.PUBLIC_SPOT, ShotOverride.shift(a)); assertEquals(ShotOverride.PUBLIC_SPOT, ShotOverride.shift(c))
            assertTrue(ShotOverride.hideFamily())
            assertEquals("Head east on A St", ShotOverride.stepText(0.0, "Head east on A St"))   // 0.6.96 F47: text unchanged
            assertEquals("x", ShotOverride.stepText(0.6, "x"))
            assertTrue(NavText.step(r, 0, r.steps[0]).contains("A St")); assertTrue(NavText.step(r, 1, r.steps[1]).contains("B Ave"))
            val onNext = NavText.next(r, null); val onFinal = FinalDirections.lines(r).joinToString(); ShotOverride.on = false
            assertEquals(NavText.next(r, null), onNext); assertEquals(FinalDirections.lines(r).joinToString(), onFinal)   // 0.6.96 F47: shot mode no longer masks streets
        } finally { ShotOverride.on = false }
        assertFalse(ShotOverride.hideFamily()); assertTrue(NavText.step(r, 0, r.steps[0]).contains("A St"))
        assertTrue(src("MainActivity.kt").contains("ShotOverride.hideFamily()"))
    }
    @Test fun navRaceNewestWinsAndErrorKeepsLastGood() {
        assertTrue(NavGen.current(3, 3)); assertFalse(NavGen.current(2, 3))
        val m = src("MainActivity.kt")
        assertTrue(m.contains("catch (e: kotlinx.coroutines.CancellationException) { throw e }"))
        assertTrue(m.contains("if (!NavGen.current(g, navGen.get())) return@LaunchedEffect"))
        assertTrue(m.contains("else { navErr = true; navWhy = RouteErr.kind(RouteErr.last, req.excludes.isNotEmpty()) }"))   // vc114 E4; assertTrue(m.contains("{ navRetry++ }"))
        assertFalse(m.contains("val navRoute by produceState"))
    }
    @Test fun navPanelSizingAndLayout() {
        val p = src("NavPanel.kt")
        assertTrue(NavText.MIN_BTN_DP >= 48 && NavText.STRESS_BTN_DP >= 64)
        assertFalse(p.contains("TextButton(")); assertTrue(p.contains("0xFF101418")); assertFalse(p.contains("0xF0101418"))
        assertTrue(p.contains("\"Move pin\", fontSize = 18.sp, maxLines = 1, softWrap = false"))
        assertTrue(p.contains("Box(Modifier.size(NavText.STRESS_BTN_DP.dp).clickable(onClick = onClear)"))
        assertFalse(NavText.summary(r)!!.contains("min")); assertTrue(NavText.time(r)!!.contains("min")); assertTrue(p.contains("nav:time"))
        assertTrue(p.contains("nav:retry"))
    }
    @Test fun finalDirectionsHaveNoRawCoordinates() {
        val rr = r.copy(steps = listOf(Step("Continue to 32.72295, -97.22693", 1.0, 1.0), Step("Turn right", 1.0, 1.0)))
        val ls = FinalDirections.lines(rr).joinToString("\n")
        assertFalse(ls, Regex("\\d+\\.\\d{3,}").containsMatchIn(ls)); assertTrue(ls.contains("(location)"))
    }
}
