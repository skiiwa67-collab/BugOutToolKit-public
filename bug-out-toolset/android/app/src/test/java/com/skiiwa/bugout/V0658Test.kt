package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.58: shields, nav sheet r3, speed cluster/limit, off-route, final-card fixes, Helios fixes, no-route sheet. */
class V0658Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val a = LatLon(32.80, -97.20); private val b = LatLon(32.80, -97.19); private val c = LatLon(32.81, -97.19)
    private val r = RoadRoute(listOf(a, b, c), haversineKm(a, b) + haversineKm(b, c), 3.0,
        listOf(Step("Head east on A St", haversineKm(a, b), 1.5), Step("Turn left onto B Ave", haversineKm(b, c), 1.5), Step("You have arrived", 0.0, 0.0)), "Valhalla", emptyList())

    @Test fun shieldsStandardColoursInBothStyles() {
        listOf("dfw-style.json", "dfw-style-dark.json").forEach { n -> val o = org.json.JSONObject(File("src/main/assets/$n").readText())
            val l = (0 until o.getJSONArray("layers").length()).map { o.getJSONArray("layers").getJSONObject(it) }.first { it.getString("id") == "roads_shields" }
            val img = l.getJSONObject("layout").get("icon-image").toString(); val col = l.getJSONObject("paint").get("text-color").toString()
            assertTrue(n, img.contains("bo-shield-i-") && img.contains("bo-shield-us-") && img.contains("US:US"))
            assertTrue(n, col.contains("\"US:I\",\"#FFFFFF\"") && col.contains("\"US:US\",\"#000000\"")) }
        assertEquals("#003F87", Shields.I_BLUE); assertEquals("#AF1E2D", Shields.I_RED); assertEquals("#FFFFFF", Shields.I_TEXT)
        assertEquals("#FFFFFF", Shields.US_FILL); assertEquals("#000000", Shields.US_LINE); assertEquals("#000000", Shields.US_TEXT)
        assertTrue(src("MapView.kt").contains("Shields.addImages(s,"))
    }
    @Test fun sheetSnapsBackAndTap() {
        assertEquals("b2e92bf30a30c3af614b8034fad14d68", NavSpec.SPEC_MD5); assertEquals(104, NavSpec.BANNER_DP); assertEquals(96, NavSpec.PEEK_DP)
        assertEquals(0.47f, NavSpec.HALF_FRAC); assertEquals(48, NavSpec.HANDLE_DP); assertEquals(250, NavSpec.ANIM_MS); assertEquals(3, NavSpec.HALF_STEPS)
        assertEquals(SheetStop.HALF, NavSpec.back(SheetStop.FULL)); assertEquals(SheetStop.PEEK, NavSpec.back(SheetStop.HALF)); assertNull(NavSpec.back(SheetStop.PEEK))
        assertEquals(SheetStop.HALF, NavSpec.tap(SheetStop.PEEK)); assertEquals(SheetStop.PEEK, NavSpec.tap(SheetStop.HALF)); assertEquals(SheetStop.HALF, NavSpec.tap(SheetStop.FULL))
        val hs = NavSpec.heights(800f, 650f)
        assertEquals(SheetStop.HALF, NavSpec.snap(380f, 0f, hs)); assertEquals(SheetStop.PEEK, NavSpec.snap(150f, 0f, hs))
        assertEquals(SheetStop.HALF, NavSpec.snap(120f, 1500f, hs)); assertEquals(SheetStop.FULL, NavSpec.snap(400f, 1500f, hs)); assertEquals(SheetStop.PEEK, NavSpec.snap(370f, -1500f, hs))
        val g = src("NavGuide.kt"); assertTrue(g.contains("BackHandler(enabled = NavSpec.back(stop) != null)")); assertTrue(g.contains("NavSpec.END_W.dp") && g.contains("NavSpec.END_H.dp"))
        assertFalse(g.replace("val ERROR = Color(0xFFD55E00)", "").contains("D55E00"))   // 0.6.81 #2: only the armed End uses the error colour
    }
    @Test fun endConfirmKeepGoingIsDefault() { val g = src("NavGuide.kt")
        assertFalse(g.contains("fun EndConfirm")); assertTrue(g.contains("testTag(\"nav:keep\")")) }   // 0.6.81 #2: the dialog became the in-place two-tap
    @Test fun speedSmoothedAndSignRules() {
        val s = SpeedSmoother(); s.add(0, 10.0, true); s.add(1000, 12.0, true); s.add(2000, 14.0, true); s.add(3000, 16.0, true)
        assertEquals(14.0 * 2.236936, s.mph(3000)!!, 0.01); assertNull(s.mph(9000)); s.add(9000, null, true); assertNull(s.mph(9000)); s.add(9500, 5.0, false); assertNull(s.mph(9500))
        assertEquals("—", SpeedSign.limitText(null)); assertEquals("35", SpeedSign.limitText(35)); assertEquals("avg 28.4", SpeedSign.avgText(28.4))
        assertTrue(SpeedSign.over(42.0, 35, false)); assertFalse(SpeedSign.over(42.0, null, false)); assertFalse(SpeedSign.over(42.0, 35, true)); assertFalse(SpeedSign.over(35.2, 35, false))
        assertEquals(0xFFE69F00, SpeedSign.AMBER)
    }
    @Test fun limitParsingNeverInvents() {
        val snap = """{"projectedPoints":[{"properties":{"routeIndex":0}},{"properties":{"routeIndex":1}}],"route":[{"geometry":{"coordinates":[[-97.2,32.8],[-97.19,32.8]]},"properties":{"id":"s1","speedLimits":{"value":30,"unit":"mph"}}},{"geometry":{"coordinates":[[-97.19,32.8],[-97.19,32.81]]},"properties":{"id":"s2","speedLimits":{"value":80,"unit":"kmh"}}}]}"""
        val seg = SpeedLimitApi.parseSnap(snap)!!; assertEquals("s2", seg.id); assertEquals(50, seg.mph)
        assertNull(SpeedLimitApi.parseSnap("""{"route":[{"geometry":{"coordinates":[[-97.2,32.8],[-97.19,32.8]]},"properties":{"id":"x"}}]}""")!!.mph)
        assertEquals(30, SpeedLimitApi.parseReverse("""{"addresses":[{"address":{"speedLimit":"30.00MPH"}}]}"""))
        assertNull(SpeedLimitApi.parseReverse("""{"addresses":[{"address":{"street":"x"}}]}""")); assertNull(SpeedLimitApi.parseReverse("garbage"))
    }
    @Test fun limitCachedPerSegmentAndRateLimited() {
        var t = 0L; val urls = mutableListOf<String>()
        val snap = """{"projectedPoints":[{"properties":{"routeIndex":0}}],"route":[{"geometry":{"coordinates":[[-97.2,32.8],[-97.19,32.8]]},"properties":{"id":"s1","speedLimits":{"value":35,"unit":"mph"}}}]}"""
        val cache = SpeedLimitCache({ u -> urls += u; if (u.contains("snapToRoads")) snap else null }, { t })
        assertNull(cache.limit("", listOf(a, LatLon(32.80, -97.199)))); assertTrue(urls.isEmpty())   // no key: "—", no call
        assertEquals(35, cache.limit("K", listOf(a, LatLon(32.80, -97.199)))); assertEquals(1, urls.size)
        t += 1000; assertEquals(35, cache.limit("K", listOf(LatLon(32.80, -97.195)))); assertEquals(1, urls.size)   // same segment: cached
        t += 1000; assertNull(cache.limit("K", listOf(LatLon(32.85, -97.10)))); assertEquals(1, urls.size)        // rate-limited: "—", no call
        assertTrue(SpeedLimitApi.MIN_GAP_MS >= 5000 && SpeedLimitApi.DAILY_CAP <= 2500)
    }
    @Test fun keyNeverInRepoOrLogs() {
        val g = File("build.gradle.kts").readText(); assertTrue(g.contains("getByName(\"release\") { buildConfigField(\"String\", \"TOMTOM_KEY\", \"\\\"\\\"\") }"))
        assertTrue(File("../.gitignore").readText().contains("local.properties"))
        val sp = src("SpeedLimit.kt") + src("NavGuide.kt"); assertFalse(sp.contains("Log.")); assertFalse(sp.contains("BLog"))
        System.getenv("TOMTOM_API_KEY")?.takeIf { it.length > 8 }?.let { k -> File("src").walkTopDown().filter { it.isFile }.forEach { f -> assertFalse(f.path, f.readText().contains(k)) } }
    }
    @Test fun offRouteAtOffRoadStartIsNotOffRoute() {
        val park = LatLon(32.8009, -97.20)   // ~100 m off the route start
        val p = Nav.progress(r, park)!!; assertTrue(Nav.offRoute(p))
        assertFalse(Nav.offRoute(p, Nav.startGapM(r, park, park)))
        assertEquals(0.0, Nav.startGapM(r, park, LatLon(32.81, -97.25)), 0.0)   // moved away: no allowance
    }
    @Test fun finalCardOnlyUnderRealLowBattery() {
        assertEquals(FinalCardTrigger.Level.NONE, FinalCardTrigger.level(100, 3.0)); assertEquals(FinalCardTrigger.Level.FINAL, FinalCardTrigger.level(4, 3.0))
        assertEquals(FinalCardTrigger.Level.FINAL, FinalCardTrigger.level(2, null)); assertEquals(FinalCardTrigger.Level.NONE, FinalCardTrigger.level(100, null))
        assertFalse(FinalDirections.header(false, 100).contains("about to completely die")); assertTrue(FinalDirections.header(true, 2).contains("about to completely die"))
        assertFalse(src("MainActivity.kt").contains("getBooleanExtra(\"openFinalCard\""))
        assertEquals("MY PIN · by road ${Us.dist(r.km)} ~${Eta.fmt(r.min)}", FinalDirections.destLine("MY PIN", r)); assertNull(FinalDirections.destLine("MY PIN", null))
    }
    @Test fun screenshotModeKeepsStreetsNearDestination() {   // 0.6.96 F47: no masking
        val long = RoadRoute(r.path, 5.0, 9.0, listOf(Step("Head east on A St", 0.6, 1.0), Step("Turn left onto B Ave", 4.0, 6.0), Step("Turn right onto C Ln", 0.4, 1.0), Step("You have arrived", 0.0, 0.0)), "Valhalla", emptyList())
        org.junit.Assume.assumeTrue("debug-only screenshot override", BuildConfig.DEBUG); ShotOverride.on = true
        try { val ls = FinalDirections.lines(long).joinToString("\n"); assertTrue(ls.contains("A St")); assertTrue(ls.contains("B Ave")); assertTrue(ls, ls.contains("C Ln"))
            assertTrue(NavText.step(long, 2, long.steps[2]).contains("C Ln")) } finally { ShotOverride.on = false }
        assertTrue(NavText.step(long, 2, long.steps[2]).contains("C Ln"))
    }
    @Test fun heliosFixes() { val mv = src("MapView.kt"); val m = src("MainActivity.kt")
        assertEquals(3, Regex("onStyleRef\\[0] \\?: Style.OnStyleLoaded").findAll(mv).count()); assertFalse(mv.contains(")) { s2 -> style = s2 }"))
        assertTrue(m.contains("ctxThrottle.waitMs") && m.contains("val ctxThrottle = remember { RouteThrottle() }"))
        assertTrue(m.contains("if (b != navGoodFor) { navGood = null; navGoodFor = null }"))   // Chris: blank on new destination kept as-is
    }
    private class Fake(val ok: (RouteReq) -> Boolean, val reach: (LatLon) -> Boolean) : RoadEngine { override val name = "fake"
        override fun route(q: RouteReq): RoadRoute? = if (!ok(q)) null else { val s = q.stops.first(); val e = q.stops.last(); val m = LatLon(e.lat - 0.003, e.lng)
            RoadRoute(listOf(s, m, e), haversineKm(s, m) + haversineKm(m, e), 5.0, listOf(Step("Head north", haversineKm(s, m), 1.0), Step("Turn right onto X", haversineKm(m, e), 1.0), Step("Arrive", 0.0, 0.0)), "Valhalla", emptyList()) }
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = listOf(targets.map { if (reach(it)) 60.0 else null }) }
    @Test fun noRouteOffersOnlyWhatRoutes() {
        val dest = LatLon(32.90, -97.30); val start = LatLon(32.80, -97.20)
        val eng = Fake({ q -> haversineKm(q.stops.last(), dest) > 0.15 && q.mode == TravelMode.ENGINE }, { haversineKm(it, dest) > 0.15 })
        val o = NoRoute.plan(eng, start, dest, TravelMode.ENGINE, emptyList(), listOf("Library" to NoRoute.offset(dest, 0.5, 90.0), "Far" to NoRoute.offset(dest, 9.0, 0.0), "Island" to NoRoute.offset(dest, 0.1, 0.0)), true)
        assertNull(o.altMode)   // walking doesn't route here: left out
        assertNotNull(o.road); assertTrue(o.road!!.kmFromDest <= NoRoute.MAX_KM)
        assertNotNull(o.intersection)
        assertEquals(listOf("Library"), o.nearby.map { it.name })
        assertEquals(NoRoute.Reason.NO_ROAD, o.reason)
        val off = NoRoute.plan(eng, start, dest, TravelMode.ENGINE, emptyList(), emptyList(), false); assertEquals(NoRoute.Reason.OFFLINE, off.reason); assertNull(off.road); assertTrue(off.nearby.isEmpty())
        val none = NoRoute.plan(Fake({ false }, { false }), start, dest, TravelMode.ENGINE, emptyList(), emptyList(), true); assertNull(none.road); assertNull(none.intersection); assertNull(none.altMode)
    }
    @Test fun noRouteSheetOrderAndStrings() { val n = src("NoRoute.kt"); val order = listOf("noroute:retry", "noroute:keep", "noroute:mode", "noroute:road", "noroute:intersection", "noroute_nearby", "noroute:pick")
        assertEquals(order, order.sortedBy { n.indexOf(it) }); assertTrue(n.contains("if (canKeepLast)")); assertTrue(n.contains("BackHandler(onBack = onCancel)"))
        val x = File("src/main/res/values/strings.xml").readText()
        listOf("No route found", "Pick another way to get there.", "No road connects to this spot.", "Routing engine failed to start. Tap Try again.", "Keep last route", "Route to nearest intersection", "%1\$s · %2\$s from destination").forEach { assertTrue(it, x.contains(it)) }
        val m = src("MainActivity.kt"); assertTrue(m.contains("onGo = { name, at -> navLabel = name; setPlans(plans.copy(pin = at)) }"))
        assertTrue(m.contains("navDim = navRoute == null && navKeep"))
    }
}
