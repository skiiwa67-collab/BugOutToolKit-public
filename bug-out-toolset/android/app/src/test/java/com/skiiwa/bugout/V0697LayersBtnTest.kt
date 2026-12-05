package com.skiiwa.bugout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 M1 + gate e6g-b1 N1: 48dp ◫ map:layers in RightStack95 under ⌕; hidden while MapControls draws nav:layers; yields first on a short column. */
class V0697LayersBtnTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    @Test fun visibilityRule() {
        assertTrue(LayersBtn95.show(navActive = false, hasRoute = false, landOn = false, windowDp = 800f, topDp = 100f))   // drill browse
        assertFalse(LayersBtn95.show(navActive = true, hasRoute = true, landOn = false, windowDp = 800f, topDp = 100f))   // portrait nav: MapControls ◫
        assertTrue(LayersBtn95.show(navActive = true, hasRoute = true, landOn = true, windowDp = 800f, topDp = 100f))     // landscape nav (l88)
    }
    @Test fun yieldsFirstWhenThreeSlotsDoNotFit() {
        val need = LayersBtn95.SLOTS * (MapButtons.BTN_DP + MapButtons.GAP_DP) + MapButtons.BOTTOM_RESERVE_DP
        assertTrue(LayersBtn95.show(false, false, false, windowDp = 100f + need, topDp = 100f))
        assertFalse(LayersBtn95.show(false, false, false, windowDp = 100f + need - 1f, topDp = 100f))
    }
    @Test fun buttonSitsUnderSearchAboveTools() {
        val d = src("Declutter95.kt"); val f = d.substringAfter("@Composable fun RightStack95(")
        val search = f.indexOf("testTag(\"map:search\")"); val layers = f.indexOf("testTag(\"map:layers\")"); val tools = f.indexOf("testTag(\"map:toolsTab\")")
        assertTrue(search in 1 until layers && layers < tools)
        assertTrue(f.contains("if (onLayers != null) Box(Modifier.size(48.dp)"))
        assertTrue(f.contains("Text(\"◫\""))
        val m = src("MainActivity.kt")
        assertTrue(m.contains("onLayers = if (LayersBtn95.show(navActive, navRoute != null, l88.on,"))
        assertTrue(m.contains("({ sheet = Declutter.toggle(sheet, MapSheet.LAYERS) }) else null)"))
    }
}
