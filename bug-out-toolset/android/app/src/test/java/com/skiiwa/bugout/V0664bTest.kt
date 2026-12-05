package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.64 extras (QUEUE-after-0.6.64 "Extra 0.6.64 fixes", DV REVIEW-0.6.63 0be92168). */
class V0664bTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun hazardAlphas() { assertEquals(0.22f, HazardFill.alpha("light", false), 0f); assertEquals(0.22f, HazardFill.alpha("da-vinci", false), 0f)
        assertEquals(0.24f, HazardFill.alpha("field-map", false), 0f); assertEquals(0.18f, HazardFill.alpha("dark", false), 0f); assertEquals(0.18f, HazardFill.alpha("helios", false), 0f)
        assertEquals(0.12f, HazardFill.alpha("night-ops", false), 0f); assertEquals(0.16f, HazardFill.alpha("night-ops", true), 1e-6f)
        assertEquals(0.8f, HazardFill.outlineOpacity("night-ops"), 0f); assertEquals(1f, HazardFill.outlineOpacity("dark"), 0f) }
    @Test fun redOnlyWhenLabelledLethal() { assertEquals("#E69F00", HazardFill.color(Hazard("Flood", LatLon(0.0, 0.0), 1.0)))
        assertEquals("#D55E00", HazardFill.color(Hazard("SOS", LatLon(0.0, 0.0), 1.0, lethal = true))); assertEquals("#E69F00", HazardFill.color(Hazard("", LatLon(0.0, 0.0), 1.0, lethal = true))) }
    @Test fun hazardUnderRoutes() { val m = src("MapView.kt"); assertTrue(m.contains("s.addLayerBelow(hf, firstRoute)")); assertTrue(m.contains("lineWidth(HazardFill.OUTLINE_DP)")) }
    @Test fun solidRoutesAndLockedYellow() { assertEquals("#F2E600", Plans.YELLOW)
        assertEquals(1f, RouteStyles.of(RouteKind.PLAN, 1).lineOpacity(MapSurface.VECTOR), 0f) }
    @Test fun streetNamesOutsideShotMode() { val r = File("src/release/java/com/skiiwa/bugout/ShotOverride.kt").readText()
        assertTrue(r.contains("fun stepText(startKm: Double, text: String, kmLeft: Double = Double.MAX_VALUE): String = text"))
        assertTrue(File("src/debug/java/com/skiiwa/bugout/ShotOverride.kt").readText().contains("fun stepText(startKm: Double, text: String, kmLeft: Double = Double.MAX_VALUE): String = text")) }   // 0.6.96 F47: debug passes through too
    /** 0.6.96 F48 (Saxon e6a §7): the ONE guard allowed to hold the masking literals; asserts they are ABSENT from src/main, src/debug, src/release. */
    @Test fun streetHiddenAbsentEverywhere() { val bad = listOf("(street hidden)", "HIDDEN_SUFFIX", "HIDDEN_STEP", "HIDE_STREETS_KM", "val PREP", "fun verb(")
        val files = listOf("main", "debug", "release").flatMap { File("src/$it").walkTopDown().filter { f -> f.isFile && (f.extension == "kt" || f.extension == "xml") }.toList() }
        assertTrue(files.size > 50)
        for (f in files) { val t = f.readText(); for (x in bad) assertFalse("${f.name} has $x", t.contains(x, ignoreCase = true)) } }
    @Test fun overLimitCueFromTheme() { assertTrue(src("AppTheme.kt").contains("optJSONObject(\"over_limit_cue\")")) }
}
