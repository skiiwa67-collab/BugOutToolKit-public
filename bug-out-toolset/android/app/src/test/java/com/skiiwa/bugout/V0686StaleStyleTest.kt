package com.skiiwa.bugout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.86 crash: "Calling getSourceAs when a newer style is loading/has loaded" from the 1 Hz "me" dot loop after a theme switch. */
class V0686StaleStyleTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MapView.kt").readText()
    @Test fun meLoopGuardsStaleStyle() {
        assertTrue(m.contains("at != lastAt && s.isFullyLoaded) runCatching { s.getSourceAs<GeoJsonSource>(\"me\")"))
        assertFalse(m.contains("{ lastAt = at; s.getSourceAs<GeoJsonSource>(\"me\")"))
    }
}