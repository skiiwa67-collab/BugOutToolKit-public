package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Da Vinci layers sheet v1.2 (bc8e4ff8) as mocked in v1.2b, gate decisions v3 (27b59315). */
class V0687LayersTest {
    private val l = File("src/main/java/com/skiiwa/bugout/LayersSheet.kt").readText()
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()

    @Test fun peekSnapsToAWholeRow() {   // gate v3: fs1.5 peek never cuts a theme label
        val rows = listOf(56f, 160f, 214f, 330f, 420f, 510f)
        assertEquals(330f, LayersSheet.snapPeek(rows, 400f), 0f); assertEquals(56f, LayersSheet.snapPeek(rows, 40f), 0f); assertEquals(510f, LayersSheet.snapPeek(rows, 900f), 0f)
        assertTrue(l.contains("LayersSheet.snapPeek(rows.values.toList(), halfDp - handleDp - navDp)")); assertTrue(l.contains("testTag(\"layers:handle\")")) }

    @Test fun allOfTheseTurnsAllOnThenRestores() {
        val before = mapOf("traffic" to false, "family" to true); val (on, saved) = LayersSheet.allOf(before, null)
        assertTrue(LayersSheet.TILES.all { on[it.id] == LayersSheet.live(it) }); val (back, s2) = LayersSheet.allOf(on, saved)   // vc114 G1
        assertEquals(false, back["traffic"]); assertEquals(true, back["family"]); assertNull(s2)
        assertEquals("Restores your last set", LayersSheet.stateLine(LayersSheet.ALL, true, allRestores = true)); assertEquals(LayersSheet.ALL, LayersSheet.ORDER.first()) }

    @Test fun stateLinesNeverColorOnly() {
        val a = LayersSheet.TILES.first { it.id == "alerts" }; val b = LayersSheet.TILES.first { it.id == "bld3d" }; val t = LayersSheet.TILES.first { it.id == "traffic" }
        assertEquals(LayersSheet.NOT_YET, LayersSheet.stateLine(a, false)); assertEquals(List(3) { LayersSheet.NOT_YET }, (0..2).map { LayersSheet.stateLine(b, true, it) })   // vc114 G1
        assertEquals("On", LayersSheet.stateLine(t, true)); assertEquals("Off", LayersSheet.stateLine(t, false)); assertEquals(0, LayersSheet.b3dNext(2))
        assertEquals("Map type, Default. Tap for Satellite.", Layers126.says(LayersSheet.MapType.DEFAULT));   /* vc126c: cycle button names the current type */ assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/MapDetails131.kt").readText().contains("Color(LayersSheet.AMBER)"))   /* vc131: chips */; assertEquals(0xFFE69F00, LayersSheet.AMBER) }

    @Test fun sheetFollowsTheme() {
        assertEquals(0xFFFFFFFF, LayersSheet.skin(false, 0.9f, 0xFFF0F0F0, 0, 0).surf); assertEquals(0xFF1A1A1A, LayersSheet.skin(false, 0.9f, 0, 0, 0).text); assertEquals(0xFF5F6368, LayersSheet.skin(false, 0.9f, 0, 0, 0).sec)
        assertEquals(0xFF0D0904, LayersSheet.skin(true, 0.01f, 0, 0, 0).surf); assertEquals(0xFF22252E, LayersSheet.skin(false, 0.05f, 0xFF22252E, 0, 0).surf) }

    @Test fun themeRowLabelsOnlyWhenWhole() {
        assertTrue(LayersSheet.labelShown(0, 88, 0, 360)); assertFalse(LayersSheet.labelShown(300, 388, 0, 360))
        assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/LayersTheme130.kt").readText().contains("FlowRow(horizontalArrangement")); assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/LayersTheme130.kt").readText().contains("maxLines = 2, softWrap = true, overflow = TextOverflow.Visible"))   /* 0.6.89 #4: word-joined, never "nigh" */ }

    @Test fun frameAndFooter() {
        assertTrue(l.contains("fontSize = 22.sp")); assertEquals("Map details", MapDetails131.HEADER);   /* vc131: header in MapDetails131 */ listOf("\"Map type\"", "LayersTheme130.HEADER", "\"More layer settings\"").forEach { assertTrue(it, l.contains(it)) }
        assertTrue(l.contains("WindowInsets.navigationBars.getBottom(d)"))   /* 0.6.89 #4: inset outside the peek */; assertTrue(l.contains("testTag(\"layers:more\")"))
        assertTrue(m.contains("Sheet(\"Layers\", header = false, frame = false)")); assertTrue(m.contains("halfDp = sheetWinDp / 2f")); assertTrue(m.contains("LayersSheet.badge(LayersSheet.MapType.DEFAULT, trafficOn)")); assertTrue(java.io.File(java.io.File("src/main/java/com/skiiwa/bugout/Land.kt").takeIf { it.exists() }?.path ?: "app/src/main/java/com/skiiwa/bugout/Land.kt").readText().contains("testTag(\"layers:badge\")"))   /* 0.6.89: column */
        assertTrue(LayersSheet.badge(LayersSheet.MapType.DEFAULT, true)); assertFalse(LayersSheet.badge(LayersSheet.MapType.DEFAULT, false))
        assertFalse(Regex("fontSize = (1[0-5]|[0-9])\\.sp").containsMatchIn(l)) }
}
