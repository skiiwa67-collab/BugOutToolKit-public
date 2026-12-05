package com.skiiwa.bugout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** 0.6.97 scroll cue (theme pass v1 §1, gate e6f §3 Soft-PASS): Tools flyout + Settings hub. Pure rules first.
 *  Bottom fade 24dp (top fade while scrolled), drawn only on overflow and never over a lethal row; a last-row peek ≥15dp;
 *  a 4dp scrollbar (thumb ≥48dp, ink at 40%) that fades in on scroll and out 1s after. Decorative only: nothing for TalkBack to read, no touch target. */
object ScrollCue {
    const val FADE_DP = 24f; const val PEEK_MIN_DP = 15f; const val BAR_DP = 4f; const val THUMB_MIN_DP = 48f; const val BAR_ALPHA = 0.4f; const val HIDE_MS = 1000L
    const val ROW_DP = 48f; const val PAD_DP = 4f
    fun bottomFade(canScrollForward: Boolean, lethalUnder: Boolean = false) = canScrollForward && !lethalUnder
    fun topFade(canScrollBackward: Boolean, lethalUnder: Boolean = false) = canScrollBackward && !lethalUnder
    /** The bar is never drawn when the list fits; otherwise only while (or up to 1s after) scrolling. */
    fun bar(overflow: Boolean, sinceScrollMs: Long?) = overflow && sinceScrollMs != null && sinceScrollMs <= HIDE_MS
    /** Height cap that leaves the next 48dp row peeking: [rows] full rows + padding + header + 20dp (15..24 = the peek). */
    fun capDp(rows: Int, headerDp: Float, peekDp: Float = 20f) = rows * ROW_DP + PAD_DP + headerDp + peekDp
    fun peekDp(capDp: Float, rows: Int, headerDp: Float) = capDp - (rows * ROW_DP + PAD_DP + headerDp)
    /** Thumb top and length (px) for a viewport [view] over content [content] scrolled [value]; min length [minPx]. */
    fun thumb(view: Float, content: Float, value: Float, minPx: Float): Pair<Float, Float> {
        if (content <= view || view <= 0f) return 0f to 0f
        val len = (view * view / content).coerceIn(minOf(minPx, view), view); val top = (value / (content - view)).coerceIn(0f, 1f) * (view - len)
        return top to len }
    /** Tools flyout cap: 8 rows + the "More" header (≈30dp) → row 9 peeks 20dp. */
    val TOOLS_CAP_DP = capDp(8, 30f)
}

private fun Modifier.cueDraw(top: Boolean, bottom: Boolean, surface: Color, ink: Color, barAlpha: Float, thumb: (Float, Float) -> Pair<Float, Float>): Modifier = drawWithContent {
    drawContent(); val f = ScrollCue.FADE_DP * density
    if (bottom) drawRect(Brush.verticalGradient(listOf(Color.Transparent, surface), startY = size.height - f, endY = size.height), Offset(0f, size.height - f), Size(size.width, f))
    if (top) drawRect(Brush.verticalGradient(listOf(surface, Color.Transparent), startY = 0f, endY = f), Offset.Zero, Size(size.width, f))
    if (barAlpha > 0f) { val (t, l) = thumb(size.height, density); val w = ScrollCue.BAR_DP * density
        if (l > 0f) drawRect(ink.copy(alpha = ScrollCue.BAR_ALPHA * barAlpha), Offset(size.width - w, t), Size(w, l)) } }

/** Cue for a verticalScroll(state) column. Apply it on the same (viewport) node, before verticalScroll. */
fun Modifier.scrollCue(state: ScrollState, surface: Color, ink: Color, lethalTop: Boolean = false, lethalBottom: Boolean = false): Modifier = composed {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(state.isScrollInProgress) { if (state.isScrollInProgress) shown = true else { kotlinx.coroutines.delay(ScrollCue.HIDE_MS); shown = false } }
    val a by animateFloatAsState(if (shown && state.maxValue > 0) 1f else 0f, tween(200), label = "cue")
    cueDraw(ScrollCue.topFade(state.canScrollBackward, lethalTop), ScrollCue.bottomFade(state.canScrollForward, lethalBottom), surface, ink, a) { h, density ->
        ScrollCue.thumb(h, h + state.maxValue, state.value.toFloat(), ScrollCue.THUMB_MIN_DP * density) } }

/** Cue for a LazyColumn(state). */
fun Modifier.scrollCue(state: LazyListState, surface: Color, ink: Color, lethalTop: Boolean = false, lethalBottom: Boolean = false): Modifier = composed {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(state.isScrollInProgress) { if (state.isScrollInProgress) shown = true else { kotlinx.coroutines.delay(ScrollCue.HIDE_MS); shown = false } }
    val over = state.canScrollForward || state.canScrollBackward
    val a by animateFloatAsState(if (shown && over) 1f else 0f, tween(200), label = "cue")
    cueDraw(ScrollCue.topFade(state.canScrollBackward, lethalTop), ScrollCue.bottomFade(state.canScrollForward, lethalBottom), surface, ink, a) { h, density ->
        val info = state.layoutInfo; val n = info.totalItemsCount; val vis = info.visibleItemsInfo
        if (n == 0 || vis.isEmpty()) 0f to 0f else { val avg = vis.sumOf { it.size }.toFloat() / vis.size
            ScrollCue.thumb(h, avg * n, state.firstVisibleItemIndex * avg + state.firstVisibleItemScrollOffset, ScrollCue.THUMB_MIN_DP * density) } } }
