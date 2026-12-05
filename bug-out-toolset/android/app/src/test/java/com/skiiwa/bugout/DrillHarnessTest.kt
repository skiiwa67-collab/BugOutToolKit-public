package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/*
 * Drill harness (tinkabot, for Ada). Replays scripted scenarios from src/test/resources/drills/ (one JSON file per drill set) against the REAL
 * FeedHealth/FeedMode, AlertThresholds (fuse/level/Hold), PushGate/AlertNotifier, AttackAlerts, HospitalDiversion, LaneFeed.
 * Add a drill = add a JSON file; no code. Format: drills/README.md.
 * Outcome per drill: PASS, FAIL, KNOWN_MISMATCH (code disagrees with the spec as expected; marked with "knownMismatch"),
 * MISMATCH_RESOLVED (a known mismatch now matches the spec: remove the marker). Only FAIL fails the build.
 * Report: stdout and build/reports/drills/drill-report.txt.
 */
class DrillHarnessTest {
    private val base = LatLon(32.78, -96.80)
    private val MIN = 60_000L

    // ---- params: snapshot + restore so drills never leak settings into each other ----
    private fun snapshot(): Map<String, Any> = mapOf(
        "gridDownTopC" to AlertParams.gridDownTopC, "boundaryEps" to AlertParams.boundaryEps, "gridDownMinIndependent" to AlertParams.gridDownMinIndependent,
        "normalTopC" to AlertParams.normalTopC, "watchC" to AlertParams.watchC, "possibleC" to AlertParams.possibleC,
        "exitHysteresisC" to AlertParams.exitHysteresisC, "exitHoldMin" to AlertParams.exitHoldMin, "defaultWeight" to AlertParams.defaultWeight,
        "burstNewKeys" to AlertParams.burstNewKeys, "burstWindowMin" to AlertParams.burstWindowMin, "indepMinMi" to AlertParams.indepMinMi,
        "indepMinGapSec" to AlertParams.indepMinGapSec, "indepRequireBoth" to AlertParams.indepRequireBoth, "trackMinGraded" to AlertParams.trackMinGraded,
        "trackMinRate" to AlertParams.trackMinRate, "trackWeight" to AlertParams.trackWeight, "photoWeight" to AlertParams.photoWeight,
        "photoMaxGapMin" to AlertParams.photoMaxGapMin, "photoBearingTolDeg" to AlertParams.photoBearingTolDeg,
        "stillActivePromptH" to AlertParams.stillActivePromptH, "stillActivePromptGridDownH" to AlertParams.stillActivePromptGridDownH,
        "promptSnoozeH" to AlertParams.promptSnoozeH, "gridDownEnterMin" to FeedParams.gridDownEnterMin,
        "gridDownExitFreshMin" to FeedParams.gridDownExitFreshMin, "gridDownExitPolls" to FeedParams.gridDownExitPolls,
        "feedRetryCount" to FeedParams.feedRetryCount, "feedStaleFactor" to FeedParams.feedStaleFactor,
        "hospOfficialStaleMin" to HospitalDiversion.officialStaleMin, "hospCrowdReportsForStatus" to HospitalDiversion.crowdReportsForStatus)
    private fun set(k: String, v: Any) { val d = (v as Number).toDouble(); when (k) {
        "gridDownTopC" -> AlertParams.gridDownTopC = d; "boundaryEps" -> AlertParams.boundaryEps = d; "gridDownMinIndependent" -> AlertParams.gridDownMinIndependent = d.toInt()
        "normalTopC" -> AlertParams.normalTopC = d; "watchC" -> AlertParams.watchC = d; "possibleC" -> AlertParams.possibleC = d
        "exitHysteresisC" -> AlertParams.exitHysteresisC = d; "exitHoldMin" -> AlertParams.exitHoldMin = d; "defaultWeight" -> AlertParams.defaultWeight = d
        "burstNewKeys" -> AlertParams.burstNewKeys = d.toInt(); "burstWindowMin" -> AlertParams.burstWindowMin = d; "indepMinMi" -> AlertParams.indepMinMi = d
        "indepMinGapSec" -> AlertParams.indepMinGapSec = d; "trackMinGraded" -> AlertParams.trackMinGraded = d.toInt()
        "trackMinRate" -> AlertParams.trackMinRate = d; "trackWeight" -> AlertParams.trackWeight = d; "photoWeight" -> AlertParams.photoWeight = d
        "photoMaxGapMin" -> AlertParams.photoMaxGapMin = d; "photoBearingTolDeg" -> AlertParams.photoBearingTolDeg = d
        "stillActivePromptH" -> AlertParams.stillActivePromptH = d; "stillActivePromptGridDownH" -> AlertParams.stillActivePromptGridDownH = d
        "promptSnoozeH" -> AlertParams.promptSnoozeH = d; "gridDownEnterMin" -> FeedParams.gridDownEnterMin = d
        "gridDownExitFreshMin" -> FeedParams.gridDownExitFreshMin = d; "gridDownExitPolls" -> FeedParams.gridDownExitPolls = d.toInt()
        "feedRetryCount" -> FeedParams.feedRetryCount = d.toInt(); "feedStaleFactor" -> FeedParams.feedStaleFactor = d
        "hospOfficialStaleMin" -> HospitalDiversion.officialStaleMin = d; "hospCrowdReportsForStatus" -> HospitalDiversion.crowdReportsForStatus = d.toInt()
        else -> error("unknown param '$k'") } }
    private fun applyParams(o: JSONObject?) { o ?: return
        for (k in o.keys()) { if (k == "indepRequireBoth") AlertParams.indepRequireBoth = o.getBoolean(k) else set(k, o.get(k)) } }
    private fun restore(s: Map<String, Any>) { s.forEach { (k, v) -> if (k == "indepRequireBoth") AlertParams.indepRequireBoth = v as Boolean else set(k, v) }
        Tunables.warnings.clear() }

    // ---- one scenario run ----
    private class World { val feeds = linkedMapOf<String, FeedHealth>(); val mode = FeedMode(); val reports = mutableListOf<GroundReport>()
        val tracks = mutableMapOf<String, TrackRecord>(); val officials = mutableListOf<AlertDecision>(); val hold = AlertThresholds.Hold()
        val hosp = mutableListOf<DiversionReport>(); var attack: AttackAlert? = null; val pushes = mutableListOf<AlertDecision>()
        // Feed health via the real OfficialFeeds/HttpOfficialFeed path (default) or set directly ("feedHealth":"direct").
        var direct = false; var official: OfficialFeeds? = null; val fakes = mutableMapOf<String, DrillHttp>()
        val threats = mutableMapOf<String, Threat>(); val tree = mutableMapOf<String, TreeResult>(); val treeUser = mutableMapOf<String, String?>()
        // THRESH-3b (Chris 9:07 CT): drill-scoped trigger tunables + user settings, fed to [applyThreat]; never touch AlertParams.
        val threatSettings = mutableMapOf<String, Any>(); val threatWarnings = mutableSetOf<String>(); val threatPushes = mutableSetOf<String>()
        val ignoredReports = mutableSetOf<String>() }

    /** HTTP fake per feed: drills script the response; the real HttpOfficialFeed.poll does the FeedHealth bookkeeping. */
    class DrillHttp(var res: HttpResult = HttpResult(200, "{}")) : HttpFetcher { var calls = 0
        override fun get(url: String, headers: Map<String, String>): HttpResult { calls++; return res } }
    /** Generic official feed with the drill's id/interval/alerting, fetched through [DrillHttp]. Parse = valid JSON, no items. */
    private class DrillFeed(override val feedId: String, override val expectedIntervalMin: Double, override val alerting: Boolean, http: HttpFetcher)
        : HttpOfficialFeed(http, MemoryFeedCache()) {
        override fun url() = "https://drill.invalid/$feedId"
        override fun parse(body: String, nowMs: Long): List<OfficialItem> { JSONObject(body); return emptyList() } }

    /** THRESH-3 (Chris 9:01 CT) inputs carried by a report: severity 1-5 from the person's position in the threat's cone of influence.
     *  cone: inside | edgeInside | edgeOutside | oppositeEnd | farEnd; track: toward | away | none. Not consumed by app code yet:
     *  wire [applyThreat] to Ada's logic tree when it lands; until then these drills stay KNOWN_MISMATCH. */
    /** THRESH-3b (Chris 9:07 CT) adds: event (tornado|fire|flood|...), highThreat, harm (life|property), headingOffDeg
     *  (angle between threat heading and bearing to user), coneMarginMi, user ("u1"...: whose phone), reporter state
     *  (rights: ok|revoked, newReporter + the drill's settings.newReporterOptIn). Settings (drill/step "threatSettings"):
     *  zeroTrustMinSeverity, zeroTrustConeMarginMi, zeroTrustHeadingMaxDeg (Ada, 9:07: the three trigger tunables;
     *  out of range -> warn, never clamp), alertSensitivity (user noise cut), newReporterOptIn. */
    data class Threat(val severity: Int, val cone: String?, val track: String?, val coneEdgeMi: Double?,
        val event: String? = null, val highThreat: Boolean? = null, val harm: String? = null, val headingOffDeg: Double? = null,
        val coneMarginMi: Double? = null, val user: String? = null, val trust: String? = null, val rights: String? = null, val newReporter: Boolean = false)
    /** Hook for Ada's THRESH-3/3b logic tree. Contract: add the user id to w.threatPushes for an in-path push, add the report id
     *  to w.ignoredReports when the reporter is revoked / un-opted-in, add a key to w.threatWarnings for an out-of-range tunable. */
    /** 0.6.23 (Ada): THRESH-3/3b via AlertLogicTree. Trust: drill "trust":"zero"|"unknown" = no track record (trust 0);
     *  otherwise a known reporter (AuthLevel.FAMILY + TIER1) unless the track has more refuted than confirmed. */
    private fun applyThreat(r: GroundReport, t: Threat, w: World) {
        applyThreatSettings(w)
        val tr = w.tracks[r.deviceKey]
        if (!ReporterRights.allowed(tr, t.rights == "revoked", t.newReporter)) { w.ignoredReports += r.id; return }
        val zero = t.trust == "zero" || t.trust == "unknown"
        val trusted = !zero && (tr == null || tr.confirmed >= tr.refuted)
        val cone = AlertLogicTree.coneFromLabel(if (t.cone == "outside") "edgeOutside" else t.cone, t.coneEdgeMi, t.track ?: if (t.cone == "inside") "toward" else null)
        val res = AlertLogicTree.evaluate(TreeInput("drill ${r.id}", t.event ?: "storm", cone,
            if (trusted) AuthLevel.FAMILY else null, if (trusted) Verification.TIER1 else Verification.NONE, false, !w.mode.officialsDown(),
            reportedSeverity = t.severity, highThreat = t.highThreat == true, headingOffDeg = t.headingOffDeg, coneMarginMi = t.coneMarginMi))
        w.tree[r.id] = res; w.treeUser[r.id] = t.user }
    private fun applyThreatSettings(w: World) { val s = w.threatSettings; val P = AlertTreeParams
        fun d(k: String) = (s[k] as? Number)?.toDouble()
        d("zeroTrustMinSeverity")?.let { P.zeroTrustMinSeverity = it.toInt(); if (it < 1 || it > 5) w.threatWarnings += "zeroTrustMinSeverity" }
        d("zeroTrustConeMarginMi")?.let { P.zeroTrustConeMarginMi = it; if (Tunables.warnings.containsKey("zeroTrustConeMarginMi")) w.threatWarnings += "zeroTrustConeMarginMi" }
        d("zeroTrustHeadingMaxDeg")?.let { P.zeroTrustHeadingMaxDeg = it; if (Tunables.warnings.containsKey("zeroTrustHeadingMaxDeg")) w.threatWarnings += "zeroTrustHeadingMaxDeg" }
        (s["newReporterOptIn"] as? Boolean)?.let { P.newReporterOptIn = it }
        (s["alertSensitivity"] as? String)?.let { P.alertSensitivity = AlertSensitivity.valueOf(it.uppercase()) } }

    private fun tMs(s: JSONObject) = ((s.optDouble("tMin", 0.0)) * MIN + s.optDouble("tH", 0.0) * 60 * MIN).toLong()

    private fun report(o: JSONObject, now: Long, idx: Int, w: World): GroundReport {
        val id = o.optString("id", "r$idx"); val key = o.getString("key")
        val at = LatLon(o.optDouble("lat", base.lat + o.optDouble("northMi", 0.0) / 69.0), o.optDouble("lng", base.lng))
        val t = now + (o.optDouble("dtSec", 0.0) * 1000).toLong()
        val photo = o.optJSONObject("photo")?.let { PhotoEvidence(t - (it.optDouble("ageMin", 0.0) * MIN).toLong(),
            if (it.has("bearingDeg")) it.getDouble("bearingDeg") else null, it.optBoolean("onDevice", true)) }
        val hops = o.optJSONArray("hopSigners")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        val prov = Provenance(o.optString("signer", key), o.optString("origin", id), if (o.has("repostOf")) o.getString("repostOf") else null, hops)
        // Key age: default = long-established key (unique, far in the past) so the burst rule only fires when a drill says so.
        val first = if (o.has("keyFirstSeenMin")) now + (o.getDouble("keyFirstSeenMin") * MIN).toLong() else -1_000L * 86_400_000L - idx * 86_400_000L
        if (o.has("severity") || o.has("cone")) w.threats[id] = Threat(o.optInt("severity", 3), o.optString("cone").ifEmpty { null },
            o.optString("stormTrack").ifEmpty { null }, if (o.has("coneEdgeMi")) o.getDouble("coneEdgeMi") else null,
            o.optString("event").ifEmpty { null }, if (o.has("highThreat")) o.getBoolean("highThreat") else null, o.optString("harm").ifEmpty { null },
            if (o.has("headingOffDeg")) o.getDouble("headingOffDeg") else null, if (o.has("coneMarginMi")) o.getDouble("coneMarginMi") else null,
            o.optString("user").ifEmpty { null }, o.optString("trust").ifEmpty { null }, o.optString("rights").ifEmpty { null }, o.optBoolean("newReporter"))
        if (o.has("track")) { val tr = o.getJSONArray("track"); w.tracks[key] = TrackRecord(tr.getInt(0), tr.getInt(1)) }
        return GroundReport(id, key, if (o.has("person")) o.getString("person") else null, at, t,
            if (o.has("bearingDeg")) o.getDouble("bearingDeg") else null, photo, prov, first)
    }

    private fun pollFeed(w: World, id: String, how: String, now: Long) {
        if (!w.direct) { val fake = w.fakes[id] ?: error("unknown feed '$id'")
            fake.res = when (how) { "good" -> HttpResult(200, "{}"); "fail" -> HttpResult(-1, null); "http503" -> HttpResult(503, "busy")
                "garbage" -> HttpResult(200, "not json"); else -> error("feed poll '$how' (use good|fail|http503|garbage)") }
            w.official!!.poll(now, listOf(id)); return }
        val h = w.feeds.getValue(id)
        w.feeds[id] = when (how) {
            "good" -> h.copy(lastGoodMs = now, failedFetches = 0, goodPollsInRow = h.goodPollsInRow + 1, freshSinceMs = h.freshSinceMs ?: now)
            "fail" -> h.copy(failedFetches = h.failedFetches + 1, goodPollsInRow = 0, freshSinceMs = null)
            else -> error("feed poll '$how' (use good|fail)") } }

    private fun attackEvent(s: String): AttackEvent = when {
        s == "tick" -> AttackEvent.Tick; s == "stillActive" -> AttackEvent.StillActive; s == "dismiss" -> AttackEvent.Dismiss
        s == "later" -> AttackEvent.Later; s.startsWith("allClear:") -> AttackEvent.AllClear(AuthLevel.valueOf(s.removePrefix("allClear:")))
        else -> error("attack event '$s'") }

    data class Outcome(val id: String, val title: String, val status: String, val detail: String)

    private fun run(d: JSONObject): Outcome {
        val id = d.getString("id"); val title = d.optString("title"); val known = d.optString("knownMismatch", "")
        val snap = snapshot(); val failures = mutableListOf<String>()
        try {
            applyParams(d.optJSONObject("params")); val w = World()
            d.optJSONObject("threatSettings")?.let { o -> for (k in o.keys()) w.threatSettings[k] = o.get(k) }
            val fa = d.optJSONArray("feeds") ?: JSONArray()
            w.direct = d.optString("feedHealth", "http") == "direct"
            for (i in 0 until fa.length()) { val f = fa.getJSONObject(i)
                w.feeds[f.getString("id")] = FeedHealth(f.getString("id"), (f.optDouble("lastGoodMin", 0.0) * MIN).toLong(), f.optDouble("intervalMin", 1.0),
                    f.optBoolean("alerting", true), goodPollsInRow = f.optInt("goodPolls", 5), freshSinceMs = (f.optDouble("freshSinceMin", -60.0) * MIN).toLong()) }
            if (!w.direct && w.feeds.isNotEmpty()) { w.official = OfficialFeeds(w.feeds.values.map { h -> DrillHttp().also { w.fakes[h.feedId] = it }
                    .let { DrillFeed(h.feedId, h.expectedIntervalMin, h.alerting, it) } }, w.mode)
                w.feeds.values.forEach { w.official!!.health[it.feedId] = it } }
            fun modeUpdate(t: Long) { val of = w.official; if (of != null) of.refresh(t) else w.mode.update(w.feeds.values.toList(), t) }
            val notifier = AlertNotifier({ w.mode.officialsDown() }) { w.pushes += it }
            var nRep = 0
            val steps = d.getJSONArray("steps")
            for (si in 0 until steps.length()) { val s = steps.getJSONObject(si); val now = tMs(s); val tag = "step ${si + 1} (${s.optString("note", "t=${now / MIN}m")})"
                applyParams(s.optJSONObject("params"))
                s.optJSONObject("threatSettings")?.let { o -> for (k in o.keys()) w.threatSettings[k] = o.get(k) }
                // Repeat polling: {"every":1,"untilMin":30,"feed":"nws_cap","how":"good"} runs FeedMode each poll.
                s.optJSONArray("pollSeries")?.let { ps -> for (i in 0 until ps.length()) { val p = ps.getJSONObject(i)
                    var t = (p.getDouble("fromMin") * MIN).toLong(); val end = (p.getDouble("toMin") * MIN).toLong(); val step = (p.optDouble("everyMin", 1.0) * MIN).toLong()
                    while (t <= end) { p.optString("feed").takeIf { it.isNotEmpty() }?.let { pollFeed(w, it, p.getString("how"), t) }; modeUpdate(t); t += step } } }
                s.optJSONObject("poll")?.let { p -> for (k in p.keys()) pollFeed(w, k, p.getString(k), now) }
                if (w.feeds.isNotEmpty()) modeUpdate(now)
                val mode = w.mode.mode
                if (s.optBoolean("clearReports")) { w.reports.clear(); w.tree.clear() }
                s.optJSONArray("reports")?.let { a -> for (i in 0 until a.length()) { val rp = report(a.getJSONObject(i), now, nRep++, w); w.reports += rp; w.threats[rp.id]?.let { applyThreat(rp, it, w) } } }
                s.optJSONObject("burst")?.let { b -> repeat(b.getInt("count")) { i -> w.reports += report(JSONObject().put("key", "${b.optString("prefix", "fake")}$i")
                    .put("dtSec", i * b.optDouble("spacingSec", 2.0)).put("keyFirstSeenMin", i * b.optDouble("spacingSec", 2.0) / 60.0)
                    .put("northMi", b.optDouble("northMi", 0.0)), now, nRep++, w) } }
                s.optJSONArray("official")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i)
                    w.officials += AlertDecision(AlertLevel.valueOf(o.optString("level", "TOP")), o.optString("text", "official"),
                        setOf(SourceKind.valueOf(o.optString("kind", "OFFICIAL")))) } }
                if (s.optBoolean("clearOfficial")) w.officials.clear()
                // ---- crowd + official fusion ----
                val fused = if (w.reports.isEmpty()) null else AlertThresholds.fuse(w.reports) { w.tracks[it] }
                val crowdLevel = if (fused == null) AlertLevel.NONE else w.hold.update(fused, mode, now)
                val offLevel = w.officials.maxOfOrNull { it.level } ?: AlertLevel.NONE
                val treeR = w.tree.values.toList()   // THRESH-3: tree replaces the crowd path for reports that carry threat fields
                val level = if (treeR.isNotEmpty()) maxOf(offLevel, treeR.maxOf { it.decision?.level ?: AlertLevel.NONE }) else maxOf(crowdLevel, offLevel)
                val sources = (w.officials.flatMap { it.sources } + if (fused != null) listOf(SourceKind.CROWD) else emptyList()).toSet()
                val decision = AlertDecision(level, "drill $id", sources, fused)
                val pushed = if (treeR.isNotEmpty()) (w.officials.isNotEmpty() && notifier.push(decision.copy(sources = w.officials.flatMap { it.sources }.toSet()))) ||
                        w.tree.entries.map { (rid, it) -> (it.outcome == TreeOutcome.PUSH_ELIGIBLE && notifier.push(it.decision!!)).also { ok -> if (ok) w.treeUser[rid]?.let { u -> w.threatPushes += u } } }.any { it }
                    else if (level == AlertLevel.NONE) false else notifier.push(decision)
                val label = PushGate.displayLabel(decision, w.mode.officialsDown()) + (if (fused != null) " | " + AlertThresholds.label(fused, crowdLevel) else "")
                // ---- hospital ----
                s.optJSONArray("hospital")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i)
                    w.hosp += DiversionReport(o.getString("hospital"), HospStatus.valueOf(o.getString("status")), o.optBoolean("official"),
                        o.optString("source", if (o.optBoolean("official")) "state EMS feed" else "ground"), o.optString("key", "h$i"),
                        now - (o.optDouble("ageMin", 0.0) * MIN).toLong()) } }
                // ---- attack ----
                s.optString("attack").takeIf { it.isNotEmpty() }?.let { ev -> w.attack = when {
                    ev == "start" -> AttackAlerts.start(now, mode)
                    ev == "evidence" -> AttackAlerts.step(w.attack!!, AttackEvent.NewEvidence(now), mode, now)
                    else -> AttackAlerts.step(w.attack!!, attackEvent(ev), mode, now) } }
                // ---- expectations ----
                val e = s.optJSONObject("expect") ?: continue
                fun chk(name: String, got: Any?, want: Any?) { if (got.toString() != want.toString()) failures += "$tag: $name expected $want, got $got" }
                if (e.has("mode")) chk("mode", mode, e.getString("mode"))
                if (e.has("level")) chk("level", level, e.getString("level"))
                if (e.has("push")) chk("push", pushed, e.getBoolean("push"))
                if (e.has("groups")) chk("groups", fused?.groups ?: 0, e.getInt("groups"))
                if (e.has("cAtLeast") && (fused?.c ?: 0.0) < e.getDouble("cAtLeast")) failures += "$tag: C ${fused?.c} < ${e.getDouble("cAtLeast")}"
                if (e.has("cBelow") && (fused?.c ?: 0.0) >= e.getDouble("cBelow")) failures += "$tag: C ${fused?.c} >= ${e.getDouble("cBelow")}"
                if (e.has("labelContains") && !label.contains(e.getString("labelContains"))) failures += "$tag: label '$label' lacks '${e.getString("labelContains")}'"
                if (e.has("warning")) { AlertParams.check(); if (!Tunables.warnings.containsKey(e.getString("warning"))) failures += "$tag: no settings warning '${e.getString("warning")}' (have ${Tunables.warnings.keys})" }
                // THRESH-3b: per-user in-path push, ignored reports, tunable warnings (+ the setting value must stay as set: warn, never clamp)
                e.optJSONObject("userPush")?.let { u -> for (k in u.keys()) chk("push to $k", k in w.threatPushes, u.getBoolean(k)) }
                e.optJSONArray("ignored")?.let { a -> for (i in 0 until a.length()) if (a.getString(i) !in w.ignoredReports) failures += "$tag: report ${a.getString(i)} not ignored" }
                e.optJSONArray("counted")?.let { a -> for (i in 0 until a.length()) if (a.getString(i) in w.ignoredReports) failures += "$tag: report ${a.getString(i)} ignored" }
                if (e.has("threatWarning") && e.getString("threatWarning") !in w.threatWarnings) failures += "$tag: no threat-tunable warning '${e.getString("threatWarning")}' (have ${w.threatWarnings})"
                e.optJSONObject("settingKept")?.let { k -> for (n in k.keys()) chk("setting $n kept", w.threatSettings[n], k.get(n)) }
                if (e.has("attackState")) chk("attackState", w.attack?.state, e.getString("attackState"))
                if (e.has("attackVisible")) chk("attackVisible", w.attack?.let { AttackAlerts.visible(it) }, e.getBoolean("attackVisible"))
                if (e.has("attackHistoryContains") && w.attack?.history?.contains(e.getString("attackHistoryContains")) != true) failures += "$tag: attack history ${w.attack?.history} lacks '${e.getString("attackHistoryContains")}'"
                if (e.has("attackPromptsAtLeast")) { val n = w.attack?.history?.count { it == "prompt" } ?: 0; if (n < e.getInt("attackPromptsAtLeast")) failures += "$tag: $n prompts in history, expected >= ${e.getInt("attackPromptsAtLeast")}" }
                e.optJSONObject("hospitalPin")?.let { hp -> val name = hp.getString("hospital"); val pin = HospitalDiversion.pin(name, w.hosp, now)
                    if (pin == null) failures += "$tag: no pin for $name" else {
                        if (hp.has("textContains") && !HospitalDiversion.shownText(pin).contains(hp.getString("textContains"))) failures += "$tag: pin text '${HospitalDiversion.shownText(pin)}' lacks '${hp.getString("textContains")}'"
                        if (hp.has("stale")) chk("pin.stale", pin.stale, hp.getBoolean("stale"))
                        if (hp.has("hint")) chk("pin.hasHint", pin.hint != null, hp.getBoolean("hint"))
                        if (hp.has("push")) chk("hospital push", PushGate.mayPush(HospitalDiversion.decision(pin, name), w.mode.officialsDown()), hp.getBoolean("push")) } }
                e.optJSONObject("cyber")?.let { c -> val down = (0 until c.getJSONArray("down").length()).map { LaneFeed.Service.valueOf(c.getJSONArray("down").getString(it)) }.toSet()
                    chk("cyber", LaneFeed.cyber(down), c.getString("level")) }
                e.optJSONObject("paths")?.let { p -> val m = p.getJSONObject("protectiveness"); val order = AlertThresholds.orderPaths(m.keys().asSequence().toList()) { m.getDouble(it) }
                    chk("paths first", order.first(), p.getString("first")) }
            }
        } catch (t: Throwable) { failures += "error: ${t.javaClass.simpleName}: ${t.message}" } finally { restore(snap); AlertTreeParams.reset() }
        val status = when { failures.isEmpty() && known.isEmpty() -> "PASS"; failures.isEmpty() -> "MISMATCH_RESOLVED"
            known.isNotEmpty() -> "KNOWN_MISMATCH"; else -> "FAIL" }
        val detail = (if (known.isNotEmpty()) listOf("known: $known") else emptyList<String>()) + failures
        return Outcome(id, title, status, detail.joinToString("\n      "))
    }

    private fun drillFiles(): List<File> {
        val dir = javaClass.classLoader!!.getResource("drills")?.let { File(it.toURI()) } ?: File("src/test/resources/drills")
        return dir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name } }

    @Test fun replayAllDrills() {
        val outs = drillFiles().flatMap { f -> val txt = f.readText().trim()
            val arr = if (txt.startsWith("[")) JSONArray(txt) else JSONArray().put(JSONObject(txt))
            (0 until arr.length()).map { run(arr.getJSONObject(it)) } }
        val counts = outs.groupingBy { it.status }.eachCount()
        val report = buildString {
            appendLine("BugOutToolKit drill report (${outs.size} drills)")
            appendLine("PASS ${counts["PASS"] ?: 0} · FAIL ${counts["FAIL"] ?: 0} · KNOWN_MISMATCH ${counts["KNOWN_MISMATCH"] ?: 0} · MISMATCH_RESOLVED ${counts["MISMATCH_RESOLVED"] ?: 0}")
            outs.forEach { o -> appendLine("%-18s %-8s %s".format(o.status, o.id, o.title)); if (o.detail.isNotEmpty()) appendLine("      ${o.detail}") } }
        println(report)
        File("build/reports/drills").apply { mkdirs() }.resolve("drill-report.txt").writeText(report)
        val bad = outs.filter { it.status == "FAIL" }
        if (bad.isNotEmpty()) fail("${bad.size} drill(s) FAIL:\n" + bad.joinToString("\n") { "${it.id}: ${it.detail}" })
    }
}
