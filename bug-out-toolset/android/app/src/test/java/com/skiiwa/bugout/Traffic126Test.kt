package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import com.skiiwa.bugout.Traffic126.St

class Traffic126Test {
    @Test fun b14Ratios() { assertEquals(St.SLOW, Traffic126.classify(60.0, 100.0)); assertEquals(St.HEAVY, Traffic126.classify(30.0, 100.0))
        assertEquals(St.STOPPED, Traffic126.classify(5.0, 100.0)); assertEquals(St.CLEAR, Traffic126.classify(90.0, 100.0))
        assertEquals(St.STOPPED, Traffic126.classify(7.0, 20.0)) /* <5 mph */ }
    /** Required: stopped ALWAYS carries the [1,1] chevron dash, in every skin and core. */
    @Test fun stoppedAlwaysChevronDash() { for (f in Fam119.F.entries) { val p = Traffic126.paint(St.STOPPED, RouteCol123.hex(RouteCol123.Opt.FASTEST, f))
        assertEquals(listOf(1f, 1f), p.dash); assertEquals(Traffic126.CRIMSON, p.fill) } }
    /** Required B.17: lethal #D55E00 is never a route or traffic segment colour. */
    @Test fun b17NeverLethal() { val cores = Fam119.F.entries.flatMap { f -> RouteCol123.Opt.entries.map { RouteCol123.hex(it, f) } + Fam119.core(f) } + Traffic126.ROUTE_NAVY
        for (c in cores) for (s in St.entries) for (a in listOf(true, false)) assertNotEquals(Traffic126.LETHAL, Traffic126.paintFor(s, c, a).fill.uppercase())
        assertFalse(cores.any { it.equals(Traffic126.LETHAL, true) }) }
    @Test fun alternatesNoTraffic() = assertEquals(Traffic126.Paint("#007A4D", null), Traffic126.paintFor(St.HEAVY, "#007A4D", false))
    @Test fun hysteresisTwoPolls() { val h = Traffic126.Hyst(); assertEquals(St.CLEAR, h.feed(St.HEAVY)); assertEquals(St.HEAVY, h.feed(St.HEAVY))
        assertEquals(St.HEAVY, h.feed(St.CLEAR)); assertEquals(St.CLEAR, h.feed(St.CLEAR)) }
    @Test fun shortSegmentsMerge() { val m = Traffic126.merge(listOf(Traffic126.Seg(500.0, St.CLEAR), Traffic126.Seg(80.0, St.HEAVY), Traffic126.Seg(400.0, St.SLOW)))
        assertEquals(2, m.size); assertTrue(m.none { it.st == St.HEAVY }) }
    @Test fun b15EtaInk() { assertTrue(Traffic126.late(12.0, 200.0)); assertFalse(Traffic126.late(4.0, 60.0)); assertTrue(Traffic126.late(7.0, 30.0)) }
    @Test fun b13NoTollsDay() = assertEquals("#7800A8", RouteCol123.Opt.NO_TOLLS.light)
}
