package com.skiiwa.bugout

/**
 * vc132 top directions banner, pure logic (Da Vinci v1 29a83921 .. v1-c-d-a 321995d3, v1-c-e b5fab374 + EE-3; Saxon gates
 * 8e38dd95 d1ee6a2c baff36ac 92716ba4 dc2ee679 1b8b1441 f9d1934d d02d8f44 c2c38090 c669842c).
 * The banner: current step, UPCOMING divider, then next steps. Shields replace the route ref, the exit badge replaces "exit 38",
 * tolls get gold "$$". Width tiers LONG -> COMPACT -> shrink chain ($$ -> $, 16/15/14sp shared, collapse, word-boundary ellipsis).
 * The steps sheet always uses LONG (SS-1..SS-4). Content descriptions are always the full LONG text (T-6, WT-6, WG-4).
 */
object Banner132 {
    const val MARK = "$$"; const val MARK_SHORT = "$"; const val ELL = "…"
    val SIZES = listOf(16, 15, 14); const val FLOOR_SP = 14; const val SHEET_SP = 16; const val DIGITS_MIN_SP = 12; const val EXIT_DIGITS_SP = 16
    const val COL_MIN_DP = 120f; const val HYST_DP = 8f
    /** vc142 (Saxon media dump #3): an upcoming row draws in the banner width minus the 28dp arrow; it was measured in the narrower
     *  current-step column (minus the 56dp arrow and mode icon), so "Turn left onto Lucas Court" was ellipsized with room to spare. */
    const val UP_ARROW_DP = 28f
    fun upColDp(wDp: Float) = maxOf(COL_MIN_DP, wDp - 40f - UP_ARROW_DP)
    const val TARGET = 0.20f; const val CAP = 0.26f; const val LAND_TARGET = 0.30f; const val LAND_CAP = 0.36f
    const val UB1_KM = 0.2 * 1.609344
    // v1-c-a exit badge colours (EC-1..EC-4)
    const val BADGE_FILL = 0xFF0B4F8AL; const val BADGE_DAY = 0xFF39FF14L; const val BADGE_NIGHT = 0xFF7CFF4FL; const val NIGHT_ALPHA = 0.85f; const val NIGHT_EDGE = 0xFF8FB8D8L

    enum class Tier { LONG, COMPACT }
    sealed class Tok {
        data class W(val s: String) : Tok()
        data class Shield(val ref: Direction126.Part.Ref) : Tok()
        data class Exit(val n: String) : Tok()
        data class Toll(val mark: String) : Tok()
        /** A road name drawn in toll gold (VB-1: an unshielded toll keeps its name). */
        data class Gold(val s: String) : Tok()
    }
    data class Src(val text: String, val street: String? = null, val toll: Boolean = false)

    /** v1 shield heights by font scale (current row); upcoming rows are 0.8x (v1-a). */
    fun shieldDp(fs: Float) = when { fs >= 1.5f -> 36f; fs >= 1.3f -> 32f; else -> 28f }
    fun upShieldDp(fs: Float) = when { fs >= 1.5f -> 29f; fs >= 1.3f -> 26f; else -> 22f }
    /** BS-1: digits >= 12sp and <= 0.55 of the shield height (in sp at this font scale). */
    fun digitsSp(hDp: Float, fs: Float) = maxOf(DIGITS_MIN_SP.toFloat(), 0.55f * hDp / fs.coerceAtLeast(0.5f))
    fun exitDigitsSp(current: Boolean) = if (current) EXIT_DIGITS_SP else DIGITS_MIN_SP
    /** EI-2: badge height 1.25x the line height (current), 0.8x on upcoming rows; never under the shield height. */
    fun badgeDp(current: Boolean, sp: Int, fs: Float) = if (current) maxOf(shieldDp(fs), 1.25f * sp * fs * 1.2f) else upShieldDp(fs)
    fun badgeText(n: String) = "EXIT $n"
    fun badgeWDp(n: String, digitsSp: Int, fs: Float) = 14f + badgeText(n).length * 0.66f * digitsSp * fs
    fun shieldWDp(ref: Direction126.Part.Ref, hDp: Float) = Shields.wDp(ref.num.length) * hDp / Shields.H_DP

    /** Rows of upcoming steps (v1-b R): portrait 3/2/1 at 1.0/1.3/1.5x (2 at 1.5x if the current step fits one line); landscape 2 / 1. */
    fun rowsFor(fs: Float, landscape: Boolean, currentOneLine: Boolean = false): Int = if (landscape) (if (fs >= 1.5f) 1 else 2)
        else when { fs >= 1.5f -> if (currentOneLine) 2 else 1; fs >= 1.3f -> 2; else -> 3 }
    fun capFrac(landscape: Boolean) = if (landscape) LAND_CAP else CAP
    fun targetFrac(landscape: Boolean) = if (landscape) LAND_TARGET else TARGET

    /** v1-a collapse after the height cap (R-1): rows drop to 1, then the current step to 1 line, then the next step to shield + direction,
     *  then the next step and divider hide. UB-1: a next step under 0.2 mi never hides. */
    data class Collapse(val rows: Int, val curLines: Int, val nextBare: Boolean)
    fun collapse(cut: Int, rows: Int, nextKm: Double?): Collapse {
        var c = cut; var r = rows; while (c > 0 && r > 1) { r--; c-- }
        val lines = if (c > 0) { c--; 1 } else 2; val bare = if (c > 0) { c--; true } else false
        if (c > 0 && !ub1(nextKm)) r = 0
        return Collapse(minOf(r, rows), lines, bare) }
    /** km from step [i]'s maneuver to the next maneuver (the step's own length); null when it is the last step. */
    fun gapKm(kms: List<Double>, i: Int): Double? = if (i + 1 < kms.size) kms.getOrNull(i) else null
    fun ub1(nextKm: Double?) = nextKm != null && nextKm < UB1_KM

    /** WT-5: hysteresis. A new width replaces the kept one only when it moves by >= 8dp. */
    fun stableWidth(kept: Float, now: Float) = if (kept <= 0f || now < kept || now - kept >= HYST_DP) now else kept   // vc133 (Skippy S2): a shrink is always taken (no clipped text); hysteresis on growth only

    // ---- text builders ----
    private val EXIT_WORDS = Regex("""\b[Ee]xit\s+(\d{1,4}[A-Za-z]?)\b""")
    private val ROAD_TAIL = Regex("""(?i)\b(onto|on|toward|to|via)\s+(.+)$""")
    /** Direction126.toll plus "Tollway" / "Tollroad" names (VB-1). */
    fun toll(text: String) = Direction126.toll(text) || Regex("""(?i)\btoll(way|road)\b""").containsMatchIn(text) || Toll133.named(text)

    /** LONG tier (WT-1): the step's own words, the ref drawn as a shield, "exit 38" as the inline badge (banner), "$$" for a toll. */
    fun long(src: Src, inlineExit: Boolean = true, mark: String = MARK): List<Tok> = build(Road95.plain(src.text), src.street, inlineExit, mark, flag = src.toll)
    /** COMPACT tier (WT-2, v1-b T-1..T-7): filler dropped, short directions, the shield replaces the name. */
    fun compact(src: Src, mark: String = MARK): List<Tok> = build(compactText(Road95.plain(src.text)), src.street, true, mark, dropTollName = true, flag = src.toll)
    fun compactText(t0: String): String { val hasRef = Direction126.parts(t0).any { it is Direction126.Part.Ref }
        var t = t0.replace(Regex("""(?i)\bcontinue on(to)?( the)?\b"""), "Continue").replace(Regex("""(?i)\bonto the\b"""), "onto").replace(Regex("""(?i)\bthe\s+"""), "")
        if (hasRef) t = t.replace(Regex("""\b(Interstate|Highway|Hwy|State Route|State Highway)\s+(?=(I|US|SH|TX|SR|FM|CR|[A-Z]{2})[- ]\d)"""), "")
        return NavChrome.short(t).replace(Regex("\\s+"), " ").trim() }

    private fun build(text: String, street: String?, inlineExit: Boolean, mark: String, dropTollName: Boolean = false, flag: Boolean = false): List<Tok> {
        val tolled = flag || toll(text); val out = mutableListOf<Tok>()
        var t = text
        if (tolled && dropTollName && Direction126.parts(t).any { it is Direction126.Part.Ref }) t = t.replace(Regex("""(?i)\s*\b(toll\s*road|tollway|toll)\b"""), "").trim()
        val ex = if (inlineExit) EXIT_WORDS.find(t) else null
        val hasRef = Direction126.parts(t).any { it is Direction126.Part.Ref }
        val goldName: String? = if (tolled && !hasRef) (street?.takeIf { it.isNotBlank() && t.contains(it) } ?: ROAD_TAIL.find(t)?.groupValues?.get(2)) else null
        fun words(s: String) { if (s.isEmpty()) return
            if (goldName != null && s.contains(goldName)) { val a = s.indexOf(goldName); if (a > 0) out += Tok.W(s.substring(0, a)); out += Tok.Gold(goldName)
                val rest = s.substring(a + goldName.length); if (rest.isNotEmpty()) out += Tok.W(rest) } else out += Tok.W(s) }
        fun refs(s: String) { for (p in Direction126.parts(s)) when (p) { is Direction126.Part.Words -> words(p.s); is Direction126.Part.Ref -> out += Tok.Shield(p) } }
        if (ex != null) { refs(t.substring(0, ex.range.first)); out += Tok.Exit(ex.groupValues[1].uppercase()); refs(t.substring(ex.range.last + 1)) } else refs(t)
        if (tolled) out += Tok.Toll(mark)
        return merge(out) }
    private fun merge(ts: List<Tok>): List<Tok> { val o = mutableListOf<Tok>(); for (x in ts) { val l = o.lastOrNull()
        if (x is Tok.W && l is Tok.W) o[o.size - 1] = Tok.W(l.s + x.s) else if (!(x is Tok.W && x.s.isEmpty())) o += x }; return o }

    /** The drawn words (inline items are measured separately as reserved width). */
    fun words(ts: List<Tok>) = ts.joinToString("") { when (it) { is Tok.W -> it.s; is Tok.Gold -> it.s; is Tok.Toll -> "\u00A0" + it.mark; else -> " " } }.replace(Regex(" {2,}"), " ").trim()
    fun withMark(ts: List<Tok>, mark: String) = ts.map { if (it is Tok.Toll) Tok.Toll(mark) else it }
    /** WG-3 / EB-3 collapse: level 1 drops the "toward …" clause, level 2 keeps only the verb + shield/badge + direction letter. */
    fun collapseToks(ts: List<Tok>, level: Int): List<Tok> = when {
        level <= 0 -> ts
        level == 1 -> merge(ts.map { if (it is Tok.W) Tok.W(it.s.replace(Regex("""(?i)\s*\btoward\b.*$"""), "")) else it }.filterNot { it is Tok.W && it.s.isBlank() })
        else -> { val inl = ts.any { it !is Tok.W }
            if (!inl) ts else merge(ts.mapIndexed { i, t -> if (t !is Tok.W) t else Tok.W(keepVerbDir(t.s, i == 0)) }) } }
    private val DIR = Regex("""^(N|S|E|W|NE|NW|SE|SW)$""")
    private fun keepVerbDir(s: String, first: Boolean): String { val w = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val kept = w.filterIndexed { i, x -> (first && i == 0) || DIR.matches(x) || x.equals("ramp", true) }
        return if (kept.isEmpty()) " " else (if (first) "" else " ") + kept.joinToString(" ") + " " }
    /** WG-2: drop whole trailing words, then "…"; a single word that is still too wide is cut at its end with "…". */
    fun ellipsize(ts: List<Tok>, dropWords: Int): List<Tok> { if (dropWords <= 0) return ts
        val idx = ts.indexOfLast { it is Tok.W || it is Tok.Gold }; if (idx < 0) return ts
        val s = when (val t = ts[idx]) { is Tok.W -> t.s; is Tok.Gold -> t.s; else -> "" }; val w = s.trimEnd().split(' ')
        val keep = (w.size - dropWords).coerceAtLeast(1); val cut = w.take(keep).joinToString(" ").trimEnd() + ELL
        val nt = if (ts[idx] is Tok.Gold) Tok.Gold(cut) else Tok.W(cut); return ts.toMutableList().also { it[idx] = nt } }
    /** True if a line ends inside a word (Compose broke a too-wide word): the planner treats that as "doesn't fit". */
    fun splitsWord(t: String, ends: List<Int>) = ends.dropLast(1).any { e -> e in 1 until t.length && !t[e - 1].isWhitespace() && !t[e].isWhitespace() && t[e - 1] != '\uFFFD' && t[e] != '\uFFFD' }
    fun cutWord(word: String, chars: Int) = if (chars >= word.length) word else word.take(chars.coerceAtLeast(1)) + ELL

    // ---- planner ----
    /** [fits]: does this row's tokens fit [lines] lines at [sp] in [widthDp] (inline widths included)? */
    fun interface Fits { fun fits(ts: List<Tok>, sp: Int, lines: Int, current: Boolean): Boolean }
    data class RowPlan(val toks: List<Tok>, val tier: Tier, val ellipsis: Boolean)
    data class Plan(val sp: Int, val rows: List<RowPlan>, val mark: String)
    /** WT-1..WT-4 + SF-1/SF-2 + WG-2: the whole banner's plan; row 0 = current (2 lines), others = upcoming (1 line). */
    fun plan(srcs: List<Src>, curLines: Int, f: Fits): Plan {
        fun lines(i: Int) = if (i == 0) curLines else 1
        val tiers = srcs.mapIndexed { i, s -> if (f.fits(long(s), SIZES[0], lines(i), i == 0)) Tier.LONG else Tier.COMPACT }
        fun toks(i: Int, mark: String) = if (tiers[i] == Tier.LONG) long(srcs[i], mark = mark) else compact(srcs[i], mark)
        fun all(sp: Int, mark: String) = srcs.indices.all { f.fits(toks(it, mark), sp, lines(it), it == 0) }
        if (all(SIZES[0], MARK)) return Plan(SIZES[0], srcs.indices.map { RowPlan(toks(it, MARK), tiers[it], false) }, MARK)
        val anyToll = srcs.any { toll(it.text) }
        val mark = if (anyToll) MARK_SHORT else MARK
        for (sp in SIZES) if (all(sp, mark)) return Plan(sp, srcs.indices.map { RowPlan(toks(it, mark), tiers[it], false) }, mark)
        val rows = srcs.indices.map { i -> var t = toks(i, mark); var lvl = 0
            while (!f.fits(t, FLOOR_SP, lines(i), i == 0) && lvl < 2) { lvl++; t = collapseToks(toks(i, mark), lvl) }
            var e = false; var d = 0; val base = t
            while (!f.fits(t, FLOOR_SP, lines(i), i == 0) && d < 24) { d++; t = ellipsize(base, d); e = true }
            if (!f.fits(t, FLOOR_SP, lines(i), i == 0)) { val w = t.indexOfLast { it is Tok.W }
                if (w >= 0) { val word = (t[w] as Tok.W).s.trim().removeSuffix(ELL); var n = word.length
                    while (n > 1 && !f.fits(t.toMutableList().also { it[w] = Tok.W(cutWord(word, n)) }, FLOOR_SP, lines(i), i == 0)) n--
                    t = t.toMutableList().also { it[w] = Tok.W(cutWord(word, n)) }; e = true } }
            RowPlan(t, tiers[i], e) }
        return Plan(FLOOR_SP, rows, mark) }

    // ---- spoken (T-6, UB-3) ----
    private val SAY = mapOf("I" to "Interstate", "US" to "US", "SH" to "State Highway", "TX" to "Texas", "SR" to "State Route", "FM" to "Farm to Market", "CR" to "County Road")
    private val SAY_DIR = mapOf("N" to "North", "S" to "South", "E" to "East", "W" to "West")
    fun spoken(text: String): String { var t = Road95.plain(text)
        t = Regex("""\b(I|US|SH|TX|SR|FM|CR)[- ](\d{1,4})([NSEW]?)\b""").replace(t) { m -> (SAY[m.groupValues[1]] ?: m.groupValues[1]) + " " + m.groupValues[2] +
            (m.groupValues[3].takeIf { it.isNotEmpty() }?.let { " " + SAY_DIR.getValue(it) } ?: "") }
        t = Regex("""\b([NSEW])\b""").replace(t) { SAY_DIR.getValue(it.value) }
        return if (toll(text)) "$t, toll road" else t }
    fun spokenBanner(cur: String, next: List<Pair<String, String?>>): String =
        (listOf(spoken(cur)) + next.map { (t, d) -> "Then" + (d?.let { ", in $it" } ?: "") + ", " + spoken(t) }).joinToString(". ")
}

/** vc132 steps list: the current row counts down its live distance like the banner. */
object Steps132 { fun km(i: Int, from: Int, stepKm: Double, liveKm: Double) = if (i == from) liveKm else stepKm }
