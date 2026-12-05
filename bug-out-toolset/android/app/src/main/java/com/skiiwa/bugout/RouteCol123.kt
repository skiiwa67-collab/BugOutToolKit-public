package com.skiiwa.bugout

/**
 * vc123 route colours (Da Vinci davinci-alt-routes-colours-v1-b d7e71c80, Saxon gate ac77caaf K.1-K.4).
 * One colour per route option and skin. The same hex goes on the map line, the card's 4dp edge and the dash icon (K.1).
 * Toll gold is a palette entry with its own dash [6, 1.5]; the router has no toll option today, so the gold is shown by the
 * "$ Tolls" chip when the Fastest route uses tolls. Amber #E69F00 stays tag-only (K.4): it is never a line colour here.
 */
object RouteCol123 {
    enum class Opt(val dash: List<Float>, val light: String, val dark: String, val night: String) {
        FASTEST(listOf(2f, 1.5f), "#007A4D", "#3DDC84", "#4FC08D"),
        TOLL(listOf(6f, 1.5f), "#9A7400", "#D4C04A", "#D9C040"),
        NO_TOLLS(listOf(1f, 1f), "#7800A8", "#B59CFF", "#A38BE0"),
        FEWER_TURNS(listOf(4f, 1.5f), "#00707A", "#4DD0D8", "#4FB8C0"),
        TRUCKER(listOf(3f, 1f, 1f, 1f), "#7A4A1E", "#D9A27A", "#B5835A") }

    fun of(k: Alt120.Kind): Opt = when (k) { Alt120.Kind.FASTEST -> Opt.FASTEST; Alt120.Kind.NO_TOLLS -> Opt.NO_TOLLS
        Alt120.Kind.FEWER_TURNS -> Opt.FEWER_TURNS; Alt120.Kind.TRUCKER -> Opt.TRUCKER }
    fun hex(o: Opt, f: Fam119.F): String = when (f) { Fam119.F.LIGHT -> o.light; Fam119.F.DARK -> o.dark; Fam119.F.NIGHT -> o.night }
    /** K.1: line, card edge and icon all read this one value. */
    fun line(k: Alt120.Kind, f: Fam119.F): String = hex(of(k), f)
    fun edge(k: Alt120.Kind, f: Fam119.F): String = line(k, f)
    fun icon(k: Alt120.Kind, f: Fam119.F): String = line(k, f)
    fun kindOf(key: String): Alt120.Kind? = Alt120.Kind.values().firstOrNull { it.key == key }

    /** 1dp casing either side: white on Light, black on Dark / Night Ops. */
    fun casing(f: Fam119.F): String = if (f == Fam119.F.LIGHT) "#FFFFFF" else "#000000"

    /** While a preview is drawn the other alternates drop to alpha 0.5; otherwise every alternate is alpha 1.0. */
    const val DIM_OTHERS = 0.5f
    fun alpha(pv: Boolean, anyPreview: Boolean): Float = if (anyPreview && !pv) DIM_OTHERS else 1f

    /** Widths at the reference zoom (16): alternates 4dp dashed, the previewed one solid 6dp (= the active core). Screen-space, so tilt never thins them. */
    const val ALT_DP = 4f; const val PREVIEW_DP = 6f; const val MIN_DASH_DP = 2f

    /** "$ Tolls" chip (16sp): Light #7A5C00 + white; Dark / Night Ops gold + #0D0904. */
    const val TOLL_CHIP = "\$ Tolls"
    data class Chip(val fill: Long, val text: Long)
    fun tollChip(f: Fam119.F): Chip = when (f) { Fam119.F.LIGHT -> Chip(0xFF7A5C00, 0xFFFFFFFF)
        Fam119.F.DARK -> Chip(0xFFD4C04A, 0xFF0D0904); Fam119.F.NIGHT -> Chip(0xFFD9C040, 0xFF0D0904) }

    /** Colours the route lines must stay clear of (K.1): amber (tags), pink (MY PIN, Dark) and the skin's MY PIN line. */
    const val AMBER = "#E69F00"; const val PINK = "#CC79A7"; const val NIGHT_TAN = "#D9B98C"
    fun reserved(f: Fam119.F): List<String> = listOf(AMBER, PINK, Idle119.color(f)).distinct()
}
