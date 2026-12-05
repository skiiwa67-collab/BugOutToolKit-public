package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc139 item 10: Map details v1-b split chips (Da Vinci 1f8cf2e6, Saxon gate 23aeb9a0).
 *  Body tap toggles the layer; a separate 48dp › opens the detail view. 3D buildings has no ›.
 *  CB-1: no "Layer only" caption; TalkBack on the body says "layer on/off only".
 *  CB-2: stale data = neutral text + clock glyph, never amber. */
object MapDetails139 {
    const val MORE_DP = 48
    const val CLOCK = "\u23F1"
    const val STALE = "old data"
    const val B3D_MIN_ZOOM = 14.0
    /** detail view per chip; 3D buildings (and everything not listed) has no ›. */
    val MORE = mapOf("weather" to "Hourly forecast", "traffic" to "Incidents on your route", "mesh" to "Mesh peers")
    fun more(id: String) = MORE[id]
    /** The online base (OpenFreeMap liberty) draws its building-3d layer from z14; it is seen only when the map is pitched. */
    fun bld3dOn(onlineBase: Boolean, zoom: Double?, tilt: Double?) = onlineBase && (zoom ?: 0.0) >= B3D_MIN_ZOOM && (tilt ?: 0.0) > 0.0
    fun bodySays(label: String, on: Boolean, stale: Boolean) = "$label, ${if (on) "on" else "off"}${if (stale) ", $STALE" else ""}, layer on/off only"
    fun moreSays(id: String) = more(id)?.let { "$it, opens details" }
    fun b3dSays(on: Boolean) = "3D buildings, ${if (on) "on" else "off"}, shown on the online map when tilted at zoom 14 or closer"
    /** CB-2: stale colour is the neutral secondary text colour, never amber. */
    fun staleColor(sec: Long) = sec
    /** Traffic ›: hazards whose area touches the active route. */
    fun onRoute(hz: List<Hazard>, path: List<LatLon>?): List<Hazard> = if (path.isNullOrEmpty()) emptyList() else
        hz.filter { h -> path.any { haversineKm(it, h.at) <= h.radiusKm + 0.5 } }
    /** Mesh ›: Settings › Mesh, scrolled to Peers. */
    var focusPeers by mutableStateOf(false)
    fun openPeers() { focusPeers = true; SettingsNav.next = Area.Mesh.route }
}

/** Live map facts the chips read (set by BugOutMap). */
object MapLive139 { var onlineBase by mutableStateOf(false) }

@Composable fun TrafficRouteSheet139(hz: List<Hazard>, navActive: Boolean, close: () -> Unit) {
    Box(Modifier.fillMaxSize().clickable { close() }) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f).background(Color(0xFF202124), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).clickable { }.padding(16.dp).testTag("trafficSheet")) {
            Text("INCIDENTS ON YOUR ROUTE", color = Color(0xFFBDBDBD), fontSize = 16.sp, modifier = Modifier.semantics { heading() })
            if (!navActive) Text("Start a route to see incidents along it.", color = Color.White, fontSize = 18.sp)
            else if (hz.isEmpty()) Text("Nothing reported on your route", color = Color.White, fontSize = 18.sp)
            else hz.forEach { Text("\u26A0 " + it.name, color = Color.White, fontSize = 18.sp, modifier = Modifier.heightIn(min = 48.dp)) } } }
}

/** Weather ›: the next hours at the current spot (NWS forecastHourly via the existing client). */
object Hourly139 { const val HOURS = 12
    fun next(ps: List<Pair<LongRange, WxNow>>, nowMs: Long, n: Int = HOURS) = ps.filter { it.first.last >= nowMs }.take(n) }

@Composable fun HourlySheet139(here: LatLon?, nowMs: Long, close: () -> Unit) {
    val client = remember { Weather127.Client(WxUrl) }; var rows by remember { mutableStateOf<List<Pair<LongRange, WxNow>>?>(null) }
    LaunchedEffect(here) { rows = if (here == null) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { client.hourlyFor(here) }.getOrDefault(emptyList()) } }
    Box(Modifier.fillMaxSize().clickable { close() }) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f).background(Color(0xFF202124), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).clickable { }
            .padding(16.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()).testTag("wxHourly")) {
            Text("HOURLY FORECAST", color = Color(0xFFBDBDBD), fontSize = 16.sp, modifier = Modifier.semantics { heading() })
            val r = rows
            when { here == null -> Text("Waiting for GPS", color = Color.White, fontSize = 18.sp); r == null -> Text("Loading\u2026", color = Color.White, fontSize = 18.sp)
                r.isEmpty() -> Text("Forecast unavailable (online only, US)", color = Color.White, fontSize = 18.sp)
                else -> Hourly139.next(r, nowMs).forEach { (t, w) -> Text(java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(t.first)) + "  ${w.icon} ${w.tempF}\u00B0 ${w.text}",
                    color = Color.White, fontSize = 18.sp, modifier = Modifier.heightIn(min = 40.dp)) } }
            Text("Source: National Weather Service", color = Color(0xFFBDBDBD), fontSize = 16.sp) } }
}
