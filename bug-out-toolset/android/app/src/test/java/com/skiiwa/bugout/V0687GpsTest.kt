package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.*

/** 0.6.87 P0 GPS (Saxon Call 1 a-e): monotonic speed curve, turn boost, no slow/stop backoff, never slower than 0.6.85. */
class V0687GpsTest {
    private val speeds = listOf(null, 0.0, 0.5, 1.0, 1.9, 2.0, 2.1, 2.3, 3.0, 4.0, 8.0, 13.4, 20.0, 24.6, 30.0, 40.0, 60.0)
    private val flags = listOf(false, true)
    private fun all(f: (GpsMode, Double?, Double?, Boolean, Boolean, Boolean) -> Unit) {
        for (m in GpsMode.entries) for (v in speeds) for (yaw in listOf(null, 0.0, 5.0, 12.0)) for (nav in flags) for (lp in flags) for (tu in flags) f(m, v, yaw, nav, lp, tu) }

    /** Verbatim 0.6.85 (8470eb2) GpsPolicy.intervalMs, the build that passed Chris's driving test: the reference the rose/speed feed may never be slower than. */
    private fun v0685(mode: GpsMode, speedMps: Double?, yawDegS: Double?, nav: Boolean, lowPower: Boolean): Long {
        val table = mapOf(GpsMode.FAST to longArrayOf(1000, 1000, 1000, 1000, 1000), GpsMode.MEDIUM to longArrayOf(1000, 1000, 1000, 1500, 2000),
            GpsMode.SAVER to longArrayOf(3000, 2000, 3000, 4000, 5000))
        val band = GpsBand.of(speedMps); var ms = table.getValue(mode)[band.ordinal]
        if (band == GpsBand.STOPPED && lowPower) ms = 5000
        if (yawDegS != null && abs(yawDegS) >= 10.0 && band != GpsBand.STOPPED) ms = 1000
        if (nav) ms = min(ms, if (mode == GpsMode.SAVER) 2000L else 1000L)
        val v = speedMps ?: 0.0; if (v > 0.5) ms = min(ms, max(1000L, (10.0 / (v * 0.05) * 1000).toLong()))
        return ms.coerceIn(1000L, 5000L)
    }

    @Test fun roseAndSpeedNeverSlowerThan0685() = all { m, v, yaw, nav, lp, tu ->
        val now = GpsPolicy.intervalMs(m, v, yaw, nav, lp, tu)
        assertTrue("$m v=$v yaw=$yaw nav=$nav lp=$lp turn=$tu: $now > ${v0685(m, v, yaw, nav, lp)}", now <= v0685(m, v, yaw, nav, lp)) }

    @Test fun neverLongerAsSpeedDrops() { for (m in GpsMode.entries) for (nav in flags) for (lp in flags) for (tu in flags) {
        val iv = speeds.filterNotNull().sorted().map { GpsPolicy.intervalMs(m, it, null, nav, lp, tu) }
        for (k in 1 until iv.size) assertTrue("$m nav=$nav lp=$lp $iv", iv[k - 1] <= iv[k]) } }

    @Test fun slowOrStoppedIsOneSecondEveryMode() = all { m, v, yaw, nav, lp, tu ->
        if ((v ?: 0.0) < 2.0) assertEquals("$m $v", 1000L, GpsPolicy.intervalMs(m, v, yaw, nav, lp, tu)) }

    @Test fun fastMediumAndNavAreOneSecondMoving() = all { m, v, yaw, nav, lp, tu ->
        if (m != GpsMode.SAVER || nav) assertEquals(1000L, GpsPolicy.intervalMs(m, v, yaw, nav, lp, tu)) }

    @Test fun saverCoastsThreeSecondsOnlyOnStraights() {
        assertEquals(3000L, GpsPolicy.intervalMs(GpsMode.SAVER, 20.0)); assertEquals(3000L, GpsPolicy.intervalMs(GpsMode.SAVER, 2.3))
        assertEquals(1000L, GpsPolicy.intervalMs(GpsMode.SAVER, 2.1))                 // <5 mph: 0.6.85 was 2 s, so no coasting
        assertEquals(1000L, GpsPolicy.intervalMs(GpsMode.SAVER, 20.0, turning = true)); assertEquals(1000L, GpsPolicy.intervalMs(GpsMode.SAVER, 20.0, 12.0)) }

    @Test fun lowBatteryNeverSlowsAndSaverNeverOverThreeSeconds() = all { m, v, yaw, nav, _, tu ->
        assertEquals(GpsPolicy.intervalMs(m, v, yaw, nav, false, tu), GpsPolicy.intervalMs(m, v, yaw, nav, true, tu))
        assertTrue(GpsPolicy.intervalMs(m, v, yaw, nav, true, tu) <= 3000L) }

    @Test fun fiveMinutesStoppedStaysFresh() { val t = TurnDetector()   // 300 one-second fixes while parked: 1 s polling, no turn/arrow trigger
        for (s in 0 until 300) { assertFalse(t.add(s * 1000L, null, 0.0)); for (m in GpsMode.entries) assertEquals(1000L, GpsPolicy.intervalMs(m, 0.0, null, false, true, t.turning)) }
        val g = MotionGate(); for (s in 0 until 300) assertFalse(g.update(0.0, s * 1000L)) }

    @Test fun turnDetectorFifteenDegreesOverThreeSeconds() {
        val a = TurnDetector(); listOf(0.0, 5.0, 10.0).forEachIndexed { i, b -> assertFalse(a.add(i * 1000L, b, 10.0)) }; assertTrue(a.add(3000, 15.0, 10.0))
        val s = TurnDetector(); assertFalse(s.add(0, 90.0, 25.0)); assertTrue(s.add(3000, 110.0, 25.0))      // Saver 3 s gap still sees the turn
        val j = TurnDetector(); for (k in 0 until 20) assertFalse(j.add(k * 1000L, if (k % 2 == 0) 357.0 else 3.0, 25.0))   // straight jitter across north
        val slow = TurnDetector(); assertFalse(slow.add(0, 0.0, 1.5)); assertFalse(slow.add(1000, 90.0, 1.5))           // <2 m/s: bearing is noise
        val settle = TurnDetector(); listOf(0.0, 20.0, 40.0, 40.0, 40.0, 40.0, 41.0).forEachIndexed { i, b -> settle.add(i * 1000L, b, 15.0) }; assertFalse(settle.turning)
        assertEquals(15.0, TurnDetector.DEG, 0.0); assertEquals(3000L, TurnDetector.WINDOW_MS) }

    @Test fun dialFeedIsTheSameListenerNoNewThrottle() {
        val a = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText(); val h = File("src/main/java/com/skiiwa/bugout/GpsHub.kt").readText()
        assertTrue(a.contains("snapshotFlow { GpsHub.held }.collect")); val line = a.lines().first { it.contains("snapshotFlow { GpsHub.held }") }
        for (bad in listOf("debounce", "sample(", "throttle", "delay(")) assertFalse(line.contains(bad))
        assertTrue(h.contains("QUALITY_HIGH_ACCURACY") && h.contains("turn.turning") && h.contains("requestLocationUpdates(p, want, 0f, listener"))
        assertFalse(File("src/main/java/com/skiiwa/bugout/GpsPolicy.kt").readText().contains("longArrayOf(3000, 2000")) }

    @Test fun traceHasModeIntervalSourceAtEnd() {
        assertTrue(GpsTraceFormat.HEADER.endsWith(",gps_on,mode,interval_ms,mode_source"))
        val r = GpsTraceFormat.row(1, null, null, 3.0, 5.0, true, "fg", false, 90.0, 400, "gps", GpsBand.CITY, true, GpsMode.SAVER, 3000, "user").split(",")
        assertEquals(GpsTraceFormat.HEADER.split(",").size, r.size); assertEquals(listOf("SAVER", "3000", "user"), r.takeLast(3))
        assertEquals(16, GpsTraceFormat.row(1, null, null, null, null, false, "fg", false, null, null, null, null, false).split(",").size)
        val h = File("src/main/java/com/skiiwa/bugout/GpsHub.kt").readText(); assertTrue(h.contains("modeSource = \"user\"") && h.contains("else \"default\"")) }

    /** Lifecycle (skippy Rev 2.2) L5/L6 static checks; L1-L4 need the phone. */
    @Test fun lifecycleSwipeStopsNoAutoRestart() {
        val h = File("src/main/java/com/skiiwa/bugout/GpsHub.kt").readText(); val x = File("src/main/AndroidManifest.xml").readText()
        assertTrue(h.contains("override fun onTaskRemoved(rootIntent: Intent?) { GpsHub.release(OWNER); stopSelf() }")); assertTrue(h.contains("removeUpdates(listener)"))
        assertFalse(h.contains("START_STICKY")); assertFalse(x.contains("BOOT_COMPLETED")); assertFalse(x.contains("ACCESS_BACKGROUND_LOCATION")) }
}