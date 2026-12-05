package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0619Test {
    private val pin = LatLon(32.83, -96.79); private val me = LatLon(32.78, -96.80)
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun b2_needsLocationOnlyWithoutAnyDistance() {
        val noLoc = MyPlans.pinValue(null as RoadRoute?, null, pin, null)
        val active = MyPlans.Dest(5.0, 10.0, "active route", false, null)
        val d = MyPlans.dest(PlanInputs(pin = pin), noLoc, active)!!
        assertEquals(5.0, d.distMi!!, 0.0); assertFalse(MyPlans.showNeedsLocation(d, PlanInputs(pin = pin)))
        val none = MyPlans.dest(PlanInputs(pin = pin), noLoc, null); assertTrue(MyPlans.showNeedsLocation(none, PlanInputs(pin = pin)))
        val lk = MyPlans.pinValue(null as RoadRoute?, me, pin, null, fromLastKnown = true)
        assertFalse(MyPlans.showNeedsLocation(lk, PlanInputs(pin = pin))); assertTrue(lk!!.source.contains("last known location")) }
    @Test fun n2_bannerAtBottomWrapsCancelVisible() { val m = src("MainActivity.kt")
        assertTrue(m.contains("0.6.19 N2")); assertTrue(m.contains("MapPinHint.TEXT, color = Color(0xFFB8B8B8), fontSize = 16.sp, maxLines = 2"))
        assertFalse(m.contains("padding(top = MapPinHint.TOP_DP.dp")) }
    @Test fun plansScrollHoisted() { assertTrue(src("MainActivity.kt").contains("ScrollState.Saver")); assertTrue(src("MyPlansScreen.kt").contains("scroll ?: rememberScrollState()")) }
    @Test fun n1_splashMin600() = assertEquals(600L, MainActivity.SPLASH_MIN_MS)
}
