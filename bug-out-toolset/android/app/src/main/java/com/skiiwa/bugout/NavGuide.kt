package com.skiiwa.bugout

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.withStyle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/** 0.6.58: Da Vinci nav-sheet v1 r3 (SPEC md5 b2e92bf3). Pure parts are tested in V0658Test. */
enum class SheetStop { PEEK, HALF, FULL }
object NavSpec {
    /** 0.6.89: the bottom sheet body is hidden at PEEK in compact height (start panel owns the card + End). */
    fun sheetBody(stop: SheetStop, compactDp: Float?) = compactDp == null || stop != SheetStop.PEEK
    const val SPEC_MD5 = "b2e92bf30a30c3af614b8034fad14d68"
    const val BANNER_DP = 104; /** 0.6.60 (Saxon sev4): banner starts under the app bar title row (52 dp, same line the map chips use), not over it. */
    const val BANNER_TOP_DP = 52; const val BANNER_GAP_DP = 8
    /** 0.6.60: inner padding so "From: my location" no longer runs edge to edge. */
    const val BTN_PAD_DP = 10
    const val OVER_BORDER_DP = 3
    /** 0.6.64 (Saxon sev3): bottom-sheet step text wraps to 2 lines instead of truncating. */
    const val PEEK_STEP_LINES = 2
    /** Card text: no font padding and line height trimmed to the glyphs, so the 44sp number + 16sp line really fit the 72 dp inside. */
    val tight = androidx.compose.ui.text.TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both))
    /** One 18sp line holds ~28 chars in the banner text column on a 411dp-wide phone. */
    const val BANNER_ONE_LINE_CHARS = 28
    fun bannerLong(t: String) = t.length > BANNER_ONE_LINE_CHARS
    const val PEEK_DP = 96; const val HALF_FRAC = 0.47f; const val HANDLE_DP = 48; const val ANIM_MS = 250; const val FLING_DPS = 1000f
    const val ROW_DP = 64; const val BTN_DP = 64; const val END_W = 80; const val END_H = 64; const val HALF_STEPS = 3
    const val CLUSTER_GAP_DP = 12; const val CTRL_DP = 56; const val CTRL_HIT = 64
    const val BANNER = 0xFF164638; const val SHEET = 0xFF1E212A; const val LAVENDER = 0xFFCDB8FF; const val GREEN = 0xFF7EE0A1; const val CYAN = 0xFF56B4E9
    /** Back: FULL→HALF→PEEK; null = not consumed. */
    fun back(s: SheetStop): SheetStop? = when (s) { SheetStop.FULL -> SheetStop.HALF; SheetStop.HALF -> SheetStop.PEEK; SheetStop.PEEK -> null }
    /** Tap handle / peek row: PEEK↔HALF; FULL→HALF. */
    fun tap(s: SheetStop) = if (s == SheetStop.HALF) SheetStop.PEEK else SheetStop.HALF
    // 0.6.90 #8: the open route panel (HALF/FULL) closes straight to PEEK with its X
    const val CLOSE_CD = "Close route panel"
    fun close(@Suppress("UNUSED_PARAMETER") s: SheetStop) = SheetStop.PEEK
    /** Route panel extra lines: hazmat routing state and router alternates (real data only, never seeded). */
    fun panelInfo(hazLine: String?, alts: Int): List<String> = listOfNotNull(hazLine, if (alts > 0) "Alternates: $alts from route preview" else null)
    fun heights(screenDp: Float, fullDp: Float) = mapOf(SheetStop.PEEK to PEEK_DP.toFloat(), SheetStop.HALF to screenDp * HALF_FRAC, SheetStop.FULL to fullDp)
    /** Nearest stop by position; a fling > 1000 dp/s (positive = upward) goes to the next stop in that direction. */
    fun snap(hDp: Float, vUpDps: Float, hs: Map<SheetStop, Float>): SheetStop {
        val order = SheetStop.values().sortedBy { hs.getValue(it) }
        if (vUpDps > FLING_DPS) return order.firstOrNull { hs.getValue(it) > hDp + 1 } ?: order.last()
        if (vUpDps < -FLING_DPS) return order.lastOrNull { hs.getValue(it) < hDp - 1 } ?: order.first()
        return order.minByOrNull { Math.abs(hs.getValue(it) - hDp) }!! }
    fun arrow(text: String): String { val t = text.lowercase(); return when {
        "arrive" in t || "destination" in t -> "⚑"; "u-turn" in t || "make a u" in t -> "↶"
        "sharp left" in t || "turn left" in t || "bear left" in t || "keep left" in t || "slight left" in t -> "↰"
        "sharp right" in t || "turn right" in t || "bear right" in t || "keep right" in t || "slight right" in t || "exit" in t -> "↱"
        else -> "↑" } }
    fun clock(nowMs: Long, plusMin: Double): String = java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(ShotOverride.clockMs(nowMs) + Eta.mins(plusMin) * 60_000))   // 0.6.91 B2: clock = now + the SAME rounded minutes shown
    fun remaining(r: RoadRoute, p: Nav.Progress?): Pair<Double, Double> { val km = p?.remainingKm ?: r.km; return km to (if (r.km > 0) r.min * km / r.km else r.min) }
    fun peekTop(r: RoadRoute, p: Nav.Progress?): String { val i = Arrive126.cardIndex(r, p); val s = r.steps.getOrNull(i) ?: r.steps.last()   // vc126c (3)
        return "${Us.dist(Arrive126.cardKm(r, p))} · ${ShotOverride.stepText(Nav.startKm(r, i), s.text, NavDest.kmLeft(r, i))}" }
    fun peekSub(r: RoadRoute, p: Nav.Progress?, nowMs: Long): String { val (km, min) = remaining(r, p); return "${Eta.fmt(min)} · ${Us.dist(km)} · ETA ${clock(nowMs, min)}" }
}

/** 0.6.59: theme colours for the nav surfaces (Dark fallback = the 0.6.58 values). Functional colours stay locked elsewhere. */
object TC {
    private fun c(k: String, d: Long) = Color(Themes.current?.argb(k) ?: d)
    val panel get() = c("panel", NavSpec.SHEET); val banner get() = c("banner", NavSpec.BANNER); val bannerTxt get() = c("bannertxt", 0xFFF2F2F2)
    val ink get() = c("ink", 0xFFF2F2F2); val ink2 get() = c("ink2", 0xFFB8B8B8); val accent get() = c("accent", NavSpec.LAVENDER); val rule get() = c("rule", 0xFF2A2D36)
    /** Data numerals (distance, speed, ETA) in mono when the theme's type.body asks for it (Ada). */
    val dataFont get() = if (Themes.current?.dataMono == true) androidx.compose.ui.text.font.FontFamily.Monospace else null
    /** ETA line: the 0.6.58 green on dark panels, a deeper green on light panels (5:1+ on Light/Field Map/Da Vinci). */
    val eta get() = Themes.current?.let { t -> Color(ThemeCheck.argb(t.etaFg ?: t.col("ink2"))) } ?: Color(NavSpec.GREEN)   // v1.4 eta_fg, else ink2
    /** v1.7 status_warn_fg: warnings such as Off route (amber on dark panels, dark amber on parchment/khaki). Never green. */
    val warn get() = Themes.current?.let { Color(ThemeCheck.argb(it.warnFg)) } ?: Color(0xFFE69F00)
    val chipBg get() = Themes.current?.let { Color(ThemeCheck.argb(it.chip("chip_bg"))) } ?: Color(0xE61A1F27)
    val chipFg get() = Themes.current?.let { Color(ThemeCheck.argb(it.chip("chip_fg"))) } ?: Color.White
    val chipBorder get() = Themes.current?.let { Color(ThemeCheck.argb(it.chip("chip_border"))) } ?: Color(0x55FFFFFF)
    val chipIcon get() = Themes.current?.let { Color(ThemeCheck.argb(it.chip("chip_icon"))) } ?: Color.White
    val signFill get() = Color(Themes.current?.signFill?.let { ThemeCheck.argb(it) } ?: 0xFFFFFFFF); val signText get() = Color(Themes.current?.signText?.let { ThemeCheck.argb(it) } ?: 0xFF000000)
}
private val Ink get() = TC.ink; private val Dim get() = TC.ink2

@Composable fun NavBanner(r: RoadRoute, p: Nav.Progress?, onTap: () -> Unit, modifier: Modifier = Modifier) = NavBanner132(r, p, onTap, modifier)   // vc132 banner v1..v1-c-d-a

/** 0.6.64 (Saxon sev3): the ONE empty-state style for a missing number (speed card, limit sign): the shared [SpeedSign.EMPTY]
 *  dash in the slot's own size, at the slot's ink dimmed to 55%, with a spoken label, so no slot shows a bare full-ink "—". */
@Composable fun EmptyDash(sizeSp: Int, lineSp: Int, ink: Color, spoken: String) =
    Text(SpeedSign.EMPTY, color = ink.copy(alpha = SpeedSign.EMPTY_ALPHA), fontSize = sizeSp.sp, fontWeight = FontWeight.Bold, lineHeight = lineSp.sp, maxLines = 1,
        modifier = Modifier.testTag("nav:empty").semantics { contentDescription = spoken })

/** 0.6.64 nav-3d §3: 56 dp visual / 64 dp hit, "3D"/"2D" 14sp bold in chip colours, inside a thin compass ring whose needle points
 *  north (theme ink north, ink2 south; never red-orange). Heading-up: the needle turns by -bearing; 2D north-up: straight up. */
/** 0.6.66 (Skippy #11): [bearingDeg] null = no course yet: the needle is drawn greyed (ink2, 50%) instead of pointing north as if real. */
@Composable fun View3dToggle(is3d: Boolean, bearingDeg: Double?, onTap: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.sizeIn(minWidth = Nav3d.TOGGLE_HIT_DP.dp, minHeight = Nav3d.TOGGLE_HIT_DP.dp).clickable(onClick = onTap).testTag(if (is3d) "nav:3d-on" else "nav:3d-off")
        .semantics { contentDescription = Browse3d.cd(is3d) }, contentAlignment = Alignment.Center) {
        val unknown = is3d && bearingDeg == null
        val ink = if (unknown) TC.ink2.copy(alpha = 0.5f) else TC.chipFg; val ink2 = TC.ink2.copy(alpha = if (unknown) 0.5f else 1f); val rot = if (is3d) -(bearingDeg ?: 0.0).toFloat() else 0f
        Box(Modifier.size(Nav3d.TOGGLE_DP.dp).background(TC.chipBg, CircleShape).border(1.dp, TC.chipBorder, CircleShape), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size((Nav3d.TOGGLE_DP - 8).dp)) { val r = size.minDimension / 2; val c = center
                drawCircle(ink.copy(alpha = 0.6f), r - 1.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                rotate(rot, c) {
                    val w = 3.dp.toPx(); val tip = 2.dp.toPx(); val inner = r - 7.dp.toPx()
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y - r + tip); lineTo(c.x - w, c.y - inner); lineTo(c.x + w, c.y - inner); close() }, ink)
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y + r - tip); lineTo(c.x - w, c.y + inner); lineTo(c.x + w, c.y + inner); close() }, ink2) } }
            Text(if (is3d) "3D" else "2D", color = TC.chipFg, fontSize = Nav3d.TOGGLE_SP.sp, fontWeight = FontWeight.Bold) } }

@Composable fun MapControls(half: Boolean, onZoomIn: () -> Unit, onZoomOut: () -> Unit, onLayers: () -> Unit, modifier: Modifier = Modifier,
                            view3d: Boolean = false, bearingDeg: Double? = null, onToggle3d: (() -> Unit)? = null) {
    @Composable fun B(t: String, tag: String, f: () -> Unit) = Box(Modifier.size(NavSpec.CTRL_HIT.dp).clickable(onClick = f).testTag(tag), contentAlignment = Alignment.Center) {
        Box(Modifier.size(NavSpec.CTRL_DP.dp).background(TC.chipBg, CircleShape).border(1.dp, TC.chipBorder, CircleShape), contentAlignment = Alignment.Center) {
            Text(t, color = TC.chipIcon, fontSize = 22.sp, fontWeight = FontWeight.Bold) } }
    // 0.6.64 nav-3d §3: stack from the top 3D/2D, layers, +, −; HALF keeps only the toggle. 0.6.97: recenter moved to the rose.
    Column(modifier.keepOut("mapButtons")) {
        onToggle3d?.let { View3dToggle(view3d, bearingDeg, it) }
        if (!half || onToggle3d == null) B("◫", "nav:layers", onLayers)
        if (!half) { B("+", "nav:zin", onZoomIn); B("−", "nav:zout", onZoomOut) } }   // 0.6.97 F53': the rose recentres (button withdrawn)
}

/**
 * The bottom sheet. Height animates (250 ms, standard decelerate) between PEEK / HALF / FULL; the 48 dp handle zone drags and
 * taps; Back steps down one stop. [above] is drawn docked on top of the sheet (speed cluster + controls), hidden in FULL.
 */
@Composable fun NavSheet(stop: SheetStop, onStop: (SheetStop) -> Unit, screenDp: Float, fullDp: Float, label: String, r: RoadRoute?, p: Nav.Progress?,
                         busy: Boolean, status: String?, failed: Boolean, onRetry: () -> Unit, fromHome: Boolean, hasHome: Boolean, onFromHome: (Boolean) -> Unit,
                         onMovePin: () -> Unit, onEnd: () -> Unit, onPreview: (Int) -> Unit, nowMs: Long, bottomInsetDp: Float, offRoute: Boolean,
                         compactDp: Float? = null, info: List<String> = emptyList(), hazmat: (@Composable () -> Unit)? = null, above: @Composable (SheetStop) -> Unit) {
    val hs = NavSpec.heights(screenDp, fullDp); val h = remember { Animatable(hs.getValue(stop)) }; val scope = rememberCoroutineScope()
    val dens = LocalDensity.current.density
    LaunchedEffect(stop, screenDp, fullDp) { h.animateTo(hs.getValue(stop), tween(NavSpec.ANIM_MS, easing = LinearOutSlowInEasing)) }
    BackHandler(enabled = NavSpec.back(stop) != null) { NavSpec.back(stop)?.let(onStop) }
    var armed by remember { mutableStateOf(false) }; var armedAt by remember { mutableStateOf(0L) }   // 0.6.81 #2: End two-tap in place (no dialog)
    val drag = rememberDraggableState { px -> scope.launch { h.snapTo((h.value - px / dens).coerceIn(hs.getValue(SheetStop.PEEK), hs.getValue(SheetStop.FULL))) } }
    Column(Modifier.fillMaxWidth()) {
        if (stop != SheetStop.FULL) ProvideSheetH119({ h.value }) { above(stop) }   // vc119 B2: EtaDock119 reads the live height
        // 0.6.89 landscape v1.1: in compact height the PEEK card + End bar live in the start panel, so the sheet body only shows at HALF/FULL,
        // at the start panel width (the map stays visible at the end).
        if (NavSpec.sheetBody(stop, compactDp)) Outline143.Sheet(Ink, TC.panel, Panels135.sheet(TC.panel, stop).alpha) { Column((if (compactDp != null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)).width(compactDp.dp) else Modifier.fillMaxWidth()).height((h.value + bottomInsetDp).dp).background(Panels135.sheet(TC.panel, stop), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(bottom = bottomInsetDp.dp).testTag("nav:sheet:" + stop.name).keepOut("sheet")) {
            Box(Modifier.fillMaxWidth().height(NavSpec.HANDLE_DP.dp / 2).draggable(drag, Orientation.Vertical,
                onDragStopped = { v -> val s = NavSpec.snap(h.value, -v / dens, hs); onStop(s); h.animateTo(hs.getValue(s), tween(NavSpec.ANIM_MS, easing = LinearOutSlowInEasing)) })
                .clickable { if (armed) armed = false else onStop(NavSpec.tap(stop)) }.testTag("nav:handle"), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 4.dp).background(Color(0xFF8A8D96), RoundedCornerShape(2.dp))) }
            // PEEK row (the other half of the 48 dp handle zone sits on its top)
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable { if (armed) armed = false else onStop(NavSpec.tap(stop)) }.draggable(drag, Orientation.Vertical,
                onDragStopped = { v -> val s = NavSpec.snap(h.value, -v / dens, hs); onStop(s); h.animateTo(hs.getValue(s), tween(NavSpec.ANIM_MS, easing = LinearOutSlowInEasing)) })
                .padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val ok = r != null && RoadOnly.isRoad(r)
                Column(Modifier.weight(1f)) {   // 0.6.95 6a: PEEK = "To MY PIN" + "Trip details ▴" + End (the ETA moved to the HALF header)
                    Text(NavPeek95.title(label), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, modifier = Modifier.testTag("nav:peek-step"))
                    Text(NavPeek95.DETAILS, color = Color(NavLink141.color(TC.accent.toArgb().toLong() and 0xFFFFFFFFL, TC.panel.toArgb().toLong() and 0xFFFFFFFFL, Panels135.sheet(TC.panel, stop).alpha, DayNight126.day == false || (DayNight126.day == null && Panels135.night()))),   /* vc141: >=4.5:1 on the sheet as drawn */ fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
                        .clickable { if (armed) armed = false else onStop(SheetStop.HALF) }.testTag("nav:details"))
                    // 0.6.90 #6: the ETA line no longer gives way to Routing… / a status line; both show (ETA wraps to 2 lines at large font).
                    if (busy) Text(if (offRoute) NavText.OFF_REROUTE else if (ModeEta.rerouting(r)) ModeEta.REROUTING else NavText.ROUTING, color = if (offRoute) TC.warn else Dim, fontSize = 16.sp, maxLines = 1, modifier = Modifier.testTag("nav:busy"))   // 0.6.61: a reroute no longer hides Off route
                    else if (status != null) Text(status, color = Color(0xFFFFE082), fontSize = 16.sp, maxLines = 2, modifier = Modifier.testTag("nav:status"))
                    if (ok && offRoute && !busy) Text("Off route", color = TC.warn, fontSize = 16.sp, maxLines = 1) }
                EndTwoTap(armed, { val now = System.currentTimeMillis(); when (EndTap.tap(armed, now - armedAt)) { EndTap.Act.END -> { armed = false; onEnd() }; EndTap.Act.ARM -> { armed = true; armedAt = now }; EndTap.Act.IGNORE -> {} } }, { armed = false }, armedAt) }
            if (stop != SheetStop.PEEK) {
                // 0.6.90 #8: route panel header: hazmat / alternates lines + a 48dp close X (X, swipe down and Back all return to PEEK)
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).testTag("nav:route-panel"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (r != null && RoadOnly.isRoad(r)) Text(androidx.compose.ui.text.buildAnnotatedString { if (offRoute && !busy) withStyle(androidx.compose.ui.text.SpanStyle(color = TC.warn)) { append("Off route · ") }   // 0.6.63: status_warn_fg
                            append(NavSpec.peekSub(r!!, p, nowMs)) }, color = Color(Eta142.color(TC.eta.toArgb().toLong() and 0xFFFFFFFFL, TC.panel.toArgb().toLong() and 0xFFFFFFFFL, Panels135.sheet(TC.panel, stop).alpha, DayNight126.day == false || (DayNight126.day == null && Panels135.night()))), fontSize = 16.sp, fontFamily = TC.dataFont, maxLines = 2, modifier = Modifier.testTag("nav:eta").padding(top = 4.dp))   // 0.6.95: ETA lives in the HALF header
                        info.forEach { Text(it, color = Dim, fontSize = 16.sp, maxLines = 2, modifier = Modifier.testTag("nav:route-info")) }
                        hazmat?.invoke() }   // vc123 (4/4) S-1: "Hazmat: on/off" toggle in the guidance route sheet
                    VoiceCycleButton126()   // vc126c item 3 A: one-button voice cycle (long-press = mode list)
                    Box(Modifier.size(48.dp).clickable { onStop(NavSpec.close(stop)) }.semantics { contentDescription = NavSpec.CLOSE_CD }.testTag("nav:route-close"),
                        contentAlignment = Alignment.Center) { Text("\u2715", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold) } }
                HorizontalDivider(color = TC.rule)
                val steps = r?.takeIf { RoadOnly.isRoad(it) }?.steps.orEmpty(); val from = ((p?.stepIndex ?: -1) + 1).coerceAtLeast(0)
                var pastOpen by remember { mutableStateOf(false) }   // vc126c §3: past steps collapsed as "✓ n done"
                val shown = if (stop == SheetStop.HALF) steps.withIndex().drop(from).take(NavSpec.HALF_STEPS) else steps.withIndex().filter { pastOpen || it.index >= from }
                val curView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                LaunchedEffect(from, stop) { if (stop != SheetStop.PEEK) runCatching { curView.bringIntoView() } }   // vc132: current row fully in view below the trip header
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    if (stop != SheetStop.HALF && from > 0) DoneRow126(Direction126.past(from), Ink, pastOpen) { pastOpen = !pastOpen }
                    shown.forEach { (i, s) -> val pa = if (i < from) Direction126.PAST_ALPHA else 1f; Row(Modifier.fillMaxWidth().heightIn(min = NavSpec.ROW_DP.dp).clickable { onPreview(i) }.then(if (i == from) Modifier.bringIntoViewRequester(curView) else Modifier).padding(horizontal = 16.dp).testTag("nav:step:$i"),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(NavSpec.arrow(s.text), color = if (i == from) TC.accent else Dim, fontSize = 24.sp, modifier = Modifier.width(44.dp))
                        Column(Modifier.weight(1f)) { val st = ShotOverride.stepText(Nav.startKm(r!!, i), s.text, NavDest.kmLeft(r, i))
                            Sheet133.exit(st)?.let { ExitBadge132(it, BadgeSize.STANDALONE) }   // vc133 EE-3: every sheet row with an exit gets the big badge
                            SheetStepText132(st, Ink.copy(alpha = pa), i == from, toll = s.toll)   // 0.6.82 Saxon: wraps, row grows (heightIn); vc126c §2 shields, upcoming 16sp
                            Steps132.km(i, from, s.km, Arrive126.cardKm(r, p)).takeIf { it > 0 }?.let { Text(Us.dist(it), color = Dim.copy(alpha = pa), fontSize = 16.sp, modifier = Modifier.testTag(if (i == from) "nav:stepLive" else "nav:stepKm")) } } }
                        if (i == from && shown.any { it.index > from }) UpcomingSep126(TC.panel, Dim) else HorizontalDivider(color = TC.rule) }
                    if (failed) OutlinedButton(onRetry, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = NavSpec.BTN_DP.dp).testTag("nav:retry"),
                        shape = RoundedCornerShape(14.dp), border = BorderStroke(2.dp, TC.accent)) { Text("Retry", color = TC.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable fun Ob(t: String, tag: String, w: Float, en: Boolean = true, f: () -> Unit) = OutlinedButton(f, Modifier.weight(w).heightIn(min = NavSpec.BTN_DP.dp).testTag(tag), enabled = en,
                        shape = RoundedCornerShape(14.dp), border = BorderStroke(2.dp, TC.accent), contentPadding = PaddingValues(horizontal = NavSpec.BTN_PAD_DP.dp)) {
                        Text(t, color = TC.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
                    Ob("Hide steps", "nav:hide", 1.05f) { onStop(SheetStop.PEEK) }
                    Ob(if (fromHome) "From: Home" else "From: my location", "nav:from", 1.6f, hasHome || fromHome) { onFromHome(!fromHome) }
                    Ob("Move pin", "nav:move", 1f, f = onMovePin) }
            }
        } }   // vc143 item B
    }
}

/** Plain HTTPS GET for the speed-limit lookups. The URL carries the key: never logged, never shown. */
object SpeedLimitHttp {
    fun get(url: String): String? = runCatching { val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null } finally { c.disconnect() } }.getOrNull()
}

/** 0.6.81 #2 (Da Vinci, hearted): End is a two-tap in place. Tap 1 arms (same button, "Tap again to end"), tap 2 ends.
 *  Reverts after [ARM_MS] (draining bar), on Keep going, or on a tap elsewhere. No long-press, sound or haptics. */
object EndTap { const val ARM_MS = 5000L; const val ARMED = "Tap again to end"; const val KEEP = "Keep going"
    const val DESC = "End navigation"; const val DESC_ARMED = "Confirm end navigation"
    /** Skippy (d): the second tap counts only 300 ms..5 s after the first, so one bump can't end the trip. Too soon is ignored; later re-arms. */
    const val MIN_MS = 300L; const val MAX_MS = ARM_MS   // 0.6.82 (Skippy F-P2-4): window = the 5 s bar
    enum class Act { ARM, END, IGNORE }
    fun tap(armed: Boolean, sinceMs: Long = MIN_MS) = when { !armed -> Act.ARM; sinceMs < MIN_MS -> Act.IGNORE; sinceMs <= MAX_MS -> Act.END; else -> Act.ARM }
    /** Bar fraction left, 1 → 0 over ARM_MS. */
    fun left(elapsedMs: Long) = (1f - elapsedMs.toFloat() / ARM_MS).coerceIn(0f, 1f)
    val ERROR = Color(0xFFD55E00) }

@Composable fun EndTwoTap(armed: Boolean, onTap: () -> Unit, onDisarm: () -> Unit, armedAt: Long = 0L) {
    var left by remember { mutableStateOf(1f) }
    LaunchedEffect(armed, armedAt) { if (!armed) return@LaunchedEffect; val t0 = System.currentTimeMillis()
        while (true) { val e = System.currentTimeMillis() - t0; left = EndTap.left(e); if (e >= EndTap.ARM_MS) { onDisarm(); break }; kotlinx.coroutines.delay(50) } }
    // End sits first and keeps its place; Keep going flows beside or below it.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            OutlinedButton(onTap, Modifier.widthIn(min = NavSpec.END_W.dp).heightIn(min = NavSpec.END_H.dp).testTag("nav:end")
                .semantics { contentDescription = if (armed) EndTap.DESC_ARMED else EndTap.DESC }, shape = RoundedCornerShape(32.dp),
                border = BorderStroke(2.dp, if (armed) EndTap.ERROR else Ink),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (armed) EndTap.ERROR else TC.panel), contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(if (armed) EndTap.ARMED else "End", color = if (armed) Color.White else Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            if (armed) LinearProgressIndicator(progress = { left }, modifier = Modifier.padding(top = 4.dp).width(NavSpec.END_W.dp).height(4.dp).testTag("nav:endBar"), color = EndTap.ERROR) }
        if (armed) OutlinedButton(onDisarm, Modifier.heightIn(min = NavSpec.END_H.dp).testTag("nav:keep"), shape = RoundedCornerShape(32.dp), border = BorderStroke(2.dp, Ink)) {
            Text(EndTap.KEEP, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } }
}
