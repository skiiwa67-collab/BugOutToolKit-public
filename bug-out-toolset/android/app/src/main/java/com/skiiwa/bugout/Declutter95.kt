package com.skiiwa.bugout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/** 0.6.95 drill-screen declutter (Da Vinci v1 + erratum 1-3, Saxon gate v1 + e3). Pure rules first, composables at the end. */
object D95 {
    /** per-App UI state for the declutter (one remember keeps App() under the JVM method-size limit) */
    class Ui { val notices = NoticeStack.State(); var noticePx by mutableIntStateOf(0); var tools by mutableStateOf(false) }
    /** E2-3: the app bar row (black bar + ⋮) is removed in nav and drill on the Map screen. Plain browse keeps it (v1 §8 Rule 1, Saxon "browse untouched"). */
    fun noAppBar(screen: Screen, navActive: Boolean, drillMode: Boolean) = screen == Screen.MAP && (navActive || drillMode)
    /** E2-2: the separate "⌕ Places" chip is gone wherever the declutter applies; the magnifier opens search + Places. */
    fun placesChip(screen: Screen, navActive: Boolean, drillMode: Boolean, sheetOpen: Boolean) = screen == Screen.MAP && !noAppBar(screen, navActive, drillMode) && !(navActive && !sheetOpen)
    const val CARD_GAP_DP = 8
    /** Turn card top = measured top chrome bottom (drill banner, or the status inset) + 8dp. Never a fixed offset. */
    fun cardTopDp(topChromeBottomDp: Float) = topChromeBottomDp + CARD_GAP_DP
    /** Map/camera top pad in portrait nav: card top + measured card height + 8dp (card height falls back to the spec min before first layout). */
    fun navPadTopDp(topChromeBottomDp: Float, cardDp: Float) = cardTopDp(topChromeBottomDp) + (if (cardDp > 0f) cardDp else NavSpec.BANNER_DP.toFloat()) + 8f
    /** Banner line 2 also carries the old app-bar "DRILL · 911…" (F4). */
    fun drillLine2(alertPhase: Boolean) = if (alertPhase) DrillBanner.LINE2 + " · 911…" else DrillBanner.LINE2
    /** E1/3.7: the attribution row reserved directly above the sheet top (logo 20dp + 8dp). */
    const val ATTR_ROW_DP = 28
    private val sheetTop = mutableFloatStateOf(Float.NaN); var sheetTopPx: Float get() = sheetTop.floatValue; set(v) { sheetTop.floatValue = v }
    /** E1: chrome height for MapAttr, measured from the NavSheet body top while it is shown, else from the bottom column top. */
    fun chromeDp(rootH: Float, columnTopPx: Float, sheetTopPx: Float, density: Float) = ((rootH - (if (sheetTopPx.isNaN()) columnTopPx else sheetTopPx)) / density).coerceAtLeast(0f)
    /** Q8b / F9 / F16: nav camera end pad = measured right stack hit rect (keep-out already +8dp); browse keeps the chips rect. Eases ≥ 250 ms. */
    const val RIGHT_STACK_KEY = "rightStack"
    fun endPadKey(nav: Boolean) = if (nav) RIGHT_STACK_KEY else "chips"
    const val PAD_ANIM_MS = 250
}

/** Q8c / T23: debug screenshot hazards are flagged at the source and always read "TEST · …" (never stripped). */
object TestHazards {
    const val PREFIX = "TEST · "
    fun label(name: String, isTest: Boolean): String { if (!isTest || name.startsWith(PREFIX)) return name; return PREFIX + name.removeSuffix(" (TEST)") }
    fun label(h: Hazard) = label(h.name, h.isTest)
    fun of(h: Hazard): Hazard = if (h.isTest) h.copy(name = label(h)) else h
}

/** v1 §4 notice slot + NH-X1/NH-X2 + F1-F3 + F22/F23: per-id collapse in memory, cleared at nav end. */
object NoticeStack {
    data class Item(val id: String, val name: String, val lethal: Boolean, val level: Int, val active: Boolean = true)
    const val LETHAL_BG = 0xFFD55E00; const val WARN_AMBER = 0xFFE69F00
    const val NOTICE_FADE_S = 8; const val WARN_FADE_S = 10
    private val reshow = mutableDoubleStateOf(10.0)
    /** F23 tunable (warn-only range 5-30 min): a collapsed lethal item that is still Here/Route re-expands every interval. */
    var lethalReshowMin: Double get() = reshow.doubleValue; set(v) { reshow.doubleValue = v; Tunables.warnRange("lethalReshowMin", v, 5.0, 30.0) }
    class State { val collapsed = HashMap<String, Pair<Long, Int>>()   // id -> (collapsed at, level then)
        fun clear() = collapsed.clear() }
    fun of(h: Hazard): Item = Item(h.name, short(TestHazards.label(h)), h.lethal, if (h.lethal) 3 else 1)
    fun short(name: String) = name.substringBefore(" (").trim()
    /** F2/F23: new id → expanded; upgrade (level up) → expanded; same-level or ETA updates → no-op; lethal still active → re-expands every [lethalReshowMin]. */
    fun expanded(s: State, it: Item, nowMs: Long, reshowMin: Double = lethalReshowMin): Boolean { val c = s.collapsed[it.id] ?: return true
        if (it.level > c.second) return true
        return it.lethal && it.active && nowMs - c.first >= (reshowMin * 60_000).toLong() }
    fun collapse(s: State, items: List<Item>, nowMs: Long) { items.forEach { s.collapsed[it.id] = nowMs to it.level } }
    /** NH-X1: non-lethal-only stacks fade to the chip after 8 s (Warnings 10 s); lethal never auto-fades. */
    fun autoFade(items: List<Item>, shownForMs: Long) = items.none { it.lethal } && shownForMs >= (if (items.any { it.level >= 2 }) WARN_FADE_S else NOTICE_FADE_S) * 1000L
    /** F22: every lethal item named; "+N" counts NON-lethal items only; never count-only while a lethal item is active. */
    fun chip(items: List<Item>): String { val l = items.filter { it.lethal }; val n = items.size - l.size
        if (l.isEmpty()) return "ⓘ $n " + (if (n == 1) "notice" else "notices")
        return l.joinToString(" · ") { "⛔ " + it.name } + (if (n > 0) " +$n" else "") }
    fun describe(items: List<Item>): String { val l = items.filter { it.lethal }; val n = items.size - l.size
        return "Alerts: " + (if (l.isEmpty()) "" else l.joinToString(", ") { it.name }) + (if (n > 0) (if (l.isEmpty()) "" else ", plus ") + "$n other " + (if (n == 1) "notice" else "notices") else "") + ". Tap to show." }
}

/** E2-1 / F19 / F21 / F24: the GPS badge beside the compass rose (a sibling overlay; the dial's own drawing is untouched). */
object GpsBadge {
    const val SIZE_DP = 20; const val HIT_DP = 48
    /** Center on the ring at 66° (top-right), R + 26dp out, from the dial center (DIAM/2, H - DIAM/2). Returns the 48dp hit rect (start, bottom-up). */
    /** Badge center on the ring at 66° clockwise from north, R + 26dp out from the dial center (DIAM/2 from start and bottom): ≈ (136.6, 93.6) dp. */
    fun centerDp(): Pair<Float, Float> { val r = Dial.DIAM_DP / 2f; val a = Math.toRadians(66.0); return (r + (r + 26f) * kotlin.math.sin(a).toFloat()) to (r + (r + 26f) * kotlin.math.cos(a).toFloat()) }
    fun hitStartDp() = maxOf(centerDp().first - HIT_DP / 2f, Dial.DIAM_DP.toFloat())   // vc137 (Skippy tap-steal 3): never over the rose box (118dp)
    fun hitBottomDp() = centerDp().second - HIT_DP / 2f
    enum class Kind { NONE, NO_FIX, STALE }
    fun kind(hasFix: Boolean, stale: Boolean, noFixTapped: Boolean) = if (!hasFix || noFixTapped) Kind.NO_FIX else if (stale) Kind.STALE else Kind.NONE
    fun describe(k: Kind, asOf: String?) = when (k) { Kind.NONE -> ""; Kind.NO_FIX -> "No GPS" + (asOf?.let { ", showing last known, as of $it" } ?: ""); Kind.STALE -> "GPS stale, showing last known" + (asOf?.let { ", as of $it" } ?: "") }
    /** F24 glyph on a 20×20 grid: a location pin (head ring + tip) with a diagonal slash. Never a plain circle + bar. */
    fun glyph(x: Float, y: Float): Boolean { val dx = x - 10f; val dy = y - 8f; val d = kotlin.math.sqrt(dx * dx + dy * dy)
        val head = d <= 6f && d >= 2.2f
        val tip = y in 8f..18.5f && kotlin.math.abs(dx) <= (18.5f - y) * 0.42f && d > 2.2f
        val slash = kotlin.math.abs((y - 2f) - (x - 2f)) <= 1.6f && x in 2f..18f
        val gap = kotlin.math.abs((y - 2f) - (x - 2f)) in 1.6f..2.8f && x in 2f..18f
        return slash || ((head || tip) && !gap) }
    /** The lethal no-entry icon on the same grid: filled circle with a horizontal bar knocked out. */
    fun noEntry(x: Float, y: Float): Boolean { val dx = x - 10f; val dy = y - 10f; return dx * dx + dy * dy <= 81f && !(y in 8.5f..11.5f && x in 4.5f..15.5f) }
    fun raster(f: (Float, Float) -> Boolean): BooleanArray = BooleanArray(400) { i -> f(i % 20 + 0.5f, i / 20 + 0.5f) }
}

/** v1 §3.4 ETA chip fallback order. 0.6.96 e4 T2 / F44 / F46: the [ModeEta] ladder (full -> drop miles -> drop "ETA" -> 2 lines
 *  at " · "); the clock and duration never drop and the clock never shows alone. */
object EtaChip95 {
    fun options(r: RoadRoute, p: Nav.Progress?, nowMs: Long): List<String> = ModeEta.forms(r, p, nowMs)
    fun pick(opts: List<String>, availPx: Float, width: (String) -> Float) = opts.firstOrNull { width(it) <= availPx } ?: opts.last()
    /** Options left after a rendered overflow dropped the first [skip]; the shortest is always kept. */
    fun from(opts: List<String>, skip: Int) = opts.drop(skip.coerceIn(0, opts.size - 1))
    /** A rendered option that overflowed its box drops it and every longer one; otherwise [skip] stays. */
    fun nextSkip(skip: Int, shownIdx: Int, overflow: Boolean, n: Int) = if (overflow && shownIdx >= 0 && shownIdx < n - 1) maxOf(skip, shownIdx + 1) else skip
}

/** C10 / E6: ONE plain road function for the turn card, its "then" line and the road pill. No NBSP glue, no ellipsis. */
object Road95 {
    fun plain(s: String?): String = NavChrome.short(s ?: "").replace(NavChrome.NBSP, ' ')
    /** E4: card outline = bannerTxt where the card is under 3:1 against the map, else chip border. */
    fun outlineIsInk(cardVsMap: Double) = cardVsMap < 3.0
    fun cr(a: Color, b: Color): Double { val x = a.luminance().toDouble(); val y = b.luminance().toDouble(); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    /** Map ground under the card: dark themes draw a near-black map, light themes a near-white one. */
    fun mapBg(card: Color) = if (card.luminance() < 0.2f) Color.Black else Color.White
    fun over(fg: Color, bg: Color, alpha: Float) = Color(fg.red * alpha + bg.red * (1 - alpha), fg.green * alpha + bg.green * (1 - alpha), fg.blue * alpha + bg.blue * (1 - alpha))
    /** "then" line: full ink when 0.85 alpha would fall under 4.5:1. */
    fun thenAlpha(at85: Double) = if (at85 < 4.5) 1f else 0.85f
}

/** v1 §3.5 / 6a: the PEEK row. */
/** vc141 (Chris, Ada day): "Trip details" used the theme accent (#7FD1C1 mint) on the see-through sheet over a light map, ~1.6:1.
 *  The link keeps the accent hue but is darkened/lightened until it reaches 4.5:1 against the sheet as drawn (panel at its Panels alpha over the map base). */
object NavLink141 {
    const val MIN = 4.5
    private fun ch(c: Long, s: Int) = ((c shr s) and 0xFF).toDouble()
    private fun rgb(r: Double, g: Double, b: Double) = 0xFF000000L or (r.toLong().coerceIn(0, 255) shl 16) or (g.toLong().coerceIn(0, 255) shl 8) or b.toLong().coerceIn(0, 255)
    fun over(panel: Long, alpha: Float, base: Long) = rgb(ch(panel, 16) * alpha + ch(base, 16) * (1 - alpha), ch(panel, 8) * alpha + ch(base, 8) * (1 - alpha), ch(panel, 0) * alpha + ch(base, 0) * (1 - alpha))
    fun mix(c: Long, t: Long, f: Double) = rgb(ch(c, 16) + (ch(t, 16) - ch(c, 16)) * f, ch(c, 8) + (ch(t, 8) - ch(c, 8)) * f, ch(c, 0) + (ch(t, 0) - ch(c, 0)) * f)
    fun color(accent: Long, panel: Long, alpha: Float, mapNight: Boolean): Long { val a = accent or 0xFF000000L
        val bg = over(panel or 0xFF000000L, alpha, if (mapNight) 0xFF000000L else 0xFFFFFFFFL)
        if (MyPins.contrast(a, bg) >= MIN) return a
        val t = if (MyPins.lum(bg) > 0.18) 0xFF000000L else 0xFFFFFFFFL
        for (i in 1..20) { val c = mix(a, t, i / 20.0); if (MyPins.contrast(c, bg) >= MIN) return c }
        return t }
}
/** vc142 (Saxon media dump #2): ETA text on the see-through sheet. Kept when >=4.5:1 against the sheet as drawn;
 *  on a light background it becomes #006B4F (Saxon's pick), on a dark one the NavLink141 lift. Colour only. */
object Eta142 {
    const val DEEP_GREEN = 0xFF006B4FL
    fun color(eta: Long, panel: Long, alpha: Float, mapNight: Boolean): Long { val a = eta or 0xFF000000L
        val bg = NavLink141.over(panel or 0xFF000000L, alpha, if (mapNight) 0xFF000000L else 0xFFFFFFFFL)
        if (MyPins.contrast(a, bg) >= NavLink141.MIN) return a
        if (MyPins.lum(bg) > 0.18 && MyPins.contrast(DEEP_GREEN, bg) >= NavLink141.MIN) return DEEP_GREEN
        return NavLink141.color(a, panel, alpha, mapNight) }
}
object NavPeek95 { const val DETAILS = "Trip details ▴"; fun title(label: String) = "To " + label.ifBlank { "destination" } }

/** F26: bottom tab labels, measured. maxLines 1, no ellipsis/Clip, no mid-word wrap. */
object TabFit95 {
    data class Plan(val tabs: List<Screen>, val padDp: Float, val textDp: Float, val fits: Boolean) { val more get() = tabs.size < 5
        /** text size in sp for the Text call (textDp is sp × fontScale) */
        fun sp(fontScale: Float) = textDp / fontScale }
    val FIVE = listOf(Screen.HOME, Screen.MAP, Screen.GROUP, Screen.ROUTE, Screen.SETTINGS)
    val FOUR = listOf(Screen.HOME, Screen.MAP, Screen.ROUTE, Screen.SETTINGS)   // step 4: Group moves to More
    const val PAD_DP = 4f; const val PAD_MIN_DP = 2f
    /** Render check: if a label still drew wider than its box, widen every measure by that ratio and re-plan. Only grows; capped. */
    const val CORR_MAX = 1.5f
    val corr = mutableStateOf(1f)
    fun corrected(c: Float, lineW: Float, boxW: Float) = if (boxW <= 0f || lineW <= boxW) c else minOf(CORR_MAX, c * (lineW / boxW) * 1.01f)
    /** [measure] = label width in dp at a text size given in dp (sp × fontScale). */
    fun plan(widthDp: Float, fontScale: Float, measure: (String, Float) -> Float): Plan {
        val base = Declutter.TAB_SP * fontScale; val floor = maxOf(0.9f * base, 14f * fontScale)
        var last: Plan? = null
        for (tabs in listOf(FIVE, FOUR)) { val cell = widthDp / (tabs.size + 1); val labels = tabs.map { Declutter.tabLabel(it) } + "Contacts"   // vc126c Saxon M-2: the 6th tab is Contacts
            if (labels.all { measure(it, base) <= cell - 2 * PAD_DP }) return Plan(tabs, PAD_DP, base, true)
            if (labels.all { measure(it, base) <= cell - 2 * PAD_MIN_DP }) return Plan(tabs, PAD_MIN_DP, base, true)
            val s = labels.minOf { base * (cell - 2 * PAD_MIN_DP) / measure(it, base) }
            if (s >= floor) return Plan(tabs, PAD_MIN_DP, s, true)
            last = Plan(tabs, PAD_MIN_DP, s, false) }
        return last!!   // even 4 tabs at the floor can't fit: one line, shrunk below the floor (reported, never clipped)
    }
}

/** F25: the MY PIN label is never dropped; it takes the nearest free side: above, end, start, below. */
object PinSide95 {
    data class R(val l: Float, val t: Float, val r: Float, val b: Float) { fun hits(o: R) = l < o.r && o.l < r && t < o.b && o.t < b
        fun area(o: R) = maxOf(0f, minOf(r, o.r) - maxOf(l, o.l)) * maxOf(0f, minOf(b, o.b) - maxOf(t, o.t)) }
    enum class Side { ABOVE, END, START, BELOW }
    const val ICON_DP = 40f; const val GAP_DP = 4f
    /** Label rect for [side], pin tip at (x, y) px; the 40dp icon stands on its tip. */
    fun rect(side: Side, x: Float, y: Float, w: Float, h: Float, dn: Float): R { val icon = ICON_DP * dn; val g = GAP_DP * dn; val half = icon * 0.36f
        return when (side) { Side.ABOVE -> R(x - w / 2, y - icon - g - h, x + w / 2, y - icon - g)
            Side.END -> R(x + half + g, y - icon * 0.64f - h / 2, x + half + g + w, y - icon * 0.64f + h / 2)
            Side.START -> R(x - half - g - w, y - icon * 0.64f - h / 2, x - half - g, y - icon * 0.64f + h / 2)
            Side.BELOW -> R(x - w / 2, y + g, x + w / 2, y + g + h) } }
    fun side(x: Float, y: Float, w: Float, h: Float, dn: Float, keepOuts: List<R>, viewW: Float, viewH: Float): Side {
        val view = R(0f, 0f, viewW, viewH)
        fun cost(s: Side): Float { val r = rect(s, x, y, w, h, dn); val off = (r.r - r.l) * (r.b - r.t) - r.area(view); return keepOuts.sumOf { it.area(r).toDouble() }.toFloat() + off }
        return Side.values().firstOrNull { cost(it) == 0f } ?: Side.values().minBy { cost(it) } }
    /** MapLibre text anchor "center" + textOffset in ems (1 em = text size). */
    fun offsetEm(side: Side, w: Float, h: Float, dn: Float, textPx: Float): Array<Float> { val r = rect(side, 0f, 0f, w, h, dn)
        return arrayOf((r.l + r.r) / 2 / textPx, (r.t + r.b) / 2 / textPx) }
}

/** Q8b / T22: hazard plates stay inside the viewport between the 16dp edge and the right stack; off-screen points hide. */
object PlateEdge {
    /** Horizontal shift (px) for a plate of half width [halfW] centered at [x] to sit within [lo]..[hi]. */
    fun shiftPx(x: Float, halfW: Float, lo: Float, hi: Float): Float = when { hi - lo < 2 * halfW -> (lo + hi) / 2 - x; x - halfW < lo -> lo - (x - halfW); x + halfW > hi -> hi - (x + halfW); else -> 0f }
    fun visible(x: Float, y: Float, w: Float, h: Float) = x in 0f..w && y in 0f..h
    /** MapLibre text anchor that keeps a plate (half width [halfW]) inside lo..hi: "right" hangs it left of its point, "left" right of it. */
    fun anchor(x: Float, halfW: Float, lo: Float, hi: Float) = when { x + halfW > hi -> "right"; x - halfW < lo -> "left"; else -> "center" }
}

/** 0.6.97 M1 (gate e6g-b1 N1): browse ◫ Layers in RightStack95 under ⌕. Hidden while MapControls draws nav:layers (portrait nav),
 *  and it yields first when the column can't fit ⌕ + ◫ + Tools (Tools › Layers stays the 2-tap path). */
object LayersBtn95 {
    const val SLOTS = 3
    fun show(navActive: Boolean, hasRoute: Boolean, landOn: Boolean, windowDp: Float, topDp: Float): Boolean =
        !(navActive && hasRoute && !landOn) && MapButtons.fit(windowDp - topDp - MapButtons.BOTTOM_RESERVE_DP) >= SLOTS
}

/** F4 / T18: every old app-bar item has a new home within 2 taps. */
object ToolsMenu {
    data class Item(val id: String, val label: String, val more: Boolean = false, val icon: TravelMode? = null)
    data class Reach(val old: String, val home: String, val taps: Int)
    fun items(alertPhase: Boolean, bugOut: Boolean, enc: Boolean, art: Boolean, semi: Boolean, view3d: Boolean, mode: String, modeT: TravelMode? = null): List<Item> = listOfNotNull(
        Item("view", if (view3d) "View: 3D (tap for 2D)" else "View: 2D (tap for 3D)"), Item("layers", "Layers"),
        Item("vehicle", "Vehicle: $mode ▾", icon = modeT), if (semi) Item("truck", "Truck profile") else null, Item("places", "Places"),
        // 0.6.97 (gate e6f §5 item 2, 6f §9): mesh, traffic, reset, bt, meshmap, legend withdrawn (homes: Settings › Mesh "Open", Layers, banner Stop drill /
        // More › Drill End drill, Settings › Map "Open map legend"). GAP, kept until their 6f §4 card homes land (held for 6f-a): data, version, enc, reports, docs, plans, art.
        Item("data", "Data ages", true), if (bugOut) Item("incident", "Incident", true) else null, Item("version", "BugOutToolKit v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.GIT_SHA}", true),
        if (enc) Item("enc", "Encyclopedia", true) else null, Item("reports", "Reports", true), Item("docs", "Documents", true), Item("plans", "My plans", true),
        if (art) Item("art", "Art (concept)", true) else null)
    /** 0.6.97: ids withdrawn from the flyout (no dispatch key may remain for them). */
    val WITHDRAWN = listOf("mesh", "traffic", "reset", "bt", "meshmap", "legend")
    /** 0.6.97: ids kept only because their new home is not built yet (reported as gaps). */
    val GAP_KEPT = listOf("data", "version", "enc", "reports", "docs", "plans", "art")
    val REACH = listOf(Reach("Version / build", "Tools › BugOutToolKit v…", 1), Reach("Reset (end drill)", "banner Stop drill; Tools › Drill › End drill", 1),
        Reach("Encyclopedia", "Tools", 2), Reach("Reports", "Tools", 2), Reach("Bluetooth pair & test", "Settings › Mesh › Open", 3),
        Reach("Radio mesh map (3D)", "Settings › Mesh › Open", 3), Reach("Legend", "Settings › Map › Open map legend", 3), Reach("Documents", "Tools", 2),
        Reach("My plans", "Tools", 2), Reach("Art (concept)", "Tools (debug)", 2), Reach("data chip", "Tools › Data ages", 2),
        Reach("Incident chip", "pinned notice row; Tools › Incident", 1), Reach("Traffic", "Tools › Layers", 2), Reach("Mesh devices", "Settings › Mesh › Open", 3),
        Reach("GPS 2m", "compass badge (stale)", 0), Reach("DRILL · 911…", "drill banner line 2", 0), Reach("DRILL chip", "drill banner (repeats it)", 0),
        Reach("DEBUG tag", "dev-only, inline in the drill banner / top chrome", 0))
}

// ───────────── composables ─────────────

/** E2-2 + F11: magnifier (search + Places), the Tools tab right under it, and the 210dp slide-in. */
@Composable fun RightStack95(open: Boolean, onOpen: (Boolean) -> Unit, items: List<ToolsMenu.Item>, onSearch: () -> Unit, onItem: (String) -> Unit, modifier: Modifier = Modifier, badge: TravelMode? = null, onLayers: (() -> Unit)? = null) =
    Row(modifier.zIndex(ToolsScrim121.z(open)).testTag("map:rightStack"), verticalAlignment = Alignment.Top) {   // vc121 #1: over the scrim while open
        AnimatedVisibility(open, Modifier.zIndex(1f), enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {   // vc120 H-1: the open panel draws above the stack
            val toolsScroll = rememberScrollState()   // 0.6.97 scroll cue (fade + peek + bar, only on overflow)
            Column(Modifier.width(210.dp).heightIn(max = ScrollCue.TOOLS_CAP_DP.dp).background(TC.panel, RoundedCornerShape(16.dp)).border(1.dp, TC.chipBorder, RoundedCornerShape(16.dp))
                .scrollCue(toolsScroll, TC.panel, TC.ink).verticalScroll(toolsScroll).padding(vertical = 4.dp).testTag("map:tools")) {
                items.forEach { it ->   // vc126c Saxon M-1: no "More" header in the Tools flyout
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = it.id != "version") { onOpen(false); onItem(it.id) }.padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics(mergeDescendants = true) {}.testTag("tools:" + it.id), verticalAlignment = Alignment.CenterVertically) {
                        it.icon?.let { m -> ModeIcon(m, 24f, tint = TC.ink); Spacer(Modifier.width(8.dp)) }   // 0.6.96 e4 T2: vector, not emoji
                        Text(it.label, color = TC.ink, fontSize = 16.sp) } } } }
        Spacer(Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
            Box(Modifier.size(48.dp).background(TC.chipBg, CircleShape).border(1.dp, TC.chipBorder, CircleShape).clickable(onClick = onSearch)
                .semantics { contentDescription = if (badge != null) ModeBadge.cd(badge) else "Search and Places" }.testTag("map:search"), contentAlignment = Alignment.Center) { Text("⌕", color = TC.chipFg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (badge != null) ModeBadge96(badge) }
            if (onLayers != null) Box(Modifier.size(48.dp).background(TC.chipBg, CircleShape).border(1.dp, TC.chipBorder, CircleShape).clickable { onOpen(false); onLayers() }
                .semantics { contentDescription = "Layers" }.testTag("map:layers"), contentAlignment = Alignment.Center) { Text("◫", color = TC.chipFg, fontSize = 22.sp) }   // 0.6.97 M1
            Box(Modifier.size(48.dp).clickable { onOpen(!open) }.semantics { contentDescription = "Map tools" }.testTag("map:toolsTab"), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.size(32.dp, 48.dp).background(TC.chipBg, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)).border(1.dp, TC.chipBorder, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)),
                    contentAlignment = Alignment.Center) { Text(if (open) "›" else "‹", color = TC.chipFg, fontSize = 22.sp, fontWeight = FontWeight.Bold) } }
            Spacer(Modifier.height((Alt120.GAP_BELOW_TAB_DP - 8f).dp))   // vc120 v1-b: Alt Routes 12dp under the ‹ tab (8 spacing + 4)
            AltRoutesBtn120(open, { onOpen(false) }) } }

/** Notice slot (one slot under the turn card): expanded rows or the collapsed chip (F1/F22). Incident is a pinned row (F4). */
@Composable fun NoticeSlot95(hazards: List<Hazard>, incident: String?, onIncident: () -> Unit, nowMs: Long, state: NoticeStack.State, modifier: Modifier = Modifier) {
    val items = hazards.map(NoticeStack::of).distinctBy { it.id }; var tick by remember { mutableIntStateOf(0) }
    val firstSeen = remember { HashMap<String, Long>() }; items.forEach { firstSeen.getOrPut(it.id) { nowMs } }
    LaunchedEffect(PipFeed.openAlert, PipFeed.inPip) { val id = PipFeed.openAlert ?: return@LaunchedEffect; if (PipFeed.inPip) return@LaunchedEffect
        state.collapsed.remove(id); PipFeed.openAlert = null; tick++ }   // 0.6.96 F43: leaving PiP opens the alert the mark stood for
    val open = items.filter { NoticeStack.expanded(state, it, nowMs) }
    LaunchedEffect(open.map { it.id }, nowMs / 1000) { val shown = open.minOfOrNull { firstSeen[it.id] ?: nowMs } ?: return@LaunchedEffect
        if (NoticeStack.autoFade(open, nowMs - shown)) { NoticeStack.collapse(state, open, nowMs); tick++ } }
    if (items.isEmpty() && incident == null) return
    key(tick) { Column(modifier.fillMaxWidth().padding(horizontal = 8.dp).testTag("nav:notices"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        incident?.let { Text(it, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
            .background(Color(0xFF2A2F38), RoundedCornerShape(12.dp)).clickable(onClick = onIncident).padding(horizontal = 12.dp, vertical = 6.dp).testTag("nav:incident")) }
        if (items.isEmpty()) return@Column
        val anyLethal = items.any { it.lethal }
        if (open.isNotEmpty()) { open.forEach { n -> Text((if (n.lethal) "⛔ " else "⚠ ") + n.name, color = if (n.lethal) Color.Black else TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).background(if (n.lethal) Color(NoticeStack.LETHAL_BG) else TC.panel, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp).testTag("notice:" + n.id)) }
            Text("Collapse ▴", color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
                .background(TC.panel, RoundedCornerShape(24.dp)).clickable { NoticeStack.collapse(state, items, nowMs); tick++ }.padding(horizontal = 14.dp).testTag("notice:collapse")) }
        else Text(NoticeStack.chip(items), color = if (anyLethal) Color.Black else TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).background(if (anyLethal) Color(NoticeStack.LETHAL_BG) else TC.panel, RoundedCornerShape(24.dp))
                .then(if (!anyLethal) Modifier.border(2.dp, Color(NoticeStack.WARN_AMBER), RoundedCornerShape(24.dp)) else Modifier)
                .clickable { items.forEach { state.collapsed.remove(it.id) }; tick++ }.semantics { contentDescription = NoticeStack.describe(items) }.padding(horizontal = 14.dp, vertical = 6.dp).testTag("notice:chip")) } }
}

/** E2-1 badge: 20dp amber glyph, 48dp hit; tap shows the pop-out text. */
@Composable fun GpsBadge95(kind: GpsBadge.Kind, asOf: String?, modifier: Modifier = Modifier) { if (kind == GpsBadge.Kind.NONE) return
    var pop by remember { mutableStateOf(false) }; val cd = GpsBadge.describe(kind, asOf)
    Column(modifier, horizontalAlignment = Alignment.Start) {
        if (pop) Text("No GPS · showing last known" + (asOf?.let { " (as of $it)" } ?: ""), color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(max = 220.dp).background(Color(NoticeStack.WARN_AMBER), RoundedCornerShape(12.dp)).clickable { pop = false }.padding(horizontal = 10.dp, vertical = 6.dp).testTag("gps:pop"))
        Box(Modifier.size(GpsBadge.HIT_DP.dp).clickable { pop = !pop }.semantics { contentDescription = cd }.testTag("gps:badge"), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(GpsBadge.SIZE_DP.dp).background(Color(NoticeStack.WARN_AMBER), RoundedCornerShape(4.dp))) { val u = size.width / 20f
                val pin = Path().apply { moveTo(10f * u, 18.5f * u); lineTo(5.2f * u, 11.5f * u); cubicTo(3.2f * u, 7f * u, 6f * u, 2f * u, 10f * u, 2f * u); cubicTo(14f * u, 2f * u, 16.8f * u, 7f * u, 14.8f * u, 11.5f * u); close() }
                drawPath(pin, Color.Black); drawCircle(Color(NoticeStack.WARN_AMBER), 2.2f * u, Offset(10f * u, 8f * u))
                drawLine(Color(NoticeStack.WARN_AMBER), Offset(2f * u, 2f * u - 2.4f * u), Offset(18f * u, 18f * u - 2.4f * u), 1.4f * u)
                drawLine(Color.Black, Offset(2.5f * u, 2.5f * u), Offset(17.5f * u, 17.5f * u), 2.4f * u) } } } }

/** v1 §3.4 one-line ETA chip (18sp bold, 48dp), measured fallback; tap opens HALF. */
@Composable fun EtaChip95(r: RoadRoute, p: Nav.Progress?, nowMs: Long, maxDp: Float, onTap: () -> Unit, hz: Long? = null, clr: Long? = null) {   // vc124: hz = hazmat-on red border (Toast124.border)
    val tm = rememberTextMeasurer(); val dn = LocalDensity.current; val st = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold)
    val ic = r.mode?.let { ModeEta.iconDp(18f, dn.fontScale) } ?: 0f   // T2: icon docks with the ETA, 1.125x the text (>= 18dp)
    val opts = EtaChip95.options(r, p, nowMs); var skip by remember { mutableIntStateOf(0) }   // render check: the measure can run short of the slot the parent really gives
    val shown = ModeEta.pick(EtaChip95.from(opts, skip), (maxDp - 24f - (if (ic > 0f) ic + ModeEta.GAP_DP else 0f)) * dn.density) { tm.measure(it, st, softWrap = false, maxLines = 1).size.width.toFloat() }
    DisposableEffect(Unit) { onDispose { TopHud131.etaBottomPx = 0 } }   // vc131 item 13
    Row(Modifier.onGloballyPositioned { TopHud131.etaBottomPx = it.boundsInRoot().bottom.toInt() }.heightIn(min = 48.dp).background(Panels135.bg(TC.chipBg), RoundedCornerShape(24.dp)).border(if (hz != null) 2.dp else 1.dp, hz?.let { Color(it) } ?: TC.chipBorder, RoundedCornerShape(24.dp)).clickable(onClick = onTap)
        .semantics(mergeDescendants = true) { contentDescription = ModeEta.cd(r, p, nowMs) + (if (hz != null) ", hazmat on" else "") + (if (clr != null) Toast124.ARROW_CD else "") }.padding(horizontal = 12.dp, vertical = 4.dp).testTag("nav:etaChip"), verticalAlignment = Alignment.CenterVertically) {
        r.mode?.let { ModeIcon(it, ic, tint = TC.chipFg); clr?.let { c -> HeightArrow124(c, ic) }; Spacer(Modifier.width(ModeEta.GAP_DP.dp)) }   // vc124: height-conflict arrow
        Text(shown, color = TC.chipFg, style = st, maxLines = 2, softWrap = false, onTextLayout = { l -> skip = EtaChip95.nextSkip(skip, opts.indexOf(shown), l.hasVisualOverflow, opts.size) }) } }

/** F26: measured tab plan for the current window width and font scale (TextMeasurer, same style as the tab label). */
@Composable fun rememberTabPlan95(): TabFit95.Plan {
    val tm = rememberTextMeasurer(); val d = LocalDensity.current
    val w = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()
    val st = androidx.compose.material3.LocalTextStyle.current   // the tab Text renders with LocalTextStyle (theme font), so measure with it too
    val c = TabFit95.corr.value
    return remember(w, d.fontScale, d.density, st, c) { TabFit95.plan(w, d.fontScale) { label, textDp ->
        c * tm.measure(label, st.copy(fontSize = (textDp / d.fontScale).sp, lineHeight = 20.sp), maxLines = 1, softWrap = false).size.width / d.density } }
}

/** 0.6.97 (gate e6f §5 item 2, 6f §3): the "Open" head on the Mesh sub-screen, 48dp chips. */
object MeshOpen {
    const val CHIP_DP = 48
    val CHIPS = listOf("mesh" to "Mesh devices", "meshmap" to "Radio mesh map (3D)", "bt" to "Bluetooth pair & test")
    fun open(id: String) = when (id) { "mesh" -> Wire86.open = "mesh"; "meshmap" -> MeshMap.open = true; "bt" -> BtPair.open = true; else -> Unit }
}
