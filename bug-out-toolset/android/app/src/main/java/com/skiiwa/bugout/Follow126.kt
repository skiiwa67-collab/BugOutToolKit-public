package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * vc126c tap-to-lock follow (bugout-review/2026-10-31-arrived-banner-and-follow-lock #2): with no route the map stopped following.
 * One rose tap locks the 2D view to the YOU position and heading, route or no route; a user pan/pinch unlocks; the next rose tap re-locks.
 * The rose, speed and heading feed are untouched: GpsHub is read only, RoseTap.kt is not edited (the lock rides the existing tap action).
 */
object Follow126 {
    var locked by mutableStateOf(false); private set
    const val EASE_MS = 600
    fun lock() { locked = true; Places.mapCam = Places.mapCam?.copy(panned = false) }
    fun unlock() { locked = false }
    /** vc126c item 8a: free drive with no route never followed until a rose tap. Lock once, on the first fix, unless the user already panned. */
    private var autoDone = false
    fun auto(me: LatLon?, panned: Boolean): Boolean { if (autoDone || me == null) return false; autoDone = true; if (panned) return false; lock(); return true }
    /** Camera bearing for the lock: the GPS heading when known, else keep the current bearing. */
    fun bearing(heading: Double?, cur: Double): Double = heading?.let { ((it % 360) + 360) % 360 } ?: cur
    /** The 2D lock drives the camera only when there is no 3D follow (that one already follows) and a fix exists. */
    fun drives(locked: Boolean, has3d: Boolean, me: LatLon?) = locked && !has3d && me != null
}
