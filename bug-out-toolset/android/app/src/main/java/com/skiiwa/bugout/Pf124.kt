package com.skiiwa.bugout

/** vc124 Saxon PF-1: the Places "Within 25" filter is ignored while there is no GPS fix (Places123.filter), so its label says so. */
object Pf124 {
    const val NEEDS = "needs location"
    fun withinLabel(hasFix: Boolean): String = "Within ${Places123.whole(Places123.WITHIN_M)}" + if (hasFix) "" else " · $NEEDS"
}
