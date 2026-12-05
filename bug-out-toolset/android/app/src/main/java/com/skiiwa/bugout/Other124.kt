package com.skiiwa.bugout

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * vc124 Alt Routes "other route" cards (Da Vinci other-route v1-a 444249fc, Saxon gate 93a7d450 N-1..N-3).
 * The Fastest request asks Valhalla for [ALTS] alternates; every alternate that differs gets its own "Via <road>" card,
 * slower or longer ones too (Chris 11:10: show the routes and let the user pick). Dedupe at [Alt120.DUP_FRAC] shared path;
 * a toll route and a no-toll route never share a card (M.2). Same rules as the named options (N-2): the alternates ride the
 * trip's own Fastest costing (hazmat / truck, C.4), F-2 tag + one confirm when FLAGGED / HIDDEN, F-1 preview hold,
 * G-3 / A.6 cancel and expiry (same session, same batch).
 */
object Other124 {
    const val ALTS = 2
    /** Map dash keys (feature "altdash") for alternate 1 and 2. */
    const val KEY1 = "O124"; const val KEY2 = "P124"
    val KEYS = listOf(KEY1, KEY2)
    /** Alternate 1 dotted, alternate 2 dot-dash (line width units). */
    val DASH1 = listOf(0.5f, 1.5f); val DASH2 = listOf(0.5f, 1.5f, 3f, 1.5f)
    fun key(n: Int) = KEYS[(n - 1).coerceIn(0, KEYS.lastIndex)]
    fun n(key: String): Int? = KEYS.indexOf(key).takeIf { it >= 0 }?.plus(1)
    fun dash(n: Int) = if (n == 1) DASH1 else DASH2
    /** Slate: one neutral "other" hue for the line, the 4dp card edge and the dash icon. */
    fun slate(f: Fam119.F): String = when (f) { Fam119.F.LIGHT -> "#5A6270"; Fam119.F.DARK -> "#9AA4B2"; Fam119.F.NIGHT -> "#8C9AAE" }
    fun line(key: String, f: Fam119.F): String? = n(key)?.let { slate(f) }

    const val VIA = "Via"; const val VS = "vs Fastest"; const val SAME_TIME = "Same time"; const val SAME_FAST = "Same as Fastest"
    fun fallback(n: Int) = "Other route $n"

    // ---- N-3: the road name comes only from the router's own edge names (Step.street = Valhalla street_names / begin_street_names) ----
    private val REF = Regex("^(I|US|SH|TX|FM|RM|SR|CR|PR|Loop|Spur|Hwy|Interstate|State Highway)[ -]?\\d", RegexOption.IGNORE_CASE)
    fun isRef(s: String) = REF.containsMatchIn(s)
    /** The longest-distance named road on [alt] that is not on [fast]; refs (e.g. I 35W) win over plain names. null = none found. */
    fun road(alt: RoadRoute, fast: RoadRoute?): String? {
        val on = fast?.steps?.mapNotNull { it.street }?.toSet().orEmpty()
        val by = LinkedHashMap<String, Double>()
        alt.steps.forEach { s -> val st = s.street ?: return@forEach; if (st !in on) by[st] = (by[st] ?: 0.0) + s.km }
        if (by.isEmpty()) return null
        return by.filterKeys { isRef(it) }.ifEmpty { by }.maxByOrNull { it.value }?.key }
    /** "Via <road>"; two on the same road get " · 1" / " · 2"; none found -> "Other route N". */
    fun labels(roads: List<String?>): List<String> = roads.mapIndexed { i, r -> when {
        r == null -> fallback(i + 1)
        roads.count { it == r } > 1 -> "$VIA $r · ${roads.subList(0, i + 1).count { it == r }}"
        else -> "$VIA $r" } }

    // ---- M.3 deltas ----
    /** Under 0.5 min "Same time"; whole minutes otherwise (0.7 -> "+1 min"); 60 and over "+1 h 12 min". */
    fun eta(dMin: Double): String { val m = abs(dMin).roundToInt(); if (abs(dMin) < 0.5 || m == 0) return SAME_TIME
        val s = if (dMin > 0) "+" else "−"; return if (m >= 60) "$s${m / 60} h ${"%02d".format(java.util.Locale.US, m % 60)} min" else "$s$m min" }
    /** 0.1 steps in the user's unit; under 0.1 it is left out (null). */
    fun dist(dKm: Double): String? { val v = if (Us.metric) dKm else dKm * Us.MI_PER_KM; val u = if (Us.metric) "km" else "mi"
        val r = (v * 10).roundToInt() / 10.0; if (abs(r) < 0.1) return null
        return (if (r > 0) "+" else "−") + "%.1f %s".format(java.util.Locale.US, abs(r), u) }
    /** Line 2: time delta · distance delta (when 0.1 or more) · "vs Fastest". */
    fun line2(dMin: Double, dKm: Double) = listOfNotNull(eta(dMin), dist(dKm)).joinToString(" · ") + " " + VS

    // ---- dedupe (95% shared path, both ways); never across toll / no-toll (M.2) ----
    fun dup(a: RoadRoute, path: List<LatLon>, tolls: Boolean) = (a.tolls == true) == tolls && Alt120.same(a.path, path) && Alt120.same(path, a.path)

    /** Via cards for the Fastest request's [alts], after the named [named] cards, by time. */
    fun cards(t: Alt120.Trip, fast: RoadRoute?, alts: List<RoadRoute>, named: List<Alt120.Card>): List<Alt120.Card> {
        if (fast == null || alts.isEmpty()) return emptyList()
        val seen = ArrayList<Pair<List<LatLon>, Boolean>>(); seen += t.curPath to t.curTolls; seen += fast.path to (fast.tolls == true)
        named.forEach { c -> if (c.st == Alt120.St.READY && c.route != null) seen += c.route.path to (c.route.tolls == true) }
        val keep = ArrayList<RoadRoute>()
        alts.forEach { a -> if (seen.none { (p, tl) -> dup(a, p, tl) }) { keep += a; seen += a.path to (a.tolls == true) } }
        val sorted = keep.sortedBy { it.min }.take(ALTS)
        val names = labels(sorted.map { road(it, fast) })
        val hzOn = t.hz?.on == true; val main = AltRoutes.Option("cur", t.curMin, t.curKm, tolls = t.curTolls)
        return sorted.mapIndexed { i, r -> val n = i + 1; val o = AltRoutes.of(key(n), r)
            val show = if (t.verified) AltRoutes.Show.FLAGGED else AltRoutes.plan(main, listOf(o), hzOn).firstOrNull()?.show ?: AltRoutes.Show.HIDDEN
            val tag = F2.tag(Alt120.Kind.FASTEST, hzOn, false, show != AltRoutes.Show.CHOOSABLE, (hzOn && o.hazmat != null) || t.verified, o.truckBreak != null)
            Alt120.Card(listOf(Alt120.Kind.FASTEST), Alt120.St.READY, r, show, eta(r.min - fast.min), dist(r.km - fast.km) ?: "", r.tolls == true,
                Alt120.spot(r.path, t.curPath), tag, false, other = n, label = names[i], line2 = line2(r.min - fast.min, r.km - fast.km)) } }

    // ---- N-1: Settings › Map & Routing › "Route options" ink = the Settings skin ink (M.4 >= 4.5 in every skin) ----
    /** The Settings page and its sub-screens draw on [Bg] (#0E1116) in every skin (SettingsSubScreen). */
    const val SETTINGS_BG = 0xFF0E1116
    fun settingsInk(f: Fam119.F): Long = if (f == Fam119.F.NIGHT) LayersSheet.NIGHT_TAN else 0xFFE8ECF1
}
