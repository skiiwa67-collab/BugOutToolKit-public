package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.86 Da Vinci arrival at entrance v1 (75b26fa4) + v1.1 (ea5f44f7). Visual only, no sound. Mesh share is a hook, off by default. */
object ArrivalGate {
    const val APPROACH_MI = 0.3; const val GATE_M = 30.0; const val SLOW_MPH = 5.0; const val HOLD_MS = 5000L; const val ZONE_FILL = 0.15f; const val BLUE = 0xFF56B4E9
    const val UNKNOWN = "Entrance unknown"; const val UNCONFIRMED = "Arrival area unconfirmed"; const val ARRIVED = "Arrived at entrance"
    val FIX = listOf("I'm here now", "Move gate pin", "Wrong place")
    data class Zone(val verified: Boolean, val trusted: Boolean = true)
    fun approachText(street: String, side: String = "right") = "Truck entrance on $side · ${NavChrome.short(street)}"
    fun cardText(hasGate: Boolean, zone: Zone?, street: String) = when { zone != null && zone.trusted && !zone.verified -> UNCONFIRMED; !hasGate -> UNKNOWN; else -> approachText(street) }
    /** Inside a trusted zone (v1.1) or within 30 m of the gate (v1), slow, held 5 s. */
    fun arrived(inZone: Boolean, zone: Zone?, gateM: Double?, mph: Double, slowSinceMs: Long?, nowMs: Long): Boolean {
        val near = (inZone && zone?.trusted == true) || (gateM != null && gateM <= GATE_M)
        return near && mph < SLOW_MPH && slowSinceMs != null && nowMs - slowSinceMs >= HOLD_MS }
    fun drawZone(miLeft: Double?, arrived: Boolean) = arrived || (miLeft != null && miLeft <= APPROACH_MI)
    fun dashed(z: Zone) = !z.verified
    fun buttons(hasGate: Boolean) = if (hasGate) listOf("Done", "Fix arrival") else listOf("Done", "Save this gate")
    /** "Wrong place" stops trusting the zone for this destination. */
    fun fix(choice: String, z: Zone) = if (choice == "Wrong place") z.copy(trusted = false) else z
    const val MESH_SHARE_DEFAULT = false
    fun pipText(arrived: Boolean) = if (arrived) "Arrived" else null
}

@Composable fun ArrivedBar(hasGate: Boolean, onDone: () -> Unit, onFix: () -> Unit, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().background(TC.banner).padding(8.dp)
    .testTag("arrival:bar"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(ArrivalGate.ARRIVED, color = TC.bannerTxt, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    ArrivalGate.buttons(hasGate).forEachIndexed { i, b -> Text(b, color = TC.chipFg, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.heightIn(min = 48.dp)
        .background(TC.chipBg, RoundedCornerShape(24.dp)).clickable(onClick = if (i == 0) onDone else onFix).padding(horizontal = 14.dp, vertical = 12.dp)) } }

/** 0.6.90 #3: after the route ends on arrival (or a passed stop) the map is back in browse with this banner for [Arrive.BANNER_MS]. */
// vc126c (3): a small see-through strip at the top edge that stays until the X (Chris, Oct 31); no auto-close.
@Composable fun ArrivalBanner(o: Arrive.Outcome, onClose: () -> Unit, modifier: Modifier = Modifier) { Box(modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
    Row(Modifier.wrapContentWidth().background(TC.banner.copy(alpha = Arrive126.BANNER_ALPHA), RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 4.dp)
    .testTag("arrival:banner"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(if (o == Arrive.Outcome.ARRIVED) Arrive.TEXT else Arrive.PASSED, color = TC.bannerTxt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Text("✕", color = TC.chipFg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .clickable(onClickLabel = "Dismiss", onClick = onClose).testTag("arrival:close").padding(12.dp)) } } }
