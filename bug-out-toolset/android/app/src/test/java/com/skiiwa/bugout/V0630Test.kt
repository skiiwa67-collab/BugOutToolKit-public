package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.30: art wiring + Da Vinci 0.6.29 notes + cyber UI wiring checks. */
class V0630Test {
    private fun md5(f: java.io.File) = java.security.MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun riotsV2() { assertTrue(md5(java.io.File("src/main/res/drawable/ic_scenario_riots.xml")).startsWith("d1f47a16")) }
    @Test fun cyberIconsByteIdentical() { val d = java.io.File("/workspace/agent-backups/Da-Vinci/bug-out-toolset-20261013/cyber-icons-v1/drawable")
        val names = listOf("water", "power", "gas", "cell", "internet", "payments", "fuel", "traffic_lights", "hospital", "mark_down", "mark_degraded", "mark_notice")
        names.forEach { n -> val app = java.io.File("src/main/res/drawable/ic_cyber_$n.xml"); assertTrue(n, app.exists())
            if (d.exists()) assertEquals(n, md5(java.io.File(d, "ic_cyber_$n.xml")), md5(app)) } }
    @Test fun daVinciNotes() { val m = src("MainActivity.kt")
        assertTrue(m.contains("green 12m = makes it in time")); assertFalse(m.contains("green Nm makes it"))
        assertTrue(m.contains("neutral plain circle")); assertFalse(Hotspots.LABELS.values.any { it.contains("centre", true) }) }
    @Test fun cyberWired() { val m = src("MainActivity.kt"); assertTrue(m.contains("CyberReportBlock(")); assertTrue(m.contains("CyberPrivacyRows()") && m.contains("CyberDevRows()"))   // 0.6.97 W3: Cyber block split
        assertTrue(src("Cyber.kt").contains("AgencyLocationToggle.set(it)")) }
    @Test fun tilesAreBigAndLabeled() { val u = src("CyberUi.kt"); assertTrue(u.contains("heightIn(min = 96.dp)")); assertTrue(u.contains("contentDescription = label"))
        assertEquals(9, CyberReports.TILES.size); assertTrue(CyberReports.PRIVACY_BOX.startsWith("Sends only")) }
    @Test fun noAttackContent() { val all = src("CyberParams.kt").substringAfter("enum class CyberStatus") + src("CyberUi.kt")   // skip the scope header, which names what is excluded
        listOf("exploit", "payload injection", "malware", "brute", "bypass auth").forEach { assertFalse(it, all.contains(it, true)) } }
}
