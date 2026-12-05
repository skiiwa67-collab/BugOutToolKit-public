package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc127 presence (Da Vinci mesh-remote-peers v1 §2, Saxon M-1/M-7, MP-1..MP-3).
 *  Fixes "home devices show when I'm away": a bonded device that hasn't been heard is OFFLINE and is never drawn in the
 *  3D scene; it moves to the Offline tray. State never depends on colour alone (solid / dashed+cell / hollow / tray + label). */
enum class Presence { ONLINE_LOCAL, ONLINE_REMOTE, RECENT, OFFLINE }

object Presence127 {
    const val LOCAL_MS = MeshGraph.SEEN_MS            // 120 s
    const val REMOTE_MS = 5 * 60_000L
    const val RECENT_MS = 60 * 60_000L
    /** MP-3: every relay/remote state and control stays hidden until the relay ships (vc128+). */
    const val RELAY_SHIPPED = false
    val PeerLive = Color(0xFF009E73); val PeerLiveLight = Color(0xFF00695C); val PeerOff = Color(0xFF9AA0A6)

    fun bugout(n: MeshNode) = n.type == DevType.BUGOUT

    /** remoteBeatMs = last relay heartbeat (BugOutToolKit peers only); ignored until the relay ships. */
    fun of(n: MeshNode, now: Long, remoteBeatMs: Long? = null): Presence = when {
        n.reachableNow -> Presence.ONLINE_LOCAL
        RELAY_SHIPPED && bugout(n) && remoteBeatMs != null && now - remoteBeatMs in 0 until REMOTE_MS -> Presence.ONLINE_REMOTE
        n.lastSeenMs > 0 && now - n.lastSeenMs in 0 until RECENT_MS -> Presence.RECENT
        else -> Presence.OFFLINE   // > 60 min, never heard this session, or bonded-only
    }

    fun mins(ms: Long) = (ms / 60_000L).coerceAtLeast(1)
    fun radioWord(n: MeshNode) = when (n.radio) { NodeRadio.BLE_MESH -> "BLE"; NodeRadio.CLASSIC -> "Bluetooth"; NodeRadio.BOTH -> "Bluetooth + BLE" }
    /** MP-1/MP-2: the state is in the words, never colour alone. */
    fun stateText(n: MeshNode, p: Presence, now: Long, remoteBeatMs: Long? = null): String = when (p) {
        Presence.ONLINE_LOCAL -> "nearby · " + radioWord(n)
        Presence.ONLINE_REMOTE -> "via cell · " + mins(now - (remoteBeatMs ?: now)) + " min"
        Presence.RECENT -> "last seen " + mins(now - n.lastSeenMs) + " min ago"
        Presence.OFFLINE -> if (n.lastSeenMs > 0) "last seen " + java.text.SimpleDateFormat("EEE h:mm a", java.util.Locale.US).format(java.util.Date(n.lastSeenMs)) else "not heard yet"
    }
    /** Marker shape per state (MP-1, MP-2). */
    enum class Marker { SOLID, SOLID_CELL_BADGE, HOLLOW, TRAY }
    fun marker(p: Presence) = when (p) { Presence.ONLINE_LOCAL -> Marker.SOLID; Presence.ONLINE_REMOTE -> Marker.SOLID_CELL_BADGE; Presence.RECENT -> Marker.HOLLOW; Presence.OFFLINE -> Marker.TRAY }
    fun kindTag(n: MeshNode) = if (bugout(n)) "BugOutToolKit" else "Bluetooth device"

    /** True when the user narrowed the map to the BugOutToolKit filter only: then only real BugOutToolKit installs draw
     *  (bonded phones without the app no longer sneak in). */
    fun bugoutOnly(filters: Set<RadioType>) = filters.isNotEmpty() && filters.all { it == RadioType.BUGOUT_PEER }

    data class Split(val scene: MeshGraphSample, val tray: List<MeshNode>)
    /** OFFLINE nodes leave the 3D scene (and their links); they are listed in the tray instead. */
    fun split(g: MeshGraphSample, now: Long, bugoutOnly: Boolean = false, beats: Map<String, Long> = emptyMap()): Split {
        val keep = g.nodes.filter { !bugoutOnly || bugout(it) }
        val (off, on) = keep.partition { of(it, now, beats[it.id.hex]) == Presence.OFFLINE }
        val ids = on.map { it.id }.toSet()
        return Split(g.copy(nodes = on, links = g.links.filter { it.a in ids || it.b in ids }, routes = g.routes.filterKeys { it in ids }),
            off.sortedByDescending { it.lastSeenMs })
    }
}

/** Offline tray: collapsed pill bottom-left of the scene (clear of the rose / speed sign), opens a list. 48dp, 16sp, dim surface. */
@Composable
fun OfflineTray127(tray: List<MeshNode>, now: Long, name: (MeshNode) -> String, modifier: Modifier = Modifier) {
    if (tray.isEmpty()) return
    var open by Mesh134::offlineOpen   // vc134 MB-2: hoisted so the rail hides and Back closes it
    DisposableEffect(Unit) { onDispose { Mesh134.offlineOpen = false } }
    Box(modifier.fillMaxSize()) {
        if (!open) Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 16.dp).heightIn(min = 48.dp)
            .background(Color(0xFF121212), RoundedCornerShape(24.dp)).clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("mesh:offlineTray")) {
            Text("Offline (${tray.size})", color = Color(0xFFE0E0E0), fontSize = 16.sp) }
        else Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.5f).background(Color(0xFF121212), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(12.dp).testTag("mesh:offlineSheet")) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Offline (${tray.size})", color = Color(0xFFE0E0E0), fontSize = 18.sp, modifier = Modifier.weight(1f))
                Box(Modifier.heightIn(min = 48.dp).clickable { open = false }.padding(12.dp)) { Text("Close", color = Color(0xFFE0E0E0), fontSize = 16.sp) } }
            Text(Mesh134.OFFLINE_HELP, color = Color(0xFFB8B8B8), fontSize = 16.sp)   // vc134 MB-3
            LazyColumn { items(tray, key = { it.id.hex }) { n -> OfflineRow134(n, name(n), now) } }   // vc134 MB-1: 64dp, 1-line name, no type label
        }
    }
}
