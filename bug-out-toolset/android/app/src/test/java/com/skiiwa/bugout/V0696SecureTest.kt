package com.skiiwa.bugout

import com.skiiwa.bugout.ShotPolicy.Kind
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.96 group 1: Sentinel's 0.6.94 shots-review fixes 1-4 and 5iii. */
class V0696SecureTest {
    private fun src(p: String) = File("src/$p").readText()
    private val log = mutableListOf<Boolean>(); private val rec: (Boolean) -> Unit = { log += it }
    @After fun reset() { PipFeed.inPip = false; listOf(SecureHold.PIP, SecureHold.VAULT, SecureHold.HISTORY).forEach { SecureHold.c.release(it) }
        ShotPolicy.setAllowed(false) {}; ShotPolicy.onScreen(Kind.OTHER) {} }

    /** Fix 4i: ShotPolicy.win is the only code that clears FLAG_SECURE (main, debug and release source sets). */
    @Test fun nothingOutsideShotPolicyClearsSecure() { val all = File("src").walkTopDown().filter { it.isFile && it.extension == "kt" && !it.path.contains("${File.separator}test") }.toList()
        assertTrue(all.size > 50)
        val bad = all.filter { f -> f.name != "ShotPolicy.kt" && f.readLines().any { it.contains("clearFlags") && it.contains("FLAG_SECURE") } }
        assertTrue("$bad", bad.isEmpty())
        val dbg = src("debug/java/com/skiiwa/bugout/PipHooks.kt"); assertFalse(dbg.contains("clearFlags")); assertFalse(dbg.contains("addFlags"))
        assertTrue(dbg.contains("SecureHold.reapply(w)")); assertTrue(dbg.contains("ShotPolicy.apply(a)")) }
    /** Fix 2 / 4ii: PiP with History (or Vault) on screen and no hold stays secure, switch on or off, gate shots on or off. */
    @Test fun pipOverHistoryWithoutHoldStaysSecure() {
        for (screen in listOf(Kind.HISTORY, Kind.VAULT)) for (allow in listOf(true, false)) for (gate in listOf(true, false))
            assertTrue("$screen allow=$allow gate=$gate", ShotPolicy.decide(allow, gate, inPip = true, screen = screen, held = false))
        ShotPolicy.setAllowed(true, rec); ShotPolicy.onScreen(Kind.HISTORY, rec); PipFeed.inPip = true; ShotPolicy.apply(rec)
        assertFalse(SecureHold.c.has(SecureHold.HISTORY)); assertEquals(true, log.last()) }
    @Test fun pipOfMapUnchanged() { assertFalse(ShotPolicy.decide(true, false, true, Kind.MAP, false)); assertTrue(ShotPolicy.decide(false, false, true, Kind.MAP, false))
        assertFalse("debug gate shots lift only PiP of the map", ShotPolicy.decide(false, true, true, Kind.MAP, false))
        assertTrue("a live hold always wins", ShotPolicy.decide(true, true, true, Kind.MAP, true))
        assertFalse("map itself was never secure", ShotPolicy.decide(false, false, false, Kind.MAP, false)) }
    /** Fix 3: debug History holds the flag like release. */
    @Test fun historyHoldInEveryBuild() { val h = src("main/java/com/skiiwa/bugout/HistoryUi.kt").substringAfter("fun SecureWindow()").substringBefore("@Composable")
        assertFalse(h.contains("BuildConfig.DEBUG")); assertTrue(h.contains("SecureHold.hold(act, SecureHold.HISTORY)")) }
    /** 5iii: the recovery words never reach IME learning or suggestions. */
    @Test fun recoveryFieldImeIsPrivate() { val k = RecoveryIme.KEYBOARD; assertEquals(false, k.autoCorrectEnabled)
        assertEquals(androidx.compose.ui.text.input.KeyboardType.Password, k.keyboardType)
        assertTrue(RecoveryIme.imeOptions(0) and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)
        assertTrue(RecoveryIme.inputType(0) and android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0)
        val v = src("main/java/com/skiiwa/bugout/VaultUi.kt"); val line = v.lines().first { it.contains("24 words, spaces between") }
        assertTrue(line.contains("RecoveryWordsInput {")); assertTrue(v.contains("keyboardOptions = RecoveryIme.KEYBOARD"))
        assertTrue(v.contains("outAttributes.imeOptions = RecoveryIme.imeOptions(outAttributes.imeOptions)")) }
}
