package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import com.skiiwa.bugout.mesh.BondUi

class Presence127Test {
    private val now = 10_000_000_000L
    private fun node(id: String, heard: Boolean, last: Long, type: DevType = DevType.PHONE, bond: BondUi? = BondUi.PAIRED) =
        MeshNode(PeerId(id), id, NodeKind.PEER, reachableNow = heard, lastSeenMs = last, bestRssiDbm = null, capabilities = emptySet(), address = id, bond = bond, radio = NodeRadio.CLASSIC, type = type)
    private fun g(vararg n: MeshNode) = MeshGraphSample(now, PeerId("self"), n.toList(), n.filter { it.reachableNow }.map { MeshLink(PeerId("self"), it.id, it.radio, null, null, null, LinkHealth.entries.first()) }, emptyMap())

    @Test fun bondedNeverHeardIsOfflineAndLeavesScene() {
        val home = node("ecoflow", false, 0L, DevType.POWER); val moto = node("moto", true, now, DevType.BUGOUT)
        assertEquals(Presence.OFFLINE, Presence127.of(home, now))
        val s = Presence127.split(g(home, moto), now)
        assertEquals(listOf("moto"), s.scene.nodes.map { it.id.hex }); assertEquals(listOf("ecoflow"), s.tray.map { it.id.hex })
        assertTrue(s.scene.links.none { it.b.hex == "ecoflow" })
    }
    @Test fun transitions() {
        assertEquals(Presence.ONLINE_LOCAL, Presence127.of(node("a", true, now), now))
        assertEquals(Presence.RECENT, Presence127.of(node("a", false, now - 12 * 60_000L), now))
        assertEquals(Presence.OFFLINE, Presence127.of(node("a", false, now - 61 * 60_000L), now))
    }
    @Test fun mp1LocalVsRemoteByWordsAndShape_mp3RemoteHidden() {
        val n = node("m", false, now - 10 * 60_000L, DevType.BUGOUT)
        // MP-3: relay not shipped, so a heartbeat never produces a remote state
        assertFalse(Presence127.RELAY_SHIPPED); assertNotEquals(Presence.ONLINE_REMOTE, Presence127.of(n, now, now - 1000))
        assertTrue(Presence127.stateText(node("m", true, now), Presence.ONLINE_LOCAL, now).startsWith("nearby"))
        assertTrue(Presence127.stateText(n, Presence.ONLINE_REMOTE, now, now - 120_000).startsWith("via cell"))
        assertNotEquals(Presence127.marker(Presence.ONLINE_LOCAL), Presence127.marker(Presence.ONLINE_REMOTE))
    }
    @Test fun mp2OfflineHasHollowOrTrayPlusLastSeen() {
        assertEquals(Presence127.Marker.HOLLOW, Presence127.marker(Presence.RECENT)); assertEquals(Presence127.Marker.TRAY, Presence127.marker(Presence.OFFLINE))
        assertTrue(Presence127.stateText(node("a", false, now - 12 * 60_000L), Presence.RECENT, now).startsWith("last seen"))
        assertTrue(Presence127.stateText(node("a", false, now - 2 * 3_600_000L), Presence.OFFLINE, now).startsWith("last seen"))
        assertEquals("not heard yet", Presence127.stateText(node("a", false, 0L), Presence.OFFLINE, now))
    }
    @Test fun bugoutFilterOnlyShowsInstalls() {
        assertTrue(Presence127.bugoutOnly(setOf(RadioType.BUGOUT_PEER))); assertFalse(Presence127.bugoutOnly(setOf(RadioType.BUGOUT_PEER, RadioType.PHONE)))
        val s = Presence127.split(g(node("razr", true, now, DevType.PHONE), node("moto", true, now, DevType.BUGOUT), node("old", false, 0L, DevType.BUGOUT)), now, bugoutOnly = true)
        assertEquals(listOf("moto"), s.scene.nodes.map { it.id.hex }); assertEquals(listOf("old"), s.tray.map { it.id.hex })
    }
}
