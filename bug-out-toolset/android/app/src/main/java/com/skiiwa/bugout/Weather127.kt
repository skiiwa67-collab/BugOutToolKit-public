package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/**
 * vc126c item 6: weather button (specs b43d547c + af2e5594; legal VERDICT-weather-sources-2026-11-03: NWS GO).
 *  - US primary: NWS api.weather.gov (points -> forecastHourly, alerts/active?point). User-Agent from config, never a personal email.
 *  - Honours Cache-Control max-age / Expires; on 429/503 backs off (Retry-After or 10 min) with NO retry loop; expired alerts dropped.
 *  - Open-Meteo only behind the debug flag (off in release).
 *  - HERE NOW / ALONG ROUTE (forecast at the time you pass each point) / AT DESTINATION (forecast at ETA).
 */
data class WxResp(val code: Int, val body: String?, val maxAgeSec: Long? = null, val retryAfterSec: Long? = null)
fun interface WxFetch { fun get(url: String, headers: Map<String, String>): WxResp }

object WxUrl : WxFetch {
    override fun get(url: String, headers: Map<String, String>): WxResp { var c: java.net.HttpURLConnection? = null
        return try {
            c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 15000; headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }
            WxResp(code, body, Weather127.maxAge(c.getHeaderField("Cache-Control"), c.expiration, System.currentTimeMillis()),
                c.getHeaderField("Retry-After")?.trim()?.toLongOrNull())
        } catch (e: Exception) { WxResp(-1, null) } finally { c?.disconnect() } }
}

data class WxNow(val tempF: Int, val text: String, val icon: String)
data class WxAlert(val event: String, val headline: String, val expiresMs: Long?)
data class WxPoint(val at: LatLon, val etaMs: Long, val text: String, val icon: String, val alert: String?)
data class WxView(val now: WxNow?, val route: List<WxPoint>, val dest: WxNow?, val alerts: List<WxAlert>, val updatedMs: Long)

object Weather127 {
    const val CREDIT_NWS = "Weather data: NOAA National Weather Service (weather.gov)"
    const val CREDIT_OM = "Weather data by Open-Meteo.com"
    const val STALE_MS = 30 * 60_000L
    const val AMBER = 0xFFE69F00
    /** Open-Meteo is a debug-only fallback (legal verdict). */
    val openMeteo: Boolean get() = BuildConfig.DEBUG && devOpenMeteo
    var devOpenMeteo = false
    /** Saxon E-2: always "BugOutToolKit/<ver>"; a contact is appended only for a team/bot address, never a personal mailbox. */
    private val PERSONAL = listOf("gmail.", "googlemail.", "yahoo.", "hotmail.", "outlook.", "live.", "icloud.", "me.com", "aol.", "proton")
    fun userAgent(ver: String, email: String): String { val e = email.trim().lowercase()
        val ok = e.contains('@') && PERSONAL.none { e.substringAfter('@').startsWith(it) || e.substringAfter('@') == it }
        return if (ok) "BugOutToolKit/$ver ($e)" else "BugOutToolKit/$ver" }
    val ua: String get() = userAgent(BuildConfig.VERSION_NAME, BuildConfig.TEAM_EMAIL)

    fun maxAge(cc: String?, expiresMs: Long, nowMs: Long): Long? =
        cc?.let { Regex("""max-age=(\d+)""").find(it)?.groupValues?.get(1)?.toLongOrNull() }
            ?: expiresMs.takeIf { it > 0 }?.let { ((it - nowMs) / 1000).coerceAtLeast(0) }

    fun icon(t: String): String { val s = t.lowercase(); return when {
        "thunder" in s -> "⛈"; "snow" in s || "blizzard" in s -> "❄"; "ice" in s || "freezing" in s || "sleet" in s -> "🧊"
        "rain" in s || "shower" in s || "drizzle" in s -> "🌧"; "fog" in s -> "🌫"; "wind" in s || "breezy" in s -> "💨"
        "cloud" in s || "overcast" in s -> "☁"; else -> "☀" } }
    /** A problem worth showing along the route (never tints the route; up to 3 icons). */
    fun problem(t: String): Boolean { val s = t.lowercase()
        return listOf("thunder", "snow", "blizzard", "ice", "freezing", "sleet", "heavy rain", "fog", "high wind").any { it in s } }

    fun isoMs(s: String?) = s?.takeIf { it.isNotBlank() && it != "null" }?.let { try { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() } catch (e: Exception) { null } }
    fun alerts(body: String, nowMs: Long): List<WxAlert> = try { val fs = JSONObject(body).getJSONArray("features")
        (0 until fs.length()).mapNotNull { i -> val p = fs.getJSONObject(i).getJSONObject("properties")
            val exp = isoMs(p.optString("ends")) ?: isoMs(p.optString("expires"))
            if (exp != null && exp <= nowMs) null else WxAlert(p.optString("event"), p.optString("headline"), exp) } } catch (e: Exception) { emptyList() }
    /** Hourly periods: (startMs, endMs, tempF, shortForecast). */
    fun periods(body: String): List<Pair<LongRange, WxNow>> = try { val a = JSONObject(body).getJSONObject("properties").getJSONArray("periods")
        (0 until a.length()).mapNotNull { i -> val p = a.getJSONObject(i)
            val s = isoMs(p.optString("startTime")) ?: return@mapNotNull null; val e = isoMs(p.optString("endTime")) ?: (s + 3_600_000)
            val f = if (p.optString("temperatureUnit") == "C") (p.optDouble("temperature") * 9 / 5 + 32) else p.optDouble("temperature")
            val t = p.optString("shortForecast"); (s until e) to WxNow(Math.round(f).toInt(), t, icon(t)) } } catch (e: Exception) { emptyList() }
    fun at(ps: List<Pair<LongRange, WxNow>>, ms: Long) = ps.firstOrNull { ms in it.first }?.second ?: ps.lastOrNull()?.takeIf { ms >= it.first.last }?.second

    /** Samples along the route with an ETA per point (distance / speed, floor 45 mph). */
    fun samples(path: List<LatLon>, mph: Double, nowMs: Long, n: Int = 6): List<Pair<LatLon, Long>> {
        if (path.size < 2) return emptyList(); val v = maxOf(mph, 45.0) / 2.23694; var d = 0.0
        val cum = DoubleArray(path.size); for (i in 1 until path.size) { d += haversineKm(path[i - 1], path[i]) * 1000; cum[i] = d }
        return (1..n).map { k -> val t = d * k / n; val i = cum.indexOfFirst { it >= t }.coerceAtLeast(0); path[i] to (nowMs + (t / v * 1000).toLong()) }
    }

    class Client(private val f: WxFetch, private val clock: () -> Long = System::currentTimeMillis) {
        private val cache = HashMap<String, Pair<String, Long>>(); var blockedUntil = 0L; var fetches = 0
        fun get(url: String): String? { val now = clock(); cache[url]?.let { (b, exp) -> if (now < exp) return b }
            if (now < blockedUntil) return cache[url]?.first
            fetches++; val r = f.get(url, mapOf("User-Agent" to ua, "Accept" to "application/geo+json"))
            if (r.code == 429 || r.code == 503) { blockedUntil = now + (r.retryAfterSec ?: 600) * 1000; return cache[url]?.first }   // back off, no retry loop
            if (r.code !in 200..299 || r.body == null) return cache[url]?.first
            cache[url] = r.body to (now + (r.maxAgeSec ?: 300) * 1000); return r.body }
        private val hourly = HashMap<String, String?>()
        private fun key(p: LatLon) = "%.2f,%.2f".format(java.util.Locale.US, p.lat, p.lng)
        fun hourlyFor(p: LatLon): List<Pair<LongRange, WxNow>> { val k = key(p)
            val u = hourly.getOrPut(k) { get("https://api.weather.gov/points/$k")?.let { try { JSONObject(it).getJSONObject("properties").optString("forecastHourly").ifBlank { null } } catch (e: Exception) { null } } }
            return u?.let { get(it) }?.let { periods(it) } ?: emptyList() }
        fun view(here: LatLon, route: List<LatLon>?, mph: Double): WxView { val now = clock()
            val al = get("https://api.weather.gov/alerts/active?point=${key(here)}")?.let { alerts(it, now) } ?: emptyList()
            val hn = at(hourlyFor(here), now)
            val pts = route?.let { samples(it, mph, now) } ?: emptyList()
            val rp = pts.mapNotNull { (p, eta) -> at(hourlyFor(p), eta)?.let { w -> WxPoint(p, eta, w.text, w.icon, if (problem(w.text)) w.text else null) } }
            val dest = pts.lastOrNull()?.let { (p, eta) -> at(hourlyFor(p), eta) }
            return WxView(hn, rp, dest, al, now) }
    }
    fun routeIcons(v: WxView) = v.route.filter { it.alert != null }.take(3)
    fun alertAhead(v: WxView) = v.alerts.isNotEmpty() || v.route.any { it.alert != null }
    fun stale(v: WxView, nowMs: Long) = nowMs - v.updatedMs > STALE_MS
    var last by mutableStateOf<WxView?>(null)
}

/** 48dp chip, top-left under the banner; hidden with no data; amber "!" when an alert is ahead; grey "⟳" when older than 30 min. */
@Composable
fun WeatherChip127(here: LatLon?, route: List<LatLon>?, mph: Double, nowMs: Long, top: androidx.compose.ui.unit.Dp = 112.dp) {
    val client = remember { Weather127.Client(WxUrl) }; var open by remember { mutableStateOf(false) }
    val k = here?.let { "%.2f,%.2f".format(java.util.Locale.US, it.lat, it.lng) }
    LaunchedEffect(k, route?.size, nowMs / Weather127.STALE_MS) { if (here != null) Weather127.last = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { try { client.view(here, route, mph) } catch (e: Exception) { null } } ?: Weather127.last }
    // vc132: the Why pill sits at the left edge under the banner; the chip moves to the right column (v1-e) or stacks under the pill.
    val d = androidx.compose.ui.platform.LocalDensity.current.density; var origin by remember { mutableStateOf(0f) }; var pillBottom by remember { mutableStateOf(-1f) }
    val bannerBottom = KeepOut.rects["banner"]?.let { it.bottom / d - origin } ?: (top.value - 8f)
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot().top / d }) {
        WhyPill132(bannerBottom + 8f) { pillBottom = if (it < 0f) -1f else it - origin }
        val v = Weather127.last ?: return@Box; val n = v.now ?: return@Box; val st = Weather127.stale(v, nowMs)
        val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat(); val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val label = n.icon + " " + n.tempF + "°"; val fullW = 24f + label.length * 10f * fs
        val spot = WxPlace132.place(KeepOut.rects[MapRail119.KEY]?.let { it.bottom / d - origin }, KeepOut.rects[MapRail119.ETA_KEY]?.let { it.top / d - origin }, h, fullW,
            pillBottom.takeIf { it >= 0f }, maxOf(bannerBottom, top.value - 8f))
        if (spot.mode != WxPlace132.Mode.HIDDEN) { val right = spot.mode != WxPlace132.Mode.STACK; val iconOnly = spot.mode == WxPlace132.Mode.RIGHT_ICON
        Row(Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart).padding(start = 8.dp, end = 8.dp, top = spot.topDp.dp).height(48.dp)
            .then(if (right) Modifier.widthIn(max = WxPlace132.MAX_W_DP.dp) else Modifier).background(if (st) Color(0xFF616161) else Color(0xE6202124), RoundedCornerShape(24.dp))
            .clickable { open = true }.padding(horizontal = if (right) 8.dp else 12.dp).testTag("wxChip").semantics { contentDescription = "Weather " + n.tempF + " degrees" }, verticalAlignment = Alignment.CenterVertically) {
            Text(if (iconOnly) n.icon else label, color = Color.White, fontSize = if (right) 16.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            if (st && !right) Text(" ⟳", color = Color.White, fontSize = 18.sp)
            if (Weather127.alertAhead(v)) Text(" !", color = Color(Weather127.AMBER), fontSize = 18.sp, fontWeight = FontWeight.Bold) } }
        if (open) WeatherSheet127(v) { open = false } }
}

@Composable
fun WeatherSheet127(v: WxView, close: () -> Unit) {
    Box(Modifier.fillMaxSize().clickable { close() }) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f).background(Color(0xFF202124), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).clickable { }.padding(16.dp).testTag("wxSheet")) {
            WxH127("HERE NOW"); v.now?.let { WxT127("${it.icon} ${it.tempF}° ${it.text}") }; v.alerts.forEach { Text("! ${it.event}", color = Color(Weather127.AMBER), fontSize = 16.sp) }
            Spacer(Modifier.height(8.dp)); WxH127("ALONG ROUTE"); val ic = Weather127.routeIcons(v)
            if (ic.isEmpty()) WxT127("Nothing expected") else ic.forEach { p -> Row { Text(p.icon, fontSize = 28.sp); WxT127(" " + (p.alert ?: "") + " · " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(p.etaMs))) } }
            v.dest?.let { Spacer(Modifier.height(8.dp)); WxH127("AT DESTINATION"); WxT127("${it.icon} ${it.tempF}° ${it.text}") }
            Spacer(Modifier.weight(1f))
            Text("Last updated " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(v.updatedMs)), color = Color(0xFFBDBDBD), fontSize = 16.sp)
            Text(if (Weather127.openMeteo) Weather127.CREDIT_OM else Weather127.CREDIT_NWS, color = Color(0xFFBDBDBD), fontSize = 16.sp) } }
}

@Composable private fun WxH127(s: String) = Text(s, color = Color(0xFFBDBDBD), fontSize = 16.sp, fontWeight = FontWeight.Bold)
@Composable private fun WxT127(s: String) = Text(s, color = Color.White, fontSize = 18.sp)
