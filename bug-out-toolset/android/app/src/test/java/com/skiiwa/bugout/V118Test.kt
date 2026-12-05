package com.skiiwa.bugout
import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
/** vc118: brightness slider (Da Vinci 94d2f86e, Saxon aaab5cea L1-L3) and alternates (Saxon bb4dd5bd A-1, Da Vinci v1-c bdd237b9). Synthetic points only. */
class V118Test {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val skins = mapOf(
        "Da Vinci" to LayersSheet.skin(false, MyPins.lum(0xFFF6EDD8).toFloat(), 0xFFF6EDD8, 0xFF3B2A1A, 0xFF5E4630),
        "Light" to LayersSheet.skin(false, MyPins.lum(0xFF1E212A).toFloat(), 0xFF1E212A, 0xFFFFFFFF, 0xFFC3C6CF, light = true),
        "Dark" to LayersSheet.skin(false, MyPins.lum(0xFF1E212A).toFloat(), 0xFF1E212A, 0xFFFFFFFF, 0xFFC3C6CF),
        "Field Map" to LayersSheet.skin(false, MyPins.lum(0xFFE8E2C4).toFloat(), 0xFFE8E2C4, 0xFF2E3320, 0xFF454B30),
        "Night Ops" to LayersSheet.skin(true, 0f, 0xFF0D0904, 0xFFB5762A, 0xFFA8702C))
    private fun solid(c: Long, bg: Long) = ((c ushr 24) and 0xFF).let { a -> if (a == 0xFFL) c else Search116.blend(c or 0xFF000000, a / 255.0, bg) }

    /** AT B.1: never below 5%, 1% steps, 5..100 along the track. */
    @Test fun b1Floor() { assertEquals(0.05f, Brightness.window(0f), 0f); assertEquals(0.05f, Brightness.window(0.01f), 0f); assertEquals(1f, Brightness.window(3f), 0f)
        assertEquals(0.05f, Brightness.fromFraction(0f), 1e-6f); assertEquals(1f, Brightness.fromFraction(1f), 1e-6f); assertEquals(0.05f, Brightness.fromFraction(-2f), 1e-6f)
        (0..95).forEach { i -> assertEquals(5 + i, Brightness.pct(Brightness.fromFraction(i / 95f))) }
        assertEquals(0f, Brightness.fraction(0.05f), 1e-6f); assertEquals(1f, Brightness.fraction(1f), 1e-6f) }
    /** AT B.2: Auto writes BRIGHTNESS_OVERRIDE_NONE; window override only (no WRITE_SETTINGS, no Settings.System anywhere). */
    @Test fun b2AutoAndNoSystem() { assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, Brightness.window(Brightness.AUTO), 0f)
        assertTrue(Brightness.auto(Brightness.AUTO)); assertFalse(Brightness.auto(0.05f))
        val main = File("src/main/java").walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
        assertFalse(main.contains("Settings.System")); assertFalse(main.contains("WRITE_SETTINGS")); assertFalse(main.contains("SCREEN_BRIGHTNESS"))
        assertFalse(File("src/main/AndroidManifest.xml").readText().contains("WRITE_SETTINGS"))
        assertTrue(src("Brightness118.kt").contains("lp.screenBrightness = window(stored); w.attributes = lp")) }
    /** AT B.3: prefs "general"/"brightness" (-1 = Auto), restored in the only activity's onPostResume (after every onResume) (PiP is the same window). */
    @Test fun b3Persist() { assertEquals("general", Brightness.PREFS); assertEquals("brightness", Brightness.KEY); assertEquals(-1f, Brightness.AUTO, 0f)
        assertTrue(src("MainActivity.kt").contains("override fun onPostResume() { super.onPostResume(); Brightness.apply(this) }"))
        val ls = src("LayersSheet.kt"); assertTrue(ls.indexOf("BrightnessRow(k, Modifier.row(-1))") in 1 until ls.indexOf("Text(\"Map type\"")) }
    /** L1: Auto shows a hollow thumb at the last manual value (50% first run), value text "Auto"; no system read. */
    @Test fun l1Thumb() { assertEquals(0.5f, Brightness.thumb(Brightness.AUTO, Brightness.AUTO), 0f); assertEquals(0.62f, Brightness.thumb(Brightness.AUTO, 0.62f), 0f)
        assertEquals(0.4f, Brightness.thumb(0.4f, 0.62f), 0f); assertEquals("Auto", Brightness.valueText(Brightness.AUTO)); assertEquals("62%", Brightness.valueText(0.62f))
        assertTrue(src("Brightness118.kt").contains("// L1 hollow")) }
    /** L2: the Auto chip is routing blue (as the track), never accent. */
    @Test fun l2ChipBlue() { val s = src("Brightness118.kt"); assertTrue(s.contains("Modifier.background(blue.copy(alpha = Brightness.CHIP_ALPHA), sh).border(1.dp, blue, sh)"))
        assertFalse(s.contains("accent")); assertEquals(0.16f, Brightness.CHIP_ALPHA, 0f) }
    /** L3 + B4: no sun in any spoken or label text; strings as spec; 5% per swipe; announce text. */
    @Test fun l3AndTalkBack() { assertEquals("Brightness", Brightness.LABEL)
        val said = listOf(Brightness.LABEL, Brightness.says(0.62f, 0.62f), Brightness.says(Brightness.AUTO, 0.62f), Brightness.autoSays(true), Brightness.autoSays(false), Brightness.announce(0.4f))
        said.forEach { assertFalse(it, it.contains("☀") || it.lowercase().contains("sun")) }
        assertFalse(src("Brightness118.kt").contains("☀"))
        assertEquals("Screen brightness, 62 percent. Swipe up or down to adjust.", Brightness.says(0.62f, 0.62f))
        assertEquals("Auto brightness, follows phone setting, on", Brightness.autoSays(true)); assertEquals("Auto brightness, follows phone setting, off", Brightness.autoSays(false))
        assertEquals("Brightness 40 percent", Brightness.announce(0.4f))
        assertEquals(0.67f, Brightness.step(0.62f, 0.62f, true), 1e-6f); assertEquals(0.05f, Brightness.step(0.07f, 0.07f, false), 1e-6f); assertEquals(0.55f, Brightness.step(Brightness.AUTO, Brightness.AUTO, true), 1e-6f) }
    /** B2 haptic ticks at 25/50/75 only. */
    @Test fun ticks() { assertTrue(Brightness.ticked(24, 25)); assertTrue(Brightness.ticked(51, 49)); assertTrue(Brightness.ticked(10, 90)); assertFalse(Brightness.ticked(26, 40)); assertFalse(Brightness.ticked(50, 50)) }
    /** AT B.4: in the five themes the track/thumb blue is >= 3:1 on the surface and the label/value text >= 4.5:1. */
    @Test fun b4Contrast() { skins.forEach { (n, k) -> val night = n == "Night Ops"; val b = Brightness.blue(k.surf, night)
        assertTrue("$n track", MyPins.contrast(b, k.surf) >= 3.0); assertTrue("$n ink", MyPins.contrast(solid(k.text, k.surf), k.surf) >= 4.5); assertTrue("$n value", MyPins.contrast(solid(k.sec, k.surf), k.surf) >= 4.5) }
        assertEquals(0xFF0072B2, Brightness.blue(0xFFFFFFFF, false)); assertEquals(0xFF56B4E9, Brightness.blue(0xFF1E212A, false)); assertEquals(0xFF56B4E9, Brightness.blue(0xFFFFFFFF, true)) }
    /** A-1 + v1-c: alternates take no ring/rim; Night Ops = NIGHT_TAN dashed at 1.0; others as shipped (#56B4E9, 0.55, solid). */
    @Test fun altLook() { assertEquals(AltLook.Look("#D9B98C", 1f, true), AltLook.look(true)); assertEquals(AltLook.Look("#56B4E9", 0.55f, false), AltLook.look(false))
        assertEquals(LayersSheet.NIGHT_TAN, AltLook.argb(true)); assertEquals(AltLook.STOPS, listOf(10f to 2.25f, 13f to 3f, 16f to 4f, 18f to 4.5f))
        val r = src("RouteLayers.kt"); assertTrue(r.contains("withFilter(all(isLine, has(\"casing\")))")); assertTrue(r.contains("withFilter(all(isLine, has(\"alt\"), eq(get(\"altdash\"), dashed)))"))
        assertTrue(r.contains("switchCase(has(\"alt\"), literal(\"rk-chev\"), literal(\"rk-chev-nav\"))"))
        assertTrue(r.indexOf("\"\$prefix-alt\"") in r.indexOf("\"\$prefix-glow\"") until r.indexOf("\"\$prefix-rim\""))
        assertTrue(src("MapView.kt").contains("AltLook119.mark(it, Fam119.current())"))   // vc119 R-a: AltLook119 wraps AltLook (Night Ops unchanged)
        assertTrue(ThemeCheck.cr("#D9B98C", "#0D0904") >= 4.5) }
    @Test fun altMark() { val f = RouteLayers.features(listOf(LatLon(10.0, 20.0), LatLon(10.001, 20.0)), RouteStyles.of(RouteKind.NAV, 0).copy(casing = "#0E1116", rim = "#0E1116"), "NAV:alt-a:0", "Alternate route", null)
        f.forEach { AltLook.mark(it, true) }; val line = f.first { it.properties()!!.has("rid") }.properties()!!
        assertFalse(line.has("casing")); assertFalse(line.has("rim")); assertEquals("#D9B98C", line.get("color").asString); assertEquals(1.0, line.get("dimf").asDouble, 1e-9)
        assertEquals(AltLook.DASH, line.get("dash").asString); assertTrue(line.get("alt").asBoolean); assertTrue(line.get("altdash").asBoolean)
        assertTrue(RouteStyle.Dash.values().none { it.name == AltLook.DASH }) }
    /** v1-c: the active Night Ops core is #6FA0FF and never the alternate colour in any theme. */
    @Test fun activeNeverAlt() { val dir = File("src/main/assets/themes"); val t = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok.associateBy { it.file }
        assertEquals("#6FA0FF", t.getValue("night-ops.json").nav.color.uppercase())
        t.values.forEach { th -> val alt = AltLook.look(th.file == "night-ops.json").color; assertFalse(th.file, th.nav.color.equals(alt, true)) } }
}
