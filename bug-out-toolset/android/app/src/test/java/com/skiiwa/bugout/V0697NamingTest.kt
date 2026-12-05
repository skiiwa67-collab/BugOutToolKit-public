package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 naming: the app is BugOutToolKit everywhere a user reads it; package and identifiers unchanged.
 *  MF1 (Saxon gate b1): no user-visible "BugOut" / "Bug-Out" that is not followed by ToolKit. */
class V0697NamingTest {
    private val main = File("src/main")
    @Test fun appNameIsOneStringResource() {
        assertTrue(File(main, "res/values/strings.xml").readText().contains("<string name=\"app_name\">BugOutToolKit</string>"))
        val m = File(main, "AndroidManifest.xml").readText()
        assertTrue(m.contains("<application android:label=\"@string/app_name\""))
        assertTrue(File("build.gradle.kts").readText().contains("applicationId = \"com.skiiwa.bugout\""))   // identifiers unchanged
    }
    @Test fun noOldNameInUserFacingSource() {
        main.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }.forEach { f ->
            assertFalse(f.path, f.readText().contains("Bug-Out Toolset")) }
    }

    companion object {
        /** A word "BugOut" or "Bug-Out" that is not the start of "BugOutToolKit". Tags like BugOutCam never match (no word end). */
        val OLD = Regex("""\bBug-?Out\b(?!ToolKit)""")
        private val LIT = Regex(""""(?:[^"\\\n]|\\.)*"""")
        private val LOG_TAG = Regex("""\b(?:B?Log)\.[a-z]\(\s*"BugOut"""")
        /** Strip comments and the allowed non-user strings (log tag "BugOut", X-BugOut-* HTTP headers), then return offending literals. */
        fun offenders(src: String): List<String> {
            val noBlock = src.replace(Regex("""/\*[\s\S]*?\*/"""), " ")
            val noLine = noBlock.lines().joinToString("\n") { l -> val i = lineComment(l); if (i < 0) l else l.substring(0, i) }
            val noTags = noLine.replace(LOG_TAG, "Log.x(\"\"")
            return LIT.findAll(noTags).map { it.value }.filter { !it.startsWith("\"X-BugOut-") && OLD.containsMatchIn(it) }.toList()
        }
        /** Index of a // that is outside a string literal, or -1. */
        private fun lineComment(l: String): Int { var q = false; var i = 0
            while (i < l.length) { val c = l[i]
                if (q && c == '\\') { i += 2; continue }
                if (c == '"') q = !q else if (!q && c == '/' && i + 1 < l.length && l[i + 1] == '/') return i
                i++ }
            return -1 }
    }

    @Test fun noShortOldNameInUserVisibleStrings() {
        val bad = main.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .flatMap { f -> offenders(f.readText()).map { "${f.name}: $it" } }.toList()
        assertTrue("user-visible BugOut/Bug-Out not followed by ToolKit:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
    @Test fun noShortOldNameInStringResources() {
        main.walkTopDown().filter { it.isFile && it.extension == "xml" && it.parentFile.name.startsWith("values") }.forEach { f ->
            Regex("""<string[^>]*>([^<]*)</string>""").findAll(f.readText()).forEach { m ->
                assertFalse("${f.name}: ${m.value}", OLD.containsMatchIn(m.groupValues[1])) } }
    }
    @Test fun scannerCatchesAndAllows() {
        assertEquals(1, offenders("val a = \"Bug-Out v1\"").size)
        assertEquals(1, offenders("val a = \"BugOut peer\"").size)
        assertEquals(1, offenders("val a = \"\\u00B7 BugOut\"").size)
        assertEquals(0, offenders("val a = \"BugOutToolKit peers\"").size)
        assertEquals(0, offenders("BLog.i(\"BugOut\") { \"x\" }; android.util.Log.w(\"BugOut\", \"y\")").size)
        assertEquals(0, offenders("val h = \"X-BugOut-Cell\"; BLog.i(\"BugOutCam\") { \"z\" }").size)
        assertEquals(0, offenders("// \"BugOut phone\" in a comment\n/* \"Bug-Out\" */").size)
    }
    @Test fun fixedStringsSayBugOutToolKit() {
        assertEquals("BugOutToolKit peer", DevType.BUGOUT.tag)
        assertEquals("BugOutToolKit", MapFilter.BUGOUT.label)
        assertEquals("BugOutToolKit peers", RadioType.BUGOUT_PEER.label)
        assertTrue(File(main, "java/com/skiiwa/bugout/MeshRuntime.kt").readText().contains("Apps > BugOutToolKit > Permissions"))
        assertTrue(MeshSend.QUEUED_NO_PEERS.contains("no BugOutToolKit phone nearby"))
    }
}
