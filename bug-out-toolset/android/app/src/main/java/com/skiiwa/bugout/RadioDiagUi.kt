package com.skiiwa.bugout

import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.skiiwa.bugout.mesh.*
import java.text.SimpleDateFormat
import java.util.*

/** 0.6.97 6g-b §1: Mesh radio slots with no adapter yet. Listed only in Radio diagnostics, never in the Mesh radio list, until an adapter lands. */
object RadioReserved {
    const val SMS = "SMS fallback · no adapter in this build yet"
    val rows = listOf(SMS)
}

/* 0.6.33 Radio diagnostics v1 (Da Vinci SPEC). Colours per SPEC §1; pulses per §3; Settings wording per §4. */
private val DBg = Color(0xFF000000); private val DFg = Color(0xFFF2F2F2); private val DSub = Color(0xFF8A8A8A)
private val Cyan = Color(0xFF56B4E9); private val Amber = Color(0xFFE69F00); private val RedOr = Color(0xFFD55E00)

private fun radioIcon(id: TransportId) = when (id) { TransportId.BLE -> R.drawable.ic_radio_ble; TransportId.NEARBY -> R.drawable.ic_radio_nearby
    TransportId.WIFI_AWARE, TransportId.WIFI_DIRECT -> R.drawable.ic_radio_wifi_aware; TransportId.CELL -> R.drawable.ic_radio_cell; TransportId.LORA -> R.drawable.ic_radio_lora; TransportId.NFC -> R.drawable.ic_radio_nfc }
private fun stateIcon(s: RadioState) = when (s) { RadioState.UNAVAILABLE, RadioState.OFF -> R.drawable.ic_radio_st_off; RadioState.SCANNING -> R.drawable.ic_radio_st_scanning
    RadioState.CONNECTED -> R.drawable.ic_radio_st_connected; RadioState.STANDBY -> R.drawable.ic_radio_st_scanning; RadioState.SENDING -> R.drawable.ic_radio_st_sending; RadioState.WARNING -> R.drawable.ic_radio_st_warning
    RadioState.FAILED -> R.drawable.ic_radio_st_fail }
private fun stateColor(s: RadioState) = when (s) { RadioState.UNAVAILABLE, RadioState.OFF -> DSub; RadioState.WARNING -> Amber; RadioState.FAILED -> RedOr; else -> Cyan }
private fun rate(b: Float) = when { b >= 1024 * 1024 -> "%.1f MB/s".format(b / 1048576f); b >= 1024 -> "%.1f KB/s".format(b / 1024f); else -> "%.0f B/s".format(b) }
private fun ago(ms: Long?, now: Long) = ms?.let { val s = (now - it) / 1000; if (s < 2) "now" else "${s} s ago" } ?: "never"
private val ct = SimpleDateFormat("h:mm a", Locale.US).apply { timeZone = TimeZone.getTimeZone("America/Chicago") }
private fun typeLabel(t: Int?) = when (t) { 0 -> "SOS"; 1, 2 -> "ALERT"; 3 -> "CHECK-IN"; 4 -> "REPORT"; 5 -> "MAP UPDATE"; 6 -> "DEVICE SYNC"; else -> null }

@Composable
fun RadioDiagnosticsScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current
    var sample by remember { mutableStateOf(MeshRuntime.sample(ctx)) }
    val reducedMotion = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val dim = MeshPrefs.dimLowBattery && ((sample.batteryPct ?: 100) < CONFIG.energyLowPct || sample.powerMode == PowerMode.SAVER)
    // 1 Hz (5 s when dimmed); stops sampling entirely when the screen is not visible (lifecycle STOPPED).
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { sample = MeshRuntime.sample(ctx)
        kotlinx.coroutines.delay(if (MeshPrefs.dimLowBattery && ((sample.batteryPct ?: 100) < CONFIG.energyLowPct || sample.powerMode == PowerMode.SAVER)) 5000 else 1000) } } }
    val motion = MeshPrefs.animate && !reducedMotion && !dim
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(DBg).verticalScroll(rememberScrollState()).padding(14.dp).alpha(if (dim) 0.5f else 1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Radio diagnostics", color = DFg, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClose) { Text("Close", color = Cyan) } }
            Text("Testing view · uses extra battery · " + (if (dim) "Low power · 5 s refresh" else sample.powerMode.label) + (sample.batteryPct?.let { " · battery $it%" } ?: ""), color = DSub, fontSize = 16.sp)
            Column(Modifier.fillMaxWidth().background(Color(0xFF111111), RoundedCornerShape(10.dp)).padding(10.dp)) {
                Text("Queue by priority", color = DSub, fontSize = 16.sp)
                Row { val q = sample.queueByPriority; val sos = q[PrioGroup.SOS] ?: 0
                    Text("SOS $sos", color = if (sos > 0) RedOr else DFg, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("Alert ${q[PrioGroup.ALERT] ?: 0}", color = DFg, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("Normal ${q[PrioGroup.NORMAL] ?: 0}", color = DFg, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)) }
                Text("Last SOS delivered: " + (sample.lastSosDeliveredMs?.let { "${ct.format(Date(it))} CT · ${sample.lastSosHops} hops · via ${sample.lastSosVia?.label ?: "?"}" } ?: "none yet"), color = DSub, fontSize = 16.sp)
                if (!MeshPrefs.enabled) Text("Mesh is off (Settings › Mesh › Radios). Lanes show what this phone has; nothing is being sent.", color = DSub, fontSize = 16.sp)
            }
            sample.lanes.forEach { Lane(it, sample.atMs, motion) }
            if (!sample.loraAttached) Text("LoRa (Meshtastic) lane hidden: no radio attached.", color = DSub, fontSize = 16.sp)
            RadioReserved.rows.forEach { Text(it, color = DSub, fontSize = 16.sp) }   // 0.6.97 6g-b §1: reserved slots, not drawn in the Mesh list
            var pair by remember { mutableStateOf(false) }   // 0.6.36
            OutlinedButton({ pair = true }, Modifier.fillMaxWidth()) { Text("Bluetooth pair & test", color = Cyan) }
            PairLogView(8)
            if (pair) BtPairScreen { pair = false }
            Text("Marks:", color = DSub, fontSize = 16.sp)
            listOf(listOf(RadioState.OFF to "Off / unavailable", RadioState.SCANNING to "Scanning", RadioState.CONNECTED to "Connected"),
                listOf(RadioState.SENDING to "Sending", RadioState.WARNING to "Warning", RadioState.FAILED to "Failed")).forEach { row ->
                Row { row.forEach { (s, l) -> Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(stateIcon(s)), null, tint = if (s == RadioState.OFF) DFg else stateColor(s), modifier = Modifier.size(16.dp)); Text(" $l", color = DFg, fontSize = 16.sp) } } } }
        }
    }
}

@Composable
private fun Lane(s: RadioDiagSnapshot, now: Long, motion: Boolean) {
    val col = stateColor(s.state); val grey = s.state == RadioState.UNAVAILABLE || s.state == RadioState.OFF
    val border = if (s.state == RadioState.WARNING || s.state == RadioState.FAILED) col else Color(0xFF333333)
    val collapsed = s.state == RadioState.UNAVAILABLE || s.id == TransportId.NFC
    Column(Modifier.fillMaxWidth().background(Color(0xFF0B0B0B), RoundedCornerShape(10.dp)).then(
        if (grey) Modifier.dashed(DSub) else Modifier.border(1.dp, border, RoundedCornerShape(10.dp))).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(radioIcon(s.id)), null, tint = if (grey) DSub else DFg, modifier = Modifier.size(34.dp))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(s.id.label, color = if (grey) DSub else DFg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(Diag.reasonLine(s)
                    ?: listOfNotNull(if (s.isAvailable) "On" else "Off", when (s.permission) { PermState.GRANTED -> "permitted"; PermState.DENIED -> "denied" + (s.missingPermission?.let { " ($it)" } ?: ""); else -> null },
                        s.linkType.takeIf { it != LinkType.NONE }?.label, s.maxPayloadBytes?.let { "max $it B" }).joinToString(" · "), color = DSub, fontSize = 16.sp)
            }
            Row(Modifier.border(1.dp, col, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(stateIcon(s.state)), null, tint = col, modifier = Modifier.size(16.dp)); Text(" " + s.state.label, color = col, fontSize = 16.sp) }
        }
        if (collapsed) return@Column
        val peers = if (s.id == TransportId.CELL) "Uplink to tower (not phone-to-phone)" else "${s.peerCount} peers" + (s.bestRssiDbm?.let { " · best $it dBm" } ?: "")
        if (s.state != RadioState.OFF && s.state != RadioState.STANDBY) Text(peers, color = DFg, fontSize = 16.sp, modifier = Modifier.align(Alignment.End))
        val bps = s.txBytesPerSec + s.rxBytesPerSec
        TrafficStrip(Diag.pulseCount(bps, s.state), col, motion && s.state != RadioState.FAILED, rx = s.rxBytesPerSec > s.txBytesPerSec, failed = s.state == RadioState.FAILED)
        Row { Text(typeLabel(s.transferType)?.let { t -> "$t · " + (if (s.transferBytes > 0) "${s.ackedBytes * 100 / s.transferBytes}%" else "${s.chunksInFlight} in flight") } ?: "No transfer",
            color = DFg, fontSize = 16.sp, modifier = Modifier.weight(1f)); Text(rate(bps), color = if (bps > 0) col else DSub, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Text(listOfNotNull("Last seen ${ago(s.lastPeerSeenMs, now)}", s.srttMs?.let { "RTT $it ms" }, s.rxHopsMin?.let { "RX hops $it–${s.rxHopsMax}" },
            s.drainPctPerHour?.let { "≈ %.1f %%/hr".format(it) } ?: "drain not measured").joinToString(" · "), color = DSub, fontSize = 16.sp)
        val d = s.dropped; val dropTotal = d.values.sum()
        Text("Sent ${s.sentCount} · Relayed ${s.relayedCount} · Dropped $dropTotal" + (if (dropTotal > 0) " (" + listOfNotNull(d[DropReason.DUP]?.let { "dup $it" }, d[DropReason.TTL]?.let { "TTL $it" },
            d[DropReason.RATE]?.let { "rate $it" }, d[DropReason.OTHER]?.let { "other $it" }).joinToString(" · ") + ")" else ""), color = DSub, fontSize = 16.sp)
        if (s.missedAcks > 0) Text("⚠ ${s.missedAcks} missed acks", color = Amber, fontSize = 16.sp)
        s.lastError?.let { Text("✕ $it", color = if (s.state == RadioState.FAILED) RedOr else DSub, fontSize = 16.sp) }
    }
}

private fun Modifier.dashed(c: Color) = this.then(Modifier.drawBehind2(c))
private fun Modifier.drawBehind2(c: Color) = this.drawBehind {
    drawRoundRect(c, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(28f)) }

/** SPEC §3: n pulses, one strip crossing per 1.6 s, TX left→right / RX right→left; reduced motion = filled bar n/6; none = dotted line. */
@Composable
private fun TrafficStrip(n: Int, col: Color, motion: Boolean, rx: Boolean, failed: Boolean) {
    val phase = if (motion && n > 0) rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "p").value else 0f
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val y = size.height / 2
        when {
            failed -> drawLine(col.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 3f)
            n == 0 -> drawLine(DSub, Offset(0f, y), Offset(size.width, y), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f)))
            !motion -> { drawLine(Color(0xFF333333), Offset(0f, y), Offset(size.width, y), 8f); drawLine(col, Offset(0f, y), Offset(size.width * n / 6f, y), 8f) }
            else -> { drawLine(Color(0xFF333333), Offset(0f, y), Offset(size.width, y), 3f)
                for (i in 0 until n) { val f = (phase + i.toFloat() / n) % 1f; drawCircle(col, 9f, Offset(size.width * (if (rx) 1 - f else f), y)) } }
        }
    }
}

/** Settings › Mesh › Radios (SPEC §4 wording) + the mesh switch (OFF by default; asks for permissions only when turned on). */
@Composable
fun RadiosSettingsBlock() {
    val ctx = LocalContext.current; var tick by remember { mutableIntStateOf(0) }; tick
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { MeshPrefs.load(ctx); runCatching { MeshRuntime.sync(ctx) }; tick++ }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { MeshRuntime.sync(ctx); tick++ }
    // 0.6.74: re-check radios every 2 s while this block is on screen (Wi-Fi/Bluetooth switched in quick settings).
    LaunchedEffect(MeshPrefs.enabled) { while (MeshPrefs.enabled) { kotlinx.coroutines.delay(2000); runCatching { MeshRuntime.sync(ctx) }; tick++ } }   // 0.6.75 (Skippy M1): guarded
    @Composable fun Tog(label: String, sub: String?, v: Boolean, set: (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(v, { set(it); MeshPrefs.save(ctx); tick++ }); Text("  $label", color = Fg, fontSize = 16.sp) }
        sub?.let { Text(it, color = Color.LightGray, fontSize = 16.sp) } }
    Text("Radios", color = Fg, fontWeight = FontWeight.Bold)
    Tog("Mesh (experimental, phone-to-phone over Bluetooth and Wi-Fi)", "Off by default. Turning it on asks for Bluetooth and Wi-Fi (Nearby devices / Location) permission.", MeshPrefs.enabled) { on ->
        MeshPrefs.enabled = on
        if (on && !MeshRuntime.hasAllPermissions(ctx)) ask.launch(MeshRuntime.permissions()) else MeshRuntime.sync(ctx) }
    MeshPrefs.warnings["mesh.enabled"]?.let { Text("\u26A0 $it", color = Color(0xFFFFB300), fontSize = 16.sp) }
    MeshStatus134(tick)   // vc134 MA-1..4 (was MeshStatusCard)
    Tog("Radio diagnostics", "Show what each radio is doing: sending, speed, peers and battery use. Uses extra battery.", MeshPrefs.diagnostics) { MeshPrefs.diagnostics = it }
    Tog("Animate traffic", "Pulses show data moving. Off = still bars. Also off when Android \"Remove animations\" is on.", MeshPrefs.animate) { MeshPrefs.animate = it }
    Tog("Show all devices (All)", "Off: the mesh map and device list show only phones, BugOutToolKit peers, computers/tablets, wearables and audio.", MeshPrefs.showAllDevices) { MeshPrefs.showAllDevices = it }
    MeshPrefs.warnings["mesh.showAllDevices"]?.let { Text("⚠ $it", color = Color(0xFFFFB300), fontSize = 16.sp) }
    // 0.6.52 #1: permanent per-device transfer history (default ON); off stops recording and offers Clear
    LaunchedEffect(Unit) { Transfers.init(ctx); tick++ }
    var confirmClear by remember { mutableStateOf(false) }
    Tog("Keep transfer history", "Saves each send and receive (file, size, time, speed) on this phone only, under a hashed device ID. Off = nothing saved or logged.", Transfers.keep) { Transfers.setKeep(ctx, it) }
    // 0.6.53 (tinkabot 6, Perseus): Clear is always available; retention default 30 days
    Row(verticalAlignment = Alignment.CenterVertically) { Text("Keep for", fontSize = 16.sp, color = Color.LightGray)
        listOf(7, 30, 90, 0).forEach { d -> FilterChip(Transfers.days == d, { Transfers.setDays(ctx, d); tick++ }, { Text(if (d == 0) "Forever" else "$d days", fontSize = 16.sp) }, Modifier.padding(start = 4.dp)) } }
    TextButton({ confirmClear = true }, enabled = Transfers.all.isNotEmpty()) { Text("Clear history (${Transfers.all.size})") }
    if (confirmClear) AlertDialog({ confirmClear = false }, confirmButton = { TextButton({ Transfers.clear(ctx); confirmClear = false; tick++ }) { Text("Clear") } },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Keep") } }, title = { Text("Clear transfer history?") }, text = { Text("Deletes all ${Transfers.all.size} saved transfers on this phone. Can't be undone.") })
    Tog("Dim when battery is low", "Below 20%: no motion, updates every 5 s.", MeshPrefs.dimLowBattery) { MeshPrefs.dimLowBattery = it }
    if (MeshRuntime.loraAttached) {   // 0.6.35: LoRa stays hidden unless a radio is attached
        Tog("LoRa (Meshtastic radio)", "Off by default. Uses the attached radio.", MeshPrefs.loraEnabled) { MeshPrefs.loraEnabled = it }
        MeshPrefs.warnings["mesh.lora.enabled"]?.let { Text("⚠ $it", color = Color(0xFFFFB300), fontSize = 16.sp) } }
    Text("For testing. Turn off to save battery in a real emergency.", color = Amber, fontSize = 16.sp)
    Text("Radios keep working either way. This only hides the view.", color = Color.Gray, fontSize = 16.sp)
    if (MeshPrefs.diagnostics) TextButton({ open = true }) { Text("Open radio diagnostics") }
    var pair by remember { mutableStateOf(false) }   // 0.6.36
    TextButton({ pair = true }) { Text("Bluetooth pair & test (send app over Bluetooth)") }
    if (pair) BtPairScreen { pair = false }
    if (open) RadioDiagnosticsScreen { open = false }
}

/** 0.6.74 mesh peers/status: each transport (Bluetooth, Wi-Fi Direct) with on/off, discovering, peer count and plain-language
 *  problems (warn, never block), then every peer with the transport it was seen on. */
@Composable
fun MeshStatusCard(tick: Int) {
    val ctx = LocalContext.current; tick
    val st = MeshRuntime.status(ctx); val peers = MeshRuntime.peers()
    Column(Modifier.fillMaxWidth().border(1.dp, Color.Gray, RoundedCornerShape(8.dp)).padding(10.dp).semantics { contentDescription = "Mesh status" }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Mesh status", color = Fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        st.forEach { t ->
            val state = when { !t.on -> "Off"; t.discovering -> "On \u00B7 looking for phones"; else -> "On" }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.label, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false); Spacer(Modifier.width(10.dp))   // 0.6.75: "Wi-Fi Direct" never wraps
                Text(state, color = if (t.on) Cyan else DSub, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text("${t.peers} ${if (t.peers == 1) "peer" else "peers"}", color = Fg, fontSize = 18.sp) }
            t.problems.forEach { Text("\u26A0 $it", color = Amber, fontSize = 16.sp) } }
        Text(if (peers.isEmpty()) "No phones found yet." else "Phones found (${peers.size})", color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        peers.take(30).forEach { p -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.name + if (p.bugout) " \u00B7 BugOutToolKit" else "", color = Fg, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Text("via ${p.transport}", color = Cyan, fontSize = 16.sp) } }
        Text("Wi-Fi Direct finds phones only; messages still go over Bluetooth in this build.", color = DSub, fontSize = 16.sp) }
}

/** MESH-PLAN §9 LOCKED pop-up: silent resume; one pop-up after all radios down for the debounce; auto-clears; DRILL label in drills. */
@Composable
fun MeshOutagePopup() {
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000)
        if (!MeshPrefs.enabled || MeshRuntime.node == null) { shown = null; continue }
        MeshRuntime.outage.debounceSec = MeshPrefs.outageDebounceSec
        val pending = MeshRuntime.node?.queue?.isNotEmpty() == true
        val vis = MeshRuntime.outage.update(MeshRuntime.anyRadioUp() || !pending, System.currentTimeMillis(), MeshRuntime.drill)
        shown = if (vis) MeshRuntime.outage.text else null } }
    shown?.let { t -> AlertDialog(onDismissRequest = { MeshRuntime.outage.dismiss(); shown = null }, confirmButton = { TextButton({ MeshRuntime.outage.dismiss(); shown = null }) { Text("OK") } },
        title = { Text(if (t.startsWith("DRILL")) "DRILL: connection lost" else "Connection lost") }, text = { Text(t) }) }
}
