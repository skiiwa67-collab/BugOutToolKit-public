package com.skiiwa.bugout

import android.content.Context
import com.skiiwa.bugout.mesh.BondUi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc135 item 1. Root cause (vc134 Razr "no tilt"): every nav start ran Start122.tripStarted() -> overview = true, and the 3D
 *  follow effect returns early while holdsOverview(); only a rose tap (Start122.recenter) ever cleared it, so the camera sat on the
 *  flat MapPad.fit overview (tilt 0) for the whole trip. Now the overview ends on its own once there is a fix and the overview ease
 *  has had time; real holds (user pan, alt-route preview, result dots) still win. Follow126 is not touched. */
object Tilt135 {
    const val OVERVIEW_MS = 3_500L
    fun autoEnd(overview: Boolean, nav3d: Boolean, hasFix: Boolean, panned: Boolean, altHold: Boolean, dotsHold: Boolean) =
        overview && nav3d && hasFix && !panned && !altHold && !dotsHold
}

@Composable fun Tilt135Effect(nav3d: Boolean, hasFix: Boolean) {
    fun ok() = Tilt135.autoEnd(Start122.overview, nav3d, hasFix, CamPolicy.followHeld(Places.mapCam), Alt120.session.holdsFollow, Dots123.holdsCam)
    LaunchedEffect(Start122.overview, nav3d, hasFix) {
        if (!ok()) return@LaunchedEffect
        kotlinx.coroutines.delay(Tilt135.OVERVIEW_MS)
        if (ok()) { Start122.overview = false; BLog.i("BugOutCam") { "vc135 overview auto-ended -> tilted 3D follow" } } }
}

/** vc135 item 2: alt-route callouts stay inside the padded visible area (below the banner, above the sheet). */
object AltLbl135 {
    const val GAP_DP = 8f
    fun topPx(bannerDp: Float, dens: Float) = if (bannerDp > 0f) (bannerDp + GAP_DP) * dens else 0f
    fun bottomDp(bottomDp: Float, sheetDp: Float) = maxOf(bottomDp, sheetDp)
    fun shows(boxTop: Float, topPx: Float) = boxTop >= topPx
}

/** vc135 item 3: mesh peer card v1 (Da Vinci spec + Saxon gate). */
object Peer135 {
    enum class St(val label: String, val icon: String, val day: Long, val night: Long, val dashed: Boolean) {
        TRUSTED("Trusted", "🛡✓", 0xFF006B4F, 0xFF009E73, false),
        PAIRED("Paired · not trusted", "🔗", 0xFF5C5C00, 0xFFF0E442, false),
        NEARBY("Nearby · not paired", "◯", 0xFF616161, 0xFF9E9E9E, false),
        NOT_HEARD("Not heard yet", "◌", 0xFF616161, 0xFF9E9E9E, false),
        OFFLINE("Offline", "📶̸", 0xFF616161, 0xFF9E9E9E, true) }
    const val MAX_H = 0.6f; const val CHIP_DP = 32; const val TINT = 0.12f
    /** PC-5: How to send open/closed, remembered for the session. PC-6: a card is open (Offline pill hides). */
    var howOpen by mutableStateOf(false); var cardOpen by mutableStateOf(false)
    fun status(n: MeshNode, now: Long): St = when {
        !n.reachableNow && n.lastSeenMs <= 0 && n.bond != BondUi.PAIRED -> St.NOT_HEARD
        Presence127.of(n, now) == Presence.OFFLINE -> St.OFFLINE
        n.trust == TrustState.TRUSTED -> St.TRUSTED
        n.bond == BondUi.PAIRED -> St.PAIRED
        else -> St.NEARBY }
    fun line2(glyph: String, ft: String?, seen: String) = glyph + (ft?.let { " $it" } ?: "") + " · " + seen
    fun pillShown(cardOpen: Boolean) = !cardOpen
}

@Composable fun PeerChip135(st: Peer135.St, night: Boolean = true) {
    val c = Color(if (night) st.night else st.day); val sh = RoundedCornerShape(16.dp)
    Row(Modifier.heightIn(min = Peer135.CHIP_DP.dp).background(c.copy(alpha = Peer135.TINT), sh).border(1.dp, c, sh).padding(horizontal = 10.dp)
        .testTag("card:status").semantics { contentDescription = "Status: " + st.label }, verticalAlignment = Alignment.CenterVertically) {
        Text(st.icon + " ", color = c, fontSize = 16.sp); Text(st.label + if (st.dashed) " ┄" else "", color = c, fontSize = 16.sp, maxLines = 2, softWrap = true) }   // vc137: wraps, never truncated
}

/** PC-4: one row of 48dp actions; Send filled, Rename outlined, ⋮ holds Less/Details. Wraps (never clips) at large font. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun PeerActions135(expanded: Boolean, onSend: () -> Unit, onRename: (() -> Unit)?, onLess: () -> Unit, onHow: (() -> Unit)? = null) {
    var menu by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth().testTag("card:actions"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onSend, Modifier.heightIn(min = 48.dp).testTag("card:send").semantics { contentDescription = "Send" }) { Text("Send", fontSize = 16.sp) }
        onRename?.let { OutlinedButton(it, Modifier.heightIn(min = 48.dp).testTag("card:rename").semantics { contentDescription = "Rename" }) { Text("✎ Rename", fontSize = 16.sp, maxLines = 1) } }
        Box { TextButton({ menu = true }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("card:overflow").semantics { contentDescription = "More actions" }) { Text("⋮", color = MeshMap.Fg, fontSize = 22.sp) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(if (expanded) "Less" else "Details", fontSize = 16.sp) }, { menu = false; onLess() }, Modifier.heightIn(min = 48.dp).testTag("card:details"))
                DropdownMenuItem({ Text("Send photo, text or location…", fontSize = 16.sp) }, { menu = false; onSend() }, Modifier.heightIn(min = 48.dp).testTag("card:menuSend"))   // vc139 item 5
                onHow?.let { h -> DropdownMenuItem({ Text("How to send", fontSize = 16.sp) }, { menu = false; h() }, Modifier.heightIn(min = 48.dp).testTag("card:menuHow")) } } } }
}

/** PC-5: collapsed 48dp "How to send · kind ›" row; tap expands; state kept per session. */
@Composable fun HowToSend135(kind: String, body: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { Peer135.howOpen = !Peer135.howOpen }.testTag("card:howToSend")
        .semantics { stateDescription = if (Peer135.howOpen) "Expanded" else "Collapsed" }, verticalAlignment = Alignment.CenterVertically) {
        Text("How to send · $kind", color = MeshMap.Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(if (Peer135.howOpen) "⌄" else "›", color = MeshMap.Fg, fontSize = 18.sp) }
    if (Peer135.howOpen) body()
}

/** PC-8 / PK-1: Spoken turns On/Off, one tap in the ⋮ menu during nav. */
@Composable fun SpokenRow135(close: () -> Unit) { val ctx = LocalContext.current; val on = NavVoice.mode != VoiceMode.OFF
    DropdownMenuItem({ Text("🔊 Spoken turns: " + if (on) "On" else "Off", fontSize = 16.sp) }, { NavVoice.setMode(ctx, if (on) VoiceMode.OFF else VoiceMode.TURNS); close() },
        Modifier.heightIn(min = 48.dp).testTag("menu:spoken").semantics { stateDescription = if (on) "On" else "Off" })
}

/** PC-9: the satellite-streaming switch now lives in Route options; the old spot keeps a pointer. */
@Composable fun MapDataPointer135() { val ink = Color(Other124.settingsInk(Fam119.current()))
    Text("Allow online satellite streaming: now in Settings › Map & Routing › Route options", color = ink, fontSize = 16.sp, modifier = Modifier.padding(vertical = 8.dp).testTag("settings:mapDataPointer")) }

/** vc135 item 4: background transparency ("See-through › Panels"), v1-b. Fades chrome background fills only. */
object Panels135 {
    const val MAX_PCT = 90; const val STEP = 5; const val BANNER_FLOOR = 0.35f; const val ROSE_FLOOR = 0.30f; const val MIN_ALPHA = 0.10f
    const val HALO_BELOW = 0.60f; const val FAB_OUTLINE_DP = 1.5f; const val HALO_DP = 2f; const val HALO_A = 0.70f; const val SHADOW_DP = 3f
    var dayPct by mutableIntStateOf(0); var nightPct by mutableIntStateOf(0); var roseDay by mutableStateOf(false); var roseNight by mutableStateOf(false)
    private const val P = "panels135"
    fun night() = Fam119.current() == Fam119.F.NIGHT
    fun pct(night: Boolean = night()) = if (night) nightPct else dayPct
    fun rose(night: Boolean = night()) = if (night) roseNight else roseDay
    fun clampPct(p: Float): Int = ((Math.round(p / STEP) * STEP)).coerceIn(0, MAX_PCT)
    fun alphaFor(pct: Int, floor: Float = MIN_ALPHA) = (1f - pct / 100f).coerceIn(maxOf(floor, MIN_ALPHA), 1f)
    fun fade(c: Color, pct: Int, floor: Float = MIN_ALPHA) = if (pct <= 0) c else c.copy(alpha = c.alpha * alphaFor(pct, floor))
    fun bg(c: Color, floor: Float = MIN_ALPHA) = fade(c, pct(), floor)
    fun sheet(c: Color, stop: SheetStop) = if (stop == SheetStop.FULL) c else bg(c)
    /** RF-2: rose fill follows Panels with a 30% floor, only when the switch is on (TG-1: off = the exact original colour). */
    fun roseFill(c: Color, on: Boolean = rose(), pct: Int = pct()) = if (!on) c else fade(c, pct, ROSE_FLOOR)
    fun haloOn(pct: Int = pct()) = alphaFor(pct) < HALO_BELOW
    fun haloColor(fg: Color, night: Boolean = night()) = (if (fg.luminance() > 0.5f) Color.Black else Color.White).copy(alpha = if (night) 0.6f.coerceAtLeast(HALO_A) else HALO_A)
    fun halo(fg: Color): TextStyle = if (!haloOn()) TextStyle.Default else TextStyle(shadow = Shadow(haloColor(fg), Offset(0f, 1f), blurRadius = SHADOW_DP * 2))
    /** CT-1 helper: contrast of fg over the halo composited onto the worst-case backdrop. */
    fun contrastWithHalo(fg: Color, backdrop: Color, night: Boolean): Double { val h = haloColor(fg, night)
        val mix = Color(h.red * h.alpha + backdrop.red * (1 - h.alpha), h.green * h.alpha + backdrop.green * (1 - h.alpha), h.blue * h.alpha + backdrop.blue * (1 - h.alpha))
        val a = fg.luminance() + 0.05; val b = mix.luminance() + 0.05; return maxOf(a, b) / minOf(a, b) }
    fun announce(pct: Int) = "Panels $pct percent see-through"
    fun load(c: Context) { val p = c.getSharedPreferences(P, 0); dayPct = p.getInt("day", 0); nightPct = p.getInt("night", 0); roseDay = p.getBoolean("roseDay", false); roseNight = p.getBoolean("roseNight", false) }
    fun save(c: Context) { c.getSharedPreferences(P, 0).edit().putInt("day", dayPct).putInt("night", nightPct).putBoolean("roseDay", roseDay).putBoolean("roseNight", roseNight).apply() }
    fun setPct(night: Boolean, v: Int) { if (night) nightPct = v else dayPct = v }
    fun setRose(night: Boolean, v: Boolean) { if (night) roseNight = v else roseDay = v }
    /** CT-2: one Reset sets Panels to 0% and the rose switch Off. */
    fun reset() { dayPct = 0; nightPct = 0; roseDay = false; roseNight = false }
}

@Composable fun SeeThrough135(k: LayersSheet.Skin) { val ctx = LocalContext.current; LaunchedEffect(Unit) { Panels135.load(ctx) }
    val night = Panels135.night(); val ink = Color(k.text); val sec = Color(k.sec); val pct = Panels135.pct(night)
    Column(Modifier.fillMaxWidth().testTag("layers:seeThrough")) {
        Text("See-through", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Panels", color = ink, fontSize = 16.sp)
            Slider(pct.toFloat(), { Panels135.setPct(night, Panels135.clampPct(it)) }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("layers:panels")
                .semantics { stateDescription = Panels135.announce(pct) }, valueRange = 0f..Panels135.MAX_PCT.toFloat(), steps = Panels135.MAX_PCT / Panels135.STEP - 1,
                onValueChangeFinished = { Panels135.save(ctx) }, colors = SliderDefaults.colors(thumbColor = Color(LayersSheet.BLUE), activeTrackColor = Color(LayersSheet.BLUE)))
            Text("$pct%", color = ink, fontSize = 16.sp)
            Box(Modifier.size(48.dp).clickable { Panels135.reset(); Panels135.save(ctx) }.semantics { contentDescription = "Reset see-through" }.testTag("layers:panelsReset"), contentAlignment = Alignment.Center) {
                Text("↺", color = ink, fontSize = 20.sp) } }   // vc137 (Chris 1:35): reset icon in the Panels row, no own row (CT-2)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Include compass rose", color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f))   // vc136 item 5: caption removed
            Switch(Panels135.rose(night), { Panels135.setRose(night, it); Panels135.save(ctx) }, Modifier.testTag("layers:panelsRose"), colors = blueSwitch(k)) }
    }
}
