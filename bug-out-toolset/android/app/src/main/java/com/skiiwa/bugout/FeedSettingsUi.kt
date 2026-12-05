@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.skiiwa.bugout

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.20: Settings for official feeds (OfficialFeedParams), severity maps, quake impact and the staleness table. Warn, never clamp. */
@Composable
fun OfficialFeedSettings() {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = !open }) { Text(if (open) "▾ Official feeds (advanced)" else "▸ Official feeds (advanced)") }
    if (!open) return
    @Composable fun Num(label: String, v: Double, set: (Double) -> Unit) { var t by remember(label) { mutableStateOf(v.toString()) }
        val n = MyPlans.parseNum(t)
        OutlinedTextField(t, { t = it; MyPlans.parseNum(it).v?.let(set) }, label = { Text(label, fontSize = 16.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            isError = n.warn != null, supportingText = n.warn?.let { w -> { Text(w) } },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Num("NWS refresh (min)", OfficialFeedParams.nwsIntervalMin) { OfficialFeedParams.nwsIntervalMin = it }
        Num("USGS refresh (min)", OfficialFeedParams.usgsIntervalMin) { OfficialFeedParams.usgsIntervalMin = it }
        Num("IPAWS refresh (min)", OfficialFeedParams.ipawsIntervalMin) { OfficialFeedParams.ipawsIntervalMin = it }
        Num("Hospital refresh (min) — stub source", OfficialFeedParams.hospIntervalMin) { OfficialFeedParams.hospIntervalMin = it }
        Num("Fetch timeout (s)", OfficialFeedParams.timeoutSec) { OfficialFeedParams.timeoutSec = it }
        Num("Quake alert at MMI ≥ (at your location)", Tunables.quakeMmi) { Tunables.quakeMmi = it }
        Num("Quake watch: MMI within this much below", QuakeImpact.watchMmiBelow) { QuakeImpact.watchMmiBelow = it }
        Text("NWS severity → level", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        val nws = AppAlerts.officialFeeds.feeds.filterIsInstance<NwsAlertsFeed>().firstOrNull()
        nws?.severityLevel?.keys?.toList()?.forEach { sev -> var lv by remember(sev) { mutableStateOf(nws.severityLevel[sev]!!) }
            Text(sev, color = Fg, fontSize = 16.sp)   // 0.6.76 16sp fix: label on its own line, chips wrap
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(AlertLevel.TOP, AlertLevel.WATCH, AlertLevel.POSSIBLE).forEach { l -> FilterChip(lv == l, { lv = l; nws.severityLevel[sev] = l }, { Text(l.name.lowercase(), fontSize = 16.sp, softWrap = false) }) } } }
        Text("IPAWS: codes ending in '${OfficialFeedParams.ipawsTopSuffix}' + listed codes = top; ending in '${OfficialFeedParams.ipawsWatchSuffix}' = watch", color = Fg, fontSize = 16.sp)
        var codes by remember { mutableStateOf(OfficialFeedParams.ipawsTopCodes.joinToString(" ")) }
        OutlinedTextField(codes, { codes = it; OfficialFeedParams.ipawsTopCodes = it.uppercase().split(Regex("[\\s,;]+")).filter { c -> c.isNotBlank() }.toMutableSet() },
            label = { Text("IPAWS top codes", fontSize = 16.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Feed staleness (min)", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        FeedParams.TABLE_STALE_MIN.keys.toList().forEach { k -> Num("$k stale after (min)", FeedParams.TABLE_STALE_MIN[k]!!) { FeedParams.TABLE_STALE_MIN[k] = it } }
        Text("Grid-down is app-wide (all official alerting feeds stale). Hospital source is a stub.", color = Color.Gray, fontSize = 16.sp)
    }
}
