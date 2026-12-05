package com.skiiwa.bugout

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc136 item 6: Layers sheet stops. Peek (brightness row) -> Mid (brightness + See-through Panels + rose switch + Reset, map visible) -> Full. */
object Layers136 {
    /** Handle tap cycles peek -> mid -> full -> peek. Returns (full, mid). */
    fun next(full: Boolean, mid: Boolean): Pair<Boolean, Boolean> = when { full -> false to false; mid -> true to false; else -> false to true }
    /** Drag ends one stop up (acc < 0) or down (acc > 0); small drags do nothing. */
    fun drag(full: Boolean, mid: Boolean, acc: Float): Pair<Boolean, Boolean> = when {
        acc < -8f -> if (mid || full) true to false else false to true
        acc > 8f -> if (full) false to true else false to false
        else -> full to mid }
    /** Mid height: SeeThrough bottom + handle + nav inset, never above full. */
    fun midDp(seeThroughBottomDp: Float, handleDp: Float, navDp: Float, fullDp: Float) = (seeThroughBottomDp + 8f + handleDp + navDp).coerceAtMost(fullDp)
}

/** vc136 item 3: the bottom-bar Contacts popup opened a screen whose sheet was left minimized (sheetMin[screen] == true after "Hide"),
 *  so only the collapsed title chip showed and it looked like the menu just closed. Opening from the menu always shows the sheet. */
object Contacts136 {
    fun open(s: Screen, min: MutableMap<Screen, Boolean>, go: (Screen) -> Unit) { min[s] = false; go(s) }
}

/** vc136 item 1: Emergency Route pill + Emergency Routing sheet (Da Vinci emergency-routing v1 / v1-a, Saxon gates). */
object Emergency136 {
    const val TITLE = "Bug Out routing"; const val HELPER = "Get your people and pets out on your own."   // vc137 EB-R1 (v1-b): no dial row
    const val PICK = "Pick a destination"; const val PICK_HELPER = "Where do you need to get to? Tap one."
    const val NEARBY = "Nearby by road"; const val CHOICES = "Route choices"; const val ADVANCED = "Advanced"; const val INFO = "Times from the routing engine"
    const val FILL_DAY = 0xFFF0E442; const val FILL_NIGHT = 0xFFC9BF37; const val PILL_DP = 48; const val ROWS = 5
    const val PICK_C = 0xFF009E73; const val NEARBY_C = 0xFFE0E0E0; const val CHOICES_C = 0xFF9E9E9E
    enum class Dest(val label: String, val glyph: String, val cats: Set<String>) {
        Hospital("Hospital", "✚", setOf("hospital")), Fire("Fire", "♨", setOf("fire")), Police("Police", "⛨", setOf("police")),
        Shelter("Shelter/Water", "⌂", setOf("shelter", "nss_shelter", "water")) }
    fun filter(rows: List<RouteDedup.Row>, d: Dest?) = if (d == null) rows else rows.filter { it.r.h.cat in d.cats }
    fun fill(night: Boolean) = if (night) FILL_NIGHT else FILL_DAY
    fun minLine(r: Reach) = "~${TripEta.dur(r.min)} by road"
    fun why(r: RouteDedup.Row) = if (r.closed) "Listed as closed, check first" else "Go here for ${Hotspots.label(r.r.h.cat).lowercase()} help"
    data class Choice(val id: String, val meaning: String, val cue: String, val recommended: Boolean)
    fun cue(state: String) = "Pick this if " + when (state.lowercase()) { "clear", "open", "ok" -> "you want the plainest way out"; else -> "the other choices look blocked" }
}

// vc137 v1-b: EmergencyPill136 (yellow pill + siren) replaced by BugOutTab137 (Vc137.kt).

@Composable private fun Band136(title: String, helper: String?, color: Long, content: @Composable ColumnScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(color).copy(alpha = 0.14f)).height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Color(color)))
        Column(Modifier.padding(10.dp)) {
            Text(title, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Color(color)))
            helper?.let { Text(it, color = Color(0xFFCFD3DA), fontSize = 16.sp, maxLines = 2) }
            content() } }

@Composable fun EmergencySheet136(rows: List<RouteDedup.Row>, choices: List<Emergency136.Choice>, chips: List<String>, footer: String,
                                  onGo: (Reach) -> Unit, onChoice: (String) -> Unit, picked: String?, advanced: @Composable ColumnScope.() -> Unit, family: @Composable ColumnScope.() -> Unit = {}) {
    val ctx = LocalContext.current; var dest by rememberSaveable { mutableStateOf<String?>(null) }; var more by rememberSaveable { mutableStateOf(false) }
    var adv by rememberSaveable { mutableStateOf(false) }; var info by remember { mutableStateOf(false) }; val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }   // EB-2: focus starts on the destination grid
    Column(Modifier.fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp + NavBar.HEIGHT).testTag("emergency:sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(Emergency136.TITLE, color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text(Emergency136.HELPER, color = Color(0xFFCFD3DA), fontSize = 16.sp)
        family()   // vc139 item 8 (v1-d CT-1): Family & friends above the destination grid
        Band136(Emergency136.PICK, Emergency136.PICK_HELPER, Emergency136.PICK_C) {
            Emergency136.Dest.values().toList().chunked(2).forEachIndexed { ri, pair -> Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { ci, d -> val on = dest == d.name
                    OutlinedButton({ dest = if (on) null else d.name; more = false }, Modifier.weight(1f).heightIn(min = 48.dp).then(if (ri == 0 && ci == 0) Modifier.focusRequester(first) else Modifier).testTag("emergency:dest:${d.name}"),
                        border = BorderStroke(if (on) 2.dp else 1.dp, Color(Emergency136.PICK_C)), colors = ButtonDefaults.outlinedButtonColors(containerColor = if (on) Color(Emergency136.PICK_C).copy(alpha = .3f) else Color.Transparent)) {
                        Text("${d.glyph}\uFE0E ${d.label}", color = Fg, fontSize = 16.sp, maxLines = 1) } } } } }
        Band136(Emergency136.NEARBY, null, Emergency136.NEARBY_C) {
            val list = Emergency136.filter(rows, dest?.let { Emergency136.Dest.valueOf(it) })   // EM-4: real data names only
            if (list.isEmpty()) Text("No places found by road yet.", color = Fg, fontSize = 16.sp)
            (if (more) list else list.take(Emergency136.ROWS)).forEach { row -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("${row.r.h.name} · ${Hotspots.label(row.r.h.cat)}", color = Fg, fontSize = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("${Emergency136.minLine(row.r)} · ${Emergency136.why(row)}", color = Color(0xFFCFD3DA), fontSize = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                Button({ onGo(row.r) }, Modifier.heightIn(min = 48.dp).testTag("emergency:go")) { Text("Go", fontSize = 16.sp) } } }
            if (!more && list.size > Emergency136.ROWS) TextButton({ more = true }, Modifier.heightIn(min = 48.dp)) { Text("Show more", fontSize = 16.sp) } }
        Band136(Emergency136.CHOICES, null, Emergency136.CHOICES_C) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                chips.forEach { c -> Text(c, color = Fg, fontSize = 16.sp, modifier = Modifier.border(1.dp, Color(Emergency136.CHOICES_C), RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) }
                Spacer(Modifier.weight(1f)); Box(Modifier.size(48.dp).clickable { info = true }.semantics { contentDescription = "About route times" }, contentAlignment = Alignment.Center) { Text("ⓘ", color = Fg, fontSize = 20.sp) } }
            choices.forEach { c -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(picked == c.id, onClick = { onChoice(c.id) }), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(picked == c.id, null); Column(Modifier.weight(1f)) {
                    Row { Text(c.meaning, color = Fg, fontSize = 16.sp, maxLines = 1); if (c.recommended) Text("  Recommended", color = Color(Emergency136.PICK_C), fontSize = 16.sp, fontWeight = FontWeight.Bold) }   // EM-2: tag only
                    Text(c.cue, color = Color(0xFFCFD3DA), fontSize = 16.sp, maxLines = 1) } } } }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { adv = !adv }.testTag("emergency:advanced"), verticalAlignment = Alignment.CenterVertically) {
            Text((if (adv) "▾ " else "▸ ") + Emergency136.ADVANCED, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        if (adv) { advanced(); Text(footer, color = Color.Gray, fontSize = 16.sp) } }
    if (info) AlertDialog({ info = false }, title = { Text(Emergency136.INFO, fontSize = 18.sp) }, text = { Text("Minutes come from the offline routing engine for your vehicle and speed limit. $footer", fontSize = 16.sp) },
        confirmButton = { TextButton({ info = false }) { Text("OK", fontSize = 16.sp) } })
}

/** vc136 item 2: Settings rows (SR-1..SR-5) and in-place sub-screens (NV-1..NV-7). */
object Settings136 {
    const val ROW_DP = 56; const val ICON_DP = 40; const val OPEN_DP = 48; const val OPEN_BOX_DP = 40
    const val PEOPLE = 0xFF009E73; const val MAP_DAY = 0xFF616161; const val MAP_NIGHT = 0xFFE0E0E0; const val ALERTS = 0xFFF0E442; const val ALERTS_DAY = 0xFF7A6A00; const val DEV = 0xFF9E9E9E
    /** SR-5 section colours; other areas keep their own tile colour. */
    fun bar(a: Area, night: Boolean): Color = when (a) { Area.Family -> Color(PEOPLE); Area.Routing, Area.Map -> Color(if (night) MAP_NIGHT else MAP_DAY)
        Area.Alerts -> Color(if (night) MAP_NIGHT else MAP_DAY) /* vc137 RC-6: neutral */; Area.Debug -> Color(DEV); else -> a.tile(night) }
    fun iconInk(bg: Color) = if (bg.contrastWith(Color.Black) >= bg.contrastWith(Color.White)) Color.Black else Color.White
    fun onOff(on: Boolean) = if (on) "On" else "Off"
    /** NV: sub-screen opened inside Settings (null = none). Saved across rotation/process death by [save]/[restore]. */
    var sub by mutableStateOf<String?>(null)
    /** NV-5: set by "Open on map"; Back from the map comes back to this sub-screen. */
    var returnTo by mutableStateOf<String?>(null)
    const val FAMILY = "family"; const val OPEN_ON_MAP = "Open on map"
    fun save(b: android.os.Bundle) { b.putString("s136.sub", sub); b.putString("s136.ret", returnTo) }
    fun restore(b: android.os.Bundle?) { b ?: return; sub = b.getString("s136.sub"); returnTo = b.getString("s136.ret") }
    /** NV-6: the only way a Settings row reaches the map. */
    fun openOnMap(from: String, go: () -> Unit) { returnTo = from; go() }
    /** Back on the map: true = handled (back into Settings at [returnTo]). */
    fun backFromMap(goSettings: () -> Unit): Boolean { val r = returnTo ?: return false; returnTo = null; sub = r; SettingsNav.next = Area.Family.route; goSettings(); return true }
}

@Composable fun SettingsRow136(area: Area, summary: String, night: Boolean, onClick: () -> Unit) {
    val bar = Settings136.bar(area, night); val text = if (night) Color(0xFFF2F4F7) else Color(0xFF15181D); val sub = if (night) Color(0xFFB8BEC8) else Color(0xFF4A5260)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {   // SR-4: 12dp gap between sections
        Row(Modifier.fillMaxWidth().heightIn(min = Settings136.ROW_DP.dp).clip(RoundedCornerShape(10.dp)).background(SettingsColors.surface(night))
            .clickable(onClick = onClick).height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}.testTag("settings:h:" + area.title), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(bar)); Spacer(Modifier.width(12.dp))
            Box(Modifier.size(Settings136.ICON_DP.dp).clip(CircleShape).background(bar.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                Text(area.glyph, color = Settings136.iconInk(bar), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(area.title, color = text, fontSize = 18.sp, fontWeight = FontWeight.Bold); Text(summary, fontSize = PinEdit.META_SP, color = sub) }
            OpenBox136(text) }
        Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(if (night) Color(0xFF3A3F47) else Color(0xFFD5D8DD))) } }   // SR-4: 1dp inset divider

/** SR-2: 48dp "Open" target: bold 24sp chevron in a 40dp outlined rounded square. */
@Composable fun OpenBox136(ink: Color) = Box(Modifier.size(Settings136.OPEN_DP.dp).semantics { contentDescription = "Open" }, contentAlignment = Alignment.Center) {
    Box(Modifier.size(Settings136.OPEN_BOX_DP.dp).border(1.5.dp, ink, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { Text("›", color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold) } }

/** SR-3: On/Off text beside a switch. */
@Composable fun OnOffSwitch136(on: Boolean, onChange: (Boolean) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(Settings136.onOff(on), color = Fg, fontSize = 16.sp, modifier = Modifier.padding(end = 8.dp)); Switch(on, onChange) }

/** NV-4/NV-3: Settings › Contacts › Family / contact list opens here; the map is reached only with "Open on map". */
@Composable fun FamilySub136(n: Int, back: () -> Unit, openOnMap: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = back)
    Column(Modifier.fillMaxWidth().testTag("settings:family136"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(back, Modifier.heightIn(min = 48.dp)) { Text("‹ Contacts", color = Fg, fontSize = 16.sp) }
        Text("Family (${n})", color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(ContactsCard126.familyLine(n, FamilyStore.routingOn), color = Color.LightGray, fontSize = 16.sp)
        Text("Family members are added and edited on the map's People sheet.", color = Fg, fontSize = 16.sp)
        Button(openOnMap, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings:openOnMap")) { Text(Settings136.OPEN_ON_MAP, fontSize = 16.sp) } } }

/** vc136 item 4: Contacts sheets restyle (CS-1..CS-7). */
object Sheets136 {
    const val BAR = 0xFF009E73; const val GEAR_EMPTY = "No gear yet. Add what you carry above."
    fun title(name: String, n: Int) = "$name ($n)"
}

@Composable fun Card136(header: String, helper: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Row(modifier.fillMaxWidth().border(1.dp, Color(0xFF5A606A), RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Color(Sheets136.BAR)))
        Column(Modifier.padding(10.dp)) { Text(header, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            helper?.let { Text(it, color = Color(0xFFCFD3DA), fontSize = 16.sp) }; content() } }

@Composable fun Empty136(t: String) = Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) { Text(t, color = Fg, fontSize = 16.sp, textAlign = TextAlign.Center) }

@Composable fun GroupSheet136(rows: List<String>) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp + NavBar.HEIGHT),
    verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val members = rows.filter { it != GroupSheet.EMPTY }
    Text(Sheets136.title("Group", members.size), color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Card136("Members", null) { if (members.isEmpty()) Empty136("No group yet.") else members.forEach { r ->
        Text(r, color = Fg, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp)); Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF3A3F47))) } }
    Card136("Where members come from", "Family members you add (People) and mesh contacts will show here.") {} }

/** CS-6: Gear UI moved out of MainActivity (same list, parser, mic and Add). */
@Composable
fun InventorySheet(inv: SnapshotStateList<InvItem>, modifier: Modifier = Modifier, expanded: Boolean = true, onToggle: () -> Unit = {}) {
    var text by remember { mutableStateOf("") }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { text = (text + " " + it).trim() } }
    val ctx = LocalContext.current
    Column(modifier.fillMaxWidth().then(if (expanded) Modifier.fillMaxHeight(0.55f) else Modifier.wrapContentHeight())
        .background(Color(0xFF1A1F27), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).padding(horizontal = 12.dp)) {
        Box(Modifier.fillMaxWidth().padding(6.dp), contentAlignment = Alignment.Center) { ExpandChip(open = expanded, label = Sheets136.title("Gear", inv.size), onToggle = onToggle) }
        if (expanded) Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("gear:field"), placeholder = { Text("e.g. a jug of water and some potato chips") }, singleLine = false, maxLines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what you have")
                    runCatching { speech.launch(i) }.onFailure { Toast.makeText(ctx, "Voice input not available; use the keyboard mic", Toast.LENGTH_SHORT).show() } },
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("gear:speak")) { Text("🎤\uFE0E Speak", fontSize = 16.sp) }
                Button({ parseInventory(text).forEach { n -> val idx = inv.indexOfFirst { it.name.equals(n.name, true) }
                    if (idx >= 0) inv[idx] = inv[idx].copy(qty = inv[idx].qty + n.qty) else inv.add(n) }; text = "" }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("gear:add")) { Text("Add", fontSize = 16.sp) } }
            Card136("Your gear", null) {
                if (inv.isEmpty()) Empty136(Sheets136.GEAR_EMPTY)
                inv.toList().forEachIndexed { i, it -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(it.name, color = Fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { if (it.qty > 1) inv[i] = it.copy(qty = it.qty - 1) else inv.removeAt(i) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("−") }
                    Text("${it.qty}", color = Fg, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 10.dp))
                    OutlinedButton(onClick = { inv[i] = it.copy(qty = it.qty + 1) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("+") } }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF3A3F47))) } } } } }

/** vc136 item 9 (Chris 13:09): Dev Options tilt sliders. Debug builds override Tilt134 live and persist; release always uses the defaults. */
object Tilt136 {
    const val HEADER = "Camera tilt"; const val HELPER = "Start can't be more than Max."; const val PREF = "tilt136"; const val K_START = "start"; const val K_MAX = "max"; const val MIN = 0f; const val TOP = 60f; const val STEPS = 0
    var start by mutableStateOf(Tilt134.LOW); var max by mutableStateOf(Tilt134.HIGH)
    fun clamp(s: Double, m: Double): Pair<Double, Double> { val a = Math.round(s.coerceIn(0.0, 60.0)).toDouble(); return a to Math.round(m.coerceIn(0.0, 60.0)).toDouble().coerceAtLeast(a) }
    fun set(s: Double, m: Double) { clamp(s, m).let { (a, b) -> start = a; max = b } }
    /** v1-a: Start can never exceed Max; moving one pushes the other. */
    fun moveStart(v: Double) { val a = Math.round(v.coerceIn(0.0, 60.0)).toDouble(); start = a; if (max < a) max = a }
    fun moveMax(v: Double) { val b = Math.round(v.coerceIn(0.0, 60.0)).toDouble(); max = b; if (start > b) start = b }
    val TICKS = listOf(0, 15, 30, 45, 60); const val RESET = "Reset to 30° / 60°"
    fun reset() { start = Tilt134.LOW; max = Tilt134.HIGH }
    fun readout() = "Start ${start.toInt()}° · Max ${max.toInt()}°"
    fun load(c: android.content.Context, debug: Boolean) { if (!debug) { reset(); return }
        val p = c.getSharedPreferences(PREF, 0); set(p.getFloat(K_START, Tilt134.LOW.toFloat()).toDouble(), p.getFloat(K_MAX, Tilt134.HIGH.toFloat()).toDouble()) }
    fun save(c: android.content.Context) { c.getSharedPreferences(PREF, 0).edit().putFloat(K_START, start.toFloat()).putFloat(K_MAX, max.toFloat()).apply() }
}

@Composable fun TiltDev136() { val c = LocalContext.current; val bar = Color(Settings136.DEV)   // vc136 item 9: own "Camera tilt" section, top of Dev Options, Settings-rows treatment (3e8e3adf)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).border(2.dp, bar, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 4.dp).testTag("dev:tilt")) {
        Text(Tilt136.HEADER, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TC.ink, modifier = Modifier.heightIn(min = 48.dp).semantics { heading() }.wrapContentHeight(Alignment.CenterVertically))
        Text(Tilt136.readout(), fontSize = 16.sp, color = TC.ink, modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).testTag("dev:tilt-readout"))
        HorizontalDivider(color = bar)
        Text(Tilt136.HELPER, fontSize = 16.sp, color = TC.ink2)   // DA-4 asks 14sp; V0675 floor is 16sp
        TiltSlider136("Start tilt", Tilt136.start, "dev:tilt-start") { Tilt136.moveStart(it); Tilt136.save(c) }
        HorizontalDivider(color = bar)
        TiltSlider136("Max tilt", Tilt136.max, "dev:tilt-max") { Tilt136.moveMax(it); Tilt136.save(c) }
        HorizontalDivider(color = bar)
        OutlinedButton({ Tilt136.reset(); Tilt136.save(c) }, Modifier.heightIn(min = 48.dp).testTag("dev:tilt-reset")) { Text(Tilt136.RESET, fontSize = 16.sp) } } }

@Composable private fun TiltSlider136(label: String, v: Double, tag: String, onMove: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(label, fontSize = 16.sp, color = TC.ink, modifier = Modifier.weight(1f)); Text("${v.toInt()}°", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TC.ink, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.testTag("$tag-value")) }
    Slider(v.toFloat(), { onMove(it.toDouble()) }, valueRange = Tilt136.MIN..Tilt136.TOP, steps = Tilt136.STEPS, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Tilt136.TICKS.forEach { Text("|$it°", fontSize = 16.sp, color = TC.ink2) } } }   // ticks every 15°
