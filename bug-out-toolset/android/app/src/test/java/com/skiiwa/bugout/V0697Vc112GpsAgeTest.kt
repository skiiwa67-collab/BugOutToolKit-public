package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc113 item 5 AT5.22 (Da Vinci v1-e-d A1-MF1): B6 at MainActivity :161 (untouched) == GpsAge.ms > STALE_MS && fix != null. Synthetic (0,0) points. */
class V0697Vc112GpsAgeTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val lit = "val gpsStale = fix?.stale(nowMs) == true && (GpsHub.ageMs(nowMs) ?: Long.MAX_VALUE) > GpsFix.STALE_MS"
    /** Verbatim copy of the :161 right-hand side, with GpsHub.ageMs(nowMs) as [rawAgeMs]. */
    private fun b6(fix: GpsFix?, rawAgeMs: Long?, nowMs: Long) = fix?.stale(nowMs) == true && (rawAgeMs ?: Long.MAX_VALUE) > GpsFix.STALE_MS
    private fun viaAge(fix: GpsFix?, raw: Long?, now: Long) = (GpsAge.ms(fix?.timeMs, raw, now) ?: Long.MAX_VALUE) > GpsFix.STALE_MS && fix != null
    private fun f(t: Long) = GpsFix(LatLon(0.0, 0.0), t)
    private val now = 100_000_000L; private val S = GpsFix.STALE_MS

    @Test fun literalPinnedInSource() { assertTrue(src("MainActivity.kt").contains(lit)) }
    @Test fun truthTable() {
        data class Row(val fix: GpsFix?, val raw: Long?, val exp: Boolean)
        val rows = listOf(Row(null, 30_000, false), Row(null, null, false), Row(f(now - 360_000), null, true), Row(f(now - 360_000), 1_000, false),
            Row(f(now - 360_000), 360_000, true), Row(f(now - 10_000), 420_000, false), Row(f(now - S), S, false), Row(f(now - S - 1), S + 1, true))
        rows.forEachIndexed { i, r -> assertEquals("row ${i + 1}", r.exp, b6(r.fix, r.raw, now)); assertEquals("row ${i + 1}", r.exp, viaAge(r.fix, r.raw, now)) }
        // row 4: line hidden (1 s < HIDE_MS); row 6: line age 10 s -> amber at AMBER_MS
        assertNull(GpsAgeChip.of(GpsAge.ms(now - 360_000, 1_000, now), 60_000, GpsMode.DEFAULT, true))
        assertEquals(GpsAgeChip.Tone.AMBER, GpsAgeChip.of(GpsAge.ms(now - 10_000, 420_000, now), 60_000, GpsMode.DEFAULT, true)!!.tone)
    }
    @Test fun randomDrawsAndAmberInvariant() { val rnd = java.util.Random(113)
        repeat(10_000) { val fix = if (rnd.nextInt(5) == 0) null else f(now - rnd.nextInt(3 * S.toInt()).toLong())
            val raw = if (rnd.nextInt(5) == 0) null else rnd.nextInt(3 * S.toInt()).toLong()
            val b = b6(fix, raw, now); assertEquals(b, viaAge(fix, raw, now))
            if (b) assertEquals(GpsAgeChip.Tone.AMBER, GpsAgeChip.of(GpsAge.ms(fix?.timeMs, raw, now), 60_000, GpsMode.DEFAULT, fix != null)!!.tone) } }
}
