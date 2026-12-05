package com.skiiwa.bugout

/**
 * 0.6.97 HOME marker v1-c-c (Da Vinci; Saxon gate A2/A3; Chris hearted r9.2-e-d 2:45-2:47 PM CT): where the HOME square, its leader
 * and its distance chip go, in screen px. Pure, so it is unit tested (AT-H1a, AT-H4).
 *  - The drawn square is never closer than 40dp to YOU: inside that, it is pushed out to 40dp along YOU→HOME (upper-left when at
 *    home or on top of YOU), turning ±45° then ±90° when that spot is in the 16dp edge inset or a KeepOut. A leader joins it to the true dot.
 *  - The chip: away from YOU, level with the square; else above, then below, aligned to the square's far edge; else toward YOU;
 *    else hidden. Never in the 22dp YOU keep-out, a KeepOut or the 16dp inset.
 *  - HOME's true point off screen = HOME hides (null), like the hazard plates.
 */
object HomeLayout {
    const val PUSH_DP = MapLabelKit.YOU_LABEL_GAP_DP; const val SQ_DP = 22f; const val CHIP_H_DP = 24f; const val CHIP_GAP_DP = 4f
    const val CHIP_PAD_DP = 8f; const val CHIP_SP = 16f; const val LEADER_DP = 1.5f; const val TRUE_DOT_DP = 3f
    /** One "at home" definition: true distance from YOU's drawn fix to HOME under 0.1 mi. */
    const val HERE_MI = 0.1
    data class P(val x: Float, val y: Float)
    data class Out(val icon: P, val pushed: Boolean, val chip: PinTap.R?)

    fun here(km: Double) = km * Us.MI_PER_KM < HERE_MI
    /** "HOME · " + Us.dist(km) (follows the unit setting), "HOME · here" under HERE_MI, plain "HOME" with no fix. */
    fun text(km: Double?): String = when { km == null -> "HOME"; here(km) -> "HOME · here"; else -> "HOME · " + Us.dist(km) }

    /** vc141 (Chris): no "HOME · here" text at home; the home icon marker stays. */
    fun chip(km: Double?) = km == null || !here(km)
    private fun PinTap.R.inside(w: Float, h: Float, e: Float) = l >= e && t >= e && r <= w - e && b <= h - e
    fun square(c: P, dn: Float): PinTap.R { val s = SQ_DP * dn / 2; return PinTap.R(c.x - s, c.y - s, c.x + s, c.y + s) }

    fun place(you: P?, home: P, here: Boolean, keepOuts: List<PinTap.R>, w: Float, h: Float, dn: Float, chipW: Float, chipH: Float = CHIP_H_DP * dn): Out? {
        if (home.x < 0 || home.y < 0 || home.x > w || home.y > h) return null
        val e = MapLabelKit.EDGE_INSET_DP * dn; val gap = PUSH_DP * dn
        var icon = home; var pushed = false
        if (you != null) { val dx = (home.x - you.x).toDouble(); val dy = (home.y - you.y).toDouble(); val d = Math.hypot(dx, dy)
            if (d < gap) {
                val base = if (here || d < dn) Math.atan2(-1.0, -1.0) else Math.atan2(dy, dx)
                val cands = listOf(0.0, 45.0, -45.0, 90.0, -90.0).map { base + Math.toRadians(it) }
                    .map { a -> P(you.x + (gap * Math.cos(a)).toFloat(), you.y + (gap * Math.sin(a)).toFloat()) }
                icon = cands.firstOrNull { c -> val s = square(c, dn); s.inside(w, h, e) && keepOuts.none { it.hits(s) } } ?: cands[0]; pushed = true } }
        val sq = square(icon, dn); val g = CHIP_GAP_DP * dn
        val left = you != null && icon.x <= you.x   // HOME left of YOU: the chip goes left, right-aligned above/below
        val youK = you?.let { val k = MapLabelKit.YOU_KEEPOUT_DP * dn; PinTap.R(it.x - k, it.y - k, it.x + k, it.y + k) }
        fun side(l: Boolean) = if (l) PinTap.R(sq.l - g - chipW, icon.y - chipH / 2, sq.l - g, icon.y + chipH / 2) else PinTap.R(sq.r + g, icon.y - chipH / 2, sq.r + g + chipW, icon.y + chipH / 2)
        fun vert(top: Float) = if (left) PinTap.R(sq.r - chipW, top, sq.r, top + chipH) else PinTap.R(sq.l, top, sq.l + chipW, top + chipH)
        val chip = listOf(side(left), vert(sq.t - g - chipH), vert(sq.b + g), side(!left))
            .firstOrNull { c -> c.inside(w, h, e) && keepOuts.none { it.hits(c) } && youK?.hits(c) != true && !c.hits(sq) }
        return Out(icon, pushed, chip)
    }

    /** Per-theme colours (MF-H2): square fill, roof + keyline, chip background / text / border. */
    data class Look(val fill: String, val glyph: String, val chipBg: String, val chipFg: String, val chipBorder: String?)
    const val INK = "#0B0D12"; const val WHITE = "#FFFFFF"
    val LIGHT = Look(INK, WHITE, INK, WHITE, null); val DARK = Look(WHITE, INK, WHITE, INK, null)
    val NIGHT_OPS = Look("#B5762A", "#0A0703", "#0D0904", "#B5762A", "#B5762A")   // no white anywhere in Night Ops
    fun look(t: AppTheme?): Look {
        if (t == null) return DARK
        if (ThemeMap.nightOps(t)) return NIGHT_OPS
        if (t.id == "stock_light") return LIGHT
        val maps = listOf("bg", "bg2", "water").mapNotNull { t.c[it] }
        val f = t.pin.fill; val k = t.pin.keyline
        if (runCatching { maps.all { ThemeCheck.cr(f, it) >= 3.0 } && ThemeCheck.cr(f, k) >= 4.5 }.getOrDefault(false)) return Look(f, k, f, k, null)
        val lightMap = runCatching { maps.firstOrNull()?.let { ThemeCheck.lum(it) > 0.18 } }.getOrNull() ?: false
        return if (lightMap) LIGHT else DARK
    }
}
