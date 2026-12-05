package com.skiiwa.bugout

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * vc122 search (Chris: "end user doesnt care how its found, just that it IS found using misspells, not full names or address or vague references").
 * 1a local sources first (saved places, Home/Work, kept pins, imported places, recents) with a typo-tolerant match;
 * 1b Nominatim biased to the user (bounded viewbox around the fix / last fix / map centre, then unbounded), everything sorted by distance;
 * 1c a 5-digit US ZIP in the query strongly prefers hits in that postcode; 1d TomTom Fuzzy Search (lat/lon bias, typeahead) when a key is
 * configured, merged + deduped with Nominatim (~60 m / same name). Pure logic first (unit-tested with fake engines); the network last.
 * Never logs a query, a point, a name or the key.
 */
object Search122 {
    enum class Src { LOCAL, PACK, OSM, TOMTOM }
    data class Found(val place: Place, val line: String, val zip: String? = null, val src: Src = Src.OSM)
    /** One engine pass: hits, or null + the user-facing error text. */
    data class Pass(val hits: List<Found>?, val err: String? = null)
    data class Out(val hits: List<Places.Hit>, val why: String?, val used: Set<Src>)
    /** Online engines, faked in tests. [osm] = (query, bias, bounded); [tomtom] = null when no key is configured. */
    class Engines(val osm: (String, LatLon?, Boolean) -> Pass, val tomtom: ((String, LatLon?) -> Pass)?)

    // ---- query words ----
    /** Words that describe a kind of place or a direction, never a name: dropped before matching and for the core query. */
    val GENERIC = setOf("terminal", "terminals", "depot", "yard", "dock", "docks", "facility", "location", "office", "store", "shop", "the", "a", "an",
        "near", "nearby", "nearest", "closest", "by", "at", "in", "of", "on", "around", "me", "north", "south", "east", "west", "n", "s", "e", "w",
        "ne", "nw", "se", "sw", "northeast", "northwest", "southeast", "southwest")
    val ABBR = mapOf("blvd" to "boulevard", "st" to "street", "ave" to "avenue", "av" to "avenue", "rd" to "road", "dr" to "drive", "hwy" to "highway",
        "fwy" to "freeway", "pkwy" to "parkway", "ln" to "lane", "ct" to "court", "pl" to "place", "cir" to "circle", "trl" to "trail", "expy" to "expressway",
        "ft" to "fort", "mt" to "mount", "ctr" to "center", "intl" to "international", "natl" to "national", "hosp" to "hospital")
    /** Street-name endings that people run together ("lonestar" = "Lone Star", "oakridge" = "Oak Ridge"). */
    val SUFFIXES = listOf("star", "wood", "field", "view", "land", "brook", "ridge", "lake", "hill", "hills", "dale", "side", "crest", "park", "mont",
        "haven", "glen", "creek", "bend", "point", "port", "ford", "gate", "stone", "water", "spring", "springs", "meadow", "grove", "valley", "forest", "bridge", "hollow")
    /** Common place / brand words a misspelling is corrected toward (plus local names and the freight brands). */
    val VOCAB = listOf("concentra", "urgent", "care", "walmart", "target", "kroger", "costco", "walgreens", "mcdonalds", "whataburger", "starbucks", "quiktrip",
        "pilot", "flying", "loves", "petro", "bucees", "depot", "lowes", "autozone", "oreilly", "chevron", "exxon", "valero", "racetrac", "murphy", "albertsons",
        "hospital", "pharmacy", "emergency", "clinic", "medical", "center", "shelter", "church", "school", "library", "station", "airport", "express", "freight")
    fun norm(s: String) = Search116.norm(s)
    fun tol(n: Int) = Search116.tol(n)
    /** A 5-digit token that is not the first word (so a 5-digit house number is never taken for a ZIP). */
    fun zipOf(q: String): String? = norm(q).withIndex().lastOrNull { it.index > 0 && it.value.matches(Regex("\\d{5}")) }?.value
    /** The words that must be found: generic words and the ZIP dropped. */
    fun content(q: String): List<String> { val z = zipOf(q); return norm(q).filter { it !in GENERIC && it != z } }
    fun split(w: String): String? = if (w.any { it.isDigit() } || w.length < 6) null
        else SUFFIXES.firstOrNull { w.endsWith(it) && w.length - it.length >= 3 }?.let { w.dropLast(it.length) + " " + it }
    /** Closest vocabulary word for a misspelt word (5+ letters, 1..tol edits), else the word itself. */
    fun fix(w: String, vocab: Collection<String>): String { if (w.length < 5 || w.any { it.isDigit() } || w in vocab || w in GENERIC || w in ABBR) return w
        return vocab.filter { it.length >= 5 }.map { it to Search116.lev(w, it) }.filter { it.second in 1..tol(maxOf(w.length, it.first.length)) }.minByOrNull { it.second }?.first ?: w }
    fun vocab(localNames: List<String>) = (VOCAB + Places.BRANDS.keys.flatMap(::norm) + Places.BRANDS.values.flatMap(::norm) + localNames.flatMap(::norm)).filter { it.length >= 3 }.toSet()
    /** Freight brand named in the query ("estes terminal" -> Estes Express Lines), with the words left over. */
    fun brandOf(q: String): Pair<String, List<String>>? { val ws = norm(q)
        for ((k, full) in Places.BRANDS) { val kw = norm(k); if (kw.isEmpty()) continue
            val i = ws.windowed(kw.size).indexOf(kw); if (i >= 0) return full to (ws.take(i) + ws.drop(i + kw.size)).filter { it !in GENERIC } }
        return null }
    /** Ordered distinct query variants (at most 4): as typed; misspellings + run-together words fixed; the brand form; the core words. */
    fun variants(q: String, vocab: Collection<String>): List<String> { val ws = norm(q); val t = q.trim()
        val fixed = ws.map { split(it) ?: fix(it, vocab) }.joinToString(" ")
        val brand = brandOf(fixed)?.let { (b, rest) -> listOf((listOf(b) + rest).joinToString(" "), b) }.orEmpty()
        val core = content(fixed).joinToString(" ")
        return (listOf(t, fixed) + brand + listOf(core)).filter { it.isNotBlank() && norm(it).any { w -> w.any(Char::isLetter) } || it == t }
            .distinctBy { norm(it).joinToString(" ") }.take(4) }

    // ---- matching + ranking ----
    private fun wordHit(w: String, ns: List<String>): Boolean { val a = ABBR[w]
        if (ns.any { n -> n == w || n == a || ABBR[n] == w || (w.length >= 3 && !w.all(Char::isDigit) && n.startsWith(w)) ||
                (!w.any(Char::isDigit) && Search116.lev(w, n) <= tol(maxOf(w.length, n.length))) }) return true
        if (w.any(Char::isDigit)) return false
        return ns.zipWithNext().any { (x, y) -> val j = x + y; j == w || Search116.lev(w, j) <= tol(maxOf(w.length, j.length)) } }
    /** Share of the content words found in the hit's name + line (1.0 when the query is only generic words). */
    fun score(q: String, f: Found): Double { val cs = content(q); if (cs.isEmpty()) return 1.0
        val ns = norm(f.place.name + " " + f.line); return cs.count { wordHit(it, ns) || wordHit(split(it) ?: it, ns) }.toDouble() / cs.size }
    fun isBrandHit(q: String, f: Found): Boolean { val b = brandOf(q) ?: return false; val n = f.place.name.trim()
        return n.contains(b.first, true) || Places.BRANDS.entries.any { it.value == b.first && n.equals(it.key, true) } }
    /** 0 = ZIP matches (or no ZIP asked), 1 = hit has no postcode, 2 = a different postcode. */
    fun zipRank(zip: String?, f: Found) = when { zip == null -> 0; f.zip == null -> 1; f.zip.take(5) == zip -> 0; else -> 2 }
    fun meters(from: LatLon?, at: LatLon) = from?.let { haversineKm(it, at) * 1000.0 }
    /** One hit per ~60 m point, or per name within 250 m; earlier lists win (local, pack, TomTom, OSM). */
    fun dedupe(fs: List<Found>): List<Found> { val out = mutableListOf<Found>()
        fs.forEach { h -> if (out.none { haversineKm(it.place.at, h.place.at) < 0.06 || (it.place.name.equals(h.place.name, true) && haversineKm(it.place.at, h.place.at) < 0.25) }) out += h }
        return out }
    /** Local close matches: every content word found in the name (or the recent's address). */
    fun localHits(q: String, local: List<Found>, from: LatLon?): List<Found> { val cs = content(q).ifEmpty { return emptyList() }
        return local.filter { f -> val ns = norm(f.place.name + " " + f.line); cs.all { wordHit(it, ns) } }.sortedBy { meters(from, it.place.at) ?: 0.0 } }
    /** Online + pack hits: ZIP first (1c), then the brand / all-words matches, then the rest; nearest first inside each band.
     *  Hits matching none of the words are dropped when anything matches. */
    fun rank(q: String, fs: List<Found>, from: LatLon?): List<Found> { val zip = zipOf(q)
        val scored = fs.map { it to score(q, it) }; val keep = if (scored.any { it.second > 0 }) scored.filter { it.second > 0 } else scored
        return keep.sortedWith(compareBy<Pair<Found, Double>>({ zipRank(zip, it.first) }, { when { isBrandHit(q, it.first) -> 0; it.second >= 0.999 -> 1; else -> 2 } }, { meters(from, it.first.place.at) ?: 0.0 }))
            .map { it.first } }
    fun toHit(f: Found, from: LatLon?) = Places.Hit(f.place, f.line, meters(from, f.place.at))

    /** The whole search. Local first (top 5), then pack + online ranked. Nominatim: bounded passes over the variants until 3 matching hits,
     *  unbounded only when the bounded passes found nothing that matches; TomTom: the typed query plus the best fixed variant. */
    fun search(q: String, from: LatLon?, local: List<Found>, pack: List<Found>, e: Engines): Out { val used = mutableSetOf<Src>()
        val vs = variants(q, vocab(local.map { it.place.name })); var err: String? = null; var any = false
        val tt = mutableListOf<Found>(); e.tomtom?.let { t -> (listOf(vs[0]) + vs.drop(1).take(2)).distinct().take(2).forEach { v -> val p = t(v, from)
            if (p.hits == null) err = err ?: p.err else { any = true; tt += p.hits } } }
        if (tt.isNotEmpty()) used += Src.TOMTOM
        val osm = mutableListOf<Found>(); fun good() = (osm + tt).count { score(q, it) > 0 }
        fun pass(v: String, bounded: Boolean) { val p = e.osm(v, from, bounded); if (p.hits == null) err = err ?: p.err else { any = true; osm += p.hits } }
        if (from != null) for ((i, v) in vs.withIndex()) { if (i > 0 && good() >= 3) break; pass(v, true) }
        if (from == null || osm.none { score(q, it) > 0 } && good() < 3) vs.take(2).forEach { if (osm.none { o -> score(q, o) > 0 }) pass(it, false) }
        val loc = localHits(q, local, from).take(MyPins.INLINE_HITS); if (loc.isNotEmpty()) used += Src.LOCAL
        if (pack.isNotEmpty()) used += Src.PACK; if (osm.isNotEmpty()) used += Src.OSM
        val ranked = rank(q, dedupe(pack + tt + osm), from)
        val all = dedupe(loc + ranked).take(15).map { toHit(it, from) }
        val why = when { all.isNotEmpty() -> null; !any -> err; else -> "No match. Try a fuller address." }
        return Out(all, why, used) }

    // ---- attribution (the only copy change: the line names the sources actually used) ----
    /** Sources of the last search, shown in the Places sheet attribution line. */
    var lastUsed by mutableStateOf(setOf(Src.OSM))
    fun credit(used: Set<Src> = lastUsed) = "Search results " + listOfNotNull(Places.OSM_CREDIT.takeIf { Src.OSM in used || Src.TOMTOM !in used }, TOMTOM_CREDIT.takeIf { Src.TOMTOM in used }).joinToString(" · ")
    const val TOMTOM_CREDIT = "Powered by TomTom ${Traffic.ATTRIBUTION}"

    // ---- parsers (org.json) ----
    fun city(ad: org.json.JSONObject?) = ad?.let { listOf("city", "town", "village", "hamlet", "municipality", "county").firstNotNullOfOrNull { k -> it.optString(k).takeIf { v -> v.isNotBlank() } } }
    fun parseNom(json: String): List<Found> = runCatching { val a = org.json.JSONArray(json)
        (0 until a.length()).mapNotNull { i -> val o = a.getJSONObject(i)
            val la = o.optString("lat").toDoubleOrNull(); val lo = o.optString("lon").toDoubleOrNull(); if (la == null || lo == null) return@mapNotNull null
            val ad = o.optJSONObject("address"); val dn = o.optString("display_name"); val c = city(ad)
            val st = ad?.optString("ISO3166-2-lvl4")?.substringAfter("-")?.takeIf { it.length in 2..3 } ?: ad?.optString("state")?.takeIf { it.isNotBlank() }
            val first = dn.substringBefore(",").trim(); val hn = ad?.optString("house_number").orEmpty(); val road = ad?.optString("road").orEmpty()
            val name = (if (first == hn && road.isNotBlank()) "$hn $road" else first).take(60).ifBlank { dn.take(60) }
            Found(Place(name, LatLon(la, lo)), listOfNotNull(c, st).joinToString(", ").ifBlank { dn.substringAfter(", ").take(60) }, ad?.optString("postcode")?.takeIf { it.isNotBlank() }, Src.OSM) } }
        .getOrDefault(emptyList())
    fun parseTomTom(json: String): List<Found> = runCatching { val a = org.json.JSONObject(json).getJSONArray("results")
        (0 until a.length()).mapNotNull { i -> val o = a.getJSONObject(i); val p = o.optJSONObject("position") ?: return@mapNotNull null
            val ad = o.optJSONObject("address"); val poi = o.optJSONObject("poi")
            val brand = poi?.optJSONArray("brands")?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }
            val pn = poi?.optString("name")?.takeIf { it.isNotBlank() }
            val street = listOfNotNull(ad?.optString("streetNumber")?.takeIf { it.isNotBlank() }, ad?.optString("streetName")?.takeIf { it.isNotBlank() }).joinToString(" ")
            val name = when { pn != null && brand != null && !pn.contains(brand, true) -> "$brand · $pn"; pn != null -> pn; street.isNotBlank() -> street
                else -> ad?.optString("freeformAddress").orEmpty().substringBefore(",") }.take(60).ifBlank { return@mapNotNull null }
            val c = ad?.optString("municipality")?.takeIf { it.isNotBlank() }; val st = ad?.optString("countrySubdivision")?.takeIf { it.isNotBlank() }
            Found(Place(name, LatLon(p.getDouble("lat"), p.getDouble("lon"))), listOfNotNull(c, st).joinToString(", "), ad?.optString("postalCode")?.takeIf { it.isNotBlank() }, Src.TOMTOM) } }
        .getOrDefault(emptyList())
    const val TT_HOST = "https://api.tomtom.com/search/2/search/"
    /** TomTom Fuzzy Search: typeahead, lat/lon bias, US. The key is appended last and this string is never logged. */
    fun tomtomUrl(q: String, near: LatLon?, key: String) = TT_HOST + java.net.URLEncoder.encode(q.trim(), "UTF-8").replace("+", "%20") + ".json?typeahead=true&limit=10&countrySet=US&language=en-US" +
        (near?.let { "&lat=%.5f&lon=%.5f".format(java.util.Locale.US, it.lat, it.lng) } ?: "") + "&key=" + java.net.URLEncoder.encode(key, "UTF-8")

    // ---- network + context wrappers ----
    /** TomTom GET: never logs the URL, the key or an exception message (only the class). */
    private fun ttGet(url: String): Pass { var c: java.net.HttpURLConnection? = null
        return try { c = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
            val code = c.responseCode; Key124.record(Key124.SEARCH, code, if (code == 200) "ok" else c.responseMessage)   // vc124: state from the real call
            if (code != 200) Pass(null, Places.errorText(null, code)) else Pass(parseTomTom(c.inputStream.bufferedReader().use { it.readText() }))
        } catch (t: Throwable) { BLog.i("BugOutSearch") { "tomtom fail ${t.javaClass.simpleName}" }; Key124.record(Key124.SEARCH, null, t.javaClass.simpleName); Pass(null, Places.errorText(t, null)) } finally { c?.disconnect() } }
    fun engines(ctx: Context): Engines = engines(runCatching { TrafficKey.get(ctx) }.getOrDefault("").ifEmpty { BuildConfig.TOMTOM_KEY })
    fun engines(key: String): Engines {
        return Engines({ v, near, b -> val (body, err) = Places.get(Places.searchUrl(v, near, b)); if (body == null) Pass(null, err) else Pass(parseNom(body)) },
            if (key.isBlank()) null else { v, near -> ttGet(tomtomUrl(v, near, key)) }) }
    /** Saved places (Work, imported), Home, named kept pins and history recents (only when history is on and unlocked, never in shots). */
    fun local(ctx: Context): List<Found> { val out = mutableListOf<Found>()
        HomeStore.get(ctx)?.let { out += Found(Place("Home", it), "Home", src = Src.LOCAL) }
        Search116.localPlaces(ctx).forEach { out += Found(it, "Saved", src = Src.LOCAL) }
        runCatching { if (!ShotOverride.on && !HistoryUiState.locked(ctx) && HistoryRepo.on(ctx)) HistoryRepo.get(ctx).places().forEach { p ->
            out += Found(Place(if (p.label == "Home") "Home" else p.name, p.at), listOfNotNull("Recent", p.address?.takeIf { it.isNotBlank() }).joinToString(" · "), src = Src.LOCAL) } }
        return dedupe(out) }
    /** The user's point for the bias + distances: the live fix, else the last fix, else the map centre / Home the sheet passes. */
    fun bias(me: LatLon?, here: LatLon?) = me ?: GpsHub.fix?.at ?: here
    /** The Places sheet / Search screen entry (IO thread). [truck] adds the offline freight pack's semi-tier terminals as before. */
    fun run(ctx: Context, q: String, me: LatLon?, here: LatLon?, truck: Boolean, pack: Boolean = true): Out { val from = bias(me, here)
        val pk = if (!pack) emptyList() else runCatching { FreightSearch.hits(ctx, q, from, truck) }.getOrDefault(emptyList()).map { Found(it.place, it.line, null, Src.PACK) }
        return search(q, from, local(ctx), pk, engines(ctx)).also { lastUsed = it.used } }
}
