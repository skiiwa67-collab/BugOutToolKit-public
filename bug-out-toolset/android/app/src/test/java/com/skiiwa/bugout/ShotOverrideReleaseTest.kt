package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.55 (Chris): the screenshot fake-home override must never ship in a release build. */
class ShotOverrideReleaseTest {
    private val root = listOf(File("src"), File("app/src")).first { it.isDirectory }
    private fun kt(set: String) = File(root, set).walkTopDown().filter { it.extension == "kt" }.toList()
    private val release = File(root, "release/java/com/skiiwa/bugout/ShotOverride.kt")

    @Test fun releaseStubIsPassThrough() {
        val s = release.readText()
        assertTrue(s.contains("get() = false") && !s.contains("field"))   // 0.6.66: on is always false (no-op setter for test compile)
        listOf("Bart", "Simpson", "shotFakeHome", "DLAT", "getBooleanExtra", "LatLon(").forEach { assertFalse("release stub has $it", s.contains(it)) }
    }
    @Test fun overrideLivesOnlyInDebugSourceSet() {
        (kt("main") + kt("release")).forEach { f -> val s = f.readText()
            assertFalse("${f.path} has fake label", s.contains("Simpson"))
            assertFalse("${f.path} has the extra name", s.contains("shotFakeHome")) }
        assertTrue(kt("debug").any { it.readText().contains("shotFakeHome") })
    }
    @Test fun overrideNeverWritesPrefsOrHome() {
        val s = File(root, "debug/java/com/skiiwa/bugout/ShotOverride.kt").readText()
        listOf("SharedPreferences", "getSharedPreferences", "edit()", "saveHome", "Settings").forEach { assertFalse("debug override touches $it", s.contains(it)) }
    }
    @Test fun debugShiftIsFixedPublicSpotAndOffByDefault() {
        assertFalse(ShotOverride.on)
        val p = LatLon(32.8, -97.2); assertEquals(p, ShotOverride.shift(p))
        org.junit.Assume.assumeTrue("debug-only screenshot override", BuildConfig.DEBUG); ShotOverride.on = true
        try { assertEquals(ShotOverride.PUBLIC_SPOT, ShotOverride.shift(p)); assertTrue(haversineKm(p, ShotOverride.shift(p)!!) > 5.0)
              assertTrue(ShotOverride.homeLabel("HOME").contains("TEST")) } finally { ShotOverride.on = false }
    }
}
