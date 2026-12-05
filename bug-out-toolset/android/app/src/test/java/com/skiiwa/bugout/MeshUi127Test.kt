package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MeshUi127Test {
    private val hdrHex = MeshUi127.Hdr.values().flatMap { listOf(it.light, it.night) }.map { "%06X".format(it and 0xFFFFFF) }.toSet() - setOf("5F6368", "9AA0A6", "00695C", "009E73")
    @Test fun h1_headerColoursOnlyInHeaders() {
        for (f in listOf("MeshMapScreen.kt", "MeshGraph.kt", "Presence127.kt", "BtPairScreen.kt")) { val s = File("src/main/java/com/skiiwa/bugout/$f").takeIf { it.exists() }?.readText()?.uppercase() ?: continue
            for (h in hdrHex) assertFalse("$h in $f", s.contains("0XFF$h")) }
        val ui = File("src/main/java/com/skiiwa/bugout/MeshUi127.kt").readText()
        assertTrue(ui.contains("Text(s.title, color = c")); assertEquals(1, Regex("Color\\(if \\(night\\) s\\.hdr").findAll(ui).count())
        assertTrue(MeshUi127.SECTIONS.all { it.title.isNotBlank() }) }
    @Test fun h2_greysAndTealNeverHeadPeerList() {
        val bad = setOf(MeshUi127.Hdr.XFER, MeshUi127.Hdr.LOC)
        assertTrue(MeshUi127.SECTIONS.filter { it.peerList }.none { it.hdr in bad }); assertEquals(MeshUi127.Hdr.OFFLINE, MeshUi127.OFFLINE_SUBGROUP)
        assertNotEquals(MeshUi127.Hdr.LOC, MeshUi127.OFFLINE_SUBGROUP) }
    @Test fun h3_cellDashDistinct() {
        val cell = MeshUi127.Transport.CELL.dash!!; assertArrayEquals(floatArrayOf(4f, 2f), cell, 0f)
        assertFalse(cell.contentEquals(MeshUi127.NO_TOLLS_DASH)); assertFalse(cell.contentEquals(MeshUi127.OFFLINE_LINK_DASH))
        assertFalse(MeshUi127.Transport.BT.dash!!.contentEquals(MeshUi127.NO_TOLLS_DASH)); assertNull(MeshUi127.Transport.WIFI.dash)
        assertEquals(listOf(1f, 1f), Alt120.Kind.NO_TOLLS.dash) }
    @Test fun devMeshSkeleton() { assertEquals(listOf("Radios", "Pair a phone", "Peers", "Remote reach", "Location share", "Share the app"), MeshUi127.SECTIONS.map { it.title })
        assertEquals(mapOf(3 to listOf("meshRelayUi")), MeshUi127.Dev.ITEMS); assertFalse(MeshUi127.Dev.meshRelayUi)
        assertFalse(MeshUi127.relayUiVisible(debug = false)); MeshUi127.Dev.meshRelayUi = true; assertFalse(MeshUi127.relayUiVisible(debug = false)); MeshUi127.Dev.meshRelayUi = false
        assertFalse(Remote127.Settings().locationOptIn.isNotEmpty()) }
    @Test fun rowTextAndWords() { assertEquals("Direct · Wi-Fi", MeshUi127.rowText(MeshUi127.Transport.WIFI))
        assertTrue(MeshUi127.SECTIONS.none { Regex("(?i)\\b(safe|demo)\\b").containsMatchIn(it.helper + it.title) }) }
}
