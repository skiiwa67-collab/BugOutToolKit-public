package com.skiiwa.bugout

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc139 item 7: tablet layout (davinci-tablet-layout-v1 aad4101d + v1-a c99c4a25). Breakpoints use the window width in dp (TL-1).
 *  The panels and the rail sit OUTSIDE the map box, so the map, its camera centre, the rose/speed cluster, the right-edge buttons and the
 *  MapLibre logo / (i) / scale all live in the visible map area by construction (TL-5, TL-6, TL-7, FIX-2). Compact: no panels, no rail. */
object Tablet139 {
    enum class Cls { COMPACT, MEDIUM, EXPANDED }
    const val MEDIUM_DP = 600; const val EXPANDED_DP = 840
    const val STEPS_DP = 360; const val STEPS_MIN_DP = 320; const val STEPS_MAX_FRAC = 0.35f; const val LAYERS_DP = 320; const val RAIL_DP = 80; const val TAB_DP = 48
    const val ROSE_SCALE = 1.15f; const val TITLE_SP = 20; const val PREFS = "tablet139"
    /** vc141 (Chris: "NO side panel!"): the one switch. Off = every width uses the phone (Compact) layout; the panels stay dormant. */
    const val ON = false
    fun active(widthDp: Int) = if (ON) cls(widthDp) else Cls.COMPACT
    val NONE = Widths(0f, 0f, 0f, false, false)
    fun cls(widthDp: Int) = when { widthDp < MEDIUM_DP -> Cls.COMPACT; widthDp < EXPANDED_DP -> Cls.MEDIUM; else -> Cls.EXPANDED }
    fun rail(c: Cls) = c == Cls.EXPANDED
    fun stepsPanel(c: Cls) = c != Cls.COMPACT
    fun layersPanel(c: Cls) = c == Cls.EXPANDED
    fun stepsDp(widthDp: Int) = minOf(STEPS_DP.toFloat(), maxOf(STEPS_MIN_DP.toFloat(), widthDp * STEPS_MAX_FRAC))
    /** Panel widths (open or the 48dp tab) for a window; the map keeps >= 50%: Layers collapses first, then Steps (TL-4). */
    data class Widths(val rail: Float, val steps: Float, val layers: Float, val stepsOpen: Boolean, val layersOpen: Boolean)
    fun widths(widthDp: Int, onMap: Boolean, stepsOpen: Boolean, layersOpen: Boolean): Widths { val c = cls(widthDp); val w = widthDp.toFloat()
        val r = if (rail(c)) RAIL_DP.toFloat() else 0f
        if (!onMap || c == Cls.COMPACT) return Widths(r, 0f, 0f, false, false)
        var so = stepsOpen; var lo = layersOpen && layersPanel(c)
        fun s() = if (so) stepsDp(widthDp) else TAB_DP.toFloat()
        fun l() = if (!layersPanel(c)) 0f else if (lo) LAYERS_DP.toFloat() else TAB_DP.toFloat()
        if (w - r - s() - l() < w / 2) lo = false; if (w - r - s() - l() < w / 2) so = false
        return Widths(r, s(), l(), so, lo) }
    /** 1.15x rose/speed on Expanded, applied by Land.ScaledCluster (outside the locked rose files, FIX-1). */
    @Volatile var roseScale = 1f
    fun scaleFor(c: Cls) = if (c == Cls.EXPANDED) ROSE_SCALE else 1f
    fun open(ctx: Context, panel: String) = ctx.getSharedPreferences(PREFS, 0).getBoolean(panel, true)
    fun setOpen(ctx: Context, panel: String, v: Boolean) = ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(panel, v).apply()
    const val STEPS = "Steps"; const val LAYERS = "Layers"; const val NO_ROUTE = "Start a route to see the steps here."
    const val MORE_LAYERS = "More layers (overlays, Alt Routes)"
}

/** TL-4: a collapsed panel is a 48dp tab with a chevron. */
@Composable fun PanelTab139(name: String, chevron: String, order: Float, onOpen: () -> Unit) =
    Box(Modifier.width(Tablet139.TAB_DP.dp).fillMaxHeight().background(TC.panel).clickable(onClick = onOpen)
        .semantics { contentDescription = "Open $name"; traversalIndex = order }.testTag("tablet:tab-$name"), contentAlignment = Alignment.Center) {
        Text(chevron, color = TC.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold) }

@Composable private fun PanelHead139(name: String, chevron: String, onClose: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = TC.ink, fontSize = Tablet139.TITLE_SP.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 16.dp))
        Box(Modifier.size(48.dp).clickable(onClick = onClose).semantics { contentDescription = "Collapse $name" }.testTag("tablet:collapse-$name"), contentAlignment = Alignment.Center) {
            Text(chevron, color = TC.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold) } }

/** TL-2: Steps panel: Upcoming action at the top, the steps, the ETA card at the bottom. */
@Composable fun StepsPanel139(widthDp: Float, r: RoadRoute?, p: Nav.Progress?, nowMs: Long, onClose: () -> Unit) =
    Column(Modifier.width(widthDp.dp).fillMaxHeight().background(TC.panel).statusBarsPadding().navigationBarsPadding().semantics { traversalIndex = 0f }.testTag("tablet:steps")) {
        PanelHead139(Tablet139.STEPS, "‹", onClose)
        val steps = r?.takeIf { RoadOnly.isRoad(it) }?.steps.orEmpty(); val from = ((p?.stepIndex ?: -1) + 1).coerceAtLeast(0)
        if (steps.isEmpty()) Text(Tablet139.NO_ROUTE, color = TC.ink2, fontSize = 16.sp, modifier = Modifier.padding(16.dp))
        else {
            steps.getOrNull(from)?.let { s -> Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).background(TC.chipBg).padding(12.dp).testTag("tablet:upcoming")) {
                Text("Upcoming", color = TC.ink2, fontSize = 16.sp); Text(s.text, color = TC.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) } }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                steps.drop(from + 1).forEach { s -> Text(s.text, color = TC.ink, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 6.dp)); HorizontalDivider(color = TC.rule) } }
            Text(NavSpec.peekSub(r!!, p, nowMs), color = TC.eta, fontSize = 16.sp, fontFamily = TC.dataFont, modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("tablet:eta"))
        }
        if (steps.isEmpty()) Spacer(Modifier.weight(1f))
    }

/** TL-3: Layers panel (Expanded): themes + Day/Night; the overlays and Alt Routes picker open the existing Layers pop-out. */
@Composable fun LayersPanel139(onMore: () -> Unit, onClose: () -> Unit) { val ctx = androidx.compose.ui.platform.LocalContext.current; val k = layersSkin()
    Column(Modifier.width(Tablet139.LAYERS_DP.dp).fillMaxHeight().background(TC.panel).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
        .semantics { traversalIndex = 2f }.testTag("tablet:layers")) {
        PanelHead139(Tablet139.LAYERS, "›", onClose)
        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DayNightToggle130(k)
            val th = Themes.loaded?.ok.orEmpty()
            ThemeStrip130(th.map { it.name }, Themes.current?.name ?: "", k, { n -> th.firstOrNull { it.name == n }?.let { Themes.choose(ctx, it) } }, { 0xFF8A8F98 to LayersSheet.BLUE })
            OutlinedButton(onMore, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tablet:moreLayers")) { Text(Tablet139.MORE_LAYERS, fontSize = 16.sp) } } } }

/** TL-9: NavigationRail (80dp) on Expanded; same tabs as the bottom bar. */
@Composable fun Rail139(items: List<Triple<String, String, Boolean>>, onTap: (Int) -> Unit) =
    Column(Modifier.width(Tablet139.RAIL_DP.dp).fillMaxHeight().background(TC.panel).statusBarsPadding().navigationBarsPadding().testTag("tablet:rail"),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
        items.forEachIndexed { i, (icon, label, sel) -> Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onTap(i) }.background(if (sel) TC.chipBg else androidx.compose.ui.graphics.Color.Transparent)
            .semantics { contentDescription = label }.testTag("tablet:rail-$i"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(icon, fontSize = 18.sp, color = if (sel) TC.accent else TC.chipIcon); Text(label, fontSize = 16.sp, maxLines = 2, color = if (sel) TC.accent else TC.ink,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center) } } }
