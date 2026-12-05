package com.skiiwa.bugout

/** 0.6.14 logic: ETA payload v2, share throttle, nearest-open suggestion, route progress, speed gate, engine lock, logs. */

/** Family ETA as numbers (schema v2). Receivers format in their own units. Old phones read only lat/lng ("lat,lng" v1 also parsed). */
data class EtaPayload(val lat: Double, val lng: Double, val etaMin: Double?, val src: String?, val etaAt: Long?, val schemaVersion: Int = SCHEMA) {
    companion object {
        const val SCHEMA = 2
        fun encode(p: EtaPayload): String = org.json.JSONObject().apply {
            put("schemaVersion", p.schemaVersion); put("lat", p.lat); put("lng", p.lng)
            p.etaMin?.let { put("etaMin", Math.round(it)) }; p.src?.let { put("src", it) }; p.etaAt?.let { put("etaAt", it) } }.toString()
        /** Accepts v2 JSON (unknown fields ignored) and the v1 "lat,lng" string. Null if unreadable. */
        fun decode(s: String): EtaPayload? = runCatching {
            val t = s.trim()
            if (t.startsWith("{")) { val o = org.json.JSONObject(t)
                EtaPayload(o.getDouble("lat"), o.getDouble("lng"), if (o.has("etaMin")) o.getDouble("etaMin") else null,
                    o.optString("src").ifEmpty { null }, if (o.has("etaAt")) o.getLong("etaAt") else null, o.optInt("schemaVersion", 1)) }
            else { val (a, b) = t.substringBefore('|').split(",").map { it.trim().toDouble() }; EtaPayload(a, b, null, null, null, 1) } }.getOrNull()
    }
}

/** Numeric trip ETA: minutes + source (avg = your GPS average, engine = routing engine scaled to remaining). */
data class EtaNum(val min: Double, val src: String)
object EtaCalc {
    fun of(remainingKm: Double?, totalKm: Double?, avgMps: Double?, engineMin: Double?): EtaNum? = when {
        remainingKm != null && avgMps != null && avgMps > 0 -> EtaNum(TripEta.minutes(remainingKm, avgMps), "avg")
        engineMin != null && engineMin < Double.MAX_VALUE -> EtaNum(if (remainingKm != null && totalKm != null && totalKm > 0) engineMin * (remainingKm / totalKm).coerceIn(0.0, 1.0) else engineMin, "engine")
        else -> null }
    fun label(e: EtaNum?) = e?.let { "~" + TripEta.dur(it.min) + if (it.src == "avg") " moving (your avg)" else " (route ETA)" }
}

/** Send family location/ETA only after 30 s, a 150 m move, or an ETA change over 10%. */
/** 0.6.15 item 14: defaults come from Settings (stored metric, shown in miles/feet). */
class ShareThrottle(val minMs: Long = (Tunables.shareMinS * 1000).toLong(), val minM: Double = Tunables.shareMinM, val etaFrac: Double = Tunables.shareEtaFrac) {
    private var lastAt: LatLon? = null; private var lastMs = 0L; private var lastEta: Double? = null
    fun should(at: LatLon, nowMs: Long, etaMin: Double?): Boolean {
        val p = lastAt
        val ok = p == null || nowMs - lastMs >= minMs || haversineKm(p, at) * 1000 >= minM ||
            (etaMin != null && (lastEta == null || kotlin.math.abs(etaMin - lastEta!!) > etaFrac * lastEta!!.coerceAtLeast(1.0)))
        if (ok) { lastAt = at; lastMs = nowMs; lastEta = etaMin }
        return ok }
}

/** Remaining distance along a route: project the fix onto the polyline, sum what is still ahead. */
object RouteProgress {
    fun remainingKm(path: List<LatLon>, at: LatLon?): Double? {
        if (path.size < 2) return null
        if (at == null) return (1 until path.size).sumOf { haversineKm(path[it - 1], path[it]) }
        var best = Double.MAX_VALUE; var bi = 0; var bt = 0.0
        val k = kotlin.math.cos(Math.toRadians(at.lat))
        for (i in 1 until path.size) { val a = path[i - 1]; val b = path[i]
            val dx = (b.lng - a.lng) * k; val dy = b.lat - a.lat; val l2 = dx * dx + dy * dy
            val t = if (l2 == 0.0) 0.0 else (((at.lng - a.lng) * k * dx + (at.lat - a.lat) * dy) / l2).coerceIn(0.0, 1.0)
            val px = a.lng + (b.lng - a.lng) * t; val py = a.lat + dy * t
            val d = haversineKm(at, LatLon(py, px)); if (d < best) { best = d; bi = i; bt = t } }
        val a = path[bi - 1]; val b = path[bi]
        return haversineKm(a, b) * (1 - bt) + (bi + 1 until path.size).sumOf { haversineKm(path[it - 1], path[it]) } }
}

/** Live speed only from a fix under 10 s old; otherwise "—". */
/** 0.6.15 item 13: cutoff is a Setting (Tunables.liveSpeedMaxAgeS, starting value 10 s). */
object SpeedGate { val MAX_AGE_MS get() = (Tunables.liveSpeedMaxAgeS * 1000).toLong()
    fun live(f: GpsFix?, nowMs: Long): Double? = f?.takeIf { nowMs - it.timeMs < MAX_AGE_MS }?.speedMps }

/** Nearest non-CLOSED venue of the same kind as the destination. Suggestion only; never switches. */
object NearestOpen {
    data class Alt(val h: Hotspot, val km: Double)
    fun find(hot: List<Hotspot>, destLabel: String, destAt: LatLon, cats: Set<String>? = null): Alt? {
        if (!ClosedPolicy.isClosed(destLabel)) return null
        val place = ClosedPolicy.place(destLabel)
        val cat = cats ?: hot.firstOrNull { ClosedPolicy.place(it.name) == place || it.name.startsWith(place) }?.let { setOf(it.cat) }
        return hot.filter { !ClosedPolicy.isClosed(it.name) && !it.name.startsWith(place) && (cat == null || it.cat in cat) }
            .minByOrNull { haversineKm(destAt, it.at) }?.let { Alt(it, haversineKm(destAt, it.at)) } }
    fun label(a: Alt) = "Nearest open: ${a.h.name.substringBefore(" (")} · ${Us.dist(a.km)}"
}

/** Engine lock: a cancelled (interrupted) caller gets [default], never a crash. Generation tags drop superseded results. */
class EngineLock {
    private val lock = java.util.concurrent.locks.ReentrantLock()
    fun <T> run(default: T, f: () -> T): T = try { lock.lockInterruptibly()
        try { if (Thread.currentThread().isInterrupted) throw InterruptedException("stale request"); f() } finally { lock.unlock() }
    } catch (e: InterruptedException) { Thread.currentThread().interrupt(); default }
}
/** 0.6.15 item 17: AtomicLong so two simultaneous next() calls never share a generation. */
object RouteGen { private val g = java.util.concurrent.atomic.AtomicLong(0); val current get() = g.get(); fun next() = g.incrementAndGet(); fun stale(x: Long) = x != g.get() }

/** Venue labels / family plans / BugOutVenue payloads: logcat only in debug builds. */
object BLog { var enabled = BuildConfig.DEBUG
    fun i(tag: String, msg: () -> String) { if (enabled) android.util.Log.i(tag, msg()) } }

/** TODO(PR #1 B1): seal family location deltas to the family key. Not in 0.6.14 (Helios). */
object FamilySeal
