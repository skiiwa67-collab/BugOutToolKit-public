package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 W4 migr697: once, release only; the 4 lab-only cyber choices go back to defaults; smsFallback and servers survive. */
class V0697Migr697Test {
    @After fun tearDown() { CyberStore.resetAll(); ReceiverTransports.setServer("") }
    private val url = "https://reports.example.org/in"
    private fun seeded() = MemPrefs().also { p ->
        p.m["requirePhoneSelfTest"] = true; p.m["lagCellH"] = 12f; p.m["lagWaterH"] = 30f; p.m["allClearRequires"] = AllClearRule.ANY_REPORT.name
        p.m["smsFallback"] = true; p.m["receiverUrl"] = url }

    @Test fun seededNonDefaultsGoBackToDefaultsAndWarningsClear() {
        val p = seeded(); CyberStore.resetAll(); CyberStore.load(p)
        assertTrue(Tunables.warnings.containsKey("cyber.requirePhoneSelfTest")); assertTrue(Tunables.warnings.containsKey("cyber.allClearRequires"))
        assertTrue(Tunables.warnings.containsKey("cyber.childLagH.water"))
        assertTrue(Migr697.run(p, release = true))
        assertFalse(CyberParams.requirePhoneSelfTest)
        assertEquals(4.0, CyberSettings.lagFor(LaneFeed.Service.CELL), 0.0); assertEquals(2.0, CyberSettings.lagFor(LaneFeed.Service.WATER), 0.0)
        assertEquals(AllClearRule.SAME_AS_DOWN, CyberConfidence.allClearRequires)
        listOf("cyber.requirePhoneSelfTest", "cyber.allClearRequires", "cyber.childLagH.cell", "cyber.childLagH.water").forEach { assertFalse(it, Tunables.warnings.containsKey(it)) }
        // saved through CyberStore
        assertEquals(false, p.m["requirePhoneSelfTest"]); assertEquals(4f, p.m["lagCellH"]); assertEquals(2f, p.m["lagWaterH"]); assertEquals("SAME_AS_DOWN", p.m["allClearRequires"])
        assertEquals(true, p.m[Migr697.KEY])
    }
    @Test fun smsFallbackAndCustomServersSurvive() {
        val p = seeded(); CyberStore.resetAll(); CyberStore.load(p); Migr697.run(p, release = true)
        assertTrue(CyberParams.smsFallback); assertEquals(true, p.m["smsFallback"])
        assertEquals(url, ReceiverTransports.serverUrl); assertEquals(url, p.m["receiverUrl"])
    }
    @Test fun secondLaunchIsANoOp() {
        val p = seeded(); CyberStore.resetAll(); CyberStore.load(p); assertTrue(Migr697.run(p, release = true))
        CyberParams.requirePhoneSelfTest = true; CyberParams.save(p)            // user turns it back on after the migration
        CyberStore.resetAll(); CyberStore.load(p)
        assertFalse(Migr697.run(p, release = true)); assertTrue(CyberParams.requirePhoneSelfTest); assertEquals(true, p.m["requirePhoneSelfTest"])
    }
    @Test fun debugNeverRunsAndNeverMarks() {
        val p = seeded(); CyberStore.resetAll(); CyberStore.load(p)
        assertFalse(Migr697.run(p, release = false)); assertTrue(CyberParams.requirePhoneSelfTest); assertFalse(p.m.containsKey(Migr697.KEY))
    }
    @Test fun wiredAfterTheOneLoadAndNeverReset() {
        val main = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        val load = main.indexOf("CyberStore.load(ctx.getSharedPreferences(\"cyber\", 0))"); val mig = main.indexOf("Migr697.run(ctx.getSharedPreferences(\"cyber\", 0))")
        assertTrue(load > 0 && mig > load)
        val src = File("src/main/java/com/skiiwa/bugout/CyberLive.kt").readText().let { it.substring(it.indexOf("object Migr697"), it.indexOf("object Cyber031Prefs")) }
        assertFalse(src.contains("reset()")); assertFalse(src.contains("smsFallback =")); assertFalse(src.contains("setServer"))
    }
}
