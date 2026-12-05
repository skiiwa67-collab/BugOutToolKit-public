package com.skiiwa.bugout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 W3 (6g-b §2): the Reports card headline reads "Outage status", text only (no class/key/enum renames). */
class V0697OutageStatusTest {
    @Test fun headlineSaysOutageStatus() {
        val src = File("src/main/java/com/skiiwa/bugout/CyberLive.kt").readText()
        assertTrue(src.contains("\"Outage status: no confirmed outages here\"")); assertTrue(src.contains("\"Outage status \${sn.level.name}: "))
        assertFalse(src.contains("\"Cyber: no confirmed outages here\"")); assertFalse(src.contains("\"Cyber \${sn.level.name}: "))
        assertTrue(src.contains("object CyberLive")); assertTrue(File("src/main/java/com/skiiwa/bugout/CyberUi.kt").readText().contains("\"Outage status\" card"))
    }
}
