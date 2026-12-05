package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class MyPlansTest {
    private val now = 1_000_000L; private val H = 3_600_000L
    private val me = LatLon(32.78, -96.80); private val pin = LatLon(33.78, -96.80)   // ~69 mi north
    @Test fun autoFromGpsWithOverride() {
        assertTrue(MyPlans.resolve(PlanInputs(), 0.5, now, null, null).staying)
        assertFalse(MyPlans.resolve(PlanInputs(), 30.0, now, null, null).staying)
        assertFalse(MyPlans.resolve(PlanInputs(stayMode = StayMode.MOVING), 0.0, now, null, null).staying)
        assertEquals("set by you", MyPlans.resolve(PlanInputs(stayMode = StayMode.STAYING), 30.0, now, null, null).stayingSource) }
    @Test fun skippedStayAssumed6h() { val r = MyPlans.resolve(PlanInputs(), 0.0, now, null, null)
        assertEquals(6.0, r.horizon.hours, 0.0); assertEquals("6 h (assumed)", r.stayLabel) }
    @Test fun untilFurtherNoticeRolling24() { val r = MyPlans.resolve(PlanInputs(untilFurtherNotice = true), 0.0, now, null, null)
        assertEquals(24.0, r.horizon.hours, 0.0); assertEquals("watching next 24h", r.stayLabel); assertEquals("watching next 24h", r.horizon.label) }
    @Test fun departureTime() { val r = MyPlans.resolve(PlanInputs(stayMode = StayMode.MOVING, departMs = now + 2 * H, typedEtaMin = 60.0), 0.0, now, null, null)
        assertEquals(3.0 /* 0.6.22 F3 */, r.horizon.hours, 1e-9); assertTrue(r.horizon.staying)
        val after = MyPlans.resolve(PlanInputs(stayMode = StayMode.MOVING, departMs = now - 1, typedEtaMin = 90.0, stayAtDestH = 1.0), 0.0, now, null, null)
        assertEquals(2.5, after.horizon.hours, 1e-9) }
    @Test fun stayAtDestDefaultsZeroPending() { assertEquals(0.0, PlanInputs().stayAtDestH, 0.0); assertTrue(MyPlans.PENDING_STAY_AT_DEST.contains("pending Chris")) }
    @Test fun pinStraightLineEstimatedWithMargin() { val d = MyPlans.pinValue(null, null, me, pin, 0.0)!!
        assertTrue(d.estimated); assertTrue(d.source.contains("estimated"))
        assertEquals(d.distMi!! / Tunables.assumedTravelMph * 60 /* 0.6.22 F5: margin no longer added here */, d.etaMin!!, 1e-6) }
    @Test fun pinRoutedWhenAvailable() { val d = MyPlans.pinValue(100.0, 80.0, me, pin, 0.0)!!; assertFalse(d.estimated); assertEquals(80.0, d.etaMin!!, 0.0) }
    @Test fun typedWinsAndPinShownWhenDifferent() { val pv = MyPlans.Dest(69.0, 90.0, "pin", true, null)
        val d = MyPlans.dest(PlanInputs(typedDistMi = 20.0), pv, null)!!; assertEquals("typed", d.source); assertEquals(20.0, d.distMi!!, 0.0); assertNotNull(d.pinNote)
        assertNull(MyPlans.dest(PlanInputs(typedDistMi = 68.5), pv, null)!!.pinNote)
        assertEquals("pin", MyPlans.dest(PlanInputs(), pv, MyPlans.Dest(5.0, 10.0, "active route", false, null))!!.source)
        assertEquals("active route", MyPlans.dest(PlanInputs(), null, MyPlans.Dest(5.0, 10.0, "active route", false, null))!!.source) }
    @Test fun checksAtRoutePointsAndPinWithMargin() { val box = listOf(LaneStorm.P(-30.0, -5.0), LaneStorm.P(-20.0, -5.0), LaneStorm.P(-20.0, 5.0), LaneStorm.P(-30.0, 5.0))
        val c = MyPlans.checks(listOf("route 1" to LaneStorm.RoutePt(0.0, 0.0, 30.0), "pin" to LaneStorm.RoutePt(0.0, 20.0, 30.0)), box, LaneStorm.vec(30.0, 90.0), 0.0)
        assertEquals(40.0, c[0].ttiMin!!, 1e-6); assertTrue(c[0].conflict); assertNull(c[1].ttiMin); assertFalse(c[1].conflict) }
    @Test fun persistRoundTrip() { val p = PlanInputs(StayMode.MOVING, 3.0, false, 123L, 12.5, 40.0, pin, 0.0)
        assertEquals(p, MyPlans.decode(MyPlans.encode(p))); assertEquals(PlanInputs(), MyPlans.decode("garbage")); assertEquals(PlanInputs(), MyPlans.decode(null)) }
    @Test fun resolveNeverThrowsOnEmpty() { MyPlans.resolve(PlanInputs(pin = pin), null, now, MyPlans.pinValue(null, null, null, pin, null), null) }
    /** B2 repro (0.6.17-0.6.19): route present, location null -> "Using:" only, never NEEDS_LOCATION under it. */
    @Test fun b2RoutePresentLocationNullShowsOnlyUsingLine() {
        val pv = MyPlans.pinValue(8.0, 7.0, null, pin, null)   // routed pin, me == null
        val p = PlanInputs(pin = pin)
        val lines = MyPlans.destLines(MyPlans.resolve(p, null, now, pv, null).dest, p).map { it.first }
        assertEquals(1, lines.size); assertTrue(lines[0].startsWith("Using:"))
        assertFalse(lines.any { it == MyPlans.NEEDS_LOCATION }) }
    @Test fun b2NoDistanceShowsNeedsLocationOnly() { val p = PlanInputs(pin = pin)
        val pv = MyPlans.pinValue(null, null, null, pin, null)
        assertEquals(listOf(MyPlans.NEEDS_LOCATION), MyPlans.destLines(MyPlans.resolve(p, null, now, pv, null).dest, p).map { it.first }) }
}
