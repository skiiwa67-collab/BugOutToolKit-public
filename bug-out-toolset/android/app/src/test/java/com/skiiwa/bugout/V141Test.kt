package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc141: Chris "NO side panel!" (tablet = phone layout) and no "HOME · here" label. */
class V141Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun tabletUsesPhoneLayout() {
        assertFalse(Tablet139.ON)
        for (w in listOf(600, 753, 840, 1280, 1600)) { val c = Tablet139.active(w)
            assertEquals(Tablet139.Cls.COMPACT, c); assertFalse(Tablet139.rail(c)); assertFalse(Tablet139.stepsPanel(c)); assertFalse(Tablet139.layersPanel(c))
            assertEquals(1f, Tablet139.scaleFor(c), 0f) }
        assertEquals(0f, Tablet139.NONE.rail + Tablet139.NONE.steps + Tablet139.NONE.layers, 0f)   // map keeps full width
        val m = src("MainActivity.kt")
        assertTrue(m.contains("val cls139 = Tablet139.active(cfg139.screenWidthDp)"))
        assertTrue(m.contains("val tw139 = if (!Tablet139.ON) Tablet139.NONE else Tablet139.widths("))
        assertFalse(m.contains("Tablet139.cls("))
    }
    @Test fun noHomeHereLabel() {
        assertFalse(HomeLayout.chip(0.05)); assertTrue(HomeLayout.chip(5.0)); assertTrue(HomeLayout.chip(null))
        val v = src("MapView.kt"); assertTrue(v.contains("out.chip?.takeIf { HomeLayout.chip(km) }"))
        assertTrue(v.contains("put(2, \"home-icon\", FeatureCollection.fromFeature"))   // marker kept
    }
    @Test fun searchFieldContrastEveryTheme() {
        val inks = listOf(0xFFF2F2F2L, 0xFFB8B8B8L, 0xFF1A1A1AL, 0xFF5F6368L, 0xFFD9B98CL, 0xFF202124L)
        val dir = File("src/main/assets/themes"); var n = 0
        for (f in dir.listFiles()!!.filter { it.name.endsWith(".json") && it.name != "functional-locked.json" }) {
            val m = Regex("\"chip_bg\"\\s*:\\s*\"#([0-9A-Fa-f]{6})\"").find(f.readText()) ?: continue
            val chip = 0xFF000000L or m.groupValues[1].toLong(16)
            for (night in listOf(true, false)) for (light in listOf(true, false)) { val fill = SearchScreen.fieldArgb(night, light, chip)
                for (i in inks) { n++
                    assertTrue("${f.name} text", MyPins.contrast(SearchScreen.fieldInk(fill, i), fill) >= 4.5)
                    assertTrue("${f.name} hint", MyPins.contrast(SearchScreen.fieldHint(fill, i), fill) >= 4.5) } } }
        assertTrue(n > 0)
        assertTrue(MyPins.contrast(SearchScreen.fieldInk(0xFFF6EDD8L, 0xFFF2F2F2L), 0xFFF6EDD8L) >= 4.5)   // ArtPad Da Vinci case
        val w = src("Wire86.kt"); assertTrue(w.contains("color = fHint) }")); assertTrue(w.contains("color = fInk), shape")); assertTrue(w.contains("cursorColor = fInk)"))
    }
    @Test fun tripDetailsContrastEveryTheme() { var n = 0
        for (f in File("src/main/assets/themes").listFiles()!!.filter { it.name.endsWith(".json") }) { val t = f.readText()
            val panels = Regex("\"panel\"\\s*:\\s*\"#([0-9A-Fa-f]{6})\"").findAll(t).map { 0xFF000000L or it.groupValues[1].toLong(16) }.toList()
            val accents = Regex("\"accent\"\\s*:\\s*\"#([0-9A-Fa-f]{6})\"").findAll(t).map { 0xFF000000L or it.groupValues[1].toLong(16) }.toList()
            for (p in panels + 0xFF1E212AL) for (a in accents + 0xFFCDB8FFL + 0xFF7FD1C1L) for (al in listOf(1f, 0.65f, 0.35f, 0.10f)) for (night in listOf(true, false)) { n++
                val bg = NavLink141.over(p, al, if (night) 0xFF000000L else 0xFFFFFFFFL)
                assertTrue("${f.name} ${a.toString(16)} on ${p.toString(16)} a=$al", MyPins.contrast(NavLink141.color(a, p, al, night), bg) >= 4.5) } }
        assertTrue(n > 0)
        assertEquals(0xFFD9C5FFL, NavLink141.color(0xFFD9C5FFL, 0xFF1E212AL, 1f, true))   // already readable: unchanged
        assertTrue(File("src/main/java/com/skiiwa/bugout/NavGuide.kt").readText().contains("Text(NavPeek95.DETAILS, color = Color(NavLink141.color("))
    }
}
