package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** vc117: Da Vinci active-route spec (dbb16467) + Saxon gate (515348c5). */
class V117ActiveRouteTest {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok.associateBy { it.file }
    private val five = listOf("da-vinci.json", "light.json", "field-map.json", "dark.json", "night-ops.json")

    /** R1 values verbatim + v1-b Night Ops (Dark core held: spec #56B4E9 is the Dark YOU cyan, see routeCoreNotYou). */
    @Test fun r1Colours() { val t = themes()
        mapOf("da-vinci.json" to Triple("#0D1B6B", "#FFFFFF", "#0E1116"), "light.json" to Triple("#0D1B6B", "#FFFFFF", "#0E1116"),
            "field-map.json" to Triple("#005A8C", "#FFFFFF", "#0E1116"), "dark.json" to Triple("#FFF6C4", "#0E1116", "#E6E1E5"),
            "night-ops.json" to Triple("#6FA0FF", "#0A0703", "#D9B98C")).forEach { (f, c) -> val n = t.getValue(f).nav   // night-ops: v1-c erratum (bdd237b9)
            assertEquals(f, c.first, n.color); assertEquals(f, c.second, n.casing); assertEquals(f, c.third, n.rim); assertFalse(f, n.default) }
        listOf("saxon-theme.json", "ada-theme.json", "helios.json").forEach { f -> assertNull(f, t.getValue(f).nav.rim) } }   // unchanged themes: no rim layer

    /** AT R.1: core vs ring >= 3; ring vs highway + interstate >= 3; street edge (ring or rim) >= 3; rim vs bg >= 3; core far from G/Y/R + interstate. */
    @Test fun r1Contrast() { val t = themes()
        five.forEach { f -> val th = t.getValue(f); val n = th.nav; val rim = n.rim!!
            assertTrue(f, ThemeCheck.cr(n.color, n.casing) >= 3.0)
            listOf("trunk", "motorway").forEach { k -> assertTrue("$f $k", ThemeCheck.cr(n.casing, th.roads.getValue(k)) >= 3.0) }
            assertTrue(f, maxOf(ThemeCheck.cr(n.casing, th.col("road")), ThemeCheck.cr(rim, th.col("road"))) >= 3.0)
            assertTrue(f, ThemeCheck.cr(rim, th.col("bg")) >= 3.0)
            (listOf(Plans.GREEN, Plans.YELLOW, Plans.RED) + th.roads.getValue("motorway")).forEach { s -> assertTrue("$f $s", ThemeCheck.de2000(n.color, s) >= 15.0) } } }

    /** The route core never matches that theme's own YOU dot fill, and (v1-c AT R.2) de2000(core, YOU) >= 15 in the five route themes; #56B4E9 is never a core. */
    @Test fun routeCoreNotYou() { val t5 = themes(); t5.values.forEach { t -> val you = (t.youDot?.fill ?: YOU_CYAN).uppercase(); assertNotEquals(t.file, you, t.nav.color.uppercase())
        assertNotEquals(t.file, "#56B4E9", t.nav.color.uppercase()) }
        five.forEach { f -> val t = t5.getValue(f); val you = t.youDot?.fill ?: YOU_CYAN; assertTrue("$f ${t.nav.color} vs YOU $you", ThemeCheck.de2000(t.nav.color, you) >= 15.0) }
        assertEquals("#366984", t5.getValue("night-ops.json").youDot?.fill) }

    /** R2 + Saxon R-2: width = min(core + selected + tilt, 8); z18 + selected + 3D = 8 exactly. */
    @Test fun r2Widths() {
        assertEquals(8f, RouteWidth.navDp(18f, selected = true, tilt = true), 0f)
        assertEquals(8f, RouteWidth.navDp(20f, selected = true, tilt = true), 0f)
        assertEquals(7f, RouteWidth.navDp(18f, selected = false, tilt = false), 0f); assertEquals(8f, RouteWidth.navDp(18f, true, false), 0f)
        assertEquals(4f, RouteWidth.navDp(10f, false, false), 0f); assertEquals(6f, RouteWidth.navDp(10f, true, true), 0f)
        (8..20).forEach { z -> listOf(true, false).forEach { s -> listOf(true, false).forEach { tl -> assertTrue(RouteWidth.navDp(z.toFloat(), s, tl) <= 8f) } } }
        assertEquals(8f, RouteWidth.NAV_MAX_DP); assertEquals(8f, RouteWidth.selectedDp(RouteClass.NAV, 18f)); assertEquals(5f, RouteWidth.MAX_DP)
        assertEquals(4f, RouteWidth.NAV_CASING_EXTRA); assertEquals(6f, RouteWidth.NAV_RIM_EXTRA)   // ring +2/side, rim +1/side beyond the ring
        val l = src("RouteLayers.kt"); assertTrue(l.contains("min(literal(RouteWidth.maxDp(cls)), sum(literal(w), product(get(\"sel\"), literal(RouteWidth.SELECTED_EXTRA)), literal(tilt)))")) }

    /** R3 + Saxon R-3: rim < casing < core < chevrons inside the class; all below map labels; YOU added after (on top); 3D drops glow. */
    @Test fun r3OrderAndTilt() { val l = src("RouteLayers.kt"); val a = l.substring(l.indexOf("fun addClass("))
        val order = listOf("\"\$prefix-hit\"", "\"\$prefix-glow\"", "\"\$prefix-rim\"", "\"\$prefix-casing\"", "\"\$prefix-\${d.name.lowercase()}\"", "\"\$prefix-chev\$sp\"").map { a.indexOf(it) }
        assertTrue(order.toString(), order.all { it >= 0 } && order == order.sorted())
        assertTrue(a.contains("withFilter(all(isLine, has(\"rim\")))") && a.contains("\"rk-chev-nav\""))
        assertTrue(l.contains("lineCap(\"round\"), lineJoin(\"round\"), sort).withFilter(all(isLine, has(\"rim\")))"))
        assertEquals(listOf("rim", "casing", "solid"), RouteLayers.NAV_WIDTH_LAYERS.map { it.first })
        assertTrue(l.contains("s.getLayer(\"\$prefix-glow\")?.setProperties(visibility(if (on) Property.NONE else Property.VISIBLE))"))
        assertFalse(RouteWidth.tilted(null)); assertFalse(RouteWidth.tilted(20.0)); assertTrue(RouteWidth.tilted(20.1)); assertTrue(RouteWidth.tilted(Nav3d.pitch(16.0)))
        val m = src("MapView.kt"); assertTrue(m.contains("LaunchedEffect(style, routeTilt) { style?.let { RouteLayers.tilt(it, routeTilt) } }"))
        val add = m.indexOf("RouteLayers.addClass(s, src, src, cls, below)"); assertTrue(add in 0 until m.indexOf("\"me-dot\""))   // YOU layers added after the route classes
        assertTrue(m.contains("s.layers.firstOrNull { it is SymbolLayer }?.id")) }   // routes sit below the first label layer

    /** Saxon R-1: per-theme route_nav wins at runtime; functional-locked route_nav_default is only the ladder for themes without one; the locked file is not edited. */
    @Test fun r1Precedence() { val t = themes(); val dv = t.getValue("da-vinci.json")
        assertEquals("#0D1B6B", dv.nav.color); assertNotEquals(dv.nav.color, ThemeCheck.defaultRouteNav(dv).color)
        assertTrue(src("AppTheme.kt").contains("val nav: RouteNav by lazy { routeNav ?: ThemeCheck.defaultRouteNav(this) }"))
        val main = File("src/main/java").walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }; assertFalse(main.contains("route_width_dp"))   // locked nav3d width text is docs only
        val md5 = MessageDigest.getInstance("MD5").digest(File(dir, "functional-locked.json").readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(Nav3d.LOCKED_MD5, md5) }

    @Test fun featureCarriesRim() { val st = RouteStyles.of(RouteKind.NAV, 0)
        val f = RouteLayers.features(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.001)), st.copy(rim = "#0E1116"), "NAV:x:0", "", null).first()
        assertEquals("#0E1116", f.getStringProperty("rim"))
        assertFalse(RouteLayers.features(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.001)), st.copy(rim = null), "NAV:x:0", "", null).first().hasProperty("rim")) }
}
