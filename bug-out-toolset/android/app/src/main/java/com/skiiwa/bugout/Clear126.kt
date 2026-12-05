package com.skiiwa.bugout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc126 (Chris, Nov 3): the clearance check only speaks up on a REAL conflict, posted clearance < truck height.
 * Unposted / unknown heights are never a conflict. A conflict gets a brief fading popup: no buttons, no card,
 * never blocks touches, never reroutes or detours.
 */
object Clear126 {
    const val SHOW_MS = 4_000L
    const val FADE_MS = 600
    /** Posted (> 0) and strictly lower than the rig. */
    fun conflict(w: Clearance.Warn, rigFt: Double) = w.ft > 0.0 && w.ft.isFinite() && w.ft < rigFt
    fun conflicts(ws: List<Clearance.Warn>, rigFt: Double) = ws.filter { conflict(it, rigFt) }
    /** vc126c L-2: posted clearance vs rig height, then distance ahead, e.g. ⚠ 13′2″ posted · rig 13′6″ · distance. */
    fun text(w: Clearance.Warn, aheadKm: Double, t: Truck) = "⚠ ${w.label} posted · rig ${TruckChip.height(t)} · ${Us.dist(aheadKm)}"
    /** Saxon HA-1 trigger log line (no secrets, no personal data beyond the structure position). */
    fun logLine(w: Clearance.Warn, aheadKm: Double, rigFt: Double) =
        "clearance popup id=${LowBridge.key(w)} src=${w.src} name=${w.name} clearanceFt=${"%.2f".format(java.util.Locale.US, w.ft)} " +
            "truckFt=${"%.2f".format(java.util.Locale.US, rigFt)} aheadKm=${"%.2f".format(java.util.Locale.US, aheadKm)}"
}

/** Brief fading popup; calls [onDone] once it has faded so the same structure never shows again this trip. */
@Composable
fun ClearancePopup126(w: Clearance.Warn, aheadKm: Double, t: Truck, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val key = LowBridge.key(w)
    var show by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        android.util.Log.i("BugOutClear", Clear126.logLine(w, aheadKm, t.heightFt))
        show = true; kotlinx.coroutines.delay(Clear126.SHOW_MS); show = false
        kotlinx.coroutines.delay(Clear126.FADE_MS.toLong()); onDone() }
    AnimatedVisibility(show, modifier, enter = fadeIn(androidx.compose.animation.core.tween(Clear126.FADE_MS)), exit = fadeOut(androidx.compose.animation.core.tween(Clear126.FADE_MS))) {
        Text(Clear126.text(w, aheadKm, t), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).background(Color(0xE61A1F27), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp).testTag("nav:clearancePopup")) }
}
