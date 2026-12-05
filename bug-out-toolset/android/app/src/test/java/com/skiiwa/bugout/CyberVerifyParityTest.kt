package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.31: Helios's tools/cyber_verify vectors (73fe5b1, test_cyber_verify.py) run against the Kotlin code, so the app and the
 *  reference harness agree. DEFENSIVE ONLY: synthetic inputs. Divergence:
 *  none since 0.6.32: the hospital/911 3-group bar applies officials-up only by default (AMBIG-5); BOTH_MODES is a warned
 *  setting and the property is checked under both. */
class CyberVerifyParityTest {
    private val S = LaneFeed.Service.entries
    private val W = LaneFeed.Service.WATER; private val P = LaneFeed.Service.POWER; private val C = LaneFeed.Service.CELL
    private val I = LaneFeed.Service.INTERNET; private val H = LaneFeed.Service.HOSPITAL
    private fun crowd(t: Double, cell: Int, m: Double = 0.0) = CyberConfidence.Evidence(ReportOrigin.CROWD, t, "$cell", m)
    @Before @After fun reset() { CyberParams.reset(); CyberSettings.reset(); CyberConfidence.reset(); ConfirmClock.reset(); AlertTreeParams.reset(); Tunables.warnings.clear() }

    // A: confidence
    @Test fun a_thresholdAndWeights() { assertEquals(0.6, CyberParams.serviceDownConfidence, 0.0)
        assertEquals(mapOf(W to 1.0, H to 1.0, P to 0.9, C to 0.8, LaneFeed.Service.GAS to 0.7, LaneFeed.Service.FUEL to 0.6, LaneFeed.Service.PAYMENTS to 0.5,
            LaneFeed.Service.TRAFFIC_LIGHTS to 0.5, I to 0.4), CyberParams.serviceWeights - LaneFeed.Service.E911)
        assertEquals(1.0, CyberConfidence.weight(LaneFeed.Service.E911), 0.0) }   // AMBIG-2
    @Test fun a_atThresholdIsDown() { assertTrue(CyberConfidence.isDown(0.6)); assertFalse(CyberConfidence.isDown(0.5999)) }
    @Test fun a_noisyOrSpread() { val r = listOf(crowd(0.3, 1, 0.0), crowd(0.3, 2, 5.0), crowd(0.3, 3, 12.0))
        assertEquals(1 - Math.pow(0.7, 3.0), CyberConfidence.confidence(r), 1e-9); assertTrue(CyberConfidence.isDown(CyberConfidence.confidence(r)))
        val r2 = listOf(crowd(0.3, 1, 0.0), crowd(0.3, 2, 12.0)); assertEquals(0.51 * 0.8, CyberConfidence.confidence(r2), 1e-9); assertFalse(CyberConfidence.isDown(CyberConfidence.confidence(r2))) }
    @Test fun a_spreadIsModifierNotGate() { val c = CyberConfidence.confidence(listOf(crowd(0.9, 1))); assertEquals(0.72, c, 1e-9); assertTrue(CyberConfidence.isDown(c)) }
    @Test fun a_deviceAndOfficial() { assertEquals(0.3, CyberConfidence.value(CyberConfidence.Evidence(ReportOrigin.DEVICE_SELF_TEST, 1.0, null, 0.0)), 1e-9)
        assertEquals(1.0, CyberConfidence.value(CyberConfidence.Evidence(ReportOrigin.OFFICIAL, 0.0, null, 0.0)), 0.0)
        assertEquals(1.0, CyberConfidence.confidence(listOf(CyberConfidence.Evidence(ReportOrigin.UTILITY, 0.0, "1", 0.0))), 0.0) }
    @Test fun a_weightsDontGateDown() { assertEquals(WeightsMode.STACK_SCORE, CyberConfidence.weightsMode)   // AMBIG-1
        assertTrue(CyberConfidence.isDown(CyberConfidence.confidence(listOf(CyberConfidence.Evidence(ReportOrigin.OFFICIAL, 1.0, "1", 0.0))))) }
    @Test fun a_stackScore() { assertEquals(2.3, CyberConfidence.stackScore(setOf(W, P, I)), 1e-9); assertEquals(W, CyberConfidence.ranked(setOf(I, P, W)).first()) }
    @Test fun a_outOfRangeWarnsNotClamps() { CyberParams.serviceDownConfidence = 1.2; assertTrue("cyber.serviceDownConfidence" in Tunables.warnings); assertEquals(1.2, CyberParams.serviceDownConfidence, 0.0) }

    // B: windows
    private fun ca(vararg p: Pair<Double, Double>) = ConfirmClock.confirmedAt(p.toList())
    @Test fun b_exactly10() = assertEquals(10.0, ca(0.0 to .7, 10.0 to .7)!!, 0.0)
    @Test fun b_justUnder() = assertNull(ca(0.0 to .7, 9.99 to .7))
    @Test fun b_dipRestarts() = assertNull(ca(0.0 to .7, 6.0 to .7, 7.0 to .5, 8.0 to .7, 17.9 to .7))
    @Test fun b_dipThenFull() = assertEquals(18.0, ca(0.0 to .7, 7.0 to .5, 8.0 to .7, 18.0 to .7)!!, 0.0)
    @Test fun b_atThreshold() = assertEquals(10.0, ca(0.0 to .6, 10.0 to .6)!!, 0.0)
    @Test fun b_dipResetsOffWarns() { ConfirmClock.confirmDipResets = false; assertTrue("cyber.confirmDipResets" in Tunables.warnings)
        assertEquals(17.9, ca(0.0 to .7, 6.0 to .7, 7.0 to .5, 8.0 to .7, 17.9 to .7)!!, 0.0) }
    @Test fun b_stack6hIncluded() = assertEquals(setOf(W, P), CyberSettings.stacked(mapOf(W to 0.0, P to 6.0)))
    @Test fun b_stackPast6h() = assertEquals(setOf(P), CyberSettings.stacked(mapOf(W to 0.0, P to 6.01)))
    @Test fun b_stackJustUnder() = assertEquals(setOf(W, P, C), CyberSettings.stacked(mapOf(W to 0.0, P to 5.99, C to 3.0)))
    @Test fun b_slidingNotChain() = assertEquals(setOf(P, C), CyberSettings.stacked(mapOf(W to 0.0, P to 5.0, C to 10.0)))
    @Test fun b_empty() = assertEquals(emptySet<LaneFeed.Service>(), CyberSettings.stacked(emptyMap()))

    // C: grid-down never stricter (random property, same seed idea as the harness)
    @Test fun c_gridDownNeverStricter() { val rnd = java.util.Random(20261014); val L = LaneFeed.CyberLevel.entries
        val origins = ReportOrigin.entries
        repeat(20_000) {
            val down = S.filter { rnd.nextBoolean() }.toSet(); val org = origins.filter { rnd.nextBoolean() }.toSet()
            LaneFeed.cyberWatchAt = 1 + rnd.nextInt(4); LaneFeed.cyberWarningAt = 2 + rnd.nextInt(5)
            CyberParams.loneCriticalLevel = L[rnd.nextInt(3)]; CyberSettings.crowdOnlyMaxLevelOfficialsUp = L[rnd.nextInt(3)]
            CyberSettings.criticalMinIndependentGroups = 1 + rnd.nextInt(6)
            CyberSettings.criticalGroupsBarMode = CriticalBarMode.entries[rnd.nextInt(2)]
            val g = rnd.nextInt(9); val corr = rnd.nextDouble() < .3; val ov = rnd.nextDouble() < .2
            val up = LaneFeed.cyber(down, org, true, g, corr, ov); val gd = LaneFeed.cyber(down, org, false, g, corr, ov)
            assertTrue("$down $org $up > $gd", gd.ordinal >= up.ordinal) }
        LaneFeed.cyberWatchAt = 2; LaneFeed.cyberWarningAt = 3 }
    // 0.6.34 (Skippy cleanup #9): crowd-only caps are SKV-01/02 (officials up -> WATCH) and SKV-04 (grid-down -> WARNING), owned by DrillSkvTest.
    @Test fun c_crowdOnlyCaps() { val skv = DrillSkvTest(); listOf("SKV-01", "SKV-02", "SKV-04").forEach { assertEquals(it, emptyList<String>(), skv.failuresFor(it)) } }
    // 0.6.34 (Skippy cleanup #8): one source of truth for the hospital/911 bar: code default 3, officials-up only, matches PLAN-cyber row C6.
    @Test fun c_hospitalBarSingleSource() { assertEquals(3, CyberSettings.criticalMinIndependentGroups); assertEquals(CriticalBarMode.OFFICIALS_UP_ONLY, CyberSettings.criticalGroupsBarMode)
        val c6 = java.io.File("../../docs/PLAN-cyber-phone-side.md").readLines().first { it.startsWith("| **C6**") }
        assertTrue(c6, c6.contains("**3** groups") && c6.contains("officials-up only")) }
    @Test fun c_corroborationLifts() = assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(setOf(W, P, C), setOf(ReportOrigin.CROWD), true, corroborated = true))
    @Test fun c_overrideLiftsOnlyWhenOn() { assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(setOf(W, P, C), setOf(ReportOrigin.CROWD), true, highThreatOverride = true))
        AlertTreeParams.crowdOverrideWhileOfficialsUp = false
        assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(setOf(W, P, C), setOf(ReportOrigin.CROWD), true, highThreatOverride = true)) }
    @Test fun c_loneCritical() { assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(setOf(H), setOf(ReportOrigin.OFFICIAL), true))
        assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(setOf(LaneFeed.Service.E911))) }

    // D: dial-back (cyber pushes use the alert tree's guard)
    @Test fun d_neverMutesCriticalWhenOff() { val rnd = java.util.Random(7)
        repeat(5000) { AlertTreeParams.alertSensitivity = AlertSensitivity.entries[rnd.nextInt(3)]
            val l = LaneFeed.CyberLevel.entries[rnd.nextInt(3)]; val down = S.filter { rnd.nextBoolean() }.toSet()
            val org = ReportOrigin.entries.filter { rnd.nextBoolean() }.toSet()
            if (CyberAlerts.critical(l, down, org)) assertFalse(CyberAlerts.muted(l, down, org)) } }
    @Test fun d_nonCriticalDialedBack() { AlertTreeParams.alertSensitivity = AlertSensitivity.LOW
        assertTrue(CyberAlerts.muted(LaneFeed.CyberLevel.WATCH, setOf(W, P), setOf(ReportOrigin.CROWD))) }
    @Test fun d_toggleOnCanMute() { AlertTreeParams.alertSensitivity = AlertSensitivity.LOW; AlertTreeParams.allowDialBackSilenceCritical = true
        assertTrue(CyberAlerts.muted(LaneFeed.CyberLevel.WARNING, setOf(W, P, C), setOf(ReportOrigin.OFFICIAL))) }
    @Test fun d_defaultOff() = assertFalse(AlertTreeParams.allowDialBackSilenceCritical)
}
