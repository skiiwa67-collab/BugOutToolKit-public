package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #5: "+N" pinned the whole time over the limit, hidden at/under, never auto-retracts; colour thresholds at 3 over. */
class V0690OverTabTest {
    @Test fun pinnedWhileOverHiddenAtOrUnder() { val t = Dial.OverTab()
        assertNull(t.update(55.0, 55, false)); assertNull("at the limit: hidden", t.update(55.4, 55, false))
        assertEquals("+1 shows (no +2 hysteresis)", 1, t.update(56.0, 55, false))
        repeat(600) { assertEquals("held over for minutes: still pinned", 3, t.update(58.0, 55, false)) }
        assertEquals("GPS speed hiccup: no retract", 3, t.update(null, 55, false))
        assertEquals(5, t.update(60.0, 55, false)); assertNull("back at/under: hidden at once", t.update(55.0, 55, false))
        assertEquals(2, t.update(57.0, 55, false)); assertNull("on foot", t.update(57.0, 55, true)); assertNull("off-road: no limit", t.update(57.0, null, false)) }
    @Test fun thresholds() { assertEquals(Dial.Tone.BASE, Dial.tone(1)); assertEquals(Dial.Tone.BASE, Dial.tone(2))
        assertEquals(Dial.Tone.YELLOW, Dial.tone(3)); assertEquals(Dial.Tone.RED, Dial.tone(4)); assertEquals(Dial.Tone.RED, Dial.tone(5)) }
    @Test fun wired() { val s = File("src/main/java/com/skiiwa/bugout/SpeedDial.kt").readText()
        assertTrue(s.contains("val tabN = overTab.update(mph, limit, onFoot)")); assertFalse(s.contains("tab.update(over, now)"))
        assertTrue(s.contains("val tone = Dial.tone(n)")) }
}
