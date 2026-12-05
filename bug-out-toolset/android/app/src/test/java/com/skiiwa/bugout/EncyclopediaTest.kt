package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class EncyclopediaTest {
    private val book by lazy { Encyclopedia.parse(java.io.File("src/main/assets/" + Encyclopedia.ASSET).readText()) }

    @Test fun enabledInEveryPowerMode() {
        Tunables.LowMode.values().forEach { m -> listOf(true, false).forEach { low -> assertTrue("$m/$low", Encyclopedia.enabled(m, low)) } }
    }
    @Test fun jsonAllPresent() {
        assertEquals(Encyclopedia.SCHEMA, book.schema)
        assertEquals(Encyclopedia.IDS.toSet(), book.entries.map { it.id }.toSet())
        assertEquals(14, book.entries.size)
        assertTrue(book.disclaimer.contains("Follow official orders first"))
        IncidentType.values().forEach { t -> assertNotNull("entry for $t", book.entry(t.encId)) }
        book.entries.forEach { e ->
            assertTrue(e.title.isNotBlank())
            if (e.pending) assertTrue(e.id, e.steps.isEmpty()) else assertTrue("${e.id} has 3-5 steps", e.steps.size in 3..5)
            e.steps.forEach { s ->
                val src = book.sources[s.source]; assertNotNull("${e.id}: source ${s.source}", src)
                if (s.source == "team-guidance") { assertEquals("riot", e.id); assertTrue(s.text.contains("Team guidance")) } else {
                assertTrue(src!!.org.startsWith("CDC") || src.org.startsWith("Ready.gov") || src.org.startsWith("NWS"))
                assertTrue(src.url.startsWith("https://www.cdc.gov/") || src.url.startsWith("https://www.ready.gov/") || src.url.startsWith("https://www.weather.gov/")) }
                assertNull("diagrams not approved yet", s.diagram)
            } }
    }
    @Test fun hazardBranches() {
        val rad = book.entry("radiation")!!.steps.joinToString(" ").lowercase()
        assertTrue(rad.contains("basement or the middle of the building")); assertFalse(rad.contains("ditch"))
        val chem = book.entry("chemical_leak")!!.steps.joinToString(" ").lowercase()
        assertTrue(chem.contains("upwind")); assertTrue(chem.contains("highest")); assertFalse(chem.contains("basement")); assertTrue(chem.contains("unknown chemical"))
        val fire = book.entry("wildfire")!!.steps
        assertTrue(fire.filter { it.text.contains("crawl low") }.all { it.text.startsWith("Only inside a burning building") })
        assertEquals("RADIATION", book.entry("radiation")!!.hazardClass); assertEquals("HEAVY_GAS", book.entry("chemical_leak")!!.hazardClass)
    }
    @Test fun noRawUnitsInContent() {
        val bad = Regex("\\d\\s?(mi|miles?|km|ft|feet|mph|km/h|meters?)\\b")
        book.entries.flatMap { it.steps }.forEach { assertFalse(it.text, bad.containsMatchIn(it.text)) }
    }
}
