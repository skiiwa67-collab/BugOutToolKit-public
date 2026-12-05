package com.skiiwa.bugout

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.launch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily

/** 0.6.86 live wiring for the Da Vinci modules: full-screen Search and Mesh groups, the shot hook (debug only), sample data (neutral places only). */
object Wire86 {
    /** 0.6.86: debug-only solid sample ground for shot86 captures; a no-op in release and outside sample mode. */
    fun backdrop(night: Boolean): Modifier = if (BuildConfig.DEBUG && sample) Modifier.background(if (night) Color(0xFF0B0D12) else Color(0xFFE2DFDA)) else Modifier

    var open by mutableStateOf<String?>(null)
    var sample = false   // debug shot hook only: neutral sample data
    /** 0.6.89 #10: these shot86 names drive the real nav screen (map rendered) instead of the solid-ground mock. */
    val REAL_NAV = setOf("nav", "nav3d")
    const val REAL_NAV_LABEL = "Test destination (TEST)"
    var realNav by mutableStateOf<String?>(null)
    const val FADE_DP = 56
    /** Batch-2 outline for chips and buttons: #8A8F98 in Light (and other non-night themes), amber at 60% in Night Ops. */
    fun outlineArgb(night: Boolean): Long = if (night) 0x99FFB300 else 0xFF8A8F98
    /** 0.6.89: overlays that become a start side sheet in compact height (map stays visible at the end). */
    val SIDE = setOf("search", "searchmenu", "mesh", "layers", "layersfull", "hazmat", "altroutes")
    val SHOTS = setOf("search", "searchmenu", "mesh", "nav", "arrived", "layers", "layersfull", "devgps", "nav3d", "hazmat", "altroutes")
    var meshOn by mutableStateOf(mapOf<String, Boolean>())
    fun eta(min: Double?): String? = min?.let { NavSpec.clock(System.currentTimeMillis(), it) }   // 0.6.91 B2: same clock + rounding as the sheet
}

/** 0.6.89 landscape v1.1: compact height = start side sheet in the window (no Dialog), map visible at the end; Back closes. */
@Composable fun SideFull(onClose: () -> Unit, bg: Color, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) { androidx.activity.compose.BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) { Column(sideOrBottom(true, 0.dp).fillMaxHeight().background(bg, RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
        .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(12.dp).testTag("side:sheet"), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) } }

@Composable private fun FullScreen(onClose: () -> Unit, bottomFade: Boolean = false, bg: Color = TC.panel, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) = if (compactHeight()) SideFull(onClose, bg, scroll, content = content) else Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { Box(Modifier.fillMaxSize().background(bg)) {
    Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.safeDrawing).then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    DemoData.Marker(Wire86.sample || Fakes.on(), Modifier.align(Alignment.TopCenter).padding(top = 4.dp))   // 0.6.89 #9: visible debug label (debug source set only)
    if (bottomFade) Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).fillMaxWidth().height(Wire86.FADE_DP.dp).testTag("search:fade")
        .background(Brush.verticalGradient(listOf(Color.Transparent, bg)))) } }   // batch-2: visible bottom scroll fade

/** vc115 F: what the search screen needs from the map: the fix (F2 Nearest), pin store revision and the route / recenter actions. */
class SearchHooks(val me: LatLon? = null, val fixMs: Long? = null, val pinRev: Int = 0, val onRoute: (String, LatLon) -> Unit = { _, _ -> }, val onRecenter: () -> Unit = {}, val onPinsChanged: () -> Unit = {}, val onSlot: (Place) -> Unit = {})
@Composable fun Wire86Overlays(slots: SearchScreen.Slots = SearchScreen.Slots(), hooks: SearchHooks = SearchHooks(), onPlaces: () -> Unit) { when (Wire86.open) {
    "search", "searchmenu" -> FullScreen({ Wire86.open = null }, bottomFade = true, bg = Color(layersSkin().surf), scroll = false) { SearchV11(slots, onPlaces, hooks) }
    "mesh" -> FullScreen({ Wire86.open = null }) { val ds = if (Wire86.sample) DemoData.MESH else emptyList()
        SheetHead119("Mesh devices", TC.ink, TC.panel, fontSize = 20.sp, startPad = 0) { Wire86.open = null }   // vc119: pinned close
        if (ds.isEmpty()) Text("No mesh devices heard yet.", color = TC.ink2, fontSize = 16.sp)
        FadeRow { items(MeshGroups.chips(ds)) { Chip86(it) {} } }
        MeshGroups.groups(ds).forEach { (c, list) -> var open by remember(c) { mutableStateOf(MeshGroups.expandedByDefault(c)) }; val shown = Wire86.meshOn[c] ?: true
            MeshGroupRow(c, list.size, shown, open, { open = !open }, { Wire86.meshOn = Wire86.meshOn + (c to !shown) })
            if (open) list.forEach { Text(MeshGroups.label(it), color = TC.ink, fontSize = 16.sp, modifier = Modifier.padding(start = 40.dp, top = 4.dp, bottom = 4.dp)) } } }
    "devgps" -> FullScreen({ Wire86.open = null }) { DevGpsPanel() }
    "hazmat" -> Box(Modifier.fillMaxSize()) { val c = compactHeight(); androidx.activity.compose.BackHandler { Wire86.open = null }   // 0.6.89: in the window over the live (public, shot) map; compact = start side sheet
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).padding(top = 8.dp)) {
            HazmatNavChip({}, Modifier.padding(start = 8.dp).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)).then(if (c) Modifier.padding(start = SideSheet.widthDp(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()).dp) else Modifier)) }
        val t = DemoData.HAZ; val st = Hazmat.State.NOT_VERIFIED; HazmatSheet(t.on, st, Hazmat.caveats(st, t, false), {}, { Wire86.open = null }, sideOrBottom(c, 0.dp)) }
    "layers", "layersfull" -> Box(Modifier.fillMaxSize()) { val c = compactHeight(); androidx.activity.compose.BackHandler { Wire86.open = null }
        var t by remember { mutableStateOf(LayersSheet.MapType.DEFAULT) }; val th = Themes.loaded?.ok.orEmpty(); val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat(); val full = Wire86.open == "layersfull"
        key(full) { LayersSheetContent(t, th.map { it.name }, Themes.current?.name ?: "", DemoData.LAYERS, { t = it }, {}, {}, {}, { Wire86.open = null }, if (c) sideOrBottom(true, 0.dp) else Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)), halfDp = h / 2f, fullDp = h * 0.9f,
            startFull = full || c, scrollToEnd = full, side = c, swatch = { n -> th.firstOrNull { it.name == n }?.let { it.argb("panel") to it.argb("accent") } ?: (0xFF8A8F98 to LayersSheet.BLUE) }) } }
    "nav", "nav3d", "arrived", "altroutes" -> Dialog({ Wire86.open = null }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { val night = Themes.current?.let { ThemeMap.nightOps(it) } == true
        Box(Modifier.fillMaxSize().then(Wire86.backdrop(night))) {   // 0.6.86 debug shot backdrop: solid sample ground hides the live map/route
        DemoData.Marker(Wire86.sample || Fakes.on(), Modifier.align(Alignment.TopCenter).padding(top = 4.dp).zIndex(9f))   // 0.6.89 #9
        when (Wire86.open) {
        "nav" -> Shot86Nav(night)
        "nav3d" -> Shot86Nav(night, is3d = true)
        "altroutes" -> Shot87AltRoutes(night)
        else -> Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)) {
            Text(ArrivalGate.cardText(true, ArrivalGate.Zone(true), "Industrial Way"), color = TC.bannerTxt, fontSize = 18.sp, maxLines = 2, modifier = Modifier.fillMaxWidth().background(TC.banner, RoundedCornerShape(16.dp)).padding(16.dp))
            Spacer(Modifier.weight(1f)); ArrivedBar(true, { Wire86.open = null }, {}) } } } }
    else -> {} } }

/** Dev GPS scale (Settings > Developer, debug only). Battery hours only from measured drain; none yet = Measuring. */
@Composable fun DevGpsPanel() { val ctx = LocalContext.current; val pr = ctx.getSharedPreferences("gps86", 0)
    var v by remember { mutableIntStateOf(pr.getInt("scale", 50)) }; fun put(n: Int) { v = n; pr.edit().putInt("scale", n).apply() }
    Column(Modifier.fillMaxWidth().testTag("dev:gpsScale"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("GPS polling scale", color = TC.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Step86("−1") { put(DevGpsScale.step(v, -1)) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text("$v", color = TC.ink, fontSize = 40.sp, fontWeight = FontWeight.Black)
                Text(DevGpsScale.intervalText(v), color = TC.ink2, fontSize = 16.sp, modifier = Modifier.testTag("dev:interval")) }   // real interval, gray, under the readout
            Step86("+1") { put(DevGpsScale.step(v, 1)) } }
        Text(DevGpsScale.BANDS, color = TC.ink2, fontSize = 16.sp)
        Slider(v.toFloat(), { put(it.toInt()) }, valueRange = 0f..100f, steps = 9)
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(24.dp)) { (0..100 step 20).forEach { t ->   // tick labels under the ticks (every 20 so 1.5x fits)
            Text("$t", color = TC.ink2, fontSize = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.align(BiasAlignment(-1f + 2f * t / 100f, 0f))) } }
        PowerBar("Max (100)", 1f, DevGpsScale.hours(0, null, 0), false); PowerBar("Current ($v)", v / 100f, DevGpsScale.hours(0, null, 0), true); PowerBar("Saver (0)", 0f, DevGpsScale.hours(0, null, 0), false)
        Text("Live: fix rate — · accuracy — m (waiting for GPS chip data)", color = TC.ink2, fontSize = 16.sp)
        OutlinedButton(onClick = {
            runCatching { val f = java.io.File(ctx.filesDir, "gps-scale-log.csv"); if (!f.exists()) f.writeText(DevGpsScale.CSV_HEAD + "\n"); f.appendText(DevGpsScale.csvRow(v, null, android.os.Build.MODEL, System.currentTimeMillis()) + "\n") } }, modifier = Modifier.heightIn(min = 48.dp).testTag("dev:log"), border = androidx.compose.foundation.BorderStroke(1.dp, outline86())) { Text("Log this setting", fontSize = 16.sp, fontWeight = FontWeight.Bold) } } }

/** Debug-only shot composite for nav: sample maneuver, road pill, speed pill, alternates, slim bar, Re-center (neutral sample streets). */
@Composable private fun Shot86Card() = Row(Modifier.fillMaxWidth().background(TC.banner, RoundedCornerShape(16.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("↱", color = TC.bannerTxt, fontSize = 44.sp); Spacer(Modifier.width(12.dp))
        Column { Text(Us.miFt(483), color = TC.bannerTxt, fontSize = 30.sp, fontWeight = FontWeight.Bold); Text(NavChrome.keep("Turn right onto North Riverside Boulevard"), color = TC.bannerTxt, fontSize = 18.sp, maxLines = NavChrome.CARD_LINES) } }
/** 0.6.88 landscape v1.1 shot: start panel (card scrolls, End pinned, 64 dp) | map area with the cluster as one unit (>= 0.8x). */
@Composable fun Shot88Land(is3d: Boolean) { val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp; val w = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.width(Land.panelDp(w.toFloat()).dp).fillMaxHeight().testTag("land:panel")) {
            Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Shot86Card() }
            Spacer(Modifier.height(8.dp)); SlimBar(22.0, 30.0, Wire86.eta(22.0), {}, {}, endMinDp = Land.END_DP) }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            RoadPill("Park Rd", Modifier.align(Alignment.TopCenter))
            Box(Modifier.align(Alignment.BottomStart)) { ScaledCluster(true, h - Land.RESERVE_DP) { SpeedDialCluster(48.0, null, 45, false, null, false, 0.0, pitch = if (is3d) Nav3d.pitch(16.0) else null) } } } } }
@Composable fun Shot86Nav(night: Boolean, is3d: Boolean = false) { if (compactHeight()) Shot88Land(is3d) else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Shot86Card()
    val alts = AltRoutes.plan(AltRoutes.Option("main", 22.0, 30.0), listOf(AltRoutes.Option("a", 26.0, 28.0), AltRoutes.Option("b", 24.0, 33.0, hazmat = AltRoutes.Why.values().firstOrNull())), false)
    /* batch-3: alts hidden in nav (alt-routes v1) */ if (AltRoutes.drawAlts(preview = false, navOptionsOpen = false, alertProposed = false, pip = false)) alts.filter { it.show != AltRoutes.Show.HIDDEN }.forEach { AltCallout(it, night, {}, {}) }
    Spacer(Modifier.weight(1f))
    RoadPill("Park Rd", Modifier.align(Alignment.CenterHorizontally))
    Row(Modifier.anchoredAboveEndBar(EndAnchor.shot), verticalAlignment = Alignment.Bottom) { SpeedDialCluster(48.0, null, 45, false, null, false, 0.0, pitch = if (is3d) Nav3d.pitch(16.0) else null)   /* 0.6.85 dial restored (Chris 5:40 PM) */   /* v1.4: screenshot mode shows --- ---° */; Spacer(Modifier.weight(1f)) }
    SlimBar(22.0, 30.0, Wire86.eta(22.0), {}, {}, Modifier.endBarAnchor(EndAnchor.shot)) } }

/** 0.6.86 batch-1 fixes (Da Vinci soft-fail): single-line chip rows with an end fade. */
@Composable fun FadeRow(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = Box(Modifier.fillMaxWidth().testTag("chips:row")) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 24.dp), content = content)
    Row(Modifier.matchParentSize()) { Spacer(Modifier.weight(1f)); Box(Modifier.width(Wire86.FADE_DP.dp).fillMaxHeight().testTag("chips:fade")
        .background(Brush.horizontalGradient(0f to Color.Transparent, 0.55f to TC.panel.copy(alpha = 0.85f), 1f to TC.panel))) } }
@Composable fun Chip86(t: String, onClick: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).background(TC.chipBg, RoundedCornerShape(24.dp)).border(1.dp, outline86(), RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
    Text(t, color = TC.chipFg, fontSize = 16.sp, maxLines = 1, softWrap = false) }
@Composable fun Step86(t: String, onClick: () -> Unit) = Box(Modifier.size(48.dp).background(TC.chipBg, RoundedCornerShape(24.dp)).border(1.dp, outline86(), RoundedCornerShape(24.dp)).clickable(onClick = onClick).testTag("dev:step$t"), contentAlignment = Alignment.Center) {
    Text(t, color = TC.chipFg, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
/** vc116 T2/K1/K2 (Da Vinci 7e446b84 + 19af652c): Route is a filled accent pill (Night Ops: #285066, NIGHT_TAN text + 1dp outline), 12% ink overlay
 *  while pressed; disabled = outline only in k.sec, TalkBack "Route, unavailable", and its 48dp target does nothing. Colors from Search116.pill. */
val LocalTint116 = androidx.compose.runtime.compositionLocalOf<Long?> { null }
@Composable fun RouteButton(enabled: Boolean = true, onClick: () -> Unit) { val k = layersSkin(); val night = Themes.current?.let { ThemeMap.nightOps(it) } == true
    val p = Search116.pill(enabled, night, LocalTint116.current ?: k.surf, k.sec); val sh = RoundedCornerShape(24.dp); val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val down by src.collectIsPressedAsState(); val tx = Color(p.text)
    Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(sh).then(p.fill?.let { Modifier.background(Color(it), sh) } ?: Modifier).then(p.outline?.let { Modifier.border(1.dp, Color(it), sh) } ?: Modifier)
        .then(if (down) Modifier.background(tx.copy(alpha = 0.12f), sh) else Modifier).clickable(src, null, enabled = enabled, role = androidx.compose.ui.semantics.Role.Button) { onClick() }
        .semantics(mergeDescendants = true) { contentDescription = Search116.routeSays(enabled); if (!enabled) disabled() }.padding(horizontal = 16.dp).testTag("search:route"), contentAlignment = Alignment.Center) {
        Text(Search116.ROUTE, color = tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { }) } }

/** Heading readout for the speed pill (P0 pill kept; the v1.4 dial readout moves inside it). True-north course, 8-point + 3-digit degrees. */
object Heading86 { private val P = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW"); const val NONE = "--- ---°"
    fun text(deg: Double?): String { if (deg == null || deg.isNaN()) return NONE; val d = ((Math.round(deg) % 360) + 360) % 360; return "${P[(((d + 22.5) / 45).toInt()) % 8]} ${"%03d".format(d)}°" } }

@Composable fun outline86(): Color = Color(Wire86.outlineArgb(Themes.current?.let { ThemeMap.nightOps(it) } == true))

/** 0.6.86 b4 (Da Vinci): the dial group sits >= 8dp above the End bar, from the bar's measured top/height (not a fixed offset).
 *  Position only: the dial is never resized; the group is just lifted. [CARD_EM] = cap half-height of the N/E/S/W labels that ride
 *  the ring edge and grow with the font scale past the 118dp box. */
object EndAnchor { const val GAP_DP = 8f; const val CARD_EM = 0.36f
    /** One per screen (live nav, screenshot nav) so two dial groups never share a measurement. */
    class State { var barTopPx by androidx.compose.runtime.mutableStateOf(Float.NaN); var groupBottomPx by androidx.compose.runtime.mutableStateOf(Float.NaN); var groupTopPx by androidx.compose.runtime.mutableStateOf(Float.NaN) }
    val live = State(); val shot = State()
    fun overflowDp(fontScale: Float): Float = maxOf(0f, Dial.CARD_SP * CARD_EM * (fontScale - 1f))
    /** Upward lift in px: 0 when the bar is absent or already clear. */
    fun liftPx(groupBottom: Float, barTop: Float, density: Float, fontScale: Float): Float =
        if (groupBottom.isNaN() || barTop.isNaN()) 0f else maxOf(0f, groupBottom + (GAP_DP + overflowDp(fontScale)) * density - barTop)
    /** vc126b HUD-vanish fix: a bar top above the group's own top is a stale reading (PiP window / closed arrival bar) -> no lift;
     *  any lift is capped at MAX_LIFT_DP so the cluster can never be pushed off screen. */
    const val MAX_LIFT_DP = 96f
    fun liftPx(groupTop: Float, groupBottom: Float, barTop: Float, density: Float, fontScale: Float): Float =
        if (!groupTop.isNaN() && !barTop.isNaN() && barTop <= groupTop) 0f else minOf(MAX_LIFT_DP * density, liftPx(groupBottom, barTop, density, fontScale))
    fun barTopFrom(parentBottomPx: Float, barHeightPx: Float): Float = parentBottomPx - barHeightPx }
fun Modifier.endBarAnchor(s: EndAnchor.State): Modifier = this.onGloballyPositioned { val b = it.boundsInWindow(); s.barTopPx = EndAnchor.barTopFrom(b.bottom, it.size.height.toFloat()) }
@Composable fun Modifier.anchoredAboveEndBar(s: EndAnchor.State): Modifier { val d = androidx.compose.ui.platform.LocalDensity.current
    return this.onGloballyPositioned { val b = it.boundsInWindow(); s.groupBottomPx = b.bottom; s.groupTopPx = b.top }
        .offset { androidx.compose.ui.unit.IntOffset(0, -EndAnchor.liftPx(s.groupTopPx, s.groupBottomPx, s.barTopPx, d.density, d.fontScale).toInt()) } }
/** vc115 F: one section card: 12dp corners, 1dp accent border, 4dp accent bar, 12dp padding, 10dp gap, 16sp bold header in the skin ink (AT5.2 accent per surface). */
@Composable fun SecCard115(title: String, sec: MyPins.Sec, surf: Long, ink: Color, tag: String, content: @Composable ColumnScope.() -> Unit) { val ac = Color(MyPins.accent(sec, surf))
    val tint = Search116.tint(sec, surf, ink.toArgb().toLong() and 0xFFFFFFFFL); val sh = RoundedCornerShape(12.dp)   // vc116 T1: accent tint over the surface (Search116.tint)
    androidx.compose.runtime.CompositionLocalProvider(LocalTint116 provides tint) {
    Column(Modifier.fillMaxWidth().background(Color(tint), sh).border(1.dp, ac, sh).drawBehind { drawRect(ac, size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height)) }
        .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp).testTag(tag), verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold); content() } } }
/** Da Vinci search screen v1.1 (b8b203c9) as mocked in v1.1b; gate v3: fixed Home/Work/Terminal slots, parked menu Clear only. Sample places only in shots. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable fun SearchV11(live: SearchScreen.Slots, onPlaces: () -> Unit, hooks: SearchHooks = SearchHooks()) { val k = layersSkin(); val ink = Color(k.text); val ink2 = Color(k.sec); val blue = Color(SearchScreen.BLUE)
    val night = Themes.current?.let { ThemeMap.nightOps(it) } == true; val field = Color(SearchScreen.fieldArgb(night, k.surf == 0xFFFFFFFF, TC.chipBg.toArgb().toLong() and 0xFFFFFFFFL))
    var q by remember { mutableStateOf("") }; val hasFix = Wire86.sample; var parked by remember { mutableStateOf(Wire86.sample && Wire86.open == "searchmenu") }   /* 0.6.89 #9: gate shots never show a parked row */; var menu by remember { mutableStateOf(Wire86.open == "searchmenu") }
    var filters by remember { mutableStateOf(setOf(SearchScreen.FILTERS[0])) }; val slots = if (Wire86.sample) SearchScreen.Slots() else live   /* 0.6.89 #9: shots never show saved slots: "+ Add Home/Work/Terminal" */; val go = { Wire86.open = null; onPlaces() }
    // vc115 F (Da Vinci 4c16c2a4): Results / My Places / History section cards; inline hits, kept pins, live recents.
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var hits by remember { mutableStateOf<Pair<String, Pair<List<Places.Hit>, String?>>?>(null) }; var busy by remember { mutableStateOf(false) }
    var recentLive by remember { mutableStateOf<List<SearchScreen.Recent>?>(emptyList()) }
    fun find() { val qq = q.trim(); if (qq.isEmpty() || busy || Wire86.sample) return; busy = true
        scope.launch { hits = qq to kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Search122.run(ctx, qq, hooks.me, Places.mapCenter, false, pack = false).let { it.hits to it.why } }; busy = false } }
    val route = { n: String, at: LatLon -> Dots123.routing(); Wire86.open = null; hooks.onRoute(n, at) }   // vc123 (3/4) D4: Route clears the result pins
    SearchDots123(q, hits?.takeIf { it.first == q.trim() }?.second?.first?.take(MyPins.INLINE_HITS))   // vc123 (3/4): pins = the cards shown
    var pf by remember { mutableStateOf(MyPins.Filter.ALL) }; var sortWant by remember { mutableStateOf(MyPins.Sort.NEAREST) }; var rev by remember { mutableStateOf(0) }
    val sortNow = MyPins.effective(sortWant, hooks.fixMs?.let { System.currentTimeMillis() - it })   // F2: no fresh fix = Newest (the chip says so)
    val rowsAll = remember(hooks.pinRev, rev) { if (Wire86.sample) emptyList() else MyPins.rows(ctx) }
    val rows = MyPins.sort(MyPins.filter(rowsAll, pf), sortNow, hooks.me).let { r -> if (q.isBlank()) r else r.filter { it.name.contains(q.trim(), true) || it.addr.contains(q.trim(), true) } }
    LaunchedEffect(Unit) { if (!Wire86.sample) recentLive = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { if (!HistoryRepo.on(ctx)) null else when (val qp = HistoryRepo.get(ctx).let { h -> History.quickPick(false, HistoryUiState.locked(ctx), HistoryRepo.paused(ctx), h.places(), h.trips()) }) {
        is QuickPick.Items -> (qp.pinned + qp.recent).map { SearchScreen.Recent(if (it.label == "Home") "Home" else it.name, it.address ?: "", 0L, it.pinned) }; else -> emptyList() } }.getOrDefault(emptyList()) } }
    var renameAt by remember { mutableStateOf<MyPins.Row?>(null) }; var deleteAt by remember { mutableStateOf<MyPins.Row?>(null) }; val surf = k.surf
    Column(Modifier.fillMaxSize().testTag("search:panel")) {   // 0.6.89 #6: sticky field row + one LazyColumn (never clips; 2 columns when the side sheet is wide)
    Row(Modifier.fillMaxWidth().heightIn(min = SearchScreen.BAR_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clickable { Wire86.open = null }.testTag("search:back"), contentAlignment = Alignment.Center) { Text("←", color = ink, fontSize = 22.sp) }
        val fArgb = field.toArgb().toLong() and 0xFFFFFFFFL; val fInk = Color(SearchScreen.fieldInk(fArgb, k.text)); val fHint = Color(SearchScreen.fieldHint(fArgb, k.sec)); val fOl = Outline143.shadowStyle(fInk, field, 1f, 16.sp).shadow   // vc143 opt-in: search field   // vc141: inks from the fill
        TextField(q, { q = it }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("search:field").noAutofill126(), placeholder = { Text("Search here", fontSize = 16.sp, color = fHint) }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, shadow = fOl, color = fInk), shape = RoundedCornerShape(28.dp),
            colors = androidx.compose.material3.TextFieldDefaults.colors(focusedContainerColor = field, unfocusedContainerColor = field, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = fInk),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { find() }),   // vc115 F: inline hits on Search (Nominatim: no type-ahead)
            trailingIcon = if (SearchScreen.showClear(q)) ({ Box(Modifier.size(48.dp).clickable { q = "" }.testTag("search:clear"), contentAlignment = Alignment.Center) { Text("✕", color = ink, fontSize = 18.sp) } }) else null)
        Box(Modifier.size(48.dp).testTag("search:mic").semantics { contentDescription = "Voice search" }, contentAlignment = Alignment.Center) { MicIcon(ink) }
        SheetClose("Search", ink, Color(surf)) { Wire86.open = null } }   // vc119: pinned close after the mic (back ← stays left, clear ✕ stays in the field)
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { val two = compactHeight() && SideSheet.twoColumns(maxWidth.value); val lazy = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().testTag("search:lazy"), state = lazy, verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(top = 10.dp, bottom = Wire86.FADE_DP.dp)) {
    if (q.isBlank()) ModeRow.current?.let { m -> item { ModeRow96(m, ink, Color(k.off)) { ModeRow.onPick(it) } } }   // 0.6.96 T1; vc115: under the field while the query is blank
    if (parked) item { Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("search:parked"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(SearchScreen.ICON_DP.dp).background(blue, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) { Text("P", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black) }
        Spacer(Modifier.width(12.dp)); Text(DemoData.PARKED, color = ink, fontSize = 16.sp, maxLines = 3, modifier = Modifier.weight(1f)); RouteButton(Search116.routeEnabled(null, hooks.me) || Wire86.sample) { go() }
        Box { Box(Modifier.size(48.dp).clickable { menu = true }.testTag("search:parkedMenu").semantics { contentDescription = "More options" }, contentAlignment = Alignment.Center) { Text("⋮", color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            androidx.compose.material3.DropdownMenu(menu, { menu = false }) { SearchScreen.PARKED_MENU.forEach { m -> androidx.compose.material3.DropdownMenuItem({ Text(m, fontSize = 16.sp) }, { menu = false; parked = false }, Modifier.heightIn(min = 48.dp)) } } } } }
    if (q.isNotBlank()) item { SecCard115("Results", MyPins.Sec.RESULTS, surf, ink, "search:sec:results") {
        Row(Modifier.horizontalScroll(rememberScrollState()).testTag("search:filters"), horizontalArrangement = Arrangement.spacedBy(8.dp)) { SearchScreen.FILTERS.forEach { f -> val on = f in filters
            SlotChip((if (on) "✓ " else "") + f, ink, if (on) blue else Color(k.off), if (on) blue.copy(alpha = 0.16f) else Color.Transparent) { filters = SearchScreen.toggleFilter(filters, f) } } }
        val h = hits?.takeIf { it.first == q.trim() }?.second
        when { busy -> Text("Searching…", color = ink2, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp))
            h == null -> Text("Press Search to look up \"${q.trim()}\"", color = ink2, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp))
            h.first.isEmpty() -> Text(h.second ?: "No match. Try a fuller address.", color = ink, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp).testTag("search:noHits"))
            else -> h.first.take(MyPins.INLINE_HITS).forEachIndexed { i, hit -> ResultCard123(i, hit, surf, 0, true) { Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (i < Dots123.shown.size) 52.dp else 0.dp).testTag("search:hit"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(hit.place.name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2); Text(listOfNotNull(hit.line.takeIf { it.isNotBlank() }, hit.meters?.let { MyPins.dist(it) }).joinToString(" · "), color = ink2, fontSize = 16.sp, maxLines = 2) }
                RouteButton { route(hit.place.name, hit.place.at) } } } } }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { go() }.testTag("search:allResults"), verticalAlignment = Alignment.CenterVertically) {
            Text("See all results for \"${q.trim()}\"", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("›", color = ink, fontSize = 22.sp) }
        ModeRow.current?.let { m -> ModeRow96(m, ink, Color(k.off)) { ModeRow.onPick(it) } } } }
    item { SecCard115("My Places", MyPins.Sec.PLACES, surf, ink, "search:sec:places") {
        Row(Modifier.horizontalScroll(rememberScrollState()).testTag("search:pinFilters"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Search116.pinFilters(rowsAll).forEach { f -> val on = f == pf; SlotChip((if (on) "✓ " else "") + f.text, ink, if (on) blue else Color(k.off), if (on) blue.copy(alpha = 0.16f) else Color.Transparent) { pf = f } }
            SlotChip("Sort: " + sortNow.text, ink, Color(k.off), Color.Transparent) { sortWant = MyPins.next(sortNow) } }
        val now = System.currentTimeMillis()
        if (rows.isEmpty()) Text(if (rowsAll.isEmpty()) "No pins or saved places yet" else "Nothing here yet", color = ink2, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp))
        rows.forEach { r -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("search:pin"), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(r.name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2); MyPins.subline(r, hooks.me, now).takeIf { it.isNotBlank() }?.let { Text(it, color = ink2, fontSize = 16.sp, maxLines = 2) } }
            RouteButton { route(if (r.kind == MyPins.Kind.PIN) PinNotes.MY_PIN else r.name, r.at) }
            if (r.kind == MyPins.Kind.PIN) { var open by remember { mutableStateOf(false) }
                Box { Box(Modifier.size(48.dp).clickable { open = true }.semantics { contentDescription = "Pin options" }, contentAlignment = Alignment.Center) { Text("⋮", color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    androidx.compose.material3.DropdownMenu(open, { open = false }) {
                        androidx.compose.material3.DropdownMenuItem({ Text("Rename", fontSize = 16.sp) }, { open = false; renameAt = r }, Modifier.heightIn(min = 48.dp))
                        androidx.compose.material3.DropdownMenuItem({ Text("Delete", fontSize = 16.sp) }, { open = false; deleteAt = r }, Modifier.heightIn(min = 48.dp)) } } } } }
        val cs = SearchScreen.chips(slots, hasFix)
        TwoLineChips(cs.map { c -> @Composable { SlotChip(c.text, ink, Color(k.off), Color.Transparent) { Search116.slotPlace(c, HomeStore.get(ctx), Places.load(ctx))?.takeIf { !Wire86.sample }?.let { Wire86.open = null; hooks.onSlot(it) } ?: go() } } }, { SlotChip(SearchScreen.allSaved(SearchScreen.savedCount(slots)), ink, Color(k.off), field) { go() } })
        Row(Modifier.fillMaxWidth().heightIn(min = SearchScreen.ROW_DP.dp).testTag("search:current"), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clickable { Wire86.open = null; hooks.onRecenter() }.testTag("search:here").semantics { contentDescription = "Use current location" }, contentAlignment = Alignment.Center) { Text("📍", color = blue, fontSize = 26.sp) }; Spacer(Modifier.width(4.dp))   // 0.6.89: 48dp target
            Text("Use current location", color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f).clickable { Wire86.open = null; hooks.onRecenter() })   // vc115 S1: recenters like the rose
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clickable { go() }.padding(horizontal = 8.dp).testTag("search:save"), contentAlignment = Alignment.Center) { Text("Save", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
        Text("Saved lists", color = ink2, fontSize = 16.sp); (if (Wire86.sample) DemoData.LISTS else emptyList()).let { ls -> if (two) ls.chunked(2) else ls.map { listOf(it) } }.forEach { pr -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { pr.forEach { l -> Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { go() }.testTag("search:list:${l.name}"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) { Text(SearchScreen.listTitle(l), color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold); SearchScreen.hours(l.open, l.closes)?.let { Text(it, color = ink2, fontSize = 16.sp) } }
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Text("⌄", color = ink, fontSize = 22.sp) } } } }; if (two && pr.size == 1) Spacer(Modifier.weight(1f)) } } } }
    item { SecCard115("History", MyPins.Sec.HISTORY, surf, ink, "search:sec:history") {
        Text("Recent", color = ink2, fontSize = 16.sp, modifier = Modifier.testTag("search:recentHdr")); val rs = if (Wire86.sample) SearchScreen.recentRows(DemoData.RECENTS, true) else recentLive?.let { SearchScreen.recentRows(it, true) }
        if (rs == null) Row(Modifier.fillMaxWidth().heightIn(min = SearchScreen.ROW_DP.dp), verticalAlignment = Alignment.CenterVertically) { Text(SearchScreen.HISTORY_OFF, color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
            OutlinedButton({ go() }, Modifier.heightIn(min = 48.dp).testTag("search:historyOn"), border = androidx.compose.foundation.BorderStroke(1.dp, outline86())) { Text(SearchScreen.TURN_ON, fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
        else if (rs.isEmpty()) Text("No recent trips yet", color = ink2, fontSize = 16.sp)
        else (if (two) rs.chunked(2) else rs.map { listOf(it) }).forEach { pr -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { pr.forEach { Box(Modifier.weight(1f).clickable { q = it.name; find() }) { SearchRecentRow(it, { q = it.name; find() }, ink, ink2) } }; if (two && pr.size == 1) Spacer(Modifier.weight(1f)) } }   // vc115 S5: a recent seeds the query
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { go() }.testTag("search:seeAll"), verticalAlignment = Alignment.CenterVertically) {
            Text("See all history", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("›", color = ink, fontSize = 22.sp) } } } }
    renameAt?.let { r -> var nm by remember(r) { mutableStateOf(PinNotes.mine(ctx, r.at).name.takeIf { it != PinNotes.MY_PIN } ?: "") }
        androidx.compose.material3.AlertDialog({ renameAt = null }, confirmButton = { androidx.compose.material3.TextButton({ PinNotes.saveMine(ctx, r.at, nm, PinNotes.mine(ctx, r.at).note); renameAt = null; rev++; hooks.onPinsChanged() }) { Text("Save", fontSize = 16.sp) } },
            dismissButton = { androidx.compose.material3.TextButton({ renameAt = null }) { Text("Cancel", fontSize = 16.sp) } }, title = { Text("Rename pin", fontSize = 18.sp) },
            text = { TextField(nm, { nm = it.take(PinEdit.NAME_MAX) }, singleLine = true, placeholder = { Text(PinNotes.MY_PIN, fontSize = 16.sp) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp)) }) }   // F4: the name only; the address stays its own field
    deleteAt?.let { r -> androidx.compose.material3.AlertDialog({ deleteAt = null }, confirmButton = { androidx.compose.material3.TextButton({ MyPins.remove(ctx, r.at); deleteAt = null; rev++; hooks.onPinsChanged() }) { Text("Delete", fontSize = 16.sp) } },
        dismissButton = { androidx.compose.material3.TextButton({ deleteAt = null }) { Text("Cancel", fontSize = 16.sp) } }, title = { Text("Delete this pin?", fontSize = 18.sp) }, text = { Text(r.name, fontSize = 16.sp) }) }
    if (compactHeight() && lazy.canScrollForward) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Wire86.FADE_DP.dp).testTag("search:moreCue").background(Brush.verticalGradient(listOf(Color.Transparent, Color(k.surf))))) } } }

/** 0.6.87 alt-routes v1.2 debug shot: SAMPLE preview (labeled sample data, sample ground, "Sample Truck Stop"); callouts placed by the live collision pass. */
@Composable fun Shot87AltRoutes(night: Boolean) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val d = androidx.compose.ui.platform.LocalDensity.current; val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
    var cardTop by remember { mutableStateOf(h) }
    // 0.6.89 landscape v1.1: compact height = card in the start side panel, the sample map area is the rest (YOU never under the status bar).
    val c = compactHeight(); val x0 = if (c) SideSheet.widthDp(w / d.density) * d.density else 0f; val mw = w - x0
    val topPx = WindowInsets.safeDrawing.getTop(d).toFloat()
    // 0.6.89 #7: sample geometry in the visible map area (below the top strip, above the sheet / right of the side panel); alternates bow apart so callouts can fit.
    val top = topPx + 72 * d.density; val bot = if (c) h - 24 * d.density else cardTop - 24 * d.density
    fun pt(fx: Float, fy: Float) = AltRoutes.Pt(x0 + mw * fx, top + (bot - top) * fy)
    val you = pt(0.20f, 1f); val dest = pt(0.60f, 0.06f)
    fun line(vararg f: Pair<Float, Float>) = listOf(you) + f.map { pt(it.first, it.second) } + dest
    val main = line(0.36f to 0.60f, 0.50f to 0.28f)
    val sample = listOf(AltRoutes.Option("a", 36.0, 56.3), AltRoutes.Option("b", 39.0, 61.2, tolls = true), AltRoutes.Option("c", 41.0, 64.4, highway = true))
    val mainO = AltRoutes.Option("main", 35.0, 54.7); val plan = AltRoutes.plan(mainO, sample, false)
    val paths = mapOf("a" to line(0.05f to 0.72f, 0.08f to 0.30f, 0.30f to 0.04f), "b" to line(0.52f to 0.95f, 0.80f to 0.62f, 0.78f to 0.22f), "c" to line(0.10f to 0.98f, 0.04f to 0.90f, 0.03f to 0.10f, 0.40f to 0.0f))
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        fun draw(pts: List<AltRoutes.Pt>, c: Color, wd: Float) = pts.zipWithNext { a, b -> drawLine(c, androidx.compose.ui.geometry.Offset(a.x, a.y), androidx.compose.ui.geometry.Offset(b.x, b.y), wd, androidx.compose.ui.graphics.StrokeCap.Round) }
        paths.values.forEach { draw(it, Color(AltLook.argb(night)).copy(alpha = AltLook.look(night).opacity), 6.dp.toPx()) }   // vc118 A-1
        draw(main, Color(0xFF56B4E9), 8.dp.toPx())
        drawCircle(Color(0xFF56B4E9), 10.dp.toPx(), androidx.compose.ui.geometry.Offset(you.x, you.y)); drawCircle(Color.White, 4.dp.toPx(), androidx.compose.ui.geometry.Offset(you.x, you.y))
        drawCircle(Color(0xFFE69F00), 9.dp.toPx(), androidx.compose.ui.geometry.Offset(dest.x, dest.y)) }
    AltMapLabels(main, plan.map { p -> AltRoutes.MapAlt(p.opt.id, emptyList(), p.line1, p.line2) to paths.getValue(p.opt.id) }, AltRoutes.mainTag(mainO, sample, true) != null,
        you, dest, w, h, if (c) 0f else (h - cardTop) / d.density, night, x0 / d.density, destLabel = "Sample Truck Stop") {}
    val r = RoadRoute(emptyList(), mainO.km, mainO.min, emptyList(), "sample", emptyList())
    RoutePreviewCard("Sample Truck Stop (sample data)", r, false, false, {}, { Wire86.open = null },
        sideOrBottom(c, 0.dp).onGloballyPositioned { cardTop = it.positionInParent().y }, altMain = mainO, alts = plan, altLoad = AltRoutes.Load.READY,
        profile = AltRoutes.profileLine(Truck(), true) + " (sample)")
}
