package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V139DevOptionsTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val m = src("MainActivity.kt")
    @Test fun cardOrder() { val i = listOf("TiltDev136()", "DevCard139.DRILLS", "DevCard139.VOICE", "DevCard139.MAPDATA", "DevCard139.OUTAGE", "DevCard139.OTHER", "DevMeshRow128()").map { m.indexOf(it) }
        assertTrue(i.all { it > 0 }); assertEquals(i.sorted(), i) }
    @Test fun cardStyle() { assertEquals(1, DevCard139.OUTLINE_DP); assertEquals(4, DevCard139.BAR_DP); assertEquals(androidx.compose.ui.graphics.Color(0xFF9E9E9E), DevCard139.bar(true)); assertEquals(androidx.compose.ui.graphics.Color(0xFF616161), DevCard139.bar(false))
        assertNotEquals(DevCard139.bar(true), DevCard139.bar(false)); assertTrue(DevCard139.SR_DP >= 56 && DevCard139.ROW_DP >= 48)
        assertTrue(src("DevCard139.kt").contains("FontWeight.Bold")) }
    @Test fun drillSwitchSr3() { val c = src("Contacts126.kt"); assertTrue(c.contains("DevCard139.Switch(\"Drill\", drillMode")); assertTrue(src("DevCard139.kt").contains("\$label · \${Settings136.onOff(on)}"))
        assertEquals("On", Settings136.onOff(true)) }
    @Test fun drillsNeverRealAlerts() { val d = m.substring(m.indexOf("DevCard139(DevCard139.DRILLS)"), m.indexOf("DevCard139(DevCard139.VOICE)"))
        assertTrue(d.contains("next(Phase.NORMAL, true)")); listOf("ACTION_DIAL", "tel:", "911", "ACTION_CALL", "SmsManager").forEach { assertFalse(it, d.contains(it) || src("DevCard139.kt").contains(it)) } }
    @Test fun voiceAndMapData() { val c = src("Cleanup126.kt"); assertTrue(c.contains("OutlinedButton({ NavVoice.init(c); NavVoice.speak(Dev126.PHRASE) }"))
        assertTrue(c.contains("Text(\"Satellite source\"")); assertFalse(c.contains("Satellite source (UI only")); assertEquals("UI only, not wired", DevCard139.SAT_HELPER) }
    @Test fun outageHoursSuffix() { val c = src("CyberUi.kt"); assertTrue(c.contains("suffix = { Text(\"hours\"")); assertFalse(c.contains("lag (hours)")); assertTrue(c.contains("\"cyber.childLagH.cell\"")) }
    @Test fun allRowsKept() { listOf("dev:drill", "dev:scenario", "dev:art", "dev:voice-test", "dev:sat-\$s").forEach { t -> assertTrue(t, (src("Contacts126.kt") + src("Cleanup126.kt")).contains("\"$t\"")) } }
    @Test fun readyLines() { assertTrue(m.contains("DataLines139(\"home:packsChecked\")")); assertTrue(m.contains("DataLines139(\"settings:routingData\")"))
        val p = Ready139.Pack("Routing tiles", "tiles.tar", File("/nope/tiles.tar")); assertEquals(Ready139.St.MISSING, Ready139.check(p))
        assertEquals("Routing tiles · not on this phone", Ready139.line(p, Ready139.St.MISSING))
        val f = File.createTempFile("rdy", ".tar").apply { writeText("x"); deleteOnExit() }
        assertEquals(Ready139.St.BAD, Ready139.check(Ready139.Pack("Routing tiles", "tiles.tar", f), null)) }
}
