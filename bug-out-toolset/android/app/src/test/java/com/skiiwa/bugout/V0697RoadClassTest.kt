package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 W5: R-NET-1 network-first road class + v3-b-2 road colours (Saxon gates v3 db9b92e1 + v3b 29704c4c). */
class V0697RoadClassTest {
    private val dir = File("src/main/assets/themes")
    private val rnet = File("src/main/assets/${ThemeMap.RNET1_ASSET}").readText()
    private fun themes() = Themes.load(dir.list()!!.toList(), { f -> File(dir, f).readText() }, {}).ok
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    // ---- minimal MapLibre expression evaluator (port of Saxon's build_expr.py self-test) ----
    private fun ev(e: Any?, p: Map<String, Any?>, z: Double): Any? {
        if (e !is JSONArray) return e
        val op = e.getString(0)
        val n = e.length() - 1
        fun a(i: Int): Any? = e.get(i + 1)
        return when (op) {
            "get" -> p[a(0) as String]
            "has" -> p[a(0) as String] != null
            "coalesce" -> (0 until n).asSequence().map { ev(a(it), p, z) }.firstOrNull { it != null }
            "concat" -> (0 until n).joinToString("") { ev(a(it), p, z).toString() }
            "index-of" -> (ev(a(1), p, z) as String).indexOf(ev(a(0), p, z) as String)
            "slice" -> { val s = ev(a(0), p, z) as String; val b = (a(1) as Number).toInt()
                if (n > 2) s.substring(minOf(b, s.length), minOf((a(2) as Number).toInt(), s.length)) else s.substring(minOf(b, s.length)) }
            "length" -> (ev(a(0), p, z) as String).length
            "==" -> eq(ev(a(0), p, z), ev(a(1), p, z))
            "!=" -> !eq(ev(a(0), p, z), ev(a(1), p, z))
            "all" -> (0 until n).all { ev(a(it), p, z) == true }
            "any" -> (0 until n).any { ev(a(it), p, z) == true }
            "zoom" -> z
            "case" -> { var i = 0; while (i < n - 1) { if (ev(a(i), p, z) == true) return ev(a(i + 1), p, z); i += 2 }; ev(a(n - 1), p, z) }
            "match" -> { val v = ev(a(0), p, z); var i = 1
                while (i < n - 1) { val lab = a(i); if (eq(v, lab) || (lab is JSONArray && (0 until lab.length()).any { eq(v, lab.get(it)) })) return ev(a(i + 1), p, z); i += 2 }
                ev(a(n - 1), p, z) }
            "step" -> { val inp = ev(a(0), p, z) as Double; var out = ev(a(1), p, z); var i = 2
                while (i < n) { if (inp >= (a(i) as Number).toDouble()) out = ev(a(i + 1), p, z); i += 2 }; out }
            else -> error(op) } }
    private fun eq(x: Any?, y: Any?) = if (x is Number && y is Number) x.toDouble() == y.toDouble() else x == y
    private fun cls(p: Map<String, Any?>, z: Double = 10.0) =
        ev(ThemeMap.rnetExpr(rnet, Triple("I", "H", "S")), p, z) as String

    private val I35E = mapOf("kind" to "highway", "kind_detail" to "motorway", "network_1" to "US:I", "ref" to "I 35E")
    private val US75 = mapOf("kind" to "highway", "kind_detail" to "motorway", "network_1" to "US:US", "ref" to "US 75")
    private val FM51 = mapOf("kind" to "major_road", "kind_detail" to "primary", "network_1" to "US:TX:FM", "ref" to "FM 51")

    @Test fun assetIsSaxonsGeneratedExpression() {   // build_expr.py output, md5 0b064bf9; never hand-typed
        val md5 = java.security.MessageDigest.getInstance("MD5").digest(File("src/main/assets/${ThemeMap.RNET1_ASSET}").readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("0b064bf97d3f615bf19d3175e090df52", md5)
        assertTrue(JSONArray(rnet).getString(0) == "step")
        listOf("\"\$INTERSTATE\"", "\"\$HIGHWAY\"", "\"\$STREET\"").forEach { assertTrue(it, it in rnet) }
        assertFalse("\$" in ThemeMap.rnetExpr(rnet, Triple("#111111", "#222222", "#333333")).toString())
    }
    @Test fun saxonFixtures() {
        assertEquals("I", cls(I35E))
        assertEquals("I", cls(mapOf("kind" to "highway", "kind_detail" to "motorway", "network_1" to "US:I:Express:Toll", "ref" to "I 30")))   // I-30 TEXpress
        assertEquals("I", cls(mapOf("kind" to "highway", "kind_detail" to "motorway", "ref" to "I 30")))   // ref only, no network
        assertEquals("H", cls(US75))
        assertEquals("H", cls(mapOf("kind" to "major_road", "kind_detail" to "trunk", "network_1" to "US:TX", "ref" to "TX 121")))
        assertEquals("H", cls(mapOf("kind" to "major_road", "kind_detail" to "primary", "network_1" to "US:OK", "ref" to "OK 66")))
        assertEquals("H", cls(mapOf("kind" to "highway", "kind_detail" to "motorway", "network_1" to "US:TX:NTTA", "ref" to "DNT")))   // DNT: tollway is Highway, not blue
        assertEquals("H", cls(mapOf("kind" to "highway", "kind_detail" to "motorway", "network_1" to "US:TX:Loop", "ref" to "Loop 12")))
        assertEquals("S", cls(FM51))
        assertEquals("S", cls(mapOf("kind" to "highway", "kind_detail" to "motorway", "is_link" to true, "network_1" to "US:I", "ref" to "I 35E")))   // ramps: street fill
        assertNotEquals("I", cls(mapOf("kind" to "major_road", "kind_detail" to "primary", "network_1" to "US:IA", "ref" to "IA 1")))   // exact token: US:IA is not US:I
        assertEquals("H", cls(mapOf("kind" to "major_road", "kind_detail" to "primary", "network_1" to "US:IA", "ref" to "IA 1")))
        assertEquals("I", cls(mapOf("kind" to "highway", "kind_detail" to "motorway", "network_1" to "US:US", "network_2" to "US:I", "ref" to "I 35E;US 77")))   // concurrency: Interstate wins
    }
    @Test fun belowZ7FallsBackOnKind() {
        assertEquals("I", cls(US75, 6.0)); assertEquals("H", cls(mapOf("kind" to "major_road", "kind_detail" to "trunk"), 6.0))
        assertEquals("S", cls(FM51 + ("kind_detail" to "secondary"), 6.0)); assertEquals("S", cls(I35E + ("is_link" to true), 6.0))
        assertEquals("H", cls(US75, 7.0))
    }
    /** Saxon gate v3b "Ada tokens" table: $INTERSTATE, $HIGHWAY, $STREET, I/H casing, street casing. */
    private val GATE = mapOf(
        "light.json" to listOf("#7565FE", "#8D6608", "#F6F8FA", "#FFFFFF", "#D7DEE7"),
        "dark.json" to listOf("#7D7CFD", "#986D00", "#3F3F3F", "#0B0B0B", "#2C2C2C"),
        "saxon-theme.json" to listOf("#148B84", "#916800", "#293E58", "#030A1C", "#0D2148"),
        "da-vinci.json" to listOf("#6D5FFD", "#88762A", "#F7EAD0", "#FDF4DF", "#E9D3A6"),
        "field-map.json" to listOf("#7C74FF", "#9C6716", "#DCE6BE", "#232A18", "#ACBD8B"),
        "ada-theme.json" to listOf("#7D7CFD", "#A07834", "#3E5257", "#0F1A1C", "#132225"),
        "helios.json" to listOf("#6459FB", "#8C6700", "#373C48", "#10131A", "#161A22"),
        "night-ops.json" to listOf("#E2C3B9", "#FC7E63", "#A87231", "#0A0703", "#0A0703"))
    @Test fun tokensAndCasingsMatchSaxonGateTable() {
        val ts = themes(); assertEquals(8, ts.size)
        ts.forEach { t -> val g = GATE.getValue(t.file)
            assertEquals(t.file, listOf(g[0], g[1], g[2]), ThemeMap.rnetFill(t).toList().map { it.uppercase() })
            assertEquals(t.file, listOf(g[3], g[3], g[4]), ThemeMap.rnetCase(t).toList().map { it.uppercase() })
            assertNotEquals(t.file + " interstate vs highway", g[0], g[1]) }
    }
    @Test fun styleLayersTakeTheExpressionBeforeRoadKey() {
        themes().forEach { t -> val g = GATE.getValue(t.file)
            listOf("dfw-style.json", "dfw-style-dark.json").forEach { sf ->
                val ls = JSONObject(ThemeMap.apply(File("src/main/assets/$sf").readText(), t, rnet)).getJSONArray("layers").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                fun col(id: String, p: Map<String, Any?>) = (ev(ls.first { it.getString("id") == id }.getJSONObject("paint").get("line-color"), p, 10.0) as String).uppercase()
                ThemeMap.RNET_FILL.forEach { id -> assertEquals("$sf $id", g[0], col(id, I35E)); assertEquals(g[1], col(id, US75)); assertEquals(g[2], col(id, FM51)) }
                val cas = ls.map { it.getString("id") }.filter { ThemeMap.rnetCasing(it) }
                assertEquals(8, cas.size)
                cas.forEach { id -> assertEquals("$sf $id", g[3], col(id, I35E)); assertEquals(g[3], col(id, US75)); assertEquals(g[4], col(id, FM51)) }
                // ramps stay on the neutral street fill; other casings unchanged (bg2)
                listOf("roads_link", "roads_bridges_link", "roads_tunnels_link").forEach { id -> assertTrue(id, ls.first { it.getString("id") == id }.getJSONObject("paint").get("line-color") is String) }
                assertEquals(t.col("bg2"), ls.first { it.getString("id") == "roads_link_casing" }.getJSONObject("paint").getString("line-color")) } }
    }
    @Test fun themeWithoutTokensLooksAsBefore() {
        val t = themes().first { it.file == "dark.json" }.copy(roads = emptyMap())
        val st = ThemeMap.roadFill(t, "road2"); assertEquals(Triple(st, st, st), ThemeMap.rnetFill(t)); assertEquals(t.col("bg2"), ThemeMap.rnetCase(t).third)
        assertEquals(Triple(t.col("bg2"), t.col("bg2"), t.col("bg2")), ThemeMap.rnetCase(t))
    }
    @Test fun nightOpsStreetIsTheLocalFillOnRnetLayersOnly() {   // Saxon gate v3b 29704c4c: Night Ops \$STREET #A87231; NightRoads unchanged elsewhere
        val t = themes().first { it.file == "night-ops.json" }
        assertEquals("#A87231", ThemeMap.rnetStreet(t).uppercase())
        assertEquals("#E4C6A3", ThemeMap.roadFill(t, "road2").uppercase())   // every other road2 layer keeps today's NightRoads highway fill
        assertEquals("#A87231", ThemeMap.roadFill(t, "road").uppercase())
        val ls = JSONObject(ThemeMap.apply(File("src/main/assets/dfw-style-dark.json").readText(), t, rnet)).getJSONArray("layers").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        ls.filter { val id = it.getString("id"); it.getString("type") == "line" && id.startsWith("roads") && id != "roads_rail" /* rail takes the rule token */ && "casing" !in id && "runway" !in id && "taxiway" !in id /* MF3: V0697RunwayNightTest */ && id !in ThemeMap.RNET_FILL && it.getJSONObject("paint").opt("line-color") is String }
            .forEach { assertEquals(it.getString("id"), ThemeMap.roadFill(t, ThemeMap.roadKey(it.getString("id"))), it.getJSONObject("paint").getString("line-color")) }
    }
    @Test fun roadTokensStayOutOfTheRouteNavPicker() {   // c (all map colours) feeds defaultRouteNav; road tokens must not
        themes().forEach { t -> ThemeCheck.ROAD_KEYS.forEach { k -> assertFalse("${t.file} $k", t.c.containsKey(k)) } }
        assertEquals("#FFF6C4", themes().first { it.file == "ada-theme.json" }.nav.color)
        assertFalse(themes().first { it.file == "ada-theme.json" }.nav.default)   // 0.6.97: Ada declares route_nav
    }
    @Test fun wiringAndOnlineFallbackUntouched() {
        val m = src("ThemeMap.kt"); assertTrue(m.indexOf("id in RNET_FILL") < m.indexOf("roadFill(t, roadKey(id))"))
        assertTrue(m.indexOf("rnetCasing(id)") < m.indexOf("\"casing\" in id -> p.put(\"line-color\", t.col(\"bg2\"))"))
        assertTrue("RNET1_ASSET" in m && "ctx.assets.open(RNET1_ASSET)" in m)
        assertFalse("rnet" in src("MapView.kt").lowercase())   // OpenFreeMap fallback (STYLE_URL) is not themed with R-NET-1
    }
    @Test fun substationPinAndCharger() {
        assertTrue(src("Palette.kt").contains("\"substation\" to Pal(\"Substation\", \"#472300\", \"#B89400\", \"#6B5300\""))   // M1: .base only; lake unchanged
        val fx = JSONObject(File(dir, "helios.json").readText()).getJSONObject("route_fx").getJSONObject("charger_fx")
        assertEquals("#728D9D", fx.getString("core")); assertEquals("#C20CF7", fx.getString("glow"))   // per theme (helios.json); no Kotlin reads route_fx
    }
}
