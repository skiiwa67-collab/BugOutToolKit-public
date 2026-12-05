package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0648Test {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private val bt = File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText()
    private fun n(id: String, name: String?, ty: DevType, bond: BondUi, heard: Boolean, rssi: Int? = -60) =
        MeshNode(PeerId(id), name, NodeKind.PEER, reachableNow = heard, lastSeenMs = if (heard) 1L else 0L, bestRssiDbm = rssi,
            capabilities = emptySet(), address = id, bond = bond, radio = NodeRadio.CLASSIC, type = ty)
    @Test fun tapSelectsProjectedNode() {
        val nodes = listOf(n("A1:00:00:00:00:01", "razr", DevType.PHONE, BondUi.PAIRED, false), n("A1:00:00:00:00:02", "MINIME", DevType.COMPUTER, BondUi.PAIRED, true))
        val pos = nodes.mapIndexed { i, x -> x.id to MeshGraph.place(i, x.bestRssiDbm) }.toMap()
        val w = 1080f; val top = 0f; val bottom = 2000f; val yaw = -30f; val zoom = 1f
        val target = nodes[1]; val p = MeshGraph.projectIn(pos.getValue(target.id), yaw, zoom, w, top, bottom)
        assertEquals(target.id, MeshGraph.hitTest(nodes, pos, yaw, zoom, w, top, bottom, p.x, p.y, MeshGraph.TAP_DP)?.id)
        assertNull(MeshGraph.hitTest(nodes, pos, yaw, zoom, w, top, bottom, 5f, 5f, MeshGraph.TAP_DP))   // miss far away
        // pointerInput(Unit) + rememberUpdatedState so yaw/zoom/g stay live after pan
        assertTrue(map.contains("rememberUpdatedState(g)") && map.contains("fun hitNow(") && map.contains("MeshGraph.hitTest("))
        assertTrue(map.contains("pointerInput(Unit) { detectTapGestures")) }
    @Test fun mergeDuplicateMinime() {
        assertEquals("minime", MeshGraph.norm("MINIME")); assertEquals("minime", MeshGraph.norm("Mini-Me")); assertEquals("minime", MeshGraph.norm("Mini_Me"))
        val a = n("AA:00:00:00:00:01", "MINIME", DevType.COMPUTER, BondUi.NONE, true, -55)
        val b = n("AA:00:00:00:00:02", "Mini-Me", DevType.COMPUTER, BondUi.PAIRED, false, null)
        val m = MeshGraph.mergeSame(listOf(a, b)); assertEquals(1, m.size)
        assertEquals(BondUi.PAIRED, m[0].bond); assertTrue(m[0].reachableNow); assertEquals(-55, m[0].bestRssiDbm)
        // different type: keep both
        assertEquals(2, MeshGraph.mergeSame(listOf(a, n("AA:00:00:00:00:03", "Mini-Me", DevType.PHONE, BondUi.PAIRED, false))).size)
        // neither bonded: keep both
        assertEquals(2, MeshGraph.mergeSame(listOf(a, n("AA:00:00:00:00:04", "Mini-Me", DevType.COMPUTER, BondUi.NONE, false))).size) }
    @Test fun passivePresenceAndSilentLabel() {
        assertTrue(bt.contains("SCAN_MODE_LOW_LATENCY") && bt.contains("startScan(emptyList()") && bt.contains("setLegacy(false)"))
        assertTrue(bt.contains("startPresence(app)") && bt.contains("BLE presence scan started"))
        assertEquals("paired, silent", MeshGraph.silentSuffix(n("x", "Mini-Me", DevType.COMPUTER, BondUi.PAIRED, false)))
        assertEquals("not heard", MeshGraph.silentSuffix(n("y", "razr", DevType.PHONE, BondUi.NONE, false)))
        assertNull(MeshGraph.silentSuffix(n("z", "razr", DevType.PHONE, BondUi.PAIRED, true)))
        assertTrue(MeshGraph.lastSeenText(n("x", "m", DevType.COMPUTER, BondUi.PAIRED, false), 1000).contains("silent")) }
    @Test fun compactShownHiddenChip() {
        assertEquals("4 shown · 43 hidden ▾", MeshV6.chip(4, 43))
        assertTrue(map.contains("MeshV6.chip(g.nodes.size, hiddenShown)") && map.contains("clickable { sheetOpen = true }"))
        assertFalse(map.contains("Row(Modifier.height(MeshV6.ROW2_DP.dp)"))   // counts row gone
        assertFalse(map.contains("if (stripOpen) Row(Modifier.height(MeshV6.STRIP_DP.dp)")) }
}
class V0649Test {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    @Test fun closeNeverPushedOffAndCardNoDupLine() { assertTrue(map.contains("modifier = Modifier.weight(1f, fill = false))   // 0.6.49") && map.contains("Text(\"✕\", color = MeshMap.TrafficOut, fontSize = 20.sp)"))
        assertEquals(1, Regex(java.util.regex.Pattern.quote("Friendly.mask(it) } ?: MeshGraph.shortId(n.id.hex)) + \" · \" + n.radio.label")).findAll(map).count())
        assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/Vc135.kt").readText().contains("Text(\"✎ Rename\", fontSize = 16.sp, maxLines = 1)")) }   // vc135 PC-4: Rename lives in the action row
}
class V0649LabelTest {
    @Test fun labelStaysByItsNode() { // node at the right edge: label must sit beside it, not be clamped across the screen
        val l = MeshGraph.Lbl(1040f, 600f, 500f, 60f, 24f, true)
        val p = MeshGraph.placeLabels(listOf(l), 40f, 900f, 0f, 2000f, shortW = listOf(200f))[0]
        assertTrue("label at ${p.x}", !p.leader && p.x + (if (p.short) 200f else l.w) >= 900f - 1f)   // 0.6.53: no leader; held against the edge nearest its node
        assertTrue(File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText().contains("if (!fitted && g.nodes.isNotEmpty() && vpW > 1f)")) }
}

class V0650Test {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    @Test fun everyLabelPlacedNeverAcrossYou() { val you = floatArrayOf(480f, 980f, 600f, 1100f)
        val ls = (0 until 20).map { MeshGraph.Lbl(500f + (it % 4) * 10f, 1000f + (it % 3) * 8f, 260f, 50f, 20f, it % 2 == 0) }
        val out = MeshGraph.placeLabels(ls, 40f, 900f, 300f, 2000f, avoid = listOf(you), shortW = ls.map { 140f })
        assertEquals(20, out.size)   // never dropped
        out.forEachIndexed { i, s -> val w = if (s.short) 140f else ls[i].w
            assertFalse("label $i across YOU", s.x < you[2] && you[0] < s.x + w && s.y < you[3] && you[1] < s.y + ls[i].h) }
        assertTrue(out.none { it.leader }); assertFalse(map.contains("leader line to a displaced label")) }   // 0.6.53 #2: no leader lines
    @Test fun renameFitsOnItsOwnRow() { val v = java.io.File("src/main/java/com/skiiwa/bugout/Vc135.kt").readText(); assertTrue(v.contains("testTag(\"card:rename\")") && v.contains("FlowRow(")) }   // vc135 PC-4: wraps, never clips
    @Test fun testTagsForAdb() { listOf("testTagsAsResourceId = true", "testTag(\"map:chip\")", "testTag(\"map:close\")", "testTag(\"map:filterSheet\")", "testTag(\"filter:\" + rt.name)",
        ".testTag(\"node:\" + ", "contentDescription = \"Node \" + nm", "testTag(\"card:pair\")", "testTag(\"card:close\")",
        "testTag(\"card:sendTest\")", "testTag(\"card:sendZip\")", "testTag(\"card:sendApk\")", "testTag(\"card:appLink\")").forEach { assertTrue(it, map.contains(it)) }; assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/Vc135.kt").readText().contains("testTag(\"card:details\")")) }
}
class V0651Test {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private fun n(id: String, name: String?, ty: DevType, bond: BondUi, heard: Boolean, rssi: Int? = null) =
        MeshNode(PeerId(id), name, NodeKind.PEER, reachableNow = heard, lastSeenMs = if (heard) 1L else 0L, bestRssiDbm = rssi,
            capabilities = emptySet(), address = id, bond = bond, radio = NodeRadio.CLASSIC, type = ty)
    @Test fun razrMergesToOneNode() {
        val bonded = n("AA:00:00:00:00:3A", "motorola razr ultra 2025", DevType.PHONE, BondUi.PAIRED, false)
        val ble = n("5C:11:22:33:44:55", "Motorola Razr Ultra 2025", DevType.OTHER, BondUi.NONE, true, -48)   // rotating BLE address
        val m = MeshGraph.mergeSame(listOf(bonded, ble)); assertEquals(1, m.size)
        assertEquals(BondUi.PAIRED, m[0].bond); assertTrue(m[0].reachableNow); assertEquals(-48, m[0].bestRssiDbm)
        // two unbonded BLE phones with the same name (rotated address) also fold
        assertEquals(1, MeshGraph.mergeSame(listOf(n("1", "razr", DevType.PHONE, BondUi.NONE, true, -60), n("2", "RAZR", DevType.PHONE, BondUi.NONE, true, -55))).size)
        // different names stay apart
        assertEquals(2, MeshGraph.mergeSame(listOf(bonded, n("3", "Pixel 8", DevType.PHONE, BondUi.NONE, true))).size) }
    @Test fun ringFromSmoothedRssi() {
        assertEquals(-48, MeshGraph.smoothMax(listOf(1000L to -70, 5000L to -48, 9000L to -60), 10_000))
        assertNull(MeshGraph.smoothMax(listOf(1000L to -48), 20_000))   // stale
        assertEquals(-100, MeshGraph.ringRssi(null))
        val near = MeshGraph.place(0, MeshGraph.ringRssi(-50)); val far = MeshGraph.place(0, MeshGraph.ringRssi(null))
        assertEquals(MeshGraph.ringR(-50), kotlin.math.hypot(near.x, near.y), 1e-3f); assertTrue(kotlin.math.hypot(far.x, far.y) > kotlin.math.hypot(near.x, near.y) + 1f)
        assertFalse(map.contains("inner = true)"))   // no special inner ring for silent phones
        assertTrue(map.contains("BtPair.smoothedRssi(now)")) }
    @Test fun everyRenderedNodeTappableIncludingOuterRing() {
        val nodes = (0 until 8).map { n("A1:00:00:00:00:0$it", "dev$it", DevType.PHONE, BondUi.PAIRED, it % 2 == 0, if (it % 2 == 0) -50 - it * 6 else null) }
        val pos = nodes.mapIndexed { i, x -> x.id to MeshGraph.place(i, MeshGraph.ringRssi(x.bestRssiDbm.takeIf { x.reachableNow })) }.toMap()
        val w = 1080f; val top = 0f; val bottom = 2100f; val rail = floatArrayOf(w - 190f, bottom - 630f)
        val z = MeshGraph.fitZoom(pos.values.toList() + MeshGraph.V3(0f, 0f, MeshGraph.NODE_H), 0f, w, top, bottom, 63f, railRect = rail)
        nodes.forEach { x -> val p = MeshGraph.projectIn(pos.getValue(x.id), 0f, z, w, top, bottom)
            assertFalse("${x.displayName} under rail", p.x > rail[0] && p.y > rail[1])
            assertEquals(x.id, MeshGraph.hitTest(nodes, pos, 0f, z, w, top, bottom, p.x, p.y, 126f)?.id) } }
    @Test fun ringLabelsAndStatusLine() { assertTrue(map.contains("MeshGraph.freeOf(r0, taken)") && map.contains("isAntiAlias = true; alpha = 255; setShadowLayer("))
        assertEquals("paired, silent", MeshGraph.subLine(n("x", "razr", DevType.PHONE, BondUi.PAIRED, false), null))   // 0.6.52: no "rate —" until measured
        assertEquals("", MeshGraph.subLine(n("y", "razr", DevType.PHONE, BondUi.PAIRED, true), null)); assertEquals("~12 KB/s", MeshGraph.subLine(n("y", "razr", DevType.PHONE, BondUi.PAIRED, true), 12_000.0))
        assertFalse(map.contains("\" (\" + MeshGraph.silentSuffix(n) + \")\"")) }
}
