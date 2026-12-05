package com.skiiwa.bugout

/**
 * Battery "final card" (0.6.6). Predict time-to-empty from the measured drain; ~5 min before empty show a full-screen,
 * paper-and-pencil snapshot. 5% early warning. Without enough drain data: show at 2%, keep it up at 1%.
 */
class BatteryDrain {
    /** Times at which the level changed (pct, ms). Only the recent drops are used, so the estimate follows the current drain. */
    val changes = ArrayList<Pair<Int, Long>>()
    fun record(pct: Int, now: Long) {
        val last = changes.lastOrNull()
        if (last == null || pct != last.first) { if (last != null && pct > last.first) changes.clear(); changes += pct to now }   // charging resets
        while (changes.size > WINDOW + 1) changes.removeAt(0)
    }
    /** Minutes per percent over the last WINDOW drops, or null if fewer than MIN_DROPS drops seen. */
    fun minPerPct(): Double? {
        if (changes.size < MIN_DROPS + 1) return null
        val a = changes.first(); val b = changes.last(); val drop = a.first - b.first
        return if (drop <= 0) null else (b.second - a.second) / 60000.0 / drop
    }
    /** Predicted minutes to 0%, measured from now (counts down between level changes). */
    fun minutesLeft(pct: Int, now: Long): Double? { val r = minPerPct() ?: return null; val since = (now - changes.last().second) / 60000.0
        return (pct * r - since).coerceAtLeast(0.0) }
    companion object { const val WINDOW = 3; const val MIN_DROPS = 2 }
}

object FinalCardTrigger {
    const val FINAL_MIN = 5.0; const val EARLY_PCT = 5; const val FALLBACK_PCT = 2
    /** 0.6.58: a short drain estimate alone never raises the card on a well-charged phone (it showed at 100%). */
    const val MAX_FINAL_PCT = 10
    enum class Level { NONE, EARLY, FINAL }
    fun level(pct: Int?, minutesLeft: Double?): Level = when {
        pct == null -> Level.NONE
        minutesLeft != null && minutesLeft <= FINAL_MIN + 0.5 && pct <= MAX_FINAL_PCT -> Level.FINAL
        minutesLeft == null && pct <= FALLBACK_PCT -> Level.FINAL          // not enough drain data: 2%, kept up at 1%/0%
        pct <= EARLY_PCT -> Level.EARLY
        else -> Level.NONE
    }
}

/** Precomputed card contents (built in the background; showing it costs nothing). */
data class FinalCardData(val me: LatLon?, val family: List<String>, val dest: String, val waypoints: List<String>, val nearestSafe: String)

object Compass {
    fun bearing(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat); val p2 = Math.toRadians(b.lat); val dl = Math.toRadians(b.lng - a.lng)
        val y = kotlin.math.sin(dl) * kotlin.math.cos(p2); val x = kotlin.math.cos(p1) * kotlin.math.sin(p2) - kotlin.math.sin(p1) * kotlin.math.cos(p2) * kotlin.math.cos(dl)
        return (Math.toDegrees(kotlin.math.atan2(y, x)) + 360) % 360
    }
    private val PTS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    fun point(deg: Double) = PTS[((deg + 11.25) / 22.5).toInt() % 16]
    fun label(a: LatLon, b: LatLon) = bearing(a, b).let { "%s (%.0f°)".format(point(it), it) }
}

object FinalCards {
    fun build(me: LatLon?, family: List<FamilyMember>, lastMs: (FamilyMember) -> Long, destLabel: String?, dest: LatLon?, route: RoadRoute?,
              safe: Plans.Target?, maxSteps: Int = 8, anyNearest: Hotspot? = null): FinalCardData {
        fun ll(p: LatLon) = "%.5f, %.5f".format(p.lat, p.lng)
        val fam = family.map { m -> "${m.name.substringBefore(" (")}: ${ll(m.at)} (${m.place}) · updated ${clockLabel(lastMs(m))}" }
        val d = if (dest == null) "No destination set" else "${destLabel ?: "Destination"}: ${ll(dest)}" +
            (me?.let { " · ${Us.dist(haversineKm(it, dest))} straight, heading ${Compass.label(it, dest)}" } ?: "") +
            (route?.let { r -> " · by road ${Us.dist(r.km)} ~${r.min.toInt()} min" + if (r.estimate) " (ESTIMATE)" else "" } ?: "")
        // 0.6.14: never silently cut steps: all of them, or the first ones + "+N more steps" + the final turn (destination is above).
        val all = route?.steps?.filter { it.text.isNotBlank() }?.mapIndexed { i, s -> "${i + 1}. ${s.text} (${Us.dist(s.km)})" } ?: emptyList()
        val wp = if (all.size <= maxSteps) all else all.take(maxSteps - 1) + "+${all.size - maxSteps} more steps" + all.last()
        fun at(label: String, p: LatLon) = "$label: ${ll(p)}" + (me?.let { " · ${Us.dist(haversineKm(it, p))}, heading ${Compass.label(it, p)}" } ?: "")
        // Fallback: the nearest hotspot of any kind, with its heading.
        val sf = safe?.let { at(it.label, it.at) } ?: anyNearest?.let { at("Nearest place (${Hotspots.LABELS[it.cat] ?: it.cat}) ${it.name}", it.at) } ?: "none found offline"
        return FinalCardData(me, fam, d, wp, sf)
    }
}

/** 0.6.57 (Chris): the full turn-by-turn directions of the navigation route, as a big plain list to copy onto paper.
 *  Never cut, never a straight-line estimate (RoadOnly); empty when there's no road route. */
object FinalDirections {
    /** 0.6.57 (review): the directions list never carries raw coordinates. */
    private val COORD = Regex("-?\\d{1,3}\\.\\d{3,}\\s*,\\s*-?\\d{1,3}\\.\\d{3,}")
    fun noCoords(t: String) = COORD.replace(t, "(location)").trim()
    /** 0.6.58: the card's GO TO line when navigating to a pin (was "No destination set" above the pin's directions). No coordinates. */
    fun destLine(label: String?, r: RoadRoute?): String? = if (!RoadOnly.isRoad(r)) null else
        "${label?.takeIf { it.isNotBlank() } ?: "MY PIN"} · by road ${Us.dist(r!!.km)} ~${Eta.fmt(r.min)}"
    /** 0.6.58: the "about to die" header only under the REAL low-battery trigger; a drill/preview says so instead. */
    fun header(real: Boolean, pct: Int?) = if (real) "Battery ${pct ?: 0}%. Your phone, the only phone available, is about to completely die. Write this down right now."
        else "DRILL / PREVIEW (battery ${pct ?: 0}%, not low). This card appears by itself only when the battery is about to die."
    fun title(label: String?) = "DIRECTIONS TO ${(label ?: "DESTINATION").uppercase()} (write these down)"
    fun lines(r: RoadRoute?): List<String> = if (!RoadOnly.isRoad(r)) emptyList() else
        r!!.steps.withIndex().filter { it.value.text.isNotBlank() }.mapIndexed { n, (i, s) -> "${n + 1}. ${noCoords(ShotOverride.stepText(Nav.startKm(r, i), s.text, NavDest.kmLeft(r, i)))}" + if (s.km > 0) " — ${Us.dist(s.km)}" else "" } +
            "Total ${Us.dist(r.km)} by road, about ${Eta.fmt(r.min)}"
}

/** Reroute advice for any set of current routes (family, suggestion): never applied without Accept. */
object RouteAdvice {
    data class Item(val what: String, val urgent: Boolean, val reason: String, val deltaMin: Double)
    fun compare(current: Map<String, RoadRoute?>, candidate: Map<String, RoadRoute?>, newHazards: List<Hazard>): List<Item> =
        current.mapNotNull { (k, cur) -> RerouteAdvice.check(cur, candidate[k], newHazards)?.let { Item(k, it.urgent, it.reason, it.deltaMin) } }
}
