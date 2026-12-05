package com.skiiwa.bugout

/*
 * 0.6.29 (vc41): Da Vinci REVIEW v0628. LIFE-SAFETY: escape guidance is ONE rule everywhere:
 * "move crosswind (sideways to the wind), then upwind". Never downwind.
 */
object EscapeRule {
    const val TEXT = "move crosswind (sideways to the wind), then upwind"
    /** Da Vinci crosswind-arrow-v1/final/ic_crosswind_escape.xml (md5 f676575a...): standalone crosswind mark. */
    val MARK = R.drawable.ic_crosswind_escape
}

/** Route list: one row per place. Same normalized name within [sameKm] = one place. An open listing wins over a
 *  CLOSED one (the closed duplicate is hidden and noted on the open row); a place that is only CLOSED stays, labeled,
 *  sorted below open places. */
object RouteDedup {
    /** Setting (km); warns outside 0.1..5, never clamps. */
    var sameKm = 1.0; set(v) { field = v; Tunables.warnRange("route.dedupSameKm", v, 0.1, 5.0) }
    fun norm(name: String) = name.substringBefore(" (").lowercase().replace(Regex("\\bjunior\\b"), "jr").replace(Regex("[^a-z0-9 ]"), "")
        .replace(Regex("\\s+"), " ").trim()
    fun closed(r: Reach) = ClosedPolicy.isClosed(r.h.name)
    data class Row(val r: Reach, val closed: Boolean, val hiddenClosedDup: Boolean)
    fun dedupe(list: List<Reach>): List<Row> {
        val groups = mutableListOf<MutableList<Reach>>()
        for (r in list) { val g = groups.firstOrNull { g -> norm(g[0].h.name) == norm(r.h.name) && g.any { haversineKm(it.h.at, r.h.at) <= sameKm } }
            if (g != null) g += r else groups += mutableListOf(r) }
        return groups.map { g -> val open = g.firstOrNull { !closed(it) }
            if (open != null) Row(open, false, g.any { closed(it) }) else Row(g.first(), true, false) }
            .sortedBy { if (it.closed) 1 else 0 }   // stable: keeps the engine order within open / closed
    }
    /** 0.6.54 (Chris: warn, don't block): CLOSED places, including a place where a shelter listing says CLOSED, stay listed and
     *  selectable with their CLOSED warning, but rank below every open place so one is never the first/default suggestion. */
    fun suggest(rows: List<Row>): List<Row> = rows.sortedBy { if (it.closed || it.hiddenClosedDup) 1 else 0 }   // stable
    fun label(row: Row) = "• ${row.r.h.name} (${Hotspots.label(row.r.h.cat)}) — ~${TripEta.dur(row.r.min)} by road" +
        Hotspots.notes(row.r).joinToString("") { " · $it" } + (if (row.closed) " · CLOSED, check before you go" else "") +
        (if (row.hiddenClosedDup) " · a shelter listing here says CLOSED" else "")
    fun reset() { sameKm = 1.0 }
}
