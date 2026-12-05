package com.skiiwa.bugout

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc139 item 6 (davinci-dev-options-v1 / v1-a): Dev Options cards. 1dp outline, 4dp left bar (#9E9E9E night / #616161 day), bold header,
 *  rows >= 48dp (SR rows 56dp), text >= 16sp. Regroups the existing rows only: same keys, same actions, nothing added or removed. */
object DevCard139 {
    data class Card(val title: String, val helper: String?)
    val DRILLS = Card("Drills and scenarios", "Practice only. A drill never dials or sends a real alert.")
    val VOICE = Card("Voice", null)
    val MAPDATA = Card("Map data", null)
    val OUTAGE = Card("Outage tuning", "How long after a power outage cell and water are expected to fail.")
    val OTHER = Card("Other", null)
    const val SAT_HELPER = "UI only, not wired"
    const val OUTLINE_DP = 1; const val BAR_DP = 4; const val SR_DP = 56; const val ROW_DP = 48
    val BAR_NIGHT = Color(0xFF9E9E9E); val BAR_DAY = Color(0xFF616161)
    fun bar(night: Boolean) = if (night) BAR_NIGHT else BAR_DAY

    @Composable fun Row(label: String, sub: String?, tag: String, open: () -> Unit) =
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().heightIn(min = SR_DP.dp).clickable(onClick = open).semantics { contentDescription = label }.testTag(tag),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(label, fontSize = 16.sp, color = TC.ink); sub?.let { Text(it, fontSize = 16.sp, color = TC.ink2) } }
            OpenBox136(TC.ink) }

    /** SR-3: "Drill · On/Off" with the switch. */
    @Composable fun Switch(label: String, on: Boolean, tag: String, set: (Boolean) -> Unit) =
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().heightIn(min = SR_DP.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
            Text("$label · ${Settings136.onOff(on)}", fontSize = 16.sp, color = TC.ink, modifier = Modifier.weight(1f)); OnOffSwitch136(on, set) }
}

@Composable fun DevCard139(card: DevCard139.Card, content: @Composable ColumnScope.() -> Unit) {
    val night = SettingsColors.night(Themes.current?.file); val bar = DevCard139.bar(night)
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).border(DevCard139.OUTLINE_DP.dp, bar, RoundedCornerShape(8.dp))
        .height(IntrinsicSize.Min).testTag("dev:card-${card.title.substringBefore(' ').lowercase()}")) {
        Box(Modifier.width(DevCard139.BAR_DP.dp).fillMaxHeight().background(bar, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(card.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TC.ink, modifier = Modifier.heightIn(min = DevCard139.ROW_DP.dp).wrapContentHeight())
            card.helper?.let { Text(it, fontSize = 16.sp, color = TC.ink2) }
            content() } }
}
