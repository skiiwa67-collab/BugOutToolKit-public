package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.29: Da Vinci REVIEW v0628. LIFE-SAFETY escape rule, caption source fix, route key, route dedupe. */
class V0629Test {
    @Before fun up() { RouteDedup.reset(); Tunables.warnings.clear() }
    @After fun down() = up()
    private val root = java.io.File("src/main")
    private fun md5(f: java.io.File) = java.security.MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    private val labels by lazy { Enc10Art.parse(java.io.File(root, "assets/encyclopedia/enc_10_labels.json").readText()) }
    private val book by lazy { Encyclopedia.parse(java.io.File(root, "assets/" + Encyclopedia.ASSET).readText()) }

    // #1 LIFE-SAFETY: Da Vinci's escape art restored byte-for-byte; standalone mark is his file
    @Test fun e1_escapeArtRestoredAndMarkVerified() {
        assertEquals("7c7017a9d9d63d57452103bab601d270", md5(java.io.File(root, "res/drawable/enc_10_escape.xml")))
        val x = java.io.File(root, "res/drawable/enc_10_escape.xml").readText(); assertFalse(x.contains("crosswind_wind_ref"))
        assertTrue(md5(java.io.File(root, "res/drawable/ic_crosswind_escape.xml")).startsWith("f676575a")) }

    // #2 one escape rule: Step 1 and caption say it; nothing contradicts it
    @Test fun e2_step1AndCaptionSayTheRule() {
        val chem = book.entry("chemical_leak")!!.steps
        assertTrue(chem[0].text.contains(EscapeRule.TEXT))
        assertTrue(Enc10Art.caption(labels, "escape").lowercase().startsWith(EscapeRule.TEXT)) }
    @Test fun e2_noContradictingEscapeGuidance() {
        // Any app text that gives an escape direction with "upwind" must say crosswind first; nothing says go downwind.
        val texts = book.entries.flatMap { e -> e.steps.map { it.text } } + labels.keys.keys.map { Enc10Art.caption(labels, it) }
        texts.filter { it.contains("upwind", true) }.forEach { t ->
            val l = t.lowercase(); assertTrue(t, l.contains("crosswind") && l.indexOf("crosswind") < l.indexOf("upwind")) }
        texts.forEach { t -> assertFalse(t, Regex("\\b(go|move|head|run)\\b[^.]{0,20}\\bdownwind", RegexOption.IGNORE_CASE).containsMatchIn(t)) }
        val app = java.io.File(root, "java/com/skiiwa/bugout").listFiles()!!.filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText() }
        assertFalse(app.contains("Upwind and uphill first")); assertFalse(app.contains("Get out crosswind\"")) }

    // #3 Radiation caption says "Go deep" once
    @Test fun e3_radiationCaptionOnce() { val c = Enc10Art.caption(labels, "branch_radiation")
        assertEquals(c, 1, Regex("go deep", RegexOption.IGNORE_CASE).findAll(c).count())
        labels.keys.keys.forEach { v -> val parts = Enc10Art.caption(labels, v).split(" · ").map { it.lowercase() }
            parts.forEachIndexed { i, p -> parts.forEachIndexed { j, q -> if (j < i) assertFalse("$v: '$p' already said by '$q'", q.contains(p)) } } } }

    // #4 route key rows
    @Test fun e4_routeKeyRows() { val l = LegendKey.ROUTES.map { it.label }
        listOf("Pink dashes", "Amber line", "Red solid: BLOCKED", "route to MY PIN").forEach { k -> assertTrue(k, l.any { it.contains(k) }) }
        assertEquals(RouteState.BLOCKED.color, LegendKey.ROUTES.first { it.label.contains("BLOCKED") }.hex)
        assertTrue(LegendKey.ROUTES.first { it.label.contains("MY PIN") }.dashed) }

    // #5 route dedupe by place, CLOSED hidden behind the open listing or labeled + sorted last
    private fun r(cat: String, name: String, lat: Double, lng: Double, min: Double) = Reach(Hotspot(cat, name, LatLon(lat, lng), "t"), 1.0, min, true)
    @Test fun e5_mlkOnceOpenWins() {
        val rows = RouteDedup.dedupe(listOf(r("nss_shelter", "Martin Luther King Community Center (cap ?, CLOSED)", 32.72465, -97.23523, 10.0),
            r("community", "Martin Luther King Community Center", 32.72948, -97.23441, 12.0), r("school", "Other School", 32.7, -97.2, 5.0)))
        assertEquals(2, rows.size); val mlk = rows.single { it.r.h.name.startsWith("Martin") }
        assertFalse(mlk.closed); assertTrue(mlk.hiddenClosedDup); assertEquals("community", mlk.r.h.cat)
        assertTrue(RouteDedup.label(mlk).contains("CLOSED")) }
    @Test fun e5_onlyClosedKeptLabeledLast() {
        val rows = RouteDedup.dedupe(listOf(r("nss_shelter", "A Rec Center (cap 1, CLOSED)", 32.0, -97.0, 1.0), r("school", "B School", 32.1, -97.1, 9.0)))
        assertEquals(listOf("B School", "A Rec Center (cap 1, CLOSED)"), rows.map { it.r.h.name }); assertTrue(rows[1].closed)
        assertTrue(RouteDedup.label(rows[1]).contains("CLOSED, check before you go")) }
    @Test fun e5_sameNameFarApartStaysTwo() {
        assertEquals(2, RouteDedup.dedupe(listOf(r("rec", "MLK Center", 32.0, -97.0, 1.0), r("rec", "MLK Center", 33.0, -96.0, 2.0))).size)
        RouteDedup.sameKm = 50.0; assertTrue(Tunables.warnings.containsKey("route.dedupSameKm")); assertEquals(50.0, RouteDedup.sameKm, 0.0) }
    @Test fun e5_routeSheetUsesDedupe() { assertTrue(java.io.File(root, "java/com/skiiwa/bugout/MainActivity.kt").readText().contains("RouteDedup.dedupe(routeList")) }

    // #6 Art (concept) still debug-only
    @Test fun e6_artConceptDebugOnly() { val m = java.io.File(root, "java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("Art (concept)")); assertTrue(Regex("BuildConfig\\.DEBUG[^\n]{0,200}Art \\(concept\\)|Art \\(concept\\)[^\n]{0,200}BuildConfig\\.DEBUG").containsMatchIn(m)) }
}
