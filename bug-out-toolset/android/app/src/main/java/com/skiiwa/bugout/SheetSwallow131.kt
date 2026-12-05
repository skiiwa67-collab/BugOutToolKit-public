package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity

/**
 * vc131 item 11 (Chris, device): a swipe that starts in the gaps between the Map details tiles scrolled the map under the
 * Layers sheet. The sheet surface now (1) consumes every pointer change on its whole area, gaps and padding included, in the
 * Final pass (after the sheet's own scroll, tiles and slider have handled it), and (2) eats any leftover nested scroll/fling,
 * so nothing reaches the MapView underneath. Tile sizes are unchanged (Da Vinci is speccing that separately).
 */
object SheetSwallow131 {
    val eatAll = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
        override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available }
    fun pastSlop(down: Offset?, now: Offset, far: Float) = down != null && (now - down).getDistance() > far
}

/** vc138 root cause (Chris, all devices: Layers would not scroll): consuming every change in the Final pass runs BEFORE the body's
 *  verticalScroll does its own Final-pass check while it is still inside touch slop, so the scroll saw "consumed" and cancelled on every
 *  small real-finger move (adb swipes with big first steps slipped through). Now a pointer is only eaten once it is past 2x touch slop,
 *  by which time the body's scroll (or a slider) already owns the drag; small moves and taps reach the children untouched. */
fun Modifier.sheetSwallow131(): Modifier = this.nestedScroll(SheetSwallow131.eatAll).pointerInput(Unit) {
    val far = viewConfiguration.touchSlop * 2f; val downs = HashMap<PointerId, Offset>()
    awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Final).changes.forEach { c ->
        if (c.changedToDownIgnoreConsumed()) downs[c.id] = c.position
        if (SheetSwallow131.pastSlop(downs[c.id], c.position, far)) c.consume()
        if (!c.pressed) downs.remove(c.id) } } } }

/** vc131 item 13 (Razr, font 1.5x): fully pulled up, the Layers sheet's top stays >= 8dp below the measured bottom of the top HUD / ETA pill
 *  (standard M3 behaviour: sheets never cover the top app bar). Old cap (90% of the window minus the status inset) still applies. */
object SheetClamp131 { const val HUD_GAP_DP = 8f
    fun fullDp(winDp: Float, topInsetDp: Float, hudBottomDp: Float): Float = minOf(winDp * 0.9f - topInsetDp, winDp - hudBottomDp - HUD_GAP_DP).coerceAtLeast(0f) }
/** vc131 item 13: measured root-bottom (px) of the top ETA pill while it is on screen; 0 when gone. */
object TopHud131 { var etaBottomPx by androidx.compose.runtime.mutableIntStateOf(0) }
