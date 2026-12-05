package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686SearchScreenTest {
    @Test fun typingReplaces() { assertEquals(listOf(SearchScreen.Sec.RESULTS), SearchScreen.sections("gas", true, true)); assertFalse(SearchScreen.sections("", false, true).contains(SearchScreen.Sec.PARKED)) }
    @Test fun terminalFirstThenNewest() { val r = SearchScreen.recentOrder(listOf(SearchScreen.Recent("A", "", 1), SearchScreen.Recent("B", "", 3), SearchScreen.Recent("T", "", 0, true))); assertEquals(listOf("T", "B", "A"), r.map { it.name }) }
    @Test fun historyOffAndEta() { assertNull(SearchScreen.recentRows(emptyList(), false)); assertEquals("—", SearchScreen.chipEta(12.0, false)); assertEquals("12 min", SearchScreen.chipEta(12.2, true)); assertEquals("Open · closes 6 PM", SearchScreen.hours(true, "6 PM")); assertFalse(SearchScreen.routeFlags(true).second); assertFalse(SearchScreen.allowed(false, true)) }
}
