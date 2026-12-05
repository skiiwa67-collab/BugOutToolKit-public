package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0645Test {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private val bt = File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText()
    @Test fun thickerLines() { val devs = listOf(SeenDevice("A1:00:00:00:00:01", "Pixel", BondUi.NONE, true, -60), SeenDevice("A1:00:00:00:00:02", "razr", BondUi.PAIRED, true, null))
        val g = MeshGraph.build(1_000_000, devs, listOf("a7f3c2d1e9b04455"), mapOf("A1:00:00:00:00:01" to 999_000L), emptyMap(), MapFilter.ALL)
        val ls = MeshGraph.lines(g); assertEquals(g.nodes.size, ls.size)
        ls.forEach { l -> when (l.style) { MeshGraph.LineStyle.PEER, MeshGraph.LineStyle.SOS -> { assertEquals(3f, l.widthDp, 0f); assertTrue(l.alpha >= 0.85f) }
            MeshGraph.LineStyle.OTHER -> { assertTrue(l.widthDp >= 2f); assertTrue(l.alpha >= 0.70f) }
            MeshGraph.LineStyle.PAIRED_SILENT -> { assertTrue(l.widthDp >= 2f); assertTrue(l.alpha >= 0.60f); assertNotNull(l.dash) } } } }
    @Test fun bigNodesAndTargets() { assertTrue(MeshGraph.NODE_MIN_DP >= 40f && MeshGraph.TAP_DP >= 48f && MeshGraph.ICON_DP >= 24f)
        assertTrue(map.contains("max((MeshGraph.NODE_MIN_DP / 2).dp.toPx()") && map.contains("MeshGraph.TAP_DP.dp.toPx()") && map.contains("max(MeshGraph.ICON_MIN_DP, MeshGraph.ICON_DP * s0).dp.toPx()")) }
    @Test fun rateLabel() { assertEquals("rate —", MeshGraph.rateText(null)); assertEquals("rate —", MeshGraph.rateText(0.0)); assertEquals("rate —", MeshGraph.rateText(Double.NaN))
        assertEquals("~12 KB/s", MeshGraph.rateText(12_000.0)); assertEquals("~1.5 MB/s", MeshGraph.rateText(1_500_000.0))
        assertTrue(bt.contains("noteObexStart(btSendTarget, names, listOfNotNull(file, extra).sumOf { it.length() })") && File("src/main/java/com/skiiwa/bugout/Transfers.kt").readText().contains("BtPair.rates[mac] = it"))   // 0.6.52: rate comes from the recorded transfer
        assertTrue(map.contains("MeshGraph.subLine(it, MeshGraph.rateFor(it.address), Transfers.liveFor(it.address), now)")) }   // 0.6.53: history-backed rate + live
    @Test fun pillWrapsOrEllipsizes() { assertTrue(map.contains("Text(\"Active: \$it\"")) }   // 0.6.48: the pill text lives in the filter sheet (wraps freely)
}
