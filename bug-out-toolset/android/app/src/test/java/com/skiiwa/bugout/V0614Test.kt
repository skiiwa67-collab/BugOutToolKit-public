package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Ignore
import org.junit.Test

class V0614Test {
    @Test fun etaPayloadV2RoundTrip() {
        val s = FamilySync.locationDelta(LocationShare("me", LatLon(32.7, -96.8), 1000, false, 29.4, "avg", 5000)).payload
        assertFalse(s.contains("|")); assertFalse(s.contains("min"))   // numbers, no display string
        val p = EtaPayload.decode(s)!!
        assertEquals(2, p.schemaVersion); assertEquals(29.0, p.etaMin!!, 0.01); assertEquals("avg", p.src); assertEquals(5000L, p.etaAt)
        assertEquals(32.7, p.lat, 1e-9); assertEquals(-96.8, p.lng, 1e-9)
    }
    @Test fun etaPayloadOldFormatAndUnknownFields() {
        val v1 = EtaPayload.decode("32.7,-96.8")!!; assertEquals(1, v1.schemaVersion); assertNull(v1.etaMin); assertEquals(-96.8, v1.lng, 1e-9)
        val v13 = EtaPayload.decode("32.7,-96.8|eta=~20 h|etaAt=1")!!; assertEquals(32.7, v13.lat, 1e-9)
        val fut = EtaPayload.decode("""{"schemaVersion":3,"lat":1.0,"lng":2.0,"etaMin":5,"src":"engine","etaAt":9,"newThing":true}""")!!
        assertEquals(5.0, fut.etaMin!!, 0.0); assertEquals(3, fut.schemaVersion)
        assertNull(EtaPayload.decode("garbage"))
    }
    @Test fun noEtaMeansNoEtaFields() {
        val s = FamilySync.locationDelta(LocationShare("me", LatLon(1.0, 2.0), 1, false)).payload
        assertFalse(s.contains("etaMin")); assertFalse(s.contains("src"))
    }
    @Test fun throttle30s150mOr10pct() {
        val t = ShareThrottle(); val a = LatLon(32.7, -96.8)
        assertTrue(t.should(a, 0, 60.0))
        assertFalse(t.should(LatLon(32.7005, -96.8), 10_000, 62.0))   // ~55 m, 10 s, +3%
        assertTrue(t.should(LatLon(32.702, -96.8), 12_000, 60.0))     // ~220 m
        assertFalse(t.should(LatLon(32.702, -96.8), 13_000, 60.0))
        assertTrue(t.should(LatLon(32.702, -96.8), 14_000, 50.0))     // ETA -17%
        assertTrue(t.should(LatLon(32.702, -96.8), 44_000, 50.0))     // 30 s
    }
    @Test fun nearestOpenSuggestionOnlyWhenClosed() {
        val hot = listOf(Hotspot("shelter", "Dottie Lynn Rec (CLOSED)", LatLon(32.80, -97.20), "t"),
            Hotspot("shelter", "Haltom Rec", LatLon(32.81, -97.21), "t"), Hotspot("shelter", "Far Gym", LatLon(33.2, -97.2), "t"),
            Hotspot("water", "Water tower", LatLon(32.80, -97.20), "t"))
        val a = NearestOpen.find(hot, "Meet Mia at Dottie Lynn Rec (cap 100, CLOSED)", LatLon(32.80, -97.20))!!
        assertEquals("Haltom Rec", a.h.name)
        Us.metric = false; assertTrue(NearestOpen.label(a).startsWith("Nearest open: Haltom Rec · ")); assertTrue(NearestOpen.label(a).endsWith(" mi"))
        assertNull(NearestOpen.find(hot, "Meet Mia at Haltom Rec", LatLon(32.81, -97.21)))
    }
    @Test fun remainingDistanceCountsDown() {
        val path = listOf(LatLon(32.0, -97.0), LatLon(32.1, -97.0), LatLon(32.2, -97.0))
        val total = RouteProgress.remainingKm(path, null)!!
        val mid = RouteProgress.remainingKm(path, LatLon(32.1, -97.001))!!
        val near = RouteProgress.remainingKm(path, LatLon(32.19, -97.0))!!
        assertEquals(total / 2, mid, 0.3); assertTrue(near < mid); assertTrue(near < 1.5)
        val e1 = EtaCalc.of(mid, total, null, 30.0)!!; assertEquals("engine", e1.src); assertEquals(15.0, e1.min, 0.6)
        assertEquals("avg", EtaCalc.of(mid, total, 1.0, 30.0)!!.src)
    }
    @Test fun jitterIsNotMovement() {
        val t = TripStats(); var ms = 0L
        repeat(200) { i -> t.add(GpsFix(LatLon(32.7 + (if (i % 2 == 0) 0.0001 else 0.0), -96.8), ms, accM = 15.0)); ms += 5_000 }   // ~11 m jitter
        assertEquals(0.0, t.km, 1e-9); assertNull(t.avgMps())
        val w = TripStats(); ms = 0
        repeat(100) { i -> w.add(GpsFix(LatLon(32.7 + i * 0.0003, -96.8), ms, speedMps = 1.4, accM = 8.0, speedAccOk = true)); ms += 20_000 }   // ~33 m / 20 s
        assertTrue(w.km > 3.0); assertEquals(1.67, w.avgMps()!!, 0.2)
    }
    @Test fun speedOnlyFromFreshFix() {
        val f = GpsFix(LatLon(0.0, 0.0), 1_000, speedMps = 3.0)
        assertEquals(3.0, SpeedGate.live(f, 5_000)!!, 0.0); assertNull(SpeedGate.live(f, 12_000))
        Us.metric = false; assertEquals("🚲 — mph", TripEta.chip(TravelMode.BIKE, null, null, navigating = true))
    }
    @Test fun cancelledEngineJobDoesNotCrash() {
        val lock = EngineLock(); var out: Any? = "unset"; var err: Throwable? = null
        val th = Thread { try { Thread.currentThread().interrupt(); out = lock.run<String?>(null) { "ran" } } catch (e: Throwable) { err = e } }
        th.start(); th.join()
        assertNull(err); assertNull(out)
        assertEquals("ok", lock.run("x") { "ok" })
    }
    @Test fun routeGenDropsSuperseded() { val g = RouteGen.current; assertFalse(RouteGen.stale(g)); RouteGen.next(); assertTrue(RouteGen.stale(g)) }
    @Test fun trafficOfflineCachedLabel() {
        assertEquals(Traffic.Status.OFFLINE_CACHED, Traffic.status(true, true, false, 1L, 2L))
        assertTrue(Traffic.label(Traffic.Status.OFFLINE_CACHED, 1L, 2L).startsWith("offline (cached)"))
        assertEquals("Shares the map area you view with TomTom.", Traffic.PRIVACY_NOTE); assertEquals(0.5f, Traffic.OPACITY, 0f)
    }
    @Test fun oneLineSheetAndWhy() {
        Us.metric = false
        assertEquals("→ Mia · Dottie Lynn Rec · 5.4 mi · ~29 min", Declutter.destLine("Meet Mia at Dottie Lynn Rec (cap 100, CLOSED)", 8.69, 29.0))
        assertEquals("Meet Mia — both heading toward each other", Declutter.why("Meet Mia at Dottie Lynn Rec", "because Mia is nearby (earthquake: both route toward each other)"))
    }
    @Test fun versionLabel() = assertEquals("0.6.97 (143)", Declutter.version(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
    @Test fun shortEta() { assertEquals("29 min", TripEta.short(29.0)); assertEquals("1h 02m", TripEta.short(62.0)); assertEquals("20h", TripEta.short(1200.0)) }
    // 0.6.34 (tinkabot cleanup): un-ignored. B1 family-key sealing shipped in 0.6.20 (FamilySync.familyPub); with a family key set,
    // the delta payload carries no plaintext lat/lng.
    @Test fun noPlaintextLatLngInDeltaPayload() {
        try { FamilySync.familyPub = VaultCore.familyKeyPair().public
            val s = FamilySync.locationDelta(LocationShare("me", LatLon(32.7767, -96.797), 1, false)).payload
            assertFalse(s.contains("32.7767")); assertFalse(s.contains("-96.797"))
        } finally { FamilySync.familyPub = null }
    }
}
