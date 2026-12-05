package com.skiiwa.bugout

import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * vc113 item 5 (Da Vinci v1-e-c B5 + v1-e-d A1-MF1..6, Saxon gate A1/A2): the GPS status line beside / under the rose.
 * - Root px everywhere (A1-MF2): KeepOut rects, the trail and cluster rects, the tab slot, the badge and pill reserves and the line.
 * - The holder (A1-MF3) is read only by [RoseStatusLine]'s layout block, so a write re-runs only the line's layout (never App() or the rose).
 * - Map chrome keys only through MapAttr.KO_SCALE / MapAttr.KO_ATTRIB (A1-MF5); the attribution is never covered (A1-MF4).
 * - Age = [GpsAge.ms] through [chip], the same expression the vc111 chip uses (A1-MF6).
 * The rose, the speedometer and SpeedDial.kt's drawing are untouched; SpeedDial only reports its trailing box (read-only callback).
 */
object GpsLine {
    const val KEY = "gpsline"; const val TAG = "GpsLine"
    const val ANCHOR_GAP_DP = 2f; const val TRAIL_PAD_DP = 8f; const val HYST_DP = 4f; const val PROMOTE_MS = 1000L
    const val TEXT_SP = 16f; const val LINE_EM = 1.1f; const val PAD_V_DP = 1f; const val PAD_H_DP = 8f
    const val ICON_DP = 24f; const val ICON_GLYPH_DP = 20f; const val BAND_GAP_DP = 2f; const val RESERVE_DP = 48f
    /** v1-e-c §1.3: h = 16 × f × 1.1 + 2 × 1 dp (19.60dp at font 1.0, 24.88dp at 1.3). */
    fun heightDp(fontScale: Float) = TEXT_SP * fontScale * LINE_EM + 2 * PAD_V_DP

    // A1-MF3: the holder. structuralEqualityPolicy + the != check drop equal rects (sheet drags write every frame).
    private val trail = mutableStateOf<Rect?>(null, structuralEqualityPolicy())
    private val cluster = mutableStateOf<Rect?>(null, structuralEqualityPolicy())
    fun setTrail(r: Rect?) { if (trail.value != r) trail.value = r }
    fun setCluster(r: Rect?) { if (cluster.value != r) cluster.value = r }
    internal val trailRect get() = trail.value; internal val clusterRect get() = cluster.value
    /** A1-MF2: SpeedDial's read-only callback hands its trailing box coordinates; converted to root px here, on our side. */
    val onTrail: (LayoutCoordinates) -> Unit = { c -> setTrail(c.boundsInRoot().takeIf { it.width > 0f }) }
    @VisibleForTesting internal var forceOff = false   // debug hook from v1-e-c AT5.9-e (set only from the debug intent extra)
    /** AT5.16 debug-only measurement state ("amber" / "nofix"), set only from a debug intent extra; never read in release. */
    @VisibleForTesting internal var demo: String? = null
    fun debugHooks(state: String?, off: Boolean) { if (!BuildConfig.DEBUG) return; demo = state; forceOff = off }

    /** Exactly one of the line or the vc111 chip shows (v1-e-c §5.1 step 4): the chip reads this and yields while the line is up. */
    private val up = mutableStateOf(false); val lineUp: Boolean get() = up.value
    internal fun setUp(v: Boolean) { if (up.value != v) up.value = v }

    /** A1-MF6: the shared chip/line expression (GpsUi.kt:31 is the same expression). */
    fun chip(appFix: GpsFix?, now: Long): GpsAgeChip.Chip? {
        if (BuildConfig.DEBUG) demo?.let { d -> return if (d == "nofix") GpsAgeChip.Chip("⚠ No GPS · showing last known", GpsAgeChip.Tone.AMBER)
            else GpsAgeChip.Chip("⚠ GPS 6 min old", GpsAgeChip.Tone.AMBER) }
        return GpsAgeChip.of(GpsHub.ageMs(now).let { raw -> GpsAge.ms(appFix?.timeMs, raw, now) }.takeIf { !GpsHub.finding },
            now - GpsHub.startedAtMs, GpsHub.mode, appFix != null || GpsHub.fix != null)
    }
    /** v1-e-c §5: short form (amber only): drops "Saver · " and "· showing last known". Gray forms have none. */
    fun short(c: GpsAgeChip.Chip): String? = if (c.tone != GpsAgeChip.Tone.AMBER) null
        else if (c.text.startsWith("⚠ No GPS")) "⚠ No GPS" else c.text.replace("Saver · ", "").takeIf { it != c.text }
    /** v1-e-c §3: width templates (every digit -> 8), so the slot only changes with the unit band, never per tick. */
    fun template(t: String) = t.replace(Regex("[0-9]"), "8")
}

/** v1-e-c §3 / §5 + v1-e-d A1-MF4/MF5: slot ladders, fit test and hysteresis. Pure (root px), so it is unit tested. */
object LineSlot {
    enum class Form { FULL, SHORT, ICON }
    data class Slot(val id: String, val form: Form, val rect: Rect)
    /** Inputs, all root px. [obstacles] = KeepOut.rects (already padded). [wFull]/[wShort] = template widths incl. padding. */
    class Geo(val cluster: Rect, val speedKO: Rect, val trail: Rect?, val s: Float, val d3: Boolean, val portraitNav: Boolean, val density: Float,
              val wFull: Float, val wShort: Float?, val hLine: Float, val amber: Boolean, val obstacles: Map<String, Rect>,
              val badge: Rect?, val pill: Rect?, val rootW: Float, val rootH: Float, val minTop: Float, val mapShown: Boolean = true)
    private fun Geo.dp(v: Float) = v * density
    /** The over-limit tab slot, always reserved (v1-e-c §3). */
    fun tab(g: Geo): Rect = with(g) { val l = cluster.left + dp(s * (if (d3) Dial.TAB3D_X_DP else Dial.TAB2D_X_DP).toFloat())
        val b = cluster.bottom - dp(s * (if (d3) Dial.TAB3D_LIFT_DP else Dial.TAB2D_LIFT_DP))
        Rect(l, b - dp(s * Dial.TAB_H), l + dp(s * Dial.TAB_W), b) }
    fun tabGapDp(d3: Boolean) = if (d3) 27f else 9f
    /** v1-e-c §2: x0 = max(speedKO.right, trail.right + 8dp) + 2dp (root px). */
    fun x0(g: Geo): Float = with(g) { maxOf(speedKO.right, trail?.right?.plus(dp(GpsLine.TRAIL_PAD_DP)) ?: speedKO.right) + dp(GpsLine.ANCHOR_GAP_DP) }
    /** A1-MF5: a missing attribution key (MapAttr.KO_ATTRIB) while the map shows = the 48×48dp reserve at the attribution margin (never free space). */
    fun attribReserve(g: Geo): Rect? = with(g) { if (!mapShown || obstacles.containsKey(MapAttr.KO_ATTRIB)) null else {
        val l = dp(MapAttr.attrLeftDp()); val b = rootH - dp(MapAttr.bottomDp()); Rect(l - dp(GpsLine.RESERVE_DP), b - dp(GpsLine.RESERVE_DP), l + dp(GpsLine.RESERVE_DP), b) } }
    private fun hit(a: Rect, b: Rect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
    private fun tabOk(r: Rect, g: Geo): Boolean { val t = tab(g)
        if (r.right <= t.left || r.left >= t.right || r.bottom <= t.top) return true
        return r.top - t.bottom >= g.dp(tabGapDp(g.d3)) }
    /** Never-overlap list (A1-MF4): every obstacle except the line's own key; the scale bar key (MapAttr.KO_SCALE) only when [scaleOk] is false. Band slots test the
     *  unpadded rose ("speed" minus its 8dp pad): the band under the rose is the design spot, so the pad there is not an obstacle. */
    fun fits(r: Rect, g: Geo, margin: Float = 0f, band: Boolean = false, scaleOk: Boolean = false): Boolean = with(g) {
        val q = if (margin > 0f) r.inflate(margin) else r
        if (q.top < minTop || q.right > rootW - dp(MapLabelKit.EDGE_INSET_DP) || q.left < 0f || q.bottom > rootH) return false
        if (!tabOk(q, g)) return false
        val pad = dp(MapLabelKit.CHIP_PAD_DP)
        for ((k, o) in obstacles) { if (k == GpsLine.KEY || (scaleOk && k == MapAttr.KO_SCALE)) continue
            val ob = if (band && k == "speed") o.deflate(pad) else o
            if (hit(if (k == "speed") r else q, ob)) return false }   // x0 is defined from "speed" (+2dp), so the promote margin never applies to it
        listOfNotNull(badge?.inflate(pad), pill?.inflate(pad), trail?.inflate(dp(GpsLine.TRAIL_PAD_DP)), attribReserve(g)).forEach { if (hit(q, it)) return false }
        true }
    private fun bandOk(g: Geo, h: Float) = h + g.dp(GpsLine.BAND_GAP_DP) <= g.dp(D95.ATTR_ROW_DP.toFloat()) + 0.5f
    /** Ladder candidates in order (v1-e-c §5.1 / §5.3 + v1-e-d A1-MF4 P5). Ids are stable so jitter never changes the slot. */
    fun candidates(g: Geo): List<Slot> = with(g) { val out = ArrayList<Slot>(); val x = x0(g); val bot = cluster.bottom
        fun line(id: String, f: Form, l: Float, b: Float) { val w = when (f) { Form.FULL -> wFull; Form.SHORT -> wShort ?: return; Form.ICON -> dp(GpsLine.ICON_DP) }
            val h = if (f == Form.ICON) dp(GpsLine.ICON_DP) else hLine; out += Slot(id, f, Rect(l, b - h, l + w, b)) }
        if (!portraitNav) {
            val t = tab(g); val xb = maxOf(x, t.right + dp(GpsLine.TRAIL_PAD_DP + GpsLine.ANCHOR_GAP_DP))
            fun side(id: String, f: Form) { val w = if (f == Form.FULL) wFull else wShort ?: return
                val under = tabOk(Rect(x, bot - hLine, x + w, bot), g); line(if (under) id else id + "b", f, if (under) x else xb, bot) }
            side("1", Form.FULL); side("2", Form.SHORT)
            val above = bot - dp(s * ((if (d3) Dial.TAB3D_LIFT_DP else Dial.TAB2D_LIFT_DP) + Dial.TAB_H) + 4f)
            line("3", Form.FULL, x, above); line("3s", Form.SHORT, x, above)
            if (amber) { line("5a", Form.ICON, x, bot); line("5b", Form.ICON, xb, bot) }   // step 4 (the vc111 chip) sits between 3 and 5: see [choose]
        } else {
            val bandBot = bot + dp(GpsLine.BAND_GAP_DP) + hLine; val xr = speedKO.right + dp(GpsLine.ANCHOR_GAP_DP)
            if (bandOk(g, hLine)) { line("P1", Form.FULL, cluster.left, bandBot); line("P2", Form.SHORT, cluster.left, bandBot)
                line("P3", Form.FULL, xr, bandBot); line("P3s", Form.SHORT, xr, bandBot) }
            line("P4", Form.SHORT, x, bot)
            if (amber) { val ib = bot + dp(GpsLine.BAND_GAP_DP + GpsLine.ICON_DP)
                line("P5", Form.ICON, cluster.left, ib); line("P5r", Form.ICON, xr, ib); line("P5b", Form.ICON, x, bot) }
        }
        out }
    private fun isBand(id: String) = id.startsWith("P") && id != "P4" && id != "P5b"
    /** A1-MF4 step 5 / P5: the icon takes the step 4 lift upward from [from] to minTop (2dp steps), clear of the never list. */
    fun liftIcon(g: Geo, from: Rect): Slot? { var r = from; val step = g.dp(2f)
        while (r.top >= g.minTop) { if (fits(r, g, scaleOk = true)) return Slot("lift", Form.ICON, r); r = r.translate(0f, -step) }
        return null }
    /** Hysteresis state (v1-e-c §3): drop to a lower slot at once; promote only after PROMOTE_MS with HYST_DP margin. */
    class State { var cur: String? = null; var cand: String? = null; var since = 0L }
    /** Returns the line slot, or null = step 4 (the vc111 chip) in browse/landscape, or hidden (gray, nothing fits). */
    fun choose(g: Geo, st: State, now: Long): Slot? {
        val cs = candidates(g).filter { !(it.form == Form.ICON && !g.portraitNav) }   // browse/landscape: steps 1-3 here; 4 = chip; 5 = [iconAfterChip]
        fun ok(c: Slot, m: Float = 0f) = fits(c.rect, g, m, band = isBand(c.id))
        val first = cs.firstOrNull { ok(it) }
        val cur = cs.firstOrNull { it.id == st.cur }
        if (cur == null || !ok(cur)) { st.cur = first?.id; st.cand = null
            if (first == null && g.portraitNav && g.amber) return candidates(g).lastOrNull { it.form == Form.ICON }?.let { liftIcon(g, it.rect) }
            return first }
        val better = cs.takeWhile { it.id != st.cur }.firstOrNull { ok(it, g.dp(GpsLine.HYST_DP)) }
        if (better == null) { st.cand = null; return cur }
        if (st.cand != better.id) { st.cand = better.id; st.since = now; return cur }
        if (now - st.since >= GpsLine.PROMOTE_MS) { st.cur = better.id; st.cand = null; return better }
        return cur }
    /** v1-e-c step 5 in browse/landscape: when the chip (step 4) would still collide with the never list, the icon spots in order, then the lift. */
    fun iconAfterChip(g: Geo, chip: Rect?): Slot? { if (!g.amber) return null
        val ic = candidates(g).filter { it.form == Form.ICON }
        ic.firstOrNull { fits(it.rect, g) }?.let { return it }
        chip?.let { c -> Rect(c.left, c.bottom - g.dp(GpsLine.ICON_DP), c.left + g.dp(GpsLine.ICON_DP), c.bottom) }?.let { r -> if (fits(r, g, scaleOk = true)) return Slot("4i", Form.ICON, r); return liftIcon(g, r) }
        return ic.firstOrNull()?.let { liftIcon(g, it.rect) } }
}

/**
 * vc113 item 5: the status line. A full-size, zero-touch overlay that places one child at the chosen root-px slot. Takes no taps;
 * TalkBack reads the full text once on change (Polite). The keep-out "gpsline" is on the placed child (v1-e-c §4, AT5.21).
 */
@Composable
fun RoseStatusLine(appFix: GpsFix?, portraitNav: Boolean, d3: Boolean, badgeOn: Boolean, pillOn: Boolean, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    DisposableEffect(Unit) { onDispose { GpsLine.setUp(false); KeepOut.clear(GpsLine.KEY) } }
    val chip = if (GpsLine.forceOff) null else GpsLine.chip(appFix, now)
    if (chip == null) { SideEffect { GpsLine.setUp(false); KeepOut.clear(GpsLine.KEY) }; return }
    val dens = LocalDensity.current; val amber = chip.tone == GpsAgeChip.Tone.AMBER
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = GpsLine.TEXT_SP.sp, fontWeight = FontWeight.Bold, lineHeight = GpsLine.LINE_EM.em,
        platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)))
    val tm = rememberTextMeasurer(); val shortTxt = GpsLine.short(chip)
    val padPx = with(dens) { (2 * GpsLine.PAD_H_DP).dp.toPx() }
    val wFull = remember(GpsLine.template(chip.text), dens.fontScale) { tm.measure(GpsLine.template(chip.text), style, softWrap = false, maxLines = 1).size.width + padPx }
    val wShort = shortTxt?.let { t -> remember(GpsLine.template(t), dens.fontScale) { tm.measure(GpsLine.template(t), style, softWrap = false, maxLines = 1).size.width + padPx } }
    val hLine = GpsLine.heightDp(dens.fontScale) * dens.density
    val st = remember { LineSlot.State() }; var form by remember { mutableStateOf(LineSlot.Form.FULL) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val view = androidx.compose.ui.platform.LocalView.current; val trace = remember { arrayOfNulls<String>(1) }
    Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.layout { m, c ->
        val p = m.measure(Constraints())
        layout(c.maxWidth, c.maxHeight) {
            // Layout-phase reads only (A1-MF3): KeepOut, the holder, the clock.
            val ko = KeepOut.rects.toMap().mapValues { (_, r) -> Rect(r.left, r.top, r.right, r.bottom) }
            val spd = ko["speed"]; val pad = MapLabelKit.CHIP_PAD_DP * dens.density
            val slot = if (spd == null) null else {
                val raw = spd.deflate(pad); val s = (raw.width / (Dial.DIAM_DP * dens.density)).coerceIn(0.5f, 1.5f)
                val cl = GpsLine.clusterRect?.takeIf { portraitNav } ?: raw
                val clu = Rect(raw.left, cl.top, cl.right, raw.bottom)
                val badge = if (!badgeOn) null else { val bl = clu.left + GpsBadge.hitStartDp() * dens.density; val bb = clu.bottom - GpsBadge.hitBottomDp() * dens.density
                    Rect(bl, bb - GpsBadge.HIT_DP * dens.density, bl + GpsBadge.HIT_DP * dens.density, bb) }
                val pill = if (!pillOn || d3) null else Rect(clu.left, clu.bottom - 24f * s * dens.density, clu.left + Dial.DIAM_DP * s * dens.density, clu.bottom + D95.ATTR_ROW_DP * dens.density)
                val minTop = (ko["banner"] ?: ko["appbar"])?.bottom ?: 0f
                val g = LineSlot.Geo(clu, spd, GpsLine.trailRect, s, d3, portraitNav, dens.density, wFull, wShort, hLine, amber, ko, badge, pill,
                    origin.x + c.maxWidth, origin.y + c.maxHeight, minTop)
                if (BuildConfig.DEBUG && LineSlot.attribReserve(g) != null && trace[0] == null) BLog.i(GpsLine.TAG) { "warn attrib key missing: bottom-start reserve blocked" }
                LineSlot.choose(g, st, now).also { sl ->
                    if (BuildConfig.DEBUG) { val d = dens.density; fun f(r: Rect?) = r?.let { "%.1f,%.1f,%.1f,%.1f".format(it.left / d, it.top / d, it.right / d, it.bottom / d) } ?: "-"
                        val w = IntArray(2).also { view.getLocationInWindow(it) }
                        val line = "AT5.16 slot=${sl?.id ?: "chip"} form=${sl?.form} s=%.2f d3=$d3 pn=$portraitNav font=%.2f cluster=${f(clu)} speedRaw=${f(raw)} speedPad=${f(spd)} tab=${f(LineSlot.tab(g))} badge=${f(badge)} trail=${f(GpsLine.trailRect)} line=${f(sl?.rect)} lineH=%.2f rootInWin=${w[0]},${w[1]}"
                            .format(s, dens.fontScale, hLine / d)
                        if (trace[0] != line) { trace[0] = line; BLog.i(GpsLine.TAG) { line } } } } }
            GpsLine.setUp(slot != null)
            if (slot == null) KeepOut.clear(GpsLine.KEY) else { if (form != slot.form) form = slot.form
                p.place((slot.rect.left - origin.x).toInt(), (slot.rect.bottom - origin.y).toInt() - p.height) }
        } }) {
        val sem = Modifier.clearAndSetSemantics { contentDescription = chip.text; liveRegion = LiveRegionMode.Polite }
        if (form == LineSlot.Form.ICON) Box(sem.keepOut(GpsLine.KEY).size(GpsLine.ICON_DP.dp).background(Color.Black, CircleShape), contentAlignment = Alignment.Center) {
            Text("⚠", color = Color(NoticeStack.WARN_AMBER), fontSize = (GpsLine.ICON_GLYPH_DP / dens.fontScale).sp, fontWeight = FontWeight.Bold) }
        else Text(if (form == LineSlot.Form.SHORT) shortTxt ?: chip.text else chip.text, color = if (amber) Color.Black else Color.White, style = style, maxLines = 1, softWrap = false,
            modifier = sem.keepOut(GpsLine.KEY).background(if (amber) Color(NoticeStack.WARN_AMBER) else Color(0xE62A2F38), RoundedCornerShape(50)).padding(horizontal = GpsLine.PAD_H_DP.dp, vertical = GpsLine.PAD_V_DP.dp))
    }
}
