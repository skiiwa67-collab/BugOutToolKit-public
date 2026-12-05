package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.96 PiP (Saxon e4 F27d-g, e5 F31-F33/F38/F39, e5b F43-F45, e5c F46). Mocks A live, B 3-word road, C lethal, D no fix, E map fail. */
class V0696PipTest {
    private val root = listOf(File("src"), File("app/src")).first { it.isDirectory }
    private fun main(n: String) = File(root, "main/java/com/skiiwa/bugout/$n").readText()
    /** Fake measurer: ~0.56 em per glyph (bold 5% wider), line height 1.25 em; font scale applied like TextMeasurer does. */
    private fun m(fs: Float) = PipPlan.M { t, sp, b -> (t.length * sp * fs * 0.56f * (if (b) 1.05f else 1f)) to (sp * fs * 1.25f) }
    private val d1 = Us.dist(0.6); private val togo = Us.dist(9.0)
    private val A = PipPlan.In(arrow = "↱", dist = d1, road = "Main Street", clock = "12:02 PM", dur = "9 min", toGo = togo, thenArrow = "↰", thenRoad = "Maple Avenue")
    private val B = A.copy(road = "North Central Expressway")
    private val C = A.copy(lethal = listOf(DrillHazards.PREFIX + "Tornado Warning"), drill = true, others = 1)
    private val D = PipPlan.In(waiting = true, arrow = "↱", road = "Main Street", drill = true)
    private val E = A
    private val sizes = listOf(256f to 144f, 176f to 99f); private val scales = listOf(1.0f, 1.5f)

    @Test fun headingNorthUpBelow2mphAndHolds3s() { val h = PipHeading()
        assertFalse(h.update(0, 30.0, true)); assertFalse(h.update(2_999, 30.0, true)); assertTrue(h.update(3_000, 30.0, true))
        assertTrue(h.update(4_000, 1.0, true)); assertTrue(h.update(6_999, 1.0, true)); assertFalse(h.update(7_000, 1.0, true))
        assertFalse(h.update(8_000, 30.0, false)); assertFalse(h.update(20_000, 30.0, false))   // no fix -> north-up
        h.update(21_000, 30.0, true); assertFalse(h.update(22_000, 1.5, true)); assertFalse(h.update(30_000, 1.9, true))   // a dip restarts the hold
        assertTrue(PipHeading().want(2.0, true)); assertFalse(PipHeading().want(1.99, true)); assertFalse(PipHeading().want(null, true)) }
    @Test fun camIsolatedSnapshot() {
        assertEquals(PipCam.Cam(1.0, 2.0, 15.0, 0.0, 0.0), PipCam.of(LatLon(1.0, 2.0), 90.0, false))
        assertEquals(PipCam.Cam(1.0, 2.0, 15.0, 270.0, 0.0), PipCam.of(LatLon(1.0, 2.0), -90.0, true))
        assertNull(PipCam.of(null, 10.0, true))
        val s = main("PipPlan96.kt").substringAfter("object PipCam").substringBefore("/** F27g")
        listOf("Places", "mapCam", "mapCenter", "CamOwn", "pending", "Browse3d", "view3d", "KeepOut", "View3dToggle", "SpeedDial").forEach { assertFalse("PipCam touches $it", s.contains(it)) } }
    @Test fun roadShortFormsWholeWords() {
        assertEquals("North Central Expy", PipRoad.short("North Central Expressway"))
        assertEquals("Main St", PipRoad.short("Main Street")); assertEquals("Oak Rd", PipRoad.short("Oak Road")); assertEquals("5th Ave", PipRoad.short("5th Avenue"))
        assertEquals("Streetsboro Rd", PipRoad.short("Streetsboro Road"))   // whole words only
        assertEquals(4, PipRoad.SHORT.size)
        val w: (String) -> Float = { it.length.toFloat() }
        assertEquals(listOf("North", "Central Expy"), PipRoad.wrap("North Central Expy", 12f, 2, w))
        assertNull(PipRoad.wrap("North Central Expy", 4f, 2, w))     // a word can't fit -> yields whole
        assertNull(PipRoad.wrap("a b c", 1f, 2, w))                    // over 2 lines -> yields whole
        assertFalse(main("Pip.kt").contains("TextOverflow")); assertFalse(main("PipPlan96.kt").contains("Ellipsis")) }
    @Test fun ladderMocksFitWithFloor() { for ((w, h) in sizes) for (fs in scales) for ((n, v) in listOf("A" to A, "B" to B, "C" to C, "D" to D, "E" to E)) {
        val o = PipPlan.plan(v, w, h, m(fs)); val tag = "$n ${w}x$h fs$fs yields=${o.yields} refill=${o.refill}"
        assertTrue(tag, o.fits); o.rows.forEach { r -> assertTrue(tag, r.sumOf { it.w.toDouble() } <= o.availW) }
        assertTrue(tag, o.hDp <= o.availH)
        if (!v.waiting) { assertTrue(tag, o.has(PipPlan.K.ARROW)); assertTrue(tag, o.has(PipPlan.K.DIST)) } else assertTrue(tag, o.has(PipPlan.K.WAIT))
        if (v.lethal.isNotEmpty()) assertTrue(tag, o.has(PipPlan.K.MARK)); if (v.drill) assertTrue(tag, o.has(PipPlan.K.DRILL))
        if (v.others > 0) assertTrue(tag, o.has(PipPlan.K.COUNT) || o.has(PipPlan.K.WARN))   // F32 icon stays
        o.item(PipPlan.K.ROAD)?.let { r -> assertTrue(tag, r.text.replace('\n', ' ') in listOf(v.road, PipRoad.short(v.road!!))) }   // never drops a word
        o.item(PipPlan.K.ETA)?.let { assertTrue(tag, it.text.contains(ModeEta.tok("9 min"))) }   // the clock never shows alone
        assertTrue(tag, o.scale in 1f..PipPlan.GROW_MAX) } }
    @Test fun roomyWindowRefillsBeforeGrowing() { val o = PipPlan.plan(A, 400f, 225f, m(1f))
        assertTrue(o.yields.isEmpty()); assertTrue(o.has(PipPlan.K.ETA)); assertTrue(o.has(PipPlan.K.THEN)); assertTrue(o.has(PipPlan.K.TOGO))
        assertTrue(o.refill.containsAll(listOf("then-turn", "distance to destination"))); assertTrue(o.scale >= 1f)
        val tight = PipPlan.plan(B, 176f, 99f, m(1.5f)); assertTrue(tight.yields.toString(), tight.yields.first() == "road short form") }
    @Test fun etaUnitF44F46() { val f = PipPlan.etaForms("12:02 PM", "9 min"); val nb = NavChrome.NBSP
        assertEquals("ETA 12:02${nb}PM · 9${nb}min", f[0]); assertEquals("12:02${nb}PM · 9${nb}min", f[1]); assertEquals("12:02${nb}PM${nb}·\n9${nb}min", f[2])
        f.forEach { s -> s.split(' ', '\n').forEach { tok -> assertFalse(s, tok == "PM" || tok == "min") } } }
    @Test fun cdAndBorderF43F45() {
        assertEquals("Drill sample: Tornado Warning, lethal", PipPlan.cd(C)); assertEquals("Flash Flood Warning, lethal", PipPlan.cd(A.copy(lethal = listOf("Flash Flood Warning"))))
        assertEquals(DrillHazards.PREFIX + "X, lethal", PipPlan.cd(A.copy(lethal = listOf(DrillHazards.PREFIX + "X"), drill = false)))   // drill flag decides, not the name
        assertNull(PipPlan.cd(A)); assertEquals(0xFFD55E00, PipPlan.border(C)); assertEquals(0xFFE69F00, PipPlan.border(A.copy(others = 2))); assertNull(PipPlan.border(A))
        assertEquals(28f, PipPlan.MARK_DP); assertEquals(4f, PipPlan.BORDER_DP); assertEquals(4f, PipPlan.INSET_DP); assertEquals(0xFF1E212A, PipPlan.PILL)
        listOf(PipPlan.GAP_DP, PipPlan.ROW_GAP_DP, PipPlan.PAD_DP).forEach { assertTrue(it <= 8f) }
        val s = main("PipPlan96.kt"); assertTrue(s.contains("Color.Black); drawPath(oct(13f * u), Color.White)"))
        assertFalse(s.substringAfter("@Composable fun PipStrip96").contains("v.lethal.first"))   // no name text in PiP
        assertTrue(main("Pip.kt").contains("if (PipFeed.inPip && !inPip) PipFeed.lethalId?.let { PipFeed.openAlert = it }"))
        assertTrue(main("Declutter95.kt").contains("state.collapsed.remove(id); PipFeed.openAlert = null; tick++")) }
    @Test fun mapPolicyF27g() {
        assertFalse(PipFlags.MAP_DEFAULT); assertEquals(15, PipMap.FPS); assertEquals(0.0, PipMap.PITCH, 0.0); assertEquals(3_000L, PipMap.STYLE_TIMEOUT_MS)
        assertEquals(PipMap.Why.OFF, PipMap.fallback(false, false, 0, false, true, 0))
        assertEquals(PipMap.Why.LOW_RAM, PipMap.fallback(true, true, 0, false, true, 0))
        assertEquals(PipMap.Why.TRIM, PipMap.fallback(true, false, 10, false, true, 0)); assertNull(PipMap.fallback(true, false, 5, false, true, 0))
        assertEquals(PipMap.Why.LOAD_FAIL, PipMap.fallback(true, false, 0, true, true, 0))   // mock E: the strip shows
        assertEquals(PipMap.Why.STYLE_TIMEOUT, PipMap.fallback(true, false, 0, false, false, 3_000)); assertNull(PipMap.fallback(true, false, 0, false, false, 2_999))
        val ma = main("MainActivity.kt"); assertTrue(ma.contains("PipMap.onTrim(level)")); assertTrue(ma.contains("isLowRamDevice")) }
    @Test fun noSpeedInPip() { val p = main("Pip.kt") + main("PipPlan96.kt")
        listOf("SpeedSign", "speedText", "limitMph", "Us.speed").forEach { assertFalse(it, p.contains(it)) }
        assertTrue(main("MainActivity.kt").contains("PipPublish(navActive, navRoute, navProg, navOff || navBusy, routeHazards, fix?.at, bridgeNext?.first?.text, drillMode)")) }
}
