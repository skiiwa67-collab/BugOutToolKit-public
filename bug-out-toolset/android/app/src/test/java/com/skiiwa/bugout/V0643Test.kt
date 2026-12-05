package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.BondUi
import com.skiiwa.bugout.mesh.SeenDevice
import org.junit.Assert.*
import org.junit.Test

/** 0.6.43: clutter hidden entirely (map + list), Show-all escape hatch off + warns, send never gated by type, offline-roads status always shown. */
class V0643Test {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val hiddenTypes = listOf(DevType.LIGHT, DevType.PLUG, DevType.SENSOR, DevType.IOT, DevType.OTHER, DevType.POWER, DevType.ROBOT, DevType.VR)
    private val keptTypes = listOf(DevType.PHONE, DevType.BUGOUT, DevType.COMPUTER, DevType.WEARABLE, DevType.AUDIO)
    @Test fun hiddenAndKeptSets() { assertEquals(hiddenTypes.toSet(), DevClassify.CLUTTER); assertEquals(keptTypes, DevClassify.CHIPS)
        hiddenTypes.forEach { assertFalse(it.name, DevClassify.showsSet(it, DevType.entries.toSet(), false, showAll = false)); assertFalse(it.name, DevClassify.visibleInList(it, false, false)) }
        keptTypes.forEach { assertTrue(it.name, DevClassify.showsSet(it, DevClassify.DEFAULT_SHOWN)); assertTrue(it.name, DevClassify.visibleInList(it, false, false)) } }
    @Test fun showAllEscapeHatchOffByDefaultAndWarns() { assertTrue(DevClassify.showsSet(DevType.LIGHT, DevClassify.DEFAULT_SHOWN, showAll = true))
        assertNull(DevClassify.clutterWarning(false)); assertNotNull(DevClassify.clutterWarning(true))
        val r = src("MeshRuntime.kt"); assertTrue(r.contains("var showAllDevices = false") && r.contains("getBoolean(\"showAllDevices\", false)"))
        assertTrue(src("RadioDiagUi.kt").contains("Tog(\"Show all devices (All)\"")) }
    @Test fun mapAndListBothFilter() { val g = MeshGraph.build(1000, listOf(SeenDevice("A1:00:00:00:00:01", "EF-D31A1243", BondUi.PAIRED, true, -60),
            SeenDevice("A1:00:00:00:00:02", "Quest 3", BondUi.NONE, true, -70), SeenDevice("A1:00:00:00:00:03", "Amazfit T-Rex 2", BondUi.NONE, true, -70)), emptyList(),
            emptyMap(), shown = DevClassify.DEFAULT_SHOWN)
        assertEquals(listOf("Amazfit T-Rex 2"), g.nodes.map { it.displayName })
        assertTrue(src("BtPairScreen.kt").contains("filter { d -> DevClassify.visibleInList(")) }
    @Test fun sendNeverGatedByType() { // every shown (or Show-all) node of ANY type gets the same send eligibility: only bond + classic address matter
        DevType.entries.forEach { ty -> val n = MeshNode(PeerId("A1:00:00:00:00:09"), "x", NodeKind.PEER, reachableNow = true, lastSeenMs = 0, bestRssiDbm = null,
                capabilities = setOf(NodeCap.PAIR, NodeCap.BT_SHARE, NodeCap.FILE, NodeCap.APP_LINK), address = "A1:00:00:00:00:09", bond = BondUi.PAIRED, radio = NodeRadio.CLASSIC, type = ty)
            assertNull(ty.name, MeshGraph.reason(n, NodeCap.BT_SHARE)) }
        val m = src("MeshMapScreen.kt"); val sheet = m.substringAfter("fun NodeSheet(")
        listOf("Text(\"Send .apk\")", "Text(\"Send app via Bluetooth only (as .zip)\")").forEach { assertTrue(it, sheet.contains(it)) }
        assertFalse(Regex("DevType\\.PHONE[^\\n]*(Send|enabled)").containsMatchIn(sheet))
        assertFalse(src("MeshGraph.kt").substringAfter("fun reason(").substringBefore("else -> null }").contains(".type")) }
    @Test fun offlineRoadsStatusAlwaysShown() { val st = MapTiles.Status.S(MapTiles.Status.Pack(false, 0, null), MapTiles.Status.Pack(true, 3_551_183, 1_760_000_000_000), MapTiles.Status.Pack(true, 2_394_512, null))
        val l = MapTiles.Status.lines(st); assertTrue(l[0].contains("not on this device")); assertTrue(l[1].startsWith("Starter roads: installed (3.6 MB, imported ")); assertTrue(l[2].contains("2.4 MB"))
        assertEquals("Offline roads: full ✗ · starter ✓ · built-in ✓", MapTiles.Status.summary(st))
        val mv = src("MapView.kt"); assertTrue(mv.contains("// 0.6.43: always-on offline-roads status") && mv.contains("putLong(\"starterImportedMs\""))
        assertTrue(src("MainActivity.kt").contains("MapTiles.Status.lines(MapTiles.Status.of(ctx))") && src("MeshMapScreen.kt").contains("MapTiles.Status.line(app)")) }
}

/** 0.6.43 (Da Vinci): connection lines restored. */
class V0643LinesTest {
    private fun dev(i: Int, name: String, bond: BondUi) = SeenDevice("A1:00:00:00:%02X:%02X".format(i / 256, i % 256), name, bond, true, -60)
    @Test fun oneLinePerHeardNode() { val devs = (0 until 22).map { dev(it, "Pixel $it", BondUi.NONE) } + (22 until 25).map { dev(it, "Pixel $it", BondUi.PAIRED) }
        val seen = devs.take(22).associate { it.address to 1000L }
        val g = MeshGraph.build(1000, devs, emptyList(), seen, shown = DevClassify.DEFAULT_SHOWN)
        val heard = g.nodes.count { it.reachableNow }; assertEquals(22, heard)
        val ls = MeshGraph.lines(g)
        assertEquals(22, ls.count { it.style != MeshGraph.LineStyle.PAIRED_SILENT })
        assertEquals(3, ls.count { it.style == MeshGraph.LineStyle.PAIRED_SILENT })
        assertEquals("every visible node gets a line", g.nodes.size, ls.size) }
    @Test fun linesRegardlessOfFilter() { val devs = listOf(dev(1, "EF-D31A1243", BondUi.PAIRED), dev(2, "ihoment_H5083", BondUi.NONE), dev(3, "Pixel", BondUi.NONE))
        val g = MeshGraph.build(10_000_000, devs, emptyList(), emptyMap(), shown = DevClassify.DEFAULT_SHOWN, showAll = true)   // nobody heard recently
        assertEquals(3, g.nodes.size); assertEquals(3, MeshGraph.lines(g).size)
        val s = java.io.File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText(); assertTrue(s.contains("if (!a.isDiscovering) a.startDiscovery()")) }
    @Test fun styles() { val g = MeshGraph.build(1000, listOf(dev(1, "Pixel", BondUi.NONE), dev(2, "razr", BondUi.PAIRED)), listOf("ble-peer"), mapOf(dev(1, "", BondUi.NONE).address to 1000L))
        val ls = MeshGraph.lines(g).associateBy { it.to.hex }
        ls.getValue("ble-peer").let { assertEquals(MeshGraph.LineStyle.PEER, it.style); assertEquals(3f, it.widthDp); assertTrue(it.dots) }
        ls.getValue(dev(1, "", BondUi.NONE).address).let { assertEquals(MeshGraph.LineStyle.OTHER, it.style); assertEquals(3f, it.widthDp); assertEquals(1f, it.alpha); assertFalse(it.dots) }
        ls.getValue(dev(2, "", BondUi.NONE).address).let { assertEquals(MeshGraph.LineStyle.PAIRED_SILENT, it.style); assertEquals(0.90f, it.alpha); assertArrayEquals(floatArrayOf(8f, 6f), it.dash, 0f) } }
    @Test fun neverZeroClipAndLinksBeforeNodes() { assertEquals(0f to 2000f, MeshGraph.clip(500f, 500f, 2000f)); assertEquals(0f to 2000f, MeshGraph.clip(900f, 100f, 2000f)); assertEquals(300f to 1500f, MeshGraph.clip(300f, 1500f, 2000f))
        val s = java.io.File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
        assertTrue(s.indexOf("lineSpecs.forEach { ln ->") in 1 until s.indexOf("MeshGraph.RINGS.forEach"))   // 0.6.52: links under rings, and before nodes
        assertTrue(s.indexOf("MeshGraph.RINGS.forEach") < s.indexOf("data class Drawn(")) }
}
