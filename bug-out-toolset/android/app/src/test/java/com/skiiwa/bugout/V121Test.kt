package com.skiiwa.bugout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** vc121 under Saxon saxon-gate-vc120.md (26b1982c): #1 tools scrim, #2 F-1 preview holds follow, #3 AT A.7, #4 Takeout zips (synthetic fixtures only). */
class V121Test {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private val from = LatLon(10.0, 20.0); private val to = LatLon(10.0, 20.1)
    private fun line(lat: Double, n: Int = 101) = (0 until n).map { LatLon(lat, 20.0 + it * 0.1 / (n - 1)) }
    private fun detour(off: Double, n: Int = 101) = (0 until n).map { i -> LatLon(if (i in n / 3..2 * n / 3) 10.0 + off else 10.0, 20.0 + i * 0.1 / (n - 1)) }
    private fun rr(path: List<LatLon>, min: Double, km: Double = 11.0, steps: Int = 5) = RoadRoute(path, km, min, (1..steps).map { Step("s$it", 1.0, 1.0) }, "valhalla", emptyList(), tolls = false)
    private val cur = rr(line(10.0), 10.0)
    private class Fake(val answer: (RouteReq) -> RoadRoute?) : RoadEngine {
        override val name = "fake"; val reqs: MutableList<RouteReq> = Collections.synchronizedList(ArrayList())
        override fun route(r: RouteReq): RoadRoute? { reqs += r; return answer(r) }
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null }
    private fun trip(e: RoadEngine, mode: TravelMode = TravelMode.ENGINE, hz: Hazmat.Trip? = null, ex: List<Hazard> = emptyList(), key: String = "d1") =
        Alt120.Trip(key, from, to, mode, ex, hz, e, cur.path, cur.km, cur.min, cur.steps.size, false, true, false)
    private fun session() = Alt120.Session(CoroutineScope(SupervisorJob() + Dispatchers.Default)) { }
    private fun await(s: Alt120.Session, ms: Long = 5000) { val t0 = System.currentTimeMillis()
        while (s.phase == Alt120.Phase.GENERATING && System.currentTimeMillis() - t0 < ms) Thread.sleep(5)
        while (s.inFlight.get() > 0 && System.currentTimeMillis() - t0 < ms) Thread.sleep(5) }
    private var saved = false; private var savedSet = false
    @Before fun setUp() { Alt120.enabled = Alt120.DEFAULT; saved = ValhallaJson.truckConfirmed; savedSet = ValhallaJson.truckSet; ValhallaJson.truckSet = true }
    @After fun tearDown() { Alt120.enabled = Alt120.DEFAULT; ValhallaJson.truckConfirmed = saved; ValhallaJson.truckSet = savedSet }

    // ---------- #1 tools scrim ----------
    @Test fun scrimOutsideTapOnlyCloses() {
        assertEquals(ToolsScrim121.Effect.CLOSE_ONLY, ToolsScrim121.route(true, ToolsScrim121.Hit.OUTSIDE)); assertEquals(ToolsScrim121.Effect.MAP, ToolsScrim121.route(false, ToolsScrim121.Hit.OUTSIDE))
        assertEquals(ToolsScrim121.Effect.PANEL_ITEM, ToolsScrim121.route(true, ToolsScrim121.Hit.PANEL)); assertEquals(ToolsScrim121.Effect.STACK_CONTROL, ToolsScrim121.route(true, ToolsScrim121.Hit.STACK))
        ToolsScrim121.Hit.values().forEach { assertNotEquals(it.name, ToolsScrim121.Effect.MAP, ToolsScrim121.route(true, it)) }   // nothing passes to the map while open
        assertTrue(ToolsScrim121.Z_STACK > ToolsScrim121.Z); assertTrue(ToolsScrim121.Z > 5f); assertEquals(0f, ToolsScrim121.z(false)); assertEquals(ToolsScrim121.Z_STACK, ToolsScrim121.z(true)) }
    @Test fun scrimWiredUnderTheStack() { val m = f("MainActivity.kt"); val i = m.indexOf("if (noBar95) BlockIn { RightStack95(ui95.tools, { ui95.tools = it },"); assertTrue(i > 0)
        val j = m.indexOf("ToolsScrim121(ui95.tools) { ui95.tools = false } }", i); assertTrue(j > i && j - i < 4000 && !m.substring(i + 30, j).contains("BlockIn {"))   // same BlockIn as the stack
        assertTrue(f("Declutter95.kt").contains("Row(modifier.zIndex(ToolsScrim121.z(open)).testTag(\"map:rightStack\")"))
        val s = f("Scrim121.kt"); listOf("matchParentSize()", "zIndex(ToolsScrim121.Z)", "awaitFirstDown(requireUnconsumed = false).consume()", "it.consume()", "onClick { close(); true }", "if (!open) return").forEach { assertTrue(it, s.contains(it)) } }
    @Test fun h1AltTapWithPanelOpenOnlyCloses() { var closed = 0; var searched = 0; val keep = Alt120.session.onSearch; Alt120.session.onSearch = { searched++ }
        try { Alt120.tapWithPanel(true) { closed++ }; assertEquals(1, closed); assertEquals(0, searched); assertEquals(Alt120.Phase.IDLE, Alt120.session.phase) } finally { Alt120.session.onSearch = keep } }

    // ---------- #2 F-1 ----------
    @Test fun f1HoldsOnlyWithASelectedPreview() { assertTrue(Alt120.holds("a", Alt120.Phase.RESULTS)); assertFalse(Alt120.holds(null, Alt120.Phase.RESULTS))
        assertFalse(Alt120.holds("a", Alt120.Phase.IDLE)); assertFalse(Alt120.holds("a", Alt120.Phase.GENERATING)) }
    private fun picked(): Alt120.Session { val e = Fake { rr(detour(0.02), 12.0) }; Alt120.enabled = listOf(Alt120.Kind.FASTEST)
        val s = session(); s.trip = trip(e); s.hasRoute = true; s.tap(1000L); await(s); s.pick(s.cards.single().id); return s }
    @Test fun f1In3dNavThePreviewFrameHoldsAcross5Fixes() { val s = picked(); assertTrue(s.holdsFollow); val id = s.preview; val tick = s.fitTick
        for (i in 1..5) { s.tick(1000L + i * 1000L, LatLon(10.0, 20.0 + i * 0.0002), "d1")   // five GPS fixes along the route
            assertTrue("fix $i", s.holdsFollow); assertEquals(id, s.preview); assertEquals(tick, s.fitTick) }   // no refit, no follow
        s.close(); assertFalse(s.holdsFollow) }   // Close / Back (BackHandler → close) resume
    @Test fun f1UseResumes() { val s = picked(); var got: RoadRoute? = null; s.onUse = { got = it }; assertTrue(s.use(s.preview!!)); assertNotNull(got); assertFalse(s.holdsFollow) }
    @Test fun f1WiredInMapViewOnly() { val mv = f("MapView.kt")
        assertTrue(mv.contains("LaunchedEffect(map, cam3d, Alt120.session.holdsFollow, Start122.overview)")); assertTrue(mv.contains("if (c != null && Alt120.session.holdsFollow) return@LaunchedEffect"))
        assertTrue(f("AltRoutes120.kt").contains("BackHandler { if (s.confirm != null) s.cancelConfirm() else s.close() }"))
        val users = File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.readText().contains("holdsFollow") }.map { it.name }.toSet()
        assertEquals(setOf("AltRoutes120.kt", "MapView.kt", "Vc135.kt"), users) }   // vc135: Tilt135 only reads the hold }

    // ---------- #3 AT A.7 ----------
    private val atStart = Hazard("A", from, 1.0); private val atEnd = Hazard("B", to, 1.0); private val mid = Hazard("C", LatLon(10.05, 20.05), 0.5)
    private val ex = listOf(atStart, atEnd, mid)
    @Test fun a7EveryAlternateCarriesTheFullExcludes() { val e = Fake { null }
        listOf(trip(e, ex = ex), trip(e, TravelMode.SEMI, ex = ex), trip(e, TravelMode.SEMI, Hazmat.Trip("p", true, setOf(3)), ex = ex)).forEach { t ->
            Alt120.Kind.values().forEach { k -> (Alt120.pre(k, t) as? Alt120.Pre.Run)?.let { assertEquals("${t.mode} $k", ex, it.req.excludes) } } }
        val main = Exclude.inReq(RouteReq(listOf(from, to), TravelMode.ENGINE, ex), from, to)
        assertEquals(listOf(mid), main.excludes)   // the main request may drop start/end areas; alternates never do
        val a = f("AltRoutes120.kt"); assertFalse(a.contains("Exclude.")); assertFalse(a.contains("routable("))
        val m = f("MainActivity.kt"); assertTrue(m.contains("RouteReq(listOf(a, b), navMode, usedEx + bridgeEx)")); assertTrue(m.contains("navMode, usedEx + bridgeEx, if (navMode == TravelMode.SEMI) hzNow else null, engine"))
        listOf(listOf(atStart), listOf(atEnd), listOf(atStart, atEnd)).forEach { x -> val t = trip(e, ex = x)
            Alt120.Kind.values().forEach { k -> (Alt120.pre(k, t) as? Alt120.Pre.Run)?.let { assertEquals(x, it.req.excludes) } } } }
    @Test fun a7FixInsideAnAvoidedAreaFailsWithRetry() { val e = Fake { r -> if (r.excludes.any { Exclude.covers(it, r.stops.first()) }) null else rr(detour(0.02), 12.0) }
        val s = session(); s.trip = trip(e, ex = ex); s.hasRoute = true; s.tap(1000L); await(s)
        assertTrue(e.reqs.isNotEmpty()); e.reqs.forEach { assertEquals(ex, it.excludes) }
        assertTrue(s.cards.isNotEmpty()); s.cards.forEach { assertEquals(Alt120.St.FAILED, it.st); assertEquals("Couldn't get this route · Retry", it.text) } }

    // ---------- #4 Takeout (synthetic) ----------
    private fun zip(vararg e: Pair<String, String>) = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z -> e.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d.toByteArray()); z.closeEntry() } } }.toByteArray()
    private fun feat(lng: Double, lat: Double, props: String) = """{"type":"Feature","geometry":{"type":"Point","coordinates":[$lng,$lat]},"properties":$props}"""
    private fun fc(vararg fs: String) = """{"type":"FeatureCollection","features":[${fs.joinToString(",")}]}"""
    private fun loc(n: String) = """{"location":{"name":"$n","address":"1 Test Rd"}}"""
    private val savedJ = fc(feat(20.0, 10.0, loc("Depot A")), feat(20.01, 10.0, loc("Depot B")), feat(0.0, 0.0, loc("Lost")))
    private val reviewsJ = fc(feat(20.03, 10.0, loc("DEPOT A")), feat(20.0102, 10.0001, loc("Diner by B")), feat(20.05, 10.0, loc("Fuel C")), feat(0.0, 0.0, loc("No pin")))
    private val labeledJ = fc(feat(20.2, 10.2, """{"name":"Home","address":"x"}"""), feat(20.3, 10.3, """{"name":"Work","address":"y"}"""), feat(20.05, 10.0, """{"name":"Gym","address":"z"}"""))
    private val followed = "Place,Address,URL\n"; private val feedback = "Place,Feedback,URL\n"
    private val list = "Title,Note,URL\nYard D,,\"https://www.google.com/maps/place/x/@10.4,20.4,15z\"\n"
    private val zipA get() = zip("Takeout/Maps (your places)/Saved Places.json" to savedJ, "Takeout/Maps (your places)/Reviews.json" to reviewsJ,
        "Takeout/Maps/My labeled places/Labeled places.json" to labeledJ, "Takeout/Maps/Your local followed places.csv" to followed,
        "Takeout/Maps/Your personalization feedback.csv" to feedback, "Takeout/Saved/Yards.csv" to list, "Takeout/Maps/Other/Reviews.json" to "not read", "Takeout/Maps/photo.jpg" to "x")
    private fun imp(z: ByteArray, have: List<Place>) = TakeoutImport.import(ImportUi.files("t.zip", z), have, inZip = ImportUi.isZip(z))
    @Test fun t4aNonListCsvInZipIsCountedNotFatal() { val r = imp(zipA, emptyList()); assertNull(r.error); assertEquals(2, r.notList)
        assertTrue(TakeoutImport.import(mapOf("list.csv" to followed), emptyList()).error!!.contains("Not a Takeout saved-list CSV"))   // a single picked CSV still errors
        assertTrue(TakeoutImport.isSavedList(list)); assertFalse(TakeoutImport.isSavedList(followed)); assertFalse(TakeoutImport.isSavedList(feedback)) }
    @Test fun t4bReadsReviewsAndLabeledSkipsNullIsland() { val keys = TakeoutImport.unzip(zipA).keys
        assertTrue(keys.any { it.endsWith(TakeoutImport.REVIEWS) }); assertTrue(keys.any { it.endsWith(TakeoutImport.LABELED) }); assertFalse(keys.any { it.endsWith("Other/Reviews.json") || it.endsWith(".jpg") })
        val r = imp(zipA, emptyList()); assertEquals(2, r.noLocation); assertEquals(0, r.noName)
        assertEquals(listOf("Home", "Work"), TakeoutImport.needsConfirm(r).map { it.name })   // labels go to the confirm, never auto-set
        assertTrue(ImportUi.merged(emptyList(), r).none { it.name.equals("Home", true) || it.name.equals(Places.WORK, true) })
        assertEquals(20L * 1024 * 1024, TakeoutImport.MAX_BYTES); assertEquals(2000, TakeoutImport.MAX_ZIP_ENTRIES); assertEquals(100L, TakeoutImport.MAX_RATIO) }
    @Test fun t4cNoDuplicatesOfDuplicates() { val r = imp(zipA, emptyList())
        // Saved: A, B (+1 no loc). Reviews: "DEPOT A" (name dupe), "Diner by B" (~20 m from B), Fuel C (+1 no loc). Labeled: Home, Work, Gym (~0 m from Fuel C). List: Yard D.
        assertEquals(listOf("Depot A", "Depot B", "Fuel C", "Yard D"), TakeoutImport.toSave(r).map { it.name }.sorted()); assertEquals(3, r.dupes)
        val have = ImportUi.merged(emptyList(), r); val again = imp(zipA, have); assertEquals(0, TakeoutImport.toSave(again).size)   // re-import adds 0
        val zipB = zip("Takeout/Maps (your places)/Saved Places.json" to fc(feat(20.0001, 10.0001, loc("depot a (2nd acct)")), feat(20.6, 10.6, loc("New E"))))
        val b = imp(zipB, have); assertEquals(listOf("New E"), TakeoutImport.toSave(b).map { it.name }); assertEquals(1, b.dupes) }   // cross-account
    @Test fun t4dColouredResult() { val ok = TakeoutImport.import(mapOf("Saved Places.json" to fc(feat(20.0, 10.0, loc("A")))), emptyList())
        assertEquals(ImportUi.Tone.ADDED, ImportUi.tone(ok)); assertEquals("1 place added", ImportUi.status(ok, true))
        val some = imp(zipA, emptyList()); assertEquals(ImportUi.Tone.SOME_SKIPPED, ImportUi.tone(some))
        assertEquals("4 places added · skipped 7: 2 no location, 3 duplicate, 2 not a saved list · 2 labeled Home/Work", ImportUi.status(some, true))
        val bad = TakeoutImport.import(mapOf("list.csv" to followed), emptyList()); assertEquals(ImportUi.Tone.FAILED, ImportUi.tone(bad)); assertEquals("Import failed: Not a Takeout saved-list CSV", ImportUi.status(bad, true))
        val dir = File("src/main/assets/themes"); val bgs = listOf(ImportUi.SHEET_BG, 0xFFFFFFFFL, 0xFF000000L) + Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok.map { it.argb("panel") }
        ImportUi.Tone.values().forEach { t -> bgs.forEach { bg -> assertTrue("$t on ${java.lang.Long.toHexString(bg)}", SheetClose119.cr(ImportUi.argb(t, bg), bg) >= 4.5) } }
        val ui = f("TakeoutImportUi.kt"); assertTrue(ui.contains("inZip = ImportUi.isZip(bytes)")); assertTrue(ui.contains("color = Color(ImportUi.argb(ImportUi.tone(r)))")); assertTrue(ui.contains("color = Color(ImportUi.argb(ImportUi.tone(d)))")) }
}
