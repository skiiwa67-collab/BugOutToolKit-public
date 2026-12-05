package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Direction126Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun exitParsed() { assertEquals("35A", Direction126.exitOf("Take exit 35A onto I-35W")); assertNull(Direction126.exitOf("Turn left onto Main St")) }
    @Test fun refsParsedAndNameFallback() {
        val p = Direction126.parts("Take exit 35A onto I-35W toward US 10")
        assertEquals(2, p.count { it is Direction126.Part.Ref })
        assertTrue(Direction126.parts("Turn left onto Main St").none { it is Direction126.Part.Ref })   // N-4
    }
    @Test fun sepContrastAtLeast3() { val panel = 0xFF1E1E1EL
        val c = Direction126.sepColor(panel, 0xFF202020L, null, null, 0xFF2A2A2AL)
        assertTrue(SheetClose119.cr(c, panel) >= Direction126.SEP_MIN_CR) }
    @Test fun hexParse() { assertEquals(0xFF112233L, Direction126.hex("#112233")); assertNull(Direction126.hex("zz")) }
    @Test fun badgeBannerOnly() { assertFalse(src("MapView.kt").contains("ExitBadge126")); assertTrue(src("NavGuide.kt").contains("ExitBadge132(it, BadgeSize.STANDALONE)")) }   // vc132 EE-3: one badge (ExitBadge132)   // N-1
    @Test fun whyOncePerTrip() { val t = Any()
        Why126.reroute(t, "I-35W"); Why126.reroute(t, "US 10")
        assertFalse(Why126.due(t, 20.0, true)); assertTrue(Why126.due(t, 0.0, true))
        assertTrue(Why126.question().contains("I-35W"))
        Why126.answer(null, Why126.SKIP); assertFalse(Why126.due(t, 0.0, true))
        Why126.reroute(t, "x"); assertFalse(Why126.due(t, 0.0, true)) }
    @Test fun doneLabel() { assertEquals("✓ 3 done", Direction126.done(3)) }
}
