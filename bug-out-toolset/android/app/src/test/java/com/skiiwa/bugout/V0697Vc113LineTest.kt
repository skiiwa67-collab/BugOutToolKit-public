package com.skiiwa.bugout

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc113 item 5 (Da Vinci v1-e-c + v1-e-d; Saxon gate A1/A2): the GPS status line. Pure slot math + source guards
 *  (no Robolectric in the test deps, so AT5.23/5.24/5.25 render parts are source/pure checks; device parts are AT5.16 on the Moto G). */
class V0697Vc113LineTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val d = 2.75f                                   // Moto G density
    private fun dp(v: Float) = v * d
    /** Portrait Moto G-like root 385.7 × 860dp; cluster at x 12dp, bottom at y 700dp (synthetic layout numbers, not a location). */
    private fun geo(s: Float = 1f, d3: Boolean = false, pn: Boolean = false, font: Float = 1f, wFullDp: Float = 172.7f, wShortDp: Float? = 102.2f,
                    trail: Rect? = null, amber: Boolean = true, ko: Map<String, Rect> = emptyMap(), badge: Rect? = null, pill: Rect? = null, jit: Float = 0f): LineSlot.Geo {
        val l = dp(12f) + jit; val b = dp(700f)
        val speed = Rect(l - dp(8f), b - dp(179.3f) - dp(8f), l + dp(118f * s) + dp(8f), b + dp(8f))
        val base = mapOf("speed" to speed, MapAttr.KO_ATTRIB to Rect(dp(8f), dp(820f), dp(60f), dp(844f)), MapAttr.KO_SCALE to Rect(dp(250f), dp(100f), dp(330f), dp(120f)))
        return LineSlot.Geo(Rect(l, b - dp(179.3f), l + dp(300f), b), speed, trail, s, d3, pn, d, dp(wFullDp), wShortDp?.let { dp(it) }, dp(GpsLine.heightDp(font)),
            amber, base + ko, badge, pill, dp(385.7f), dp(860f), dp(80f))
    }

    @Test fun heightMath() { assertEquals(19.60f, GpsLine.heightDp(1f), 0.01f); assertEquals(24.88f, GpsLine.heightDp(1.3f), 0.01f)
        assertTrue(2f + GpsLine.heightDp(1.3f) <= D95.ATTR_ROW_DP) }
    @Test fun anchorAndSlot1() { val g = geo(); assertEquals(dp(12f + 126f + 2f), LineSlot.x0(g), 0.5f)   // 128dp from the cluster start
        val sl = LineSlot.choose(g, LineSlot.State(), 0L)!!; assertEquals("1", sl.id); assertEquals(LineSlot.Form.FULL, sl.form) }
    @Test fun slot1bAtScale08() {   // AT5.11-e: 2D -> 150.8dp, 3D -> 137.2dp from the cluster start
        for ((d3, exp) in listOf(false to 150.8f, true to 137.2f)) for (font in listOf(1f, 1.3f)) {
            val sl = LineSlot.choose(geo(s = 0.8f, d3 = d3, font = font), LineSlot.State(), 0L)!!
            assertEquals("1b", sl.id); assertEquals(dp(12f + exp), sl.rect.left, 0.6f) } }
    @Test fun tabGapAtScale1() { for (d3 in listOf(false, true)) for (font in listOf(1f, 1.3f)) {
        val g = geo(d3 = d3, font = font); val t = LineSlot.tab(g); val sl = LineSlot.choose(g, LineSlot.State(), 0L)!!
        assertEquals("1", sl.id); assertTrue((sl.rect.top - t.bottom) / d >= LineSlot.tabGapDp(d3) - 0.01f) } }
    @Test fun trailPushesTheLine() { val tr = Rect(dp(150f), dp(600f), dp(240f), dp(700f))
        val sl = LineSlot.choose(geo(trail = tr, wFullDp = 100f), LineSlot.State(), 0L)!!; assertTrue(sl.rect.left >= tr.right + dp(8f)) }
    @Test fun at517NoFlipUnderJitterAndTicks() { val st = LineSlot.State(); var changes = 0; var last: String? = null
        for (i in 0 until 600) { val j = if (i % 2 == 0) dp(0.5f) else 0f
            val sl = LineSlot.choose(geo(jit = j, trail = Rect(dp(140f) + j, dp(610f), dp(200f) + j, dp(700f))), st, i * 16L)
            if (last != null && sl?.id != last) changes++; last = sl?.id }
        assertEquals(0, changes)
        // per-second text tick: templates make "GPS 11s" and "GPS 59s" the same width
        assertEquals(GpsLine.template("GPS 11s old"), GpsLine.template("GPS 59s old")) }
    @Test fun at517DropAtOnceAndPromoteAfter1000ms() { val st = LineSlot.State()
        assertEquals("1", LineSlot.choose(geo(), st, 0L)!!.id)
        val block = mapOf("chips" to Rect(dp(150f), dp(670f), dp(200f), dp(700f)))
        val dropped = LineSlot.choose(geo(ko = block), st, 16L)!!; assertNotEquals("1", dropped.id)
        assertEquals(dropped.id, LineSlot.choose(geo(), st, 100L)!!.id)          // fits again: candidate starts
        assertEquals(dropped.id, LineSlot.choose(geo(), st, 1099L)!!.id)         // 999 ms: no promotion
        assertEquals("1", LineSlot.choose(geo(), st, 1100L)!!.id) }               // 1000 ms: promotion
    @Test fun portraitNavLadder() {
        assertEquals("P1", LineSlot.choose(geo(pn = true, wFullDp = 172.7f), LineSlot.State(), 0L)!!.id)
        // full No GPS at font 1.3 (382.9dp) does not fit the band -> P2 short
        val g = geo(pn = true, font = 1.3f, wFullDp = 382.9f, wShortDp = 128.1f); assertEquals("P2", LineSlot.choose(g, LineSlot.State(), 0L)!!.id)
        val band = LineSlot.choose(g, LineSlot.State(), 0L)!!.rect; assertTrue((band.bottom - dp(700f)) / d <= D95.ATTR_ROW_DP + 0.01f)
        // pill under the ring takes the left band -> P3 (shifted right)
        val pill = Rect(dp(12f), dp(676f), dp(130f), dp(728f))
        assertEquals("P3", LineSlot.choose(geo(pn = true, wFullDp = 172.7f, pill = pill), LineSlot.State(), 0L)!!.id) }
    @Test fun at519AmberNeverHiddenGrayMay() {
        val wall = mapOf("chips" to Rect(0f, dp(100f), dp(385.7f), dp(860f)))   // stress: everything below the top bar blocked
        assertNull(LineSlot.choose(geo(pn = true, amber = false, ko = wall), LineSlot.State(), 0L))
        val ic = LineSlot.choose(geo(pn = true, font = 1.5f, ko = mapOf("chips" to Rect(0f, dp(560f), dp(385.7f), dp(860f)))), LineSlot.State(), 0L)
        assertNotNull(ic); assertEquals(LineSlot.Form.ICON, ic!!.form) }
    @Test fun at520NeverOverAttribOrBadge() { val badge = Rect(dp(12f + 112.6f), dp(700f - 117.6f), dp(12f + 160.6f), dp(700f - 69.6f))
        for (pn in listOf(true, false)) for (font in listOf(1f, 1.3f, 1.5f)) for (s in listOf(1f, 0.8f)) { val g = geo(pn = pn, font = font, s = s, badge = badge)
            LineSlot.choose(g, LineSlot.State(), 0L)?.let { sl -> listOf(g.obstacles[MapAttr.KO_ATTRIB]!!, badge.inflate(dp(8f)), LineSlot.tab(g)).forEach { o ->
                assertFalse("$pn $font $s ${sl.id}", sl.rect.overlaps(o) && !(o == LineSlot.tab(g) && sl.rect.top - o.bottom >= dp(LineSlot.tabGapDp(g.d3)))) } } } }
    @Test fun at524KeysAndMissingAttribReserve() { assertEquals("scalebar", MapAttr.KO_SCALE); assertEquals("attrib", MapAttr.KO_ATTRIB)
        assertFalse(Regex("\"scalebar\"|\"attrib\"").containsMatchIn(src("GpsLine.kt")))
        val g0 = geo(); val g = LineSlot.Geo(g0.cluster, g0.speedKO, null, 1f, false, false, d, g0.wFull, g0.wShort, g0.hLine, true,
            g0.obstacles - MapAttr.KO_ATTRIB, null, null, g0.rootW, g0.rootH, g0.minTop)
        val r = LineSlot.attribReserve(g)!!; assertFalse(LineSlot.fits(r, g)); assertTrue(src("GpsLine.kt").contains("warn attrib key missing")) }
    @Test fun at525ChipUnchangedWhenAppFixIsRaw() { val now = 50_000_000L
        val ages = listOf<Long?>(null, 0, 1999, 2000, 9999, 10000, 59_000, 61_000, 360_000, 7_200_000)
        for (a in ages) for (finding in listOf(true, false)) for (since in listOf(0L, 9999L, 10000L)) for (mode in GpsMode.entries) for (has in listOf(true, false)) {
            val fixT = a?.let { now - it }   // App fix == GpsHub.fix: same timeMs
            val vc111 = GpsAgeChip.of(a.takeIf { !finding }, since, mode, has)
            val vc113 = GpsAgeChip.of(a.let { raw -> GpsAge.ms(fixT, raw, now) }.takeIf { !finding }, since, mode, has)
            assertEquals(vc111, vc113) } }
    @Test fun shortForms() {
        assertEquals("⚠ No GPS", GpsLine.short(GpsAgeChip.Chip("⚠ No GPS · showing last known", GpsAgeChip.Tone.AMBER)))
        assertEquals("⚠ GPS 6 min old", GpsLine.short(GpsAgeChip.Chip("⚠ Saver · GPS 6 min old", GpsAgeChip.Tone.AMBER)))
        assertNull(GpsLine.short(GpsAgeChip.Chip("GPS 4s old", GpsAgeChip.Tone.GRAY))) }
    @Test fun wiringAndGuards() {
        val ui = src("GpsUi.kt"); val ma = src("MainActivity.kt"); val sd = src("SpeedDial.kt")
        assertTrue(ui.contains("fun GpsAgeChipUi(appFix: GpsFix?, modifier: Modifier = Modifier)"))
        assertTrue(ui.contains("GpsAgeChip.of(GpsHub.ageMs(now).let { raw -> GpsAge.ms(appFix?.timeMs, raw, now) }.takeIf { !GpsHub.finding },"))
        assertTrue(ui.contains("now - GpsHub.startedAtMs, GpsHub.mode, appFix != null || GpsHub.fix != null) ?: return"))
        assertTrue(ui.contains("k(MapAttr.KO_ATTRIB))")); assertTrue(ma.contains("GpsAgeChipUi(fix, Modifier.align"))
        assertTrue(ma.contains("Box(Modifier.onGloballyPositioned { GpsLine.setCluster(it.boundsInRoot()) }) { ScaledCluster("))
        assertTrue(ma.contains("onTrailBox = GpsLine.onTrail, headSrc = dialSrc, noFix = noFix && l88.on)")); assertTrue(src("GpsLine.kt").contains("setTrail(c.boundsInRoot().takeIf { it.width > 0f })"))
        // A1-MF2: the only SpeedDial.kt change is the param + one statement in the existing lambda
        assertTrue(sd.contains("onTrailBox: ((androidx.compose.ui.layout.LayoutCoordinates) -> Unit)? = null, trailing: @Composable () -> Unit = {})"))
        assertTrue(sd.contains("placesBox = it.boundsInWindow().let { r -> NoFixPill.Box(r.left, r.top, r.right, r.bottom) }; onTrailBox?.invoke(it) }"))
        assertEquals(2, Regex("onTrailBox").findAll(sd).count())
        // A1-MF3 / AT5.23 source guard: the holder is read only in GpsLine.kt
        File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name != "GpsLine.kt" }.forEach { f ->
            assertFalse(f.name, Regex("trailRect|clusterRect").containsMatchIn(f.readText())) }
        // B6 :161 untouched (Ada's line 83 literal)
        assertTrue(ma.contains("val gpsStale = fix?.stale(nowMs) == true && (GpsHub.ageMs(nowMs) ?: Long.MAX_VALUE) > GpsFix.STALE_MS"))
        // debug hooks gated
        assertTrue(src("GpsLine.kt").contains("fun debugHooks(state: String?, off: Boolean) { if (!BuildConfig.DEBUG) return"))
        assertTrue(ma.contains("if (BuildConfig.DEBUG) GpsLine.debugHooks("))
        // the line takes no taps; TalkBack Polite full text; keep-out on the placed child
        val gl = src("GpsLine.kt"); assertFalse(gl.contains("clickable")); assertTrue(gl.contains("liveRegion = LiveRegionMode.Polite")); assertTrue(gl.contains("sem.keepOut(GpsLine.KEY)")) }
}
