package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.66 fixes batch: Skippy BREAK-IT freeze, trucker reviews, Helios day audit, codex v1.8 Night Ops, Saxon shot nits. */
class V0666Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val dir = File("src/main/assets/themes"); private val themes by lazy { Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }) }
    // codex v1.8
    @Test fun nightOpsYouDimmed() { val n = themes.ok.first { it.file == "night-ops.json" }
        assertEquals("#4081A4", n.youLabel.fg); assertEquals("#366984", n.youLabel.border); assertNotNull(n.youDot); assertEquals("#366984", n.youDot!!.fill); assertEquals("#B5762A", n.youDot!!.ring)
        assertTrue(themes.ok.filter { it.file != "night-ops.json" }.all { it.youDot == null })
        assertTrue(src("MapView.kt").contains("circleColor(yd?.fill ?: YOU_CYAN)")) }
    // Helios: over_limit key
    @Test fun overLimitCueWins() { val h = themes.ok.first { it.file == "helios.json" }; assertEquals("#F4EEDF", h.overLimitFg)
        assertEquals("#E69F00", themes.ok.first { it.file == "dark.json" }.overLimitFg) }
    // Skippy
    @Test fun nullSpeedHolds3d() { val a = Nav3d.Auto(); repeat(5) { a.tick(30.0, false) }; repeat(30) { assertTrue(a.tick(null, false)) }
        val b = Nav3d.Auto(); repeat(3) { b.tick(30.0, false) }; b.tick(null, false); b.tick(30.0, false); assertTrue(b.tick(30.0, false)) }   // null doesn't reset the count
    @Test fun badFixSkipped() { val s = SpeedSmoother(); s.add(0, 20.0, true); s.add(1000, 0.0, false); assertEquals(20.0 * 2.236936, s.mph(1000)!!, 1e-6) }
    @Test fun skyHexNeverCrashes() { assertEquals("#112233", Nav3d.rgb6("#123")); assertEquals("#AABBCC", Nav3d.rgb6("#FFAABBCC")); assertEquals("#12161A", Nav3d.rgb6("oops"))
        Nav3d.derived("#123"); Nav3d.derived("#80123456"); Nav3d.derived("bad") }
    @Test fun overHysteresis() { val l = SpeedSign.OverLatch(); assertFalse(l.update(36.0, 35, false)); assertTrue(l.update(37.0, 35, false)); assertTrue(l.update(36.0, 35, false))
        assertFalse(l.update(35.0, 35, false)); assertFalse(l.update(40.0, 35, true)) }
    @Test fun realDt() { assertEquals(1.0, Nav3d.dtS(0, 5000), 0.0); assertEquals(2.5, Nav3d.dtS(1000, 3500), 1e-9); assertEquals(5.0, Nav3d.dtS(1000, 99_000), 0.0) }
    @Test fun pinToast3Decimals() { assertEquals("32.748, -97.327", fmt3(LatLon(32.74791, -97.32661))); assertTrue(src("MainActivity.kt").contains("\"Pin set: \${fmt3(ll)}\"")) }
    @Test fun raceFixes() { val m = src("MainActivity.kt"); assertTrue(m.contains("runInterruptible(kotlinx.coroutines.Dispatchers.IO) { limitCache.held(key, trail) }"))
        assertTrue(m.contains("produceState<RoadRoute?>(null, pinD, alertFrom,")); assertTrue(m.contains("view3d = Browse3d.tick(view3d, ShotOverride.demoMph ?: smoother.mph(System.currentTimeMillis()))"))
        assertTrue(src("SpeedLimit.kt").contains("@Synchronized fun limit(") && src("SpeedLimit.kt").contains("@Synchronized fun held(")); assertTrue(src("MapView.kt").contains("if (cam3d != null) return@LaunchedEffect"))
        assertTrue(m.contains("TripEta.pillMode(navActive, navRoute?.mode ?: navMode, tier)")) }
    @Test fun greyNeedleWithoutCourse() { assertTrue(src("NavGuide.kt").contains("bearingDeg: Double?, onTap")); assertEquals(Dial.PLACEHOLDER, Dial.readout(null, false)) }
    // trucker
    @Test fun truckUnsetIsCarRouting() { ValhallaJson.truckSet = false; assertEquals("auto", ValhallaJson.costing(TravelMode.SEMI)); assertEquals("Truck profile not set — car routing", ValhallaJson.TRUCK_UNSET)
        ValhallaJson.truckSet = true; assertEquals("truck", ValhallaJson.costing(TravelMode.SEMI)); ValhallaJson.truckSet = false
        assertEquals("posted (car)", Dial.POSTED_CAR) }
    @Test fun truckAuto3dWaitsLonger() { val a = Nav3d.Auto(); repeat(14) { assertFalse(a.tick(30.0, false, truck = true)) }; assertTrue(a.tick(30.0, false, truck = true)) }
    @Test fun highwayZoomStop() { assertEquals(15.0, Nav3d.zoomFor(65.0), 0.0); assertEquals(14.5, Nav3d.zoomFor(66.0), 0.0) }
    @Test fun controlHitTargets64() { assertEquals(64, NavSpec.CTRL_HIT); assertEquals(64, Nav3d.TOGGLE_HIT_DP) }
    // Helios
    @Test fun idlePinRouteRoadOnly() { val est = RoadRoute(listOf(LatLon(0.0, 0.0), LatLon(1.0, 1.0)), 1.0, 1.0, emptyList(), "x", emptyList(), estimate = true)
        MyPinIdleRoute.show = true; try { assertNull(MyPinIdleRoute.overlay(true, LatLon(1.0, 1.0), est)) } finally { MyPinIdleRoute.show = false } }
    @Test fun reunionNotDoubled() { assertTrue(src("MainActivity.kt").contains("toMember?.takeIf { reunionOn[m.name] != true }?.let { Ov(it, FAMILY_COLOR, dashed = true,")) }
    @Test fun fxPowerOrderAndKill() { assertEquals(FxPower.Step.FLAT_2D, FxPower.ORDER.last()); assertTrue(FxPower.allows3d(true))
        FxPower.kill = true; try { assertFalse(FxPower.allows3d(false)); assertTrue(FxPower.stillDial()) } finally { FxPower.kill = false }
        assertTrue(src("MainActivity.kt").contains("view3d && navActive && !FxPower.kill")) }
    /** Helios (travel history): nothing auto-deletes. No history store exists yet; this fails if one appears with a delete outside a user action. */
    @Test fun neverAutoDeleteHistory() { File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name.contains("History", ignoreCase = true) }.forEach { f ->
        val s = f.readText(); assertFalse("${f.name} deletes on a timer/TTL", Regex("(ttl|retention|purge|expire)", RegexOption.IGNORE_CASE).containsMatchIn(s) && s.contains("delete")) } }
    // release tests
    @Test fun releaseHostTestsEnabled() { assertTrue(File("build.gradle.kts").readText().contains("HostTestBuilder.UNIT_TEST_TYPE]?.enable = true")) }
    // Saxon shot nits
    @Test fun shotNits() { val d = File("src/debug/java/com/skiiwa/bugout/ShotOverride.kt").readText()
        assertTrue(d.contains("const val SHORT_LABEL = \"TEST home\"")); assertTrue(d.contains("\"YOU\" else real")); assertTrue(d.contains("fun clockMs(")); assertTrue(d.contains("shotHazard"))
        assertTrue(src("NavGuide.kt").contains("ShotOverride.clockMs(nowMs)")); assertTrue(src("SettingsPage.kt").contains("cursorColor = androidx.compose.ui.graphics.Color.Transparent"))
        val r = File("src/release/java/com/skiiwa/bugout/ShotOverride.kt").readText(); assertTrue(r.contains("fun clockMs(nowMs: Long): Long = nowMs") && r.contains("fun hazards(): List<Hazard> = emptyList()")) }
    @Test fun shotArrivalNoSuffix() { org.junit.Assume.assumeTrue(BuildConfig.DEBUG); ShotOverride.on = true
        try { assertEquals("You have arrived at Main Street", ShotOverride.stepText(0.0, "You have arrived at Main Street")); assertEquals(12, java.util.Calendar.getInstance().apply { timeInMillis = ShotOverride.clockMs(System.currentTimeMillis()) }.get(java.util.Calendar.HOUR_OF_DAY)) }
        finally { ShotOverride.on = false } }
    @Test fun cardConstantsGone() { assertFalse(src("NavGuide.kt").contains("CARD_PAD_H")); assertFalse(src("NavGuide.kt").contains("fun cardFits")) }
}
