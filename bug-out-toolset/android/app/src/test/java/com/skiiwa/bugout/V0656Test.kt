package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.56 (Chris, Oct 21): destination = real road route + turn-by-turn; no straight lines; live recompute; style hook; zoom widths. */
class V0656Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val a = LatLon(32.80, -97.20); private val b = LatLon(32.80, -97.19); private val c = LatLon(32.81, -97.19)
    private fun road(est: Boolean = false) = RoadRoute(listOf(a, b, c), haversineKm(a, b) + haversineKm(b, c), 3.0,
        listOf(Step("Head east on A St", haversineKm(a, b), 1.5), Step("Turn left onto B Ave", haversineKm(b, c), 1.5), Step("You have arrived", 0.0, 0.0)), "Valhalla", emptyList(), estimate = est)

    @Test fun everyKindHasAStyleTokenAndProviderIsSwappable() {
        RouteKind.entries.forEach { k -> val s = RouteStyles.of(k); assertEquals(k.token, s.token); assertTrue(s.color.startsWith("#")) }
        val old = RouteStyles.provider
        try { RouteStyles.provider = RouteStyleProvider { k, _ -> RouteStyle(k.token, "#123456", RouteClass.FAMILY) }
              assertEquals("#123456", RouteStyles.of(RouteKind.FAMILY_HOME, 3).color) } finally { RouteStyles.provider = old }
    }
    // 0.6.57: colours / widths now come from Da Vinci v2.1 (see V0657Test); 0.6.56 placeholder checks retired.
    @Test fun roadOnlyGateRejectsStraightLines() {
        assertTrue(RoadOnly.isRoad(road())); assertFalse(RoadOnly.isRoad(road(est = true))); assertNull(RoadOnly.path(null))
        val sl = StraightLineFallback.route(RouteReq(listOf(a, c), TravelMode.ENGINE)); assertNull(RoadOnly.path(sl))
        assertTrue(RoadOnly.reason(false, null, false)!!.startsWith(RoadOnly.UNAVAILABLE))
        assertTrue(RoadOnly.reason(true, null, false)!!.contains("no road path"))
        assertTrue(RoadOnly.reason(true, sl, false)!!.contains("straight-line"))
        assertEquals(RoadOnly.WAITING_GPS, RoadOnly.reason(true, null, false, hasStart = false))   // vc114 E3
        assertNull(RoadOnly.reason(true, null, true)); assertNull(RoadOnly.reason(true, road(), false))
    }
    @Test fun throttleDebouncesAndSpacesCalls() {
        val t = RouteThrottle(600, 1500)
        assertEquals(600, t.waitMs(10_000)); t.mark(10_000)
        assertEquals(1000, t.waitMs(10_500)); assertEquals(600, t.waitMs(20_000))
    }
    @Test fun navProgressAndNextTurn() {
        val r = road(); val mid = LatLon(32.80, -97.197)
        val p = Nav.progress(r, mid)!!; assertEquals(0, p.stepIndex); assertTrue(p.offRouteM < 5)
        assertEquals("Turn left onto B Ave", Nav.nextText(r, p)); assertTrue(NavText.next(r, p).contains("Turn left onto B Ave"))
        val p2 = Nav.progress(r, LatLon(32.805, -97.19))!!; assertEquals(1, p2.stepIndex)
        assertTrue(Nav.offRoute(Nav.progress(r, LatLon(32.79, -97.20))!!))
        assertNull(Nav.progress(road(est = true), mid))
        assertEquals("→ Funeral home", NavText.title("Funeral home")); assertTrue(NavText.summary(r)!!.contains("by road")); assertNull(NavText.summary(road(est = true)))
    }
    @Test fun contextPairsFromSavedPlaces() {
        val ps = listOf(Place("Chase Bank", b), Place("Kroger", c), Place("Gym", a))
        val pairs = ContextRoutes.pairs(a, ps)
        assertEquals(3, pairs.size); assertEquals(2, pairs.count { it.from.name == "Home" })
        val gb = pairs.single { it.from.name != "Home" }; assertEquals("Kroger", gb.from.name); assertEquals(RouteKind.CONTEXT_BANK, gb.kind)   // destination type
        assertTrue(ContextRoutes.pairs(null, listOf(Place("Gym", a))).isEmpty())
    }
    @Test fun noStraightLinesInTheApp() {
        val m = src("MainActivity.kt")
        assertFalse(m.contains("Ov(listOf(parentAt, m.at)"))            // family dotted line to live location
        assertFalse(m.contains("listOf(from, it.h.at)"))                 // straight suggestion fallback
        assertTrue(m.contains("routes.filter { it.id in roadIds }"))     // unrouted sample corridors are not drawn
        assertTrue(m.contains("RoadOnly.path(sug?.road)") && m.contains("RoadOnly.path(navRoute)"))
    }
    @Test fun destinationRoutesAndRecomputesLive() {
        val m = src("MainActivity.kt")
        assertTrue(m.contains("LaunchedEffect(navKey, pinD, engine, navMode, usedEx, navRetry, bridgeEx, hzOn, pinHold, pinViaAt)")   /* vc113 item 3: + held pin / road end */   /* 0.6.87: + per-trip hazmat flag */)   // 0.6.57: race-safe; 0.6.62: origin key only moves on an off-route hold; 0.6.64: pinD (public in shot mode)
        assertTrue(m.contains("navThrottle.waitMs") && m.contains("NavSheet("))   // 0.6.58: r3 sheet replaces the panel
        assertTrue(m.contains("navLabel = dp0.name"))
    }
    @Test fun routeLayersSitBelowLabelsAndScaleWithZoom() {
        val v = src("MapView.kt"); val l = src("RouteLayers.kt")
        assertTrue(v.contains("s.layers.firstOrNull { it is SymbolLayer }?.id")); assertTrue(l.contains("addLayerBelow(l, below)"))   // 0.6.57: layers live in RouteLayers
        assertTrue(v.contains("RouteLayers.addClass(s, src, src, cls, below)")); assertTrue(l.contains("interpolate(linear(), zoom()"))
        assertFalse(Regex("LineLayer\\(\"(route|plan|family|suggest)-[a-z]+\"[^\\n]*lineWidth\\(\\d+f\\)").containsMatchIn(v))
    }
    @Test fun debugOverrideShiftsFixAtTheSource() {
        val f = GpsFix(a, 1L); assertEquals(f, ShotOverride.fix(f))
        org.junit.Assume.assumeTrue("debug-only screenshot override", BuildConfig.DEBUG); ShotOverride.on = true
        try { assertEquals(ShotOverride.PUBLIC_SPOT, ShotOverride.fix(f).at) }  // 0.6.57: fixed public spot, not real + offset
        finally { ShotOverride.on = false }
        assertTrue(File("src/release/java/com/skiiwa/bugout/ShotOverride.kt").readText().contains("fun fix(f: GpsFix): GpsFix = f"))
    }
}
