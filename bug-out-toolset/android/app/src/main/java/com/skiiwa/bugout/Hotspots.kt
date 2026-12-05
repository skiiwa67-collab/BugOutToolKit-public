package com.skiiwa.bugout

import android.content.Context
import org.json.JSONObject
import kotlin.math.*

/*
 * Real hotspots in the DFW sample bounds (Weatherford–Denton–Terrell–Hillsboro/Corsicana),
 * extracted from OpenStreetMap (Protomaps build 2026-10-13, ODbL). See assets/hotspots.geojson.
 * Reachability is an ESTIMATE: great-circle distance x ROAD_FACTOR at tier speed. Not yet true road routing.
 */
enum class TravelMode(val name0: String, val kmh: Double) {
    FOOT("Foot", 5.0), BIKE("Bike", 15.0), ENGINE("Car", 40.0), SEMI("Semi", 40.0);
    val label get() = "$name0 (${Us.speed(kmh)})"
}
/** 0.6.22 (Perseus #9): Setting, warns outside 1.0-2.5 (never clamps). */
var ROAD_FACTOR = 1.4
    set(v) { field = v; Tunables.warnRange("roadFactor", v, 1.0, 2.5) }
/** 0.6.14: a Settings starting value (default 120), not a wall; spots beyond it are shown flagged "over 2 h". */
val MAX_MINUTES: Double get() = Tunables.maxMin

data class Hotspot(val cat: String, val name: String, val at: LatLon, val src: String) {
    /** First-class venue capacity; null = unknown. */
    val maxOccupancy: Int? get() = Capacity.maxOccupancy(name)
}
data class Reach(val h: Hotspot, val km: Double, val min: Double, val ok: Boolean)

fun haversineKm(a: LatLon, b: LatLon): Double {
    val r = 6371.0; val dLat = Math.toRadians(b.lat - a.lat); val dLng = Math.toRadians(b.lng - a.lng)
    val s = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
    return 2 * r * asin(sqrt(s))
}
fun reach(from: LatLon, h: Hotspot, tier: TravelMode): Reach {
    val km = haversineKm(from, h.at) * ROAD_FACTOR; val min = km / tier.kmh * 60
    return Reach(h, km, min, min <= MAX_MINUTES)
}
/** Straight segment passes within a hazard radius (equirectangular approx, fine at city scale). */
fun crossesHazard(a: LatLon, b: LatLon, z: Hazard): Boolean {
    val k = cos(Math.toRadians(z.at.lat)) * 111.0
    val ax = (a.lng - z.at.lng) * k; val ay = (a.lat - z.at.lat) * 111.0
    val bx = (b.lng - z.at.lng) * k; val by = (b.lat - z.at.lat) * 111.0
    val dx = bx - ax; val dy = by - ay; val t = (-(ax * dx + ay * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
    return hypot(ax + t * dx, ay + t * dy) < z.radiusKm
}

object Hotspots {
    @Volatile private var cache: List<Hotspot>? = null
    fun load(ctx: Context): List<Hotspot> = cache ?: run {
        val fs = JSONObject(ctx.assets.open("hotspots.geojson").bufferedReader().readText()).getJSONArray("features")
        (0 until fs.length()).map { i ->
            val f = fs.getJSONObject(i); val c = f.getJSONObject("geometry").getJSONArray("coordinates"); val p = f.getJSONObject("properties")
            Hotspot(recat(p.getString("cat"), p.optString("name")), p.optString("name"), LatLon(c.getDouble(1), c.getDouble(0)), p.optString("src"))
        }.also { cache = it }
    }
    /** Engine-timed suggestions: candidates within the tier's max straight radius, real times from the Valhalla matrix. */
    fun suggestRoad(engine: RoadEngine, all: List<Hotspot>, from: LatLon, tier: TravelMode, excludes: List<Hazard>, n: Int = 3, cand: Int = 25): List<Reach> {
        val maxKm = tier.kmh * MAX_MINUTES / 60.0
        // 0.6.14: schools/worship included (toggle), ranked lower; candidates beyond the time limit kept, flagged.
        val pool = all.filter { included(it) && it.cat in LABELS }.map { it to haversineKm(from, it.at) }.sortedBy { it.second }
        val c = (pool.filter { it.second <= maxKm }.take(cand).ifEmpty { pool.take(minOf(cand, Tunables.minCandidates))   /* 0.6.15 item 6 */ }).map { it.first }
        if (c.isEmpty()) return emptyList()
        val m = engine.matrix(listOf(from), c.map { it.at }, tier, excludes) ?: return emptyList()
        return c.indices.mapNotNull { j -> m[0][j]?.let { s -> Reach(c[j], haversineKm(from, c[j].at), s / 60, s / 60 <= MAX_MINUTES) } }
            .sortedWith(rankOrder()).take(n)
    }
    /** Sewage lift stations / wastewater are NOT water sources: moved out of the water layer (kept in the DB as "sewage"). */
    val SEWAGE = Regex("(?i)lift station|sewage|sewer|wastewater|waste water|lift stn|wwtp")
    fun recat(cat: String, name: String) = if (cat == "water" && SEWAGE.containsMatchIn(name)) "sewage" else cat
    /** Spread people across the top-k nearby suggestions instead of all to the single nearest (seed = this device). */
    fun spread(suggestions: List<Reach>, seed: String, k: Int = 3): Reach? =
        suggestions.take(k).takeIf { it.isNotEmpty() }?.let { it[Math.floorMod(seed.hashCode(), it.size)] }
    /** 0.6.54 (Perseus): a missing or unknown category shows as "Other", never "null". */
    fun label(cat: String?) = LABELS[cat] ?: "Other"
    val LABELS = mapOf("fire" to "Fire station", "police" to "Police", "hospital" to "Hospital", "school" to "School",
        "church" to "Place of worship", "lake" to "Lake / reservoir", "bigbox" to "Big-box store", "rec" to "Rec / sports center",
        "community" to "Community center", "shelter" to "Social facility (incl. shelters)", "stadium" to "Stadium", "fairground" to "Fairground",
        "power" to "Power plant", "water" to "Water / pumping station", "nss_shelter" to "Shelter (FEMA NSS)", "substation" to "Substation")
    /** Colors come from Da Vinci v3 palette (base). */
    val COLORS: Map<String, String> get() = LABELS.keys.associateWith { Palette.of(it).base }
    /** Suggestions only: nearest reachable hotspots whose straight approach avoids every hazard. */
    fun suggest(all: List<Hotspot>, from: LatLon, tier: TravelMode, hazards: List<Hazard>, n: Int = 8) =
        all.asSequence().filter { included(it) }.map { reach(from, it, tier) }
            .filter { r -> hazards.none { crossesHazard(from, r.h.at, it) } }.sortedWith(rankOrder()).take(n).toList()
    fun included(h: Hotspot) = Tunables.schoolsWorship || h.cat !in Tunables.LOW_RANK
    /** Within the time limit first, then normal before school/worship, then by time. */
    fun rankOrder() = compareBy<Reach>({ if (it.ok) 0 else 1 }, { if (it.h.cat in Tunables.LOW_RANK) 1 else 0 }, { it.min })
    /** Display notes: "check if open" for schools/worship, "over 2 h" past the limit. */
    fun notes(r: Reach) = listOfNotNull(if (r.h.cat in Tunables.LOW_RANK) Tunables.CHECK_OPEN else null, if (!r.ok) Tunables.overLabel() else null)
}

/** Display filter: keep the full DB on the phone, but only DRAW hotspots within walking distance of routes. */
object HotspotFilter {
    /** 0.6.14: Settings slider (default 0.5 mi); "show all nearby" widens to ALL_NEARBY_MI. */
    val WALK_KM get() = (if (Tunables.showAllNearby) Tunables.ALL_NEARBY_MI else Tunables.walkMi) / Us.MI_PER_KM
    fun distToSegmentKm(p: LatLon, a: LatLon, b: LatLon): Double {
        val k = kotlin.math.cos(Math.toRadians(p.lat)) * 111.0
        val ax = (a.lng - p.lng) * k; val ay = (a.lat - p.lat) * 111.0; val bx = (b.lng - p.lng) * k; val by = (b.lat - p.lat) * 111.0
        val dx = bx - ax; val dy = by - ay
        val t = (-(ax * dx + ay * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-12)).coerceIn(0.0, 1.0)
        return kotlin.math.hypot(ax + t * dx, ay + t * dy)
    }
    fun nearRoutes(all: List<Hotspot>, routes: List<List<LatLon>>, maxKm: Double = WALK_KM): List<Hotspot> {
        val segs = routes.filter { it.size >= 2 }.flatMap { it.zipWithNext() }
        if (segs.isEmpty()) return emptyList()
        val pad = maxKm / 111.0 * 1.5
        return all.filter { h ->
            segs.any { (a, b) ->
                h.at.lat in (minOf(a.lat, b.lat) - pad)..(maxOf(a.lat, b.lat) + pad) &&
                h.at.lng in (minOf(a.lng, b.lng) - pad * 1.3)..(maxOf(a.lng, b.lng) + pad * 1.3) &&
                distToSegmentKm(h.at, a, b) <= maxKm
            }
        }
    }

    /** Item 16: off-route station whose LATEST presence report has staff > 0 is shown anyway;
     *  an on-route station pinged with nobody there is kept but sorted last (never hidden as abandoned). */
    fun latestPresence(reports: List<Report>): Map<String, Report> =
        reports.filter { it.status == PRESENCE }.groupBy { it.target }.mapValues { (_, v) -> v.maxBy { it.timeMs } }
    fun withPresence(all: List<Hotspot>, onRoute: List<Hotspot>, reports: List<Report>): List<Hotspot> {
        val p = latestPresence(reports)
        val staffedOff = all.filter { h -> h !in onRoute && (p[h.name]?.staffing ?: 0) > 0 }
        return (onRoute + staffedOff).sortedBy { if (p[it.name]?.staffing == 0) 1 else 0 }
    }
}
