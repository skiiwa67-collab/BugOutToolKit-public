package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class DeclutterTest {
    @Test fun oldestPicksLargestAge() {
        assertEquals("3h", Declutter.oldest(listOf(LayerAge("A", "5m", 1), LayerAge("B", "3h", 1), LayerAge("C", "now", 1), LayerAge("D", "—", 0))))
    }
    @Test fun oneSheetAtATime() {
        assertEquals(MapSheet.DEST, Declutter.toggle(MapSheet.LAYERS, MapSheet.DEST))   // 0.6.96 F37: MapSheet.MODE folded into Search
        assertEquals(MapSheet.NONE, Declutter.toggle(MapSheet.DEST, MapSheet.DEST))
    }
    @Test fun modeChipUsesUsUnits() {
        Us.metric = false
        assertTrue(Declutter.modeChip(TravelMode.BIKE).contains("mph"))
    }
    @Test fun destLineOneLine() {
        Us.metric = false
        val l = Declutter.destLine("Mia at Dottie Lynn Rec", 8.69)
        assertTrue(l.startsWith("→ Mia · Dottie Lynn Rec · "))
        assertTrue(Declutter.destLine("Meet Mia at Dottie Lynn Rec (cap 100, CLOSED)", null) == "→ Mia · Dottie Lynn Rec"); assertTrue(l.endsWith("mi")); assertFalse(l.contains("\n"))
    }
    @Test fun liveSpeedFollowsUnits() {
        Us.metric = false
        assertEquals("9 mph", Declutter.speedLabel(4.0))          // 4 m/s = 8.95 mph
        assertEquals("🚲 9 mph", Declutter.modeChip(TravelMode.BIKE, 4.0))
        Us.metric = true
        assertEquals("14 km/h", Declutter.speedLabel(4.0))
        Us.metric = false
    }
    private fun fix(lat: Double, s: Long) = GpsFix(LatLon(lat, -96.8), s * 1000)
    @Test fun averageExcludesStops() {
        val t = TripStats(); val dLat = 0.009   // ~1.0 km per step
        t.add(fix(32.0, 0)); t.add(fix(32.0 + dLat, 600))          // 1 km in 10 min moving
        t.add(fix(32.0 + dLat, 1800))                               // 20 min stopped: ignored
        t.add(fix(32.0 + 2 * dLat, 2400))                           // 1 km in 10 min moving
        assertEquals(2.0, t.km, 0.02); assertEquals(1200.0, t.movingS, 0.1)
        assertEquals(1.667, t.avgMps()!!, 0.02)
    }
    @Test fun averageNeedsEnoughData() {
        val t = TripStats(); t.add(fix(32.0, 0)); t.add(fix(32.0005, 30)); assertNull(t.avgMps())
    }
    @Test fun etaFromAverage() {
        Us.metric = false
        val avg = 3.5 / 0.621371 / 3.6                              // 3.5 mph in m/s
        assertEquals(1200.0, TripEta.minutes(70 / 0.621371, avg), 0.5)   // 70 mi at 3.5 mph = 20 h
        assertEquals("~20 h moving (your avg)", TripEta.label(70 / 0.621371, avg, 30.0))
    }
    @Test fun etaFallsBackToEngine() {
        assertEquals("~1 h 35 min (route ETA)", TripEta.label(10.0, null, 95.0))
        assertNull(TripEta.label(null, null, null))
    }
    @Test fun chipShowsLiveAndAvg() {
        Us.metric = false
        assertEquals("🚲 9 · avg 7 mph", TripEta.chip(TravelMode.BIKE, 4.0, 3.13))
        assertEquals("🚲 9 mph", TripEta.chip(TravelMode.BIKE, null, null))
    }
    @Test fun shareCarriesEtaWithAge() {
        val d = FamilySync.locationDelta(LocationShare("me", LatLon(32.0, -96.8), 1000, false, 120.0, "avg", 900))
        assertEquals(120.0, EtaPayload.decode(d.payload)!!.etaMin!!, 0.0)   // 0.6.14: numeric v2 payload
    }
}
