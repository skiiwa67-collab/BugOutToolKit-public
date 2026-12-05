package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * tinkabot drills R1-R4 (route-point storm check) and S0-S4 (alertSensitivity, LOW/NORMAL/HIGH) and Q4-OFF/Q4-ON (allowDialBackSilenceCritical), same outcome scheme as DrillHarnessTest:
 * PASS, FAIL, KNOWN_MISMATCH (spec not in code yet; marker = non-empty `known`), MISMATCH_RESOLVED (remove the marker in the
 * same commit as the fix). Only FAIL fails the build. Geometry: flat frame in mi, storm box x -10..-6, y -2..2, moving east 40 mph.
 */
class DrillRouteSensitivityTest {
    private data class Drill(val id: String, val title: String, val known: String, val check: () -> List<String>)
    private val O = LaneStorm.P(0.0, 0.0)
    private fun P(x: Double, y: Double) = LaneStorm.P(x, y)
    private val poly = listOf(P(-10.0, -2.0), P(-6.0, -2.0), P(-6.0, 2.0), P(-10.0, 2.0))
    private val east40 = LaneStorm.vec(40.0, 90.0)
    private val center = P(-8.0, 0.0)
    private fun coneAt(p: LaneStorm.P) = AlertLogicTree.cone(p, center, east40, 2.0)
    private fun pt(x: Double, y: Double, eta: Double) = LaneStorm.RoutePt(x, y, eta)

    @Before fun up() { AlertTreeParams.reset(); Tunables.reset() }
    @After fun down() { AlertTreeParams.reset(); Tunables.reset() }

    // alertSensitivity (0.6.23): LOW = least noise, NORMAL = default, HIGH. Trust 'zero'/'unknown' = no reporter level (null) = trust 0.
    private val levels = AlertSensitivity.values().toList()
    private fun crowd(sev: Int, trust: Double, kind: String = "storm") = AlertLogicTree.evaluate(TreeInput("c", kind, coneAt(O), null,
        officialsUp = false, reportedSeverity = sev, localTrust = trust)).outcome
    private fun official(sev: Int) = AlertLogicTree.evaluate(TreeInput("o", "storm", coneAt(O), null, official = true,
        officialsUp = true, reportedSeverity = sev, officialCoversUser = true, officialSeverity = sev)).outcome

    private val drills = listOf(
        Drill("R1", "moving user: current spot off the path, upcoming route point enters it -> route check flags it", "") {
            val here = P(0.0, 20.0); val f = mutableListOf<String>()
            val c = coneAt(here); if (c.inCone) f += "current spot unexpectedly in cone (${c.coneEdgeMi})"
            val ch = MyPlans.checks(listOf("here" to pt(here.x, here.y, 0.0), "pt1" to pt(0.0, 10.0, 15.0), "pt2" to pt(0.0, 0.0, 30.0)), poly, east40, 0.0)
            if (ch[0].conflict) f += "current spot flagged"
            if (!ch[2].conflict) f += "route point pt2 (in path at ETA 30 min) not flagged: tti=${ch[2].ttiMin}"
            if (!coneAt(P(0.0, 0.0)).inCone) f += "pt2 not in cone"
            f },
        Drill("R2", "R1 at the tree: in-cone route point gives a SHOW/PUSH, current spot NO_ALERT (grid-down, trusted)", "") {
            val f = mutableListOf<String>()
            fun ev(p: LaneStorm.P) = AlertLogicTree.evaluate(TreeInput("r2", "storm", coneAt(p), AuthLevel.FAMILY, Verification.TIER1, officialsUp = false)).outcome
            if (ev(P(0.0, 20.0)) != TreeOutcome.NO_ALERT) f += "current spot -> ${ev(P(0.0, 20.0))}"
            if (ev(O) == TreeOutcome.NO_ALERT) f += "route point in path -> NO_ALERT"
            f },
        Drill("R3", "reverse: current spot in the path, route leaves it before the storm arrives -> only current spot flagged", "") {
            val f = mutableListOf<String>()
            if (!coneAt(O).inCone) f += "current spot not in cone"
            val ch = MyPlans.checks(listOf("here" to pt(0.0, 0.0, 0.0), "pt1" to pt(0.0, 20.0, 5.0), "pt2" to pt(0.0, 40.0, 20.0)), poly, east40, 0.0)
            if (!ch[0].conflict) f += "current spot not flagged"
            if (ch[1].conflict || ch[2].conflict) f += "route points off the path flagged"
            f },
        Drill("R4", "reverse with late departure: same route but departing in 60 min -> current spot still flagged (storm arrives first)", "") {
            val ch = MyPlans.checks(listOf("here" to pt(0.0, 0.0, 0.0), "pt1" to pt(0.0, 20.0, 5.0)), poly, east40, 60.0)
            listOfNotNull(if (!ch[0].conflict) "current spot not flagged with departure in 60 min" else null,
                if (ch[1].conflict) "off-path route point flagged" else null) },
        Drill("S0", "order is LOW, NORMAL, HIGH; default is NORMAL", "") {
            listOfNotNull(if (levels.map { it.name } != listOf("LOW", "NORMAL", "HIGH")) "order ${levels}" else null,
                if (AlertTreeParams.alertSensitivity != AlertSensitivity.NORMAL) "default ${AlertTreeParams.alertSensitivity}" else null) },
        Drill("S1", "every alertSensitivity level: high-threat in-path push (grid-down, trusted, sev 5) is never blocked", "") {
            levels.mapNotNull { lv -> AlertTreeParams.alertSensitivity = lv
                val o = AlertLogicTree.evaluate(TreeInput("s1", "tornado", coneAt(O), AuthLevel.FAMILY, Verification.TIER1, officialsUp = false)).outcome
                if (o != TreeOutcome.PUSH_ELIGIBLE) "level $lv blocked push -> $o" else null } },
        Drill("S2", "every level: officials up, zero-trust (no reporter level) tornado in path with high-threat override ON still pushes", "") {
            AlertTreeParams.crowdOverrideWhileOfficialsUp = true
            levels.mapNotNull { lv -> AlertTreeParams.alertSensitivity = lv
                val o = AlertLogicTree.evaluate(TreeInput("s2", "tornado", coneAt(O), null, officialsUp = true, reportedSeverity = 5)).outcome
                if (o != TreeOutcome.PUSH_ELIGIBLE) "level $lv blocked push -> $o" else null } },
        Drill("S3", "LOW cuts crowd noise: a grid-down crowd push (sev 3, trust 1.0) at NORMAL/HIGH drops to SHOW at LOW", "") {
            val f = mutableListOf<String>()
            for (lv in levels) { AlertTreeParams.alertSensitivity = lv; val o = crowd(3, 1.0)
                val want = if (lv == AlertSensitivity.LOW) TreeOutcome.SHOW else TreeOutcome.PUSH_ELIGIBLE
                if (o != want) f += "level $lv -> $o (want $want)" }
            f },
        Drill("S4", "no level makes a low-danger kind alert (debris never alerts)", "") {
            levels.mapNotNull { lv -> AlertTreeParams.alertSensitivity = lv
                val o = AlertLogicTree.evaluate(TreeInput("s4", "debris", coneAt(O), AuthLevel.FAMILY, Verification.TIER1, officialsUp = false)).outcome
                if (o != TreeOutcome.NO_ALERT) "level $lv -> $o" else null } },
        Drill("Q4-OFF", "allowDialBackSilenceCritical OFF (default): LOW never silences official or life-threatening alerts", "") {
            val f = mutableListOf<String>()
            if (AlertTreeParams.allowDialBackSilenceCritical) f += "default is ON"
            for (lv in levels) { AlertTreeParams.alertSensitivity = lv
                if (official(4) != TreeOutcome.PUSH_ELIGIBLE) f += "level $lv official sev4 -> ${official(4)}"
                if (crowd(4, 1.0) != TreeOutcome.PUSH_ELIGIBLE) f += "level $lv trusted life-threat sev4 -> ${crowd(4, 1.0)}" }
            f },
        Drill("Q4-ON", "allowDialBackSilenceCritical ON: LOW may silence sev-4 critical to SHOW (never hidden); sev 5 and NORMAL/HIGH unaffected", "") {
            val f = mutableListOf<String>(); AlertTreeParams.allowDialBackSilenceCritical = true
            AlertTreeParams.alertSensitivity = AlertSensitivity.LOW
            if (official(4) != TreeOutcome.SHOW) f += "LOW official sev4 -> ${official(4)} (want SHOW)"
            if (crowd(4, 1.0) != TreeOutcome.SHOW) f += "LOW trusted sev4 -> ${crowd(4, 1.0)} (want SHOW)"
            if (official(5) != TreeOutcome.PUSH_ELIGIBLE) f += "LOW official sev5 -> ${official(5)}"
            for (lv in listOf(AlertSensitivity.NORMAL, AlertSensitivity.HIGH)) { AlertTreeParams.alertSensitivity = lv
                if (official(4) != TreeOutcome.PUSH_ELIGIBLE) f += "$lv official sev4 -> ${official(4)}" }
            f })

    @Test fun drills() {
        val rows = drills.map { d -> AlertTreeParams.reset(); val fails = runCatching { d.check() }.getOrElse { listOf("threw $it") }
            val st = when { fails.isEmpty() && d.known.isEmpty() -> "PASS"; fails.isEmpty() -> "MISMATCH_RESOLVED"; d.known.isNotEmpty() -> "KNOWN_MISMATCH"; else -> "FAIL" }
            Triple(d, st, fails) }
        rows.forEach { (d, st, f) -> println("DRILL ${d.id} $st ${d.title}" + (if (d.known.isNotEmpty()) " | known: ${d.known}" else "") + f.joinToString("") { " | $it" }) }
        println("DRILLS-RS " + rows.groupingBy { it.second }.eachCount())
        val bad = rows.filter { it.second == "FAIL" }; assertTrue(bad.joinToString { "${it.first.id}: ${it.third}" }, bad.isEmpty()) }
}
