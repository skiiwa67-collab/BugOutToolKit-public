package com.skiiwa.bugout

import android.content.Context
import com.skiiwa.bugout.mesh.PairLog
import java.io.File

/** One send or receive, kept on disk per device. [mac] is the device KEY (salted hash, never the raw address on disk).
 *  [ms] = elapsed; [result] "ok", "ok (est.)" or "failed"; [raw] = the platform's own error text (diagnostics only). [bps] = measured rate. */
data class Xfer(val mac: String, val out: Boolean, val file: String, val bytes: Long, val ms: Long, val ts: Long, val result: String, val via: String,
                val raw: String = "", val bps: Double? = null) {
    val ok get() = result.startsWith("ok")
}

/** 0.6.53: transfer history v2 (Perseus/Saxon/tinkabot). Versioned file (transfers.v2.tsv, header "#bugout-transfers v2"), salted MAC hash,
 *  line cap + retention (default 30 days, Settings), read off the main thread, torn/short rows tolerated, nothing logged while Keep is off. */
object Transfers {
    const val FILE = "transfers.v2.tsv"; const val OLD_FILE = "transfers.tsv"; const val HEADER = "#bugout-transfers v2"; const val PREF = "keepTransferHistory"
    const val PREF_DAYS = "transferRetentionDays"; const val DEFAULT_DAYS = 30; const val MAX_ROWS = 500
    const val FAIL_TEXT = "Transfer failed: connection dropped. Retry"
    // ---- pure helpers (unit-tested) ----
    fun mbps(bytes: Long, ms: Long): Double? = if (ms <= 0 || bytes <= 0) null else bytes / 1e6 / (ms / 1000.0)
    fun size(bytes: Long): String = when { bytes < 1000 -> "$bytes B"; bytes < 1_000_000 -> "%.1f KB".format(bytes / 1e3); else -> "%.1f MB".format(bytes / 1e6) }
    fun secs(ms: Long): String = if (ms < 10_000) "%.1f s".format(ms / 1000.0) else "${ms / 1000} s"
    fun speed(v: Double?): String = when { v == null -> "—"; v >= 0.1 -> "%.2f MB/s".format(v); v * 1000 >= 1 -> "%.0f KB/s".format(v * 1000); else -> "%.0f B/s".format(v * 1e6) }
    fun rateOf(x: Xfer): Double? = x.bps?.takeIf { it > 0 && !it.isNaN() } ?: mbps(x.bytes, x.ms)?.times(1e6)
    /** "1.2 MB in 8.4 s · 0.14 MB/s" (+ "est." when the time is only the Bluetooth link span). */
    fun readout(x: Xfer): String = "${size(x.bytes)} in ${secs(x.ms)} · ${speed(rateOf(x)?.div(1e6))}" + if (x.result == "ok (est.)") " (est.)" else ""
    /** Plain text for the UI; the raw platform text stays in [Xfer.raw] / diagnostics. */
    fun plain(x: Xfer): String = if (x.ok) readout(x) else FAIL_TEXT
    /** History row: direction + to/from, size, speed, time, via. */
    fun line(x: Xfer, peer: String = "", clock: (Long) -> String): String = (if (x.out) "↑ to" else "↓ from") + (if (peer.isNotEmpty()) " $peer" else "") + " · " + x.file + " · " + (if (x.ok) readout(x) else "failed (connection dropped)") + " · " + clock(x.ts) + " · " + x.via
    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
    fun encode(x: Xfer) = listOf(x.mac, if (x.out) "out" else "in", clean(x.file), x.bytes, x.ms, x.ts, clean(x.result), clean(x.via), clean(x.raw), x.bps?.toString() ?: "").joinToString("\t")
    /** Tolerant: 8 fields (v1) or 10 (v2); a torn last line (bad numbers / missing fields) is dropped. */
    fun decode(s: String): Xfer? = s.split('\t').takeIf { it.size >= 8 && !s.startsWith("#") }?.let { p -> runCatching {
        Xfer(p[0], p[1] == "out", p[2], p[3].toLong(), p[4].toLong(), p[5].toLong(), p[6], p[7], p.getOrNull(8).orEmpty(), p.getOrNull(9)?.toDoubleOrNull()) }.getOrNull() }
    /** OBEX verdict from the link span: a link that drops within 1.5 s of coming up = rejected / dropped; longer = delivered (estimate). */
    const val OBEX_MIN_LINK_MS = 1500L
    fun obexDelivered(linkMs: Long) = linkMs >= OBEX_MIN_LINK_MS
    fun norm(mac: String) = mac.trim().uppercase()
    /** Salted SHA-256 (first 16 hex) of the uppercase MAC: the on-disk device key. */
    fun hash(mac: String, salt: String): String = java.security.MessageDigest.getInstance("SHA-256").digest((salt + norm(mac)).toByteArray())
        .joinToString("") { "%02x".format(it) }.take(16)
    @Volatile var salt = ""; private set
    fun key(mac: String) = hash(mac, salt)
    /** Newest first for one device. */
    fun forMac(all: List<Xfer>, mac: String?) = if (mac == null) emptyList() else key(mac).let { k -> all.filter { it.mac == k }.sortedByDescending { it.ts } }
    /** Last measured rate (bytes/s) for a device, from history: fills the card and the map label after a restart. */
    fun lastRate(all: List<Xfer>, mac: String?): Double? = forMac(all, mac).firstOrNull { it.ok }?.let { rateOf(it) }
    /** Retention + cap: drop rows older than [days] (0 = keep forever), then keep the newest [max]. */
    fun prune(xs: List<Xfer>, now: Long, days: Int, max: Int = MAX_ROWS): List<Xfer> = xs.filter { days <= 0 || now - it.ts <= days * 86_400_000L }.sortedBy { it.ts }.takeLast(max)
    /** v1 row (raw MAC, raw error) → v2 (hashed key, plain result, raw kept for diagnostics). */
    fun migrate(x: Xfer, salt: String): Xfer = if (x.mac.contains(':')) x.copy(mac = hash(x.mac, salt), result = if (x.ok) x.result else "failed",
        raw = if (x.ok) x.raw else x.result.removePrefix("failed: ")) else x

    // ---- runtime ----
    @Volatile var keep = true; private set
    @Volatile var days = DEFAULT_DAYS; private set
    private val list = java.util.concurrent.CopyOnWriteArrayList<Xfer>()
    @Volatile private var file: File? = null
    val all: List<Xfer> get() = list
    @Synchronized fun init(c: Context) { if (file != null) return
        val p = c.getSharedPreferences("mesh", 0); keep = p.getBoolean(PREF, true); days = p.getInt(PREF_DAYS, DEFAULT_DAYS)
        salt = p.getString("transferSalt", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("transferSalt", it).apply() }
        val dir = c.applicationContext.filesDir; val f = File(dir, FILE); file = f
        Thread { runCatching { val old = File(dir, OLD_FILE)
            val rows = (if (f.exists()) f.readLines().mapNotNull { decode(it) } else emptyList()) + (if (old.exists()) old.readLines().mapNotNull { decode(it)?.let { x -> migrate(x, salt) } } else emptyList())
            val kept = prune(rows, System.currentTimeMillis(), days); list.addAll(0, kept)
            rewrite(); old.delete() }; BtPair.bump() }.apply { isDaemon = true; name = "transfers-load" }.start() }
    @Synchronized private fun rewrite() { runCatching { file?.writeText(HEADER + "\n" + list.joinToString("") { encode(it) + "\n" }) } }
    fun setKeep(c: Context, on: Boolean) { init(c); keep = on; c.getSharedPreferences("mesh", 0).edit().putBoolean(PREF, on).apply(); BtPair.bump() }
    @Synchronized fun setDays(c: Context, d: Int) { init(c); days = d; c.getSharedPreferences("mesh", 0).edit().putInt(PREF_DAYS, d).apply()
        val k = prune(list, System.currentTimeMillis(), d); list.clear(); list.addAll(k); rewrite(); BtPair.bump() }
    @Synchronized fun clear(c: Context) { init(c); list.clear(); file?.delete(); BtPair.bump() }
    /** Record one finished transfer. Keep OFF = nothing saved and nothing logged (only the in-memory rate for this session's map). */
    @Synchronized fun add(c: Context, x0: Xfer) { init(c); val mac = norm(x0.mac); live.remove(mac)
        val x = x0.copy(mac = key(mac), bps = x0.bps ?: (if (x0.ok) mbps(x0.bytes, x0.ms)?.times(1e6) else null))
        if (x.ok) x.bps?.let { BtPair.rates[mac] = it }
        if (!keep) { BtPair.bump(); return }
        PairLog.add(System.currentTimeMillis(), (if (x.out) "Sent " else "Received ") + x.file + ": " + plain(x) + (if (x.raw.isNotEmpty()) " [${x.raw}]" else ""))
        list += x
        if (list.size > MAX_ROWS) { val k = prune(list, System.currentTimeMillis(), days); list.clear(); list.addAll(k); rewrite() }
        else runCatching { val f = file; if (f != null) { if (!f.exists()) f.writeText(HEADER + "\n"); f.appendText(encode(x) + "\n") } }
        BtPair.bump() }

    /** Transfers in progress per (uppercase) MAC: direction, bytes, start. In memory only. */
    data class Live(val out: Boolean, val bytes: Long, val startMs: Long)
    val live = java.util.concurrent.ConcurrentHashMap<String, Live>()
    fun liveFor(mac: String?) = mac?.let { live[norm(it)] }
    fun start(mac: String?, out: Boolean, bytes: Long) { if (mac != null) { live[norm(mac)] = Live(out, bytes, System.currentTimeMillis()); BtPair.bump() } }
}
