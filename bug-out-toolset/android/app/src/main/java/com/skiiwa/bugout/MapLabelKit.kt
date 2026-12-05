package com.skiiwa.bugout

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.maplibre.android.maps.ImageContent
import org.maplibre.android.maps.ImageStretches
import org.maplibre.android.maps.Style
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot

/**
 * 0.6.61 map-label rules (Da Vinci REVIEW-0.6.60 F1/F3, v1.5 tokens):
 *  - priority: YOU marker > hazard icon/label > YOU label > MY PIN/pins > place labels > road labels;
 *  - YOU keep-out: YOU_KEEPOUT_DP = 22dp around the dot (dot + 18dp halo sit inside it); nothing else draws inside it (0.6.97: was "22 + 8 = 30dp");
 *  - every floating chip/button gets a keep-out = its bounds + 8dp; 16dp safe inset along the left/right viewport edges;
 *  - hazard map labels use the LOCKED amber style (functional-locked.json hazard_label) with the ⚠ triangle, never red boxes;
 *    overlapping hazards merge into one "⚠ N" badge (48dp tap) that opens a list.
 * Keep-outs are invisible collision icons (allow-overlap, not ignore-placement) in the top symbol layer, so MapLibre's own
 * collision pass moves/hides lower-priority labels.
 */
object MapLabelKit {
    const val YOU_KEEPOUT_DP = 22f; const val CHIP_PAD_DP = 8f; const val EDGE_INSET_DP = 16f
    /** Text edge 40dp out; the box adds its 6dp content inset, so the box edge sits 34dp out, clear of the 30dp YOU keep-out. */
    const val YOU_LABEL_GAP_DP = 40f; const val YOU_LABEL_SP = 14f; const val YOU_LABEL_MAX_DP = 160f; const val YOU_LABEL_MAX_CHARS = 40
    const val HAZARD_TAP_DP = 48f; const val HAZARD_CLUSTER_RADIUS = 40
    /** YOU label anchors: right of the marker first, then flipped left, then above/below (F1). */
    /** 0.6.62 root cause of the missing zoomed-out YOU label: the at-home label is long ("YOU · <home>", 2-3 lines). Near the
     *  left edge only the "left" anchor (label to the right) is legal, and the merged "⚠ N" badge sat there, so every anchor failed.
     *  Corner anchors fix that, but one radial offset puts corners only 28dp out per axis, inside the 30dp YOU clear zone, so each
     *  anchor gets its own x/y offset (text-variable-anchor-offset): sides 40dp out, corners 40dp out on both axes. */
    val YOU_ANCHORS = arrayOf("left", "right", "bottom", "top", "top-left", "bottom-left", "top-right", "bottom-right")
    fun youAnchorOffsets(): Array<Any> { val g = youRadialEm()
        val o = mapOf("left" to (g to 0f), "right" to (-g to 0f), "bottom" to (0f to -g), "top" to (0f to g),
            "top-left" to (g to g), "bottom-left" to (g to -g), "top-right" to (-g to g), "bottom-right" to (-g to -g))
        return YOU_ANCHORS.flatMap { a -> o.getValue(a).let { (x, y) -> listOf<Any>(a, arrayOf(x, y)) } }.toTypedArray() }
    fun youRadialEm() = YOU_LABEL_GAP_DP / YOU_LABEL_SP
    fun youMaxWidthEm() = YOU_LABEL_MAX_DP / YOU_LABEL_SP
    fun hazardBadge(n: Int) = "⚠ $n"

    private fun c(h: String) = android.graphics.Color.parseColor(h)
    /** Stretchable rounded box (fill + border) for icon-text-fit label backgrounds. */
    fun box(fill: String, border: String, borderDp: Float, density: Float): Bitmap {
        val s = (24 * density).toInt(); val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val bw = borderDp * density; val r = 4 * density
        val rect = RectF(bw / 2, bw / 2, s - bw / 2, s - bw / 2)
        cv.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(fill) })
        if (bw > 0) cv.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = bw; color = c(border) })
        return b }
    fun addBox(st: Style, name: String, fill: String, border: String, borderDp: Float, density: Float) {
        val b = box(fill, border, borderDp, density); val e = 6 * density; val w = b.width.toFloat()
        st.addImage(name, b, listOf(ImageStretches(e, w - e)), listOf(ImageStretches(e, w - e)), ImageContent(e, e, w - e, w - e)) }
    /** MY PIN teardrop in the theme's map_pin fill with its keyline (Night Ops: umber on near-black). */
    fun pin(fill: String, keyline: String, density: Float): Bitmap {
        val px = (40 * density).toInt(); val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val k = 1.5f * density
        val w = px.toFloat(); val cx = w / 2; val r = w * 0.28f; val cy = w * 0.36f
        val p = Path().apply { moveTo(cx, w - k); cubicTo(cx - r * 0.4f, w * 0.75f, cx - r * 1.05f, cy + r * 0.75f, cx - r, cy)
            arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f); cubicTo(cx + r * 1.05f, cy + r * 0.75f, cx + r * 0.4f, w * 0.75f, cx, w - k); close() }
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(fill) })
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = k; color = c(keyline) })
        cv.drawCircle(cx, cy, r * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(keyline) })
        return b }
    /** 0.6.93 (grouping v1.2 §1b, S1): the icon-only hazard mark below z13: a 24dp locked amber hz-box with a ⚠ triangle, no text-fit. */
    fun hazardIcon(fill: String, border: String, fg: String, borderDp: Float, density: Float): Bitmap {
        val b = box(fill, border, borderDp, density); val cv = Canvas(b); val s = b.width.toFloat(); val m = 5 * density
        val tri = Path().apply { moveTo(s / 2, m); lineTo(s - m, s - m); lineTo(m, s - m); close() }
        cv.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(fg) })
        val bang = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(fill); strokeWidth = 1.6f * density; strokeCap = Paint.Cap.ROUND }
        cv.drawLine(s / 2, s * 0.42f, s / 2, s * 0.62f, bang); cv.drawPoint(s / 2, s - m - 2.2f * density, bang)
        return b }
    /** Transparent collision block of the given pixel size. */
    /** 0.6.97 HOME v1-c-c: 22dp rounded square (r3) in the theme fill, 1dp keyline and a roof glyph in the glyph colour. */
    fun homeSquare(fill: String, glyph: String, density: Float): Bitmap {
        val px = (HomeLayout.SQ_DP * density).toInt(); val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val w = px.toFloat(); val k = 1f * density
        val r = 3 * density; val o = RectF(0f, 0f, w, w); val i = RectF(k, k, w - k, w - k)
        cv.drawRoundRect(o, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(glyph) })
        cv.drawRoundRect(i, r - k / 2, r - k / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(fill) })
        val cx = w / 2; val u = w / 22f
        val roof = Path().apply { moveTo(cx, 4.5f * u); lineTo(cx + 7f * u, 11f * u); lineTo(cx + 4.5f * u, 11f * u); lineTo(cx + 4.5f * u, 17f * u)
            lineTo(cx - 4.5f * u, 17f * u); lineTo(cx - 4.5f * u, 11f * u); lineTo(cx - 7f * u, 11f * u); close() }
        cv.drawPath(roof, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(glyph); style = Paint.Style.FILL })
        return b }
    /** 0.6.97 HOME v1-c-c: distance chip, 16sp bold (x font scale), 8dp side padding, >= 24dp tall, optional 1dp border. */
    fun homeChip(text: String, bg: String, fg: String, border: String?, density: Float, fontScale: Float): Bitmap {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(fg); textSize = HomeLayout.CHIP_SP * fontScale * density; typeface = android.graphics.Typeface.DEFAULT_BOLD }
        val fm = p.fontMetrics; val th = fm.descent - fm.ascent; val pad = HomeLayout.CHIP_PAD_DP * density
        val w = (p.measureText(text) + 2 * pad).toInt().coerceAtLeast(1); val h = maxOf(HomeLayout.CHIP_H_DP * density, th + 8 * density).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val r = 4 * density; val bw = if (border != null) density else 0f
        val rect = RectF(bw / 2, bw / 2, w - bw / 2, h - bw / 2)
        cv.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(bg) })
        if (border != null) cv.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = bw; color = c(border) })
        cv.drawText(text, pad, h / 2f - (fm.ascent + fm.descent) / 2, p)
        return b }
    fun block(wPx: Int, hPx: Int): Bitmap = Bitmap.createBitmap(wPx.coerceAtLeast(1), hPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
}

/** Screen keep-out rects (root px) reported by the floating Compose chips/buttons via onGloballyPositioned. */
object KeepOut {
    /** 0.6.75 (Skippy F1): mid-move keep-out refresh at most 4 Hz; skip moves under 2 px / tiny zoom-turn-tilt. */
    const val MOVE_MS = 250L
    fun tiny(z0: Double, z1: Double, b0: Double, b1: Double, t0: Double, t1: Double, px: Double) =
        px < 2.0 && Math.abs(z1 - z0) < 0.01 && Math.abs(b1 - b0) < 0.5 && Math.abs(t1 - t0) < 0.5
    val rects = androidx.compose.runtime.mutableStateMapOf<String, android.graphics.RectF>()
    fun set(key: String, r: androidx.compose.ui.geometry.Rect?, density: Float) {
        if (r == null || r.width <= 0f) { rects.remove(key); return }
        val p = MapLabelKit.CHIP_PAD_DP * density
        val n = android.graphics.RectF(r.left - p, r.top - p, r.right + p, r.bottom + p); if (rects[key] != n) rects[key] = n }
    fun clear(key: String) { rects.remove(key) }
    /** All rects incl. the 16dp left/right edge strips of a [w]×[h] px viewport. */
    fun all(w: Int, h: Int, density: Float): Map<String, android.graphics.RectF> { val e = MapLabelKit.EDGE_INSET_DP * density
        return rects.toMap() + mapOf("edge-l" to android.graphics.RectF(0f, 0f, e, h.toFloat()), "edge-r" to android.graphics.RectF(w - e, 0f, w.toFloat(), h.toFloat())) }
}

/** Reports this element's bounds as a map keep-out while it is on screen. */
@androidx.compose.runtime.Composable
fun androidx.compose.ui.Modifier.keepOut(key: String): androidx.compose.ui.Modifier {
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    androidx.compose.runtime.DisposableEffect(key) { onDispose { KeepOut.clear(key) } }
    return this.then(androidx.compose.ui.Modifier.onGloballyPositioned { KeepOut.set(key, it.boundsInRoot(), d) })
}
