package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc132: banner v1..v1-c-d-a, ExitBadge EE-3, steps sheet SS, Why pill, weather chip v1-e, satellite attribution. */
class V132Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    /** Simple width model: ~0.55em per char, inline items at their dp width; [col] dp column, [fs] font scale. */
    private fun fits(col: Float, fs: Float) = Banner132.Fits { ts, sp, lines, cur ->
        val words = Banner132.words(ts.filter { it is Banner132.Tok.W || it is Banner132.Tok.Gold || it is Banner132.Tok.Toll }).split(' ').filter { it.isNotEmpty() }
        val ch = 0.55f * sp * fs; val inl = ts.sumOf { t -> (when (t) { is Banner132.Tok.Shield -> Banner132.shieldWDp(t.ref, if (cur) Banner132.shieldDp(fs) else Banner132.upShieldDp(fs)) + ch
            is Banner132.Tok.Exit -> Banner132.badgeWDp(t.n, Banner132.exitDigitsSp(cur), fs) + ch; else -> 0f }).toDouble() }.toFloat()
        if (words.any { it.length * ch > col }) return@Fits false
        var line = 1; var x = inl.coerceAtMost(col); words.forEach { w -> val ww = (w.length + 1) * ch; if (x + ww > col) { line++; x = ww } else x += ww }
        line <= lines }

    @Test fun shieldedToll() { val t = Banner132.long(Banner132.Src("Take exit 38 onto SH-130 Toll N"))
        assertTrue(t.any { it is Banner132.Tok.Shield && it.ref.num == "130" }); assertTrue(t.any { it is Banner132.Tok.Exit && it.n == "38" })
        assertEquals(Banner132.MARK, (t.last() as Banner132.Tok.Toll).mark); assertFalse(Banner132.words(t).contains("exit 38"))
        assertTrue(Banner132.spoken("Take exit 38 onto SH-130 Toll N").contains("State Highway 130")); assertTrue(Banner132.spoken("Take exit 38 onto SH-130 Toll N").contains("North"))
        assertTrue(Banner132.spoken("Take exit 38 onto SH-130 Toll N").endsWith("toll road")) }
    @Test fun unshieldedTollKeepsGoldName() { val t = Banner132.long(Banner132.Src("Continue on Sam Houston Tollway", "Sam Houston Tollway"))
        assertTrue(t.any { it is Banner132.Tok.Gold && it.s == "Sam Houston Tollway" }); assertTrue(t.last() is Banner132.Tok.Toll) }
    @Test fun longNamesNarrowLandscapeAt15x() {
        val srcs = listOf(Banner132.Src("Take exit 238B toward Martin Luther King Junior Boulevard and Downtown Business District"),
            Banner132.Src("Turn left onto Supercalifragilisticexpialidocious Avenue Northwest"))
        val p = Banner132.plan(srcs, 2, fits(140f, 1.5f))
        assertEquals(Banner132.rowsFor(1.5f, true), 1); assertTrue(p.sp in Banner132.SIZES); assertEquals(1, p.rows.map { p.sp }.distinct().size)
        p.rows.forEach { r -> val w = Banner132.words(r.toks); if (r.ellipsis) { assertEquals(Banner132.FLOOR_SP, p.sp); assertTrue(w.endsWith(Banner132.ELL)) }
            assertFalse("letter per line", w.split(' ').any { it.length == 1 && it != "&" && !Regex("[NSEW]").matches(it) && it != Banner132.ELL }) }
        assertTrue(Banner132.cutWord("Supercalifragilistic", 6).endsWith("…")) }
    @Test fun shrinkChainDollarFirst() { val srcs = listOf(Banner132.Src("Merge onto SH-130 Toll N toward Austin"))
        val p = Banner132.plan(srcs, 2, fits(150f, 1.0f)); if (p.sp < 16 || p.rows[0].tier == Banner132.Tier.COMPACT) assertTrue(p.mark == Banner132.MARK_SHORT || p.sp == 16) }
    @Test fun rowsAndCap() { assertEquals(3, Banner132.rowsFor(1f, false)); assertEquals(2, Banner132.rowsFor(1.3f, false)); assertEquals(1, Banner132.rowsFor(1.5f, false))
        assertEquals(0.26f, Banner132.CAP); assertEquals(0.36f, Banner132.LAND_CAP)
        assertTrue(Banner132.collapse(9, 3, 0.1).rows >= 1)   // UB-1 never hides a next step under 0.2 mi
        assertEquals(0, Banner132.collapse(9, 3, 5.0).rows); assertEquals(12, Banner132.DIGITS_MIN_SP); assertTrue(Banner132.digitsSp(22f, 1f) >= 12f)
        assertEquals(100f, Banner132.stableWidth(100f, 105f)); assertEquals(110f, Banner132.stableWidth(100f, 110f)) }
    @Test fun talkBackReadsThen() { val t = Banner132.spokenBanner("Turn right onto I-35 N", listOf("Take exit 38" to "0.2 mi")); assertTrue(t.contains("Then, in 0.2 mi, Take exit 38")); assertTrue(t.contains("Interstate 35 North")) }
    @Test fun exitBadgeColours() { assertEquals(0xFF0B4F8AL, Banner132.BADGE_FILL); assertEquals(0xFF39FF14L, Banner132.BADGE_DAY); assertEquals(0xFF7CFF4FL, Banner132.BADGE_NIGHT)
        assertEquals(0.85f, Banner132.NIGHT_ALPHA); assertEquals(0xFF8FB8D8L, Banner132.NIGHT_EDGE) }
    @Test fun exitBadgeSingleComposable() { val all = File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name.endsWith(".kt") }.map { it.readText() }
        assertEquals(1, all.sumOf { Regex("""@Composable fun ExitBadge\w*\(exit: String, size""").findAll(it).count() })
        assertTrue(s("Direction126.kt").contains("ExitBadge126(exit: String, modifier: Modifier = Modifier) = ExitBadge132(exit, BadgeSize.STANDALONE"))
        assertTrue(s("BannerUi132.kt").contains("ExitBadge132(t.n, if (current) BadgeSize.INLINE_CURRENT else BadgeSize.INLINE_UP)"))
        assertTrue(s("NavGuide.kt").contains("ExitBadge132(it, BadgeSize.STANDALONE)")) }
    @Test fun sheetNeverEllipsizes() { val b = s("BannerUi132.kt"); val a = b.indexOf("@Composable fun SheetStepText132"); val sh = b.substring(a)
        assertTrue(sh.contains("Banner132.long(")); assertTrue(sh.contains("Int.MAX_VALUE")); assertFalse(sh.contains("Ellipsis")); assertFalse(sh.contains("compact("))
        assertTrue(Banner132.SHEET_SP >= 16); assertFalse(Banner132.long(Banner132.Src("Take exit 238B toward Downtown"), inlineExit = false).any { it is Banner132.Tok.W && it.s.contains(Banner132.ELL) })
        val n = s("NavGuide.kt"); assertTrue(n.contains("SheetStepText132(st, Ink.copy(alpha = pa), i == from, toll = s.toll)")); assertTrue(n.contains("NavSpec.ROW_DP.dp")) }
    @Test fun stepsLiveDistanceAndScroll() { assertEquals(0.4, Steps132.km(3, 3, 2.0, 0.4), 0.0); assertEquals(2.0, Steps132.km(4, 3, 2.0, 0.4), 0.0)
        val n = s("NavGuide.kt"); assertTrue(n.contains("bringIntoViewRequester(curView)")); assertTrue(n.contains("LaunchedEffect(from, stop)")) }
    @Test fun whyPillDismiss() { Why132.reset(); Why132.onReroute(1000L); assertTrue(Why132.visible(2000L, false, false, 5.0))
        assertFalse(Why132.visible(13_001L, false, false, 5.0)); assertFalse(Why132.visible(14_000L, false, false, 5.0)); Why132.tick(14_000L, false, 5.0)   // 12s, then never again for that reroute
        Why132.onReroute(60_000L); assertNull(Why132.reroute)   // 10 min cooldown
        Why132.onReroute(1000L + Why132.COOLDOWN_MS); assertTrue(Why132.visible(1000L + Why132.COOLDOWN_MS + 15_000L, true, false, 5.0))   // TalkBack 20s
        assertFalse(Why132.visible(1000L + Why132.COOLDOWN_MS, false, true, 5.0))   // alerts first
        Why132.dismiss(); assertFalse(Why132.visible(1000L + Why132.COOLDOWN_MS + 1, false, false, 5.0))
        Why132.reset(); Why132.onReroute(0L); assertFalse(Why132.visible(1L, false, false, 0.2)); Why132.reset() }
    @Test fun whyNoCoordinateLogging() { val l = Why126.line(1_700_000_000_000L, "Traffic"); assertFalse(Why132.hasCoord(l)); assertTrue(Why132.hasCoord("30.2672,-97.7431"))
        val w = s("Why132.kt") + s("Why126.kt"); assertFalse(w.contains("BLog")); assertFalse(Regex("""\.lat\b|\.lng\b""").containsMatchIn(s("Why132.kt"))) }
    @Test fun weatherChipRightColumn() { val r = WxPlace132.place(300f, 600f, 800f, 60f, 200f, 150f); assertEquals(WxPlace132.Mode.RIGHT, r.mode); assertEquals(308f, r.topDp)
        assertEquals(WxPlace132.Mode.RIGHT_ICON, WxPlace132.place(300f, 600f, 800f, 90f, null, 150f).mode)
        assertEquals(WxPlace132.Mode.HIDDEN, WxPlace132.place(300f, 350f, 800f, 60f, null, 150f).mode)
        val st = WxPlace132.place(null, null, 800f, 60f, 210f, 150f); assertEquals(WxPlace132.Mode.STACK, st.mode); assertTrue(st.topDp >= 218f) }
    @Test fun satelliteCreditOnMapAndInDialog() { Sat127.Src.values().forEach { assertFalse(SatCredit130.onMap(it)); val h = SatAttrib132.html(it)
            assertTrue(h.startsWith("<a href=\"https://")); assertTrue(h.contains(it.credit.replace("&", "&amp;"))) }
        assertTrue(SatAttrib132.html(Sat127.Src.EOX).contains(Sat127.EOX_LICENSE))
        val sat = s("Sat127.kt"); assertFalse("stray ';' after the credit comment", Regex("""\*/\s*;""").containsMatchIn(sat))
        val m = s("MainActivity.kt").lines(); assertFalse(m.filter { it.contains("ImageryCredit") || it.contains("SatCredit") }.any { Regex(""";\s*;|\)\s*;\s*(//|$)""").containsMatchIn(it) }) }
    @Test fun hardLocks() { fun md5(n: String) = java.security.MessageDigest.getInstance("MD5").digest(File("src/main/java/com/skiiwa/bugout/$n").readBytes()).joinToString("") { "%02x".format(it) }
        assertTrue(md5("RoseTap.kt").startsWith("81fda9b9")); assertTrue(md5("GpsHub.kt").startsWith("b3963f66")); assertTrue(md5("Pip.kt").startsWith("3bbde376")); assertTrue(md5("PipPlan96.kt").startsWith("17f4b0cf")) }
}
