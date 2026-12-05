package com.skiiwa.bugout

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class V0682SettingsTest {
    @Test fun contrastHelper() { assertEquals(21f, Color.Black.contrastWith(Color.White), 0.01f); assertEquals(1f, Color.Red.contrastWith(Color.Red), 0.001f)
        assertEquals(5.19f, Color(0xFF0072B2).contrastWith(Color.White), 0.02f) }
    @Test fun areaContrastPerSpec() { Area.values().forEach { a -> listOf(false, true).forEach { n -> val s = SettingsColors.surface(n)
        assertTrue("${a.title} n=$n text", a.text(n).contrastWith(s) >= 4.49f)
        if (!(a == Area.Privacy && !n)) assertTrue("${a.title} n=$n tile", a.tile(n).contrastWith(s) >= 2.99f)
        assertTrue("${a.title} n=$n glyph", a.glyphOn(n).contrastWith(a.tile(n)) >= 4.5f) } } }
    @Test fun eightRoutes() { assertEquals(7, Area.values().size); assertEquals(7, Area.values().map { it.route }.toSet().size)   // 0.6.97 W3: Cyber area removed
        listOf(0xFFD55E00, 0xFFE69F00, 0xFF56B4E9).forEach { c -> assertTrue(Area.values().none { it.tile(false) == Color(c) || it.tile(true) == Color(c) }) } }
}

class V0682SettingsMapTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    private fun area(m: String, g: String) = m.substringAfter("SettingsSection(SettingsGroups.$g,").substringBefore("            SettingsSection(")
    @Test fun mapping() { val m = src("MainActivity.kt")
        val r = area(m, "ROUTING"); listOf("VoiceSettingsBlock()", "LabeledControlRow(\"Units\")", "KeyStatus124(trafficKey)" /* vc124: key entry moved to Dev Options */, "TruckHeightRow", "Spot time limit", "Schools + places", "Safe places", "Routing engine", "MY PIN").forEach { assertTrue(it, r.contains(it)) }
        assertTrue(area(m, "FAMILY").contains("Include pets")); assertFalse(area(m, "FAMILY").contains("FamilySetupBlock"))
        assertTrue(area(m, "MESH").contains("Sample data (test)")); assertTrue(area(m, "DEBUG").contains("Force sample heading"))
        assertFalse(area(m, "MAP").contains("LabeledControlRow(\"Units\")")); assertTrue(m.contains("FamilySetupBlock(CamPolicy"))
        Area.values().forEach { a -> assertTrue(a.title, SettingsGroups.KEYWORDS.containsKey(a.title)) } }
    @Test fun routes() { assertTrue(SettingsRoute.of("settings/family") is SettingsRoute.Sub); assertTrue(SettingsRoute.of("settings") === SettingsRoute.Hub) }
}

class V0682RowAuditTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun audit() { val m = src("MainActivity.kt")
        listOf("LabeledControlRow(\"Units\")", "LabeledControlRow(\"Force sample heading (W 273°)\", ControlKind.Switch)", "LabeledControlRow(\"Show route to MY PIN when idle\", ControlKind.Switch)",
            "LabeledControlRow(\"Include pets in meet-up plans\", ControlKind.Switch)", "LabeledControlRow(\"Venue early warning at", "LabeledControlRow(\"Low-battery mode\"",
            "LabeledControlRow(\"Sample data (test)\", ControlKind.Switch)").forEach { assertTrue(it, m.contains(it)) }
        assertFalse(m.contains("Text(\"Units\", color = Fg, modifier = Modifier.weight(1f))")); assertFalse(m.contains("Row(Modifier.horizontalScroll(rememberScrollState())) { Tunables.ALL_SAFE"))
        val v = src("SettingsV2.kt"); assertTrue(v.contains("SubcomposeLayout")); assertFalse(v.contains("maxLines")) }
}
