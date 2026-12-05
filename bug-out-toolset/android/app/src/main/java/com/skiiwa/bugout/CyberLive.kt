package com.skiiwa.bugout

/*
 * 0.6.31 (vc43): NEXT-cyber-build-queue.md, in order. DEFENSIVE SURVIVAL ONLY: no attack steps, exploits or access procedures.
 * Every number is a Setting that WARNS, never clamps. Ambiguous logic = a user setting with a safe default.
 *  #1 receiver transport (this section) + photo server (PhotoOutbox.configure, CrowdIntake.kt: the only photo path stays there).
 */

/** Queue #1: the transports behind CrowdReceiver. There is no BugOut relay server (DESIGN-disaster-data-priority Q11), so:
 *  - [DirTransport]: JSON drops in the app's own files/crowd-inbox (the hand-off point for mesh / nearby / file share). Always on.
 *  - [HttpsPollTransport]: the user's own report server, HTTPS only, OFF until a URL is set in Settings (blank by default).
 *  Every payload goes through CrowdReceiver.receive (size cap, parse, LOCAL trust only) or, for kind=cyber, CyberLive.ingest. */
object ReceiverTransports {
    /** Poll period (s) for both transports. Warns outside 2..600. */
    var pollSec = 10.0; set(v) { field = v; Tunables.warnRange("crowd.receiverPollSec", v, 2.0, 600.0) }
    @Volatile var serverUrl: String = ""; private set
    val serverOn get() = serverUrl.startsWith("https://")
    fun setServer(url: String?) { serverUrl = url?.trim().orEmpty()
        if (serverUrl.isNotEmpty() && !serverOn) Tunables.warnings["crowd.receiverUrl"] = "Report server must start with https:// (not used)" else Tunables.warnings.remove("crowd.receiverUrl") }
    @Volatile var received = 0; @Volatile var lastStatus = "Listening on this phone only (no report server set)."

    /** Reads *.json files, oldest first; each handled file is renamed *.json.done (kept, never deleted). */
    class DirTransport(val dir: java.io.File) : CrowdReceiver.Transport {
        @Volatile var running = false
        fun drain(onPayload: (String) -> Unit): Int { dir.mkdirs(); var n = 0
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.sortedBy { it.lastModified() }?.forEach { f ->
                val body = runCatching { f.readText() }.getOrNull() ?: return@forEach
                f.renameTo(java.io.File(dir, f.name + ".done")); onPayload(body); n++ }
            return n }
        override fun start(onPayload: (String) -> Unit) { if (running) return; running = true
            Thread({ while (running) { runCatching { drain(onPayload) }; Thread.sleep((pollSec * 1000).toLong().coerceAtLeast(1000)) } }, "crowd-inbox").apply { isDaemon = true }.start() }
        fun stop() { running = false } }

    /** GETs [url]; the body is one report object or a JSON array of them. Non-HTTPS URLs are never fetched. */
    class HttpsPollTransport(val url: () -> String, val http: HttpFetcher = UrlFetcher) : CrowdReceiver.Transport {
        @Volatile var running = false
        fun pollOnce(onPayload: (String) -> Unit): Int { val u = url(); if (!u.startsWith("https://")) return 0
            val r = http.get(u, mapOf("User-Agent" to OfficialFeedParams.userAgent, "Accept" to "application/json"))
            if (r.code !in 200..299 || r.body == null) { lastStatus = "Report server unreachable (${if (r.code == -1) "no connection" else "HTTP ${r.code}"})."; return 0 }
            val items = split(r.body); items.forEach(onPayload); lastStatus = "Report server reachable: ${items.size} new."; return items.size }
        override fun start(onPayload: (String) -> Unit) { if (running) return; running = true
            Thread({ while (running) { runCatching { pollOnce(onPayload) }; Thread.sleep((pollSec * 1000).toLong().coerceAtLeast(1000)) } }, "crowd-server").apply { isDaemon = true }.start() }
        fun stop() { running = false } }

    fun split(body: String): List<String> = runCatching { val t = body.trim()
        if (t.startsWith("[")) org.json.JSONArray(t).let { a -> (0 until a.length()).map { a.get(it).toString() } } else listOf(t) }.getOrDefault(emptyList())

    /** One payload in: kind=cyber goes to CyberLive, everything else to the ground-report intake. */
    fun route(json: String, me: LatLon?, nowMs: Long = System.currentTimeMillis()): String { received++
        val kind = runCatching { org.json.JSONObject(json).optString("kind", "") }.getOrDefault("")
        return if (kind == "cyber") CyberLive.ingestWire(json, nowMs).toString() else (CrowdReceiver.receive(json, me, nowMs).let { it.verdict?.name ?: it.rejected?.name ?: "?" }) }

    /** App start: wire both transports into CrowdReceiver and start it. */
    fun start(filesDir: java.io.File, me: () -> LatLon?): Boolean {
        val inbox = DirTransport(java.io.File(filesDir, "crowd-inbox")); val server = HttpsPollTransport({ serverUrl })
        CrowdReceiver.transport = CrowdReceiver.Transport { cb -> inbox.start(cb); server.start(cb) }
        return CrowdReceiver.start(me) }
    fun load(p: android.content.SharedPreferences) = setServer(p.getString("receiverUrl", ""))
    fun save(p: android.content.SharedPreferences) = p.edit().putString("receiverUrl", serverUrl).apply()
    fun reset() { pollSec = 10.0; setServer(""); received = 0 }
}

// ============================================================================================================================
// #3 Helios REVIEW-cyber-0.6.29 (items 1-6, 8) + harness tools/cyber_verify (73fe5b1). Item 3 is CyberSettings.stacked,
// item 4 LaneFeed.cyber (lone critical), item 5 CyberSettings.childLagByChild, item 6 LaneFeed.cyber(corroborated, override).
// ============================================================================================================================

enum class WeightsMode { /** AMBIG-1: weights rank and score the stack; they never decide "down". */ STACK_SCORE }
enum class AllClearRule { /** SKV-10: a service clears only on the same confidence + 10-min hold as "down". */ SAME_AS_DOWN, ANY_REPORT }

/** Helios #1 (AMBIG-1/3/4): the phone computes service-down confidence itself. Noisy-OR of independent evidence; official /
 *  utility = 1, device self-test = trust x deviceSignalWeight, crowd = trust. When the Skippy S1 spread (>= confirmMinCells cells
 *  over >= confirmSpanMin) is not met, crowd/device confidence is multiplied by spreadPenalty: a modifier, never a gate. */
object CyberConfidence {
    private fun w(n: String, v: Double, lo: Double, hi: Double) = Tunables.warnRange(n, v, lo, hi)
    var deviceSignalWeight = 0.3; set(v) { field = v; w("cyber.deviceSignalWeight", v, 0.0, 1.0) }
    var spreadPenalty = 0.8; set(v) { field = v; w("cyber.spreadPenalty", v, 0.1, 1.0) }
    var weightsMode = WeightsMode.STACK_SCORE
    var allClearRequires = AllClearRule.SAME_AS_DOWN; set(v) { field = v
        if (v != AllClearRule.SAME_AS_DOWN) Tunables.warnings["cyber.allClearRequires"] = "one report can clear an outage (a spoofed 'it's back' hides a real outage; kept)" else Tunables.warnings.remove("cyber.allClearRequires") }
    const val NOT_CONFIRMED = "reported, not confirmed"
    data class Evidence(val origin: ReportOrigin, val trust: Double, val cell: String?, val tMin: Double, val reporter: String = "")
    fun value(e: Evidence): Double { val t = e.trust.coerceIn(0.0, 1.0)   // input sanitising of a probability, not a setting
        return when (e.origin) { ReportOrigin.OFFICIAL, ReportOrigin.UTILITY -> 1.0; ReportOrigin.DEVICE_SELF_TEST -> t * deviceSignalWeight; ReportOrigin.CROWD -> t } }
    fun official(ev: Collection<Evidence>) = ev.any { it.origin == ReportOrigin.OFFICIAL || it.origin == ReportOrigin.UTILITY }
    fun spreadMet(ev: Collection<Evidence>): Boolean { if (ev.isEmpty()) return false; val ts = ev.map { it.tMin }
        return ev.map { it.cell }.toSet().size >= CyberParams.confirmMinCells && ts.max() - ts.min() >= CyberParams.confirmSpanMin }
    fun confidence(ev: Collection<Evidence>): Double { if (ev.isEmpty()) return 0.0
        var miss = 1.0; ev.forEach { miss *= 1.0 - value(it) }; val c = 1.0 - miss
        return if (!official(ev) && !spreadMet(ev)) c * spreadPenalty else c }
    fun isDown(c: Double) = c >= CyberParams.serviceDownConfidence
    fun weight(s: LaneFeed.Service) = CyberParams.serviceWeights[s] ?: 1.0
    /** Weighted stack score (root-cause display / ranking). Never used to decide "down". */
    fun stackScore(down: Collection<LaneFeed.Service>) = down.sumOf { weight(it) }
    fun ranked(down: Collection<LaneFeed.Service>) = down.sortedByDescending { weight(it) }
    fun label(ev: Collection<Evidence>): String = when { official(ev) -> "confirmed by an official or utility source"
        isDown(confidence(ev)) && spreadMet(ev) -> "down (several areas)"; else -> NOT_CONFIRMED }
    fun reset() { deviceSignalWeight = 0.3; spreadPenalty = 0.8; weightsMode = WeightsMode.STACK_SCORE; allClearRequires = AllClearRule.SAME_AS_DOWN }
}

/** Helios #2 (AMBIG-6): confidence must stay >= serviceDownConfidence for serviceDownWindowMin straight (exactly 10 counts);
 *  a dip below restarts the clock (confirmDipResets, default ON). */
object ConfirmClock {
    var confirmDipResets = true; set(v) { field = v
        if (!v) Tunables.warnings["cyber.confirmDipResets"] = "a flickering report can confirm an outage (kept)" else Tunables.warnings.remove("cyber.confirmDipResets") }
    /** series = (tMin, confidence), time-ordered. Returns tMin of confirmation, or null. */
    fun confirmedAt(series: List<Pair<Double, Double>>): Double? { var start: Double? = null
        for ((t, c) in series) { if (CyberConfidence.isDown(c)) { if (start == null) start = t; if (t - start >= CyberParams.serviceDownWindowMin - 1e-9) return t }
            else if (confirmDipResets) start = null }
        return null }
    fun reset() { confirmDipResets = true }
}

/** Helios #8: cyber pushes go through the same dial-back guard as the alert tree, then PushGate (via AlertHub). Severity mapping
 *  (AMBIG-8): WARNING = 4, WATCH = 3. Critical = severity >= lifeThreatSev, a hospital / 911 outage, or an official source.
 *  With allowDialBackSilenceCritical OFF (default) a critical cyber alert is never muted. */
object CyberAlerts {
    enum class Outcome { NONE, SHOWN, MUTED_TO_MAP, PUSHED, GATED }
    fun severity(l: LaneFeed.CyberLevel) = when (l) { LaneFeed.CyberLevel.WARNING -> 4; LaneFeed.CyberLevel.WATCH -> 3; else -> 0 }
    fun critical(l: LaneFeed.CyberLevel, down: Set<LaneFeed.Service>, origins: Set<ReportOrigin>) = l != LaneFeed.CyberLevel.NONE &&
        (severity(l) >= AlertTreeParams.lifeThreatSev || LaneFeed.Service.HOSPITAL in down || LaneFeed.Service.E911 in down || ReportOrigin.OFFICIAL in origins)
    fun muted(l: LaneFeed.CyberLevel, down: Set<LaneFeed.Service>, origins: Set<ReportOrigin>): Boolean {
        val raise = AlertTreeParams.sensitivityRaise[AlertTreeParams.alertSensitivity] ?: 0.0
        if (raise <= 0.0) return false
        return if (critical(l, down, origins)) AlertTreeParams.allowDialBackSilenceCritical else true }
    fun sources(origins: Set<ReportOrigin>) = origins.map { when (it) { ReportOrigin.OFFICIAL, ReportOrigin.UTILITY -> SourceKind.OFFICIAL
        ReportOrigin.DEVICE_SELF_TEST -> SourceKind.DEVICE_PROBE; ReportOrigin.CROWD -> SourceKind.CROWD } }.toSet().ifEmpty { setOf(SourceKind.CROWD) }
    fun text(down: Set<LaneFeed.Service>) = "Possible cyber attack: ${down.size} services down (" +
        CyberConfidence.ranked(down).joinToString(", ") { CyberReports.tileLabel(it) } + "). " + CyberParams.ATTACK_WORDING_CEILING
    fun decision(down: Set<LaneFeed.Service>, origins: Set<ReportOrigin>, override: Boolean) =
        AlertDecision(AlertLevel.TOP, text(down), sources(origins), treeSoloPush = true, treeOverride = override)
    fun deliver(l: LaneFeed.CyberLevel, down: Set<LaneFeed.Service>, origins: Set<ReportOrigin>, at: LatLon?, hub: AlertHub = AppAlerts.hub,
                override: Boolean = false): Outcome {
        if (l == LaneFeed.CyberLevel.NONE) return Outcome.NONE
        if (muted(l, down, origins)) return Outcome.MUTED_TO_MAP
        if (l != LaneFeed.CyberLevel.WARNING) return Outcome.SHOWN
        return if (hub.pushOnce(decision(down, origins, override), hub.officialsDown(at))) Outcome.PUSHED else Outcome.GATED }
}

// ============================================================================================================================
// #2 Skippy's 5 fails + partials (2026-10-14-cyber-verify-lane.md) and #5 tinkabot's drills (OFF-a/b/c, MESH-b/c/d).
// SKV-06 = OfficialsSuspect.onPoll (wired in OfficialFeeds.poll); SKV-08 = CyberConfidence spread label; SKV-10 =
// AllClearRule.SAME_AS_DOWN in CyberLive; SKV-12/14 = GpsTrack; SKV-16 = CyberSettings.depOrderSlackH; SKV-17 = CyberLive
// UNKNOWN rows; SKV-18 = MeshRelay.
// ============================================================================================================================

/** SKV-06: an official feed that answers 200 with an unreadable body is SUSPECT for the user's area (an unreachable one is the
 *  FeedMode path instead). A good parse clears it. >= officialsSuspectMinFeeds suspect feeds -> that area is grid-down. */
fun OfficialsSuspect.onPoll(feedId: String, error: String?, at: LatLon?, nowMs: Long = System.currentTimeMillis()) {
    if (at == null) return
    when (error) { "unreadable response" -> mark(feedId, at, true, nowMs); null -> mark(feedId, at, false, nowMs) } }

/** OFF-c: a relayed / mesh pack must carry our signature (requireSignedRelay). Rejected packs never replace the last good one,
 *  and the user is told. */
object RelayPacks {
    val lastGoodMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    data class Result(val accepted: Boolean, val message: String)
    fun receive(feedId: String, body: String, signedByUs: Boolean, nowMs: Long, path: OfficialsSuspect.Path = OfficialsSuspect.Path.RELAYED): Result {
        val v = OfficialsSuspect.verify(path, tlsOk = false, signedByUs = signedByUs)
        if (OfficialsSuspect.acceptPack(feedId, body, v)) { lastGoodMs[feedId] = nowMs; return Result(true, "Update received and checked.") }
        val age = lastGoodMs[feedId]?.let { " Kept the last good one from ${(nowMs - it) / 60_000} min ago." } ?: " No earlier update to fall back on."
        return Result(false, "Relayed update rejected: not signed by BugOutToolKit.$age") }
    fun reset() { lastGoodMs.clear() }
}

/** OFF-b: status line for our own feed (the report server). Never says "all clear". */
object CyberFeedStatus {
    fun line(feedReachable: Boolean, lastGoodMs: Long?, nowMs: Long): String { val ago = lastGoodMs?.let { "${(nowMs - it) / 60_000} min ago" }
        return if (feedReachable) "BugOutToolKit feed reachable (updated ${ago ?: "just now"})"
        else "BugOutToolKit feed unreachable (last good ${ago ?: "never"})" }
}

/** OFF-a: per-service guidance, bundled in the app so it renders with no network. refreshDays: how old before the app suggests
 *  updating when online (warns outside 1..90). General preparedness advice (Ready.gov / CDC / FEMA themes), defensive only. */
object CyberGuidance {
    var refreshDays = 7; set(v) { field = v; Tunables.warnRange("guidance.refreshDays", v.toDouble(), 1.0, 90.0) }
    val TEXT: Map<LaneFeed.Service, String> = mapOf(
        LaneFeed.Service.WATER to "Use stored water first (1 gallon per person per day). If tap water must be used, boil it 1 minute or follow the local boil notice.",
        LaneFeed.Service.POWER to "Unplug electronics, keep fridge and freezer closed, run generators outdoors only, well away from doors, windows and vents.",
        LaneFeed.Service.GAS to "Smell gas? Leave now and call from outside. Don't switch lights or use flames. Only the utility turns gas back on.",
        LaneFeed.Service.CELL to "Text instead of calling. Try text-to-911 if 911 calls fail. Save battery: low-power mode, screen dim.",
        LaneFeed.Service.INTERNET to "Use cached maps and saved plans. Don't trust links or 'fix it' pop-ups during the outage.",
        LaneFeed.Service.PAYMENTS to "Keep some cash. Never give card or bank details to callers or pop-ups claiming to restore service.",
        LaneFeed.Service.FUEL to "Avoid lines unless needed. Never store fuel indoors. Keep half a tank as a habit.",
        LaneFeed.Service.TRAFFIC_LIGHTS to "Treat dark signals as all-way stops. Avoid driving if you can.",
        LaneFeed.Service.HOSPITAL to "For emergencies call 911; responders know which hospitals are taking patients. Check diversion on the map.",
        LaneFeed.Service.E911 to "If 911 fails: try text-to-911, the non-emergency line, or go to a fire or police station.")
    fun forService(s: LaneFeed.Service) = TEXT[s] ?: "Follow official instructions when they come back."
    fun stale(lastRefreshMs: Long, nowMs: Long) = nowMs - lastRefreshMs > refreshDays * 86_400_000L
    fun reset() { refreshDays = 7 }
}

/** SKV-12 / SKV-14: tracks the last good GPS fix. A suspect jump (GpsSanity) keeps reports on the last good cell; SOS still sends
 *  the current fix, marked "location may be wrong" (LS-7). */
object GpsTrack {
    @Volatile var lastGood: Pair<LatLon, Long>? = null
    @Volatile var suspectNow = false
    const val SUSPECT_LABEL = "GPS suspect: reports use your last good location"
    fun observe(at: LatLon, ms: Long): Boolean { val s = GpsSanity.suspect(lastGood, at to ms); suspectNow = s; if (!s) lastGood = at to ms; return s }
    fun reportFix(at: LatLon): LatLon = if (suspectNow) lastGood?.first ?: at else at
    fun sos(kind: Outbound.Kind, at: LatLon, text: String?) = Outbound.lifeSafety(kind, at, text, suspectNow)
    fun reset() { lastGood = null; suspectNow = false }
}

/** SKV-18 / MESH-b/c/d: what this phone relays over mesh. Life-safety kinds are never rate-limited and always go first.
 *  Others: at most meshPerOriginPerMin per origin per rolling minute (default 6). With meshRelayCyberAsCounts ON (default) raw cyber
 *  reports are folded into one per-area count payload (area|service -> n); raw reports are never relayed. */
object MeshRelay {
    private val sent = java.util.concurrent.ConcurrentHashMap<String, ArrayDeque<Long>>()
    fun allow(origin: String, kind: Outbound.Kind, nowMs: Long): Boolean { if (kind.lifeSafety) return true
        val q = sent.getOrPut(origin) { ArrayDeque() }
        synchronized(q) { while (q.isNotEmpty() && nowMs - q.first() >= 60_000) q.removeFirst()
            if (q.size >= CyberParams.meshPerOriginPerMin) return false; q.addLast(nowMs); return true } }
    fun areaOf(p: Outbound.Payload): String = (p.fields["area"] as String?) ?: (p.fields["cell"] as LatLon?)?.let { "%.4f,%.4f".format(java.util.Locale.US, it.lat, it.lng) } ?: "?"
    fun counts(raw: List<Outbound.Payload>): Outbound.Payload {
        val m = sortedMapOf<String, Int>()
        raw.forEach { p -> (p.fields["services"] as? List<*>)?.forEach { s -> val k = "${areaOf(p)}|$s"; m[k] = (m[k] ?: 0) + 1 } }
        return Outbound.Payload(Outbound.Kind.MESH_CYBER_COUNTS, mapOf("counts" to m.toMap())) }
    fun relay(queue: List<Pair<String, Outbound.Payload>>, nowMs: Long): List<Outbound.Payload> {
        val ok = queue.filter { (o, p) -> allow(o, p.kind, nowMs) }
        val life = ok.filter { it.second.kind.lifeSafety }.map { it.second }
        val cyber = ok.filter { it.second.kind == Outbound.Kind.CROWD_REPORT }.map { it.second }
        val other = ok.filter { !it.second.kind.lifeSafety && it.second.kind != Outbound.Kind.CROWD_REPORT }.map { it.second }
        val cyberOut = if (cyber.isEmpty()) emptyList() else if (CyberParams.meshRelayCyberAsCounts) listOf(counts(cyber)) else cyber
        return (life.sortedBy { it.kind.priority } + (other + cyberOut).sortedBy { it.kind.priority }) }
    fun reset() { sent.clear() }
}

// ============================================================================================================================
// #4 FLOWS-cyber-v1.md, first slice: the live engine behind the Reports "Outage status" card.
// ============================================================================================================================

/** FLOWS-cyber-v1 §2-§4: reports in (own, receiver, official) -> per-service confidence -> 10-min confirm -> 6 h stack ->
 *  level (caps, corroboration, override) -> CyberAlerts (dial-back guard -> PushGate). Restores are symmetric (SKV-10). */
object CyberLive {
    /** Trust for a reporter with no local history (crowd evidence = trust). Warns outside 0..0.6. */
    var unknownReporterTrust = 0.3; set(v) { field = v; Tunables.warnRange("cyber.unknownReporterTrust", v, 0.0, 0.6) }
    /** Trust for this phone's own reports (in the noisy-OR for the user's own view; never pushed back to the user alone). */
    var ownReportTrust = 1.0; set(v) { field = v; Tunables.warnRange("cyber.ownReportTrust", v, 0.1, 1.0) }
    enum class Row { DOWN, REPORTED_NOT_CONFIRMED, CLEARED, UNKNOWN_FEW_REPORTS }
    const val UNKNOWN_LABEL = "Unknown (few reports)"
    private class Svc { val down = mutableListOf<Pair<CyberConfidence.Evidence, Long>>(); val restore = mutableListOf<Pair<CyberConfidence.Evidence, Long>>()
        val series = mutableListOf<Pair<Double, Double>>(); val restoreSeries = mutableListOf<Pair<Double, Double>>()
        var confirmedMin: Double? = null; var lastMs: Long? = null }
    private val svc = java.util.concurrent.ConcurrentHashMap<LaneFeed.Service, Svc>()
    val log = java.util.Collections.synchronizedList(mutableListOf<String>())
    private fun min(ms: Long) = ms / 60_000.0

    fun ingest(s: LaneFeed.Service, e: CyberConfidence.Evidence, restored: Boolean, nowMs: Long) { val x = svc.getOrPut(s) { Svc() }
        synchronized(x) { val l = if (restored) x.restore else x.down
            l.removeAll { it.first.reporter.isNotEmpty() && it.first.reporter == e.reporter }   // one vote per reporter per service
            l += e to nowMs; x.lastMs = nowMs }
        tick(nowMs); save() }
    /** 0.6.32: persistence across restarts. [store] is set at app start (files/cyber-live.json); null = memory only (tests). */
    @Volatile var store: java.io.File? = null
    fun toJson(): String { val o = org.json.JSONObject()
        svc.forEach { (s, x) -> synchronized(x) { val j = org.json.JSONObject()
            fun ev(l: List<Pair<CyberConfidence.Evidence, Long>>) = org.json.JSONArray(l.map { (e, ms) -> org.json.JSONObject().put("o", e.origin.name).put("t", e.trust)
                .put("c", e.cell ?: org.json.JSONObject.NULL).put("m", e.tMin).put("r", e.reporter).put("ms", ms) })
            fun ser(l: List<Pair<Double, Double>>) = org.json.JSONArray(l.map { org.json.JSONArray(listOf(it.first, it.second)) })
            j.put("down", ev(x.down)).put("restore", ev(x.restore)).put("series", ser(x.series)).put("rseries", ser(x.restoreSeries))
            x.confirmedMin?.let { j.put("confirmed", it) }; x.lastMs?.let { j.put("last", it) }; o.put(s.name, j) } }
        return o.toString() }
    fun fromJson(text: String) { val o = runCatching { org.json.JSONObject(text) }.getOrNull() ?: return; svc.clear()
        o.keys().forEach { k -> val s = runCatching { LaneFeed.Service.valueOf(k) }.getOrNull() ?: return@forEach; val j = o.getJSONObject(k); val x = Svc()
            fun ev(a: org.json.JSONArray?, into: MutableList<Pair<CyberConfidence.Evidence, Long>>) { if (a == null) return
                for (i in 0 until a.length()) { val e = a.getJSONObject(i)
                    val origin = runCatching { ReportOrigin.valueOf(e.getString("o")) }.getOrNull() ?: continue
                    into += CyberConfidence.Evidence(origin, e.getDouble("t"), if (e.isNull("c")) null else e.getString("c"), e.getDouble("m"), e.optString("r", "")) to e.getLong("ms") } }
            fun ser(a: org.json.JSONArray?, into: MutableList<Pair<Double, Double>>) { if (a == null) return
                for (i in 0 until a.length()) { val p = a.getJSONArray(i); into += p.getDouble(0) to p.getDouble(1) } }
            ev(j.optJSONArray("down"), x.down); ev(j.optJSONArray("restore"), x.restore); ser(j.optJSONArray("series"), x.series); ser(j.optJSONArray("rseries"), x.restoreSeries)
            if (j.has("confirmed")) x.confirmedMin = j.getDouble("confirmed"); if (j.has("last")) x.lastMs = j.getLong("last")
            svc[s] = x } }
    fun save() { val f = store ?: return; runCatching { val tmp = java.io.File(f.parentFile, f.name + ".tmp"); tmp.writeText(toJson()); tmp.renameTo(f) } }
    fun load(f: java.io.File) { store = f; if (f.exists()) runCatching { fromJson(f.readText()) } }
    /** The user's own "Something's down" report. */
    fun ingestOwn(services: Set<LaneFeed.Service>, status: CyberStatus, cell: LatLon, nowMs: Long) {
        if (status == CyberStatus.NOTICE) return
        val c = "%.4f,%.4f".format(java.util.Locale.US, cell.lat, cell.lng)
        services.forEach { ingest(it, CyberConfidence.Evidence(ReportOrigin.CROWD, ownReportTrust * (if (status == CyberStatus.DEGRADED) 0.5 else 1.0), c, min(nowMs), "me"), false, nowMs) } }
    enum class WireVerdict { ACCEPTED, MALFORMED, TOO_BIG, REVOKED }
    /** Wire format (receiver): {"kind":"cyber","service":"WATER","status":"DOWN"|"RESTORED","reporter":"k1","cell":"..","tsMs":..}.
     *  Origin is ALWAYS crowd: the wire can't claim official/utility/device, and trust comes only from LOCAL history. */
    fun ingestWire(json: String, nowMs: Long): WireVerdict {
        if (json.toByteArray(Charsets.UTF_8).size > CrowdReceiver.maxPayloadBytes) return WireVerdict.TOO_BIG
        val o = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return WireVerdict.MALFORMED
        val s = runCatching { LaneFeed.Service.valueOf(o.getString("service")) }.getOrNull() ?: return WireVerdict.MALFORMED
        val rep = o.optString("reporter", "").trim(); if (rep.isEmpty()) return WireVerdict.MALFORMED
        if (rep in CrowdReceiver.revoked) return WireVerdict.REVOKED
        val hist = CrowdReceiver.history[rep].orEmpty()
        val trust = if (hist.isEmpty()) unknownReporterTrust else AbuseGuard.trustScore(hist)
        val ts = o.optLong("tsMs", nowMs).coerceAtMost(nowMs)
        ingest(s, CyberConfidence.Evidence(ReportOrigin.CROWD, trust, o.optString("cell", "?"), min(ts), rep), o.optString("status") == "RESTORED", nowMs)
        return WireVerdict.ACCEPTED }
    /** Official / utility notice for a service (from the official-feed path only). */
    fun ingestOfficial(s: LaneFeed.Service, utility: Boolean, restored: Boolean, nowMs: Long) =
        ingest(s, CyberConfidence.Evidence(if (utility) ReportOrigin.UTILITY else ReportOrigin.OFFICIAL, 1.0, null, min(nowMs), if (utility) "utility" else "official"), restored, nowMs)

    /** Re-scores every service at [nowMs]: evidence older than the stack window drops out; confirmations and clears update. */
    fun tick(nowMs: Long) { val t = min(nowMs); val keepMs = (CyberSettings.stackWindowH * 3_600_000).toLong(); var changed = false
        svc.forEach { (s, x) -> synchronized(x) {
            x.down.removeAll { nowMs - it.second > keepMs }; x.restore.removeAll { nowMs - it.second > keepMs }
            val c = CyberConfidence.confidence(x.down.map { it.first }); x.series += t to c
            if (x.confirmedMin == null) ConfirmClock.confirmedAt(x.series)?.let { x.confirmedMin = it; changed = true; log += "$s confirmed down at ${"%.0f".format(it)}" }
            if (x.confirmedMin != null && x.restore.isNotEmpty()) {
                val rc = CyberConfidence.confidence(x.restore.map { it.first }); x.restoreSeries += t to rc
                val cleared = when (CyberConfidence.allClearRequires) { AllClearRule.ANY_REPORT -> true; AllClearRule.SAME_AS_DOWN -> ConfirmClock.confirmedAt(x.restoreSeries) != null }
                if (cleared) { changed = true; log += "$s cleared"; x.confirmedMin = null; x.down.clear(); x.restore.clear(); x.series.clear(); x.restoreSeries.clear() } }
            while (x.series.size > 500) x.series.removeAt(0); while (x.restoreSeries.size > 500) x.restoreSeries.removeAt(0) } }
        if (changed) save() }

    data class ServiceView(val service: LaneFeed.Service, val row: Row, val confidence: Double, val label: String)
    data class Snapshot(val level: LaneFeed.CyberLevel, val down: Set<LaneFeed.Service>, val rows: List<ServiceView>, val stackScore: Double,
                        val root: LaneFeed.Service?, val origins: Set<ReportOrigin>, val onlyMine: Boolean)
    fun row(s: LaneFeed.Service, nowMs: Long): ServiceView { val x = svc[s]
        if (x == null || x.lastMs == null || (x.down.isEmpty() && x.confirmedMin == null)) {
            val quiet = x?.lastMs?.let { nowMs - it >= CyberParams.noContactUnknownMin * 60_000 } ?: true
            return ServiceView(s, Row.UNKNOWN_FEW_REPORTS, 0.0, if (quiet) UNKNOWN_LABEL else "No outage reported recently") }
        synchronized(x) { val ev = x.down.map { it.first }; val c = CyberConfidence.confidence(ev)
            return if (x.confirmedMin != null) ServiceView(s, Row.DOWN, c, "Down · " + CyberConfidence.label(ev))
            else ServiceView(s, Row.REPORTED_NOT_CONFIRMED, c, "Reported, not confirmed (${(c * 100).toInt()}%)") } }
    fun snapshot(nowMs: Long, officialsUp: Boolean, override: Boolean = false): Snapshot { tick(nowMs)
        val conf = svc.filterValues { it.confirmedMin != null }.mapValues { it.value.confirmedMin!! / 60.0 }
        val down = CyberSettings.stacked(conf)
        val ev = down.flatMap { s -> svc[s]?.let { x -> synchronized(x) { x.down.map { it.first } } }.orEmpty() }
        val origins = ev.map { it.origin }.toSet()
        val crit = ev.filter { it.origin == ReportOrigin.CROWD }.map { it.reporter }.toSet().size
        val level = LaneFeed.cyber(down, origins, officialsUp, crit, corroborated = origins.any { it != ReportOrigin.CROWD }, highThreatOverride = override)
        val rows = (CyberReports.TILES.map { it.first } + LaneFeed.Service.E911).map { row(it, nowMs) }
        return Snapshot(level, down, rows, CyberConfidence.stackScore(down), CyberConfidence.ranked(down).firstOrNull(), origins, ev.isNotEmpty() && ev.all { it.reporter == "me" }) }
    /** Snapshot + delivery. The user's own reports alone never push back to the user. */
    fun evaluate(nowMs: Long, at: LatLon?, hub: AlertHub = AppAlerts.hub): Pair<Snapshot, CyberAlerts.Outcome> {
        val sn = snapshot(nowMs, !hub.officialsDown(at))
        val out = if (sn.onlyMine) (if (sn.level == LaneFeed.CyberLevel.NONE) CyberAlerts.Outcome.NONE else CyberAlerts.Outcome.SHOWN)
            else CyberAlerts.deliver(sn.level, sn.down, sn.origins, at, hub)
        return sn to out }
    fun headline(sn: Snapshot): String = when (sn.level) { LaneFeed.CyberLevel.NONE -> "Outage status: no confirmed outages here"
        else -> "Outage status ${sn.level.name}: ${sn.down.size} services down" + (sn.root?.let { ", biggest impact ${CyberReports.tileLabel(it)}" } ?: "") + " (${CyberParams.ATTACK_WORDING_CEILING})" }
    fun reset() { svc.clear(); log.clear(); store = null; unknownReporterTrust = 0.3; ownReportTrust = 1.0 }
}

/** 0.6.34 (Skippy cleanup #3/#15): ONE reset and ONE persistence path (prefs "cyber") for every cyber setting object
 *  (CyberSettings, CyberParams, CyberConfidence, Cyber031Prefs lags/servers). Keys and defaults are unchanged. */
object CyberStore {
    fun resetAll() { CyberSettings.reset(); CyberParams.reset(); CyberConfidence.reset() }
    fun load(p: android.content.SharedPreferences) { CyberParams.load(p); Cyber031Prefs.load(p)
        CyberConfidence.allClearRequires = runCatching { AllClearRule.valueOf(p.getString("allClearRequires", null) ?: "") }.getOrDefault(AllClearRule.SAME_AS_DOWN) }
    fun save(p: android.content.SharedPreferences) { CyberParams.save(p); Cyber031Prefs.save(p); p.edit().putString("allClearRequires", CyberConfidence.allClearRequires.name).apply() }
}

/** 0.6.97 W4 (gate 0bd70523): one-time release migration on the first 0.6.97 launch. Puts the 4 lab-only cyber choices back to their
 *  defaults through their setters (so their warnings clear), then saves through CyberStore. Never CyberParams.reset(): smsFallback and the
 *  user's servers are kept. Debug builds never run it (Dev Options keep their lab values). Runs after CyberStore.load. */
object Migr697 {
    const val KEY = "cyber.migr697"
    fun run(p: android.content.SharedPreferences, release: Boolean = !BuildConfig.DEBUG): Boolean {
        if (!release || p.getBoolean(KEY, false)) return false
        CyberParams.requirePhoneSelfTest = false
        CyberSettings.setChildLag(LaneFeed.Service.CELL, CyberSettings.DEFAULT_CHILD_LAG.getValue(LaneFeed.Service.CELL))
        CyberSettings.setChildLag(LaneFeed.Service.WATER, CyberSettings.DEFAULT_CHILD_LAG.getValue(LaneFeed.Service.WATER))
        CyberConfidence.allClearRequires = AllClearRule.SAME_AS_DOWN
        CyberStore.save(p); p.edit().putBoolean(KEY, true).apply(); return true
    }
}

/** 0.6.31 settings persisted in prefs "cyber" (lags, servers). Values are kept as typed; out-of-range warns. Saved via CyberStore. */
object Cyber031Prefs {
    fun load(p: android.content.SharedPreferences) {
        CyberSettings.setChildLag(LaneFeed.Service.CELL, p.getFloat("lagCellH", 4f).toDouble()); CyberSettings.setChildLag(LaneFeed.Service.WATER, p.getFloat("lagWaterH", 2f).toDouble())
        CyberSettings.criticalGroupsBarMode = runCatching { CriticalBarMode.valueOf(p.getString("criticalBarMode", null) ?: "") }.getOrDefault(CriticalBarMode.OFFICIALS_UP_ONLY)
        ReceiverTransports.load(p); PhotoOutbox.load(p) }
    fun save(p: android.content.SharedPreferences) { p.edit().putFloat("lagCellH", CyberSettings.lagFor(LaneFeed.Service.CELL).toFloat())
        .putFloat("lagWaterH", CyberSettings.lagFor(LaneFeed.Service.WATER).toFloat()).putString("criticalBarMode", CyberSettings.criticalGroupsBarMode.name).apply(); ReceiverTransports.save(p); PhotoOutbox.save(p) }
}
