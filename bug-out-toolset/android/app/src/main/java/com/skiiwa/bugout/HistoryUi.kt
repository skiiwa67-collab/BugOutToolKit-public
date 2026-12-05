package com.skiiwa.bugout

import android.app.KeyguardManager
import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** 0.6.67 travel history UI (Da Vinci v1.2.2a mockups 01, 02, 06, 08, 09, 13, 14). Static glyphs, no route_fx motion. */
object HistoryUiState {
    fun locked(c: Context) = ShotOverride.locked || (c.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked
}

private fun hex(s: String) = Color(ThemeCheck.argb(s))
private val cardHex get() = Themes.current.let { HistoryTokens.card(it?.id, it?.c?.get("bg2")) }
private val outlineDp get() = HistoryTokens.outlineDp(Themes.current?.id)

/** Card with the explicit per-theme surface; Light gets a 1dp ink2 outline. */
@Composable fun HCard(modifier: Modifier = Modifier, accentBorder: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    var m = modifier.fillMaxWidth().background(hex(cardHex), shape)
    m = if (accentBorder) m.border(2.dp, TC.accent, shape) else if (outlineDp > 0) m.border(outlineDp.dp, TC.ink2, shape) else m
    Column(m.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

/** FLAG_SECURE on history screens in every build (0.6.96 Sentinel fix 3: the debug exemption is gone). */
@Composable fun SecureWindow() { val act = LocalContext.current as? android.app.Activity ?: return
    DisposableEffect(Unit) { SecureHold.hold(act, SecureHold.HISTORY); onDispose { SecureHold.release(act, SecureHold.HISTORY) } } }   // FLAG_SECURE, counted (0.6.90 #9)

@Composable fun StarGlyph(pinned: Boolean, onToggle: (() -> Unit)?) {
    val col = if (pinned) Color(HistoryTokens.pinColor(cardHex)) else TC.ink2
    Box(Modifier.size(48.dp).let { if (onToggle != null) it.clickable(onClick = onToggle) else it }.semantics { contentDescription = if (pinned) "Pinned. Tap to unpin" else "Not pinned. Tap to pin" }.testTag(if (pinned) "hist:star:filled" else "hist:star:outline"),
        contentAlignment = Alignment.Center) { Text(HistoryTokens.star(pinned), color = col, fontSize = 24.sp) }
}

/** Places-sheet quick pick (01/09/14). Screenshot mode: "Quick picks hidden"; locked: only the unlock text. */
@Composable fun QuickPickSection(onGo: (String, LatLon) -> Unit) {
    val ctx = LocalContext.current; var qp by remember { mutableStateOf<QuickPick?>(null) }
    LaunchedEffect(Unit) { qp = withContext(Dispatchers.IO) {
        val locked = HistoryUiState.locked(ctx)
        if (ShotOverride.on || locked || !HistoryRepo.on(ctx)) History.quickPick(ShotOverride.on, locked, false, emptyList(), emptyList())
        else runCatching { val s = HistoryRepo.get(ctx); History.quickPick(false, false, HistoryRepo.paused(ctx), s.places(), s.trips()) }.getOrElse { e -> if (e is HistoryLocked) QuickPick.Locked() else null } } }
    when (val q = qp) {
        is QuickPick.Hidden -> Text(q.text, color = Color.LightGray, fontSize = 16.sp, modifier = Modifier.testTag("qp:hidden"))
        is QuickPick.Locked -> Text(q.text, color = Color.LightGray, fontSize = 16.sp, modifier = Modifier.testTag("qp:locked"))
        is QuickPick.Items -> if (q.pinned.isNotEmpty() || q.recent.isNotEmpty() || q.paused) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (q.paused) Text(HistoryText.PAUSED, color = Color.LightGray, fontSize = 16.sp)
            Text("Quick pick", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            (q.pinned + q.recent).forEach { p -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onGo(p.label ?: p.name, p.at) }, verticalAlignment = Alignment.CenterVertically) {
                Text(if (p.pinned) HistoryTokens.STAR_PINNED else "⏱\uFE0E", color = if (p.pinned) Color(HistoryTokens.pinColor(cardHex)) else TC.ink2, fontSize = 18.sp, modifier = Modifier.width(32.dp))
                Text(if (p.label == "Home") "Home" else p.name, color = Color.White, fontSize = 18.sp) } } }
        null -> {}
    }
}

@Composable fun HistoryScreen(onReroute: (String, LatLon) -> Unit) {
    SecureWindow()
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var places by remember { mutableStateOf<List<HPlace>>(emptyList()) }; var trips by remember { mutableStateOf<List<HTrip>>(emptyList()) }
    var locked by remember { mutableStateOf(false) }; var notice by remember { mutableStateOf<String?>(null) }; var gen by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(HistoryRepo.on(ctx)) }; var paused by remember { mutableStateOf(HistoryRepo.paused(ctx)) }
    var asked by remember { mutableStateOf(ShotOverride.on || HistoryRepo.firstRunDone(ctx)) }
    var size by remember { mutableStateOf(0L to 0L) }; var undo by remember { mutableStateOf<HTrip?>(null) }
    var clearOpen by remember { mutableStateOf(HistoryIntent.take()) }; var picker by remember { mutableStateOf(ShotOverride.sizePrompt) }
    var q by remember { mutableStateOf("") }; var hits by remember { mutableStateOf<List<HPlace>>(emptyList()) }
    val fixture = remember { ShotOverride.historyFixture(System.currentTimeMillis()) }
    val now = ShotOverride.clockMs(System.currentTimeMillis())
    LaunchedEffect(gen) {
        if (fixture != null) { places = fixture.first; trips = fixture.second; locked = ShotOverride.locked; return@LaunchedEffect }
        withContext(Dispatchers.IO) {
            if (HistoryUiState.locked(ctx)) { locked = true; return@withContext }
            runCatching { val s = HistoryRepo.get(ctx); places = s.places(); trips = s.trips(); size = s.sizeBytes() to s.tripCount(); notice = HistoryRepo.notice; locked = false }
                .onFailure { if (it is HistoryLocked) locked = true } } }
    val shown = trips.filter { it.id != undo?.id }
    val byId = places.associateBy { it.id }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = NavBar.HEIGHT + 8.dp).testTag("history"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (locked) { HCard { Text(HistoryText.LOCKED, color = TC.ink, fontSize = 18.sp, modifier = Modifier.testTag("hist:locked")) }; return@Column }
        notice?.let { n -> HCard { Text(n, color = TC.ink, fontSize = 16.sp); TextButton({ notice = null; HistoryRepo.notice = null }) { Text("OK") } } }
        if (!asked) HCard {
            Text("Save travel history?", color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold); Text(HistoryText.FIRST_RUN, color = TC.ink2, fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ HistoryRepo.setOn(ctx, true); on = true; asked = true }) { Text("History On") }
                OutlinedButton({ HistoryRepo.setOn(ctx, false); on = false; asked = true }) { Text("Off") } } }
        if (paused) Text(HistoryText.PAUSED, color = TC.ink2, fontSize = 16.sp, modifier = Modifier.border(2.dp, TC.ink2, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
        if (picker || History.shouldPrompt(size.first, size.second, now, HistoryRepo.nextPromptAfter(ctx))) SizePicker(places, trips, size.first, onNotNow = { if (!ShotOverride.on) HistoryRepo.notNow(ctx, now); picker = false; gen++ }) { ids ->
            scope.launch { withContext(Dispatchers.IO) { runCatching { History.deleteTrips(HistoryRepo.get(ctx), ids) } }; picker = false; gen++ } }
        History.suggestion(places, trips, now, null, paused, emptyMap())?.let { sp -> HCard(accentBorder = true) {
            Text("↻ You often go to ${sp.name}", color = TC.ink, fontSize = 18.sp)
            Row { TextButton({ if (fixture == null) scope.launch { withContext(Dispatchers.IO) { runCatching { HistoryRepo.get(ctx).putPlace(sp.copy(pinned = true)) } }; gen++ } }) { Text("Pin it") }
                TextButton({ if (fixture == null) scope.launch { withContext(Dispatchers.IO) { runCatching { HistoryRepo.get(ctx).snooze(sp.id, now + History.SNOOZE_MS) } }; gen++ } }) { Text("Not now") } } } }
        OutlinedTextField(q, { q = it; val t = it; scope.launch { hits = if (fixture != null) fixture.first.filter { p -> t.isNotBlank() && p.name.contains(t.trim(), true) }
            else withContext(Dispatchers.IO) { runCatching { History.autocomplete(t, ShotOverride.on, HistoryUiState.locked(ctx)) { s -> HistoryRepo.get(ctx).search(s) } }.getOrDefault(emptyList()) } } },
            Modifier.fillMaxWidth().testTag("hist:search").noAutofill126(), placeholder = { Text("Search history", fontSize = 16.sp) }, singleLine = true)
        hits.forEach { p -> val ts = trips.filter { it.placeId == p.id }
            HCard { Text(p.name, color = TC.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${ts.size} visit${if (ts.size == 1) "" else "s"}" + (ts.maxByOrNull { it.startUtcMs }?.let { " · last " + History.whenText(it, ZoneId.systemDefault(), LocalDate.now(), false) } ?: ""), color = TC.ink2, fontSize = 16.sp) } }
        HCard {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Recent trips", color = TC.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                OutlinedButton({ clearOpen = true }, Modifier.heightIn(min = 48.dp).testTag("hist:clear"), border = androidx.compose.foundation.BorderStroke(2.dp, TC.ink2)) { Text("Clear all…", color = TC.ink) } }
            if (shown.isEmpty()) Text(if (on) "No trips yet. Finished routes show up here." else "History is off.", color = TC.ink2, fontSize = 16.sp)
            val today = LocalDate.now(ZoneId.systemDefault())
            shown.sortedByDescending { it.startUtcMs }.forEach { t -> val p = byId[t.placeId] ?: return@forEach
                HorizontalDivider(color = TC.rule)
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(if (p.label == "Home") "Home" else p.name, color = TC.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                        Text(History.whenText(t, ZoneId.systemDefault(), today, android.text.format.DateFormat.is24HourFormat(ctx)), color = TC.ink2, fontSize = 16.sp)
                        Text("${History.dist(t.distanceM)} · ${History.took(t.tookS)}", color = TC.ink2, fontSize = 16.sp) }
                    StarGlyph(p.pinned) { if (fixture == null) scope.launch { withContext(Dispatchers.IO) { runCatching { val s = HistoryRepo.get(ctx)
                        s.putPlace(p.copy(pinned = !p.pinned, pinOrder = if (p.pinned) 0 else (s.places().maxOfOrNull { it.pinOrder } ?: 0) + 1)) } }; gen++ } }
                    TextButton({ if (fixture == null) { undo = t; scope.launch { delay(History.UNDO_MS); if (undo?.id == t.id) { withContext(Dispatchers.IO) { runCatching { History.deleteTrips(HistoryRepo.get(ctx), listOf(t.id)) } }; undo = null; gen++ } } } },
                        Modifier.size(44.dp).semantics { contentDescription = "Delete trip" }, contentPadding = PaddingValues(0.dp)) { Text("✕", color = TC.ink2) }
                    Button({ onReroute(p.name, p.at) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 10.dp), colors = ButtonDefaults.buttonColors(containerColor = TC.accent, contentColor = if (HistoryTokens.isLightSurface(String.format("#%06X", TC.accent.toArgb() and 0xFFFFFF))) Color.Black else Color.White)) { Text("Re-route", fontSize = 16.sp) } } }
            undo?.let { Row(verticalAlignment = Alignment.CenterVertically) { Text("Trip deleted", color = TC.ink, fontSize = 16.sp, modifier = Modifier.weight(1f)); TextButton({ undo = null }) { Text("Undo") } } }
        }
        HCard {
            Text("History settings", color = TC.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Save history", color = TC.ink, modifier = Modifier.weight(1f)); Switch(on, { on = it; if (!ShotOverride.on) HistoryRepo.setOn(ctx, it) }) }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Pause", color = TC.ink, modifier = Modifier.weight(1f)); Switch(paused, { paused = it; if (!ShotOverride.on) HistoryRepo.setPaused(ctx, it) }) }
            Text("Backup / share: never (locked)", color = TC.ink2, fontSize = 16.sp)
            Text(HistoryText.KEPT, color = TC.ink2, fontSize = 16.sp) }
    }
    if (clearOpen) { var also by remember { mutableStateOf(false) }
        AlertDialog({ clearOpen = false }, properties = ShotPolicy.SECURE_DIALOG, title = { Text("Clear all history?") },
            text = { Column { Text("Deletes all trips and suggestions. Pins and saved routes are kept unless you tick the box.")
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(also, { also = it }); Text(HistoryText.ALSO_PINS) } } },
            confirmButton = { TextButton({ clearOpen = false; if (fixture == null) scope.launch { val r = withContext(Dispatchers.IO) { runCatching { HistoryRepo.clearAll(ctx, also) }.getOrElse { History.ClearResult.Failed() } }
                if (r is History.ClearResult.Failed) notice = r.why; gen++ } }) { Text("Clear all") } },
            dismissButton = { TextButton({ clearOpen = false }) { Text("Cancel") } }) }
}

/** 13: size picker. Nothing pre-selected; "Remove 0 items" disabled; confirm before deleting; Not now = 90 days. */
@Composable fun SizePicker(places: List<HPlace>, trips: List<HTrip>, bytes: Long, onNotNow: () -> Unit, onRemove: (Set<Long>) -> Unit) {
    val rows = remember(places, trips, bytes) { History.buckets(places, trips, if (bytes > 0) bytes else trips.size * 2_000L) }
    var sel by remember { mutableStateOf(emptySet<String>()) }; var confirm by remember { mutableStateOf(false) }
    HCard(Modifier.testTag("hist:size")) {
        Text("History is very large", color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Pick anything you want removed. Nothing is removed unless you choose it.", color = TC.ink2, fontSize = 16.sp)
        val n = rows.filter { it.key in sel }.flatMap { it.tripIds }.toSet()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onNotNow, Modifier.heightIn(min = 48.dp), border = androidx.compose.foundation.BorderStroke(2.dp, TC.ink2)) { Text("Not now", color = TC.ink) }
            Button({ confirm = true }, Modifier.heightIn(min = 48.dp).testTag("hist:remove"), enabled = History.removeEnabled(sel.size)) { Text(History.removeLabel(sel.size)) } } 
        rows.forEach { b -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { sel = if (b.key in sel) sel - b.key else sel + b.key }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(b.key in sel, { sel = if (it) sel + b.key else sel - b.key }); Text("${b.label} · ${if (b.bytes < 100_000) "<0.1" else "%.1f".format(b.bytes / 1e6)} MB", color = TC.ink, fontSize = 18.sp) } }
        if (confirm) AlertDialog({ confirm = false }, properties = ShotPolicy.SECURE_DIALOG, title = { Text("Remove ${n.size} trips?") }, text = { Text("This can't be undone.") },
            confirmButton = { TextButton({ confirm = false; onRemove(n) }) { Text("Remove") } }, dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
    }
}
