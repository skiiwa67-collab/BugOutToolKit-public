package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc124 (Chris 11:21): the "Tolls" switch (was "No tolls", read backwards) + one TomTom key slot for live traffic and search. */
class V124TollsKeyTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private val K = Alt120.Kind.values().toList()

    @Test fun migrationKeepsTheMeaning() {
        assertFalse(Tolls124.migrate(null))      // never saved = DEFAULT, which ran No tolls -> Tolls OFF (avoid tolls)
        assertFalse(Tolls124.migrate("FTWK"))    // No tolls ON -> Tolls OFF
        assertTrue(Tolls124.migrate("FWK"))      // No tolls OFF -> Tolls ON
        listOf(null, "FTWK", "FWK", "T", "", "FK").forEach { o -> val old = Alt120.decode(o)   // same options run before and after
            assertEquals("$o", old, Tolls124.apply(old, Tolls124.migrate(o))) } }
    @Test fun onMeansTollsAcceptableOffMeansAvoid() {
        assertFalse(Alt120.Kind.NO_TOLLS in Tolls124.apply(K, true)); assertTrue(Alt120.Kind.NO_TOLLS in Tolls124.apply(K - Alt120.Kind.NO_TOLLS, false))
        assertEquals(K - Alt120.Kind.NO_TOLLS, Tolls124.apply(K, true)); assertTrue(Tolls124.ok(listOf(Alt120.Kind.FASTEST))); assertFalse(Tolls124.ok(K)) }
    @Test fun settingsRowReadsTolls() { assertEquals("Tolls", Tolls124.LABEL); assertEquals("No tolls", Alt120.Kind.NO_TOLLS.label)   // cards keep "No tolls"
        val src = f("AltRoutes120.kt"); assertTrue(src.contains("if (tl) Tolls124.LABEL else k.label")); assertTrue(src.contains("if (tl) Tolls124.save(ctx, v)"))
        assertTrue(src.contains("Tolls124.load(ctx.getSharedPreferences(\"alt120\", 0))")) }
    @Test fun liveTrafficUsesTheSameKeySlotAsSearch() { assertEquals("b", Key124.pick("", "b")); assertEquals("a", Key124.pick("a", "b"))
        assertTrue(f("Key124.kt").contains("TrafficKey.get(ctx)") && f("Key124.kt").contains("BuildConfig.TOMTOM_KEY"))
        assertTrue(f("Search122.kt").contains("TrafficKey.get(ctx) }.getOrDefault(\"\").ifEmpty { BuildConfig.TOMTOM_KEY }"))
        val m = f("MainActivity.kt"); assertTrue(m.contains("var trafficKey by remember { mutableStateOf(Key124.live(ctx)) }"))
        assertFalse(m.contains("mutableStateOf(TrafficKey.get(ctx))"))
        listOf("Key124.kt", "Tolls124.kt").forEach { p -> assertFalse(p, Regex("Log\\.|println").containsMatchIn(f(p))) } }
}
