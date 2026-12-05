package com.skiiwa.bugout

/**
 * 0.6.69 (team decision, Saxon): a scenario's SAMPLE hazards (e.g. Earthquake's Dallas bridges, I-35W at I-30) reach the map,
 * the hazard chip/list and routing avoidance ONLY while a drill is running, and are always labelled DRILL so they never read as a real alert.
 */
object DrillHazards {
    const val PREFIX = "DRILL · "
    fun label(name: String) = if (name.startsWith(PREFIX)) name else PREFIX + name
    fun of(scenario: Scenario, drill: Boolean, startMs: Long?): List<Hazard> =
        if (!drill) emptyList() else scenario.hazards.map { it.copy(name = label(it.name), timeMs = startMs) }
}
