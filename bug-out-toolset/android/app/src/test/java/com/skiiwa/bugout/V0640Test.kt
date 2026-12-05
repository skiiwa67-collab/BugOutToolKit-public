package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.BondUi
import com.skiiwa.bugout.mesh.SeenDevice
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.40: base-map fallback + banner, starter tiles (PMTiles cut/merge), Radio Diagnostics v4 mesh map. */
class V0640Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    // ---- PMTiles ----
    @Test fun hilbertIdsMatchSpec() { assertEquals(0L, Pmtiles.zxyToId(0, 0, 0)); assertEquals(1L, Pmtiles.zxyToId(1, 0, 0))
        assertEquals(2L, Pmtiles.zxyToId(1, 0, 1)); assertEquals(3L, Pmtiles.zxyToId(1, 1, 1)); assertEquals(4L, Pmtiles.zxyToId(1, 1, 0)); assertEquals(5L, Pmtiles.zxyToId(2, 0, 0)) }
    @Test fun dirRoundTrip() { val es = listOf(Pmtiles.Entry(1, 0, 10, 1), Pmtiles.Entry(5, 10, 7, 1), Pmtiles.Entry(9, 100, 3, 2))
        assertEquals(es, Pmtiles.decodeDir(Pmtiles.encodeDir(es))) }
    private fun synth(dir: File): File { val f = File(dir, "s.pmtiles")
        val tiles = (0..2).flatMap { z -> (0 until (1 shl z)).flatMap { x -> (0 until (1 shl z)).map { y -> Pmtiles.zxyToId(z, x.toLong(), y.toLong()) to "t$z/$x/$y".toByteArray() } } }.toMap()
        Pmtiles.write(f, tiles, Pmtiles.Header(0, 0, 0, 0, 0, 0, 0, 0, 2, 2, 1, 0, 2), Pmtiles.gzip("{}".toByteArray()), 0, 2, doubleArrayOf(-180.0, -85.0, 180.0, 85.0), doubleArrayOf(0.0, 0.0)); return f }
    @Test fun writeReadRoundTrip() { val d = createTempDirSafe(); val f = synth(d)
        Pmtiles.Reader(f).use { r -> assertEquals("t2/3/1", String(r.tile(Pmtiles.zxyToId(2, 3, 1))!!)); assertNull(r.tile(Pmtiles.zxyToId(3, 0, 0))); assertEquals(21, r.all().size) } }
    @Test fun cutAndMergeOnRealExtractIfPresent() { val src = File("/workspace/pmt/dfw-z14.pmtiles"); if (!src.exists()) return
        val d = createTempDirSafe(); val out = File(d, "starter.pmtiles")
        val z = StarterTiles.cut(src, 32.7767, -96.7970, out)!!
        assertTrue("under 2.5 MB: ${out.length()}", out.length() <= StarterTiles.MAX_BYTES); assertTrue(z >= 12)
        Pmtiles.Reader(out).use { r -> assertNotNull(r.tile(Pmtiles.zxyToId(z, Pmtiles.lonToX(-96.797, z), Pmtiles.latToY(32.7767, z)))) }
        val base = File("src/main/assets/${BUILTIN_BASE}"); val merged = File(d, "m.pmtiles"); StarterTiles.merge(base, out, merged)
        Pmtiles.Reader(merged).use { r -> assertNotNull(r.tile(Pmtiles.zxyToId(z, Pmtiles.lonToX(-96.797, z), Pmtiles.latToY(32.7767, z)))); assertNotNull(r.tile(Pmtiles.zxyToId(8, Pmtiles.lonToX(-97.3, 8), Pmtiles.latToY(32.75, 8)))) } }
    @Test fun builtinBaseShippedSmall() { val f = File("src/main/assets/$BUILTIN_BASE"); assertTrue(f.exists() && f.length() in 500_000..3_000_000)
        Pmtiles.Reader(f).use { assertEquals(10, it.h.maxZ) } }
    private fun createTempDirSafe() = kotlin.io.path.createTempDirectory("pmt").toFile()
    // ---- base map state + banner ----
    @Test fun baseMapPriority() { assertEquals(BaseMap.FULL_LOCAL, MapTiles.pure(true, true, true)); assertEquals(BaseMap.STARTER, MapTiles.pure(false, true, true))
        assertEquals(BaseMap.ONLINE_SAVED, MapTiles.pure(false, true)); assertEquals(BaseMap.BUILTIN_LOW, MapTiles.pure(false, false)) }
    @Test fun bannerAndButtons() { val s = src("MapView.kt"); assertEquals("Map roads not downloaded yet", MapTiles.BANNER)
        assertTrue(s.contains("Text(\"Download online\"") && s.contains("enabled = false) { androidx.compose.material3.Text(MapTiles.NEARBY_SOON") && MapTiles.NEARBY_SOON.contains("coming soon"))
        assertTrue(s.contains("addOnDidFailLoadingMapListener") && s.contains("MapTiles.builtinStyle(ctx)")) }
    @Test fun starterConsentAndSidecar() { val m = src("MapView.kt"); val b = src("BtPairScreen.kt")
        assertTrue(m.contains("Import starter roads?") && m.contains("OpenDocument()") && m.contains("starterAsked"))
        assertTrue(b.contains("ACTION_SEND_MULTIPLE") && b.contains("BtPair.starterZip(app)") && b.contains("MapTiles.bestLocalSource(c)"))
        assertEquals("starter-tiles.zip", StarterTiles.ZIP_NAME); assertFalse("never online for starter tiles", b.substringAfter("fun starterZip").substringBefore("fun shareBluetoothOnly").contains("http")) }
    // ---- mesh map ----
    private val devs = listOf(SeenDevice("C4:84:C0:E7:A1:3A", "motorola razr ultra 2025", BondUi.PAIRED, true, -60), SeenDevice("AA:BB:CC:DD:EE:FF", null, BondUi.NONE, true, -90))
    @Test fun graphUsesRealDevicesOnly() { val g = MeshGraph.build(1000, devs, listOf("ble-peer-1"), mapOf("C4:84:C0:E7:A1:3A" to 900L, "AA:BB:CC:DD:EE:FF" to 950L))
        assertEquals(3, g.nodes.size); assertEquals(NodeRadio.BLE_MESH, g.nodes.last().radio)
        assertTrue(g.links.all { it.txBytesPerSec == null && it.rxBytesPerSec == null })
        assertEquals(LinkHealth.WEAK, g.links.first { it.b.hex == "AA:BB:CC:DD:EE:FF" }.health) }
    @Test fun pairedButSilentHasNoArc() { val g = MeshGraph.build(1_000_000, devs, emptyList(), emptyMap()); assertTrue(g.links.isEmpty()); assertFalse(g.nodes[0].reachableNow) }
    @Test fun greyReasons() { val g = MeshGraph.build(0, devs, listOf("ble-peer-1"), emptyMap())
        val razr = g.nodes[0]; val unp = g.nodes[1]; val ble = g.nodes[2]
        assertEquals("Already paired", MeshGraph.reason(razr, NodeCap.PAIR)); assertNull(MeshGraph.reason(razr, NodeCap.BT_SHARE))
        assertNull(MeshGraph.reason(unp, NodeCap.PAIR)); assertEquals("Pair first", MeshGraph.reason(unp, NodeCap.BT_SHARE))
        assertNotNull(MeshGraph.reason(ble, NodeCap.PAIR)); assertNotNull(MeshGraph.reason(ble, NodeCap.BT_SHARE)) }
    @Test fun projectionAndArc() { val a = MeshGraph.V3(0f, 0f, .35f); val b = MeshGraph.V3(2f, 0f, .35f)
        assertEquals(.35f + .32f * 2f, MeshGraph.arc(a, b, .5f).z, 1e-4f); assertEquals(.35f, MeshGraph.arc(a, b, 0f).z, 1e-4f)
        val near = MeshGraph.project(MeshGraph.V3(0f, -2f, 0f), 0f, 1f, 1000f, 2000f); val far = MeshGraph.project(MeshGraph.V3(0f, 2f, 0f), 0f, 1f, 1000f, 2000f)
        assertTrue(near.scale > far.scale && near.y > far.y) }
    @Test fun colorsAndMenu() { assertEquals(0xFF56B4E9.toInt(), MeshMap.TrafficOut.value.shr(32).toInt()); assertEquals(0xFFB39DFF.toInt(), MeshMap.TrafficIn.value.shr(32).toInt())
        val s = src("MeshMapScreen.kt"); listOf("\"Pair\"", "\"Send test file\"", "\"Send app via Bluetooth only (as .zip)\"", "\"Send .apk\"", "\"Test app link\"").forEach { assertTrue(it, s.contains(it)) }
        assertTrue(MeshOpen.CHIPS.contains("meshmap" to "Radio mesh map (3D)") && src("MainActivity.kt").contains("MeshOpen.open(id)") && src("MainActivity.kt").contains("if (BtPair.open) BtPairScreen")) }
}
