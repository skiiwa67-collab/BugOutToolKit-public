package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.6.89 #4 (Da Vinci gate #5): portrait layers respect the nav bar, snap to whole rows, peek the next theme tile, show the current theme selected. */
class V0689LayersPortraitTest {
    private val l = java.io.File("src/main/java/com/skiiwa/bugout/LayersSheet.kt").readText()
    @Test fun navBarInsetOutsideThePeek() {
        assertEquals(400f + 16f + 48f, LayersSheet.sheetDp(400f, 16f, 48f), 0.01f)
        assertTrue(l.contains("snapPeek(rows.values.toList(), halfDp - handleDp - navDp)"))
        assertTrue(l.contains("Modifier.height(LayersSheet.sheetDp(peek, handleDp, navDp).dp)).padding(bottom = LayersBody137.bottomDp(navDp, NavBar.liveDp).dp)")) }
    @Test fun peekSnapsToWholeRows() { assertEquals(300f, LayersSheet.snapPeek(listOf(100f, 200f, 300f, 420f), 380f), 0.01f) }
    @Test fun nextThemeTilePeeks() { for (w in listOf(328f, 360f, 411f, 600f, 880f)) { val (n, t) = LayersSheet.themeTiles(w)
        val used = n * (t + LayersSheet.GAP_DP); val peek = w - used
        assertTrue("w=$w n=$n t=$t", t >= LayersSheet.THEME_MIN_DP && peek >= 24f && peek < t) } }
    @Test fun currentThemeSelectedAndVisible() {
        assertEquals(2, LayersSheet.themeIndex(listOf("Da Vinci", "Night Ops", "Light"), "Light")); assertEquals(0, LayersSheet.themeIndex(listOf("A"), "zz"))
        val s = java.io.File("src/main/java/com/skiiwa/bugout/LayersTheme130.kt").readText(); assertTrue(s.contains("FlowRow(") && s.contains("themes.forEachIndexed"))
        assertTrue(s.contains(".padding(top = 4.dp, bottom = 8.dp)")) }   // check badge not clipped
    @Test fun autoDayNightNeverSplitsMidWord() { listOf("Ada's theme", "Da Vinci's theme", "Helios's theme", "Saxon's theme", "Night Ops", "Field Map", "Light", "Dark", "Auto", "Day", "Night").forEach { n ->   // vc131 item 10 restored
            listOf(1.0f, 1.3f, 1.5f).forEach { fs -> val w = LayersTheme130.wrap(n, fs); assertNotNull("$n splits mid-word at ${fs}x", w); assertTrue("$n > 2 lines at ${fs}x", w!!.size <= 2); assertEquals(n, w.joinToString(" ")) } }
        assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/LayersTheme130.kt").readText().contains("LineBreak.Heading")); assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/LayersTheme130.kt").readText().contains("CAPTION = \"Day/Night\""))   /* vc130: one Day/Night button replaces the segment */ }
}
