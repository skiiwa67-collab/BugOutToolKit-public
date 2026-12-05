package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** 0.6.86 gmaps baseline v1.2 (23bb2f20) P0 chrome: short street forms, current-road pill, slim bottom bar (0.6.97: Re-center pill removed, the rose recentres). All adaptive (dp/sp, wrap, no fixed widths). */
object NavChrome {
    const val CARD_LINES = 2; const val ROAD_SP = 16; const val BAR_SP = 16   // 0.6.97 F53': the Re-center pill and its constants are gone (the rose recentres)
    /** Signage short forms (never "…"): applied to whole words only. */
    val SHORT = linkedMapOf("Street" to "St", "Avenue" to "Ave", "Boulevard" to "Blvd", "Road" to "Rd", "Drive" to "Dr", "Lane" to "Ln", "Highway" to "Hwy",
        "Parkway" to "Pkwy", "Freeway" to "Fwy", "Expressway" to "Expy", "Court" to "Ct", "Place" to "Pl", "North" to "N", "South" to "S", "East" to "E", "West" to "W")
    fun short(s: String) = SHORT.entries.fold(s) { a, (k, v) -> a.replace(Regex("\\b$k\\b"), v) }.replace("…", "")
    // 0.6.96 F48: NavChrome.road() (regex on the instruction) retired; the pill shows Step.street.
    /** 0.6.89 #2: never split a street name across lines. Short sign form first, then NBSP (U+00A0) between the words of the road part. */
    const val NBSP = '\u00A0'
    private val ROAD_AT = Regex("\\b(onto|on|to|toward|towards)\\s+(.+)$", RegexOption.IGNORE_CASE)
    fun glue(road: String) = road.trim().replace(Regex("[ \\t]+"), NBSP.toString())
    fun keep(step: String?): String { val t = short(step ?: return ""); val m = ROAD_AT.find(t) ?: return t
        val g = m.groups[2]!!; if (g.value.trim().startsWith("(")) return t
        return t.substring(0, g.range.first) + glue(g.value) }
    /** Slim bar order: End, minutes, miles · arrival. */
    fun bar(min: Double?, km: Double?, arrive: String?): List<String> = listOf("End", min?.let { Eta.fmt(it) } ?: "— min",
        listOfNotNull(km?.let { Us.dist(it) }, arrive).joinToString(" · "))
    /** 0.6.90 #6: which surface carries the ETA during nav. A map sheet (Places, Layers, …) hides the slim bar and nav sheet, so a chip does. */
    enum class EtaSurface { SLIM_BAR, SHEET, CHIP }
    fun etaSurface(sheetOpen: Boolean, stop: SheetStop) = when { sheetOpen -> EtaSurface.CHIP; stop == SheetStop.PEEK -> EtaSurface.SLIM_BAR; else -> EtaSurface.SHEET }
    fun etaChip(r: RoadRoute, p: Nav.Progress?, nowMs: Long): String { val (km, min) = NavSpec.remaining(r, p); return "ETA ${NavSpec.clock(nowMs, min)} · ${Eta.fmt(min)} · ${Us.dist(km)}" }
    /** Re-center shows only when the camera is not following; it is placed at the bottom-start, never mid-map. */
    fun showRecenter(following: Boolean, navActive: Boolean) = navActive && !following
}

@Composable fun RoadPill(name: String?, modifier: Modifier = Modifier) { name?.takeIf { it.isNotEmpty() } ?: return; if (!Search116.roadShown(name, Places.mapCam)) return   // 0.6.96 F47: no pill when null/empty; vc116 (b): hidden while panned, back after the rose recenter
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { GpsChipRoom.road.value = null } }   // 0.6.91 #1b
    // 0.6.95 C10/E4: plain words (wrap at word breaks, no glue), themed chip colors in light and dark
    var on by androidx.compose.runtime.remember(name) { androidx.compose.runtime.mutableStateOf(true) }   // vc125 #2: brief, then fades (never parked over YOU)
    androidx.compose.runtime.LaunchedEffect(name) { kotlinx.coroutines.delay(Road125.SHOW_MS); on = false }
    val a by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.tween(Road125.FADE_MS), label = "road125")
    if (!on && a == 0f) { GpsChipRoom.road.value = null; return }
    Text(name, color = TC.chipFg, fontSize = NavChrome.ROAD_SP.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp,
        modifier = modifier.graphicsLayer { alpha = a }.widthIn(max = 420.dp).background(TC.chipBg, RoundedCornerShape(16.dp)).border(1.dp, TC.chipBorder, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp).testTag("nav:roadPill").onGloballyPositioned { GpsChipRoom.road.value = it.boundsInRoot() }) }

@Composable fun SlimBar(min: Double?, km: Double?, arrive: String?, onEnd: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, endMinDp: Int = 48) {   // 0.6.88: 64 in compact height
    val (end, m, rest) = NavChrome.bar(min, km, arrive)
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).background(TC.banner).padding(horizontal = 8.dp, vertical = 4.dp).testTag("nav:slimBar"), verticalAlignment = Alignment.CenterVertically) {
        Text(end, color = Color.White, fontSize = NavChrome.BAR_SP.sp, fontWeight = FontWeight.Bold, modifier = Modifier.heightIn(min = endMinDp.dp).widthIn(min = endMinDp.dp)
            .background(Color(0xFF8E2A1E), RoundedCornerShape(24.dp)).clickable(onClick = onEnd).padding(horizontal = 16.dp, vertical = 12.dp))
        Column(Modifier.weight(1f).clickable(onClick = onMore).padding(horizontal = 12.dp)) {
            Text(m, color = TC.bannerTxt, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(rest, color = TC.bannerTxt, fontSize = NavChrome.BAR_SP.sp) } } }

/** 0.6.90 #6: ETA chip under the top bar while a map sheet is open during nav (the slim bar / nav sheet are hidden then). Wraps at large font. */
@Composable fun androidx.compose.foundation.layout.BoxScope.NavEtaOverlay(show: Boolean, r: RoadRoute?, p: Nav.Progress?, nowMs: Long, topPx: Int) { if (!show || r == null) return
    val top = with(androidx.compose.ui.platform.LocalDensity.current) { topPx.toDp() }
    // 0.6.96 e4 T2: mode icon (route.mode) + the ModeEta ladder; cd "Arrival 12:02 PM, 2 min, by car".
    val avail = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 12f - 72f - 24f
    Box(Modifier.align(Alignment.TopStart).padding(start = 12.dp, end = 72.dp, top = top + 8.dp).heightIn(min = 44.dp)
            .background(TC.chipBg, RoundedCornerShape(22.dp)).border(1.dp, TC.chipBorder, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("nav:eta-chip"), contentAlignment = Alignment.CenterStart) { EtaRow96(r, p, nowMs, 16f, TC.chipFg, avail) }
}
