package com.skiiwa.bugout

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex

/** vc121 #1: the ‹ pull-out tools flyout closes on a tap anywhere outside it. A stock full-size scrim sits under the right stack
 *  and over the map and every other map overlay: it takes the whole gesture (nothing reaches the map) and only closes the panel.
 *  Saxon H-1 stays: the Alt Routes button lives in the stack above the scrim, so a tap there while the panel is open only closes it. */
object ToolsScrim121 {
    const val Z = 6f; const val Z_STACK = 7f   // above the nav column (5f) and the panel (1f inside the stack)
    const val CD = "Close map tools"; const val TAG = "map:toolsScrim"
    /** The right stack is lifted over the scrim only while the panel is open; closed, it keeps its old z (0). */
    fun z(open: Boolean) = if (open) Z_STACK else 0f
    enum class Hit { PANEL, STACK, OUTSIDE }
    enum class Effect { PANEL_ITEM, STACK_CONTROL, CLOSE_ONLY, MAP }
    /** Pure tap routing (the AT): with the panel open, an outside tap only closes it and never reaches the map. */
    fun route(open: Boolean, hit: Hit): Effect = when {
        hit == Hit.PANEL && open -> Effect.PANEL_ITEM
        hit == Hit.STACK -> Effect.STACK_CONTROL
        open -> Effect.CLOSE_ONLY
        else -> Effect.MAP }
}

@Composable fun BoxScope.ToolsScrim121(open: Boolean, onClose: () -> Unit) {
    if (!open) return
    val close by rememberUpdatedState(onClose)
    Box(Modifier.matchParentSize().zIndex(ToolsScrim121.Z).testTag(ToolsScrim121.TAG)
        .semantics { contentDescription = ToolsScrim121.CD; onClick { close(); true } }
        .pointerInput(Unit) { awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false).consume()
            while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break }
            close() } })
}
