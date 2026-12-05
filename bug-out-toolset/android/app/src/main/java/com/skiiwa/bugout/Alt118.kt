package com.skiiwa.bugout

import org.maplibre.geojson.Feature

/**
 * vc118 Saxon A-1 (bb4dd5bd) + Da Vinci v1-c (bdd237b9) item 3: alternate routes never take the active route's NAV ring or rim.
 * They draw in their own layers under the active route, at the pre-vc117 NAV widths, with the pre-vc117 chevron.
 * Every theme except Night Ops keeps the shipped look (#56B4E9 at 0.55, solid). Night Ops alternates are NIGHT_TAN, dashed, alpha 1.0.
 */
object AltLook {
    /** Pre-vc117 route_nav core ladder (v1.6), so alternates look as they did before vc117. */
    val STOPS = listOf(10f to 2.25f, 13f to 3f, 16f to 4f, 18f to 4.5f)
    const val NIGHT_COLOR = "#D9B98C"   // NIGHT_TAN (LayersSheet.NIGHT_TAN)
    /** Feature "dash" value for alternates, so the NAV solid core layer (dash == SOLID) never draws them. */
    const val DASH = "ALT"
    /** Night Ops dash pattern in dp (provisional: v1-c says "dashed" without a pattern), as line-width units at z16 (4 dp). */
    val DASH_DP = listOf(6f, 4f)
    fun dashUnits(): Array<Float> = DASH_DP.map { it / STOPS.first { s -> s.first == 16f }.second }.toTypedArray()
    data class Look(val color: String, val opacity: Float, val dashed: Boolean)
    fun look(night: Boolean) = if (night) Look(NIGHT_COLOR, 1f, true) else Look(AltRoutes.ALT_COLOR, AltRoutes.ALT_OPACITY, false)
    fun argb(night: Boolean): Long = 0xFF000000 or look(night).color.removePrefix("#").toLong(16)
    /** Turns an active-style NAV line feature into an alternate: no ring/rim, own colour/opacity/dash. Points pass through. */
    fun mark(f: Feature, night: Boolean): Feature { val p = f.properties() ?: return f; if (!p.has("rid")) return f; val l = look(night)
        p.remove("casing"); p.remove("rim"); f.addStringProperty("color", l.color); f.addNumberProperty("dimf", l.opacity)
        f.addStringProperty("dash", DASH); f.addBooleanProperty("alt", true); f.addBooleanProperty("altdash", l.dashed); return f }
}
