package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 HOME marker v1-c-c (Da Vinci; Saxon gate A2/A3): AT-H1a placement, AT-H4 chip sweep, label text, MF-H2 contrast,
 *  MF-H3 tap order, one write path, AT-H0d grep, AT-Y1 arrow. Synthetic screen points only. */
class V0697HomeMarkerTest {
    private val dn = 2.75f; private val w = 1080f; private val h = 2400f
    private val you = HomeLayout.P(540f, 1200f)
    private fun dist(a: HomeLayout.P, b: HomeLayout.P) = Math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val chipW = 120f * dn; private val chipH = 24f * dn

    // AT-H1a: 0, 13, 39dp push out to >= 40dp; 41dp stays on the true point
    @Test fun pushOut() {
        listOf(0f, 13f, 39f).forEach { d -> listOf(false, true).forEach { here ->
            val o = HomeLayout.place(you, HomeLayout.P(you.x + d * dn, you.y), here, emptyList(), w, h, dn, chipW, chipH)!!
            assertTrue("$d dp", o.pushed); assertTrue("$d dp: ${dist(o.icon, you) / dn}", dist(o.icon, you) >= 40 * dn - 0.01) } }
        val far = HomeLayout.P(you.x + 41 * dn, you.y)
        HomeLayout.place(you, far, false, emptyList(), w, h, dn, chipW, chipH)!!.let { assertFalse(it.pushed); assertEquals(far, it.icon) }
        // at home: upper-left
        HomeLayout.place(you, you, true, emptyList(), w, h, dn, chipW, chipH)!!.icon.let { assertTrue(it.x < you.x && it.y < you.y) }
        // 13dp east, not at home: along the bearing (east)
        HomeLayout.place(you, HomeLayout.P(you.x + 13 * dn, you.y), false, emptyList(), w, h, dn, chipW, chipH)!!.icon.let { assertTrue(it.x > you.x + 39 * dn); assertEquals(you.y, it.y, 0.5f) }
    }
    @Test fun pushOutAvoidsKeepOutAndEdges() {
        // a KeepOut over the upper-left spot: turns +-45 / +-90 and stays >= 40dp
        val ul = HomeLayout.P(you.x - 28.3f * dn, you.y - 28.3f * dn); val ko = PinTap.R(ul.x - 20 * dn, ul.y - 20 * dn, ul.x + 20 * dn, ul.y + 20 * dn)
        val o = HomeLayout.place(you, you, true, listOf(ko), w, h, dn, chipW, chipH)!!
        assertFalse(ko.hits(HomeLayout.square(o.icon, dn))); assertTrue(dist(o.icon, you) >= 40 * dn - 0.01)
        // YOU near the top-left corner: the pushed square still sits inside the 16dp inset
        val c = HomeLayout.P(60 * dn, 60 * dn); val e = HomeLayout.place(c, c, true, emptyList(), w, h, dn, chipW, chipH)!!
        val s = HomeLayout.square(e.icon, dn); assertTrue(s.l >= 16 * dn && s.t >= 16 * dn); assertTrue(dist(e.icon, c) >= 40 * dn - 0.01)
        // off screen: hidden
        assertNull(HomeLayout.place(you, HomeLayout.P(-5f, 100f), false, emptyList(), w, h, dn, chipW, chipH))
    }
    // AT-H4: chip never in YOU's 22dp keep-out, a KeepOut, the 16dp inset or the square; away side first; font scales 1.0 / 1.3 / 2.0
    @Test fun chipSweep() {
        val e = 16 * dn; val k = 22 * dn; val youK = PinTap.R(you.x - k, you.y - k, you.x + k, you.y + k)
        val kos = listOf(PinTap.R(0f, 0f, w, 120 * dn))
        listOf(1f, 1.3f, 2f).forEach { fsc -> val cw = 110f * dn * fsc; val ch = maxOf(24f, 16f * fsc + 8f) * dn
            for (deg in 0 until 360 step 15) for (d in listOf(0f, 13f, 39f, 41f, 120f)) { val a = Math.toRadians(deg.toDouble())
                val hp = HomeLayout.P(you.x + (d * dn * Math.cos(a)).toFloat(), you.y + (d * dn * Math.sin(a)).toFloat())
                val o = HomeLayout.place(you, hp, d < 1f, kos, w, h, dn, cw, ch) ?: continue
                o.chip?.let { c -> assertFalse("YOU $deg/$d/$fsc", youK.hits(c)); assertTrue(kos.none { it.hits(c) })
                    assertTrue(c.l >= e && c.t >= e && c.r <= w - e && c.b <= h - e); assertFalse(c.hits(HomeLayout.square(o.icon, dn))) } } }
        // HOME left of YOU: chip on the left (away)
        HomeLayout.place(you, HomeLayout.P(you.x - 60 * dn, you.y), false, emptyList(), w, h, dn, 60 * dn, chipH)!!.chip!!.let { assertTrue(it.r < you.x - 60 * dn) }
        HomeLayout.place(you, HomeLayout.P(you.x + 60 * dn, you.y), false, emptyList(), w, h, dn, 60 * dn, chipH)!!.chip!!.let { assertTrue(it.l > you.x + 60 * dn) }
    }
    @Test fun labelText() {
        assertEquals("HOME", HomeLayout.text(null)); assertEquals("HOME · here", HomeLayout.text(0.1)); assertTrue(HomeLayout.text(0.17).startsWith("HOME · ") && HomeLayout.text(0.17) != "HOME · here")
        assertTrue(HomeLayout.here(0.15)); assertFalse(HomeLayout.here(0.17))
    }
    // MF-H2: per-theme colours, contrast floors, no violet, no white in Night Ops
    @Test fun contrastAllThemes() { val dir = File("src/main/assets/themes")
        val ts = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok; assertTrue(ts.size >= 3)
        ts.forEach { t -> val l = HomeLayout.look(t); val all = listOfNotNull(l.fill, l.glyph, l.chipBg, l.chipFg, l.chipBorder).map { it.uppercase() }
            assertFalse(t.id, all.contains("#B39DFF"))
            listOf("bg", "bg2", "water").mapNotNull { t.c[it] }.forEach { m -> assertTrue("${t.id} $m", ThemeCheck.cr(l.fill, m) >= 3.0) }
            assertTrue(t.id, ThemeCheck.cr(l.glyph, l.fill) >= 3.0); assertTrue(t.id, ThemeCheck.cr(l.chipFg, l.chipBg) >= 4.5)
            if (ThemeMap.nightOps(t)) { assertEquals(HomeLayout.NIGHT_OPS, l); assertFalse(all.any { it == "#FFFFFF" || it == "#FFF" }) } }
        assertEquals(HomeLayout.LIGHT, HomeLayout.look(ts.first { it.id == "stock_light" })); assertEquals(HomeLayout.DARK, HomeLayout.look(ts.first { it.id == "stock_dark" }))
    }
    // MF-H3: hazard first, then the nearer of HOME / MY PIN; outside both = map
    @Test fun tapOrder() { val hb = HomeTap.box(100f, 100f, dn); val pb = PinTap.R(100f + 20 * dn, 100f - 24 * dn, 100f + 68 * dn, 100f + 24 * dn)
        assertEquals(HomeTap.Who.HOME, HomeTap.pick(100f, 100f, hb, pb) { false })
        assertEquals(HomeTap.Who.PIN, HomeTap.pick(100f + 23 * dn, 100f, hb, pb) { false })
        assertEquals(HomeTap.Who.NONE, HomeTap.pick(100f, 100f, hb, pb) { true })
        assertEquals(HomeTap.Who.NONE, HomeTap.pick(900f, 900f, hb, pb) { false })
        assertEquals(HomeTap.Who.PIN, HomeTap.pick(100f, 100f, null, hb) { false })
        assertTrue(HomeTap.NO_HIT.containsAll(listOf("home-leader", "home-true")))
        val v = src("RoseTap.kt"); assertTrue(v.indexOf("RoseTap.hit(wx(ev), wy(ev))") < v.indexOf("HomeTap.pick("))
        assertTrue(src("MapView.kt").contains("filterNot { it in HomeTap.NO_HIT }"))
    }
    @Test fun recordAndA11y() { val at = LatLon(10.001, 10.001)
        assertFalse(HomeTap.hasData(PinTap.Rec(PinNotes.Target.Mine(at), PinNotes.HOME, "", false, null)))
        assertTrue(HomeTap.hasData(PinTap.Rec(PinNotes.Target.Mine(at), PinNotes.HOME, "gate code", false, null)))
        assertEquals("Home, empty", HomeTap.a11y(null, false, false)); assertEquals("Home, has note", HomeTap.a11y(null, false, true))
    }
    // one HOME write path: only homeDraw() writes the HOME sources; the old violet pin / label layers are gone
    @Test fun oneWritePath() { val m = src("MapView.kt")
        assertFalse(m.contains("getSourceAs<GeoJsonSource>(\"home"))   // nobody but put() inside homeDraw() writes a HOME source
        listOf("home-leader", "home-true", "home-icon", "home-chip").forEach { s -> assertTrue(s, m.contains("put(") && Regex("put\\(\\d, \"$s\"").findAll(m).count() >= 1) }
        assertFalse(m.contains("GeoJsonSource(\"home\"")); assertFalse(m.contains("\"home-pin\"")); assertFalse(m.contains("\"home-label\""))
        assertEquals(1, Regex("fun homeDraw\\(").findAll(m).count()); assertTrue(Regex("homeDraw\\(").findAll(m).count() >= 4)
    }
    // AT-H0d (A2-H3 / A3-H1): the seeded sample profile is gone from code and tests
    @Test fun noSeed() { val pat = Regex("Sample" + "Profile|\\b32\\.8850\\b|-96\\.7200\\b|\\b32\\.8600\\b|-96\\.6900\\b")
        listOf(File("src/main/java"), File("src/test")).forEach { d -> d.walk().filter { it.isFile }.forEach { f -> assertFalse(f.path, pat.containsMatchIn(f.readText())) } }
        assertFalse(src("Routing.kt").contains("val sample"))
    }
    // AT-Y1b/c: GpsArrow gains colour parameters only; the defaults (Light / Dark) are unchanged, no keyline
    @Test fun arrowColoursOnly() { val g = src("GpsUi.kt"); val m = src("MapView.kt")
        assertTrue(g.contains("fun bitmap(density: Float, fill: Int = 0xFF56B4E9.toInt(), edge: Int = android.graphics.Color.WHITE)"))
        assertTrue(m.contains("GpsArrow.bitmap(ctx.resources.displayMetrics.density, android.graphics.Color.parseColor(it.fill), android.graphics.Color.parseColor(it.ring))"))
        assertTrue(m.contains("?: GpsArrow.bitmap(ctx.resources.displayMetrics.density))"))
        val dir = File("src/main/assets/themes"); val ts = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok
        val no = ts.first { ThemeMap.nightOps(it) }.youDot!!; assertEquals("#366984", no.fill.uppercase()); assertEquals("#B5762A", no.ring.uppercase())
        assertTrue(ts.filter { it.id == "stock_light" || it.id == "stock_dark" }.all { it.youDot == null })
    }
}
