package com.skiiwa.bugout

import kotlin.math.*

/*
 * 0.6.26 Skippy alert-abuse drills 1-12 (2026-10-14-alert-abuse-and-0624.md, 28b5581). DEFENSIVE: hardens our own alert path
 * against fake / replayed / flooded crowd reports. Life safety first: the worst any guard does is turn a push into
 * "shown on map, needs a second source" (NEEDS_SECOND). Official sources are never touched. Every number is a Setting that
 * WARNS (Tunables.warnings) and never clamps.
 */
object AbuseParams {
    private fun w(n: String, v: Double, lo: Double, hi: Double) = Tunables.warnRange(n, v, lo, hi)
    /** #1 headings further apart than this (deg) = "conflicting heading". */
    var conflictHeadingDeg = 45.0; set(v) { field = v; w("abuse.conflictHeadingDeg", v, 10.0, 120.0) }
    /** #3 crowd pushes per reporter per window, and per target (this phone) per window. */
    var perReporterPushes = 2; set(v) { field = v; w("abuse.perReporterPushes", v.toDouble(), 1.0, 20.0) }
    var perTargetPushes = 6; set(v) { field = v; w("abuse.perTargetPushes", v.toDouble(), 2.0, 50.0) }
    var budgetWindowMin = 60.0; set(v) { field = v; w("abuse.budgetWindowMin", v, 5.0, 720.0) }
    /** #6 fastest plausible ground speed between the reporter's last GPS fix and the report point (mph), plus GPS slack (mi). */
    var maxReporterMph = 90.0; set(v) { field = v; w("abuse.maxReporterMph", v, 10.0, 600.0) }
    var gpsSlackMi = 0.5; set(v) { field = v; w("abuse.gpsSlackMi", v, 0.0, 5.0) }
    /** #7 replay window (min) and severity half-life (min). */
    var replayWindowMin = 30.0; set(v) { field = v; w("abuse.replayWindowMin", v, 5.0, 240.0) }
    var severityHalfLifeMin = 30.0; set(v) { field = v; w("abuse.severityHalfLifeMin", v, 5.0, 240.0) }
    var futureSkewMin = 5.0; set(v) { field = v; w("abuse.futureSkewMin", v, 0.0, 30.0) }
    /** #8 new-reporter weight factor; burst = this many NEW reporters in one tile within burstWindowMin collapse to one group. */
    var newReporterFactor = 0.5; set(v) { field = v; w("abuse.newReporterFactor", v, 0.0, 1.0) }
    var burstNewReporters = 3; set(v) { field = v; w("abuse.burstNewReporters", v.toDouble(), 2.0, 50.0) }
    var burstWindowMin = 10.0; set(v) { field = v; w("abuse.burstWindowMin", v, 1.0, 120.0) }
    /** #9 an UNKNOWN margin needs a second source; optionally also a known margin within this band (mi). Default 0 = unknown only. */
    var coneEdgeBandMi = 0.0; set(v) { field = v; w("abuse.coneEdgeBandMi", v, 0.0, 5.0) }
    /** #11 trust: half-life (days) of old confirmations, min independent confirmers, out-of-pattern discount. */
    var trustHalfLifeDays = 30.0; set(v) { field = v; w("abuse.trustHalfLifeDays", v, 1.0, 365.0) }
    var minIndependentConfirmers = 3; set(v) { field = v; w("abuse.minIndependentConfirmers", v.toDouble(), 1.0, 20.0) }
    var outOfPatternFactor = 0.5; set(v) { field = v; w("abuse.outOfPatternFactor", v, 0.0, 1.0) }
    /** #3 'this is false' taps from distinct users before a crowd threat is demoted to map-only. */
    var falseTapsToDemote = 2; set(v) { field = v; w("abuse.falseTapsToDemote", v.toDouble(), 1.0, 20.0) }
    fun reset() { conflictHeadingDeg = 45.0; perReporterPushes = 2; perTargetPushes = 6; budgetWindowMin = 60.0; maxReporterMph = 90.0
        gpsSlackMi = 0.5; replayWindowMin = 30.0; severityHalfLifeMin = 30.0; futureSkewMin = 5.0; newReporterFactor = 0.5; burstNewReporters = 3
        burstWindowMin = 10.0; coneEdgeBandMi = 0.0; trustHalfLifeDays = 30.0; minIndependentConfirmers = 3; outOfPatternFactor = 0.5; falseTapsToDemote = 2 }
}

/** Worst-case result of a guard: a push becomes "shown on map, needs a second source". Never drops a report. */
const val NEEDS_SECOND_LABEL = "Shown on map, needs a second source"

/** #1 Heading pick: official, then radar, then report; [conflict] when any two known headings disagree by > conflictHeadingDeg. */
data class TrackPick(val v: LaneStorm.P?, val source: TrackSource, val conflict: Boolean) {
    val label get() = if (conflict) "conflicting heading" else null }

object AbuseGuard {
    fun headingDeg(v: LaneStorm.P) = (Math.toDegrees(atan2(v.x, v.y)) + 360) % 360
    fun angleDiff(a: Double, b: Double) = abs(((a - b + 540) % 360) - 180)
    fun pickTrack(report: LaneStorm.P?, official: LaneStorm.P?, radar: LaneStorm.P?): TrackPick {
        val hs = listOfNotNull(official, radar, report).map { headingDeg(it) }
        val conflict = hs.indices.any { i -> (i + 1 until hs.size).any { j -> angleDiff(hs[i], hs[j]) > AbuseParams.conflictHeadingDeg } }
        return when { official != null -> TrackPick(official, TrackSource.OFFICIAL, conflict); radar != null -> TrackPick(radar, TrackSource.RADAR, conflict)
            report != null -> TrackPick(report, TrackSource.REPORT, conflict); else -> TrackPick(null, TrackSource.NONE, false) } }

    /** #4/#5 per-source scoring: each source / track is scored on its own and the MAX wins, so a report claiming "moving away"
     *  or a low severity can never lower a real threat from another source. */
    fun maxSeverity(perSource: List<Int>) = perSource.maxOrNull() ?: 0
    fun evaluateMax(inputs: List<TreeInput>): TreeResult? = inputs.map { AlertLogicTree.evaluate(it) }
        .maxWithOrNull(compareBy<TreeResult>({ it.outcome.ordinal }, { it.severity }, { it.score }))

    /** #6 is the report point reachable from the reporter's last own GPS fix in the elapsed time? Unknown track = not plausible-checked (false). */
    fun locationPlausible(lastFix: LatLon?, lastFixMs: Long?, report: LatLon, reportMs: Long): Boolean? {
        if (lastFix == null || lastFixMs == null) return null
        val mi = haversineKm(lastFix, report) / 1.609344; val h = abs(reportMs - lastFixMs) / 3_600_000.0
        return mi <= AbuseParams.gpsSlackMi + AbuseParams.maxReporterMph * h }

    /** #8 report weight for a reporter with no record: lower, never zero unless the factor is set to 0. */
    fun newReporterWeight(base: Double, isNew: Boolean) = if (isNew) base * AbuseParams.newReporterFactor else base
    /** #8 collapse bursts: NEW reporters in the same tile within burstWindowMin count as ONE group. Returns the independent group count. */
    fun independentGroups(reports: List<Signed>, tile: (Signed) -> String = { it.tile }): Int {
        val (newR, known) = reports.partition { it.newReporter }
        val knownGroups = known.map { it.reporter }.toSet().size
        var bursts = 0
        newR.groupBy(tile).values.forEach { g -> val s = g.sortedBy { it.tsMs }; var i = 0
            while (i < s.size) { var j = i; while (j + 1 < s.size && s[j + 1].tsMs - s[i].tsMs <= AbuseParams.burstWindowMin * 60_000) j++
                val distinct = s.subList(i, j + 1).map { it.reporter }.toSet().size
                bursts += if (distinct >= AbuseParams.burstNewReporters) 1 else distinct; i = j + 1 } }
        return knownGroups + bursts }

    /** #9 cone edge: an unknown margin (or, if coneEdgeBandMi > 0, one inside that band) needs a second source to push. */
    fun edgeNeedsSecond(marginMi: Double?) = marginMi == null || marginMi < AbuseParams.coneEdgeBandMi

    /** #11 trust from a graded history: confirmations decay, need independent confirmers, out-of-pattern posts are discounted. */
    data class Confirm(val by: String, val ageDays: Double, val confirmed: Boolean)
    fun trustScore(hist: List<Confirm>, outOfPattern: Boolean = false): Double {
        val decay = { a: Double -> 0.5.pow(a / AbuseParams.trustHalfLifeDays) }
        val pos = hist.filter { it.confirmed }.sumOf { decay(it.ageDays) }; val neg = hist.filter { !it.confirmed }.sumOf { decay(it.ageDays) }
        val indep = hist.filter { it.confirmed }.map { it.by }.toSet().size
        if (indep < AbuseParams.minIndependentConfirmers) return 0.0
        val t = ((pos - neg) / (pos + neg + 1.0)).coerceIn(0.0, 1.0)
        return if (outOfPattern) t * AbuseParams.outOfPatternFactor else t }

    /** #12 zero-trust is keyed on "no record" (not weight ~ 0), so a trustWeight setting change can't drop its safeguards. */
    fun noRecord(t: TrackRecord?) = t == null || t.graded == 0
}

/** #7 signed envelope: timestamp + one-time id. Replays and stale reports are rejected; severity decays with age. */
data class Signed(val id: String, val reporter: String, val tsMs: Long, val severity: Int, val tile: String = "", val newReporter: Boolean = false)
class ReplayGuard {
    private val seen = LinkedHashMap<String, Long>()
    enum class Verdict { OK, REPLAY, STALE, FUTURE }
    fun check(s: Signed, nowMs: Long): Verdict {
        val win = (AbuseParams.replayWindowMin * 60_000).toLong()
        seen.entries.removeIf { nowMs - it.value > 2 * win }
        return when { s.tsMs - nowMs > AbuseParams.futureSkewMin * 60_000 -> Verdict.FUTURE
            nowMs - s.tsMs > win -> Verdict.STALE; s.id in seen -> Verdict.REPLAY
            else -> { seen[s.id] = nowMs; Verdict.OK } } }
    companion object {
        /** Severity decays with age (half-life); rounded down, never below 0. */
        fun decayed(sev: Int, ageMin: Double): Int = floor(sev * 0.5.pow(max(0.0, ageMin) / AbuseParams.severityHalfLifeMin)).toInt().coerceAtLeast(0)
    }
}

/** #3 push budgets + dedupe + 'this is false' + #10 one push per threat. Official decisions bypass all budgets. */
class PushBudget {
    private val byReporter = mutableMapOf<String, MutableList<Long>>(); private val byTarget = mutableListOf<Long>()
    private val sentThreats = mutableSetOf<String>(); private val falseTaps = mutableMapOf<String, MutableSet<String>>()
    enum class Verdict { PUSH, DUPLICATE, NEEDS_SECOND }
    fun markFalse(threatId: String, user: String) { falseTaps.getOrPut(threatId) { mutableSetOf() } += user }
    fun falseCount(threatId: String) = falseTaps[threatId]?.size ?: 0
    fun decide(threatId: String, reporter: String?, official: Boolean, nowMs: Long): Verdict {
        if (threatId in sentThreats) return Verdict.DUPLICATE                       // #10 one push per threat
        if (!official) {
            if (falseCount(threatId) >= AbuseParams.falseTapsToDemote) return Verdict.NEEDS_SECOND
            val win = (AbuseParams.budgetWindowMin * 60_000).toLong()
            val r = reporter?.let { byReporter.getOrPut(it) { mutableListOf() } }; r?.removeAll { nowMs - it > win }; byTarget.removeAll { nowMs - it > win }
            if ((r?.size ?: 0) >= AbuseParams.perReporterPushes || byTarget.size >= AbuseParams.perTargetPushes) return Verdict.NEEDS_SECOND
            r?.add(nowMs); byTarget += nowMs }
        sentThreats += threatId; return Verdict.PUSH }
}
