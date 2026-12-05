package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc114 G1 (Saxon MUST-FIX): an unwired Layers tile can never show ON. Traffic + Family untouched. */
class V0697Vc114LayersG1Test {
    @Test fun onlyWiredTilesAreLive() { assertEquals(setOf("traffic", "family"), LayersSheet.TILES.filter(LayersSheet::live).map { it.id }.toSet())
        assertTrue(LayersSheet.live(LayersSheet.ALL)) }
    @Test fun unwiredSaysNotAvailable() { LayersSheet.TILES.filterNot(LayersSheet::live).forEach { assertEquals(LayersSheet.NOT_YET, LayersSheet.stateLine(it, true)) }
        assertEquals("On", LayersSheet.stateLine(LayersSheet.TILES.first { it.id == "traffic" }, true)) }
    @Test fun allOfTheseOnlyTurnsOnWired() { val (on, _) = LayersSheet.allOf(emptyMap(), null)
        assertEquals(true, on["traffic"]); assertEquals(true, on["family"]); assertEquals(false, on["mesh"]); assertEquals(false, on["hazmat"]) }
    @Test fun wiredToTheSheet() { val l = File("src/main/java/com/skiiwa/bugout/MapDetails131.kt").readText()   // vc131 item 12: compact chips carry the G1 wiring
        assertTrue(l.contains(".clickable(enabled = live && !b3)")); assertTrue(l.contains("val live = LayersSheet.live(t)")); assertTrue(l.contains("if (live && local[t.id] == true)"))
        assertTrue(l.contains("ch.forEach(onToggle)") && l.contains("LayersSheet.toggles(local, n)")); assertTrue(l.contains("!live -> MapDetails131.says(t, tri, b3d)")) }
    /** MF7: "All of these" calls onToggle with exactly the wired ids, and App()'s onToggle has a branch for each that flips its state. */
    @Test fun onToggleReachesTrafficAndFamily() { val n = LayersSheet.allOf(emptyMap(), null).first
        assertEquals(listOf("traffic", "family"), LayersSheet.toggles(emptyMap(), n)); assertEquals(listOf("family"), LayersSheet.toggles(mapOf("traffic" to true), n))
        val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("{ id -> when (id) { \"traffic\" -> trafficOn = !trafficOn; \"family\" -> familyLines = !familyLines; else -> {} } }"))
        assertTrue(m.contains("mapOf(\"traffic\" to trafficOn, \"family\" to familyLines,")) }
    /** MF7 (ruling c): each of the 10 others is not live, reads "Coming soon" (vc139 item 10), and TalkBack says so. */
    @Test fun theTenOthersAreNotAvailable() { val off = LayersSheet.TILES.filterNot(LayersSheet::live); assertEquals(10, off.size)
        off.forEach { t -> assertEquals(t.id, LayersSheet.NOT_YET, LayersSheet.stateLine(t, true)); assertEquals(LayersSheet.NOT_YET, LayersSheet.stateLine(t, false))
            assertTrue(t.id, LayersSheet.a11y(t, LayersSheet.stateLine(t, true)).lowercase().contains("coming soon")) }
        assertTrue(LayersSheet.toggles(emptyMap(), off.associate { it.id to true }).isEmpty()) }
}
