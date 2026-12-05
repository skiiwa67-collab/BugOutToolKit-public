package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class V0681ImportTest {
    private val geo = """{"type":"FeatureCollection","features":[
      {"geometry":{"coordinates":[-96.80,32.78]},"properties":{"location":{"name":"Depot"}}},
      {"geometry":{"coordinates":[-96.70,32.90]},"properties":{"location":{"name":"Home"}}},
      {"geometry":{"coordinates":[0,0]},"properties":{"location":{"name":"Null island"}}},
      {"geometry":{"coordinates":[200,32.9]},"properties":{"location":{"name":"Bad"}}}]}"""
    private fun zip(vararg e: Pair<String, ByteArray>) = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z -> e.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } } }.toByteArray()
    @Test fun flaggedOn() { assertTrue(TakeoutImport.ENABLED) }
    @Test fun geoJson() { val r = TakeoutImport.import(mapOf("Saved Places.json" to geo), emptyList()); assertNull(r.error); assertEquals(2, r.places.size); assertEquals(2, r.skipped) }
    @Test fun homeNeverAutoSet() { val r = TakeoutImport.import(mapOf("Saved Places.json" to geo), emptyList())
        assertTrue(TakeoutImport.toSave(r).none { it.name == "Home" }); assertEquals(listOf("Home"), TakeoutImport.needsConfirm(r).map { it.name }) }
    @Test fun depthCap() { val deep = "[".repeat(40) + "]".repeat(40); assertTrue(TakeoutImport.import(mapOf("Saved Places.json" to deep), emptyList()).error!!.contains("nested")) }
    @Test fun nanAndRange() { assertFalse(TakeoutImport.okLatLng(Double.NaN, 1.0)); assertFalse(TakeoutImport.okLatLng(1.0, Double.POSITIVE_INFINITY)); assertFalse(TakeoutImport.okLatLng(91.0, 0.5)); assertTrue(TakeoutImport.okLatLng(32.7, -96.8)) }
    @Test fun csv() { val t = "Title,Note,URL,Comment\n\"Truck stop, I-35\",\"=cmd\",\"https://www.google.com/maps/place/x/@32.5,-97.1,15z\",\n\"No coords\",,https://maps.google.com/?cid=1,\n"
        val (ps, skip) = TakeoutImport.fromCsv(t); assertEquals("Truck stop, I-35", ps[0].name); assertEquals("'=cmd", ps[0].note); assertEquals(1, skip) }
    @Test fun dedupe() { val r = TakeoutImport.import(mapOf("Saved Places.json" to geo), listOf(Place("Depot", LatLon(32.78, -96.80)))); assertEquals(1, r.dupes) }
    @Test fun sanitize() { assertEquals("ab", TakeoutImport.clean("a\u202Eb\u0007", 80)); assertEquals(80, TakeoutImport.clean("x".repeat(200), 80).length) }
    @Test fun zipRatioAndMemoryOnly() { val bomb = zip("Saved Places.json" to ByteArray(5_000_000) { 32 })
        assertTrue(runCatching { TakeoutImport.unzip(bomb) }.exceptionOrNull()!!.message!!.contains("ratio"))
        assertEquals(setOf("Takeout/Maps/Saved Places.json"), TakeoutImport.unzip(zip("Takeout/Maps/Saved Places.json" to geo.toByteArray(), "x.exe" to ByteArray(3))).keys) }
    @Test fun badInputIsMessage() { assertNotNull(TakeoutImport.import(mapOf("Saved Places.json" to "{\"features\":[{"), emptyList()).error) }
    @Test fun noNetworkNoCoordsInLogs() { val s = listOf("src/main/java/com/skiiwa/bugout/TakeoutImport.kt", "app/src/main/java/com/skiiwa/bugout/TakeoutImport.kt").map(::File).first { it.exists() }.readText()
        assertFalse(s.contains("java.net")); assertFalse(s.contains("Log.")); assertFalse(s.contains("FileOutputStream")); assertFalse(s.contains("takePersistableUriPermission"))
        assertTrue(TakeoutImport.Result(emptyList(), 1, 2).summary.matches(Regex("Imported \\d+ places · \\d+ duplicates · \\d+ skipped"))) }
}
