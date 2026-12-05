package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc123 (2/4) Places list compact: Da Vinci v1 L.1-L.5, v1-b L.6/L.7, v1-c L.8, Saxon P-1..P-4 and Q-1 / L.9. Synthetic places only. */
class V123PlacesTest {
    private fun src(n: String) = File(listOf("src/main/java/com/skiiwa/bugout", "app/src/main/java/com/skiiwa/bugout").first { File(it).exists() }, n).readText()
    private val me = LatLon(32.7767, -96.7970)
    private fun at(northMi: Double) = LatLon(me.lat + northMi * Places123.MI / 111_320.0, me.lng)
    private fun item(n: String, mi: Double, added: Long = 0, src: Places123.Src = Places123.Src.PERSONAL, v: Places123.Visit = Places123.Visit(), addr: String? = null) =
        Places123.Item(Place(n, at(mi)), Places123.Meta(added, src), v, mi * Places123.MI, false, null, addr)
    private val base = listOf(item("Zeta", 0.5, 30), item("Alpha", 12.0, 10), item("Mid", 3.0, 20), item("Far", 80.0, 40))
    private fun names(l: List<Places123.Item>) = l.map { it.p.name }

    @Test fun nearestDefaultAndGroups() {
        assertEquals(Places123.Sort.NEAREST, Places123.Prefs().sort)
        val o = Places123.order(base, Places123.Sort.NEAREST, me, false); assertEquals(listOf("Zeta", "Mid", "Alpha", "Far"), names(o))
        val h = Places123.lines(o, Places123.Sort.NEAREST, me, false).mapNotNull { it.header }
        assertEquals(listOf("UNDER 1 MI", "1–10 MI", "10–50 MI", "50+ MI"), h)
        assertTrue(Places123.lines(o, Places123.Sort.AZ, me, false).all { it.header == null })
    }
    @Test fun otherSorts() {
        assertEquals(listOf("Alpha", "Far", "Mid", "Zeta"), names(Places123.order(base, Places123.Sort.AZ, me, false)))
        assertEquals(listOf("Far", "Zeta", "Mid", "Alpha"), names(Places123.order(base, Places123.Sort.NEWEST, me, false)))
        val s = listOf(item("b", 1.0, src = Places123.Src.IMPORTED), item("a", 1.0, src = Places123.Src.IMPORTED), item("w", 1.0, src = Places123.Src.WORK), item("p", 1.0))
        assertEquals(listOf("p", "w", "a", "b"), names(Places123.order(s, Places123.Sort.SOURCE, me, false)))
    }
    @Test fun l1HomeWorkPinnedAndExcludedFromSortedRest() {
        val ui = src("PlacesList123.kt")
        assertTrue(ui.contains("val rest = saved.filter { it.name != Places.WORK && it != pending }"))
        assertTrue(ui.indexOf("SetRow123(Places123.SET_HOME") < ui.indexOf("SetRow123(Places123.SET_WORK")); assertTrue(ui.indexOf("SetRow123(Places123.SET_WORK") < ui.indexOf("Places123.lines(shown"))
        assertEquals("Set Home", Places123.SET_HOME); assertEquals("Set Work", Places123.SET_WORK)
    }
    @Test fun l2ChoicesPersistRoundTrip() {
        val p = Places123.Prefs(Places123.Sort.LAST, Places123.Filter(setOf(Places123.Src.IMPORTED, Places123.Src.WORK), true, true))
        assertEquals(p, Places123.decodePrefs(Places123.encodePrefs(p))); assertEquals(Places123.Prefs(), Places123.decodePrefs(null))
        assertTrue(src("PlacesList123.kt").contains("prefs = p; Places123.savePrefs(c, p)"))
    }
    @Test fun l3RowsCompact() {
        assertEquals(64, Places123.rowDp(1.0f)); assertEquals(72, Places123.rowDp(1.3f)); assertTrue(Places123.ROW_BIG_DP <= 72)
        // Razr list area ~ 700dp of the Places sheet: at least 9 rows of 64dp
        assertTrue(700 / Places123.ROW_DP >= 9)
        assertTrue(src("PlacesList123.kt").contains("heightIn(min = h.dp, max = h.dp)"))
    }
    @Test fun l4MenuOnlyFromItsTargetAndActions() {
        val ui = src("PlacesList123.kt")
        assertEquals(listOf("Directions", "Address", "Rename", "Photo", "Remove"), Places123.ROW_ACTIONS)
        // vc126b (i) 26b3bc74 supersedes: long-press exists ONLY on the sort pill (picker); rows stay ⋮-only
        assertEquals(1, Regex("combinedClickable\\(").findAll(ui).count()); assertEquals(1, Regex("onLongClick").findAll(ui).count()); assertTrue(ui.contains(".combinedClickable(onLongClick = { open = true })")); assertFalse(ui.contains("swipe", ignoreCase = true).and(ui.contains("SwipeToDismiss")))
        assertTrue(ui.contains("IconButton({ m = true }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)"))
    }
    @Test fun p1UndoCommitsOnlyOnExpiry() {
        val ui = src("PlacesList123.kt")
        assertEquals(8_000L, Places123.UNDO_MS)
        assertTrue(ui.contains("LaunchedEffect(p) { kotlinx.coroutines.delay(Places123.UNDO_MS); commit(c, cur, p, onSaved); pending = null }"))
        assertTrue(ui.contains("TextButton({ pending = null }"))   // Undo: nothing was deleted
        assertFalse(ui.substringBefore("private fun commit").contains("Places.save("))   // only commit() saves a removal (via onSaved)
        assertTrue(ui.contains("onSaved(saved.filterNot { it.name == p.name && it.at == p.at }); Visits123.forget(c, Places123.key(p.at))"))
    }
    @Test fun p2DuringNavRowOpensPreview() {
        assertTrue(src("PlacesList123.kt").contains("Places123.midNavPick = nav; go(p)"))
        Places123.midNavPick = true; assertFalse(Start122.guidanceAtOnce(true)); assertTrue(Start122.guidanceAtOnce(true))
        Places123.midNavPick = false; assertTrue(Start122.guidanceAtOnce(true)); assertFalse(Start122.guidanceAtOnce(false))
    }
    @Test fun p3NoFixFallsBackToNewestAndDash() {
        assertEquals(Places123.Sort.NEWEST, Places123.effective(Places123.Sort.NEAREST, null, false))
        assertTrue(Places123.noLocation(Places123.Sort.NEAREST, null)); assertFalse(Places123.noLocation(Places123.Sort.NEAREST, me))
        assertEquals("No location yet", Places123.NO_LOC)
        assertEquals("—", Places123.distText(1234.0, null)); assertEquals("—", Places123.distText(null, me))
        assertEquals(listOf("Far", "Zeta", "Mid", "Alpha"), names(Places123.order(base, Places123.Sort.NEAREST, null, false)))
        assertTrue(Places123.lines(base, Places123.Sort.NEAREST, null, false).all { it.header == null })
    }
    @Test fun p4AlongOnlyAheadWithin2Mi() {
        val route = (0..40).map { at(it.toDouble()) }   // due north, 40 mi
        val you = at(10.0)
        assertNull(Places123.alongM(route, you, at(5.0)))   // behind you
        val ahead = Places123.alongM(route, you, at(20.0)); assertNotNull(ahead); assertEquals(10.0, ahead!! / Places123.MI, 0.3)
        val off = LatLon(at(25.0).lat, me.lng + 3.0 * Places123.MI / (111_320.0 * Math.cos(Math.toRadians(me.lat))))
        assertNull(Places123.alongM(route, you, off))   // 3 mi off the route
        val items = listOf(item("A", 0.0).copy(alongM = 9000.0), item("B", 0.0).copy(alongM = 300.0), item("C", 0.0))
        assertEquals(listOf("B", "A"), names(Places123.order(items, Places123.Sort.ALONG, me, true)))
    }
    @Test fun l5AlongHiddenWithoutRoute() {
        assertFalse(Places123.sorts(false).contains(Places123.Sort.ALONG)); assertTrue(Places123.sorts(true).last() == Places123.Sort.ALONG)
        assertEquals(Places123.Sort.NEAREST, Places123.effective(Places123.Sort.ALONG, me, false))
        assertEquals(listOf("Nearest", "Most visited", "Last visited", "A–Z", "Newest added", "Source"), Places123.sorts(false).map { it.label })
    }
    @Test fun filterAndCounts() {
        val l = base + item("Imp", 2.0, src = Places123.Src.IMPORTED, addr = "1420 Main St, Dallas")
        assertEquals(listOf("Imp"), names(Places123.filter(l, Places123.Filter(setOf(Places123.Src.IMPORTED)), "", me)))
        assertEquals(setOf("Zeta", "Mid", "Alpha", "Imp"), names(Places123.filter(l, Places123.Filter(within25 = true), "", me)).toSet())
        val f = Places123.Filter(setOf(Places123.Src.IMPORTED), within25 = true)
        assertEquals("Filter · 2", Places123.filterLabel(f)); assertEquals("Filter", Places123.filterLabel(Places123.Filter()))
        assertEquals("42 of 157", Places123.countText(42, 157, f, "")); assertNull(Places123.countText(157, 157, Places123.Filter(), ""))
        assertEquals("Places · 157", Places123.headerTitle(157))
    }
    @Test fun searchCaseAndDiacriticInsensitive() {
        assertTrue(Places123.matches("cafe", "Café Olé", null)); assertTrue(Places123.matches("MAIN", "X", "1420 Main St")); assertFalse(Places123.matches("zzz", "Café", "Main"))
        assertTrue(Places123.matches("  ", "anything", null))
    }
    @Test fun l6AccentPillContrastEverySkin() {
        for (f in Fam119.F.entries) { val a = PlacesLook123.accent(f)
            assertTrue("$f text", RouteCol123Contrast.ratio(a.label, a.fill) >= 4.5)
            assertTrue("$f outline", RouteCol123Contrast.ratio(a.outline, a.fill) >= 3.0) }
        assertEquals(48, Places123.PILL_DP); assertEquals(120, Places123.PILL_MIN_DP); assertEquals(200, Places123.MENU_MIN_DP); assertEquals(48, Places123.MENU_ROW_DP)
        val ui = src("PlacesList123.kt"); assertTrue(ui.contains("Text(\"↻\""))   // vc126b (i): cycle glyph replaces the dropdown caret; assertTrue(ui.contains("trailingIcon = { if (s == cur) Text(\"✓\""))
    }
    @Test fun mutedInkAtLeast45EverySkin() {
        for (f in Fam119.F.entries) { assertTrue("$f muted", RouteCol123Contrast.ratio(PlacesLook123.muted(f), PlacesLook123.PANEL) >= 4.5)
            assertTrue("$f ink", RouteCol123Contrast.ratio(PlacesLook123.ink(f), PlacesLook123.PANEL) >= 4.5) }
        assertEquals(14, Places123.GROUP_SP); assertEquals(16, Places123.NAME_SP); assertEquals(16, Places123.LINE2_SP)
    }
    @Test fun l7MenuIsADropdownUnderTheControl() {
        val ui = src("PlacesList123.kt"); assertTrue(ui.contains("DropdownMenu(open, { open = false }, Modifier.widthIn(min = Places123.MENU_MIN_DP.dp))"))   // Back / outside closes with no change
    }
    @Test fun l8FreshInstallVisitSortsAndHint() {
        val many = (1..157).map { item("P$it", it * 0.3) }
        for (s in listOf(Places123.Sort.MOST, Places123.Sort.LAST)) {
            assertEquals(names(Places123.order(many, Places123.Sort.NEAREST, me, false)), names(Places123.order(many, s, me, false)))
            assertEquals("Visits count from now on", Places123.hint(s, 0)) }
        var v = Visits123.add(emptyMap(), Places123.key(many[100].p.at), 1_000L)
        val after = many.map { it.copy(visit = v[Places123.key(it.p.at)] ?: Places123.Visit()) }
        for (s in listOf(Places123.Sort.MOST, Places123.Sort.LAST)) assertEquals("P101", Places123.order(after, s, me, false).first().p.name)
        assertEquals("Visits count from now on", Places123.hint(Places123.Sort.MOST, 2)); assertNull(Places123.hint(Places123.Sort.MOST, 3)); assertNull(Places123.hint(Places123.Sort.NEAREST, 0))
        val i = after.first { it.p.name == "P101" }.copy(addr = "1420 Main St")
        assertEquals("1 visit", Places123.tail(i, Places123.Sort.MOST, me, false)); assertTrue(Places123.tail(i, Places123.Sort.LAST, me, false)!!.startsWith("Last: "))
        assertEquals("1420 Main St", Places123.tail(i, Places123.Sort.AZ, me, false))
        v = Visits123.add(v, "x", 5); assertEquals(2, v.size)
    }
    @Test fun q1FourHourCapAndLocalOnly() {
        val k = "k"; var v = Visits123.add(emptyMap(), k, 0L)
        v = Visits123.add(v, k, Visits123.CAP_MS - 1); assertEquals(1, v[k]!!.count)
        v = Visits123.add(v, k, Visits123.CAP_MS); assertEquals(2, v[k]!!.count)
        assertEquals(v, Visits123.decode(Visits123.encode(v)))
        val all = src("Places123.kt") + src("PlacesList123.kt")
        assertFalse(all.contains("http")); assertFalse(all.contains("URL("))
        assertTrue(src("Arrive.kt").contains("Visits123.arrived(dest, System.currentTimeMillis())"))
    }
    @Test fun l9DriveBy60MphAddsZeroFiveMinuteStopAddsOne() {
        val place = Place("Diner", at(1.0)); val places = listOf(place)
        // 60 mph straight past the place, one fix per second for 2 minutes
        val d = Visits123.Dwell(); var v = emptyMap<String, Places123.Visit>()
        for (t in 0..120) { val p = LatLon(at(0.0).lat + (t * 26.8224) / 111_320.0, me.lng); d.step(places, p, 26.8224, t * 1000L)?.let { v = Visits123.add(v, it, t * 1000L) } }
        assertEquals(0, v.values.sumOf { it.count })
        // a 5-minute stop 40 m from the place, fixes every 15 s, speed 0
        val d2 = Visits123.Dwell(); var v2 = emptyMap<String, Places123.Visit>()
        val stop = LatLon(place.at.lat + 40 / 111_320.0, place.at.lng)
        for (t in 0..20) d2.step(places, stop, 0.0, t * 15_000L)?.let { v2 = Visits123.add(v2, it, t * 15_000L) }
        assertEquals(1, v2.values.sumOf { it.count })
        // crawling at 2 mph within 150 m still counts; just being within 150 m at 10 mph never does
        val d3 = Visits123.Dwell(); var n = 0
        for (t in 0..40) if (d3.step(places, stop, 10 / 2.236936, t * 15_000L) != null) n++
        assertEquals(0, n)
        // no speed on the fix: derived from movement (parked = 0 mph)
        val d4 = Visits123.Dwell(); var m = 0
        for (t in 0..20) if (d4.step(places, stop, null, t * 15_000L) != null) m++
        assertEquals(1, m)
    }
    @Test fun metaTagging() {
        val a = listOf(Place("Old", at(1.0))); val b = a + Place("New", at(2.0)) + Place(Places.WORK, at(3.0))
        val m = Places123.tagNew(emptyMap(), a, b, Places123.Src.IMPORTED, 99L)   // vc126c: imports carry the Takeout date (none here -> 0), not the import time
        assertEquals(Places123.Meta(0L, Places123.Src.IMPORTED), Places123.metaOf(m, b[1])); assertEquals(Places123.Src.WORK, Places123.metaOf(m, b[2]).src)
        assertEquals(Places123.Meta(0L, Places123.Src.PERSONAL), Places123.metaOf(m, a[0]))
        assertEquals(m, Places123.decodeMeta(Places123.encodeMeta(m)))
    }
    @Test fun appWiring() {
        val m = src("MainActivity.kt")
        assertTrue(m.contains("PlacesList123(saved, { saved = it; Places.save(ctx, saved) }, home, me, navActive, navGood?.path,"))
        assertTrue(m.contains("    VisitWatch123(rawFix)   // vc123 Q-1"))
        assertFalse(m.contains("Text(\"Saved\", color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)"))
        assertTrue(m.contains("Places123.Src.IMPORTED, System.currentTimeMillis())) }, { setHome(it) }"))
    }
    @Test fun distanceCopyFollowsUnitToggle() { val was = Us.metric
        try { Us.metric = false; assertEquals("2 mi", Places123.whole(Places123.ALONG_M)); assertEquals("50 mi", Places123.whole(Places123.WITHIN_M))
            Us.metric = true; assertEquals("3 km", Places123.whole(Places123.ALONG_M)); assertEquals("80 km", Places123.whole(Places123.WITHIN_M)) } finally { Us.metric = was } }
}

/** WCAG relative-luminance contrast for the vc123 tests. */
object RouteCol123Contrast {
    private fun ch(c: Int): Double { val s = c / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
    private fun lum(argb: Long) = 0.2126 * ch(((argb shr 16) and 0xFF).toInt()) + 0.7152 * ch(((argb shr 8) and 0xFF).toInt()) + 0.0722 * ch((argb and 0xFF).toInt())
    fun ratio(a: Long, b: Long): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
}
