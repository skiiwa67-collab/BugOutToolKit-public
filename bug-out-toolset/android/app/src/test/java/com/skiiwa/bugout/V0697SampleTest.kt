package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 batch 1 item 3 (gate e6f F3/F4): "Demo" → "Sample" in user-facing text only (full F3 list); identifiers kept;
 *  the Dev area and drill sim buttons are developer-build only; Start / D1–D7 / End drill unchanged. */
class V0697SampleTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    private val m by lazy { src("MainActivity.kt") }

    @Test fun fullF3RenameList() {
        listOf("LabeledControlRow(\"Sample data (test)\"", "SettingsSection(SettingsGroups.MESH, \"Sample data \${if (DemoMode.on) \"on\" else \"off\"}",
            "Dallas-Fort Worth sample data.", "\"Sample data is ON: sample family shown", "Text(\"Sample relay:\"").forEach { assertTrue(it, m.contains(it)) }
        listOf("Demo mode (sample data)", "\"Demo mode \${", "Dallas-Fort Worth demo data", "Demo mode is ON", "Demo relay:").forEach { assertFalse(it, m.contains(it)) }
        assertTrue(src("MeshMapScreen.kt").contains("\"Mesh map · SAMPLE\"")); assertFalse(src("MeshMapScreen.kt").contains("· DEMO"))
        assertTrue(src("Declutter.kt").contains("sample clusters")); assertFalse(src("Declutter.kt").contains("demo clusters"))
    }
    @Test fun identifiersKept() {
        assertTrue(src("Family.kt").contains("const val PREF = \"demoMode\"")); assertTrue(m.contains("DemoMode.on")); assertTrue(m.contains("DemoMode.set(ctx, it)"))
    }
    @Test fun devAreaDebugOnly() {
        assertFalse(SettingsGroups.visible(Area.Debug, debug = false)); assertTrue(SettingsGroups.visible(Area.Debug, debug = true))
        Area.values().filter { it != Area.Debug && it != Area.Map }.forEach { assertTrue(it.name, SettingsGroups.visible(it, debug = false)) }   // 0.6.97 W3: Map opens inside Map & Routing
        val p = src("SettingsPage.kt"); assertTrue(p.contains("Area.values().filter { SettingsGroups.visible(it) }")); assertTrue(p.contains("&& SettingsGroups.visible(r.area)"))
    }
    @Test fun simButtonsDebugOnly() {
        val dev = m.substringAfter("SettingsSection(SettingsGroups.DEBUG").let { it.substringBefore("SettingsSection(", it) }.take(8000)
        val start = dev.indexOf("if (BuildConfig.DEBUG && drillMode) {"); assertTrue(start > 0)
        Regex("Text\\(\"Sim [^\"]+\"").findAll(dev).filterNot { it.value.startsWith("Text(\"Sim buttons appear") }.forEach { assertTrue(it.value, it.range.first > start) }
        assertTrue(dev.contains("if (BuildConfig.DEBUG && !drillMode) Text(\"Sim buttons appear here"))
        assertFalse(Regex("(?m)^\\s*if \\(drillMode\\) \\{").containsMatchIn(dev)); assertFalse(Regex("(?m)^\\s*if \\(!drillMode\\) Text").containsMatchIn(dev))
    }
    @Test fun drillStartD1D7EndStillWork() {
        val d = m.substringAfter("Screen.DRILL -> ListScreen(").substringBefore("Screen.SETTINGS ->")
        assertTrue(d.startsWith("(1..7).map { \"D\$it — not run\" }")); assertTrue(d.contains("Simulate 911  ·  DRILL")); assertTrue(d.contains("drillMode = true"))
        assertTrue(d.contains("Text(\"End drill\"")); assertFalse(d.contains("BuildConfig.DEBUG"))
        assertTrue(m.contains("Text(\"Stop drill\""))
    }
}
