package com.skiiwa.bugout

/**
 * vc126b (i) Da Vinci places-history-cycle v1 (26b3bc74), Saxon SOFT-PASS 16e0aa84. Supersedes the f396d396 dropdown:
 * tap = next mode, long-press = picker. Order Last visited > Closest > Most visited > Newest added > A-Z.
 * P-1: no fix ever -> Closest is skipped. P-3: Remove never offered for Home / Work / MY PIN (those rows have Change / Clear).
 */
object Cycle126 {
    val ORDER = listOf(Places123.Sort.LAST, Places123.Sort.NEAREST, Places123.Sort.MOST, Places123.Sort.NEWEST, Places123.Sort.AZ)
    fun modes(everFix: Boolean) = ORDER.filter { everFix || it != Places123.Sort.NEAREST }
    fun next(cur: Places123.Sort, everFix: Boolean): Places123.Sort { val m = modes(everFix); val i = m.indexOf(cur); return m[(i + 1) % m.size] }
    fun label(s: Places123.Sort) = if (s == Places123.Sort.NEAREST) "Closest" else s.label
    /** P-4 TalkBack. */
    fun a11y(s: Places123.Sort) = "Sort: ${label(s)}, double-tap to change, long-press for all"
    fun removable(p: Place) = p.name != Places.WORK && p.name != "Home" && p.name != "MY PIN"
}
