package com.skiiwa.bugout

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.59: data-driven themes, check_theme.py validator port with Dark fallback, outline system, Ada theme, debug-only hooks. */
class V0659Test {
    private val dir = File("src/main/assets/themes")
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun all(extra: Map<String, String> = emptyMap(), log: (String) -> Unit = {}) =
        Themes.load(dir.list()!!.toList() + extra.keys, { f -> extra[f] ?: File(dir, f).readText() }, log)

    @Test fun everyShippedThemePasses() {
        val l = all(); assertTrue(l.rejected.toString(), l.rejected.isEmpty())
        assertEquals(listOf("ada-theme.json", "da-vinci.json", "dark.json", "field-map.json", "helios.json", "light.json", "night-ops.json", "saxon-theme.json"), l.ok.map { it.file })
        assertEquals("Saxon's theme", l.ok.first { it.file == "saxon-theme.json" }.pickerTitle)
        assertEquals("by Saxon", l.ok.first { it.file == "saxon-theme.json" }.pickerSub)
        assertEquals("Built-in", l.ok.first { it.file == "dark.json" }.pickerSub)
        assertEquals(listOf("light.json", "dark.json"), l.ok.sortedBy { Themes.order(it.file) }.take(2).map { it.file })
    }
    @Test fun failingThemeFallsBackToDarkWithLog() {
        val bad = JSONObject(File(dir, "dark.json").readText()).apply { put("id", "bad"); getJSONObject("colors").put("ink", getJSONObject("colors").getString("bg")) }.toString()
        val notJson = "{nope"; val logs = ArrayList<String>()
        val l = all(mapOf("zz-bad.json" to bad, "zz-broken.json" to notJson), { logs += it })
        assertEquals(setOf("zz-bad.json", "zz-broken.json"), l.rejected.map { it.first }.toSet())
        assertEquals(2, logs.count { "falling back to Dark" in it })
        assertEquals("dark.json", Themes.pick(l, "zz-bad.json").file); assertEquals("dark.json", Themes.pick(l, null).file)
        assertEquals("ada-theme.json", Themes.pick(l, "ada-theme.json").file)
    }
    @Test fun functionalColoursCannotBeOverridden() {
        val o = JSONObject(File(dir, "dark.json").readText()).apply { put("functional", JSONObject().put("route_bugout_green", "#00FF00")) }
        val L = JSONObject(File(dir, Themes.LOCKED).readText())
        assertFalse(ThemeCheck.check(o, L).ok)
        val copy = JSONObject(File(dir, "dark.json").readText()).apply { getJSONObject("colors").put("accent", "#00C86E") }   // near-copy of a locked route colour
        assertFalse(ThemeCheck.check(copy, L).ok)
    }
    @Test fun mapStylePaintedFromTheme() {
        val t = all().ok.first { it.file == "da-vinci.json" }
        val s = JSONObject(ThemeMap.apply(File("src/main/assets/dfw-style-dark.json").readText(), t)).getJSONArray("layers")
        val ls = (0 until s.length()).map { s.getJSONObject(it) }
        fun p(id: String) = ls.first { it.getString("id") == id }.getJSONObject("paint")
        assertEquals(t.col("bg"), p("background").getString("background-color")); assertEquals(t.col("water"), p("water").getString("fill-color"))
        ls.filter { it.getString("type") == "symbol" && it.getString("id") != "roads_shields" && !it.getString("id").startsWith("roads_labels_") && it.optJSONObject("paint")?.has("text-color") == true }.forEach { l ->
            val q = l.getJSONObject("paint"); assertEquals(t.label, q.getString("text-color")); assertEquals(t.col("bg"), q.getString("text-halo-color"))
            assertEquals(2.0, q.getDouble("text-halo-width"), 0.0); assertEquals(0, q.getInt("text-halo-blur")) }
        val sh = p("roads_shields").get("text-color").toString(); assertTrue(sh, sh.contains("\"US:I\",\"#FFFFFF\"") && sh.endsWith("\"${t.shieldText}\"]"))
    }
    @Test fun outlineSystem() {
        assertEquals(2f, Outline.CASING_PER_SIDE_DP); assertEquals(4f, Outline.CASING_EXTRA_DP); assertEquals(2f, Outline.HALO_DP); assertEquals(1f, Outline.KEYLINE_DP)
        val l = all().ok.associateBy { it.file }
        assertEquals("#0A0703", l.getValue("night-ops.json").casing)   // v1.4 separator
        assertEquals("#0E1116", l.getValue("light.json").casing)
        val rl = src("RouteLayers.kt"); assertTrue(rl.contains("lineColor(Outline.casing())") && rl.contains("Outline.CASING_EXTRA_DP") && rl.contains("RouteWidth.RED_CASING_EXTRA"))
        assertTrue(src("Shields.kt").contains("Outline.keyline(i, d") && src("MapView.kt").contains("\"me-key\""))
        listOf("Outline.kt", "ThemeMap.kt").forEach { assertFalse(it, src(it).contains("RenderEffect.") || src(it).contains("BlurMaskFilter(") || src(it).contains("lineBlur(")) }
        assertFalse("outlines must not depend on zoom or low power", Regex("lowPower|LowPower|zoom\\(|minZoom|maxZoom").containsMatchIn(src("Outline.kt")))
    }
    @Test fun adaTheme() {
        val a = all().ok.first { it.file == "ada-theme.json" }
        assertEquals("Ada", a.creator); assertEquals("ada_theme", a.id); assertEquals("by Ada", a.pickerSub); assertTrue(a.dataMono)
        assertFalse(all().ok.first { it.file == "dark.json" }.dataMono)
    }
    @Test fun debugHooksIgnoredInRelease() {
        val r = File("src/release/java/com/skiiwa/bugout/ShotOverride.kt").readText()
        assertTrue(r.contains("const val forceNoRoute = false") && r.contains("val demoMph: Double? = null") && !r.contains("FrameStats") && !r.contains("Outline"))
        assertTrue(src("MainActivity.kt").contains("if (BuildConfig.DEBUG) intent?.getStringExtra(\"theme\")"))
        assertEquals("outlines=on n=3 render ms p50=2.00 p90=2.00 p99=2.00 mean=2.00 encode ms p50=1.00 p90=1.00", FrameStats.summary(listOf(1.0, 1.0, 1.0), listOf(1.0, 2.0, 3.0), true))
    }
    @Test fun navTextReadableOnLightPanels() {
        val n = src("NavGuide.kt"); assertFalse(n.contains("Text(\"End\", color = Color.White")); assertTrue(n.contains("color = Color(Eta142.color(TC.eta"))
        all().ok.filter { ThemeCheck.lum(it.col("panel")) > 0.4 }.forEach { t -> assertTrue(t.file, ThemeCheck.cr("#1B6E3A", t.col("panel")) >= 4.5) }
    }
}
