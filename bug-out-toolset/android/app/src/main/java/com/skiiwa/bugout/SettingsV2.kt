package com.skiiwa.bugout

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.82 Settings v2 (Da Vinci HANDOFF-ADA + SPEC): 8 colored areas. Tile/text pairs per theme; checked by [contrastWith]. */
enum class Area(val title: String, val glyph: String, val light: Pair<Color, Color>, val night: Pair<Color, Color>, val route: String) {
    Routing("Map & Routing", "⛟", Color(0xFF0072B2) to Color(0xFF0072B2), Color(0xFF0072B2) to Color(0xFF2B8ABF), "settings/routing"),
    Mesh("Mesh", "≋", Color(0xFF9A7BFF) to Color(0xFF7D64CF), Color(0xFF9A7BFF) to Color(0xFF9A7BFF), "settings/mesh"),
    Family("Contacts", "♥", Color(0xFF882255) to Color(0xFF882255), Color(0xFF9D4A74) to Color(0xFFB06D8F), "settings/family"),
    Alerts("Alerts", "!", Color(0xFFCC79A7) to Color(0xFFA36186), Color(0xFFCC79A7) to Color(0xFFCC79A7), "settings/alerts"),
    Map("Map", "⌖", Color(0xFF009E73) to Color(0xFF008662), Color(0xFF009E73) to Color(0xFF009E73), "settings/map"),
    Privacy("Privacy", "◐", Color(0xFFF0E442) to Color(0xFF7F7923), Color(0xFFF0E442) to Color(0xFFF0E442), "settings/privacy"),
    Debug("Dev Options", "⚙", Color(0xFF5E6673) to Color(0xFF5E6673), Color(0xFF5E6673) to Color(0xFF7D838E), "settings/debug");
    fun tile(night: Boolean) = (if (night) this.night else light).first
    fun text(night: Boolean) = (if (night) this.night else light).second
    /** Black glyph on light tiles, white otherwise (SPEC: luminance > 0.18). */
    fun glyphOn(night: Boolean) = if (tile(night).luminance() > 0.18f) Color.Black else Color.White
}

object SettingsColors {
    val SURFACE_LIGHT = Color(0xFFFFFFFF); val SURFACE_NIGHT = Color(0xFF171A1F)
    fun surface(night: Boolean) = if (night) SURFACE_NIGHT else SURFACE_LIGHT
    /** Night palette for every dark theme; the Light palette only on the Light theme file. */
    fun night(themeFile: String?) = themeFile != "light.json"
}

/** WCAG 2.x contrast ratio between two opaque colors, 1.0..21.0. */
fun Color.contrastWith(other: Color): Float {
    val a = luminance(); val b = other.luminance()
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}

enum class ControlKind { Switch, Chips }

/** SPEC LabeledControlRow: side by side only if it fits at this width and font scale; else label on top, control below. Rows >= 48dp, 16sp, no ellipsis. */
@androidx.compose.runtime.Composable
fun LabeledControlRow(label: String, kind: ControlKind = ControlKind.Chips, color: Color = Fg, control: @androidx.compose.runtime.Composable () -> Unit) {
    androidx.compose.ui.layout.SubcomposeLayout(Modifier.fillMaxWidth().heightIn(min = 48.dp)) { c ->
        val gap = 12.dp.roundToPx(); val minLabel = 120.dp.roundToPx(); val minH = 48.dp.roundToPx()
        val ctrl = subcompose("c", control).map { it.measure(androidx.compose.ui.unit.Constraints(maxWidth = c.maxWidth)) }
        val cw = ctrl.maxOfOrNull { it.width } ?: 0
        val labelIntrinsic = subcompose("m") { androidx.compose.material3.Text(label, fontSize = 16.sp) }.first().maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity)
        val side = when (kind) { ControlKind.Switch -> c.maxWidth - cw - gap >= minLabel; ControlKind.Chips -> labelIntrinsic + gap + cw <= c.maxWidth }
        val lw = if (side) c.maxWidth - cw - gap else c.maxWidth
        val lab = subcompose("l") { androidx.compose.material3.Text(label, color = color, fontSize = 16.sp) }.map { it.measure(androidx.compose.ui.unit.Constraints(maxWidth = lw)) }
        val lh = lab.maxOfOrNull { it.height } ?: 0; val ch = ctrl.maxOfOrNull { it.height } ?: 0
        val h = maxOf(minH, if (side) maxOf(lh, ch) else lh + 8.dp.roundToPx() + ch)
        layout(c.maxWidth, h) {
            if (side) { lab.forEach { it.place(0, (h - lh) / 2) }; ctrl.forEach { it.place(c.maxWidth - cw, (h - ch) / 2) } }
            else { lab.forEach { it.place(0, 0) }; ctrl.forEach { it.place(if (kind == ControlKind.Switch) c.maxWidth - cw else 0, lh + 8.dp.roundToPx()) } }
        }
    }
}
