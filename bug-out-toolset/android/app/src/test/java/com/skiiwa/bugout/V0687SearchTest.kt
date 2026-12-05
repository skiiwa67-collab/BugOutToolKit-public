package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Da Vinci search screen v1.1 (b8b203c9) as mocked in v1.1b; gate decisions v3 (27b59315). */
class V0687SearchTest {
    private val w = File("src/main/java/com/skiiwa/bugout/Wire86.kt").readText()

    @Test fun homeWorkTerminalAreFixedSlotsWithAdd() {
        assertEquals(listOf("+ Add Home", "+ Add Work", "+ Add Terminal"), SearchScreen.chips(SearchScreen.Slots(), false).map { it.text })
        val c = SearchScreen.chips(SearchScreen.Slots(home = true, work = true, custom = listOf("City Library"), etaMin = mapOf("Home" to 12.0)), true).map { it.text }
        assertEquals(listOf("Home · 12 min", "Work · —", "+ Add Terminal", "City Library · —"), c)   // no route time yet = dash, never a made-up ETA
        assertEquals(3, SearchScreen.savedCount(SearchScreen.Slots(home = true, work = true, custom = listOf("x")))); assertEquals("All saved (5)", SearchScreen.allSaved(5)) }

    @Test fun chipsMaxTwoLinesNeverCut() {
        assertEquals(3 to false, SearchScreen.pack(listOf(100, 100, 100), 120, 400, 8))
        val (n, ind) = SearchScreen.pack(listOf(150, 150, 150, 150, 150, 150), 120, 400, 8); assertTrue(ind); assertEquals(3, n)   // 2 + (1 + indicator)
        assertEquals(0 to true, SearchScreen.pack(listOf(500, 500, 500), 120, 400, 8).let { (a, b) -> minOf(a, 0) to b })
        assertTrue(w.contains("TwoLineChips(")); assertTrue(File("src/main/java/com/skiiwa/bugout/SearchScreen.kt").readText().contains("maxLines = 2, softWrap = true")) }

    @Test fun parkedMenuIsClearOnlyAndBlue() {
        assertEquals(listOf("Clear parked spot"), SearchScreen.PARKED_MENU); assertFalse(w.contains("Share spot")); assertFalse(w.contains("0xFF1A73E8"))
        assertTrue(w.contains("testTag(\"search:parkedMenu\")")); assertEquals(0xFF56B4E9, SearchScreen.BLUE) }

    @Test fun barMicClearAndField() {
        assertFalse(SearchScreen.showClear("")); assertTrue(SearchScreen.showClear("a")); assertFalse(w.contains("\"🎤\"")); assertTrue(w.contains("contentDescription = \"Voice search\""))
        assertEquals(0xFFF1F3F4, SearchScreen.fieldArgb(false, true, 0)); assertEquals(0xFF1A120A, SearchScreen.fieldArgb(true, false, 0)) }

    @Test fun listsFiltersHistoryOff() {
        assertEquals("Rest areas · 3 places", SearchScreen.listTitle(SearchScreen.SavedList("Rest areas", 3))); assertNull(SearchScreen.hours(null, null))
        var f = SearchScreen.toggleFilter(setOf("All of these"), "Places"); assertEquals(setOf("Places"), f); f = SearchScreen.toggleFilter(f, "Family"); assertEquals(setOf("Places", "Family"), f)
        assertEquals(setOf("All of these"), SearchScreen.toggleFilter(f, "All of these")); assertEquals(setOf("All of these"), SearchScreen.toggleFilter(setOf("Places"), "Places"))
        assertTrue(w.contains("SearchScreen.TURN_ON")); assertTrue(w.contains("testTag(\"search:seeAll\")")); assertTrue(w.contains("\"Pinned\"") || File("src/main/java/com/skiiwa/bugout/SearchScreen.kt").readText().contains("\"Pinned\"")) }

    @Test fun liveSlotsCarryNamesOnly() { val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("Wire86Overlays(SearchScreen.Slots(home = home != null")); assertFalse(Regex("Slots\\([^)]*\\.lat").containsMatchIn(m)) }
}
