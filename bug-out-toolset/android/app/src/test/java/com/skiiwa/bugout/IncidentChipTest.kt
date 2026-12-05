package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class IncidentChipTest {
    private val est = { mi: Double -> IncidentRadius(mi, RadiusSrc.EST, 0L) }
    @Test fun quakeChip() {
        val i = Scenario.EARTHQUAKE.incident()
        assertEquals(IncidentType.EARTHQUAKE, i.type); assertEquals(8.0, i.magnitude!!, 0.0)
        assertEquals("M8.0 · ~75 mi radius (est.)", IncidentChip.text(i, est(75.0)))
        assertEquals("M8.0 · ~75 mi radius (ShakeMap map area)", IncidentChip.text(i, IncidentRadius(75.0, RadiusSrc.USGS, 0)))
        assertTrue(IncidentChip.showsIcon(i)); assertFalse(IncidentChip.text(i, est(75.0)).contains("blocked"))
        assertTrue(IncidentChip.describe(i, est(75.0)).startsWith("Earthquake, magnitude 8.0, about 75 mile radius"))
    }
    @Test fun hurricaneTornadoOthers() {
        assertEquals("Cat 3 · ~120 mi radius (est.)", IncidentChip.text(Incident(IncidentType.HURRICANE, "Hurricane", category = 3), est(120.0)))
        assertEquals("EF2 · 6 mi path · ~1 mi (est.)", IncidentChip.text(Incident(IncidentType.TORNADO, "Tornado", ef = 2, pathMi = 6.0), est(1.0)))
        assertEquals("~1 mi (est.)", IncidentChip.text(Incident(IncidentType.TORNADO, "Tornado"), est(1.0)))
        assertEquals("~10 mi radius (est.)", IncidentChip.text(Scenario.NUCLEAR.incident(), est(10.0)))
        assertEquals("~3 mi radius (est.)", IncidentChip.text(Incident(IncidentType.EXPLOSION, "Attack"), est(3.0)))
        assertEquals("EMP · radius unknown", IncidentChip.text(Scenario.EMP.incident(), null))
    }
    @Test fun riotIsWordNotIcon() {
        val i = Scenario.RIOTS.incident()
        assertFalse(IncidentChip.showsIcon(i)); assertEquals("Riots · ~0.8 mi radius (est.)", IncidentChip.text(i, est(0.75)))
        assertTrue(IncidentChip.describe(i, est(2.0)).startsWith("Riot"))
    }
    @Test fun radiation() {
        val db = Incident(IncidentType.RADIATION, "Radiation", radKind = RadKind.DIRTY_BOMB)
        assertEquals("Dirty bomb · ~1 mi radius (est.)", IncidentChip.text(db, est(1.0)))
        assertTrue(IncidentChip.describe(db, est(1.0)).startsWith("Radiation event"))
        val nk = Incident(IncidentType.RADIATION, "Radiation", radKind = RadKind.NUCLEAR, yieldKt = 10.0)
        assertEquals("Nuclear · ~10 kt · ~3 mi radius (est.)", IncidentChip.text(nk, est(3.0)))
        // fallback defaults by kind, adjustable, labeled est.
        Tunables.reset()
        assertEquals(15.0, QuakeRadius.pick(db, null, null, 0)!!.mi, 0.0)
        assertEquals(75.0, QuakeRadius.pick(nk, null, null, 0)!!.mi, 0.0)
        assertEquals("Nuclear · ~10 kt · ~75 mi radius (est.)", IncidentChip.text(nk, QuakeRadius.pick(nk, null, null, 0)))
        assertEquals("Dirty bomb · ~15 mi radius (est.)", IncidentChip.text(db, QuakeRadius.pick(db, null, null, 0)))
        Tunables.radNukeMi = 40.0; Tunables.radDirtyMi = 5.0
        assertEquals(40.0, QuakeRadius.pick(nk, null, null, 0)!!.mi, 0.0)
        assertEquals(5.0, QuakeRadius.pick(db, null, null, 0)!!.mi, 0.0)
        Tunables.reset()
        // authority feed radius wins
        assertEquals(2.5, QuakeRadius.pick(nk.copy(radiusMi = 2.5), null, null, 0)!!.mi, 0.0)
    }
    @Test fun quakeFallbackFormula() {
        // Bakun & Wentworth 1997 solved for MMI VI
        assertEquals(10.0.pow((3.67 + 1.17 * 8 - 6) / 3.19), QuakeRadius.estimateKm(8.0), 1e-9)
        assertTrue(QuakeRadius.estimateKm(7.0) < QuakeRadius.estimateKm(8.0))
        assertEquals(1.0, QuakeRadius.estimateKm(1.0), 0.0)
        val r = QuakeRadius.pick(Scenario.EARTHQUAKE.incident(), null, null, 5)!!
        assertEquals(RadiusSrc.EST, r.src); assertTrue(IncidentChip.text(Scenario.EARTHQUAKE.incident(), r).endsWith("(est.)"))
    }
    private fun Double.pow(e: Double) = Math.pow(this, e)
    @Test fun usgsPreferredThenCache() {
        val i = Scenario.EARTHQUAKE.incident(); val cached = IncidentRadius(80.0, RadiusSrc.USGS, 1000)
        assertEquals(RadiusSrc.USGS, QuakeRadius.pick(i, 70.0, cached, 9)!!.src)
        assertEquals(70.0, QuakeRadius.pick(i, 70.0, cached, 9)!!.mi, 0.0)
        assertEquals(cached, QuakeRadius.pick(i, null, cached, 9))
        assertEquals(cached, QuakeRadius.decode(QuakeRadius.encode(cached)))
        assertNull(QuakeRadius.decode("junk"))
        assertTrue(IncidentChip.sourceLine(cached, 1000 + 3 * 3600_000L).startsWith("Radius source: USGS ShakeMap map area · "))
    }
    @Test fun shakemapParsing() {
        val detail = """{"properties":{"products":{"shakemap":[{"contents":{"download/info.json":{"url":"https://x/info.json"}}}]}}}"""
        assertEquals("https://x/info.json", QuakeRadius.infoUrl(detail)); assertNull(QuakeRadius.infoUrl("{}"))
        val info = """{"output":{"map_information":{"min":{"latitude":32.0,"longitude":-98.0},"max":{"latitude":34.0,"longitude":-96.0}}}}"""
        val mi = QuakeRadius.extentMi(info)!!; assertTrue(mi in 60.0..70.0)
        assertNull(QuakeRadius.extentMi("{}"))
    }
    @Test fun blockedLineAndIcons() {
        assertEquals("Routes blocked: 2", IncidentChip.blockedLine(2))
        assertEquals(14, IncidentType.values().size)
        assertEquals(5, IncidentType.values().count { !it.chipIcon })
        IncidentType.values().mapNotNull { it.icon }.let { assertEquals(it.size, it.toSet().size) }
    }
    @Test fun unitFlipDrivesMainLabels() {
        val q = Scenario.EARTHQUAKE.incident(); val r = IncidentRadius(75.0, RadiusSrc.EST, 0)
        try {
            Us.metric = false
            assertEquals("M8.0 · ~75 mi radius (est.)", IncidentChip.text(q, r))
            assertTrue(IncidentChip.describe(q, r).contains("75 mile radius"))
            assertEquals("— mph", TripEta.chip(TravelMode.BIKE, null, null, true).substringAfter(" "))
            Us.metric = true
            assertEquals("M8.0 · ~121 km radius (est.)", IncidentChip.text(q, r))
            assertTrue(IncidentChip.describe(q, r).contains("121 kilometer radius"))
            assertEquals("— km/h", TripEta.chip(TravelMode.BIKE, null, null, true).substringAfter(" "))
            assertEquals("EF2 · 9.7 km path · ~1.6 km (est.)".substringBefore(" ·"), IncidentChip.text(Incident(IncidentType.TORNADO, "Tornado", ef = 2, pathMi = 6.0), r).substringBefore(" ·"))
            assertTrue(IncidentChip.text(Incident(IncidentType.TORNADO, "Tornado", ef = 2, pathMi = 6.0), r).contains("10 km path"))
            assertTrue(Us.dist(5.0).endsWith("km"))
        } finally { Us.metric = false }
    }
}
