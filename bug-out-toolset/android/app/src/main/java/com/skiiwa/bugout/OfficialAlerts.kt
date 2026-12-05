package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject

/*
 * 0.6.92 first-alert fix (Ada, Oct 27 2026; Saxon gate v1 + v1.1, Da Vinci alert UI v1.1, FDS dedupe/area, Skippy FA matrix).
 * Official CAP alerts (NWS + IPAWS) are matched to WHERE Chris is (or his live route), keyed by event (VTEC, then the CAP
 * references chain, then sender|id), and remembered on disk so a restart never re-alerts. One notification per event,
 * updated in place, re-alerted only on a rise (label, level, where, damage threat), cancelled when the event ends.
 * Severity is never a filter; an alert whose area can't be checked counts as covering (never suppress a real alert for his area).
 */

/** Settings (warned outside the usual range, never clamped). */
object AlertTuning {
    /** A fix younger than this is "Here"; older = "Here (as of 3:10 AM)" (Saxon A1). */
    var alertFixFreshMin = 15.0; set(v) { field = v; Tunables.warnRange("alertFixFreshMin", v, 2.0, 60.0) }
    /** 0.6.93: WITHDRAWN (alert v1.2 §2). The route corridor is AlertCorridor (speed-scaled, by tier); these two are no longer read. */
    var alertCorridorMi = 1.0; set(v) { field = v; Tunables.warnRange("alertCorridorMi", v, 0.25, 5.0) }
    var warningCorridorMinMi = 1.0
    /** Local "Here" buffer around the position for items from an area (route) query (~400 m). */
    var hereBufferMi = 0.25; set(v) { field = v; Tunables.warnRange("alertHereBufferMi", v, 0.1, 2.0) }
    /** Offline only: a cached alert ends at ends + grace (server time). A fresh fetch decides otherwise. */
    var endGraceMin = 10.0
    var endedKeepDays = 7.0
    /** A fix older than this while moving faster than movingMps is not "fresh" (Saxon A1 note). */
    var movingStaleMin = 5.0; var movingMps = 2.24
    var routeSampleMi = 10.0; var routeMaxSamples = 40; var pointsLookupsPerCycle = 8
    /** C5: an IPAWS code and the matching NWS event within this window are one alert. */
    var mergeWindowMin = 30.0
}

/** P-VTEC: /k.aaa.cccc.pp.s.####.yymmddThhmmZ-yymmddThhmmZ/ (NWSI 10-1703). Key = office.phen.sig.ETN. */
data class Vtec(val k: Char, val action: String, val office: String, val phen: String, val sig: Char, val etn: String, val beginMs: Long?, val endMs: Long?) {
    val key get() = "$office.$phen.$sig.$etn"
    val ends get() = action in END_ACTIONS
    companion object {
        val END_ACTIONS = setOf("CAN", "EXP", "UPG")
        private val RX = Regex("""/([OTEX])\.(NEW|CON|EXT|EXA|EXB|UPG|CAN|EXP|COR|ROU)\.([A-Z0-9]{4})\.([A-Z0-9]{2})\.([A-Z])\.(\d{4})\.(\d{6}T\d{4}Z)-(\d{6}T\d{4}Z)/""")
        private val TF = java.time.format.DateTimeFormatter.ofPattern("yyMMdd'T'HHmm'Z'")
        fun parse(s: String): Vtec? = RX.find(s)?.destructured?.let { (k, a, o, p, sg, e, b, en) -> Vtec(k[0], a, o, p, sg[0], e, t(b), t(en)) }
        private fun t(s: String): Long? = if (s.startsWith("000000")) null else
            runCatching { java.time.LocalDateTime.parse(s, TF).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrNull()
    }
}

/** What the product IS (Saxon B / Da Vinci §2): VTEC significance, then the event name, then the IPAWS EAS code. CAP severity
 *  never picks the label; it stays a push/priority input. */
enum class AlertLabel(val word: String, val rank: Int) {
    OFFICIAL("Official alert", 1), STATEMENT("Statement", 1), ADVISORY("Advisory", 2), WATCH("Watch", 3), WARNING("Warning", 4), EMERGENCY("Emergency", 5);
    /** Push level from the label: Warning/Emergency TOP, everything else WATCH (posted; CAP severity can still raise it). */
    val level get() = when (this) { EMERGENCY, WARNING -> AlertLevel.TOP; WATCH, ADVISORY, OFFICIAL -> AlertLevel.WATCH; STATEMENT -> AlertLevel.WATCH }   // severity is never a filter: a Statement for his area posts too
    companion object {
        val EAS_EMERGENCY = setOf("EAN", "EVI", "CAE", "CEM")
        fun of(vtecSig: Char?, event: String?, eas: String?, damage: String? = null): AlertLabel {
            val e = event?.trim().orEmpty()
            if (damage == "CATASTROPHIC" && (vtecSig == 'W' || e.endsWith("Warning"))) return EMERGENCY
            if (e.endsWith(" Emergency") || e.equals("Evacuation Immediate", true)) return EMERGENCY
            when (vtecSig) { 'W' -> return WARNING; 'A' -> return WATCH; 'Y' -> return ADVISORY; 'S' -> return STATEMENT; else -> {} }
            when (e.substringAfterLast(' ')) { "Warning" -> return WARNING; "Watch" -> return WATCH; "Advisory" -> return ADVISORY
                "Statement" -> return STATEMENT; "Emergency" -> return EMERGENCY }
            val c = eas?.trim()?.uppercase()
            if (!c.isNullOrEmpty()) { if (c in EAS_EMERGENCY) return EMERGENCY
                when (c.last()) { 'W' -> return WARNING; 'A' -> return WATCH; 'Y' -> return ADVISORY; 'S' -> return STATEMENT; 'E' -> return EMERGENCY } }
            return OFFICIAL }
        val LETHAL_EVENTS = setOf("Tornado Warning", "Flash Flood Warning", "Extreme Wind Warning", "Hurricane Warning", "Storm Surge Warning",
            "Tsunami Warning", "Earthquake Warning", "Shelter In Place Warning", "Civil Danger Warning", "Hazardous Materials Warning",
            "Nuclear Power Plant Warning", "Radiological Hazard Warning", "Fire Warning")
        fun damageRank(s: String?) = when (s?.uppercase()) { "CATASTROPHIC" -> 3; "DESTRUCTIVE", "CONSIDERABLE" -> 2; null, "" -> 0; else -> 1 }
    }
}

/** IPAWS EAS code names (CFR 47 §11.31 + IPAWS). Unknown codes say "Emergency alert (XYZ)". */
object EasCodes {
    val NAMES = mapOf("EAN" to "Emergency Action Notification", "EAT" to "Emergency Action Termination", "TOR" to "Tornado Warning", "SVR" to "Severe Thunderstorm Warning",
        "FFW" to "Flash Flood Warning", "FLW" to "Flood Warning", "EWW" to "Extreme Wind Warning", "HUW" to "Hurricane Warning",
        "SSW" to "Storm Surge Warning", "TSW" to "Tsunami Warning", "EQW" to "Earthquake Warning", "FRW" to "Fire Warning",
        "HMW" to "Hazardous Materials Warning", "NUW" to "Nuclear Power Plant Warning", "RHW" to "Radiological Hazard Warning",
        "SPW" to "Shelter In Place Warning", "CDW" to "Civil Danger Warning", "LEW" to "Law Enforcement Warning", "BLU" to "Blue Alert",
        "CAE" to "Child Abduction Emergency", "CEM" to "Civil Emergency Message", "EVI" to "Evacuation Immediate", "LAE" to "Local Area Emergency",
        "TOE" to "911 Telephone Outage Emergency", "TOA" to "Tornado Watch", "SVA" to "Severe Thunderstorm Watch", "FFA" to "Flash Flood Watch",
        "FLA" to "Flood Watch", "HUA" to "Hurricane Watch", "SSA" to "Storm Surge Watch", "TSA" to "Tsunami Watch", "WSW" to "Winter Storm Warning",
        "BZW" to "Blizzard Warning", "HWW" to "High Wind Warning", "AVW" to "Avalanche Warning", "DSW" to "Dust Storm Warning", "SMW" to "Special Marine Warning",
        "SPS" to "Special Weather Statement", "SVS" to "Severe Weather Statement", "FFS" to "Flash Flood Statement", "FLS" to "Flood Statement")
    fun name(code: String) = NAMES[code] ?: "Emergency alert ($code)"
}

/** Polygon / MultiPolygon with holes (GeoJSON lon,lat). Distances in miles, local equirectangular (fine at corridor scale). */
class AreaGeom(val polys: List<List<List<LatLon>>>) {
    private val all = polys.flatten().flatten()
    val minLat = all.minOf { it.lat }; val maxLat = all.maxOf { it.lat }; val minLng = all.minOf { it.lng }; val maxLng = all.maxOf { it.lng }
    fun contains(p: LatLon) = polys.any { r -> r.isNotEmpty() && inRing(p, r[0]) && r.drop(1).none { inRing(p, it) } }
    fun distMi(p: LatLon): Double = if (contains(p)) 0.0 else polys.flatten().minOf { ring -> ringEdges(ring).minOf { (a, b) -> segDist(p, a, b, p.lat) } }
    /** 0 when the path enters the area; else the closest approach (mi). */
    fun distToPathMi(path: List<LatLon>, withinMi: Double): Double {
        if (path.isEmpty()) return Double.MAX_VALUE
        if (path.size == 1) return distMi(path[0])
        val padLat = withinMi / 69.0 + 0.01; val padLng = padLat / kotlin.math.cos(Math.toRadians((minLat + maxLat) / 2)).coerceAtLeast(0.2)
        var best = Double.MAX_VALUE
        val edges = polys.flatten().flatMap { ringEdges(it) }
        for (i in 0 until path.size - 1) { val a = path[i]; val b = path[i + 1]
            if (maxOf(a.lat, b.lat) < minLat - padLat || minOf(a.lat, b.lat) > maxLat + padLat || maxOf(a.lng, b.lng) < minLng - padLng || minOf(a.lng, b.lng) > maxLng + padLng) continue
            if (contains(a) || contains(b)) return 0.0
            val lat0 = (a.lat + b.lat) / 2
            for ((c, d) in edges) { if (crosses(a, b, c, d)) return 0.0
                best = minOf(best, segDist(a, c, d, lat0), segDist(b, c, d, lat0), segDist(c, a, b, lat0), segDist(d, a, b, lat0)) } }
        return best }
    companion object {
        fun fromGeoJson(g: JSONObject?): AreaGeom? { if (g == null) return null
            fun ring(a: JSONArray) = (0 until a.length()).map { val c = a.getJSONArray(it); LatLon(c.getDouble(1), c.getDouble(0)) }
            fun poly(a: JSONArray) = (0 until a.length()).map { ring(a.getJSONArray(it)) }
            val c = g.optJSONArray("coordinates") ?: return null
            val ps = when (g.optString("type")) { "Polygon" -> listOf(poly(c)); "MultiPolygon" -> (0 until c.length()).map { poly(c.getJSONArray(it)) }; else -> return null }
            return ps.filter { it.isNotEmpty() && it[0].size >= 3 }.takeIf { it.isNotEmpty() }?.let { AreaGeom(it) } }
        fun inRing(p: LatLon, r: List<LatLon>): Boolean { var inside = false; var j = r.size - 1
            for (i in r.indices) { val a = r[i]; val b = r[j]
                if ((a.lat > p.lat) != (b.lat > p.lat) && p.lng < (b.lng - a.lng) * (p.lat - a.lat) / (b.lat - a.lat) + a.lng) inside = !inside; j = i }
            return inside }
        private fun ringEdges(r: List<LatLon>) = (r.indices).map { r[it] to r[(it + 1) % r.size] }
        private fun xy(p: LatLon, lat0: Double) = doubleArrayOf(p.lng * 69.17 * kotlin.math.cos(Math.toRadians(lat0)), p.lat * 69.0)
        fun segDist(p: LatLon, a: LatLon, b: LatLon, lat0: Double): Double { val P = xy(p, lat0); val A = xy(a, lat0); val B = xy(b, lat0)
            val dx = B[0] - A[0]; val dy = B[1] - A[1]; val l2 = dx * dx + dy * dy
            val t = if (l2 == 0.0) 0.0 else (((P[0] - A[0]) * dx + (P[1] - A[1]) * dy) / l2).coerceIn(0.0, 1.0)
            return kotlin.math.hypot(P[0] - (A[0] + t * dx), P[1] - (A[1] + t * dy)) }
        private fun crosses(a: LatLon, b: LatLon, c: LatLon, d: LatLon): Boolean {
            fun o(p: LatLon, q: LatLon, r: LatLon) = (q.lng - p.lng) * (r.lat - p.lat) - (q.lat - p.lat) * (r.lng - p.lng)
            val d1 = o(c, d, a); val d2 = o(c, d, b); val d3 = o(a, b, c); val d4 = o(a, b, d)
            return ((d1 > 0) != (d2 > 0)) && ((d3 > 0) != (d4 > 0)) }
    }
}

/** CAP details kept per official item (null on legacy/test items = area not checked, covering). */
data class CapRef(val id: String, val sentMs: Long?)
data class CapInfo(val event: String, val label: AlertLabel, val vtec: List<Vtec> = emptyList(), val refs: List<CapRef> = emptyList(),
                   val sender: String = "", val senderName: String = "", val messageType: String = "Alert", val severity: String = "Unknown",
                   val ugc: List<String> = emptyList(), val same: List<String> = emptyList(), val zones: List<String> = emptyList(),
                   val geom: AreaGeom? = null, val onsetMs: Long? = null, val endsMs: Long? = null, val expiresMs: Long? = null,
                   val damage: String? = null, val easCode: String? = null, val stateFips: String? = null, val unreadable: Boolean = false) {
    /** Display name: "Tornado Emergency" when a Tornado Warning carries CATASTROPHIC damage threat (FA-17/18). */
    val eventName get() = if (label == AlertLabel.EMERGENCY && event.endsWith("Warning")) event.removeSuffix("Warning") + "Emergency" else event
    val lethal get() = label == AlertLabel.EMERGENCY || severity == "Extreme" || event in AlertLabel.LETHAL_EVENTS || AlertLabel.damageRank(damage) >= 2
}

enum class AlertWhere(val rank: Int) { OTHER(0), UNCHECKED(1), ROUTE(2), HERE(3); val covers get() = this != OTHER }
enum class LocMode { FRESH, AS_OF, HOME, NONE }
/** Where alerts are matched (Saxon A1 order: fresh fix, last fix of any age, Home, none). */
data class AlertLocation(val point: LatLon?, val mode: LocMode, val fixMs: Long? = null, val route: List<LatLon>? = null) {
    companion object { val NONE = AlertLocation(null, LocMode.NONE)
        fun legacy(me: LatLon?) = if (me == null) NONE else AlertLocation(me, LocMode.FRESH) }
}
object AlertLocator {
    fun pick(fresh: GpsFix?, stored: GpsFix?, home: LatLon?, nowMs: Long, route: List<LatLon>? = null): AlertLocation {
        val best = listOfNotNull(fresh, stored).maxByOrNull { it.timeMs }
        if (best != null) { val age = nowMs - best.timeMs
            val moving = (best.speedMps ?: 0.0) > AlertTuning.movingMps && age > AlertTuning.movingStaleMin * 60_000
            val isFresh = age <= AlertTuning.alertFixFreshMin * 60_000 && !moving
            return AlertLocation(best.at, if (isFresh) LocMode.FRESH else LocMode.AS_OF, best.timeMs, route) }
        if (home != null) return AlertLocation(home, LocMode.HOME, null, route)
        return AlertLocation(null, LocMode.NONE, null, route) }
}
/** The live nav route, in this process only (set by MainActivity while nav is live; Saxon C3). */
object AlertRoute { @Volatile var path: List<LatLon>? = null }

/** R7: the last real fix, persisted (prefs "alertfix") so the background worker has a location when the OS denies it one.
 *  Stays on the phone; never logged or printed. */
object AlertFixStore {
    const val PREFS = "alertfix"; const val KEY = "last"
    @Volatile private var lastSaveMs = 0L
    fun encode(f: GpsFix) = "${f.at.lat},${f.at.lng},${f.timeMs},${f.accM ?: ""},${f.speedMps ?: ""}"
    fun decode(s: String?): GpsFix? = runCatching { val p = s!!.split(','); GpsFix(LatLon(p[0].toDouble(), p[1].toDouble()), p[2].toLong(),
        p.getOrNull(4)?.toDoubleOrNull(), p.getOrNull(3)?.toDoubleOrNull()) }.getOrNull()
    /** Throttled: at most one write a minute, newer fixes only. */
    fun shouldSave(f: GpsFix) = f.timeMs - lastSaveMs >= 60_000
    fun note(c: android.content.Context, f: GpsFix) { if (!shouldSave(f)) return; lastSaveMs = f.timeMs
        runCatching { c.getSharedPreferences(PREFS, 0).edit().putString(KEY, encode(f)).apply() } }
    fun get(c: android.content.Context): GpsFix? = runCatching { decode(c.getSharedPreferences(PREFS, 0).getString(KEY, null)) }.getOrNull()
}

/** One notification's content (Da Vinci §3). [failed] is set by the sink when the post didn't happen (no permission, error). */
class NotifSpec(val tag: String, val rev: String, val title: String, val body: String, val big: String, val alertOnce: Boolean,
                val label: AlertLabel, val lethal: Boolean, val neverHide: Boolean) {
    @Volatile var failed = false
    @Volatile var silent = false
    companion object { const val ID = 1; const val GROUP = "official" }
}

/** Persistent per-event state (filesDir/alerts/keys.json). Restart = no re-alert (FA-14). */
class AlertKeyStore(private val file: java.io.File?) {
    class Entry(val key: String, var feedId: String, val ids: MutableSet<String> = linkedSetOf(), var latestId: String = "", var latestSentMs: Long = 0,
                var posted: Boolean = false, var postedLabel: Int = 0, var postedLevel: Int = 0, var postedWhere: Int = 0, var postedDamage: Int = 0,
                var ended: Boolean = false, var endedMs: Long? = null, var endsMs: Long? = null, var scope: String? = null, var lastSeenMs: Long = 0)
    val entries = linkedMapOf<String, Entry>()
    val meta = mutableMapOf<String, String>()
    init { load() }
    fun keyForId(id: String) = entries.values.firstOrNull { id in it.ids }?.key
    private fun load() { val f = file ?: return; if (!f.exists()) return
        runCatching { val o = JSONObject(f.readText()); o.optJSONObject("meta")?.let { m -> m.keys().forEach { meta[it] = m.getString(it) } }
            val a = o.getJSONArray("entries")
            for (i in 0 until a.length()) { val e = a.getJSONObject(i)
                val ids = e.optJSONArray("ids")?.let { x -> (0 until x.length()).mapTo(linkedSetOf()) { x.getString(it) } } ?: linkedSetOf()
                entries[e.getString("key")] = Entry(e.getString("key"), e.optString("feed"), ids, e.optString("latestId"), e.optLong("latestSent"),
                    e.optBoolean("posted"), e.optInt("pLabel"), e.optInt("pLevel"), e.optInt("pWhere"), e.optInt("pDamage"), e.optBoolean("ended"),
                    e.optLong("endedMs", -1).takeIf { it >= 0 }, e.optLong("endsMs", -1).takeIf { it >= 0 }, e.optString("scope").ifEmpty { null }, e.optLong("seen")) } } }
    fun save() { val f = file ?: return
        val a = JSONArray(); entries.values.forEach { e -> a.put(JSONObject().put("key", e.key).put("feed", e.feedId).put("ids", JSONArray(e.ids.toList().takeLast(50)))
            .put("latestId", e.latestId).put("latestSent", e.latestSentMs).put("posted", e.posted).put("pLabel", e.postedLabel).put("pLevel", e.postedLevel)
            .put("pWhere", e.postedWhere).put("pDamage", e.postedDamage).put("ended", e.ended).put("endedMs", e.endedMs ?: -1).put("endsMs", e.endsMs ?: -1)
            .put("scope", e.scope ?: "").put("seen", e.lastSeenMs)) }
        runCatching { f.parentFile?.mkdirs(); val t = java.io.File(f.path + ".tmp"); t.writeText(JSONObject().put("entries", a).put("meta", JSONObject(meta as Map<*, *>)).toString())
            if (!t.renameTo(f)) { f.delete(); t.renameTo(f) } } }
    /** Ended keys are forgotten 7 days after they ended (FDS: ETNs restart each Jan 1). */
    fun purge(nowMs: Long) { entries.values.removeAll { it.ended && (it.endedMs ?: 0) + (AlertTuning.endedKeepDays * 86_400_000).toLong() < nowMs } }
}

/** Zones and states along the live route, from api.weather.gov /points (cached per 0.1° cell). */
class RouteZones(val zones: Set<String>, val states: Set<String>, val complete: Boolean)
class PointsLookup(private val http: HttpFetcher) {
    class Pt(val state: String?, val zones: Set<String>)
    private val cells = mutableMapOf<String, Pt?>()
    fun cell(p: LatLon) = "%.1f,%.1f".format(java.util.Locale.US, p.lat, p.lng)
    fun at(p: LatLon, fetch: Boolean = true): Pt? { val k = cell(p); if (k in cells) return cells[k]; if (!fetch) return null
        val r = runCatching { http.get("https://api.weather.gov/points/%.4f,%.4f".format(java.util.Locale.US, p.lat, p.lng),
            mapOf("User-Agent" to OfficialFeedParams.userAgent, "Accept" to "application/geo+json")) }.getOrNull()
        val pt = r?.body?.takeIf { r.code == 200 }?.let { parse(it) }
        if (pt != null) cells[k] = pt
        return pt }
    fun route(path: List<LatLon>): RouteZones {
        val samples = sample(path); var budget = AlertTuning.pointsLookupsPerCycle; var complete = true
        val pts = samples.mapNotNull { p -> val k = cell(p); val have = k in cells
            val pt = if (have) cells[k] else if (budget-- > 0) at(p) else null; if (pt == null) complete = false; pt }
        return RouteZones(pts.flatMap { it.zones }.toSet(), pts.mapNotNull { it.state }.toSet(), complete) }
    private fun sample(path: List<LatLon>): List<LatLon> { if (path.isEmpty()) return emptyList()
        val out = mutableListOf(path.first()); var acc = 0.0
        for (i in 1 until path.size) { acc += haversineKm(path[i - 1], path[i]) * Us.MI_PER_KM
            if (acc >= AlertTuning.routeSampleMi) { out += path[i]; acc = 0.0 } }
        if (out.last() != path.last()) out += path.last()
        if (out.size <= AlertTuning.routeMaxSamples) return out
        val step = out.size.toDouble() / AlertTuning.routeMaxSamples; return (0 until AlertTuning.routeMaxSamples).map { out[(it * step).toInt()] } + path.last() }
    companion object {
        fun parse(body: String): Pt? = runCatching { val p = JSONObject(body).getJSONObject("properties")
            val st = p.optJSONObject("relativeLocation")?.optJSONObject("properties")?.optString("state")?.ifEmpty { null }
            Pt(st, listOf("forecastZone", "county", "fireWeatherZone").mapNotNull { k -> p.optString(k).substringAfterLast('/').ifEmpty { null } }.toSet()) }.getOrNull()
    }
}

/**
 * The official-alert engine (Android-free). Each cycle: match every NWS/IPAWS item to Here / On route / Other, group by event key,
 * then post, update silently, re-alert on a rise, or cancel. Per-item errors never drop the item (it counts as covering).
 */
class OfficialAlertEngine(val store: AlertKeyStore, val zone: java.time.ZoneId = java.time.ZoneId.systemDefault()) {
    class Obs(val item: OfficialItem, val key: String, val action: String, val where: AlertWhere)
    data class Row(val item: OfficialItem, val where: AlertWhere, val key: String?)
    /** Last cycle's rows (for the in-app list; held UI work reads this). */
    @Volatile var rows: List<Row> = emptyList()
    var hereZones: Set<String>? = null
    var routeZones: RouteZones? = null
    var stateFips: String? = null
    val feedIds = setOf("nws_cap", "ipaws_cap")

    fun where(it: OfficialItem, loc: AlertLocation): AlertWhere {
        val c = it.cap ?: return AlertWhere.UNCHECKED
        if (c.unreadable) return AlertWhere.UNCHECKED
        if (it.feedId == "ipaws_cap" && c.easCode == "EAN") return AlertWhere.UNCHECKED   // national: covers everyone, even with no location
        if (loc.mode == LocMode.NONE) return AlertWhere.OTHER
        if (it.feedId == "ipaws_cap") return ipawsWhere(c)
        val sc = it.scope ?: return AlertWhere.UNCHECKED
        val p = loc.point; val r = loc.route
        val warn = c.label.rank >= AlertLabel.WARNING.rank
        // 0.6.93 (alert v1.2 §2): T2 uses max(wA, w(v̄)), T3 uses wA (speed-scaled; 1.0 mi with no fix since start)
        val w = if (AlertTier.of(it) == AlertTier.T3) AlertCorridor.t3Mi() else AlertCorridor.t2Mi()
        val pointScope = sc.startsWith(NwsAlertsFeed.POINT_SCOPE)
        c.geom?.let { g ->
            // the server's ?point= match is authoritative; the geometry is re-checked only so a wrong body is never "Here" (FA-38)
            if (p != null && g.distMi(p) <= (if (pointScope) POINT_SCOPE_SLACK_MI else AlertTuning.hereBufferMi)) return AlertWhere.HERE
            return if (r != null && g.distToPathMi(r, w) <= w) AlertWhere.ROUTE else AlertWhere.OTHER }
        if (c.ugc.isEmpty() && c.same.isEmpty() && c.zones.isEmpty()) return AlertWhere.UNCHECKED
        val hz = hereZones; val myState = stateFips
        if (hz != null && c.ugc.any { it in hz }) return AlertWhere.HERE
        if (pointScope) { // zone-only from the point query: trust it unless /points says it's not his zone (Warning+ in his state stays)
            if (hz == null) return AlertWhere.HERE
            if (warn && myState != null && c.ugc.any { StateFips.BY_ABBR[it.take(2)] == myState }) return AlertWhere.HERE }
        if (r != null) { val rz = routeZones
            if (rz != null && (c.ugc.any { it in rz.zones } || c.same.any { it.length == 6 && it.endsWith("000") && it.substring(1, 3) in rz.states.mapNotNull { s -> StateFips.BY_ABBR[s] } })) return AlertWhere.ROUTE
            val inRouteState = rz == null || c.ugc.isEmpty() || c.ugc.any { it.take(2) in rz.states }
            if ((rz == null || !rz.complete) && warn && inRouteState) return AlertWhere.UNCHECKED }
        return AlertWhere.OTHER }

    private fun ipawsWhere(c: CapInfo): AlertWhere { val st = stateFips
        if (c.easCode == "EAN") return AlertWhere.UNCHECKED
        if (st != null && c.stateFips != null) return if (c.stateFips == st) AlertWhere.UNCHECKED else AlertWhere.OTHER
        return if (c.label == AlertLabel.EMERGENCY) AlertWhere.UNCHECKED else AlertWhere.OTHER }

    /** Returns the number of notifications posted (new, re-alert or silent update). */
    fun cycle(results: Collection<FeedResult>, loc: AlertLocation, nowMs: Long, push: (OfficialItem, NotifSpec, AlertLevel) -> Boolean, cancel: (String) -> Unit): Int {
        val rs = results.filter { it.feedId in feedIds }
        val idKey = mutableMapOf<String, String>()
        val obs = mutableListOf<Obs>(); val rowsOut = mutableListOf<Row>()
        val grace = (AlertTuning.endGraceMin * 60_000).toLong()
        val eats = mutableListOf<OfficialItem>()
        for (r in rs) for (it in r.items.sortedBy { it.sentMs ?: 0 }) {
            try {
                val c = it.cap
                if (it.feedId == "ipaws_cap" && c?.easCode == "EAT") { eats += it; rowsOut += Row(it, AlertWhere.OTHER, null); continue }   // S8: never pops
                if (r.fromCache && c?.endsMs != null && c.endsMs + grace < nowMs) continue        // offline: ends + grace by server time
                val wh = try { where(it, loc) } catch (e: Exception) { AlertWhere.UNCHECKED }   // FA-37
                if (it.decision.level == AlertLevel.NONE && c != null && c.vtec.isEmpty()) {       // CAP Cancel without VTEC
                    val k = c.refs.firstNotNullOfOrNull { ref -> idKey[ref.id] ?: store.keyForId(ref.id) }
                    if (k != null) obs += Obs(it, k, "CANCEL", if (wh.covers) wh else AlertWhere.UNCHECKED) else rowsOut += Row(it, AlertWhere.OTHER, null)
                    continue }
                if (c != null && c.vtec.isNotEmpty()) c.vtec.forEach { v -> obs += Obs(it, v.key, v.action, wh); idKey[it.id] = v.key }
                else { val k = if (it.feedId == "ipaws_cap") (if (c?.easCode == "EAN") EAN_KEY + it.id else "ipaws:${it.id}") else c?.refs?.firstNotNullOfOrNull { ref -> idKey[ref.id] ?: store.keyForId(ref.id) }
                        ?: c?.refs?.minByOrNull { ref -> ref.sentMs ?: Long.MAX_VALUE }?.let { ref -> "ref:${ref.id}" } ?: "id:${c?.sender ?: it.feedId}|${it.id}"
                    obs += Obs(it, k, "ALERT", wh); idKey[it.id] = k }
            } catch (e: Exception) { obs += Obs(it, "id:${it.feedId}|${it.id}", "ALERT", AlertWhere.UNCHECKED) } }
        terminate(eats, obs, nowMs)
        merge(obs)
        var n = 0; val seen = mutableSetOf<String>()
        for ((key, list) in obs.groupBy { it.key }) {
            seen += key
            try { n += decide(key, list, loc, nowMs, push, cancel) } catch (e: Exception) { }
            list.forEach { rowsOut += Row(it.item, it.where, key) } }
        // absent from a successful fetch of the same scope = ended; a failed or partial poll ends nothing (FDS §2)
        for (e in store.entries.values.toList()) { if (e.ended || e.key in seen) continue
            val r = rs.firstOrNull { it.feedId == e.feedId } ?: continue
            val ok = r.okScopes; val all = r.scopes
            when {
                e.scope != null && e.scope in ok -> end(e, nowMs, cancel)
                all.isNotEmpty() && ok.containsAll(all) -> uncover(e, cancel)
                e.endsMs != null && e.endsMs!! + grace < nowMs -> end(e, nowMs, cancel) } }
        store.purge(nowMs); store.save(); rows = rowsOut
        return n }

    /** S8: an EAT (Emergency Action Termination) clears every EAN sent at or before it (this cycle's and stored ones) and never
     *  posts. The newest EAT time is kept in the store so a stale EAN still in the feed is never re-posted after its EAT drops off. */
    private fun terminate(eats: List<OfficialItem>, obs: MutableList<Obs>, nowMs: Long) {
        val newest = eats.maxByOrNull { it.sentMs ?: nowMs }
        val eatMs = listOfNotNull(newest?.let { it.sentMs ?: nowMs }, store.meta[EAT_META]?.toLongOrNull()).maxOrNull() ?: return
        store.meta[EAT_META] = eatMs.toString()
        for (i in obs.indices) { val o = obs[i]
            if (o.key.startsWith(EAN_KEY) && o.action !in END && (o.item.sentMs ?: 0) <= eatMs) obs[i] = Obs(o.item, o.key, "CANCEL", AlertWhere.UNCHECKED) }
        if (newest == null) return
        val have = obs.map { it.key }.toSet()
        store.entries.values.filter { it.key.startsWith(EAN_KEY) && !it.ended && it.key !in have && it.latestSentMs <= eatMs }
            .forEach { e -> obs += Obs(newest, e.key, "CANCEL", AlertWhere.UNCHECKED) } }

    /** C5: an IPAWS message that repeats an NWS event covering him (same event, within the window) is the same alert. */
    private fun merge(obs: MutableList<Obs>) {
        val nws = obs.filter { it.item.feedId == "nws_cap" && it.where.covers && it.action !in END }
        val win = (AlertTuning.mergeWindowMin * 60_000).toLong()
        for (i in obs.indices) { val o = obs[i]; val c = o.item.cap ?: continue
            if (o.item.feedId != "ipaws_cap" || !o.where.covers) continue
            val name = c.easCode?.let { EasCodes.NAMES[it] } ?: continue
            val m = nws.firstOrNull { it.item.cap?.event == name && kotlin.math.abs((it.item.sentMs ?: 0) - (o.item.sentMs ?: 0)) <= win } ?: continue
            obs[i] = Obs(o.item, m.key, o.action, m.where) } }

    private fun decide(key: String, list: List<Obs>, loc: AlertLocation, nowMs: Long, push: (OfficialItem, NotifSpec, AlertLevel) -> Boolean, cancel: (String) -> Unit): Int {
        val newest = list.maxBy { it.item.sentMs ?: 0 }
        var e = store.entries[key]
        if (e != null && !e.ended && (newest.item.sentMs ?: 0) < e.latestSentMs && newest.item.id !in e.ids) return 0   // older message out of order
        val cov = list.filter { it.where.covers }
        val active = cov.filter { it.action !in END }
        if (e == null) { e = AlertKeyStore.Entry(key, newest.item.feedId); store.entries[key] = e }
        e.lastSeenMs = nowMs; e.scope = newest.item.scope ?: newest.item.feedId
        if (active.isEmpty()) {
            if (cov.isNotEmpty()) end(e, nowMs, cancel, list.map { it.item.id }) else uncover(e, cancel)
            return 0 }
        val best = active.maxWith(compareBy<Obs>({ it.item.cap?.label?.rank ?: 1 }, { it.item.sentMs ?: 0 }))
        val cap = best.item.cap
        val label = active.maxOf { it.item.cap?.label?.rank ?: 1 }
        val level = active.maxOf { lvl(it.item).ordinal }
        val where = active.maxBy { it.where.rank }.where
        val damage = active.maxOf { AlertLabel.damageRank(it.item.cap?.damage) }
        val newMsg = newest.item.id !in e.ids
        val revived = e.ended
        if (revived) { e.ended = false; e.endedMs = null; e.posted = false }
        val sound = when {
            revived -> newMsg || newest.action == "NEW"
            !e.posted -> true
            else -> label > e.postedLabel || level > e.postedLevel || where.rank > e.postedWhere || damage > e.postedDamage }
        val update = e.posted && !sound
        if (e.posted && !sound && !newMsg) { e.ids += list.map { it.item.id }; return 0 }   // nothing changed
        val item = best.item
        val spec = spec(key, item, cap, where, loc, nowMs, alertOnce = !sound, updated = update || (revived && !sound), rev = "${newest.item.id}@$nowMs",
            neverHide = where.covers && (label >= AlertLabel.WARNING.rank || cap?.severity in setOf("Extreme", "Severe")))
        val ok = push(item, spec, AlertLevel.values()[level]) && !spec.failed
        if (ok) { e.posted = true; e.postedLabel = label; e.postedLevel = level; e.postedWhere = where.rank; e.postedDamage = damage
            e.ids += list.map { it.item.id }; e.latestId = newest.item.id; e.latestSentMs = newest.item.sentMs ?: 0
            e.endsMs = cap?.endsMs ?: cap?.expiresMs }
        return if (ok) 1 else 0 }

    private fun lvl(it: OfficialItem): AlertLevel { val l = it.cap?.label?.level ?: AlertLevel.WATCH
        return if (it.decision.level.ordinal >= l.ordinal) it.decision.level else l }
    private fun end(e: AlertKeyStore.Entry, nowMs: Long, cancel: (String) -> Unit, ids: List<String> = emptyList()) {
        if (e.posted) runCatching { cancel(tag(e.key)) }
        e.posted = false; e.ended = true; e.endedMs = nowMs; e.ids += ids }
    private fun uncover(e: AlertKeyStore.Entry, cancel: (String) -> Unit) { if (e.posted) runCatching { cancel(tag(e.key)) }; e.posted = false; e.postedWhere = 0 }

    fun spec(key: String, item: OfficialItem, cap: CapInfo?, where: AlertWhere, loc: AlertLocation, nowMs: Long, alertOnce: Boolean, updated: Boolean, rev: String, neverHide: Boolean): NotifSpec {
        val label = cap?.label ?: AlertLabel.OFFICIAL
        val whereWord = when (where) {
            AlertWhere.HERE -> when (loc.mode) { LocMode.AS_OF -> "Here (as of ${clock(loc.fixMs ?: nowMs, nowMs)})"; LocMode.HOME -> "Near Home"; else -> "Here" }
            AlertWhere.ROUTE -> "On route"
            AlertWhere.UNCHECKED -> if (loc.route != null) "On route (area not checked)" else if (loc.mode == LocMode.HOME) "Near Home (area not checked)" else "Here (area not checked)"
            AlertWhere.OTHER -> "Other area" }
        val title = "${label.word} · $whereWord" + if (updated) " · Updated" else ""
        val name = cap?.eventName?.ifBlank { null } ?: item.decision.text
        val onset = cap?.onsetMs?.takeIf { it > nowMs }?.let { " from ${clock(it, nowMs)}" } ?: ""
        val end = (cap?.endsMs ?: cap?.expiresMs)?.let { " until ${clock(it, nowMs)}" } ?: ""
        val line = "$name$onset$end"
        val body = if (updated) "Updated ${clock(item.sentMs ?: nowMs, nowMs)}: $line" else line
        val big = listOfNotNull(body, item.area?.ifBlank { null }, cap?.senderName?.ifBlank { null }).joinToString("\n")
        return NotifSpec(tag(key), rev, title, body, big, alertOnce, label, cap?.lethal == true, neverHide) }
    private fun clock(ms: Long, nowMs: Long): String { val z = java.time.Instant.ofEpochMilli(ms).atZone(zone)
        val sameDay = z.toLocalDate() == java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return z.format(java.time.format.DateTimeFormatter.ofPattern(if (sameDay) "h:mm a" else "EEE h:mm a", java.util.Locale.US)) }
    companion object { val END = setOf("CAN", "EXP", "UPG", "CANCEL"); fun tag(key: String) = "official:$key"
        /** EAN events are keyed apart so an EAT can find them (S8). */
        const val EAN_KEY = "ipaws:EAN|"; const val EAT_META = "eatMs"
        /** A ?point= item whose polygon is farther than this from the point is not Here (wrong or stale body). */
        const val POINT_SCOPE_SLACK_MI = 2.0 }
}
