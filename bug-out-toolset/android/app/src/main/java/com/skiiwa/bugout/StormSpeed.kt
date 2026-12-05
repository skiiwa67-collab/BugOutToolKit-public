package com.skiiwa.bugout

import kotlin.math.*

/*
 * 0.6.15 LANE Helios: answers 1-3. Kotlin port of bug-out-toolset/tools/storm_speed/storm_speed.py, SPEC-storm-speed.md rev 2
 * (one-to-many a51be55; Chris's no-fixed-minimum radius + tinkabot review). Internal units: miles, mph, minutes; local flat
 * frame x = east, y = north (mi). Every value is a Setting (starting value); bounds WARN when they bind, never clip silently.
 * There is NO fixed minimum radius (Chris 7:30 AM CT). 150 mi is a danger LABEL only.
 */
object LaneStorm {
    var recentMaxWindowMin = 60.0; var implausibleMph = 150.0; var checkK = 0.10; var fastCheckMi = 2.0
    var checkMinMin = 1.0; var checkMaxMin = 15.0
    var fastModeEtaMin = 45.0          // Chris A2
    var fastExitExtraMin = 15.0        // leave fast mode only above 45 + 15 = 60 min
    var approachEpsMph = 0.5; var headingErrDeg = 30.0; var dangerLabelMi = 150.0
    var staleAfterMin = 30.0; var staleWidenPerHour = 1.0; var missingSpeedMph = 60.0; var easeDownPerMin = 0.05
    var recalcMovedMi = 5.0; var recalcHeadingDeg = 30.0; var routeMarginMin = 15.0
    /** N2 (open, Chris): extra stay-put margin. 0 until answered. */
    var stayPutBufferMi = 0.0
    var NORMAL_WARN_LOW = 5.0; var NORMAL_WARN_HIGH = 60.0   // 0.6.22 (Perseus #9): settings
    fun warnNormal(v: Double): String? = if (v < NORMAL_WARN_LOW || v > NORMAL_WARN_HIGH) "Storm checks every ${v.toInt()} min is outside 5-60 min (allowed, check battery/timeliness)" else null

    data class P(val x: Double, val y: Double)
    fun vec(speed: Double, towardDeg: Double) = Math.toRadians(towardDeg).let { P(speed * sin(it), speed * cos(it)) }

    // ---------- speed ----------
    data class Sample(val tMin: Double, val mph: Double?)
    private fun valid(v: Double?) = v != null && !v.isNaN() && v >= 0
    private fun window(samples: List<Sample>, now: Double) = samples.filter { valid(it.mph) && now - it.tMin <= recentMaxWindowMin }.map { it.mph!! }
    fun recentMax(samples: List<Sample>, nowMin: Double): Double? = window(samples, nowMin).maxOrNull()
    data class Speed(val mph: Double, val avg: Double?, val flags: Set<String>)
    fun speedUsed(current: Double?, samples: List<Sample> = emptyList(), nowMin: Double = 0.0, dataAgeMin: Double = 0.0): Speed {
        val f = mutableSetOf<String>(); val cur = current?.takeIf { valid(it) }
        val vals = listOfNotNull(cur, recentMax(samples, nowMin)); val w = window(samples, nowMin)
        val avg = if (w.isNotEmpty()) w.average() else cur
        if (vals.isEmpty()) return Speed(missingSpeedMph, null, setOf("missing", "assumed"))
        var s = vals.max(); if (s > implausibleMph) f += "implausible"
        val over = dataAgeMin - staleAfterMin
        if (over > 0) { s *= 1 + staleWidenPerHour * over / 60.0; f += "stale" }
        return Speed(s, avg, f) }

    // ---------- closing speed / time to impact ----------
    /** Radial fallback (no outline): storm velocity toward user + user velocity toward storm. >0 = closing. */
    fun closingSpeed(stormMph: Double, stormTowardDeg: Double, bearingStormToUserDeg: Double, userMph: Double = 0.0, userTowardDeg: Double = 0.0): Double {
        val u = vec(1.0, bearingStormToUserDeg); val s = vec(stormMph, stormTowardDeg); val p = vec(userMph, userTowardDeg)
        return (s.x * u.x + s.y * u.y) - (p.x * u.x + p.y * u.y) }
    private fun inside(pt: P, poly: List<P>): Boolean { var c = false
        for (i in poly.indices) { val a = poly[i]; val b = poly[(i - 1 + poly.size) % poly.size]
            if ((a.y > pt.y) != (b.y > pt.y) && pt.x < (b.x - a.x) * (pt.y - a.y) / (b.y - a.y) + a.x) c = !c }
        return c }
    private fun segDist(p: P, a: P, b: P): Double { val dx = b.x - a.x; val dy = b.y - a.y; val l = dx * dx + dy * dy
        val t = if (l == 0.0) 0.0 else max(0.0, min(1.0, ((p.x - a.x) * dx + (p.y - a.y) * dy) / l)); return hypot(p.x - a.x - t * dx, p.y - a.y - t * dy) }
    data class Impact(val ttiMin: Double?, val approachMph: Double, val missMi: Double)
    /** Closest approach of the storm OUTLINE (polygon, mi) moving at stormV to a user moving at userV. Works for sideways storms. */
    /** rev 3 G5: >=3 finite vertices, nonzero area, no self-crossing edges. Otherwise callers use the radial path. */
    fun validOutline(poly: List<P>): Boolean {
        if (poly.size < 3 || poly.any { !it.x.isFinite() || !it.y.isFinite() }) return false
        val area = poly.indices.sumOf { i -> val a = poly[(i - 1 + poly.size) % poly.size]; val b = poly[i]; a.x * b.y - b.x * a.y } / 2
        if (abs(area) < 1e-9) return false
        fun cr(o: P, a: P, b: P) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
        val n = poly.size
        for (i in 0 until n) { val a = poly[(i - 1 + n) % n]; val b = poly[i]
            for (j in i + 1 until n) { val c = poly[(j - 1 + n) % n]; val d = poly[j]
                if (setOf(a, b, c, d).size < 4) continue
                if (cr(a, b, c) * cr(a, b, d) < 0 && cr(c, d, a) * cr(c, d, b) < 0) return false } }
        return true }
    /** rev 3: G1 relative speed below approachEpsMph = not approaching; G3 approach 0 on a miss; G5 throws on an invalid outline
     *  (use [stormImpact] for the automatic radial fallback). */
    fun outlineImpact(poly: List<P>, stormV: P, user: P = P(0.0, 0.0), userV: P = P(0.0, 0.0)): Impact {
        require(validOutline(poly)) { "invalid outline" }
        if (inside(user, poly)) return Impact(0.0, hypot(stormV.x - userV.x, stormV.y - userV.y), 0.0)
        val rx = userV.x - stormV.x; val ry = userV.y - stormV.y; val sp = hypot(rx, ry); var best: Double? = null
        if (sp >= approachEpsMph) for (i in poly.indices) { val a = poly[(i - 1 + poly.size) % poly.size]; val b = poly[i]
            val ex = b.x - a.x; val ey = b.y - a.y; val den = rx * ey - ry * ex; if (abs(den) < 1e-12) continue
            val qx = a.x - user.x; val qy = a.y - user.y; val t = (qx * ey - qy * ex) / den; val u = (qx * ry - qy * rx) / den
            if (t >= 0 && u in 0.0..1.0 && (best == null || t < best)) best = t }
        if (best != null) return Impact(60.0 * best, sp, 0.0)
        var miss = poly.indices.minOf { segDist(user, poly[(it - 1 + poly.size) % poly.size], poly[it]) }
        if (sp > 1e-9) { val far = P(user.x + rx * 1e3, user.y + ry * 1e3); miss = min(miss, poly.minOf { segDist(it, user, far) }) }
        return Impact(null, 0.0, miss) }
    /** rev 3 G5: outline when valid, else radial (distance to edge + bearing). approach 0 whenever tti is null (G3); null = unknown. */
    data class StormImpact(val ttiMin: Double?, val approachMph: Double?, val source: String)
    fun stormImpact(poly: List<P>?, stormV: P, user: P = P(0.0, 0.0), userV: P = P(0.0, 0.0), distToEdgeMi: Double? = null, bearingStormToUserDeg: Double? = null): StormImpact {
        if (poly != null && validOutline(poly)) { val i = outlineImpact(poly, stormV, user, userV); return StormImpact(i.ttiMin, i.approachMph, "outline") }
        if (distToEdgeMi == null || bearingStormToUserDeg == null) return StormImpact(null, null, "unknown")
        val s = hypot(stormV.x, stormV.y); val st = Math.toDegrees(atan2(stormV.x, stormV.y))
        val u = hypot(userV.x, userV.y); val ut = Math.toDegrees(atan2(userV.x, userV.y))
        val vc = closingSpeed(s, st, bearingStormToUserDeg, u, ut); val t = timeToImpactMin(distToEdgeMi, vc)
        return StormImpact(t, if (t != null) max(0.0, vc) else 0.0, "radial") }
    fun timeToImpactMin(distMi: Double, vClose: Double?): Double? = when {
        distMi <= 0 -> 0.0; vClose == null || vClose < approachEpsMph -> null; else -> 60.0 * distMi / vClose }

    // ---------- check interval (answer 1: derived from the storm's speed at that moment; answer 2: fast at 45 min) ----------
    data class Check(val intervalMin: Double, val fast: Boolean, val warnings: Set<String>)
    fun checkInterval(ttiMin: Double?, approachMph: Double?, prevFast: Boolean = false, lastIntervalMin: Double? = null, stale: Boolean = false, k: Double = checkK): Check {
        val w = mutableSetOf<String>(); val raw: Double; val fast: Boolean
        if (ttiMin == null) { raw = checkMaxMin; fast = false } else {
            fast = ttiMin <= fastModeEtaMin || (prevFast && ttiMin <= fastModeEtaMin + fastExitExtraMin)
            var r = k * ttiMin; if (fast && approachMph != null && approachMph > 0) r = min(r, 60.0 * fastCheckMi / approachMph); raw = r }
        var iv = raw
        if (raw < checkMinMin) { iv = checkMinMin; w += "at_min_interval" }
        if (raw > checkMaxMin) { iv = checkMaxMin; if (fast) w += "at_max_interval" }
        if (stale && lastIntervalMin != null && iv > lastIntervalMin) { iv = lastIntervalMin; w += "held_while_stale" }
        return Check(iv, fast, w) }

    // ---------- watch radius (answer 3, Chris: no fixed minimum) ----------
    data class Radius(val mi: Double, val flags: Set<String>, val reach: Double, val floor: Double)
    /** speed = speedUsed() output (already stale-widened); approachMph = outline approach or radial closing (null = assume head-on). */
    fun watchRadius(speed: Double, approachMph: Double?, horizonH: Double, dataAgeMin: Double, intervalMin: Double, userSpeed: Double = 0.0,
                    halfWidthMi: Double = 0.0, prevMi: Double? = null, minutesSincePrev: Double = 0.0, flags: Set<String> = emptySet(),
                    /** rev 3 G4: signed user velocity toward the storm; <= 0 drops the userSpeed*I term. null = unknown (keep). */
                    userTowardStormMph: Double? = null): Radius {
        val f = flags.toMutableSet(); val vc = approachMph ?: speed
        val reach = max(0.0, vc) * horizonH + halfWidthMi
        val floor = speed * (dataAgeMin + intervalMin) / 60.0 + (if (userTowardStormMph != null && userTowardStormMph <= 0) 0.0 else userSpeed) * intervalMin / 60.0 + sin(Math.toRadians(headingErrDeg)) * speed * horizonH
        var r = max(reach, floor) + stayPutBufferMi
        if (prevMi != null) r = if ("stale" in f || "missing" in f) max(r, prevMi) else max(r, prevMi * max(0.0, 1 - easeDownPerMin * minutesSincePrev))
        if (r > dangerLabelMi) f += "danger"
        return Radius(r, f, reach, floor) }

    // ---------- several storms / route ----------
    data class StormResult(val tti: Double?, val interval: Double, val radius: Double, val fast: Boolean, val warnings: Set<String>)
    /** rev 3 G6: no storms -> safe "no storm" result. */
    fun worstOf(rs: List<StormResult>) = if (rs.isEmpty()) StormResult(null, checkMaxMin, 0.0, false, setOf("no_storm")) else StormResult(rs.mapNotNull { it.tti }.minOrNull(), rs.minOf { it.interval }, rs.maxOf { it.radius },
        rs.any { it.fast }, rs.flatMap { it.warnings }.toSet())
    data class RoutePt(val x: Double, val y: Double, val userEtaMin: Double)
    data class Conflict(val idx: Int, val stormMin: Double, val userEta: Double)
    fun routeTiming(route: List<RoutePt>, poly: List<P>, stormV: P): Pair<Double?, List<Conflict>> {
        var earliest: Double? = null; val c = mutableListOf<Conflict>()
        route.forEachIndexed { i, p -> val t = stormImpact(poly, stormV, P(p.x, p.y)).ttiMin ?: return@forEachIndexed
            earliest = earliest?.let { min(it, t) } ?: t; if (t <= p.userEtaMin + routeMarginMin) c += Conflict(i, t, p.userEtaMin) }
        return earliest to c }
    /**
     * Helios input rules (7:36 AM CT). Returns H (hours) and a label.
     *  - "Until further notice": H = 24 h, rolled forward each check, label "watching next 24h" (never infinity).
     *  - Before departure: H = time until departure (staying mode at the current spot).
     *  - After departure: H = trip time + any stay at the destination.
     *  - Departure empty: moving -> departs now; staying -> no departure (H = planned stay, or 24 h rolling if none).
     */
    /** 0.6.20: rolling window is a Setting (Perseus #8); label follows it. Warns outside 6-72 h, never clamps. */
    var ROLLING_H = 24.0; set(v) { field = v; Tunables.warnRange("rollingH", v, 6.0, 72.0) }
    val ROLLING_LABEL get() = "watching next ${if (ROLLING_H % 1.0 == 0.0) ROLLING_H.toInt().toString() else ROLLING_H.toString()}h"
    data class Horizon(val hours: Double, val staying: Boolean, val label: String?)
    fun horizon(nowMs: Long, moving: Boolean, departMs: Long? = null, tripH: Double = 0.0, stayAtDestH: Double = 0.0,
                stayH: Double? = null, untilFurtherNotice: Boolean = false): Horizon {
        if (untilFurtherNotice) return Horizon(ROLLING_H, !moving, ROLLING_LABEL)
        val dep = departMs ?: if (moving) nowMs else null
        if (dep == null) return stayH?.let { Horizon(it, true, null) } ?: Horizon(ROLLING_H, true, ROLLING_LABEL)
        // 0.6.22 (Helios F3): before departure H = time to departure + trip + stay at destination.
        if (nowMs < dep) return Horizon((dep - nowMs) / 3_600_000.0 + tripH + stayAtDestH, true, null)
        return Horizon(tripH + stayAtDestH, false, null) }
    /** Route timing with a departure: the user's time at each point = minutes until departure + ETA at that point. */
    fun routeTimingFrom(route: List<RoutePt>, poly: List<P>, stormV: P, minutesUntilDeparture: Double) =
        routeTiming(route.map { it.copy(userEtaMin = it.userEtaMin + maxOf(0.0, minutesUntilDeparture)) }, poly, stormV)
    data class Eta(val hours: Double, val label: String)
    /** Straight-line ETA fallback (no route): speed = max(current, Tunables.assumedTravelMph); always labeled "estimated". */
    fun straightLineEta(distanceMi: Double, currentMph: Double?): Eta =
        Eta(distanceMi / maxOf(currentMph ?: 0.0, Tunables.assumedTravelMph), "estimated")
    /** 0.6.20 (Perseus #1): per-mode floor: drive assumedTravelMph 45 / walk 3 / bike 10 (Settings); max(GPS, floor), "estimated". */
    fun straightLineEta(distanceMi: Double, currentMph: Double?, mode: TravelMode): Eta =
        Eta(distanceMi / maxOf(currentMph ?: 0.0, Tunables.floorMph(mode)), "estimated")
    fun needsRecalc(movedMi: Double, headingChangeDeg: Double): Boolean {
        val h = abs(((headingChangeDeg + 180) % 360 + 360) % 360 - 180); return movedMi >= recalcMovedMi || h >= recalcHeadingDeg }
}
