package com.skiiwa.bugout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Da Vinci layers sheet v1 (d789a13c) + v1.1 (48a272fd) + v1.2 (bc8e4ff8, mocks v1.2b) + gate decisions v3 (27b59315).
 *  Data-driven: new layers (road damage, vehicle sensors, emergency routes) are new [Tile]s. */
object LayersSheet {
    const val TILE_DP = 72; const val BTN_DP = 48; const val GAP_DP = 8; const val BLUE = 0xFF56B4E9; const val AMBER = 0xFFE69F00
    const val HANDLE_W_DP = 32; const val HANDLE_H_DP = 4; const val SWATCH_DP = 56; const val THEME_MIN_DP = 88; const val PEEK_MIN_NEXT_DP = 24; const val BADGE_DP = 8
    enum class MapType(val label: String) { DEFAULT("Default"), SATELLITE("Satellite"), TERRAIN("Terrain") }
    data class Tile(val id: String, val label: String, val safety: Boolean = false, val states: Int = 2, val icon: String = "•")
    const val TILES_PER_ROW = 2
    val ALL = Tile("all", "All of these", icon = "▦")
    val TILES = listOf(Tile("traffic", "Traffic", icon = "≡"), Tile("bld3d", "3D buildings", states = 3, icon = "▥"), Tile("mesh", "Mesh devices", icon = "△"), Tile("alerts", "Alerts & wildfires", safety = true, icon = "⚠"),
        Tile("hazmat", "Hazmat restrictions", safety = true, icon = "◆"), Tile("weather", "Weather", icon = "☁"), Tile("ev", "EV chargers", icon = "⚡"), Tile("truckstops", "Truck stops", icon = "⛟"), Tile("rest", "Rest areas", icon = "▲"),
        Tile("labels", "Street labels", icon = "Aa"), Tile("history", "Travel history", icon = "◷"), Tile("family", "Family", icon = "⁘"))
    /** v1.2 order: All of these first, then v1's order unchanged. */
    val ORDER = listOf(ALL) + TILES
    /** Hook list for later tiles (not built). */
    val HOOKS = listOf("road_damage", "vehicle_sensors", "emergency_routes", "mesh_hazards")
    /** v1.2: 2 columns portrait (fs1.5 fix; v1 said 3), 4 landscape. */
    fun columns(landscape: Boolean, @Suppress("UNUSED_PARAMETER") widthDp: Int) = if (!landscape) 2 else 4
    /** Off on a safety tile only dims its map drawing; alerts list is untouched. */
    fun mapAlpha(t: Tile, on: Boolean) = if (on) 1f else if (t.safety) 0.35f else 0f
    fun alertsListHidden(@Suppress("UNUSED_PARAMETER") t: Tile, @Suppress("UNUSED_PARAMETER") on: Boolean) = false
    /** v1.1: button at the top-end, under the top bar, 8dp below the 3D/2D toggle; hidden in PiP. */
    fun buttonTopDp(appBarBottomDp: Float, toggleDp: Float) = appBarBottomDp + toggleDp + GAP_DP
    fun showButton(pip: Boolean) = !pip
    val RIGHT_STACK = listOf("search")   // 0.6.97 (6f §3): "mesh" withdrawn
    /** v1.2 badge: any non-default layer on (defaults: map Default, traffic off, everything else as shipped). */
    fun badge(type: MapType, trafficOn: Boolean) = type != MapType.DEFAULT || trafficOn

    val B3D = listOf("Off", "Flat", "3D")
    fun b3dNext(i: Int) = (i + 1) % 3
    /** State line under each details tile; never color-only. */
    /** vc114 G1 (Saxon MUST-FIX): only these tiles change the map today (MainActivity onToggle). Every other tile is shown
     *  disabled and can never read ON until it is wired. Traffic and Family behaviour is unchanged. */
    val WIRED = setOf("traffic", "family")
    fun live(t: Tile) = t.id == "all" || t.id in WIRED
    const val NOT_YET = "Coming soon"   // vc139 item 10 copy (was "Not available yet")
    /** vc114 MF7: the ids "All of these" passes to onToggle (live tiles whose state changes); TalkBack text of a tile. */
    fun toggles(on: Map<String, Boolean>, n: Map<String, Boolean>): List<String> = TILES.filter(::live).filter { (on[it.id] ?: false) != (n[it.id] ?: false) }.map { it.id }
    fun a11y(t: Tile, state: String) = "${t.label}, $state"
    fun stateLine(t: Tile, on: Boolean, b3d: Int = 2, allRestores: Boolean = false): String = when {
        !live(t) -> NOT_YET
        t.id == "all" -> if (allRestores) "Restores your last set" else if (on) "On" else "Off"
        t.id == "bld3d" -> B3D[b3d.coerceIn(0, 2)]
        t.id == "alerts" && !on -> "Map only · alerts list stays on"
        else -> if (on) "On" else "Off" }
    /** "All of these": turn every detail layer on and remember the old set; tapping again restores it. Map type and theme untouched. */
    fun allOf(on: Map<String, Boolean>, saved: Map<String, Boolean>?): Pair<Map<String, Boolean>, Map<String, Boolean>?> =
        if (saved != null) saved to null else TILES.associate { it.id to live(it) } to TILES.associate { it.id to (on[it.id] ?: false) }

    /** gate v3 mock fix: the half sheet's height snaps to the bottom of the last whole row that fits, so no label is cut by the edge. */
    fun snapPeek(rowBottomsDp: List<Float>, availDp: Float): Float { val s = rowBottomsDp.sorted(); return s.lastOrNull { it <= availDp } ?: s.firstOrNull() ?: availDp }
    /** 0.6.89 #4: theme tiles are sized so N whole tiles fit and the next one peeks by [PEEK_NEXT_DP]. Returns (count, tileDp). */
    const val PEEK_NEXT_DP = 36f
    fun themeTiles(availDp: Float, gapDp: Float = GAP_DP.toFloat(), minDp: Float = THEME_MIN_DP.toFloat(), maxDp: Float = 136f): Pair<Int, Float> {
        val room = availDp - PEEK_NEXT_DP; val n = maxOf(1, ((room + gapDp) / (minDp + gapDp)).toInt())
        return n to ((room - gapDp * n) / n).coerceIn(minDp, maxDp) }
    /** 0.6.89 #4: the theme row opens on the current theme (selected + visible), the next tile peeking. */
    fun themeIndex(themes: List<String>, theme: String) = themes.indexOf(theme).coerceAtLeast(0)
    /** 0.6.89 #4: the sheet's visible height = whole-row peek + handle + the nav-bar inset (content never sits under the nav bar). */
    fun sheetDp(peekDp: Float, handleDp: Float, navBarDp: Float) = peekDp + handleDp + navBarDp
    /** A theme tile shows its label only when the whole tile is on screen; a partly visible tile shows the swatch only. */
    fun labelShown(startPx: Int, endPx: Int, viewStartPx: Int, viewEndPx: Int) = startPx >= viewStartPx && endPx <= viewEndPx

    /** Surface follows the theme (gate decision 1): Light = white, Night Ops = #0D0904 amber-tan, others keep their panel. */
    data class Skin(val surf: Long, val text: Long, val sec: Long, val off: Long)
    const val NIGHT_TAN = 0xFFD9B98C
    /** vc131 item 14 (Da Vinci): Day = light surface tokens; Night = dim panel #1E1F22 with muted ink (only route lines stay bright at night). */
    val DAY_SKIN = Skin(0xFFFFFFFF, 0xFF1A1A1A, 0xFF5F6368, 0xFFC4C7C5)
    val NIGHT_SKIN = Skin(0xFF1E1F22, 0xFFE3E3E3, 0xFFB0B3B8, 0xFF8E9196)
    /** 0.6.89 #5 (Da Vinci gate #6): the Light theme's panel is #1E212A, so luminance alone renders sheets dark. the stock light theme (ThemeMap.isLight) = the white skin. */
    fun isLightTheme(id: String?, name: String?) = ThemeMap.isLight(id, name)
    fun skin(night: Boolean, panelLuminance: Float, panel: Long, ink: Long, ink2: Long, light: Boolean = false, day: Boolean? = null): Skin = when {
        night -> Skin(0xFF0D0904, NIGHT_TAN, 0xB3D9B98C, 0x66D9B98C)
        day == true -> DAY_SKIN    // vc131 item 14: the sheet follows the resolved Day/Night (Auto included) with the map
        day == false -> NIGHT_SKIN
        light || panelLuminance > 0.5f -> Skin(0xFFFFFFFF, 0xFF1A1A1A, 0xFF5F6368, 0xFFC4C7C5)
        else -> Skin(panel, ink, ink2, (ink2 and 0x00FFFFFF) or 0x66000000) }
}

@Composable fun layersSkin(): LayersSheet.Skin { val cur = Themes.current; val night = cur?.let { ThemeMap.nightOps(it) } == true; val p = TC.panel
    return LayersSheet.skin(night, p.luminance(), argbOf(p), argbOf(TC.ink), argbOf(TC.ink2), LayersSheet.isLightTheme(cur?.id, cur?.name), DayNight126.day) }
/** 0.6.89 gate note: switches use the palette blue #56B4E9, never Material lavender #D0BCFF. */
@Composable fun blueSwitch(k: LayersSheet.Skin = layersSkin()) = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Color(LayersSheet.BLUE), checkedThumbColor = Color.White,
    checkedBorderColor = Color(LayersSheet.BLUE), uncheckedTrackColor = Color(k.surf), uncheckedThumbColor = Color(k.sec), uncheckedBorderColor = Color(k.sec))
private fun argbOf(c: Color): Long = c.toArgb().toLong() and 0xFFFFFFFFL

@Composable private fun CheckBadge(size: Int, modifier: Modifier) = Box(modifier.size(size.dp).background(Color(LayersSheet.BLUE), CircleShape), contentAlignment = Alignment.Center) {
    Text("✓", color = Color.White, fontSize = 16.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold) }

@Composable private fun MapPreview(m: LayersSheet.MapType, sel: Boolean, k: LayersSheet.Skin) = Box(Modifier.size(LayersSheet.TILE_DP.dp)) {
    Canvas(Modifier.matchParentSize()) { val w = size.width; val r = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())
        when (m) {
            LayersSheet.MapType.DEFAULT -> { drawRoundRect(Color(0xFFEDE9E1), cornerRadius = r); drawLine(Color.White, Offset(w * .08f, w * .33f), Offset(w * .92f, w * .25f), 5.dp.toPx()); drawLine(Color.White, Offset(w * .42f, w * .05f), Offset(w * .5f, w * .95f), 5.dp.toPx()) }
            LayersSheet.MapType.SATELLITE -> { drawRoundRect(Color(0xFF4E5B3A), cornerRadius = r); drawCircle(Color(0xFF6B7A4E), w * .2f, Offset(w * .33f, w * .42f)); drawRect(Color(0xFF7C6E58), Offset(w * .56f, w * .56f), androidx.compose.ui.geometry.Size(w * .3f, w * .25f)) }
            LayersSheet.MapType.TERRAIN -> { drawRoundRect(Color(0xFFE9E4D8), cornerRadius = r); for (i in 0 until 4) drawArc(Color(0xFF8A8F98), 200f, 140f, false, Offset(w * (.11f + i * .08f), w * (.14f + i * .08f)),
                androidx.compose.ui.geometry.Size(w * (.78f - i * .16f), w * (.78f - i * .16f)), style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx())) } } }
    Box(Modifier.matchParentSize().border(if (sel) 2.dp else 1.dp, if (sel) Color(LayersSheet.BLUE) else Color(k.off), RoundedCornerShape(12.dp)))
    if (sel) CheckBadge(20, Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp)) }

/** v1.2 sheet: drag handle, half height snapped to a whole row, drags/taps to full; one scroll; nav-bar inset at the end. [extra] keeps older controls (not moved behind more taps). */
@Composable fun LayersSheetContent(type: LayersSheet.MapType, themes: List<String>, theme: String, on: Map<String, Boolean>, onType: (LayersSheet.MapType) -> Unit,
                                   onTheme: (String) -> Unit, onToggle: (String) -> Unit, onMore: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier,
                                   halfDp: Float = 420f, fullDp: Float = 720f, startFull: Boolean = false, scrollToEnd: Boolean = false, side: Boolean = false, autoDayNight: Boolean = true, onAuto: (Boolean) -> Unit = {},
                                   swatch: (String) -> Pair<Long, Long> = { 0xFF8A8F98 to LayersSheet.BLUE }, extra: (@Composable ColumnScope.() -> Unit)? = null,
                                   bld3dOn: Boolean = false, stale: Set<String> = emptySet(), onDetail: ((String) -> Unit)? = null) {
    val k = layersSkin(); val txt = Color(k.text); val sec = Color(k.sec); val blue = Color(LayersSheet.BLUE); val d = LocalDensity.current
    var full by remember { mutableStateOf(startFull) }; var mid by remember { mutableStateOf(false) }; var midDp by remember { mutableStateOf(0f) }; var acc by remember { mutableStateOf(0f) }; val scroll = rememberScrollState()
    val rows = remember { mutableStateMapOf<Int, Float>() }; var headDp by remember { mutableStateOf(48f) }
    fun Modifier.row(i: Int) = onGloballyPositioned { rows[i] = headDp + with(d) { (it.positionInParent().y + it.size.height).toDp().value } }
    var local by remember { mutableStateOf(on) }; LaunchedEffect(on) { local = on }; var saved by remember { mutableStateOf<Map<String, Boolean>?>(null) }; var b3d by remember { mutableIntStateOf(2) }
    val navDp = with(d) { WindowInsets.navigationBars.getBottom(d).toDp().value }   // 0.6.89 #4: nav-bar inset outside the snapped peek
    val handleDp = 16f; val peek = LayersSheet.snapPeek(rows.values.toList(), halfDp - handleDp - navDp) + 8f
    if (scrollToEnd) LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    // 0.6.89 landscape v1.1: side = start side sheet (compact height), full height, no drag handle, map visible at the end.
    Column(Modifier.sheetSwallow131().then(if (side) modifier.heightIn(max = fullDp.dp).background(Color(k.surf), RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)).testTag("layers:sheet")
        else modifier.fillMaxWidth().background(Color(k.surf), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).testTag("layers:sheet")
        .then(if (full) Modifier.heightIn(max = fullDp.dp) else if (mid && midDp > 0f) Modifier.height(Layers136.midDp(midDp, handleDp, navDp, fullDp).dp) else Modifier.height(LayersSheet.sheetDp(peek, handleDp, navDp).dp)).padding(bottom = LayersBody137.bottomDp(navDp, NavBar.liveDp).dp).testTag("layers:navInset"))) {   // vc131 item 11: whole surface swallows touches + leftover scroll
        if (!side) Box(Modifier.fillMaxWidth().height(handleDp.dp).clickable { Layers136.next(full, mid).let { (f2, m2) -> full = f2; mid = m2 } }.draggable(rememberDraggableState { dy -> acc += dy }, Orientation.Vertical, onDragStarted = { acc = 0f },   // vc136 item 6: peek / mid / full
            onDragStopped = { Layers136.drag(full, mid, acc).let { (f2, m2) -> full = f2; mid = m2 } }).testTag("layers:handle"), contentAlignment = Alignment.Center) {
            Box(Modifier.size(LayersSheet.HANDLE_W_DP.dp, LayersSheet.HANDLE_H_DP.dp).background(Color(k.off), RoundedCornerShape(2.dp))) }
        // vc119: sticky header (outside the scroll) with the pinned close; the scrolled rows report their bottoms below it (peek math unchanged).
        Box(Modifier.fillMaxWidth().onGloballyPositioned { headDp = with(d) { it.size.height.toDp().value }; rows[0] = headDp }) {
            SheetHead119("Layers", txt, Color(k.surf), fontSize = 22.sp, startPad = 16, onClose = onClose) }
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).weight(1f, fill = false).padding(horizontal = 16.dp).testTag("layers:body")) {   // vc137: bounded body, content scrolls before the sheet (handle-only drag)
            BrightnessRow(k, Modifier.row(-1)); Box(Modifier.onGloballyPositioned { midDp = headDp + with(d) { (it.positionInParent().y + it.size.height).toDp().value } }) { SeeThrough135(k) }   // vc118 B1: first row, visible at HALF
            // vc130 Da Vinci 9a6a98b5 (Saxon 63d65aea): Theme header + one Day/Night button at far right, swatch strip, THEN Map type.
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).row(1), verticalAlignment = Alignment.CenterVertically) {
                Text(LayersTheme130.HEADER, color = sec, fontSize = 16.sp, maxLines = 2, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .semantics { heading() }.testTag("layers:themeRow").wrapContentHeight(Alignment.CenterVertically))
                DayNightToggle130(k) }
            ThemeStrip130(themes, theme, k, onTheme, swatch, Modifier.row(2))
            Div126(k); OutlineRow143(Color(k.text)); Div126(k)   // vc143 item B: outline setting (below the theme strip so the theme row stays one short swipe away, LayersSwipe138)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).row(3), verticalAlignment = Alignment.CenterVertically) {   // vc126c: one compact cycle button
                Text("Map type", color = sec, fontSize = 16.sp, modifier = Modifier.weight(1f)); MapTypeCycle126(type, k, txt, onType) }
            Div126(k)
            MapDetailsChips131(local, b3d, k, { local = it }, onToggle, { b3d = LayersSheet.b3dNext(b3d) }, Modifier.row(4).padding(bottom = 8.dp), bld3dOn, stale, onDetail)   // vc131 item 12: compact chips (Da Vinci 5bf0b2e6 + db80f90e, Saxon 7f4754e6)
            extra?.let { Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).background(Color(0xFF1A1F27), RoundedCornerShape(12.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = it) }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onMore).testTag("layers:more"), verticalAlignment = Alignment.CenterVertically) {
                Text("More layer settings", color = txt, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("›", color = txt, fontSize = 22.sp) } } } }
