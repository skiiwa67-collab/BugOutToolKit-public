package com.skiiwa.bugout

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 MF3 (Saxon gate b1 addendum A1): in Night Ops the runway is not lifted to the retired pale #E4C6A3 (it read as an interstate);
 *  it takes the Night Ops street (local) fill. Every other theme keeps runway = road2. */
class V0697RunwayNightTest {
    private val dir = File("src/main/assets/themes")
    private val rnet = File("src/main/assets/${ThemeMap.RNET1_ASSET}").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { f -> File(dir, f).readText() }, {}).ok
    private fun lineColor(style: String, id: String): String? { val ls = JSONObject(style).getJSONArray("layers")
        return (0 until ls.length()).map { ls.getJSONObject(it) }.firstOrNull { it.getString("id") == id }?.getJSONObject("paint")?.optString("line-color") }
    private val mini = """{"layers":[{"id":"roads_runway","type":"line","paint":{}},{"id":"roads_taxiway","type":"line","paint":{}},{"id":"roads_highway","type":"line","paint":{}}]}"""

    @Test fun nightOpsRunwayIsNotE4C6A3() {
        val n = themes().first { ThemeMap.nightOps(it) }
        for (s in listOf(mini, File("src/main/assets/dfw-style.json").readText(), File("src/main/assets/dfw-style-dark.json").readText())) {
            val c = lineColor(ThemeMap.apply(s, n, rnet), "roads_runway")!!
            assertNotEquals("#E4C6A3", c.uppercase()); assertEquals(ThemeMap.roadFill(n, "road"), c) }
        assertNotEquals("#E4C6A3", lineColor(ThemeMap.apply(mini, n, rnet), "roads_taxiway")!!.uppercase())
    }
    @Test fun otherThemesKeepRunwayOnRoad2() {
        themes().filter { !ThemeMap.nightOps(it) }.forEach { t -> assertEquals(t.file, ThemeMap.roadFill(t, "road2"), lineColor(ThemeMap.apply(mini, t, rnet), "roads_runway")) }
    }
}
