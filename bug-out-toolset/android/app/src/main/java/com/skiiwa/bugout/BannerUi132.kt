package com.skiiwa.bugout

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

/** vc132: ONE exit badge (EE-3). Banner rows draw it INLINE in place of "exit 38"; the steps sheet keeps the big STANDALONE badge. */
enum class BadgeSize { INLINE_CURRENT, INLINE_UP, STANDALONE }

@Composable fun ExitBadge132(exit: String, size: BadgeSize, modifier: Modifier = Modifier) {
    val night = Fam119.current() == Fam119.F.NIGHT; val sh = RoundedCornerShape(if (size == BadgeSize.STANDALONE) 6.dp else 4.dp)
    val txt = if (night) Color(Banner132.BADGE_NIGHT).copy(alpha = Banner132.NIGHT_ALPHA) else Color(Banner132.BADGE_DAY)
    val sp = when (size) { BadgeSize.STANDALONE -> Direction126.BADGE_SP; BadgeSize.INLINE_CURRENT -> Banner132.EXIT_DIGITS_SP; BadgeSize.INLINE_UP -> Banner132.DIGITS_MIN_SP }
    val base = if (size == BadgeSize.STANDALONE) modifier.heightIn(min = Direction126.BADGE_MIN_DP.dp) else modifier.fillMaxSize()
    val edged = if (night) base.border(1.dp, Color(Banner132.NIGHT_EDGE), sh) else base
    Box(edged.background(Color(Banner132.BADGE_FILL), sh).padding(horizontal = if (size == BadgeSize.STANDALONE) 10.dp else 3.dp).testTag("nav:exitBadge")
        .semantics { contentDescription = "Exit $exit" }, contentAlignment = Alignment.Center) {
        Text(Banner132.badgeText(exit), color = txt, fontSize = sp.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            style = TextStyle(shadow = if (night) Shadow(Color.Black.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(0f, 1f), 1f) else null)) } }

/** vc132 shield: the map art; Night Ops dims it to 85%. Digits >= 12sp (BS-1); the content description is the full ref. */
@Composable fun Shield132(p: Direction126.Part.Ref, hDp: Float) {
    val d = LocalDensity.current.density; val fs = LocalDensity.current.fontScale; val night = Fam119.current() == Fam119.F.NIGHT
    Box(Modifier.fillMaxSize().alpha(if (night) 0.85f else 1f).semantics { contentDescription = Banner132.spoken(p.raw) }, contentAlignment = Alignment.Center) {
        val sc = d * hDp / Shields.H_DP
        when (p.kind) {
            Direction126.Kind.INTERSTATE -> { val b = remember(p.num, sc) { Shields.interstate(sc, p.num.length).asImageBitmap() }; Image(b, null, Modifier.fillMaxSize()) }
            Direction126.Kind.US -> { val b = remember(p.num, sc) { Shields.usHighway(sc, p.num.length).asImageBitmap() }; Image(b, null, Modifier.fillMaxSize()) }
            Direction126.Kind.STATE -> Box(Modifier.fillMaxSize().background(Color.White, RoundedCornerShape(3.dp)).border(1.5.dp, Color.Black, RoundedCornerShape(3.dp))) }
        Text(p.num, color = if (p.kind == Direction126.Kind.INTERSTATE) Color.White else Color.Black, fontSize = Banner132.digitsSp(hDp, fs).sp,
            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } }

object BannerText132 {
    val STYLE = TextStyle(lineBreak = LineBreak.Simple, hyphens = Hyphens.None)
    /** Tokens -> annotated text + inline content (shields, badges as placeholders sized in em of [sp]). */
    fun annotate(ts: List<Banner132.Tok>, sp: Int, fs: Float, current: Boolean, gold: Color, goldShadow: Shadow?): Pair<AnnotatedString, Map<String, Triple<Float, Float, Banner132.Tok>>> {
        val inl = HashMap<String, Triple<Float, Float, Banner132.Tok>>()
        val hS = if (current) Banner132.shieldDp(fs) else Banner132.upShieldDp(fs)
        val s = buildAnnotatedString { ts.forEachIndexed { i, t -> when (t) {
            is Banner132.Tok.W -> append(t.s)
            is Banner132.Tok.Gold -> withStyle(SpanStyle(color = gold, shadow = goldShadow, fontWeight = FontWeight.Bold)) { append(t.s) }
            is Banner132.Tok.Toll -> withStyle(SpanStyle(color = gold, shadow = goldShadow, fontWeight = FontWeight.Bold)) { append(TollGold131.NBSP + t.mark) }
            is Banner132.Tok.Shield -> { inl["i$i"] = Triple(Banner132.shieldWDp(t.ref, hS), hS, t); appendInlineContent("i$i", t.ref.raw) }
            is Banner132.Tok.Exit -> { val dsp = Banner132.exitDigitsSp(current); val h = Banner132.badgeDp(current, sp, fs)
                inl["i$i"] = Triple(Banner132.badgeWDp(t.n, dsp, fs), h, t); appendInlineContent("i$i", "Exit ${t.n}") } } } }
        return s to inl }
    fun placeholders(inl: Map<String, Triple<Float, Float, Banner132.Tok>>, sp: Int, fs: Float): List<AnnotatedString.Range<Placeholder>> = emptyList()
    fun em(dp: Float, sp: Int, fs: Float) = (dp / (sp * fs).coerceAtLeast(1f)).em
}

/** The text of one banner row with inline items; same measure as the planner (one shared size, word breaks only). */
@Composable fun BannerRow132(ts: List<Banner132.Tok>, sp: Int, lines: Int, current: Boolean, color: Color, surface: Color, modifier: Modifier = Modifier) {
    val fs = LocalDensity.current.fontScale
    val gold = Color(TollGold131.gold(surface)); val sh = TollGold131.shadow(surface)
    val (s, inl) = remember(ts, sp, fs, current, gold) { BannerText132.annotate(ts, sp, fs, current, gold, sh) }
    val content = inl.mapValues { (_, v) -> InlineTextContent(Placeholder(BannerText132.em(v.first, sp, fs), BannerText132.em(v.second, sp, fs), PlaceholderVerticalAlign.TextCenter)) {
        when (val t = v.third) { is Banner132.Tok.Shield -> Shield132(t.ref, v.second)
            is Banner132.Tok.Exit -> ExitBadge132(t.n, if (current) BadgeSize.INLINE_CURRENT else BadgeSize.INLINE_UP); else -> Unit } } }
    val ol = Outline143.remember(color, surface, Panels135.bg(surface, if (surface == TC.banner) Panels135.BANNER_FLOOR else Panels135.MIN_ALPHA).alpha, sp.sp)   // vc143 item B
    Text(s, color = color, fontSize = sp.sp, lineHeight = (sp * 1.25f).sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal, maxLines = lines,
        overflow = TextOverflow.Clip, inlineContent = content, style = BannerText132.STYLE.merge(if (ol.color != null) ol.style else Panels135.halo(TC.bannerTxt)), onTextLayout = ol.onLayout, modifier = modifier.then(ol.modifier)) }

/** vc132 top banner (v1..v1-c-d-a): current step, UPCOMING divider, next steps. Plan re-measured only on width / step / font change. */
@Composable fun NavBanner132(r: RoadRoute, p: Nav.Progress?, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val i = Arrive126.cardIndex(r, p); val s = r.steps.getOrNull(i) ?: r.steps.last()
    val cfg = LocalConfiguration.current; val land = cfg.screenWidthDp > cfg.screenHeightDp; val dens = LocalDensity.current; val fs = dens.fontScale
    val outline = if (Road95.outlineIsInk(Road95.cr(TC.banner, Road95.mapBg(TC.banner)))) TC.bannerTxt else TC.chipBorder
    val txt = { k: Int -> ShotOverride.stepText(Nav.startKm(r, k), r.steps[k].text, NavDest.kmLeft(r, k)) }
    val nextKm = Banner132.gapKm(r.steps.map { it.km }, i)   // UB-1: the gap from this turn to the next one
    SideEffect { Why132.nextKm = Arrive126.cardKm(r, p) }   // vc132: the Why pill auto-dismisses under 0.3 mi
    var cut by remember(r, i, fs, land) { mutableIntStateOf(0) }
    val capPx = with(dens) { (cfg.screenHeightDp * Banner132.capFrac(land)).dp.toPx() }
    val measurer = rememberTextMeasurer()
    val spoken = remember(r, i) { Banner132.spokenBanner(txt(i), (i + 1 until minOf(r.steps.size, i + 4)).map { k -> txt(k) to null }) }
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        var kept by remember { mutableFloatStateOf(0f) }; val wDp = Banner132.stableWidth(kept, maxWidth.value).also { kept = it }
        val icon = r.mode != null
        val arrowDp = if (wDp - 40f - (if (icon) 32f else 0f) - 68f >= Banner132.COL_MIN_DP) 56f else 40f
        val colDp = maxOf(Banner132.COL_MIN_DP, wDp - 40f - (if (icon) 32f else 0f) - arrowDp - 12f)
        val colPx = with(dens) { colDp.dp.roundToPx() }
        val upPx = with(dens) { Banner132.upColDp(wDp).dp.roundToPx() }   // vc142 (Saxon #3): upcoming rows are measured at their drawn width (no 56dp arrow / mode icon)
        val rows0 = Banner132.rowsFor(fs, land, false)
        val col = Banner132.collapse(cut, rows0, nextKm)
        val srcs = remember(r, i, col.rows) { (i until minOf(r.steps.size, i + 1 + col.rows)).map { k -> Banner132.Src(txt(k), r.steps[k].street, r.steps[k].toll) } }
        val gold = Color(TollGold131.gold(TC.banner))
        val plan = remember(r, i, wDp.toInt(), fs, col) { Banner132.plan(srcs, col.curLines) { ts, sp, lines, cur ->
            val (a, inl) = BannerText132.annotate(if (!cur && col.nextBare) Banner132.collapseToks(ts, 2) else ts, sp, fs, cur, gold, null)
            val ph = inl.entries.mapNotNull { (k, v) -> val at = a.getStringAnnotations("androidx.compose.foundation.text.inlineContent", 0, a.length).firstOrNull { it.item == k } ?: return@mapNotNull null
                AnnotatedString.Range(Placeholder(BannerText132.em(v.first, sp, fs), BannerText132.em(v.second, sp, fs), PlaceholderVerticalAlign.TextCenter), at.start, at.end) }
            val res = measurer.measure(a, style = BannerText132.STYLE.copy(fontSize = sp.sp, lineHeight = (sp * 1.25f).sp, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal),
                softWrap = true, placeholders = ph, constraints = Constraints(maxWidth = if (cur) colPx else upPx))
            res.lineCount <= lines && !Banner132.splitsWord(a.text, (0 until res.lineCount).map { res.getLineEnd(it, true) }) } }
        Column(Modifier.fillMaxWidth().heightIn(min = NavSpec.BANNER_DP.dp).background(Panels135.bg(TC.banner, Panels135.BANNER_FLOOR), RoundedCornerShape(16.dp)).border(2.dp, outline, RoundedCornerShape(16.dp))
            .clickable(onClick = onTap).padding(horizontal = 12.dp, vertical = 8.dp).testTag("nav:banner").clearAndSetSemantics { contentDescription = spoken }
            .onGloballyPositioned { c -> val b = c.boundsInRoot(); val sp = KeepOut.rects["speed"]
                val hits = sp != null && b.bottom > sp.top && b.right > sp.left && b.left < sp.right && b.top < sp.bottom
                if ((b.height > capPx || hits) && cut < 4) cut++ }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(arrowDp.dp), contentAlignment = Alignment.Center) { Text(NavSpec.arrow(s.text), color = TC.bannerTxt, fontSize = (arrowDp * 0.78f).sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(Us.dist(Arrive126.cardKm(r, p)), color = TC.bannerTxt, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = TC.dataFont, maxLines = 1)
                    plan.rows.firstOrNull()?.let { BannerRow132(it.toks, plan.sp, col.curLines, true, TC.bannerTxt, TC.banner, Modifier.testTag("nav:cardStep")) } }
                r.mode?.let { Spacer(Modifier.width(8.dp)); ModeIcon(it, ModeEta.cardIconDp(fs), Modifier.align(Alignment.Top).testTag("nav:cardMode"), tint = TC.bannerTxt) } }
            if (plan.rows.size > 1) {
                UpcomingSep126(TC.banner, TC.bannerTxt.copy(alpha = 0.7f), titleSp = 12, vPad = 2)
                plan.rows.drop(1).forEachIndexed { k, row -> val stepI = i + 1 + k
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).testTag("nav:up:$k"), verticalAlignment = Alignment.CenterVertically) {
                        Text(NavSpec.arrow(r.steps[stepI].text), color = TC.bannerTxt, fontSize = 20.sp, modifier = Modifier.width(28.dp))
                        BannerRow132(if (col.nextBare && k == 0) Banner132.collapseToks(row.toks, 2) else row.toks, plan.sp, 1, false, TC.bannerTxt, TC.banner, Modifier.weight(1f)) } } }
        } } }

/** SS-1..SS-4: the steps sheet text: LONG always, >= 16sp, wraps at words, never shrinks or ellipsizes. */
@Composable fun SheetStepText132(text: String, color: Color, current: Boolean, modifier: Modifier = Modifier, toll: Boolean = false) {
    val sp = if (current) 18 else Banner132.SHEET_SP
    BannerRow132(Banner132.long(Banner132.Src(text, toll = toll), inlineExit = false), sp, Int.MAX_VALUE, current, color, TC.panel, modifier.semantics { contentDescription = Banner132.spoken(text) }) }
