package com.skiiwa.bugout

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Hazmat v1.2 (67df3b54) + yard-hazmat v1.2 H1-H23 + skippy-hazmat B1-B3/C1-C4. */
class V0687HazmatTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    private val a = LatLon(32.7767, -96.7970); private val b = LatLon(29.7604, -95.3698)
    private val on = Hazmat.Trip(Hazmat.pinKey(b)!!, on = true)
    private fun vj(t: Hazmat.Trip?) = JSONObject(ValhallaJson.routeRequest(Hazmat.req(RouteReq(listOf(a, b), TravelMode.SEMI), t)))
    private val tt200 = """{"routes":[{"summary":{"lengthInMeters":10000,"travelTimeInSeconds":600},"legs":[{"points":[{"latitude":32.0,"longitude":-96.0},{"latitude":32.05,"longitude":-96.0}]}],
        "guidance":{"instructions":[{"routeOffsetInMeters":0,"travelTimeInSeconds":0,"message":"Leave from Main St"},{"routeOffsetInMeters":4000,"travelTimeInSeconds":240,"message":"Turn left onto Elm St"}]}}],
        "report":{"effectiveSettings":[{"key":"travelMode","value":"truck"},{"key":"vehicleLoadType","value":"USHazmatClass3"}]}}"""

    @Test fun h1_newTripAlwaysOff() { assertFalse(Hazmat.newTrip(b).on); assertTrue(Hazmat.newTrip(b).classes.isEmpty())
        assertTrue(m.contains("hzTrip = Hazmat.newTrip(p)")); assertTrue(m.contains("fun endNav() { navPreview = false; hzTrip = null")) }
    @Test fun h2_onlineRequestHasTruckAndAllNineClasses() { val u = TomTomHazmat.url(a, b, Truck(), on)
        assertTrue(u.contains("travelMode=truck")); assertEquals(9, Regex("vehicleLoadType=USHazmatClass\\d").findAll(u).count())
        assertEquals(listOf("USHazmatClass3"), Hazmat.loadTypes(on.copy(classes = setOf(3)))); assertFalse(u.contains("key=")) }
    @Test fun h3h4_toggleRebuildsRequest() { assertTrue(vj(on).getJSONObject("costing_options").getJSONObject("truck").getBoolean("hazmat"))
        assertFalse(vj(on.copy(on = false)).getJSONObject("costing_options").toString().contains("hazmat"))
        assertTrue(m.contains("bridgeEx, hzOn, pinHold, pinViaAt) {"))   /* vc113: + held pin keys */   // flag is a reroute key: one reroute per (debounced) change
        assertTrue(m.contains("hzTrip = it.copy(on = !it.on)")) }
    @Test fun h5_neverInPrefsOrProfile() { listOf("MainActivity.kt", "Hazmat.kt", "HazmatUi.kt").forEach { f -> val s = File("src/main/java/com/skiiwa/bugout/$f").readText()
        assertFalse(f, Regex("put(Boolean|String|Int)\\(\"[^\"]*haz", RegexOption.IGNORE_CASE).containsMatchIn(s)) }
        assertTrue(m.contains("rememberSaveable(stateSaver = Hazmat.SAVER)")) }
    @Test fun h6_noEchoIsNotVerified() { val r = TomTomHazmat.parse(tt200.replace("vehicleLoadType", "other"))
        assertFalse(r.echoed); assertEquals(Hazmat.State.NOT_VERIFIED, Hazmat.state(on, Hazmat.Engine.ONLINE, r.route, r.echoed))
        val ok = TomTomHazmat.parse(tt200); assertTrue(ok.echoed); assertEquals(Hazmat.State.VERIFIED, Hazmat.state(on, Hazmat.Engine.ONLINE, ok.route, ok.echoed))
        assertEquals(2, ok.route!!.path.size); assertEquals(10.0, ok.route!!.km, 1e-9); assertEquals(2, ok.route!!.steps.size); assertEquals(4.0, ok.route!!.steps[0].km, 1e-9) }
    @Test fun h7_offlineAlwaysNotVerified() { val r = RoadRoute(listOf(a, b), 1.0, 1.0, emptyList(), "Valhalla", emptyList())
        assertEquals(Hazmat.State.NOT_VERIFIED, Hazmat.state(on, Hazmat.Engine.OFFLINE, r, echoed = true)); assertEquals(Hazmat.LINE_NOT, Hazmat.cardLine(Hazmat.State.NOT_VERIFIED)) }
    @Test fun h8_noRouteNeverRetriedOff() { assertEquals(Hazmat.State.NO_ROUTE, Hazmat.state(on, Hazmat.Engine.OFFLINE, null, false, noRoute = true))
        assertTrue(Hazmat.caveats(Hazmat.State.NO_ROUTE, on, false).contains(Hazmat.NO_ROUTE)); assertFalse(m.contains("copy(hazmat = false)")) }
    @Test fun h10h16_noTollOrTunnelAvoid() { val u = TomTomHazmat.url(a, b, Truck(), on); assertFalse(u.contains("avoid=")); assertFalse(vj(on).toString().contains("use_tolls")) }
    @Test fun h11_bannedWordsScan() { Hazmat.ALL_TEXT.forEach { assertFalse(it, Hazmat.banned(it)) }
        listOf("Hazmat route is safe", "legal route", "avoids 3 tunnels", "avoids N restricted tunnels/tolls", "avoids tolls").forEach { assertTrue(it, Hazmat.banned(it)) }
        assertEquals("Hazmat route · restricted roads in map data avoided", Hazmat.LINE_VERIFIED); assertEquals("⚠ Hazmat restrictions not checked · follow posted signs", Hazmat.LINE_NOT)
        assertFalse(File("src/main/java/com/skiiwa/bugout/HazmatUi.kt").readText().contains("toll", ignoreCase = true)) }
    @Test fun h12_keyRedacted() { val s = TomTomHazmat.withKey(TomTomHazmat.url(a, b, Truck(), on), "SAMPLEKEY123")
        assertFalse(TomTomHazmat.redact(s).contains("SAMPLEKEY123")); assertTrue(TomTomHazmat.redact(s).contains("key=REDACTED"))
        assertFalse(File("src/main/java/com/skiiwa/bugout/Hazmat.kt").readText().contains("BLog.i(\"BugOutHazmat\") { \"\$url")) }
    @Test fun h13_debounce() { val d = Hazmat.Debounce(); d.mark(1000); assertEquals(2000, d.waitMs(1000)); assertEquals(0, d.waitMs(3000)); assertTrue(m.contains("delay(hzDeb.waitMs(")) }
    @Test fun h14_offlineClassIsBooleanAndNotVerified() { val t = on.copy(classes = setOf(3)); val j = vj(t).toString()
        assertTrue(j.contains("\"hazmat\":true")); assertFalse(j.contains("Class")); assertEquals(Hazmat.State.NOT_VERIFIED, Hazmat.state(t, Hazmat.Engine.OFFLINE, RoadRoute(listOf(a, b), 1.0, 1.0, emptyList(), "Valhalla", emptyList()), false)) }
    @Test fun h19_savedStateRestoreOrEnd() { val t = on.copy(classes = setOf(3, 8)); assertEquals(t, Hazmat.load(Hazmat.save(t)))
        assertEquals(Hazmat.Restore.Resume(t), Hazmat.restore(b, t, semi = true))
        assertEquals(Hazmat.Restore.End, Hazmat.restore(b, null, semi = true))                       // bundle lost -> trip ends visibly, never resumes OFF
        assertEquals(Hazmat.Restore.End, Hazmat.restore(b, Hazmat.Trip("0.000000,0.000000", true), semi = true))   // another trip's record never carries over
        assertEquals(Hazmat.Restore.None, Hazmat.restore(null, null, true))
        assertTrue(m.contains("endNav(); hzEnded = true")); assertEquals("Trip ended · hazmat not restored. Pin kept: set hazmat, then tap Navigate.", Hazmat.ENDED)   // vc114 MF5
        assertEquals(0xFFE69F00, Hazmat.AMBER) }
    @Test fun h20_autoReroutesCarryFlag() { // off-route and GPS re-acquire reroutes go through the same effect, rebuilt from the trip
        assertTrue(m.contains("Hazmat.req(RouteReq(listOf(a, b), navMode, usedEx + bridgeEx), hzT)")); assertTrue(m.contains("engine.route(req)"))
        val re = Hazmat.req(RouteReq(listOf(LatLon(32.8, -96.8), b), TravelMode.SEMI, alternates = 2), on.copy(classes = setOf(3)))
        assertTrue(re.hazmat); assertEquals(setOf(3), re.hazClasses) }
    @Test fun h21_onlineToOfflineKeepsFlagAndRecomputes() { // TomTom failure (null) -> Valhalla with the same trip -> NOT_VERIFIED
        assertTrue(m.contains("hzOnline?.route?.takeIf { RoadOnly.isRoad(it) } ?: engine.route(req)"))
        assertTrue(vj(on).getJSONObject("costing_options").getJSONObject("truck").getBoolean("hazmat"))
        assertEquals(Hazmat.State.NOT_VERIFIED, Hazmat.state(on, Hazmat.Engine.OFFLINE, RoadRoute(listOf(a, b), 1.0, 1.0, emptyList(), "Valhalla", emptyList()), false)) }
    @Test fun h22_endpointOver50m() { val dest = LatLon(32.0, -96.0)
        assertTrue(Hazmat.endpointFar(listOf(a, LatLon(32.0006, -96.0)), dest)); assertFalse(Hazmat.endpointFar(listOf(a, LatLon(32.0003, -96.0)), dest))
        assertFalse(Hazmat.endpointFar(listOf(a, LatLon(32.0006, -96.0)), dest, gate = LatLon(32.0006, -96.0001)))
        assertTrue(Hazmat.caveats(Hazmat.State.VERIFIED, on, true).contains(Hazmat.LAST_STRETCH)) }
    @Test fun h23_backOnlineRebuildsClassFromTrip() { val t = on.copy(classes = setOf(3)); val first = TomTomHazmat.url(a, b, Truck(), t)
        vj(t)   // offline leg in between
        assertEquals(first, TomTomHazmat.url(LatLon(32.7767, -96.7970), b, Truck(), t)); assertTrue(first.contains("vehicleLoadType=USHazmatClass3")) }
    @Test fun c3_class7HrcqNotClaimed() { assertTrue(Hazmat.caveats(Hazmat.State.VERIFIED, on.copy(classes = setOf(7)), false).contains(Hazmat.HRCQ)) }
    @Test fun quotaFallsBackAt80Percent() { val q = Hazmat.Quota("202610", 15_999); assertTrue(q.allow(10_000, "202610")); q.used(10_000)
        assertFalse(q.allow(20_000, "202610")); assertTrue(q.allow(20_000, "202611")); val q2 = Hazmat.Quota(); q2.used(0); assertFalse(q2.allow(500, "")) }
    @Test fun closuresStayHardOnline() { assertTrue(File("src/main/java/com/skiiwa/bugout/Hazmat.kt").readText().contains("if (!t.on || excludes.isNotEmpty()) return null")) }
    @Test fun deltaOnlyFromRealSecondRequest() { val hz = RoadRoute(listOf(a, b), 10.0, 20.0, emptyList(), "TomTom", emptyList())
        assertNull(Hazmat.delta(hz, null)); assertEquals("+${Us.dist(1.0)} / +5 min vs normal truck route (est.)", Hazmat.delta(hz, hz.copy(km = 9.0, min = 15.0))) }
    @Test fun previewChipSemiOnly() { assertTrue(m.contains("onHazmat = if (navMode == TravelMode.SEMI && hzLive != null)")); assertTrue(Wire86.SHOTS.contains("hazmat")) }
}
