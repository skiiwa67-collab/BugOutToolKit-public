package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.96 group 2 (Saxon e4 T1, F34, F37): travel mode lives in Search; browse magnifier badge; top-left pill gone. */
class V0696ModeTest {
    private fun src(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private val m = src("MainActivity.kt")
    private data class Win(val w: Float, val fs: Float) { val top = 56f * fs }   // top chrome grows with font scale; the buttons are fixed-dp
    private val wins = listOf(360f, 412f).flatMap { w -> listOf(1.0f, 1.5f).map { Win(w, it) } }
    private fun r(l: Float, t: Float, s: Float) = ModeBadge.R(l, t, l + s, t + s)

    @Test fun badgeWordsAndCd() {
        assertEquals(listOf("On foot", "By bike", "By car", "By semi"), TravelMode.entries.map(ModeIcon::words))
        assertEquals("Search · On foot", ModeBadge.cd(TravelMode.FOOT)); assertEquals("Search · By semi", ModeBadge.cd(TravelMode.SEMI))
        assertEquals(listOf("directions_walk", "directions_bike", "directions_car", "local_shipping"), TravelMode.entries.map(ModeIcon::material))
        TravelMode.entries.forEach { val p = ModeIcon.path(it); assertTrue(p.startsWith("M") && p.endsWith("z")); assertFalse(p.any { c -> c.code > 0x7F }) } }

    @Test fun badgeGeometry() {
        assertEquals(24f, ModeBadge.SIZE_DP); assertEquals(1.5f, ModeBadge.KEYLINE_DP); assertEquals(18f, ModeBadge.GLYPH_DP); assertEquals(28f, ModeBadge.CENTER_DP)
        assertEquals(19.799f, ModeBadge.OFFSET_DP, 0.01f)   // 28dp at 45 degrees toward top-end
        val o = ModeBadge.overlapDp(); assertTrue("overlap $o", o > 0f && o <= ModeBadge.MAX_OVERLAP_DP) }

    /** F34: badge vs the 2D/3D button, Layers, Tools tab hit rect and window edge at 360/412 x fs1.0/1.5, in both browse layouts. */
    @Test fun badgeNeverIntersects() = wins.forEach { (w, fs) -> val t = Win(w, fs).top; val e = Browse3d.END_DP.toFloat(); val g = MapButtons.GAP_DP; val b = MapButtons.BTN_DP
        // plain browse: MapButtonColumn = 64dp 3D/2D hit box, then (8dp further in) Layers and Search, 8dp apart
        val top = t + Browse3d.GAP_DP; val toggle = r(w - e - Nav3d.TOGGLE_HIT_DP, top, Nav3d.TOGGLE_HIT_DP.toFloat())
        val inX = w - e - (Nav3d.TOGGLE_HIT_DP - b) / 2 - b; val layers = r(inX, toggle.b + g, b); val search = r(inX, layers.b + g, b); val mesh = r(inX, search.b + g, b)
        val bb = ModeBadge.rect(search.l, search.t)
        listOf(toggle, layers, mesh).forEach { assertFalse("browse $w/$fs $it vs $bb", bb.hits(it)) }
        assertTrue(bb.r <= w && bb.t >= t)
        // drill browse: RightStack95 = magnifier then the 48dp Tools tab 8dp under it; nothing above but the top chrome
        val mag = r(w - e - b, top, b); val tools = r(mag.l, mag.b + 8f, b); val db = ModeBadge.rect(mag.l, mag.t)
        assertFalse("drill $w/$fs", db.hits(tools)); assertTrue(db.r <= w && db.t >= t)
        // the notice chip / pull-down only exist while navigating, and the badge never shows then
        assertFalse(ModeBadge.show(navActive = true)); assertTrue(ModeBadge.show(navActive = false)) }

    @Test fun noticeSlotOnlyInNav() { val i = m.indexOf("NoticeSlot95("); val gate = m.lastIndexOf("if (navActive && sheet == MapSheet.NONE && navRoute != null", i)
        assertTrue(gate in 0 until i && i - gate < 900) }

    @Test fun badgeIsNotATargetAndKeepsOut() { val k = src("ModeUi96.kt"); val f = k.substringAfter("fun BoxScope.ModeBadge96").substringBefore("/** T1")
        assertFalse(f.contains("clickable")); assertFalse(f.contains("semantics")); assertTrue(f.contains(".keepOut(ModeBadge.KEY)"))
        assertTrue(src("Land.kt").contains("if (mode != null) ModeBadge96(mode)")); assertTrue(src("Land.kt").contains("contentDescription = if (mode != null) ModeBadge.cd(mode) else item"))
        assertTrue(src("Declutter95.kt").contains("if (badge != null) ModeBadge96(badge)"))
        assertTrue(m.contains("badge = if (ModeBadge.show(navActive)) tier else null")); assertTrue(m.contains("searchMode = if (ModeBadge.show(navActive)) tier else null")) }

    @Test fun searchRowReplacesPillAndSheet() {
        assertFalse(m.contains("MapSheet.MODE")); assertFalse(MapSheet.entries.any { it.name == "MODE" }); assertFalse(m.contains("Sheet(\"Travel mode\")"))
        assertFalse(m.contains("+ \" ▾\", color = TC.chipFg"))   // top-left mode pill removed
        assertTrue(m.contains("Text(\"⌕ Places\""))   // Places chip kept (brief)
        assertTrue(m.contains("\"vehicle\" -> Wire86.open = \"search\""))
        assertTrue(m.contains("ModeRow.onPick = { t -> if (t != tier) { RouteGen.next();") && m.contains("tier = t; ModeStore.save(ctx, t) } }"))
        val w = src("Wire86.kt"); val row = w.indexOf("ModeRow96(m, ink"); assertTrue(row > w.indexOf("fun SearchV11") && row < w.indexOf("if (q.isNotBlank()) item { SecCard115(\"Results\"")); assertTrue(w.contains("if (q.isBlank()) ModeRow.current?.let { m -> item { ModeRow96("))   // vc115 F: under the field when blank, Results bottom otherwise
        val k = src("ModeUi96.kt").substringAfter("fun ModeRow96")
        assertTrue(k.contains("TravelMode.entries.forEach")); assertTrue(k.contains("heightIn(min = ModeRow.MIN_DP.dp)")); assertTrue(k.contains("FontWeight.Bold else FontWeight.Normal")); assertTrue(k.contains("\"✓\""))
        assertTrue(ModeRow.MIN_DP >= 56); assertEquals(24, ModeRow.ICON_DP); assertEquals(16, ModeRow.LABEL_SP)
        assertEquals("By car, selected", ModeRow.cd(TravelMode.ENGINE, true)) }

    /** F37: Semi in browse and nav: TruckModeChips render (also without the app bar), first in the FlowRow, clear of the right stack. */
    @Test fun semiChipsBrowseAndNav() {
        assertTrue(ModeChips.semi(false, TravelMode.FOOT, TravelMode.SEMI)); assertTrue(ModeChips.semi(true, TravelMode.SEMI, TravelMode.FOOT))
        assertFalse(ModeChips.semi(true, TravelMode.ENGINE, TravelMode.SEMI)); assertFalse(ModeChips.semi(false, TravelMode.SEMI, TravelMode.FOOT))
        assertTrue(m.contains("(!noBar95 || ModeChips.semi(navActive, navMode, tier))"))
        val fr = m.indexOf("(!noBar95 || ModeChips.semi("); val chips = m.indexOf("if (ModeChips.semi(navActive, navMode, tier) && !navActive) TruckModeChips(truck, if (CaveatOnce.inChips(navActive)) navCaveat()?.takeIf { Toast124.conflict(it) } else null, Modifier.widthIn(max = 360.dp)"   /* vc124 (Chris 11:29): browse only; nav uses Toast124 popups */)
        val places = m.indexOf("Text(\"⌕ Places\""); assertTrue(fr in 0 until chips && chips < places); assertFalse(m.substring(fr, chips).contains("Text("))
        assertTrue(m.contains("Text(\"⌕ Places\"") && m.contains("!noBar95 && !(navActive && sheet == MapSheet.NONE)) Text(\"⌕ Places\""))
        wins.forEach { (w, _) -> val (l, rr) = ModeChips.bandDp(w); val stackL = w - Browse3d.END_DP - MapButtons.BTN_DP; val toggleL = w - Browse3d.END_DP - Nav3d.TOGGLE_HIT_DP
            assertTrue(rr - l <= ModeChips.MAX_W_DP); assertTrue("chips $rr vs stack $stackL", rr + 8f <= stackL && rr + 8f <= toggleL) }
        assertEquals(D95.navPadTopDp(80f, 120f) + 40f, ModeChips.stackTopDp(true, 80f, 120f, 40f), 0f); assertEquals(80f + Browse3d.GAP_DP, ModeChips.stackTopDp(false, 80f, 120f, 40f), 0f) }
}
