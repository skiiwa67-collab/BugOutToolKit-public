package com.skiiwa.bugout

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 0.6.87: Da Vinci alt-routes v1.2 (103b229b) + addendum (d65d8270): 3 alternates, ETA order, label collision, real router data only.
 * 0.6.86 Da Vinci alt-routes v1 (581c3bbb). Main + up to 2 alternates in preview; in nav only via Route options or an alert.
 * Hazmat / truck-restricted alternates are hidden, or flagged (never choosable) when hiding removes the only faster option.
 * Data-driven restriction kinds so emergency routing / mesh hazard feeds can add new ones later.
 */
object AltRoutes {
    /** v1.2: up to 3 alternates (service_limits.max_alternates=3); engine returns 0-3, none when the trip has stops. */
    const val MAX_ALTS = 3
    const val ALT_COLOR = "#56B4E9"; const val ALT_OPACITY = 0.55f; const val ALT_WIDTH_MINUS_DP = 2
    const val FLAG_OUTLINE = "#E69F00"; const val HIT_DP = 48; const val CARD_MIN_DP = 48; const val TEXT_SP = 16; const val CALLOUT_MAX_DP = 200
    const val SIMILAR_MIN = 2.0
    const val FAILED = "Couldn't load other routes · retry"
    const val NONE = "No other routes found for this trip."
    const val STOPS = "Alternate routes are off when the trip has stops."

    enum class Restriction(val label: String) { HAZMAT("Hazmat restricted"), TRUCK("Truck restricted") }
    enum class Why(val text: String) { TUNNEL("Tunnel"), TOLL("Toll road"), HEIGHT("Height limit"), WEIGHT("Weight limit"), LENGTH("Length limit") }

    /** Every value comes from router output for this trip (addendum: real data only). */
    data class Option(val id: String, val min: Double, val km: Double, val tolls: Boolean = false, val highway: Boolean = false,
                      val truckRestrictions: Int = 0, val hazmat: Why? = null, val truckBreak: Why? = null, val ferry: Boolean = false)
    enum class Show { CHOOSABLE, FLAGGED, HIDDEN }
    data class Alt(val opt: Option, val show: Show, val line1: String, val line2: String, val restriction: Restriction? = null, val why: Why? = null)
    /** Alternates load state for the Route options sheet. */
    enum class Load { LOADING, READY, FAILED, STOPS, OFF }

    /** Router route -> option. Tolls/ferry/highway are the router's own summary flags (absent = false, never guessed). */
    fun of(id: String, r: RoadRoute) = Option(id, r.min, r.km, tolls = r.tolls == true, highway = r.highway == true, ferry = r.ferry == true)

    /** v1.2 order: ETA ascending; tie -> shorter distance; tie again -> router order (stable sort). */
    fun order(alts: List<Option>): List<Option> = alts.sortedWith(compareBy<Option>({ it.min.roundToInt() }, { it.km }))

    fun eta(alt: Double, main: Double): String { val d = alt - main
        return when { abs(d) <= SIMILAR_MIN -> "Similar ETA"; d > 0 -> "${d.roundToInt()} min slower"; else -> "${(-d).roundToInt()} min faster" } }

    /** Line 2: the single biggest real difference. Tolls > Ferry > distance > highway; "" when nothing differs (callout shows line 1 only). */
    fun diff(alt: Option, main: Option): String { val dKm = alt.km - main.km; val dMi = dKm * Us.MI_PER_KM
        val dShown = if (Us.metric) dKm else dMi; val u = if (Us.metric) "km" else "mi"
        return when {
            main.tolls && !alt.tolls -> "No tolls"
            alt.tolls && !main.tolls -> "Tolls"
            alt.ferry && !main.ferry -> "Ferry"
            abs(dShown) >= 0.5 -> if (dShown > 0) "+${dShown.roundToInt().coerceAtLeast(1)} $u" else "${(-dShown).roundToInt().coerceAtLeast(1)} $u shorter"
            alt.highway && !main.highway -> "Highway"
            main.highway && !alt.highway -> "No highway"
            else -> "" } }

    /** Visible alternates (never more than MAX_ALTS), ETA order. No safety claims; never red. */
    fun plan(main: Option, alts: List<Option>, hazmatOn: Boolean): List<Alt> {
        fun restr(o: Option): Pair<Restriction, Why>? = when {
            hazmatOn && o.hazmat != null -> Restriction.HAZMAT to o.hazmat
            o.truckBreak != null -> Restriction.TRUCK to o.truckBreak
            else -> null }
        val ok = alts.filter { restr(it) == null }
        val onlyFaster = ok.none { it.min < main.min }
        return order(alts).mapNotNull { o -> val r = restr(o)
            val show = when { r == null -> Show.CHOOSABLE; onlyFaster && o.min < main.min -> Show.FLAGGED; else -> Show.HIDDEN }
            if (show == Show.HIDDEN) null
            else if (r != null) Alt(o, show, "◆ ${r.first.label}", r.second.text, r.first, r.second)
            else Alt(o, show, eta(o.min, main.min), diff(o, main)) }.take(MAX_ALTS) }

    /** Tap an alternate: it becomes main, old main becomes an alternate. Flagged ones can't be picked. */
    fun pick(main: Option, alts: List<Option>, picked: Alt): Pair<Option, List<Option>> =
        if (picked.show != Show.CHOOSABLE) main to alts else picked.opt to (listOf(main) + alts.filter { it.id != picked.opt.id })

    /** v1.2: "Fastest" only if no alternate is faster by more than 2 min; otherwise no tag (never a best-route claim). */
    fun mainTag(main: Option, alts: List<Option>, preview: Boolean): String? =
        if (!preview || alts.any { main.min - it.min > SIMILAR_MIN }) null else "Fastest"

    /** Route options row detail: distance, tolls, ferry (router values only). */
    fun detail(o: Option): String = listOfNotNull(Us.dist(o.km), if (o.tolls) "Tolls" else "No tolls", if (o.ferry) "Ferry" else null).joinToString(" · ")

    /** Alternates are drawn only in preview, or in nav when Route options is open / an alert proposes one; never in PiP. */
    fun drawAlts(preview: Boolean, navOptionsOpen: Boolean, alertProposed: Boolean, pip: Boolean) = !pip && (preview || navOptionsOpen || alertProposed)

    // ---- Label collision (v1.2 map labels): callouts never cover YOU, the Fastest tag, pins, chrome, map center or the sheet. ----
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
        fun hits(o: Box, gap: Float) = l < o.r + gap && o.l < r + gap && t < o.b + gap && o.t < b + gap
        /** 0.6.88: does segment a-b pass within [gap] of this box (Liang-Barsky clip on the inflated box). */
        fun crosses(a: Pt, b: Pt, gap: Float): Boolean { val dx = b.x - a.x; val dy = b.y - a.y; var t0 = 0f; var t1 = 1f
            for ((p, q) in listOf(-dx to a.x - (l - gap), dx to (r + gap) - a.x, -dy to a.y - (t - gap), dy to (this.b + gap) - a.y)) {
                if (p == 0f) { if (q < 0f) return false } else { val u = q / p; if (p < 0f) { if (u > t1) return false; if (u > t0) t0 = u } else { if (u < t0) return false; if (u < t1) t1 = u } } }
            return true }
        val cx get() = (l + r) / 2; val cy get() = (t + b) / 2 }
    data class Pt(val x: Float, val y: Float)
    enum class Level { FULL, LINE1, NONE }
    data class Placed(val id: String, val level: Level, val box: Box?)
    /** 9 spots along the line, middle first. */
    val SPOTS = listOf(0.50, 0.42, 0.58, 0.35, 0.65, 0.30, 0.70, 0.25, 0.75)
    const val GAP_DP = 4f; const val TAIL_DP = 8f
    /** 0.6.88: callouts step away from their line (8, 32, 64dp) so a big fs1.5 card can clear the other route lines. */
    val TAILS_DP = listOf(TAIL_DP, 32f, 64f)
    /** 0.6.88: M3 16sp body text renders on a 24sp line (1.5x); the old 1.3x under-sized cards at fs1.5 so they grew onto lines. */
    const val LINE_H = 1.5f
    fun onAnyLine(b: Box, lines: List<List<Pt>>, gap: Float) = lines.any { ln -> ln.zipWithNext().any { (p, q) -> b.crosses(p, q, gap) } }

    /** Point at fraction f of a screen polyline (by length). */
    fun at(line: List<Pt>, f: Double): Pt? { if (line.size < 2) return line.firstOrNull()
        val seg = line.zipWithNext { a, b -> Math.hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()) }; val total = seg.sum(); if (total <= 0) return line.first()
        var want = total * f; for ((i, d) in seg.withIndex()) { if (want <= d) { val a = line[i]; val b = line[i + 1]; val k = (want / d).toFloat()
            return Pt(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k) }; want -= d }
        return line.last() }

    /** Callout size in px: wrap_content, 16sp x fontScale, at most 200dp wide, 48dp min height; text wraps (never "…"). */
    fun size(lines: List<String>, fontScale: Float, dens: Float, iconDp: Float = 0f): Pair<Float, Float> {   // 0.6.96 T2: [iconDp] rides line 1
        val sp = TEXT_SP * fontScale * dens; val pad = 12 * dens; val maxW = CALLOUT_MAX_DP * dens; val ic = if (iconDp > 0f) (iconDp + ICON_GAP_DP) * dens else 0f
        val inner = maxW - 2 * pad; val rows = lines.filter { it.isNotEmpty() }.withIndex().sumOf { (i, it) -> kotlin.math.ceil(it.length * 0.55 * sp / (inner - if (i == 0) ic else 0f)).toInt().coerceAtLeast(1) }
        val w = (lines.withIndex().maxOf { (i, it) -> it.length * 0.55f * sp + if (i == 0) ic else 0f } + 2 * pad).coerceAtMost(maxW)
        return w to (rows * sp * LINE_H + 16 * dens).coerceAtLeast(CARD_MIN_DP * dens) }

    /** Try each spot, above then below the line, keeping a 4dp gap from every obstacle and earlier callout; must stay on screen. */
    fun fit(line: List<Pt>, w: Float, h: Float, taken: List<Box>, screen: Box, dens: Float, lines: List<List<Pt>> = emptyList(), spots: List<Double> = SPOTS): Box? {
        val gap = GAP_DP * dens
        for (td in TAILS_DP) { val tail = td * dens
        for (f in spots) { val p = at(line, f) ?: return null
            for (above in listOf(true, false)) { val l = (p.x - w / 2).coerceIn(screen.l, (screen.r - w).coerceAtLeast(screen.l))
                val b = if (above) Box(l, p.y - tail - h, l + w, p.y - tail) else Box(l, p.y + tail, l + w, p.y + tail + h)
                if (b.l < screen.l || b.t < screen.t || b.r > screen.r || b.b > screen.b) continue
                if (taken.none { it.hits(b, gap) } && !onAnyLine(b, lines, gap)) return b } } }
        return null }

    /** Fallback ladder per alternate (ETA order = priority): full 2-line callout, line 1 only, or no callout (row in Route options carries it). */
    fun place(alts: List<Triple<String, List<Pt>, Pair<String, String>>>, obstacles: List<Box>, screen: Box, fontScale: Float, dens: Float, lines: List<List<Pt>> = emptyList(), iconDp: Float = 0f,
              spotsFor: (String) -> List<Double> = { SPOTS }): List<Placed> {
        val taken = obstacles.toMutableList()
        return alts.map { (id, line, txt) ->
            val full = listOf(txt.first, txt.second).filter { it.isNotEmpty() }
            val tries = if (full.size > 1) listOf(Level.FULL to full, Level.LINE1 to listOf(txt.first)) else listOf(Level.LINE1 to listOf(txt.first))
            tries.firstNotNullOfOrNull { (lv, ls) -> val (w, h) = size(ls, fontScale, dens, iconDp); fit(line, w, h, taken, screen, dens, lines, spotsFor(id))?.let { lv to it } }
                ?.let { (lv, b) -> taken += b; Placed(id, lv, b) } ?: Placed(id, Level.NONE, null) } }

    /** vc120: spots nearest the given fraction first (the point furthest from the current route). */
    fun spotsNear(f: Double): List<Double> = (listOf(f) + SPOTS).sortedBy { abs(it - f) }
    /** Fastest tag goes on the main line first (it is an obstacle for every callout); it also never covers YOU. */
    fun placeTag(main: List<Pt>, w: Float, h: Float, obstacles: List<Box>, screen: Box, dens: Float, lines: List<List<Pt>> = emptyList()): Box? = fit(main, w, h, obstacles, screen, dens, lines)

    /** [mode] = the mode the alternate was costed for (0.6.96 T2: an 18dp icon on callout line 1). */
    data class MapAlt(val id: String, val path: List<LatLon>, val line1: String, val line2: String, val mode: TravelMode? = null,
                      /** vc120: option dash key (Alt120.Kind.key), previewed flag, callout spot (fraction along the line furthest from the current route). */
                      val dash: String? = null, val pv: Boolean = false, val spot: Double? = null)
    const val ICON_DP = 18f; const val ICON_GAP_DP = 6f
    const val FASTEST = "Fastest"; const val YOU_DP = 48f; const val PIN_DP = 96f; const val CENTER_DP = 48f
    /** 0.6.89 #7: route preview sheet opens at up to 45% of the screen (portrait); rows snap whole above the pinned Start. */
    const val SHEET_FRAC = 0.45f; const val LABEL_OFF_DP = 14f
    /** Height that shows only whole rows: the largest prefix of [hs] (with [gap] between) that fits in [max]; all of them when unbounded. */
    fun snapHeight(hs: List<Int>, gap: Int, max: Int): Int { val total = hs.sum() + gap * (hs.size - 1).coerceAtLeast(0); if (total <= max) return total
        var acc = 0; var best = 0; hs.forEachIndexed { i, h -> acc += h + (if (i > 0) gap else 0); if (acc <= max) best = acc }
        return if (best > 0) best else max }
    /** Destination label (required): collision order above, right, left, then below the pin; never on a route line or obstacle when a spot exists. */
    fun placeLabel(p: Pt, w: Float, h: Float, taken: List<Box>, screen: Box, dens: Float, lines: List<List<Pt>> = emptyList()): Box {
        val o = LABEL_OFF_DP * dens; val gap = GAP_DP * dens
        val c = listOf(Box(p.x - w / 2, p.y - o - h, p.x + w / 2, p.y - o), Box(p.x + o, p.y - h / 2, p.x + o + w, p.y + h / 2),
            Box(p.x - o - w, p.y - h / 2, p.x - o, p.y + h / 2), Box(p.x - w / 2, p.y + o, p.x + w / 2, p.y + o + h))
        val on = c.filter { it.l >= screen.l && it.t >= screen.t && it.r <= screen.r && it.b <= screen.b }
        return on.firstOrNull { b -> taken.none { it.hits(b, gap) } && !onAnyLine(b, lines, gap) } ?: on.firstOrNull { b -> taken.none { it.hits(b, gap) } } ?: on.firstOrNull()
            ?: c[0].let { b -> val l = b.l.coerceIn(screen.l, (screen.r - w).coerceAtLeast(screen.l)); val t = b.t.coerceIn(screen.t, (screen.b - h).coerceAtLeast(screen.t)); Box(l, t, l + w, t + h) } }
    /** Truck profile line (active profile values), or the not-set note. */
    /** Tractor + trailer overall length: trailer plus a typical 19 ft day-cab tractor (the profile stores trailer length only). */
    const val TRACTOR_FT = 19.0
    fun profileLine(t: Truck, set: Boolean): String = if (!set) ValhallaJson.TRUCK_UNSET else "Truck profile: " + Us.truckDims(t.heightFt, t.weightLb, t.trailerFt + TRACTOR_FT)
    /** End-side button column (3D, Layers, Search, Mesh), top bar strip, the 48dp map center and the bottom sheet. */
    fun chrome(w: Float, h: Float, bottomDp: Float, dens: Float): List<Box> = listOf(
        Box(w - 72 * dens, 0f, w, h), Box(0f, 0f, w, 72 * dens), around(Pt(w / 2, h / 2), CENTER_DP, dens), Box(0f, h - bottomDp * dens, w, h))
    /** A square obstacle of [dp] around a screen point (YOU dot, destination pin, map center). */
    fun around(p: Pt, dp: Float, dens: Float) = (dp * dens / 2).let { Box(p.x - it, p.y - it, p.x + it, p.y + it) }
}

@Composable
fun AltCallout(a: AltRoutes.Alt, night: Boolean, onPick: () -> Unit, onExplain: () -> Unit) {
    val flagged = a.show == AltRoutes.Show.FLAGGED
    val bg = if (night) Color(0xFF1E232B) else Color.White; val fg = if (night) Color(0xFFEDEFF2) else Color(0xFF1A1A1A)
    val outline = if (flagged) Color(0xFFE69F00) else Color.Transparent
    Surface(color = bg, shape = RoundedCornerShape(12.dp), shadowElevation = 3.dp,
        modifier = Modifier.testTag("alt:${a.opt.id}").widthIn(max = AltRoutes.CALLOUT_MAX_DP.dp).heightIn(min = AltRoutes.CARD_MIN_DP.dp)
            .border(2.dp, outline, RoundedCornerShape(12.dp)).clickable { if (flagged) onExplain() else onPick() }
            .semantics { contentDescription = "${a.line1}, ${a.line2}" }) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(a.line1, color = fg, fontSize = AltRoutes.TEXT_SP.sp, softWrap = true)
            if (a.line2.isNotEmpty()) Text(a.line2, color = fg.copy(alpha = 0.8f), fontSize = AltRoutes.TEXT_SP.sp, softWrap = true) } }
}


/** Fastest tag + callouts, placed by [AltRoutes.place]: never over YOU, the tag, the pin, the end-side buttons, the map center or the sheet. */
@Composable
fun AltMapLabels(main: List<AltRoutes.Pt>, alts: List<Pair<AltRoutes.MapAlt, List<AltRoutes.Pt>>>, fastest: Boolean, you: AltRoutes.Pt?, dest: AltRoutes.Pt?,
                 w: Float, h: Float, bottomDp: Float, night: Boolean, startDp: Float = 0f, destLabel: String? = null, onPick: (String) -> Unit) {
    if (w <= 0f || h <= 0f) return
    val d = androidx.compose.ui.platform.LocalDensity.current; val dens = d.density; val fs = d.fontScale
    val top135 = AltLbl135.topPx(AltCam134.topDp, dens); val screen = AltRoutes.Box(startDp * dens, top135, w, h - AltLbl135.bottomDp(bottomDp, AltCam134.sheetDp) * dens)   // vc135 item 2: never under the banner   // 0.6.89: compact = the map area right of the start panel
    val obstacles = AltRoutes.chrome(w, h, bottomDp, dens) + listOfNotNull(you?.let { AltRoutes.around(it, AltRoutes.YOU_DP, dens) }, dest?.let { AltRoutes.around(it, AltRoutes.PIN_DP, dens) })
    val tagSize = AltRoutes.size(listOf(AltRoutes.FASTEST), fs, dens)
    val altLines = alts.map { it.second }
    // 0.6.89 #7: the destination label is placed first (above/right/left/below) and becomes an obstacle; the Fastest tag keeps off every line incl. the main one.
    val lbl = if (destLabel != null && dest != null) AltRoutes.size(listOf(destLabel), fs, dens).let { (lw, lh) -> AltRoutes.placeLabel(dest, lw, lh, obstacles.filter { o -> !(o.l < dest.x && dest.x < o.r && o.t < dest.y && dest.y < o.b) }, screen, dens, listOf(main) + altLines) } else null
    val tag = if (fastest) AltRoutes.placeTag(main, tagSize.first, tagSize.second, obstacles + listOfNotNull(lbl), screen, dens, listOf(main) + altLines) else null
    val ic = if (alts.any { it.first.mode != null }) AltRoutes.ICON_DP else 0f
    val placed = AltRoutes.place(alts.map { (a, pts) -> Triple(a.id, pts, a.line1 to a.line2) }, obstacles + listOfNotNull(tag, lbl), screen, fs, dens, listOf(main) + altLines, ic,
        { id -> alts.firstOrNull { it.first.id == id }?.first?.spot?.let(AltRoutes::spotsNear) ?: AltRoutes.SPOTS })
    val bg = if (night) Color(0xFF1E232B) else Color.White; val fg = if (night) Color(0xFFEDEFF2) else Color(0xFF1A1A1A)
    @Composable fun at(b: AltRoutes.Box, tagName: String, onTap: (() -> Unit)?, lines: List<String>, mode: TravelMode? = null, dash: String? = null) =
        Surface(color = bg, shape = RoundedCornerShape(12.dp), shadowElevation = 3.dp,
            modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(b.l.toInt(), b.t.toInt()) }.width(with(d) { (b.r - b.l).toDp() }).heightIn(min = with(d) { (b.b - b.t).toDp() })
                .testTag(tagName).let { if (onTap != null) it.clickable { onTap() } else it }.semantics { contentDescription = lines.joinToString(", ") }) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { lines.forEachIndexed { i, t ->
                if (i == 0 && mode != null) androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    ModeIcon(mode, AltRoutes.ICON_DP, tint = fg); androidx.compose.foundation.layout.Spacer(Modifier.width(AltRoutes.ICON_GAP_DP.dp))
                    Text(t, color = fg, fontSize = AltRoutes.TEXT_SP.sp, softWrap = true) }
                else if (i == 0 && dash != null) androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {   // vc120: 24dp dash swatch
                    RouteCol123.kindOf(dash).let { k -> AltSwatch120(k, k?.let { Color(Alt120.argb(RouteCol123.icon(it, Fam119.current()))) } ?: fg) };   // vc123 K.1: option colour androidx.compose.foundation.layout.Spacer(Modifier.width(AltRoutes.ICON_GAP_DP.dp))
                    Text(t, color = fg, fontSize = AltRoutes.TEXT_SP.sp, softWrap = true) }
                else Text(t, color = if (i == 0) fg else fg.copy(alpha = 0.8f), fontSize = AltRoutes.TEXT_SP.sp, softWrap = true) } } }
    tag?.let { at(it, "alt:fastest", null, listOf(AltRoutes.FASTEST)) }
    if (lbl != null && destLabel != null) Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(lbl.l.toInt(), lbl.t.toInt()) }.width(with(d) { (lbl.r - lbl.l).toDp() }).heightIn(min = with(d) { (lbl.b - lbl.t).toDp() }).testTag("alt:destLabel"),
        contentAlignment = androidx.compose.ui.Alignment.Center) { Text(destLabel, color = fg, fontSize = AltRoutes.TEXT_SP.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, softWrap = true,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(bg, blurRadius = 8f))) }   // halo
    placed.forEach { p -> val a = alts.first { it.first.id == p.id }.first; val b = p.box ?: return@forEach
        if (AltLbl135.shows(b.t, top135)) at(b, "alt:${p.id}", { if (Alt120.mine(p.id)) Alt120.session.pick(p.id) else onPick(p.id) }, if (p.level == AltRoutes.Level.FULL) listOf(a.line1, a.line2) else listOf(a.line1), a.mode, a.dash) }
}

/** 0.6.89 #7: a vertical list that only ever shows whole children (rows never cut in half); scrolls by drag when it can't show them all. */
@Composable fun SnapRows(modifier: Modifier = Modifier, gap: androidx.compose.ui.unit.Dp = 8.dp, content: @Composable () -> Unit) {
    val offS = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }; val maxOff = androidx.compose.runtime.remember { floatArrayOf(0f) }
    val st = androidx.compose.foundation.gestures.rememberScrollableState { dl -> val o = offS.floatValue; offS.floatValue = (o - dl).coerceIn(0f, maxOff[0]); o - offS.floatValue }
    androidx.compose.ui.layout.Layout(content, modifier.fillMaxWidth().clipToBounds().scrollable(st, androidx.compose.foundation.gestures.Orientation.Vertical)) { ms, c ->
        val g = gap.roundToPx(); val ps = ms.map { it.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }
        val total = ps.sumOf { it.height } + g * (ps.size - 1).coerceAtLeast(0)
        val vis = if (c.hasBoundedHeight) AltRoutes.snapHeight(ps.map { it.height }, g, c.maxHeight) else total
        maxOff[0] = (total - vis).coerceAtLeast(0).toFloat(); val o = offS.floatValue.coerceAtMost(maxOff[0]).toInt()
        layout(c.maxWidth, vis.coerceAtLeast(c.minHeight)) { var y = -o; ps.forEach { it.place(0, y); y += it.height + g } } }
}
