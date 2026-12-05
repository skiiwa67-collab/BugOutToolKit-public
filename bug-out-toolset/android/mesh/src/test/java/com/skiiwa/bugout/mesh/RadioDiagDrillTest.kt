package com.skiiwa.bugout.mesh

import com.skiiwa.bugout.mesh.MsgType.REPORT
import com.skiiwa.bugout.mesh.MsgType.SOS
import org.junit.Assert.*
import org.junit.Test

/* tinkabot radio diagnostics drills for 0.6.33 (MESH-PLAN §12 / SPEC §3g, Da Vinci diag SPEC §5).
 * Fakes only (FakeAdapter + in-memory Net); no real radios. Drills that need code not yet in the tree are
 * marked "awaiting-Ada" until 0.6.35; all 8 markers are now cleared, each with its fix. Helios reviews. */

private fun bleOnly(name: String, N: Net) = Node(name, N, adapterFactory = { listOf(FakeAdapter(it, "BLE", 512, 1.0)) })

/** RD1: adapter availability + permission state. Only BLE is implemented; the rest must be honestly unavailable. */
class RadioDiagAdapterDrill {
    @Test fun rd1a_onlyBleImplemented() {
        assertEquals(setOf("NEARBY", "BLE", "WIFI", "WIFI_DIRECT", "LORA"), AdapterKind.entries.map { it.wire }.toSet())
        AdapterKind.entries.forEach { assertEquals("${it.name} implemented flag", it == AdapterKind.BLE, it.implemented) } }
    @Test fun rd1b_unsupportedIsUnavailableWithNoCoverage() {
        val s = RadioStats(TransportId.NEARBY)
        for (perm in PermState.entries) for (peers in listOf(0, 3)) {
            assertEquals(RadioState.UNAVAILABLE, Diag.state(false, true, perm, peers, 1, s, 0)) }
        assertEquals(0, Diag.pulseCount(0f, RadioState.UNAVAILABLE))
        assertNull(s.lastPeerSeenMs); assertNull(s.bestRssiDbm); assertEquals(0L, s.sentCount); assertTrue(s.dropped.isEmpty()) }
    @Test fun rd1c_permissionDeniedIsOffNotScanning() {
        val s = RadioStats(TransportId.BLE).apply { permission = PermState.DENIED; missingPermission = "BLUETOOTH_SCAN" }
        assertEquals(RadioState.OFF, Diag.state(true, true, s.permission, 2, 0, s, 0))
        assertEquals(RadioState.OFF, Diag.state(true, false, PermState.GRANTED, 2, 0, s, 0)) }
    @Test fun rd1d_bleOnlyNodeNeverRoutesOverOtherRadios() {
        val N = Net(); val a = bleOnly("A", N); val b = bleOnly("B", N)
        (a.adapters.getValue("BLE") as FakeAdapter).links += b; (b.adapters.getValue("BLE") as FakeAdapter).links += a
        assertEquals(listOf("BLE"), a.pick(make(a.key, SOS, byteArrayOf(1), "c", N.now), 10))
        a.send(make(a.key, SOS, byteArrayOf(1), "c", N.now)); N.run(listOf(a, b))
        assertEquals(setOf("BLE"), a.stats.keys + b.stats.keys) }
    @Test fun rd1e_stubAdaptersReportUnavailable() {
        val stubs = listOf(NearbyAdapter(), WifiAwareAdapter(), WifiDirectAdapter(), LoraAdapter())
        assertEquals(listOf("NEARBY", "WIFI", "WIFI_DIRECT", "LORA"), stubs.map { it.name })
        stubs.forEach { a -> assertFalse(a.name, a.isAvailable()); assertTrue(a.name, a.peersVisible().isEmpty()); assertFalse(a.name, a.send(byteArrayOf(1), "B"))
            assertTrue(a.name, ((a as? UnavailableAdapter)?.reason ?: (a as LoraAdapter).reason).isNotBlank()) }
        val N = Net(); val a = Node("A", N, adapterFactory = { listOf(FakeAdapter(it, "BLE", 512, 1.0)) + stubs })
        assertEquals(emptyList<String>(), a.pick(make(a.key, SOS, byteArrayOf(1), "c", N.now), 10)) }
    @Test fun rd1f_wifiDirectHasOwnLane() { val n = Node("X", null)
        assertEquals(TransportId.WIFI_DIRECT, n.statsFor("WIFI_DIRECT").id); assertEquals(TransportId.WIFI_AWARE, n.statsFor("WIFI").id) }
}

/** RD2: peer count + last-seen. */
class RadioDiagPeerDrill {
    @Test fun rd2a_peerCountTracksLinks() {
        val (_, ns) = net(3); val (a, b, c) = ns
        assertEquals(2, b.adapters.getValue("BLE").peersVisible().size); assertEquals(1, a.adapters.getValue("BLE").peersVisible().size)
        c.fake("BLE").up = false; assertEquals(listOf("A"), b.adapters.getValue("BLE").peersVisible())
        b.fake("BLE").up = false; assertEquals(0, b.adapters.getValue("BLE").peersVisible().size) }
    @Test fun rd2b_lastSeenNeverInventedByCore() {
        val (N, ns) = net(2); ns[0].send(env(ns[0], SOS)); N.run(ns)
        ns.forEach { n -> n.stats.values.forEach { assertNull("${n.name}/${it.id} lastPeerSeenMs", it.lastPeerSeenMs) } } }
    @Test fun rd2c_lastSeenUpdatesOnRx() {
        val (N, ns) = net(2, listOf("BLE")); val (a, b) = ns; b.fake("BLE").reportsLastSeen = true
        assertNull(b.stats["BLE"]?.lastPeerSeenMs)
        a.send(env(a, SOS)); N.run(ns); assertEquals(N.now * 1000, b.statsFor("BLE").lastPeerSeenMs)
        N.now += 90; a.send(env(a, SOS, byteArrayOf(9))); N.run(ns); assertEquals(N.now * 1000, b.statsFor("BLE").lastPeerSeenMs)
        assertNull("sender only heard nothing back", a.stats["BLE"]?.lastPeerSeenMs) }
}

/** RD3: queue depth by priority, SOS first. */
class RadioDiagQueueDrill {
    @Test fun rd3a_sosDrainsFirst() {
        val N = Net(); val a = Node("A", N)                       // no links: everything queues
        listOf(REPORT, MsgType.ALERT_CROWD, SOS, REPORT, SOS).forEach { a.send(make(a.key, it, byteArrayOf(1), "c", N.now)) }
        assertEquals(mapOf(PrioGroup.SOS to 2, PrioGroup.ALERT to 1, PrioGroup.NORMAL to 2), Diag.queueByPriority(a))
        assertEquals(listOf(SOS, SOS, MsgType.ALERT_CROWD), (1..3).map { a.queue.poll()!!.e.type }) }
    @Test fun rd3b_evictionNeverTakesSos() {
        val N = Net(); val a = Node("A", N); a.storeMax = 3
        a.enqueue(make(a.key, SOS, byteArrayOf(1), "c", N.now)); repeat(5) { a.enqueue(make(a.key, REPORT, byteArrayOf(it.toByte()), "c", N.now)) }
        assertEquals(1, Diag.queueByPriority(a)[PrioGroup.SOS]); assertEquals(3, a.queue.size) }
    @Test fun rd3c_noNodeIsZeroNotFake() { assertEquals(mapOf(PrioGroup.SOS to 0, PrioGroup.ALERT to 0, PrioGroup.NORMAL to 0), Diag.queueByPriority(null)) }
}

/** RD4: sent / relayed / dropped with reason. */
class RadioDiagCountsDrill {
    @Test fun rd4a_sentAndRelayed() {
        val (N, ns) = net(3); val (a, b, c) = ns; a.send(env(a, SOS)); N.run(ns)
        assertTrue(a.stats.values.sumOf { it.sentCount } > 0); assertEquals(0L, a.stats.values.sumOf { it.relayedCount })
        assertTrue(b.stats.values.sumOf { it.relayedCount } > 0); assertEquals(1, c.delivered.size) }
    @Test fun rd4b_duplicateReason() {
        val (N, ns) = net(2); ns[0].send(env(ns[0], SOS)); N.run(ns)       // SOS rides all 3 radios -> 2 dups at B
        assertTrue((ns[1].stats.values.sumOf { it.dropped[DropReason.DUP] ?: 0 }) >= 2) }
    @Test fun rd4c_ttlReason() {
        val (N, ns) = net(2); val e = env(ns[0]); ns[0].send(e); N.now = e.expires + 60; N.run(ns)
        assertTrue(ns[1].stats.values.sumOf { it.dropped[DropReason.TTL] ?: 0 } >= 1); assertTrue(ns[1].delivered.isEmpty()) }
    @Test fun rd4d_rateLimitReason() {
        val (N, ns) = net(2); repeat(CONFIG.rateSosPer10Min + 2) { ns[0].send(env(ns[0], SOS, byteArrayOf(it.toByte()))) }; N.run(ns)
        assertEquals(CONFIG.rateSosPer10Min, ns[1].delivered.count { it.type == SOS })
        assertEquals(2L, ns[1].stats.values.sumOf { it.dropped[DropReason.RATE] ?: 0 }) }
    @Test fun rd4e_reasonMapping() {
        assertEquals(DropReason.DUP, dropReasonOf("duplicate")); assertEquals(DropReason.TTL, dropReasonOf("expired"))
        assertEquals(DropReason.RATE, dropReasonOf("rate")); assertEquals(DropReason.RATE, dropReasonOf("collapsed")); assertEquals(DropReason.OTHER, dropReasonOf("bad_sig")) }
}

/** RD5: emergency auto-activation triggers (SPEC §3g EA1-EA5). */
class RadioDiagEmergencyDrill {
    @Test fun rd5a_eachTriggerAloneFires() {
        assertEquals(listOf("grid-down in your area"), EmergencyMode.active(EmergencyInputs(gridDownArea = true), EmergencyTriggers()))
        assertEquals(listOf("threat heading your way"), EmergencyMode.active(EmergencyInputs(highThreatHeadingAtUser = true), EmergencyTriggers()))
        assertEquals(listOf("official life-threat alert"), EmergencyMode.active(EmergencyInputs(officialLifeThreatForArea = true), EmergencyTriggers()))
        assertEquals(4, EmergencyMode.active(EmergencyInputs(true, true, true, true), EmergencyTriggers()).size) }
    @Test fun rd5b_defaultsOnAndOffWarns() {
        val d = EmergencyTriggers(); assertTrue(d.gridDownArea && d.highThreatHeadingAtUser && d.officialLifeThreatForArea && d.ownSos)
        val (e0, t0) = EmergencyMode.enabled to EmergencyMode.triggers
        try { EmergencyMode.enabled = false; EmergencyMode.triggers = EmergencyTriggers(ownSos = false)
            assertEquals(setOf("mesh.emergency_off", "mesh.emergency_sos_trigger_off"), EmergencyMode.warnings())
        } finally { EmergencyMode.enabled = e0; EmergencyMode.triggers = t0 } }
    @Test fun rd5c_ea1_gridDownShiftsTiers() { val all = listOf("BLE", "WIFI")
        assertTrue(EmergencyMode.active(EmergencyInputs(gridDownArea = true), EmergencyTriggers()).isNotEmpty())
        assertEquals(all, EmergencyMode.radios(19, false, 3, all, true)); assertEquals(listOf("BLE"), EmergencyMode.radios(19, false, 3, all, false)) }
    @Test fun rd5d_ea5_sosAt4PctUsesAllAwake() { val all = listOf("BLE", "WIFI")
        assertEquals(all, EmergencyMode.radios(4, false, 0, all, true)); assertEquals(emptyList<String>(), EmergencyMode.radios(4, false, 3, all, true)) }
    @Test fun rd5e_ea3_exitAfter30NoFlap() { val m = 60_000L; val g = listOf("grid-down in your area"); val e = EmergencySession()
        assertEquals(30, e.exitAfterMin); assertEquals(10, e.reentryHoldMin); assertTrue(e.warnings().isEmpty())
        assertTrue(e.update(g, 0)); assertEquals(1, e.id)
        assertTrue(e.update(emptyList(), 1 * m)); assertTrue(e.update(emptyList(), 30 * m))            // clear 29 min: stays in
        assertTrue(e.update(g, 31 * m)); assertTrue(e.update(emptyList(), 32 * m)); assertTrue(e.update(emptyList(), 61 * m))   // blip restarts the 30
        assertFalse(e.update(emptyList(), 62 * m))                                                       // 30 min clear: exit
        assertFalse(e.update(g, 65 * m)); assertFalse(e.update(g, 71 * m)); assertEquals(1, e.id)       // 10-min hold: no flap back
        assertTrue(e.update(g, 72 * m)); assertEquals(2, e.id)
        val s = EmergencySession(); s.update(g, 0); s.update(emptyList(), 0); s.update(emptyList(), 30 * m)
        assertFalse(s.active); assertTrue("own SOS ignores the hold", s.update(listOf("your SOS"), 31 * m))
        val w = EmergencySession(exitAfterMin = 1, reentryHoldMin = 0); assertEquals(setOf("mesh.emergency_exit_short", "mesh.emergency_hold_short"), w.warnings())
        assertEquals(1, w.exitAfterMin) }                                                                 // warns, never clamps
    @Test fun rd5f_ea2_singlePrompt() { val p = EnablePrompts()
        assertTrue(p.shouldAsk("BLE", 33, 1, false)); assertFalse("second ask, same emergency", p.shouldAsk("BLE", 33, 1, false))
        assertFalse(p.shouldAsk("BLE", 34, 1, false)); assertTrue("next emergency may ask again", p.shouldAsk("BLE", 33, 2, false))
        assertFalse("radio already on", EnablePrompts().shouldAsk("BLE", 33, 1, true)); assertFalse("no emergency", EnablePrompts().shouldAsk("BLE", 33, 0, false))
        assertFalse("API 32 self-enables, no prompt", EnablePrompts().shouldAsk("BLE", 32, 1, false)) }
    @Test fun rd5g_ea4_loraDisabledNotUsed() { var on = false; val N = Net()
        assertFalse("default OFF", LoraSettings.enabled); assertTrue(LoraSettings.warnings().isEmpty())
        val a = Node("A", N, adapterFactory = { nd -> listOf(FakeAdapter(nd, "BLE", 512, 1.0),
            LoraAdapter(object : FakeAdapter(nd, "LORA", 200, 0.5) { override fun peersVisible() = listOf("B") }) { on }) })
        val la = a.adapters.getValue("LORA") as LoraAdapter
        assertTrue(la.attached); assertFalse(la.isAvailable()); assertTrue(la.peersVisible().isEmpty()); assertFalse(la.send(byteArrayOf(1), "B"))
        assertEquals("LoRa is off (Settings › Mesh › Radios)", la.reason)
        assertEquals(emptyList<String>(), a.pick(make(a.key, SOS, byteArrayOf(1), "c", N.now), 10))     // even SOS never uses disabled LoRa
        on = true; assertTrue(la.isAvailable()); assertEquals(listOf("B"), la.peersVisible())                // gate open: the radio is usable
        assertEquals("no LoRa radio attached", LoraAdapter().reason); assertFalse("no radio attached", LoraAdapter { true }.isAvailable())
        try { LoraSettings.enabled = true; assertEquals(setOf("mesh.lora.enabled"), LoraSettings.warnings()) } finally { LoraSettings.enabled = false } }
}

/** RD6: diagnostics screen shows 'radio unavailable', never fake data. */
class RadioDiagScreenDrill {
    @Test fun rd6a_freshStatsAreAllNullOrZero() {
        TransportId.entries.forEach { id -> val s = RadioStats(id)
            assertNull(s.lastPeerSeenMs); assertNull(s.bestRssiDbm); assertNull(s.srttMs); assertNull(s.drainPctPerHour); assertNull(s.rxHopsMin)
            assertEquals(0f to 0f, s.rates(0)); assertEquals(0L, s.sentCount + s.relayedCount) } }
    @Test fun rd6b_failedRadioShowsNoPulses() { val s = RadioStats(TransportId.BLE); s.error("gatt 133", 0)
        val st = Diag.state(true, true, PermState.GRANTED, 3, 1, s, 1000); assertEquals(RadioState.FAILED, st); assertEquals(0, Diag.pulseCount(50_000f, st)) }
    @Test fun rd6c_laneTextSaysRadioUnavailable() {
        val l = Diag.lane(TransportId.WIFI_AWARE, false, false, "not on this phone", null, 0, null, LinkType.NONE, 1000)
        assertEquals(RadioState.UNAVAILABLE, l.state); assertEquals("Radio unavailable: not on this phone", Diag.reasonLine(l))
        assertEquals(0, l.peerCount); assertNull(l.lastPeerSeenMs); assertNull(l.bestRssiDbm); assertEquals(0L, l.sentCount + l.relayedCount)
        assertEquals(0, Diag.pulseCount(l.txBytesPerSec + l.rxBytesPerSec, l.state))
        val off = Diag.lane(TransportId.BLE, true, false, "Bluetooth is off", RadioStats(TransportId.BLE), 0, 512, LinkType.GATT, 1000)
        assertEquals(RadioState.OFF, off.state); assertEquals("Bluetooth is off", Diag.reasonLine(off))
        val ok = Diag.lane(TransportId.BLE, true, true, null, RadioStats(TransportId.BLE).apply { permission = PermState.GRANTED }, 2, 512, LinkType.GATT, 1000)
        assertEquals(RadioState.CONNECTED, ok.state); assertNull(Diag.reasonLine(ok)) }
    @Test fun rd6d_fiveAdapterLanes() {
        val ble = Diag.lane(TransportId.BLE, true, true, null, RadioStats(TransportId.BLE), 1, 512, LinkType.GATT, 0)
        val five = Diag.adapterLanes(mapOf(AdapterKind.BLE to ble), loraAttached = true, now = 0)
        assertEquals(listOf(TransportId.BLE, TransportId.NEARBY, TransportId.WIFI_AWARE, TransportId.WIFI_DIRECT, TransportId.LORA), five.map { it.id })
        assertEquals(AdapterKind.entries.map { Diag.transportOf(it) }.toSet(), five.map { it.id }.toSet())
        five.drop(1).forEach { assertEquals(RadioState.UNAVAILABLE, it.state); assertEquals("Radio unavailable: not in this build", Diag.reasonLine(it)); assertEquals(0, it.peerCount) }
        val noLora = Diag.adapterLanes(mapOf(AdapterKind.BLE to ble), loraAttached = false, now = 0)
        assertEquals("LoRa hidden unless a radio is attached", listOf(TransportId.BLE, TransportId.NEARBY, TransportId.WIFI_AWARE, TransportId.WIFI_DIRECT), noLora.map { it.id }) }
}
