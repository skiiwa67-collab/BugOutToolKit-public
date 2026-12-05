package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DayNight126Test {
    private fun h(s: String) = 0xFF000000 or s.removePrefix("#").toLong(16)
    private fun cr(a: String, b: String) = MyPins.contrast(h(a), h(b))
    private val dfw = LatLon(32.90, -97.04)
    private fun utc(s: String) = java.time.Instant.parse(s).toEpochMilli()

    /** B.2: DFW 2026-11-03 sunset ~17:3x CST (23:3x UTC): day before, night after. */
    @Test fun b2DfwSunset() { val (r, s) = DayNight126.sun(dfw.lat, dfw.lng, utc("2026-11-03T18:00:00Z"))!!
        assertTrue("sunset $s", s in 23 * 60.0 + 20..23 * 60.0 + 45); assertTrue("sunrise $r", r in 12 * 60.0 + 30..13 * 60.0 + 5)
        val f = { t: Long -> GpsFix(dfw, t) }
        assertTrue(DayNight126.isDay(utc("2026-11-03T23:00:00Z"), f(utc("2026-11-03T22:59:00Z")), true, 0))
        assertFalse(DayNight126.isDay(utc("2026-11-04T00:00:00Z"), f(utc("2026-11-03T23:59:00Z")), false, 720)) }
    /** B.3: no fix -> system dark mode; neither -> 07:00-19:00. Stale fix (>6 h) counts as none. */
    @Test fun b3Fallbacks() { assertFalse(DayNight126.isDay(0, null, true, 720)); assertTrue(DayNight126.isDay(0, null, false, 0))
        assertTrue(DayNight126.isDay(0, null, null, 7 * 60)); assertFalse(DayNight126.isDay(0, null, null, 19 * 60))
        val now = utc("2026-11-04T04:00:00Z"); assertTrue(DayNight126.isDay(now, GpsFix(dfw, now - 7 * 3_600_000L), false, 0)) }
    @Test fun antiFlapTenMinutes() { val dn = DayNight126; assertEquals(true, dn.next(null, true, 0, true))
        assertEquals(false, dn.next(true, false, 20 * 60_000L, true)); assertEquals(false, dn.next(false, true, 25 * 60_000L, true))
        assertEquals(true, dn.next(false, true, 31 * 60_000L, true)); assertEquals(false, dn.next(true, false, 32 * 60_000L, false)) /* manual: at once */ }
    /** B.6 over every day/night block. */
    @Test fun b6Computed() { for ((f, b) in DayNight126.DAY) { val bg = b.getValue("bg")
            assertTrue(f, cr(b.getValue("street_casing"), bg) >= 3.0); assertTrue(f, cr(b.getValue("map_label"), bg) >= 4.5)
            assertTrue(f, cr(b.getValue("route_core"), bg) >= 3.0); assertTrue(f, cr(b.getValue("building"), bg) in 1.3..1.6)
            assertTrue(f, cr(b.getValue("building_line"), bg) >= 2.5) }
        for ((f, b) in DayNight126.NIGHT) { if (f == "night-ops.json") continue; val bg = b.getValue("bg")
            assertTrue(f, cr(b.getValue("building"), bg) >= 1.25); assertTrue(f, cr(b.getValue("road2"), bg) >= 2.95) }
        assertNull(DayNight126.DAY["night-ops.json"]) }
    /** v1-a: day core navy everywhere #0072B2 was; B.9 reserved hexes never a building/road/label token. */
    @Test fun v1aNavyAndB9() { assertTrue(DayNight126.DAY.values.all { it["route_core"] != "#0072B2" })
        val bad = setOf("#D55E00", "#E69F00", "#CC79A7", "#D9B98C")
        (DayNight126.DAY.values + DayNight126.NIGHT.values).forEach { b -> b.filterKeys { it != "route_core" }.values.forEach { assertFalse(it, it.uppercase() in bad) } } }
    @Test fun mergeNullModeIsIdentity() { val t = AppTheme("dark.json", "d", "Dark", "x", mapOf("bg" to "#252525", "bg2" to "#2C2C2C"), "#FFFFFF", null, "#FFF", "#000", null,
            routeNav = AppTheme.RouteNav("#FFF6C4", "#0E1116"))
        assertSame(t, DayNight126.merge(t, null)); val d = DayNight126.merge(t, true)
        assertEquals("#E4E4E2", d.col("bg")); assertEquals("#0D1B6B", d.nav.color); assertEquals("#252525", d.label); assertEquals("#5A55E0", d.roads["motorway"])
        assertEquals("#C0C0BF", d.c["building"]) }
    /** §4: buildings split from parks, outline from z16 directly after buildings, below roads/labels; painter uses the tokens. */
    @Test fun buildingsLayers() { for (n in listOf("dfw-style.json", "dfw-style-dark.json")) {
            val s = org.json.JSONObject(File("src/main/assets/$n").readText()).getJSONArray("layers"); val ids = (0 until s.length()).map { s.getJSONObject(it).getString("id") }
            val b = ids.indexOf("buildings"); assertEquals(b + 1, ids.indexOf("buildings_outline")); assertEquals(16, s.getJSONObject(b + 1).getInt("minzoom"))
            assertTrue(ids.drop(b + 2).none { it.startsWith("roads_tunnels") }) }
        val src = File("src/main/java/com/skiiwa/bugout/ThemeMap.kt").readText()
        assertTrue(src.contains("p.put(\"fill-color\", t.c[\"building\"] ?: t.col(\"bg2\"))")); assertFalse(src.contains("|| id == \"buildings\""))
        assertTrue(File("src/main/java/com/skiiwa/bugout/MapView.kt").readText().contains("DayNight126.key(Themes.current)")) }
}
