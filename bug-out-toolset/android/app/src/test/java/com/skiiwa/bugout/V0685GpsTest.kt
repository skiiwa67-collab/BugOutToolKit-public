package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.85 GPS reliability: poll interval policy, mode defaults, dead reckoning, motion gate, age chip, trace format. */
class V0685GpsTest {
    private val speedsMps = listOf(0.5, 1.0, 2.0, 2.3, 4.0, 8.0, 13.4, 20.0, 24.6, 30.0, 40.0)

    @Test fun neverFiveMinutesWhileMovingAnyModeOrFlag() {
        for (m in GpsMode.entries) for (v in speedsMps) for (nav in listOf(false, true)) for (lp in listOf(false, true)) for (yaw in listOf(null, 0.0, 20.0)) {
            val i = GpsPolicy.intervalMs(m, v, yaw, nav, lp)
            if (GpsBand.of(v) != GpsBand.STOPPED) { assertTrue("$m $v $nav $lp $yaw -> $i", i <= GpsPolicy.MOVING_CAP_MS); assertNotEquals(300_000L, i) }
            assertTrue(i >= GpsPolicy.FASTEST_MS)
        }
    }
    @Test fun stoppedNeverFiveMinutesEither() { for (m in GpsMode.entries) for (lp in listOf(false, true)) assertTrue(GpsPolicy.intervalMs(m, 0.0, null, false, lp) < 300_000L) }
    @Test fun fastIsOneHzEverywhere() { for (v in speedsMps) assertEquals(1000L, GpsPolicy.intervalMs(GpsMode.FAST, v)) }
    @Test fun mediumAtLeastAsFastAsSaver() { for (v in speedsMps) assertTrue(GpsPolicy.intervalMs(GpsMode.MEDIUM, v) <= GpsPolicy.intervalMs(GpsMode.SAVER, v)) }
    @Test fun tightTurnForcesOneHz() { for (m in GpsMode.entries) assertEquals(1000L, GpsPolicy.intervalMs(m, 30.0, 25.0)) }
    @Test fun slowerIsFasterSampling() { assertTrue(GpsPolicy.intervalMs(GpsMode.MEDIUM, 4.0) <= GpsPolicy.intervalMs(GpsMode.MEDIUM, 30.0)) }
    @Test fun navAtLeastOneHzInMedium() { for (v in speedsMps) assertEquals(1000L, GpsPolicy.intervalMs(GpsMode.MEDIUM, v, null, nav = true)) }
    @Test fun backstopIsSixtySeconds() = assertEquals(60_000L, GpsPolicy.BACKSTOP_MS)

    @Test fun modeDefaultIsMedium() { assertEquals(GpsMode.MEDIUM, GpsMode.DEFAULT); assertEquals(GpsMode.MEDIUM, GpsMode.parse(null)); assertEquals(GpsMode.MEDIUM, GpsMode.parse("junk"))
        assertEquals(GpsMode.SAVER, GpsMode.parse("SAVER")); assertEquals(GpsMode.FAST, GpsMode.parse("FAST")) }
    @Test fun modeCopyHasNoPercentPromise() { for (m in GpsMode.entries) assertFalse(m.sentence.contains("%")); assertTrue(GpsMode.MEDIUM.sentence.startsWith("Recommended")) }
    @Test fun bands() { assertEquals(GpsBand.STOPPED, GpsBand.of(0.0)); assertEquals(GpsBand.STOPPED, GpsBand.of(null)); assertEquals(GpsBand.CRAWL, GpsBand.of(1.0))
        assertEquals(GpsBand.CITY, GpsBand.of(5.0)); assertEquals(GpsBand.ROAD, GpsBand.of(20.0)); assertEquals(GpsBand.HIGHWAY, GpsBand.of(30.0)) }

    @Test fun deadReckoningAdvancesNorth() { val r = DeadReckoner(); r.add(DeadReckoner.Fix(32.0, -96.8, 0, 10.0, 0.0))
        val p = r.predict(1000)!!; assertEquals(10.0, DeadReckoner.distM(32.0, -96.8, p.first, p.second), 0.2); assertTrue(p.first > 32.0) }
    @Test fun deadReckoningCapsAtThreeSeconds() { val r = DeadReckoner(); r.add(DeadReckoner.Fix(32.0, -96.8, 0, 10.0, 90.0))
        val a = r.predict(3000)!!; val b = r.predict(20_000)!!; assertEquals(a.first, b.first, 1e-9); assertEquals(a.second, b.second, 1e-9)
        assertEquals(30.0, DeadReckoner.distM(32.0, -96.8, b.first, b.second), 0.3) }
    @Test fun deadReckoningHoldsBelowTwoMps() { val r = DeadReckoner(); r.add(DeadReckoner.Fix(32.0, -96.8, 0, 1.5, 45.0)); assertEquals(32.0 to -96.8, r.predict(2000)) }
    @Test fun deadReckoningNullWithoutFix() = assertNull(DeadReckoner().predict(0))
    @Test fun deadReckoningTurnRate() { val r = DeadReckoner(); r.add(DeadReckoner.Fix(32.0, -96.8, 0, 10.0, 0.0)); r.add(DeadReckoner.Fix(32.0001, -96.8, 1000, 10.0, 20.0))
        assertEquals(20.0, r.yawDegS, 1e-6); assertEquals(-20.0, DeadReckoner.angleDiff(350.0, 10.0), 1e-9) }

    @Test fun motionGateHysteresis() { val g = MotionGate(); val on = 3.5 * GpsBand.MPS_PER_MPH; val off = 1.5 * GpsBand.MPS_PER_MPH
        assertFalse(g.update(on, 0)); assertFalse(g.update(on, 2000)); assertTrue(g.update(on, 3100))
        assertTrue(g.update(off, 4000)); assertTrue(g.update(off, 8000)); assertFalse(g.update(off, 9100)) }

    @Test fun ageChip() { val m = GpsMode.MEDIUM
        assertNull(GpsAgeChip.of(1500, 0, m, true)); assertEquals(GpsAgeChip.Chip("GPS 5s old", GpsAgeChip.Tone.GRAY), GpsAgeChip.of(5000, 0, m, true))
        assertEquals(GpsAgeChip.Tone.AMBER, GpsAgeChip.of(12_000, 0, m, true)!!.tone); assertTrue(GpsAgeChip.of(12_000, 0, m, true)!!.text.startsWith("⚠"))
        assertEquals("Saver · GPS 6s old", GpsAgeChip.of(6000, 0, GpsMode.SAVER, true)!!.text)
        assertEquals("Finding you…", GpsAgeChip.of(null, 2000, m, true)!!.text); assertEquals("⚠ No GPS · showing last known", GpsAgeChip.of(null, 11_000, m, true)!!.text) }

    @Test fun traceHeaderExact() = assertEquals("t_s,lat,lon,speed_mps,accuracy_m,fix,state,nav,bearing,fix_age_ms,provider,poll_band,gps_on,mode,interval_ms,mode_source", GpsTraceFormat.HEADER)
    @Test fun traceIsDebugAndPrivate() { val s = File("src/main/java/com/skiiwa/bugout/GpsHub.kt").readText()
        assertTrue(s.contains("BuildConfig.DEBUG")); assertTrue(s.contains("filesDir")); assertFalse(s.contains("getExternalStorage")) }
    @Test fun oldPollLoopGoneAndServiceDeclared() { val a = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertFalse(a.contains("delay(plan.gpsIntervalMs)")); val x = File("src/main/AndroidManifest.xml").readText()
        assertTrue(x.contains("FOREGROUND_SERVICE_LOCATION")); assertTrue(x.contains("android:foregroundServiceType=\"location\"")) }
}
