package com.skiiwa.bugout

/** vc118 route fix (Chris 7:13/7:20: "route path turned black", Night "hard to see").
 *  Root cause: the MY PIN idle line (CrowdReceiver.kt MyPinIdleRoute.overlay) is an unkinded Ov, so its style is the legacy
 *  CONTEXT/Dash.OTHER look, but it rides in the "plan" source, which draws BUGOUT layers over the nav source. BUGOUT has core
 *  layers only for SOLID and BUGOUT_RED, so the line got an opaque Outline.casing() band (Light #0E1116, Night #0A0703) and no
 *  core, 7.5 dp wide at z16, on top of the 6 dp NAV core. */
object PlanLine118 {
    /** Plan lines while a nav route is up: unkinded overlays (the MY PIN idle line) never draw over the active route. */
    fun shown(plan: List<Ov>, navOn: Boolean): List<Ov> = plan.filter { it.path.size > 1 && !(navOn && it.kind == null) }
    /** The plan source is BUGOUT class: a line goes in only with a dash that has a BUGOUT core layer. */
    fun style(o: Ov): RouteStyle = o.style().let { st ->
        if (st.cls == RouteClass.BUGOUT && st.dash in RouteLayers.dashesFor(RouteClass.BUGOUT)) st
        else st.copy(cls = RouteClass.BUGOUT, dash = RouteStyle.Dash.SOLID) }
}

/** vc118: the active route core colour comes from the theme, never black, never unparseable (non-black fallback). */
object NavCore118 {
    private val HEX = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    /** #RRGGBB or #AARRGGBB, not transparent, not black; anything else -> [fallback]. */
    fun ok(hex: String?): Boolean {
        if (hex == null || !HEX.matches(hex)) return false
        val v = hex.drop(1).toLong(16); val argb = if (hex.length == 7) 0xFF000000L or v else v
        return (argb ushr 24) != 0L && (argb and 0xFFFFFFL) != 0L }
    fun color(hex: String?, fallback: String = DaVinciRouteStylesV21.NAV_FALLBACK): String = if (ok(hex)) hex!! else fallback
}

/** vc118 (Chris 7:13 "rose tap to recenter got hosed"): in nav 3D, one rose tap also restores the 3D follow (tilt, bearing,
 *  auto zoom) like the "view" chip's Nav3d.tapRestores path; the rose itself and RoseTap are unchanged (double tap = 2D/3D). */
object RoseRecenter118 {
    fun restores3d(navActive: Boolean, view3d: Boolean): Boolean = navActive && view3d
}
