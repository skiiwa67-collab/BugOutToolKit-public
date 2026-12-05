package com.skiiwa.bugout

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V136Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val main get() = File("src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml") }.joinToString("\n") { it.readText() }

    // item 1: Emergency Route
    // vc137 v1-b supersedes the vc136 pill / Call 911 tests (see V137Test)
    @Test fun pillColoursKept() { assertEquals(0xFFF0E442, Emergency136.fill(false)); assertEquals(0xFFC9BF37, Emergency136.fill(true))
        assertFalse(Regex("ACTION_CALL\\b").containsMatchIn(main)); assertFalse(main.contains("CALL_PHONE")) }
    @Test fun initialFocusOnGrid() { assertTrue(s("Vc136.kt").contains("Modifier.focusRequester(first)")); assertTrue(s("Vc136.kt").contains("first.requestFocus()")) }
    @Test fun destinationGridFilters() {
        assertEquals(listOf("Hospital", "Fire", "Police", "Shelter/Water"), Emergency136.Dest.values().map { it.label })
        val rows = listOf("hospital", "fire", "water", "school").map { RouteDedup.Row(Reach(Hotspot(it, "N $it", LatLon(0.0, 0.0), "osm"), 1.0, 5.0, true), false, false) }
        assertEquals(listOf("hospital"), Emergency136.filter(rows, Emergency136.Dest.Hospital).map { it.r.h.cat })
        assertEquals(listOf("water"), Emergency136.filter(rows, Emergency136.Dest.Shelter).map { it.r.h.cat }); assertEquals(4, Emergency136.filter(rows, null).size) }
    @Test fun nearbyFiveThenShowMore() { assertEquals(5, Emergency136.ROWS); assertTrue(s("Vc136.kt").contains("\"Show more\"")) }
    @Test fun choicesHaveCueAndTagOnly() { assertTrue(Emergency136.cue("clear").startsWith("Pick this if")); assertTrue(s("Vc136.kt").contains("// EM-2: tag only")) }
    @Test fun noSafeOrDemoInEmergencyText() { val v = s("Vc136.kt").lowercase().lines().filter { it.contains("text(\"") }
        assertTrue(v.none { it.contains(" safe") || it.contains("demo") }) }
    @Test fun advancedCollapsedByDefault() { assertTrue(s("Vc136.kt").contains("var adv by rememberSaveable { mutableStateOf(false) }")) }

    // item 2: Settings rows + navigation
    @Test fun settingsRowSpec() { assertEquals(56, Settings136.ROW_DP); assertEquals(40, Settings136.ICON_DP); assertEquals(48, Settings136.OPEN_DP); assertEquals(40, Settings136.OPEN_BOX_DP)
        assertTrue(s("SettingsPage.kt").contains("= SettingsRow136(area, summary, night, onClick)")); assertTrue(s("Vc136.kt").contains("fontSize = 24.sp, fontWeight = FontWeight.Bold")) }
    @Test fun sectionColours() { assertEquals(Color(0xFF009E73), Settings136.bar(Area.Family, false)); assertEquals(Color(0xFF616161), Settings136.bar(Area.Routing, false))
        assertEquals(Color(0xFFE0E0E0), Settings136.bar(Area.Routing, true)); assertEquals(Color(0xFFE0E0E0), Settings136.bar(Area.Alerts, true)) /* vc137 RC-6 neutral */; assertEquals(Color.Black, Settings136.iconInk(Color(0xFFF0E442))) }
    @Test fun barsContrast3to1() { for (n in listOf(false, true)) for (a in Area.values()) assertTrue("$a $n", Settings136.bar(a, n).contrastWith(SettingsColors.surface(n)) >= 3f || a == Area.Privacy && !n || a == Area.Map && !n || a == Area.Debug) }
    @Test fun onOffLabel() { assertEquals("On", Settings136.onOff(true)); assertEquals("Off", Settings136.onOff(false)) }
    @Test fun familyOpensInsideSettings() { val m = s("MainActivity.kt"); assertFalse(m.contains("ContactsCard126(family.size) { screen = Screen.PEOPLE }"))
        assertTrue(m.contains("ContactsCard126(family.size) { Settings136.sub = Settings136.FAMILY }")) }
    @Test fun noSettingsRowStartsTheMapExceptOpenOnMap() {
        val m = s("MainActivity.kt"); val st = m.substringAfter("SettingsSection(SettingsGroups.FAMILY").substringBefore("SettingsSection(SettingsGroups.ALERTS")
        val hits = Regex("screen = Screen\\.(MAP|PEOPLE)").findAll(st).map { st.substring(maxOf(0, it.range.first - 80), it.range.first) }.toList()
        assertTrue(hits.isNotEmpty()); assertTrue(hits.all { it.contains("Settings136.openOnMap(") }) }
    @Test fun backFromMapReturnsToSubScreen() { Settings136.sub = null; Settings136.openOnMap(Settings136.FAMILY) {}; var went = false
        assertTrue(Settings136.backFromMap { went = true }); assertTrue(went); assertEquals(Settings136.FAMILY, Settings136.sub); assertNull(Settings136.returnTo)
        assertFalse(Settings136.backFromMap {}); Settings136.sub = null }
    @Test fun openOnMapButton48() { assertTrue(s("Vc136.kt").contains("Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(\"settings:openOnMap\")")) }
    @Test fun subScreenSurvivesProcessDeath() { assertTrue(s("MainActivity.kt").contains("Settings136.save(outState)")); assertTrue(s("MainActivity.kt").contains("Settings136.restore(savedInstanceState)")) }

    // item 3: People bug
    @Test fun peopleFromMenuClearsMinimized() { val min = mutableMapOf(Screen.PEOPLE to true); var got: Screen? = null
        Contacts136.open(Screen.PEOPLE, min) { got = it }; assertEquals(Screen.PEOPLE, got); assertEquals(false, min[Screen.PEOPLE])
        assertTrue(s("MainActivity.kt").contains("Contacts136.open(it, sheetMin)")) }

    // item 4: Contacts sheets
    @Test fun titlesWithCount() { assertEquals("Gear (0)", Sheets136.title("Gear", 0)) }
    @Test fun gearMovedOutOfMain() { assertFalse(s("MainActivity.kt").contains("fun InventorySheet(")); assertTrue(s("Vc136.kt").contains("fun InventorySheet(")) }
    @Test fun gearLayout() { val v = s("Vc136.kt"); assertTrue(v.contains("e.g. a jug of water and some potato chips")); assertTrue(v.contains("testTag(\"gear:speak\")")); assertTrue(v.contains("testTag(\"gear:add\")"))
        assertEquals("No gear yet. Add what you carry above.", Sheets136.GEAR_EMPTY); assertTrue(v.contains("Card136(\"Your gear\"")) }
    @Test fun emptyStatesNeverPushAddingContacts() { assertFalse(s("Vc136.kt").contains("Add contact")) }

    // item 5 + 6
    @Test fun experimentalCaptionGone() { assertFalse(s("Vc135.kt").contains("Experimental. May be removed")); assertTrue(s("Vc135.kt").contains("Include compass rose")) }
    @Test fun layersThreeStops() {
        assertEquals(false to true, Layers136.next(false, false)); assertEquals(true to false, Layers136.next(false, true)); assertEquals(false to false, Layers136.next(true, false))
        assertEquals(false to true, Layers136.drag(false, false, -40f)); assertEquals(true to false, Layers136.drag(false, true, -40f))
        assertEquals(false to true, Layers136.drag(true, false, 40f)); assertEquals(false to false, Layers136.drag(false, true, 40f)); assertEquals(false to true, Layers136.drag(false, true, 2f))
        assertEquals(300f, Layers136.midDp(276f, 16f, 0f, 720f)); assertEquals(500f, Layers136.midDp(900f, 16f, 0f, 500f))
        assertTrue(s("LayersSheet.kt").contains("{ SeeThrough135(k) }")) }

    // item 7 (Chris 13:08 CT): start at the pre-vc134 30, only steeper to 60; Nav3d 45-60 unchanged
    @Test fun tiltStartsAt30() { assertEquals(30.0, Tilt134.LOW, 0.0); assertEquals(60.0, Tilt134.HIGH, 0.0); assertEquals(listOf(45.0, 50.0, 55.0, 60.0), Nav3d.PITCH.values.toList()) }

    // item 8: every theme reachable; body scrolls to the last Map details chip
    @Test fun themeRowWrapsAllThemes() { val t = s("LayersTheme130.kt").substringAfter("fun ThemeStrip130"); assertTrue(t.contains("FlowRow(")); assertFalse(t.substringBefore("class Debounce131").contains("LazyRow("))
        assertTrue(t.contains("themes.forEachIndexed")); assertFalse(t.substringBefore("class Debounce131").contains(".take(")) }
    // layersBodyScrollsToLastChip (string-only) replaced in vc138 by LayersSwipe138Test (real swipeUp on layers:body, 1.0x + 1.5x)

    // item 9: Dev Options tilt sliders
    @Test fun tiltDevSliders() { Tilt136.reset(); assertEquals(30.0, Tilt136.start, 0.0); assertEquals(60.0, Tilt136.max, 0.0)
        Tilt136.set(40.4, 20.0); assertEquals(40.0, Tilt136.start, 0.0); assertEquals(40.0, Tilt136.max, 0.0)   // max >= start, 1-degree steps
        Tilt136.set(-5.0, 99.0); assertEquals(0.0, Tilt136.start, 0.0); assertEquals(60.0, Tilt136.max, 0.0)
        Tilt136.set(10.0, 50.0); assertEquals(10.0, SpeedCam127.pitch(0.0), 1e-9); assertEquals("Start 10° · Max 50°", Tilt136.readout()); Tilt136.reset()
        Tilt136.reset(); Tilt136.moveStart(45.0); Tilt136.moveMax(20.0); assertEquals(20.0, Tilt136.start, 0.0); assertEquals(20.0, Tilt136.max, 0.0)
        Tilt136.moveStart(50.0); assertEquals(50.0, Tilt136.max, 0.0); Tilt136.reset(); assertEquals(listOf(0, 15, 30, 45, 60), Tilt136.TICKS); assertEquals("Reset to 30° / 60°", Tilt136.RESET); assertFalse(s("Cleanup126.kt").contains("TiltDev136()")); assertEquals("Camera tilt", Tilt136.HEADER); assertTrue(s("Vc136.kt").contains("border(2.dp, bar")); assertTrue(s("AppTheme.kt").contains("Tilt136.load(ctx, BuildConfig.DEBUG)"))
        val m = s("MainActivity.kt"); val dev = m.substringAfter("SettingsSection(SettingsGroups.DEBUG, \"Debug build only\") {"); assertTrue(dev.trimStart().startsWith("if (BuildConfig.DEBUG) TiltDev136();")) }

    // item 9 DA-8: defaults keep V0664 numbers; Start<=Max clamp
    @Test fun tiltClampStartLeMax() { Tilt136.reset(); assertEquals(45.0, Nav3d.pitch(14.0), 1e-9); assertEquals(60.0, Nav3d.pitch(17.0), 1e-9)
        for (a in 0..60 step 5) for (b in 0..60 step 5) { Tilt136.set(a.toDouble(), b.toDouble()); assertTrue(Tilt136.start <= Tilt136.max)
            Tilt136.moveStart(a.toDouble()); assertTrue(Tilt136.start <= Tilt136.max); Tilt136.moveMax(b.toDouble()); assertTrue(Tilt136.start <= Tilt136.max) }
        Tilt136.reset(); assertEquals("Start can't be more than Max.", Tilt136.HELPER) }
    // item 9 DO-4: drills and scenarios never reach the 911 dial path or a real alert
    @Test fun drillsNeverDialOrAlert() { for (f in listOf("DrillHazards.kt", "Contacts126.kt", "Cleanup126.kt")) { val t = s(f)
            for (bad in listOf("dialIntent", "tel:911", "ACTION_DIAL", "ACTION_CALL", "NotificationManager", ".notify(", "SmsManager")) assertFalse("$f $bad", t.contains(bad)) }
        assertTrue(s("Vc136.kt").substringAfter("fun TiltDev136").let { !it.contains("dialIntent") }) }
}
