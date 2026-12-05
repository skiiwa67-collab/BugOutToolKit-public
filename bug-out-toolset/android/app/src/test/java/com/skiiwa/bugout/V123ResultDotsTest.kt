package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc123 (3/4) search result dots: Da Vinci davinci-search-result-dots-v1 AT D.1-D.5, Saxon aa0ade6d D-1..D-3 (AT D.6). Synthetic points only. */
class V123ResultDotsTest {
    private fun src(n: String) = File(listOf("src/main/java/com/skiiwa/bugout", "app/src/main/java/com/skiiwa/bugout").first { File(it).exists() }, n).readText()
    private val me = LatLon(32.7767, -96.7970)
    private fun hits(n: Int) = (0 until n).map { Triple("Place $it, Main St, Dallas", LatLon(me.lat + it * 0.01, me.lng), it * 1000.0) }
    private val c = RouteCol123Contrast::ratio
    private val maps = mapOf(Fam119.F.LIGHT to 0xFFF2EFE9, Fam119.F.DARK to 0xFF0D1B3D, Fam119.F.NIGHT to 0xFF000000)

    @Test fun d1CapTenAndCaption() { Dots123.clear()
        Dots123.show(hits(11)); assertEquals(10, Dots123.shown.size); assertEquals("ABCDEFGHIJ", Dots123.shown.map { it.letter }.joinToString(""))
        assertEquals("Showing 10 on map", Dots123.caption(11)); assertNull(Dots123.caption(10)); assertNull(Dots123.letter(10))
        Dots123.show(hits(3)); assertEquals(3, Dots123.shown.size); assertNull(Dots123.caption(3)); Dots123.clear() }
    @Test fun d1Sizes() {
        assertEquals(28f, Dots123.pinDp(false)); assertEquals(36f, Dots123.pinDp(true)); assertEquals(14f, Dots123.letterSp(false)); assertEquals(18f, Dots123.letterSp(true))
        assertEquals(2f, Dots123.outlineDp(false)); assertEquals(3f, Dots123.outlineDp(true)); assertEquals(48f, Dots123.TAP_DP); assertTrue(Dots123.TIP > 1.2f)   // teardrop, never round
        assertEquals(24f, Dots123.BADGE_DP); assertEquals(16f, Dots123.BADGE_SP); assertEquals(16f, Dots123.LABEL_SP); assertEquals(120f, Dots123.LABEL_MAX_DP) }
    @Test fun d3OutlineNeverUnderTwo() { listOf(false, true).forEach { assertTrue(Dots123.outlineDp(it) >= 2f) }
        assertTrue(src("ResultDots123.kt").contains("Dots123.outlineDp(sel) * dn")) }
    @Test fun d1ShortLabel() { assertEquals("Place 1", Dots123.short("Place 1, Main St, Dallas")); assertEquals("Main St", Dots123.short(" , Main St"))
        val e = Dots123.ellipsize("A very long place name indeed", 12); assertEquals(12, e.length); assertTrue(e.endsWith("…")); assertEquals("Short", Dots123.ellipsize("Short", 12)) }
    @Test fun d5ContrastTable() {
        Fam119.F.values().forEach { f -> val lk = Dots123.look(f, false)
            assertTrue("$f letter", c(Dots123.argb(lk.letter), Dots123.argb(lk.fill)) >= 4.5)
            val m = maps.getValue(f); assertTrue("$f pin vs map", maxOf(c(Dots123.argb(lk.fill), m), c(Dots123.argb(lk.outline), m)) >= 4.5) }
        assertEquals(Dots123.Look("#0072B2", "#FFFFFF", "#FFFFFF"), Dots123.look(Fam119.F.LIGHT, false)); assertEquals(Dots123.Look("#285066", "#D9B98C", "#D9B98C"), Dots123.look(Fam119.F.NIGHT, false)) }
    @Test fun d6NavPinsNeverRouteCore() { Fam119.F.values().forEach { f -> val lk = Dots123.look(f, true); val route = (listOf(Fam119.core(f)) + RouteCol123.Opt.values().map { RouteCol123.hex(it, f) }).map { it.uppercase() }
        assertFalse("$f fill", lk.fill.uppercase() in route); assertTrue("$f letter", c(Dots123.argb(lk.letter), Dots123.argb(lk.fill)) >= 4.5)
        val m = maps.getValue(f); assertTrue("$f vs map", maxOf(c(Dots123.argb(lk.fill), m), c(Dots123.argb(lk.outline), m)) >= 4.5) }
        assertTrue(src("ResultDots123.kt").contains("MapEffects(map: MapLibreMap?, style: Style?, view: android.view.View, me: LatLon?, nav: Boolean)"))
        assertTrue(src("MapView.kt").contains("ResultDots123.MapEffects(map, style, mapView, me, nav != null)")) }
    @Test fun d2SelectionLinks() { Dots123.clear(); Dots123.show(hits(4)); assertEquals(0, Dots123.sel)   // A by default
        val p = Dots123.pickRev; Dots123.select(2, true); assertEquals(2, Dots123.sel); assertEquals(p + 1, Dots123.pickRev)   // pin tap -> card scrolls in
        val s = Dots123.selRev; Dots123.select(1, false); assertEquals(1, Dots123.sel); assertEquals(s + 1, Dots123.selRev)   // card tap -> map eases if off-screen
        Dots123.select(9, true); assertEquals(1, Dots123.sel)
        assertEquals("Result A, Place 0, Main St, Dallas", Dots123.speak(Dots123.Dot('A', "Place 0, Main St, Dallas", me, null)))
        val m = src("MapView.kt"); assertTrue(m.indexOf("ResultDots123.hit(") in 1 until m.indexOf("\"mypins-dot\", \"mypins-count\", \"mypins-label\").firstOrNull()"))   // pins before My Places
        assertTrue(src("ResultDots123.kt").contains("Dots123.select(i, false)")); Dots123.clear() }
    @Test fun d3FitOncePerQuery() { Dots123.clear(); val f0 = Dots123.fitRev; Dots123.show(hits(3)); assertEquals(f0 + 1, Dots123.fitRev)
        Dots123.show(hits(3)); assertEquals(f0 + 1, Dots123.fitRev)   // same results: never re-fit
        Dots123.show(hits(5)); assertEquals(f0 + 2, Dots123.fitRev); assertEquals(6, Dots123.fitPoints(Dots123.shown, me).size); assertEquals(5, Dots123.fitPoints(Dots123.shown, null).size)
        assertEquals(16.0, Dots123.clampZoom(19.0), 0.0); assertEquals(4.0, Dots123.clampZoom(2.0), 0.0); Dots123.clear() }
    @Test fun d3PaddingClearsSheetBannerRose() { val dn = 2f; val w = 1080; val h = 2400
        val banner = Dots123.R(0f, 0f, 1080f, 300f); val sheet = Dots123.R(0f, 1500f, 1080f, 2400f); val rose = Dots123.R(900f, 400f, 1060f, 560f); val edge = Dots123.R(0f, 0f, 32f, 2400f)
        val p = Dots123.pad(w, h, listOf(banner, sheet, rose, edge), dn)
        assertEquals(300 + 32, p.t); assertEquals(900 + 32, p.b); assertEquals(180 + 64, p.r); assertEquals(64, p.l)   // +16dp top/bottom, 32dp + rose box sides; full-height edge strips ignored
        assertEquals(Dots123.Pad(64, 32, 64, 32), Dots123.pad(w, h, emptyList(), dn)) }
    @Test fun d4Clearing() { Dots123.clear(); Dots123.show(hits(3)); val r = Dots123.restoreRev; Dots123.close(); assertTrue(Dots123.shown.isEmpty()); assertEquals(r + 1, Dots123.restoreRev)
        Dots123.close(); assertEquals(r + 1, Dots123.restoreRev)   // nothing up: no restore
        Dots123.show(hits(3)); Dots123.routing(); assertTrue(Dots123.shown.isEmpty()); Dots123.close(); assertEquals(r + 1, Dots123.restoreRev)   // Route: no camera restore
        Dots123.show(hits(2)); Dots123.clear(); assertTrue(Dots123.shown.isEmpty()); assertFalse(Dots123.holdsCam)
        val e = src("ResultDots123.kt"); assertTrue(e.contains("if (p != null && !nav) m.own("))   // D-2: in nav the follow resumes, never the pre-search camera
        assertTrue(e.contains("LaunchedEffect(q.isBlank()) { if (q.isBlank()) Dots123.clear() }")); assertTrue(e.contains("onDispose { Dots123.close() }"))
        assertTrue(src("MapView.kt").contains("if (c != null && Dots123.holdsCam) return@LaunchedEffect")); assertTrue(src("MapView.kt").contains("androidx.compose.runtime.key(Dots123.holdsCam) {"))
        assertTrue(src("Wire86.kt").contains("Dots123.routing(); Wire86.open = null; hooks.onRoute(n, at)")); assertTrue(src("MainActivity.kt").contains("fun go(p: Place) { Dots123.routing(); startPick = p")) }
    @Test fun wiringBothSurfaces() { val m = src("MainActivity.kt"); val w = src("Wire86.kt")
        assertTrue(m.contains("SearchDots123(q, res)")); assertTrue(m.contains("ResultCard123(i, h, 0xFF1A1F27, 0, false)")); assertTrue(m.contains("Dots123.caption(res.size)"))
        assertTrue(w.contains("ResultCard123(i, hit, surf, 0, true)")); assertTrue(w.contains("take(MyPins.INLINE_HITS))   // vc123 (3/4): pins = the cards shown"))
        val v = src("MapView.kt"); assertTrue(v.indexOf("ResultDots123.addLayers(s, fs)") in 1 until v.indexOf("s.addSource(GeoJsonSource(\"me\", pointFc(null)))")) }
    /** Lock: the rose block (43 lines from `val histM`) stays byte-identical (31111473) through vc123. */
    @Test fun roseBlockLocked() { val L = src("MainActivity.kt").split("\n"); val n = L.indexOfFirst { it.startsWith("    val histM = navGood?.km?.let") }; assertTrue(n > 0)
        val b = (L.subList(n, n + 43).joinToString("\n") + "\n").toByteArray(); val md5 = java.security.MessageDigest.getInstance("MD5").digest(b).joinToString("") { "%02x".format(it) }
        assertEquals("31111473595c5546f44320be064b1275", md5) }
}
