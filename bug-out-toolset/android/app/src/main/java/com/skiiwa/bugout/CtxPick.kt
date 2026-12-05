package com.skiiwa.bugout

import org.maplibre.geojson.Feature

/** 0.6.97 MF4 (Chris, 2:37 PM CT: "Hide the Home-to-Work route until I pick it"): context routes (Home-Work/Office/Job/School,
 *  Home-Bank, ...) draw nothing until the user picks one in Layers › Routes (vc113; was the map legend). The picked route draws exactly as before
 *  (same rid, same RouteLayers.features, same selected styling). Tapping it again, or empty map, un-picks it. */
object CtxPick {
    private fun drawable(ctx: List<Ov>) = ctx.filter { it.path.size > 1 }
    /** Legend rows (rid, colour, label) so a hidden context route can still be picked. */
    fun rows(ctx: List<Ov>): List<Triple<String, String, String>> =
        drawable(ctx).mapIndexed { i, o -> o.style().let { st -> Triple(RouteLayers.rid(st, "$i"), st.color, o.label) } }
    /** Features for the "ctx" map source: only the picked context route; none while nothing is picked. */
    fun features(ctx: List<Ov>, sel: String?): List<Feature> = if (sel == null) emptyList() else drawable(ctx).flatMapIndexed { i, o ->
        o.style().let { st -> RouteLayers.rid(st, "$i").let { rid -> if (rid == sel) RouteLayers.features(o.path, st, rid, o.label, sel) else emptyList() } } }
}
