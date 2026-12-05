package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 MF4: context routes (Home-Work ...) never draw until the user picks one; a picked one draws as before. Synthetic points only. */
class V0697ContextRouteTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val home = LatLon(1.0, 2.0)
    private val work = Place("Work", LatLon(1.01, 2.01))
    // Same construction as MainActivity's ctxLines (engine path stood in by the two endpoints).
    private val lines = ContextRoutes.pairs(home, listOf(work)).map { p -> Ov(listOf(p.from.at, p.to.at), "", label = "${p.from.name} – ${p.to.name}", kind = p.kind) }

    @Test fun homeAndWorkSavedNothingPickedDrawsZeroRouteFeatures() {
        assertEquals(1, lines.size); assertEquals(RouteKind.CONTEXT_WORK, lines[0].kind)
        assertTrue(CtxPick.features(lines, null).isEmpty())
        assertTrue(CtxPick.features(lines, "BUGOUT:x:0").isEmpty())            // another class picked: still hidden
    }
    @Test fun afterPickTheRouteDrawsExactlyAsBefore() {
        val rows = CtxPick.rows(lines); assertEquals(1, rows.size); assertEquals("Home – Work", rows[0].third)
        val rid = rows[0].first; val st = lines[0].style(); assertEquals(RouteLayers.rid(st, "0"), rid); assertEquals(st.color, rows[0].second)
        val drawn = CtxPick.features(lines, rid); val before = RouteLayers.features(lines[0].path, st, rid, lines[0].label, rid)
        assertTrue(drawn.isNotEmpty()); assertEquals(before.map { it.toJson() }, drawn.map { it.toJson() })
        assertTrue(drawn.any { it.getStringProperty("rid") == rid })
    }
    @Test fun wiredMapSourceAndLegend() {
        val m = src("MapView.kt")
        assertTrue(m.contains("""getSourceAs<GeoJsonSource>("ctx")?.setGeoJson(FeatureCollection.fromFeatures(CtxPick.features(ctxLines, selRid)))"""))
        assertTrue(src("RouteKey.kt").contains("+ CtxPick.rows(ctxLines)")); assertTrue(src("MainActivity.kt").contains("RoutesLayersSection(RouteKey.rows(familyPaths, ctxLines)"))   // vc113 item 1: rows picked in Layers
        assertFalse(m.contains("ctxLines.filter { it.path.size > 1 }.flatMapIndexed"))
    }
}
