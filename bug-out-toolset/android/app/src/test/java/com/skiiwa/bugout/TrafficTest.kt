package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class TrafficTest {
    private val now = 10_000_000L
    @Test fun offByDefaultAndWhenOff() = assertEquals(Traffic.Status.OFF, Traffic.status(false, true, true, now, now))
    @Test fun liveWithAge() {
        val s = Traffic.status(true, true, true, now - 2 * 60_000, now)
        assertEquals(Traffic.Status.LIVE, s); assertEquals("traffic 2m", Traffic.label(s, now - 2 * 60_000, now)); assertFalse(Traffic.greyed(s))
    }
    @Test fun staleAfterFiveMinutes() {
        val s = Traffic.status(true, true, true, now - 6 * 60_000, now)
        assertEquals(Traffic.Status.STALE, s); assertTrue(Traffic.greyed(s)); assertTrue(Traffic.label(s, now - 6 * 60_000, now).startsWith("traffic stale"))
        assertEquals(Traffic.Status.LIVE, Traffic.status(true, true, true, now - 5 * 60_000, now))
    }
    @Test fun offlineWinsOverAge() {
        val s = Traffic.status(true, true, false, now, now); assertEquals(Traffic.Status.OFFLINE_CACHED, s); assertTrue(Traffic.greyed(s))
    }
    @Test fun noKeyIsGreyNotCrash() = assertTrue(Traffic.greyed(Traffic.status(true, false, true, null, now)))
    @Test fun loadingBeforeFirstTiles() = assertEquals(Traffic.Status.LOADING, Traffic.status(true, true, true, null, now))
    @Test fun relative0FlowTiles() = assertTrue(Traffic.tileUrl("K").contains("/traffic/map/4/tile/flow/relative0/{z}/{x}/{y}.png"))
    @Test fun redactsKeyInLogs() {
        val m = Traffic.redact("cancelled (" + Traffic.tileUrl("ABCDEF0123") + ")")
        assertFalse(m.contains("ABCDEF0123")); assertTrue(m.contains("key=***"))
    }
}
