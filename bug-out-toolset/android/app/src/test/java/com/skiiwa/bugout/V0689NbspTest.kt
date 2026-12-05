package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.6.89 #2 (Da Vinci gate): street names never split across lines. Short sign form + NBSP inside the road part. */
class V0689NbspTest {
    private val NB = "\u00A0"
    private fun f(p: String) = java.io.File("src/main/java/com/skiiwa/bugout/$p").readText()
    @Test fun roadPartGlued() {
        assertEquals("Turn right onto N${NB}Riverside${NB}Blvd", NavChrome.keep("Turn right onto North Riverside Boulevard"))
        assertEquals("Continue on Park${NB}Rd", NavChrome.keep("Continue on Park Road"))
        assertEquals("Keep left toward I-35${NB}W${NB}N", NavChrome.keep("Keep left toward I-35 W N")) }
    @Test fun verbStaysBreakable() { val k = NavChrome.keep("Turn slight left onto Main Street")
        assertTrue(k.startsWith("Turn slight left onto ")); assertFalse(k.substringAfter("onto ").contains(' ')) }
    @Test fun hiddenAndPlainUntouched() {
        assertEquals("Turn right", NavChrome.keep("Turn right"))
        assertEquals("Arrive", NavChrome.keep("Arrive")); assertEquals("", NavChrome.keep(null)) }
    @Test fun neverEllipsis() { assertFalse(NavChrome.keep("Turn left onto Long Name Avenue…").contains("…")) }
    @Test fun appliedAtEveryManeuverSurface() {
        val g = f("NavGuide.kt"); assertTrue(f("Banner132.kt").contains("Road95.plain(src.text)")); assertEquals(0, Regex("NavChrome\\.keep\\(").findAll(g).count())   // vc132 SS-1: the sheet shows LONG text (SheetStepText132), no NBSP glue   // 0.6.95 C10: no NBSP glue on the card; the HALF step list keeps it (unchanged)
        val p = f("NavPanel.kt"); assertTrue(p.contains("NavChrome.keep(NavText.next(") && p.contains("NavChrome.keep(NavText.step("))
        assertTrue(f("Pip.kt").contains("step?.let(NavChrome::keep)")); assertTrue(f("NavChrome.kt").contains("Text(name, color = TC.chipFg"))   /* 0.6.96 F47: street shown as given */ }   // 0.6.95 C10: road pill wraps at word breaks
    @Test fun voiceTextNotGlued() { assertFalse(f("VoicePlan.kt").contains("NavChrome.keep")) }
}
