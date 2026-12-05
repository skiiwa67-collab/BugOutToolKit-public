package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.27: Perseus REVIEW-0.6.25 #1-#7, Da Vinci Legend notes, scenario v5 icons. DEFENSIVE ONLY. */
class V0627Test {
    @Before fun up() { AlertTreeParams.reset(); AbuseParams.reset(); CyberSettings.reset(); GridDownArea.reset(); CrowdIntake.reset(); OfficialIntake.reset()
        Tunables.warnings.clear(); AlertMapLayer.items.clear() }
    @After fun down() = up()
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val me = LatLon(44.98, -93.27); private val far = LatLon(32.78, -96.80)
    private fun hub(sent: MutableList<AlertDecision>) = AlertHub(FeedMode()) { sent += it }

    // #1 per-area grid-down
    @Test fun p1_perAreaGridDown() { val sent = mutableListOf<AlertDecision>(); val h = hub(sent)
        assertFalse(h.officialsDown(me)); GridDownArea.markSuspect(me)
        assertTrue(h.officialsDown(me)); assertFalse(h.officialsDown(far)); assertFalse(h.officialsDown(null))
        CyberSettings.suspectFeedMeansGridDown = false; assertFalse(h.officialsDown(me)); CyberSettings.suspectFeedMeansGridDown = true
        AlertTreeParams.gridDownScope = GridDownScope.APP_WIDE; assertFalse(h.officialsDown(me)); AlertTreeParams.gridDownScope = GridDownScope.PER_AREA
        val solo = AlertDecision(AlertLevel.TOP, "x", setOf(SourceKind.CROWD), treeSoloPush = true)
        assertTrue(h.pushThreat(solo, "t1", "r1", false, 0L, at = me)); assertFalse(h.pushThreat(solo.copy(text = "y"), "t2", "r2", false, 0L, at = far)) }
    @Test fun p1_liveCallersUsePerArea() { val m = src("MainActivity.kt")
        assertFalse(m.contains("feedMode.officialsDown()")); assertEquals(2, Regex("hub\\.officialsDown\\(fix\\?\\.at\\)").findAll(m).count()) }

    // #2 crowd intake
    private fun rep(id: String = "r1", reporter: String = "k1", ts: Long = 1_000_000L, sev: Int = 5, record: TrackRecord? = TrackRecord(10, 0),
                    revoked: Boolean = false, lastFix: LatLon? = me, lastFixMs: Long? = 1_000_000L, at: LatLon = me) =
        CrowdIntake.Report(Signed(id, reporter, ts, sev), at, "Tornado", "tornado", AlertLogicTree.coneFromLabel("inside", -1.0, "toward"),
            record = record, revoked = revoked, history = (1..5).map { AbuseGuard.Confirm("c$it", 1.0, true) }, lastFix = lastFix, lastFixMs = lastFixMs, highThreat = true)
    @Test fun p2_revokedNeverReachesHub() { val sent = mutableListOf<AlertDecision>(); GridDownArea.markSuspect(me)
        assertEquals(CrowdIntake.Verdict.NOT_ALLOWED, CrowdIntake.intake(rep(revoked = true), me, 1_000_000L, hub(sent))); assertTrue(sent.isEmpty()) }
    @Test fun p2_blockedAndNewOptOut() { val sent = mutableListOf<AlertDecision>()
        assertEquals(CrowdIntake.Verdict.NOT_ALLOWED, CrowdIntake.intake(rep(id = "b", record = TrackRecord(0, 9)), me, 1_000_000L, hub(sent)))
        AlertTreeParams.newReporterOptIn = false
        assertEquals(CrowdIntake.Verdict.NOT_ALLOWED, CrowdIntake.intake(rep(id = "n", record = null), me, 1_000_000L, hub(sent))); assertTrue(sent.isEmpty()) }
    @Test fun p2_replayStaleImplausible() { val sent = mutableListOf<AlertDecision>(); val h = hub(sent)
        CrowdIntake.intake(rep(id = "dup"), me, 1_000_000L, h)
        assertEquals(CrowdIntake.Verdict.REPLAY, CrowdIntake.intake(rep(id = "dup"), me, 1_000_001L, h))
        assertEquals(CrowdIntake.Verdict.STALE, CrowdIntake.intake(rep(id = "old", ts = 0L), me, 1_000_000L + 3_600_000L * 2, h))
        assertEquals(CrowdIntake.Verdict.IMPLAUSIBLE_LOCATION, CrowdIntake.intake(rep(id = "far", lastFix = far, lastFixMs = 1_000_000L), me, 1_000_000L, h)) }
    @Test fun p2_trustedReportPushesInGridDownArea() { val sent = mutableListOf<AlertDecision>(); GridDownArea.markSuspect(me)
        assertEquals(CrowdIntake.Verdict.PUSHED, CrowdIntake.intake(rep(id = "ok"), me, 1_000_000L, hub(sent))); assertEquals(1, sent.size) }
    @Test fun p2_noHistoryMeansZeroTrust() { val i = rep(id = "z").copy(history = emptyList())
        assertEquals(0.0, AbuseGuard.newReporterWeight(AbuseGuard.trustScore(i.history), false), 1e-9) }

    // #3 photo outbox
    @Test fun p3_onlyOutboxUploads() {
        val dir = java.io.File("src/main/java/com/skiiwa/bugout")
        val offenders = dir.listFiles()!!.filter { it.name != "CrowdIntake.kt" && it.name.endsWith(".kt") }.filter { f -> val t = f.readText()
            t.contains(".upload(") || t.contains("uploader") || Regex("(HttpURLConnection|OkHttp|Retrofit)[\\s\\S]{0,400}(jpeg|jpg|JPEG|image/)").containsMatchIn(t) }
        assertTrue("other upload paths: ${offenders.map { it.name }}", offenders.isEmpty())
        val v = src("CrowdIntake.kt"); assertTrue(v.contains("PhotoShare.prepareAsync(") && v.contains("PhotoShare.prepare(")) }
    @Test fun p3_outboxNeverSendsWithoutPipeline() { var n = 0; val old = PhotoOutbox.uploader; val c0 = PhotoShare.consentShown
        try { PhotoOutbox.uploader = PhotoOutbox.Uploader { _, _ -> n++ }; PhotoShare.consentShown = false
            val p = PhotoOutbox.shareBlocking("p", byteArrayOf(0xFF.toByte(), 0xD8.toByte()), me, false)
            assertEquals(PhotoState.OFF, p.state); assertEquals(0, n)
        } finally { PhotoOutbox.uploader = old; PhotoShare.consentShown = c0 } }

    // #4 officials through the tree
    private fun item(level: AlertLevel, id: String) = OfficialItem("nws", id, AlertDecision(level, "Warning $id", setOf(SourceKind.OFFICIAL)), null, me, null, null, null)
    @Test fun p4_officialPossibleShownNotDropped() { val sent = mutableListOf<AlertDecision>(); val h = hub(sent)
        assertFalse(AlertLogicTree.run(OfficialIntake.treeInput(item(AlertLevel.POSSIBLE, "a"), me, true), h))
        assertTrue(AlertMapLayer.items.any { it.decision.text == "Warning a" })
        assertTrue(AlertLogicTree.run(OfficialIntake.treeInput(item(AlertLevel.TOP, "b"), me, true), h)); assertEquals(1, sent.size)
        assertTrue(src("FeedWiring.kt").contains("OfficialIntake.treeInput")); assertFalse(src("FeedWiring.kt").contains("hub.pushOnce(")) }

    // #5 radius number field, warn not clamp
    @Test fun p5_radiusAbove10Kept() { AlertTreeParams.noTrackRadiusMi = 25.0
        assertEquals(25.0, AlertTreeParams.noTrackRadiusMi, 0.0); assertTrue("noTrackRadiusMi" in Tunables.warnings)
        assertTrue(src("AlertLogicTree.kt").contains("Num(\"No-track radius (mi, any value)\"")) }
    // #6 Close pill: top padding
    @Test fun p6_closePillTopPadding() { val s = src("MyPlansScreen.kt"); assertFalse(s.contains("end = 72.dp")); assertTrue(s.contains("top = MyPlans.closePillClearDp.dp"))
        MyPlans.closePillClearDp = 10; assertTrue("closePillClearDp" in Tunables.warnings); assertEquals(10, MyPlans.closePillClearDp); MyPlans.closePillClearDp = 56 }
    // #7 single atomic set in reset
    @Test fun p7_resetSetsOverrideOnce() { val body = src("AlertLogicTree.kt").substringAfter("fun reset()").substringBefore("\n}")
        assertEquals(1, Regex("crowdOverrideWhileOfficialsUp = ").findAll(body).count()); AlertTreeParams.crowdOverrideWhileOfficialsUp = false
        AlertTreeParams.reset(); assertTrue(AlertTreeParams.crowdOverrideWhileOfficialsUp) }
    @Test fun sensitivityNamesKept() = assertEquals(listOf("LOW", "NORMAL", "HIGH"), AlertSensitivity.entries.map { it.name })

    // Da Vinci Legend
    @Test fun legend() { val m = src("MainActivity.kt")
        assertFalse(m.contains("Da Vinci disaster-icons-v5")); assertEquals("Disaster icons", LegendKey.HEADER)
        assertEquals(listOf("adult", "kid", "dog", "can't make it"), LegendKey.FAMILY); assertEquals(7, LegendKey.ROUTES.size)   // 0.6.29: + BLOCKED, MY PIN
        assertEquals(listOf(false, false, true, true, false, false, true), LegendKey.ROUTES.map { it.dashed })
        assertTrue(m.contains("if (BuildConfig.DEBUG || showArt) DropdownMenuItem({ Text(if (showArt) \"Live view\" else \"Art (concept)\")")) }
    @Test fun scenarioV5Icons() { assertEquals(R.drawable.ic_disaster_pandemic, ScenarioIcons.icon(Scenario.PANDEMIC))
        assertEquals(R.drawable.ic_disaster_outage, ScenarioIcons.icon(Scenario.GRID)); assertEquals(R.drawable.ic_disaster_emp, ScenarioIcons.icon(Scenario.EMP))
        assertEquals(R.drawable.ic_disaster_boil_water, ScenarioIcons.icon(Scenario.WATER)) }
}
