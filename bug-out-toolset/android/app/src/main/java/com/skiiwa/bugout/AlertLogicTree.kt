package com.skiiwa.bugout

import kotlin.math.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 0.6.22 ALERT LOGIC TREE (Chris 9:01 CT; spec = Helios SPEC-storm-speed.md rev 3 §6b, cf15556). A visible, separate decision
 * path that runs AHEAD of PushGate:  input -> hospital? -> track (report heading, else official/radar, else none) -> cone ->
 * severity 0-5 (TTI bands, outside core -1) -> score = severity x trust (0..1) -> NO_ALERT / SHOW / PUSH_ELIGIBLE
 * -> AlertDecision -> AlertHub -> AlertNotifier -> PushGate (re-checked at send) -> AndroidAlertSink.
 *  - Severity < minAlertSev never alerts. Official -> push.
 *  - Officials UP: a crowd report never pushes alone (Chris 7:33) EXCEPT the high-threat in-path override (Chris RULED 9:07 CT,
 *    default ON): in cone + closing + severity >= highThreatMinSeverity; zero-trust reporters also need zeroTrust* settings.
 *    "Who counts as official" (soloPushMinLevelOfficialsUp), Q1-Q4 are Settings (Chris 9:16 CT), not open questions.
 *  - GRID-DOWN: trust >= trustedMin and severity >= lifeThreatSev pushes now (one report, THRESH-3); else score >= crowdScorePushMin.
 * Every number is a Setting; out-of-range values WARN (Tunables.warnings), never clamp.
 */
object AlertTreeParams {
    private fun w(n: String, v: Double, lo: Double, hi: Double) = Tunables.warnRange(n, v, lo, hi)
    var coneSpreadDeg = 30.0; set(v) { field = v; w("treeConeSpreadDeg", v, 5.0, 60.0) }
    /** TTI <= minutes -> band; beyond the last -> 1. */
    var sevBandsMin = listOf(15.0 to 5, 30.0 to 4, 60.0 to 3, 120.0 to 2); set(v) { field = v
        if (v.zipWithNext().any { (a, b) -> b.first <= a.first || b.second > a.second }) Tunables.warnings["sevBandsMin"] = "severity bands $v are not in order (kept)" else Tunables.warnings.remove("sevBandsMin") }
    var sevOutsideCoreDrop = 1; set(v) { field = v; w("treeSevOutsideCoreDrop", v.toDouble(), 0.0, 3.0) }
    var minAlertSev = 2; set(v) { field = v; w("treeMinAlertSev", v.toDouble(), 1.0, 5.0) }
    var lifeThreatSev = 4; set(v) { field = v; w("treeLifeThreatSev", v.toDouble(), 2.0, 5.0) }
    var trustedMin = 0.8; set(v) { field = v; w("treeTrustedMin", v, 0.3, 1.0) }
    var crowdScorePushMin = 3.0; set(v) { field = v; w("treeCrowdScorePushMin", v, 1.0, 5.0) }
    /** Trust 0..1 per AuthLevel.level (index 0 = unknown reporter). Officials are 1. */
    var trustWeight = listOf(0.0, 0.8, 0.9, 0.95, 1.0, 1.0); set(v) { field = v   // index 0 = no track record (Chris 9:07: trust 0)
        if (v.size != 6 || v.any { it < 0 || it > 1 } || v.zipWithNext().any { (a, b) -> b < a }) Tunables.warnings["trustWeight"] = "trustWeight $v: needs 6 values 0-1, non-decreasing (kept)" else Tunables.warnings.remove("trustWeight") }
    var provisionalFactor = 0.8; set(v) { field = v; w("treeProvisionalFactor", v, 0.1, 1.0) }
    /** Settings "who counts as official" (Chris 9:16): at/above this level with TIER1 = verified responder/official (2 = LOCAL). */
    var soloPushMinLevelOfficialsUp = AuthLevel.LOCAL.level; set(v) { field = v; w("treeSoloMinLevelUp", v.toDouble(), 2.0, 5.0) }
    /** Chris RULED 9:07 CT: ON. High-threat event (tornado, wildfire, any threat to life/property): a crowd report pushes to
     *  people in the threat's path through the Helios gate (in cone + closing + severity >= highThreatMinSeverity). */
    var crowdOverrideWhileOfficialsUp = true
    /** D51 / Chris 9:15 CT: severity 2 = shown on the map as POSSIBLE only (no notification); pushing starts here. Settings slider, persisted. */
    var pushMinSev = 3; set(v) { field = v; w("pushMinSev", v.toDouble(), 2.0, 5.0) }
    /** Chris 9:07 CT ZERO-TRUST OVERRIDE (reporter with no track record, trust 0) inside the high-threat gate. Edge values count as inside. */
    var zeroTrustMinSeverity = 4; set(v) { field = v; w("zeroTrustMinSeverity", v.toDouble(), 4.0, 5.0) }   // Helios N4: warns below 4
    /** Recipient must be at least this far inside the cone edge (mi). */
    var zeroTrustConeMarginMi = 0.0; set(v) { field = v; w("zeroTrustConeMarginMi", v, 0.0, 5.0) }
    /** Angle between the threat heading and the bearing to the recipient must be at most this. */
    var zeroTrustHeadingMaxDeg = 30.0; set(v) { field = v; w("zeroTrustHeadingMaxDeg", v, 0.0, 180.0) }
    /** Chris 9:07 CT: lets reporters with no track record in (Settings checkbox). */
    var newReporterOptIn = true
    /** Reports marked nonsense lower the record (confirmed - refuted); below this floor the reporter is blocked. */
    var reporterBlockFloor = -3; set(v) { field = v; w("reporterBlockFloor", v.toDouble(), -50.0, 0.0) }
    /** Chris 9:07 CT user setting: raises the crowd-push thresholds (severity + score). Never blocks official pushes or
     *  high-threat in-path pushes. Values at the threshold count as inside (>=). */
    var alertSensitivity = AlertSensitivity.NORMAL
    var sensitivityRaise = mutableMapOf(AlertSensitivity.HIGH to 0.0, AlertSensitivity.NORMAL to 0.0, AlertSensitivity.LOW to 1.0)
    var highThreatMinSeverity = 4; set(v) { field = v; w("highThreatMinSeverity", v.toDouble(), 4.0, 5.0) }   // Helios: warns below 4
    var noTrackRadiusMi = 2.0; set(v) { field = v; w("noTrackRadiusMi", v, 0.1, 10.0) }   // spec rev 3 (345c8af): 2 mi
    /** Helios N2 (0.6.25): cap on the severity a report with NO track can carry (the claim alone). Warns outside 1-5. */
    var noTrackMaxSev = 3; set(v) { field = v; w("noTrackMaxSev", v.toDouble(), 1.0, 5.0) }
    var lowDangerKinds = setOf("debris", "dust", "dust_photo", "litter", "minor"); set(v) { field = v; if (v.isEmpty()) Tunables.warnings["lowDangerKinds"] = "low-danger list is empty (kept)" else Tunables.warnings.remove("lowDangerKinds") }
    /** Perseus C1: WATCH level from this severity. */
    var watchLevelSev = 3; set(v) { field = v; w("watchLevelSev", v.toDouble(), 2.0, 5.0) }
    /** Perseus C3. */
    var officialTrust = 1.0; set(v) { field = v; w("officialTrust", v, 0.5, 1.0) }
    /** Q3 setting. Helios N1 (0.6.25): default KINDS (hazard list), so severity alone never counts as high-threat. */
    var highThreatBy = HighThreatBy.KINDS
    var highThreatKinds = setOf("tornado", "fire", "wildfire", "active_threat", "flood", "explosion", "life_threat", "property_threat")
    /** Q4: OFF = alertSensitivity never silences official or life-threatening alerts. */
    var allowDialBackSilenceCritical = false
    /** Q1 (Chris 9:16: setting, default per Perseus = PER_AREA with app-wide fallback when the area can't be determined). */
    var gridDownScope = GridDownScope.PER_AREA
    /** Q2 (Chris 9:16: setting, default per Perseus = ON): legacy A5 / incident command decodes to FEMA. */
    var a5MapsToFema = true
    fun load(p: android.content.SharedPreferences) {
        crowdOverrideWhileOfficialsUp = p.getBoolean("override", true); newReporterOptIn = p.getBoolean("newReporters", true)
        allowDialBackSilenceCritical = p.getBoolean("dialBackCritical", false); a5MapsToFema = p.getBoolean("a5Fema", true)
        alertSensitivity = runCatching { AlertSensitivity.valueOf(p.getString("sens", "NORMAL")!!) }.getOrDefault(AlertSensitivity.NORMAL)
        highThreatBy = runCatching { HighThreatBy.valueOf(p.getString("highBy", "KINDS")!!) }.getOrDefault(HighThreatBy.KINDS)
        gridDownScope = runCatching { GridDownScope.valueOf(p.getString("gdScope", "PER_AREA")!!) }.getOrDefault(GridDownScope.PER_AREA)
        soloPushMinLevelOfficialsUp = p.getInt("officialMin", AuthLevel.LOCAL.level)
        zeroTrustMinSeverity = p.getInt("ztSev", 4); zeroTrustConeMarginMi = p.getFloat("ztMargin", 0f).toDouble(); zeroTrustHeadingMaxDeg = p.getFloat("ztHead", 30f).toDouble()
        highThreatMinSeverity = p.getInt("highMin", 4); noTrackRadiusMi = p.getFloat("noTrackMi", 2f).toDouble()
        pushMinSev = p.getInt("pushMinSev", 3); noTrackMaxSev = p.getInt("noTrackMaxSev", 3) }
    fun save(p: android.content.SharedPreferences) = p.edit().putBoolean("override", crowdOverrideWhileOfficialsUp).putBoolean("newReporters", newReporterOptIn)
        .putBoolean("dialBackCritical", allowDialBackSilenceCritical).putBoolean("a5Fema", a5MapsToFema).putString("sens", alertSensitivity.name)
        .putString("highBy", highThreatBy.name).putString("gdScope", gridDownScope.name).putInt("officialMin", soloPushMinLevelOfficialsUp)
        .putInt("ztSev", zeroTrustMinSeverity).putFloat("ztMargin", zeroTrustConeMarginMi.toFloat()).putFloat("ztHead", zeroTrustHeadingMaxDeg.toFloat()).putInt("highMin", highThreatMinSeverity).putFloat("noTrackMi", noTrackRadiusMi.toFloat())
        .putInt("pushMinSev", pushMinSev).putInt("noTrackMaxSev", noTrackMaxSev).apply()
    fun reset() { coneSpreadDeg = 30.0; sevBandsMin = listOf(15.0 to 5, 30.0 to 4, 60.0 to 3, 120.0 to 2); sevOutsideCoreDrop = 1
        minAlertSev = 2; lifeThreatSev = 4; trustedMin = 0.8; crowdScorePushMin = 3.0; trustWeight = listOf(0.0, 0.8, 0.9, 0.95, 1.0, 1.0)
        watchLevelSev = 3; officialTrust = 1.0; highThreatBy = HighThreatBy.KINDS; noTrackMaxSev = 3; allowDialBackSilenceCritical = false
        highThreatKinds = setOf("tornado", "fire", "wildfire", "active_threat", "flood", "explosion", "life_threat", "property_threat"); gridDownScope = GridDownScope.PER_AREA; a5MapsToFema = true
        provisionalFactor = 0.8; soloPushMinLevelOfficialsUp = AuthLevel.LOCAL.level
        highThreatMinSeverity = 4; noTrackRadiusMi = 2.0; crowdOverrideWhileOfficialsUp = true; pushMinSev = 3
        zeroTrustMinSeverity = 4; zeroTrustConeMarginMi = 0.0; zeroTrustHeadingMaxDeg = 30.0; newReporterOptIn = true; reporterBlockFloor = -3
        alertSensitivity = AlertSensitivity.NORMAL; sensitivityRaise = mutableMapOf(AlertSensitivity.HIGH to 0.0, AlertSensitivity.NORMAL to 0.0, AlertSensitivity.LOW to 1.0); lowDangerKinds = setOf("debris", "dust", "dust_photo", "litter", "minor") }
}

enum class HighThreatBy { KINDS, SEVERITY, EITHER }
enum class GridDownScope { PER_AREA, APP_WIDE }
/** First value = least noisy (tinkabot S3 depends on the order). */
enum class AlertSensitivity { LOW, NORMAL, HIGH }

/** Chris 9:07 CT: reporter admission. Revoked, blocked (record below the floor) or a new reporter without opt-in = ignored. */
object ReporterRights {
    fun record(t: TrackRecord?) = t?.let { it.confirmed - it.refuted } ?: 0
    fun allowed(t: TrackRecord?, revoked: Boolean = false, newReporter: Boolean = false): Boolean =
        !revoked && record(t) >= AlertTreeParams.reporterBlockFloor && (!newReporter || AlertTreeParams.newReporterOptIn)
    /** A report marked nonsense: one more refuted. */
    fun markNonsense(t: TrackRecord?) = TrackRecord(t?.confirmed ?: 0, (t?.refuted ?: 0) + 1)
}

enum class StormTrack { TOWARD, AWAY, NONE }
enum class TrackSource { REPORT, OFFICIAL, RADAR, NONE }

/** §6b cone. along > 0 = ahead of the storm; coneEdgeMi = cross - edge (negative = inside the cone). */
data class ConePosition(
    val inCone: Boolean, val core: Boolean, val alongMi: Double?, val crossMi: Double?, val closingMph: Double,
    val coneEdgeMi: Double?, val ttiMin: Double?, val severity: Int, val stormTrack: StormTrack, val trackSource: TrackSource,
    val distanceMi: Double)

enum class TreeOutcome { NO_ALERT, SHOW, PUSH_ELIGIBLE }

data class TreeInput(
    val text: String,
    val hazardKind: String,
    val cone: ConePosition,
    val reporterLevel: AuthLevel?,               // null = unknown reporter
    val verification: Verification = Verification.NONE,
    val official: Boolean = false,
    val officialsUp: Boolean = true,
    val hospitalStatus: Boolean = false,
    /** Drill/report severity 1-5; used only when the recipient is in the cone (or no track + within noTrackRadiusMi). */
    val reportedSeverity: Int? = null,
    /** Trust 0..1 from the LOCAL trust store only (never from a report payload); null = from reporterLevel/verification. */
    val localTrust: Double? = null,
    /** Helios F1: no TTI but inside the watch radius -> WATCH (shown, never pushed). */
    val insideWatchRadius: Boolean = false,
    /** Chris 9:07 CT: high-threat event (tornado, wildfire, any threat to life or property). */
    val highThreat: Boolean = false,
    /** Helios N6: storm/alert id + point label key the map layer (null = fall back to text). */
    val alertId: String? = null,
    val pointLabel: String? = null,
    /** Angle between the threat heading and the bearing to the recipient (deg); null = 0 / unknown. */
    val headingOffDeg: Double? = null,
    /** How far inside the cone edge the recipient is (mi); null = from cone.coneEdgeMi. */
    val coneMarginMi: Double? = null,
    /** Perseus A6: official warning polygon covers the user; its own severity (null = lifeThreatSev) is the minimum. */
    val officialCoversUser: Boolean = false,
    val officialSeverity: Int? = null,
    /** 0.6.26 Skippy #12: reporter has NO track record (null = derive from trust ~ 0). Zero-trust safeguards key on this. */
    val noRecord: Boolean? = null,
    /** 0.6.26 Skippy #9: an independent second source backs this report. */
    val secondSource: Boolean = false,
    /** 0.6.26 Skippy #1: the heading sources disagree ('conflicting heading'). A crowd override then needs a second source. */
    val headingConflict: Boolean = false,
    /** 0.6.26 Skippy #3: local reporter key for the per-reporter push budget. */
    val reporterId: String? = null,
    /** 0.6.27 Perseus #1: recipient location, for per-area grid-down at send time (null = app-wide fallback). */
    val at: LatLon? = null,
    /** 0.6.92: the official alert's notification (tag, title, body); carried to the sink on the decision. */
    val notif: NotifSpec? = null) {
    val gridDown get() = !officialsUp
}

data class TreeResult(val severity: Int, val trust: Double, val score: Double, val outcome: TreeOutcome,
                      val override: Boolean, val branch: String, val decision: AlertDecision?)

/** Helios H2: every non-NO_ALERT tree result (supporting crowd reports, sev-2 POSSIBLE, watch-area notices) for the map / in-app list. */
object AlertMapLayer {
    /** Helios N6 (0.6.25): keyed by storm/alert id + point label, not by text, so same-named storms don't replace each other. */
    data class Item(val decision: AlertDecision, val severity: Int, val pushed: Boolean, val branch: String, val key: String = decision.text)
    val items = androidx.compose.runtime.mutableStateListOf<Item>()
    fun key(alertId: String?, point: String?, text: String) = if (alertId != null) "$alertId|${point ?: ""}" else text
    fun put(d: AlertDecision, r: TreeResult, key: String = d.text) { items.removeAll { it.key == key }; items += Item(d, r.severity, r.outcome == TreeOutcome.PUSH_ELIGIBLE, r.branch, key) }
}

object AlertLogicTree {
    /** Chris's 1-5 scale (0 = none): an identity, not a tunable (Perseus C4). */
    const val SEV_MAX = 5

    // 0.6.34 (Skippy cleanup #7): track choice is AbuseGuard.pickTrack (official, then radar, then the report's heading,
    // plus the 'conflicting heading' flag). The thin AlertLogicTree.pickTrack wrapper was removed; callers use AbuseGuard directly.

    fun band(tti: Double): Int { for ((lim, b) in AlertTreeParams.sevBandsMin) if (tti <= lim) return b; return 1 }

    /** §6b, Kotlin port of storm_speed.cone(). Points in the flat frame (mi), velocities in mph. */
    fun cone(user: LaneStorm.P, center: LaneStorm.P, stormV: LaneStorm.P?, halfWidthMi: Double, userV: LaneStorm.P = LaneStorm.P(0.0, 0.0),
             ttiMin: Double? = null, trackSource: TrackSource = if (stormV == null) TrackSource.NONE else TrackSource.REPORT): ConePosition {
        val dx = user.x - center.x; val dy = user.y - center.y; val dist = hypot(dx, dy)
        val sp = stormV?.let { hypot(it.x, it.y) } ?: 0.0
        if (stormV == null || sp < LaneStorm.approachEpsMph) return ConePosition(false, false, null, null, 0.0, null, ttiMin, 0, StormTrack.NONE, TrackSource.NONE, dist)
        val hx = stormV.x / sp; val hy = stormV.y / sp
        val along = dx * hx + dy * hy; val cross = abs(dx * hy - dy * hx); val closing = sp - (userV.x * hx + userV.y * hy)
        val edge = halfWidthMi + sin(Math.toRadians(AlertTreeParams.coneSpreadDeg)) * max(0.0, along)
        val trk = if (along > 0 && closing > 0) StormTrack.TOWARD else StormTrack.AWAY
        if (along <= 0 || closing <= 0 || cross > edge) return ConePosition(false, false, along, cross, closing, cross - edge, ttiMin, 0, trk, trackSource, dist)
        val core = cross <= halfWidthMi
        val t = ttiMin ?: (60.0 * max(0.0, along - halfWidthMi) / closing)
        var sev = band(t); if (!core) sev = max(1, sev - AlertTreeParams.sevOutsideCoreDrop)
        return ConePosition(true, core, along, cross, closing, cross - edge, t, sev, StormTrack.TOWARD, trackSource, dist) }

    fun cone(threat: LatLon, me: LatLon, towardDeg: Double?, mph: Double?, windDiameterMi: Double, ttiMin: Double? = null,
             trackSource: TrackSource = TrackSource.OFFICIAL): ConePosition {
        val p = MyPlans.toXY(threat, me)
        val v = if (towardDeg == null || mph == null) null else LaneStorm.vec(mph, towardDeg)
        return cone(p, LaneStorm.P(0.0, 0.0), v, windDiameterMi / 2, ttiMin = ttiMin, trackSource = if (v == null) TrackSource.NONE else trackSource) }

    /** Drill/label form (tinkabot schema): cone = inside|edgeInside|edgeOutside|oppositeEnd|farEnd; coneEdgeMi < 0 = inside;
     *  stormTrack = toward|away|none. Severity comes from the drill's `severity` (reportedSeverity). */
    fun coneFromLabel(cone: String?, coneEdgeMi: Double?, stormTrack: String?, distanceMi: Double = 5.0): ConePosition {
        val trk = when (stormTrack) { "away" -> StormTrack.AWAY; "none" -> StormTrack.NONE; else -> StormTrack.TOWARD }
        val src = if (trk == StormTrack.NONE) TrackSource.NONE else TrackSource.REPORT
        return when (cone) {
            "oppositeEnd" -> ConePosition(false, false, -distanceMi, 0.0, -1.0, null, null, 0, StormTrack.AWAY, src, distanceMi)
            "farEnd" -> ConePosition(false, false, distanceMi * 20, distanceMi * 20, 1.0, distanceMi * 10, null, 0, trk, src, distanceMi * 20)
            "edgeInside", "edgeOutside" -> { val e = coneEdgeMi ?: if (cone == "edgeInside") -0.1 else 0.1
                val inC = e <= 0 && trk == StormTrack.TOWARD
                ConePosition(inC, false, distanceMi, 1.0 + e, if (trk == StormTrack.TOWARD) 1.0 else -1.0, e, null, if (inC) max(1, SEV_MAX - AlertTreeParams.sevOutsideCoreDrop) else 0, trk, src, distanceMi) }
            else -> if (trk == StormTrack.NONE) ConePosition(false, false, null, null, 0.0, null, null, 0, trk, src, coneEdgeMi?.let { abs(it) } ?: 0.0)
                else { val inC = trk == StormTrack.TOWARD
                ConePosition(inC, inC, distanceMi, 0.0, if (inC) 1.0 else -1.0, -1.0, null, if (inC) SEV_MAX else 0, trk, src, distanceMi) } } }

    /** Perseus B5: trust comes from the reporter level / local trust store, never from a report payload. A local value outside
     *  0..1 is clamped (incoming data, not a setting) and flagged in Tunables.warnings["incomingTrust"]. */
    fun trust(i: TreeInput): Double {
        if (i.official) return AlertTreeParams.officialTrust
        i.localTrust?.let { v -> if (v < 0 || v > 1 || v.isNaN()) Tunables.warnings["incomingTrust"] = "trust $v outside 0-1 (clamped)"
            return if (v.isNaN()) 0.0 else v.coerceIn(0.0, 1.0) }
        val tw = AlertTreeParams.trustWeight
        if (i.reporterLevel == null || i.verification == Verification.NONE) return tw.getOrElse(0) { 0.0 }
        val b = tw.getOrElse(i.reporterLevel.level) { tw.last() }
        return if (i.verification == Verification.TIER1) b else b * AlertTreeParams.provisionalFactor }

    /** Verified responder/official at or above Settings "who counts as official" (soloPushMinLevelOfficialsUp). */
    fun verifiedTier(i: TreeInput) = i.reporterLevel != null && i.verification == Verification.TIER1 && i.reporterLevel.level >= AlertTreeParams.soloPushMinLevelOfficialsUp

    fun evaluate(i: TreeInput): TreeResult {
        val P = AlertTreeParams; val c = i.cone
        val noTrackNear = c.trackSource == TrackSource.NONE && c.distanceMi <= P.noTrackRadiusMi
        val lowKind = i.hazardKind.lowercase() in P.lowDangerKinds
        val (geoSev, why) = when {
            lowKind -> 0 to "low-danger kind"
            // Helios/Perseus A4: a reporter's claim never raises the computed (cone) severity.
            c.inCone -> minOf(i.reportedSeverity ?: c.severity, c.severity).coerceIn(0, SEV_MAX) to (if (c.core) "in cone core" else "in cone, outside core")
            // Helios N2: the claim is capped at noTrackMaxSev, and only a hazard-list report keeps it; others stay map-only.
            // coerceIn below = input sanitising of the severity scale (0..SEV_MAX), not a limit on a setting (same as CyberConfidence.value).
            noTrackNear -> (if (kindGate(i)) minOf(i.reportedSeverity ?: 0, P.noTrackMaxSev) else minOf(i.reportedSeverity ?: 0, P.pushMinSev - 1)).coerceIn(0, SEV_MAX) to "no track, within noTrackRadiusMi of report (capped)"
            c.trackSource == TrackSource.NONE -> 0 to "no track, beyond noTrackRadiusMi"
            c.alongMi != null && c.alongMi <= 0 -> 0 to "behind the threat"
            c.closingMph <= 0 -> 0 to "not closing"
            else -> 0 to "off the cone" }
        // Perseus A6: an official warning covering the user is never downgraded by cone math; its severity is the minimum.
        val offFloor = if (i.official && i.officialCoversUser) (i.officialSeverity ?: P.lifeThreatSev) else 0
        val sev = if (lowKind) 0 else maxOf(geoSev, offFloor)
        val t = trust(i); val score = sev * t
        val zeroTrust = !i.official && (i.noRecord ?: (t <= 1e-12))   // Skippy #12: "no record", not weight ~ 0
        val marginKnown = i.coneMarginMi ?: c.coneEdgeMi?.let { -it }
        val margin = marginKnown ?: 0.0
        // Heading off: the report's own value, else derived from a real track (cone along/cross); no track = unknown.
        val headingKnown = i.headingOffDeg ?: if (c.trackSource != TrackSource.NONE && c.alongMi != null && c.crossMi != null && c.alongMi > 0)
            Math.toDegrees(kotlin.math.atan2(c.crossMi, c.alongMi)) else null
        val high = highThreat(i, sev)
        val inPathGate = high && ((c.inCone && c.closingMph > 0) || noTrackNear) && sev >= P.highThreatMinSeverity
        // Helios N2: for zero-trust, unknown heading or margin is a FAIL.
        val zeroOk = !zeroTrust || (sev >= P.zeroTrustMinSeverity && marginKnown != null && marginKnown >= P.zeroTrustConeMarginMi && headingKnown != null && headingKnown <= P.zeroTrustHeadingMaxDeg)
        val critical = (i.official && sev >= P.lifeThreatSev) || sev >= P.lifeThreatSev || (inPathGate && zeroOk)
        // Q4: dial-back raises crowd thresholds; it never touches critical alerts unless allowDialBackSilenceCritical is ON.
        val raise = P.sensitivityRaise[P.alertSensitivity] ?: 0.0
        val silenced = P.allowDialBackSilenceCritical && raise > 0 && sev < P.lifeThreatSev + raise
        var override = false
        val outcome = when {
            // 0.6.92 (Saxon D1/Da Vinci): NeverHide = official covering him + Warning/Emergency or Extreme/Severe: always shows AND posts.
            // allowDialBackSilenceCritical can at most make it silent, never hide it.
            i.official && i.notif?.neverHide == true -> { if (critical && silenced) i.notif.silent = true; TreeOutcome.PUSH_ELIGIBLE }
            lowKind -> TreeOutcome.NO_ALERT                                                     // Perseus B4
            sev < P.minAlertSev -> if (i.insideWatchRadius && !i.hospitalStatus) TreeOutcome.SHOW else TreeOutcome.NO_ALERT
            i.hospitalStatus -> TreeOutcome.SHOW
            sev < P.pushMinSev -> TreeOutcome.SHOW                                              // sev 2: POSSIBLE on the map only (Helios d04f4a8)
            critical && silenced -> TreeOutcome.SHOW                                            // only when the user opted in (Q4)
            i.official || verifiedTier(i) -> TreeOutcome.PUSH_ELIGIBLE                          // A7: same in both modes
            // Skippy #9 / #1: an unknown or edge margin outside the core, or a conflicting heading, needs a second source.
            P.crowdOverrideWhileOfficialsUp && inPathGate && zeroOk && !i.secondSource && ((!c.core && !noTrackNear && AbuseGuard.edgeNeedsSecond(marginKnown)) || i.headingConflict) -> TreeOutcome.SHOW
            P.crowdOverrideWhileOfficialsUp && inPathGate && zeroOk -> { override = i.officialsUp; TreeOutcome.PUSH_ELIGIBLE }   // 9:07 + A7
            i.officialsUp -> TreeOutcome.SHOW                                                   // 7:33: crowd never alone otherwise
            zeroTrust -> TreeOutcome.SHOW
            t >= P.trustedMin && sev >= P.lifeThreatSev -> TreeOutcome.PUSH_ELIGIBLE            // A3 / THRESH-3, grid-down
            sev >= P.pushMinSev + raise && score >= P.crowdScorePushMin + raise -> TreeOutcome.PUSH_ELIGIBLE
            else -> TreeOutcome.SHOW }
        val f = { d: Double -> "%.2f".format(java.util.Locale.US, d) }
        val branch = "$why -> sev $sev x trust ${f(t)} = ${f(score)} -> ${if (i.officialsUp) "officials up" else "grid-down"}" +
            (if (override) " -> high-threat in-path override (Chris 9:07)" else "") + " -> $outcome"
        val level = when { sev >= P.lifeThreatSev -> AlertLevel.TOP; sev >= P.watchLevelSev || i.insideWatchRadius -> AlertLevel.WATCH; else -> AlertLevel.POSSIBLE }
        val dec = if (outcome == TreeOutcome.NO_ALERT) null else AlertDecision(level, i.text,
            setOf(if (i.official) SourceKind.OFFICIAL else PushGate.kindOf(i.reporterLevel, i.verification)),
            hospitalStatus = i.hospitalStatus, treeSoloPush = outcome == TreeOutcome.PUSH_ELIGIBLE, treeOverride = override, notif = i.notif)
        return TreeResult(sev, t, score, outcome, override, branch, dec) }

    fun kindGate(i: TreeInput) = i.highThreat || i.hazardKind.lowercase() in AlertTreeParams.highThreatKinds
    /** Q3 setting: what counts as high-threat. */
    fun highThreat(i: TreeInput, sev: Int): Boolean { val P = AlertTreeParams
        val byKind = i.highThreat || i.hazardKind.lowercase() in P.highThreatKinds; val bySev = sev >= P.highThreatMinSeverity
        return when (P.highThreatBy) { HighThreatBy.KINDS -> byKind; HighThreatBy.SEVERITY -> bySev; HighThreatBy.EITHER -> byKind || bySev } }

    /** Live path entry. SHOW results go to the map layer (Helios H2); PUSH_ELIGIBLE goes to the hub (PushGate has the last word).
     *  Returns true if a notification went out. Severity < pushMinSev never reaches AlertNotifier. */
    fun run(i: TreeInput, hub: AlertHub = AppAlerts.hub): Boolean {
        val r = evaluate(i); val d = r.decision ?: return false
        AlertMapLayer.put(d, r, AlertMapLayer.key(i.alertId, i.pointLabel, d.text))
        return r.outcome == TreeOutcome.PUSH_ELIGIBLE && hub.pushThreat(d, i.alertId ?: d.text, i.reporterId, i.official || verifiedTier(i), at = i.at) }
}

/** Helios N3 (0.6.25): says exactly what the toggle silences (raise LOW=1, NORMAL/HIGH=0; silenced = sev < lifeThreatSev + raise). */
const val DIALBACK_LABEL = "Let Low sensitivity quiet critical alerts: at Low, severity 4 becomes a map notice; severity 5 still pushes. Normal and High silence nothing."

/** 0.6.23 Settings screen block for the alert logic tree (Chris 9:07 + 9:16 CT). Persisted in prefs "alerttree". Warn, never clamp. */
@androidx.compose.runtime.Composable
fun AlertLogicSettings() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("alerttree", 0) }
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    fun ch(f: () -> Unit) { f(); AlertTreeParams.save(prefs); tick++ }
    val P = AlertTreeParams; tick
    @androidx.compose.runtime.Composable fun Chk(label: String, v: Boolean, set: (Boolean) -> Unit) =
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(v, { ch { set(it) } }); androidx.compose.material3.Text(label, color = Fg, fontSize = 16.sp) }
    @androidx.compose.runtime.Composable fun <T> Chips(label: String, opts: List<Pair<T, String>>, cur: T, set: (T) -> Unit) {
        androidx.compose.material3.Text(label, color = Fg, fontSize = 16.sp)
        androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            opts.forEach { (v, l) -> androidx.compose.material3.FilterChip(cur == v, { ch { set(v) } }, { androidx.compose.material3.Text(l, fontSize = 16.sp) }) } } }
    @androidx.compose.runtime.Composable fun Num(label: String, v: Double, set: (Double) -> Unit) {
        var s by androidx.compose.runtime.remember(label) { androidx.compose.runtime.mutableStateOf("%.1f".format(java.util.Locale.US, v)) }
        androidx.compose.material3.OutlinedTextField(s, { s = it; MyPlans.parseNum(it).v?.let { x -> ch { set(x) } } }, label = { androidx.compose.material3.Text(label) }, singleLine = true) }
    androidx.compose.material3.Text("Alerts", color = Fg, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    Chk("High-threat override: crowd reports push to people in the path while officials are up", P.crowdOverrideWhileOfficialsUp) { P.crowdOverrideWhileOfficialsUp = it }
    Chk("Let new reporters (no track record) in", P.newReporterOptIn) { P.newReporterOptIn = it }
    Chips("Alert sensitivity", listOf(AlertSensitivity.HIGH to "High", AlertSensitivity.NORMAL to "Normal", AlertSensitivity.LOW to "Low (fewer crowd alerts)"), P.alertSensitivity) { P.alertSensitivity = it }
    Chk(DIALBACK_LABEL, P.allowDialBackSilenceCritical) { P.allowDialBackSilenceCritical = it }
    Chips("Grid-down scope", listOf(GridDownScope.PER_AREA to "Per area (app-wide when area unknown)", GridDownScope.APP_WIDE to "App-wide"), P.gridDownScope) { P.gridDownScope = it }
    Chk("Officials flagged suspect (cyber) = grid-down for that area", CyberSettings.suspectFeedMeansGridDown) { CyberSettings.suspectFeedMeansGridDown = it }
    Chk("Old 'A5 incident command' reports count as FEMA", P.a5MapsToFema) { P.a5MapsToFema = it }
    Chips("High-threat means", listOf(HighThreatBy.KINDS to "Hazard list", HighThreatBy.SEVERITY to "Severity 4+", HighThreatBy.EITHER to "Either"), P.highThreatBy) { P.highThreatBy = it }
    Chips("Who counts as official (pushes alone)", AuthLevel.entries.filter { it.level >= 2 }.map { it.level to "${it.level}+ ${it.label.substringBefore(" (")}" }, P.soloPushMinLevelOfficialsUp) { P.soloPushMinLevelOfficialsUp = it }
    @androidx.compose.runtime.Composable fun Sl(label: String, v: Double, r: ClosedFloatingPointRange<Double>, steps: Int, set: (Double) -> Unit) {
        androidx.compose.material3.Text("$label: ${"%.1f".format(java.util.Locale.US, v)}", color = Fg, fontSize = 16.sp)
        androidx.compose.material3.Slider(v.toFloat(), { ch { set(it.toDouble()) } }, valueRange = r.start.toFloat()..r.endInclusive.toFloat(), steps = steps) }
    Sl("High-threat minimum severity (warns below 4)", P.highThreatMinSeverity.toDouble(), 1.0..5.0, 3) { P.highThreatMinSeverity = kotlin.math.round(it).toInt() }
    // 0.6.27 Perseus #5: slider covers 0-10 mi; the number field takes any value (above 10 warns, never clamps).
    Sl("No-track radius (mi)", P.noTrackRadiusMi.coerceAtMost(10.0), 0.0..10.0, 19) { P.noTrackRadiusMi = it }
    Num("No-track radius (mi, any value)", P.noTrackRadiusMi) { P.noTrackRadiusMi = it }
    Tunables.warnings["noTrackRadiusMi"]?.let { androidx.compose.material3.Text("⚠ $it", color = androidx.compose.ui.graphics.Color(0xFFFFB300), fontSize = 16.sp) }
    Sl("Push from severity (warns outside 2-5; 2 = map only)", P.pushMinSev.toDouble(), 1.0..5.0, 3) { P.pushMinSev = kotlin.math.round(it).toDouble().toInt() }
    Sl("No-track: max severity from the claim alone (warns outside 1-5)", P.noTrackMaxSev.toDouble(), 1.0..5.0, 3) { P.noTrackMaxSev = kotlin.math.round(it).toInt() }
    Num("Zero-trust: min severity (warns below 4)", P.zeroTrustMinSeverity.toDouble()) { P.zeroTrustMinSeverity = it.toInt() }
    Num("Zero-trust: min distance inside cone edge (mi)", P.zeroTrustConeMarginMi) { P.zeroTrustConeMarginMi = it }
    Num("Zero-trust: max heading off (deg)", P.zeroTrustHeadingMaxDeg) { P.zeroTrustHeadingMaxDeg = it }
}
