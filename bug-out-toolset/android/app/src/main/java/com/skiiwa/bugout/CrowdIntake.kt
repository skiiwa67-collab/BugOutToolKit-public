package com.skiiwa.bugout

/*
 * 0.6.27 (vc39): Perseus REVIEW-0.6.25 #1-#7 + 0.6.26 KNOWN_MISMATCH cyber items. DEFENSIVE ONLY.
 * Every number is a Setting that WARNS, never clamps. Ambiguous logic = a user setting with a safe default.
 */

/** Perseus #1: per-area grid-down. The official FeedMode stays the app-wide signal; PER_AREA adds areas whose officials are
 *  suspect (cyber suspect-feed switch). Grid-down is never stricter: per-area only ORs onto app-wide. Unknown area = app-wide fallback. */
object GridDownArea {
    /** Area cell size (mi), roughly county scale. */
    var areaCellMi = 10.0; set(v) { field = v; Tunables.warnRange("gridDown.areaCellMi", v, 1.0, 50.0) }
    /** Areas where official feeds are flagged suspect (area key -> since ms). */
    val suspect = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun areaKey(at: LatLon?): String? = at?.let { val c = LaneFeed.blurCell(it, areaCellMi); "%.4f,%.4f".format(java.util.Locale.US, c.lat, c.lng) }
    fun markSuspect(at: LatLon?, nowMs: Long = System.currentTimeMillis()) { areaKey(at)?.let { suspect[it] = nowMs } }
    fun clearSuspect(at: LatLon?) { areaKey(at)?.let { suspect.remove(it) } }
    /** Skippy cleanup #5: a suspect mark is normally cleared only by a later poll. If an area stops being polled the mark can go
     *  stale. After suspectTtlMin a stale mark WARNS (Tunables.warnings["gridDown.suspectStale"]); it is cleared only when
     *  suspectAgeOutClears is ON (default OFF, so nothing changes unless the user opts in; turning it ON warns). */
    var suspectTtlMin = 180.0; set(v) { field = v; Tunables.warnRange("gridDown.suspectTtlMin", v, 30.0, 1440.0) }
    var suspectAgeOutClears = false; set(v) { field = v
        if (v) Tunables.warnings["gridDown.suspectAgeOutClears"] = "stale suspect marks are cleared: an area can leave grid-down without a new poll (kept)" else Tunables.warnings.remove("gridDown.suspectAgeOutClears") }
    /** Returns the stale area keys. Call from any periodic tick. */
    fun ageOut(nowMs: Long = System.currentTimeMillis()): List<String> {
        val stale = suspect.filterValues { nowMs - it > suspectTtlMin * 60_000 }.keys.toList()
        if (stale.isEmpty()) Tunables.warnings.remove("gridDown.suspectStale") else Tunables.warnings["gridDown.suspectStale"] = "${stale.size} area(s) still marked grid-down with no poll for over ${suspectTtlMin.toInt()} min"
        if (suspectAgeOutClears) stale.forEach { suspect.remove(it) }
        return stale }
    /** True when officials count as down for [at]. */
    fun officialsDown(appWideDown: Boolean, at: LatLon?): Boolean {
        if (appWideDown) return true
        if (AlertTreeParams.gridDownScope != GridDownScope.PER_AREA) return false
        val k = areaKey(at) ?: return false
        return CyberSettings.suspectFeedMeansGridDown && suspect.containsKey(k) }
    fun reset() { areaCellMi = 10.0; suspect.clear(); suspectTtlMin = 180.0; suspectAgeOutClears = false }
}

/** Perseus #2 / 0.6.26 deferred Skippy #6/#7/#8/#11: the ONE intake for live crowd ground reports. Order:
 *  replay/stale -> reporter rights (revoked, blocked, new without opt-in) -> location plausibility -> trust from the LOCAL
 *  graded history (trustScore) x newReporterWeight -> severity decayed by age -> AlertLogicTree.run (-> hub -> PushGate). */
object CrowdIntake {
    data class Report(val signed: Signed, val at: LatLon, val text: String, val hazardKind: String, val cone: ConePosition,
                      val record: TrackRecord? = null, val revoked: Boolean = false, val history: List<AbuseGuard.Confirm> = emptyList(),
                      val outOfPattern: Boolean = false, val lastFix: LatLon? = null, val lastFixMs: Long? = null,
                      val reporterLevel: AuthLevel? = null, val verification: Verification = Verification.NONE,
                      val headingConflict: Boolean = false, val secondSource: Boolean = false, val highThreat: Boolean = false)
    enum class Verdict { REPLAY, STALE, FUTURE, NOT_ALLOWED, IMPLAUSIBLE_LOCATION, OUT_OF_REACH, NO_ALERT, SHOWN, PUSHED }
    /** Unknown plausibility (no last fix): Setting. Default = still evaluated, but treated as no track record (zero-trust safeguards). */
    var unknownLocationIsNoRecord = true
    val replay = ReplayGuard()
    val log = java.util.Collections.synchronizedList(mutableListOf<String>())
    /** [route] = the live nav route (T4 reach, alert v1.2 §1: route line + localRouteBufM, or within localNearMi of [me]). */
    fun intake(r: Report, me: LatLon?, nowMs: Long = System.currentTimeMillis(), hub: AlertHub = AppAlerts.hub, route: List<LatLon>? = AlertRoute.path): Verdict {
        when (replay.check(r.signed, nowMs)) { ReplayGuard.Verdict.REPLAY -> return note(r, Verdict.REPLAY)
            ReplayGuard.Verdict.STALE -> return note(r, Verdict.STALE); ReplayGuard.Verdict.FUTURE -> return note(r, Verdict.FUTURE); else -> {} }
        val isNew = AbuseGuard.noRecord(r.record) || r.signed.newReporter
        if (!ReporterRights.allowed(r.record, r.revoked, isNew)) return note(r, Verdict.NOT_ALLOWED)
        val plaus = AbuseGuard.locationPlausible(r.lastFix, r.lastFixMs, r.at, r.signed.tsMs)
        if (plaus == false) return note(r, Verdict.IMPLAUSIBLE_LOCATION)
        // 0.6.93 T4: a local report outside the route buffer and the nearby radius is not listed or pushed (the map pin still
        // draws, S7). A high-threat report in the cone and closing keeps the 9:07 cone path (T4-d).
        val closing = r.cone.inCone && (r.cone.stormTrack == StormTrack.TOWARD || r.cone.closingMph > 0)
        val hot = r.highThreat || r.hazardKind.lowercase() in AlertTreeParams.highThreatKinds
        if (!(hot && closing) && !LocalReach.inReach(r.at, me, route)) return note(r, Verdict.OUT_OF_REACH)
        val trust = AbuseGuard.newReporterWeight(AbuseGuard.trustScore(r.history, r.outOfPattern), isNew)
        val ageMin = (nowMs - r.signed.tsMs) / 60_000.0
        val sev = ReplayGuard.decayed(r.signed.severity, ageMin)
        val noRec = isNew || (plaus == null && unknownLocationIsNoRecord)
        val i = TreeInput(r.text, r.hazardKind, r.cone, r.reporterLevel, r.verification, official = false,
            officialsUp = !hub.officialsDown(me), reportedSeverity = sev, localTrust = trust, highThreat = r.highThreat,
            alertId = "crowd:" + r.signed.id, noRecord = noRec, secondSource = r.secondSource, headingConflict = r.headingConflict,
            reporterId = r.signed.reporter, at = me)
        val res = AlertLogicTree.evaluate(i)
        if (res.decision == null) return note(r, Verdict.NO_ALERT)
        return note(r, if (AlertLogicTree.run(i, hub)) Verdict.PUSHED else Verdict.SHOWN) }
    private fun note(r: Report, v: Verdict) = v.also { log += "${r.signed.id} ${r.signed.reporter} -> $v"; while (log.size > 500) log.removeAt(0) }
    fun reset() { unknownLocationIsNoRecord = true; log.clear() }
}

/** Perseus #4: official items go through the tree with officialCoversUser, so an official POSSIBLE covering the user is kept
 *  (floor = its own severity) instead of being dropped by the TOP/WATCH filter. */
object OfficialIntake {
    /** Severity used for an official item by level (Setting). POSSIBLE covering the user: shown on the map. */
    var sevByLevel = mutableMapOf(AlertLevel.TOP to 5, AlertLevel.WATCH to 3, AlertLevel.POSSIBLE to 2)
    /** 0.6.92: [covers] = the item's area covers him (Here / On route / area not checked); [notif] = the official notification. */
    fun treeInput(it: OfficialItem, me: LatLon?, officialsUp: Boolean, covers: Boolean = true, notif: NotifSpec? = null): TreeInput {
        val sev = sevByLevel[it.decision.level] ?: 2
        val noTrack = ConePosition(false, false, null, null, 0.0, null, null, 0, StormTrack.NONE, TrackSource.NONE,
            if (me != null && it.at != null) haversineKm(me, it.at) * Us.MI_PER_KM else 0.0)
        return TreeInput(it.decision.text, it.feedId, noTrack, null, official = true, officialsUp = officialsUp,
            hospitalStatus = it.decision.hospitalStatus, officialCoversUser = covers, officialSeverity = sev,
            alertId = notif?.let { n -> "${n.tag}:${n.rev}" } ?: "official:${it.feedId}:${it.id}:${it.decision.level}", at = me, notif = notif) }
    fun reset() { sevByLevel = mutableMapOf(AlertLevel.TOP to 5, AlertLevel.WATCH to 3, AlertLevel.POSSIBLE to 2) }
}

/** Perseus #3: the ONLY way a photo leaves the phone. Every share runs PhotoShare.prepareAsync (or prepare) and is sent only
 *  when canSend. A grep test fails if any other file references the uploader. */
object PhotoOutbox {
    fun interface Uploader { fun upload(p: SharedPhoto, jpeg: ByteArray) }
    @Volatile var uploader: Uploader = Uploader { _, _ -> }   // default: no endpoint set, nothing leaves the phone
    /** 0.6.31 (queue #1): the user's photo server. Blank = nothing leaves the phone (default). HTTPS only: any other scheme is kept
     *  as typed, warned, and NOT used (security rule, not a clamp). There is no BugOut relay server (DESIGN-disaster-data-priority Q11). */
    @Volatile var endpoint: String = ""; private set
    val connected get() = endpoint.startsWith("https://")
    @Volatile var lastResult: String = ""
    fun configure(url: String?) { endpoint = url?.trim().orEmpty()
        if (endpoint.isNotEmpty() && !connected) Tunables.warnings["photo.endpoint"] = "Photo server must start with https:// (not used)" else Tunables.warnings.remove("photo.endpoint")
        uploader = if (connected) HttpsPhotoUploader(endpoint) else Uploader { _, _ -> } }
    fun load(p: android.content.SharedPreferences) = configure(p.getString("photoEndpoint", ""))
    fun save(p: android.content.SharedPreferences) = p.edit().putString("photoEndpoint", endpoint).apply()
    /** HTTPS POST of the already-checked photo: EXIF-stripped JPEG body + the blurred cell (never the exact fix) in headers.
     *  Runs off the main thread on one worker; the result is shown in Reports. [post] is swappable for tests. */
    class HttpsPhotoUploader(val url: String, val post: (String, ByteArray, Map<String, String>) -> Int = ::httpsPost) : Uploader {
        override fun upload(p: SharedPhoto, jpeg: ByteArray) {
            val h = linkedMapOf("Content-Type" to "image/jpeg", "X-BugOut-Photo-Id" to p.id)
            p.cell?.let { h["X-BugOut-Cell"] = "%.4f,%.4f".format(java.util.Locale.US, it.lat, it.lng) }
            worker.execute { val code = runCatching { post(url, jpeg, h) }.getOrDefault(-1)
                lastResult = if (code in 200..299) "Photo sent to your photo server." else "Photo server didn't take it (${if (code == -1) "no connection" else "HTTP $code"}). It stays on this phone." } }
        companion object {
            val worker: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "photo-out").apply { isDaemon = true } }
            fun httpsPost(url: String, body: ByteArray, headers: Map<String, String>): Int {
                val c = java.net.URL(url).openConnection() as javax.net.ssl.HttpsURLConnection
                return try { c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15_000; c.readTimeout = 15_000
                    headers.forEach { (k, v) -> c.setRequestProperty(k, v) }; c.outputStream.use { it.write(body) }; c.responseCode } finally { c.disconnect() } } }
    }
    suspend fun share(id: String, jpeg: ByteArray, at: LatLon?, perPhotoOff: Boolean): SharedPhoto {
        val p = PhotoShare.prepareAsync(id, jpeg, at, perPhotoOff); return send(p, jpeg) }
    fun shareBlocking(id: String, jpeg: ByteArray, at: LatLon?, perPhotoOff: Boolean, det: FaceDetector = PhotoShare.detector,
                      blurrer: FaceBlurrer = FaceBlurrer.Missing): SharedPhoto = send(PhotoShare.prepare(id, PhotoShare.stripExif(jpeg), at, perPhotoOff, det, blurrer), jpeg)
    private fun send(p: SharedPhoto, jpeg: ByteArray): SharedPhoto {
        if (p.state == PhotoState.ASK || p.state == PhotoState.ASK_UNBLURRED) { PhotoShare.pendingPrompt = p; return p }
        if (!PhotoShare.canSend(p)) return p
        uploader.upload(p, PhotoShare.stripExif(jpeg)); return p.copy(state = PhotoState.SENT) }
}

/** 0.6.26 KNOWN_MISMATCH cyber items (tinkabot drills C1-b/c, C2-c/d, C3-c/d, C4-c, SK1-c2). */
object CyberEval {
    /** C1 dependency map: child -> parent it depends on. null map = unavailable. */
    val DEFAULT_DEPS = mapOf(LaneFeed.Service.WATER to LaneFeed.Service.POWER, LaneFeed.Service.CELL to LaneFeed.Service.POWER,
        LaneFeed.Service.TRAFFIC_LIGHTS to LaneFeed.Service.POWER, LaneFeed.Service.FUEL to LaneFeed.Service.POWER)
    const val DEP_UNAVAILABLE = "dependency check unavailable"
    data class Outage(val level: LaneFeed.CyberLevel, val cyberEvidence: Boolean, val notes: List<String>)
    /** failuresH: service -> failure time (h). A child failing within childLagH AFTER its parent = dependent (no cyber evidence
     *  unless dependentPairAddsCyberEvidence). A child failing BEFORE its parent, or with the parent fine = cyber evidence.
     *  No map: protective first (outage level kept) and labelled. */
    fun outage(failuresH: Map<LaneFeed.Service, Double>, deps: Map<LaneFeed.Service, LaneFeed.Service>? = DEFAULT_DEPS): Outage {
        val level = LaneFeed.cyber(CyberSettings.stacked(failuresH))
        if (deps == null) return Outage(level, false, listOf(DEP_UNAVAILABLE))
        var ev = false
        for ((child, t) in failuresH) { val parent = deps[child] ?: continue; val pt = failuresH[parent]
            val dependent = pt != null && t >= pt - CyberSettings.depOrderSlackH && t - pt <= CyberSettings.lagFor(child)   // 0.6.31 per-pair lag + order slack
            if (!dependent || CyberSettings.dependentPairAddsCyberEvidence) ev = true }
        return Outage(level, ev, if (ev) listOf("cyber evidence") else emptyList()) }

    const val STILL_ACTIVE = "Still active? No new reports in a while. Tap to confirm or clear."
    /** C2-c: a stack with no new report for stackWindowH is never silently dropped; it stays shown with a prompt. */
    data class StackView(val shown: Boolean, val prompt: String?)
    fun stackView(lastReportH: Double, nowH: Double) = StackView(true, if (nowH - lastReportH >= CyberSettings.stackWindowH) STILL_ACTIVE else null)

    /** C2-d: queued reports flushed late carry seenAt (when seen). seenAt older than this (min) before receipt = exempt from
     *  the burst collapse; freshness uses seenAt, so a flush is not a fresh spike. */
    var queuedFlushMin = 10.0; set(v) { field = v; Tunables.warnRange("cyber.queuedFlushMin", v, 1.0, 120.0) }
    var freshWindowMin = 30.0; set(v) { field = v; Tunables.warnRange("cyber.freshWindowMin", v, 5.0, 240.0) }
    data class Queued(val s: Signed, val seenAtMs: Long, val receivedMs: Long) { val flushed get() = receivedMs - seenAtMs > queuedFlushMin * 60_000 }
    fun groups(q: List<Queued>): Int { val (fl, live) = q.partition { it.flushed }
        return AbuseGuard.independentGroups(live.map { it.s }) + fl.map { it.s.reporter }.filter { r -> live.none { it.s.reporter == r } }.toSet().size }
    fun freshCount(q: List<Queued>, nowMs: Long) = q.count { nowMs - it.seenAtMs <= freshWindowMin * 60_000 }

    /** C3-c: cells below kFloor are hidden and rolled up into the county total. */
    data class RollUp(val countyCount: Int, val cells: Map<String, String>)
    fun rollUp(cells: Map<String, Int>) = RollUp(cells.values.sum(), cells.filterValues { it >= CyberSettings.kFloor }.mapValues { "${it.value} reports" })
    /** C3-d: shown times snap to the timeBucketMin bucket, so time + cell can't isolate one report. */
    fun timeBucket(ms: Long): Long { val b = CyberSettings.timeBucketMin.coerceAtLeast(1) * 60_000L; return (ms / b) * b }

    /** C4-c: a cyber photo for agencies (setting ON) goes through PhotoShare like any other share: blurred or held. */
    fun agencyPhoto(id: String, jpeg: ByteArray, at: LatLon?, det: FaceDetector = PhotoShare.detector, blurrer: FaceBlurrer = FaceBlurrer.Missing): SharedPhoto? =
        if (!CyberSettings.shareRansomScreenPhotos) null else PhotoOutbox.shareBlocking(id, jpeg, at, false, det, blurrer)
    fun reset() { queuedFlushMin = 10.0; freshWindowMin = 30.0 }
}

/** Da Vinci Legend 0.6.27: route key lines (colors match MapView). */
object LegendKey {
    val FAMILY = listOf("adult", "kid", "dog", "can't make it")
    const val HEADER = "Disaster icons"
    /** 0.6.28 Da Vinci #4: one sample per label, each with its own figure (adult, kid, dog, adult can't-make-it). */
    fun familySamples(): List<Pair<FamilyMember, Boolean>> { val m = SampleFamily.members
        return listOf(m.first { it.role == FamilyRole.PARENT } to false, m.first { it.role == FamilyRole.CHILD } to false,
            m.first { it.isDog } to false, m.first { it.role == FamilyRole.PARENT } to true) }
    data class Line(val hex: String, val dashed: Boolean, val label: String)
    val ROUTES = listOf(Line(Plans.GREEN, false, "Green: best route"), Line(Plans.YELLOW, false, "Yellow: 2nd route"),
        Line(Plans.RED, true, "Red dashed: 3rd route (least favorable)"), Line(FAMILY_COLOR, true, "Pink dashes: family / reunion route"),
        Line("#FFB300", false, "Amber line: hazard"),
        Line(RouteState.BLOCKED.color, false, "Red solid: BLOCKED road"),   // 0.6.29 Da Vinci
        Line(MyPinIdleRoute.COLOR, true, "White dashes: route to MY PIN (when enabled)"))
}

/** Scenarios show the v5 disaster icons; types with no v5 icon keep their approved incident icon. */
object ScenarioIcons {
    fun icon(s: Scenario): Int? = when (s) {
        Scenario.PANDEMIC -> R.drawable.ic_disaster_pandemic; Scenario.GRID -> R.drawable.ic_disaster_outage
        Scenario.WATER -> R.drawable.ic_disaster_boil_water; Scenario.EMP -> R.drawable.ic_disaster_emp
        // 0.6.28: Da Vinci scenario-icons-v1 (md5 c8c3db9d / 966237f6). 0.6.30: riots = scenario-icons-v2 (md5 d1f47a16).
        Scenario.EARTHQUAKE -> R.drawable.ic_scenario_earthquake; Scenario.NUCLEAR -> R.drawable.ic_scenario_nuclear
        Scenario.RIOTS -> R.drawable.ic_scenario_riots
        else -> s.type?.icon }
}
