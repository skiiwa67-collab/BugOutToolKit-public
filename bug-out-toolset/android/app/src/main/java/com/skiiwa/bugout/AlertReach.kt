package com.skiiwa.bugout

/*
 * 0.6.93: reach by alert TYPE (Da Vinci alert v1.2 §1, erratum, Saxon S5-S8). Chris 6:38: "an attack on the country pops
 * everywhere while a construction alert is very localized". Chris 6:36: the corridor is dynamic (speed-scaled, §2).
 * Every threshold is a Tunables.warnRange (warn only, never clamped).
 */

/** T1 national/civil (everywhere), T2 regional official (area + speed corridor), T3 watch/advisory/statement (Here or on
 *  route only), T4 local hazards (route line + small buffer, or nearby radius; never the 1-2 mi corridor). */
enum class AlertTier { T1, T2, T3, T4;
    companion object {
        /** IPAWS codes that are T2 by name (alert v1.2 §1a); any other code ending W or E is T2 too. */
        val IPAWS_T2 = setOf("CAE", "CDW", "CEM", "EVI", "SPW", "LEW", "HMW", "NUW", "RHW", "FRW", "TOR", "SVR", "FFW", "EQW", "TSW",
            "LAE", "BZW", "EWW", "SSW", "HUW")
        /** EAN = Emergency Action Notification (national); EAT = its termination (never pops, only clears; Saxon S8). */
        val IPAWS_T1 = setOf("EAN", "EAT")
        /** First hit wins (§1a): IPAWS code (the Atom `event` category, erratum 1), then NWS VTEC significance, then the event
         *  name, then the label. Non-NWS/IPAWS official feeds (USGS quakes) are T2. Test codes never reach here (dropped by the
         *  parser, erratum 2). */
        fun of(it: OfficialItem): AlertTier {
            val c = it.cap ?: return T2
            if (it.feedId == "ipaws_cap") { val code = c.easCode?.trim()?.uppercase().orEmpty()
                return when { code in IPAWS_T1 -> T1; code in IPAWS_T2 || code.endsWith("W") || code.endsWith("E") -> T2
                    code.endsWith("A") || code.endsWith("S") -> T3; else -> byLabel(c.label) } }
            if (it.feedId != "nws_cap") return T2
            c.vtec.firstOrNull()?.let { v -> return if (v.sig == 'W') T2 else T3 }
            val e = c.event.trim()
            if (e.endsWith("Warning") || e.endsWith("Immediate") || e.endsWith("Emergency")) return T2
            if (e.endsWith("Watch") || e.endsWith("Advisory") || e.endsWith("Statement")) return T3
            return byLabel(c.label) }
        private fun byLabel(l: AlertLabel) = if (l.rank >= AlertLabel.WARNING.rank) T2 else T3
    }
}

/** §2 speed-scaled route corridor for T2/T3 (nav only). w(v) = corrMinMi at <= corrLoMph, corrMaxMi at >= corrHiMph, linear
 *  between. v̄ = time-aware EMA (τ corrEmaTauS) of GpsFix.speedMps; fixes with null speed, accM > 50 m or > 120 mph are skipped
 *  (never read as 0). Applied width wA (0.1 mi steps) widens at once and narrows only after corrNarrowHoldS (Saxon S5: 120 s). */
object AlertCorridor {
    var corrMinMi = 1.0; set(v) { field = v; Tunables.warnRange("corrMinMi", v, 0.25, 3.0) }
    var corrMaxMi = 2.0; set(v) { field = v; Tunables.warnRange("corrMaxMi", v, 1.0, 5.0) }
    var corrLoMph = 30.0; set(v) { field = v; Tunables.warnRange("corrLoMph", v, 10.0, 50.0) }
    var corrHiMph = 60.0; set(v) { field = v; Tunables.warnRange("corrHiMph", v, 40.0, 90.0) }
    var corrEmaTauS = 30.0; set(v) { field = v; Tunables.warnRange("corrEmaTauS", v, 5.0, 120.0) }
    var corrWidenMi = 0.1; set(v) { field = v; Tunables.warnRange("corrWidenMi", v, 0.05, 0.5) }
    var corrNarrowMi = 0.25; set(v) { field = v; Tunables.warnRange("corrNarrowMi", v, 0.1, 1.0) }
    var corrNarrowHoldS = 120.0; set(v) { field = v; Tunables.warnRange("corrNarrowHoldS", v, 30.0, 300.0) }
    const val MAX_ACC_M = 50.0; const val MAX_MPH = 120.0; const val MPH_PER_MPS = 2.236936

    /** The live state (in this process only; nothing persisted). */
    class State {
        var vBar: Double? = null; private set
        var wA: Double? = null; private set
        private var lastMs: Long? = null; private var narrowSinceMs: Long? = null
        fun note(speedMps: Double?, accM: Double?, tMs: Long) {
            val mph = (speedMps ?: return) * MPH_PER_MPS
            if (accM != null && accM > MAX_ACC_M || mph > MAX_MPH || mph < 0) return
            val last = lastMs; val v0 = vBar
            if (last != null && tMs <= last) return
            vBar = if (v0 == null || last == null) mph else { val a = 1 - Math.exp(-((tMs - last) / 1000.0) / corrEmaTauS); v0 + a * (mph - v0) }
            lastMs = tMs
            val w = width(vBar!!); val cur = wA
            when {
                cur == null -> { wA = q(w); narrowSinceMs = null }
                w >= cur + corrWidenMi - 1e-9 -> { wA = q(w); narrowSinceMs = null }
                w <= cur - corrNarrowMi + 1e-9 -> { val s = narrowSinceMs ?: tMs.also { narrowSinceMs = it }
                    if (tMs - s >= corrNarrowHoldS * 1000) { wA = q(w); narrowSinceMs = null } }
                else -> narrowSinceMs = null } }
        /** T3 on-route width: wA, else corrMinMi (no fix since start). */
        fun t3Mi() = wA ?: corrMinMi
        /** T2 on-route width: max(wA, w(v̄)), so a narrowing hold never shrinks a Warning's reach. */
        fun t2Mi() = maxOf(t3Mi(), vBar?.let { width(it) } ?: corrMinMi)
    }
    @Volatile var state = State()
    fun note(f: GpsFix) = state.note(f.speedMps, f.accM, f.timeMs)
    fun t2Mi() = state.t2Mi()
    fun t3Mi() = state.t3Mi()
    fun width(mph: Double): Double { val lo = corrLoMph; val hi = corrHiMph
        if (hi <= lo) return if (mph >= hi) corrMaxMi else corrMinMi
        return corrMinMi + (corrMaxMi - corrMinMi) * ((mph.coerceIn(lo, hi) - lo) / (hi - lo)) }
    private fun q(w: Double) = Math.round(w * 10) / 10.0
    fun reset() { corrMinMi = 1.0; corrMaxMi = 2.0; corrLoMph = 30.0; corrHiMph = 60.0; corrEmaTauS = 30.0; corrWidenMi = 0.1
        corrNarrowMi = 0.25; corrNarrowHoldS = 120.0; state = State() }
}

/** T4 reach (local hazards): the remaining route line + localRouteBufM while navigating, or within localNearMi of P. It limits
 *  only the list, strip and push; map pins and circles still draw at every distance (Saxon S7). Unknown P and no route = shown
 *  (never hide on missing data). */
object LocalReach {
    var localRouteBufM = 100.0; set(v) { field = v; Tunables.warnRange("localRouteBufM", v, 30.0, 300.0) }
    var localNearMi = 0.5; set(v) { field = v; Tunables.warnRange("localNearMi", v, 0.1, 2.0) }
    fun onRoute(at: LatLon, route: List<LatLon>?, me: LatLon?, bufM: Double = localRouteBufM): Boolean {
        val r = RouteAhead.remaining(route, me) ?: return false
        return RouteAhead.distM(at, r) <= bufM }
    fun nearby(at: LatLon, me: LatLon?) = me != null && haversineKm(me, at) * Us.MI_PER_KM <= localNearMi
    fun inReach(at: LatLon, me: LatLon?, route: List<LatLon>?): Boolean {
        if (me == null && route.isNullOrEmpty()) return true
        return onRoute(at, route, me) || nearby(at, me) }
    fun reset() { localRouteBufM = 100.0; localNearMi = 0.5 }
}

/** The part of the route still ahead of P (cut at P's nearest segment), and point-to-polyline distance in meters. */
object RouteAhead {
    fun remaining(route: List<LatLon>?, me: LatLon?): List<LatLon>? {
        if (route.isNullOrEmpty()) return null
        if (me == null || route.size < 2) return route
        val i = (0 until route.size - 1).minBy { HotspotFilter.distToSegmentKm(me, route[it], route[it + 1]) }
        return listOf(me) + route.subList(i + 1, route.size) }
    fun distM(p: LatLon, path: List<LatLon>): Double = when (path.size) { 0 -> Double.MAX_VALUE; 1 -> haversineKm(p, path[0]) * 1000
        else -> (0 until path.size - 1).minOf { HotspotFilter.distToSegmentKm(p, path[it], path[it + 1]) } * 1000 }
}

/** S6: the in-app list split. Covering rows go to the main section; an Other-areas row that is in the Lethal set is a visible
 *  row (never count-only); every other Other-areas row only adds to the collapsed count. */
object AlertListView {
    data class Split(val main: List<OfficialAlertEngine.Row>, val otherVisible: List<OfficialAlertEngine.Row>, val otherCount: Int)
    fun split(rows: List<OfficialAlertEngine.Row>): Split {
        val live = rows.filter { it.item.cap?.easCode != "EAT" }            // EAT never shows; it only clears
        val (main, other) = live.partition { it.where.covers }
        val (vis, cnt) = other.partition { it.item.cap?.lethal == true }
        return Split(main, vis, cnt.size) }
}
