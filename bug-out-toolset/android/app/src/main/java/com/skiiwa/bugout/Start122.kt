package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * vc122 #1 (Chris 9:49 CT, vc121 on device): in browse with no route the YOU dot sat left of centre after a rose recenter, 2D and 3D.
 * Root cause: MapPad.fit (64 dp left / 150 dp right) rides in the camera position (MapLibre 11 getCameraForLatLngBounds keeps the
 * padding), and the browse moves kept whatever padding the camera had: the rose FOCUS (newLatLngZoom) and the browse 3D/2D ease
 * (CameraPosition.Builder(current)). Nav re-pads on every key change (and the 3D follow sets its own), browse never did, so after any fit
 * (a destination or Alt Routes preview, vc120 A3; then cancel back to browse) the stale right pad stayed and YOU sat ~43 dp left.
 * Fix (restores the vc119 browse result): those moves carry the vc119 symmetric horizontal pad (CamPad119) explicitly.
 */
object Cam122 {
    /** [left, top, right, bottom] px for a recenter / browse ease: CamPad119 horizontal (symmetric in portrait), the caller's top / bottom. */
    fun pad(padStartDp: Float, padTopDp: Float, padBottomDp: Float, density: Double): DoubleArray =
        CamPad119.horizontal(padStartDp, density).let { h -> doubleArrayOf(h[0], padTopDp * density, h[1], padBottomDp * density) }
}

/**
 * vc122 #2 (Chris 9:49 CT): picking a destination (GPS start) begins guidance at once (route active, ETA card), the camera fits the
 * whole route clear of the top card, the sheet and the right rail, and the follow is held on that overview. One rose tap (the
 * existing single-tap recenter, unchanged, in the caller) clears the hold: it zooms to YOU and starts the follow. RoseTap untouched.
 */
object Start122 {
    /** A GPS start goes straight to guidance; a start from another place keeps the preview (you are not there yet). */
    fun guidanceAtOnce(fromGps: Boolean) = !Places123.takeMidNav() && fromGps   // vc123 P-2: a place picked during guidance keeps the preview
    /** True from trip start until the rose recenters: no 3D follow, the overview stays. */
    var overview by mutableStateOf(false)
    /** Bumped at trip start; the map fits the route once per bump when the route path is there. */
    var fitTick by mutableIntStateOf(0)
    fun tripStarted() { overview = true; fitTick++; Follow126.unlock() }   // vc126c: the trip overview wins over a tap-lock
    fun tripEnded() { overview = false; Follow126.unlock() }   // vc126c: arrival clear-and-zoom-out is never fought by the lock
    /** The rose single tap (caller side): leave the overview, follow resumes. */
    fun recenter() { overview = false; Follow126.lock() }   // vc126c: the rose tap also locks the follow (route or no route)
    /** The 3D follow is held while the overview is up (alongside the vc115 C pan hold). */
    fun holdsOverview() = overview
    const val MIN_TOP_DP = 160f; const val MIN_BOTTOM_DP = 290f
    /** Fit pads (dp): at least the old fit's 160 / 290, more when the nav top card or the sheet are taller; sides = MapPad (left 64, right rail 150). */
    fun fitTopDp(navPadTopDp: Float) = maxOf(navPadTopDp, MIN_TOP_DP)
    fun fitBottomDp(navPadBottomDp: Float) = maxOf(navPadBottomDp, MIN_BOTTOM_DP)
}
