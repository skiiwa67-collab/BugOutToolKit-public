package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.76 scope: each item proven by logic or by source. */
class V0676Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val d = LatLon(32.7, -96.8)

    @Test fun endClearsRoute() { val m = src("MainActivity.kt"); assertTrue(m.contains("fun endNav()")); assertTrue(m.contains("navKeep = false"))
        assertTrue(m.contains("routes = if (Fakes.on())")) }   // 0.6.88: sample routes now debug + Demo (Fakes.on)
    @Test fun voiceOffByDefaultAndModes() { val v = src("NavVoice.kt") + src("VoicePlan.kt")   // 0.6.88: due() lives in VoicePlan. NavVoice touches Android in init, so prove by source
        assertTrue(v.contains("?: VoiceMode.OFF")); assertTrue(v.contains("m == VoiceMode.OFF -> 0")); assertTrue(v.contains("m == VoiceMode.FULL && toNextKm in NEAR_KM..FAR_KM"))
        assertTrue(v.contains("AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK")); assertTrue(v.contains("USAGE_ASSISTANCE_NAVIGATION_GUIDANCE")) }
    @Test fun estesFindsTerminals() { val q = Places.queries("Estes", d); assertTrue(q.any { it.contains("bounded=1") }); assertTrue(q.any { it.contains("Express") }) }
    @Test fun sampleFamilyRemovedUnlessActivated() {
        val s = listOf(StoredMember("Mia (child)", MemberType.DAUGHTER, null, null, "", 0L, seeded = true), StoredMember("Ann", MemberType.MOM, null, null, "", 0L))
        assertEquals(listOf("Ann"), FamilyStore.migrate(s, false).map { it.name }); assertEquals(2, FamilyStore.migrate(s, true).size)
        assertEquals(12, MemberType.entries.size) }
    @Test fun staleLabel() { val now = 10_000_000L; assertNull(FamilyStart.staleLabel(now - 5 * 60000, now))
        assertEquals("from last known spot, 12 min old", FamilyStart.staleLabel(now - 12 * 60000, now)) }
    @Test fun messageHasPreviewAndLocationChoice() { val b = FamilyMsg.body("Come to me", "", d, "Shelter", 12, 0L)
        assertTrue(b.contains("openstreetmap")); assertFalse(FamilyMsg.body("Safe", "", d, null, null, 0L, withLoc = false).contains("openstreetmap"))
        assertTrue(src("MainActivity.kt").contains("msgDraft = msg; msgTo = mem.name")) }
    @Test fun hudDistance() { assertEquals("33 ft", HudDistance.len(0.01)); assertEquals("0.1 mi", HudDistance.len(0.17)); assertEquals("3.1 mi", HudDistance.len(5.0))
        assertNull(HudDistance.text(null, null, null)); assertTrue(HudDistance.text(null, null, 5.0)!!.endsWith("(straight line)"))
        assertTrue(HudDistance.text(0.05, 3.0, null)!!.contains("ft")) }
    @Test fun adaptiveFloors() { assertEquals(16, Declutter.TAB_SP); assertEquals(16, Dial.MPH_SP); assertEquals(16, Dial.AVG_SP)
        val m = src("MainActivity.kt"); assertTrue(m.contains(".navigationBarsPadding().heightIn(min = Declutter.TAB_MIN_DP.dp)")); assertTrue(m.contains("screenHeightDp * 0.6f"))
        assertFalse(src("MapView.kt").contains("Routes ▸")) }   // vc113 item 1: legend moved to Layers › Routes
    @Test fun meshNoScanMidRoute() { assertTrue(File("../mesh/src/main/java/com/skiiwa/bugout/mesh/WifiDirectRadio.kt").readText().contains("if (!pauseDiscovery) discover()")) }
}

class V0676TabFitTest {
    @Test fun tabFitByWidthAndFontScale() {
        assertEquals(Declutter.TabFit.FULL, Declutter.tabFit(600, 1f))        // wide / tablet
        assertEquals(Declutter.TabFit.FIVE, Declutter.tabFit(411, 1f))        // typical phone: Settings moves to More
        assertEquals(Declutter.TabFit.FIVE, Declutter.tabFit(320, 1.3f))     // 0.6.82: labels kept at every font scale
        assertEquals(56, Declutter.TAB_MIN_DP) }
}
