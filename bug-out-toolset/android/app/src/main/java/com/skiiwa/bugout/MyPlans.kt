package com.skiiwa.bugout

import org.json.JSONObject

/*
 * 0.6.16 "My plans" input screen + map-pin destination (Chris / Helios). Pure logic here; UI in MyPlansScreen.kt.
 * Inputs feed LaneStorm (horizon, route timing). Any change recomputes immediately (Compose state). Never blocks alerts:
 * resolve() never throws and missing inputs fall back to labeled assumptions.
 */
enum class StayMode { AUTO, STAYING, MOVING }
data class PlanInputs(
    val stayMode: StayMode = StayMode.AUTO,
    /** Planned stay hours from the chips; null = skipped -> 6 h "assumed". */
    val stayH: Double? = null,
    val untilFurtherNotice: Boolean = false,
    val departMs: Long? = null,
    /** Typed destination values (win over the pin). */
    val typedDistMi: Double? = null, val typedEtaMin: Double? = null,
    val pin: LatLon? = null,
    /** PENDING Chris: stay at destination, default 0. */
    val stayAtDestH: Double = 0.0,
    /** 0.6.18: Plans' own travel mode, independent of the Map chip. null = Drive (default). */
    val travel: TravelMode? = null)

object MyPlans {
    /** 0.6.27 Perseus #6: top padding (dp) under the top-center Close pill. Setting; warns outside 32-120. */
    var closePillClearDp = 56; set(v) { field = v; Tunables.warnRange("closePillClearDp", v.toDouble(), 32.0, 120.0) }
    /** 0.6.20: Settings (Perseus #8). */
    var ASSUMED_STAY_H = 6.0; set(v) { field = v; Tunables.warnRange("assumedStayH", v, 1.0, 48.0) }
    var STAY_CHIPS = listOf(1.0, 3.0, 6.0, 12.0, 24.0)
    /** 0.6.20: last-known-location re-check interval (s), Advanced. */
    var lastKnownPollS = 15.0; set(v) { field = v; Tunables.warnRange("lastKnownPollS", v, 5.0, 300.0) }
    /** Number field parsing: comma decimals OK; negatives accepted but flagged (no absolutes). */
    data class Num(val v: Double?, val warn: String?)
    fun parseNum(s: String): Num { val t = s.trim().replace(',', '.'); if (t.isEmpty()) return Num(null, null)
        val v = t.toDoubleOrNull() ?: return Num(null, "Not a number")
        return Num(v, if (v < 0) "Negative value — accepted, check it" else null) }
    /** User-facing (0.6.17 B5). Internal: default 0 h is still pending Chris. */
    const val STAY_AT_DEST_LABEL = "Stay at destination: 0 h (tap to set)"
    /** internal note only; UI uses STAY_AT_DEST_LABEL */ const val PENDING_STAY_AT_DEST = "Stay at destination: 0 h (pending Chris)"
    /** Typed vs pin differ "by a lot": relative gap above this fraction AND above diffMinMi. Settings. */
    var diffFrac = 0.25; var diffMinMi = 1.0
    /** GPS moving if speed >= this (mph). Setting. */
    var movingMph = 3.0

    data class Dest(val distMi: Double?, val etaMin: Double?, val source: String, val estimated: Boolean, val pinNote: String?)
    data class Resolved(val staying: Boolean, val stayingSource: String, val horizon: LaneStorm.Horizon, val stayLabel: String?, val dest: Dest?)

    fun planMode(p: PlanInputs) = p.travel ?: TravelMode.ENGINE
    fun modeWord(m: TravelMode) = when (m) { TravelMode.FOOT -> "walking"; TravelMode.BIKE -> "bike"; TravelMode.ENGINE -> "driving"; TravelMode.SEMI -> "truck" }
    /** 0.6.22 (Perseus #13): dashed lines without an active route are family/egress overlays, not the route. */
    fun activeRouteLabel(r: String?) = "Active route: " + (r ?: "none (dashed lines on the map are overlays, not a route)")
    /** Triage #15: Plans travel mode vs the Map tab chip, shown under the Plans mode chips. */
    fun modeCue(plan: TravelMode, map: TravelMode, isDefault: Boolean) = "Plans: ${modeWord(plan)}" + (if (isDefault) " (default)" else "") + " · Map tab: ${modeWord(map)} (separate setting)"
    const val NEEDS_LOCATION = "pin set · distance needs your location"
    fun moving(gpsMph: Double?) = (gpsMph ?: 0.0) >= movingMph
    /** Pin value: road route when available, else straight line at max(current, assumedTravelMph), "estimated", + routeMarginMin. */
    fun pinValue(routeKm: Double?, routeMin: Double?, from: LatLon?, pin: LatLon?, currentMph: Double?, slMode: TravelMode = TravelMode.ENGINE): Dest? {
        if (pin == null) return null
        if (routeKm != null && routeMin != null && routeMin < Double.MAX_VALUE) return Dest(routeKm * Us.MI_PER_KM, routeMin, "route to pin", false, null)
        if (from == null) return Dest(null, null, NEEDS_LOCATION, true, null)   // 0.6.18 B2: never "waiting"
        val mi = haversineKm(from, pin) * Us.MI_PER_KM; val e = LaneStorm.straightLineEta(mi, currentMph, slMode)
        return Dest(mi, e.hours * 60, "pin, straight line (${e.label})", true, null) }   // 0.6.22 (Helios F5): margin only in the conflict test
    /** 0.6.17 B1: a route counts only if a real road engine routed it (not an estimate / walking-speed fallback);
     *  then its own mode speed is used. Anything else -> straight line at max(current, assumedTravelMph), "estimated". */
    fun pinValue(route: RoadRoute?, from: LatLon?, pin: LatLon?, currentMph: Double?, mode: TravelMode = TravelMode.ENGINE, fromLastKnown: Boolean = false): Dest? {
        val d = if (route != null && !route.estimate && route.engine != StraightLineFallback.name)
            pinValue(route.km, route.min, from, pin, currentMph)?.copy(source = "${modeWord(mode)} route to pin")   // 0.6.18: mode always shown
        else pinValue(null, null, from, pin, currentMph, mode)   // 0.6.20: per-mode floor
        return if (fromLastKnown && d != null && d.distMi != null) d.copy(source = d.source + " · from last known location") else d }
    /** 0.6.17 B2: destination status line, pin-aware. */
    fun destStatus(p: PlanInputs, d: Dest?): String = when {
        d != null -> "Destination: ${d.source}"
        p.pin != null -> NEEDS_LOCATION
        else -> "No destination set" }
    /** Typed wins; the pin's value is shown alongside when they differ a lot. Active route used when nothing else. */
    /** Default GPS speed for [dest] when the caller passes none (kept for old callers; resolve() passes its own). */
    @Volatile var gpsMphForTyped: Double? = null
    fun dest(p: PlanInputs, pinV: Dest?, activeRoute: Dest?, gpsMph: Double? = gpsMphForTyped): Dest? {
        // 0.6.22 (Helios F4): typed distance without a typed time -> time from the fallback speed, labeled estimated.
        val typed = if (p.typedDistMi != null || p.typedEtaMin != null) { val est = p.typedEtaMin == null
            Dest(p.typedDistMi, p.typedEtaMin ?: LaneStorm.straightLineEta(p.typedDistMi!!, gpsMph, planMode(p)).hours * 60, "typed", est, null) } else null
        if (typed != null) { val note = pinV?.let { pv -> val a = typed.distMi; val b = pv.distMi
                if (a != null && b != null && kotlin.math.abs(a - b) > diffMinMi && kotlin.math.abs(a - b) > diffFrac * maxOf(a, b)) "Pin says ${Us.approxMi(b)}" else null }
            return typed.copy(pinNote = note) }
        // 0.6.19 B2: a pin without a distance never hides a distance we do have (active route).
        if (pinV != null && pinV.distMi == null && activeRoute?.distMi != null) return activeRoute.copy(pinNote = "pin needs your location for its distance")
        return pinV ?: activeRoute }
    /** 0.6.19 B2: NEEDS_LOCATION only when no distance can be computed at all. */
    fun showNeedsLocation(d: Dest?, p: PlanInputs) = p.pin != null && d?.distMi == null
    /** 0.6.20 B2 root cause: the screen used `dest?.let { ...; pinNote?.let { } } ?: status`, so a null pinNote fell
     *  through the elvis and printed NEEDS_LOCATION under "Using:". Exactly one status line now, built here (unit-tested).
     *  Pair = (text, warn colour). */
    fun destLines(d: Dest?, p: PlanInputs): List<Pair<String, Boolean>> {
        if (showNeedsLocation(d, p)) return listOf(NEEDS_LOCATION to true)
        if (d == null) return listOf(destStatus(p, null) to false)
        val out = mutableListOf("Using: ${d.source} · ${d.distMi?.let { Us.approxMi(it) } ?: "distance unknown"} · ${d.etaMin?.let { "~" + TripEta.dur(it) } ?: "time unknown"}" + (if (d.estimated) " (estimated)" else "") to false)
        d.pinNote?.let { out += ("⚠ $it" + if (d.source == "typed") " (typed value used)" else "") to true }
        return out }
    fun resolve(p: PlanInputs, gpsMph: Double?, nowMs: Long, pinV: Dest?, activeRoute: Dest?): Resolved {
        val staying = when (p.stayMode) { StayMode.STAYING -> true; StayMode.MOVING -> false; StayMode.AUTO -> !moving(gpsMph) }
        val src = if (p.stayMode == StayMode.AUTO) "auto (GPS)" else "set by you"
        val d = dest(p, pinV, activeRoute, gpsMph)   // Helios H8: passed, not a global
        val stayH = p.stayH ?: ASSUMED_STAY_H
        val stayLabel = if (p.untilFurtherNotice) LaneStorm.ROLLING_LABEL else if (p.stayH == null) "${ASSUMED_STAY_H.toInt()} h (assumed)" else null
        val hz = LaneStorm.horizon(nowMs, moving = !staying, departMs = p.departMs, tripH = (d?.etaMin ?: 0.0) / 60.0,
            stayAtDestH = p.stayAtDestH, stayH = stayH, untilFurtherNotice = p.untilFurtherNotice)
        return Resolved(staying, src, hz, stayLabel, d) }

    /** Closest approach + time to impact at each route point and at the pin (15-min margin via LaneStorm.routeMarginMin). */
    data class PointCheck(val label: String, val ttiMin: Double?, val missMi: Double, val userEtaMin: Double, val conflict: Boolean)
    fun checks(points: List<Pair<String, LaneStorm.RoutePt>>, poly: List<LaneStorm.P>, stormV: LaneStorm.P, minutesUntilDeparture: Double): List<PointCheck> =
        points.map { (lbl, pt) -> val i = if (LaneStorm.validOutline(poly)) LaneStorm.outlineImpact(poly, stormV, LaneStorm.P(pt.x, pt.y)) else LaneStorm.Impact(null, 0.0, Double.NaN); val eta = pt.userEtaMin + maxOf(0.0, minutesUntilDeparture)
            PointCheck(lbl, i.ttiMin, i.missMi, eta, i.ttiMin != null && i.ttiMin <= eta + LaneStorm.routeMarginMin) }
    /** Local flat frame (mi) around an origin, for the storm math. */
    fun toXY(o: LatLon, p: LatLon) = LaneStorm.P((p.lng - o.lng) * 69.17 * kotlin.math.cos(Math.toRadians(o.lat)), (p.lat - o.lat) * 69.0)

    fun encode(p: PlanInputs): String = JSONObject().apply { put("v", 1); put("mode", p.stayMode.name); p.stayH?.let { put("stayH", it) }
        put("ufn", p.untilFurtherNotice); p.departMs?.let { put("depart", it) }; p.typedDistMi?.let { put("tDist", it) }; p.typedEtaMin?.let { put("tEta", it) }
        p.pin?.let { put("pinLat", it.lat); put("pinLng", it.lng) }; put("stayDest", p.stayAtDestH); p.travel?.let { put("travel", it.name) } }.toString()
    fun decode(s: String?): PlanInputs = s?.let { runCatching { val o = JSONObject(it); fun d(k: String) = if (o.has(k)) o.getDouble(k) else null
        PlanInputs(runCatching { StayMode.valueOf(o.getString("mode")) }.getOrDefault(StayMode.AUTO), d("stayH"), o.optBoolean("ufn"),
            if (o.has("depart")) o.getLong("depart") else null, d("tDist"), d("tEta"),
            if (o.has("pinLat")) LatLon(o.getDouble("pinLat"), o.getDouble("pinLng")) else null, o.optDouble("stayDest", 0.0), if (o.has("travel")) runCatching { TravelMode.valueOf(o.getString("travel")) }.getOrNull() else null) }.getOrNull() } ?: PlanInputs()
    fun load(c: android.content.Context) = decode(c.getSharedPreferences("plans", 0).getString("inputs", null))
    fun save(c: android.content.Context, p: PlanInputs) = c.getSharedPreferences("plans", 0).edit().putString("inputs", encode(p)).apply()
}

object MapPinHint { const val TITLE = "Place your pin"   // 0.6.26 Da Vinci #11
    const val TEXT = "Long-press anywhere on the map, or tap Cancel"
    /** 0.6.18 N2: below the Map title row and the mode/speed chips. */
    const val TOP_DP = 112 }

/** 0.6.26 Da Vinci #3/#4 Plans segmented control + pin source chip. */
object PlanSegments {
    val MODES = listOf(TravelMode.ENGINE to "Drive", TravelMode.FOOT to "Walk", TravelMode.BIKE to "Bike")
    fun sourceChip(byRoad: Boolean, m: TravelMode) = if (byRoad) "by road · ${MODES.first { it.first == m }.second}" else "straight line"
}
/** 0.6.26 Map labels: YOU and HOME merge into one label when you are at home (on-device finding, 0.6.25). */
object MapLabels {
    /** 0.6.60: YOU/home label tries below the dot first (as before), then above, then to the right, then left, so it never sits on a hazard chip and prefers the on-screen side. */
    val YOU_ANCHORS = arrayOf("top", "bottom", "left", "right")
    /** Within this many miles of home = "at home" for labeling (Setting; warns outside 0.01-0.5). */
    var atHomeMi = 0.05; set(v) { field = v; Tunables.warnRange("atHomeMi", v, 0.01, 0.5) }
    const val PIN_ANCHOR = "bottom"
    /** Marker art tip sits at 96% of the height (Da Vinci anchor 0.5, 0.96): nudge down 4% of 40 dp so the tip is on the point. */
    const val PIN_TIP_OFFSET_PX = 1.6f
    data class L(val you: String, val home: String)
    /** 0.6.97 F59: the map draws no YOU text, so there is no merge; HOME always reads "HOME" (at home too). */
    const val HOME = "HOME"
    /** 0.6.97 F59 a11y: the dot's spoken name. */
    const val YOU_A11Y = "Your location"
    fun of(me: LatLon?, home: LatLon?): L = L("", HOME)
}
