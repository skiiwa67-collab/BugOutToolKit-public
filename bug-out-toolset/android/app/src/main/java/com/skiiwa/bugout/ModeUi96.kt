package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.96 (Saxon e4 T1/T2, F34): Material mode glyphs (directions_walk / directions_bike / directions_car / local_shipping,
 *  24dp viewport, Apache-2.0 Material Icons path data) replacing the emoji. Words are the Family.kt reachability words. */
object ModeIcon {
    fun material(t: TravelMode) = when (t) { TravelMode.FOOT -> "directions_walk"; TravelMode.BIKE -> "directions_bike"; TravelMode.ENGINE -> "directions_car"; TravelMode.SEMI -> "local_shipping" }
    fun path(t: TravelMode) = when (t) {
        TravelMode.FOOT -> "M13.5,5.5c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM9.8,8.9L7,23h2.1l1.8,-8 2.1,2v6h2v-7.5l-2.1,-2 0.6,-3C14.8,12 16.8,13 19,13v-2c-1.9,0 -3.5,-1 -4.3,-2.4l-1,-1.6c-0.4,-0.6 -1,-1 -1.7,-1 -0.3,0 -0.5,0.1 -0.8,0.1L6,8.3V13h2V9.6l1.8,-0.7z"
        TravelMode.BIKE -> "M15.5,5.5c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM5,12c-2.8,0 -5,2.2 -5,5s2.2,5 5,5 5,-2.2 5,-5 -2.2,-5 -5,-5zM5,20.5c-1.9,0 -3.5,-1.6 -3.5,-3.5s1.6,-3.5 3.5,-3.5 3.5,1.6 3.5,3.5 -1.6,3.5 -3.5,3.5zM10.8,10.5l2.4,-2.4 0.8,0.8c1.3,1.3 3,2.1 5.1,2.1V9c-1.5,0 -2.7,-0.6 -3.6,-1.5l-1.9,-1.9c-0.5,-0.4 -1,-0.6 -1.6,-0.6s-1.1,0.2 -1.4,0.6L7.8,8.4c-0.4,0.4 -0.6,0.9 -0.6,1.4 0,0.6 0.2,1.1 0.6,1.4L11,14v5h2v-6.2l-2.2,-2.3zM19,12c-2.8,0 -5,2.2 -5,5s2.2,5 5,5 5,-2.2 5,-5 -2.2,-5 -5,-5zM19,20.5c-1.9,0 -3.5,-1.6 -3.5,-3.5s1.6,-3.5 3.5,-3.5 3.5,1.6 3.5,3.5 -1.6,3.5 -3.5,3.5z"
        TravelMode.ENGINE -> "M18.92,6.01C18.72,5.42 18.16,5 17.5,5h-11c-0.66,0 -1.21,0.42 -1.42,1.01L3,12v8c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-1h12v1c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-8l-2.08,-5.99zM6.5,16c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,13 6.5,13s1.5,0.67 1.5,1.5S7.33,16 6.5,16zM17.5,16c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM5,11l1.5,-4.5h11L19,11H5z"
        TravelMode.SEMI -> "M20,8h-3V4H3c-1.1,0 -2,0.9 -2,2v11h2c0,1.66 1.34,3 3,3s3,-1.34 3,-3h6c0,1.66 1.34,3 3,3s3,-1.34 3,-3h2v-5l-3,-4zM6,18.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM19.5,9.5l1.96,2.5H17V9.5h2.5zM18,18.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z" }
    /** "On foot", "By bike", "By car", "By semi" (Family.kt "Not reachable on foot / by bike / by car / by semi"). */
    fun words(t: TravelMode) = when (t) { TravelMode.FOOT -> "On foot"; TravelMode.BIKE -> "By bike"; TravelMode.ENGINE -> "By car"; TravelMode.SEMI -> "By semi" }
    private val cache = HashMap<TravelMode, ImageVector>()
    fun vector(t: TravelMode): ImageVector = cache.getOrPut(t) { ImageVector.Builder(material(t), 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(path(t)), fill = SolidColor(Color.Black)).build() }
}

/** F34: browse-only mode badge on the magnifier. Not a target of its own (taps go to the magnifier / map); rect in KeepOut.rects. */
object ModeBadge {
    const val KEY = "modeBadge"
    const val SIZE_DP = 24f; const val KEYLINE_DP = 1.5f; const val GLYPH_DP = 18f
    /** badge centre sits 28dp from the magnifier centre at 45 degrees toward top-end */
    const val CENTER_DP = 28f; const val MAX_OVERLAP_DP = 8f
    val OFFSET_DP: Float = (CENTER_DP / kotlin.math.sqrt(2.0)).toFloat()
    fun show(navActive: Boolean) = !navActive
    fun cd(t: TravelMode) = "Search · " + ModeIcon.words(t)
    data class R(val l: Float, val t: Float, val r: Float, val b: Float) { fun hits(o: R) = l < o.r && o.l < r && t < o.b && o.t < b }
    /** Badge rect (dp) for a round magnifier of [size] dp whose top-left is ([x], [y]). */
    fun rect(x: Float, y: Float, size: Float = MapButtons.BTN_DP): R { val cx = x + size / 2 + OFFSET_DP; val cy = y + size / 2 - OFFSET_DP; val h = SIZE_DP / 2
        return R(cx - h, cy - h, cx + h, cy + h) }
    /** How deep the badge circle reaches into the magnifier circle (dp). */
    fun overlapDp(size: Float = MapButtons.BTN_DP) = size / 2 + SIZE_DP / 2 - CENTER_DP
}

/** Search "Travel mode" row state, published by App() (the selector moved here from the old mode pill / MapSheet.MODE). */
object ModeRow {
    var current by mutableStateOf<TravelMode?>(null)
    var onPick: (TravelMode) -> Unit = {}
    const val MIN_DP = 56; const val ICON_DP = 24; const val LABEL_SP = 16
    fun label(t: TravelMode) = t.name0
    fun cd(t: TravelMode, sel: Boolean) = ModeIcon.words(t) + if (sel) ", selected" else ""
}

@Composable fun ModeIcon(mode: TravelMode, sizeDp: Float, modifier: Modifier = Modifier, tint: Color = Color.Black) =
    Icon(ModeIcon.vector(mode), null, modifier.size(sizeDp.dp).testTag("mode:icon:" + mode.name), tint = tint)

/** F34 badge, drawn inside a 48dp magnifier box (BoxScope), offset to its top-end. No click handler, no semantics of its own. */
@Composable fun BoxScope.ModeBadge96(mode: TravelMode) = Box(Modifier.align(Alignment.Center).offset(ModeBadge.OFFSET_DP.dp, (-ModeBadge.OFFSET_DP).dp).size(ModeBadge.SIZE_DP.dp)
    .background(Color.White, CircleShape).border(ModeBadge.KEYLINE_DP.dp, Color.Black, CircleShape).keepOut(ModeBadge.KEY).testTag("map:modeBadge"), contentAlignment = Alignment.Center) {
    ModeIcon(mode, ModeBadge.GLYPH_DP) }

/** T1: segmented "Travel mode" row from TravelMode.entries; 24dp icon over a 16sp label, >= 56dp; selected = blue outline + fill + bold + check. */
@Composable fun ModeRow96(current: TravelMode, ink: Color, off: Color, onPick: (TravelMode) -> Unit) = Column(Modifier.fillMaxWidth().testTag("search:modeRow")) {
    val blue = Color(SearchScreen.BLUE)
    Text("Travel mode", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TravelMode.entries.forEach { t -> val on = t == current; val sh = RoundedCornerShape(12.dp)
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = ModeRow.MIN_DP.dp).background(if (on) blue.copy(alpha = 0.16f) else Color.Transparent, sh)
                .border(if (on) 2.dp else 1.dp, if (on) blue else off, sh).selectable(selected = on, role = Role.Tab, onClick = { onPick(t) })
                .semantics(mergeDescendants = true) { contentDescription = ModeRow.cd(t, on) }.testTag("search:mode:" + t.name)) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ModeIcon(t, ModeRow.ICON_DP.toFloat(), tint = ink)
                    Text(ModeRow.label(t), color = ink, fontSize = ModeRow.LABEL_SP.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center) }
                if (on) Text("✓", color = blue, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 4.dp).testTag("search:modeCheck")) } } } }

/** F37: TruckModeChips are the first FlowRow item (top-end, widthIn(max = 360.dp)), start-side of the right stack / 3D column, in browse and nav. */
object ModeChips {
    const val MAX_W_DP = 360f
    const val END_PAD_DP = Browse3d.END_DP + Nav3d.TOGGLE_HIT_DP + 8
    fun semi(navActive: Boolean, navMode: TravelMode, tier: TravelMode) = (navActive && navMode == TravelMode.SEMI) || (!navActive && tier == TravelMode.SEMI)
    /** Without the app bar (nav / drill) the chips start at the right stack's top: under card + notices in portrait nav, else under the top chrome. */
    fun stackTopDp(navCard: Boolean, chromeBottomDp: Float, cardDp: Float, noticeDp: Float): Float =
        if (navCard) D95.navPadTopDp(chromeBottomDp, cardDp) + noticeDp else chromeBottomDp + Browse3d.GAP_DP
    /** Chip band (dp, window coordinates) for a window [w] wide: never wider than 360dp, ends END_PAD_DP before the edge. */
    fun bandDp(w: Float, startPadDp: Float = 8f): Pair<Float, Float> { val r = w - END_PAD_DP; return maxOf(startPadDp, r - MAX_W_DP) to r }
}

/** e4 T2 + F35 + e5 call (1) + F46: the ONE ETA text ladder and the mode icon that rides with it.
 *  The icon is the mode the shown route was computed with ([RoadRoute.mode]), never the picked mode, so a mid-nav mode
 *  change never pairs the new icon with the old ETA; "Rerouting…" shows until the new route arrives. */
object ModeEta {
    const val REROUTING = "Rerouting…"
    const val GAP_DP = 6f
    data class V(val mode: TravelMode?, val rerouting: Boolean)
    fun of(route: RoadRoute?, picked: TravelMode?): V = V(route?.mode, route?.mode != null && picked != null && route.mode != picked)
    /** The shown route vs the mode picked in Search ([ModeRow.current], = tier = navMode). */
    fun rerouting(route: RoadRoute?) = of(route, ModeRow.current).rerouting
    /** ETA chips: icon at 1.125x the text size, never under 18dp (18dp next to 16sp, 20dp next to 18sp). */
    fun iconDp(textSp: Float, fontScale: Float) = maxOf(18f, 1.125f * textSp * fontScale)
    /** Turn card: max(24, 24·sqrt(fs)) dp. */
    fun cardIconDp(fontScale: Float) = maxOf(24f, 24f * kotlin.math.sqrt(fontScale))
    /** F46: a token never splits (the clock, the duration, the distance): its inner spaces become NBSP. */
    fun tok(s: String) = s.trim().replace(' ', NavChrome.NBSP)
    /** Ladder, longest first: full -> drop miles -> drop "ETA" -> 2 lines at " · " (last; clock and duration never drop). */
    fun forms(clock: String, dur: String, dist: String?): List<String> = listOfNotNull(
        dist?.let { "ETA ${tok(clock)} · ${tok(dur)} · ${tok(it)}" }, "ETA ${tok(clock)} · ${tok(dur)}", "${tok(clock)} · ${tok(dur)}", wrap(clock, dur))
    fun wrap(clock: String, dur: String) = "${tok(clock)}${NavChrome.NBSP}·\n${tok(dur)}"
    fun forms(r: RoadRoute, p: Nav.Progress?, nowMs: Long): List<String> { val (km, min) = NavSpec.remaining(r, p)
        return forms(NavSpec.clock(nowMs, min), Eta.fmt(min), Us.dist(km)) }
    /** First one-line form that fits [availPx]; else the 2-line form. */
    fun pick(forms: List<String>, availPx: Float, width: (String) -> Float) = forms.dropLast(1).firstOrNull { width(it) <= availPx } ?: forms.last()
    fun cd(clock: String, dur: String, mode: TravelMode?) = "Arrival $clock, $dur" + (mode?.let { ", " + ModeIcon.words(it).lowercase() } ?: "")
    fun cd(r: RoadRoute, p: Nav.Progress?, nowMs: Long): String { val (_, min) = NavSpec.remaining(r, p); return cd(NavSpec.clock(nowMs, min), Eta.fmt(min), r.mode) }
}

/** Icon + measured ETA text (ladder above). [availDp] = the whole row width the parent gives. */
@Composable fun EtaRow96(r: RoadRoute, p: Nav.Progress?, nowMs: Long, sp: Float, color: Color, availDp: Float, bold: Boolean = true, modifier: Modifier = Modifier) {
    val tm = androidx.compose.ui.text.rememberTextMeasurer(); val d = androidx.compose.ui.platform.LocalDensity.current
    val st = androidx.compose.ui.text.TextStyle(fontSize = sp.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = TC.dataFont)
    val ic = r.mode?.let { ModeEta.iconDp(sp, d.fontScale) } ?: 0f
    val forms = ModeEta.forms(r, p, nowMs)
    val t = ModeEta.pick(forms, (availDp - (if (ic > 0f) ic + ModeEta.GAP_DP else 0f)) * d.density) { tm.measure(it, st, softWrap = false, maxLines = 1).size.width.toFloat() }
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = ModeEta.cd(r, p, nowMs) }.testTag("eta:row"), verticalAlignment = Alignment.CenterVertically) {
        r.mode?.let { ModeIcon(it, ic, tint = color); Spacer(Modifier.width(ModeEta.GAP_DP.dp)) }
        Text(t, color = color, style = st, maxLines = 2, modifier = Modifier.testTag("eta:text")) } }
