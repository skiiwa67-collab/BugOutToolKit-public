package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 W3 History (6g-b §3 + gate 0bd70523 N3): not on More, no ↺, REACH via ◫, Privacy holds the only route + Clear row inside the secure view. */
class V0697HistoryPlacementTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    private val priv = m.substringAfter("SettingsSection(SettingsGroups.PRIVACY").substringBefore("SettingsSection(SettingsGroups.DEBUG")

    @Test fun moreSheetHasNoHistory() {
        assertTrue(Contacts126.sections(TabFit95.FOUR).flatMap { it.rows }.none { it.second == Screen.HISTORY })   // vc126b: More sheet gone; Contacts has no History
        assertFalse(File("src/main/java/com/skiiwa/bugout/Declutter.kt").readText().contains("↺")); assertEquals("", Declutter.tabIcon(Screen.HISTORY))
    }
    @Test fun reachHistoryLayersThemesViaRightStack() { val r = NavBaseline.REACH
        assertEquals(NavBaseline.Spot(NavBaseline.Where.RIGHT_STACK, 2), r["history"]); assertEquals(NavBaseline.Spot(NavBaseline.Where.RIGHT_STACK, 1), r["layers"])
        assertEquals(NavBaseline.Spot(NavBaseline.Where.RIGHT_STACK, 2), r["themes"]) }
    @Test fun privacyHasOneRouteAndOneClearRow() {
        assertEquals(2, Regex("screen = Screen\\.HISTORY").findAll(priv).count())
        assertTrue(priv.contains("FilterChip(false, { HistoryIntent.clear = true; screen = Screen.HISTORY }, { Text(HistoryText.CLEAR_ROW")); assertEquals("Clear history", HistoryText.CLEAR_ROW)
        // outside Privacy nobody routes to History (Wire86 search:historyOn is a later, optional item)
        val elsewhere = m.replace(priv, ""); assertFalse(elsewhere.contains("screen = Screen.HISTORY"))
        assertTrue(SettingsGroups.KEYWORDS[SettingsGroups.PRIVACY]!!.contains("travel history clear history"))
    }
    @Test fun clearIntentOpensTheSecureDialogOnce() {
        HistoryIntent.clear = true; assertTrue(HistoryIntent.take()); assertFalse(HistoryIntent.take())
        val h = File("src/main/java/com/skiiwa/bugout/HistoryUi.kt").readText()
        assertTrue(h.contains("var clearOpen by remember { mutableStateOf(HistoryIntent.take()) }"))
        assertTrue(h.substringAfter("if (clearOpen)").contains("properties = ShotPolicy.SECURE_DIALOG"))
        assertTrue(h.indexOf("SecureWindow()") < h.indexOf("HistoryIntent.take()"))   // H7: dialog lives in the secure History window
    }
}
