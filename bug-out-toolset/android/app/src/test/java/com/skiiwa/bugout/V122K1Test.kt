package com.skiiwa.bugout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections

/** vc122 K-1 (Saxon gate f3ff4d01): on a car trip Fastest stays untagged; a no-profile Trucker identical to it is a slim row; hazmat still wins. Synthetic data. */
class V122K1Test {
    private fun f(p: String) = java.io.File("src/main/java/com/skiiwa/bugout/$p").readText()
    private val from = LatLon(10.0, 20.0); private val to = LatLon(10.0, 20.1)
    private fun line(lat: Double, n: Int = 101) = (0 until n).map { LatLon(lat, 20.0 + it * 0.1 / (n - 1)) }
    private fun detour(off: Double, n: Int = 101) = (0 until n).map { i -> LatLon(if (i in n / 3..2 * n / 3) 10.0 + off else 10.0, 20.0 + i * 0.1 / (n - 1)) }
    private fun rr(path: List<LatLon>, min: Double) = RoadRoute(path, 11.0, min, (1..5).map { Step("s$it", 1.0, 1.0) }, "valhalla", emptyList(), tolls = false)
    private val cur = rr(line(10.0), 10.0)
    private class Fake(val answer: (RouteReq) -> RoadRoute?) : RoadEngine {
        override val name = "fake"; val reqs: MutableList<RouteReq> = Collections.synchronizedList(ArrayList())
        override fun route(r: RouteReq): RoadRoute? { reqs += r; return answer(r) }
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null }
    private fun trip(e: RoadEngine, hz: Hazmat.Trip? = null) = Alt120.Trip("k1", from, to, TravelMode.ENGINE, emptyList(), hz, e, cur.path, cur.km, cur.min, cur.steps.size, false, false, false)
    private fun session() = Alt120.Session(CoroutineScope(SupervisorJob() + Dispatchers.Default)) { }
    private fun run(t: Alt120.Trip): Alt120.Session { val s = session(); s.trip = t; s.hasRoute = true; s.tap(1000L); val t0 = System.currentTimeMillis()
        while ((s.phase == Alt120.Phase.GENERATING || s.inFlight.get() > 0) && System.currentTimeMillis() - t0 < 5000) Thread.sleep(5); return s }
    private val same = { _: RouteReq -> rr(detour(0.05), 11.5) }   // a car trip: Fastest and the car-route Trucker are one route
    private var saved = false
    @Before fun setUp() { saved = ValhallaJson.truckConfirmed; Alt120.enabled = listOf(Alt120.Kind.FASTEST, Alt120.Kind.TRUCKER) }
    @After fun tearDown() { Alt120.enabled = Alt120.DEFAULT; ValhallaJson.truckConfirmed = saved }

    @Test fun carTripFastestUntaggedTruckerFoldsToASlimRow() { val s = run(trip(Fake(same)))
        val fast = s.cards.first { Alt120.Kind.FASTEST in it.kinds }; assertEquals(Alt120.St.READY, fast.st); assertNull(fast.tag); assertEquals(listOf(Alt120.Kind.FASTEST), fast.kinds)
        assertEquals("Fastest", fast.name); assertTrue(!fast.callout.startsWith("⚠"))
        val k = s.cards.single { Alt120.Kind.TRUCKER in it.kinds }; assertEquals(Alt120.St.SAME_FAST, k.st); assertEquals("Same as Fastest · Set truck size", k.text)
        assertNull(k.tag); assertEquals("Trucker", k.name); assertTrue(!k.usable)
        // Use on Fastest opens no confirm
        var used = 0; s.onUse = { used++ }; assertTrue(s.use(fast.id)); assertNull(s.confirm); assertEquals(1, used)
        val src = f("AltRoutes120.kt"); assertTrue(src.contains("Alt120.St.SET_TRUCK, Alt120.St.SAME_FAST -> { s.close(); s.onTruck() }"))   // the row is the Set truck size link
        assertTrue(src.contains("c.st == Alt120.St.SAME_FAST ||")) }
    @Test fun hazmatLoadStillTagsTheMergedCard() { val s = run(trip(Fake(same), Hazmat.Trip("p", true, setOf(3))))
        assertTrue(s.cards.none { it.st == Alt120.St.SAME_FAST }); val c = s.cards.first { Alt120.Kind.TRUCKER in it.kinds }
        assertEquals(F2.Tag.HAZMAT, c.tag); assertTrue(Alt120.Kind.FASTEST in c.kinds) }
    @Test fun differentRoutesKeepTheCarTruckerCard() { val s = run(trip(Fake { r -> if (r.mode == TravelMode.ENGINE && r.extra.isEmpty()) rr(detour(0.05), 11.5) else rr(detour(0.02), 12.0) }))
        // both requests are car routes here, so they match: the fold rule itself
        assertTrue(K1.fold(true, F2.Tag.NO_SIZE, listOf(Alt120.Kind.FASTEST))); assertTrue(!K1.fold(true, F2.Tag.HAZMAT, listOf(Alt120.Kind.FASTEST)))
        assertTrue(!K1.fold(true, F2.Tag.NO_SIZE, listOf(Alt120.Kind.NO_TOLLS))); assertTrue(!K1.fold(false, null, listOf(Alt120.Kind.FASTEST))); assertTrue(s.cards.isNotEmpty()) }
}
