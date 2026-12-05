package com.skiiwa.bugout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 W2: Search "Use current location" shows 📍 (closes Search, opens Places); no ◎ is left anywhere in the app source, code or comments. */
class V0697NoTargetGlyphTest {
    @Test fun noTargetGlyphInMainSource() {
        File("src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml", "json") }.forEach { f -> assertFalse(f.path, f.readText().contains("◎")) }
    }
    @Test fun searchCurrentLocationShowsPinAndOpensPlaces() {
        val w = File("src/main/java/com/skiiwa/bugout/Wire86.kt").readText(); val i = w.indexOf(".testTag(\"search:here\")"); assertTrue(i > 0)
        val row = w.substring(i, w.indexOf("\n", i))
        assertTrue(row.contains("Text(\"📍\"")); assertFalse(row.contains("◎"))
        assertTrue(w.contains("Box(Modifier.size(48.dp).clickable { Wire86.open = null; hooks.onRecenter() }.testTag(\"search:here\")"))   // vc115 S1: close Search, recenter like the rose
        assertTrue(w.contains("val go = { Wire86.open = null; onPlaces()"))
    }
}
