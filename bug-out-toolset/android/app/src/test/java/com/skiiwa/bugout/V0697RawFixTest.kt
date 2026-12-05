package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc113 MF S4 (Saxon vc112 build gate; Chris "Dont break my speed compass rose!"): the nav mph readout (SpeedGate.live) and
 *  arrival detection (ArrivalWatch) read the RAW fix exactly as in vc111, never the FixHold-held dot. Synthetic points only. */
class V0697RawFixTest {
    private val main = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    private val m = 1.0 / 111_320.0
    private fun fx(north: Double, t: Long, acc: Double?, spd: Double? = null) = GpsFix(LatLon(north * m, 0.0), t, spd, acc)

    @Test fun navMphAndArrivalReadRaw() {
        assertTrue(main.contains("SpeedGate.live(rawFix, System.currentTimeMillis())"))
        assertTrue(main.contains("ArrivalWatch(navActive, pinD, rawFix, nowMs,"))
        assertFalse(main.contains("SpeedGate.live(fix,"))
        assertFalse(main.contains("ArrivalWatch(navActive, pinD, fix,"))
    }
    @Test fun rawFixIsTheVc111Feed() {
        // the stream collector is vc111's line verbatim, on GpsHub.fix (raw), into rawFix
        assertTrue(main.contains("snapshotFlow { GpsHub.fix }.collect { f -> if (f != null && ShotOverride.simMps == null && (rawFix == null || f.timeMs >= rawFix!!.timeMs)) rawFix = ShotOverride.fix(f) }"))
        // both one-shots feed rawFix with vc111's condition (no FixHold)
        assertEquals(2, Regex("""if \(f != null && \(rawFix == null \|\| f\.timeMs >= rawFix!!\.timeMs\)\) rawFix = ShotOverride\.fix\(f\)""").findAll(main).count())
        // nothing held ever reaches rawFix
        main.lines().filter { it.contains("rawFix = ") }.forEach { assertFalse(it, it.contains("held") || it.contains("FixHold")) }
    }
    @Test fun heldFixWouldHaveBlankedMph() { Tunables.reset()
        // a 90 m network fix while moving is HELD for the dot, but its raw speed still reaches the nav readout
        val held = fx(0.0, 0, 10.0); val raw = fx(20.0, 1_000, 90.0, spd = 13.4)
        assertFalse(FixHold.take(held, raw, gps = false))
        assertEquals(13.4, SpeedGate.live(raw, 1_500)!!, 0.0)
    }
}
