package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V133Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    @Test fun satCreditNeverOnMap() { Sat127.Src.values().forEach { assertFalse(SatCredit130.onMap(it)) }
        assertTrue(s("Sat127.kt").contains("if (!SatCredit130.onMap(src)) return"))
        // the only "satCredit" tag sits behind the onMap gate; nothing else on the map carries it
        val all = File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name.endsWith(".kt") && it.readText().contains("testTag(\"satCredit\")") }.map { it.name }
        assertEquals(listOf("Sat127.kt"), all)
        assertFalse(s("MapView.kt").contains("attribution = SatAttrib132"))
        assertTrue(s("MainActivity.kt").contains("ImageryCredit133(Sat127.on, Sat127.src(fix?.at))")) }
    @Test fun satLinksInPopOut() { assertTrue(SatLinks133.links(false, Sat127.Src.USGS).isEmpty())
        assertEquals("https://www.usgs.gov/the-national-map", SatLinks133.links(true, Sat127.Src.USGS).single().url)
        val e = SatLinks133.links(true, Sat127.Src.EOX).map { it.url }; assertEquals(listOf("https://cloudless.eox.at", "https://creativecommons.org/licenses/by/4.0/"), e)
        assertTrue(SatLinks133.links(true, Sat127.Src.EOX).any { it.label == "CC BY 4.0" }) }
    @Test fun bannerKeyedOnRoute() { val b = s("BannerUi132.kt")
        listOf("remember(r, i, fs, land)", "remember(r, i) {", "remember(r, i, col.rows)", "remember(r, i, wDp.toInt(), fs, col)").forEach { assertTrue(it, b.contains(it)) }
        assertFalse(Regex("""remember\(i[,)]""").containsMatchIn(b)) }
    @Test fun sheetBadgeEveryExitRow() { assertEquals("15A", Sheet133.exit("Take exit 15A on the right onto 377 N toward Denton."))
        val g = s("NavGuide.kt"); assertTrue(g.contains("Sheet133.exit(st)?.let { ExitBadge132(it, BadgeSize.STANDALONE) }")); assertFalse(g.contains("if (i == from) Direction126.exitOf(st)"))
        assertTrue(s("BannerUi132.kt").contains("ExitBadge132(t.n, if (current) BadgeSize.INLINE_CURRENT else BadgeSize.INLINE_UP)")) }
    @Test fun chisholmTrailToll() { val t = Banner132.long(Banner132.Src("Keep right to stay on CTP/Chisholm Trail Pkwy toward Dallas."))
        assertTrue(t.any { it is Banner132.Tok.Toll })
        assertTrue(Banner132.long(Banner132.Src("Continue on Main Street", toll = true)).any { it is Banner132.Tok.Toll })
        assertFalse(Banner132.long(Banner132.Src("Continue on Main Street")).any { it is Banner132.Tok.Toll })
        val r = ValhallaJson.parseRoute("""{"trip":{"status":0,"units":"kilometers","legs":[{"shape":"","maneuvers":[{"instruction":"Keep right","length":1.0,"time":60,"toll":true},{"instruction":"Turn left","length":1.0,"time":60}]}],"summary":{"length":2.0,"time":120}}}""", emptyList())!!
        assertTrue(r.steps[0].toll); assertFalse(r.steps[1].toll) }
    @Test fun whyPillCooldownOnlyWhenShown() { Why132.reset(); Why132.onReroute(0L); assertFalse(Why132.visible(1L, false, false, 0.2)); Why132.tick(2L, false, 0.2)
        Why132.onReroute(60_000L); assertNotNull("suppressed pill must not start the cooldown", Why132.reroute)
        assertTrue(Why132.visible(61_000L, false, false, 5.0))
        assertTrue(Why132.answer(null, "Traffic")); assertFalse("double tap", Why132.answer(null, "Traffic"))
        Why132.onReroute(120_000L); assertNull(Why132.reroute)   // shown -> cooldown
        Why132.reset(); Why132.onReroute(121_000L); assertNotNull(Why132.reroute); Why132.reset()
        assertTrue(s("MainActivity.kt").contains("hzSheet = false; navGen.incrementAndGet(); Why132.reset()"))
        assertFalse(s("Why132.kt").substringBefore("object WxPlace132").contains("System.currentTimeMillis()) }")) }
    @Test fun widthShrinkAlwaysTaken() { assertEquals(95f, Banner132.stableWidth(100f, 95f)); assertEquals(100f, Banner132.stableWidth(100f, 105f)); assertEquals(110f, Banner132.stableWidth(100f, 110f)) }
    @Test fun whyLogSkipsCoordinates() { assertTrue(s("Why126.kt").contains("if (a != SKIP && c != null && !Why132.hasCoord(l))"))
        assertTrue(Why132.hasCoord(listOf("1", "32.7555,-97.3308", "Traffic").joinToString(","))); assertFalse(Why132.hasCoord(Why126.line(1_700_000_000_000L, "Traffic"))) }
}
