package com.skiiwa.bugout

/*
 * Data layer. Kept behind BugOutRepository so tinkabot's data-format/delta spec
 * (pending PR under bug-out-toolset/) can replace SeedRepository without touching UI.
 * SAMPLE data sits in the Dallas-Fort Worth Metroplex on real roads/bridges (coords approximate).
 * The user's own position/home come from GPS / Settings, never from this file.
 */
enum class ItemType(val label: String, val argb: Long) {
    SUPPLY("Supply", 0xFF33CC33), EQUIPMENT("Equipment", 0xFF3399FF),
    VEHICLE("Vehicle", 0xFFFFAA00), SKILL("Skill", 0xFFAA55FF)
}

data class LatLon(val lat: Double, val lng: Double)
data class Item(val id: Int, val type: ItemType, val name: String, val qty: Int, val at: LatLon, val owner: String)
data class Cluster(val at: LatLon, val place: String, val items: List<Item>)

enum class RouteState(val label: String, val color: String, val dashed: Boolean) {
    GO_VETTED("GO · vetted", "#2ECC71", false), GO_GROUND("GO · ground", "#2ECC71", true),
    CAUTION("CAUTION", "#FDD835", false)   /* 0.6.53 #14: routes are green / yellow / red; amber is hazards only */, BLOCKED("BLOCKED", "#E53935", false)
}
data class RouteInfo(val id: String, val state: RouteState, val via: String, val note: String, val path: List<LatLon>,
                     val stale: Boolean = false, val staleLabel: String = "", val verifiedAtMs: Long? = null, val flags: Int = 0)

/** Route state is COMPUTED against current hazards, never trusted from a hardcoded "GO · vetted" (tinkabot).
 *  A seed/ground state can only make a route worse, never better. */
object RouteVetting {
    const val MARGIN_KM = 0.3
    private fun worse(a: RouteState, b: RouteState) = if (a.ordinal >= b.ordinal) a else b
    fun evaluate(r: RouteInfo, hazards: List<Hazard>): RouteInfo {
        val segs = r.path.zipWithNext()
        val hit = hazards.filter { z -> segs.any { (p, q) -> crossesHazard(p, q, z) } }
        val near = hazards.filter { z -> z !in hit && segs.any { (p, q) -> HotspotFilter.distToSegmentKm(z.at, p, q) <= z.radiusKm + MARGIN_KM } }
        val computed = when { hit.isNotEmpty() -> RouteState.BLOCKED; near.isNotEmpty() -> RouteState.CAUTION; else -> RouteState.GO_VETTED }
        val floor = if (r.state == RouteState.GO_VETTED) RouteState.GO_VETTED else r.state
        val st = worse(computed, floor)
        val note = when {
            hit.isNotEmpty() -> "Crosses " + hit.joinToString { it.name.substringBefore(" (") }
            near.isNotEmpty() -> "Hazard within ${Us.dist(MARGIN_KM)}: " + near.joinToString { it.name.substringBefore(" (") }
            st == RouteState.GO_VETTED -> "Computed: clear of ${hazards.size} hazards with ${Us.dist(MARGIN_KM)} margin"
            else -> r.note }
        return r.copy(state = st, note = note)
    }
}
data class Hazard(val name: String, val at: LatLon, val radiusKm: Double, val timeMs: Long? = null, val lethal: Boolean = false,
                  /** 0.6.95 Q8c: debug screenshot hazards only; the plate reads "TEST · …" (TestHazards). Never true in src/main or src/release. */ val isTest: Boolean = false)

/** 0.6.64 (DV REVIEW-0.6.63 S1-1): hazard AREA fill + 2 dp outline, drawn under the routes. Amber #E69F00 for hazards; red-orange
 *  #D55E00 only for a LABELLED lethal/SOS area (alpha +0.04). Night Ops dims the outline to 80%. Never an unlabeled red fill. */
object HazardFill {
    const val AMBER = "#E69F00"; const val LETHAL = "#D55E00"; const val OUTLINE_DP = 2f
    fun alpha(themeId: String?, lethal: Boolean): Float { val a = when (themeId) { "light", "da-vinci" -> 0.22f; "field-map", "functional-locked" -> 0.24f; "night-ops" -> 0.12f; else -> 0.18f }
        return if (lethal) a + 0.04f else a }
    fun outlineOpacity(themeId: String?) = if (themeId == "night-ops") 0.8f else 1f
    fun color(h: Hazard) = if (h.lethal && h.name.isNotBlank()) LETHAL else AMBER }

object Dfw {
    val CENTER = LatLon(32.7767, -96.7970)          // Downtown Dallas: demo fallback + demo extract center
    val REUNION = LatLon(32.7755, -96.8089)         // Reunion Tower
    val BISHOP_ARTS = LatLon(32.7487, -96.8282)     // Bishop Arts, Oak Cliff
    val SUNDANCE = LatLon(32.7555, -97.3308)        // Sundance Square, Fort Worth
}

interface BugOutRepository {
    fun items(): List<Item>
    fun routes(): List<RouteInfo>
    fun hazards(): List<Hazard>
    fun places(): Map<LatLon, String>
    fun clusters(): List<Cluster> =
        items().groupBy { it.at }.map { (at, list) -> Cluster(at, places()[at] ?: "", list) }
}

object SeedRepository : BugOutRepository {
    private val seed = listOf(
        Item(1, ItemType.SUPPLY, "Water 20L", 4, Dfw.REUNION, "me"),
        Item(2, ItemType.EQUIPMENT, "Radio/Starlink kit", 1, Dfw.REUNION, "me"),
        Item(3, ItemType.VEHICLE, "Dirt bike", 1, Dfw.BISHOP_ARTS, "Sam"),
        Item(4, ItemType.SKILL, "EMT", 1, Dfw.BISHOP_ARTS, "Sam"),
        Item(5, ItemType.SUPPLY, "Food (7 day)", 3, Dfw.SUNDANCE, "Ruth"),
        Item(6, ItemType.SKILL, "Mechanic", 1, Dfw.SUNDANCE, "Ruth"),
    )
    /** Family members and last-known spot (sample). */
    fun family() = listOf("Ruth" to Dfw.SUNDANCE)
    override fun items() = seed
    override fun places() = mapOf(Dfw.REUNION to "Reunion Tower", Dfw.BISHOP_ARTS to "Bishop Arts", Dfw.SUNDANCE to "Sundance Square")
    override fun hazards() = listOf(Hazard("Riots (sample)", LatLon(32.7840, -96.7830), 1.2)) // Deep Ellum
    override fun routes() = listOf(
        RouteInfo("A", RouteState.GO_VETTED, "I-30 west to Fort Worth", "pending computation", listOf(
            LatLon(32.7760, -96.8100), LatLon(32.7650, -96.8450), LatLon(32.7590, -96.8700), LatLon(32.7580, -96.9900),
            LatLon(32.7550, -97.1100), LatLon(32.7520, -97.2300), LatLon(32.7555, -97.3308))),
        RouteInfo("D", RouteState.GO_GROUND, "Ronald Kirk Pedestrian Bridge", "Maria R., 3 min ago · not system-vetted", listOf(
            LatLon(32.7745, -96.8128), LatLon(32.7700, -96.8200))),
        RouteInfo("B", RouteState.CAUTION, "Houston St Viaduct", "Hazard within margin", listOf(
            LatLon(32.7690, -96.8095), LatLon(32.7550, -96.8170))),
        RouteInfo("C", RouteState.BLOCKED, "Margaret Hunt Hill Bridge", "Road blocked by crowd (Ruth, A0)", listOf(
            LatLon(32.7843, -96.8180), LatLon(32.7905, -96.8285))),
    )
}

/** Scenarios. EARTHQUAKE is the default. Sample hazards sit on real DFW bridges/roads (coords approximate). */
enum class Scenario(val label: String, val hazards: List<Hazard>, val outages: String,
                    val type: IncidentType? = null, val magnitude: Double? = null, val radiusMi: Double? = null,
                    val cause: Cause = Cause.UNKNOWN) {
    EARTHQUAKE("Earthquake", listOf(
        Hazard("Margaret Hunt Hill Bridge (sample: quake damage)", LatLon(32.7874, -96.8232), 0.35),
        Hazard("I-30/I-35E Mixmaster (sample: quake damage)", LatLon(32.7695, -96.8065), 0.4),
        Hazard("Commerce St Bridge (sample: quake damage)", LatLon(32.7745, -96.8170), 0.25),
        Hazard("I-35W at I-30, Fort Worth (sample: road damage)", LatLon(32.7395, -97.3200), 0.4)),
        "Power: OUT · Cell: OUT · Water: OUT (simulated)", IncidentType.EARTHQUAKE, magnitude = 8.0, cause = Cause.NATURAL),
    RIOTS("Riots", listOf(Hazard("Riots (sample)", LatLon(32.7840, -96.7830), 1.2)), "Utilities: normal (simulated)", IncidentType.RIOT, radiusMi = 0.75),
    NUCLEAR("Nuclear (worst case)", emptyList(), "Utilities: unknown (simulated)", IncidentType.POWER_PLANT_FAILURE, radiusMi = 10.0),  // NRC 10-mile plume EPZ
    PANDEMIC("Pandemic", emptyList(), "Utilities: normal (simulated)"),
    // 0.6.15 (A11, intake 11): type by what happened, cause separately. These drills are attacks, so cause = ATTACK.
    GRID("Grid attack", emptyList(), "Power: OUT (simulated)", IncidentType.GRID_OUTAGE, cause = Cause.ATTACK),
    WATER("Water attack", emptyList(), "Water: OUT (simulated)", IncidentType.WATER_OUTAGE, cause = Cause.ATTACK),
    EMP("EMP", emptyList(), "Power: OUT · Cell: OUT (simulated)", IncidentType.SPACE_WEATHER_EMP, cause = Cause.ATTACK);
    fun incident() = Incident(type, label, magnitude = magnitude, radiusMi = radiusMi, cause = cause)
}

/** Map center rule: GPS fix, else saved home, else DFW demo area. Never a hard-coded personal city. */
fun mapCenter(gps: LatLon?, home: LatLon?): LatLon = gps ?: home ?: Dfw.CENTER

/** Trigger state machine: simulated 911 test drives NORMAL -> ALERT -> BUG_OUT. */
enum class Phase { NORMAL, ALERT, BUG_OUT }
fun next(phase: Phase, simulated911: Boolean): Phase = when {
    simulated911 && phase == Phase.NORMAL -> Phase.ALERT
    simulated911 && phase == Phase.ALERT -> Phase.BUG_OUT
    else -> phase
}
