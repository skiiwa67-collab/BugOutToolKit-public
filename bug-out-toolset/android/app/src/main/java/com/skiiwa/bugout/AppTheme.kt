package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.6.59 data-driven themes (Da Vinci codex-style v1.3, Saxon-passed). Each theme is ONE token file in assets/themes/<name>.json,
 * found at runtime: adding a file adds a theme, no code change. Functional colours (route colours/shapes, YOU cyan, incoming
 * violet, hazard amber, lethal red-orange) come ONLY from functional-locked.json; a theme's own fields can't change them.
 * Every file is validated by [ThemeCheck] (a port of check_theme.py, md5 cc87fef5). A failing theme falls back to Dark + a log line.
 */
data class AppTheme(val file: String, val id: String, val name: String, val creator: String, val c: Map<String, String>,
                    val shieldText: String, val mapLabel: String?, val signFill: String, val signText: String, val outlineCasing: String?, val dataMono: Boolean = false,
                    val lowName: String? = null, val lowColors: Map<String, String>? = null,
                    val chips: Map<String, String>? = null, val etaFg: String? = null, val overLimitFg: String = "#E69F00",
                    val youLabel: Label = Label("#56B4E9", "#0B0D12", "#0B0D12", 1f), val pin: Pin = Pin("#FFFFFF", "#0B0D12"), val satellite: Satellite? = null,
                    val routeNav: RouteNav? = null, val routeShield: Shield? = null, val statusWarnFg: String? = null, val youDot: YouDot? = null,
                    /** 0.6.97 v3-b-2 road tokens (motorway, trunk, hwy_casing, street_casing); kept out of [c] so the route_nav fallback picker is unchanged. */
                    val roads: Map<String, String> = emptyMap()) {
    /** 0.6.66 codex v1.8 you_dot_night_ops: dimmed YOU dot (fill, 3dp ring, outer ring, halo). Null = locked cyan dot + white ring. */
    data class YouDot(val fill: String, val ring: String, val ringDp: Float, val outer: String, val halo: String)
    /** v1.7 route_shield: "themed" (Night Ops: dim face/numerals/border) or "mutcd" (stock colours + keyline). */
    data class ShieldSpec(val bg: String, val fg: String, val border: String, val borderDp: Float)
    data class Shield(val style: String, val interstate: ShieldSpec, val usState: ShieldSpec, val keyline: String? = null)   // 0.6.64: Helios route_shield.keyline (outer edge, MUTCD art kept)
    /** route_shield token, else MUTCD colours with the auto keyline (#F5F5F5 on dark maps, #0E1116 on light maps). */
    val shield: Shield get() = routeShield ?: casing.let { k -> Shield("mutcd", ShieldSpec("#033977", "#FFFFFF", k, 1f), ShieldSpec("#FFFFFF", "#000000", k, 1f)) }
    /** v1.7 status_warn_fg (Off route etc.), else amber on dark panels / dark amber on light panels. */
    val warnFg: String get() = statusWarnFg ?: if (ThemeCheck.lum(col("panel")) < 0.18) "#E69F00" else "#7A5000"
    data class Label(val bg: String, val fg: String, val border: String, val borderDp: Float)
    data class Pin(val fill: String, val keyline: String)
    /** v1.5 PROVISIONAL satellite block: parsed and validated only; satellite view is not wired. */
    data class Satellite(val status: String, val routeCasing: String, val casingExtraDp: Double, val labelText: String, val labelHalo: String, val haloDp: Double, val shieldCasing: String, val markerCasing: String?)
    /** Ordinary (non-bug-out) navigation route: theme token route_nav (Da Vinci v1.6), else the luminance-picked locked default. */
    data class RouteNav(val color: String, val casing: String, val default: Boolean = false, val satColor: String? = null, val satCasing: String? = null,
                        /** vc117 (Da Vinci dbb16467): outer rim under the casing (inner ring); null = no rim layer drawn. */ val rim: String? = null)
    /** route_nav token if the theme has one, else [ThemeCheck.defaultRouteNav]. */
    val nav: RouteNav by lazy { routeNav ?: ThemeCheck.defaultRouteNav(this) }
    /** v1.4 chip token, or (theme without chips yet) derived from its already-checked panel/ink/ink2. */
    /** v1.4+ chip token (the strict loader guarantees all four are present). */
    fun chip(k: String): String = chips!!.getValue(k)
    /** 0.6.60: low-power variant (e.g. Helios Eclipse): variant colours over the base, casing re-picked automatically for the new bg. */
    fun lowPower(): AppTheme = lowColors?.let { copy(c = c + it, outlineCasing = null) } ?: this
    fun col(k: String) = c.getValue(k)
    /** Picker line: file's name + "by <creator>" / "Built-in". */
    val pickerTitle get() = name
    val pickerSub get() = if (id.startsWith("stock_")) "Built-in" else "by $creator"
    /** Route casing / keyline colour: named outline exception, else auto #0E1116 / #F5F5F5 by contrast with map bg (locked rule). */
    val casing: String get() = outlineCasing ?: ThemeCheck.autoCasing(col("bg"))
    val label: String get() = mapLabel ?: col("ink")
    fun argb(k: String) = ThemeCheck.argb(col(k))
}

object ThemeCheck {
    val REQ = listOf("id", "name", "creator", "source", "functional", "colors", "shield_text", "speed_limit_sign", "type", "tap_dp", "ornament", "low_power")
    val CK = listOf("bg", "bg2", "panel", "ink", "ink2", "rule", "road", "road2", "water", "banner", "bannertxt", "casing", "shield", "accent")
    const val CHIPS_MISSING = "chips tokens present (chip_bg, chip_fg, chip_border, chip_icon) — MISSING"
    /** 0.6.97 (Da Vinci v3-b-2 / Saxon gate v3b 29704c4c): optional road-class tokens. */
    val ROAD_KEYS = listOf("motorway", "trunk", "hwy_casing", "street_casing")
    val CHIP_KEYS = listOf("chip_bg", "chip_fg", "chip_border", "chip_icon")
    const val CASING_DARK = "#0E1116"; const val CASING_LIGHT = "#F5F5F5"
    fun argb(h: String): Long = 0xFF000000L or h.trim().removePrefix("#").toLong(16)
    private fun rgb(h: String) = h.trim().removePrefix("#").let { s -> intArrayOf(s.substring(0, 2).toInt(16), s.substring(2, 4).toInt(16), s.substring(4, 6).toInt(16)) }
    fun lum(h: String): Double { val c = rgb(h).map { it / 255.0 }.map { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2] }
    fun cr(a: String, b: String): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    fun autoCasing(bg: String) = if (cr(CASING_DARK, bg) >= cr(CASING_LIGHT, bg)) CASING_DARK else CASING_LIGHT
    private fun lab(h: String): DoubleArray { val c = rgb(h).map { it / 255.0 }.map { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        val x = (c[0] * .4124 + c[1] * .3576 + c[2] * .1805) / .95047; val y = c[0] * .2126 + c[1] * .7152 + c[2] * .0722; val z = (c[0] * .0193 + c[1] * .1192 + c[2] * .9505) / 1.08883
        fun f(t: Double) = if (t > 0.008856) Math.cbrt(t) else 7.787 * t + 16.0 / 116
        return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z))) }
    fun de2000(a: String, b: String): Double {
        val (L1, a1, b1) = lab(a).let { Triple(it[0], it[1], it[2]) }; val (L2, a2, b2) = lab(b).let { Triple(it[0], it[1], it[2]) }
        val C1 = Math.hypot(a1, b1); val C2 = Math.hypot(a2, b2); val Cb = (C1 + C2) / 2
        val G = 0.5 * (1 - Math.sqrt(Math.pow(Cb, 7.0) / (Math.pow(Cb, 7.0) + Math.pow(25.0, 7.0)))); val a1p = (1 + G) * a1; val a2p = (1 + G) * a2
        val C1p = Math.hypot(a1p, b1); val C2p = Math.hypot(a2p, b2)
        val h1 = (Math.toDegrees(Math.atan2(b1, a1p)) % 360 + 360) % 360; val h2 = (Math.toDegrees(Math.atan2(b2, a2p)) % 360 + 360) % 360
        val dL = L2 - L1; val dC = C2p - C1p
        val dh = if (C1p * C2p == 0.0) 0.0 else if (Math.abs(h2 - h1) <= 180) h2 - h1 else if (h2 > h1) h2 - h1 - 360 else h2 - h1 + 360
        val dH = 2 * Math.sqrt(C1p * C2p) * Math.sin(Math.toRadians(dh / 2)); val Lb = (L1 + L2) / 2; val Cbp = (C1p + C2p) / 2
        val hb = if (C1p * C2p == 0.0 || Math.abs(h1 - h2) <= 180) (h1 + h2) / 2 else if (h1 + h2 < 360) (h1 + h2 + 360) / 2 else (h1 + h2 - 360) / 2
        val T = 1 - .17 * Math.cos(Math.toRadians(hb - 30)) + .24 * Math.cos(Math.toRadians(2 * hb)) + .32 * Math.cos(Math.toRadians(3 * hb + 6)) - .2 * Math.cos(Math.toRadians(4 * hb - 63))
        val dth = 30 * Math.exp(-Math.pow((hb - 275) / 25, 2.0)); val Rc = 2 * Math.sqrt(Math.pow(Cbp, 7.0) / (Math.pow(Cbp, 7.0) + Math.pow(25.0, 7.0)))
        val Sl = 1 + .015 * Math.pow(Lb - 50, 2.0) / Math.sqrt(20 + Math.pow(Lb - 50, 2.0)); val Sc = 1 + .045 * Cbp; val Sh = 1 + .015 * Cbp * T; val Rt = -Math.sin(Math.toRadians(2 * dth)) * Rc
        return Math.sqrt(Math.pow(dL / Sl, 2.0) + Math.pow(dC / Sc, 2.0) + Math.pow(dH / Sh, 2.0) + Rt * (dC / Sc) * (dH / Sh)) }
    private fun lockedHexes(L: Any?, out: MutableSet<String> = HashSet()): Set<String> { when (L) {
        is String -> if (L.startsWith("#")) out += L.uppercase(); is JSONArray -> for (i in 0 until L.length()) lockedHexes(L.get(i), out)
        is JSONObject -> L.keys().forEach { k -> if (k != "speed_limit_sign") lockedHexes(L.get(k), out) } }; return out }
    private fun signal(L: JSONObject): Map<String, String> = listOf("you_outgoing", "incoming", "hazard", "lethal_sos", "route_bugout_green", "route_bugout_yellow", "route_bugout_red")
        .associateWith { L.getString(it) } + mapOf("route_family_pink" to L.getJSONArray("route_family").getString(0), "route_family_slate" to L.getJSONArray("route_family").getString(1))

    /** Locked signal colours a nav route must stay away from (dE2000 >= 15): YOU, incoming, hazard, SOS, G/Y/R, family, errands. */
    @Volatile var signals: List<String> = listOf("#56B4E9", "#B39DFF", "#E69F00", "#D55E00", "#2EB82E", "#F2E600", "#E03A3A", "#CC79A7", "#4E79A7", "#E8E8E8",
        "#A6B8C8", "#9CCB86", "#C9B38A", "#D9A6C8", "#B0A8D9", "#B8BEC6")
    fun lockedSignals(L: JSONObject): List<String> = (listOf("you_outgoing", "incoming", "hazard", "lethal_sos", "route_bugout_green", "route_bugout_yellow", "route_bugout_red").map { L.getString(it) } +
        (0 until L.getJSONArray("route_family").length()).map { L.getJSONArray("route_family").getString(it) } +
        L.getJSONObject("route_errand").let { e -> e.keys().asSequence().map { e.getString(it) }.toList() }).distinct()
    /** 0.6.63 (Da Vinci v1.7): a theme without route_nav takes the first rung of the functional-locked ladder (by map luminance,
     *  bg < 0.18 = dark) that is dE2000 >= 15 from every locked colour AND every theme colour, >= 3:1 on the map and on the casing. */
    const val NAV_DARK = "#FFF6C4"; const val NAV_DARK_CASING = "#0E1116"; const val NAV_LIGHT = "#2A1E3A"; const val NAV_LIGHT_CASING = "#F5F0E1"
    @Volatile var darkLadder = listOf("#FFF6C4", "#FFC0B0", "#D8FFE2"); @Volatile var lightLadder = listOf("#2A1E3A", "#2B1A0E", "#14301F")
    @Volatile var darkLadderCasing = NAV_DARK_CASING; @Volatile var lightLadderCasing = NAV_LIGHT_CASING
    fun defaultRouteNav(t: AppTheme): AppTheme.RouteNav { val dark = lum(t.col("bg")) < 0.18
        val lad = if (dark) darkLadder else lightLadder; val cas = if (dark) darkLadderCasing else lightLadderCasing
        val mapc = listOf("bg", "bg2", "road", "road2", "water").map { t.col(it) }
        val pick = lad.firstOrNull { c -> signals.all { de2000(c, it) >= 15 } && t.c.values.all { de2000(c, it) >= 15 } && mapc.all { cr(c, it) >= 3 } && cr(c, cas) >= 3 } ?: lad.first()
        return AppTheme.RouteNav(pick, cas, true) }
    /** Pure-JVM HSV → hex (same maths as Python colorsys.hsv_to_rgb, rounded). */
    fun hsvHex(a: FloatArray): String { val h = a[0] / 360.0; val s = a[1].toDouble(); val v = a[2].toDouble()
        val i = Math.floor(h * 6).toInt() % 6; val f = h * 6 - Math.floor(h * 6); val p = v * (1 - s); val q = v * (1 - s * f); val tt = v * (1 - s * (1 - f))
        val (r, g, b) = when (i) { 0 -> Triple(v, tt, p); 1 -> Triple(q, v, p); 2 -> Triple(p, v, tt); 3 -> Triple(p, q, v); 4 -> Triple(tt, p, v); else -> Triple(v, p, q) }
        return "#%02X%02X%02X".format(Math.round(r * 255).toInt(), Math.round(g * 255).toInt(), Math.round(b * 255).toInt()) }

    data class Result(val ok: Boolean, val lines: List<String>)
    /** Mirrors check_theme.py check() item for item. */
    fun check(t: JSONObject, L: JSONObject): Result {
        val res = ArrayList<String>(); var ok = true
        fun r(flag: Boolean, msg: String) { ok = ok && flag; res += (if (flag) "PASS  " else "FAIL  ") + msg }
        try {
            REQ.forEach { r(t.has(it), "field '$it' present") }
            r(t.optString("name").isNotBlank(), "name non-empty"); r(t.optString("creator").isNotBlank(), "creator non-empty")
            val C = t.optJSONObject("colors") ?: JSONObject(); CK.forEach { r(C.has(it), "color '$it' present") }
            if (CK.all { C.has(it) }) { fun c(k: String) = C.getString(k)
                val ml = t.optString("map_label").takeIf { it.isNotEmpty() }
                val pairs = mutableListOf("ink" to "panel", "ink2" to "panel", "bannertxt" to "banner"); if (ml == null) pairs += listOf("ink" to "bg", "ink2" to "bg")
                if (ml != null) r(cr(ml, c("bg")) >= 4.5, "map_label vs halo") else r(cr(c("ink"), c("bg")) >= 4.5, "map label (=ink) vs halo")
                pairs.forEach { (a, b) -> r(cr(c(a), c(b)) >= 4.5, "text $a on $b") }
                r(cr(t.getString("shield_text"), c("shield")) >= 3, "shield text")
                val s = t.getJSONObject("speed_limit_sign"); r(cr(s.getString("text"), s.getString("fill")) >= 3, "speed-limit sign")
                r(cr(c("ink"), c("panel")) >= 3, "speed numeral ink on panel")
                val LH = lockedHexes(L); listOf("accent", "rule", "ink", "ink2").forEach { r(c(it).uppercase() !in LH, "$it is not a locked functional hex") }
                val O = L.optJSONObject("outline") ?: JSONObject()
                r(O.has("route") && O.has("label_halo") && O.has("icon_shield_keyline"), "locked outline tokens present")
                val cd = O.optString("casing_dark", CASING_DARK); val cl = O.optString("casing_light", CASING_LIGHT)
                var auto = if (cr(cd, c("bg")) >= cr(cl, c("bg"))) cd else cl
                t.optJSONObject("outline_exception")?.let { oe -> val fx = t.optJSONArray("functional_exceptions") ?: JSONArray()
                    r((0 until fx.length()).any { fx.getJSONObject(it).optString("item") == "outline_casing" && fx.getJSONObject(it).optString("name") == oe.optString("name") }, "named outline exception documented")
                    if (t.optString("id") == "stock_night_ops") r(oe.getString("casing").uppercase() != "#F5F5F5", "Night Ops outline is never #F5F5F5")
                    auto = oe.getString("casing") }
                // v1.4: separator outline mode (Night Ops): casing emits no light; lines/fills must clear 3:1 vs every map colour and vs the casing.
                val mapc = listOf("bg", "bg2", "road", "road2", "water").map { c(it) }
                val v = if (t.optJSONObject("outline_exception")?.optString("mode") == "separator") {
                    listOf("route_bugout_green", "route_bugout_yellow", "route_bugout_red").forEach { rn -> val ln = L.getString(rn)
                        r(mapc.minOf { cr(ln, it) } >= 3, "separator: $rn vs worst map colour"); r(cr(ln, auto) >= 3, "separator: $rn vs casing") }
                    listOf("YOU" to L.getString("you_outgoing"), "shield" to c("shield")).forEach { (nm, ic) -> r(mapc.minOf { cr(ic, it) } >= 3, "separator: $nm fill vs worst map colour") }
                    3.0 } else cr(auto, c("bg"))
                r(v >= 3, "icon/shield keyline vs map bg")
                // v1.4 floating chips, ETA, over-limit number vs sign
                val ch = t.optJSONObject("chips")
                if (ch == null) r(false, CHIPS_MISSING) else {
                    CHIP_KEYS.forEach { r(ch.has(it), "chips.$it present") }
                    if (CHIP_KEYS.all { ch.has(it) }) { fun k(x: String) = ch.getString(x)
                        r(cr(k("chip_fg"), k("chip_bg")) >= 4.5, "chip text on chip bg"); r(cr(k("chip_icon"), k("chip_bg")) >= 3, "chip icon on chip bg")
                        r(listOf("bg", "bg2", "road", "road2", "water").minOf { cr(k("chip_border"), c(it)) } >= 3, "chip border vs worst map colour") } }
                t.optString("eta_fg").takeIf { it.isNotEmpty() }?.let { r(cr(it, c("panel")) >= 4.5, "eta_fg on panel") } ?: res.add("N/A   eta_fg absent (app falls back to ink2)")
                val ol = t.optString("over_limit_fg").ifEmpty { L.getString("hazard") }; val sg = t.optJSONObject("speed_limit_sign")
                if (sg != null) { r(minOf(de2000(ol, sg.getString("fill")), de2000(ol, sg.getString("text"))) >= 15, "over-limit vs sign face/legend dE2000 >=15")
                    r(cr(ol, ch?.optString("chip_bg")?.takeIf { it.isNotEmpty() } ?: c("panel")) >= 4.5, "over-limit on chip") }
                val S = signal(L)
                (CK + listOf("shield_text", "map_label")).forEach { k -> val value = when (k) { "shield_text", "map_label" -> t.optString(k).takeIf { it.isNotEmpty() }; else -> C.optString(k).takeIf { it.isNotEmpty() } } ?: return@forEach
                    val de = S.values.minOf { de2000(value, it) }; r(de >= 10, "$k not a near-copy of a locked signal colour (dE ${"%.1f".format(de)})") }
            }
            r(t.optString("functional") == "\$ref:functional-locked.json", "functional references shared locked object (no override)")
            // v1.5 satellite_best_guess (PROVISIONAL), YOU label, map pin, locked hazard label: mirrors check_theme.py v1.5
            val SB = t.optJSONObject("satellite_best_guess"); r(SB != null, "satellite_best_guess block present")
            if (SB != null) { r(SB.optString("status") == "PROVISIONAL", "satellite_best_guess status PROVISIONAL")
                val rc = SB.optString("route_casing", "#FFFFFF"); r(lum(rc) <= 0.02, "satellite route casing near-black")
                r(SB.optDouble("route_casing_extra_width_dp", 0.0) >= 4, "satellite casing >=4dp/side")
                r("locked" in SB.optString("route_core").lowercase(), "satellite route core = locked functional colors")
                r(cr(SB.optString("label_text", "#000000"), SB.optString("label_halo", "#FFFFFF")) >= 4.5, "satellite label vs halo")
                r(SB.optDouble("label_halo_width_dp", 0.0) >= 3, "satellite halo >=3dp")
                r(SB.optJSONObject("label_scrim")?.opt("enabled_default") == false, "satellite label scrim off by default")
                r(SB.optString("shield_casing").isNotEmpty() && lum(SB.optString("shield_casing", "#FFFFFF")) <= 0.02, "satellite shield casing dark")
                if (SB.has("marker_casing")) r(lum(SB.getString("marker_casing")) <= 0.02, "satellite marker casing dark") else res.add("WARN  satellite marker_casing absent") }
            t.optJSONObject("you_label")?.let { yl -> r(cr(yl.getString("fg"), yl.getString("bg")) >= 4.5, "YOU label fg on bg")
                // 0.6.66 codex v1.8 (Saxon ruling): Night Ops dims YOU (no full locked cyan) with a >= 3:1 border; every other theme keeps the locked cyan.
                if (t.optString("id") == "stock_night_ops" || t.optString("name") == "Night Ops") {
                    r(L.getString("you_outgoing").uppercase() !in listOf(yl.getString("fg").uppercase(), yl.getString("bg").uppercase(), yl.optString("border").uppercase()), "Night Ops YOU label is DIMMED (no full locked YOU cyan) [v1.8]")
                    r(yl.has("border") && cr(yl.getString("border"), yl.getString("bg")) >= 3, "Night Ops YOU label border >=3:1 [v1.8]") }
                else r(L.getString("you_outgoing").uppercase() in listOf(yl.getString("fg").uppercase(), yl.getString("bg").uppercase()), "YOU label keeps locked YOU cyan") } ?: res.add("N/A   you_label absent (app default)")
            t.optJSONObject("map_pin")?.let { mp -> r(cr(mp.getString("fill"), mp.getString("keyline")) >= 3, "map pin fill vs keyline") } ?: res.add("N/A   map_pin absent (app default)")
            runCatching { ThemeCheck.signals = ThemeCheck.lockedSignals(L) }
        L.optJSONObject("hazard_label")?.let { hl -> r(cr(hl.getString("fg"), hl.getString("bg")) >= 4.5 && hl.getString("bg").uppercase() == L.getString("hazard").uppercase(), "locked hazard label amber") }
            val sf = t.optJSONObject("speed_limit_sign") ?: JSONObject()
            if (sf.optString("fill", "#FFFFFF").uppercase() != "#FFFFFF") { val fx = t.optJSONArray("functional_exceptions") ?: JSONArray()
                r((0 until fx.length()).any { "speed_limit_sign" in fx.getJSONObject(it).optString("item") }, "non-white speed-limit sign is a documented exception") }
            val ty = t.optJSONObject("type") ?: JSONObject(); r(ty.optInt("road_label_sp") >= 14, "road labels >=14sp"); r(ty.optInt("body_min_sp") >= 14, "body >=14sp")
            val tp = t.optJSONObject("tap_dp") ?: JSONObject(); r(tp.optInt("min") >= 48 && tp.optInt("critical") >= 64, "tap targets")
            val lp = t.optJSONObject("low_power") ?: JSONObject(); r(lp.optBoolean("flat", false) && !lp.optBoolean("textures", false) && !lp.optBoolean("sfumato", false), "low-power is flat")
            lp.optJSONObject("variant_colors")?.let { V ->
                if (V.has("bg")) { val O = L.optJSONObject("outline") ?: JSONObject(); val cd = O.optString("casing_dark", CASING_DARK); val cl = O.optString("casing_light", CASING_LIGHT)
                    val au = if (cr(cd, V.getString("bg")) >= cr(cl, V.getString("bg"))) cd else cl; r(cr(au, V.getString("bg")) >= 3, "low-power variant auto casing") }
                listOf("ink" to "bg", "ink" to "panel", "ink2" to "panel", "bannertxt" to "banner").forEach { (a, b) -> r(cr(V.getString(a), V.getString(b)) >= 4.5, "low-power variant $a on $b") } }
            r(t.optJSONObject("ornament")?.opt("over_map_data") == false, "no ornament over map data")
            val C2 = t.optJSONObject("colors")
            val hz = L.getString("hazard"); val near = if (C2 == null) 99.0 else listOf("ink", "ink2", "accent", "bannertxt").filter { C2.has(it) }.minOfOrNull { de2000(C2.getString(it), hz) } ?: 99.0
            if (t.optString("id") == "stock_night_ops" || near < 20) { val he = t.optJSONObject("hazard_encoding") ?: JSONObject()
                r(he.optBoolean("triangle") && he.optInt("border_dp") >= 3 && he.optBoolean("text_label"), "hazard encoding triangle+3dp border+text label") }
            val nl = t.optJSONObject("nav_labels"); r(nl == null || (nl.optInt("sp") >= 14 && !nl.optBoolean("abbreviations", true)), "bottom nav labels >=14sp, no abbreviations")
            val td = t.optJSONObject("theme_name_display"); r(td == null || td.opt("map_banner") == false, "theme name NOT in map banner")
            t.optJSONArray("functional_exceptions")?.let { fx -> for (i in 0 until fx.length()) r(fx.getJSONObject(i).optString("exception").isNotEmpty(), "exception documented") }
        } catch (e: Exception) { r(false, "unreadable: ${e.javaClass.simpleName}") }
        return Result(ok, res)
    }
    fun parse(file: String, t: JSONObject): AppTheme { val C = t.getJSONObject("colors"); val s = t.getJSONObject("speed_limit_sign")
        return AppTheme(file, t.getString("id"), t.getString("name"), t.getString("creator"), CK.associateWith { C.getString(it) }, t.getString("shield_text"),
            t.optString("map_label").takeIf { it.isNotEmpty() }, s.getString("fill"), s.getString("text"), t.optJSONObject("outline_exception")?.optString("casing")?.takeIf { it.isNotEmpty() },
            t.optJSONObject("type")?.optString("body")?.contains("mono", ignoreCase = true) == true,
            t.optJSONObject("low_power")?.optString("variant")?.takeIf { it.isNotEmpty() },
            t.optJSONObject("low_power")?.optJSONObject("variant_colors")?.takeIf { v -> CK.all { v.has(it) } }?.let { v -> CK.associateWith { v.getString(it) } },
            t.optJSONObject("chips")?.let { ch -> CHIP_KEYS.filter { ch.has(it) }.associateWith { ch.getString(it) } }?.takeIf { it.size == 4 },
            t.optString("eta_fg").takeIf { it.isNotEmpty() }, (t.optJSONObject("over_limit_cue")?.optString("fg")?.takeIf { it.isNotEmpty() } ?: t.optString("over_limit_fg").ifEmpty { "#E69F00" }),   // 0.6.66 (Helios audit): over_limit_cue.fg WINS; legacy over_limit_fg is only the fallback
            t.optJSONObject("you_label")?.let { AppTheme.Label(it.getString("bg"), it.getString("fg"), it.optString("border", it.getString("fg")), it.optDouble("border_dp", 1.0).toFloat()) } ?: AppTheme.Label("#56B4E9", "#0B0D12", "#0B0D12", 1f),
            t.optJSONObject("map_pin")?.let { AppTheme.Pin(it.getString("fill"), it.getString("keyline")) } ?: AppTheme.Pin("#FFFFFF", "#0B0D12"),
            t.optJSONObject("satellite_best_guess")?.let { S -> AppTheme.Satellite(S.optString("status"), S.optString("route_casing"), S.optDouble("route_casing_extra_width_dp"), S.optString("label_text"),
                S.optString("label_halo"), S.optDouble("label_halo_width_dp"), S.optString("shield_casing"), S.optString("marker_casing").takeIf { it.isNotEmpty() }) },
            t.optJSONObject("route_nav")?.let { AppTheme.RouteNav(it.getString("color"), it.getString("casing"), false,
                it.optJSONObject("satellite")?.optString("color"), it.optJSONObject("satellite")?.optString("casing"), it.optString("rim").takeIf { r -> r.isNotEmpty() }) },   // satellite: parsed only
            t.optJSONObject("route_shield")?.let { R -> fun sp(o: JSONObject) = AppTheme.ShieldSpec(o.getString("bg"), o.getString("fg"), o.getString("border"), o.optDouble("border_dp", 1.0).toFloat())
                AppTheme.Shield(R.optString("style", "mutcd"), sp(R.getJSONObject("interstate")), sp(R.optJSONObject("us_state") ?: R.getJSONObject("interstate")), R.optString("keyline").takeIf { it.isNotEmpty() }) },
            t.optString("status_warn_fg").takeIf { it.isNotEmpty() },
            t.optJSONObject("you_dot_night_ops")?.let { AppTheme.YouDot(it.getString("fill"), it.getString("ring"), it.optDouble("ring_dp", 3.0).toFloat(), it.optString("outer_ring", it.getString("fill")), it.optString("halo", "#000000")) },
            ROAD_KEYS.filter { C.has(it) }.associateWith { C.getString(it) }) }
}

/** Loads every assets/themes/<name>.json (except functional-locked.json); invalid ones are listed nowhere and logged. */
object Themes {
    const val CASING_DARK_FALLBACK = "#0E1116"
    /** Locked hazard map-label style (functional-locked.json hazard_label): amber, black text, near-black 1dp border. */
    @Volatile var hazardLabel = AppTheme.Label("#E69F00", "#000000", "#0A0703", 1f)
    const val DIR = "themes"; const val LOCKED = "functional-locked.json"; const val FALLBACK = "dark.json"; const val PREF = "theme_file"
    data class Loaded(val ok: List<AppTheme>, val rejected: List<Pair<String, List<String>>>)
    fun load(files: List<String>, read: (String) -> String, log: (String) -> Unit = {}): Loaded {
        val L = JSONObject(read(LOCKED)); val ok = ArrayList<AppTheme>(); val bad = ArrayList<Pair<String, List<String>>>()
        L.optJSONObject("route_nav_default")?.let { d -> fun arr(k: String) = d.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }
            arr("dark_map_ladder")?.let { ThemeCheck.darkLadder = it }; arr("light_map_ladder")?.let { ThemeCheck.lightLadder = it }
            d.optString("dark_casing").takeIf { it.isNotEmpty() }?.let { ThemeCheck.darkLadderCasing = it }; d.optString("light_casing").takeIf { it.isNotEmpty() }?.let { ThemeCheck.lightLadderCasing = it } }
        L.optJSONObject("hazard_label")?.let { hazardLabel = AppTheme.Label(it.getString("bg"), it.getString("fg"), it.optString("border", "#0A0703"), it.optDouble("border_dp", 1.0).toFloat()) }
        files.filter { it.endsWith(".json") && it != LOCKED }.sorted().forEach { f ->
            val t = runCatching { JSONObject(read(f)) }.getOrNull()
            val r = if (t == null) ThemeCheck.Result(false, listOf("FAIL  not JSON")) else ThemeCheck.check(t, L)
            // 0.6.61: STRICT, exactly like check_theme.py: any FAIL = not listed, logged, Dark used instead.
            if (r.ok && t != null) ok += ThemeCheck.parse(f, t) else { bad += f to r.lines.filter { it.startsWith("FAIL") }
                log("theme $f failed check (${r.lines.count { it.startsWith("FAIL") }} item(s)): ${r.lines.firstOrNull { it.startsWith("FAIL") }}; falling back to Dark") } }
        return Loaded(ok, bad) }
    /** The theme to use for a saved choice: that file if it passed, else Dark (the fallback always ships and passes). */
    fun pick(l: Loaded, file: String?): AppTheme = l.ok.firstOrNull { it.file == file } ?: l.ok.firstOrNull { it.file == FALLBACK } ?: l.ok.first()
    /** Picker order: Light, Dark first, then the rest by file name. */
    fun order(file: String) = when (file) { "light.json" -> "0"; FALLBACK -> "1"; else -> "2$file" }
    @Volatile var loaded: Loaded? = null
    private val state = androidx.compose.runtime.mutableStateOf<AppTheme?>(null)
    private val low = androidx.compose.runtime.mutableStateOf(false)
    /** The chosen theme, or its low-power variant while low-power mode is on. Setting it sets the chosen theme. */
    var current: AppTheme? get() = state.value?.let { if (low.value) it.lowPower() else it }; set(v) { state.value = v }
    fun setLowPower(on: Boolean) { low.value = on }
    fun init(ctx: android.content.Context) { if (loaded != null) return; DayNight126.load(ctx); Tilt136.load(ctx, BuildConfig.DEBUG); Panels135.load(ctx); Outline143.load(ctx)   // vc139 item 9: Panels % applies from launch and across theme changes
       
        val l = load(ctx.assets.list(DIR)?.toList().orEmpty(), { f -> ctx.assets.open("$DIR/$f").bufferedReader().readText() }) { android.util.Log.w("BugOutTheme", it) }
        loaded = l; current = pick(l, ctx.getSharedPreferences("bugout", 0).getString(PREF, FALLBACK)) }
    fun choose(ctx: android.content.Context, t: AppTheme) { ctx.getSharedPreferences("bugout", 0).edit().putString(PREF, t.file).apply(); current = t }
    fun now(): AppTheme? = current?.let { DayNight126.merge(it) }   // vc126c day/night v1: mode block over the theme (null mode = as before)
}
