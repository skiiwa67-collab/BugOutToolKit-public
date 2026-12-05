package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Layers126Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun cycles() { val M = LayersSheet.MapType.values(); var t = M[0]; val seen = (0 until M.size).map { t.also { t = Layers126.next(it) } }
        assertEquals(M.toList(), seen); assertEquals(M[0], t); assertEquals("Default", M[0].label) }
    @Test fun oneRowMapTypeAndDividers() { val s = src("LayersSheet.kt")
        assertTrue(s.contains("MapTypeCycle126(type, k, txt, onType)")); assertFalse(s.contains("MapType.values().forEach")); assertTrue(Regex("Div126\\(k\\)").findAll(s).count() >= 2)   /* vc130: no divider between brightness and theme */ }
    @Test fun brightnessOneRow() { val b = src("Brightness118.kt"); assertFalse(b.contains("Text(Brightness.LABEL")); assertFalse(b.contains("testTag(\"brightness:value\")"))   /* vc130 §4: duplicate Auto value dropped */ }
}
