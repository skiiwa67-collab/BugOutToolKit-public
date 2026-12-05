package com.skiiwa.bugout

/*
 * 0.6.15 tinkabot §1.0 (rev 97e74f7): mode from OFFICIAL feed health only. Crowd reports can never put the app into GRID_DOWN.
 * Stale: now - lastGood > staleAfterMin, OR failedFetches >= feedRetryCount (3).
 * Reconciled with DESIGN-disaster-data-priority.md "Staleness thresholds" (Ada's choice): each feed's staleAfterMin defaults to that
 * table's value when the feed is listed (radar 15, NWS CAP 10, SPC 30, LSR 60, NWPS 60, USGS 10, NHC 180); otherwise
 * feedStaleFactor (3) x the feed's normal publish interval. The table is the more specific, already-reviewed value, so it wins;
 * both stay Settings. "Unavailable" (table column 2) = the retry rule here.
 * Enter GRID_DOWN after ALL alerting-capable feeds have been stale for gridDownEnterMin (10); exit after one is fresh for
 * gridDownExitFreshMin (15) AND gridDownExitPolls (3) good polls in a row.
 */
object FeedParams {
    var feedStaleFactor = 3.0; var feedRetryCount = 3
    var gridDownEnterMin = 10.0; var gridDownExitFreshMin = 15.0; var gridDownExitPolls = 3
    /** Data-priority table defaults (min). */
    /** 0.6.20: Setting (Perseus #8), editable per feed. */
    val TABLE_STALE_MIN = mutableMapOf("radar" to 15.0, "nws_cap" to 10.0, "spc" to 30.0, "lsr" to 60.0, "nwps" to 60.0, "usgs" to 10.0, "nhc" to 180.0)
}
data class FeedHealth(val feedId: String, val lastGoodMs: Long, val expectedIntervalMin: Double, val alerting: Boolean,
                      val failedFetches: Int = 0, val goodPollsInRow: Int = 0, val freshSinceMs: Long? = null) {
    val staleAfterMin get() = FeedParams.TABLE_STALE_MIN[feedId] ?: FeedParams.feedStaleFactor * expectedIntervalMin
    fun stale(nowMs: Long) = nowMs - lastGoodMs > staleAfterMin * 60_000 || failedFetches >= FeedParams.feedRetryCount
}
class FeedMode {
    var mode = AlertMode.NORMAL; private set
    private var allStaleSince: Long? = null
    fun update(feeds: List<FeedHealth>, nowMs: Long): AlertMode {
        val alerting = feeds.filter { it.alerting }
        val allStale = alerting.isNotEmpty() && alerting.all { it.stale(nowMs) }
        if (mode == AlertMode.NORMAL) {
            if (allStale) { val s = allStaleSince ?: nowMs.also { allStaleSince = it }
                if (nowMs - s >= FeedParams.gridDownEnterMin * 60_000) mode = AlertMode.GRID_DOWN } else allStaleSince = null
        } else {
            val back = alerting.any { !it.stale(nowMs) && it.goodPollsInRow >= FeedParams.gridDownExitPolls && it.freshSinceMs != null &&
                nowMs - it.freshSinceMs >= FeedParams.gridDownExitFreshMin * 60_000 }
            if (back) { mode = AlertMode.NORMAL; allStaleSince = null } }
        return mode }
    fun officialsDown() = mode == AlertMode.GRID_DOWN
}
