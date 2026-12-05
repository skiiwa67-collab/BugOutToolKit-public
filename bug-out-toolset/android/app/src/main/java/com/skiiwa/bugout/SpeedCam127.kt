package com.skiiwa.bugout

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * vc126c item 5 speed camera (Da Vinci b43d547c + v1-b af2e5594; Saxon fa3bd981 / a0d67617). Camera only: reads the existing
 * smoothed nav speed, never touches GpsHub, the rose or RoseTap. t = (v−15)/45 in 0..1: pitch 30+30t, zoom 17−0.5t (vc139), YOU 65+15t %.
 * Speed: 5 s EMA, ±3 mph hysteresis; output eased (≤5°/s pitch, ≤0.5 zoom/s, 1.5 s ease). Pitch 0 in 2D (cam3d is null in 2D).
 * A pinch pauses it (userZoom3d is set, existing path); the rose recenter/double-tap clears userZoom3d and so re-arms it. Off in PiP.
 */
object SpeedCam127 {
    const val PREF = "speedTilt"; const val EMA_S = 5.0; const val HYST_MPH = 3.0; const val EASE_S = 1.5
    const val MAX_PITCH_PER_S = 5.0; const val MAX_ZOOM_PER_S = 0.5
    var on by mutableStateOf(true); private set
    fun load(c: Context) { on = c.getSharedPreferences("general", 0).getBoolean(PREF, true) }
    fun set(c: Context, v: Boolean) { on = v; c.getSharedPreferences("general", 0).edit().putBoolean(PREF, v).apply() }
    fun t(mph: Double) = ((mph - 15.0) / 45.0).coerceIn(0.0, 1.0)
    fun pitch(mph: Double) = Tilt136.start + (Tilt136.max - Tilt136.start) * t(mph)   // vc136 item 9: Dev sliders override Tilt134 defaults (debug only)   // vc134 item 1: 50..60 (was 30..60, read as 2D)
    fun zoom(mph: Double) = 17.0 - 0.5 * t(mph)   // vc139 (Chris): small speed zoom (was 2.5 levels); tilt is the main effect
    /** vc139 (Chris): + / − set the level from the camera as it was (offset included); later speed changes move it by the
     *  difference only (≤ 0.5), relative to that zoom, never a reset. [mphAtTap] is the speed when the user zoomed. */
    fun off(mph: Double) = 17.0 - zoom(mph)
    fun onTop(userZoom: Double, mph: Double, mphAtTap: Double) = userZoom - (off(mph) - off(mphAtTap))
    fun youFrac(mph: Double) = 0.65 + 0.15 * t(mph)
    fun youExtraTopDp(viewportDp: Float, frac: Double) = ((2 * frac - 1) * viewportDp).toFloat().coerceAtLeast(0f)
    data class Out(val pitch: Double, val zoom: Double, val frac: Double)
    /** Pure state machine so W.1 is unit-testable. */
    class State { var ema: Double? = null; var held = 0.0; var at = 0L; var out: Out? = null
        fun step(mph: Double, nowMs: Long): Out { val dt = if (at == 0L) 0.0 else ((nowMs - at) / 1000.0).coerceIn(0.0, 5.0); at = nowMs
            val e = ema?.let { it + (mph - it) * (1 - Math.exp(-dt / EMA_S)) } ?: mph; ema = e
            if (out == null || Math.abs(e - held) >= HYST_MPH) held = e
            val goal = Out(pitch(held), zoom(held), youFrac(held)); val o = out ?: return goal.also { out = it }
            val k = (dt / EASE_S).coerceIn(0.0, 1.0)
            fun mv(a: Double, b: Double, max: Double) = a + ((b - a) * k).coerceIn(-max * dt, max * dt)
            return Out(mv(o.pitch, goal.pitch, MAX_PITCH_PER_S), mv(o.zoom, goal.zoom, MAX_ZOOM_PER_S), mv(o.frac, goal.frac, 0.1)).also { out = it } } }
    val live = State()
    fun active(userZoom: Double?, inPip: Boolean) = on && userZoom == null && !inPip
}
