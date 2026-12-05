package com.skiiwa.bugout

import org.json.JSONObject

/**
 * 0.6.58 (Da Vinci nav-sheet r3 §Speed-limit sign; source confirmed by Yard Software): TomTom Snap to Roads (speed limit per
 * matched segment) while moving; Reverse Geocode returnSpeedLimit=true as the single-point fallback. Cached per road segment,
 * re-queried only off the cached segment, lightly rate-limited, daily cap. NEVER invents a limit: null = sign shows "—".
 * Key: runtime Traffic key (Keystore) or, debug builds only, BuildConfig.TOMTOM_KEY from untracked local config. Never logged.
 */
object SpeedLimitApi {
    const val MIN_GAP_MS = 8_000L; const val DAILY_CAP = 2_000; const val ON_SEGMENT_M = 25.0
    private const val SNAP = "https://api.tomtom.com/snapToRoads/1"
    private const val FIELDS = "{projectedPoints{type,geometry{type,coordinates},properties{routeIndex}},route{type,geometry{type,coordinates},properties{id,speedLimits{value,unit,type}}}}"
    fun snapUrl(key: String, pts: List<LatLon>) = SNAP + "?key=" + enc(key) + "&points=" + enc(pts.joinToString(";") { "%.6f,%.6f".format(java.util.Locale.US, it.lng, it.lat) }) +
        "&fields=" + enc(FIELDS) + "&vehicleType=PassengerCar&measurementSystem=imperial"
    fun reverseUrl(key: String, p: LatLon) = "https://api.tomtom.com/search/2/reverseGeocode/%.6f,%.6f.json".format(java.util.Locale.US, p.lat, p.lng) +
        "?returnSpeedLimit=true&key=" + enc(key)
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

    data class Seg(val id: String, val path: List<LatLon>, val mph: Int?)
    fun toMph(v: Double, unit: String) = if (unit.lowercase().startsWith("k")) Math.round(v * 0.621371).toInt() else Math.round(v).toInt()
    /** Segment the LAST point was matched to (projectedPoints routeIndex), with its limit or null. */
    fun parseSnap(json: String): Seg? = runCatching {
        val o = JSONObject(json); val route = o.getJSONArray("route"); if (route.length() == 0) return null
        val pp = o.optJSONArray("projectedPoints"); val idx = pp?.let { it.optJSONObject(it.length() - 1)?.optJSONObject("properties")?.optInt("routeIndex", -1) } ?: -1
        val f = route.getJSONObject(if (idx in 0 until route.length()) idx else route.length() - 1); val pr = f.getJSONObject("properties")
        val c = f.getJSONObject("geometry").getJSONArray("coordinates")
        val path = (0 until c.length()).map { c.getJSONArray(it).let { a -> LatLon(a.getDouble(1), a.getDouble(0)) } }
        val sl = pr.optJSONObject("speedLimits")
        val mph = sl?.takeIf { it.has("value") }?.let { toMph(it.getDouble("value"), it.optString("unit", "mph")) }?.takeIf { it in 5..90 }
        Seg(pr.optString("id", "?"), path, mph) }.getOrNull()
    /** 0.6.60 debug log line: the raw TomTom fields only (never the URL or key). */
    fun rawSnap(json: String?): String = runCatching { val o = JSONObject(json!!); val r = o.getJSONArray("route")
        val pp = o.optJSONArray("projectedPoints"); val idx = pp?.let { it.optJSONObject(it.length() - 1)?.optJSONObject("properties")?.optInt("routeIndex", -1) } ?: -1
        val f = r.getJSONObject(if (idx in 0 until r.length()) idx else r.length() - 1).getJSONObject("properties")
        "snap segs=${r.length()} seg=${f.optString("id")} speedLimits=${f.optJSONObject("speedLimits")}" }.getOrElse { "snap none" }
    fun rawReverse(json: String?): String = runCatching { val a = JSONObject(json!!).getJSONArray("addresses").getJSONObject(0)
        "reverse speedLimit=${a.getJSONObject("address").optString("speedLimit")} street=${a.getJSONObject("address").optString("streetName")} roadUse=${a.optJSONArray("roadUse")}" }.getOrElse { "reverse none" }
    /** "30.00MPH" / "50.00KPH" → mph, else null. */
    fun parseReverse(json: String): Int? = runCatching {
        val s = JSONObject(json).getJSONArray("addresses").getJSONObject(0).getJSONObject("address").optString("speedLimit", "")
        Regex("([0-9.]+)\\s*(MPH|KPH|KMH)", RegexOption.IGNORE_CASE).find(s)?.let { m -> toMph(m.groupValues[1].toDouble(), m.groupValues[2]) }?.takeIf { it in 5..90 } }.getOrNull()
}

/** Cache + rate limiter (pure; network injected). */
class SpeedLimitCache(private val get: (String) -> String?, private val now: () -> Long = System::currentTimeMillis, private val log: (String) -> Unit = {}) {
    private val segs = ArrayList<SpeedLimitApi.Seg>(); private var lastReq = -SpeedLimitApi.MIN_GAP_MS; private var day = -1L; private var count = 0
    var current: SpeedLimitApi.Seg? = null; private set
    var requests = 0; private set
    /** 0.6.90 #4: what the last [limit] call learned. SKIP = nothing new (rate limit, no key, network): never a reason to hide. */
    enum class Kind { LIMIT, NO_LIMIT, OFF_ROAD, SKIP }
    var lastKind = Kind.SKIP; private set
    private val hold = LimitHold()
    /** 0.6.90 #4 (Chris drive: the limit sign flickered to "—"): the limit to SHOW. Holds the last valid limit through rate-limit
     *  gaps, null-maxspeed segments and service-road map-match flips; hides only when truly off-road ([LimitHold]). */
    @Synchronized fun held(key: String, trail: List<LatLon>): Int? { val m = limit(key, trail); return hold.update(m, lastKind, now()) }
    private fun near(s: SpeedLimitApi.Seg, p: LatLon) = s.path.zipWithNext().any { (a, b) -> segDistM(a, b, p) <= SpeedLimitApi.ON_SEGMENT_M } ||
        (s.path.size == 1 && haversineKm(s.path[0], p) * 1000 <= SpeedLimitApi.ON_SEGMENT_M)
    private fun allowed(): Boolean { val t = now(); val d = t / 86_400_000L; if (d != day) { day = d; count = 0 }
        if (t - lastReq < SpeedLimitApi.MIN_GAP_MS || count >= SpeedLimitApi.DAILY_CAP) return false; lastReq = t; count++; requests++; return true }
    /** Limit in mph for the newest point, or null ("—"). [trail] = recent points, oldest first. */
    @Synchronized fun limit(key: String, trail: List<LatLon>): Int? {   // 0.6.66 (Skippy #1): one caller at a time (no CME on segs)
        val p = trail.lastOrNull() ?: return null
        current?.takeIf { near(it, p) }?.let { lastKind = if (it.mph != null) Kind.LIMIT else Kind.NO_LIMIT; return it.mph }
        segs.lastOrNull { near(it, p) }?.let { current = it; lastKind = if (it.mph != null) Kind.LIMIT else Kind.NO_LIMIT; return it.mph }
        if (key.isEmpty() || !allowed()) { current = null; lastKind = Kind.SKIP; return null }
        val sj = if (trail.size >= 2) get(SpeedLimitApi.snapUrl(key, trail.takeLast(5))) else null
        val seg = sj?.let { SpeedLimitApi.parseSnap(it) }; if (trail.size >= 2) log(SpeedLimitApi.rawSnap(sj))
        val rj = if (seg?.mph != null) null else get(SpeedLimitApi.reverseUrl(key, p)); if (seg?.mph == null) log(SpeedLimitApi.rawReverse(rj))
        val s = if (seg?.mph != null) seg else rj?.let { SpeedLimitApi.parseReverse(it) }
            ?.let { SpeedLimitApi.Seg(seg?.id ?: "rg", seg?.path?.takeIf { it.size > 1 } ?: listOf(p), it) } ?: seg
        if (s != null) { segs.add(s); if (segs.size > 200) segs.removeAt(0) }
        lastKind = when { s?.mph != null -> Kind.LIMIT; s != null -> Kind.NO_LIMIT; sj != null && seg == null -> Kind.OFF_ROAD; else -> Kind.SKIP }
        current = s; return s?.mph }
    companion object {
        fun segDistM(a: LatLon, b: LatLon, p: LatLon): Double { val k = Math.cos(Math.toRadians(a.lat))
            val ax = a.lng * k; val bx = b.lng * k; val px = p.lng * k; val dx = bx - ax; val dy = b.lat - a.lat
            val t = if (dx == 0.0 && dy == 0.0) 0.0 else (((px - ax) * dx + (p.lat - a.lat) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
            return haversineKm(LatLon(a.lat + dy * t, a.lng + (b.lng - a.lng) * t), p) * 1000 }
    }
}

/** 0.6.90 #4: shown limit = the last valid one; cleared only after off-road answers for [OFF_ROAD_MS] (two TomTom answers at the 8 s gap). */
class LimitHold(private val offRoadMs: Long = OFF_ROAD_MS) {
    var shown: Int? = null; private set; private var offSince: Long? = null
    fun update(mph: Int?, kind: SpeedLimitCache.Kind, nowMs: Long): Int? { when (kind) {
        SpeedLimitCache.Kind.LIMIT -> { shown = mph; offSince = null }
        SpeedLimitCache.Kind.NO_LIMIT -> offSince = null
        SpeedLimitCache.Kind.OFF_ROAD -> { val s = offSince ?: nowMs.also { offSince = it }; if (nowMs - s >= offRoadMs) shown = null }
        SpeedLimitCache.Kind.SKIP -> Unit }
        return shown }
    companion object { const val OFF_ROAD_MS = 8_000L }
}

/** GPS ground speed smoothed over a 2 s window (moving average). Null = "—" (no speed / poor accuracy / stale). */
class SpeedSmoother(private val windowMs: Long = 2_000) {
    private val s = ArrayDeque<Pair<Long, Double>>()
    /** 0.6.66 (Skippy #4): a poor-accuracy fix is skipped (not a reason to drop the speed); no speed at all still clears. */
    fun add(tMs: Long, mps: Double?, ok: Boolean) { if (!ok) return; if (mps == null || mps < 0) { s.clear(); return }
        s.addLast(tMs to mps); while (s.isNotEmpty() && tMs - s.first().first > windowMs) s.removeFirst() }
    fun mph(nowMs: Long): Double? { if (s.isEmpty() || nowMs - s.last().first > windowMs * 2) return null; return s.sumOf { it.second } / s.size * 2.236936 }
}

object SpeedSign {
    const val AMBER = 0xFFE69F00
    /** 0.6.64: one empty-state dash for every missing number (drawn by EmptyDash), and the over-limit text cue on every theme. */
    const val EMPTY = "—"; const val EMPTY_ALPHA = 0.55f; const val OVER_LABEL = "▲ OVER"
    fun limitText(l: Int?) = l?.toString() ?: EMPTY
    fun speedText(mph: Double?) = mph?.let { Math.round(it).toString() } ?: EMPTY
    fun avgText(avgMph: Double?) = avgMph?.let { "avg %.1f".format(it) } ?: ""
    /** 0.6.63 (Da Vinci b2): second line "mph · avg 30.0"; just the unit when not moving. Over 14 chars the decimal goes, never "avg". */
    /** 0.6.64: on the Moto G "mph · avg 26.8" (14 chars) clipped at 14sp in the 96 dp text width, so the decimal goes at 14+ ("mph · avg 27"). */
    const val LINE2_MAX = 13
    fun line2(unit: String, avgMph: Double?): String { if (avgMph == null) return unit
        val full = "$unit · avg %.1f".format(avgMph); return if (full.length <= LINE2_MAX) full else "$unit · avg %.0f".format(avgMph) }
    fun over(mph: Double?, limit: Int?, onFoot: Boolean) = !onFoot && mph != null && limit != null && Math.round(mph) > limit
    /** 0.6.66 (Skippy #19): OVER hysteresis against GPS noise: on at limit + [OVER_ON] (+1 never flags), off at or under the limit. */
    const val OVER_ON = 2
    class OverLatch { var on = false; private set
        fun update(mph: Double?, limit: Int?, onFoot: Boolean): Boolean { if (onFoot || mph == null || limit == null) { on = false; return false }
            val v = Math.round(mph); if (!on && v >= limit + OVER_ON) on = true else if (on && v <= limit) on = false; return on } }
}
