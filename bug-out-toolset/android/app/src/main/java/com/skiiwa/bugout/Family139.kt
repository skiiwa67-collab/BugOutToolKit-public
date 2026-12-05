package com.skiiwa.bugout

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc139 item 8 (Emergency v1-d + v1-d-a): "Family & friends" in the Bug Out sheet. Location comes only from peers' own messages
 *  received over the in-person Wi-Fi link (Compose139 inbox), never from Contacts or a new location call; no new permission. No 911. */
object Family139 {
    const val TITLE = "Family & friends"; const val HELPER = "Route to anyone sharing location over mesh."
    const val EMPTY = "No one is sharing location yet."; const val MESH_LINK = "Settings › Mesh"; const val ROUTE_ALL = "Route all"
    const val ROW_DP = 72; const val LIVE_MS = 5 * 60_000L; const val RECENT_MS = 30 * 60_000L; const val DIVIDER = 0xFF009E73
    // v1-d-a FIX-1 Day text; Night as v1-d.
    const val LIVE_DAY = 0xFF006B4F; const val RECENT_DAY = 0xFF1A1A1A; const val LAST_DAY = 0xFF5F6368; const val AMBER = 0xFFE69F00
    const val LIVE_NIGHT = 0xFF009E73; const val RECENT_NIGHT = 0xFFE69F00; const val LAST_NIGHT = 0xFF8A8A8A
    enum class Age(val icon: String) { LIVE("●"), RECENT("◐"), LAST("○"), NONE("⊘") }
    data class Peer(val name: String, val at: LatLon?, val timeMs: Long?)
    data class Row(val p: Peer, val age: Age, val km: Double?)
    fun age(timeMs: Long?, now: Long, at: LatLon?) = when { at == null || timeMs == null -> Age.NONE; now - timeMs < LIVE_MS -> Age.LIVE; now - timeMs <= RECENT_MS -> Age.RECENT; else -> Age.LAST }
    fun chipText(a: Age, timeMs: Long?, now: Long) = when (a) { Age.LIVE -> "Live"; Age.RECENT -> "Recent"; Age.NONE -> "No location"
        Age.LAST -> "Last seen " + (timeMs?.let { java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(it)) } ?: "") }
    fun chipColor(a: Age, night: Boolean): Long = when (a) { Age.LIVE -> if (night) LIVE_NIGHT else LIVE_DAY; Age.RECENT -> if (night) RECENT_NIGHT else RECENT_DAY; else -> if (night) LAST_NIGHT else LAST_DAY }
    fun iconColor(a: Age, night: Boolean): Long = if (a == Age.RECENT) AMBER else chipColor(a, night)
    /** CT-5: Live first, then by distance (no fix last), ties A–Z. */
    fun rows(ps: List<Peer>, me: LatLon?, now: Long): List<Row> = ps.map { p -> Row(p, age(p.timeMs, now, p.at), if (me != null && p.at != null) haversineKm(me, p.at) else null) }
        .sortedWith(compareBy<Row>({ if (it.age == Age.LIVE) 0 else 1 }, { it.km ?: Double.MAX_VALUE }, { it.p.name.lowercase() }))
    fun ago(timeMs: Long?, now: Long) = timeMs?.let { val m = ((now - it) / 60_000).coerceAtLeast(0); if (m < 1) "just now" else if (m < 60) "$m min ago" else "${m / 60} h ago" }
    fun status(r: Row, now: Long) = listOfNotNull(r.km?.let { Us.dist(it) }, ago(r.p.timeMs, now), if (r.p.at != null) "via mesh" else null).joinToString(" · ").ifEmpty { "No location" }
    fun a11y(r: Row, now: Long) = "${r.p.name}, ${r.km?.let { Us.dist(it) } ?: "no location"}, ${ago(r.p.timeMs, now) ?: chipText(r.age, null, now)}, Route button"
    /** CT-6: everyone with a fix in nearest-neighbour order from [me]; no-fix peers are returned separately for the confirm. */
    fun routeAll(rows: List<Row>, me: LatLon?): Pair<List<Peer>, List<Peer>> { val left = rows.filter { it.p.at != null }.map { it.p }.toMutableList(); val out = mutableListOf<Peer>()
        var cur = me ?: left.firstOrNull()?.at
        while (left.isNotEmpty()) { val n = left.minBy { p -> cur?.let { haversineKm(it, p.at!!) } ?: 0.0 }; out += n; left -= n; cur = n.at }
        return out to rows.filter { it.p.at == null }.map { it.p } }
    fun confirm(n: Int) = "Route to $n people?"
    fun initials(n: String) = n.split(' ', '(').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    /** Peers = the newest location each sender put in a received message. */
    fun peers(ctx: Context): List<Peer> = Compose139.inbox(ctx).mapNotNull { (_, m) -> m.from?.let { f -> m.at?.let { Peer(f, it, m.timeMs) } } }.distinctBy { it.name }
}

@Composable fun FamilySection139(me: LatLon?, night: Boolean, onRoute: (String, LatLon) -> Unit, onPeer: (String) -> Unit, onMesh: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current; val now = remember { System.currentTimeMillis() }
    val rows = remember { Family139.rows(Family139.peers(ctx), me, now) }; var ask by remember { mutableStateOf(false) }
    val ink = Fg; val sub = Color(0xFFCFD3DA)
    Column(Modifier.fillMaxWidth().alpha(if (night) 0.85f else 1f).testTag("emergency:family"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(Family139.TITLE, color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(Family139.DIVIDER)))
        Text(Family139.HELPER, color = sub, fontSize = 16.sp)
        if (rows.isEmpty()) { Text(Family139.EMPTY, color = ink, fontSize = 16.sp, modifier = Modifier.testTag("family:empty"))
            TextButton(onMesh, Modifier.heightIn(min = 48.dp).testTag("family:mesh")) { Text(Family139.MESH_LINK, fontSize = 16.sp) } }
        rows.forEach { r -> Row(Modifier.fillMaxWidth().heightIn(min = Family139.ROW_DP.dp).clickable { onPeer(r.p.name) }.semantics(mergeDescendants = true) { contentDescription = Family139.a11y(r, now) }.testTag("family:row"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).background(Color(0xFF2A3038), CircleShape), contentAlignment = Alignment.Center) { Text(Family139.initials(r.p.name), color = ink, fontSize = 16.sp) }
            Column(Modifier.weight(1f)) { Text(r.p.name, color = ink, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text(r.age.icon, color = Color(Family139.iconColor(r.age, true)), fontSize = 16.sp)
                    Text(Family139.chipText(r.age, r.p.timeMs, now), color = Color(Family139.chipColor(r.age, true)), fontSize = 16.sp, modifier = Modifier.testTag("family:chip")) }
                Text(Family139.status(r, now), color = sub, fontSize = 16.sp) }
            Button({ r.p.at?.let { onRoute(r.p.name, it) } }, Modifier.heightIn(min = 48.dp).alpha(if (r.p.at == null) 0.38f else 1f).testTag("family:route"), enabled = r.p.at != null) { Text("Route", fontSize = 16.sp) } } }
        if (rows.any { it.p.at != null }) OutlinedButton({ ask = true }, Modifier.heightIn(min = 48.dp).testTag("family:routeAll")) { Text(Family139.ROUTE_ALL, fontSize = 16.sp) }
    }
    if (ask) { val (go, skip) = Family139.routeAll(rows, me)
        AlertDialog({ ask = false }, title = { Text(Family139.confirm(go.size), fontSize = 18.sp) },
            text = { Text("Order: " + go.joinToString(" → ") { it.name } + (if (skip.isNotEmpty()) "\nNo location, left out: " + skip.joinToString { it.name } else "") +
                "\nStarts with the nearest; pick the next one from this list when you get there.", fontSize = 16.sp) },
            confirmButton = { TextButton({ ask = false; go.firstOrNull()?.let { onRoute(it.name, it.at!!) } }, Modifier.testTag("family:routeAllGo")) { Text("Route", fontSize = 16.sp) } },
            dismissButton = { TextButton({ ask = false }) { Text("Cancel", fontSize = 16.sp) } }) }
}
