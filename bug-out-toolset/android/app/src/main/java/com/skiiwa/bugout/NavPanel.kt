package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.56 texts for the navigation panel (pure, tested). */
object NavText {
    const val ROUTING = "Routing on roads…"
    const val OFF_REROUTE = "Off route · rerouting…"
    const val KEPT = "Couldn't update the route. Showing the last good one."
    const val MIN_BTN_DP = 48; const val STRESS_BTN_DP = 64
    fun title(label: String) = "→ $label"
    /** Distance on its own line; 0.6.57: time on its own line too. */
    fun summary(r: RoadRoute?): String? = if (RoadOnly.isRoad(r)) "${Us.dist(r!!.km)} by road" else null
    fun time(r: RoadRoute?): String? = if (RoadOnly.isRoad(r)) "About ${Eta.fmt(r!!.min)}" else null
    fun next(r: RoadRoute, p: Nav.Progress?, startGapM: Double = 0.0): String = if (p == null) ShotOverride.stepText(0.0, r.steps.firstOrNull()?.text ?: "", NavDest.kmLeft(r, 0)) else
        (if (Nav.offRoute(p, startGapM)) "Off route · " else "") + "In ${Us.dist(p.toNextKm)}: ${ShotOverride.stepText(Nav.startKm(r, p.stepIndex + 1), Nav.nextText(r, p), NavDest.kmLeft(r, p.stepIndex + 1))}"
    fun step(r: RoadRoute, i: Int, s: Step) = "${i + 1}. ${ShotOverride.stepText(Nav.startKm(r, i), s.text, NavDest.kmLeft(r, i))}" + if (s.km > 0) " (${Us.dist(s.km)})" else ""
}
/** 0.6.91 ETA B1: ONE minutes rule for every ETA surface (sheet, slim bar, HUD chip, map-sheet chip, PiP): rounded, at least 1 min. */
object Eta { fun mins(min: Double): Long = Math.round(min).coerceAtLeast(1L)
    fun fmt(min: Double) = TripEta.dur(mins(min).toDouble()) }

@Composable
fun NavPanel(label: String, r: RoadRoute?, p: Nav.Progress?, busy: Boolean, unavailable: String?, failed: Boolean, onRetry: () -> Unit, fromHome: Boolean, hasHome: Boolean,
             stepsOpen: Boolean, onSteps: () -> Unit, onFromHome: (Boolean) -> Unit, onMovePin: () -> Unit, onClear: () -> Unit) {
    val ink = Color(0xFFF2F2F2); val dim = Color(0xFFB8B8B8); val warn = Color(0xFFFFE082)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).background(Color(0xFF101418), RoundedCornerShape(14.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp).testTag("nav:panel")) {
        Text(NavText.title(label), color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        NavText.summary(r)?.let { Text(it, color = ink, fontSize = 18.sp, maxLines = 1, modifier = Modifier.testTag("nav:summary")) }
        NavText.time(r)?.let { Text(it, color = ink, fontSize = 18.sp, maxLines = 1, modifier = Modifier.testTag("nav:time")) }
        when {
            busy -> Text(NavText.ROUTING, color = dim, fontSize = 16.sp)
            unavailable != null -> Text(unavailable, color = warn, fontSize = 16.sp, modifier = Modifier.testTag("nav:unavailable"))
            r != null && RoadOnly.isRoad(r) -> Text(NavChrome.keep(NavText.next(r, p)), color = ink, fontSize = 18.sp, maxLines = 2, modifier = Modifier.testTag("nav:next"))
        }
        if (stepsOpen && r != null && RoadOnly.isRoad(r)) Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()).padding(top = 4.dp)) {
            r.steps.forEachIndexed { i, s -> Text(NavChrome.keep(NavText.step(r, i, s)), color = if (p?.stepIndex == i) ink else dim, fontSize = 16.sp,
                fontWeight = if (p?.stepIndex == i) FontWeight.Bold else FontWeight.Normal) } }
        // 0.6.57 (review): every button >= 48 dp, stress-critical ones 64 dp; single-line labels (no "Move pin" wrap); ✕ is a full
        // 64 dp target, never clipped. Two rows so nothing is squeezed on a narrow phone.
        val one = Modifier.heightIn(min = NavText.MIN_BTN_DP.dp)
        val big = Modifier.heightIn(min = NavText.STRESS_BTN_DP.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onSteps, enabled = r != null && RoadOnly.isRoad(r), modifier = one.weight(1f).testTag("nav:steps")) {
                Text(if (stepsOpen) "Hide steps" else "Steps", fontSize = 16.sp, maxLines = 1, softWrap = false) }
            OutlinedButton({ onFromHome(!fromHome) }, enabled = hasHome || fromHome, modifier = one.weight(1.4f).testTag("nav:from")) {
                Text(if (fromHome) "From: Home" else "From: my location", fontSize = 16.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (failed) Button(onRetry, modifier = big.weight(1f).testTag("nav:retry")) { Text("Retry", fontSize = 18.sp, maxLines = 1, softWrap = false) }
            Button(onMovePin, modifier = big.weight(1f).testTag("nav:move")) { Text("Move pin", fontSize = 18.sp, maxLines = 1, softWrap = false) }
            Box(Modifier.size(NavText.STRESS_BTN_DP.dp).clickable(onClick = onClear).testTag("nav:clear"), contentAlignment = Alignment.Center) {
                Text("✕", color = ink, fontSize = 22.sp, maxLines = 1, softWrap = false) }
        }
    }
}
