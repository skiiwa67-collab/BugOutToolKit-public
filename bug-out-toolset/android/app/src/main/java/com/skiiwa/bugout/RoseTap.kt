package com.skiiwa.bugout

import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics

/** 0.6.97 F53' (gate e6f §5 item 1 + e6e-b): the rose is the recenter control. The old recenter buttons and the Re-center pill are gone.
 *  Single tap = the old :990 recenter, on the first tap-up. Double tap = the plain 2D/3D switch (the first tap has already recentred).
 *  Pan, fling, pinch, rotate and long press that start on the rose go on to the map. The rose itself has no Compose gesture
 *  handler (it would swallow map gestures); the map view reads the rose box and decides before MapLibre sees the touch. */
object RoseTap {
    const val TAG = "nav:rose"; const val A11Y_RECENTER = "Recenter"; const val A11Y_SWITCH = "Switch to 2D/3D"; const val CD = "Compass, tap to recenter"
    enum class Out { NONE, TAP, DOUBLE, PASS }

    /** Pure decision logic (unit tested). Times in ms, positions in px. */
    class Gesture(val slopPx: Float, val doubleMs: Long, val longMs: Long, val doubleSlopPx: Float) {
        var pending = false; private set
        var passing = false; private set
        private var downT = 0L; private var dx = 0f; private var dy = 0f
        private var lastUpT = -1L; private var ux = 0f; private var uy = 0f
        fun down(t: Long, x: Float, y: Float): Out { pending = true; passing = false; downT = t; dx = x; dy = y; return Out.NONE }
        fun move(t: Long, x: Float, y: Float): Out = if (pending && (Math.hypot((x - dx).toDouble(), (y - dy).toDouble()) > slopPx || t - downT >= longMs)) pass() else Out.NONE
        fun secondPointer(): Out = if (pending) pass() else Out.NONE
        fun longTimeout(): Out = if (pending) pass() else Out.NONE
        fun up(t: Long, x: Float, y: Float): Out {
            if (!pending) { passing = false; return Out.NONE }
            pending = false
            if (t - downT >= longMs || Math.hypot((x - dx).toDouble(), (y - dy).toDouble()) > slopPx) { lastUpT = -1L; return Out.PASS }
            val dbl = lastUpT >= 0 && downT - lastUpT <= doubleMs && Math.hypot((x - ux).toDouble(), (y - uy).toDouble()) <= doubleSlopPx
            return if (dbl) { lastUpT = -1L; Out.DOUBLE } else { lastUpT = t; ux = x; uy = y; Out.TAP } }   // triple tap = one switch
        fun cancel() { pending = false; passing = false }
        private fun pass(): Out { pending = false; passing = true; lastUpT = -1L; return Out.PASS }
    }

    /** The live rose: its box in window px and the two actions. */
    class Target(val onTap: () -> Unit, val onDouble: () -> Unit) { @Volatile var rect: android.graphics.RectF? = null }
    @Volatile var target: Target? = null
    fun hit(x: Float, y: Float): Target? = target?.takeIf { it.rect?.contains(x, y) == true }
}

/** Marks the whole rose box (Rose3d 118×125dp / 2D dial 118dp) as the tap target, tagged nav:rose, with the a11y actions. Draws nothing. */
@Composable fun Modifier.roseTarget(onTap: () -> Unit, onDouble: () -> Unit): Modifier {
    val tap = rememberUpdatedState(onTap); val dbl = rememberUpdatedState(onDouble)
    val me = remember { RoseTap.Target({ tap.value() }, { dbl.value() }) }
    DisposableEffect(me) { RoseTap.target = me; onDispose { if (RoseTap.target === me) RoseTap.target = null } }
    return this.testTag(RoseTap.TAG)
        .onGloballyPositioned { c -> val r = c.boundsInWindow(); me.rect = android.graphics.RectF(r.left, r.top, r.right, r.bottom); RoseTap.target = me }
        .semantics(mergeDescendants = true) { contentDescription = RoseTap.CD
            onClick(RoseTap.A11Y_RECENTER) { me.onTap(); true }
            customActions = listOf(CustomAccessibilityAction(RoseTap.A11Y_RECENTER) { me.onTap(); true }, CustomAccessibilityAction(RoseTap.A11Y_SWITCH) { me.onDouble(); true }) }
}

/** MapLibre view that hands touches starting on the rose (or, 0.6.97 F60d, on MY PIN) to a [RoseTap.Gesture]; anything that is not a tap is replayed to the map. */
class RoseTapMapView(ctx: android.content.Context) : org.maplibre.android.maps.MapView(ctx) {
    private val vc = ViewConfiguration.get(ctx)
    private fun gesture() = RoseTap.Gesture(vc.scaledTouchSlop.toFloat(), ViewConfiguration.getDoubleTapTimeout().toLong(), ViewConfiguration.getLongPressTimeout().toLong(), vc.scaledDoubleTapSlop.toFloat())
    private val gRose = gesture(); private val gPin = gesture(); private var g = gRose
    private var cur: RoseTap.Target? = null
    private var held: MotionEvent? = null; private var tracking = false; private val loc = IntArray(2)
    private val long = Runnable { if (g.longTimeout() == RoseTap.Out.PASS) flush(null) }
    private fun wx(ev: MotionEvent) = ev.x + loc[0]; private fun wy(ev: MotionEvent) = ev.y + loc[1]
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) { getLocationInWindow(loc); removeCallbacks(long); held?.recycle(); held = null
            // 0.6.97 HOME v1-c-c MF-H3: rose, then hazard plates / clusters, then the nearer of HOME and MY PIN, then MapLibre.
            val rose = RoseTap.hit(wx(ev), wy(ev))
            val near = if (rose == null) HomeTap.pick(wx(ev), wy(ev), HomeTap.rOf(HomeTap.target?.rect), HomeTap.rOf(PinTap.hit(wx(ev), wy(ev))?.rect)) { HomeTap.hazardAt?.invoke(wx(ev), wy(ev)) == true } else HomeTap.Who.NONE
            val pin = if (near == HomeTap.Who.PIN) PinTap.target else null; val home = if (near == HomeTap.Who.HOME) HomeTap.target else null
            if (pin == null) PinTap.target?.onOutside?.invoke()
            if (home == null) HomeTap.target?.onOutside?.invoke()
            tracking = rose != null || pin != null || home != null
            if (!tracking) return super.dispatchTouchEvent(ev)
            if (rose != null) { g = gRose; cur = rose } else if (pin != null) { g = gPin; cur = RoseTap.Target(pin!!.onTap, pin.onDouble) }
            else { g = gPin; cur = RoseTap.Target(home!!.onTap, home.onDouble) }
            g.down(ev.eventTime, wx(ev), wy(ev)); held = MotionEvent.obtain(ev); postDelayed(long, g.longMs); return true }
        if (!tracking) return super.dispatchTouchEvent(ev)
        if (g.passing) { if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) { tracking = false; g.cancel() }; return super.dispatchTouchEvent(ev) }
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (g.move(ev.eventTime, wx(ev), wy(ev)) == RoseTap.Out.PASS) flush(ev)
            MotionEvent.ACTION_POINTER_DOWN -> if (g.secondPointer() == RoseTap.Out.PASS) flush(ev)
            MotionEvent.ACTION_UP -> { removeCallbacks(long); val t = cur
                when (g.up(ev.eventTime, wx(ev), wy(ev))) { RoseTap.Out.TAP -> t?.onTap?.invoke(); RoseTap.Out.DOUBLE -> t?.onDouble?.invoke()
                    RoseTap.Out.PASS -> { flush(null); super.dispatchTouchEvent(ev) }; else -> {} }
                held?.recycle(); held = null; tracking = false }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(long); g.cancel(); held?.recycle(); held = null; tracking = false }
        }
        return true
    }
    private fun flush(ev: MotionEvent?) { removeCallbacks(long); held?.let { super.dispatchTouchEvent(it); it.recycle() }; held = null; ev?.let { super.dispatchTouchEvent(it) } }
}
