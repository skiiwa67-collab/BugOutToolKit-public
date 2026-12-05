package com.skiiwa.bugout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * vc128 Settings > Mesh canonical layout (Da Vinci v1-a D2 + C helper texts, Saxon gate 4f685180) and Dev Options > Mesh entry (v1-c).
 * Remote reach (section 3) stays hidden until RELAY_SHIPPED (MP-3). Location share is OFF by default and one-shot only (MP-4).
 * App() only calls MeshSettings128() and DevMeshRow128(); screens open as full-screen dialogs from here.
 */
object MeshSettings128 {
    const val PREF = "mesh128"; const val LOC_KEY = "locShare"
    val HELPERS = mapOf(
        1 to listOf("1. Open Settings > Mesh > Pair on the other phone.", "2. One phone shows the code, the other scans it.",
            "3. Check both phones show the same match code, then tap Confirm on both."),
        2 to listOf("Solid line = nearby. Dashed = reached over cell. Hollow dot = offline."),
        4 to listOf("Only paired people you pick can see you.", "Each share sends your location once, after you confirm."))
    const val OFFLINE_HELP = "These people were seen before. They show again when their phone is in reach."
    /** One-shot confirm (MP-4 / M-4): never "until you turn it off". */
    fun confirmText(peer: String) = "Share your location with $peer once? This sends where you are right now, one time. Nothing more is sent unless you share again."
    fun visibleSections() = MeshUi127.SECTIONS.filter { it.n != 3 || Remote127.showRemoteUi() }
    var xferOpen by mutableStateOf(false); var devOpen by mutableStateOf(false)
}

@Composable private fun Row56(label: String, tag: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Fg, fontSize = 16.sp, modifier = Modifier.weight(1f)); Text("›", color = Fg, fontSize = 20.sp) }

@Composable fun MeshSettings128() {
    val ctx = LocalContext.current; val night = SettingsColors.night(Themes.current?.file); val sub = Color(0xFFB8B8B8)
    val prefs = remember { ctx.getSharedPreferences(MeshSettings128.PREF, 0) }
    var loc by remember { mutableStateOf(prefs.getBoolean(MeshSettings128.LOC_KEY, false)) }
    RadioPicker134()   // vc134 MD-1
    MeshSettings128.visibleSections().forEach { s ->
        HorizontalDivider(thickness = 1.dp, color = Color(if (night) MeshUi127.DIVIDER_NIGHT else MeshUi127.DIVIDER_LIGHT))
        MeshHeader127(s, night); Text(s.helper, color = sub, fontSize = 16.sp)
        MeshSettings128.HELPERS[s.n]?.forEach { Text(it, color = sub, fontSize = 16.sp) }
        when (s.n) {
            1 -> Row56("Pair a phone", "mesh128:pair") { MeshOpen.open("bt") }
            2 -> { PeersFocus139(); Row56("Open Mesh 3D", "mesh128:peers") { MeshOpen.open("meshmap") }
                MeshHeader127(MeshUi127.Section(2, "Offline", MeshUi127.OFFLINE_SUBGROUP, ""), night); Text(MeshSettings128.OFFLINE_HELP, color = sub, fontSize = 16.sp) }
            3 -> RemoteReachSection(com.skiiwa.bugout.mesh.ReachSettings(), null) { }
            4 -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Location share", color = Fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Switch(loc, { v -> loc = v; prefs.edit().putBoolean(MeshSettings128.LOC_KEY, v).apply() }, Modifier.testTag("mesh128:loc")) }
            5 -> Row56("Send BugOutToolKit to a phone", "mesh128:xfer") { MeshSettings128.xferOpen = true }
            else -> Unit
        }
    }
    if (MeshSettings128.xferOpen) Dialog({ MeshSettings128.xferOpen = false }, DialogProperties(usePlatformDefaultWidth = false)) { XferScreen128 { MeshSettings128.xferOpen = false } }
}

/** One-shot location confirm (used by the peer share action). */
@Composable fun LocationConfirm128(peer: String, onConfirm: () -> Unit, onCancel: () -> Unit) = AlertDialog(onCancel,
    confirmButton = { TextButton(onConfirm, Modifier.heightIn(min = 48.dp)) { Text("Share once", fontSize = 16.sp) } },
    dismissButton = { TextButton(onCancel, Modifier.heightIn(min = 48.dp)) { Text("Cancel", fontSize = 16.sp) } },
    text = { Text(MeshSettings128.confirmText(peer), fontSize = 16.sp) })

/** Dev Options > Mesh (debug only). */
@Composable fun DevMeshRow128() {
    if (!MeshUi127.Dev.available) return
    val night = SettingsColors.night(Themes.current?.file)
    Row56("Mesh (developer)", "dev:mesh128") { MeshSettings128.devOpen = true }
    if (MeshSettings128.devOpen) Dialog({ MeshSettings128.devOpen = false }, DialogProperties(usePlatformDefaultWidth = false)) { DevMesh127(night) { MeshSettings128.devOpen = false } }
}

/** vc139 item 10: Mesh › lands on Settings › Mesh with Peers brought into view. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun PeersFocus139() { val r = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    Box(Modifier.size(1.dp).then(Modifier.bringIntoViewRequester(r)).testTag("mesh128:peersFocus"))
    LaunchedEffect(MapDetails139.focusPeers) { if (MapDetails139.focusPeers) { kotlinx.coroutines.delay(150); r.bringIntoView(); MapDetails139.focusPeers = false } } }
