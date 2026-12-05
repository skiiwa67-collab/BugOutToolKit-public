package com.skiiwa.bugout

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc119 pinned close (Da Vinci davinci-pinned-close-v1 4a8c4b6c, Saxon gate saxon-gate-pinned-close-v1 3b8481e0 P1-P4).
 * One shared close for every sheet / menu header: 48dp target, 40dp filled round chip, 20dp ✕ (2.5dp stroke, round caps).
 * Chip = the skin's ink, glyph = the skin's surface. Sits last in a sticky header row (outside the scroll), chip edge 8dp from
 * the row's right edge, vertically centred on the title row. Closing never ends navigation (it only dismisses the sheet).
 */
object SheetClose119 {
    const val TOUCH_DP = 48f; const val CHIP_DP = 40f; const val GLYPH_DP = 20f; const val STROKE_DP = 2.5f
    const val EDGE_DP = 8f
    /** End padding of the 48dp target so the 40dp chip's edge lands [EDGE_DP] from the row edge. */
    const val END_PAD_DP = EDGE_DP - (TOUCH_DP - CHIP_DP) / 2f
    const val PRESS_SCALE = 0.92f; const val PRESS_OVERLAY = 0.12f
    const val CHIP_MIN_CR = 3.0; const val GLYPH_MIN_CR = 4.5
    fun label(sheet: String) = "Close $sheet"
    fun tag(sheet: String) = "close:" + sheet.lowercase().replace(' ', '-')
    /** Chip / glyph colours for a skin: chip = ink (k.text), glyph = surface (k.surf). */
    fun chip(ink: Long) = ink
    fun glyph(surf: Long) = surf
    private fun ch(c: Double) = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    /** WCAG relative luminance of an opaque ARGB colour (same formula as Compose Color.luminance()). */
    fun lum(argb: Long): Double = 0.2126 * ch(((argb shr 16) and 0xFF) / 255.0) + 0.7152 * ch(((argb shr 8) and 0xFF) / 255.0) + 0.0722 * ch((argb and 0xFF) / 255.0)
    fun cr(a: Long, b: Long): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    /** C.2: chip vs surface >= 3:1 and glyph (= surface) vs chip >= 4.5:1. */
    fun chipOk(ink: Long, surf: Long) = cr(chip(ink), surf) >= CHIP_MIN_CR
    fun glyphOk(ink: Long, surf: Long) = cr(glyph(surf), chip(ink)) >= GLYPH_MIN_CR
    /** Runtime skin (P1): the same path as layersSkin(), from a theme's real panel / ink / ink2. */
    fun skinOf(t: AppTheme): LayersSheet.Skin = t.argb("panel").let { p -> LayersSheet.skin(ThemeMap.nightOps(t), lum(p).toFloat(), p, t.argb("ink"), t.argb("ink2"), LayersSheet.isLightTheme(t.id, t.name)) }

    /** P2/P3: the Search field row (back, field + in-field clear, mic, close) at a width and font scale. Fixed parts are dp, so font scale never moves them. */
    const val BACK_DP = 48f; const val MIC_DP = 48f; const val CLEAR_DP = 48f; const val FIELD_MIN_DP = 120f
    data class SearchRow(val backEnd: Float, val fieldStart: Float, val fieldEnd: Float, val micStart: Float, val micEnd: Float, val closeStart: Float, val chipEnd: Float, val rowEnd: Float) {
        val fieldDp get() = fieldEnd - fieldStart
        val chipEdgeDp get() = rowEnd - chipEnd
        val micCloseOverlap get() = micEnd > closeStart
    }
    fun searchRow(rowDp: Float, @Suppress("UNUSED_PARAMETER") fontScale: Float = 1f): SearchRow {
        val closeStart = rowDp - END_PAD_DP - TOUCH_DP; val micStart = closeStart - MIC_DP
        return SearchRow(BACK_DP, BACK_DP, micStart, micStart, closeStart, closeStart, closeStart + (TOUCH_DP + CHIP_DP) / 2f, rowDp) }
    /** Title row: the title gets what is left after the close target; it ellipsizes, never pushes the chip. */
    fun titleRoomDp(rowDp: Float, startPadDp: Float, otherDp: Float = 0f) = maxOf(0f, rowDp - startPadDp - otherDp - END_PAD_DP - TOUCH_DP)
}

/** C2 pin detail: a close with unsaved edits keeps the draft (name + note) for that pin; reopening the pin restores it. Never discards a typed name. */
object PinDraft119 {
    private val drafts = HashMap<LatLon, Pair<String, String>>()
    @Synchronized fun keep(p: Place, name: String, note: String) { if (PinEdit.dirty(p, name, note)) drafts[p.at] = name to note else drafts.remove(p.at) }
    @Synchronized fun name(p: Place) = drafts[p.at]?.first ?: p.name
    @Synchronized fun note(p: Place) = drafts[p.at]?.second ?: p.note
    @Synchronized fun clear(p: Place) { drafts.remove(p.at) }
    @Synchronized fun has(p: Place) = drafts.containsKey(p.at)
}

private fun argbL(c: Color) = c.toArgb().toLong() and 0xFFFFFFFFL

/** The shared pinned close. Put it last in a header row whose right edge is the sheet edge (no end padding on the row). */
@Composable
fun SheetClose(sheet: String, ink: Color, surf: Color, modifier: Modifier = Modifier, onClose: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState(); val view = LocalView.current
    val label = SheetClose119.label(sheet)
    Box(modifier.padding(end = SheetClose119.END_PAD_DP.dp).size(SheetClose119.TOUCH_DP.dp).keepOut(SheetClose119.tag(sheet))
        .clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = label) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onClose() }
        .semantics { contentDescription = label; role = Role.Button; traversalIndex = 1f }.testTag(SheetClose119.tag(sheet)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(SheetClose119.CHIP_DP.dp).graphicsLayer { val s = if (pressed) SheetClose119.PRESS_SCALE else 1f; scaleX = s; scaleY = s }
            .clip(CircleShape).background(SheetClose119.chip(argbL(ink)).let { Color(it) })
            .background(if (pressed) surf.copy(alpha = SheetClose119.PRESS_OVERLAY) else Color.Transparent), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(SheetClose119.GLYPH_DP.dp)) { val w = SheetClose119.STROKE_DP.dp.toPx(); val i = w / 2f; val e = size.width - i; val g = Color(SheetClose119.glyph(argbL(surf)))
                drawLine(g, Offset(i, i), Offset(e, e), w, StrokeCap.Round); drawLine(g, Offset(e, i), Offset(i, e), w, StrokeCap.Round) } } }
}

/** Sticky header: title (ellipsizes, 1 line) + the pinned close. [onTitle] keeps a header row that was tappable before. */
@Composable
fun SheetHead119(title: String, ink: Color, surf: Color, fontSize: TextUnit = 18.sp, weight: FontWeight = FontWeight.Bold, startPad: Int = 12, onTitle: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}, onClose: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = SheetClose119.TOUCH_DP.dp).then(if (onTitle != null) Modifier.clickable(onClick = onTitle) else Modifier).padding(start = startPad.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = ink, fontSize = fontSize, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing()
        SheetClose(title, ink, surf, onClose = onClose) }

/** The overlay sheets inside App() (AGES / INCIDENT / DEST): the old "▼ Close" header, now the pinned close (#1A1F27 surface, Fg ink). */
@Composable
fun OverlaySheetHead119(title: String, onClose: () -> Unit) = SheetHead119(title, Fg, Color(OVERLAY_SURF), onTitle = onClose, onClose = onClose)
const val OVERLAY_SURF = 0xFF1A1F27

// vc126c Saxon M-4: MoreHead119 (the dead "More" sheet header, no callers) removed.
