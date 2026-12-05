package com.skiiwa.bugout

import android.content.Context

/**
 * vc116 helpers (Saxon gates e5a48caa N1-N4 and 841d6081, Da Vinci 7e446b84 + 19af652c K1-K3).
 * Pure logic first (unit-tested). The thin context wrappers come last. Nothing here logs a point or a name.
 */
object Search116 {
    // ---- T1: tinted section cards (accent alpha-blended over the skin surface) ----
    const val DARK_ALPHA = 0.16; const val LIGHT_ALPHA = 0.08; const val MIN_ALPHA = 0.06; const val STEP = 0.02
    const val INK_MIN = 4.5; const val EDGE_MIN = 3.0
    /** Mid-grey band where the tint is measured and stepped down (Da Vinci T1). */
    const val BAND_LO = 0.12; const val BAND_HI = 0.30
    fun blend(fg: Long, a: Double, bg: Long): Long { fun ch(v: Long, s: Int) = (v shr s) and 0xFF
        fun mix(s: Int) = Math.round(ch(fg, s) * a + ch(bg, s) * (1 - a)).coerceIn(0, 255)
        return 0xFF000000 or (mix(16) shl 16) or (mix(8) shl 8) or mix(0) }
    private fun light(surf: Long) = MyPins.lum(surf) > MyPins.LIGHT_LUM
    fun raw(sec: MyPins.Sec, surf: Long) = if (light(surf)) sec.light else sec.dark
    fun ok(tint: Long, ink: Long, edge: Long) = MyPins.contrast(ink, tint) >= INK_MIN && MyPins.contrast(edge, tint) >= EDGE_MIN
    /** The card fill: alpha 0.16 (dark) / 0.08 (light). In the 0.12-0.30 band (or whenever ink/border would fail) the alpha drops by
     *  0.02 down to 0.06; if even that fails, the plain surface (no tint), never an unreadable card. */
    fun tint(sec: MyPins.Sec, surf: Long, ink: Long): Long { val edge = MyPins.accent(sec, surf); var a = if (light(surf)) LIGHT_ALPHA else DARK_ALPHA
        while (a >= MIN_ALPHA - 1e-9) { val t = blend(raw(sec, surf), a, surf); if (ok(t, ink, edge)) return t; a -= STEP }
        return surf }

    // ---- T2 / K1 / K2: the Route pill ----
    data class Pill(val fill: Long?, val text: Long, val outline: Long?)
    const val NIGHT_FILL = 0xFF285066
    /** Enabled = filled pill: light #0072B2 + white, dark #56B4E9 + black, Night Ops #285066 + NIGHT_TAN text + 1dp NIGHT_TAN outline (K1).
     *  On a mid-grey tint the other fill, then black/white, is used so the fill (or its outline) keeps 3:1 and the text 4.5:1.
     *  Disabled (K2) = outline only, text and outline in the skin's secondary ink (k.sec). */
    fun pill(enabled: Boolean, night: Boolean, tint: Long, sec: Long): Pill { if (!enabled) return Pill(null, sec, sec)
        if (night) return Pill(NIGHT_FILL, LayersSheet.NIGHT_TAN, LayersSheet.NIGHT_TAN)
        val lightP = Pill(0xFF0072B2, 0xFFFFFFFF, null); val darkP = Pill(0xFF56B4E9, 0xFF000000, null)
        val order = if (light(tint)) listOf(lightP, darkP) else listOf(darkP, lightP)
        return (order + listOf(Pill(0xFF000000, 0xFFFFFFFF, null), Pill(0xFFFFFFFF, 0xFF000000, null))).first { pillOk(it, tint) } }
    /** AT T2.1 / AT5.2: the pill's edge (outline, else fill) >= 3:1 on the card, its text >= 4.5:1 on its fill. */
    fun pillOk(p: Pill, tint: Long) = p.fill != null && MyPins.contrast(p.outline ?: p.fill, tint) >= EDGE_MIN && MyPins.contrast(p.text, p.fill) >= INK_MIN
    const val ROUTE = "Route"; const val ROUTE_OFF = "Route, unavailable"
    fun routeSays(enabled: Boolean) = if (enabled) ROUTE else ROUTE_OFF
    /** K2 (Da Vinci T2): Route is disabled only with no fix and no destination. */
    fun routeEnabled(dest: LatLon?, me: LatLon?) = dest != null || me != null

    // ---- N2 / N3 ----
    /** N2: Lists and Imported chips only show when something is in them (Imported is wired to the Takeout import later). */
    fun pinFilters(rows: List<MyPins.Row>): List<MyPins.Filter> = MyPins.Filter.values().filter { f ->
        (f != MyPins.Filter.LISTS && f != MyPins.Filter.IMPORTED) || MyPins.filter(rows, f).isNotEmpty() }
    /** N3: a set slot chip becomes a destination through the Start-from picker (startPick); an unset "+ Add" chip still opens Places. */
    fun slotPlace(chip: SearchScreen.Chip, home: LatLon?, saved: List<Place>): Place? = if (chip.add) null
        else if (chip.id == "Home") home?.let { Place("Home", it) } else saved.firstOrNull { it.name.equals(chip.id, true) }

    // ---- (a): a search-result destination labels its pin with the place name ----
    /** The map pin label: a kept pin (or a saved place) keeps its own name/address; a plain routed destination with no own name shows the
     *  destination title (navLabel), e.g. "Concentra Urgent Care". The MY PIN record itself is never written. */
    fun destShown(recName: String?, addr: String?, title: String?, kept: Boolean): String =
        if (!kept && (recName.isNullOrBlank() || recName == PinNotes.MY_PIN) && !title.isNullOrBlank() && title != PinNotes.MY_PIN) title else MyPins.shown(recName, addr)

    // ---- (b): the current-road chip hides while the map is panned (back after the rose recenter clears panned) ----
    fun roadShown(name: String?, cam: CamState?) = !name.isNullOrEmpty() && !CamPolicy.followHeld(cam)

    // ---- N4: no 2 m snap onto Home or saved places ----
    /** Snap candidates minus anything within SNAP_M of a guard point (Home, saved places), so a pin near Home never reads or writes Home's record. */
    fun snapPool(known: List<LatLon>, guards: List<LatLon>) = known.filter { k -> guards.none { MyPins.meters(it, k) <= MyPins.SNAP_M } }

    // ---- N1: the old single plans.pin joins the kept pins once ----
    /** Never a point on Home or a saved place; droppedMs 0 (the subline shows no "ago"); add() dedupes, so a re-run changes nothing. */
    fun migrated(ps: List<MyPins.Pin>, old: LatLon?, guards: List<LatLon>): List<MyPins.Pin> =
        if (old == null || guards.any { MyPins.meters(it, old) <= MyPins.SNAP_M }) ps else MyPins.add(ps, old, 0L)

    // ---- typo-tolerant search (stock: one relaxed Nominatim retry + local fuzzy names; no new provider) ----
    fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    fun lev(a: String, b: String): Int { val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) { var prev = d[0]; d[0] = i
            for (j in 1..b.length) { val t = d[j]; d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = t } }
        return d[b.length] }
    fun tol(n: Int) = when { n < 4 -> 0; n < 8 -> 1; else -> 2 }
    /** True when every query word matches a word of [name] exactly, as a prefix (3+ letters), or within the edit tolerance. */
    fun close(q: String, name: String): Boolean { val qs = norm(q); val ns = norm(name); if (qs.isEmpty() || ns.isEmpty()) return false
        return qs.all { w -> ns.any { n -> n == w || (w.length >= 3 && n.startsWith(w)) || lev(w, n) <= tol(maxOf(w.length, n.length)) || (n.length > w.length && lev(w, n.take(w.length)) <= tol(w.length)) } } }
    /** Best local name for [q] (fewest total edits), or null. */
    fun bestName(q: String, names: List<String>): String? = names.filter { it.isNotBlank() && !it.equals(q.trim(), true) && close(q, it) }.distinct()
        .minByOrNull { n -> norm(q).sumOf { w -> norm(n).minOf { lev(w, it) } } }
    /** The single retry query: a close local name if there is one, else the query with punctuation / stray 1-letter words dropped; null = no retry. */
    fun retryQuery(q: String, names: List<String>): String? { bestName(q, names)?.let { return it }
        val r = norm(q).filter { it.length > 1 }.joinToString(" "); return r.takeIf { it.isNotBlank() && it != q.trim().lowercase() } }
    fun noMatch(r: Pair<List<Places.Hit>, String?>) = r.first.isEmpty() && r.second?.startsWith("No match") == true
    /** Local saved places / kept pins whose name is close to [q], as hits (nearest first). */
    fun localHits(q: String, places: List<Place>, near: LatLon?): List<Places.Hit> = places.filter { close(q, it.name) }
        .map { Places.Hit(it, "Saved · close match", near?.let { n -> MyPins.meters(n, it.at) }) }.sortedBy { it.meters ?: 0.0 }.take(MyPins.INLINE_HITS)
    /** Nominatim first; on 0 hits (not an error) one retry with [retryQuery], then local close matches. */
    fun search(q: String, near: LatLon?, names: List<String>, local: List<Place>, online: (String, LatLon?) -> Pair<List<Places.Hit>, String?>): Pair<List<Places.Hit>, String?> {
        val r = online(q, near); if (!noMatch(r)) return r
        val r2 = retryQuery(q, names + local.map { it.name })?.let { online(it, near) }
        val hits = Places.merge(listOfNotNull(r2?.first, localHits(q, local, near)))
        return if (hits.isNotEmpty()) hits to null else r }

    // ---- context wrappers ----
    fun guards(c: Context): List<LatLon> = listOfNotNull(HomeStore.get(c)) + Places.load(c).map { it.at }
    fun localPlaces(c: Context): List<Place> = Places.load(c) + MyPins.all(c).mapNotNull { p -> PinNotes.mine(c, p.at).name.takeIf { it != PinNotes.MY_PIN }?.let { Place(it, p.at) } }
}
