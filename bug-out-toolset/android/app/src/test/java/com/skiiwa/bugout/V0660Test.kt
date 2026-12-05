package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.60: Saxon 0.6.58 review, Helios theme, Da Vinci v1.4 tokens, Ada's code list. */
class V0660Test {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() })

    @Test fun navRouteIsBlueNotBugoutGreen() {
        val n = RouteStyles.of(RouteKind.NAV); assertNotEquals("#1E88E5", n.color); assertNotEquals(Plans.GREEN, n.color); assertNull(n.tier)   // 0.6.61: route_nav, never blue
        assertEquals(Plans.GREEN, RouteStyles.of(RouteKind.SUGGEST).color)
    }
    @Test fun hazardLabelsWinCollisions() { val m = src("MapView.kt")
        assertFalse(m.contains("SymbolLayer(\"me-label\"")); assertFalse(m.contains("\"you-box\""))   // 0.6.97 F59: no YOU badge (flipped)
        assertTrue(m.indexOf("addLayerBelow(plate(\"hazard-label\"") > 0 && m.contains("\"me-halo\")"))
        val plate = m.substring(m.indexOf("fun plate(id: String, src: String)"), m.indexOf("fun mark(id: String, src: String)"))
        assertTrue(plate.contains("textAllowOverlap(true), textIgnorePlacement(true), iconAllowOverlap(true), iconIgnorePlacement(true)"))
    }
    @Test fun fitPaddingClearsControls() { val p = MapPad.fitPx(2f, 160f, 290f)
        assertEquals(listOf(128, 320, 300, 676), p.toList()); assertTrue(MapPad.CONTROLS_RIGHT_DP >= 150f) }
    @Test fun shotModeKeepsVerb() { org.junit.Assume.assumeTrue("debug-only screenshot override", BuildConfig.DEBUG); ShotOverride.on = true
        try { assertEquals("Turn right onto Elm St", ShotOverride.stepText(0.0, "Turn right onto Elm St"))   // 0.6.96 F47: unchanged
            assertEquals("Keep left at the fork toward I-30", ShotOverride.stepText(0.0, "Keep left at the fork toward I-30"))
            assertEquals("You have arrived", ShotOverride.stepText(0.0, "You have arrived"))
            assertEquals("Head north on Commerce Street", ShotOverride.stepText(0.0, "Head north on Commerce Street")) } finally { ShotOverride.on = false } }
    @Test fun speedLimitRawLogHasNoKey() {
        val raw = SpeedLimitApi.rawReverse("""{"addresses":[{"address":{"speedLimit":"35.00MPH","streetName":"Commerce Street"},"roadUse":["Arterial"]}]}""")
        assertEquals("reverse speedLimit=35.00MPH street=Commerce Street roadUse=[\"Arterial\"]", raw)
        val logs = ArrayList<String>(); val c = SpeedLimitCache({ u -> if ("reverseGeocode" in u) """{"addresses":[{"address":{"speedLimit":"35.00MPH"}}]}""" else null }, { 0L }, { logs += it })
        assertEquals(35, c.limit("SECRETKEY", listOf(LatLon(32.7479, -97.3266)))); assertTrue(logs.isNotEmpty() && logs.none { "SECRETKEY" in it || "http" in it })
    }
    @Test fun bannerBelowAppBarAndPaddedButtons() { assertEquals(52, NavSpec.BANNER_TOP_DP); assertTrue(NavSpec.BTN_PAD_DP >= 8)
        assertTrue(NavSpec.bannerLong("Turn right onto Martin Luther King Jr Freeway")); assertFalse(NavSpec.bannerLong("Turn right onto Elm St")) }
    @Test fun pinToastHasNoCoordsInShotMode() = assertTrue(src("MainActivity.kt").contains("if (ShotOverride.on) \"Pin set\" else"))
    @Test fun heliosThemeAndEclipseVariant() { val h = themes().ok.first { it.file == "helios.json" }
        assertEquals("Helios's theme", h.name); assertEquals("Helios", h.creator); assertEquals("Helios Eclipse (low-power)", h.lowName)
        assertEquals("#000000", h.lowPower().col("bg")); assertEquals("#F5F5F5", h.lowPower().casing)
        assertEquals("3026861e7fd9e60bbfd701c5a92c04c8", md5(File(dir, "helios.json"))) }   // 0.6.97: Helios json-v3b-2 (charger core #728D9D)
    @Test fun v14TokensVerbatimAndPass() {
        mapOf("light.json" to "28adccc0", "dark.json" to "2dd6cceb", "da-vinci.json" to "09ce5f70", "field-map.json" to "822026ff", "night-ops.json" to "9de447d3", "functional-locked.json" to "eb357b7f", "saxon-theme.json" to "3cd7cdbc")   // vc131 item 9: route_nav #0D1B6B (was 4805177f/eca594b4); vc117: route_nav (Da Vinci dbb16467); was f503612b/6e6e38e9/548d54e1/e59f74da/274760f1; vc118 v1-c night-ops core (was 6a507d43)
            .forEach { (f, m) -> assertTrue(f, md5(File(dir, f)).startsWith(m)) }
        val l = themes(); assertTrue(l.rejected.toString(), l.rejected.isEmpty())
        val byF = l.ok.associateBy { it.file }
        byF.values.forEach { assertEquals(it.file, 4, it.chips!!.size) }   // 0.6.61 strict: every theme ships its own chips
        assertEquals("#0A0703", byF.getValue("night-ops.json").casing)
        assertEquals("3cd7cdbc", md5(File(dir, "saxon-theme.json")).take(8))   // 0.6.97: Saxon json-v3b-1 verbatim
    }
    @Test fun endButtonInkOnLightSheets() { val l = themes().ok.associateBy { it.file }
        listOf("field-map.json", "da-vinci.json", "light.json").forEach { f -> val t = l.getValue(f); assertTrue(f, ThemeCheck.cr(t.col("ink"), t.col("panel")) >= 4.5) }
        val n = src("NavGuide.kt"); assertTrue(n.contains("BorderStroke(2.dp, Ink)") && n.contains("Text(if (armed) EndTap.ARMED else \"End\", color = if (armed) Color.White else Ink,")) }
    @Test fun overLimitTriangleAndBorder() { assertEquals(3, NavSpec.OVER_BORDER_DP); assertTrue(src("SpeedDial.kt").contains("HaloText(\"▲\", amber")) }   // 0.6.66: the dial tab carries ▲ (old card gone)
    @Test fun bottomNavFullWords() {
        assertEquals("Scenario", Declutter.tabLabel(Screen.SCENARIO)); assertEquals("Settings", Declutter.tabLabel(Screen.SETTINGS)); assertEquals(16, Declutter.TAB_SP)
        Screen.entries.forEach { assertFalse(it.name, Declutter.tabLabel(it).endsWith(".")); assertNotEquals("Plans", Declutter.tabLabel(Screen.SCENARIO)) } }
    @Test fun noRouteKeepLastAndNoRedPin() { val n = src("NoRoute.kt"); assertFalse(n.contains("📍"))
        assertTrue(src("MainActivity.kt").contains("navLast != null || navGood != null")) }
    @Test fun nightOpsShieldsDimmed() { val l = themes().ok.associateBy { it.file }
        assertNull(ThemeMap.shieldOpacity(l.getValue("night-ops.json"))); assertEquals("themed", l.getValue("night-ops.json").shield.style); assertNull(ThemeMap.shieldOpacity(l.getValue("light.json"))) }   // 0.6.63: route_shield replaces dimming
    private fun md5(f: File) = java.security.MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
}
