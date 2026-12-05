package com.skiiwa.bugout

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/* 0.6.76. All layouts here adapt: dp/sp only, fillMaxWidth/weight, FlowRow wrapping, no fixed widths, font scale respected. */

/** Family screen settings: routing switch (OFF by default, the ONLY place to turn it on) + add members by hand. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilySetupBlock(mapCenter: LatLon?) {
    val ctx = LocalContext.current
    Text("Family routing: ${if (FamilyStore.routingOn) "ON" else "OFF"}", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (FamilyStore.routingOn) "Family cards and routes are on." else "Off: no family cards, routes or routing at startup.",
            color = Color.LightGray, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(FamilyStore.routingOn, { FamilyStore.setRouting(ctx, it) }) }
    if (FamilyStore.members.isEmpty()) Text("No family members yet. Add the people (and pets) you want to find in an emergency.", color = Fg, fontSize = 18.sp)
    var open by remember { mutableStateOf(false) }; var editing by remember { mutableStateOf<StoredMember?>(null) }; var del by remember { mutableStateOf<StoredMember?>(null) }
    FamilyStore.members.forEach { m -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${m.name} · ${m.type.label}" + (if (m.lat == null) " · no spot yet" else ""), color = Fg, fontSize = 18.sp, modifier = Modifier.weight(1f))
        TextButton({ editing = m; open = true }) { Text("Edit", fontSize = 16.sp) }
        TextButton({ del = m }) { Text("Delete", fontSize = 16.sp) } } }
    del?.let { d -> AlertDialog({ del = null }, confirmButton = { Button({ FamilyStore.remove(ctx, d.name); del = null }) { Text("Delete", fontSize = 18.sp) } },
        dismissButton = { TextButton({ del = null }) { Text("Cancel", fontSize = 18.sp) } }, text = { Text("Delete ${d.name} from your family list?", fontSize = 18.sp) }) }
    if (!open) Button({ editing = null; open = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("+ Add family member", fontSize = 18.sp) }
    else key(editing) {
        val e = editing
        var name by remember { mutableStateOf(e?.name ?: "") }; var type by remember { mutableStateOf(e?.type) }; var spot by remember { mutableStateOf(false) }
        OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Name", fontSize = 16.sp) }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, color = Fg))
        Text("Type", color = Fg, fontSize = 16.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MemberType.entries.forEach { t -> FilterChip(type == t, { type = t }, { Text(t.label, fontSize = 18.sp, softWrap = false) }, Modifier.heightIn(min = 48.dp)) } }
        Row(Modifier.fillMaxWidth().clickable(enabled = mapCenter != null) { spot = !spot }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(spot, { spot = it }, enabled = mapCenter != null)
            Text(if (mapCenter != null) "Their spot = the map center now (optional; mesh updates it later)" else FamilySpot.PICK_FIRST, color = Fg, fontSize = 16.sp, modifier = Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ open = false; editing = null }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Cancel", fontSize = 18.sp) }
            Button({ val t = type ?: return@Button; val c = if (spot) mapCenter else null
                e?.let { if (!it.name.equals(name.trim(), true)) FamilyStore.remove(ctx, it.name) }
                FamilyStore.add(ctx, if (c != null) StoredMember(name.trim(), t, c.lat, c.lng, "set on map", System.currentTimeMillis())
                    else StoredMember(name.trim(), t, e?.lat, e?.lng, e?.place ?: "", e?.atMs ?: 0L)); open = false; editing = null },
                Modifier.weight(1f).heightIn(min = 52.dp), enabled = name.isNotBlank() && type != null) { Text(if (e != null) "Save" else "Add", fontSize = 18.sp) } }
    }
}

/** Family pin "Message": one big-text sheet. Pre-fills my spot (lat/lon + map link), time, and route/destination. Chris presses Send. */
object FamilyMsg {
    const val PREVIEW = "This exact text will be sent:"
    fun locLabel(on: Boolean) = if (on) "Location ON: exact coordinates included" else "Location OFF: no coordinates"
    val QUICK = listOf("Come to me", "Go to shelter", "Stay put", "Head to [dest]", "On my way", "ETA", "Safe", "Need help")
    fun body(quick: String?, free: String, me: LatLon?, dest: String?, etaMin: Int?, nowMs: Long = System.currentTimeMillis(), withLoc: Boolean = true): String = buildList {
        quick?.let { add(it.replace("[dest]", dest ?: "the destination") + (if (it == "ETA" && etaMin != null) ": about $etaMin min" else "")) }
        if (free.isNotBlank()) add(free.trim())
        if (withLoc) add(if (me != null) "My location: %.5f, %.5f https://www.openstreetmap.org/?mlat=%.5f&mlon=%.5f#map=16/%.5f/%.5f".format(me.lat, me.lng, me.lat, me.lng, me.lat, me.lng) else "My location: no GPS fix")
        add("Time: " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(nowMs)))
        dest?.let { add("Heading to: $it" + (etaMin?.let { e -> ", ETA ~$e min" } ?: "")) } }.joinToString("\n")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyMessageSheet(to: String, me: LatLon?, dest: String?, etaMin: Int?, onMesh: (String) -> Int, onClose: () -> Unit, initial: String = "",
                       onDraft: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    // 0.6.77 #4: the draft, chip and location choice survive rotation.
    var quick by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var free by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial) }
    var withLoc by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    // 0.6.78 #4: last mesh result; kept until the next Send so "Queued" never vanishes while typing.
    var meshResult by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    val notSent = MeshSend.status(meshResult) != null
    androidx.compose.ui.window.Dialog(onClose) {
        Column(Modifier.fillMaxWidth().background(Color(0xFF15171A), RoundedCornerShape(14.dp)).padding(14.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Message $to", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FamilyMsg.QUICK.forEach { q -> FilterChip(quick == q, { quick = if (quick == q) null else q },
                    { Text(q.replace("[dest]", dest ?: "dest"), fontSize = 20.sp, softWrap = false) }, Modifier.heightIn(min = 52.dp)) } }
            OutlinedTextField(free, { free = it.take(200); onDraft(free) }, Modifier.fillMaxWidth(), label = { Text("Add a line (optional)", fontSize = 16.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, color = Color.White))
            // 0.6.77 #3: default stays ON, but the toggle is a loud, labeled band, not a small checkbox line.
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).background(if (withLoc) Color(0xFF5A3A00) else Color(0xFF2A2D31), RoundedCornerShape(8.dp))
                .clickable { withLoc = !withLoc }.padding(horizontal = 8.dp).testTag("msg:loc"), verticalAlignment = Alignment.CenterVertically) {
                Switch(withLoc, { withLoc = it }); Spacer(Modifier.width(8.dp))
                Text(FamilyMsg.locLabel(withLoc), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)) }
            val body = FamilyMsg.body(quick, free, me, dest, etaMin, withLoc = withLoc)
            // 0.6.77 #3: the exact text (coordinates included) is shown before either send path.
            Text(FamilyMsg.PREVIEW, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(body, color = Color.White, fontSize = 18.sp, modifier = Modifier.fillMaxWidth().background(Color(0xFF0B0C0E), RoundedCornerShape(6.dp))
                .padding(8.dp).testTag("msg:preview"))
            MeshSend.status(meshResult)?.let { Text(it, color = Color(0xFFFFE082), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("msg:notsent")) }
            Button({ val r = onMesh(body); if (MeshSend.reached(r)) onClose() else meshResult = r }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                enabled = quick != null || free.isNotBlank()) { Text("Send (mesh)", fontSize = 20.sp) }
            OutlinedButton({ runCatching { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, body), "Send to $to")) }; onClose() },
                Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = quick != null || free.isNotBlank()) { Text(if (notSent) "Share instead" else "Send another way (share)", fontSize = 20.sp) }
            TextButton(onClose, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel", fontSize = 18.sp) }
        }
    }
}

/** Start-from picker (Chris 11:43): GPS (default with a fix), From history (recents + saved, Home/Work), New address.
 *  Also carries Set as Home / Set as Work for the picked place (0c). */
@Composable
fun StartFromSheet(dest: Place, hasFix: Boolean, saved: List<Place>, home: LatLon?, onGps: () -> Unit, onFrom: (String, LatLon) -> Unit,
                   onSearch: suspend (String) -> List<Places.Hit>, onSetHome: () -> Unit, onSetWork: () -> Unit, onClose: () -> Unit) {
    var mode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }; val scope = rememberCoroutineScope()   // 0.6.77 #4
    androidx.compose.ui.window.Dialog(onClose) {
        Column(Modifier.fillMaxWidth().background(Color(0xFF15171A), RoundedCornerShape(14.dp)).padding(14.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("To: ${dest.name}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Start from", color = Color.LightGray, fontSize = 18.sp)
            @Composable fun Big(t: String, sub: String?, enabled: Boolean = true, primary: Boolean = false, on: () -> Unit) =
                (if (primary) Button(on, Modifier.fillMaxWidth().heightIn(min = 64.dp), enabled = enabled) { Column { Text(t, fontSize = 20.sp); sub?.let { Text(it, fontSize = 16.sp) } } }
                 else OutlinedButton(on, Modifier.fillMaxWidth().heightIn(min = 64.dp), enabled = enabled) { Column { Text(t, fontSize = 20.sp, color = Color.White); sub?.let { Text(it, fontSize = 16.sp, color = Color.LightGray) } } })
            Big("📍 My GPS location", if (hasFix) null else "No GPS fix. Pick history or type an address.", hasFix, primary = hasFix, on = onGps)
            Big("🕘 From history", "Recents, Home, Work, saved", primary = false) { mode = 1 }
            Big("⌕ New address", null) { mode = 2 }
            if (mode == 1) { home?.let { h -> Big("🏠 Home", null) { onFrom("Home", h) } }
                saved.forEach { p -> Big((if (p.name == Places.WORK) "💼 " else "★ ") + p.name, null) { onFrom(p.name, p.at) } }
                QuickPickSection { n, at -> onFrom(n, at) } }
            if (mode == 2) { var q by remember { mutableStateOf("") }; var res by remember { mutableStateOf<List<Places.Hit>>(emptyList()) }
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Start address", fontSize = 16.sp) }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, color = Color.White))
                Button({ scope.launch { res = onSearch(q) } }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = q.isNotBlank()) { Text("Search", fontSize = 18.sp) }
                res.forEach { h -> Big(h.place.name, h.line) { onFrom(h.place.name, h.place.at) } } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onSetHome, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("🏠 Set as Home", fontSize = 16.sp, color = Color.White) }
                OutlinedButton(onSetWork, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("💼 Set as Work", fontSize = 16.sp, color = Color.White) } }
            TextButton(onClose, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel", fontSize = 18.sp) }
        }
    }
}

/** 0.6.79: "their spot = map center" needs a spot the user panned to; otherwise the row says how to pick one. */
object FamilySpot { const val PICK_FIRST = "Their spot: pan the Map to where they are first, then come back and check this (optional)." }

/** 0.6.79 (tinkabot): the Group sheet showed v0.4.0 placeholder rows (me, Sam, grid coords, Engine 12) with Demo mode off. Now demo-only. */
object GroupSheet {
    const val EMPTY = "No group yet. Family members you add (People) and mesh contacts will show here."
    fun rows(demo: Boolean): List<String> = if (demo) DemoData.GROUP else listOf(EMPTY)   // 0.6.89 #9: sample rows live in the debug source set
}
