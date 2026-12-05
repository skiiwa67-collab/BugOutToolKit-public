package com.skiiwa.bugout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Collections

/** vc124 Alt Routes "other route" cards: Da Vinci v1-a 444249fc under Saxon 93a7d450 (N-1..N-3), ATs M.1..M.4. */
class V124OtherRouteTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private val from = LatLon(10.0, 20.0); private val to = LatLon(10.0, 20.1)
    private fun line(lat: Double, n: Int = 101) = (0 until n).map { LatLon(lat, 20.0 + it * 0.1 / (n - 1)) }
    private fun detour(off: Double, n: Int = 101) = (0 until n).map { i -> LatLon(if (i in n / 3..2 * n / 3) 10.0 + off else 10.0, 20.0 + i * 0.1 / (n - 1)) }
    private fun rr(path: List<LatLon>, min: Double, km: Double = 11.0, roads: List<Pair<String, Double>> = listOf("Main St" to 11.0), tolls: Boolean? = false) =
        RoadRoute(path, km, min, roads.map { (n, k) -> Step("on $n", k, 1.0, n) }, "valhalla", emptyList(), tolls = tolls)
    private val cur = rr(line(10.0), 19.0, 27.1, listOf("I 820" to 25.0, "Lone Star Blvd" to 2.1))

    /** Fastest = current; the Fastest request's alternates come from [alts]. */
    private class Fake(val main: (RouteReq) -> RoadRoute?, val alts: List<RoadRoute>) : RoadEngine {
        override val name = "fake"; val reqs: MutableList<RouteReq> = Collections.synchronizedList(ArrayList())
        override fun route(r: RouteReq): RoadRoute? { reqs += r; return main(r) }
        override fun routes(r: RouteReq): List<RoadRoute> { reqs += r; val m = main(r) ?: return emptyList(); return listOf(m) + if (r.alternates > 0) alts else emptyList() }
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null }
    private fun trip(e: RoadEngine, mode: TravelMode = TravelMode.ENGINE, hz: Hazmat.Trip? = null, verified: Boolean = false, tolls: Boolean = false) =
        Alt120.Trip("d1", from, to, mode, emptyList(), hz, e, cur.path, cur.km, cur.min, cur.steps.size, tolls, true, verified)
    private fun session() = Alt120.Session(CoroutineScope(SupervisorJob() + Dispatchers.Default)) { }
    private fun await(s: Alt120.Session, ms: Long = 5000) { val t0 = System.currentTimeMillis()
        while (s.phase == Alt120.Phase.GENERATING && System.currentTimeMillis() - t0 < ms) Thread.sleep(5)
        while (s.inFlight.get() > 0 && System.currentTimeMillis() - t0 < ms) Thread.sleep(5) }
    private fun run(e: RoadEngine, t: Alt120.Trip): Alt120.Session { val s = session(); s.trip = t; s.hasRoute = true; s.tap(1000L); await(s); return s }
    private fun sameAsCur(r: RouteReq) = cur
    private val via35 = rr(detour(0.02), 19.7, 27.8, listOf("US 287" to 10.5, "I 35W North" to 8.5, "I 820" to 5.8, "Lone Star Blvd" to 2.1))
    private val viaMlk = rr(detour(0.05), 28.8, 30.4, listOf("Martin Luther King Jr Freeway" to 11.4, "US 287 Bus" to 4.5, "Cliff Street" to 3.9, "I 820" to 8.0))
    private var metric = false
    private var saved = false; private var savedSet = false
    @Before fun setUp() { Alt120.enabled = Alt120.DEFAULT; metric = Us.metric; Us.metric = false; saved = ValhallaJson.truckConfirmed; savedSet = ValhallaJson.truckSet; ValhallaJson.truckSet = true; ValhallaJson.truckConfirmed = true }
    @After fun tearDown() { Alt120.enabled = Alt120.DEFAULT; Us.metric = metric; ValhallaJson.truckConfirmed = saved; ValhallaJson.truckSet = savedSet }
    private fun vias(s: Alt120.Session) = s.cards.filter { it.other > 0 }

    // ---------- M.1: Fastest = current, the alternates still show (slower ones too) ----------
    @Test fun m1FastestIsCurrentAlternatesStillShow() { val e = Fake(::sameAsCur, listOf(via35, viaMlk)); val s = run(e, trip(e))
        assertNotEquals(Alt120.NONE, s.note); val v = vias(s); assertEquals(2, v.size)
        assertTrue(v.all { it.st == Alt120.St.READY && it.name.startsWith("Via ") && it.usable })
        assertEquals(listOf(19.7, 28.8), v.map { it.route!!.min })   // by time, the slower one is not filtered (Chris 11:10)
        assertEquals(Alt120.St.SAME, s.cards.first { it.kind == Alt120.Kind.FASTEST && it.other == 0 }.st)
        assertEquals(2, s.mapAlts().count { it.dash in Other124.KEYS })
        assertEquals(listOf(Other124.KEY1, Other124.KEY2), v.map { it.dashKey }); assertEquals(v.size, v.map { it.id }.toSet().size) }
    @Test fun m1AlternatesRideTheFastestRequestOnly() { val e = Fake(::sameAsCur, listOf(via35)); run(e, trip(e))
        val withAlts = e.reqs.filter { it.alternates > 0 }; assertEquals(1, withAlts.size); assertEquals(Other124.ALTS, withAlts.single().alternates)
        assertTrue(withAlts.single().extra.isEmpty())   // the Fastest request (no option extras)
        assertEquals(2, org.json.JSONObject(ValhallaJson.routeRequest(withAlts.single())).getInt("alternates")) }
    @Test fun c4HazmatTruckCostingOnTheAlternatesRequest() { val e = Fake(::sameAsCur, listOf(via35)); val t = trip(e, TravelMode.SEMI)
        run(e, t); val r = e.reqs.first { it.alternates > 0 }; val pre = (Alt120.pre(Alt120.Kind.FASTEST, t) as Alt120.Pre.Run).req
        assertEquals(pre.copy(alternates = Other124.ALTS), r)   // the trip's own costing (truck / hazmat), plus alternates
        assertEquals("truck", org.json.JSONObject(ValhallaJson.routeRequest(r)).getString("costing")) }

    // ---------- N-3: the road comes from the router's edge names only ----------
    @Test fun n3RoadFromEdgeNamesWithFallback() { assertEquals("US 287", Other124.road(via35, cur))   // longest ref not on Fastest
        assertEquals("US 287 Bus", Other124.road(viaMlk, cur))   // a ref wins over a longer plain name
        assertNull(Other124.road(rr(detour(0.02), 20.0, roads = listOf("I 820" to 27.0)), cur))
        assertEquals(listOf("Via US 287", "Other route 2"), Other124.labels(listOf("US 287", null)))
        assertEquals(listOf("Via I 35W · 1", "Via I 35W · 2"), Other124.labels(listOf("I 35W", "I 35W")))
        val noNames = rr(detour(0.03), 21.0, roads = listOf("I 820" to 27.0)); val e = Fake(::sameAsCur, listOf(noNames)); assertEquals("Other route 1", vias(run(e, trip(e))).single().name) }

    // ---------- M.2: toll and no-toll never share a card; 95% dedupe ----------
    @Test fun m2TollNeverMergesWithNoToll() { val tollTwin = via35.copy(tolls = true); val e = Fake(::sameAsCur, listOf(via35, tollTwin)); val v = vias(run(e, trip(e)))
        assertEquals(2, v.size); assertEquals(setOf(true, false), v.map { it.tolls }.toSet())
        assertTrue(Other124.dup(via35, via35.path, false)); assertFalse(Other124.dup(via35, via35.path, true)) }
    @Test fun m2NoTollsKeepsItsOwnCard() { val ft = rr(detour(0.02), 15.0, tolls = false)
        val e = Fake({ ft }, emptyList()); Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.NO_TOLLS); val s = run(e, trip(e))
        assertEquals(listOf("Fastest", "No tolls"), s.cards.map { it.name }); assertEquals("Same as Fastest", s.cards[1].text) }
    @Test fun dedupeAt95AgainstCurrentNamedAndEachOther() { val near = rr(detour(0.02, 101).mapIndexed { i, p -> if (i == 50) LatLon(p.lat + 0.001, p.lng) else p }, 19.9)
        val e = Fake(::sameAsCur, listOf(cur.copy(min = 19.1), via35, near)); val v = vias(run(e, trip(e)))
        assertEquals(1, v.size); assertEquals(19.7, v.single().route!!.min, 1e-9) }

    // ---------- M.3: rounding ----------
    @Test fun m3Rounding() { assertEquals("Same time", Other124.eta(0.4)); assertEquals("+1 min", Other124.eta(0.7)); assertEquals("−2 min", Other124.eta(-2.4))
        assertEquals("+1 h 12 min", Other124.eta(72.0)); assertEquals("+1 h 05 min", Other124.eta(65.2)); assertNull(Other124.dist(0.05))
        assertEquals("+0.4 mi", Other124.dist(0.66)); assertEquals("+1 min · +0.4 mi vs Fastest", Other124.line2(0.7, 0.66)); assertEquals("Same time vs Fastest", Other124.line2(0.2, 0.05))
        Us.metric = true; assertEquals("+0.7 km", Other124.dist(0.66))
        val e = Fake(::sameAsCur, listOf(via35)); Us.metric = false; assertEquals("+1 min · +0.4 mi vs Fastest", vias(run(e, trip(e))).single().text) }

    // ---------- N-2: tag + one confirm, preview hold, cancel / expiry ----------
    @Test fun n2VerifiedHazmatTagsAndConfirms() { var got: RoadRoute? = null; val e = Fake(::sameAsCur, listOf(via35)); val s = session(); s.onUse = { got = it }
        s.trip = trip(e, TravelMode.SEMI, verified = true); s.hasRoute = true; s.tap(1000L); await(s); val v = vias(s).single()
        assertEquals(AltRoutes.Show.FLAGGED, v.show); assertNotEquals(null, v.tag); assertFalse(s.use(v.id)); assertNull(got); s.confirmUse(); assertEquals(via35.min, got!!.min, 1e-9) }
    @Test fun n2UntaggedUsesInOneTapAndPreviewHolds() { var got: RoadRoute? = null; val e = Fake(::sameAsCur, listOf(via35)); val s = run(e, trip(e)); s.onUse = { got = it }
        val v = vias(s).single(); assertNull(v.tag); s.pick(v.id); assertEquals(v.id, s.mapAlts().first().id); assertTrue(s.use(v.id)); assertEquals(19.7, got!!.min, 1e-9) }
    @Test fun g3CancelDropsTheViaCards() { val e = Fake(::sameAsCur, listOf(via35)); val s = run(e, trip(e)); assertEquals(1, vias(s).size)
        s.tick(2000L, null, "d2"); assertTrue(vias(s).isEmpty()); assertTrue(s.mapAlts().isEmpty()) }

    // ---------- look ----------
    @Test fun lookSlateDashAndLayers() { assertEquals(listOf("#5A6270", "#9AA4B2", "#8C9AAE"), listOf(Fam119.F.LIGHT, Fam119.F.DARK, Fam119.F.NIGHT).map { Other124.slate(it) })
        assertEquals(2, Other124.KEYS.toSet().size); assertTrue(Other124.KEYS.none { k -> Alt120.Kind.values().any { it.key == k } })
        assertTrue(Alt120.Kind.values().none { it.dash == Other124.DASH1 || it.dash == Other124.DASH2 })
        assertTrue(f("RouteLayers.kt").contains("-a124\$key\$pv")); assertTrue(f("AltRoutes120.kt").contains("Other124.line(key, f)")) }

    // ---------- M.4 / N-1: Route options heading + labels on the Settings skin ink ----------
    @Test fun m4RouteOptionsInkEverySkin() { Fam119.F.values().forEach { fm -> assertTrue("$fm", SheetClose119.cr(Other124.settingsInk(fm), Other124.SETTINGS_BG) >= 4.5) }
        assertEquals(0xFFE8ECF1, Other124.settingsInk(Fam119.F.DARK)); assertEquals(LayersSheet.NIGHT_TAN, Other124.settingsInk(Fam119.F.NIGHT))
        val src = f("AltRoutes120.kt"); val set = src.substring(src.indexOf("fun AltRoutesSettings120")); val body = set.substring(0, set.indexOf("/** vc123 (v1-b): gold"))
        assertFalse(body.contains("TC.ink")); assertTrue(body.contains("Other124.settingsInk(Fam119.current())")) }
}
