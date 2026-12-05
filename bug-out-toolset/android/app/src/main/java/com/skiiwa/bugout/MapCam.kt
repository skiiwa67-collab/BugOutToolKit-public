package com.skiiwa.bugout

/** 0.6.79 (Skippy + Sentinel, daily-driving blocker): the map camera belongs to the user.
 *  It is kept in an activity ViewModel + SavedStateHandle (tab switches, sheets, rotation, process death) and in prefs (relaunch).
 *  Automatic centering happens only on first launch with a GPS fix; the rose recenter tap and nav follow still move it on request.
 *  The camera never falls back to Home. */
data class CamState(val lat: Double, val lng: Double, val zoom: Double, val bearing: Double = 0.0, val tilt: Double = 0.0, val panned: Boolean = false)

object CamPolicy {
    const val PREF = "map_cam"; const val FIRST_FIX_ZOOM = 11.0
    /** Nothing saved and no fix: the contiguous-US center, zoomed out. Neutral: never Home, never a personal city. */
    val NEUTRAL = CamState(39.83, -98.58, 3.5)
    /** 0.6.80 (Skippy P2-3): 3 decimals (~100 m) is enough to reopen the view without storing an exact spot. */
    fun encode(c: CamState): String = String.format(java.util.Locale.US, "%.3f,%.3f,%.3f,%.1f,%.1f,%d", c.lat, c.lng, c.zoom, c.bearing, c.tilt, if (c.panned) 1 else 0)
    fun decode(s: String?): CamState? { val p = s?.split(",") ?: return null; if (p.size < 5) return null
        val d = p.take(5).map { it.toDoubleOrNull() ?: return null }
        if (d[0] !in -90.0..90.0 || d[1] !in -180.0..180.0 || d[2] !in 0.0..24.0) return null
        return CamState(d[0], d[1], d[2], d[3], d[4], p.getOrNull(5) == "1") }
    /** Where the map opens: this session's camera, else the saved one, else neutral. Home is not an input. */
    fun start(session: CamState?, saved: CamState?): CamState = session ?: saved ?: NEUTRAL
    /** The only automatic center: no camera yet (first launch), a GPS fix, and not in 3D nav follow (which owns the camera). */
    fun autoCenter(hasCamera: Boolean, me: LatLon?, follow3d: Boolean): Boolean = me != null && !hasCamera && !follow3d
    /** After a move settles: a user gesture marks the spot as picked; our own moves keep the previous mark; auto-center clears it. */
    fun panned(prev: Boolean, gesture: Boolean, auto: Boolean): Boolean = if (auto) false else gesture || prev
    /** vc115 C: a gesture only counts as a pan when the centre moved more than [PAN_DP] (a pinch zoom in place is not a pan). */
    const val PAN_DP = 40f
    fun moved(dxPx: Float, dyPx: Float, density: Float) = Math.hypot(dxPx.toDouble(), dyPx.toDouble()) > PAN_DP * density
    /** vc115 C: the 3D follow holds (free pan) while the user has panned away; the rose recenter (panned = false) resumes it. */
    fun followHeld(c: CamState?) = c?.panned == true
    /** Family "their spot = map center": only a spot the user actually panned to, else null (the UI asks them to pick one). */
    fun pickedSpot(c: CamState?): LatLon? = c?.takeIf { it.panned }?.let { LatLon(it.lat, it.lng) }
    fun load(c: android.content.Context): CamState? = decode(c.getSharedPreferences("general", 0).getString(PREF, null))
    fun save(c: android.content.Context, s: CamState) = c.getSharedPreferences("general", 0).edit().putString(PREF, encode(s)).apply()
}

/** Activity-scoped: survives the map leaving composition (tab switch, sheets) and, through SavedStateHandle, process death. */
class MapCamVm(private val h: androidx.lifecycle.SavedStateHandle) : androidx.lifecycle.ViewModel() {
    var cam: CamState? get() = CamPolicy.decode(h.get<String>("cam")); set(v) { h["cam"] = v?.let(CamPolicy::encode) }
    companion object {
        fun of(ctx: android.content.Context): MapCamVm? { var c: android.content.Context? = ctx
            while (c is android.content.ContextWrapper && c !is androidx.activity.ComponentActivity) c = c.baseContext
            return (c as? androidx.activity.ComponentActivity)?.let { androidx.lifecycle.ViewModelProvider(it)[MapCamVm::class.java] } }
    }
}

/** 0.6.80 (Sentinel): Locate uses the GPS fix only; with no fix the camera stays put (never Home, never the route start). */
object LocatePolicy { const val NO_FIX = "No GPS fix yet"; fun target(fix: LatLon?): LatLon? = fix }
