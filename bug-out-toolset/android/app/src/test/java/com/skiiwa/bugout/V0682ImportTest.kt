package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 0.6.82 importer ON + Import screen + pin edit (Sentinel guard tests). */
class V0682ImportTest {
    private fun zip(vararg e: Pair<String, ByteArray>) = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z -> e.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } } }.toByteArray()
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    private fun feat(n: Int) = (0 until n).joinToString(",", "{\"features\":[", "]}") { "{\"geometry\":{\"coordinates\":[-96.${1000 + it},32.5]},\"properties\":{\"location\":{\"name\":\"P$it\"}}}" }

    @Test fun readStopsAt20Mb() { val big = object : java.io.InputStream() { var n = 0L; override fun read() = if (n++ < 30_000_000) 1 else -1
            override fun read(b: ByteArray, o: Int, l: Int): Int { if (n > 30_000_000) return -1; n += l; return l } }
        assertTrue(runCatching { ImportUi.readCapped(big) }.exceptionOrNull()!!.message!!.contains("20 MB"))
        assertEquals(5, ImportUi.readCapped(ByteArray(5).inputStream()).size) }
    @Test fun placeCap() { val r = TakeoutImport.import(mapOf("Saved Places.json" to feat(TakeoutImport.MAX_PLACES + 1)), emptyList()); assertTrue(r.error!!.contains("Too many")) }
    @Test fun zipEntryCount() { val z = zip(*Array(TakeoutImport.MAX_ZIP_ENTRIES + 1) { "f$it.txt" to ByteArray(1) })
        assertTrue(runCatching { TakeoutImport.unzip(z) }.exceptionOrNull()!!.message!!.contains("too many files")) }
    @Test fun zipTotalSize() { val rnd = java.util.Random(1); val part = { ByteArray(8_000_000).also { a -> rnd.nextBytes(a); java.util.Arrays.fill(a, 4_000_000, a.size, 32) } }
        val z = zip("a.csv" to part(), "b.csv" to part(), "c.csv" to part()); assertTrue(z.size < TakeoutImport.MAX_BYTES)
        assertTrue(runCatching { TakeoutImport.unzip(z) }.exceptionOrNull()!!.message!!.contains("unpacks too big")) }
    @Test fun workNeverAutoSet() { val g = """{"features":[{"geometry":{"coordinates":[-96.7,32.9]},"properties":{"location":{"name":"WORK"}}}]}"""
        val r = TakeoutImport.import(mapOf("Saved Places.json" to g), emptyList()); assertTrue(TakeoutImport.toSave(r).isEmpty()); assertEquals(1, TakeoutImport.needsConfirm(r).size)
        assertTrue(ImportUi.merged(emptyList(), r).none { it.name.equals(Places.WORK, true) })
        val ui = src("TakeoutImportUi.kt"); assertTrue(ui.contains("Use as Home?")); assertTrue(ui.contains("var hw by remember { mutableStateOf(false) }")) }
    @Test fun noNetworkInImporter() { for (f in listOf("TakeoutImport.kt", "TakeoutImportUi.kt")) { val s = src(f)
        assertFalse(f, s.contains("java.net")); assertFalse(f, s.contains("HttpURLConnection")); assertFalse(f, s.contains("okhttp")); assertFalse(f, s.contains("Log.")) } }
    @Test fun offMainThread() { assertTrue(src("TakeoutImportUi.kt").contains("withContext(Dispatchers.IO)")) }
    @Test fun csvNamesKeepSign() { val (ps, _) = TakeoutImport.fromCsv("Title,Note,URL\n+Depot,-x,\"https://maps.google.com/@32.5,-97.1,15z\"\n-40 Lot,,\"https://maps.google.com/@32.6,-97.1,15z\"\n")
        assertEquals(listOf("+Depot", "-40 Lot"), ps.map { it.name }); assertEquals("'-x", ps[0].note) }
    // ---- pin edit ----
    @Test fun pinEditOn() { assertTrue(PinEdit.ENABLED); assertEquals(60, PinEdit.NAME_MAX); assertEquals(1000, PinEdit.NOTE_MAX); assertEquals("Name can't be blank", PinEdit.nameError(" ")) }
    @Test fun noteRoundTrip() { val p = Place("Dock 4", LatLon(32.5, -97.1), "Gate 1234\ttab\\slash" + System.lineSeparator() + "line2")
        val back = Places.decode(Places.encode(listOf(p))).single(); assertEquals(p.note.replace("\r", ""), back.note); assertEquals(p.name, back.name)
        assertEquals("", Places.decode("A\t1.0\t2.0").single().note) }
    @Test fun renameKeepsSpot() { val p = Place("A", LatLon(1.0, 2.0)); val r = PinEdit.apply(listOf(p), p, "B", "n"); assertEquals(listOf(Place("B", LatLon(1.0, 2.0), "n")), r) }
    @Test fun notesNeverInMesh() { File(listOf("src/main/java/com/skiiwa/bugout", "app/src/main/java/com/skiiwa/bugout").first { File(it).exists() }).listFiles()!!
        .filter { it.name.startsWith("Mesh") || it.name.startsWith("Family") || it.name.startsWith("Group") }.forEach { assertFalse(it.name, it.readText().contains(".note")) } }
}

class V0682MetaSpTest {
    @Test fun metaOnlyInApprovedSpots() { val used = File(listOf("src/main/java", "app/src/main/java").first { File(it).exists() }).walkTopDown().filter { it.extension == "kt" }
            .filter { it.readText().contains("fontSize = PinEdit.META_SP") }.map { it.name }.toSet()
        // vc123 (2/4): the note preview moved from the old MainActivity rows into the compact PlacesList123 line 2 (16 sp, v1 row spec)
        assertEquals(setOf("PinEdit.kt", "Vc136.kt"), used) }
}
