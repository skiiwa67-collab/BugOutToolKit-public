package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc130: Da Vinci Layers theme toggle v1 (9a6a98b5, Saxon 63d65aea) + satellite credit above the bottom chrome. */
class Vc130Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val l = src("LayersSheet.kt"); private val t = src("LayersTheme130.kt")

    @Test fun cycleAutoDayNight() {
        assertEquals(DayNight126.Mode.DAY, LayersTheme130.next(DayNight126.Mode.AUTO)); assertEquals(DayNight126.Mode.NIGHT, LayersTheme130.next(DayNight126.Mode.DAY)); assertEquals(DayNight126.Mode.AUTO, LayersTheme130.next(DayNight126.Mode.NIGHT)) }
    @Test fun talkBack() { assertEquals("Day/Night: Auto, tap to cycle", LayersTheme130.cd(DayNight126.Mode.AUTO)); assertEquals("Switch to Day", LayersTheme130.action(DayNight126.Mode.AUTO))
        assertEquals("Switch to Auto", LayersTheme130.action(DayNight126.Mode.NIGHT)); assertEquals("Theme, Dusk, 2 of 5, selected", LayersTheme130.themeSays("Dusk", 1, 5, true))
        assertTrue(t.contains("role = Role.Button")); assertTrue(t.contains("contentDescription = LayersTheme130.cd(m)"));   /* vc131: mode is in the name ("Day/Night: <mode>, tap to cycle") */ assertTrue(t.contains("COLLECTION = \"Themes\"")) }
    @Test fun budget392Within420() { assertEquals(392, LayersTheme130.total()); assertTrue(LayersTheme130.total() <= LayersTheme130.SHEET_DP)
        assertEquals(420f, LayersTheme130.sheetMaxDp(914f, 1.0f)); assertEquals(914f * 0.6f, LayersTheme130.sheetMaxDp(914f, 1.5f), 0.01f) }
    @Test fun sizes() { assertEquals(48, LayersTheme130.BTN_DP); assertEquals(40, LayersTheme130.VIS_DP); assertEquals(56, LayersTheme130.SWATCH_DP); assertEquals(12, LayersTheme130.CAPTION_SP); assertEquals(150, LayersTheme130.FADE_MS) }
    @Test fun rowOrderThemeAboveMapType() { val b = l.indexOf("BrightnessRow("); val th = l.indexOf("DayNightToggle130(k)"); val st = l.indexOf("ThemeStrip130("); val mt = l.indexOf("\"Map type\"")
        assertTrue(b in 0 until th); assertTrue(th < st); assertTrue(st < mt); assertFalse(l.contains("DayNightSeg126(")) }
    @Test fun namesWrapNeverClip() { assertTrue(t.contains("maxLines = 2, softWrap = true, overflow = TextOverflow.Visible")); assertFalse(t.contains("Ellipsis")) }
    @Test fun instantNoConfirm() { assertTrue(t.contains(".clickable { picked = t; deb.post { onTheme(t) } }"));   /* vc131: ring instant, restyle debounced */ assertFalse(t.contains("AlertDialog")) }
    @Test fun noReservedColours() { listOf("D55E00", "E69F00", "0072B2", "56B4E9", "CC79A7", "8E3A6E", "0D1B6B").forEach { assertFalse(it, t.uppercase().contains(it)) }
        listOf("safe", "demo").forEach { assertFalse(Regex("\"[^\"]*\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) } }
    @Test fun brightnessOneLineAutoAtRight() { val b = src("Brightness118.kt"); assertTrue(b.indexOf("testTag(\"brightness:slider\")") < b.indexOf("testTag(\"brightness:auto\")"))
        assertTrue(b.contains("stateDescription = \"Automatic\"")); assertTrue(b.contains("alpha(if (on) 0.38f else 1f)")) }
    @Test fun satCreditAboveBottomChrome() { val s = src("Sat127.kt"); assertTrue(s.contains("bottom: androidx.compose.ui.unit.Dp = MapAttr.overlayBottom()")); assertFalse(s.contains("= 88.dp)"))
        assertTrue(MapAttr.overlayBottomDp(56f, 420f, 0f) >= 420f + MapAttr.GAP_DP); assertTrue(MapAttr.overlayBottomDp(56f, 300f, 20f) > 300f + 20f) }
    @Test fun usgsCreditOffMapIntoDataAges() { assertFalse(SatCredit130.onMap(Sat127.Src.USGS)); assertFalse(SatCredit130.onMap(Sat127.Src.EOX))   // vc133 (Chris): no source on the map
        assertEquals("Imagery: USDA, USGS The National Map: Orthoimagery (USDA Farm Service Agency NAIP)", SatCredit130.DATA_AGES)
        assertTrue(src("Sat127.kt").contains("if (!SatCredit130.onMap(src)) return"))
        val m = src("MainActivity.kt"); val a = m.indexOf("if (sheet == MapSheet.AGES)"); val b = m.indexOf("else if (sheet == MapSheet.INCIDENT", a); assertTrue(m.substring(a, b).contains("ImageryCredit133(Sat127.on, Sat127.src(fix?.at))")) }
    @Test fun mapLibreAttributionKept() { val v = src("MapView.kt"); assertTrue(v.contains("setAttributionMargins")); assertFalse(v.contains("isAttributionEnabled = false")) }
}
