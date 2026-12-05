package com.skiiwa.bugout.mesh

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.pow

/* 0.6.33 buffer layer (MESH-PLAN §9, Perseus SPEC §3a-3c), port of Helios's tools/radio_mesh/buffer.py.
 * Sits between the protocol core and the adapters: persistent chunked transfers with offsets + acks, resume on any radio,
 * cross-radio dedup, hysteresis, flap penalty. Helios [TUNE-n] values are settings that warn, never clamp. Times in ms. */

data class BufConfig(
    val chunkMaxKB: Int = 64, val headerBytes: Int = 16,
    val ackTimeoutMs: Map<String, Int> = mapOf("BLE" to 1500, "WIFI" to 800, "CELL" to 4000, "LORA" to 30000), val ackRttMult: Int = 4,
    val chunkRetries: Int = 4, val retryBackoff: Int = 2, val window: Int = 8,
    val downAfterMissedAcks: Int = 3, val flapCount: Int = 3, val flapWindowSec: Int = 120, val flapPenaltySec: Int = 180,
    val debounceSec: Int = 5, val minSwitchGapSec: Int = 15, val sosBypassSwitchGap: Boolean = true,
    val climbDwellSec: Int = 60, val climbProbeAcks: Int = 2, val climbAllowMidTransfer: Boolean = false,
    val partialTtlMin: Int = 60, val persistEveryChunks: Int = 16,
    val reachWindowMin: Int = 30, val reachNeutral: Double = 0.5, val deadEndFails: Int = 3, val demoteMin: Int = 10,
    val loraEnabled: Boolean = false,
)
val BUF = BufConfig()

fun bufWarnings(cfg: BufConfig = BUF): Set<String> {
    val w = mutableSetOf<String>()
    if (cfg.chunkMaxKB.toLong() * 1024 > 4L * 1024 * 1024) w += "chunkMaxKB_high"
    if (cfg.minSwitchGapSec > 30 && !cfg.sosBypassSwitchGap) w += "sos_may_wait_on_switch_gap"
    if ((cfg.ackTimeoutMs["BLE"] ?: 0) < 500) w += "ble_ack_timeout_low"
    return w
}

/** Fake radio link for drills. upFn(tMs); loss = chunk drop probability. */
class Link(val name: String, val maxPayload: Int, var cost: Double, val rtt: Long, var upFn: (Long) -> Boolean = { true },
           val loss: Double = 0.0, val useful: Boolean = true, val rng: java.util.Random = java.util.Random(1)) {
    var sent = 0
    fun up(t: Long) = upFn(t)
}
fun chunkSize(l: Link, cfg: BufConfig = BUF) = minOf(cfg.chunkMaxKB * 1024, l.maxPayload) - cfg.headerBytes

class Receiver(val cfg: MeshConfig = CONFIG) {
    class Partial(val buf: ByteArray, val cov: BooleanArray, val t0: Long)
    var partial = LinkedHashMap<String, Partial>(); val delivered = ArrayList<Envelope>(); val dropped = ArrayList<String>()
    var seen = Seen(cfg); var dupBytes = 0L
    fun onChunk(tid: String, off: Int, total: Int, data: ByteArray, nowS: Long) {
        val p = partial.getOrPut(tid) { Partial(ByteArray(total), BooleanArray(total), nowS) }
        if (p.buf.size != total || off < 0 || off + data.size > total) { dropped += "length_mismatch"; partial.remove(tid); return }
        for (i in data.indices) if (p.cov[off + i]) dupBytes++
        System.arraycopy(data, 0, p.buf, off, data.size); java.util.Arrays.fill(p.cov, off, off + data.size, true)
        if (p.cov.all { it }) {
            partial.remove(tid)
            val e = try { decode(p.buf) } catch (x: Exception) { dropped += "malformed"; return }
            val why = verify(e, nowS, cfg) ?: seen.checkAdd(e)
            if (why != null) { dropped += why; return }
            delivered += e
        }
    }
    fun expire(nowS: Long, bcfg: BufConfig = BUF) { partial.entries.removeIf { (_, p) -> (nowS - p.t0 > bcfg.partialTtlMin * 60L).also { if (it) dropped += "partial_expired" } } }
}

/** Radio choice: debounce, hysteresis, flap penalty, min switch gap, climb-down dwell + probe acks, Q1 reach, Q2 LoRa (off). */
class Selector(links: List<Link>, val cfg: BufConfig = BUF) {
    val links = LinkedHashMap<String, Link>().apply { links.forEach { put(it.name, it) } }
    var cur: String? = null; var lastSwitch = -1_000_000_000L
    val upSince = HashMap<String, Long>(); val drops = HashMap<String, ArrayList<Long>>(); val flapUntil = HashMap<String, Long>()
    val probe = HashMap<String, Int>(); val fails = HashMap<String, Int>(); val demotedUntil = HashMap<String, Long>()
    val switches = ArrayList<Pair<Long, String>>(); private val wasUp = HashMap<String, Boolean>()
    fun tick(t: Long) { for ((n, l) in links) { val u = l.up(t)
        if (u && wasUp[n] != true) upSince[n] = t
        if (!u && wasUp[n] == true) markDrop(n, t)
        wasUp[n] = u } }
    fun markDrop(n: String, t: Long) {
        val d = drops.getOrPut(n) { ArrayList() }; d += t; val w = cfg.flapWindowSec * 1000L
        while (d.isNotEmpty() && t - d[0] > w) d.removeAt(0)
        if (d.size >= cfg.flapCount) flapUntil[n] = t + cfg.flapPenaltySec * 1000L
        if (links.getValue(n).up(t)) upSince[n] = t else upSince.remove(n)        // must re-debounce before reuse
        probe[n] = 0
    }
    fun usable(n: String, t: Long, sos: Boolean = false): Boolean {
        val l = links.getValue(n)
        if (n == "LORA" && !cfg.loraEnabled) return false
        if (!l.up(t)) return false
        if (!sos && t < (flapUntil[n] ?: -1)) return false
        if (!sos && (n !in upSince || t - upSince.getValue(n) < cfg.debounceSec * 1000L)) return false
        if (!sos && t < (demotedUntil[n] ?: -1)) return false
        return true
    }
    fun score(n: String): Double = links.getValue(n).let { it.cost / (if (it.useful) 1.0 else cfg.reachNeutral / 10) }
    fun choose(t: Long, sos: Boolean = false, inTransfer: Boolean = false): String? {
        val cand = links.keys.filter { usable(it, t, sos) }.sortedBy { score(it) }
        if (cand.isEmpty()) return null
        val best = cand[0]; val curOk = cur in cand
        val gapOk = t - lastSwitch >= cfg.minSwitchGapSec * 1000L || (sos && cfg.sosBypassSwitchGap)
        if (curOk && best != cur) {
            if (score(best) < score(cur!!)) {                       // climbing down to cheaper: dwell + probes, not mid-transfer
                val dwell = t - (upSince[best] ?: t) >= cfg.climbDwellSec * 1000L
                val probes = (probe[best] ?: 0) >= cfg.climbProbeAcks
                if (!(dwell && probes && gapOk && (!inTransfer || cfg.climbAllowMidTransfer))) return cur
            } else return cur                                      // pricier only when current is down
        }
        if (best != cur) {
            if (cur != null && !curOk && !gapOk) return null       // wait out the gap
            if (cur != null && !gapOk) return cur
            cur = best; lastSwitch = t; switches += t to best
        }
        return cur
    }
    fun ackFail(n: String, t: Long) {
        val f = (fails[n] ?: 0) + 1; fails[n] = f
        if (f >= cfg.deadEndFails && !links.getValue(n).useful) { demotedUntil[n] = t + cfg.demoteMin * 60_000L; fails[n] = 0 }
    }
}

class Sender(env: Envelope, val sel: Selector, val rx: Receiver, val cfg: BufConfig = BUF, sos: Boolean = false) {
    private class Chunk(val off: Int, val len: Int, val sent: Long, val tries: Int, val r: String, val ackAt: Long?)
    val blob = encode(env); val tid = env.id.copyOf(8).hex(); val n = blob.size
    var acked = BooleanArray(n); private val flight = ArrayList<Chunk>(); val sos = sos || env.type == MsgType.SOS
    private val missed = HashMap<String, Int>(); val srtt = HashMap<String, Double>()
    var sentChunks = 0; var retx = 0; var done = false; var sincePersist = 0
    val ackedBytes get() = acked.count { it }
    fun timeout(l: Link): Double = maxOf((cfg.ackTimeoutMs[l.name] ?: 2000).toDouble(), cfg.ackRttMult * (srtt[l.name] ?: l.rtt.toDouble()))
    private fun unackedRanges(size: Int): List<Pair<Int, Int>> {
        val busy = BooleanArray(n); flight.forEach { java.util.Arrays.fill(busy, it.off, it.off + it.len, true) }
        val out = ArrayList<Pair<Int, Int>>(); var off = 0
        while (off < n) {
            if (acked[off] || busy[off]) { off++; continue }
            var end = off
            while (end < n && end - off < size && !acked[end] && !busy[end]) end++
            out += off to (end - off); off = end
        }
        return out
    }
    fun step(t: Long) {
        sel.tick(t)
        for (c in ArrayList(flight)) {                                                          // acks / timeouts
            val l = sel.links.getValue(c.r)
            if (c.ackAt != null && t >= c.ackAt) {
                java.util.Arrays.fill(acked, c.off, c.off + c.len, true); flight.remove(c); missed[c.r] = 0
                srtt[l.name] = 0.875 * (srtt[l.name] ?: l.rtt.toDouble()) + 0.125 * l.rtt; sel.probe[l.name] = (sel.probe[l.name] ?: 0) + 1
            } else if (t - c.sent >= timeout(l) * cfg.retryBackoff.toDouble().pow(c.tries - 1) || !l.up(t)) {
                flight.remove(c); missed[c.r] = (missed[c.r] ?: 0) + 1; retx++                 // back to buffer, never lost
                sel.ackFail(c.r, t)
                if (missed.getValue(c.r) >= cfg.downAfterMissedAcks) { sel.markDrop(c.r, t); missed[c.r] = 0 }
            }
        }
        if (acked.all { it }) { done = true; return }
        val r = sel.choose(t, sos, inTransfer = acked.any { it }) ?: return
        val l = sel.links.getValue(r); val size = chunkSize(l, cfg)
        for ((off, ln) in unackedRanges(size)) {
            if (flight.size >= cfg.window) break
            l.sent++; sentChunks++; sincePersist++
            val ok = l.up(t) && l.rng.nextDouble() >= l.loss && l.useful
            if (ok) rx.onChunk(tid, off, n, blob.copyOfRange(off, off + ln), 1_800_000_000L + t / 1000)
            flight += Chunk(off, ln, t, 1, r, if (ok) t + l.rtt else null)
        }
    }
    fun run(untilMs: Long = 600_000, dt: Long = 100): Long { var t = 0L; while (t <= untilMs && !done) { step(t); t += dt }; return t }
}

// ---------- persistence (atomic write: temp file then rename) ----------
private fun BooleanArray.pack(): String = joinToString("") { if (it) "1" else "0" }
private fun String.unpack(): BooleanArray = BooleanArray(length) { this[it] == '1' }
fun persist(path: File, sender: Sender, rx: Receiver) {
    val sb = StringBuilder()
    sb.append("tid ").append(sender.tid).append('\n').append("acked ").append(sender.acked.pack()).append('\n')
    rx.partial.forEach { (k, p) -> sb.append("partial ").append(k).append(' ').append(p.t0).append(' ').append(p.buf.hex()).append(' ').append(p.cov.pack()).append('\n') }
    sb.append("seen\n").append(rx.seen.dump())
    val tmp = File.createTempFile("mesh", ".tmp", path.absoluteFile.parentFile)
    try { tmp.writeText(sb.toString()); Files.move(tmp.toPath(), path.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
    finally { if (tmp.exists()) tmp.delete() }
}
fun restore(path: File, sender: Sender, rx: Receiver) {
    val text = path.readText(); val head = text.substringBefore("\nseen\n"); val seen = text.substringAfter("\nseen\n")
    rx.partial = LinkedHashMap()
    for (line in head.split('\n')) { val p = line.split(' ')
        when (p[0]) { "acked" -> sender.acked = p[1].unpack()
            "partial" -> rx.partial[p[1]] = Receiver.Partial(p[3].unhex(), p[4].unpack(), p[2].toLong()) } }
    rx.seen = Seen.load(seen, rx.cfg)
}
