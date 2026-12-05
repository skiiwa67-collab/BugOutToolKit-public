package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 vc112 (Chris 3:46 / 3:55; Saxon gate): (A) browse recenter centres YOU (no Places end pad);
 *  (B) FixHold "lock on last GPS fix" B1-B6, rose feed + poll rate untouched (B4). Synthetic points only (0,0 origin). */
class V0697Vc112Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val m = 1.0 / 111_320.0                       // ~1 m of latitude in degrees
    private fun at(north: Double) = LatLon(north * m, 0.0)
    private fun fx(north: Double, t: Long, acc: Double?, spd: Double? = null) = GpsFix(at(north), t, spd, acc)

    // ---- (A) ----
    /** MapView padding model: right pad from chipsLeft (null -> 0), focal = middle of the padded box. */
    private fun focal(w: Float, h: Float, padStart: Float, padTop: Float, padBottom: Float, chipsLeft: Float?): Pair<Float, Float> {
        val right = chipsLeft?.let { (w - it).coerceAtLeast(0f) } ?: 0f
        return ((padStart + (w - right)) / 2f) to ((padTop + (h - padBottom)) / 2f)
    }
    @Test fun browseRecenterCentres() {
        val ma = src("MapView.kt")
        assertTrue(ma.contains("val chipsLeft = if (nav == null) null else (KeepOut.rects[D95.endPadKey(nav != null)] ?: KeepOut.rects[\"chips\"])?.left"))
        val w = 1080f; val h = 2000f; val pill = floatArrayOf(250f, 160f, 560f, 290f)   // synthetic "⌕ Places" pill (l, t, r, b) + 8dp
        val chipsLeftBrowse: Float? = null                                              // nav == null -> null (the fix)
        val (x, y) = focal(w, h, 0f, 0f, 0f, chipsLeftBrowse)
        assertTrue("x ${x / w}", Math.abs(x - w / 2) <= 0.05f * w); assertTrue(Math.abs(y - h / 2) <= 0.05f * h)
        assertFalse("dot under the pill row", y in pill[1]..pill[3])
        // before the fix the Places pill's left edge was the right pad: focal pushed to ~23% (the bug)
        val (bx, _) = focal(w, h, 0f, 0f, 0f, pill[0]); assertTrue(bx / w < 0.30f)
    }
    @Test fun navAnd3dAndPlatesUnchanged() {
        val ma = src("MapView.kt")
        assertTrue(ma.contains("LaunchedEffect(map, padTopDp, padBottomDp, padStartDp, chipsLeft, cam3d != null) { if (cam3d != null) return@LaunchedEffect"))
        assertTrue(ma.contains("CameraUpdateFactory.paddingTo((padStartDp * d).toDouble(), (padTopDp * d).toDouble(), right, (padBottomDp * d).toDouble())"))
        assertTrue(ma.contains("val hi = (KeepOut.rects[D95.endPadKey(navNow.value)] ?: KeepOut.rects[\"chips\"])?.left"))   // hazard plates untouched
        assertEquals("rightStack", D95.endPadKey(true))
    }

    // ---- (B) B5 ----
    @Test fun heldNullAccepts() { assertTrue(FixHold.take(null, fx(0.0, 0, null), false)); assertTrue(FixHold.take(null, fx(0.0, 0, 900.0), false)) }
    @Test fun indoorHopsHeld() {
        var held = fx(0.0, 0, 90.0)
        for (i in 1..20) { val f = fx(if (i % 2 == 0) 0.0 else 90.0, i * 1_000L, 90.0)   // ~90 m hops at 90 m accuracy
            assertFalse("hop $i", FixHold.take(held, f, true)); if (FixHold.take(held, f, true)) held = f }
        assertEquals(0.0, held.at.lat, 1e-12)
    }
    @Test fun goodFixAccepted() = assertTrue(FixHold.take(fx(0.0, 0, 90.0), fx(40.0, 1_000, 10.0), true))
    @Test fun relocationAccepted() = assertTrue(FixHold.take(fx(0.0, 0, 90.0), fx(2_000.0, 1_000, 60.0), false))
    @Test fun noAccuracyRejected() { assertFalse(FixHold.take(fx(0.0, 0, 90.0), fx(5.0, 1_000, null), true)); assertFalse(FixHold.take(fx(0.0, 0, 90.0), fx(5.0, 1_000, null, 9.0), true)) }
    @Test fun networkSpeedRejected() {
        assertFalse(FixHold.take(fx(0.0, 0, 90.0), fx(50.0, 1_000, 90.0, 3.0), false))   // B3: network + speed 3 -> held
        assertTrue(FixHold.take(fx(0.0, 0, 90.0), fx(50.0, 1_000, 90.0, 3.0), true))     // GPS + hasSpeed + 3 m/s -> moving
        assertFalse(FixHold.take(fx(0.0, 0, 90.0), fx(50.0, 1_000, 90.0, null), true))   // no hasSpeed -> held
    }
    @Test fun tenMinuteCap() {
        assertFalse(FixHold.take(fx(0.0, 0, 90.0), fx(50.0, FixHold.MAX_HOLD_MS, 90.0), false))
        assertTrue(FixHold.take(fx(0.0, 0, 90.0), fx(50.0, FixHold.MAX_HOLD_MS + 1, 90.0), false))
    }

    // ---- (B) wiring, B4 (rose + rate untouched), B6 ----
    @Test fun wiring() {
        val hub = src("GpsHub.kt"); val main = src("MainActivity.kt")
        assertTrue(hub.contains("val took = FixHold.take(held, f, provider == LocationManager.GPS_PROVIDER); if (took) held = f"))   // vc113: + debug trace
        assertTrue(main.contains("snapshotFlow { GpsHub.held }"))
        assertEquals(2, Regex("""f\.timeMs >= fix!!\.timeMs\) && GpsHub\.oneShot\(f\)\) fix = ShotOverride\.fix\(f\)""").findAll(main).count())   // vc113 S3
        assertTrue(hub.contains("held?.let { h -> if (h === fix) reckoner.predict(now)"))
    }
    @Test fun roseAndRateUntouched() {
        val hub = src("GpsHub.kt"); val main = src("MainActivity.kt")
        // raw (rose / cluster speed + heading) is fed from every Location, after offer, regardless of FixHold
        assertTrue(hub.contains("        offer(f, brg, loc, loc.provider)\n        raw.forEach { runCatching { it(loc) } }"))
        // poll interval still keys off the RAW fix (unchanged), reckoner / motion / turn / band fed from every fix
        assertTrue(hub.contains("GpsPolicy.intervalMs(mode, fix?.speedMps, reckoner.yawDegS, nav, lowPower, turn.turning)"))
        assertTrue(hub.contains("        fix = f; lastProvider = provider; if (brg != null) bearing = brg\n"))
        assertTrue(hub.contains("reckoner.add(DeadReckoner.Fix(f.at.lat, f.at.lng, f.timeMs, f.speedMps, brg, f.accM))"))
        assertTrue(hub.contains("motion.update(f.speedMps, f.timeMs); turn.add(f.timeMs, brg, f.speedMps)"))
        assertFalse(Regex("""if \(!FixHold""").containsMatchIn(hub))   // no early return before the rate/rose inputs
        assertTrue(main.contains("GpsHub.addRaw(l)"))
        assertEquals(60_000L, GpsPolicy.BACKSTOP_MS)
    }
    @Test fun staleFromHeldButNotWhileRawArrives() {
        assertTrue(src("MainActivity.kt").contains("val gpsStale = fix?.stale(nowMs) == true && (GpsHub.ageMs(nowMs) ?: Long.MAX_VALUE) > GpsFix.STALE_MS"))
        assertTrue(src("GpsUi.kt").contains("GpsAgeChip.of(GpsHub.ageMs(now)"))   // age chip = raw stream age (no "GPS old" while fixes arrive)
    }
}
