package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.64: speed card second line, empty dash, mode pill, sheet wrap, shot destination, themes, nav-3d driving view. */
class V0664Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun md5(f: File) = java.security.MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    private val dir = File("src/main/assets/themes")

    @Test fun speedCardSecondLineFits() {   // 0.6.66: the old 120×80 card constants are gone (dial since 0.6.65)
        // 0.6.65: the card is replaced by the dial; "mph" and "avg N" are two separate lines inside the ring (v1.3.1/1.3.2).
        val g = src("SpeedDial.kt"); assertTrue(g.contains("\"avg \${Math.round(avgMph)}\"")); assertFalse(g.contains("lineHeight = 48.sp"))
        assertEquals("mph · avg 30", SpeedSign.line2("mph", 30.0)); assertEquals("mph · avg 7.5", SpeedSign.line2("mph", 7.5)) }
    @Test fun overLabelOnEveryTheme() { assertEquals("▲ OVER", SpeedSign.OVER_LABEL)
        // 0.6.65: the dial's over-limit tab ("▲" + "+N", amber border) is the text cue on every theme (no per-theme branch).
        val g = src("SpeedDial.kt"); assertTrue(g.contains("HaloText(\"▲\", amber") && g.contains("HaloText(\"+\$n\"")); assertFalse(g.contains("\"night-ops\") Text(")) }
    @Test fun oneEmptyDash() { assertEquals(SpeedSign.EMPTY, SpeedSign.limitText(null)); assertEquals(SpeedSign.EMPTY, SpeedSign.speedText(null))
        val g = src("SpeedDial.kt"); assertTrue(g.contains("if (limit == null) EmptyDash(")); assertTrue(g.contains("if (mph == null) EmptyDash(")) }   // 0.6.65: dial
    @Test fun pillFollowsRouteMode() { assertEquals(TravelMode.ENGINE, TripEta.pillMode(true, TravelMode.ENGINE, TravelMode.FOOT))
        assertEquals(TravelMode.FOOT, TripEta.pillMode(false, TravelMode.ENGINE, TravelMode.FOOT))
        assertTrue(src("MainActivity.kt").contains("TripEta.pill(TripEta.pillMode(navActive, navRoute?.mode ?: navMode, tier))")) }
    @Test fun sheetStepWraps() { assertEquals(2, NavSpec.PEEK_STEP_LINES); assertTrue(src("NavGuide.kt").contains("Text(NavPeek95.title(label)"))   /* 0.6.95 PEEK trim: the step lives on the card; PEEK = "To <dest>" + Trip details */ }
    @Test fun shotDestinationIsPublic() { val d = File("src/debug/java/com/skiiwa/bugout/ShotOverride.kt").readText()
        assertTrue(d.contains("val PUBLIC_DEST = LatLon(32.7555, -97.3308)")); assertTrue(d.contains("fun dest(p: LatLon?): LatLon? = if (on && p != null) PUBLIC_DEST else p"))
        assertTrue(File("src/release/java/com/skiiwa/bugout/ShotOverride.kt").readText().contains("fun dest(p: LatLon?): LatLon? = p"))
        assertTrue(src("MainActivity.kt").contains("val pinD = ShotOverride.dest(plans.pin)")) }
    @Test fun themesVerbatim() { assertEquals("3026861e7fd9e60bbfd701c5a92c04c8", md5(File(dir, "helios.json")))   // 0.6.97 json-v3b-2
        assertEquals("3cd7cdbceae0cc4ad8ff97ec5bc7fe3c", md5(File(dir, "saxon-theme.json"))); assertEquals(Nav3d.LOCKED_MD5, md5(File(dir, "functional-locked.json"))) }
    @Test fun heliosShieldKeyline() { assertTrue(src("Shields.kt").contains("sh?.keyline ?: sh?.interstate?.border")); assertTrue(src("AppTheme.kt").contains("R.optString(\"keyline\")")) }

    // nav-3d SPEC
    @Test fun pitchStops() { assertEquals(45.0, Nav3d.pitch(14.0), 1e-9); assertEquals(52.5, Nav3d.pitch(15.5), 1e-9); assertEquals(60.0, Nav3d.pitch(17.0), 1e-9)
        assertEquals(60.0, Nav3d.pitch(19.0), 1e-9); assertEquals(45.0, Nav3d.pitch(10.0), 1e-9) }
    @Test fun zoomBySpeed() { assertEquals(17.0, Nav3d.zoomFor(34.0), 0.0); assertEquals(16.0, Nav3d.zoomFor(35.0), 0.0); assertEquals(16.0, Nav3d.zoomFor(55.0), 0.0); assertEquals(15.0, Nav3d.zoomFor(56.0), 0.0) }
    @Test fun autoHysteresis() { val a = Nav3d.Auto(); repeat(4) { assertFalse(a.tick(20.0, false)) }; assertTrue(a.tick(20.0, false))
        repeat(20) { assertTrue(a.tick(10.0, false)) }   // 8–15 gap holds
        repeat(60) { assertTrue(a.tick(0.0, false)) }   // 0.6.65 stop-hold: stopped never drops to flat
        val b = Nav3d.Auto(); repeat(10) { assertFalse(b.tick(40.0, true)) } }   // never turns ON on foot
    @Test fun footHoldsOnceOn() { val a = Nav3d.Auto(); repeat(5) { a.tick(30.0, false) }; assertTrue(a.shown); assertTrue(a.tick(30.0, true)) }   // 0.6.65: only the toggle
    @Test fun manualPinsUntilTripEnds() { val a = Nav3d.Auto(); a.toggle(); assertTrue(a.shown); repeat(30) { assertTrue(a.tick(0.0, false)) }
        a.endTrip(); assertFalse(a.shown); assertNull(a.manual) }
    @Test fun bearingSmoothing() { val b = Nav3d.Bearing(); assertNull(b.update(90.0, 3.0, 1.0)); assertEquals(90.0, b.update(90.0, 20.0, 1.0)!!, 1e-9)
        assertEquals(90.0, b.update(92.0, 20.0, 1.0)!!, 1e-9)   // deadband
        val v = b.update(270.0, 20.0, 1.0)!!; assertEquals(90.0, Math.abs(Nav3d.delta(90.0, v)), 1e-6)   // capped 90°/s
        assertEquals(v, b.update(0.0, 2.0, 1.0)!!, 0.0) }   // held below 5 mph
    @Test fun course() { assertEquals(0.0, Nav3d.course(LatLon(32.0, -97.0), LatLon(32.001, -97.0))!!, 0.5); assertEquals(90.0, Nav3d.course(LatLon(32.0, -97.0), LatLon(32.0, -96.999))!!, 0.5)
        assertNull(Nav3d.course(LatLon(32.0, -97.0), LatLon(32.00001, -97.0))) }
    @Test fun youAt67Percent() { val h = 489f; val x = Nav3d.youExtraTopDp(h); assertEquals(0.67 * h, (h / 2 + x / 2).toDouble(), 0.5) }
    @Test fun skyMatchesSpecAndGate() { assertEquals(Nav3d.Sky("#000000", "#050302", "#000000"), Nav3d.sky("night-ops", "#000000"))
        assertTrue(ThemeCheck.lum(Nav3d.sky("night-ops", "#000000").bottom) <= 0.002); assertTrue(Nav3d.sky("da-vinci", "#F2E8D2").sfumato)
        val d = Nav3d.sky("helios", "#10131A"); assertEquals("#10131A", d.fog); assertTrue(ThemeCheck.lum(d.top) <= ThemeCheck.lum("#10131A") + 0.01) }
    @Test fun lockedBlockMatchesCode() { val o = org.json.JSONObject(File(dir, "functional-locked.json").readText()).getJSONObject("nav3d")
        val c = o.getJSONObject("camera"); assertEquals(600, c.getInt("transition_ms")); assertEquals(Nav3d.TRANSITION_MS, c.getInt("transition_ms"))
        val p = c.getJSONObject("pitch_deg_by_zoom"); Nav3d.PITCH.forEach { (z, d) -> assertEquals(d, p.getDouble("$z"), 0.0) }
        val t = o.getJSONObject("toggle"); assertEquals(Nav3d.TOGGLE_DP, t.getInt("visual_dp")); assertEquals(Nav3d.TOGGLE_HIT_DP, t.getInt("hit_dp")) }
    @Test fun toggleTopSlotAndCamera() { val g = src("NavGuide.kt"); assertTrue(g.indexOf("onToggle3d?.let { View3dToggle(") < g.indexOf("B(\"◫\", \"nav:layers\""))
        assertFalse(g.substringAfter("fun View3dToggle").substringBefore("@Composable fun MapControls").contains("D55E00"))
        val m = src("MapView.kt"); assertTrue(m.contains(".tilt(c.pitch).bearing(c.bearing)")); assertTrue(m.contains(".tilt(0.0).bearing(0.0)")) }
    @Test fun noBuildingsOrFxYet() { val all = File("src/main/java/com/skiiwa/bugout").listFiles()!!.joinToString("") { it.readText() }
        assertFalse(all.contains("FillExtrusionLayer")); assertFalse(all.contains("route_fx\"")) }
}
