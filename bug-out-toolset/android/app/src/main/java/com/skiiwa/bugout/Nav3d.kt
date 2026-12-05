package com.skiiwa.bugout

/**
 * 0.6.64: 3D driving view (Da Vinci nav-3d-v1 SPEC.md md5 1c8504c4; functional-locked.json `nav3d` block, file md5 3db5bf25).
 * Pure parts only (tested in V0664Test): pitch by zoom, auto zoom by speed, auto 3D with hysteresis + manual pin until the trip
 * ends, heading-up bearing smoothing, the YOU-at-67% top padding, and the sky/fog colours. No buildings and no route fx yet.
 */
object Nav3d {
    const val SPEC_MD5 = "1c8504c4737f01765d0a91ec02727894"; const val LOCKED_MD5 = "eb357b7f575ef1b7c576a6efab630e79"   // 0.6.68: route_bugout_* set to the route-styles-v2.1 locked G/Y/R (Da Vinci original 3db5bf25)
    val PITCH = sortedMapOf(14 to 45.0, 15 to 50.0, 16 to 55.0, 17 to 60.0); const val PITCH_MIN = 45.0; const val PITCH_MAX = 60.0
    const val ON_MPH = 15.0; const val ON_S = 5; const val ON_S_TRUCK = 15
    const val TRANSITION_MS = 600; const val FOLLOW_MS = 900
    const val YOU_FRAC = 0.67; const val HORIZON_FRAC = 0.30; const val FOG_FRAC = 0.15
    const val TOGGLE_DP = 56; const val TOGGLE_HIT_DP = 64; const val TOGGLE_SP = 14
    const val MIN_BEARING_MPH = 5.0; const val DEADBAND = 3.0; const val TAU_S = 0.6; const val MAX_RATE = 90.0

    /** Pitch for a zoom: linear between the stops, clamped to 45–60°. */
    fun pitch(zoom: Double): Double { val z = zoom.coerceIn(14.0, 17.0); val lo = Math.floor(z).toInt().coerceAtMost(16)
        val a = PITCH.getValue(lo); val b = PITCH.getValue(lo + 1); return (a + (b - a) * (z - lo)).coerceIn(PITCH_MIN, PITCH_MAX) }
    /** < 35 mph → z17; 35–55 → z16; 55–65 → z15; > 65 → z14.5 (0.6.66 Power Pod: more look-ahead at highway speed). */
    fun zoomFor(mph: Double?): Double = when { mph == null || mph < 35 -> 17.0; mph <= 55 -> 16.0; mph <= 65 -> 15.0; else -> 14.5 }

    /** Auto 3D: on at ≥ 15 mph for 5 s (not on foot). 0.6.65 stop-hold (Chris 12:57): once on it is NEVER turned off by speed —
     *  stopped, slow or on foot it holds 3D (and the last valid course, see [Bearing]); only the toggle changes the mode.
     *  A manual tap pins the view until [endTrip] (End, arrival, route cancelled); auto resumes next trip. Ticks are once per second. */
    class Auto { var on = false; private set; var manual: Boolean? = null; private set
        private var fastS = 0
        /** 0.6.66 (Yard A5): Semi waits [ON_S_TRUCK] s at speed before auto 3D, so yard/dock creep never flips it on. */
        fun tick(mph: Double?, foot: Boolean, truck: Boolean = false): Boolean {
            if (mph == null) return shown   // 0.6.66 (Skippy #4): unknown speed (bad fix) holds the state; it is never counted as 0 mph
            fastS = if (!foot && mph >= ON_MPH) fastS + 1 else 0
            if (!on && fastS >= (if (truck) ON_S_TRUCK else ON_S)) on = true   // 0.6.65: no speed-based off (was: < 8 mph 10 s / foot → flat north-up)
            return shown }
        val shown get() = manual ?: on
        fun toggle() { manual = !shown }
        fun endTrip() { manual = null; on = false; fastS = 0 } }

    /** Heading-up bearing: held below 5 mph, 3° deadband, low-pass τ 0.6 s, at most 90°/s. Returns the bearing to draw. */
    class Bearing { var deg: Double? = null; private set
        fun update(rawDeg: Double?, mph: Double?, dtS: Double): Double? {
            if (rawDeg == null || mph == null || mph < MIN_BEARING_MPH) return deg
            val cur = deg ?: return rawDeg.also { deg = norm(it) }
            val diff = delta(cur, rawDeg); if (Math.abs(diff) < DEADBAND) return cur
            val a = 1 - Math.exp(-dtS / TAU_S); val step = (diff * a).coerceIn(-MAX_RATE * dtS, MAX_RATE * dtS)
            return norm(cur + step).also { deg = it } }
        fun reset() { deg = null } }
    fun norm(d: Double) = ((d % 360) + 360) % 360
    /** 0.6.90 #1: last valid camera heading; survives trips and stops (fed from the heading ladder, never cleared). */
    class Hold { var deg: Double? = null; private set
        fun feed(b: Double?): Double? { if (b != null) deg = norm(b); return deg } }
    /** 0.6.90 #1: 3D camera / rose bearing. Live, else the held heading, else wherever the map already points; 0.0 only with no map yet. */
    fun camBearing(live: Double?, held: Double?, map: Double?): Double = live ?: held ?: map ?: 0.0

    // 0.6.71 (Chris must-fix): a user zoom in 3D (pinch, minus key, −/+ buttons) is kept; the follow no longer snaps it back.
    // Only a tap on the 3D control (or leaving 3D / the trip ending) returns to the auto follow zoom ([zoomFor]).
    fun zoom3d(userZoom: Double?, auto: Double): Double = userZoom ?: auto
    /** 3D control tap: true = it restores the normal 3D follow (stays 3D); false = the usual 3D on/off toggle. */
    fun tapRestores(view3d: Boolean, userZoom: Double?): Boolean = view3d && userZoom != null
    /** Camera idle: user-driven zoom when the move was not our own developer ease and the zoom left the commanded one. */
    fun userZoomed(ownEase: Boolean, idleZoom: Double, cmdZoom: Double?): Boolean = !ownEase && cmdZoom != null && Math.abs(idleZoom - cmdZoom) > ZOOM_EPS
    const val ZOOM_EPS = 0.05

    // 0.6.71: 3D heading-up camera bearing from the heading ladder (COG → live compass, true north → 2 s COG bridge), ~0.5 s low-pass, 2° deadband.
    const val HCAM_TAU_S = 0.5; const val HCAM_DEADBAND = 2.0; const val HCAM_STEP = 0.5
    class HeadingCam { var deg: Double? = null; private set
        /** [raw] null (ladder NONE) holds the last bearing. */
        fun update(raw: Double?, dtS: Double): Double? { if (raw == null) return deg
            val cur = deg ?: return norm(raw).also { deg = it }
            val diff = delta(cur, raw); if (Math.abs(diff) < HCAM_DEADBAND) return cur
            val a = 1 - Math.exp(-dtS.coerceAtLeast(0.0) / HCAM_TAU_S); return norm(cur + diff * a).also { deg = it } }
        fun reset() { deg = null } }
    /** Re-issue the camera only for a visible change (≥ 0.5°), so a resting compass never re-eases the camera. */
    fun bearingChanged(shown: Double?, next: Double?): Boolean = next != null && (shown == null || Math.abs(delta(shown, next)) >= HCAM_STEP)
    /** 0.6.66 (Skippy #12): real seconds since the last bearing update (1 s for the first one), clamped to 0.1–5 s. */
    fun dtS(lastMs: Long, nowMs: Long): Double = if (lastMs <= 0) 1.0 else ((nowMs - lastMs) / 1000.0).coerceIn(0.1, 5.0)
    /** Signed shortest turn from [a] to [b], in -180..180. */
    fun delta(a: Double, b: Double): Double { val d = norm(b - a); return if (d > 180) d - 360 else d }
    /** Course over ground from two fixes (null when they are under ~3 m apart). */
    fun course(a: LatLon?, b: LatLon?): Double? { if (a == null || b == null) return null
        val k = Math.cos(Math.toRadians((a.lat + b.lat) / 2)); val dx = (b.lng - a.lng) * k; val dy = b.lat - a.lat
        if (Math.hypot(dx, dy) * 111_000 < 3) return null; return norm(Math.toDegrees(Math.atan2(dx, dy))) }
    /** Extra top padding (dp) that puts YOU at 67% of the map viewport: centre = top + H/2 + x/2 = top + 0.67 H → x = 0.34 H. */
    fun youExtraTopDp(viewportDp: Float): Float = ((2 * YOU_FRAC - 1) * viewportDp).toFloat().coerceAtLeast(0f)

    /** SPEC §6 sky/fog. Themes without a `nav3d_style` derive it from bg (dark maps: sky top = bg darkened 25%; fog = bg). */
    data class Sky(val top: String, val bottom: String, val fog: String, val sfumato: Boolean = false)
    private val SKY = mapOf("light" to Sky("#D3D8DE", "#E2DFDA", "#E2DFDA"), "dark" to Sky("#07090C", "#12161A", "#12161A"),
        "da-vinci" to Sky("#D9C7A0", "#F2E8D2", "#EDE0C4", true), "field-map" to Sky("#B4AC80", "#D6D0AC", "#C9C29A"),
        "night-ops" to Sky("#000000", "#050302", "#000000"))
    fun sky(themeId: String?, bg: String): Sky = SKY[themeId] ?: derived(bg)
    /** 0.6.66 (Skippy #13): "#RGB", "#RRGGBB" and "#AARRGGBB" all parse; anything else falls back to the Dark bg (no crash). */
    fun rgb6(bg: String): String { val h = bg.trim().removePrefix("#")
        val s = when { h.length == 3 -> h.map { "$it$it" }.joinToString(""); h.length == 8 -> h.substring(2); else -> h }
        return if (s.length == 6 && s.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) "#" + s.uppercase() else "#12161A" }
    fun derived(bg0: String): Sky { val bg = rgb6(bg0); val h = bg.removePrefix("#"); val r = h.substring(0, 2).toInt(16); val g = h.substring(2, 4).toInt(16); val b = h.substring(4, 6).toInt(16)
        val dark = ThemeCheck.lum(bg) < 0.18
        fun hex(f: (Int) -> Int) = "#%02X%02X%02X".format(f(r).coerceIn(0, 255), f(g).coerceIn(0, 255), f(b).coerceIn(0, 255))
        val top = if (dark) hex { (it * 0.75).toInt() } else "#%02X%02X%02X".format((r + (255 - r) * 0.06 - 4).toInt().coerceIn(0, 255), (g + (255 - g) * 0.06).toInt().coerceIn(0, 255), (b + (255 - b) * 0.06 + 6).toInt().coerceIn(0, 255))
        return Sky(top, bg, bg) }
    /** Theme id → nav3d sky key (file names drop ".json"). */
    fun key(file: String?) = file?.removeSuffix(".json")
}
