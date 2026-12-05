package com.skiiwa.bugout.mesh

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

class RelayConnectorTest {
    private val rnd = SecureRandom()
    private fun ed() = Ed25519PrivateKeyParameters(rnd)
    private val relays = listOf(RelayEndpoint("MiniME", "10.67.0.1", 51821, "00", true), RelayEndpoint("Second", "10.68.0.1", 51821, "00", false))
    private val peer = PeerCandidates(localRadio = false, v6 = listOf("2600:1700::5", "fd00::9"), v4 = listOf("192.168.1.4", "203.0.113.7"))

    @Test fun remoteReachOffByDefaultMeansLocalOnly() {
        assertFalse(ReachSettings().remoteReach)
        assertEquals(emptyList<Attempt>(), ConnectionTiers.plan(ReachSettings(), peer, relays, false))
        assertEquals(LinkStatus.Off, ConnectionTiers.connect(ReachSettings(), peer, relays, false) { true })
    }

    @Test fun orderIsRadioThenV6ThenV4ThenRelayAndPrivateFiltered() {
        val p = ConnectionTiers.plan(ReachSettings(remoteReach = true), peer.copy(localRadio = true), relays, false)
        assertEquals(listOf(Tier.LOCAL_RADIO, Tier.DIRECT_V6, Tier.DIRECT_V4, Tier.RELAY_PRIMARY), p.map { it.tier })
        assertEquals(listOf("radio", "2600:1700::5", "203.0.113.7", "10.67.0.1:51821"), p.map { it.target })
        val same = ConnectionTiers.plan(ReachSettings(remoteReach = true), peer.copy(sameNetwork = true), relays, false)
        assertTrue(same.any { it.target == "192.168.1.4" } && same.any { it.target == "fd00::9" })
    }

    @Test fun labelIsTruthfulAboutActualPath() {
        val s = ReachSettings(remoteReach = true)
        assertEquals("Direct", ConnectionTiers.connect(s, peer, relays, false) { it.tier == Tier.DIRECT_V4 }.label)
        assertEquals("Relayed", ConnectionTiers.connect(s, peer, relays, false) { it.tier == Tier.RELAY_PRIMARY }.label)
        assertEquals("Relayed", ConnectionTiers.connect(s.copy(alwaysRelay = true), peer, relays, false) { true }.label)
    }

    @Test fun noRelayMeansUnavailableNoWeakerFallback() {
        val none = relays.map { it.copy(available = false) }
        val s = ReachSettings(remoteReach = true)
        assertEquals("Remote relay unavailable", ConnectionTiers.connect(s, peer, none, false) { false }.label)
        assertEquals("Remote relay off", ConnectionTiers.connect(s, peer, relays, true) { false }.label)
        assertTrue(ConnectionTiers.plan(s, peer, relays, true).none { it.tier == Tier.RELAY_PRIMARY })
    }

    @Test fun cgnatAndUlaArePrivate() {
        listOf("100.64.1.1", "10.1.1.1", "fe80::1", "fd12::1", "127.0.0.1").forEach { assertTrue(it, ConnectionTiers.isPrivate(it)) }
        listOf("2600:1700::5", "203.0.113.7").forEach { assertFalse(it, ConnectionTiers.isPrivate(it)) }
    }

    @Test fun sealOpensGoVector() {
        // produced by relay/relay SealX25519 (throwaway test key)
        val priv = X25519PrivateKeyParameters("a47066c3a09848131169057ed031354d69f9ca1a0d758ef6a246f41b666fe706".unhex(), 0)
        val sealed = "a3fc77b23f528b2ae7259e220cb7f6e7805599993fd6ff1affaf5b9581b5c66f057d347d6b138fcd497dea750d8ca75878f7b04af72bd407ce69f3220d80bc44513fde45e2349e1dfe58046e9d9b911f1e90c3a7ec99012d518eb48574600c274ec9478411a4fd93dfd560f6".unhex()
        val pt = RelaySeal.open(priv, sealed, byteArrayOf(8))
        assertEquals("""{"type":8,"code":"key_revoked","count":1,"ts":5}""", pt?.let { String(it) })
        assertNull(RelaySeal.open(priv, sealed, byteArrayOf(7)))
    }

    @Test fun alertSecurityVerifiesAndRejectsForgery() {
        val relay = ed(); val x = X25519PrivateKeyParameters(rnd); val mb = "ab".repeat(16)
        val sealed = RelaySeal.seal(x.generatePublicKey().encoded, """{"type":8,"code":"flood","count":3,"ts":9}""".toByteArray(), byteArrayOf(8))
        val sig = Ed.sign(relay, "btk-alert-v1$mb".toByteArray() + sealed)
        val a = RelayAlert.open(sig + sealed, relay.generatePublicKey().encoded, mb, x)
        assertEquals("flood", a?.code); assertEquals(8, MsgType.ALERT_SECURITY); assertEquals(1, PRIO[MsgType.ALERT_SECURITY])
        assertNull(RelayAlert.open(sig + sealed, ed().generatePublicKey().encoded, mb, x))
    }

    @Test fun handshakeAgreesAndBlocksMitmAndWrongToken() {
        val a = ed(); val b = ed(); val tok = PeerHandshake.newToken()
        val i = PeerHandshake.Initiator(a, b.generatePublicKey().encoded, tok)
        val r = PeerHandshake.Responder(b, a.generatePublicKey().encoded, tok)
        val (m3, si) = i.onM2(r.onM1(i.m1())!!)!!
        val sr = r.onM3(m3)!!
        assertEquals("hi", String(sr.open(si.seal("hi".toByteArray()))!!))
        val f = si.seal("x".toByteArray()); assertNotNull(sr.open(f)); assertNull("replay", sr.open(f))
        // wrong token => silent drop
        assertNull(PeerHandshake.Responder(b, a.generatePublicKey().encoded, PeerHandshake.newToken()).onM1(i.m1()))
        // MITM (relay) answers with its own key => initiator rejects
        val evil = PeerHandshake.Responder(ed(), a.generatePublicKey().encoded, tok)
        assertNull(PeerHandshake.Initiator(a, b.generatePublicKey().encoded, tok).let { it.onM2(evil.onM1(it.m1())!!) })
    }

    @Test fun relayOffFlagMustBeSigned() {
        val k = ed(); val ts = 42L
        val msg = "btk-relay-off-v1".toByteArray() + byteArrayOf(1) + java.nio.ByteBuffer.allocate(8).putLong(ts).array()
        val sig = java.util.Base64.getEncoder().encodeToString(Ed.sign(k, msg))
        val flag = """{"off":true,"ts":42,"sig":"$sig"}"""
        assertEquals(true, ConnectionTiers.relayOff(flag, k.generatePublicKey().encoded))
        assertNull(ConnectionTiers.relayOff(flag.replace("true", "false"), k.generatePublicKey().encoded))
    }

    @Test fun miniJsonParsesRelayResponses() {
        val m = MiniJson.obj("""{"ok":true,"blobs":[{"id":"a1","to":"x","enc":1,"data":"aGk=","exp":5}]}""")
        @Suppress("UNCHECKED_CAST") assertEquals("a1", ((m["blobs"] as List<Map<String, Any?>>)[0])["id"])
    }
}
