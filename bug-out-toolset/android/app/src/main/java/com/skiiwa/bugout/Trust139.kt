package com.skiiwa.bugout

import java.io.File
import java.security.MessageDigest

/**
 * vc139 Sentinel peer trust design, wired in:
 *  1. Default deny: UNKNOWN can't be a send/receive/relay target; only TRUSTED shows as a send target; BLOCKED is dropped silently.
 *  2. Pair in person: TRUSTED is only set after the SAS was confirmed on BOTH phones (WifiNet128.sasGate).
 *  3. Pinned keys: trust is keyed by the peer's long-term identity public key (never MAC or name). If a peer id shows up with a
 *     different key, that peer drops to UNKNOWN with "re-pair needed"; there is no silent re-trust.
 *  4. Each send shows the pinned name + a short fingerprint.
 *  5. Pairing attempts are rate-limited; nothing here logs peer identifiers.
 *  6. setTrust persists (app-private file, survives restart).
 */
object Trust139 {
    const val REPAIR = "Re-pair needed: this device's key changed."
    const val MAX_PAIR_TRIES = 5; const val PAIR_WINDOW_MS = 10 * 60_000L
    data class Rec(val key: String, val name: String, val state: TrustState)
    private val recs = LinkedHashMap<String, Rec>()            // fingerprint(hex key) -> rec
    private val bound = LinkedHashMap<String, String>()        // peer id -> pinned key hex
    private val repair = HashSet<String>()                     // peer ids whose key changed
    private val tries = ArrayDeque<Long>()
    private var file: File? = null

    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    /** Short fingerprint shown beside the pinned name, e.g. "3F2A-91C0". */
    fun fingerprint(key: ByteArray): String { val d = MessageDigest.getInstance("SHA-256").digest(key)
        return hex(d.copyOf(4)).uppercase().chunked(4).joinToString("-") }

    @Synchronized fun init(f: File) { file = f; recs.clear(); bound.clear(); repair.clear(); tries.clear()
        runCatching { val j = org.json.JSONObject(f.readText())
            j.optJSONArray("r")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i)
                recs[o.getString("k")] = Rec(o.getString("k"), o.getString("n"), TrustState.valueOf(o.getString("s"))) } }
            j.optJSONObject("b")?.let { b -> b.keys().forEach { bound[it] = b.getString(it) } }
            j.optJSONArray("x")?.let { a -> for (i in 0 until a.length()) repair += a.getString(i) } } }
    private fun save() { val f = file ?: return
        val j = org.json.JSONObject().put("r", org.json.JSONArray(recs.values.map { org.json.JSONObject().put("k", it.key).put("n", it.name).put("s", it.state.name) }))
            .put("b", org.json.JSONObject(bound as Map<*, *>)).put("x", org.json.JSONArray(repair.toList()))
        val tmp = File(f.path + ".tmp"); tmp.writeText(j.toString()); if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) } }

    /** A peer id was seen presenting [key]. A changed key never inherits trust. */
    @Synchronized fun observe(id: PeerId, key: ByteArray) { val k = hex(key); val old = bound[id.hex]
        if (old != null && old != k) { repair += id.hex; bound[id.hex] = k; save() } else if (old == null) { bound[id.hex] = k; save() } }
    @Synchronized fun needsRepair(id: PeerId) = id.hex in repair
    @Synchronized fun stateOfKey(key: ByteArray): TrustState = recs[hex(key)]?.state ?: TrustState.UNKNOWN
    @Synchronized fun state(id: PeerId): TrustState { if (id.hex in repair) return TrustState.UNKNOWN
        val k = bound[id.hex] ?: return TrustState.UNKNOWN; return recs[k]?.state ?: TrustState.UNKNOWN }
    /** Default deny. */
    fun canSend(id: PeerId) = state(id) == TrustState.TRUSTED
    fun canReceiveFrom(id: PeerId) = state(id) == TrustState.TRUSTED
    fun dropSilently(id: PeerId) = state(id) == TrustState.BLOCKED
    fun sendTargets(ids: List<PeerId>) = ids.filter { canSend(it) }

    /** Rate limit on pairing attempts (in-person SAS). */
    @Synchronized fun pairAllowed(now: Long): Boolean { while (tries.isNotEmpty() && now - tries.first() > PAIR_WINDOW_MS) tries.removeFirst()
        if (tries.size >= MAX_PAIR_TRIES) return false; tries.addLast(now); return true }
    /** TRUSTED only when the SAS matched on both phones; re-pairing clears "re-pair needed". */
    @Synchronized fun pair(id: PeerId, key: ByteArray, name: String, sasBothConfirmed: Boolean): Boolean { if (!sasBothConfirmed) return false
        val k = hex(key); bound[id.hex] = k; repair -= id.hex; recs[k] = Rec(k, name, TrustState.TRUSTED); save(); return true }
    /** Persisted set. Can't promote to TRUSTED here (that needs [pair]); BLOCKED / UNKNOWN always allowed. */
    @Synchronized fun set(id: PeerId, t: TrustState): Boolean { val k = bound[id.hex] ?: return false
        if (t == TrustState.TRUSTED && (recs[k]?.state != TrustState.TRUSTED || id.hex in repair)) return false
        recs[k] = Rec(k, recs[k]?.name ?: "", t); save(); return true }
    /** Send confirmation line: pinned name + short fingerprint, or null if not a trusted target. */
    @Synchronized fun confirmLine(id: PeerId): String? { if (!canSend(id)) return null; val k = bound[id.hex] ?: return null
        val r = recs[k] ?: return null; return "Send to ${r.name.ifBlank { "paired device" }} · ${fingerprint(k.chunked(2).map { it.toInt(16).toByte() }.toByteArray())}" }
}
