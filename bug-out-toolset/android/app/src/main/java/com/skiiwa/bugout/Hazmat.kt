package com.skiiwa.bugout

import org.json.JSONObject

/*
 * 0.6.87 hazmat v1.2 (davinci-hazmat-v1.2 67df3b54, yard-hazmat v1.2, skippy-hazmat B1-B3/C1-C4).
 * - Per-trip flag, OFF at the start of EVERY trip, never auto-on, never a profile/prefs setting (H1, H5).
 * - Lives in the trip's saved state (rememberSaveable bundle): a trip restored after Android kills the app keeps it;
 *   a trip that comes back without it ends visibly ([ENDED]) and never resumes with hazmat OFF (B1, H19).
 * - Every routing request for the trip, including automatic reroutes, is rebuilt from [Trip] (B2, H20, H21, H23).
 * - Online: TomTom Calculate Route (travelMode=truck + vehicleLoadType). Key from the TOMTOM_API_KEY secret or untracked
 *   local config via BuildConfig/runtime entry only; never logged ([redact]). Offline Valhalla hazmat=true is the fallback
 *   and is always NOT-VERIFIED. No counts of avoided roads anywhere (B3); no "safe", "legal", "avoids N", "avoids tolls".
 */
object Hazmat {
    const val CHIP = "◆ Hazmat load"
    const val NAV_CHIP = "◆ Hazmat load"   // 0.6.89 #8: gate 0.6.88 #15 — the chip reads "◆ Hazmat load" everywhere
    const val SHEET_TITLE = "Hazmat load"
    const val LINE_VERIFIED = "Hazmat route · restricted roads in map data avoided"
    const val LINE_NOT = "⚠ Hazmat restrictions not checked · follow posted signs"
    const val ENDED = "Trip ended · hazmat not restored. Pin kept: set hazmat, then tap Navigate."   // vc114 MF5 (the pin is kept and held)
    const val NO_ROUTE = "No hazmat-compatible route found in map data."
    const val TIME_WINDOW = "Time-of-day hazmat limits on this route not checked."
    const val LAST_STRETCH = "Last stretch not hazmat-routed. Follow local delivery rules."
    const val HRCQ = "HRCQ preferred-route rules not modeled. Follow your route plan."
    const val AMBER = 0xFFE69F00
    /** H22: routed endpoint farther than this from the destination (or gate pin) = final-approach caveat. EST, tune on real stops. */
    const val ENDPOINT_M = 50.0
    /** H13: toggles within this window collapse into one reroute with the last state. EST. */
    const val DEBOUNCE_MS = 2000L
    val CLASSES = 1..9

    /** "+X mi / +Y min vs normal truck route" — only when a second (non-hazmat) request was really made. Estimated. */
    fun delta(hz: RoadRoute, normal: RoadRoute?): String? = normal?.let {
        "+${Us.dist((hz.km - it.km).coerceAtLeast(0.0))} / +${(hz.min - it.min).toInt().coerceAtLeast(0)} min vs normal truck route (est.)" }

    val ALL_TEXT get() = listOf(CHIP, NAV_CHIP, SHEET_TITLE, LINE_VERIFIED, LINE_NOT, ENDED, NO_ROUTE, TIME_WINDOW, LAST_STRETCH, HRCQ)
    private val BANNED = listOf(Regex("\\bsafe\\b", RegexOption.IGNORE_CASE), Regex("\\blegal\\b", RegexOption.IGNORE_CASE), Regex("compliant", RegexOption.IGNORE_CASE),
        Regex("approved", RegexOption.IGNORE_CASE), Regex("hazmat-safe", RegexOption.IGNORE_CASE), Regex("avoids\\s+\\d", RegexOption.IGNORE_CASE),
        Regex("avoids\\s+N\\b"), Regex("avoids tolls", RegexOption.IGNORE_CASE))
    fun banned(s: String) = BANNED.any { it.containsMatchIn(s) }

    enum class State { OFF, VERIFIED, NOT_VERIFIED, NO_ROUTE }
    enum class Engine { ONLINE, OFFLINE }

    /** One trip's hazmat setting. [pin] ties it to the trip's destination so a new trip never inherits it. */
    data class Trip(val pin: String, val on: Boolean = false, val classes: Set<Int> = emptySet())
    fun pinKey(p: LatLon?) = p?.let { "%.6f,%.6f".format(java.util.Locale.US, it.lat, it.lng) }
    /** H1: every new trip starts OFF, whatever the last trip was. */
    fun newTrip(pin: LatLon) = Trip(pinKey(pin)!!)
    /** Saved-state (bundle) form. Not prefs, not profile (H5). */
    fun save(t: Trip?): Any? = t?.let { arrayListOf<Any>(it.pin, it.on, it.classes.sorted().joinToString(",")) }
    fun load(v: Any?): Trip? = (v as? List<*>)?.takeIf { it.size == 3 }?.let { l ->
        Trip(l[0] as? String ?: return null, l[1] as? Boolean ?: return null, (l[2] as? String).orEmpty().split(',').mapNotNull { it.toIntOrNull() }.filter { it in CLASSES }.toSet()) }
    val SAVER = androidx.compose.runtime.saveable.Saver<Trip?, Any>({ save(it) }, { load(it) })

    sealed class Restore { data class Resume(val trip: Trip) : Restore(); object End : Restore(); object None : Restore() }
    /**
     * B1/H19 on a cold start: [pin] is the trip restored from storage, [saved] what the saved-state bundle gave back.
     * Resume only with the trip's own record; a hazmat-capable (Semi) trip without one ends visibly. Never resumes OFF silently.
     */
    fun restore(pin: LatLon?, saved: Trip?, semi: Boolean): Restore = when {
        pin == null -> Restore.None
        saved != null && saved.pin == pinKey(pin) -> Restore.Resume(saved)
        semi -> Restore.End
        else -> Restore.None
    }

    /** All 9 US classes when none are picked (most restrictive, EST choice). */
    fun loadTypes(t: Trip) = (t.classes.ifEmpty { CLASSES.toSet() }).sorted().map { "USHazmatClass$it" }

    /** The request this trip sends: always rebuilt from the trip, never from the previous request or engine state (H23). */
    fun req(base: RouteReq, t: Trip?): RouteReq = base.copy(hazmat = t?.on == true, hazClasses = if (t?.on == true) t.classes else emptySet())

    /**
     * §4 states. Offline (Valhalla) is NOT-VERIFIED: a missing tag ≠ verified and classes aren't modeled offline.
     * Online is VERIFIED only when effectiveSettings echoes vehicleLoadType (H6).
     */
    fun state(t: Trip?, engine: Engine, route: RoadRoute?, echoed: Boolean, noRoute: Boolean = false): State = when {
        t?.on != true -> State.OFF
        noRoute -> State.NO_ROUTE
        route == null -> State.NOT_VERIFIED
        engine == Engine.ONLINE && echoed -> State.VERIFIED
        else -> State.NOT_VERIFIED
    }
    /** The one card line (no counts anywhere). */
    fun cardLine(s: State): String? = when (s) { State.OFF -> null; State.VERIFIED -> LINE_VERIFIED; State.NOT_VERIFIED -> LINE_NOT; State.NO_ROUTE -> NO_ROUTE }
    /** Caveat lines while ON (0.6.89 #8, v1.2: the one card line carries "not checked"; no extra generic/redundant lines). */
    fun caveats(s: State, t: Trip?, endpointFar: Boolean): List<String> = if (t?.on != true) emptyList() else buildList {
        if (s == State.NO_ROUTE) add(NO_ROUTE)
        if (7 in t.classes) add(HRCQ); if (endpointFar) add(LAST_STRETCH) }

    /** H22: straight-line metres from the decoded last route point to the destination (and gate pin, when there is one). */
    fun endpointFar(path: List<LatLon>, dest: LatLon, gate: LatLon? = null): Boolean {
        val end = path.lastOrNull() ?: return false
        return listOfNotNull(dest, gate).minOf { haversineKm(end, it) * 1000 } > ENDPOINT_M }

    /** H13 debounce: the reroute key changes only after the flag has been still for [DEBOUNCE_MS]. */
    class Debounce(private val ms: Long = DEBOUNCE_MS) { private var lastAt = Long.MIN_VALUE / 2
        fun mark(now: Long) { lastAt = now }; fun waitMs(now: Long) = (lastAt + ms - now).coerceAtLeast(0) }

    /** Local TomTom budget: ≤1 request/s, monthly counter, offline fallback at 80% of the 20,000/month free allowance (EST). */
    class Quota(var month: String = "", var count: Int = 0, private var lastAt: Long = Long.MIN_VALUE / 2) {
        fun allow(now: Long, monthNow: String): Boolean { if (monthNow != month) { month = monthNow; count = 0 }
            return count < FALLBACK_AT && now - lastAt >= 1000 }
        fun used(now: Long) { count++; lastAt = now }
        companion object { const val FREE_PER_MONTH = 20_000; const val FALLBACK_AT = 16_000 } }
}

/** TomTom Calculate Route for hazmat trips. Pure builders/parsers here; the HTTP call is [TomTomHazmat.fetch]. */
object TomTomHazmat {
    const val BASE = "https://api.tomtom.com/routing/1/calculateRoute/"
    /** URL WITHOUT the key. Dims go on the wire in metres/kg; display stays ft/lb. Never sets avoid=tollRoads/tunnels (H10, H16). */
    fun url(a: LatLon, b: LatLon, truck: Truck, t: Hazmat.Trip): String = buildString {
        append(BASE).append("%.6f,%.6f:%.6f,%.6f/json".format(java.util.Locale.US, a.lat, a.lng, b.lat, b.lng))
        append("?travelMode=truck&vehicleCommercial=true")
        if (t.on) Hazmat.loadTypes(t).forEach { append("&vehicleLoadType=").append(it) }
        append("&vehicleHeight=").append(upM(truck.heightM)).append("&vehicleWeight=").append(upKg(truck.weightT)).append("&vehicleLength=").append(upM(truck.lengthM))
        append("&report=effectiveSettings&sectionType=tunnel&sectionType=toll&instructionsType=text&language=en-US")
    }
    /** 0.6.97 (FDS item 8A, Yard call 6): every dimension TomTom is told is rounded UP, never below the truck. One helper for all of them
     *  (height, length, and any width/axle weight added later): metres to 2 decimals, Locale.US; tonnes to whole kg. Display stays ft/lb. */
    fun upM(m: Double): String = "%.2f".format(java.util.Locale.US, kotlin.math.ceil(m * 100 - 1e-9) / 100)
    fun upKg(tonnes: Double): Int = kotlin.math.ceil(tonnes * 1000 - 1e-6).toInt()
    fun withKey(url: String, key: String) = "$url&key=$key"
    /** Anything that may hold the key, made loggable. */
    fun redact(s: String) = s.replace(Regex("([?&]key=)[^&\\s]+"), "$1REDACTED")
    data class Result(val route: RoadRoute?, val echoed: Boolean, val noRoute: Boolean = false)
    fun parse(body: String): Result {
        val o = JSONObject(body); val routes = o.optJSONArray("routes")
        if (routes == null || routes.length() == 0) return Result(null, false, noRoute = o.optJSONObject("error") != null || o.has("detailedError"))
        val r = routes.getJSONObject(0); val sum = r.getJSONObject("summary")
        val pts = ArrayList<LatLon>(); val legs = r.optJSONArray("legs")
        for (i in 0 until (legs?.length() ?: 0)) { val p = legs!!.getJSONObject(i).optJSONArray("points") ?: continue
            for (j in 0 until p.length()) { val q = p.getJSONObject(j); pts += LatLon(q.getDouble("latitude"), q.getDouble("longitude")) } }
        val km = sum.getDouble("lengthInMeters") / 1000; val min = sum.getDouble("travelTimeInSeconds") / 60
        val ins = r.optJSONObject("guidance")?.optJSONArray("instructions"); val steps = ArrayList<Step>()
        if (ins != null) for (i in 0 until ins.length()) { val a = ins.getJSONObject(i); val b = if (i + 1 < ins.length()) ins.getJSONObject(i + 1) else null
            val dKm = ((b?.optDouble("routeOffsetInMeters") ?: sum.getDouble("lengthInMeters")) - a.optDouble("routeOffsetInMeters", 0.0)) / 1000
            val dMin = ((b?.optDouble("travelTimeInSeconds") ?: sum.getDouble("travelTimeInSeconds")) - a.optDouble("travelTimeInSeconds", 0.0)) / 60
            steps += Step(a.optString("message", a.optString("maneuver", "Continue")), dKm.coerceAtLeast(0.0), dMin.coerceAtLeast(0.0), a.optString("street").trim().takeIf { it.isNotEmpty() }) }
        val eff = o.optJSONObject("report")?.optJSONArray("effectiveSettings"); var echoed = false
        for (i in 0 until (eff?.length() ?: 0)) if (eff!!.getJSONObject(i).optString("key") == "vehicleLoadType" && eff.getJSONObject(i).optString("value").isNotBlank()) echoed = true
        return Result(RoadRoute(pts, km, min, steps, "TomTom", emptyList(), confidence = Confidence.MOTOR, mode = TravelMode.SEMI), echoed)
    }
    /** Blocking call (run off the main thread). null = failure/429/offline -> caller falls back to offline Valhalla + NOT-VERIFIED. */
    fun fetch(a: LatLon, b: LatLon, truck: Truck, t: Hazmat.Trip, key: String, timeoutMs: Int = 8000): Result? {
        if (key.isBlank()) return null
        return runCatching { val c = java.net.URL(withKey(url(a, b, truck, t), key)).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            try { when (c.responseCode) { 200 -> parse(c.inputStream.bufferedReader().readText())
                400, 404 -> Result(null, false, noRoute = runCatching { c.errorStream?.bufferedReader()?.readText().orEmpty().contains("NO_ROUTE_FOUND") }.getOrDefault(false))
                else -> null } } finally { c.disconnect() } }.getOrNull()
    }
}

/** Android side of the online hazmat path: key + local quota. Never logs the URL or key. */
object HazmatOnline {
    private val quota = Hazmat.Quota()
    private fun month(now: Long) = java.text.SimpleDateFormat("yyyyMM", java.util.Locale.US).format(java.util.Date(now))
    /** null = not tried / failed -> offline Valhalla fallback (NOT-VERIFIED). [excludes] non-empty -> offline only (closures stay hard). */
    fun route(ctx: android.content.Context, a: LatLon, b: LatLon, truck: Truck, t: Hazmat.Trip, excludes: List<Hazard>): TomTomHazmat.Result? {
        if (!t.on || excludes.isNotEmpty()) return null
        val key = TrafficKey.get(ctx).ifEmpty { BuildConfig.TOMTOM_KEY }; if (key.isBlank()) return null
        val pr = ctx.getSharedPreferences("tomtom_quota", 0); val now = System.currentTimeMillis(); val m = month(now)
        synchronized(quota) { if (quota.month.isEmpty()) { quota.month = pr.getString("month", m) ?: m; quota.count = pr.getInt("count", 0) }
            if (!quota.allow(now, m)) return null; quota.used(now); pr.edit().putString("month", quota.month).putInt("count", quota.count).apply() }
        return TomTomHazmat.fetch(a, b, truck, t, key).also { BLog.i("BugOutHazmat") { "online ${if (it?.route != null) "route echoed=${it.echoed}" else if (it?.noRoute == true) "no-route" else "failed -> offline"}" } }
    }
}
