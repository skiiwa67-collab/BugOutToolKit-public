package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0620Test {
    private val M = 60_000L; private val base = LatLon(32.78, -96.80)
    private fun gr(id: String, key: String, t: Long, at: LatLon = base) = GroundReport(id, key, null, at, t, null, null, Provenance(key, id), -3_600_000L * (key.hashCode().mod(97) + 10))
    private fun two() = AlertThresholds.fuse(listOf(gr("a", "k1", 0), gr("b", "k2", 40_000, LatLon(32.797, -96.80))))
    private fun feed(lastGood: Long) = FeedHealth("nws_cap", lastGood, 5.0, true)
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    // ---- tinkabot HIGH: notifier + PushGate wired, integration ----
    @Test fun crowdOnlyNoNotificationWhileOfficialsUp_pushesInGridDown() {
        val sent = mutableListOf<AlertDecision>(); val hub = AlertHub(FeedMode()) { sent += it }
        val crowd = AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD), two())
        assertEquals(2, crowd.crowd!!.groups)
        hub.updateFeeds(listOf(feed(0)), 1 * M); assertFalse(hub.feedMode.officialsDown())
        assertFalse(hub.pushOnce(crowd)); assertTrue(sent.isEmpty())
        hub.updateFeeds(listOf(feed(0)), 11 * M); hub.updateFeeds(listOf(feed(0)), 21 * M); assertTrue(hub.feedMode.officialsDown())
        assertTrue(hub.pushOnce(crowd)); assertEquals(1, sent.size) }
    @Test fun appUsesOfficialFeedsModeAsGridDownSignal() { assertSame(AppAlerts.officialFeeds.mode, AppAlerts.hub.feedMode) }
    @Test fun noNotificationPathBypassesGate() {
        File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name.endsWith(".kt") && it.name != "AppAlerts.kt" }.forEach { f ->
            val t = f.readText(); assertFalse(f.name, t.contains(".notify(") || t.contains("NotificationManagerCompat") || t.contains("NotificationManager")) }
        assertTrue(src("AppAlerts.kt").contains("AlertNotifier({ feedMode.officialsDown() }")) }
    @Test fun gridDownDocsAppWide() { val p = src("PushGate.kt"); assertTrue(p.contains("app-wide FeedMode"));   // 0.6.27: app-wide + per-area (GridDownArea)
         assertFalse(p.contains("per-area grid-down detection")) }

    // ---- official feeds wiring ----
    private class FakeFeed(override val feedId: String, val items: List<OfficialItem>, override val alerting: Boolean = true) : OfficialFeed {
        override val expectedIntervalMin = 2.0; override val live = true; var polls = 0
        override fun poll(prev: FeedHealth?, nowMs: Long): FeedResult { polls++; return FeedResult(feedId, items, FeedHealth(feedId, nowMs, 2.0, alerting), false, nowMs) } }
    @Test fun feedCyclePushesOfficialThroughGateAndRespectsDue() {
        val it1 = OfficialItem("nws_cap", "1", FeedText.official(AlertLevel.TOP, "Tornado Warning"), null, base, 0, null, "x")
        val ff = FakeFeed("nws_cap", listOf(it1)); val feeds = OfficialFeeds(listOf(ff)); val sent = mutableListOf<AlertDecision>()
        val cyc = FeedCycle(feeds, AlertHub(feeds.mode) { sent += it }, { _, _ -> HttpResult(500, null) })
        assertEquals(1, cyc.run(0, null)); assertEquals(1, cyc.run(30_000, null).let { sent.size })
        assertEquals(1, ff.polls); cyc.run(2 * M, null); assertEquals(2, ff.polls); assertEquals(1, sent.size) }
    @Test fun defaultsIntervals() { assertEquals(2.0, OfficialFeedParams.nwsIntervalMin, 0.0); assertEquals(1.0, OfficialFeedParams.usgsIntervalMin, 0.0)
        assertEquals(2.0, OfficialFeedParams.ipawsIntervalMin, 0.0); assertEquals(15.0, OfficialFeedParams.hospIntervalMin, 0.0) }
    @Test fun nwsSeverityDefaults() { val n = NwsAlertsFeed({ _, _ -> HttpResult(500, null) }, MemoryFeedCache())
        assertEquals(AlertLevel.TOP, n.severityLevel["Extreme"]); assertEquals(AlertLevel.TOP, n.severityLevel["Severe"])
        assertEquals(AlertLevel.WATCH, n.severityLevel["Moderate"]); assertEquals(AlertLevel.POSSIBLE, n.severityLevel["Minor"]) }
    @Test fun ipawsDefaultsAreSettings() { assertTrue(OfficialFeedParams.ipawsTopCodes.containsAll(setOf("EAN", "TOR", "SVR")))
        assertEquals("W", OfficialFeedParams.ipawsTopSuffix); assertEquals("A", OfficialFeedParams.ipawsWatchSuffix) }
    @Test fun quakeByImpactNotMagnitudeLabel() {
        // M7.0 1000 km away: big label, little shaking here -> not TOP. M5.0 at 3 km: below the M6 label, but strong shaking -> TOP.
        assertNotEquals(AlertLevel.TOP, QuakeImpact.level(7.0, 1000.0)); assertEquals(AlertLevel.TOP, QuakeImpact.level(5.0, 3.0))
        assertEquals(AlertLevel.TOP, QuakeImpact.level(4.0, 10.0, shakeMapMi = 20.0)); assertEquals(AlertLevel.POSSIBLE, QuakeImpact.level(8.0, 200.0, shakeMapMi = 20.0))
        val it = OfficialItem("usgs", "q", FeedText.official(AlertLevel.TOP, "M7"), Incident(IncidentType.EARTHQUAKE, "Earthquake", magnitude = 7.0), LatLon(40.0, -120.0), 0, null, null)
        assertNotEquals(AlertLevel.TOP, QuakeImpact.relevel(it, base).decision.level) }
    @Test fun stateFipsFromNwsPoints() = assertEquals("48", StateFips.fromNwsPoints("""{"properties":{"relativeLocation":{"properties":{"state":"TX"}}}}"""))

    // ---- Perseus 0.6.19 review ----
    @Test fun p1_perModeFloors() { val me = base; val pin = LatLon(32.83, -96.79); val mi = haversineKm(me, pin) * Us.MI_PER_KM
        assertEquals(3.0, Tunables.walkFloorMph, 0.0); assertEquals(10.0, Tunables.bikeFloorMph, 0.0); assertEquals(45.0, Tunables.assumedTravelMph, 0.0)
        assertEquals(mi / 10.0 * 60 /* 0.6.22 F5: margin no longer added here */, MyPlans.pinValue(null as RoadRoute?, me, pin, 0.0, TravelMode.BIKE)!!.etaMin!!, 1e-6)
        assertEquals(mi / 20.0 * 60 /* 0.6.22 F5: margin no longer added here */, MyPlans.pinValue(null as RoadRoute?, me, pin, 20.0, TravelMode.BIKE)!!.etaMin!!, 1e-6)
        assertTrue(MyPlans.pinValue(null as RoadRoute?, me, pin, 0.0, TravelMode.FOOT)!!.source.contains("estimated")) }
    @Test fun p2_facesHeldUnlessBlurred() { PhotoShare.holdAllPhotosWithPeople = false /* 0.6.23 setting; blur path */; PhotoShare.consentShown = true; PhotoShare.shareDefaultOn = true
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3); val face = object : FaceDetector { override fun faces(jpeg: ByteArray) = listOf(intArrayOf(0, 0, 10, 10)) }
        val held = PhotoShare.prepare("1", jpeg, base, false, face); assertEquals(PhotoState.HELD, held.state); assertFalse(PhotoShare.canSend(held))
        val noop = object : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>) = jpeg }
        assertEquals(PhotoState.HELD, PhotoShare.prepare("2", jpeg, base, false, face, noop).state)
        val real = object : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>) = jpeg + byteArrayOf(9) }
        val ok = PhotoShare.prepare("3", jpeg, base, false, face, real); assertEquals(PhotoState.READY, ok.state); assertTrue(ok.blurred)
        val noFaces = object : FaceDetector { override fun faces(jpeg: ByteArray) = emptyList<IntArray>() }
        assertEquals(PhotoState.ASK, PhotoShare.prepare("4", jpeg, base, false, noFaces).state) } // Chris 9:22: zero faces asks
    @Test fun p3_stormWatchWired() { assertNull(StormWatch.evaluate(emptyList(), base, 6.0)); assertEquals(StormWatch.NO_DATA, StormWatch.summary(null))
        val sq = listOf(LatLon(32.70, -97.40), LatLon(32.70, -97.30), LatLon(32.86, -97.30), LatLon(32.86, -97.40))   // ~30 mi west
        val e = StormWatch.evaluate(listOf(StormObs("s", sq, 40.0, 90.0, 0.0)), base, 6.0)!!
        assertNotNull(e.worst.tti); assertTrue(e.worst.radius > 0)
        assertEquals(SourceKind.OFFICIAL, StormWatch.decisions(e, 6.0).single().sources.single())
        assertTrue(src("MyPlansScreen.kt").contains("StormWatch.evaluate")); assertTrue(src("MainActivity.kt").contains("AlertLogicTree.run(")) }   // 0.6.23: via the tree
    @Test fun p5p6_blurToggleAndConsentPersisted() { val m = src("MainActivity.kt"); assertTrue(m.contains("LaneFeed.BLUR_SMALL_MI"))
        assertTrue(src("PhotoShare.kt").contains("putBoolean(\"consentShown\"")) }
    @Test fun p7_leaveInDoesNotRewrite() = assertTrue(src("MyPlansScreen.kt").contains("remember(label) { mutableStateOf"))
    @Test fun p8_settings() { val old = MyPlans.ASSUMED_STAY_H; MyPlans.ASSUMED_STAY_H = 4.0
        assertEquals(4.0, MyPlans.resolve(PlanInputs(), 0.0, 0, null, null).horizon.hours, 0.0); MyPlans.ASSUMED_STAY_H = old
        LaneStorm.ROLLING_H = 48.0; assertEquals("watching next 48h", LaneStorm.ROLLING_LABEL); LaneStorm.ROLLING_H = 24.0
        FeedParams.TABLE_STALE_MIN["radar"] = 20.0; assertEquals(20.0, FeedHealth("radar", 0, 5.0, true).staleAfterMin, 0.0); FeedParams.TABLE_STALE_MIN["radar"] = 15.0
        LaneFeed.photosDefaultOn = true; MyPlans.STAY_CHIPS = MyPlans.STAY_CHIPS }
    @Test fun numParsing() { assertEquals(2.5, MyPlans.parseNum("2,5").v!!, 0.0); assertNotNull(MyPlans.parseNum("-3").warn); assertEquals(-3.0, MyPlans.parseNum("-3").v!!, 0.0)
        assertNull(MyPlans.parseNum("").v) }
    @Test fun lastKnownPollIsSetting() { assertEquals(15.0, MyPlans.lastKnownPollS, 0.0); assertTrue(src("MyPlansScreen.kt").contains("MyPlans.lastKnownPollS")) }
    @Test fun splashName() = assertTrue(src("MainActivity.kt").contains("Text(\"BugOutToolKit\""))

    // ---- family sealing (key provisioning still open; see report) ----
    @Test fun locationSealedWhenFamilyKeySet() { val kp = VaultCore.familyKeyPair()
        try { FamilySync.familyPub = kp.public
            val s = FamilySync.locationDelta(LocationShare("me", LatLon(32.7767, -96.797), 1, false)).payload
            assertFalse(s.contains("32.7767")); assertFalse(s.contains("-96.797")); assertTrue(s.startsWith(FamilySync.SEALED_PREFIX))
            assertTrue(FamilySync.openLocation(kp.private, s)!!.contains("32.7767"))
        } finally { FamilySync.familyPub = null } }
}
