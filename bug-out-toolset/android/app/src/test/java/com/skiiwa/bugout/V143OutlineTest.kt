package com.skiiwa.bugout

import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** vc143 item B: Alarm Pro outline logic ported; every theme x Day/Night x see-through 0/35/70. */
@RunWith(RobolectricTestRunner::class) @org.robolectric.annotation.Config(sdk = [34])
class V143OutlineTest {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun themes() = dir.list()!!.filter { it.endsWith(".json") && it != Themes.LOCKED }.sorted().map { f ->
        val c = JSONObject(File(dir, f).readText()).getJSONObject("colors"); f to c.keys().asSequence().filter { c.opt(it) is String }.associateWith { c.getString(it) } }
    private fun col(m: Map<String, String>, k: String) = Color(ThemeCheck.argb(m.getValue(k)))

    @Test fun everyThemeDayNightSeeThrough() { var cases = 0
        for ((f, m) in themes()) for (night in listOf(false, true)) for (pct in listOf(0, 35, 70)) {
            Panels135.setPct(night, pct); val a = Panels135.alphaFor(Panels135.pct(night)); val ab = Panels135.alphaFor(Panels135.pct(night), Panels135.BANNER_FLOOR)
            val tiles = Outline143.tiles(m)
            for ((txt, panel, al) in listOf(Triple(col(m, "ink"), col(m, "panel"), a), Triple(col(m, "ink2"), col(m, "panel"), a), Triple(col(m, "bannertxt"), col(m, "banner"), ab))) {
                val worst = listOf(tiles.first, tiles.second).minOf { Outline143.cr(txt, Outline143.over(panel, al, it)) }
                val o = Outline143.color(txt, panel, al, Outline143.Mode.SMART, tiles)
                if (worst < 4.5) { assertNotNull("$f n=$night $pct%", o); assertTrue("$f outline contrast", Outline143.cr(txt, o!!) >= 4.5) } else assertNull("$f n=$night $pct%", o)
                assertNull(Outline143.color(txt, panel, al, Outline143.Mode.OFF, tiles))
                assertEquals(Outline143.autoOutlineColor(txt), Outline143.color(txt, panel, al, Outline143.Mode.AUTO, tiles))
                assertEquals(Color(0xFF123456), Outline143.color(txt, panel, al, Outline143.Mode.CUSTOM, tiles, 0xFF123456L)); cases++ } }
        Panels135.reset(); assertEquals(8 * 2 * 3 * 3, cases) }

    @Test fun portedRules() {   // OutlinedTextRenderer: 4.5 threshold, black/white vs text, stroke = size/8 in 2..14 px
        assertEquals(4.5, Outline143.SMART_CONTRAST_THRESHOLD, 0.0)
        assertEquals(Color.Black, Outline143.autoOutlineColor(Color.White)); assertEquals(Color.White, Outline143.autoOutlineColor(Color(0xFF0E1116)))
        assertEquals(2f, Outline143.strokePx(8f), 0f); assertEquals(6f, Outline143.strokePx(48f), 0f); assertEquals(14f, Outline143.strokePx(400f), 0f)
        assertTrue(Outline143.needsOutline(Color.White, Color.Black, 0.3f, Color.Black to Color.White))   // see-through over a white tile fails
        assertFalse(Outline143.needsOutline(Color.White, Color.Black, 1f, Color.Black to Color.White)) }

    @Test fun defaultSmartAndPersisted() { val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Outline143.load(ctx); assertEquals(Outline143.Mode.SMART, Outline143.mode)
        Outline143.mode = Outline143.Mode.CUSTOM; Outline143.custom = 0xFF006B4FL; Outline143.save(ctx); Outline143.mode = Outline143.Mode.OFF; Outline143.load(ctx)
        assertEquals(Outline143.Mode.CUSTOM, Outline143.mode); assertEquals(0xFF006B4FL, Outline143.custom); Outline143.mode = Outline143.Mode.SMART; Outline143.save(ctx) }

    @Test fun wiredWithoutLayoutChange() { 
        assertTrue(src("LayersSheet.kt").contains("Div126(k); OutlineRow143(Color(k.text)); Div126(k)")); assertTrue(src("BannerUi132.kt").contains("onTextLayout = ol.onLayout, modifier = modifier.then(ol.modifier)"))
        assertTrue(src("NavGuide.kt").contains("Outline143.Sheet(Ink, TC.panel")); assertTrue(src("SpeedDial.kt").contains("Outline143.remember(fg, bg")) }

    @Test fun contrastNotRecomputedOnRecomposition() {
        val t = Color(0xFF223344); val p = Color(0xFF112233)
        Outline143.cached(t, p, 0.35f); val n = Outline143.computes
        repeat(50) { Outline143.cached(t, p, 0.35f) }   // what every recomposition / frame calls
        assertEquals(n, Outline143.computes)
        Outline143.cached(t, p, 0.70f); assertEquals(n + 1, Outline143.computes)   // see-through change -> one recompute
        val o = src("Outline143.kt"); assertEquals(3, Regex("val c = cached\\(text, panel, alpha\\)").findAll(o).count())
        assertTrue(src("RouteKey.kt").contains("Outline143.Sheet(txt, Color(k.surf), 1f)"))
    }
    /** Chris 6:55: per-call-site opt-in only. Exactly these sites may use the outline; anything else fails. */
    @Test fun outlineOnlyAtOptedInSites() {
        val allowed = mapOf("BannerUi132.kt" to 1, "SpeedDial.kt" to 2, "NavGuide.kt" to 1, "Wire86.kt" to 1, "RouteKey.kt" to 1, "AppTheme.kt" to 1)   // header, speed 2D+3D, trip sheet, search field, route legend, prefs load
        val dir = File("src/main/java/com/skiiwa/bugout")
        val found = dir.listFiles()!!.filter { it.name.endsWith(".kt") && it.name != "Outline143.kt" }
            .associate { it.name to Regex("Outline143\\.(remember|Sheet|cached|color|shadowStyle|load)\\(").findAll(it.readText()).count() }.filterValues { it > 0 }
        assertEquals(allowed, found)
        assertFalse(src("AppTheme.kt").contains("Outline143.Sheet") || src("AppTheme.kt").contains("Outline143.shadow"))   // no global/theme typography
    }
}
