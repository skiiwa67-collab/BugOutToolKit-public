package com.skiiwa.bugout

/**
 * 0.6.96 Item P (Saxon e6a §8 P1-P4): a hazard plate moves off the YOU dot keep-out instead of covering YOU.
 * Anchors are tried center, top, bottom, left, right, each kept inside the 16dp edge .. right stack (lo..hi);
 * the fallback is the edge anchor plus a vertical offset >= [FALLBACK_DP] away from YOU.
 * Plates stay allow-overlap + ignore-placement and are NOT added to the keep-out source, so a plate can never
 * make the YOU badge (me-label) or the MY PIN label (PinSide95, keep-out rects only) drop. Plate text and colours are untouched.
 */
object PlateYou {
    const val FALLBACK_DP = 30f
    val ORDER = listOf("center", "top", "bottom", "left", "right")
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float)
    data class Pick(val anchor: String, val offDp: Float)
    /** Box (px) of a plate of half width [hw] and height [h] whose MapLibre text-anchor [a] sits at ([x], [y]) shifted down by [dy] px. */
    fun box(a: String, x: Float, y: Float, hw: Float, h: Float, dy: Float = 0f): Box = when (a) {
        "top" -> Box(x - hw, y + dy, x + hw, y + dy + h)
        "bottom" -> Box(x - hw, y + dy - h, x + hw, y + dy)
        "left" -> Box(x, y + dy - h / 2, x + 2 * hw, y + dy + h / 2)
        "right" -> Box(x - 2 * hw, y + dy - h / 2, x, y + dy + h / 2)
        else -> Box(x - hw, y + dy - h / 2, x + hw, y + dy + h / 2) }
    /** True when [b] touches the circle of radius [r] around ([cx], [cy]). */
    fun hits(b: Box, cx: Float, cy: Float, r: Float): Boolean { val nx = cx.coerceIn(b.l, b.r); val ny = cy.coerceIn(b.t, b.b)
        return (nx - cx) * (nx - cx) + (ny - cy) * (ny - cy) < r * r }
    fun inside(b: Box, lo: Float, hi: Float) = b.l >= lo && b.r <= hi
    /** [you] = YOU dot centre (px) or null; [youR] = keep-out radius px; [dn] = density. */
    fun pick(x: Float, y: Float, hw: Float, h: Float, you: Pair<Float, Float>?, youR: Float, lo: Float, hi: Float, dn: Float): Pick {
        val edge = PlateEdge.anchor(x, hw, lo, hi)
        if (you == null) return Pick(edge, 0f)
        ORDER.firstOrNull { a -> val b = box(a, x, y, hw, h); inside(b, lo, hi) && !hits(b, you.first, you.second, youR) }?.let { return Pick(it, 0f) }
        val need = maxOf(FALLBACK_DP, (youR + h / 2) / dn + 4f)
        val up = y <= you.second   // plate point above (or level with) YOU -> push up, else down
        return Pick(edge, if (up) -need else need) }
}
