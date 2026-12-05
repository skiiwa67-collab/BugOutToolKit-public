package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.61: v1.5 tokens, route_nav, hazards/keep-outs, YOU label, 5 tabs + More, no-route sheet, picker, sim hook. */
class V0661Test {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() })

    @Test fun pickerSubtitle() { val l = themes().ok
        assertEquals("Built-in", l.first { it.file == "dark.json" }.pickerSub)
        assertEquals("by Saxon", l.first { it.file == "saxon-theme.json" }.pickerSub)
        assertEquals("by Da Vinci", l.first { it.file == "da-vinci.json" }.pickerSub) }
    @Test fun keepOutSpec() { assertEquals(22, MapLabelKit.YOU_KEEPOUT_DP.toInt()); assertEquals(8, MapLabelKit.CHIP_PAD_DP.toInt())
        assertEquals(16, MapLabelKit.EDGE_INSET_DP.toInt()); assertEquals(48, MapLabelKit.HAZARD_TAP_DP.toInt()); assertEquals("⚠ 3", MapLabelKit.hazardBadge(3)) }
    @Test fun hazardsUseLockedAmberNotRed() { val m = src("MapView.kt"); assertFalse(m.contains("#B71C1C"))
        assertTrue(m.contains("Themes.hazardLabel") && m.contains("hazard-cluster") && m.contains("withCluster(true)")) }
    @Test fun youLabelTruncates() { assertFalse(java.io.File(listOf("src/main/java/com/skiiwa/bugout/MapLabelKit.kt", "app/src/main/java/com/skiiwa/bugout/MapLabelKit.kt").first { java.io.File(it).exists() }).readText().contains("fun youText(")) }   // 0.6.97 F59: no YOU label to truncate
    @Test fun bottomNavFixed() { val m = src("MainActivity.kt"); val nav = m.substring(m.indexOf("val primaryTabs"), m.indexOf("val primaryTabs") + 4500)   // 0.6.77: measured bar lines added
        assertFalse(nav.contains("horizontalScroll")); assertTrue(nav.contains("Contacts126.LABEL"))   // vc126b Step 0: More → Contacts
        assertEquals("Scenario", Declutter.tabLabel(Screen.SCENARIO)) }
    @Test fun noRoutePickPinned() { val n = src("NoRoute.kt")
        assertTrue(n.indexOf("noroute:pick") > n.indexOf("noroute:scroll")); assertTrue(n.indexOf("Row64(\"⌖\"") > n.lastIndexOf("noroute:near")) }
    @Test fun routeNavProvisional() { themes().ok.forEach { t -> val c = t.nav.color.uppercase(); assertFalse(t.name, c in setOf("#1E88E5", "#56B4E9", Plans.GREEN.uppercase())) } }   // vc118 v1-c (bdd237b9): #56B4E9 withdrawn again (YOU colour)
    @Test fun releaseSimIsNoop() { val r = File("src/release/java/com/skiiwa/bugout/ShotOverride.kt").readText()
        assertTrue(r.contains("val simMps: Double? = null") && r.contains("fun simAt(r: RoadRoute, t: Int): LatLon? = null")) }
}
