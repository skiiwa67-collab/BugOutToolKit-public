package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** Late 0.6.15 inputs: feed-health mode (D41a-d), hospital status (D68-70), horizon/departure, straight-line ETA. */
class V0615bTest {
    private val M = 60_000L
    private val base = LatLon(32.78, -96.80)
    private fun gr(id: String, key: String, t: Long, at: LatLon = base) = GroundReport(id, key, null, at, t, null, null, Provenance(key, id), -3_600_000L * (key.hashCode().mod(97) + 10))
    private fun two() = AlertThresholds.fuse(listOf(gr("a", "k1", 0), gr("b", "k2", 40_000, LatLon(32.797, -96.80))))   // 1.2 mi, 40 s apart
    private fun feed(lastGood: Long, polls: Int = 0, freshSince: Long? = null) = FeedHealth("nws_cap", lastGood, 5.0, true, 0, polls, freshSince)

    @Test fun d41a_officialsUpNoCrowdPush() { val fm = FeedMode(); fm.update(listOf(feed(0)), 1 * M)
        var sent = 0; val n = AlertNotifier({ fm.officialsDown() }) { sent++ }; val f = two(); assertEquals(0.75, f.c, 1e-9)
        assertFalse(n.push(AlertDecision(AlertThresholds.level(f, fm.mode), "Tornado", setOf(SourceKind.CROWD), f)))
        assertTrue(n.push(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.OFFICIAL, SourceKind.CROWD), f))); assertEquals(1, sent) }
    @Test fun d41b_officialsDownCrowdPushes() { val fm = FeedMode(); val old = listOf(feed(0))
        fm.update(old, 11 * M); assertEquals(AlertMode.NORMAL, fm.mode)     // stale (>10 min) just now
        fm.update(old, 21 * M); assertEquals(AlertMode.GRID_DOWN, fm.mode)  // stale for 10 min
        val n = AlertNotifier({ fm.officialsDown() }) {}; assertTrue(n.push(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD), two()))) }
    @Test fun d41c_spoofFloodWhileFreshNoPushNoModeChange() { val fm = FeedMode(); fm.update(listOf(feed(0)), 2 * M)
        val rs = (1..50).map { gr("s$it", "spoof$it", it * 130_000L, LatLon(32.78 + it * 0.01, -96.8)) }; val f = AlertThresholds.fuse(rs)
        assertFalse(AlertNotifier({ fm.officialsDown() }) {}.push(AlertDecision(AlertLevel.TOP, "x", setOf(SourceKind.CROWD), f))); assertEquals(AlertMode.NORMAL, fm.mode) }
    @Test fun d41d_exitHysteresis() { val fm = FeedMode(); fm.update(listOf(feed(0)), 11 * M); fm.update(listOf(feed(0)), 21 * M); assertEquals(AlertMode.GRID_DOWN, fm.mode)
        fm.update(listOf(feed(22 * M, polls = 1, freshSince = 22 * M)), 22 * M); assertEquals(AlertMode.GRID_DOWN, fm.mode)
        fm.update(listOf(feed(36 * M, polls = 3, freshSince = 22 * M)), 36 * M); assertEquals(AlertMode.GRID_DOWN, fm.mode)   // 14 min fresh
        fm.update(listOf(feed(37 * M, polls = 4, freshSince = 22 * M)), 37 * M); assertEquals(AlertMode.NORMAL, fm.mode) }
    @Test fun feedStaleRules() { assertEquals(10.0, feed(0).staleAfterMin, 0.0); assertEquals(15.0, FeedHealth("county_em", 0, 5.0, true).staleAfterMin, 0.0)
        assertTrue(FeedHealth("x", 0, 5.0, true, failedFetches = 3).stale(1)) }

    private val hot = listOf(Hotspot("hospital", "H", base, "x"), Hotspot("hospital", "H2", LatLon(32.80, -96.80), "x"))
    @Test fun d68_officialDivertingPinHintNoPush() { val now = 100 * M; val r = DiversionReport("H", HospStatus.DIVERTING, true, "County EM", "agency", now - 5 * M)
        val p = HospitalDiversion.pin("H", listOf(r), now)!!; assertEquals(HospStatus.DIVERTING, p.status); assertTrue(p.official); assertTrue(p.hint!!.contains("Call 911"))
        assertTrue(HospitalDiversion.advisories(hot, listOf(r), listOf(base), now).single().contains("Call 911"))
        assertTrue(HospitalDiversion.others(hot, base, "H").single().contains("mi"))
        assertFalse(AlertNotifier({ true }) {}.push(HospitalDiversion.decision(p, "H").copy(sources = setOf(SourceKind.CROWD), crowd = two()))) }
    @Test fun d69_groundReportsOnlyNoPush() { val now = 100 * M
        val rs = listOf(DiversionReport("H", HospStatus.DIVERTING, false, "crowd", "k1", now - M), DiversionReport("H", HospStatus.DIVERTING, false, "crowd", "k2", now - 2 * M))
        val p = HospitalDiversion.pin("H", rs, now)!!; assertEquals("ground reports: diverting", p.text)
        assertTrue(HospitalDiversion.pin("H", rs.take(1), now)!!.text.contains("possible, 1 ground report"))
        listOf(true, false).forEach { down -> assertFalse(AlertNotifier({ down }) {}.push(HospitalDiversion.decision(p, "H").copy(crowd = two()))) } }
    @Test fun d70_officialStaleGreyedWithAge() { val now = 300 * M; val p = HospitalDiversion.pin("H", listOf(DiversionReport("H", HospStatus.BUSY, true, "County EM", "a", now - 120 * M)), now)!!
        assertTrue(p.stale); assertEquals("2h", p.age); assertTrue(HospitalDiversion.shownText(p).startsWith("status from 2h, may have changed")) }

    private val H = 3_600_000L
    @Test fun horizonRules() { val L = LaneStorm
        assertEquals(LaneStorm.Horizon(24.0, true, "watching next 24h"), L.horizon(0, moving = false, untilFurtherNotice = true))
        assertEquals(5.0 /* 0.6.22 F3: depart + trip */, L.horizon(0, moving = false, departMs = 2 * H, tripH = 3.0).hours, 1e-9); assertTrue(L.horizon(0, false, departMs = 2 * H).staying)
        assertEquals(4.0, L.horizon(3 * H, moving = true, departMs = 2 * H, tripH = 3.0, stayAtDestH = 1.0).hours, 1e-9)
        assertEquals(3.0, L.horizon(0, moving = true, tripH = 3.0).hours, 1e-9)                 // empty departure + moving = now
        assertEquals(5.0, L.horizon(0, moving = false, stayH = 5.0).hours, 1e-9)                // empty departure + staying = no departure
        assertEquals(24.0, L.horizon(0, moving = false).hours, 0.0) }
    @Test fun routeTimingWithDeparture() { val box = listOf(LaneStorm.P(-30.0, -5.0), LaneStorm.P(-20.0, -5.0), LaneStorm.P(-20.0, 5.0), LaneStorm.P(-30.0, 5.0))
        val (_, c) = LaneStorm.routeTimingFrom(listOf(LaneStorm.RoutePt(0.0, 0.0, 0.0)), box, LaneStorm.vec(30.0, 90.0), 30.0)
        assertEquals(30.0, c.single().userEta, 0.0) }   // storm 40 min <= 30 + 15
    @Test fun straightLineEtaParkedPhone() { val e = LaneStorm.straightLineEta(90.0, 0.1); assertEquals(2.0, e.hours, 1e-9); assertEquals("estimated", e.label)
        assertEquals(1.0, LaneStorm.straightLineEta(90.0, 90.0).hours, 1e-9)
        val o = Tunables.assumedTravelMph; try { Tunables.assumedTravelMph = 200.0; assertEquals(200.0, Tunables.assumedTravelMph, 0.0); assertTrue(Tunables.warnings.containsKey("assumedTravelMph")) } finally { Tunables.assumedTravelMph = o } }
}
