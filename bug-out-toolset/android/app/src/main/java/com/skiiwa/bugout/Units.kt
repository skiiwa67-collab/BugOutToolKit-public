package com.skiiwa.bugout

/** US customary display everywhere. Canonical internal values stay metric (km, km/h). */
object Us {
    const val FT_PER_KM = 3280.84; const val MI_PER_KM = 0.621371
    /** THE unit toggle (Settings → General). false = Miles/feet, mph, °F (default); true = Kilometers/meters, km/h, °C. Snapshot state so the UI recomposes. */
    private val metricState = androidx.compose.runtime.mutableStateOf(false)
    var metric: Boolean get() = metricState.value; set(v) { metricState.value = v }
    /** Every distance in the app goes through here. */
    fun dist(km: Double): String = if (metric) { if (km < 0.3) "%,.0f m".format(km * 1000) else "%.1f km".format(km) }
        else { val mi = km * MI_PER_KM; if (mi < 0.19) "%,.0f ft".format(km * FT_PER_KM) else "%.1f mi".format(mi) }
    /** 0.6.76 HUD: feet only under 0.1 mi (spec), else miles; metric same as dist. */
    fun distHud(km: Double): String = if (metric) dist(km) else { val mi = km * MI_PER_KM; if (mi < 0.1) "%,.0f ft".format(km * FT_PER_KM) else "%.1f mi".format(mi) }
    /** Approximate distance from miles: "~75 mi" / "~121 km"; one decimal under 1. Incident radii. */
    fun approxMi(mi: Double): String { val v = if (metric) mi / MI_PER_KM else mi; val u = if (metric) "km" else "mi"
        return "~" + (if (v < 1) "%.1f".format(java.util.Locale.US, v) else "%.0f".format(java.util.Locale.US, v)) + " " + u }
    /** Spoken form for contentDescription: "75 mile" / "121 kilometer". */
    fun spokenMi(mi: Double): String { val v = if (metric) mi / MI_PER_KM else mi
        return (if (v < 1) "%.1f".format(java.util.Locale.US, v) else "%.0f".format(java.util.Locale.US, v)) + if (metric) " kilometer" else " mile" }
    /** 0.6.89 #7: truck profile dims (height ft+in · weight lb · length ft, or m · kg · m when metric). */
    fun truckDims(heightFt: Double, weightLb: Double, lengthFt: Double): String = if (metric)
        String.format(java.util.Locale.US, "%.2f m · %,d kg · %.1f m", heightFt * 0.3048, Math.round(weightLb * 0.45359237), lengthFt * 0.3048)
        else { val inch = Math.round(heightFt * 12).toInt(); String.format(java.util.Locale.US, "%d ft %d in · %,d lb · %d ft", inch / 12, inch % 12, Math.round(weightLb), Math.round(lengthFt)) }
    val speedUnit get() = if (metric) "km/h" else "mph"
    fun speed(kmh: Double) = if (metric) "%.0f km/h".format(kmh) else "%.0f mph".format(kmh * MI_PER_KM)
    fun temp(c: Double) = if (metric) "%.0f °C".format(c) else "%.0f °F".format(c * 9 / 5 + 32)
    /** Map scale bar label for a length in meters. */
    fun scale(meters: Double) = dist(meters / 1000)
    /** 0.6.67 travel history (S4-1): always mi, ft under 0.1 mi, never km. */
    fun miFt(meters: Int): String { val mi = meters / 1609.344; return if (mi < 0.1) "${kotlin.math.round(meters * 3.28084).toInt()} ft" else "%.1f mi".format(java.util.Locale.US, mi) }
    /** Valhalla directions units, so turn instructions match the toggle. */
    val engineUnits get() = if (metric) "kilometers" else "miles"
    const val UNITS_LABEL_US = "Miles/feet"; const val UNITS_LABEL_METRIC = "Kilometers/meters"
    private fun n(v: Double) = if (v >= 10) "%.0f".format(v) else "%.2f".format(v).trimEnd('0').trimEnd('.')
    private val R = Regex("""(?i)(?:(\d+(?:\.\d+)?)\s*)?(?<![A-Za-z])(liters?|litres?|l|milliliters?|millilitres?|ml|kilograms?|kgs?|grams?|g|kilometers?|kilometres?|km|meters?|metres?|m|centimeters?|cm|°\s*c|degrees? c(?:elsius)?|celsius)\b""")
    /** Convert metric amounts in free text (typed or dictated) to US customary on entry. */
    fun convertText(t: String): String = if (metric) t else R.replace(t) { mr ->
        val num = mr.groupValues[1]; val u = mr.groupValues[2].lowercase().replace(" ", "")
        val bare = num.isEmpty()
        if (bare && u in setOf("l", "g", "m", "km", "cm", "ml", "kg", "kgs")) return@replace mr.value   // lone letters: leave
        val v = num.toDoubleOrNull() ?: 1.0
        when {
            u.startsWith("lit") || u == "l" -> { val qt = v * 1.05669; val gal = v * 0.264172
                if (gal >= 1) "${n(gal)} gal" else "${n(qt)} qt (${n(gal)} gal)" }
            u.startsWith("milli") || u == "ml" -> "${n(v * 0.033814)} fl oz"
            u.startsWith("kilog") || u.startsWith("kg") -> "${n(v * 2.20462)} lb"
            u.startsWith("gram") || u == "g" -> "${n(v * 0.035274)} oz"
            u.startsWith("kilom") || u == "km" -> dist(v)
            u.startsWith("centi") || u == "cm" -> "${n(v * 0.393701)} in"
            u.startsWith("met") || u == "m" -> "${n(v * 3.28084)} ft"
            else -> "${"%.1f".format(v * 9 / 5 + 32).removeSuffix(".0")} °F"
        }
    }
}
