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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * vc126c item 2: Direction UI v1 (Da Vinci e577f90c, Saxon gate 8bf74bc1).
 *  §1 Exit badge: #01579B fill, #76FF03 20sp bold text (5.66:1), 2dp #4FC3F7 outline. N-1: banner / step list only, never on the
 *     map layer (this file draws no map layer; the MapView style is untouched). Night Ops dims the fill to 80%, text stays.
 *  §2 Shields: I-, US- and state refs render with the MapView shield art (Shields.interstate / usHighway; state = white rect);
 *     N-4: a road with no ref keeps its spelled-out name, never a blank shield. TOLL = an amber tag, not a line.
 *  §3 Step list: past steps collapsed as "✓ n done" (tap to expand, 60% ink), the current step, an "UPCOMING" separator in the
 *     route colour (N-2: ≥3:1 against the panel, else the route casing / rim, else ink2), then upcoming steps.
 *     Split panel: the existing 0.6.89 landscape start panel (compactDp) is kept as is, so LC-1/LC-1b can't come back (N-5).
 */
object Direction126 {
    const val BADGE_FILL = 0xFF01579B; const val BADGE_TEXT = 0xFF76FF03; const val BADGE_OUTLINE = 0xFF4FC3F7
    const val NIGHT_FILL_ALPHA = 0.8f; const val BADGE_SP = 20; const val BADGE_MIN_DP = 48; const val SHIELD_DP = 28
    const val TOLL_FILL = 0xFFE69F00; const val TOLL_TEXT = 0xFF000000; const val PAST_ALPHA = 0.6f; const val SEP_MIN_CR = 3.0
    const val UPCOMING = "UPCOMING"
    fun done(n: Int) = "✓ $n done"
    private val EXIT = Regex("""\b[Ee]xit\s+(\d{1,4}[A-Za-z]?)\b""")
    private val REF = Regex("""\b(I|US|SH|TX|SR|FM|CR|[A-Z]{2})[- ](\d{1,4}[A-Z]?)\b""")
    enum class Kind { INTERSTATE, US, STATE }
    sealed class Part { data class Words(val s: String) : Part(); data class Ref(val kind: Kind, val num: String, val raw: String) : Part() }
    fun exitOf(text: String?): String? = text?.let { EXIT.find(it)?.groupValues?.get(1)?.uppercase() }
    fun badgeText(exit: String) = "EXIT $exit"
    fun kind(prefix: String) = when (prefix) { "I" -> Kind.INTERSTATE; "US" -> Kind.US; else -> Kind.STATE }
    /** Split a step into words and highway refs (N-4: no ref -> one Words part, the name as is). */
    fun parts(text: String): List<Part> { val out = mutableListOf<Part>(); var at = 0
        for (m in REF.findAll(text)) { if (m.range.first > at) out += Part.Words(text.substring(at, m.range.first))
            out += Part.Ref(kind(m.groupValues[1]), m.groupValues[2], m.value); at = m.range.last + 1 }
        if (at < text.length) out += Part.Words(text.substring(at)); return out }
    fun toll(text: String) = Regex("""\btoll\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
    /** N-2: the separator colour: the route colour if ≥3:1 on the panel, else casing, else rim, else the panel's ink2. */
    fun sepColor(panel: Long, route: Long?, casing: Long?, rim: Long?, ink2: Long): Long =
        listOfNotNull(route, casing, rim).firstOrNull { SheetClose119.cr(it, panel) >= SEP_MIN_CR }
            ?: ink2.takeIf { SheetClose119.cr(it, panel) >= SEP_MIN_CR } ?: if (SheetClose119.lum(panel) > 0.18) 0xFF000000L else 0xFFFFFFFFL
    fun hex(s: String?): Long? { val h = s?.trim()?.removePrefix("#") ?: return null; val v = h.toLongOrNull(16) ?: return null
        return when (h.length) { 6 -> 0xFF000000L or v; 8 -> v; else -> null } }
    fun badgeFill(night: Boolean): Long = if (night) (BADGE_FILL and 0x00FFFFFF) or (0xCCL shl 24) else BADGE_FILL
    /** Past steps hidden behind "✓ n done" until expanded. */
    fun past(from: Int) = from.coerceAtLeast(0)
}

@Composable fun ExitBadge126(exit: String, modifier: Modifier = Modifier) = ExitBadge132(exit, BadgeSize.STANDALONE, modifier)   // vc132 EE-3: one badge

/** Step text with inline shields (same art as the map); the words keep wrapping at word breaks. */
@Composable fun ShieldText126(text: String, color: Color, size: TextUnit, lineHeight: TextUnit = TextUnit.Unspecified, modifier: Modifier = Modifier) {
    val parts = remember(text) { Direction126.parts(text) }; val toll = remember(text) { Direction126.toll(text) }
    val refs = parts.filterIsInstance<Direction126.Part.Ref>()
    if (refs.isEmpty()) { Text(text, color = color, fontSize = size, lineHeight = lineHeight, modifier = modifier); return }
    val d = LocalDensity.current.density
    val s = buildAnnotatedString { parts.forEachIndexed { i, p -> when (p) { is Direction126.Part.Words -> append(p.s); is Direction126.Part.Ref -> appendInlineContent("r$i", p.raw) } }
        if (toll) { append(" "); appendInlineContent("toll", "TOLL") } }
    val inl = HashMap<String, InlineTextContent>()
    parts.forEachIndexed { i, p -> if (p is Direction126.Part.Ref) { val w = Shields.wDp(p.num.length) * Direction126.SHIELD_DP / Shields.H_DP
        inl["r$i"] = InlineTextContent(Placeholder((w / size.value.coerceAtLeast(1f)).em, (Direction126.SHIELD_DP / size.value.coerceAtLeast(1f)).em, PlaceholderVerticalAlign.TextCenter)) { Shield126(p, d) } } }
    if (toll) inl["toll"] = InlineTextContent(Placeholder(2.6.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)) {
        Box(Modifier.fillMaxSize().background(Color(Direction126.TOLL_FILL), RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
            Text("TOLL", color = Color(Direction126.TOLL_TEXT), fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
    Text(s, color = color, fontSize = size, lineHeight = lineHeight, inlineContent = inl, modifier = modifier.testTag("nav:shields"))
}

@Composable private fun Shield126(p: Direction126.Part.Ref, d: Float) = Box(Modifier.fillMaxSize().semantics { contentDescription = p.raw }, contentAlignment = Alignment.Center) {
    val sc = d * Direction126.SHIELD_DP / Shields.H_DP
    when (p.kind) {
        Direction126.Kind.INTERSTATE -> { val b = remember(p.num, sc) { Shields.interstate(sc, p.num.length).asImageBitmap() }; Image(b, null, Modifier.fillMaxSize()) }
        Direction126.Kind.US -> { val b = remember(p.num, sc) { Shields.usHighway(sc, p.num.length).asImageBitmap() }; Image(b, null, Modifier.fillMaxSize()) }
        Direction126.Kind.STATE -> Box(Modifier.fillMaxSize().background(Color.White, RoundedCornerShape(3.dp)).border(1.5.dp, Color.Black, RoundedCornerShape(3.dp))) }
    Text(p.num, color = if (p.kind == Direction126.Kind.INTERSTATE) Color.White else Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = if (p.kind == Direction126.Kind.INTERSTATE) Modifier.padding(top = 4.dp) else Modifier) }

/** "── UPCOMING ──" in the route colour (N-2 picked), title 14sp caps on a panel-coloured gap. */
@Composable fun UpcomingSep126(panel: Color, ink2: Color, titleSp: Int = 16, vPad: Int = 6) {
    val nav = Themes.current?.nav
    fun L(x: Color) = x.toArgb().toLong() and 0xFFFFFFFFL
    val c = Color(Direction126.sepColor(L(panel), Direction126.hex(nav?.color), Direction126.hex(nav?.casing), Direction126.hex(nav?.rim), L(ink2)))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = vPad.dp).testTag("nav:upcoming"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(2.dp).background(c)); Text("  ${Direction126.UPCOMING}  ", color = c, fontSize = titleSp.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(panel))
        Box(Modifier.weight(1f).height(2.dp).background(c)) } }

@Composable fun DoneRow126(n: Int, ink: Color, open: Boolean, onTap: () -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onTap).padding(horizontal = 16.dp).testTag("nav:done").semantics { contentDescription = Direction126.done(n) + if (open) ", tap to hide" else ", tap to show" },
        contentAlignment = Alignment.CenterStart) { Text(Direction126.done(n) + if (open) " ▴" else " ▾", color = ink.copy(alpha = Direction126.PAST_ALPHA), fontSize = 16.sp) }
