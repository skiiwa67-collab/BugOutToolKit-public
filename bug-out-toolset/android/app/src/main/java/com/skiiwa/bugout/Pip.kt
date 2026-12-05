package com.skiiwa.bugout

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.88 PiP v1 (Da Vinci davinci-pip-v1.md + Sentinel addendum). Nav only. GPS is owned by the location FGS (LocationService) and
 *  is never tied to onPause/onResume: entering, being in or leaving PiP never touches GpsHub. Every PiP value comes from live nav state
 *  published by App (PipPublish); nothing here is sample data. */
object PipFeed {
    /** Trip active (route set, not arrived, not ended): the only time auto-enter is on. */
    var active by mutableStateOf(false)
    var inPip by mutableStateOf(false)
    var view by mutableStateOf<PipView?>(null)
    /** PiP "End trip" never ends: it opens the full-screen End confirm. */
    var askEnd by mutableStateOf(false)
    /** Arrival gate result from the slim bar (PiP shows only "Arrived"; auto-enter turns off). */
    var arrived by mutableStateOf(false)
    /** Maneuver card bounds in window coordinates (source rect hint). */
    var cardRect: android.graphics.Rect? = null
    /** Mode to restore on Unmute (voice OFF = muted, same state as Settings / the bar sheet). */
    var unmuteTo = VoiceMode.TURNS
    /** 0.6.96: the measured strip's live input (PipPlan96.kt); null = legacy view. */
    var input by mutableStateOf<PipPlan.In?>(null)
    /** F43: the lethal notice shown as the mark; on PiP exit that notice opens (re-expands in the notice slot). */
    var lethalId: String? = null
    var openAlert by mutableStateOf<String?>(null)
}

data class PipView(val hazard: String? = null, val lethal: Boolean = false, val arrow: String? = null, val dist: String? = null,
                   val road: String? = null, val eta: String? = null,
                   val waiting: Boolean = false, val rerouting: Boolean = false, val arrived: Boolean = false)

object PipModel {
    const val WAIT = "Waiting for GPS"; const val WAIT_SUB = "Route resumes on next fix"; const val REROUTE = "Rerouting"; const val ARRIVED = "Arrived"
    /** A fix older than this is not shown as live (no stale distance). */
    const val STALE_MS = 10_000L
    const val AMBER = 0xFFE69F00; const val LETHAL = 0xFFD55E00; const val NIGHT_BG = 0xFF1A120A
    const val MIN_SP = 16; const val DIST_SP = 28; const val ROAD_SP = 18; const val ETA_SP = 16; const val HAZ_SP = 16; const val ARRIVED_SP = 24; const val WAIT_SP = 18
    /** Pure: live nav values -> what PiP shows. Empty states per spec (no 0 mi, no dashes, no "Unknown road", no "--:--").
     *  0.6.96 (e5 F31): no speed / over-limit row in PiP. */
    fun of(fixAgeMs: Long?, rerouting: Boolean, arrived: Boolean, toNextKm: Double?, step: String?, eta: String?,
           hazards: List<Pair<String, Boolean>> = emptyList()): PipView {
        val hz = hazard(hazards)
        if (arrived) return PipView(arrived = true)
        if (fixAgeMs == null || fixAgeMs > STALE_MS) return PipView(hz?.first, hz?.second == true, waiting = true)
        if (rerouting) return PipView(hz?.first, hz?.second == true, dist = REROUTE, rerouting = true)
        val road = step?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Unknown road", true) }
        return PipView(hz?.first, hz?.second == true, road?.let { NavSpec.arrow(it) }, toNextKm?.takeIf { it > 0 }?.let { Us.dist(it) }, road,
            eta?.takeIf { it.isNotBlank() && !it.contains("--") }) }
    /** 0.6.96 strip input from the same live values (PipPlan96.kt). Notices: lethal names (mark) + the non-lethal count (+N). */
    fun input(v: PipView, hazards: List<Pair<String, Boolean>>, clock: String?, dur: String?, toGo: String?, drill: Boolean,
              thenArrow: String? = null, thenRoad: String? = null, street: String? = null): PipPlan.In { val live = !v.waiting && !v.rerouting && !v.arrived
        // 0.6.96 F48: road + then-turn are Step.street (engine field), never text parsed from the instruction; null = no road text
        return PipPlan.In(v.waiting, v.rerouting, v.arrived, v.arrow, v.dist, street?.takeIf { live && it.isNotEmpty() }, clock?.takeIf { live }, dur?.takeIf { live },
            thenArrow?.takeIf { live && !thenRoad.isNullOrEmpty() }, thenRoad?.takeIf { live && it.isNotEmpty() }, toGo?.takeIf { live }, hazards.filter { it.second }.map { it.first }.distinct(), drill,
            hazards.filter { !it.second }.map { it.first }.distinct().size) }
    /** Hazards whose area is within [AHEAD_KM] of you (alert engine list: drill, reports, semi no-go). */
    const val AHEAD_KM = 2.0
    fun near(hz: List<Hazard>, at: LatLon?): List<Pair<String, Boolean>> = if (at == null) emptyList() else hz.filter { haversineKm(at, it.at) - it.radiusKm <= AHEAD_KM }.map { it.name to it.lethal }
    /** Highest severity only: a lethal one wins; never claims the road is clear. */
    fun hazard(list: List<Pair<String, Boolean>>): Pair<String, Boolean>? = list.firstOrNull { it.second } ?: list.firstOrNull()

    /** Pure: Mute/Unmute action label (title == contentDescription) and which icon (AutoMirrored VolumeOff / VolumeUp). */
    fun muteTitle(muted: Boolean) = if (muted) "Unmute voice" else "Mute voice"
    fun muteIcon(muted: Boolean) = if (muted) R.drawable.ic_pip_volume_up else R.drawable.ic_pip_volume_off
    const val END_TITLE = "End trip"
}

/** Window-level PiP plumbing (Activity side). */
object Pip {
    const val ACT_MUTE = "com.skiiwa.bugout.pip.MUTE"; const val ACT_END = "com.skiiwa.bugout.pip.END"; const val EXTRA_END = "pipEnd"
    fun supported(a: Activity) = Build.VERSION.SDK_INT >= 26 && a.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
    fun params(a: Activity, active: Boolean): PictureInPictureParams { val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).setActions(actions(a))
        PipFeed.cardRect?.let { b.setSourceRectHint(it) }
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(active && !SecureHold.sensitive).setSeamlessResizeEnabled(false)
        return b.build() }
    private fun pi(c: Context, action: String, code: Int) = PendingIntent.getBroadcast(c, code, Intent(action).setClass(c, PipActionReceiver::class.java).setPackage(c.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun actions(c: Context): List<RemoteAction> { val m = NavVoice.muted; val t = PipModel.muteTitle(m)
        return listOf(RemoteAction(Icon.createWithResource(c, PipModel.muteIcon(m)), t, t, pi(c, ACT_MUTE, 71)),
            RemoteAction(Icon.createWithResource(c, R.drawable.ic_pip_end), PipModel.END_TITLE, PipModel.END_TITLE, pi(c, ACT_END, 72))).take(maxActions(c)) }
    private fun maxActions(c: Context) = 2
    /** Called when trip state / mute changes (not every frame). */
    fun update(a: Activity) { if (!supported(a)) return; runCatching { a.setPictureInPictureParams(params(a, PipFeed.active)) } }
    /** API 26-30: Home during a trip enters PiP (onUserLeaveHint). API 31+ uses auto-enter. */
    fun onLeaveHint(a: Activity) { if (Build.VERSION.SDK_INT in 26..30 && PipFeed.active && !SecureHold.sensitive && !a.isFinishing && supported(a)) enter(a, "leaveHint") }
    fun enter(a: Activity, why: String): Boolean = runCatching { a.enterPictureInPictureMode(params(a, PipFeed.active)) }.getOrDefault(false)
        .also { BLog.i("BugOutPip") { "enter($why)=$it" } }
    /** Sentinel: PiP keeps FLAG_SECURE (out of recordings/screenshots) unless Settings > Privacy "Allow screenshots" is on (0.6.94,
     *  decided only by ShotPolicy; never with Vault/History open) or the debug gate-shot toggle (src/debug). Pip never clears the flag. */
    fun secure(a: Activity, inPip: Boolean) {
        // 0.6.90 #9: counted hold; PiP exit releases only its own hold (Vault/History keep theirs)
        if (inPip && !PipHooks.allowShots) SecureHold.hold(a, SecureHold.PIP) else if (!inPip) SecureHold.release(a, SecureHold.PIP) }
    fun resecure(a: Activity) { if (Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode) secure(a, true); ShotPolicy.apply(a) }   // 0.6.94 central decision
    fun onMode(a: Activity, inPip: Boolean) { if (PipFeed.inPip && !inPip) PipFeed.lethalId?.let { PipFeed.openAlert = it }   // F43: PiP exit opens that alert
        PipFeed.inPip = inPip; secure(a, inPip); BLog.i("BugOutPip") { "onPictureInPictureModeChanged=$inPip gps=${GpsHub.gpsOn} fgs=${LocationService.running}" }
        PipHooks.onMode(a, inPip) }
}

/** Non-exported receiver for the two RemoteActions (explicit, immutable PendingIntents). */
class PipActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { when (i.action) {
        Pip.ACT_MUTE -> { if (NavVoice.muted) NavVoice.setMode(c, PipFeed.unmuteTo) else { PipFeed.unmuteTo = NavVoice.mode; NavVoice.setMode(c, VoiceMode.OFF) } }
        Pip.ACT_END -> c.startActivity(Intent(c, MainActivity::class.java).putExtra(Pip.EXTRA_END, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) } } }

/** Activity-level: keeps PiP params in step with trip state + mute (keys, not frames). */
@Composable fun PipParamsEffect(a: Activity) { LaunchedEffect(PipFeed.active, NavVoice.mode) { Pip.update(a) } }

/** Called once from App: publishes live nav state for PiP. Lives here so App's method size doesn't grow. */
@Composable fun PipPublish(active: Boolean, r: RoadRoute?, p: Nav.Progress?, rerouting: Boolean, hz: List<Hazard>, at: LatLon?, bridge: String?, drill: Boolean) {
    LaunchedEffect(active, r == null) { if (!active || r == null) PipFeed.arrived = false }
    val arrived = PipFeed.arrived; val fixAge = GpsHub.ageMs(); val trip = active && r != null && !arrived
    val hazards = PipModel.near(hz, at) + listOfNotNull(bridge?.let { it.removePrefix("⚠").trim() to false })
    SideEffect { PipFeed.active = trip }
    val i = (p?.stepIndex ?: -1) + 1; val step = r?.steps?.getOrNull(i)?.let { s -> ShotOverride.stepText(Nav.startKm(r, i), s.text, NavDest.kmLeft(r, i)) }
    val eta = r?.let { NavSpec.remaining(it, p).second }?.let { Wire86.eta(it) }
    val v = if (!active || r == null) null else PipModel.of(fixAge, rerouting, arrived, p?.toNextKm, step?.let(NavChrome::keep), eta, hazards)
    val rem = r?.let { NavSpec.remaining(it, p) }
    val inp = v?.let { PipModel.input(it, hazards, rem?.let { NavSpec.clock(System.currentTimeMillis(), it.second) }, rem?.let { Eta.fmt(it.second) },
        rem?.first?.takeIf { it > 0 }?.let { Us.dist(it) }, drill, r?.steps?.getOrNull(i + 1)?.let { NavSpec.arrow(it.text) }, r?.steps?.getOrNull(i + 1)?.street, r?.steps?.getOrNull(i)?.street) }
    SideEffect { PipFeed.view = v; PipFeed.input = inp; PipFeed.lethalId = hazards.firstOrNull { it.second }?.first } }

/** Full-screen End confirm opened by PiP "End trip" (a stray PiP tap can't end the trip). */
@Composable fun PipEndAsk(onEnd: () -> Unit) { if (!PipFeed.askEnd) return
    AlertDialog({ PipFeed.askEnd = false }, title = { Text("End trip?", fontSize = 20.sp) },
        confirmButton = { TextButton({ PipFeed.askEnd = false; onEnd() }, Modifier.heightIn(min = 48.dp).testTag("pip:endOk")) { Text("End trip", fontSize = 18.sp, color = Color(0xFF8E2A1E)) } },
        dismissButton = { TextButton({ PipFeed.askEnd = false }, Modifier.heightIn(min = 48.dp)) { Text(EndTap.KEEP, fontSize = 18.sp) } }) }

/** Dedicated PiP window content (not the scaled-down full screen). The dial/rose are never drawn here. */
@Composable fun PipNavContent(night: Boolean) { val v = PipFeed.view ?: PipView(waiting = true)
    PipFeed.input?.takeIf { PipFlags.VISUALS_96 }?.let { PipStrip96(it, night); return }
    val bg = if (night) Color(PipModel.NIGHT_BG) else TC.banner; val fg = if (night) Color(0xFFD9B98C) else TC.bannerTxt
    BoxWithConstraints(Modifier.fillMaxSize().background(bg).testTag("pip:content")) {
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            v.hazard?.let { h -> val red = v.lethal
                Text("⚠ $h", color = if (red) Color.White else Color(0xFF1A1A1A), fontSize = PipModel.HAZ_SP.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                    modifier = Modifier.fillMaxWidth().background(Color(if (red) PipModel.LETHAL else PipModel.AMBER), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) }
            when {
                v.arrived -> Text(PipModel.ARRIVED, color = fg, fontSize = PipModel.ARRIVED_SP.sp, fontWeight = FontWeight.Bold)
                v.waiting -> { Text(PipModel.WAIT, color = fg, fontSize = PipModel.WAIT_SP.sp, fontWeight = FontWeight.Bold); Text(PipModel.WAIT_SUB, color = fg, fontSize = PipModel.MIN_SP.sp) }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) { v.arrow?.let { Text(it, color = fg, fontSize = PipModel.DIST_SP.sp, modifier = Modifier.widthIn(min = 32.dp)) }
                        v.dist?.let { Text(it, color = fg, fontSize = PipModel.DIST_SP.sp, fontWeight = FontWeight.Bold) } }
                    if (!v.rerouting) v.road?.let { Text(it, color = fg, fontSize = PipModel.ROAD_SP.sp, maxLines = 2) }
                    Spacer(Modifier.weight(1f))
                    if (!v.rerouting) v.eta?.let { Text(it, color = fg, fontSize = PipModel.ETA_SP.sp) } } } }
        PipHooks.Badge(Modifier.align(Alignment.BottomCenter)) } }

/** Source rect hint: the maneuver card's bounds in window coordinates (measured, no constants). */
val pipHint: Modifier = Modifier.onGloballyPositioned { c -> val b = c.boundsInWindow(); if (b.width > 0 && b.height > 0) PipFeed.cardRect = android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()) }
