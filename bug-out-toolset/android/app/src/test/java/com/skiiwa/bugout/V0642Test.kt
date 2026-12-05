package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.BondUi
import com.skiiwa.bugout.mesh.SeenDevice
import org.junit.Assert.*
import org.junit.Test

/** 0.6.42: Razr discovery fixes, type chips, clutter icon-only, nicknames, friendly labels (paired only), masked MACs, v5 card/rail/counts. */
class V0642Test {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val razr = SeenDevice("C4:84:C0:E7:A1:3A", "motorola razr ultra 2025", BondUi.PAIRED, true, null)
    @Test fun bondedPhoneAlwaysShownUnderPhonesEvenIfNotHeard() {
        val g = MeshGraph.build(10_000_000, listOf(razr), emptyList(), emptyMap(), shown = setOf(DevType.PHONE))
        assertEquals(1, g.nodes.size); assertFalse(g.nodes[0].reachableNow)
        // bonded phone shows even with the Phones chip off
        assertEquals(1, MeshGraph.build(10_000_000, listOf(razr), emptyList(), emptyMap(), shown = setOf(DevType.BUGOUT)).nodes.size) }
    @Test fun codPhoneAlwaysWins() { assertEquals(DevType.PHONE, DevClassify.classify(DevClassify.MAJOR_PHONE, "ihoment_H5083", false))
        assertEquals(DevType.PHONE, DevClassify.classify(DevClassify.MAJOR_PHONE, "Quest 3", false)) }
    @Test fun discoveryAndBondStamps() { val m = src("MeshMapScreen.kt"); val b = src("BtPairScreen.kt")
        assertTrue(m.contains("while (true) { keepScanning(); delay(30_000) }") && m.contains("if (!a.isDiscovering) a.startDiscovery()"))
        assertTrue(b.contains("lastSeen[d.address] = System.currentTimeMillis()   // 0.6.42: a bond change")) }
    @Test fun chipsAndDefaults() {   // 0.6.43 scope: see V0643Test for the hidden set
        assertEquals(DevClassify.DEFAULT_SHOWN, DevClassify.decode(null)); assertEquals(setOf(DevType.PHONE, DevType.LIGHT), DevClassify.decode(DevClassify.encode(setOf(DevType.PHONE, DevType.LIGHT)))) }
    @Test fun clutterIconOnly() { assertEquals("Smart plug", displayFor("ihoment_H5083_4569", DevType.PLUG, false, null))
        assertTrue(src("MeshMapScreen.kt").contains("(clutter && n.id.hex != sel) || MeshGraph.iconOnly(s0, ov[i], pinned) -> n.type.glyph")); assertTrue(src("BtPairScreen.kt").contains("tap to show name")) }
    @Test fun friendlyOnlyWhenPairedAndUuidWhenRequired() {
        assertEquals("EcoFlow Delta 3", Friendly.label("EF-D31A1243", true)); assertNull(Friendly.label("EF-D31A1243", false))
        assertEquals("BLUETTI Elite 30 V2", Friendly.label("EL30V22537002869459", true)); assertEquals("Mammotion RTK base", Friendly.label("RBSA1BCVYN7", true))
        assertEquals("Renogy BT module", Friendly.label("BT-TH-92150CDF", true))
        assertNull("Mammotion needs name AND 0xFFFF UUID", Friendly.label("Luba-MN584BNM", true)); assertEquals("Mammotion Luba mower", Friendly.label("Luba-MN584BNM", true, listOf(Friendly.MAMMOTION_UUID))) }
    @Test fun nicknameWinsAndMacMasked() { assertEquals("Garage Delta", displayFor("EF-D31A1243", DevType.POWER, true, "Garage Delta"))
        assertEquals("••:••:••:••:A1:3A", Friendly.mask("C4:84:C0:E7:A1:3A")); assertTrue(Friendly.ECOFLOW_NOTE.contains("cloud"))
        val b = src("BtPairScreen.kt"); assertTrue(b.contains("combinedClickable(onLongClick = { renameMac = d.address })") && b.contains("getSharedPreferences(\"nick\", 0)"))
        assertTrue(src("MeshMapScreen.kt").contains("onLongPress = { tap ->")) }
    @Test fun headerThreeCountsWithDash() { val nodes = MeshGraph.build(1000, listOf(razr), emptyList(), mapOf(razr.address to 999L)).nodes
        assertEquals(MeshGraph.Counts(1, null, 1), MeshGraph.counts(nodes, meshOn = false, bondedKnown = true)); assertEquals("—", MeshGraph.dash(null)) }
    @Test fun railNeverCoveredAndClipped() { val s = src("MeshMapScreen.kt")
        assertTrue(s.contains("end = railW + 16.dp") && s.contains(".zIndex(2f)") && s.contains("clipRect(0f, top, w, bottom)"))
        assertTrue(s.contains("MeshGraph.placeLabels(") && s.contains("MeshGraph.faceLeft(d.p.x, youP.x)")) }   // 0.6.53 outward-facing; 0.6.44: inward flip + inset now in placeLabels
    @Test fun stepper() { assertEquals(PairStep.CODE_SHOWN, PairSteps.step(BondUi.NONE, true, false)); assertEquals(PairStep.HANDSHAKE, PairSteps.step(BondUi.PAIRING, true, false))
        assertEquals(PairStep.CONNECTED, PairSteps.step(BondUi.PAIRED, false, false)); assertEquals("482 913", PairSteps.group("482913")); assertEquals("4821 9130 77", PairSteps.group("4821913077")) }
}
