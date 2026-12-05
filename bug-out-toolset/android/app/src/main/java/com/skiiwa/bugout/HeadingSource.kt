package com.skiiwa.bugout

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * 0.6.70 heading source ladder r2 (HEADING-SOURCE-SPEC r2, md5 2bb17063; supersedes r1): the heading NEVER freezes.
 *  1. GPS course over ground: a fix, speed ≥ 3 mph and bearingAccuracy ≤ 20°.
 *  2. LIVE phone heading (rotation vector, else magnetometer + accelerometer), TRUE north via GeomagneticField (0 until a fix), ~0.3 s low-pass.
 *  3. Last GPS COG only as a ≤ 2 s bridge while the sensor spins up; never a held reading.
 * 0.6.90 #1 (Chris drive test, map snapped north when stopped): once a trip has a valid COG, stopping HOLDS that COG (HELD_COG, no time limit)
 *  instead of handing over to the phone sensor (an upright car-mounted phone reads an unremapped azimuth near gimbal lock) or to nothing.
 *  The live sensor is only used before the first COG; COG takes over again the moment speed and accuracy qualify.
 *  4. Placeholder "--- ---°" only with no sensor or an UNRELIABLE one.
 * Source changes snap (no swing animation); a qualifying COG fix takes over again at once.
 * Debug builds: Settings > Developer "Force sample heading" pins W 273° over the whole ladder (also the only way a heading shows in screenshot mode).
 */
object HeadingLadder {
    const val MIN_MPS = 3.0 / 2.236936          // 3 mph
    const val MAX_BEARING_ACC = 20.0
    const val BRIDGE_MS = 2_000L
    const val FORCED_DEG = 273.0
    const val LP_TAU_MS = 300.0

    enum class Src { FORCED, COG, HELD_COG, SENSOR, NONE }
    data class Pick(val deg: Double?, val src: Src)

    /** Debug toggle (Settings > Developer). Always false in release builds. */
    @Volatile var force = false
        set(v) { field = v && BuildConfig.DEBUG }
    const val PREF = "dev_force_heading"

    fun norm(d: Double) = ((d % 360) + 360) % 360

    /** bearingAccuracy unknown (no hasBearingAccuracy) is not a reason to drop an otherwise moving COG. */
    fun cogOk(bearing: Double?, hasBearing: Boolean, bearingAccDeg: Double?, mps: Double?) =
        bearing != null && hasBearing && mps != null && mps >= MIN_MPS && (bearingAccDeg == null || bearingAccDeg <= MAX_BEARING_ACC)

    class Ladder {
        private var cog: Double? = null; private var cogAt = 0L; private var moving = false
        fun gps(bearing: Double?, hasBearing: Boolean, bearingAccDeg: Double?, mps: Double?, nowMs: Long) {
            moving = cogOk(bearing, hasBearing, bearingAccDeg, mps)
            if (moving) { cog = norm(bearing!!); cogAt = nowMs } }
        fun pick(nowMs: Long, sensorTrue: Double?, forced: Boolean = force): Pick = when {
            forced -> Pick(FORCED_DEG, Src.FORCED)
            moving && cog != null -> Pick(cog, Src.COG)
            cog != null -> Pick(cog, Src.HELD_COG)   // 0.6.90 #1: stopped = hold the last valid heading (never sensor swing, never north)
            sensorTrue != null -> Pick(norm(sensorTrue), Src.SENSOR)
            else -> Pick(null, Src.NONE) }
    }

    /** Shortest-arc first-order low-pass, time constant [LP_TAU_MS]. */
    fun lowPass(prev: Double?, sample: Double, dtMs: Double): Double {
        if (prev == null) return norm(sample)
        val a = 1 - Math.exp(-dtMs.coerceAtLeast(0.0) / LP_TAU_MS)
        var d = norm(sample) - prev; if (d > 180) d -= 360; if (d < -180) d += 360
        return norm(prev + d * a) }

    fun toTrue(magneticDeg: Double, declinationDeg: Double) = norm(magneticDeg + declinationDeg)
}

/** Android side of ladder step 3. Registered only while navigation is up; the value never leaves the phone. */
class HeadingSensor(ctx: android.content.Context) : SensorEventListener {
    private val sm = ctx.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
    private val rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val r = FloatArray(9); private val o = FloatArray(3); private var g: FloatArray? = null; private var m: FloatArray? = null
    private var unreliable = false; private var lastNs = 0L; private var smooth: Double? = null; private var lastOkMs = 0L
    @Volatile private var declination = 0.0
    /** TRUE-north heading, or null when no recent reliable sample. */
    val deg: Double? get() = smooth?.takeIf { !unreliable && System.currentTimeMillis() - lastOkMs < 3000 }

    fun start() { if (rot != null) sm.registerListener(this, rot, SensorManager.SENSOR_DELAY_UI)
        else { mag?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }; acc?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) } } }
    fun stop() = sm.unregisterListener(this)
    fun setFix(lat: Double, lon: Double, altM: Double, timeMs: Long) {
        declination = GeomagneticField(lat.toFloat(), lon.toFloat(), altM.toFloat(), timeMs).declination.toDouble() }

    override fun onAccuracyChanged(s: Sensor?, a: Int) { if (s == rot || s == mag) unreliable = a == SensorManager.SENSOR_STATUS_UNRELIABLE }
    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> { unreliable = e.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE; SensorManager.getRotationMatrixFromVector(r, e.values) }
            Sensor.TYPE_ACCELEROMETER -> { g = e.values.clone(); return }
            Sensor.TYPE_MAGNETIC_FIELD -> { unreliable = e.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE; m = e.values.clone()
                val gg = g ?: return; if (!SensorManager.getRotationMatrix(r, null, gg, m)) return }
            else -> return }
        if (unreliable) return
        SensorManager.getOrientation(r, o)
        val t = HeadingLadder.toTrue(Math.toDegrees(o[0].toDouble()), declination)
        val dt = if (lastNs == 0L) 0.0 else (e.timestamp - lastNs) / 1e6; lastNs = e.timestamp
        smooth = HeadingLadder.lowPass(smooth, t, dt); lastOkMs = System.currentTimeMillis() }
}

/** 0.6.71 Da Vinci "NO GPS FIX": 2D pill 4dp under the dial ring (9sp caps, ink2 on the card colour at 85%, 1dp ink2 outline; Night Ops #B5762A),
 *  moved under the limit sign if it would hit Places, the chips or the map-button rail. 3D: r2 spec label (upright, 10sp, 2dp map-bg halo at 85%).
 *  Shown after 2 s without a GPS course, hidden the moment GPS course takes over; never in screenshot mode. */
object NoFixPill {
    const val TEXT = "NO GPS FIX"; const val SHOW_AFTER_MS = 2_000L; const val GAP_DP = 4; const val SP_2D = 9; const val SP_3D = 10
    const val BG_ALPHA = 0.85f; const val OUTLINE_DP = 1; const val HALO_DP = 2f; const val FADE_MS = 150; const val NIGHT_OPS_INK = "#B5762A"
    fun ink(themeKey: String?, ink2: String) = if (themeKey == "night-ops") NIGHT_OPS_INK else ink2
    class Gate { private var since: Long? = null
        /** COG (and the debug forced sample) = a GPS course: hidden at once. Anything else counts toward the 2 s. */
        fun update(src: HeadingLadder.Src, nowMs: Long, shot: Boolean): Boolean {
            if (src == HeadingLadder.Src.COG || src == HeadingLadder.Src.FORCED) { since = null; return false }
            val s = since ?: nowMs.also { since = it }; return !shot && nowMs - s >= SHOW_AFTER_MS } }
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float) { fun hits(o: Box) = l < o.r && o.l < r && t < o.b && o.t < b }
    enum class Spot { UNDER_RING, UNDER_SIGN }
    fun spot(pill: Box?, avoid: List<Box>): Spot = if (pill != null && avoid.any { pill.hits(it) }) Spot.UNDER_SIGN else Spot.UNDER_RING
}
