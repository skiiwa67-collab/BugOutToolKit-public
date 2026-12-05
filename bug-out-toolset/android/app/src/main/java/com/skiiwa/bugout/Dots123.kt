package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** vc123 (3/4): search results as lettered map pins (Da Vinci davinci-search-result-dots-v1 19dd44bb; Saxon aa0ade6d D-1..D-3).
 *  Pure rules + the one shared result-pin state the map (ResultDots123.kt) and the result cards read. */
object Dots123 {
    const val MAX = 10; const val LETTERS = "ABCDEFGHIJ"; const val CAPTION = "Showing 10 on map"
    const val PIN_DP = 28f; const val PIN_SEL_DP = 36f; const val LETTER_SP = 14f; const val LETTER_SEL_SP = 18f
    const val OUTLINE_DP = 2f; const val OUTLINE_SEL_DP = 3f; const val OUTLINE_MIN_DP = 2f   // D-3: never under 2dp at any size
    const val TAP_DP = 48f; const val BADGE_DP = 24f; const val BADGE_SP = 16f; const val LABEL_SP = 16f; const val LABEL_MAX_DP = 120f
    const val EDGE_DP = 16f; const val SIDE_DP = 32f; const val MAX_Z = 16.0; const val MIN_Z = 4.0; const val EASE_MS = 600
    const val TIP = 1.35f   // teardrop height / body width (never round like YOU or the My Places dots)
    const val SEL_ALPHA_X = 2.0   // D2: selected card = vc116 tint at double alpha + 2dp Results-accent border

    data class Dot(val letter: Char, val name: String, val at: LatLon, val meters: Double?)
    data class Look(val fill: String, val letter: String, val outline: String)

    /** D1: list order, A-J, cap 10; the rest stay in the list without a pin. */
    fun dots(hits: List<Triple<String, LatLon, Double?>>): List<Dot> = hits.take(MAX).mapIndexed { i, (n, at, m) -> Dot(LETTERS[i], n, at, m) }
    fun letter(i: Int): Char? = LETTERS.getOrNull(i)
    fun caption(n: Int): String? = if (n > MAX) CAPTION else null
    /** Short-name label: the name, or the first address part. Capped by [LABEL_MAX_DP] at render (ellipsis). */
    fun short(name: String): String = name.split(',').map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: name.trim()
    fun ellipsize(s: String, maxChars: Int): String = if (s.length <= maxChars) s else s.take(maxOf(1, maxChars - 1)).trimEnd() + "…"
    /** ~0.55 em per glyph: chars that fit [LABEL_MAX_DP] at [LABEL_SP] × font scale. */
    fun labelChars(fontScale: Float): Int = maxOf(4, (LABEL_MAX_DP / (LABEL_SP * fontScale * 0.55f)).toInt())
    fun speak(d: Dot): String = listOf("Result ${d.letter}", d.name, Places.dist(d.meters)).filter { it.isNotEmpty() }.joinToString(", ")

    fun pinDp(sel: Boolean) = if (sel) PIN_SEL_DP else PIN_DP
    fun letterSp(sel: Boolean) = if (sel) LETTER_SEL_SP else LETTER_SP
    fun outlineDp(sel: Boolean) = maxOf(OUTLINE_MIN_DP, if (sel) OUTLINE_SEL_DP else OUTLINE_DP)

    /** D1 table; D-1: while a route is on the map the pins use the inverted skin ink (SheetClose chip colours), never the route core. */
    fun look(f: Fam119.F, nav: Boolean): Look = if (!nav) when (f) {
        Fam119.F.NIGHT -> Look("#285066", "#D9B98C", "#D9B98C"); else -> Look("#0072B2", "#FFFFFF", "#FFFFFF") }
        else when (f) { Fam119.F.LIGHT -> Look("#1A1F27", "#FFFFFF", "#FFFFFF"); Fam119.F.DARK -> Look("#E8ECF1", "#1A1F27", "#1A1F27"); Fam119.F.NIGHT -> Look("#D9B98C", "#1A1F27", "#1A1F27") }
    fun argb(hex: String): Long = 0xFF000000 or hex.removePrefix("#").toLong(16)

    /** D3 padding (px) from the keep-out rects in map coordinates: wide rects = banner (top) / sheet (bottom); narrow = rose box etc. on its side. */
    data class Pad(val l: Int, val t: Int, val r: Int, val b: Int)
    data class R(val l: Float, val t: Float, val r: Float, val b: Float)
    fun pad(w: Int, h: Int, rects: List<R>, dn: Float): Pad { var t = 0f; var b = 0f; var l = 0f; var r = 0f
        rects.forEach { x -> if (x.r <= 0f || x.l >= w || x.b <= 0f || x.t >= h) return@forEach
            if (x.r - x.l >= w / 2f) { if ((x.t + x.b) / 2 < h / 2f) t = maxOf(t, x.b) else b = maxOf(b, h - x.t) }
            else if (x.b - x.t < h * 0.6f) { if ((x.l + x.r) / 2 < w / 2f) l = maxOf(l, x.r) else r = maxOf(r, w - x.l) } }
        val e = EDGE_DP * dn; val s = SIDE_DP * dn
        return Pad((l + s).toInt(), (t + e).toInt(), (r + s).toInt(), (b + e).toInt()) }
    /** Points the fit covers: every dot plus YOU when there is a fix. */
    fun fitPoints(d: List<Dot>, me: LatLon?): List<LatLon> = d.map { it.at } + listOfNotNull(me)
    fun clampZoom(z: Double) = z.coerceIn(MIN_Z, MAX_Z)

    // ---- shared state (Compose snapshot) ----
    var shown by mutableStateOf<List<Dot>>(emptyList()); private set
    var total by mutableIntStateOf(0); private set
    var sel by mutableIntStateOf(0); private set
    /** Bumps: [fitRev] once per new query (D3), [selRev] card tap (map eases if off-screen), [pickRev] pin tap (card scrolls in), [restoreRev] Close/Back (D4). */
    var fitRev by mutableIntStateOf(0); private set
    var selRev by mutableIntStateOf(0); private set
    var pickRev by mutableIntStateOf(0); private set
    var restoreRev by mutableIntStateOf(0); private set
    /** A route is on the map (D-1): the cards' badges follow the pins' inverted look. */
    var navOn by mutableStateOf(false)
    private var key: List<Dot> = emptyList()
    /** D-2: while pins are up during nav the follow camera holds; clearing them hands the camera back to follow. */
    val holdsCam get() = shown.isNotEmpty()

    /** New results: replace the pins, select A, fit once (a same list again never re-fits). */
    fun show(hits: List<Triple<String, LatLon, Double?>>) { val d = dots(hits); total = hits.size
        if (d == key) return; key = d; shown = d; sel = 0; if (d.isNotEmpty()) fitRev++ }
    /** Clearing the text field / a new empty query: pins gone, camera left where it is. */
    fun clear() { key = emptyList(); shown = emptyList(); total = 0; sel = 0 }
    /** Close / Back (D4): pins gone and the pre-search camera back (the map skips it in nav: follow resumes, D-2). */
    fun close() { val had = shown.isNotEmpty(); clear(); if (had) restoreRev++ }
    /** Route on a result: pins gone, no camera restore; the normal destination pin + route take over. */
    fun routing() { clear() }
    fun select(i: Int, fromMap: Boolean) { if (i !in shown.indices) return; sel = i; if (fromMap) pickRev++ else selRev++ }
}
