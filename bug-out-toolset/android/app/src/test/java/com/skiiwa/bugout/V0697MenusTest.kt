package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 batch 1 item 2 (gate e6f §5): browse menus. Nothing may become unreachable: every withdrawn entry has a verified home. */
class V0697MenusTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    private val m by lazy { src("MainActivity.kt") }
    private fun ids(bugOut: Boolean = true, alert: Boolean = true) = ToolsMenu.items(alertPhase = alert, bugOut = bugOut, enc = true, art = true, semi = true, view3d = false, mode = "Car").map { it.id }

    @Test fun toolsFlyoutKeepsMapToolsAndDropsWithdrawn() {
        val i = ids(); listOf("view", "layers", "vehicle", "truck", "places", "incident").forEach { assertTrue(it, it in i) }
        ToolsMenu.WITHDRAWN.forEach { assertFalse(it, it in i) }
        assertEquals(listOf("mesh", "traffic", "reset", "bt", "meshmap", "legend"), ToolsMenu.WITHDRAWN)
    }
    @Test fun withdrawnDispatchKeysGone() {
        val d = m.substringAfter("if (noBar95) BlockIn { RightStack95(").substringBefore("MapButtonColumn(")
        ToolsMenu.WITHDRAWN.forEach { assertFalse(it, d.contains("\"$it\" ->")) }
        assertFalse(m.contains("\"Mesh\" -> Wire86.open = \"mesh\""))
    }
    @Test fun everyWithdrawnEntryHasAHome() {
        // Mesh devices / Radio mesh map / Bluetooth: the Mesh sub-screen "Open" chips (48dp)
        assertEquals(listOf("mesh", "meshmap", "bt"), MeshOpen.CHIPS.map { it.first }); assertEquals(48, MeshOpen.CHIP_DP)
        assertEquals(listOf("Mesh devices", "Radio mesh map (3D)", "Bluetooth pair & test"), MeshOpen.CHIPS.map { it.second })
        val dc = src("Declutter95.kt"); assertTrue(dc.contains("\"mesh\" -> Wire86.open = \"mesh\"; \"meshmap\" -> MeshMap.open = true; \"bt\" -> BtPair.open = true"))
        val mesh = m.substringAfter("SettingsSection(SettingsGroups.MESH").substringBefore("RadiosSettingsBlock()")
        assertTrue(mesh.contains("SubHead(\"Open\")")); assertTrue(mesh.contains("MeshOpen.open(id)")); assertTrue(mesh.contains("heightIn(min = MeshOpen.CHIP_DP.dp)"))
        // the overlays they open are app-wide (not MAP-only), so they work from Settings
        assertTrue(m.contains("Wire86Overlays(")); assertTrue(m.contains("if (BtPair.open) BtPairScreen"))
        // Legend: Settings › Map; Reset: banner Stop drill (drill) + More › Drill End drill (any phase ≠ NORMAL); Traffic: Layers
        assertTrue(m.contains("Open map legend")); assertTrue(m.contains("Stop drill")); assertTrue(m.contains("End drill"))
        assertTrue(src("LayersSheet.kt").contains("Traffic") || src("LayersSheet.kt").contains("traffic"))
        // Layers "Mesh devices" tile stays
        assertTrue(src("LayersSheet.kt").contains("Mesh devices"))
    }
    @Test fun mapButtonAndLayersRightStackDropMesh() {
        assertEquals(listOf("Layers", "Search"), MapButtons.ITEMS); assertEquals(listOf("search"), LayersSheet.RIGHT_STACK)
        assertEquals("⋯", MapButtons.icon("Mesh"))
    }
    @Test fun gapRowsKeptAndReported() {
        // No home yet for these (6f §4 cards held for 6f-a): they stay in Tools › More and the ⋮ menu.
        val i = ids(); ToolsMenu.GAP_KEPT.forEach { assertTrue(it, it in i) }
        listOf("\"Reports\"", "\"My plans\"")   /* vc126b Step 0: Documents → Settings › Privacy (DocsRow126) */.forEach { assertTrue(it, m.substringAfter("DropdownMenu(dotMenu").substringBefore("SettingsSection(").contains(it) || m.contains("Text($it)")) }
        // noAppBar flip held with the gap (browse keeps the bar + ⋮)
        assertFalse(D95.noAppBar(Screen.MAP, false, false))
    }
    @Test fun scrollCueRules() {
        assertEquals(24f, ScrollCue.FADE_DP, 0f); assertEquals(4f, ScrollCue.BAR_DP, 0f); assertEquals(48f, ScrollCue.THUMB_MIN_DP, 0f)
        assertTrue(ScrollCue.bottomFade(true)); assertFalse(ScrollCue.bottomFade(false)); assertFalse(ScrollCue.bottomFade(true, lethalUnder = true))
        assertTrue(ScrollCue.topFade(true)); assertFalse(ScrollCue.topFade(false))
        assertFalse(ScrollCue.bar(false, 0L)); assertTrue(ScrollCue.bar(true, 0L)); assertTrue(ScrollCue.bar(true, 1000L)); assertFalse(ScrollCue.bar(true, 1001L)); assertFalse(ScrollCue.bar(true, null))
        val p = ScrollCue.peekDp(ScrollCue.TOOLS_CAP_DP, 8, 30f); assertTrue("peek $p", p >= ScrollCue.PEEK_MIN_DP && p <= 24f)
        assertTrue(ScrollCue.TOOLS_CAP_DP <= 460f)
        assertEquals(0f to 0f, ScrollCue.thumb(400f, 300f, 0f, 48f))   // fits: no bar
        val (t, l) = ScrollCue.thumb(400f, 4000f, 3600f, 48f); assertEquals(48f, l, 0.01f); assertEquals(352f, t, 0.01f)
    }
    @Test fun scrollCueWiredOnToolsAndHub() {
        assertTrue(src("Declutter95.kt").contains(".scrollCue(toolsScroll, TC.panel, TC.ink).verticalScroll(toolsScroll)"))
        assertTrue(src("Declutter95.kt").contains("heightIn(max = ScrollCue.TOOLS_CAP_DP.dp)"))
        assertTrue(src("SettingsPage.kt").contains(".scrollCue(hubList, Bg, Fg), state = hubList"))
        val c = src("ScrollCue.kt"); assertFalse(c.contains("semantics")); assertFalse(c.contains("clickable"))
    }
}
