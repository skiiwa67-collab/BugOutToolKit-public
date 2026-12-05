package com.skiiwa.bugout

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.*
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * 0.6.57: Da Vinci route-styles v2.1 on the map. One set of layers per route source (class decides widths, dashes, opacity).
 * Order inside a class: tap buffer, glow, casing, line, chevrons / X ticks / badges. Classes are added bottom to top
 * (contextual, family, bug-out) and all sit under the base map's labels; pins and our own labels go on top.
 */
data class RouteHit(val rid: String, val name: String, val color: String, val badge: String)

object RouteLayers {
    /** Bottom to top (v2.1 layer order). Source id -> class. */
    val SOURCES = listOf("ctx" to RouteClass.CONTEXT, "family" to RouteClass.FAMILY, "nav" to RouteClass.NAV,
        "routes" to RouteClass.BUGOUT, "suggest" to RouteClass.BUGOUT, "plan" to RouteClass.BUGOUT)   // 0.6.62: nav above errand/family, below bug-out
    val HIT_LAYERS = SOURCES.map { "${it.first}-hit" }.toTypedArray()
    const val LOWEST = "ctx-hit"
    fun dashesFor(cls: RouteClass) = when (cls) {
        RouteClass.BUGOUT -> listOf(RouteStyle.Dash.SOLID, RouteStyle.Dash.BUGOUT_RED)
        RouteClass.FAMILY, RouteClass.NAV -> listOf(RouteStyle.Dash.SOLID)
        RouteClass.CONTEXT -> RouteStyle.Dash.entries - RouteStyle.Dash.SOLID - RouteStyle.Dash.BUGOUT_RED }
    /** vc118: true for a dash this class draws a core for (a casing without a core painted the nav route black). */
    fun coreDash(cls: RouteClass): Expression = any(*dashesFor(cls).map { eq(get("dash"), it.name) }.toTypedArray())
    fun clsOf(rid: String?): RouteClass? = rid?.substringBefore(':')?.let { n -> RouteClass.entries.firstOrNull { it.name == n } }
    fun rid(st: RouteStyle, key: String) = "${st.cls.name}:${st.token}:$key"
    /** Short badge text for a route (chooser + map): tier letter, member initial, or errand type letter. */
    fun badge(st: RouteStyle, init: String?) = st.tier?.toString() ?: init ?: when (st.dash) {
        RouteStyle.Dash.BANK -> "B"; RouteStyle.Dash.GROCERY -> "G"; RouteStyle.Dash.FUEL -> "F"; RouteStyle.Dash.MEDICAL -> "M"
        RouteStyle.Dash.WORK -> "W"; else -> "•" }

    /** Line (+ start tier badge / errand end caps) features for one route. */
    fun features(path: List<LatLon>, st: RouteStyle, rid: String, label: String, sel: String?, init: String? = null): List<Feature> {
        if (path.size < 2) return emptyList()
        val selected = sel == rid; val dim = sel != null && !selected && clsOf(sel) == st.cls
        val line = Feature.fromGeometry(LineString.fromLngLats(path.map { Point.fromLngLat(it.lng, it.lat) })).apply {
            addStringProperty("rid", rid); addStringProperty("token", st.token); addStringProperty("color", st.color); addStringProperty("label", label)
            addStringProperty("dash", st.dash.name); addBooleanProperty("double", st.double); addNumberProperty("sel", if (selected) 1 else 0)
            addNumberProperty("dimf", if (dim) RouteWidth.DIM else 1f); addStringProperty("badge", badge(st, init))
            st.brightCasing?.let { addStringProperty("bright", it) }; st.casing?.let { addStringProperty("casing", it) }; st.rim?.let { addStringProperty("rim", it) }
            st.chevronDp?.let { addNumberProperty("chev", it) }; st.xTickDp?.let { addNumberProperty("xtick", it) }
            if (st.badgeDp != null && init != null) { addStringProperty("init", init); addNumberProperty("hue", DaVinciRouteStylesV21.FAMILY.indexOf(st.color).coerceAtLeast(0)) } }
        val start = st.tier?.let { t -> Feature.fromGeometry(Point.fromLngLat(path.first().lng, path.first().lat)).apply { addStringProperty("tier", t.toString()); addStringProperty("rid", rid) } }
        val caps = if (st.cls != RouteClass.CONTEXT) emptyList() else listOf(path.first(), path.last()).map { p ->
            Feature.fromGeometry(Point.fromLngLat(p.lng, p.lat)).apply { addStringProperty("cap", badge(st, null)); addStringProperty("capColor", st.color) } }
        return listOfNotNull(line, start) + caps }

    fun hitOf(f: com.google.gson.JsonObject): RouteHit? { val rid = f.get("rid")?.asString ?: return null
        if (f.get("tier") != null) return null
        return RouteHit(rid, f.get("label")?.asString?.takeIf { it.isNotBlank() } ?: f.get("token")?.asString ?: rid, f.get("color")?.asString ?: "#888888", f.get("badge")?.asString ?: "") }

    /** Core = min(stop + sel*1 + tilt, maxDp(cls)) (Saxon R-2: NAV caps at 8), then + [extra] for casing / rim / glow. */
    private fun width(cls: RouteClass, extra: Float, tilt: Float = 0f): Expression = interpolate(linear(), zoom(),
        *RouteWidth.STOPS.getValue(cls).map { (z, w) -> stop(z, sum(min(literal(RouteWidth.maxDp(cls)), sum(literal(w), product(get("sel"), literal(RouteWidth.SELECTED_EXTRA)), literal(tilt))), literal(extra))) }.toTypedArray())
    /** vc118 A-1: the alternate line width (pre-vc117 NAV ladder; never selected, never tilted). */
    private fun altWidth(): Expression = interpolate(linear(), zoom(), *AltLook.STOPS.map { (z, w) -> stop(z, literal(w)) }.toTypedArray())
    /** vc117 R3: tilted (pitch > 20) = NAV glow off and core +1 dp; flat = back to the 2D look. Layers that are missing are skipped. */
    fun tilt(s: Style, on: Boolean, prefix: String = "nav") { val t = if (on) RouteWidth.TILT_EXTRA else 0f
        s.getLayer("$prefix-glow")?.setProperties(visibility(if (on) Property.NONE else Property.VISIBLE))
        NAV_WIDTH_LAYERS.forEach { (sfx, extra) -> s.getLayer("$prefix-$sfx")?.setProperties(lineWidth(width(RouteClass.NAV, extra, t))) } }
    /** NAV line layers and the width they add over the core: rim (under), inner ring (casing), core (solid). */
    val NAV_WIDTH_LAYERS = listOf("rim" to RouteWidth.NAV_RIM_EXTRA, "casing" to RouteWidth.NAV_CASING_EXTRA, "solid" to 0f)
    private fun lineOp(cls: RouteClass): Expression { val probe = RouteStyle("", "", cls)
        return if (cls == RouteClass.CONTEXT) product(get("dimf"), step(zoom(), literal(probe.lineOpacity(zoom = RouteWidth.CONTEXT_LOW_ZOOM)), stop(RouteWidth.CONTEXT_LOW_ZOOM + 0.01f, literal(probe.lineOpacity(zoom = 14f)))))
        else product(get("dimf"), literal(probe.lineOpacity())) }

    fun addClass(s: Style, prefix: String, src: String, cls: RouteClass, below: String?) {
        val isLine = eq(geometryType(), literal("LineString"))
        fun add(l: Layer) { if (below != null) s.addLayerBelow(l, below) else s.addLayer(l) }
        val sort = lineSortKey(get("sel"))
        add(LineLayer("$prefix-hit", src).withProperties(lineColor("#000000"), lineWidth(RouteWidth.HIT_DP), lineOpacity(0f)).withFilter(isLine))
        add(LineLayer("$prefix-glow", src).withProperties(lineColor(get("color")), lineWidth(width(cls, RouteWidth.GLOW_EXTRA)), lineBlur(4f),
            lineOpacity(RouteWidth.GLOW_OPACITY)).withFilter(all(isLine, eq(get("sel"), 1))))
        val casingOp = RouteStyle("", "", cls).casingOpacity()
        // vc118 Saxon A-1: alternates in their own layers under the active route's rim (pre-vc117 widths, no ring/rim; Night Ops dashed).
        // vc119 R-a: Light / Dark alternates: 1dp casing under a [2, 1.5] dashed line (Night Ops keeps the vc118 layers below).
        if (cls == RouteClass.NAV) { add(LineLayer("$prefix-altcase", src).withProperties(lineColor(get("altcase")), lineWidth(sum(altWidth(), literal(AltLook119.CASING_EXTRA_DP))),
                lineOpacity(get("dimf")), lineCap("round"), lineJoin("round")).withFilter(all(isLine, has("altcase"))))
            add(LineLayer("$prefix-altdash119", src).withProperties(lineColor(get("color")), lineWidth(altWidth()), lineOpacity(get("dimf")), lineJoin("round"),
                lineDasharray(AltLook119.DASH_UNITS)).withFilter(all(isLine, has("alt"), eq(get("altdash"), AltLook119.DASH_KEY)))) }
        if (cls == RouteClass.NAV) listOf(false, true).forEach { dashed -> add(LineLayer("$prefix-alt" + if (dashed) "dash" else "", src).withProperties(*listOfNotNull(lineColor(get("color")), lineWidth(altWidth()),
            lineOpacity(get("dimf")), lineJoin("round"), if (dashed) lineDasharray(AltLook.dashUnits()) else lineCap("round")).toTypedArray()).withFilter(all(isLine, has("alt"), eq(get("altdash"), dashed)))) }
        // vc120 Alt Routes A2: per-option dash layers (core − 2 dp; the previewed one core − 1 dp, above the others, below the active route), 1dp casing.
        if (cls == RouteClass.NAV) listOf(0, 1).forEach { pv -> val w = interpolate(linear(), zoom(), *Alt120.widths(pv == 1).map { (z, x) -> stop(z, literal(x)) }.toTypedArray())
            add(LineLayer("$prefix-a120case$pv", src).withProperties(lineColor(get("a120case")), lineWidth(sum(w, literal(Alt120.CASING_EXTRA_DP))), lineOpacity(get("dimf")),
                lineCap("round"), lineJoin("round")).withFilter(all(isLine, has("a120case"), eq(get("pv"), pv))))
            // vc123 (v1-b): the previewed option is solid (round caps); the rest keep their own dash; alpha from dimf (0.5 while another is previewed).
            Alt120.Kind.values().forEach { k -> add(LineLayer("$prefix-a120${k.code}$pv", src).withProperties(lineColor(get("color")), lineWidth(w), lineOpacity(get("dimf")), lineJoin("round"),
                if (pv == 1) lineCap("round") else lineDasharray(k.dash.toTypedArray())).withFilter(all(isLine, eq(get("altdash"), k.key), eq(get("pv"), pv)))) }
            Other124.KEYS.forEachIndexed { i, key -> add(LineLayer("$prefix-a124$key$pv", src).withProperties(lineColor(get("color")), lineWidth(w), lineOpacity(get("dimf")), lineJoin("round"),   // vc124 Via cards
                if (pv == 1) lineCap("round") else lineDasharray(Other124.dash(i + 1).toTypedArray())).withFilter(all(isLine, eq(get("altdash"), key), eq(get("pv"), pv)))) } }
        // vc117 (Da Vinci dbb16467 R1): outer rim, +1 dp per side beyond the inner ring, drawn first (only when the theme ships a rim).
        if (cls == RouteClass.NAV) add(LineLayer("$prefix-rim", src).withProperties(lineColor(get("rim")), lineWidth(width(cls, RouteWidth.NAV_RIM_EXTRA)),
            lineOpacity(get("dimf")), lineCap("round"), lineJoin("round"), sort).withFilter(all(isLine, has("rim"))))
        // 0.6.62: route_nav casing = the theme's own casing colour, 2 dp per side, opaque, drawn before the line.
        if (cls == RouteClass.NAV) add(LineLayer("$prefix-casing", src).withProperties(lineColor(get("casing")), lineWidth(width(cls, RouteWidth.NAV_CASING_EXTRA)),
            lineOpacity(get("dimf")), lineCap("round"), lineJoin("round"), sort).withFilter(all(isLine, has("casing")))) else
        listOf(false, true).forEach { dbl -> val offs = if (dbl) listOf(-RouteWidth.YELLOW_GAP_DP / 2, RouteWidth.YELLOW_GAP_DP / 2) else listOf(0f)
            offs.forEachIndexed { i, o -> val sfx = if (dbl) "-dbl$i" else ""
                add(LineLayer("$prefix-casing$sfx", src).withProperties(lineColor(Outline.casing()), lineWidth(width(cls, if (Outline.on) Outline.CASING_EXTRA_DP else RouteWidth.CASING_EXTRA)),
                    lineOpacity(product(get("dimf"), literal(if (Outline.on) 1f else casingOp))), lineOffset(o), lineCap("round"), lineJoin("round"), sort)
                    .withFilter(all(isLine, eq(get("double"), dbl), not(has("bright")), coreDash(cls)))) } }   // vc118: casing only under a line that has a core
        if (cls == RouteClass.BUGOUT) add(LineLayer("$prefix-casing-bright", src).withProperties(lineColor(get("bright")), lineWidth(width(cls, RouteWidth.RED_CASING_EXTRA)),
            lineOpacity(get("dimf")), lineJoin("round"), sort).withFilter(all(isLine, has("bright"))))
        // vc119 R-b / V-1: the MY PIN idle line, SOLID 3dp core on a 1dp casing (Idle119), its own pair so no BUGOUT core or Outline casing draws it.
        if (cls == RouteClass.BUGOUT) listOf("idlecase" to Idle119.widthDp(), "idle" to Idle119.CORE_DP).forEach { (sfx, w) -> add(LineLayer("$prefix-$sfx", src).withProperties(
            lineColor(get(if (sfx == "idle") "color" else "idlecase")), lineWidth(w), lineOpacity(get("dimf")), lineCap("round"), lineJoin("round"), sort).withFilter(all(isLine, has("idle")))) }
        dashesFor(cls).forEach { d -> listOf(false, true).forEach { dbl -> if (dbl && d != RouteStyle.Dash.SOLID) return@forEach
            val offs = if (dbl) listOf(-RouteWidth.YELLOW_GAP_DP / 2, RouteWidth.YELLOW_GAP_DP / 2) else listOf(0f)
            offs.forEachIndexed { i, o -> val id = "$prefix-${d.name.lowercase()}" + if (dbl) "-dbl$i" else ""
                add(LineLayer(id, src).withProperties(*listOfNotNull(lineColor(get("color")), lineWidth(width(cls, 0f)), lineOpacity(lineOp(cls)), lineOffset(o),
                    lineJoin("round"), d.units(cls)?.let { lineDasharray(it) }, if (d == RouteStyle.Dash.SOLID) lineCap("round") else null, sort).toTypedArray())
                    .withFilter(all(isLine, eq(get("dash"), d.name), eq(get("double"), dbl)))) } } }
        fun sym(id: String, filter: Expression, spacing: Float, image: Expression, minZ: Float? = null, rotateWithLine: Boolean = true) =
            add(SymbolLayer(id, src).withProperties(symbolPlacement("line"), symbolSpacing(spacing), iconImage(image), iconAllowOverlap(true), iconIgnorePlacement(true),
                iconRotationAlignment(if (rotateWithLine) "map" else "viewport"), iconKeepUpright(false), iconOpacity(get("dimf"))).withFilter(all(isLine, filter)).apply { minZ?.let { minZoom = it } })
        listOf(110, 200).forEach { sp -> sym("$prefix-chev$sp", eq(get("chev"), sp), sp.toFloat(), if (cls == RouteClass.NAV) switchCase(has("alt"), literal("rk-chev"), literal("rk-chev-nav")) else literal("rk-chev")) }   // vc117: NAV chevrons in the ring colour; vc118 A-1: alternates keep the old chevron
        sym("$prefix-xtick", eq(get("xtick"), 150), 150f, literal("rk-x"))
        if (cls == RouteClass.FAMILY) sym("$prefix-init", has("init"), 300f, concat(literal("rk-init-"), get("init"), literal("-"), toString(get("hue"))), RouteWidth.BADGE_MIN_ZOOM, rotateWithLine = false)
        val isPt = eq(geometryType(), literal("Point"))
        if (cls == RouteClass.BUGOUT) add(SymbolLayer("$prefix-tier", src).withProperties(iconImage(concat(literal("rk-tier-"), get("tier"))), iconAllowOverlap(true), iconIgnorePlacement(true))
            .withFilter(all(isPt, has("tier"))))
        if (cls == RouteClass.CONTEXT) add(SymbolLayer("$prefix-cap", src).withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("cap")), textSize(10f),
            textColor("#0E1116"), textHaloColor(get("capColor")), textHaloWidth(4f), textAllowOverlap(true), textIgnorePlacement(true)).withFilter(all(isPt, has("cap"))))
    }

    /** Bitmaps for chevrons, X ticks, G/Y/R tier badges and family initial badges (A-Z x 3 hues). */
    fun addImages(s: Style, density: Float) {
        fun bmp(dp: Float, draw: (Canvas, Float) -> Unit): Bitmap { val px = (dp * density).toInt().coerceAtLeast(1)
            return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), px.toFloat()) } }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG)
        s.addImage("rk-chev", bmp(12f) { c, n -> val p = Path().apply { moveTo(n * 0.2f, n * 0.15f); lineTo(n * 0.8f, n * 0.5f); lineTo(n * 0.2f, n * 0.85f) }
            c.drawPath(p, Paint(ink).apply { style = Paint.Style.STROKE; strokeWidth = n * 0.32f; color = 0xFF0E1116.toInt(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND })
            c.drawPath(p, Paint(ink).apply { style = Paint.Style.STROKE; strokeWidth = n * 0.14f; color = 0xFFF5F5F5.toInt(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }) })
        val ring = android.graphics.Color.parseColor(Themes.now()?.nav?.casing ?: DaVinciRouteStylesV21.NAV_FALLBACK_CASING)   // vc117 R1: NAV chevrons in the inner-ring colour
        s.addImage("rk-chev-nav", bmp(12f) { c, n -> val p = Path().apply { moveTo(n * 0.2f, n * 0.15f); lineTo(n * 0.8f, n * 0.5f); lineTo(n * 0.2f, n * 0.85f) }
            c.drawPath(p, Paint(ink).apply { style = Paint.Style.STROKE; strokeWidth = n * 0.2f; color = ring; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }) })
        s.addImage("rk-x", bmp(10f) { c, n -> val pt = Paint(ink).apply { strokeWidth = n * 0.2f; color = 0xFFFFFFFF.toInt(); strokeCap = Paint.Cap.ROUND }
            c.drawLine(n * 0.2f, n * 0.2f, n * 0.8f, n * 0.8f, pt); c.drawLine(n * 0.8f, n * 0.2f, n * 0.2f, n * 0.8f, pt) })
        listOf("G", "Y", "R").forEach { t -> s.addImage("rk-tier-$t", Outline.keyline(bmp(32f) { c, n -> val r = RectF(n * 0.06f, n * 0.06f, n * 0.94f, n * 0.94f)
            c.drawRoundRect(r, n * 0.18f, n * 0.18f, Paint(ink).apply { color = 0xFF0E1116.toInt() })
            c.drawRoundRect(r, n * 0.18f, n * 0.18f, Paint(ink).apply { style = Paint.Style.STROKE; strokeWidth = n * 0.08f; color = 0xFFFFFFFF.toInt() })
            val tp = Paint(ink).apply { color = 0xFFFFFFFF.toInt(); textSize = n * 0.58f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
            c.drawText(t, n / 2, n / 2 - (tp.descent() + tp.ascent()) / 2, tp) }, density)) }
        DaVinciRouteStylesV21.FAMILY.forEachIndexed { hi, hue -> ('A'..'Z').forEach { L -> s.addImage("rk-init-$L-$hi", bmp(22f) { c, n ->
            // >= 16 dp badge + 3 dp dark ring, initial in dark text
            c.drawCircle(n / 2, n / 2, n / 2 - 0.5f, Paint(ink).apply { color = 0xFF0E1116.toInt() })
            c.drawCircle(n / 2, n / 2, n / 2 - 3 * density, Paint(ink).apply { color = android.graphics.Color.parseColor(hue) })
            val tp = Paint(ink).apply { color = 0xFF0E1116.toInt(); textSize = n * 0.5f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
            c.drawText(L.toString(), n / 2, n / 2 - (tp.descent() + tp.ascent()) / 2, tp) }) } }
    }
}
