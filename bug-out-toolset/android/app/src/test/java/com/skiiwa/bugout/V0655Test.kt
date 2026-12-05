package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.55: full-screen Settings, Da Vinci art batch, Panic wipe confirm. */
class V0655Test {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun settingsOrder() = assertEquals(listOf("Map & Routing", "Mesh", "Contacts", "Alerts", "Map", "Privacy", "Dev Options"), SettingsGroups.ORDER)   // 0.6.97 W3 baseline
    @Test fun settingsFilter() { assertTrue(SettingsGroups.matches("Mesh", "battery")); assertTrue(SettingsGroups.matches("Map", "home")); assertFalse(SettingsGroups.matches("Family", "battery"))
        assertTrue(SettingsGroups.matches("Alerts", "")); assertTrue(SettingsGroups.matches("Dev Options", "sim")) }
    @Test fun settingsIsFullScreenNotDrawer() { val m = src("MainActivity.kt")
        assertTrue(m.contains("Screen.SETTINGS -> {}")); assertTrue(m.contains("if (screen == Screen.SETTINGS && !showArt) BlockIn { SettingsPage("))
        assertTrue(m.contains("screen != Screen.MAP && screen != Screen.SETTINGS")); assertTrue(src("SettingsPage.kt").contains("item(key = \"h:\" + a.title)")) }
    @Test fun simsLiveInDebugSection() { val m = src("MainActivity.kt"); val dbg = m.substringAfter("SettingsSection(SettingsGroups.DEBUG,")
        assertTrue(dbg.contains("Sim final card")); assertFalse(m.substringBefore("SettingsSection(SettingsGroups.DEBUG,").contains("\"Sim final card\"")) }
    @Test fun everySettingStillPresent() { val m = src("MainActivity.kt")
        listOf("OfficialFeedSettings()", "AlertLogicSettings()", "LifeSafetySettings()", "CyberPrivacyRows()", "CyberAlertsRows {", "FakeGpsRow()", "CyberDevRows()", "RadiosSettingsBlock()", "PhotoShareSettings(top = true)", "PhotoShareSettings(top = false)",
            "Show route to MY PIN when idle", "Venue early warning", "KeysDev124(trafficKey)" /* vc124 */, "Low-battery mode", "Include pets in meet-up plans", "Set home from current GPS", "Saved area radius",
            "Radiation fallback, nuclear", "Spot time limit", "Semi profile").forEach { assertTrue(it, m.contains(it)) } }
    @Test fun panicArmAsksFirst() { val v = src("VaultUi.kt")
        assertTrue(v.contains("if (on) confirmArm = true")); assertFalse(v.contains("Switch(panicOn, { panicOn = it;")); assertTrue(PanicArm.BODY.contains("backup")) }
    @Test fun sheetTitleRow() { assertEquals("Hide ▾", SheetTitle.control(true)); assertEquals("Show ▴", SheetTitle.control(false))
        assertFalse(src("MainActivity.kt").contains("0xFF00E5FF")); assertTrue(src("MainActivity.kt").contains("onToggle = { sheetMin[Screen.INVENTORY] =")) }
    @Test fun homeDense() { assertEquals("11,038 places on the map · ready 1/4", HomeDense.numbers(11038, 1, 4)); assertFalse(src("MainActivity.kt").contains("Text(\"Open map\", fontSize = 14.sp)")) }
    @Test fun meshArt() { val m = src("MeshMapScreen.kt"); assertTrue(m.contains("MeshV6.chip(g.nodes.size, hiddenShown)")); assertEquals(2000L, MeshV6.COUNT_HOLD_MS)
        assertFalse(m.contains("background(if (nAct > 0) MeshMap.TrafficOut")); assertFalse(MeshV6.HELP.contains("not measured yet")) }
}
