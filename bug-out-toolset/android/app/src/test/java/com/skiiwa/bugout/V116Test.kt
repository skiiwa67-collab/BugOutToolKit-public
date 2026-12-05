package com.skiiwa.bugout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
/** vc116 (Saxon e5a48caa N1-N4, 841d6081; Da Vinci 7e446b84 T1/T2 + 19af652c K1-K3; Razr items a/b; typo search). Synthetic points only. */
class V116Test {
    private val o = LatLon(10.0, 20.0)
    private fun north(m: Double) = LatLon(o.lat + m / 111_195.0, o.lng)
    private fun src(f: String) = java.io.File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val n = LayersSheet.NIGHT_TAN
    /** K3: the real skins (LayersSheet.skin from each shipped theme's panel/ink), plus the Da Vinci table surfaces. */
    private val skins = mapOf(
        "Da Vinci" to LayersSheet.skin(false, MyPins.lum(0xFFF6EDD8).toFloat(), 0xFFF6EDD8, 0xFF3B2A1A, 0xFF5E4630),
        "Light" to LayersSheet.skin(false, MyPins.lum(0xFF1E212A).toFloat(), 0xFF1E212A, 0xFFFFFFFF, 0xFFC3C6CF, light = true),
        "Dark" to LayersSheet.skin(false, MyPins.lum(0xFF1E212A).toFloat(), 0xFF1E212A, 0xFFFFFFFF, 0xFFC3C6CF),
        "Field Map" to LayersSheet.skin(false, MyPins.lum(0xFFE8E2C4).toFloat(), 0xFFE8E2C4, 0xFF2E3320, 0xFF454B30),
        "Night Ops" to LayersSheet.skin(true, 0f, 0xFF0D0904, 0xFFB5762A, 0xFFA8702C),
        "Ada" to LayersSheet.skin(false, MyPins.lum(0xFF182327).toFloat(), 0xFF182327, 0xFFE8F1F2, 0xFFA9BDC0),
        "Helios" to LayersSheet.skin(false, MyPins.lum(0xFF1A1E27).toFloat(), 0xFF1A1E27, 0xFFF4EEDF, 0xFFC9C2B2),
        "Saxon" to LayersSheet.skin(false, MyPins.lum(0xFF141C28).toFloat(), 0xFF141C28, 0xFFF2F5F8, 0xFFB8C2CE),
        "DV #1A1F27" to LayersSheet.Skin(0xFF1A1F27, 0xFFE6E1E5, 0xFFC4C7C5, 0x66C4C7C5), "DV #2B2930" to LayersSheet.Skin(0xFF2B2930, 0xFFE6E1E5, 0xFFC4C7C5, 0x66C4C7C5))

    // T1 + AT5.2 (K3): every tinted card keeps ink >= 4.5 and border/bar >= 3 against the tint, on every real skin
    @Test fun t1At52TintedCardsAllSkins() { skins.forEach { (nm, k) -> MyPins.Sec.values().forEach { s -> val t = Search116.tint(s, k.surf, k.text)
        assertTrue("$nm $s ink", MyPins.contrast(k.text, t) >= 4.5); assertTrue("$nm $s edge", MyPins.contrast(MyPins.accent(s, k.surf), t) >= 3.0); assertTrue("$nm $s tinted", t != k.surf) } } }
    @Test fun t1MeasuredTintsMatchDaVinci() {
        assertEquals(listOf(0xFF243746, 0xFF362D3B, 0xFF163333), MyPins.Sec.values().map { Search116.tint(it, 0xFF1A1F27, 0xFFE6E1E5) })
        assertEquals(listOf(0xFF323F4E, 0xFF453643, 0xFF243C3B), MyPins.Sec.values().map { Search116.tint(it, 0xFF2B2930, 0xFFE6E1E5) })
        assertEquals(listOf(0xFFEBF4F9, 0xFFF6EFF3, 0xFFEBF4F2), MyPins.Sec.values().map { Search116.tint(it, 0xFFFFFFFF, 0xFF1A1A1A) })
        assertEquals(listOf(0xFF192429, 0xFF2C1B1E, 0xFF0B2116), MyPins.Sec.values().map { Search116.tint(it, 0xFF0D0904, n) }) }   // K1 Night Ops
    @Test fun t1MidGreyBandStepsDownOrStaysPlain() { for (v in 0..255) { val g = 0xFF000000 or (v.toLong() shl 16) or (v.toLong() shl 8) or v.toLong(); val l = MyPins.lum(g)
        if (l < Search116.BAND_LO || l > Search116.BAND_HI) continue
        val ink = if (MyPins.contrast(0xFF000000, g) >= MyPins.contrast(0xFFFFFFFF, g)) 0xFF000000 else 0xFFFFFFFF
        MyPins.Sec.values().forEach { s -> val t = Search116.tint(s, g, ink)
            assertTrue("grey $v $s", t == g || Search116.ok(t, ink, MyPins.accent(s, g))); assertTrue("grey $v $s pill", Search116.pillOk(Search116.pill(true, false, t, 0xFF808080), t)) } } }
    // T2 + AT T2.1 + K1/K2: an enabled Route is a filled pill that passes on every tint; disabled is outline-only in k.sec
    @Test fun t2EnabledRouteIsNeverOutlineOnly() { skins.forEach { (nm, k) -> val night = nm == "Night Ops"; MyPins.Sec.values().forEach { s -> val t = Search116.tint(s, k.surf, k.text)
        val p = Search116.pill(true, night, t, k.sec); assertTrue("$nm $s fill", p.fill != null); assertTrue("$nm $s pill", Search116.pillOk(p, t)) } } }
    @Test fun t2PillColorsPerSpec() {
        assertEquals(Search116.Pill(0xFF0072B2, 0xFFFFFFFF, null), Search116.pill(true, false, 0xFFEBF4F9, 0xFF5F6368))
        assertEquals(Search116.Pill(0xFF56B4E9, 0xFF000000, null), Search116.pill(true, false, 0xFF243746, 0xFFC4C7C5))
        val k1 = Search116.pill(true, true, 0xFF192429, 0xB3D9B98C); assertEquals(Search116.Pill(0xFF285066, n, n), k1)
        assertTrue(MyPins.contrast(n, 0xFF285066) >= 4.6); listOf(0xFF192429, 0xFF2C1B1E, 0xFF0B2116).forEach { assertTrue(MyPins.contrast(n, it) >= 8.5) } }
    @Test fun k2DisabledRoute() { val p = Search116.pill(false, false, 0xFFFFFFFF, 0xFF5F6368); assertNull(p.fill); assertEquals(0xFF5F6368, p.text); assertEquals(0xFF5F6368, p.outline)
        assertEquals("Route, unavailable", Search116.routeSays(false)); assertEquals("Route", Search116.routeSays(true))
        assertFalse(Search116.routeEnabled(null, null)); assertTrue(Search116.routeEnabled(o, null)); assertTrue(Search116.routeEnabled(null, o))
        val w = src("Wire86.kt"); assertTrue(w.contains("clickable(src, null, enabled = enabled")); assertTrue(w.contains("if (!enabled) disabled()")); assertTrue(w.contains("heightIn(min = 48.dp).widthIn(min = 48.dp).clip(sh)")) }
    @Test fun t1CardsAndPillsWired() { val w = src("Wire86.kt"); assertTrue(w.contains("background(Color(tint), sh).border(1.dp, ac, sh)")); assertTrue(w.contains("LocalTint116 provides tint")); assertFalse(w.contains("OutlinedButton(onClick, Modifier.heightIn(min = 48.dp).testTag(\"search:route\")")) }

    // N1: plans.pin migrates once, never onto Home / a saved place; a re-run changes nothing
    @Test fun n1MigrationIdempotent() { val once = Search116.migrated(emptyList(), o, emptyList()); assertEquals(1, once.size); assertEquals(0L, once[0].droppedMs)
        assertEquals(once, Search116.migrated(once, o, emptyList())); assertEquals(once, Search116.migrated(once, north(1.0), emptyList()))
        assertTrue(Search116.migrated(emptyList(), o, listOf(north(1.0))).isEmpty()); assertTrue(Search116.migrated(emptyList(), null, emptyList()).isEmpty())
        assertEquals("", MyPins.subline(MyPins.Row("x", "", o, MyPins.Kind.PIN, 0L), null, 1_000_000L).let { if (it.contains("ago")) "ago" else "" }) }
    @Test fun n1RunsOnceBehindAFlag() { val m = src("MyPins.kt"); assertTrue(m.contains("if (p.getBoolean(MIGRATED, false)) return")); assertTrue(m.contains("putBoolean(MIGRATED, true)")) }
    // N2: empty Lists / Imported chips are hidden
    @Test fun n2HidesEmptyChips() { assertEquals(listOf(MyPins.Filter.ALL, MyPins.Filter.PINS, MyPins.Filter.SAVED), Search116.pinFilters(listOf(MyPins.Row("a", "", o, MyPins.Kind.PIN))))
        assertTrue(MyPins.Filter.IMPORTED in Search116.pinFilters(listOf(MyPins.Row("a", "", o, MyPins.Kind.IMPORTED)))) }
    // N3: set slot chips go through startPick; "+ Add" still opens Places
    @Test fun n3SlotChipsPickAPlace() { val w = Place("Work", north(300.0))
        assertEquals(Place("Home", o), Search116.slotPlace(SearchScreen.Chip("Home", "Home · 4 min", false), o, emptyList()))
        assertEquals(w, Search116.slotPlace(SearchScreen.Chip("Work", "Work · 9 min", false), null, listOf(w)))
        assertNull(Search116.slotPlace(SearchScreen.Chip("Terminal", "+ Add Terminal", true), o, listOf(w)))
        assertTrue(src("MainActivity.kt").contains("roseRecenter, { pinRev++ }) { startPick = it })")) }
    // N4: no 2 m snap onto Home or a saved place
    @Test fun n4SnapPoolSkipsHomeAndSaved() { val home = o; val pin = north(1.0); val far = north(50.0)
        assertEquals(listOf(far), Search116.snapPool(listOf(home, pin, far), listOf(home)))
        assertEquals(PinNotes.idOf(pin), PinNotes.keyOf(pin, Search116.snapPool(listOf(home), listOf(home)))) }   // a pin dropped on Home keys itself, never Home
    @Test fun n4KeptPinNeverBecomesSavedPlace() { val p = Place("Cabin", o)
        assertTrue(PinNotes.target(listOf(p), north(1.0), listOf(north(1.0))) is PinNotes.Target.Mine)
        assertEquals(PinNotes.Target.Saved(p), PinNotes.target(listOf(p), o, listOf(o)))   // exact id still counts as Saved
        assertEquals(PinNotes.Target.Saved(p), PinNotes.target(listOf(p), north(1.0))) }   // unkept replay keeps the vc115 rule
    // (a) a search-result destination labels its pin with the place name; kept pins and saved places keep theirs
    @Test fun aDestinationLabel() { assertEquals("Concentra Urgent Care", Search116.destShown(PinNotes.MY_PIN, "", "Concentra Urgent Care", false))
        assertEquals(PinNotes.MY_PIN, Search116.destShown(PinNotes.MY_PIN, "", PinNotes.MY_PIN, false)); assertEquals("near Main St", Search116.destShown(PinNotes.MY_PIN, "near Main St", "Concentra", true))
        assertEquals("Cabin", Search116.destShown("Cabin", "", "Other", false)); assertTrue(src("MainActivity.kt").contains("pinTitle = navLabel")) }
    // (b) the road chip hides while panned and returns after the rose recenter (panned = false)
    @Test fun bRoadChipHidesWhilePanned() { val c = CamState(1.0, 2.0, 15.0); assertTrue(Search116.roadShown("Main St", c)); assertTrue(Search116.roadShown("Main St", null))
        assertFalse(Search116.roadShown("Main St", c.copy(panned = true))); assertFalse(Search116.roadShown("", c)); assertTrue(Search116.roadShown("Main St", c.copy(panned = true).copy(panned = false)))
        assertTrue(src("NavChrome.kt").contains("if (!Search116.roadShown(name, Places.mapCam)) return")) }
    // typo-tolerant search: one relaxed / corrected Nominatim retry, then local close matches; no new provider
    @Test fun fuzzyClose() { assertTrue(Search116.close("Concetra", "Concentra Urgent Care")); assertTrue(Search116.close("concentra urgnt", "Concentra Urgent Care"))
        assertFalse(Search116.close("pizza", "Concentra Urgent Care")); assertEquals(1, Search116.lev("concetra", "concentra")); assertEquals("main st", Search116.retryQuery("Main St.,", emptyList()))
        assertNull(Search116.retryQuery("main st", emptyList())); assertEquals("Concentra Urgent Care", Search116.retryQuery("Concetra", listOf("Home", "Concentra Urgent Care"))) }
    @Test fun fuzzySearchRetriesOnceThenLocal() { val hit = Places.Hit(Place("Concentra Urgent Care", o), "Dallas", 10.0); val asked = mutableListOf<String>()
        val r = Search116.search("Concetra", null, listOf("Concentra Urgent Care"), emptyList()) { q, _ -> asked += q; if (q == "Concentra Urgent Care") listOf(hit) to null else emptyList<Places.Hit>() to "No match. Try a fuller address." }
        assertEquals(listOf("Concetra", "Concentra Urgent Care"), asked); assertEquals(listOf(hit), r.first)
        val cabin = Place("Cabin Lake", north(30.0)); asked.clear()
        val l = Search116.search("Cabn Lake", null, emptyList(), listOf(cabin)) { q, _ -> asked += q; emptyList<Places.Hit>() to "No match. Try a fuller address." }
        assertEquals(2, asked.size); assertEquals(cabin, l.first.single().place)
        val e = Search116.search("x y", null, emptyList(), emptyList()) { q, _ -> asked += q; emptyList<Places.Hit>() to "Search timed out. Try again." }; assertEquals("Search timed out. Try again.", e.second) }
    @Test fun fuzzyUsesNoNewProvider() { val s = src("Search116.kt"); assertFalse(s.contains("http")); assertTrue(src("Wire86.kt").contains("Search122.run(ctx, qq, hooks.me, Places.mapCenter, false, pack = false)")) }   // vc122: TomTom fuzzy joins (GO vc122 1d)
}
