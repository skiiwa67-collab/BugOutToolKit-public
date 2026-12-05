package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.88 no-fakes follow-ups: sample routes A-D behind Fakes.on(), no fake mesh adapter by default, alt callouts off the route lines at fs1.5. */
class V0688NoFakesTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val meshMain = File("../mesh/src/main/java/com/skiiwa/bugout/mesh/Mesh.kt")
    private val meshFake = File("../mesh/src/test/java/com/skiiwa/bugout/mesh/FakeAdapter.kt")

    @Test fun sampleRoutesNeedDebugAndDemo() { val m = src("MainActivity.kt")
        assertFalse(Regex("""DemoMode\.on\)?\s*\)?\s*SeedRepository\.routes""").containsMatchIn(m))
        assertFalse(m.contains("if (DemoMode.on) SeedRepository.routes()")); assertFalse(m.contains("routes = if (DemoMode.on)"))
        assertTrue(m.contains("(if (Fakes.on()) SeedRepository.routes() else emptyList()).map { r -> val rr"))
        assertTrue(m.contains("val routesRaw = (roadSample ?: (if (Fakes.on()) SeedRepository.routes() else emptyList()))"))
        assertTrue(m.contains("routes = if (Fakes.on()) routes.filter { it.id in roadIds } else emptyList()"))
        assertTrue(m.contains("produceState<Pair<List<RouteInfo>, Set<String>>?>(null, engine, usedEx, tier, Fakes.on())"))
        assertFalse(Fakes.on(debug = false, demo = true)) }

    @Test fun meshHasNoFakeDefaultAndFakeLivesInTests() { val m = meshMain.readText()
        assertFalse("FakeAdapter class still in mesh main", m.contains("class FakeAdapter"))
        assertFalse(m.contains("FakeAdapter(this")); assertFalse(m.contains("adapterFactory: ((Node) -> List<RadioAdapter>)? = null"))
        assertTrue(m.contains("adapterFactory: (Node) -> List<RadioAdapter>) {"))
        assertTrue(m.contains("val adapters: Map<String, RadioAdapter> = adapterFactory(this).associateBy { it.name }"))
        assertTrue("moved, not deleted", meshFake.readText().contains("open class FakeAdapter(val node: Node, override val name: String"))
        assertTrue(src("MeshRuntime.kt").contains("Node(\"me\", null, adapterFactory = { nd -> listOf(BleAdapter(")) }

    @Test fun calloutsStayOffEveryRouteLineAtFs15() {
        val dens = 2.625f; val fs = 1.5f; val w = 1080f; val h = 2400f; val rnd = java.util.Random(88); var placed = 0; var full = 0
        repeat(300) {
            val bottom = 300f + rnd.nextFloat() * 400f; val screen = AltRoutes.Box(0f, 0f, w, h - bottom * dens)
            fun pt() = AltRoutes.Pt(rnd.nextFloat() * w, 200f + rnd.nextFloat() * (screen.b - 200f))
            val you = pt(); val dest = pt(); val mainL = listOf(you, pt(), dest); val alts = (0 until 3).map { listOf(you, pt(), pt(), dest) }
            val lines = listOf(mainL) + alts
            val obs = AltRoutes.chrome(w, h, bottom, dens) + AltRoutes.around(you, AltRoutes.YOU_DP, dens) + AltRoutes.around(dest, AltRoutes.PIN_DP, dens)
            val ts = AltRoutes.size(listOf("Fastest"), fs, dens); val tag = AltRoutes.placeTag(mainL, ts.first, ts.second, obs, screen, dens, alts)
            tag?.let { b -> alts.forEach { ln -> ln.zipWithNext().forEach { (p, q) -> assertFalse("tag on an alt line", b.crosses(p, q, 0f)) } } }
            val pl = AltRoutes.place(alts.mapIndexed { i, ln -> Triple("a$i", ln, "4 min slower" to "Tolls") }, obs + listOfNotNull(tag), screen, fs, dens, lines)
            pl.forEach { p -> val b = p.box ?: return@forEach; placed++; if (p.level == AltRoutes.Level.FULL) full++
                lines.forEach { ln -> ln.zipWithNext().forEach { (a, c) -> assertFalse("callout on a route line", b.crosses(a, c, 0f)) } }
                obs.forEach { o -> assertFalse(b.hits(o, 0f)) } }
            val bx = pl.mapNotNull { it.box }; bx.forEachIndexed { i, a -> bx.drop(i + 1).forEach { assertFalse(a.hits(it, 0f)) } } }
        assertTrue("callouts still shown", placed > 100); assertTrue(full > 0) }

    @Test fun crossesGeometry() { val b = AltRoutes.Box(10f, 10f, 20f, 20f)
        assertTrue(b.crosses(AltRoutes.Pt(0f, 15f), AltRoutes.Pt(30f, 15f), 0f)); assertTrue(b.crosses(AltRoutes.Pt(12f, 12f), AltRoutes.Pt(13f, 13f), 0f))
        assertFalse(b.crosses(AltRoutes.Pt(0f, 0f), AltRoutes.Pt(30f, 0f), 0f)); assertTrue(b.crosses(AltRoutes.Pt(0f, 8f), AltRoutes.Pt(30f, 8f), 4f))
        assertFalse(b.crosses(AltRoutes.Pt(0f, 30f), AltRoutes.Pt(5f, 25f), 0f)) }

    @Test fun calloutHeightUsesRealLineHeight() { val (_, h) = AltRoutes.size(listOf("4 min slower", "Tolls"), 1.5f, 2.625f)
        assertEquals(1.5f, AltRoutes.LINE_H); assertTrue(h >= 2 * 16 * 1.5f * 2.625f * 1.5f) }
}
