package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject

/** 0.6.59: paints the offline base-map style (protomaps layers) with the current theme's map tokens. Pure: tested on the JSON. */
object ThemeMap {
    fun styleJson(ctx: android.content.Context): String { Themes.init(ctx)
        val raw = ctx.assets.open(MapStyleAsset.name).bufferedReader().readText(); val t = Themes.now() ?: return raw
        if (rnet1 == null) rnet1 = runCatching { ctx.assets.open(RNET1_ASSET).bufferedReader().readText() }.getOrNull()
        return runCatching { apply(raw, t) }.getOrElse { android.util.Log.w("BugOutTheme", "map theming failed (${it.javaClass.simpleName}); using the plain style"); raw } }
    /** 0.6.63: themed shields (Night Ops route_shield) are already dim by design, so no extra opacity; other near-black maps keep 0.85. */
    fun shieldOpacity(t: AppTheme): Double? = when { t.shield.style == "themed" -> null; ThemeCheck.lum(t.col("bg")) < 0.05 -> 0.85; else -> null }
    fun roadKey(id: String) = if ("highway" in id || "major" in id || "runway" in id || "taxiway" in id) "road2" else "road"
    /** 0.6.86 Night Ops roads brighter v1 (1b4ed722): Night Ops only; other themes keep their tokens. */
    fun roadFill(t: AppTheme, key: String): String { if (nightOps(t)) { val (loc, hwy) = NightRoads.fills(t.col("road"), t.col("road2"), t.col("bg")); return if (key == "road2") hwy else loc }; return t.col(key) }
    /** 0.6.97 W5 R-NET-1 (Saxon gate v3 + v3b 29704c4c): network-first road class. The expression is Saxon's build_expr.py output
     *  (rnet1-line-color.json 0b064bf9), shipped as an asset and never hand-edited; only its 3 tokens are filled per theme. */
    const val RNET1_ASSET = "rnet1-line-color.json"
    @Volatile var rnet1: String? = null
    /** Interstate/highway fills and casings take the expression; *_link layers stay on the street fill. */
    val RNET_FILL = setOf("roads_highway", "roads_major", "roads_bridges_highway", "roads_bridges_major", "roads_tunnels_highway", "roads_tunnels_major")
    fun rnetCasing(id: String) = id.startsWith("roads") && "casing" in id && ("highway" in id || "major" in id)
    /** Tokens: \$INTERSTATE = motorway, \$HIGHWAY = trunk, \$STREET = today's road2 fill. Night Ops \$STREET = the street (local) fill #A87231
     *  per Saxon gate v3b 29704c4c ("street AND arterial = local fill"), on these R-NET-1 layers only; every other Night Ops road layer is unchanged.
     *  A theme without the tokens looks as before. */
    fun rnetStreet(t: AppTheme): String = if (nightOps(t)) roadFill(t, "road") else roadFill(t, "road2")
    fun rnetFill(t: AppTheme): Triple<String, String, String> { val st = rnetStreet(t); return Triple(t.roads["motorway"] ?: st, t.roads["trunk"] ?: st, st) }
    /** Casings: Interstate/Highway = hwy_casing, street = bg2; Night Ops street casing = its #0A0703 separator (hwy_casing). */
    fun rnetCase(t: AppTheme): Triple<String, String, String> { val bg2 = t.col("bg2"); val h = t.roads["hwy_casing"] ?: bg2
        val st = if (nightOps(t)) h else bg2; return Triple(h, h, st) }
    fun rnetExpr(rnet: String, c: Triple<String, String, String>): JSONArray =
        JSONArray(rnet.replace("\"\$INTERSTATE\"", "\"${c.first}\"").replace("\"\$HIGHWAY\"", "\"${c.second}\"").replace("\"\$STREET\"", "\"${c.third}\""))
    fun apply(json: String, t: AppTheme, rnet: String? = rnet1): String {
        val s = JSONObject(json); val layers = s.getJSONArray("layers")
        for (i in 0 until layers.length()) { val l = layers.getJSONObject(i); val id = l.getString("id"); val type = l.getString("type")
            val p = l.optJSONObject("paint") ?: JSONObject().also { l.put("paint", it) }
            when {
                type == "background" -> p.put("background-color", t.col("bg"))
                id == "earth" -> p.put("fill-color", t.col("bg"))
                // vc126c day/night v1 §4: buildings split from parks (own token, fades in z14.5-15) + outline from z16; no token = bg2 as before.
                id == "buildings" -> { p.put("fill-color", t.c["building"] ?: t.col("bg2")); p.put("fill-opacity", zi(listOf(14.5 to 0, 15 to 1))); p.put("fill-antialias", true) }
                id == "buildings_outline" -> { p.put("line-color", t.c["building_line"] ?: t.col("bg2")); p.put("line-width", zi(listOf(16 to 0.5, 18 to 1.0))) }
                type == "fill" && (id.startsWith("landuse") || id.startsWith("landcover")) -> p.put("fill-color", if (id == "landuse_runway") t.col("road2") else t.col("bg2"))
                id.startsWith("water") && type == "fill" -> p.put("fill-color", t.col("water"))
                id.startsWith("water") && type == "line" -> p.put("line-color", t.col("water"))
                type == "line" && (id == "roads_rail" || id.startsWith("boundaries")) -> p.put("line-color", t.col("rule"))
                // 0.6.97 W5: R-NET-1 first, so the generic roadKey()/roadFill() branch below cannot overwrite it.
                rnet != null && type == "line" && id in RNET_FILL -> p.put("line-color", rnetExpr(rnet, rnetFill(t)))
                rnet != null && type == "line" && rnetCasing(id) -> p.put("line-color", rnetExpr(rnet, rnetCase(t)))
                type == "line" && id.startsWith("roads") && "casing" in id -> p.put("line-color", t.col("bg2"))
                // 0.6.97 MF3 (Saxon A1): Night Ops runway/taxiway take the street fill, never the lifted road2 (#E4C6A3 read as an interstate).
                type == "line" && id.startsWith("roads") && ("runway" in id || "taxiway" in id) && nightOps(t) -> p.put("line-color", roadFill(t, "road"))
                type == "line" && id.startsWith("roads") -> p.put("line-color", roadFill(t, roadKey(id)))
                type == "symbol" && id == "roads_shields" -> { val tc = p.opt("text-color")
                    if (tc is JSONArray && tc.length() > 2) tc.put(tc.length() - 1, t.shieldText) else p.put("text-color", t.shieldText); p.put("text-halo-color", t.col("bg"))
                    // 0.6.63: numerals from route_shield (Night Ops #B5762A on #0D0904)
                    if (t.shield.style == "themed") { p.put("text-color", JSONArray(listOf("match", JSONArray(listOf("get", "network")), "US:I", t.shield.interstate.fg, "US:US", t.shield.usState.fg, t.shieldText))); p.put("text-halo-width", 0) }
                    // 0.6.60 (Ada #4): bright red/blue/white shields are dimmed on dark maps, most in Night Ops (night vision).
                    shieldOpacity(t)?.let { o -> p.put("icon-opacity", o); p.put("text-opacity", o) } }
                // 0.6.72 map-street-labels-v1 (Da Vinci SPEC e71a400e / HANDOFF-ADA ed36e328): street names larger, Medium, solid halo; never hidden.
                id == "roads_labels_major" || id == "roads_labels_minor" -> streetLabels(l, p, id, t)
                type == "symbol" && p.has("text-color") -> { p.put("text-color", t.label); p.put("text-halo-color", t.col("bg")); if (Outline.on) { p.put("text-halo-width", Outline.HALO_DP); p.put("text-halo-blur", 0) } }
            } }
        return s.toString() }

    /** Street-label sizes (sp) at z12/13/15/17/18+: main 12/13/15/17/18, minor 12/12/14/16/17. Halo = map bg at 90% (Night Ops solid black), 1.5/1.75/2 dp at z12/14/15+, no blur. */
    val MAJOR_SP = listOf(12 to 13, 13 to 13, 15 to 16, 17 to 18, 18 to 18); val MINOR_SP = listOf(12 to 12, 13 to 12, 15 to 15, 17 to 17, 18 to 17)
    // 0.6.73 (Saxon street-label spec): halo 100% on Light + Night Ops (others 90%), 2.25 dp at z17+; minor 15sp from z15 / 17sp at z17, major +1sp.
    val HALO_W = listOf(12 to 1.5, 14 to 1.75, 15 to 2.0, 17 to 2.25); const val STREET_FONT = "Noto Sans Medium"; const val HALO_ALPHA = 0.9; const val HALO_SOLID = 1.0
    fun haloAlpha(t: AppTheme) = if (nightOps(t) || t.file == "light.json") HALO_SOLID else HALO_ALPHA
    /** 0.6.89 #5: the stock Light theme (panel #1E212A) still gets the white sheet skin; matched by id "stock_light" or name "Light". */
    fun isLight(id: String?, name: String?) = id == "stock_light" || id == "light" || name.equals("Light", ignoreCase = true)
    fun nightOps(t: AppTheme) = t.id == "stock_night_ops" || Nav3d.key(t.file) == "night-ops"
    fun zi(stops: List<Pair<Number, Number>>) = JSONArray(listOf("interpolate", JSONArray(listOf("linear")), JSONArray(listOf("zoom"))) + stops.flatMap { listOf(it.first, it.second) })
    fun rgba(hex: String, a: Double): String { val h = Nav3d.rgb6(hex).removePrefix("#")
        return "rgba(${h.substring(0, 2).toInt(16)},${h.substring(2, 4).toInt(16)},${h.substring(4, 6).toInt(16)},$a)" }
    private fun streetLabels(l: JSONObject, p: JSONObject, id: String, t: AppTheme) {
        val lay = l.optJSONObject("layout") ?: JSONObject().also { l.put("layout", it) }
        lay.put("text-size", zi(if (id.endsWith("major")) MAJOR_SP else MINOR_SP)); lay.put("text-font", JSONArray(listOf(STREET_FONT)))
        lay.remove("visibility"); lay.remove("text-padding")   // 0.6.75 (Helios P1-1): street labels carry no extra padding
        p.put("text-color", if (nightOps(t)) NightRoads.LABEL else t.label)   // 0.6.86 Night Ops: dark text on a 90% road-fill halo
        p.put("text-halo-color", if (nightOps(t)) rgba(roadFill(t, if (id.endsWith("major")) "road2" else "road"), NightRoads.HALO_A) else rgba(t.col("bg"), haloAlpha(t)))
        p.put("text-halo-width", if (Outline.on) zi(HALO_W) else 0); p.put("text-halo-blur", 0)
        p.put("text-opacity", 1) }
}
