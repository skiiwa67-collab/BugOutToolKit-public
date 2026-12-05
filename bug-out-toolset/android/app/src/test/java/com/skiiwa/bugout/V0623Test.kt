package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** 0.6.23: Chris 9:07 / 9:15 / 9:16 / 9:21 rulings, Perseus 0.6.22 alert review, Helios 0.6.22 audit, photo settings. */
class V0623Test {
    private val me = LatLon(32.78, -96.80)
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Before fun up() { AlertTreeParams.reset(); Tunables.reset(); Tunables.warnings.clear(); AlertMapLayer.items.clear()
        PhotoShare.consentShown = true; PhotoShare.shareDefaultOn = true; PhotoShare.useFaceDetection = true; PhotoShare.holdAllPhotosWithPeople = true; PhotoShare.autoShareWhenNoFaces = true }
    @After fun down() { AlertTreeParams.reset(); PhotoShare.useFaceDetection = true; PhotoShare.holdAllPhotosWithPeople = true; PhotoShare.autoShareWhenNoFaces = true }
    private val O = LaneStorm.P(0.0, 0.0)
    private fun P(x: Double, y: Double) = LaneStorm.P(x, y)
    private val inside get() = AlertLogicTree.coneFromLabel("inside", null, "toward")
    private fun inp(c: ConePosition = inside, lvl: AuthLevel? = null, v: Verification = Verification.NONE, up: Boolean = true, kind: String = "tornado",
                    official: Boolean = false, rep: Int? = null, high: Boolean = false, head: Double? = null, margin: Double? = null) =
        TreeInput("t", kind, c, lvl, v, official, up, reportedSeverity = rep, highThreat = high, headingOffDeg = head, coneMarginMi = margin)
    private fun ev(i: TreeInput) = AlertLogicTree.evaluate(i)

    // (a) override ON
    @Test fun a_overrideDefaultsOn() = assertTrue(AlertTreeParams.crowdOverrideWhileOfficialsUp)
    @Test fun a_highThreatCrowdPushesInPathWhileOfficialsUp() { val r = ev(inp(lvl = AuthLevel.FAMILY, v = Verification.TIER1, rep = 5))
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome); assertTrue(r.override); assertTrue(PushGate.mayPush(r.decision!!, false)) }
    @Test fun a_notHighThreatCrowdStaysShow() { AlertTreeParams.highThreatBy = HighThreatBy.KINDS; assertEquals(TreeOutcome.SHOW, ev(inp(kind = "rain", lvl = AuthLevel.FAMILY, v = Verification.TIER1, rep = 5)).outcome) }
    // (b) zero-trust override + its three settings (edge counts as inside)
    @Test fun b_zeroTrustFiresInPath() { val r = ev(inp(rep = 5)); assertEquals(0.0, r.trust, 0.0); assertEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome) }
    @Test fun b_zeroTrustMinSeverityEdge() { AlertTreeParams.zeroTrustMinSeverity = 4; assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(rep = 4)).outcome)
        AlertTreeParams.zeroTrustMinSeverity = 5; assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(rep = 4)).outcome) }
    @Test fun b_zeroTrustMarginEdge() { AlertTreeParams.zeroTrustConeMarginMi = 0.5; assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(rep = 5, margin = 0.5)).outcome)
        AlertTreeParams.zeroTrustConeMarginMi = 0.75; assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(rep = 5, margin = 0.5)).outcome) }
    @Test fun b_zeroTrustHeadingEdge() { AlertTreeParams.zeroTrustHeadingMaxDeg = 30.0; assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(rep = 5, head = 30.0)).outcome)
        AlertTreeParams.zeroTrustHeadingMaxDeg = 20.0; assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(rep = 5, head = 30.0)).outcome) }
    @Test fun b_zeroTrustSettingsWarnNotClamp() { AlertTreeParams.zeroTrustMinSeverity = 9; AlertTreeParams.zeroTrustConeMarginMi = -1.0; AlertTreeParams.zeroTrustHeadingMaxDeg = 270.0
        assertEquals(9, AlertTreeParams.zeroTrustMinSeverity); assertEquals(-1.0, AlertTreeParams.zeroTrustConeMarginMi, 0.0); assertEquals(270.0, AlertTreeParams.zeroTrustHeadingMaxDeg, 0.0)
        listOf("zeroTrustMinSeverity", "zeroTrustConeMarginMi", "zeroTrustHeadingMaxDeg").forEach { assertNotNull(it, Tunables.warnings[it]) } }
    // (c) reporter rights
    @Test fun c_newReporterOptIn() { assertTrue(ReporterRights.allowed(null, newReporter = true)); AlertTreeParams.newReporterOptIn = false; assertFalse(ReporterRights.allowed(null, newReporter = true)) }
    @Test fun c_nonsenseLowersRecordAndBlocksBelowFloor() { var t: TrackRecord? = TrackRecord(0, 0); repeat(3) { t = ReporterRights.markNonsense(t) }
        assertTrue(ReporterRights.allowed(t)); t = ReporterRights.markNonsense(t); assertFalse(ReporterRights.allowed(t)); assertFalse(ReporterRights.allowed(null, revoked = true)) }
    // (d) alertSensitivity + Q4
    @Test fun d_sensitivityOrderLeastNoisyFirst() = assertEquals(AlertSensitivity.LOW, AlertSensitivity.entries.first())
    @Test fun d_lowSensitivityRaisesCrowdThreshold() { AlertTreeParams.highThreatBy = HighThreatBy.KINDS
        val c = inp(kind = "rain", up = false, rep = 4).copy(localTrust = 0.79)     // score 3.16, grid-down, below trustedMin
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(c).outcome); AlertTreeParams.alertSensitivity = AlertSensitivity.LOW; assertEquals(TreeOutcome.SHOW, ev(c).outcome) }
    @Test fun d_thresholdEdgeCountsInside() { AlertTreeParams.highThreatBy = HighThreatBy.KINDS
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(kind = "rain", up = false, rep = 3).copy(localTrust = 1.0)).outcome) }   // 3 >= 3
    @Test fun q4_offNeverSilencesOfficialOrLifeThreat() { AlertTreeParams.alertSensitivity = AlertSensitivity.LOW
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(official = true, rep = 5)).outcome); assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(rep = 5)).outcome) }
    @Test fun q4_onCanSilence() { AlertTreeParams.alertSensitivity = AlertSensitivity.LOW; AlertTreeParams.allowDialBackSilenceCritical = true
        assertEquals(TreeOutcome.SHOW, ev(inp(official = true, rep = 4).copy(officialCoversUser = true, officialSeverity = 4)).outcome) }
    // severity 2 = POSSIBLE on map only; 1 nothing; push from 3 (tunable)
    @Test fun sev2NeverReachesNotifier() { val sent = mutableListOf<AlertDecision>(); val hub = AlertHub(FeedMode()) { sent += it }
        val c = AlertLogicTree.cone(O, P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0, ttiMin = 100.0)   // band 2
        assertEquals(2, c.severity); assertFalse(AlertLogicTree.run(inp(c, official = true), hub)); assertTrue(sent.isEmpty())
        assertEquals(AlertLevel.POSSIBLE, AlertMapLayer.items.single().decision.level) }
    @Test fun sev1Nothing() = assertEquals(TreeOutcome.NO_ALERT, ev(inp(official = true, rep = 1)).outcome)
    @Test fun pushMinSevTunable() { AlertTreeParams.pushMinSev = 4; assertEquals(TreeOutcome.SHOW, ev(inp(official = true, rep = 3)).outcome); AlertTreeParams.pushMinSev = 1; assertNotNull(Tunables.warnings["pushMinSev"]) }
    // Perseus A3 / A6 / A7 / B4 / B5 / C1-C3
    @Test fun a3_trustedLifeThreatGridDownAlone() = assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(inp(kind = "rain", lvl = AuthLevel.FAMILY, v = Verification.TIER1, up = false, rep = 4)).outcome)
    @Test fun a6_officialCoveringUserNotDowngraded() { val off = AlertLogicTree.cone(O, P(10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0)   // behind: cone sev 0
        val r = ev(inp(off, official = true).copy(officialCoversUser = true, officialSeverity = 5)); assertEquals(5, r.severity); assertEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome) }
    @Test fun a7_gridDownNeverStricter() { val i = inp(rep = 5); assertEquals(ev(i).outcome, ev(i.copy(officialsUp = false)).outcome)
        val v = inp(lvl = AuthLevel.LOCAL, v = Verification.TIER1, rep = 3, kind = "rain"); assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(v).outcome); assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(v.copy(officialsUp = false)).outcome) }
    @Test fun b4_lowDangerNoAlertEvenInWatchRadius() = assertEquals(TreeOutcome.NO_ALERT, ev(inp(kind = "debris", official = true).copy(insideWatchRadius = true)).outcome)
    @Test fun b5_trustClampedWithWarning() { val r = ev(inp(kind = "rain", up = false, rep = 4).copy(localTrust = 7.0)); assertEquals(1.0, r.trust, 0.0); assertNotNull(Tunables.warnings["incomingTrust"]) }
    @Test fun c_settingsNotLiterals() { AlertTreeParams.watchLevelSev = 4; assertEquals(AlertLevel.POSSIBLE, ev(inp(official = true, rep = 3)).decision!!.level)
        AlertTreeParams.officialTrust = 0.4; assertNotNull(Tunables.warnings["officialTrust"]); AlertTreeParams.trustWeight = listOf(1.0, 0.0); assertNotNull(Tunables.warnings["trustWeight"])
        AlertTreeParams.sevBandsMin = listOf(30.0 to 4, 15.0 to 5); assertNotNull(Tunables.warnings["sevBandsMin"]) }
    // Helios audit
    @Test fun h_reporterClaimNeverRaisesComputed() { val c = AlertLogicTree.cone(O, P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0, ttiMin = 100.0)
        assertEquals(2, ev(inp(c, rep = 5)).severity) }
    @Test fun h2_showReachesMapLayer() { AlertLogicTree.run(inp(kind = "rain", lvl = AuthLevel.FAMILY, v = Verification.TIER1, rep = 3), AlertHub(FeedMode()) {})
        assertEquals(1, AlertMapLayer.items.size); assertFalse(AlertMapLayer.items[0].pushed) }
    @Test fun h3_noRadiusUsesOutlineOrDefault() { val s = StormObs("p", listOf(LatLon(32.9, -96.8)), 30.0, 180.0, 0.0)
        assertEquals(StormWatch.defaultStormRadiusMi, StormWatch.radiusOf(s), 0.0); StormWatch.defaultStormRadiusMi = 0.1; assertNotNull(Tunables.warnings["defaultStormRadiusMi"]); StormWatch.defaultStormRadiusMi = 5.0 }
    @Test fun h4_sliderDefaults() { assertEquals(4, AlertTreeParams.highThreatMinSeverity); assertEquals(2.0, AlertTreeParams.noTrackRadiusMi, 0.0)
        AlertTreeParams.highThreatMinSeverity = 3; assertNotNull(Tunables.warnings["highThreatMinSeverity"]); val a = src("AlertLogicTree.kt"); assertTrue(a.contains("Slider(")) }
    @Test fun h5h7_pinAndRoutePointsThroughTree() { val pts = StormWatch.routePoints(listOf(me, LatLon(32.79, -96.8), LatLon(32.8, -96.8)), 30.0)
        assertEquals(0.0, pts.first().second.second, 1e-9); assertEquals(30.0, pts.last().second.second, 1e-9)   // 0.6.25 N7: by distance
       ; val m = src("MainActivity.kt"); assertTrue(m.contains("StormWatch.pointTreeInputs(")); assertTrue(m.contains("StormWatch.routePoints(")) }
    @Test fun h6_alertPathUsesModeRoute() = assertTrue(src("MainActivity.kt").contains("MyPlans.pinValue(alertPinRoute,"))
    @Test fun h8_destTakesGpsParam() = assertEquals(60.0, MyPlans.dest(PlanInputs(typedDistMi = 45.0), null, null, 0.0)!!.etaMin!!, 1e-6)
    // Q1-Q3 + official boundary
    @Test fun q1_gridDownScopeDefaultPerArea() = assertEquals(GridDownScope.PER_AREA, AlertTreeParams.gridDownScope)
    @Test fun q2_a5Checkbox() { assertEquals(AuthLevel.FEMA, AuthLevel.fromCode("A5")); AlertTreeParams.a5MapsToFema = false; assertEquals(AuthLevel.LOCAL, AuthLevel.fromCode("A5")) }
    @Test fun q3_highThreatBy() { val c = inp(kind = "rain", lvl = AuthLevel.FAMILY, v = Verification.TIER1, rep = 5)
        // 0.6.25 Helios N1: default is KINDS now
        assertEquals(TreeOutcome.SHOW, ev(c).outcome); AlertTreeParams.highThreatBy = HighThreatBy.EITHER; assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(c).outcome)
        AlertTreeParams.highThreatBy = HighThreatBy.SEVERITY; assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(c).outcome) }
    @Test fun officialBoundarySetting() { val c = inp(kind = "rain", lvl = AuthLevel.LOCAL, v = Verification.TIER1, rep = 3)
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, ev(c).outcome); AlertTreeParams.soloPushMinLevelOfficialsUp = AuthLevel.STATE.level; assertEquals(TreeOutcome.SHOW, ev(c).outcome) }
    @Test fun settingsScreenShowsAll() { val a = src("AlertLogicTree.kt"); listOf("Grid-down scope", "A5 incident command", "High-threat means", "Who counts as official",
        "Let Low sensitivity quiet critical alerts", "Let new reporters", "Alert sensitivity").forEach { assertTrue(it, a.contains(it)) }
        assertTrue(src("MainActivity.kt").contains("AlertLogicSettings()")) }
    // triage #15
    @Test fun t15_mapModeCue() = assertEquals("Plans: driving (default) · Map tab: walking (separate setting)", MyPlans.modeCue(TravelMode.ENGINE, TravelMode.FOOT, true))
    // photos
    @Test fun photo_faceDetectionOffHoldsEverything() { PhotoShare.useFaceDetection = false
        val p = PhotoShare.prepare("a", byteArrayOf(0xFF.toByte(), 0xD8.toByte()), me, false, object : FaceDetector { override fun faces(jpeg: ByteArray) = emptyList<IntArray>() })
        assertEquals(PhotoState.HELD, p.state) }
    @Test fun photo_faceDetectionOnNoFacesReady() { val p = PhotoShare.prepare("a", byteArrayOf(0xFF.toByte(), 0xD8.toByte()), me, false, object : FaceDetector { override fun faces(jpeg: ByteArray) = emptyList<IntArray>() })
        assertEquals(PhotoState.READY, p.state) }
    private val face = object : FaceDetector { override fun faces(jpeg: ByteArray) = listOf(intArrayOf(0, 0, 1, 1)) }
    private val blur = object : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>) = jpeg + byteArrayOf(1) }
    @Test fun photo_holdAllWithPeopleOn() = assertEquals(PhotoState.HELD, PhotoShare.prepare("a", byteArrayOf(1), me, false, face, blur).state)
    @Test fun photo_holdAllWithPeopleOffBlurredReady() { PhotoShare.holdAllPhotosWithPeople = false; assertEquals(PhotoState.READY, PhotoShare.prepare("a", byteArrayOf(1), me, false, face, blur).state) }
    @Test fun photo_offMainThreadAndPrivacyNote() { assertTrue(src("PhotoShare.kt").contains("withContext(kotlinx.coroutines.Dispatchers.IO) { prepare(")); assertTrue(PhotoShare.PRIVACY_NOTE.contains("ML Kit"))
        assertTrue(PhotoShare.PRIVACY_NOTE.contains("Use face detection")); assertTrue(src("PhotoShare.kt").contains("Text(PhotoShare.PRIVACY_NOTE") /* 0.6.24: shown by PhotoShareSettings */) }
}
