package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc126b Step 0 (Da Vinci b7045b14, Saxon 9a4cb7b9) replaces the 0.6.97 W3 M5 More sheet checks: More is gone, Contacts takes the slot. */
class V0697MoreSheetTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    private val all = File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText() }

    @Test fun s3NoMoreSheet() { for (k in listOf("moreTabs", "moreOpen", "more:sheet", "more:dev", "Tab(\"☰\"")) assertFalse(k, all.contains(k)) }
    @Test fun contactsSections() { assertEquals(listOf("FAMILY", "PEOPLE", "GEAR"), Contacts126.sections(TabFit95.FIVE).map { it.header })
        assertEquals(listOf("FAMILY", "PEOPLE", "GROUP", "GEAR"), Contacts126.sections(TabFit95.FOUR).map { it.header })
        assertTrue(m.contains("Tab(Contacts126.ICON, Contacts126.LABEL")) }
    @Test fun devToolsDebugOnly() { assertTrue(m.contains("if (BuildConfig.DEBUG) DevCard139(DevCard139.DRILLS) { DevTools126(drillMode"))
        assertTrue(m.contains("SettingsSection(SettingsGroups.DEBUG, \"Debug build only\")"))
        SettingsNav.next = Area.Debug.route; val r = SettingsNav.take(); assertTrue(r is SettingsRoute.Sub && r.area == Area.Debug) }
    /** N-2 / S.12: the drill banner's Stop drill is not debug-gated, so release always has an exit. */
    @Test fun stopDrillInRelease() { val l = m.lines().first { it.contains("Text(\"Stop drill\"") }; assertFalse(l.contains("BuildConfig")); assertTrue(l.contains("drillMode = false"))
        val b = m.lines().first { it.contains("testTag(\"drillBanner\")") }; assertTrue(b.trim().startsWith("if (drillMode) Row(")) }
    @Test fun s11DocumentsOneHome() { assertTrue(m.contains("DocsRow126 { screen = Screen.VAULT }")); assertFalse(m.contains("DropdownMenuItem({ Text(\"Documents\") }")) }
    @Test fun n3FamilyAliasKept() = assertEquals("settings/family", Area.Family.route)
}
