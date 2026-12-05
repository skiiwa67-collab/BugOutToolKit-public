package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.54: EASY items from REVIEW-0.6.53 (tinkabot, Perseus). */
class V0654Test {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun r(cat: String, name: String, lat: Double, lng: Double, min: Double) = Reach(Hotspot(cat, name, LatLon(lat, lng), "t"), 1.0, min, true)

    @Test fun places_noAutomaticReverseGeocode() { val m = src("MainActivity.kt")
        assertFalse(m.contains("LaunchedEffect(saved, home)"))
        // vc123 (2/4): the saved-place rows moved to PlacesList123; the address is still looked up only from the row's own "Address" tap
        val l = src("PlacesList123.kt"); assertTrue(l.contains("\"Address\" to { addr(c, p.at, addrOf, lookUp) }")); assertFalse(l.contains("LaunchedEffect(saved")) }
    @Test fun btAutoSendDefaultOff() { assertFalse(BtPair.autoSendOnBond) }
    @Test fun hotspotNullIsOther() { assertEquals("Other", Hotspots.label(null)); assertEquals("Other", Hotspots.label("nope")); assertEquals("Hospital", Hotspots.label("hospital")) }
    @Test fun gearTitle() { assertEquals("Gear", Screen.INVENTORY.title); assertTrue(src("Vc136.kt").contains("Sheets136.title(\"Gear\", inv.size)")) }
    @Test fun checkInPlain() { assertTrue(StoreForward().status().startsWith("Last check-in: never")) }
    @Test fun routeSheetRanksClosedLastNeverHides() { RouteDedup.reset()
        val rows = RouteDedup.dedupe(listOf(r("nss_shelter", "Martin Luther King Community Center (cap ?, CLOSED)", 32.72465, -97.23523, 10.0),
            r("community", "Martin Luther King Community Center", 32.72948, -97.23441, 12.0), r("school", "Other School", 32.7, -97.2, 5.0), r("nss_shelter", "A Rec (cap 1, CLOSED)", 33.0, -97.0, 3.0)))
        val s = RouteDedup.suggest(rows); assertEquals(3, s.size); assertEquals("Other School", s.first().r.h.name)
        assertTrue(s.drop(1).all { RouteDedup.label(it).contains("CLOSED") }) }
    @Test fun homeCoordsHiddenByDefault() { val m = src("MainActivity.kt"); assertTrue(m.contains("var showCoords by remember { mutableStateOf(false) }") && m.contains("Saved home: \${masked(home)}")) }
    @Test fun homeShowsPacks() { assertTrue(src("MainActivity.kt").contains("testTag(\"home:packs\")")) }
    @Test fun pairLogMasksMacs() { assertEquals(0, src("BtPairScreen.kt").lines().count { it.contains("PairLog.add") && Regex("\\$\\{d\\.address\\}").containsMatchIn(it) }) }
    @Test fun trafficKeyFullyMasked() { assertFalse(TrafficKey.masked("abcdef12").contains("12")) }
    @Test fun meshCardSaysNotBugOutOnce() { assertFalse(src("MeshMapScreen.kt").contains("Not a BugOutToolKit phone.")); assertFalse(src("MeshMapScreen.kt").contains("dash(cnt.appPeers)")) }
    @Test fun homeUnknownWhenStale() { assertEquals("UNKNOWN (no fresh data)", HomeStatus.label(Phase.NORMAL, true)); assertEquals("NORMAL", HomeStatus.label(Phase.NORMAL, false))
        assertEquals("BUG OUT", HomeStatus.label(Phase.BUG_OUT, true)); assertTrue(HomeStatus.unknown(false, true)) }
    @Test fun readyCheck() { val r = HomeStatus.ready(false, false, listOf(null), 0); assertEquals(4, r.size); assertTrue(r.none { it.first })
        assertTrue(HomeStatus.ready(true, true, listOf(1L), 1).all { it.first }) }
    @Test fun notReached() { val now = 100_000_000L
        assertTrue(ReachRule.notReached(Danger.HIGH, null, now)); assertFalse(ReachRule.notReached(Danger.MED, null, now))
        assertFalse(ReachRule.notReached(Danger.HIGH, now - 60_000, now)); assertTrue(ReachRule.notReached(Danger.HIGH, now - 11 * 60_000, now))
        assertTrue(ReachRule.banner("Noah", false).contains("mesh is off")) }
    @Test fun simButtonsOnlyInDrill() { val m = src("MainActivity.kt"); assertFalse(m.contains("if (BuildConfig.DEBUG || drillMode) {")); assertTrue(m.contains("testTag(\"drillBanner\")")) }
}
