package com.skiiwa.bugout

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint

/** 0.6.59 outline system (functional-locked.json): route casing +2dp per side, 2dp label halo in the map bg colour,
 *  1dp keyline on icons / shields / YOU. Flat colours only (no blur, no RenderEffect); on at every zoom and in low power. */
object Outline {
    const val CASING_PER_SIDE_DP = 2f
    const val CASING_EXTRA_DP = CASING_PER_SIDE_DP * 2
    const val HALO_DP = 2f
    const val KEYLINE_DP = 1f
    /** Debug-only timing comparison switch (`--ez outlinesOff true`); release never sets it. */
    @Volatile var debugOff = false
    val on get() = !debugOff
    fun casing(): String = Themes.current?.casing ?: Themes.CASING_DARK_FALLBACK
    /** Flat 1dp keyline: the icon's silhouette stamped in [color] at 8 offsets, the icon on top. Bitmap grows by 1dp per side. */
    fun keyline(src: Bitmap, density: Float, color: String = casing()): Bitmap {
        if (!on) return src
        val k = (KEYLINE_DP * density).coerceAtLeast(1f); val pad = kotlin.math.ceil(k).toInt()
        val out = Bitmap.createBitmap(src.width + 2 * pad, src.height + 2 * pad, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val mask = src.extractAlpha(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.parseColor(color) }
        val dg = k * 0.7071f
        listOf(k to 0f, -k to 0f, 0f to k, 0f to -k, dg to dg, -dg to dg, dg to -dg, -dg to -dg).forEach { (x, y) -> c.drawBitmap(mask, pad + x, pad + y, p) }
        c.drawBitmap(src, pad.toFloat(), pad.toFloat(), null); mask.recycle(); return out }
}
