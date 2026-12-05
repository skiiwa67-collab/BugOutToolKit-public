package com.skiiwa.bugout

/**
 * 0.6.56 (Chris, Oct 21): real road routes everywhere.
 *  - [RouteKind] -> [RouteStyle] through a style hook ([RouteStyleProvider]).
 *  - [RoadOnly]: the ONE gate every drawn line goes through. Estimates / straight lines are never drawn.
 *  - [RouteThrottle], [Nav], [ContextRoutes].
 * 0.6.57: Da Vinci route-styles v2.1 (SPEC.md md5 e2541dcc, Chris hearted 7:44 CT) is the provider: [DaVinciRouteStylesV21].
 */
enum class RouteKind(val token: String) {
    NAV("route.nav"),
    FAMILY_HOME("route.family.home"), FAMILY_TO_MEMBER("route.family.toMember"), FAMILY_REUNION("route.family.reunion"),
    /** v2.1: errand routes are keyed to the DESTINATION type. */
    CONTEXT_BANK("route.context.bank"), CONTEXT_GROCERY("route.context.grocery"), CONTEXT_FUEL("route.context.fuel"),
    CONTEXT_MEDICAL("route.context.medical"), CONTEXT_WORK("route.context.work"), CONTEXT_OTHER("route.context.other"),
    PLAN("route.plan"), SUGGEST("route.suggest"), PIN_IDLE("route.pinIdle"),
}

/** v2.1 layer classes, bottom to top: contextual, family, bug-out (then pins and labels). */
/** Bottom to top. 0.6.62: NAV (ordinary navigation, Da Vinci v1.6 route_nav) sits above errand/family, below bug-out. */
enum class RouteClass { CONTEXT, FAMILY, NAV, BUGOUT }
/** Satellite isn't wired (0.6.57); the v2.1 satellite values are kept so it only has to flip this. */
enum class MapSurface { VECTOR, SATELLITE }

/**
 * One drawable style. [dash] is a fixed set (MapLibre can't drive dash patterns per feature, one layer each).
 * [tier] = G/Y/R start badge (bug-out only). [double] = yellow double line. [chevronDp] / [xTickDp] / [badgeDp] = repeat spacing.
 */
data class RouteStyle(val token: String, val color: String, val cls: RouteClass, val dash: Dash = Dash.SOLID,
                      val tier: Char? = null, val double: Boolean = false, val chevronDp: Int? = null, val xTickDp: Int? = null,
                      val badgeDp: Int? = null, val brightCasing: String? = null, val casing: String? = null, val rim: String? = null) {
    /** On/off in dp, straight from SPEC v2.1. */
    enum class Dash(val dp: List<Float>?) { SOLID(null), BUGOUT_RED(listOf(8f, 4f)), BANK(listOf(6f, 4f)), GROCERY(listOf(2f, 3f)),
        FUEL(listOf(8f, 3f, 2f, 3f)), MEDICAL(listOf(4f, 4f)), WORK(listOf(10f, 4f)), OTHER(listOf(6f, 6f));
        /** MapLibre dash arrays are in line-width units: divide by the class width at zoom 16. */
        fun units(cls: RouteClass): Array<Float>? = dp?.map { it / RouteWidth.dpAt(cls, 16f) }?.toTypedArray() }
    fun lineOpacity(surface: MapSurface = RouteStyles.surface, zoom: Float = 14f): Float = when {
        cls == RouteClass.CONTEXT -> if (zoom <= RouteWidth.CONTEXT_LOW_ZOOM) (if (surface == MapSurface.SATELLITE) 0.6f else 0.4f) else 0.75f
        surface == MapSurface.SATELLITE -> 1f
        cls == RouteClass.NAV || cls == RouteClass.BUGOUT -> 1f   // 0.6.64 (DV S3-2/S3-3): route_nav and bug-out solid so locked colours render exact
        else -> 0.9f }
    fun casingOpacity(surface: MapSurface = RouteStyles.surface) = if (surface == MapSurface.SATELLITE) 0.7f else 0.35f
}

/** Style hook. [variant] separates members / alternates of the same kind (member index, plan rank). */
fun interface RouteStyleProvider { fun style(kind: RouteKind, variant: Int): RouteStyle }

/** Da Vinci route-styles v2.1, as specified (the colour clash with reserved hues is parked; styles used as they are). */
object DaVinciRouteStylesV21 : RouteStyleProvider {
    const val SPEC_MD5 = "e2541dccb9246ddb931eb71ed10606b8"
    const val CASING = "#0E1116"
    const val RED_CASING = "#F5F5F5"
    /** Family hues: pink, slate-blue, white; cycle from member 4 (the initial badge tells members apart). */
    val FAMILY = listOf("#CC79A7", "#4E79A7", "#E8E8E8")
    val CONTEXT = mapOf(RouteKind.CONTEXT_BANK to ("#A6B8C8" to RouteStyle.Dash.BANK), RouteKind.CONTEXT_GROCERY to ("#9CCB86" to RouteStyle.Dash.GROCERY),
        RouteKind.CONTEXT_FUEL to ("#C9B38A" to RouteStyle.Dash.FUEL), RouteKind.CONTEXT_MEDICAL to ("#D9A6C8" to RouteStyle.Dash.MEDICAL),
        RouteKind.CONTEXT_WORK to ("#B0A8D9" to RouteStyle.Dash.WORK), RouteKind.CONTEXT_OTHER to ("#B8BEC6" to RouteStyle.Dash.OTHER))
    /** Bug-out colours unchanged (Chris rule): Plans green, yellow, red. */
    /** No theme loaded (unit tests): functional-locked route_nav_default (dark-map value). */
    const val NAV_FALLBACK = "#FFF6C4"; const val NAV_FALLBACK_CASING = "#0E1116"
    fun bugOut(token: String, rank: Int): RouteStyle = when (Math.floorMod(rank, 3)) {
        0 -> RouteStyle(token, Plans.GREEN, RouteClass.BUGOUT, tier = 'G')
        1 -> RouteStyle(token, Plans.YELLOW, RouteClass.BUGOUT, tier = 'Y', double = true, chevronDp = 110)
        else -> RouteStyle(token, Plans.RED, RouteClass.BUGOUT, RouteStyle.Dash.BUGOUT_RED, tier = 'R', xTickDp = 150, brightCasing = RED_CASING) }
    override fun style(kind: RouteKind, variant: Int): RouteStyle = when (kind) {
        RouteKind.PLAN -> bugOut(kind.token, variant)
        // The route to a picked destination is the user's bug-out route: green tier, chevrons show the direction of travel.
        // 0.6.62: ordinary navigation = theme route_nav (Da Vinci v1.6), solid with its own 2dp-per-side casing; never G/Y/R, never cyan.
        RouteKind.NAV -> Themes.now()?.nav.let { n -> RouteStyle(kind.token, NavCore118.color(n?.color), RouteClass.NAV, chevronDp = 110, casing = n?.casing ?: NAV_FALLBACK_CASING, rim = n?.rim) }
        RouteKind.SUGGEST -> bugOut(kind.token, 0).copy(chevronDp = 110)
        RouteKind.FAMILY_HOME, RouteKind.FAMILY_TO_MEMBER, RouteKind.FAMILY_REUNION ->
            RouteStyle(kind.token, FAMILY[Math.floorMod(variant, FAMILY.size)], RouteClass.FAMILY, badgeDp = 300)
        RouteKind.CONTEXT_BANK, RouteKind.CONTEXT_GROCERY, RouteKind.CONTEXT_FUEL, RouteKind.CONTEXT_MEDICAL, RouteKind.CONTEXT_WORK, RouteKind.CONTEXT_OTHER ->
            CONTEXT.getValue(kind).let { (c, d) -> RouteStyle(kind.token, c, RouteClass.CONTEXT, d, chevronDp = 200) }
        RouteKind.PIN_IDLE -> CONTEXT.getValue(RouteKind.CONTEXT_OTHER).let { (c, d) -> RouteStyle(kind.token, c, RouteClass.CONTEXT, d, chevronDp = 200) }
    }
}

object RouteStyles {
    @Volatile var provider: RouteStyleProvider = DaVinciRouteStylesV21
    @Volatile var surface: MapSurface = MapSurface.VECTOR
    fun of(kind: RouteKind, variant: Int = 0): RouteStyle = provider.style(kind, variant)
}

/** v2.1 widths (dp, linear between zoom stops). Never wider than 5 dp (NAV: 8 dp, vc117); casing is 1.5 dp wider (red bright casing 3 dp). */
object RouteWidth {
    val STOPS: Map<RouteClass, List<Pair<Float, Float>>> = mapOf(
        RouteClass.BUGOUT to listOf(10f to 2.5f, 13f to 3.5f, 16f to 4.5f, 18f to 5f),
        RouteClass.FAMILY to listOf(10f to 2f, 13f to 2.75f, 16f to 3.5f, 18f to 4f),
        RouteClass.NAV to listOf(10f to 4f, 13f to 5f, 16f to 6f, 18f to 7f),   // vc117 (Da Vinci dbb16467 R2) active route core; was 2.25/3/4/4.5
        RouteClass.CONTEXT to listOf(10f to 1.25f, 13f to 1.75f, 16f to 2.25f, 18f to 2.5f))
    const val MAX_DP = 5f
    const val CASING_EXTRA = 1.5f
    /** v1.6 route_nav casing: +2 dp per side, drawn first. */
    const val NAV_CASING_EXTRA = 4f
    const val RED_CASING_EXTRA = 3f
    const val SELECTED_EXTRA = 1f
    const val GLOW_EXTRA = 4f; const val GLOW_OPACITY = 0.35f; const val DIM = 0.5f
    const val HIT_DP = 48f
    const val CONTEXT_LOW_ZOOM = 11f
    const val BADGE_MIN_ZOOM = 12f
    const val YELLOW_GAP_DP = 10f
    fun dpAt(cls: RouteClass, zoom: Float): Float { val s = STOPS.getValue(cls)
        if (zoom <= s.first().first) return s.first().second
        s.zipWithNext().forEach { (a, b) -> if (zoom <= b.first) return a.second + (b.second - a.second) * (zoom - a.first) / (b.first - a.first) }
        return s.last().second }
    /** vc117 R2: the NAV core may reach 8 dp (selected +1 and 3D +1 both land under it); every other class keeps 5 dp. */
    const val NAV_MAX_DP = 8f
    /** vc117 R2: outer rim = +1 dp per side beyond the inner ring (casing). */
    const val NAV_RIM_EXTRA = NAV_CASING_EXTRA + 2f
    /** vc117 R3: core +1 dp when the map is tilted past [TILT_PITCH] degrees (and the NAV glow is dropped). */
    const val TILT_EXTRA = 1f; const val TILT_PITCH = 20.0
    fun maxDp(cls: RouteClass) = if (cls == RouteClass.NAV) NAV_MAX_DP else MAX_DP
    fun tilted(pitch: Double?) = (pitch ?: 0.0) > TILT_PITCH
    /** Selected = +1 dp, capped at [maxDp]. */
    fun selectedDp(cls: RouteClass, zoom: Float) = minOf(maxDp(cls), dpAt(cls, zoom) + SELECTED_EXTRA)
    /** Saxon R-2: core = min(stop + selected + tilt, 8). Ring/rim add on top of the capped core. */
    fun navDp(zoom: Float, selected: Boolean, tilt: Boolean) = minOf(NAV_MAX_DP, dpAt(RouteClass.NAV, zoom) + (if (selected) SELECTED_EXTRA else 0f) + (if (tilt) TILT_EXTRA else 0f))
}

/** The single gate for drawn lines: only real road routes. */
object RoadOnly {
    const val UNAVAILABLE = "Route unavailable"
    fun isRoad(r: RoadRoute?): Boolean = r != null && !r.estimate && r.path.size >= 2
    fun path(r: RoadRoute?): List<LatLon>? = r?.takeIf { isRoad(it) }?.path
    /** Why there is no line, for the user (never a straight line instead). */
    const val WAITING_GPS = "Waiting for GPS… the route starts on the first fix"
    fun reason(engineLoaded: Boolean, r: RoadRoute?, busy: Boolean, hasStart: Boolean = true, why: RouteErr.Kind? = null): String? = when {
        !hasStart -> WAITING_GPS   // vc114 E3 (copy: Da Vinci). Home is never a silent fallback (Skippy P1)
        busy -> null
        !engineLoaded -> "$UNAVAILABLE: " + (if (Routing137.tilesMissing()) Routing137.NO_DATA else Routing137.ENGINE_FAIL)
        r == null -> "$UNAVAILABLE: ${RouteErr.text(why)}"   // vc114 E4: the engine's reason, never its raw text
        r.estimate -> "$UNAVAILABLE: only a straight-line estimate exists"
        else -> null }
}

/** Debounce + minimum interval between engine calls. Pure: callers pass the clock. */
class RouteThrottle(val debounceMs: Long = DEBOUNCE_MS, val minIntervalMs: Long = MIN_INTERVAL_MS) {
    companion object { const val DEBOUNCE_MS = 600L; const val MIN_INTERVAL_MS = 1_500L }
    private var lastCallMs = Long.MIN_VALUE / 2
    /** How long to wait (from [nowMs], after the input last changed) before the next call may go out. */
    fun waitMs(nowMs: Long): Long = maxOf(debounceMs, lastCallMs + minIntervalMs - nowMs)
    fun mark(nowMs: Long) { lastCallMs = nowMs }
}

/** 0.6.58: km from the start of step i to the destination (screenshot-mode street hiding near the destination). */
object NavDest { fun kmLeft(r: RoadRoute, i: Int) = r.steps.drop(i.coerceAtLeast(0)).sumOf { it.km } }

/** 0.6.57: generation check for nav results (newest request wins). */
object NavGen { fun current(mine: Long, latest: Long) = mine == latest }

/** Turn-by-turn progress. Steps carry their own km; progress is the along-route km nearest the position. */
object Nav {
    data class Progress(val stepIndex: Int, val toNextKm: Double, val remainingKm: Double, val offRouteM: Double)
    const val OFF_ROUTE_M = 60.0
    /** 0.6.62: off route must hold this long before a reroute (standard nav pattern, 3-5 s). */
    const val OFF_HOLD_MS = 4000L
    fun progress(r: RoadRoute, at: LatLon): Progress? {
        if (!RoadOnly.isRoad(r) || r.steps.isEmpty()) return null
        var best = Double.MAX_VALUE; var bestAlong = 0.0; var acc = 0.0
        val segs = r.path.zipWithNext(); val segKm = segs.map { (a, b) -> haversineKm(a, b) }
        val pathKm = segKm.sum().takeIf { it > 0 } ?: return null
        segs.forEachIndexed { i, (a, b) -> val t = proj(a, b, at); val p = LatLon(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t)
            val d = haversineKm(p, at); if (d < best) { best = d; bestAlong = acc + segKm[i] * t }; acc += segKm[i] }
        // Map along-path km onto the steps' km (the engine's km and the polyline length can differ slightly).
        val stepKm = r.steps.map { it.km }; val total = stepKm.sum().takeIf { it > 0 } ?: pathKm
        val along = bestAlong / pathKm * total
        var start = 0.0; var idx = r.steps.lastIndex
        for (i in r.steps.indices) { if (along < start + stepKm[i]) { idx = i; break }; start += stepKm[i] }
        val toNext = (start + stepKm[idx] - along).coerceAtLeast(0.0)
        return Progress(idx, toNext, (total - along).coerceAtLeast(0.0), best * 1000) }
    /** The instruction to show now: the step after the one being driven (the turn that comes next). */
    fun nextText(r: RoadRoute, p: Progress): String = r.steps.getOrNull(p.stepIndex + 1)?.text ?: r.steps.lastOrNull()?.text ?: ""   // vc114: a route with no maneuvers never crashes
    fun offRoute(p: Progress, startGapM: Double = 0.0) = p.offRouteM > OFF_ROUTE_M + startGapM
    /**
     * 0.6.58: the false "Off route" at the start. The engine snaps the start to the nearest road, so a start off the road network
     * (a park, a parking lot, the screenshot-mode public spot) sits [gap] from the route's first point although nothing is wrong.
     * While YOU are still within OFF_ROUTE_M of where the route was requested from, that gap is allowed.
     */
    fun startGapM(r: RoadRoute, requestedFrom: LatLon?, at: LatLon): Double { val f = requestedFrom ?: return 0.0; val first = r.path.firstOrNull() ?: return 0.0
        return if (haversineKm(f, at) * 1000 <= OFF_ROUTE_M) haversineKm(f, first) * 1000 else 0.0 }
    /** Point [km] along the path (for maneuver preview / recenter). */
    fun pointAtKm(r: RoadRoute, km: Double): LatLon? { if (r.path.isEmpty()) return null; var acc = 0.0
        val total = r.path.zipWithNext().sumOf { (a, b) -> haversineKm(a, b) }.takeIf { it > 0 } ?: return r.path.first()
        val target = km / (r.steps.sumOf { it.km }.takeIf { it > 0 } ?: total) * total
        r.path.zipWithNext().forEach { (a, b) -> val d = haversineKm(a, b); if (acc + d >= target) { val t = if (d > 0) (target - acc) / d else 0.0
            return LatLon(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t) }; acc += d }
        return r.path.last() }
    /** km from the route start to where step [i] begins. */
    fun startKm(r: RoadRoute, i: Int): Double = r.steps.take(i.coerceAtLeast(0)).sumOf { it.km }
    private fun proj(a: LatLon, b: LatLon, p: LatLon): Double {
        val k = Math.cos(Math.toRadians(a.lat)); val dx = (b.lng - a.lng) * k; val dy = b.lat - a.lat
        val l2 = dx * dx + dy * dy; if (l2 == 0.0) return 0.0
        return (((p.lng - a.lng) * k * dx + (p.lat - a.lat) * dy) / l2).coerceIn(0.0, 1.0) }
}

/** Contextual routes between the user's own saved places (names decide the role). */
object ContextRoutes {
    enum class Role { HOME, BANK, GROCERY, FUEL, MEDICAL, WORK }
    private val WORDS = mapOf(Role.BANK to listOf("bank", "credit union", "atm"),
        Role.GROCERY to listOf("grocery", "groceries", "market", "supermarket", "kroger", "tom thumb", "heb", "h-e-b", "aldi", "walmart", "costco", "food"),
        Role.FUEL to listOf("fuel", "gas", "qt", "quiktrip", "shell", "exxon", "valero", "chevron", "racetrac"),
        Role.MEDICAL to listOf("pharmacy", "cvs", "walgreens", "hospital", "clinic", "medical", "doctor", "urgent care"),
        Role.WORK to listOf("work", "office", "job", "school"))
    fun role(name: String): Role? { val n = name.lowercase()
        if (n == "home") return Role.HOME
        return WORDS.entries.firstOrNull { (_, w) -> w.any { n.contains(it) } }?.key }
    data class Pair2(val kind: RouteKind, val from: Place, val to: Place)
    /** v2.1: the DESTINATION type picks the style. */
    fun kindFor(dest: Role): RouteKind = when (dest) { Role.BANK -> RouteKind.CONTEXT_BANK; Role.GROCERY -> RouteKind.CONTEXT_GROCERY
        Role.FUEL -> RouteKind.CONTEXT_FUEL; Role.MEDICAL -> RouteKind.CONTEXT_MEDICAL; Role.WORK -> RouteKind.CONTEXT_WORK; Role.HOME -> RouteKind.CONTEXT_OTHER }
    private val USEFUL = setOf(setOf(Role.HOME, Role.BANK), setOf(Role.HOME, Role.GROCERY), setOf(Role.GROCERY, Role.BANK), setOf(Role.HOME, Role.WORK),
        setOf(Role.HOME, Role.FUEL), setOf(Role.HOME, Role.MEDICAL))
    /** Every useful pair, one route per pair (A-B, never B-A as well). Capped so the engine isn't flooded. */
    fun pairs(home: LatLon?, saved: List<Place>, cap: Int = MAX_PAIRS): List<Pair2> {
        val all = listOfNotNull(home?.let { Place("Home", it) }) + saved.filter { it.name != "Home" }
        val typed = all.mapNotNull { p -> role(p.name)?.let { p to it } }
        val out = mutableListOf<Pair2>()
        for (i in typed.indices) for (j in i + 1 until typed.size) { val (a, ra) = typed[i]; val (b, rb) = typed[j]
            if (setOf(ra, rb) in USEFUL) { val fwd = ra == Role.HOME || (rb != Role.HOME && ra >= rb)   // errands: grocery -> bank (destination = bank)
                val (x, y, ry) = if (fwd) Triple(a, b, rb) else Triple(b, a, ra); out += Pair2(kindFor(ry), x, y) } }
        return out.take(cap) }
    const val MAX_PAIRS = 6
}

/** vc113 item 3 (Da Vinci v1 B3.4 + Saxon MF3.2/MF3.3), for pins opened with "Navigate here" only.
 *  r.path.last() is the end of the costing-snapped road route (the engine snaps each break to an edge for the costing);
 *  it is not guaranteed to be the nearest road. The gap is a straight-line distance, so the tail is labelled "not a road".
 *  Valhalla's default search cutoff is far larger than 2 mi, so a gap over [NoRoute.MAX_KM] goes to the no-route path instead of a tail. */
object PinReach {
    const val TAIL_MIN_KM = 0.02   // same 20 m threshold NoRoute.plan uses
    const val TAIL_A11Y = "Straight line, no road"
    fun gapKm(r: RoadRoute?, pin: LatLon?): Double? = if (r == null || pin == null || !RoadOnly.isRoad(r)) null else haversineKm(r.path.last(), pin)
    /** Too far for an honest tail: the NoRoute sheet (or its notice) instead. */
    fun far(r: RoadRoute?, pin: LatLon?): Boolean = (gapKm(r, pin) ?: 0.0) > NoRoute.MAX_KM
    /** The dashed straight tail (road end -> pin), only for 20 m <= gap <= 2 mi. Never drawn without its road route. */
    fun tail(r: RoadRoute?, pin: LatLon?): List<LatLon>? = gapKm(r, pin)?.takeIf { it >= TAIL_MIN_KM && it <= NoRoute.MAX_KM }?.let { listOf(r!!.path.last(), pin!!) }
    fun text(km: Double) = "Road ends ${Us.dist(km)} from pin"
    fun tailText(r: RoadRoute?, pin: LatLon?): String? = tail(r, pin)?.let { text(gapKm(r, pin)!!) }
    /** Ties a "route to the road end" choice to the pin it was made for (any pin change drops it). */
    fun key(pin: LatLon?): String = pin?.let { "${it.lat},${it.lng}" } ?: ""
    /** vc114 H6: the held key outlives the process, so a held pin restored from MyPlans never starts guidance by itself. */
    const val HELD_PREF = "pin_held_key"
    fun loadHeld(ctx: android.content.Context): String = ctx.getSharedPreferences("bugout", 0).getString(HELD_PREF, "") ?: ""
    fun saveHeld(ctx: android.content.Context, k: String) { ctx.getSharedPreferences("bugout", 0).edit().putString(HELD_PREF, k).apply() }
}

/** vc114 FDS: an avoided area that CONTAINS the pin or the start can never be routed around (Valhalla 442). Only that area is
 *  dropped from the request and the NoRoute fallback, and the driver is told which one. Every other area stays avoided. */
object Exclude {
    fun covers(h: Hazard, p: LatLon) = haversineKm(h.at, p) <= h.radiusKm
    fun covering(ex: List<Hazard>, a: LatLon?, b: LatLon?): List<Hazard> = ex.filter { h -> (a != null && covers(h, a)) || (b != null && covers(h, b)) }
    /** Drops only the covering areas [mayDrop] allows (vc114 MF3: production passes [NavAvoid.allowFor]; the default is the old drop-all). */
    fun routable(ex: List<Hazard>, a: LatLon?, b: LatLon?, mayDrop: (Hazard) -> Boolean = { true }): List<Hazard> =
        covering(ex, a, b).filter(mayDrop).let { c -> if (c.isEmpty()) ex else ex.filterNot { it in c } }
    fun inReq(r: RouteReq, a: LatLon?, b: LatLon?, mayDrop: (Hazard) -> Boolean = { true }): RouteReq = r.copy(excludes = routable(r.excludes, a, b, mayDrop))
    /** Copy proposed for Da Vinci. */
    fun warn(names: List<String>) = "Your pin or start is inside an avoided area (${names.joinToString()}). The route goes through it."
    /** vc114 MF3 (Saxon ruling a): words that make an area lethal even when its record isn't flagged. */
    val LETHAL_WORDS = listOf("fire", "hazmat", "attack", "shelter")
    /** vc114 MF3 / MF4: never auto-dropped. Lethal (flag or name), or for a Semi a low-bridge detour. DRILL areas are never lethal here:
     *  they drop with a named warning, the same as construction closures. */
    fun lethal(h: Hazard, semi: Boolean): Boolean = !h.name.startsWith(DrillHazards.PREFIX) &&
        (h.lethal || h.name.lowercase(java.util.Locale.US).let { n -> LETHAL_WORDS.any { it in n } } || (semi && h.name.startsWith(LowBridge.PREFIX)))
    /** vc114 MF3: the NoRoute sheet line naming the area(s), and its one-pin override. Copy proposed for Da Vinci. */
    fun blockText(names: List<String>) = "Your pin or start is inside ${names.joinToString()}. No route avoids it."
    const val ANYWAY = "Route anyway"
}

/** vc114 E4 / FDS / MF3 / MF4: the avoid state for one pin (remember(pinD) in App(): a new pin forgets "Route anyway"). */
class NavAvoid {
    val why = androidx.compose.runtime.mutableStateOf<RouteErr.Kind?>(null)
    /** Covering areas dropped from the request, named in a warning (bridge detours included, MF4). */
    val avoid = androidx.compose.runtime.mutableStateOf(listOf<String>())
    /** Covering lethal areas kept in the request: no route is asked for; the NoRoute sheet names them. */
    val blocked = androidx.compose.runtime.mutableStateOf(listOf<String>())
    /** Names the user chose "Route anyway" for (this pin only). */
    val allowed = androidx.compose.runtime.mutableStateOf(setOf<String>())
    fun allowFor(mode: TravelMode): (Hazard) -> Boolean { val semi = mode == TravelMode.SEMI; val ok = allowed.value; return { h -> !Exclude.lethal(h, semi) || h.name in ok } }
    /** Sorts the covering areas of [ex] into [avoid] / [blocked]; returns the drop rule for [Exclude.inReq]. */
    fun split(ex: List<Hazard>, a: LatLon?, b: LatLon?, mode: TravelMode): (Hazard) -> Boolean { val may = allowFor(mode)
        val (drop, keep) = Exclude.covering(ex, a, b).partition(may); avoid.value = drop.map { it.name }.distinct(); blocked.value = keep.map { it.name }.distinct(); return may }
    fun anyway() { allowed.value = allowed.value + blocked.value; blocked.value = emptyList() }
}
