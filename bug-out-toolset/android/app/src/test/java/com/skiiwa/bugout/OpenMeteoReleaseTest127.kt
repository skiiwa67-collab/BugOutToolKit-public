package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Saxon E-3: Open-Meteo is not wired in release. No Open-Meteo endpoint exists anywhere in main sources,
 *  and the only switch is gated on BuildConfig.DEBUG (false in release) and defaults off. */
class OpenMeteoReleaseTest127 {
    private val main = File("src/main/java")
    @Test fun noOpenMeteoEndpointInMain() {
        val hits = main.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("api.open-meteo", true) || it.readText().contains("open-meteo.com/v", true) }.map { it.name }.toList()
        assertEquals(emptyList<String>(), hits)
    }
    @Test fun switchIsDebugOnlyAndOff() {
        val src = File(main, "com/skiiwa/bugout/Weather127.kt").readText()
        assertTrue(src.contains("val openMeteo: Boolean get() = BuildConfig.DEBUG && devOpenMeteo"))
        assertTrue(src.contains("var devOpenMeteo = false"))
        assertFalse(Weather127.openMeteo)
        // the only use is the credit label; no fetch path reads openMeteo
        val uses = main.walkTopDown().filter { it.isFile && it.extension == "kt" }.sumOf { Regex("""Weather127\.openMeteo|\bopenMeteo\b""").findAll(it.readText()).count() }
        assertEquals(2, uses)   // declaration + credit label
    }
}
