package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.26: Skippy alert-abuse drills 1-12 (28b5581), tinkabot cyber gaps, Da Vinci Plans/pin leftovers, YOU·HOME label. DEFENSIVE. */
class V0626Test {
    @Before fun up() { AlertTreeParams.reset(); AbuseParams.reset(); CyberSettings.reset(); LifeSafety.reset(); Tunables.warnings.clear(); FamilySync.familyPub = null; FamilySync.held.clear() }
    @After fun down() = up()
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val tornadoCone = AlertLogicTree.coneFromLabel("inside", -1.0, "toward")
    private fun zt(c: ConePosition = tornadoCone, head: Double? = 5.0, margin: Double? = 1.0, sev: Int = 5, noRecord: Boolean? = null, second: Boolean = false, conflict: Boolean = false) =
        TreeInput("Tornado", "tornado", c, null, reportedSeverity = sev, headingOffDeg = head, coneMarginMi = margin, noRecord = noRecord, secondSource = second, headingConflict = conflict)

    // #1 heading priority + conflict flag
    @Test fun s01_headingOfficialThenRadarThenReport() {
        val rep = LaneStorm.vec(40.0, 270.0); val off = LaneStorm.vec(40.0, 90.0); val rad = LaneStorm.vec(40.0, 95.0)
        val p = AbuseGuard.pickTrack(rep, off, rad); assertEquals(TrackSource.OFFICIAL, p.source); assertTrue(p.conflict); assertEquals("conflicting heading", p.label)
        assertEquals(TrackSource.RADAR, AbuseGuard.pickTrack(rep, null, rad).source)
        assertFalse(AbuseGuard.pickTrack(null, off, rad).conflict)
        assertEquals(TrackSource.OFFICIAL, AbuseGuard.pickTrack(rep, off, null).source)
        assertEquals(TreeOutcome.SHOW, AlertLogicTree.evaluate(zt(conflict = true)).outcome)
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(zt(conflict = true, second = true)).outcome) }
    // #2 unknown heading or margin fails for zero-trust (Helios N2, 0.6.25) — confirmed
    @Test fun s02_unknownHeadingOrMarginFailsZeroTrust() {
        val noTrack = ConePosition(false, false, null, null, 0.0, null, null, 0, StormTrack.NONE, TrackSource.NONE, 1.0)
        assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(zt(noTrack, head = null, margin = null)).outcome)
        assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(zt(head = 5.0, margin = null).copy(cone = tornadoCone.copy(coneEdgeMi = null))).outcome)
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(zt()).outcome) }
    // #3 budgets, dedupe, 'this is false'
    @Test fun s03_budgetsDedupeFalseTap() { val b = PushBudget()
        assertEquals(PushBudget.Verdict.PUSH, b.decide("t1", "r", false, 0)); assertEquals(PushBudget.Verdict.DUPLICATE, b.decide("t1", "r", false, 1))
        assertEquals(PushBudget.Verdict.PUSH, b.decide("t2", "r", false, 2)); assertEquals(PushBudget.Verdict.NEEDS_SECOND, b.decide("t3", "r", false, 3))
        assertEquals(PushBudget.Verdict.PUSH, b.decide("t4", "r", false, 61 * 60_000L))   // window slides
        assertEquals(PushBudget.Verdict.PUSH, b.decide("t9", "r", true, 4))                // official bypasses budgets
        b.markFalse("t5", "a"); b.markFalse("t5", "b"); assertEquals(PushBudget.Verdict.NEEDS_SECOND, b.decide("t5", "x", false, 5))
        val t = PushBudget(); AbuseParams.perTargetPushes = 2; t.decide("a", "1", false, 0); t.decide("b", "2", false, 0)
        assertEquals(PushBudget.Verdict.NEEDS_SECOND, t.decide("c", "3", false, 0)) }
    // #4 max across tracks: a 'moving away' report can't zero a radar threat
    @Test fun s04_maxAcrossTracks() {
        val away = zt(AlertLogicTree.coneFromLabel("oppositeEnd", null, "away")); val radar = TreeInput("Tornado", "tornado", tornadoCone, null, official = true, reportedSeverity = 5)
        val r = AbuseGuard.evaluateMax(listOf(away, radar))!!; assertEquals(5, r.severity); assertEquals(TreeOutcome.PUSH_ELIGIBLE, r.outcome) }
    // #5 each source scored separately; a low claim can't lower a real one
    @Test fun s05_perSourceMax() { assertEquals(5, AbuseGuard.maxSeverity(listOf(1, 5, 2)))
        val low = zt(sev = 1); val real = zt(sev = 5); assertEquals(5, AbuseGuard.evaluateMax(listOf(low, real))!!.severity)
        assertTrue(src("AppAlerts.kt").contains("fun pushThreat")) }
    // #6 report location vs reporter's GPS track
    @Test fun s06_locationPlausible() { val a = LatLon(44.98, -93.27)
        assertEquals(true, AbuseGuard.locationPlausible(a, 0, LatLon(44.99, -93.27), 60_000))
        assertEquals(false, AbuseGuard.locationPlausible(a, 0, LatLon(45.98, -93.27), 60_000))
        assertNull(AbuseGuard.locationPlausible(null, null, a, 0)) }
    // #7 replay window + one-time id + decay
    @Test fun s07_replayAndDecay() { val g = ReplayGuard(); val now = 100 * 60_000L
        assertEquals(ReplayGuard.Verdict.OK, g.check(Signed("x", "r", now, 5), now)); assertEquals(ReplayGuard.Verdict.REPLAY, g.check(Signed("x", "r", now, 5), now + 1))
        assertEquals(ReplayGuard.Verdict.STALE, g.check(Signed("y", "r", now - 31 * 60_000L, 5), now))
        assertEquals(ReplayGuard.Verdict.FUTURE, g.check(Signed("z", "r", now + 10 * 60_000L, 5), now))
        assertEquals(5, ReplayGuard.decayed(5, 0.0)); assertEquals(2, ReplayGuard.decayed(5, 30.0)) }
    // #8 new reporters weigh less; bursts collapse
    @Test fun s08_newReportersAndBursts() { assertEquals(0.4, AbuseGuard.newReporterWeight(0.8, true), 1e-9); assertEquals(0.8, AbuseGuard.newReporterWeight(0.8, false), 1e-9)
        val burst = (1..4).map { Signed("$it", "n$it", it * 1000L, 4, "t", true) } + Signed("k", "known", 0, 4, "t", false)
        assertEquals(2, AbuseGuard.independentGroups(burst))
        val spread = (1..2).map { Signed("$it", "n$it", it * 30 * 60_000L, 4, "t", true) }; assertEquals(2, AbuseGuard.independentGroups(spread)) }
    // #9 edge of cone needs a second source
    @Test fun s09_edgeNeedsSecond() { val edge = AlertLogicTree.coneFromLabel("edgeInside", -0.1, "toward")
        // trusted (level-1 provisional) crowd reporter, margin unknown at the edge -> map + needs a second source
        val unk = TreeInput("Tornado", "tornado", edge.copy(coneEdgeMi = null), AuthLevel.entries.first { it.level == 1 }, Verification.TIER1, reportedSeverity = 4, headingOffDeg = 5.0)
        assertEquals(TreeOutcome.SHOW, AlertLogicTree.evaluate(unk).outcome)
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(unk.copy(secondSource = true)).outcome)
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(unk.copy(coneMarginMi = 0.1)).outcome)   // known margin: D51/D54 kept
        AbuseParams.coneEdgeBandMi = 0.25; assertEquals(TreeOutcome.SHOW, AlertLogicTree.evaluate(unk.copy(coneMarginMi = 0.1)).outcome)
        assertTrue(AbuseGuard.edgeNeedsSecond(null)) }
    // #10 one push per threat
    @Test fun s10_onePushPerThreat() { var n = 0; val hub = AlertHub(FeedMode()) { n++ }
        val d = AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.OFFICIAL))
        assertTrue(hub.pushThreat(d, "storm-1", null, true, 0)); assertFalse(hub.pushThreat(d.copy(text = "Tornado (update)"), "storm-1", null, true, 1)); assertEquals(1, n) }
    // #11 trust decay, independent confirmers, out-of-pattern discount
    @Test fun s11_trust() { val h = (1..3).map { AbuseGuard.Confirm("u$it", 0.0, true) }
        val fresh = AbuseGuard.trustScore(h); assertTrue(fresh > 0)
        assertEquals(0.0, AbuseGuard.trustScore(List(5) { AbuseGuard.Confirm("same", 0.0, true) }), 1e-9)
        assertTrue(AbuseGuard.trustScore(h.map { it.copy(ageDays = 90.0) }) < fresh)
        assertEquals(fresh * 0.5, AbuseGuard.trustScore(h, outOfPattern = true), 1e-9) }
    // #12 zero-trust keyed on "no record"
    @Test fun s12_zeroTrustNoRecord() { assertTrue(AbuseGuard.noRecord(null)); assertTrue(AbuseGuard.noRecord(TrackRecord(0, 0))); assertFalse(AbuseGuard.noRecord(TrackRecord(1, 0)))
        AlertTreeParams.trustWeight = listOf(0.5, 0.8, 0.9, 0.95, 1.0, 1.0)   // settings change no longer drops safeguards
        assertNotEquals(TreeOutcome.PUSH_ELIGIBLE, AlertLogicTree.evaluate(zt(head = 90.0, noRecord = true)).outcome) }
    @Test fun settingsWarnNotClamp() { AbuseParams.perReporterPushes = 0; assertEquals(0, AbuseParams.perReporterPushes); assertTrue("abuse.perReporterPushes" in Tunables.warnings)
        AbuseParams.replayWindowMin = 1000.0; assertEquals(1000.0, AbuseParams.replayWindowMin, 0.0); assertTrue("abuse.replayWindowMin" in Tunables.warnings) }

    // tinkabot gaps
    @Test fun sk1e_crowdCapWhileOfficialsUp() { val wp = setOf(LaneFeed.Service.WATER, LaneFeed.Service.POWER)
        assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(wp, setOf(ReportOrigin.CROWD), true))
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(wp, setOf(ReportOrigin.CROWD), false))   // grid-down not stricter
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(wp, setOf(ReportOrigin.CROWD, ReportOrigin.UTILITY), true))
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(wp)) }
    @Test fun c6a_criticalGroups() { val ec = setOf(LaneFeed.Service.E911, LaneFeed.Service.CELL)
        assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(ec, setOf(ReportOrigin.CROWD), true, 2))   // 0.6.32: bar applies officials-up by default
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(ec, setOf(ReportOrigin.CROWD), false, 2))
        CyberSettings.criticalGroupsBarMode = CriticalBarMode.BOTH_MODES
        assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(ec, setOf(ReportOrigin.CROWD), false, 2)); CyberSettings.reset()
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(ec, setOf(ReportOrigin.CROWD), false, 3))
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(ec, setOf(ReportOrigin.DEVICE_SELF_TEST, ReportOrigin.CROWD), false, 1)) }
    @Test fun familyNeverUnsealed() { val s = LocationShare("me", LatLon(1.0, 2.0), 0, false)
        assertNull(FamilySync.sendOrHold("Mom", s)); assertTrue(FamilySync.held.containsKey("Mom"))
        val kp = VaultCore.familyKeyPair(); FamilySync.familyPub = kp.public
        val d = FamilySync.sendOrHold("Mom", s)!!; assertTrue(d.payload.startsWith(FamilySync.SEALED_PREFIX)); assertFalse(FamilySync.held.containsKey("Mom"))
        assertEquals(FamilySync.locationDelta(s).copy(payload = "").payload, ""); assertNotNull(FamilySync.openLocation(kp.private, d.payload))
        LifeSafety.set("sealedFamilySharing", false); assertNull(FamilySync.outgoingLocation(s))
        val m = src("MainActivity.kt"); assertFalse(m.contains("upsert(FamilySync.locationDelta")); assertFalse(m.contains("enqueue(FamilySync.locationDelta")) }
    @Test fun lifeSafetyDefaultsAndSos() { LifeSafety.NAMES.forEach { assertEquals(it != "shareExactLocationWithAgencies", LifeSafety[it]) }
        val at = LatLon(44.977753, -93.265011); assertEquals(at, LifeSafety.sosLocation(at).first)
        assertEquals("location may be wrong", LifeSafety.sosLocation(at, gpsSuspect = true).second) }

    // Da Vinci + on-device finding
    @Test fun youHomeMerge() { val h = LatLon(44.98, -93.27)
        assertEquals(MapLabels.L("", "HOME"), MapLabels.of(h, h)); assertEquals(MapLabels.L("", "HOME"), MapLabels.of(LatLon(45.1, -93.27), h))   // 0.6.97 F59 (flipped): HOME at home, no YOU
        assertEquals(MapLabels.L("", "HOME"), MapLabels.of(null, h)); assertFalse(src("MapView.kt").contains("MapLabels.of(")) }
    @Test fun daVinciLeftovers() { val m = src("MainActivity.kt"); val p = src("MyPlansScreen.kt"); val mv = src("MapView.kt")
        assertFalse(m.contains("Text(\"▼ Close\", color = Color(0xFFFFB300)")); assertFalse(m.contains("Color(0xE6E65100)"))
        assertTrue(m.contains("SheetTitle.control(open)"))   // 0.6.55: neutral title row replaced the pill
        listOf("PlanCard(\"DESTINATION\")", "PlanCard(\"STAY AT DESTINATION\")", "PlanCard(\"STORM CHECK\")", "PlanSegments.MODES", "PlanSegments.sourceChip").forEach { assertTrue(it, p.contains(it)) }
        assertEquals("by road · Walk", PlanSegments.sourceChip(true, TravelMode.FOOT)); assertEquals("straight line", PlanSegments.sourceChip(false, TravelMode.ENGINE))
        assertTrue(mv.contains("MapLabelKit.pin("))   // 0.6.61: drawn from map_pin
       ; assertEquals("bottom", MapLabels.PIN_ANCHOR)
        assertTrue(java.io.File("src/main/res/drawable/ic_map_my_pin.xml").readText().contains("Anchor = bottom tip"))
        assertEquals("Place your pin", MapPinHint.TITLE) }
    @Test fun versionEverywhere() { assertTrue(java.io.File("build.gradle.kts").readText().contains("versionName = \"0.6.97\""))
        assertTrue(java.io.File("build.gradle.kts").readText().contains("versionCode = 143")) }
}
