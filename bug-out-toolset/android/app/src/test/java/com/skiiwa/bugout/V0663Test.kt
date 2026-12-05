package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.63: Da Vinci v1.7 (REVIEW-0.6.62), Saxon v1.3, sim speed feed. */
class V0663Test {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok.associateBy { it.file }

    @Test fun lockedMarkerColours() { val m = src("MapView.kt"); assertEquals("#56B4E9", YOU_CYAN)
        assertFalse(m.contains("#1E88E5")); assertFalse(m.contains("#8E24AA")); assertFalse(m.contains("#B39DFF")); assertFalse(m.contains("FillLayer(\"hazard-fill\"")); assertFalse(m.contains("#E53935")) }   // 0.6.64: areas return as amber "hazard-area" (V0664bTest); 0.6.97 HOME v1-c-c: HOME is no longer violet
    @Test fun warnToken() { val t = themes()
        assertEquals("#E69F00", t.getValue("dark.json").warnFg); assertEquals("#7A5000", t.getValue("da-vinci.json").warnFg)
        assertTrue(src("NavGuide.kt").contains("TC.warn")) }
    @Test fun shields() { val t = themes(); val n = t.getValue("night-ops.json").shield
        assertEquals("themed", n.style); assertEquals("#B5762A", n.interstate.fg); assertEquals("#0D0904", n.interstate.bg)
        listOf("light.json", "dark.json", "saxon-theme.json", "helios.json").forEach { assertEquals(it, "mutcd", t.getValue(it).shield.style) } }
    @Test fun ladder() { val t = themes(); assertEquals("#FFC0B0", ThemeCheck.defaultRouteNav(t.getValue("helios.json")).color); assertEquals("#4FE3D0", t.getValue("helios.json").nav.color); assertEquals("#FFF6C4", t.getValue("ada-theme.json").nav.color)
        assertEquals("#FFF6C4", t.getValue("saxon-theme.json").nav.color) }
    @Test fun speedCard() {   // 0.6.66: CARD_W/CARD_H/SIGN_W removed with the old card
        assertEquals("mph · avg 30", SpeedSign.line2("mph", 30.0));   // 0.6.64: decimal dropped (tight on device)
        assertEquals("mph", SpeedSign.line2("mph", null))
        assertEquals("km/h · avg 30", SpeedSign.line2("km/h", 30.04)); assertTrue(SpeedSign.line2("mph", 123.4).contains("avg")) }
    @Test fun modePillNoSpeed() = assertEquals("Foot", TripEta.pill(TravelMode.FOOT))
    @Test fun simFeed() = assertTrue(src("MainActivity.kt").contains("if (ShotOverride.simMps == null) smoother.add("))
    @Test fun moreSheetNotADialog() = assertFalse(src("MainActivity.kt").contains("ModalBottomSheet("))
}
