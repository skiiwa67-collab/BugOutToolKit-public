package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc127 Da Vinci mesh-remote-peers v1-a (b21ed9c6) + v1-c (735771a2), Saxon gate 4f685180.
 * H-1: header colours ONLY on Settings/Dev > Mesh headers + dividers, always with a text label. Never map/nodes/rows/links.
 * H-2: greys (#37474F/#B0BEC5) and teal #4DB6AC never head a peer list.
 * H-3: link line styles by transport; Cell [4,2] distinct from No-tolls [1,1] and offline link.
 */
object MeshUi127 {
    enum class Hdr(val light: Long, val night: Long) {
        PEERS(0xFF00695C, 0xFF009E73), OFFLINE(0xFF5F6368, 0xFF9AA0A6), PAIR(0xFF4527A0, 0xFFB39DDB),
        LOC(0xFF00695C, 0xFF4DB6AC), XFER(0xFF37474F, 0xFFB0BEC5), ERR(0xFFB0002F, 0xFFFF4D6D) }
    const val DIVIDER_LIGHT = 0xFFDADCE0; const val DIVIDER_NIGHT = 0xFF3C4043

    data class Section(val n: Int, val title: String, val hdr: Hdr, val helper: String, val peerList: Boolean = false)
    /** v1-a D2 order; Dev Options > Mesh mirrors it one-to-one (v1-c E'). */
    val SECTIONS = listOf(
        Section(0, "Radios", Hdr.XFER, "Mesh uses whichever of these is on."),
        Section(1, "Pair a phone", Hdr.PAIR, "Link a new phone with a QR code."),
        Section(2, "Peers", Hdr.PEERS, "People you've paired. Tap one to chat or see details.", peerList = true),
        Section(3, "Remote reach", Hdr.PEERS, "Keeps you linked when you're far apart. Uses mobile data."),
        Section(4, "Location share", Hdr.LOC, "Off until you turn it on."),
        Section(5, "Share the app", Hdr.XFER, "Copy the full app to a nearby phone over Wi-Fi."))
    val OFFLINE_SUBGROUP = Hdr.OFFLINE

    /** H-3 transport line styles (dash in dp; null = solid). */
    enum class Transport(val label: String, val dash: FloatArray?) { BT("Bluetooth", floatArrayOf(1f, 2f)), WIFI("Wi-Fi", null), CELL("Cell", floatArrayOf(4f, 2f)) }
    val NO_TOLLS_DASH = floatArrayOf(1f, 1f)
    val OFFLINE_LINK_DASH = floatArrayOf(8f, 6f)   // MeshGraph PAIRED_SILENT
    fun rowText(t: Transport, relayed: Boolean = false) = if (relayed) "Relayed via MiniME · ${t.label}" else "Direct · ${t.label}"

    /** Dev Options > Mesh flag (v1-c): only item; debug-only, default off. */
    object Dev { var meshRelayUi by mutableStateOf(false); val available get() = BuildConfig.DEBUG
        val ITEMS = mapOf(3 to listOf("meshRelayUi")) }
    fun relayUiVisible(debug: Boolean = BuildConfig.DEBUG) = Presence127.RELAY_SHIPPED || (debug && Dev.meshRelayUi)
}

@Composable fun MeshHeader127(s: MeshUi127.Section, night: Boolean) {
    val c = Color(if (night) s.hdr.night else s.hdr.light)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(24.dp).background(c)); Spacer(Modifier.width(12.dp))
        Text(s.title, color = c, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
}

/** Dev Options > Mesh skeleton (v1-c E'). Caller must only show when MeshUi127.Dev.available. */
@Composable fun DevMesh127(night: Boolean, onBack: () -> Unit) {
    if (!MeshUi127.Dev.available) return
    val txt = if (night) Color(0xFFE0E0E0) else Color(0xFF202124)
    Column(Modifier.fillMaxSize().background(if (night) Color(0xFF121212) else Color.White).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { TextButton(onBack, Modifier.heightIn(min = 48.dp)) { Text("Back", fontSize = 16.sp) }
            Text("Mesh", color = txt, fontSize = 20.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.width(8.dp)); Text("DEBUG BUILD", color = txt, fontSize = 16.sp) }
        MeshUi127.SECTIONS.forEach { s ->
            HorizontalDivider(thickness = 1.dp, color = Color(if (night) MeshUi127.DIVIDER_NIGHT else MeshUi127.DIVIDER_LIGHT))
            MeshHeader127(s, night)
            if (s.n == 3) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("meshRelayUi", color = txt, fontSize = 16.sp); Text("Shows the relay screens before the relay ships.", color = txt, fontSize = 16.sp) }
                Switch(MeshUi127.Dev.meshRelayUi, { MeshUi127.Dev.meshRelayUi = it }) }
            else Text("No dev options here yet.", color = txt, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}
