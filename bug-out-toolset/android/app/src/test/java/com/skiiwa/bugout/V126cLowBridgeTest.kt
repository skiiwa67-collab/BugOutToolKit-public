package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V126cLowBridgeTest {
    private fun w(ft: Double) = Clearance.Warn("x", ft, "Main St", "osm", 1.0, LatLon(29.7, -95.2))
    @Test fun chipAgreesWithPopupRule() { val chk = FreightPack.RouteCheck(true, listOf(w(13.6), w(13.7)), 0)   // within +3 in, not below the rig
        assertEquals(Clearance.Kind.NONE, Clearance.caveat(chk, rigFt = 13.5).kind)
        assertEquals(Clearance.Kind.LOW, Clearance.caveat(FreightPack.RouteCheck(true, listOf(w(13.2)), 0), rigFt = 13.5).kind)
        assertEquals(Clearance.Kind.NONE, Clearance.caveat(FreightPack.RouteCheck(true, listOf(w(0.0)), 0), rigFt = 13.5).kind) }   // unposted never a conflict
    @Test fun popupPostedVsRig() { val t = Clear126.text(Clearance.Warn("13′2″", 13.17, "", "osm", 1.0, LatLon(0.0, 0.0)), 0.6, Truck(13.5))
        assertTrue(t, t.startsWith("⚠ 13′2″ posted · rig 13′6″")) }
}
