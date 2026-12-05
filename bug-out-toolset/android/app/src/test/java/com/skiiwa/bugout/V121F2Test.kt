package com.skiiwa.bugout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Collections

/** vc121 F-2 warn-and-confirm: Da Vinci v1-d 2742a40a (D.1-D.4, replacing C.1/C.3), copy f292f7bd, Saxon gate a760280c (E-1..E-4). Synthetic data only. */
class V121F2Test {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private val from = LatLon(10.0, 20.0); private val to = LatLon(10.0, 20.1)
    private fun line(lat: Double, n: Int = 101) = (0 until n).map { LatLon(lat, 20.0 + it * 0.1 / (n - 1)) }
    private fun detour(off: Double, n: Int = 101) = (0 until n).map { i -> LatLon(if (i in n / 3..2 * n / 3) 10.0 + off else 10.0, 20.0 + i * 0.1 / (n - 1)) }
    private fun rr(path: List<LatLon>, min: Double, km: Double = 11.0, steps: Int = 5) =
        RoadRoute(path, km, min, (1..steps).map { Step("s$it", 1.0, 1.0) }, "valhalla", emptyList(), tolls = false)
    private val cur = rr(line(10.0), 10.0)
    private class Fake(val answer: (RouteReq) -> RoadRoute?) : RoadEngine {
        override val name = "fake"; val reqs: MutableList<RouteReq> = Collections.synchronizedList(ArrayList())
        override fun route(r: RouteReq): RoadRoute? { reqs += r; return answer(r) }
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null }
    private fun trip(e: RoadEngine, mode: TravelMode = TravelMode.ENGINE, hz: Hazmat.Trip? = null, truck: Boolean = true, verified: Boolean = false, key: String = "d1") =
        Alt120.Trip(key, from, to, mode, emptyList(), hz, e, cur.path, cur.km, cur.min, cur.steps.size, false, truck, verified)
    private val logs: MutableList<String> = Collections.synchronizedList(ArrayList())
    private fun session() = Alt120.Session(CoroutineScope(SupervisorJob() + Dispatchers.Default)) { logs += it }
    private fun await(s: Alt120.Session, ms: Long = 5000) { val t0 = System.currentTimeMillis()
        while (s.phase == Alt120.Phase.GENERATING && System.currentTimeMillis() - t0 < ms) Thread.sleep(5)
        while (s.inFlight.get() > 0 && System.currentTimeMillis() - t0 < ms) Thread.sleep(5) }
    private fun run(s: Alt120.Session, t: Alt120.Trip, now: Long = 1000L): Alt120.Session { s.trip = t; s.hasRoute = true; s.tap(now); await(s); return s }
    private fun json(r: RouteReq) = JSONObject(ValhallaJson.routeRequest(r))
    private fun co(r: RouteReq) = json(r).getJSONObject("costing_options").getJSONObject(json(r).getString("costing"))
    private val hz = Hazmat.Trip("p", true, setOf(3))
    /** Each option its own detour, so nothing merges. */
    private val byKind = { r: RouteReq -> when { r.extra.containsKey("use_tolls") -> rr(detour(0.03), 12.0); r.extra.containsKey("maneuver_penalty") -> rr(detour(0.04), 13.0)
        r.mode == TravelMode.ENGINE && !r.hazmat -> rr(detour(0.05), 11.5); else -> rr(detour(0.02), 12.0) } }
    private var saved = false; private var savedSet = false
    @Before fun setUp() { Alt120.enabled = Alt120.DEFAULT; saved = ValhallaJson.truckConfirmed; savedSet = ValhallaJson.truckSet; ValhallaJson.truckSet = true }
    @After fun tearDown() { Alt120.enabled = Alt120.DEFAULT; ValhallaJson.truckConfirmed = saved; ValhallaJson.truckSet = savedSet }

    /** D.1: hazmat trip, No tolls enabled; the request carries hazmat costing + use_tolls=0; the card shows the hazmat tag. */
    @Test fun d1HazmatNoTollsRunsHazmatPlusNoTollsAndIsTagged() { val e = Fake(byKind); Alt120.enabled = listOf(Alt120.Kind.NO_TOLLS)
        val t = trip(e, TravelMode.SEMI, hz); val r = (Alt120.pre(Alt120.Kind.NO_TOLLS, t) as Alt120.Pre.Run).req
        assertEquals("truck", json(r).getString("costing")); assertTrue(co(r).getBoolean("hazmat")); assertEquals(0, co(r).getInt("use_tolls")); assertEquals(setOf(3), r.hazClasses)
        val s = run(session(), t); assertEquals(1, e.reqs.size); val c = s.cards.single()
        assertEquals(Alt120.St.READY, c.st); assertTrue(c.usable); assertEquals(F2.Tag.HAZMAT, c.tag); assertEquals("⚠ Not checked for hazmat", c.tag!!.text)
        assertEquals(listOf(c.eta, c.dist).joinToString(" · "), c.text)   // deltas stay; the tag sits under them
        assertTrue(c.callout.startsWith("⚠ No tolls")) }
    /** D.2 + E-2: Trucker with no profile runs a car route, tagged no-size, named "Trucker (car route)"; the link opens Settings (truck profile). */
    @Test fun d2TruckerWithoutProfileRunsACarRouteWithTheNoSizeTag() { val e = Fake(byKind); Alt120.enabled = listOf(Alt120.Kind.TRUCKER); var opened = 0
        val t = trip(e, TravelMode.SEMI, null, truck = false); val r = (Alt120.pre(Alt120.Kind.TRUCKER, t) as Alt120.Pre.Run).req
        assertEquals(TravelMode.ENGINE, r.mode); assertEquals("auto", json(r).getString("costing")); assertFalse(json(r).toString().contains("\"height\""))
        val s = session(); s.onTruck = { opened++ }; run(s, t); val c = s.cards.single()
        assertEquals(F2.Tag.NO_SIZE, c.tag); assertEquals("⚠ Car route · no truck size", c.tag!!.text); assertTrue(c.car); assertTrue(c.usable)
        assertEquals("Trucker (car route)", c.name); assertTrue(c.callout.startsWith("⚠ Trucker (car route) "))
        assertEquals("Set truck size", F2.SET_TRUCK); val src = f("AltRoutes120.kt"); val ui = f("F2Confirm121.kt")
        assertTrue(src.contains("if (c.car && c.st == Alt120.St.READY) ({ s.close(); s.onTruck() }) else null"))
        assertTrue(ui.contains("fun F2TruckLink121(onClick: () -> Unit) = Box(Modifier.heightIn(min = F2.BTN_MIN_DP.dp).widthIn(min = F2.BTN_MIN_DP.dp)"))
        assertTrue(f("MainActivity.kt").contains("SettingsNav.next = Area.Routing.route; screen = Screen.SETTINGS } }   // vc120"))
        // all four on, no profile: every option runs (no hard block); Trucker is a car request
        Alt120.enabled = Alt120.DEFAULT; val e2 = Fake(byKind); run(session(), trip(e2, truck = false)); assertEquals(4, e2.reqs.size)
        assertTrue(e2.reqs.none { it.mode == TravelMode.SEMI }) }
    /** D.3 + E-3: one confirm per tagged route, none for untagged; Cancel/Back keep the route; Use swaps; once per route until the trip or destination changes. */
    @Test fun d3OneConfirmForTaggedNoneForUntagged() { var got: RoadRoute? = null; val e = Fake(byKind); Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.NO_TOLLS)
        val s = session(); s.onUse = { got = it }; run(s, trip(e, TravelMode.SEMI, hz))
        val fast = s.cards.first { Alt120.Kind.FASTEST in it.kinds }; val nt = s.cards.first { Alt120.Kind.NO_TOLLS in it.kinds }
        assertNull(fast.tag); assertNotNull(nt.tag)
        s.pick(nt.id); assertFalse(s.use(nt.id)); assertEquals(nt.id, s.confirm); assertNull(got)
        s.cancelConfirm(); assertNull(s.confirm); assertNull(got); assertEquals(2, s.cards.size); assertEquals(nt.id, s.preview)   // Cancel: unchanged
        assertFalse(s.use(nt.id)); assertEquals(nt.id, s.confirm)                                                                   // asks again (not confirmed)
        assertTrue(s.confirmUse()); assertEquals(nt.route!!.path, got!!.path); assertNull(s.confirm); assertTrue(s.cards.isEmpty())
        assertTrue(logs.any { it.startsWith("alternates: use alt120:no_tolls tag HAZMAT at ") || it.contains("tag HAZMAT") })
        // once per route: same alternate again this trip swaps without asking
        got = null; run(s, trip(e, TravelMode.SEMI, hz), 2000L); s.tick(2001L, null, "d1"); val again = s.cards.first { Alt120.Kind.NO_TOLLS in it.kinds }
        assertTrue(s.use(again.id)); assertNull(s.confirm); assertNotNull(got)
        // E-3: destination changes -> asks again
        got = null; s.tick(3000L, null, "d2"); run(s, trip(e, TravelMode.SEMI, hz, key = "d2"), 3001L); val n2 = s.cards.first { Alt120.Kind.NO_TOLLS in it.kinds }
        assertFalse(s.use(n2.id)); assertEquals(n2.id, s.confirm); s.cancelConfirm()
        // trip ended (key null) -> asks again
        assertTrue(s.confirmUse().not()); s.use(n2.id); s.confirmUse(); s.tick(4000L, null, null); run(s, trip(e, TravelMode.SEMI, hz, key = "d2"), 4001L)
        val n3 = s.cards.first { Alt120.Kind.NO_TOLLS in it.kinds }; assertFalse(s.use(n3.id)); s.cancelConfirm()
        // untagged swaps at once
        got = null; val f2 = s.cards.first { Alt120.Kind.FASTEST in it.kinds }; assertTrue(s.use(f2.id)); assertNull(s.confirm); assertNotNull(got)
        // Back cancels (host BackHandler and the Dialog's onDismissRequest); no timer
        val src = f("AltRoutes120.kt"); val ui = f("F2Confirm121.kt")
        assertTrue(src.contains("BackHandler { if (s.confirm != null) s.cancelConfirm() else s.close() }"))
        assertTrue(src.contains("F2Confirm121Dialog(t, { s.cancelConfirm() }, { s.confirmUse() })"))
        assertTrue(ui.contains("Dialog(onDismissRequest = onCancel)")); listOf("delay(", "Timer", "countdown").forEach { assertFalse(it, ui.contains(it)) } }
    /** D.3 layout: Cancel left with default focus, Use right; copy f292f7bd. */
    @Test fun d3DialogCopyAndOrder() { val ui = f("F2Confirm121.kt")
        assertEquals("Not checked for your load. Use anyway?", F2.TITLE); assertEquals("Cancel", F2.CANCEL); assertEquals("Use", F2.USE)
        assertEquals("Hazmat limits may apply.", F2.Tag.HAZMAT.body); assertEquals("Truck limits not checked.", F2.Tag.NO_SIZE.body); assertEquals("Truck limits may apply.", F2.Tag.TRUCK.body)
        val c = ui.indexOf("testTag(\"alt120:confirm:cancel\")"); val u = ui.indexOf("testTag(\"alt120:confirm:use\")"); assertTrue(c in 1 until u)
        assertTrue(ui.substring(ui.indexOf("Arrangement.SpaceBetween"), c).contains(".focusRequester(focus)")); assertTrue(ui.contains("focus.requestFocus()")) }
    /** D.4 + E-1: tag ≥9.29 (black on amber 16sp), buttons ≥48dp (dp, so font 1.3 can't shrink them), outline ≥3:1 in every layersSkin theme. */
    @Test fun d4ContrastTargetsAndOutlineEveryTheme() {
        val tag = SheetClose119.cr(F2.TAG_INK, F2.AMBER); assertTrue("tag $tag", tag >= F2.TAG_MIN_CR); assertEquals(9.32, tag, 0.01); assertEquals(16, F2.TAG_SP)
        assertTrue(F2.BTN_MIN_DP >= 48f); val ui = f("F2Confirm121.kt"); assertEquals(3, Regex("heightIn\\(min = F2.BTN_MIN_DP.dp\\)").findAll(ui).count())
        assertEquals(2f, F2.OUTLINE_DP, 0f)
        val dir = File("src/main/assets/themes"); val themes = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok; assertTrue(themes.size >= 5)
        themes.forEach { t -> val k = SheetClose119.skinOf(t); val fam = Fam119.of(t); val o = F2.outline(fam, k.surf)
            assertTrue("${t.file} outline ${SheetClose119.cr(o, k.surf)}", SheetClose119.cr(o, k.surf) >= F2.OUTLINE_MIN_CR)
            assertTrue("${t.file} pill ink", SheetClose119.cr(k.text, k.surf) >= 4.5)
            if (fam == Fam119.F.LIGHT) assertEquals(0xFFB5762A, o) else assertEquals(0xFFE69F00, o) } }
    /** E-4 + the every-class rule: no tagged-class route ever shows an untagged card (hazmat, hazmat No tolls, truck limits, no truck size). */
    @Test fun e4EveryTaggedClassIsTagged() {
        // the rule table, exhaustively
        Alt120.Kind.values().forEach { k -> listOf(false, true).forEach { h -> listOf(false, true).forEach { car -> listOf(false, true).forEach { rs ->
            listOf(false, true).forEach { hh -> listOf(false, true).forEach { th ->
                val tagged = rs || hh || th || car || (k == Alt120.Kind.NO_TOLLS && h); val t = F2.tag(k, h, car, rs, hh, th)
                assertEquals("$k h=$h car=$car rs=$rs hh=$hh th=$th", tagged, t != null)
                if (th && !hh) assertEquals(F2.Tag.TRUCK, t) } } } } } }
        assertEquals("⚠ Not checked for truck limits", F2.Tag.TRUCK.text)
        // end to end through resolve: hazmat (verified main), hazmat No tolls, no truck size
        val e1 = Fake(byKind); run(session(), trip(e1, TravelMode.SEMI, hz, verified = true)).cards.filter { it.st == Alt120.St.READY }.also { assertTrue(it.isNotEmpty()) }
            .forEach { assertEquals(it.name, F2.Tag.HAZMAT, it.tag) }
        val e2 = Fake(byKind); Alt120.enabled = listOf(Alt120.Kind.NO_TOLLS); assertEquals(F2.Tag.HAZMAT, run(session(), trip(e2, TravelMode.SEMI, hz)).cards.single().tag)
        val e3 = Fake(byKind); Alt120.enabled = listOf(Alt120.Kind.TRUCKER); assertEquals(F2.Tag.NO_SIZE, run(session(), trip(e3, truck = false)).cards.single().tag)
        // truck limits: a restricted (non-CHOOSABLE) route on a profile-saved, non-hazmat truck trip
        assertEquals(F2.Tag.TRUCK, F2.tag(Alt120.Kind.TRUCKER, false, false, true, false, false))
        assertTrue(f("AltRoutes120.kt").contains("F2.tag(k, hzOn, car, show != AltRoutes.Show.CHOOSABLE, (hzOn && o.hazmat != null) || t.verified, o.truckBreak != null)"))
        // merges keep the worse tag and never drop one
        assertEquals(F2.Tag.HAZMAT, F2.worse(null, F2.Tag.HAZMAT)); assertEquals(F2.Tag.HAZMAT, F2.worse(F2.Tag.NO_SIZE, F2.Tag.HAZMAT)); assertEquals(F2.Tag.TRUCK, F2.worse(F2.Tag.TRUCK, F2.Tag.NO_SIZE))
        // the card shows the tag whenever it has one (READY)
        assertTrue(f("AltRoutes120.kt").contains("{ s.use(c.id) }, c.tag.takeIf { c.st == Alt120.St.READY },")) }
    /** Hazmat costing stays on by default; nothing switches without a tap. */
    @Test fun nothingSwitchesWithoutATap() { var used = 0; val e = Fake(byKind); val s = session(); s.onUse = { used++ }; run(s, trip(e, TravelMode.SEMI, hz))
        s.cards.forEach { s.pick(it.id) }; s.tick(5000L, null, "d1"); assertEquals(0, used); assertNull(s.confirm)
        assertTrue(e.reqs.filter { it.mode == TravelMode.SEMI }.all { co(it).getBoolean("hazmat") }) }
}
