package com.skiiwa.bugout

import org.json.JSONObject

/**
 * 0.6.14 placeholder disaster encyclopedia. Content = versioned JSON in assets/encyclopedia/ (offline, no network).
 * Text comes only from the FEMA/Ready.gov + CDC wording cited in bugout-sec/DESIGN-disaster-encyclopedia.md.
 * Diagrams are NOT approved yet: every step has an empty diagram slot (null). Never disabled by any power mode.
 */
object Encyclopedia {
    const val ASSET = "encyclopedia/encyclopedia-v1.json"
    const val SCHEMA = 1
    val IDS = listOf("earthquake", "hurricane", "tornado", "flood", "wildfire", "radiation", "chemical_leak", "power_plant_failure", "war_attack", "riot", "dam_break", "grid_down", "water_outage", "emp")

    data class Source(val id: String, val org: String, val title: String, val url: String, val retrieved: String)
    data class Step(val text: String, val source: String, val diagram: String?)
    data class Entry(val id: String, val title: String, val pending: Boolean, val hazardClass: String, val note: String?, val steps: List<Step>)
    const val CALL_LINE = "Call 911 if you are in danger."
    data class Book(val schema: Int, val contentVersion: String, val reviewedOn: String, val disclaimer: String, val pendingText: String, val callLine: String,
                    val sources: Map<String, Source>, val entries: List<Entry>) { fun entry(id: String?) = entries.firstOrNull { it.id == id } }

    fun parse(json: String): Book { val o = JSONObject(json)
        val src = o.getJSONArray("sources").let { a -> (0 until a.length()).map { a.getJSONObject(it) }
            .map { Source(it.getString("id"), it.getString("org"), it.getString("title"), it.getString("url"), it.getString("retrieved")) } }
        val ents = o.getJSONArray("entries").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { e ->
            val st = e.getJSONArray("steps").let { s -> (0 until s.length()).map { s.getJSONObject(it) }
                .map { Step(it.getString("text"), it.getString("source"), if (it.isNull("diagram")) null else it.optString("diagram")) } }
            Entry(e.getString("id"), e.getString("title"), e.getString("status") == "pending", e.getString("hazardClass"), e.optString("note").ifBlank { null }, st) } }
        return Book(o.getInt("schemaVersion"), o.getString("contentVersion"), o.getString("reviewedOn"), o.getString("disclaimer"),
            o.getString("pendingText"), o.optString("callLine").ifBlank { CALL_LINE }, src.associateBy { it.id }, ents) }

    fun load(ctx: android.content.Context): Book? = runCatching { ctx.assets.open(ASSET).bufferedReader().use { parse(it.readText()) } }.getOrNull()

    /** HARD rule (Chris): exempt from every power-mode cut. Always true; the UI gate calls this. */
    @Suppress("UNUSED_PARAMETER") fun enabled(mode: Tunables.LowMode, lowPower: Boolean): Boolean = true

    fun idFor(t: IncidentType?): String? = t?.encId
}
