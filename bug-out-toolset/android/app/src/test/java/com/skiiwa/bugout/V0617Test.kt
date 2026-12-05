package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0617Test {
    private val me = LatLon(32.78, -96.80); private val pin = LatLon(33.78, -96.80)
    @Test fun b1_walkingEstimateIgnoredUses45() {
        val walk = StraightLineFallback.route(RouteReq(listOf(me, pin), TravelMode.FOOT))   // ~3 mph estimate
        val d = MyPlans.pinValue(walk, me, pin, 0.0)!!
        assertTrue(d.estimated); assertTrue(d.source.contains("estimated"))
        val mi = haversineKm(me, pin) * Us.MI_PER_KM
        assertEquals(mi / 45.0 * 60 /* 0.6.22 F5: margin no longer added here */, d.etaMin!!, 1e-6)
        assertTrue(d.etaMin!! < 200) }
    @Test fun b1_fasterGpsWins() { val d = MyPlans.pinValue(null as RoadRoute?, me, pin, 70.0)!!
        assertEquals(haversineKm(me, pin) * Us.MI_PER_KM / 70.0 * 60 /* 0.6.22 F5: margin no longer added here */, d.etaMin!!, 1e-6) }
    @Test fun b1_realEngineRouteUsed() { val r = RoadRoute(listOf(me, pin), 120.0, 95.0, emptyList(), "OSRM", emptyList(), estimate = false)
        val d = MyPlans.pinValue(r, me, pin, 0.0)!!; assertFalse(d.estimated); assertEquals(95.0, d.etaMin!!, 0.0)
        val est = r.copy(estimate = true); assertTrue(MyPlans.pinValue(est, me, pin, 0.0)!!.estimated) }
    @Test fun b2_statusPinAware() { val p = PlanInputs(pin = pin)
        assertNotEquals("No destination set", MyPlans.destStatus(p, null))
        assertEquals("No destination set", MyPlans.destStatus(PlanInputs(), null))
        assertTrue(MyPlans.destStatus(p, MyPlans.pinValue(null as RoadRoute?, me, pin, 0.0)).startsWith("Destination")) }
    @Test fun b5_userLabel() { assertEquals("Stay at destination: 0 h (tap to set)", MyPlans.STAY_AT_DEST_LABEL)
        assertFalse(Regex("\"[^\"\\n]*pending Chris").containsMatchIn(File("src/main/java/com/skiiwa/bugout/MyPlansScreen.kt").readText())) }
    @Test fun b4_hint() = assertEquals("Long-press anywhere on the map, or tap Cancel", MapPinHint.TEXT)   // 0.6.26 Da Vinci #11 wording
    @Test fun b3_pinModeOffAfterDrop() = assertTrue(File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText().contains("setPlans(plans.copy(pin = ll)); pinMode = false"))
    @Test fun b6_numberKeyboardAndResize() { assertTrue(File("src/main/java/com/skiiwa/bugout/MyPlansScreen.kt").readText().contains("KeyboardType.Decimal"))
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("adjustResize")) }
    @Test fun authorityInSettingsAndCall911() { val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("Authority levels")); assertEquals(5, AuthLevel.entries.size)
        assertTrue(Encyclopedia.CALL_LINE.contains("Call 911")); assertTrue(m.contains("Encyclopedia.CALL_LINE")) }
}
