package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** 0.6.22: Perseus 0.6.19 triage fixes + AlertLogicTree (THRESH-3). */
class V0622Test {
    private val me = LatLon(32.78, -96.80)
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Before fun up() { AlertTreeParams.reset(); Tunables.reset() }
    @After fun down() { AlertTreeParams.reset(); ROAD_FACTOR = 1.4 }
    private fun north(mi: Double) = LatLon(me.lat + mi / 69.0, me.lng)
    private fun inp(c: ConePosition, lvl: AuthLevel? = AuthLevel.FAMILY, v: Verification = Verification.TIER1, up: Boolean = false, kind: String = "storm", official: Boolean = false, rep: Int? = null) =
        TreeInput("t", kind, c, lvl, v, official, up, reportedSeverity = rep)

    // ---- triage fixes ----
    @Test fun p14_numFieldLocaleSafe() = assertTrue(src("MyPlansScreen.kt").contains("\"%.1f\".format(java.util.Locale.US, it)"))
    @Test fun p13_activeRouteLabelExplainsOverlay() { assertTrue(MyPlans.activeRouteLabel(null).contains("overlays")); assertEquals("Active route: ~5 mi", MyPlans.activeRouteLabel("~5 mi")) }
    @Test fun p9_roadFactorIsSettingWarnsNotClamps() { ROAD_FACTOR = 3.0; assertEquals(3.0, ROAD_FACTOR, 0.0); assertNotNull(Tunables.warnings["roadFactor"]) }
    @Test fun p9_otherFormerConstsAreVars() { LaneStorm.NORMAL_WARN_HIGH = 90.0; assertNull(LaneStorm.warnNormal(80.0)); LaneStorm.NORMAL_WARN_HIGH = 60.0
        val o = GpsFix.STALE_MS; GpsFix.STALE_MS = 10_000; assertTrue(GpsFix(me, 0).stale(20_000)); GpsFix.STALE_MS = o }

    // ---- tree (§6b) ----
    private val O = LaneStorm.P(0.0, 0.0)
    private fun P(x: Double, y: Double) = LaneStorm.P(x, y)
    private fun box(x0: Double, x1: Double, y0: Double, y1: Double) = listOf(P(x0, y0), P(x1, y0), P(x1, y1), P(x0, y1))
    @Test fun cone_coreBands() { // storm 10 mi west moving east 40 mph, half-width 5: along 10, TTI 60*(10-5)/40 = 7.5 -> 5
        val c = AlertLogicTree.cone(O, P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0); assertTrue(c.inCone && c.core); assertEquals(7.5, c.ttiMin!!, 1e-9); assertEquals(5, c.severity)
        assertEquals(StormTrack.TOWARD, c.stormTrack); assertTrue(c.coneEdgeMi!! < 0) }
    @Test fun cone_outsideCoreDropsOneBand() { val c = AlertLogicTree.cone(P(0.0, 7.0), P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0)
        assertTrue(c.inCone && !c.core); assertEquals(4, c.severity) }
    @Test fun cone_behindIsZero() { val c = AlertLogicTree.cone(O, P(10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0); assertFalse(c.inCone); assertEquals(0, c.severity)
        assertEquals(TreeOutcome.NO_ALERT, AlertLogicTree.evaluate(inp(c, rep = 5)).outcome) }
    @Test fun cone_offSideIsZero() { val c = AlertLogicTree.cone(P(0.0, 20.0), P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0); assertFalse(c.inCone); assertTrue(c.coneEdgeMi!! > 0) }
    @Test fun cone_outrunningIsZero() { val c = AlertLogicTree.cone(O, P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0, userV = LaneStorm.vec(50.0, 90.0)); assertFalse(c.inCone) }
    @Test fun cone_bandsAreSettings() { AlertTreeParams.sevBandsMin = listOf(5.0 to 5); assertEquals(1, AlertLogicTree.cone(O, P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0).severity) }
    @Test fun lowDangerNoAlert() = assertEquals(TreeOutcome.NO_ALERT, AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), kind = "dust_photo")).outcome)
    @Test fun sevBelowMinNoAlert() = assertEquals(TreeOutcome.NO_ALERT, AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), rep = 1)).outcome)
    @Test fun officialPushes() = assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), lvl = null, official = true, up = true, rep = 3)).outcome)
    @Test fun officialsUp_crowdNeverAlone_whenOverrideOff() { AlertTreeParams.crowdOverrideWhileOfficialsUp = false; val r = AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), up = true, rep = 5))
        assertEquals(TreeOutcome.SHOW, r.outcome); assertFalse(PushGate.mayPush(r.decision!!.copy(treeSoloPush = true), false)) }
    @Test fun officialsUp_verifiedResponderBoundary() { val r = AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), lvl = AuthLevel.LOCAL, up = true, rep = 5))
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome); assertTrue(PushGate.mayPush(r.decision!!, false)) }
    @Test fun boundaryIsOneTunableWarnsNotClamps() { AlertTreeParams.soloPushMinLevelOfficialsUp = 1; assertEquals(1, AlertTreeParams.soloPushMinLevelOfficialsUp); assertNotNull(Tunables.warnings["treeSoloMinLevelUp"]) }
    @Test fun gridDown_trustedLifeThreatPushesOneReport() { val r = AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), rep = 4))
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome); assertTrue(PushGate.mayPush(r.decision!!, true)) }
    @Test fun gridDown_scoreRule() { AlertTreeParams.highThreatBy = HighThreatBy.KINDS; val c = AlertLogicTree.coneFromLabel("inside", null, "toward")
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(inp(c, rep = 5, kind = "rain").copy(localTrust = 0.6)).outcome)   // 3.0
        assertEquals(TreeOutcome.SHOW, AlertLogicTree.evaluate(inp(c, rep = 4, kind = "rain").copy(localTrust = 0.6)).outcome) }          // 2.4
    @Test fun hospitalStatusNeverPushes() = assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), official = true, rep = 5).copy(hospitalStatus = true)).outcome)
    @Test fun insideWatchRadiusNoTtiIsWatchNotPush() { val r = AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("oppositeEnd", null, "away"), official = true).copy(insideWatchRadius = true))
        assertEquals(TreeOutcome.SHOW, r.outcome); assertEquals(AlertLevel.WATCH, r.decision!!.level) }
    // ---- Helios high-threat crowd override (NEEDS-CHRIS, default OFF) ----
    @Test fun override_onByDefault_chris907() = assertTrue(AlertTreeParams.crowdOverrideWhileOfficialsUp)
    @Test fun override_inConeClosingHighSevPushes() { AlertTreeParams.crowdOverrideWhileOfficialsUp = true
        val r = AlertLogicTree.evaluate(inp(AlertLogicTree.cone(O, P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0), lvl = null, up = true, kind = "tornado"))   // 0.6.25 N1: hazard list
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome); assertTrue(r.override); assertTrue(PushGate.mayPush(r.decision!!, false)) }
    @Test fun override_belowHighThreatShows() { AlertTreeParams.crowdOverrideWhileOfficialsUp = true
        assertEquals(TreeOutcome.SHOW, AlertLogicTree.evaluate(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), lvl = null, up = true, rep = 3)).outcome) }
    @Test fun override_behindOrOffConeZeroWhateverReportSays() { AlertTreeParams.crowdOverrideWhileOfficialsUp = true
        val r = AlertLogicTree.evaluate(inp(AlertLogicTree.cone(O, P(10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0), lvl = null, up = true, rep = 5))
        assertEquals(0, r.severity); assertEquals(TreeOutcome.NO_ALERT, r.outcome)
        assertEquals(0, AlertLogicTree.evaluate(inp(AlertLogicTree.cone(P(0.0, 20.0), P(-10.0, 0.0), LaneStorm.vec(40.0, 90.0), 5.0), up = true, rep = 5)).severity) }
    @Test fun override_noHeadingUsesOfficialThenRadarTrack() { val (v, s) = AbuseGuard.pickTrack(null, LaneStorm.vec(40.0, 90.0), LaneStorm.vec(1.0, 0.0)).let { it.v to it.source }
        assertEquals(TrackSource.OFFICIAL, s); assertEquals(TrackSource.RADAR, AbuseGuard.pickTrack(null, null, P(1.0, 1.0)).source)
        AlertTreeParams.crowdOverrideWhileOfficialsUp = true
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(inp(AlertLogicTree.cone(O, P(-10.0, 0.0), v, 5.0, trackSource = s), lvl = null, up = true, kind = "tornado")).outcome) }
    @Test fun override_noTrackOnlyWithinRadius() { AlertTreeParams.crowdOverrideWhileOfficialsUp = true
        val near = AlertLogicTree.cone(P(0.5, 0.0), O, null, 1.0); val far = AlertLogicTree.cone(P(3.0, 0.0), O, null, 1.0)
        // 0.6.25 Helios N2: no-track claim capped at noTrackMaxSev (3) and zero-trust needs a known heading -> shown, not pushed.
        val n = AlertLogicTree.evaluate(inp(near, lvl = null, up = true, rep = 5, kind = "tornado")); assertEquals(TreeOutcome.SHOW, n.outcome); assertEquals(3, n.severity)
        assertEquals(TreeOutcome.NO_ALERT, AlertLogicTree.evaluate(inp(far, lvl = null, up = true, rep = 5, kind = "tornado")).outcome)
        AlertTreeParams.noTrackRadiusMi = 4.0; assertEquals(TreeOutcome.SHOW, AlertLogicTree.evaluate(inp(far, lvl = null, up = true, rep = 5, kind = "tornado")).outcome) }
    @Test fun gateIgnoresOverrideFlagWhenSettingOff() { AlertTreeParams.crowdOverrideWhileOfficialsUp = false; assertFalse(PushGate.mayPush(AlertDecision(AlertLevel.TOP, "x", setOf(SourceKind.CROWD), treeOverride = true), false)) }
    // ---- live wiring ----
    @Test fun treeRunsThroughHubAndGate() { AlertTreeParams.crowdOverrideWhileOfficialsUp = false; val sent = mutableListOf<AlertDecision>(); val hub = AlertHub(FeedMode()) { sent += it }
        assertFalse(AlertLogicTree.run(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), up = true, rep = 5), hub))
        assertTrue(AlertLogicTree.run(inp(AlertLogicTree.coneFromLabel("inside", null, "toward"), official = true, up = true, rep = 5), hub)); assertEquals(1, sent.size) }
    @Test fun liveAppWiresTreePinAndRoute() { val m = src("MainActivity.kt"); assertTrue(m.contains("StormWatch.treeInputs(")); assertTrue(m.contains("AlertLogicTree.run(it"))
        assertTrue(m.contains("MyPlans.resolve(plans, mph, nowA, pinA, actA)")); assertTrue(m.contains("StormWatch.pointChecks(")) }
    private fun stormNorth() = StormObs("s", listOf(LatLon(me.lat + 9 / 69.0, me.lng - 2 / 58.0), LatLon(me.lat + 9 / 69.0, me.lng + 2 / 58.0), LatLon(me.lat + 11 / 69.0, me.lng + 2 / 58.0), LatLon(me.lat + 11 / 69.0, me.lng - 2 / 58.0)), 30.0, 180.0, 0.0)
    @Test fun stormWatchTreeInputsReachTree() { val e = StormWatch.evaluate(listOf(stormNorth()), me, 6.0); val ins = StormWatch.treeInputs(e, me, 6.0, true)
        assertEquals(1, ins.size); assertTrue(ins[0].cone.inCone); assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(ins[0]).outcome) }
    // ---- Helios rev 3 G1-G6 ----
    @Test fun g1_nearZeroSpeedNotApproaching() { val i = LaneStorm.outlineImpact(box(-40.0, -30.0, -5.0, 5.0), LaneStorm.vec(0.01, 90.0)); assertNull(i.ttiMin); assertEquals(0.0, i.approachMph, 0.0)
        assertEquals(3000.0, LaneStorm.outlineImpact(box(-40.0, -30.0, -5.0, 5.0), LaneStorm.vec(0.6, 90.0)).ttiMin!!, 1e-6) }
    private val U = listOf(P(-20.0, -40.0), P(20.0, -40.0), P(20.0, -10.0), P(5.0, -10.0), P(5.0, -20.0), P(-5.0, -20.0), P(-5.0, -10.0), P(-20.0, -10.0))
    @Test fun g2_concave() { assertEquals(30.0, LaneStorm.outlineImpact(U, LaneStorm.vec(40.0, 0.0)).ttiMin!!, 1e-6)
        assertEquals(15.0, LaneStorm.outlineImpact(U, LaneStorm.vec(40.0, 0.0), P(12.0, 0.0)).ttiMin!!, 1e-6)
        assertEquals(7.5, LaneStorm.outlineImpact(U, LaneStorm.vec(40.0, 0.0), P(0.0, -15.0)).ttiMin!!, 1e-6) }
    @Test fun g3_missApproachZeroNoHeadOnReach() { val i = LaneStorm.outlineImpact(box(-40.0, -30.0, 10.0, 20.0), LaneStorm.vec(40.0, 90.0)); assertNull(i.ttiMin); assertEquals(0.0, i.approachMph, 0.0)
        val r = LaneStorm.watchRadius(40.0, i.approachMph, 3.0, 5.0, 15.0); assertEquals(0.0, r.reach, 0.0); assertEquals(r.floor, r.mi, 1e-9) }
    @Test fun g4_userAwayDropsTerm() { assertEquals(6.0, LaneStorm.watchRadius(0.0, 0.0, 1.0, 0.0, 6.0, userSpeed = 60.0).floor, 1e-9)
        assertEquals(0.0, LaneStorm.watchRadius(0.0, 0.0, 1.0, 0.0, 6.0, userSpeed = 60.0, userTowardStormMph = -60.0).floor, 1e-9)
        assertEquals(6.0, LaneStorm.watchRadius(0.0, 0.0, 1.0, 0.0, 6.0, userSpeed = 60.0, userTowardStormMph = 20.0).floor, 1e-9) }
    @Test fun g5_invalidOutlinesRadial() {
        for (bad in listOf(emptyList(), listOf(O), listOf(O, P(1.0, 1.0)), listOf(O, P(1.0, 0.0), P(2.0, 0.0)), listOf(O, P(2.0, 2.0), P(2.0, 0.0), P(0.0, 2.0)), listOf(O, P(Double.NaN, 1.0), P(1.0, 0.0)))) {
            assertFalse(LaneStorm.validOutline(bad)); val s = LaneStorm.stormImpact(bad, LaneStorm.vec(40.0, 90.0), distToEdgeMi = 30.0, bearingStormToUserDeg = 90.0)
            assertEquals("radial", s.source); assertEquals(45.0, s.ttiMin!!, 1e-6); assertEquals(40.0, s.approachMph!!, 1e-6) }
        assertThrows(IllegalArgumentException::class.java) { LaneStorm.outlineImpact(emptyList(), LaneStorm.vec(40.0, 90.0)) }
        assertEquals("outline", LaneStorm.stormImpact(box(-40.0, -30.0, -5.0, 5.0), LaneStorm.vec(40.0, 90.0)).source)
        assertEquals(LaneStorm.StormImpact(null, null, "unknown"), LaneStorm.stormImpact(emptyList(), LaneStorm.vec(40.0, 90.0)))
        val a = LaneStorm.stormImpact(null, LaneStorm.vec(40.0, 270.0), distToEdgeMi = 30.0, bearingStormToUserDeg = 90.0); assertNull(a.ttiMin); assertEquals(0.0, a.approachMph!!, 0.0) }
    @Test fun g5_stormWatchTwoPointOutlineFallsBackToRadial() { val s = StormObs("r", listOf(LatLon(me.lat + 10 / 69.0, me.lng), LatLon(me.lat + 10.1 / 69.0, me.lng)), 30.0, 180.0, 0.0, radiusMi = 2.0)
        val e = StormWatch.evaluate(listOf(s), me, 6.0)!!; assertTrue("radial" in e.per[0].second.warnings); assertNotNull(e.worst.tti) }
    @Test fun g6_worstOfEmpty() { val w = LaneStorm.worstOf(emptyList()); assertNull(w.tti); assertEquals(0.0, w.radius, 0.0); assertEquals(LaneStorm.checkMaxMin, w.interval, 0.0); assertFalse(w.fast); assertTrue("no_storm" in w.warnings) }
    // ---- Helios 0.6.21 review F1-F6 ----
    @Test fun f1_movingNoDestTimeStillAlertsWithin24h() { val p = PlanInputs(stayMode = StayMode.MOVING); val r = MyPlans.resolve(p, 30.0, 0, null, null)
        assertEquals(0.0, r.horizon.hours, 0.0); assertEquals(24.0, StormWatch.alertHorizonH(r.horizon.hours), 0.0)
        val e = StormWatch.evaluate(listOf(stormNorth()), me, StormWatch.alertHorizonH(0.0)); assertEquals(1, StormWatch.treeInputs(e, me, 0.0, true).size) }
    @Test fun f1_insideRadiusNotHeadingGivesWatch() { val s = stormNorth().copy(towardDeg = 0.0)   // moving away north
        val e = StormWatch.evaluate(listOf(s), me, 6.0)!!; assertNull(e.per[0].second.tti); val ins = StormWatch.treeInputs(e, me, 6.0, true)
        assertEquals(1, ins.size); assertTrue(ins[0].insideWatchRadius); val r = AlertLogicTree.evaluate(ins[0]); assertEquals(AlertLevel.WATCH, r.decision!!.level); assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome) }
    @Test fun f2_alertPathUsesPinAndActiveRoute() { val act = MyPlans.Dest(30.0, 40.0, "active route", false, null)
        val r = MyPlans.resolve(PlanInputs(stayMode = StayMode.MOVING), 0.0, 0, null, act); assertEquals(40.0 / 60, r.horizon.hours, 1e-9) }
    @Test fun f3_beforeDepartureIncludesTripAndStay() = assertEquals(2.0 + 3.0 + 1.0, LaneStorm.horizon(0, moving = false, departMs = 2 * 3_600_000L, tripH = 3.0, stayAtDestH = 1.0).hours, 1e-9)
    @Test fun f4_typedDistanceNoTimeEstimated() { val d = MyPlans.dest(PlanInputs(typedDistMi = 45.0), null, null)!!; assertEquals(60.0, d.etaMin!!, 1e-6); assertTrue(d.estimated)
        assertTrue(MyPlans.destLines(d, PlanInputs(typedDistMi = 45.0))[0].first.contains("(estimated)")) }
    @Test fun f5_pinMarginNotAdded() { val pin = LatLon(me.lat + 45 / 69.0, me.lng); val d = MyPlans.pinValue(null, null, me, pin, null)!!
        assertEquals(d.distMi!! / 45.0 * 60, d.etaMin!!, 1e-6) }
    @Test fun f6_pinCheckConflictBecomesDecision() { val pin = LatLon(me.lat + 5 / 69.0, me.lng)
        val c = StormWatch.pointChecks(listOf(stormNorth()), me, listOf("your destination" to (pin to 30.0)), 0.0); assertEquals(1, c.size); assertTrue(c[0].second.conflict)
        assertEquals(1, StormWatch.pointDecisions(c).size) }
}
