package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 batch 1 item 5 / H7 (e6f §5.4): the Privacy chip opens Screen.HISTORY; HISTORY stays ALWAYS_SECURE; the HistoryScreen SecureWindow holds. */
class V0697HistoryH7Test {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()

    @Test fun privacyChipOpensHistory() {
        val m = src("MainActivity.kt")
        val priv = m.substringAfter("SettingsSection(SettingsGroups.PRIVACY").substringBefore("SettingsSection(SettingsGroups.DEBUG")
        assertTrue(priv.contains("FilterChip(false, { screen = Screen.HISTORY }, { Text(HistoryText.PRIVACY_CHIP"))
        assertTrue(priv.contains("testTag(\"privacy:history\")")); assertTrue(priv.contains("heightIn(min = 48.dp)"))
        assertEquals("Travel history ›", HistoryText.PRIVACY_CHIP)
        assertFalse(priv.substringBefore("PRIVACY_CHIP").contains("BuildConfig.DEBUG"))
        assertTrue(m.contains("Screen.HISTORY -> HistoryScreen {"))
    }
    @Test fun historyAlwaysSecure() {
        assertTrue(ShotPolicy.Kind.HISTORY in ShotPolicy.ALWAYS_SECURE)
        assertEquals(ShotPolicy.Kind.HISTORY, ShotPolicy.kindOf(Screen.HISTORY))
    }
    @Test fun secureWindowHolds() {
        val h = src("HistoryUi.kt")
        assertTrue(h.substringAfter("@Composable fun HistoryScreen(").substringBefore("\n    val ").contains("SecureWindow()"))
        val sw = h.substringAfter("@Composable fun SecureWindow()").substringBefore("@Composable")
        assertTrue(sw.contains("SecureHold.hold(act, SecureHold.HISTORY)")); assertTrue(sw.contains("onDispose { SecureHold.release(act, SecureHold.HISTORY) }"))
        assertFalse(sw.contains("BuildConfig.DEBUG")); assertFalse(sw.contains("ShotOverride"))
    }
}
