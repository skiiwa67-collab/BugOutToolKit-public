package com.skiiwa.bugout

import kotlin.math.*

/**
 * 0.6.85 GPS fix (Chris GO 3:15 PM CT; Skippy root cause; Da Vinci r2/r3.1; Perseus dead-reckoning review).
 * Pure logic, unit tested: user GPS modes, speed-band poll intervals, motion (dot/arrow) hysteresis,
 * dead reckoning between fixes and the GPS age chip text. Android wiring lives in GpsHub.kt.
 */
enum class GpsMode(val label: String, val sentence: String) {
    FAST("Fast", "Most accurate. Updates every second, uses more battery."),
    MEDIUM("Medium", "Recommended. Accurate for driving and walking, normal battery."),
    SAVER("Battery Saver", "Saves battery. Updates a little less often, but never stops while you move.");
    companion object {
        /** r2 #1: Medium is the default for everyone, truckers included. Never auto-switched (only the user picks). */
        val DEFAULT = MEDIUM
        const val PREF = "gpsMode"
        fun parse(s: String?) = entries.firstOrNull { it.name == s } ?: DEFAULT
    }
}

/** r2 #3 speed bands (Stopped, <5 mph, 5-30, 30-55, >55). Polling is INVERSE to speed: slower = faster polling, incl. stopped. */
enum class GpsBand(val label: String) { STOPPED("stopped"), CRAWL("lt5"), CITY("5-30"), ROAD("30-55"), HIGHWAY("gt55");
    companion object {
        const val MPS_PER_MPH = 0.44704
        fun of(speedMps: Double?): GpsBand { val mph = (speedMps ?: 0.0) / MPS_PER_MPH
            return when { mph < 1.0 -> STOPPED; mph < 5 -> CRAWL; mph < 30 -> CITY; mph < 55 -> ROAD; else -> HIGHWAY } }
    }
}

object GpsPolicy {
    /*
     * 0.6.87 P0 GPS (Saxon decisions 2026-10-24 Call 1, a-e). Replaces the 0.6.85 band table
     * (Medium 1000/1000/1000/1500/2000, Saver 3000/2000/3000/4000/5000, low-power stopped 5000, Saver nav 2000).
     *  - Below SLOW_MPS (incl. stopped / unknown speed): 1000 ms in EVERY mode; the interval never grows as speed drops.
     *  - Fast and Medium: 1000 ms while moving. Nav: 1000 ms in every mode.
     *  - Saver: 3000 ms only on a straight at >= SAVER_COAST_MPS; turning (TurnDetector or the 0.6.85 yaw trigger) = 1000 ms.
     *  - lowPower (battery) never slows GPS any more. No other coasting.
     *  - Every request is high accuracy (GpsHub), so the turn boost is 1 s at high accuracy.
     */
    const val FASTEST_MS = 1000L
    const val SLOW_MPS = 2.0
    /** Saver coasts only from 5 mph up: 0.6.85 Saver polled 2 s below 5 mph, so a 3 s coast there would be slower than 0.6.85. */
    const val SAVER_COAST_MPS = 5 * GpsBand.MPS_PER_MPH
    const val SAVER_STRAIGHT_MS = 3000L
    /** Hard cap while moving in ANY mode (never 5 min; never > 3 s). */
    const val MOVING_CAP_MS = SAVER_STRAIGHT_MS
    /** Stopped = fastest (Chris: "the slower you go, the faster it polls, including when sitting still"). */
    const val STOPPED_CAP_MS = FASTEST_MS
    /** 0.6.85 single-step yaw trigger, kept so turns never sample slower than 0.6.85. */
    const val TURN_DEG_S = 10.0
    const val NAV_MS = 1000L
    /** Backstop: a one-shot high-accuracy fix if the stream delivered nothing for this long. */
    const val BACKSTOP_MS = 60_000L
    /** Perseus: force a fresh fix when the dead-reckoned drift could exceed this. */
    const val DRIFT_FORCE_M = 10.0

    fun intervalMs(mode: GpsMode, speedMps: Double?, yawDegS: Double? = null, nav: Boolean = false,
                   @Suppress("UNUSED_PARAMETER") lowPower: Boolean = false, turning: Boolean = false): Long {
        val v = speedMps ?: 0.0
        if (v < SLOW_MPS || nav || mode != GpsMode.SAVER) return FASTEST_MS
        if (turning || (yawDegS != null && abs(yawDegS) >= TURN_DEG_S) || v < SAVER_COAST_MPS) return FASTEST_MS
        // drift guard: at speed v the prediction drifts ~ v * dt * 5% (heading error); keep it under DRIFT_FORCE_M
        return min(SAVER_STRAIGHT_MS, max(FASTEST_MS, (DRIFT_FORCE_M / (v * 0.05) * 1000).toLong()))
    }
}

/**
 * 0.6.87 turn-boost trigger: net heading change >= DEG over the last WINDOW_MS, only above 2 m/s
 * (below that GPS bearing is noise and polling is already 1 s). 15 deg / 3 s is Ada's pick for Skippy to review.
 * One anchor fix older than the window is kept so Saver's 3 s gaps still compare two fixes.
 */
class TurnDetector {
    private val pts = ArrayList<Pair<Long, Double>>()
    var turning = false; private set
    fun add(tMs: Long, bearingDeg: Double?, speedMps: Double?): Boolean {
        if (bearingDeg == null || (speedMps ?: 0.0) < GpsPolicy.SLOW_MPS) { reset(); return false }
        if (pts.isNotEmpty() && tMs <= pts.last().first) return turning
        pts.add(tMs to bearingDeg)
        while (pts.size > 2 && pts[1].first <= tMs - WINDOW_MS) pts.removeAt(0)
        if (pts.size >= 2 && pts[0].first < tMs - 2 * WINDOW_MS) pts.removeAt(0)
        var net = 0.0; for (i in 1 until pts.size) net += DeadReckoner.angleDiff(pts[i].second, pts[i - 1].second)
        turning = abs(net) >= DEG; return turning
    }
    fun reset() { pts.clear(); turning = false }
    companion object { const val DEG = 15.0; const val WINDOW_MS = 3_000L }
}

/** r2 #5: arrow when moving (>= 3.1 mph held 3 s), back to the dot below 2.0 mph for 5 s. Reversing counts as not moving. */
class MotionGate {
    var moving = false; private set
    private var aboveSince: Long? = null; private var belowSince: Long? = null
    fun update(speedMps: Double?, tMs: Long, reversing: Boolean = false): Boolean {
        val mph = (speedMps ?: 0.0) / GpsBand.MPS_PER_MPH
        if (reversing) { moving = false; aboveSince = null; belowSince = null; return moving }
        if (!moving) { belowSince = null
            if (mph >= ON_MPH) { val s = aboveSince ?: tMs.also { aboveSince = it }; if (tMs - s >= ON_HOLD_MS) { moving = true; aboveSince = null } } else aboveSince = null }
        else { aboveSince = null
            if (mph < OFF_MPH) { val s = belowSince ?: tMs.also { belowSince = it }; if (tMs - s >= OFF_HOLD_MS) { moving = false; belowSince = null } } else belowSince = null }
        return moving
    }
    companion object { const val ON_MPH = 3.1; const val OFF_MPH = 2.0; const val ON_HOLD_MS = 3_000L; const val OFF_HOLD_MS = 5_000L }
}

/**
 * Dead reckoning between fixes (CTRV, CV when the yaw rate is ~0), local flat-earth meters. Display only:
 * the predicted point never feeds back into the filter. Pure prediction is capped at MAX_PREDICT_MS (Perseus ~3 s),
 * then the dot freezes. No prediction below MIN_MPS (GPS bearing is noise there) or without a bearing.
 */
class DeadReckoner {
    data class Fix(val lat: Double, val lon: Double, val tMs: Long, val speedMps: Double?, val bearingDeg: Double?, val accM: Double? = null)
    var last: Fix? = null; private set
    /** Yaw rate (deg/s) from the last two bearings. */
    var yawDegS: Double = 0.0; private set
    fun add(f: Fix) {
        val p = last
        if (p != null && f.tMs <= p.tMs) return
        if (p != null && p.bearingDeg != null && f.bearingDeg != null && (f.speedMps ?: 0.0) >= MIN_MPS) {
            val dt = (f.tMs - p.tMs) / 1000.0
            yawDegS = if (dt in 0.2..5.0) angleDiff(f.bearingDeg, p.bearingDeg) / dt else 0.0
        } else yawDegS = 0.0
        last = f
    }
    fun reset() { last = null; yawDegS = 0.0 }
    /** Predicted (lat, lon) at tMs, or the last fix when no prediction applies; null with no fix. */
    fun predict(tMs: Long): Pair<Double, Double>? {
        val f = last ?: return null
        val v = f.speedMps; val b = f.bearingDeg
        if (v == null || b == null || v < MIN_MPS) return f.lat to f.lon
        val dt = ((tMs - f.tMs).coerceIn(0L, MAX_PREDICT_MS)) / 1000.0
        if (dt <= 0.0) return f.lat to f.lon
        val th = Math.toRadians(b); val w = Math.toRadians(yawDegS)
        val (east, north) = if (abs(w) < 1e-3) (v * dt * sin(th)) to (v * dt * cos(th))
            else ((v / w) * (cos(th) - cos(th + w * dt))) to ((v / w) * (sin(th + w * dt) - sin(th)))
        val dLat = north / R_EARTH_M; val dLon = east / (R_EARTH_M * cos(Math.toRadians(f.lat)))
        return (f.lat + Math.toDegrees(dLat)) to (f.lon + Math.toDegrees(dLon))
    }
    companion object {
        const val MIN_MPS = 2.0
        const val MAX_PREDICT_MS = 3_000L
        const val R_EARTH_M = 6_371_000.0
        /** Signed smallest difference a - b in degrees (-180..180]. */
        fun angleDiff(a: Double, b: Double): Double { var d = (a - b) % 360.0; if (d > 180) d -= 360.0; if (d <= -180) d += 360.0; return d }
        fun distM(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
            val dLat = Math.toRadians(bLat - aLat); val dLon = Math.toRadians(bLon - aLon)
            val x = sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2).pow(2)
            return 2 * R_EARTH_M * asin(sqrt(x)) }
    }
}

/**
 * 0.6.97 vc112 (B, Chris "lock on last GPS fix"; Saxon B1-B3): indoor drift hold. A new fix moves the DOT / camera / stale /
 * HOME distance only when it is trustworthy; otherwise the last accepted fix is held. Never gates the rose / cluster speed +
 * heading feed (GpsHub raw listeners) or the poll rate (GpsHub.fix stays the raw stream).
 */
object FixHold {
    const val GOOD_M = 25.0
    const val MAX_HOLD_MS = 10 * 60_000L
    /** True = accept [f] as the new shown fix over [held]. [gps] = the fix came from the GPS provider. */
    fun take(held: GpsFix?, f: GpsFix, gps: Boolean): Boolean {
        if (held == null) return true                                    // nothing held yet: anything beats no dot
        val acc = f.accM ?: return false                                 // B2: no accuracy = rejected
        val accHeld = held.accM ?: Double.POSITIVE_INFINITY              // vc113 S1: unknown held accuracy = worst, so any measured fix ratchets past it
        if (acc <= GOOD_M) return true                                   // a good fix always moves the dot
        if (DeadReckoner.distM(held.at.lat, held.at.lng, f.at.lat, f.at.lng) > acc + (held.accM ?: 0.0)) return true   // S1 guard: infinity never blocks relocation   // B1: real relocation (circles disjoint)
        if (f.timeMs - held.timeMs > MAX_HOLD_MS) return true            // B1: never hold longer than 10 min
        if (gps && f.speedMps != null && f.speedMps >= DeadReckoner.MIN_MPS) return true   // B3: moving needs hasSpeed AND GPS
        return acc < accHeld                                             // strictly tighter circle (ratchets down, no creep at equal accuracy)
    }
}

/** vc113 (Saxon R1): debug-only per-fix trace for the weak-signal check. Accuracy + provider + hold verdict; never coordinates. */
object FixTrace { const val TAG = "BugOutGpsFix"
    fun line(accM: Double?, provider: String?, taken: Boolean, oneShot: Boolean = false) =
        "fix acc=${accM?.let { "%.0fm".format(it) } ?: "none"} prov=${provider ?: "?"} ${if (taken) "accepted" else "held"}${if (oneShot) " oneshot" else ""}" }

/** Da Vinci #1 / #6 / r3: the GPS age chip (bottom-start). Gray 2-9 s, amber >= 10 s with a warning sign; never red, silent. */
object GpsAgeChip {
    enum class Tone { GRAY, AMBER }
    data class Chip(val text: String, val tone: Tone)
    const val HIDE_MS = 2_000L; const val AMBER_MS = 10_000L; const val FIND_TIMEOUT_MS = 10_000L
    /** 0.6.89 #10: px to lift the chip (unoffset bounds [b]) so it clears the speed cluster box [s] by [gap]; 0 when they don't overlap. */
    /** 0.6.91 #1: the cluster box the chip must clear = the dial/sign box plus the truck-warn chip drawn above it (union; either may be absent). */
    fun clusterBox(speed: androidx.compose.ui.geometry.Rect?, warn: androidx.compose.ui.geometry.Rect?): androidx.compose.ui.geometry.Rect? =
        if (speed == null) warn else if (warn == null) speed else androidx.compose.ui.geometry.Rect(minOf(speed.left, warn.left), minOf(speed.top, warn.top), maxOf(speed.right, warn.right), maxOf(speed.bottom, warn.bottom))
    /** 0.6.91 #1b: lift past EVERY obstacle the chip would touch (cluster union, top chip row, road pill), never above [minTop] (banner/app bar bottom). */
    fun liftClear(b: androidx.compose.ui.geometry.Rect, obstacles: List<androidx.compose.ui.geometry.Rect>, gap: Float, minTop: Float = 0f): Int { var off = 0f
        val cap = maxOf(0f, b.top - minTop)
        repeat(8) { val top = b.top - off; val bot = b.bottom - off
            val hit = obstacles.filter { o -> !(b.right <= o.left || b.left >= o.right || bot <= o.top || top >= o.bottom) }.minByOrNull { it.top } ?: return minOf(off, cap).toInt()
            off = maxOf(off, b.bottom - hit.top + gap) }
        return minOf(off, cap).toInt() }
    fun lift(b: androidx.compose.ui.geometry.Rect, s: androidx.compose.ui.geometry.Rect?, gap: Float): Int =
        if (s == null || b.right <= s.left || b.left >= s.right || b.bottom <= s.top || b.top >= s.bottom) 0 else (b.bottom - s.top + gap).toInt().coerceAtLeast(0)
    /**
     * ageMs = age of the newest fix (null = no fix this session). sinceStartMs = time since GPS (re)started this session.
     * hasLastKnown = an older last-known dot is on screen.
     */
    fun of(ageMs: Long?, sinceStartMs: Long, mode: GpsMode, hasLastKnown: Boolean): Chip? {
        val pre = if (mode == GpsMode.SAVER) "Saver · " else ""
        if (ageMs == null) return if (sinceStartMs < FIND_TIMEOUT_MS) Chip("Finding you…", Tone.GRAY)
            else Chip("⚠ No GPS" + if (hasLastKnown) " · showing last known" else "", Tone.AMBER)
        if (ageMs <= HIDE_MS) return null
        val s = ageMs / 1000
        val t = if (s < 60) "${s}s" else if (s < 3600) "${s / 60} min" else "${s / 3600} h"
        return if (ageMs < AMBER_MS) Chip("${pre}GPS $t old", Tone.GRAY) else Chip("⚠ ${pre}GPS $t old", Tone.AMBER)
    }
}

/** vc113 item 5 (Da Vinci v1-e-c §6 / v1-e-d A1-MF1): the line's and chip's age = min of the App (held / one-shot) fix age and the raw
 *  stream age (null when neither exists). The same quantity B6 tests at MainActivity :161 (which stays as committed). */
object GpsAge { fun ms(appFixAtMs: Long?, rawAgeMs: Long?, now: Long): Long? =
    listOfNotNull(appFixAtMs?.let { now - it }, rawAgeMs).minOrNull() }

/** tinkabot harness CSV (debug only). Fix age is taken at log time. */
object GpsTraceFormat {
    const val HEADER = "t_s,lat,lon,speed_mps,accuracy_m,fix,state,nav,bearing,fix_age_ms,provider,poll_band,gps_on,mode,interval_ms,mode_source"
    fun row(tS: Long, lat: Double?, lon: Double?, speed: Double?, acc: Double?, fix: Boolean, state: String, nav: Boolean,
            bearing: Double?, fixAgeMs: Long?, provider: String?, band: GpsBand?, gpsOn: Boolean,
            mode: GpsMode? = null, intervalMs: Long? = null, modeSource: String? = null): String {
        fun d(x: Double?, f: String) = x?.let { f.format(java.util.Locale.US, it) } ?: ""
        return listOf(tS.toString(), d(lat, "%.6f"), d(lon, "%.6f"), d(speed, "%.2f"), d(acc, "%.1f"), if (fix) "1" else "0", state,
            if (nav) "1" else "0", d(bearing, "%.1f"), fixAgeMs?.toString() ?: "", provider ?: "", band?.label ?: "", if (gpsOn) "1" else "0",
            mode?.name ?: "", intervalMs?.takeIf { it > 0 }?.toString() ?: "", modeSource ?: "").joinToString(",")
    }
}
