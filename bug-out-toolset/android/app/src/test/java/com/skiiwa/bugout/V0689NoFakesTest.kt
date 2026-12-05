package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.89 #9 (gate 0.6.88 no-fakes): samples live only in debug DemoData, family samples behind Fakes.on(), visible debug marker, search shots unset. */
class V0689NoFakesTest {
    private fun t(p: String) = File(p).readText()
    private val main = "src/main/java/com/skiiwa/bugout/"
    private val rel = t("src/release/java/com/skiiwa/bugout/DemoData.kt")
    private val dbg = t("src/debug/java/com/skiiwa/bugout/DemoData.kt")
    @Test fun markerOnlyInDebugSourceSet() { assertTrue(Regex("Text\\(MARKER").containsMatchIn(dbg))   // 0.6.95: source check, so the release unit-test variant (no MARKER symbol) compiles
        assertTrue(dbg.contains("const val MARKER = \"DEBUG demo data\"")); assertFalse(rel.contains("DEBUG demo data"))
        File("src/main").walkTopDown().filter { it.isFile }.forEach { assertFalse(it.path, it.readText().contains("DEBUG demo data")) } }
    @Test fun releaseDemoDataIsEmpty() { listOf("RECENTS", "LISTS", "CHIPS", "MESH", "GROUP").forEach { assertTrue(it, rel.contains("val $it = empty")) }
        assertTrue(rel.contains("const val PARKED = \"\"")); assertFalse(rel.contains("Demo:")); assertFalse(rel.contains("Sample")) }
    @Test fun noSampleConstantsLeftInMain() { val w = t(main + "Wire86.kt"); assertFalse(w.contains("SAMPLE_")); assertFalse(w.contains("Sample Garage"))
        assertFalse(t(main + "FamilyUi.kt").contains("\"Demo: ")); assertEquals(BuildConfig.DEBUG, GroupSheet.rows(true).isNotEmpty()) }   // 0.6.95: release DemoData.GROUP is empty
    @Test fun familySamplesBehindFakesGate() { val m = t(main + "MainActivity.kt")
        assertTrue(m.contains("(if (Fakes.on()) SampleFamily")); assertTrue(m.contains("GroupSheet.rows(Fakes.on())"))
        assertFalse(m.contains("if (DemoMode.on) SampleFamily")); assertFalse(m.contains("GroupSheet.rows(DemoMode.on)")) }
    @Test fun markerShownWhereSamplesShow() { val w = t(main + "Wire86.kt"); val m = t(main + "MainActivity.kt")
        assertEquals(2, Regex("DemoData\\.Marker\\(Wire86\\.sample \\|\\| Fakes\\.on\\(\\)").findAll(w).count())
        assertTrue(m.contains("DemoData.Marker(Wire86.sample || Fakes.on()")) }
    @Test fun searchShotsShowUnsetSlotsAndNoParkedRow() { val w = t(main + "Wire86.kt")
        assertTrue(w.contains("val slots = if (Wire86.sample) SearchScreen.Slots() else live"))
        assertTrue(w.contains("mutableStateOf(Wire86.sample && Wire86.open == \"searchmenu\")")) }
}
