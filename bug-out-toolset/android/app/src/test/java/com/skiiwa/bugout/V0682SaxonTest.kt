package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.82 Saxon folds: mesh radar v1.1, truck errors 16sp, nav step rows wrap, tabs keep labels. */
class V0682SaxonTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    @Test fun railIconButtons() { val m = src("MeshMapScreen.kt")
        listOf("Scan", "North up", "Fit all", "Zoom in", "Zoom out").forEach { assertTrue(it, m.contains("RailBtn(\"$it\"")) }
        assertTrue(m.contains("PlainTooltip")); assertTrue(m.contains("contentDescription = b.desc")); assertFalse(m.contains("\"N/Fit\"")); assertFalse(m.contains("Text(l, fontSize")); assertEquals(5, MeshV6.RAIL_BTNS) }
    @Test fun noNameCuts() { val m = src("MeshMapScreen.kt"); assertFalse(m.contains("take(17)")); assertFalse(m.contains("take(12)")); assertFalse(m.contains("shortOf"))
        assertTrue(m.contains("setMaxLines(2)")); assertFalse(m.contains("4 * 56")) }
    @Test fun tipFlowRow() { val m = src("MeshMapScreen.kt"); assertTrue(m.contains("if (tipOn) FlowRow(")); assertTrue(m.contains("testTag(\"map:tip\")")) }
    @Test fun labelFloor() { assertTrue(MeshGraph.labelSp(MeshGraph.SCALE_MIN) >= 16f); assertTrue(src("MeshMapScreen.kt").contains("textSize = 16.sp.toPx(); color")) }
    @Test fun truckErrors16() { assertTrue(src("MainActivity.kt").contains("Text(\"ⓘ \", fontSize = 16.sp); Text(e, fontSize = 16.sp)")) }
    @Test fun stepRowsWrap() { val n = src("NavGuide.kt"); assertTrue(n.contains("heightIn(min = NavSpec.ROW_DP.dp)")); assertFalse(n.contains("height(NavSpec.ROW_DP.dp)")) }
    @Test fun tabsKeepLabels() { assertNotEquals(Declutter.TabFit.ICONS, Declutter.tabFit(280, 2f)); val m = src("MainActivity.kt")
        assertTrue(m.contains("Text(label, fontSize = tabPlan.sp(")); assertTrue(m.contains("maxLines = 1, softWrap = false,   /* 0.6.95 F26")); assertTrue(m.contains(".semantics { contentDescription = label }")) }   // 0.6.95 F26: one line (was 2-line wrap)
}
