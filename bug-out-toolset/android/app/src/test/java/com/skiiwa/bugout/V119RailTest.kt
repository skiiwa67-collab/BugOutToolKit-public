package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc119 rail + ETA (davinci-map-rail-eta-vc119-v1 3e3a86ee) under Saxon's gate (saxon-gate-map-rail-eta-vc119-v1 3a9beac1, V-1..V-3). */
class V119RailTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private fun md5(p: String) = java.security.MessageDigest.getInstance("MD5").digest(File("src/main/java/com/skiiwa/bugout/$p").readBytes()).joinToString("") { "%02x".format(it) }
    private fun hex(c: Long) = "#%06X".format(c and 0xFFFFFF)

    /** A screen model: top chrome (app bar + search + ‹ tab) and the docked row scale with the font; sheet at PEEK above the nav bar. */
    private data class Scr(val w: Float, val h: Float, val font: Float) {
        val topChrome = 24f + (56f + 12f + 48f + 48f) * font
        val sheetTop = h - NavSpec.PEEK_DP - 48f
        val roseRight = minOf(w * 0.45f, 150f * font); val roseH = 150f * font
        val etaH = 2 * 22f * 1.25f * font + 16f; val etaW = 150f * font
        val etaBottom = MapRail119.etaBottomDp(sheetTop) }
    private fun screens() = listOf(360f, 411f, 480f).flatMap { w -> listOf(1.0f, 1.3f).flatMap { fs -> listOf(Scr(w, w * 2.15f, fs), Scr(w * 2.15f, w, fs)) } }
    /** ETA card rect (l, t, r, b) as EtaDock119 places it. */
    private fun eta(s: Scr): FloatArray { val avail = s.w - MapRail119.ROW_END_PAD_DP - s.roseRight   // what the docked row leaves after the cluster
        val w = minOf(s.etaW, MapRail119.etaMaxInRowDp(avail)); val b = s.etaBottom
        return floatArrayOf(s.w - MapRail119.ETA_GAP_DP - w, b - s.etaH, s.w - MapRail119.ETA_GAP_DP, b) }
    private fun rose(s: Scr) = floatArrayOf(0f, s.sheetTop - 28f - s.roseH, s.roseRight, s.sheetTop - 28f)

    @Test fun b1SizeFromScreen() {
        assertEquals(44f, MapRail119.sizeDp(320f, 700f), 0f); assertEquals(44f, MapRail119.sizeDp(360f, 780f), 0f); assertEquals(56f, MapRail119.sizeDp(480f, 1032f), 0f); assertEquals(400f * 0.12f, MapRail119.sizeDp(400f, 860f), 0.001f)
        assertEquals(411f * 0.12f, MapRail119.sizeDp(411f, 900f), 0.001f); assertEquals(56f, MapRail119.sizeDp(800f, 1280f), 0f)
        assertEquals(MapRail119.sizeDp(360f, 780f), MapRail119.sizeDp(780f, 360f), 0f)   // shape: min side, both orientations
        listOf(44f, 47f, 50f, 56f).forEach { s -> assertTrue(MapRail119.touchDp(s) >= 48f); assertTrue(MapRail119.touchGapDp(s) >= 0f)
            assertEquals(8f, MapRail119.touchEndPadDp(s) + (MapRail119.touchDp(s) - s) / 2f, 0.001f) } }

    /** B.1: 360/411/480 x font 1.0/1.3 x portrait/landscape: touch >= 48, no overlap with the top chrome, the ETA or the rose, Layers always present. */
    @Test fun b1Matrix() { screens().forEach { s -> val e = eta(s)
        val (b0, b1) = MapRail119.band(s.topChrome, e[1], s.sheetTop); val p = MapRail119.plan(s.w, s.h, b0, b1); val t = p.touchDp; val tag = "$s ${p.step}"
        assertTrue(tag, t >= 48f); assertTrue(tag, p.sDp in 44f..56f)
        val rail = if (p.step == MapRail119.Step.BY_ETA) floatArrayOf(e[0] - 8f - t, (e[1] + e[3] - t) / 2, e[0] - 8f, (e[1] + e[3] + t) / 2)
            else floatArrayOf(s.w - MapRail119.touchEndPadDp(p.sDp) - t, p.topDp, s.w - MapRail119.touchEndPadDp(p.sDp), p.topDp + p.heightDp)
        if (p.step != MapRail119.Step.BY_ETA) { assertTrue(tag, rail[1] >= s.topChrome + 12f - 0.01f); assertTrue(tag, rail[3] <= e[1] - 12f + 0.01f) }
        assertFalse(tag, MapRail119.intersects(rail, e)); assertFalse(tag, MapRail119.intersects(rail, rose(s)))
        assertEquals(tag, p.zoom, p.step == MapRail119.Step.FULL || p.step == MapRail119.Step.SHRUNK) } }

    @Test fun b1Ladder() { val s0 = MapRail119.sizeDp(411f, 900f)
        assertEquals(MapRail119.Step.FULL, MapRail119.plan(411f, 900f, 200f, 600f).step)
        val sh = MapRail119.plan(411f, 900f, 200f, 200f + MapRail119.stackDp(48f, true) + 1f); assertEquals(MapRail119.Step.SHRUNK, sh.step); assertTrue(sh.sDp < s0)
        assertEquals(MapRail119.Step.NO_ZOOM, MapRail119.plan(411f, 900f, 200f, 300f).step)
        assertEquals(MapRail119.Step.BY_ETA, MapRail119.plan(411f, 900f, 200f, 230f).step)
        // centred in the band
        val p = MapRail119.plan(411f, 900f, 200f, 600f); assertEquals(400f, p.topDp + p.heightDp / 2, 0.01f) }

    /** Room for the vc120 Alt Routes button: one more slot fits the usual portrait band without dropping + / −. Nothing drawn in vc119. */
    @Test fun altRoutesRoomReserved() { assertEquals(0, MapRail119.VC119_EXTRA_SLOTS)
        listOf(360f, 411f, 480f).forEach { w -> listOf(1.0f, 1.3f).forEach { fs -> val s = Scr(w, w * 2.15f, fs); val e = eta(s)
            val (b0, b1) = MapRail119.band(s.topChrome, e[1], s.sheetTop); assertTrue("$s", MapRail119.plan(s.w, s.h, b0, b1, extraSlots = 1).zoom) } }
        assertFalse(f("MapRail119.kt").contains("Alt routes\"")) }

    /** B.2: card bottom = sheet top − 8 (±1) and hidden above 60%; it rides the docked row (no animation of its own). */
    @Test fun b2EtaOnSheet() { listOf(300f, 612.5f, 801f).forEach { assertEquals(it - 8f, MapRail119.etaBottomDp(it), 1f) }
        val h = 900f; assertTrue(MapRail119.etaShown(NavSpec.PEEK_DP.toFloat(), h)); assertTrue(MapRail119.etaShown(h * NavSpec.HALF_FRAC, h))
        assertTrue(MapRail119.etaShown(h * 0.6f, h)); assertFalse(MapRail119.etaShown(h * 0.61f, h)); assertEquals(150, MapRail119.ETA_FADE_MS)
        val r = f("MapRail119.kt"); assertTrue(r.contains("Modifier.offset(y = (rowBottomPadDp - MapRail119.ETA_GAP_DP).dp)"))
        assertTrue(r.contains("derivedStateOf { MapRail119.etaShown(sheetH(), screenHDp) }"))
        assertTrue(f("NavGuide.kt").contains("if (stop != SheetStop.FULL) ProvideSheetH119({ h.value }) { above(stop) }"))
        assertTrue(f("MainActivity.kt").contains("EtaDock119(r, navProg, nowMs, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat(), D95.ATTR_ROW_DP.toFloat(), hz = "))   // vc124: + hazmat border / height arrow
        assertEquals(360f - (140f + 12f) - 8f, MapRail119.etaMaxDp(360f, 140f), 0f) }

    /** B.3: the card never intersects the rose box or the speed sign. */
    @Test fun b3EtaClearsRose() { screens().forEach { s -> assertFalse("$s", MapRail119.intersects(eta(s), rose(s))) }
        listOf(360f, 411f, 480f).forEach { w -> listOf(100f, 140f, 195f).forEach { rr -> assertEquals(MapRail119.etaMaxDp(w, rr), MapRail119.etaMaxInRowDp(w - MapRail119.ROW_END_PAD_DP - rr), 0.001f) } }
        assertFalse(f("MapRail119.kt").contains("clusterRect")) }

    /** B.4 + R-a: alternates >= 15 dE2000 from the active core; R-b idle line thinner than the NAV core. */
    @Test fun b4RouteColours() {
        listOf(Fam119.F.LIGHT, Fam119.F.DARK).forEach { fm -> val l = AltLook119.look(fm)
            assertTrue("$fm ${ThemeCheck.de2000(l.color, Fam119.core(fm))}", ThemeCheck.de2000(l.color, Fam119.core(fm)) >= 15.0); assertEquals(1f, l.opacity, 0f); assertTrue(l.dashed) }
        assertEquals("#5A6270", AltLook119.look(Fam119.F.LIGHT).color); assertEquals("#9AA4B2", AltLook119.look(Fam119.F.DARK).color)
        assertEquals("#FFFFFF", AltLook119.casing(Fam119.F.LIGHT)); assertEquals("#0E1116", AltLook119.casing(Fam119.F.DARK))
        assertEquals(AltLook.look(true), AltLook119.look(Fam119.F.NIGHT)); assertEquals(null, AltLook119.casing(Fam119.F.NIGHT))   // Night Ops unchanged
        assertEquals(listOf(2f, 1.5f), AltLook119.DASH_UNITS.toList())
        val navMin = RouteWidth.STOPS.getValue(RouteClass.NAV).minOf { it.second }; assertTrue(Idle119.CORE_DP < navMin); assertEquals(5f, Idle119.widthDp(), 0f)
        val rl = f("RouteLayers.kt"); assertTrue(rl.contains("\"\$prefix-altcase\"")); assertTrue(rl.contains("\"\$prefix-altdash119\"")); assertTrue(rl.contains("\"idlecase\" to Idle119.widthDp(), \"idle\" to Idle119.CORE_DP"))
        assertTrue(f("MapView.kt").contains(".onEach { AltLook119.mark(it, Fam119.current()) }")) }

    /** V-1: MY PIN idle line Light #8E3A6E / #FFFFFF, Dark #CC79A7 / #0E1116, Night NIGHT_TAN; never #1A1A1A or BUGOUT_RED; dE2000(idle, casing) >= 15. */
    @Test fun v1IdleLine() {
        assertEquals("#8E3A6E", Idle119.color(Fam119.F.LIGHT)); assertEquals("#FFFFFF", Idle119.casing(Fam119.F.LIGHT))
        assertEquals("#CC79A7", Idle119.color(Fam119.F.DARK)); assertEquals("#0E1116", Idle119.casing(Fam119.F.DARK))
        assertEquals(hex(LayersSheet.NIGHT_TAN), Idle119.color(Fam119.F.NIGHT))
        Fam119.F.values().forEach { fm -> val c = Idle119.color(fm); val k = Idle119.casing(fm)
            assertTrue("$fm ${ThemeCheck.de2000(c, k)}", ThemeCheck.de2000(c, k) >= 15.0)
            assertNotEquals("#1A1A1A", c.uppercase()); assertNotEquals(Plans.RED.uppercase(), c.uppercase()) }
        assertTrue(RouteLayers.dashesFor(RouteClass.BUGOUT).none { it.name == Idle119.DASH })   // no BUGOUT core / Outline casing draws it
        val feats = RouteLayers.features(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.01)), PlanLine118.style(Ov(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.01)), MyPinIdleRoute.COLOR, dashed = true, label = "to MY PIN")),
            "r", "to MY PIN", null)
        feats.forEach { Idle119.mark(it, Fam119.F.LIGHT) }; val line = feats.first { it.properties()!!.has("rid") }.properties()!!
        assertEquals("#8E3A6E", line.get("color").asString); assertEquals("#FFFFFF", line.get("idlecase").asString); assertEquals(Idle119.DASH, line.get("dash").asString)
        assertTrue(line.get("idle").asBoolean); assertFalse(line.has("casing")); assertFalse(line.has("bright"))
        assertTrue(f("MapView.kt").contains(".onEach { if (o.kind == null) Idle119.mark(it, Fam119.current()) }")) }

    @Test fun famOfThemes() { val dir = File("src/main/assets/themes"); val th = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok
        assertEquals(Fam119.F.NIGHT, Fam119.of(th.first { ThemeMap.nightOps(it) })); assertEquals(Fam119.F.LIGHT, Fam119.of(th.first { it.id == "davinci" }))
        assertEquals(Fam119.F.DARK, Fam119.of(th.first { it.id == "saxon" })); assertEquals(Fam119.F.DARK, Fam119.of(null)) }

    /** Rail colours: the spec table, other skins from layersSkin with contrast >= 4.5 (asserted here for every shipped theme). */
    @Test fun railInk() { val dir = File("src/main/assets/themes"); val th = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok
        assertEquals(MapRail119.NIGHT, MapRail119.ink(th.first { ThemeMap.nightOps(it) })); assertEquals(MapRail119.LIGHT, MapRail119.ink(th.first { it.id == "davinci" }))
        assertEquals(MapRail119.LIGHT, MapRail119.ink(th.first { it.id == "stock_field_map" })); assertEquals(MapRail119.DARK, MapRail119.ink(th.first { it.id == "saxon" }))
        assertEquals(MapRail119.DARK, MapRail119.ink(th.first { it.id == "stock_dark" }))
        th.forEach { t -> assertTrue(t.file, MapRail119.inkOk(MapRail119.ink(t))) } }

    /** V-2: with + / − dropped, zoom stays reachable through TalkBack custom actions on Layers. Labels per spec. */
    @Test fun v2TalkBackZoom() { val r = f("MapRail119.kt")
        assertTrue(r.contains("if (!plan.zoom) customActions = listOf(CustomAccessibilityAction(MapRail119.LABEL_IN) { onZoomIn(); true }, CustomAccessibilityAction(MapRail119.LABEL_OUT) { onZoomOut(); true })"))
        assertEquals(listOf("Layers", "Zoom in", "Zoom out"), listOf(MapRail119.LABEL_LAYERS, MapRail119.LABEL_IN, MapRail119.LABEL_OUT)) }

    /** V-3: the new code lives in MapRail119.kt; App() only swaps call sites; rose / RoseTap / GpsHub / PiP untouched. */
    @Test fun v3WiringOnly() { val m = f("MainActivity.kt")
        assertFalse(m.contains("MapControls(")); assertFalse(m.contains("EtaChip95(navRoute!!, navProg, nowMs, 220f)"))
        assertTrue(m.contains("BlockIn {   // vc119 B1: right-edge rail (MapRail119)"))
        assertTrue(f("MapRail119.kt").contains("@Composable fun NavRail119(")); assertTrue(f("MapRail119.kt").contains("@Composable fun EtaDock119("))
        assertEquals("3bbde37634f1c3401e94d0437272c4b7", md5("Pip.kt")); assertEquals("17f4b0cfc61134930b09036688b9c3a3", md5("PipPlan96.kt"))
        assertEquals("81fda9b9e546a4ffd9151482b96c5e92", md5("RoseTap.kt")); assertEquals("b3963f6640c2c7ec2b2d86bd70355f6c", md5("GpsHub.kt")) }
}
