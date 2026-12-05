package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.62: Da Vinci v1.6 route_nav, off-route hold, sim speed, YOU label corner anchors. */
class V0662Test {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok.associateBy { it.file }

    @Test fun routeNavFromV16() { val t = themes()
        mapOf("light.json" to ("#0D1B6B" to "#FFFFFF"), "dark.json" to ("#FFF6C4" to "#0E1116"), "da-vinci.json" to ("#0D1B6B" to "#FFFFFF"),   // vc117 (dbb16467 R1); Dark core held
            "field-map.json" to ("#005A8C" to "#FFFFFF"), "night-ops.json" to ("#6FA0FF" to "#0A0703")).forEach { (f, cc) ->   // night-ops: v1-c (bdd237b9)
            val n = t.getValue(f).nav; assertEquals(f, cc.first, n.color.uppercase()); assertEquals(f, cc.second, n.casing.uppercase()); assertFalse(n.default)
            assertEquals("#FFF6C4", n.satColor?.uppercase()) } }
    @Test fun defaultByLuminance() { val t = themes()
        listOf("ada-theme.json").forEach { f -> val th = t.getValue(f); val n = th.nav; assertFalse(f, n.default); assertEquals(f, "#FFF6C4", n.color); assertEquals(f, "#FFF6C4", ThemeCheck.defaultRouteNav(th).color) }   // 0.6.97: Ada declares the ladder value
        assertEquals("#FFC0B0", ThemeCheck.defaultRouteNav(t.getValue("helios.json")).color) }   // 0.6.64: Helios ships route_nav; ladder still gives #FFC0B0
    @Test fun navWidthsAndOrder() {
        assertEquals(4f, RouteWidth.dpAt(RouteClass.NAV, 10f), 1e-3f); assertEquals(5f, RouteWidth.dpAt(RouteClass.NAV, 13f), 1e-3f)   // vc117 (dbb16467 R2)
        assertEquals(6f, RouteWidth.dpAt(RouteClass.NAV, 16f), 1e-3f); assertEquals(7f, RouteWidth.dpAt(RouteClass.NAV, 20f), 1e-3f)
        assertEquals(4f, RouteWidth.NAV_CASING_EXTRA, 0f)
        val o = RouteLayers.SOURCES.map { it.first }; assertTrue(o.indexOf("nav") > o.indexOf("family") && o.indexOf("nav") < o.indexOf("routes")) }
    @Test fun offRouteHold() { assertTrue(Nav.OFF_HOLD_MS in 3000L..5000L); val m = src("MainActivity.kt")
        assertTrue(m.contains("off125.onFix(") && OffRoute125.HOLD_MS == Nav.OFF_HOLD_MS && m.contains("val navKey = if (navFromHome || navFrom != null || (navGood == null && !navBusy))")) }
    @Test fun youCornerAnchors() { assertTrue(MapLabelKit.YOU_ANCHORS.toList().containsAll(listOf("top-left", "bottom-left", "top-right", "bottom-right")))
        val o = MapLabelKit.youAnchorOffsets(); val tl = o[o.indexOf("top-left") + 1] as Array<*>   // corners clear the 30dp zone on both axes
        assertTrue((tl[0] as Float) * MapLabelKit.YOU_LABEL_SP - 6 > MapLabelKit.YOU_KEEPOUT_DP && (tl[1] as Float) * MapLabelKit.YOU_LABEL_SP - 6 > MapLabelKit.YOU_KEEPOUT_DP) }
}
