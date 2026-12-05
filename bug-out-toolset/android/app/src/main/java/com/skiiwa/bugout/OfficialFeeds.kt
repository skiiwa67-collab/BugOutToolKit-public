package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime

/*
 * tinkabot/official-feeds (for Ada): NWS, USGS, FEMA IPAWS and hospital diversion behind ONE interface ([OfficialFeed]).
 * Builds on FeedHealth.kt (no duplicate health/mode logic): every poll returns an updated [FeedHealth]; [OfficialFeeds] feeds the list
 * to the existing [FeedMode] (tinkabot spec §1.0: stale at 3x publish interval or feedRetryCount failed tries, table value wins
 * where FeedParams.TABLE_STALE_MIN lists the feed id; grid-down entry/exit hysteresis stays in FeedMode).
 * Network is injected ([HttpFetcher]) so tests run offline on saved fixtures. Offline-safe: last good body is cached with its time.
 * Nothing here pushes: items carry an [AlertDecision] with SourceKind.OFFICIAL; Ada wires them to [AlertNotifier].
 * Live vs stub: NWS live, USGS live, IPAWS live (public Atom index of EAS messages), hospital diversion = STUB (no public live source).
 */

data class HttpResult(val code: Int, val body: String?, /** 0.6.92: server Date header (ms), for clock skew (FA-25). */ val dateMs: Long? = null)
fun interface HttpFetcher { fun get(url: String, headers: Map<String, String>): HttpResult }

/** Default fetcher: platform HttpURLConnection, no new dependency. */
object UrlFetcher : HttpFetcher {
    override fun get(url: String, headers: Map<String, String>): HttpResult { var c: java.net.HttpURLConnection? = null
        return try {
            c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = (OfficialFeedParams.timeoutSec * 1000).toInt(); c.readTimeout = c.connectTimeout
            if (headers.keys.none { it.equals("User-Agent", true) }) c.setRequestProperty("User-Agent", OfficialFeedParams.userAgent)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }
            HttpResult(code, body, c.date.takeIf { it > 0 })
        } catch (e: Exception) { HttpResult(-1, null) } finally { c?.disconnect() } }
}

/** Last good response per feed, with its fetch time (age shown in UI). Swap for a file-backed one in the app. */
interface FeedCache { fun get(feedId: String): Pair<String, Long>?; fun put(feedId: String, body: String, atMs: Long) }
class MemoryFeedCache : FeedCache { private val m = mutableMapOf<String, Pair<String, Long>>()
    override fun get(feedId: String) = m[feedId]; override fun put(feedId: String, body: String, atMs: Long) { m[feedId] = body to atMs } }
/** File cache: one file per feed in [dir] (e.g. context.filesDir/feeds). Time = file's stored stamp line. */
class FileFeedCache(private val dir: java.io.File) : FeedCache {
    private fun f(id: String) = java.io.File(dir, id.replace(Regex("[^A-Za-z0-9._@-]"), "_") + ".cache")
    override fun get(feedId: String): Pair<String, Long>? = f(feedId).takeIf { it.exists() }?.readText()?.let { t ->
        val nl = t.indexOf('\n'); t.substring(0, nl).toLongOrNull()?.let { t.substring(nl + 1) to it } }
    override fun put(feedId: String, body: String, atMs: Long) { dir.mkdirs(); f(feedId).writeText("$atMs\n$body") }
}

/** Settings (every number adjustable, out-of-range warned via Tunables.warnRange, never clamped). Minutes unless noted. */
object OfficialFeedParams {
    var nwsIntervalMin = 2.0; set(v) { field = v; Tunables.warnRange("nwsIntervalMin", v, 0.5, 30.0) }
    var usgsIntervalMin = 1.0; set(v) { field = v; Tunables.warnRange("usgsIntervalMin", v, 1.0, 30.0) }
    var ipawsIntervalMin = 2.0; set(v) { field = v; Tunables.warnRange("ipawsIntervalMin", v, 0.5, 30.0) }
    var hospIntervalMin = 15.0; set(v) { field = v; Tunables.warnRange("hospIntervalMin", v, 5.0, 120.0) }
    var timeoutSec = 15.0; set(v) { field = v; Tunables.warnRange("feedTimeoutSec", v, 5.0, 60.0) }
    /** USGS magnitude levels (starting values, display level of an official quake item). */
    var usgsWatchMag = 4.5; set(v) { field = v; Tunables.warnRange("usgsWatchMag", v, 2.5, 6.5) }
    var usgsTopMag = 6.0; set(v) { field = v; Tunables.warnRange("usgsTopMag", v, 4.5, 8.0) }
    /** NWS requires an identifying User-Agent (api.weather.gov docs). No secrets. */
    var userAgent = "BugOutToolKit/0.6.19 (Android; skiiwa bug-out-toolset)"
    /** 0.6.20: IPAWS mapping as Settings. Default TOP: codes ending in W, plus EAN/TOR/SVR; tinkabot's extra immediate-action
     *  codes (CAE/CEM/EVI/SPW/LEW) are kept (more protective). Codes ending in A = WATCH. */
    var ipawsTopCodes = mutableSetOf("EAN", "TOR", "SVR", "CAE", "CEM", "EVI", "SPW", "LEW")
    var ipawsTopSuffix = "W"; var ipawsWatchSuffix = "A"
}

/** One official item, parsed into the app's models. */
data class OfficialItem(val feedId: String, val id: String, val decision: AlertDecision, val incident: Incident?,
                        val at: LatLon?, val sentMs: Long?, val expiresMs: Long?, val area: String?,
                        val hospital: HospitalStatus? = null,
                        /** 0.6.92: CAP details (event, VTEC, references, area, times); null = legacy item (area not checked). */
                        val cap: CapInfo? = null,
                        /** 0.6.92: which fetch scope (cache key) the item came from, e.g. the NWS ?point= query. */
                        val scope: String? = null)

data class FeedResult(val feedId: String, val items: List<OfficialItem>, val health: FeedHealth,
                      /** True when [items] came from the cache because this poll failed. */
                      val fromCache: Boolean, val dataAtMs: Long?, val error: String? = null,
                      /** 0.6.92: scopes polled this time, and the ones that came back good (absence there = ended). */
                      val scopes: Set<String> = emptySet(), val okScopes: Set<String> = emptySet()) {
    fun ageLabel(nowMs: Long) = DataAge.of(dataAtMs, nowMs)
}

/** THE interface. */
interface OfficialFeed {
    val feedId: String
    val expectedIntervalMin: Double
    /** Alerting-capable (counts toward GRID_DOWN, §1.0). */
    val alerting: Boolean
    /** False = documented stub (no live public source). */
    val live: Boolean
    fun poll(prev: FeedHealth?, nowMs: Long): FeedResult
}

/** Shared fetch + cache + FeedHealth bookkeeping. Subclasses only build the URL and parse.
 *  0.6.92: a feed may poll several scopes (e.g. NWS ?point= and ?area= for the live route); each has its own cache entry, so a
 *  body from another place is never served as this one (FA-38). Healthy only when every scope came back good. */
data class FeedScope(val key: String, val url: String)
abstract class HttpOfficialFeed(private val http: HttpFetcher, private val cache: FeedCache) : OfficialFeed {
    override val live = true
    abstract fun url(): String
    open fun scopes(): List<FeedScope> = listOf(FeedScope(feedId, url()))
    open fun headers(): Map<String, String> = mapOf("User-Agent" to OfficialFeedParams.userAgent)
    abstract fun parse(body: String, nowMs: Long): List<OfficialItem>
    /** Server time minus device time at the last good fetch (null = unknown). */
    @Volatile var skewMs: Long? = null

    override fun poll(prev: FeedHealth?, nowMs: Long): FeedResult {
        val sc = scopes()
        val p = prev ?: FeedHealth(feedId, cache.get(sc.first().key)?.second ?: 0L, expectedIntervalMin, alerting)
        val base = p.copy(expectedIntervalMin = expectedIntervalMin, alerting = alerting)
        val items = mutableListOf<OfficialItem>(); val ok = mutableSetOf<String>(); var err: String? = null; var anyCache = false; var oldest: Long? = null
        for (s in sc) {
            val r = http.get(s.url, headers())
            val got = if (r.code in 200..299 && r.body != null) try { parse(r.body, nowMs) } catch (e: Exception) { null } else null
            if (got != null) { cache.put(s.key, r.body!!, nowMs); ok += s.key; items += got.map { it.copy(scope = s.key) }
                r.dateMs?.let { skewMs = it - nowMs }; continue }
            if (err == null) err = if (r.code == -1) "network unreachable" else if (r.code in 200..299) "unreadable response" else "HTTP ${r.code}"
            val c = cache.get(s.key)
            val cached = c?.let { try { parse(it.first, nowMs) } catch (e: Exception) { null } }
            if (c != null && cached != null) { anyCache = true; items += cached.map { it.copy(scope = s.key) }; oldest = minOf(oldest ?: c.second, c.second) } }
        val keys = sc.map { it.key }.toSet()
        if (sc.first().key in ok) {   // health follows the primary scope (the point); a failed route query is reported, not "stale"
            val h = base.copy(lastGoodMs = nowMs, failedFetches = 0, goodPollsInRow = base.goodPollsInRow + 1,
                freshSinceMs = base.freshSinceMs ?: nowMs)
            return FeedResult(feedId, items, h, false, nowMs, null, keys, ok)   // route-scope failure: okScopes says so
        }
        val h = base.copy(failedFetches = base.failedFetches + 1, goodPollsInRow = 0, freshSinceMs = null)
        return FeedResult(feedId, items, h, anyCache, if (anyCache) oldest else null, err, keys, ok)
    }
}

internal object FeedText {
    fun isoMs(s: String?): Long? = s?.takeIf { it.isNotBlank() && it != "null" }?.let { try { OffsetDateTime.parse(it).toInstant().toEpochMilli() } catch (e: Exception) { null } }
    /** USGS place text carries kilometers (e.g. 14 kilometers ENE of a town): re-render through Us.dist (US units by default, follows the toggle). */
    fun kmToMi(s: String) = Regex("""(\d+(?:\.\d+)?) km\b""").replace(s) { m -> Us.dist(m.groupValues[1].toDouble()) }
    fun official(level: AlertLevel, text: String) = AlertDecision(level, text, setOf(SourceKind.OFFICIAL))
    fun typeFromWords(e: String): IncidentType? { val s = e.lowercase(); return when {
        "tornado" in s -> IncidentType.TORNADO; "hurricane" in s || "tropical storm" in s -> IncidentType.HURRICANE
        "dam" in s && ("fail" in s || "break" in s) -> IncidentType.DAM_BREAK
        "flood" in s -> IncidentType.FLOOD; "fire" in s -> IncidentType.WILDFIRE; "earthquake" in s -> IncidentType.EARTHQUAKE
        "hazardous material" in s || "chemical" in s -> IncidentType.CHEMICAL_LEAK
        "nuclear" in s || "radiolog" in s -> IncidentType.RADIATION; "power outage" in s -> IncidentType.GRID_OUTAGE
        "solar" in s || "geomagnetic" in s -> IncidentType.SPACE_WEATHER_EMP; else -> null } }
}

/** NWS active alerts (CAP as GeoJSON). https://api.weather.gov/alerts/active?point=lat,lon (or ?area=TX). User-Agent required.
 *  0.6.92: NEVER the bare /alerts/active (nationwide). No location and no area = only the cheap /alerts/active/count health check,
 *  no items (Saxon A1 case 4). The live route adds one ?area= query for the states it crosses (matched on the phone). */
class NwsAlertsFeed(http: HttpFetcher, cache: FeedCache, var point: LatLon? = null, var area: String? = null) : HttpOfficialFeed(http, cache) {
    override val feedId = "nws_cap"; override val alerting = true
    override val expectedIntervalMin get() = OfficialFeedParams.nwsIntervalMin
    /** States touched by the live route (2-letter), set by FeedCycle. */
    @Volatile var routeAreas: Set<String> = emptySet()
    override fun url() = scopes().first().url
    override fun scopes(): List<FeedScope> { val b = "https://api.weather.gov/alerts/active"; val l = mutableListOf<FeedScope>()
        point?.let { p -> l += FeedScope(POINT_SCOPE + cellId(p), b + "?point=%.4f,%.4f".format(java.util.Locale.US, p.lat, p.lng)) }
        val areas = (listOfNotNull(area) + routeAreas.sorted()).distinct()
        if (areas.isNotEmpty()) l += FeedScope("nws_cap@a_" + areas.joinToString("_"), b + "?area=" + areas.joinToString(","))
        if (l.isEmpty()) l += FeedScope("nws_cap@count", "$b/count")
        return l }
    override fun headers() = super.headers() + ("Accept" to "application/geo+json")
    /** Starting map from CAP severity to the app's display level (Settings-adjustable table, flagged for Chris/Ada review). */
    var severityLevel = mutableMapOf("Extreme" to AlertLevel.TOP, "Severe" to AlertLevel.TOP, "Moderate" to AlertLevel.WATCH,
        "Minor" to AlertLevel.POSSIBLE, "Unknown" to AlertLevel.WATCH)
    override fun parse(body: String, nowMs: Long): List<OfficialItem> {
        val o = JSONObject(body)
        val fs = o.optJSONArray("features") ?: run { require(o.has("total")); return emptyList() }   // /count health body
        // 0.6.92 (FA-35): one bad feature never loses the others; it is kept as an unreadable official alert (covering).
        return (0 until fs.length()).mapNotNull { i -> try { feature(fs.getJSONObject(i)) } catch (e: Exception) { unreadable(fs, i) } } }
    private fun strs(o: JSONObject?, k: String): List<String> = o?.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
    private fun feature(f: JSONObject): OfficialItem? { val p = f.getJSONObject("properties")
        if (p.optString("status") != "Actual") return null
        val event = p.optString("event"); val sev = p.optString("severity", "Unknown"); val mt = p.optString("messageType")
        val params = p.optJSONObject("parameters")
        val vRaw = strs(params, "VTEC"); val parsed = vRaw.mapNotNull(Vtec::parse)
        if (parsed.isNotEmpty() && parsed.none { it.k == 'O' }) return null                              // VTEC k=T/E/X: not a real event
        val vtec = parsed.filter { it.k == 'O' }
        val damage = (strs(params, "tornadoDamageThreat") + strs(params, "flashFloodDamageThreat") + strs(params, "thunderstormDamageThreat"))
            .maxByOrNull { AlertLabel.damageRank(it) }
        val eas = strs(p.optJSONObject("eventCode"), "SAME").firstOrNull()
        val label = AlertLabel.of((vtec.firstOrNull { !it.ends } ?: vtec.firstOrNull())?.sig, event, eas, damage)
        val refs = p.optJSONArray("references")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .map { CapRef(it.optString("identifier"), FeedText.isoMs(it.optString("sent"))) }.filter { it.id.isNotBlank() } } ?: emptyList()
        val geo = p.optJSONObject("geocode"); val g = f.optJSONObject("geometry")
        val geom = try { AreaGeom.fromGeoJson(g) } catch (e: Exception) { null }                         // FA-36: other types = zone-only
        val ends = FeedText.isoMs(p.optString("ends")); val expires = FeedText.isoMs(p.optString("expires"))
        val cap = CapInfo(event.ifBlank { "Official alert" }, label, vtec, refs, p.optString("sender"), p.optString("senderName"), mt, sev,
            strs(geo, "UGC"), strs(geo, "SAME"), strs(p, "affectedZones").map { it.substringAfterLast('/') }, geom,
            FeedText.isoMs(p.optString("onset")) ?: FeedText.isoMs(p.optString("effective")), ends, expires, damage, eas)
        val level = if (mt == "Cancel") AlertLevel.NONE else severityLevel[sev] ?: AlertLevel.WATCH
        val type = FeedText.typeFromWords(event)
        return OfficialItem(feedId, p.optString("id"), FeedText.official(level, p.optString("headline").ifBlank { event }),
            type?.let { Incident(it, event) }, centroid(g), FeedText.isoMs(p.optString("sent")), ends ?: expires, p.optString("areaDesc"), cap = cap) }
    private fun unreadable(fs: JSONArray, i: Int): OfficialItem? {
        val raw = fs.opt(i); val p = (raw as? JSONObject)?.optJSONObject("properties")
        if (p != null && p.has("status") && p.optString("status") != "Actual") return null
        val id = p?.optString("id")?.ifBlank { null } ?: "unreadable-" + raw.toString().hashCode().toUInt().toString(16)
        return OfficialItem(feedId, id, FeedText.official(AlertLevel.WATCH, UNREADABLE), null, null, null, null, p?.optString("areaDesc"),
            cap = CapInfo(UNREADABLE, AlertLabel.OFFICIAL, unreadable = true)) }
    private fun centroid(g: JSONObject?): LatLon? { if (g == null) return null
        return runCatching { val ring: JSONArray = when (g.optString("type")) { "Polygon" -> g.getJSONArray("coordinates").getJSONArray(0)
            "MultiPolygon" -> g.getJSONArray("coordinates").getJSONArray(0).getJSONArray(0); else -> return null }
            var la = 0.0; var lo = 0.0; for (k in 0 until ring.length()) { lo += ring.getJSONArray(k).getDouble(0); la += ring.getJSONArray(k).getDouble(1) }
            LatLon(la / ring.length(), lo / ring.length()) }.getOrNull() }
    companion object { const val POINT_SCOPE = "nws_cap@p_"; const val UNREADABLE = "Official alert (details unreadable)"
        /** Scope / cache id for a ~1 km cell. Hashed so no coordinates are written into keys.json or cache file names. */
        fun cellId(p: LatLon): String = java.security.MessageDigest.getInstance("SHA-256")
            .digest("%.2f_%.2f".format(java.util.Locale.US, p.lat, p.lng).toByteArray()).take(6).joinToString("") { "%02x".format(it) } }
}

/** USGS real-time GeoJSON summary feeds (updated every minute). Not a public alerting channel, so alerting = false. */
class UsgsQuakeFeed(http: HttpFetcher, cache: FeedCache, var feed: String = "2.5_day") : HttpOfficialFeed(http, cache) {
    override val feedId = "usgs"; override val alerting = false
    override val expectedIntervalMin get() = OfficialFeedParams.usgsIntervalMin
    override fun url() = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/$feed.geojson"
    override fun parse(body: String, nowMs: Long): List<OfficialItem> {
        val fs = JSONObject(body).getJSONArray("features")
        return (0 until fs.length()).map { i -> val f = fs.getJSONObject(i); val p = f.getJSONObject("properties")
            val c = f.getJSONObject("geometry").getJSONArray("coordinates"); val mag = p.optDouble("mag").takeIf { !it.isNaN() }
            val level = when { mag == null -> AlertLevel.POSSIBLE; mag >= OfficialFeedParams.usgsTopMag -> AlertLevel.TOP
                mag >= OfficialFeedParams.usgsWatchMag -> AlertLevel.WATCH; else -> AlertLevel.POSSIBLE }
            val place = FeedText.kmToMi(p.optString("place"))
            val magTxt = mag?.let { "M" + "%.1f".format(java.util.Locale.US, it) } ?: "Magnitude unknown"
            val text = "$magTxt earthquake · $place · " + Us.dist(c.optDouble(2)) + " deep"
            OfficialItem(feedId, f.getString("id"), FeedText.official(level, text),
                Incident(IncidentType.EARTHQUAKE, "Earthquake", magnitude = mag, usgsEventId = f.getString("id")),
                LatLon(c.getDouble(1), c.getDouble(0)), p.optLong("time"), null, place) }
    }
}

/**
 * FEMA IPAWS-OPEN public EAS feed (no credentials): Atom index https://apps.fema.gov/IPAWSOPEN_EAS_SERVICE/rest/feed
 * Each entry = event code (title + category label="event"), state FIPS (label="statefips"), link to the CAP message
 * (…/rest/eas/{id}, which returns 403 "already expired" once the message expires). We parse the index only; fetching the
 * CAP body for full text/area is optional and left for Ada. Test codes (RWT/RMT/DMO/NPT) are skipped.
 */
class IpawsEasFeed(http: HttpFetcher, cache: FeedCache, var stateFips: String? = null) : HttpOfficialFeed(http, cache) {
    override val feedId = "ipaws_cap"; override val alerting = true
    override val expectedIntervalMin get() = OfficialFeedParams.ipawsIntervalMin
    override fun url() = "https://apps.fema.gov/IPAWSOPEN_EAS_SERVICE/rest/feed"
    val testCodes = setOf("RWT", "RMT", "DMO", "NPT", "NMN", "ADR")
    val codeType = mapOf("TOR" to IncidentType.TORNADO, "TOA" to IncidentType.TORNADO, "HUW" to IncidentType.HURRICANE, "HUA" to IncidentType.HURRICANE,
        "FFW" to IncidentType.FLOOD, "FLW" to IncidentType.FLOOD, "FFA" to IncidentType.FLOOD, "FLA" to IncidentType.FLOOD, "FRW" to IncidentType.WILDFIRE,
        "EQW" to IncidentType.EARTHQUAKE, "HMW" to IncidentType.CHEMICAL_LEAK, "NUW" to IncidentType.RADIATION, "RHW" to IncidentType.RADIATION)
    override fun parse(body: String, nowMs: Long): List<OfficialItem> {
        val f = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        val doc = f.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(body)))
        val root = doc.documentElement; require(root.localName == "feed" || root.localName == "alerts")
        val es = doc.getElementsByTagNameNS("*", "entry")
        return (0 until es.length).mapNotNull { i -> val e = es.item(i) as org.w3c.dom.Element
            fun t(n: String) = e.getElementsByTagNameNS("*", n).item(0)?.textContent
            val cats = e.getElementsByTagNameNS("*", "category").let { c -> (0 until c.length).associate { k -> val x = c.item(k) as org.w3c.dom.Element; x.getAttribute("label") to x.getAttribute("term") } }
            val code = cats["event"] ?: t("title") ?: return@mapNotNull null
            if (code in testCodes) return@mapNotNull null
            // 0.6.93 (erratum 3, Saxon S8): EAN (national) and EAT (its termination) skip the state filter; no other code does.
            if (code !in AlertTier.IPAWS_T1 && stateFips != null && cats["statefips"] != null && cats["statefips"] != stateFips) return@mapNotNull null
            // 0.6.92 (FA-30): codes ending in E (LAE, TOE, ...) are emergencies = TOP too.
            val level = when { code.endsWith(OfficialFeedParams.ipawsTopSuffix) || code in OfficialFeedParams.ipawsTopCodes || code.endsWith("E") -> AlertLevel.TOP
                code.endsWith(OfficialFeedParams.ipawsWatchSuffix) -> AlertLevel.WATCH; else -> AlertLevel.POSSIBLE }
            OfficialItem(feedId, t("id") ?: code, FeedText.official(level, "Emergency alert ($code) · FEMA IPAWS"),
                codeType[code]?.let { Incident(it, it.word) }, null, FeedText.isoMs(t("updated")), null, cats["statefips"]?.let { "State FIPS $it" },
                cap = CapInfo(EasCodes.name(code), AlertLabel.of(null, null, code), sender = "FEMA IPAWS", senderName = "FEMA IPAWS",
                    easCode = code, stateFips = cats["statefips"])) }
    }
}

/** Hospital diversion (tinkabot §5.4). */
enum class HospState { OPEN, BUSY, DIVERTING, UNKNOWN }
data class HospitalStatus(val name: String, val at: LatLon?, val state: HospState, val source: String, val atMs: Long)
/** Pluggable regional source (e.g. a state EMResource partner feed once an agency grants access). */
fun interface HospitalStatusSource { fun fetch(nowMs: Long): List<HospitalStatus>? }

/**
 * STUB: there is no public, live, credential-free hospital diversion feed in the US (checked 2026-10-14). Juvare EMResource's
 * GET Resource Status API is premium and authenticated; SF EMS publishes diversion HISTORY monthly (data.sfgov.org t4sf-777q),
 * not live status. Until a [HospitalStatusSource] is plugged in this returns no items, live = false, and reports no fresh health
 * (alerting = false, so it never affects GRID_DOWN). Items are always hospitalStatus = true (never a crowd push, PushGate).
 */
class HospitalDiversionFeed(private val source: HospitalStatusSource? = null) : OfficialFeed {
    override val feedId = "hosp_diversion"; override val alerting = false
    override val live get() = source != null
    override val expectedIntervalMin get() = OfficialFeedParams.hospIntervalMin
    override fun poll(prev: FeedHealth?, nowMs: Long): FeedResult {
        val base = (prev ?: FeedHealth(feedId, 0L, expectedIntervalMin, alerting)).copy(expectedIntervalMin = expectedIntervalMin)
        val got = source?.fetch(nowMs) ?: return FeedResult(feedId, emptyList(), base, false, null, "stub: no public hospital diversion source")
        val items = got.map { h -> OfficialItem(feedId, "hosp:${h.name}", AlertDecision(when (h.state) { HospState.DIVERTING -> AlertLevel.WATCH; HospState.BUSY -> AlertLevel.POSSIBLE; else -> AlertLevel.NONE },
            "${h.name}: ${h.state.name.lowercase()} · ${h.source}", setOf(SourceKind.OFFICIAL), hospitalStatus = true), null, h.at, h.atMs, null, null, h) }
        return FeedResult(feedId, items, base.copy(lastGoodMs = nowMs, failedFetches = 0, goodPollsInRow = base.goodPollsInRow + 1, freshSinceMs = base.freshSinceMs ?: nowMs), false, nowMs)
    }
}

/** Polls every feed, keeps their FeedHealth, and runs the existing [FeedMode]. Scheduling (per-feed interval) is the caller's. */
class OfficialFeeds(val feeds: List<OfficialFeed>, val mode: FeedMode = FeedMode()) {
    val health = mutableMapOf<String, FeedHealth>()
    val last = mutableMapOf<String, FeedResult>()
    /** 0.6.31 SKV-06: the user's area; an unreadable (200 + garbage) feed is marked suspect there (OfficialsSuspect.onPoll). */
    @Volatile var suspectArea: LatLon? = null
    /** Poll the given feeds (default all) and return the updated mode. */
    fun poll(nowMs: Long, only: Collection<String>? = null): AlertMode {
        feeds.filter { only == null || it.feedId in only }.forEach { f -> val r = f.poll(health[f.feedId], nowMs); health[f.feedId] = r.health; last[f.feedId] = r
            if (f.live) OfficialsSuspect.onPoll(f.feedId, r.error, suspectArea, nowMs) }
        return refresh(nowMs) }
    /** Re-run mode without polling (staleness advances with time). Stubs never count. */
    fun refresh(nowMs: Long): AlertMode = mode.update(feeds.filter { it.live }.mapNotNull { health[it.feedId] }, nowMs)
    /** Feeds due for a poll at [nowMs]. */
    fun due(nowMs: Long, lastPollMs: Map<String, Long>) = feeds.filter { f -> lastPollMs[f.feedId]?.let { nowMs - it >= f.expectedIntervalMin * 60_000 } ?: true }.map { it.feedId }
    fun staleList(nowMs: Long) = feeds.filter { it.live }.filter { health[it.feedId]?.stale(nowMs) ?: true }.map { it.feedId }
    fun items() = last.values.flatMap { it.items }

    companion object {
        fun default(http: HttpFetcher = UrlFetcher, cache: FeedCache = MemoryFeedCache(), point: LatLon? = null) =
            OfficialFeeds(listOf(NwsAlertsFeed(http, cache, point), UsgsQuakeFeed(http, cache), IpawsEasFeed(http, cache), HospitalDiversionFeed()))
    }
}
