package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.95 drill-screen declutter (Da Vinci v1 + errata 1-3, Saxon e3 Soft-PASS): T15-T18, T21-T24 glyph, T26, T27 and the Q8c lint. */
class V0695DeclutterTest {
    private fun main(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private fun ko(id: String, lethal: Boolean, level: Int = if (lethal) 3 else 1) = NoticeStack.Item(id, id, lethal, level)
    @After fun reset() { NoticeStack.lethalReshowMin = 10.0 }

    // ── T15 / F22: the collapsed chip names every lethal item; +N counts non-lethal only; never count-only ──
    @Test fun t15_twoLethal() { val items = listOf(ko("Tornado Warning", true), ko("Flash Flood Warning", true), ko("Wind Advisory", false))
        assertEquals("⛔ Tornado Warning · ⛔ Flash Flood Warning +1", NoticeStack.chip(items))
        val cd = NoticeStack.describe(items); assertTrue(cd, cd.contains("Tornado Warning") && cd.contains("Flash Flood Warning") && cd.contains("plus 1 other notice")) }
    @Test fun t15_threeLethal() { val items = listOf(ko("A Warning", true), ko("B Warning", true), ko("C Warning", true), ko("x", false), ko("y", false))
        val chip = NoticeStack.chip(items); assertEquals("⛔ A Warning · ⛔ B Warning · ⛔ C Warning +2", chip)
        assertFalse("wraps at word breaks: no NBSP", chip.contains('\u00A0'))
        listOf("A Warning", "B Warning", "C Warning").forEach { assertTrue(it, NoticeStack.describe(items).contains(it)) }
        assertEquals("all lethal: no +N", "⛔ A Warning · ⛔ B Warning", NoticeStack.chip(items.take(2))) }
    @Test fun t15_nonLethalOnly() { assertEquals("ⓘ 2 notices", NoticeStack.chip(listOf(ko("x", false), ko("y", false))))
        assertTrue(NoticeStack.autoFade(listOf(ko("x", false)), 8_000)); assertFalse("lethal never auto-fades", NoticeStack.autoFade(listOf(ko("x", false), ko("L", true)), 600_000)) }
    @Test fun t15_chipWrapsAt48dpNoClip() { val s = main("Declutter95.kt"); val i = s.indexOf("else Text(NoticeStack.chip(items)"); assertTrue(i > 0)
        val chip = s.substring(i, s.indexOf("testTag(\"notice:chip\")", i))
        assertTrue(chip.contains("heightIn(min = 48.dp)")); assertTrue(chip.contains("NoticeStack.describe(items)"))
        listOf("maxLines", "Ellipsis", "TextOverflow", "softWrap = false").forEach { assertFalse("chip: $it", chip.contains(it)) } }

    // ── T16 / F23: lethal re-expands EVERY interval while still active; the user can re-collapse; tunable 5/30 ──
    @Test fun t16_twoCycles() { val s = NoticeStack.State(); val l = ko("Tornado Warning", true); val m = 60_000L
        assertTrue("new → expanded", NoticeStack.expanded(s, l, 0)); NoticeStack.collapse(s, listOf(l), 0)
        assertFalse(NoticeStack.expanded(s, l, 9 * m)); assertTrue("cycle 1", NoticeStack.expanded(s, l, 10 * m))
        NoticeStack.collapse(s, listOf(l), 10 * m); assertFalse("re-collapse sticks", NoticeStack.expanded(s, l, 15 * m))
        assertTrue("cycle 2", NoticeStack.expanded(s, l, 20 * m)) }
    @Test fun t16_matrix() { val s = NoticeStack.State(); val m = 60_000L; val w = ko("Wind", false, 1)
        NoticeStack.collapse(s, listOf(w), 0); assertFalse("same-level / ETA update no-op", NoticeStack.expanded(s, w, 60 * m))
        assertTrue("upgrade re-expands", NoticeStack.expanded(s, w.copy(level = 2), m))
        val gone = ko("L", true).copy(active = false); NoticeStack.collapse(s, listOf(gone), 0); assertFalse("not Here/Route → no reminder", NoticeStack.expanded(s, gone, 60 * m))
        val l = ko("L2", true); NoticeStack.collapse(s, listOf(l), 0)
        NoticeStack.lethalReshowMin = 5.0; assertTrue(NoticeStack.expanded(s, l, 5 * m))
        NoticeStack.lethalReshowMin = 30.0; assertFalse(NoticeStack.expanded(s, l, 29 * m)); assertTrue(NoticeStack.expanded(s, l, 30 * m)) }

    // ── T17 / T24 glyph (F24): pin-with-slash differs from no-entry in grayscale (mean |Δluma| ≥ 40/255) ──
    private fun luma(c: Long) = 0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)
    @Test fun t24_glyphGrayscale() { val a = GpsBadge.raster(GpsBadge::glyph); val n = GpsBadge.raster(GpsBadge::noEntry)
        val disc = GpsBadge.raster { x, y -> (x - 10) * (x - 10) + (y - 10) * (y - 10) <= 81f }
        assertFalse("raster differs", a.contentEquals(n))
        for (bg in listOf(0.0, 128.0, 255.0)) { var t = 0.0
            for (i in 0 until 400) { val ba = if (a[i]) 0.0 else luma(NoticeStack.WARN_AMBER); val bn = if (n[i]) luma(NoticeStack.LETHAL_BG) else if (disc[i]) 255.0 else bg; t += kotlin.math.abs(ba - bn) }
            assertTrue("bg $bg Δluma ${t / 400}", t / 400 >= 40.0) }
        assertTrue("diagonal slash", (3..16).all { a[it * 20 + it] }) }
    @Test fun t17_badge() { assertEquals(GpsBadge.Kind.NO_FIX, GpsBadge.kind(false, false, false)); assertEquals(GpsBadge.Kind.STALE, GpsBadge.kind(true, true, false))
        assertEquals(GpsBadge.Kind.NONE, GpsBadge.kind(true, false, false)); assertEquals(GpsBadge.Kind.NO_FIX, GpsBadge.kind(true, false, true))
        assertEquals("No GPS, showing last known, as of 8:31 AM", GpsBadge.describe(GpsBadge.Kind.NO_FIX, "8:31 AM"))
        val r = Dial.DIAM_DP / 2f; val (cx, cy) = GpsBadge.centerDp(); val d = kotlin.math.hypot(cx - r, cy - r)
        assertTrue("badge outside the ring with ≥8dp clearance ($d)", d - GpsBadge.SIZE_DP / 2f >= r + 8f)
        assertTrue("48dp hit", GpsBadge.HIT_DP >= 48)
        val m = main("MainActivity.kt"); assertTrue("dial no-fix pill only in landscape", m.contains("noFix = noFix && l88.on"))
        assertTrue("browse GPS chip kept", m.contains("GpsAgeChipUi")) }

    // ── T18 / F4: every old app-bar row is reachable in its tap count; the ⋮ items stay ≤ 2 taps ──
    @Test fun t18_reach() { assertTrue(ToolsMenu.REACH.all { it.taps <= (if (it.home.startsWith("Settings ›")) 3 else 2) })   // 0.6.97: gate e6f 6f §3 homes in Settings are 3 taps
        val ids = ToolsMenu.items(true, true, true, true, true, false, "Car").map { it.id }
        listOf("view", "layers", "vehicle", "truck", "places", "data", "incident", "version", "enc", "reports", "docs", "plans", "art").forEach { assertTrue(it, it in ids) }   // 0.6.97: gap rows kept
        ToolsMenu.WITHDRAWN.forEach { assertFalse(it, it in ids) }
        val off = ToolsMenu.items(false, false, false, false, false, true, "Car").map { it.id }
        listOf("reset", "incident", "enc", "art", "truck").forEach { assertFalse(it, it in off) }
        assertTrue(ToolsMenu.items(false, false, false, false, false, true, "Car").first().label.contains("3D"))
        val m = main("MainActivity.kt"); listOf("\"reports\" ->", "\"docs\" ->", "\"plans\" ->", "\"incident\" ->").forEach { assertTrue(it, m.contains(it)) }
        assertTrue("incident pinned in BUG_OUT", m.contains("if (phase == Phase.BUG_OUT) incident else null")) }
    @Test fun t18_scope() { assertFalse("browse keeps the app bar", D95.noAppBar(Screen.MAP, false, false))
        assertTrue(D95.noAppBar(Screen.MAP, true, false)); assertTrue(D95.noAppBar(Screen.MAP, false, true)); assertFalse(D95.noAppBar(Screen.HOME, true, true))
        assertEquals(DrillBanner.LINE2, D95.drillLine2(false)); assertEquals(DrillBanner.LINE2 + " · 911…", D95.drillLine2(true))
        assertFalse("DEBUG tag is dev-only: no fakes literal in main", main("Declutter95.kt").contains("DEBUG demo data")) }

    // ── T21 / Q8a: one End at PEEK (EndTwoTap); portrait SlimBar gone, landscape kept; ArrivedBar kept ──
    @Test fun t21_singleEnd() { val m = main("MainActivity.kt"); assertTrue(m.contains("else if (l88.on) SlimBar("))
        assertTrue("ArrivedBar + gate kept", m.contains("ArrivalGate.arrived(") && m.contains("ArrivedBar("))
        assertTrue(main("NavGuide.kt").contains("EndTwoTap(armed")) }

    // ── T22 / Q8b: no plate off the viewport edge; off-screen points hide ──
    @Test fun t22_plates() { val lo = 48f; val hi = 900f
        for (x in listOf(-50f, 0f, 40f, 300f, 880f, 1080f, 1200f)) { val half = 120f; val s = PlateEdge.shiftPx(x, half, lo, hi)
            assertTrue("x=$x", x + s - half >= lo - 0.01f && x + s + half <= hi + 0.01f) }
        assertEquals("right", PlateEdge.anchor(880f, 120f, lo, hi)); assertEquals("left", PlateEdge.anchor(60f, 120f, lo, hi)); assertEquals("center", PlateEdge.anchor(400f, 120f, lo, hi))
        assertFalse(PlateEdge.visible(-1f, 10f, 1080f, 2000f)); assertTrue(PlateEdge.visible(10f, 10f, 1080f, 2000f))
        assertEquals("rightStack", D95.endPadKey(true)); assertEquals("chips", D95.endPadKey(false))
        assertTrue(main("MapView.kt").contains("D95.endPadKey(navNow.value)")) }

    // ── T23 / Q8c: TEST · prefix is never stripped; no isTest = true outside debug; drill samples carry DRILL · ──
    @Test fun t23_labels() { assertEquals("TEST · Flood", TestHazards.label("Flood (TEST)", true)); assertEquals("TEST · SOS", TestHazards.label("TEST · SOS", true))
        assertEquals("Flood", TestHazards.label("Flood", false))
        val h = Hazard("SOS", LatLon(0.0, 0.0), 0.1, lethal = true, isTest = true); assertEquals("TEST · SOS", NoticeStack.of(h).name)
        assertEquals("TEST · SOS", TestHazards.of(h).name)
        assertTrue(DrillHazards.label("Bridge").startsWith("DRILL · ")); assertEquals("DRILL · Bridge", DrillHazards.label("DRILL · Bridge")) }
    @Test fun t23_shotOverrideAndLint() { val dbg = File("src/debug/java/com/skiiwa/bugout/ShotOverride.kt").readText()
        val made = Regex("Hazard\\(([^()]|\\([^()]*\\))*\\)").findAll(dbg.substring(dbg.indexOf("fun hazards()"))).map { it.value }.filter { it.startsWith("Hazard(TestHazards") || it.startsWith("Hazard(\"") }.toList()
        assertTrue(made.isNotEmpty()); made.forEach { assertTrue(it, it.contains("isTest = true") && it.startsWith("Hazard(TestHazards.label(")) }
        listOf("main", "release").forEach { d -> File("src/$d").walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            assertFalse("${f.path}: isTest = true", Regex("isTest\\s*=\\s*true").containsMatchIn(f.readText())) } }
        assertFalse("\" (TEST)\" no longer produced", dbg.contains("\" (TEST)\"")) }

    // ── T26 / F26: tab ladder at 320/360/412 × fs1.0/1.3/1.5/2.0 (Roboto-ish advance 0.56 em; device check in Roboto) ──
    /** Roboto Regular advances in em (units/2048), enough for the tab labels; the device check measures real Roboto. */
    private val adv = mapOf('H' to .713f, 'M' to .872f, 'G' to .680f, 'R' to .630f, 'S' to .594f, 'o' to .570f, 'm' to .876f, 'e' to .529f, 'a' to .544f, 'p' to .561f,
        'r' to .338f, 'u' to .551f, 't' to .327f, 'i' to .243f, 'n' to .552f, 'g' to .560f, 's' to .516f)
    private val roboto: (String, Float) -> Float = { s, dp -> s.sumOf { (adv[it] ?: .56f).toDouble() }.toFloat() * dp }
    @Test fun t26_ladder() { val infeasible = mutableListOf<String>()
        for (w in listOf(320f, 360f, 412f)) for (fs in listOf(1.0f, 1.3f, 1.5f, 2.0f)) { val p = TabFit95.plan(w, fs, roboto)
            assertTrue("$w×$fs keeps Map/Route/Home", p.tabs.containsAll(listOf(Screen.HOME, Screen.MAP, Screen.ROUTE)))
            assertTrue(p.tabs == TabFit95.FIVE || p.tabs == TabFit95.FOUR)
            val cell = w / (p.tabs.size + 1); val labels = p.tabs.map { Declutter.tabLabel(it) } + "Contacts"
            if (p.fits) { assertTrue("$w×$fs floor", p.textDp >= maxOf(0.9f * 16f * fs, 14f * fs) - 0.01f)
                labels.forEach { assertTrue("$w×$fs $it", roboto(it, p.textDp) <= cell - 2 * p.padDp + 0.01f) } } else infeasible += "${w.toInt()}×$fs"
            assertEquals(p.textDp / fs, p.sp(fs), 0.001f) }
        println("T26 below-floor (one line, shrunk, never clipped): $infeasible")
        assertTrue("fs1.0 fits at every width: $infeasible", infeasible.none { it.endsWith("×1.0") }) }
    @Test fun t26_steps() { val wide = TabFit95.plan(600f, 1f, roboto); assertEquals(TabFit95.FIVE, wide.tabs); assertEquals(TabFit95.PAD_DP, wide.padDp); assertEquals(16f, wide.textDp)
        val tight = TabFit95.plan(412f, 1.5f, roboto); assertTrue(tight.padDp == TabFit95.PAD_MIN_DP || tight.tabs.size == 4)
        val m = main("MainActivity.kt"); val i = m.indexOf("Text(label, fontSize = tabPlan.sp("); assertTrue(i > 0); val t = m.substring(i, m.indexOf("\n", i))
        assertTrue(t.contains("maxLines = 1") && t.contains("softWrap = false")); assertFalse(t.contains("TextOverflow")) }

    // T26 render check: a label that drew wider than its box widens the measure (only grows, capped) so the next plan shrinks/steps
    @Test fun t26_renderCorrection() { assertEquals(1f, TabFit95.corrected(1f, 200f, 204f)); assertEquals(1f, TabFit95.corrected(1f, 204f, 204f))
        val c = TabFit95.corrected(1f, 210f, 204f); assertTrue(c > 210f / 204f); assertEquals(TabFit95.CORR_MAX, TabFit95.corrected(1.4f, 300f, 204f))
        val p0 = TabFit95.plan(387.4f, 1.3f, roboto); val p1 = TabFit95.plan(387.4f, 1.3f) { s, t -> c * roboto(s, t) }
        assertTrue(p1.tabs.size <= p0.tabs.size && (p1.tabs.size < p0.tabs.size || p1.textDp <= p0.textDp))
        assertTrue(main("MainActivity.kt").contains("TabFit95.corrected(TabFit95.corr.value")) }

    // ── e4: Route options duration uses Eta.fmt (MainActivity Route options row), same as the ETA chips ──
    @Test fun e4_routeOptionsEtaFmt() { assertEquals("2 h 4 min", Eta.fmt(124.0)); assertEquals("12 min", Eta.fmt(12.0)); assertEquals("1 h", Eta.fmt(60.2))
        val m = main("MainActivity.kt"); assertTrue(m.contains("Text(Eta.fmt(o.min), color = ink, fontSize = 20.sp")); assertFalse(m.contains("Text(\"\${o.min.roundToInt()} min\"")) }

    // ── ETA chip render check (never cut): a rendered overflow drops to the next shorter option; the clock alone always stays ──
    @Test fun etaChip_renderFallback() { val o = listOf("ETA 9:33 AM · 12 min", "9:33 AM · 12 min", "9:33 AM")
        assertEquals(0, EtaChip95.nextSkip(0, 1, false, 3)); assertEquals(2, EtaChip95.nextSkip(0, 1, true, 3)); assertEquals(2, EtaChip95.nextSkip(2, 2, true, 3))
        assertEquals(listOf("9:33 AM"), EtaChip95.from(o, 2)); assertEquals(listOf("9:33 AM"), EtaChip95.from(o, 9)); assertEquals(o, EtaChip95.from(o, 0))
        assertEquals("9:33 AM", EtaChip95.pick(EtaChip95.from(o, 2), 1f) { it.length.toFloat() })
        assertTrue(main("Declutter95.kt").contains("onTextLayout = { l -> skip = EtaChip95.nextSkip(")) }

    // ── T27 / F25: MY PIN label never dropped; nearest free side above → end → start → below; never on a keep-out ──
    @Test fun t27_pinSide() { val order = PinSide95.Side.values().toList(); assertEquals(listOf(PinSide95.Side.ABOVE, PinSide95.Side.END, PinSide95.Side.START, PinSide95.Side.BELOW), order)
        for (wDp in listOf(360f, 412f)) for (fs in listOf(1.0f, 1.5f)) for (pull in listOf(false, true)) for (tools in listOf(false, true)) {
            val dn = 2.625f; val vw = wDp * dn; val vh = 760f * dn
            fun r(l: Float, t: Float, rr: Float, b: Float) = PinSide95.R(l * dn, t * dn, rr * dn, b * dn)
            val kos = listOf(r(0f, 0f, wDp, if (pull) 260f * fs else 120f * fs), r(wDp - (if (tools) 226f else 64f), 180f, wDp - 8f, if (tools) 560f else 300f), r(0f, 600f, wDp, 760f), r(8f, 520f, 160f, 600f))
            val tw = 12f * fs * dn * 3.9f; val th = 12f * fs * dn * 1.3f; var placed = 0
            var y = 0f; while (y <= vh) { var x = 0f; while (x <= vw) {
                val free = order.filter { s -> val q = PinSide95.rect(s, x, y, tw, th, dn); q.l >= 0 && q.t >= 0 && q.r <= vw && q.b <= vh && kos.none { it.hits(q) } }
                val side = PinSide95.side(x, y, tw, th, dn, kos, vw, vh)
                if (free.isNotEmpty()) { assertEquals("$wDp fs$fs pull=$pull tools=$tools ($x,$y)", free.first(), side); placed++ }
                x += 20f * dn }; y += 20f * dn }
            assertTrue(placed > 0) }
        assertTrue("label offset follows the side", main("MapView.kt").contains("PinSide95.offsetEm(side")) }
}
