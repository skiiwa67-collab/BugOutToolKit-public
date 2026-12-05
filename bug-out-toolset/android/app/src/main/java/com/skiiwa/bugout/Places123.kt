package com.skiiwa.bugout

import android.content.Context
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 0.6.97 vc123 (2/4): Places list, compact + sort dropdown + filter + visit log.
 * Da Vinci v1 70944b3a, v1-b f396d396, v1-c b92df93b; Saxon gate df1deb49 P-1..P-4 and Q-1.
 * Pure sort / filter / group / line-2 logic, plus the small local-only stores (place meta, visits, list prefs).
 */
object Places123 {
    enum class Sort(val label: String) { NEAREST("Nearest"), MOST("Most visited"), LAST("Last visited"), AZ("A–Z"),
        NEWEST("Newest added"), SOURCE("Source"), ALONG("Along my route") }
    /** v1 source order: personal, then work, then reviews, then imported. */
    enum class Src(val label: String) { PERSONAL("Personal"), WORK("Work"), REVIEWS("Reviews"), IMPORTED("Imported") }
    data class Meta(val addedMs: Long = 0L, val src: Src = Src.PERSONAL, val savedMs: Long = 0L)
    data class Visit(val count: Int = 0, val lastMs: Long = 0L)
    data class Filter(val srcs: Set<Src> = emptySet(), val photo: Boolean = false, val within25: Boolean = false, val recent: Boolean = false) {
        val count get() = srcs.size + (if (photo) 1 else 0) + (if (within25) 1 else 0) + (if (recent) 1 else 0)
        val on get() = count > 0
    }
    data class Item(val p: Place, val meta: Meta = Meta(), val visit: Visit = Visit(), val m: Double? = null,
                    val photo: Boolean = false, val alongM: Double? = null, val addr: String? = null)
    /** One list line: a group header (14sp caps, not tappable) or a place row. */
    data class Line(val header: String? = null, val item: Item? = null)

    /** P-2: set when a Places row is picked during guidance; the next start shows the preview instead of switching. */
    @Volatile var midNavPick = false
    fun takeMidNav(): Boolean { val v = midNavPick; midNavPick = false; return v }
    const val MI = 1609.344
    const val WITHIN_M = 50 * MI   // vc126c (Chris 6:37): DFW is a big metro
    const val ALONG_M = 2 * MI
    /** Whole-number distance through the unit toggle (ALONG_M and WITHIN_M in miles or km; UnitToggleTest). */
    fun whole(m: Double) = Us.approxMi(m / MI).removePrefix("~")
    const val HINT = "Visits count from now on"
    const val HINT_UNTIL = 3
    const val NO_LOC = "No location yet"
    const val DASH = "—"
    const val SET_HOME = "Set Home"; const val SET_WORK = "Set Work"
    const val HEADER_DP = 56; const val ROW_DP = 64; const val ROW_BIG_DP = 72; const val BIG_SCALE = 1.15f
    const val DOT_DP = 40; const val GROUP_DP = 32; const val TARGET_DP = 48; const val PILL_DP = 48; const val PILL_MIN_DP = 120
    const val MENU_MIN_DP = 200; const val MENU_ROW_DP = 48; const val HINT_DP = 48
    const val NAME_SP = 16; const val LINE2_SP = 16; const val GROUP_SP = 14
    const val UNDO_MS = 8_000L
    const val PINK = 0xFFCC79A7   // My Places dot (v1)
    val GROUPS = listOf("UNDER 1 MI", "1–10 MI", "10–50 MI", "50+ MI")
    val ROW_ACTIONS = listOf("Directions", "Address", "Rename", "Photo", "Remove")

    fun rowDp(fontScale: Float) = if (fontScale > BIG_SCALE) ROW_BIG_DP else ROW_DP
    fun key(at: LatLon) = String.format(Locale.US, "%.5f,%.5f", at.lat, at.lng)
    /** Case- and diacritic-insensitive (v1 search-in-list). */
    fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
    fun matches(q: String, name: String, addr: String?): Boolean { val f = fold(q.trim()); return f.isEmpty() || fold(name).contains(f) || (addr != null && fold(addr).contains(f)) }

    /** v1-b menu order; Along my route only while navigating (L.5). */
    fun sorts(nav: Boolean) = Sort.entries.filter { it != Sort.ALONG || nav }
    /** P-3 + L.5: Along outside nav -> Nearest; Nearest with no fix -> Newest added. */
    fun effective(s: Sort, me: LatLon?, nav: Boolean): Sort { val a = if (s == Sort.ALONG && !nav) Sort.NEAREST else s
        return if (a == Sort.NEAREST && me == null) Sort.NEWEST else a }
    /** P-3: header text when the chosen sort needs a fix and there is none. */
    fun noLocation(s: Sort, me: LatLon?) = me == null && s in setOf(Sort.NEAREST, Sort.MOST, Sort.LAST, Sort.ALONG)

    fun bucket(m: Double): Int = when { m < MI -> 0; m < 10 * MI -> 1; m < 50 * MI -> 2; else -> 3 }

    private val byName = compareBy<Item> { fold(it.p.name) }
    private fun nearest(l: List<Item>) = l.sortedWith(compareBy<Item> { it.m ?: Double.MAX_VALUE }.then(byName))
    private fun newest(l: List<Item>) = l.sortedWith(compareByDescending<Item> { it.meta.addedMs }.thenByDescending { it.meta.savedMs }.then(byName))
    private fun rest(l: List<Item>, me: LatLon?) = if (me != null) nearest(l) else newest(l)

    /** Sorted rest (Home and Work are pinned outside this). [s] is the chosen sort, fallbacks applied here. */
    fun order(items: List<Item>, s: Sort, me: LatLon?, nav: Boolean): List<Item> = when (effective(s, me, nav)) {
        Sort.NEAREST -> nearest(items)
        Sort.NEWEST -> newest(items)
        Sort.AZ -> items.sortedWith(byName)
        Sort.SOURCE -> items.sortedWith(compareBy<Item> { it.meta.src.ordinal }.then(byName))
        // v1-c: visited first (by count, ties by most recent), then no-visit places in Nearest order (Newest with no fix)
        Sort.MOST -> items.filter { it.visit.count > 0 }.sortedWith(compareByDescending<Item> { it.visit.count }.thenByDescending { it.visit.lastMs }.then(byName)) +
            rest(items.filter { it.visit.count <= 0 }, me)
        Sort.LAST -> items.filter { it.visit.count > 0 }.sortedWith(compareByDescending<Item> { it.visit.lastMs }.then(byName)) +
            rest(items.filter { it.visit.count <= 0 }, me)
        // P-4: only places AHEAD of you within 2 mi of the route, by distance along the route
        Sort.ALONG -> items.filter { it.alongM != null }.sortedWith(compareBy<Item> { it.alongM!! }.then(byName))
    }

    fun filter(items: List<Item>, f: Filter, q: String, me: LatLon?, nowMs: Long = System.currentTimeMillis()): List<Item> = items.filter { i ->
        (!f.recent || Places126.recent(i, nowMs)) && (f.srcs.isEmpty() || i.meta.src in f.srcs) && (!f.photo || i.photo) &&
            (!f.within25 || me == null || (i.m != null && i.m <= WITHIN_M)) && matches(q, i.p.name, i.addr) }

    /** Group headers only under the distance sort (Nearest with a fix). */
    fun lines(sorted: List<Item>, s: Sort, me: LatLon?, nav: Boolean): List<Line> {
        if (effective(s, me, nav) != Sort.NEAREST) return sorted.map { Line(item = it) }
        val out = ArrayList<Line>(); var g = -1
        for (i in sorted) { val b = i.m?.let { bucket(it) } ?: 3; if (b != g) { g = b; out += Line(header = GROUPS[b]) }; out += Line(item = i) }
        return out
    }

    fun headerTitle(total: Int) = "Places · $total"
    /** "42 of 157" while a filter or a search narrows the list. */
    fun countText(shown: Int, total: Int, f: Filter, q: String) = if (f.on || q.isNotBlank()) "$shown of $total" else null
    fun filterLabel(f: Filter) = if (f.on) "Filter · ${f.count}" else "Filter"
    fun hint(s: Sort, visited: Int) = if (s in setOf(Sort.MOST, Sort.LAST) && visited < HINT_UNTIL) HINT else null

    private val day = ThreadLocal.withInitial { SimpleDateFormat("MMM d", Locale.US) }
    fun lastText(ms: Long) = "Last: " + day.get()!!.format(Date(ms))
    fun visitsText(n: Int) = if (n == 1) "1 visit" else "$n visits"
    /** v1 line 2: distance first (never truncated; "—" with no fix, never stale), then the address or the visit tail. */
    fun distText(m: Double?, me: LatLon?) = if (me == null || m == null) DASH else Places.dist(m)
    fun tail(i: Item, s: Sort, me: LatLon?, nav: Boolean): String? = when {
        i.visit.count > 0 && effective(s, me, nav) == Sort.MOST -> visitsText(i.visit.count)
        i.visit.count > 0 && effective(s, me, nav) == Sort.LAST -> lastText(i.visit.lastMs)
        else -> i.addr }

    /** P-4: distance along the remaining route (ahead of [me]) to the closest point within 2 mi of [at]; null = behind or off route. */
    fun alongM(route: List<LatLon>?, me: LatLon?, at: LatLon): Double? {
        val r = RouteAhead.remaining(route, me) ?: return null
        if (r.size < 2) return null
        var cum = 0.0; var best: Double? = null; var bestOff = Double.MAX_VALUE
        for (k in 0 until r.size - 1) { val seg = haversineKm(r[k], r[k + 1]) * 1000
            val off = HotspotFilter.distToSegmentKm(at, r[k], r[k + 1]) * 1000
            if (off <= ALONG_M && off < bestOff) { bestOff = off; best = cum + minOf(seg, haversineKm(r[k], at) * 1000) }
            cum += seg }
        return best
    }

    // ---- local stores (device only, never uploaded) ----
    private const val META = "places123meta"; private const val PREFS = "places123"
    fun encodeMeta(m: Map<String, Meta>) = m.entries.joinToString("\n") { "${it.key}\t${it.value.addedMs}\t${it.value.src.name}\t${it.value.savedMs}" }
    fun decodeMeta(s: String?): Map<String, Meta> = s.orEmpty().lines().mapNotNull { l -> val p = l.split('\t'); if (p.size < 3) null else
        runCatching { p[0] to Added126.legacy(Meta(p[1].toLong(), Src.valueOf(p[2]), p.getOrNull(3)?.toLongOrNull() ?: -1L)) }.getOrNull() }.toMap()
    fun loadMeta(c: Context) = decodeMeta(c.getSharedPreferences(META, Context.MODE_PRIVATE).getString("m", null))
    fun saveMeta(c: Context, m: Map<String, Meta>) = c.getSharedPreferences(META, Context.MODE_PRIVATE).edit().putString("m", encodeMeta(m)).apply()
    /** New names in [after] get [src] and [now]; places saved before vc123 read as added 0 (oldest). */
    fun tagNew(meta: Map<String, Meta>, before: List<Place>, after: List<Place>, src: Src, now: Long): Map<String, Meta> {
        val old = before.map { key(it.at) }.toSet(); val out = meta.toMutableMap()
        after.filter { key(it.at) !in old }.forEach { p -> out[key(p.at)] = if (src == Src.IMPORTED && p.name != Places.WORK) Added126.imported(key(p.at)).let { Meta(it, src, it) } else Meta(now, if (p.name == Places.WORK) Src.WORK else src) }
        return out }
    fun metaOf(meta: Map<String, Meta>, p: Place) = meta[key(p.at)] ?: Meta(0L, if (p.name == Places.WORK) Src.WORK else Src.PERSONAL)

    data class Prefs(val sort: Sort = Sort.NEAREST, val filter: Filter = Filter())
    fun encodePrefs(p: Prefs) = listOf(p.sort.name, p.filter.srcs.joinToString(",") { it.name }, p.filter.photo.toString(), p.filter.within25.toString()).joinToString("\t")
    fun decodePrefs(s: String?): Prefs { val p = s.orEmpty().split('\t'); if (p.size < 4) return Prefs()
        return Prefs(runCatching { Sort.valueOf(p[0]) }.getOrDefault(Sort.NEAREST),
            Filter(p[1].split(',').mapNotNull { n -> runCatching { Src.valueOf(n) }.getOrNull() }.toSet(), p[2] == "true", p[3] == "true")) }
    fun loadPrefs(c: Context) = decodePrefs(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("p", null))
    fun savePrefs(c: Context, p: Prefs) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("p", encodePrefs(p)).apply()
}

/**
 * Saxon Q-1 visit log: a visit is (a) a nav arrival at the place, or (b) a stop of 3 min or more within 150 m at under 3 mph.
 * Being within 150 m alone never counts. At most 1 visit per place per 4 h. Local only (app prefs), never uploaded.
 */
object Visits123 {
    const val RADIUS_M = 150.0
    const val DWELL_MS = 3 * 60_000L
    const val SLOW_MPH = 3.0
    const val CAP_MS = 4 * 3_600_000L
    private const val PREFS = "visits123"
    @Volatile var app: Context? = null
    fun init(c: Context) { if (app == null) app = c.applicationContext }

    /** Adds one visit unless this place already got one in the last 4 h. */
    fun add(v: Map<String, Places123.Visit>, key: String, now: Long): Map<String, Places123.Visit> {
        val o = v[key] ?: Places123.Visit()
        if (o.count > 0 && now - o.lastMs in 0 until CAP_MS) return v
        return v + (key to Places123.Visit(o.count + 1, now)) }
    fun encode(v: Map<String, Places123.Visit>) = v.entries.joinToString("\n") { "${it.key}\t${it.value.count}\t${it.value.lastMs}" }
    fun decode(s: String?): Map<String, Places123.Visit> = s.orEmpty().lines().mapNotNull { l -> val p = l.split('\t'); if (p.size < 3) null else
        runCatching { p[0] to Places123.Visit(p[1].toInt(), p[2].toLong()) }.getOrNull() }.toMap()
    fun load(c: Context) = decode(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("v", null))
    fun save(c: Context, v: Map<String, Places123.Visit>) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("v", encode(v)).apply()
    @Volatile var rev = 0; private set
    fun record(c: Context, key: String, now: Long) { val v = load(c); val n = add(v, key, now); if (n !== v) { save(c, n); rev++ } }
    /** Visits are deleted only when a Remove commits (P-1: Undo keeps them). */
    fun forget(c: Context, key: String) { val v = load(c); if (key in v) { save(c, v - key); rev++ } }

    fun nearest(places: List<Place>, at: LatLon, radiusM: Double = RADIUS_M): Place? =
        places.map { it to haversineKm(it.at, at) * 1000 }.filter { it.second <= radiusM }.minByOrNull { it.second }?.first
    /** Saved places plus Home, for matching. */
    fun candidates(c: Context): List<Place> = Places.load(c) + listOfNotNull(HomeStore.get(c)?.let { Place("Home", it) })
    /** (a) In-app nav arrival: called from ArrivalWatch on ARRIVED. */
    fun arrived(dest: LatLon?, now: Long) { val c = app ?: return; dest ?: return
        runCatching { nearest(candidates(c), dest)?.let { record(c, Places123.key(it.at), now) } } }

    /** (b) Dwell: pure state machine, fed by raw fixes. Returns the place key to count, once per stop. */
    class Dwell {
        private var key: String? = null; private var since = 0L; private var counted = false
        private var prevAt: LatLon? = null; private var prevMs = 0L
        fun step(places: List<Place>, at: LatLon, speedMps: Double?, now: Long): String? {
            val mph = speedMps?.let { it * 2.236936 } ?: prevAt?.let { p -> val dt = (now - prevMs) / 1000.0
                if (dt > 0) haversineKm(p, at) * 1000 / dt * 2.236936 else null }
            prevAt = at; prevMs = now
            val p = nearest(places, at)
            if (p == null || mph == null || mph >= SLOW_MPH) { key = null; counted = false; return null }
            val k = Places123.key(p.at)
            if (k != key) { key = k; since = now; counted = false; return null }
            if (!counted && now - since >= DWELL_MS) { counted = true; return k }
            return null
        }
    }
}
