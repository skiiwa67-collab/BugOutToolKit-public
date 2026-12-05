package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.31: receiver transports, photo server, dependency lags, CyberLive flow, cyber dial-back + PushGate, UI wiring. */
class V0631Test {
    private val at = LatLon(32.80, -97.10); private val M = 60_000L
    private val W = LaneFeed.Service.WATER; private val P = LaneFeed.Service.POWER; private val C = LaneFeed.Service.CELL
    private fun src(f: String) = java.io.File("src/main/java/com/skiiwa/bugout/$f").readText()
    @Before @After fun reset() { CrowdReceiver.reset(); ReceiverTransports.reset(); CyberLive.reset(); CyberSettings.reset(); CyberParams.reset()
        CyberConfidence.reset(); ConfirmClock.reset(); AlertTreeParams.reset(); GpsTrack.reset(); MeshRelay.reset(); PhotoOutbox.configure(""); Tunables.warnings.clear() }

    // queue #1: receiver transports
    @Test fun inbox_drainsRenamesNeverDeletes() { val d = java.nio.file.Files.createTempDirectory("inbox").toFile()
        java.io.File(d, "a.json").writeText("{}"); java.io.File(d, "b.txt").writeText("x")
        val got = mutableListOf<String>(); assertEquals(1, ReceiverTransports.DirTransport(d).drain { got += it })
        assertEquals(listOf("{}"), got); assertTrue(java.io.File(d, "a.json.done").exists()); assertTrue(java.io.File(d, "b.txt").exists()) }
    @Test fun https_onlyHttpsIsFetched() { var calls = 0; val t = ReceiverTransports.HttpsPollTransport({ "http://x" }, { _, _ -> calls++; HttpResult(200, "[]") })
        assertEquals(0, t.pollOnce { }); assertEquals(0, calls)
        ReceiverTransports.setServer("http://x"); assertTrue("crowd.receiverUrl" in Tunables.warnings); assertEquals("http://x", ReceiverTransports.serverUrl); assertFalse(ReceiverTransports.serverOn) }
    @Test fun https_arrayIsSplitAndRouted() { val got = mutableListOf<String>()
        val t = ReceiverTransports.HttpsPollTransport({ "https://r.example" }, { _, _ -> HttpResult(200, """[{"a":1},{"b":2}]""") })
        assertEquals(2, t.pollOnce { got += it }); assertEquals(2, got.size)
        val down = ReceiverTransports.HttpsPollTransport({ "https://r.example" }, { _, _ -> HttpResult(-1, null) }); assertEquals(0, down.pollOnce { })
        assertTrue(ReceiverTransports.lastStatus.contains("unreachable")) }
    @Test fun route_cyberGoesToCyberLive_wireCantClaimOfficial() {
        val v = ReceiverTransports.route("""{"kind":"cyber","service":"WATER","status":"DOWN","reporter":"k1","origin":"OFFICIAL","cell":"c1"}""", at, 0L)
        assertEquals("ACCEPTED", v); val r = CyberLive.row(W, 0L); assertEquals(CyberLive.Row.REPORTED_NOT_CONFIRMED, r.row)
        assertEquals(0.3 * 0.8, r.confidence, 1e-9) }   // crowd, unknown reporter trust, spread penalty: not official
    @Test fun route_revokedAndMalformed() { CrowdReceiver.revoked += "bad"
        assertEquals("REVOKED", ReceiverTransports.route("""{"kind":"cyber","service":"WATER","reporter":"bad"}""", at, 0L))
        assertEquals("MALFORMED", ReceiverTransports.route("""{"kind":"cyber","service":"NOPE","reporter":"x"}""", at, 0L)) }
    @Test fun receiverStartUsesRoute() { assertTrue(src("CrowdReceiver.kt").contains("ReceiverTransports.route(it, me())")); assertTrue(src("MainActivity.kt").contains("ReceiverTransports.start(ctx.filesDir)")) }

    // queue #1: photo server (still only through PhotoOutbox)
    @Test fun photo_blankOrHttpStaysOnPhone() { PhotoOutbox.configure(""); assertFalse(PhotoOutbox.connected)
        PhotoOutbox.configure("http://p"); assertFalse(PhotoOutbox.connected); assertTrue("photo.endpoint" in Tunables.warnings)
        PhotoOutbox.configure("https://p.example/up"); assertTrue(PhotoOutbox.connected); assertFalse("photo.endpoint" in Tunables.warnings) }
    @Test fun photo_httpsPostsStrippedJpegAndCellOnly() { val sent = java.util.concurrent.LinkedBlockingQueue<Map<String, String>>()
        val up = PhotoOutbox.HttpsPhotoUploader("https://p.example/up") { _, _, h -> sent += h; 201 }
        up.upload(SharedPhoto("p1", PhotoState.READY, cell = LatLon(32.8, -97.1)), byteArrayOf(1, 2))
        val h = sent.poll(5, java.util.concurrent.TimeUnit.SECONDS)!!
        assertEquals("32.8000,-97.1000", h["X-BugOut-Cell"]); assertEquals("image/jpeg", h["Content-Type"])
        Thread.sleep(50); assertTrue(PhotoOutbox.lastResult.contains("sent")) }

    // Helios #5: dependency lags (Chris: power->cell 4 h, power->water 2 h, tunable)
    @Test fun lags_defaultsAndTunable() { assertEquals(4.0, CyberSettings.lagFor(C), 0.0); assertEquals(2.0, CyberSettings.lagFor(W), 0.0)
        assertEquals(1.0, CyberSettings.lagFor(LaneFeed.Service.FUEL), 0.0)
        assertFalse(CyberEval.outage(mapOf(P to 0.0, C to 3.9)).cyberEvidence); assertTrue(CyberEval.outage(mapOf(P to 0.0, C to 4.1)).cyberEvidence)
        assertFalse(CyberEval.outage(mapOf(P to 0.0, W to 2.0)).cyberEvidence); assertTrue(CyberEval.outage(mapOf(P to 0.0, W to 2.1)).cyberEvidence)
        CyberSettings.setChildLag(C, 30.0); assertTrue("cyber.childLagH.cell" in Tunables.warnings); assertEquals(30.0, CyberSettings.lagFor(C), 0.0) }

    // FLOWS slice: confirm -> stack -> level -> delivery
    private fun three(s: LaneFeed.Service, t0: Long) = (0..2).forEach { i -> CyberLive.ingest(s, CyberConfidence.Evidence(ReportOrigin.CROWD, 0.3, "c$i", (t0 + i * 5 * M) / 60_000.0, "k$i"), false, t0 + i * 5 * M) }
    @Test fun flow_notConfirmedBefore10min_thenDown() { val t0 = 1000 * M; three(W, t0)
        assertEquals(CyberLive.Row.REPORTED_NOT_CONFIRMED, CyberLive.row(W, t0 + 10 * M).row)
        CyberLive.tick(t0 + 19 * M); assertEquals(CyberLive.Row.REPORTED_NOT_CONFIRMED, CyberLive.row(W, t0 + 19 * M).row)
        CyberLive.tick(t0 + 20 * M); assertEquals(CyberLive.Row.DOWN, CyberLive.row(W, t0 + 20 * M).row) }
    @Test fun flow_gridDownWarningPushesThroughGate() { val t0 = 1000 * M; listOf(W, P, C).forEach { three(it, t0) }
        val sent = mutableListOf<AlertDecision>(); val fm = FeedMode(); val hub = AlertHub(fm) { sent += it }
        GridDownArea.reset(); OfficialsSuspect.reset(); listOf("nws", "usgs").forEach { OfficialsSuspect.onPoll(it, "unreadable response", at, t0) }   // area grid-down
        val (sn, out) = CyberLive.evaluate(t0 + 25 * M, at, hub)
        assertEquals(LaneFeed.CyberLevel.WARNING, sn.level); assertEquals(W, sn.root)
        assertEquals(CyberAlerts.Outcome.PUSHED, out); assertEquals(1, sent.size)
        GridDownArea.reset(); OfficialsSuspect.reset()
        assertEquals(CyberAlerts.Outcome.GATED, CyberAlerts.deliver(sn.level, sn.down, sn.origins, at, AlertHub { fail("officials up: crowd-only must not push") })) }
    @Test fun flow_ownReportsAloneNeverPushBack() { val t0 = 1000 * M
        CyberLive.ingestOwn(setOf(W, P, C), CyberStatus.DOWN, at, t0); CyberLive.tick(t0 + 11 * M)
        val (sn, out) = CyberLive.evaluate(t0 + 11 * M, at, AlertHub { fail("pushed") })
        assertTrue(sn.onlyMine); assertNotEquals(CyberAlerts.Outcome.PUSHED, out) }
    @Test fun alerts_lowSensitivityMutesNonCriticalOnly() { AlertTreeParams.alertSensitivity = AlertSensitivity.LOW
        assertEquals(CyberAlerts.Outcome.MUTED_TO_MAP, CyberAlerts.deliver(LaneFeed.CyberLevel.WATCH, setOf(W, P), setOf(ReportOrigin.CROWD), at, AlertHub { }))
        assertNotEquals(CyberAlerts.Outcome.MUTED_TO_MAP, CyberAlerts.deliver(LaneFeed.CyberLevel.WARNING, setOf(W, P, C), setOf(ReportOrigin.OFFICIAL), at, AlertHub { })) }

    // UI wiring
    @Test fun ui_statusCardAndSettings() { assertTrue(src("MainActivity.kt").contains("CyberStatusCard(")); val u = src("CyberUi.kt")
        assertTrue(u.contains("Power → cell outage lag\"") && u.contains("Power → water outage lag\"") && u.contains("suffix = { Text(\"hours\"") && u.contains("Your photo server")) }
    @Test fun version() { val g = java.io.File("build.gradle.kts").readText(); assertTrue(g.contains("versionCode = 143") && g.contains("versionName = \"0.6.97\"")) }

    // 0.6.32: persistence across restarts
    @Test fun persist_roundTripKeepsConfirmation() { val f = java.io.File(java.nio.file.Files.createTempDirectory("cl").toFile(), "cyber-live.json")
        CyberLive.load(f); val t0 = 1000 * M; listOf(W, P).forEach { three(it, t0) }; CyberLive.tick(t0 + 25 * M)
        assertTrue(f.exists()); val before = CyberLive.snapshot(t0 + 26 * M, true)
        CyberLive.reset(); assertEquals(LaneFeed.CyberLevel.NONE, CyberLive.snapshot(t0 + 26 * M, true).level)   // "restart"
        CyberLive.load(f); val after = CyberLive.snapshot(t0 + 26 * M, true)
        assertEquals(before.level, after.level); assertEquals(before.down, after.down); assertEquals(LaneFeed.CyberLevel.WATCH, after.level) }
    @Test fun persist_corruptFileIgnored() { val f = java.io.File(java.nio.file.Files.createTempDirectory("cl").toFile(), "cyber-live.json"); f.writeText("{nope")
        CyberLive.load(f); assertEquals(LaneFeed.CyberLevel.NONE, CyberLive.snapshot(0L, true).level) }
    @Test fun criticalBarMode_persistsAndWarns() { assertEquals(CriticalBarMode.OFFICIALS_UP_ONLY, CyberSettings.criticalGroupsBarMode)
        assertTrue(src("CyberUi.kt").contains("Hospital/911 needs \${CyberSettings.criticalMinIndependentGroups} groups in grid-down too")); assertTrue(src("MainActivity.kt").contains("CyberLive.load(")) }
}
