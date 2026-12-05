package com.skiiwa.bugout

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 0.6.16 My plans screen. Every change recomputes immediately and is saved. Never blocks alerts (display only). */
@Composable
fun MyPlansScreen(p: PlanInputs, set: (PlanInputs) -> Unit, fix: GpsFix?, engine: RoadEngine, mode: TravelMode, pinMode: Boolean,
                  scroll: androidx.compose.foundation.ScrollState? = null, setPinMode: (Boolean) -> Unit, activeRoute: MyPlans.Dest?) {
    val now = System.currentTimeMillis()
    val gpsMph = fix?.speedMps?.let { it * 2.23694 }
    // 0.6.18 B2: fall back to the last known location (no waiting on a fresh fix).
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // 0.6.19: re-check last known every 15 s while there is no live fix.
    val lastKnown by produceState<GpsFix?>(null, fix == null) { if (fix != null) { value = null; return@produceState }
        while (true) { value = lastKnownFix(ctx) ?: value; delay((MyPlans.lastKnownPollS * 1000).toLong().coerceAtLeast(1000)) } }
    val me = fix?.at ?: lastKnown?.at
    // 0.6.18 B1: Plans has its own travel mode (default Drive), independent of the Map chip.
    val pm = MyPlans.planMode(p)
    // Route to the pin when a road engine is available (off the main thread); else straight-line estimate.
    val pinRoute by produceState<RoadRoute?>(null, p.pin, me, engine, pm) { value = null
        val a = me; val b = p.pin
        if (a != null && b != null && engine !== StraightLineFallback) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { engine.route(RouteReq(listOf(a, b), pm)) }.getOrNull() } }
    val pinV = MyPlans.pinValue(pinRoute, me, p.pin, gpsMph, pm, fromLastKnown = fix == null && lastKnown != null)
    val r = MyPlans.resolve(p, gpsMph, now, pinV, activeRoute)
    val warnC = Color(0xFFFFB300)
    @Composable fun H(t: String) = Text(t, color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))   // 0.6.27 Perseus #6: the Close pill is top-center; content gets top padding instead
    @Composable fun L(t: String, c: Color = Fg) = Text(t, color = c, fontSize = 18.sp)
    // 0.6.20: text owned by the field (keyed by label) so it never rewrites while typing (Perseus #7); comma decimals; negatives warned.
    @Composable fun NumField(label: String, v: Double?, onV: (Double?) -> Unit) { var t by remember(label) { mutableStateOf(v?.let { "%.1f".format(java.util.Locale.US, it) } ?: "") }
        val parsed = MyPlans.parseNum(t)
        OutlinedTextField(t, { t = it; val n = MyPlans.parseNum(it); if (it.isBlank()) onV(null) else n.v?.let(onV) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            isError = parsed.warn != null, supportingText = parsed.warn?.let { w -> { Text(w, color = warnC) } },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)) }   // 0.6.17 B6
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll ?: rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp + NavBar.HEIGHT, top = MyPlans.closePillClearDp.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        H("Staying or moving")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { StayMode.entries.forEach { m ->
            FilterChip(p.stayMode == m, { set(p.copy(stayMode = m)) }, { Text(when (m) { StayMode.AUTO -> "Auto (GPS)"; StayMode.STAYING -> "Staying"; StayMode.MOVING -> "Moving" }) }) } }
        L("Now: ${if (r.staying) "staying" else "moving"} · ${r.stayingSource}" + (gpsMph?.let { " · GPS ${Us.speed(it / Us.MI_PER_KM)}" } ?: " · no GPS speed"))
        H("Planned stay")
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MyPlans.STAY_CHIPS.forEach { h -> FilterChip(!p.untilFurtherNotice && p.stayH == h, { set(p.copy(stayH = h, untilFurtherNotice = false)) }, { Text("${h.toInt()} h") }) }
            FilterChip(p.untilFurtherNotice, { set(p.copy(untilFurtherNotice = !p.untilFurtherNotice)) }, { Text("Until further notice") })
            FilterChip(p.stayH == null && !p.untilFurtherNotice, { set(p.copy(stayH = null, untilFurtherNotice = false)) }, { Text("Skip") }) }
        r.stayLabel?.let { L(it, warnC) }
        H("Departure")
        NumField("Leave in (minutes, blank = ${if (r.staying) "not leaving" else "now"})", p.departMs?.let { (it - now) / 60_000.0 }) { m -> set(p.copy(departMs = m?.let { now + (it * 60_000).toLong() })) }
        PlanCard("DESTINATION") {
        // 0.6.26 Da Vinci #3: real segmented control, equal widths, selected = solid ink + black text (fill, not color alone).
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PlanSegments.MODES.forEach { (m, t) -> val sel = pm == m
                if (sel) Button({ set(p.copy(travel = m)) }, Modifier.weight(1f).heightIn(min = 48.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeutralInk, contentColor = Color.Black)) { Text("✓ $t", fontWeight = FontWeight.Bold) }
                else OutlinedButton({ set(p.copy(travel = m)) }, Modifier.weight(1f).heightIn(min = 48.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) { Text(t, color = NeutralInk) } } }
        L(MyPlans.modeCue(pm, mode, p.travel == null), Color.Gray)   // 0.6.20
        L(MyPlans.activeRouteLabel(activeRoute?.let { it.distMi?.let { d -> Us.approxMi(d) } ?: "yes" }))   // 0.6.22 Perseus #13
        NumField("Typed distance (${if (Us.metric) "km" else "mi"})", p.typedDistMi?.let { if (Us.metric) it / Us.MI_PER_KM else it }) { v -> set(p.copy(typedDistMi = v?.let { if (Us.metric) it * Us.MI_PER_KM else it })) }
        NumField("Typed travel time (min)", p.typedEtaMin) { v -> set(p.copy(typedEtaMin = v)) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {   // 0.6.17 B3: stacked, no squeezed row
            OutlinedButton({ setPinMode(!pinMode) }, Modifier.fillMaxWidth()) { Text(if (pinMode) "Pin mode ON (long-press map)" else "Drop / move pin on map") }
            if (p.pin != null) OutlinedButton({ set(p.copy(pin = null)) }, Modifier.fillMaxWidth()) { Text("Clear pin") } }
        p.pin?.let { pin ->
            L(PinLabel.name(pin, emptyList()))   // 0.6.25 Saxon #3 / Da Vinci: readable label; coords secondary; no geocoding
            L(PinLabel.coords(pin), Color.Gray)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(PinLabel.row(pinV), color = Fg, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                // 0.6.26 Da Vinci #4: source chip ("by road · Drive" or "straight line").
                AssistChip({}, { Text(PlanSegments.sourceChip(PinLabel.byRoad(pinV), pm), fontSize = 16.sp) }) } }
        if (pinMode) L("Long-press the map to drop the pin (pin mode turns off after). Home is not changed while pin mode is on.", warnC)
        MyPlans.destLines(r.dest, p).forEach { (t, w) -> if (w) L(t, warnC) else L(t) }   // 0.6.20 B2: one status line, no elvis fall-through
        }
        PlanCard("STAY AT DESTINATION") {
        L(if (p.stayAtDestH == 0.0) MyPlans.STAY_AT_DEST_LABEL else "Stay at destination: ${"%.1f".format(p.stayAtDestH)} h")
        // B5 (settled 0.6.34): default stays 0 h = "stay at destination" until Chris picks another default; the user can change it here.
        NumField("Stay at destination (h)", p.stayAtDestH) { v -> set(p.copy(stayAtDestH = v ?: 0.0)) }
        }
        PlanCard("STORM CHECK") {
        L("H = ${"%.1f".format(r.horizon.hours)} h" + (r.horizon.label?.let { " · $it" } ?: "") + if (r.horizon.staying) " · staying" else " · trip")
        // 0.6.20 (Perseus #3): real StormWatch / LaneStorm call; "no storm data yet" only when there is none.
        val se = StormWatch.evaluate(StormWatch.storms, me, r.horizon.hours, gpsMph ?: 0.0)
        L("Storm check (+${LaneStorm.routeMarginMin.toInt()} min margin): ${StormWatch.summary(se)}", if (se == null) Color.Gray else Fg)
        }
        var adv by remember { mutableStateOf(false) }
        TextButton({ adv = !adv }) { Text(if (adv) "▾ Advanced" else "▸ Advanced") }
        if (adv) {
            NumField("Assumed travel speed (mph) for straight-line ETA", Tunables.assumedTravelMph) { v -> v?.let { Tunables.assumedTravelMph = it } }
            NumField("Walk straight-line floor (mph)", Tunables.walkFloorMph) { v -> v?.let { Tunables.walkFloorMph = it } }
            NumField("Bike straight-line floor (mph)", Tunables.bikeFloorMph) { v -> v?.let { Tunables.bikeFloorMph = it } }
            NumField("Skipped stay assumed (h)", MyPlans.ASSUMED_STAY_H) { v -> v?.let { MyPlans.ASSUMED_STAY_H = it } }
            NumField("Until-further-notice window (h)", LaneStorm.ROLLING_H) { v -> v?.let { LaneStorm.ROLLING_H = it } }
            var chips by remember { mutableStateOf(MyPlans.STAY_CHIPS.joinToString(" ") { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }) }
            OutlinedTextField(chips, { chips = it; it.split(Regex("[\\s;]+")).mapNotNull { x -> MyPlans.parseNum(x).v }.takeIf { l -> l.isNotEmpty() }?.let { l -> MyPlans.STAY_CHIPS = l } },
                label = { Text("Stay chips (hours, space-separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            NumField("Last-known location re-check (s)", MyPlans.lastKnownPollS) { v -> v?.let { MyPlans.lastKnownPollS = it } }
            NumField("Route margin (min)", LaneStorm.routeMarginMin) { v -> v?.let { LaneStorm.routeMarginMin = it; Tunables.warnRange("routeMarginMin", it, 5.0, 60.0) } }
            NumField("Moving if GPS speed ≥ (mph)", MyPlans.movingMph) { v -> v?.let { MyPlans.movingMph = it; Tunables.warnRange("movingMph", it, 1.0, 10.0) } }
            NumField("Typed vs pin 'differ a lot' fraction", MyPlans.diffFrac) { v -> v?.let { MyPlans.diffFrac = it; Tunables.warnRange("diffFrac", it, 0.05, 1.0) } }
            Tunables.warnings.values.forEach { L("⚠ $it", warnC) } }
    }
}

/** 0.6.26 Da Vinci #2: small-caps card (surface #121212, border #3A3A3A, 16 dp radius, 16 dp padding). */
@Composable
fun PlanCard(label: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth()
    .background(Color(0xFF121212), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
    .border(1.dp, Color(0xFF3A3A3A), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, color = Color(0xFF8A8A8A), fontSize = 16.sp, fontWeight = FontWeight.Bold); content() }
