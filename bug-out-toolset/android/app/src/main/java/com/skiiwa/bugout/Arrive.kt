package com.skiiwa.bugout

/**
 * 0.6.90 #3 (Chris drive test: nav kept going at 0 ft, and past the stop it rerouted back). Arrival v1.1 on the phone
 * (freight-arrival-gate.md + freight-data/arrival/arrival.py), pure so it is unit-tested:
 *  - arrived = nearly stopped (< 5 mph, EST Yard) for [DWELL_MS] within R (50 m, Yard: fixed until the P0 GPS fix) of the
 *    destination or the route end, and never while moving away (distance grew > 5 m over 10 s AND > 25 mph, EST Yard);
 *  - once reached (inside R once), the destination is latched: no reroute back to it, a stop anywhere within [PASS_M]
 *    (Yard R cap 150 m) still counts as arrived, and driving on past [PASS_M] ends the route as passed. Never reroutes.
 *  - a fix without speed (Location.hasSpeed() false, normal when parked) uses the distance change instead of the old 99 fallback.
 * vc114 dead pin (Saxon pre-read §1/§5, E1): arrival only ARMS after the fix has been > [ARM_M] (2 x R_M) from the pin on
 *  2 consecutive distinct fixes >= [ARM_GAP_MS] apart (and, when accuracy is known, distM - accM > R_M), so a pin dropped
 *  at your feet, GPS jitter around 50 m or a raw R1 hop can never self-arrive. The route end only counts when it IS the pin
 *  (PinReach tail <= R_M): an off-road pin never "arrives" at the road end.
 * The site-polygon / gate tiers need the offline OSM pack lookup (not on the phone yet): the destination is the anchor.
 */
object Arrive {
    const val R_M = 50.0; const val PASS_M = 150.0; const val NEARLY_STOPPED_MPH = 5.0; const val DWELL_MS = 5_000L
    const val AWAY_WINDOW_MS = 10_000L; const val AWAY_MPH = 25.0; const val AWAY_GROWTH_M = 5.0
    const val TEXT = "You have arrived"; const val PASSED = "Destination passed · route ended"; const val BANNER_MS = 12_000L
    const val ARM_M = 2 * R_M; const val ARM_GAP_MS = 3_000L
    enum class Outcome { ARRIVED, PASSED }
    /** [fixMs] = the GPS fix's own time (null in tests = [tMs]); [accM] = horizontal accuracy when known. */
    data class Fix(val tMs: Long, val distM: Double, val mph: Double?, val accM: Double? = null, val fixMs: Long? = null)
    data class State(val reached: Boolean = false, val slowSince: Long? = null, val hist: List<Fix> = emptyList(), val done: Outcome? = null,
                     val armed: Boolean = false, val armFixMs: Long? = null, val lotArmed: Boolean = false, val crawlMs: Long = 0L)
    /** E1: to the pin; the route end only when it is within R_M of the pin (else an off-road pin "arrives" at the road end). */
    fun distM(at: LatLon, dest: LatLon, routeEnd: LatLon?) = minOf(haversineKm(at, dest),
        routeEnd?.takeIf { haversineKm(it, dest) * 1000 <= R_M }?.let { haversineKm(at, it) } ?: Double.MAX_VALUE) * 1000
    /** Clearly outside the zone: past ARM_M, and past R_M even at the edge of the accuracy circle. */
    fun armOk(f: Fix) = f.distM > ARM_M && (f.accM == null || f.distM - f.accM > R_M)
    /** 2 consecutive distinct qualifying fixes >= ARM_GAP_MS apart; any non-qualifying fix restarts the count. */
    fun arm(s: State, f: Fix): State { if (s.armed) return s; val t = f.fixMs ?: f.tMs
        return when { !armOk(f) -> s.copy(armFixMs = null); s.armFixMs == null -> s.copy(armFixMs = t)
            t - s.armFixMs >= ARM_GAP_MS -> s.copy(armed = true, armFixMs = null); else -> s } }
    /** Set by ArrivalWatch only while its onDone runs, so endNav() can tell a true arrival from End / X (call line is in the rose block). */
    @Volatile var arriving = false
    /** Set from App() (SideEffect): a road route exists. No arming / arrival before one (FDS fix 3, E3). */
    @Volatile var routeReady = true
    /** GPS speed when the fix has one, else the distance change since the last fix (m/s -> mph). */
    fun mph(f: Fix, prev: Fix?): Double = f.mph ?: prev?.let { p -> val dt = (f.tMs - p.tMs) / 1000.0
        if (dt > 0) Math.abs(f.distM - p.distM) / dt * 2.236936 else null } ?: 0.0
    fun movingAway(h: List<Fix>): Boolean { if (h.size < 2) return false; val now = h.last()
        val ref = h.firstOrNull { it.tMs >= now.tMs - AWAY_WINDOW_MS }?.takeIf { it !== now } ?: h[h.size - 2]
        return now.distM - ref.distM > AWAY_GROWTH_M && mph(now, h[h.size - 2]) > AWAY_MPH }
    fun step(s0: State, f: Fix): State { if (s0.done != null) return s0
        val s = arm(s0, f); if (!s.armed) return s
        val h = (s.hist + f).filter { it.tMs >= f.tMs - AWAY_WINDOW_MS - 2_000 }.ifEmpty { listOf(f) }
        val v = mph(f, s.hist.lastOrNull()); val reached = s.reached || f.distM <= R_M
        val slowSince = if (v < NEARLY_STOPPED_MPH) (s.slowSince ?: f.tMs) else null
        val zone = if (reached) PASS_M else R_M; val lotArmed = s.lotArmed || Fix126.lotArmOk(f.distM, f.accM)
        val crawlMs = s.hist.lastOrNull()?.let { Fix126.crawl(s.crawlMs, f.distM, v, f.tMs - it.tMs) } ?: s.crawlMs   // vc126c (4)
        val done = when {
            slowSince != null && f.distM <= zone && f.tMs - slowSince >= DWELL_MS && !movingAway(h) -> Outcome.ARRIVED
            lotArmed && Fix126.lotArrived(f.distM, slowSince, f.tMs, crawlMs) && !movingAway(h) -> Outcome.ARRIVED   // vc126 #1 lot / campus (vc126b A1: only after driving in from > LOT_M)
            reached && f.distM > PASS_M -> Outcome.PASSED
            else -> null }
        return State(reached, slowSince, h, done, armed = true, lotArmed = lotArmed, crawlMs = crawlMs) }
    /** Off-route never reroutes to a reached / passed destination. */
    fun holdsRoute(s: State) = s.reached || s.done != null
}

/** vc114 (Saxon §4 / E2): which endNav() keeps the pin (held). A true arrival / pass at MY PIN, or the Semi Hazmat
 *  cold-start end. End / X, PiP end, preview Cancel and every other destination still clear it (vc111 / AT3.13). */
object PinKeep { fun keep(forced: Boolean, arriving: Boolean, label: String) = forced || (arriving && label == "MY PIN") }

/** 0.6.90 #3: steps [Arrive] on every fix and once a second (a parked phone may send no new fix), and on arrival says
 *  "You have arrived" (voice on) before [onDone] ends the route. Kept out of App() (JVM method size).
 *  vc114 F4: a real 1 s loop (nowMs ticks every 30 s / 120 s, so the old key stepped every 30 s). [nowMs] stays in the
 *  signature so the call line in the rose block is byte-identical. */
@androidx.compose.runtime.Composable
fun ArrivalWatch(active: Boolean, dest: LatLon?, fix: GpsFix?, @Suppress("UNUSED_PARAMETER") nowMs: Long, mph: Double?, routeEnd: LatLon?, s: Arrive.State,
                 onState: (Arrive.State) -> Unit, onDone: (Arrive.Outcome) -> Unit) {
    val cur = androidx.compose.runtime.rememberUpdatedState(ArriveIn(fix, mph, routeEnd, s, onState, onDone))
    androidx.compose.runtime.LaunchedEffect(active, dest) { if (!active || dest == null) return@LaunchedEffect
        while (true) { val i = cur.value; val f = i.fix
            if (f != null && i.s.done == null && Arrive.routeReady) {
                val n = Arrive.step(i.s, Arrive.Fix(System.currentTimeMillis(), Arrive.distM(f.at, dest, i.routeEnd),
                    i.mph ?: f.speedMps?.let { it * 2.236936 }, f.accM, f.timeMs)); i.onState(n)
                n.done?.let { o -> BLog.i("BugOutNav") { "arrival: $o" }; if (o == Arrive.Outcome.ARRIVED) { NavVoice.farewell(Arrive.TEXT); Visits123.arrived(dest, System.currentTimeMillis()) }   // vc123 Q-1 (a)
                    Arrive.arriving = true; try { i.onDone(o) } finally { Arrive.arriving = false }; return@LaunchedEffect } }
            kotlinx.coroutines.delay(1_000) } }
}
private class ArriveIn(val fix: GpsFix?, val mph: Double?, val routeEnd: LatLon?, val s: Arrive.State,
                       val onState: (Arrive.State) -> Unit, val onDone: (Arrive.Outcome) -> Unit)
