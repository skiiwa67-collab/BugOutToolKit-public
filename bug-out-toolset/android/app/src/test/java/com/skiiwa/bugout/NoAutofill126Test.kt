package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc126c: Autofill off on every search field, and copy/paste/selection/text toolbar still intact. */
class NoAutofill126Test {
    private val src = File("src/main/java/com/skiiwa/bugout")
    private fun read(n: String) = File(src, n).readText()

    @Test fun everySearchFieldOptsOutOfAutofill() {
        mapOf("PlacesList123.kt" to "places123:find", "SettingsPage.kt" to "settings:filter", "Wire86.kt" to "search:field", "HistoryUi.kt" to "hist:search")
            .forEach { (f, tag) -> assertTrue("$f $tag", read(f).contains("testTag(\"$tag\").noAutofill126()")) }
    }
    @Test fun helperOnlySetsAutofillDataType() {
        val h = read("NoAutofill126.kt").lines().filter { it.trimStart().startsWith("fun ") }
        assertEquals(listOf("fun Modifier.noAutofill126(): Modifier = this.semantics { contentDataType = ContentDataType.None }"), h)
    }
    /** Paste check: nothing in the app swaps or blanks the text toolbar, disables selection, or makes a search field read-only. */
    @Test fun pasteAndSelectionStillWork() {
        val all = src.listFiles()!!.filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText() }
        listOf("LocalTextToolbar", "DisableSelection", "LocalTextSelectionColors provides", "readOnly = true", "contextMenu", "TextToolbarStatus")
            .forEach { assertFalse(it, all.contains(it)) }
    }
}
