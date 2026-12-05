package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 W3 SMS (6g-b §1): hidden reserved Mesh slot. Not drawn in Cyber or the Mesh list; listed in Radio diagnostics; data key kept. */
class V0697SmsSlotTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun noSmsToggleOrSearchOrMeshEntry() {
        assertFalse(src("CyberUi.kt").contains("Tog(\"SMS fallback"))
        SettingsGroups.KEYWORDS.values.forEach { assertFalse(it, it.contains("sms")) }
        val mesh = src("RadioDiagUi.kt").substringAfter("fun RadiosSettingsBlock()"); assertFalse(mesh.contains("SMS", ignoreCase = true))
        assertFalse(src("MainActivity.kt").contains("\"SMS fallback"))
    }
    @Test fun radioDiagnosticsListsTheSlot() {
        assertEquals("SMS fallback · no adapter in this build yet", RadioReserved.SMS); assertTrue(RadioReserved.SMS in RadioReserved.rows)
        assertTrue(src("RadioDiagUi.kt").substringAfter("fun RadioDiagnosticsScreen(").substringBefore("private fun Lane(").contains("RadioReserved.rows.forEach"))
    }
    @Test fun smsFallbackKeyKept() { val p = src("CyberParams.kt")
        assertTrue(p.contains("var smsFallback = false")); assertTrue(p.contains("p.getBoolean(\"smsFallback\", false)")); assertTrue(p.contains("putBoolean(\"smsFallback\", smsFallback)")) }
}
