package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import com.skiiwa.bugout.Places123.Sort

class Cycle126Test {
    @Test fun fiveTapsReturn() { var s = Sort.LAST; val seen = mutableListOf<Sort>(); repeat(5) { s = Cycle126.next(s, true); seen += s }
        assertEquals(listOf(Sort.NEAREST, Sort.MOST, Sort.NEWEST, Sort.AZ, Sort.LAST), seen) }
    /** P-1: never a fix -> Closest skipped. */
    @Test fun p1NoFixSkipsClosest() { assertEquals(Sort.MOST, Cycle126.next(Sort.LAST, false)); assertFalse(Sort.NEAREST in Cycle126.modes(false)); assertEquals("Closest", Cycle126.label(Sort.NEAREST)) }
    /** P-2: re-sort happens in place (same composable list under a stable header), no saved scroll offset is kept for the sort. */
    @Test fun p2NoScrollOffsetKept() { val s = java.io.File("src/main/java/com/skiiwa/bugout/PlacesList123.kt").readText()
        assertFalse(s.contains("animateScrollToItem") || s.contains("scrollToItem(")); assertTrue(s.contains("onPick(Cycle126.next(cur, everFix))")) }
    /** P-3: Remove never on Home / Work / MY PIN. */
    @Test fun p3RemoveGuard() { val at = LatLon(1.0, 2.0)
        for (n in listOf("Home", Places.WORK, "MY PIN")) assertFalse(n, Cycle126.removable(Place(n, at))); assertTrue(Cycle126.removable(Place("Cafe", at))) }
    @Test fun p4TalkBack() = assertTrue(Cycle126.a11y(Sort.AZ).contains("double-tap to change"))
}
