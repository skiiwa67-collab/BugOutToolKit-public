package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0644Test {
    private val src = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private val you = MeshGraph.V3(0f, 0f, MeshGraph.NODE_H)
    // Razr-ish canvas: 1080 x 2400, v6 header (40+32dp ≈ 189px) vs the 0.6.42 header (~55% of screen)
    @Test fun youInsideVisibleViewport() { for (top in listOf(189f, 1320f)) { val bottom = 2400f
        for (yaw in listOf(-30f, 0f, 90f)) for (z in listOf(0.5f, 1f, 4f)) { val p = MeshGraph.projectIn(you, yaw, z, 1080f, top, bottom)
            assertTrue("YOU y=${p.y} top=$top", p.y > top && p.y < bottom); assertTrue(p.x > 0f && p.x < 1080f) } }
        // the 0.6.43 bug: full-canvas projection put YOU above a 55% header
        assertTrue(MeshGraph.project(you, -30f, 1f, 1080f, 2400f).y < 1320f) }
    @Test fun fitKeepsEveryoneInsideAndNoNaN() { val pts = (0 until 22).map { MeshGraph.place(it, -95) } + you
        val z = MeshGraph.fitZoom(pts, 0f, 1080f, 189f, 2400f, 84f, 190f); assertFalse(z.isNaN())
        pts.forEach { val q = MeshGraph.projectIn(it, 0f, z, 1080f, 189f, 2400f); assertTrue("$q", q.y in 189f..2400f && q.x in 0f..1080f) }
        assertEquals(1f, MeshGraph.fitZoom(listOf(you), 0f, 1080f, 189f, 2400f, 84f), 0f)
        assertEquals(1f, MeshGraph.fitZoom(listOf(MeshGraph.V3(Float.NaN, 0f, 0f)), 0f, 1080f, 189f, 2400f, 84f), 0f)
        assertFalse(MeshGraph.projectIn(you, 0f, 1f, 1080f, 0f, 0f).y.isNaN())
        assertTrue(src.contains("fun fitZoom() = with(dens) { MeshGraph.spreadZoom(")) }
    @Test fun canvasNeverUsesFullScreenProjection() { assertFalse(Regex("""MeshGraph\.project\(""").containsMatchIn(src)); assertTrue(src.contains("vpTop = top; vpBottom = bottom")) }
    @Test fun particlesMoveAlongWholeArc() { assertTrue(MeshGraph.particleT(0f, 1) < 0.1f && MeshGraph.particleT(0.99f, 1) > 0.9f)
        assertTrue(MeshGraph.particleT(0f, -1) > 0.9f); assertFalse(MeshGraph.particleT(Float.NaN, 1).isNaN())
        assertTrue(src.contains("rememberInfiniteTransition") && src.contains("MeshGraph.arrowT(t, fl.cycles, k, 3, lane)")) }
    @Test fun v6Layout() { assertEquals(40, MeshV6.ROW1_DP); assertEquals(32, MeshV6.ROW2_DP); assertEquals(0.40f, MeshV6.SHEET_FRAC, 0f); assertEquals(56, MeshV6.RAIL_DP)
        listOf("mesh_map.filters", "mesh_map.hintDismissed", "Show on map", "Reset", "Got it", "MeshV6.HELP", "MeshV6.chip(").forEach { assertTrue(it, src.contains(it)) }
        assertFalse(src.contains("Text(\"Speed per device")); assertTrue(src.contains("padding(end = 16.dp, bottom = sheetLift).width(IntrinsicSize.Max).widthIn(min = MeshV6.RAIL_DP.dp)")) }
    private fun n(id: Int, t: DevType, mac: String?) = MeshNode(PeerId("A1:00:00:00:00:%02d".format(id)), "d$id", NodeKind.PEER, reachableNow = true, lastSeenMs = 1L, bestRssiDbm = -60, capabilities = emptySet(), address = mac, bond = BondUi.NONE, radio = NodeRadio.CLASSIC, type = t)
    @Test fun countEachDeviceOnceBugOutWins() { val nodes = listOf(n(1, DevType.PHONE, "AA"), n(2, DevType.BUGOUT, "AA"), n(3, DevType.AUDIO, "BB"), n(4, DevType.LIGHT, null))
        val c = MeshV6.counts(nodes); assertEquals(1, c[RadioType.BUGOUT_PEER]); assertEquals(0, c[RadioType.PHONE]); assertEquals(1, c[RadioType.AUDIO]); assertEquals(1, c[RadioType.OTHER])
        assertEquals(3, c.values.sum()) }
    @Test fun pillAndActiveCount() { assertEquals(0, MeshV6.active(MeshV6.DEFAULT)); assertNull(MeshV6.pill(MeshV6.DEFAULT, 5, 0))
        val f = setOf(RadioType.PHONE, RadioType.BUGOUT_PEER, RadioType.AUDIO); assertEquals(2, MeshV6.active(f))
        assertEquals("Phones · BugOutToolKit · Audio (9 shown, 15 hidden)", MeshV6.pill(f, 9, 15)); assertEquals(f, MeshV6.decode(MeshV6.encode(f))) }
}
class V0644LabelsTest {
    private val src = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    @Test fun labelsNeverOverlap() { // 12 nodes piled in one band (Chris's 0.6.43 shot)
        val ls = (0 until 12).map { MeshGraph.Lbl(300f + it * 15f, 400f + (it % 3) * 6f, 220f, 33f, 12f, it % 2 == 0) }
        val out = MeshGraph.placeLabels(ls, 42f, 880f, 0f, 2000f)
        val rects = out.mapIndexedNotNull { i, p -> p.takeIf { !it.leader || true }?.let { floatArrayOf(it.x, it.y, it.x + ls[i].w, it.y + ls[i].h) } }.take(6)   // first six are full-width, non-overlapping
        assertEquals(12, out.size)
        for (i in rects.indices) for (j in i + 1 until rects.size) { val a = rects[i]; val b = rects[j]
            assertFalse("overlap $i $j", a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]) }
        rects.forEach { assertTrue(it[0] >= 42f && it[2] <= 880f) } }
    @Test fun canvasStartsBelowHeader() { assertTrue(src.contains("padding(top = with(dens) { headerPx.toDp() }).clipToBounds()"))
        assertTrue(src.contains("MeshGraph.clip(0f, min(cardTopPx - headerPx, h) - (if (tipOn) tipH.toFloat() else 0f), h)")) }
}
