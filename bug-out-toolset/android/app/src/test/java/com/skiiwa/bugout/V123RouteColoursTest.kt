package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc123 route colours: davinci-alt-routes-colours-v1-b d7e71c80 under Saxon ac77caaf (K.1-K.4). */
class V123RouteColoursTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private fun lab(hex: String): DoubleArray { val c = hex.removePrefix("#").toLong(16)
        fun lin(v: Long): Double { val x = v / 255.0; return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        val r = lin(c shr 16 and 0xFF); val g = lin(c shr 8 and 0xFF); val b = lin(c and 0xFF)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047; val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b; val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883
        fun t(v: Double) = if (v > 216.0 / 24389) Math.cbrt(v) else (24389.0 / 27 * v + 16) / 116
        return doubleArrayOf(116 * t(y) - 16, 500 * (t(x) - t(y)), 200 * (t(y) - t(z))) }
    /** CIEDE2000. */
    private fun de(h1: String, h2: String): Double { val (l1, a1, b1) = lab(h1).toList(); val (l2, a2, b2) = lab(h2).toList()
        val cb = (Math.hypot(a1, b1) + Math.hypot(a2, b2)) / 2; val g = 0.5 * (1 - Math.sqrt(Math.pow(cb, 7.0) / (Math.pow(cb, 7.0) + Math.pow(25.0, 7.0))))
        val a1p = (1 + g) * a1; val a2p = (1 + g) * a2; val c1 = Math.hypot(a1p, b1); val c2 = Math.hypot(a2p, b2)
        fun hue(b: Double, a: Double) = (Math.toDegrees(Math.atan2(b, a)) + 360) % 360
        val hh1 = hue(b1, a1p); val hh2 = hue(b2, a2p)
        var dh = hh2 - hh1; if (dh > 180) dh -= 360 else if (dh < -180) dh += 360; if (c1 * c2 == 0.0) dh = 0.0
        val dL = l2 - l1; val dC = c2 - c1; val dH = 2 * Math.sqrt(c1 * c2) * Math.sin(Math.toRadians(dh / 2))
        val lb = (l1 + l2) / 2; val cbp = (c1 + c2) / 2
        val hb = if (c1 * c2 == 0.0) hh1 + hh2 else if (Math.abs(hh1 - hh2) <= 180) (hh1 + hh2) / 2 else if (hh1 + hh2 < 360) (hh1 + hh2 + 360) / 2 else (hh1 + hh2 - 360) / 2
        val t = 1 - 0.17 * Math.cos(Math.toRadians(hb - 30)) + 0.24 * Math.cos(Math.toRadians(2 * hb)) + 0.32 * Math.cos(Math.toRadians(3 * hb + 6)) - 0.20 * Math.cos(Math.toRadians(4 * hb - 63))
        val dth = 30 * Math.exp(-Math.pow((hb - 275) / 25, 2.0)); val rc = 2 * Math.sqrt(Math.pow(cbp, 7.0) / (Math.pow(cbp, 7.0) + Math.pow(25.0, 7.0)))
        val sl = 1 + 0.015 * (lb - 50) * (lb - 50) / Math.sqrt(20 + (lb - 50) * (lb - 50)); val sc = 1 + 0.045 * cbp; val sh = 1 + 0.015 * cbp * t; val rt = -Math.sin(Math.toRadians(2 * dth)) * rc
        return Math.sqrt(Math.pow(dL / sl, 2.0) + Math.pow(dC / sc, 2.0) + Math.pow(dH / sh, 2.0) + rt * (dC / sc) * (dH / sh)) }
    private fun cr(a: Long, b: Long) = SheetClose119.cr(a, b)

    @Test fun ciede2000MatchesSaxonNumbers() { assertEquals(15.0, de("#D4C04A", "#E69F00"), 0.2); assertEquals(14.0, de("#D9C040", "#E69F00"), 0.2)
        assertEquals(14.4, de("#D9C040", "#D9B98C"), 0.2); assertEquals(16.0, de("#B5835A", "#D9B98C"), 0.2); assertTrue(de("#D9A520", "#E69F00") < 12) }

    @Test fun k1PaletteAndOneHexForLineEdgeIcon() { val F = Fam119.F.values()
        assertEquals(listOf("#007A4D", "#3DDC84", "#4FC08D"), F.map { RouteCol123.line(Alt120.Kind.FASTEST, it) })
        assertEquals(listOf("#7800A8", "#B59CFF", "#A38BE0"), F.map { RouteCol123.line(Alt120.Kind.NO_TOLLS, it) })
        assertEquals(listOf("#00707A", "#4DD0D8", "#4FB8C0"), F.map { RouteCol123.line(Alt120.Kind.FEWER_TURNS, it) })
        assertEquals(listOf("#7A4A1E", "#D9A27A", "#B5835A"), F.map { RouteCol123.line(Alt120.Kind.TRUCKER, it) })
        assertEquals(listOf("#9A7400", "#D4C04A", "#D9C040"), F.map { RouteCol123.hex(RouteCol123.Opt.TOLL, it) })
        Alt120.Kind.values().forEach { k -> F.forEach { fm -> assertEquals(RouteCol123.line(k, fm), RouteCol123.edge(k, fm)); assertEquals(RouteCol123.line(k, fm), RouteCol123.icon(k, fm)) } }
        // wiring: the card edge and both swatches read RouteCol123, the map feature takes the per-option line colour
        val a = f("AltRoutes120.kt"); assertTrue(a.contains("RouteCol123.edge(c.kind, fam)")); assertTrue(a.contains("RouteCol123.line(it, f)"))
        assertTrue(f("AltRoutes.kt").contains("RouteCol123.icon(it, Fam119.current())")) }

    @Test fun k1ClearOfAmberPinkAndMyPinInEverySkin() { Fam119.F.values().forEach { fm -> RouteCol123.Opt.values().forEach { o -> val h = RouteCol123.hex(o, fm)
        RouteCol123.reserved(fm).forEach { r -> assertTrue("$fm $o $h vs $r = ${de(h, r)}", de(h, r) >= 12) } } }
        // NIGHT_TAN is the Night Ops MY PIN line, so Night Ops lines clear it too
        assertTrue(RouteCol123.NIGHT_TAN in RouteCol123.reserved(Fam119.F.NIGHT))
        // and every option is told apart from the others in its skin
        Fam119.F.values().forEach { fm -> val hs = RouteCol123.Opt.values().map { RouteCol123.hex(it, fm) }
            hs.forEachIndexed { i, x -> hs.drop(i + 1).forEach { y -> assertTrue("$fm $x vs $y", de(x, y) >= 12) } } } }

    @Test fun k2FiveDistinctDashes() { assertEquals(5, RouteCol123.Opt.values().map { it.dash }.toSet().size)
        assertEquals(listOf(6f, 1.5f), RouteCol123.Opt.TOLL.dash)
        Alt120.Kind.values().forEach { k -> assertEquals(k.dash, RouteCol123.of(k).dash) }
        // the shortest dash at the thinnest alternate stays >= 2dp on screen (widths are screen-space, tilt does not thin them)
        val thin = Alt120.widths(false).minOf { it.second }; assertTrue(RouteCol123.Opt.values().flatMap { it.dash }.min() * thin >= RouteCol123.MIN_DASH_DP)
        assertEquals(RouteCol123.ALT_DP, Alt120.widths(false).first { it.first == 16f }.second); assertEquals(RouteCol123.PREVIEW_DP, Alt120.widths(true).first { it.first == 16f }.second) }

    @Test fun k3PreviewSolidOthersHalfAlphaCasing() { assertEquals(1f, RouteCol123.alpha(pv = false, anyPreview = false)); assertEquals(1f, RouteCol123.alpha(true, true))
        assertEquals(0.5f, RouteCol123.alpha(false, true))
        assertEquals("#FFFFFF", RouteCol123.casing(Fam119.F.LIGHT)); assertEquals("#000000", RouteCol123.casing(Fam119.F.DARK)); assertEquals("#000000", RouteCol123.casing(Fam119.F.NIGHT))
        val rl = f("RouteLayers.kt"); assertTrue(rl.contains("if (pv == 1) lineCap(\"round\") else lineDasharray(k.dash.toTypedArray())"))
        assertFalse(rl.substringAfter("vc120 Alt Routes A2").substringBefore("vc117 (Da Vinci dbb16467 R1)").contains("lineOpacity(1f)"))
        // K.3 Night Ops: each alternate is visible over the active Night core and over its black casing
        // Night Trucker #B5835A is close in hue to the Night Ops core #B5762A (reported to Saxon / Da Vinci; spec colour kept, not invented):
        // there the cue is the black casing + the [3,1,1,1] dash, so every Night alternate must clear its casing at >= 3:1.
        RouteCol123.Opt.values().forEach { o -> val h = RouteCol123.hex(o, Fam119.F.NIGHT); assertTrue("$o vs casing", cr(Alt120.argb(h), Alt120.argb("#000000")) >= 3.0)
            if (o != RouteCol123.Opt.TRUCKER) assertTrue("$o vs core ${de(h, Fam119.core(Fam119.F.NIGHT))}", de(h, Fam119.core(Fam119.F.NIGHT)) >= 12) }
        println("K.3 night trucker vs core dE2000=" + de("#B5835A", Fam119.core(Fam119.F.NIGHT)))
        Fam119.F.values().forEach { fm -> Alt120.Kind.values().forEach { k -> assertTrue("$fm $k casing", cr(Alt120.argb(RouteCol123.line(k, fm)), Alt120.argb(RouteCol123.casing(fm))) >= 3.0) } } }

    @Test fun k4TollChipAndAmberTagOnly() { assertEquals("\$ Tolls", RouteCol123.TOLL_CHIP)
        assertEquals(RouteCol123.Chip(0xFF7A5C00, 0xFFFFFFFF), RouteCol123.tollChip(Fam119.F.LIGHT))
        Fam119.F.values().forEach { fm -> val c = RouteCol123.tollChip(fm); assertTrue("$fm chip", cr(c.text, c.fill) >= 4.5) }
        assertTrue(f("AltRoutes120.kt").contains("TollChip123()"))
        RouteCol123.Opt.values().forEach { o -> Fam119.F.values().forEach { fm -> assertFalse(RouteCol123.hex(o, fm).equals(RouteCol123.AMBER, true)) } } }
}
