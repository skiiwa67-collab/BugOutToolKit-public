package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.96 e4 T2 (mode icon + ETA ladder), F35 (icon reads route.mode; Rerouting until the new route), F44/F46 (ETA one unit, NBSP tokens). */
class V0696ModeEtaTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val nb = '\u00A0'
    private val pts = listOf(LatLon(10.0, 20.0), LatLon(10.0, 20.01))
    private val car = RoadRoute(pts, 1.2, 1.5, emptyList(), "Valhalla", emptyList(), mode = TravelMode.ENGINE)
    private val noon = java.util.Calendar.getInstance().apply { set(2026, 9, 24, 12, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis

    @Test fun ladder_fullDropMilesDropEtaThenWrap() { Us.metric = false
        val f = ModeEta.forms(car, null, noon); val d = Us.dist(car.km).replace(' ', nb)
        assertEquals(listOf("ETA 12:02${nb}PM · 2${nb}min · $d", "ETA 12:02${nb}PM · 2${nb}min", "12:02${nb}PM · 2${nb}min", "12:02${nb}PM$nb·\n2${nb}min"), f)
        // every form keeps the clock AND the duration; the clock never shows alone
        f.forEach { assertTrue(it, it.contains("12:02${nb}PM") && it.contains("2${nb}min")) }
        assertEquals(f.last(), EtaChip95.options(car, null, noon).last()); assertEquals(f.last(), EtaChip95.from(f, 99).single()) }

    @Test fun f46_tokensNeverSplit_breakOnlyAfterEtaOrAtDot() {
        val f = ModeEta.forms("12:02 PM", "2 h 4 min", "3.1 mi")
        f.forEach { s -> assertFalse(s, s.contains("12:02 PM")); assertFalse(s, s.contains("2 h")); assertFalse(s, s.contains("4 min")); assertFalse(s, s.contains("3.1 mi"))
            // the only plain spaces are after "ETA" or around "·"
            val plain = s.indices.filter { s[it] == ' ' }; plain.forEach { i -> assertTrue("$s @$i", s.startsWith("ETA") && i == 3 || s.getOrNull(i - 1) == '·' || s.getOrNull(i + 1) == '·') } }
        assertEquals("12:02${nb}PM$nb·\n2${nb}h${nb}4${nb}min", ModeEta.wrap("12:02 PM", "2 h 4 min"))
        assertEquals(2, ModeEta.wrap("12:02 PM", "9 min").lines().size) }

    @Test fun pick_firstOneLineThatFits_elseTwoLines() { val f = ModeEta.forms("12:02 PM", "9 min", "3.1 mi")
        assertEquals(f[0], ModeEta.pick(f, 999f) { it.length.toFloat() })
        assertEquals(f[1], ModeEta.pick(f, f[1].length.toFloat()) { it.length.toFloat() })
        assertEquals(f[2], ModeEta.pick(f, f[2].length.toFloat()) { it.length.toFloat() })
        assertEquals(f.last(), ModeEta.pick(f, 3f) { it.length.toFloat() }) }

    @Test fun cd_arrivalDurationMode() {
        assertEquals("Arrival 12:02 PM, 2 min, by car", ModeEta.cd(car, null, noon))
        assertEquals("Arrival 12:02 PM, 9 min, on foot", ModeEta.cd("12:02 PM", "9 min", TravelMode.FOOT)) }

    @Test fun iconSizes() { assertEquals(18f, ModeEta.iconDp(16f, 1f), 0.01f); assertEquals(20.25f, ModeEta.iconDp(18f, 1f), 0.01f); assertEquals(27f, ModeEta.iconDp(16f, 1.5f), 0.01f)
        assertEquals(24f, ModeEta.cardIconDp(1f), 0.01f); assertEquals(24f, ModeEta.cardIconDp(0.85f), 0.01f); assertEquals(24f * Math.sqrt(2.0).toFloat(), ModeEta.cardIconDp(2f), 0.01f) }

    // ── F35: the icon is the mode the shown route was costed for; never the new icon with the old ETA ──
    @Test fun f35_newIconNeverPairedWithOldEta() {
        val v = ModeEta.of(car, TravelMode.FOOT)   // picked Foot mid-nav; the car route is still the one shown
        assertEquals(TravelMode.ENGINE, v.mode); assertTrue(v.rerouting)
        assertTrue(ModeEta.cd(car, null, noon).endsWith("by car"))   // the ETA shown and its icon/cd both belong to the car route
        val foot = car.copy(min = 20.0, mode = TravelMode.FOOT)   // new route arrives
        assertEquals(ModeEta.V(TravelMode.FOOT, false), ModeEta.of(foot, TravelMode.FOOT)); assertTrue(ModeEta.cd(foot, null, noon).endsWith("20 min, on foot"))
        assertFalse(ModeEta.of(null, TravelMode.FOOT).rerouting); assertFalse(ModeEta.of(car.copy(mode = null), TravelMode.FOOT).rerouting)
        assertEquals("Rerouting…", ModeEta.REROUTING) }

    @Test fun f35_modeSetAtCosting() {
        assertNull(RoadRoute(pts, 1.0, 1.0, emptyList(), "x", emptyList()).mode)   // default for legacy constructors
        assertEquals(TravelMode.BIKE, StraightLineFallback.route(RouteReq(pts, TravelMode.BIKE)).mode)
        assertTrue(src("Routing.kt").contains("highway = flag(\"has_highway\"), mode = mode)"))
        assertTrue(src("Hazmat.kt").contains("confidence = Confidence.MOTOR, mode = TravelMode.SEMI)"))
        val m = src("MainActivity.kt")
        assertTrue(m.contains("navGood = r?.copy(mode = req.mode)")); assertTrue(m.contains(".take(AltRoutes.MAX_ALTS).map { it.copy(mode = req.mode) }"))
        assertTrue(src("NavGuide.kt").contains("else if (ModeEta.rerouting(r)) ModeEta.REROUTING else NavText.ROUTING")) }

    @Test fun t2_surfacesDrawVectorNotEmoji() {
        assertTrue(src("Declutter95.kt").contains("r.mode?.let { ModeIcon(it, ic, tint = TC.chipFg)"))
        assertTrue(src("NavChrome.kt").contains("EtaRow96(r, p, nowMs, 16f, TC.chipFg, avail)"))
        assertTrue(src("BannerUi132.kt").contains("ModeIcon(it, ModeEta.cardIconDp("))   // vc132: banner body moved
        val m = src("MainActivity.kt"); assertTrue(m.contains("RouteOptions(altMain, alts, altLoad, onPickAlt, onAltRetry, r?.mode)")); assertTrue(m.contains("ModeIcon(mode, 24f, tint = ink)"))
        assertTrue(src("AltRoutes.kt").contains("ModeIcon(mode, AltRoutes.ICON_DP, tint = fg)")); assertEquals(18f, AltRoutes.ICON_DP)
        assertTrue(AltRoutes.size(listOf("4 min slower"), 1f, 2.625f, 18f).first > AltRoutes.size(listOf("4 min slower"), 1f, 2.625f).first)
        val v = ToolsMenu.items(false, false, false, false, false, false, TripEta.pill(TravelMode.FOOT), TravelMode.FOOT).first { it.id == "vehicle" }
        assertEquals("Vehicle: Foot ▾", v.label); assertEquals(TravelMode.FOOT, v.icon)
        TravelMode.entries.forEach { t -> assertFalse(TripEta.pill(t).any { Character.isSurrogate(it) }) } }
}
