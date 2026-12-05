package com.skiiwa.bugout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc134 item 6: Mesh UI cleanup v1 (Da Vinci, "scary menus"). Pure rules here; composables below (App() size). */
object Mesh134 {
    const val STATE_MAX_LINES = 2; const val TEXT_MIN_DP = 160; const val ROW_MIN_DP = 64; const val PICK_ROW_DP = 56; const val FAB_FADE_MS = 150
    const val OFFLINE_HELP = "Phones in range show here once they're heard."
    const val NOT_HEARD = "not heard yet"
    /** MA-1: one full-width row per radio: label + a state line under it. */
    fun stateLine(on: Boolean, discovering: Boolean, peers: Int): String =
        (when { !on -> "Off"; discovering -> "On · looking for phones"; else -> "On" }) + " · " + peers + (if (peers == 1) " peer" else " peers")
    /** MA-4: state is an icon AND text, never colour alone. */
    fun stateIcon(on: Boolean) = if (on) "●" else "○"
    /** MB-1: "not heard yet" or "heard N min ago". */
    fun heard(lastSeenMs: Long, now: Long): String = if (lastSeenMs <= 0) NOT_HEARD else ((now - lastSeenMs).coerceAtLeast(0) / 60_000).let { m ->
        when { m < 1 -> "heard just now"; m < 60 -> "heard $m min ago"; m < 1440 -> "heard ${m / 60} h ago"; else -> "heard ${m / 1440} d ago" } }
    fun typeIcon(t: DevType) = when (t) { DevType.PHONE, DevType.BUGOUT -> "📱"; DevType.COMPUTER -> "💻"; DevType.AUDIO, DevType.WEARABLE -> t.glyph; else -> "📡" }
    /** TalkBack line: "Bluetooth device, Chris's Razr, not heard yet". */
    fun talk(name: String, lastSeenMs: Long, now: Long) = "Bluetooth device, $name, ${heard(lastSeenMs, now)}"
    /** MB-2: the Offline tray / any sheet open -> FABs hidden. */
    var offlineOpen by mutableStateOf(false)
    fun fabsShown(anySheetOpen: Boolean) = !anySheetOpen
    fun fabAlpha(shown: Boolean) = if (shown) 1f else 0f

    /** MD-1 radio mode picker. Cellular relay stays disabled ("Not available yet") until Sentinel clears it. */
    enum class Mode(val label: String, val helper: String, val enabled: Boolean) {
        AUTO("Auto", "Picks the best radio for you", true), BLUETOOTH("Bluetooth", "Short range, low battery", true),
        WIFI("Wi-Fi", "Faster, nearby phones", true), CELL("Cellular relay", "Not available yet", false) }
    const val PREF = "mesh134"; const val MODE_KEY = "radioMode"
    var mode by mutableStateOf(Mode.AUTO); private set
    fun load(c: android.content.Context) { mode = parse(c.getSharedPreferences(PREF, 0).getString(MODE_KEY, null)) }
    fun parse(s: String?): Mode = Mode.entries.firstOrNull { it.name == s && it.enabled } ?: Mode.AUTO
    fun pick(c: android.content.Context, m: Mode): Boolean { if (!m.enabled) return false; mode = m; c.getSharedPreferences(PREF, 0).edit().putString(MODE_KEY, m.name).apply(); return true }

    /** MC-1/MC-2 checklist steps: strip the old "1. " prefixes; sub-bullets stay with their step. */
    data class Step(val n: Int, val text: String, val done: Boolean, val current: Boolean)
    fun steps(lines: List<String>, doneCount: Int = 0): List<Step> { var i = 0
        return lines.mapNotNull { l -> if (l.startsWith("  ")) null else { i++; Step(i, l.trim(), i <= doneCount, i == doneCount + 1) } } }

    val Ink = Color(0xFFE0E0E0); val Sub = Color(0xFFB8B8B8); val Neutral = Color(0xFF3A3F44); val RadiosTint = Color(0xFF26323A)
    val WordWrap = TextStyle(lineBreak = LineBreak.Simple, hyphens = Hyphens.None)
}

/** MA-1..4: Settings › Mesh status, full-width rows (replaces the narrow table). */
@Composable fun MeshStatus134(tick: Int) { val ctx = LocalContext.current; tick
    val st = MeshRuntime.status(ctx); val peers = MeshRuntime.peers()
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "Mesh status" }.testTag("mesh134:status")) {
        Text("Status", color = Mesh134.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("What each radio is doing right now.", color = Mesh134.Sub, fontSize = 16.sp)
        st.forEach { t -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).background(Mesh134.RadiosTint).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Mesh134.stateIcon(t.on), color = Mesh134.Ink, fontSize = 18.sp, modifier = Modifier.width(24.dp)); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).widthIn(min = Mesh134.TEXT_MIN_DP.dp)) {
                Text(t.label, color = Mesh134.Ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Mesh134.stateLine(t.on, t.discovering, t.peers), color = Mesh134.Sub, fontSize = 16.sp, maxLines = Mesh134.STATE_MAX_LINES, overflow = TextOverflow.Ellipsis, style = Mesh134.WordWrap)
                t.problems.forEach { Text("⚠ $it", color = Mesh134.Sub, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, style = Mesh134.WordWrap) } } } }
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Mesh134.Neutral)
        Text("Peers", color = Mesh134.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(if (peers.isEmpty()) "No phones found yet." else "Phones found (${peers.size})", color = Mesh134.Sub, fontSize = 16.sp)
        peers.take(30).forEach { p -> Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp)) {
            Text(p.name + if (p.bugout) " · BugOutToolKit" else "", color = Mesh134.Ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("via ${p.transport}", color = Mesh134.Sub, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Mesh134.Neutral)
        Text("Wi-Fi Direct finds phones only; messages still go over Bluetooth in this build.", color = Mesh134.Sub, fontSize = 16.sp, style = Mesh134.WordWrap) }
}

/** MD-1: Settings › Mesh › Radios mode picker (single-select list, 56dp rows). */
@Composable fun RadioPicker134() { val ctx = LocalContext.current; LaunchedEffect(Unit) { Mesh134.load(ctx) }
    Column(Modifier.fillMaxWidth().background(Mesh134.RadiosTint).testTag("mesh134:radios")) {
        Text("Radios", color = Mesh134.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
        Text("Choose how this phone talks to nearby phones.", color = Mesh134.Sub, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
        Mesh134.Mode.entries.forEach { m -> val sel = Mesh134.mode == m
            Row(Modifier.fillMaxWidth().heightIn(min = Mesh134.PICK_ROW_DP.dp).selectable(sel, enabled = m.enabled, role = Role.RadioButton) { Mesh134.pick(ctx, m) }
                .padding(horizontal = 8.dp).testTag("mesh134:mode:${m.name}"), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(sel, null, enabled = m.enabled); Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) { Text(m.label, color = if (m.enabled) Mesh134.Ink else Mesh134.Sub, fontSize = 16.sp, maxLines = 1)
                    Text(m.helper, color = Mesh134.Sub, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) } } } }
}

/** MC-1/MC-2: "How to send" vertical numbered checklist. */
@Composable fun Checklist134(lines: List<String>, doneCount: Int = 0) {
    HorizontalDivider(color = Mesh134.Neutral)
    Column(Modifier.fillMaxWidth().padding(12.dp).testTag("mesh134:checklist")) { Mesh134.steps(lines, doneCount).forEach { s ->
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).background(Mesh134.Neutral, CircleShape), contentAlignment = Alignment.Center) { Text(if (s.done) "✓" else "${s.n}", color = Mesh134.Ink, fontSize = 16.sp) }
            Spacer(Modifier.width(12.dp))
            Text(s.text + if (s.done) " · Done" else "", color = Mesh134.Ink, fontSize = 16.sp, fontWeight = if (s.current) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis, style = Mesh134.WordWrap, modifier = Modifier.weight(1f)) } } }
}

/** MB-1: one Offline row (64dp, 24dp icon, 1-line name, heard line, chevron). */
@Composable fun OfflineRow134(n: MeshNode, name: String, now: Long) =
    Row(Modifier.fillMaxWidth().heightIn(min = Mesh134.ROW_MIN_DP.dp).semantics(mergeDescendants = true) { contentDescription = Mesh134.talk(name, n.lastSeenMs, now) }.testTag("mesh134:off:${n.id.hex}"),
        verticalAlignment = Alignment.CenterVertically) {
        Text(Mesh134.typeIcon(n.type), fontSize = 18.sp, modifier = Modifier.width(24.dp)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(name, color = Mesh134.Ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Mesh134.heard(n.lastSeenMs, now), color = Mesh134.Sub, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Text("›", color = Mesh134.Sub, fontSize = 20.sp, modifier = Modifier.width(24.dp)) }

/** MB-2: FAB alpha with a 150 ms fade (instant under Reduce Motion). */
@Composable fun fabAlpha134(shown: Boolean): Float { val ctx = LocalContext.current
    val a by animateFloatAsState(Mesh134.fabAlpha(shown), if (LayersTheme130.reduceMotion(ctx)) snap() else tween(Mesh134.FAB_FADE_MS), label = "fab134"); return a }

/** ME-1/ME-2 + item 5: Settings › Map › Data (48dp switch row, whole row tappable) and the dev-only demo-data marker (never on the map). */
@Composable fun MapData134() { val c = LocalContext.current; LaunchedEffect(Unit) { SatData134.load(c) }
    Text("Data", color = Mesh134.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(SatData134.stream, role = Role.Switch) { SatData134.set(c, it) }.testTag("settings:satStream"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(SatData134.LABEL, color = Mesh134.Ink, fontSize = 16.sp, style = Mesh134.WordWrap)
            Text(SatData134.HELPER, color = Mesh134.Sub, fontSize = 16.sp, style = Mesh134.WordWrap) }
        Switch(SatData134.stream, null) }
}
