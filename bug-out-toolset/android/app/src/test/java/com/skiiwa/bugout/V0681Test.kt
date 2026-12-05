package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import androidx.compose.ui.unit.dp
import java.io.File

class V0681Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    // #1
    @Test fun navUsesMapTier() { assertTrue(src("MainActivity.kt").contains("val navMode = tier")) }
    // #3
    @Test fun likeFallback() { val (w, a) = FreightPack.likeQuery("Love's  travel")!!
        assertEquals("name LIKE ? ESCAPE '\\' AND name LIKE ? ESCAPE '\\' AND name LIKE ? ESCAPE '\\'", w); assertEquals(listOf("%Love%", "%s%", "%travel%"), a)
        assertNull(FreightPack.likeQuery(" ;; ")); assertTrue(FreightPack.ftsMissing("no such module: fts5 (code 1 SQLITE_ERROR)")); assertFalse(FreightPack.ftsMissing("disk I/O error"))
        assertTrue(src("FreightPack.kt").contains("SELECT * FROM poi WHERE")) }
    // #4
    @Test fun adaptiveNavChrome() { val d = src("SpeedDial.kt"); assertTrue(d.contains("Box(Modifier.width(sw.dp).heightIn(min = Dial.signH(sw).dp)"))
        assertTrue(d.contains("Text(\"SPEED\", color = ink, fontSize = (capSp / fsS).sp, fontWeight = FontWeight.Bold, lineHeight = ((capSp + 2) / fsS).sp, maxLines = 1, softWrap = false"))
        assertTrue(d.contains("heightIn(min = Dial.DIAM_DP.dp).onGloballyPositioned")); assertTrue(src("MapView.kt").contains("p[1] - loc[1] > v.height / 4"))
        assertTrue(src("MainActivity.kt").contains("HUD distance and Places stack")) }
    // #5
    @Test fun truckRangesAndLastGood() { val t = Truck()
        assertNull(TruckStore.weight(t, "0")); assertNull(TruckStore.weight(t, "-5")); assertNull(TruckStore.weight(t, "NaN")); assertNull(TruckStore.weight(t, "Infinity")); assertNull(TruckStore.weight(t, "9e9"))
        assertEquals(60000.0, TruckStore.weight(t, "60000")!!.weightLb, 0.0); assertNull(TruckStore.trailer(t, "0")); assertNull(TruckStore.trailer(t, "200")); assertEquals(48.0, TruckStore.trailer(t, "48")!!.trailerFt, 0.0)
        assertNull(TruckStore.axles(t, "1")); assertNull(TruckStore.axles(t, "13")); assertEquals(3, TruckStore.axles(t, "3")!!.axles)
        val good = TruckStore.encode(Truck(12.0, 50000.0, 40.0, 3)); assertEquals(12.0, TruckStore.pick("13.5,0.0,53.00,5", good).heightFt, 0.0)
        assertEquals(Truck(), TruckStore.pick(null, null)); assertFalse(TruckStore.valid(Truck(weightLb = Double.NaN)))
        val m = src("MainActivity.kt"); assertTrue(m.contains("TruckStore.confirm(ctx)")); assertTrue(m.contains("ValhallaJson.truckConfirmed = truckOk"))
        assertTrue(m.contains("dPlan?.routes?.firstOrNull()")); assertTrue(m.contains("LaunchedEffect(clrRoute, navMode, truck.heightFt)")) }
    // #6
    private val rt = listOf(LatLon(29.7300, -95.2050), LatLon(29.7370, -95.2050))
    private fun it6(ft: Double?, at: LatLon) = Clearance.Item("osm", "x", ft, "x", listOf(listOf(at, LatLon(at.lat, at.lng + 0.0001))), false)
    @Test fun nullHeightIsUnknownNotClear() { val s = Clearance.densify(rt, 20.0)
        val items = listOf(it6(null, LatLon(29.733, -95.2051)), it6(null, LatLon(29.7355, -95.2051)), it6(null, LatLon(29.733, -95.2100)), it6(12.0, LatLon(29.731, -95.2051)))
        assertEquals(1, Clearance.warnings(s, items, 13.5).size); assertEquals(2, Clearance.unknown(s, items))
        assertEquals(null, Clearance.osmHeight(null, "none").first); assertEquals(null, Clearance.osmHeight(null, "abc").first); assertEquals(null, Clearance.osmHeight(Double.NaN, null).first)
        assertEquals(null, Clearance.osmHeight(null, "below_default").first);   // vc126: unposted = unknown, never a conflict
        assertEquals(13.0, Clearance.osmHeight(13.0, "13'").first!!, 0.0)
        assertEquals(0, Clearance.warnings(s, listOf(it6(Clearance.osmHeight(null, "below_default").first, LatLon(29.733, -95.2051))), 13.5).size)
        val f = src("FreightPack.kt"); assertFalse(f.contains("maxheight_ft\"] as? Number)?.toDouble() ?: return@mapNotNull null")); assertFalse(f.contains("p.clearFt ?: return@mapNotNull null")) }
    // #7
    @Test fun caveatPriority() { val w = Clearance.Warn("12′0″", 12.0, "x", "osm", 1.0, LatLon(29.73, -95.2))
        val nc = Clearance.caveat(null); assertEquals(Clearance.Kind.NOT_CHECKED, nc.kind); assertEquals("⚠ No clearance data loaded · bridges not checked", nc.long); assertEquals("⚠ Clearances not checked", nc.short)
        assertEquals(Clearance.Kind.NOT_CHECKED, Clearance.caveat(FreightPack.RouteCheck(false, emptyList(), 5)).kind)
        val u = Clearance.caveat(FreightPack.RouteCheck(true, emptyList(), 3)); assertEquals("⚠ 3 bridges with unknown clearance on route", u.long); assertEquals("⚠ 3 clearances unknown", u.short); assertEquals("⚠ 3 unknown", u.tiny)
        val n = Clearance.caveat(FreightPack.RouteCheck(true, emptyList(), 0)); assertEquals("✓ No low clearances in data · follow posted signs", n.long); assertEquals("✓ None found in data", n.short); assertFalse(n.warn)
        assertEquals(Clearance.Kind.LOW, Clearance.caveat(FreightPack.RouteCheck(true, listOf(w), 2)).kind)
        for (c in listOf(nc, u, n)) assertFalse(c.long.lowercase().contains("safe")) }
    // #8
    @Test fun lowBridgeCard() { val w1 = Clearance.Warn("12′6″", 12.5, "Main St", "osm", 5.0, LatLon(29.73, -95.2)); val w2 = Clearance.Warn("11′0″", 11.0, "Oak", "nbi", 2.0, LatLon(29.74, -95.2))
        assertEquals(w2, LowBridge.next(listOf(w1, w2), 10.0, 9.5, emptySet())!!.first); assertEquals(1.5, LowBridge.next(listOf(w1, w2), 10.0, 9.5, emptySet())!!.second, 1e-9)
        assertEquals(w1, LowBridge.next(listOf(w1, w2), 10.0, 7.0, emptySet())!!.first)   // w2 passed
        assertNull(LowBridge.next(listOf(w1, w2), 10.0, 9.5, setOf(LowBridge.key(w1), LowBridge.key(w2))))   // answered once, never repeats
        assertEquals(4, LowBridge.extraMin(30.0, 34.2)); assertEquals(0, LowBridge.extraMin(30.0, 29.0))
        val l = LowBridge.lines(w1, 1.0, Truck(13.5), 4); assertTrue(l[0].startsWith("Main St · ")); assertTrue(l[0].endsWith(" ahead")); assertEquals("Clearance 12′6″ · your truck 13′6″", l[1]); assertEquals("+4 min to go around", l[2])
        assertEquals("⚠ Low bridge ahead", LowBridge.TITLE); assertEquals("⚠ Low bridge ahead · kept route", Clearance.caveat(null, kept = true).long)
        val t = src("Truck80.kt"); assertTrue(t.contains("0xFFD55E00")); assertTrue(t.contains("width(4.dp)")); assertTrue(t.contains("screenHeightDp * 0.4f")); assertTrue(t.contains("heightIn(min = 64.dp)"))
        assertFalse(t.contains("performHapticFeedback")); assertFalse(t.substringAfter("object LowBridge").contains("delay("))
        val m = src("MainActivity.kt"); assertTrue(m.contains("usedEx + bridgeEx)")); assertFalse(m.contains("LowBridgeBanner(")) }   // vc126: no card/banner, no detour
    // #9
    @Test fun resumePill() {   // 0.6.97 F53' (gate e6f §5 item 1): Resume / Re-center pill withdrawn; the rose tap resumes following
        assertFalse(src("Truck80.kt").contains("ResumePill")); assertFalse(src("MainActivity.kt").contains("ResumePill.show(")); assertFalse(src("MainActivity.kt").contains("RecenterPill("))
        assertTrue(src("MainActivity.kt").contains("if (navActive) Places.mapCam = Places.mapCam?.copy(panned = false)")) }
    // #10
    @Test fun placesSheet() { assertEquals(720f - 24f, PlacesSheetSpec.maxDp(800f, 24f), 1e-3f); assertEquals(0f, PlacesSheetSpec.maxDp(10f, 50f), 0f)
        assertEquals(72f, PlacesSheetSpec.listBottom(56.dp).value, 1e-3f)
        val m = src("MainActivity.kt"); assertTrue(m.contains("Modifier.imePadding().heightIn(max = PlacesSheetSpec.maxDp(")); assertTrue(m.contains("WindowInsets.safeDrawing.getTop("))
        assertTrue(m.contains("PlacesSheetSpec.listBottom(NavBar.HEIGHT + WindowInsets.navigationBars")); assertTrue(m.contains("\"Places\", places = true)")) }
    // #11
    @Test fun offlineRadius75() { assertEquals(75.0, OfflineArea.DEFAULT_MI, 0.0); assertEquals(75.0, OfflineArea.miles, 0.0); assertEquals(75f, OfflineArea.MAX_MI, 0f)
        val n = OfflineArea.tiles(LatLon(32.78, -96.8), 75.0); assertTrue(n in 15_000L..25_000L); assertTrue(OfflineArea.tileCap(LatLon(32.78, -96.8), 75.0) > n)
        assertEquals(6000L, OfflineArea.tileCap(LatLon(32.78, -96.8), 2.0))
        val m = src("MainActivity.kt"); assertTrue(m.contains("OfflineArea.miles = OfflineArea.loadMiles(")); assertTrue(m.contains("2f..OfflineArea.MAX_MI)"))
        assertTrue(src("Offline.kt").contains("setOfflineMapboxTileCountLimit(tileCap(center, mi))")) }
    // #2
    @Test fun endTwoTapInPlace() { assertEquals(EndTap.Act.ARM, EndTap.tap(false)); assertEquals(EndTap.Act.END, EndTap.tap(true)); assertEquals(5000L, EndTap.ARM_MS)
        assertEquals(1f, EndTap.left(0), 0f); assertEquals(0.5f, EndTap.left(2500), 1e-6f); assertEquals(0f, EndTap.left(9000), 0f)
        assertEquals("Tap again to end", EndTap.ARMED); assertEquals("End navigation", EndTap.DESC); assertEquals("Confirm end navigation", EndTap.DESC_ARMED)
        val g = src("NavGuide.kt"); assertFalse(g.contains("if (confirm) EndConfirm")); assertTrue(g.contains("EndTwoTap(armed,")); assertTrue(g.contains("FlowRow("))
        val e = g.substringAfter("object EndTap"); assertFalse(e.contains("combinedClickable")); assertFalse(e.contains("onLongClick")); assertFalse(e.contains("Haptic")); assertFalse(e.contains("ToneGenerator")) }
    // Da Vinci 0.6.81 review
    @Test fun davinciReview() { val c = Clearance.caveat(FreightPack.RouteCheck(true, emptyList(), 2))
        assertEquals(c.long, Clearance.form(c, 0)); assertEquals(c.short, Clearance.form(c, 1)); assertEquals(c.tiny, Clearance.form(c, 2)); assertEquals(c.tiny, Clearance.form(c, 5))
        val l = listOf("a", "b", "+4 min to go around"); assertEquals(3, LowBridge.shown(l, true, true).size); assertEquals(2, LowBridge.shown(l, true, false).size)
        val n = listOf("a", "b", "No way around found"); assertEquals(n, LowBridge.shown(n, false, false))
        assertTrue(LowBridge.fits(400f, 1f)); assertFalse(LowBridge.fits(200f, 1.5f))
        val t = src("Truck80.kt"); assertTrue(t.contains("maxLines = 1, softWrap = false,") && t.contains("onTextLayout = { if (it.hasVisualOverflow && form < 2) form++ }")); assertTrue(t.contains("Text(it, color = Color.White, fontSize = 16.sp)"))
        val m = src("MainActivity.kt"); assertFalse(m.contains("ValhallaJson.TRUCK_UNSET")); assertTrue(m.contains("truckWarn = null, truckWarnTiny = null, postedCar = false /* vc124"))   // vc124 (Chris 11:29): no cluster caveat
        assertFalse(src("SpeedDial.kt").contains("startsWith(\"✓\")")) }
}
