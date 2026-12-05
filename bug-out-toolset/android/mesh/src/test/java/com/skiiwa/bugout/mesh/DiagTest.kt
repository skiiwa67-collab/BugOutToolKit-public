package com.skiiwa.bugout.mesh

import org.junit.Assert.*
import org.junit.Test

/** Radio diagnostics v1 (Da Vinci SPEC §2, §3, §5 hooks). */
class DiagTest {
    @Test fun pulseRule() { assertEquals(1, Diag.pulseCount(0.1f * 1024, RadioState.SENDING)); assertEquals(2, Diag.pulseCount(3f * 1024, RadioState.SENDING))
        assertEquals(6, Diag.pulseCount(96f * 1024, RadioState.SENDING)); assertEquals(0, Diag.pulseCount(0f, RadioState.CONNECTED))
        assertEquals(2, Diag.pulseCount(96f * 1024, RadioState.WARNING)); assertEquals(0, Diag.pulseCount(96f * 1024, RadioState.FAILED)) }
    @Test fun stateRule() { val s = RadioStats(TransportId.BLE)
        assertEquals(RadioState.UNAVAILABLE, Diag.state(false, false, PermState.NOT_NEEDED, 0, 0, null, 0))
        assertEquals(RadioState.OFF, Diag.state(true, true, PermState.DENIED, 0, 0, null, 0))
        assertEquals(RadioState.SCANNING, Diag.state(true, true, PermState.GRANTED, 0, 0, s, 0))
        assertEquals(RadioState.CONNECTED, Diag.state(true, true, PermState.GRANTED, 2, 0, s, 0))
        assertEquals(RadioState.SENDING, Diag.state(true, true, PermState.GRANTED, 2, 1, s, 0))
        s.missedAcks = 1; assertEquals(RadioState.WARNING, Diag.state(true, true, PermState.GRANTED, 2, 1, s, 0))
        s.error("radio error", 0); assertEquals(RadioState.FAILED, Diag.state(true, true, PermState.GRANTED, 2, 1, s, 1000)) }
    @Test fun hooksCountRealTraffic() { val (N, ns) = net(3); val (a, b, c) = ns; val e = env(a, MsgType.SOS); a.send(e); N.run(ns)
        val bw = b.stats.getValue("WIFI"); val ab = a.stats.values.sumOf { it.sentCount }
        assertTrue(ab > 0); assertTrue(b.stats.values.sumOf { it.relayedCount } > 0)
        assertTrue(b.stats.values.any { (it.dropped[DropReason.DUP] ?: 0) > 0 })                         // back-flow duplicate
        assertEquals(2, c.lastSosHops); assertNotNull(c.lastSosDeliveredMs); assertNotNull(c.lastSosVia)
        assertEquals(1, b.stats.values.mapNotNull { it.rxHopsMin }.min()); assertNotNull(bw) }
    @Test fun unmeasuredStaysNull() { val s = RadioStats(TransportId.CELL); assertNull(s.drainPctPerHour); assertNull(s.bestRssiDbm); assertNull(s.srttMs) }
    @Test fun queueGroups() { val N = Net(); val b = Node("B", N)
        b.enqueue(make(Key(), MsgType.SOS, byteArrayOf(1), "c", N.now)); b.enqueue(make(Key(), MsgType.ALERT_CROWD, byteArrayOf(1), "c", N.now)); b.enqueue(make(Key(), MsgType.REPORT, byteArrayOf(1), "c", N.now))
        assertEquals(mapOf(PrioGroup.SOS to 1, PrioGroup.ALERT to 1, PrioGroup.NORMAL to 1), Diag.queueByPriority(b)) }
}

class EmergencyModeTest {
    @Test fun triggersAndDefaults() { assertTrue(EmergencyMode.enabled); assertEquals(emptyList<String>(), EmergencyMode.active(EmergencyInputs()))
        assertEquals(listOf("your SOS"), EmergencyMode.active(EmergencyInputs(ownSos = true)))
        assertEquals(emptyList<String>(), EmergencyMode.active(EmergencyInputs(ownSos = true), on = false))
        assertEquals(emptyList<String>(), EmergencyMode.active(EmergencyInputs(gridDownArea = true), EmergencyTriggers(gridDownArea = false))) }
    @Test fun emergencyKeepsWifiOneTierLower() { val all = listOf("BLE", "WIFI")
        assertEquals(listOf("BLE"), EmergencyMode.radios(15, false, 3, all, false)); assertEquals(all, EmergencyMode.radios(15, false, 3, all, true))
        assertEquals(all, EmergencyMode.radios(2, false, 0, all, true)) }
    @Test fun api33CannotSelfEnable() { assertTrue(EmergencyMode.canSelfEnableRadios(32)); assertFalse(EmergencyMode.canSelfEnableRadios(33)) }
    @Test fun fiveKindsOnlyBleImplemented() { assertEquals(5, AdapterKind.entries.size); assertEquals(listOf(AdapterKind.BLE), AdapterKind.entries.filter { it.implemented }) }
}
