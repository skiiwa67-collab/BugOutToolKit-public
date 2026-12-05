package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #4: the limit sign holds the last valid limit; it hides only when truly off-road. Synthetic points only. */
class V0690LimitHoldTest {
    private val a = LatLon(10.0, 20.0); private val b = LatLon(10.0, 20.001)
    private fun seg(id: String, mph: Int?) = """{"projectedPoints":[{"properties":{"routeIndex":0}}],"route":[{"geometry":{"coordinates":[[20.0,10.0],[20.001,10.0]]},"properties":{"id":"$id"""" +
        (mph?.let { ""","speedLimits":{"value":$it,"unit":"mph"}""" } ?: "") + "}}]}"
    @Test fun holdLastLimit() { var t = 0L; var snap: String? = seg("s1", 55)
        val c = SpeedLimitCache({ u -> if (u.contains("snapToRoads")) snap else null }, { t })
        assertEquals(55, c.held("K", listOf(a, b)))
        t += 4_000; assertEquals("rate-limited off the segment: hold, never a dash", 55, c.held("K", listOf(LatLon(10.01, 20.01))))
        t += 8_000; snap = seg("svc", null); assertEquals("null maxspeed / service-road flip: hold", 55, c.held("K", listOf(LatLon(10.02, 20.02), LatLon(10.02, 20.021))))
        t += 8_000; snap = null; assertEquals("network failure: hold", 55, c.held("K", listOf(LatLon(10.03, 20.03), LatLon(10.03, 20.031))))
        t += 8_000; snap = seg("s2", 45); assertEquals(45, c.held("K", listOf(LatLon(10.04, 20.04), LatLon(10.04, 20.041)))) }
    @Test fun hidesOnlyWhenTrulyOffRoad() { var t = 0L; var snap: String? = seg("s1", 55)
        val c = SpeedLimitCache({ u -> if (u.contains("snapToRoads")) snap else null }, { t })
        assertEquals(55, c.held("K", listOf(a, b))); snap = """{"route":[]}"""
        t += 8_000; assertEquals("one off-road answer is a debounce, not a hide", 55, c.held("K", listOf(LatLon(10.05, 20.05), LatLon(10.05, 20.051))))
        t += 8_000; assertNull("off-road held 8 s: hide", c.held("K", listOf(LatLon(10.06, 20.06), LatLon(10.06, 20.061)))) }
    @Test fun holdUnit() { val h = LimitHold()
        assertEquals(60, h.update(60, SpeedLimitCache.Kind.LIMIT, 0)); assertEquals(60, h.update(null, SpeedLimitCache.Kind.SKIP, 1_000))
        assertEquals(60, h.update(null, SpeedLimitCache.Kind.OFF_ROAD, 2_000)); assertEquals(60, h.update(null, SpeedLimitCache.Kind.NO_LIMIT, 5_000))   // back on a road: debounce restarts
        assertEquals(60, h.update(null, SpeedLimitCache.Kind.OFF_ROAD, 6_000)); assertNull(h.update(null, SpeedLimitCache.Kind.OFF_ROAD, 14_000)) }
    @Test fun wired() { assertTrue(File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText().contains("limitCache.held(key, trail)")) }
}
