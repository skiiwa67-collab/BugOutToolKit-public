package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.6.89 #6 (Da Vinci gate #7, #8): Home/Work/Terminal never dropped; compact search = start panel, sticky field row, one LazyColumn, 2 columns when wide. */
class V0689SearchTest {
    private val w = java.io.File("src/main/java/com/skiiwa/bugout/Wire86.kt").readText()
    @Test fun fixedChipsNeverDropped() {
        // fs1.5-ish: each chip too wide for two per line; 0.6.88 showed only Home + "All saved"
        assertEquals(3 to false, SearchScreen.pack(listOf(220, 220, 260), 200, 380, 8, keep = 3))
        val (n, ind) = SearchScreen.pack(listOf(150, 150, 170, 150, 150), 160, 380, 8, keep = 3); assertTrue(n >= 3); assertTrue(ind)
        assertEquals(3 to true, SearchScreen.pack(listOf(300, 300, 300, 120), 200, 380, 8, keep = 3))
        assertEquals(listOf("Home", "Work", "Terminal"), SearchScreen.chips(SearchScreen.Slots(custom = listOf("A")), false).take(3).map { it.id })
        assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/SearchScreen.kt").readText().contains("keep: Int = SearchScreen.FIXED.size")) }
    @Test fun compactSearchIsOneLazyColumnWithStickyField() {
        assertTrue(w.contains("bottomFade = true, bg = Color(layersSkin().surf), scroll = false) { SearchV11"))
        assertTrue(w.contains("SideFull(onClose, bg, scroll, content = content)"))
        assertTrue(w.contains("LazyColumn(Modifier.fillMaxSize().testTag(\"search:lazy\")"))
        val body = w.substring(w.indexOf("fun SearchV11("), w.indexOf("fun Shot87AltRoutes"))
        assertTrue(body.indexOf("testTag(\"search:field\")") < body.indexOf("search:lazy"))   // field row is outside (sticky)
        assertFalse(body.contains("verticalScroll")); assertFalse(body.contains("; return }"))
        assertTrue(body.contains("SideSheet.twoColumns(maxWidth.value)")); assertTrue(body.contains("rs.chunked(2)"))
        assertTrue(body.contains("search:moreCue")); assertTrue(body.contains("testTag(\"search:recentHdr\")")) }
    @Test fun currentLocationTargetIs48dp() = assertTrue(w.contains("Box(Modifier.size(48.dp).clickable { Wire86.open = null; hooks.onRecenter() }.testTag(\"search:here\")"))   // vc115 S1
}
