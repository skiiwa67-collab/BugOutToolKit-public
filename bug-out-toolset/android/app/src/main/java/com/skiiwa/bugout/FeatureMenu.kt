package com.skiiwa.bugout

import com.google.gson.JsonObject

/*
 * Generic feature-menu pattern: a tap on the map hands rendered features to each provider;
 * the first provider that recognises one returns a FeatureMenu. Bridges are wired now;
 * roads and hotspots plug in later by adding a FeatureMenuProvider to FeatureMenus.providers.
 */
data class Report(val target: String, val status: String, val source: String, val tier: String,
                  val timeMs: Long, val at: LatLon, val headcount: Int? = null, val staffing: Int? = null,
                  val staffLabel: String? = null, val note: String? = null,
                  val authority: AuthorityTier = AuthorityTier.CIVILIAN, val drill: Boolean = false) {
    val priority get() = authority.priority
    fun ageMin(now: Long = System.currentTimeMillis()) = ((now - timeMs) / 60000).toInt().coerceAtLeast(0)
    val tierRank get() = tier.removePrefix("A").toIntOrNull()?.coerceIn(0, 5) ?: 0
    /** Down / Damaged make the spot a hazard; Clear doesn't. */
    val hazard: Hazard? get() = if (status == "Clear" || status == PRESENCE) null else Hazard("$target ($status)", at, 0.25, timeMs)
}

const val PRESENCE = "Presence"
/** kind: "bridge" -> status options; "hotspot" -> presence panel (auto count + manual status). */
data class FeatureMenu(val title: String, val target: String, val at: LatLon, val options: List<String>,
                       val kind: String = "bridge", val cat: String? = null)

fun staffLabelFor(cat: String?) = when (cat) { "fire" -> "Firefighters present"; "police" -> "Officers present";
    "hospital" -> "Medical staff present"; else -> "Staff present" }
/** Auto count of app phones near a place: this phone (if within 200 m) + mesh peers (stub: 0 until mesh exists). */
fun autoPhonesNear(at: LatLon, me: LatLon?, meshPeers: Int = 0) = (if (me != null && haversineKm(me, at) <= 0.2) 1 else 0) + meshPeers
/** Never "abandoned": show the latest numbers and their age only. */
fun presenceSummary(r: Report?): String = r?.let {
    "Headcount ${it.headcount ?: "?"} · ${it.staffLabel ?: "Staff present"}: ${it.staffing ?: "?"} · ${it.ageMin()}m ago · src ${it.source} ${ATier.label(it.tier)}" +
        (it.note?.takeIf { n -> n.isNotBlank() }?.let { n -> " · \"$n\"" } ?: "") } ?: "No status reports yet"

fun interface FeatureMenuProvider { fun menuFor(props: JsonObject, at: LatLon): FeatureMenu? }

object FeatureMenus {
    private fun s(p: JsonObject, k: String) = p.get(k)?.takeIf { it.isJsonPrimitive }?.asString
    val bridge = FeatureMenuProvider { p, at ->
        val isBridge = s(p, "is_bridge") == "true" || s(p, "brunnel") == "bridge" || s(p, "bridge") == "yes"
        if (!isBridge) null else {
            val label = s(p, "name") ?: s(p, "ref") ?: s(p, "kind_detail") ?: s(p, "kind") ?: "unnamed road"
            FeatureMenu("Bridge: $label", "Bridge: $label", at, listOf("Down", "Damaged", "Clear"))
        }
    }
    val hotspot = FeatureMenuProvider { p, at ->
        if (s(p, "hotspot") != "1") null else {
            val cat = s(p, "cat"); val name = s(p, "name") ?: Hotspots.LABELS[cat] ?: "Place"
            val pt = LatLon(p.get("lat").asDouble, p.get("lng").asDouble)
            FeatureMenu("${Hotspots.LABELS[cat] ?: "Place"}: $name", "Place: $name @%.5f,%.5f".format(pt.lat, pt.lng), pt, emptyList(), "hotspot", cat)
        }
    }
    val member = FeatureMenuProvider { p, at ->
        s(p, "member")?.let { FeatureMenu("Family: $it", "Family: $it", at, emptyList(), "member", it) }
    }
    val providers = mutableListOf(member, hotspot, bridge)
    fun match(features: List<JsonObject>, at: LatLon): FeatureMenu? =
        features.firstNotNullOfOrNull { f -> providers.firstNotNullOfOrNull { it.menuFor(f, at) } }
    /** Latest report per target wins (so Clear lifts an earlier Down). */
    /** A3+ (emergency vehicle, sworn, incident command) reports are never dropped by a user toggle. */
    /** 0.6.15 (Perseus): "A3+" is now Local-or-higher AND verified. Old A3-A5 reports are treated as verified (they came signed). */
    fun isA3Plus(r: Report) = (AuthLevel.fromCode(r.tier)?.level ?: 0) >= AuthLevel.LOCAL.level && r.tier in setOf("A3", "A4", "A5", "LOCAL", "STATE", "FEMA", "NATIONAL_GUARD")
    /** "Ignore my reports": drops ONLY the user's own reports, and never an A3+ hazard (audit #3). */
    fun withoutMyReports(reports: List<Report>, me: String = "me") = reports.filter { it.source != me || isA3Plus(it) }
    /** Drill data never mixes with real data. */
    fun scoped(reports: List<Report>, drill: Boolean) = reports.filter { it.drill == drill }
    const val SKEW_TOLERANCE_MS = 2 * 60_000L
    /** Future-stamped reports (clock skew) are clamped to "oldest", never "freshest", and flagged. */
    fun effectiveTime(r: Report, now: Long) = if (r.timeMs > now + SKEW_TOLERANCE_MS) Long.MIN_VALUE else r.timeMs
    data class Merged(val target: String, val winner: Report, val conflict: String?)
    /** Safety-asymmetric merge per target (tinkabot G2-2): a hazard (Down/Damaged) is only lifted by a Clear
     *  from the SAME OR HIGHER tier that is later (after skew clamp). Lower-tier clears are kept as a visible conflict. */
    fun merge(reports: List<Report>, now: Long = System.currentTimeMillis()): List<Merged> =
        reports.filter { it.status != PRESENCE }.groupBy { it.target }.map { (t, rs) ->
            val newest = rs.maxBy { effectiveTime(it, now) }
            val skew = rs.filter { it.timeMs > now + SKEW_TOLERANCE_MS }
            val worst = rs.filter { it.hazard != null }.sortedWith(compareByDescending<Report> { it.tierRank }.thenByDescending { effectiveTime(it, now) }).firstOrNull()
            var winner = newest; var conflict: String? = null
            if (newest.hazard == null && worst != null) {
                val lifts = newest.tierRank >= worst.tierRank && effectiveTime(newest, now) > effectiveTime(worst, now)
                if (!lifts) { winner = worst; conflict = "${newest.tier} ${newest.status} vs ${worst.tier} ${worst.status}: kept ${worst.status} (higher tier)" }
            }
            if (skew.isNotEmpty()) conflict = listOfNotNull(conflict, "clock skew from ${skew.joinToString { it.source }} (future timestamp ignored)").joinToString("; ")
            Merged(t, winner, conflict)
        }
    fun conflicts(reports: List<Report>, now: Long = System.currentTimeMillis()) = merge(reports, now).mapNotNull { m -> m.conflict?.let { "${m.target}: $it" } }
    fun activeHazards(reports: List<Report>, now: Long = System.currentTimeMillis()): List<Hazard> =
        merge(reports, now).mapNotNull { it.winner.hazard }
}
