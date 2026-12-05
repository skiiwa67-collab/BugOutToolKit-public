package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0646Test {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    @Test fun linesClearlyVisible() { val devs = listOf(SeenDevice("A1:00:00:00:00:01", "Pixel", BondUi.NONE, true, -60), SeenDevice("A1:00:00:00:00:02", "razr", BondUi.PAIRED, true, null))
        val g = MeshGraph.build(1_000_000, devs, listOf("a7f3c2d1e9b04455"), mapOf("A1:00:00:00:00:01" to 999_000L), emptyMap(), MapFilter.ALL)
        MeshGraph.lines(g).forEach { l -> assertEquals(3f, l.widthDp, 0f)
            if (l.style == MeshGraph.LineStyle.PAIRED_SILENT) { assertEquals(0.90f, l.alpha, 0.001f); assertNotNull(l.dash) } else assertEquals(1f, l.alpha, 0f) }
        assertTrue(map.contains("MeshGraph.GLOW_EXTRA_DP.dp.toPx()")) }   // 0.6.47: colours now come from the dome lanes
    @Test fun floorGridAndRings() { assertTrue(MeshGraph.gridAlpha(0f) >= 0.25f); assertEquals(0f, MeshGraph.gridAlpha(5f), 0f); assertFalse(MeshGraph.gridAlpha(Float.NaN).isNaN())
        val rs = MeshGraph.RINGS.map { MeshGraph.ringR(it.first) }; assertEquals(rs.sorted(), rs)
        assertEquals(MeshGraph.place(0, -70).let { kotlin.math.hypot(it.x, it.y) }, MeshGraph.ringR(-70), 1e-4f)
        assertEquals(1, MeshGraph.RINGS.count { MeshGraph.ringLabel(it.second).isNotEmpty() })   // 0.6.52: one small approx. distance label; dBm on the card only
        assertTrue(MeshGraph.ringLabel("mid").startsWith("~"))
        assertTrue(map.contains("MeshGraph.RINGS.forEach") && map.contains("MeshGraph.gridAlpha(")) }
    @Test fun headingAndBearingTicks() { val n = MeshGraph.bearing(0f, 1f); assertEquals(0f, n.x, 1e-5f); assertEquals(1f, n.y, 1e-5f)
        val e = MeshGraph.bearing(90f, 1f); assertEquals(1f, e.x, 1e-5f)
        // with yaw 0 north projects up-screen from YOU
        val you = MeshGraph.projectIn(MeshGraph.V3(0f, 0f, 0f), 0f, 1f, 1080f, 0f, 2000f); val np = MeshGraph.projectIn(MeshGraph.bearing(0f, 1f), 0f, 1f, 1080f, 0f, 2000f)
        assertTrue(np.y < you.y); assertEquals(you.x, np.x, 0.5f)
        assertEquals("N", MeshGraph.tickLabel(0)); assertEquals("30°", MeshGraph.tickLabel(30)); assertEquals(-45f, MeshGraph.needleDeg(45f), 0f)
        assertTrue(map.contains("for (deg in 0 until 360 step 30)") && map.contains("Modifier.rotate(MeshGraph.needleDeg(yaw))")) }
}
