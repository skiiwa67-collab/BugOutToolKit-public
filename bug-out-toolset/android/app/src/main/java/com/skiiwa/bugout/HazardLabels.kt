package com.skiiwa.bugout

/**
 * 0.6.93 hazard labels (Da Vinci GUI grouping v1.2 §1 + Saxon gate v1.2 S1-S3). Pure (no Android), so every number is unit-tested.
 *  - Below [hazLabelOnZoom] each hazard is the ⚠ icon only (24dp, never text-fit, S1); overlaps merge into "⚠ N" at 16·fs.
 *  - The amber plate fades in from [hazLabelOnZoom] (opacity 0) to [hazLabelFullZoom] (1), then grows 12·fs at z13 → 16·fs at z17.
 *    fs = the phone's font scale (MapLibre textSize ignores it), re-applied on configuration change.
 *  - Official Warnings, lethal hazards and hazards on the route ahead (within [hazOnRouteM] of the remaining route) are "priority":
 *    an unclustered source, 16·fs at every zoom, drawn above the plates and below the YOU puck (S2).
 *  - The plate text stays "⚠ " + name (+ age) (S3). Only when the widest word can't fit the width cap at 12·fs does it switch to the
 *    hazard type's short form, derived from the name by a fixed keyword table ([typeOf]); nothing is invented.
 */
object HazardLabels {
    var hazLabelOnZoom = 13.0; set(v) { field = v; Tunables.warnRange("hazLabelOnZoom", v, 11.0, 15.0) }
    var hazLabelFullZoom = 13.5; set(v) { field = v; Tunables.warnRange("hazLabelFullZoom", v, 11.0, 16.0) }
    var hazOnRouteM = 100.0; set(v) { field = v; Tunables.warnRange("hazOnRouteM", v, 30.0, 300.0) }
    const val SIZE_ON_SP = 12f; const val SIZE_FULL_SP = 16f; const val SIZE_ZOOM_LO = 13.0; const val SIZE_ZOOM_HI = 17.0
    const val ICON_DP = 24f; const val CAP_MAX_DP = 320f; const val CAP_FRAC = 0.40f; const val WRAP_SLACK = 0.97f; const val WORD_PAD = 1.1f
    const val MAX_LINES = 2; const val SZ_CAP_MAX = 1000f

    /** Plate width cap (§1d): min(320dp, 0.40 × map width). */
    fun capDp(mapWidthDp: Float) = minOf(CAP_MAX_DP, CAP_FRAC * mapWidthDp)
    private fun lerp(z: Double, z0: Double, z1: Double, a: Float, b: Float): Float =
        if (z <= z0) a else if (z >= z1) b else (a + (b - a) * ((z - z0) / (z1 - z0))).toFloat()
    /** What MapLibre draws for the plate textSize expression at [zoom] (interpolate clamps outside its stops). */
    fun sizeAt(zoom: Double, fs: Float, szCap: Float = Float.MAX_VALUE) =
        lerp(zoom, SIZE_ZOOM_LO, SIZE_ZOOM_HI, minOf(SIZE_ON_SP * fs, szCap), minOf(SIZE_FULL_SP * fs, szCap))
    fun prioritySize(fs: Float, szCap: Float = Float.MAX_VALUE) = minOf(SIZE_FULL_SP * fs, szCap)
    fun clusterSize(fs: Float) = SIZE_FULL_SP * fs
    /** Plate icon/text opacity at [zoom] (the layer's minZoom is [hazLabelOnZoom], so nothing is drawn below it). */
    fun opacityAt(zoom: Double) = if (zoom < hazLabelOnZoom) 0f else lerp(zoom, hazLabelOnZoom, hazLabelFullZoom, 0f, 1f)
    /** textMaxWidth (ems) stops so the wrap width stays ≤ capDp at both size stops (0.97 covers the chord error of 1/size). */
    fun maxWidthEmLo(fs: Float, capDp: Float) = WRAP_SLACK * capDp / (SIZE_ON_SP * fs)
    fun maxWidthEmHi(fs: Float, capDp: Float) = WRAP_SLACK * capDp / (SIZE_FULL_SP * fs)

    /** Conservative advance widths (ems) for Noto Sans Regular, the map label font. Rounded up so a fit here fits on the map. */
    fun charEm(c: Char): Float = when {
        c == ' ' -> 0.26f; c == '⚠' -> 1.0f; c in "ijlI.,:;'!|·" -> 0.30f; c in "frt()-/" -> 0.40f
        c in "mwMW" -> 0.92f; c.isUpperCase() -> 0.72f; c.isDigit() -> 0.58f; c.isLowerCase() -> 0.60f; else -> 0.70f }
    fun emWidth(s: String) = s.fold(0f) { a, c -> a + charEm(c) }
    fun widestWordEm(s: String) = s.split(' ').filter { it.isNotEmpty() }.maxOfOrNull(::emWidth) ?: 0f
    /** §1d: the largest text size (sp) at which the widest word (+10%) still fits the cap; MapLibre never breaks inside a word. */
    fun szCap(label: String, capDp: Float): Float { val w = widestWordEm(label) * WORD_PAD; return if (w <= 0f) Float.MAX_VALUE else capDp / w }

    /** Hazard type short forms (§1d fixed table): first keyword match on the lowercased name wins. */
    val SHORT_FORMS: List<Pair<List<String>, String>> = listOf(
        listOf("construction", "road work", "roadwork") to "Road work",
        listOf("low bridge", "clearance") to "Low bridge",
        listOf("bridge") to "Bridge out",
        listOf("debris") to "Debris",
        listOf("flood", "water over") to "Flooding",
        listOf("crash", "accident", "wreck", "collision") to "Crash",
        listOf("closed", "closure", "no-go", "nogo") to "Road closed",
        listOf("fire", "smoke") to "Fire",
        listOf("riot", "unrest", "protest") to "Unrest",
        listOf("tornado") to "Tornado",
        listOf("storm", "hail", "wind") to "Storm",
        listOf("power line", "powerline", "wires") to "Lines down",
        listOf("gas", "hazmat", "chemical", "spill") to "Hazmat",
        listOf("ice", "icy", "snow") to "Ice",
        listOf("damage", "damaged", "down", "out") to "Damage")
    const val SHORT_DEFAULT = "Hazard"
    /** The hazard type's short form, from the name only (no invented field). Unknown types fall back to "Hazard". */
    fun typeOf(name: String): String { val n = name.lowercase()
        return SHORT_FORMS.firstOrNull { (keys, _) -> keys.any { k -> Regex("(^|[^a-z])" + Regex.escape(k) + "($|[^a-z])").containsMatchIn(n) } }?.second ?: SHORT_DEFAULT }

    data class Plate(val label: String, val szCap: Float, val short: Boolean)
    /** The plate for one hazard: "⚠ " + name (before " (") + age, or the type short form when a word can't fit at 12·fs. */
    fun plate(name: String, age: String, fs: Float, capDp: Float): Plate {
        val full = "⚠ " + name.substringBefore(" (") + age; val cap = szCap(full, capDp)
        if (cap >= SIZE_ON_SP * fs) return Plate(full, cap, false)
        val s = "⚠ " + typeOf(name) + age; return Plate(s, szCap(s, capDp), true) }
    /** True when [label] wraps into ≤ [MAX_LINES] lines of [capDp] at [sizeSp] (greedy, spaces only). */
    fun fitsLines(label: String, sizeSp: Float, capDp: Float): Boolean {
        val maxEm = WRAP_SLACK * capDp / sizeSp; var lines = 1; var cur = 0f
        for (w in label.split(' ').filter { it.isNotEmpty() }) { val ew = emWidth(w); if (ew > maxEm) return false
            val add = if (cur == 0f) ew else cur + charEm(' ') + ew
            if (add <= maxEm) cur = add else { lines++; cur = ew } }
        return lines <= MAX_LINES }

    /** §1c: official Warning/Emergency (by its label word), lethal, or within [hazOnRouteM] of the route ahead of [me]. */
    fun isPriority(h: Hazard, routeAhead: List<LatLon>?): Boolean =
        h.lethal || AlertLabel.of(null, h.name.substringBefore(" (").trim(), null).rank >= AlertLabel.WARNING.rank ||
            (routeAhead != null && routeAhead.size >= 2 && RouteAhead.distM(h.at, routeAhead) <= hazOnRouteM)
}
