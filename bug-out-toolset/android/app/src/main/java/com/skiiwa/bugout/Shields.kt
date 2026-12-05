package com.skiiwa.bugout

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import org.maplibre.android.maps.Style

/**
 * 0.6.58 (Chris 8:24): readable US route shields in our own styles (normal + dark). The sprite's generic shields were drawn with
 * light-gray text = unreadable. Standard colours: Interstate = blue shield, red top band, white numerals; US highway = white
 * shield, black outline, black numerals. Images "bo-shield-i-N" / "bo-shield-us-N" (N = numeral count 1..5) are drawn here;
 * the styles' roads_shields layer picks them by network (US:I / US:US) and colours the text to match.
 */
object Shields {
    const val I_BLUE = "#003F87"; const val I_RED = "#AF1E2D"; const val I_TEXT = "#FFFFFF"
    const val US_FILL = "#FFFFFF"; const val US_LINE = "#000000"; const val US_TEXT = "#000000"
    const val H_DP = 22f
    fun wDp(chars: Int) = 14f + 7f * chars.coerceIn(1, 5)
    fun key(interstate: Boolean, chars: Int) = (if (interstate) "bo-shield-i-" else "bo-shield-us-") + chars
    private fun c(h: String) = android.graphics.Color.parseColor(h)
    /** 0.6.63 (v1.7 route_shield): [th] = themed spec (Night Ops: dim face, band drawn as a line, no blue/red); null = MUTCD art. */
    fun interstate(d: Float, chars: Int, th: AppTheme.ShieldSpec? = null): Bitmap {
        val w = wDp(chars) * d; val h = H_DP * d; val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888); val cv = Canvas(b)
        val p = Path().apply { moveTo(0.5f, 0.12f * h); quadTo(w / 2, 0f, w - 0.5f, 0.12f * h); lineTo(w - 0.5f, 0.5f * h)
            quadTo(w - 0.5f, 0.85f * h, w / 2, h - 0.5f); quadTo(0.5f, 0.85f * h, 0.5f, 0.5f * h); close() }
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(th?.bg ?: I_BLUE) })
        if (th == null) { cv.save(); cv.clipPath(p); cv.drawRect(0f, 0f, w, 0.3f * h, Paint().apply { color = c(I_RED) }); cv.restore() }
        else { cv.save(); cv.clipPath(p); cv.drawLine(0f, 0.3f * h, w, 0.3f * h, Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = d; color = c(th.border) }); cv.restore() }
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (th?.borderDp ?: 1f) * d; color = c(th?.border ?: I_TEXT) })
        return b }
    fun usHighway(d: Float, chars: Int, th: AppTheme.ShieldSpec? = null): Bitmap {
        val w = wDp(chars) * d; val h = H_DP * d; val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888); val cv = Canvas(b)
        val i = d; val p = Path().apply { moveTo(i, i); lineTo(w - i, i); lineTo(w - i, 0.55f * h); quadTo(w - i, 0.9f * h, w / 2, h - i)
            quadTo(i, 0.9f * h, i, 0.55f * h); close() }
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(th?.bg ?: US_FILL) })
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (th?.borderDp ?: 1.5f) * d; color = c(th?.border ?: US_LINE) })
        return b }
    /** Night Ops ("themed") draws from route_shield; every other theme keeps the MUTCD art plus a keyline in its route_shield border. */
    fun addImages(s: Style, d: Float, sh: AppTheme.Shield? = Themes.current?.shield) { val themed = sh?.style == "themed"
        for (n in 1..5) {
            val i = interstate(d, n, if (themed) sh!!.interstate else null); val u = usHighway(d, n, if (themed) sh!!.usState else null)
            s.addImage(key(true, n), if (themed) i else Outline.keyline(i, d, sh?.keyline ?: sh?.interstate?.border ?: Outline.casing()))
            s.addImage(key(false, n), if (themed) u else Outline.keyline(u, d, sh?.keyline ?: sh?.usState?.border ?: Outline.casing())) } }
}
