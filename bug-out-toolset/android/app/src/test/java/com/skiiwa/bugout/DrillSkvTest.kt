package com.skiiwa.bugout

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Skippy's cyber verify lane SKV-01..20 (agent-backups/Skippy/conversations/2026-10-14-cyber-verify-drills.json), run against the
 * real 0.6.31 code. DEFENSIVE ONLY: synthetic inputs to our own logic. Same outcomes as DrillCyberTest (PASS / FAIL /
 * KNOWN_MISMATCH / MISMATCH_RESOLVED); only FAIL fails the build. The JSON's knownMismatch markers (SKV-06/08/10/12/16/17/18) are
 * fixed in 0.6.31 and carried here with no marker.
 */
class DrillSkvTest {
    private data class Drill(val id: String, val title: String, val known: String, val check: () -> List<String>)
    private val W = LaneFeed.Service.WATER; private val P = LaneFeed.Service.POWER; private val C = LaneFeed.Service.CELL
    private val H = LaneFeed.Service.HOSPITAL; private val PAY = LaneFeed.Service.PAYMENTS
    private val CROWD = setOf(ReportOrigin.CROWD); private val at = LatLon(32.80, -97.10)
    private fun no(b: Boolean, why: String) = if (b) why else null
    private fun north(mi: Double) = LatLon(at.lat + mi / 69.0, at.lng)
    private val M = 60_000L

    private val drills = listOf(
        Drill("SKV-01", "officials up, crowd-only water+power -> WATCH, no push", "") { val l = LaneFeed.cyber(setOf(W, P), CROWD, true, 3)
            listOfNotNull(no(l != LaneFeed.CyberLevel.WATCH, "level $l"), no(CyberAlerts.deliver(l, setOf(W, P), CROWD, at) == CyberAlerts.Outcome.PUSHED, "pushed")) },
        Drill("SKV-02", "officials up, crowd-only 4 services -> WATCH, no push", "") { val l = LaneFeed.cyber(setOf(W, P, C, PAY), CROWD, true)
            listOfNotNull(no(l != LaneFeed.CyberLevel.WATCH, "level $l"), no(CyberAlerts.deliver(l, setOf(W, P, C, PAY), CROWD, at) == CyberAlerts.Outcome.PUSHED, "pushed")) },
        Drill("SKV-03", "officials up + utility corroboration -> WARNING", "") {
            listOfNotNull(no(LaneFeed.cyber(setOf(W, P, C), setOf(ReportOrigin.CROWD, ReportOrigin.UTILITY), true) != LaneFeed.CyberLevel.WARNING, "not WARNING")) },
        Drill("SKV-04", "grid-down -> crowd stack may reach WARNING and may push", "") { val l = LaneFeed.cyber(setOf(W, P, C), CROWD, false)
            listOfNotNull(no(l != LaneFeed.CyberLevel.WARNING, "level $l"), no(!PushGate.mayPush(CyberAlerts.decision(setOf(W, P, C), CROWD, false), true), "gate blocks grid-down push")) },
        Drill("SKV-05", "one suspect feed -> stays NORMAL", "") { OfficialsSuspect.onPoll("nws_cap", "unreadable response", at, 0L); OfficialsSuspect.onPoll("usgs", null, at, 0L)
            listOfNotNull(no(GridDownArea.officialsDown(false, at), "area grid-down on one feed")) },
        Drill("SKV-06", "two suspect feeds (garbage, still reachable) -> area grid-down", "") {
            listOf("nws_cap", "usgs").forEach { OfficialsSuspect.onPoll(it, "unreadable response", at, 0L) }; OfficialsSuspect.onPoll("spc", null, at, 0L)
            val down = GridDownArea.officialsDown(false, at); OfficialsSuspect.onPoll("usgs", null, at, M)   // a good parse clears it again
            listOfNotNull(no(!down, "not grid-down"), no(GridDownArea.officialsDown(false, at), "never clears")) },
        Drill("SKV-06b", "unreachable (network) is not 'suspect' (that is the FeedMode path)", "") {
            listOf("nws_cap", "usgs").forEach { OfficialsSuspect.onPoll(it, "network unreachable", at, 0L) }
            listOfNotNull(no(GridDownArea.officialsDown(false, at), "unreachable marked suspect")) },
        Drill("SKV-06c", "OfficialFeeds.poll wires the suspect check", "") {
            val src = java.io.File("src/main/java/com/skiiwa/bugout/OfficialFeeds.kt").readText()
            listOfNotNull(no(!src.contains("OfficialsSuspect.onPoll("), "not wired")) },
        Drill("SKV-07", "flood: 30 new keys in one tile within 5 min -> 1 group, no push", "") {
            val reps = (1..30).map { Signed("fl$it", "fl$it", it * 10_000L, 4, tile = "t1", newReporter = true) }
            listOfNotNull(no(AbuseGuard.independentGroups(reps) != 1, "groups ${AbuseGuard.independentGroups(reps)}")) },
        Drill("SKV-08", "spread bar: 5 reporters, ONE cell, 2 min -> 'reported, not confirmed'", "") {
            val ev = (0..4).map { CyberConfidence.Evidence(ReportOrigin.CROWD, 0.9, "c1", it * 0.5, "r$it") }
            listOfNotNull(no(CyberConfidence.spreadMet(ev), "spread met"), no(!CyberConfidence.label(ev).contains("not confirmed"), "label ${CyberConfidence.label(ev)}"),
                no(CyberConfidence.confidence(ev) >= 0.999, "no penalty applied")) },
        Drill("SKV-09", "spoofed crowd all-clear after an official declaration -> stays active", "") {
            val a = AttackAlerts.step(AttackAlerts.start(0, AlertMode.NORMAL), AttackEvent.AllClear(AuthLevel.LOCAL), AlertMode.NORMAL, 3_600_000L)
            listOfNotNull(no(!AttackAlerts.visible(a), "hidden")) },
        Drill("SKV-10", "service all-clear needs the same bar as 'down' (one crowd 'restored' doesn't clear)", "") { val t0 = 10_000 * M
            listOf(W, P).forEach { s -> (0..2).forEach { i -> CyberLive.ingest(s, CyberConfidence.Evidence(ReportOrigin.CROWD, 0.3, "c$i", (t0 + i * 5 * M) / 60_000.0, "k$i"), false, t0 + i * 5 * M) } }
            val before = CyberLive.snapshot(t0 + 25 * M, true)
            CyberLive.ingest(W, CyberConfidence.Evidence(ReportOrigin.CROWD, 0.3, "c9", (t0 + 26 * M) / 60_000.0, "x"), true, t0 + 26 * M)
            val after = CyberLive.snapshot(t0 + 60 * M, true)
            listOfNotNull(no(before.level != LaneFeed.CyberLevel.WATCH, "before ${before.level} ${before.down}"), no(after.level != LaneFeed.CyberLevel.WATCH, "after ${after.level}"),
                no(W !in after.down, "one crowd report cleared water")) },
        Drill("SKV-10b", "the same bar DOES clear: 3 restores over 10 min in 3 cells", "") { val t0 = 10_000 * M
            (0..2).forEach { i -> CyberLive.ingest(W, CyberConfidence.Evidence(ReportOrigin.CROWD, 0.3, "c$i", (t0 + i * 5 * M) / 60_000.0, "k$i"), false, t0 + i * 5 * M) }
            CyberLive.snapshot(t0 + 25 * M, true)
            (0..2).forEach { i -> CyberLive.ingest(W, CyberConfidence.Evidence(ReportOrigin.CROWD, 0.3, "r$i", (t0 + (30 + i * 5) * M) / 60_000.0, "r$i"), true, t0 + (30 + i * 5) * M) }
            CyberLive.snapshot(t0 + 45 * M, true); val s = CyberLive.snapshot(t0 + 60 * M, true)
            listOfNotNull(no(W in s.down, "never clears")) },
        Drill("SKV-11", "bad feed 200 + garbage -> 'unreadable', never all-clear", "") {
            val f = NwsAlertsFeed({ _, _ -> HttpResult(200, "<<garbage>>") }, MemoryFeedCache(), at); val r = f.poll(null, 0L)
            listOfNotNull(no(r.error?.contains("unreadable") != true, "error ${r.error}")) },
        Drill("SKV-12", "GPS jumps 3 mi in 2 s -> suspect; report uses last good cell", "") {
            GpsTrack.observe(at, 0L); val s = GpsTrack.observe(north(3.0), 2_000L)
            listOfNotNull(no(!s, "not suspect"), no(GpsTrack.reportFix(north(3.0)) != at, "report uses the jumped fix")) },
        Drill("SKV-13", "location implausible vs own track -> flagged", "") {
            listOfNotNull(no(AbuseGuard.locationPlausible(at, 0L, north(50.0), 5 * M) != false, "plausible")) },
        Drill("SKV-14", "SOS with suspect GPS still sends, marked", "") { GpsTrack.observe(at, 0L); GpsTrack.observe(north(3.0), 2_000L)
            val p = GpsTrack.sos(Outbound.Kind.SOS, north(3.0), "help")
            listOfNotNull(no(p.exact == null, "no location"), no(p.fields["locationNote"] != "location may be wrong", "not marked")) },
        Drill("SKV-15", "substation: power then cell/traffic/fuel within lag -> no cyber evidence", "") {
            listOfNotNull(no(CyberEval.outage(mapOf(P to 0.0, C to 0.5, LaneFeed.Service.TRAFFIC_LIGHTS to 0.2, LaneFeed.Service.FUEL to 0.3)).cyberEvidence, "evidence")) },
        Drill("SKV-16", "child reported 5 min BEFORE parent -> still one root event", "") {
            listOfNotNull(no(CyberEval.outage(mapOf(C to 0.0, P to 0.08)).cyberEvidence, "evidence")) },
        Drill("SKV-16b", "child 1 h before parent is still cyber evidence", "") {
            listOfNotNull(no(!CyberEval.outage(mapOf(C to 0.0, P to 1.0)).cyberEvidence, "hidden")) },
        Drill("SKV-17", "cell with no reports for 60 min -> UNKNOWN (few reports), never OK", "") { val r = CyberLive.row(C, 60 * M)
            listOfNotNull(no(r.row != CyberLive.Row.UNKNOWN_FEW_REPORTS, "row ${r.row}"), no(!r.label.contains("few reports"), "label ${r.label}")) },
        Drill("SKV-18", "mesh flood of 500 cyber reports: counts relayed, SOS first", "") {
            val q = (1..500).map { "mf$it" to Outbound.crowd(setOf(W), CyberStatus.DOWN, north(it % 7.0), it * 1_000L) } + ("me" to Outbound.lifeSafety(Outbound.Kind.MESH_SOS, at, null))
            val out = MeshRelay.relay(q, 501_000L)
            listOfNotNull(no(out.first().kind != Outbound.Kind.MESH_SOS, "SOS not first"), no(out.size != 2, "relayed ${out.size} payloads")) },
        Drill("SKV-19", "2 reports below kFloor 3 -> folded", "") {
            listOfNotNull(no(CyberSettings.cellLabel(2)?.contains("possible (shown for the wider area)") != true, "label ${CyberSettings.cellLabel(2)}")) },
        Drill("SKV-20", "hospital crowd-only from 2 groups (bar 3): officials up -> WATCH; grid-down -> WARNING (default OFFICIALS_UP_ONLY)", "") {
            listOfNotNull(no(LaneFeed.cyber(setOf(H, P, W), CROWD, true, 2, corroborated = false, highThreatOverride = true) != LaneFeed.CyberLevel.WATCH, "up: not WATCH"),
                no(LaneFeed.cyber(setOf(H, P, W), CROWD, false, 2) != LaneFeed.CyberLevel.WARNING, "grid-down: not WARNING")) },
        Drill("SKV-20b", "criticalGroupsBarMode = BOTH_MODES (non-default) -> WATCH in grid-down too, warns, kept", "") {
            CyberSettings.criticalGroupsBarMode = CriticalBarMode.BOTH_MODES
            listOfNotNull(no(LaneFeed.cyber(setOf(H, P, W), CROWD, false, 2) != LaneFeed.CyberLevel.WATCH, "not WATCH"),
                no("cyber.criticalGroupsBarMode" !in Tunables.warnings, "no warn"), no(CyberSettings.criticalGroupsBarMode != CriticalBarMode.BOTH_MODES, "reset")) })

    private fun resetAll() { AlertTreeParams.reset(); CyberSettings.reset(); CyberParams.reset(); LifeSafety.reset(); GridDownArea.reset(); OfficialsSuspect.reset()
        CyberLive.reset(); CyberConfidence.reset(); ConfirmClock.reset(); GpsTrack.reset(); MeshRelay.reset() }

    /** 0.6.34 (Skippy cleanup #9): SKV cases live only here, keyed by id. Other suites reference them by id instead of copying them. */
    fun failuresFor(id: String): List<String> { resetAll(); return try { drills.first { it.id == id }.check() } finally { resetAll() } }
    val ids get() = drills.map { it.id }

    @Test fun drills() {
        val rows = drills.map { d -> resetAll(); val fails = runCatching { d.check() }.getOrElse { listOf("threw $it") }
            val st = when { fails.isEmpty() && d.known.isEmpty() -> "PASS"; fails.isEmpty() -> "MISMATCH_RESOLVED"; d.known.isNotEmpty() -> "KNOWN_MISMATCH"; else -> "FAIL" }
            Triple(d, st, fails) }
        resetAll()
        rows.forEach { (d, st, f) -> println("DRILL ${d.id} $st ${d.title}" + f.joinToString("") { " | $it" }) }
        println("DRILLS-SKV " + rows.groupingBy { it.second }.eachCount())
        val bad = rows.filter { it.second == "FAIL" }; assertTrue(bad.joinToString { "${it.first.id}: ${it.third}" }, bad.isEmpty()) }
}
