package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.6.89 #5 (Da Vinci gate #6): sheets follow the theme. Light (panel #1E212A) = white #FFFFFF, text #1A1A1A, search field #F1F3F4. */
class V0689SkinTest {
    private fun f(p: String) = java.io.File("src/main/java/com/skiiwa/bugout/$p").readText()
    @Test fun lightThemeIsTheWhiteSkinDespiteDarkPanel() {
        assertTrue(LayersSheet.isLightTheme("stock_light", "Whatever")); assertTrue(LayersSheet.isLightTheme("x", "Light")); assertFalse(LayersSheet.isLightTheme("da_vinci", "Da Vinci"))
        val k = LayersSheet.skin(false, 0.02f, 0xFF1E212A, 0xFFFFFFFF, 0xFFAAAAAA, light = true)
        assertEquals(0xFFFFFFFF, k.surf); assertEquals(0xFF1A1A1A, k.text)
        assertEquals(0xFFF1F3F4, SearchScreen.fieldArgb(false, k.surf == 0xFFFFFFFF, 0xFF333333))
        assertEquals(0xFF1E212A, LayersSheet.skin(false, 0.02f, 0xFF1E212A, 0xFFFFFFFF, 0xFFAAAAAA).surf)   // other dark themes keep their panel
        assertEquals(0xFF0D0904, LayersSheet.skin(true, 0.02f, 0xFF1E212A, 0xFFFFFFFF, 0xFFAAAAAA, light = true).surf) }
    @Test fun skinWiredOnLayersSearchAltRoutesHazmat() {
        assertTrue(f("LayersSheet.kt").contains("LayersSheet.isLightTheme(cur?.id, cur?.name)")); assertTrue(f("ThemeMap.kt").contains("fun isLight("))
        assertTrue(f("Wire86.kt").contains("bg = Color(layersSkin().surf), scroll = false) { SearchV11"))
        val m = f("MainActivity.kt"); val card = m.substring(m.indexOf("fun RouteOptions("), m.indexOf("\n}\n", m.indexOf("fun RoutePreviewCard(")))
        assertTrue(card.contains("background(Color(layersSkin().surf)")); assertFalse(card.contains("Color.White")); assertFalse(card.contains("0xF21A1F27"))
        val h = f("HazmatUi.kt"); assertTrue(h.contains("background(Color(layersSkin().surf), RoundedCornerShape(16.dp)).verticalScroll(")); assertTrue(h.contains("HazmatLines(s, lines, Color(k.text), Color(k.sec))")) }
    @Test fun switchesAreBlueNotLavender() {
        assertTrue(f("LayersSheet.kt").contains("checkedTrackColor = Color(LayersSheet.BLUE)")); assertEquals(0xFF56B4E9, LayersSheet.BLUE)
        assertTrue(f("LayersTheme130.kt").contains("testTag(\"layers:auto\")")); assertTrue(f("LayersTheme130.kt").contains("val ink = Color(k.text); val tonal = Color(k.off)"))   /* vc131 item 10: toggle colours restored */; assertTrue(f("HazmatUi.kt").contains("testTag(\"hazmat:switch\"), colors = blueSwitch()"))
        assertTrue(f("MainActivity.kt").contains("Switch(checked = trafficOn, onCheckedChange = { trafficOn = it; if (!it) trafficAt = null }, colors = blueSwitch())")) }
}
