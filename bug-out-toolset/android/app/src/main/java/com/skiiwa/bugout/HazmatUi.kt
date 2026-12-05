package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/** 0.6.87 hazmat v1.2 UI (layout/colors from v1.1; text from v1.2). 16sp minimum, wraps, ≥48dp targets, amber never red. */
private val Amber = Color(Hazmat.AMBER)

/** Route preview card chip: "◆ Hazmat load" (wraps, never icon-only). */
@Composable fun HazmatChip(on: Boolean, ink: Color, onToggle: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.heightIn(min = 48.dp).background(if (on) Amber.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(24.dp))
        .border(if (on) 2.dp else 1.dp, if (on) Amber else ink.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
        .clickable(role = Role.Switch, onClick = onToggle).semantics { stateDescription = if (on) "On" else "Off" }.padding(horizontal = 16.dp, vertical = 10.dp).testTag("hazmat:chip"),
        contentAlignment = Alignment.CenterStart) { Text((if (on) "✓ " else "") + Hazmat.CHIP, color = ink, fontSize = 16.sp, softWrap = true) }

/** The card line plus caveats while ON. */
@Composable fun HazmatLines(s: Hazmat.State, lines: List<String>, ink: Color, ink2: Color) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Hazmat.cardLine(s)?.let { Text(it, color = if (s == Hazmat.State.VERIFIED) ink else Amber, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("hazmat:line")) }
    lines.forEach { Text(it, color = ink2, fontSize = 16.sp) } }

/** Mid-trip sheet: "Hazmat load [switch]" -> reroute. */
@Composable fun HazmatSheet(on: Boolean, s: Hazmat.State, lines: List<String>, onToggle: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(12.dp).background(Color(layersSkin().surf), RoundedCornerShape(16.dp)).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp).testTag("hazmat:sheet")   /* 0.6.89: scrolls, Done never cut at land fs1.5 */, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch, onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Text(Hazmat.SHEET_TITLE, color = Color(layersSkin().text), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Switch(on, { onToggle() }, Modifier.semantics { contentDescription = Hazmat.SHEET_TITLE }.testTag("hazmat:switch"), colors = blueSwitch()) }
        val k = layersSkin()   // 0.6.89 #5: sheet follows the theme (Light = white #FFFFFF / #1A1A1A); #8: no v1.1 "Avoids tunnels…" sub-line (v1.2)
        HazmatLines(s, lines, Color(k.text), Color(k.sec))
        OutlinedButton(onClose, Modifier.heightIn(min = 48.dp).testTag("hazmat:close")) { Text("Done", color = Color(k.text), fontSize = 16.sp) } }

/** Read-only nav chip: "◆ Hazmat load", amber outline. Tap opens [HazmatSheet]. */
@Composable fun HazmatNavChip(onClick: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.heightIn(min = 48.dp).background(Color(layersSkin().surf), RoundedCornerShape(24.dp)).border(2.dp, Amber, RoundedCornerShape(24.dp))
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp).testTag("hazmat:navChip"), contentAlignment = Alignment.Center) {
        Text(Hazmat.NAV_CHIP, color = Color(layersSkin().text), fontSize = 16.sp, softWrap = true) }

/** B1/H19: trip ended because the hazmat setting couldn't be restored. 16sp, wraps, amber outline, never red. */
@Composable fun HazmatEndedBanner(onOk: () -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(12.dp)
        .background(TC.panel, RoundedCornerShape(16.dp)).border(2.dp, Amber, RoundedCornerShape(16.dp)).padding(16.dp).testTag("hazmat:ended"), verticalAlignment = Alignment.CenterVertically) {
        Text(Hazmat.ENDED, color = TC.ink, fontSize = 16.sp, softWrap = true, modifier = Modifier.weight(1f))
        Text("OK", color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clickable(onClick = onOk).padding(12.dp)) }
