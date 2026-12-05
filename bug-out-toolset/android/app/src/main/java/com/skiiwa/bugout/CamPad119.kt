package com.skiiwa.bugout

/**
 * vc119 (Chris 7:44/7:45 Razr: "tap on compass is still left of center", 2D double tap and 3D single tap): the map camera's
 * horizontal padding. Root cause: in nav the 2D paddingTo took its RIGHT pad from the right-stack keep-out (chipsLeft, 0.6.95 Q8b),
 * and the 3D follow / restore copied whatever right pad the camera already had (m.cameraPosition.padding[2], stale from 2D), while
 * the left pad stayed 0. MapLibre centres the target in the padded box, so YOU sat left of centre on every recenter and in the follow.
 * Now: the right pad is always 0 and the left pad is only a landscape side panel (Land.mapPadStart, 0 in portrait), so in portrait
 * the horizontal padding is symmetric (0 / 0) and YOU is horizontally centred; vertical placement (top / bottom pads, lower third in 3D) is unchanged.
 */
object CamPad119 {
    const val END_PX = 0.0
    /** [left, right] in px. Never the rose, the right stack, chips or a stale camera padding. */
    fun horizontal(padStartDp: Float, density: Double): DoubleArray = doubleArrayOf(padStartDp * density, END_PX)
    /** Focal x (px) of a camera target in a [widthPx] map with the given [left, right] pads (MapLibre: middle of the padded box). */
    fun focalX(widthPx: Double, pad: DoubleArray): Double = (pad[0] + (widthPx - pad[1])) / 2.0
}
