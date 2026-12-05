package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc131: App() size guard (item 1), sheet swallows gestures (item 11), compact Map details chips (item 12). */
class V131Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    /** Bytecode length of MainActivityKt.App(...) from the compiled class (javap from the running JDK). */
    private fun appBytes(): Int {
        val roots = listOf("build/intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes", "build/tmp/kotlin-classes/debug",
            "build/intermediates/built_in_kotlinc/release/compileReleaseKotlin/classes", "build/tmp/kotlin-classes/release")
        val cls = roots.map { File(it, "com/skiiwa/bugout/MainActivityKt.class") }.filter { it.exists() }.maxByOrNull { it.lastModified() }
        assertNotNull("compiled MainActivityKt.class not found", cls)
        val home = File(System.getProperty("java.home")); val javap = listOf(File(home, "bin/javap"), File(home.parentFile, "bin/javap"), File(home, "bin/javap.exe")).firstOrNull { it.exists() }
        assertNotNull("javap not found under ${home}", javap)
        val out = ProcessBuilder(javap!!.path, "-c", "-p", cls!!.path).redirectErrorStream(true).start().inputStream.bufferedReader().readText()
        val lines = out.lines(); val start = lines.indexOfFirst { Regex("""\bApp\(""").containsMatchIn(it) && !it.trimStart().startsWith("//") && it.contains("static") }
        assertTrue("App( not found in javap", start >= 0)
        var last = 0; val op = Regex("""^\s+(\d+): """)
        for (l in lines.drop(start + 1)) { if (l.isNotBlank() && !l.startsWith("    ") && !l.startsWith("\t")) break; if (l.contains("static") && l.contains("(") && !op.containsMatchIn(l)) break; op.find(l)?.let { last = maxOf(last, it.groupValues[1].toInt()) } }
        return last }
    @Test fun appUnder60k() { val b = appBytes(); println("vc131 App() bytecode = $b"); assertTrue("App() is $b bytes (> 61440)", b in 1..61440) }
    @Test fun appSplitHostsUsed() { val m = s("MainActivity.kt"); assertTrue(m.contains("MapSheets131 {") && m.contains("Nav3dSky131 {")) }

    @Test fun sheetSwallowsEveryGesture() { val w = s("SheetSwallow131.kt"); assertTrue(w.contains("PointerEventPass.Final") && w.contains("nestedScroll") && w.contains("onPostFling"))
        assertTrue(s("LayersSheet.kt").contains("Column(Modifier.sheetSwallow131()")) }

    private val live = LayersSheet.TILES.filter(LayersSheet::live).map { it.id }
    @Test fun chipSizes() { assertEquals(48, MapDetails131.CHIP_DP); assertEquals(16, MapDetails131.LABEL_SP); assertTrue(MapDetails131.CHIP_MIN_W_DP >= 48)
        val c = s("MapDetails131.kt"); assertTrue(c.contains("heightIn(min = MapDetails131.CHIP_DP.dp"));  assertFalse(c.contains("TextOverflow.Ellipsis")); assertTrue(c.contains("FlowRow("))
        assertTrue(Regex("""fontSize = (\d+)\.sp""").findAll(c).none { it.groupValues[1].toInt() < 16 }) }
    @Test fun masterSemantics() { val none = live.associateWith { false }; val some = none + (live.first() to true); val all = live.associateWith { true }
        assertEquals(MapDetails131.Tri.SOME, MapDetails131.master(some)); assertEquals("All of these, some on, toggle", MapDetails131.says(LayersSheet.ALL, MapDetails131.Tri.SOME, 2))
        assertEquals(all, MapDetails131.masterTap(some).filterKeys { it in live }); assertEquals(all, MapDetails131.masterTap(none).filterKeys { it in live })
        assertEquals(none, MapDetails131.masterTap(all).filterKeys { it in live }); assertEquals("Traffic, on, toggle", MapDetails131.says(LayersSheet.TILES[0], MapDetails131.Tri.ON, 2)) }
    @Test fun chipsReplaceTiles() { val l = s("LayersSheet.kt"); assertTrue(l.contains("MapDetailsChips131(")); assertFalse(l.contains("chunked(LayersSheet.TILES_PER_ROW)")) }

    @Test fun sheetClearsTopHud() { assertEquals(900f - 120f - 8f, SheetClamp131.fullDp(900f, 24f, 120f), 0.01f); assertEquals(900f * 0.9f - 24f, SheetClamp131.fullDp(900f, 24f, 10f), 0.01f)
        assertTrue(s("MainActivity.kt").contains("SheetClamp131.fullDp(sheetWinDp, sheetTopDp, maxOf(appBarBottomPx, TopHud131.etaBottomPx)")); assertTrue(s("Declutter95.kt").contains("TopHud131.etaBottomPx = it.boundsInRoot().bottom")) }
    @Test fun sheetFollowsDayNight() { val d = LayersSheet.skin(false, 0.1f, 0xFF222222, 0xFFFFFFFF, 0xFFAAAAAA, false, day = true); assertEquals(0xFFFFFFFF, d.surf)
        val n = LayersSheet.skin(false, 0.9f, 0xFFFFFFFF, 0xFF000000, 0xFF444444, true, day = false); assertEquals(0xFF1E1F22, n.surf)
        assertTrue(s("LayersSheet.kt").contains("DayNight126.day) }")) }
    @Test fun chipLabelsFitAt15x() { LayersSheet.ORDER.forEach { t -> t.label.split(' ').forEach { w -> assertTrue("${t.label} word '$w' > chip at 1.5x", w.length * 16 * 1.5f * 0.6f <= 320f) } } }

    @Test fun tollGoldByLuminance() { assertEquals(TollGold131.TOLL_GOLD_DARK, TollGold131.gold(0.02f)); assertEquals(TollGold131.TOLL_GOLD_LIGHT, TollGold131.gold(1f))
        assertEquals(TollGold131.TOLL_GOLD_DARK, TollGold131.gold(androidx.compose.ui.graphics.Color(0xFF1E1F22))); assertEquals(TollGold131.TOLL_GOLD_LIGHT, TollGold131.gold(androidx.compose.ui.graphics.Color(0xFFFFFFFF)))
        assertFalse(java.io.File("src/main/java/com/skiiwa/bugout/TollGold131.kt").readText().contains("DayNight126")) }
    @Test fun tollNbspAndName() { assertEquals("Via SH 183 TEXpress\u00A0$$", TollGold131.line("Via SH 183 TEXpress", true)); assertFalse(TollGold131.line("Via X", true).contains(" $$"))
        assertEquals("Via SH 183 TEXpress, toll road", TollGold131.says("Via SH 183 TEXpress", true)); assertEquals("Via Loop 1", TollGold131.says("Via Loop 1", false))
        val a = TollGold131.styled("Via SH 183 TEXpress", true, androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color(0xFF1E1F22)); assertEquals("Via SH 183 TEXpress\u00A0$$", a.text)
        assertFalse(java.io.File("src/main/java/com/skiiwa/bugout/AltRoutes120.kt").readText().contains("TollChip123() } }")) }
}
