package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.69: sample scenario hazards only during a drill, always labelled DRILL. */
class V0669Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun noSampleHazardsOutsideDrill() { Scenario.entries.forEach { assertTrue(it.name, DrillHazards.of(it, false, 1L).isEmpty()) } }
    @Test fun drillHazardsLabelled() { val h = DrillHazards.of(Scenario.EARTHQUAKE, true, 5L)
        assertEquals(Scenario.EARTHQUAKE.hazards.size, h.size); assertTrue(h.all { it.name.startsWith("DRILL · ") && it.timeMs == 5L })
        assertTrue(h.any { it.name.contains("I-35W at I-30") }); assertEquals("DRILL · x", DrillHazards.label(DrillHazards.label("x"))) }
    @Test fun everyConsumerGoesThroughTheGate() { val m = src("MainActivity.kt")
        assertTrue(m.contains("val scenHaz = DrillHazards.of(scenario, drillMode, scenStartMs)")); assertFalse(m.contains("scenario.hazards.map"))
        // map (routeHazards), family checks (famHazards) and routing avoidance (hardEx) all use scenHaz
        listOf("val famHazards = scenHaz", "val hardEx = semiHard + scenHaz", "val routeHazards = semiHard + scenHaz").forEach { assertTrue(it, m.contains(it)) } }
    @Test fun lockedColoursSourceOfTruth() { assertEquals("eb357b7f575ef1b7c576a6efab630e79", Nav3d.LOCKED_MD5) }
}
