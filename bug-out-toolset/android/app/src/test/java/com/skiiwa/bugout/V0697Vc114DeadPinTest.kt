package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc114 dead pin (merged Ada + Saxon pre-read e9318404 + Tycho/Skippy/Helios/Tinkabot/FDS). Pure JVM, synthetic distances only. */
class V0697Vc114DeadPinTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun run(fs: List<Arrive.Fix>) = fs.fold(Arrive.State()) { s, f -> Arrive.step(s, f) }
    private fun parked(d: (Int) -> Double, acc: Double? = 8.0, n: Int = 60) = (0 until n).map { Arrive.Fix(it * 1000L, d(it), 0.0, acc, it * 1000L) }

    // ---- RC3 / D1 hardened (Saxon §5) ----
    @Test fun pinAtYourFeetNeverSelfArrives() = assertNull(run(parked({ 0.0 })).done)                       // start inside, 60 s parked
    @Test fun navigateHereOnYouNoDoneFor60s() = assertNull(run(parked({ 3.0 }, 5.0)).done)                 // E5
    @Test fun jitterAround50mNeverArms() { val s = run(parked({ if (it % 2 == 0) 52.0 else 45.0 })); assertNull(s.done); assertFalse(s.armed) }   // probe p2
    @Test fun rawHopDoesNotArm() = assertNull(run(parked({ listOf(10.0, 95.0, 10.0)[minOf(it, 2)] }, 45.0)).done)   // probe p4
    @Test fun oneFixPast100mDoesNotArm() { val s = run(parked({ if (it == 5) 160.0 else 10.0 }, 10.0)); assertNull(s.done); assertFalse(s.armed) }
    @Test fun twoFixesUnder3sApartDoNotArm() { val f = listOf(Arrive.Fix(0, 160.0, 0.0, 10.0, 0), Arrive.Fix(1000, 160.0, 0.0, 10.0, 1000)); assertFalse(run(f).armed) }
    @Test fun twoDistinctFixes3sApartArm() { val f = listOf(Arrive.Fix(0, 160.0, 0.0, 10.0, 0), Arrive.Fix(3000, 150.0, 0.0, 10.0, 3000)); assertTrue(run(f).armed) }
    @Test fun sameFixReSteppedByTheTimerDoesNotArm() { val f = (0..9).map { Arrive.Fix(it * 1000L, 300.0, 0.0, 5.0, 0L) }; assertFalse(run(f).armed) }
    @Test fun poorAccuracyDoesNotArm() { assertFalse(Arrive.armOk(Arrive.Fix(0, 120.0, 0.0, 80.0))); assertTrue(Arrive.armOk(Arrive.Fix(0, 120.0, 0.0, 30.0))); assertTrue(Arrive.armOk(Arrive.Fix(0, 120.0, 0.0, null))) }
    @Test fun normalApproachStillArrives() { val out = mutableListOf<Arrive.Fix>(); var t = 0L; var x = -800.0
        while (x < 0) { out += Arrive.Fix(t, Math.abs(x), 30.0, 8.0, t); x += 13.4; t += 1000 }; repeat(10) { out += Arrive.Fix(t, 0.0, 0.0, 8.0, t); t += 1000 }
        assertEquals(Arrive.Outcome.ARRIVED, run(out).done) }
    @Test fun noArrivalBeforeARoadRoute() { assertTrue(src("Arrive.kt").contains("Arrive.routeReady)")); assertTrue(m.contains("Arrive.routeReady = RoadOnly.isRoad(navRoute)")) }

    // ---- E1: measure to the pin ----
    @Test fun offRoadPin400mPastRoadEndNeverArrivesAtRoadEnd() { val pin = LatLon(40.0, -100.0); val end = LatLon(40.0036, -100.0)   // ~400 m
        assertTrue(Arrive.distM(end, pin, end) > 390.0) }
    @Test fun routeEndCountsOnlyWhenItIsThePin() { val pin = LatLon(40.0, -100.0); val end = LatLon(40.0003, -100.0)   // ~33 m
        assertEquals(0.0, Arrive.distM(end, pin, end), 0.5) }

    // ---- F4: 1 s stepping ----
    @Test fun arrivalStepsEverySecond() { val a = src("Arrive.kt"); assertTrue(a.contains("kotlinx.coroutines.delay(1_000)")); assertFalse(a.contains("nowMs / 1000")) }

    // ---- Saxon §4: keep MY PIN on a true arrival, End/X unchanged, arr90 reset ----
    @Test fun keepRule() { assertTrue(PinKeep.keep(false, true, "MY PIN")); assertFalse(PinKeep.keep(false, false, "MY PIN"))   // End / X
        assertFalse(PinKeep.keep(false, true, "Rally point")); assertTrue(PinKeep.keep(true, false, "Rally point")) }               // other dest / E2 forced
    @Test fun keepWired() { val a = src("Arrive.kt"); assertTrue(a.contains("Arrive.arriving = true; try { i.onDone(o) } finally { Arrive.arriving = false }"))
        assertTrue(m.contains("PinKeep.keep(keepOnce[0], Arrive.arriving, navLabel)")); assertTrue(m.contains("pinHeldKey = PinReach.key(kept)"))
        assertTrue(m.contains("fun navigateHere(ll: LatLon? = null) { arr90 = Arrive.State();")) }
    private fun approach(): List<Arrive.Fix> { val out = mutableListOf<Arrive.Fix>(); var t = 0L; var x = -800.0
        while (x < 0) { out += Arrive.Fix(t, Math.abs(x), 30.0, 8.0, t); x += 13.4; t += 1000 }; repeat(10) { out += Arrive.Fix(t, 0.0, 0.0, 8.0, t); t += 1000 }; return out }
    @Test fun keptPinReArrives() {   // MF6: behavioural. Arrive -> pin kept (held) -> Navigate here resets arr90 -> a second approach arrives again.
        val first = run(approach()); assertEquals(Arrive.Outcome.ARRIVED, first.done); assertTrue(PinKeep.keep(false, true, "MY PIN"))
        assertEquals(first, Arrive.step(first, Arrive.Fix(99_000, 500.0, 30.0, 8.0, 99_000)))   // latched: the old state never re-fires
        assertEquals(Arrive.Outcome.ARRIVED, approach().fold(Arrive.State()) { s, f -> Arrive.step(s, f) }.done) }   // navigateHere's Arrive.State()

    // ---- E2: Semi cold start ends guidance, keeps the pin, says so ----
    @Test fun semiColdStartKeepsPin() { assertTrue(m.contains("Hazmat.Restore.End) { keepOnce[0] = true; endNav(); hzEnded = true"))
        assertEquals(Hazmat.Restore.End, Hazmat.restore(LatLon(40.0, -100.0), null, true)) }

    // ---- RC4 / dPlan helper (Saxon §3) ----
    @Test fun rerouteCleared() {
        assertFalse(RerouteNotice.cleared(true, 4, 4, 9, 9))   // nothing done yet
        assertTrue(RerouteNotice.cleared(true, 5, 4, 10, 9))   // equal Plan + equal Pair recomputed: counters still move
        assertFalse(RerouteNotice.cleared(true, 4, 4, 10, 9))  // plan (null -> null) still pending in BUG_OUT ...
        assertTrue(RerouteNotice.cleared(false, 4, 4, 10, 9))  // ... ignored outside BUG_OUT
        assertTrue(m.contains("{ value = v; sampleGen++ }")); assertTrue(m.contains("{ value = v; planGen++ }")); assertTrue(m.contains("modeSnap = Triple(planGen, sampleGen, famRouting)"))
        assertFalse(m.contains("dPlan !== snap.first")); assertFalse(m.contains("roadSample !== snap.second")) }

    // ---- E3 / E4: never silent, real reason, no raw text ----
    @Test fun routeErrMapping() { assertEquals(RouteErr.Kind.OFF_MAP, RouteErr.kind("171", false)); assertEquals(RouteErr.Kind.AVOIDED, RouteErr.kind("442", true))
        assertEquals(RouteErr.Kind.NO_PATH, RouteErr.kind("442", false)); assertNull(RouteErr.kind(null, true))
        assertEquals("442", RouteErr.code(RuntimeException("{\"error_code\":442,\"error\":\"No path could be found for input\",\"loc\":\"40.123,-100.456\"}")))
        assertEquals("171", RouteErr.code(RuntimeException("No suitable edges near location 40.123,-100.456")))
        assertEquals("IllegalStateException", RouteErr.code(IllegalStateException("at 40.123,-100.456"))) }
    @Test fun reasonsShown() { assertEquals(RoadOnly.WAITING_GPS, RoadOnly.reason(true, null, false, hasStart = false))
        assertTrue(RoadOnly.reason(true, null, false, why = RouteErr.Kind.AVOIDED)!!.contains("avoided area"))
        assertEquals(NoRoute.Reason.AVOIDED, NoRoute.reason(true, true, RouteErr.Kind.AVOIDED)); assertEquals(NoRoute.Reason.OFF_MAP, NoRoute.reason(true, true, RouteErr.Kind.OFF_MAP))
        assertEquals(NoRoute.Reason.OFFLINE, NoRoute.reason(false, true, RouteErr.Kind.AVOIDED))
        val r = src("RoutingAndroid.kt"); assertFalse(r.contains("route failed: \${it.message}")); assertTrue(m.contains("catch (e: Exception) { RouteErr.last = RouteErr.code(e); null }")) }

    // ---- FDS: drop only the covering area, both paths, and name it ----
    @Test fun excludeDropsOnlyCoveringArea() { val pin = LatLon(40.0, -100.0); val start = LatLon(40.2, -100.0)
        val onPin = Hazard("DRILL · Fire A", pin, 1.0); val elsewhere = Hazard("Flood B", LatLon(40.1, -100.0), 1.0); val onStart = Hazard("Smoke C", start, 0.5)
        assertEquals(listOf(elsewhere), Exclude.routable(listOf(onPin, elsewhere, onStart), start, pin))
        assertEquals(listOf(onPin, onStart), Exclude.covering(listOf(onPin, elsewhere, onStart), start, pin))
        assertEquals(listOf(elsewhere), Exclude.routable(listOf(elsewhere), start, pin))
        assertTrue(Exclude.warn(listOf("DRILL · Fire A")).contains("DRILL · Fire A")) }
    @Test fun excludeWiredToRequestAndFallback() { assertTrue(m.contains("Exclude.inReq(Hazmat.req(RouteReq(listOf(a, b), navMode, usedEx + bridgeEx), hzT), a, b, avd.split(usedEx + bridgeEx, a, b, navMode))"))
        assertTrue(m.contains("NoRoute.plan(engine, navStart, d, navMode, Exclude.routable(usedEx, navStart, d, avd.allowFor(navMode)),")); assertTrue(m.contains("Exclude.warn(navAvoid)")) }

    // ---- H1 / H3 / H6 / E5 / E6 / Tinkabot H1 ----
    @Test fun heldPinTapOpensNavigate() { val f = src("MapView.kt"); assertTrue(f.contains("PinTap.onTap(pinFly(), pinUi)")); assertFalse(f.contains("if (rec.hasData) PinTap.Ui")) }
    @Test fun newPinStartsFresh() { assertTrue(m.contains("fun freshPin() { navFrom = null; navFromHome = false; navPreview = false; startPick = null }"))   // MF1
        assertEquals(3, Regex("freshPin\\(\\); setPlans").findAll(m).count()) }
    // MF2: H6 / E5 / E6 live in LongPressMenu.kt (PinKeys), not App().
    @Test fun heldKeySurvivesColdStart() { val l = src("LongPressMenu.kt"); assertTrue(m.contains("val pinKeys = rememberPinKeys(ctx)"))
        assertTrue(l.contains("PinKeys().also { it.held.value = PinReach.loadHeld(ctx) }")); assertTrue(l.contains("LaunchedEffect(k.held.value) { PinReach.saveHeld(ctx, k.held.value) }")) }
    @Test fun navigateHereOnYouIsANoOp() { assertTrue(PinMenu.isYou(LongPressMenu.pending(LatLon(0.0, 0.0), true))); assertFalse(PinMenu.isYou(LongPressMenu.pending(LatLon(0.0, 0.0), false)))
        assertTrue(src("LongPressMenu.kt").contains("if (isYou(p)) android.widget.Toast.makeText(ctx, PinNotice.YOU_HERE")); assertTrue(m.contains("PinMenu.navigate(ctx, p) { navigateHere(it) }")) }
    @Test fun dropDuringGuidanceAsks() { assertTrue(PinMenu.asks(true, false)); assertFalse(PinMenu.asks(true, true)); assertFalse(PinMenu.asks(false, false))
        assertTrue(m.contains("if (PinMenu.asks(navActive, confirmed)) { pinKeys.dropAsk.value = ll; return }")); assertTrue(m.contains("DropAskDialog(pinKeys) { ll -> endNav(); dropHeld(ll, confirmed = true) }")) }
    @Test fun navKeyHoldsWhileFetching() = assertTrue(m.contains("(navGood == null && !navBusy)) navStart?.let { snap(it) } else navOrigin"))
    @Test fun nextTextNoStepsNoCrash() { val r = RoadRoute(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.01)), 1.1, 2.0, emptyList(), "test", emptyList())   // MF6: behavioural
        assertEquals("", Nav.nextText(r, Nav.Progress(0, 1.0, 1.0, 0.0))); assertEquals("", Nav.nextText(r, Nav.Progress(5, 0.0, 0.0, 0.0)))
        val one = r.copy(steps = listOf(Step("Arrive", 1.1, 2.0))); assertEquals("Arrive", Nav.nextText(one, Nav.Progress(0, 1.0, 1.0, 0.0))) }
    @Test fun heldPinOpensFlyout() { val mine = PinTap.Rec(PinNotes.Target.Mine(LatLon(0.0, 0.0)), PinNotes.MY_PIN, "", false, null)   // MF6: behavioural
        assertFalse(mine.hasData); assertTrue(PinNav.opensFlyout(mine, {})); assertFalse(PinNav.opensFlyout(mine, null))
        assertTrue(PinNav.opensFlyout(mine.copy(note = "x"), null)) }

    // ---- MF3 / MF4 (Saxon ruling a): lethal never auto-dropped; drill / construction drop with a name; bridge drops named ----
    private val pin = LatLon(0.0, 0.0); private val start = LatLon(0.3, 0.0)
    @Test fun lethalCoveringAreaIsNeverDropped() { listOf(Hazard("Zone 1", pin, 1.0, lethal = true), Hazard("Wildfire north", pin, 1.0), Hazard("Hazmat spill", pin, 1.0),
            Hazard("Attack area", pin, 1.0), Hazard("Shelter in place zone", pin, 1.0)).forEach { h ->
            val av = NavAvoid(); val rule = av.split(listOf(h), start, pin, TravelMode.ENGINE)
            assertEquals(h.name, listOf(h), Exclude.routable(listOf(h), start, pin, rule)); assertEquals(listOf(h.name), av.blocked.value); assertTrue(av.avoid.value.isEmpty())
            assertTrue(Exclude.blockText(av.blocked.value).contains(h.name)) } }
    @Test fun routeAnywayDropsThatOneAreaForThisPinOnly() { val fire = Hazard("Fire A", pin, 1.0); val fire2 = Hazard("Fire far", LatLon(0.15, 0.0), 1.0)
        val av = NavAvoid(); av.split(listOf(fire, fire2), start, pin, TravelMode.ENGINE); av.anyway()
        val rule = av.split(listOf(fire, fire2), start, pin, TravelMode.ENGINE); assertEquals(listOf(fire2), Exclude.routable(listOf(fire, fire2), start, pin, rule))
        assertEquals(listOf("Fire A"), av.avoid.value); assertTrue(av.blocked.value.isEmpty()); assertTrue(Exclude.warn(av.avoid.value).contains("Fire A"))
        val next = NavAvoid(); next.split(listOf(fire), start, pin, TravelMode.ENGINE); assertEquals(listOf("Fire A"), next.blocked.value)   // a new pin = a new holder
        assertTrue(m.contains("val avd = remember(pinD) { NavAvoid() }")); assertTrue(m.contains("onAnyway = { avd.anyway(); navRetry++ }"))
        assertTrue(m.contains("if (avd.blocked.value.isNotEmpty()) { navErr = true; navWhy = RouteErr.Kind.AVOIDED; navBusy = false; return@LaunchedEffect }"))
        assertTrue(m.contains("pinVia == null && r != null && avd.blocked.value.isEmpty()) pinVia ="))   // never auto road-end around a lethal area
        val n = src("NoRoute.kt"); assertTrue(n.contains("Row64(\"⚠\", Exclude.ANYWAY, \"noroute:anyway\", f = onAnyway)")); assertEquals("Route anyway", Exclude.ANYWAY) }
    @Test fun drillCoveringAreaDropsWithNamedWarning() { val d = Hazard(DrillHazards.label("Fire A"), pin, 1.0, lethal = true); val c = Hazard("Construction closure", pin, 1.0)
        val av = NavAvoid(); val rule = av.split(listOf(d, c), start, pin, TravelMode.SEMI)
        assertTrue(Exclude.routable(listOf(d, c), start, pin, rule).isEmpty()); assertEquals(listOf(d.name, c.name), av.avoid.value); assertTrue(av.blocked.value.isEmpty())
        assertTrue(Exclude.warn(av.avoid.value).contains("DRILL · Fire A")) }
    @Test fun bridgeDropIsNamedAndSemiBridgeIsNeverSilent() {
        val b = Hazard(LowBridge.PREFIX + "Elm St", pin, 0.05); val used = Hazard("Flood B", LatLon(0.15, 0.0), 1.0)
        val car = NavAvoid(); val rc = car.split(listOf(used) + listOf(b), start, pin, TravelMode.ENGINE)
        assertEquals(listOf(b.name), car.avoid.value); assertEquals(listOf(used), Exclude.routable(listOf(used, b), start, pin, rc))   // named from the same list (usedEx + bridgeEx)
        val semi = NavAvoid(); semi.split(listOf(used, b), start, pin, TravelMode.SEMI); assertEquals(listOf(b.name), semi.blocked.value); assertTrue(semi.avoid.value.isEmpty()) }

    // ---- MF5 (ruling b): a held / kept pin never ends a trip on cold start; the real end keeps the pin and says how to go on ----
    @Test fun semiHeldPinColdStartShowsNoBanner() { assertTrue(m.contains("if (plans.pin != null && !pinHold && !ShotOverride.on && Hazmat.restore("))
        assertEquals("Trip ended · hazmat not restored. Pin kept: set hazmat, then tap Navigate.", Hazmat.ENDED)
        val k = PinReach.key(LatLon(0.0, 0.0)); assertTrue(k.isNotEmpty() && k == PinReach.key(LatLon(0.0, 0.0))) }
}
