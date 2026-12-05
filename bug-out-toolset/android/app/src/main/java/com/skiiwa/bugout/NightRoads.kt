package com.skiiwa.bugout

/**
 * 0.6.86 Da Vinci Night Ops roads brighter v1 (1b4ed722). Night Ops only; other themes untouched.
 * Road fills +28 HSL L keeping hue and class order, then raised until contrast vs bg >= 3:1 (local) / 4.5:1 (highway).
 * Casings stay the (darker) bg2. Street labels on roads: #121212 text on a halo of 90% road fill. No red added.
 */
object NightRoads {
    const val LIFT = 28.0; const val LOCAL_CR = 3.0; const val HWY_CR = 4.5; const val LABEL = "#121212"; const val HALO_A = 0.9
    fun hsl(hex: String): DoubleArray { val c = hex.removePrefix("#").take(6).chunked(2).map { it.toInt(16) / 255.0 }; val mx = c.max(); val mn = c.min(); val l = (mx + mn) / 2
        if (mx == mn) return doubleArrayOf(0.0, 0.0, l * 100); val d = mx - mn; val s = if (l > 0.5) d / (2 - mx - mn) else d / (mx + mn)
        val h = when (mx) { c[0] -> ((c[1] - c[2]) / d + (if (c[1] < c[2]) 6 else 0)); c[1] -> (c[2] - c[0]) / d + 2; else -> (c[0] - c[1]) / d + 4 } * 60
        return doubleArrayOf(h, s * 100, l * 100) }
    fun hex(h: Double, s: Double, l: Double): String { val S = s / 100; val L = l.coerceIn(0.0, 100.0) / 100
        val q = if (L < 0.5) L * (1 + S) else L + S - L * S; val p = 2 * L - q
        fun f(t0: Double): Int { var t = t0; if (t < 0) t += 1; if (t > 1) t -= 1
            val v = when { t < 1.0 / 6 -> p + (q - p) * 6 * t; t < 0.5 -> q; t < 2.0 / 3 -> p + (q - p) * (2.0 / 3 - t) * 6; else -> p }; return Math.round(v * 255).toInt().coerceIn(0, 255) }
        val k = h / 360; return "#%02X%02X%02X".format(f(k + 1.0 / 3), f(k), f(k - 1.0 / 3)) }
    fun lift(fill: String, bg: String, target: Double): String { val (h, s, l) = hsl(fill).let { Triple(it[0], it[1], it[2]) }
        var L = l + LIFT; var out = hex(h, s, L); while ((ThemeCheck.cr(out, bg) < target || ThemeCheck.cr(LABEL, out) < 4.5) && L < 95) { L += 1; out = hex(h, s, L) }; return out }
    /** (local, highway): highway stays the brighter class. */
    fun fills(road: String, road2: String, bg: String): Pair<String, String> { val loc = lift(road, bg, LOCAL_CR); var hwy = lift(road2, bg, HWY_CR)
        if (ThemeCheck.lum(hwy) <= ThemeCheck.lum(loc)) hwy = lift(loc, bg, HWY_CR).let { val x = hsl(it); hex(x[0], x[1], x[2] + 6) }
        return loc to hwy }
}
