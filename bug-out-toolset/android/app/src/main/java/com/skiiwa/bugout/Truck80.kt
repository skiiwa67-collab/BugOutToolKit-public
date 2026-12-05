package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.80 #1: the rig survives restarts (prefs "general"/"truck", Locale.US CSV: heightFt,weightLb,trailerFt,axles). */
object TruckStore {
    const val PREF = "truck"
    fun encode(t: Truck) = String.format(java.util.Locale.US, "%.4f,%.1f,%.2f,%d", t.heightFt, t.weightLb, t.trailerFt, t.axles)
    fun decode(s: String?): Truck? { val p = s?.split(",") ?: return null; if (p.size != 4) return null
        val h = p[0].toDoubleOrNull() ?: return null; val w = p[1].toDoubleOrNull() ?: return null; val l = p[2].toDoubleOrNull() ?: return null; val a = p[3].toIntOrNull() ?: return null
        return Truck(h, w, l, a).takeIf { valid(it) } }
    /** 0.6.81 #5 (Skippy P1-1): range checks. Weight 10,000-200,000 lb, trailer 8-65 ft, axles 2-12, height 8-15 ft; NaN/Infinity rejected. */
    const val W_MIN = 10_000.0; const val W_MAX = 200_000.0; const val L_MIN = 8.0; const val L_MAX = 65.0; const val AX_MIN = 2; const val AX_MAX = 12
    fun valid(t: Truck) = t.heightFt.isFinite() && t.heightFt >= HeightEntry.FT_MIN && t.heightFt <= HeightEntry.FT_MAX + 11 / 12.0 &&
        t.weightLb.isFinite() && t.weightLb in W_MIN..W_MAX && t.trailerFt.isFinite() && t.trailerFt in L_MIN..L_MAX && t.axles in AX_MIN..AX_MAX
    fun weight(t: Truck, s: String) = s.trim().toDoubleOrNull()?.let { t.copy(weightLb = it) }?.takeIf(::valid)
    fun trailer(t: Truck, s: String) = s.trim().toDoubleOrNull()?.let { t.copy(trailerFt = it) }?.takeIf(::valid)
    fun axles(t: Truck, s: String) = s.trim().toIntOrNull()?.let { t.copy(axles = it) }?.takeIf(::valid)
    /** Last good profile wins: an invalid value is never stored, and a bad record on disk never resets a good backup. */
    fun pick(cur: String?, backup: String?): Truck = decode(cur) ?: decode(backup) ?: Truck()
    const val BACKUP = "truck_good"; const val CONFIRMED = "truck_confirmed"
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("general", android.content.Context.MODE_PRIVATE)
    fun load(ctx: android.content.Context): Truck = prefs(ctx).let { pick(it.getString(PREF, null), it.getString(BACKUP, null)) }
    fun save(ctx: android.content.Context, t: Truck) { if (!valid(t)) return; val e = encode(t); prefs(ctx).edit().putString(PREF, e).putString(BACKUP, e).apply() }
    /** 0.6.81 #5 (Skippy P1-2): true only after the user edits the rig in Settings (the 13'6" sample is not user-confirmed). */
    fun confirmed(ctx: android.content.Context) = prefs(ctx).getBoolean(CONFIRMED, false)
    fun confirm(ctx: android.content.Context) = prefs(ctx).edit().putBoolean(CONFIRMED, true).apply()
}

/** 0.6.80 #2: height as whole feet + inches, never decimal feet. */
object HeightEntry {
    const val FT_MIN = 8; const val FT_MAX = 15
    fun ftOk(ft: Int) = ft in FT_MIN..FT_MAX
    fun split(heightFt: Double): Pair<Int, Int> { val tot = Math.round(heightFt * 12).toInt(); return tot / 12 to tot % 12 }
    fun ftError(s: String): String? = s.trim().toIntOrNull().let { if (s.isBlank()) "Enter feet" else if (it == null || !ftOk(it)) "Feet must be $FT_MIN to $FT_MAX" else null }
    fun inError(s: String): String? = s.trim().toIntOrNull().let { if (s.isBlank()) "Enter inches (0 if none)" else if (it == null || it !in 0..11) "Inches must be 0 to 11" else null }
    /** Feet value or null when the pair is not valid. */
    fun join(ft: String, inch: String): Double? = if (ftError(ft) != null || inError(inch) != null) null else ft.trim().toInt() + inch.trim().toInt() / 12.0
    fun digits(s: String, max: Int) = s.filter { it.isDigit() }.take(max)
    fun meters(heightFt: Double) = Math.round(heightFt * 0.3048 * 100) / 100.0
}

/** 0.6.80 #3: one-line mode chip. Emoji goes first when space is short; the height is never cut. */
object TruckChip {
    /** vc142 (Chris 11/04, asked twice): the 'Truck · 13′6″' chip never draws on the map. vc124 only hid it while navigating; browse kept it. Profile + routing untouched. */
    const val ON_MAP = false
    fun height(t: Truck) = HeightEntry.split(t.heightFt).let { (f, i) -> "$f′$i″" }
    fun label(t: Truck, emoji: Boolean = true) = (if (emoji) "🚛 " else "") + "Truck · " + height(t)
    fun description(t: Truck) = HeightEntry.split(t.heightFt).let { (f, i) -> "Truck mode, height " + f + " feet " + i + " inches" }   // spec wording
    val AMBER = Color(0xFFE69F00)
}

@Composable
fun TruckHeightRow(t: Truck, onChange: (Truck) -> Unit) {
    val (f0, i0) = HeightEntry.split(t.heightFt)
    var ft by remember { mutableStateOf(f0.toString()) }; var inch by remember { mutableStateOf(i0.toString()) }
    fun push() { HeightEntry.join(ft, inch)?.let { onChange(t.copy(heightFt = it)) } }
    val kb = KeyboardOptions(keyboardType = KeyboardType.Number)
    Column(Modifier.fillMaxWidth().imePadding()) {
        Text("Height", color = Color.White, fontSize = 16.sp)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(ft, { ft = HeightEntry.digits(it, 2); push() }, Modifier.weight(1f).heightIn(min = 56.dp).widthIn(min = 72.dp).testTag("truck:ft"),
                singleLine = true, keyboardOptions = kb, isError = HeightEntry.ftError(ft) != null)
            Text("ft", color = Color.White, fontSize = 16.sp)
            OutlinedTextField(inch, { inch = HeightEntry.digits(it, 2); push() }, Modifier.weight(1f).heightIn(min = 56.dp).widthIn(min = 72.dp).testTag("truck:in"),
                singleLine = true, keyboardOptions = kb, isError = HeightEntry.inError(inch) != null)
            Text("in", color = Color.White, fontSize = 16.sp) }
        listOfNotNull(HeightEntry.ftError(ft), HeightEntry.inError(inch)).forEach { Text(it, color = TruckChip.AMBER, fontSize = 16.sp) } }
}

/** 0.6.91 #1 (Da Vinci): the clearance caveat is drawn once: top chips while browsing, above the cluster while navigating. */
object CaveatOnce {
    const val GAP_DP = 8
    const val WARN_KEY = "clusterWarn"
    fun inChips(navActive: Boolean) = !navActive
    fun inCluster(navActive: Boolean, mode: TravelMode) = navActive && mode == TravelMode.SEMI
}

/** Mode chip + clearance caveat; FlowRow so the caveat sits beside or below, never on top. */
@Composable
fun TruckModeChips(t: Truck, caveat: Clearance.Caveat?, modifier: Modifier = Modifier, unset: Boolean = false, onUnset: () -> Unit = {}) {
    FlowRow(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), horizontalArrangement = Arrangement.spacedBy(CaveatOnce.GAP_DP.dp), verticalArrangement = Arrangement.spacedBy(CaveatOnce.GAP_DP.dp)) {   // 0.6.91 #1: 8dp gaps
        var emoji by remember(t) { mutableStateOf(true) }
        // 0.6.81 #12 (hearted 2:15): unconfirmed sample rig -> amber "Truck not set" in the Truck chip's slot; tap opens the profile.
        if (TruckUi.SHOW_UNSET_CHIP && unset) { var full by remember { mutableStateOf(true) }
            Box(Modifier.heightIn(min = 48.dp).background(TruckChip.AMBER, RoundedCornerShape(24.dp)).clickable(onClick = onUnset).testTag("truck:unset").padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text(TruckUi.unsetLabel(full), color = Color(0xFF1A1A1A), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    onTextLayout = { if (it.hasVisualOverflow && full) full = false }) } } else
        Box(Modifier.heightIn(min = 48.dp).background(Color(0xE60E1116), RoundedCornerShape(24.dp)).border(1.dp, Color.White, RoundedCornerShape(24.dp))
            .semantics(mergeDescendants = true) { contentDescription = TruckChip.description(t) }.testTag("truck:chip").padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(TruckChip.label(t, emoji), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                onTextLayout = { if (it.hasVisualOverflow && emoji) emoji = false }) }
        // 0.6.81 #7: warnings amber #E69F00 with dark text; "none found" neutral (dark chip, white text + border).
        caveat?.let { c -> val warn = c.warn; var form by remember(c) { mutableStateOf(0) }   // 0 long, 1 short, 2 tiny (Da Vinci P1: one line, falls back at 1.5 scale)
            Box(Modifier.heightIn(min = 48.dp).background(if (warn) TruckChip.AMBER else Color(0xE60E1116), RoundedCornerShape(24.dp))
            .then(if (warn) Modifier else Modifier.border(1.dp, Color.White, RoundedCornerShape(24.dp))).testTag("truck:caveat").padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
            Text(Clearance.form(c, form), color = if (warn) Color(0xFF1A1A1A) else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                onTextLayout = { if (it.hasVisualOverflow && form < 2) form++ }) } } }
}

/** 0.6.80 (Skippy P1): route fits happen only for a new user-chosen destination (or an explicit Fit), never for a GPS reroute. */
object FitPolicy {
    /** Key for a destination, ~100 m, so a reroute to the same place keeps the same key. */
    fun key(dest: LatLon?): String? = dest?.let { "%.3f,%.3f".format(java.util.Locale.US, it.lat, it.lng) }
    fun shouldFit(lastKey: String?, newKey: String?) = newKey != null && newKey != lastKey
}

/** 0.6.81 #8: low-bridge reroute card (Da Vinci cleared). Pure parts here; silent, no haptics, no timer. */
object LowBridge {
    fun key(w: Clearance.Warn) = "%.4f,%.4f".format(java.util.Locale.US, w.at.lat, w.at.lng)
    /** km from where you are to [w] along the route; null if already passed. */
    fun aheadKm(routeKm: Double, remainingKm: Double?, w: Clearance.Warn): Double? { val done = routeKm - (remainingKm ?: routeKm); return (w.km - done).takeIf { it > 0 } }
    /** Nearest low bridge ahead that you have not answered yet. */
    fun next(low: List<Clearance.Warn>, routeKm: Double, remainingKm: Double?, seen: Set<String>) =
        low.filter { key(it) !in seen }.mapNotNull { w -> aheadKm(routeKm, remainingKm, w)?.let { w to it } }.minByOrNull { it.second }
    fun extraMin(baseMin: Double, altMin: Double) = kotlin.math.max(0, kotlin.math.round(altMin - baseMin).toInt())
    fun lines(w: Clearance.Warn, aheadKm: Double, t: Truck, extra: Int?) = listOf(
        "${w.name.ifBlank { "Road" }} · ${Us.dist(aheadKm)} ahead", "Clearance ${w.label} · your truck ${TruckChip.height(t)}",
        extra?.let { "+$it min to go around" } ?: "No way around found")
    const val TITLE = "⚠ Low bridge ahead"; const val DETOUR = "Take detour"; const val KEEP = "Keep my route"
    /** Height the full card needs at [fontScale] (title 20sp, 3 x 16sp lines, two 64dp buttons, gaps, padding). */
    /** Helios P0: the card must not cover the nav sheet; off until Da Vinci's banner spec is hearted. */
    const val CARD_UI = false
    /** 0.6.82: Da Vinci banner v2 (Chris hearted 2:15 PM CT). Non-blocking, docked above the nav panel. */
    const val BANNER_UI = true
    fun keepWhenOff(bridgeAhead: Boolean, ui: Boolean = BANNER_UI) = bridgeAhead && !ui
    const val B_DETOUR = "Detour"; const val B_KEEP = "Keep"
    /** Line 1 is numbers only (never the bridge name or road). */
    fun bannerLine1(w: Clearance.Warn, aheadKm: Double) = "⚠ Low bridge ${w.label} · ${Us.dist(aheadKm)}"
    /** Line 2; at 1.5 scale the "+N min" drops first. "No way around found" always stays. */
    fun bannerLine2(t: Truck, extra: Int?, full: Boolean = true) = "Your truck ${TruckChip.height(t)} · " +
        (if (extra == null) "No way around found" else if (full) "detour +$extra min" else "detour")
    fun bannerDesc(w: Clearance.Warn, aheadKm: Double, t: Truck, extra: Int?) = "${bannerLine1(w, aheadKm)}. ${bannerLine2(t, extra)}"
    const val MAX_FRAC = 0.25f
    fun neededDp(fontScale: Float, lines: Int = 3, buttons: Int = 2) = 32f + 28f * fontScale + lines * 22f * fontScale + buttons * 64f + (lines + buttons) * 8f
    fun fits(maxDp: Float, fontScale: Float) = maxDp >= neededDp(fontScale)
    /** Line 3 drops first when it doesn't fit, except "No way around found" (no detour), which always stays. */
    fun shown(lines: List<String>, hasDetour: Boolean, fits: Boolean) = if (fits || !hasDetour) lines else lines.take(2)
    const val PREFIX = "Low bridge: "   // vc114 MF4: a Semi pin / start inside this detour area is never auto-dropped (Exclude.lethal)
    fun avoid(w: Clearance.Warn) = Hazard("$PREFIX${w.name}", w.at, 0.05)
}

@Composable
fun LowBridgeCard(w: Clearance.Warn, aheadKm: Double, t: Truck, extra: Int?, onDetour: () -> Unit, onKeep: () -> Unit, modifier: Modifier = Modifier) {
    val maxH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.4f).dp
    Row(modifier.fillMaxWidth().heightIn(max = maxH).background(Color(0xFF1A1F27), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).testTag("nav:lowBridge")) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Color(0xFFD55E00)))
        // Da Vinci P1: detail lines 16sp; when the 40% cap is tight, line 3 drops first, but "No way around found" always stays.
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(LowBridge.TITLE, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            LowBridge.shown(LowBridge.lines(w, aheadKm, t, extra), extra != null, LowBridge.fits(maxH.value, scale)).forEach { Text(it, color = Color.White, fontSize = 16.sp) }
            if (extra != null) Button(onDetour, Modifier.fillMaxWidth().heightIn(min = 64.dp)) { Text(LowBridge.DETOUR, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(onKeep, Modifier.fillMaxWidth().heightIn(min = 64.dp), border = androidx.compose.foundation.BorderStroke(2.dp, Color.White)) { Text(LowBridge.KEEP, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) } } }
}

/** 0.6.82 Da Vinci banner v2: docked above the nav panel, never covers End, speed, turn arrow or Resume. No timer, no auto-pick, silent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LowBridgeBanner(w: Clearance.Warn, aheadKm: Double, t: Truck, extra: Int?, onDetour: () -> Unit, onKeep: () -> Unit, modifier: Modifier = Modifier) {
    val maxH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * LowBridge.MAX_FRAC).dp
    var full by remember(extra) { mutableStateOf(true) }
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(max = maxH).background(Color(0xF21A1F27), RoundedCornerShape(12.dp))
        .semantics(mergeDescendants = true) { contentDescription = LowBridge.bannerDesc(w, aheadKm, t, extra) }.testTag("nav:lowBridgeBanner")) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Color(0xFFD55E00)))
        FlowRow(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f, fill = false).widthIn(min = 160.dp)) {
                Text(LowBridge.bannerLine1(w, aheadKm), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)   // 0.6.83 #3: wraps
                Text(LowBridge.bannerLine2(t, extra, full), color = Color.White, fontSize = 16.sp, maxLines = 1, softWrap = false,
                    onTextLayout = { if (it.hasVisualOverflow && full) full = false }) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (extra != null) Button(onDetour, Modifier.heightIn(min = 56.dp).testTag("nav:bridgeDetour")) { Text(LowBridge.B_DETOUR, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                OutlinedButton(onKeep, Modifier.heightIn(min = 56.dp).testTag("nav:bridgeKeep"), border = androidx.compose.foundation.BorderStroke(2.dp, Color.White)) {
                    Text(LowBridge.B_KEEP, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } } } }
}

/** 0.6.81 #10: Places sheet sizing (adaptive, dp only). innerPadding bottom here = the bottom bar ([NavBar.HEIGHT]). */
object PlacesSheetSpec {
    const val MAX_FRAC = 0.9f; val LIST_GAP = 16.dp
    fun maxDp(windowDp: Float, safeTopDp: Float) = (windowDp * MAX_FRAC - safeTopDp).coerceAtLeast(0f)
    fun listBottom(innerBottom: androidx.compose.ui.unit.Dp) = innerBottom + LIST_GAP
}

/** 0.6.81 #12: truck validation UI, logic only. Not hearted yet, so both surfaces stay OFF until Chris flips them. */
object TruckUi {
    const val SHOW_UNSET_CHIP = true
    const val SHOW_INLINE_ERRORS = true   // Chris hearted both, 2:15 PM CT
    const val UNSET = "⚠ Truck not set"
    const val SAMPLE = "13′6″"
    const val UNSET_SAMPLE = "$UNSET · using sample $SAMPLE"
    /** 0.6.90 #7: Settings truck section. */
    const val SAMPLE_LINE = "SAMPLE values — edit to match your rig, or tap Save if they already do. Avoids residential cut-throughs."
    const val SAVED_LINE = "Your rig — saved on this phone. Semi routes as this truck."
    const val SAVE = "Save truck profile"; const val SAVED = "✓ Truck profile saved"
    fun settingsLine(confirmed: Boolean) = if (confirmed) SAVED_LINE else SAMPLE_LINE
    fun saveLabel(confirmed: Boolean) = if (confirmed) SAVED else SAVE
    /** Full wording first; the short one when the chip slot overflows. */
    fun unsetLabel(fits: Boolean) = if (fits) UNSET_SAMPLE else UNSET
    fun chip(truckSet: Boolean) = if (SHOW_UNSET_CHIP && !truckSet) UNSET_SAMPLE else null
    enum class Field { HEIGHT_FT, HEIGHT_IN, WEIGHT, TRAILER, AXLES }
    /** Inline error for one field (checked on blur and on Save), or null when it's fine. Limits are TruckStore's. */
    fun error(f: Field, s: String): String? {
        val v = s.trim().toDoubleOrNull()
        fun need(lo: Number, hi: Number, unit: String) =
            if (v == null || !v.isFinite() || v < lo.toDouble() || v > hi.toDouble()) "Enter $lo–$hi $unit" else null
        return when (f) {
            Field.HEIGHT_FT -> need(HeightEntry.FT_MIN, HeightEntry.FT_MAX, "ft")
            Field.HEIGHT_IN -> need(0, 11, "in")
            Field.WEIGHT -> need(TruckStore.W_MIN.toInt(), TruckStore.W_MAX.toInt(), "lb")
            Field.TRAILER -> need(TruckStore.L_MIN.toInt(), TruckStore.L_MAX.toInt(), "ft")
            Field.AXLES -> if (v == null || v % 1.0 != 0.0) "Enter ${TruckStore.AX_MIN}–${TruckStore.AX_MAX} axles" else need(TruckStore.AX_MIN, TruckStore.AX_MAX, "axles")
        }
    }
    /** Save is allowed only when every field is clean. */
    fun canSave(vals: Map<Field, String>) = Field.values().all { error(it, vals[it].orEmpty()) == null }
}

/** 0.6.90 #7 (Chris drive): the travel mode reset to Foot on every start, so Semi (truck costing, posted limit, clearances) had to be re-picked. Persisted like the rig. */
object ModeStore {
    const val PREF = "travel_mode"
    fun decode(s: String?): TravelMode = TravelMode.entries.firstOrNull { it.name == s } ?: TravelMode.FOOT
    fun load(ctx: android.content.Context): TravelMode = decode(ctx.getSharedPreferences("general", android.content.Context.MODE_PRIVATE).getString(PREF, null))
    fun save(ctx: android.content.Context, t: TravelMode) = ctx.getSharedPreferences("general", android.content.Context.MODE_PRIVATE).edit().putString(PREF, t.name).apply()
}
