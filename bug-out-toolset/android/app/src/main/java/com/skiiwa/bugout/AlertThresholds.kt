package com.skiiwa.bugout

/*
 * 0.6.15 LANE tinkabot: answers 4-7 (Chris 2026-10-14, Q68). Spec: bugout-sec/SPEC-alert-thresholds-tinkabot.md + LANE-tinkabot-0.6.15.md.
 * Every number is a Setting: out-of-range values are kept and warned (Tunables.warnRange), never clamped.
 * NOT coded (open for Chris): N1 (OR vs AND separation: switch below, default OR, PENDING), N2 (stay-put margin = 0, LaneStorm),
 * N3 (merge individual + family; AuthLevel maps both to FAMILY for now).
 */
object AlertParams {
    var gridDownTopC = 0.75; var boundaryEps = 0.001; var gridDownMinIndependent = 2
    var normalTopC = 0.85; var watchC = 0.5; var possibleC = 0.2
    var exitHysteresisC = 0.10; var exitHoldMin = 10.0
    var defaultWeight = 0.5
    var burstNewKeys = 5; var burstWindowMin = 3.0
    var indepMinMi = 0.3; var indepMinGapSec = 120.0
    /** N1 PENDING Chris: false = separated in space OR time (default), true = both. */
    var indepRequireBoth = false
    var trackMinGraded = 5; var trackMinRate = 0.8; var trackWeight = 0.75
    var photoWeight = 0.5; var photoMaxGapMin = 3.0; var photoBearingTolDeg = 30.0
    var stillActivePromptH = 6.0; var stillActivePromptGridDownH = 12.0; var promptSnoozeH = 2.0
    /** D60: an unanswered 'still active?' prompt is asked again every this many hours (warns outside 1-24, never clamps). */
    var stillActiveRepromptH = 6.0
    fun check() { Tunables.warnRange("gridDownTopC", gridDownTopC, 0.5, 0.95); Tunables.warnRange("normalTopC", normalTopC, 0.6, 0.99)
        Tunables.warnRange("gridDownMinIndependent", gridDownMinIndependent.toDouble(), 2.0, 5.0); Tunables.warnRange("stillActivePromptH", stillActivePromptH, 1.0, 24.0)
        Tunables.warnRange("stillActiveRepromptH", stillActiveRepromptH, 1.0, 24.0) }
}

enum class AlertMode { NORMAL, GRID_DOWN }
enum class AlertLevel { NONE, POSSIBLE, WATCH, TOP }

data class Provenance(val originSigner: String, val originReportId: String, val repostOf: String? = null, val hopSigners: List<String> = emptyList())
data class PhotoEvidence(val takenMs: Long, val bearingDeg: Double?, val onDeviceCapture: Boolean)
data class TrackRecord(val confirmed: Int, val refuted: Int) { val graded get() = confirmed + refuted }
data class GroundReport(val id: String, val deviceKey: String, val personId: String?, val at: LatLon, val timeMs: Long,
                        val bearingDeg: Double? = null, val photo: PhotoEvidence? = null, val provenance: Provenance,
                        /** First time this device key was seen (for the burst rule). */
                        val keyFirstSeenMs: Long = 0L)

/** HARD RULE (Chris 7:32 AM): levels here are DISPLAY only (map, badges, level, "Ground reports, not confirmed"). Crowd-only levels never
 *  push; every push goes through AlertNotifier/PushGate, which requires an official or verified-official source. */
object AlertThresholds {
    const val SINGLE_LABEL = "Possible – 1 ground report"
    private fun mi(a: LatLon, b: LatLon) = haversineKm(a, b) * Us.MI_PER_KM

    /** Burst rule: keys first seen in one window of >= burstNewKeys within burstWindowMin collapse to one source. */
    fun burstClusters(rs: List<GroundReport>): Map<String, Int> {
        val keys = rs.distinctBy { it.deviceKey }.sortedBy { it.keyFirstSeenMs }; val out = mutableMapOf<String, Int>(); var c = 0
        val w = (AlertParams.burstWindowMin * 60_000).toLong()
        keys.forEach { k -> val inWin = keys.filter { kotlin.math.abs(it.keyFirstSeenMs - k.keyFirstSeenMs) <= w }
            if (inWin.size >= AlertParams.burstNewKeys && k.deviceKey !in out) { c++; inWin.forEach { out.putIfAbsent(it.deviceKey, c) } } }
        return out }

    fun independent(a: GroundReport, b: GroundReport, bursts: Map<String, Int> = emptyMap()): Boolean {
        if (a.deviceKey == b.deviceKey) return false
        if (a.personId != null && a.personId == b.personId) return false
        if (bursts[a.deviceKey] != null && bursts[a.deviceKey] == bursts[b.deviceKey]) return false
        val pa = a.provenance; val pb = b.provenance
        if (pa.originReportId == pb.originReportId || pa.repostOf == b.id || pb.repostOf == a.id) return false
        if (pa.originSigner in pb.hopSigners || pb.originSigner in pa.hopSigners || pa.originSigner == pb.originSigner) return false
        val space = mi(a.at, b.at) >= AlertParams.indepMinMi
        val time = kotlin.math.abs(a.timeMs - b.timeMs) / 1000.0 >= AlertParams.indepMinGapSec
        return if (AlertParams.indepRequireBoth) space && time else space || time }

    /** Union-find over "not independent". Each group counts once. */
    fun groups(rs: List<GroundReport>): List<List<GroundReport>> {
        val p = IntArray(rs.size) { it }; fun f(i: Int): Int = if (p[i] == i) i else f(p[i]).also { p[i] = it }
        val b = burstClusters(rs)
        for (i in rs.indices) for (j in i + 1 until rs.size) if (!independent(rs[i], rs[j], b)) p[f(i)] = f(j)
        return rs.indices.groupBy { f(it) }.values.map { g -> g.map { rs[it] } } }

    fun strongTrack(t: TrackRecord?): Boolean = t != null && t.graded >= AlertParams.trackMinGraded &&
        (t.confirmed + 1.0) / (t.graded + 2.0) >= AlertParams.trackMinRate
    fun photoMatches(r: GroundReport): Boolean { val ph = r.photo ?: return false
        val gapOk = kotlin.math.abs(r.timeMs - ph.takenMs) <= AlertParams.photoMaxGapMin * 60_000
        val brOk = r.bearingDeg == null || ph.bearingDeg == null || kotlin.math.abs(((r.bearingDeg - ph.bearingDeg + 540) % 360) - 180) <= AlertParams.photoBearingTolDeg
        return ph.onDeviceCapture && gapOk && brOk }
    /** Report weight: default 0.5; strong track record -> trackWeight; matching photo -> 1-(1-w)(1-photoWeight). Max of the two. */
    fun weight(r: GroundReport, t: TrackRecord?): Double {
        val base = AlertParams.defaultWeight
        val track = if (strongTrack(t)) AlertParams.trackWeight else base
        val photo = if (photoMatches(r)) 1 - (1 - base) * (1 - AlertParams.photoWeight) else base
        return maxOf(track, photo) }
    data class Fused(val c: Double, val groups: Int, val upgraded: Boolean)
    fun fuse(rs: List<GroundReport>, tr: (String) -> TrackRecord? = { null }): Fused {
        val gs = groups(rs); val ws = gs.map { g -> g.maxOf { weight(it, tr(it.deviceKey)) } }
        return Fused(1 - ws.fold(1.0) { acc, w -> acc * (1 - w) }, gs.size, ws.any { it > AlertParams.defaultWeight }) }

    /** Entry level. Grid-down TOP: C >= 0.75 - eps with 2 independent, or one upgraded report reaching it alone (answer 5). */
    fun level(f: Fused, mode: AlertMode): AlertLevel {
        val e = AlertParams.boundaryEps
        val top = if (mode == AlertMode.GRID_DOWN) f.c >= AlertParams.gridDownTopC - e && (f.groups >= AlertParams.gridDownMinIndependent || f.upgraded)
                  else f.c >= AlertParams.normalTopC - e
        return when { top -> AlertLevel.TOP; f.c >= AlertParams.watchC - e -> AlertLevel.WATCH; f.c >= AlertParams.possibleC - e -> AlertLevel.POSSIBLE; else -> AlertLevel.NONE } }
    fun label(f: Fused, l: AlertLevel) = if (f.groups == 1 && l != AlertLevel.TOP) SINGLE_LABEL else l.name

    /** Hysteresis: drop one level only after C stays below (level threshold - 0.10) for 10 min. */
    class Hold { var level = AlertLevel.NONE; private var belowSince: Long? = null
        private fun threshold(l: AlertLevel, m: AlertMode) = when (l) { AlertLevel.TOP -> if (m == AlertMode.GRID_DOWN) AlertParams.gridDownTopC else AlertParams.normalTopC
            AlertLevel.WATCH -> AlertParams.watchC; AlertLevel.POSSIBLE -> AlertParams.possibleC; AlertLevel.NONE -> 0.0 }
        fun update(f: Fused, m: AlertMode, nowMs: Long): AlertLevel { val entry = level(f, m)
            if (entry >= level) { level = entry; belowSince = null; return level }
            if (f.c < threshold(level, m) - AlertParams.exitHysteresisC) { val s = belowSince ?: nowMs.also { belowSince = it }
                if (nowMs - s >= AlertParams.exitHoldMin * 60_000) { level = AlertLevel.entries[level.ordinal - 1]; belowSince = null } } else belowSince = null
            return level } }

    /** Answer 6: unknown cause shows both paths, more protective first (protectiveness supplied by the rule pack). */
    fun <T> orderPaths(paths: List<T>, protectiveness: (T) -> Double): List<T> = paths.sortedByDescending(protectiveness)
}

/** Answer 7: attack alert is open-ended. No timeout transition exists; the prompt never ends the alert. */
enum class AttackState { ACTIVE, PROMPTING, DISMISSED, ENDED_ALLCLEAR }
data class AttackAlert(val state: AttackState, val lastEvidenceMs: Long, val nextPromptMs: Long, val history: List<String> = emptyList())
sealed interface AttackEvent { object Tick : AttackEvent; object StillActive : AttackEvent; object Dismiss : AttackEvent; object Later : AttackEvent
    data class AllClear(val level: AuthLevel) : AttackEvent; data class NewEvidence(val atMs: Long) : AttackEvent }
object AttackAlerts {
    fun quietMs(m: AlertMode) = ((if (m == AlertMode.GRID_DOWN) AlertParams.stillActivePromptGridDownH else AlertParams.stillActivePromptH) * 3_600_000).toLong()
    fun repromptMs() = (AlertParams.stillActiveRepromptH * 3_600_000).toLong()
    fun start(nowMs: Long, m: AlertMode) = AttackAlert(AttackState.ACTIVE, nowMs, nowMs + quietMs(m), listOf("started"))
    fun step(a: AttackAlert, ev: AttackEvent, m: AlertMode, nowMs: Long): AttackAlert = when (ev) {
        AttackEvent.Tick -> when {
            a.state == AttackState.ACTIVE && nowMs >= a.nextPromptMs -> a.copy(state = AttackState.PROMPTING, nextPromptMs = nowMs + repromptMs(), history = a.history + "prompt")
            // D60: unanswered prompt is re-asked every stillActiveRepromptH; alert stays visible.
            a.state == AttackState.PROMPTING && nowMs >= a.nextPromptMs -> a.copy(nextPromptMs = nowMs + repromptMs(), history = a.history + "prompt")
            else -> a }
        AttackEvent.StillActive -> a.copy(state = AttackState.ACTIVE, nextPromptMs = nowMs + quietMs(m), history = a.history + "user: still active")
        AttackEvent.Later -> a.copy(state = AttackState.ACTIVE, nextPromptMs = nowMs + (AlertParams.promptSnoozeH * 3_600_000).toLong(), history = a.history + "ask later")
        AttackEvent.Dismiss -> a.copy(state = AttackState.DISMISSED, history = a.history + "user dismissed")
        is AttackEvent.AllClear -> if (ev.level == AuthLevel.NATIONAL_GUARD || ev.level == AuthLevel.FEMA) a.copy(state = AttackState.ENDED_ALLCLEAR, history = a.history + "all-clear ${ev.level}")
            else a.copy(state = if (a.state == AttackState.ACTIVE) AttackState.PROMPTING else a.state, history = a.history + "reported all clear (not official)")
        is AttackEvent.NewEvidence -> if (a.state == AttackState.ENDED_ALLCLEAR) a
            else a.copy(state = AttackState.ACTIVE, lastEvidenceMs = ev.atMs, nextPromptMs = ev.atMs + quietMs(m),
                history = a.history + if (a.state == AttackState.DISMISSED) "back: new reports" else "new evidence") }
    fun visible(a: AttackAlert) = a.state == AttackState.ACTIVE || a.state == AttackState.PROMPTING
}
