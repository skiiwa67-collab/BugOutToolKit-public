package com.skiiwa.bugout

import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 0.6.14 incident chip (Da Vinci CHIP-PLAN.md, incident-icons-v1).
 * ICON in the chip: earthquake, hurricane, tornado, power plant failure, war/terror attack.
 * WORD in the chip: riot (its icon is for map pins / legend only).
 * The full type word is always the contentDescription. To swap art, replace res/drawable/ic_incident_*.xml (same names).
 */
// 0.6.15 (A11): type = what happened, never why. Cause rides separately on Incident.cause. New types have NO icon until Da Vinci art is
// signed off by Chris (icon = null, chip shows the word).
enum class IncidentType(val word: String, val icon: Int?, val chipIcon: Boolean, val encId: String) {
    EARTHQUAKE("Earthquake", R.drawable.ic_incident_earthquake, true, "earthquake"),
    HURRICANE("Hurricane", R.drawable.ic_incident_hurricane, true, "hurricane"),
    TORNADO("Tornado", R.drawable.ic_incident_tornado, true, "tornado"),
    POWER_PLANT_FAILURE("Power plant failure", R.drawable.ic_incident_power_plant_failure, true, "power_plant_failure"),
    /** 0.6.15 A11: was WAR_ATTACK. Type = observed damage (explosion/active threat); the cause (ATTACK) rides on Incident.cause. */
    EXPLOSION("Explosion / active threat", R.drawable.ic_incident_war_attack, true, "war_attack"),
    RIOT("Riot", R.drawable.ic_incident_riot, false, "riot"),
    FLOOD("Flood", R.drawable.ic_incident_flood, true, "flood"),
    WILDFIRE("Wildfire", R.drawable.ic_incident_wildfire, true, "wildfire"),
    CHEMICAL_LEAK("Chemical leak", R.drawable.ic_incident_chemical_leak, true, "chemical_leak"),
    /** Dirty bomb (RDD) or nuclear weapon. contentDescription starts "Radiation event". */
    RADIATION("Radiation event", R.drawable.ic_incident_radiation, true, "radiation"),
    /** Chris 2026-10-13: dam break is its own type (not a Flood scenario). */
    DAM_BREAK("Dam break", null, false, "dam_break"),
    GRID_OUTAGE("Power grid outage", null, false, "grid_down"),
    WATER_OUTAGE("Water system out", null, false, "water_outage"),
    SPACE_WEATHER_EMP("EMP / solar storm", null, false, "emp");
    companion object {
        /** Backward-compatible decode: old payloads with WAR_ATTACK -> EXPLOSION (cause ATTACK, see [legacyCause]). */
        fun decode(name: String?): IncidentType? = when (name?.uppercase()) { null -> null; "WAR_ATTACK" -> EXPLOSION; "GRID_DOWN" -> GRID_OUTAGE; "EMP" -> SPACE_WEATHER_EMP
            else -> entries.firstOrNull { it.name == name.uppercase() } }
        fun legacyCause(name: String?): Cause? = if (name?.uppercase() == "WAR_ATTACK") Cause.ATTACK else null
    }
}

// 0.6.15 item 7: the ShakeMap grid box is the MAP AREA (down to weak shaking), not a damage radius; labeled as such.
enum class RadiusSrc(val tag: String) { REPORTED("reported"), USGS("USGS ShakeMap map area"), EST("est.") }
data class IncidentRadius(val mi: Double, val src: RadiusSrc, val atMs: Long)

/** Incident description carried by a scenario/sim or a live feed. Unknown fields stay null. */
data class Incident(val type: IncidentType?, val word: String, val magnitude: Double? = null, val category: Int? = null,
                    val ef: Int? = null, val pathMi: Double? = null, val usgsEventId: String? = null, val radiusMi: Double? = null,
                    val radKind: RadKind? = null, val yieldKt: Double? = null, val cause: Cause = Cause.UNKNOWN, val causeSource: String? = null,
                    /** Item 2: a reported/authority value (beats every fetched or estimated value). */
                    val reportedMi: Double? = null)
enum class RadKind(val word: String) { DIRTY_BOMB("Dirty bomb"), NUCLEAR("Nuclear") }

object IncidentChip {
    private fun mi(v: Double) = if (v < 1.0) String.format(java.util.Locale.US, "%.1f", v) else "${v.roundToInt()}"
    private fun src(r: IncidentRadius) = when (r.src) { RadiusSrc.USGS -> "(ShakeMap map area)"; RadiusSrc.REPORTED -> "(reported)"; else -> "(est.)" }

    /** Text after the icon (or after the word, when the chip shows a word). Never truncated in the UI. */
    fun data(i: Incident, r: IncidentRadius?): String {
        val rad = r?.let { "${Us.approxMi(it.mi)} radius ${src(it)}" } ?: "radius unknown"
        return when (i.type) {
            IncidentType.EARTHQUAKE -> listOfNotNull(i.magnitude?.let { "M" + String.format(java.util.Locale.US, "%.1f", it) }, rad).joinToString(" · ")
            IncidentType.HURRICANE -> listOfNotNull(i.category?.let { "Cat $it" }, rad).joinToString(" · ")
            IncidentType.TORNADO -> listOfNotNull(i.ef?.let { "EF$it" }, i.pathMi?.let { Us.approxMi(it).removePrefix("~") + " path" },
                r?.let { "${Us.approxMi(it.mi)} ${src(it)}" } ?: "radius unknown").joinToString(" · ")
            IncidentType.RADIATION -> listOfNotNull(
                if (i.radKind == RadKind.NUCLEAR) "Nuclear" else "Dirty bomb",
                i.yieldKt?.takeIf { i.radKind == RadKind.NUCLEAR }?.let { "~${mi(it)} kt" }, rad).joinToString(" · ")
            else -> rad
        }
    }
    /** Full chip text as read without the icon: word shown only when the chip has no icon. */
    fun text(i: Incident, r: IncidentRadius?): String =
        if (i.type?.chipIcon == true) data(i, r) else "${i.word} · ${data(i, r)}"
    fun showsIcon(i: Incident) = i.type?.chipIcon == true

    /** contentDescription: always the full word plus the spoken data. */
    fun describe(i: Incident, r: IncidentRadius?): String = listOfNotNull(i.type?.word ?: i.word,
        i.magnitude?.takeIf { i.type == IncidentType.EARTHQUAKE }?.let { "magnitude " + String.format(java.util.Locale.US, "%.1f", it) },
        i.category?.takeIf { i.type == IncidentType.HURRICANE }?.let { "category $it" },
        i.ef?.takeIf { i.type == IncidentType.TORNADO }?.let { "EF$it" },
        i.radKind?.takeIf { i.type == IncidentType.RADIATION }?.let { it.word.lowercase() + (i.yieldKt?.let { y -> ", about ${mi(y)} kiloton" } ?: "") },
        i.pathMi?.takeIf { i.type == IncidentType.TORNADO }?.let { Us.spokenMi(it) + " path" },
        r?.let { "about " + Us.spokenMi(it.mi) + " radius, " + when (it.src) { RadiusSrc.USGS -> "USGS ShakeMap map area"; RadiusSrc.REPORTED -> "reported"; else -> "estimated" } } ?: "radius unknown").joinToString(", ")

    fun blockedLine(n: Int) = "Routes blocked: $n"
    fun sourceLine(r: IncidentRadius?, nowMs: Long) = if (r == null) "Radius: unknown" else
        "Radius source: ${r.src.tag} · ${DataAge.of(r.atMs, nowMs)}"
}

object QuakeRadius {
    /**
     * Offline fallback: distance to MMI VI ("strong", light damage) from magnitude, using the
     * Bakun & Wentworth (1997, BSSA 87(6):1502-1521) intensity attenuation relation for California:
     *   MMI = 3.67 + 1.17·M − 3.19·log10(Δ)      (Δ = epicentral distance, km; 0.6.15 item 3 comment fix)
     * solved for MMI = 6:  Δh = 10^((3.67 + 1.17·M − 6) / 3.19).
     * Calibrated on California data; central/eastern US shaking usually reaches farther, so treat as a rough
     * lower-side estimate. Always labeled "(est.)" plus [regionWarning]. Floor 1 km.
     * The MMI threshold is a Setting (Tunables.quakeMmi, starting value 6).
     */
    val MMI get() = Tunables.quakeMmi
    fun regionWarning(region: String = "California") = "est., model for $region, may differ"
    fun estimateKm(m: Double): Double = max(1.0, 10.0.pow((3.67 + 1.17 * m - MMI) / 3.19))
    fun estimateMi(m: Double): Double = estimateKm(m) * 0.621371

    /** USGS event detail GeoJSON -> URL of the ShakeMap info.json, or null. */
    fun infoUrl(detail: String): String? = runCatching {
        val sm = JSONObject(detail).getJSONObject("properties").getJSONObject("products").getJSONArray("shakemap").getJSONObject(0)
        sm.getJSONObject("contents").getJSONObject("download/info.json").getString("url") }.getOrNull()
    /** 0.6.53 (tinkabot): the second fetch URL comes from the response; only follow https on a usgs.gov host. */
    fun usgsHttps(u: String): Boolean = runCatching { val x = java.net.URI(u); x.scheme == "https" && (x.host == "usgs.gov" || x.host.endsWith(".usgs.gov")) }.getOrDefault(false)

    /** ShakeMap info.json grid extent -> radius (mi) = half the mean of the box's E-W and N-S spans. */
    fun extentMi(info: String): Double? = runCatching {
        val mi = JSONObject(info).getJSONObject("output").getJSONObject("map_information")
        val mn = mi.getJSONObject("min"); val mx = mi.getJSONObject("max")
        val lat0 = mn.getDouble("latitude"); val lat1 = mx.getDouble("latitude")
        val ns = (lat1 - lat0) * 69.0
        val ew = (mx.getDouble("longitude") - mn.getDouble("longitude")) * 69.17 * cos(Math.toRadians((lat0 + lat1) / 2))
        ((ns + ew) / 2 / 2).takeIf { it > 0 } }.getOrNull()

    /**
     * 0.6.15 item 2 (H1) priority: reported > fresh USGS > cached USGS (age shown by sourceLine) > formula / Settings value.
     * Estimates are never cached, so a Settings change takes effect immediately.
     */
    fun pick(i: Incident, usgsMi: Double?, cached: IncidentRadius?, nowMs: Long): IncidentRadius? = when {
        i.reportedMi != null -> IncidentRadius(i.reportedMi, RadiusSrc.REPORTED, nowMs)
        usgsMi != null -> IncidentRadius(usgsMi, RadiusSrc.USGS, nowMs)
        cached != null && cached.src == RadiusSrc.USGS -> cached
        i.type == IncidentType.EARTHQUAKE && i.magnitude != null -> IncidentRadius(estimateMi(i.magnitude), RadiusSrc.EST, nowMs)
        i.radiusMi != null -> IncidentRadius(i.radiusMi, RadiusSrc.EST, nowMs)
        i.type == IncidentType.RADIATION -> IncidentRadius(RadRadius.estimateMi(i.radKind, i.yieldKt), RadiusSrc.EST, nowMs)
        else -> null
    }
    /** Only fetched values go in the offline cache (never estimates). */
    fun cacheable(r: IncidentRadius?) = r?.src == RadiusSrc.USGS

    fun encode(r: IncidentRadius) = JSONObject().put("mi", r.mi).put("src", r.src.name).put("at", r.atMs).toString()
    fun decode(s: String?): IncidentRadius? = s?.let { runCatching { val o = JSONObject(it)
        IncidentRadius(o.getDouble("mi"), RadiusSrc.valueOf(o.getString("src")), o.getLong("at")) }.getOrNull() }

    /** Online fetch (IO thread). Only for a real USGS event id; the drill has none. */
    fun fetchUsgsMi(eventId: String): Double? = runCatching {
        fun get(u: String): String = UrlFetcher.get(u, mapOf("User-Agent" to OfficialFeedParams.userAgent)).let {
            if (it.code != 200 || it.body == null) throw java.io.IOException("HTTP ${it.code}"); it.body }
        val d = get("https://earthquake.usgs.gov/fdsnws/event/1/query?eventid=${java.net.URLEncoder.encode(eventId, "UTF-8")}&format=geojson")
        infoUrl(d)?.takeIf { usgsHttps(it) }?.let { extentMi(get(it)) } }.getOrNull()
}

object RadRadius {
    /**
     * Fallback only (no reported/authority or fetched radius). Chris's planning defaults, adjustable in Settings
     * (Tunables.radNukeMi / radDirtyMi), always labeled "(est.)":
     *   nuclear weapon ~75 mi, dirty bomb ~15 mi.
     * For reference (deliberately smaller, not used): IAEA EPR-First Responders 2006 inner cordon 400 m for an
     * exploded radioactive source; FEMA "Planning Guidance for Response to a Nuclear Detonation" 2nd ed. (2010):
     * 10 kt Light Damage zone ~3 mi, Dangerous Fallout zone 10-20 mi downwind. The defaults cover downwind fallout.
     */
    const val NUKE_DEFAULT_MI = 75.0
    const val DIRTY_DEFAULT_MI = 15.0
    fun estimateMi(kind: RadKind?, kt: Double?): Double = if (kind == RadKind.NUCLEAR) Tunables.radNukeMi else Tunables.radDirtyMi
    const val FALLOUT_NOTE = "Fallout spreads downwind, not as a circle - follow official shelter/evacuate orders"
}
