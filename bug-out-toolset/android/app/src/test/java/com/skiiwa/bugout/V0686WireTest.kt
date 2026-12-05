package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0686WireTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    @Test fun layersSheetAndButton() { assertTrue(m.contains("LayersSheetContent(")); assertTrue(m.contains("MapButtonColumn(")); assertTrue(java.io.File(java.io.File("src/main/java/com/skiiwa/bugout/Land.kt").takeIf { it.exists() }?.path ?: "app/src/main/java/com/skiiwa/bugout/Land.kt").readText().contains("\"layers:btn\""))   /* 0.6.89: column */; assertTrue(m.contains("FamilyLinesSwitch(familyLines")) }
    @Test fun searchAndMeshInRightStack() { assertTrue(m.contains("Wire86.open = \"search\"")); assertTrue(File("src/main/java/com/skiiwa/bugout/Declutter95.kt").readText().contains("\"mesh\" -> Wire86.open = \"mesh\""));   /* 0.6.97: Mesh opens from Settings › Mesh › Open (MeshOpen) */ assertTrue(m.contains("Wire86Overlays(")) }
    @Test fun devGpsInDeveloperOnly() { val i = m.indexOf("SubHead(\"Developer\")"); assertTrue(i > 0); assertTrue(m.indexOf("DevGpsPanel()") > i) }
    @Test fun navSlimBarRecenterArrival() { assertTrue(m.contains("SlimBar(")); assertFalse(m.contains("RecenterPill("));   /* 0.6.97 F53': the rose recentres */ assertTrue(m.contains("ArrivedBar(")); assertTrue(m.contains("ArrivalGate.arrived(")) }
    @Test fun shotHookDebugOnly() { assertTrue(m.contains("BuildConfig.DEBUG && intent?.getStringExtra(\"shot86\")")) }
    @Test fun sampleIsNeutral() { (DemoData.RECENTS.map { it.name } + DemoData.CHIPS.map { it.first }).forEach { n -> assertFalse(n, listOf("Home", "Work", "Parked").any { n.contains(it) }) } }
}
