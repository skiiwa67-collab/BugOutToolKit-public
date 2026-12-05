package com.skiiwa.bugout

import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc137 (Da Vinci emergency-routing v1-b/v1-b-a + v1-c/v1-c-a): the Bug Out tab. Quiet green ring idle; sev 4 / sev 5 alert fill.
 *  UI only: it reads what AlertHub already posts / cancels (AppAlerts.kt wiring), the alert logic is unchanged. No dial path. */
object BugOut137 {
    const val TAB_LABEL = "Bug Out"   // == R.string.bug_out; TabFit95 measures this
    /** Below this text size (dp) the label is dropped and the ring alone shows (content description keeps the name). */
    const val ICON_ONLY_DP = 10f
    fun showLabel(textDp: Float) = textDp >= ICON_ONLY_DP
    enum class State { IDLE, SEV4, SEV5 }
    const val RING_DAY = 0xFF006B4F; const val RING_NIGHT = 0xFF009E73; const val RING_DP = 2; const val ALERT_RING_DP = 3
    const val SEV4 = 0xFFF0E442; const val SEV5 = 0xFFD55E00; const val OPS4 = 0xFFC9BF37; const val OPS5 = 0xFFA04600
    const val NIGHT_A = 0.85f; const val OPS_A = 0.70f; const val PULSE_LOW = 0.55f; const val PULSE_LOW_OPS = 0.70f; const val PULSE_HZ = 1f; const val PULSE_MS = 10_000L
    const val BADGE = "Alert"; const val ANNOUNCE = "Bug Out: alert, tap for routes"
    var state by mutableStateOf(State.IDLE); private set
    var since by mutableStateOf(0L); private set
    private val live = mutableMapOf<String, State>()
    /** v1-c: raise from a post (sev 5 = lethal spec, sev 4 = any other spec or a crowd TOP). Never lowers by itself. */
    fun sevOf(d: AlertDecision): State? = d.notif?.let { if (it.lethal) State.SEV5 else State.SEV4 } ?: if (d.level == AlertLevel.TOP) State.SEV4 else null
    fun onPost(d: AlertDecision, now: Long = System.currentTimeMillis()) { val s = sevOf(d) ?: return; live[d.notif?.tag ?: ("crowd:" + d.text.hashCode())] = s; raise(now) }
    /** Return-to-idle only on: sheet opened, alert cleared / expired (cancel), alert dismissed. There is no timeout path. */
    fun onCleared(tag: String) { live.remove(tag); settle() }
    fun onExpired(tag: String) = onCleared(tag)
    fun onDismiss() { live.clear(); state = State.IDLE }
    fun onSheetOpen() { live.clear(); state = State.IDLE }
    private fun raise(now: Long) { val top = if (live.values.any { it == State.SEV5 }) State.SEV5 else State.SEV4; if (top != state) { state = top; since = now } }
    private fun settle() { state = when { live.isEmpty() -> State.IDLE; live.values.any { it == State.SEV5 } -> State.SEV5; else -> State.SEV4 } }
    fun reset() { live.clear(); state = State.IDLE; since = 0L }
    /** Pulse alpha at [t] ms after the alert rose: 1 Hz sine 100% -> low, steady (100%) after 10 s or with Reduce Motion. */
    fun pulse(t: Long, reduce: Boolean, ops: Boolean): Float { if (reduce || t >= PULSE_MS || t < 0) return 1f
        val low = if (ops) PULSE_LOW_OPS else PULSE_LOW; val k = (1 + kotlin.math.cos(2 * Math.PI * PULSE_HZ * t / 1000.0)).toFloat() / 2f; return low + (1f - low) * k }
    fun fill(s: State, ops: Boolean, night: Boolean): Color? = when (s) { State.IDLE -> null
        State.SEV4 -> if (ops) Color(OPS4).copy(alpha = OPS_A) else Color(SEV4).copy(alpha = if (night) NIGHT_A else 1f)
        State.SEV5 -> if (ops) Color(OPS5).copy(alpha = OPS_A) else Color(SEV5).copy(alpha = if (night) NIGHT_A else 1f) }
    fun ring(night: Boolean) = Color(if (night) RING_NIGHT else RING_DAY)
    /** Debug-only preview (Dev Options captures); never posts a notification and never dials. */
    fun preview(s: State, now: Long = System.currentTimeMillis()) { live.clear(); if (s != State.IDLE) live["preview"] = s; state = s; since = now }
}

/** Monochrome glyph: a route line leaving a house toward an arrowhead. */
@Composable fun BugOutGlyph137(ink: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(20.dp)) { val u = size.width / 20f; val st = Stroke(1.8f * u, cap = StrokeCap.Round)
    drawPath(Path().apply { moveTo(1.5f * u, 9f * u); lineTo(5.5f * u, 5f * u); lineTo(9.5f * u, 9f * u); lineTo(9.5f * u, 14f * u); lineTo(1.5f * u, 14f * u); close() }, ink, style = st)
    drawPath(Path().apply { moveTo(9.5f * u, 12f * u); cubicTo(12f * u, 12f * u, 13f * u, 7f * u, 16.5f * u, 7f * u) }, ink, style = st)
    drawPath(Path().apply { moveTo(15f * u, 4.5f * u); lineTo(19f * u, 7f * u); lineTo(15f * u, 9.5f * u); close() }, ink) }

@Composable fun BugOutTab137(selected: Boolean, labelSp: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current; val night = SettingsColors.night(Themes.current?.file); val ops = Themes.current?.let { ThemeMap.nightOps(it) } == true
    val label = stringResource(R.string.bug_out); val st = BugOut137.state; val fill = BugOut137.fill(st, ops, night)
    val reduce = remember { LayersTheme130.reduceMotion(ctx) }
    var t by remember(st, BugOut137.since) { mutableStateOf(0L) }
    LaunchedEffect(st, BugOut137.since) { if (st == BugOut137.State.IDLE || reduce) return@LaunchedEffect
        val t0 = withFrameMillis { it }; while (t < BugOut137.PULSE_MS) { t = withFrameMillis { it } - t0 } }
    val a = if (fill == null) 1f else BugOut137.pulse(t, reduce, ops)
    val ink = if (fill != null) Color.Black else if (selected) TC.accent else TC.chipIcon
    val cd = if (fill != null) BugOut137.ANNOUNCE else label
    Column(modifier.heightIn(min = Declutter.TAB_MIN_DP.dp).clickable { BugOut137.onSheetOpen(); onClick() }.background(if (selected) TC.chipBg else Color.Transparent)
        .semantics { contentDescription = cd; if (fill != null) liveRegion = LiveRegionMode.Polite }.testTag("tab:emergency"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val ringW = if (fill != null) BugOut137.ALERT_RING_DP.dp else BugOut137.RING_DP.dp
        val ringC = if (fill != null) Color.Black else BugOut137.ring(night).copy(alpha = if (selected) 1f else 0.6f)
        Box(contentAlignment = Alignment.TopEnd) {
            Box(Modifier.size(28.dp).alpha(a).then(if (fill != null) Modifier.background(fill, CircleShape) else Modifier).border(ringW, ringC, CircleShape).testTag("bugout:ring:" + st.name.lowercase()),
                contentAlignment = Alignment.Center) { BugOutGlyph137(ink) }
            if (fill != null) Text("!", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.offset(6.dp, (-4).dp).background(fill.copy(alpha = 1f), CircleShape)
                .border(1.dp, Color.Black, CircleShape).padding(horizontal = 4.dp).testTag("bugout:badge").semantics { contentDescription = BugOut137.BADGE }) }
        if (BugOut137.showLabel(labelSp * LocalDensity.current.fontScale)) Text(label, fontSize = labelSp.sp, lineHeight = 20.sp, maxLines = 1, softWrap = false, color = if (selected) TC.accent else TC.ink2,
            fontWeight = if (fill != null) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) } }

/** vc137 (Saxon no-clutter): MapLibre logo + (i) are off the map; the map data credit lives in the arrowed pop-out beside the sat credit. */
object MapCredit137 {
    const val TEXT = "© OpenStreetMap contributors · OpenFreeMap · MapLibre"
    data class L(val label: String, val url: String)
    val LINKS = listOf(L("openstreetmap.org/copyright", "https://www.openstreetmap.org/copyright"), L("openfreemap.org", "https://openfreemap.org"), L("maplibre.org", "https://maplibre.org"))
}

@Composable fun MapCredit137() { val uri = LocalUriHandler.current
    Column(Modifier.testTag("ages:mapCredit")) { Text(MapCredit137.TEXT, color = TC.ink, fontSize = 16.sp)
        MapCredit137.LINKS.forEach { l -> Text(l.label, color = Color(0xFF8FB8D8), fontSize = 16.sp, textDecoration = TextDecoration.Underline,
            modifier = Modifier.heightIn(min = 48.dp).clickable { runCatching { uri.openUri(l.url) } }.testTag("ages:mapLink:${l.label}")) } } }

/** vc137 (Chris, Razr): the Dev Options Start / Max tilt sliders drive the pitch actually applied in 3D browse and nav.
 *  Root cause in vc136: the live camera used Nav3d.pitch(zoom) (45-60° by zoom, MainActivity Cam3d / Browse3d.pitch) and Tilt136 only fed
 *  SpeedCam127, which is off unless "Tilt with speed" is on, so nav sat at 60° (zoom 17 at low speed = PITCH_MAX).
 *  Debug: Start is the base, Max the ceiling, Nav3d's zoom curve maps between them; read live from Tilt136 state. Release: Nav3d.pitch exactly. */
object Tilt137 {
    /** vc139 (Helios): no build-type gate, so a release build applies exactly the tilt a debug build does (release sliders sit at Tilt134 30/60). */
    fun pitch(zoom: Double, start: Double = Tilt136.start, max: Double = Tilt136.max): Double {
        val base = Nav3d.pitch(zoom); if (start == Tilt134.LOW && max == Tilt134.HIGH) return base   // untouched sliders = today's curve (release always)
        val f = ((base - Nav3d.PITCH_MIN) / (Nav3d.PITCH_MAX - Nav3d.PITCH_MIN)).coerceIn(0.0, 1.0); val lo = minOf(start, max); return lo + (max - lo) * f }
}

/** vc137 (Skippy tap-steal 1): the offline-roads chip sits TopStart below the top chrome, never in the bottom-left rose cluster. */
object RoadsChip137 { const val TOP_DP = 120f; const val TOP_START = true }

/** vc137 (Chris, Razr nav repro): the Layers body clears the measured bottom tab bar (system inset included), not only the system inset,
 *  so the last row (Theme / Map details) is never behind the bar; the bounded body then scrolls. */
object LayersBody137 { fun bottomDp(navInsetDp: Float, barDp: Float) = maxOf(navInsetDp, barDp) }

/** vc137 PRIORITY (ArtPad, Android 15 fresh install): "Reading a state that was created after the snapshot was taken" from Us.metric.
 *  Global objects create their mutableStateOf in their static initializer; first touched inside composition, the state is newer than
 *  the composition snapshot. Touch every such object once in Activity.onCreate, before setContent, so their state exists first. */
object StateWarm137 {
    /** GpsHub is left out on purpose (locked; it already initialises on the main thread at its own start). */
    val OBJECTS: List<() -> Any> = listOf({ AlertMapLayer }, { Alt120 }, { AltCam134 }, { BtPair }, { BugOut137 }, { D95 }, { DayNight126 }, { DemoMode }, { Dev126 }, { Dots123 }, { EndAnchor }, { FamilyStore }, { Follow126 }, { GpsChipRoom }, { GpsLine }, { KeepOut }, { LiveTraffic126 }, { MapAttr }, { Mesh134 }, { MeshMap }, { MeshSettings128 }, { MeshUi127 }, { ModeRow }, { NavBar }, { NavVoice }, { NoticeStack }, { Panels135 }, { Peer135 }, { PipFeed }, { PipMap }, { Places }, { Resume134 }, { RouteKey }, { Sat127 }, { SatData134 }, { Search122 }, { Settings136 }, { ShotPolicy }, { SpeedCam127 }, { Start122 }, { TabFit95 }, { Themes }, { Tilt136 }, { Toast124 }, { TopHud131 }, { Tunables }, { Us }, { Weather127 }, { Why126 }, { Why132 }, { Wire86 })
    fun warm() { OBJECTS.forEach { runCatching { it() } }; Us.metric } }

/** vc137 (Chris, Razr + ArtPad): the peer pill and the pending pair text come from the one bond state. the pill wraps (never truncated),
 *  and the "Pair request sent" text clears once the bond is PAIRED (other messages, e.g. send results, still show). */
object PairMsg137 { const val PENDING = "Pair request sent"
    fun shown(bond: com.skiiwa.bugout.mesh.BondUi?, msg: String?): String? = msg?.takeUnless { bond == com.skiiwa.bugout.mesh.BondUi.PAIRED && (it.startsWith(PENDING) || it.startsWith("Pair request")) } }

/** vc137 ArtPad: "Routing is offline" hid the cause. Cause = valhalla/tiles.tar absent (fresh install; the Razr's copy was adb-pushed).
 *  The only in-app way to get it is Wi-Fi transfer from a phone that has it (Xfer128 maps group imports ext/valhalla/tiles.tar). */
object Routing137 {
    const val NO_DATA = "routing data not on this device. Get it from a nearby phone"
    const val ENGINE_FAIL = "routing engine failed to start"
    fun tilesMissing(status: String = ValhallaEngine.status) = status.startsWith("tiles missing")
}

/** vc137 ArtPad (A)+(B). (A) a theme swap called setStyle while effects still held the old Style -> MapLibre "newer style is loading"
 *  crash; now style is nulled before every setStyle and swaps are debounced (last wins). (B) the online base (no offline extract)
 *  was always OpenFreeMap liberty (light); at night it now loads OpenFreeMap dark. Offline/built-in bases were already themed. */
object StyleSwap137 {
    const val DEBOUNCE_MS = 300L
    const val DARK_URL = "https://tiles.openfreemap.org/styles/dark"
    /** vc139 (Skippy P2-3): the offline area is saved with STYLE_URL only, so with no network the night map uses that cached style
     *  (sprites + glyphs on disk) instead of an uncached dark style that would draw blank or label-less. */
    /** vc139 item 9: a dark theme pick also swaps the online base to the dark style (offline bases are themed by ThemeMap). */
    fun url(day: Boolean?, online: Boolean = true, darkTheme: Boolean = false) = if ((day == false || darkTheme) && online) DARK_URL else STYLE_URL
    const val DARK_BG = 0.2
    fun darkTheme(t: AppTheme?) = t != null && runCatching { ThemeCheck.lum(t.col("bg")) < DARK_BG }.getOrDefault(false)
    fun online(ctx: android.content.Context): Boolean = runCatching { val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.let { it.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) && it.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) } == true }.getOrDefault(false)
}

/** vc137 Razr: Night Ops has no day/night block, so cycling Day/Night/Auto changed nothing and read "Day". Disabled for such themes. */
object DayNight137 {
    const val CAPTION_OFF = "Dark theme"
    const val CD_OFF = "Day/Night not available for this theme"
    fun available(file: String?) = file != null && DayNight126.block(file, true) != null   // no day pair = dark-only
}

/** vc137: Settings > Map & Routing > Offline had no way to (re)download. Reuses the first-run path (OfflineArea.ensure) and the
 *  starter importer (MapTiles.importStarter); no new downloader. One automatic retry on failure, then a Retry button. */
object OfflineMap137 {
    const val SAVED_MS = "offline_saved_ms"; const val SAVED_BYTES = "offline_saved_bytes"
    const val ZOOM = "zoom 8–14"; const val AVG_TILE_BYTES = 25_000L
    @Volatile var lastBytes = 0L
    /** Expected size before download: tile estimate × average tile size (never coordinates). */
    fun expected(tiles: Long) = "about ${MapTiles.Status.mb(tiles * AVG_TILE_BYTES)} (~$tiles tiles)"
    fun area(label: String, mi: Double) = "DFW · ${Us.approxMi(mi)} around ${if (label == "home") "home" else "DFW center"} · $ZOOM"
    enum class Why(val text: String) { NETWORK("network"), STORAGE("storage full"), CHECKSUM("checksum"), LIMIT("area too big"), OTHER("unknown") }
    fun why(st: String) = st.lowercase().let { when { "too big" in it || "tile limit" in it -> Why.LIMIT; "space" in it || "storage" in it || "disk" in it -> Why.STORAGE
        "checksum" in it || "hash" in it || "corrupt" in it -> Why.CHECKSUM; "network" in it || "connect" in it || "timeout" in it || "host" in it || "http" in it -> Why.NETWORK; else -> Why.OTHER } }
    fun failText(part: String, bytes: Long, st: String) = "$part failed after ${MapTiles.Status.mb(bytes)} · reason: ${why(st).text}"
    fun partLine(name: String, f: java.io.File, fmt: (Long) -> String) = if (f.exists() && f.length() > 0) "$name: ${MapTiles.Status.mb(f.length())} · ${fmt(f.lastModified())}" else "$name: not on this device"
    const val DOWNLOAD = "Download full DFW map"; const val UPDATE = "Re-download / Update"; const val RETRY = "Retry download"; const val IMPORT = "Import starter roads"
    fun failed(st: String) = st.contains("error", true) || st.startsWith("Offline area too big")
    fun done(st: String) = st.contains("(complete)") || st.contains("(cached)")
    /** vc139 (Skippy P3-2): starter import succeeded only on the importer's success text; any other text is a failure. */
    fun importOk(st: String) = st.startsWith("Starter roads imported")
    /** vc139 (Skippy P1-1/P2-5): download state lives here, not in the composable, so leaving Settings keeps busy/progress and blocks a second run. */
    data class S(val busy: Boolean = false, val fails: Int = 0, val prog: String? = null, val failMsg: String? = null)
    /** Pure step. Returns the new state and whether to auto-retry (once, on the first failure only). */
    fun next(s: S, ev: OfflineArea.Ev, bytes: Long): Pair<S, Boolean> = when (ev) {
        is OfflineArea.Ev.Progress -> s.copy(busy = true, prog = ev.text) to false
        is OfflineArea.Ev.Done, is OfflineArea.Ev.Local -> S(busy = false, fails = 0, prog = ev.text) to false
        is OfflineArea.Ev.Failed -> (s.fails + 1).let { f -> s.copy(busy = false, fails = f, prog = null /* vc139 Sentinel L2: never the raw MapLibre text */, failMsg = failText("Map download", bytes, ev.text)) to (f == 1) } }
    var state by androidx.compose.runtime.mutableStateOf(S()); var tick by androidx.compose.runtime.mutableStateOf(0)
    /** Button label for the current state. */
    fun label(saved: Boolean, failedTwice: Boolean) = when { failedTwice -> RETRY; saved -> UPDATE; else -> DOWNLOAD }
    fun detail(bytes: Long, atMs: Long, fmt: (Long) -> String) = (if (bytes > 0) MapTiles.Status.mb(bytes) else "size unknown") + if (atMs > 0) " · saved " + fmt(atMs) else ""
    private val df = java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("America/Chicago") }

    @Composable fun Actions(center: LatLon, label: String, onStatus: (String) -> Unit) {
        val ctx = LocalContext.current; val prefs = remember { ctx.getSharedPreferences("bugout", 0) }
        val tick = OfflineMap137.tick
        val saved = remember(tick) { prefs.getString("offline_key", null) != null }
        val starter = remember(tick) { MapTiles.Status.of(ctx).starter.present }
        val st = state; val busy = st.busy; val fails = st.fails; val prog = st.prog; val failMsg = st.failMsg
        fun run(force: Boolean) { if (state.busy) return; state = state.copy(busy = true, failMsg = null, prog = "Starting download…"); lastBytes = 0L; val t0 = System.currentTimeMillis(); val total = OfflineArea.tiles(center, OfflineArea.miles) * AVG_TILE_BYTES
            OfflineArea.ensureEv(ctx, center, label, force) { ev -> onStatus(ev.text); val (n, retry) = next(state, ev, lastBytes); state = n
                if (ev is OfflineArea.Ev.Failed) DlHistory137.add(prefs, DlHistory137.Attempt("Map", lastBytes, total, System.currentTimeMillis() - t0, DlHistory137.net(ctx), why(ev.text).text, System.currentTimeMillis()))
                if (ev.terminal) OfflineMap137.tick++
                if (retry) run(true) } }   // one automatic retry; the old region is stopped and deleted inside ensureEv
        val fmt: (Long) -> String = { df.format(java.util.Date(it)) + " CT" }; val mi = OfflineArea.miles
        if (saved) Text("Map: " + detail(prefs.getLong(SAVED_BYTES, 0L), prefs.getLong(SAVED_MS, 0L), fmt) + " · " + area(label, mi), color = TC.ink, fontSize = 16.sp,
            modifier = Modifier.testTag("offline:savedInfo"))
        else Text("Map: not on this device · download " + expected(OfflineArea.tiles(center, mi)) + " · " + area(label, mi), color = TC.ink, fontSize = 16.sp, modifier = Modifier.testTag("offline:expected"))
        remember(tick) { listOf(partLine("Starter roads", MapTiles.starterFile(ctx), fmt), partLine("Routing graph", ValhallaEngine.tilesFile(ctx), fmt)) }
            .forEach { Text(it, color = TC.ink, fontSize = 16.sp, modifier = Modifier.testTag("offline:part")) }
        failMsg?.let { Text(it, color = Color(0xFFD55E00), fontSize = 16.sp, modifier = Modifier.testTag("offline:fail")) }
        val past = remember(tick) { DlHistory137.load(prefs) }
        if (past.isNotEmpty()) { Text("Past attempts", color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("offline:past"))
            DlHistory137.repeatSpot(past)?.let { Text(it, color = Color(0xFFD55E00), fontSize = 16.sp, modifier = Modifier.testTag("offline:repeat")) }
            past.forEach { Text(DlHistory137.line(it, fmt), color = TC.ink2, fontSize = 16.sp) } }
        androidx.compose.material3.Button({ if (fails >= 2) state = state.copy(fails = 0); run(true) }, Modifier.heightIn(min = 48.dp).testTag("offline:download"), enabled = !busy) {
            Text(label(saved, fails >= 2)) }
        prog?.let { Text(it, color = TC.ink2, fontSize = 16.sp, modifier = Modifier.testTag("offline:progress")) }
        val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
            if (u != null) { state = state.copy(prog = "Importing starter roads…"); kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val st = MapTiles.importStarter(ctx, u); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { state = state.copy(prog = st, failMsg = if (importOk(st)) state.failMsg else failText("Starter roads import", 0L, st)); OfflineMap137.tick++ } } } }
        if (!starter) androidx.compose.material3.OutlinedButton({ pick.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) },
            Modifier.heightIn(min = 48.dp).testTag("offline:importStarter")) { Text(IMPORT) }
    }
}

/** vc137: last 10 download failures, on device only (prefs). Part, bytes/total, elapsed, network type, reason, time. No coordinates, no URLs. */
object DlHistory137 {
    const val KEY = "dl_history137"; const val MAX = 10
    data class Attempt(val part: String, val bytes: Long, val total: Long, val ms: Long, val net: String, val reason: String, val at: Long)
    fun enc(a: Attempt) = listOf(a.part, a.bytes, a.total, a.ms, a.net, a.reason, a.at).joinToString("|") { it.toString().replace("|", "/").replace("\n", " ") }
    fun dec(l: String) = runCatching { val f = l.split("|"); Attempt(f[0], f[1].toLong(), f[2].toLong(), f[3].toLong(), f[4], f[5], f[6].toLong()) }.getOrNull()
    fun push(list: List<Attempt>, a: Attempt) = (listOf(a) + list).take(MAX)
    fun load(p: android.content.SharedPreferences) = p.getString(KEY, "").orEmpty().split("\n").filter { it.isNotBlank() }.mapNotNull(::dec)
    fun add(p: android.content.SharedPreferences, a: Attempt) { p.edit().putString(KEY, push(load(p), a).joinToString("\n", transform = ::enc)).apply() }
    /** Two or more failures stopping within ~1% of each other's byte offset = likely a bad chunk or server. */
    fun repeatSpot(list: List<Attempt>): String? { val b = list.map { it.bytes }.filter { it > 0 }
        val hit = b.firstOrNull { x -> b.count { y -> Math.abs(x - y) <= maxOf(x, y) * 0.01 } >= 2 } ?: return null
        return "Fails near ${MapTiles.Status.mb(hit)} repeatedly (likely a bad chunk or server)" }
    fun line(a: Attempt, fmt: (Long) -> String) = "${fmt(a.at)} · ${a.part} · ${MapTiles.Status.mb(a.bytes)} of ${MapTiles.Status.mb(a.total)} · ${a.ms / 1000} s · ${a.net} · ${a.reason}"
    fun net(ctx: android.content.Context): String = runCatching { val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val c = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "offline"
        when { c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"; c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"; else -> "other" } }.getOrDefault("unknown")
}
