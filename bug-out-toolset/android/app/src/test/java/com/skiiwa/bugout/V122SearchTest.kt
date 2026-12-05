package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** vc122 search 1a-1e: local fuzzy first, user-biased Nominatim, ZIP preference, TomTom fuzzy merge. Fake engines, synthetic points only. */
class V122SearchTest {
    private fun src(f: String) = java.io.File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val me = LatLon(10.0, 20.0)
    private fun at(dLat: Double, dLng: Double) = LatLon(10.0 + dLat, 20.0 + dLng)
    private fun osm(name: String, city: String, zip: String?, p: LatLon) = Search122.Found(Place(name, p), city, zip, Search122.Src.OSM)
    private fun tt(name: String, city: String, zip: String?, p: LatLon) = Search122.Found(Place(name, p), city, zip, Search122.Src.TOMTOM)
    private fun loc(name: String, p: LatLon, line: String = "Saved") = Search122.Found(Place(name, p), line, src = Search122.Src.LOCAL)
    // the synthetic "map": near = within ~0.3 deg of the user, far = outside the bounded box
    private val fwEstes = osm("Estes Express Lines", "Fort Worth, TX", "76106", at(0.05, 0.05))
    private val dalEstes = osm("Estes", "Dallas, TX", "75212", at(0.0, 0.35))
    private val cemetery = osm("Estes Cemetery", "Grand Prairie, TX", "75052", at(0.02, 0.25))
    private val eastport = osm("Estes Head Terminal", "Eastport, ME", "04631", at(20.0, 30.0))
    private val fw5201 = osm("5201 Lone Star Boulevard", "Fort Worth, TX", "76106", at(0.07, 0.01))
    private val crandall = osm("Lonestar Blvd", "Crandall, TX", "75114", at(0.0, 0.7))
    private val concentra = osm("Concentra Urgent Care", "Fort Worth, TX", "76104", at(0.02, 0.0))
    private val asked = mutableListOf<Triple<String, Boolean, String>>()
    /** Fake Nominatim: free text matching, bounded = only points within 0.5 deg of the bias (like the real viewbox). */
    private fun fakeOsm(world: List<Search122.Found>) = { q: String, near: LatLon?, bounded: Boolean -> asked += Triple(q, bounded, "osm")
        val ws = Search122.norm(q).filter { it !in Search122.GENERIC && !it.matches(Regex("\\d{5}")) }
        Search122.Pass(world.filter { f -> val ns = Search122.norm(f.place.name); ws.all { w -> ns.contains(w) || ns.contains(Search122.ABBR[w]) } }
            .filter { !bounded || near == null || (Math.abs(it.place.at.lat - near.lat) <= 0.5 && Math.abs(it.place.at.lng - near.lng) <= 0.5) }) }
    private val world = listOf(fwEstes, dalEstes, cemetery, eastport, fw5201, crandall, concentra)
    private fun eng(tomtom: ((String, LatLon?) -> Search122.Pass)? = null, w: List<Search122.Found> = world) = Search122.Engines(fakeOsm(w), tomtom)
    private fun run(q: String, local: List<Search122.Found> = emptyList(), e: Search122.Engines = eng(), from: LatLon? = me) = Search122.search(q, from, local, emptyList(), e)

    @Test fun estesTerminalRanksTheLocalAreaFirstNeverEastport() {
        val r = run("estes terminal"); assertEquals("Estes Express Lines", r.hits.first().place.name); assertEquals("Fort Worth, TX", r.hits.first().line)
        assertTrue(r.hits.none { it.line.contains("Eastport") }); assertTrue(asked.none { it.third == "osm" && !it.second })   // never went unbounded
        // even when the wide pass is all that answers, the nearest matching hit wins: TomTom near, Nominatim far
        val r2 = run("estes terminal", e = eng({ _, _ -> Search122.Pass(listOf(tt("Estes Express Lines", "Fort Worth, TX", "76106", at(0.04, 0.06)))) }, listOf(eastport)))
        assertEquals("Fort Worth, TX", r2.hits.first().line); assertTrue(Search122.Src.TOMTOM in r2.used) }
    @Test fun estesNorthFortWorthUsesTheBrandAndTheCity() { val r = run("estes north fort worth")
        assertEquals("Fort Worth, TX", r.hits.first().line); assertTrue(r.hits.none { it.line.contains("Eastport") }) }
    @Test fun theBrandBeatsANearerWordMatch() { val john = tt("John Estes Electric", "Fort Worth, TX", "76107", at(0.01, 0.0)); val ex = tt("Estes Express Lines", "Fort Worth, TX", "76106", at(0.05, 0.05))
        assertEquals(ex, Search122.rank("estes north fort worth", listOf(john, ex), me).first()); assertEquals(dalEstes, Search122.rank("estes terminal", listOf(cemetery, dalEstes), me).first()) }
    @Test fun lonestarFindsLoneStarAndTheZipWins() {
        assertEquals("5201 lone star blvd", Search122.variants("5201 lonestar blvd", emptyList())[1])
        val r = run("5201 lonestar blvd"); assertEquals("5201 Lone Star Boulevard", r.hits.first().place.name)
        val z = run("5201 lonestar blvd 76106"); assertEquals("5201 Lone Star Boulevard", z.hits.first().place.name)
        // ZIP beats distance: from a point beside the other town, the 76106 hit still ranks first
        val nearCrandall = at(0.0, 0.68); val c = Search122.search("5201 lonestar blvd 76106", nearCrandall, emptyList(), emptyList(), eng())
        assertEquals("76106", world.first { it.place.name == c.hits.first().place.name }.zip)
        assertEquals("76106", Search122.zipOf("5201 lonestar blvd 76106")); assertNull(Search122.zipOf("12345 main st")); assertNull(Search122.zipOf("5201 lonestar blvd"))
        // the 76106 result also outranks the other town when both come back from one pass
        val both = Search122.rank("5201 lonestar blvd 76106", listOf(crandall, fw5201), nearCrandall); assertEquals(fw5201, both.first())
        val noZip = Search122.rank("5201 lonestar blvd", listOf(crandall, fw5201), nearCrandall); assertEquals(fw5201, noZip.first()) }
    @Test fun concetraFindsConcentra() { assertEquals("concentra", Search122.fix("concetra", Search122.vocab(emptyList())))
        assertEquals("Concentra Urgent Care", run("concetra").hits.first().place.name)
        val viaTomTom = run("concetra", e = eng({ q, _ -> Search122.Pass(if (q == "concetra") listOf(tt("Concentra · Fort Worth Forest Park", "Fort Worth, TX", "76104", at(0.01, 0.01))) else emptyList()) }, emptyList()))
        assertEquals("Concentra · Fort Worth Forest Park", viaTomTom.hits.first().place.name) }
    @Test fun localPinsComeFirst() { val work = loc("Work 193 ARL Estes", at(0.2, 0.2)); val pin = loc("Concentra Urgent Care", at(0.3, 0.0))
        val r = run("estes", listOf(work)); assertEquals("Work 193 ARL Estes", r.hits.first().place.name); assertTrue(r.hits.size > 1)   // online hits follow, the nearer one is still second
        assertTrue(Search122.Src.LOCAL in r.used)
        assertEquals("Work 193 ARL Estes", run("estes terminal", listOf(work)).hits.first().place.name)
        assertEquals("Concentra Urgent Care", run("concetra", listOf(pin)).hits.first().place.name)
        assertEquals(pin.place.at, run("concetra", listOf(pin)).hits.first().place.at)   // the local pin, not the online clinic
        assertEquals("Home", run("hme", listOf(loc("Home", at(0.1, 0.0), "Home"))).hits.first().place.name.let { if (it == "Home") "Home" else it }) }
    @Test fun sortedByDistanceAndDeduped() { val a = tt("Estes Express Lines", "Fort Worth, TX", "76106", at(0.0502, 0.0501)); val r = run("estes express", e = eng({ _, _ -> Search122.Pass(listOf(a)) }))
        assertEquals(1, r.hits.count { it.place.name == "Estes Express Lines" && it.line == "Fort Worth, TX" })   // ~15 m apart: one hit
        val ms = r.hits.mapNotNull { it.meters }; assertEquals(ms.sorted(), ms) }
    @Test fun unboundedOnlyWhenTheBoxFindsNothing() { asked.clear(); run("estes head terminal", e = eng(w = listOf(eastport)))
        assertTrue(asked.any { !it.second }); assertTrue(asked.first().second) }
    @Test fun errorsAndNoMatch() { val down = Search122.Engines({ _, _, _ -> Search122.Pass(null, "Search timed out. Try again.") }, null)
        assertEquals("Search timed out. Try again.", run("x y", e = down).why); assertEquals("No match. Try a fuller address.", run("zzqx", e = eng()).why) }
    @Test fun attributionNamesTheSourcesUsed() { assertEquals("Search results © OpenStreetMap contributors", Search122.credit(setOf(Search122.Src.OSM)))
        assertEquals("Search results © OpenStreetMap contributors · Powered by TomTom © TomTom", Search122.credit(setOf(Search122.Src.OSM, Search122.Src.TOMTOM)))
        assertEquals("Search results Powered by TomTom © TomTom", Search122.credit(setOf(Search122.Src.TOMTOM)))
        assertFalse(Search122.Src.TOMTOM in run("estes").used)   // no key = no TomTom
        val m = src("MainActivity.kt"); assertTrue(m.contains("Text(Search122.credit(), color = Color.Gray, fontSize = 16.sp)"))
        assertTrue(m.contains("Text(\"Search uses OpenStreetMap online.\", color = Color.Gray, fontSize = 16.sp)"))   // the rest of the sheet copy unchanged
        assertTrue(m.contains("Search122.run(ctx, q, me, here, tier == TravelMode.SEMI)")); assertTrue(src("Wire86.kt").contains("Search122.run(ctx, qq, hooks.me, Places.mapCenter, false, pack = false)")) }
    @Test fun parsers() { val nom = """[{"lat":"10.07","lon":"20.01","display_name":"5201, Lone Star Boulevard, Fort Worth","address":{"house_number":"5201","road":"Lone Star Boulevard","city":"Fort Worth","ISO3166-2-lvl4":"US-TX","postcode":"76106"}}]"""
        val f = Search122.parseNom(nom).single(); assertEquals("5201 Lone Star Boulevard", f.place.name); assertEquals("Fort Worth, TX", f.line); assertEquals("76106", f.zip)
        val tj = """{"results":[{"type":"POI","position":{"lat":10.01,"lon":20.01},"poi":{"name":"Fort Worth Forest Park","brands":[{"name":"Concentra"}]},"address":{"municipality":"Fort Worth","countrySubdivision":"TX","postalCode":"76104"}},
            {"type":"Point Address","position":{"lat":10.07,"lon":20.01},"address":{"streetNumber":"5201","streetName":"Lone Star Boulevard","municipality":"Fort Worth","countrySubdivision":"TX","postalCode":"76106"}}]}"""
        val t = Search122.parseTomTom(tj); assertEquals(listOf("Concentra · Fort Worth Forest Park", "5201 Lone Star Boulevard"), t.map { it.place.name }); assertEquals("76106", t[1].zip)
        assertTrue(Search122.parseTomTom("not json").isEmpty()) }
    @Test fun tomtomKeyNeverLogged() { val s = src("Search122.kt"); assertTrue(s.contains("BLog.i(\"BugOutSearch\") { \"tomtom fail \${t.javaClass.simpleName}\" }"))
        assertEquals(1, Regex("BLog\\.").findAll(s).count()); assertTrue(Search122.tomtomUrl("a b", null, "K").endsWith("&key=K")); assertTrue(Search122.tomtomUrl("a b", me, "K").contains("/a%20b.json?typeahead=true"))
        assertTrue(src("Search122.kt").contains("TrafficKey.get(ctx) }.getOrDefault(\"\").ifEmpty { BuildConfig.TOMTOM_KEY }")) }
}
