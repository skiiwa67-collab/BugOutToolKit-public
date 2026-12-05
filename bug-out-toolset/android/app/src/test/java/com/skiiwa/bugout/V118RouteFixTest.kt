package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc118 route fix: "route path turned black for all themes" (MY PIN idle line casing over the NAV core) + rose recenter. */
class V118RouteFixTest {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok
    private val path = listOf(LatLon(10.0, 20.0), LatLon(10.001, 20.0))
    @After fun reset() { Themes.current = null }

    private fun rgb(h: String) = h.drop(1).takeLast(6).toLong(16)

    /** Every real theme JSON: the NAV core the map draws is parseable, opaque, not black, and far from that theme's outline casing. */
    @Test fun coreNeverBlackEveryTheme() { val all = themes(); assertTrue(all.size >= 8)
        all.forEach { t -> Themes.current = t; val st = RouteStyles.of(RouteKind.NAV)
            assertTrue("${t.file} ${st.color}", NavCore118.ok(st.color)); assertNotEquals(t.file, 0L, rgb(st.color))
            assertEquals("${t.file}: core comes from the theme", t.nav.color, st.color)
            assertTrue("${t.file} core vs outline ${t.casing}", ThemeCheck.de2000(st.color, t.casing) >= 15.0)
            val f = RouteLayers.features(path, st, RouteLayers.rid(st, "0"), "Route to destination", null).first { it.geometry() is org.maplibre.geojson.LineString }
            assertEquals(t.file, st.color, f.getStringProperty("color")); assertEquals("SOLID", f.getStringProperty("dash")) } }

    @Test fun nonBlackFallback() { Themes.current = null
        assertEquals(DaVinciRouteStylesV21.NAV_FALLBACK, RouteStyles.of(RouteKind.NAV).color)
        listOf(null, "", "0072B2", "#000000", "#FF000000", "#00FFFFFF", "garbage", "#12345").forEach { assertEquals("$it", DaVinciRouteStylesV21.NAV_FALLBACK, NavCore118.color(it)) }
        assertEquals("#6FA0FF", NavCore118.color("#6FA0FF")); assertTrue(NavCore118.ok(DaVinciRouteStylesV21.NAV_FALLBACK)) }

    /** Root cause: the unkinded MY PIN idle line is Dash.OTHER, which BUGOUT (plan source) has no core for. */
    @Test fun pinIdleLineNeverOverNav() { val pin = Ov(path, MyPinIdleRoute.COLOR, dashed = true, label = "to MY PIN")
        assertEquals(RouteStyle.Dash.OTHER, pin.style().dash)
        assertTrue(PlanLine118.shown(listOf(pin), navOn = true).isEmpty())
        assertEquals(listOf(pin), PlanLine118.shown(listOf(pin), navOn = false))
        val plan = Ov(path, Plans.GREEN, kind = RouteKind.PLAN, variant = 0)
        assertEquals(listOf(plan), PlanLine118.shown(listOf(plan, pin), navOn = true))
        listOf(pin, plan, Ov(path, Plans.RED, dashed = true, kind = RouteKind.PLAN, variant = 2)).forEach { o -> val st = PlanLine118.style(o)
            assertEquals(RouteClass.BUGOUT, st.cls); assertTrue("${o.label} ${st.dash}", st.dash in RouteLayers.dashesFor(RouteClass.BUGOUT)) }
        assertEquals(plan.style(), PlanLine118.style(plan)) }

    @Test fun casingOnlyUnderACore() {
        assertTrue(src("RouteLayers.kt").contains("not(has(\"bright\")), coreDash(cls))"))
        RouteClass.entries.forEach { c -> val e = RouteLayers.coreDash(c).toString(); RouteLayers.dashesFor(c).forEach { d -> assertTrue("$c $d", e.contains(d.name)) } }
        assertFalse(RouteLayers.coreDash(RouteClass.BUGOUT).toString().contains("OTHER"))
        val mv = src("MapView.kt"); assertTrue(mv.contains("PlanLine118.shown(plan, (nav?.size ?: 0) > 1)")); assertTrue(mv.contains("PlanLine118.style(o)")) }

    @Test fun roseRecenterRestores3d() {
        assertTrue(RoseRecenter118.restores3d(navActive = true, view3d = true))
        assertFalse(RoseRecenter118.restores3d(navActive = true, view3d = false)); assertFalse(RoseRecenter118.restores3d(navActive = false, view3d = true))
        assertTrue(src("MainActivity.kt").contains("if (RoseRecenter118.restores3d(navActive, view3d)) { userZoom3d = null; tick3d++ }"))
        assertTrue(src("MainActivity.kt").contains("onRoseTap = roseRecenter, onRoseDouble = roseSwitch")) }
}
