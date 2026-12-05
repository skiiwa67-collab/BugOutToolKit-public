package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.96 F47/F48 (Saxon e6): the road pill and PiP road come from Step.street (engine field), never regex on the instruction. */
class V0696StreetTest {
    private val shape = "_p~iF~ps|U_ulLnnqC"   // two points, polyline6 is fine for parsing
    private fun trip(man: String) = """{"trip":{"status":0,"units":"kilometers","summary":{"length":1.0,"time":60},"legs":[{"shape":"$shape","maneuvers":[$man]}]}}"""
    @Test fun valhallaStreetNamesThenBegin() {
        val r = ValhallaJson.parseRoute(trip("""{"instruction":"Turn left onto Main Street.","length":0.5,"time":30,"street_names":["Main Street","US 287"],"begin_street_names":["Elm St"]},
            {"instruction":"Bear right.","length":0.5,"time":30,"begin_street_names":["Elm Street"]},{"instruction":"You have arrived.","length":0,"time":0}"""), emptyList())!!
        assertEquals("Main Street", r.steps[0].street); assertEquals("Elm Street", r.steps[1].street); assertNull(r.steps[2].street)
        assertEquals("Turn left onto Main Street.", r.steps[0].text) }
    @Test fun emptyStreetIsNull() {
        val r = ValhallaJson.parseRoute(trip("""{"instruction":"Go","length":1,"time":60,"street_names":[""]}"""), emptyList())!!; assertNull(r.steps[0].street) }
    @Test fun tomTomStreet() {
        val body = """{"routes":[{"summary":{"lengthInMeters":1000,"travelTimeInSeconds":60},"legs":[{"points":[{"latitude":32.7,"longitude":-97.3},{"latitude":32.71,"longitude":-97.3}]}],
            "guidance":{"instructions":[{"routeOffsetInMeters":0,"travelTimeInSeconds":0,"message":"Turn right onto Belknap Street","street":"Belknap Street"},{"routeOffsetInMeters":1000,"travelTimeInSeconds":60,"message":"Arrive"}]}}]}"""
        val s = TomTomHazmat.parse(body).route!!.steps; assertEquals("Belknap Street", s[0].street); assertNull(s[1].street) }
    @Test fun straightLineHasNoStreet() { val r = StraightLineFallback.route(RouteReq(listOf(LatLon(32.7, -97.3), LatLon(32.8, -97.3)), TravelMode.ENGINE, emptyList()))
        assertTrue(r.steps.all { it.street == null }) }
    @Test fun pillUsesStreetAsIsAndHidesWhenEmpty() { val nc = File("src/main/java/com/skiiwa/bugout/NavChrome.kt").readText()
        assertTrue(nc.contains("name?.takeIf { it.isNotEmpty() } ?: return")); assertTrue(nc.contains("Text(name, color = TC.chipFg"))
        val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText(); assertFalse(m.contains("NavChrome.road(")); assertFalse(m.lines().any { "RoadPill(" in it && "ShotOverride" in it.substringAfter("RoadPill(").substringBefore("Modifier") }) }
    @Test fun pipRoadAndThenTurnFromStreet() { val p = File("src/main/java/com/skiiwa/bugout/Pip.kt").readText()
        assertTrue(p.contains("r?.steps?.getOrNull(i + 1)?.street, r?.steps?.getOrNull(i)?.street)"))
        val v = PipModel.of(0L, false, false, 0.3, "Turn left onto Main Street", "4:12 PM")
        assertEquals("Main St", PipRoad.short(PipModel.input(v, emptyList(), "4:12 PM", "9 min", null, false, street = "Main Street").road!!))
        assertNull(PipModel.input(v, emptyList(), null, null, null, false).road)   // no street -> no road text, never parsed
        assertNull(PipModel.input(v, emptyList(), null, null, null, false, "↱", "").thenArrow) }
    @Test fun debugStepTextUnchanged() { org.junit.Assume.assumeTrue(BuildConfig.DEBUG); ShotOverride.on = true
        try { assertEquals("Turn right onto Elm St", ShotOverride.stepText(0.0, "Turn right onto Elm St", 0.1)) } finally { ShotOverride.on = false } }   // masking guard: V0664bTest
}
