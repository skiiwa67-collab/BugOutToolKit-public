package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.86 Da Vinci batch-2: outlines, search fade, layers tile wrap, mesh fade, Layers sheet X only, 3D-only tilted rose. */
class V0686Batch2Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun outlineColors() { assertEquals(0xFF8A8F98, Wire86.outlineArgb(false)); assertEquals(0x99FFB300, Wire86.outlineArgb(true)); assertEquals(0x99, (Wire86.outlineArgb(true) ushr 24).toInt())
        assertTrue(Regex("outline86\\(\\)\\)").findAll(src("Wire86.kt")).count() + Regex("outline86\\(\\), Round").findAll(src("Wire86.kt")).count() >= 4) /* v1.1 search adds one */ }
    @Test fun searchFadeAndMeshFade() { val w = src("Wire86.kt"); assertTrue(w.contains("FullScreen({ Wire86.open = null }, bottomFade = true")); assertTrue(w.contains("search:fade")); assertTrue(w.contains("chips:fade")); assertTrue(Wire86.FADE_DP >= 48) }
    @Test fun layersTilesWrap() { val l = src("MapDetails131.kt"); assertTrue(l.contains("Text(t.label, color = if (on) txt else sec, fontSize = MapDetails131.LABEL_SP.sp, maxLines = 2, softWrap = true")); assertTrue(l.contains("max = MapDetails131.CHIP_MAX_DP.dp")); assertEquals(64, MapDetails131.CHIP_MAX_DP) }   // vc131 item 12: chips replace tiles
    @Test fun layersSheetXOnly() { val m = src("MainActivity.kt"); assertTrue(m.contains("Sheet(\"Layers\", header = false")); assertTrue(src("LayersSheet.kt").contains("fontSize = 22.sp, startPad = 16, onClose = onClose)")) }   // vc119: the X is the pinned SheetClose
    @Test fun rose3dOnly() { val n = src("NavBaseline.kt"); assertTrue(n.contains("rose3d: Boolean = false")); assertTrue(n.contains("if (rose3d) TiltedRose("))
        assertEquals(Math.cos(Math.toRadians(55.0)).toFloat(), NavBaseline.roseRatio(55.0), 1e-6f); assertEquals(1f, NavBaseline.roseRatio(0.0), 1e-6f)
        assertFalse(src("MainActivity.kt").contains("rose3d = view3d")); assertTrue(src("Wire86.kt").contains("pitch = if (is3d)"))   /* 0.6.85 dial + rose restored */; assertTrue("nav3d" in Wire86.SHOTS) }
}
