package com.skiiwa.bugout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp

/**
 * 0.6.88 Da Vinci landscape v1.1 (5edea329) + gates v3, compact height (window height < 480 dp, not orientation/device):
 * the turn card and the End/ETA bar live in a start panel (card scrolls, bar pinned at the panel bottom, so End is reachable at
 * every text size; End keeps its red and is 64 dp); the map area holds the protected speed cluster at bottom-start, moved and
 * scaled only as ONE unit (uniform graphicsLayer scale on the whole unit, never below 0.8x, behavior untouched; +N tab unchanged).
 */
object Land {
    const val COMPACT_H_DP = 480; const val PANEL_FRAC = 0.42f; const val PANEL_MIN_DP = 280f; const val PANEL_MAX_DP = 360f
    const val END_DP = 64; const val END_ARGB = 0xFF8E2A1E   // the existing End red, unchanged
    const val MIN_SCALE = 0.8f; const val MARGIN_DP = 8f
    /** 0.6.91: landscape End/ETA bar and panel clear the bottom tab row (shot: tabs covered End + ETA at fs1.0). Total bottom room = max(tab row, system inset);
     *  the tab row already includes the nav-bar inset, so only the part above the inset is added. Tabs hidden (liveDp 0) = unchanged. */
    fun tabPadDp(tabDp: Float, insetDp: Float = 0f): Float = maxOf(0f, tabDp - insetDp)
    /** Status bar + road pill + margins kept clear above the cluster in the map area. */
    const val RESERVE_DP = 96f
    /** 0.6.89 compact nav camera padding: top bar + margin above, the cluster sits beside YOU (bottom-start), so a small bottom pad. */
    const val NAV_PAD_TOP_DP = 88f; const val NAV_PAD_BOTTOM_DP = 48f
    fun compact(heightDp: Int) = heightDp in 1 until COMPACT_H_DP
    fun panelDp(widthDp: Float) = (widthDp * PANEL_FRAC).coerceIn(PANEL_MIN_DP, PANEL_MAX_DP)
    /** One uniform factor for the whole cluster: 1 if it fits, else shrink to fit, never below 0.8. */
    fun clusterScale(availDp: Float, clusterDp: Float): Float =
        if (clusterDp <= 0f || availDp <= 0f) 1f else ((availDp - 2 * MARGIN_DP) / clusterDp).coerceIn(MIN_SCALE, 1f)
}

@Composable fun compactHeight(): Boolean = Land.compact(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp)

/** Wraps the protected cluster as one unit. Off: draws it untouched. On: one even scale from the bottom-start corner. */
@Composable fun ScaledCluster(on: Boolean, availDp: Float, content: @Composable () -> Unit) {
    val t = Tablet139.roseScale   // vc139 item 7 (TL-6 / FIX-1): 1.15x on Expanded tablets, applied here, outside the locked rose files
    if (!on && t == 1f) { content(); return }
    val d = androidx.compose.ui.platform.LocalDensity.current.density; var hPx by remember { mutableIntStateOf(0) }
    val s = (if (on) Land.clusterScale(availDp, hPx / d) else 1f) * t
    Box(Modifier.onSizeChanged { hPx = it.height }.graphicsLayer { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 1f) }) { content() }
}

/** 0.6.88: landscape state for the nav screen, kept out of App() (method-size limit). */
class LandUi(val on: Boolean, val panelDp: Float, val availDp: Float) { var barPx by mutableIntStateOf(0) }
@Composable fun rememberLand(): LandUi { val c = androidx.compose.ui.platform.LocalConfiguration.current
    val on = Land.compact(c.screenHeightDp); val p = Land.panelDp(c.screenWidthDp.toFloat()); val a = c.screenHeightDp - Land.RESERVE_DP
    return remember(on, p, a) { LandUi(on, p, a) } }
@Composable private fun landInsetDp(): Float { val d = androidx.compose.ui.platform.LocalDensity.current; return WindowInsets.safeDrawing.getBottom(d) / d.density }
/** End/ETA bar placement: compact = pinned at the bottom of the start panel; otherwise the existing bottom-center bar. */
@Composable fun androidx.compose.foundation.layout.BoxScope.endBarMod(l: LandUi): Modifier = if (l.on)
    Modifier.align(androidx.compose.ui.Alignment.BottomStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Start)).padding(bottom = Land.tabPadDp(NavBar.liveDp, landInsetDp()).dp).width(l.panelDp.dp).onSizeChanged { l.barPx = it.height }
    else Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding()
/** Turn card: compact = top of the start panel, scrolls above the pinned End bar; otherwise the existing top-center banner. */
@Composable fun androidx.compose.foundation.layout.BoxScope.NavBannerSlot(l: LandUi, r: RoadRoute, p: Nav.Progress?, onTap: () -> Unit, inner: Modifier, topDp: Float? = null, below: @Composable () -> Unit = {}) {
    if (l.on) Box(Modifier.align(androidx.compose.ui.Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start)).width(l.panelDp.dp).fillMaxHeight()
            .padding(top = NavSpec.BANNER_TOP_DP.dp, bottom = with(androidx.compose.ui.platform.LocalDensity.current) { l.barPx.toDp() } + 8.dp + Land.tabPadDp(NavBar.liveDp, landInsetDp()).dp)
            .verticalScroll(androidx.compose.foundation.rememberScrollState()).testTag("land:panel")) { NavBanner(r, p, onTap, inner.then(pipHint)); below() }
    // 0.6.95 (E1): portrait card sits 8dp under the MEASURED top chrome (status inset / drill banner), notices stack under it in the same layout pass
    else Column(Modifier.align(androidx.compose.ui.Alignment.TopCenter).then(if (topDp != null) Modifier.padding(top = topDp.dp) else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).padding(top = NavSpec.BANNER_TOP_DP.dp)),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { NavBanner(r, p, onTap, inner.then(pipHint)); below() } }

/** 0.6.89 landscape v1.1 rule 2 (Da Vinci gate 0.6.88 #2): the end-side map button column, TopEnd under the top bar, browse AND nav,
 *  both orientations. 3D/2D first and never collapsed; then 48dp round Layers, Search, Mesh, 8dp apart; when the column can't fit
 *  them all, the last slot becomes "More" (⋯) holding the rest: fit = floor(avail / (48 + 8)). */
object MapButtons {
    const val BTN_DP = 48f; const val GAP_DP = 8f
    val ITEMS = listOf("Layers", "Search")   // 0.6.97 (6f §3): Mesh withdrawn, its home is Settings › Mesh › Open
    const val MORE = "More"
    /** Bottom-end space kept for Re-center (48dp + margins) in the map area. */
    const val BOTTOM_RESERVE_DP = 72f
    fun fit(availDp: Float): Int = if (availDp <= 0f) 0 else kotlin.math.floor(availDp / (BTN_DP + GAP_DP)).toInt()
    /** Buttons shown under the 3D/2D toggle, and those moved into More. At least one slot (More) always shows. */
    fun split(availDp: Float, items: List<String> = ITEMS): Pair<List<String>, List<String>> { val f = fit(availDp).coerceAtLeast(1)
        return if (items.size <= f) items to emptyList() else items.take(f - 1) to items.drop(f - 1) }
    /** Height left for the round buttons: window minus top bar, toggle and the bottom reserve. */
    fun availDp(windowDp: Float, topDp: Float): Float = windowDp - topDp - Browse3d.GAP_DP - Nav3d.TOGGLE_HIT_DP - GAP_DP - BOTTOM_RESERVE_DP
    fun icon(item: String) = when (item) { "Layers" -> "◫"; "Search" -> "⌕"; else -> "⋯" }
}

@Composable fun MapRoundButton(item: String, onClick: () -> Unit, badge: Boolean = false, mode: TravelMode? = null) = androidx.compose.foundation.layout.Box(
    Modifier.size(MapButtons.BTN_DP.dp).background(TC.chipBg, androidx.compose.foundation.shape.CircleShape).border(1.dp, TC.chipBorder, androidx.compose.foundation.shape.CircleShape)
        .clickable(onClick = onClick).semantics { contentDescription = if (mode != null) ModeBadge.cd(mode) else item }.testTag(if (item == "Layers") "layers:btn" else "map:btn:" + item.lowercase()),
    contentAlignment = androidx.compose.ui.Alignment.Center) {
    androidx.compose.material3.Text(MapButtons.icon(item), color = TC.chipIcon, fontSize = 20.sp)
    if (badge) androidx.compose.foundation.layout.Box(Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(6.dp).size(LayersSheet.BADGE_DP.dp)
        .background(androidx.compose.ui.graphics.Color(LayersSheet.BLUE), androidx.compose.foundation.shape.CircleShape).testTag("layers:badge"))
    if (mode != null) ModeBadge96(mode) }

@Composable fun MapButtonColumn(is3d: Boolean, bearingDeg: Double?, on3d: () -> Unit, availDp: Float, layersBadge: Boolean, onItem: (String) -> Unit, modifier: Modifier = Modifier, searchMode: TravelMode? = null) =
    Column(modifier.testTag("map:buttons"), horizontalAlignment = androidx.compose.ui.Alignment.End, verticalArrangement = Arrangement.spacedBy(MapButtons.GAP_DP.dp)) {
        View3dToggle(is3d, bearingDeg, on3d, Modifier.keepOut("toggle3d"))
        val (shown, more) = MapButtons.split(availDp)
        Column(Modifier.padding(end = ((Nav3d.TOGGLE_HIT_DP - MapButtons.BTN_DP) / 2).dp), verticalArrangement = Arrangement.spacedBy(MapButtons.GAP_DP.dp)) {
            shown.forEach { MapRoundButton(it, { onItem(it) }, badge = it == "Layers" && layersBadge, mode = searchMode.takeIf { _ -> it == "Search" })
                if (it == "Search") AltRoutesBtn120(false, {}) }   // vc120: Alt Routes under search in browse / preview too (no route: opens Search)
            if (more.isNotEmpty()) androidx.compose.foundation.layout.Box { var open by remember { mutableStateOf(false) }
                MapRoundButton(MapButtons.MORE, { open = true })
                androidx.compose.material3.DropdownMenu(open, { open = false }) { more.forEach { m -> androidx.compose.material3.DropdownMenuItem({ androidx.compose.material3.Text(MapButtons.icon(m) + "  " + m, fontSize = 16.sp) },
                    { open = false; onItem(m) }, Modifier.heightIn(min = 48.dp).testTag("map:more:" + m.lowercase())) } } } } }

/** Start panel surface (compact height, nav): one themed full-height card behind the turn card and the pinned End/ETA bar. */
@Composable fun androidx.compose.foundation.layout.BoxScope.StartPanelSurface(l: LandUi, topDp: androidx.compose.ui.unit.Dp) { if (!l.on) return
    androidx.compose.foundation.layout.Box(Modifier.align(androidx.compose.ui.Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Bottom))
        .padding(top = topDp).width(l.panelDp.dp).fillMaxHeight().background(TC.banner, androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 16.dp)).testTag("land:surface")) }

/** Side sheet for compact height (layers, search, mesh): start side, widthIn(max = 400dp), full height, inside safeDrawing; the map stays visible at the end. */
object SideSheet { const val MAX_DP = 400f; const val FRAC = 0.5f
    fun widthDp(windowWidthDp: Float) = minOf(MAX_DP, windowWidthDp * FRAC).coerceAtLeast(Land.PANEL_MIN_DP)
    /** Two columns when the sheet is at least this wide (search v1.1 landscape). */
    const val TWO_COL_DP = 380f
    fun twoColumns(sheetDp: Float) = sheetDp >= TWO_COL_DP }

/** 0.6.89: where a route-preview / hazmat / layers card goes. Compact height = start side panel (map stays visible at the end, card scrolls
 *  so Start / Done are never cut); otherwise the existing bottom-center card. */
@Composable fun androidx.compose.foundation.layout.BoxScope.sideOrBottom(compact: Boolean, bottomPad: androidx.compose.ui.unit.Dp): Modifier { val w = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()
    return if (compact) Modifier.align(androidx.compose.ui.Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start + WindowInsetsSides.Bottom))
        .width(SideSheet.widthDp(w).dp).testTag("land:side")
    else Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = bottomPad) }

/** 0.6.89: map camera padding in compact height, so YOU / the route sit in the visible map area (never under the panel or status bar). */
fun Land.mapPadStart(compact: Boolean, navPanel: Boolean, sideOpen: Boolean, widthDp: Float): Float = when {
    !compact -> 0f; sideOpen -> SideSheet.widthDp(widthDp); navPanel -> Land.panelDp(widthDp); else -> 0f }
