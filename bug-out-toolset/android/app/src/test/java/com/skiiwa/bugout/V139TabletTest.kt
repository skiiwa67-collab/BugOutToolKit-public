package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class V139TabletTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun breakpoints() { assertEquals(Tablet139.Cls.COMPACT, Tablet139.cls(599)); assertEquals(Tablet139.Cls.MEDIUM, Tablet139.cls(600)); assertEquals(Tablet139.Cls.MEDIUM, Tablet139.cls(839))
        assertEquals(Tablet139.Cls.EXPANDED, Tablet139.cls(840)); assertEquals(Tablet139.Cls.MEDIUM, Tablet139.cls(753)) }   // ArtPad portrait
    @Test fun compactHasNoPanelsNoRail() { for (w in listOf(320, 411, 599)) { val t = Tablet139.widths(w, true, true, true)
        assertEquals(0f, t.rail + t.steps + t.layers, 0f); assertFalse(Tablet139.rail(Tablet139.cls(w))); assertEquals(1f, Tablet139.scaleFor(Tablet139.cls(w)), 0f) } }
    @Test fun mediumOneSidePanel() { val t = Tablet139.widths(753, true, true, true); assertEquals(0f, t.rail, 0f); assertEquals(0f, t.layers, 0f); assertEquals(320f, t.steps, 0.01f) }
    @Test fun expandedPanelsAndRail() { assertEquals(48f, Tablet139.widths(1280, true, true, true).layers, 0f); val t = Tablet139.widths(1600, true, true, true); assertEquals(80f, t.rail, 0f); assertEquals(360f, t.steps, 0f); assertEquals(320f, t.layers, 0f)
        assertEquals(1.15f, Tablet139.scaleFor(Tablet139.Cls.EXPANDED), 0f) }
    @Test fun mapKeepsHalf() { for (w in listOf(600, 700, 840, 900, 1024, 1280, 1600)) { val t = Tablet139.widths(w, true, true, true); assertTrue("$w", w - t.rail - t.steps - t.layers >= w / 2f) } }
    @Test fun collapseTabs48() { val t = Tablet139.widths(1280, true, false, false); assertEquals(48f, t.steps, 0f); assertEquals(48f, t.layers, 0f) }
    @Test fun offMapNoPanels() { val t = Tablet139.widths(1280, false, true, true); assertEquals(80f, t.rail, 0f); assertEquals(0f, t.steps + t.layers, 0f) }
    @Test fun mapBoxIsTheVisibleArea() { val m = src("MainActivity.kt"); assertTrue(m.contains("CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides mapCfg139)"))
        assertTrue(m.contains("if (!imeUp && !Tablet139.rail(cls139)) Row(")); assertTrue(m.indexOf("StepsPanel139(") < m.indexOf("BugOutMap(SeedRepository")); assertTrue(m.indexOf("LayersPanel139(") > m.indexOf("BugOutMap(SeedRepository")) }
    @Test fun roseScaleOutsideLocks() { assertTrue(src("Land.kt").contains("Tablet139.roseScale"))
        fun md5(n: String) = MessageDigest.getInstance("MD5").digest(File("src/main/java/com/skiiwa/bugout/$n").readBytes()).joinToString("") { "%02x".format(it) }.take(8)
        assertEquals("81fda9b9", md5("RoseTap.kt")); assertEquals("b3963f66", md5("GpsHub.kt")); assertEquals("3bbde376", md5("Pip.kt")); assertEquals("17f4b0cf", md5("PipPlan96.kt")) }
    @Test fun text16() { val t = src("Tablet139.kt"); assertFalse(Regex("fontSize = (1[0-5]|[0-9])\\.sp").containsMatchIn(t)); assertEquals(20, Tablet139.TITLE_SP) }
}
