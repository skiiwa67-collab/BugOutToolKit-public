package com.skiiwa.bugout

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * vc126c item 2 §4: post-trip reroute "why" prompt (Da Vinci e577f90c, Saxon N-3).
 *  - Arms when a reroute happens on a trip; asks ONCE per trip (one card covers every reroute), only on arrival and only at 0 mph (D.4).
 *  - Chips: Truck clearance / Tight turn / Traffic / Faster / Habit / Other, plus Skip. Settings › Map has the "Ask why after a reroute" switch.
 *  - Answers append to the private reroute log (filesDir/reroute-log.csv: time, road, answer) for export; never logged elsewhere.
 */
object Why126 {
    const val PREF = "why126_ask"; const val LOG = "reroute-log.csv"
    val CHIPS = listOf("Truck clearance", "Tight turn", "Traffic", "Faster", "Habit", "Other")
    const val SKIP = "Skip"
    var ask by mutableStateOf(true); private set
    private var trip: Any? = null; private var road: String? = null; private var armed = false; private var asked = false
    fun load(c: Context) { ask = c.getSharedPreferences("bugout", 0).getBoolean(PREF, true) }
    fun setAsk(c: Context, v: Boolean) { ask = v; c.getSharedPreferences("bugout", 0).edit().putBoolean(PREF, v).apply() }
    private fun onTrip(t: Any?) { if (t != null && t != trip) { trip = t; road = null; armed = false; asked = false } }
    /** A reroute on trip [t] near [near] (first road kept: "near <road>"). */
    fun reroute(t: Any?, near: String?) { onTrip(t); Why132.onReroute(Why132.clock()); if (!asked) { armed = true; if (road == null) road = near?.takeIf { it.isNotBlank() } } }
    /** D.4: true only when armed for this trip, not yet asked, the switch is on and the vehicle is stopped. */
    fun due(t: Any?, mph: Double?, arrived: Boolean): Boolean { onTrip(t); return ask && armed && !asked && arrived && (mph ?: 0.0) < 0.5 }
    fun question() = "You went another way" + (road?.let { " near ${NavChrome.short(it)}" } ?: "") + ". Why?"
    fun line(now: Long, answer: String) = listOf(now.toString(), (road ?: "").replace(',', ' '), answer).joinToString(",")
    fun answer(c: Context?, a: String, now: Long = System.currentTimeMillis()) { val l = line(now, a); asked = true; armed = false
        if (a != SKIP && c != null && !Why132.hasCoord(l)) runCatching { File(c.filesDir, LOG).appendText(l + "\n") } }
}

@Composable fun WhyCard126(trip: Any?, mph: Double?, arrived: Boolean, modifier: Modifier = Modifier) {
    if (Why132.PILL_DP > 0) return   // vc132: the big arrival card became the in-drive pill (WhyPill132)
    val c = LocalContext.current; var shown by remember(trip) { mutableStateOf(false) }
    if (!shown && !Why126.due(trip, mph, arrived)) return
    if (!shown) shown = true
    var gone by remember(trip) { mutableStateOf(false) }; if (gone) return
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 72.dp), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
    Column(modifier.fillMaxWidth().padding(8.dp).background(TC.panel, RoundedCornerShape(16.dp)).padding(12.dp).testTag("nav:why")) {
        Text(Why126.question(), color = TC.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (Why126.CHIPS + Why126.SKIP).forEach { a ->
            OutlinedButton({ Why126.answer(c, a); gone = true }, Modifier.heightIn(min = 48.dp).testTag("why:$a")) { Text(a, fontSize = 16.sp, color = TC.ink) } } } } } }

/** Settings › Map rows added in vc126c (helper so App() stays under the 64 KB method limit). */
@Composable fun NavPrefs126() { val c = LocalContext.current
    LaunchedEffect(Unit) { Why126.load(c); SpeedCam127.load(c) }
    LabeledControlRow("Tilt with speed", ControlKind.Switch) { Switch(SpeedCam127.on, { SpeedCam127.set(c, it) }, Modifier.testTag("settings:tilt")) }   // vc126c item 5
    LabeledControlRow("Ask why after a reroute", ControlKind.Switch) { Switch(Why126.ask, { Why126.setAsk(c, it) }, Modifier.testTag("settings:why")) }
    MapDataPointer135()   // vc135 PC-9: moved to Route options
}
