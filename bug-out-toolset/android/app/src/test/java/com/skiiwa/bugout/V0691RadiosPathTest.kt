package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.91 batch 2 #1: every user-facing pointer to the radios settings says 'Settings › Mesh › Radios'. Strings/comments only. */
class V0691RadiosPathTest {
    private val NEW = "Settings › Mesh › Radios"
    private fun tree(d: String) = File(d).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    @Test fun noOldPathLeftInSources() {
        val all = tree("src/main/java") + tree("../mesh/src/main/java")
        assertTrue(all.size > 50)
        val bad = all.filter { val t = it.readText(); t.contains("Settings › Radios") || t.contains("Settings > Radios") }.map { it.name }
        assertEquals(emptyList<String>(), bad) }
    @Test fun userStringsUseNewPath() {
        assertTrue(HomeStatus.ready(true, false, emptyList(), 0).any { it.second == "Mesh off: no phone-to-phone without cell ($NEW)" })
        assertTrue(HomeStatus.ready(true, true, emptyList(), 0).any { it.second == "Mesh on" })          // existing on-state unchanged
        assertTrue(ReachRule.banner("A", false).endsWith("(mesh is off; $NEW)"))
        assertEquals("NOT REACHED: A · no check-in yet", ReachRule.banner("A", true))                   // existing mesh-on text unchanged
        assertTrue(MeshV6.HELP.contains("Mesh on in $NEW on both phones"))
        val f = File("src/main/java/com/skiiwa/bugout")
        for ((n, s) in listOf("MeshRuntime.kt" to "Mesh is off ($NEW)", "MeshMapScreen.kt" to "$NEW › Show all devices", "MeshMapScreen.kt" to "$NEW › Keep transfer history",
                "RadioDiagUi.kt" to "Mesh is off ($NEW). Lanes", "MeshGraph.kt" to "Mesh on in $NEW on both phones"))
            assertTrue("$n: $s", File(f, n).readText().contains(s))
        assertTrue(File("../mesh/src/main/java/com/skiiwa/bugout/mesh/Transports.kt").readText().contains("\"LoRa is off ($NEW)\"")) }
}
