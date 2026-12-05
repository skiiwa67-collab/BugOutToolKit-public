package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class Fix126Test {
    private fun arm(): Arrive.State { var s = Arrive.State(); s = Arrive.step(s, Arrive.Fix(0, 2000.0, 30.0)); return Arrive.step(s, Arrive.Fix(4000, 1900.0, 30.0)) }
    /** vc126c (4): pull into the lot (20 s rolling at 6 mph inside LOT_M), then park at 170 m. */
    private fun crawlIn(s0: Arrive.State, from: Long): Pair<Arrive.State, Long> { var s = s0; var t = from; var d = 195.0
        repeat(20) { s = Arrive.step(s, Arrive.Fix(t, d, 6.0)); d -= 1.2; t += 1000 }; return s to t }
    @Test fun lotArrives() { var (s, t) = crawlIn(arm(), 6_000L)
        val t0 = t; while (t <= t0 + Fix126.LOT_DWELL_MS) { s = Arrive.step(s, Arrive.Fix(t, 170.0, 0.0)); t += 1000 }
        assertEquals(Arrive.Outcome.ARRIVED, s.done) }
    @Test fun redLightAt170mAfterDrivingInDoesNot() { var s = arm(); var t = 10_000L   // vc126c (4): road speed, then a 40 s light
        repeat(40) { s = Arrive.step(s, Arrive.Fix(t, 170.0, 0.0)); t += 1000 }; assertTrue(s.lotArmed); assertNull(s.done) }
    @Test fun stopWithin60mArrivesWithoutCrawl() { var s = arm(); var t = 10_000L
        while (t <= 10_000L + Fix126.LOT_DWELL_MS) { s = Arrive.step(s, Arrive.Fix(t, 58.0, 0.0)); t += 1000 }; assertEquals(Arrive.Outcome.ARRIVED, s.done) }
    @Test fun crawlRule() { assertEquals(5_000L, Fix126.crawl(0, 150.0, 6.0, 9_000)); assertEquals(0L, Fix126.crawl(0, 150.0, 25.0, 1_000))
        assertEquals(0L, Fix126.crawl(0, 250.0, 6.0, 1_000)); assertFalse(Fix126.lotArrived(170.0, 0, 30_000, 14_000)); assertTrue(Fix126.lotArrived(170.0, 0, 30_000, 15_000)) }
    @Test fun shortStopInLotDoesNot() { var s = arm(); var t = 10_000L
        repeat(10) { s = Arrive.step(s, Arrive.Fix(t, 170.0, 0.0)); t += 1000 }; assertNull(s.done) }
    @Test fun outsideLotNever() { var s = arm(); var t = 10_000L
        repeat(40) { s = Arrive.step(s, Arrive.Fix(t, 260.0, 0.0)); t += 1000 }; assertNull(s.done) }
    @Test fun dupWiderThanSnap() = assertTrue(Fix126.DUP_M > MyPins.SNAP_M)
    @Test fun liveCamWins() { val live = CamState(1.0, 2.0, 16.0); val old = CamState(1.0, 2.0, 5.0)
        assertEquals(16.0, Fix126.camStart(live, old, old).zoom, 0.0); assertEquals(5.0, Fix126.camStart(null, old, null).zoom, 0.0) }
    @Test fun backFromSettings() { assertTrue(Fix126.backFromSettings(Screen.SETTINGS, Screen.MAP)); assertFalse(Fix126.backFromSettings(Screen.MAP, Screen.MAP)) }
    @Test fun voiceAttrsPerUtterance() { val s = java.io.File("src/main/java/com/skiiwa/bugout/NavVoice.kt").readText()
        assertTrue(s.contains("tts?.setAudioAttributes(attrs); tts?.speak(") && s.contains("USAGE_ASSISTANCE_NAVIGATION_GUIDANCE") && s.contains("AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK")) }
}
