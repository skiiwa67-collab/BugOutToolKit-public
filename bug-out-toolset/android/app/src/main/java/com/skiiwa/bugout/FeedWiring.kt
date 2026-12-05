package com.skiiwa.bugout

import kotlin.math.log10

/*
 * 0.6.20: wiring of tinkabot's OfficialFeeds (d967bac) into the app.
 *  - items() -> AlertHub (AlertNotifier + PushGate), grid-down = officialFeeds.mode.officialsDown() (app-wide).
 *  - Location: last known fix (no new permission; null if not granted) else Home. NWS gets the point; IPAWS gets the state FIPS
 *    from the NWS /points lookup (relativeLocation state), cached.
 *  - Quakes: level by IMPACT at the user (ShakeMap radius when known, else MMI from distance via QuakeRadius), never the M4.5/M6.0 label.
 */
object QuakeImpact {
    /** WATCH when MMI at the user is within this many units below the threshold (Setting). */
    var watchMmiBelow = 1.0; set(v) { field = v; Tunables.warnRange("quakeWatchMmiBelow", v, 0.5, 3.0) }
    /** Inverse of QuakeRadius.estimateKm: MMI = 3.67 + 1.17 M - 3.19 log10(d km). */
    fun mmiAt(mag: Double, distKm: Double) = 3.67 + 1.17 * mag - 3.19 * log10(maxOf(1.0, distKm))
    fun level(mag: Double?, distKm: Double?, shakeMapMi: Double? = null): AlertLevel {
        if (mag == null || distKm == null) return AlertLevel.POSSIBLE
        if (shakeMapMi != null) { val dMi = distKm * Us.MI_PER_KM
            return when { dMi <= shakeMapMi -> AlertLevel.TOP; dMi <= 2 * shakeMapMi -> AlertLevel.WATCH; else -> AlertLevel.POSSIBLE } }
        val m = mmiAt(mag, distKm)
        return when { m >= QuakeRadius.MMI -> AlertLevel.TOP; m >= QuakeRadius.MMI - watchMmiBelow -> AlertLevel.WATCH; else -> AlertLevel.POSSIBLE } }
    fun relevel(it: OfficialItem, me: LatLon?, shakeMapMi: (String) -> Double? = { null }): OfficialItem {
        if (it.feedId != "usgs") return it
        val d = if (me != null && it.at != null) haversineKm(me, it.at) else null
        val lv = level(it.incident?.magnitude, d, it.incident?.usgsEventId?.let(shakeMapMi))
        return it.copy(decision = it.decision.copy(level = lv)) }
}

object StateFips {
    val BY_ABBR = mapOf("AL" to "01","AK" to "02","AZ" to "04","AR" to "05","CA" to "06","CO" to "08","CT" to "09","DE" to "10","DC" to "11","FL" to "12",
        "GA" to "13","HI" to "15","ID" to "16","IL" to "17","IN" to "18","IA" to "19","KS" to "20","KY" to "21","LA" to "22","ME" to "23","MD" to "24",
        "MA" to "25","MI" to "26","MN" to "27","MS" to "28","MO" to "29","MT" to "30","NE" to "31","NV" to "32","NH" to "33","NJ" to "34","NM" to "35",
        "NY" to "36","NC" to "37","ND" to "38","OH" to "39","OK" to "40","OR" to "41","PA" to "42","RI" to "44","SC" to "45","SD" to "46","TN" to "47",
        "TX" to "48","UT" to "49","VT" to "50","VA" to "51","WA" to "53","WV" to "54","WI" to "55","WY" to "56","PR" to "72")
    /** From an api.weather.gov /points body. */
    fun fromNwsPoints(body: String): String? = runCatching {
        BY_ABBR[org.json.JSONObject(body).getJSONObject("properties").getJSONObject("relativeLocation").getJSONObject("properties").getString("state")] }.getOrNull()
}

/** One feed cycle, Android-free so it is unit-testable: poll due feeds, re-level quakes, push via the hub.
 *  0.6.92: NWS/IPAWS go through [OfficialAlertEngine] (area match, event-key dedupe persisted in [store], cancel on end);
 *  USGS and hospital keep the old path. Every push still goes OfficialIntake.treeInput -> AlertLogicTree -> hub (PushGate). */
class FeedCycle(val feeds: OfficialFeeds, val hub: AlertHub, private val http: HttpFetcher = UrlFetcher, val store: AlertKeyStore = AlertKeyStore(null),
                zone: java.time.ZoneId = java.time.ZoneId.systemDefault()) {
    val lastPoll = mutableMapOf<String, Long>()
    val engine = OfficialAlertEngine(store, zone)
    private val points = PointsLookup(http)
    fun locate(me: LatLon?) = locate(AlertLocation.legacy(me))
    fun locate(loc: AlertLocation) {
        val me = loc.point
        feeds.feeds.filterIsInstance<NwsAlertsFeed>().forEach { it.point = me }
        // the route corridor applies only while nav is live (Saxon C3): states it crosses -> one ?area= query, zones -> zone match
        val rz = loc.route?.takeIf { it.size >= 2 }?.let { runCatching { points.route(it) }.getOrNull() }
        engine.routeZones = rz
        feeds.feeds.filterIsInstance<NwsAlertsFeed>().forEach { it.routeAreas = rz?.states ?: emptySet() }
        if (me != null) { val pt = runCatching { points.at(me) }.getOrNull()
            engine.hereZones = pt?.zones
            pt?.state?.let { StateFips.BY_ABBR[it] }?.let { store.meta["stateFips"] = it } } else engine.hereZones = null
        // /points failed: keep the last known state (persisted), never go nationwide silently (FA-02)
        val f = if (me != null) store.meta["stateFips"] else null
        engine.stateFips = f
        feeds.feeds.filterIsInstance<IpawsEasFeed>().forEach { it.stateFips = f } }
    /** Returns the number of notifications actually sent (PushGate decides). */
    fun run(nowMs: Long, me: LatLon?): Int = run(nowMs, AlertLocation.legacy(me))
    fun run(nowMs: Long, loc: AlertLocation): Int {
        locate(loc); val me = loc.point
        val due = feeds.due(nowMs, lastPoll); if (due.isNotEmpty()) { feeds.poll(nowMs, due); due.forEach { lastPoll[it] = nowMs } } else feeds.refresh(nowMs)
        // 0.6.27 Perseus #4: every official item goes through the tree (officialCoversUser); POSSIBLE is shown, not dropped.
        val up = !hub.officialsDown(me)
        val legacy = feeds.items().filter { it.feedId !in engine.feedIds }.filter { it.expiresMs == null || it.expiresMs > nowMs }.map { QuakeImpact.relevel(it, me) }
            .count { AlertLogicTree.run(OfficialIntake.treeInput(it, me, up), hub) }
        // server time (Date header) decides ends, not the phone clock (FA-25)
        val skew = feeds.feeds.filterIsInstance<NwsAlertsFeed>().firstNotNullOfOrNull { it.skewMs }?.takeIf { kotlin.math.abs(it) > 120_000 } ?: 0L
        val official = engine.cycle(feeds.last.values, loc, nowMs + skew,
            push = { it, spec, level -> AlertLogicTree.run(OfficialIntake.treeInput(it.copy(decision = it.decision.copy(level = level)), me, up, covers = true, notif = spec), hub) },
            cancel = { hub.cancel(it) })
        return legacy + official }
    /** Next run delay: the shortest feed interval (minutes). */
    fun nextDelayMin() = feeds.feeds.minOf { it.expectedIntervalMin }
}

/** WorkManager job: one cycle, then re-enqueue itself after the shortest feed interval (periodic work can't go below 15 min). */
class FeedWorker(c: android.content.Context, p: androidx.work.WorkerParameters) : androidx.work.Worker(c, p) {
    override fun doWork(): Result {
        val ctx = applicationContext; AppAlerts.init(ctx)
        // 0.6.92 (Saxon A1): fresh fix, else the last fix of any age (persisted; the OS denies background location), else Home, else none.
        val now = System.currentTimeMillis()
        val fix = GpsHub.fix ?: lastKnownFix(ctx)
        fix?.let { AlertFixStore.note(ctx, it) }
        val loc = AlertLocator.pick(fix, AlertFixStore.get(ctx), HomeStore.get(ctx), now, AlertRoute.path)
        val cyc = AppAlerts.cycle(ctx)
        runCatching { cyc.run(now, loc) }
        schedule(ctx, cyc.nextDelayMin())
        return Result.success() }
    companion object {
        const val NAME = "official-feeds"
        fun schedule(c: android.content.Context, delayMin: Double = 0.0) {
            val req = androidx.work.OneTimeWorkRequestBuilder<FeedWorker>()
                .setInitialDelay((delayMin * 60_000).toLong(), java.util.concurrent.TimeUnit.MILLISECONDS).build()
            androidx.work.WorkManager.getInstance(c).enqueueUniqueWork(NAME,
                if (delayMin == 0.0) androidx.work.ExistingWorkPolicy.KEEP else androidx.work.ExistingWorkPolicy.REPLACE, req) }
    }
}
