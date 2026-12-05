package com.skiiwa.bugout

/*
 * 0.6.15: Chris's 12 answers (2026-10-14 7:25 AM CT). Adaptable logic, not hard walls: every number is a starting value.
 * Lanes (Chris): Helios+tinkabot = answers 1-3 (storm-speed math), tinkabot = 4-7 (alert thresholds), Perseus = 8-12.
 * Each lane owns ONE object below. Values are Chris's stated starting defaults. Anything Chris did not give a number or
 * formula for is a TODO-LANE stub: it returns null / a neutral result and the caller shows it as "not set yet". No derived
 * formulas were invented here. Specs: bugout-sec/LANE-<owner>-0.6.15.md.
 */

// LANE Helios (answers 1-3): see StormSpeed.kt (port of SPEC-storm-speed.md rev 2, a51be55).

// LANE tinkabot (answers 4-7): see AlertThresholds.kt (SPEC-alert-thresholds-tinkabot.md).

/** LANE Perseus: answers 8-12. Spec: bugout-sec/SPEC-0.6.15-answers-8-12-perseus.md. */
object LaneFeed {
    /** A8 (Chris + N4 YES): 2 services down = WATCH, 3+ = WARNING; a fully-down critical combo makes it WARNING at 2. Combos are config. */
    var cyberWatchAt = 2; var cyberWarningAt = 3
    var criticalCombos: List<Set<Service>> = listOf(setOf(Service.WATER, Service.POWER), setOf(Service.HOSPITAL), setOf(Service.E911))
    /** Perseus Q5: minimum number of DOWN SERVICES for a fully-down critical combo to make WARNING (default 2).
     *  Not the hospital/911 bar: that is CyberSettings.criticalMinIndependentGroups (independent reporter GROUPS, default 3). */
    var criticalComboMinServices = 2
    var serviceDownConfidence = 0.6
    enum class CyberLevel { NONE, WATCH, WARNING }
    enum class Service { WATER, POWER, HOSPITAL, E911, CELL, GAS, FUEL, PAYMENTS, TRAFFIC_LIGHTS, INTERNET }
    fun cyber(down: Set<Service>): CyberLevel {
        val critical = criticalCombos.any { down.containsAll(it) } && down.size >= criticalComboMinServices
        val lone = criticalCombos.any { down.containsAll(it) }   // 0.6.31 Helios #4: a lone hospital / 911 outage = loneCriticalLevel (WATCH)
        return when { down.size >= cyberWarningAt || critical -> CyberLevel.WARNING
            down.size >= cyberWatchAt -> CyberLevel.WATCH
            lone -> CyberParams.loneCriticalLevel
            else -> CyberLevel.NONE } }
    /** 0.6.26 SK1-e + C6-a: where the reports came from and whether officials are up.
     *  - officials up + crowd-only -> capped at CyberSettings.crowdOnlyMaxLevelOfficialsUp (WATCH; SKIPPY-CYB-1).
     *  - hospital / 911 backed only by spoofable crowd reports from fewer than criticalMinIndependentGroups -> at most WATCH.
     *  Official / utility / device self-test origins are corroboration and lift both caps. Never stricter in grid-down. */
    /** 0.6.31 Helios #6: [corroborated] (a second independent source, e.g. a utility notice matched by area) lifts both caps like a
     *  non-crowd origin; [highThreatOverride] (the 9:07 in-path override) lifts the officials-up cap only, and only while
     *  AlertTreeParams.crowdOverrideWhileOfficialsUp is ON. The hospital/911 3-group bar stays (Chris: bar stays at 3). */
    fun cyber(down: Set<Service>, origins: Set<ReportOrigin>, officialsUp: Boolean, crowdGroups: Int = Int.MAX_VALUE,
              corroborated: Boolean = false, highThreatOverride: Boolean = false): CyberLevel {
        val base = cyber(down); val crowdOnly = (origins.isEmpty() || origins == setOf(ReportOrigin.CROWD)) && !corroborated
        val override = highThreatOverride && AlertTreeParams.crowdOverrideWhileOfficialsUp
        var l = base
        if (crowdOnly && (officialsUp || CyberSettings.criticalGroupsBarMode == CriticalBarMode.BOTH_MODES) && (Service.HOSPITAL in down || Service.E911 in down) && crowdGroups < CyberSettings.criticalMinIndependentGroups && l == CyberLevel.WARNING) l = CyberLevel.WATCH
        if (crowdOnly && officialsUp && !override && l.ordinal > CyberSettings.crowdOnlyMaxLevelOfficialsUp.ordinal) l = CyberSettings.crowdOnlyMaxLevelOfficialsUp
        return l }
    /** Only services at or above the down-confidence count. */
    fun downSet(conf: Map<Service, Double>) = conf.filterValues { it >= serviceDownConfidence }.keys

    /** A9: official-feed photos ON by default, one-time explainer. */
    const val PHOTOS_DEFAULT_ON = true
    /** 0.6.20: Setting (Perseus #8); starts at PHOTOS_DEFAULT_ON. */
    var photosDefaultOn = PHOTOS_DEFAULT_ON
    const val PHOTO_EXPLAINER = "Photos go to verified agencies only (FEMA, State, Local, Guard). The area is blurred, faces are blurred, no address, and location data is removed from the photo. You can turn off any photo."
    /** A12: one privacy blur for feed, cyber cells, photos and ground reports. */
    const val BLUR_DEFAULT_MI = 0.6; const val BLUR_SMALL_MI = 0.25
    /** Settings toggle; any other value warns (kept). */
    var blurMi = BLUR_DEFAULT_MI; set(v) { field = v; if (v != BLUR_DEFAULT_MI && v != BLUR_SMALL_MI) Tunables.warnings["blurMi"] = "Privacy blur value $v is not one of the two choices (kept)" else Tunables.warnings.remove("blurMi") }
    /** Fixed grid snap (not random jitter): returns the cell center. */
    fun blurCell(p: LatLon, cellMi: Double = blurMi): LatLon {
        val dLat = cellMi / 69.0; val lat = (kotlin.math.floor(p.lat / dLat) + 0.5) * dLat
        val dLng = cellMi / (69.17 * kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.01))   // from the cell row
        return LatLon(lat, (kotlin.math.floor(p.lng / dLng) + 0.5) * dLng) }
}

/** A11: cause is separate from disaster type. Type = what happened; cause = why. */
enum class Cause { NATURAL, ACCIDENT, ATTACK, CYBER, ARSON, UNREST, UNKNOWN }   // Perseus spec A11
