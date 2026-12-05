package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class OfficialFeedsTest {
    private fun fx(n: String) = File("src/test/resources/feeds/$n").readText()
    private class Fake(var res: HttpResult) : HttpFetcher { val calls = mutableListOf<Pair<String, Map<String, String>>>()
        override fun get(url: String, headers: Map<String, String>) = res.also { calls += url to headers } }
    private val down = HttpResult(-1, null)
    private val t0 = 1_791_984_000_000L
    private fun min(m: Double) = (m * 60_000).toLong()

    @Test fun nws_parsesLiveFixture_andSendsUserAgent() {
        val http = Fake(HttpResult(200, fx("nws_alerts_active_TX.json"))); val f = NwsAlertsFeed(http, MemoryFeedCache(), area = "TX")
        val r = f.poll(null, t0)
        assertEquals(9, r.items.size); assertTrue(http.calls[0].second["User-Agent"]!!.startsWith("BugOutToolKit"))
        assertEquals("https://api.weather.gov/alerts/active?area=TX", http.calls[0].first)
        val ffw = r.items.first { it.decision.text.contains("Flash Flood Warning") }
        assertEquals(IncidentType.FLOOD, ffw.incident!!.type); assertNotNull(ffw.at); assertTrue(ffw.decision.sources.contains(SourceKind.OFFICIAL))
        assertTrue(r.items.all { it.sentMs != null && it.expiresMs != null })
        assertTrue(r.items.any { it.at == null })   // zone-only alerts have no geometry
        assertEquals(AlertLevel.POSSIBLE, r.items.first { it.decision.text.startsWith("Flood Advisory") }.decision.level)
    }
    @Test fun nws_pointUrl() { val http = Fake(HttpResult(200, "{\"features\":[]}"))
        NwsAlertsFeed(http, MemoryFeedCache(), LatLon(32.78, -96.8)).poll(null, t0)
        assertEquals("https://api.weather.gov/alerts/active?point=32.7800,-96.8000", http.calls[0].first) }

    @Test fun usgs_parsesInUsUnits() {
        val r = UsgsQuakeFeed(Fake(HttpResult(200, fx("usgs_2.5_day.geojson"))), MemoryFeedCache()).poll(null, t0)
        assertEquals(34, r.items.size); val q = r.items[0]
        assertEquals(IncidentType.EARTHQUAKE, q.incident!!.type); assertEquals(2.9, q.incident!!.magnitude!!, 0.0)
        assertEquals("aka2026ujebcw", q.incident!!.usgsEventId); assertEquals(61.878, q.at!!.lat, 1e-6)
        assertFalse(q.decision.text.contains(" km")); assertTrue(q.decision.text.contains("8.7 mi ENE of Glacier View"))
        assertTrue(q.decision.text.contains("10.4 mi deep"))
    }
    @Test fun usgs_magnitudeLevelsAreSettings() { OfficialFeedParams.usgsWatchMag = 2.0
        assertTrue(Tunables.warnings.containsKey("usgsWatchMag"))
        val r = UsgsQuakeFeed(Fake(HttpResult(200, fx("usgs_2.5_day.geojson"))), MemoryFeedCache()).poll(null, t0)
        assertEquals(2.0, OfficialFeedParams.usgsWatchMag, 0.0)    // kept, not clamped
        assertTrue(r.items.all { it.decision.level != AlertLevel.POSSIBLE })
        OfficialFeedParams.usgsWatchMag = 4.5; assertFalse(Tunables.warnings.containsKey("usgsWatchMag")) }

    @Test fun ipaws_atomIndex_skipsTests_andMapsCodes() {
        assertEquals(0, IpawsEasFeed(Fake(HttpResult(200, fx("ipaws_eas_feed.xml"))), MemoryFeedCache()).poll(null, t0).items.size) // only RWT
        val xml = fx("ipaws_eas_feed.xml").replace("RWT", "TOR")
        val r = IpawsEasFeed(Fake(HttpResult(200, xml)), MemoryFeedCache()).poll(null, t0)
        assertEquals(1, r.items.size); assertEquals(IncidentType.TORNADO, r.items[0].incident!!.type); assertEquals(AlertLevel.TOP, r.items[0].decision.level)
        assertEquals("State FIPS 37", r.items[0].area)
        assertEquals(0, IpawsEasFeed(Fake(HttpResult(200, xml)), MemoryFeedCache(), stateFips = "48").poll(null, t0).items.size)
        assertEquals(0, IpawsEasFeed(Fake(HttpResult(200, fx("ipaws_recent_empty.xml"))), MemoryFeedCache()).poll(null, t0).items.size)
    }
    @Test fun ipaws_rejectsDoctype() { val r = IpawsEasFeed(Fake(HttpResult(200, "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><feed>&e;</feed>")), MemoryFeedCache()).poll(null, t0)
        assertEquals(1, r.health.failedFetches) }

    @Test fun hospital_isLabeledStub_neverCountsTowardGridDown() {
        val h = HospitalDiversionFeed(); val r = h.poll(null, t0)
        assertFalse(h.live); assertFalse(h.alerting); assertTrue(r.error!!.startsWith("stub")); assertTrue(r.items.isEmpty())
        val plugged = HospitalDiversionFeed { listOf(HospitalStatus("Mercy", LatLon(32.8, -96.8), HospState.DIVERTING, "County EM", t0)) }
        val it = plugged.poll(null, t0).items.single(); assertTrue(it.decision.hospitalStatus)
        assertFalse(PushGate.mayPush(it.decision.copy(sources = setOf(SourceKind.CROWD)), officialsDown = true))
    }

    @Test fun failureCounting_cacheServedWithAge_andStaleAt3Tries() {
        val http = Fake(HttpResult(200, fx("usgs_2.5_day.geojson"))); val cache = MemoryFeedCache(); val f = UsgsQuakeFeed(http, cache)
        var h = f.poll(null, t0).health; assertEquals(0, h.failedFetches); assertEquals(1, h.goodPollsInRow)
        http.res = down
        val r1 = f.poll(h, t0 + min(1.0)); h = r1.health
        assertEquals(1, h.failedFetches); assertEquals(0, h.goodPollsInRow); assertNull(h.freshSinceMs)
        assertTrue(r1.fromCache); assertEquals(34, r1.items.size); assertEquals(t0, r1.dataAtMs); assertEquals("1m", r1.ageLabel(t0 + min(1.0)))
        assertFalse(h.stale(t0 + min(1.0)))
        h = f.poll(h, t0 + min(2.0)).health; assertFalse(h.stale(t0 + min(2.0)))
        http.res = HttpResult(503, "busy"); val r3 = f.poll(h, t0 + min(3.0)); h = r3.health
        assertEquals(3, h.failedFetches); assertTrue(h.stale(t0 + min(3.0))); assertEquals("HTTP 503", r3.error)
        http.res = HttpResult(200, "not json"); h = f.poll(h, t0 + min(4.0)).health; assertEquals(4, h.failedFetches)
        http.res = HttpResult(200, fx("usgs_2.5_day.geojson")); h = f.poll(h, t0 + min(5.0)).health
        assertEquals(0, h.failedFetches); assertFalse(h.stale(t0 + min(5.0)))
    }
    @Test fun staleness_3xInterval_unlessTableLists() {
        OfficialFeedParams.ipawsIntervalMin = 2.0
        val ip = IpawsEasFeed(Fake(HttpResult(200, fx("ipaws_recent_empty.xml"))), MemoryFeedCache()).poll(null, t0).health
        assertEquals(6.0, ip.staleAfterMin, 0.0); assertFalse(ip.stale(t0 + min(6.0))); assertTrue(ip.stale(t0 + min(6.1)))
        val nws = NwsAlertsFeed(Fake(HttpResult(200, "{\"features\":[]}")), MemoryFeedCache()).poll(null, t0).health
        assertEquals(10.0, nws.staleAfterMin, 0.0)   // FeedParams table value for nws_cap wins (FeedHealth.kt)
        OfficialFeedParams.nwsIntervalMin = 0.1; assertTrue(Tunables.warnings.containsKey("nwsIntervalMin")); assertEquals(0.1, OfficialFeedParams.nwsIntervalMin, 0.0)
        OfficialFeedParams.nwsIntervalMin = 2.0
    }
    @Test fun fileCache_roundTrip() { val d = kotlin.io.path.createTempDirectory().toFile(); val c = FileFeedCache(d)
        c.put("usgs", "{\n\"a\":1}", 42L); assertEquals("{\n\"a\":1}" to 42L, c.get("usgs")); assertNull(c.get("nws_cap")) }

    @Test fun gridDown_entryAfter10MinAllStale_exitAfter15MinAnd3Polls() {
        val nwsHttp = Fake(HttpResult(200, fx("nws_alerts_active_TX.json"))); val ipHttp = Fake(HttpResult(200, fx("ipaws_eas_feed.xml")))
        val usHttp = Fake(HttpResult(200, fx("usgs_2.5_day.geojson"))); val c = MemoryFeedCache()
        val of = OfficialFeeds(listOf(NwsAlertsFeed(nwsHttp, c, area = "TX"), IpawsEasFeed(ipHttp, c), UsgsQuakeFeed(usHttp, c), HospitalDiversionFeed()))
        assertEquals(AlertMode.NORMAL, of.poll(t0))
        nwsHttp.res = down; ipHttp.res = down
        var t = t0; repeat(3) { t += min(1.0); of.poll(t) }          // 3 failed tries -> both alerting feeds stale
        assertEquals(listOf("nws_cap", "ipaws_cap"), of.staleList(t).filter { it != "usgs" })
        assertEquals(AlertMode.NORMAL, of.poll(t + min(9.0)))           // stale < 10 min
        t += min(10.0); assertEquals(AlertMode.GRID_DOWN, of.poll(t)); assertTrue(of.mode.officialsDown())
        // USGS staying healthy does not prevent GRID_DOWN (not alerting-capable); cached NWS items still served
        assertEquals(9, of.last["nws_cap"]!!.items.size); assertTrue(of.last["nws_cap"]!!.fromCache)
        nwsHttp.res = HttpResult(200, fx("nws_alerts_active_TX.json")); val back = t
        t += min(1.0); assertEquals(AlertMode.GRID_DOWN, of.poll(t))   // one good poll is not enough
        repeat(5) { t += min(2.0); of.poll(t) }
        assertEquals(AlertMode.GRID_DOWN, of.poll(back + min(14.0)))    // 3+ polls but fresh < 15 min
        assertEquals(AlertMode.NORMAL, of.poll(back + min(16.5)))
    }
    @Test fun gridDown_flappingFeedNeverExits() {
        val http = Fake(down); val of = OfficialFeeds(listOf(NwsAlertsFeed(http, MemoryFeedCache())))
        var t = t0; repeat(3) { t += min(1.0); of.poll(t) }; t += min(11.0); assertEquals(AlertMode.GRID_DOWN, of.poll(t))
        repeat(10) { k -> http.res = if (k % 3 == 2) down else HttpResult(200, "{\"features\":[]}"); t += min(2.0); of.poll(t) }
        assertEquals(AlertMode.GRID_DOWN, of.refresh(t))
    }
    @Test fun noSecretsInSource() { val s = File("src/main/java/com/skiiwa/bugout/OfficialFeeds.kt").readText()
        assertFalse(s.contains("tomtom", ignoreCase = true)); assertFalse(Regex("(?i)api[_-]?key\\s*=").containsMatchIn(s)) }
}
