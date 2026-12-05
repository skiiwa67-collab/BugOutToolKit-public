package com.skiiwa.bugout

/*
 * HARD RULE (Chris 2026-10-14 7:32 AM CT, refined 7:33; 0.6.25 header refresh): push alerts.
 *  - Officials UP: crowd-only never pushes (map/list only, "Ground reports, not confirmed"), unless the 9:07 high-threat
 *    in-path override fires (treeOverride + crowdOverrideWhileOfficialsUp).
 *  - Officials DOWN (grid-down: app-wide FeedMode OR, with gridDownScope PER_AREA, the recipient's area flagged suspect; GridDownArea): crowd can push when 2 independent groups and C >= 0.75 - eps, or a tree solo-push.
 *  - The gate is re-checked at SEND time AND on every flush: held items that still can't push stay queued (e.g. waiting
 *    for officials to go down), and items that become ineligible are dropped.
 *  - Hospital/911 (0.6.32): crowd-only hospital or 911 needs CyberSettings.criticalMinIndependentGroups (3) independent groups for
 *    WARNING; applied officials-up only by default (CyberSettings.criticalGroupsBarMode; BOTH_MODES is a user choice that warns).
 *  - Sources: OFFICIAL, VERIFIED_OFFICIAL, CROWD and DEVICE_PROBE (this phone's own failed probe; corroborates crowd when
 *    CyberSettings.deviceProbeCorroborates).
 * Fixed rules (not settings): every push goes through [AlertNotifier]; crowd-only never pushes while officials are up except the
 * override; hospital diversion never pushes; re-check at send and flush. Settings that shape the gate (all warn, never clamp):
 * crowdOverrideWhileOfficialsUp, gridDownScope, criticalGroupsBarMode, criticalMinIndependentGroups, deviceProbeCorroborates,
 * AlertParams.gridDownMinIndependent / gridDownTopC. (Header refreshed 0.6.34.)
 */
enum class SourceKind { OFFICIAL, VERIFIED_OFFICIAL, CROWD, /** 0.6.27 SK1-c2: this phone's own failed service probe. */ DEVICE_PROBE }
/** crowd = the fused crowd result behind this decision (null when there is none). */
data class AlertDecision(val level: AlertLevel, val text: String, val sources: Set<SourceKind>, val crowd: AlertThresholds.Fused? = null,
                         /** Hospital status (diversion) is map/feed info: never a crowd push, in any mode (tinkabot §5.4, N7 open). */
                         val hospitalStatus: Boolean = false,
                         /** 0.6.22 AlertLogicTree: single trusted report + life-threatening severity (THRESH-3). Honoured ONLY in grid-down for crowd sources. */
                         val treeSoloPush: Boolean = false,
                         /** 0.6.23 (Chris RULED 9:07 CT, default ON): high-threat in-path crowd override while officials are up; honoured only if AlertTreeParams.crowdOverrideWhileOfficialsUp. */
                         val treeOverride: Boolean = false,
                         /** 0.6.92: official alert notification spec (tag, title, body, BigText); null = legacy title. */
                         val notif: NotifSpec? = null)

object PushGate {
    const val CROWD_LABEL = "Ground reports, not confirmed"
    const val GRID_DOWN_LABEL = "Ground reports, officials offline"
    fun hasOfficial(s: Set<SourceKind>) = SourceKind.OFFICIAL in s || SourceKind.VERIFIED_OFFICIAL in s
    /** Answer 4 in grid-down only: at least 2 independent groups and C >= gridDownTopC - eps. A single upgraded report is not enough to push. */
    fun crowdMeetsGridDown(f: AlertThresholds.Fused?): Boolean = f != null && f.groups >= AlertParams.gridDownMinIndependent &&
        f.c >= AlertParams.gridDownTopC - AlertParams.boundaryEps
    /** D68: hospital-diversion status (official or crowd) never pushes; it only shows on the map. */
    /** SK1-c2: crowd + this phone's own failed probe = corroborated (CyberSettings.deviceProbeCorroborates). */
    fun probeCorroborated(s: Set<SourceKind>) = CyberSettings.deviceProbeCorroborates && SourceKind.DEVICE_PROBE in s && SourceKind.CROWD in s
    fun mayPush(d: AlertDecision, officialsDown: Boolean): Boolean = !d.hospitalStatus && (hasOfficial(d.sources) || probeCorroborated(d.sources) || (officialsDown && (crowdMeetsGridDown(d.crowd) || d.treeSoloPush)) ||
        (d.treeOverride && AlertTreeParams.crowdOverrideWhileOfficialsUp))
    fun displayLabel(d: AlertDecision, officialsDown: Boolean) = when { hasOfficial(d.sources) -> d.text
        officialsDown -> "${d.text} · $GRID_DOWN_LABEL"; else -> "${d.text} · $CROWD_LABEL" }
    /** Verified official = LOCAL or above with tier-1 verification. */
    fun kindOf(level: AuthLevel?, v: Verification): SourceKind =
        if (level != null && level.level >= AuthLevel.LOCAL.level && v == Verification.TIER1) SourceKind.VERIFIED_OFFICIAL else SourceKind.CROWD
}

/** The only path to a push (constructed by AlertHub / AppAlerts). [officialsDown] is read at send time: FeedMode.officialsDown(), app-wide. */
class AlertNotifier(private val officialsDown: () -> Boolean, private val sink: (AlertDecision) -> Unit) {
    private val pending = mutableListOf<AlertDecision>()
    fun push(d: AlertDecision, down: Boolean = officialsDown()): Boolean { if (!PushGate.mayPush(d, down)) return false; sink(d); return true }
    /** Queue (e.g. waiting for the screen/radio); the gate is checked again when flushed. */
    fun enqueue(d: AlertDecision) { pending += d }
    /** 0.6.25: re-check every held item; keep ones that still can't push (e.g. waiting for officials to go down). */
    fun flush(): Int { val keep = mutableListOf<AlertDecision>(); var n = 0
        for (d in pending) if (push(d)) n++ else if (PushGate.mayPush(d, true) || PushGate.hasOfficial(d.sources) || d.treeOverride) keep += d
        // keep only decisions that could ever push under some officialsDown state; hospital / pure-crowd-while-up-without-override are dropped
        pending.clear(); pending += keep; return n }
}
