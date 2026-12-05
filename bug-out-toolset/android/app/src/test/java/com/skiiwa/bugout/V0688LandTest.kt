package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.88 landscape v1.1 + gates v3: compact height by window height, End pinned/red/64 dp, cluster one unit >= 0.8x, real theme registry. */
class V0688LandTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()

    @Test fun compactIsWindowHeightNotOrientation() {
        assertTrue(Land.compact(412)); assertTrue(Land.compact(479)); assertFalse(Land.compact(480)); assertFalse(Land.compact(914))
        assertFalse(src("Land.kt").contains("Configuration.ORIENTATION")); assertFalse(src("Land.kt").contains("orientation =="))
    }
    @Test fun panelWidthBounds() { assertEquals(360f, Land.panelDp(914f), 0.01f); assertEquals(280f, Land.panelDp(600f), 0.01f); assertEquals(320f, Land.panelDp(761.9f), 0.1f) }
    @Test fun clusterScalesAsOneUnitNeverBelow08() {
        assertEquals(1f, Land.clusterScale(400f, 200f), 0f); assertEquals(0.8f, Land.clusterScale(100f, 400f), 0f)
        val s = Land.clusterScale(300f, 330f); assertTrue(s in 0.8f..1f); assertEquals((300f - 16f) / 330f, s, 1e-4f)
        assertEquals(1f, Land.clusterScale(0f, 0f), 0f)
        val k = src("Land.kt"); assertTrue(k.contains("scaleX = s; scaleY = s"))   // uniform: one factor for both axes
        val m = src("MainActivity.kt"); assertTrue(m.contains("ScaledCluster(l88.on, l88.availDp)")); assertTrue(src("Wire86.kt").contains("ScaledCluster(true,"))
        assertFalse(src("SpeedDial.kt").contains("ScaledCluster"))   // protected cluster itself untouched
    }
    @Test fun endPinnedRed64InCompact() {
        assertEquals(64, Land.END_DP); assertEquals(0xFF8E2A1E, Land.END_ARGB)
        val c = src("NavChrome.kt"); assertTrue(c.contains("heightIn(min = endMinDp.dp).widthIn(min = endMinDp.dp)")); assertTrue(c.contains("Color(0xFF8E2A1E)"))
        val m = src("MainActivity.kt"); assertTrue(m.contains("bm86, if (l88.on) Land.END_DP else 48)")); assertTrue(m.contains("val bm86 = endBarMod(l88)"))
        assertTrue(src("Land.kt").contains(".verticalScroll(androidx.compose.foundation.rememberScrollState()).testTag(\"land:panel\")) { NavBanner("))   // card scrolls, bar is outside the scroll
        val w = src("Wire86.kt"); assertTrue(w.contains("Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Shot86Card() }")); assertTrue(w.contains("endMinDp = Land.END_DP"))
    }
    @Test fun plusNTabAndPortraitUnchanged() {
        val m = src("MainActivity.kt"); assertTrue(m.contains("if (l88.on) Modifier else Modifier.anchoredAboveEndBar(EndAnchor.live)"))
        assertTrue(src("Land.kt").contains("else Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding()"))
    }
    @Test fun themeChipsFromRealRegistry() {
        assertTrue(src("MainActivity.kt").contains("val th86 = Themes.loaded?.ok.orEmpty(); LayersSheetContent(mapType86, th86.map { it.name }"))
        assertTrue(src("Wire86.kt").contains("val th = Themes.loaded?.ok.orEmpty()"))
        val l = src("LayersSheet.kt"); for (n in listOf("\"Night Ops\"", "\"Da Vinci", "\"Light\"")) assertFalse(n, l.contains(n))
    }
}
