package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
/*
 * 0.6.26 cyber settings (PLAN-cyber-phone-side.md, tinkabot RESOLVE C1-C6, SKIPPY-CYB-1). DEFENSIVE SURVIVAL ONLY.
 * Every number is a Setting that WARNS, never clamps. Life-safety sends (SOS, 911, mesh SOS, emergency contacts, sealed
 * family, send-to-responders) are END-USER toggles, default ON, warning + audit entry when turned OFF (Chris 9:56 CT rule).
 */
enum class BelowFloorMode { FOLD, HIDE }
enum class CriticalBarMode { OFFICIALS_UP_ONLY, BOTH_MODES }
enum class ReportOrigin { CROWD, OFFICIAL, UTILITY, DEVICE_SELF_TEST }

object CyberSettings {
    private fun w(n: String, v: Double, lo: Double, hi: Double) = Tunables.warnRange(n, v, lo, hi)
    /** SKIPPY-CYB-1: officials up + crowd-only -> at most this level on the map (never a push). */
    var crowdOnlyMaxLevelOfficialsUp = LaneFeed.CyberLevel.WATCH; set(v) { field = v
        if (v == LaneFeed.CyberLevel.WARNING) Tunables.warnings["cyber.crowdOnlyMaxLevelOfficialsUp"] = "crowd-only WARNING while officials are up (kept)" else Tunables.warnings.remove("cyber.crowdOnlyMaxLevelOfficialsUp") }
    /** C6 (single source of truth, default 3 = PLAN-cyber C6 = Perseus spec at c85e7ff): hospital / 911 crowd reports need this many
     *  independent reporter GROUPS to reach WARNING. Not LaneFeed.criticalComboMinServices (a count of down services). */
    var criticalMinIndependentGroups = 3; set(v) { field = v; w("cyber.criticalMinIndependentGroups", v.toDouble(), 2.0, 20.0) }
    /** 0.6.32: where the hospital/911 bar applies. Default OFFICIALS_UP_ONLY (Helios AMBIG-5: in grid-down officials can't alert, so
     *  the bar would only delay life-safety warnings). BOTH_MODES warns (kept). Either way grid-down is never stricter. */
    var criticalGroupsBarMode = CriticalBarMode.OFFICIALS_UP_ONLY; set(v) { field = v
        if (v == CriticalBarMode.BOTH_MODES) Tunables.warnings["cyber.criticalGroupsBarMode"] = "the hospital/911 bar also applies in grid-down: life-safety warnings may come later (kept)" else Tunables.warnings.remove("cyber.criticalGroupsBarMode") }
    /** C1 */
    var dependentPairAddsCyberEvidence = false
    var childLagH = 1.0; set(v) { field = v; w("cyber.childLagH", v, 0.0, 24.0) }
    /** 0.6.31 Helios #5 (Chris: tunable): per-child lag after its parent. Power -> cell 4 h, power -> water 2 h; others use childLagH. */
    val DEFAULT_CHILD_LAG = mapOf(LaneFeed.Service.CELL to 4.0, LaneFeed.Service.WATER to 2.0)
    val childLagByChild = DEFAULT_CHILD_LAG.toMutableMap()
    fun setChildLag(child: LaneFeed.Service, h: Double) { childLagByChild[child] = h; w("cyber.childLagH.${child.name.lowercase()}", h, 0.0, 24.0) }
    fun lagFor(child: LaneFeed.Service) = childLagByChild[child] ?: childLagH
    /** 0.6.31 SKV-16 (Skippy review #3): a child reported up to this many hours BEFORE its parent still counts as the same root
     *  event (report lag). Default 0.25 h. Only the "cyber evidence" note changes; the outage level is never lowered by it. */
    var depOrderSlackH = 0.25; set(v) { field = v; w("cyber.depOrderSlackH", v, 0.0, 2.0) }
    /** C2 */
    var stackWindowH = 6.0; set(v) { field = v; w("cyber.stackWindowH", v, 4.0, 48.0) }
    /** C3 */
    var belowFloorMode = BelowFloorMode.FOLD; set(v) { field = v
        if (v == BelowFloorMode.HIDE) Tunables.warnings["cyber.belowFloorMode"] = "HIDE can hide a real outage from neighbors (kept)" else Tunables.warnings.remove("cyber.belowFloorMode") }
    var kFloor = 3; set(v) { field = v; w("privacy.kFloor", v.toDouble(), 2.0, 20.0) }
    var timeBucketMin = 10; set(v) { field = v; w("privacy.timeBucketMin", v.toDouble(), 5.0, 60.0) }
    /** 0.6.27 Perseus #1 (SPEC 742af15): officials flagged suspect -> grid-down for that area only. Default ON. */
    var suspectFeedMeansGridDown = true
    /** SK1-c2: the phone's own failed probe (DEVICE_SELF_TEST) corroborates crowd reports. Default ON. */
    var deviceProbeCorroborates = true
    /** C4 */
    var shareReportsToOfficialFeed = true
    var shareRansomScreenPhotos = false; set(v) { field = v
        if (v) Tunables.warnings["cyber.shareRansomScreenPhotos"] = "ransom-screen photos can leak account data (kept)" else Tunables.warnings.remove("cyber.shareRansomScreenPhotos") }
    fun reset() { crowdOnlyMaxLevelOfficialsUp = LaneFeed.CyberLevel.WATCH; criticalMinIndependentGroups = 3; criticalGroupsBarMode = CriticalBarMode.OFFICIALS_UP_ONLY; dependentPairAddsCyberEvidence = false
        childLagH = 1.0; childLagByChild.clear(); childLagByChild.putAll(DEFAULT_CHILD_LAG); depOrderSlackH = 0.25; stackWindowH = 6.0; belowFloorMode = BelowFloorMode.FOLD; kFloor = 3; timeBucketMin = 10; shareReportsToOfficialFeed = true; shareRansomScreenPhotos = false
        suspectFeedMeansGridDown = true; deviceProbeCorroborates = true }

    /** C2 (0.6.31 Helios #3): slides back from the LATEST failure; a service stacks when it failed within stackWindowH of it,
     *  exactly stackWindowH included. Gaps no longer chain (0 / 5 / 10 h -> {5 h, 10 h}). */
    fun stacked(failuresH: Map<LaneFeed.Service, Double>): Set<LaneFeed.Service> {
        if (failuresH.isEmpty()) return emptySet(); val latest = failuresH.values.max()
        return failuresH.filterValues { latest - it <= stackWindowH + 1e-9 }.keys }
    /** C3 privacy floor: cell shown at >= kFloor; below it FOLD into a coarser area label ("possible"), or HIDE (setting). */
    fun cellLabel(reports: Int): String? = when { reports >= kFloor -> "$reports reports"
        belowFloorMode == BelowFloorMode.FOLD -> "$reports report${if (reports == 1) "" else "s"}, possible (shown for the wider area)"; else -> null }
    /** C4: what leaves the phone on the agency feed for one cyber report. */
    data class AgencyPayload(val categories: List<String>, val photo: Boolean, val exactLocation: Boolean)
    fun agencyPayload(categories: List<String>, hasPhoto: Boolean, perReportNo: Boolean): AgencyPayload? =
        if (!shareReportsToOfficialFeed || perReportNo) null
        else AgencyPayload(categories, hasPhoto && shareRansomScreenPhotos, LifeSafety.shareExactLocationWithAgencies)
}

/** C5 fixed list (read-only): never in crowd / telemetry / agency payloads. NEVER applied to life-safety sends. */
object NeverUpload {
    val FIELDS = listOf("deviceId", "accountNumber", "screenText", "ransomText", "screenshot", "freeText")
    fun scrub(payload: Map<String, Any?>): Map<String, Any?> = payload.filterKeys { it !in FIELDS }
}

/** Life-safety toggles (PLAN §C5, Ada final names). ON = sends exact location (+ text). OFF warns + audit line; OFF is respected. */
object LifeSafety {
    private val defaults = linkedMapOf("sosSendExactLocation" to true, "text911Info" to true, "meshSosExactLocation" to true,
        "emergencyContactsExactLocation" to true, "sealedFamilySharing" to true, "sendLocationToResponders" to true, "shareExactLocationWithAgencies" to false)
    val NAMES get() = defaults.keys.toList()
    private val v = defaults.toMutableMap()
    val audit = mutableListOf<String>()
    fun default(name: String) = defaults[name]!!
    operator fun get(name: String) = v[name] ?: defaults[name]!!
    fun set(name: String, on: Boolean) { require(name in defaults); v[name] = on
        val warn = if (name == "shareExactLocationWithAgencies") on else !on
        if (warn) Tunables.warnings["life.$name"] = if (on) "$name ON: agencies get your exact location" else "$name OFF: rescuers may not find you" else Tunables.warnings.remove("life.$name")
        audit += "$name=${if (on) "ON" else "OFF"}" }
    val sosSendExactLocation get() = this["sosSendExactLocation"]; val text911Info get() = this["text911Info"]
    val meshSosExactLocation get() = this["meshSosExactLocation"]; val emergencyContactsExactLocation get() = this["emergencyContactsExactLocation"]
    val sealedFamilySharing get() = this["sealedFamilySharing"]; val sendLocationToResponders get() = this["sendLocationToResponders"]
    val shareExactLocationWithAgencies get() = this["shareExactLocationWithAgencies"]
    /** A rule-pack reload never touches user toggles (C5-T0). */
    fun onRulePackReload() {}
    fun reset() { v.clear(); v.putAll(defaults); audit.clear(); NAMES.forEach { Tunables.warnings.remove("life.$it") } }
    fun load(p: android.content.SharedPreferences) { NAMES.forEach { n -> v[n] = p.getBoolean(n, defaults[n]!!) } }
    fun save(p: android.content.SharedPreferences) { val e = p.edit(); NAMES.forEach { e.putBoolean(it, this[it]) }; e.apply() }
    /** SOS location: exact when ON, else the 0.6 mi cell. A suspect GPS still sends, marked. */
    fun sosLocation(at: LatLon, gpsSuspect: Boolean = false): Pair<LatLon, String?> =
        (if (sosSendExactLocation) at else LaneFeed.blurCell(at)) to (if (gpsSuspect) "location may be wrong" else null)
}

/** 0.6.26 Settings block: life-safety toggles. Persisted in prefs "lifesafety". OFF (or agencies ON) shows the warning line. */
@androidx.compose.runtime.Composable
fun LifeSafetySettings() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = androidx.compose.runtime.remember(ctx) { ctx.getSharedPreferences("lifesafety", 0) }
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }; tick
    val labels = mapOf("sosSendExactLocation" to "SOS sends my exact location", "text911Info" to "911 / text-to-911 info with exact location",
        "meshSosExactLocation" to "Mesh SOS sends my exact location", "emergencyContactsExactLocation" to "Emergency contacts get my exact location",
        "sealedFamilySharing" to "Share my location with family (sealed)", "sendLocationToResponders" to "Send my location to responders when I ask",
        "shareExactLocationWithAgencies" to "Agency feed gets my exact location (public map stays rough)")
    androidx.compose.material3.Text("Life safety", color = Fg, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    LifeSafety.NAMES.forEach { n -> androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.Switch(LifeSafety[n], { if (n == "shareExactLocationWithAgencies") AgencyLocationToggle.set(it) else LifeSafety.set(n, it); LifeSafety.save(prefs); tick++ })   // 0.6.30 AX-4
        androidx.compose.material3.Text("  " + labels[n], color = Fg, fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp)) }
        Tunables.warnings["life.$n"]?.let { androidx.compose.material3.Text("⚠ $it", color = androidx.compose.ui.graphics.Color(0xFFFFB300), fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp)) } }
    if (AgencyLocationToggle.explainerPending) androidx.compose.material3.AlertDialog(onDismissRequest = { AgencyLocationToggle.explainerPending = false; tick++ },
        confirmButton = { androidx.compose.material3.TextButton({ AgencyLocationToggle.explainerPending = false; tick++ }) { androidx.compose.material3.Text("OK") } },
        title = { androidx.compose.material3.Text("Exact location to agencies") }, text = { androidx.compose.material3.Text(AgencyLocationToggle.EXPLAINER) })
    if (FamilySync.held.isNotEmpty()) androidx.compose.material3.Text(FamilySync.HELD_NOTICE, color = androidx.compose.ui.graphics.Color.LightGray)
}
