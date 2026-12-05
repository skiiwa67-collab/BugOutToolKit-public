package com.skiiwa.bugout

/** 0.6.13 declutter (Da Vinci SPEC-v1): layout helpers only, no routing/behavior logic. */
enum class MapSheet { NONE, AGES, INCIDENT, DEST, LAYERS, PLACES }

object Declutter {
    /** Minutes for a DataAge.compact label ("now", "5m", "3h", "2d"); null for "—". */
    fun minutes(label: String): Long? = when {
        label == "now" -> 0
        label.endsWith("m") -> label.dropLast(1).toLongOrNull()
        label.endsWith("h") -> label.dropLast(1).toLongOrNull()?.times(60)
        label.endsWith("d") -> label.dropLast(1).toLongOrNull()?.times(1440)
        else -> null
    }
    /** The single oldest age shown on the top-bar chip. */
    fun oldest(ages: List<LayerAge>): String = ages.maxByOrNull { minutes(it.oldest) ?: -1 }?.oldest ?: "—"
    /** Opening one sheet closes any other; tapping the open one closes it. */
    fun toggle(cur: MapSheet, want: MapSheet) = if (cur == want) MapSheet.NONE else want
    /** Collapsed destination line: → who · place · distance. */
    /** 0.6.14: ONE line: arrow, who, place, distance, ETA. */
    fun destLine(label: String, km: Double?, etaMin: Double?): String = destLine(label, km) + (etaMin?.let { " · ~" + TripEta.short(it) } ?: "")
    /** Right part of the one-line sheet: distance + ETA (never ellipsized). */
    fun tail(km: Double?, etaMin: Double?) = (km?.let { " · " + Us.dist(it) } ?: "") + (etaMin?.let { " · ~" + TripEta.short(it) } ?: "")
    fun destLine(label: String, km: Double?): String { val i = label.indexOf(" at ")
        val (who, where0) = if (i > 0) label.substring(0, i) to label.substring(i + 4) else label to null
        val where = where0?.replace(Regex("\\s*\\([^)]*\\)$"), "")?.replace("Recreation Center", "Rec")   // cap/CLOSED notes live in the expanded sheet
        return "→ ${who.removePrefix("Meet ")}" + (where?.let { " · $it" } ?: "") + (km?.let { " · " + Us.dist(it) } ?: "") }
    /** 0.6.14 why-line, one line, no debug text: "Meet Mia — both heading toward each other". */
    fun why(label: String, reason: String): String { val who = label.substringBefore(" at ")
        val r = reason.removePrefix("because ").replace(Regex("\\s*\\(earthquake: both route toward each other\\)"), "")
        return if (reason.contains("both route toward each other")) "$who — both heading toward each other" else "$who — $r" }
    /** 0.6.60 (Ada #2): monochrome text glyphs (VS15 forces text, not colour emoji) so the theme's chip_icon colours them; Night Ops stays night-vision safe. */
    fun tabIcon(s: Screen) = when (s) { Screen.HOME -> "⌂"; Screen.MAP -> "▦"; Screen.GROUP -> "⚇"; Screen.INVENTORY -> "▣"; Screen.SCENARIO -> "⚠\uFE0E"
        Screen.ROUTE -> "↗"; Screen.PEOPLE -> "☺\uFE0E"; Screen.DRILL -> "⏱\uFE0E"; Screen.SETTINGS -> "⚙\uFE0E"; Screen.REPORTS -> "≣"; Screen.LEGEND -> "ⓘ"; Screen.VAULT -> "▤"; Screen.PLANS -> "▥"; Screen.HISTORY -> "" }   // 0.6.97 6g-b E3: no history glyph; History is not a tab or More row (kept only so the when stays exhaustive)
    /** 0.6.60: full words at 14sp (no abbreviations); tab names unchanged (Scenario stays Scenario, no "Plans" rename). */
    const val TAB_SP = 16   // 0.6.76 Helios floor
    const val TAB_MIN_DP = 56   // 0.6.82 Da Vinci: heightIn(min = 56dp); the bar grows with font scale
    enum class TabFit { FULL, FIVE, ICONS }
    /** 0.6.76 P0-3: 6 labeled tabs need ~8 chars each at 16sp (~9dp/char x font scale) + padding. Else Settings moves to More; else icons only. */
    fun tabFit(widthDp: Int, fontScale: Float): TabFit { val per = 8 * 9f * fontScale + 8
        return if (widthDp / 6f >= per) TabFit.FULL else TabFit.FIVE }   // 0.6.82 Da Vinci: labels at every font scale (no icons-only); ICONS kept for API only
    fun tabLabel(s: Screen) = when (s) { Screen.ROUTE -> BugOut137.TAB_LABEL; else -> s.title }   // vc137: measure what the tab draws (Razr "Em" clip)
    fun version(name: String, code: Int) = "$name ($code)"
    /** Live GPS speed (m/s) label in the user's units: mph by default, km/h only if switched. */
    fun speedLabel(mps: Double) = Us.speed(mps.coerceAtLeast(0.0) * 3.6)
    /** Mode chip: live GPS speed while navigating (fresh fix with speed), else the mode's planning speed. */
    fun modeChip(t: TravelMode, liveMps: Double? = null) = icon(t) + " " + (liveMps?.let { speedLabel(it) } ?: Us.speed(t.kmh))
    fun icon(t: TravelMode) = when (t) { TravelMode.FOOT -> "🚶"; TravelMode.BIKE -> "🚲"; TravelMode.ENGINE -> "🚗"; TravelMode.SEMI -> "🚛" }
}

/**
 * 0.6.13 trip average: ground actually covered (sum of GPS track segments) / MOVING time. Stops (segment speed under
 * STOP_MPS) and GPS jumps (over MAX_MPS) add no distance or time.
 */
class TripStats {
    companion object { // 0.6.22 (Perseus #9): settings (starting values), no warn ranges needed beyond >0
        var STOP_MPS = 0.5; var MAX_MPS = 60.0; var MIN_MOVING_S = 120.0; var MIN_KM = 0.2; var JITTER_M = 15.0 }
    private var last: GpsFix? = null
    var km = 0.0; private set
    var movingS = 0.0; private set
    /** 0.6.14 (tinkabot): a segment shorter than the fix accuracy (min 15 m) is jitter, not movement. When the device
     *  reports a speed with accuracy, that speed decides moving vs stopped. */
    fun add(f: GpsFix) { val p = last
        if (p != null && f.timeMs > p.timeMs) { val dk = haversineKm(p.at, f.at); val ds = (f.timeMs - p.timeMs) / 1000.0; val v = dk * 1000 / ds
            val floorM = maxOf(JITTER_M, f.accM ?: 0.0, p.accM ?: 0.0)
            if (dk * 1000 < floorM) {   // jitter: keep the anchor while moving slowly (displacement accumulates), re-anchor when stopped
                val devMoving = f.speedAccOk && (f.speedMps ?: 0.0) >= STOP_MPS
                if (!devMoving && (f.speedAccOk || ds >= 60.0)) last = f
                return }
            val moving = if (f.speedAccOk && f.speedMps != null) f.speedMps >= STOP_MPS else v >= STOP_MPS
            if (moving && v <= MAX_MPS) { km += dk; movingS += ds } }
        if (p == null || f.timeMs > p.timeMs) last = f }
    fun reset() { last = null; km = 0.0; movingS = 0.0 }
    /** Average moving speed (m/s), or null until enough track data. */
    fun avgMps(): Double? = if (movingS >= MIN_MOVING_S && km >= MIN_KM) km * 1000 / movingS else null
}

object TripEta {
    /** Moving minutes for the remaining distance at the average speed. */
    fun minutes(remainingKm: Double, avgMps: Double) = remainingKm * 1000 / avgMps / 60
    /** Compact form for the one-line sheet: "29 min", "1h 02m", "20h". */
    fun short(min: Double): String { val m = Math.round(min); return if (m < 60) "$m min" else if (m % 60 == 0L) "${m / 60}h" else "%dh %02dm".format(m / 60, m % 60) }
    fun dur(min: Double): String { val m = Math.round(min); return if (m >= 60) "${m / 60} h" + (if (m % 60 != 0L) " ${m % 60} min" else "") else "$m min" }
    /** "~20 h moving (your avg)" or, until enough track data, "~95 min (route ETA)". */
    fun label(remainingKm: Double?, avgMps: Double?, engineMin: Double?): String? = when {
        remainingKm != null && avgMps != null && avgMps > 0 -> "~" + dur(minutes(remainingKm, avgMps)) + " moving (your avg)"
        engineMin != null && engineMin < Double.MAX_VALUE -> "~" + dur(engineMin) + " (route ETA)"
        else -> null }
    /** 0.6.63 mode pill (selector only, no mph). 0.6.96 e4 T2: words only; the [ModeIcon] vector is drawn beside it (no emoji). */
    fun pill(t: TravelMode) = t.name0
    /** 0.6.64 (Saxon sev2): while guiding, the pill names the mode the route and ETA were computed with (Plans travel, default
     *  driving), not the Map tab's separate overlay mode (default foot), which made a 49 mi / 48 min drive read "Foot". */
    fun pillMode(guiding: Boolean, navMode: TravelMode, mapTier: TravelMode) = if (guiding) navMode else mapTier
    /** Mode chip text: icon, live speed, avg speed, unit (units follow the setting). */
    fun chip(t: TravelMode, liveMps: Double?, avgMps: Double?, navigating: Boolean = false): String {
        if (liveMps == null) return if (navigating) Declutter.icon(t) + " — " + Us.speedUnit else Declutter.modeChip(t)
        val live = Declutter.speedLabel(liveMps); if (avgMps == null) return Declutter.icon(t) + " " + live
        val unit = live.substringAfter(' '); return Declutter.icon(t) + " " + live.substringBefore(' ') + " · avg " + Declutter.speedLabel(avgMps).substringBefore(' ') + " " + unit }
}

/** 0.6.54 (Skippy 2/4): Home status and ready check. */
object HomeStatus {
    fun unknown(anyStale: Boolean, officialsDown: Boolean) = anyStale || officialsDown
    fun label(p: Phase, unknown: Boolean) = if (p == Phase.NORMAL && unknown) "UNKNOWN (no fresh data)" else p.name.replace('_', ' ')
    fun ready(homeSet: Boolean, meshOn: Boolean, familyLastSent: List<Long?>, drillsRun: Int): List<Pair<Boolean, String>> = listOf(
        homeSet to (if (homeSet) "Home set" else "Home not set (Settings › Home location)"),
        meshOn to (if (meshOn) "Mesh on" else "Mesh off: no phone-to-phone without cell (Settings › Mesh › Radios)"),
        familyLastSent.any { it != null }.let { it to (if (it) "Family reached at least once" else "Family never reached yet") },
        (drillsRun > 0) to (if (drillsRun > 0) "$drillsRun drill(s) run" else "No drills run yet (Drill tab)"))
}
/** 0.6.70: two fixed lines so the 44 dp banner never wraps "real" under the nav card (was one 14sp line, cut off on the Moto G). */
object DrillBanner { const val LINE1 = "DRILL ACTIVE"; const val LINE2 = "nothing is real"; const val TEXT = "$LINE1 · $LINE2" }

/** 0.6.55 (Da Vinci P3): sheet title-row control text. */
object SheetTitle { fun control(open: Boolean) = if (open) "Hide ▾" else "Show ▴" }

/** 0.6.55 (Da Vinci H1/H2): Home key-number line and footnote. */
object HomeDense {
    fun numbers(places: Int, readyOk: Int, readyN: Int) = "%,d places on the map".format(java.util.Locale.US, places) + (if (readyN > 0) " · ready $readyOk/$readyN" else "")
    const val FOOT = "Practice in the Drill tab (nothing is sent to 911). SAMPLE: sample clusters, routes and family are DFW test data."
}
