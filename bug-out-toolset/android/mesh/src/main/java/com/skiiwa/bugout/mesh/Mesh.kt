package com.skiiwa.bugout.mesh

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.PriorityQueue
import kotlin.math.pow

/* 0.6.33 mesh slice 1. Kotlin port of Helios's reference tools/radio_mesh/mesh.py (e39a130, merged at d3f6eb0).
 * Envelope per Perseus SPEC-mesh-envelope-relay-v1 §1 + Helios red-team fixes [RT-1..7]. Every number is a setting
 * in MeshConfig; out-of-range values warn (warnings()), never clamp. Defensive civilian use. */

object MsgType { const val SOS = 0; const val ALERT_OFFICIAL_RELAY = 1; const val ALERT_CROWD = 2; const val CHECKIN_OK = 3
    const val REPORT = 4; const val MAP_DELTA = 5; const val OWN_DEVICE_SYNC = 6
    /** 0.6.78 P0: family text has its own type; it is never CHECKIN_OK, so "Need help" can never read as "I'm OK". Sent sealed only (enc = 1). */
    const val FAMILY_TEXT = 7
    /** vc128 relay: sealed intrusion alert from the relay to Chris's paired admin phones (Sentinel 10.2). enc = 1 only. */
    const val ALERT_SECURITY = 8 }
val PRIO = mapOf(0 to 0, 1 to 1, 2 to 1, 3 to 2, 4 to 3, 5 to 4, 6 to 2, 7 to 2, 8 to 1)
val CLASS = mapOf(0 to "sos", 1 to "alert", 2 to "checkin", 3 to "report", 4 to "bulk")
val TIERS = mapOf("GUARD" to 5, "FEMA" to 4, "STATE" to 3, "LOCAL" to 2, "FAMILY" to 1)
fun cls(t: Int): String = CLASS.getValue(PRIO.getValue(t))

data class MeshConfig(
    val ttlHops: Map<String, Int> = mapOf("sos" to 12, "alert" to 7, "checkin" to 7, "report" to 7, "bulk" to 7),
    val ttlTimeH: Map<String, Int> = mapOf("sos" to 24, "alert" to 6, "checkin" to 12, "report" to 6, "bulk" to 48),
    val clockSkewMin: Int = 15, val seenMax: Int = 20000, val seenEvictFloor: Boolean = true,
    val ratePerHour: Map<String, Int> = mapOf("report" to 6, "checkin" to 12), val rateSosPer10Min: Int = 3,
    val rateUnknownSosPerLinkPer10Min: Int = 10, val rateUnknownSosGridDownMult: Int = 3,
    val gossipP: Double = 0.65, val gossipDupThreshold: Int = 3,
    val budgetRelaysPerMin: Map<String, Int> = mapOf("normal" to 60, "saver" to 15, "griddown" to 120),
    val storeMax: Int = 2000, val reassemblyTimeoutSec: Int = 120, val chunkHeaderBytes: Int = 16,
    val collapseKeep: Int = 3, val collapseBucketMin: Int = 10, val storeSosMaxFrac: Double = 0.25,
    val payloadBleMaxMessageBytes: Int = 512,
    val selWindowSec: Map<String, Int> = mapOf("BLE" to 20, "WIFI" to 40, "CELL" to 15), val selTargetSec: Int = 90,
    val selRecheckSec: Map<String, Int> = linkedMapOf("BLE" to 120, "WIFI" to 300, "CELL" to 180),
    val energyLowBackoff: Int = 3, val energyLowPct: Int = 20,
    val selTieOrder: List<String> = listOf("BLE", "WIFI", "CELL"),
    val hopSuccess: Double = 0.9, val hopLatencySec: Map<String, Double> = mapOf("BLE" to 2.0, "WIFI" to 1.0, "CELL" to 0.5),
)
val CONFIG = MeshConfig()

fun warnings(cfg: MeshConfig = CONFIG): Set<String> {
    val w = mutableSetOf<String>()
    if (cfg.ttlHops.values.any { it > 32 }) w += "ttl.hops_high"
    if (cfg.ttlHops.getValue("sos") < cfg.ttlHops.filterKeys { it != "sos" }.values.max()) w += "sos_hops_below_others"
    if (cfg.seenMax < 5000) w += "seen.max_low_for_storms"
    if (cfg.selWindowSec.values.sum() > cfg.selTargetSec) w += "sel.chain_over_target"
    if (cfg.storeSosMaxFrac > 0.5) w += "store.sosMaxFrac_high"
    if (!(cfg.gossipP > 0 && cfg.gossipP <= 1)) w += "gossip.p_out_of_range"
    return w
}

// ---------- keys / envelope ----------
class Key(private val sk: Ed25519PrivateKeyParameters = Ed25519PrivateKeyParameters(SecureRandom())) {
    val pub: ByteArray = sk.generatePublicKey().encoded
    fun sign(msg: ByteArray): ByteArray = Ed25519Signer().run { init(true, sk); update(msg, 0, msg.size); generateSignature() }
    fun privateBytes(): ByteArray = sk.encoded
    companion object { fun fromPrivate(b: ByteArray) = Key(Ed25519PrivateKeyParameters(b, 0)) }
}

class Envelope(var v: Int, var id: ByteArray, var type: Int, var prio: Int, var maxHops: Int, var created: Long, var expires: Long,
               var cell: String, var senderPub: ByteArray, var enc: Int, var nonce: ByteArray, var tier: String, var payload: ByteArray,
               var hopsLeft: Int, var sig: ByteArray, var feedVerified: Boolean = false) {
    fun copy(): Envelope = Envelope(v, id, type, prio, maxHops, created, expires, cell, senderPub, enc, nonce, tier, payload, hopsLeft, sig, feedVerified)
    fun signedMap(): Map<String, Any?> = mapOf("v" to v, "id" to id.hex(), "type" to type, "prio" to prio, "max_hops" to maxHops,
        "created" to created, "expires" to expires, "cell" to cell, "sender_pub" to senderPub.hex(), "enc" to enc, "nonce" to nonce.hex(),
        "tier" to tier, "payload" to payload.hex())
}

private fun sha256(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run { parts.forEach { update(it) }; digest() }
fun calcId(senderPub: ByteArray, created: Long, nonce: ByteArray, payload: ByteArray): ByteArray =
    sha256(senderPub, created.toString().toByteArray(), nonce, sha256(payload)).copyOf(16)
fun signedBytes(e: Envelope): ByteArray = FlatJson.write(e.signedMap(), compact = true).toByteArray()

private val rnd = SecureRandom()
fun make(key: Key, type: Int, payload: ByteArray, cell: String, now: Long, tier: String = "FAMILY", enc: Int = 0,
         cfg: MeshConfig = CONFIG, maxHops: Int? = null): Envelope {
    val c = cls(type); val nonce = ByteArray(8).also { rnd.nextBytes(it) }; val mh = maxHops ?: cfg.ttlHops.getValue(c)   // [RT-1] signed
    val e = Envelope(1, calcId(key.pub, now, nonce, payload), type, PRIO.getValue(type), mh, now, now + cfg.ttlTimeH.getValue(c) * 3600L,
        cell, key.pub, enc, nonce, tier, payload, mh, ByteArray(0))
    e.sig = key.sign(signedBytes(e)); return e
}

fun encode(e: Envelope): ByteArray = FlatJson.write(e.signedMap() + mapOf("hops_left" to e.hopsLeft, "sig" to e.sig.hex()), compact = false).toByteArray()
fun decode(b: ByteArray): Envelope {
    val d = FlatJson.read(String(b, Charsets.UTF_8))
    fun l(k: String): Long = d[k] as Long
    fun s(k: String): String = d[k] as String
    return Envelope(l("v").toInt(), s("id").unhex(), l("type").toInt(), l("prio").toInt(), l("max_hops").toInt(), l("created"), l("expires"),
        s("cell"), s("sender_pub").unhex(), l("enc").toInt(), s("nonce").unhex(), s("tier"), s("payload").unhex(), l("hops_left").toInt(), s("sig").unhex())
}

/** null if OK, else the drop reason. Relays and endpoints run the same check. */
fun verify(e: Envelope, now: Long, cfg: MeshConfig = CONFIG): String? {
    try {
        if (e.v != 1) return "version"
        if (e.type !in PRIO || e.prio != PRIO[e.type]) return "prio_mismatch"                                           // [RT-2]
        if (!e.id.contentEquals(calcId(e.senderPub, e.created, e.nonce, e.payload))) return "id_mismatch"               // [RT-6]
        if (e.senderPub.size != 32 || e.sig.size != 64) return "malformed"
        val ok = Ed25519Signer().run { init(false, Ed25519PublicKeyParameters(e.senderPub, 0)); val m = signedBytes(e); update(m, 0, m.size); verifySignature(e.sig) }
        if (!ok) return "bad_signature"
    } catch (x: RuntimeException) { return "malformed" }
    val c = cls(e.type)
    if (e.maxHops > cfg.ttlHops.getValue(c)) return "max_hops_above_class"
    if (e.hopsLeft < 0 || e.hopsLeft > e.maxHops) return "hops_out_of_bounds"                                          // [RT-1]
    if (now >= e.expires) return "expired"
    if (e.created > now + cfg.clockSkewMin * 60) return "future"
    if (e.expires - e.created > cfg.ttlTimeH.getValue(c) * 3600L) return "expiry_above_class"
    if (e.tier !in TIERS) return "tier"
    return null
}

// ---------- seen cache (dedup + replay) ----------
/** Bounded LRU of ids. [RT-4] evicting an id raises a replay floor (created time); SOS exempt so a real late SOS survives. */
class Seen(val cfg: MeshConfig = CONFIG) {
    val ids = LinkedHashMap<String, Long>(); var floor = -1L
    fun contains(id: ByteArray) = id.hex() in ids
    fun checkAdd(e: Envelope): String? {
        val i = e.id.hex()
        if (i in ids) return "duplicate"
        if (cfg.seenEvictFloor && e.created <= floor && e.type != MsgType.SOS) return "replay_floor"
        ids[i] = e.created
        while (ids.size > cfg.seenMax) { val k = ids.keys.first(); floor = maxOf(floor, ids.remove(k)!!) }
        return null
    }
    fun dump(): String = buildString { append(floor); ids.forEach { (k, v) -> append('\n').append(k).append(',').append(v) } }
    companion object { fun load(s: String, cfg: MeshConfig = CONFIG) = Seen(cfg).also { o -> val ls = s.split('\n'); o.floor = ls[0].toLong()
        ls.drop(1).filter { it.isNotBlank() }.forEach { val (k, v) = it.split(','); o.ids[k] = v.toLong() } } }
}

// ---------- rate limits ----------
class Rate(val cfg: MeshConfig = CONFIG) {
    private val h = HashMap<String, ArrayDeque<Long>>()
    fun allow(e: Envelope, now: Long, known: Boolean = true, link: String? = null, gridDown: Boolean = false): Boolean {
        val c = cls(e.type)
        val (key, win, lim) = when {
            c == "sos" -> {
                if (!known && link != null && !ok("usos|$link", now, 600, cfg.rateUnknownSosPerLinkPer10Min * (if (gridDown) cfg.rateUnknownSosGridDownMult else 1))) return false
                Triple("sos|" + e.senderPub.hex(), 600L, cfg.rateSosPer10Min) }
            c in cfg.ratePerHour -> Triple(c + "|" + e.senderPub.hex(), 3600L, cfg.ratePerHour.getValue(c))
            else -> return true }
        return ok(key, now, win, lim)
    }
    private fun ok(key: String, now: Long, win: Long, lim: Int): Boolean {
        val q = h.getOrPut(key) { ArrayDeque() }
        while (q.isNotEmpty() && now - q.first() >= win) q.removeFirst()
        if (q.size >= lim) return false
        q.addLast(now); return true
    }
}

// ---------- transports ----------
/** MESH-PLAN §8 / Perseus §2b interface, identical for every radio. No routing or priority logic in adapters.
 *  [CONFLICT-1] the protocol layer chunks envelopes, so adapters carry frames. Peers are opaque ids. */
interface RadioAdapter {
    val name: String
    val cost: Double
    val maxPayload: Int
    fun isAvailable(): Boolean
    fun peersVisible(): List<String>
    fun send(frame: ByteArray, peer: String): Boolean
    /** Called by the radio when a frame arrives; hands it to the protocol core. */
    fun onReceive(frame: ByteArray, now: Long)
}

/** 0.6.88 no-fakes: a radio a drill may take down mid-send (Node.send failAfter). Only the test FakeAdapter implements it. */
interface DrillDown { var up: Boolean }
val CHAIN = listOf("BLE", "WIFI", "CELL")

// ---------- framing ----------
class Frame(val off: Int, val bytes: ByteArray)
/** Byte-range chunks: 8-byte id prefix + u32 offset + u32 total, so a message can switch radios mid-way. */
fun frames(e: Envelope, mtu: Int, offset: Int = 0, cfg: MeshConfig = CONFIG): List<Frame> {
    val blob = encode(e); val n = blob.size; val step = mtu - cfg.chunkHeaderBytes; val out = ArrayList<Frame>()
    var off = offset
    while (off < n) { val end = minOf(n, off + step)
        val f = java.nio.ByteBuffer.allocate(16 + end - off).put(e.id, 0, 8).putInt(off).putInt(n).put(blob, off, end - off).array()
        out += Frame(off, f); off += step }
    return out
}
class ParsedFrame(val tid: String, val off: Int, val total: Int, val data: ByteArray)
/** 0.6.74 (Sentinel P0-1): hard caps on what a peer's frame header may ask for. A frame outside them is dropped, never allocated. */
object FrameCaps {
    const val HEADER = 16; const val MAX_ENVELOPE = 64 * 1024; const val MAX_FRAME = MAX_ENVELOPE + HEADER
    const val MAX_PARTIALS = 64; const val MAX_PARTIAL_BYTES = 1024 * 1024
    /** Null = header is sane; else the drop reason. */
    fun check(size: Int, off: Int, total: Int): String? = when {
        size < HEADER || size > MAX_FRAME -> "frame_size"; total <= 0 || total > MAX_ENVELOPE -> "total_out_of_range"
        off < 0 || off >= total -> "offset_out_of_range"; size - HEADER > total - off -> "chunk_past_end"; else -> null }
}
fun parseFrame(f: ByteArray): ParsedFrame { require(f.size >= FrameCaps.HEADER) { "short frame" }; val b = java.nio.ByteBuffer.wrap(f); val id = ByteArray(8); b.get(id)
    return ParsedFrame(id.hex(), b.int, b.int, f.copyOfRange(16, f.size)) }

class QItem(val prio: Int, val expires: Long, val seq: Long, val e: Envelope)
private val QORDER = compareBy<QItem>({ it.prio }, { it.expires }, { it.seq })

// ---------- node / protocol core ----------
class Node(val name: String, val net: Net?, val cfg: MeshConfig = CONFIG, var mode: String = "normal", known: Collection<ByteArray> = emptyList(),
           adapterFactory: (Node) -> List<RadioAdapter>) {
    val key = Key(); val known = known.map { it.hex() }.toMutableSet()
    /** 0.6.88 no-fakes: adapters are always explicit; there is no fake default (FakeAdapter lives in mesh tests only). */
    val adapters: Map<String, RadioAdapter> = adapterFactory(this).associateBy { it.name }
    var gridDown = false; val uplinked = ArrayList<Envelope>(); var storeMax = cfg.storeMax; val warn = mutableSetOf<String>()
    var seen = Seen(cfg); val rate = Rate(cfg)
    private class Partial(val n: Int, val buf: ByteArray, val cov: BooleanArray, val t0: Long)
    private val partials = LinkedHashMap<String, Partial>()
    val partialCount get() = partials.size
    val delivered = ArrayList<Envelope>(); val dropped = ArrayList<Pair<String?, String>>()
    var queue = PriorityQueue(QORDER); private val relayed = ArrayDeque<Long>(); private val buckets = HashMap<String, Int>()
    private var localSeq = 0L
    var onDeliver: ((Envelope) -> Unit)? = null
    init { net?.add(this) }
    // ---- radio diagnostics hooks (Da Vinci SPEC §5) ----
    var clockMs: () -> Long = System::currentTimeMillis
    val stats = java.util.concurrent.ConcurrentHashMap<String, RadioStats>()
    fun statsFor(radio: String): RadioStats = stats.getOrPut(radio) { RadioStats(when (radio) { "BLE" -> TransportId.BLE; "CELL" -> TransportId.CELL
        "LORA" -> TransportId.LORA; "NEARBY" -> TransportId.NEARBY; "NFC" -> TransportId.NFC
        "WIFI_DIRECT" -> TransportId.WIFI_DIRECT   // 0.6.35 fix: Direct was filed under Wi-Fi Aware by the else branch
        else -> TransportId.WIFI_AWARE }) }        // "WIFI" (Aware) and test fakes
    @Volatile var lastSosDeliveredMs: Long? = null; @Volatile var lastSosHops: Int? = null; @Volatile var lastSosVia: String? = null

    private fun fits(n: String, size: Int) = size <= (if (n == "BLE") cfg.payloadBleMaxMessageBytes else 1_000_000_000)
    fun candidates(size: Int): List<String> { val order = cfg.selTieOrder
        return order.filter { n -> adapters[n]?.let { it.isAvailable() && it.peersVisible().isNotEmpty() } == true && fits(n, size) }
            .sortedWith(compareBy({ adapters.getValue(it).cost }, { order.indexOf(it) })) }
    /** No user choice: cheapest adapter with a visible peer that fits; prio 0-1 (life-threat) goes on every radio. */
    fun pick(e: Envelope, size: Int): List<String> {
        if (e.prio <= 1) return cfg.selTieOrder.filter { adapters[it]?.peersVisible()?.isNotEmpty() == true }
        return candidates(size).take(1)
    }
    /** failAfter = radio to k frames, then that radio goes down (handoff drill). */
    fun send(e: Envelope, failAfter: Pair<String, Int>? = null): Boolean {
        val size = encode(e).size; val radios = pick(e, size); var done = false
        if (radios.isEmpty()) { enqueue(e); return false }
        for (r0 in radios) {
            var r = r0; var off = 0; var sent = 0
            while (true) {
                val t = adapters.getValue(r); val fr = frames(e, t.maxPayload, off, cfg)
                if (fr.isEmpty()) { done = true; break }
                var ok = true
                for (f in fr) {
                    if (failAfter != null && failAfter.first == r && sent >= failAfter.second) (t as? DrillDown)?.up = false
                    val peers = t.peersVisible()
                    val st = statsFor(r); st.transferType = e.type; st.transferId = e.id.copyOf(8).hex()
                    if (!peers.all { p -> t.send(f.bytes, p).also { if (it) st.tx(f.bytes.size, clockMs()) } } || t.peersVisible().isEmpty()) { ok = false; off = f.off; break }
                    if (sent == 0 && !e.senderPub.contentEquals(key.pub)) st.relayedCount++
                    sent++
                }
                if (ok) { done = true; break }
                val nxt = candidates(0).filter { it != r }
                if (nxt.isEmpty()) { enqueue(e); break }
                r = nxt[0]                                                                  // handoff, same offsets
            }
            if (e.prio > 1) break
        }
        return done
    }
    /** 0.6.74 (Sentinel P0-1): nothing a peer sends can throw out of here; bad headers are dropped before any allocation. */
    @Synchronized fun onFrame(radio: String, f: ByteArray, now: Long) { try { onFrameChecked(radio, f, now) } catch (x: Throwable) {
        if (x is VirtualMachineError && x !is OutOfMemoryError) throw x; partials.clear(); dropped += null to "malformed"; runCatching { statsFor(radio).drop(DropReason.OTHER) } } }
    private fun onFrameChecked(radio: String, f: ByteArray, now: Long) {
        statsFor(radio).rx(f.size, clockMs())
        val pf = try { parseFrame(f) } catch (x: RuntimeException) { dropped += null to "malformed"; statsFor(radio).drop(DropReason.OTHER); return }
        FrameCaps.check(f.size, pf.off, pf.total)?.let { why -> dropped += pf.tid to why; statsFor(radio).drop(DropReason.OTHER); return }
        if (pf.tid !in partials) { expirePartials(now)
            if (partials.size >= FrameCaps.MAX_PARTIALS || partials.values.sumOf { it.n.toLong() } + pf.total > FrameCaps.MAX_PARTIAL_BYTES) {
                dropped += pf.tid to "too_many_partials"; statsFor(radio).drop(DropReason.RATE); return } }
        val p = partials.getOrPut(pf.tid) { Partial(pf.total, ByteArray(pf.total), BooleanArray(pf.total), now) }
        if (p.n != pf.total) { dropped += pf.tid to "length_mismatch"; partials.remove(pf.tid); return }
        val len = minOf(pf.data.size, maxOf(0, p.n - pf.off))
        System.arraycopy(pf.data, 0, p.buf, pf.off, len); java.util.Arrays.fill(p.cov, pf.off, pf.off + len, true)
        if (p.cov.all { it }) {                                   // every byte covered, from any mix of radios
            partials.remove(pf.tid)
            val e = try { decode(p.buf) } catch (x: Exception) { dropped += pf.tid to "malformed"; return }
            onEnvelope(e, now, radio)
        }
    }
    fun expirePartials(now: Long) { partials.entries.removeIf { (m, p) -> (now - p.t0 > cfg.reassemblyTimeoutSec).also { if (it) dropped += m to "reassembly_timeout" } } }
    fun onEnvelope(e: Envelope, now: Long, link: String? = null) {
        val why = verify(e, now, cfg) ?: seen.checkAdd(e)
        val st = link?.let { stats[it] }
        if (why != null) { dropped += e.id.hex() to why; st?.drop(dropReasonOf(why)); return }
        if (!rate.allow(e, now, e.senderPub.hex() in known, link, gridDown)) { dropped += e.id.hex() to "rate"; st?.drop(DropReason.RATE); return }
        if (e.type != MsgType.SOS) {
            val b = "${e.senderPub.hex()}|${e.type}|${e.cell}|${Math.floorDiv(e.created, cfg.collapseBucketMin * 60L)}"
            val n = (buckets[b] ?: 0) + 1; buckets[b] = n
            if (n > cfg.collapseKeep) { dropped += e.id.hex() to "collapsed"; st?.drop(DropReason.RATE); return }
        }
        delivered += e; st?.rxHops(e.maxHops - e.hopsLeft + 1)
        if (e.type == MsgType.SOS) { lastSosDeliveredMs = clockMs(); lastSosHops = e.maxHops - e.hopsLeft + 1; lastSosVia = link }
        onDeliver?.invoke(e)
        if (e.hopsLeft > 0 && budget(e, now)) enqueue(e.copy().also { it.hopsLeft = e.hopsLeft - 1 })
    }
    fun enqueue(e: Envelope) {
        queue.add(QItem(e.prio, e.expires, net?.seq() ?: ++localSeq, e))
        val sos = queue.count { it.e.type == MsgType.SOS }
        if (sos > cfg.storeSosMaxFrac * storeMax) warn += "sos_store_share_exceeded"       // warn, never evict SOS
        while (queue.size > storeMax) {                                                   // evict lowest prio, oldest; SOS kept
            val v = queue.filter { it.e.type != MsgType.SOS }.maxWithOrNull(compareBy({ it.prio }, { -it.e.created })) ?: break
            queue.remove(v); dropped += v.e.id.hex() to "store_evicted"
        }
    }
    /** Parallel uplink: runs alongside whatever peer radio is in use. */
    fun uplink(cellReachable: Boolean): Int {
        if (!cellReachable) return 0
        var n = 0; for (it in queue.toList()) { uplinked += it.e; n++ }
        delivered.filter { d -> uplinked.none { it === d } }.forEach { uplinked += it }
        return n
    }
    private fun budget(e: Envelope, now: Long): Boolean {
        if (e.prio <= 1) return true
        while (relayed.isNotEmpty() && now - relayed.first() >= 60) relayed.removeFirst()
        if (relayed.size >= cfg.budgetRelaysPerMin.getValue(mode)) return false
        relayed.addLast(now); return true
    }
    fun flush(limit: Int? = null) {
        var out = 0; val pending = queue; queue = PriorityQueue(QORDER)
        while (pending.isNotEmpty() && (limit == null || out < limit)) { send(pending.poll()!!.e); out++ }
        queue.addAll(pending)
    }
}

/** In-memory network for tests and drills. */
class Net {
    var now = 1_800_000_000L; private var s = 0L; val inbox = ArrayList<Triple<String, String, ByteArray>>(); val nodes = LinkedHashMap<String, Node>()
    var deliverHook: ((String, String, ByteArray) -> ByteArray)? = null
    fun seq() = ++s
    fun add(n: Node) = n.also { nodes[it.name] = it }
    fun deliver(peer: String, radio: String, frame: ByteArray) { inbox += Triple(peer, radio, deliverHook?.invoke(peer, radio, frame) ?: frame) }
    fun run(ns: List<Node>, rounds: Int = 20) {
        repeat(rounds) {
            val box = ArrayList(inbox); inbox.clear()
            for ((p, r, f) in box) nodes.getValue(p).adapters.getValue(r).onReceive(f, now)
            ns.forEach { it.flush() }
            if (inbox.isEmpty() && ns.all { it.queue.isEmpty() }) return
        }
    }
}

// ---------- delivery estimate ----------
/** P(delivery) over [paths] independent h-hop paths; latency = hops x per-hop latency. */
fun deliveryEstimate(hops: Int, radio: String = "BLE", paths: Int = 1, cfg: MeshConfig = CONFIG, prio: Int = 3): Pair<Double, Double> {
    val p = cfg.hopSuccess * (if (prio <= 1) 1.0 else cfg.gossipP); val one = p.pow(hops)
    return (1 - (1 - one).pow(paths)) to hops * cfg.hopLatencySec.getValue(radio)
}

/** Alert-rule parity: mesh items enter the SAME tree as internet items. [RT-7] only a feed-verified official relay is official;
 *  our envelope signature or tier alone never makes anything official. */
data class TreeSource(val official: Boolean, val tier: String)
fun treeSource(e: Envelope) = TreeSource(e.type == MsgType.ALERT_OFFICIAL_RELAY && e.feedVerified, e.tier)

/** Fast fallback chain (Perseus §3): one window per step; retries never block the chain. */
fun chainTime(found: Map<String, Boolean>, cfg: MeshConfig = CONFIG): Pair<String, Int> {
    var t = 0
    for (r in listOf("BLE", "WIFI", "CELL")) { t += cfg.selWindowSec.getValue(r); if (found[r] == true) return r to t }
    return "WIFI_STORE_FORWARD" to t
}
/** Background recheck loop: radios due a recheck (backed off on low battery, not charging). */
fun rechecksDue(last: Map<String, Long>, now: Long, batteryPct: Int = 100, charging: Boolean = true, cfg: MeshConfig = CONFIG): List<String> {
    val k = if (batteryPct < cfg.energyLowPct && !charging) cfg.energyLowBackoff else 1
    return cfg.selRecheckSec.filter { (r, iv) -> now - (last[r] ?: -1_000_000_000L) >= iv.toLong() * k }.keys.toList()
}

/** MESH-PLAN §10 energy tiers: which radios may wake for a message class. SOS / life-threat (prio 0-1) always use all awake radios. */
fun energyRadios(batteryPct: Int, charging: Boolean, prio: Int, present: List<String>): List<String> = when {
    charging || prio <= 1 -> present
    batteryPct < 5 -> emptyList()
    batteryPct < 20 -> present.filter { it == "BLE" }
    else -> present
}
