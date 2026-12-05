package com.skiiwa.bugout.mesh

import com.skiiwa.bugout.mesh.MsgType.ALERT_CROWD
import com.skiiwa.bugout.mesh.MsgType.ALERT_OFFICIAL_RELAY
import com.skiiwa.bugout.mesh.MsgType.CHECKIN_OK
import com.skiiwa.bugout.mesh.MsgType.MAP_DELTA
import com.skiiwa.bugout.mesh.MsgType.REPORT
import com.skiiwa.bugout.mesh.MsgType.SOS
import org.junit.Assert.*
import org.junit.Test

/** Port of Helios's tools/radio_mesh/test_mesh.py (46 tests, e39a130). Fake adapters + in-memory loopback net only. */
internal val BIGBLE = CONFIG.copy(payloadBleMaxMessageBytes = 1_000_000)   // chunked BLE (CONFLICT-2 test setting)
internal fun net(n: Int, radios: List<String> = CHAIN, cfg: MeshConfig = CONFIG): Pair<Net, List<Node>> {
    val N = Net(); val nodes = (0 until n).map { Node(('A' + it).toString(), N, cfg) }
    for (i in 0 until n - 1) N.link(nodes[i], nodes[i + 1], radios)
    return N to nodes
}
internal fun env(node: Node, t: Int = REPORT, payload: ByteArray = "water out".toByteArray(), maxHops: Int? = null) =
    make(node.key, t, payload, "c:32.7,-97.1|b:0", node.net!!.now, cfg = node.cfg, maxHops = maxHops)
internal fun ids(n: Node) = n.delivered.map { it.id.hex() }
internal fun Node.fake(r: String) = adapters.getValue(r) as FakeAdapter
internal fun rand(n: Int) = ByteArray(n).also { java.util.Random().nextBytes(it) }
internal fun Node.reasons() = dropped.map { it.second }

class MeshEnvelopeTest {
    private val na = net(1); private val N = na.first; private val a = na.second[0]
    @Test fun roundtrip() { assertNull(verify(env(a), N.now)); val e = env(a); assertNull(verify(decode(encode(e)), N.now)) }
    @Test fun fieldTamper() {
        listOf<(Envelope) -> Unit>({ it.payload = "x".toByteArray() }, { it.cell = "c:0,0" }, { it.tier = "GUARD" }, { it.expires = 1 }).forEach { f ->
            val e = env(a); f(e); assertTrue(verify(e, N.now) in setOf("bad_signature", "id_mismatch")) } }
    @Test fun hopsRaiseRejected_RT1() { val e = env(a); e.hopsLeft = e.maxHops + 1; assertEquals("hops_out_of_bounds", verify(e, N.now)) }
    @Test fun signedMaxHopsTamper() { val e = env(a); e.maxHops = 3; assertEquals("bad_signature", verify(e, N.now)) }
    @Test fun maxHopsAboveClass() = assertEquals("max_hops_above_class", verify(env(a, maxHops = 9), N.now))
    @Test fun sosPrioOnReportRejected_RT2() { val e = env(a); e.prio = 0; assertEquals("prio_mismatch", verify(e, N.now)) }
    @Test fun expiredFutureVersion() {
        val e = env(a); assertEquals("expired", verify(e, e.expires)); assertNull(verify(e, e.expires - 1))
        assertEquals("future", verify(make(a.key, REPORT, "x".toByteArray(), "c", N.now + 15 * 60 + 1), N.now))
        assertNull(verify(make(a.key, REPORT, "x".toByteArray(), "c", N.now + 15 * 60), N.now))
        val e2 = env(a); e2.v = 2; assertEquals("version", verify(e2, N.now)) }
    @Test fun idMustMatchContent_RT6() {
        val e = env(a); val other = env(a, payload = "other".toByteArray()); e.id = other.id; e.sig = a.key.sign(signedBytes(e))
        assertEquals("id_mismatch", verify(e, N.now)) }
}

class MeshRelayTest {
    @Test fun twoDeviceDirect() { val (N, ns) = net(2); ns[0].send(env(ns[0])); N.run(ns); assertEquals(1, ns[1].delivered.size) }
    @Test fun threeHopLine() { val (N, ns) = net(3); val e = env(ns[0]); ns[0].send(e); N.run(ns)
        assertEquals(listOf(e.id.hex()), ids(ns[2])); assertEquals(e.maxHops - 1, ns[2].delivered[0].hopsLeft) }
    @Test fun dedupBackFlow() { val (N, ns) = net(3); val e = env(ns[0]); ns[0].send(e); N.run(ns)
        assertEquals(1, ids(ns[1]).count { it == e.id.hex() }); assertTrue("duplicate" in ns[1].reasons()) }
    @Test fun ttlEdges() { for (mh in 0..3) { val (N, ns) = net(6); val e = env(ns[0], maxHops = mh); ns[0].send(e); N.run(ns)
        assertEquals("mh=$mh", 1 + mh, ns.drop(1).count { e.id.hex() in ids(it) }) } }
    @Test fun timeTtlExpiryInTransit() { val (N, ns) = net(2); val e = env(ns[0]); N.now = e.expires; ns[0].send(e); N.run(ns); assertTrue(ns[1].delivered.isEmpty()) }
    @Test fun replayAfterRestart() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]; val e = env(a); a.send(e); N.run(ns)
        b.seen = Seen.load(b.seen.dump()); a.send(e); N.run(ns); assertEquals(1, b.delivered.size) }
    @Test fun replayAcrossCellsKeepsSignedCell_RT5() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]; val e = env(a); val e2 = e.copy().also { it.cell = "c:40.0,-75.0|b:0" }
        b.onEnvelope(e2, N.now); assertTrue(b.delivered.isEmpty()); b.onEnvelope(e, N.now); assertEquals(e.cell, b.delivered[0].cell) }
    @Test fun seenEvictionFloorBlocksReplay_RT4() {
        val cfg = CONFIG.copy(seenMax = 50); val N = Net(); val b = Node("B", N, cfg); val a = Node("A", N, cfg)
        val old = env(a); b.onEnvelope(old, N.now)
        for (i in 0 until 60) { N.now += 1; b.onEnvelope(make(Key(), REPORT, byteArrayOf(i.toByte()), "c", N.now), N.now) }
        assertFalse(b.seen.contains(old.id)); b.onEnvelope(old, N.now)
        assertEquals(1, b.delivered.count { it.id.contentEquals(old.id) }); assertTrue("replay_floor" in b.reasons()) }
    @Test fun priorityOrder() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]; CHAIN.forEach { b.fake(it).up = false }
        for (t in listOf(MAP_DELTA, REPORT, CHECKIN_OK, SOS, ALERT_OFFICIAL_RELAY)) a.onEnvelope(env(a, t), N.now)
        val order = (0 until 5).map { a.queue.poll()!!.e.type }
        assertEquals(SOS, order[0]); assertEquals(ALERT_OFFICIAL_RELAY, order[1]); assertEquals(MAP_DELTA, order.last()) }
    @Test fun floodRateCapSosSurvives() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]; val flood = Key()
        for (i in 0 until 1000) b.onEnvelope(make(flood, REPORT, byteArrayOf((i shr 8).toByte(), i.toByte()), "c$i", N.now), N.now)
        assertEquals(6, b.delivered.size); b.onEnvelope(env(a, SOS), N.now); assertEquals(SOS, b.delivered.last().type) }
    @Test fun sosAbuseRatePerKey_RT3() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]
        for (i in 0 until 10) b.onEnvelope(make(a.key, SOS, byteArrayOf(i.toByte()), "c", N.now), N.now)
        assertEquals(3, b.delivered.count { it.type == SOS }) }
    @Test fun sosRotatingKeysCappedPerLink_RT3() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]
        for (i in 0 until 50) b.onEnvelope(make(Key(), SOS, byteArrayOf(i.toByte()), "c", N.now), N.now, link = "L1")
        assertEquals(10, b.delivered.size)
        b.known += a.key.pub.hex(); b.onEnvelope(env(a, SOS), N.now, link = "L1"); assertArrayEquals(a.key.pub, b.delivered.last().senderPub) }
    @Test fun batteryBudgetExemptsLifeThreat() {
        val cfg = CONFIG.copy(budgetRelaysPerMin = mapOf("normal" to 2, "saver" to 2, "griddown" to 2)); val N = Net(); val b = Node("B", N, cfg)
        for (i in 0 until 5) b.onEnvelope(make(Key(), REPORT, byteArrayOf(i.toByte()), "c", N.now), N.now)
        b.onEnvelope(make(Key(), SOS, "s".toByteArray(), "c", N.now), N.now)
        assertEquals(3, b.queue.size); assertEquals(SOS, b.queue.poll()!!.e.type) }
    @Test fun deliveryEstimateMath() { val (p, lat) = deliveryEstimate(3, "BLE"); assertEquals(Math.pow(0.9 * 0.65, 3.0), p, 1e-9); assertEquals(6.0, lat, 0.0)
        assertTrue(deliveryEstimate(3, prio = 0).first > p); assertTrue(deliveryEstimate(3, paths = 3).first > p) }
    @Test fun warnNotClamp() { val cfg = CONFIG.copy(seenMax = 100); assertTrue("seen.max_low_for_storms" in warnings(cfg)); assertEquals(100, cfg.seenMax) }
}

class MeshProtocolTest {
    private fun big(a: Node) = env(a, MAP_DELTA, payload = rand(3000))
    @Test fun chunksFitMtu() { val (N, ns) = net(2, listOf("BLE"), BIGBLE); val e = env(ns[0], payload = rand(1500)); ns[0].send(e); N.run(ns)
        assertEquals(listOf(e.id.hex()), ids(ns[1])); assertTrue(ns[0].fake("BLE").sent > 3) }
    @Test fun handoffBleToWifiMidMessage() { val (N, ns) = net(2, listOf("BLE", "WIFI"), BIGBLE); val a = ns[0]; val b = ns[1]; val e = env(a, payload = rand(2500))
        a.send(e, failAfter = "BLE" to 2); N.run(ns)
        assertEquals(listOf(e.id.hex()), ids(b)); assertEquals(2, a.fake("BLE").sent); assertTrue(a.fake("WIFI").sent > 0)
        assertNull(verify(b.delivered[0], N.now)) }
    @Test fun sameMessageTwoRadiosDeliveredOnce() { val (N, ns) = net(2, listOf("BLE", "WIFI")); val a = ns[0]; val b = ns[1]; val e = env(a, SOS, payload = rand(800)); a.send(e); N.run(ns)
        assertTrue(a.fake("BLE").sent > 0); assertTrue(a.fake("WIFI").sent > 0); assertEquals(1, ids(b).count { it == e.id.hex() }) }
    @Test fun tamperedChunkDropsWholeMessage() { val (N, ns) = net(2, listOf("BLE"), BIGBLE); val a = ns[0]; val b = ns[1]; val e = env(a, payload = ByteArray(1200) { 'A'.code.toByte() })
        val pat = "414141".toByteArray(); val rep = "424242".toByteArray()
        N.deliverHook = { _, _, f -> val i = indexOf(f, pat); if (i >= 0) f.copyOf().also { System.arraycopy(rep, 0, it, i, rep.size) } else f }
        a.send(e); N.run(ns)
        assertTrue(b.delivered.isEmpty()); assertTrue(setOf("bad_signature", "id_mismatch").any { it in b.reasons() }) }
    @Test fun partialReassemblyTimesOut() { val (N, ns) = net(2, listOf("BLE")); val b = ns[1]; val e = env(ns[0], payload = rand(1500))
        val fr = frames(e, 512); b.onFrame("BLE", fr[0].bytes, N.now)
        b.expirePartials(N.now + 120); assertEquals(1, b.partialCount)
        b.expirePartials(N.now + 121); assertEquals(0, b.partialCount); assertTrue("reassembly_timeout" in b.reasons())
        fr.drop(1).forEach { b.onFrame("BLE", it.bytes, N.now + 122) }; assertTrue(b.delivered.isEmpty()) }
    @Test fun noUserChoiceChain() { val (_, ns) = net(2, listOf("WIFI", "CELL")); val a = ns[0]; val e = env(a); assertEquals(listOf("WIFI"), a.pick(e, 100))
        a.fake("WIFI").up = false; assertEquals(listOf("CELL"), a.pick(e, 100)); assertEquals(listOf("CELL"), a.pick(env(a, SOS), 100))
        a.fake("WIFI").up = true; assertEquals(listOf("WIFI", "CELL"), a.pick(env(a, SOS), 100)) }
    @Test fun bulkSkipsBle() { val (_, ns) = net(2); val a = ns[0]; assertEquals(listOf("WIFI"), a.pick(big(a), 513)); assertEquals(listOf("BLE"), a.pick(env(a), 512)) }
    @Test fun noRadioQueues() { val (_, ns) = net(2, emptyList()); ns[0].send(env(ns[0])); assertEquals(1, ns[0].queue.size) }
}
internal fun indexOf(h: ByteArray, n: ByteArray): Int { outer@ for (i in 0..h.size - n.size) { for (j in n.indices) if (h[i + j] != n[j]) continue@outer; return i }; return -1 }

class MeshAlignmentTest {
    @Test fun adapterInterfaceNames() { val names = RadioAdapter::class.java.methods.map { it.name }.toSet()
        for (m in listOf("isAvailable", "peersVisible", "getCost", "getMaxPayload", "send", "onReceive")) assertTrue(m, m in names)
        val (_, ns) = net(1); ns[0].adapters.values.forEach { assertTrue(it is RadioAdapter) } }
    @Test fun fastChainWithinTarget() {
        assertEquals("BLE" to 20, chainTime(mapOf("BLE" to true))); assertEquals("WIFI" to 60, chainTime(mapOf("WIFI" to true)))
        assertEquals("CELL" to 75, chainTime(mapOf("CELL" to true))); assertEquals("WIFI_STORE_FORWARD" to 75, chainTime(emptyMap()))
        assertTrue(chainTime(emptyMap()).second <= CONFIG.selTargetSec); assertFalse("sel.chain_over_target" in warnings())
        assertTrue("sel.chain_over_target" in warnings(CONFIG.copy(selWindowSec = mapOf("BLE" to 60, "WIFI" to 60, "CELL" to 60)))) }
    @Test fun rechecksNonblockingAndBackoff() { val z = mapOf("BLE" to 0L, "WIFI" to 0L, "CELL" to 0L)
        assertEquals(listOf("BLE", "CELL"), rechecksDue(z, 180).sorted()); assertEquals(emptyList<String>(), rechecksDue(z, 180, 10, false))
        assertEquals("BLE", rechecksDue(mapOf("BLE" to 0L), 360, 10, false)[0]) }
    @Test fun cheapestCapable() { val (_, ns) = net(2, listOf("WIFI", "CELL")); val a = ns[0]; assertEquals(listOf("WIFI"), a.pick(env(a), 100))
        a.fake("WIFI").cost = 9.0; assertEquals(listOf("CELL"), a.pick(env(a), 100))
        a.fake("WIFI").cost = 5.0; assertEquals(listOf("WIFI"), a.pick(env(a), 100)) }       // tie -> tieOrder
    @Test fun climbBackToCheaper() { val (_, ns) = net(2); val a = ns[0]; a.fake("BLE").up = false; assertEquals(listOf("WIFI"), a.pick(env(a), 100))
        a.fake("BLE").up = true; assertEquals(listOf("BLE"), a.pick(env(a), 100)) }
    @Test fun parallelUplinkWithPeerRadio() { val (N, ns) = net(2, listOf("BLE")); val a = ns[0]; val b = ns[1]; val e = env(a); b.onEnvelope(e, N.now)
        assertEquals(0, b.uplink(false)); b.uplink(true); assertTrue(b.uplinked.any { it === e }); assertEquals(listOf("BLE"), b.pick(env(b), 100)) }
    @Test fun unknownSosGridDownX3() { val (N, ns) = net(2); val b = ns[1]; b.gridDown = true
        for (i in 0 until 50) b.onEnvelope(make(Key(), SOS, byteArrayOf(i.toByte()), "c", N.now), N.now, link = "L1"); assertEquals(30, b.delivered.size) }
    @Test fun collapseKeeps3PerWindow() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]
        for (i in 0 until 5) b.onEnvelope(make(a.key, ALERT_CROWD, byteArrayOf(i.toByte()), "c1", N.now), N.now)
        assertEquals(3, b.delivered.size); assertEquals(2, b.reasons().count { it == "collapsed" })
        b.onEnvelope(make(a.key, ALERT_CROWD, "z".toByteArray(), "c2", N.now), N.now); assertEquals(4, b.delivered.size)
        N.now += 600; b.onEnvelope(make(a.key, ALERT_CROWD, "y".toByteArray(), "c1", N.now), N.now); assertEquals(5, b.delivered.size) }
    @Test fun collapseNeverAppliesToSos() { val (N, ns) = net(2); val a = ns[0]; val b = ns[1]
        for (i in 0 until 3) b.onEnvelope(make(a.key, SOS, byteArrayOf(i.toByte()), "c1", N.now), N.now); assertEquals(3, b.delivered.size) }
    @Test fun sosStoreShareWarnsNeverEvictsSos() { val N = Net(); val b = Node("B", N); b.storeMax = 8
        for (i in 0 until 3) b.enqueue(make(Key(), SOS, byteArrayOf(i.toByte()), "c", N.now))
        assertTrue("sos_store_share_exceeded" in b.warn)
        for (i in 0 until 10) b.enqueue(make(Key(), REPORT, byteArrayOf(i.toByte()), "c", N.now))
        assertEquals(8, b.queue.size); assertEquals(3, b.queue.count { it.e.type == SOS }) }
}

/** Test-only copy of tools/storm_speed alert_decision (D51 + Chris 9:07) so the parity checks match Helios's file exactly. */
internal fun alertDecision(severity: Int, trust: Double, official: Boolean, officialsUp: Boolean = true, gridDown: Boolean = false,
                           highThreat: Boolean = false, inCone: Boolean = false, closingMph: Double = 0.0, trackKnown: Boolean = true, distMi: Double? = null): String {
    val score = severity * trust.coerceIn(0.0, 1.0)
    if (severity < 2) return "none"
    if (severity < 3) return "map_possible"
    if (official) return "push"
    if (officialsUp && !gridDown) {
        if (highThreat && severity >= 4) { if (trackKnown && inCone && closingMph > 0) return "push"
            if (!trackKnown && distMi != null && distMi <= 2.0) return "push" }
        return "support" }
    if (trust >= 0.8 && severity >= 4) return "push"
    return if (score >= 3.0) "push" else "support"
}

class MeshAlertParityTest {
    private val a = net(1).second[0]
    private fun src(t: Int, f: (Envelope) -> Unit = {}) = treeSource(env(a, t).also(f))
    @Test fun crowdMeshNeverPushesAloneOfficialsUp() { val s = src(ALERT_CROWD); assertFalse(s.official); assertEquals("support", alertDecision(5, 1.0, s.official, officialsUp = true)) }
    @Test fun gridDownCrowdCanPush() = assertEquals("push", alertDecision(5, 0.9, src(ALERT_CROWD).official, officialsUp = false))
    @Test fun highThreatException() = assertEquals("push", alertDecision(4, 0.0, false, officialsUp = true, highThreat = true, inCone = true, closingMph = 20.0))
    @Test fun officialRelayNeedsFeedVerification_RT7() { assertFalse(src(ALERT_OFFICIAL_RELAY).official); assertTrue(src(ALERT_OFFICIAL_RELAY) { it.feedVerified = true }.official) }
    @Test fun guardTierCrowdIsStillCrowd() = assertFalse(src(ALERT_CROWD) { it.tier = "GUARD" }.official)
}
