package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.57: Da Vinci route-styles v2.1 (SPEC md5 e2541dcc) wired into the style hook; final card directions. */
class V0657Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val v = DaVinciRouteStylesV21
    private val reserved = setOf("#56B4E9", "#B39DFF", "#E69F00", "#D55E00")

    @Test fun providerIsV21() { assertSame(v, RouteStyles.provider); assertTrue(v.SPEC_MD5.startsWith("e2541dcc")) }
    @Test fun bugOutTiersShapeCoded() {
        val g = RouteStyles.of(RouteKind.PLAN, 0); val y = RouteStyles.of(RouteKind.PLAN, 1); val r = RouteStyles.of(RouteKind.PLAN, 2)
        assertEquals(Plans.GREEN, g.color); assertEquals(RouteStyle.Dash.SOLID, g.dash); assertEquals('G', g.tier)
        assertEquals(Plans.YELLOW, y.color); assertTrue(y.double); assertEquals(110, y.chevronDp); assertEquals('Y', y.tier)
        assertEquals(Plans.RED, r.color); assertEquals(listOf(8f, 4f), r.dash.dp); assertEquals("#F5F5F5", r.brightCasing); assertEquals(150, r.xTickDp); assertEquals('R', r.tier)
        listOf(g, y, r).forEach { assertEquals(RouteClass.BUGOUT, it.cls) }
        assertEquals(RouteClass.NAV, RouteStyles.of(RouteKind.NAV).cls); assertNull(RouteStyles.of(RouteKind.NAV).tier)   // nav is not a bug-out tier (0.6.61 colour: theme route_nav)
    }
    @Test fun familyThreeHuesCycleWithInitialBadge() {
        assertEquals(listOf("#CC79A7", "#4E79A7", "#E8E8E8"), (0..2).map { RouteStyles.of(RouteKind.FAMILY_HOME, it).color })
        assertEquals(RouteStyles.of(RouteKind.FAMILY_HOME, 0).color, RouteStyles.of(RouteKind.FAMILY_HOME, 3).color)
        RouteKind.entries.filter { it.name.startsWith("FAMILY") }.forEach { val s = RouteStyles.of(it, 1); assertEquals(RouteStyle.Dash.SOLID, s.dash); assertEquals(300, s.badgeDp); assertEquals(RouteClass.FAMILY, s.cls) }
        assertEquals(12f, RouteWidth.BADGE_MIN_ZOOM)
    }
    @Test fun errandsByDestinationType() {
        val exp = mapOf(RouteKind.CONTEXT_BANK to ("#A6B8C8" to listOf(6f, 4f)), RouteKind.CONTEXT_GROCERY to ("#9CCB86" to listOf(2f, 3f)),
            RouteKind.CONTEXT_FUEL to ("#C9B38A" to listOf(8f, 3f, 2f, 3f)), RouteKind.CONTEXT_MEDICAL to ("#D9A6C8" to listOf(4f, 4f)),
            RouteKind.CONTEXT_WORK to ("#B0A8D9" to listOf(10f, 4f)), RouteKind.CONTEXT_OTHER to ("#B8BEC6" to listOf(6f, 6f)))
        exp.forEach { (k, cd) -> val s = RouteStyles.of(k); assertEquals(cd.first, s.color); assertEquals(cd.second, s.dash.dp); assertEquals(200, s.chevronDp); assertEquals(RouteClass.CONTEXT, s.cls) }
        val s = RouteStyles.of(RouteKind.CONTEXT_BANK)
        assertEquals(0.75f, s.lineOpacity(MapSurface.VECTOR, 14f)); assertEquals(0.4f, s.lineOpacity(MapSurface.VECTOR, 11f)); assertEquals(0.6f, s.lineOpacity(MapSurface.SATELLITE, 10f))
        assertEquals(ContextRoutes.Role.FUEL, ContextRoutes.role("QuikTrip")); assertEquals(ContextRoutes.Role.MEDICAL, ContextRoutes.role("CVS Pharmacy"))
    }
    @Test fun widthsCasingAndOpacity() {
        assertEquals(2.5f, RouteWidth.dpAt(RouteClass.BUGOUT, 10f)); assertEquals(4.0f, RouteWidth.dpAt(RouteClass.BUGOUT, 14.5f), 1e-4f)
        assertEquals(5f, RouteWidth.dpAt(RouteClass.BUGOUT, 20f)); assertEquals(2.75f, RouteWidth.dpAt(RouteClass.FAMILY, 13f)); assertEquals(2.5f, RouteWidth.dpAt(RouteClass.CONTEXT, 19f))
        RouteClass.entries.forEach { c -> (8..20).forEach { z -> assertTrue(RouteWidth.dpAt(c, z.toFloat()) <= RouteWidth.maxDp(c)); assertTrue(RouteWidth.selectedDp(c, z.toFloat()) <= RouteWidth.maxDp(c)) } }   // vc117: NAV caps at 8 (Saxon R-2), the rest stay at 5
        (RouteClass.entries - RouteClass.NAV).forEach { c -> assertEquals(5f, RouteWidth.maxDp(c)) }
        (8..20).forEach { z -> assertTrue(RouteWidth.dpAt(RouteClass.FAMILY, z.toFloat()) < RouteWidth.dpAt(RouteClass.BUGOUT, z.toFloat())) }
        assertEquals(1.5f, RouteWidth.CASING_EXTRA); assertEquals("#0E1116", v.CASING)
        val g = RouteStyles.of(RouteKind.PLAN, 0)
        assertEquals(0.35f, g.casingOpacity(MapSurface.VECTOR)); assertEquals(0.7f, g.casingOpacity(MapSurface.SATELLITE))
        assertEquals(1f, g.lineOpacity(MapSurface.VECTOR)); assertEquals(1f, g.lineOpacity(MapSurface.SATELLITE))   // 0.6.64: bug-out solid (DV S3-3)
    }
    @Test fun noRouteUsesReservedColours() {
        RouteKind.entries.forEach { k -> (0..5).forEach { i -> assertFalse("$k/$i", RouteStyles.of(k, i).color.uppercase() in reserved) } }
    }
    @Test fun layerOrderSelectionAndHitBuffer() {
        assertEquals(listOf(RouteClass.CONTEXT, RouteClass.FAMILY, RouteClass.NAV, RouteClass.BUGOUT), RouteLayers.SOURCES.map { it.second }.distinct())
        assertEquals("plan", RouteLayers.SOURCES.last().first); assertTrue(RouteLayers.SOURCES.indexOfFirst { it.first == "nav" } in 2 until RouteLayers.SOURCES.indexOfFirst { it.first == "routes" } + 1)   // 0.6.62: nav above family, below bug-out
        assertTrue(RouteWidth.HIT_DP >= 48f); assertEquals(0.5f, RouteWidth.DIM)
        val a = LatLon(32.8, -97.2); val b = LatLon(32.81, -97.2)
        val fam = RouteStyles.of(RouteKind.FAMILY_HOME, 0); val bug = RouteStyles.of(RouteKind.PLAN, 0)
        val sel = RouteLayers.rid(fam, "0")
        val other = RouteLayers.features(listOf(a, b), fam, RouteLayers.rid(fam, "1"), "Dad", sel, "D").first()
        val bugF = RouteLayers.features(listOf(a, b), bug, RouteLayers.rid(bug, "0"), "G", sel).first()
        assertEquals(0.5, other.getNumberProperty("dimf").toDouble(), 1e-6)            // same class dims
        assertEquals(1.0, bugF.getNumberProperty("dimf").toDouble(), 1e-6)             // other class never dims / never covered
        assertEquals(1, RouteLayers.features(listOf(a, b), fam, sel, "Mom", sel, "M").first().getNumberProperty("sel").toInt())
        assertTrue(RouteLayers.features(listOf(a, b), bug, "x", "G", null).any { it.hasProperty("tier") })   // start badge
        val m = src("MapView.kt")
        assertTrue(m.contains("RouteLayers.HIT_LAYERS") && m.contains("hits.size >= 2 -> { chooser = hits") && m.contains("RouteChooser("))
        assertTrue(m.contains("RouteLayers.addClass(s, src, src, cls, below)"))
        assertEquals("Which route?", RouteChooserText.TITLE); assertTrue(RouteChooserText.ROW_MIN_DP >= 64)
        val l = src("RouteLayers.kt"); assertTrue(l.contains("lineSortKey(get(\"sel\"))") && l.contains("lineBlur(4f)"))
    }
    @Test fun finalCardHasFullDirectionsAndBatteryWarningUntouched() {
        val a = LatLon(32.8, -97.2); val b = LatLon(32.8, -97.19)
        val r = RoadRoute(listOf(a, b), 1.0, 2.0, (1..12).map { Step("Turn $it", 0.1, 0.2) }, "Valhalla", emptyList())
        val ls = FinalDirections.lines(r); assertEquals(13, ls.size); assertTrue(ls[11].startsWith("12. Turn 12")); assertTrue(ls.last().contains("by road"))
        assertTrue(FinalDirections.lines(r.copy(estimate = true)).isEmpty()); assertTrue(FinalDirections.title("Shannon's").contains("SHANNON'S"))
        assertEquals(FinalCardTrigger.Level.FINAL, FinalCardTrigger.level(2, null)); assertEquals(FinalCardTrigger.Level.EARLY, FinalCardTrigger.level(5, null))
        assertEquals(FinalCardTrigger.Level.NONE, FinalCardTrigger.level(50, null))
        val m = src("MainActivity.kt"); assertTrue(m.contains("FinalDirections.lines(navRoute)")); assertTrue(m.contains("Battery \${batteryPct ?: 5}% — get paper and pencil ready."))
    }
}
