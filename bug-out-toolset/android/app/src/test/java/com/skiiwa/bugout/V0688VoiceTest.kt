package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.88 voice: prompts only from the active route, same text as on screen, cancelled on reroute. Synthetic roads only. */
class V0688VoiceTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    private fun route(vararg t: String) = RoadRoute(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.05)), 5.0, 10.0, t.map { Step(it, 1.0, 2.0) }, "Valhalla", emptyList())
    private val f = VoiceMode.FULL
    private fun p(i: Int, km: Double, offM: Double = 5.0) = Nav.Progress(i, km, 3.0, offM)

    @Test fun speaksOnlyActiveRouteSteps() {
        val r = route("Start on Alpha Rd", "Turn left onto Beta St", "Turn right onto Gamma Ave")
        var o = VoicePlan.next(VoicePlan.State(), r, p(0, 0.5), false, f)
        assertEquals("In ${Us.dist(0.5)}, ${VoicePlan.text(r, 1)}", o.say)
        o = VoicePlan.next(o.state, r, p(0, 0.1), false, f); assertEquals(VoicePlan.text(r, 1), o.say)
        o = VoicePlan.next(o.state, r, p(0, 0.05), false, f); assertNull(o.say)   // said once
    }
    @Test fun spokenEqualsStepListText() {
        val r = route("Start on Alpha Rd", "Turn left onto Beta St toward Delta Rd")
        r.steps.forEachIndexed { i, s -> assertTrue(NavText.step(r, i, s).startsWith("${i + 1}. ${VoicePlan.text(r, i)}")) }
        val o = VoicePlan.next(VoicePlan.State(), r, p(0, 0.1), false, f)
        assertEquals(VoicePlan.text(r, 1), o.say); assertTrue(NavText.next(r, p(0, 0.1)).endsWith(o.say!!))
    }
    @Test fun rerouteCancelsAndRestartsFromNewRoute() {
        val old = route("Start on Alpha Rd", "Turn right onto Closed Bridge Rd"); val new = route("Start on Alpha Rd", "Turn left onto Echo Ln")
        var o = VoicePlan.next(VoicePlan.State(), old, p(0, 0.5), false, f); assertTrue(o.say!!.contains("Closed Bridge"))
        o = VoicePlan.next(o.state, new, p(0, 0.1), false, f)
        assertTrue(o.cancel); assertEquals(VoicePlan.text(new, 1), o.say); assertFalse(o.say!!.contains("Closed Bridge"))
    }
    @Test fun silentWhileOffRouteOnStaleRoute() {
        val old = route("Start on Alpha Rd", "Turn right onto Closed Bridge Rd")
        var o = VoicePlan.next(VoicePlan.State(), old, p(0, 2.0), false, f); assertNull(o.say)
        o = VoicePlan.next(o.state, old, p(0, 0.1, offM = 400.0), true, f); assertNull(o.say); assertTrue(o.cancel)
        o = VoicePlan.next(o.state, old, p(0, 0.1, offM = 400.0), true, f); assertNull(o.say); assertFalse(o.cancel)
    }
    @Test fun alternatesNeverFeedVoice() {
        val main = route("Start on Alpha Rd", "Turn left onto Beta St"); val alt = route("Start on Alpha Rd", "Turn right onto Foxtrot Rd")
        var st = VoicePlan.State()
        repeat(3) { val o = VoicePlan.next(st, main, p(0, 0.1), false, f); st = o.state; o.say?.let { assertFalse(it.contains("Foxtrot")) } }
        val o = VoicePlan.next(st, alt, p(0, 0.1), false, f); assertTrue(o.cancel); assertTrue(o.say!!.contains("Foxtrot"))   // only once picked
        val m = src("MainActivity.kt"); assertTrue(m.contains("NavVoiceEffect(navActive, navRoute, navProg, navOff)"))
        assertFalse(Regex("NavVoiceEffect\\([^)]*alt", RegexOption.IGNORE_CASE).containsMatchIn(m))
    }
    @Test fun crossStreetJumpNeedsConfirmation() {
        val r = route("Start on Alpha Rd", "Turn left onto Beta St", "Turn right onto Gamma Ave", "Turn left onto Hotel Rd", "Arrive")
        var o = VoicePlan.next(VoicePlan.State(), r, p(0, 0.6), false, f); assertNotNull(o.say)
        o = VoicePlan.next(o.state, r, p(3, 0.05), false, f); assertNull(o.say)          // one-fix snap to a cross street / overpass
        o = VoicePlan.next(o.state, r, p(0, 0.4), false, f); assertNull(o.say)          // back on the real step: no repeat of far
        o = VoicePlan.next(o.state, r, p(0, 0.1), false, f); assertEquals(VoicePlan.text(r, 1), o.say)
        o = VoicePlan.next(o.state, r, p(1, 0.1), false, f); assertEquals(VoicePlan.text(r, 2), o.say)   // normal next step: immediate
        repeat(2) { o = VoicePlan.next(o.state, r, p(3, 0.1), false, f); assertNull(o.say) }
        o = VoicePlan.next(o.state, r, p(3, 0.1), false, f); assertEquals(VoicePlan.text(r, 4), o.say)   // held 3 fixes: real
    }
    @Test fun offModeAndSourceWiring() {
        assertNull(VoicePlan.next(VoicePlan.State(), route("a", "b"), p(0, 0.1), false, VoiceMode.OFF).say)
        val v = src("NavVoice.kt"); assertTrue(v.contains("fun cancel() { pending = null")); assertTrue(v.contains("VoicePlan.next(vs, r, p, off"))
    }
}
