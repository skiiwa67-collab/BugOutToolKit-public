package com.skiiwa.bugout

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** 0.6.52 #6: saved places for the Map drawer (Home lives in HomeStore; Work + custom places here). */
/** 0.6.82: [note] is phone-only (pin edit sheet); never sent over mesh. */
data class Place(val name: String, val at: LatLon, val note: String = "")

object Places {
    const val WORK = "Work"
    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').trim().take(PinEdit.NAME_MAX)
    /** 0.6.82: optional 4th field = note, with \\ \t \n escaped. */
    fun escNote(s: String) = s.take(PinEdit.NOTE_MAX).replace("\\", "\\\\").replace("\t", "\\t").replace("\r", "").replace("\n", "\\n")
    fun unescNote(s: String): String { val b = StringBuilder(); var i = 0
        while (i < s.length) { val c = s[i]; if (c == '\\' && i + 1 < s.length) { b.append(when (s[i + 1]) { 'n' -> '\n'; 't' -> '\t'; else -> s[i + 1] }); i += 2 } else { b.append(c); i++ } }
        return b.toString() }
    fun encode(ps: List<Place>) = ps.joinToString("\n") { "${clean(it.name)}\t${it.at.lat}\t${it.at.lng}" + (if (it.note.isNotEmpty()) "\t" + escNote(it.note) else "") }
    fun decode(s: String?): List<Place> = s.orEmpty().lines().mapNotNull { l -> l.split('\t').takeIf { it.size == 3 || it.size == 4 }?.let { p ->
        val la = p[1].toDoubleOrNull(); val lo = p[2].toDoubleOrNull(); if (la == null || lo == null || p[0].isBlank()) null else Place(p[0], LatLon(la, lo), p.getOrNull(3)?.let(::unescNote).orEmpty()) } }
    /** Same name replaces (so "Work" is one place); Work sorts first. */
    fun upsert(ps: List<Place>, p: Place): List<Place> = (ps.filterNot { it.name.equals(p.name, true) } + p.copy(name = clean(p.name))).sortedWith(compareBy({ it.name != WORK }, { it.name.lowercase() }))
    fun nextName(ps: List<Place>) = generateSequence(1) { it + 1 }.map { "Place $it" }.first { n -> ps.none { it.name.equals(n, true) } }
    fun load(c: Context) = decode(c.getSharedPreferences("bugout", 0).getString("places", null))
    fun save(c: Context, ps: List<Place>) = c.getSharedPreferences("bugout", 0).edit().putString("places", encode(ps)).apply()
    /** Map camera center, updated when the camera settles (BugOutMap). Compose state so "Add place" enables as soon as it is known (tinkabot 10). */
    var mapCenter by androidx.compose.runtime.mutableStateOf<LatLon?>(null)
    /** 0.6.79: the settled camera, with whether the user panned to it (Family "their spot" uses only a panned spot). */
    var mapCam by androidx.compose.runtime.mutableStateOf<CamState?>(null)

    // ---- privacy (Perseus/Saxon): never show 5-decimal coordinates; a label, a street, or a ~1 km rounded value ----
    fun rounded(l: LatLon) = "~%.2f, %.2f".format(l.lat, l.lng)
    /** Saved place within ~60 m, or the same name → the duplicate warning. */
    fun duplicateOf(ps: List<Place>, name: String, at: LatLon): Place? = ps.firstOrNull { it.name.equals(name.trim(), true) } ?: ps.firstOrNull { haversineKm(it.at, at) < 0.06 }
    fun addrKey(l: LatLon) = "addr:%.4f,%.4f".format(l.lat, l.lng)
    fun cachedAddress(c: Context, l: LatLon): String? = c.getSharedPreferences("bugout", 0).getString(addrKey(l), null)

    // ---- online search (OpenStreetMap Nominatim) ----
    data class Hit(val place: Place, val line: String, val meters: Double?)
    /** display_name + address parts → "Name" and "City, ST"; dedupes identical names; sorted nearest first from [from]. */
    fun parseNominatim(json: String): List<Place> = parseHits(json, null).map { it.place }
    fun parseHits(json: String, from: LatLon?): List<Hit> = runCatching { val a = org.json.JSONArray(json)
        (0 until a.length()).mapNotNull { i -> val o = a.getJSONObject(i)
            val la = o.optString("lat").toDoubleOrNull(); val lo = o.optString("lon").toDoubleOrNull()
            if (la == null || lo == null) null else { val ad = o.optJSONObject("address"); val dn = o.optString("display_name")
                val city = ad?.let { listOf("city", "town", "village", "hamlet", "county").firstNotNullOfOrNull { k -> it.optString(k).takeIf { v -> v.isNotBlank() } } }
                val st = ad?.optString("ISO3166-2-lvl4")?.substringAfter("-")?.takeIf { it.length in 2..3 } ?: ad?.optString("state")?.takeIf { it.isNotBlank() }
                val at = LatLon(la, lo)
                Hit(Place(dn.substringBefore(",").take(60).ifBlank { dn.take(60) }, at), listOfNotNull(city, st).joinToString(", ").ifBlank { dn.substringAfter(", ").take(60) },
                    from?.let { haversineKm(it, at) * 1000.0 }) } }
            .distinctBy { it.place.name.lowercase() + "|" + it.line.lowercase() }.sortedBy { it.meters ?: 0.0 } }.getOrDefault(emptyList())
    fun dist(m: Double?) = if (m == null) "" else Us.scale(m)   // user's units (mi/ft or km/m)
    /** Map-view biased URL (viewbox ±0.5°). [bounded] = only inside the box (local pass). */
    fun searchUrl(q: String, near: LatLon?, bounded: Boolean = false): String = "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=10&q=" + java.net.URLEncoder.encode(q.trim(), "UTF-8") +
        (near?.let { "&viewbox=%.4f,%.4f,%.4f,%.4f".format(it.lng - 0.5, it.lat + 0.5, it.lng + 0.5, it.lat - 0.5) + (if (bounded) "&bounded=1" else "") } ?: "")
    /** 0.6.76 (Chris 0d): "Estes" found no Estes Express terminal. Cause: Nominatim ranks by global importance, so the unbounded
     *  results fill up with streets/parks/a prison named Estes; the Dallas terminal (OSM name just "Estes") only appears in a
     *  bounded local query. Fix: local bounded pass first, then the wide pass, plus the full carrier name for freight brands. */
    val BRANDS = mapOf("estes" to "Estes Express Lines", "odfl" to "Old Dominion Freight Line", "old dominion" to "Old Dominion Freight Line",
        "saia" to "Saia LTL Freight", "xpo" to "XPO Logistics", "abf" to "ABF Freight", "fedex freight" to "FedEx Freight", "yrc" to "YRC Freight",
        "r+l" to "R+L Carriers", "rl carriers" to "R+L Carriers", "tforce" to "TForce Freight", "southeastern" to "Southeastern Freight Lines", "averitt" to "Averitt Express")
    fun queries(q: String, near: LatLon?): List<String> { val k = q.trim().lowercase()
        val brand = BRANDS[k]?.takeIf { !it.equals(q.trim(), true) }
        return listOfNotNull(near?.let { searchUrl(q, it, true) }, searchUrl(q, near), brand?.let { b -> near?.let { searchUrl(b, it, true) } }, brand?.let { searchUrl(it, near) }) }
    /** Merge passes: one hit per ~50 m point, nearest first. */
    fun merge(lists: List<List<Hit>>): List<Hit> { val out = mutableListOf<Hit>()
        lists.flatten().forEach { h -> if (out.none { haversineKm(it.place.at, h.place.at) < 0.05 }) out += h }
        return out.sortedBy { it.meters ?: 0.0 }.take(15) }
    /** Offline vs service error are told apart (tinkabot 8). */
    fun errorText(t: Throwable?, http: Int?, online: Boolean? = null): String = when {
        http != null && http == 429 -> "Search is busy (rate limited). Try again in a minute."
        http != null -> "Search service error (HTTP $http). Try again later."
        // vc115 B: with a validated network, a DNS/connect failure is the server not answering, never "offline now"
        online == true && (t is java.net.UnknownHostException || t is java.net.ConnectException || t is java.net.NoRouteToHostException) -> "Search couldn't reach the server. Check the connection and try again."
        t is java.net.UnknownHostException || t is java.net.ConnectException || t is java.net.NoRouteToHostException -> "Search needs internet (offline now). Saved places still work."
        t is java.net.SocketTimeoutException -> "Search timed out. Try again."
        else -> "Search failed (${t?.javaClass?.simpleName ?: "error"})." }
    /** Nominatim policy: identify the app + a contact (project URL, never a personal email). */
    const val CONTACT = "https://github.com/skiiwa67-collab/cellular-disaster-logistics"
    const val OSM_CREDIT = "© OpenStreetMap contributors"
    fun userAgent(ver: String) = "BugOutToolKit/$ver (Android; offline-first disaster app; +$CONTACT)"
    /** 0.6.53 (tinkabot): Nominatim usage policy = max 1 request/second app-wide. Blocks the IO caller until its slot. */
    object Gate { const val MIN_GAP_MS = 1100L; private var next = 0L
        @Synchronized fun waitMs(now: Long): Long { val w = maxOf(0L, next - now); next = maxOf(now, next) + MIN_GAP_MS; return w } }
    /** vc115 B: set once by the activity; lets [get] bind to the validated network and tell offline from a server miss. */
    @Volatile var appCtx: Context? = null
    const val RETRY_MS = 1500L
    /** Transient network failures get exactly one retry (DNS cold start, network handover). */
    fun retryable(t: Throwable?) = t is java.net.UnknownHostException || t is java.net.ConnectException || t is java.net.SocketTimeoutException || t is java.net.NoRouteToHostException
    /** Class + message only, decimals scrubbed: never a coordinate in a log. */
    fun logLine(t: Throwable) = t.javaClass.simpleName + ": " + (t.message ?: "").replace(Regex("-?\\d+\\.\\d{2,}"), "#").take(120)
    private fun net(): Pair<android.net.Network?, Boolean?> = runCatching { val cm = appCtx?.getSystemService(android.net.ConnectivityManager::class.java) ?: return null to null
        val n = cm.activeNetwork; n to (n != null && cm.getNetworkCapabilities(n)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) }.getOrDefault(null to null)
    internal fun get(url: String): Pair<String?, String?> { var last: Pair<String?, String?> = null to null
        for (attempt in 0..1) { var c: java.net.HttpURLConnection? = null; var fail: Throwable? = null
            Gate.waitMs(System.currentTimeMillis()).let { if (it > 0) Thread.sleep(it) }
            val (n, online) = net()
            last = try { val u = java.net.URL(url); c = ((n?.openConnection(u) ?: u.openConnection()) as java.net.HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000
                    setRequestProperty("User-Agent", userAgent(BuildConfig.VERSION_NAME)) }
                val code = c.responseCode; if (code != 200) null to errorText(null, code, online) else c.inputStream.bufferedReader().use { it.readText() } to null
            } catch (t: Throwable) { fail = t; BLog.i("BugOutSearch") { "fail try=$attempt online=$online ${logLine(t)}" }; null to errorText(t, null, online) } finally { c?.disconnect() }
            if (fail == null || !retryable(fail) || attempt == 1) return last
            Thread.sleep(RETRY_MS) }
        return last }
    fun search(q: String, near: LatLon? = mapCenter): Pair<List<Hit>, String?> { var err: String? = null; var any = false
        val lists = queries(q, near).map { u -> val (body, e) = get(u); if (body == null) { err = err ?: e; emptyList() } else { any = true; parseHits(body, near) } }
        if (!any) return emptyList<Hit>() to err
        val r = merge(lists); return r to (if (r.isEmpty()) "No match. Try a fuller address." else null) }
    /** Street + city for a saved place (cached per ~10 m); null offline. */
    fun reverse(c: Context, l: LatLon): String? { cachedAddress(c, l)?.let { return it }
        val (body, _) = get("https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=17&lat=%.5f&lon=%.5f".format(l.lat, l.lng)); body ?: return null
        return runCatching { val ad = org.json.JSONObject(body).getJSONObject("address")
            val road = ad.optString("road").takeIf { it.isNotBlank() }; val city = listOf("city", "town", "village", "county").firstNotNullOfOrNull { k -> ad.optString(k).takeIf { it.isNotBlank() } }
            listOfNotNull(road?.let { "near $it" }, city).joinToString(", ").takeIf { it.isNotBlank() } }.getOrNull()
            ?.also { c.getSharedPreferences("bugout", 0).edit().putString(addrKey(l), it).apply() } }
}
