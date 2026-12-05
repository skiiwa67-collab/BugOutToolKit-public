package com.skiiwa.bugout

/**
 * vc126b day/night v1-b (6859078c, Saxon SOFT-PASS fbaa47d98) §2: live traffic on the ACTIVE route only.
 * Pure model: classify, 2-poll hysteresis, <150 m merge, paint (fill + optional [1,1] chevron dash), ETA delay ink.
 * B.17: lethal #D55E00 is never a segment colour.
 */
object Traffic126 {
    enum class St { CLEAR, SLOW, HEAVY, STOPPED }
    const val YELLOW = "#F8E800"; const val CRIMSON = "#E80040"; const val CHEVRON = "#000000"; const val LETHAL = "#D55E00"
    const val DAY_CASING = "#1A1A1A"; const val DAY_CASING_DP = 1.5f; const val ROUTE_NAVY = "#0D1B6B"
    val STOP_DASH = listOf(1f, 1f)
    const val MERGE_M = 150.0; const val POLLS = 2

    fun classify(cur: Double, free: Double): St { if (free <= 0) return St.CLEAR
        val r = cur / free; val mph = cur * 0.621371
        return when { r <= 0.1 || mph < 5 -> St.STOPPED; r < 0.5 -> St.HEAVY; r <= 0.8 -> St.SLOW; else -> St.CLEAR } }

    data class Paint(val fill: String, val dash: List<Float>?)
    fun paint(s: St, core: String): Paint = when (s) { St.CLEAR -> Paint(core, null); St.SLOW -> Paint(YELLOW, null)
        St.HEAVY -> Paint(CRIMSON, null); St.STOPPED -> Paint(CRIMSON, STOP_DASH) }
    /** Alternates never show traffic. */
    fun paintFor(s: St, core: String, active: Boolean): Paint = if (active) paint(s, core) else Paint(core, null)
    fun casing(day: Boolean, theme: String): Pair<String, Float>? = if (day) DAY_CASING to DAY_CASING_DP else null.also { theme }

    /** 2-poll hysteresis: shown state changes only when the last [POLLS] raw states agree. */
    class Hyst { var shown = St.CLEAR; private val last = ArrayDeque<St>()
        fun feed(raw: St): St { last.addLast(raw); while (last.size > POLLS) last.removeFirst()
            if (last.size == POLLS && last.all { it == raw }) shown = raw; return shown } }

    data class Seg(val lenM: Double, val st: St)
    /** Segments under 150 m merge into their (previous, else next) neighbour, adjacent same-state segments join. */
    fun merge(segs: List<Seg>): List<Seg> { val out = mutableListOf<Seg>()
        for (s in segs) { val prev = out.lastOrNull()
            when { prev != null && (prev.st == s.st || s.lenM < MERGE_M) -> out[out.size - 1] = prev.copy(lenM = prev.lenM + s.lenM)
                prev != null && prev.lenM < MERGE_M -> out[out.size - 1] = s.copy(lenM = prev.lenM + s.lenM)
                else -> out += s } }
        return out }

    /** ETA ink: crimson when delay ≥10 min or ≥20% of the trip. */
    fun late(delayMin: Double, tripMin: Double): Boolean = delayMin >= 10 || (tripMin > 0 && delayMin / tripMin >= 0.2)
    fun etaInk(f: Fam119.F): Long = if (f == Fam119.F.LIGHT) 0xFFB0002F else 0xFFFF4D6D
}
