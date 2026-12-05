package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.89 #8: hazmat strings match v1.2 (gate 0.6.88 #15). */
class V0689HazmatTest {
    private val gone = listOf("Avoids tunnels and roads marked hazmat-restricted", "Hazmat routing uses map data that may be incomplete", "Hazmat restrictions not verified for this route")
    @Test fun removedStringsAbsentFromAllSources() { listOf("main", "debug", "release").flatMap { File("src/$it").walkTopDown().toList() }.filter { it.isFile && it.extension in setOf("kt", "xml") }.forEach { f -> val t = f.readText()
        gone.forEach { assertFalse("${f.path} still has: $it", t.contains(it)) } } }
    @Test fun chipReadsHazmatLoad() { assertEquals("◆ Hazmat load", Hazmat.CHIP); assertEquals("◆ Hazmat load", Hazmat.NAV_CHIP) }
    @Test fun notVerifiedShowsOnlyTheOneCardLine() { val t = Hazmat.Trip("t", on = true)
        assertEquals(emptyList<String>(), Hazmat.caveats(Hazmat.State.NOT_VERIFIED, t, false))
        assertEquals(emptyList<String>(), Hazmat.caveats(Hazmat.State.VERIFIED, t, false))
        assertEquals("⚠ Hazmat restrictions not checked · follow posted signs", Hazmat.cardLine(Hazmat.State.NOT_VERIFIED))
        assertTrue(Hazmat.ALL_TEXT.none { Hazmat.banned(it) || it.startsWith("Avoids") }) }
}
