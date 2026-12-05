package com.skiiwa.bugout

import com.skiiwa.bugout.ShotPolicy.Kind
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.94 (Chris 8:05 AM, Sentinel GO-WITH-FIXES): Settings > Privacy "Allow screenshots"; ShotPolicy is the one FLAG_SECURE decision. */
class V0694ShotsTest {
    private fun src(p: String) = File("src/$p").readText()
    private fun main(f: String) = src("main/java/com/skiiwa/bugout/$f")
    private val log = mutableListOf<Boolean>(); private val rec: (Boolean) -> Unit = { log += it }
    @After fun reset() { PipFeed.inPip = false; listOf(SecureHold.PIP, SecureHold.VAULT, SecureHold.HISTORY).forEach { SecureHold.c.release(it) }
        ShotPolicy.setAllowed(false) {}; ShotPolicy.onScreen(Kind.OTHER) {} }

    @Test fun defaultOff() { assertFalse(ShotPolicy.allowed)
        assertTrue("PiP stays secure by default", ShotPolicy.secure(false, Kind.PIP, false))
        assertFalse("map baseline unchanged (not secure today)", ShotPolicy.secure(false, Kind.MAP, false)) }
    @Test fun missingOrCorruptMeansOff() { for (raw in listOf(null, "true", 1, "", "garbage", 1L, false)) assertFalse("$raw", ShotPolicy.parse(raw))
        assertTrue(ShotPolicy.parse(true)) }
    @Test fun mapWithSwitchOnClearsFlag() { ShotPolicy.setAllowed(true, rec); ShotPolicy.onScreen(Kind.MAP, rec); assertEquals(false, log.last())
        PipFeed.inPip = true; ShotPolicy.apply(rec); assertEquals("PiP of the map is allowed with the switch on", false, log.last()) }
    @Test fun vaultAndHistoryAlwaysSecure() { for (k in listOf(Kind.VAULT, Kind.HISTORY)) for (allow in listOf(true, false)) for (h in listOf(true, false))
        assertTrue("$k allow=$allow", ShotPolicy.secure(allow, k, h))
        for (k in Kind.values()) assertTrue("a live Vault/History hold wins over $k", ShotPolicy.secure(true, k, true)) }
    @Test fun mapToVaultSecureBeforeContent() { ShotPolicy.setAllowed(true, rec); ShotPolicy.onScreen(Kind.MAP, rec); assertEquals(false, log.last())
        ShotPolicy.onScreen(Kind.VAULT, rec)   // App() body, before VaultScreen() composes (its own hold comes later)
        assertEquals("secure the moment the screen kind changes", true, log.last()); assertFalse(SecureHold.c.has(SecureHold.VAULT))
        val m = main("MainActivity.kt"); val call = m.indexOf("ShotPolicy.onScreen(it, ShotPolicy.kindOf(screen))")
        assertTrue(call > 0 && call < m.indexOf("Screen.VAULT -> VaultScreen()") && call < m.indexOf("Screen.HISTORY -> HistoryScreen"))
        val line = m.lines().first { it.contains("ShotPolicy.onScreen(it") }; assertFalse("not deferred to an effect", line.contains("Effect"))
        assertEquals(Kind.VAULT, ShotPolicy.kindOf(Screen.VAULT)); assertEquals(Kind.HISTORY, ShotPolicy.kindOf(Screen.HISTORY))
        assertEquals(Kind.MAP, ShotPolicy.kindOf(Screen.MAP)); assertEquals(Kind.DRILL, ShotPolicy.kindOf(Screen.DRILL)); assertEquals(Kind.OTHER, ShotPolicy.kindOf(Screen.SETTINGS))
        assertTrue(Regex("Pip\\.resecure\\(this\\)").findAll(m).count() == 2 && m.contains("override fun onResume() { super.onResume(); GpsHub.appState = \"fg\"; Pip.resecure(this) }")) }
    @Test fun vaultAndHistoryDialogsSecure() { assertEquals(androidx.compose.ui.window.SecureFlagPolicy.SecureOn, ShotPolicy.SECURE_DIALOG.securePolicy)
        for ((f, n) in listOf("VaultUi.kt" to 3, "HistoryUi.kt" to 2)) { val s = main(f)
            assertEquals(f, n, Regex("AlertDialog\\(").findAll(s).count()); assertEquals(f, n, Regex("properties = ShotPolicy\\.SECURE_DIALOG").findAll(s).count())
            assertFalse(f, Regex("ModalBottomSheet|DropdownMenu\\(|Popup\\(|\\bDialog\\(").containsMatchIn(s)) }
        ShotPolicy.setAllowed(true, rec); ShotPolicy.onScreen(Kind.VAULT, rec); assertEquals(true, log.last()) }
    @Test fun pipFromVaultLocksAndStaysSecure() { ShotPolicy.setAllowed(true, rec); ShotPolicy.onScreen(Kind.VAULT, rec); SecureHold.c.hold(SecureHold.VAULT)
        PipFeed.inPip = true; SecureHold.c.hold(SecureHold.PIP); ShotPolicy.apply(rec); assertEquals(true, log.last())
        assertTrue(main("VaultUi.kt").contains("if (PipFeed.inPip) lock(")); assertTrue(main("VaultUi.kt").contains("setRecentsScreenshotEnabled(false)"))
        assertTrue(main("Pip.kt").contains("setAutoEnterEnabled(active && !SecureHold.sensitive)")) }
    @Test fun switchOffResecuresCurrentScreen() { ShotPolicy.setAllowed(true, rec); PipFeed.inPip = true; ShotPolicy.onScreen(Kind.MAP, rec); assertEquals(false, log.last())
        ShotPolicy.setAllowed(false, rec); assertEquals("takes effect at once", true, log.last()) }
    @Test fun onlySettingsCanChangeIt() { val all = File("src").walkTopDown().filter { it.isFile && it.extension == "kt" && !it.path.contains("test") }.toList()
        val writers = all.filter { val t = it.readText(); it.name != "ShotPolicy.kt" && (t.contains("setFromSettings(") || t.contains("setAllowed(") || t.contains("\"allowScreenshots\"")) }
        assertTrue("$writers", writers.isEmpty())
        val p = main("ShotPolicy.kt"); for (bad in listOf("Intent", "getStringExtra", "BuildConfig", "ShotOverride", "RemoteConfig", "Uri")) assertFalse(bad, p.contains(bad))
        assertEquals("only AllowScreenshotsRow calls setFromSettings", 2, Regex("setFromSettings\\(").findAll(p).count())
        assertTrue(main("MainActivity.kt").contains("AllowScreenshotsRow()")); assertTrue(main("Pip.kt").contains("ShotPolicy.apply(a)"))
        assertFalse(main("Pip.kt").contains("clearFlags")); assertFalse(main("SecureHold.kt").contains("clearFlags"))
        assertTrue(src("release/java/com/skiiwa/bugout/PipHooks.kt").contains("allowShots: Boolean get() = false")) }
    @Test fun version() { val g = File("build.gradle.kts").readText(); assertTrue(g.contains("versionCode = 143") && g.contains("versionName = \"0.6.97\"")) }
}
