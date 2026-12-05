package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Places126Test {
    private val me = LatLon(32.9, -97.0)
    private fun it(n: String, km: Double, v: Int = 0, src: Places123.Src = Places123.Src.PERSONAL) =
        Places123.Item(Place(n, LatLon(32.9 + km / 111.0, -97.0)), Places123.Meta(0, src), Places123.Visit(v, if (v > 0) 1000L else 0), km * 1000)
    private val l = listOf(it("Near", 1.0), it("Estes Terminal", 85.0, v = 3, src = Places123.Src.IMPORTED), it("Far", 95.0))
    @Test fun filterNeverStartsOn() { val saved = Places123.Prefs(Places123.Sort.LAST, Places123.Filter(within25 = true))
        assertEquals(Places123.Prefs(Places123.Sort.LAST), Places126.startPrefs(saved)) }
    @Test fun visitedAlwaysShown() { val f = Places123.Filter(within25 = true)
        assertEquals(listOf("Near", "Estes Terminal"), Places126.shown(l, f, "", me).map { it.p.name })
        assertEquals(listOf("Estes Terminal"), Places126.shown(l, f, "estes", me).map { it.p.name }); assertTrue(Places126.shown(l, f, "zzz", me).isEmpty()) }
    @Test fun hiddenCountAndClear() { assertEquals(1, Places126.hidden(l, Places123.Filter(within25 = true), "", me)); assertEquals(0, Places126.hidden(l, Places123.Filter(), "", me))
        assertTrue(Places126.clearText(1).endsWith("Clear filter")) }
    @Test fun wired() { val s = File("src/main/java/com/skiiwa/bugout/PlacesList123.kt").readText()
        assertTrue(s.contains("Places126.startPrefs(")); assertTrue(s.contains("FilterClear126(prefs.filter)")); assertTrue(s.contains("HiddenRow126(")); assertTrue(s.contains("Places126.ON_FILL")) }
}

class Places126RecentTest {
    private val now = 10L * 24 * 3_600_000
    private fun it(n: String, daysAgo: Int?) = Places123.Item(Place(n, LatLon(32.9, -97.0)), visit = daysAgo?.let { Places123.Visit(1, now - it * 24L * 3_600_000) } ?: Places123.Visit())
    @Test fun recentOnlyLast7DaysNewestFirst() { val l = listOf(it("Old", 9), it("Estes Sat", 2), it("Never", null), it("Estes Sun", 1)); val f = Places123.Filter(recent = true)
        val s = Places126.shown(l, f, "", null, now); assertEquals(setOf("Estes Sat", "Estes Sun"), s.map { it.p.name }.toSet())
        assertEquals(listOf("Estes Sun", "Estes Sat"), Places123.order(s, Places126.sort(Places123.Sort.AZ, f), null, false).map { it.p.name })
        assertEquals(1, f.count) }
    @Test fun recentIsFirstMenuItem() { val s = File("src/main/java/com/skiiwa/bugout/PlacesList123.kt").readText().substringAfter("fun FilterChip123")
        assertTrue(s.indexOf("Places126.RECENT") in 0 until s.indexOf("Places123.Src.entries")) }
}

class Places126WithinTest {
    @Test fun within50ClosestFirst() { assertEquals(Places123.Sort.NEAREST, Places126.sort(Places123.Sort.AZ, Places123.Filter(within25 = true)))
        assertEquals(Places123.Sort.AZ, Places126.sort(Places123.Sort.AZ, Places123.Filter())); assertEquals(50 * Places123.MI, Places123.WITHIN_M, 1e-9) }
}
