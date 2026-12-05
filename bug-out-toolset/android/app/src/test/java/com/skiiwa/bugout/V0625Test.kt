package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.25: Da Vinci art wire + Saxon UI + Helios N1-N7. Skippy + Da Vinci Plans redesign -> 0.6.26. */
class V0625Test {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun O() = LaneStorm.P(0.0, 0.0)
    private fun coneIn() = AlertLogicTree.cone(O(), LaneStorm.P(-8.0, 0.0), LaneStorm.vec(40.0, 90.0), 2.0)
    private fun noTrack(d: Double) = ConePosition(false, false, null, null, 0.0, null, null, 0, StormTrack.NONE, TrackSource.NONE, d)
    @Before fun up() { AlertTreeParams.reset(); Tunables.reset(); AlertMapLayer.items.clear(); StormWatch.routeSampleMi = 0.25 }
    @After fun down() { AlertTreeParams.reset(); Tunables.reset(); AlertMapLayer.items.clear() }

    @Test fun n1_highThreatByDefaultIsKinds() { assertEquals(HighThreatBy.KINDS, AlertTreeParams.highThreatBy)
        val out = AlertLogicTree.evaluate(TreeInput("x", "power_outage", coneIn(), null, reportedSeverity = 5, localTrust = 0.0, officialsUp = true)).outcome
        assertEquals(TreeOutcome.SHOW, out)   // sev alone never unlocks the override
        val ht = AlertLogicTree.evaluate(TreeInput("t", "tornado", coneIn(), null, reportedSeverity = 5, localTrust = 0.0, officialsUp = true, headingOffDeg = 0.0, coneMarginMi = 0.5)).outcome
        assertEquals(TreeOutcome.PUSH_ELIGIBLE, ht) }

    @Test fun n2_noTrackCappedAndHazardGate() { AlertTreeParams.noTrackMaxSev = 3
        val r = AlertLogicTree.evaluate(TreeInput("x", "tornado", noTrack(1.0), null, reportedSeverity = 5, localTrust = 0.0, officialsUp = true, headingOffDeg = 0.0, coneMarginMi = 0.5))
        assertTrue(r.severity <= 3)
        val unknown = AlertLogicTree.evaluate(TreeInput("x", "tornado", noTrack(1.0), null, reportedSeverity = 5, localTrust = 0.0, officialsUp = true))
        assertEquals(TreeOutcome.SHOW, unknown.outcome)   // unknown heading/margin = fail for zero-trust
        assertTrue(src("AlertLogicTree.kt").contains("noTrackMaxSev")) }

    @Test fun n3_dialBackLabelDescribesBehavior() { assertTrue(DIALBACK_LABEL.contains("severity 4 becomes a map notice"))
        assertTrue(DIALBACK_LABEL.contains("severity 5 still pushes")); assertTrue(DIALBACK_LABEL.contains("Normal and High silence nothing"))
        assertTrue(src("AlertLogicTree.kt").contains("DIALBACK_LABEL")) }

    @Test fun n4_zeroTrustWarnsBelow4_pushMinSevPersisted() {
        Tunables.warnings.clear(); AlertTreeParams.zeroTrustMinSeverity = 3
        assertTrue(Tunables.warnings.containsKey("zeroTrustMinSeverity"))
        assertTrue(src("AlertLogicTree.kt").contains("putInt(\"pushMinSev\"")); assertTrue(src("AlertLogicTree.kt").contains("Push from severity"))
        assertFalse(src("AlertLogicTree.kt").contains("quiet in-app notice")) }

    @Test fun n6_mapLayerKeyedByAlertId() { val d = AlertDecision(AlertLevel.WATCH, "Storm may reach you", setOf(SourceKind.OFFICIAL))
        val r = TreeResult(4, 1.0, 4.0, TreeOutcome.SHOW, false, "x", d)
        AlertMapLayer.put(d, r, AlertMapLayer.key("s1", null, d.text)); AlertMapLayer.put(d, r, AlertMapLayer.key("s2", null, d.text))
        assertEquals(2, AlertMapLayer.items.size)
        AlertMapLayer.put(d.copy(text = "other"), r, AlertMapLayer.key("s1", null, "other")); assertEquals(2, AlertMapLayer.items.size) }

    @Test fun n7_routeSampledByDistance() { StormWatch.routeSampleMi = 0.25
        val path = (0..20).map { LatLon(32.0 + it * 0.0045, -96.8) }   // ~0.3 mi steps -> ~6 mi
        val pts = StormWatch.routePoints(path, 60.0); assertTrue(pts.size >= 4); assertEquals(60.0, pts.last().second.second, 1e-6)
        assertTrue(src("StormWatch.kt").contains("routeSampleMi")) }

    @Test fun saxon_uiFixes() { val m = src("MainActivity.kt"); assertTrue(m.contains("or tap Cancel") || src("MyPlans.kt").contains("or tap Cancel"))
        assertTrue(m.contains("Simulate 911  ·  DRILL")); assertFalse(m.contains("OutlinedButton(onClick = { drillMode = true") && m.contains("Text(\"Simulate 911\""))
        assertTrue(m.contains("primaryTabs")); assertTrue(m.contains("DropdownMenuItem({ Text(\"My plans\")")); assertTrue(m.contains("Saxon #1") || m.contains("Perseus #12"))
        assertTrue(src("MyPlansScreen.kt").contains("PinLabel.name")); assertTrue(src("MyPlansScreen.kt").contains("PinLabel.coords")) }

    @Test fun art_wired() { assertTrue(DisasterIcons.ALL.size >= 30); assertEquals(R.drawable.ic_badge_hp_vehicle_v2, DisasterIcons.BADGES.first { it.first.startsWith("High-priority") }.second)
        assertTrue(Enc10Art.DRAWABLES.containsKey("branch_radiation")); assertTrue(TornadoStrength.ICONS_OR_ASSET())
        assertTrue(java.io.File("src/main/res/drawable/ic_disaster_nuclear_detonation.xml").exists())
        assertTrue(java.io.File("src/main/res/drawable/enc_10_escape.xml").exists())
        assertTrue(java.io.File("src/main/assets/encyclopedia/enc_10_labels.json").exists())
        assertTrue(java.io.File("src/main/assets/tornado_strength_labels.json").exists())
        assertFalse(java.io.File("src/main/res/drawable").walkTopDown().any { it.isFile && it.readText().contains("take shelter now") }) }

    @Test fun pushGateFlushKeepsHeld() { var down = false; val got = mutableListOf<String>()
        val n = AlertNotifier({ down }, { got += it.text })
        n.enqueue(AlertDecision(AlertLevel.TOP, "crowd", setOf(SourceKind.CROWD), crowd = AlertThresholds.Fused(0.8, 2, false), treeSoloPush = true))
        assertEquals(0, n.flush()); assertTrue(got.isEmpty())   // officials up -> held
        down = true; assertEquals(1, n.flush()); assertEquals(listOf("crowd"), got) }

    @Test fun photoShareUnblurredNeedsVerified() { assertFalse(PhotoShare.unblurredShareAvailable)
        PhotoShare.syncTrustLevel(AuthLevel.FEMA); PhotoShare.setTrustLevelVerifiedForTests(true)
        assertTrue(PhotoShare.unblurredShareAvailable); PhotoShare.setTrustLevelVerifiedForTests(false) }
}
private fun TornadoStrength.ICONS_OR_ASSET() = ASSET.isNotEmpty()
