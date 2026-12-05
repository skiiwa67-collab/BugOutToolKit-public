package com.skiiwa.bugout

/** 0.6.84 (Chris, Da Vinci placement): the always-on 3D/2D toggle. Browse (no route) is manual only: a tap flips it,
 *  nothing else (speed, standing still) changes it. Nav keeps its own auto/tap path. */
object Browse3d {
    const val CD_TO_3D = "Switch to 3D view"; const val CD_TO_2D = "Switch to 2D view"
    const val PREF = "view3d"; const val GAP_DP = 12; const val END_DP = 16
    fun tap(is3d: Boolean): Boolean = !is3d
    /** 0.6.84 #2: browse AND nav ignore speed on the 1 s tick: only [tap] changes the state. */
    fun tick(is3d: Boolean, @Suppress("UNUSED_PARAMETER") mph: Double?): Boolean = is3d
    fun cd(is3d: Boolean): String = if (is3d) CD_TO_2D else CD_TO_3D
    /** Browse tilt: Nav3d pitch for the current zoom, bearing kept as it is; 2D is flat and north-up. */
    fun pitch(is3d: Boolean, zoom: Double): Double = if (is3d) Tilt137.pitch(zoom) else 0.0   // vc137: Dev tilt sliders (debug only)
    fun bearing(is3d: Boolean, mapBearing: Double, heading: Double?): Double = if (is3d) heading ?: mapBearing else 0.0
}
