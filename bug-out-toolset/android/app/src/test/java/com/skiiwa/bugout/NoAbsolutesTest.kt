package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.14: Skippy no-absolutes + tinkabot routing/sync/data items. */
class NoAbsolutesTest {
    @Before fun setUp() { Tunables.reset(); Us.metric = false }
    @After fun tearDown() = Tunables.reset()
    private val me = LatLon(32.78, -96.80)
    /** Straight-line stand-in: seconds = km * 1.4 / kmh * 3600; unreachable beyond [maxKm]. */
    private fun eng(maxKm: Double = 999.0) = object : RoadEngine { override val name = "Test"
        override fun route(r: RouteReq): RoadRoute? = null
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) =
            sources.map { s -> targets.map { t -> val k = haversineKm(s, t); if (k > maxKm) null else k * 1.4 / mode.kmh * 3600 } } }
    private fun h(cat: String, name: String, dLat: Double) = Hotspot(cat, name, LatLon(me.lat + dLat, me.lng), "t")

    // 1
    @Test fun schoolsAndWorshipIncludedRankedLowerWithNoteAndToggle() {
        val hot = listOf(h("school", "Elm School", 0.005), h("fire", "Station 9", 0.02), h("church", "First Church", 0.006))
        val r = Hotspots.suggestRoad(eng(), hot, me, TravelMode.FOOT, emptyList(), 3)
        assertEquals("Station 9", r.first().h.name); assertEquals(3, r.size)
        assertTrue(Hotspots.notes(r[1]).contains("check if open"))
        Tunables.schoolsWorship = false
        assertEquals(listOf("Station 9"), Hotspots.suggestRoad(eng(), hot, me, TravelMode.FOOT, emptyList(), 3).map { it.h.name })
    }
    // 2
    @Test fun farSpotsShownFlaggedOver2hAndLimitAdjustable() {
        val hot = listOf(h("fire", "Far Station", 0.2))   // ~22 km: ~6 h on foot
        val r = Hotspots.suggestRoad(eng(), hot, me, TravelMode.FOOT, emptyList(), 3)
        assertEquals(1, r.size); assertFalse(r[0].ok); assertTrue(Hotspots.notes(r[0]).contains("over 2 h"))
        Tunables.maxMin = 480.0; assertTrue(Hotspots.suggestRoad(eng(), hot, me, TravelMode.FOOT, emptyList(), 3)[0].ok)
    }
    // 3
    @Test fun lowBatteryAutoAlwaysNeverCapAndShownLabel() {
        assertTrue(PowerPlan.auto(15, false)); assertFalse(PowerPlan.auto(50, false))
        Tunables.lowMode = Tunables.LowMode.NEVER; assertFalse(PowerPlan.auto(5, false))
        Tunables.lowMode = Tunables.LowMode.ALWAYS; assertTrue(PowerPlan.auto(99, false))
        Tunables.lowMode = Tunables.LowMode.AUTO; Tunables.lowPct = 30; assertTrue(PowerPlan.auto(25, false))
        Tunables.lowCap = 90; assertEquals(90, PowerPlan.ofCap(true).maxHotspots); assertEquals(Int.MAX_VALUE, PowerPlan.ofCap(false).maxHotspots)
        assertEquals("60 of 214 shown", PowerPlan.shownLabel(60, 214)); assertEquals("12 shown", PowerPlan.shownLabel(12, 12))
    }
    // 4
    @Test fun finalCardShowsAllStepsOrMorePlusFinalTurn() {
        fun route(n: Int) = RoadRoute(listOf(me, me), 1.0, 10.0, (1..n).map { Step("Turn $it", 0.1, 1.0) }, "Test", emptyList())
        assertEquals(5, FinalCards.build(me, emptyList(), { 0 }, "X", me, route(5), null).waypoints.size)
        val w = FinalCards.build(me, emptyList(), { 0 }, "X", me, route(12), null).waypoints
        assertEquals("+4 more steps", w[7]); assertEquals("12. Turn 12 (328 ft)", w.last()); assertEquals(9, w.size)
    }
    // 5
    @Test fun safeListWiderRankedAndAdjustable() {
        val hot = listOf(h("rec", "Rec Center", 0.01), h("hospital", "Hospital", 0.0105), h("fire", "Station", 0.011))
        assertEquals("Station", Plans.target(eng(), me, emptyList(), hot, TravelMode.FOOT, emptyList())!!.label)   // fire ranked first, close enough
        Tunables.safeCats = listOf("hospital", "rec"); assertEquals("Hospital", Plans.target(eng(), me, emptyList(), hot, TravelMode.FOOT, emptyList())!!.label)
        assertTrue(Plans.SAFE_CATS.containsAll(listOf("hospital", "rec")))
    }
    // 6
    @Test fun hotspotDistanceSliderAndShowAll() {
        val route = listOf(listOf(me, LatLon(me.lat, me.lng + 0.1)))
        val hot = listOf(h("fire", "Near", 0.005), h("fire", "Mid", 0.02))   // ~0.35 mi, ~1.4 mi off route
        assertEquals(listOf("Near"), HotspotFilter.nearRoutes(hot, route).map { it.name })
        Tunables.walkMi = 2.0; assertEquals(2, HotspotFilter.nearRoutes(hot, route).size)
        Tunables.walkMi = 0.2; Tunables.showAllNearby = true; assertEquals(2, HotspotFilter.nearRoutes(hot, route).size)
    }
    // 7 (Chris: pets routed by default, opt-out)
    @Test fun petsRoutedByDefaultWithOptOut() {
        assertTrue(Tunables.petsAsTargets)
        val fam = SampleFamily.members.filter { !it.isDog || Tunables.petsAsTargets }; assertTrue(fam.any { it.isDog })
        Tunables.petsAsTargets = false; assertFalse(SampleFamily.members.filter { !it.isDog || Tunables.petsAsTargets }.any { it.isDog })
    }
    // 8: "show earlier" pages the thread in steps of 10 (UI state); the thread keeps every message.
    @Test fun threadKeepsAllMessagesForShowEarlier() {
        val th = MessageThread("Mia"); val q = StoreForward(); repeat(9) { th.send("m$it", q) }
        assertEquals(9, th.msgs.size); assertEquals(listOf("m5", "m6", "m7", "m8"), th.msgs.takeLast(4).map { it.text })
        assertEquals(9, th.msgs.takeLast(4 + 10).size)
    }
    // 9
    @Test fun finalCardFallsBackToNearestAnyKindWithHeading() {
        val any = h("water", "Pump 3", 0.01)
        val d = FinalCards.build(me, emptyList(), { 0 }, null, null, null, null, anyNearest = any)
        assertTrue(d.nearestSafe.startsWith("Nearest place (")); assertTrue(d.nearestSafe.contains("Pump 3")); assertTrue(d.nearestSafe.contains("heading N"))
        assertEquals("none found offline", FinalCards.build(me, emptyList(), { 0 }, null, null, null, null).nearestSafe)
    }
    // tinkabot 1-3
    @Test fun reportAndOverridePayloadsKeepEverythingVersioned() {
        val r = Report("Bridge|A", "Down", "sim (fire)", "A4", 5, LatLon(32.1, -96.2), note = "a|b", authority = AuthorityTier.FIRE_EMS)
        val p = SyncPayload.decode(SyncQueue.fromReport(r, "me").payload)!!
        assertEquals(3, p["schemaVersion"]); assertEquals("A4", p["tier"]); assertEquals("sim (fire)", p["source"]); assertEquals("Bridge|A", p["target"])
        assertEquals(32.1, (p["lat"] as Number).toDouble(), 0.0); assertEquals("a|b", p["note"])
        val o = Override("1", "me (parent)", AuthorityTier.CIVILIAN, "Reunion route | x", AuthorityTier.FEMA_IC, 9, LatLon(1.0, 2.0), "parent")
        val q = SyncPayload.decode(SyncQueue.fromOverride(o, "me").payload)!!
        assertEquals("me (parent)", q["who"]); assertEquals("FEMA_IC", q["overridden"]); assertEquals("Reunion route | x", q["what"]); assertEquals(2.0, (q["lng"] as Number).toDouble(), 0.0)
        assertNull(SyncPayload.decode("old|pipe|format"))
    }
    // tinkabot 5
    @Test fun shelterSearchWidensAndSaysSo() {
        val hot = (1..30).map { h("fire", "Near $it", 0.001 * it) } + h("fire", "Reachable", 0.5)
        val t = Plans.target(eng(maxKm = 1.0).let { e -> object : RoadEngine by e { override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) =
            sources.map { s -> targets.map { tt -> if (haversineKm(s, tt) > 50) 1.0 else if (haversineKm(s, tt) < 10) null else 1.0 } } } }, me, emptyList(), hot, TravelMode.FOOT, emptyList())
        assertEquals("Reachable", t!!.label); assertTrue(Plans.note!!.contains("widened from 25"))
        assertEquals(3, Plans.ROUTES_START)
    }
    // tinkabot 7/8
    @Test fun offlinePackKeyStatusAndTileLimit() {
        assertNotEquals(OfflineArea.key("home", me, 10.0, "s1", "0.6.13"), OfflineArea.key("home", me, 10.0, "s1", "0.6.14"))
        assertNotEquals(OfflineArea.key("home", me, 10.0, "s1", "v"), OfflineArea.key("home", me, 20.0, "s1", "v"))
        val now = 100L * 86_400_000L
        val fresh = OfflineArea.packStatus(564_000_000, now - 5L * 86_400_000L, now, "Routing tiles"); assertFalse(fresh.old); assertTrue(fresh.text.contains("564 MB"))
        assertTrue(OfflineArea.packStatus(1, now - 40L * 86_400_000L, now, "Map").old)
        assertTrue(OfflineArea.tileLimitText(6000).contains("6000-tile limit"))
    }
}
