package com.skiiwa.bugout

/*
 * 0.6.20 (Perseus #3): wires LaneStorm (Helios storm-speed math) into the app. Plans' storm check and the alert path both call
 * [StormWatch.evaluate]. No storm feed is connected yet, so [storms] is empty and the UI shows [NO_DATA]. A feed only has to set
 * [storms]; nothing else changes.
 */
data class StormObs(val id: String, val outline: List<LatLon>, val mph: Double?, val towardDeg: Double?, val dataAgeMin: Double,
                    val official: Boolean = true, val radiusMi: Double? = null, val samples: List<LaneStorm.Sample> = emptyList(), val label: String = "Storm")

object StormWatch {
    const val NO_DATA = "no storm data yet"
    @Volatile var storms: List<StormObs> = emptyList()
    data class Eval(val worst: LaneStorm.StormResult, val per: List<Pair<StormObs, LaneStorm.StormResult>>)

    /** Helios F1: alerts look ahead at least this long even when plan inputs give H = 0 (Setting; starts at ROLLING_H). */
    var minAlertLookAheadH: Double = 24.0; set(v) { field = v; Tunables.warnRange("minAlertLookAheadH", v, 1.0, 72.0) }
    fun alertHorizonH(planH: Double) = maxOf(planH, minAlertLookAheadH)

    /** Helios H3: radius when the feed gives none and the outline can't (tunable; warns outside 0.5-50 mi). */
    var defaultStormRadiusMi: Double = 5.0; set(v) { field = v; Tunables.warnRange("defaultStormRadiusMi", v, 0.5, 50.0) }
    /** Feed radius, else max vertex distance from the centroid, else [defaultStormRadiusMi]. Never 0 (the centre is not the edge). */
    fun radiusOf(s: StormObs): Double { s.radiusMi?.let { return it }
        val c = centroid(s); val m = s.outline.maxOfOrNull { haversineKm(c, it) * Us.MI_PER_KM } ?: 0.0
        return if (m > 1e-6) m else defaultStormRadiusMi }
    fun centroid(s: StormObs) = LatLon(s.outline.map { it.lat }.average(), s.outline.map { it.lng }.average())
    /** rev 3: outline when valid (G5), else radial from the centroid; G3 approach 0 on a miss; G4 user moving away. */
    fun one(s: StormObs, me: LatLon, horizonH: Double, userMph: Double, userTowardStormMph: Double? = null): LaneStorm.StormResult {
        val poly = s.outline.map { MyPlans.toXY(me, it) }
        val sp = LaneStorm.speedUsed(s.mph, s.samples, 0.0, s.dataAgeMin)
        val c = if (poly.isEmpty()) LaneStorm.P(0.0, 0.0) else poly.fold(LaneStorm.P(0.0, 0.0)) { a, p -> LaneStorm.P(a.x + p.x / poly.size, a.y + p.y / poly.size) }
        // Unknown heading: assume it heads straight at the user (more protective).
        val toward = s.towardDeg ?: ((Math.toDegrees(kotlin.math.atan2(-c.x, -c.y)) + 360) % 360)
        val bearingToUser = (Math.toDegrees(kotlin.math.atan2(-c.x, -c.y)) + 360) % 360
        val edge = maxOf(0.0, kotlin.math.hypot(c.x, c.y) - radiusOf(s))
        val imp = LaneStorm.stormImpact(poly, LaneStorm.vec(sp.mph, toward), distToEdgeMi = edge, bearingStormToUserDeg = bearingToUser)
        val stale = s.dataAgeMin > LaneStorm.staleAfterMin
        val chk = LaneStorm.checkInterval(imp.ttiMin, imp.approachMph, stale = stale)
        val r = LaneStorm.watchRadius(sp.mph, imp.approachMph, horizonH, s.dataAgeMin, chk.intervalMin, userMph, flags = sp.flags,
            userTowardStormMph = userTowardStormMph)
        return LaneStorm.StormResult(imp.ttiMin, chk.intervalMin, r.mi, chk.fast, chk.warnings + r.flags + if (imp.source == "radial") setOf("radial") else emptySet()) }

    /** null = no storm data (or no location): callers show [NO_DATA]. Never throws. Outlines with < 3 points use the radial path. */
    fun evaluate(storms: List<StormObs>, me: LatLon?, horizonH: Double, userMph: Double = 0.0): Eval? {
        if (me == null) return null
        val per = storms.filter { it.outline.isNotEmpty() }.mapNotNull { s -> runCatching { s to one(s, me, horizonH, userMph) }.getOrNull() }
        if (per.isEmpty()) return null
        return Eval(LaneStorm.worstOf(per.map { it.second }), per) }

    /** 0.6.22: AlertLogicTree inputs. Storms reaching the user inside the ALERT horizon (F1), plus storms with no TTI whose watch
     *  radius covers the user (WATCH only). */
    fun treeInputs(e: Eval?, me: LatLon?, horizonH: Double, officialsUp: Boolean): List<TreeInput> {
        if (me == null) return emptyList(); val h = alertHorizonH(horizonH)
        return e?.per.orEmpty().mapNotNull { (s, r) -> val t = r.tti
            val c = centroid(s); val dMi = haversineKm(c, me) * Us.MI_PER_KM
            val wd = 2 * radiusOf(s)
            val inRadius = t == null && dMi <= r.radius
            if ((t == null && !inRadius) || (t != null && t > h * 60)) return@mapNotNull null
            TreeInput(if (t != null) "${s.label} may reach you in ~${TripEta.dur(t)}" else "${s.label} within your watch area",
                "storm", AlertLogicTree.cone(c, me, s.towardDeg, s.mph, wd, t), null,
                if (s.official) Verification.TIER1 else Verification.NONE, s.official, officialsUp, insideWatchRadius = inRadius, alertId = s.id) } }

    /** Helios F6: storm timing at route points and at the pin (minutes until departure + ETA there; margin once, in the test). */
    fun pointChecks(storms: List<StormObs>, me: LatLon?, points: List<Pair<String, Pair<LatLon, Double>>>, minutesUntilDeparture: Double): List<Pair<StormObs, MyPlans.PointCheck>> {
        if (me == null) return emptyList()
        return storms.filter { LaneStorm.validOutline(it.outline.map { p -> MyPlans.toXY(me, p) }) }.flatMap { s ->
            val sp = LaneStorm.speedUsed(s.mph, s.samples, 0.0, s.dataAgeMin).mph
            val poly = s.outline.map { MyPlans.toXY(me, it) }; val c = poly.fold(LaneStorm.P(0.0, 0.0)) { a, p -> LaneStorm.P(a.x + p.x / poly.size, a.y + p.y / poly.size) }
            val toward = s.towardDeg ?: ((Math.toDegrees(kotlin.math.atan2(-c.x, -c.y)) + 360) % 360)
            val pts = points.map { (l, v) -> val xy = MyPlans.toXY(me, v.first); l to LaneStorm.RoutePt(xy.x, xy.y, v.second) }
            MyPlans.checks(pts, poly, LaneStorm.vec(sp, toward), minutesUntilDeparture).map { s to it } } }
    /** Helios H5/H7: pin and route-point conflicts go through the tree (cone at the point, storm TTI there). */
    fun pointTreeInputs(checks: List<Pair<StormObs, MyPlans.PointCheck>>, at: Map<String, LatLon>, officialsUp: Boolean): List<TreeInput> =
        checks.filter { it.second.conflict && at[it.second.label] != null }.map { (s, c) ->
            TreeInput("${s.label} may reach ${c.label} before you're clear (~${TripEta.dur(c.ttiMin!!)})", "storm",
                AlertLogicTree.cone(centroid(s), at[c.label]!!, s.towardDeg, s.mph, 2 * radiusOf(s), c.ttiMin), null,
                if (s.official) Verification.TIER1 else Verification.NONE, s.official, officialsUp, alertId = s.id, pointLabel = c.label) }
    /** Kept for old settings; unused since 0.6.25 (Helios N7: sampling is by distance). */
    var routeCheckEveryN: Int = 10; set(v) { field = v; Tunables.warnRange("routeCheckEveryN", v.toDouble(), 1.0, 100.0) }
    /** Helios N7 (0.6.25): a route point every [routeSampleMi] miles of path (plus every vertex's segment is walked), so dense
     *  paths can't skip short exposed stretches. ETA is proportional to distance along the route. Warns outside 0.05-5. */
    var routeSampleMi: Double = 0.25; set(v) { field = v; Tunables.warnRange("routeSampleMi", v, 0.05, 5.0) }
    fun routePoints(path: List<LatLon>, routeMin: Double): List<Pair<String, Pair<LatLon, Double>>> {
        if (path.size < 2) return emptyList(); val step = if (routeSampleMi > 0) routeSampleMi else 0.25
        val cum = DoubleArray(path.size); for (k in 1 until path.size) cum[k] = cum[k - 1] + haversineKm(path[k - 1], path[k]) * Us.MI_PER_KM
        val total = cum.last(); val out = mutableListOf<Pair<String, Pair<LatLon, Double>>>(); var n = 0
        fun eta(d: Double) = if (total > 0) routeMin * d / total else 0.0
        var d = 0.0; var seg = 1
        while (d < total - 1e-9) {
            while (seg < path.lastIndex && cum[seg] < d) seg++
            val a = path[seg - 1]; val b = path[seg]; val len = cum[seg] - cum[seg - 1]; val f = if (len > 0) ((d - cum[seg - 1]) / len).coerceIn(0.0, 1.0) else 0.0
            out += "route point ${++n}" to (LatLon(a.lat + (b.lat - a.lat) * f, a.lng + (b.lng - a.lng) * f) to eta(d)); d += step }
        out += "route point ${++n}" to (path.last() to routeMin)
        return out }
    @Deprecated("0.6.23: use pointTreeInputs (tree first)") fun pointDecisions(checks: List<Pair<StormObs, MyPlans.PointCheck>>): List<AlertDecision> = checks.filter { it.second.conflict }.map { (s, c) ->
        AlertDecision(AlertLevel.WATCH, "${s.label} may reach ${c.label} before you're clear (~${TripEta.dur(c.ttiMin!!)})",
            setOf(if (s.official) SourceKind.OFFICIAL else SourceKind.CROWD)) }

    fun summary(e: Eval?): String = e?.let { w -> val r = w.worst
        (r.tti?.let { "Storm may reach you in ~${TripEta.dur(it)}" } ?: "No storm heading for you") +
            " · watch area ${Us.approxMi(r.radius)} · checks every ${r.interval.toInt()} min" + if ("danger" in r.warnings) " · DANGER" else "" } ?: NO_DATA

    // /** 0.6.22: AlertLogicTree inputs for storms reaching the user inside the horizon (cone from outline centroid + extent). * /
    // fun treeInputs(e: Eval?, me: LatLon?, horizonH: Double, officialsUp: Boolean): List<TreeInput> {
    // if (me == null) return emptyList()
    // return e?.per.orEmpty().mapNotNull { (s, r) -> val t = r.tti ?: return@mapNotNull null
    // if (t > horizonH * 60) return@mapNotNull null
    // val c = LatLon(s.outline.map { it.lat }.average(), s.outline.map { it.lng }.average())
    // val wd = 2 * s.outline.maxOf { haversineKm(c, it) } * Us.MI_PER_KM
    // TreeInput("${s.label} may reach you in ~${TripEta.dur(t)}", "storm", AlertLogicTree.cone(c, me, s.towardDeg, s.mph, wd),
    // if (s.official) null else AuthLevel.FAMILY, if (s.official) Verification.TIER1 else Verification.NONE, s.official, officialsUp) } }
    /** Alert path: storms reaching the user inside the horizon become decisions; they go out ONLY via AppAlerts (PushGate). */
    fun decisions(e: Eval?, horizonH: Double): List<AlertDecision> = e?.per.orEmpty().mapNotNull { (s, r) ->
        val t = r.tti ?: return@mapNotNull null
        if (t > horizonH * 60) null else AlertDecision(if (t <= LaneStorm.fastModeEtaMin) AlertLevel.TOP else AlertLevel.WATCH,
            "${s.label} may reach you in ~${TripEta.dur(t)}", setOf(if (s.official) SourceKind.OFFICIAL else SourceKind.CROWD)) }
}
