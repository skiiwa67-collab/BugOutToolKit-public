package com.skiiwa.bugout

/** vc139 (Skippy P2-4): the one way to call setStyle. Each call takes a new generation; only the newest call's OnStyleLoaded runs,
 *  so a theme swap racing a fail-fallback / starter import / download-complete restyle can never apply a replaced Style. */
class StyleGate139 {
    var gen = 0; private set
    /** Pure part, used by [swap] and tests: wraps [onLoaded] so it only fires while [g] is still current. */
    fun <T> guard(g: Int, onLoaded: (T) -> Unit): (T) -> Unit = { s -> if (g == gen) onLoaded(s) }
    fun next(): Int = ++gen
    fun swap(m: org.maplibre.android.maps.MapLibreMap, b: org.maplibre.android.maps.Style.Builder, onLoaded: org.maplibre.android.maps.Style.OnStyleLoaded) {
        val f = guard<org.maplibre.android.maps.Style>(next()) { onLoaded.onStyleLoaded(it) }; m.setStyle(b) { s -> f(s) } }
}

