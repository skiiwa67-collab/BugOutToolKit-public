package com.skiiwa.bugout.mesh

import com.skiiwa.bugout.mesh.MsgType.REPORT
import com.skiiwa.bugout.mesh.MsgType.SOS
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Port of Helios's tools/radio_mesh/test_buffer.py (14 tests: tuning + drills d1-d10). Fake links only. */
private const val NOW = 1_800_000_000L
private fun benv(t: Int = REPORT, size: Int = 20000, seed: Long = 0) = make(Key(), t, ByteArray(size).also { java.util.Random(seed).nextBytes(it) }, "c", NOW)
private fun links(vararg over: Link): LinkedHashMap<String, Link> { val d = linkedMapOf("BLE" to Link("BLE", 512, 1.0, 80), "WIFI" to Link("WIFI", 4096, 3.0, 20), "CELL" to Link("CELL", 16384, 5.0, 300))
    over.forEach { d[it.name] = it }; return d }
private class Run(val s: Sender, val rx: Receiver, val sel: Selector)
private fun go(e: Envelope, ls: Map<String, Link>, cfg: BufConfig = BUF, until: Long = 900_000, sos: Boolean = false): Run {
    val rx = Receiver(); val sel = Selector(ls.values.toList(), cfg); val s = Sender(e, sel, rx, cfg, sos); s.run(until); return Run(s, rx, sel) }
private fun chunks(b: ByteArray, size: Int, f: (Int, ByteArray) -> Unit) { var off = 0; while (off < b.size) { f(off, b.copyOfRange(off, minOf(b.size, off + size))); off += size } }

class BufferTuningTest {
    @Test fun tune1ChunkIsMinOf64kAndMaxPayload() { assertEquals(496, chunkSize(Link("BLE", 512, 1.0, 80))); assertEquals(64 * 1024 - 16, chunkSize(Link("CELL", 1 shl 20, 5.0, 300))) }
    @Test fun tune2AckTimeoutPerRadioAndAdaptive() { val s = Sender(benv(size = 10), Selector(emptyList()), Receiver())
        assertEquals(800.0, s.timeout(Link("WIFI", 4096, 3.0, 20)), 0.0); assertEquals(4000.0, s.timeout(Link("CELL", 1, 5.0, 300)), 0.0)
        assertEquals(8000.0, s.timeout(Link("CELL", 1, 5.0, 2000)), 0.0) }                        // slow cell: 4 x RTT wins
    @Test fun tune3SosBypassesSwitchGap() { val w = Link("WIFI", 4096, 3.0, 20); val c = Link("CELL", 16384, 5.0, 300)
        val sel = Selector(listOf(w, c)); sel.tick(10_000); sel.cur = "WIFI"; sel.lastSwitch = 9_000
        w.upFn = { false }; sel.tick(10_100)
        assertNull(sel.choose(10_100)); assertEquals("CELL", sel.choose(10_100, sos = true)) }
    @Test fun warnNotClamp() { val c = BUF.copy(minSwitchGapSec = 60, sosBypassSwitchGap = false); assertTrue("sos_may_wait_on_switch_gap" in bufWarnings(c)); assertEquals(60, c.minSwitchGapSec) }
}

class BufferDrillsTest {
    @Test fun d1_30pctLossExactlyOnce() { val w = Link("WIFI", 4096, 3.0, 20, loss = 0.3, rng = java.util.Random(3))   // Python used random.Random(9); java.util.Random(9) happens to draw no loss in 5 chunks, so seed 3
        val r = go(benv(), mapOf("WIFI" to w)); assertTrue("done=${r.s.done} d=${r.rx.delivered.size} drop=${r.rx.dropped} retx=${r.s.retx} acked=${r.s.ackedBytes}/${r.s.n}", r.s.done); assertEquals(1, r.rx.delivered.size); assertTrue(r.s.retx > 0) }
    @Test fun d2_handoffWifiToBleRechunk() { val ls = links(Link("WIFI", 4096, 3.0, 20, upFn = { it < 6000 })); ls.remove("CELL"); ls.getValue("BLE").cost = 4.0
        val r = go(benv(size = 300000), ls, BUF.copy(window = 2))
        assertEquals(1, r.rx.delivered.size); assertTrue(ls.getValue("BLE").sent > 0); assertTrue(ls.getValue("WIFI").sent > 0)
        assertEquals(listOf("WIFI", "BLE"), r.sel.switches.map { it.second }) }
    @Test fun d3_crossRadioDedup() { val e = benv(size = 3000); val rx = Receiver(); val b = encode(e); val tid = e.id.copyOf(8).hex()
        for (size in listOf(496, 4080)) chunks(b, size) { off, d -> rx.onChunk(tid, off, b.size, d, NOW) }
        assertEquals(1, rx.delivered.size); assertTrue("duplicate" in rx.dropped) }
    @Test fun d4_tamperedChunkWholeDrop() { val e = benv(size = 3000); val rx = Receiver(); val b = encode(e); b[600] = (b[600].toInt() xor 1).toByte(); val tid = e.id.copyOf(8).hex()
        chunks(b, 496) { off, d -> rx.onChunk(tid, off, b.size, d, NOW) }
        assertTrue(rx.delivered.isEmpty()); assertTrue(rx.dropped.isNotEmpty()) }
    @Test fun d5_flapPenaltyAndGap() { val flap = Link("WIFI", 4096, 1.0, 400, upFn = { (it / 5000) % 2 == 0L })
        val r = go(benv(size = 400000), linkedMapOf("WIFI" to flap, "CELL" to Link("CELL", 16384, 5.0, 3000)), BUF.copy(window = 1))
        assertTrue((r.sel.flapUntil["WIFI"] ?: 0) > 0); assertEquals(1, r.rx.delivered.size)
        val ts = r.sel.switches.map { it.first }; assertTrue(ts.toString(), ts.zipWithNext().all { (a, b) -> b - a >= 15000 }) }
    @Test fun d6_blipIgnoredDwellAndProbes() {
        val sel = Selector(listOf(Link("BLE", 512, 1.0, 80, upFn = { it in 20_000 until 23_000 || it >= 30_000 }), Link("WIFI", 4096, 3.0, 20)))
        for (t in 0L until 6000L step 100) sel.tick(t)
        assertEquals("WIFI", sel.choose(6000))
        for (t in 6000L until 23_100L step 100) { sel.tick(t); assertEquals("WIFI", sel.choose(t)) }       // 3 s blip ignored
        for (t in 23_100L until 95_000L step 100) sel.tick(t)
        sel.probe["BLE"] = 2; assertEquals("WIFI", sel.choose(95_000, inTransfer = true))                   // not mid-transfer
        sel.probe["BLE"] = 1; assertEquals("WIFI", sel.choose(95_000))                                      // needs 2 probe acks
        sel.probe["BLE"] = 2; assertEquals("BLE", sel.choose(95_000)) }                                     // 65 s up + 2 probes
    @Test fun d7_persistRestartResume() {
        val d = Files.createTempDirectory("mesh").toFile(); val path = File(d, "mesh.json"); val e = benv(size = 20000)
        val ls = listOf(Link("WIFI", 4096, 3.0, 200)); val c = BUF.copy(window = 1); val rx = Receiver(); val s = Sender(e, Selector(ls, c), rx, c); s.run(6_000)
        val got = s.ackedBytes; assertTrue(got in 1 until s.n); persist(path, s, rx)
        val rx2 = Receiver(); val s2 = Sender(e, Selector(ls), rx2); restore(path, s2, rx2); assertEquals(got, s2.ackedBytes)
        s2.run(); assertEquals(1, rx2.delivered.size)
        rx2.onChunk(e.id.copyOf(8).hex(), 0, s.n, encode(e), NOW)                                          // full replay after restart
        assertEquals(1, rx2.delivered.size); assertTrue("duplicate" in rx2.dropped)
        assertEquals(listOf("mesh.json"), d.list()!!.toList()) }                                           // atomic: no temp files left
    @Test fun d8_deadEndDemoted() { val dead = Link("BLE", 512, 1.0, 80, useful = false); val good = Link("WIFI", 4096, 3.0, 20)
        val r = go(benv(size = 5000), linkedMapOf("BLE" to dead, "WIFI" to good)); assertEquals(1, r.rx.delivered.size); assertTrue("WIFI" in r.sel.switches.map { it.second }) }
    @Test fun d9_loraOffByDefault() { val lora = Link("LORA", 200, 0.5, 2000)
        go(benv(size = 150), linkedMapOf("LORA" to lora, "WIFI" to Link("WIFI", 4096, 3.0, 20))); assertEquals(0, lora.sent)
        val lora2 = Link("LORA", 200, 0.5, 2000); val r = go(benv(size = 50, seed = 3), linkedMapOf("LORA" to lora2, "WIFI" to Link("WIFI", 4096, 3.0, 20)), BUF.copy(loraEnabled = true))
        assertTrue(lora2.sent > 0); assertEquals(1, r.rx.delivered.size) }
    @Test fun d10_sosUnderFlapBypassesPenalty() { val flap = Link("BLE", 512, 1.0, 80, upFn = { (it / 5000) % 2 == 0L })
        val sel = Selector(listOf(flap)); sel.flapUntil["BLE"] = 1_000_000_000L; sel.tick(0)
        assertNull(sel.choose(0)); assertEquals("BLE", sel.choose(0, sos = true))
        val e = benv(SOS, size = 400); val rx = Receiver(); val s = Sender(e, sel, rx); s.run(60_000); assertEquals(1, rx.delivered.size) }
}

/** MESH-PLAN §9 LOCKED pop-up rule + §10 energy tiers (new in 0.6.33; not part of Helios's 60). */
class OutageNoticeTest {
    @Test fun silentUnder10sThenOnePopupOnce() { val n = MeshOutageNotice()
        assertFalse(n.update(false, 0)); assertFalse(n.update(false, 9_999)); assertTrue(n.update(false, 10_000)); assertTrue(n.update(false, 60_000))
        assertEquals(1, n.shownCount); n.dismiss(); assertFalse(n.update(false, 70_000)); assertEquals(1, n.shownCount) }
    @Test fun autoClearsOnResumeAndBlipsStaySilent() { val n = MeshOutageNotice(); n.update(false, 0); n.update(false, 10_000); assertTrue(n.visible)
        assertFalse(n.update(true, 11_000)); assertFalse(n.visible)
        n.update(false, 20_000); assertFalse(n.update(false, 25_000)); n.update(true, 26_000); assertEquals(1, n.shownCount)
        n.update(false, 30_000); assertTrue(n.update(false, 40_000)); assertEquals(2, n.shownCount) }
    @Test fun drillIsLabeled() { val n = MeshOutageNotice(); n.update(false, 0, drill = true); n.update(false, 10_000, drill = true); assertTrue(n.text.startsWith("DRILL"))
        val r = MeshOutageNotice(); r.update(false, 0); r.update(false, 10_000); assertFalse(r.text.contains("DRILL")) }
    @Test fun debounceWarnsNeverClamps() { val n = MeshOutageNotice(1); assertTrue("mesh.outageDebounce_low" in n.warnings()); assertEquals(1, n.debounceSec)
        n.update(false, 0); assertTrue(n.update(false, 1_000)) }
    @Test fun energyTiersSosAlwaysAllRadios() { val all = listOf("BLE", "WIFI", "CELL")
        assertEquals(listOf("BLE"), energyRadios(10, false, 3, all)); assertEquals(all, energyRadios(10, false, 0, all)); assertEquals(emptyList<String>(), energyRadios(3, false, 2, all))
        assertEquals(all, energyRadios(3, true, 3, all)) }
}
