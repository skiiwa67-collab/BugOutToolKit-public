@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.skiiwa.bugout

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup

/** v1-b accent for the two "has choices" controls (Sort pull-down and Filter chip): always-visible fill + 2dp outline. */
object PlacesLook123 {
    data class Accent(val fill: Long, val outline: Long, val label: Long)
    fun accent(f: Fam119.F) = when (f) {
        Fam119.F.LIGHT -> Accent(0xFFE3F0F8, 0xFF0072B2, 0xFF005A8C)
        Fam119.F.DARK -> Accent(0xFF1E3A52, 0xFF7FB8E6, 0xFFE8ECF1)
        Fam119.F.NIGHT -> Accent(0xFF285066, 0xFFD9B98C, 0xFFD9B98C) }
    /** The Places sheet panel (MainActivity Sheet) is #1A1F27 in every skin; Night Ops ink is NIGHT_TAN. */
    const val PANEL = 0xFF1A1F27
    fun ink(f: Fam119.F): Long = if (f == Fam119.F.NIGHT) 0xFFD9B98C else 0xFFE8ECF1   // RouteCol123.NIGHT_TAN
    /** Muted ink for line 2, group headers and the hint: >= 4.5 on the panel in every skin (Saxon AT). */
    fun muted(f: Fam119.F) = if (f == Fam119.F.NIGHT) 0xFFC4A57A else 0xFFB4BCC8
    fun dot(f: Fam119.F) = if (f == Fam119.F.NIGHT) 0xFF8C5470 else Places123.PINK   // Night Ops: dim dots
    const val BLUE = 0xFF7FB8E6   // "Set Home" / "Set Work" routing blue on the dark panel
}

/**
 * 0.6.97 vc123 (2/4): the compact saved-places list (Da Vinci v1 / v1-b / v1-c, Saxon P-1..P-4, Q-1).
 * Home and Work pinned first, then the sorted, filtered rest. No long-press, no swipe.
 */
@Composable
fun PlacesList123(saved: List<Place>, onSaved: (List<Place>) -> Unit, home: LatLon?, me: LatLon?, nav: Boolean, route: List<LatLon>?,
                  addrOf: (LatLon) -> String?, lookUp: (LatLon) -> (() -> Unit)?, go: (Place) -> Unit,
                  setHomeHere: () -> Unit, clearHome: (LatLon) -> Unit, setWorkHere: () -> Unit, clearWork: (Place) -> Unit, edit: (Place) -> Unit, setHomeAt: (LatLon) -> Unit = {}) {
    val c = LocalContext.current
    val f = Fam119.current()
    val ink = Color(PlacesLook123.ink(f)); val muted = Color(PlacesLook123.muted(f))
    var prefs by remember { mutableStateOf(Places126.startPrefs(Places123.loadPrefs(c))) }
    fun put(p: Places123.Prefs) { prefs = p; Places123.savePrefs(c, p) }   // L.2: survives restart
    var q by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Place?>(null) }
    var photoRev by remember { mutableIntStateOf(0) }
    var photoFor by remember { mutableStateOf<Place?>(null) }
    val visRev = Visits123.rev
    val meta = remember(saved) { Places123.loadMeta(c) }
    val visits = remember(saved, visRev) { Visits123.load(c) }
    val work = saved.firstOrNull { it.name == Places.WORK }
    val rest = saved.filter { it.name != Places.WORK && it != pending }
    val items = remember(rest, me, route, nav, photoRev, visits, meta) { rest.map { p -> Places123.Item(p, Places123.metaOf(meta, p), visits[Places123.key(p.at)] ?: Places123.Visit(),
        me?.let { haversineKm(it, p.at) * 1000 }, PinPhotos.has(c, p.at), if (nav) Places123.alongM(route, me, p.at) else null, addrOf(p.at)) } }
    val sort = Places126.sort(prefs.sort, prefs.filter)   // vc126c Recent: most recent first
    val shown = Places123.order(Places126.shown(items, prefs.filter, q, me), sort, me, nav)   // vc126c: visited always shown
    val total = rest.size + (if (work != null) 1 else 0) + (if (home != null) 1 else 0)
    val tap: (Place) -> Unit = { p -> Places123.midNavPick = nav; go(p) }   // P-2: during nav the pick opens the route preview (Start = the explicit tap), never a silent switch

    // Header (56dp): title, count, search-in-list, Sort pull-down, Filter chip
    Row(Modifier.fillMaxWidth().heightIn(min = Places123.HEADER_DP.dp).testTag("places123:header"), verticalAlignment = Alignment.CenterVertically) {
        Text(Places123.headerTitle(total), color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        (if (Places123.noLocation(sort, me)) Places123.NO_LOC else Places123.countText(shown.size, rest.size, prefs.filter, q))?.let {
            Text("  $it", color = muted, fontSize = 16.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).testTag("places123:count")) } }
    // vc126b (f): the chips get their own row; on a narrow Razr / large font they squeezed the title to one letter per line
    val top126 = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var lastSort126 by remember { mutableStateOf<Places123.Sort?>(null) }
    LaunchedEffect(sort) { if (PlaceMenu126.resorted(lastSort126, sort)) runCatching { top126.bringIntoView() }; lastSort126 = sort }   // P-2: back to the top after a re-sort
    Row(Modifier.fillMaxWidth().bringIntoViewRequester(top126), verticalAlignment = Alignment.CenterVertically) {
        SortPull123(sort, nav, f, me != null) { put(prefs.copy(sort = it)) }
        Spacer(Modifier.width(8.dp))
        FilterChip123(prefs.filter, items, f, me != null) { put(prefs.copy(filter = it)) }
        Spacer(Modifier.width(4.dp)); FilterClear126(prefs.filter) { put(prefs.copy(filter = Places123.Filter())) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(q, { q = it }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("places123:find").noAutofill126(), singleLine = true,
            placeholder = { Text("🔍 Find in my places", fontSize = 16.sp) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, color = ink))
        if (q.isNotEmpty()) IconButton({ q = "" }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics { contentDescription = "Clear search" }) { Text("✕", color = ink, fontSize = 18.sp) } }

    // Pinned: Home, then Work (ignore sort and filter; search still matches them) - L.1
    if (Places123.matches(q, "Home", home?.let(addrOf))) {
        val h = home
        if (h == null) SetRow123(Places123.SET_HOME, "home", setHomeHere)
        else PlaceRow123(Place("Home", h), "🏠", null, Places123.distText(me?.let { haversineKm(it, h) * 1000 }, me) + (addrOf(h)?.let { " · $it" } ?: ""), ink, muted, "home", { tap(Place("Home", h)) },
            listOf("Directions" to { tap(Place("Home", h)) }, "Address" to { addr(c, h, addrOf, lookUp) }, "Move Home to the map center" to setHomeHere, "Clear Home" to { clearHome(h) })) }
    if (Places123.matches(q, Places.WORK, work?.at?.let(addrOf))) {
        if (work == null) SetRow123(Places123.SET_WORK, "work", setWorkHere)
        else PlaceRow123(work, "💼", null, Places123.distText(me?.let { haversineKm(it, work.at) * 1000 }, me) + (addrOf(work.at)?.let { " · $it" } ?: ""), ink, muted, "work", { tap(work) },
            listOf("Directions" to { tap(work) }, "Address" to { addr(c, work.at, addrOf, lookUp) }, "Move Work to the map center" to setWorkHere, "Clear Work" to { clearWork(work) })) }
    HorizontalDivider(thickness = 1.dp, color = muted.copy(alpha = 0.5f))
    HiddenRow126(Places126.hidden(items, prefs.filter, q, me), ink) { put(prefs.copy(filter = Places123.Filter())) }   // vc126c
    Places123.hint(sort, visits.count { it.value.count > 0 })?.let {
        Box(Modifier.fillMaxWidth().heightIn(min = Places123.HINT_DP.dp).testTag("places123:hint"), contentAlignment = Alignment.CenterStart) { Text(it, color = muted, fontSize = 16.sp) } }
    if (Places123.effective(sort, me, nav) == Places123.Sort.ALONG && shown.isEmpty()) Text("No saved places ahead within ${Places123.whole(Places123.ALONG_M)} of the route", color = muted, fontSize = 16.sp)
    Places123.lines(shown, sort, me, nav).forEach { l ->
        l.header?.let { Box(Modifier.fillMaxWidth().height(Places123.GROUP_DP.dp), contentAlignment = Alignment.CenterStart) {
            Text(it, color = muted, fontSize = Places123.GROUP_SP.sp, fontWeight = FontWeight.Medium) } }
        l.item?.let { i -> val p = i.p
            val tail = Places123.tail(i, sort, me, nav)
            PlaceRow123(p, null, if (i.photo) p.at else null, Places123.distText(i.m, me) + (tail?.let { " · $it" } ?: "") + (PinEdit.preview(p.note)?.let { " · $it" } ?: ""), ink, muted, p.name, { tap(p) },
                PlaceMenu126.sorted(listOf("Directions" to { tap(p) }, "Address" to { addr(c, p.at, addrOf, lookUp) }, "Rename" to { edit(p) }, "Photo" to { photoFor = p },
                    PlaceMenu126.SET_HOME to { setHomeAt(p.at) }, PlaceMenu126.SET_WORK to { onSaved(Places.upsert(saved, Place(Places.WORK, p.at))) },
                    PlaceMenu126.SHARE to { PlaceMenu126.share(c, p, addrOf(p.at)) },
                    PlaceMenu126.SEND to { Compose139.open = Compose139.For(draft = Compose139.Draft(at = p.at, placeName = p.name)) },   // vc139 item 5
                    "Remove" to { pending?.let { commit(c, saved, it, onSaved) }; pending = p }).filter { it.first != "Remove" || Cycle126.removable(p) }), photoRev) } }

    // P-1: Undo snackbar for 8 s; the delete commits only on expiry. Leaving the sheet / backgrounding / a kill inside the window keeps the place.
    pending?.let { p -> val cur by rememberUpdatedState(saved)
        LaunchedEffect(p) { kotlinx.coroutines.delay(Places123.UNDO_MS); commit(c, cur, p, onSaved); pending = null }
        val bottom = with(LocalDensity.current) { (NavBar.HEIGHT + 16.dp).roundToPx() }
        Popup(alignment = Alignment.BottomCenter, offset = androidx.compose.ui.unit.IntOffset(0, -bottom)) {
            Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().background(Color(0xFF2A2F38), RoundedCornerShape(8.dp)).padding(start = 16.dp).testTag("places123:undo"),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Removed ${p.name}", color = Color(0xFFE8ECF1), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton({ pending = null }, Modifier.heightIn(min = 48.dp).testTag("places123:undoBtn")) { Text("Undo", fontSize = 16.sp, color = Color(PlacesLook123.BLUE), fontWeight = FontWeight.Bold) } } } }
    photoFor?.let { p -> val ph = rememberPinPhoto(p.at, photoRev) { photoRev++ }
        AlertDialog({ photoFor = null }, confirmButton = { TextButton({ photoFor = null }) { Text("Done", fontSize = 16.sp) } }, title = { Text("Photo · ${p.name}", fontSize = 18.sp) },
            text = { PinPhotoRow(ph) }) }
}

private fun commit(c: android.content.Context, saved: List<Place>, p: Place, onSaved: (List<Place>) -> Unit) {
    onSaved(saved.filterNot { it.name == p.name && it.at == p.at }); Visits123.forget(c, Places123.key(p.at)) }

private fun addr(c: android.content.Context, at: LatLon, addrOf: (LatLon) -> String?, lookUp: (LatLon) -> (() -> Unit)?) {
    val a = addrOf(at)
    if (a != null) runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, a), "Address").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    else lookUp(at)?.let { it(); Toast.makeText(c, "Looking up the address…", Toast.LENGTH_SHORT).show() } }

@Composable
private fun SetRow123(label: String, tag: String, onTap: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = Places123.ROW_DP.dp).clickable(onClick = onTap).testTag("place:$tag"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Places123.DOT_DP.dp), contentAlignment = Alignment.Center) { Text(if (tag == "home") "🏠" else "💼", fontSize = 20.sp) }
        Text(label, color = Color(PlacesLook123.BLUE), fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp)) }

@Composable
private fun PlaceRow123(p: Place, icon: String?, photoAt: LatLon?, line2: String, ink: Color, muted: Color, tag: String, onTap: () -> Unit,
                        menu: List<Pair<String, () -> Unit>>, photoRev: Int = 0) {
    val c = LocalContext.current
    val h = Places123.rowDp(LocalDensity.current.fontScale)
    Row(Modifier.fillMaxWidth().heightIn(min = h.dp, max = h.dp).clickable(onClick = onTap).padding(end = 8.dp).testTag("place:$tag"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Places123.DOT_DP.dp), contentAlignment = Alignment.Center) {
            val thumb = photoAt?.let { at -> remember(at, photoRev) { PinPhotos.load(c, at, 120)?.asImageBitmap() } }
            when { thumb != null -> androidx.compose.foundation.Image(thumb, null, Modifier.size(Places123.DOT_DP.dp).background(Color.Black, CircleShape), contentScale = ContentScale.Crop)
                icon != null -> Text(icon, fontSize = 20.sp)
                else -> Box(Modifier.size(16.dp).background(Color(PlacesLook123.dot(Fam119.current())), CircleShape)) } }
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(p.name, color = ink, fontSize = Places123.NAME_SP.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line2, color = muted, fontSize = Places123.LINE2_SP.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Box { var m by remember { mutableStateOf(false) }   // L.4: the ⋮ opens only from its own 48dp target
            IconButton({ m = true }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("place:more:$tag").semantics { contentDescription = "More for ${p.name}" }) { Text("⋮", fontSize = 20.sp, color = ink) }
            DropdownMenu(m, { m = false }) { menu.forEach { (t, a) -> DropdownMenuItem({ Text(t, fontSize = 16.sp) }, { m = false; a() }, Modifier.heightIn(min = 48.dp)) } } } }
}

/** v1-b exposed dropdown: 48dp pill (min 120dp), "Nearest ▾" / "▴" while open; menu right under it, 48dp rows, ✓ on the current choice. */
@Composable
private fun SortPull123(cur: Places123.Sort, nav: Boolean, f: Fam119.F, everFix: Boolean, onPick: (Places123.Sort) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val a = PlacesLook123.accent(f)
    Row(Modifier.heightIn(min = Places123.PILL_DP.dp).widthIn(min = Places123.PILL_MIN_DP.dp).background(Color(a.fill), RoundedCornerShape(24.dp))
        .border(2.dp, Color(a.outline), RoundedCornerShape(24.dp))
        .combinedClickable(onLongClick = { open = true }) { onPick(Cycle126.next(cur, everFix)) }   // vc126b (i): tap cycles, long-press = picker
        .padding(horizontal = 12.dp).testTag("places123:sort")
        .semantics { contentDescription = Cycle126.a11y(cur) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(Cycle126.label(cur), color = Color(a.label), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text("↻", color = Color(a.label), fontSize = 18.sp, modifier = Modifier.padding(start = 4.dp)) }
    DropdownMenu(open, { open = false }, Modifier.widthIn(min = Places123.MENU_MIN_DP.dp)) {
        Places123.sorts(nav).forEach { s -> DropdownMenuItem({ Text(Cycle126.label(s), fontSize = 16.sp) }, { open = false; onPick(s) }, Modifier.heightIn(min = Places123.MENU_ROW_DP.dp).testTag("places123:sort:${s.name}"),
            trailingIcon = { if (s == cur) Text("✓", fontSize = 16.sp) }) } }
}

/** Filter chip, same accent: sources that exist, Has photo (if any), Within 50 mi. Multi-select, persists. */
@Composable
private fun FilterChip123(cur: Places123.Filter, items: List<Places123.Item>, f: Fam119.F, hasFix: Boolean, onSet: (Places123.Filter) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val a = PlacesLook123.accent(f)
    Box(Modifier.heightIn(min = Places123.PILL_DP.dp).background(if (cur.on) Color(Places126.ON_FILL) else Color(a.fill), RoundedCornerShape(24.dp)).border(2.dp, Color(a.outline), RoundedCornerShape(24.dp))
        .clickable { open = true }.padding(horizontal = 12.dp).testTag("places123:filter"), contentAlignment = Alignment.Center) {
        Text(Places123.filterLabel(cur) + " ▾", color = if (cur.on) Color(Places126.ON_TEXT) else Color(a.label), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
    DropdownMenu(open, { open = false }, Modifier.widthIn(min = Places123.MENU_MIN_DP.dp)) {
        DropdownMenuItem({ Text(Places126.RECENT, fontSize = 16.sp) }, { onSet(cur.copy(recent = !cur.recent)) }, Modifier.heightIn(min = 48.dp).testTag("places126:recent"), trailingIcon = { if (cur.recent) Text("✓", fontSize = 16.sp) })   // vc126c: top of the menu
        val srcs = items.map { it.meta.src }.toSet()
        Places123.Src.entries.filter { it in srcs || it in cur.srcs }.forEach { s -> DropdownMenuItem({ Text(s.label, fontSize = 16.sp) },
            { onSet(cur.copy(srcs = if (s in cur.srcs) cur.srcs - s else cur.srcs + s)) }, Modifier.heightIn(min = 48.dp), trailingIcon = { if (s in cur.srcs) Text("✓", fontSize = 16.sp) }) }
        if (items.any { it.photo } || cur.photo) DropdownMenuItem({ Text("Has photo", fontSize = 16.sp) }, { onSet(cur.copy(photo = !cur.photo)) }, Modifier.heightIn(min = 48.dp), trailingIcon = { if (cur.photo) Text("✓", fontSize = 16.sp) })
        DropdownMenuItem({ Text(Pf124.withinLabel(hasFix), fontSize = 16.sp) }, { onSet(cur.copy(within25 = !cur.within25)) }, Modifier.heightIn(min = 48.dp), trailingIcon = { if (cur.within25) Text("✓", fontSize = 16.sp) })
        if (cur.on) DropdownMenuItem({ Text("Clear filter", fontSize = 16.sp) }, { onSet(Places123.Filter()); open = false }, Modifier.heightIn(min = 48.dp)) }
}

/** Q-1 (b): feeds the dwell detector from the raw fix stream (read-only; GPS rate unchanged). */
@Composable
fun VisitWatch123(fix: GpsFix?) {
    val c = LocalContext.current
    LaunchedEffect(Unit) { Visits123.init(c) }
    val cur by rememberUpdatedState(fix)
    val d = remember { Visits123.Dwell() }
    LaunchedEffect(Unit) { var lastT = -1L; var places: List<Place> = emptyList(); var loadedAt = 0L
        while (true) { val f = cur
            if (f != null && f.timeMs != lastT) { lastT = f.timeMs
                val now = System.currentTimeMillis()
                if (now - loadedAt > 60_000L) { places = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Visits123.candidates(c) }; loadedAt = now }
                d.step(places, f.at, f.speedMps, f.timeMs)?.let { k -> Visits123.record(c, k, now) } }
            kotlinx.coroutines.delay(15_000L) } }
}
