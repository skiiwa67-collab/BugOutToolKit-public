package com.skiiwa.bugout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc123 (4/4) Saxon S-1 (gate 5cdddc16): a GPS start skips the preview and its hazmat chip, so during guidance the route sheet
 * shows the hazmat state as a 48dp "Hazmat: on/off" toggle. A flip re-routes once (the trip's hzOn key + the H13 debounce);
 * turning hazmat OFF asks once through the v1-d warn-and-confirm (F2Confirm121Dialog, HAZMAT). Chris: no hard blocks, the route
 * never switches without his tap. Pure rules here; the composable lives outside App().
 */
object Hz123 {
    const val ON = "Hazmat: on"; const val OFF = "Hazmat: off"; const val TAP_DP = 48f; const val SP = 16
    fun label(on: Boolean) = if (on) ON else OFF
    /** Turning hazmat OFF (on -> off) asks once; turning it ON never does. */
    fun confirms(on: Boolean) = on
    /** Shown in guidance on a Semi trip with this pin's hazmat record (same rule as the preview chip). */
    fun shown(navActive: Boolean, mode: TravelMode, hasTrip: Boolean) = navActive && mode == TravelMode.SEMI && hasTrip
}

@Composable fun HazmatToggle123(on: Boolean, onFlip: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    val tap = { if (Hz123.confirms(on)) ask = true else onFlip() }
    Row(Modifier.fillMaxWidth().heightIn(min = Hz123.TAP_DP.dp).clickable(role = Role.Switch, onClick = tap)
        .semantics(mergeDescendants = true) { contentDescription = Hazmat.SHEET_TITLE; stateDescription = if (on) "On" else "Off" }.testTag("hazmat:navToggle"),
        verticalAlignment = Alignment.CenterVertically) {
        Text(Hz123.label(on), color = Color(layersSkin().text), fontSize = Hz123.SP.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Switch(on, { tap() }, Modifier.heightIn(min = Hz123.TAP_DP.dp).testTag("hazmat:navSwitch"), colors = blueSwitch()) }
    if (ask) F2Confirm121Dialog(F2.Tag.HAZMAT, { ask = false }) { ask = false; onFlip() }
}
