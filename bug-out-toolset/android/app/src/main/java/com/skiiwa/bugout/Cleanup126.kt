package com.skiiwa.bugout

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** vc126c item 3 A (f8fc1170 §A, Saxon c5cac6d1 C-5): one-button voice cycle Full → Turns only → Off → Full (NavVoice.setMode). */
object VoiceCycle126 {
    fun next(m: VoiceMode) = when (m) { VoiceMode.FULL -> VoiceMode.TURNS; VoiceMode.TURNS -> VoiceMode.OFF; VoiceMode.OFF -> VoiceMode.FULL }
    fun icon(m: VoiceMode) = when (m) { VoiceMode.FULL -> "🔊"; VoiceMode.TURNS -> "🔉"; VoiceMode.OFF -> "🔇" }
    const val TOAST_MS = 1_200L
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun VoiceCycleButton126() { val c = LocalContext.current
    var toast by remember { mutableStateOf<String?>(null) }; var list by remember { mutableStateOf(false) }
    LaunchedEffect(toast) { if (toast != null) { delay(VoiceCycle126.TOAST_MS); toast = null } }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // setMode(OFF) already stops TTS; Turns-only / Full never cut the current utterance (C-5).
        Box(Modifier.size(48.dp).combinedClickable(onLongClick = { list = true }) { val n = VoiceCycle126.next(NavVoice.mode); NavVoice.setMode(c, n); toast = n.label }
            .semantics { contentDescription = "Voice: ${NavVoice.mode.label}" }.testTag("nav:voice"), contentAlignment = Alignment.Center) { Text(VoiceCycle126.icon(NavVoice.mode), fontSize = 22.sp) }
        toast?.let { Text(it, color = TC.ink, fontSize = 16.sp, modifier = Modifier.testTag("nav:voice-toast")) } }
    if (list) AlertDialog({ list = false }, confirmButton = { TextButton({ list = false }) { Text("Done", fontSize = 16.sp) } }, text = { Column { VoiceSettingsBlock() } }) }

/** vc126c item 3 B: Family fields, role and "Who would we ask?" (smart notify engine is later). Data stays in prefs "family" (allowBackup=false). */
object Fam126 {
    val RELS = listOf("Parent", "Grandparent", "Aunt/Uncle", "Cousin", "Sibling", "Friend", "Custom")
    const val ROLE = "ownerRole"; const val PARENT = "Parent"
    fun rel(m: StoredMember) = m.rel ?: when (m.type.role) { FamilyRole.PARENT -> "Parent"; else -> if (m.type == MemberType.GRANDPARENT) "Grandparent" else if (m.type == MemberType.FRIEND) "Friend" else "Custom" }
    fun trust(m: StoredMember) = (m.trust ?: 3).coerceIn(1, 5)
    fun maxMi(m: StoredMember) = (m.maxMi ?: 25).coerceIn(1, 500)
    /** C-2: the device owner is a Parent by default; only a Parent edits. */
    fun role(c: Context) = c.getSharedPreferences("family", 0).getString(ROLE, PARENT) ?: PARENT
    fun canEdit(role: String) = role == PARENT
    /** Preview: trust high→low, then nearer first (unknown distance last). */
    fun whoToAsk(ms: List<StoredMember>, me: LatLon?): List<StoredMember> = ms.filter { it.type.role != FamilyRole.PET && it.type.role != FamilyRole.CHILD }
        .sortedWith(compareByDescending<StoredMember> { trust(it) }.thenBy { d(it, me) ?: Double.MAX_VALUE })
    fun d(m: StoredMember, me: LatLon?): Double? = if (me == null || m.lat == null || m.lng == null) null else haversineKm(me, LatLon(m.lat, m.lng)) * 0.621371
    fun locText(me: LatLon) = "My location: https://maps.google.com/?q=%.5f,%.5f".format(java.util.Locale.US, me.lat, me.lng)
    fun favorText(kind: String) = "Could you help? $kind"
    /** C-4: only ever the system share/SMS chooser, after the in-app confirm. */
    fun shareIntent(text: String) = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Send with…")
}

@Composable fun FamilyRows126(me: LatLon?) { val c = LocalContext.current; LaunchedEffect(Unit) { FamilyStore.load(c) }
    val edit = Fam126.canEdit(Fam126.role(c)); var card by remember { mutableStateOf<StoredMember?>(null) }; var confirm by remember { mutableStateOf<String?>(null) }
    FamilyStore.members.forEach { m -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("fam126:${m.name}"), verticalAlignment = Alignment.CenterVertically) {
        Text("👤", fontSize = 20.sp, modifier = Modifier.width(32.dp)); Text(m.name, color = TC.ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(Fam126.rel(m), color = TC.ink, fontSize = 16.sp, modifier = Modifier.border(BorderStroke(1.dp, TC.ink2), RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
        Box(Modifier.size(48.dp).clickable { me?.let { confirm = Fam126.locText(it) } }.semantics { contentDescription = "Send my location to ${m.name}" }, contentAlignment = Alignment.Center) { Text("📍", fontSize = 20.sp) }
        Box(Modifier.size(48.dp).clickable { confirm = Fam126.favorText("Pick up kid / errand") }.semantics { contentDescription = "Ask ${m.name} a favor" }, contentAlignment = Alignment.Center) { Text("🙋", fontSize = 20.sp) }
        Box(Modifier.size(48.dp).clickable { card = m }.semantics { contentDescription = "More for ${m.name}" }, contentAlignment = Alignment.Center) { Text("⋮", color = TC.ink, fontSize = 22.sp) } } }
    if (FamilyStore.members.isNotEmpty()) { Text("Who would we ask?", color = TC.ink2, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
        Fam126.whoToAsk(FamilyStore.members, me).take(5).forEachIndexed { i, m -> Text("${i + 1}. ${m.name} · trust ${Fam126.trust(m)}" + (Fam126.d(m, me)?.let { " · " + Us.dist(it / Us.MI_PER_KM) } ?: ""), color = TC.ink, fontSize = 16.sp) } }
    confirm?.let { t -> AlertDialog({ confirm = null }, title = { Text("Send this?", fontSize = 18.sp) }, text = { Text(t, fontSize = 16.sp) },
        confirmButton = { TextButton({ confirm = null; runCatching { c.startActivity(Fam126.shareIntent(t)) } }, Modifier.testTag("fam126:confirm")) { Text("Choose app", fontSize = 16.sp) } },
        dismissButton = { TextButton({ confirm = null }) { Text("Cancel", fontSize = 16.sp) } }) }
    card?.let { m0 -> var m by remember(m0) { mutableStateOf(m0) }
        AlertDialog({ card = null }, title = { Text(m.name, fontSize = 18.sp) }, text = { Column {
            if (!edit) Text("Read only: only a Parent can edit.", color = TC.ink2, fontSize = 16.sp)
            Text("Relationship", color = TC.ink2, fontSize = 16.sp)
            @OptIn(ExperimentalLayoutApi::class) FlowRow { Fam126.RELS.forEach { r -> FilterChip(Fam126.rel(m) == r, { if (edit) m = m.copy(rel = r) }, { Text(r, fontSize = 16.sp) }, enabled = edit) } }
            Text("Trust ${Fam126.trust(m)} (notify order)", color = TC.ink, fontSize = 16.sp)
            Slider(Fam126.trust(m).toFloat(), { if (edit) m = m.copy(trust = it.toInt()) }, valueRange = 1f..5f, steps = 3, enabled = edit)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Pick up kids", fontSize = 16.sp, color = TC.ink, modifier = Modifier.weight(1f)); Switch(m.pickup == true, { m = m.copy(pickup = it) }, enabled = edit) }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Emergency contact", fontSize = 16.sp, color = TC.ink, modifier = Modifier.weight(1f)); Switch(m.emergency == true, { m = m.copy(emergency = it) }, enabled = edit) }
            Text("Max distance for asks: " + Us.dist(Fam126.maxMi(m) / Us.MI_PER_KM), color = TC.ink, fontSize = 16.sp)
            Slider(Fam126.maxMi(m).toFloat(), { if (edit) m = m.copy(maxMi = it.toInt()) }, valueRange = 1f..100f, enabled = edit) } },
            confirmButton = { TextButton({ if (edit) FamilyStore.add(c, m); card = null }) { Text(if (edit) "Save" else "Close", fontSize = 16.sp) } }) } }

/** vc126c item 3 C: Developer options extras (call site inside `if (BuildConfig.DEBUG)`). Satellite row is UI only: no source wired (C-1, gate f1d5bf2d). */
object Dev126 { val SAT = listOf("USGS", "TomTom-debug"); var sat by mutableStateOf("USGS"); const val PHRASE = "In half a mile, take exit 35A onto I-35W." }
@Composable fun DevRows126() { DevVoice139(); DevSat139() }
/** vc139 item 6: Voice card body: Off / Turns only / Full segments (48dp) + outlined "Speak test phrase". */
@Composable fun DevVoice139() { val c = LocalContext.current
    Row(Modifier.fillMaxWidth()) { VoiceMode.entries.forEach { m -> FilterChip(NavVoice.mode == m, { NavVoice.setMode(c, m) }, { Text(m.label, fontSize = 16.sp) }, Modifier.weight(1f).padding(end = 4.dp).heightIn(min = 48.dp).testTag("dev:voice-${m.name}")) } }
    androidx.compose.material3.OutlinedButton({ NavVoice.init(c); NavVoice.speak(Dev126.PHRASE) }, Modifier.heightIn(min = 48.dp).testTag("dev:voice-test")) { Text("Speak test phrase", fontSize = 16.sp) } }
/** vc139 item 6: Map data card body: Satellite source segmented control; "UI only, not wired" is a helper line. */
@Composable fun DevSat139() {
    Text("Satellite source", fontSize = 16.sp, color = TC.ink)
    Row(Modifier.fillMaxWidth()) { Dev126.SAT.forEach { s -> FilterChip(Dev126.sat == s, { Dev126.sat = s }, { Text(s, fontSize = 16.sp) }, Modifier.weight(1f).padding(end = 4.dp).heightIn(min = 48.dp).testTag("dev:sat-$s")) } }
    Text(DevCard139.SAT_HELPER, fontSize = 16.sp, color = TC.ink2) }
