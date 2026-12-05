package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 Hazmat: TomTom dimensions round UP (FDS clearance_test_vectors.json tomtom_request_height + Yard call 6). */
class V0697HazmatRoundUpTest {
    private val a = LatLon(32.7767, -96.7970); private val b = LatLon(33.0, -97.0)
    @Test fun metresRoundUp() {
        mapOf(4.1148 to "4.12", 4.112 to "4.12", 4.11 to "4.11", 4.0 to "4.00", 4.12 to "4.12", 4.1101 to "4.12", 3.8862 to "3.89")
            .forEach { (m, s) -> assertEquals("$m", s, TomTomHazmat.upM(m)) }
    }
    @Test fun kilogramsRoundUp() { assertEquals(20001, TomTomHazmat.upKg(20.0005)); assertEquals(20000, TomTomHazmat.upKg(20.0)) }
    @Test fun defaultTruckOnTheWire() {   // 13'6" = 4.1148 m -> 4.12 (never 4.11); 80,000 lb = 36,287.36 kg -> 36288; 72 ft = 21.9456 m -> 21.95
        val u = TomTomHazmat.url(a, b, Truck(), Hazmat.newTrip(b))
        assertTrue(u, u.contains("vehicleHeight=4.12&vehicleWeight=36288&vehicleLength=21.95")); assertFalse(u.contains("vehicleHeight=4.11"))
        assertTrue(TomTomHazmat.redact(TomTomHazmat.withKey(u, "SAMPLEKEY123")).endsWith("key=REDACTED"))
    }
    @Test fun oneHelperAndDisplayUnchanged() {
        val h = File("src/main/java/com/skiiwa/bugout/Hazmat.kt").readText()
        assertFalse(h.contains("vehicleHeight=%.2f")); assertFalse(h.contains("(truck.weightT * 1000).toInt()"))
        assertEquals(13.5, Truck().heightFt, 0.0); assertEquals(80_000.0, Truck().weightLb, 0.0)
    }
}
