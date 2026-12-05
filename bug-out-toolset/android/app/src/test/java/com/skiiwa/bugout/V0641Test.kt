package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.BondUi
import com.skiiwa.bugout.mesh.SeenDevice
import org.junit.Assert.*
import org.junit.Test

/** 0.6.41: device-type classifier, Phones/BugOut/All filter (default Phones), correct paired-not-heard count. */
class V0641Test {
    private fun c(name: String?, major: Int? = null, ble: Boolean = false) = DevClassify.classify(major, name, ble)
    @Test fun junkByName() {
        listOf("Govee H6008", "GBK_H6114_FB2B").forEach { assertEquals(it, DevType.LIGHT, c(it)) }
        listOf("ihoment_H5083_4569", "GVH5086BE19").forEach { assertEquals(it, DevType.PLUG, c(it)) }   // 0.6.42: Govee H508x are plugs
        listOf("EF-D3690255", "ECO-WORTHY 02_B479", "Anker SOLIX C200 DC").forEach { assertEquals(it, DevType.POWER, c(it)) }
        listOf("BT-TH-92150CDF", "KG-08A").forEach { assertEquals(it, DevType.SENSOR, c(it)) }
        assertEquals(DevType.IOT, c("IOTWF686")); assertEquals(DevType.ROBOT, c("Luba-MN584BNM")); assertEquals(DevType.VR, c("Quest 3")) }
    @Test fun byMajorClass() { assertEquals(DevType.PHONE, c("XYZ", DevClassify.MAJOR_PHONE)); assertEquals(DevType.COMPUTER, c(null, DevClassify.MAJOR_COMPUTER))
        assertEquals(DevType.AUDIO, c("x", DevClassify.MAJOR_AUDIO_VIDEO)); assertEquals(DevType.WEARABLE, c("y", DevClassify.MAJOR_WEARABLE)); assertEquals(DevType.OTHER, c("z", DevClassify.MAJOR_UNCATEGORIZED)) }
    @Test fun phoneClassBeatsJunkName() { assertEquals(DevType.PHONE, c("smart thing", DevClassify.MAJOR_PHONE)); assertEquals(DevType.PHONE, c("motorola razr ultra 2025")) }
    @Test fun bleMeshIsBugout() { assertEquals(DevType.BUGOUT, c("ihoment", null, true)) }
    @Test fun filterDefaultPhonesWithWarnOnAll() { assertTrue(DevClassify.shows(DevType.PHONE, MapFilter.PHONES) && DevClassify.shows(DevType.BUGOUT, MapFilter.PHONES))
        assertFalse(DevClassify.shows(DevType.LIGHT, MapFilter.PHONES)); assertFalse(DevClassify.shows(DevType.PHONE, MapFilter.BUGOUT)); assertTrue(DevClassify.shows(DevType.LIGHT, MapFilter.ALL))
        assertNotNull(DevClassify.warning(MapFilter.ALL)); assertNull(DevClassify.warning(MapFilter.PHONES))
        val s = java.io.File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText(); assertTrue(s.contains("MeshV6.decode(prefs.getString(\"mesh_map.filters\", null))")) }   // 0.6.48: chips moved into the filter sheet
    @Test fun pairedNotHeardCountsOnlyBonded() {
        val devs = listOf(SeenDevice("A1:00:00:00:00:01", "Pixel 8", BondUi.PAIRED, true, null), SeenDevice("A1:00:00:00:00:02", "GVH5086", BondUi.NONE, true, -70),
            SeenDevice("A1:00:00:00:00:03", "razr", BondUi.PAIRED, true, -60), SeenDevice("A1:00:00:00:00:04", "EF-1", BondUi.PAIRED, true, null))
        val seen = mapOf("A1:00:00:00:00:02" to 1000L, "A1:00:00:00:00:03" to 1000L)
        val all = MeshGraph.build(1000, devs, emptyList(), seen)
        assertEquals(2, all.nodes.count { it.reachableNow }); assertEquals(2, MeshGraph.pairedNotHeard(all.nodes))
        val ph = MeshGraph.build(1000, devs, emptyList(), seen, filter = MapFilter.PHONES)
        assertEquals(listOf("Pixel 8", "razr"), ph.nodes.map { it.displayName }); assertEquals(1, MeshGraph.pairedNotHeard(ph.nodes))
        assertEquals(2, MeshGraph.hiddenCount(1000, devs, emptyList(), seen, emptyMap(), MapFilter.PHONES)) }
}
