package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class Added126Test {
    private fun it(n: String, lat: Double, m: Places123.Meta) = Places123.Item(Place(n, LatLon(lat, -96.0)), m)
    @Test fun parsesTakeoutDates() { assertEquals(1620000000000L, Added126.parse("2021-05-03T00:00:00Z")); assertEquals(0L, Added126.parse(null)); assertEquals(0L, Added126.parse("junk")) }
    @Test fun geoJsonCarriesSavedDate() {
        val g = """{"type":"FeatureCollection","features":[{"geometry":{"coordinates":[-96.8,32.7]},"properties":{"date":"2021-05-03T00:00:00Z","location":{"name":"Estes"}}},{"geometry":{"coordinates":[-96.7,32.6]},"properties":{"location":{"name":"Zed"}}}]}"""
        val p = TakeoutImport.geo(g).items; assertEquals(1620000000000L, p[0].savedMs); assertEquals(0L, p[1].savedMs) }
    @Test fun legacyImportsLoseImportTimeOthersKeep() {
        val m = Places123.decodeMeta("a\t5\tIMPORTED\nb\t7\tPERSONAL\nc\t9\tIMPORTED\t3")
        assertEquals(0L, m["a"]!!.addedMs); assertEquals(7L, m["b"]!!.addedMs); assertEquals(9L, m["c"]!!.addedMs); assertEquals(3L, m["c"]!!.savedMs) }
    @Test fun newestTiesBreakByOriginalDateThenName() {
        val l = listOf(it("303 Animal Clinic", 1.0, Places123.Meta(0, Places123.Src.IMPORTED, 0)), it("Zoo", 2.0, Places123.Meta(0, Places123.Src.IMPORTED, 50)),
            it("New", 3.0, Places123.Meta(100, Places123.Src.PERSONAL, 0)), it("A-1", 4.0, Places123.Meta(0, Places123.Src.IMPORTED, 0)))
        assertEquals(listOf("New", "Zoo", "303 Animal Clinic", "A-1"), Places123.order(l, Places123.Sort.NEWEST, null, false).map { it.p.name }) }
}
