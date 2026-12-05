package com.skiiwa.bugout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * vc119 map control rail + sheet-anchored ETA card (davinci-map-rail-eta-vc119-v1 3e3a86ee, saxon-gate-map-rail-eta-vc119-v1 3a9beac1).
 * Chris 7:48: the right-edge +, − and Layers were crushed to ~12px slivers under the ETA card (they shared the docked speed row with the
 * cluster and the ETA chip, so the Row gave them what was left). Now the rail is its own overlay at the right edge, sized from the screen
 * ("keep it dynamic so size, shape and rez of screen still matter"), and the ETA card sits on the sheet's top border.
 * Pure layout math here (unit-tested); the two composables below are the only UI. Nothing new in App() (V-3).
 */
object MapRail119 {
    const val FRAC = 0.12f; const val MIN_DP = 44f; const val MAX_DP = 56f; const val TOUCH_MIN_DP = 48f
    const val GAP_DP = 12f; const val EDGE_DP = 8f; const val GLYPH_DP = 24f; const val STROKE_DP = 2.5f; const val OUTLINE_DP = 1.5f
    const val PILL_RADIUS_DP = 12f; const val DIVIDER_ALPHA = 0.24f; const val BAND_MARGIN_DP = 12f
    const val ETA_GAP_DP = 8f; const val ETA_HIDE_FRAC = 0.6f; const val ETA_FADE_MS = 150; const val ETA_ROSE_GAP_DP = 12f; const val ETA_MIN_DP = 120f
    const val GLYPH_MIN_CR = 4.5
    const val KEY = "rail119"; const val ETA_KEY = "eta119"
    /**
     * Room for the vc120 always-visible Alt Routes button (Chris 7:52, davinci-alt-routes-vc120): [plan] takes [extraSlots]
     * (one touch target + 12dp each) so the band check already counts it once it ships. vc119 passes 0 and draws nothing new.
     */
    const val VC119_EXTRA_SLOTS = 0
    const val LABEL_LAYERS = "Layers"; const val LABEL_IN = "Zoom in"; const val LABEL_OUT = "Zoom out"

    /** B1: visible size S = clamp(0.12 x min(screen w, h), 44, 56) dp. */
    fun sizeDp(wDp: Float, hDp: Float): Float = (FRAC * minOf(wDp, hDp)).coerceIn(MIN_DP, MAX_DP)
    fun touchDp(s: Float): Float = maxOf(TOUCH_MIN_DP, s)
    /** Vertical gap between the Layers touch box and the pill touch box, so the visible gap is exactly 12dp. */
    fun touchGapDp(s: Float): Float = GAP_DP - (touchDp(s) - s)
    /** Touch extent of the stack: Layers, gap, the 2-button pill, plus [extraSlots] future buttons. */
    fun stackDp(s: Float, zoom: Boolean, extraSlots: Int = 0): Float { val t = touchDp(s)
        return (if (zoom) t + touchGapDp(s) + 2 * t else t) + extraSlots * (t + touchGapDp(s)) }

    enum class Step { FULL, SHRUNK, NO_ZOOM, BY_ETA }
    data class Plan(val step: Step, val sDp: Float, val topDp: Float, val heightDp: Float) {
        val zoom get() = step == Step.FULL || step == Step.SHRUNK
        val touchDp get() = touchDp(sDp) }
    /** B1 placement + ladder. Band = [bandTopDp, bandBottomDp] already includes the 12dp margins. */
    fun plan(wDp: Float, hDp: Float, bandTopDp: Float, bandBottomDp: Float, extraSlots: Int = VC119_EXTRA_SLOTS): Plan {
        val s0 = sizeDp(wDp, hDp); val band = bandBottomDp - bandTopDp
        fun at(step: Step, s: Float, zoom: Boolean) = stackDp(s, zoom, extraSlots).let { h -> Plan(step, s, bandTopDp + (band - h) / 2f, h) }
        if (stackDp(s0, true, extraSlots) <= band) return at(Step.FULL, s0, true)
        // 1. shrink S toward 44 (largest S that fits)
        var s = s0; while (s > MIN_DP && stackDp(s, true, extraSlots) > band) s = maxOf(MIN_DP, s - 0.5f)
        if (stackDp(s, true, extraSlots) <= band) return at(Step.SHRUNK, s, true)
        // 2. drop + and − (pinch and the TalkBack actions on Layers still zoom)
        if (stackDp(s0, false, extraSlots) <= band) return at(Step.NO_ZOOM, s0, false)
        if (stackDp(MIN_DP, false, extraSlots) <= band) return at(Step.NO_ZOOM, MIN_DP, false)
        // 3. Layers just left of the ETA card, same row (never hidden)
        return Plan(Step.BY_ETA, MIN_DP, Float.NaN, touchDp(MIN_DP)) }
    /** Band from measured chrome: below the top chrome (search / ‹ tab) + 12, above the ETA card (or the sheet) − 12. */
    fun band(topChromeBottomDp: Float, etaTopDp: Float?, sheetTopDp: Float): Pair<Float, Float> =
        (topChromeBottomDp + BAND_MARGIN_DP) to ((etaTopDp ?: sheetTopDp) - BAND_MARGIN_DP)
    /** Visible chip right edge at 8dp from the safe edge: the touch box sticks out (touch − S)/2 past it. */
    fun touchEndPadDp(s: Float): Float = EDGE_DP - (touchDp(s) - s) / 2f
    /** Rail left edge (visible) for a screen width and end inset. */
    fun railLeftDp(wDp: Float, s: Float, endInsetDp: Float = 0f): Float = wDp - endInsetDp - EDGE_DP - s

    // ---- B2 ETA ----
    /** The card's bottom sits 8dp above the sheet's top edge. */
    fun etaBottomDp(sheetTopDp: Float): Float = sheetTopDp - ETA_GAP_DP
    /** Hidden when the sheet is above 60% of the screen (Trip details already shows the ETA). */
    fun etaShown(sheetHeightDp: Float, screenHDp: Float): Boolean = sheetHeightDp <= ETA_HIDE_FRAC * screenHDp
    /** Max width = screen − (rose box right + 12) − 8. */
    fun etaMaxDp(screenWDp: Float, roseRightDp: Float): Float = screenWDp - (roseRightDp + ETA_ROSE_GAP_DP) - ETA_GAP_DP
    /** In the docked row the card is measured after the cluster, so the space left of it already excludes the rose box (it can never overlap it):
     *  max width = space left − 12 (gap to the rose) − 4 (the row's end pad is 4, the card's edge is 8). Same as [etaMaxDp]. */
    fun etaMaxInRowDp(availDp: Float): Float = availDp - ETA_ROSE_GAP_DP - (ETA_GAP_DP - ROW_END_PAD_DP)
    const val ROW_END_PAD_DP = 4f
    fun intersects(a: FloatArray, b: FloatArray) = a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]

    // ---- colours (B1 table; other skins = layersSkin surf / text, contrast asserted) ----
    data class Ink(val fill: Long, val glyph: Long)
    val LIGHT = Ink(0xFFFFFFFF, 0xFF1A1A1A); val DARK = Ink(0xFF1A1F27, 0xFFE8ECF1); val NIGHT = Ink(0xFF0D0904, 0xFFD9B98C)
    val DARK_IDS = setOf("stock_dark", "saxon")
    fun ink(id: String?, k: LayersSheet.Skin): Ink = when {
        k.surf == LIGHT.fill && k.text == LIGHT.glyph -> LIGHT
        k.surf == NIGHT.fill -> NIGHT
        id in DARK_IDS -> DARK
        else -> Ink(k.surf, k.text) }
    fun ink(t: AppTheme): Ink = ink(t.id, SheetClose119.skinOf(t))
    fun inkOk(i: Ink): Boolean = SheetClose119.cr(i.glyph, i.fill) >= GLYPH_MIN_CR
}

/** The live sheet height (dp) for the ETA hide rule; read in derivedStateOf so a drag only recomposes at the 60% crossing. */
val LocalSheetH119 = compositionLocalOf<() -> Float> { { 0f } }

private fun DrawScope.layersGlyph(c: Color, w: Float) { val s = size.minDimension; val cx = size.width / 2; val cy = size.height / 2
    fun dia(dy: Float) { val p = androidx.compose.ui.graphics.Path().apply { moveTo(cx, cy - s * 0.30f + dy); lineTo(cx + s * 0.42f, cy + dy); lineTo(cx, cy + s * 0.30f + dy); lineTo(cx - s * 0.42f, cy + dy); close() }
        drawPath(p, c, style = androidx.compose.ui.graphics.drawscope.Stroke(w, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
    dia(-s * 0.12f); dia(s * 0.12f) }
private fun DrawScope.plusMinus(c: Color, w: Float, plus: Boolean) { val s = size.minDimension * 0.36f; val cx = size.width / 2; val cy = size.height / 2
    drawLine(c, Offset(cx - s, cy), Offset(cx + s, cy), w, StrokeCap.Round); if (plus) drawLine(c, Offset(cx, cy - s), Offset(cx, cy + s), w, StrokeCap.Round) }

/** B1 overlay. Lives in the map Box (BlockIn); reads measured rects (KeepOut / GpsLine), never the App() state. */
@Composable fun NavRail119(onZoomIn: () -> Unit, onZoomOut: () -> Unit, onLayers: () -> Unit) {
    val d = LocalDensity.current; val dn = d.density; val cfg = LocalConfiguration.current; val dir = LocalLayoutDirection.current
    val wDp = cfg.screenWidthDp.toFloat(); val hDp = cfg.screenHeightDp.toFloat(); val pad = MapLabelKit.CHIP_PAD_DP
    val endInsetDp = WindowInsets.safeDrawing.union(WindowInsets.mandatorySystemGestures).getRight(d, dir) / dn
    var origin by remember { mutableStateOf(Offset.Zero) }
    val top = KeepOut.rects[D95.RIGHT_STACK_KEY]?.let { it.bottom / dn - pad } ?: return
    val sheet = KeepOut.rects["sheet"]?.let { it.top / dn + pad } ?: return
    val eta = KeepOut.rects[MapRail119.ETA_KEY]
    val (b0, b1) = MapRail119.band(top - origin.y / dn, eta?.let { it.top / dn + pad - origin.y / dn }, sheet - origin.y / dn)
    val plan = MapRail119.plan(wDp, hDp, b0, b1); val s = plan.sDp; val t = plan.touchDp
    val k = MapRail119.ink(Themes.current?.id, layersSkin()); val fill = Color(k.fill); val ink = Color(k.glyph)
    val xDp = if (plan.step == MapRail119.Step.BY_ETA && eta != null) eta.left / dn + pad - origin.x / dn - MapRail119.EDGE_DP - t
        else wDp - endInsetDp - origin.x / dn - MapRail119.touchEndPadDp(s) - t
    val yDp = if (plan.step == MapRail119.Step.BY_ETA && eta != null) (eta.top + eta.bottom) / 2 / dn - origin.y / dn - t / 2 else plan.topDp
    val stroke = with(d) { MapRail119.STROKE_DP.dp.toPx() }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot().topLeft }) {
        Column(Modifier.offset { IntOffset((xDp * dn).toInt(), (yDp * dn).toInt()) }.keepOut(MapRail119.KEY).testTag("nav:rail:" + plan.step.name)) {
            Box(Modifier.size(t.dp).clickable(onClick = onLayers).semantics {
                    contentDescription = MapRail119.LABEL_LAYERS; role = Role.Button
                    if (!plan.zoom) customActions = listOf(CustomAccessibilityAction(MapRail119.LABEL_IN) { onZoomIn(); true }, CustomAccessibilityAction(MapRail119.LABEL_OUT) { onZoomOut(); true })   // V-2
                }.testTag("nav:layers"), contentAlignment = Alignment.Center) {
                Box(Modifier.size(s.dp).background(fill, CircleShape).border(MapRail119.OUTLINE_DP.dp, ink, CircleShape), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(MapRail119.GLYPH_DP.dp)) { layersGlyph(ink, stroke) } } }
            if (plan.zoom) { Spacer(Modifier.height(MapRail119.touchGapDp(s).dp))
                Box(Modifier.width(t.dp).height((2 * t).dp), contentAlignment = Alignment.Center) {
                    val sh = RoundedCornerShape(MapRail119.PILL_RADIUS_DP.dp)
                    Box(Modifier.size(s.dp, (2 * s).dp).background(fill, sh).border(MapRail119.OUTLINE_DP.dp, ink, sh)) {
                        Box(Modifier.align(Alignment.Center).size(s.dp, 1.dp).background(ink.copy(alpha = MapRail119.DIVIDER_ALPHA))) }
                    Column { listOf(true, false).forEach { plus -> Box(Modifier.size(t.dp).clickable(onClick = if (plus) onZoomIn else onZoomOut)
                        .semantics { contentDescription = if (plus) MapRail119.LABEL_IN else MapRail119.LABEL_OUT; role = Role.Button }.testTag(if (plus) "nav:zin" else "nav:zout"),
                        contentAlignment = Alignment.Center) { Canvas(Modifier.size(MapRail119.GLYPH_DP.dp)) { plusMinus(ink, stroke, plus) } } } } } } } }
}

/** B2: the ETA card on the sheet's top border (right edge 8dp from the screen edge), riding the docked row, so drag / fling / expand
 *  move it in the same layout pass with no animation of its own. Fades (150ms) above 60% of the screen. */
@Composable fun EtaDock119(r: RoadRoute, p: Nav.Progress?, nowMs: Long, screenHDp: Float, rowBottomPadDp: Float, hz: Long? = null, clr: Long? = null, onTap: () -> Unit) {
    val dn = LocalDensity.current.density; val wDp = LocalConfiguration.current.screenWidthDp.toFloat(); val sheetH = LocalSheetH119.current
    val shown by remember(screenHDp) { derivedStateOf { MapRail119.etaShown(sheetH(), screenHDp) } }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(MapRail119.ETA_FADE_MS), label = "eta119")
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.offset(y = (rowBottomPadDp - MapRail119.ETA_GAP_DP).dp).padding(start = MapRail119.ETA_ROSE_GAP_DP.dp,
            end = (MapRail119.ETA_GAP_DP - MapRail119.ROW_END_PAD_DP).dp).graphicsLayer { alpha = a }.then(if (a > 0f) Modifier.keepOut(MapRail119.ETA_KEY) else Modifier)) {
        val maxDp = MapRail119.etaMaxInRowDp(maxWidth.value + MapRail119.ETA_ROSE_GAP_DP + MapRail119.ETA_GAP_DP - MapRail119.ROW_END_PAD_DP)
        if (a > 0f) EtaChip95(r, p, nowMs, maxDp, onTap, hz, clr) }
}

/** NavSheet hands the live sheet height to [EtaDock119] (a lambda, so reading it never recomposes the sheet). */
@Composable fun ProvideSheetH119(h: () -> Float, content: @Composable () -> Unit) = CompositionLocalProvider(LocalSheetH119 provides h, content = content)

/** vc119 B3: route colour family for the active theme (Light / Dark / Night Ops), from the same skin rule as the Layers sheet. */
object Fam119 { enum class F { LIGHT, DARK, NIGHT }
    fun of(t: AppTheme?): F = when { t == null -> F.DARK; ThemeMap.nightOps(t) -> F.NIGHT
        SheetClose119.skinOf(t).surf == MapRail119.LIGHT.fill -> F.LIGHT; else -> F.DARK }
    fun current(): F = of(Themes.current)
    /** The active-route core each family is judged against (AT B.4). */
    fun core(f: F): String = when (f) { F.LIGHT -> "#0D1B6B"; F.DARK -> "#FFF6C4"; F.NIGHT -> "#B5762A" } }

/** vc119 R-b + Saxon V-1: the MY PIN idle line is a SOLID 3dp core with a 1dp casing, always thinner than the nav core (4dp minimum),
 *  never #1A1A1A, never BUGOUT_RED. Light #8E3A6E on #FFFFFF, Dark #CC79A7 on #0E1116, Night Ops NIGHT_TAN on the Night fill. */
object Idle119 {
    const val CORE_DP = 3f; const val CASING_DP = 1f; const val DASH = "IDLE"
    fun color(f: Fam119.F): String = when (f) { Fam119.F.LIGHT -> "#8E3A6E"; Fam119.F.DARK -> "#CC79A7"; Fam119.F.NIGHT -> "#D9B98C" }
    fun casing(f: Fam119.F): String = when (f) { Fam119.F.LIGHT -> "#FFFFFF"; Fam119.F.DARK -> "#0E1116"; Fam119.F.NIGHT -> "#0D0904" }
    fun widthDp(): Float = CORE_DP + 2 * CASING_DP
    /** Line features of the idle line get their own core + casing layers (dash IDLE, so no BUGOUT core / Outline casing draws them). */
    fun mark(f: org.maplibre.geojson.Feature, fam: Fam119.F): org.maplibre.geojson.Feature { val p = f.properties() ?: return f; if (!p.has("rid")) return f
        p.remove("casing"); p.remove("rim"); p.remove("bright"); f.addStringProperty("color", color(fam)); f.addStringProperty("idlecase", casing(fam))
        f.addStringProperty("dash", DASH); f.addBooleanProperty("idle", true); return f } }

/** vc119 R-a: alternates. Light #5A6270, Dark #9AA4B2, dashed [2, 1.5] line-width units, alpha 1, 1dp casing (#FFFFFF / #0E1116),
 *  no ring or rim. Night Ops is the vc118 look, unchanged (AltLook). */
object AltLook119 {
    const val DASH_KEY = "B"; val DASH_UNITS = arrayOf(2f, 1.5f); const val CASING_EXTRA_DP = 2f
    fun look(f: Fam119.F): AltLook.Look = when (f) { Fam119.F.NIGHT -> AltLook.look(true); Fam119.F.LIGHT -> AltLook.Look("#5A6270", 1f, true); Fam119.F.DARK -> AltLook.Look("#9AA4B2", 1f, true) }
    fun casing(f: Fam119.F): String? = when (f) { Fam119.F.LIGHT -> "#FFFFFF"; Fam119.F.DARK -> "#0E1116"; Fam119.F.NIGHT -> null }
    fun argb(f: Fam119.F): Long = 0xFF000000 or look(f).color.removePrefix("#").toLong(16)
    fun mark(ft: org.maplibre.geojson.Feature, f: Fam119.F): org.maplibre.geojson.Feature { AltLook.mark(ft, f == Fam119.F.NIGHT)
        val p = ft.properties() ?: return ft; if (!p.has("rid") || f == Fam119.F.NIGHT) return ft; val l = look(f)
        ft.addStringProperty("color", l.color); ft.addNumberProperty("dimf", l.opacity); ft.addStringProperty("altdash", DASH_KEY); casing(f)?.let { ft.addStringProperty("altcase", it) }; return ft } }
