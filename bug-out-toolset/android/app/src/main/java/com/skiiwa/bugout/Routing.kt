package com.skiiwa.bugout

import org.json.JSONArray
import org.json.JSONObject

/*
 * Road routing (0.6.5). No custom pathfinding: a proven offline engine (Valhalla via valhalla-mobile) is the core.
 * Our logic layer (verified closures, family priority, authority routes) is applied ONLY through the engine's
 * request options (exclude_polygons / exclude_locations / through locations / costing options).
 * The straight-line x1.4 estimate survives only as a clearly labeled fallback when the engine is unavailable.
 */
/** 0.6.96 F47/F48 (Saxon e6): [street] comes from the engine (Valhalla street_names[0] else begin_street_names[0], TomTom instructions[].street); null when absent. Never parsed out of [text]. */
data class Step(val text: String, val km: Double, val min: Double, val street: String? = null, val toll: Boolean = false) {
    companion object { fun first(a: org.json.JSONArray?): String? = a?.optString(0)?.trim()?.takeIf { it.isNotEmpty() } } }
data class RoadRoute(val path: List<LatLon>, val km: Double, val min: Double, val steps: List<Step>,
                     val engine: String, val excluded: List<String>, val estimate: Boolean = false,
                     /** 0..1: how much to trust this route (engine vs estimate; bike lower until cross-checked with GraphHopper). */
                     val confidence: Double = if (estimate) Confidence.ESTIMATE else Confidence.ENGINE,
                     /** 0.6.87 alt-routes v1.2: the router's own summary flags (null = router didn't say; never guessed). */
                     val tolls: Boolean? = null, val ferry: Boolean? = null, val highway: Boolean? = null,
                     /** 0.6.96 F35: the mode this route was costed for (null = unknown/legacy). The ETA icon reads this, never the picked mode. */
                     val mode: TravelMode? = null)
data class RouteReq(val stops: List<LatLon>, val mode: TravelMode, val excludes: List<Hazard> = emptyList(),
                    val walkKmh: Double? = null, val throughMiddle: Boolean = true, val alternates: Int = 0,
                    /** 0.6.87 hazmat v1.2: per-trip flag carried by every request incl. reroutes (H20/H21). Offline = one boolean. */
                    val hazmat: Boolean = false, val hazClasses: Set<Int> = emptySet(),
                    /** vc120 Alt Routes: extra costing options (use_tolls / maneuver_penalty); never use_tolls on hazmat (H16). */
                    val extra: Map<String, Number> = emptyMap())
object Confidence { const val ENGINE = 0.9; const val BIKE = 0.8; const val MOTOR = 0.6; const val ESTIMATE = 0.2
    /** Motor (car/scooter/truck) is low-medium: no live traffic data offline (tinkabot benchmark 2026-10-13). */
    fun of(mode: TravelMode) = when (mode) { TravelMode.BIKE -> BIKE; TravelMode.ENGINE, TravelMode.SEMI -> MOTOR; else -> ENGINE } }
/** Bicycle costing pinned explicitly (tinkabot 2026-10-13 divergence report): use_roads 0.75 matched GraphHopper within ~4%. */
object BikeCosting { const val USE_ROADS = 0.75; const val USE_ROADS_DIRECT = 1.0; const val TYPE = "Hybrid"
    /** Mirror for the GraphHopper fallback slot (custom_model): prefer roads over cycle paths to the same degree. */
    const val GH_CUSTOM_MODEL = """{"priority":[{"if":"road_class == CYCLEWAY","multiply_by":"0.8"}]}""" }

/** Engine-agnostic router: Valhalla primary; GraphHopper slot reserved as fallback. */
interface RoadEngine {
    val name: String
    fun route(r: RouteReq): RoadRoute?
    /** Primary plus engine alternates (best first). */
    fun routes(r: RouteReq): List<RoadRoute> = listOfNotNull(route(r))
    /** seconds from each source to each target (null = unreachable). */
    fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double? = null): List<List<Double?>>?
}

object Closures {
    /** Only verified closures become hard excludes: scenario/authority hazards and A3+ reports. Unverified (A0-A2) never hard-block. */
    fun hard(scenario: List<Hazard>, reports: List<Report>, now: Long = System.currentTimeMillis()) =
        scenario + FeatureMenus.activeHazards(reports.filter { FeatureMenus.isA3Plus(it) }, now)
    fun soft(reports: List<Report>, now: Long = System.currentTimeMillis()) =
        FeatureMenus.activeHazards(reports.filter { !FeatureMenus.isA3Plus(it) }, now)
}

object ValhallaJson {
    /** Semi-truck profile for car/engine mode (null = small engine). Set from Settings. */
    @Volatile var truck: Truck = Truck()
    /** 0.6.66 (Yard trucker review A2): the truck profile counts as set only once edited away from the SAMPLE values; until then
     *  Semi routes with car costing and the UI says so ([TRUCK_UNSET]), never pretending sample dimensions are the rig's. */
    @Volatile var truckSet: Boolean = false
    /** 0.6.81 #5 (Skippy P1-2): the user confirmed the rig (Settings edit). Routing stays truck either way (Freight P0-3); no new UI. */
    @Volatile var truckConfirmed: Boolean = false
    const val TRUCK_UNSET = "Truck profile not set — car routing"
    /** 0.6.75 (Freight P0-2): no clearance data ships, so every truck route says so. Warn, never block. */
    const val CLEARANCE_NOTE = "Clearance not verified — watch for low bridges"
    fun costing(t: TravelMode) = when (t) { TravelMode.FOOT -> "pedestrian"; TravelMode.BIKE -> "bicycle"; TravelMode.ENGINE -> "auto"; TravelMode.SEMI -> if (truckSet) "truck" else "auto" }
    /** Hazard circle -> closed lon/lat ring (12 vertices). */
    fun ring(h: Hazard, n: Int = 12): JSONArray = JSONArray().apply {
        for (i in 0..n) { val a = 2 * Math.PI * (i % n) / n
            val dLat = h.radiusKm / 111.0 * kotlin.math.sin(a); val dLng = h.radiusKm / (111.0 * kotlin.math.cos(Math.toRadians(h.at.lat))) * kotlin.math.cos(a)
            put(JSONArray().put(h.at.lng + dLng).put(h.at.lat + dLat)) } }
    private fun opts(t: TravelMode, walkKmh: Double?, hazmat: Boolean = false) = JSONObject().apply {
        val o = JSONObject(); if (t == TravelMode.FOOT && walkKmh != null) o.put("walking_speed", walkKmh)
        if (t == TravelMode.BIKE) o.put("bicycle_type", BikeCosting.TYPE).put("use_roads", BikeCosting.USE_ROADS)
        if (t == TravelMode.SEMI && (truckSet || hazmat)) truck.let { k -> o.put("height", k.heightM).put("weight", k.weightT).put("length", k.lengthM).put("axle_count", k.axles)
            .put("use_living_streets", 0.0).put("service_penalty", 300).put("service_factor", 5.0).put("use_highways", 1.0) }
        if (hazmat && t == TravelMode.SEMI) o.put("hazmat", true)   // 0.6.87: Valhalla 3.9.1 truck.hazmat (bool); never use_tolls (H16)
        put(costingFor(t, hazmat), o) }
    /** 0.6.87: a hazmat trip always uses truck costing (hazmat is a truck option); otherwise as before. */
    fun costingFor(t: TravelMode, hazmat: Boolean) = if (hazmat && t == TravelMode.SEMI) "truck" else costing(t)
    fun routeRequest(r: RouteReq): String = JSONObject().apply {
        put("locations", JSONArray().apply { r.stops.forEachIndexed { i, p ->
            put(JSONObject().put("lat", p.lat).put("lon", p.lng).put("type", if (i == 0 || i == r.stops.lastIndex || !r.throughMiddle) "break" else "through")) } })
        put("costing", costingFor(r.mode, r.hazmat)); put("costing_options", opts(r.mode, r.walkKmh, r.hazmat).also { o -> Alt120.mergeExtra(o.getJSONObject(costingFor(r.mode, r.hazmat)), r) })
        if (r.excludes.isNotEmpty()) put("exclude_polygons", JSONArray().apply { r.excludes.forEach { put(ring(it)) } })
        put("directions_options", JSONObject().put("units", Us.engineUnits))
        if (r.alternates > 0) put("alternates", r.alternates)
    }.toString()
    fun matrixRequest(src: List<LatLon>, dst: List<LatLon>, t: TravelMode, excludes: List<Hazard>, walkKmh: Double?): String = JSONObject().apply {
        put("sources", JSONArray().apply { src.forEach { put(JSONObject().put("lat", it.lat).put("lon", it.lng)) } })
        put("targets", JSONArray().apply { dst.forEach { put(JSONObject().put("lat", it.lat).put("lon", it.lng)) } })
        put("costing", costing(t)); put("costing_options", opts(t, walkKmh))
        if (excludes.isNotEmpty()) put("exclude_polygons", JSONArray().apply { excludes.forEach { put(ring(it)) } })
    }.toString()
    /** Valhalla encoded polyline, precision 6. */
    fun decode6(s: String): List<LatLon> {
        val out = ArrayList<LatLon>(); var i = 0; var lat = 0L; var lng = 0L
        while (i < s.length) {
            var res = 0L; var sh = 0; var b: Int
            do { b = s[i++].code - 63; res = res or ((b and 0x1f).toLong() shl sh); sh += 5 } while (b >= 0x20)
            lat += if (res and 1L != 0L) (res shr 1).inv() else res shr 1
            res = 0; sh = 0
            do { b = s[i++].code - 63; res = res or ((b and 0x1f).toLong() shl sh); sh += 5 } while (b >= 0x20)
            lng += if (res and 1L != 0L) (res shr 1).inv() else res shr 1
            out += LatLon(lat / 1e6, lng / 1e6)
        }
        return out
    }
    fun parseRoutes(json: String, excluded: List<String>, mode: TravelMode? = null): List<RoadRoute> {
        val o = JSONObject(json); val alts = o.optJSONArray("alternates")
        return listOfNotNull(parseTrip(o.optJSONObject("trip"), excluded, mode)) +
            (0 until (alts?.length() ?: 0)).mapNotNull { parseTrip(alts!!.getJSONObject(it).optJSONObject("trip"), excluded, mode) }
    }
    fun parseRoute(json: String, excluded: List<String>, mode: TravelMode? = null): RoadRoute? = parseTrip(JSONObject(json).optJSONObject("trip"), excluded, mode)
    private fun parseTrip(trip: JSONObject?, excluded: List<String>, mode: TravelMode?): RoadRoute? {
        trip ?: return null
        if (trip.optInt("status", 0) != 0) return null
        val legs = trip.getJSONArray("legs"); val path = ArrayList<LatLon>(); val steps = ArrayList<Step>()
        for (l in 0 until legs.length()) { val leg = legs.getJSONObject(l)
            path += decode6(leg.getString("shape"))
            val ms = leg.getJSONArray("maneuvers")
            for (m in 0 until ms.length()) { val o = ms.getJSONObject(m); steps += Step(o.optString("instruction"), o.optDouble("length", 0.0).let { if (trip.optString("units").startsWith("mi")) it / Us.MI_PER_KM else it }, o.optDouble("time", 0.0) / 60, Step.first(o.optJSONArray("street_names")) ?: Step.first(o.optJSONArray("begin_street_names")), o.optBoolean("toll", false)) } }
        val sum = trip.getJSONObject("summary")
        val km = if (trip.optString("units").startsWith("mi")) sum.getDouble("length") / Us.MI_PER_KM else sum.getDouble("length")
        fun flag(k: String) = if (sum.has(k)) sum.optBoolean(k) else null
        return RoadRoute(path, km, sum.getDouble("time") / 60, steps, "Valhalla", excluded, confidence = mode?.let { Confidence.of(it) } ?: Confidence.ENGINE,
            tolls = flag("has_toll"), ferry = flag("has_ferry"), highway = flag("has_highway"), mode = mode)
    }
    fun parseMatrix(json: String, nSrc: Int, nDst: Int): List<List<Double?>> {
        val o = JSONObject(json); val st = o.optJSONArray("sources_to_targets")
        return (0 until nSrc).map { i -> (0 until nDst).map { j ->
            st?.optJSONArray(i)?.optJSONObject(j)?.let { c -> if (c.isNull("time")) null else c.optDouble("time") } } }
    }
}

/** Labeled fallback ONLY when no engine is loaded: straight line x1.4, flagged estimate. */
object StraightLineFallback : RoadEngine {
    override val name = "ESTIMATE (no road engine)"
    override fun route(r: RouteReq): RoadRoute {
        val km = r.stops.zipWithNext { a, b -> haversineKm(a, b) }.sum() * ROAD_FACTOR
        return RoadRoute(r.stops, km, km / (r.walkKmh ?: r.mode.kmh) * 60, listOf(Step("Straight-line estimate — road engine unavailable", km, km / r.mode.kmh * 60)),
            name, r.excludes.map { it.name }, estimate = true, mode = r.mode)
    }
    override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) =
        sources.map { s -> targets.map { t -> haversineKm(s, t) * ROAD_FACTOR / (walkKmh ?: mode.kmh) * 3600 } }
}

/** Walking speeds: kids walk slower than adults. */
object Walk { const val ADULT_KMH = 5.0; const val KID_KMH = 3.6 }

/** Disaster plan: 3 road routes (green best, yellow 2nd, red dashed 3rd) to one target, all through the engine. */
object Plans {
    /* 0.6.68: locked bug-out colours, Da Vinci route-styles-v2.1 build.py line 7 (green solid, yellow double + chevrons, red dashed 8/4 + #F5F5F5 casing + X ticks).
     * #D55E00 stays lethal/SOS only. */
    const val GREEN = "#2EB82E"; const val YELLOW = "#F2E600"; const val RED = "#E03A3A"
    val COLORS = listOf(GREEN, YELLOW, RED)
    /** 0.6.14: wider ranked, user-adjustable list (Settings). */
    val SAFE_CATS: Set<String> get() = Tunables.safeCats.toSet()
    data class Target(val label: String, val at: LatLon, val meet: Boolean = false)
    /** Engine alternates first; if fewer than 3, exclude a small area mid-route and ask the engine again. */
    fun three(engine: RoadEngine, from: LatLon, to: LatLon, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double? = null, soft: List<Hazard> = emptyList(), n: Int = ROUTES_START): List<RoadRoute> {
        val got = engine.routes(RouteReq(listOf(from, to), mode, excludes, walkKmh, alternates = 2)).toMutableList()
        if (soft.isNotEmpty() && got.isNotEmpty()) SoftPenalty.prefer(engine, got[0], RouteReq(listOf(from, to), mode, excludes, walkKmh), soft)?.let { got.add(0, it) }
        if (got.firstOrNull()?.estimate == true) return got.take(1)
        var ex = excludes; var tries = 0
        while (got.size in 1 until n && tries++ < 4 + n) {
            val last = got.last(); val mid = last.path[last.path.size / 2]
            ex = ex + Hazard("alternate split", mid, 0.5)
            val r = engine.route(RouteReq(listOf(from, to), mode, ex, walkKmh)) ?: continue
            if (got.none { kotlin.math.abs(it.km - r.km) < 0.05 }) got += r
        }
        return got.sortedBy { it.min }.take(n)   // n: starting value 3 (Chris's green/yellow/red); more only if asked
    }
    /** Closest reachable family member by engine time; else nearest staffed fire station / shelter. */
    fun target(engine: RoadEngine, me: LatLon, members: List<Pair<String, LatLon>>, hot: List<Hotspot>, mode: TravelMode, excludes: List<Hazard>): Target? {
        if (members.isNotEmpty()) engine.matrix(listOf(me), members.map { it.second }, mode, excludes)?.get(0)
            ?.withIndex()?.filter { it.value != null }?.minByOrNull { it.value!! }?.let { return Target(members[it.index].first, members[it.index].second) }
        // 0.6.14: 25 is a starting value; widens (25 -> 100 -> all) when none is reachable, and says so (Plans.note).
        val pool = hot.filter { it.cat in SAFE_CATS }.sortedBy { haversineKm(me, it.at) }
        for (n in (listOf(CAND_START, 100).filter { it < pool.size } + pool.size).distinct()) {
            val t = pick(engine, me, pool.take(n), mode, excludes)
            if (t != null) { note = if (n > CAND_START) "searched ${minOf(n, pool.size)} places (widened from $CAND_START)" else null; return t } }
        note = "no reachable safe place among ${pool.size}"; return null
    }
    const val CAND_START = 25; const val ROUTES_START = 3
    /** Last widening note, shown in the destination sheet ("Why this route"). */
    @Volatile var note: String? = null
    private fun pick(engine: RoadEngine, me: LatLon, cand: List<Hotspot>, mode: TravelMode, excludes: List<Hazard>): Target? {
        if (cand.isEmpty()) return null
        // Ranked: each step down the user's list costs 15% more time, so a preferred category wins when close.
        return engine.matrix(listOf(me), cand.map { it.at }, mode, excludes)?.get(0)?.withIndex()?.filter { it.value != null }
            ?.minByOrNull { it.value!! * (1 + 0.15 * Tunables.safeRank(cand[it.index].cat).coerceAtMost(10)) }?.let { Target(cand[it.index].name, cand[it.index].at) }
    }
}

/** User profile for destination choice: the user's real saved Home / Work (null = unset, never substituted). */
data class Profile(val home: LatLon?, val work: LatLon?, val workLabel: String)

/** Flexible destination selector (logic layer only; the engine still does all routing). */
object Destination {
    /** 0.6.87 no-fakes #1 + 0.6.97 H0-1: the user's real Home (HomeStore) and Work, in every build. No seeded sample profile. */
    fun profile(home: LatLon?, work: LatLon?): Profile = Profile(home, work, Places.WORK)
    /** Kinds offered for this profile: HOME / JOB_SITE are skipped while unset. */
    fun kinds(p: Profile): List<Kind> = Kind.values().filter { (it != Kind.HOME || p.home != null) && (it != Kind.JOB_SITE || p.work != null) }
    enum class Kind(val label: String) { FAMILY_MEET("Family meeting point"), JOB_SITE("Job site"), HOME("Home"), SAFE_OUTSIDE("Safest space outside town"), NEAREST_SAFE("Nearest staffed station / shelter") }
    data class Choice(val kind: Kind, val target: Plans.Target, val reason: String)
    val NEAR_KM get() = Tunables.nearKm; val FAMILY_NEAR_KM get() = Tunables.familyNearKm; val OUT_OF_STATE_KM get() = Tunables.outOfStateKm; val OUTSIDE_TOWN_KM get() = Tunables.outsideTownKm   // 0.6.15 item 6
    /**
     * Order: family nearby -> meet (earthquake: toward each other); in the semi at work -> job site; at/near home -> home;
     * family out of state -> safest space outside town; else nearest staffed station / shelter. [forced] = user override.
     */
    fun choose(engine: RoadEngine, me: LatLon, mode: TravelMode, profile: Profile, family: List<Pair<String, LatLon>>, hot: List<Hotspot>,
               excludes: List<Hazard>, earthquake: Boolean, forced: Kind? = null): Choice? {
        val near = family.filter { haversineKm(me, it.second) <= FAMILY_NEAR_KM }
        val allFar = family.isNotEmpty() && family.all { haversineKm(me, it.second) >= OUT_OF_STATE_KM }
        val whyFam = if (allFar) "family is out of state" else if (family.isEmpty()) "no family linked" else "family not nearby"
        fun meet(): Choice? { val t = Plans.target(engine, me, near, emptyList(), mode, excludes) ?: return null
            val who = t.label.substringBefore(" (")
            val m = if (earthquake) Reunion.meetPointRoad(engine, me, t.at, mode, hot, excludes) else null
            return Choice(Kind.FAMILY_MEET, if (m != null) Plans.Target("Meet $who at ${m.name}", m.at, meet = true) else Plans.Target(t.label, t.at),
                if (m != null) "because $who is nearby (earthquake: both route toward each other)" else "because $who is nearby") }
        fun job() = profile.work?.let { Choice(Kind.JOB_SITE, Plans.Target(profile.workLabel, it), "because you're in the truck at work") }
        fun home() = profile.home?.let { Choice(Kind.HOME, Plans.Target("Home", it), "because you're near home and $whyFam") }
        fun outside(): Choice? { val pool = hot.filter { it.cat in Plans.SAFE_CATS && haversineKm(me, it.at) in OUTSIDE_TOWN_KM..80.0 }
                .sortedByDescending { h -> excludes.minOfOrNull { haversineKm(h.at, it.at) } ?: 99.0 }
            // 0.6.14: 10 sites is a starting value; widens to 40 and says so.
            for (n in listOf(10, 40)) { val cand = pool.take(n); if (cand.isEmpty()) return null
                val m = engine.matrix(listOf(me), cand.map { it.at }, mode, excludes)?.get(0) ?: return null
                val i = cand.indices.firstOrNull { m[it] != null }
                if (i != null) return Choice(Kind.SAFE_OUTSIDE, Plans.Target(cand[i].name, cand[i].at), "because $whyFam — safest reachable space outside town" + if (n > 10) " (searched $n sites)" else "")
                if (pool.size <= n) return null }
            return null }
        fun nearest(): Choice? = Plans.target(engine, me, emptyList(), hot, mode, excludes)?.let { Choice(Kind.NEAREST_SAFE, it, "because $whyFam") }
        forced?.let { k -> return (when (k) { Kind.FAMILY_MEET -> meet(); Kind.JOB_SITE -> job(); Kind.HOME -> home(); Kind.SAFE_OUTSIDE -> outside(); Kind.NEAREST_SAFE -> nearest() })
            ?.let { it.copy(reason = "your choice (override)") } }
        if (near.isNotEmpty()) meet()?.let { return it }
        profile.work?.let { w -> if (mode == TravelMode.SEMI && haversineKm(me, w) <= NEAR_KM) return job() }
        profile.home?.let { h -> if (haversineKm(me, h) <= NEAR_KM) return home() }
        if (allFar) outside()?.let { return it }
        return nearest()
    }
}

/** Engine per travel mode (config). Default Valhalla for all until tinkabot's DFW benchmark picks a winner per mode. Offline only. */
object EngineConfig { val DEFAULT: Map<TravelMode, String> = mapOf(TravelMode.FOOT to "Valhalla", TravelMode.BIKE to "Valhalla", TravelMode.ENGINE to "Valhalla", TravelMode.SEMI to "Valhalla")
    const val FALLBACK = "GraphHopper"   // foot/bike/car profiles; not installed on the phone yet
}
/** Dispatches each request to the configured engine for its mode; falls back to Valhalla (then the caller's estimate) if missing. */
class ModeRouter(private val engines: Map<String, RoadEngine>, private val byMode: Map<TravelMode, String> = EngineConfig.DEFAULT) : RoadEngine {
    override val name get() = byMode.values.distinct().joinToString("/") { n -> if (n in engines) n else "$n (not installed)" }
    private fun pick(m: TravelMode) = engines[byMode[m] ?: "Valhalla"] ?: engines["Valhalla"] ?: engines.values.first()
    override fun route(r: RouteReq) = pick(r.mode).route(r)
    override fun routes(r: RouteReq) = pick(r.mode).routes(r)
    override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = pick(mode).matrix(sources, targets, mode, excludes, walkKmh)
}

/** Semi defaults (SAMPLE, user-editable): 13'6" tall, 80,000 lb, 53' trailer (~72' overall), 5 axles. */
data class Truck(val heightFt: Double = 13.5, val weightLb: Double = 80_000.0, val trailerFt: Double = 53.0, val axles: Int = 5) {
    val heightM get() = heightFt * 0.3048
    val weightT get() = weightLb * 0.000453592
    val lengthM get() = (trailerFt + 19.0) * 0.3048   // tractor ~19 ft
    /** GraphHopper fallback mirror (custom_model): block low/weak/short-limited roads and residential cut-throughs. */
    fun ghCustomModel() = """{"priority":[{"if":"max_height < $heightM || max_weight < $weightT || max_length < $lengthM","multiply_by":"0"},""" +
        """{"if":"road_class == RESIDENTIAL || road_class == SERVICE || road_class == LIVING_STREET","multiply_by":"0.1"}]}"""
}

/** Never auto-reroute: new hazard data only produces a SUGGESTION the user must accept. */
object RerouteAdvice {
    data class Suggestion(val urgent: Boolean, val reason: String, val deltaMin: Double)
    fun check(current: RoadRoute?, candidate: RoadRoute?, newHazards: List<Hazard>): Suggestion? {
        if (current == null || newHazards.isEmpty()) return null
        val blocking = newHazards.filter { z -> current.path.any { haversineKm(it, z.at) <= z.radiusKm } }
        val names = (blocking.ifEmpty { newHazards }).joinToString { it.name.substringBefore(" (") }
        if (candidate == null) return if (blocking.isEmpty()) null else Suggestion(true, "current route is BLOCKED by $names — no alternative road route", Double.NaN)
        val d = candidate.min - current.min
        if (blocking.isEmpty() && kotlin.math.abs(d) < 1 && kotlin.math.abs(candidate.km - current.km) < 0.1) return null
        return Suggestion(blocking.isNotEmpty(), if (blocking.isNotEmpty()) "current route is BLOCKED by $names" else "new hazard: $names", d)
    }
}

/** Yellow (soft) obstacles: a penalty, never a block. Emulated with the engine: avoid them only if that costs <= PENALTY_MIN each. */
object SoftPenalty {
    const val PENALTY_MIN = 10.0
    fun crossed(r: RoadRoute, soft: List<Hazard>) = soft.filter { z -> r.path.any { haversineKm(it, z.at) <= z.radiusKm } }
    /** Returns a better route that avoids soft obstacles, or null to keep [base]. */
    fun prefer(engine: RoadEngine, base: RoadRoute, req: RouteReq, soft: List<Hazard>): RoadRoute? {
        val hit = crossed(base, soft); if (hit.isEmpty()) return null
        val alt = engine.route(req.copy(excludes = req.excludes + hit)) ?: return null
        return if (alt.min <= base.min + PENALTY_MIN * hit.size) alt else null
    }
}

/** Driver-reported semi no-go (low clearance, weight limit, blocked, couldn't turn, other). Stored locally + store-and-forward. */
data class NoGo(val id: String, val at: LatLon, val road: String, val direction: String, val reason: String, val reporter: String,
                val tier: String = "A0", val authorityVerified: Boolean = false, val timeMs: Long, val cleared: Boolean = false)
/**
 * Trust weighting (isolated so it can change): 1 driver = REPORTED (yellow, soft penalty); 2+ independent drivers, or one
 * A2+ / verified authority = CONFIRMED (red, hard exclude for all semis). Reports expire after EXPIRE_MS unless re-confirmed.
 */
object NoGoTrust {
    val EXPIRE_MS get() = (Tunables.noGoExpireH * 3_600_000L).toLong();   // 0.6.15 item 6
    const val SAME_KM = 0.15
    val REASONS = listOf("Low clearance", "Weight limit", "Blocked", "Couldn't turn", "Other")
    enum class State { REPORTED, CONFIRMED }
    data class Group(val key: NoGo, val reports: List<NoGo>, val state: State) {
        val drivers get() = reports.map { it.reporter }.distinct().size
        val newestMs get() = reports.maxOf { it.timeMs }
        fun label(now: Long) = (if (state == State.CONFIRMED) "NO-GO confirmed" else "reported") + " ($drivers driver${if (drivers == 1) "" else "s"}) · ${key.reason} · newest ${DataAge.of(newestMs, now)}"
        fun hazard() = Hazard("Semi no-go: ${key.road} (${key.reason})", key.at, SAME_KM, newestMs)
    }
    fun groups(all: List<NoGo>, now: Long): List<Group> {
        val live = all.filter { !it.cleared && now - it.timeMs < EXPIRE_MS }
        val out = ArrayList<Group>(); val used = HashSet<String>()
        for (r in live.sortedBy { it.timeMs }) { if (r.id in used) continue
            val g = live.filter { it.id !in used && it.direction == r.direction && haversineKm(it.at, r.at) <= SAME_KM }; g.forEach { used += it.id }
            val trusted = g.any { it.authorityVerified || (runCatching { ATier.valueOf(it.tier) }.getOrNull()?.ordinal ?: 0) >= ATier.A2.ordinal }
            out += Group(g.maxBy { it.timeMs }, g, if (trusted || g.map { it.reporter }.distinct().size >= 2) State.CONFIRMED else State.REPORTED) }
        return out
    }
    fun hard(all: List<NoGo>, now: Long) = groups(all, now).filter { it.state == State.CONFIRMED }.map { it.hazard() }
    fun soft(all: List<NoGo>, now: Long) = groups(all, now).filter { it.state == State.REPORTED }.map { it.hazard() }
}

/** 0.6.10 destination texts: map pin label and the one-line destination bar (distances via Us = US units by default). */
object DestLabel {
    private fun split(label: String): Pair<String, String?> { val i = label.indexOf(" at "); return if (i > 0) label.substring(0, i) to label.substring(i + 4) else label to null }
    fun pin(label: String): String { val (who, where) = split(label); return (if (ClosedPolicy.isClosed(label)) "⚠ CLOSED · " else "") + who.uppercase() + (where?.let { " · $it" } ?: "") }
    fun bar(label: String, km: Double?, min: Double?, estimate: Boolean): String { val (who, where) = split(label)
        return "To: $who" + (where?.let { " · $it" } ?: "") + (km?.let { " · ${Us.dist(it)}" } ?: "") +
            (min?.let { if (it < Double.MAX_VALUE) " · green %.0f min".format(it) else " · no route" } ?: "") + if (estimate) " (estimate)" else "" }
}

/** 0.6.11 travel-mode switch notice texts. */
object RerouteNotice {
    const val TIMEOUT_MS = 60_000L
    fun mode(label: String) = label.substringBefore(" (")
    fun working(label: String) = "Rerouting for ${mode(label)}… please wait a moment, don't close the app."
    /** vc114 RC4/dPlan (Saxon §3): the mode switch is done when YOUR plan (BUG_OUT only) and the map sample have each
     *  completed again since the switch. Compared as completion counters: produceState drops equal results, so an
     *  equal Pair / equal Plan / null -> null never changed identity and the 60 s banner fired falsely. */
    fun cleared(bugOut: Boolean, planGen: Int, planAtSwitch: Int, sampleGen: Int, sampleAtSwitch: Int) =
        (!bugOut || planGen != planAtSwitch) && sampleGen != sampleAtSwitch
    fun failed(label: String) = "Couldn't reroute for ${mode(label)} in ${TIMEOUT_MS / 1000} s. Showing the last routes; try again or pick another mode. (tap to dismiss)"
}

/**
 * 0.6.12 CLOSED places (Chris, final): ALLOWED as meeting points/targets for ALL tiers (incl. tier 0 and family). No skip.
 * A clear CLOSED warning is always shown (destination bar, pin, BUG OUT card) and audit-logged.
 */
object ClosedPolicy {
    fun isClosed(label: String) = Regex("\\bCLOSED\\b").containsMatchIn(label)
    /** "Meet Mia at Dottie Lynn Recreation Center (cap 100, CLOSED)" -> "Dottie Lynn Recreation Center" */
    fun place(label: String) = label.substringAfter(" at ").substringBefore(" (").trim()
    fun warning(label: String) = "CLOSED: ${place(label)} — destination kept; check before you go"
    data class Result(val choice: Destination.Choice?, val warning: String?)
    fun apply(hot: List<Hotspot>, pick: (List<Hotspot>) -> Destination.Choice?): Result {
        val c = pick(hot) ?: return Result(null, null)
        return Result(c, if (isClosed(c.target.label)) warning(c.target.label) else null)
    }
}

/** 0.6.12 venue capacity: maxOccupancy (null = unknown; feed text like "cap 100", or a staff-set cap) + assigned/incoming count.
 *  Caps are DYNAMIC starting points, never walls: no hard stop at any percentage, nobody is ever blocked or skipped. */
object Capacity {
    /** Early-warning threshold, % of cap. A configurable starting value (Settings), not a constant. */
    var earlyPct: Int = 80
    fun maxOccupancy(name: String): Int? = Regex("\\bcap (\\d+)").find(name)?.groupValues?.get(1)?.toIntOrNull()
    fun label(max: Int?, assigned: Int) = "cap ${max ?: "unknown"} · $assigned assigned"
    fun overText(max: Int, assigned: Int) = "Over capacity: $assigned/$max"
    fun approachingText(max: Int, total: Int, incoming: Int) = "Approaching cap: $total/$max, $incoming more incoming"
    enum class Action { OK, APPROACHING, OVER }
    /** Chris 2026-10-13: never block or skip because of the cap. APPROACHING / OVER -> warn the user AND alert the venue's staff. */
    fun policy(max: Int?, total: Int, pct: Int = earlyPct): Action = when {
        max == null || max <= 0 -> Action.OK
        total > max -> Action.OVER
        total * 100 >= max * pct -> Action.APPROACHING
        else -> Action.OK }
}

/** Venue name from a report/feature target ("Hotspot: Name (cap 100) @ ..."). */
fun venueOf(target: String) = ClosedPolicy.place(target.substringAfter(": ").substringBefore(" @"))

/** Staff-set cap for a venue (station view). Audit-logged by the caller. */
data class CapOverride(val cap: Int, val by: String, val timeMs: Long)

/** Early warnings to a venue's STAFF (any venue type). Station-staff priority, store-and-forward.
 *  One message per venue, replaced in the queue when the state/count changes; nothing re-sent while unchanged. */
class StaffAlerts {
    private val last = mutableMapOf<String, Pair<Capacity.Action, Int>>()
    val current = mutableMapOf<String, String>()          // venue -> latest alert text (staff/station view)
    companion object {
        val PRIORITY = AuthorityTier.FIRE_EMS                // same priority as a station-staff message
        fun text(excess: Int) = "Heads up: $excess more ${if (excess == 1) "person" else "people"} incoming with nowhere else to go."
        fun id(venue: String) = "venue-staff-alert:$venue"
    }
    /** [here] = people already there (latest headcount, 0 if unknown); [incoming] = people assigned/en route. */
    fun update(venue: String, max: Int?, here: Int, incoming: Int, now: Long, origin: String, drill: Boolean, pct: Int = Capacity.earlyPct): SyncDelta? {
        val total = here + incoming; val a = Capacity.policy(max, total, pct)
        val prev = last[venue]
        if (prev == null && a == Capacity.Action.OK) return null
        if (prev == (a to total)) return null
        last[venue] = a to total
        val t = when (a) {
            Capacity.Action.OVER -> text(total - max!!)
            Capacity.Action.APPROACHING -> Capacity.approachingText(max!!, total, incoming)
            Capacity.Action.OK -> "Update: below the early-warning level now ($total/${max ?: "?"})." }
        if (a == Capacity.Action.OK) current.remove(venue) else current[venue] = t
        return SyncDelta("VenueStaffAlert", id(venue), "upsert", SyncPayload.encode("venue" to venue, "max" to max, "total" to total, "text" to t), PRIORITY, now, origin, drill)
    }
}
