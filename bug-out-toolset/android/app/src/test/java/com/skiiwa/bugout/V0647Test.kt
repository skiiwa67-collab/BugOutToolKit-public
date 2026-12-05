package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0647Test {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    @Test fun domeTwoLanesCyanOutVioletIn() { MeshGraph.LineStyle.entries.filter { it != MeshGraph.LineStyle.SOS }.forEach { st ->
            assertEquals(listOf(1 to MeshGraph.DOME_OUT, -1 to MeshGraph.DOME_IN), MeshGraph.domeLanes(st)) }
        assertEquals(0xFF56B4E9, MeshGraph.DOME_OUT); assertEquals(0xFFB39DFF, MeshGraph.DOME_IN)
        assertTrue(MeshGraph.domeLanes(MeshGraph.LineStyle.SOS).all { it.second == MeshGraph.DOME_SOS })
        assertTrue(map.contains("MeshGraph.linkLanes(ln.style, fl != null).forEach"))   /* 0.6.53: dome lanes only while traffic flows */; assertFalse(map.contains("MeshGraph.LineStyle.OTHER ->")) }
    @Test fun domeArcsRiseAboveTheFloor() { val you = MeshGraph.V3(0f, 0f, MeshGraph.NODE_H); val b = MeshGraph.place(3, -70)
        val mid = MeshGraph.arc(you, b, 0.5f, 1); assertTrue(mid.z > MeshGraph.NODE_H + 0.2f)
        // projected apex is above (smaller y) both ends, within the visible viewport
        val pm = MeshGraph.projectIn(mid, 0f, 1f, 1080f, 190f, 2300f); val pa = MeshGraph.projectIn(you, 0f, 1f, 1080f, 190f, 2300f)
        assertTrue(pm.y < pa.y && pm.y > 190f) }
    @Test fun keptFrom0646() { listOf("MeshV6.pill(", "for (deg in 0 until 360 step 30)", "Modifier.rotate(MeshGraph.needleDeg(yaw))", "MeshGraph.RINGS.forEach", "MeshGraph.placeLabels(",
        "MeshGraph.cardRate(", "MeshGraph.NODE_MIN_DP", "vpTop = top; vpBottom = bottom").forEach { assertTrue(it, map.contains(it)) }
        MeshGraph.lines(MeshGraph.build(1000, listOf(SeenDevice("A1:00:00:00:00:02", "razr", BondUi.PAIRED, true, null)), emptyList(), emptyMap(), emptyMap(), MapFilter.ALL))
            .forEach { assertEquals(3f, it.widthDp, 0f); assertTrue(it.alpha >= 0.9f) } }
}
