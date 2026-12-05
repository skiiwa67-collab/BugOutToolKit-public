package com.skiiwa.bugout

import android.content.Context
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.pow

/**
 * vc115 (Da Vinci 4c16c2a4, Saxon gate b1e4073d F1-F4): every dropped pin is kept, drawn, clustered and listed.
 * Pure logic first (unit-tested); the small prefs store ("my_pins") is last. Name (pin_notes) and address (here) are separate fields (F4).
 */
object MyPins {
    const val STORE = "my_pins"; private const val KEY = "pins"
    /** A: a pin's notes/photo key snaps to a stored pin point within 2 m (history replays carry a 1e5-rounded point). */
    const val SNAP_M = 2.0
    /** A: Navigate here within 25 m of a pin (the pin's own long-press menu) reuses that pin; it never becomes a new point. */
    const val SAME_PIN_M = 25.0
    const val CLUSTER_DP = 48f; const val TAP_DP = 48f
    const val LABEL_SP = 16f; const val LABEL_MAX_DP = 120f; const val LABEL_HALO_DP = 2f; const val LABEL_MIN_ZOOM = 14.0
    /** Average glyph advance of Noto Sans Regular, in ems (label width estimate for truncation and collision). */
    const val EM_ADV = 0.55f
    const val INLINE_HITS = 5
    /** F2: Nearest needs a fix no older than this. */
    const val FRESH_FIX_MS = 30_000L

    data class Pin(val at: LatLon, val droppedMs: Long, val addr: String = "")

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').trim()
    fun enc(p: Pin) = String.format(Locale.US, "%.6f\t%.6f\t%d\t%s", p.at.lat, p.at.lng, p.droppedMs, clean(p.addr))
    fun dec(s: String): Pin? = s.split('\t', limit = 4).let { f -> runCatching { Pin(LatLon(f[0].toDouble(), f[1].toDouble()), f[2].toLong(), f.getOrElse(3) { "" }) }.getOrNull() }
    fun encAll(ps: List<Pin>) = ps.joinToString("\n") { enc(it) }
    fun decAll(s: String?): List<Pin> = s?.lines()?.filter { it.isNotBlank() }?.mapNotNull { dec(it) } ?: emptyList()

    fun meters(a: LatLon, b: LatLon) = haversineKm(a, b) * 1000.0
    fun nearest(at: LatLon, pts: List<LatLon>, within: Double): LatLon? = pts.minByOrNull { meters(at, it) }?.takeIf { meters(at, it) <= within }
    /** A: the stored point a record at [at] belongs to (within [SNAP_M]), else [at] itself. */
    fun snap(at: LatLon, known: List<LatLon>): LatLon = nearest(at, known, SNAP_M) ?: at
    /** A: the pin a Navigate here at [ll] means: the current pin, else a stored pin, within [SAME_PIN_M]; null = a new pin. */
    fun reuse(ll: LatLon, current: LatLon?, pins: List<LatLon>): LatLon? = current?.takeIf { meters(ll, it) <= SAME_PIN_M } ?: nearest(ll, pins, SAME_PIN_M)
    fun add(ps: List<Pin>, at: LatLon, now: Long, addr: String = ""): List<Pin> = if (ps.any { meters(it.at, at) <= SNAP_M }) ps else ps + Pin(at, now, clean(addr))
    fun remove(ps: List<Pin>, at: LatLon): List<Pin> = ps.filterNot { meters(it.at, at) <= SNAP_M }
    /** D/F4: the address fills its own field only; the name is never touched. */
    fun withAddr(ps: List<Pin>, at: LatLon, addr: String): List<Pin> = ps.map { if (meters(it.at, at) <= SNAP_M && it.addr.isBlank()) it.copy(addr = clean(addr)) else it }

    /** D: what a pin reads as: its own name, else its address while it is still MY PIN, else MY PIN. */
    fun shown(name: String?, addr: String?): String = when { !name.isNullOrBlank() && name != PinNotes.MY_PIN -> name; !addr.isNullOrBlank() -> addr; else -> PinNotes.MY_PIN }
    fun maxChars(fontScale: Float = 1f): Int = (LABEL_MAX_DP / (LABEL_SP * fontScale.coerceAtLeast(0.5f) * EM_ADV)).toInt().coerceAtLeast(4)
    /** D: one line, at most [LABEL_MAX_DP] wide, ellipsized. */
    fun label(s: String, fontScale: Float = 1f): String { val n = maxChars(fontScale); val t = s.trim(); return if (t.length <= n) t else t.take(n - 1).trimEnd() + "…" }
    fun labelWidthPx(s: String, density: Float, fontScale: Float = 1f) = s.length * LABEL_SP * fontScale * EM_ADV * density

    // ---- E: clustering + label placement (screen space, px) ----
    data class Pt(val i: Int, val x: Float, val y: Float, val ms: Long)
    data class Mark(val lead: Int, val members: List<Int>, val x: Float, val y: Float) { val count get() = members.size }
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float) { fun hits(o: Box) = l < o.r && o.l < r && t < o.b && o.t < b }
    /** Pins within [radiusPx] of a newer pin join its marker (newest leads). Result is newest-first. */
    fun cluster(pts: List<Pt>, radiusPx: Float): List<Mark> { val left = pts.sortedByDescending { it.ms }.toMutableList(); val out = mutableListOf<Mark>()
        while (left.isNotEmpty()) { val lead = left.removeAt(0); val mem = left.filter { hypot(it.x - lead.x, it.y - lead.y) <= radiusPx }; left.removeAll(mem)
            out += Mark(lead.i, listOf(lead.i) + mem.map { it.i }, lead.x, lead.y) }
        return out }
    /** Pins never sit over the rose or any keep-out: the 48dp target box must be clear. */
    fun clear(x: Float, y: Float, halfPx: Float, blocks: List<Box>) = blocks.none { it.hits(Box(x - halfPx, y - halfPx, x + halfPx, y + halfPx)) }
    /** Which single markers keep a label: zoom 14+, newest wins a collision, never over a keep-out. [marks] newest-first. */
    fun labelled(marks: List<Mark>, zoom: Double, widthPx: (Mark) -> Float, heightPx: Float, liftPx: Float, blocks: List<Box>): Set<Int> {
        if (zoom < LABEL_MIN_ZOOM) return emptySet(); val taken = mutableListOf<Box>(); val out = mutableSetOf<Int>()
        marks.filter { it.count == 1 }.forEach { mk -> val w = widthPx(mk); val bx = Box(mk.x - w / 2, mk.y - liftPx - heightPx, mk.x + w / 2, mk.y - liftPx)
            if (taken.none { it.hits(bx) } && blocks.none { it.hits(bx) }) { taken += bx; out += mk.lead } }
        return out }
    fun tapZoom(z: Double) = (z + 2.0).coerceAtMost(18.0)

    // ---- F: My Places filter + sort (F2) ----
    enum class Filter(val text: String) { ALL("All"), PINS("Pins"), SAVED("Saved"), LISTS("Lists"), IMPORTED("Imported") }
    enum class Sort(val text: String) { NEAREST("Nearest"), NEWEST("Newest"), AZ("A-Z") }
    enum class Kind { PIN, SAVED, LIST, IMPORTED }
    data class Row(val name: String, val addr: String, val at: LatLon, val kind: Kind, val droppedMs: Long = 0L)
    fun filter(rows: List<Row>, f: Filter): List<Row> = when (f) { Filter.ALL -> rows; Filter.PINS -> rows.filter { it.kind == Kind.PIN }
        Filter.SAVED -> rows.filter { it.kind == Kind.SAVED }; Filter.LISTS -> rows.filter { it.kind == Kind.LIST }; Filter.IMPORTED -> rows.filter { it.kind == Kind.IMPORTED } }
    /** F2: Nearest only with a fresh fix; otherwise the list sorts, and the chip reads, Newest. */
    fun effective(want: Sort, fixAgeMs: Long?): Sort = if (want == Sort.NEAREST && (fixAgeMs == null || fixAgeMs > FRESH_FIX_MS)) Sort.NEWEST else want
    fun sort(rows: List<Row>, s: Sort, me: LatLon?): List<Row> = when {
        s == Sort.NEAREST && me != null -> rows.sortedBy { meters(it.at, me) }
        s == Sort.AZ -> rows.sortedBy { it.name.lowercase(Locale.US) }
        else -> rows.sortedByDescending { it.droppedMs } }
    fun next(s: Sort) = Sort.values()[(s.ordinal + 1) % Sort.values().size]
    fun ago(ms: Long, now: Long): String { val m = ((now - ms).coerceAtLeast(0L) / 60_000L)
        return "dropped " + when { m < 1 -> "just now"; m < 60 -> "${m}m ago"; m < 60 * 24 -> "${m / 60}h ago"; else -> "${m / (60 * 24)}d ago" } }
    fun dist(m: Double): String = Us.scale(m)   // the user's units (mi/ft or km/m)
    /** "address · distance · dropped Xm ago" (each part only when known). */
    fun subline(r: Row, me: LatLon?, now: Long): String = listOfNotNull(r.addr.takeIf { it.isNotBlank() && it != r.name }, me?.let { dist(meters(r.at, it)) },
        if (r.kind == Kind.PIN && r.droppedMs > 0) ago(r.droppedMs, now) else null).joinToString(" · ")

    // ---- F: section accents (AT5.2 + F3: mid-grey surfaces) ----
    enum class Sec(val dark: Long, val light: Long) { RESULTS(0xFF56B4E9, 0xFF0072B2), PLACES(0xFFCC79A7, 0xFF8E3A6E), HISTORY(0xFF009E73, 0xFF00745A) }
    const val LIGHT_LUM = 0.18; const val MIN_CONTRAST = 3.0
    private fun ch(v: Long): Double { val c = (v and 0xFF) / 255.0; return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
    fun lum(argb: Long) = 0.2126 * ch(argb shr 16) + 0.7152 * ch(argb shr 8) + 0.0722 * ch(argb)
    fun contrast(a: Long, b: Long): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    /** The spec accent for the surface (light set above lum 0.18); when neither reaches 3:1 (mid-grey 0.12-0.30), the stronger of black/white. */
    fun accent(sec: Sec, surf: Long): Long { val pref = if (lum(surf) > LIGHT_LUM) sec.light else sec.dark; val other = if (pref == sec.light) sec.dark else sec.light
        return when { contrast(pref, surf) >= MIN_CONTRAST -> pref; contrast(other, surf) >= MIN_CONTRAST -> other
            else -> if (contrast(0xFF000000, surf) >= contrast(0xFFFFFFFF, surf)) 0xFF000000 else 0xFFFFFFFF } }

    // ---- store (device prefs; never logged) ----
    private fun prefs(c: Context) = c.getSharedPreferences(STORE, Context.MODE_PRIVATE)
    fun all(c: Context): List<Pin> { migrate(c); return decAll(prefs(c).getString(KEY, null)) }
    private const val MIGRATED = "plans_pin_v116"
    /** vc116 N1: the old single plans.pin joins the kept pins once (Search116.migrated; a flag makes it run once, add() makes it idempotent). */
    private fun migrate(c: Context) { val p = prefs(c); if (p.getBoolean(MIGRATED, false)) return
        p.edit().putString(KEY, encAll(Search116.migrated(decAll(p.getString(KEY, null)), MyPlans.load(c).pin, Search116.guards(c)))).putBoolean(MIGRATED, true).apply() }
    private fun put(c: Context, ps: List<Pin>) = prefs(c).edit().putString(KEY, encAll(ps)).apply()
    fun points(c: Context) = all(c).map { it.at }
    fun add(c: Context, at: LatLon, now: Long = System.currentTimeMillis()) = put(c, add(all(c), at, now))
    fun remove(c: Context, at: LatLon) = put(c, remove(all(c), at))
    fun setAddr(c: Context, at: LatLon, addr: String) = put(c, withAddr(all(c), at, addr))
    fun addrOf(c: Context, at: LatLon): String = all(c).firstOrNull { meters(it.at, at) <= SNAP_M }?.addr ?: ""
    fun shownAt(c: Context, at: LatLon): String = shown(PinNotes.mine(c, at).name, addrOf(c, at))
    /** D: fill missing addresses (IO thread; Places.reverse is null offline, so it simply waits for the next online pass). */
    fun fillAddrs(c: Context): Boolean { var any = false
        all(c).filter { it.addr.isBlank() }.forEach { p -> Places.reverse(c, p.at)?.let { setAddr(c, p.at, it); any = true } }
        return any }
    fun rows(c: Context): List<Row> = all(c).map { p -> Row(shown(PinNotes.mine(c, p.at).name, p.addr), p.addr, p.at, Kind.PIN, p.droppedMs) } +
        Places.load(c).map { Row(it.name, "", it.at, Kind.SAVED) }
}
