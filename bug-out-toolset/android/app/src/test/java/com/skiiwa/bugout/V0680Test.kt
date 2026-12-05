package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0680Test {
    @Test fun truckStoreRoundTrip() { val t = Truck(13.5, 72000.0, 48.0, 4); assertEquals(t, TruckStore.decode(TruckStore.encode(t)))
        assertNull(TruckStore.decode("30,1,1,5")); assertNull(TruckStore.decode("13.5,1,1,1")); assertNull(TruckStore.decode(null)) }
    @Test fun heightEntry() { assertEquals(13 to 6, HeightEntry.split(13.5)); assertEquals(13.5, HeightEntry.join("13", "6")!!, 1e-9)
        assertNull(HeightEntry.join("13", "12")); assertNull(HeightEntry.join("7", "0")); assertNull(HeightEntry.join("16", "0"))
        assertNotNull(HeightEntry.inError("12")); assertNull(HeightEntry.inError("11")); assertNull(HeightEntry.inError("0")); assertEquals("12", HeightEntry.digits("1a2b3", 2)) }
    @Test fun chip() { val t = Truck(13.5); assertEquals("13′6″", TruckChip.height(t)); assertEquals("🚛 Truck · 13′6″", TruckChip.label(t))
        assertEquals("Truck · 13′6″", TruckChip.label(t, false)); assertEquals("Truck mode, height 13 feet 6 inches", TruckChip.description(t)) }
    @Test fun fitOnlyOnNewDestination() { val k = FitPolicy.key(LatLon(29.7331, -95.2051)); assertTrue(FitPolicy.shouldFit(null, k))
        assertFalse(FitPolicy.shouldFit(k, FitPolicy.key(LatLon(29.7332, -95.2052)))); assertTrue(FitPolicy.shouldFit(k, FitPolicy.key(LatLon(30.0, -95.0)))); assertFalse(FitPolicy.shouldFit(k, null)) }
    @Test fun camThreeDecimals() { val e = CamPolicy.encode(CamState(29.123456, -95.654321, 12.0)); assertTrue(e, e.startsWith("29.123,-95.654,")) }
    @Test fun locateNoFixStays() { assertNull(LocatePolicy.target(null)); assertEquals(LatLon(1.0, 2.0), LocatePolicy.target(LatLon(1.0, 2.0))) }
    @Test fun pmtilesIds() { assertEquals(0L, PackTiles.tileId(0, 0, 0)); assertEquals(76L, PackTiles.tileId(3, 5, 2))
        assertEquals(8982217L, PackTiles.tileId(12, 964, 1690)); assertEquals(143715487L, PackTiles.tileId(14, 3859, 6763)) }
    @Test fun fts() { assertEquals("\"love\"*", FreightPack.ftsQuery("love")); assertEquals("\"rest\" \"area\"*", FreightPack.ftsQuery("rest area")); assertNull(FreightPack.ftsQuery(" ;; ")) }
    private val route = listOf(LatLon(29.7300, -95.2050), LatLon(29.7370, -95.2050))
    private fun item(ft: Double, src: String, at: LatLon) = Clearance.Item(src, "${ft.toInt()}′0″", ft, "x", listOf(listOf(at, LatLon(at.lat, at.lng + 0.0001))), src == "nbi")
    @Test fun clearanceRule() { val s = Clearance.densify(route, 20.0)
        assertEquals(1, Clearance.warnings(s, listOf(item(12.0, "osm", LatLon(29.733, -95.2051))), 13.5).size)
        assertEquals(1, Clearance.warnings(s, listOf(item(13.75, "osm", LatLon(29.733, -95.2051))), 13.5).size)   // rig + 3 in
        assertEquals(0, Clearance.warnings(s, listOf(item(14.0, "osm", LatLon(29.733, -95.2051))), 13.5).size)
        assertEquals(0, Clearance.warnings(s, listOf(item(12.0, "osm", LatLon(29.733, -95.2100))), 13.5).size)    // ~480 m away
        val both = Clearance.warnings(s, listOf(item(13.0, "nbi", LatLon(29.733, -95.2051)), item(12.0, "osm", LatLon(29.73301, -95.2051))), 13.5)
        assertEquals(1, both.size); assertEquals(12.0, both[0].ft, 1e-9); assertTrue(both[0].src.contains("nbi")) }
    @Test fun chipNeverSafe() { assertEquals(ValhallaJson.CLEARANCE_NOTE, Clearance.chip(emptyList())); assertFalse(Clearance.chip(emptyList()).lowercase().contains("safe ")) }
    @Test fun packCheck() { assertFalse(FreightPack.check(emptyMap(), null).ok)
        val m = """{"files":{${FreightPack.FILES.filter { it != "manifest.json" }.joinToString(",") { "\"$it\":{\"bytes\":10}" }}}}"""
        assertTrue(FreightPack.check(FreightPack.FILES.associateWith { 10L }, m).ok); assertFalse(FreightPack.check(FreightPack.FILES.associateWith { 9L }, m).ok) }
}
