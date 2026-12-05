package com.skiiwa.bugout

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.skiiwa.bugout.mesh.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

/** 0.6.40 Radio Diagnostics v4: 3D mesh map of REAL nearby devices (classic BT discovery + bonded + BLE mesh peers).
 *  v3 colours: out/tx = cyan, in/rx = violet. Tap a node -> per-node sheet with the Pair & test actions. */
object MeshMap { var open by mutableStateOf(false)
    /** vc139 item 8 (CT-7): a Family & friends row opens the existing peer card for this name. */
    var openName by mutableStateOf<String?>(null)
    /** Debug builds only (intent extra meshDemo): sample devices for emulator screenshots; header says DEMO. Never on release. */
    var demo by mutableStateOf(false)
    fun demoDevices(): List<SeenDevice> = listOf("razr 2024" to -55, "Pixel 8" to -62, "Kinivo BTH" to -70, "A12" to -66, "Galaxy Tab A" to -74, "Galaxy Watch5" to -80,
        "JBL Flip 6" to -72, "MacBook Air" to -77, "Quest 3" to -85, "EF-D31A" to -68).mapIndexed { i, (n, r) ->
        SeenDevice("A1:00:00:00:00:%02X".format(i + 1), n, if (i % 3 == 0) com.skiiwa.bugout.mesh.BondUi.PAIRED else com.skiiwa.bugout.mesh.BondUi.NONE, true, if (i == 6) null else r) }
    val TrafficOut = Color(0xFF56B4E9); val TrafficIn = Color(0xFFB39DFF)
    /** 0.6.74 (Da Vinci): purple = incoming traffic only, cyan = YOU/outgoing only; grid and BugOut peers are neutral. */
    val Grid = Color(0xFF8FA3B8); val PeerInk = Color(0xFFF2F2F2)
    val Sos = Color(0xFFD55E00); val Warn = Color(0xFFE69F00); val Fg = Color(0xFFF2F2F2); val Sub = Color(0xFF8A8A8A) }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun MeshMapScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current; val app = ctx.applicationContext
    val dens = androidx.compose.ui.platform.LocalDensity.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var yaw by remember { mutableFloatStateOf(-30f) }; var rotAt by remember { mutableLongStateOf(0L) }; var zoom by remember { mutableFloatStateOf(1f) }
    var sel by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var renameMac by remember { mutableStateOf<String?>(null) }
    var vpTop by remember { mutableFloatStateOf(0f) }; var vpBottom by remember { mutableFloatStateOf(1f) }; var vpW by remember { mutableFloatStateOf(1f) }
    var headerPx by remember { mutableFloatStateOf(0f) }; var cardTopPx by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (BtPair.missing(app).isEmpty()) { BtPair.start(app); pending?.invoke() }; pending = null }
    fun withPerms(a: () -> Unit) { if (BtPair.missing(app).isEmpty()) a() else { pending = a; perms.launch(BleAdapter.permissions()) } }
    fun scan() = withPerms { runCatching { BtPair.adapter(app)?.cancelDiscovery(); BtPair.adapter(app)?.startDiscovery() } }
    /** 0.6.43: periodic rescan never cancels a running inquiry (0.6.42 restarted it 3x in 0.4 s, so ACTION_FOUND rarely fired and nodes were never "heard"). */
    fun keepScanning() = withPerms { runCatching { BtPair.adapter(app)?.let { a -> if (!a.isDiscovering) a.startDiscovery() } } }
    LaunchedEffect(Unit) { withPerms { BtPair.start(app) }; while (true) { keepScanning(); delay(30_000) } }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    BtPair.rev
    val prefs = remember { app.getSharedPreferences("mesh", 0) }
    var filters by remember { mutableStateOf(MeshV6.decode(prefs.getString("mesh_map.filters", null))) }
        var hintDismissed by remember { mutableStateOf(prefs.getBoolean("mesh_map.hintDismissed", false)) }; var tipH by remember { mutableIntStateOf(0) }
    var sheetOpen by remember { mutableStateOf(false) }; var helpOpen by remember { mutableStateOf(false) }
    fun setFilters(f: Set<RadioType>) { filters = f; prefs.edit().putString("mesh_map.filters", MeshV6.encode(f)).apply() }
    val shown = MeshV6.shownTypes(filters)
    val ble = if (BuildConfig.DEBUG && MeshMap.demo) listOf("a7f3c2d1e9b04455") else MeshRuntime.ble?.peersVisible().orEmpty()
    val demo = BuildConfig.DEBUG && MeshMap.demo
    val rssiNow = BtPair.smoothedRssi(now)
    val devs = if (demo) MeshMap.demoDevices() else BtPair.model.devices.values.toList()
    val demoMajor = mapOf("A1:00:00:00:00:01" to 0x200, "A1:00:00:00:00:02" to 0x200, "A1:00:00:00:00:03" to 0x400, "A1:00:00:00:00:04" to 0x200, "A1:00:00:00:00:05" to 0x100,
        "A1:00:00:00:00:06" to 0x700, "A1:00:00:00:00:07" to 0x400, "A1:00:00:00:00:08" to 0x100)
    val demoSeen = remember { MeshMap.demoDevices().filter { it.rssi != null }.associate { it.address to System.currentTimeMillis() } }
    val all = MeshGraph.build(now, devs, ble, if (demo) demoSeen else BtPair.lastSeen, if (demo) demoMajor else BtPair.majorClass, MapFilter.ALL, rssiNow = rssiNow)
    val showAll = MeshPrefs.showAllDevices && RadioType.OTHER in filters
    val split = Presence127.split(MeshGraph.build(now, devs, ble, if (demo) demoSeen else BtPair.lastSeen, if (demo) demoMajor else BtPair.majorClass, MapFilter.ALL, shown, showAll, rssiNow), now, Presence127.bugoutOnly(filters))   // vc127: OFFLINE leaves the scene for the tray
    val g = split.scene
    val hidden = all.nodes.size - g.nodes.size
    LaunchedEffect(MeshMap.openName, all.nodes.size) { val want = MeshGraph.norm(MeshMap.openName) ?: return@LaunchedEffect
        all.nodes.firstOrNull { MeshGraph.norm(it.displayName) == want }?.let { sel = it.id.hex; expanded = true; MeshMap.openName = null } }   // vc139 item 8
    // 0.6.55 (Da Vinci MM2, Helios 17): the shown hidden count changes at most every 2 s, so live scans don't make it jump
    var hiddenShown by remember { mutableIntStateOf(hidden) }; var hiddenAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(hidden) { val w = MeshV6.COUNT_HOLD_MS - (System.currentTimeMillis() - hiddenAt); if (w > 0) kotlinx.coroutines.delay(w); hiddenShown = hidden; hiddenAt = System.currentTimeMillis() }
    // 0.6.53 #6: debug trace of what moves the hidden count (raw devices vs merged nodes vs BLE peers)
    if (BuildConfig.DEBUG) LaunchedEffect(hidden) { android.util.Log.i("BugOutCount", "hidden=$hidden shown=${g.nodes.size} merged=${all.nodes.size} raw=${devs.size} ble=${ble.size} heard=${all.nodes.count { it.reachableNow }} named=${devs.count { it.name != null }} sameName=${all.nodes.groupBy { MeshGraph.norm(it.displayName) }.filter { it.key != null && it.value.size > 1 }.map { "${it.key}x${it.value.size}" }}") }
    val cnt = MeshGraph.counts(all.nodes, MeshPrefs.enabled, BtPair.missing(app).isEmpty())
    var idx = 0
    // 0.6.51: ring from the merged node's smoothed best RSSI; no RSSI → outer ring (no special inner ring that made silent phones look near)
    val pos = g.nodes.associate { n -> n.id to MeshGraph.place(idx++, MeshGraph.ringRssi(n.bestRssiDbm.takeIf { n.reachableNow })) }
    val you = MeshGraph.V3(0f, 0f, MeshGraph.NODE_H)
    val selNode = g.nodes.firstOrNull { it.id.hex == sel }
    val tipOn = !hintDismissed && selNode == null && !sheetOpen   // v1.1 tip strip shown
    // 0.6.49: fit YOU + every node once when the map first has nodes (no node half-hidden behind the rail on open)
    var fitted by remember { mutableStateOf(false) }
    LaunchedEffect(g.nodes.size, vpW) { if (!fitted && g.nodes.isNotEmpty() && vpW > 1f) { yaw = 0f
        zoom = with(dens) { MeshGraph.spreadZoom(pos.values.toList() + you, 0f, vpW, vpTop, vpBottom, 24.dp.toPx(), floatArrayOf(vpW - (MeshV6.RAIL_DP + 16).dp.toPx(), vpBottom - (MeshV6.RAIL_BTNS * (MeshV6.RAIL_DP + 8) + 16).dp.toPx())) }; fitted = true } }   // never zoom in past 1×; rail is bottom-right only, so no side reserve
    if (BuildConfig.DEBUG) LaunchedEffect(g.nodes.map { Triple(it.id.hex, it.reachableNow, it.bestRssiDbm?.div(5)) }) {
        android.util.Log.i("BugOutMap", "nodes=" + g.nodes.joinToString(" | ") { "${Friendly.mask(it.address ?: it.id.hex)} ${it.displayName} ${it.type} ${it.bond} heard=${it.reachableNow} rssi=${it.bestRssiDbm} ring=${MeshGraph.ringRssi(it.bestRssiDbm.takeIf { _ -> it.reachableNow })}" }) }
    val scaleOf = remember { HashMap<String, Float>() }; val lastFrame = remember { longArrayOf(0L) }   // 0.6.52 eased per-node scale
    val liveG = rememberUpdatedState(g); val livePos = rememberUpdatedState(pos)
    // 0.6.53 #7: with a card open the map projects into the space ABOVE the card and zooms out (never in) so YOU + the selected node both fit there
    val selLive = rememberUpdatedState(selNode?.let { pos[it.id] })
    fun zv(): Float { val sp = selLive.value ?: return zoom; if (cardTopPx == Float.MAX_VALUE || vpW <= 1f) return zoom
        return with(dens) { MeshGraph.cardZoom(zoom, you, sp, yaw, vpW, vpTop, vpBottom, 56.dp.toPx()) } }
    fun hitNow(tap: Offset, w: Float, r: Float) = MeshGraph.hitTest(liveG.value.nodes, livePos.value, yaw, zv(), w, vpTop, vpBottom, tap.x, tap.y, r)
    // 0.6.44: per-frame clock (0.6.43 ticked once a second and only swung particles 0.4–0.6 near the apex)
    val anim by rememberInfiniteTransition(label = "particles").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t")
    val t = if (!MeshPrefs.animate) 0.5f else anim   // 0.6.52: keeps moving with the card open (you watch a send from the card)
    fun label(n: MeshNode) = displayFor(n.displayName, n.type, n.bond == BondUi.PAIRED, n.address?.let { BtPair.nick(app, it) }, n.address?.let { BtPair.uuids[it] }.orEmpty())
    // 0.6.78: the rail is as wide as its widest label needs at the current font size (never one letter per line); 56 dp is only the floor.
    var railMeasuredPx by remember { mutableIntStateOf(0) }
    val railW = maxOf(MeshV6.RAIL_DP.dp, with(dens) { railMeasuredPx.toDp() })

    // 0.6.52: Back closes the open card (or sheet/help) first; only Back with nothing open closes the map
    fun onBack() { when { renameMac != null -> renameMac = null; sheetOpen -> sheetOpen = false; Mesh134.offlineOpen -> Mesh134.offlineOpen = false; helpOpen -> helpOpen = false
        sel != null -> { sel = null; cardTopPx = Float.MAX_VALUE }; else -> onClose() } }
    Dialog(::onBack, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).semantics { testTagsAsResourceId = true }) {
            Canvas(Modifier.fillMaxSize().padding(top = with(dens) { headerPx.toDp() }).clipToBounds().pointerInput(Unit) { detectTransformGestures { _, pan, z, rot -> zoom = (zoom * z).coerceIn(0.5f, 4f); val dy = rot + pan.x * 0.3f; yaw += dy; if (abs(dy) > 0.01f) rotAt = System.currentTimeMillis() } }
                .pointerInput(Unit) { detectTapGestures(   // 0.6.48: read LIVE graph/positions (0.6.47 captured the first frame's g/pos: stale after any change)
                    onLongPress = { tap -> hitNow(tap, size.width.toFloat(), MeshGraph.TAP_DP.dp.toPx())?.address?.let { renameMac = it } },
                    onTap = { tap -> val n = hitNow(tap, size.width.toFloat(), MeshGraph.TAP_DP.dp.toPx()); sel = n?.id?.hex; expanded = true   // 0.6.48: open the full card (status + actions)
                        PairLog.add(System.currentTimeMillis(), "Map tap → " + (n?.let { displayFor(it.displayName, it.type, it.bond == BondUi.PAIRED, null, emptyList()) } ?: "no node")) }) }) {
                val w = size.width; val h = size.height
                val (top, bottom) = MeshGraph.clip(0f, min(cardTopPx - headerPx, h) - (if (tipOn) tipH.toFloat() else 0f), h)   // 0.6.44: canvas origin = header bottom, so nothing can draw over the chrome
                vpTop = top; vpBottom = bottom; vpW = w   // projection uses header-bottom → card top (or screen bottom), never the full screen
                val inset = 16.dp.toPx()
                clipRect(0f, top, w, bottom) {   // v5 §1: arcs/particles never draw under the header or the card
                    val zNow = zv(); fun pr(v: MeshGraph.V3) = MeshGraph.projectIn(v, yaw, zNow, w, vpTop, vpBottom)
                    // 0.6.46 floor: perspective grid fading radially (segments so each piece fades with distance from YOU)
                    for (k in -7..7) for (j in -7 until 7) { val g0 = k * 0.6f; val s0 = j * 0.6f; val s1 = s0 + 0.6f
                        listOf(MeshGraph.V3(g0, s0, 0f) to MeshGraph.V3(g0, s1, 0f), MeshGraph.V3(s0, g0, 0f) to MeshGraph.V3(s1, g0, 0f)).forEach { (u, v) ->
                            val al = MeshGraph.gridAlpha(hypot((u.x + v.x) / 2, (u.y + v.y) / 2)); if (al > 0.01f) { val pu = pr(u); val pv = pr(v)
                                drawLine(MeshMap.Grid.copy(alpha = al), Offset(pu.x, pu.y), Offset(pv.x, pv.y), 1.dp.toPx()) } } }
                    // 0.6.52 collision auto-scaling (Da Vinci): rank, overlap at full size, eased per-node scale with hysteresis
                    val nowMs = System.nanoTime() / 1_000_000; val dtMs = if (lastFrame[0] == 0L) 1000L else nowMs - lastFrame[0]; lastFrame[0] = nowMs
                    val lineSpecs = Lines128.styled(MeshGraph.lines(g)); val sosIds = lineSpecs.filter { it.style == MeshGraph.LineStyle.SOS }.map { it.to }.toSet()
                    val youP = pr(you); val youR = 9.dp.toPx()
                    val proj = g.nodes.map { it to pr(pos.getValue(it.id)) }
                    fun isPeer(n: MeshNode) = n.type == DevType.BUGOUT || (n.type == DevType.PHONE && n.bond == BondUi.PAIRED)
                    val baseR = proj.map { (n, p) -> max((MeshGraph.NODE_MIN_DP / 2).dp.toPx(), (if (isPeer(n)) 24f else 20f).dp.toPx() * p.scale.coerceIn(0.8f, 1.6f)) }
                    val ranks = proj.map { (n, _) -> MeshGraph.rank(n, sel, n.id in sosIds) }
                    val ov = MeshGraph.overlaps(proj.mapIndexed { i, (_, p) -> floatArrayOf(p.x, p.y, baseR[i]) } + listOf(floatArrayOf(youP.x, youP.y, youR * 1.6f)), ranks + listOf(-1))
                    val scl = proj.mapIndexed { i, (n, _) -> MeshGraph.nextScale(scaleOf[n.id.hex] ?: 1f, ov[i], dtMs, ranks[i] <= 1).also { scaleOf[n.id.hex] = it } }
                    val rOf = proj.indices.map { i -> max((MeshGraph.ICON_MIN_DP / 2 + 4).dp.toPx(), baseR[i] * scl[i]) }
                    val rById = proj.indices.associate { proj[it].first.id to rOf[it] }
                    // 0.6.43/0.6.47 dome lanes. 0.6.52: drawn FIRST (under rings/compass) and ending at the node and YOU edges
                    lineSpecs.forEach { ln -> val b = pos[ln.to] ?: return@forEach; val bp = pr(b); val br = (rById[ln.to] ?: 0f) + 2.dp.toPx()
                        fun arcPath(lane: Int) = Path().also { path -> var first = true; for (i in 0..32) { val p = pr(MeshGraph.arc(you, b, i / 32f, lane))
                            if (!MeshGraph.outside(p.x, p.y, youP.x, youP.y, youR + 3.dp.toPx(), bp.x, bp.y, br)) continue
                            if (first) { path.moveTo(p.x, p.y); first = false } else path.lineTo(p.x, p.y) } }
                        val node = g.nodes.firstOrNull { it.id == ln.to }; val mac = node?.address
                        val fl = if (mac == null) null else Transfers.forMac(Transfers.all, mac).take(4).let { rc -> MeshGraph.flow(now, Transfers.liveFor(mac), rc, MeshGraph.currentBps(now, rc)) }   // 0.6.53: THIS transfer's speed
                        val px = (fl?.widthDp ?: ln.widthDp).dp.toPx()
                        val dash = ln.dash?.let { d -> PathEffect.dashPathEffect(d.map { it.dp.toPx() }.toFloatArray()) }
                        MeshGraph.linkLanes(ln.style, fl != null).forEach { (lane, argb) -> /* 0.6.53 #3: grey until real traffic */ val col = Color(argb); val path = arcPath(lane)
                            drawPath(path, col.copy(alpha = MeshGraph.GLOW_ALPHA * ln.alpha), style = Stroke(px + MeshGraph.GLOW_EXTRA_DP.dp.toPx(), pathEffect = dash))
                            drawPath(path, col.copy(alpha = ln.alpha), style = Stroke(px, pathEffect = dash))
                            // 0.6.52 #2: arrows (not dots) only on lanes with a live/just-finished transfer, in its direction; speed ∝ throughput
                            if (fl != null && lane in fl.lanes) for (k in 0 until 3) { val u = MeshGraph.arrowT(t, fl.cycles, k, 3, lane)
                                val m = pr(MeshGraph.arc(you, b, u, lane)); val m2 = pr(MeshGraph.arc(you, b, (u + 0.01f * lane).coerceIn(0f, 1f), lane))
                                if (!MeshGraph.outside(m.x, m.y, youP.x, youP.y, youR + 3.dp.toPx(), bp.x, bp.y, br)) continue
                                val ang = atan2(m2.y - m.y, m2.x - m.x); val sz = 7.dp.toPx() * m.scale.coerceIn(0.7f, 1.6f) + px * 0.6f
                                val head = Path().apply { moveTo(m.x + cos(ang) * sz, m.y + sin(ang) * sz); lineTo(m.x + cos(ang + 2.5f) * sz, m.y + sin(ang + 2.5f) * sz)
                                    lineTo(m.x + cos(ang - 2.5f) * sz, m.y + sin(ang - 2.5f) * sz); close() }
                                drawPath(head, Color.White.copy(alpha = 0.95f)); drawPath(head, col, style = Stroke(1.5f.dp.toPx())) } } }
                    // signal rings + bearing ticks OVER the links (0.6.52); their text labels are drawn last and yield to nodes/labels
                    val halo = android.graphics.Color.argb(230, 0, 0, 0)
                    val softLbls = ArrayList<Triple<String, Offset, android.graphics.Paint>>()
                    val ringPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(0xA8, 0xAE, 0xB6); textSize = 16.sp.toPx(); isAntiAlias = true; alpha = 255; setShadowLayer(3.dp.toPx(), 0f, 0f, halo) }
                    MeshGraph.RINGS.forEach { (rssi, lbl) -> val rr = MeshGraph.ringR(rssi)
                        val ring = Path().also { pth -> for (i in 0..72) { val q = pr(MeshGraph.bearing(i * 5f, rr)); if (i == 0) pth.moveTo(q.x, q.y) else pth.lineTo(q.x, q.y) } }
                        drawPath(ring, Color(0xFF8FA3B8).copy(alpha = MeshGraph.RING_ALPHA), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
                        if (lbl.isNotEmpty()) pr(MeshGraph.bearing(200f, rr)).let { q -> softLbls += Triple(MeshGraph.ringLabel(lbl), Offset(q.x, q.y), ringPaint) } }
                    val tickPaint = android.graphics.Paint(ringPaint).apply { textAlign = android.graphics.Paint.Align.CENTER; textSize = 11.sp.toPx(); alpha = 230 }
                    for (deg in 0 until 360 step 30) { val major = deg % 90 == 0
                        val p0 = pr(MeshGraph.bearing(deg.toFloat(), MeshGraph.TICK_R)); val p1 = pr(MeshGraph.bearing(deg.toFloat(), MeshGraph.TICK_R + if (deg == 0) 0.28f else if (major) 0.16f else 0.09f))
                        drawLine(if (deg == 0) MeshMap.TrafficOut else Color(0xFFA8AEB6).copy(alpha = 0.8f), Offset(p0.x, p0.y), Offset(p1.x, p1.y), (if (deg == 0) 2.5f else 1.5f).dp.toPx())
                        // 0.6.53 #4: N/E/S/W sit just outside the OUTER ring; degree numbers only while the map is being rotated
                        if (!major && !MeshGraph.showDegrees(System.currentTimeMillis(), rotAt)) continue
                        val pl = pr(MeshGraph.bearing(deg.toFloat(), if (major) MeshGraph.compassR() else MeshGraph.TICK_R + 0.42f))
                        val tp = android.graphics.Paint(tickPaint).apply { color = if (deg == 0) android.graphics.Color.rgb(0x56, 0xB4, 0xE9) else android.graphics.Color.rgb(0xC8, 0xCC, 0xD2); isFakeBoldText = major }
                        softLbls += Triple(MeshGraph.tickLabel(deg), Offset(pl.x, pl.y + tp.textSize / 3), tp) }
                    // nodes, far → near. YOU = one clean cyan dot. Selection = thin 1.3× cyan ring. No grey halo blobs.
                    data class Drawn(val n: MeshNode?, val p: MeshGraph.P2, val r: Float, val peer: Boolean, val clutter: Boolean, val text: String, val sp: Float)
                    val drawn = (proj.indices.map { it } + listOf(-1)).sortedByDescending { if (it < 0) youP.depth else proj[it].second.depth }.map { i ->
                        if (i < 0) { drawCircle(MeshMap.TrafficOut.copy(alpha = 0.25f), youR * 1.8f, Offset(youP.x, youP.y), style = Stroke(1.dp.toPx()))
                            drawCircle(MeshMap.TrafficOut, youR, Offset(youP.x, youP.y)); return@map Drawn(null, youP, youR * 1.8f, true, false, "YOU", 14f) }
                        val (n, p) = proj[i]; val r = rOf[i]; val s0 = scl[i]; val pinned = ranks[i] <= 1
                        val clutter = n.type in DevClassify.CLUTTER; val peer = isPeer(n); val dim = !n.reachableNow
                        val col = when { n.type == DevType.BUGOUT -> MeshMap.PeerInk; n.type == DevType.PHONE -> Color.White; else -> MeshMap.Sub }
                        drawCircle(Color(0xFF111111), r, Offset(p.x, p.y))
                        val isSel = n.id.hex == sel   // 0.6.53 #1: selected = no grey halo, just its disc + one thin cyan ring at 1.3×
                        if (!isSel) drawCircle(col.copy(alpha = if (dim) 0.5f else 1f), r, Offset(p.x, p.y), style = Stroke((if (peer) 2.5f else 1.5f).dp.toPx(), pathEffect = if (dim) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null))
                        if (isSel) drawCircle(MeshMap.TrafficOut, r * 1.3f, Offset(p.x, p.y), style = Stroke(1.5f.dp.toPx()))
                        val icon = android.graphics.Paint().apply { isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; color = android.graphics.Color.WHITE
                            textSize = max(MeshGraph.ICON_MIN_DP, MeshGraph.ICON_DP * s0).dp.toPx() * 0.8f; alpha = if (dim) 140 else 255 }
                        drawContext.canvas.nativeCanvas.drawText(n.type.glyph, p.x, p.y + icon.textSize * 0.35f, icon)
                        val text = when { (clutter && n.id.hex != sel) || MeshGraph.iconOnly(s0, ov[i], pinned) -> n.type.glyph
                            else -> n.type.glyph + " " + label(n) + " · " + Presence127.stateText(n, Presence127.of(n, now), now) }   // vc127 MP-1/MP-2: state in words   // v1.1: full label; wraps to 2 lines (StaticLayout) instead of a cut
                        Drawn(n, p, r, peer, clutter, text, if (pinned) 16f else MeshGraph.labelSp(s0)) }
                    // labels: priority YOU, selected, then rank; collision-avoided (never overlap), never under the rail, dark halo
                    val pri = drawn.sortedWith(compareBy({ it.n != null }, { it.n?.id?.hex != sel }, { it.n?.let { n -> MeshGraph.rank(n, sel, n.id in sosIds) } ?: -1 }, { it.p.depth }))
                    fun paintFor(d: Drawn) = android.graphics.Paint().apply { color = if (d.n == null) android.graphics.Color.rgb(0x56, 0xB4, 0xE9) else android.graphics.Color.WHITE; textSize = d.sp.sp.toPx(); isAntiAlias = true
                        isFakeBoldText = d.n == null; alpha = if (d.peer || d.n?.reachableNow == true) 255 else 190; setShadowLayer(3.dp.toPx(), 0f, 0f, halo) }
                    fun subFor(d: Drawn) = android.graphics.Paint(paintFor(d)).apply { textSize = 16.sp.toPx(); color = android.graphics.Color.rgb(0xB0, 0xB4, 0xBA); isFakeBoldText = false }
                    fun subText(d: Drawn) = d.n?.takeIf { !d.clutter && d.text.length > 2 }?.let { MeshGraph.subLine(it, MeshGraph.rateFor(it.address), Transfers.liveFor(it.address), now) }.orEmpty()
                    // v1.1: each label is a ≤2-line StaticLayout (whole-word breaks, "…" only past 2 lines), width ≤ 180dp
                    val lays = HashMap<Drawn, android.text.StaticLayout>()
                    fun layOf(d: Drawn) = lays.getOrPut(d) { val tp = android.text.TextPaint(paintFor(d)); val wpx = min(180.dp.toPx(), tp.measureText(d.text) + 1f).toInt().coerceAtLeast(1)
                        android.text.StaticLayout.Builder.obtain(d.text, 0, d.text.length, tp, wpx).setMaxLines(2).setEllipsize(android.text.TextUtils.TruncateAt.END)
                            .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY).build() }
                    fun lw(d: Drawn) = layOf(d).let { l -> (0 until l.lineCount).maxOfOrNull { l.getLineWidth(it) } ?: 0f }
                    fun thOf(d: Drawn) = layOf(d).height + (if (subText(d).isEmpty()) 0f else subFor(d).textSize * 1.15f)
                    val yr = youR * 1.8f + 4f
                    // 0.6.53 #5: YOU's label always sits centred just below the dot
                    val youD = drawn.first { it.n == null }; val youPaint = paintFor(youD); val youW = youPaint.measureText("YOU")
                    val youRect = MeshGraph.youLabelRect(youP.x, youP.y, yr, youW, youPaint.textSize * 1.1f)
                    if (youRect[1] >= top && youRect[3] <= bottom) drawContext.canvas.nativeCanvas.drawText("YOU", youRect[0], youRect[1] + youPaint.textSize, youPaint)
                    val others = pri.filter { it.n != null }
                    // 0.6.53 #1/#2: labels face OUTWARD (away from YOU); at the screen edge placeLabels flips them inward. No leader lines.
                    val slots = MeshGraph.placeLabels(others.map { d -> MeshGraph.Lbl(d.p.x, d.p.y, max(lw(d), subFor(d).measureText(subText(d))), thOf(d), d.r, MeshGraph.faceLeft(d.p.x, youP.x), d.clutter) },
                        inset, w - railW.toPx() - 16.dp.toPx() - 8.dp.toPx(), top, bottom,
                        avoid = listOf(floatArrayOf(youP.x - yr, youP.y - yr, youP.x + yr, youP.y + yr), youRect) + drawn.filter { it.n != null }.map { d -> floatArrayOf(d.p.x - d.r, d.p.y - d.r, d.p.x + d.r, d.p.y + d.r) },   // 0.6.52: labels (incl. YOU) never under a node
                        shortW = others.map { d -> max(lw(d), subFor(d).measureText(subText(d))) },
                        railTop = bottom - (MeshV6.RAIL_BTNS * (MeshV6.RAIL_DP + 8) + 16 + 24).dp.toPx(), fullMaxX = w - inset)
                    val taken = arrayListOf(youRect)
                    others.forEachIndexed { i, d -> val s0 = slots[i]; val paint = paintFor(d)
                        val nc = drawContext.canvas.nativeCanvas; val lay = layOf(d); nc.save(); nc.translate(s0.x, s0.y); lay.draw(nc); nc.restore()
                        subText(d).takeIf { it.isNotEmpty() }?.let { st -> nc.drawText(st, s0.x, s0.y + lay.height + subFor(d).textSize, subFor(d)) }
                        taken += floatArrayOf(s0.x, s0.y, s0.x + max(lw(d), subFor(d).measureText(subText(d))), s0.y + thOf(d)) }
                    drawn.forEach { d -> taken += floatArrayOf(d.p.x - d.r, d.p.y - d.r, d.p.x + d.r, d.p.y + d.r) }
                    // 0.6.52: compass degrees + the one ring label yield first: drawn only where they touch no node/label (and not each other)
                    softLbls.forEach { (t0, at, pt) -> val wd = pt.measureText(t0); val x0 = if (pt.textAlign == android.graphics.Paint.Align.CENTER) at.x - wd / 2 else at.x
                        val r0 = floatArrayOf(x0 - 2f, at.y - pt.textSize, x0 + wd + 2f, at.y + 2f)
                        if (MeshGraph.freeOf(r0, taken)) { drawContext.canvas.nativeCanvas.drawText(t0, at.x, at.y, pt); taken += r0 } }
                }
            }
            // 0.6.50: invisible semantics boxes on each projected node so adb/uiautomator can find nodes by tag/description
            Box(Modifier.fillMaxSize().padding(top = with(dens) { headerPx.toDp() })) { if (vpW > 1f) g.nodes.forEach { n -> pos[n.id]?.let { v ->
                val p = MeshGraph.projectIn(v, yaw, zv(), vpW, vpTop, vpBottom); val half = (MeshGraph.TAP_DP / 2).dp
                val nm = displayFor(n.displayName, n.type, n.bond == BondUi.PAIRED, n.address?.let { BtPair.nick(app, it) }, n.address?.let { BtPair.uuids[it] }.orEmpty())
                Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((p.x - half.toPx()).toInt(), (p.y - half.toPx()).toInt()) }.size(MeshGraph.TAP_DP.dp)
                    .testTag("node:" + (n.address?.takeLast(5) ?: n.id.hex.take(6))).semantics { contentDescription = "Node " + nm }) } } }
            Peer135.cardOpen = selNode != null
            if (Peer135.pillShown(selNode != null)) OfflineTray127(split.tray, now, { n -> label(n) }, Modifier.zIndex(1.2f))   // vc127 Da Vinci §2 offline tray
            // 0.6.53 #4: the main heading readout (Chris wants it): top-left of the map, always legible, never near YOU
            Text(MeshGraph.headingText(yaw), color = MeshMap.Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = with(dens) { headerPx.toDp() } + 6.dp, start = 12.dp).testTag("map:heading")
                    .background(Color(0xCC000000), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
            // v6 + 0.6.48: a single 40dp title row with the shown/hidden chip. Opaque chrome on top of the map.
            val perType = MeshV6.counts(all.nodes); val nAct = MeshV6.active(filters)
            Column(Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 12.dp).onGloballyPositioned { headerPx = it.size.height.toFloat() }) {
                Row(Modifier.height(MeshV6.ROW1_DP.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (demo) "Mesh map · SAMPLE" else "Mesh map", color = MeshMap.Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))   // 0.6.49: title yields, Close never pushed off
                    TextButton({ helpOpen = !helpOpen }, Modifier.size(48.dp).semantics { contentDescription = "Mesh map help" }, contentPadding = PaddingValues(0.dp)) { Text("ⓘ", color = MeshMap.Sub, fontSize = 18.sp) }
                    Spacer(Modifier.weight(0.01f))
                    // 0.6.48: ONE compact chip replaces the counts row, chip strip and pill; the sheet has the full breakdown
                    Text(MeshV6.chip(g.nodes.size, hiddenShown), color = MeshMap.Fg, fontSize = 16.sp, maxLines = 1, softWrap = false,
                        modifier = Modifier.testTag("map:chip").semantics { contentDescription = MeshV6.chip(g.nodes.size, hiddenShown) }.background(if (nAct > 0) Color(0xFF2A3340) else Color(0xFF1A1F24), RoundedCornerShape(14.dp))   /* 0.6.55 MM9: neutral, cyan is YOU */.clickable { sheetOpen = true }.padding(horizontal = 8.dp, vertical = 4.dp))
                    TextButton(onClose, Modifier.size(44.dp).testTag("map:close").semantics { contentDescription = "Close map" }, contentPadding = PaddingValues(0.dp)) { Text("✕", color = MeshMap.TrafficOut, fontSize = 20.sp) } }
            }
            if (helpOpen) Column(Modifier.padding(top = (MeshV6.ROW1_DP).dp, start = 12.dp, end = railW + 24.dp).zIndex(3f).background(Color(0xF01A1F24), RoundedCornerShape(10.dp)).padding(10.dp).clickable { helpOpen = false }) {
                Text(MeshV6.HELP, color = MeshMap.Fg, fontSize = 18.sp)   // 0.6.55 MM8: body ≥14 sp
                if (hiddenShown > 0) Text("$hiddenShown hidden by filter", color = MeshMap.Sub, fontSize = 18.sp)
                MapTiles.Status.line(app)?.let { Text(it, color = MeshMap.Sub, fontSize = 16.sp) }
                DevClassify.clutterWarning(MeshPrefs.showAllDevices)?.let { Text("⚠ $it", color = MeshMap.Warn, fontSize = 16.sp) } }
            // v1.1: bottom tip strip (FlowRow) above the nav bar; its height is reserved from the viewport and the rail
            if (tipOn) FlowRow(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars).padding(8.dp)
                    .background(Color(0xF01A1F24), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 8.dp)
                    .onSizeChanged { tipH = it.height }.testTag("map:tip"),
                verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(MeshV6.HINT, color = MeshMap.Fg, fontSize = 16.sp, modifier = Modifier.weight(1f, fill = false).align(Alignment.CenterVertically))
                TextButton({ hintDismissed = true; prefs.edit().putBoolean("mesh_map.hintDismissed", true).apply() },
                    Modifier.heightIn(min = 48.dp)) { Text("Got it", color = MeshMap.TrafficIn, fontSize = 16.sp, maxLines = 1, softWrap = false) } }
            if (g.nodes.isEmpty()) Text(if (hidden > 0) "Nothing of the chosen types nearby. $hidden hidden by filter." else "No devices yet. Scanning… (Bluetooth must be on.)",
                color = MeshMap.Sub, fontSize = 16.sp, modifier = Modifier.align(Alignment.Center).padding(top = 80.dp))
            if (sheetOpen) { val sheetH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * MeshV6.SHEET_FRAC).dp
                Box(Modifier.fillMaxSize().zIndex(1f).background(Color(0x99000000)).clickable { sheetOpen = false })   // map dims 60%; rail (zIndex 2) stays on top
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(sheetH).testTag("map:filterSheet").semantics { contentDescription = "Filter sheet" }.zIndex(1.5f).background(Color(0xFF111418), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp).verticalScroll(rememberScrollState())) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(MeshMap.Sub, RoundedCornerShape(2.dp)))
                    Text("${MeshGraph.dash(cnt.heard)} heard · ${cnt.appPeers?.let { "$it BugOutToolKit peers" } ?: "BugOutToolKit peers: mesh off"} · ${MeshGraph.dash(cnt.paired)} paired · ${g.nodes.size} shown · $hiddenShown hidden" +
                        (if (BtPair.model.scanning) " · scanning…" else ""), color = MeshMap.Sub, fontSize = 16.sp)
                    MeshV6.pill(filters, g.nodes.size, hidden)?.let { Text("Active: $it", color = MeshMap.TrafficOut, fontSize = 16.sp) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Show on map", color = MeshMap.Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton({ setFilters(MeshV6.DEFAULT) }) { Text("Reset") } }
                    RadioType.entries.forEach { rt -> if (rt == RadioType.OTHER) HorizontalDivider(color = Color(0xFF2A2F36))
                        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text("${rt.label} (${perType[rt] ?: 0})", color = MeshMap.Fg, fontSize = 18.sp)
                                if (rt == RadioType.OTHER) Text(if (MeshPrefs.showAllDevices) "Lights, plugs, sensors, power stations, robots, VR" else "Needs Settings › Mesh › Radios › Show all devices", color = MeshMap.Sub, fontSize = 16.sp) }
                            Switch(rt in filters, { on -> setFilters(if (on) filters + rt else filters - rt) }, Modifier.testTag("filter:" + rt.name).semantics { contentDescription = "Filter " + rt.label }) } } } }
            // v5 addendum HARD rule: fixed right rail, always on top, never covered by the card. vc134 MB-2: hidden (150 ms fade) while any sheet is open
            val railShown = Mesh134.fabsShown(sheetOpen || Mesh134.offlineOpen || selNode != null); val railA = fabAlpha134(railShown)
            val sheetLift = (if (sheetOpen) (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * MeshV6.SHEET_FRAC).dp + 8.dp else 16.dp) + (if (tipOn) with(dens) { tipH.toDp() } else 0.dp)
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = sheetLift).width(IntrinsicSize.Max).widthIn(min = MeshV6.RAIL_DP.dp)
                .onSizeChanged { railMeasuredPx = it.width }.zIndex(2f).graphicsLayer { alpha = railA }.then(if (railShown) Modifier else Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() } } }), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // v1.1 (Chris ❤️): icon buttons (text glyphs) with PlainTooltip; no text labels on the rail
                fun fitZoom() = with(dens) { MeshGraph.spreadZoom(pos.values.toList() + you, 0f, vpW, vpTop, vpBottom, 32.dp.toPx(), floatArrayOf(vpW - railW.toPx() - 16.dp.toPx(), vpBottom - (MeshV6.RAIL_BTNS * (MeshV6.RAIL_DP + 8) + 16).dp.toPx())) }
                listOf(RailBtn("Scan", { scan() }) { RailGlyph("⟳") },
                    RailBtn("North up", { yaw = 0f }) { Text("▲", color = MeshMap.TrafficOut, fontSize = 18.sp, modifier = Modifier.rotate(MeshGraph.needleDeg(yaw))) },
                    RailBtn("Fit all", { zoom = fitZoom() }) { RailGlyph("⤢") },
                    RailBtn("Zoom in", { zoom = (zoom * 1.25f).coerceAtMost(4f) }) { RailGlyph("+") },
                    RailBtn("Zoom out", { zoom = (zoom / 1.25f).coerceAtLeast(0.5f) }) { RailGlyph("−") }).forEach { b ->
                    TooltipBox(TooltipDefaults.rememberPlainTooltipPositionProvider(), tooltip = { PlainTooltip { Text(b.desc, fontSize = 16.sp) } }, state = rememberTooltipState()) {
                        OutlinedIconButton(b.onClick, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).size(railW).semantics { contentDescription = b.desc }.testTag("rail:" + b.desc),
                            colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = Color(0xE6000000), contentColor = Color.White)) { b.icon() } } } }
            selNode?.let { n -> NodeSheet(n, now, expanded, { expanded = it }, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = railW + 16.dp, bottom = 8.dp)
                .onGloballyPositioned { cardTopPx = it.positionInRoot().y }, { sel = null; cardTopPx = Float.MAX_VALUE }, ::withPerms, { renameMac = it }) }
            if (selNode == null) cardTopPx = Float.MAX_VALUE
            renameMac?.let { mac -> RenameDialog(mac, BtPair.nick(app, mac) ?: BtPair.model.devices[mac]?.name.orEmpty(), BtPair.model.devices[mac]?.name) { v -> if (v != null) BtPair.setNick(app, mac, v); renameMac = null } }
        }
    }
}

/** v5 addendum compact card (02b) / expanded (02c) / pairing stepper (03b). Never covers the right rail. */
@SuppressLint("MissingPermission")
@Composable
fun NodeSheet(n: MeshNode, now: Long, expanded: Boolean, setExpanded: (Boolean) -> Unit, modifier: Modifier, onDismiss: () -> Unit, withPerms: (() -> Unit) -> Unit, onRename: (String) -> Unit) {
    val ctx = LocalContext.current; val app = ctx.applicationContext; val scope = rememberCoroutineScope(); val m = BtPair.model
    var msg by remember { mutableStateOf<String?>(null) }; var sending by remember { mutableStateOf(false) }
    val addr = n.address
    val name = displayFor(n.displayName, n.type, n.bond == BondUi.PAIRED, addr?.let { BtPair.nick(app, it) }, addr?.let { BtPair.uuids[it] }.orEmpty())
    val other = n.type != DevType.BUGOUT && n.type != DevType.PHONE
    val ft = n.bestRssiDbm?.let { MeshGraph.noWrap("~" + Us.scale(if (it > -60) 3.0 else if (it > -75) 9.0 else 10.0) + if (it <= -75) "+" else "") }   // 0.6.53 #11: the distance never splits across lines
    val maxH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * Peer135.MAX_H   // vc135 PC-7: 60% cap, body scrolls, actions pinned
    val st135 = Peer135.status(n, now)
    Column(modifier.fillMaxWidth().heightIn(max = maxH).background(Color(0xF2101418), RoundedCornerShape(16.dp))
        .pointerInput(Unit) { detectVerticalDragGestures { _, dy: Float -> if (dy < -8) setExpanded(true) else if (dy > 8) setExpanded(false) } }
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(name, color = MeshMap.Fg, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag("card:name"))
            TextButton(onDismiss, Modifier.testTag("card:close").semantics { contentDescription = "Close card" }) { Text("✕", color = MeshMap.TrafficOut) } }
        PeerChip135(st135)   // vc135 PC-1/PC-2
        Text(Peer135.line2(n.type.glyph, ft, MeshGraph.lastSeenText(n, now)), color = MeshMap.Sub, fontSize = 16.sp, modifier = Modifier.testTag("card:line2"))   // PC-3
        PeerActions135(expanded, { Compose139.open = Compose139.For(name = name) }, addr?.let { a -> { onRename(a) } }, { setExpanded(!expanded) }, { setExpanded(true); Peer135.howOpen = true })   // vc139 item 5: Send opens the composer   // PC-4: Send pinned
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (other) Text("Not a BugOutToolKit phone · " + n.type.tag.lowercase() + " · " + (n.bond?.label?.lowercase() ?: "BLE mesh") + " " + MeshGraph.cardRate(MeshGraph.rateFor(addr)), color = MeshMap.Sub, fontSize = 16.sp)
        // 03b stepper (cheap): driven by the real bond state + the code Android shows (ACTION_PAIRING_REQUEST)
        val code = BtPair.pairCode?.takeIf { it.first == addr }?.second
        if (code != null || n.bond == BondUi.PAIRING) { val st = PairSteps.step(n.bond, code != null, sending)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { PairStep.entries.forEach { s -> Text(s.label, fontSize = 16.sp, color = if (s.ordinal <= st.ordinal) MeshMap.TrafficOut else MeshMap.Sub) } }
            code?.let { Text(PairSteps.group(it), color = MeshMap.Fg, fontSize = 64.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                Text("Check this code matches on the other phone, then tap Pair in Android's dialog. Nothing is sent yet.", color = MeshMap.Sub, fontSize = 16.sp) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val pw = MeshGraph.reason(n, NodeCap.PAIR)
            // 0.6.53 #10: paired = a status chip, not a dead button
            if (n.bond == BondUi.PAIRED) Text("✓ Paired", color = MeshMap.TrafficOut, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("card:paired")
                .border(1.dp, MeshMap.TrafficOut, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
            else Button({ withPerms { val ok = runCatching { BtPair.adapter(app)?.cancelDiscovery(); BtPair.adapter(app)?.getRemoteDevice(addr)?.createBond() == true }.getOrDefault(false)
                m.bondRequested(addr!!, ok); BtPair.target = addr; msg = if (ok) "Pair request sent: check the six-digit code on both phones" else "Pair request failed to start"; BtPair.bump() } }, Modifier.testTag("card:pair").semantics { contentDescription = "Pair" }, enabled = pw == null) { Text("Pair") }
        }   // vc135: Details/Less and Rename moved to the action row (PC-4)
        if (expanded) {
            if (n.displayName != null && name != n.displayName) Text("Broadcast name: ${n.displayName}", color = MeshMap.Sub, fontSize = 16.sp)
            if (other) Text("Not trusted, not mesh-ready.", color = MeshMap.Sub, fontSize = 16.sp)   // 0.6.54: "Not a BugOutToolKit phone" is said once, above
            val locked = MeshGraph.reason(n, NodeCap.BT_SHARE)
            // 0.6.52 #3: how to send to / receive from this kind of device (Send test file / Send app)
            val hk = SendHelp.kind(n.type, n.displayName ?: name)
            HowToSend135(hk.title) { Column(Modifier.fillMaxWidth().testTag("card:sendHelp").background(Color(0xFF1A1F24), RoundedCornerShape(10.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Checklist134(SendHelp.send(hk))   // vc134 MC-1/2
                SendHelp.receive(hk).forEach { Text(it, color = MeshMap.Sub, fontSize = 16.sp) }
                if (SendHelp.showApkNote(hk)) Text(SendHelp.apkNote(BuildConfig.VERSION_NAME), color = MeshMap.Warn, fontSize = 16.sp) } }   // vc135 PC-5
            if (locked != null) Text(if (locked == "Pair first") "Pair first to unlock these:" else locked, color = MeshMap.Warn, fontSize = 16.sp)   // v5 §3: gating text above the buttons
            OutlinedButton({ withPerms { scope.launch { BtPair.target = addr; val f = BtPair.testFile(app, System.currentTimeMillis()); val how = BtPair.share(ctx, f, "text/plain")
                m.handedToShare(addr!!, f.name, f.length().toInt(), how != null, how ?: "no Bluetooth share"); msg = m.sendText } } }, Modifier.fillMaxWidth().testTag("card:sendTest").semantics { contentDescription = "Send test file" }, enabled = locked == null) { Text("Send test file") }
            // 0.6.53: on computers "Send app" is secondary (outlined); it stays available on every device (Chris: no device-type gating)
            val appPrimary = n.type != DevType.COMPUTER
            Button(colors = if (appPrimary) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(), border = if (appPrimary) null else ButtonDefaults.outlinedButtonBorder(true), onClick = { withPerms { scope.launch { BtPair.target = addr; BtPair.btSendTarget = addr; BtPair.lastFailure = null; sending = true
                val f = withContext(Dispatchers.IO) { runCatching { BtPair.apkZipCopy(app) }.getOrNull() }; val st = withContext(Dispatchers.IO) { BtPair.starterZip(app) }
                msg = if (f != null && BtPair.shareBluetoothOnly(ctx, f, st) != null) "Handed to Bluetooth: ${f.name}" + (st?.let { " + ${it.name}" } ?: "") else BtPair.REJECT_MSG } } }, modifier = Modifier.fillMaxWidth().testTag("card:sendZip").semantics { contentDescription = "Send app via Bluetooth only (as .zip)" }, enabled = locked == null) { Text("Send app via Bluetooth only (as .zip)") }
            OutlinedButton({ withPerms { scope.launch { BtPair.target = addr
                val f = withContext(Dispatchers.IO) { runCatching { BtPair.apkCopy(app) }.getOrNull() }
                if (f == null) { msg = "Copy failed"; return@launch }
                val mime = PairRules.apkMime(BtPair.bluetoothShareComponent(app, PairRules.APK_MIME) != null)
                val how = BtPair.share(ctx, f, mime); m.apkHandedToShare(addr!!, f.name, f.length(), mime, how != null, how ?: "no Bluetooth share"); msg = m.sendText } } }, Modifier.fillMaxWidth().testTag("card:sendApk").semantics { contentDescription = "Send .apk" }, enabled = locked == null) { Text("Send .apk") }
            OutlinedButton({ withPerms { scope.launch { BtPair.target = addr; val f = BtPair.testFile(app, System.currentTimeMillis()); m.appSendStarted(addr!!, f.name)
                val dev = BtPair.adapter(app)?.getRemoteDevice(addr) ?: return@launch
                val (ack, err) = withContext(Dispatchers.IO) { BtPair.appSend(app, dev, f) }; m.appSendResult(addr, ack, err); msg = m.sendText } } }, Modifier.fillMaxWidth().testTag("card:appLink").semantics { contentDescription = "Test app link" }, enabled = MeshGraph.reason(n, NodeCap.APP_LINK) == null) { Text("Test app link") }
            // 0.6.53 (Saxon 13): hardware ID + radio detail live under "More"; the Ping / Prefer route / Trust stubs are hidden until they exist
            var more by remember { mutableStateOf(false) }
            TextButton({ more = !more }, Modifier.testTag("card:more")) { Text(if (more) "Less detail ⌃" else "More ⌄", fontSize = 16.sp) }
            if (more) Text((addr?.let { Friendly.mask(it) } ?: MeshGraph.shortId(n.id.hex)) + " · " + n.radio.label + (n.bestRssiDbm?.let { " · $it dBm" } ?: ""), color = MeshMap.Sub, fontSize = 16.sp)
        }
        PairMsg137.shown(n.bond, msg ?: BtPair.lastFailure)?.let { Text(MeshGraph.plainMsg(it), color = MeshMap.Warn, fontSize = 16.sp) }
        // 0.6.52 #1/#2: permanent per-device history; the newest one's size · time · MB/s is the readout after every transfer
        val hist = Transfers.forMac(Transfers.all, addr)
        hist.firstOrNull()?.let { x -> Text("Last transfer: " + (if (x.out) "↑ Out " else "↓ In ") + Transfers.plain(x), color = if (!x.ok) MeshMap.Warn else if (x.out) MeshMap.TrafficOut else MeshMap.TrafficIn, fontSize = 16.sp,
            modifier = Modifier.testTag("card:lastTransfer")) }
        Transfers.liveFor(addr)?.takeIf { now - it.startMs < MeshGraph.FLOW_LIVE_MAX_MS }?.let { lv -> Text((if (lv.out) "↑ Out · sending " else "↓ In · receiving ") + (if (lv.bytes > 0) Transfers.size(lv.bytes) + " · " else "") + Transfers.secs(now - lv.startMs), color = if (lv.out) MeshMap.TrafficOut else MeshMap.TrafficIn, fontSize = 16.sp) }
        if (expanded) { Text("Transfers" + if (hist.isEmpty()) "" else " (${hist.size})", color = MeshMap.Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("card:transfers"))
            val clock = remember { java.text.SimpleDateFormat("MMM d HH:mm", java.util.Locale.US) }
            if (hist.isEmpty()) Text(if (Transfers.keep) "None yet. Sends and receives with this device are saved here." else "Not recording (Settings › Mesh › Radios › Keep transfer history).", color = MeshMap.Sub, fontSize = 16.sp)
            hist.take(30).forEach { x -> Text(Transfers.line(x, name) { clock.format(java.util.Date(it)) }, color = if (x.ok) MeshMap.Fg else MeshMap.Warn, fontSize = 16.sp) }
            if (hist.size > 30) Text("+ ${hist.size - 30} older", color = MeshMap.Sub, fontSize = 16.sp)
            Text("Files received via the system Bluetooth share (e.g. from Windows) go to Android, not this app, so only app-link receives are listed.", color = MeshMap.Sub, fontSize = 16.sp) }
        Spacer(Modifier.height(16.dp))   // 0.6.53 #8: the last line scrolls fully clear of the card's bottom edge
        }   // vc135 PC-7 scroll body
    }
}

/** v1.1 mesh radar rail button. */
data class RailBtn(val desc: String, val onClick: () -> Unit, val icon: @Composable () -> Unit)
/** Text glyph icon (no material-icons dependency); the button carries the contentDescription. */
@Composable fun RailGlyph(g: String) = Text(g, color = Color.White, fontSize = 20.sp, maxLines = 1, softWrap = false)
