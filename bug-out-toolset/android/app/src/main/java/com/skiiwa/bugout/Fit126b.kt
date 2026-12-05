package com.skiiwa.bugout

/**
 * vc126b (g) Razr shots 01M6GKVV / 01M6GKXFG: route start zoomed out to a continent. The trip-start overview fitted every path
 * point, so a (0,0) / NaN placeholder or a far stale point blew the bounds up. Fit only valid route points within [MAX_SPAN_KM]
 * of the route start (the user fix when known), plus that fix.
 */
object Fit126b {
    const val MAX_SPAN_KM = 400.0
    fun valid(p: LatLon) = !p.lat.isNaN() && !p.lng.isNaN() && p.lat in -90.0..90.0 && p.lng in -180.0..180.0 &&
        !(Math.abs(p.lat) < 1e-6 && Math.abs(p.lng) < 1e-6)
    fun pts(path: List<LatLon>, me: LatLon?): List<LatLon> { val ok = path.filter(::valid); val anchor = ok.firstOrNull() ?: return path
        val keep = (listOfNotNull(me?.takeIf(::valid)) + ok).filter { haversineKm(anchor, it) <= MAX_SPAN_KM }
        return keep.takeIf { it.size >= 2 } ?: path }
}
