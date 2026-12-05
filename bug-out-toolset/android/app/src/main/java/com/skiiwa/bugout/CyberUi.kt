package com.skiiwa.bugout

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.30 PLAN step 2 (first slice): "Something's down" -> 3x3 tiles (>= 96 dp, hollow vs solid + double border) -> status
 *  (default DOWN, three marks) -> privacy box -> Send. Da Vinci cyber-icons-v1. Text labels on every tile (TalkBack). */
@Composable
fun CyberReportBlock(me: LatLon?, home: LatLon?, officialsUp: Boolean) {
    var open by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<LaneFeed.Service>()) }
    var status by remember { mutableStateOf(CyberParams.reportStatusDefault) }
    var noAgencies by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    Button({ open = !open; msg = "" }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(painterResource(R.drawable.ic_cyber_power), null, Modifier.size(24.dp)); Spacer(Modifier.width(8.dp)); Text("Something's down", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    if (!open) { if (msg.isNotEmpty()) Text(msg, color = Color.LightGray, fontSize = 16.sp); return }
    CyberReports.TILES.chunked(3).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        row.forEach { (s, ic) -> val sel = s in picked; val label = CyberReports.tileLabel(s)
            Column(Modifier.weight(1f).heightIn(min = 96.dp)
                .then(if (sel) Modifier.background(NeutralInk, RoundedCornerShape(10.dp)).border(2.dp, Color.Black, RoundedCornerShape(10.dp)).padding(3.dp).border(2.dp, Color.Black, RoundedCornerShape(8.dp))
                      else Modifier.border(2.dp, NeutralInk, RoundedCornerShape(10.dp)))
                .clickable { picked = if (sel) picked - s else picked + s }.semantics { contentDescription = label + if (sel) ", selected" else "" }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(painterResource(ic), null, Modifier.size(40.dp), tint = if (sel) Color.Black else NeutralInk)
                Text((if (sel) "✓ " else "") + label, color = if (sel) Color.Black else NeutralInk, fontSize = 16.sp, maxLines = 1) } } } }
    Row(verticalAlignment = Alignment.CenterVertically) { CyberStatus.entries.forEach { st ->
        FilterChip(st == status, { status = st }, { Icon(painterResource(st.mark), null, Modifier.size(16.dp)); Text(" " + st.label, fontSize = 16.sp) }, Modifier.padding(end = 6.dp)) } }
    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(noAgencies, { noAgencies = it }); Text("Don't send this one to agencies", color = Fg, fontSize = 16.sp) }
    Text(CyberReports.PRIVACY_BOX, color = Color.LightGray, fontSize = 16.sp, modifier = Modifier.border(1.dp, Color.Gray, RoundedCornerShape(6.dp)).padding(8.dp))
    Button({ val at = me ?: home
        msg = if (at == null) "No location yet: report kept off until the phone knows roughly where you are."
        else CyberReports.submit(picked, status, at, System.currentTimeMillis(), home, noAgencies, officialsUp)?.let { CyberReports.statusLine(it) } ?: "Pick at least one."
        if (at != null && picked.isNotEmpty()) { open = false; picked = emptySet(); status = CyberParams.reportStatusDefault; noAgencies = false } },
        Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = picked.isNotEmpty()) { Text("Send") }
    if (msg.isNotEmpty()) Text(msg, color = Color.LightGray, fontSize = 16.sp)
}

/** 0.6.97 W3 (e6f-a §3, mock r8.8-d1): the Cyber card is gone. Its rows live in Privacy, Alerts, Mesh › GPS and Dev Options.
 *  Same keys, same defaults, same prefs file "cyber"; the self-test row is deleted (no reader). Heading "Cyber attack" deleted. */
class CyberRows(val prefs: android.content.SharedPreferences, private val bump: () -> Unit) {
    fun save() { CyberStore.save(prefs); bump() }
}

@Composable
private fun rememberCyberRows(): CyberRows {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("cyber", 0) }
    var tick by remember { mutableIntStateOf(0) }; tick
    LaunchedEffect(Unit) { CyberStore.load(prefs); tick++ }
    return CyberRows(prefs) { tick++ }
}

@Composable
private fun CyTog(c: CyberRows, label: String, sub: String?, v: Boolean, warnKey: String?, tag: String, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            sub?.let { Text(it, color = Color.LightGray, fontSize = 16.sp) } }
        Switch(v, { set(it); c.save() }) }
    warnKey?.let { k -> Tunables.warnings[k]?.let { Text("⚠ $it", color = Color(0xFFFFB300), fontSize = 16.sp) } }
}

/** Privacy: outage reports to agencies, photos, (i) never-uploaded note (old :94/:95), Advanced: your servers (M3, kept as set). */
@Composable
fun CyberPrivacyRows() {
    val c = rememberCyberRows(); var info by remember { mutableStateOf(false) }; var servers by remember { mutableStateOf(false) }
    CyTog(c, "Outage reports to agencies", "Sends outage categories only", CyberSettings.shareReportsToOfficialFeed, null, "privacy:outageAgencies") { CyberSettings.shareReportsToOfficialFeed = it }
    CyTog(c, "Photos with outage reports", "Screens may show account info", CyberSettings.shareRansomScreenPhotos, "cyber.shareRansomScreenPhotos", "privacy:outagePhotos") { CyberSettings.shareRansomScreenPhotos = it }
    TextButton({ info = !info }, Modifier.heightIn(min = 48.dp).testTag("privacy:neverLeaves")) { Text("(i) What never leaves this phone ${if (info) "▾" else "›"}", color = Fg, fontSize = 16.sp) }
    if (info) {
        Text("Never uploaded (not available to change in this version): " + NeverUploadPack.enforced.sorted().joinToString(", "), color = Color.Gray, fontSize = 16.sp)
        Text("Life-safety sends (SOS, 911, mesh SOS, emergency contacts, family, responders) follow the Life safety switches, not this list.", color = Color.Gray, fontSize = 16.sp)
    }
    TextButton({ servers = !servers }, Modifier.heightIn(min = 48.dp).testTag("privacy:yourServers")) { Text("Advanced: your servers ${if (servers) "▾" else "›"}", color = Fg, fontSize = 16.sp) }
    if (servers) {
        @Composable fun Url(label: String, key: String, v: String, set: (String) -> Unit) { var t by remember(v) { mutableStateOf(v) }
            OutlinedTextField(t, { t = it; set(it); c.save() }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Tunables.warnings[key]?.let { Text("⚠ $it", color = Color(0xFFFFB300), fontSize = 16.sp) } }
        Url("Your report server (https://, blank = this phone only)", "crowd.receiverUrl", ReceiverTransports.serverUrl) { ReceiverTransports.setServer(it) }
        Url("Your photo server (https://, blank = photos stay on this phone)", "photo.endpoint", PhotoOutbox.endpoint) { PhotoOutbox.configure(it) }
    }
}

/** Alerts: Hospital/911 groups bar (old :69–70) and a Reports chip that opens the Reports screen. */
@Composable
fun CyberAlertsRows(onReports: () -> Unit) {
    val c = rememberCyberRows()
    CyTog(c, "Hospital/911 needs ${CyberSettings.criticalMinIndependentGroups} groups in grid-down too", "Default off", CyberSettings.criticalGroupsBarMode == CriticalBarMode.BOTH_MODES, "cyber.criticalGroupsBarMode", "alerts:hospital911") {   // 0.6.32; live count 0.6.34
        CyberSettings.criticalGroupsBarMode = if (it) CriticalBarMode.BOTH_MODES else CriticalBarMode.OFFICIALS_UP_ONLY }
    // 0.6.97 6g-b §1: SMS fallback is a Radio-mesh slot with no adapter yet: not drawn; CyberParams.smsFallback kept as-is (Dev › Radio diagnostics lists it).
    FilterChip(false, onReports, { Text("Reports ›", fontSize = 16.sp) }, Modifier.heightIn(min = 48.dp).testTag("alerts:reports"))
}

/** Mesh › GPS: the fake-GPS check (old :67). */
@Composable
fun FakeGpsRow() {
    val c = rememberCyberRows()
    CyTog(c, "Fake-GPS check", "Flags sudden position jumps", CyberParams.gpsSuspectFixDetection, "gps.suspectFixDetection", "mesh:fakeGps") { CyberParams.gpsSuspectFixDetection = it }
}

/** Dev Options › Outage tuning: dependency lags (old :76/:77) and one-report-clear with its confirm (old :84–93). */
@Composable
fun CyberDevRows() {
    val c = rememberCyberRows(); var confirmAllClear by remember { mutableStateOf(false) }
    // 0.6.31 Helios #5 (Chris: tunable): dependency lags; values kept as typed, out-of-range warns.
    @Composable fun Num(label: String, key: String, v: Double, set: (Double) -> Unit) { var t by remember(v) { mutableStateOf(v.toString()) }
        Text(label, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))   // vc139 item 6: label above, "hours" suffix
        OutlinedTextField(t, { t = it; it.toDoubleOrNull()?.let { d -> set(d); c.save() } }, suffix = { Text("hours", fontSize = 16.sp) }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().testTag("dev:num-$key"))
        Tunables.warnings[key]?.let { Text("⚠ $it", color = Color(0xFFFFB300), fontSize = 16.sp) } }
    Num("Power → cell outage lag", "cyber.childLagH.cell", CyberSettings.lagFor(LaneFeed.Service.CELL)) { CyberSettings.setChildLag(LaneFeed.Service.CELL, it) }
    Num("Power → water outage lag", "cyber.childLagH.water", CyberSettings.lagFor(LaneFeed.Service.WATER)) { CyberSettings.setChildLag(LaneFeed.Service.WATER, it) }
    // 0.6.34 Skippy #10: the warning is shown BEFORE one-report-clears can be turned on.
    CyTog(c, "One report can clear an outage", "Off · asks first (spoof risk)", CyberConfidence.allClearRequires == AllClearRule.ANY_REPORT, "cyber.allClearRequires", "dev:oneReportClear") { on ->
        if (on) confirmAllClear = true else CyberConfidence.allClearRequires = AllClearRule.SAME_AS_DOWN }
    if (confirmAllClear) androidx.compose.material3.AlertDialog(onDismissRequest = { confirmAllClear = false },
        title = { Text("Let one report clear an outage?") },
        text = { Text("A single spoofed \"it's back\" report could hide a real outage. Default: an outage clears only with the same confidence and 10-minute hold as \"down\".") },
        confirmButton = { TextButton({ CyberConfidence.allClearRequires = AllClearRule.ANY_REPORT; confirmAllClear = false; c.save() }) { Text("Turn on anyway") } },
        dismissButton = { TextButton({ confirmAllClear = false }) { Text("Keep default") } })
}

/** 0.6.31 FLOWS-cyber-v1 first slice: "Outage status" card on Reports. Level + per-service rows (Down / Reported, not confirmed /
 *  Unknown (few reports)), the root by weight, our feed status line, and bundled offline guidance for each down service. */
@Composable
fun CyberStatusCard(at: LatLon?) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = System.currentTimeMillis() } }
    val (sn, out) = remember(now, CyberReports.mine.size) { CyberLive.evaluate(now, at) }
    Column(Modifier.fillMaxWidth().border(1.dp, Color.Gray, RoundedCornerShape(8.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(CyberLive.headline(sn), color = Fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (out == CyberAlerts.Outcome.MUTED_TO_MAP) Text("Alert sensitivity is Low: shown here, not pushed.", color = Color.LightGray, fontSize = 16.sp)
        Text(CyberFeedStatus.line(ReceiverTransports.serverOn && ReceiverTransports.lastStatus.startsWith("Report server reachable"), null, now)
            .let { if (!ReceiverTransports.serverOn) "No report server set: showing what this phone knows." else it }, color = Color.LightGray, fontSize = 16.sp)
        if (GpsTrack.suspectNow) Text("⚠ " + GpsTrack.SUSPECT_LABEL, color = Color(0xFFFFB300), fontSize = 16.sp)
        // 0.6.34 Skippy #14: official status is shown on its own line; crowd rows are labelled "Ground reports".
        val hosp = AppAlerts.officialFeeds.last["hosp_diversion"]?.items.orEmpty()
        Text("Official · Hospital: " + (if (hosp.isEmpty()) "no live official source yet" else hosp.joinToString("; ") { it.decision.text }), color = Color.LightGray, fontSize = 16.sp)
        Text("Ground reports", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        val (unknown, known) = sn.rows.partition { it.row == CyberLive.Row.UNKNOWN_FEW_REPORTS }
        known.forEach { r -> Text("${CyberReports.tileLabel(r.service)}: ${r.label}", color = if (r.row == CyberLive.Row.DOWN) Fg else Color.LightGray, fontSize = 16.sp) }
        // 0.6.34 Skippy #12: the all-Unknown rows collapse to one line; tap to expand.
        if (unknown.isNotEmpty()) { var open by remember { mutableStateOf(false) }
            Text((if (open) "▾ " else "▸ ") + "No reports yet for ${unknown.size} services", color = Color.LightGray, fontSize = 16.sp, modifier = Modifier.clickable { open = !open })
            if (open) unknown.forEach { r -> Text("   ${CyberReports.tileLabel(r.service)}: ${r.label}", color = Color.LightGray, fontSize = 16.sp) } }
        if (sn.down.isNotEmpty()) { Text("What to do (works offline)", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            CyberConfidence.ranked(sn.down).forEach { s -> Text("• ${CyberReports.tileLabel(s)}: ${CyberGuidance.forService(s)}", color = Fg, fontSize = 16.sp) } }
        if (PhotoOutbox.lastResult.isNotEmpty()) Text(PhotoOutbox.lastResult, color = Color.LightGray, fontSize = 16.sp)
    }
}
