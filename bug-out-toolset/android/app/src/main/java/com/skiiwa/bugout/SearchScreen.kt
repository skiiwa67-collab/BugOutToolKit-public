package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

/** 0.6.86 Da Vinci search screen v1 (14deb233): section model; sample places only in shots. */
object SearchScreen {
    const val BAR_DP = 56; const val HISTORY_OFF = "History is off"; const val NO_ETA = "—"
    data class Recent(val name: String, val addr: String, val atMs: Long, val terminal: Boolean = false)
    enum class Sec { PARKED, CHIPS, CURRENT, RECENT, LISTS, SEE_ALL, RESULTS }
    fun sections(query: String, parked: Boolean, historyOn: Boolean): List<Sec> = if (query.isNotBlank()) listOf(Sec.RESULTS)
        else listOfNotNull(Sec.PARKED.takeIf { parked }, Sec.CHIPS, Sec.CURRENT, Sec.RECENT, Sec.LISTS, Sec.SEE_ALL)
    fun recentOrder(r: List<Recent>) = r.sortedWith(compareByDescending<Recent> { it.terminal }.thenByDescending { it.atMs })
    fun recentRows(r: List<Recent>, historyOn: Boolean): List<Recent>? = if (historyOn) recentOrder(r) else null
    fun chipEta(min: Double?, hasFix: Boolean) = if (hasFix && min != null) "${Math.round(min)} min" else NO_ETA
    fun hours(open: Boolean?, closes: String?) = when (open) { true -> "Open" + (closes?.let { " · closes $it" } ?: ""); false -> "Closed"; null -> null }
    /** One-tap routing keeps the current truck profile, hazmat flag off. */
    fun routeFlags(truck: Boolean) = truck to false
    fun allowed(lockScreen: Boolean, pip: Boolean) = !lockScreen && !pip
    fun twoColumn(landscape: Boolean) = landscape

    // ---- v1.1 (b8b203c9, mocks v1.1b) + gate decisions v3 (27b59315) ----
    const val BLUE = 0xFF56B4E9; const val ROW_DP = 56; const val ICON_DP = 24; const val CHIP_LINES = 2
    /** Saved places known to the screen: fixed slots (set or not) + custom places. Values (addresses, coordinates) never reach this screen. */
    data class Slots(val home: Boolean = false, val work: Boolean = false, val terminal: Boolean = false, val custom: List<String> = emptyList(), val etaMin: Map<String, Double> = emptyMap())
    data class Chip(val id: String, val text: String, val add: Boolean)
    val FIXED = listOf("Home", "Work", "Terminal")
    /** Home, Work, Terminal always first ("+ Add Home" when unset), then custom places. Chip text "<name> · 12 min", a dash before a fix. */
    fun chips(s: Slots, hasFix: Boolean): List<Chip> = FIXED.map { n -> val set = when (n) { "Home" -> s.home; "Work" -> s.work; else -> s.terminal }
        if (set) Chip(n, "$n · ${chipEta(s.etaMin[n], hasFix)}", false) else Chip(n, "+ Add $n", true) } + s.custom.map { Chip(it, "$it · ${chipEta(s.etaMin[it], hasFix)}", false) }
    fun savedCount(s: Slots) = listOf(s.home, s.work, s.terminal).count { it } + s.custom.size
    fun allSaved(n: Int) = "All saved ($n)"
    /** Pack chips into at most [lines] lines ([keep] first chips always shown); when they don't all fit, the "All saved" chip takes the end of the last line. Returns how many chips show and whether the indicator shows. */
    fun pack(widths: List<Int>, indicatorW: Int, maxW: Int, gap: Int, lines: Int = CHIP_LINES, keep: Int = 0): Pair<Int, Boolean> {
        fun fit(n: Int, ind: Boolean): Boolean { var line = 1; var x = 0
            val ws = widths.take(n) + if (ind) listOf(indicatorW) else emptyList()
            for (w in ws) { val need = if (x == 0) w else x + gap + w; if (need <= maxW || x == 0) { x = if (x == 0) minOf(w, maxW) else need } else { line++; x = minOf(w, maxW) }; if (line > lines) return false }
            return true }
        if (fit(widths.size, false)) return widths.size to false
        val k = minOf(keep, widths.size)   // 0.6.89 #6: the fixed Home/Work/Terminal chips are never dropped (they wrap instead)
        for (n in widths.size - 1 downTo k) if (fit(n, true)) return n to true
        return k to (k < widths.size) }
    /** Parked row menu: Clear only (gate v3: the parked spot is private, no Share). */
    val PARKED_MENU = listOf("Clear parked spot")
    data class SavedList(val name: String, val count: Int, val open: Boolean? = null, val closes: String? = null)
    fun listTitle(l: SavedList) = "${l.name} · ${l.count} ${if (l.count == 1) "place" else "places"}"
    val FILTERS = listOf("All of these", "Places", "Addresses", "Truck stops", "Chargers", "Mesh devices", "Family")
    /** Multi-select; "All of these" clears the others; nothing left means All of these. */
    fun toggleFilter(sel: Set<String>, f: String): Set<String> = if (f == FILTERS[0]) setOf(f) else {
        val n = (sel - FILTERS[0]).let { if (f in it) it - f else it + f }; if (n.isEmpty()) setOf(FILTERS[0]) else n }
    const val TURN_ON = "Turn on"
    /** Clear X only with text in the field. */
    fun showClear(q: String) = q.isNotEmpty()
    /** Field fill: Light #F1F3F4 on white, Night Ops #1A120A on #0D0904, other themes their chip fill. */
    /** vc141 (Chris, ArtPad Da Vinci): the field fill is the theme chip_bg (cream #F6EDD8) but the text used the panel ink (pale), ~1.1:1.
     *  Text/cursor and placeholder now come from the FILL: keep the panel ink when it already reaches [MIN_CONTRAST], else the best of dark/white. */
    const val MIN_CONTRAST = 4.5
    private fun opaque(c: Long) = c or 0xFF000000L
    private fun best(fill: Long) = listOf(0xFF1A1A1AL, 0xFFFFFFFFL).maxBy { MyPins.contrast(it, opaque(fill)) }
    fun fieldInk(fill: Long, ink: Long) = if (MyPins.contrast(opaque(ink), opaque(fill)) >= MIN_CONTRAST) ink else best(fill)
    fun fieldHint(fill: Long, ink2: Long) = when { MyPins.contrast(opaque(ink2), opaque(fill)) >= MIN_CONTRAST -> ink2
        else -> listOf(0xFF4A4A4AL, 0xFFC8C8C8L).filter { MyPins.contrast(it, opaque(fill)) >= MIN_CONTRAST }.maxByOrNull { MyPins.contrast(it, opaque(fill)) } ?: best(fill) }
    fun fieldArgb(night: Boolean, lightSurface: Boolean, chip: Long) = if (night) 0xFF1A120A else if (lightSurface) 0xFFF1F3F4 else chip
}

@Composable fun SearchRecentRow(r: SearchScreen.Recent, onRoute: () -> Unit, ink: Color = TC.ink, ink2: Color = TC.ink2) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(r.name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2); Text(r.addr, color = ink2, fontSize = 16.sp)
        if (r.terminal) Text("Pinned", color = ink, fontSize = 16.sp, modifier = Modifier.testTag("search:pinned")) }
    RouteButton(onClick = onRoute) }

/** v1.1 chips: at most 2 lines at any text size, never cut by the edge; "All saved (N)" ends line 2 when more don't fit. */
@Composable fun TwoLineChips(chips: List<@Composable () -> Unit>, indicator: @Composable () -> Unit, gap: androidx.compose.ui.unit.Dp = 8.dp, keep: Int = SearchScreen.FIXED.size) =
    androidx.compose.ui.layout.Layout(contents = listOf({ chips.forEach { it() } }, indicator), modifier = Modifier.fillMaxWidth().testTag("search:chips")) { (cm, im), c ->
        val g = gap.roundToPx(); val loose = c.copy(minWidth = 0, minHeight = 0)
        val ps = cm.map { it.measure(loose) }; val ip = im.firstOrNull()?.measure(loose)
        val (n, ind) = SearchScreen.pack(ps.map { it.width }, ip?.width ?: 0, c.maxWidth, g, keep = keep)
        val shown = ps.take(n) + if (ind && ip != null) listOf(ip) else emptyList()
        val pos = ArrayList<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>(); var x = 0; var y = 0; var lineH = 0
        shown.forEach { p -> if (x > 0 && x + g + p.width > c.maxWidth) { y += lineH + g; x = 0; lineH = 0 }; val px = if (x == 0) 0 else x + g; pos += Triple(p, px, y); x = px + p.width; lineH = maxOf(lineH, p.height) }
        layout(c.maxWidth, y + lineH) { pos.forEach { (p, px, py) -> p.place(px, py) } } }

@Composable fun SlotChip(text: String, ink: Color, outline: Color, fill: Color, onClick: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).background(fill, RoundedCornerShape(24.dp))
    .border(1.dp, outline, RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
    Text(text, color = ink, fontSize = 16.sp, maxLines = 2, softWrap = true) }

/** Theme-tinted mic (no color emoji), drawn so it follows the text color. */
@Composable fun MicIcon(tint: Color) = androidx.compose.foundation.Canvas(Modifier.size(24.dp)) { val w = size.width; val st = 2.dp.toPx()
    drawRoundRect(tint, androidx.compose.ui.geometry.Offset(w * .36f, w * .1f), androidx.compose.ui.geometry.Size(w * .28f, w * .48f), androidx.compose.ui.geometry.CornerRadius(w * .14f))
    drawArc(tint, 0f, 180f, false, androidx.compose.ui.geometry.Offset(w * .24f, w * .3f), androidx.compose.ui.geometry.Size(w * .52f, w * .42f), style = androidx.compose.ui.graphics.drawscope.Stroke(st))
    drawLine(tint, androidx.compose.ui.geometry.Offset(w / 2, w * .72f), androidx.compose.ui.geometry.Offset(w / 2, w * .9f), st) }
