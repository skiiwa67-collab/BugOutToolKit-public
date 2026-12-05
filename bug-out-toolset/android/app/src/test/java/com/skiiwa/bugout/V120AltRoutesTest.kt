package com.skiiwa.bugout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.json.JSONObject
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
import java.util.concurrent.CountDownLatch

/** vc120 Alt Routes: davinci-alt-routes-vc120 v1 11bbce50 / v1-b 086a1cc1 / v1-c 1234258f under Saxon a9449abf (G-1..G-3), 817d7cd5 (H-1, H-2), c374f156 (C.1..C.4). */
class V120AltRoutesTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private fun md5(p: String) = java.security.MessageDigest.getInstance("MD5").digest(File("src/main/java/com/skiiwa/bugout/$p").readBytes()).joinToString("") { "%02x".format(it) }
    private val from = LatLon(10.0, 20.0); private val to = LatLon(10.0, 20.1)
    /** A straight line at [lat] from lng 20.0 to 20.1 ([n] points). */
    private fun line(lat: Double, n: Int = 101) = (0 until n).map { LatLon(lat, 20.0 + it * 0.1 / (n - 1)) }
    /** A detour: leaves the current line for the middle third at [off] degrees north. */
    private fun detour(off: Double, n: Int = 101) = (0 until n).map { i -> LatLon(if (i in n / 3..2 * n / 3) 10.0 + off else 10.0, 20.0 + i * 0.1 / (n - 1)) }
    private fun rr(path: List<LatLon>, min: Double, km: Double = 11.0, steps: Int = 5, tolls: Boolean? = false) =
        RoadRoute(path, km, min, (1..steps).map { Step("s$it", 1.0, 1.0) }, "valhalla", emptyList(), tolls = tolls)
    private val cur = rr(line(10.0), 10.0)

    /** Records every request; answers by option (read from the request JSON). */
    private class Fake(val answer: (RouteReq) -> RoadRoute?) : RoadEngine {
        override val name = "fake"; val reqs: MutableList<RouteReq> = Collections.synchronizedList(ArrayList())
        override fun route(r: RouteReq): RoadRoute? { reqs += r; return answer(r) }
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null }
    private fun kindOf(r: RouteReq) = when { r.extra.containsKey("use_tolls") -> Alt120.Kind.NO_TOLLS; r.extra.containsKey("maneuver_penalty") -> Alt120.Kind.FEWER_TURNS
        r.mode == TravelMode.SEMI && !r.hazmat && r.stops.isNotEmpty() && r.hazClasses.isEmpty() && r.extra.isEmpty() && semiTrucker -> Alt120.Kind.TRUCKER; else -> Alt120.Kind.FASTEST }
    private var semiTrucker = false
    private fun trip(e: RoadEngine, mode: TravelMode = TravelMode.ENGINE, hz: Hazmat.Trip? = null, truck: Boolean = true, verified: Boolean = false,
                     ex: List<Hazard> = emptyList(), key: String = "d1") =
        Alt120.Trip(key, from, to, mode, ex, hz, e, cur.path, cur.km, cur.min, cur.steps.size, false, truck, verified)
    private val logs: MutableList<String> = Collections.synchronizedList(ArrayList())
    private fun session() = Alt120.Session(CoroutineScope(SupervisorJob() + Dispatchers.Default)) { logs += it }
    private fun await(s: Alt120.Session, ms: Long = 5000) { val t0 = System.currentTimeMillis()
        while (s.phase == Alt120.Phase.GENERATING && System.currentTimeMillis() - t0 < ms) Thread.sleep(5)
        while (s.inFlight.get() > 0 && System.currentTimeMillis() - t0 < ms) Thread.sleep(5) }
    private fun run(e: RoadEngine, t: Alt120.Trip): Alt120.Session { val s = session(); s.trip = t; s.hasRoute = true; s.tap(1000L); await(s); return s }
    private fun json(r: RouteReq) = JSONObject(ValhallaJson.routeRequest(r))
    private fun co(r: RouteReq) = json(r).getJSONObject("costing_options").getJSONObject(json(r).getString("costing"))
    private var saved = false; private var savedSet = false
    @Before fun setUp() { Alt120.enabled = Alt120.DEFAULT; saved = ValhallaJson.truckConfirmed; savedSet = ValhallaJson.truckSet; ValhallaJson.truckSet = true }   // the app always sets it (MainActivity)
    @After fun tearDown() { Alt120.enabled = Alt120.DEFAULT; ValhallaJson.truckConfirmed = saved; ValhallaJson.truckSet = savedSet }

    // ---------- requests (G-1, v1-c rulings) ----------
    @Test fun g1OneRouterAndTheExistingRequest() { val e = Fake { null }; val t = trip(e)
        val fast = (Alt120.pre(Alt120.Kind.FASTEST, t) as Alt120.Pre.Run).req
        assertEquals(RouteReq(listOf(from, to), TravelMode.ENGINE), fast)   // the plain trip request, nothing extra
        assertEquals(Alt120.Kind.values().map { it.label }, listOf("Fastest", "No tolls", "Fewer turns", "Trucker"))
        val src = f("AltRoutes120.kt"); listOf("http", "tomtom", "TomTom", "graphhopper", "osrm", "URL(").forEach { assertFalse(it, src.contains(it)) }
        assertTrue(src.contains("e.route(r)")) }
    @Test fun noTollsSendsUseTollsZero() { val t = trip(Fake { null })
        val r = (Alt120.pre(Alt120.Kind.NO_TOLLS, t) as Alt120.Pre.Run).req; assertEquals(0, co(r).getInt("use_tolls"))
        assertFalse(co((Alt120.pre(Alt120.Kind.FASTEST, t) as Alt120.Pre.Run).req).has("use_tolls")) }
    // vc121 F-2 (v1-d 2742a40a, Saxon a760280c): AT C.1 and C.3 are replaced by AT D.1 and D.2 (V121Test).
    @Test fun c2FewerTurnsPenalty45OtherCostingUnchanged() { listOf(trip(Fake { null }), trip(Fake { null }, TravelMode.SEMI, Hazmat.Trip("p", true))).forEach { t ->
        val few = co((Alt120.pre(Alt120.Kind.FEWER_TURNS, t) as Alt120.Pre.Run).req); val fast = co((Alt120.pre(Alt120.Kind.FASTEST, t) as Alt120.Pre.Run).req)
        assertEquals(45, few.getInt("maneuver_penalty")); few.remove("maneuver_penalty"); assertEquals(fast.toString(), few.toString()) } }
    @Test fun c2FewerTurnsWithMoreManeuversIsNotOffered() { val e = Fake { r -> if (r.extra.containsKey("maneuver_penalty")) rr(detour(0.03), 11.0, steps = 9) else rr(detour(0.02), 12.0, steps = 6) }
        Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.FEWER_TURNS); val s = run(e, trip(e))
        assertEquals(1, s.cards.size); assertEquals("Fastest · Fewer turns", s.cards[0].name); assertEquals(6, s.cards[0].route!!.steps.size) }
    @Test fun c4HazmatTripCarriesHazmatOnFastestAndFewerTurns() { val e = Fake { rr(detour(0.02), 12.0) }
        run(e, trip(e, TravelMode.SEMI, Hazmat.Trip("p", true, setOf(3, 8))))
        val k = e.reqs.filter { it.extra.isEmpty() || it.extra.containsKey("maneuver_penalty") }; assertTrue(k.size >= 2)
        k.forEach { r -> val j = json(r); assertEquals("truck", j.getString("costing")); assertTrue(co(r).getBoolean("hazmat")); assertEquals(setOf(3, 8), r.hazClasses) } }
    @Test fun g2EveryAlternateCarriesTheTripsTruckHazmatAndRestrictions() { val e = Fake { rr(detour(0.02), 12.0) }
        val ex = listOf(Hazard("fire", LatLon(10.5, 20.5), 2.0)); ValhallaJson.truckConfirmed = true
        run(e, trip(e, TravelMode.SEMI, Hazmat.Trip("p", true, setOf(2)), ex = ex)); assertEquals(4, e.reqs.size)   // vc121 F-2 R1-d: No tolls runs on hazmat too
        e.reqs.forEach { r -> val o = co(r); listOf("height", "weight", "length", "axle_count").forEach { assertTrue(it, o.has(it)) }
            assertTrue(o.getBoolean("hazmat")); assertEquals(ex, r.excludes); assertTrue(json(r).has("exclude_polygons")); assertEquals(setOf(2), r.hazClasses) }
        val e2 = Fake { rr(detour(0.02), 12.0) }; run(e2, trip(e2, TravelMode.SEMI, null, ex = ex))
        e2.reqs.forEach { r -> assertEquals("truck", json(r).getString("costing")); assertTrue(co(r).has("height")); assertEquals(ex, r.excludes) } }

    // ---------- G-2 HARD / A.3b ----------
    // vc121 F-2 G-2-d (replaces vc120 G-2 HARD): FLAGGED / HIDDEN are drawn and choosable, tagged, behind one confirm.
    @Test fun a3bFlaggedOrHiddenAreChoosableBehindOneConfirm() { var used = 0
        val e = Fake { rr(detour(0.02), 12.0) }; val s = session(); s.onUse = { used++ }; s.trip = trip(e, TravelMode.SEMI, Hazmat.Trip("p", true), verified = true); s.hasRoute = true; s.tap(1000L); await(s)
        val c = s.cards.first { it.st == Alt120.St.READY }; assertEquals(AltRoutes.Show.FLAGGED, c.show); assertTrue(c.usable); assertEquals(F2.Tag.HAZMAT, c.tag)
        s.pick(c.id); assertFalse(s.use(c.id)); assertEquals(c.id, s.confirm); assertEquals(0, used); assertTrue(s.confirmUse()); assertEquals(1, used)
        val hidden = Alt120.Card(listOf(Alt120.Kind.FASTEST), Alt120.St.READY, rr(detour(0.02), 12.0), AltRoutes.Show.HIDDEN, tag = F2.Tag.TRUCK); assertTrue(hidden.usable); assertTrue(hidden.drawn)
        assertTrue(f("AltRoutes120.kt").contains("if (sel && c.usable) pill else null")) }
    @Test fun a3PreviewNeverChangesRouteUseSwapsAndClears() { var got: RoadRoute? = null; val alt = rr(detour(0.02), 12.0)
        val e = Fake { alt }; Alt120.enabled = listOf(Alt120.Kind.FASTEST); val s = session(); s.onUse = { got = it }; s.trip = trip(e); s.hasRoute = true; s.tap(1000L); await(s)
        val c = s.cards.single(); assertTrue(c.usable); val tick = s.fitTick; s.pick(c.id); assertNull(got); assertEquals(c.id, s.preview); assertEquals(tick + 1, s.fitTick)
        assertTrue(s.mapAlts().first().pv)
        assertTrue(s.use(c.id)); assertEquals(alt.path, got!!.path); assertTrue(s.cards.isEmpty()); assertTrue(s.mapAlts().isEmpty()); assertEquals(Alt120.Phase.IDLE, s.phase)
        // Close leaves the route alone
        got = null; s.tap(2000L); await(s); s.close(); assertNull(got); assertTrue(s.mapAlts().isEmpty())
        assertTrue(f("MainActivity.kt").contains("{ r -> navGood = r; roseRecenter() }")) }

    // ---------- G-3 / A.6 ----------
    @Test fun g3OneBatchPerTapNoAutoRefresh() { val e = Fake { rr(detour(0.02), 12.0) }; val s = run(e, trip(e))
        assertEquals(4, e.reqs.size); assertEquals(4, s.calls.get()); assertEquals(Alt120.Phase.RESULTS, s.phase)
        s.tap(2000L); s.tick(3000L, from, "d1"); Thread.sleep(50); assertEquals(4, e.reqs.size)   // a tap on results re-shows the sheet only
        s.tick(1000L + Alt120.EXPIRE_MS + 1, from, "d1"); assertEquals(Alt120.Phase.IDLE, s.phase); Thread.sleep(50); assertEquals(4, e.reqs.size)   // expiry clears, never refetches
        val s2 = run(e, trip(e)); s2.tick(2000L, LatLon(10.0, 20.03), "d1"); assertEquals(Alt120.Phase.IDLE, s2.phase)   // > 2 km
        val s3 = run(e, trip(e)); s3.tick(2000L, from, "d2"); assertEquals(Alt120.Phase.IDLE, s3.phase)   // new destination
        assertEquals(12, e.reqs.size)
        val src = f("AltRoutes120.kt"); assertFalse(Regex("LaunchedEffect\\([^)]*\\)\\s*\\{[^}]*tap\\(").containsMatchIn(src)) }
    @Test fun g3LogsAreScrubbed() { val e = Fake { rr(detour(0.02), 12.0) }; run(e, trip(e)); val s = session(); s.trip = trip(e); s.hasRoute = true; s.tap(1L); s.cancel()
        assertTrue(logs.isNotEmpty()); logs.forEach { m -> assertFalse(m, Regex("[0-9]+\\.[0-9]+").containsMatchIn(m)); assertFalse(m.contains("http")); assertFalse(m.contains("key")) }
        val src = f("AltRoutes120.kt"); Regex("log\\(\"([^\"]*)\"\\)").findAll(src).forEach { assertFalse(it.value, it.value.contains("lat") || it.value.contains("from") || it.value.contains("to}")) } }
    @Test fun a6CancelLeavesNothingInFlightOrDrawn() { val gate = CountDownLatch(1)
        val e = Fake { gate.await(); rr(detour(0.02), 12.0) }; val s = session(); s.trip = trip(e); s.hasRoute = true; s.tap(1000L)
        val t0 = System.currentTimeMillis(); while (s.inFlight.get() == 0 && System.currentTimeMillis() - t0 < 3000) Thread.sleep(5)
        assertEquals(1, s.inFlight.get()); assertEquals(Alt120.Phase.GENERATING, s.phase); assertEquals(Alt120.TB_GEN, s.talkback())
        s.tap(1100L)   // second tap cancels
        val t1 = System.currentTimeMillis(); while (s.inFlight.get() > 0 && System.currentTimeMillis() - t1 < 3000) Thread.sleep(5)
        assertEquals(0, s.inFlight.get()); assertEquals(Alt120.Phase.IDLE, s.phase); assertTrue(s.cards.isEmpty()); assertTrue(s.mapAlts().isEmpty())
        gate.countDown(); Thread.sleep(100); assertEquals(1, s.calls.get()); assertTrue(s.mapAlts().isEmpty()); assertEquals(Alt120.Phase.IDLE, s.phase) }
    @Test fun timeoutIsTenSecondsPerOption() { assertEquals(10_000L, Alt120.TIMEOUT_MS); assertTrue(f("AltRoutes120.kt").contains("withTimeoutOrNull(TIMEOUT_MS)")) }

    // ---------- A4 edge cases / A.4 texts ----------
    @Test fun a4SameAsCurrentDisabledNotDrawn() { val e = Fake { r -> if (r.extra.isEmpty()) rr(line(10.0), 10.0) else rr(detour(0.02), 12.0) }
        Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.NO_TOLLS); val s = run(e, trip(e))
        val same = s.cards.first { it.kind == Alt120.Kind.FASTEST }; assertEquals(Alt120.St.SAME, same.st); assertEquals("Same as current", same.text); assertFalse(same.drawn)
        assertEquals(1, s.mapAlts().size) }
    @Test fun a4MatchingOptionsMerge() { val e = Fake { rr(detour(0.02), 12.0) }; Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.NO_TOLLS); val s = run(e, trip(e))
        // vc124 M.2 (Saxon 93a7d450): No tolls never shares a card; identical to Fastest it reads "Same as Fastest" (was merged "Fastest · No tolls")
        assertEquals(2, s.cards.size); assertEquals("Fastest", s.cards[0].name); assertEquals(Alt120.St.SAME_F124, s.cards[1].st); assertEquals("Same as Fastest", s.cards[1].text) }
    @Test fun a4AllDuplicatesNoBetterRoutes() { val e = Fake { rr(line(10.0), 10.0) }; val s = run(e, trip(e))
        assertEquals(Alt120.NONE, s.note); assertEquals("No better routes found", Alt120.NONE); assertEquals(Alt120.Phase.IDLE, s.phase); assertTrue(s.mapAlts().isEmpty()) }
    @Test fun a4FailureAndRetryRerunsOnlyThatOption() { var fail = true
        val e = Fake { r -> if (r.extra.containsKey("use_tolls") && fail) null else if (r.extra.containsKey("use_tolls")) rr(detour(0.04), 14.0) else rr(detour(0.02), 12.0) }
        Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.NO_TOLLS); val s = run(e, trip(e))
        val c = s.cards.first { it.kind == Alt120.Kind.NO_TOLLS }; assertEquals(Alt120.St.FAILED, c.st); assertEquals("Couldn't get this route · Retry", c.text)
        fail = false; val n = e.reqs.size; s.retry(Alt120.Kind.NO_TOLLS); val t0 = System.currentTimeMillis()
        while (s.cards.any { it.st == Alt120.St.LOADING } && System.currentTimeMillis() - t0 < 3000) Thread.sleep(5)
        assertEquals(n + 1, e.reqs.size); assertTrue(e.reqs.last().extra.containsKey("use_tolls")); assertEquals(Alt120.St.READY, s.cards.first { it.kind == Alt120.Kind.NO_TOLLS }.st) }
    @Test fun a4NoRouterNeedsConnection() { val s = session(); s.trip = trip(Fake { null }).copy(engine = StraightLineFallback); s.hasRoute = true; s.tap(1L)
        assertEquals(Alt120.OFFLINE, s.note); assertEquals("Alternates need a connection", Alt120.OFFLINE); assertEquals(0, s.calls.get()) }
    @Test fun noRouteTapOpensSearch() { var opened = 0; val s = session(); s.onSearch = { opened++ }; s.tap(1L)
        assertEquals(1, opened); assertEquals(0, s.calls.get()); assertEquals("Alt routes, unavailable, set a destination", s.talkback()) }
    @Test fun cardDeltas() { assertEquals("+4 min", Alt120.etaDelta(4.2)); assertEquals("−2 min", Alt120.etaDelta(-2.4)); assertEquals("Same time", Alt120.etaDelta(0.3))   /* vc124 M.3 */
        assertEquals(Alt120.HEADER, "Alternate routes"); assertEquals(Alt120.CURRENT, "Current"); assertEquals(Alt120.USE, "Use this route"); assertEquals("Alt routes, 3 options", Alt120.tbResults(3)) }

    // ---------- look: A.2 / A.5 / callout ----------
    private fun lab(hex: String): DoubleArray { val c = hex.removePrefix("#").toLong(16)
        fun lin(v: Long) = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        val r = lin(c shr 16 and 255); val g = lin(c shr 8 and 255); val b = lin(c and 255)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047; val y = 0.2126 * r + 0.7152 * g + 0.0722 * b; val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
        fun ff(t: Double) = if (t > 0.008856) Math.cbrt(t) else 7.787 * t + 16.0 / 116
        return doubleArrayOf(116 * ff(y) - 16, 500 * (ff(x) - ff(y)), 200 * (ff(y) - ff(z))) }
    private fun dE(a: String, b: String) = lab(a).zip(lab(b)).sumOf { (p, q) -> (p - q) * (p - q) }.let(Math::sqrt)
    @Test fun a2ColourDashWidth() { Fam119.F.values().forEach { fm -> assertTrue("$fm", dE(Alt120.lineColor(fm), Fam119.core(fm)) >= 15) }
        assertEquals("#5A6270", Alt120.lineColor(Fam119.F.LIGHT)); assertEquals("#9AA4B2", Alt120.lineColor(Fam119.F.DARK)); assertEquals("#D9B98C", Alt120.lineColor(Fam119.F.NIGHT))
        assertEquals(4, Alt120.Kind.values().map { it.dash }.toSet().size)
        assertEquals(listOf(listOf(2f, 1.5f), listOf(1f, 1f), listOf(4f, 1.5f), listOf(3f, 1f, 1f, 1f)), Alt120.Kind.values().map { it.dash })
        val core = RouteWidth.STOPS.getValue(RouteClass.NAV); val a = Alt120.widths(false); val p = Alt120.widths(true)
        core.indices.forEach { i -> assertTrue(a[i].second < core[i].second); assertTrue(p[i].second <= core[i].second); assertTrue(p[i].second > a[i].second) }   // vc123 v1-b: preview = solid at the core width
        val rl = f("RouteLayers.kt"); assertTrue(rl.indexOf("a120case") in 1 until rl.indexOf("-rim\""))   // alternates drawn before (below) the active route layers
        assertTrue(rl.indexOf("listOf(0, 1).forEach") < rl.indexOf("-a120\${k.code}\$pv")) }  // pv 1 added after pv 0 = above the other alternates
    @Test fun a5Contrast() { Fam119.F.values().forEach { fm -> val p = Alt120.pill(fm); assertTrue("$fm pill", SheetClose119.cr(p.text, p.fill) >= 4.5)
        assertTrue("$fm casing", SheetClose119.cr(Alt120.argb(Alt120.lineColor(fm)), Alt120.argb(Alt120.casing(fm))) >= 3.0) }
        assertEquals(0xFF0072B2, Alt120.ring(Fam119.F.LIGHT)); assertEquals(0xFFFFF6C4, Alt120.ring(Fam119.F.DARK)); assertEquals(0xFF6FA0FF, Alt120.ring(Fam119.F.NIGHT)) }
    @Test fun calloutAtTheFurthestPointWithSwatchPreviewWins() { val path = detour(0.02)
        val sp = Alt120.spot(path, cur.path); assertTrue(sp in 0.33..0.67)
        val e = Fake { r -> if (r.extra.containsKey("use_tolls")) rr(detour(0.04), 14.0) else rr(detour(0.02), 12.0) }
        Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.NO_TOLLS); val s = run(e, trip(e))
        val nt = s.cards.first { it.kind == Alt120.Kind.NO_TOLLS }; assertEquals("No tolls +4 min", nt.callout)
        s.pick(nt.id); val m = s.mapAlts(); assertEquals(nt.id, m.first().id); assertEquals("T120", m.first().dash); assertEquals(nt.spot, m.first().spot!!, 1e-9)
        assertEquals(nt.spot, AltRoutes.spotsNear(nt.spot).first(), 1e-9); assertEquals(24f, Alt120.SWATCH_DP)
        assertTrue(f("AltRoutes.kt").contains("AltSwatch120(k, k?.let { Color(Alt120.argb(RouteCol123.icon(it, Fam119.current()))) } ?: fg)")) }   // vc123 K.1: option-colour swatch

    // ---------- placement (v1-b) / H-1 / H-2 ----------
    @Test fun a1bAltButtonTwelveUnderTheTabSameSizeAsSearch() { listOf(360f, 411f, 480f).forEach { w -> listOf(1.0f, 1.3f).forEach { fs -> listOf(false, true).forEach { layers ->
        val top = 24f + 56f * fs + 12f; val st = Alt120.stack(top, layers = layers)
        assertEquals(12f, st.altTop - st.tabBottom, 1f); assertEquals(st.searchBottom - st.searchTop, st.altBottom - st.altTop, 0.01f); assertTrue(st.altBottom - st.altTop >= 48f)
        // A.1-c / H-2: the rail band starts ≥ 12dp below the Alt button, at the largest banner too
        val (bt, _) = MapRail119.band(st.altBottom, null, w * 2.15f - NavSpec.PEEK_DP - 48f); assertTrue(bt - st.altBottom >= 12f) } } }
        val d = f("Declutter95.kt"); val i = d.indexOf("\"map:toolsTab\""); val j = d.indexOf("AltRoutesBtn120(open, { onOpen(false) })")
        assertTrue(i > 0 && j > i); assertTrue(d.contains("Spacer(Modifier.height((Alt120.GAP_BELOW_TAB_DP - 8f).dp))"))
        assertTrue(f("Land.kt").contains("if (it == \"Search\") AltRoutesBtn120(false, {}) }")) }
    @Test fun h2LargestBannerRailStillBelow() { val fs = 1.3f; val bannerBottom = 24f + (56f + 12f) * fs + 2 * 22f * fs + 16f   // largest turn banner at 360dp, font 1.3
        val st = Alt120.stack(bannerBottom + 8f); val (bt, bb) = MapRail119.band(st.altBottom, null, 360f * 2.15f - NavSpec.PEEK_DP - 48f)
        assertTrue(st.searchTop > bannerBottom); assertTrue(bt >= st.altBottom + 12f); assertTrue(bb > bt)
        assertTrue(f("MapRail119.kt").contains("KeepOut.rects")) }   // the rail reads the stack keep-out, so the taller stack moves it down
    @Test fun a1dOpenPanelAboveButtonTapConsumedNoRequest() { var closed = 0; val e = Fake { rr(detour(0.02), 12.0) }
        val keep = Alt120.session.trip; Alt120.session.trip = trip(e); Alt120.session.hasRoute = true
        try { Alt120.tapWithPanel(true) { closed++ }; Thread.sleep(50); assertEquals(1, closed); assertEquals(0, e.reqs.size); assertEquals(Alt120.Phase.IDLE, Alt120.session.phase) }
        finally { Alt120.session.trip = keep; Alt120.session.hasRoute = false }
        assertTrue(f("Declutter95.kt").contains("AnimatedVisibility(open, Modifier.zIndex(1f),")) }
    @Test fun settingsDefaultAllFour() { assertEquals(Alt120.Kind.values().toList(), Alt120.decode(null)); assertEquals("FTWK", Alt120.encode(Alt120.DEFAULT))
        assertEquals(listOf(Alt120.Kind.FASTEST, Alt120.Kind.TRUCKER), Alt120.decode("FK")); assertTrue(f("MainActivity.kt").contains("AltRoutesSettings120()")) }

    // ---------- locks ----------
    @Test fun locksAndAppMinimal() { assertEquals("81fda9b9e546a4ffd9151482b96c5e92", md5("RoseTap.kt")); assertEquals("b3963f6640c2c7ec2b2d86bd70355f6c", md5("GpsHub.kt"))
        assertEquals("3bbde37634f1c3401e94d0437272c4b7", md5("Pip.kt")); assertEquals("17f4b0cfc61134930b09036688b9c3a3", md5("PipPlan96.kt"))
        val m = f("MainActivity.kt"); assertEquals(1, Regex("Alt120Host\\(").findAll(m).count()); assertFalse(m.contains("Alt120.draw(")); assertTrue(f("MapView.kt").contains("val alts = Alt120.draw(alts)"))
        assertFalse(f("AltRoutes120.kt").contains("GpsHub.")) }
}
