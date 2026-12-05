package com.skiiwa.bugout

/*
 * 0.6.30 (vc42): cyber attack, phone side, first slice (PLAN-cyber-phone-side.md §1 + build steps 1, 2 (report flow), 3 (own
 * reports + local level), 8 (officials-suspect rule) and 12 (sharing + never-upload scope + LS/AX/LT)).
 * DEFENSIVE SURVIVAL ONLY: no attack steps, exploits or access procedures. Every number is a Setting that WARNS, never clamps.
 * Builds on 0.6.26 (CyberSettings, NeverUpload, LifeSafety) and 0.6.27 (GridDownArea, CyberEval); nothing is duplicated.
 */

enum class CyberStatus(val label: String, val mark: Int) {
    DOWN("Down", R.drawable.ic_cyber_mark_down), DEGRADED("Degraded", R.drawable.ic_cyber_mark_degraded), NOTICE("Notice", R.drawable.ic_cyber_mark_notice) }
enum class DeclarationLevel { ADVISORY, WATCH }
enum class SystemsVisibility { AUTHORITIES_AND_FAMILY, FAMILY_ONLY, NOBODY }
enum class CyberHospitalStatus { DIVERTING, UNREACHABLE, BUSY }

/** PLAN §1 settings not already in CyberSettings (0.6.26). All warn, never clamp. */
object CyberParams {
    private fun w(n: String, v: Double, lo: Double, hi: Double) = Tunables.warnRange(n, v, lo, hi)
    // #30 (Perseus SPEC §1): service-down confidence + weights; Skippy S1 spread = confidence modifier, never show/hide.
    var serviceDownConfidence = 0.6; set(v) { field = v; w("cyber.serviceDownConfidence", v, 0.3, 0.95) }
    val DEFAULT_WEIGHTS = mapOf(LaneFeed.Service.WATER to 1.0, LaneFeed.Service.HOSPITAL to 1.0, LaneFeed.Service.E911 to 1.0, LaneFeed.Service.POWER to 0.9,
        LaneFeed.Service.CELL to 0.8, LaneFeed.Service.GAS to 0.7, LaneFeed.Service.FUEL to 0.6, LaneFeed.Service.PAYMENTS to 0.5,
        LaneFeed.Service.TRAFFIC_LIGHTS to 0.5, LaneFeed.Service.INTERNET to 0.4)
    val serviceWeights = DEFAULT_WEIGHTS.toMutableMap()
    fun setWeight(s: LaneFeed.Service, v: Double) { serviceWeights[s] = v; w("cyber.serviceWeight.${s.name.lowercase()}", v, 0.1, 1.0) }
    var confirmMinCells = 3; set(v) { field = v; w("cyber.confirmMinCells", v.toDouble(), 2.0, 10.0) }
    var confirmAreaMi = 1.0; set(v) { field = v; w("cyber.confirmAreaMi", v, 0.25, 5.0) }
    var confirmSpanMin = 10.0; set(v) { field = v; w("cyber.confirmSpanMin", v, 5.0, 60.0) }   // SPEC §7.2: 10, not 20
    var serviceDownWindowMin = 10.0; set(v) { field = v; w("cyber.serviceDownWindowMin", v, 5.0, 60.0) }
    var stillActivePromptH = 6.0; set(v) { field = v; w("cyber.stackStillActivePromptH", v, 2.0, 24.0) }
    var stillActivePromptGridDownH = 12.0; set(v) { field = v; w("cyber.stackStillActivePromptGridDownH", v, 2.0, 48.0) }
    var noContactUnknownMin = 30.0; set(v) { field = v; w("cyber.noContactUnknownMin", v, 5.0, 240.0) }
    // Da Vinci Q1-Q7
    var reportStatusDefault = CyberStatus.DOWN
    var collapseStatusToThreeMarks = true
    var hospitalCriticalStatuses = setOf(CyberHospitalStatus.DIVERTING, CyberHospitalStatus.UNREACHABLE)
    var widespreadGeographyRaisesLevel = false
    var declarationOnlyLevel = DeclarationLevel.ADVISORY
    var showRootAndVisibleCount = true
    // Perseus 1/2/5, Q10
    var loneCriticalLevel = LaneFeed.CyberLevel.WATCH
    var readinessNudgesMinLevel = LaneFeed.CyberLevel.WATCH
    var calmTimePrompts = false
    var showSingleProviderOnMap = true
    var mySystemsVisibility = SystemsVisibility.AUTHORITIES_AND_FAMILY
    /** SKIPPY-CYB-1 / SPEC §7.2: the phone self-test is a corroboration PATH, never a requirement. ON warns (grid-down would get stricter). */
    var requirePhoneSelfTest = false; set(v) { field = v
        if (v) Tunables.warnings["cyber.requirePhoneSelfTest"] = "Requiring the self-test makes grid-down stricter than officials-up (kept)" else Tunables.warnings.remove("cyber.requirePhoneSelfTest") }
    // Officials (step 8)
    var officialsSuspectMinFeeds = 2; set(v) { field = v; w("cyber.officialsSuspectMinFeeds", v.toDouble(), 2.0, 10.0) }
    var officialsAllUnreachableTriggersGridDown = true
    var requireSignedRelay = true
    // Comms (step 9/10 settings; behavior later)
    /** User toggle, opt-in: SMS can cost money. */
    var smsFallback = false
    var textTo911Guidance = true; var radioGuidance = true
    var meshRelayCyberAsCounts = true
    var meshPerOriginPerMin = 6; set(v) { field = v; w("mesh.perOriginPerMin", v.toDouble(), 1.0, 60.0) }
    /** End-user toggle (a wrong location can get someone killed): default ON; OFF warns. */
    var gpsSuspectFixDetection = true; set(v) { field = v
        if (!v) Tunables.warnings["gps.suspectFixDetection"] = "GPS spoof check OFF: reports may use a fake location" else Tunables.warnings.remove("gps.suspectFixDetection") }
    var gpsJumpMi = 0.5; set(v) { field = v; w("gps.jumpMi", v, 0.1, 5.0) }
    var gpsJumpS = 5.0; set(v) { field = v; w("gps.jumpS", v, 1.0, 60.0) }
    const val ATTACK_WORDING_CEILING = "possible, not confirmed"
    fun reset() { serviceDownConfidence = 0.6; serviceWeights.clear(); serviceWeights.putAll(DEFAULT_WEIGHTS); confirmMinCells = 3; confirmAreaMi = 1.0
        confirmSpanMin = 10.0; serviceDownWindowMin = 10.0; stillActivePromptH = 6.0; stillActivePromptGridDownH = 12.0; noContactUnknownMin = 30.0
        reportStatusDefault = CyberStatus.DOWN; collapseStatusToThreeMarks = true; hospitalCriticalStatuses = setOf(CyberHospitalStatus.DIVERTING, CyberHospitalStatus.UNREACHABLE)
        widespreadGeographyRaisesLevel = false; declarationOnlyLevel = DeclarationLevel.ADVISORY; showRootAndVisibleCount = true
        loneCriticalLevel = LaneFeed.CyberLevel.WATCH; readinessNudgesMinLevel = LaneFeed.CyberLevel.WATCH; calmTimePrompts = false
        showSingleProviderOnMap = true; mySystemsVisibility = SystemsVisibility.AUTHORITIES_AND_FAMILY; requirePhoneSelfTest = false
        officialsSuspectMinFeeds = 2; officialsAllUnreachableTriggersGridDown = true; requireSignedRelay = true; smsFallback = false
        textTo911Guidance = true; radioGuidance = true; meshRelayCyberAsCounts = true; meshPerOriginPerMin = 6
        gpsSuspectFixDetection = true; gpsJumpMi = 0.5; gpsJumpS = 5.0 }
    fun load(p: android.content.SharedPreferences) {
        smsFallback = p.getBoolean("smsFallback", false); gpsSuspectFixDetection = p.getBoolean("gpsSuspectFixDetection", true)
        requirePhoneSelfTest = p.getBoolean("requirePhoneSelfTest", false)
        CyberSettings.shareReportsToOfficialFeed = p.getBoolean("shareReportsToOfficialFeed", true); CyberSettings.shareRansomScreenPhotos = p.getBoolean("shareRansomScreenPhotos", false) }
    fun save(p: android.content.SharedPreferences) = p.edit().putBoolean("smsFallback", smsFallback).putBoolean("gpsSuspectFixDetection", gpsSuspectFixDetection)
        .putBoolean("requirePhoneSelfTest", requirePhoneSelfTest).putBoolean("shareReportsToOfficialFeed", CyberSettings.shareReportsToOfficialFeed)
        .putBoolean("shareRansomScreenPhotos", CyberSettings.shareRansomScreenPhotos).apply()
}

/** On-device privacy log (LS-6, AX-4): every never-upload list change and every agency-location change. */
object PrivacyLog {
    val entries = java.util.Collections.synchronizedList(mutableListOf<String>())
    fun add(s: String, nowMs: Long = System.currentTimeMillis()) { entries += "${CyberEval.timeBucket(nowMs)} $s"; while (entries.size > 500) entries.removeAt(0) }
    fun reset() = entries.clear()
}

/** C5 (LS-5, LS-6): the never-upload list. The 0.6.26 fixed fields are ALWAYS enforced. A rule pack can only add fields; an
 *  unsigned pack is ignored for adds; any pack that would drop a fixed field is refused. Every proposed change warns + logs. */
object NeverUploadPack {
    val FIXED get() = NeverUpload.FIELDS
    private val extra = mutableSetOf<String>()
    val enforced get() = FIXED.toSet() + extra
    enum class Outcome { NO_CHANGE, ADDED, REFUSED_REMOVAL, UNSIGNED_IGNORED }
    fun propose(fields: Collection<String>, signed: Boolean): Outcome {
        val removed = enforced - fields.toSet(); val added = fields.toSet() - enforced
        if (removed.isEmpty() && added.isEmpty()) return Outcome.NO_CHANGE
        val msg = "never-upload list change proposed (signed=$signed): -${removed.sorted()} +${added.sorted()}"
        Tunables.warnings["privacy.neverUploadFields"] = msg; PrivacyLog.add(msg); LifeSafety.audit += msg
        if (!signed) return Outcome.UNSIGNED_IGNORED
        extra += added
        return if (removed.any { it in FIXED || it in extra }) Outcome.REFUSED_REMOVAL else Outcome.ADDED }
    fun scrub(p: Map<String, Any?>) = p.filterKeys { it !in enforced }
    fun reset() { extra.clear(); Tunables.warnings.remove("privacy.neverUploadFields") }
}

/** GPS sanity (gps.suspectFixDetection): a jump over gpsJumpMi in under gpsJumpS seconds is suspect. Never blocks SOS (LS-7). */
object GpsSanity {
    fun suspect(prev: Pair<LatLon, Long>?, now: Pair<LatLon, Long>): Boolean {
        if (!CyberParams.gpsSuspectFixDetection || prev == null) return false
        val mi = haversineKm(prev.first, now.first) * Us.MI_PER_KM; val s = (now.second - prev.second) / 1000.0
        return mi > CyberParams.gpsJumpMi && s < CyberParams.gpsJumpS }
}

/** Every outbound payload (PLAN step 12). Life-safety kinds are NEVER filtered by the never-upload list (Chris 9:56 rule) and
 *  follow the user's LifeSafety toggles; crowd / agency / telemetry kinds are scrubbed and stay coarse. */
object Outbound {
    enum class Kind(val lifeSafety: Boolean, val priority: Int) {
        SOS(true, 0), TEXT_911_INFO(true, 0), MESH_SOS(true, 0), EMERGENCY_CONTACT(true, 1), RESPONDER(true, 1),
        AGENCY_FEED(false, 5), CROWD_REPORT(false, 6), MESH_CYBER_COUNTS(false, 7), TELEMETRY(false, 9) }
    data class Payload(val kind: Kind, val fields: Map<String, Any?>) {
        val exact get() = fields["exactLocation"] as LatLon?; val cell get() = fields["cell"] as LatLon?; val text get() = fields["freeText"] as String? }
    private fun loc(exactOn: Boolean, at: LatLon) = if (exactOn) mapOf("exactLocation" to at) else mapOf("cell" to LaneFeed.blurCell(at))
    /** Life-safety sends. A suspect fix still sends (best available), flagged (LS-7). */
    fun lifeSafety(kind: Kind, at: LatLon, text: String?, gpsSuspect: Boolean = false): Payload {
        require(kind.lifeSafety)
        val on = when (kind) { Kind.SOS -> LifeSafety.sosSendExactLocation; Kind.TEXT_911_INFO -> LifeSafety.text911Info
            Kind.MESH_SOS -> LifeSafety.meshSosExactLocation; Kind.EMERGENCY_CONTACT -> LifeSafety.emergencyContactsExactLocation
            Kind.RESPONDER -> LifeSafety.sendLocationToResponders; else -> false }
        return Payload(kind, loc(on, at) + mapOf("freeText" to text, "locationNote" to (if (gpsSuspect) "location may be wrong" else null))) }
    /** Crowd report (public map): coarse cell + time bucket only; never the home cell (rolled up to the ~10 mi area instead). */
    fun crowd(services: Set<LaneFeed.Service>, status: CyberStatus, at: LatLon, nowMs: Long, home: LatLon? = null, extra: Map<String, Any?> = emptyMap()): Payload {
        val cell = LaneFeed.blurCell(at); val homeCell = home?.let { LaneFeed.blurCell(it) }
        val where: Map<String, Any?> = if (cell == homeCell) mapOf("area" to GridDownArea.areaKey(at)) else mapOf("cell" to cell)
        return Payload(Kind.CROWD_REPORT, NeverUploadPack.scrub(extra + mapOf("services" to services.map { it.name }.sorted(), "status" to status.name,
            "bucketMs" to CyberEval.timeBucket(nowMs)) + where)) }
    /** Agency copy (C4/C4b, AX-1..3): categories only; exact location only when shareExactLocationWithAgencies is ON; fixed fields never. */
    fun agency(services: Set<LaneFeed.Service>, status: CyberStatus, at: LatLon, nowMs: Long, perReportNo: Boolean, hasPhoto: Boolean = false,
               extra: Map<String, Any?> = emptyMap()): Payload? {
        val a = CyberSettings.agencyPayload(services.map { it.name }.sorted(), hasPhoto, perReportNo) ?: return null
        return Payload(Kind.AGENCY_FEED, NeverUploadPack.scrub(extra + mapOf("services" to a.categories, "status" to status.name, "photo" to a.photo,
            "bucketMs" to CyberEval.timeBucket(nowMs)) + loc(a.exactLocation, at))) }
    fun telemetry(fields: Map<String, Any?>) = Payload(Kind.TELEMETRY, NeverUploadPack.scrub(fields - "exactLocation"))
    /** Mesh queue order: SOS first; cyber counts below SOS and rate-limited per origin (mesh.perOriginPerMin). */
    fun meshOrder(q: List<Pair<String, Payload>>, perOriginLastMin: Map<String, Int> = emptyMap()): List<Payload> =
        q.filter { (origin, p) -> p.kind != Kind.MESH_CYBER_COUNTS || (perOriginLastMin[origin] ?: 0) < CyberParams.meshPerOriginPerMin }
            .map { it.second }.sortedBy { it.kind.priority }
}

/** AX-4: one-time explainer the first time agencies get exact location; every change either way warns + logs. */
object AgencyLocationToggle {
    const val EXPLAINER = "Agencies will get your exact location with your outage reports, so responders can reach you. " +
        "The public map still shows only a rough area. Device IDs, account numbers, screen text, screenshots and your notes are never sent."
    var explainerShown = false; var explainerPending = false
    fun set(on: Boolean) { LifeSafety.set("shareExactLocationWithAgencies", on)
        Tunables.warnings["life.shareExactLocationWithAgencies"] = if (on) "Agency feed gets your exact location (public map stays rough)" else "Agency feed now gets only your rough area"
        PrivacyLog.add("shareExactLocationWithAgencies=${if (on) "ON" else "OFF"}")
        if (on && !explainerShown) { explainerPending = true; explainerShown = true } }
    fun reset() { explainerShown = false; explainerPending = false }
}

/** Step 8: officials-suspect -> grid-down, per area. Needs >= officialsSuspectMinFeeds suspect feeds (one conflict is not enough).
 *  All alerting feeds unreachable stays the app-wide FeedMode rule. Our signature is required only on relayed/mesh packs;
 *  direct TLS feeds count as verified. The last good verified pack is kept. */
object OfficialsSuspect {
    enum class Path { DIRECT_TLS, RELAYED, MESH }
    enum class Verdict { VERIFIED, UNVERIFIED_NO_PUSH }
    fun verify(path: Path, tlsOk: Boolean, signedByUs: Boolean): Verdict = when (path) {
        Path.DIRECT_TLS -> if (tlsOk) Verdict.VERIFIED else Verdict.UNVERIFIED_NO_PUSH
        else -> if (signedByUs || !CyberParams.requireSignedRelay) Verdict.VERIFIED else Verdict.UNVERIFIED_NO_PUSH }
    private val suspect = java.util.concurrent.ConcurrentHashMap<String, MutableSet<String>>()   // area -> feed ids
    val lastGoodPack = java.util.concurrent.ConcurrentHashMap<String, String>()                   // feed id -> pack body
    fun acceptPack(feedId: String, body: String, v: Verdict): Boolean { if (v != Verdict.VERIFIED) return false; lastGoodPack[feedId] = body; return true }
    fun mark(feedId: String, at: LatLon?, isSuspect: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val k = GridDownArea.areaKey(at) ?: return
        val s = suspect.getOrPut(k) { java.util.concurrent.ConcurrentHashMap.newKeySet() }
        if (isSuspect) s += feedId else s -= feedId
        if (s.size >= CyberParams.officialsSuspectMinFeeds) GridDownArea.markSuspect(at, nowMs) else GridDownArea.clearSuspect(at) }
    fun suspectCount(at: LatLon?) = GridDownArea.areaKey(at)?.let { suspect[it]?.size } ?: 0
    fun reset() { suspect.clear(); lastGoodPack.clear() }
}

/** Step 2/3 first slice: "Something's down" report. Sends nothing by itself: builds the coarse crowd payload and the agency copy,
 *  queues them (no transport is wired yet, so they stay on the phone), and always keeps the user's own report on the phone (C3). */
object CyberReports {
    val TILES = listOf(LaneFeed.Service.WATER to R.drawable.ic_cyber_water, LaneFeed.Service.POWER to R.drawable.ic_cyber_power,
        LaneFeed.Service.GAS to R.drawable.ic_cyber_gas, LaneFeed.Service.CELL to R.drawable.ic_cyber_cell, LaneFeed.Service.INTERNET to R.drawable.ic_cyber_internet,
        LaneFeed.Service.PAYMENTS to R.drawable.ic_cyber_payments, LaneFeed.Service.FUEL to R.drawable.ic_cyber_fuel,
        LaneFeed.Service.TRAFFIC_LIGHTS to R.drawable.ic_cyber_traffic_lights, LaneFeed.Service.HOSPITAL to R.drawable.ic_cyber_hospital)
    fun tileLabel(s: LaneFeed.Service) = when (s) { LaneFeed.Service.TRAFFIC_LIGHTS -> "Traffic lights"; LaneFeed.Service.E911 -> "911"
        LaneFeed.Service.GAS -> "Natural gas"; LaneFeed.Service.FUEL -> "Gas stations / fuel"   // 0.6.34 Skippy #13
        else -> s.name.lowercase().replaceFirstChar { it.uppercase() } }
    const val PRIVACY_BOX = "Sends only: what, status, rough area, time. Never your notes, device ID, account numbers or screenshots."
    data class Mine(val services: Set<LaneFeed.Service>, val status: CyberStatus, val atMs: Long)
    val mine = java.util.Collections.synchronizedList(mutableListOf<Mine>())
    val queue = java.util.Collections.synchronizedList(mutableListOf<Outbound.Payload>())
    data class Sent(val crowd: Outbound.Payload, val agency: Outbound.Payload?, val level: LaneFeed.CyberLevel)
    fun submit(services: Set<LaneFeed.Service>, status: CyberStatus, at: LatLon, nowMs: Long, home: LatLon?, perReportNoAgencies: Boolean, officialsUp: Boolean): Sent? {
        if (services.isEmpty()) return null
        mine += Mine(services, status, nowMs)
        val at = GpsTrack.reportFix(at)   // 0.6.31 SKV-12: a suspect GPS jump keeps the report on the last good cell
        CyberLive.ingestOwn(services, status, LaneFeed.blurCell(at), nowMs)   // 0.6.31 FLOWS §2: own report feeds the live engine
        val c = Outbound.crowd(services, status, at, nowMs, home); val a = Outbound.agency(services, status, at, nowMs, perReportNoAgencies)
        queue += c; a?.let { queue += it }
        return Sent(c, a, localLevel(officialsUp)) }
    /** The user's own down services in the current stack window (C2), crowd origin only: SKIPPY-CYB-1 caps it while officials are up. */
    fun localLevel(officialsUp: Boolean, nowMs: Long = System.currentTimeMillis()): LaneFeed.CyberLevel {
        val recent = mine.filter { it.status == CyberStatus.DOWN && nowMs - it.atMs <= CyberSettings.stackWindowH * 3_600_000 }.flatMap { it.services }.toSet()
        return LaneFeed.cyber(recent, setOf(ReportOrigin.CROWD), officialsUp, 1) }
    fun statusLine(s: Sent) = "Saved on this phone. No report server is connected yet, so nothing has left the phone." +
        (if (GpsTrack.suspectNow) " " + GpsTrack.SUSPECT_LABEL + "." else "") +
        (if (s.agency == null) " Agencies: not shared (your choice)." else "") + " Level here: ${s.level.name.lowercase()} (" + CyberParams.ATTACK_WORDING_CEILING + ")."
    fun reset() { mine.clear(); queue.clear() }
}
