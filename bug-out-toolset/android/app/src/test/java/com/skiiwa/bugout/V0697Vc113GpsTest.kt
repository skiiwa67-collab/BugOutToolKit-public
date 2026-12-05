package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc113 Saxon vc112-build should-fixes S1-S3 + the debug-only per-fix trace (R1). Synthetic points only (0,0 origin). */
class V0697Vc113GpsTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val m = 1.0 / 111_320.0
    private fun fx(north: Double, t: Long, acc: Double?, spd: Double? = null) = GpsFix(LatLon(north * m, 0.0), t, spd, acc)

    // S1: a held fix with no accuracy is unknown (worst), not 0 m
    @Test fun s1UnknownHeldAccuracyRatchets() {
        assertTrue(FixHold.take(fx(0.0, 0, null), fx(50.0, 1_000, 60.0), false))     // vc112 held this for 10 min
        assertTrue(FixHold.take(fx(0.0, 0, null), fx(5.0, 1_000, 300.0), false))
    }
    @Test fun s1DistanceRuleGuarded() {
        // known accuracy: unchanged (disjoint circles relocate, overlapping hold)
        assertTrue(FixHold.take(fx(0.0, 0, 90.0), fx(200.0, 1_000, 100.0), false))
        assertFalse(FixHold.take(fx(0.0, 0, 90.0), fx(150.0, 1_000, 100.0), false))
        // unknown held accuracy counts as 0 m for the distance rule, so infinity never blocks a relocation
        assertTrue(src("GpsPolicy.kt").contains("> acc + (held.accM ?: 0.0)) return true"))
        assertTrue(src("GpsPolicy.kt").contains("val accHeld = held.accM ?: Double.POSITIVE_INFINITY"))
        // a fix with no accuracy is still rejected (B2 unchanged)
        assertFalse(FixHold.take(fx(0.0, 0, null), fx(50.0, 1_000, null), false))
    }
    // S2: comment matches the raw-age logic; B6 behaviour unchanged
    @Test fun s2CommentAndB6() {
        val main = src("MainActivity.kt"); val line = main.lines().first { it.contains("val gpsStale = ") }
        assertTrue(line.contains("val gpsStale = fix?.stale(nowMs) == true && (GpsHub.ageMs(nowMs) ?: Long.MAX_VALUE) > GpsFix.STALE_MS"))
        assertFalse(line.contains("ages from the held fix")); assertTrue(line.contains("the RAW stream is old"))
    }
    // S3: the one-shots also move GpsHub.held, through the same hold
    @Test fun s3OneShotsUpdateHeld() {
        val main = src("MainActivity.kt"); val hub = src("GpsHub.kt")
        assertEquals(2, Regex("""f\.timeMs >= fix!!\.timeMs\) && GpsHub\.oneShot\(f\)\) fix = ShotOverride\.fix\(f\)""").findAll(main).count())
        assertFalse(main.contains("FixHold.take(fix, f, false)"))
        assertTrue(hub.contains("val took = FixHold.take(h, f, false); if (took) held = f"))
        assertTrue(hub.contains("if (h != null && f.timeMs < h.timeMs) return false"))
        // oneShot touches held only: never the raw fix / rate inputs
        val body = hub.substringAfter("fun oneShot(f: GpsFix)").substringBefore("return took }")
        for (bad in listOf("fix = ", "reRegister", "reckoner", "raw.", "bearing")) assertFalse(bad, body.contains(bad))
    }
    // R1 trace: debug-only, accuracy + provider, never coordinates
    @Test fun traceDebugOnlyNoCoordinates() {
        assertEquals("fix acc=46m prov=gps held", FixTrace.line(46.0, "gps", false))
        assertEquals("fix acc=none prov=network accepted", FixTrace.line(null, "network", true))
        assertEquals("fix acc=12m prov=? accepted oneshot", FixTrace.line(12.0, null, true, oneShot = true))
        val hub = src("GpsHub.kt")
        assertEquals(2, Regex("""if \(BuildConfig\.DEBUG\) BLog\.i\(FixTrace\.TAG\)""").findAll(hub).count())
        val fn = src("GpsPolicy.kt").substringAfter("object FixTrace").substringBefore("/** Da Vinci #1")
        for (bad in listOf("lat", "lng", ".at")) assertFalse(bad, fn.contains(bad))
    }
}
