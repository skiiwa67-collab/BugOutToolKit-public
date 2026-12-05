package com.skiiwa.bugout

import com.skiiwa.bugout.LaneStorm.P
import com.skiiwa.bugout.LaneStorm.Sample
import org.junit.Assert.*
import org.junit.Test

/** Mirror of Helios's tools/storm_speed/test_storm_speed.py rev 2 (a51be55): all 32 tests, same names. */
class StormSpeedTest {
    private val L = LaneStorm
    private fun box(x0: Double, x1: Double, y0: Double, y1: Double) = listOf(P(x0, y0), P(x1, y0), P(x1, y1), P(x0, y1))
    private val e = 1e-6
    // Speed (5)
    @Test fun test_recent_max_window() = assertEquals(35.0, L.recentMax(listOf(Sample(0.0, 50.0), Sample(50.0, 30.0), Sample(100.0, 35.0)), 100.0)!!, 0.0)
    @Test fun test_speed_used_max_and_avg() { val s = L.speedUsed(30.0, listOf(Sample(40.0, 45.0), Sample(90.0, 30.0)), 100.0)
        assertEquals(45.0, s.mph, 0.0); assertEquals(37.5, s.avg!!, e); assertEquals(emptySet<String>(), s.flags) }
    @Test fun test_implausible_flagged_kept() { val s = L.speedUsed(180.0); assertEquals(180.0, s.mph, 0.0); assertTrue("implausible" in s.flags) }
    @Test fun test_missing_assumed() { val s = L.speedUsed(null); assertEquals(60.0, s.mph, 0.0); assertEquals(setOf("missing", "assumed"), s.flags) }
    @Test fun test_stale_smooth() { val a = L.speedUsed(40.0, dataAgeMin = 30.0).mph; val b = L.speedUsed(40.0, dataAgeMin = 31.0).mph; val c = L.speedUsed(40.0, dataAgeMin = 60.0).mph
        assertEquals(40.0, a, 0.0); assertTrue(b - a < 1.0); assertEquals(60.0, c, e) }
    // Impact (8)
    @Test fun test_radial() { assertEquals(40.0, L.closingSpeed(40.0, 90.0, 90.0), e); assertEquals(20.0, L.closingSpeed(40.0, 30.0, 90.0), e)
        assertEquals(70.0, L.closingSpeed(40.0, 90.0, 90.0, 30.0, 270.0), e); assertEquals(-40.0, L.closingSpeed(40.0, 270.0, 90.0), e)
        assertEquals(45.0, L.timeToImpactMin(30.0, 40.0)!!, e); assertNull(L.timeToImpactMin(30.0, -5.0)) }
    @Test fun test_outline_head_on() { val i = L.outlineImpact(box(-40.0, -30.0, -5.0, 5.0), L.vec(40.0, 90.0)); assertEquals(45.0, i.ttiMin!!, e); assertEquals(40.0, i.approachMph, e) }
    @Test fun test_outline_sideways_line() { assertNull(L.timeToImpactMin(5.0, L.closingSpeed(40.0, 0.0, 90.0)))
        assertEquals(7.5, L.outlineImpact(box(-30.0, 30.0, -10.0, -5.0), L.vec(40.0, 0.0)).ttiMin!!, e) }
    @Test fun test_outline_true_sideways() { val poly = listOf(P(-5.0, 0.0), P(-40.0, 0.0), P(-40.0, -80.0), P(30.0, -80.0), P(30.0, -45.0), P(-5.0, -10.0))
        assertNull(L.timeToImpactMin(5.0, L.closingSpeed(40.0, 0.0, 90.0))); assertEquals(22.5, L.outlineImpact(poly, L.vec(40.0, 0.0)).ttiMin!!, e) }
    @Test fun test_outline_crosswise_line_passing_over() = assertEquals(20.0, L.outlineImpact(listOf(P(-20.0, -6.0), P(-10.0, -6.0), P(-10.0, 6.0), P(-20.0, 6.0)), L.vec(30.0, 90.0)).ttiMin!!, e)
    @Test fun test_outline_miss() { val i = L.outlineImpact(box(-40.0, -30.0, 10.0, 20.0), L.vec(40.0, 90.0)); assertNull(i.ttiMin); assertEquals(10.0, i.missMi, e) }
    @Test fun test_outline_inside() = assertEquals(0.0, L.outlineImpact(box(-1.0, 1.0, -1.0, 1.0), L.vec(10.0, 0.0)).ttiMin!!, 0.0)
    @Test fun test_outline_user_driving_into_stationary() { val i = L.outlineImpact(box(10.0, 20.0, -5.0, 5.0), P(0.0, 0.0), userV = L.vec(60.0, 90.0))
        assertEquals(10.0, i.ttiMin!!, e); assertEquals(60.0, i.approachMph, e) }
    // Interval (8)
    @Test fun test_far_normal() = assertEquals(LaneStorm.Check(15.0, false, emptySet()), L.checkInterval(150.0, 40.0))
    @Test fun test_mid() = assertEquals(LaneStorm.Check(7.5, false, emptySet()), L.checkInterval(75.0, 40.0))
    @Test fun test_fast_70() { val c = L.checkInterval(60.0 * 30 / 70, 70.0); assertTrue(c.fast); assertEquals(120.0 / 70, c.intervalMin, e); assertTrue(c.warnings.isEmpty()) }
    @Test fun test_min_bound_warns() { val c = L.checkInterval(0.6, 100.0); assertEquals(1.0, c.intervalMin, 0.0); assertTrue("at_min_interval" in c.warnings) }
    @Test fun test_away() = assertEquals(LaneStorm.Check(15.0, false, emptySet()), L.checkInterval(null, null))
    @Test fun test_hysteresis() { assertFalse(L.checkInterval(50.0, 40.0, prevFast = false).fast); assertTrue(L.checkInterval(50.0, 40.0, prevFast = true).fast)
        assertFalse(L.checkInterval(61.0, 40.0, prevFast = true).fast) }
    @Test fun test_max_bound_warns_in_fast() { val c = L.checkInterval(55.0, 0.1, prevFast = true, k = 0.5); assertEquals(15.0, c.intervalMin, 0.0); assertTrue("at_max_interval" in c.warnings) }
    @Test fun test_never_lengthen_stale() { val c = L.checkInterval(null, null, lastIntervalMin = 3.0, stale = true); assertEquals(3.0, c.intervalMin, 0.0); assertTrue("held_while_stale" in c.warnings) }
    // Radius (8)
    @Test fun test_ex1_toward_parked() { val r = L.watchRadius(40.0, 40.0, 3.0, 5.0, 3.0, halfWidthMi = 5.0)
        assertEquals(125.0, r.reach, e); assertEquals(40.0 * 8 / 60 + 60, r.floor, e); assertEquals(125.0, r.mi, e) }
    @Test fun test_ex2_away_floor() { val r = L.watchRadius(40.0, -40.0, 3.0, 5.0, 15.0); assertEquals(0.0, r.reach, 0.0); assertEquals(40.0 * 20 / 60 + 60, r.mi, e) }
    @Test fun test_ex3_stationary_user_driving() { val r = L.watchRadius(0.0, 60.0, 1.0, 5.0, 2.0, userSpeed = 60.0); assertEquals(60.0, r.mi, e); assertEquals(2.0, r.floor, e) }
    @Test fun test_no_fixed_minimum() { assertEquals(0.0, L.watchRadius(0.0, 0.0, 3.0, 5.0, 15.0).mi, 0.0); assertEquals(7.5, L.watchRadius(30.0, 30.0, 0.25, 2.0, 3.0).mi, e)
        assertTrue(LaneStorm::class.java.declaredFields.none { it.name.contains("watchMin") }) }
    @Test fun test_danger_label_not_cap() { val r = L.watchRadius(50.0, 50.0, 4.0, 5.0, 15.0); assertEquals(200.0, r.mi, e); assertTrue("danger" in r.flags)
        assertFalse("danger" in L.watchRadius(50.0, 50.0, 3.0, 0.0, 0.0).flags) }
    @Test fun test_stale_widens_and_holds() { val s = L.speedUsed(40.0, dataAgeMin = 45.0); val r = L.watchRadius(s.mph, -40.0, 2.0, 45.0, 15.0, flags = s.flags)
        assertTrue("stale" in r.flags); assertEquals(50.0 * 1.0 + 0.5 * 50 * 2, r.mi, e)
        assertEquals(90.0, L.watchRadius(10.0, 10.0, 1.0, 45.0, 15.0, prevMi = 90.0, flags = setOf("stale")).mi, 0.0) }
    @Test fun test_ease_down_on_fresh() { assertEquals(180.0, L.watchRadius(10.0, 10.0, 1.0, 0.0, 1.0, prevMi = 200.0, minutesSincePrev = 2.0).mi, e)
        assertEquals(10.0, L.watchRadius(10.0, 10.0, 1.0, 0.0, 1.0, prevMi = 200.0, minutesSincePrev = 30.0).mi, e) }
    @Test fun test_missing_assumed_radius() { val s = L.speedUsed(null); val r = L.watchRadius(s.mph, null, 3.0, 0.0, 15.0, flags = s.flags); assertEquals(180.0, r.mi, e); assertTrue("assumed" in r.flags) }
    // Multi (3)
    @Test fun test_worst_storm() { val w = L.worstOf(listOf(LaneStorm.StormResult(90.0, 9.0, 40.0, false, emptySet()), LaneStorm.StormResult(30.0, 3.0, 20.0, true, setOf("at_min_interval")),
        LaneStorm.StormResult(null, 15.0, 70.0, false, emptySet())))
        assertEquals(30.0, w.tti!!, 0.0); assertEquals(3.0, w.interval, 0.0); assertEquals(70.0, w.radius, 0.0); assertTrue(w.fast); assertTrue("at_min_interval" in w.warnings) }
    @Test fun test_route_timing() { val R = LaneStorm::RoutePt
        val (e1, c1) = L.routeTiming(listOf(R(0.0, 0.0, 0.0), R(-10.0, 0.0, 10.0), R(-40.0, 0.0, 40.0)), box(-30.0, -20.0, -5.0, 5.0), L.vec(30.0, 90.0))
        assertEquals(20.0, e1!!, e); assertEquals(listOf(1), c1.map { it.idx })
        val (e2, c2) = L.routeTiming(listOf(R(0.0, 0.0, 60.0), R(30.0, 0.0, 120.0)), box(-30.0, -20.0, -5.0, 5.0), L.vec(30.0, 90.0))
        assertEquals(40.0, e2!!, e); assertEquals(listOf(0, 1), c2.map { it.idx }) }
    @Test fun test_recalc() { assertTrue(L.needsRecalc(5.0, 0.0)); assertTrue(L.needsRecalc(0.0, 330.0)); assertFalse(L.needsRecalc(4.9, 20.0)) }
}
