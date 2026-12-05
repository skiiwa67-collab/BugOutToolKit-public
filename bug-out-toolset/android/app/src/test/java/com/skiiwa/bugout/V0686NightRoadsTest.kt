package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686NightRoadsTest {
    private val bg = "#000000"
    @Test fun contrastTargets() { val (loc, hwy) = NightRoads.fills("#22170A", "#2E1F0E", bg)
        assertTrue(ThemeCheck.cr(loc, bg) >= 3.0); assertTrue(ThemeCheck.cr(hwy, bg) >= 4.5); assertTrue(ThemeCheck.lum(hwy) > ThemeCheck.lum(loc)) }
    @Test fun hueKeptNoRed() { val (loc, _) = NightRoads.fills("#22170A", "#2E1F0E", bg); val h = NightRoads.hsl(loc)[0]
        assertEquals(NightRoads.hsl("#22170A")[0], h, 4.0); assertTrue(h > 15) }
    @Test fun liftAtLeast25() { val l0 = NightRoads.hsl("#22170A")[2]; assertTrue(NightRoads.hsl(NightRoads.fills("#22170A", "#2E1F0E", bg).first)[2] - l0 >= 25) }
    @Test fun labelContrast() { val (loc, _) = NightRoads.fills("#22170A", "#2E1F0E", bg); assertTrue(ThemeCheck.cr(NightRoads.LABEL, loc) >= 4.5) }
    @Test fun wiredNightOnly() { val s = java.io.File("src/main/java/com/skiiwa/bugout/ThemeMap.kt").readText(); assertTrue(s.contains("NightRoads.fills(")); assertTrue(s.contains("if (nightOps(t))")) }
}
