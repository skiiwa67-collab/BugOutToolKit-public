package com.skiiwa.bugout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.96 PiP (Saxon e4 F27d-g, e5 F31-F33/F38/F39, e5b F43/F44/F45, e5c F46). Pure planner and state here; the window
 *  plumbing stays in Pip.kt. Nothing here reads or writes the main map, the dial, the rose or the speed sign. */
object PipFlags {
    /** e5c: the 0.6.96 PiP visuals ship only with the Moto G T17/T25/F42/T14 shots; false = the 0.6.88 strip (0.6.97). */
    const val VISUALS_96 = true
    /** e4 F27g: the PiP map stays OFF until T25 passes on device. */
    const val MAP_DEFAULT = false
}

/** F33 (C10): whole words only; real signage short forms only; a word is never dropped. */
object PipRoad {
    val SHORT = linkedMapOf("Road" to "Rd", "Street" to "St", "Avenue" to "Ave", "Expressway" to "Expy")
    fun short(s: String) = SHORT.entries.fold(s.trim()) { a, (k, v) -> a.replace(Regex("\\b$k\\b"), v) }
    /** Whole-word wrap into at most [maxLines] lines no wider than [maxW]; null = it can't fit (the road then yields whole). */
    fun wrap(road: String, maxW: Float, maxLines: Int, w: (String) -> Float): List<String>? {
        val words = road.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }; if (words.isEmpty()) return null
        val out = ArrayList<String>(); var cur = ""
        for (x in words) { val t = if (cur.isEmpty()) x else "$cur $x"
            if (w(t) <= maxW) cur = t else { if (cur.isEmpty() || w(x) > maxW) return null; out += cur; cur = x } }
        out += cur; return out.takeIf { it.size <= maxLines } }
}

/** F27d: north-up below 2 mph or with no fix, heading-up at 2 mph and above; each switch waits 3 s of the new condition. */
class PipHeading(private val holdMs: Long = HOLD_MS) {
    companion object { const val MPH = 2.0; const val HOLD_MS = 3_000L }
    var headingUp = false; private set
    private var since: Long? = null
    fun want(mph: Double?, hasFix: Boolean) = hasFix && mph != null && mph >= MPH
    fun update(nowMs: Long, mph: Double?, hasFix: Boolean): Boolean { val w = want(mph, hasFix)
        if (w == headingUp) { since = null; return headingUp }
        val s = since ?: nowMs.also { since = it }
        if (nowMs - s >= holdMs) { headingUp = w; since = null }
        return headingUp }
}

/** F27e: the PiP camera is computed only from its own inputs; it never reads or writes the main map's camera, the 3D pref,
 *  the keep-out rects, the 2D/3D toggle or the speed dial. */
object PipCam {
    const val PITCH = 0.0; const val ZOOM = 15.0
    data class Cam(val lat: Double, val lng: Double, val zoom: Double, val bearing: Double, val tilt: Double = PITCH)
    fun of(at: LatLon?, course: Double?, headingUp: Boolean, zoom: Double = ZOOM): Cam? =
        at?.let { Cam(it.lat, it.lng, zoom, if (headingUp && course != null) ((course % 360) + 360) % 360 else 0.0) }
}

/** F27g second-map plumbing: lite style, pitch 0, 15 fps; any trigger drops to the text strip. The map itself is default-off. */
object PipMap {
    const val FPS = 15; const val PITCH = 0.0; const val STYLE_TIMEOUT_MS = 3_000L
    /** android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW */
    const val TRIM_RUNNING_LOW = 10
    var enabled by mutableStateOf(PipFlags.MAP_DEFAULT)
    @Volatile var lowRam = false
    @Volatile var trimLevel = 0
    @Volatile var loadFailed = false
    enum class Why { OFF, LOW_RAM, TRIM, LOAD_FAIL, STYLE_TIMEOUT }
    fun onTrim(level: Int) { if (level > trimLevel) trimLevel = level }
    /** null = draw the map; else why the text strip shows. */
    fun fallback(enabled: Boolean, lowRam: Boolean, trimLevel: Int, failed: Boolean, styleLoaded: Boolean, sinceStartMs: Long): Why? = when {
        !enabled -> Why.OFF; lowRam -> Why.LOW_RAM; trimLevel >= TRIM_RUNNING_LOW -> Why.TRIM; failed -> Why.LOAD_FAIL
        !styleLoaded && sinceStartMs >= STYLE_TIMEOUT_MS -> Why.STYLE_TIMEOUT; else -> null }
    fun fallbackNow(styleLoaded: Boolean, sinceStartMs: Long) = fallback(enabled, lowRam, trimLevel, loadFailed, styleLoaded, sinceStartMs)
}

/** F31 ladder + F38/F39 refill + F43/F44/F45, measured. Sizes in dp; [M] returns (width, height) dp with font scale applied. */
object PipPlan {
    const val INSET_DP = 4f; const val PAD_DP = 4f; const val GAP_DP = 6f; const val ROW_GAP_DP = 4f   // every gap <= 8dp
    const val MARK_DP = 28f; const val WARN_DP = 24f; const val BADGE_DP = 24f; const val CHIP_PAD_DP = 6f; const val TAG_PAD_DP = 4f
    const val ARROW_SP = 24f; const val DIST_SP = 24f; const val ROAD_SP = 18f; const val ETA_SP = 16f; const val CHIP_SP = 16f
    const val GROW_MAX = 1.25f
    const val BORDER_DP = 4f; const val LETHAL = 0xFFD55E00; const val AMBER = 0xFFE69F00; const val PILL = 0xFF1E212A
    const val DRILL = "DRILL"; const val TO_GO = "to go"; const val THEN = "then"
    data class In(val waiting: Boolean = false, val rerouting: Boolean = false, val arrived: Boolean = false, val arrow: String? = null, val dist: String? = null,
                  val road: String? = null, val clock: String? = null, val dur: String? = null, val thenArrow: String? = null, val thenRoad: String? = null,
                  val toGo: String? = null, val lethal: List<String> = emptyList(), val drill: Boolean = false, val others: Int = 0)
    enum class K { ARROW, DIST, STATUS, WAIT, ROAD, DRILL, MARK, COUNT, WARN, ETA, THEN, TOGO }
    data class Item(val k: K, val text: String, val w: Float, val h: Float, val end: Boolean = false)
    data class Out(val rows: List<List<Item>>, val scale: Float, val yields: List<String>, val refill: List<String>, val hDp: Float, val availH: Float,
                   val availW: Float, val fits: Boolean, val border: Long?, val cd: String?) {
        fun has(k: K) = rows.any { r -> r.any { it.k == k } }
        fun item(k: K) = rows.flatten().firstOrNull { it.k == k } }
    fun interface M { fun m(text: String, sp: Float, bold: Boolean): Pair<Float, Float> }

    /** F43b: red for lethal, amber while any Warning-level notice is on, none for Advisory / no notices. */
    fun border(v: In): Long? = if (v.lethal.isNotEmpty()) LETHAL else if (v.others > 0) AMBER else null
    /** F45: drill marker first, from the real drill state; a live alert reads "<name>, lethal". Never "demo/test/fake". */
    fun cd(v: In): String? = v.lethal.takeIf { it.isNotEmpty() }?.joinToString("; ") { n ->
        if (v.drill && n.startsWith(DrillHazards.PREFIX)) "Drill sample: " + n.removePrefix(DrillHazards.PREFIX).trim() + ", lethal" else "$n, lethal" }
    /** F44 + F46: the ETA is one unit; full, then without "ETA", then 2 lines at " · ". The clock never shows alone. */
    fun etaForms(clock: String, dur: String) = listOf("ETA ${ModeEta.tok(clock)} · ${ModeEta.tok(dur)}", "${ModeEta.tok(clock)} · ${ModeEta.tok(dur)}", ModeEta.wrap(clock, dur))

    private data class Cfg(val roadShort: Boolean = false, val eta: Int = 0, val road: Boolean = true, val count: Boolean = true,
                           val then: Boolean = false, val toGo: Boolean = false, val scale: Float = 1f)
    private fun lines(m: M, t: String, sp: Float, bold: Boolean): Pair<Float, Float> = t.split('\n').map { m.m(it, sp, bold) }.let { l -> l.maxOf { it.first } to l.sumOf { it.second.toDouble() }.toFloat() }
    private fun rowW(r: List<Item>) = r.sumOf { it.w.toDouble() }.toFloat() + GAP_DP * (r.size - 1).coerceAtLeast(0) + (if (r.any { it.end }) GAP_DP else 0f)

    private fun build(v: In, c: Cfg, W: Float, m: M): List<List<Item>> { val s = c.scale; val rows = ArrayList<MutableList<Item>>()
        fun txt(k: K, t: String, sp: Float, bold: Boolean, padH: Float = 0f, end: Boolean = false) = lines(m, t, sp * s, bold).let { Item(k, t, it.first + 2 * padH, it.second, end) }
        fun fits(r: List<Item>, x: Item) = rowW(r + x) <= W
        if (v.arrived) return listOf(listOf(txt(K.STATUS, PipModel.ARRIVED, DIST_SP, true)))
        val r1 = mutableListOf<Item>(); rows += r1
        v.arrow?.takeIf { !v.rerouting }?.let { r1 += txt(K.ARROW, it, ARROW_SP, false) }
        when { v.rerouting -> r1 += txt(K.STATUS, PipModel.REROUTE, DIST_SP, true); v.waiting -> r1 += Item(K.WAIT, PipModel.WAIT, BADGE_DP, BADGE_DP)
            else -> v.dist?.let { r1 += txt(K.DIST, it, DIST_SP, true) } }
        val roadT = v.road?.takeIf { c.road && !v.rerouting }?.let { if (c.roadShort) PipRoad.short(it) else it }
        var roadDone = roadT == null
        if (roadT != null) { val one = txt(K.ROAD, roadT, ROAD_SP, false); if (fits(r1, one)) { r1 += one; roadDone = true } }
        val drill = if (v.drill) txt(K.DRILL, DRILL, CHIP_SP, true, TAG_PAD_DP, end = true) else null
        var drillDone = drill == null
        if (drill != null && fits(r1, drill)) { r1 += drill; drillDone = true }
        if (!roadDone && roadT != null) PipRoad.wrap(roadT, W, 2) { m.m(it, ROAD_SP * s, false).first }?.let { l -> rows += mutableListOf(txt(K.ROAD, l.joinToString("\n"), ROAD_SP, false)) }
        val n = mutableListOf<Item>()
        if (v.lethal.isNotEmpty()) n += Item(K.MARK, "!", MARK_DP, MARK_DP)
        // "+N" counts non-lethal notices only (F22); when it yields, the F32 24dp warning icon stays.
        if (v.others > 0) n += if (!c.count) Item(K.WARN, "⚠", WARN_DP, WARN_DP)
            else if (v.lethal.isNotEmpty()) txt(K.COUNT, "+${v.others}", CHIP_SP, true, CHIP_PAD_DP) else txt(K.WARN, "⚠ ${v.others}", CHIP_SP, true, CHIP_PAD_DP)
        if (!drillDone && drill != null) n += drill
        val etaT = if (c.eta in 0..2 && v.clock != null && v.dur != null && !v.rerouting) etaForms(v.clock, v.dur)[c.eta] else null
        val togo = if (c.toGo && v.toGo != null) txt(K.TOGO, "${v.toGo} $TO_GO", ETA_SP, false) else null
        var togoDone = togo == null
        if (togo != null && n.isNotEmpty() && fits(n, togo)) { val i = n.indexOfFirst { it.end }.let { if (it < 0) n.size else it }; n.add(i, togo); togoDone = true }
        if (etaT != null) rows += mutableListOf(txt(K.ETA, etaT, ETA_SP, false))
        if (n.isNotEmpty()) rows += n
        if (c.then && v.thenArrow != null && v.thenRoad != null) rows += mutableListOf(txt(K.THEN, "$THEN ${v.thenArrow} ${PipRoad.short(v.thenRoad)}", ETA_SP, false))
        if (!togoDone && togo != null) rows += mutableListOf(togo)
        return rows.filter { it.isNotEmpty() } }

    private fun height(rows: List<List<Item>>) = rows.sumOf { r -> r.maxOf { it.h }.toDouble() }.toFloat() + ROW_GAP_DP * (rows.size - 1).coerceAtLeast(0)
    private fun ok(rows: List<List<Item>>, W: Float, H: Float) = height(rows) <= H && rows.all { rowW(it) <= W }
    private fun kinds(rows: List<List<Item>>) = rows.map { r -> r.map { it.k } }

    fun plan(v: In, wDp: Float, hDp: Float, m: M): Out { val inner = 2 * (INSET_DP + PAD_DP); val W = wDp - inner; val H = hDp - inner
        val y = ArrayList<String>(); val rf = ArrayList<String>()
        var c = Cfg()
        fun fit(x: Cfg) = ok(build(v, x, W, m), W, H)
        val hasEta = v.clock != null && v.dur != null && !v.rerouting && !v.arrived
        // F31 ladder: road short form -> (DRILL tag to row 1 end: placement) -> ETA unit (no prefix, 2 lines, yields whole) -> road -> map (off) -> +N.
        val ladder = listOf<Pair<String, (Cfg) -> Cfg>>("road short form" to { it.copy(roadShort = true) }, "ETA prefix" to { it.copy(eta = 1) },
            "ETA one line" to { it.copy(eta = 2) }, "ETA + duration" to { it.copy(eta = 3) }, "road" to { it.copy(road = false) }, "+N" to { it.copy(count = false) })
        for ((name, step) in ladder) { if (fit(c)) break
            val applies = when (name) { "road short form" -> v.road != null && PipRoad.short(v.road) != v.road.trim(); "road" -> v.road != null
                "+N" -> v.others > 0; else -> hasEta }
            if (applies) y += name; c = step(c) }
        // F38 refill, data before size: ETA + duration (its forms) -> then-turn -> distance to destination -> road -> +N.
        if (fit(c)) {
            if (hasEta && c.eta == 3) { val e = (0..2).firstOrNull { fit(c.copy(eta = it)) }; if (e != null) { c = c.copy(eta = e); rf += "ETA + duration" } else rf += "tried: ETA + duration" }
            if (v.thenArrow != null && v.thenRoad != null) { if (fit(c.copy(then = true))) { c = c.copy(then = true); rf += "then-turn" } else rf += "tried: then-turn" }
            if (v.toGo != null) { if (fit(c.copy(toGo = true))) { c = c.copy(toGo = true); rf += "distance to destination" } else rf += "tried: distance to destination" }
            if (v.road != null && !c.road) { val r = c.copy(road = true, roadShort = true); if (fit(r)) { c = r; rf += "road" } else rf += "tried: road" }
            if (v.others > 0 && !c.count) { if (fit(c.copy(count = true))) { c = c.copy(count = true); rf += "+N" } else rf += "tried: +N" }
            // F39: text grows (<= 1.25x) only after every refill item was measured; placement must not change.
            val base = kinds(build(v, c, W, m))
            listOf(1.25f, 1.2f, 1.15f, 1.1f, 1.05f).firstOrNull { s -> val b = build(v, c.copy(scale = s), W, m); ok(b, W, H) && kinds(b) == base }?.let { c = c.copy(scale = it) } }
        val rows = build(v, c, W, m)
        return Out(rows, c.scale, y, rf, height(rows), H, W, ok(rows, W, H), border(v), cd(v)) }
}

/** F43a: 28dp filled octagon #D55E00, 1dp black outer keyline, 1.5dp white ring, black "!" (drawn, not text). */
@Composable fun PipLethalMark(cd: String?, modifier: Modifier = Modifier) {
    Canvas(modifier.size(PipPlan.MARK_DP.dp).semantics { cd?.let { contentDescription = it } }.testTag("pip:mark")) { val u = size.width / 28f
        fun oct(r: Float): Path { val c = size.width / 2f; val k = r * 0.41421356f
            return Path().apply { moveTo(c - k, c - r); lineTo(c + k, c - r); lineTo(c + r, c - k); lineTo(c + r, c + k); lineTo(c + k, c + r); lineTo(c - k, c + r); lineTo(c - r, c + k); lineTo(c - r, c - k); close() } }
        drawPath(oct(14f * u), Color.Black); drawPath(oct(13f * u), Color.White); drawPath(oct(11.5f * u), Color(PipPlan.LETHAL))
        drawPath(Path().apply { moveTo(12.4f * u, 6.5f * u); lineTo(15.6f * u, 6.5f * u); lineTo(15f * u, 17f * u); lineTo(13f * u, 17f * u); close() }, Color.Black)
        drawCircle(Color.Black, 1.8f * u, Offset(14f * u, 20.6f * u)) }
}

/** F32: the 24dp warning icon (no number) that stays when the count yields. */
@Composable fun PipWarnIcon(sizeDp: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.size(sizeDp.dp).semantics { contentDescription = "Warning active" }.testTag("pip:warn")) { val u = size.width / 24f
        drawPath(Path().apply { moveTo(12f * u, 2f * u); lineTo(23f * u, 21.5f * u); lineTo(1f * u, 21.5f * u); close() }, Color(PipPlan.AMBER))
        drawPath(Path().apply { moveTo(12f * u, 2f * u); lineTo(23f * u, 21.5f * u); lineTo(1f * u, 21.5f * u); close() }, Color.Black, style = Stroke(1f * u))
        drawRect(Color.Black, Offset(11f * u, 8f * u), androidx.compose.ui.geometry.Size(2f * u, 7.5f * u)); drawCircle(Color.Black, 1.3f * u, Offset(12f * u, 18.2f * u)) }
}

/** GPS waiting badge: the same pin-with-slash glyph as the F24 badge (copied, the badge itself is untouched). */
@Composable fun PipWaitBadge(modifier: Modifier = Modifier) {
    Canvas(modifier.size(PipPlan.BADGE_DP.dp).background(Color(PipPlan.AMBER), RoundedCornerShape(4.dp)).semantics { contentDescription = PipModel.WAIT }.testTag("pip:wait")) { val u = size.width / 20f
        val pin = Path().apply { moveTo(10f * u, 18.5f * u); lineTo(5.2f * u, 11.5f * u); cubicTo(3.2f * u, 7f * u, 6f * u, 2f * u, 10f * u, 2f * u); cubicTo(14f * u, 2f * u, 16.8f * u, 7f * u, 14.8f * u, 11.5f * u); close() }
        drawPath(pin, Color.Black); drawCircle(Color(PipPlan.AMBER), 2.2f * u, Offset(10f * u, 8f * u))
        drawLine(Color(PipPlan.AMBER), Offset(2f * u, 2f * u - 2.4f * u), Offset(18f * u, 18f * u - 2.4f * u), 1.4f * u)
        drawLine(Color.Black, Offset(2.5f * u, 2.5f * u), Offset(17.5f * u, 17.5f * u), 2.4f * u) }
}

/** The 0.6.96 PiP text strip: measured plan, 4dp threat border, 4dp inset, nothing drawn past the inset. */
@Composable fun PipStrip96(v: PipPlan.In, night: Boolean) {
    val bg = if (night) Color(PipModel.NIGHT_BG) else TC.banner; val fg = if (night) Color(0xFFD9B98C) else TC.bannerTxt
    val tm = rememberTextMeasurer(); val d = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().background(bg).testTag("pip:content")) {
        val w = maxWidth.value; val h = maxHeight.value
        val plan = remember(v, w, h, d.fontScale, d.density) { PipPlan.plan(v, w, h) { t, sp, b ->
            val r = tm.measure(t, TextStyle(fontSize = sp.sp, fontWeight = if (b) FontWeight.Bold else FontWeight.Normal), softWrap = false)
            (r.size.width / d.density) to (r.size.height / d.density) } }
        LaunchedEffect(plan.yields, plan.refill, plan.scale, plan.fits) { BLog.i("BugOutPip") { "plan ${w.toInt()}x${h.toInt()} fs=${d.fontScale} fits=${plan.fits} h=${plan.hDp}/${plan.availH} scale=${plan.scale} yields=${plan.yields} refill=${plan.refill}" } }
        val b = plan.border
        Box(Modifier.fillMaxSize().then(if (b != null) Modifier.border(PipPlan.BORDER_DP.dp, Color(b)).testTag("pip:border") else Modifier)
            .padding(PipPlan.INSET_DP.dp).clipToBounds().padding(PipPlan.PAD_DP.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(PipPlan.ROW_GAP_DP.dp)) { plan.rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PipPlan.GAP_DP.dp)) { row.forEach { it2 ->
                    if (it2.end) Spacer(Modifier.weight(1f))
                    val s = plan.scale
                    when (it2.k) {
                        PipPlan.K.ARROW -> Text(it2.text, color = fg, fontSize = (PipPlan.ARROW_SP * s).sp, softWrap = false, maxLines = 1)
                        PipPlan.K.DIST, PipPlan.K.STATUS -> Text(it2.text, color = fg, fontSize = (PipPlan.DIST_SP * s).sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1, modifier = Modifier.testTag("pip:dist"))
                        PipPlan.K.WAIT -> PipWaitBadge()
                        PipPlan.K.ROAD -> Text(it2.text, color = fg, fontSize = (PipPlan.ROAD_SP * s).sp, softWrap = false, maxLines = 2, modifier = Modifier.testTag("pip:road"))
                        PipPlan.K.DRILL -> Text(it2.text, color = Color.Black, fontSize = (PipPlan.CHIP_SP * s).sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1,
                            modifier = Modifier.background(Color(PipPlan.AMBER), RoundedCornerShape(4.dp)).padding(horizontal = PipPlan.TAG_PAD_DP.dp).testTag("pip:drill"))
                        PipPlan.K.MARK -> PipLethalMark(plan.cd)
                        PipPlan.K.COUNT -> Text(it2.text, color = Color.White, fontSize = (PipPlan.CHIP_SP * s).sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1,
                            modifier = Modifier.background(Color(PipPlan.PILL), RoundedCornerShape(12.dp)).padding(horizontal = PipPlan.CHIP_PAD_DP.dp).testTag("pip:count"))
                        PipPlan.K.WARN -> if (it2.text == "⚠") PipWarnIcon(PipPlan.WARN_DP) else Text(it2.text, color = Color.Black, fontSize = (PipPlan.CHIP_SP * s).sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1,
                            modifier = Modifier.background(Color(PipPlan.AMBER), RoundedCornerShape(12.dp)).padding(horizontal = PipPlan.CHIP_PAD_DP.dp).testTag("pip:warnChip"))
                        PipPlan.K.ETA -> Text(it2.text, color = fg, fontSize = (PipPlan.ETA_SP * s).sp, softWrap = false, maxLines = 2, modifier = Modifier.testTag("pip:eta"))
                        PipPlan.K.THEN, PipPlan.K.TOGO -> Text(it2.text, color = fg, fontSize = (PipPlan.ETA_SP * s).sp, softWrap = false, maxLines = 1, modifier = Modifier.testTag("pip:" + it2.k.name.lowercase()))
                    } } } } } }
        PipHooks.Badge(Modifier.align(Alignment.BottomCenter)) } }
