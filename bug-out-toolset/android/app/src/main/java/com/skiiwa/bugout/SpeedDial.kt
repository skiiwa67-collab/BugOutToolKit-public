package com.skiiwa.bugout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow

/**
 * 0.6.65: compass speed dial (v1.3.2). 0.6.68: speed cluster v1.5.1 (Da Vinci HANDOFF-ADA 459ef4fa, MD5SUMS 611b2979, tokens 144241ef),
 * replacing v1.3.x/v1.4: Ø118 dial, 58×72 sign, avg/readout/speed/mph stack, ghost "+N over" tab right of the cluster, and in 3D no face:
 * the tilted rose is a pedestal under an upright text billboard. Heading = 0.6.70 source ladder (HeadingSource.kt).
 */
object Dial {
    const val HANDOFF_MD5 = "459ef4faccf091dbad1c40ccace06a2b"; const val MD5SUMS_MD5 = "611b2979f6ab0c25bc6b144c6feccd53"; const val TOKENS_MD5 = "144241ef44eb574ea9f891cbf2555d06"
    const val DIAM_DP = 118; const val BAND_DP = 11; const val SIGN_W = 34; const val SIGN_W_MAX = 45; const val SIGN_H = 54;   /* 0.6.86 (Chris): sign ~half its 0.6.85 size (48..64x77 -> 34..45x54dp = ~0.5x area) */ const val GAP_DP = 12; const val GAP_3D_DP = 12   // 0.6.84 #3: SIGN_W..SIGN_W_MAX sign width (14% of the short side); SIGN_H = layout reserve at the max (64 x 1.2), gap ≥ 12dp
    const val TAB_W = 52; const val TAB_H = 48; const val TAB_GAP_DP = 6
    const val SPEED_SP = 43; const val SPEED_3DIGIT_SP = 32; const val READOUT_SP = 16; const val MPH_SP = 16; const val AVG_SP = 16; const val CARD_SP = 16;   /* 0.6.76 Helios floor 16sp */ const val SIGN_NUM_SP = 22; const val SIGN_CAP_SP = 9
    /** 3D (v1.5): rose pedestal centre/semi-axis and billboard ink tops, in dp inside the 3D box (its top = the avg ink top, layout y 579.17). */
    const val ROSE_A_DP = 42f; const val BOX3D_H = 125f; const val ROSE_CY = 82.83f
    const val AVG_TOP = 0f; const val READ_TOP = 15.5f; const val SPEED_TOP = 31.67f; const val MPH_TOP = 67.17f; const val BILL_BOTTOM = 78.83f
    /** Tab bottom above the cluster bottom: 2D centred on the dial (35dp); 3D centred on the speed text (layout 603..651 vs box bottom 704 → 53dp). */
    const val TAB2D_LIFT_DP = (DIAM_DP - TAB_H) / 2f; const val TAB3D_LIFT_DP = 53f
    const val TAB3D_X_DP = 107; const val TAB2D_X_DP = DIAM_DP + TAB_GAP_DP   // layout x 122 / 139 with the dial at x 15
    const val HALO_DP = 3f; const val HALO_ALPHA = 0.85f; const val TAB_HALO_DP = 1.5f
    const val DARK_TEXT = 0xFF0E1116; const val LIGHT_HALO = 0xFFF5F5F5; const val NIGHT_HALO = 0xFF0A0703
    /** Sign + gap + dial; the map's bottom padding adds 8 (SPEC: cluster 228 + 8 → 236 with the sheet gap). */
    const val CLUSTER_H = SIGN_H + GAP_DP + DIAM_DP; const val MAP_PAD_DP = 236
    /** 0.6.84 #3 (Da Vinci): sign width = 14% of the shorter screen side, clamped 48..64dp; height ≈ 1.2 x width. */
    fun signW(shortSideDp: Float): Float = (shortSideDp * 0.10f).coerceIn(SIGN_W.toFloat(), SIGN_W_MAX.toFloat())
    fun signH(w: Float): Float = w * 1.2f
    private const val BORDER_DP = 14f; private const val GLYPH_EM = 0.62f   // ink + fill + rule paddings both sides; bold digit/cap advance ≈ 0.62 em
    /** Number: 22sp (the system font scale applies on top), stepped down so [chars] glyphs fit inside [w]; never grows the sign. */
    fun signNumSp(w: Float, fontScale: Float, chars: Int): Int = stepFit(SIGN_NUM_SP, w, fontScale, chars)
    fun signCapSp(w: Float, fontScale: Float): Int = stepFit(SIGN_CAP_SP, w, fontScale, 7)   // "SPEED" / "LIMIT"
    private fun stepFit(base: Int, w: Float, fs: Float, chars: Int): Int { var sp = base
        while (sp > 6 && sp * fs * GLYPH_EM * chars.coerceAtLeast(1) > w - BORDER_DP) sp--; return sp }
    const val PLACEHOLDER = "--- ---°"; const val POSTED_CAR = "posted (car)"
    const val MIN_MPS = 1.5; const val HOLD_MS = 1000L; const val TAU_MS = 250.0; const val MAX_DPS = 180.0
    const val YOU = 0xFF56B4E9; const val KEYLINE = 0xFF0E1116; const val NIGHT_FILL = 0xFF366984; const val NIGHT_EDGE = 0xFF0A0703
    val KEYLINE_THEMES = setOf("light", "da-vinci", "field-map")
    val CARD8 = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    fun norm(d: Double) = ((d % 360) + 360) % 360
    /** Round half-up to a whole degree (22.5 → 23), 360 → 0. */
    fun whole(h: Double): Int = (Math.floor(norm(h) + 0.5).toInt()) % 360
    fun card8(h: Double): String = CARD8[(((whole(h) + 22.5) % 360) / 45).toInt()]
    fun readout(h: Double?, shot: Boolean): String = if (shot || h == null) PLACEHOLDER else "%s %03d°".format(card8(h), whole(h))
    /** Ring turns by −map bearing (N = true north on screen); pointer at course − map bearing. */
    fun ringRot(mapBearing: Double) = -norm(mapBearing)
    fun pointerAngle(course: Double, mapBearing: Double) = norm(course - mapBearing)
    /** v1.5 ghost tab "+N" size: 16sp +N, 15sp +NN, 13sp +NNN ("over" 9sp below). */
    // v1.5.2 peel-off: "+N" starts on the speed digits (centre x 59dp, speed ink centre) and slides into the tab, 450 ms ease-out cubic, once per crossing.
    const val PEEL_MS = 450
    fun peelEase(t: Float): Float { val u = 1f - t.coerceIn(0f, 1f); return 1f - u * u * u }
    /** Offset (dp) of the speed-digit centre from the tab's "+N" centre: 2D dial / 3D billboard (fx3d_kill uses 2D). */
    fun peelFrom(d3: Boolean): Pair<Float, Float> = if (d3) (DIAM_DP / 2f - (TAB3D_X_DP + TAB_W / 2f)) to -1.3f else (DIAM_DP / 2f - (TAB2D_X_DP + TAB_W / 2f)) to 9.5f
    fun peelScale(p: Float, speedSp: Int, tabSp: Int) = (speedSp.toFloat() / tabSp) + (1f - speedSp.toFloat() / tabSp) * p
    fun tabSp(over: Int) = when { over < 10 -> 16; over < 100 -> 15; else -> 13 }
    fun speedSp(mph: Double?) = if (mph != null && Math.round(mph) >= 100) SPEED_3DIGIT_SP else SPEED_SP
    /** Light maps (map-bg luminance > 0.18): ghost = theme amber 18%; dark maps incl. Night Ops: chip_bg 32%. */
    fun lightMap(mapBg: String) = ThemeCheck.lum(mapBg) > 0.18
    fun ghostAlpha(mapBg: String) = if (lightMap(mapBg)) 0.18f else 0.32f
    /** 3D text: chip_fg if ≥ 4.5:1 on the map bg, else #0E1116. */
    fun text3d(chipFg: String, mapBg: String): Long = if (ThemeCheck.cr(chipFg, mapBg) >= 4.5) ThemeCheck.argb(chipFg) else DARK_TEXT
    fun haloAlpha(themeKey: String?) = if (themeKey == "night-ops") 1f else HALO_ALPHA
    /** Tab text halo: Night Ops #0A0703, else the one of #0E1116/#F5F5F5 that contrasts more with the text. */
    fun tabHalo(themeKey: String?, fg: String): Long = if (themeKey == "night-ops") NIGHT_HALO else if (ThemeCheck.cr(fg, "#0E1116") >= ThemeCheck.cr(fg, "#F5F5F5")) DARK_TEXT else LIGHT_HALO
    /** Rose: b/a = cos(pitch); compass direction [deg] (true) → screen offset (dx, dy) on the ellipse, map bearing applied. */
    fun roseXY(deg: Double, mapBearing: Double, pitch: Double, a: Float): Pair<Float, Float> { val f = Math.toRadians(deg - mapBearing)
        return (Math.sin(f) * a).toFloat() to (-Math.cos(f) * a * Math.cos(Math.toRadians(pitch))).toFloat() }
    /** N/E/S/W glyph hidden when its box falls inside the billboard (x within ±40dp of the axis, above the billboard bottom). */
    fun occluded(dx: Float, gy: Float) = Math.abs(dx) < 40f && gy - 6f < BILL_BOTTOM
    fun tabText(mph: Double, limit: Int) = "+${Math.round(mph) - limit}"
    /** Shortest-arc, critically damped (τ 250 ms), at most 180°/s. */
    fun step(cur: Double, target: Double, dtMs: Double): Double { val d = Nav3d.delta(cur, target); val a = 1 - Math.exp(-dtMs / TAU_MS)
        val lim = MAX_DPS * dtMs / 1000.0; return norm(cur + (d * a).coerceIn(-lim, lim)) }

    /** Heading source: Location.getBearing() only when hasBearing() and speed ≥ 1.5 m/s; otherwise the last heading is held. */
    class Heading { var deg: Double? = null; private set; var held = true; private set
        fun update(bearing: Double?, hasBearing: Boolean, mps: Double?): Double? {
            if (bearing != null && hasBearing && mps != null && mps >= MIN_MPS) { deg = norm(bearing); held = false } else held = true
            return deg } }

    /** 0.6.90 #5: the "+N" tab is pinned for the whole time the rounded speed is over the posted limit and hidden at or under it.
     *  No hysteresis, no hide timer, no retract: a missing speed sample (GPS hiccup) keeps the last state. Off-road (no limit) / on foot hides. */
    class OverTab { var n: Int? = null; private set
        fun update(mph: Double?, limit: Int?, onFoot: Boolean): Int? { if (onFoot || limit == null) { n = null; return null }
            if (mph == null) return n
            val v = Math.round(mph).toInt(); n = if (v > limit) v - limit else null; return n } }
    enum class Tone { BASE, YELLOW, RED }
    /** Under 3 over: unchanged; exactly 3 over: slight yellow tint; above 3 over: red. */
    fun tone(n: Int) = when { n < 3 -> Tone.BASE; n == 3 -> Tone.YELLOW; else -> Tone.RED }
    const val TAB_YELLOW = 0xFFFFD84DL; const val TAB_RED = 0xFFE53935L
    /** Legacy (pre-0.6.90) over-limit tab: shows at once when over; hides only after ≤ limit has held 1000 ms; going over again keeps it up. */
    class Tab { var shown = false; private set; private var underSince: Long? = null
        fun update(over: Boolean, nowMs: Long): Boolean { if (over) { shown = true; underSince = null; return true }
            if (!shown) return false
            val u = underSince ?: nowMs.also { underSince = it }
            if (nowMs - u >= HOLD_MS) { shown = false; underSince = null }
            return shown } }

    /** Pointer fill/edge per theme: Night Ops dimmed YOU (fill alone 3.32:1), keyline on the parchment/light themes. */
    fun pointer(themeKey: String?): Pair<Long, Long?> = when (themeKey) { "night-ops" -> NIGHT_FILL to NIGHT_EDGE; in KEYLINE_THEMES -> YOU to KEYLINE; else -> YOU to null }
    /** Held pointer: ring line colour (chip_border; chip_fg where chip_border is < 3:1 on the chip). Readout dims to ink2 only if ≥ 4.5:1. */
    fun heldPointer(chipBg: String, chipBorder: String, chipFg: String) = if (ThemeCheck.cr(chipBorder, chipBg) >= 3.0) chipBorder else chipFg
    fun heldReadout(chipBg: String, ink2: String, chipFg: String) = if (ThemeCheck.cr(ink2, chipBg) >= 4.5) ink2 else chipFg
}

private fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

/** 0.6.68 v1.5.1: sign (58×72) locked to the dial axis; 2D Ø118 dial or 3D rose pedestal + upright billboard; ghost tab right of the cluster; [trailing] (Places) after it.
 *  [pitch] = live 3D camera pitch, null in 2D (and with fx3d_kill, which falls back to the 2D upright ring). */
@Composable fun SpeedDialCluster(mph: Double?, avgMph: Double?, limit: Int?, onFoot: Boolean, course: Double?, held: Boolean, mapBearing: Double,
                                 modifier: Modifier = Modifier, truckWarn: String? = null, truckWarnTiny: String? = null, truckWarnNeutral: Boolean = false, postedCar: Boolean = false, pitch: Double? = null, headSrc: Any? = null, noFix: Boolean = false, onRoseTap: (() -> Unit)? = null, onRoseDouble: (() -> Unit)? = null, onTrailBox: ((androidx.compose.ui.layout.LayoutCoordinates) -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val shot = ShotOverride.on
    val hShot = shot && !HeadingLadder.force   // 0.6.70: screenshot mode keeps the heading placeholder unless Force sample heading is on
    val latch = remember { SpeedSign.OverLatch() }; val over = latch.update(mph, limit, onFoot); val amber = Themes.current?.let { Color(ThemeCheck.argb(it.overLimitFg)) } ?: Color(SpeedSign.AMBER)
    val overTab = remember { Dial.OverTab() }; val tabN = overTab.update(mph, limit, onFoot)
    val tabShown = tabN != null   // 0.6.90 #5: pinned while over, hidden at/under, never auto-retracts
    val p3 = pitch?.takeIf { !FxPower.kill }
    // 0.6.70 v1.5.2 peel-off: plays once per crossing (tab hidden → shown); reduce motion and screenshot mode show the end state.
    val pctx = androidx.compose.ui.platform.LocalContext.current
    val still = remember { android.provider.Settings.Global.getFloat(pctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } || shot
    val peel = remember { Animatable(0f) }
    LaunchedEffect(tabShown, still) { if (!tabShown) peel.snapTo(0f) else if (still) peel.snapTo(1f)
        else if (peel.value < 1f) peel.animateTo(1f, androidx.compose.animation.core.tween(Dial.PEEL_MS, easing = { Dial.peelEase(it) })) }
    val peelP = if (still) 1f else peel.value
    val gap = if (p3 != null) Dial.GAP_3D_DP else Dial.GAP_DP
    // 0.6.71: the under-ring pill moves under the limit sign if it would hit Places, the chips or the map-button rail.
    var pillBox by remember { mutableStateOf<NoFixPill.Box?>(null) }; var placesBox by remember { mutableStateOf<NoFixPill.Box?>(null) }
    var pillSpot by remember { mutableStateOf(NoFixPill.Spot.UNDER_RING) }
    LaunchedEffect(pillBox, placesBox, KeepOut.rects["chips"], KeepOut.rects["mapButtons"]) { if (pillSpot == NoFixPill.Spot.UNDER_RING)
        pillSpot = NoFixPill.spot(pillBox, listOfNotNull(placesBox) + listOf("chips", "mapButtons").mapNotNull { k -> KeepOut.rects[k]?.let { NoFixPill.Box(it.left, it.top, it.right, it.bottom) } }) }
    Column(modifier) {
    // 0.6.66 (Yard A2): Semi without a set truck profile says so, above the cluster (warning colour, text, never colour alone).
    // 0.6.81 #7: the caveat text carries its own ⚠/✓; falls back to the tiny form when the short one overflows.
    var tinyWarn by remember(truckWarn) { mutableStateOf(false) }
    truckWarn?.let { Text(if (tinyWarn) truckWarnTiny ?: it else it, color = if (truckWarnNeutral) Color.White else TC.warn, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        onTextLayout = { r -> if (r.hasVisualOverflow && truckWarnTiny != null) tinyWarn = true }, modifier = Modifier.padding(bottom = 6.dp)
        .background(TC.chipBg, RoundedCornerShape(10.dp)).border(1.dp, TC.chipBorder, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp).testTag("nav:truck-unset").keepOut(CaveatOnce.WARN_KEY)) }   // 0.6.91 #1: the GPS chip lifts above this too
    Row(Modifier.testTag("nav:cluster"), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.width((Dial.TAB2D_X_DP + Dial.TAB_W).dp)) {
            Column(Modifier.width(Dial.DIAM_DP.dp).keepOut("speed"), horizontalAlignment = Alignment.CenterHorizontally) {
                SpeedLimitSign(limit, onFoot)
                // 0.6.66 (Yard A4): the TomTom limit is the car limit; for Semi the sign is labelled so (no truck-limit source verified).
                if (postedCar) Text(Dial.POSTED_CAR, color = TC.chipFg, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp)
                    .background(TC.chipBg, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp).testTag("nav:posted-car"))
                Spacer(Modifier.height(gap.dp))
                if (p3 == null && noFix && !shot && pillSpot == NoFixPill.Spot.UNDER_SIGN) NoFixPill2d(Modifier.align(Alignment.CenterHorizontally).offset(y = -(gap / 2f).dp).height(0.dp).wrapContentHeight(unbounded = true)) { pillBox = it }
                Box(if (onRoseTap != null) Modifier.roseTarget(onRoseTap, onRoseDouble ?: {}) else Modifier) {   // 0.6.97 F53': the whole rose box is the recenter / 2D-3D target
                    if (p3 != null) Rose3d(mph, avgMph, over, amber, course, held, mapBearing, p3, shot, hShot, noFix) else Dial(mph, avgMph, over, amber, course, held, mapBearing, shot, hShot, headSrc)
                    // 0.6.71 NO GPS FIX (2D): centred 4dp below the dial ring (drawn over the map, the cluster layout does not move).
                    if (p3 == null && noFix && !shot && pillSpot == NoFixPill.Spot.UNDER_RING) NoFixPill2d(Modifier.align(Alignment.TopCenter).offset(y = (Dial.DIAM_DP + NoFixPill.GAP_DP).dp)) { pillBox = it } } }
            if (tabN != null) { val n = tabN
                // 2D: centred on the dial; 3D: centred on the speed text (layout y 603..651).
                Box(Modifier.align(Alignment.BottomStart).offset(x = (if (p3 != null) Dial.TAB3D_X_DP else Dial.TAB2D_X_DP).dp,
                    y = -(if (p3 != null) Dial.TAB3D_LIFT_DP else Dial.TAB2D_LIFT_DP).dp)) {
                    val startCol = if (p3 != null) Color(Dial.text3d(hex(TC.chipFg), Themes.current?.c?.get("bg") ?: "#12161A")) else TC.chipFg
                    GhostTab(n, amber, peelP, p3 != null, Dial.speedSp(mph ?: limit?.toDouble() ?: 0.0), startCol) } } }
        Spacer(Modifier.width(8.dp)); Box(Modifier.heightIn(min = Dial.DIAM_DP.dp).onGloballyPositioned { placesBox = it.boundsInWindow().let { r -> NoFixPill.Box(r.left, r.top, r.right, r.bottom) }; onTrailBox?.invoke(it) }, contentAlignment = Alignment.Center) { trailing() }
    } }
}

/** Text with a stroke halo behind it (Compose stroke draw style). */
@Composable fun HaloText(t: String, color: Color, halo: Color, haloDp: Float, sp: Int, modifier: Modifier = Modifier, mono: Boolean = false, bold: Boolean = true) {
    val st = androidx.compose.ui.text.TextStyle(fontSize = sp.sp, lineHeight = sp.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = if (mono) FontFamily.Monospace else TC.dataFont,
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { (haloDp * 2).dp.toPx() }
    Box(modifier) { Text(t, color = halo, maxLines = 1, softWrap = false, style = st.copy(drawStyle = Stroke(px, join = androidx.compose.ui.graphics.StrokeJoin.Round)))
        Text(t, color = color, maxLines = 1, softWrap = false, style = st) }
}

/** v1.5 ghost "+N over": translucent tint, 2dp amber outline with a 1dp halo, haloed text; never an opaque block. */
@Composable private fun GhostTab(n: Int, amber0: Color, p: Float = 1f, d3: Boolean = false, speedSp: Int = Dial.SPEED_SP, startCol: Color = amber0) {
    val th = Themes.current; val mapBg = th?.c?.get("bg") ?: "#12161A"; val key = Nav3d.key(th?.file)
    val tone = Dial.tone(n); val amber = if (tone == Dial.Tone.RED) Color(Dial.TAB_RED) else amber0   // 0.6.90 #5 thresholds
    val tint = when (tone) { Dial.Tone.YELLOW -> Color(Dial.TAB_YELLOW).copy(alpha = 0.30f); Dial.Tone.RED -> Color(Dial.TAB_RED).copy(alpha = 0.35f)
        else -> if (Dial.lightMap(mapBg)) amber.copy(alpha = 0.18f) else TC.chipBg.copy(alpha = 0.32f) }
    val halo = Color(Dial.tabHalo(key, hex(amber))); val sh = RoundedCornerShape(10.dp)
    val e = p   // already eased by the animation (Dial.peelEase)
    val (fx, fy) = Dial.peelFrom(d3); val k = 1f - e; val sc = Dial.peelScale(e, speedSp, Dial.tabSp(n))
    val fade = Modifier.graphicsLayer { alpha = e }
    val numCol = androidx.compose.ui.graphics.lerp(startCol, amber, e)
    Box(Modifier.size(Dial.TAB_W.dp, Dial.TAB_H.dp).testTag("nav:over-tab").semantics { contentDescription = "$n over the limit" }, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().then(fade).border(4.dp, halo.copy(alpha = 0.9f), sh).padding(1.dp).background(tint, sh).border(2.dp, amber, sh))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HaloText("▲", amber, halo, 1f, 9, fade)
            HaloText("+$n", numCol, halo, Dial.TAB_HALO_DP, Dial.tabSp(n), Modifier.graphicsLayer { translationX = (fx * k).dp.toPx(); translationY = (fy * k).dp.toPx(); scaleX = sc; scaleY = sc }.testTag("nav:over-num"))
            HaloText("over", amber, halo, Dial.TAB_HALO_DP, 9, fade) } }
}

/** 3D (v1.5.1): no face. Tilted rose (b/a = cos pitch, true north) is the pedestal; avg/readout/speed/mph stand upright above it, haloed in the map-bg colour. */
@Composable private fun Rose3d(mph: Double?, avgMph: Double?, over: Boolean, amber: Color, course: Double?, held: Boolean, mapBearing: Double, pitch: Double, shot: Boolean, hShot: Boolean, noFix: Boolean = false) {
    val th = Themes.current; val mapBg = th?.c?.get("bg") ?: "#12161A"; val key = Nav3d.key(th?.file)
    val ink = Color(Dial.text3d(hex(TC.chipFg), mapBg)); val halo = Outline143.cached(ink, Color.Transparent, 0f) ?: Color(ThemeCheck.argb(mapBg)).copy(alpha = Dial.haloAlpha(key))   // vc143 item B
    val bg = TC.chipBg; val fg = TC.chipFg; val border = TC.chipBorder; val (pf, pe) = Dial.pointer(key)
    val p = remember { Animatable(pitch.toFloat()) }; LaunchedEffect(pitch) { p.animateTo(pitch.toFloat(), androidx.compose.animation.core.tween(600)) }   // follows the 600 ms camera ease
    Box(Modifier.size(Dial.DIAM_DP.dp, Dial.BOX3D_H.dp).testTag(if (over) "nav:speed-over" else "nav:speed").semantics {
        contentDescription = (mph?.let { "${SpeedSign.speedText(it)} ${if (Us.metric) "kilometres" else "miles"} per hour" } ?: "Speed unknown") +
            (if (!hShot && course != null) ", heading ${Dial.readout(course, false)}" else "") + ", 3D" }) {
        Canvas(Modifier.fillMaxSize()) {
            val a = Dial.ROSE_A_DP.dp.toPx(); val pp = p.value.toDouble(); val b = a * Math.cos(Math.toRadians(pp)).toFloat()
            val c = Offset(size.width / 2, Dial.ROSE_CY.dp.toPx())
            val tl = Offset(c.x - a, c.y - b); val sz = androidx.compose.ui.geometry.Size(2 * a, 2 * b)
            drawOval(bg, tl, sz); val bw = (if (over) 3 else 2).dp.toPx()
            drawOval(if (over) amber else border, Offset(tl.x + bw / 2, tl.y + bw / 2), androidx.compose.ui.geometry.Size(sz.width - bw, sz.height - bw), style = Stroke(bw))
            for (d in 0 until 360 step 15) { if (d % 90 == 0) continue; val big = d % 45 == 0
                val (ox, oy) = Dial.roseXY(d.toDouble(), mapBearing, pp, 1f); val r0 = a - 2.dp.toPx(); val len = (if (big) 6 else 3).dp.toPx()
                drawLine(fg, Offset(c.x + ox * r0, c.y + oy * r0), Offset(c.x + ox * (r0 - len), c.y + oy * (r0 - len) ), (if (big) 1.8f else 1f).dp.toPx()) }
            val paint = android.graphics.Paint().apply { isAntiAlias = true; color = fg.toArgb(); textSize = Dial.CARD_SP.sp.toPx(); typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = android.graphics.Paint.Align.CENTER }
            val rr = a - Dial.BAND_DP.dp.toPx() / 2
            listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0).forEach { (l, d) -> val (ox, oy) = Dial.roseXY(d, mapBearing, pp, rr)
                val gy = c.y + oy; if (!Dial.occluded(ox.toDp().value, gy.toDp().value)) drawContext.canvas.nativeCanvas.drawText(l, c.x + ox, gy - (paint.ascent() + paint.descent()) / 2, paint) }   // upright glyphs
            val h = course
            if (!hShot && h != null) { val (ox, oy) = Dial.roseXY(h, mapBearing, pp, a + 1.dp.toPx()); val (ix, iy) = Dial.roseXY(h, mapBearing, pp, a - Dial.BAND_DP.dp.toPx())
                val tip = Offset(c.x + ox, c.y + oy); val base = Offset(c.x + ix, c.y + iy); val nx = -(tip.y - base.y); val ny = tip.x - base.x; val nl = Math.hypot(nx.toDouble(), ny.toDouble()).toFloat().coerceAtLeast(0.01f); val w = 5.dp.toPx()
                val path = Path().apply { moveTo(tip.x, tip.y); lineTo(base.x + nx / nl * w, base.y + ny / nl * w); lineTo(base.x - nx / nl * w, base.y - ny / nl * w); close() }
                if (held) drawPath(path, border) else { pe?.let { drawPath(path, Color(it), style = Stroke(2.5.dp.toPx())) }; drawPath(path, Color(pf)) } }
        }
        // Upright billboard (no transform). Ink tops per tokens mode_3d_v1_5; screenshot mode: avg blank, readout placeholder.
        val sp = Dial.speedSp(mph)
        @Composable fun Slot(top: Float, content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().offset(y = top.dp), contentAlignment = Alignment.TopCenter) { content() }
        if (!shot && avgMph != null) Slot(Dial.AVG_TOP - 2f) { HaloText("avg ${Math.round(avgMph)}", ink, halo, Dial.HALO_DP, Dial.AVG_SP, Modifier.testTag("nav:avg")) }
        Slot(Dial.READ_TOP - 2f) { HaloText(Dial.readout(course, hShot), ink, halo, Dial.HALO_DP, Dial.READOUT_SP, Modifier.testTag("nav:heading"), mono = true) }
        Slot(Dial.SPEED_TOP - 6f) { if (mph == null) EmptyDash(sp, sp, ink, "Speed unknown") else HaloText(SpeedSign.speedText(mph), ink, halo, Dial.HALO_DP, sp) }
        Slot(Dial.MPH_TOP - 2f) { HaloText(if (Us.metric) "km/h" else "mph", ink, halo, Dial.HALO_DP, Dial.MPH_SP, bold = false) }
        // 0.6.71 r2 status label (3D): upright, 10sp caps, ink2 (Night Ops #B5762A), 2dp map-bg halo at 85%; under the text stack.
        if (noFix && !shot) Slot(Dial.BILL_BOTTOM + 2f) { HaloText(NoFixPill.TEXT, Color(ThemeCheck.argb(NoFixPill.ink(key, hex(TC.ink2)))), Color(ThemeCheck.argb(mapBg)).copy(alpha = NoFixPill.BG_ALPHA),
            NoFixPill.HALO_DP, NoFixPill.SP_3D, Modifier.testTag("nav:nofix-3d").semantics { contentDescription = "No GPS fix, heading from compass" }) }
    }
}

@Composable private fun SpeedLimitSign(limit: Int?, onFoot: Boolean) {
    // US MUTCD R2-1: white, black border + inner rule. Dimmed (grey) on foot. v1.3.2: legend centred inside the sign.
    val fill = if (onFoot) Color(0xFF8C8C8C) else TC.signFill; val ink = if (onFoot) Color(0xFF3A3A3A) else TC.signText
    // 0.6.84 #3 (Da Vinci): smaller sign. Width 14% of the short side (48..64dp), height from the width (1:1.2); the text steps down
    // to fit instead of growing the sign. Over the limit: no size change (amber ring/tab as before).
    val cfgS = androidx.compose.ui.platform.LocalConfiguration.current; val fsS = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val sw = Dial.signW(minOf(cfgS.screenWidthDp, cfgS.screenHeightDp).toFloat()); val numSp = Dial.signNumSp(sw, 1f, limit?.let { SpeedSign.limitText(it).length } ?: 2); val capSp = Dial.signCapSp(sw, 1f)   // 0.6.86: legend sized in dp (sign is a graphic) so the half-size sign fits at any font scale
    Box(Modifier.width(sw.dp).heightIn(min = Dial.signH(sw).dp).background(ink, RoundedCornerShape(6.dp)).padding(2.dp).background(fill, RoundedCornerShape(5.dp))
        .padding(3.dp).border(1.5.dp, ink, RoundedCornerShape(4.dp)).testTag(if (onFoot) "nav:sign-dim" else "nav:sign"), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SPEED", color = ink, fontSize = (capSp / fsS).sp, fontWeight = FontWeight.Bold, lineHeight = ((capSp + 2) / fsS).sp, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("LIMIT", color = ink, fontSize = (capSp / fsS).sp, fontWeight = FontWeight.Bold, lineHeight = ((capSp + 2) / fsS).sp, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (limit == null) EmptyDash(numSp, numSp + 2, ink, "Speed limit unknown")
            else Text(SpeedSign.limitText(limit), color = ink, fontSize = (numSp / fsS).sp, fontWeight = FontWeight.Bold, lineHeight = ((numSp + 2) / fsS).sp, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
}

@Composable private fun Dial(mph: Double?, avgMph: Double?, over: Boolean, amber: Color, course: Double?, held: Boolean, mapBearing: Double, shot: Boolean, hShot: Boolean, headSrc: Any?) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val snap = remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } || shot || FxPower.stillDial()
    val lowPower = remember { (ctx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true }
    // Pointer motion: shortest arc, τ 250 ms, ≤ 180°/s; reduce motion / screenshot mode snap; low power steps at 2 Hz.
    var shown by remember { mutableStateOf(course) }; val lastSrc = remember { arrayOf(headSrc) }
    // 0.6.70: a heading-source hand-off (COG / held / sensor / forced) snaps, no swing animation.
    LaunchedEffect(course, snap, headSrc) { val t = course ?: return@LaunchedEffect; val s0 = shown; val handoff = lastSrc[0] != headSrc; lastSrc[0] = headSrc
        if (snap || s0 == null || handoff) { shown = t; return@LaunchedEffect }
        var cur: Double = s0; var last = System.nanoTime()
        while (Math.abs(Nav3d.delta(cur, t)) > 0.3) { if (lowPower) kotlinx.coroutines.delay(500) else androidx.compose.runtime.withFrameNanos { }
            val n = System.nanoTime(); cur = Dial.step(cur, t, if (lowPower) 300.0 else (n - last) / 1e6); last = n; shown = cur }
        shown = t }
    val themeKey = Nav3d.key(Themes.current?.file)
    val bg = TC.chipBg; val fg = TC.chipFg; val border = TC.chipBorder
    val (pf, pe) = Dial.pointer(themeKey)
    val heldPtr = Color(ThemeCheck.argb(Dial.heldPointer(hex(bg), hex(border), hex(fg))))
    val readCol = if (held) Color(ThemeCheck.argb(Dial.heldReadout(hex(bg), hex(TC.ink2), hex(fg)))) else fg
    Box(Modifier.size(Dial.DIAM_DP.dp).testTag(if (over) "nav:speed-over" else "nav:speed")
        .semantics { contentDescription = (mph?.let { "${SpeedSign.speedText(it)} ${if (Us.metric) "kilometres" else "miles"} per hour" } ?: "Speed unknown") +
            (if (!hShot && course != null) ", heading ${Dial.readout(course, false)}" else "") }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2; val c = center; val band = Dial.BAND_DP.dp.toPx()
            drawCircle(Panels135.roseFill(bg), r, c)   // vc135 RF: rose background fill only (switch Off = unchanged)
            val bw = if (over) 3.dp.toPx() else 2.dp.toPx(); drawCircle(if (over) amber else border, r - bw / 2, c, style = Stroke(bw))
            drawCircle(border, r - band, c, style = Stroke(1.dp.toPx()))   // inner ring line
            rotate(Dial.ringRot(mapBearing).toFloat(), c) {
                for (d in 0 until 360 step 15) { if (d % 90 == 0) continue; val big = d % 45 == 0
                    val len = (if (big) 7 else 4).dp.toPx(); val w = (if (big) 2f else 1.2f).dp.toPx(); val a = Math.toRadians(d.toDouble())
                    val ox = Math.sin(a).toFloat(); val oy = -Math.cos(a).toFloat(); val r0 = r - 2.dp.toPx()
                    drawLine(fg, Offset(c.x + ox * r0, c.y + oy * r0), Offset(c.x + ox * (r0 - len), c.y + oy * (r0 - len)), w) }
                val p = android.graphics.Paint().apply { isAntiAlias = true; color = fg.toArgb(); textSize = Dial.CARD_SP.sp.toPx(); typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = android.graphics.Paint.Align.CENTER }
                val rr = r - band / 2 - 0.5f.dp.toPx()
                listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0).forEach { (l, d) -> val a = Math.toRadians(d)
                    val x = c.x + Math.sin(a).toFloat() * rr; val y = c.y - Math.cos(a).toFloat() * rr
                    drawContext.canvas.nativeCanvas.save(); drawContext.canvas.nativeCanvas.rotate(d.toFloat(), x, y)
                    drawContext.canvas.nativeCanvas.drawText(l, x, y - (p.ascent() + p.descent()) / 2, p); drawContext.canvas.nativeCanvas.restore() } }
            // Heading pointer on the ring; hidden in screenshot mode (never the real heading).
            val h = shown
            if (!hShot && h != null) rotate(Dial.pointerAngle(h, mapBearing).toFloat(), c) {
                val tip = c.y - r - 1.dp.toPx(); val base = c.y - r + band + 2.dp.toPx(); val w = 6.dp.toPx()
                val path = Path().apply { moveTo(c.x, tip); lineTo(c.x - w, base); lineTo(c.x + w, base); close() }
                if (held) drawPath(path, heldPtr) else { pe?.let { drawPath(path, Color(it), style = Stroke(2.5.dp.toPx())) }; drawPath(path, Color(pf)) } }
        }
        // v1.4+ inner stack at the token ink tops (dp from centre): avg −35, readout −20, speed −5.5, mph +29.2. Screenshot mode blanks avg.
        val sp = Dial.speedSp(mph)
        @Composable fun Slot(inkTop: Float, sizeSp: Int, content: @Composable () -> Unit) =
            Box(Modifier.fillMaxSize().offset(y = (Dial.DIAM_DP / 2f + inkTop - sizeSp * 0.2f).dp), contentAlignment = Alignment.TopCenter) { content() }
        Slot(-35f, Dial.AVG_SP) { Text(if (shot || avgMph == null) " " else "avg ${Math.round(avgMph)}", color = fg, fontSize = Dial.AVG_SP.sp, fontWeight = FontWeight.Bold, lineHeight = Dial.AVG_SP.sp, maxLines = 1, softWrap = false, style = NavSpec.tight, modifier = Modifier.testTag("nav:avg")) }
        Slot(-20f, Dial.READOUT_SP) { Text(Dial.readout(shown, hShot), color = readCol, fontSize = Dial.READOUT_SP.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, lineHeight = Dial.READOUT_SP.sp, maxLines = 1, softWrap = false, style = NavSpec.tight, modifier = Modifier.testTag("nav:heading")) }
        Slot(-5.5f, sp) { if (mph == null) EmptyDash(sp, sp, fg, "Speed unknown")
            else { val ol = Outline143.remember(fg, bg, 1f, sp.sp)   // vc143 item B
                Text(SpeedSign.speedText(mph), color = fg, fontSize = sp.sp, fontWeight = FontWeight.Bold, fontFamily = TC.dataFont, lineHeight = sp.sp, maxLines = 1, softWrap = false, style = NavSpec.tight.merge(ol.style), onTextLayout = ol.onLayout, modifier = ol.modifier) } }
        Slot(29.2f, Dial.MPH_SP) { Text(if (Us.metric) "km/h" else "mph", color = fg.copy(alpha = 0.85f), fontSize = Dial.MPH_SP.sp, lineHeight = Dial.MPH_SP.sp, maxLines = 1, style = NavSpec.tight) } }
}

/** 0.6.71 Da Vinci 2D "NO GPS FIX" pill: 9sp caps, ink2 on the card colour at 85%, 1dp ink2 outline (Night Ops #B5762A); 150 ms fade-in (none in reduce motion). */
@Composable private fun NoFixPill2d(modifier: Modifier, onBox: (NoFixPill.Box) -> Unit) {
    val ink = Color(ThemeCheck.argb(NoFixPill.ink(Nav3d.key(Themes.current?.file), hex(TC.ink2)))); val sh = RoundedCornerShape(50)
    val pctx = androidx.compose.ui.platform.LocalContext.current
    val still = remember { android.provider.Settings.Global.getFloat(pctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val a = remember { Animatable(if (still) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, androidx.compose.animation.core.tween(if (still) 0 else NoFixPill.FADE_MS)) }
    Text(NoFixPill.TEXT, color = ink, fontSize = NoFixPill.SP_2D.sp, fontWeight = FontWeight.Bold, lineHeight = NoFixPill.SP_2D.sp, maxLines = 1, softWrap = false,
        modifier = modifier.graphicsLayer { alpha = a.value }.onGloballyPositioned { c -> c.boundsInWindow().let { r -> onBox(NoFixPill.Box(r.left, r.top, r.right, r.bottom)) } }
            .background(TC.chipBg.copy(alpha = NoFixPill.BG_ALPHA), sh).border(NoFixPill.OUTLINE_DP.dp, ink, sh).padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("nav:nofix").semantics { contentDescription = "No GPS fix, heading from compass" })
}
