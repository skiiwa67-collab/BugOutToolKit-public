package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.87 alt-routes v1.2 (103b229b) + addendum (d65d8270). */
class V0687AltRoutesTest {
    private fun src(f: String) = java.io.File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val main = AltRoutes.Option("m", 35.0, 54.7)

    @Test fun upToThreeEtaAscendingTieShorterThenRouterOrder() {
        val alts = listOf(AltRoutes.Option("slow", 41.0, 60.0), AltRoutes.Option("long", 36.0, 70.0), AltRoutes.Option("short", 36.0, 50.0),
            AltRoutes.Option("x", 39.0, 55.0), AltRoutes.Option("y", 39.0, 55.0))
        assertEquals(listOf("short", "long", "x", "y", "slow"), AltRoutes.order(alts).map { it.id })
        val p = AltRoutes.plan(main, alts, false); assertEquals(3, p.size); assertEquals(listOf("short", "long", "x"), p.map { it.opt.id })
        assertEquals(3, AltRoutes.MAX_ALTS) }

    @Test fun serviceLimitsMaxAlternatesThree() { val j = org.json.JSONObject(java.io.File("src/main/assets/valhalla.json").readText())
        assertEquals(3, j.getJSONObject("service_limits").getInt("max_alternates")) }

    @Test fun line2PriorityFromRouterFlags() { Us.metric = false
        assertEquals("Tolls", AltRoutes.diff(AltRoutes.Option("a", 36.0, 70.0, tolls = true, ferry = true), main))
        assertEquals("Ferry", AltRoutes.diff(AltRoutes.Option("a", 36.0, 70.0, ferry = true), main))
        assertEquals("+5 mi", AltRoutes.diff(AltRoutes.Option("a", 36.0, 54.7 + 5 / Us.MI_PER_KM), main))
        assertEquals("2 mi shorter", AltRoutes.diff(AltRoutes.Option("a", 36.0, 54.7 - 2 / Us.MI_PER_KM), main))
        assertEquals("Highway", AltRoutes.diff(AltRoutes.Option("a", 36.0, 54.8, highway = true), main))
        assertEquals("", AltRoutes.diff(AltRoutes.Option("a", 36.0, 54.8), main)) }

    @Test fun realRouterDataOnly() {   // addendum: flags come from Valhalla summary; absent = not claimed
        val r = RoadRoute(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.1)), 10.0, 12.0, emptyList(), "Valhalla", emptyList())
        val o = AltRoutes.of("a", r); assertFalse(o.tolls || o.ferry || o.highway); assertEquals(12.0, o.min, 0.0)
        val j = """{"trip":{"status":0,"units":"kilometers","legs":[{"shape":"_p~iF~ps|U_ulLnnqC","maneuvers":[]}],"summary":{"length":3.0,"time":300,"has_toll":true,"has_ferry":false}}}"""
        val p = ValhallaJson.parseRoutes(j, emptyList()).single(); assertEquals(true, p.tolls); assertEquals(false, p.ferry); assertNull(p.highway)
        val m = src("MainActivity.kt"); assertTrue(m.contains("engine.routes(req)")); assertTrue(m.contains("AltRoutes.of(\"a\$i\", r)"))
        assertFalse(src("AltRoutes.kt").contains("Random")) }

    @Test fun failureRetryAndEmptyStates() {
        assertEquals("Couldn't load other routes · retry", AltRoutes.FAILED); assertEquals("No other routes found for this trip.", AltRoutes.NONE)
        val m = src("MainActivity.kt"); assertTrue(m.contains("if (got.isEmpty()) { altLoad = AltRoutes.Load.FAILED")); assertTrue(m.contains("testTag(\"alt:retry\")")) }

    @Test fun fastestOnlyIfNoneFasterByMoreThan2NeverBest() {
        assertEquals("Fastest", AltRoutes.mainTag(main, listOf(AltRoutes.Option("a", 33.0, 1.0)), true))
        assertNull(AltRoutes.mainTag(main, listOf(AltRoutes.Option("a", 32.0, 1.0)), true))
        assertFalse(src("AltRoutes.kt").contains("\"Best\"")) }

    @Test fun hazmatV12StringsNoBannedWords() { val s = src("AltRoutes.kt")
        listOf("avoids tolls", "\"Safe", "safe route", "legal").forEach { assertFalse(it, s.contains(it, true)) }
        val m = src("MainActivity.kt"); assertTrue(m.contains("HazmatLines(hzState, hzLines")) }

    /** Chris: callouts never cover the YOU dot or the Fastest tag at fs1.5 (label collision avoidance). */
    @Test fun calloutsNeverCoverYouOrFastestAtFs15() {
        val dens = 2.625f; val fs = 1.5f; val w = 1080f; val h = 2400f; val rnd = java.util.Random(87); var placedAny = 0; var ladder = 0
        repeat(300) {
            val bottom = 300f + rnd.nextFloat() * 400f; val screen = AltRoutes.Box(0f, 0f, w, h - bottom * dens)
            fun pt() = AltRoutes.Pt(rnd.nextFloat() * w, 200f + rnd.nextFloat() * (screen.b - 200f))
            val you = pt(); val dest = pt()
            fun line() = listOf(you, pt(), pt(), dest)
            val mainL = listOf(you, pt(), dest)
            val obs = AltRoutes.chrome(w, h, bottom, dens) + AltRoutes.around(you, AltRoutes.YOU_DP, dens) + AltRoutes.around(dest, AltRoutes.PIN_DP, dens)
            val ts = AltRoutes.size(listOf("Fastest"), fs, dens); val tag = AltRoutes.placeTag(mainL, ts.first, ts.second, obs, screen, dens)
            val youBox = AltRoutes.around(you, AltRoutes.YOU_DP, dens)
            tag?.let { assertFalse("tag over YOU", it.hits(youBox, 0f)) }
            val placed = AltRoutes.place((0 until 3).map { Triple("a$it", line(), "4 min slower" to "Tolls") }, obs + listOfNotNull(tag), screen, fs, dens)
            val boxes = placed.mapNotNull { it.box }; placedAny += boxes.size; ladder += placed.count { it.level != AltRoutes.Level.FULL }
            boxes.forEach { b -> assertFalse("callout over YOU", b.hits(youBox, 0f)); tag?.let { assertFalse("callout over Fastest", b.hits(it, 0f)) }
                obs.forEach { o -> assertFalse("callout over chrome/pin/center/sheet", b.hits(o, 0f)) }
                assertTrue(b.l >= 0 && b.r <= w && b.t >= 0 && b.b <= screen.b) }
            boxes.forEachIndexed { i, a -> boxes.drop(i + 1).forEach { b -> assertFalse("callouts overlap", a.hits(b, 0f)) } } }
        assertTrue(placedAny > 100); assertTrue("fallback ladder used", ladder > 0) }

    @Test fun calloutSizeRules() { val (w, h) = AltRoutes.size(listOf("4 min slower", "Tolls"), 1.5f, 2.625f)
        assertTrue(w <= 200 * 2.625f); assertTrue(h >= 48 * 2.625f)
        assertEquals(listOf(0.50, 0.42, 0.58, 0.35, 0.65, 0.30, 0.70, 0.25, 0.75), AltRoutes.SPOTS) }

    @Test fun previewOnlyAndPickSwaps() { val m = src("MainActivity.kt")
        assertTrue(m.contains("alts = if (AltRoutes.drawAlts(navPreview, false, false, false))"))
        assertTrue(m.contains("navGood = altRoutes[i]; altRoutes = altRoutes.toMutableList().also { it[i] = old }")) }
}
