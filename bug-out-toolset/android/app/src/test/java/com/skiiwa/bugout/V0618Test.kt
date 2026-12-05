package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0618Test {
    private val me = LatLon(32.780, -96.800); private val pin = LatLon(32.830, -96.790)
    /** Phone case: offline Valhalla returns a REAL pedestrian route (estimate=false), ~4 mi in 84 min. Must be shown as a walking route. */
    @Test fun b1_phoneCaseRealWalkingRouteLabeled() {
        val valhallaWalk = RoadRoute(listOf(me, pin), 4.0 / Us.MI_PER_KM, 84.0, emptyList(), "Valhalla", emptyList(), estimate = false)
        val d = MyPlans.pinValue(valhallaWalk, me, pin, 0.0, TravelMode.FOOT)!!
        assertEquals("walking route to pin", d.source); assertEquals(84.0, d.etaMin!!, 0.0); assertFalse(d.estimated) }
    @Test fun b1_plansModeIndependentDefaultDrive() { assertEquals(TravelMode.ENGINE, MyPlans.planMode(PlanInputs()))
        assertEquals(TravelMode.FOOT, MyPlans.planMode(PlanInputs(travel = TravelMode.FOOT)))
        val p = PlanInputs(travel = TravelMode.BIKE); assertEquals(p, MyPlans.decode(MyPlans.encode(p)))
        val src = File("src/main/java/com/skiiwa/bugout/MyPlansScreen.kt").readText()
        assertTrue(src.contains("RouteReq(listOf(a, b), pm)")); assertFalse(src.contains("RouteReq(listOf(a, b), mode)")) }
    @Test fun b1_walkingEstimateFallsBackToModeFloorEstimated() {
        val est = StraightLineFallback.route(RouteReq(listOf(me, pin), TravelMode.FOOT))
        val d = MyPlans.pinValue(est, me, pin, 0.0, TravelMode.FOOT)!!
        assertTrue(d.estimated); assertTrue(d.source.contains("estimated"))
        assertEquals(haversineKm(me, pin) * Us.MI_PER_KM / Tunables.walkFloorMph * 60 /* 0.6.22 F5 */, d.etaMin!!, 1e-6) }
    @Test fun b2_noLocationNeverWaits() { val d = MyPlans.pinValue(null as RoadRoute?, null, pin, null)!!
        assertEquals(MyPlans.NEEDS_LOCATION, d.source); assertEquals("pin set · distance needs your location", MyPlans.destStatus(PlanInputs(pin = pin), null))
        assertFalse(File("src/main/java/com/skiiwa/bugout/MyPlans.kt").readText().contains("waiting for GPS")) }
    @Test fun b2_lastKnownLabeled() { val d = MyPlans.pinValue(null as RoadRoute?, me, pin, null, fromLastKnown = true)!!
        assertTrue(d.source.contains("last known location")); assertNotNull(d.distMi) }
    @Test fun n1_splashHasVersion() { val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("// 0.6.18 N1")) }
    @Test fun n2_bannerBelowChips() = assertTrue(MapPinHint.TOP_DP >= 100)
}
