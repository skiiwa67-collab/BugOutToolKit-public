package com.skiiwa.bugout

/** vc126c item 8c (Chris: "traffic red buried"): the traffic raster draws above the route casing and fill (layer order only).
 *  Routes sit just under the first base-map label layer, so inserting traffic under that same label layer puts it above them. */
object TrafficOrder127 {
    fun anchor(layers: List<Pair<String, Boolean>>): String? = layers.firstOrNull { it.second }?.first
}
