package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 W3 (gate e6f-a): hub 5 cards in release / 6 in debug; Dev Options name; no Cyber card; Cyber rows rehomed with the same keys. */
class V0697SettingsHubTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    private val m by lazy { src("MainActivity.kt") }
    private fun section(g: String) = m.substringAfter("SettingsSection(SettingsGroups.$g,").substringBefore("\n            SettingsSection(")

    @Test fun hubFiveReleaseSixDebug() {
        val release = Area.values().filter { SettingsGroups.visible(it, debug = false) }.map { it.title }
        assertEquals(listOf("Map & Routing", "Mesh", "Contacts", "Alerts", "Privacy"), release)
        assertEquals(release + "Dev Options", Area.values().filter { SettingsGroups.visible(it, debug = true) }.map { it.title })
    }
    @Test fun devOptionsNameRouteKept() { assertEquals("Dev Options", Area.Debug.title); assertEquals("settings/debug", Area.Debug.route); assertEquals("Dev Options", SettingsGroups.DEBUG) }
    @Test fun noCyberArea() {
        assertTrue(Area.values().none { it.name == "Cyber" || it.route == "settings/cyber" }); assertFalse(SettingsGroups.KEYWORDS.containsKey("Cyber"))
        assertFalse(m.contains("CyberSettingsBlock")); assertFalse(src("CyberUi.kt").contains("fun CyberSettingsBlock"))
    }
    @Test fun mapOpensInsideMapAndRouting() {
        assertEquals(listOf(Area.Routing, Area.Map), SettingsGroups.members(Area.Routing))
        assertEquals(SettingsRoute.Sub::class, SettingsRoute.of("settings/map")::class); assertEquals(Area.Routing, (SettingsRoute.of("settings/map") as SettingsRoute.Sub).area)
        assertTrue(SettingsGroups.matches(SettingsGroups.ROUTING, "home")); assertTrue(SettingsGroups.matches(SettingsGroups.ROUTING, "truck"))
    }
    @Test fun cyberRowsRehomed() {
        assertTrue(section("PRIVACY").contains("CyberPrivacyRows()")); assertTrue(section("ALERTS").contains("CyberAlertsRows { screen = Screen.REPORTS }"))
        assertTrue(section("MESH").substringAfter("SubHead(\"GPS\")").contains("FakeGpsRow()"))
        val dev = section("DEBUG"); assertTrue(dev.contains("if (BuildConfig.DEBUG) DevCard139(DevCard139.OUTAGE) { CyberDevRows() }"))
        val u = src("CyberUi.kt")
        listOf("\"Outage reports to agencies\"", "\"Photos with outage reports\"", "(i) What never leaves this phone", "Advanced: your servers", "\"Fake-GPS check\"", "\"One report can clear an outage\"", "Text(\"Reports ›\"")
            .forEach { assertTrue(it, u.contains(it)) }
        listOf("CyberSettings.shareReportsToOfficialFeed", "CyberSettings.shareRansomScreenPhotos", "CyberParams.gpsSuspectFixDetection", "CyberSettings.criticalGroupsBarMode",
            "ReceiverTransports.setServer(it)", "PhotoOutbox.configure(it)", "AllClearRule.ANY_REPORT").forEach { assertTrue(it, u.contains(it)) }
        assertFalse("self-test row deleted", u.contains("Require the phone self-test")); assertFalse(u.contains("Text(\"Cyber attack\""))
    }
    @Test fun searchWordsRedistributed() {
        assertTrue(SettingsGroups.matches(SettingsGroups.PRIVACY, "outage agencies")); assertTrue(SettingsGroups.matches(SettingsGroups.PRIVACY, "server"))
        assertTrue(SettingsGroups.matches(SettingsGroups.ALERTS, "911 grid-down")); assertTrue(SettingsGroups.matches(SettingsGroups.MESH, "fake gps"))
        assertTrue(SettingsGroups.matches(SettingsGroups.DEBUG, "lag"))
    }
}
