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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc131 item 12: Layers › Map details compact chips, Da Vinci v1 (5bf0b2e6) + v1-a (db80f90e), Saxon SOFT-PASS 7f4754e6.
 * 48dp chips in a FlowRow (8dp gap), 16sp labels that wrap (max 64dp tall at 1.3x), never clip. "All of these" first, full width.
 * Tokens (MD-2) are taken from the sheet's own skin, because the app's sheets are themed by [LayersSheet.Skin], not M3:
 *   secondaryContainer = text @16% over the surface, onSecondaryContainer = text, outline (MD-4: >=3:1) = sec, onSurfaceVariant = sec.
 * Layout keeps a trailing slot per chip so the v1-b split-chip "›" action can be added later (NOT wired: v1-b is still with Saxon).
 */
object MapDetails131 {
    const val CHIP_DP = 48; const val CHIP_MAX_DP = 64; const val CHIP_MIN_W_DP = 96; const val GAP_DP = 8; const val ICON_DP = 20; const val LABEL_SP = 16
    const val HEADER = "Map details"; const val SOME = "some on"
    enum class Tri { ON, OFF, SOME }
    fun master(on: Map<String, Boolean>): Tri { val l = LayersSheet.TILES.filter(LayersSheet::live).map { on[it.id] ?: false }
        return if (l.all { it }) Tri.ON else if (l.any { it }) Tri.SOME else Tri.OFF }
    /** MD-3: tap = every live layer on; when all are already on, all off. */
    fun masterTap(on: Map<String, Boolean>): Map<String, Boolean> { val all = master(on) == Tri.ON
        return on + LayersSheet.TILES.filter(LayersSheet::live).associate { it.id to !all } }
    fun says(t: LayersSheet.Tile, tri: Tri, b3d: Int): String = when {
        !LayersSheet.live(t) -> "${t.label}, ${LayersSheet.NOT_YET}"
        t.id == "all" -> "${t.label}, " + when (tri) { Tri.ON -> "on"; Tri.OFF -> "off"; Tri.SOME -> SOME } + ", toggle"
        t.id == "bld3d" -> "${t.label}, ${LayersSheet.B3D[b3d.coerceIn(0, 2)]}, toggle"
        else -> "${t.label}, ${if (tri == Tri.ON) "on" else "off"}, toggle" }
    fun glyph(tri: Tri) = when (tri) { Tri.ON -> "✓"; Tri.SOME -> "–"; Tri.OFF -> "" }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun MapDetailsChips131(local: Map<String, Boolean>, b3d: Int, k: LayersSheet.Skin, onLocal: (Map<String, Boolean>) -> Unit, onToggle: (String) -> Unit,
                                   onB3d: () -> Unit, modifier: Modifier = Modifier, bld3dOn: Boolean = false, stale: Set<String> = emptySet(), onDetail: ((String) -> Unit)? = null) {
    val txt = Color(k.text); val sec = Color(k.sec); val onFill = txt.copy(alpha = 0.16f)
    Column(modifier.fillMaxWidth().testTag("layers:details")) {
        Text(MapDetails131.HEADER, color = sec, fontSize = MapDetails131.LABEL_SP.sp, modifier = Modifier.padding(bottom = 8.dp).semantics { heading() }.testTag("layers:details:header"))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MapDetails131.GAP_DP.dp), verticalArrangement = Arrangement.spacedBy(MapDetails131.GAP_DP.dp)) {
            LayersSheet.ORDER.forEach { t -> val live = LayersSheet.live(t)
                val b3 = t.id == "bld3d"; val st = t.id in stale
                val tri = if (t.id == "all") MapDetails131.master(local) else if (b3) (if (bld3dOn) MapDetails131.Tri.ON else MapDetails131.Tri.OFF) else if (live && local[t.id] == true) MapDetails131.Tri.ON else MapDetails131.Tri.OFF
                val on = tri != MapDetails131.Tri.OFF; val sh = RoundedCornerShape(8.dp); val more = if (onDetail != null) MapDetails139.more(t.id) else null
                Row(Modifier.then(if (t.id == "all") Modifier.fillMaxWidth() else Modifier.widthIn(min = MapDetails131.CHIP_MIN_W_DP.dp))
                    .heightIn(min = MapDetails131.CHIP_DP.dp, max = MapDetails131.CHIP_MAX_DP.dp)
                    .then(if (on) Modifier.background(onFill, sh).border(2.dp, txt, sh) else Modifier.border(1.dp, sec, sh)).testTag("layers:chip:${t.id}"), verticalAlignment = Alignment.CenterVertically) {
                  Row(Modifier.heightIn(min = MapDetails131.CHIP_DP.dp).clickable(enabled = live && !b3) { when (t.id) {   // vc139: 3D buildings reads the map, it is not a switch
                        "all" -> { val n = MapDetails131.masterTap(local); val ch = LayersSheet.toggles(local, n); onLocal(n); ch.forEach(onToggle) }
                        else -> { onLocal(local + (t.id to !on)); onToggle(t.id) } } }
                    .clearAndSetSemantics { contentDescription = when { b3 -> MapDetails139.b3dSays(on); !live -> MapDetails131.says(t, tri, b3d); t.id == "all" -> MapDetails131.says(t, tri, b3d)
                            else -> MapDetails139.bodySays(t.label, on, st) }; if (live && !b3) role = Role.Checkbox
                        toggleableState = when (tri) { MapDetails131.Tri.ON -> androidx.compose.ui.state.ToggleableState.On; MapDetails131.Tri.OFF -> androidx.compose.ui.state.ToggleableState.Off; MapDetails131.Tri.SOME -> androidx.compose.ui.state.ToggleableState.Indeterminate } }
                    .padding(horizontal = 12.dp).testTag("layers:chip:${t.id}:body"), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.icon, color = if (t.id == "hazmat") Color(LayersSheet.AMBER) else if (on) txt else sec, fontSize = MapDetails131.LABEL_SP.sp, modifier = Modifier.width(MapDetails131.ICON_DP.dp))
                    Text(t.label, color = if (on) txt else sec, fontSize = MapDetails131.LABEL_SP.sp, maxLines = 2, softWrap = true, modifier = Modifier.padding(horizontal = 6.dp).testTag("layers:chip:label"))
                    if (!live && !b3) Text(LayersSheet.NOT_YET, color = sec, fontSize = 16.sp, modifier = Modifier.padding(end = 4.dp))
                    if (st) Text(MapDetails139.CLOCK, color = Color(MapDetails139.staleColor(k.sec)), fontSize = MapDetails131.LABEL_SP.sp, modifier = Modifier.testTag("layers:chip:${t.id}:stale"))   // CB-2: neutral, never amber
                    if (on) Text(MapDetails131.glyph(tri), color = txt, fontSize = MapDetails131.LABEL_SP.sp) }
                  if (more != null) Box(Modifier.size(MapDetails139.MORE_DP.dp).clickable { onDetail?.invoke(t.id) }
                        .clearAndSetSemantics { contentDescription = MapDetails139.moreSays(t.id) ?: ""; role = Role.Button }.testTag("layers:chip:${t.id}:more"), contentAlignment = Alignment.Center) {
                    Text("\u203A", color = txt, fontSize = 22.sp) } } } } } }   // v1-b split-chip slot, unused until Saxon clears v1-b
