package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.72 map-street-labels-v1 (Da Vinci SPEC e71a400e, HANDOFF-ADA ed36e328): street labels on every theme + the plain-style fallback. */
class V0672Test {
    private val dir = File("src/main/assets/themes")
    private fun themes() = Themes.load(dir.list()!!.toList(), { f -> File(dir, f).readText() }).ok
    private fun stops(a: Any?): List<Double> { val j = a as JSONArray; assertEquals("interpolate", j.getString(0)); assertEquals("zoom", j.getJSONArray(2).getString(0)); return (3 until j.length()).map { j.getDouble(it) } }
    private fun at(st: List<Double>, z: Double): Double { val p = st.chunked(2); if (z <= p.first()[0]) return p.first()[1]; if (z >= p.last()[0]) return p.last()[1]
        val i = p.indexOfLast { it[0] <= z }; val (z0, v0) = p[i]; val (z1, v1) = p[i + 1]; return v0 + (v1 - v0) * (z - z0) / (z1 - z0) }
    private fun streets(json: String) = JSONObject(json).getJSONArray("layers").let { ls -> (0 until ls.length()).map { ls.getJSONObject(it) }.filter { it.getString("id") in listOf("roads_labels_major", "roads_labels_minor") } }

    @Test fun eightThemesAllPass() { val ts = themes(); assertEquals(8, ts.size)
        listOf("dfw-style.json", "dfw-style-dark.json").forEach { sf -> ts.forEach { t -> val ls = streets(ThemeMap.apply(File("src/main/assets/$sf").readText(), t)); assertEquals(2, ls.size)
            ls.forEach { l -> val id = "${t.file}/${l.getString("id")}"; val lay = l.getJSONObject("layout"); val p = l.getJSONObject("paint")
                val sz = stops(lay.get("text-size")); assertTrue(id, sz.chunked(2).all { it[1] >= 12.0 }); assertTrue(id, at(sz, 15.0) >= 15.0); assertTrue(id, at(sz, 17.0) >= 17.0)
                assertEquals(id, "Noto Sans Medium", lay.getJSONArray("text-font").getString(0)); assertEquals(1, lay.getJSONArray("text-font").length())
                val halo = p.getString("text-halo-color"); val alpha = halo.substringAfterLast(",").removeSuffix(")").toDouble()
                if (ThemeMap.nightOps(t)) { assertEquals(id, 0.9, alpha, 0.0); assertEquals(NightRoads.LABEL, p.getString("text-color").uppercase()) }   // 0.6.86 Night Ops roads v1 else assertEquals(id, if (t.file == "light.json") 1.0 else 0.9, alpha, 0.0)
                assertFalse(id, p.getString("text-color").uppercase() in setOf("#D55E00", "#56B4E9")); if (!ThemeMap.nightOps(t)) assertEquals(t.label, p.getString("text-color"))
                assertEquals(0, p.getInt("text-halo-blur")); assertEquals(1, p.getInt("text-opacity")); assertFalse(lay.has("visibility"))
                val hw = stops(p.get("text-halo-width")); assertEquals(1.5, at(hw, 12.0), 0.0); assertEquals(1.75, at(hw, 14.0), 0.0); assertEquals(2.0, at(hw, 15.0), 0.0); assertEquals(2.25, at(hw, 17.0), 0.0); assertEquals(2.25, at(hw, 18.0), 0.0) } } } }
    @Test fun sizesPerSpec() { assertEquals(listOf(12.0, 13.0, 13.0, 13.0, 15.0, 16.0, 17.0, 18.0, 18.0, 18.0), stops(ThemeMap.zi(ThemeMap.MAJOR_SP)))
        assertEquals(listOf(12.0, 12.0, 13.0, 12.0, 15.0, 15.0, 17.0, 17.0, 18.0, 17.0), stops(ThemeMap.zi(ThemeMap.MINOR_SP))) }
    @Test fun haloRgbaFromBg() { assertEquals("rgba(226,223,218,0.9)", ThemeMap.rgba("#E2DFDA", 0.9)) }
    @Test fun lightLabelInkOnly() { val l = themes().first { it.file == "light.json" }; assertEquals("#2E343C", l.label.uppercase()); assertTrue(ThemeCheck.cr("#2E343C", l.col("bg")) >= 4.5) }   // 0.6.97 theme v2: Light map_label #2E343C on bg #E2E7EE
    @Test fun fallbackStylesMatch() { listOf("dfw-style.json", "dfw-style-dark.json").forEach { f -> streets(File("src/main/assets/$f").readText()).forEach { l -> val id = "$f/${l.getString("id")}"
        val lay = l.getJSONObject("layout"); assertEquals(id, "Noto Sans Medium", lay.getJSONArray("text-font").getString(0))
        val sz = stops(lay.get("text-size")); assertEquals(id, if (l.getString("id").endsWith("major")) 15.0 else 14.0, at(sz, 15.0), 0.0)
        assertEquals(2.0, at(stops(l.getJSONObject("paint").get("text-halo-width")), 16.0), 0.0) } } }
    @Test fun otherSymbolLayersUnchanged() { val t = themes().first { it.file == "dark.json" }
        val ls = JSONObject(ThemeMap.apply(File("src/main/assets/dfw-style-dark.json").readText(), t)).getJSONArray("layers")
        (0 until ls.length()).map { ls.getJSONObject(it) }.filter { it.getString("type") == "symbol" && !it.getString("id").startsWith("roads_") && it.optJSONObject("paint")?.has("text-color") == true }
            .forEach { assertEquals(t.col("bg"), it.getJSONObject("paint").getString("text-halo-color")) } }
}
